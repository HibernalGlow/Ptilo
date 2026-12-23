//! 跨站本地画单分组（Curation Folders）纯 Rust 真源模块。
//!
//! - 不修改既有 `bookmark_mirror_table` 与 `ptilo_local_source_bookmarks` 表结构。
//! - 条目以 `(folderId, sourceId, workId)` 为复合主键，支持 Pixiv / Booru / X / Telegram 混排。
//! - 删除分组仅置空下属画单 `groupKey`（无损解散）；删除画单在事务内同步清理条目。
//! - 云同步使用独立顶层字段 `curationFolders`，空数据时省略字段，保持向后兼容。

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

use crate::tag_allowlist_and_conflict::normalize_source_id;

pub const CURATION_FOLDERS_TABLE_SQL: &str = "
CREATE TABLE IF NOT EXISTS ptilo_curation_groups (
    groupKey TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    sortOrder INTEGER NOT NULL DEFAULT 0,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS ptilo_curation_folders (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    groupKey TEXT NOT NULL DEFAULT '',
    sortOrder INTEGER NOT NULL DEFAULT 0,
    isPinned INTEGER NOT NULL DEFAULT 0,
    coverSourceId TEXT,
    coverWorkId TEXT,
    coverUrl TEXT,
    coverLocalPath TEXT,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS ptilo_curation_folder_items (
    folderId TEXT NOT NULL,
    sourceId TEXT NOT NULL DEFAULT 'pixiv',
    workId TEXT NOT NULL,
    workType TEXT NOT NULL DEFAULT 'illust',
    title TEXT NOT NULL DEFAULT '',
    authorName TEXT NOT NULL DEFAULT '',
    coverUrl TEXT NOT NULL DEFAULT '',
    note TEXT NOT NULL DEFAULT '',
    position INTEGER NOT NULL DEFAULT 0,
    addedAt INTEGER NOT NULL,
    PRIMARY KEY (folderId, sourceId, workId),
    FOREIGN KEY (folderId) REFERENCES ptilo_curation_folders(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_ptilo_curation_folders_group_sort
    ON ptilo_curation_folders(groupKey, isPinned DESC, sortOrder ASC, updatedAt DESC);
CREATE INDEX IF NOT EXISTS idx_ptilo_curation_items_work
    ON ptilo_curation_folder_items(sourceId, workId);
";

pub const CURATION_SUPPORTED_METHODS: &[&str] = &[
    "curation.groups.list",
    "curation.groups.upsert",
    "curation.groups.delete",
    "curation.groups.reorder",
    "curation.folders.list",
    "curation.folders.get",
    "curation.folders.create",
    "curation.folders.update",
    "curation.folders.delete",
    "curation.folders.reorder",
    "curation.items.list",
    "curation.items.batch_add",
    "curation.items.batch_remove",
    "curation.items.move",
    "curation.items.reorder",
    "curation.work.memberships",
];

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
}

fn opt_str<'a>(params: &'a Value, key: &str) -> Option<&'a str> {
    params
        .get(key)
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
}

fn work_id_string(v: &Value) -> Option<String> {
    v.get("workId")
        .or_else(|| v.get("id"))
        .and_then(|val| {
            val.as_str()
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .or_else(|| val.as_i64().map(|n| n.to_string()))
                .or_else(|| val.as_u64().map(|n| n.to_string()))
        })
}

fn generate_id(prefix: &str, now_ms: i64, conn: &Connection, table: &str) -> String {
    let count: i64 = conn
        .query_row(&format!("SELECT COUNT(*) FROM {table};"), [], |r| r.get(0))
        .unwrap_or(0);
    let mut seq = count + 1;
    loop {
        let candidate = format!("{prefix}_{now_ms}_{seq}");
        let pk_col = if table == "ptilo_curation_groups" {
            "groupKey"
        } else {
            "id"
        };
        let exists: bool = conn
            .query_row(
                &format!("SELECT EXISTS(SELECT 1 FROM {table} WHERE {pk_col} = ?1);"),
                params![candidate],
                |r| r.get(0),
            )
            .unwrap_or(false);
        if !exists {
            return candidate;
        }
        seq += 1;
    }
}

fn opt_non_empty(s: Option<String>) -> Option<String> {
    s.map(|v| v.trim().to_string()).filter(|v| !v.is_empty())
}

fn resolve_folder_json(conn: &Connection, folder_id: &str) -> Result<Option<Value>, PtiloError> {
    let row = conn
        .query_row(
            "SELECT id, name, description, groupKey, sortOrder, isPinned,
                    coverSourceId, coverWorkId, coverUrl, coverLocalPath, createdAt, updatedAt
             FROM ptilo_curation_folders
             WHERE id = ?1;",
            params![folder_id],
            |r| {
                Ok((
                    r.get::<_, String>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, String>(2)?,
                    r.get::<_, String>(3)?,
                    r.get::<_, i64>(4)?,
                    r.get::<_, i64>(5)? != 0,
                    r.get::<_, Option<String>>(6)?,
                    r.get::<_, Option<String>>(7)?,
                    r.get::<_, Option<String>>(8)?,
                    r.get::<_, Option<String>>(9)?,
                    r.get::<_, i64>(10)?,
                    r.get::<_, i64>(11)?,
                ))
            },
        )
        .optional()
        .map_err(sql_err)?;
    let Some((
        id,
        name,
        description,
        group_key,
        sort_order,
        is_pinned,
        cover_source_id,
        cover_work_id,
        cover_url,
        cover_local_path,
        created_at,
        updated_at,
    )) = row
    else {
        return Ok(None);
    };
    let item_count: i64 = conn
        .query_row(
            "SELECT COUNT(*) FROM ptilo_curation_folder_items WHERE folderId = ?1;",
            params![id],
            |r| r.get(0),
        )
        .unwrap_or(0);
    let first_item_cover: Option<String> = conn
        .query_row(
            "SELECT coverUrl FROM ptilo_curation_folder_items
             WHERE folderId = ?1 AND coverUrl != ''
             ORDER BY position ASC, addedAt ASC
             LIMIT 1;",
            params![id],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let cover_local = opt_non_empty(cover_local_path);
    let explicit_cover = opt_non_empty(cover_url);
    let effective_cover_url = if cover_local.is_some() {
        None
    } else {
        explicit_cover.clone().or(first_item_cover)
    };
    Ok(Some(json!({
        "id": id,
        "name": name,
        "description": description,
        "groupKey": group_key,
        "sortOrder": sort_order,
        "isPinned": is_pinned,
        "coverSourceId": opt_non_empty(cover_source_id),
        "coverWorkId": opt_non_empty(cover_work_id),
        "coverUrl": explicit_cover,
        "coverLocalPath": cover_local,
        "effectiveCoverUrl": effective_cover_url,
        "itemCount": item_count,
        "createdAt": created_at,
        "updatedAt": updated_at,
    })))
}

fn folder_exists(conn: &Connection, folder_id: &str) -> Result<bool, PtiloError> {
    conn.query_row(
        "SELECT EXISTS(SELECT 1 FROM ptilo_curation_folders WHERE id = ?1);",
        params![folder_id],
        |r| r.get(0),
    )
    .map_err(sql_err)
}

fn count_folder_items(conn: &Connection, folder_id: &str) -> i64 {
    conn.query_row(
        "SELECT COUNT(*) FROM ptilo_curation_folder_items WHERE folderId = ?1;",
        params![folder_id],
        |r| r.get(0),
    )
    .unwrap_or(0)
}

fn next_item_position(conn: &Connection, folder_id: &str) -> i64 {
    conn.query_row(
        "SELECT COALESCE(MAX(position), -1) + 1 FROM ptilo_curation_folder_items WHERE folderId = ?1;",
        params![folder_id],
        |r| r.get(0),
    )
    .unwrap_or(0)
}

pub fn list_groups(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT g.groupKey, g.name, g.sortOrder, g.createdAt, g.updatedAt,
                    (SELECT COUNT(*) FROM ptilo_curation_folders f WHERE f.groupKey = g.groupKey) AS folderCount
             FROM ptilo_curation_groups g
             ORDER BY g.sortOrder ASC, g.createdAt ASC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "groupKey": r.get::<_, String>(0)?,
                "name": r.get::<_, String>(1)?,
                "sortOrder": r.get::<_, i64>(2)?,
                "createdAt": r.get::<_, i64>(3)?,
                "updatedAt": r.get::<_, i64>(4)?,
                "folderCount": r.get::<_, i64>(5)?,
            }))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r.map_err(sql_err)?);
    }
    Ok(out)
}

