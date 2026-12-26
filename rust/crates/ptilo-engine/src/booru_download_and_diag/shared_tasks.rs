use super::*;
pub(super) fn load_dismissed_shared_keys(
    conn: &Connection,
) -> std::collections::HashMap<String, i64> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![DISMISSED_SHARED_KEYS_SETTING],
            |r| r.get(0),
        )
        .optional()
        .ok()
        .flatten();
    raw.and_then(|s| serde_json::from_str::<std::collections::HashMap<String, i64>>(&s).ok())
        .unwrap_or_default()
}

pub(super) fn save_dismissed_shared_keys(
    conn: &Connection,
    map: &std::collections::HashMap<String, i64>,
) -> Result<(), PtiloError> {
    let serialized = serde_json::to_string(map).unwrap_or_else(|_| "{}".to_string());
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
        params![DISMISSED_SHARED_KEYS_SETTING, serialized, now_unix_ms_local()],
    )
    .map_err(sql_err)?;
    Ok(())
}

pub(super) fn undismiss_shared_key(conn: &Connection, canonical_key: &str) {
    let normalized = canonical_key.trim().to_ascii_lowercase();
    if normalized.is_empty() {
        return;
    }
    let mut dismissed = load_dismissed_shared_keys(conn);
    if dismissed.remove(&normalized).is_some() {
        let _ = save_dismissed_shared_keys(conn, &dismissed);
    }
}

pub(super) fn now_unix_ms_local() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub(super) fn pretty_source_display_name(source_id: &str) -> String {
    let trimmed = source_id.trim();
    if trimmed.is_empty() {
        return "Pixiv".to_string();
    }
    if trimmed.eq_ignore_ascii_case("pixiv") {
        return "Pixiv".to_string();
    }
    let mut chars = trimmed.chars();
    match chars.next() {
        Some(first) => format!("{}{}", first.to_uppercase(), chars.as_str()),
        None => trimmed.to_string(),
    }
}

pub fn list_unified_tasks_for_bridge(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    let items = list_tasks(conn, None, None)?;
    let mut out: Vec<Value> = items
        .into_iter()
        .map(|item| {
            let key = item["canonicalKey"].as_str().unwrap_or("").to_string();
            let source_id = item["sourceId"].as_str().unwrap_or("pixiv").to_string();
            let native_id = item["nativeId"].as_str().unwrap_or("").to_string();
            let work_id = native_id.parse::<i64>().unwrap_or(0);
            let state_raw = item["state"].as_str().unwrap_or("QUEUED");
            let status = normalize_bridge_status(state_raw);
            let dl = item["downloadedBytes"].as_i64().unwrap_or(0);
            let tot = item["totalBytes"].as_i64().unwrap_or(0);
            let progress = if status == "completed" {
                1.0
            } else if tot > 0 {
                (dl as f64 / tot as f64).clamp(0.0, 1.0)
            } else {
                0.0
            };
            let dest = item["destFilePath"].as_str().unwrap_or("").to_string();
            json!({
                "taskId": key,
                "canonicalKey": item["canonicalKey"],
                "sourceId": source_id,
                "sourceDisplayName": item["sourceDisplayName"],
                "nativeId": native_id,
                "workId": work_id,
                "title": item["title"],
                "mediaUrl": item["mediaUrl"],
                "destFilePath": dest,
                "outputPath": dest,
                "state": state_raw,
                "status": status,
                "downloadedBytes": dl,
                "totalBytes": tot,
                "progress": progress,
                "errorMessage": item["errorMessage"],
                "downloadedBy": "",
                "tags": [],
                "createdAt": item["createdAt"],
                "updatedAt": item["updatedAt"],
            })
        })
        .collect();

    if let Some(layout) = freya_download_core::active_freya_layout() {
        merge_shared_work_indices_into_bridge_tasks(conn, &layout, &mut out);
    }

    out.sort_by(|a, b| {
        let ta = a["updatedAt"]
            .as_i64()
            .filter(|&v| v > 0)
            .or_else(|| a["createdAt"].as_i64())
            .unwrap_or(0);
        let tb = b["updatedAt"]
            .as_i64()
            .filter(|&v| v > 0)
            .or_else(|| b["createdAt"].as_i64())
            .unwrap_or(0);
        tb.cmp(&ta)
    });
    Ok(out)
}

