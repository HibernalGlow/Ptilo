use std::collections::HashSet;
use std::path::Path;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

use super::shared_tasks::{
    load_dismissed_shared_keys, now_unix_ms_local, pretty_source_display_name,
    save_dismissed_shared_keys,
};
use super::{get_task, normalize_bridge_status, sql_err};

const HISTORY_BACKFILL_FLAG_KEY: &str = "download.historyBackfilledV1";

pub const DOWNLOAD_HISTORY_TABLES_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_download_history (
    canonicalKey TEXT NOT NULL PRIMARY KEY,
    sourceId TEXT NOT NULL,
    nativeId TEXT NOT NULL,
    sourceDisplayName TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    mediaUrl TEXT NOT NULL DEFAULT '',
    mediaReferer TEXT,
    destFilePath TEXT NOT NULL DEFAULT '',
    lastState TEXT NOT NULL DEFAULT 'COMPLETED',
    downloadedBytes INTEGER NOT NULL DEFAULT 0,
    totalBytes INTEGER NOT NULL DEFAULT 0,
    errorMessage TEXT,
    downloadCount INTEGER NOT NULL DEFAULT 1,
    firstDownloadedAt INTEGER NOT NULL DEFAULT 0,
    lastDownloadedAt INTEGER NOT NULL DEFAULT 0,
    clearedFromQueueAt INTEGER
);
CREATE INDEX IF NOT EXISTS idx_ptilo_dl_history_last
    ON ptilo_download_history(lastDownloadedAt DESC);
CREATE INDEX IF NOT EXISTS idx_ptilo_dl_history_source
    ON ptilo_download_history(sourceId, lastDownloadedAt DESC);
"#;

pub(crate) fn parse_task_ids_param(params: &Value) -> Option<Vec<String>> {
    params.get("taskIds").and_then(Value::as_array).map(|arr| {
        arr.iter()
            .filter_map(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .collect()
    })
}

pub(super) fn normalize_source_filter(raw: Option<&str>) -> Option<String> {
    raw.map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|s| s.to_ascii_lowercase())
}

pub(super) fn matches_task_filters(
    canonical_key: &str,
    source_id: &str,
    source_filter: Option<&str>,
    task_ids_lower: Option<&HashSet<String>>,
) -> bool {
    if let Some(ids) = task_ids_lower {
        return ids.contains(&canonical_key.trim().to_ascii_lowercase());
    }
    if let Some(src) = source_filter {
        return source_id.trim().eq_ignore_ascii_case(src);
    }
    true
}

#[derive(Debug, Clone)]
pub struct DownloadHistoryRecord<'a> {
    pub canonical_key: &'a str,
    pub source_id: &'a str,
    pub native_id: &'a str,
    pub source_display_name: &'a str,
    pub title: &'a str,
    pub media_url: &'a str,
    pub media_referer: Option<&'a str>,
    pub dest_file_path: &'a str,
    pub state: &'a str,
    pub downloaded_bytes: i64,
    pub total_bytes: i64,
    pub error_message: Option<&'a str>,
    pub timestamp_ms: i64,
    pub cleared_at: Option<i64>,
    pub increment_completion: bool,
}

fn sanitize_referer<'a>(source_id: &str, referer: Option<&'a str>) -> Option<&'a str> {
    if source_id.trim().eq_ignore_ascii_case("webpage") {
        return None;
    }
    referer.map(str::trim).filter(|s| !s.is_empty())
}

