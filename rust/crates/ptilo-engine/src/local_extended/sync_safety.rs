//! Pre-apply local sync snapshot ring-buffer backup & rollback ("sync safety net").
//!
//! Before any cloud sync writes merged/remote changes into SQLite, the pre-sync local
//! snapshot is archived into `ptilo_kv_blob` under `sync_pre_apply_backup` (keeping the
//! latest 10 distinct snapshots). If a remote sync ever produces an undesired result,
//! the user can list (`sync.backups.list`) and restore (`sync.backups.restore`) any
//! pre-sync local state without losing data.

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

const BACKUP_NAMESPACE: &str = "sync_pre_apply_backup";
const MAX_BACKUPS: usize = 10;

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn snapshot_has_user_data(snapshot: &Value) -> bool {
    let Some(obj) = snapshot.as_object() else {
        return false;
    };
    let non_empty_obj = |k: &str| {
        obj.get(k)
            .and_then(Value::as_object)
            .is_some_and(|m| !m.is_empty())
    };
    let non_empty_arr = |k: &str| {
        obj.get(k)
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty())
    };
    if non_empty_obj("settings") || non_empty_obj("quickReviewStates") {
        return true;
    }
    if crate::cloud_and_oauth::canonical_widget_boards_map(obj.get("widgetBoards")).is_some() {
        return true;
    }
    for k in [
        "searchPresets",
        "searchHistory",
        "favoriteTags",
        "history",
        "watchLater",
        "subscriptions",
        "providerVisibility",
        "presetInspector",
    ] {
        if non_empty_arr(k) {
            return true;
        }
    }
    false
}

fn summarize_snapshot(snapshot: &Value) -> Value {
    let settings_count = snapshot
        .get("settings")
        .and_then(Value::as_object)
        .map_or(0, serde_json::Map::len);
    let widget_board_count =
        crate::cloud_and_oauth::canonical_widget_boards_map(snapshot.get("widgetBoards"))
            .map_or(0, |m| m.len());
    let search_preset_count = snapshot
        .get("searchPresets")
        .and_then(Value::as_array)
        .map_or(0, Vec::len);
    let history_count = snapshot
        .get("history")
        .and_then(Value::as_array)
        .map_or(0, Vec::len);
    let watch_later_count = snapshot
        .get("watchLater")
        .and_then(Value::as_array)
        .map_or(0, Vec::len);
    json!({
        "settingsCount": settings_count,
        "widgetBoardCount": widget_board_count,
        "searchPresetCount": search_preset_count,
        "historyCount": history_count,
        "watchLaterCount": watch_later_count,
    })
}

/// Saves a pre-sync local snapshot into the ring buffer, skipping empty or identical
/// consecutive snapshots, and prunes older entries beyond `MAX_BACKUPS`.
pub(crate) fn save_pre_sync_backup(
    conn: &Connection,
    captured_local: &Value,
    reason: &str,
    now_ms: i64,
) -> Result<Option<String>, PtiloError> {
    if !snapshot_has_user_data(captured_local) {
        return Ok(None);
    }

    // Avoid duplicating identical consecutive snapshots.
    let latest_raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_kv_blob WHERE namespace = ?1 ORDER BY key DESC LIMIT 1;",
            params![BACKUP_NAMESPACE],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(latest) = latest_raw
        && let Ok(parsed) = serde_json::from_str::<Value>(&latest)
        && parsed.get("snapshot") == Some(captured_local)
    {
        return Ok(parsed
            .get("id")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned));
    }

    let id = format!("{:016}", now_ms.max(0));
    let entry = json!({
        "id": id,
        "createdAt": now_ms,
        "reason": reason,
        "summary": summarize_snapshot(captured_local),
        "snapshot": captured_local,
    });
    let encoded = serde_json::to_string(&entry).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) \
         VALUES (?1, ?2, ?3, ?4);",
        params![BACKUP_NAMESPACE, &id, encoded, now_ms],
    )
    .map_err(sql_err)?;

    // Ring-buffer prune: keep only the latest MAX_BACKUPS snapshots.
    conn.execute(
        "DELETE FROM ptilo_kv_blob WHERE namespace = ?1 AND key NOT IN (\
            SELECT key FROM ptilo_kv_blob WHERE namespace = ?1 ORDER BY key DESC LIMIT ?2\
         );",
        params![BACKUP_NAMESPACE, MAX_BACKUPS as i64],
    )
    .map_err(sql_err)?;

    Ok(Some(id))
}

