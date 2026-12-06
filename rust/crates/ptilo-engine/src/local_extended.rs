use std::collections::BTreeMap;
use std::io::{Read, Write};
use std::path::PathBuf;

use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use ptilo_contracts::PtiloError;
use ptilo_network::build_pkce_login_request;
use rand::RngCore;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};
use sha2::{Digest, Sha256};
use zip::write::SimpleFileOptions;
use zip::{ZipArchive, ZipWriter};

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
CREATE TABLE IF NOT EXISTS ptilo_browse_history (
    workId INTEGER NOT NULL,
    workType TEXT NOT NULL DEFAULT 'illust',
    title TEXT NOT NULL DEFAULT '',
    authorId INTEGER NOT NULL DEFAULT 0,
    authorName TEXT NOT NULL DEFAULT '',
    coverUrl TEXT NOT NULL DEFAULT '',
    pageCount INTEGER NOT NULL DEFAULT 1,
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

pub fn save_account(
    conn: &Connection,
    user_id: u64,
    user_name: &str,
    user_account: &str,
    access_token: &str,
    refresh_token: &str,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute("UPDATE ptilo_accounts SET isActive = 0;", [])
        .map_err(sql_err)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_accounts \
         (userId, userName, userAccount, avatarUrl, accessToken, refreshToken, isActive, isPremium, source, updatedAt) \
         VALUES (?1, ?2, ?3, '', ?4, ?5, 1, 0, 'pixiv', ?6);",
        params![
            user_id as i64,
            user_name,
            user_account,
            access_token,
            refresh_token,
            now_ms
        ],
    )
    .map_err(sql_err)?;
    Ok(())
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
        "UPDATE ptilo_accounts SET isActive = 1 WHERE userId = ?1;",
        params![user_id as i64],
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
            conn.execute("DELETE FROM ptilo_accounts WHERE userId = ?1;", params![uid])
                .map_err(sql_err)?;
            envelope(json!({ "userId": uid, "removed": true }))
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

        // ── Settings KV & Shaft-compatible Export/Import ──
        "settings.get" => {
            let key = req_str(params, "key")?;
            let val: Option<String> = conn
                .query_row(
                    "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
                    params![key],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
            envelope(json!({ "key": key, "value": val }))
        }
        "settings.set" => {
            let key = req_str(params, "key")?;
            let val = params.get("value").and_then(Value::as_str).unwrap_or("");
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                params![key, val, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "key": key, "value": val }))
        }
        "settings.export" => {
            let map = load_non_sensitive_settings(conn)?;
            let serialized = serde_json::to_string_pretty(&map)
                .map_err(|e| PtiloError::Internal { message: e.to_string() })?;
            envelope(json!({ "json": serialized, "count": map.len() }))
        }
        "settings.import" => {
            let raw = req_str(params, "json")?;
            let parsed: BTreeMap<String, Value> = serde_json::from_str(raw).map_err(|e| {
                PtiloError::InvalidArgument {
                    message: format!("invalid settings json: {e}"),
                }
            })?;
            let mut imported = 0usize;
            let mut stripped = 0usize;
            for (k, v) in parsed {
                if is_sensitive_key(&k) {
                    stripped += 1;
                    continue;
                }
                let val_str = match v {
                    Value::String(s) => s,
                    other => other.to_string(),
                };
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                    params![k, val_str, now_ms],
                )
                .map_err(sql_err)?;
                imported += 1;
            }
            envelope(json!({
                "importedCount": imported,
                "strippedSensitiveCount": stripped,
                "restoredAccounts": 0,
            }))
        }

        // ── Browse History ──
        "history.list" => {
            let limit = params.get("limit").and_then(Value::as_i64).unwrap_or(60).clamp(1, 500);
            let mut stmt = conn
                .prepare(
                    "SELECT workId, workType, title, authorId, authorName, coverUrl, pageCount, visitedAt \
                     FROM ptilo_browse_history ORDER BY visitedAt DESC LIMIT ?1;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![limit], |r| {
                    Ok(json!({
                        "workId": r.get::<_, i64>(0)?,
                        "workType": r.get::<_, String>(1)?,
                        "title": r.get::<_, String>(2)?,
                        "authorId": r.get::<_, i64>(3)?,
                        "authorName": r.get::<_, String>(4)?,
                        "coverUrl": r.get::<_, String>(5)?,
                        "pageCount": r.get::<_, i64>(6)?,
                        "visitedAt": r.get::<_, i64>(7)?,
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
            let work_id = req_i64(params, "workId")?;
            let work_type = params.get("workType").and_then(Value::as_str).unwrap_or("illust");
            let title = params.get("title").and_then(Value::as_str).unwrap_or("");
            let author_id = params.get("authorId").and_then(Value::as_i64).unwrap_or(0);
            let author_name = params.get("authorName").and_then(Value::as_str).unwrap_or("");
            let cover_url = params.get("coverUrl").and_then(Value::as_str).unwrap_or("");
            let page_count = params.get("pageCount").and_then(Value::as_i64).unwrap_or(1);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_browse_history \
                 (workId, workType, title, authorId, authorName, coverUrl, pageCount, visitedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8);",
                params![work_id, work_type, title, author_id, author_name, cover_url, page_count, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "workId": work_id, "recorded": true }))
        }
        "history.clear" => {
            conn.execute("DELETE FROM ptilo_browse_history;", [])
                .map_err(sql_err)?;
            envelope(json!({ "cleared": true }))
        }

        // ── Local Sync Config, ZIP Backup & Widget Boards ──
        "sync.status" => envelope(load_sync_config(conn)?),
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
                    } else {
                        dst.insert(k.clone(), v.clone());
                    }
                }
            }
            save_sync_config_and_secrets(conn, &cfg, &secrets, now_ms)?;
            envelope(cfg)
        }
        "sync.export_zip" => {
            let dest = params
                .get("destPath")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
                .map(PathBuf::from)
                .unwrap_or_else(|| std::env::temp_dir().join(format!("ptilo-backup-{now_ms}.zip")));
            let settings = load_non_sensitive_settings(conn)?;
            let settings_bytes = serde_json::to_vec_pretty(&settings)
                .map_err(|e| PtiloError::Internal { message: e.to_string() })?;
            let boards = load_widget_boards_json(conn)?;
            if let Some(parent) = dest.parent() {
                let _ = std::fs::create_dir_all(parent);
            }
            let file = std::fs::File::create(&dest).map_err(io_err)?;
            let mut writer = ZipWriter::new(file);
            let opts = SimpleFileOptions::default();
            writer.start_file("settings.json", opts).map_err(zip_err)?;
            writer.write_all(&settings_bytes).map_err(io_err)?;
            writer.start_file("widget_boards.json", opts).map_err(zip_err)?;
            writer.write_all(boards.as_bytes()).map_err(io_err)?;
            writer.finish().map_err(zip_err)?;
            let size = std::fs::metadata(&dest).map(|m| m.len()).unwrap_or(0);
            envelope(json!({
                "path": dest.to_string_lossy(),
                "sizeBytes": size,
                "widgetBoardCount": 1,
            }))
        }
        "sync.import_zip" => {
            let src = req_str(params, "sourcePath")?;
            let file = std::fs::File::open(src).map_err(io_err)?;
            let mut archive = ZipArchive::new(file).map_err(zip_err)?;
            if let Ok(mut entry) = archive.by_name("settings.json") {
                let mut buf = String::new();
                entry.read_to_string(&mut buf).map_err(io_err)?;
                if let Ok(parsed) = serde_json::from_str::<BTreeMap<String, Value>>(&buf) {
                    for (k, v) in parsed {
                        if is_sensitive_key(&k) {
                            continue;
                        }
                        let val_str = v.as_str().map(ToOwned::to_owned).unwrap_or_else(|| v.to_string());
                        let _ = conn.execute(
                            "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                            params![k, val_str, now_ms],
                        );
                    }
                }
            }
            if let Ok(mut entry) = archive.by_name("widget_boards.json") {
                let mut buf = String::new();
                entry.read_to_string(&mut buf).map_err(io_err)?;
                let _ = conn.execute(
                    "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                    params![buf, now_ms],
                );
            }
            envelope(json!({
                "message": "已通过单 Rust 引擎从 ZIP 恢复设置与小组件布局",
                "widgetBoardCount": 1,
            }))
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
                "widgetBoardCount": 1,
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
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                params![raw, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({
                "message": "已恢复小组件面板布局",
                "widgetBoardCount": 1,
            }))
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
            conn.execute("DELETE FROM ptilo_muted_users WHERE userId = ?1;", params![uid])
                .map_err(sql_err)?;
            json!({ "ok": true })
        }
        "mute.work.add" => {
            let wid = req_i64(params, "workId")?;
            let wtype = params.get("workType").and_then(Value::as_str).unwrap_or("illust");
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
            let wtype = params.get("workType").and_then(Value::as_str).unwrap_or("illust");
            conn.execute(
                "DELETE FROM ptilo_muted_works WHERE workId = ?1 AND workType = ?2;",
                params![wid, wtype],
            )
            .map_err(sql_err)?;
            json!({ "ok": true })
        }

        // ── Tasks ──
        "tasks.list" => envelope(Value::Array(Vec::new())),
        "tasks.cancel" => envelope(json!({
            "taskId": params.get("taskId").and_then(Value::as_str).unwrap_or(""),
            "cancelled": true,
        })),
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn load_non_sensitive_settings(conn: &Connection) -> Result<BTreeMap<String, String>, PtiloError> {
    let mut stmt = conn
        .prepare("SELECT key, value FROM ptilo_settings_kv ORDER BY key ASC;")
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))
        .map_err(sql_err)?;
    let mut map = BTreeMap::new();
    for row in rows {
        let (k, v) = row.map_err(sql_err)?;
        if !k.starts_with("__") && !is_sensitive_key(&k) {
            map.insert(k, v);
        }
    }
    Ok(map)
}

