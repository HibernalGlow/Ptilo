//! 本地热度榜分页采集（对齐 CMP `PresetCollector`）：每页写入断点，
//! 并在翻页前检查任务状态，支持暂停 / 取消 / 续采与自定义日期窗口。

use super::*;

impl VendorPixivService {
    pub(super) async fn local_ranking_collect(&self, method: &str, params: &Value) -> Result<Value, PtiloError> {
        let preset_id = required_str(params, "presetId")?;
        let max_pages = params.get("maxPages").and_then(Value::as_u64).unwrap_or(3).clamp(1, 40) as i64;
        let preset = self.local.load_search_preset_by_id(preset_id)?;
        let query = params
            .get("query")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .or_else(|| preset.as_ref().and_then(|p| p.get("query").and_then(Value::as_str)).map(ToOwned::to_owned))
            .ok_or_else(|| PtiloError::InvalidArgument { message: format!("preset not found or empty query: {preset_id}") })?;

        let begin = self.local.try_dispatch(
            "local_ranking.run.begin",
            &json!({
                "presetId": preset_id,
                "mode": params.get("mode").cloned().unwrap_or_else(|| json!("INCREMENTAL")),
                "fromDate": params.get("fromDate").cloned().unwrap_or(Value::Null),
                "toDate": params.get("toDate").cloned().unwrap_or(Value::Null),
                "unrestricted": params.get("unrestricted").and_then(Value::as_bool).unwrap_or(false),
                "resume": params.get("resume").and_then(Value::as_bool).unwrap_or(true),
            }),
        )?;
        let run = begin.map(|v| v["data"].clone()).unwrap_or(Value::Null);
        let run_id = run["id"].as_str().unwrap_or("").to_owned();
        let start_offset = run["nextOffset"].as_i64().unwrap_or(0);
        let unrestricted = run["unrestricted"].as_bool().unwrap_or(false);

        let mut search_params = params.clone();
        if let Some(obj) = search_params.as_object_mut() {
            obj.entry("sort".to_string()).or_insert_with(|| {
                preset.as_ref().and_then(|p| p.get("sort").cloned()).unwrap_or_else(|| json!("popular_desc"))
            });
            if !obj.contains_key("aiMode") && preset.as_ref().and_then(|p| p.get("hideAi").and_then(Value::as_bool)).unwrap_or(false) {
                obj.insert("aiMode".into(), json!("hide_ai"));
            }
            if !obj.contains_key("r18Mode") && preset.as_ref().and_then(|p| p.get("hideR18").and_then(Value::as_bool)).unwrap_or(false) {
                obj.insert("r18Mode".into(), json!("safe"));
            }
            if !unrestricted {
                if let Some(from) = run["fromDate"].as_str() { obj.insert("startDate".into(), json!(from)); }
                if let Some(to) = run["toDate"].as_str() { obj.insert("endDate".into(), json!(to)); }
            }
        }

        let finish = |status: &str, reason: Option<String>| {
            self.local.try_dispatch(
                "local_ranking.run.finish",
                &json!({ "presetId": preset_id, "runId": run_id, "status": status, "reason": reason }),
            )
        };

        let mut saved_total = 0usize;
        let mut final_status = "COMPLETED";
        for page_idx in 0..max_pages {
            let offset = start_offset + page_idx * 30;
            let mut page_params = search_params.clone();
            if let Some(obj) = page_params.as_object_mut() {
                obj.insert("offset".into(), json!(offset));
            }
            let options = mapper::build_search_options(&page_params);
            let resp = match self.call_with_refresh(async |api| api.search_illust(&query, options.clone()).await).await {
                Ok(r) => r,
                Err(e) => {
                    finish("FAILED", Some(e.to_string()))?;
                    return Err(e);
                }
            };
            let data = unwrap_api_data(resp, method)?;
            let mapped: Vec<Value> = data.illusts.iter().map(mapper::map_illust_summary).collect();
            if mapped.is_empty() {
                break;
            }
            let saved = self.local.upsert_collected_works_for_preset(preset_id, &mapped)?;
            saved_total += saved;
            let status = self
                .local
                .try_dispatch(
                    "local_ranking.run.page",
                    &json!({ "presetId": preset_id, "runId": run_id, "newWorks": saved, "nextOffset": offset + 30 }),
                )?
                .and_then(|v| v["data"]["status"].as_str().map(ToOwned::to_owned))
                .unwrap_or_default();
            if status == "PAUSED" || status == "CANCELLED" {
                final_status = if status == "PAUSED" { "PAUSED" } else { "CANCELLED" };
                break;
            }
            if data.next_url.as_deref().unwrap_or("").is_empty() {
                break;
            }
            if page_idx + 1 == max_pages {
                final_status = "PARTIAL";
            }
        }
        let run_after = finish(final_status, None)?.map(|v| v["data"]["run"].clone()).unwrap_or(Value::Null);
        let listed = self
            .local
            .try_dispatch("local_ranking.list", &json!({ "presetId": preset_id, "limit": 60 }))?
            .unwrap_or_else(|| json!({ "data": { "totalCount": saved_total, "items": [] } }));
        Ok(envelope(json!({
            "presetId": preset_id,
            "collectedThisRun": saved_total,
            "run": run_after,
            "totalCount": listed["data"]["totalCount"],
            "items": listed["data"]["items"],
        })))
    }
}
