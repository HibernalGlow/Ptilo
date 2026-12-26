//! 本地热度榜采集（1:1 对齐 CMP `PresetCollectorUseCases.collect` 的发现阶段）。
//!
//! - 单次运行页预算 = `maxPages`（缺省取预设 `collectionConfig.maxPages`，钳制 1–200）。
//! - 范围切 7 天窗口，窗口内 `date_desc` + offset 游标翻页；游标卡住 / 满 50 页二分窗口。
//! - 预算用尽 → PARTIAL/page_budget，断点（剩余窗口 + 游标）持久化，下次 resume 续采。
//! - 断流 / 限流 → PAUSED + retryAt（30s × 2^attempts 指数退避），鉴权失败 → PAUSED/check_account，
//!   请求被拒 → FAILED/search_rejected。页间随机 600–1200ms 节流。

mod external;

use std::collections::HashSet;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::*;
use crate::search_presets_and_ranking::collection_windows::{
    Checkpoint, DateWindow, Mode, SeenWork, collection_windows, parse_published_ms,
    pixiv_publication_day,
};

/// 采集错误分类（`PtiloError` 只有文本，按 `map_pixiv_error` 前缀与状态码识别）。
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum CollectFailure {
    CheckAccount,
    Rejected,
    RateLimit,
    Network,
    Fatal,
}

pub(crate) fn classify_collect_error(err: &PtiloError) -> CollectFailure {
    let PtiloError::Internal { message } = err else {
        return CollectFailure::Fatal;
    };
    let m = message.to_ascii_lowercase();
    if m.starts_with("auth_required") || m.contains(" 401") || m.contains(" 403") {
        CollectFailure::CheckAccount
    } else if [" 400", " 404", " 410", " 422"]
        .iter()
        .any(|c| m.contains(c))
    {
        CollectFailure::Rejected
    } else if m.contains("429") || m.contains("rate") {
        CollectFailure::RateLimit
    } else if m.starts_with("pixiv_network_error")
        || m.starts_with("booru request failed")
        || m.starts_with("booru http 5")
    {
        CollectFailure::Network
    } else {
        CollectFailure::Fatal
    }
}

/// 从 Pixiv `next_url` 取出下一页 offset 作为窗口游标。
pub(crate) fn cursor_from_next_url(next_url: Option<&str>) -> Option<String> {
    let url = next_url.filter(|s| !s.is_empty())?;
    let query = url.split_once('?').map(|(_, q)| q).unwrap_or(url);
    query
        .split('&')
        .find_map(|kv| kv.strip_prefix("offset="))
        .filter(|v| v.parse::<u32>().is_ok())
        .map(ToOwned::to_owned)
}

fn pace_ms(now_ms: i64) -> u64 {
    600 + (now_ms.unsigned_abs() % 601)
}

fn now_ms() -> i64 {
    chrono::Utc::now().timestamp_millis()
}

