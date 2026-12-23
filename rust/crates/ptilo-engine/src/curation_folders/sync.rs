use std::collections::HashSet;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde_json::{Value, json};

use super::{folder_exists, opt_str, sql_err, work_id_string};
use crate::tag_allowlist_and_conflict::normalize_source_id;

pub fn load_curation_folders_sync_value(conn: &Connection) -> Result<Option<Value>, PtiloError> {
    let mut g_stmt = conn
        .prepare(
            "SELECT groupKey, name, sortOrder, createdAt, updatedAt
             FROM ptilo_curation_groups
             ORDER BY sortOrder ASC, createdAt ASC;",
        )
        .map_err(sql_err)?;
    let groups: Vec<Value> = g_stmt
        .query_map([], |r| {
            Ok(json!({
                "groupKey": r.get::<_, String>(0)?,
                "name": r.get::<_, String>(1)?,
                "sortOrder": r.get::<_, i64>(2)?,
                "createdAt": r.get::<_, i64>(3)?,
                "updatedAt": r.get::<_, i64>(4)?,
            }))
        })
        .map_err(sql_err)?
        .filter_map(Result::ok)
        .collect();

    let mut f_stmt = conn
        .prepare(
            "SELECT id, name, description, groupKey, sortOrder, isPinned,
                    coverSourceId, coverWorkId, coverUrl, coverLocalPath, createdAt, updatedAt
             FROM ptilo_curation_folders
             ORDER BY isPinned DESC, sortOrder ASC, updatedAt DESC;",
        )
        .map_err(sql_err)?;
    let folders: Vec<Value> = f_stmt
        .query_map([], |r| {
            Ok(json!({
                "id": r.get::<_, String>(0)?,
                "name": r.get::<_, String>(1)?,
                "description": r.get::<_, String>(2)?,
                "groupKey": r.get::<_, String>(3)?,
                "sortOrder": r.get::<_, i64>(4)?,
                "isPinned": r.get::<_, i64>(5)? != 0,
                "coverSourceId": r.get::<_, Option<String>>(6)?,
                "coverWorkId": r.get::<_, Option<String>>(7)?,
                "coverUrl": r.get::<_, Option<String>>(8)?,
                "coverLocalPath": r.get::<_, Option<String>>(9)?,
                "createdAt": r.get::<_, i64>(10)?,
                "updatedAt": r.get::<_, i64>(11)?,
            }))
        })
        .map_err(sql_err)?
        .filter_map(Result::ok)
        .collect();

    if groups.is_empty() && folders.is_empty() {
        return Ok(None);
    }

    let mut i_stmt = conn
        .prepare(
            "SELECT folderId, sourceId, workId, workType, title, authorName, coverUrl, note, position, addedAt
             FROM ptilo_curation_folder_items
             ORDER BY folderId ASC, position ASC, addedAt ASC;",
        )
        .map_err(sql_err)?;
    let items: Vec<Value> = i_stmt
        .query_map([], |r| {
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
        .map_err(sql_err)?
        .filter_map(Result::ok)
        .collect();

    Ok(Some(json!({
        "groups": groups,
        "folders": folders,
        "items": items,
    })))
}

pub fn load_curation_folders_value(conn: &Connection) -> Result<Value, PtiloError> {
    Ok(load_curation_folders_sync_value(conn)?.unwrap_or(Value::Null))
}

/// 幂等合并恢复 `curationFolders` 同步域（保留较晚的 `updatedAt` / `addedAt`）。
pub fn restore_curation_folders_sync(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let tx = conn.unchecked_transaction().map_err(sql_err)?;
    let mut count = 0usize;

    if let Some(groups) = obj.get("groups").and_then(Value::as_array) {
        for g in groups {
            let Some(gk) = g.get("groupKey").and_then(Value::as_str).map(str::trim) else {
                continue;
            };
            let Some(name) = g.get("name").and_then(Value::as_str).map(str::trim) else {
                continue;
            };
            if gk.is_empty() || name.is_empty() {
                continue;
            }
            let sort_order = g.get("sortOrder").and_then(Value::as_i64).unwrap_or(0);
            let created_at = g.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
            let updated_at = g.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
            tx.execute(
                "INSERT INTO ptilo_curation_groups (groupKey, name, sortOrder, createdAt, updatedAt)
                 VALUES (?1, ?2, ?3, ?4, ?5)
                 ON CONFLICT(groupKey) DO UPDATE SET
                   name = CASE WHEN excluded.updatedAt >= ptilo_curation_groups.updatedAt THEN excluded.name ELSE ptilo_curation_groups.name END,
                   sortOrder = CASE WHEN excluded.updatedAt >= ptilo_curation_groups.updatedAt THEN excluded.sortOrder ELSE ptilo_curation_groups.sortOrder END,
                   updatedAt = MAX(ptilo_curation_groups.updatedAt, excluded.updatedAt);",
                params![gk, name, sort_order, created_at, updated_at],
            )
            .map_err(sql_err)?;
            count += 1;
        }
    }

    if let Some(folders) = obj.get("folders").and_then(Value::as_array) {
        for f in folders {
            let Some(id) = f.get("id").and_then(Value::as_str).map(str::trim) else {
                continue;
            };
            let Some(name) = f.get("name").and_then(Value::as_str).map(str::trim) else {
                continue;
            };
            if id.is_empty() || name.is_empty() {
                continue;
            }
            let desc = f.get("description").and_then(Value::as_str).unwrap_or("");
            let gk = f.get("groupKey").and_then(Value::as_str).unwrap_or("");
            let sort_order = f.get("sortOrder").and_then(Value::as_i64).unwrap_or(0);
            let is_pinned = i64::from(f.get("isPinned").and_then(Value::as_bool).unwrap_or(false));
            let c_src = opt_str(f, "coverSourceId").map(|s| normalize_source_id(Some(s)));
            let c_wid = opt_str(f, "coverWorkId").map(ToOwned::to_owned);
            let c_url = opt_str(f, "coverUrl").map(ToOwned::to_owned);
            let c_local = opt_str(f, "coverLocalPath").map(ToOwned::to_owned);
            let created_at = f.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
            let updated_at = f.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
            tx.execute(
                "INSERT INTO ptilo_curation_folders
                 (id, name, description, groupKey, sortOrder, isPinned, coverSourceId, coverWorkId, coverUrl, coverLocalPath, createdAt, updatedAt)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12)
                 ON CONFLICT(id) DO UPDATE SET
                   name = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.name ELSE ptilo_curation_folders.name END,
                   description = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.description ELSE ptilo_curation_folders.description END,
                   groupKey = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.groupKey ELSE ptilo_curation_folders.groupKey END,
                   sortOrder = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.sortOrder ELSE ptilo_curation_folders.sortOrder END,
                   isPinned = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.isPinned ELSE ptilo_curation_folders.isPinned END,
                   coverSourceId = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.coverSourceId ELSE ptilo_curation_folders.coverSourceId END,
                   coverWorkId = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.coverWorkId ELSE ptilo_curation_folders.coverWorkId END,
                   coverUrl = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.coverUrl ELSE ptilo_curation_folders.coverUrl END,
                   coverLocalPath = CASE WHEN excluded.updatedAt >= ptilo_curation_folders.updatedAt THEN excluded.coverLocalPath ELSE ptilo_curation_folders.coverLocalPath END,
                   updatedAt = MAX(ptilo_curation_folders.updatedAt, excluded.updatedAt);",
                params![id, name, desc, gk, sort_order, is_pinned, c_src, c_wid, c_url, c_local, created_at, updated_at],
            )
            .map_err(sql_err)?;
            count += 1;
        }
    }

    if let Some(items) = obj.get("items").and_then(Value::as_array) {
        for item in items {
            let Some(fid) = item.get("folderId").and_then(Value::as_str).map(str::trim) else {
                continue;
            };
            let Some(wid) = work_id_string(item) else {
                continue;
            };
            if fid.is_empty() || !folder_exists(&tx, fid)? {
                continue;
            }
            let sid = normalize_source_id(item.get("sourceId").and_then(Value::as_str));
            let wtype = item
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            let title = item.get("title").and_then(Value::as_str).unwrap_or("");
            let author = item.get("authorName").and_then(Value::as_str).unwrap_or("");
            let cover = item.get("coverUrl").and_then(Value::as_str).unwrap_or("");
            let note = item.get("note").and_then(Value::as_str).unwrap_or("");
            let pos = item.get("position").and_then(Value::as_i64).unwrap_or(0);
            let added_at = item
                .get("addedAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            tx.execute(
                "INSERT INTO ptilo_curation_folder_items
                 (folderId, sourceId, workId, workType, title, authorName, coverUrl, note, position, addedAt)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)
                 ON CONFLICT(folderId, sourceId, workId) DO UPDATE SET
                   workType = CASE WHEN excluded.addedAt >= ptilo_curation_folder_items.addedAt THEN excluded.workType ELSE ptilo_curation_folder_items.workType END,
                   title = CASE WHEN excluded.addedAt >= ptilo_curation_folder_items.addedAt THEN excluded.title ELSE ptilo_curation_folder_items.title END,
                   authorName = CASE WHEN excluded.addedAt >= ptilo_curation_folder_items.addedAt THEN excluded.authorName ELSE ptilo_curation_folder_items.authorName END,
                   coverUrl = CASE WHEN excluded.addedAt >= ptilo_curation_folder_items.addedAt THEN excluded.coverUrl ELSE ptilo_curation_folder_items.coverUrl END,
                   note = CASE WHEN excluded.addedAt >= ptilo_curation_folder_items.addedAt THEN excluded.note ELSE ptilo_curation_folder_items.note END,
                   position = CASE WHEN excluded.addedAt >= ptilo_curation_folder_items.addedAt THEN excluded.position ELSE ptilo_curation_folder_items.position END,
                   addedAt = MAX(ptilo_curation_folder_items.addedAt, excluded.addedAt);",
                params![fid, sid, wid, wtype, title, author, cover, note, pos, added_at],
            )
            .map_err(sql_err)?;
            count += 1;
        }
    }

    tx.commit().map_err(sql_err)?;
    Ok(count)
}

