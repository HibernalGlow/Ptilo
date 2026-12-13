//! 书架镜像同步状态机（公开/悄悄两架共用，按 shelfKey 隔离）：
//! - `mirror.sync_begin`：记录扫描起点 `scanStartedAt` 与本轮模式（full / incremental）；
//! - `mirror.sync_page`：按远端顺序写入一页，已存在行保留原 `bookmarkSeq`，新行排在表头之上；
//! - `mirror.sync_finish`：
//!   * full 且完整扫完：删除本轮未触达（`syncedAt < scanStartedAt`）的行，即远端已不存在的 ID；
//!   * incremental：表头窗口与远端首页顺序一致才对账删除，顺序不一致直接跳过删除；
//!   * 远端首页为空：连续空响应计数 +1，连续两次才清空整架，单次空响应不动数据。

use std::collections::{HashMap, HashSet};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

use super::{maintenance, shelf_key, sql_err, upsert_mirror_batch};

/// 连续空响应达到该次数才允许清空整架。
pub(crate) const EMPTY_STREAK_TO_CLEAR: i64 = 2;

pub(super) fn try_dispatch(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    if !method.starts_with("mirror.sync_") {
        return Ok(None);
    }
    let shelf = shelf_key(params);
    let out = match method {
        "mirror.sync_begin" => {
            let mode = SyncMode::from_json(params);
            begin(conn, &shelf, mode, now_ms)?;
            json!({ "ok": true, "data": state_json(conn, &shelf)? })
        }
        "mirror.sync_page" => {
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            let written = apply_page(&tx, &shelf, &items, now_ms)?;
            let next = params["nextBookmarkId"].as_u64().map(|id| id.to_string());
            tx.execute(
                "UPDATE bookmark_mirror_state_table SET scannedCount=scannedCount+?2,
                 pages=pages+1, nextBookmarkId=?3,
                 totalCount=(SELECT COUNT(*) FROM bookmark_mirror_table WHERE shelfKey=?1)
                 WHERE shelfKey=?1",
                params![shelf, written as i64, next],
            ).map_err(sql_err)?;
            tx.commit().map_err(sql_err)?;
            json!({ "ok": true, "data": { "shelfKey": shelf, "upserted": written } })
        }
        "mirror.sync_finish" => {
            let outcome = FinishInput::from_json(params);
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            let report = finish(&tx, &shelf, &outcome, now_ms)?;
            tx.commit().map_err(sql_err)?;
            json!({ "ok": true, "data": report })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(crate) enum SyncMode {
    Full,
    Incremental,
}

impl SyncMode {
    fn from_json(p: &Value) -> Self {
        match p.get("mode").and_then(Value::as_str) {
            Some("full") => Self::Full,
            _ => Self::Incremental,
        }
    }

    fn as_str(self) -> &'static str {
        match self {
            Self::Full => "full",
            Self::Incremental => "incremental",
        }
    }
}

/// 结束一轮同步时服务层给出的事实。
#[derive(Debug, Default)]
pub(crate) struct FinishInput {
    /// 是否一路翻到 `next_url` 为空（只有 full 模式完整扫完才允许按 ID 清理）。
    pub complete: bool,
    /// 远端首页为空（没有任何作品）。
    pub empty_response: bool,
    /// 远端首页的作品 ID，按远端顺序（最新在前），供 incremental 对账。
    pub head_ids: Vec<i64>,
    /// 本轮失败时的错误信息；非空则只记录状态、不做任何删除。
    pub error: String,
}

impl FinishInput {
    fn from_json(p: &Value) -> Self {
        Self {
            complete: p.get("complete").and_then(Value::as_bool).unwrap_or(false),
            empty_response: p
                .get("emptyResponse")
                .and_then(Value::as_bool)
                .unwrap_or(false),
            head_ids: p
                .get("headIds")
                .and_then(Value::as_array)
                .map(|a| a.iter().filter_map(Value::as_i64).collect())
                .unwrap_or_default(),
            error: p
                .get("error")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
        }
    }
}

pub(crate) fn ensure_sync_state_columns(conn: &Connection) -> Result<(), PtiloError> {
    let mut stmt = conn.prepare("PRAGMA table_info(bookmark_mirror_state_table)").map_err(sql_err)?;
    let names = stmt.query_map([], |r| r.get::<_, String>(1)).map_err(sql_err)?
        .collect::<Result<HashSet<_>,_>>().map_err(sql_err)?;
    for (name, kind) in [
        ("emptyStreak", "INTEGER NOT NULL DEFAULT 0"),
        ("scanStartedAt", "INTEGER NOT NULL DEFAULT 0"),
        ("syncMode", "TEXT NOT NULL DEFAULT ''"),
        ("firstCompletedAt", "INTEGER NOT NULL DEFAULT 0"),
        ("lastFullSweepAt", "INTEGER NOT NULL DEFAULT 0"),
        ("scannedCount", "INTEGER NOT NULL DEFAULT 0"),
        ("pages", "INTEGER NOT NULL DEFAULT 0"),
        ("nextBookmarkId", "TEXT"),
    ] {
        if !names.contains(name) {
            conn.execute(&format!("ALTER TABLE bookmark_mirror_state_table ADD COLUMN {name} {kind}"), []).map_err(sql_err)?;
        }
    }
    Ok(())
}

pub(crate) fn begin(
    conn: &Connection,
    shelf: &str,
    mode: SyncMode,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "INSERT INTO bookmark_mirror_state_table (shelfKey, status, scanStartedAt, syncMode, lastError) \
         VALUES (?1, 'SYNCING', ?2, ?3, '') \
         ON CONFLICT(shelfKey) DO UPDATE SET status = 'SYNCING', lastError = '',
         scannedCount = CASE WHEN ?3='full' AND nextBookmarkId IS NOT NULL THEN scannedCount ELSE 0 END,
         pages = CASE WHEN ?3='full' AND nextBookmarkId IS NOT NULL THEN pages ELSE 0 END,
         scanStartedAt = CASE WHEN ?3='full' AND nextBookmarkId IS NOT NULL THEN scanStartedAt ELSE ?2 END,
         nextBookmarkId = CASE WHEN ?3='full' THEN nextBookmarkId END, syncMode = ?3;",
        params![shelf, now_ms, mode.as_str()],
    )
    .map_err(sql_err)?;
    Ok(())
}

/// 写入一页远端结果（远端顺序 = 最新收藏在前）。
/// 已存在的行沿用旧序号，避免 `INSERT OR REPLACE` 打乱排序；
/// 新行的序号压在当前表头之上，且同页内保持远端顺序。
pub(crate) fn apply_page(
    conn: &Connection,
    shelf: &str,
    items: &[Value],
    now_ms: i64,
) -> Result<usize, PtiloError> {
    if items.is_empty() {
        return Ok(0);
    }
    let ids: Vec<i64> = items.iter().map(item_id).collect();
    let existing = existing_seqs(conn, shelf, &ids)?;
    let page_floor = existing.values().copied().min();
    let top = max_seq(conn, shelf)?.unwrap_or(0);
    let fresh = ids
        .iter()
        .filter(|id| **id > 0 && !existing.contains_key(id))
        .count() as i64;
    // 新行：若整页都没见过（full 翻到更早的页），接在本页之前已写入行之下；
    // 否则视作表头新增，排到当前最高序号之上。
    let mut next_new = match page_floor {
        None if is_scanning_tail(conn, shelf)? => lowest_seq(conn, shelf, now_ms)? - 1,
        _ => now_ms.max(top + fresh),
    };
    let mut stamped = Vec::with_capacity(items.len());
    for (item, id) in items.iter().zip(&ids) {
        if *id <= 0 {
            continue;
        }
        let seq = match existing.get(id) {
            Some(seq) => *seq,
            None => {
                let seq = next_new;
                next_new -= 1;
                seq
            }
        };
        let mut row = item.clone();
        if let Some(obj) = row.as_object_mut() {
            obj.insert("targetId".into(), json!(id));
            obj.insert("bookmarkSeq".into(), json!(seq));
        }
        stamped.push(row);
    }
    upsert_mirror_batch(conn, shelf, &stamped, now_ms)
}

pub(crate) fn finish(
    conn: &Connection,
    shelf: &str,
    input: &FinishInput,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let (mode, scan_started, streak) = load_sync_state(conn, shelf)?;
    if !input.error.is_empty() {
        conn.execute(
            "UPDATE bookmark_mirror_state_table SET status = 'ERROR', lastError = ?2, emptyStreak = 0 WHERE shelfKey = ?1;",
            params![shelf, input.error],
        )
        .map_err(sql_err)?;
        return Ok(report(shelf, "error", 0, 0));
    }
    let (action, removed, streak) = if input.empty_response && input.complete {
        let streak = streak + 1;
        if streak >= EMPTY_STREAK_TO_CLEAR {
            ("cleared", clear_rows(conn, shelf)?, streak)
        } else {
            ("empty_pending", 0, streak)
        }
    } else if mode == SyncMode::Full && input.complete {
        ("full_sweep", sweep_unseen(conn, shelf, scan_started)?, 0)
    } else if mode == SyncMode::Incremental {
        match head_window(conn, shelf, &input.head_ids)? {
            Some((lo, hi)) => (
                "head_reconciled",
                maintenance::reconcile_window(
                    conn,
                    shelf,
                    Some(hi),
                    Some(lo),
                    scan_started,
                    &input.head_ids,
                )?,
                0,
            ),
            None => ("order_mismatch_skipped", 0, 0),
        }
    } else {
        ("partial_no_delete", 0, 0)
    };
    let total: i64 = conn
        .query_row(
            "SELECT COUNT(*) FROM bookmark_mirror_table WHERE shelfKey = ?1;",
            params![shelf],
            |r| r.get(0),
        )
        .map_err(sql_err)?;
    let full = matches!(action, "full_sweep" | "cleared");
    let status = match action {
        "partial_no_delete" | "order_mismatch_skipped" => "PARTIAL",
        "empty_pending" => "EMPTY_PENDING",
        _ => "READY",
    };
    conn.execute(
        "UPDATE bookmark_mirror_state_table SET status = ?5, lastError = '', emptyStreak = ?2,
         totalCount = ?3, lastSyncedAt = CASE WHEN ?5='READY' THEN ?4 ELSE lastSyncedAt END,
         firstCompletedAt=CASE WHEN ?6 AND firstCompletedAt=0 THEN ?4 ELSE firstCompletedAt END,
         lastFullSweepAt=CASE WHEN ?6 THEN ?4 ELSE lastFullSweepAt END,
         nextBookmarkId=CASE WHEN ?5='PARTIAL' THEN nextBookmarkId END
         WHERE shelfKey = ?1;",
        params![shelf, streak, total, now_ms, status, full],
    )
    .map_err(sql_err)?;
    Ok(report(shelf, action, removed, streak))
}

fn report(shelf: &str, action: &str, removed: usize, streak: i64) -> Value {
    json!({ "shelfKey": shelf, "action": action, "removed": removed, "emptyStreak": streak })
}

/// 表头顺序校验：取本地按序号倒排的前 N 行（N = 远端首页长度），
/// 双方共有的 ID 在两边的相对顺序完全一致才返回窗口 `[minSeq, maxSeq]`；
/// 不一致（或无交集）返回 None，调用方跳过删除。
fn head_window(
    conn: &Connection,
    shelf: &str,
    remote: &[i64],
) -> Result<Option<(i64, i64)>, PtiloError> {
    if remote.is_empty() {
        return Ok(None);
    }
    let mut stmt = conn
        .prepare(
            "SELECT targetId, bookmarkSeq FROM bookmark_mirror_table WHERE shelfKey = ?1 \
             ORDER BY bookmarkSeq DESC LIMIT ?2;",
        )
        .map_err(sql_err)?;
    let local: Vec<(i64, i64)> = stmt
        .query_map(params![shelf, remote.len() as i64], |r| {
            Ok((r.get(0)?, r.get(1)?))
        })
        .map_err(sql_err)?
        .collect::<Result<_, _>>()
        .map_err(sql_err)?;
    let remote_set: HashSet<i64> = remote.iter().copied().collect();
    let local_set: HashSet<i64> = local.iter().map(|(id, _)| *id).collect();
    let remote_common: Vec<i64> = remote
        .iter()
        .copied()
        .filter(|id| local_set.contains(id))
        .collect();
    let local_common: Vec<(i64, i64)> = local
        .iter()
        .copied()
        .filter(|(id, _)| remote_set.contains(id))
        .collect();
    if remote_common.is_empty()
        || remote_common != local_common.iter().map(|(id, _)| *id).collect::<Vec<_>>()
    {
        return Ok(None);
    }
    let lo = local_common.iter().map(|(_, s)| *s).min().unwrap_or(0);
    let hi = local.iter().map(|(_, s)| *s).max().unwrap_or(lo);
    Ok(Some((lo, hi)))
}

/// 完整全量扫描后按 ID 清理：本轮未触达的行即远端已不存在。
fn sweep_unseen(conn: &Connection, shelf: &str, scan_started: i64) -> Result<usize, PtiloError> {
    if scan_started <= 0 {
        return Ok(0);
    }
    let removed = conn
        .execute(
            "DELETE FROM bookmark_mirror_table WHERE shelfKey = ?1 AND syncedAt < ?2;",
            params![shelf, scan_started],
        )
        .map_err(sql_err)?;
    drop_orphan_tags(conn, shelf)?;
    Ok(removed)
}

fn clear_rows(conn: &Connection, shelf: &str) -> Result<usize, PtiloError> {
    conn.execute(
        "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ?1;",
        params![shelf],
    )
    .map_err(sql_err)?;
    conn.execute(
        "DELETE FROM bookmark_mirror_table WHERE shelfKey = ?1;",
        params![shelf],
    )
    .map_err(sql_err)
}

fn drop_orphan_tags(conn: &Connection, shelf: &str) -> Result<(), PtiloError> {
    conn.execute(
        "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ?1 AND targetId NOT IN \
         (SELECT targetId FROM bookmark_mirror_table WHERE shelfKey = ?1);",
        params![shelf],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn item_id(item: &Value) -> i64 {
    item.get("targetId")
        .or_else(|| item.get("id"))
        .and_then(|v| {
            v.as_i64()
                .or_else(|| v.as_str().and_then(|s| s.parse().ok()))
        })
        .unwrap_or(0)
}

fn existing_seqs(
    conn: &Connection,
    shelf: &str,
    ids: &[i64],
) -> Result<HashMap<i64, i64>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT bookmarkSeq FROM bookmark_mirror_table WHERE shelfKey = ?1 AND targetId = ?2;",
        )
        .map_err(sql_err)?;
    let mut out = HashMap::new();
    for id in ids.iter().filter(|id| **id > 0) {
        if let Some(seq) = stmt
            .query_row(params![shelf, id], |r| r.get::<_, i64>(0))
            .optional()
            .map_err(sql_err)?
        {
            out.insert(*id, seq);
        }
    }
    Ok(out)
}

fn max_seq(conn: &Connection, shelf: &str) -> Result<Option<i64>, PtiloError> {
    conn.query_row(
        "SELECT MAX(bookmarkSeq) FROM bookmark_mirror_table WHERE shelfKey = ?1;",
        params![shelf],
        |r| r.get(0),
    )
    .map_err(sql_err)
}

/// 本轮已写入过任何行（syncedAt >= scanStartedAt）说明在翻后续页。
fn is_scanning_tail(conn: &Connection, shelf: &str) -> Result<bool, PtiloError> {
    let (_, started, _) = load_sync_state(conn, shelf)?;
    if started <= 0 {
        return Ok(false);
    }
    let n: i64 = conn
        .query_row(
            "SELECT COUNT(*) FROM bookmark_mirror_table WHERE shelfKey = ?1 AND syncedAt >= ?2;",
            params![shelf, started],
            |r| r.get(0),
        )
        .map_err(sql_err)?;
    Ok(n > 0)
}

/// 本轮已触达行中的最低序号，后续页的新行接在它之下。
fn lowest_seq(conn: &Connection, shelf: &str, now_ms: i64) -> Result<i64, PtiloError> {
    let (_, started, _) = load_sync_state(conn, shelf)?;
    let low: Option<i64> = conn
        .query_row(
            "SELECT MIN(bookmarkSeq) FROM bookmark_mirror_table WHERE shelfKey = ?1 AND syncedAt >= ?2;",
            params![shelf, started],
            |r| r.get(0),
        )
        .map_err(sql_err)?;
    Ok(low.unwrap_or(now_ms))
}

fn load_sync_state(conn: &Connection, shelf: &str) -> Result<(SyncMode, i64, i64), PtiloError> {
    let row: Option<(String, i64, i64)> = conn
        .query_row(
            "SELECT syncMode, scanStartedAt, emptyStreak FROM bookmark_mirror_state_table WHERE shelfKey = ?1;",
            params![shelf],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )
        .optional()
        .map_err(sql_err)?;
    let (mode, started, streak) = row.unwrap_or_default();
    let mode = if mode == "full" {
        SyncMode::Full
    } else {
        SyncMode::Incremental
    };
    Ok((mode, started, streak))
}

pub(super) fn state_json(conn: &Connection, shelf: &str) -> Result<Value, PtiloError> {
    conn.query_row(
        "SELECT totalCount,lastSyncedAt,status,lastError,syncMode,scanStartedAt,
         emptyStreak,firstCompletedAt,lastFullSweepAt,scannedCount,pages,nextBookmarkId
         FROM bookmark_mirror_state_table WHERE shelfKey=?1", [shelf], |r| {
            Ok(json!({
                "shelfKey": shelf, "totalCount": r.get::<_, i64>(0)?,
                "lastSyncedAt": r.get::<_, i64>(1)?, "status": r.get::<_, String>(2)?,
                "lastError": r.get::<_, String>(3)?, "syncMode": r.get::<_, String>(4)?,
                "scanStartedAt": r.get::<_, i64>(5)?, "emptyStreak": r.get::<_, i64>(6)?,
                "firstCompletedAt": r.get::<_, i64>(7)?, "lastFullSweepAt": r.get::<_, i64>(8)?,
                "scannedCount": r.get::<_, i64>(9)?, "pages": r.get::<_, i64>(10)?,
                "nextBookmarkId": r.get::<_, Option<String>>(11)?.and_then(|s| s.parse::<u64>().ok()),
            }))
        }).optional().map_err(sql_err).map(|v| v.unwrap_or_else(|| json!({
            "shelfKey":shelf,"totalCount":0,"status":"IDLE","lastSyncedAt":0,
            "lastError":"","firstCompletedAt":0,"lastFullSweepAt":0,"scannedCount":0,"pages":0,
        })))
}

#[cfg(test)]
#[path = "sync_tests.rs"]
mod tests;
