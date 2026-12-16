//! 本地待上传变更计数：云同步按钮用「还有多少条没同步」提示用户。

use std::collections::BTreeMap;

use ptilo_contracts::PtiloError;
use rusqlite::Connection;
use serde_json::Value;

use super::sync_snapshot::{
    build_cloud_sync_snapshot_json_with_dict, load_sync_base_snapshot,
    load_sync_local_base_snapshot,
};

const SKIP_KEYS: &[&str] = &[
    "timestamp",
    "settingsUpdatedAt",
    "widgetBoardsUpdatedAt",
    "settingsJson",
];

fn skipped(key: &str) -> bool {
    key.starts_with("__") || SKIP_KEYS.contains(&key)
}

/// 统计当前快照相对上次同步基线的新增 / 删除 / 变更记录数。
///
/// 优先与同步落地后保存的规范化本地基线 `__sync_local_base_snapshot__` 对比，
/// 避免远端兼容字段（`settingsJson`、枚举大小写、未裁剪本地键、重复表域）产生虚假差值；
/// 尚无本地基线时回退到 `__sync_base_snapshot__`，完全无基线时返回 0。
pub fn count_pending_sync_changes(conn: &Connection) -> Result<i64, PtiloError> {
    count_pending_sync_changes_with_dict(conn, None)
}

pub fn count_pending_sync_changes_with_dict(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
) -> Result<i64, PtiloError> {
    let base_raw = match load_sync_local_base_snapshot(conn)? {
        Some(raw) => raw,
        None => match load_sync_base_snapshot(conn)? {
            Some(raw) => raw,
            None => return Ok(0),
        },
    };
    let Ok(base) = serde_json::from_str::<Value>(&base_raw) else {
        return Ok(0);
    };
    let current_raw = build_cloud_sync_snapshot_json_with_dict(conn, dict, 0)?;
    let current: Value = serde_json::from_str(&current_raw).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    Ok(count_changes(&current, &base))
}

fn count_changes(current: &Value, base: &Value) -> i64 {
    let has_preset_collections = current
        .as_object()
        .is_some_and(|m| m.contains_key("presetCollections"));
    count_changes_inner(current, base, has_preset_collections, false)
}

fn count_changes_inner(
    current: &Value,
    base: &Value,
    has_preset_collections: bool,
    in_collections: bool,
) -> i64 {
    match (current, base) {
        (Value::Object(current), Value::Object(base)) => {
            let mut total = 0;
            for (key, value) in current {
                if skipped(key)
                    || (in_collections && has_preset_collections && key == "presetWorks")
                {
                    continue;
                }
                let child_in_collections = key == "collections";
                total += match base.get(key) {
                    Some(previous) if key == "settings" => count_settings_changes(
                        value,
                        previous,
                        current.get("settingsUpdatedAt"),
                        base.get("timestamp").and_then(Value::as_i64),
                    ),
                    Some(previous) => count_changes_inner(
                        value,
                        previous,
                        has_preset_collections,
                        child_in_collections,
                    ),
                    None => 1,
                };
            }
            for key in base.keys() {
                if skipped(key)
                    || (in_collections && has_preset_collections && key == "presetWorks")
                    || current.contains_key(key)
                {
                    continue;
                }
                total += 1;
            }
            total
        }
        (Value::Array(current), Value::Array(base)) => count_array_changes(current, base),
        _ => i64::from(current != base),
    }
}

/// Older remote baselines can omit local-only settings that were already present
/// when that baseline was captured. Count an absent key only when its recorded
/// update time is newer than the baseline. Missing timestamps remain pending so
/// this compatibility rule cannot hide an untracked write.
fn count_settings_changes(
    current: &Value,
    base: &Value,
    current_updated_at: Option<&Value>,
    base_timestamp: Option<i64>,
) -> i64 {
    let (Some(current), Some(base)) = (current.as_object(), base.as_object()) else {
        return i64::from(current != base);
    };
    let updated_at = current_updated_at.and_then(Value::as_object);
    let mut total = 0;
    for (key, value) in current {
        match base.get(key) {
            Some(previous) => total += i64::from(value != previous),
            None => {
                let timestamp = updated_at
                    .and_then(|map| map.get(key))
                    .and_then(Value::as_i64);
                if base_timestamp
                    .zip(timestamp)
                    .is_none_or(|(base, changed)| changed > base)
                {
                    total += 1;
                }
            }
        }
    }
    total
        + base
            .keys()
            .filter(|key| !current.contains_key(*key))
            .count() as i64
}

