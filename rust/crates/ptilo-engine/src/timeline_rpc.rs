use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};
use venire_timeline_core::{
    TimelineBucketer, TimelineConfig, TimelineItemInput, TimelinePreset, TimelineScopeCapabilities,
    TimelineScopeConfigs, TimelineSection, parse_iso8601_to_epoch_ms,
};

pub const TIMELINE_CONFIGS_KV_KEY: &str = "browsing.timelineConfigs";

/// Dispatches framework-agnostic `timeline.*` RPCs backed by `venire_timeline_core`
/// and `ptilo_settings_kv` SQLite storage (shared across Flutter, CMP, and CLI).
pub fn try_dispatch_timeline(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "timeline.capabilities" => {
            let dest = destination_or_default(params);
            let caps = TimelineScopeCapabilities::for_destination(dest);
            envelope(json!({
                "destination": dest,
                "capabilities": caps,
                "presets": [
                    { "preset": TimelinePreset::Off, "config": TimelineConfig::from_preset(TimelinePreset::Off).normalize_for(&caps) },
                    { "preset": TimelinePreset::DailyFollow, "config": TimelineConfig::from_preset(TimelinePreset::DailyFollow).normalize_for(&caps) },
                    { "preset": TimelinePreset::ArtistChronicle, "config": TimelineConfig::from_preset(TimelinePreset::ArtistChronicle).normalize_for(&caps) },
                    { "preset": TimelinePreset::MonthlyHighlights, "config": TimelineConfig::from_preset(TimelinePreset::MonthlyHighlights).normalize_for(&caps) },
                ],
            }))
        }
        "timeline.get_config" => {
            let store = load_scope_configs(conn)?;
            if let Some(dest) = params
                .get("destination")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
            {
                let caps = TimelineScopeCapabilities::for_destination(dest);
                let cfg = store.get_for(dest);
                envelope(json!({
                    "destination": dest,
                    "config": cfg,
                    "capabilities": caps,
                }))
            } else {
                envelope(json!({
                    "byDestination": store.by_destination,
                }))
            }
        }
        "timeline.set_config" => {
            let dest = params
                .get("destination")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing required string parameter: destination".to_string(),
                })?;
            let raw_cfg = params.get("config").cloned().unwrap_or(Value::Null);
            let parsed: TimelineConfig = serde_json::from_value(raw_cfg).map_err(|e| {
                PtiloError::InvalidArgument {
                    message: format!("invalid timeline config: {e}"),
                }
            })?;
            let mut store = load_scope_configs(conn)?;
            let normalized = store.set_for(dest, parsed);
            save_scope_configs(conn, &store, now_ms)?;
            let caps = TimelineScopeCapabilities::for_destination(dest);
            envelope(json!({
                "destination": dest,
                "config": normalized,
                "capabilities": caps,
            }))
        }
        "timeline.build" => {
            let (dest, caps, cfg) = resolve_effective_config(conn, params)?;
            let items = parse_items(params.get("items"))?;
            let effective_now = params
                .get("nowMs")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let tz_offset_secs = params
                .get("tzOffsetSeconds")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .clamp(-18 * 3600, 18 * 3600) as i32;
            let sections = TimelineBucketer::build(&items, &cfg, effective_now, tz_offset_secs);
            envelope(json!({
                "destination": dest,
                "config": cfg,
                "capabilities": caps,
                "sections": sections,
            }))
        }
        "timeline.append_page" => {
            let (dest, caps, cfg) = resolve_effective_config(conn, params)?;
            let existing_sections: Vec<TimelineSection> = params
                .get("existingSections")
                .cloned()
                .map(serde_json::from_value)
                .transpose()
                .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid existingSections: {e}"),
                })?
                .unwrap_or_default();
            let existing_items = parse_items(params.get("existingItems"))?;
            let new_items = parse_items(params.get("newItems"))?;
            let effective_now = params
                .get("nowMs")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let tz_offset_secs = params
                .get("tzOffsetSeconds")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .clamp(-18 * 3600, 18 * 3600) as i32;
            let sections = TimelineBucketer::append_page(
                &existing_sections,
                &existing_items,
                &new_items,
                &cfg,
                effective_now,
                tz_offset_secs,
            );
            envelope(json!({
                "destination": dest,
                "config": cfg,
                "capabilities": caps,
                "sections": sections,
            }))
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn destination_or_default(params: &Value) -> &str {
    params
        .get("destination")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("following")
}

fn resolve_effective_config(
    conn: &Connection,
    params: &Value,
) -> Result<(String, TimelineScopeCapabilities, TimelineConfig), PtiloError> {
    let dest = destination_or_default(params).to_string();
    let caps = TimelineScopeCapabilities::for_destination(&dest);
    let cfg = if let Some(raw_cfg) = params.get("config").filter(|v| !v.is_null()) {
        let parsed: TimelineConfig =
            serde_json::from_value(raw_cfg.clone()).map_err(|e| PtiloError::InvalidArgument {
                message: format!("invalid timeline config: {e}"),
            })?;
        parsed.normalize_for(&caps)
    } else {
        load_scope_configs(conn)?.get_for(&dest)
    };
    Ok((dest, caps, cfg))
}

