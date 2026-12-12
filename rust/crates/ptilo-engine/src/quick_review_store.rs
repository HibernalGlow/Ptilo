//! QuickReview batch state machine (Rust single source of truth).
//!
//! Ports Ptilo `QuickReviewStore` / `QuickReviewActivityStore` batch semantics onto the
//! existing per-account snapshot stored by `quick_review.save` (`ptilo_kv_blob`,
//! namespaces `quick_review_primary` / `quick_review_backup`). The snapshot is edited as
//! JSON in place so unknown fields survive and no user data migration is required.

mod quick_review_history;
mod quick_review_import;

pub use quick_review_import::import_read_marks;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Map, Value, json};

pub const MAX_BATCH_HISTORY: usize = 20;
const MAX_UNDO: usize = 200;
const NS_PRIMARY: &str = "quick_review_primary";
const NS_BACKUP: &str = "quick_review_backup";
pub const EMPTY_SOURCE_MESSAGE: &str = "所选来源没有符合设置的作品。可以更换来源或调整已读过滤。";
const STATES: &[&str] = &["unread", "viewed", "read", "skipped"];

pub const QUICK_REVIEW_STORE_METHODS: &[&str] = &[
    "quick_review.page_state",
    "quick_review.history_page",
    "quick_review.start_batch",
    "quick_review.previous_batch",
    "quick_review.next_saved_batch",
    "quick_review.end_batch",
    "quick_review.mark",
    "quick_review.mark_batch_read",
    "quick_review.undo",
    "quick_review.save_viewport",
    "quick_review.save_preferences",
];

fn sql_err(e: rusqlite::Error) -> PtiloError {
    PtiloError::Internal {
        message: e.to_string(),
    }
}

fn get_blob(conn: &Connection, ns: &str, key: &str) -> Result<Option<String>, PtiloError> {
    conn.query_row(
        "SELECT value FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
        params![ns, key],
        |r| r.get(0),
    )
    .optional()
    .map_err(sql_err)
}

