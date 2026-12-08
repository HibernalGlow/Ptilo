use std::collections::BTreeMap;

use serde_json::{Map, Value, json};
use sha2::{Digest, Sha256};

use super::{APPLY_KEY, Result, SCOPE_KEY, invalid};

const BUCKETS: usize = 32;
pub(super) const SLOTS: usize = BUCKETS + 1;
pub(super) const PART_LIMIT: usize = 8 * 1024 * 1024;
pub(super) const TOTAL_LIMIT: usize = 64 * 1024 * 1024;
const MARK_FIELDS: &[&str] = &[
    "statuses",
    "seenPages",
    "ignoreBookmarkRead",
    "novelStatuses",
    "novelSeenPages",
    "novelIgnoreBookmarkRead",
    "resetTombstones",
];

pub(super) fn hash(bytes: &[u8]) -> String {
    hex::encode(Sha256::digest(bytes))
}

fn slot(key: &str) -> usize {
    usize::from(Sha256::digest(key.as_bytes())[0]) % BUCKETS + 1
}

fn history_key(row: &Value) -> Result<(&str, i64)> {
    let id = row["workId"]
        .as_i64()
        .ok_or_else(|| invalid("invalid history work ID"))?;
    Ok((row["workType"].as_str().unwrap_or("illust"), id))
}

pub(super) fn normalize_legacy_history(history: &mut Value) -> Result<()> {
    let rows = history
        .as_array_mut()
        .ok_or_else(|| invalid("invalid legacy history"))?;
    for row in rows {
        let (kind, id) = history_key(row)?;
        *row = json!({
            "workId": id,
            "workType": kind,
            "title": row["title"].as_str().unwrap_or_default(),
            "authorId": row["authorId"].as_i64().unwrap_or_default(),
            "authorName": row["authorName"].as_str().unwrap_or_default(),
            "coverUrl": row["coverUrl"].as_str().unwrap_or_default(),
            "pageCount": row["pageCount"].as_i64().unwrap_or(1),
            "visitedAt": row["visitedAt"].as_i64().unwrap_or_default(),
        });
    }
    *history = merge_legacy_history(&Value::Null, history)?;
    Ok(())
}

pub(super) fn merge_legacy_history(local: &Value, remote: &Value) -> Result<Value> {
    let mut by_work = BTreeMap::new();
    for row in [remote, local]
        .into_iter()
        .flat_map(|items| items.as_array().into_iter().flatten())
    {
        let key = history_key(row)?;
        let score = |row: &Value| (row["visitedAt"].as_i64(), row["pageCount"].as_i64());
        by_work
            .entry(key)
            .and_modify(|old: &mut &Value| {
                if score(row) >= score(old) {
                    *old = row;
                }
            })
            .or_insert(row);
    }
    let mut history = json!({"history": by_work.into_values().collect::<Vec<_>>()});
    sort_history(&mut history);
    Ok(history.as_object_mut().unwrap().remove("history").unwrap())
}

pub(super) struct Part {
    pub hash: String,
    pub clear: Vec<u8>,
}

impl Part {
    fn new(value: &Value) -> Result<Self> {
        let clear = serde_json::to_vec(value).map_err(|e| invalid(e.to_string()))?;
        if clear.len() > PART_LIMIT {
            return Err(invalid("sync chunk exceeds its size limit"));
        }
        Ok(Self {
            hash: hash(&clear),
            clear,
        })
    }
}