pub fn record_download_history_entry(
    conn: &Connection,
    rec: DownloadHistoryRecord<'_>,
) -> Result<(), PtiloError> {
    let key = rec.canonical_key.trim();
    if key.is_empty() {
        return Ok(());
    }
    let normalized_state = rec.state.trim().to_ascii_uppercase();
    let incoming_ts = if rec.timestamp_ms > 0 {
        rec.timestamp_ms
    } else {
        now_unix_ms_local()
    };
    let incoming_source = rec.source_id.trim();
    let is_webpage = incoming_source.eq_ignore_ascii_case("webpage");
    let incoming_referer = sanitize_referer(incoming_source, rec.media_referer);

    #[allow(clippy::type_complexity)]
    let existing: Option<(
        String,
        String,
        String,
        String,
        String,
        Option<String>,
        String,
        String,
        i64,
        i64,
        i64,
        i64,
        i64,
        Option<i64>,
    )> = conn
        .query_row(
            "SELECT sourceId, nativeId, sourceDisplayName, title, mediaUrl, mediaReferer, \
                    destFilePath, lastState, downloadedBytes, totalBytes, downloadCount, \
                    firstDownloadedAt, lastDownloadedAt, clearedFromQueueAt \
             FROM ptilo_download_history WHERE canonicalKey = ?1;",
            params![key],
            |r| {
                Ok((
                    r.get(0)?,
                    r.get(1)?,
                    r.get(2)?,
                    r.get(3)?,
                    r.get(4)?,
                    r.get(5)?,
                    r.get(6)?,
                    r.get(7)?,
                    r.get(8)?,
                    r.get(9)?,
                    r.get(10)?,
                    r.get(11)?,
                    r.get(12)?,
                    r.get(13)?,
                ))
            },
        )
        .optional()
        .map_err(sql_err)?;

    if let Some((
        ex_source,
        ex_native,
        ex_display,
        ex_title,
        ex_media_url,
        ex_referer,
        ex_dest,
        ex_state,
        ex_dl,
        ex_tot,
        ex_count,
        ex_first,
        ex_last,
        ex_cleared,
    )) = existing
    {
        let source_id = if incoming_source.is_empty() {
            ex_source
        } else {
            incoming_source.to_string()
        };
        let native_id = if rec.native_id.trim().is_empty() {
            ex_native
        } else {
            rec.native_id.trim().to_string()
        };
        let source_display = if rec.source_display_name.trim().is_empty() {
            ex_display
        } else {
            rec.source_display_name.trim().to_string()
        };
        let title = if rec.title.trim().is_empty() {
            ex_title
        } else {
            rec.title.trim().to_string()
        };
        let media_url = if rec.media_url.trim().is_empty() {
            ex_media_url
        } else {
            rec.media_url.trim().to_string()
        };
        let media_referer = if is_webpage || source_id.eq_ignore_ascii_case("webpage") {
            None
        } else {
            incoming_referer
                .map(ToOwned::to_owned)
                .or(ex_referer.filter(|s| !s.trim().is_empty()))
        };
        let dest = if rec.dest_file_path.trim().is_empty() {
            ex_dest
        } else {
            rec.dest_file_path.trim().to_string()
        };
        let downloaded_bytes = if rec.downloaded_bytes > 0 {
            rec.downloaded_bytes
        } else {
            ex_dl
        };
        let total_bytes = if rec.total_bytes > 0 {
            rec.total_bytes
        } else {
            ex_tot
        };
        let first_at = if ex_first > 0 && incoming_ts > 0 {
            ex_first.min(incoming_ts)
        } else if ex_first > 0 {
            ex_first
        } else {
            incoming_ts
        };
        let last_at = if incoming_ts >= ex_last {
            incoming_ts
        } else {
            ex_last
        };
        let should_increment = rec.increment_completion
            && (ex_state != "COMPLETED" || ex_cleared.is_some() || incoming_ts > ex_last);
        let download_count = if should_increment {
            ex_count.max(1) + 1
        } else {
            ex_count.max(1)
        };
        let cleared_from_queue_at = if let Some(ts) = rec.cleared_at {
            Some(ts)
        } else if rec.increment_completion {
            None
        } else {
            ex_cleared
        };
        let final_state = if !normalized_state.is_empty() {
            normalized_state
        } else {
            ex_state
        };
        let err_msg = if final_state == "COMPLETED" {
            None
        } else {
            rec.error_message
        };

        conn.execute(
            "INSERT OR REPLACE INTO ptilo_download_history \
             (canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, mediaReferer, \
              destFilePath, lastState, downloadedBytes, totalBytes, errorMessage, downloadCount, \
              firstDownloadedAt, lastDownloadedAt, clearedFromQueueAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16);",
            params![
                key,
                source_id,
                native_id,
                source_display,
                title,
                media_url,
                media_referer,
                dest,
                final_state,
                downloaded_bytes,
                total_bytes,
                err_msg,
                download_count,
                first_at,
                last_at,
                cleared_from_queue_at,
            ],
        )
        .map_err(sql_err)?;
    } else {
        let source_display = if rec.source_display_name.trim().is_empty() {
            pretty_source_display_name(incoming_source)
        } else {
            rec.source_display_name.trim().to_string()
        };
        let final_state = if normalized_state.is_empty() {
            "COMPLETED".to_string()
        } else {
            normalized_state
        };
        let err_msg = if final_state == "COMPLETED" {
            None
        } else {
            rec.error_message
        };
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_download_history \
             (canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, mediaReferer, \
              destFilePath, lastState, downloadedBytes, totalBytes, errorMessage, downloadCount, \
              firstDownloadedAt, lastDownloadedAt, clearedFromQueueAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,1,?13,?13,?14);",
            params![
                key,
                incoming_source,
                rec.native_id.trim(),
                source_display,
                rec.title.trim(),
                rec.media_url.trim(),
                incoming_referer,
                rec.dest_file_path.trim(),
                final_state,
                rec.downloaded_bytes,
                rec.total_bytes,
                err_msg,
                incoming_ts,
                rec.cleared_at,
            ],
        )
        .map_err(sql_err)?;
    }
    Ok(())
}

pub fn record_history_from_task_key(
    conn: &Connection,
    canonical_key: &str,
    now_ms: i64,
    cleared_at: Option<i64>,
    increment_completion: bool,
) -> Result<(), PtiloError> {
    let Some(task) = get_task(conn, canonical_key)? else {
        return Ok(());
    };
    let state = task["state"].as_str().unwrap_or("COMPLETED");
    if !matches!(state, "COMPLETED" | "FAILED" | "CANCELLED") {
        return Ok(());
    }
    let ts = if now_ms > 0 {
        now_ms
    } else {
        task["updatedAt"]
            .as_i64()
            .filter(|&v| v > 0)
            .or_else(|| task["createdAt"].as_i64())
            .unwrap_or_else(now_unix_ms_local)
    };
    record_download_history_entry(
        conn,
        DownloadHistoryRecord {
            canonical_key: task["canonicalKey"].as_str().unwrap_or(canonical_key),
            source_id: task["sourceId"].as_str().unwrap_or("pixiv"),
            native_id: task["nativeId"].as_str().unwrap_or(""),
            source_display_name: task["sourceDisplayName"].as_str().unwrap_or(""),
            title: task["title"].as_str().unwrap_or(""),
            media_url: task["mediaUrl"].as_str().unwrap_or(""),
            media_referer: task["mediaReferer"].as_str(),
            dest_file_path: task["destFilePath"].as_str().unwrap_or(""),
            state,
            downloaded_bytes: task["downloadedBytes"].as_i64().unwrap_or(0),
            total_bytes: task["totalBytes"].as_i64().unwrap_or(0),
            error_message: task["errorMessage"].as_str(),
            timestamp_ms: ts,
            cleared_at,
            increment_completion,
        },
    )
}

