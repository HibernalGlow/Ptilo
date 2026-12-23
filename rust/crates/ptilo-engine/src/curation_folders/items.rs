use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

use super::{
    count_folder_items, envelope, folder_exists, list_items, next_item_position, opt_str, sql_err,
    work_id_string,
};
use crate::tag_allowlist_and_conflict::normalize_source_id;

pub(super) fn try_dispatch_items(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "curation.items.list" => {
            let folder_id =
                opt_str(params, "folderId").ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing folderId".into(),
                })?;
            let sort = opt_str(params, "sort").unwrap_or("manual");
            let limit = params
                .get("limit")
                .and_then(Value::as_i64)
                .unwrap_or(100)
                .clamp(1, 500);
            let offset = params
                .get("offset")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let items = list_items(conn, folder_id, sort, limit, offset)?;
            let total = count_folder_items(conn, folder_id);
            envelope(json!({
                "folderId": folder_id,
                "items": items,
                "total": total,
            }))
        }
        "curation.items.batch_add" => {
            let folder_id =
                opt_str(params, "folderId").ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing folderId".into(),
                })?;
            if !folder_exists(conn, folder_id)? {
                return Err(PtiloError::NotFound {
                    message: format!("curation folder not found: {folder_id}"),
                });
            }
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing items array".into(),
                })?;
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            let mut next_pos = next_item_position(&tx, folder_id);
            let mut added = 0usize;
            let mut skipped = 0usize;
            for item in items {
                let Some(work_id) = work_id_string(item) else {
                    skipped += 1;
                    continue;
                };
                let source_id = normalize_source_id(
                    item.get("sourceId")
                        .or_else(|| item.get("source"))
                        .and_then(Value::as_str),
                );
                let work_type = item
                    .get("workType")
                    .and_then(Value::as_str)
                    .unwrap_or("illust")
                    .trim();
                let title = item
                    .get("title")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                let author_name = item
                    .get("authorName")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                let cover_url = item
                    .get("coverUrl")
                    .or_else(|| item.get("previewUrl"))
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                let note = item
                    .get("note")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                let added_at = item
                    .get("addedAt")
                    .and_then(Value::as_i64)
                    .unwrap_or(now_ms);
                let changed = tx
                    .execute(
                        "INSERT OR IGNORE INTO ptilo_curation_folder_items
                         (folderId, sourceId, workId, workType, title, authorName, coverUrl, note, position, addedAt)
                         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10);",
                        params![
                            folder_id,
                            source_id,
                            work_id,
                            work_type,
                            title,
                            author_name,
                            cover_url,
                            note,
                            next_pos,
                            added_at
                        ],
                    )
                    .map_err(sql_err)?;
                if changed > 0 {
                    added += 1;
                    next_pos += 1;
                } else {
                    skipped += 1;
                }
            }
            if added > 0 {
                tx.execute(
                    "UPDATE ptilo_curation_folders SET updatedAt = ?2 WHERE id = ?1;",
                    params![folder_id, now_ms],
                )
                .map_err(sql_err)?;
            }
            let total = count_folder_items(&tx, folder_id);
            tx.commit().map_err(sql_err)?;
            envelope(json!({
                "folderId": folder_id,
                "added": added,
                "skipped": skipped,
                "total": total,
            }))
        }
        "curation.items.batch_remove" => {
            let folder_id =
                opt_str(params, "folderId").ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing folderId".into(),
                })?;
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing items array".into(),
                })?;
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            let mut removed = 0usize;
            for item in items {
                let Some(work_id) = work_id_string(item) else {
                    continue;
                };
                let source_id = normalize_source_id(
                    item.get("sourceId")
                        .or_else(|| item.get("source"))
                        .and_then(Value::as_str),
                );
                removed += tx
                    .execute(
                        "DELETE FROM ptilo_curation_folder_items
                         WHERE folderId = ?1 AND sourceId = ?2 AND workId = ?3;",
                        params![folder_id, source_id, work_id],
                    )
                    .map_err(sql_err)?;
            }
            if removed > 0 {
                tx.execute(
                    "UPDATE ptilo_curation_folders SET updatedAt = ?2 WHERE id = ?1;",
                    params![folder_id, now_ms],
                )
                .map_err(sql_err)?;
            }
            let total = count_folder_items(&tx, folder_id);
            tx.commit().map_err(sql_err)?;
            envelope(json!({
                "folderId": folder_id,
                "removed": removed,
                "total": total,
            }))
        }
        "curation.items.move" => {
            let from_id =
                opt_str(params, "fromFolderId").ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing fromFolderId".into(),
                })?;
            let to_id =
                opt_str(params, "toFolderId").ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing toFolderId".into(),
                })?;
            if !folder_exists(conn, to_id)? {
                return Err(PtiloError::NotFound {
                    message: format!("target curation folder not found: {to_id}"),
                });
            }
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing items array".into(),
                })?;
            if from_id == to_id {
                let total = count_folder_items(conn, to_id);
                return Ok(Some(envelope(json!({
                    "fromFolderId": from_id,
                    "toFolderId": to_id,
                    "moved": 0,
                    "deduped": 0,
                    "toTotal": total,
                }))));
            }
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            let mut next_pos = next_item_position(&tx, to_id);
            let mut moved = 0usize;
            let mut deduped = 0usize;
            for item in items {
                let Some(work_id) = work_id_string(item) else {
                    continue;
                };
                let source_id = normalize_source_id(
                    item.get("sourceId")
                        .or_else(|| item.get("source"))
                        .and_then(Value::as_str),
                );
                let src_row: Option<(String, String, String, String, String, i64)> = tx
                    .query_row(
                        "SELECT workType, title, authorName, coverUrl, note, addedAt
                         FROM ptilo_curation_folder_items
                         WHERE folderId = ?1 AND sourceId = ?2 AND workId = ?3;",
                        params![from_id, source_id, work_id],
                        |r| {
                            Ok((
                                r.get(0)?,
                                r.get(1)?,
                                r.get(2)?,
                                r.get(3)?,
                                r.get(4)?,
                                r.get(5)?,
                            ))
                        },
                    )
                    .optional()
                    .map_err(sql_err)?;
                let Some((work_type, title, author_name, cover_url, note, added_at)) = src_row
                else {
                    continue;
                };
                let inserted = tx
                    .execute(
                        "INSERT OR IGNORE INTO ptilo_curation_folder_items
                         (folderId, sourceId, workId, workType, title, authorName, coverUrl, note, position, addedAt)
                         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10);",
                        params![
                            to_id,
                            source_id,
                            work_id,
                            work_type,
                            title,
                            author_name,
                            cover_url,
                            note,
                            next_pos,
                            added_at
                        ],
                    )
                    .map_err(sql_err)?;
                tx.execute(
                    "DELETE FROM ptilo_curation_folder_items
                     WHERE folderId = ?1 AND sourceId = ?2 AND workId = ?3;",
                    params![from_id, source_id, work_id],
                )
                .map_err(sql_err)?;
                if inserted > 0 {
                    moved += 1;
                    next_pos += 1;
                } else {
                    deduped += 1;
                }
            }
            if moved > 0 || deduped > 0 {
                tx.execute(
                    "UPDATE ptilo_curation_folders SET updatedAt = ?2 WHERE id IN (?1, ?3);",
                    params![from_id, now_ms, to_id],
                )
                .map_err(sql_err)?;
            }
            let to_total = count_folder_items(&tx, to_id);
            tx.commit().map_err(sql_err)?;
            envelope(json!({
                "fromFolderId": from_id,
                "toFolderId": to_id,
                "moved": moved,
                "deduped": deduped,
                "toTotal": to_total,
            }))
        }
        "curation.items.reorder" => {
            let folder_id =
                opt_str(params, "folderId").ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing folderId".into(),
                })?;
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing items array".into(),
                })?;
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            for (idx, item) in items.iter().enumerate() {
                let Some(work_id) = work_id_string(item) else {
                    continue;
                };
                let source_id = normalize_source_id(
                    item.get("sourceId")
                        .or_else(|| item.get("source"))
                        .and_then(Value::as_str),
                );
                tx.execute(
                    "UPDATE ptilo_curation_folder_items
                     SET position = ?4
                     WHERE folderId = ?1 AND sourceId = ?2 AND workId = ?3;",
                    params![folder_id, source_id, work_id, idx as i64],
                )
                .map_err(sql_err)?;
            }
            tx.execute(
                "UPDATE ptilo_curation_folders SET updatedAt = ?2 WHERE id = ?1;",
                params![folder_id, now_ms],
            )
            .map_err(sql_err)?;
            tx.commit().map_err(sql_err)?;
            envelope(json!({ "folderId": folder_id, "reordered": items.len() }))
        }
        "curation.work.memberships" => {
            let work_id = work_id_string(params).ok_or_else(|| PtiloError::InvalidArgument {
                message: "missing workId".into(),
            })?;
            let source_id = normalize_source_id(
                opt_str(params, "sourceId").or_else(|| opt_str(params, "source")),
            );
            let mut stmt = conn
                .prepare(
                    "SELECT folderId FROM ptilo_curation_folder_items
                     WHERE sourceId = ?1 AND workId = ?2
                     ORDER BY addedAt DESC;",
                )
                .map_err(sql_err)?;
            let folder_ids: Vec<String> = stmt
                .query_map(params![source_id, work_id], |r| r.get(0))
                .map_err(sql_err)?
                .filter_map(Result::ok)
                .collect();
            envelope(json!({
                "sourceId": source_id,
                "workId": work_id,
                "folderIds": folder_ids,
            }))
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}
