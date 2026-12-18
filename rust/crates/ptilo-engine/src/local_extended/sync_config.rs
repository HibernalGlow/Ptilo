use super::*;

fn flags(cfg: &mut Value, secrets: &crate::cloud_and_oauth::SyncSecrets) {
    if let Some(obj) = cfg.as_object_mut() {
        obj.remove("webDavPassword");
        obj.remove("githubToken");
        obj.insert(
            "hasWebDavPassword".into(),
            json!(!secrets.webdav_password.is_empty()),
        );
        obj.insert(
            "hasGithubToken".into(),
            json!(!secrets.github_token.is_empty()),
        );
    }
}

pub(super) fn save(conn: &Connection, params: &Value, now_ms: i64) -> Result<Value, PtiloError> {
    let tx = conn.unchecked_transaction().map_err(sql_err)?;
    let mut cfg = load_sync_config(conn)?;
    let mut secrets = load_sync_secrets(conn)?;
    let old = cfg.clone();
    if let (Some(dst), Some(src)) = (cfg.as_object_mut(), params.as_object()) {
        for (k, v) in src {
            if matches!(k.as_str(), "hasWebDavPassword" | "hasGithubToken") {
                continue;
            }
            if k == "webDavPassword" {
                if let Some(pw) = v.as_str().filter(|s| !s.is_empty()) {
                    secrets.webdav_password = pw.to_string();
                    dst.insert("hasWebDavPassword".into(), json!(true));
                }
            } else if k == "githubToken" {
                if let Some(tok) = v.as_str().filter(|s| !s.is_empty()) {
                    secrets.github_token = tok.trim().to_string();
                    dst.insert("githubUseCli".into(), json!(false));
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
    if ["webDavUrl", "webDavUsername"]
        .iter()
        .any(|k| old[*k] != cfg[*k])
        && !secrets.webdav_password.is_empty()
        && params["webDavPassword"].as_str().unwrap_or("").is_empty()
    {
        return Err(PtiloError::InvalidArgument {
            message: "WebDAV target changed. Enter the password for this account.".into(),
        });
    }
    if params["githubUseVault"] == true {
        secrets.github_token.clear();
        cfg["githubUseCli"] = json!(false);
    }
    if params["githubToken"]
        .as_str()
        .is_some_and(|s| !s.is_empty())
    {
        cfg["githubUseVault"] = json!(false);
    }
    flags(&mut cfg, &secrets);
    let boards_raw = load_widget_boards_json(conn)?;
    if let Some(dst) = cfg.as_object_mut() {
        dst.insert(
            "widgetBoardCount".into(),
            json!(count_widget_boards(&boards_raw)),
        );
    }
    save_sync_config_and_secrets(conn, &cfg, &secrets, now_ms)?;
    tx.commit().map_err(sql_err)?;
    Ok(cfg)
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
        flags(&mut v, &load_sync_secrets(conn)?);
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