pub fn archive_tasks_to_history(
    conn: &Connection,
    states: &[&str],
    source_filter: Option<&str>,
    task_ids: Option<&[String]>,
    now_ms: i64,
    mark_cleared: bool,
) -> Result<Vec<String>, PtiloError> {
    if states.is_empty() {
        return Ok(Vec::new());
    }
    if task_ids.is_some_and(|ids| ids.is_empty()) {
        return Ok(Vec::new());
    }
    let norm_source = normalize_source_filter(source_filter);
    let ids_lower: Option<HashSet<String>> = task_ids.map(|ids| {
        ids.iter()
            .map(|id| id.trim().to_ascii_lowercase())
            .filter(|id| !id.is_empty())
            .collect()
    });
    let state_set: HashSet<String> = states
        .iter()
        .map(|s| s.trim().to_ascii_uppercase())
        .collect();
    let cleared_at = mark_cleared.then_some(now_ms);

    let mut stmt = conn
        .prepare(
            "SELECT canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, \
                    destFilePath, state, downloadedBytes, totalBytes, errorMessage, createdAt, \
                    updatedAt, mediaReferer \
             FROM ptilo_booru_downloads;",
        )
        .map_err(sql_err)?;
    #[allow(clippy::type_complexity)]
    let rows: Vec<(
        String,
        String,
        String,
        String,
        String,
        String,
        String,
        String,
        i64,
        i64,
        Option<String>,
        i64,
        i64,
        Option<String>,
    )> = stmt
        .query_map([], |r| {
            Ok((
                r.get(0)?,
                r.get(1)?,
                r.get(2)?,
                r.get(3)?,
                r.get(4)?,
                r.get(5)?,
                r.get(6)?,
                r.get(7)?,
                r.get(8)?,
                r.get(9)?,
                r.get(10)?,
                r.get(11)?,
                r.get(12)?,
                r.get(13)?,
            ))
        })
        .map_err(sql_err)?
        .collect::<Result<Vec<_>, _>>()
        .map_err(sql_err)?;
    drop(stmt);

    let mut archived = Vec::new();
    for (
        key,
        source_id,
        native_id,
        display,
        title,
        media_url,
        dest,
        state,
        dl,
        tot,
        err_msg,
        created_at,
        updated_at,
        referer,
    ) in rows
    {
        if !state_set.contains(&state.trim().to_ascii_uppercase()) {
            continue;
        }
        if !matches_task_filters(&key, &source_id, norm_source.as_deref(), ids_lower.as_ref()) {
            continue;
        }
        let ts = if updated_at > 0 {
            updated_at
        } else if created_at > 0 {
            created_at
        } else {
            now_ms
        };
        record_download_history_entry(
            conn,
            DownloadHistoryRecord {
                canonical_key: &key,
                source_id: &source_id,
                native_id: &native_id,
                source_display_name: &display,
                title: &title,
                media_url: &media_url,
                media_referer: referer.as_deref(),
                dest_file_path: &dest,
                state: &state,
                downloaded_bytes: dl,
                total_bytes: tot,
                error_message: err_msg.as_deref(),
                timestamp_ms: ts,
                cleared_at,
                increment_completion: false,
            },
        )?;
        archived.push(key);
    }
    Ok(archived)
}

pub(super) fn archive_shared_index_entry(
    conn: &Connection,
    index: &freya_download_core::SharedWorkDownloadIndex,
    cleared_at: Option<i64>,
) -> Result<Option<String>, PtiloError> {
    let source_id = index.source.trim().to_ascii_lowercase();
    let work_id_str = index.work_id.trim();
    if source_id.is_empty() || work_id_str.is_empty() {
        return Ok(None);
    }
    let primary_asset = index
        .assets
        .values()
        .find(|a| a.slot == "p0")
        .or_else(|| {
            index
                .assets
                .values()
                .find(|a| a.slot == "ugoira" || a.slot == "video")
        })
        .or_else(|| index.assets.values().next());
    let Some(primary) = primary_asset else {
        return Ok(None);
    };
    let canonical_key = format!("{source_id}:{work_id_str}");
    let meta = index.metadata.as_ref();
    let latest_asset_ms = index
        .assets
        .values()
        .map(|a| a.updated_at_ms)
        .max()
        .unwrap_or(0);
    let meta_ms = meta.map(|m| m.updated_at_ms).unwrap_or(0);
    let updated_at = latest_asset_ms.max(meta_ms);
    let total_bytes: i64 = index.assets.values().map(|a| a.size_bytes as i64).sum();
    let title = meta
        .map(|m| m.title.trim())
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| format!("#{work_id_str}"));
    let media_url = primary
        .source_url
        .as_deref()
        .filter(|s| !s.trim().is_empty())
        .or_else(|| {
            meta.map(|m| m.preview_url.as_str())
                .filter(|s| !s.trim().is_empty())
        })
        .unwrap_or("");
    let display = pretty_source_display_name(&source_id);
    record_download_history_entry(
        conn,
        DownloadHistoryRecord {
            canonical_key: &canonical_key,
            source_id: &source_id,
            native_id: work_id_str,
            source_display_name: &display,
            title: &title,
            media_url,
            media_referer: None,
            dest_file_path: &primary.path,
            state: "COMPLETED",
            downloaded_bytes: total_bytes,
            total_bytes,
            error_message: None,
            timestamp_ms: updated_at,
            cleared_at,
            increment_completion: false,
        },
    )?;
    Ok(Some(canonical_key))
}