/// Keep scalars and small domains in slot zero. Large history and recall maps
/// are bucketed by stable work identity, so adding an item never shifts others.
pub(super) fn encode(snapshot: &Value) -> Result<Vec<Option<Part>>> {
    let mut root = snapshot
        .as_object()
        .cloned()
        .ok_or_else(|| invalid("invalid snapshot"))?;
    root.remove("timestamp");
    root.remove(SCOPE_KEY);
    root.remove(APPLY_KEY);
    let mut shards: Vec<Value> = (0..SLOTS).map(|_| json!({})).collect();
    if let Some(Value::Array(history)) = root.get_mut("history") {
        let mut items = BTreeMap::new();
        for row in std::mem::take(history) {
            let (kind, id) = history_key(&row)?;
            let key = format!("{kind}:{id}");
            if items.insert(key, row).is_some() {
                return Err(invalid("duplicate history work"));
            }
        }
        for (key, row) in items {
            let value = &mut shards[slot(&key)];
            let arr = value
                .as_object_mut()
                .unwrap()
                .entry("history")
                .or_insert(json!([]));
            arr.as_array_mut().unwrap().push(row);
        }
    }
    if let Some(accounts) = root
        .get_mut("quickReviewStates")
        .and_then(Value::as_object_mut)
    {
        for (account, state) in accounts {
            for &field in MARK_FIELDS {
                if let Some(marks) = state.get_mut(field).and_then(Value::as_object_mut) {
                    for (id, value) in std::mem::take(marks) {
                        shards[slot(&id)]["quickReviewStates"][account.as_str()][field][&id] =
                            value;
                    }
                }
            }
        }
    }
    shards[0] = Value::Object(root);
    let mut total = 0usize;
    shards
        .iter()
        .enumerate()
        .map(|(index, value)| {
            if index != 0 && value.as_object().is_some_and(Map::is_empty) {
                return Ok(None);
            }
            let p = Part::new(value)?;
            total += p.clear.len();
            if total > TOTAL_LIMIT {
                return Err(invalid("sync snapshot exceeds its total size limit"));
            }
            Ok(Some(p))
        })
        .collect()
}

pub(super) fn ids(parts: &[Option<Part>]) -> Vec<Option<String>> {
    parts
        .iter()
        .map(|p| p.as_ref().map(|p| p.hash.clone()))
        .collect()
}

fn decode(raw: &[u8]) -> Result<Map<String, Value>> {
    serde_json::from_slice(raw).map_err(|e| invalid(e.to_string()))
}

pub(super) fn assemble(parts: &[Option<&[u8]>], timestamp: i64) -> Result<Value> {
    let mut root = decode(parts[0].ok_or_else(|| invalid("missing root chunk"))?)?;
    for (index, part) in parts.iter().enumerate().skip(1) {
        let Some(part) = part else { continue };
        let shard = decode(part)?;
        if let Some(Value::Array(entries)) = shard.get("history") {
            let rows = root
                .get_mut("history")
                .and_then(Value::as_array_mut)
                .ok_or_else(|| invalid("unexpected history chunk"))?;
            for row in entries {
                let (kind, id) = history_key(row)?;
                if slot(&format!("{kind}:{id}")) != index {
                    return Err(invalid("history record in wrong chunk"));
                }
                rows.push(row.clone());
            }
        }
        if let Some(Value::Object(accounts)) = shard.get("quickReviewStates") {
            for (account, state) in accounts {
                for &field in MARK_FIELDS {
                    if let Some(Value::Object(marks)) = state.get(field) {
                        let target = root
                            .get_mut("quickReviewStates")
                            .and_then(|v| v.get_mut(account))
                            .and_then(|v| v.get_mut(field))
                            .and_then(Value::as_object_mut)
                            .ok_or_else(|| invalid("unexpected review chunk"))?;
                        for (id, value) in marks {
                            if slot(id) != index
                                || target.insert(id.clone(), value.clone()).is_some()
                            {
                                return Err(invalid("invalid review chunk membership"));
                            }
                        }
                    }
                }
            }
        }
    }
    root.insert("timestamp".into(), json!(timestamp));
    let mut snapshot = Value::Object(root);
    sort_history(&mut snapshot);
    Ok(snapshot)
}

pub(super) fn sort_history(snapshot: &mut Value) {
    if let Some(rows) = snapshot.get_mut("history").and_then(Value::as_array_mut) {
        rows.sort_by(|a, b| {
            b["visitedAt"]
                .as_i64()
                .cmp(&a["visitedAt"].as_i64())
                .then_with(|| b["workId"].as_i64().cmp(&a["workId"].as_i64()))
                .then_with(|| b["workType"].as_str().cmp(&a["workType"].as_str()))
        });
    }
}