pub(crate) fn merge_shared_work_indices_into_bridge_tasks(
    conn: &Connection,
    layout: &freya_core::FreyaLayout,
    out: &mut Vec<Value>,
) {
    let mut existing_by_key = std::collections::HashMap::<String, usize>::new();
    for (idx, item) in out.iter().enumerate() {
        if let Some(k) = item["canonicalKey"].as_str() {
            existing_by_key.insert(k.to_ascii_lowercase(), idx);
        }
        let src = item["sourceId"]
            .as_str()
            .unwrap_or("")
            .trim()
            .to_ascii_lowercase();
        let nid = item["nativeId"].as_str().unwrap_or("").trim();
        if !src.is_empty() && !nid.is_empty() {
            existing_by_key.entry(format!("{src}:{nid}")).or_insert(idx);
        }
    }

    let dismissed = load_dismissed_shared_keys(conn);
    for index in freya_download_core::list_all_work_indices(layout) {
        let source_id = index.source.trim().to_ascii_lowercase();
        let work_id_str = index.work_id.trim().to_string();
        if source_id.is_empty() || work_id_str.is_empty() {
            continue;
        }
        let canonical_key = format!("{source_id}:{work_id_str}");
        let meta = index.metadata.as_ref();
        let downloaded_by = meta
            .map(|m| m.downloaded_by.trim().to_string())
            .unwrap_or_default();
        let mut tags = meta.map(|m| m.origin_tags.clone()).unwrap_or_default();
        if downloaded_by.eq_ignore_ascii_case("rossi") && !tags.iter().any(|t| t == "Rossi 下载")
        {
            tags.insert(0, "Rossi 下载".to_string());
        }

        if let Some(&existing_idx) = existing_by_key.get(&canonical_key) {
            if let Some(obj) = out[existing_idx].as_object_mut() {
                if !downloaded_by.is_empty() {
                    obj.insert("downloadedBy".to_string(), json!(downloaded_by));
                }
                if !tags.is_empty() {
                    obj.insert("tags".to_string(), json!(tags));
                }
            }
            continue;
        }

        let latest_asset_ms = index
            .assets
            .values()
            .map(|a| a.updated_at_ms)
            .max()
            .unwrap_or(0);
        let meta_ms = meta.map(|m| m.updated_at_ms).unwrap_or(0);
        let updated_at = latest_asset_ms.max(meta_ms);
        if let Some(&dismissed_at) = dismissed.get(&canonical_key)
            && dismissed_at >= updated_at
        {
            continue;
        }

        let primary_asset = index
            .assets
            .values()
            .find(|a| a.slot == "p0")
            .or_else(|| {
                index
                    .assets
                    .values()
                    .find(|a| a.slot == "ugoira" || a.slot == "video")
            })
            .or_else(|| index.assets.values().next());
        let Some(primary) = primary_asset else {
            continue;
        };
        let total_bytes: i64 = index.assets.values().map(|a| a.size_bytes as i64).sum();
        let title = meta
            .map(|m| m.title.trim())
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| format!("#{work_id_str}"));
        let media_url = primary
            .source_url
            .as_deref()
            .filter(|s| !s.trim().is_empty())
            .or_else(|| {
                meta.map(|m| m.preview_url.as_str())
                    .filter(|s| !s.trim().is_empty())
            })
            .unwrap_or("")
            .to_string();
        let work_id = work_id_str.parse::<i64>().unwrap_or(0);
        let dest = primary.path.clone();
        let source_display_name = pretty_source_display_name(&source_id);

        existing_by_key.insert(canonical_key.clone(), out.len());
        out.push(json!({
            "taskId": canonical_key,
            "canonicalKey": canonical_key,
            "sourceId": source_id,
            "sourceDisplayName": source_display_name,
            "nativeId": work_id_str,
            "workId": work_id,
            "title": title,
            "mediaUrl": media_url,
            "destFilePath": dest,
            "outputPath": dest,
            "state": "COMPLETED",
            "status": "completed",
            "downloadedBytes": total_bytes,
            "totalBytes": total_bytes,
            "progress": 1.0,
            "errorMessage": Value::Null,
            "downloadedBy": downloaded_by,
            "tags": tags,
            "createdAt": updated_at,
            "updatedAt": updated_at,
        }));
    }
}