fn upsert_blob(
    conn: &Connection,
    ns: &str,
    key: &str,
    val: &str,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES (?1,?2,?3,?4);",
        params![ns, key, val, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn parse_obj(raw: Option<String>) -> Option<Map<String, Value>> {
    raw.and_then(|s| serde_json::from_str::<Value>(&s).ok())
        .and_then(|v| match v {
            Value::Object(m) => Some(m),
            _ => None,
        })
}

fn load_state(conn: &Connection, aid: i64) -> Result<Map<String, Value>, PtiloError> {
    let key = aid.to_string();
    let mut m = match parse_obj(get_blob(conn, NS_PRIMARY, &key)?) {
        Some(m) => m,
        None => parse_obj(get_blob(conn, NS_BACKUP, &key)?).unwrap_or_default(),
    };
    m.insert("accountId".into(), json!(aid));
    for (k, d) in [
        ("batchSeq", json!(0)),
        ("batchHistoryIndex", json!(-1)),
        ("preferences", json!({})),
        ("batchHistory", json!([])),
        ("statuses", json!({})),
        ("seenPages", json!({})),
        ("novelStatuses", json!({})),
        ("novelSeenPages", json!({})),
        ("ignoreBookmarkRead", json!({})),
        ("novelIgnoreBookmarkRead", json!({})),
        ("undoStack", json!([])),
        ("resetTombstones", json!({})),
    ] {
        let ok = match m.get(k) {
            Some(v) => match &d {
                Value::Object(_) => v.is_object(),
                Value::Array(_) => v.is_array(),
                _ => v.is_number(),
            },
            None => false,
        };
        if !ok {
            m.insert(k.into(), d);
        }
    }
    apply_legacy_preferences(conn, &mut m);
    Ok(m)
}

// The old Flutter settings pane wrote these global keys, whereas the review
// engine has always used per-account preferences. Explicit account choices
// take precedence; legacy values only seed fields this account never saved.
pub(crate) fn apply_legacy_preferences(conn: &Connection, state: &mut Map<String, Value>) {
    use crate::settings_compat::read_string_setting;
    let read = |key| read_string_setting(conn, key, "");
    let source = match read("quickReview.source").to_ascii_lowercase().as_str() {
        "following" => Some("following"),
        "bookmarks" => Some("bookmarks"),
        "history" => Some("history"),
        "bookmarks_and_history" | "both" => Some("both"),
        _ => None,
    };
    let media = match read("quickReview.mediaType").to_ascii_lowercase().as_str() {
        "illustrations" => Some("illustrations"),
        "novels" => Some("novels"),
        "both" => Some("both"),
        _ => None,
    };
    let read_bool = |key| match read(key).to_ascii_lowercase().as_str() {
        "true" | "1" => Some(true),
        "false" | "0" => Some(false),
        _ => None,
    };
    let legacy = [
        ("source", source.map(|v| json!(v))),
        ("media", media.map(|v| json!(v))),
        (
            "filterRead",
            read_bool("quickReview.filterRead").map(|v| json!(v)),
        ),
        (
            "openDetailOnImageTap",
            read_bool("quickReview.openDetailOnTap").map(|v| json!(v)),
        ),
    ];
    if legacy.iter().all(|(_, value)| value.is_none()) {
        return;
    }
    let preferences = state.entry("preferences").or_insert_with(|| json!({}));
    if !preferences.is_object() {
        *preferences = json!({});
    }
    let prefs = preferences.as_object_mut().expect("preferences object");
    for (key, value) in legacy {
        if let Some(value) = value {
            prefs.entry(key).or_insert(value);
        }
    }
}

fn save_state(
    conn: &Connection,
    aid: i64,
    m: &Map<String, Value>,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let key = aid.to_string();
    if let Some(prev) = get_blob(conn, NS_PRIMARY, &key)?
        && serde_json::from_str::<Value>(&prev).is_ok()
    {
        upsert_blob(conn, NS_BACKUP, &key, &prev, now_ms)?;
    }
    let encoded = serde_json::to_string(m).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    upsert_blob(conn, NS_PRIMARY, &key, &encoded, now_ms)
}

fn index(m: &Map<String, Value>) -> i64 {
    m.get("batchHistoryIndex")
        .and_then(Value::as_i64)
        .unwrap_or(-1)
}

fn history(m: &Map<String, Value>) -> &Vec<Value> {
    static EMPTY: Vec<Value> = Vec::new();
    m.get("batchHistory")
        .and_then(Value::as_array)
        .unwrap_or(&EMPTY)
}

fn current_batch(m: &Map<String, Value>) -> Option<&Value> {
    let i = index(m);
    if i < 0 {
        return None;
    }
    history(m).get(i as usize)
}

fn pref<'a>(m: &'a Map<String, Value>, k: &str) -> Option<&'a Value> {
    m.get("preferences").and_then(|p| p.get(k))
}

fn pref_bool(m: &Map<String, Value>, k: &str, d: bool) -> bool {
    pref(m, k).and_then(Value::as_bool).unwrap_or(d)
}

pub(crate) fn batch_limit(m: &Map<String, Value>) -> usize {
    match pref(m, "batchSize").and_then(Value::as_i64).unwrap_or(100) {
        0 => usize::MAX,
        n if n < 1 => 1,
        n => n as usize,
    }
}

fn status_of<'a>(m: &'a Map<String, Value>, key: &str) -> &'a str {
    m.get("statuses")
        .and_then(|s| s.get(key))
        .and_then(Value::as_str)
        .unwrap_or("unread")
}

pub(crate) fn candidate_id(v: &Value) -> Option<String> {
    let raw = match v {
        Value::String(s) => s.trim().to_string(),
        Value::Number(n) => n.to_string(),
        Value::Object(o) => {
            return o
                .get("workId")
                .or_else(|| o.get("id"))
                .and_then(candidate_id);
        }
        _ => return None,
    };
    (!raw.is_empty()).then_some(raw)
}

