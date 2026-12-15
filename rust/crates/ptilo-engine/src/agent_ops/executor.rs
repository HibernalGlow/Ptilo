use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::opt_str;
use super::req_str;
use super::store::{PlanDetail, PlanItemRecord, now_ms};
use crate::dictionary_rpc::map_dict_error;
use crate::external_sites::ExternalSiteEngine;
use crate::service::VendorPixivService;

fn require_confirmation(params: &Value) -> Result<(), PtiloError> {
    let confirmed = params
        .get("confirmedByUser")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    if !confirmed {
        return Err(PtiloError::InvalidArgument {
            message: "confirmedByUser=true is required for agent_ops apply/retry/rollback".into(),
        });
    }
    Ok(())
}

fn compute_target_tag_set(
    current: &[String],
    add_tags: &[String],
    remove_tags: &[String],
) -> Vec<String> {
    let mut out: Vec<String> = current
        .iter()
        .filter(|t| !remove_tags.iter().any(|r| r == *t))
        .cloned()
        .collect();
    for add in add_tags {
        if !out.iter().any(|t| t == add) {
            out.push(add.clone());
        }
    }
    out
}

fn tags_match_set(a: &[String], b: &[String]) -> bool {
    a.len() == b.len() && a.iter().all(|t| b.iter().any(|x| x == t))
}

async fn execute_pixiv_bookmark_item(
    service: &VendorPixivService,
    item: &PlanItemRecord,
) -> Result<(String, Value, Value), (String, Value, String)> {
    let Ok(illust_id) = item.work_id.parse::<u64>() else {
        return Err((
            "FAILED".into(),
            json!({}),
            format!("invalid Pixiv workId: {}", item.work_id),
        ));
    };

    let detail_resp = service
        .dispatch_bookmark("bookmark.detail_tags", &json!({ "illustId": illust_id }))
        .await
        .map_err(|e| ("FAILED".to_string(), json!({}), e.to_string()))?;
    let data = &detail_resp["data"];
    let live_bookmarked = data["isBookmarked"].as_bool().unwrap_or(false);
    let live_restrict = data["restrict"]
        .as_str()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("public")
        .to_string();
    let live_tags: Vec<String> = data["tags"]
        .as_array()
        .map(|arr| {
            arr.iter()
                .filter(|t| t["isRegistered"] == true)
                .filter_map(|t| t["name"].as_str().map(str::trim).map(ToOwned::to_owned))
                .filter(|s| !s.is_empty())
                .collect()
        })
        .unwrap_or_default();

    let before_state = json!({
        "isBookmarked": live_bookmarked,
        "restrict": live_restrict,
        "tags": live_tags,
    });

    if !item.expected_restrict.is_empty() && item.expected_restrict != live_restrict {
        return Err((
            "FAILED_CONFLICT".into(),
            before_state,
            format!(
                "optimistic restrict mismatch: expected '{}', live '{}'",
                item.expected_restrict, live_restrict
            ),
        ));
    }

    let next_tags = compute_target_tag_set(&live_tags, &item.resolved_add, &item.resolved_remove);
    if live_bookmarked && tags_match_set(&live_tags, &next_tags) {
        return Ok((
            "SKIPPED_IDEMPOTENT".into(),
            before_state.clone(),
            before_state,
        ));
    }

    let add_res = service
        .dispatch_bookmark(
            "bookmark.add",
            &json!({
                "illustId": illust_id,
                "restrict": live_restrict,
                "tags": next_tags,
            }),
        )
        .await
        .map_err(|e| ("FAILED".to_string(), before_state.clone(), e.to_string()))?;

    let after_state = json!({
        "isBookmarked": true,
        "restrict": add_res["data"]["restrict"].as_str().unwrap_or(&live_restrict),
        "tags": next_tags,
    });
    Ok(("SUCCEEDED".into(), before_state, after_state))
}

