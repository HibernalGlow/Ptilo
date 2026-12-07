use base64::Engine;
use base64::engine::general_purpose::STANDARD as BASE64_STD;
use chrono::Utc;
use md5::{Digest, Md5};
use pixiv_client::Config;
use ptilo_contracts::PtiloError;
use reqwest::Client;
use serde::Deserialize;
use serde_json::{Value, json};
use url::Url;

#[derive(Debug, Clone)]
pub struct PkceTokenExchangeResult {
    pub user_id: u64,
    pub user_name: String,
    pub user_account: String,
    pub avatar_url: String,
    pub access_token: String,
    pub refresh_token: String,
    pub is_premium: bool,
    pub expires_in: i64,
}

#[derive(Debug, Clone, Default)]
pub struct SyncSecrets {
    pub webdav_password: String,
    pub github_token: String,
}

/// Extracts the OAuth `code` from either a raw code string or a Pixiv callback URL
/// (`pixiv://account/login?code=...&via=login`).
pub fn extract_pkce_code(code_or_callback_url: &str) -> Result<String, PtiloError> {
    let trimmed = code_or_callback_url.trim();
    if trimmed.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "codeOrCallbackUrl is empty".into(),
        });
    }
    if let Ok(parsed) = Url::parse(trimmed) {
        if let Some((_, code)) = parsed.query_pairs().find(|(k, _)| k == "code") {
            let clean = code.trim().to_string();
            if !clean.is_empty() {
                return Ok(clean);
            }
        }
    }
    Ok(trimmed.to_string())
}

/// Sends the raw PKCE token exchange HTTP POST request so callers can inspect TLS/ECH errors.
pub(crate) async fn send_pkce_token_post(
    client: &Client,
    cfg: &Config,
    auth_base: &str,
    code: &str,
    verifier: &str,
) -> Result<reqwest::Response, reqwest::Error> {
    let now = Utc::now().format("%Y-%m-%dT%H:%M:%S%z").to_string();
    let hash = {
        let mut h = Md5::new();
        h.update(format!("{}{}", now, cfg.hash_secret));
        hex::encode(h.finalize())
    };
    let base = auth_base.trim_end_matches('/');
    client
        .post(format!("{base}/auth/token"))
        .header("x-client-time", &now)
        .header("x-client-hash", &hash)
        .header("Referer", "https://app-api.pixiv.net/")
        .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
        .form(&[
            ("client_id", cfg.client_id),
            ("client_secret", cfg.client_secret),
            ("grant_type", "authorization_code"),
            ("code", code),
            ("code_verifier", verifier),
            ("redirect_uri", "https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback"),
            ("include_policy", "true"),
        ])
        .send()
        .await
}

/// Parses a Pixiv PKCE authorization code HTTP response into `PkceTokenExchangeResult`.
pub(crate) async fn parse_pkce_token_response(
    resp: reqwest::Response,
) -> Result<PkceTokenExchangeResult, PtiloError> {

    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("PKCE token exchange rejected with HTTP {}", resp.status()),
        });
    }

    #[derive(Deserialize)]
    struct TokenResp {
        access_token: String,
        refresh_token: String,
        #[serde(default)]
        expires_in: Option<i64>,
        user: TokenUser,
    }
    #[derive(Deserialize)]
    struct TokenProfileImages {
        #[serde(default)]
        px_170x170: Option<String>,
        #[serde(default)]
        px_50x50: Option<String>,
        #[serde(default)]
        px_16x16: Option<String>,
    }
    #[derive(Deserialize)]
    struct TokenUser {
        id: serde_json::Value,
        #[serde(default)]
        name: String,
        #[serde(default)]
        account: String,
        #[serde(default)]
        is_premium: bool,
        #[serde(default)]
        profile_image_urls: Option<TokenProfileImages>,
    }

    let parsed: TokenResp = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("failed to parse PKCE token response: {e}"),
    })?;

    let user_id = parsed.user.id.as_u64()
        .or_else(|| parsed.user.id.as_str()?.parse().ok())
        .filter(|id| *id > 0)
        .ok_or_else(|| PtiloError::Internal { message: "missing Pixiv account ID in OAuth response".into() })?;
    if parsed.access_token.trim().is_empty() || parsed.refresh_token.trim().is_empty() {
        return Err(PtiloError::Internal { message: "incomplete Pixiv OAuth credentials".into() });
    }

    let avatar_url = parsed
        .user
        .profile_image_urls
        .and_then(|imgs| imgs.px_170x170.or(imgs.px_50x50).or(imgs.px_16x16))
        .unwrap_or_default();
    let expires_in = parsed.expires_in.unwrap_or(3600).max(60);

    Ok(PkceTokenExchangeResult {
        user_id,
        user_name: parsed.user.name,
        user_account: parsed.user.account,
        avatar_url,
        access_token: parsed.access_token,
        refresh_token: parsed.refresh_token,
        is_premium: parsed.user.is_premium,
        expires_in,
    })
}