fn load_widget_boards_json(conn: &Connection) -> Result<String, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__widget_boards__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(raw.unwrap_or_else(|| r#"{"widgetBoards":{}}"#.to_string()))
}

pub fn load_sync_secrets(conn: &Connection) -> Result<crate::cloud_and_oauth::SyncSecrets, PtiloError> {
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
            webdav_password: v.get("webDavPassword").and_then(Value::as_str).unwrap_or("").to_string(),
            github_token: v.get("githubToken").and_then(Value::as_str).unwrap_or("").to_string(),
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
    let encoded = serde_json::to_string(cfg)
        .map_err(|e| PtiloError::Internal { message: e.to_string() })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__sync_config__', ?1, ?2);",
        params![encoded, now_ms],
    )
    .map_err(sql_err)?;
    let sec_encoded = serde_json::to_string(&json!({
        "webDavPassword": secrets.webdav_password,
        "githubToken": secrets.github_token,
    }))
    .map_err(|e| PtiloError::Internal { message: e.to_string() })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__sync_secrets__', ?1, ?2);",
        params![sec_encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

pub fn build_cloud_sync_snapshot_json(conn: &Connection, now_ms: i64) -> Result<String, PtiloError> {
    let settings = load_non_sensitive_settings(conn)?;
    let boards_raw = load_widget_boards_json(conn)?;
    let boards: Value = serde_json::from_str(&boards_raw).unwrap_or_else(|_| json!({}));
    serde_json::to_string_pretty(&json!({
        "version": 1,
        "timestamp": now_ms,
        "settings": settings,
        "widgetBoards": boards,
    }))
    .map_err(|e| PtiloError::Internal { message: e.to_string() })
}

pub fn load_sync_config(conn: &Connection) -> Result<Value, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__sync_config__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(s) = raw
        && let Ok(v) = serde_json::from_str::<Value>(&s)
    {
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
        "lastTimestamp": 0,
        "lastSummary": "",
        "widgetBoardCount": 1,
    }))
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

fn zip_err(err: zip::result::ZipError) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