pub fn ensure_backfilled_download_history(conn: &Connection) -> Result<(), PtiloError> {
    let layout = freya_download_core::active_freya_layout();
    ensure_backfilled_download_history_with_layout(conn, layout.as_ref())
}

pub(crate) fn ensure_backfilled_download_history_with_layout(
    conn: &Connection,
    layout: Option<&freya_core::FreyaLayout>,
) -> Result<(), PtiloError> {
    let done: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![HISTORY_BACKFILL_FLAG_KEY],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if done.as_deref() == Some("1") {
        return Ok(());
    }

    let now_ms = now_unix_ms_local();
    archive_tasks_to_history(
        conn,
        &["COMPLETED", "FAILED", "CANCELLED"],
        None,
        None,
        now_ms,
        false,
    )?;

    let has_legacy_table: bool = conn
        .query_row(
            "SELECT EXISTS(SELECT 1 FROM sqlite_master WHERE type='table' AND name='ptilo_download_tasks');",
            [],
            |r| r.get(0),
        )
        .map_err(sql_err)?;
    if has_legacy_table {
        let mut stmt = conn
            .prepare(
                "SELECT taskId, workId, title, workType, sourceUrl, destFilePath, \
                        downloadedBytes, totalBytes, state, errorMessage, createdAt, completedAt \
                 FROM ptilo_download_tasks \
                 WHERE state IN ('COMPLETED', 'FAILED', 'CANCELLED');",
            )
            .map_err(sql_err)?;
        #[allow(clippy::type_complexity)]
        let legacy_rows: Vec<(
            String,
            i64,
            String,
            String,
            String,
            String,
            i64,
            i64,
            String,
            Option<String>,
            i64,
            Option<i64>,
        )> = stmt
            .query_map([], |r| {
                Ok((
                    r.get(0)?,
                    r.get(1)?,
                    r.get(2)?,
                    r.get(3)?,
                    r.get(4)?,
                    r.get(5)?,
                    r.get(6)?,
                    r.get(7)?,
                    r.get(8)?,
                    r.get(9)?,
                    r.get(10)?,
                    r.get(11)?,
                ))
            })
            .map_err(sql_err)?
            .collect::<Result<Vec<_>, _>>()
            .map_err(sql_err)?;
        drop(stmt);

        for (
            task_id,
            work_id,
            title,
            work_type,
            source_url,
            dest,
            dl,
            tot,
            state,
            err_msg,
            created_at,
            completed_at,
        ) in legacy_rows
        {
            let is_novel = work_type.trim().eq_ignore_ascii_case("novel");
            let canonical_key = if task_id.contains(':') {
                task_id.clone()
            } else if is_novel {
                format!("pixiv:novel:{work_id}")
            } else {
                format!("pixiv:{work_id}")
            };
            let native_id = canonical_key
                .split_once(':')
                .map(|(_, nid)| nid.to_string())
                .unwrap_or_else(|| {
                    if is_novel {
                        format!("novel:{work_id}")
                    } else {
                        work_id.to_string()
                    }
                });
            let source_id = canonical_key
                .split_once(':')
                .map(|(src, _)| src.to_ascii_lowercase())
                .unwrap_or_else(|| "pixiv".to_string());
            let ts = completed_at
                .filter(|&v| v > 0)
                .unwrap_or(if created_at > 0 { created_at } else { now_ms });
            let display = pretty_source_display_name(&source_id);
            record_download_history_entry(
                conn,
                DownloadHistoryRecord {
                    canonical_key: &canonical_key,
                    source_id: &source_id,
                    native_id: &native_id,
                    source_display_name: &display,
                    title: &title,
                    media_url: &source_url,
                    media_referer: None,
                    dest_file_path: &dest,
                    state: &state,
                    downloaded_bytes: dl,
                    total_bytes: tot,
                    error_message: err_msg.as_deref(),
                    timestamp_ms: ts,
                    cleared_at: None,
                    increment_completion: false,
                },
            )?;
        }
    }

    if let Some(layout) = layout {
        let dismissed = load_dismissed_shared_keys(conn);
        for index in freya_download_core::list_all_work_indices(layout) {
            let source_id = index.source.trim().to_ascii_lowercase();
            let work_id_str = index.work_id.trim();
            let key = format!("{source_id}:{work_id_str}");
            let latest_asset_ms = index
                .assets
                .values()
                .map(|a| a.updated_at_ms)
                .max()
                .unwrap_or(0);
            let meta_ms = index
                .metadata
                .as_ref()
                .map(|m| m.updated_at_ms)
                .unwrap_or(0);
            let updated_at = latest_asset_ms.max(meta_ms);
            let cleared_at = dismissed.get(&key).copied().filter(|&d| d >= updated_at);
            let _ = archive_shared_index_entry(conn, &index, cleared_at)?;
        }
    }

    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, '1', ?2);",
        params![HISTORY_BACKFILL_FLAG_KEY, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn check_file_exists(dest_path: &str) -> bool {
    let trimmed = dest_path.trim();
    if trimmed.is_empty() {
        return false;
    }
    if trimmed.starts_with("content://") {
        return true;
    }
    Path::new(trimmed).exists()
}

pub fn list_download_history(conn: &Connection, params: &Value) -> Result<Value, PtiloError> {
    let layout = freya_download_core::active_freya_layout();
    list_download_history_with_layout(conn, params, layout.as_ref())
}

pub(crate) fn list_download_history_with_layout(
    conn: &Connection,
    params: &Value,
    layout: Option<&freya_core::FreyaLayout>,
) -> Result<Value, PtiloError> {
    ensure_backfilled_download_history_with_layout(conn, layout)?;
    let source_filter = normalize_source_filter(params.get("sourceId").and_then(Value::as_str));
    let state_filter = params
        .get("state")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(normalize_bridge_status);
    let query = params
        .get("query")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|s| s.to_ascii_lowercase());
    let file_status = params
        .get("fileStatus")
        .and_then(Value::as_str)
        .map(str::trim)
        .map(|s| s.to_ascii_lowercase())
        .unwrap_or_default();
    let limit = params
        .get("limit")
        .and_then(Value::as_i64)
        .unwrap_or(200)
        .clamp(1, 1000) as usize;
    let offset = params
        .get("offset")
        .and_then(Value::as_i64)
        .unwrap_or(0)
        .max(0) as usize;

    let mut stmt = conn
        .prepare(
            "SELECT canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, \
                    mediaReferer, destFilePath, lastState, downloadedBytes, totalBytes, \
                    errorMessage, downloadCount, firstDownloadedAt, lastDownloadedAt, \
                    clearedFromQueueAt \
             FROM ptilo_download_history \
             ORDER BY lastDownloadedAt DESC, canonicalKey ASC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            let key: String = r.get(0)?;
            let source_id: String = r.get(1)?;
            let native_id: String = r.get(2)?;
            let display: String = r.get(3)?;
            let title: String = r.get(4)?;
            let media_url: String = r.get(5)?;
            let media_referer: Option<String> = r.get(6)?;
            let dest: String = r.get(7)?;
            let last_state: String = r.get(8)?;
            let dl: i64 = r.get(9)?;
            let tot: i64 = r.get(10)?;
            let err_msg: Option<String> = r.get(11)?;
            let dl_count: i64 = r.get(12)?;
            let first_at: i64 = r.get(13)?;
            let last_at: i64 = r.get(14)?;
            let cleared_at: Option<i64> = r.get(15)?;
            Ok((
                key,
                source_id,
                native_id,
                display,
                title,
                media_url,
                media_referer,
                dest,
                last_state,
                dl,
                tot,
                err_msg,
                dl_count,
                first_at,
                last_at,
                cleared_at,
            ))
        })
        .map_err(sql_err)?;

    let mut matched = Vec::new();
    let mut existing_count = 0usize;
    let mut missing_count = 0usize;
    for row in rows {
        let (
            key,
            source_id,
            native_id,
            display,
            title,
            media_url,
            media_referer,
            dest,
            last_state,
            dl,
            tot,
            err_msg,
            dl_count,
            first_at,
            last_at,
            cleared_at,
        ) = row.map_err(sql_err)?;
        if let Some(ref src) = source_filter
            && !source_id.eq_ignore_ascii_case(src)
        {
            continue;
        }
        let status = normalize_bridge_status(&last_state);
        if let Some(st) = state_filter
            && status != st
        {
            continue;
        }
        if let Some(ref q) = query {
            let hit = title.to_ascii_lowercase().contains(q)
                || native_id.to_ascii_lowercase().contains(q)
                || key.to_ascii_lowercase().contains(q)
                || display.to_ascii_lowercase().contains(q)
                || dest.to_ascii_lowercase().contains(q);
            if !hit {
                continue;
            }
        }
        let file_exists = check_file_exists(&dest);
        if file_exists {
            existing_count += 1;
        } else {
            missing_count += 1;
        }
        matched.push((
            key,
            source_id,
            native_id,
            display,
            title,
            media_url,
            media_referer,
            dest,
            last_state,
            status,
            dl,
            tot,
            err_msg,
            dl_count,
            first_at,
            last_at,
            cleared_at,
            file_exists,
        ));
    }
    let total_count = matched.len();

    let items: Vec<Value> = matched
        .into_iter()
        .filter(|entry| match file_status.as_str() {
            "exists" => entry.17,
            "missing" => !entry.17,
            _ => true,
        })
        .skip(offset)
        .take(limit)
        .map(
            |(
                key,
                source_id,
                native_id,
                display,
                title,
                media_url,
                media_referer,
                dest,
                last_state,
                status,
                dl,
                tot,
                err_msg,
                dl_count,
                first_at,
                last_at,
                cleared_at,
                file_exists,
            )| {
                let work_id = native_id.parse::<i64>().unwrap_or(0);
                let safe_referer = if source_id.eq_ignore_ascii_case("webpage") {
                    None
                } else {
                    media_referer
                };
                json!({
                    "taskId": key,
                    "canonicalKey": key,
                    "sourceId": source_id,
                    "sourceDisplayName": display,
                    "nativeId": native_id,
                    "workId": work_id,
                    "title": title,
                    "mediaUrl": media_url,
                    "mediaReferer": safe_referer,
                    "destFilePath": dest,
                    "outputPath": dest,
                    "lastState": last_state,
                    "status": status,
                    "downloadedBytes": dl,
                    "totalBytes": tot,
                    "errorMessage": err_msg,
                    "downloadCount": dl_count.max(1),
                    "firstDownloadedAt": first_at,
                    "lastDownloadedAt": last_at,
                    "clearedFromQueueAt": cleared_at,
                    "fileExists": file_exists,
                })
            },
        )
        .collect();

    Ok(json!({
        "items": items,
        "totalCount": total_count,
        "existingCount": existing_count,
        "missingCount": missing_count,
    }))
}