/// Tests remote WebDAV or GitHub sync connectivity natively in Rust.
pub async fn test_cloud_sync(cfg: &Value, secrets: &SyncSecrets) -> Result<(bool, String), PtiloError> {
    let provider = cfg.get("provider").and_then(Value::as_str).unwrap_or("NONE");
    let client = Client::new();
    match provider {
        "WEBDAV" => {
            let base = cfg.get("webDavUrl").and_then(Value::as_str).unwrap_or("").trim();
            if base.is_empty() {
                return Ok((false, "请先填写 WebDAV 服务器地址".into()));
            }
            let user = cfg.get("webDavUsername").and_then(Value::as_str).unwrap_or("");
            let resp = client
                .request(reqwest::Method::OPTIONS, base)
                .basic_auth(user, Some(&secrets.webdav_password))
                .send()
                .await;
            match resp {
                Ok(r) if r.status().is_success() || r.status().as_u16() == 207 => {
                    Ok((true, format!("WebDAV 连接测试通过（HTTP {}）", r.status().as_u16())))
                }
                Ok(r) => Ok((false, format!("WebDAV 返回 HTTP {}", r.status().as_u16()))),
                Err(e) => Ok((false, format!("WebDAV 连接失败: {e}"))),
            }
        }
        "GITHUB" => {
            let repo = cfg.get("githubRepo").and_then(Value::as_str).unwrap_or("").trim();
            if repo.is_empty() || secrets.github_token.is_empty() {
                return Ok((false, "请先配置 GitHub 仓库与 Token".into()));
            }
            let resp = client
                .get(format!("https://api.github.com/repos/{repo}"))
                .bearer_auth(&secrets.github_token)
                .header("User-Agent", "Venire-Ptilo-Rust")
                .send()
                .await;
            match resp {
                Ok(r) if r.status().is_success() => Ok((true, format!("GitHub 仓库连接通过（{repo}）"))),
                Ok(r) => Ok((false, format!("GitHub 返回 HTTP {}", r.status().as_u16()))),
                Err(e) => Ok((false, format!("GitHub 连接失败: {e}"))),
            }
        }
        _ => Ok((false, "尚未启用云同步服务".into())),
    }
}

async fn ensure_webdav_parent_dirs(
    client: &Client,
    base: &str,
    remote: &str,
    user: &str,
    pass: &str,
) {
    let mut segments: Vec<&str> = remote
        .trim_matches('/')
        .split('/')
        .filter(|s| !s.is_empty())
        .collect();
    if segments.len() <= 1 {
        return;
    }
    segments.pop();
    let mut cur = base.trim_end_matches('/').to_string();
    let mkcol = reqwest::Method::from_bytes(b"MKCOL").unwrap_or(reqwest::Method::PUT);
    for seg in segments {
        cur.push('/');
        cur.push_str(seg);
        let _ = client
            .request(mkcol.clone(), format!("{cur}/"))
            .basic_auth(user, Some(pass))
            .send()
            .await;
    }
}

async fn webdav_entry_exists(
    client: &Client,
    target: &str,
    user: &str,
    pass: &str,
) -> bool {
    let Ok(propfind) = reqwest::Method::from_bytes(b"PROPFIND") else {
        return true;
    };
    match client
        .request(propfind, target)
        .basic_auth(user, Some(pass))
        .header("Depth", "0")
        .send()
        .await
    {
        Ok(r) => r.status().as_u16() == 207,
        Err(_) => false,
    }
}

/// Pushes current settings & widget boards snapshot to WebDAV or GitHub natively in Rust.
pub async fn push_cloud_sync(
    cfg: &Value,
    secrets: &SyncSecrets,
    payload_json: &str,
) -> Result<(bool, String, String), PtiloError> {
    push_cloud_sync_bytes(cfg, secrets, payload_json.as_bytes(), false).await
}