pub fn list_folders(
    conn: &Connection,
    group_key: Option<&str>,
    query: Option<&str>,
) -> Result<Vec<Value>, PtiloError> {
    let q_lower = query
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|s| s.to_lowercase());
    let mut stmt = conn
        .prepare(
            "SELECT id, name, description, groupKey
             FROM ptilo_curation_folders
             ORDER BY isPinned DESC, sortOrder ASC, updatedAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
                r.get::<_, String>(3)?,
            ))
        })
        .map_err(sql_err)?;
    let mut ids = Vec::new();
    for row in rows {
        let (id, name, desc, gk) = row.map_err(sql_err)?;
        if let Some(filter_gk) = group_key
            && gk != filter_gk
        {
            continue;
        }
        if let Some(ref ql) = q_lower
            && !name.to_lowercase().contains(ql)
            && !desc.to_lowercase().contains(ql)
        {
            continue;
        }
        ids.push(id);
    }
    let mut out = Vec::with_capacity(ids.len());
    for id in ids {
        if let Some(item) = resolve_folder_json(conn, &id)? {
            out.push(item);
        }
    }
    Ok(out)
}

pub fn list_items(
    conn: &Connection,
    folder_id: &str,
    sort: &str,
    limit: i64,
    offset: i64,
) -> Result<Vec<Value>, PtiloError> {
    let order_sql = match sort {
        "added_desc" => "addedAt DESC, position ASC",
        "added_asc" => "addedAt ASC, position ASC",
        _ => "position ASC, addedAt ASC",
    };
    let sql = format!(
        "SELECT folderId, sourceId, workId, workType, title, authorName, coverUrl, note, position, addedAt
         FROM ptilo_curation_folder_items
         WHERE folderId = ?1
         ORDER BY {order_sql}
         LIMIT ?2 OFFSET ?3;"
    );
    let mut stmt = conn.prepare(&sql).map_err(sql_err)?;
    let rows = stmt
        .query_map(params![folder_id, limit, offset], |r| {
            Ok(json!({
                "folderId": r.get::<_, String>(0)?,
                "sourceId": r.get::<_, String>(1)?,
                "workId": r.get::<_, String>(2)?,
                "workType": r.get::<_, String>(3)?,
                "title": r.get::<_, String>(4)?,
                "authorName": r.get::<_, String>(5)?,
                "coverUrl": r.get::<_, String>(6)?,
                "note": r.get::<_, String>(7)?,
                "position": r.get::<_, i64>(8)?,
                "addedAt": r.get::<_, i64>(9)?,
            }))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r.map_err(sql_err)?);
    }
    Ok(out)
}