fn batch_ids(batch: &Value) -> Vec<String> {
    batch
        .get("workIds")
        .and_then(Value::as_array)
        .map(|a| a.iter().filter_map(candidate_id).collect())
        .unwrap_or_default()
}

fn candidate_meta(v: &Value) -> (usize, bool) {
    let Some(obj) = v.as_object() else {
        return (1, false);
    };
    let page_count = obj
        .get("pageCount")
        .or_else(|| obj.get("page_count"))
        .and_then(Value::as_u64)
        .unwrap_or(1)
        .max(1) as usize;
    let is_bookmarked = obj
        .get("isBookmarked")
        .or_else(|| obj.get("is_bookmarked"))
        .and_then(Value::as_bool)
        .unwrap_or(false);
    (page_count, is_bookmarked)
}

fn is_filtered_read(
    m: &Map<String, Value>,
    id: &str,
    page_count: usize,
    is_bookmarked: bool,
    include_partial: bool,
) -> bool {
    let st = status_of(m, id);
    if st == "skipped" || st == "read" {
        return true;
    }
    let ignore_bm = m
        .get("ignoreBookmarkRead")
        .and_then(|v| v.get(id))
        .and_then(Value::as_bool)
        .unwrap_or(false);
    // Explicit unread decisions override legacy seen pages and bookmark inference.
    if st == "unread" && m.get("resetTombstones").and_then(|v| v.get(id)).is_some() {
        return false;
    }
    let mut effective_seen: std::collections::HashSet<usize> = m
        .get("seenPages")
        .and_then(|v| v.get(id))
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_u64)
                .map(|p| p as usize)
                .collect()
        })
        .unwrap_or_default();
    if st == "viewed" && effective_seen.is_empty() {
        effective_seen.insert(0);
    }
    if is_bookmarked && !ignore_bm {
        effective_seen.insert(0);
    }
    if !include_partial && effective_seen.contains(&0) {
        return true;
    }
    let total = page_count.max(1);
    (0..total).all(|p| effective_seen.contains(&p))
}

pub(crate) fn candidate_accepted(m: &Map<String, Value>, candidate: &Value, id: &str) -> bool {
    let (page_count, bookmarked) = candidate_meta(candidate);
    status_of(m, id) != "skipped"
        && (!pref_bool(m, "filterRead", true)
            || !is_filtered_read(
                m,
                id,
                page_count,
                bookmarked,
                pref_bool(m, "includePartialImages", true),
            ))
}

pub(crate) fn offered_ids(
    m: &Map<String, Value>,
    source: &str,
) -> std::collections::HashSet<String> {
    if let Some(ids) = m.get("sourceOfferedIds").and_then(Value::as_array) {
        return ids.iter().filter_map(candidate_id).collect();
    }
    // Snapshots created before tracking used saved batches only.
    history(m)
        .iter()
        .filter(|b| b["source"].as_str().is_none_or(|s| s == source))
        .flat_map(batch_ids)
        .collect()
}