fn execute_local_tags_item(
    service: &VendorPixivService,
    item: &PlanItemRecord,
) -> Result<(String, Value, Value), (String, Value, String)> {
    let svc_opt = (!item.service.is_empty()).then_some(item.service.as_str());
    let before = service
        .local
        .dictionary
        .list_bookmark_local_tags(&item.source_id, svc_opt, &item.work_id)
        .map_err(|e| ("FAILED".to_string(), json!({}), e.to_string()))?;
    let before_state = json!({ "localTags": before });
    let next = compute_target_tag_set(&before, &item.resolved_add, &item.resolved_remove);
    if tags_match_set(&before, &next) {
        return Ok((
            "SKIPPED_IDEMPOTENT".into(),
            before_state.clone(),
            before_state,
        ));
    }
    let after = service
        .local
        .dictionary
        .patch_bookmark_local_tags(
            &item.source_id,
            svc_opt,
            &item.work_id,
            &item.resolved_add,
            &item.resolved_remove,
        )
        .map_err(|e| ("FAILED".to_string(), before_state.clone(), e.to_string()))?;
    let after_state = json!({ "localTags": after });
    Ok(("SUCCEEDED".into(), before_state, after_state))
}

async fn execute_remote_favorite_item(
    service: &VendorPixivService,
    params: &Value,
    item: &PlanItemRecord,
) -> Result<(String, Value, Value), (String, Value, String)> {
    let engine = ExternalSiteEngine::parse(&item.source_id)
        .map_err(|e| ("FAILED".to_string(), json!({}), e.to_string()))?;
    let creds = service.external_site_credentials(params, &item.source_id);
    let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
    let is_bookmark = !item.resolved_remove.iter().any(|s| s == "__unfavorite__");
    let before_state = json!({ "wasFavorite": !is_bookmark });
    let synced = crate::external_sites::remote_actions::toggle_remote_post_bookmark(
        engine,
        &item.source_id,
        base_url,
        &item.work_id,
        is_bookmark,
        &creds,
    )
    .await
    .map_err(|e| ("FAILED".to_string(), before_state.clone(), e.to_string()))?;
    if !synced {
        return Err((
            "FAILED".into(),
            before_state,
            "missing credentials or remote favorite target rejected sync".into(),
        ));
    }
    Ok((
        "SUCCEEDED".into(),
        before_state,
        json!({ "isFavorite": is_bookmark }),
    ))
}

async fn run_execution_pass(
    service: &VendorPixivService,
    detail: &PlanDetail,
    params: &Value,
    only_retryable: bool,
    idempotency_key: Option<&str>,
) -> Result<Value, PtiloError> {
    let rate_limit_ms = params
        .get("rateLimitMs")
        .and_then(Value::as_u64)
        .unwrap_or(0)
        .min(5_000);

    let mut succeeded = 0usize;
    let mut skipped_idempotent = 0usize;
    let mut failed = 0usize;
    let mut item_outcomes = Vec::new();

    for (pos, item) in detail.items.iter().enumerate() {
        if matches!(item.status.as_str(), "SUCCEEDED" | "SKIPPED_IDEMPOTENT") {
            if only_retryable {
                if item.status == "SUCCEEDED" {
                    succeeded += 1;
                } else {
                    skipped_idempotent += 1;
                }
                item_outcomes.push(json!({
                    "itemId": item.item_id,
                    "workId": item.work_id,
                    "status": item.status,
                    "skippedPreviouslyDone": true,
                }));
                continue;
            }
        }
        if rate_limit_ms > 0 && pos > 0 {
            tokio::time::sleep(std::time::Duration::from_millis(rate_limit_ms)).await;
        }
        let attempt_num = item.attempts + 1;
        let outcome = match detail.plan.target_scope.as_str() {
            "local_tags" => execute_local_tags_item(service, item),
            "remote_favorite" => execute_remote_favorite_item(service, params, item).await,
            _ => execute_pixiv_bookmark_item(service, item).await,
        };
        match outcome {
            Ok((status, before_state, after_state)) => {
                service.local.agent_ops.update_item_execution(
                    &item.item_id,
                    &status,
                    &before_state,
                    &after_state,
                    attempt_num,
                    "",
                )?;
                if status == "SKIPPED_IDEMPOTENT" {
                    skipped_idempotent += 1;
                } else {
                    succeeded += 1;
                }
                item_outcomes.push(json!({
                    "itemId": item.item_id,
                    "workId": item.work_id,
                    "status": status,
                    "beforeState": before_state,
                    "afterState": after_state,
                }));
            }
            Err((status, before_state, err_msg)) => {
                service.local.agent_ops.update_item_execution(
                    &item.item_id,
                    &status,
                    &before_state,
                    &json!({}),
                    attempt_num,
                    &err_msg,
                )?;
                failed += 1;
                item_outcomes.push(json!({
                    "itemId": item.item_id,
                    "workId": item.work_id,
                    "status": status,
                    "error": err_msg,
                }));
            }
        }
    }

    let final_status = if failed > 0 {
        "PARTIAL_FAILED"
    } else {
        "APPLIED"
    };
    let summary = json!({
        "planId": detail.plan.plan_id,
        "planHash": detail.plan.plan_hash,
        "status": final_status,
        "idempotentReplay": false,
        "succeededCount": succeeded,
        "skippedIdempotentCount": skipped_idempotent,
        "failedCount": failed,
        "items": item_outcomes,
    });
    service.local.agent_ops.update_plan_outcome(
        &detail.plan.plan_id,
        final_status,
        idempotency_key,
        Some(now_ms()),
        &summary,
    )?;
    Ok(summary)
}

