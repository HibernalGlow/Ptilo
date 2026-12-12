//! Parfait-style SQLite-persisted offline action outbox.
//!
//! When the user bookmarks, follows, unfollows, or queues watch-later actions
//! while offline (or on transient network errors), the action is persisted in
//! SQLite and replayed in FIFO order via `offline_queue.flush` once online.

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde_json::{Value, json};

pub const ALLOWED_OFFLINE_METHODS: &[&str] = &[
    "bookmark.add",
    "bookmark.remove",
    "user.follow",
    "user.unfollow",
    "watch_later.add",
    "watch_later.remove",
    "keep.toggle",
];

#[derive(Debug, Clone)]
pub struct QueuedOfflineAction {
    pub id: i64,
    pub method: String,
    pub params_json: String,
    pub created_at: i64,
    pub retry_count: i64,
    pub last_error: Option<String>,
}

pub fn ensure_schema(conn: &Connection) -> Result<(), PtiloError> {
    conn.execute_batch(
        "CREATE TABLE IF NOT EXISTS ptilo_offline_action_queue (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            method TEXT NOT NULL,
            params_json TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            retry_count INTEGER NOT NULL DEFAULT 0,
            last_error TEXT
        );",
    )
    .map_err(|e| PtiloError::Storage {
        message: format!("offline queue schema init failed: {e}"),
    })
}

pub fn enqueue_action(
    conn: &Connection,
    method: &str,
    params_val: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    ensure_schema(conn)?;
    let clean = method.trim();
    if !ALLOWED_OFFLINE_METHODS.contains(&clean) {
        return Err(PtiloError::InvalidArgument {
            message: format!("unsupported offline queue method: {clean}"),
        });
    }
    let payload = serde_json::to_string(params_val).unwrap_or_else(|_| "{}".to_string());
    // Coalesce exact duplicate pending entries.
    let existing: Option<i64> = conn
        .query_row(
            "SELECT id FROM ptilo_offline_action_queue WHERE method = ?1 AND params_json = ?2 LIMIT 1;",
            params![clean, &payload],
            |r| r.get(0),
        )
        .ok();
    if let Some(id) = existing {
        return Ok(json!({ "id": id, "method": clean, "deduplicated": true }));
    }
    conn.execute(
        "INSERT INTO ptilo_offline_action_queue(method, params_json, created_at) VALUES(?1, ?2, ?3);",
        params![clean, &payload, now_ms],
    )
    .map_err(|e| PtiloError::Storage {
        message: format!("offline queue insert failed: {e}"),
    })?;
    let id = conn.last_insert_rowid();
    Ok(json!({ "id": id, "method": clean, "deduplicated": false }))
}

pub fn list_actions(conn: &Connection) -> Result<Vec<QueuedOfflineAction>, PtiloError> {
    ensure_schema(conn)?;
    let mut stmt = conn
        .prepare(
            "SELECT id, method, params_json, created_at, retry_count, last_error
             FROM ptilo_offline_action_queue
             ORDER BY id ASC;",
        )
        .map_err(|e| PtiloError::Storage {
            message: format!("offline queue list failed: {e}"),
        })?;
    let rows = stmt
        .query_map([], |r| {
            Ok(QueuedOfflineAction {
                id: r.get(0)?,
                method: r.get(1)?,
                params_json: r.get(2)?,
                created_at: r.get(3)?,
                retry_count: r.get(4)?,
                last_error: r.get(5)?,
            })
        })
        .map_err(|e| PtiloError::Storage {
            message: format!("offline queue query failed: {e}"),
        })?;
    Ok(rows.flatten().collect())
}

pub fn list_actions_json(conn: &Connection) -> Result<Value, PtiloError> {
    let items = list_actions(conn)?;
    let mapped: Vec<Value> = items
        .into_iter()
        .map(|a| {
            let params_val: Value =
                serde_json::from_str(&a.params_json).unwrap_or_else(|_| json!({}));
            json!({
                "id": a.id,
                "method": a.method,
                "params": params_val,
                "createdAt": a.created_at,
                "retryCount": a.retry_count,
                "lastError": a.last_error,
            })
        })
        .collect();
    Ok(json!({
        "count": mapped.len(),
        "items": mapped,
    }))
}

pub fn remove_action(conn: &Connection, id: i64) -> Result<bool, PtiloError> {
    ensure_schema(conn)?;
    let affected = conn
        .execute(
            "DELETE FROM ptilo_offline_action_queue WHERE id = ?1;",
            params![id],
        )
        .map_err(|e| PtiloError::Storage {
            message: format!("offline queue delete failed: {e}"),
        })?;
    Ok(affected > 0)
}

pub fn record_retry_failure(conn: &Connection, id: i64, err: &str) -> Result<(), PtiloError> {
    ensure_schema(conn)?;
    conn.execute(
        "UPDATE ptilo_offline_action_queue SET retry_count = retry_count + 1, last_error = ?2 WHERE id = ?1;",
        params![id, err],
    )
    .map_err(|e| PtiloError::Storage {
        message: format!("offline queue retry update failed: {e}"),
    })?;
    Ok(())
}

pub fn clear_actions(conn: &Connection) -> Result<usize, PtiloError> {
    ensure_schema(conn)?;
    conn.execute("DELETE FROM ptilo_offline_action_queue;", [])
        .map_err(|e| PtiloError::Storage {
            message: format!("offline queue clear failed: {e}"),
        })
}