fn start_batch(m: &mut Map<String, Value>, candidates: &[Value], params: &Value) -> bool {
    let lim = batch_limit(m);
    let mut seen = std::collections::HashSet::new();
    let mut ids = Vec::new();
    for c in candidates {
        let Some(id) = candidate_id(c) else { continue };
        if !seen.insert(id.clone()) {
            continue;
        }
        if !candidate_accepted(m, c, &id) {
            continue;
        }
        ids.push(id);
        if ids.len() >= lim {
            break;
        }
    }
    if ids.is_empty() {
        return false;
    }
    let seq = m.get("batchSeq").and_then(Value::as_i64).unwrap_or(0) + 1;
    let source = params
        .get("source")
        .or_else(|| pref(m, "source"))
        .cloned()
        .unwrap_or_else(|| json!("following"));
    if params["trackSource"].as_bool() == Some(true) {
        let mut offered = std::collections::BTreeSet::new();
        if params["continueSource"].as_bool() == Some(true) {
            offered.extend(offered_ids(m, source.as_str().unwrap_or("following")));
        }
        offered.extend(ids.iter().cloned());
        m.insert("sourceOfferedIds".into(), json!(offered));
    }
    let media = pref(m, "media")
        .cloned()
        .unwrap_or_else(|| json!("illustrations"));
    let idx = index(m);
    let hist = m
        .get_mut("batchHistory")
        .and_then(Value::as_array_mut)
        .expect("shape");
    if idx >= 0 && (idx as usize) + 1 < hist.len() {
        hist.truncate(idx as usize + 1);
    }
    hist.push(json!({
        "id": format!("qr-batch-{seq}"),
        "workIds": ids,
        "source": source,
        "media": media,
        "currentIndex": 0,
        "scrollIndex": 0,
        "scrollOffset": 0,
    }));
    if hist.len() > MAX_BATCH_HISTORY {
        let trim = hist.len() - MAX_BATCH_HISTORY;
        hist.drain(0..trim);
    }
    let new_idx = hist.len() as i64 - 1;
    m.insert("batchSeq".into(), json!(seq));
    m.insert("batchHistoryIndex".into(), json!(new_idx));
    true
}

fn push_undo(m: &mut Map<String, Value>, wid: &str, prev: &str) {
    let undo = m
        .get_mut("undoStack")
        .and_then(Value::as_array_mut)
        .expect("shape");
    undo.push(json!({ "workId": wid, "prev": prev }));
    if undo.len() > MAX_UNDO {
        let trim = undo.len() - MAX_UNDO;
        undo.drain(0..trim);
    }
}

fn set_status(m: &mut Map<String, Value>, wid: &str, st: &str) {
    m.get_mut("statuses")
        .and_then(Value::as_object_mut)
        .expect("shape")
        .insert(wid.into(), json!(st));
}

fn reviewed_count(m: &Map<String, Value>) -> usize {
    current_batch(m)
        .map(|b| {
            batch_ids(b)
                .iter()
                .filter(|id| status_of(m, id) != "unread")
                .count()
        })
        .unwrap_or(0)
}

fn page_state(m: &Map<String, Value>) -> Value {
    let idx = index(m);
    let len = history(m).len() as i64;
    json!({
        "accountId": m.get("accountId").cloned().unwrap_or(json!(0)),
        "preferences": m.get("preferences").cloned().unwrap_or(json!({})),
        "currentBatch": current_batch(m).cloned(),
        "batchIndex": if idx >= 0 { idx + 1 } else { 0 },
        "batchHistoryCount": len,
        "canGoPreviousBatch": idx > 0,
        "canGoNextSavedBatch": idx >= 0 && idx < len - 1,
        "reviewedCount": reviewed_count(m),
        "canUndo": m.get("undoStack").and_then(Value::as_array).is_some_and(|u| !u.is_empty()),
        "error": Value::Null,
    })
}