pub(crate) async fn apply_plan(
    service: &VendorPixivService,
    params: &Value,
) -> Result<Value, PtiloError> {
    require_confirmation(params)?;
    let plan_id = req_str(params, "planId")?;
    let expected_hash = opt_str(params, "expectedPlanHash")
        .or_else(|| opt_str(params, "planHash"))
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing required expectedPlanHash".into(),
        })?;
    let idempotency_key = req_str(params, "idempotencyKey")?;

    if let Some(existing) = service
        .local
        .agent_ops
        .get_plan_by_idempotency(idempotency_key)?
    {
        if existing.plan_id != plan_id {
            return Err(PtiloError::InvalidArgument {
                message: format!(
                    "idempotencyKey '{}' already bound to different plan '{}'",
                    idempotency_key, existing.plan_id
                ),
            });
        }
        let mut replay = existing.summary;
        if let Some(obj) = replay.as_object_mut() {
            obj.insert("idempotentReplay".into(), json!(true));
        }
        return Ok(replay);
    }

    let detail =
        service
            .local
            .agent_ops
            .get_plan(plan_id)?
            .ok_or_else(|| PtiloError::NotFound {
                message: format!("agent_ops plan not found: {plan_id}"),
            })?;
    if detail.plan.plan_hash != expected_hash {
        return Err(PtiloError::InvalidArgument {
            message: format!(
                "expectedPlanHash mismatch: expected '{}', stored '{}'",
                expected_hash, detail.plan.plan_hash
            ),
        });
    }
    if now_ms() > detail.plan.expires_at {
        return Err(PtiloError::InvalidArgument {
            message: format!(
                "agent_ops plan '{}' expired; generate a fresh plan",
                plan_id
            ),
        });
    }
    if detail.plan.unresolved_count > 0 {
        return Err(PtiloError::InvalidArgument {
            message: format!(
                "agent_ops plan '{}' has {} unresolved/ambiguous tag(s); cannot apply",
                plan_id, detail.plan.unresolved_count
            ),
        });
    }

    run_execution_pass(service, &detail, params, false, Some(idempotency_key)).await
}

pub(crate) async fn retry_plan(
    service: &VendorPixivService,
    params: &Value,
) -> Result<Value, PtiloError> {
    require_confirmation(params)?;
    let plan_id = req_str(params, "planId")?;
    let detail =
        service
            .local
            .agent_ops
            .get_plan(plan_id)?
            .ok_or_else(|| PtiloError::NotFound {
                message: format!("agent_ops plan not found: {plan_id}"),
            })?;
    if detail.plan.unresolved_count > 0 {
        return Err(PtiloError::InvalidArgument {
            message: format!("plan '{}' still has unresolved tags", plan_id),
        });
    }
    run_execution_pass(service, &detail, params, true, None).await
}

