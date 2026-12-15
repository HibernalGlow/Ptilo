mod settings_activity;
mod sync_pending;
mod sync_safety;
mod sync_snapshot;
pub use sync_safety::{list_pre_sync_backups, restore_pre_sync_backup};
pub use sync_snapshot::{
    SyncApplyReport, apply_merged_sync_snapshot, apply_merged_sync_snapshot_guarded,
    apply_merged_sync_snapshot_guarded_with_dict, apply_merged_sync_snapshot_with_dict,
    build_cloud_sync_snapshot_json, build_cloud_sync_snapshot_json_with_dict,
    load_sync_base_snapshot, load_sync_hlc_watermark, save_sync_hlc_watermark,
};

use std::collections::BTreeMap;
use std::path::PathBuf;

use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use ptilo_contracts::PtiloError;
use ptilo_network::build_pkce_login_request;
use rand::RngCore;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};
use sha2::{Digest, Sha256};

pub const EXTENDED_TABLES_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_accounts (
    userId INTEGER NOT NULL PRIMARY KEY,
    userName TEXT NOT NULL DEFAULT '',
    userAccount TEXT NOT NULL DEFAULT '',
    avatarUrl TEXT NOT NULL DEFAULT '',
    accessToken TEXT NOT NULL DEFAULT '',
    refreshToken TEXT NOT NULL DEFAULT '',
    isActive INTEGER NOT NULL DEFAULT 0,
    isPremium INTEGER NOT NULL DEFAULT 0,
    source TEXT NOT NULL DEFAULT 'pixiv',
    updatedAt INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS ptilo_settings_kv (
    key TEXT NOT NULL PRIMARY KEY,
    value TEXT NOT NULL,
    updatedAt INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS ptilo_settings_activity (
    key TEXT NOT NULL PRIMARY KEY,
    editCount INTEGER NOT NULL DEFAULT 0,
    lastEditedAt INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_ptilo_settings_activity_edited
    ON ptilo_settings_activity(lastEditedAt DESC);
CREATE TABLE IF NOT EXISTS ptilo_browse_history (
    workId INTEGER NOT NULL,
    workType TEXT NOT NULL DEFAULT 'illust',
    title TEXT NOT NULL DEFAULT '',
    authorId INTEGER NOT NULL DEFAULT 0,
    authorName TEXT NOT NULL DEFAULT '',
    coverUrl TEXT NOT NULL DEFAULT '',
    pageCount INTEGER NOT NULL DEFAULT 1,
    width INTEGER NOT NULL DEFAULT 0,
    height INTEGER NOT NULL DEFAULT 0,
    tagsJson TEXT NOT NULL DEFAULT '[]',
    sourceId TEXT NOT NULL DEFAULT 'pixiv',
    visitedAt INTEGER NOT NULL,
    PRIMARY KEY(workId, workType)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_browse_history_visited
    ON ptilo_browse_history(visitedAt DESC);
CREATE TABLE IF NOT EXISTS ptilo_muted_users (
    userId INTEGER NOT NULL PRIMARY KEY,
    userName TEXT NOT NULL DEFAULT '',
    createdAt INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS ptilo_muted_works (
    workId INTEGER NOT NULL,
    workType TEXT NOT NULL DEFAULT 'illust',
    title TEXT NOT NULL DEFAULT '',
    createdAt INTEGER NOT NULL,
    PRIMARY KEY(workId, workType)
);
"#;

#[derive(Debug, Clone)]
pub struct StoredAccountTokens {
    pub user_id: u64,
    pub access_token: String,
    pub refresh_token: String,
}

#[derive(Debug, Clone, Default)]
pub struct StoredAccountProfile {
    pub user_name: String,
    pub user_account: String,
    pub avatar_url: String,
    pub is_premium: bool,
}

pub fn load_account_profile(
    conn: &Connection,
    user_id: u64,
) -> Result<Option<StoredAccountProfile>, PtiloError> {
    conn.query_row(
        "SELECT userName, userAccount, avatarUrl, isPremium FROM ptilo_accounts WHERE userId = ?1;",
        params![user_id as i64],
        |r| {
            Ok(StoredAccountProfile {
                user_name: r.get(0)?,
                user_account: r.get(1)?,
                avatar_url: r.get(2)?,
                is_premium: r.get::<_, i64>(3)? != 0,
            })
        },
    )
    .optional()
    .map_err(sql_err)
}

pub fn update_account_profile(
    conn: &Connection,
    user_id: u64,
    user_name: &str,
    user_account: &str,
    avatar_url: &str,
    is_premium: bool,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "UPDATE ptilo_accounts SET userName = ?1, userAccount = ?2, avatarUrl = ?3, \
         isPremium = ?4, updatedAt = ?5 WHERE userId = ?6;",
        params![
            user_name,
            user_account,
            avatar_url,
            i64::from(is_premium),
            now_ms,
            user_id as i64,
        ],
    )
    .map_err(sql_err)?;
    Ok(())
}

pub fn count_accounts(conn: &Connection) -> Result<usize, PtiloError> {
    let count: i64 = conn
        .query_row("SELECT COUNT(*) FROM ptilo_accounts;", [], |r| r.get(0))
        .map_err(sql_err)?;
    Ok(count.max(0) as usize)
}

#[allow(clippy::too_many_arguments)]
pub fn save_account_full(
    conn: &Connection,
    user_id: u64,
    user_name: &str,
    user_account: &str,
    avatar_url: &str,
    access_token: &str,
    refresh_token: &str,
    is_premium: bool,
    expires_at: i64,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute("UPDATE ptilo_accounts SET isActive = 0;", [])
        .map_err(sql_err)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_accounts \
         (userId, userName, userAccount, avatarUrl, accessToken, refreshToken, isActive, isPremium, source, updatedAt) \
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, 1, ?7, 'pixiv', ?8);",
        params![
            user_id as i64,
            user_name,
            user_account,
            avatar_url,
            access_token,
            refresh_token,
            i64::from(is_premium),
            now_ms
        ],
    )
    .map_err(sql_err)?;
    crate::desktop_storage_ext::upsert_blob(
        conn,
        "account_expires",
        &user_id.to_string(),
        &expires_at.to_string(),
        now_ms,
    )?;
    Ok(())
}

pub fn save_account(
    conn: &Connection,
    user_id: u64,
    user_name: &str,
    user_account: &str,
    access_token: &str,
    refresh_token: &str,
    now_ms: i64,
) -> Result<(), PtiloError> {
    save_account_full(
        conn,
        user_id,
        user_name,
        user_account,
        "",
        access_token,
        refresh_token,
        false,
        now_ms + 3_600_000,
        now_ms,
    )
}

pub fn load_active_account(conn: &Connection) -> Result<Option<StoredAccountTokens>, PtiloError> {
    conn.query_row(
        "SELECT userId, accessToken, refreshToken FROM ptilo_accounts WHERE isActive = 1 LIMIT 1;",
        [],
        |r| {
            Ok(StoredAccountTokens {
                user_id: r.get::<_, i64>(0)? as u64,
                access_token: r.get(1)?,
                refresh_token: r.get(2)?,
            })
        },
    )
    .optional()
    .map_err(sql_err)
}

pub fn switch_account_in_db(
    conn: &Connection,
    user_id: u64,
    now_ms: i64,
) -> Result<Option<StoredAccountTokens>, PtiloError> {
    let exists: i64 = conn
        .query_row(
            "SELECT COUNT(*) FROM ptilo_accounts WHERE userId = ?1;",
            params![user_id as i64],
            |r| r.get(0),
        )
        .map_err(sql_err)?;
    if exists == 0 {
        return Err(PtiloError::NotFound {
            message: format!("account not found: {user_id}"),
        });
    }
    conn.execute("UPDATE ptilo_accounts SET isActive = 0;", [])
        .map_err(sql_err)?;
    conn.execute(
        "UPDATE ptilo_accounts SET isActive = 1, updatedAt = ?2 WHERE userId = ?1;",
        params![user_id as i64, now_ms],
    )
    .map_err(sql_err)?;
    load_active_account(conn)
}

/// Dispatches extended local domains (`auth.{list,remove,login_start}`, `settings.*`,
/// `history.*`, `sync.*`, `tasks.*`) natively in Rust without Kotlin.
pub fn try_dispatch_extended(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    try_dispatch_extended_with_dict(conn, None, method, params, now_ms)
}

pub fn try_dispatch_extended_with_dict(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    if let Some(timeline_res) =
        crate::timeline_rpc::try_dispatch_timeline(conn, method, params, now_ms)?
    {
        return Ok(Some(timeline_res));
    }
    let out = match method {
        // ── Accounts & PKCE ──
        "auth.list" => {
            let mut stmt = conn
                .prepare(
                    "SELECT userId, userName, userAccount, avatarUrl, isActive, isPremium, source \
                     FROM ptilo_accounts ORDER BY isActive DESC, updatedAt DESC;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map([], |r| {
                    Ok(json!({
                        "userId": r.get::<_, i64>(0)?,
                        "userName": r.get::<_, String>(1)?,
                        "userAccount": r.get::<_, String>(2)?,
                        "avatarUrl": r.get::<_, String>(3)?,
                        "isActive": r.get::<_, i64>(4)? != 0,
                        "isPremium": r.get::<_, i64>(5)? != 0,
                        "source": r.get::<_, String>(6)?,
                    }))
                })
                .map_err(sql_err)?;
            let mut list = Vec::new();
            for row in rows {
                list.push(row.map_err(sql_err)?);
            }
            envelope(Value::Array(list))
        }
        "auth.remove" => {
            let uid = req_i64(params, "userId")?;
            let affected = conn
                .execute(
                    "DELETE FROM ptilo_accounts WHERE userId = ?1;",
                    params![uid],
                )
                .map_err(sql_err)?;
            let _ = conn.execute(
                "DELETE FROM ptilo_kv_blob WHERE namespace = 'account_expires' AND key = ?1;",
                params![uid.to_string()],
            );
            envelope(json!({ "userId": uid, "removed": affected > 0 }))
        }
        "auth.login_start" => {
            let mut verifier_bytes = [0u8; 32];
            rand::rng().fill_bytes(&mut verifier_bytes);
            let verifier = URL_SAFE_NO_PAD.encode(verifier_bytes);
            let challenge = URL_SAFE_NO_PAD.encode(Sha256::digest(verifier.as_bytes()));
            let req = build_pkce_login_request(verifier, challenge);
            envelope(json!({
                "loginUrl": req.login_url,
                "codeVerifier": req.code_verifier,
                "codeChallenge": req.code_challenge,
            }))
        }

        // ── Settings KV & Shaft-compatible Export/Import (GAP-SET-006 / GAP-SET-007) ──
        "settings.get" => {
            let key = req_str(params, "key")?;
            let val: Option<String> = conn
                .query_row(
                    "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
                    params![key],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?
                .or_else(|| default_setting_value(key).map(ToOwned::to_owned));
            envelope(json!({ "key": key, "value": val }))
        }
        "settings.set" => {
            let key = req_str(params, "key")?;
            let raw_val = params.get("value").and_then(Value::as_str).unwrap_or("");
            let val = crate::settings_compat::clamp_setting_value(key, raw_val);
            let prev_val: Option<String> = conn
                .query_row(
                    "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
                    params![key],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                params![key, val, now_ms],
            )
            .map_err(sql_err)?;
            if prev_val.as_deref() != Some(val.as_str()) {
                let _ = settings_activity::record_setting_edit(conn, key, now_ms);
            }
            envelope(json!({ "key": key, "value": val }))
        }
        "settings.activity.record" => envelope(settings_activity::dispatch_activity_record(
            conn, params, now_ms,
        )?),
        "settings.activity.top" => envelope(settings_activity::dispatch_activity_top(
            conn, params, now_ms,
        )?),
        "settings.effective" => envelope(crate::settings_compat::read_effective_settings(conn)),
        "settings.export" => {
            let include_account = params
                .get("includeAccount")
                .or_else(|| params.get("includeAccounts"))
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let (doc, count) =
                crate::settings_compat::export_settings_shaft_json(conn, include_account)?;
            let serialized =
                serde_json::to_string_pretty(&doc).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?;
            envelope(json!({
                "json": serialized,
                "count": count,
                "includedAccount": include_account && doc.get("ptiloAccount").is_some(),
            }))
        }
        "settings.import" => {
            let raw = req_str(params, "json")?;
            let restore_account = params
                .get("restoreAccount")
                .or_else(|| params.get("includeAccount"))
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let report = crate::settings_compat::import_settings_shaft_json(
                conn,
                raw,
                restore_account,
                now_ms,
            )?;
            envelope(json!({
                "importedCount": report.imported_count,
                "strippedSensitiveCount": report.stripped_sensitive_count,
                "preservedUnknownCount": report.preserved_unknown_count,
                "restoredAccounts": report.restored_accounts,
            }))
        }

        // ── Browse History ──
        "history.list" => {
            ensure_history_meta_columns(conn);
            let limit = params
                .get("limit")
                .and_then(Value::as_i64)
                .unwrap_or(60)
                .clamp(1, 500);
            let mut stmt = conn
                .prepare(
                    "SELECT workId, workType, title, authorId, authorName, coverUrl, pageCount, width, height, tagsJson, sourceId, visitedAt \
                     FROM ptilo_browse_history ORDER BY visitedAt DESC LIMIT ?1;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![limit], |r| {
                    let tags_raw: String = r.get(9)?;
                    let tags: Vec<String> = serde_json::from_str(&tags_raw).unwrap_or_default();
                    let source_id: String = r.get(10)?;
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
                        "tags": tags,
                        "sourceId": if source_id.is_empty() { "pixiv".to_string() } else { source_id },
                        "visitedAt": r.get::<_, i64>(11)?,
                    }))
                })
                .map_err(sql_err)?;
            let mut items = Vec::new();
            for row in rows {
                items.push(row.map_err(sql_err)?);
            }
            envelope(Value::Array(items))
        }
        "history.add" => {
            ensure_history_meta_columns(conn);
            let work_id = req_i64(params, "workId")?;
            let work_type = params
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            let title = params.get("title").and_then(Value::as_str).unwrap_or("");
            let author_id = params.get("authorId").and_then(Value::as_i64).unwrap_or(0);
            let author_name = params
                .get("authorName")
                .and_then(Value::as_str)
                .unwrap_or("");
            let cover_url = params.get("coverUrl").and_then(Value::as_str).unwrap_or("");
            let page_count = params.get("pageCount").and_then(Value::as_i64).unwrap_or(1);
            let width = params
                .get("width")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let height = params
                .get("height")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let tags: Vec<String> = params
                .get("tags")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(Value::as_str)
                        .map(ToOwned::to_owned)
                        .collect()
                })
                .unwrap_or_default();
            let tags_json = serde_json::to_string(&tags).unwrap_or_else(|_| "[]".to_string());
            let source_id = params
                .get("sourceId")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
                .unwrap_or("pixiv");
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_browse_history \
                 (workId, workType, title, authorId, authorName, coverUrl, pageCount, width, height, tagsJson, sourceId, visitedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12);",
                params![work_id, work_type, title, author_id, author_name, cover_url, page_count, width, height, tags_json, source_id, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "workId": work_id, "recorded": true }))
        }
        "history.clear" => {
            conn.execute("DELETE FROM ptilo_browse_history;", [])
                .map_err(sql_err)?;
            envelope(json!({ "cleared": true }))
        }
        "history.compute_stats" | "stats.compute_overview" => {
            ensure_history_meta_columns(conn);
            let mut input: ptilo_domain::StatsComputeInput = serde_json::from_value(params.clone())
                .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid stats input: {e}"),
                })?;
            if input.history_items.is_empty() {
                input.history_items = load_history_items_for_stats(conn)?;
            }
            let result = ptilo_domain::compute_stats_overview(&input);
            envelope(
                serde_json::to_value(result).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?,
            )
        }

        // ── Local Sync Config, ZIP Backup & Widget Boards (GAP-SYNC-002 / GAP-SYNC-004) ──
        "sync.status" => {
            let mut config = load_sync_config(conn)?;
            let pending =
                sync_pending::count_pending_sync_changes_with_dict(conn, dict).unwrap_or(0);
            if let Some(object) = config.as_object_mut() {
                object.insert("pendingChanges".into(), json!(pending));
            }
            envelope(config)
        }
        "sync.config.save" => {
            let mut cfg = load_sync_config(conn)?;
            let mut secrets = load_sync_secrets(conn)?;
            if let (Some(dst), Some(src)) = (cfg.as_object_mut(), params.as_object()) {
                for (k, v) in src {
                    if k == "webDavPassword" {
                        if let Some(pw) = v.as_str().filter(|s| !s.is_empty()) {
                            secrets.webdav_password = pw.to_string();
                            dst.insert("hasWebDavPassword".into(), json!(true));
                        }
                    } else if k == "githubToken" {
                        if let Some(tok) = v.as_str().filter(|s| !s.is_empty()) {
                            secrets.github_token = tok.to_string();
                            dst.insert("hasGithubToken".into(), json!(true));
                        }
                    } else if k == "intervalMinutes" {
                        let clamped = v.as_i64().unwrap_or(60).clamp(15, 360);
                        dst.insert(k.clone(), json!(clamped));
                    } else {
                        dst.insert(k.clone(), v.clone());
                        if matches!(
                            k.as_str(),
                            "syncIncludeSettings"
                                | "syncIncludeSearchPresets"
                                | "syncIncludeHistory"
                                | "syncIncludeWatchLater"
                                | "syncIncludeMutes"
                                | "syncIncludeCollections"
                                | "syncIncludeTagDictionary"
                                | "syncIncludeEmojiReactions"
                        ) && let Some(b) = v.as_bool()
                        {
                            let kv_key = format!("cloudSync.{k}");
                            let _ = conn.execute(
                                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                                params![kv_key, b.to_string(), now_ms],
                            );
                        }
                    }
                }
            }
            let boards_raw = load_widget_boards_json(conn)?;
            if let Some(dst) = cfg.as_object_mut() {
                dst.insert(
                    "widgetBoardCount".into(),
                    json!(count_widget_boards(&boards_raw)),
                );
            }
            save_sync_config_and_secrets(conn, &cfg, &secrets, now_ms)?;
            envelope(cfg)
        }
        "sync.export_zip" => {
            let cfg = load_sync_config(conn)?;
            let flags =
                crate::sync_backup_domains::SyncIncludeFlags::from_config_and_params(&cfg, params);
            let dest = params
                .get("destPath")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
                .map(PathBuf::from)
                .unwrap_or_else(|| std::env::temp_dir().join(format!("ptilo-backup-{now_ms}.zip")));
            let boards = load_widget_boards_json(conn)?;
            let summary = crate::sync_backup_domains::export_backup_zip_with_dict(
                conn, dict, &dest, flags, &boards,
            )?;
            envelope(summary)
        }
        "sync.import_zip" => {
            let src = PathBuf::from(req_str(params, "sourcePath")?);
            let include_account = params
                .get("includeAccount")
                .or_else(|| params.get("restoreAccount"))
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let summary = crate::sync_backup_domains::import_backup_zip_transactional_with_dict(
                conn,
                dict,
                &src,
                include_account,
                now_ms,
            )?;
            envelope(summary)
        }
        "sync.widget_boards.export" => {
            let boards = load_widget_boards_json(conn)?;
            let dest = params.get("destPath").and_then(Value::as_str).unwrap_or("");
            if !dest.is_empty() {
                std::fs::write(dest, &boards).map_err(io_err)?;
            }
            envelope(json!({
                "json": boards,
                "path": dest,
                "widgetBoardCount": count_widget_boards(&boards),
            }))
        }
        "sync.widget_boards.import" => {
            let raw = if let Some(inline) = params.get("json").and_then(Value::as_str) {
                inline.to_string()
            } else if let Some(path) = params.get("sourcePath").and_then(Value::as_str) {
                std::fs::read_to_string(path).map_err(io_err)?
            } else {
                "{}".to_string()
            };
            let canonical_raw = serde_json::from_str::<Value>(&raw)
                .ok()
                .map(|val| crate::settings_compat::sanitize_widget_boards_value(&val))
                .and_then(|san| serde_json::to_string(&san).ok())
                .unwrap_or(raw);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                params![canonical_raw, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({
                "message": "已恢复小组件面板布局",
                "widgetBoardCount": count_widget_boards(&canonical_raw),
            }))
        }
        "sync.backups.list" => {
            let items = list_pre_sync_backups(conn)?;
            envelope(Value::Array(items))
        }
        "sync.backups.restore" => {
            let backup_id = params.get("id").and_then(Value::as_str);
            let restored = restore_pre_sync_backup(conn, backup_id, now_ms)?;
            envelope(restored)
        }

        // ── Muted Users & Works ──
        "mute.user.add" => {
            let uid = req_i64(params, "userId")?;
            let uname = params.get("userName").and_then(Value::as_str).unwrap_or("");
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_muted_users (userId, userName, createdAt) VALUES (?1, ?2, ?3);",
                params![uid, uname, now_ms],
            )
            .map_err(sql_err)?;
            json!({ "ok": true })
        }
        "mute.user.remove" => {
            let uid = req_i64(params, "userId")?;
            conn.execute(
                "DELETE FROM ptilo_muted_users WHERE userId = ?1;",
                params![uid],
            )
            .map_err(sql_err)?;
            json!({ "ok": true })
        }
        "mute.work.add" => {
            let wid = req_i64(params, "workId")?;
            let wtype = params
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            let title = params.get("title").and_then(Value::as_str).unwrap_or("");
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_muted_works (workId, workType, title, createdAt) VALUES (?1, ?2, ?3, ?4);",
                params![wid, wtype, title, now_ms],
            )
            .map_err(sql_err)?;
            json!({ "ok": true })
        }
        "mute.work.remove" => {
            let wid = req_i64(params, "workId")?;
            let wtype = params
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            conn.execute(
                "DELETE FROM ptilo_muted_works WHERE workId = ?1 AND workType = ?2;",
                params![wid, wtype],
            )
            .map_err(sql_err)?;
            json!({ "ok": true })
        }

        // ── Unified Download Tasks & Default Directory (.freya/projects/ptilo/downloads) ──
        "download.default_dir" => {
            let freya_default = crate::booru_download_and_diag::freya_default_downloads_dir();
            let resolved =
                crate::booru_download_and_diag::resolve_default_downloads_root(Some(conn));
            let custom: String = conn
                .query_row(
                    "SELECT value FROM ptilo_settings_kv WHERE key = 'download.desktopDownloadDir';",
                    [],
                    |r| r.get(0),
                )
                .optional()
                .ok()
                .flatten()
                .unwrap_or_default();
            envelope(json!({
                "path": resolved.to_string_lossy(),
                "freyaDefaultDir": freya_default.to_string_lossy(),
                "customDir": custom,
            }))
        }
        "tasks.list" => {
            let items = crate::booru_download_and_diag::list_unified_tasks_for_bridge(conn)?;
            envelope(Value::Array(items))
        }
        "tasks.cancel" => {
            let key = params
                .get("taskId")
                .or_else(|| params.get("canonicalKey"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let cancelled = if key.is_empty() {
                false
            } else {
                crate::booru_download_and_diag::cancel_task_by_key(conn, key, now_ms)?
            };
            envelope(json!({ "taskId": key, "cancelled": cancelled }))
        }
        "tasks.pause" => {
            let key = params
                .get("taskId")
                .or_else(|| params.get("canonicalKey"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let paused = if key.is_empty() {
                false
            } else {
                crate::booru_download_and_diag::pause_task_by_key(conn, key, now_ms)?
            };
            envelope(json!({ "taskId": key, "paused": paused }))
        }
        "tasks.resume" => {
            let key = params
                .get("taskId")
                .or_else(|| params.get("canonicalKey"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let resumed = if key.is_empty() {
                false
            } else {
                crate::booru_download_and_diag::resume_task_by_key(conn, key, now_ms)?
            };
            envelope(json!({ "taskId": key, "resumed": resumed }))
        }
        "tasks.retry" => {
            let key = params
                .get("taskId")
                .or_else(|| params.get("canonicalKey"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let retried = if key.is_empty() {
                false
            } else {
                crate::booru_download_and_diag::retry_task_by_key(conn, key, now_ms)?
            };
            envelope(json!({ "taskId": key, "retried": retried }))
        }
        "tasks.retry_all" => {
            let retried = crate::booru_download_and_diag::retry_all_failed_tasks(conn, now_ms)?;
            envelope(json!({ "retriedCount": retried }))
        }
        "tasks.delete" => {
            let key = params
                .get("taskId")
                .or_else(|| params.get("canonicalKey"))
                .and_then(Value::as_str)
                .unwrap_or("");
            let deleted = if key.is_empty() {
                false
            } else {
                crate::booru_download_and_diag::delete_task_by_key(conn, key)?
            };
            envelope(json!({ "taskId": key, "deleted": deleted }))
        }
        "tasks.clear_completed" => {
            let removed = crate::booru_download_and_diag::clear_completed_tasks(conn)?;
            envelope(json!({ "removedCount": removed }))
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn load_non_sensitive_settings_with_ts(
    conn: &Connection,
) -> Result<BTreeMap<String, (String, i64)>, PtiloError> {
    let mut stmt = conn
        .prepare("SELECT key, value, updatedAt FROM ptilo_settings_kv ORDER BY key ASC;")
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, i64>(2)?,
            ))
        })
        .map_err(sql_err)?;
    let mut map = BTreeMap::new();
    for row in rows {
        let (k, v, ts) = row.map_err(sql_err)?;
        if !k.starts_with("__") && !k.starts_with("cloudSync.") && !is_sensitive_key(&k) {
            map.insert(k, (v, ts));
        }
    }
    Ok(map)
}

fn load_widget_boards_with_ts(conn: &Connection) -> Result<(String, i64), PtiloError> {
    let row: Option<(String, i64)> = conn
        .query_row(
            "SELECT value, updatedAt FROM ptilo_settings_kv WHERE key = '__widget_boards__';",
            [],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(row.unwrap_or_else(|| (r#"{"widgetBoards":{}}"#.to_string(), 0)))
}

fn load_widget_boards_json(conn: &Connection) -> Result<String, PtiloError> {
    Ok(load_widget_boards_with_ts(conn)?.0)
}

pub fn load_sync_secrets(
    conn: &Connection,
) -> Result<crate::cloud_and_oauth::SyncSecrets, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__sync_secrets__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(s) = raw
        && let Ok(v) = serde_json::from_str::<Value>(&s)
    {
        return Ok(crate::cloud_and_oauth::SyncSecrets {
            webdav_password: v
                .get("webDavPassword")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
            github_token: v
                .get("githubToken")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
        });
    }
    Ok(Default::default())
}

pub fn save_sync_config_and_secrets(
    conn: &Connection,
    cfg: &Value,
    secrets: &crate::cloud_and_oauth::SyncSecrets,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let encoded = serde_json::to_string(cfg).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__sync_config__', ?1, ?2);",
        params![encoded, now_ms],
    )
    .map_err(sql_err)?;
    let sec_encoded = serde_json::to_string(&json!({
        "webDavPassword": secrets.webdav_password,
        "githubToken": secrets.github_token,
    }))
    .map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__sync_secrets__', ?1, ?2);",
        params![sec_encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

pub fn count_widget_boards(boards_raw: &str) -> usize {
    let Ok(val) = serde_json::from_str::<Value>(boards_raw) else {
        return 0;
    };
    if let Some(inner) = val.get("widgetBoards").and_then(Value::as_object) {
        return inner.len();
    }
    if let Some(obj) = val.as_object() {
        return obj.len();
    }
    0
}

pub fn load_sync_config(conn: &Connection) -> Result<Value, PtiloError> {
    let boards_raw = load_widget_boards_json(conn)?;
    let board_count = count_widget_boards(&boards_raw);
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__sync_config__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(s) = raw
        && let Ok(mut v) = serde_json::from_str::<Value>(&s)
    {
        if let Some(obj) = v.as_object_mut() {
            let clamped = obj
                .get("intervalMinutes")
                .and_then(Value::as_i64)
                .unwrap_or(60)
                .clamp(15, 360);
            obj.insert("intervalMinutes".into(), json!(clamped));
            obj.insert("widgetBoardCount".into(), json!(board_count));
            for (k, def) in [
                ("syncIncludeSettings", true),
                ("syncIncludeSearchPresets", true),
                ("syncIncludeHistory", true),
                ("syncIncludeWatchLater", true),
                ("syncIncludeMutes", true),
                ("syncIncludeCollections", true),
                ("syncIncludeTagDictionary", true),
                ("syncIncludeEmojiReactions", true),
            ] {
                obj.entry(k.to_string()).or_insert_with(|| json!(def));
            }
        }
        return Ok(v);
    }
    Ok(json!({
        "provider": "NONE",
        "webDavUrl": "",
        "webDavRemotePath": "/Ptilo/ptilo-sync.json",
        "webDavUsername": "",
        "hasWebDavPassword": false,
        "githubRepo": "",
        "githubBranch": "main",
        "githubFilePath": "ptilo-sync.json",
        "hasGithubToken": false,
        "conflictPolicy": "MERGE_THREE_WAY",
        "autoEnabled": false,
        "intervalMinutes": 60,
        "includeDownloadsInZip": false,
        "includeAccount": false,
        "includeWidgetLayouts": true,
        "syncIncludeSettings": true,
        "syncIncludeSearchPresets": true,
        "syncIncludeHistory": true,
        "syncIncludeWatchLater": true,
        "syncIncludeMutes": true,
        "syncIncludeCollections": true,
        "syncIncludeTagDictionary": true,
        "syncIncludeEmojiReactions": true,
        "lastTimestamp": 0,
        "lastSummary": "",
        "widgetBoardCount": board_count,
    }))
}

fn default_setting_value(key: &str) -> Option<&'static str> {
    match key {
        "navigation.dockTabOrder" => {
            Some(r#"["discover","recommend","following","ranking","search","library","me"]"#)
        }
        "navigation.dockHiddenTabs" => Some("[]"),
        "network.directConnect" => Some("true"),
        "network.useSecureDns" => Some("true"),
        "network.imageHostMode" => Some("PIXIV"),
        _ => crate::settings_detail_media::default_detail_media_value(key),
    }
}

fn is_sensitive_key(key: &str) -> bool {
    let lower = key.to_ascii_lowercase();
    lower.contains("token")
        || lower.contains("password")
        || lower.contains("secret")
        || lower.contains("cookie")
}

fn req_str<'a>(params: &'a Value, key: &str) -> Result<&'a str, PtiloError> {
    params
        .get(key)
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing required string parameter: {key}"),
        })
}

fn req_i64(params: &Value, key: &str) -> Result<i64, PtiloError> {
    params
        .get(key)
        .and_then(Value::as_i64)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing required integer parameter: {key}"),
        })
}

fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn io_err(err: std::io::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

pub(crate) fn ensure_history_meta_columns(conn: &Connection) {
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

fn load_history_items_for_stats(
    conn: &Connection,
) -> Result<Vec<ptilo_domain::LibraryItemInput>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT workId, workType, title, authorId, authorName, tagsJson, sourceId, visitedAt \
             FROM ptilo_browse_history ORDER BY visitedAt DESC LIMIT 500;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            let work_id: i64 = r.get(0)?;
            let work_type: String = r.get(1)?;
            let title: String = r.get(2)?;
            let author_id: i64 = r.get(3)?;
            let author_name: String = r.get(4)?;
            let tags_raw: String = r.get(5)?;
            let source_id: String = r.get(6)?;
            let visited_at: i64 = r.get(7)?;
            let tags: Vec<String> = serde_json::from_str(&tags_raw).unwrap_or_default();
            Ok(ptilo_domain::LibraryItemInput {
                id: work_id.to_string(),
                numeric_id: work_id,
                title,
                author_id: author_id.to_string(),
                author_name,
                work_type,
                tags,
                bookmarks: 0,
                is_r18: false,
                is_ai: false,
                is_bookmarked: false,
                added_at: visited_at,
                batch_id: String::new(),
                source_id: if source_id.is_empty() {
                    "pixiv".to_string()
                } else {
                    source_id
                },
            })
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for row in rows {
        items.push(row.map_err(sql_err)?);
    }
    Ok(items)
}

#[cfg(test)]
mod tests;