pub fn delete_download_history_entry(conn: &Connection, key: &str) -> Result<bool, PtiloError> {
    let trimmed = key.trim();
    if trimmed.is_empty() {
        return Ok(false);
    }
    let affected = conn
        .execute(
            "DELETE FROM ptilo_download_history WHERE canonicalKey = ?1;",
            params![trimmed],
        )
        .map_err(sql_err)?;
    Ok(affected > 0)
}

pub fn clear_download_history(
    conn: &Connection,
    source_filter: Option<&str>,
    task_ids: Option<&[String]>,
) -> Result<usize, PtiloError> {
    if let Some(ids) = task_ids {
        if ids.is_empty() {
            return Ok(0);
        }
        let mut removed = 0usize;
        for id in ids {
            let trimmed = id.trim();
            if trimmed.is_empty() {
                continue;
            }
            removed += conn
                .execute(
                    "DELETE FROM ptilo_download_history WHERE canonicalKey = ?1;",
                    params![trimmed],
                )
                .map_err(sql_err)?;
        }
        return Ok(removed);
    }
    if let Some(src) = normalize_source_filter(source_filter) {
        return conn
            .execute(
                "DELETE FROM ptilo_download_history WHERE lower(sourceId) = ?1;",
                params![src],
            )
            .map_err(sql_err);
    }
    conn.execute("DELETE FROM ptilo_download_history;", [])
        .map_err(sql_err)
}

