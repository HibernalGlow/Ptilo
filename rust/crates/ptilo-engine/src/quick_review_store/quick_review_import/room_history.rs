use std::{path::Path, time::Duration};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OpenFlags, params};

use super::sql_err;

pub(super) struct Entry {
    id: i64,
    kind: String,
    title: String,
    author_id: i64,
    author: String,
    cover: String,
    pages: i64,
    visited: i64,
}

pub(super) fn read(path: &Path) -> Result<Vec<Entry>, PtiloError> {
    let conn =
        Connection::open_with_flags(path, OpenFlags::SQLITE_OPEN_READ_ONLY).map_err(sql_err)?;
    conn.busy_timeout(Duration::from_secs(5)).map_err(sql_err)?;
    let mut stmt = conn
        .prepare(
            "WITH pages AS (
             SELECT workId, workType, MAX(pageCount) AS n FROM ptilo_behavior_events
             WHERE eventType = 'WORK_VIEW' AND pageCount > 1 GROUP BY workId, workType
         )
         SELECT h.workId, h.workType, h.title, h.authorId, h.authorName, h.coverUrl,
             COALESCE(p.n, 1), h.visitedAt FROM ptilo_browse_history h
         LEFT JOIN pages p ON p.workId = h.workId AND p.workType = h.workType
         WHERE h.workId > 0 AND h.workType IN ('illust', 'manga', 'ugoira', 'novel');",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok(Entry {
                id: r.get(0)?,
                kind: r.get(1)?,
                title: r.get(2)?,
                author_id: r.get(3)?,
                author: r.get(4)?,
                cover: r.get(5)?,
                pages: r.get(6)?,
                visited: r.get(7)?,
            })
        })
        .map_err(sql_err)?;
    rows.collect::<Result<_, _>>().map_err(sql_err)
}

pub(super) fn merge(
    conn: &Connection,
    entries: Vec<Entry>,
    dry_run: bool,
) -> Result<usize, PtiloError> {
    if entries.is_empty() {
        return Ok(0);
    }
    let mut exists = conn.prepare(
        "SELECT EXISTS(SELECT 1 FROM ptilo_browse_history WHERE workId = ?1 AND workType = ?2);",
    ).map_err(sql_err)?;
    let mut insert = if dry_run {
        None
    } else {
        Some(conn.prepare(
            "INSERT INTO ptilo_browse_history (workId, workType, title, authorId, authorName, coverUrl, pageCount, visitedAt)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)
             ON CONFLICT(workId, workType) DO NOTHING;",
        ).map_err(sql_err)?)
    };
    let mut count = 0;
    for e in entries {
        count += if let Some(stmt) = &mut insert {
            stmt.execute(params![
                e.id,
                e.kind,
                e.title,
                e.author_id,
                e.author,
                e.cover,
                e.pages,
                e.visited
            ])
            .map_err(sql_err)?
        } else {
            usize::from(
                !exists
                    .query_row(params![e.id, e.kind], |r| r.get::<_, bool>(0))
                    .map_err(sql_err)?,
            )
        };
    }
    Ok(count)
}