/// Pushes raw (plain JSON or GZIP) sync payload bytes to WebDAV or GitHub natively in Rust.
pub async fn push_cloud_sync_bytes(
    cfg: &Value,
    secrets: &SyncSecrets,
    payload_bytes: &[u8],
    is_gzip: bool,
) -> Result<(bool, String, String), PtiloError> {
    let provider = cfg.get("provider").and_then(Value::as_str).unwrap_or("NONE");
    let client = Client::new();
    match provider {
        "WEBDAV" => {
            let base = cfg
                .get("webDavUrl")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim_end_matches('/');
            let remote = cfg
                .get("webDavRemotePath")
                .and_then(Value::as_str)
                .unwrap_or("/Ptilo/ptilo-sync.json")
                .trim_start_matches('/');
            if base.is_empty() {
                return Ok((false, "NO_OP".into(), "未配置 WebDAV 服务器地址".into()));
            }
            let target = format!("{base}/{remote}");
            let user = cfg.get("webDavUsername").and_then(Value::as_str).unwrap_or("");
            ensure_webdav_parent_dirs(&client, base, remote, user, &secrets.webdav_password).await;
            let ctype = if is_gzip {
                "application/gzip"
            } else {
                "application/json; charset=utf-8"
            };
            let resp = client
                .put(&target)
                .basic_auth(user, Some(&secrets.webdav_password))
                .header("Content-Type", ctype)
                .body(payload_bytes.to_vec())
                .send()
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("WebDAV 上传失败: {e}"),
                })?;
            if resp.status().is_success() {
                Ok((true, "PUSH".into(), format!("已同步至 WebDAV（{remote}）")))
            } else {
                Ok((false, "ERROR".into(), format!("WebDAV 写入失败: HTTP {}", resp.status().as_u16())))
            }
        }
        "GITHUB" => {
            let repo = cfg.get("githubRepo").and_then(Value::as_str).unwrap_or("").trim();
            let branch = cfg.get("githubBranch").and_then(Value::as_str).unwrap_or("main");
            let file_path = cfg
                .get("githubFilePath")
                .and_then(Value::as_str)
                .unwrap_or("ptilo-sync.json")
                .trim_start_matches('/');
            if repo.is_empty() || secrets.github_token.is_empty() {
                return Ok((false, "NO_OP".into(), "未配置 GitHub 仓库或 Token".into()));
            }
            let api_url = format!("https://api.github.com/repos/{repo}/contents/{file_path}");
            let existing_sha = match client
                .get(format!("{api_url}?ref={branch}"))
                .bearer_auth(&secrets.github_token)
                .header("User-Agent", "Venire-Ptilo-Rust")
                .send()
                .await
            {
                Ok(r) if r.status().is_success() => r
                    .json::<Value>()
                    .await
                    .ok()
                    .and_then(|v| v.get("sha").and_then(Value::as_str).map(ToOwned::to_owned)),
                _ => None,
            };

            let mut body = json!({
                "message": "chore(ptilo): sync settings via Venire Single-Rust",
                "content": BASE64_STD.encode(payload_bytes),
                "branch": branch,
            });
            if let Some(sha) = existing_sha {
                body["sha"] = json!(sha);
            }

            let put_resp = client
                .put(&api_url)
                .bearer_auth(&secrets.github_token)
                .header("User-Agent", "Venire-Ptilo-Rust")
                .json(&body)
                .send()
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("GitHub 同步失败: {e}"),
                })?;
            if put_resp.status().is_success() {
                Ok((true, "PUSH".into(), format!("已推送至 GitHub（{repo}/{file_path}）")))
            } else {
                Ok((false, "ERROR".into(), format!("GitHub 写入失败: HTTP {}", put_resp.status().as_u16())))
            }
        }
        _ => Ok((false, "NO_OP".into(), "尚未启用云同步服务".into())),
    }
}

