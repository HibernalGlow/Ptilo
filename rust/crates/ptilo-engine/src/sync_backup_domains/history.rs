use super::*;

fn ensure_history_meta_columns(conn: &Connection) {
    let _ = conn.execute(
        "ALTER TABLE ptilo_browse_history ADD COLUMN tagsJson TEXT NOT NULL DEFAULT '[]';",
        [],
    );
    let _ = conn.execute(
        "ALTER TABLE ptilo_browse_history ADD COLUMN sourceId TEXT NOT NULL DEFAULT 'pixiv';",
        [],
    );
    let _ = conn.execute(
        "ALTER TABLE ptilo_browse_history ADD COLUMN width INTEGER NOT NULL DEFAULT 0;",
        [],
    );
    let _ = conn.execute(
        "ALTER TABLE ptilo_browse_history ADD COLUMN height INTEGER NOT NULL DEFAULT 0;",
        [],
    );
}

pub fn load_history_value(conn: &Connection) -> Result<Value, PtiloError> {
    ensure_history_meta_columns(conn);
    let mut stmt = match conn.prepare(
        "SELECT workId, workType, title, authorId, authorName, coverUrl, pageCount, width, height, visitedAt, \
         COALESCE(tagsJson, '[]'), COALESCE(NULLIF(sourceId, ''), 'pixiv') \
         FROM ptilo_browse_history ORDER BY visitedAt DESC, workId DESC, workType DESC;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            let tags_raw: String = r.get(10)?;
            let tags: Vec<String> = serde_json::from_str(&tags_raw).unwrap_or_default();
            let source_id: String = r.get(11)?;
            Ok(json!({
                "workId": r.get::<_, i64>(0)?,
                "workType": r.get::<_, String>(1)?,
                "title": r.get::<_, String>(2)?,
                "authorId": r.get::<_, i64>(3)?,
                "authorName": r.get::<_, String>(4)?,
                "coverUrl": r.get::<_, String>(5)?,
                "pageCount": r.get::<_, i64>(6)?,
                "width": r.get::<_, i64>(7)?,
                "height": r.get::<_, i64>(8)?,
                "visitedAt": r.get::<_, i64>(9)?,
                "tags": tags,
                "sourceId": source_id,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn restore_history(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Err(PtiloError::InvalidArgument {
            message: "history.json must be a JSON array".into(),
        });
    };
    ensure_history_meta_columns(conn);
    let mut count = 0usize;
    for item in arr {
        let Some(obj) = item.as_object() else {
            continue;
        };
        let Some(work_id) = obj.get("workId").and_then(Value::as_i64) else {
            continue;
        };
        let work_type = obj
            .get("workType")
            .and_then(Value::as_str)
            .unwrap_or("illust");
        let title = obj.get("title").and_then(Value::as_str).unwrap_or("");
        let author_id = obj.get("authorId").and_then(Value::as_i64).unwrap_or(0);
        let author_name = obj.get("authorName").and_then(Value::as_str).unwrap_or("");
        let cover_url = obj.get("coverUrl").and_then(Value::as_str).unwrap_or("");
        let page_count = obj.get("pageCount").and_then(Value::as_i64).unwrap_or(1);
        let width = obj.get("width").and_then(Value::as_i64).unwrap_or(0).max(0);
        let height = obj
            .get("height")
            .and_then(Value::as_i64)
            .unwrap_or(0)
            .max(0);
        let visited_at = obj
            .get("visitedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let tags_json = if let Some(tags_arr) = obj.get("tags").and_then(Value::as_array) {
            let tags: Vec<String> = tags_arr
                .iter()
                .filter_map(|v| v.as_str().map(str::trim))
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .collect();
            serde_json::to_string(&tags).unwrap_or_else(|_| "[]".to_string())
        } else if let Some(raw) = obj.get("tagsJson").and_then(Value::as_str) {
            raw.to_string()
        } else {
            "[]".to_string()
        };
        let source_id = obj
            .get("sourceId")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or("pixiv");
        conn.execute(
            "INSERT INTO ptilo_browse_history \
             (workId, workType, title, authorId, authorName, coverUrl, pageCount, width, height, visitedAt, tagsJson, sourceId) \
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12) \
             ON CONFLICT(workId, workType) DO UPDATE SET title = excluded.title, \
             authorId = excluded.authorId, authorName = excluded.authorName, \
             coverUrl = excluded.coverUrl, pageCount = excluded.pageCount, \
             width = excluded.width, height = excluded.height, visitedAt = excluded.visitedAt, \
             tagsJson = excluded.tagsJson, sourceId = excluded.sourceId;",
            params![
                work_id,
                work_type,
                title,
                author_id,
                author_name,
                cover_url,
                page_count,
                width,
                height,
                visited_at,
                tags_json,
                source_id
            ],
        )
        .map_err(sql_err)?;
        count += 1;
    }
    Ok(count)
}

/// Apply the remote diff only where the row is unchanged since local capture.
/// Absence in the merged domain is a deletion, not an upsert of an empty list.
pub(crate) fn apply_sync_history(
    conn: &Connection,
    before: &Value,
    after: &Value,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let current = load_history_value(conn)?;
    let before = history_by_key(before);
    let after = history_by_key(after);
    let current = history_by_key(&current);
    let mut updates = Vec::new();
    for (key, target) in &after {
        let prior = before.get(key);
        if prior != Some(target) && current.get(key) == prior {
            updates.push((*target).clone());
        }
    }
    for key in before.keys().filter(|key| !after.contains_key(*key)) {
        if current.get(key) == before.get(key) {
            conn.execute(
                "DELETE FROM ptilo_browse_history WHERE workId = ?1 AND workType = ?2;",
                params![key.0, key.1],
            )
            .map_err(sql_err)?;
        }
    }
    restore_history(conn, &Value::Array(updates), now_ms)?;
    Ok(())
}

/// Removes local browse history rows that are absent from the merged cloud sync snapshot.
pub(crate) fn prune_synced_history(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<(i64, String)> = arr
        .iter()
        .filter_map(|item| {
            let wid = item.get("workId").and_then(Value::as_i64)?;
            let wt = item
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust")
                .to_string();
            Some((wid, wt))
        })
        .collect();
    let existing = load_history_value(conn)?;
    for row in existing.as_array().into_iter().flatten() {
        let Some(wid) = row.get("workId").and_then(Value::as_i64) else {
            continue;
        };
        let wt = row
            .get("workType")
            .and_then(Value::as_str)
            .unwrap_or("illust");
        if !keep.contains(&(wid, wt.to_string())) {
            conn.execute(
                "DELETE FROM ptilo_browse_history WHERE workId = ?1 AND workType = ?2;",
                params![wid, wt],
            )
            .map_err(sql_err)?;
        }
    }
    Ok(())
}

fn history_by_key(value: &Value) -> std::collections::BTreeMap<(i64, &str), &Value> {
    value
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(|row| {
            Some((
                (
                    row["workId"].as_i64()?,
                    row["workType"].as_str().unwrap_or("illust"),
                ),
                row,
            ))
        })
        .collect()
}