fn count_array_changes(current: &[Value], base: &[Value]) -> i64 {
    if let (Some(current_index), Some(base_index)) = (identity_index(current), identity_index(base))
    {
        let mut total = 0;
        for (identity, value) in &current_index {
            match base_index.get(identity) {
                Some(previous) if previous == value => {}
                Some(_) => total += 1,
                None => total += 1,
            }
        }
        for identity in base_index.keys() {
            if !current_index.contains_key(identity) {
                total += 1;
            }
        }
        return total;
    }
    let mut remaining: Vec<&Value> = base.iter().collect();
    let mut total = 0;
    for value in current {
        match remaining.iter().position(|previous| *previous == value) {
            Some(index) => {
                remaining.remove(index);
            }
            None => total += 1,
        }
    }
    total + remaining.len() as i64
}

fn identity_index(items: &[Value]) -> Option<BTreeMap<String, Value>> {
    if items.is_empty() {
        return Some(BTreeMap::new());
    }
    let mut index = BTreeMap::new();
    for item in items {
        index.insert(identity_of(item)?, item.clone());
    }
    Some(index)
}

fn identity_of(value: &Value) -> Option<String> {
    let object = value.as_object()?;
    let part = |key: &str| {
        object.get(key).map(|value| match value {
            Value::String(text) => text.clone(),
            other => other.to_string(),
        })
    };
    if let (Some(ns), Some(raw)) = (part("siteNamespace"), part("rawTag")) {
        return Some(format!(
            "dict_ovr:{ns}:{}:{raw}:{}",
            part("subScope").unwrap_or_default(),
            part("locale").unwrap_or_default()
        ));
    }
    if let (Some(ns), Some(alias)) = (part("siteNamespace"), part("alias")) {
        return Some(format!(
            "dict_alias:{ns}:{}:{alias}:{}",
            part("subScope").unwrap_or_default(),
            part("locale").unwrap_or_default()
        ));
    }
    if let (Some(st), Some(sk), Some(eid)) =
        (part("subjectType"), part("subjectKey"), part("emojiId"))
    {
        return Some(format!("reaction:{st}:{sk}:{eid}"));
    }
    if let Some(eid) = part("emojiId") {
        return Some(format!("emoji:{eid}"));
    }
    if let Some(vid) = part("viewId") {
        return Some(format!("saved_view:{vid}"));
    }
    if object.contains_key("explicitKeep")
        && let (Some(src), Some(nid)) = (part("sourceId"), part("nativeId"))
    {
        return Some(format!(
            "keep_flag:{}:{src}:{nid}",
            part("accountId").unwrap_or_default()
        ));
    }
    if let (Some(src), Some(work), Some(tag)) = (part("sourceId"), part("workId"), part("tag")) {
        return Some(format!(
            "local_tag:{src}:{}:{work}:{tag}",
            part("service").unwrap_or_default()
        ));
    }
    if let Some(work) = part("workId") {
        return Some(format!(
            "work:{work}:{}",
            part("workType").unwrap_or_default()
        ));
    }
    if let Some(illust) = part("illustId") {
        return Some(format!(
            "illust:{}:{}:{illust}",
            part("accountId").unwrap_or_default(),
            part("sourceId").unwrap_or_default()
        ));
    }
    if let Some(native) = part("nativeId") {
        return Some(format!(
            "native:{}:{}:{native}",
            part("accountId").unwrap_or_default(),
            part("sourceId").unwrap_or_default()
        ));
    }
    if let Some(term) = part("term") {
        return Some(format!(
            "term:{}:{}:{}",
            part("providerId").unwrap_or_default(),
            part("isPinned").unwrap_or_default(),
            term
        ));
    }
    for key in [
        "canonicalKey",
        "id",
        "providerId",
        "tagName",
        "userId",
        "presetId",
        "bookmarkId",
        "highlightId",
        "key",
    ] {
        if let Some(value) = part(key) {
            return Some(format!("{key}:{value}"));
        }
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn counts_objects_arrays_and_identity_records() {
        let base = json!({
            "timestamp": 1,
            "settings": {"a": "1", "b": "2"},
            "history": [
                {"workId": 1, "workType": "illust", "title": "old"},
                {"workId": 2, "workType": "illust", "title": "keep"}
            ],
            "mutes": {"tags": [{"tagName": "x"}]}
        });
        let current = json!({
            "timestamp": 999,
            "settings": {"a": "1", "b": "changed", "c": "new"},
            "history": [
                {"workId": 1, "workType": "illust", "title": "new"},
                {"workId": 2, "workType": "illust", "title": "keep"},
                {"workId": 3, "workType": "novel", "title": "added"}
            ],
            "mutes": {"tags": [{"tagName": "y"}]}
        });
        // b 变更 + c 新增 + work 1 变更 + work 3 新增 + tag x 删除 + tag y 新增 = 6
        assert_eq!(count_changes(&current, &base), 6);
    }

    #[test]
    fn ignores_timestamp_only_differences() {
        let base = json!({"timestamp": 1, "settings": {"a": "1"}});
        let current = json!({"timestamp": 2, "settings": {"a": "1"}});
        assert_eq!(count_changes(&current, &base), 0);
    }
}