/// Creates a private GitHub sync repository natively in Rust.
pub async fn create_github_private_repo(
    repo_name: &str,
    github_token: &str,
) -> Result<(String, String), PtiloError> {
    if github_token.trim().is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "缺少 GitHub Token，请先在同步配置中保存 Token".into(),
        });
    }
    let clean_name = repo_name.trim().rsplit('/').next().unwrap_or("ptilo-sync-backup");
    let client = Client::new();
    let resp = client
        .post("https://api.github.com/user/repos")
        .bearer_auth(github_token)
        .header("User-Agent", "Venire-Ptilo-Rust")
        .json(&json!({
            "name": clean_name,
            "private": true,
            "auto_init": true,
            "description": "Ptilo cloud sync backup (Venire Single-Rust)"
        }))
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("创建 GitHub 仓库请求失败: {e}"),
        })?;

    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("创建 GitHub 仓库失败: HTTP {}", resp.status().as_u16()),
        });
    }

    let val: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("解析 GitHub 仓库响应失败: {e}"),
    })?;
    let full_name = val
        .get("full_name")
        .and_then(Value::as_str)
        .unwrap_or(clean_name)
        .to_string();
    Ok((full_name.clone(), format!("已创建私有仓库：{full_name}")))
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SyncConflictPolicy {
    MergeThreeWay,
    PreferLocal,
    PreferRemote,
}

impl SyncConflictPolicy {
    pub fn from_config(cfg: &Value) -> Self {
        match cfg
            .get("conflictPolicy")
            .and_then(Value::as_str)
            .unwrap_or("MERGE_THREE_WAY")
            .to_ascii_uppercase()
            .as_str()
        {
            "PREFER_LOCAL" => Self::PreferLocal,
            "PREFER_REMOTE" => Self::PreferRemote,
            _ => Self::MergeThreeWay,
        }
    }
}

#[derive(Debug, Clone)]
pub struct SyncMergeOutcome {
    pub merged_snapshot: Value,
    pub direction: String,
    pub local_changed: usize,
    pub remote_changed: usize,
    pub conflicts_resolved: usize,
    pub summary: String,
}

