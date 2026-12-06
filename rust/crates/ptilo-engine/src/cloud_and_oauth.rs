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
    pub access_token: String,
    pub refresh_token: String,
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

/// Exchanges a Pixiv PKCE authorization code + verifier for real OAuth tokens via `reqwest (rustls)`.
pub async fn exchange_pkce_code(
    code_or_callback_url: &str,
    code_verifier: &str,
) -> Result<PkceTokenExchangeResult, PtiloError> {
    let code = extract_pkce_code(code_or_callback_url)?;
    let verifier = code_verifier.trim();
    if verifier.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "codeVerifier is empty".into(),
        });
    }

    let cfg = Config::default();
    let now = Utc::now().format("%Y-%m-%dT%H:%M:%S%z").to_string();
    let hash = {
        let mut h = Md5::new();
        h.update(format!("{}{}", now, cfg.hash_secret));
        hex::encode(h.finalize())
    };

    let client = Client::new();
    let resp = client
        .post(format!("{}/auth/token", cfg.auth_host))
        .header("x-client-time", &now)
        .header("x-client-hash", &hash)
        .header("Referer", "https://app-api.pixiv.net/")
        .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
        .form(&[
            ("client_id", cfg.client_id),
            ("client_secret", cfg.client_secret),
            ("grant_type", "authorization_code"),
            ("code", code.as_str()),
            ("code_verifier", verifier),
            ("redirect_uri", "https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback"),
            ("include_policy", "true"),
        ])
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("PKCE token exchange request failed: {e}"),
        })?;

    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("PKCE token exchange rejected with HTTP {}", resp.status()),
        });
    }

    #[derive(Deserialize)]
    struct TokenResp {
        access_token: String,
        refresh_token: String,
        user: TokenUser,
    }
    #[derive(Deserialize)]
    struct TokenUser {
        id: String,
        #[serde(default)]
        name: String,
        #[serde(default)]
        account: String,
    }

    let parsed: TokenResp = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("failed to parse PKCE token response: {e}"),
    })?;

    Ok(PkceTokenExchangeResult {
        user_id: parsed.user.id.parse().unwrap_or(0),
        user_name: parsed.user.name,
        user_account: parsed.user.account,
        access_token: parsed.access_token,
        refresh_token: parsed.refresh_token,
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

/// Pushes current settings & widget boards snapshot to WebDAV or GitHub natively in Rust.
pub async fn push_cloud_sync(
    cfg: &Value,
    secrets: &SyncSecrets,
    payload_json: &str,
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
            let resp = client
                .put(&target)
                .basic_auth(user, Some(&secrets.webdav_password))
                .header("Content-Type", "application/json; charset=utf-8")
                .body(payload_json.to_string())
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
                "content": BASE64_STD.encode(payload_json.as_bytes()),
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