/// Accepts either canonical `TimelineItemInput` JSON or loose work summaries
/// containing `createDate` (ISO-8601) / `authorId` / `authorName` / `totalBookmarks`.
fn parse_items(raw: Option<&Value>) -> Result<Vec<TimelineItemInput>, PtiloError> {
    let Some(Value::Array(arr)) = raw else {
        return Ok(Vec::new());
    };
    let mut items = Vec::with_capacity(arr.len());
    for entry in arr {
        let mut parsed: TimelineItemInput =
            serde_json::from_value(entry.clone()).map_err(|e| PtiloError::InvalidArgument {
                message: format!("invalid timeline item: {e}"),
            })?;
        if parsed.published_at_ms.is_none()
            && let Some(iso) = entry
                .get("createDate")
                .or_else(|| entry.get("publishedAt"))
                .and_then(Value::as_str)
        {
            parsed.published_at_ms = parse_iso8601_to_epoch_ms(iso);
        }
        items.push(parsed);
    }
    Ok(items)
}

fn load_scope_configs(conn: &Connection) -> Result<TimelineScopeConfigs, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![TIMELINE_CONFIGS_KV_KEY],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(raw
        .as_deref()
        .map(TimelineScopeConfigs::decode_json_or_default)
        .unwrap_or_default())
}

fn save_scope_configs(
    conn: &Connection,
    configs: &TimelineScopeConfigs,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let encoded = configs.encode_json();
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
        params![TIMELINE_CONFIGS_KV_KEY, encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::local_extended::EXTENDED_TABLES_SQL;

    fn mem_conn() -> Connection {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(EXTENDED_TABLES_SQL).unwrap();
        conn
    }

    #[test]
    fn set_and_get_config_persists_in_sqlite_and_normalizes_artist_scope() {
        let conn = mem_conn();
        let now_ms = parse_iso8601_to_epoch_ms("2026-12-12T18:00:00Z").unwrap();

        let set_res = try_dispatch_timeline(
            &conn,
            "timeline.set_config",
            &json!({
                "destination": "artist",
                "config": {
                    "enabled": true,
                    "granularity": "smartRelative",
                    "subGroup": "artist",
                    "collapseAfter": 4
                }
            }),
            now_ms,
        )
        .unwrap()
        .unwrap();

        assert_eq!(set_res["ok"], true);
        assert_eq!(set_res["data"]["config"]["subGroup"], "none");
        assert!(set_res["data"]["config"]["collapseAfter"].is_null());

        let get_res = try_dispatch_timeline(
            &conn,
            "timeline.get_config",
            &json!({ "destination": "artist" }),
            now_ms,
        )
        .unwrap()
        .unwrap();
        assert_eq!(get_res["data"]["config"]["enabled"], true);
        assert_eq!(get_res["data"]["config"]["subGroup"], "none");
    }

    #[test]
    fn build_and_append_page_via_rpc_parse_iso8601_and_merge_tail() {
        let conn = mem_conn();
        let now_ms = parse_iso8601_to_epoch_ms("2026-12-12T18:00:00Z").unwrap();

        let _ = try_dispatch_timeline(
            &conn,
            "timeline.set_config",
            &json!({
                "destination": "following",
                "config": {
                    "enabled": true,
                    "granularity": "day",
                    "subGroup": "artist",
                    "intraSort": "preserveOrder"
                }
            }),
            now_ms,
        )
        .unwrap();

        let page1_items = json!([
            { "id": "1", "createDate": "2026-12-12T14:00:00Z", "artistKey": "a1", "artistLabel": "Alice" },
            { "id": "2", "createDate": "2026-12-11T22:00:00Z", "artistKey": "a2", "artistLabel": "Bob" }
        ]);
        let built = try_dispatch_timeline(
            &conn,
            "timeline.build",
            &json!({
                "destination": "following",
                "items": page1_items,
                "nowMs": now_ms,
                "tzOffsetSeconds": 0
            }),
            now_ms,
        )
        .unwrap()
        .unwrap();

        let sections = built["data"]["sections"].clone();
        assert_eq!(sections.as_array().unwrap().len(), 2);

        let appended = try_dispatch_timeline(
            &conn,
            "timeline.append_page",
            &json!({
                "destination": "following",
                "existingSections": sections,
                "existingItems": page1_items,
                "newItems": [
                    { "id": "3", "createDate": "2026-12-11T18:00:00Z", "artistKey": "a2", "artistLabel": "Bob" }
                ],
                "nowMs": now_ms,
                "tzOffsetSeconds": 0
            }),
            now_ms,
        )
        .unwrap()
        .unwrap();

        let merged = appended["data"]["sections"].as_array().unwrap();
        assert_eq!(merged.len(), 2);
        assert_eq!(merged[1]["subGroups"][0]["itemIds"], json!(["2", "3"]));
    }
}