pub fn clear_completed_tasks_with_archive(
    conn: &Connection,
    source_filter: Option<&str>,
    task_ids: Option<&[String]>,
) -> Result<usize, PtiloError> {
    let layout = freya_download_core::active_freya_layout();
    clear_completed_tasks_with_layout(conn, source_filter, task_ids, layout.as_ref())
}

pub(crate) fn clear_completed_tasks_with_layout(
    conn: &Connection,
    source_filter: Option<&str>,
    task_ids: Option<&[String]>,
    layout: Option<&freya_core::FreyaLayout>,
) -> Result<usize, PtiloError> {
    if task_ids.is_some_and(|ids| ids.is_empty()) {
        return Ok(0);
    }
    let now_ms = now_unix_ms_local();
    let norm_source = normalize_source_filter(source_filter);
    let ids_lower: Option<HashSet<String>> = task_ids.map(|ids| {
        ids.iter()
            .map(|id| id.trim().to_ascii_lowercase())
            .filter(|id| !id.is_empty())
            .collect()
    });
    let archived_db_keys = archive_tasks_to_history(
        conn,
        &["COMPLETED"],
        norm_source.as_deref(),
        task_ids,
        now_ms,
        true,
    )?;
    let mut db_removed = 0usize;
    let mut archived_db_set = HashSet::new();
    for key in &archived_db_keys {
        db_removed += conn
            .execute(
                "DELETE FROM ptilo_booru_downloads WHERE canonicalKey = ?1 AND state = 'COMPLETED';",
                params![key],
            )
            .map_err(sql_err)?;
        archived_db_set.insert(key.trim().to_ascii_lowercase());
    }

    let mut dismissed = load_dismissed_shared_keys(conn);
    let mut dismissed_changed = false;
    for key in &archived_db_set {
        dismissed.insert(key.clone(), now_ms);
        dismissed_changed = true;
    }

    let mut shared_removed = 0usize;
    if let Some(layout) = layout {
        for index in freya_download_core::list_all_work_indices(layout) {
            let source_id = index.source.trim().to_ascii_lowercase();
            let work_id_str = index.work_id.trim();
            if source_id.is_empty() || work_id_str.is_empty() {
                continue;
            }
            let canonical_key = format!("{source_id}:{work_id_str}");
            if !matches_task_filters(
                &canonical_key,
                &source_id,
                norm_source.as_deref(),
                ids_lower.as_ref(),
            ) {
                continue;
            }
            let latest_asset_ms = index
                .assets
                .values()
                .map(|a| a.updated_at_ms)
                .max()
                .unwrap_or(0);
            let meta_ms = index
                .metadata
                .as_ref()
                .map(|m| m.updated_at_ms)
                .unwrap_or(0);
            let updated_at = latest_asset_ms.max(meta_ms);
            if dismissed
                .get(&canonical_key)
                .is_some_and(|&d| d >= updated_at)
                && !archived_db_set.contains(&canonical_key)
            {
                continue;
            }
            let Some(archived_key) = archive_shared_index_entry(conn, &index, Some(now_ms))? else {
                continue;
            };
            dismissed.insert(archived_key.clone(), now_ms.max(updated_at));
            dismissed_changed = true;
            if !archived_db_set.contains(&archived_key) {
                shared_removed += 1;
            }
        }
    }

    if dismissed_changed {
        save_dismissed_shared_keys(conn, &dismissed)?;
    }
    Ok(db_removed + shared_removed)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::booru_download_and_diag::{
        delete_task_by_key, list_unified_tasks_for_bridge,
        merge_shared_work_indices_into_bridge_tasks, upsert_download_task,
    };

    fn open_engine() -> crate::LocalEngine {
        crate::LocalEngine::open(Path::new(":memory:")).expect("open memory engine")
    }

    #[test]
    fn clear_completed_archives_preserves_files_and_keeps_cancelled_tasks() {
        let dir = tempfile::tempdir().unwrap();
        let kept_file = dir.path().join("101.png");
        std::fs::write(&kept_file, b"image-bytes").unwrap();
        let engine = open_engine();
        engine
            .with_conn(|conn| {
                upsert_download_task(
                    conn,
                    "pixiv:101",
                    "pixiv",
                    "101",
                    "Pixiv",
                    "Sunset",
                    "https://i.pximg.net/101.png",
                    &kept_file.to_string_lossy(),
                    "COMPLETED",
                    11,
                    11,
                    None,
                    1000,
                )?;
                upsert_download_task(
                    conn,
                    "danbooru:202",
                    "danbooru",
                    "202",
                    "Danbooru",
                    "Cancelled work",
                    "https://cdn.test/202.jpg",
                    "/tmp/missing_202.jpg",
                    "CANCELLED",
                    0,
                    0,
                    Some("已取消"),
                    1100,
                )?;
                upsert_download_task(
                    conn,
                    "danbooru:303",
                    "danbooru",
                    "303",
                    "Danbooru",
                    "Other done",
                    "https://cdn.test/303.jpg",
                    "/tmp/missing_303.jpg",
                    "COMPLETED",
                    5,
                    5,
                    None,
                    1200,
                )?;

                // Scoped clear only removes pixiv:101.
                let removed = clear_completed_tasks_with_layout(conn, Some("pixiv"), None, None)?;
                assert_eq!(removed, 1);
                assert!(kept_file.exists());

                let queue = list_unified_tasks_for_bridge(conn)?;
                let queue_ids: Vec<_> = queue
                    .iter()
                    .filter_map(|v| v["taskId"].as_str())
                    .collect();
                assert!(!queue_ids.contains(&"pixiv:101"));
                assert!(queue_ids.contains(&"danbooru:202"));
                assert!(queue_ids.contains(&"danbooru:303"));

                let hist = list_download_history_with_layout(conn, &json!({}), None)?;
                assert_eq!(hist["totalCount"], 3);
                let p101 = hist["items"]
                    .as_array()
                    .unwrap()
                    .iter()
                    .find(|v| v["taskId"] == "pixiv:101")
                    .unwrap();
                assert_eq!(p101["fileExists"], true);
                assert!(p101["clearedFromQueueAt"].as_i64().is_some());

                // Delete local file and verify fileExists filter flips to missing.
                std::fs::remove_file(&kept_file).unwrap();
                let missing =
                    list_download_history_with_layout(conn, &json!({ "fileStatus": "missing" }), None)?;
                assert_eq!(missing["missingCount"], 3);
                assert_eq!(missing["existingCount"], 0);
                Ok(())
            })
            .unwrap();
    }

    #[test]
    fn clear_completed_dismisses_shared_index_and_archives_without_deleting_file() {
        let dir = tempfile::tempdir().unwrap();
        let layout = freya_core::FreyaLayout::new(dir.path().join(".freya"));
        freya_core::ensure_root_skeleton(&layout).unwrap();
        let img = dir.path().join("888001_p0.jpg");
        freya_download_core::atomic_write_bytes(&img, b"shared-bytes", false).unwrap();
        freya_download_core::register_asset(
            &layout,
            freya_download_core::RegisterAssetRequest {
                source: "pixiv",
                work_id: "888001",
                slot: "p0",
                variant: "original",
                kind: freya_download_core::SharedMediaKind::Image,
                format: "jpg",
                path: &img,
                source_url: Some("https://i.pximg.net/888001_p0.jpg"),
            },
        )
        .unwrap();

        let engine = open_engine();
        engine
            .with_conn(|conn| {
                let removed = clear_completed_tasks_with_layout(conn, Some("pixiv"), None, Some(&layout))?;
                assert_eq!(removed, 1);
                assert!(img.exists());
                assert!(load_dismissed_shared_keys(conn).contains_key("pixiv:888001"));

                let mut merged = Vec::new();
                merge_shared_work_indices_into_bridge_tasks(conn, &layout, &mut merged);
                assert!(merged.is_empty());

                let hist = list_download_history_with_layout(conn, &json!({}), Some(&layout))?;
                assert_eq!(hist["totalCount"], 1);
                assert_eq!(hist["items"][0]["taskId"], "pixiv:888001");
                assert_eq!(hist["items"][0]["fileExists"], true);
                assert!(hist["items"][0]["clearedFromQueueAt"].as_i64().is_some());
                Ok(())
            })
            .unwrap();
    }

    #[test]
    fn delete_task_archives_before_removal_and_redownload_increments_count() {
        let engine = open_engine();
        engine
            .with_conn(|conn| {
                upsert_download_task(
                    conn,
                    "danbooru:77",
                    "danbooru",
                    "77",
                    "Danbooru",
                    "Starlight",
                    "https://cdn.test/77.png",
                    "/tmp/no_such_77.png",
                    "COMPLETED",
                    100,
                    100,
                    None,
                    1000,
                )?;
                assert!(delete_task_by_key(conn, "danbooru:77")?);
                let hist = list_download_history_with_layout(conn, &json!({}), None)?;
                assert_eq!(hist["items"][0]["taskId"], "danbooru:77");
                assert_eq!(hist["items"][0]["downloadCount"], 1);
                assert!(hist["items"][0]["clearedFromQueueAt"].as_i64().is_some());

                // Re-completing increments downloadCount and clears clearedFromQueueAt.
                upsert_download_task(
                    conn,
                    "danbooru:77",
                    "danbooru",
                    "77",
                    "Danbooru",
                    "Starlight",
                    "https://cdn.test/77.png",
                    "/tmp/no_such_77.png",
                    "COMPLETED",
                    100,
                    100,
                    None,
                    2000,
                )?;
                let hist2 = list_download_history_with_layout(conn, &json!({}), None)?;
                assert_eq!(hist2["items"][0]["downloadCount"], 2);
                assert!(hist2["items"][0]["clearedFromQueueAt"].is_null());
                Ok(())
            })
            .unwrap();
    }

    #[test]
    fn webpage_source_never_persists_media_referer() {
        let engine = open_engine();
        engine
            .with_conn(|conn| {
                record_download_history_entry(
                    conn,
                    DownloadHistoryRecord {
                        canonical_key: "webpage:https://example.test/p",
                        source_id: "webpage",
                        native_id: "https://example.test/p",
                        source_display_name: "Web",
                        title: "Private Page",
                        media_url: "https://cdn.example.test/a.jpg",
                        media_referer: Some("https://secret.example.test/token?a=1"),
                        dest_file_path: "/tmp/a.jpg",
                        state: "COMPLETED",
                        downloaded_bytes: 10,
                        total_bytes: 10,
                        error_message: None,
                        timestamp_ms: 1000,
                        cleared_at: None,
                        increment_completion: true,
                    },
                )?;
                let hist = list_download_history_with_layout(conn, &json!({}), None)?;
                assert!(hist["items"][0]["mediaReferer"].is_null());
                Ok(())
            })
            .unwrap();
    }

    #[test]
    fn backfill_runs_once_and_never_resurrects_deleted_history() {
        let engine = open_engine();
        engine
            .with_conn(|conn| {
                conn.execute(
                    "INSERT INTO ptilo_booru_downloads \
                     (canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, \
                      destFilePath, state, downloadedBytes, totalBytes, createdAt, updatedAt) \
                     VALUES ('danbooru:1', 'danbooru', '1', 'Danbooru', 'Existing', '', '/tmp/1.jpg', 'COMPLETED', 5, 5, 100, 100);",
                    [],
                )
                .unwrap();
                conn.execute(
                    "INSERT INTO ptilo_download_tasks \
                     (taskId, workId, title, workType, sourceUrl, destFilePath, format, \
                      downloadedBytes, totalBytes, state, createdAt, completedAt) \
                     VALUES ('legacy-9', 9, 'Legacy Novel', 'novel', '', '/tmp/9.txt', 'txt', 9, 9, 'COMPLETED', 50, 80);",
                    [],
                )
                .unwrap();

                let hist = list_download_history_with_layout(conn, &json!({}), None)?;
                assert_eq!(hist["totalCount"], 2);
                assert!(delete_download_history_entry(conn, "danbooru:1")?);
                let hist_after = list_download_history_with_layout(conn, &json!({}), None)?;
                assert_eq!(hist_after["totalCount"], 1);
                assert_eq!(hist_after["items"][0]["taskId"], "pixiv:novel:9");

                // Clear remaining history.
                assert_eq!(clear_download_history(conn, None, None)?, 1);
                let empty = list_download_history_with_layout(conn, &json!({}), None)?;
                assert_eq!(empty["totalCount"], 0);
                Ok(())
            })
            .unwrap();
    }

    #[test]
    fn force_redownload_requeues_completed_task_and_undismisses() {
        let engine = open_engine();
        engine
            .with_conn(|conn| {
                upsert_download_task(
                    conn,
                    "danbooru:55",
                    "danbooru",
                    "55",
                    "Danbooru",
                    "Retry Me",
                    "https://cdn.test/55.jpg",
                    "/tmp/55.jpg",
                    "COMPLETED",
                    10,
                    10,
                    None,
                    1000,
                )?;
                let (added_normal, _) = crate::booru_download_and_diag::enqueue::enqueue_one(
                    conn,
                    &json!({
                        "canonicalKey": "danbooru:55",
                        "sourceId": "danbooru",
                        "nativeId": "55",
                        "mediaUrl": "https://cdn.test/55.jpg",
                    }),
                    1500,
                )?;
                assert!(!added_normal);

                clear_completed_tasks_with_layout(
                    conn,
                    None,
                    Some(&["danbooru:55".to_string()]),
                    None,
                )?;
                assert!(load_dismissed_shared_keys(conn).contains_key("danbooru:55"));

                let (added_force, task) = crate::booru_download_and_diag::enqueue::enqueue_one(
                    conn,
                    &json!({
                        "canonicalKey": "danbooru:55",
                        "sourceId": "danbooru",
                        "nativeId": "55",
                        "mediaUrl": "https://cdn.test/55.jpg",
                        "forceRedownload": true,
                    }),
                    2000,
                )?;
                assert!(added_force);
                assert_eq!(task["state"], "QUEUED");
                assert!(!load_dismissed_shared_keys(conn).contains_key("danbooru:55"));
                Ok(())
            })
            .unwrap();
    }

    #[test]
    fn dismissed_shared_keys_persist_with_updated_at_and_hide_from_tasks_list() {
        let engine = open_engine();
        engine
            .with_conn(|conn| {
                let mut map = std::collections::HashMap::new();
                map.insert("pixiv:999".to_string(), 5000_i64);
                save_dismissed_shared_keys(conn, &map)?;
                let loaded = load_dismissed_shared_keys(conn);
                assert_eq!(loaded.get("pixiv:999"), Some(&5000));
                Ok(())
            })
            .unwrap();
    }
}