/// Pure-Rust three-way merge for Ptilo cloud sync snapshots (`settings` + `widgetBoards`),
/// honoring `MERGE_THREE_WAY` / `PREFER_LOCAL` / `PREFER_REMOTE`.
pub fn merge_sync_snapshots(
    base: Option<&Value>,
    local: &Value,
    remote: Option<&Value>,
    policy: SyncConflictPolicy,
    now_ms: i64,
) -> SyncMergeOutcome {
    let Some(remote_val) = remote else {
        return SyncMergeOutcome {
            merged_snapshot: local.clone(),
            direction: "PUSH".to_string(),
            local_changed: local
                .get("settings")
                .and_then(Value::as_object)
                .map_or(0, |m| m.len()),
            remote_changed: 0,
            conflicts_resolved: 0,
            summary: "首次云同步：已推送本地快照".to_string(),
        };
    };

    let base_settings = base
        .and_then(|b| b.get("settings"))
        .and_then(Value::as_object);
    let local_settings = local.get("settings").and_then(Value::as_object);
    let remote_settings = remote_val.get("settings").and_then(Value::as_object);

    let mut all_keys = std::collections::BTreeSet::new();
    if let Some(m) = base_settings {
        all_keys.extend(m.keys().cloned());
    }
    if let Some(m) = local_settings {
        all_keys.extend(m.keys().cloned());
    }
    if let Some(m) = remote_settings {
        all_keys.extend(m.keys().cloned());
    }

    let local_ts = local
        .get("timestamp")
        .or_else(|| local.get("exportedAt"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let remote_ts = remote_val
        .get("timestamp")
        .or_else(|| remote_val.get("exportedAt"))
        .and_then(Value::as_i64)
        .unwrap_or(0);

    let mut merged_settings = serde_json::Map::new();
    let mut local_changed = 0usize;
    let mut remote_changed = 0usize;
    let mut conflicts_resolved = 0usize;

    for key in all_keys {
        let bv = base_settings.and_then(|m| m.get(&key));
        let lv = local_settings.and_then(|m| m.get(&key));
        let rv = remote_settings.and_then(|m| m.get(&key));

        if lv == rv {
            if let Some(v) = lv {
                merged_settings.insert(key, v.clone());
            }
            continue;
        }

        let chosen = match policy {
            SyncConflictPolicy::PreferLocal => {
                local_changed += 1;
                conflicts_resolved += 1;
                lv
            }
            SyncConflictPolicy::PreferRemote => {
                remote_changed += 1;
                conflicts_resolved += 1;
                rv
            }
            SyncConflictPolicy::MergeThreeWay => {
                if lv == bv {
                    remote_changed += 1;
                    rv
                } else if rv == bv {
                    local_changed += 1;
                    lv
                } else {
                    conflicts_resolved += 1;
                    if remote_ts > local_ts {
                        remote_changed += 1;
                        rv
                    } else {
                        local_changed += 1;
                        lv
                    }
                }
            }
        };
        if let Some(v) = chosen {
            merged_settings.insert(key, v.clone());
        }
    }

    let local_boards = local.get("widgetBoards");
    let remote_boards = remote_val.get("widgetBoards");
    let base_boards = base.and_then(|b| b.get("widgetBoards"));
    let local_wb_empty = crate::ptilo_compat_sync::is_empty_widget_boards(local_boards);
    let remote_wb_empty = crate::ptilo_compat_sync::is_empty_widget_boards(remote_boards);
    let base_wb_empty = crate::ptilo_compat_sync::is_empty_widget_boards(base_boards);
    let merged_boards = if local_boards == remote_boards || (local_wb_empty && remote_wb_empty) {
        local_boards.cloned()
    } else {
        match policy {
            SyncConflictPolicy::PreferLocal => {
                local_changed += 1;
                conflicts_resolved += 1;
                local_boards.cloned()
            }
            SyncConflictPolicy::PreferRemote => {
                remote_changed += 1;
                conflicts_resolved += 1;
                remote_boards.cloned()
            }
            SyncConflictPolicy::MergeThreeWay => {
                if local_boards == base_boards || (local_wb_empty && base_wb_empty && !remote_wb_empty) {
                    remote_changed += 1;
                    remote_boards.cloned()
                } else if remote_boards == base_boards || (remote_wb_empty && base_wb_empty && !local_wb_empty) {
                    local_changed += 1;
                    local_boards.cloned()
                } else {
                    conflicts_resolved += 1;
                    if remote_ts > local_ts {
                        remote_changed += 1;
                        remote_boards.cloned()
                    } else {
                        local_changed += 1;
                        local_boards.cloned()
                    }
                }
            }
        }
    };

    let mut merged = json!({
        "version": 2,
        "timestamp": now_ms,
        "settings": Value::Object(merged_settings),
    });
    if let Some(boards) = merged_boards {
        merged["widgetBoards"] = boards;
    }
    let chosen_settings_json = match policy {
        SyncConflictPolicy::PreferLocal => local.get("settingsJson"),
        SyncConflictPolicy::PreferRemote => remote_val.get("settingsJson"),
        SyncConflictPolicy::MergeThreeWay => remote_val
            .get("settingsJson")
            .or_else(|| local.get("settingsJson")),
    };
    if let Some(s) = chosen_settings_json.and_then(Value::as_str)
        && !s.trim().is_empty()
    {
        merged["settingsJson"] = Value::String(s.to_string());
    }

    // Merge extended sync domains (searchPresets, searchHistory, favoriteTags, history, watchLater, mutes, collections, presetCollections, quickReviewStates)
    for domain in [
        "searchPresets",
        "searchHistory",
        "favoriteTags",
        "history",
        "watchLater",
        "mutes",
        "collections",
        "presetCollections",
        "quickReviewStates",
    ] {
        let lv = local.get(domain);
        let rv = remote_val.get(domain);
        let bv = base.and_then(|b| b.get(domain));
        if lv.is_none() && rv.is_none() {
            continue;
        }
        if lv == rv {
            if let Some(val) = lv {
                merged[domain] = val.clone();
            }
            continue;
        }
        match policy {
            SyncConflictPolicy::PreferLocal => {
                local_changed += 1;
                conflicts_resolved += 1;
                if let Some(val) = lv {
                    merged[domain] = val.clone();
                }
            }
            SyncConflictPolicy::PreferRemote => {
                remote_changed += 1;
                conflicts_resolved += 1;
                if let Some(val) = rv {
                    merged[domain] = val.clone();
                }
            }
            SyncConflictPolicy::MergeThreeWay => {
                let (chosen, lc, rc, conf) = crate::ptilo_compat_sync::merge_domain_three_way(
                    domain,
                    bv,
                    lv,
                    rv,
                    remote_ts > local_ts,
                );
                local_changed += lc;
                remote_changed += rc;
                conflicts_resolved += conf;
                if let Some(val) = chosen {
                    merged[domain] = val;
                }
            }
        }
    }

    let (direction, summary) = match (local_changed, remote_changed) {
        (0, 0) => ("NO_OP".to_string(), "本地与远端已一致，无需变更".to_string()),
        (l, 0) => (
            "PUSH".to_string(),
            format!("三路合并完成：推送本地 {l} 项变更（冲突裁决 {conflicts_resolved}）"),
        ),
        (0, r) => (
            "PULL".to_string(),
            format!("三路合并完成：拉取远端 {r} 项变更（冲突裁决 {conflicts_resolved}）"),
        ),
        (l, r) => (
            "MERGE".to_string(),
            format!("三路合并完成：本地 +{l} / 远端 +{r}（冲突裁决 {conflicts_resolved}）"),
        ),
    };

    SyncMergeOutcome {
        merged_snapshot: merged,
        direction,
        local_changed,
        remote_changed,
        conflicts_resolved,
        summary,
    }
}

/// Fetches the existing remote snapshot JSON (plain or GZIP) from WebDAV or GitHub
/// and normalizes CMP `PtiloSyncEnvelope` v4 into Venire's canonical snapshot format.
/// Returns `Ok(None)` only when the remote file genuinely does not exist (404 / empty).
pub async fn fetch_remote_sync_snapshot(
    cfg: &Value,
    secrets: &SyncSecrets,
) -> Result<Option<Value>, PtiloError> {
    let provider = cfg.get("provider").and_then(Value::as_str).unwrap_or("NONE");
    let client = Client::new();
    let now_ms = Utc::now().timestamp_millis();
    match provider {
        "WEBDAV" => {
            let base = cfg
                .get("webDavUrl")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim_end_matches('/');
            let remote = cfg
                .get("webDavRemotePath")
                .and_then(Value::as_str)
                .unwrap_or("/Ptilo/ptilo-sync.json")
                .trim_start_matches('/');
            if base.is_empty() {
                return Ok(None);
            }
            let target = format!("{base}/{remote}");
            let user = cfg.get("webDavUsername").and_then(Value::as_str).unwrap_or("");
            let resp = client
                .get(&target)
                .basic_auth(user, Some(&secrets.webdav_password))
                .send()
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("WebDAV 拉取失败: {e}"),
                })?;
            let status = resp.status().as_u16();
            if status == 404 {
                return Ok(None);
            }
            if status == 409 {
                if webdav_entry_exists(&client, &target, user, &secrets.webdav_password).await {
                    return Err(PtiloError::Internal {
                        message: "WebDAV 拉取返回 HTTP 409".into(),
                    });
                }
                return Ok(None);
            }
            if !resp.status().is_success() {
                return Err(PtiloError::Internal {
                    message: format!("WebDAV 拉取返回 HTTP {status}"),
                });
            }
            let bytes = resp.bytes().await.map_err(|e| PtiloError::Internal {
                message: format!("WebDAV 响应读取失败: {e}"),
            })?;
            if bytes.is_empty() {
                return Ok(None);
            }
            let raw_val = crate::ptilo_compat_sync::decode_maybe_gzip_json(&bytes)?;
            Ok(Some(crate::ptilo_compat_sync::normalize_remote_snapshot(
                &raw_val,
                now_ms,
            )))
        }
        "GITHUB" => {
            let repo = cfg.get("githubRepo").and_then(Value::as_str).unwrap_or("").trim();
            let branch = cfg.get("githubBranch").and_then(Value::as_str).unwrap_or("main");
            let file_path = cfg
                .get("githubFilePath")
                .and_then(Value::as_str)
                .unwrap_or("ptilo-sync.json")
                .trim_start_matches('/');
            if repo.is_empty() || secrets.github_token.is_empty() {
                return Ok(None);
            }
            let api_url = format!("https://api.github.com/repos/{repo}/contents/{file_path}?ref={branch}");
            let resp = client
                .get(&api_url)
                .bearer_auth(&secrets.github_token)
                .header("User-Agent", "Venire-Ptilo-Rust")
                .send()
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("GitHub 拉取失败: {e}"),
                })?;
            if resp.status().as_u16() == 404 {
                return Ok(None);
            }
            if !resp.status().is_success() {
                return Err(PtiloError::Internal {
                    message: format!("GitHub 拉取返回 HTTP {}", resp.status().as_u16()),
                });
            }
            let body: Value = resp.json().await.map_err(|e| PtiloError::Internal {
                message: format!("GitHub 响应解析失败: {e}"),
            })?;
            let encoded = body
                .get("content")
                .and_then(Value::as_str)
                .unwrap_or("")
                .replace(['\n', '\r'], "");
            if encoded.is_empty() {
                return Ok(None);
            }
            let decoded = BASE64_STD.decode(encoded).map_err(|e| PtiloError::Internal {
                message: format!("GitHub 快照 Base64 解码失败: {e}"),
            })?;
            if decoded.is_empty() {
                return Ok(None);
            }
            let raw_val = crate::ptilo_compat_sync::decode_maybe_gzip_json(&decoded)?;
            Ok(Some(crate::ptilo_compat_sync::normalize_remote_snapshot(
                &raw_val,
                now_ms,
            )))
        }
        _ => Ok(None),
    }
}

