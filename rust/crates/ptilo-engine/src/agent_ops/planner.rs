use ptilo_contracts::PtiloError;
use ptilo_dictionary::{RemoteTagResolutionMode, normalize_site_scope};
use serde_json::{Value, json};
use sha2::{Digest, Sha256};

use super::opt_str;
use super::store::{PlanItemRecord, PlanRecord, now_ms};
use crate::dictionary_rpc::map_dict_error;
use crate::external_sites::source_capabilities::rpc_source_capabilities;
use crate::local_store::LocalEngine;

fn str_list(val: Option<&Value>) -> Vec<String> {
    val.and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default()
}

fn check_remote_sync_supported(site: &str, service: Option<&str>) -> Result<bool, PtiloError> {
    let mut query = json!({ "sourceId": site });
    if let Some(s) = service {
        query["service"] = json!(s);
    }
    let res = rpc_source_capabilities(&query)?;
    Ok(res["items"]
        .as_array()
        .and_then(|arr| arr.first())
        .and_then(|item| item.get("bookmark"))
        .and_then(|bm| bm.get("remoteSync"))
        .and_then(Value::as_bool)
        .unwrap_or(false))
}

#[derive(Debug)]
struct RawPlanItemInput {
    work_id: String,
    service: String,
    expected_restrict: String,
    add_tags: Vec<String>,
    remove_tags: Vec<String>,
}

fn parse_items(params: &Value, default_svc: &str) -> Result<Vec<RawPlanItemInput>, PtiloError> {
    let mut out = Vec::new();
    if let Some(arr) = params.get("items").and_then(Value::as_array) {
        for raw in arr {
            let wid = raw
                .get("workId")
                .or_else(|| raw.get("illustId"))
                .or_else(|| raw.get("id"))
                .and_then(|v| {
                    v.as_str()
                        .map(str::trim)
                        .map(ToOwned::to_owned)
                        .or_else(|| v.as_u64().map(|n| n.to_string()))
                })
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "each plan item must include a non-empty workId".into(),
                })?;
            let svc = raw
                .get("service")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .unwrap_or(default_svc)
                .to_ascii_lowercase();
            let restrict = raw
                .get("expectedRestrict")
                .or_else(|| raw.get("restrict"))
                .and_then(Value::as_str)
                .map(str::trim)
                .unwrap_or("")
                .to_string();
            let add_tags = str_list(raw.get("addTags"));
            let remove_tags = str_list(raw.get("removeTags"));
            out.push(RawPlanItemInput {
                work_id: wid,
                service: svc,
                expected_restrict: restrict,
                add_tags,
                remove_tags,
            });
        }
    } else if let Some(ids) = params.get("workIds").and_then(Value::as_array) {
        let restrict = opt_str(params, "expectedRestrict")
            .or_else(|| opt_str(params, "restrict"))
            .unwrap_or("")
            .to_string();
        let add_tags = str_list(params.get("addTags"));
        let remove_tags = str_list(params.get("removeTags"));
        for v in ids {
            let wid = v
                .as_str()
                .map(str::trim)
                .map(ToOwned::to_owned)
                .or_else(|| v.as_u64().map(|n| n.to_string()))
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "workIds contains invalid id".into(),
                })?;
            out.push(RawPlanItemInput {
                work_id: wid,
                service: default_svc.to_ascii_lowercase(),
                expected_restrict: restrict.clone(),
                add_tags: add_tags.clone(),
                remove_tags: remove_tags.clone(),
            });
        }
    }
    if out.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "agent_ops.bookmarks.plan requires non-empty items or workIds".into(),
        });
    }
    Ok(out)
}