pub(crate) async fn rollback_plan(
    service: &VendorPixivService,
    params: &Value,
) -> Result<Value, PtiloError> {
    require_confirmation(params)?;
    let plan_id = req_str(params, "planId")?;
    let detail =
        service
            .local
            .agent_ops
            .get_plan(plan_id)?
            .ok_or_else(|| PtiloError::NotFound {
                message: format!("agent_ops plan not found: {plan_id}"),
            })?;

    let mut rolled_back = 0usize;
    let mut failed = 0usize;
    for item in detail.items.iter().rev() {
        if item.status != "SUCCEEDED" {
            continue;
        }
        let res: Result<(), String> = async {
            match detail.plan.target_scope.as_str() {
                "local_tags" => {
                    let svc_opt = (!item.service.is_empty()).then_some(item.service.as_str());
                    let before_tags: Vec<String> = serde_json::from_value(
                        item.before_state
                            .get("localTags")
                            .cloned()
                            .unwrap_or_else(|| json!([])),
                    )
                    .unwrap_or_default();
                    let current_tags = service
                        .local
                        .dictionary
                        .list_bookmark_local_tags(&item.source_id, svc_opt, &item.work_id)
                        .map_err(|e| e.to_string())?;
                    let to_remove: Vec<String> = current_tags
                        .iter()
                        .filter(|t| !before_tags.contains(t))
                        .cloned()
                        .collect();
                    let to_add: Vec<String> = before_tags
                        .iter()
                        .filter(|t| !current_tags.contains(t))
                        .cloned()
                        .collect();
                    service
                        .local
                        .dictionary
                        .patch_bookmark_local_tags(
                            &item.source_id,
                            svc_opt,
                            &item.work_id,
                            &to_add,
                            &to_remove,
                        )
                        .map(|_| ())
                        .map_err(|e| map_dict_error(e).to_string())
                }
                "remote_bookmark_tags" => {
                    let illust_id = item
                        .work_id
                        .parse::<u64>()
                        .map_err(|_| format!("invalid workId {}", item.work_id))?;
                    let was_bookmarked = item
                        .before_state
                        .get("isBookmarked")
                        .and_then(Value::as_bool)
                        .unwrap_or(true);
                    let restrict = item
                        .before_state
                        .get("restrict")
                        .and_then(Value::as_str)
                        .unwrap_or("public");
                    let before_tags: Vec<String> = serde_json::from_value(
                        item.before_state
                            .get("tags")
                            .cloned()
                            .unwrap_or_else(|| json!([])),
                    )
                    .unwrap_or_default();
                    if was_bookmarked {
                        service
                            .dispatch_bookmark(
                                "bookmark.add",
                                &json!({
                                    "illustId": illust_id,
                                    "restrict": restrict,
                                    "tags": before_tags,
                                }),
                            )
                            .await
                            .map(|_| ())
                            .map_err(|e| e.to_string())
                    } else {
                        service
                            .dispatch_bookmark("bookmark.remove", &json!({ "illustId": illust_id }))
                            .await
                            .map(|_| ())
                            .map_err(|e| e.to_string())
                    }
                }
                "remote_favorite" => {
                    let was_fav = item
                        .before_state
                        .get("wasFavorite")
                        .and_then(Value::as_bool)
                        .unwrap_or(false);
                    let engine =
                        ExternalSiteEngine::parse(&item.source_id).map_err(|e| e.to_string())?;
                    let creds = service.external_site_credentials(params, &item.source_id);
                    let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                    crate::external_sites::remote_actions::toggle_remote_post_bookmark(
                        engine,
                        &item.source_id,
                        base_url,
                        &item.work_id,
                        was_fav,
                        &creds,
                    )
                    .await
                    .map(|_| ())
                    .map_err(|e| e.to_string())
                }
                other => Err(format!("unsupported rollback scope: {other}")),
            }
        }
        .await;

        match res {
            Ok(()) => {
                service.local.agent_ops.update_item_execution(
                    &item.item_id,
                    "ROLLED_BACK",
                    &item.before_state,
                    &item.before_state,
                    item.attempts,
                    "",
                )?;
                rolled_back += 1;
            }
            Err(err_msg) => {
                service.local.agent_ops.update_item_execution(
                    &item.item_id,
                    "ROLLBACK_FAILED",
                    &item.before_state,
                    &item.after_state,
                    item.attempts,
                    &err_msg,
                )?;
                failed += 1;
            }
        }
    }

    let status = if failed > 0 {
        "ROLLBACK_PARTIAL_FAILED"
    } else {
        "ROLLED_BACK"
    };
    let summary = json!({
        "planId": detail.plan.plan_id,
        "status": status,
        "rolledBackCount": rolled_back,
        "failedCount": failed,
    });
    service.local.agent_ops.update_plan_outcome(
        &detail.plan.plan_id,
        status,
        None,
        None,
        &summary,
    )?;
    Ok(summary)
}
