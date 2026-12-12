use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

/// SQLite tables for remaining Ptilo CMP Desktop repositories migrated from Room to Rust:
/// - `TaskRepository` (`ptilo_download_tasks`)
/// - `BookmarkStateRepository` (`ptilo_bookmark_states`)
/// - `MultiSourceKeepRepository` (`ptilo_multi_source_keeps`)
/// - `FeedProgressRepository` (`ptilo_feed_progress`)
/// - `FeedMediaFilterRepository` & generic namespaced KV (`ptilo_kv_blob`)
pub const DESKTOP_STORAGE_EXT_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_download_tasks (
    taskId TEXT NOT NULL PRIMARY KEY,
    workId INTEGER NOT NULL DEFAULT 0,
    title TEXT NOT NULL DEFAULT '',
    authorName TEXT NOT NULL DEFAULT '',
    workType TEXT NOT NULL DEFAULT 'illust',
    sourceUrl TEXT NOT NULL DEFAULT '',
    destFilePath TEXT NOT NULL DEFAULT '',
    format TEXT NOT NULL DEFAULT 'jpg',
    downloadedBytes INTEGER NOT NULL DEFAULT 0,
    totalBytes INTEGER NOT NULL DEFAULT 0,
    state TEXT NOT NULL DEFAULT 'QUEUED',
    errorMessage TEXT,
    createdAt INTEGER NOT NULL DEFAULT 0,
    completedAt INTEGER
);
CREATE INDEX IF NOT EXISTS idx_ptilo_dl_tasks_created
    ON ptilo_download_tasks(createdAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_bookmark_states (
    accountId INTEGER NOT NULL,
    illustId INTEGER NOT NULL,
    bookmarked INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(accountId, illustId)
);

CREATE TABLE IF NOT EXISTS ptilo_multi_source_keeps (
    canonicalKey TEXT NOT NULL PRIMARY KEY,
    sourceId TEXT NOT NULL,
    nativeId TEXT NOT NULL,
    createdAt INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ptilo_feed_progress (
    accountId INTEGER NOT NULL,
    streamKey TEXT NOT NULL,
    payloadJson TEXT NOT NULL,
    deletedAt INTEGER,
    updatedAt INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(accountId, streamKey)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_feed_progress_account_updated
    ON ptilo_feed_progress(accountId, updatedAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_kv_blob (
    namespace TEXT NOT NULL,
    key TEXT NOT NULL,
    value TEXT NOT NULL,
    updatedAt INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(namespace, key)
);
"#;

const FEED_PROGRESS_TTL_MS: i64 = 30 * 24 * 60 * 60 * 1000;
const MAX_FEED_PROGRESS_ITEMS: i64 = 200;

pub fn try_dispatch_desktop_storage_ext(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        // ── AccountRepository full CRUD ──
        "auth.save_session" => {
            let uid = req_i64(params, "userId")?;
            let uname = params.get("userName").and_then(Value::as_str).unwrap_or("");
            let uacct = params
                .get("userAccount")
                .and_then(Value::as_str)
                .unwrap_or("");
            let avatar = params
                .get("avatarUrl")
                .and_then(Value::as_str)
                .unwrap_or("");
            let access = params
                .get("accessToken")
                .and_then(Value::as_str)
                .unwrap_or("");
            let refresh = params
                .get("refreshToken")
                .and_then(Value::as_str)
                .unwrap_or("");
            let is_premium = i64::from(
                params
                    .get("isPremium")
                    .and_then(Value::as_bool)
                    .unwrap_or(false),
            );
            let updated_at = params
                .get("updatedAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let expires_at = params
                .get("expiresAt")
                .and_then(Value::as_i64)
                .unwrap_or(updated_at + 3_600_000);
            conn.execute("UPDATE ptilo_accounts SET isActive = 0;", [])
                .map_err(sql_err)?;
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_accounts \
                 (userId, userName, userAccount, avatarUrl, accessToken, refreshToken, isActive, isPremium, source, updatedAt) \
                 VALUES (?1,?2,?3,?4,?5,?6,1,?7,'pixiv',?8);",
                params![uid, uname, uacct, avatar, access, refresh, is_premium, updated_at],
            )
            .map_err(sql_err)?;
            upsert_blob(
                conn,
                "account_expires",
                &uid.to_string(),
                &expires_at.to_string(),
                now_ms,
            )?;
            json!({ "ok": true, "data": { "userId": uid, "saved": true } })
        }
        "auth.update_tokens" => {
            let uid = req_i64(params, "userId")?;
            let access = params
                .get("accessToken")
                .and_then(Value::as_str)
                .unwrap_or("");
            let refresh = params
                .get("refreshToken")
                .and_then(Value::as_str)
                .unwrap_or("");
            let expires_at = params
                .get("expiresAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms + 3_600_000);
            let affected = conn
                .execute(
                    "UPDATE ptilo_accounts SET accessToken = ?1, refreshToken = ?2, updatedAt = ?3 WHERE userId = ?4;",
                    params![access, refresh, now_ms, uid],
                )
                .map_err(sql_err)?;
            if affected > 0 {
                upsert_blob(
                    conn,
                    "account_expires",
                    &uid.to_string(),
                    &expires_at.to_string(),
                    now_ms,
                )?;
            }
            json!({ "ok": true, "data": { "userId": uid, "updated": affected > 0 } })
        }
        "auth.list_full" => {
            let mut stmt = conn
                .prepare(
                    "SELECT userId, userName, userAccount, avatarUrl, accessToken, refreshToken, isActive, isPremium, updatedAt \
                     FROM ptilo_accounts ORDER BY isActive DESC, updatedAt DESC;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map([], |r| {
                    Ok((
                        r.get::<_, i64>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, String>(2)?,
                        r.get::<_, String>(3)?,
                        r.get::<_, String>(4)?,
                        r.get::<_, String>(5)?,
                        r.get::<_, i64>(6)? != 0,
                        r.get::<_, i64>(7)? != 0,
                        r.get::<_, i64>(8)?,
                    ))
                })
                .map_err(sql_err)?;
            let mut list = Vec::new();
            for row in rows {
                let (uid, uname, uacct, avatar, access, refresh, active, prem, updated) =
                    row.map_err(sql_err)?;
                let exp = get_blob(conn, "account_expires", &uid.to_string())?
                    .and_then(|s| s.parse::<i64>().ok())
                    .unwrap_or(updated + 3_600_000);
                list.push(json!({
                    "userId": uid,
                    "userName": uname,
                    "userAccount": uacct,
                    "avatarUrl": avatar,
                    "accessToken": access,
                    "refreshToken": refresh,
                    "expiresAt": exp,
                    "isActive": active,
                    "isPremium": prem,
                    "updatedAt": updated,
                }));
            }
            json!({ "ok": true, "data": list })
        }

        // ── TaskRepository CRUD ──
        "task.save" => {
            let tid = req_str(params, "taskId")?;
            let wid = params.get("workId").and_then(Value::as_i64).unwrap_or(0);
            let title = params.get("title").and_then(Value::as_str).unwrap_or("");
            let author = params
                .get("authorName")
                .and_then(Value::as_str)
                .unwrap_or("");
            let wtype = params
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            let src = params
                .get("sourceUrl")
                .and_then(Value::as_str)
                .unwrap_or("");
            let dest = params
                .get("destFilePath")
                .and_then(Value::as_str)
                .unwrap_or("");
            let fmt = params
                .get("format")
                .and_then(Value::as_str)
                .unwrap_or("jpg");
            let dl = params
                .get("downloadedBytes")
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let tot = params
                .get("totalBytes")
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let state = params
                .get("state")
                .and_then(Value::as_str)
                .unwrap_or("QUEUED");
            let err = params.get("errorMessage").and_then(Value::as_str);
            let created = params
                .get("createdAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let completed = params.get("completedAt").and_then(Value::as_i64);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_download_tasks \
                 (taskId, workId, title, authorName, workType, sourceUrl, destFilePath, format, \
                  downloadedBytes, totalBytes, state, errorMessage, createdAt, completedAt) \
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14);",
                params![
                    tid, wid, title, author, wtype, src, dest, fmt, dl, tot, state, err, created,
                    completed
                ],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "taskId": tid, "saved": true } })
        }
        "task.get" => {
            let tid = req_str(params, "taskId")?;
            let item = conn
                .query_row(
                    "SELECT taskId, workId, title, authorName, workType, sourceUrl, destFilePath, format, \
                            downloadedBytes, totalBytes, state, errorMessage, createdAt, completedAt \
                     FROM ptilo_download_tasks WHERE taskId = ?1;",
                    params![tid],
                    task_row_to_json,
                )
                .optional()
                .map_err(sql_err)?;
            json!({ "ok": true, "data": item })
        }
        "task.list" => {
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
            let mut stmt = conn
                .prepare(
                    "SELECT taskId, workId, title, authorName, workType, sourceUrl, destFilePath, format, \
                            downloadedBytes, totalBytes, state, errorMessage, createdAt, completedAt \
                     FROM ptilo_download_tasks ORDER BY createdAt DESC LIMIT ?1 OFFSET ?2;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![limit, offset], task_row_to_json)
                .map_err(sql_err)?;
            let mut out = Vec::new();
            for r in rows {
                out.push(r.map_err(sql_err)?);
            }
            json!({ "ok": true, "data": out })
        }
        "task.delete" => {
            let tid = req_str(params, "taskId")?;
            let affected = conn
                .execute(
                    "DELETE FROM ptilo_download_tasks WHERE taskId = ?1;",
                    params![tid],
                )
                .map_err(sql_err)?;
            json!({ "ok": true, "data": { "taskId": tid, "deleted": affected > 0 } })
        }

        // ── BookmarkStateRepository CRUD ──
        "bookmark_state.get" => {
            let aid = req_i64(params, "accountId")?;
            let iid = req_i64(params, "illustId")?;
            let val: Option<i64> = conn
                .query_row(
                    "SELECT bookmarked FROM ptilo_bookmark_states WHERE accountId = ?1 AND illustId = ?2;",
                    params![aid, iid],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
            json!({ "ok": true, "data": { "bookmarked": val.map(|v| v != 0) } })
        }
        "bookmark_state.list" => {
            let aid = req_i64(params, "accountId")?;
            let mut stmt = conn
                .prepare(
                    "SELECT illustId, bookmarked FROM ptilo_bookmark_states WHERE accountId = ?1;",
                )
                .map_err(sql_err)?;
            let mut map = serde_json::Map::new();
            for row in stmt
                .query_map(params![aid], |r| {
                    Ok((r.get::<_, i64>(0)?, r.get::<_, i64>(1)? != 0))
                })
                .map_err(sql_err)?
            {
                let (iid, bm) = row.map_err(sql_err)?;
                map.insert(iid.to_string(), Value::Bool(bm));
            }
            json!({ "ok": true, "data": Value::Object(map) })
        }
        "bookmark_state.set" => {
            let aid = req_i64(params, "accountId")?;
            let iid = req_i64(params, "illustId")?;
            let bm = params
                .get("bookmarked")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_bookmark_states (accountId, illustId, bookmarked, updatedAt) \
                 VALUES (?1,?2,?3,?4);",
                params![aid, iid, i64::from(bm), now_ms],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "accountId": aid, "illustId": iid, "bookmarked": bm } })
        }
        "bookmark_state.remove" => {
            let aid = req_i64(params, "accountId")?;
            let iid = req_i64(params, "illustId")?;
            let n = conn
                .execute(
                    "DELETE FROM ptilo_bookmark_states WHERE accountId = ?1 AND illustId = ?2;",
                    params![aid, iid],
                )
                .map_err(sql_err)?;
            json!({ "ok": true, "data": { "removed": n > 0 } })
        }
        "bookmark_state.clear_account" => {
            let aid = req_i64(params, "accountId")?;
            conn.execute(
                "DELETE FROM ptilo_bookmark_states WHERE accountId = ?1;",
                params![aid],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "cleared": true } })
        }

        // ── FeedMediaFilterRepository ──
        "feed_filter.get" => {
            let surface = req_str(params, "surface")?;
            let val = get_blob(conn, "feed_media_filter", surface)?;
            json!({ "ok": true, "data": { "surface": surface, "filter": val } })
        }
        "feed_filter.set" => {
            let surface = req_str(params, "surface")?;
            let filter = req_str(params, "filter")?;
            upsert_blob(conn, "feed_media_filter", surface, filter, now_ms)?;
            json!({ "ok": true, "data": { "surface": surface, "filter": filter } })
        }

        // ── FeedProgressRepository ──
        "feed_progress.get" => {
            let aid = req_i64(params, "accountId")?;
            let key = req_str(params, "streamKey")?;
            let now = params
                .get("nowMs")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let cutoff = now - FEED_PROGRESS_TTL_MS;
            let row: Option<(String, i64)> = conn
                .query_row(
                    "SELECT payloadJson, updatedAt FROM ptilo_feed_progress \
                     WHERE accountId = ?1 AND streamKey = ?2 AND deletedAt IS NULL;",
                    params![aid, key],
                    |r| Ok((r.get(0)?, r.get(1)?)),
                )
                .optional()
                .map_err(sql_err)?;
            let payload = match row {
                Some((_, updated_at)) if updated_at < cutoff => {
                    conn.execute(
                        "DELETE FROM ptilo_feed_progress WHERE accountId = ?1 AND streamKey = ?2 AND deletedAt IS NULL;",
                        params![aid, key],
                    )
                    .map_err(sql_err)?;
                    None
                }
                Some((p, _)) => Some(p),
                None => None,
            };
            json!({ "ok": true, "data": { "payloadJson": payload } })
        }
        "feed_progress.save" => {
            let aid = req_i64(params, "accountId")?;
            let key = req_str(params, "streamKey")?;
            let payload = req_str(params, "payloadJson")?;
            let now = params
                .get("nowMs")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let updated_at = params
                .get("updatedAt")
                .and_then(Value::as_i64)
                .unwrap_or(now);
            let cutoff = now - FEED_PROGRESS_TTL_MS;
            if updated_at < cutoff {
                json!({ "ok": true, "data": { "saved": false, "reason": "expired" } })
            } else {
                let tombstone_del: Option<Option<i64>> = conn
                    .query_row(
                        "SELECT deletedAt FROM ptilo_feed_progress WHERE accountId = ?1 AND streamKey = ?2;",
                        params![aid, key],
                        |r| r.get(0),
                    )
                    .optional()
                    .map_err(sql_err)?;
                if let Some(Some(del)) = tombstone_del
                    && del >= updated_at
                {
                    json!({ "ok": true, "data": { "saved": false, "reason": "tombstone" } })
                } else {
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_feed_progress (accountId, streamKey, payloadJson, deletedAt, updatedAt) \
                         VALUES (?1,?2,?3,NULL,?4);",
                        params![aid, key, payload, updated_at],
                    )
                    .map_err(sql_err)?;
                    prune_feed_progress(conn, aid, cutoff)?;
                    json!({ "ok": true, "data": { "saved": true } })
                }
            }
        }
        "feed_progress.delete" => {
            let aid = req_i64(params, "accountId")?;
            let key = req_str(params, "streamKey")?;
            let del_at = params
                .get("deletedAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            conn.execute(
                "INSERT INTO ptilo_feed_progress (accountId, streamKey, payloadJson, deletedAt, updatedAt) \
                 VALUES (?1, ?2, '', ?3, ?3) \
                 ON CONFLICT(accountId, streamKey) DO UPDATE SET \
                     payloadJson = '', \
                     deletedAt = excluded.deletedAt, \
                     updatedAt = excluded.updatedAt;",
                params![aid, key, del_at],
            )
            .map_err(sql_err)?;
            prune_feed_progress(conn, aid, del_at - FEED_PROGRESS_TTL_MS)?;
            json!({ "ok": true, "data": { "deleted": true } })
        }
        "feed_progress.clear" => {
            let aid = req_i64(params, "accountId")?;
            let del_at = params
                .get("deletedAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            conn.execute(
                "UPDATE ptilo_feed_progress SET payloadJson = '', deletedAt = ?1, updatedAt = ?1 \
                 WHERE accountId = ?2 AND deletedAt IS NULL;",
                params![del_at, aid],
            )
            .map_err(sql_err)?;
            prune_feed_progress(conn, aid, del_at - FEED_PROGRESS_TTL_MS)?;
            json!({ "ok": true, "data": { "cleared": true } })
        }
        "feed_progress.list" => {
            let aid = req_i64(params, "accountId")?;
            let now = params
                .get("nowMs")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let cutoff = now - FEED_PROGRESS_TTL_MS;
            conn.execute(
                "DELETE FROM ptilo_feed_progress WHERE accountId = ?1 AND deletedAt IS NULL AND updatedAt < ?2;",
                params![aid, cutoff],
            )
            .map_err(sql_err)?;
            let mut stmt = conn
                .prepare(
                    "SELECT streamKey, payloadJson FROM ptilo_feed_progress \
                     WHERE accountId = ?1 AND deletedAt IS NULL ORDER BY updatedAt DESC;",
                )
                .map_err(sql_err)?;
            let mut out = Vec::new();
            for row in stmt
                .query_map(params![aid], |r| Ok(json!({ "streamKey": r.get::<_, String>(0)?, "payloadJson": r.get::<_, String>(1)? })))
                .map_err(sql_err)?
            {
                out.push(row.map_err(sql_err)?);
            }
            json!({ "ok": true, "data": out })
        }
        "feed_progress.archive" => {
            let aid = req_i64(params, "accountId")?;
            let now = params
                .get("nowMs")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            prune_feed_progress(conn, aid, now - FEED_PROGRESS_TTL_MS)?;
            let mut cp_stmt = conn
                .prepare(
                    "SELECT streamKey, payloadJson FROM ptilo_feed_progress \
                     WHERE accountId = ?1 AND deletedAt IS NULL ORDER BY updatedAt DESC;",
                )
                .map_err(sql_err)?;
            let mut checkpoints = Vec::new();
            for row in cp_stmt
                .query_map(params![aid], |r| Ok(json!({ "streamKey": r.get::<_, String>(0)?, "payloadJson": r.get::<_, String>(1)? })))
                .map_err(sql_err)?
            {
                checkpoints.push(row.map_err(sql_err)?);
            }
            let mut tb_stmt = conn
                .prepare(
                    "SELECT streamKey, deletedAt FROM ptilo_feed_progress \
                     WHERE accountId = ?1 AND deletedAt IS NOT NULL;",
                )
                .map_err(sql_err)?;
            let mut tombstones = serde_json::Map::new();
            for row in tb_stmt
                .query_map(params![aid], |r| {
                    Ok((r.get::<_, String>(0)?, r.get::<_, i64>(1)?))
                })
                .map_err(sql_err)?
            {
                let (k, del_at) = row.map_err(sql_err)?;
                tombstones.insert(k, json!(del_at));
            }
            json!({
                "ok": true,
                "data": {
                    "version": 1,
                    "checkpoints": checkpoints,
                    "tombstones": Value::Object(tombstones),
                }
            })
        }
        "feed_progress.replace_archive" => {
            let aid = req_i64(params, "accountId")?;
            let now = params
                .get("nowMs")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            conn.execute(
                "DELETE FROM ptilo_feed_progress WHERE accountId = ?1;",
                params![aid],
            )
            .map_err(sql_err)?;
            if let Some(tombstones) = params.get("tombstones").and_then(Value::as_object) {
                for (stream_key, val) in tombstones {
                    if let Some(del_at) = val.as_i64() {
                        conn.execute(
                            "INSERT OR REPLACE INTO ptilo_feed_progress (accountId, streamKey, payloadJson, deletedAt, updatedAt) \
                             VALUES (?1, ?2, '', ?3, ?3);",
                            params![aid, stream_key, del_at],
                        )
                        .map_err(sql_err)?;
                    }
                }
            }
            if let Some(checkpoints) = params.get("checkpoints").and_then(Value::as_array) {
                for item in checkpoints {
                    let key = req_str(item, "streamKey")?;
                    let payload = req_str(item, "payloadJson")?;
                    let updated_at = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(now);
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_feed_progress (accountId, streamKey, payloadJson, deletedAt, updatedAt) \
                         VALUES (?1, ?2, ?3, NULL, ?4);",
                        params![aid, key, payload, updated_at],
                    )
                    .map_err(sql_err)?;
                }
            }
            prune_feed_progress(conn, aid, now - FEED_PROGRESS_TTL_MS)?;
            json!({ "ok": true, "data": { "saved": true } })
        }

        // ── QuickReview Persistence, Account Isolation & Scoped Reset (GAP-REV-001/002/003) ──
        "quick_review.load" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let key = aid.to_string();
            let primary = get_blob(conn, "quick_review_primary", &key)?;
            let backup = get_blob(conn, "quick_review_backup", &key)?;
            let (mut state_val, recovered) = match primary
                .as_deref()
                .and_then(|s| serde_json::from_str::<Value>(s).ok())
            {
                Some(v) => (Some(v), false),
                None => match backup
                    .as_deref()
                    .and_then(|s| serde_json::from_str::<Value>(s).ok())
                {
                    Some(v) => (Some(v), primary.is_some()),
                    None => (None, false),
                },
            };
            if let Some(state) = state_val.as_mut().and_then(Value::as_object_mut) {
                crate::quick_review_store::apply_legacy_preferences(conn, state);
            } else if state_val.is_none() {
                let mut state = serde_json::Map::new();
                crate::quick_review_store::apply_legacy_preferences(conn, &mut state);
                if !state.is_empty() {
                    state.insert("accountId".into(), json!(aid));
                    state_val = Some(Value::Object(state));
                }
            }
            json!({
                "ok": true,
                "data": {
                    "accountId": aid,
                    "state": state_val,
                    "recoveredFromBackup": recovered,
                }
            })
        }
        "quick_review.save" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let key = aid.to_string();
            let mut state = if let Some(s) = params.get("stateJson").and_then(Value::as_str) {
                serde_json::from_str::<Value>(s).map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid quick_review stateJson: {e}"),
                })?
            } else {
                params
                    .get("state")
                    .cloned()
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing state or stateJson".into(),
                    })?
            };
            if let Some(prev) = get_blob(conn, "quick_review_primary", &key)?
                && let Ok(saved) = serde_json::from_str::<Value>(&prev)
            {
                if let Some(obj) = state.as_object_mut() {
                    // Flutter snapshots do not own engine-only progress (including imported pages).
                    for field in [
                        "seenPages",
                        "ignoreBookmarkRead",
                        "novelStatuses",
                        "novelSeenPages",
                        "novelIgnoreBookmarkRead",
                    ] {
                        if let Some(value) = saved.get(field) {
                            obj.entry(field).or_insert_with(|| value.clone());
                        }
                    }
                    obj.remove("sourceOfferedIds");
                    if obj
                        .get("batchHistoryIndex")
                        .and_then(Value::as_i64)
                        .is_some_and(|idx| idx >= 0)
                        && let Some(ids) = saved.get("sourceOfferedIds")
                    {
                        obj.insert("sourceOfferedIds".into(), ids.clone());
                    }
                }
                upsert_blob(conn, "quick_review_backup", &key, &prev, now_ms)?;
            }
            if let Some(obj) = state.as_object_mut() {
                obj.insert("updatedAt".into(), json!(now_ms));
            }
            let raw = serde_json::to_string(&state).map_err(|e| PtiloError::Internal {
                message: e.to_string(),
            })?;
            upsert_blob(conn, "quick_review_primary", &key, &raw, now_ms)?;
            json!({ "ok": true, "data": { "accountId": aid, "saved": true } })
        }
        "quick_review.reset" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let scope = params
                .get("scope")
                .and_then(Value::as_str)
                .unwrap_or("currentBatch");
            let key = aid.to_string();
            let mut state = get_blob(conn, "quick_review_primary", &key)?
                .and_then(|s| serde_json::from_str::<Value>(&s).ok())
                .unwrap_or_else(|| json!({}));

            let explicit_targets: std::collections::HashSet<String> = params
                .get("targetWorkIds")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(Value::as_str)
                        .map(ToOwned::to_owned)
                        .collect()
                })
                .unwrap_or_default();

            let mut tombstones = state
                .get("resetTombstones")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();

            let current_idx = state
                .get("batchHistoryIndex")
                .and_then(Value::as_i64)
                .unwrap_or(-1);

            let mut target_ids = explicit_targets;
            if scope == "currentBatch" && target_ids.is_empty() {
                if let Some(history) = state.get("batchHistory").and_then(Value::as_array)
                    && current_idx >= 0
                    && (current_idx as usize) < history.len()
                    && let Some(ids) = history[current_idx as usize]
                        .get("workIds")
                        .and_then(Value::as_array)
                {
                    for id in ids.iter().filter_map(Value::as_str) {
                        target_ids.insert(id.to_string());
                    }
                }
            }

            if let Some(statuses) = state.get_mut("statuses").and_then(Value::as_object_mut) {
                let keys: Vec<String> = if scope == "account" {
                    statuses.keys().cloned().collect()
                } else {
                    target_ids.iter().cloned().collect()
                };
                for k in keys {
                    if statuses.get(&k).and_then(Value::as_str) != Some("skipped") {
                        statuses.insert(k.clone(), json!("unread"));
                        tombstones.insert(k, json!(now_ms));
                    }
                }
            }

            if let Some(obj) = state.as_object_mut() {
                obj.remove("sourceOfferedIds");
                obj.insert("undoStack".into(), json!([]));
                obj.insert("lastPage".into(), Value::Null);
                obj.insert("updatedAt".into(), json!(now_ms));
                obj.insert("resetWatermarkMs".into(), json!(now_ms));
                obj.insert("resetTombstones".into(), Value::Object(tombstones));

                if scope == "account" {
                    obj.insert("batchHistory".into(), json!([]));
                    obj.insert("batchHistoryIndex".into(), json!(-1));
                } else if let Some(history) =
                    obj.get_mut("batchHistory").and_then(Value::as_array_mut)
                    && current_idx >= 0
                    && (current_idx as usize) < history.len()
                {
                    history.remove(current_idx as usize);
                    let next_idx = if history.is_empty() {
                        -1
                    } else {
                        (current_idx - 1).max(0).min((history.len() - 1) as i64)
                    };
                    obj.insert("batchHistoryIndex".into(), json!(next_idx));
                }
            }

            let encoded = serde_json::to_string(&state).map_err(|e| PtiloError::Internal {
                message: e.to_string(),
            })?;
            if let Some(prev) = get_blob(conn, "quick_review_primary", &key)?
                && serde_json::from_str::<Value>(&prev).is_ok()
            {
                upsert_blob(conn, "quick_review_backup", &key, &prev, now_ms)?;
            }
            upsert_blob(conn, "quick_review_primary", &key, &encoded, now_ms)?;
            json!({
                "ok": true,
                "data": {
                    "accountId": aid,
                    "scope": scope,
                    "resetWatermarkMs": now_ms,
                    "state": state,
                }
            })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn prune_feed_progress(conn: &Connection, account_id: i64, cutoff: i64) -> Result<(), PtiloError> {
    conn.execute(
        "DELETE FROM ptilo_feed_progress WHERE accountId = ?1 AND deletedAt IS NULL AND updatedAt < ?2;",
        params![account_id, cutoff],
    )
    .map_err(sql_err)?;
    conn.execute(
        "DELETE FROM ptilo_feed_progress WHERE accountId = ?1 AND deletedAt IS NOT NULL AND deletedAt < ?2;",
        params![account_id, cutoff],
    )
    .map_err(sql_err)?;
    conn.execute(
        "DELETE FROM ptilo_feed_progress \
         WHERE accountId = ?1 AND deletedAt IS NULL AND streamKey IN ( \
             SELECT streamKey FROM ptilo_feed_progress \
             WHERE accountId = ?1 AND deletedAt IS NULL \
             ORDER BY updatedAt DESC LIMIT -1 OFFSET ?2 \
         );",
        params![account_id, MAX_FEED_PROGRESS_ITEMS],
    )
    .map_err(sql_err)?;
    conn.execute(
        "DELETE FROM ptilo_feed_progress \
         WHERE accountId = ?1 AND deletedAt IS NOT NULL AND streamKey IN ( \
             SELECT streamKey FROM ptilo_feed_progress \
             WHERE accountId = ?1 AND deletedAt IS NOT NULL \
             ORDER BY deletedAt DESC LIMIT -1 OFFSET ?2 \
         );",
        params![account_id, MAX_FEED_PROGRESS_ITEMS],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn task_row_to_json(r: &rusqlite::Row<'_>) -> rusqlite::Result<Value> {
    Ok(json!({
        "taskId": r.get::<_, String>(0)?,
        "workId": r.get::<_, i64>(1)?,
        "title": r.get::<_, String>(2)?,
        "authorName": r.get::<_, String>(3)?,
        "workType": r.get::<_, String>(4)?,
        "sourceUrl": r.get::<_, String>(5)?,
        "destFilePath": r.get::<_, String>(6)?,
        "format": r.get::<_, String>(7)?,
        "downloadedBytes": r.get::<_, i64>(8)?,
        "totalBytes": r.get::<_, i64>(9)?,
        "state": r.get::<_, String>(10)?,
        "errorMessage": r.get::<_, Option<String>>(11)?,
        "createdAt": r.get::<_, i64>(12)?,
        "completedAt": r.get::<_, Option<i64>>(13)?,
    }))
}

pub(crate) fn upsert_blob(
    conn: &Connection,
    ns: &str,
    key: &str,
    val: &str,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES (?1,?2,?3,?4);",
        params![ns, key, val, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn get_blob(conn: &Connection, ns: &str, key: &str) -> Result<Option<String>, PtiloError> {
    conn.query_row(
        "SELECT value FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
        params![ns, key],
        |r| r.get(0),
    )
    .optional()
    .map_err(sql_err)
}

fn req_str<'a>(p: &'a Value, k: &str) -> Result<&'a str, PtiloError> {
    p.get(k)
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing string param: {k}"),
        })
}

