//! 同步域：本机收藏状态。
//!
//! `ptilo_bookmark_states` 与 `venire_bookmark_states` 是各设备对 Pixiv 收藏的本地
//! LWW 缓存；Pixiv 仍是远端真源，但设备之间需要先同步这份缓存，详情页才能在
//! 下一次收藏镜像扫描之前显示正确状态。合并按 `updatedAt` 取较新值，
//! `bookmarked = false` 保留为墓碑，避免旧的真值在下一轮同步中复活。

use rusqlite::{Connection, params};
use serde_json::{Value, json};

use ptilo_contracts::PtiloError;

use super::sql_err;

const BLOB_NAMESPACE: &str = "venire_bookmark_states";

pub fn load_bookmark_states_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut states = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, illustId, bookmarked, updatedAt \
         FROM ptilo_bookmark_states ORDER BY accountId ASC, illustId ASC;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "illustId": r.get::<_, i64>(1)?,
                    "bookmarked": r.get::<_, i64>(2)? != 0,
                    "updatedAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(sql_err)?;
        for row in rows {
            states.push(row.map_err(sql_err)?);
        }
    }

    let mut blobs = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT key, value, updatedAt FROM ptilo_kv_blob \
         WHERE namespace = ?1 ORDER BY key ASC;",
    ) {
        let rows = stmt
            .query_map(params![BLOB_NAMESPACE], |r| {
                Ok(json!({
                    "key": r.get::<_, String>(0)?,
                    "value": r.get::<_, String>(1)?,
                    "updatedAt": r.get::<_, i64>(2)?,
                }))
            })
            .map_err(sql_err)?;
        for row in rows {
            blobs.push(row.map_err(sql_err)?);
        }
    }

    Ok(json!({ "states": states, "blobs": blobs }))
}

pub fn restore_bookmark_states(
    conn: &Connection,
    val: &Value,
    _now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in obj
        .get("states")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let iid = item.get("illustId").and_then(Value::as_i64).unwrap_or(0);
        if iid <= 0 {
            continue;
        }
        let bookmarked = item
            .get("bookmarked")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let ts = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
        let changed = conn
            .execute(
                "INSERT INTO ptilo_bookmark_states (accountId, illustId, bookmarked, updatedAt) \
                 VALUES (?1, ?2, ?3, ?4) \
                 ON CONFLICT(accountId, illustId) DO UPDATE SET \
                   bookmarked = excluded.bookmarked, updatedAt = excluded.updatedAt \
                 WHERE excluded.updatedAt >= ptilo_bookmark_states.updatedAt;",
                params![aid, iid, i64::from(bookmarked), ts],
            )
            .map_err(sql_err)?;
        if changed > 0 {
            count += 1;
        }
    }

    for item in obj
        .get("blobs")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let key = item.get("key").and_then(Value::as_str).unwrap_or("").trim();
        if key.is_empty() {
            continue;
        }
        let value = item.get("value").and_then(Value::as_str).unwrap_or("0");
        let ts = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
        let changed = conn
            .execute(
                "INSERT INTO ptilo_kv_blob (namespace, key, value, updatedAt) \
                 VALUES (?1, ?2, ?3, ?4) \
                 ON CONFLICT(namespace, key) DO UPDATE SET \
                   value = excluded.value, updatedAt = excluded.updatedAt \
                 WHERE excluded.updatedAt >= ptilo_kv_blob.updatedAt;",
                params![BLOB_NAMESPACE, key, value, ts],
            )
            .map_err(sql_err)?;
        if changed > 0 {
            count += 1;
        }
    }

    Ok(count)
}