/// Lists available pre-sync local recovery snapshots (newest first, without raw snapshot blobs).
pub fn list_pre_sync_backups(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT key, value, updatedAt FROM ptilo_kv_blob \
             WHERE namespace = ?1 ORDER BY key DESC LIMIT ?2;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map(params![BACKUP_NAMESPACE, MAX_BACKUPS as i64], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, i64>(2)?,
            ))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for row in rows {
        let (key, raw, updated_at) = row.map_err(sql_err)?;
        let parsed: Value = serde_json::from_str(&raw).unwrap_or(Value::Null);
        let summary = parsed.get("summary").cloned().unwrap_or_else(|| {
            parsed
                .get("snapshot")
                .map(summarize_snapshot)
                .unwrap_or_else(|| json!({}))
        });
        out.push(json!({
            "id": key,
            "createdAt": parsed.get("createdAt").and_then(Value::as_i64).unwrap_or(updated_at),
            "reason": parsed.get("reason").and_then(Value::as_str).unwrap_or("pre_sync"),
            "summary": summary,
        }));
    }
    Ok(out)
}

/// Restores a pre-sync local backup by `backup_id` (or the latest backup if `None`).
/// Preserves the existing `__sync_base_snapshot__` and refreshes timestamps so the next
/// 3-way sync pushes the restored local state instead of re-applying the unwanted cloud state.
pub fn restore_pre_sync_backup(
    conn: &Connection,
    backup_id: Option<&str>,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let target_row: Option<(String, String)> =
        if let Some(id) = backup_id.map(str::trim).filter(|s| !s.is_empty()) {
            conn.query_row(
                "SELECT key, value FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
                params![BACKUP_NAMESPACE, id],
                |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)),
            )
            .optional()
            .map_err(sql_err)?
        } else {
            conn.query_row(
            "SELECT key, value FROM ptilo_kv_blob WHERE namespace = ?1 ORDER BY key DESC LIMIT 1;",
            params![BACKUP_NAMESPACE],
            |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)),
        )
        .optional()
        .map_err(sql_err)?
        };

    let Some((id, raw)) = target_row else {
        return Err(PtiloError::NotFound {
            message: "未找到可回滚的同步前本地快照".into(),
        });
    };
    let parsed: Value = serde_json::from_str(&raw).map_err(|e| PtiloError::Internal {
        message: format!("备份快照解析失败: {e}"),
    })?;
    let mut snapshot = parsed
        .get("snapshot")
        .cloned()
        .ok_or_else(|| PtiloError::Internal {
            message: "备份快照缺少 snapshot 数据".into(),
        })?;

    // Refresh timestamps on restored snapshot so subsequent 3-way sync recognizes local as newer.
    if let Some(obj) = snapshot.as_object_mut() {
        obj.insert("timestamp".into(), json!(now_ms));
        obj.insert("widgetBoardsUpdatedAt".into(), json!(now_ms));
        if let Some(settings) = obj.get("settings").and_then(Value::as_object) {
            let mut ts_map = serde_json::Map::new();
            for k in settings.keys() {
                ts_map.insert(k.clone(), json!(now_ms));
            }
            obj.insert("settingsUpdatedAt".into(), Value::Object(ts_map));
        }
    }

    // Preserve the current sync base so the next sync sees `remote == base` and pushes restored local.
    let existing_base = super::load_sync_base_snapshot(conn)?;
    super::apply_merged_sync_snapshot(conn, &snapshot, now_ms)?;
    if let Some(base_str) = existing_base {
        super::sync_snapshot::save_sync_base_snapshot(conn, &base_str, now_ms)?;
    }

    Ok(json!({
        "restored": true,
        "id": id,
        "restoredAt": now_ms,
        "summary": summarize_snapshot(&snapshot),
    }))
}
