//! 镜像增量维护（对齐 Shaft `BookmarkMirrorDao.deleteTarget` / `reconcileHeadWindow`）：
//! - `mirror.remove_target`：取消收藏被服务端确认后，跨公开/悄悄两个书架就地删除并清标签；
//! - `mirror.reconcile_window`：表头滑窗对账，清掉远端已取消的行；`ceilingSeq` 保护同步在途中的本地新收藏。

use ptilo_contracts::PtiloError;
use rusqlite::types::Value as SqlValue;
use rusqlite::{Connection, params, params_from_iter};
use serde_json::{Value, json};

use super::sql_err;

pub(super) fn try_dispatch(
    conn: &Connection,
    method: &str,
    params: &Value,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "mirror.remove_target" => {
            let target_id = params
                .get("targetId")
                .or_else(|| params.get("illustId"))
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let content = params
                .get("contentType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            let removed = remove_target(conn, content, target_id)?;
            json!({ "ok": true, "data": { "targetId": target_id, "removed": removed } })
        }
        "mirror.reconcile_window" => {
            let shelf = super::shelf_key(params);
            let max_seq = params.get("maxRemoteSeq").and_then(Value::as_i64);
            let min_seq = params.get("minRemoteSeq").and_then(Value::as_i64);
            let ceiling = params
                .get("ceilingSeq")
                .and_then(Value::as_i64)
                .unwrap_or(i64::MAX);
            let retained: Vec<i64> = params
                .get("retainedIds")
                .and_then(Value::as_array)
                .map(|a| a.iter().filter_map(Value::as_i64).collect())
                .unwrap_or_default();
            let removed = reconcile_window(conn, &shelf, max_seq, min_seq, ceiling, &retained)?;
            json!({ "ok": true, "data": { "shelfKey": shelf, "removed": removed } })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

/// 跨公开/悄悄两架删除：调用点拿到的 restrict 未必是当初收藏用的那个。
pub(crate) fn remove_target(
    conn: &Connection,
    content_type: &str,
    target_id: i64,
) -> Result<usize, PtiloError> {
    if target_id <= 0 {
        return Ok(0);
    }
    let shelves = [
        format!("{content_type}_public"),
        format!("{content_type}_private"),
    ];
    let mut removed = 0usize;
    for shelf in &shelves {
        removed += conn
            .execute(
                "DELETE FROM bookmark_mirror_table WHERE shelfKey = ?1 AND targetId = ?2;",
                params![shelf, target_id],
            )
            .map_err(sql_err)?;
        conn.execute(
            "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ?1 AND targetId = ?2;",
            params![shelf, target_id],
        )
        .map_err(sql_err)?;
        refresh_total(conn, shelf)?;
    }
    Ok(removed)
}

/// 表头滑窗对账：
/// 1. 删除序号高于远端首项、且不超过 `ceiling` 的孤儿表头；
/// 2. 在远端窗口 `[min, max]` 内删除未出现在 `retained` 的行（闭合空洞）。
pub(crate) fn reconcile_window(
    conn: &Connection,
    shelf: &str,
    max_seq: Option<i64>,
    min_seq: Option<i64>,
    ceiling: i64,
    retained: &[i64],
) -> Result<usize, PtiloError> {
    let mut removed = 0usize;
    if let Some(max) = max_seq {
        removed += conn
            .execute(
                "DELETE FROM bookmark_mirror_table WHERE shelfKey = ?1 AND bookmarkSeq > ?2 AND bookmarkSeq <= ?3;",
                params![shelf, max, ceiling],
            )
            .map_err(sql_err)?;
    }
    if let (Some(lo), Some(hi)) = (min_seq, max_seq)
        && !retained.is_empty()
    {
        let (bottom, top) = (lo.min(hi), lo.max(hi));
        let placeholders = vec!["?"; retained.len()].join(",");
        let sql = format!(
            "DELETE FROM bookmark_mirror_table WHERE shelfKey = ? AND bookmarkSeq BETWEEN ? AND ? \
             AND targetId NOT IN ({placeholders});"
        );
        let mut args: Vec<SqlValue> = vec![
            SqlValue::Text(shelf.to_string()),
            SqlValue::Integer(bottom),
            SqlValue::Integer(top),
        ];
        args.extend(retained.iter().map(|id| SqlValue::Integer(*id)));
        removed += conn
            .execute(&sql, params_from_iter(args))
            .map_err(sql_err)?;
    }
    if removed > 0 {
        conn.execute(
            "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ?1 AND targetId NOT IN \
             (SELECT targetId FROM bookmark_mirror_table WHERE shelfKey = ?1);",
            params![shelf],
        )
        .map_err(sql_err)?;
        refresh_total(conn, shelf)?;
    }
    Ok(removed)
}

fn refresh_total(conn: &Connection, shelf: &str) -> Result<(), PtiloError> {
    conn.execute(
        "UPDATE bookmark_mirror_state_table SET totalCount = \
         (SELECT COUNT(*) FROM bookmark_mirror_table WHERE shelfKey = ?1) WHERE shelfKey = ?1;",
        params![shelf],
    )
    .map_err(sql_err)?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn conn_with(rows: &[(i64, i64)]) -> Connection {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(super::super::BOOKMARK_MIRROR_TABLES_SQL)
            .unwrap();
        for (id, seq) in rows {
            conn.execute(
                "INSERT INTO bookmark_mirror_table (shelfKey, targetId, bookmarkSeq) VALUES ('illust_public', ?1, ?2);",
                params![id, seq],
            )
            .unwrap();
            conn.execute(
                "INSERT INTO bookmark_mirror_tag_table (shelfKey, targetId, tagName) VALUES ('illust_public', ?1, 't');",
                params![id],
            )
            .unwrap();
        }
        conn
    }

    fn ids(conn: &Connection) -> Vec<i64> {
        let mut s = conn
            .prepare("SELECT targetId FROM bookmark_mirror_table ORDER BY targetId;")
            .unwrap();
        s.query_map([], |r| r.get(0))
            .unwrap()
            .map(Result::unwrap)
            .collect()
    }

    #[test]
    fn prunes_orphan_head_above_remote_top() {
        let c = conn_with(&[(100, 1000), (101, 999), (102, 998)]);
        let n = reconcile_window(
            &c,
            "illust_public",
            Some(999),
            Some(998),
            2_000_000,
            &[101, 102],
        )
        .unwrap();
        assert_eq!(n, 1);
        assert_eq!(ids(&c), vec![101, 102]);
    }

    #[test]
    fn closes_hole_inside_window_and_cleans_tags() {
        let c = conn_with(&[(200, 500), (201, 499), (202, 498)]);
        let n = reconcile_window(
            &c,
            "illust_public",
            Some(500),
            Some(498),
            i64::MAX,
            &[200, 202],
        )
        .unwrap();
        assert_eq!(n, 1);
        assert_eq!(ids(&c), vec![200, 202]);
        let tags: i64 = c
            .query_row("SELECT COUNT(*) FROM bookmark_mirror_tag_table;", [], |r| {
                r.get(0)
            })
            .unwrap();
        assert_eq!(tags, 2);
    }

    #[test]
    fn ceiling_protects_in_flight_local_bookmark() {
        let c = conn_with(&[(300, 5_000), (301, 999)]);
        let n = reconcile_window(&c, "illust_public", Some(999), Some(999), 1_000, &[301]).unwrap();
        assert_eq!(n, 0);
        assert_eq!(ids(&c), vec![300, 301]);
    }

    #[test]
    fn remove_target_spans_public_and_private_shelves() {
        let c = conn_with(&[(400, 10)]);
        c.execute(
            "INSERT INTO bookmark_mirror_table (shelfKey, targetId, bookmarkSeq) VALUES ('illust_private', 400, 11);",
            [],
        )
        .unwrap();
        assert_eq!(remove_target(&c, "illust", 400).unwrap(), 2);
        assert!(ids(&c).is_empty());
    }
}