pub fn try_dispatch_curation(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "curation.groups.list" => envelope(Value::Array(list_groups(conn)?)),
        "curation.groups.upsert" => {
            let name = opt_str(params, "name").ok_or_else(|| PtiloError::InvalidArgument {
                message: "missing group name".into(),
            })?;
            let group_key = opt_str(params, "groupKey")
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| generate_id("grp", now_ms, conn, "ptilo_curation_groups"));
            let sort_order = params
                .get("sortOrder")
                .and_then(Value::as_i64)
                .unwrap_or_else(|| {
                    conn.query_row(
                        "SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM ptilo_curation_groups;",
                        [],
                        |r| r.get(0),
                    )
                    .unwrap_or(0)
                });
            let existing_created: Option<i64> = conn
                .query_row(
                    "SELECT createdAt FROM ptilo_curation_groups WHERE groupKey = ?1;",
                    params![group_key],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
            let created_at = existing_created.unwrap_or(now_ms);
            conn.execute(
                "INSERT INTO ptilo_curation_groups (groupKey, name, sortOrder, createdAt, updatedAt)
                 VALUES (?1, ?2, ?3, ?4, ?5)
                 ON CONFLICT(groupKey) DO UPDATE SET
                   name = excluded.name,
                   sortOrder = excluded.sortOrder,
                   updatedAt = excluded.updatedAt;",
                params![group_key, name, sort_order, created_at, now_ms],
            )
            .map_err(sql_err)?;
            let folder_count: i64 = conn
                .query_row(
                    "SELECT COUNT(*) FROM ptilo_curation_folders WHERE groupKey = ?1;",
                    params![group_key],
                    |r| r.get(0),
                )
                .unwrap_or(0);
            envelope(json!({
                "groupKey": group_key,
                "name": name,
                "sortOrder": sort_order,
                "createdAt": created_at,
                "updatedAt": now_ms,
                "folderCount": folder_count,
            }))
        }
        "curation.groups.delete" => {
            let group_key =
                opt_str(params, "groupKey").ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing groupKey".into(),
                })?;
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            let ungrouped = tx
                .execute(
                    "UPDATE ptilo_curation_folders SET groupKey = '', updatedAt = ?2 WHERE groupKey = ?1;",
                    params![group_key, now_ms],
                )
                .map_err(sql_err)?;
            let deleted = tx
                .execute(
                    "DELETE FROM ptilo_curation_groups WHERE groupKey = ?1;",
                    params![group_key],
                )
                .map_err(sql_err)?;
            tx.commit().map_err(sql_err)?;
            envelope(json!({
                "groupKey": group_key,
                "deleted": deleted > 0,
                "ungroupedFolders": ungrouped,
            }))
        }
        "curation.groups.reorder" => {
            let keys = params
                .get("groupKeys")
                .and_then(Value::as_array)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing groupKeys array".into(),
                })?;
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            for (idx, key_val) in keys.iter().enumerate() {
                if let Some(gk) = key_val.as_str().map(str::trim).filter(|s| !s.is_empty()) {
                    tx.execute(
                        "UPDATE ptilo_curation_groups SET sortOrder = ?2, updatedAt = ?3 WHERE groupKey = ?1;",
                        params![gk, idx as i64, now_ms],
                    )
                    .map_err(sql_err)?;
                }
            }
            tx.commit().map_err(sql_err)?;
            envelope(json!({ "reordered": keys.len() }))
        }
        "curation.folders.list" => {
            let group_filter = params
                .get("groupKey")
                .and_then(Value::as_str)
                .map(str::trim);
            let query = opt_str(params, "query");
            envelope(Value::Array(list_folders(conn, group_filter, query)?))
        }
        "curation.folders.get" => {
            let id = opt_str(params, "id")
                .or_else(|| opt_str(params, "folderId"))
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing folder id".into(),
                })?;
            let folder = resolve_folder_json(conn, id)?.ok_or_else(|| PtiloError::NotFound {
                message: format!("curation folder not found: {id}"),
            })?;
            let limit = params
                .get("limit")
                .and_then(Value::as_i64)
                .unwrap_or(50)
                .clamp(0, 500);
            let items = if limit > 0 {
                list_items(conn, id, "manual", limit, 0)?
            } else {
                Vec::new()
            };
            envelope(json!({ "folder": folder, "items": items }))
        }
        "curation.folders.create" => {
            let name = opt_str(params, "name").ok_or_else(|| PtiloError::InvalidArgument {
                message: "missing folder name".into(),
            })?;
            let id = opt_str(params, "id")
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| generate_id("fld", now_ms, conn, "ptilo_curation_folders"));
            let description = params
                .get("description")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let group_key = params
                .get("groupKey")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let is_pinned = i64::from(
                params
                    .get("isPinned")
                    .and_then(Value::as_bool)
                    .unwrap_or(false),
            );
            let sort_order = params
                .get("sortOrder")
                .and_then(Value::as_i64)
                .unwrap_or_else(|| {
                    conn.query_row(
                        "SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM ptilo_curation_folders WHERE groupKey = ?1;",
                        params![group_key],
                        |r| r.get(0),
                    )
                    .unwrap_or(0)
                });
            let cover_source_id = opt_str(params, "coverSourceId").map(|s| normalize_source_id(Some(s)));
            let cover_work_id = opt_str(params, "coverWorkId").map(ToOwned::to_owned);
            let cover_url = opt_str(params, "coverUrl").map(ToOwned::to_owned);
            let cover_local_path = opt_str(params, "coverLocalPath").map(ToOwned::to_owned);
            conn.execute(
                "INSERT INTO ptilo_curation_folders
                 (id, name, description, groupKey, sortOrder, isPinned, coverSourceId, coverWorkId, coverUrl, coverLocalPath, createdAt, updatedAt)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?11);",
                params![
                    id,
                    name,
                    description,
                    group_key,
                    sort_order,
                    is_pinned,
                    cover_source_id,
                    cover_work_id,
                    cover_url,
                    cover_local_path,
                    now_ms
                ],
            )
            .map_err(sql_err)?;
            envelope(resolve_folder_json(conn, &id)?.unwrap_or_else(|| json!({ "id": id })))
        }
        "curation.folders.update" => {
            let id = opt_str(params, "id")
                .or_else(|| opt_str(params, "folderId"))
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing folder id".into(),
                })?;
            if !folder_exists(conn, id)? {
                return Err(PtiloError::NotFound {
                    message: format!("curation folder not found: {id}"),
                });
            }
            if let Some(name) = opt_str(params, "name") {
                conn.execute(
                    "UPDATE ptilo_curation_folders SET name = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, name, now_ms],
                )
                .map_err(sql_err)?;
            }
            if let Some(desc) = params.get("description").and_then(Value::as_str) {
                conn.execute(
                    "UPDATE ptilo_curation_folders SET description = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, desc.trim(), now_ms],
                )
                .map_err(sql_err)?;
            }
            if let Some(gk) = params.get("groupKey").and_then(Value::as_str) {
                conn.execute(
                    "UPDATE ptilo_curation_folders SET groupKey = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, gk.trim(), now_ms],
                )
                .map_err(sql_err)?;
            }
            if let Some(pinned) = params.get("isPinned").and_then(Value::as_bool) {
                conn.execute(
                    "UPDATE ptilo_curation_folders SET isPinned = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, i64::from(pinned), now_ms],
                )
                .map_err(sql_err)?;
            }
            if let Some(order) = params.get("sortOrder").and_then(Value::as_i64) {
                conn.execute(
                    "UPDATE ptilo_curation_folders SET sortOrder = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, order, now_ms],
                )
                .map_err(sql_err)?;
            }
            if params.get("coverSourceId").is_some() {
                let v = opt_str(params, "coverSourceId").map(|s| normalize_source_id(Some(s)));
                conn.execute(
                    "UPDATE ptilo_curation_folders SET coverSourceId = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, v, now_ms],
                )
                .map_err(sql_err)?;
            }
            if params.get("coverWorkId").is_some() {
                let v = opt_str(params, "coverWorkId").map(ToOwned::to_owned);
                conn.execute(
                    "UPDATE ptilo_curation_folders SET coverWorkId = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, v, now_ms],
                )
                .map_err(sql_err)?;
            }
            if params.get("coverUrl").is_some() {
                let v = opt_str(params, "coverUrl").map(ToOwned::to_owned);
                conn.execute(
                    "UPDATE ptilo_curation_folders SET coverUrl = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, v, now_ms],
                )
                .map_err(sql_err)?;
            }
            if params.get("coverLocalPath").is_some() {
                let v = opt_str(params, "coverLocalPath").map(ToOwned::to_owned);
                conn.execute(
                    "UPDATE ptilo_curation_folders SET coverLocalPath = ?2, updatedAt = ?3 WHERE id = ?1;",
                    params![id, v, now_ms],
                )
                .map_err(sql_err)?;
            }
            envelope(resolve_folder_json(conn, id)?.unwrap_or_else(|| json!({ "id": id })))
        }
        "curation.folders.delete" => {
            let id = opt_str(params, "id")
                .or_else(|| opt_str(params, "folderId"))
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing folder id".into(),
                })?;
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            let removed_items = tx
                .execute(
                    "DELETE FROM ptilo_curation_folder_items WHERE folderId = ?1;",
                    params![id],
                )
                .map_err(sql_err)?;
            let deleted = tx
                .execute(
                    "DELETE FROM ptilo_curation_folders WHERE id = ?1;",
                    params![id],
                )
                .map_err(sql_err)?;
            tx.commit().map_err(sql_err)?;
            envelope(json!({
                "id": id,
                "deleted": deleted > 0,
                "removedItems": removed_items,
            }))
        }
        "curation.folders.reorder" => {
            let ids = params
                .get("folderIds")
                .and_then(Value::as_array)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing folderIds array".into(),
                })?;
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            for (idx, id_val) in ids.iter().enumerate() {
                if let Some(fid) = id_val.as_str().map(str::trim).filter(|s| !s.is_empty()) {
                    tx.execute(
                        "UPDATE ptilo_curation_folders SET sortOrder = ?2, updatedAt = ?3 WHERE id = ?1;",
                        params![fid, idx as i64, now_ms],
                    )
                    .map_err(sql_err)?;
                }
            }
            tx.commit().map_err(sql_err)?;
            envelope(json!({ "reordered": ids.len() }))
        }
        _ => return items::try_dispatch_items(conn, method, params, now_ms),
    };
    Ok(Some(out))
}

mod items;
mod sync;
pub use sync::{
    load_curation_folders_sync_value, load_curation_folders_value, prune_synced_curation_folders,
    restore_curation_folders_sync,
};

#[cfg(test)]
mod tests;