fn req_i64(p: &Value, k: &str) -> Result<i64, PtiloError> {
    p.get(k)
        .and_then(Value::as_i64)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing integer param: {k}"),
        })
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn mem_conn() -> Connection {
        let conn = Connection::open_in_memory().expect("in-memory sqlite");
        conn.execute_batch(DESKTOP_STORAGE_EXT_SQL)
            .expect("init schema");
        conn
    }

    #[test]
    fn quick_review_persists_per_account_and_recovers_from_backup_on_corruption() {
        let conn = mem_conn();
        let state_v1 = json!({
            "batchSeq": 1,
            "batchHistoryIndex": 0,
            "batchHistory": [{ "id": "qr-batch-1", "workIds": ["101", "102"] }],
            "statuses": { "101": "read" },
            "undoStack": [{ "workId": "101", "prev": "unread" }]
        });
        try_dispatch_desktop_storage_ext(
            &conn,
            "quick_review.save",
            &json!({ "accountId": 42, "state": state_v1 }),
            1000,
        )
        .unwrap();

        // Guest (accountId=0) must be isolated from account 42.
        let guest = try_dispatch_desktop_storage_ext(
            &conn,
            "quick_review.load",
            &json!({ "accountId": 0 }),
            1001,
        )
        .unwrap()
        .unwrap();
        assert!(guest["data"]["state"].is_null());

        // Save v2 so v1 becomes backup, then corrupt primary.
        let state_v2 = json!({
            "batchSeq": 2,
            "batchHistoryIndex": 1,
            "batchHistory": [
                { "id": "qr-batch-1", "workIds": ["101", "102"] },
                { "id": "qr-batch-2", "workIds": ["201"] }
            ],
            "statuses": { "101": "read", "201": "read" },
            "undoStack": [{ "workId": "201", "prev": "unread" }]
        });
        try_dispatch_desktop_storage_ext(
            &conn,
            "quick_review.save",
            &json!({ "accountId": 42, "state": state_v2 }),
            2000,
        )
        .unwrap();
        upsert_blob(&conn, "quick_review_primary", "42", "{corrupted", 2500).unwrap();

        let loaded = try_dispatch_desktop_storage_ext(
            &conn,
            "quick_review.load",
            &json!({ "accountId": 42 }),
            3000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(loaded["data"]["recoveredFromBackup"], json!(true));
        assert_eq!(loaded["data"]["state"]["batchSeq"], json!(1));
    }

    #[test]
    fn quick_review_reset_preserves_other_batches_on_current_batch_and_invalidates_undo() {
        let conn = mem_conn();
        let state = json!({
            "batchSeq": 2,
            "batchHistoryIndex": 1,
            "batchHistory": [
                { "id": "qr-batch-1", "workIds": ["101"] },
                { "id": "qr-batch-2", "workIds": ["201", "202"] }
            ],
            "statuses": { "101": "read", "201": "read", "202": "skipped" },
            "undoStack": [{ "workId": "201", "prev": "unread" }]
        });
        try_dispatch_desktop_storage_ext(
            &conn,
            "quick_review.save",
            &json!({ "accountId": 7, "state": state }),
            1000,
        )
        .unwrap();

        let reset = try_dispatch_desktop_storage_ext(
            &conn,
            "quick_review.reset",
            &json!({ "accountId": 7, "scope": "currentBatch" }),
            2000,
        )
        .unwrap()
        .unwrap();
        let out = &reset["data"]["state"];
        assert_eq!(out["undoStack"].as_array().unwrap().len(), 0);
        assert_eq!(out["batchHistory"].as_array().unwrap().len(), 1);
        assert_eq!(out["batchHistory"][0]["id"], json!("qr-batch-1"));
        assert_eq!(out["statuses"]["101"], json!("read"));
        assert_eq!(out["statuses"]["201"], json!("unread"));
        assert_eq!(out["statuses"]["202"], json!("skipped"));
        assert_eq!(out["resetWatermarkMs"], json!(2000));
        assert_eq!(out["resetTombstones"]["201"], json!(2000));
    }
}