/// Full three-way cloud sync: fetch remote → merge with base & local → push if needed.
pub async fn sync_cloud_three_way(
    cfg: &Value,
    secrets: &SyncSecrets,
    local_snapshot_json: &str,
    base_snapshot_json: Option<&str>,
    now_ms: i64,
) -> Result<(bool, SyncMergeOutcome), PtiloError> {
    let provider = cfg.get("provider").and_then(Value::as_str).unwrap_or("NONE");
    let local_val: Value = serde_json::from_str(local_snapshot_json).map_err(|e| {
        PtiloError::Internal {
            message: format!("本地同步快照序列化异常: {e}"),
        }
    })?;
    if provider == "NONE" {
        return Ok((
            false,
            SyncMergeOutcome {
                merged_snapshot: local_val,
                direction: "NO_OP".to_string(),
                local_changed: 0,
                remote_changed: 0,
                conflicts_resolved: 0,
                summary: "尚未启用云同步服务".to_string(),
            },
        ));
    }

    let base_val = base_snapshot_json.and_then(|s| serde_json::from_str::<Value>(s).ok());
    let remote_val = fetch_remote_sync_snapshot(cfg, secrets).await?;
    let policy = SyncConflictPolicy::from_config(cfg);
    let outcome = merge_sync_snapshots(base_val.as_ref(), &local_val, remote_val.as_ref(), policy, now_ms);

    if matches!(outcome.direction.as_str(), "PUSH" | "MERGE") {
        let cmp_env = crate::ptilo_compat_sync::build_cmp_sync_envelope_value(
            &outcome.merged_snapshot,
            None,
            now_ms,
        );
        let gz_bytes = crate::ptilo_compat_sync::encode_gzip_json(&cmp_env)?;
        let (ok, _dir, err_msg) = push_cloud_sync_bytes(cfg, secrets, &gz_bytes, true).await?;
        if !ok {
            return Ok((
                false,
                SyncMergeOutcome {
                    summary: err_msg,
                    direction: "ERROR".to_string(),
                    ..outcome
                },
            ));
        }
    }
    Ok((true, outcome))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn three_way_merge_combines_non_overlapping_local_and_remote_edits() {
        let base = json!({
            "timestamp": 100,
            "settings": { "a": "1", "b": "2", "c": "3" },
            "widgetBoards": { "me": [] }
        });
        let local = json!({
            "timestamp": 200,
            "settings": { "a": "1-local", "b": "2", "c": "3" },
            "widgetBoards": { "me": [] }
        });
        let remote = json!({
            "timestamp": 250,
            "settings": { "a": "1", "b": "2-remote", "c": "3" },
            "widgetBoards": { "me": [] }
        });

        let out = merge_sync_snapshots(
            Some(&base),
            &local,
            Some(&remote),
            SyncConflictPolicy::MergeThreeWay,
            300,
        );
        assert_eq!(out.direction, "MERGE");
        assert_eq!(out.local_changed, 1);
        assert_eq!(out.remote_changed, 1);
        assert_eq!(out.conflicts_resolved, 0);
        assert_eq!(out.merged_snapshot["settings"]["a"], "1-local");
        assert_eq!(out.merged_snapshot["settings"]["b"], "2-remote");
        assert_eq!(out.merged_snapshot["settings"]["c"], "3");
    }

    #[test]
    fn conflict_policies_prefer_local_or_remote_deterministically() {
        let base = json!({ "timestamp": 100, "settings": { "theme": "light" } });
        let local = json!({ "timestamp": 200, "settings": { "theme": "dark" } });
        let remote = json!({ "timestamp": 300, "settings": { "theme": "amoled" } });

        let prefer_local = merge_sync_snapshots(
            Some(&base),
            &local,
            Some(&remote),
            SyncConflictPolicy::PreferLocal,
            400,
        );
        assert_eq!(prefer_local.merged_snapshot["settings"]["theme"], "dark");
        assert_eq!(prefer_local.conflicts_resolved, 1);

        let prefer_remote = merge_sync_snapshots(
            Some(&base),
            &local,
            Some(&remote),
            SyncConflictPolicy::PreferRemote,
            400,
        );
        assert_eq!(prefer_remote.merged_snapshot["settings"]["theme"], "amoled");
        assert_eq!(prefer_remote.conflicts_resolved, 1);
    }

    #[test]
    fn identical_snapshots_produce_noop() {
        let snap = json!({ "timestamp": 100, "settings": { "k": "v" } });
        let out = merge_sync_snapshots(
            Some(&snap),
            &snap,
            Some(&snap),
            SyncConflictPolicy::MergeThreeWay,
            200,
        );
        assert_eq!(out.direction, "NO_OP");
        assert_eq!(out.local_changed, 0);
        assert_eq!(out.remote_changed, 0);
    }

    #[test]
    fn first_sync_with_cmp_envelope_does_not_clobber_remote_presets_history_or_collections() {
        let cmp_raw = json!({
            "schemaVersion": 4,
            "app": "Ptilo",
            "exportedAt": 1000,
            "settingsJson": serde_json::to_string(&json!({
                "autoFuckChina": true,
                "ptiloExtensions": {
                    "searchHistory": ["白面鸮", "风景"],
                    "pinnedSearches": ["白面鸮"],
                    "searchHistoryByProvider": { "pixiv": ["白面鸮", "风景"] },
                    "lastLocalRankingPresetId": "p_cmp",
                    "searchPresets": [{
                        "id": "p_cmp",
                        "name": "CMP Preset",
                        "query": "白面鸮 1000users入り",
                        "sort": "POPULAR_DESC",
                        "r18Filter": "ALL"
                    }]
                }
            })).unwrap(),
            "widgetBoards": {
                "me": { "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true }] }
            },
            "searchPresets": [{
                "id": "p_cmp",
                "name": "CMP Preset",
                "query": "白面鸮 1000users入り",
                "sort": "POPULAR_DESC",
                "r18Filter": "ALL"
            }],
            "browseHistory": [{
                "workId": 555,
                "title": "History Work",
                "authorId": 7,
                "authorName": "Artist",
                "coverUrl": "https://img/555.jpg",
                "workType": "illust",
                "visitedAt": 900
            }],
            "mutedTags": [{ "tagName": "R-18G", "createdAt": 800 }],
            "favoriteTags": [{ "key": "厚塗り", "name": "厚塗り", "updatedAt": 950, "deleted": false }],
            "presetCollections": {
                "v": [{ "i": "rev1", "p": "p_cmp", "f": "fp1", "c": 950, "l": [{ "s": "pixiv", "w": 8888, "la": 950 }] }],
                "w": [{
                    "s": "pixiv",
                    "w": 8888,
                    "t": "CMP Collected Work",
                    "au": 11,
                    "an": "Kuro",
                    "th": "https://img/8888.jpg",
                    "tg": ["白面鸮"],
                    "r": 0,
                    "ai": 1,
                    "pd": "2026-10-01",
                    "b": 7000,
                    "v": 25000,
                    "wd": 1200,
                    "ht": 1600,
                    "pc": 1,
                    "o": 950
                }]
            }
        });
        let remote_norm = crate::ptilo_compat_sync::normalize_remote_snapshot(&cmp_raw, 2000);

        let local_empty = json!({
            "version": 2,
            "timestamp": 999999999,
            "settings": {},
            "widgetBoards": { "widgetBoards": {} },
            "searchPresets": [],
            "searchHistory": [],
            "favoriteTags": [],
            "history": [],
            "watchLater": [],
            "mutes": { "tags": [], "users": [], "works": [] },
            "presetCollections": { "presetWorks": [] }
        });

        let outcome = merge_sync_snapshots(
            None,
            &local_empty,
            Some(&remote_norm),
            SyncConflictPolicy::MergeThreeWay,
            1000000000,
        );
        assert!(outcome.remote_changed > 0);
        assert_eq!(outcome.merged_snapshot["searchPresets"].as_array().unwrap().len(), 1);
        assert_eq!(outcome.merged_snapshot["searchHistory"].as_array().unwrap().len(), 3);
        assert_eq!(outcome.merged_snapshot["history"].as_array().unwrap().len(), 1);
        assert_eq!(
            outcome.merged_snapshot["presetCollections"]["presetWorks"]
                .as_array()
                .unwrap()
                .len(),
            1
        );
        assert_eq!(
            outcome.merged_snapshot["widgetBoards"]["widgetBoards"]["me"]["items"][0]["id"],
            "me_library"
        );
    }
}
