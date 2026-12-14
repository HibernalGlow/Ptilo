use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde_json::{Value, json};

use super::sql_err;

/// Private Review page contract. The normal history RPC keeps its array response and limit.
pub(super) fn page(conn: &Connection, cursor: &Value) -> Result<Value, PtiloError> {
    const PAGE_SIZE: usize = 128;
    crate::local_extended::ensure_history_meta_columns(conn);
    let mut stmt = conn
        .prepare(
            "SELECT workId, workType, title, authorId, authorName, coverUrl, pageCount, width, height, visitedAt
         FROM ptilo_browse_history
         WHERE workType IN ('illust', 'manga', 'ugoira', 'artwork')
           AND (?1 IS NULL OR (visitedAt, workId, workType) < (?1, ?2, ?3))
         ORDER BY visitedAt DESC, workId DESC, workType DESC LIMIT ?4;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map(
            params![
                cursor[0].as_i64(),
                cursor[1].as_i64(),
                cursor[2].as_str(),
                (PAGE_SIZE + 1) as i64
            ],
            |r| {
                Ok(json!({
                    "workId": r.get::<_, i64>(0)?, "workType": r.get::<_, String>(1)?,
                    "title": r.get::<_, String>(2)?, "authorId": r.get::<_, i64>(3)?,
                    "authorName": r.get::<_, String>(4)?, "coverUrl": r.get::<_, String>(5)?,
                    "pageCount": r.get::<_, i64>(6)?, "width": r.get::<_, i64>(7)?,
                    "height": r.get::<_, i64>(8)?, "visitedAt": r.get::<_, i64>(9)?,
                }))
            },
        )
        .map_err(sql_err)?;
    let mut items = rows.collect::<Result<Vec<_>, _>>().map_err(sql_err)?;
    let next = if items.len() > PAGE_SIZE {
        items.pop();
        let last = &items[PAGE_SIZE - 1];
        json!([last["visitedAt"], last["workId"], last["workType"]])
    } else {
        Value::Null
    };
    Ok(json!({ "ok": true, "data": { "items": items, "nextCursor": next } }))
}
