use std::collections::HashMap;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde_json::{Value, json};

pub const SETTINGS_ACTIVITY_TABLE_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_settings_activity (
    key TEXT NOT NULL PRIMARY KEY,
    editCount INTEGER NOT NULL DEFAULT 0,
    lastEditedAt INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_ptilo_settings_activity_edited
    ON ptilo_settings_activity(lastEditedAt DESC);
"#;

const HALF_LIFE_MS: f64 = 14.0 * 24.0 * 60.0 * 60.0 * 1000.0;

pub fn ensure_settings_activity_table(conn: &Connection) -> Result<(), PtiloError> {
    conn.execute_batch(SETTINGS_ACTIVITY_TABLE_SQL)
        .map_err(sql_err)
}

pub fn is_trackable_setting_key(key: &str) -> bool {
    let trimmed = key.trim();
    if trimmed.is_empty() || trimmed.starts_with("__") {
        return false;
    }
    let lower = trimmed.to_ascii_lowercase();
    !(lower.contains("token")
        || lower.contains("password")
        || lower.contains("secret")
        || lower.contains("cookie"))
}

/// 记录一次真实的设置修改（仅本机 SQLite，不参与云同步或备份导入导出）。
pub fn record_setting_edit(conn: &Connection, key: &str, now_ms: i64) -> Result<bool, PtiloError> {
    if !is_trackable_setting_key(key) {
        return Ok(false);
    }
    ensure_settings_activity_table(conn)?;
    conn.execute(
        "INSERT INTO ptilo_settings_activity (key, editCount, lastEditedAt) \
         VALUES (?1, 1, ?2) \
         ON CONFLICT(key) DO UPDATE SET \
           editCount = editCount + 1, \
           lastEditedAt = MAX(lastEditedAt, excluded.lastEditedAt);",
        params![key, now_ms],
    )
    .map_err(sql_err)?;
    Ok(true)
}

pub fn dispatch_activity_record(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let mut keys: Vec<String> = Vec::new();
    if let Some(k) = params.get("key").and_then(Value::as_str) {
        keys.push(k.to_string());
    }
    if let Some(arr) = params.get("keys").and_then(Value::as_array) {
        for item in arr {
            if let Some(k) = item.as_str() {
                keys.push(k.to_string());
            }
        }
    }
    let mut recorded = 0usize;
    for k in keys {
        if record_setting_edit(conn, &k, now_ms)? {
            recorded += 1;
        }
    }
    Ok(json!({ "recorded": recorded }))
}

#[derive(Debug, Clone)]
struct RankedActivity {
    id: String,
    edit_count: i64,
    last_edited_at: i64,
    score: f64,
}

fn decayed_score(edit_count: i64, last_edited_at: i64, now_ms: i64) -> f64 {
    if edit_count <= 0 {
        return 0.0;
    }
    let age_ms = (now_ms - last_edited_at).max(0) as f64;
    let decay = 0.5_f64.powf(age_ms / HALF_LIFE_MS);
    (edit_count as f64) * decay
}

pub fn dispatch_activity_top(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    ensure_settings_activity_table(conn)?;
    let mode = params
        .get("mode")
        .and_then(Value::as_str)
        .unwrap_or("recent")
        .trim()
        .to_ascii_lowercase();
    let mode = if mode == "frequent" {
        "frequent"
    } else {
        "recent"
    };
    let limit = params
        .get("limit")
        .and_then(Value::as_u64)
        .unwrap_or(6)
        .clamp(1, 50) as usize;

    let mut stmt = conn
        .prepare(
            "SELECT key, editCount, lastEditedAt FROM ptilo_settings_activity WHERE editCount > 0;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, i64>(1)?,
                r.get::<_, i64>(2)?,
            ))
        })
        .map_err(sql_err)?;
    let mut by_key: HashMap<String, (i64, i64)> = HashMap::new();
    for row in rows {
        let (k, cnt, ts) = row.map_err(sql_err)?;
        if is_trackable_setting_key(&k) {
            by_key.insert(k, (cnt, ts));
        }
    }

    let mut ranked: Vec<RankedActivity> = Vec::new();
    if let Some(entries) = params.get("entries").and_then(Value::as_array) {
        for entry in entries {
            let Some(id) = entry
                .get("id")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
            else {
                continue;
            };
            let Some(keys) = entry.get("keys").and_then(Value::as_array) else {
                continue;
            };
            let mut total_edits = 0_i64;
            let mut latest_ts = 0_i64;
            let mut weighted_score = 0.0_f64;
            for key_val in keys {
                if let Some(k) = key_val.as_str()
                    && let Some(&(cnt, ts)) = by_key.get(k)
                {
                    total_edits += cnt;
                    if ts > latest_ts {
                        latest_ts = ts;
                    }
                    weighted_score += decayed_score(cnt, ts, now_ms);
                }
            }
            if total_edits > 0 {
                ranked.push(RankedActivity {
                    id: id.to_string(),
                    edit_count: total_edits,
                    last_edited_at: latest_ts,
                    score: weighted_score,
                });
            }
        }
    } else {
        for (k, (cnt, ts)) in by_key {
            ranked.push(RankedActivity {
                id: k,
                edit_count: cnt,
                last_edited_at: ts,
                score: decayed_score(cnt, ts, now_ms),
            });
        }
    }

    if mode == "frequent" {
        ranked.sort_by(|a, b| {
            b.score
                .total_cmp(&a.score)
                .then_with(|| b.edit_count.cmp(&a.edit_count))
                .then_with(|| b.last_edited_at.cmp(&a.last_edited_at))
                .then_with(|| a.id.cmp(&b.id))
        });
    } else {
        ranked.sort_by(|a, b| {
            b.last_edited_at
                .cmp(&a.last_edited_at)
                .then_with(|| b.edit_count.cmp(&a.edit_count))
                .then_with(|| a.id.cmp(&b.id))
        });
    }
    ranked.truncate(limit);

    let items: Vec<Value> = ranked
        .into_iter()
        .map(|item| {
            json!({
                "id": item.id,
                "editCount": item.edit_count,
                "lastEditedAt": item.last_edited_at,
                "score": (item.score * 1000.0).round() / 1000.0,
            })
        })
        .collect();

    Ok(json!({
        "mode": mode,
        "items": items,
    }))
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::local_extended::{EXTENDED_TABLES_SQL, try_dispatch_extended};

    fn open_mem() -> Connection {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(EXTENDED_TABLES_SQL).unwrap();
        conn
    }

    #[test]
    fn settings_set_records_only_actual_changes_and_skips_internal_or_sensitive() {
        let conn = open_mem();
        let t0 = 1_700_000_000_000_i64;

        try_dispatch_extended(
            &conn,
            "settings.set",
            &json!({ "key": "cards.cardShowTitle", "value": "false" }),
            t0,
        )
        .unwrap();
        // Same value again should NOT increment editCount.
        try_dispatch_extended(
            &conn,
            "settings.set",
            &json!({ "key": "cards.cardShowTitle", "value": "false" }),
            t0 + 1000,
        )
        .unwrap();
        // Changing back to true SHOULD increment editCount.
        try_dispatch_extended(
            &conn,
            "settings.set",
            &json!({ "key": "cards.cardShowTitle", "value": "true" }),
            t0 + 2000,
        )
        .unwrap();
        // Internal & sensitive keys must be ignored.
        try_dispatch_extended(
            &conn,
            "settings.set",
            &json!({ "key": "__widget_boards__", "value": "{}" }),
            t0 + 3000,
        )
        .unwrap();
        try_dispatch_extended(
            &conn,
            "settings.set",
            &json!({ "key": "auth.accessToken", "value": "secret" }),
            t0 + 4000,
        )
        .unwrap();

        let top = try_dispatch_extended(
            &conn,
            "settings.activity.top",
            &json!({ "mode": "recent", "limit": 10 }),
            t0 + 5000,
        )
        .unwrap()
        .unwrap();
        let items = top["data"]["items"].as_array().unwrap();
        assert_eq!(items.len(), 1);
        assert_eq!(items[0]["id"], "cards.cardShowTitle");
        assert_eq!(items[0]["editCount"], 2);
        assert_eq!(items[0]["lastEditedAt"], t0 + 2000);
    }

    #[test]
    fn settings_import_does_not_pollute_activity() {
        let conn = open_mem();
        let t0 = 1_700_000_000_000_i64;
        let payload = json!({
            "cards.cardShowTitle": "false",
            "cards.cardShowAuthor": "false",
        })
        .to_string();
        try_dispatch_extended(
            &conn,
            "settings.import",
            &json!({ "json": payload, "restoreAccount": false }),
            t0,
        )
        .unwrap();

        let top = try_dispatch_extended(
            &conn,
            "settings.activity.top",
            &json!({ "mode": "recent", "limit": 10 }),
            t0 + 1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(top["data"]["items"].as_array().unwrap().len(), 0);
    }

    #[test]
    fn top_aggregates_entry_keys_and_applies_time_decay_for_frequent() {
        let conn = open_mem();
        let day_ms = 24 * 60 * 60 * 1000_i64;
        let now = 1_750_000_000_000_i64;

        // Entry A: edited 5 times, 42 days ago (3 half-lives -> ~0.625 score).
        for i in 0..5 {
            record_setting_edit(&conn, "cards.cardShowTitle", now - 42 * day_ms + i).unwrap();
        }
        // Entry B: edited 2 times recently (score ~2.0, also most recent).
        record_setting_edit(&conn, "cards.cardShowAuthor", now - 1000).unwrap();
        record_setting_edit(&conn, "cards.cardShowAuthorAvatar", now - 500).unwrap();

        let entries = json!([
            { "id": "cards.title", "keys": ["cards.cardShowTitle", "cards.cardShowBookmarks"] },
            { "id": "cards.author", "keys": ["cards.cardShowAuthor", "cards.cardShowAuthorAvatar"] },
            { "id": "cards.tags", "keys": ["cards.cardTagDisplayMode"] },
        ]);

        let freq = try_dispatch_extended(
            &conn,
            "settings.activity.top",
            &json!({ "mode": "frequent", "limit": 5, "entries": entries }),
            now,
        )
        .unwrap()
        .unwrap();
        let freq_items = freq["data"]["items"].as_array().unwrap();
        assert_eq!(freq_items.len(), 2);
        assert_eq!(freq_items[0]["id"], "cards.author");
        assert_eq!(freq_items[0]["editCount"], 2);
        assert_eq!(freq_items[1]["id"], "cards.title");
        assert_eq!(freq_items[1]["editCount"], 5);

        let recent = try_dispatch_extended(
            &conn,
            "settings.activity.top",
            &json!({ "mode": "recent", "limit": 5, "entries": entries }),
            now,
        )
        .unwrap()
        .unwrap();
        let recent_items = recent["data"]["items"].as_array().unwrap();
        assert_eq!(recent_items[0]["id"], "cards.author");
        assert_eq!(recent_items[1]["id"], "cards.title");
    }
}