impl VendorPixivService {
    pub(super) async fn local_ranking_collect(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let preset_id = required_str(params, "presetId")?;
        let preset = self.local.load_search_preset_by_id(preset_id)?;
        let query = preset
            .as_ref()
            .and_then(|p| p["query"].as_str())
            .map(str::trim)
            .filter(|q| !q.is_empty())
            .map(str::to_owned)
            .ok_or_else(|| PtiloError::InvalidArgument {
                message: format!("preset not found or empty query: {preset_id}"),
            })?;
        use crate::search_presets_and_ranking::preset_sources;
        let mut selected = preset.clone().unwrap_or_default();
        let source = preset_sources::select(&preset_sources::sites(&selected), params)?;
        selected["providerId"] = json!(source);
        let mut site = external::SiteSearch::resolve(self, &selected, params, &query)?;
        let config = self
            .local
            .try_dispatch(
                "local_ranking.config.get",
                &json!({ "sourceId": source, "presetId": preset_id }),
            )?
            .map(|v| v["data"]["config"].clone())
            .unwrap_or(Value::Null);
        let max_pages = params
            .get("maxPages")
            .and_then(Value::as_i64)
            .or_else(|| config["maxPages"].as_i64())
            .unwrap_or(40)
            .clamp(1, 200);

        let begin = self.local.try_dispatch(
            "local_ranking.run.begin",
            &json!({
                "sourceId": source, "presetId": preset_id,
                "mode": params.get("mode").cloned().unwrap_or_else(|| json!("INCREMENTAL")),
                "fromDate": params.get("fromDate").cloned().unwrap_or(Value::Null),
                "toDate": params.get("toDate").cloned().unwrap_or(Value::Null),
                "unrestricted": params.get("unrestricted").and_then(Value::as_bool).unwrap_or(false),
                "resume": params.get("resume").and_then(Value::as_bool).unwrap_or(true),
                "autoResumeRunId": params.get("autoResumeRunId"),
            }),
        )?;
        let run = begin.map(|v| v["data"].clone()).unwrap_or(Value::Null);
        if run["skipped"] == true {
            return Ok(envelope(run));
        }
        let run_id = run["id"].as_str().unwrap_or("").to_owned();
        let mode = Mode::parse(run["mode"].as_str().unwrap_or("INCREMENTAL"));
        let unrestricted = run["unrestricted"].as_bool().unwrap_or(false)
            || config["unrestrictedTimeRange"].as_bool().unwrap_or(false);

        let mut checkpoint = match serde_json::from_value::<Checkpoint>(run["checkpoint"].clone()) {
            Ok(cp) if !cp.anchor_day.is_empty() => cp,
            _ => {
                let today = pixiv_publication_day(now_ms());
                let requested = DateWindow {
                    from: run["fromDate"].as_str().map(ToOwned::to_owned),
                    to: run["toDate"].as_str().map(ToOwned::to_owned),
                };
                let p_start = preset
                    .as_ref()
                    .and_then(|p| p.get("startDate").and_then(Value::as_str));
                let p_end = preset
                    .as_ref()
                    .and_then(|p| p.get("endDate").and_then(Value::as_str));
                let req = (mode == Mode::Backfill).then_some(&requested);
                Checkpoint::new(
                    today,
                    if site.is_some() {
                        // External adapters page by site cursor. Never replay each page for every Pixiv week.
                        vec![if unrestricted {
                            DateWindow::default()
                        } else {
                            DateWindow {
                                from: requested.from.or_else(|| p_start.map(str::to_owned)),
                                to: requested.to.or_else(|| p_end.map(str::to_owned)),
                            }
                        }]
                    } else {
                        collection_windows(p_start, p_end, mode, today, req, None, unrestricted)
                    },
                )
            }
        };

        let mut base = params.clone();
        if let Some(obj) = base.as_object_mut() {
            obj.insert("sort".into(), json!("date_desc"));
            for k in ["startDate", "endDate", "offset", "fromDate", "toDate"] {
                obj.remove(k);
            }
            if !obj.contains_key("aiMode")
                && preset
                    .as_ref()
                    .and_then(|p| p.get("hideAi").and_then(Value::as_bool))
                    .unwrap_or(false)
            {
                obj.insert("aiMode".into(), json!("hide_ai"));
            }
        }

        let finish = |status: &str, reason: Option<&str>| {
            self.local.try_dispatch(
                "local_ranking.run.finish",
                &json!({ "sourceId": source, "presetId": preset_id, "runId": run_id, "status": status, "reason": reason }),
            )
        };

        let mut saved_total = 0usize;
        let mut outcome: (&str, Option<&str>) = ("COMPLETED", None);
        let mut pages_done = 0i64;
        while pages_done < max_pages {
            let Some(window) = checkpoint.windows.first().cloned() else {
                break;
            };
            if pages_done > 0
                && !self
                    .local
                    .with_conn(|c| external::is_current(c, preset_id, &run_id, &source))?
            {
                return Ok(envelope(json!({"skipped":true})));
            }
            let result = if let Some(site) = &mut site {
                site.collect_page(self, preset_id, &run_id, &mut checkpoint)
                    .await
            } else {
                self.collect_pixiv_page(
                    method,
                    preset_id,
                    &run_id,
                    &query,
                    &base,
                    &window,
                    mode,
                    &mut checkpoint,
                )
                .await
            };
            let saved = match result {
                Ok(r) => r,
                Err(e) => {
                    let (reason, retry) = match classify_collect_error(&e) {
                        CollectFailure::CheckAccount => ("check_account", false),
                        CollectFailure::RateLimit => ("rate_limit", true),
                        CollectFailure::Network => ("network", true),
                        CollectFailure::Rejected => {
                            finish("FAILED", Some("search_rejected"))?;
                            return Err(e);
                        }
                        CollectFailure::Fatal => {
                            finish("FAILED", Some("collection_failed"))?;
                            return Err(e);
                        }
                    };
                    self.local.try_dispatch(
                        "local_ranking.run.pause_retry",
                        &json!({ "sourceId": source, "presetId": preset_id, "runId": run_id, "reason": reason, "withRetry": retry }),
                    )?;
                    outcome = ("PAUSED", Some(reason));
                    break;
                }
            };
            if !self
                .local
                .with_conn(|c| external::is_current(c, preset_id, &run_id, &source))?
            {
                let current = self.local.try_dispatch(
                    "local_ranking.run.status",
                    &json!({"sourceId":source,"presetId":preset_id}),
                )?;
                return Ok(envelope(
                    json!({"skipped":true,"run":current.map(|r|r["data"]["run"].clone())}),
                ));
            }
            saved_total += saved;
            pages_done += 1;
            let status = self
                .local
                .try_dispatch(
                    "local_ranking.run.checkpoint",
                    &json!({ "sourceId": source, "presetId": preset_id, "runId": run_id, "newWorks": saved, "checkpoint": checkpoint }),
                )?
                .and_then(|v| v["data"]["status"].as_str().map(ToOwned::to_owned))
                .unwrap_or_default();
            if status == "PAUSED" || status == "CANCELLED" {
                outcome = (
                    if status == "PAUSED" {
                        "PAUSED"
                    } else {
                        "CANCELLED"
                    },
                    None,
                );
                break;
            }
            if !checkpoint.windows.is_empty() {
                tokio::time::sleep(std::time::Duration::from_millis(pace_ms(now_ms()))).await;
            }
        }
        if outcome.0 == "COMPLETED" {
            outcome = if !checkpoint.windows.is_empty() {
                ("PARTIAL", Some("page_budget"))
            } else if checkpoint.coverage_incomplete {
                ("PARTIAL", Some("coverage_incomplete"))
            } else {
                ("COMPLETED", None)
            };
        }
        let run_after = if matches!(outcome.0, "PAUSED" | "CANCELLED") {
            self.local
                .try_dispatch(
                    "local_ranking.run.status",
                    &json!({ "sourceId": source, "presetId": preset_id }),
                )?
                .map(|v| v["data"]["run"].clone())
                .unwrap_or(Value::Null)
        } else {
            finish(outcome.0, outcome.1)?
                .map(|v| v["data"]["run"].clone())
                .unwrap_or(Value::Null)
        };
        let listed = self
            .local
            .try_dispatch(
                "local_ranking.list",
                &json!({ "sourceId": source, "presetId": preset_id, "limit": 60 }),
            )?
            .unwrap_or_else(|| json!({ "data": { "totalCount": saved_total, "items": [] } }));
        Ok(envelope(json!({
            "sourceId": source, "presetId": preset_id,
            "presetTotal": self.local.with_conn(|c| preset_sources::count(c,preset_id,&preset_sources::stored(c,preset_id)?))?,
            "collectedThisRun": saved_total,
            "pagesThisRun": pages_done,
            "remainingWindows": checkpoint.windows.len(),
            "run": run_after,
            "totalCount": listed["data"]["totalCount"],
            "items": listed["data"]["items"],
        })))
    }
    async fn collect_pixiv_page(
        &self,
        method: &str,
        preset_id: &str,
        run_id: &str,
        query: &str,
        base: &Value,
        window: &DateWindow,
        mode: Mode,
        checkpoint: &mut Checkpoint,
    ) -> Result<usize, PtiloError> {
        let mut page_params = base.clone();
        if let Some(obj) = page_params.as_object_mut() {
            if let Some(f) = &window.from {
                obj.insert("startDate".into(), json!(f));
            }
            if let Some(t) = &window.to {
                obj.insert("endDate".into(), json!(t));
            }
            if let Some(off) = checkpoint
                .cursor
                .as_deref()
                .and_then(|c| c.parse::<u64>().ok())
            {
                obj.insert("offset".into(), json!(off));
            }
        }
        let options = mapper::build_search_options(&page_params);
        let resp = self
            .call_with_refresh(async |api| api.search_illust(query, options.clone()).await)
            .await?;
        let data = unwrap_api_data(resp, method)?;
        let mapped: Vec<Value> = data
            .illusts
            .iter()
            .map(mapper::map_illust_summary)
            .collect();
        let seen: Vec<SeenWork> = mapped
            .iter()
            .filter_map(|w| {
                let id = w.get("id").and_then(Value::as_i64)?;
                let at = w
                    .get("createDate")
                    .and_then(Value::as_str)
                    .and_then(parse_published_ms);
                let in_range = crate::search_presets_and_ranking::collection_windows::in_window(
                    window,
                    at.map(pixiv_publication_day),
                );
                (id > 0 && in_range).then_some(SeenWork {
                    id,
                    published_at: at,
                })
            })
            .collect();
        let keep: HashSet<i64> = seen.iter().map(|s| s.id).collect();
        let kept: Vec<Value> = mapped
            .into_iter()
            .filter(|w| {
                w.get("id")
                    .and_then(Value::as_i64)
                    .is_some_and(|id| keep.contains(&id))
            })
            .collect();
        let saved = if kept.is_empty() {
            0
        } else {
            self.local.with_conn(|c| {
                if !external::is_current(c, preset_id, run_id, "pixiv")? {
                    return Ok(0);
                }
                crate::search_presets_and_ranking::upsert_collected_works_for_preset(
                    c,
                    preset_id,
                    &kept,
                    now_ms(),
                )
            })?
        };
        let next = cursor_from_next_url(data.next_url.as_deref());
        *checkpoint =
            checkpoint.advance_discovery(mode, &seen, &HashSet::new(), None, next.as_deref());
        Ok(saved)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn cursor_parsed_from_next_url() {
        let u = "https://app-api.pixiv.net/v1/search/illust?word=x&sort=date_desc&offset=60&start_date=2026-12-01";
        assert_eq!(cursor_from_next_url(Some(u)).as_deref(), Some("60"));
        assert_eq!(cursor_from_next_url(None), None);
        assert_eq!(cursor_from_next_url(Some("")), None);
    }

    #[test]
    fn errors_classified_like_cmp() {
        let e = |m: &str| PtiloError::Internal { message: m.into() };
        assert_eq!(
            classify_collect_error(&e("AUTH_REQUIRED: API returned status 401")),
            CollectFailure::CheckAccount
        );
        assert_eq!(
            classify_collect_error(&e(
                "PIXIV_NETWORK_ERROR: API returned status 429 Too Many Requests"
            )),
            CollectFailure::RateLimit
        );
        assert_eq!(
            classify_collect_error(&e("PIXIV_NETWORK_ERROR: API returned status 404 Not Found")),
            CollectFailure::Rejected
        );
        assert_eq!(
            classify_collect_error(&e("PIXIV_NETWORK_ERROR: HTTP request failed: timed out")),
            CollectFailure::Network
        );
    }

    #[test]
    fn pace_within_cmp_range() {
        for t in [0, 599, 1_765_000_000_123] {
            assert!((600..=1200).contains(&pace_ms(t)));
        }
    }
}

#[cfg(test)]
mod site_tests;
