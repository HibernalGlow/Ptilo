//! 本地热度榜采集任务与历史版本（对齐 CMP `PresetCollectionRun` / `PresetCollectionRevision`）。
//!
//! 状态机：QUEUED → DISCOVERING → UPDATING → COMPLETED / PARTIAL / FAILED；
//! 任意活动态可 PAUSED / CANCELLED，PAUSED 可恢复为 QUEUED。

use super::collection_windows::{
    Checkpoint, continue_before, parse_published_ms, pixiv_publication_day,
};
use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

pub const COLLECTION_RUNS_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_preset_collection_runs (
    id TEXT NOT NULL PRIMARY KEY,
    presetId TEXT NOT NULL,
    revisionId TEXT NOT NULL,
    mode TEXT NOT NULL DEFAULT 'INCREMENTAL',
    status TEXT NOT NULL DEFAULT 'QUEUED',
    fromDate TEXT,
    toDate TEXT,
    unrestricted INTEGER NOT NULL DEFAULT 0,
    pages INTEGER NOT NULL DEFAULT 0,
    newWorks INTEGER NOT NULL DEFAULT 0,
    updatedWorks INTEGER NOT NULL DEFAULT 0,
    nextOffset INTEGER NOT NULL DEFAULT 0,
    reason TEXT,
    startedAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ptilo_collection_runs_preset
    ON ptilo_preset_collection_runs(presetId, updatedAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_preset_collection_revisions (
    id TEXT NOT NULL PRIMARY KEY,
    presetId TEXT NOT NULL,
    fingerprint TEXT NOT NULL,
    sourceId TEXT NOT NULL DEFAULT '',
    createdAt INTEGER NOT NULL,
    archivedAt INTEGER,
    seenAt INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_ptilo_collection_revisions_preset
    ON ptilo_preset_collection_revisions(presetId, createdAt DESC);
"#;

const ACTIVE: [&str; 5] = ["QUEUED", "DISCOVERING", "UPDATING", "PAUSED", "PARTIAL"];

fn sql_err(e: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: e.to_string(),
    }
}

/// 建表并为旧库补齐断点续采列（checkpointJson / attempts / retryAt）。
pub fn ensure_runs_schema(conn: &Connection) -> Result<(), PtiloError> {
    conn.execute_batch(COLLECTION_RUNS_SQL).map_err(sql_err)?;
    if !conn.query_row("SELECT EXISTS(SELECT 1 FROM pragma_table_info('ptilo_preset_collection_revisions') WHERE name='sourceId')", [], |r| r.get::<_,bool>(0)).map_err(sql_err)? {
        conn.execute_batch("ALTER TABLE ptilo_preset_collection_revisions ADD COLUMN sourceId TEXT NOT NULL DEFAULT '';").map_err(sql_err)?;
    }
    let mut stmt = conn
        .prepare("PRAGMA table_info(ptilo_preset_collection_runs);")
        .map_err(sql_err)?;
    let cols: Vec<String> = stmt
        .query_map([], |r| r.get::<_, String>(1))
        .map_err(sql_err)?
        .collect::<Result<_, _>>()
        .map_err(sql_err)?;
    for (name, ddl) in [
        (
            "checkpointJson",
            "ALTER TABLE ptilo_preset_collection_runs ADD COLUMN checkpointJson TEXT;",
        ),
        (
            "attempts",
            "ALTER TABLE ptilo_preset_collection_runs ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0;",
        ),
        (
            "retryAt",
            "ALTER TABLE ptilo_preset_collection_runs ADD COLUMN retryAt INTEGER;",
        ),
    ] {
        if !cols.iter().any(|c| c == name) {
            conn.execute_batch(ddl).map_err(sql_err)?;
        }
    }
    Ok(())
}

fn preset_id(params: &Value) -> Result<String, PtiloError> {
    let id = params
        .get("presetId")
        .or_else(|| params.get("id"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    if id.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "missing presetId".into(),
        });
    }
    Ok(id.to_owned())
}

/// 预设筛选条件指纹：条件变化即开新版本，旧版本归档保留。
fn preset_fingerprint(
    conn: &Connection,
    preset_id: &str,
    source: &str,
) -> Result<String, PtiloError> {
    let row: Option<(String, String, i64, String)> = conn
        .query_row(
            "SELECT query, sort, minBookmarks, searchTarget FROM ptilo_search_presets WHERE id = ?1;",
            params![preset_id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(row
        .map(|(q, s, m, t)| {
            let base = format!("{q}|{s}|{m}|{t}");
            if source == "pixiv" {
                return Ok(base);
            }
            let raw = load_raw(conn, preset_id)?.unwrap_or_default();
            Ok::<_, PtiloError>(format!(
                "{base}|{source}|{}|{}|{}|{}",
                raw["startDate"], raw["endDate"], raw["hideAi"], raw["hideR18"]
            ))
        })
        .transpose()?
        .unwrap_or_default())
}

/// 返回当前活动版本 id；指纹变化时归档旧版本并新建。
fn active_revision(
    source: &str,
    conn: &Connection,
    preset_id: &str,
    now_ms: i64,
) -> Result<String, PtiloError> {
    let fp = preset_fingerprint(conn, preset_id, source)?;
    // Claim only matching legacy checkpoints. Another site's first run must not retire them.
    conn.execute("UPDATE ptilo_preset_collection_revisions SET sourceId=?2 WHERE presetId=?1 AND sourceId='' AND fingerprint=?3",params![preset_id, source,fp]).map_err(sql_err)?;
    let current: Option<(String, String)> = conn
        .query_row(
            "SELECT id, fingerprint FROM ptilo_preset_collection_revisions
             WHERE presetId = ?1 AND sourceId=?2 AND archivedAt IS NULL ORDER BY createdAt DESC LIMIT 1;",
            params![preset_id,source],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some((id, old_fp)) = &current {
        if *old_fp == fp {
            return Ok(id.clone());
        }
        conn.execute(
            "UPDATE ptilo_preset_collection_revisions SET archivedAt = ?2 WHERE id = ?1;",
            params![id, now_ms],
        )
        .map_err(sql_err)?;
    }
    let id = format!("rev_{preset_id}_{source}_{now_ms}");
    conn.execute(
        "INSERT INTO ptilo_preset_collection_revisions(id, presetId, fingerprint, createdAt, seenAt,sourceId)
         VALUES (?1, ?2, ?3, ?4, ?4,?5);",
        params![id, preset_id, fp, now_ms, source],
    )
    .map_err(sql_err)?;
    Ok(id)
}

/// 原版 `PresetCollectionConfig` 默认值。
pub fn default_collection_config() -> Value {
    json!({
        "automatic": false, "onOpen": false, "onStartup": true, "onNetworkRestored": true,
        "incrementalMinutes": 360, "refreshMinutes": 1440, "maxPages": 40,
        "captureSnapshots": true, "newestMinutes": 360, "recentMinutes": 2880,
        "olderMinutes": 43200, "maxDetailsPerRun": 220, "unrestrictedTimeRange": false
    })
}

pub(super) fn load_raw(conn: &Connection, preset_id: &str) -> Result<Option<Value>, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT rawJson FROM ptilo_search_presets WHERE id = ?1;",
            params![preset_id],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(raw.map(|r| serde_json::from_str(&r).unwrap_or_else(|_| json!({}))))
}

pub fn load_collection_config_raw(
    conn: &Connection,
    preset_id: &str,
) -> Result<Option<Value>, PtiloError> {
    Ok(load_raw(conn, preset_id)?.and_then(|r| r.get("collectionConfig").cloned()))
}

pub fn normalize_collection_config(raw: Option<&Value>) -> Value {
    let mut cfg = default_collection_config();
    if let Some(saved) = raw
        && let (Some(dst), Some(src)) = (cfg.as_object_mut(), saved.as_object())
    {
        for (k, v) in src {
            if dst.contains_key(k) {
                dst.insert(k.clone(), v.clone());
            }
        }
    }
    clamp_config(&mut cfg);
    cfg
}

pub fn load_collection_config(conn: &Connection, preset_id: &str) -> Result<Value, PtiloError> {
    let saved = load_raw(conn, preset_id)?.and_then(|r| r.get("collectionConfig").cloned());
    Ok(normalize_collection_config(saved.as_ref()))
}

fn clamp_config(cfg: &mut Value) {
    let ranges = [
        ("incrementalMinutes", 15, 10_080),
        ("refreshMinutes", 15, 43_200),
        ("maxPages", 1, 200),
        ("newestMinutes", 1, 43_200),
        ("recentMinutes", 1, 43_200),
        ("olderMinutes", 1, 43_200),
        ("maxDetailsPerRun", 1, 220),
    ];
    for (k, lo, hi) in ranges {
        if let Some(v) = cfg.get(k).and_then(Value::as_i64) {
            cfg[k] = json!(v.clamp(lo, hi));
        }
    }
}

pub fn save_collection_config(
    conn: &Connection,
    preset_id: &str,
    patch: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let row: Option<(String, i64)> = conn
        .query_row(
            "SELECT rawJson, updatedAt FROM ptilo_search_presets WHERE id = ?1;",
            params![preset_id],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()
        .map_err(sql_err)?;
    let (raw_str, prev_updated_at) = row.ok_or_else(|| PtiloError::InvalidArgument {
        message: format!("preset not found: {preset_id}"),
    })?;
    let mut raw: Value = serde_json::from_str(&raw_str).unwrap_or_else(|_| json!({}));
    let prev_cfg = normalize_collection_config(raw.get("collectionConfig"));
    let mut cfg = prev_cfg.clone();
    if let (Some(dst), Some(src)) = (cfg.as_object_mut(), patch.as_object()) {
        for (k, v) in src {
            if dst.contains_key(k) {
                dst.insert(k.clone(), v.clone());
            }
        }
    }
    clamp_config(&mut cfg);
    raw["collectionConfig"] = cfg.clone();
    let updated_at = if cfg != prev_cfg {
        now_ms.max(prev_updated_at.saturating_add(1))
    } else {
        prev_updated_at
    };
    conn.execute(
        "UPDATE ptilo_search_presets SET rawJson = ?2, updatedAt = ?3 WHERE id = ?1;",
        params![preset_id, raw.to_string(), updated_at],
    )
    .map_err(sql_err)?;
    Ok(cfg)
}

fn run_json(r: &rusqlite::Row<'_>) -> rusqlite::Result<Value> {
    Ok(json!({
        "id": r.get::<_, String>(0)?,
        "presetId": r.get::<_, String>(1)?,
        "revisionId": r.get::<_, String>(2)?,
        "mode": r.get::<_, String>(3)?,
        "status": r.get::<_, String>(4)?,
        "fromDate": r.get::<_, Option<String>>(5)?,
        "toDate": r.get::<_, Option<String>>(6)?,
        "unrestricted": r.get::<_, i64>(7)? != 0,
        "pages": r.get::<_, i64>(8)?,
        "newWorks": r.get::<_, i64>(9)?,
        "updatedWorks": r.get::<_, i64>(10)?,
        "nextOffset": r.get::<_, i64>(11)?,
        "reason": r.get::<_, Option<String>>(12)?,
        "startedAt": r.get::<_, i64>(13)?,
        "updatedAt": r.get::<_, i64>(14)?,
        "checkpoint": r
            .get::<_, Option<String>>(15)?
            .and_then(|s| serde_json::from_str::<Value>(&s).ok())
            .unwrap_or(Value::Null),
        "attempts": r.get::<_, i64>(16)?,
        "retryAt": r.get::<_, Option<i64>>(17)?,
    }))
}

const RUN_COLS: &str = "id, presetId, revisionId, mode, status, fromDate, toDate, unrestricted, pages, \
    newWorks, updatedWorks, nextOffset, reason, startedAt, updatedAt, checkpointJson, attempts, retryAt";

#[cfg(test)]
fn last_run(conn: &Connection, preset_id: &str) -> Result<Option<Value>, PtiloError> {
    last_run_for(conn, preset_id, "pixiv")
}

pub(crate) fn last_run_for(
    conn: &Connection,
    preset_id: &str,
    source: &str,
) -> Result<Option<Value>, PtiloError> {
    let Some(mut run) = conn.query_row(
        &format!("SELECT {RUN_COLS} FROM ptilo_preset_collection_runs WHERE presetId = ?1 AND revisionId IN (SELECT id FROM ptilo_preset_collection_revisions WHERE presetId=?1 AND archivedAt IS NULL AND fingerprint=?2 AND sourceId IN ('', ?3)) ORDER BY updatedAt DESC, startedAt DESC LIMIT 1;"),
        params![preset_id, preset_fingerprint(conn, preset_id, source)?,source],
        run_json,
    )
    .optional()
    .map_err(sql_err)? else {
        return Ok(None);
    };
    let automatic = match run["status"].as_str() {
        Some("QUEUED" | "DISCOVERING" | "UPDATING") => true,
        Some("PAUSED") => {
            run["retryAt"].is_i64()
                && matches!(run["reason"].as_str(), Some("network" | "rate_limit"))
        }
        Some("PARTIAL") if run["reason"] == "page_budget" => true,
        Some("PARTIAL") if run["reason"] == "coverage_incomplete" => {
            source == "pixiv" && recover_open_checkpoint(conn, &mut run)?
        }
        _ => false,
    };
    run["sourceId"] = json!(source);
    run["autoResume"] = json!(automatic);
    Ok(Some(run))
}

// Old builds discarded the open interval after 50 pages. Only trust the last
// page written by this run, never the oldest work of an unrelated backfill.
fn recover_open_checkpoint(conn: &Connection, run: &mut Value) -> Result<bool, PtiloError> {
    let cp = &run["checkpoint"];
    if cp.get("oldestWindowDay").is_some()
        || cp["coverageIncomplete"] != true
        || !run["fromDate"].is_null()
        || !(run["unrestricted"] == true || (run["mode"] == "BACKFILL" && run["toDate"].is_null()))
    {
        return Ok(false);
    }
    let Ok(mut checkpoint) = serde_json::from_value::<Checkpoint>(cp.clone()) else {
        return Ok(false);
    };
    if !checkpoint.windows.is_empty() {
        return Ok(false);
    }
    let mut stmt = conn
        .prepare(
            "SELECT publishedAt FROM ptilo_preset_collected_works
         WHERE presetId = ?1 AND observedAt = (
             SELECT MAX(observedAt) FROM ptilo_preset_collected_works
             WHERE presetId = ?1 AND observedAt BETWEEN ?2 AND ?3
         )",
        )
        .map_err(sql_err)?;
    let dates = stmt
        .query_map(
            params![
                run["presetId"].as_str(),
                run["startedAt"].as_i64(),
                run["updatedAt"].as_i64()
            ],
            |r| r.get::<_, String>(0),
        )
        .map_err(sql_err)?
        .collect::<Result<Vec<_>, _>>()
        .map_err(sql_err)?;
    let Some(day) = dates.iter().filter_map(|d| parse_published_ms(d)).min() else {
        return Ok(false);
    };
    checkpoint.windows = continue_before(pixiv_publication_day(day));
    checkpoint.coverage_incomplete = false;
    run["checkpoint"] = json!(checkpoint);
    Ok(true)
}

/// 开始或恢复任务：存在活动任务时直接复用（续采），否则新建。
pub fn begin_run(
    conn: &Connection,
    preset_id: &str,
    params_in: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    ensure_runs_schema(conn)?;
    let source = &super::preset_sources::select(
        &super::preset_sources::stored(conn, preset_id)?,
        params_in,
    )?;
    let recent = last_run_for(conn, preset_id, source)?;
    if let Some(expected) = params_in.get("autoResumeRunId").and_then(Value::as_str)
        && (params_in["resume"] == false
            || recent.as_ref().is_none_or(|r| {
                r["id"] != expected
                    || r["autoResume"] != true
                    || r["retryAt"].as_i64().is_some_and(|at| at > now_ms)
            }))
    {
        return Ok(json!({ "skipped": true, "run": recent }));
    }
    if let Some(run) = recent {
        let status = run["status"].as_str().unwrap_or("");
        if ACTIVE.contains(&status)
            && !(status == "PARTIAL" && run["autoResume"] == false)
            && params_in
                .get("resume")
                .and_then(Value::as_bool)
                .unwrap_or(true)
        {
            conn.execute(
                "UPDATE ptilo_preset_collection_runs SET status = 'DISCOVERING',
                 reason = NULL, retryAt = NULL, updatedAt = ?2, checkpointJson = ?3 WHERE id = ?1;",
                params![run["id"].as_str(), now_ms, run["checkpoint"].to_string()],
            )
            .map_err(sql_err)?;
            return last_run_for(conn, preset_id, source).map(|r| r.unwrap_or(run));
        }
    }
    let revision = active_revision(source, conn, preset_id, now_ms)?;
    let id = format!("run_{preset_id}_{source}_{now_ms}");
    let mode = params_in
        .get("mode")
        .and_then(Value::as_str)
        .unwrap_or("INCREMENTAL");
    conn.execute(
        "INSERT INTO ptilo_preset_collection_runs(id, presetId, revisionId, mode, status, fromDate, toDate, unrestricted, startedAt, updatedAt)
         VALUES (?1, ?2, ?3, ?4, 'DISCOVERING', ?5, ?6, ?7, ?8, ?8);",
        params![
            id,
            preset_id,
            revision,
            mode,
            params_in.get("fromDate").and_then(Value::as_str),
            params_in.get("toDate").and_then(Value::as_str),
            params_in.get("unrestricted").and_then(Value::as_bool).unwrap_or(false) as i64,
            now_ms
        ],
    )
    .map_err(sql_err)?;
    last_run_for(conn, preset_id, source).map(|r| r.unwrap_or(Value::Null))
}

/// 每页采集后记录进度，并返回当前状态（调用方据此判断是否继续翻页）。
pub fn record_page(
    conn: &Connection,
    run_id: &str,
    new_works: i64,
    next_offset: i64,
    now_ms: i64,
) -> Result<String, PtiloError> {
    conn.execute(
        "UPDATE ptilo_preset_collection_runs SET pages = pages + 1, newWorks = newWorks + ?2,
         nextOffset = ?3, updatedAt = ?4,
         status = CASE WHEN status = 'DISCOVERING' THEN 'UPDATING' ELSE status END
         WHERE id = ?1;",
        params![run_id, new_works, next_offset, now_ms],
    )
    .map_err(sql_err)?;
    conn.query_row(
        "SELECT status FROM ptilo_preset_collection_runs WHERE id = ?1;",
        params![run_id],
        |r| r.get(0),
    )
    .map_err(sql_err)
}

pub fn set_status(
    conn: &Connection,
    run_id: &str,
    status: &str,
    reason: Option<&str>,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "UPDATE ptilo_preset_collection_runs SET status = ?2, reason = ?3, retryAt = NULL, updatedAt = ?4
         WHERE id = ?1 AND (status IN ('DISCOVERING', 'UPDATING', 'QUEUED')
            OR ?2 IN ('PAUSED', 'CANCELLED', 'QUEUED'));",
        params![run_id, status, reason, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

/// 每页成功后保存发现断点（窗口 / cursor / 水位线），并清零失败计数，同时返回当前状态。
pub fn save_checkpoint(
    conn: &Connection,
    run_id: &str,
    checkpoint: &Value,
    new_works: i64,
    now_ms: i64,
) -> Result<String, PtiloError> {
    conn.execute(
        "UPDATE ptilo_preset_collection_runs SET pages = pages + 1, newWorks = newWorks + ?2,
         checkpointJson = ?3, attempts = 0, retryAt = NULL, updatedAt = ?4,
         status = CASE WHEN status IN ('QUEUED', 'DISCOVERING') THEN 'UPDATING' ELSE status END
         WHERE id = ?1;",
        params![run_id, new_works, checkpoint.to_string(), now_ms],
    )
    .map_err(sql_err)?;
    conn.query_row(
        "SELECT status FROM ptilo_preset_collection_runs WHERE id = ?1;",
        params![run_id],
        |r| r.get(0),
    )
    .map_err(sql_err)
}

/// 对齐 CMP 退避：wait = max(retryAfter, 30s × 2^min(attempts, 8))；retry_after_ms 为 None 时只用指数退避。
pub fn backoff_ms(attempts: i64, retry_after_ms: Option<i64>) -> i64 {
    let exp = 30_000_i64 << attempts.clamp(0, 8);
    retry_after_ms.unwrap_or(0).max(exp)
}

/// 断流或限流时暂停；`with_retry` 为 false（如 check_account）时不设置 retryAt。
pub fn pause_for_retry(
    conn: &Connection,
    run_id: &str,
    reason: &str,
    with_retry: bool,
    now_ms: i64,
) -> Result<Option<i64>, PtiloError> {
    let attempts: i64 = conn
        .query_row(
            "SELECT attempts FROM ptilo_preset_collection_runs WHERE id = ?1;",
            params![run_id],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?
        .unwrap_or(0);
    let retry_at = with_retry.then(|| now_ms + backoff_ms(attempts, None));
    conn.execute(
        "UPDATE ptilo_preset_collection_runs SET status = 'PAUSED', reason = ?2, attempts = attempts + 1,
         retryAt = ?3, updatedAt = ?4 WHERE id = ?1 AND status IN ('DISCOVERING', 'UPDATING');",
        params![run_id, reason, retry_at, now_ms],
    )
    .map_err(sql_err)?;
    Ok(retry_at)
}

pub fn try_dispatch_collection_runs(
    conn: &Connection,
    method: &str,
    params_in: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    if !method.starts_with("local_ranking.run.")
        && !method.starts_with("local_ranking.config.")
        && method != "local_ranking.revisions.list"
    {
        return Ok(None);
    }
    ensure_runs_schema(conn)?;
    let pid = preset_id(params_in)?;
    let source =
        &super::preset_sources::select(&super::preset_sources::stored(conn, &pid)?, params_in)?;
    let data = match method {
        "local_ranking.run.status" => {
            json!({ "presetId": pid, "run": last_run_for(conn, &pid,source)? })
        }
        "local_ranking.run.control" => {
            let action = params_in
                .get("action")
                .and_then(Value::as_str)
                .unwrap_or("");
            let target = match action {
                "pause" => "PAUSED",
                "resume" => "QUEUED",
                "cancel" => "CANCELLED",
                other => {
                    return Err(PtiloError::InvalidArgument {
                        message: format!("unknown action: {other}"),
                    });
                }
            };
            let run = last_run_for(conn, &pid, source)?;
            let changed = match &run {
                Some(r) if ACTIVE.contains(&r["status"].as_str().unwrap_or("")) => {
                    set_status(conn, r["id"].as_str().unwrap_or(""), target, None, now_ms)?;
                    true
                }
                _ => false,
            };
            json!({ "presetId": pid, "changed": changed, "run": last_run_for(conn, &pid,source)? })
        }
        "local_ranking.run.begin" => begin_run(conn, &pid, params_in, now_ms)?,
        "local_ranking.run.page" => {
            let run_id = params_in.get("runId").and_then(Value::as_str).unwrap_or("");
            let status = record_page(
                conn,
                run_id,
                params_in
                    .get("newWorks")
                    .and_then(Value::as_i64)
                    .unwrap_or(0),
                params_in
                    .get("nextOffset")
                    .and_then(Value::as_i64)
                    .unwrap_or(0),
                now_ms,
            )?;
            json!({ "status": status })
        }
        "local_ranking.run.checkpoint" => {
            let run_id = params_in.get("runId").and_then(Value::as_str).unwrap_or("");
            let cp = params_in.get("checkpoint").cloned().unwrap_or(Value::Null);
            let new_works = params_in
                .get("newWorks")
                .and_then(Value::as_i64)
                .unwrap_or(0);
            json!({ "status": save_checkpoint(conn, run_id, &cp, new_works, now_ms)? })
        }
        "local_ranking.run.pause_retry" => {
            let run_id = params_in.get("runId").and_then(Value::as_str).unwrap_or("");
            let reason = params_in
                .get("reason")
                .and_then(Value::as_str)
                .unwrap_or("network");
            let with_retry = params_in
                .get("withRetry")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            json!({ "retryAt": pause_for_retry(conn, run_id, reason, with_retry, now_ms)?, "run": last_run_for(conn, &pid,source)? })
        }
        "local_ranking.run.finish" => {
            let run_id = params_in.get("runId").and_then(Value::as_str).unwrap_or("");
            let status = params_in
                .get("status")
                .and_then(Value::as_str)
                .unwrap_or("COMPLETED");
            set_status(
                conn,
                run_id,
                status,
                params_in.get("reason").and_then(Value::as_str),
                now_ms,
            )?;
            json!({ "run": last_run_for(conn, &pid,source)? })
        }
        "local_ranking.config.get" => {
            json!({ "presetId": pid, "config": load_collection_config(conn, &pid)? })
        }
        "local_ranking.config.set" => {
            let patch = params_in
                .get("config")
                .cloned()
                .unwrap_or_else(|| json!({}));
            json!({ "presetId": pid, "config": save_collection_config(conn, &pid, &patch, now_ms)? })
        }
        "local_ranking.revisions.list" => {
            let mut stmt = conn
                .prepare(
                    "SELECT id, fingerprint, createdAt, archivedAt, seenAt FROM ptilo_preset_collection_revisions
                     WHERE presetId = ?1 ORDER BY createdAt DESC;",
                )
                .map_err(sql_err)?;
            let items: Vec<Value> = stmt
                .query_map(params![pid], |r| {
                    Ok(json!({
                        "id": r.get::<_, String>(0)?,
                        "fingerprint": r.get::<_, String>(1)?,
                        "createdAt": r.get::<_, i64>(2)?,
                        "archivedAt": r.get::<_, Option<i64>>(3)?,
                        "seenAt": r.get::<_, i64>(4)?,
                    }))
                })
                .map_err(sql_err)?
                .collect::<Result<_, _>>()
                .map_err(sql_err)?;
            json!({ "presetId": pid, "items": items })
        }
        _ => return Ok(None),
    };
    Ok(Some(json!({ "ok": true, "data": data })))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn conn() -> Connection {
        let c = Connection::open_in_memory().unwrap();
        c.execute_batch(crate::search_presets_and_ranking::SEARCH_PRESETS_AND_RANKING_SQL)
            .unwrap();
        c.execute_batch(COLLECTION_RUNS_SQL).unwrap();
        c.execute(
            "INSERT INTO ptilo_search_presets(id, name, query, updatedAt) VALUES ('p', 'P', 'q1', 0);",
            [],
        )
        .unwrap();
        c
    }

    #[test]
    fn run_lifecycle_pause_resume_cancel() {
        let c = conn();
        let run = begin_run(&c, "p", &json!({}), 10).unwrap();
        let id = run["id"].as_str().unwrap().to_owned();
        assert_eq!(record_page(&c, &id, 30, 30, 11).unwrap(), "UPDATING");

        let paused = try_dispatch_collection_runs(
            &c,
            "local_ranking.run.control",
            &json!({"presetId":"p","action":"pause"}),
            12,
        )
        .unwrap()
        .unwrap();
        assert_eq!(paused["data"]["run"]["status"], "PAUSED");
        assert_eq!(record_page(&c, &id, 0, 60, 13).unwrap(), "PAUSED");

        // 续采复用同一任务并保留断点
        let resumed = begin_run(&c, "p", &json!({}), 14).unwrap();
        assert_eq!(resumed["id"], id.as_str());
        assert_eq!(resumed["nextOffset"], 60);

        let cancelled = try_dispatch_collection_runs(
            &c,
            "local_ranking.run.control",
            &json!({"presetId":"p","action":"cancel"}),
            15,
        )
        .unwrap()
        .unwrap();
        assert_eq!(cancelled["data"]["run"]["status"], "CANCELLED");
        let again = try_dispatch_collection_runs(
            &c,
            "local_ranking.run.control",
            &json!({"presetId":"p","action":"pause"}),
            16,
        )
        .unwrap()
        .unwrap();
        assert_eq!(again["data"]["changed"], false);
    }

    #[test]
    fn legacy_backfill_recovers_only_its_last_page_once() {
        let c = conn();
        let run = begin_run(
            &c,
            "p",
            &json!({"mode":"BACKFILL", "unrestricted":true}),
            10,
        )
        .unwrap();
        let id = run["id"].as_str().unwrap();
        for (time, date) in [
            (9, "2010-01-01"),
            (11, "2026-12-13"),
            (12, "2025-12-14"),
            (12, "2025-12-02"),
            (17, "2012-01-01"),
        ] {
            crate::search_presets_and_ranking::upsert_collected_works_for_preset(
                &c,
                "p",
                &[json!({"id":date.replace('-', "").parse::<i64>().unwrap(), "createDate":date})],
                time,
            )
            .unwrap();
        }
        save_checkpoint(
            &c,
            id,
            &json!({"anchorDay":"2026-12-13","windows":[],"coverageIncomplete":true}),
            30,
            13,
        )
        .unwrap();
        set_status(&c, id, "PARTIAL", Some("coverage_incomplete"), 14).unwrap();
        let status = last_run(&c, "p").unwrap().unwrap();
        assert_eq!(status["autoResume"], true);
        let resumed = begin_run(&c, "p", &json!({"autoResumeRunId":id}), 18).unwrap();
        assert_eq!(resumed["id"], id);
        assert_eq!(
            resumed["checkpoint"]["windows"],
            json!([
                {"from":"2025-12-02","to":"2025-12-02"},
                {"from":null,"to":"2025-12-01"}
            ])
        );
        assert_eq!(resumed["checkpoint"]["coverageIncomplete"], false);
        assert!(resumed["reason"].is_null());
        let mut cp = resumed["checkpoint"].clone();
        cp["coverageIncomplete"] = json!(true);
        cp["windows"] = json!([]);
        save_checkpoint(&c, id, &cp, 0, 19).unwrap();
        set_status(&c, id, "PARTIAL", Some("coverage_incomplete"), 20).unwrap();
        assert_eq!(last_run(&c, "p").unwrap().unwrap()["autoResume"], false);
        let update = begin_run(&c, "p", &json!({}), 21).unwrap();
        assert_ne!(update["id"], id);
        assert_eq!(update["mode"], "INCREMENTAL");
    }

    #[test]
    fn auto_resume_respects_retry_deadline_manual_pause_and_cancellation() {
        let c = conn();
        let run = begin_run(&c, "p", &json!({}), 1).unwrap();
        let id = run["id"].as_str().unwrap();
        let auto = json!({"autoResumeRunId":id});
        pause_for_retry(&c, id, "network", true, 2).unwrap();
        assert_eq!(begin_run(&c, "p", &auto, 30_001).unwrap()["skipped"], true);
        assert_eq!(begin_run(&c, "p", &auto, 30_002).unwrap()["id"], id);
        pause_for_retry(&c, id, "rate_limit", true, 30_003).unwrap();
        for (action, status) in [("pause", "PAUSED"), ("cancel", "CANCELLED")] {
            try_dispatch_collection_runs(
                &c,
                "local_ranking.run.control",
                &json!({"presetId":"p","action":action}),
                30_004,
            )
            .unwrap();
            pause_for_retry(&c, id, "network", true, 30_005).unwrap();
            set_status(&c, id, "PARTIAL", Some("page_budget"), 30_006).unwrap();
            let result = begin_run(&c, "p", &auto, 120_000).unwrap();
            assert_eq!(result["skipped"], true);
            assert_eq!(result["run"]["status"], status);
            assert!(result["run"]["retryAt"].is_null());
            assert!(result["run"]["reason"].is_null());
        }
    }

    #[test]
    fn revision_archived_when_preset_conditions_change() {
        let c = conn();
        let r1 = active_revision("pixiv", &c, "p", 1).unwrap();
        assert_eq!(active_revision("pixiv", &c, "p", 2).unwrap(), r1);
        c.execute(
            "UPDATE ptilo_search_presets SET query = 'q2' WHERE id = 'p';",
            [],
        )
        .unwrap();
        let r2 = active_revision("pixiv", &c, "p", 3).unwrap();
        assert_ne!(r1, r2);
        let list = try_dispatch_collection_runs(
            &c,
            "local_ranking.revisions.list",
            &json!({"presetId":"p"}),
            4,
        )
        .unwrap()
        .unwrap();
        let items = list["data"]["items"].as_array().unwrap();
        assert_eq!(items.len(), 2);
        assert!(items[0]["archivedAt"].is_null());
        assert_eq!(items[1]["archivedAt"], 3);
    }

    #[test]
    fn collection_config_defaults_merge_clamp_and_survive() {
        let c = conn();
        let g = try_dispatch_collection_runs(
            &c,
            "local_ranking.config.get",
            &json!({"presetId":"p"}),
            1,
        )
        .unwrap()
        .unwrap();
        assert_eq!(g["data"]["config"]["maxPages"], 40);
        let s = try_dispatch_collection_runs(
            &c,
            "local_ranking.config.set",
            &json!({"presetId":"p","config":{"automatic":true,"maxPages":999,"bogus":1}}),
            2,
        )
        .unwrap()
        .unwrap();
        assert_eq!(s["data"]["config"]["automatic"], true);
        assert_eq!(s["data"]["config"]["maxPages"], 200);
        assert!(s["data"]["config"].get("bogus").is_none());
        // 保存预设不会冲掉采集配置
        crate::search_presets_and_ranking::upsert_search_preset(
            &c,
            &json!({"id":"p","query":"q1"}),
            3,
        )
        .unwrap();
        assert_eq!(load_collection_config(&c, "p").unwrap()["automatic"], true);

        // 修改采集配置会推进 updatedAt，且 load_search_presets_full 会携带完整 collectionConfig
        let before_ts: i64 = c
            .query_row(
                "SELECT updatedAt FROM ptilo_search_presets WHERE id = 'p';",
                [],
                |r| r.get(0),
            )
            .unwrap();
        try_dispatch_collection_runs(
            &c,
            "local_ranking.config.set",
            &json!({"presetId":"p","config":{"unrestrictedTimeRange":true,"maxPages":75}}),
            10,
        )
        .unwrap();
        let after_ts: i64 = c
            .query_row(
                "SELECT updatedAt FROM ptilo_search_presets WHERE id = 'p';",
                [],
                |r| r.get(0),
            )
            .unwrap();
        assert!(after_ts > before_ts);
        let presets = crate::search_presets_and_ranking::load_search_presets_full(&c).unwrap();
        assert_eq!(presets[0]["collectionConfig"]["automatic"], true);
        assert_eq!(presets[0]["collectionConfig"]["maxPages"], 75);
        assert_eq!(
            presets[0]["collectionConfig"]["unrestrictedTimeRange"],
            true
        );
    }

    #[test]
    fn custom_date_window_is_persisted() {
        let c = conn();
        let run = begin_run(
            &c,
            "p",
            &json!({"mode":"BACKFILL","fromDate":"2026-01-01","toDate":"2026-06-30"}),
            5,
        )
        .unwrap();
        assert_eq!(run["mode"], "BACKFILL");
        assert_eq!(run["fromDate"], "2026-01-01");
        assert_eq!(run["toDate"], "2026-06-30");
    }
}