/// 剪枝同步快照中已移除的分组、画单与条目。
pub fn prune_synced_curation_folders(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let tx = conn.unchecked_transaction().map_err(sql_err)?;

    if let Some(groups) = obj.get("groups").and_then(Value::as_array) {
        let keep: HashSet<String> = groups
            .iter()
            .filter_map(|g| g.get("groupKey").and_then(Value::as_str).map(str::trim))
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .collect();
        let existing: Vec<String> = tx
            .prepare("SELECT groupKey FROM ptilo_curation_groups;")
            .map_err(sql_err)?
            .query_map([], |r| r.get(0))
            .map_err(sql_err)?
            .filter_map(Result::ok)
            .collect();
        for gk in existing {
            if !keep.contains(&gk) {
                tx.execute(
                    "UPDATE ptilo_curation_folders SET groupKey = '' WHERE groupKey = ?1;",
                    params![gk],
                )
                .map_err(sql_err)?;
                tx.execute(
                    "DELETE FROM ptilo_curation_groups WHERE groupKey = ?1;",
                    params![gk],
                )
                .map_err(sql_err)?;
            }
        }
    }

    if let Some(folders) = obj.get("folders").and_then(Value::as_array) {
        let keep: HashSet<String> = folders
            .iter()
            .filter_map(|f| f.get("id").and_then(Value::as_str).map(str::trim))
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .collect();
        let existing: Vec<String> = tx
            .prepare("SELECT id FROM ptilo_curation_folders;")
            .map_err(sql_err)?
            .query_map([], |r| r.get(0))
            .map_err(sql_err)?
            .filter_map(Result::ok)
            .collect();
        for fid in existing {
            if !keep.contains(&fid) {
                tx.execute(
                    "DELETE FROM ptilo_curation_folder_items WHERE folderId = ?1;",
                    params![fid],
                )
                .map_err(sql_err)?;
                tx.execute(
                    "DELETE FROM ptilo_curation_folders WHERE id = ?1;",
                    params![fid],
                )
                .map_err(sql_err)?;
            }
        }
    }

    if let Some(items) = obj.get("items").and_then(Value::as_array) {
        let keep: HashSet<(String, String, String)> = items
            .iter()
            .filter_map(|it| {
                let fid = it.get("folderId").and_then(Value::as_str)?.trim();
                let wid = work_id_string(it)?;
                let sid = normalize_source_id(it.get("sourceId").and_then(Value::as_str));
                Some((fid.to_string(), sid, wid))
            })
            .collect();
        let existing: Vec<(String, String, String)> = tx
            .prepare("SELECT folderId, sourceId, workId FROM ptilo_curation_folder_items;")
            .map_err(sql_err)?
            .query_map([], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))
            .map_err(sql_err)?
            .filter_map(Result::ok)
            .collect();
        for (fid, sid, wid) in existing {
            if !keep.contains(&(fid.clone(), sid.clone(), wid.clone())) {
                tx.execute(
                    "DELETE FROM ptilo_curation_folder_items
                     WHERE folderId = ?1 AND sourceId = ?2 AND workId = ?3;",
                    params![fid, sid, wid],
                )
                .map_err(sql_err)?;
            }
        }
    }

    tx.commit().map_err(sql_err)?;
    Ok(())
}

