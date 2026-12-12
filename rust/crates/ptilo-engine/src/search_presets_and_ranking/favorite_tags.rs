//! 收藏标签：墓碑 schema 迁移、状态写入、同步记录导出与 LWW 恢复。

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

use super::sql_err;

/// 旧库迁移：补齐 `updatedAt` / `deleted` 墓碑列（幂等）。
pub fn ensure_favorite_tags_schema(conn: &Connection) -> Result<(), PtiloError> {
    let mut stmt = match conn.prepare("SELECT name FROM pragma_table_info('ptilo_favorite_tags');")
    {
        Ok(s) => s,
        Err(_) => return Ok(()),
    };
    let cols: Vec<String> = stmt
        .query_map([], |r| r.get::<_, String>(0))
        .map_err(sql_err)?
        .filter_map(Result::ok)
        .collect();
    if cols.is_empty() {
        return Ok(());
    }
    if !cols.iter().any(|c| c == "updatedAt") {
        conn.execute_batch(
            "ALTER TABLE ptilo_favorite_tags ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0;
             UPDATE ptilo_favorite_tags SET updatedAt = createdAt;",
        )
        .map_err(sql_err)?;
    }
    if !cols.iter().any(|c| c == "deleted") {
        conn.execute_batch(
            "ALTER TABLE ptilo_favorite_tags ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0;",
        )
        .map_err(sql_err)?;
    }
    Ok(())
}

/// 收藏/取消收藏统一写记录：取消时保留墓碑以便跨设备传播删除。
pub fn set_favorite_tag_state(
    conn: &Connection,
    tag: &str,
    favorited: bool,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "INSERT INTO ptilo_favorite_tags (tag, createdAt, updatedAt, deleted) VALUES (?1, ?2, ?2, ?3)
         ON CONFLICT(tag) DO UPDATE SET updatedAt = excluded.updatedAt, deleted = excluded.deleted,
           createdAt = CASE WHEN ptilo_favorite_tags.deleted = 1 AND excluded.deleted = 0
                            THEN excluded.createdAt ELSE ptilo_favorite_tags.createdAt END;",
        params![tag, now_ms, i64::from(!favorited)],
    )
    .map_err(sql_err)?;
    Ok(())
}

/// 同步记录（含墓碑）：`[{key, name, updatedAt, deleted}]`。
pub fn load_favorite_tag_records(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    ensure_favorite_tags_schema(conn)?;
    let mut stmt = match conn
        .prepare("SELECT tag, updatedAt, deleted FROM ptilo_favorite_tags ORDER BY createdAt DESC;")
    {
        Ok(s) => s,
        Err(_) => return Ok(Vec::new()),
    };
    let rows = stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, i64>(1)?,
                r.get::<_, i64>(2)?,
            ))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        let (tag, ts, del) = r.map_err(sql_err)?;
        out.push(json!({
            "key": tag.to_ascii_lowercase(), "name": tag, "updatedAt": ts, "deleted": del != 0
        }));
    }
    Ok(out)
}

pub fn load_favorite_tags(conn: &Connection) -> Result<Vec<String>, PtiloError> {
    let _ = ensure_favorite_tags_schema(conn);
    let mut stmt = match conn
        .prepare("SELECT tag FROM ptilo_favorite_tags WHERE deleted = 0 ORDER BY createdAt DESC;")
    {
        Ok(s) => s,
        Err(_) => return Ok(Vec::new()),
    };
    let rows = stmt
        .query_map([], |r| r.get::<_, String>(0))
        .map_err(sql_err)?;
    let mut tags = Vec::new();
    for r in rows {
        tags.push(r.map_err(sql_err)?);
    }
    Ok(tags)
}

pub fn restore_favorite_tags(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let list = val
        .as_array()
        .or_else(|| val.get("tags").and_then(Value::as_array));
    let Some(arr) = list else {
        return Ok(0);
    };
    ensure_favorite_tags_schema(conn)?;
    let mut count = 0usize;
    for item in arr {
        let tag = item
            .as_str()
            .or_else(|| item.get("tag").and_then(Value::as_str))
            .or_else(|| item.get("name").and_then(Value::as_str))
            .unwrap_or("")
            .trim();
        if tag.is_empty() {
            continue;
        }
        let deleted = item.get("deleted").and_then(Value::as_bool) == Some(true);
        // 纯字符串旧格式没有时间戳：按当前时间视为一次新增。
        let ts = item
            .get("updatedAt")
            .and_then(Value::as_i64)
            .filter(|t| *t > 0)
            .unwrap_or(now_ms);
        // 只接受不比本地更旧的记录（LWW，墓碑在同一时间戳胜出）。
        let local: Option<(i64, i64)> = conn
            .query_row(
                "SELECT updatedAt, deleted FROM ptilo_favorite_tags WHERE tag = ?1;",
                params![tag],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()
            .map_err(sql_err)?;
        if let Some((lts, ldel)) = local {
            let incoming = ts.saturating_mul(2) + i64::from(deleted);
            if incoming < lts.saturating_mul(2) + ldel {
                continue;
            }
        }
        set_favorite_tag_state(conn, tag, !deleted, ts)?;
        if !deleted {
            count += 1;
        }
    }
    Ok(count)
}