pub(crate) fn create_plan(local: &LocalEngine, params: &Value) -> Result<Value, PtiloError> {
    let source_raw = opt_str(params, "source")
        .or_else(|| opt_str(params, "sourceId"))
        .unwrap_or("pixiv");
    let svc_raw = opt_str(params, "service");
    let (ns, scope) = normalize_site_scope(source_raw, svc_raw);
    let default_scope = if ns == "pixiv" {
        "remote_bookmark_tags"
    } else {
        "local_tags"
    };
    let target_scope = opt_str(params, "targetScope").unwrap_or(default_scope);
    if !matches!(
        target_scope,
        "remote_bookmark_tags" | "local_tags" | "remote_favorite"
    ) {
        return Err(PtiloError::InvalidArgument {
            message: format!("unsupported targetScope: {target_scope}"),
        });
    }
    if target_scope == "remote_bookmark_tags" && ns != "pixiv" {
        return Err(PtiloError::InvalidArgument {
            message: format!(
                "remote_bookmark_tags is only supported for pixiv (site='{ns}', use targetScope='local_tags' or 'remote_favorite')"
            ),
        });
    }
    if target_scope == "remote_favorite" {
        let svc_opt = (!scope.is_empty()).then_some(scope.as_str());
        if !check_remote_sync_supported(&ns, svc_opt)? {
            return Err(PtiloError::InvalidArgument {
                message: format!("remote_favorite is not supported for source '{ns}'"),
            });
        }
    }

    let raw_mode =
        opt_str(params, "tagResolutionMode").or_else(|| opt_str(params, "mode"));
    let mode = RemoteTagResolutionMode::parse(raw_mode).ok_or_else(|| {
        PtiloError::InvalidArgument {
            message: format!("unknown tagResolutionMode: {:?}", raw_mode),
        }
    })?;
    let locale = opt_str(params, "locale").unwrap_or("zh_CN");
    let ttl_secs = params
        .get("ttlSeconds")
        .and_then(Value::as_i64)
        .unwrap_or(900)
        .clamp(10, 86_400);

    let inputs = parse_items(params, &scope)?;
    let now = now_ms();
    let expires_at = now.saturating_add(ttl_secs * 1000);
    let plan_id = format!("plan_{now}_{:08x}", rand::random::<u32>());

    let mut total_unresolved = 0usize;
    let mut warnings: Vec<Value> = Vec::new();
    let mut plan_items = Vec::with_capacity(inputs.len());
    let mut hash_items_payload = Vec::with_capacity(inputs.len());

    for (idx, item) in inputs.into_iter().enumerate() {
        let seq = idx as i64;
        let item_id = format!("{plan_id}:item:{seq}");
        let item_svc_opt = (!item.service.is_empty()).then_some(item.service.as_str());

        let (resolved_add, resolved_remove, resolution_status, unresolved_in_item) =
            match target_scope {
                "local_tags" => (
                    item.add_tags.clone(),
                    item.remove_tags.clone(),
                    "LOCAL_ONLY".to_string(),
                    0usize,
                ),
                "remote_favorite" => (
                    item.add_tags.clone(),
                    item.remove_tags.clone(),
                    "REMOTE_FAVORITE".to_string(),
                    0usize,
                ),
                _ => {
                    let add_rep = local
                        .dictionary
                        .resolve_for_remote(&ns, item_svc_opt, &item.add_tags, mode, locale)
                        .map_err(map_dict_error)?;
                    let rm_rep = local
                        .dictionary
                        .resolve_for_remote(&ns, item_svc_opt, &item.remove_tags, mode, locale)
                        .map_err(map_dict_error)?;
                    let bad = add_rep.unresolved_count + rm_rep.unresolved_count;
                    let amb = add_rep.ambiguous_count + rm_rep.ambiguous_count;
                    for entry in add_rep.items.iter().chain(rm_rep.items.iter()) {
                        if let Some(ref w) = entry.warning {
                            warnings.push(json!({
                                "workId": item.work_id,
                                "input": entry.input,
                                "status": entry.status,
                                "warning": w,
                                "candidates": entry.candidates,
                            }));
                        }
                    }
                    let status_label = if bad > 0 {
                        if amb > 0 {
                            "AMBIGUOUS"
                        } else {
                            "UNRESOLVED"
                        }
                    } else if add_rep
                        .items
                        .iter()
                        .chain(rm_rep.items.iter())
                        .any(|i| {
                            matches!(
                                i.status,
                                ptilo_dictionary::RemoteTagItemStatus::ResolvedDisplayExplicit
                            )
                        })
                    {
                        "RESOLVED_DISPLAY_EXPLICIT"
                    } else {
                        "RESOLVED_RAW"
                    };
                    (
                        add_rep.resolved_tags,
                        rm_rep.resolved_tags,
                        status_label.to_string(),
                        bad,
                    )
                }
            };

        total_unresolved += unresolved_in_item;
        hash_items_payload.push(json!({
            "seq": seq,
            "workId": item.work_id,
            "service": item.service,
            "expectedRestrict": item.expected_restrict,
            "resolvedAdd": resolved_add,
            "resolvedRemove": resolved_remove,
            "resolutionStatus": resolution_status,
        }));
        plan_items.push(PlanItemRecord {
            item_id,
            plan_id: plan_id.clone(),
            seq,
            source_id: ns.clone(),
            service: item.service,
            work_id: item.work_id,
            expected_restrict: item.expected_restrict,
            requested_add: item.add_tags,
            requested_remove: item.remove_tags,
            resolved_add,
            resolved_remove,
            resolution_status,
            status: "PLANNED".to_string(),
            before_state: json!({}),
            after_state: json!({}),
            attempts: 0,
            error_message: String::new(),
            updated_at: now,
        });
    }

    let hash_doc = json!({
        "sourceId": ns,
        "service": scope,
        "targetScope": target_scope,
        "tagResolutionMode": mode.as_str(),
        "unresolvedCount": total_unresolved,
        "items": hash_items_payload,
    });
    let hash_bytes = serde_json::to_vec(&hash_doc).map_err(|e| PtiloError::Internal {
        message: format!("serialize plan hash failed: {e}"),
    })?;
    let plan_hash = hex::encode(Sha256::digest(&hash_bytes));

    let plan_status = if total_unresolved > 0 {
        "BLOCKED_UNRESOLVED"
    } else {
        "PLANNED"
    };
    let summary = json!({
        "plannedItems": plan_items.len(),
        "unresolvedCount": total_unresolved,
        "displayTagWarnings": warnings,
    });

    let plan = PlanRecord {
        plan_id: plan_id.clone(),
        plan_hash: plan_hash.clone(),
        source_id: ns.clone(),
        service: scope.clone(),
        target_scope: target_scope.to_string(),
        tag_resolution_mode: mode.as_str().to_string(),
        status: plan_status.to_string(),
        unresolved_count: total_unresolved,
        idempotency_key: None,
        created_at: now,
        expires_at,
        applied_at: None,
        summary: summary.clone(),
    };
    local.agent_ops.insert_plan(&plan, &plan_items)?;

    Ok(json!({
        "planId": plan_id,
        "planHash": plan_hash,
        "source": ns,
        "service": scope,
        "targetScope": target_scope,
        "tagResolutionMode": mode.as_str(),
        "status": plan_status,
        "unresolvedCount": total_unresolved,
        "expiresAt": expires_at,
        "displayTagWarnings": warnings,
        "items": plan_items,
    }))
}