pub fn try_dispatch_quick_review_store(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    if !QUICK_REVIEW_STORE_METHODS.contains(&method) {
        return Ok(None);
    }
    if method == "quick_review.history_page" {
        return quick_review_history::page(conn, &params["cursor"]).map(Some);
    }
    let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
    let mut m = load_state(conn, aid)?;
    let mut changed = false;
    let mut error: Option<&str> = None;
    let mut extra = Map::new();

    match method {
        "quick_review.page_state" => {}
        "quick_review.start_batch" => {
            let cands = params
                .get("candidates")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let stale = [
                ("expectedPreferences", "preferences"),
                ("expectedBatchSeq", "batchSeq"),
                ("expectedBatchIndex", "batchHistoryIndex"),
            ]
            .iter()
            .any(|(input, key)| {
                params
                    .get(input)
                    .is_some_and(|expected| m.get(*key) != Some(expected))
            });
            if !stale {
                changed = start_batch(&mut m, &cands, params);
                if !changed {
                    error = Some(EMPTY_SOURCE_MESSAGE);
                }
            }
        }
        "quick_review.previous_batch" => {
            let i = index(&m);
            if i > 0 {
                m.insert("batchHistoryIndex".into(), json!(i - 1));
                changed = true;
            }
        }
        "quick_review.next_saved_batch" => {
            let i = index(&m);
            let advanced = i >= 0 && i < history(&m).len() as i64 - 1;
            if advanced {
                m.insert("batchHistoryIndex".into(), json!(i + 1));
                changed = true;
            }
            extra.insert("advanced".into(), json!(advanced));
        }
        "quick_review.end_batch" => {
            m.insert("batchHistoryIndex".into(), json!(-1));
            changed = true;
        }
        "quick_review.mark" => {
            let wid = params.get("workId").and_then(candidate_id).ok_or_else(|| {
                PtiloError::InvalidArgument {
                    message: "missing workId".into(),
                }
            })?;
            let st = params.get("status").and_then(Value::as_str).unwrap_or("");
            if !STATES.contains(&st) {
                return Err(PtiloError::InvalidArgument {
                    message: format!("invalid status: {st}"),
                });
            }
            let prev = status_of(&m, &wid).to_string();
            if prev != st {
                push_undo(&mut m, &wid, &prev);
                set_status(&mut m, &wid, st);
                changed = true;
            }
        }
        "quick_review.mark_batch_read" => {
            let ids = current_batch(&m).map(batch_ids).unwrap_or_default();
            let mut n = 0;
            for id in ids {
                let st = status_of(&m, &id);
                if st != "skipped" && st != "read" {
                    set_status(&mut m, &id, "read");
                    n += 1;
                }
            }
            changed = n > 0;
            extra.insert("marked".into(), json!(n));
        }
        "quick_review.undo" => {
            let last = m
                .get_mut("undoStack")
                .and_then(Value::as_array_mut)
                .and_then(Vec::pop);
            let undone = match last {
                Some(u) => match (
                    u.get("workId").and_then(candidate_id),
                    u.get("prev").and_then(Value::as_str),
                ) {
                    (Some(wid), Some(prev)) if STATES.contains(&prev) => {
                        set_status(&mut m, &wid, prev);
                        true
                    }
                    _ => false,
                },
                None => false,
            };
            changed = undone || changed;
            if !undone && m.get("undoStack").and_then(Value::as_array).is_some() {
                // popped a malformed entry: persist its removal
                changed = true;
            }
            extra.insert("undone".into(), json!(undone));
        }
        "quick_review.save_viewport" => {
            let target = params.get("batchId").and_then(Value::as_str).unwrap_or("");
            let i = index(&m);
            let matches = current_batch(&m)
                .and_then(|b| b.get("id"))
                .and_then(Value::as_str)
                == Some(target);
            if matches && !target.is_empty() {
                let hist = m
                    .get_mut("batchHistory")
                    .and_then(Value::as_array_mut)
                    .expect("shape");
                if let Some(b) = hist.get_mut(i as usize).and_then(Value::as_object_mut) {
                    for k in ["scrollIndex", "scrollOffset", "currentIndex"] {
                        if let Some(v) = params.get(k).and_then(Value::as_i64) {
                            if b.get(k).and_then(Value::as_i64) != Some(v) {
                                b.insert(k.into(), json!(v.max(0)));
                                changed = true;
                            }
                        }
                    }
                }
            }
            extra.insert("applied".into(), json!(matches));
        }
        "quick_review.save_preferences" => {
            let next = params
                .get("preferences")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let previous = m
                .get("preferences")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut merged = previous.clone();
            for (k, v) in next {
                merged.insert(k, v);
            }
            if let Some(n) = merged.get("batchSize").and_then(Value::as_i64) {
                merged.insert("batchSize".into(), json!(n.max(0)));
            }
            if previous != merged {
                let changes_candidates = [
                    "source",
                    "media",
                    "batchSize",
                    "filterRead",
                    "includePartialImages",
                ]
                .iter()
                .any(|key| previous.get(*key) != merged.get(*key));
                m.insert("preferences".into(), Value::Object(merged));
                if changes_candidates {
                    m.remove("sourceOfferedIds");
                    m.insert("batchHistory".into(), json!([]));
                    m.insert("batchHistoryIndex".into(), json!(-1));
                }
                changed = true;
            }
        }
        _ => unreachable!(),
    }

    if changed {
        m.insert("updatedAt".into(), json!(now_ms));
        save_state(conn, aid, &m, now_ms)?;
    }
    let mut data = page_state(&m);
    if let Some(obj) = data.as_object_mut() {
        obj.insert("error".into(), error.map_or(Value::Null, |e| json!(e)));
        obj.insert("changed".into(), json!(changed));
        obj.extend(extra);
        if params
            .get("includeState")
            .and_then(Value::as_bool)
            .unwrap_or(false)
        {
            obj.insert("state".into(), Value::Object(m));
        }
    }
    Ok(Some(json!({ "ok": true, "data": data })))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn mem_conn() -> Connection {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(
            "CREATE TABLE ptilo_kv_blob (namespace TEXT NOT NULL, key TEXT NOT NULL, value TEXT NOT NULL, updatedAt INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(namespace, key));",
        )
        .unwrap();
        conn
    }

    fn call(conn: &Connection, method: &str, p: Value) -> Value {
        try_dispatch_quick_review_store(conn, method, &p, 1000)
            .unwrap()
            .unwrap()["data"]
            .clone()
    }

    #[test]
    fn start_filters_read_dedups_and_respects_limit() {
        let c = mem_conn();
        call(
            &c,
            "quick_review.save_preferences",
            json!({"accountId":1,"preferences":{"batchSize":2}}),
        );
        call(
            &c,
            "quick_review.mark",
            json!({"accountId":1,"workId":"a","status":"read"}),
        );
        let d = call(
            &c,
            "quick_review.start_batch",
            json!({"accountId":1,"candidates":["a","b","b",{"id":3},"d"]}),
        );
        assert_eq!(d["currentBatch"]["workIds"], json!(["b", "3"]));
        assert_eq!(d["batchIndex"], json!(1));
        assert!(d["error"].is_null());
    }

    #[test]
    fn legacy_settings_seed_missing_fields_in_engine_and_ui_without_overriding_account_edits() {
        let c = mem_conn();
        c.execute_batch(
            "CREATE TABLE ptilo_settings_kv (key TEXT PRIMARY KEY, value TEXT, updatedAt INTEGER);
             INSERT INTO ptilo_settings_kv VALUES
               ('quickReview.source', 'BOOKMARKS_AND_HISTORY', 1),
               ('quickReview.mediaType', 'BOTH', 1),
               ('quickReview.filterRead', 'false', 1),
               ('quickReview.openDetailOnTap', '0', 1);",
        )
        .unwrap();
        let query = json!({"accountId": 1});
        let prefs = json!({"source": "both", "media": "both", "filterRead": false,
                           "openDetailOnImageTap": false});
        let loaded = || {
            crate::desktop_storage_ext::try_dispatch_desktop_storage_ext(
                &c,
                "quick_review.load",
                &query,
                1000,
            )
            .unwrap()
            .unwrap()["data"]["state"]["preferences"]
                .clone()
        };
        assert_eq!(loaded(), prefs);
        assert_eq!(
            call(&c, "quick_review.page_state", query.clone())["preferences"],
            prefs
        );
        call(
            &c,
            "quick_review.save_preferences",
            json!({"accountId": 1,
            "preferences": {"source": "bookmarks", "filterRead": true}}),
        );
        c.execute(
            "UPDATE ptilo_settings_kv SET value = 'HISTORY' WHERE key = 'quickReview.source'",
            [],
        )
        .unwrap();
        assert_eq!(
            loaded(),
            json!({"source": "bookmarks", "media": "both", "filterRead": true,
                                  "openDetailOnImageTap": false})
        );
        assert_eq!(
            call(&c, "quick_review.page_state", json!({"accountId": 2}))["preferences"]["source"],
            "history"
        );
    }

    #[test]
    fn image_tap_preference_updates_without_discarding_active_batch() {
        let c = mem_conn();
        let batch = call(
            &c,
            "quick_review.start_batch",
            json!({"accountId": 1, "candidates": ["a", "b"]}),
        );
        let saved = call(
            &c,
            "quick_review.save_preferences",
            json!({"accountId": 1,
            "preferences": {"openDetailOnImageTap": false}}),
        );
        assert_eq!(saved["currentBatch"], batch["currentBatch"]);
        assert_eq!(saved["preferences"]["openDetailOnImageTap"], false);
    }

    #[test]
    fn empty_candidates_do_not_create_batch() {
        let c = mem_conn();
        let d = call(
            &c,
            "quick_review.start_batch",
            json!({"accountId":1,"candidates":[]}),
        );
        assert_eq!(d["error"], json!(EMPTY_SOURCE_MESSAGE));
        assert_eq!(d["batchHistoryCount"], json!(0));
        assert!(d["currentBatch"].is_null());
    }

    #[test]
    fn history_is_capped_and_navigable() {
        let c = mem_conn();
        for i in 0..25 {
            call(
                &c,
                "quick_review.start_batch",
                json!({"accountId":2,"candidates":[format!("w{i}")]}),
            );
        }
        let d = call(&c, "quick_review.page_state", json!({"accountId":2}));
        assert_eq!(d["batchHistoryCount"], json!(MAX_BATCH_HISTORY));
        assert_eq!(d["currentBatch"]["id"], json!("qr-batch-25"));
        let p = call(&c, "quick_review.previous_batch", json!({"accountId":2}));
        assert_eq!(p["canGoNextSavedBatch"], json!(true));
        let n = call(&c, "quick_review.next_saved_batch", json!({"accountId":2}));
        assert_eq!(n["advanced"], json!(true));
        assert_eq!(n["currentBatch"]["id"], json!("qr-batch-25"));
    }

    #[test]
    fn mark_undo_and_batch_read() {
        let c = mem_conn();
        call(
            &c,
            "quick_review.start_batch",
            json!({"accountId":3,"candidates":["x","y","z"]}),
        );
        call(
            &c,
            "quick_review.mark",
            json!({"accountId":3,"workId":"x","status":"skipped"}),
        );
        let u = call(&c, "quick_review.undo", json!({"accountId":3}));
        assert_eq!(u["undone"], json!(true));
        assert_eq!(u["reviewedCount"], json!(0));
        call(
            &c,
            "quick_review.mark",
            json!({"accountId":3,"workId":"y","status":"skipped"}),
        );
        let b = call(
            &c,
            "quick_review.mark_batch_read",
            json!({"accountId":3,"includeState":true}),
        );
        assert_eq!(b["marked"], json!(2));
        assert_eq!(b["state"]["statuses"]["y"], json!("skipped"));
        assert_eq!(b["reviewedCount"], json!(3));
    }

    #[test]
    fn viewport_only_applies_to_current_batch() {
        let c = mem_conn();
        call(
            &c,
            "quick_review.start_batch",
            json!({"accountId":4,"candidates":["a"]}),
        );
        let miss = call(
            &c,
            "quick_review.save_viewport",
            json!({"accountId":4,"batchId":"qr-batch-9","scrollIndex":5}),
        );
        assert_eq!(miss["applied"], json!(false));
        let hit = call(
            &c,
            "quick_review.save_viewport",
            json!({"accountId":4,"batchId":"qr-batch-1","scrollIndex":5,"scrollOffset":12}),
        );
        assert_eq!(hit["currentBatch"]["scrollIndex"], json!(5));
        assert_eq!(hit["currentBatch"]["scrollOffset"], json!(12));
    }

    #[test]
    fn dart_snapshot_round_trips_and_keeps_unknown_fields() {
        let c = mem_conn();
        let dart = json!({
            "accountId": 5, "batchSeq": 1, "batchHistoryIndex": 0,
            "useStackMode": true, "lastPage": null,
            "preferences": {"layout":"grid","source":"bookmarks","batchSize":100,"filterRead":true,"includePartialImages":true,"media":"illustrations","openDetailOnImageTap":true},
            "batchHistory": [{"id":"qr-batch-1","workIds":["1","2"],"source":"bookmarks","media":"illustrations","currentIndex":0,"scrollIndex":0,"scrollOffset":0}],
            "statuses": {"1":"viewed"}, "undoStack": [], "resetTombstones": {}
        });
        upsert_blob(&c, NS_PRIMARY, "5", &dart.to_string(), 1).unwrap();
        let d = call(
            &c,
            "quick_review.mark",
            json!({"accountId":5,"workId":"2","status":"read","includeState":true}),
        );
        assert_eq!(d["reviewedCount"], json!(2));
        assert_eq!(d["state"]["useStackMode"], json!(true));
        assert!(d["state"].as_object().unwrap().contains_key("lastPage"));
        assert_eq!(
            parse_obj(get_blob(&c, NS_BACKUP, "5").unwrap()).unwrap()["statuses"],
            json!({"1":"viewed"})
        );
        let other = call(&c, "quick_review.page_state", json!({"accountId":6}));
        assert_eq!(other["currentBatch"].is_null(), true);
    }

    #[test]
    fn page_aware_filter_filters_completed_single_page_viewed_but_keeps_partial_multi_page() {
        let c = mem_conn();
        let seed = json!({
            "accountId": 9,
            "preferences": { "batchSize": 10, "filterRead": true, "includePartialImages": true },
            "statuses": { "101": "viewed", "102": "viewed" },
            "seenPages": { "101": [0], "102": [0] },
            "ignoreBookmarkRead": { "103": true }
        });
        upsert_blob(&c, NS_PRIMARY, "9", &seed.to_string(), 1).unwrap();

        let d = call(
            &c,
            "quick_review.start_batch",
            json!({
                "accountId": 9,
                "candidates": [
                    { "id": "101", "pageCount": 1, "isBookmarked": false },
                    { "id": "102", "pageCount": 4, "isBookmarked": false },
                    { "id": "103", "pageCount": 1, "isBookmarked": true }
                ]
            }),
        );
        // 101 (1P, seen page 0) -> completely read -> filtered out even when includePartialImages=true!
        // 102 (4P, seen page 0) -> partial -> kept when includePartialImages=true!
        // 103 (1P, bookmarked with ignoreBookmarkRead=true) -> kept!
        assert_eq!(d["currentBatch"]["workIds"], json!(["102", "103"]));

        // When includePartialImages=false, 102 is also filtered out!
        call(
            &c,
            "quick_review.save_preferences",
            json!({
                "accountId": 9,
                "preferences": { "includePartialImages": false }
            }),
        );
        let d2 = call(
            &c,
            "quick_review.start_batch",
            json!({
                "accountId": 9,
                "candidates": [
                    { "id": "101", "pageCount": 1, "isBookmarked": false },
                    { "id": "102", "pageCount": 4, "isBookmarked": false },
                    { "id": "103", "pageCount": 1, "isBookmarked": true }
                ]
            }),
        );
        assert_eq!(d2["currentBatch"]["workIds"], json!(["103"]));
    }
}
