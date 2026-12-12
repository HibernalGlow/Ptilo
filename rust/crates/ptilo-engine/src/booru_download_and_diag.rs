use std::path::{Path, PathBuf};
use std::time::{Duration, Instant};

use base64::Engine;
use base64::engine::general_purpose::STANDARD as BASE64_STD;
use ptilo_contracts::PtiloError;
use reqwest::header::{AUTHORIZATION, COOKIE, HeaderMap, HeaderValue, REFERER, USER_AGENT};
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};
mod transfer;
mod video_attachment;

pub use transfer::{execute_range_download, part_file_for, plan_http_range_resume};
pub(crate) use video_attachment::video_attachment_slot;

/// SQLite schema for persisted Booru download tasks (aligned with Ptilo `51d5aa4a1`).
pub const BOORU_DOWNLOAD_TABLES_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_booru_downloads (
    canonicalKey TEXT NOT NULL PRIMARY KEY,
    sourceId TEXT NOT NULL,
    nativeId TEXT NOT NULL,
    sourceDisplayName TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    mediaUrl TEXT NOT NULL DEFAULT '',
    destFilePath TEXT NOT NULL DEFAULT '',
    state TEXT NOT NULL DEFAULT 'QUEUED',
    downloadedBytes INTEGER NOT NULL DEFAULT 0,
    totalBytes INTEGER NOT NULL DEFAULT 0,
    errorMessage TEXT,
    createdAt INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_ptilo_booru_dl_state
    ON ptilo_booru_downloads(state, createdAt DESC);
"#;

const DEFAULT_UA: &str = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

pub fn expand_tilde_path(raw: &str) -> PathBuf {
    let trimmed = raw.trim();
    if let Some(rest) = trimmed.strip_prefix("~/")
        && let Some(home) = std::env::var_os("HOME")
    {
        return PathBuf::from(home).join(rest);
    }
    if trimmed == "~"
        && let Some(home) = std::env::var_os("HOME")
    {
        return PathBuf::from(home);
    }
    PathBuf::from(trimmed)
}

/// Returns the canonical `.freya/projects/ptilo/downloads` directory (ADR-0023).
pub fn freya_default_downloads_dir() -> PathBuf {
    if let Some(layout) = freya_download_core::active_freya_layout() {
        let _ = freya_core::ensure_root_skeleton(&layout);
        return layout.project_downloads_dir("ptilo");
    }
    std::env::temp_dir().join("ptilo_downloads")
}

/// Reads the user's configured `download.desktopDownloadDir` from `ptilo_settings_kv` if set,
/// otherwise returns `.freya/projects/ptilo/downloads`.
pub fn resolve_default_downloads_root(conn: Option<&Connection>) -> PathBuf {
    configured_downloads_root(conn).unwrap_or_else(freya_default_downloads_dir)
}

fn configured_downloads_root(conn: Option<&Connection>) -> Option<PathBuf> {
    if let Some(c) = conn {
        let custom: Option<String> = c
            .query_row(
                "SELECT value FROM ptilo_settings_kv WHERE key = 'download.desktopDownloadDir';",
                [],
                |r| r.get(0),
            )
            .optional()
            .ok()
            .flatten();
        if let Some(raw) = custom
            && !raw.trim().is_empty()
        {
            return Some(expand_tilde_path(&raw));
        }
    }
    None
}

pub fn resolve_destination_path(
    root_dir: &str,
    source_id: &str,
    native_id: &str,
    media_url: &str,
    ext_hint: Option<&str>,
) -> PathBuf {
    let safe_source = sanitize_id(source_id);
    let safe_id = sanitize_id(native_id);
    let ext = guess_extension(media_url, ext_hint);
    Path::new(root_dir)
        .join(safe_source)
        .join(format!("{safe_id}.{ext}"))
}

/// Builds the engine-specific probe URL for connectivity & credential diagnostics.
pub fn build_probe_url(engine_type: &str, base_url: &str, params: &Value) -> String {
    let base = base_url.trim().trim_end_matches('/');
    let api_key = params
        .get("apiKey")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let user_id = params
        .get("userId")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let username = params
        .get("username")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let pw_hash = params
        .get("passwordHash")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(api_key);

    match engine_type.trim().to_ascii_uppercase().as_str() {
        "DANBOORU_V2" | "DANBOORU" | "E621" => format!("{base}/posts.json?limit=1"),
        "GELBOORU_DAPI" | "GELBOORU" => {
            let mut u = format!("{base}/index.php?page=dapi&s=post&q=index&json=1&limit=1");
            if !api_key.is_empty() && !user_id.is_empty() {
                u.push_str(&format!("&api_key={api_key}&user_id={user_id}"));
            }
            u
        }
        "MOEBOORU" => {
            let mut u = format!("{base}/post.json?limit=1");
            if !username.is_empty() && !pw_hash.is_empty() {
                u.push_str(&format!("&login={username}&password_hash={pw_hash}"));
            }
            u
        }
        "WALLHAVEN" => {
            let mut u = format!("{base}/api/v1/search?page=1&purity=100");
            if !api_key.is_empty() {
                u.push_str(&format!("&apikey={api_key}"));
            }
            u
        }
        "ANIME_PICTURES" => format!("{base}/api/v3/posts?page=0&posts_per_page=1&lang=en"),
        _ => format!("{base}/posts.json?limit=1"),
    }
}

/// Classifies an HTTP status code into actionable Booru diagnostics (401/403 WAF/429 rate limit).
pub fn classify_diagnostic_status(status: u16, latency_ms: u64) -> (bool, bool, String) {
    match status {
        200..=299 => (
            true,
            false,
            format!("连接正常（HTTP {status}，{latency_ms}ms）"),
        ),
        401 => (
            false,
            false,
            "需要凭据授权（HTTP 401，请在账号与凭据页签填写凭据）".into(),
        ),
        403 => (
            false,
            true,
            "访问被拦截（HTTP 403，请尝试网页过盾、切换代理或自定义 User-Agent）".into(),
        ),
        429 | 503 => (
            false,
            status == 503,
            format!("触发上游限流（HTTP {status}，请调大最小请求间隔）"),
        ),
        _ => (false, false, format!("上游返回异常状态（HTTP {status}）")),
    }
}

/// Synchronous local/SQLite dispatch for Booru download queue & probe URL planning.
pub fn try_dispatch_booru_download_local(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "booru_download.list" => {
            let state_filter = params
                .get("state")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty());
            let source_filter = params
                .get("sourceId")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty());
            let items = list_tasks(conn, state_filter, source_filter)?;
            json!({ "ok": true, "data": { "count": items.len(), "items": items } })
        }
        "booru_download.restore_pending" => {
            let affected = conn
                .execute(
                    "UPDATE ptilo_booru_downloads SET state = 'PAUSED', updatedAt = ?1 \
                     WHERE state IN ('RUNNING', 'QUEUED');",
                    params![now_ms],
                )
                .map_err(sql_err)?;
            json!({ "ok": true, "data": { "pausedCount": affected } })
        }
        "booru_download.enqueue" => {
            let (added, task) = enqueue_one(conn, params, now_ms)?;
            json!({ "ok": true, "data": { "added": added, "task": task } })
        }
        "booru_download.enqueue_batch" => {
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let mut added = 0usize;
            for item in &items {
                if let Ok((true, _)) = enqueue_one(conn, item, now_ms) {
                    added += 1;
                }
            }
            json!({ "ok": true, "data": { "addedCount": added, "totalRequested": items.len() } })
        }
        "booru_download.pause" => {
            let key = req_key(params)?;
            let row = get_task(conn, &key)?;
            let Some(task) = row else {
                return Ok(Some(json!({ "ok": true, "data": { "paused": false } })));
            };
            let st = task["state"].as_str().unwrap_or("");
            if st != "RUNNING" && st != "QUEUED" {
                return Ok(Some(
                    json!({ "ok": true, "data": { "paused": false, "state": st } }),
                ));
            }
            let dest = task["destFilePath"].as_str().unwrap_or("");
            let part_size = std::fs::metadata(part_file_for(dest))
                .map(|m| m.len() as i64)
                .unwrap_or_else(|_| task["downloadedBytes"].as_i64().unwrap_or(0));
            conn.execute(
                "UPDATE ptilo_booru_downloads SET state = 'PAUSED', downloadedBytes = ?1, \
                 errorMessage = NULL, updatedAt = ?2 WHERE canonicalKey = ?3;",
                params![part_size, now_ms, key],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "paused": true, "downloadedBytes": part_size } })
        }
        "booru_download.resume" => {
            let key = req_key(params)?;
            let Some(task) = get_task(conn, &key)? else {
                return Err(PtiloError::NotFound {
                    message: format!("download task not found: {key}"),
                });
            };
            let st = task["state"].as_str().unwrap_or("");
            if matches!(st, "RUNNING" | "QUEUED" | "COMPLETED") {
                return Ok(Some(
                    json!({ "ok": true, "data": { "resumed": false, "state": st } }),
                ));
            }
            let dest = task["destFilePath"].as_str().unwrap_or("");
            let range_plan = plan_http_range_resume(dest);
            let existing = range_plan["existingBytes"].as_i64().unwrap_or(0);
            conn.execute(
                "UPDATE ptilo_booru_downloads SET state = 'QUEUED', downloadedBytes = ?1, \
                 errorMessage = NULL, updatedAt = ?2 WHERE canonicalKey = ?3;",
                params![existing, now_ms, key],
            )
            .map_err(sql_err)?;
            json!({
                "ok": true,
                "data": { "canonicalKey": key, "resumed": true, "rangePlan": range_plan }
            })
        }
        "booru_download.plan_range" => {
            let dest = params
                .get("destFilePath")
                .and_then(Value::as_str)
                .unwrap_or("");
            json!({ "ok": true, "data": plan_http_range_resume(dest) })
        }
        "booru_download.cancel" => {
            let key = req_key(params)?;
            let cancelled = cancel_task_by_key(conn, &key, now_ms)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "cancelled": cancelled } })
        }
        "booru_download.retry" => {
            let key = req_key(params)?;
            let retried = retry_task_by_key(conn, &key, now_ms)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "retried": retried } })
        }
        "booru_download.delete" => {
            let key = req_key(params)?;
            let deleted = delete_task_by_key(conn, &key)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "deleted": deleted } })
        }
        "booru_download.clear_completed" => {
            let removed = clear_completed_tasks(conn)?;
            json!({ "ok": true, "data": { "removedCount": removed } })
        }
        "booru.probe_url" => {
            let engine = params
                .get("engineType")
                .and_then(Value::as_str)
                .unwrap_or("DANBOORU_V2");
            let base = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
            let url = build_probe_url(engine, base, params);
            json!({ "ok": true, "data": { "engineType": engine, "probeUrl": url } })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

/// Async live site connectivity diagnostics (`booru.diagnose_site`).
pub async fn diagnose_booru_site(params: &Value) -> Result<Value, PtiloError> {
    let source_id = params
        .get("sourceId")
        .and_then(Value::as_str)
        .unwrap_or("booru");
    let display_name = params
        .get("displayName")
        .and_then(Value::as_str)
        .unwrap_or(source_id);
    let engine = params
        .get("engineType")
        .and_then(Value::as_str)
        .unwrap_or("DANBOORU_V2");
    let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
    let proxy = params.get("proxyUrl").and_then(Value::as_str);
    let probe_url = build_probe_url(engine, base_url, params);

    let client = build_http_client(proxy, 15)?;
    let headers = build_site_headers(engine, base_url, params);
    let start = Instant::now();
    match client.get(&probe_url).headers(headers).send().await {
        Ok(resp) => {
            let latency_ms = start.elapsed().as_millis() as u64;
            let status = resp.status().as_u16();
            let (ok, needs_verify, message) = classify_diagnostic_status(status, latency_ms);
            Ok(json!({
                "sourceId": source_id,
                "displayName": display_name,
                "probeUrl": probe_url,
                "ok": ok,
                "httpStatus": status,
                "latencyMs": latency_ms,
                "needsWebVerify": needs_verify,
                "message": message,
            }))
        }
        Err(err) => {
            let latency_ms = start.elapsed().as_millis() as u64;
            Ok(json!({
                "sourceId": source_id,
                "displayName": display_name,
                "probeUrl": probe_url,
                "ok": false,
                "httpStatus": Value::Null,
                "latencyMs": latency_ms,
                "needsWebVerify": false,
                "message": format!("网络不可达：{err}"),
            }))
        }
    }
}

/// Async live 6-engine account credential verification (`booru.verify_account`).
pub async fn verify_booru_account(params: &Value) -> Result<Value, PtiloError> {
    let source_id = params
        .get("sourceId")
        .and_then(Value::as_str)
        .unwrap_or("booru");
    let engine = params
        .get("engineType")
        .and_then(Value::as_str)
        .unwrap_or("DANBOORU_V2")
        .to_ascii_uppercase();
    let base_url = params
        .get("baseUrl")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .trim_end_matches('/');
    let proxy = params.get("proxyUrl").and_then(Value::as_str);
    let api_key = params
        .get("apiKey")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();

    let url = match engine.as_str() {
        "DANBOORU_V2" | "DANBOORU" => format!("{base_url}/profile.json"),
        "WALLHAVEN" => {
            if api_key.is_empty() {
                return Ok(json!({
                    "sourceId": source_id,
                    "ok": false,
                    "authenticated": false,
                    "message": "请先填写 Wallhaven API Key 后再验证",
                }));
            }
            format!("{base_url}/api/v1/settings?apikey={api_key}")
        }
        _ => build_probe_url(&engine, base_url, params),
    };

    let client = build_http_client(proxy, 15)?;
    let headers = build_site_headers(&engine, base_url, params);
    let start = Instant::now();
    match client.get(&url).headers(headers).send().await {
        Ok(resp) => {
            let latency_ms = start.elapsed().as_millis() as u64;
            let status = resp.status().as_u16();
            let body = resp.text().await.unwrap_or_default();
            if !(200..=299).contains(&status) {
                return Ok(json!({
                    "sourceId": source_id,
                    "ok": false,
                    "authenticated": false,
                    "httpStatus": status,
                    "latencyMs": latency_ms,
                    "message": if status == 401 { "凭据无效或已过期（HTTP 401）".into() } else { format!("验证失败（HTTP {status}）") },
                }));
            }
            if matches!(engine.as_str(), "DANBOORU_V2" | "DANBOORU")
                && let Ok(obj) = serde_json::from_str::<Value>(&body)
            {
                let name = obj.get("name").and_then(Value::as_str).unwrap_or("");
                let level = obj
                    .get("level_string")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                if !name.is_empty() {
                    let label = if !level.is_empty() {
                        format!("@{name} ({level})")
                    } else {
                        format!("@{name}")
                    };
                    return Ok(json!({
                        "sourceId": source_id,
                        "ok": true,
                        "authenticated": true,
                        "accountLabel": label,
                        "httpStatus": status,
                        "latencyMs": latency_ms,
                        "message": format!("登录验证成功：{label}（{latency_ms}ms）"),
                    }));
                }
            }
            let has_cred = !api_key.is_empty()
                || !params
                    .get("cookieHeader")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim()
                    .is_empty()
                || !params
                    .get("authToken")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim()
                    .is_empty();
            Ok(json!({
                "sourceId": source_id,
                "ok": true,
                "authenticated": has_cred,
                "httpStatus": status,
                "latencyMs": latency_ms,
                "message": if has_cred { format!("凭据验证通过（{latency_ms}ms）") } else { format!("站点连通正常（游客身份，{latency_ms}ms）") },
            }))
        }
        Err(err) => Ok(json!({
            "sourceId": source_id,
            "ok": false,
            "authenticated": false,
            "latencyMs": start.elapsed().as_millis() as u64,
            "message": format!("验证失败（网络异常）：{err}"),
        })),
    }
}

fn build_http_client(
    proxy_url: Option<&str>,
    timeout_secs: u64,
) -> Result<reqwest::Client, PtiloError> {
    let mut builder = reqwest::Client::builder().timeout(Duration::from_secs(timeout_secs));
    if let Some(p) = proxy_url.filter(|s| !s.trim().is_empty()) {
        let proxy = reqwest::Proxy::all(p).map_err(|e| PtiloError::InvalidArgument {
            message: format!("invalid proxy url: {e}"),
        })?;
        builder = builder.proxy(proxy);
    }
    builder.build().map_err(|e| PtiloError::Internal {
        message: format!("failed to build http client: {e}"),
    })
}

fn build_site_headers(engine: &str, base_url: &str, params: &Value) -> HeaderMap {
    let mut headers = HeaderMap::new();
    let ua = params
        .get("userAgent")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(DEFAULT_UA);
    if let Ok(v) = HeaderValue::from_str(ua) {
        headers.insert(USER_AGENT, v);
    }
    if !base_url.trim().is_empty()
        && let Ok(v) = HeaderValue::from_str(&format!("{}/", base_url.trim().trim_end_matches('/')))
    {
        headers.insert(REFERER, v);
    }
    if let Some(c) = params
        .get("cookieHeader")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        && let Ok(v) = HeaderValue::from_str(c.trim())
    {
        headers.insert(COOKIE, v);
    }
    let eng = engine.to_ascii_uppercase();
    if matches!(eng.as_str(), "DANBOORU_V2" | "DANBOORU" | "E621") {
        let u = params
            .get("username")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let k = params
            .get("apiKey")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        if !u.is_empty() && !k.is_empty() {
            let b64 = BASE64_STD.encode(format!("{u}:{k}"));
            if let Ok(v) = HeaderValue::from_str(&format!("Basic {b64}")) {
                headers.insert(AUTHORIZATION, v);
            }
        }
    } else if eng == "ANIME_PICTURES"
        && let Some(tok) = params
            .get("authToken")
            .and_then(Value::as_str)
            .filter(|s| !s.trim().is_empty())
        && let Ok(v) = HeaderValue::from_str(&format!("Bearer {}", tok.trim()))
    {
        headers.insert(AUTHORIZATION, v);
    }
    headers
}

fn enqueue_one(conn: &Connection, p: &Value, now_ms: i64) -> Result<(bool, Value), PtiloError> {
    let requested_key = req_key(p)?;
    let (src_def, nid_def) = requested_key
        .split_once(':')
        .unwrap_or(("booru", requested_key.as_str()));
    let source_id = p.get("sourceId").and_then(Value::as_str).unwrap_or(src_def);
    let native_id = p.get("nativeId").and_then(Value::as_str).unwrap_or(nid_def);
    let display = p
        .get("sourceDisplayName")
        .and_then(Value::as_str)
        .unwrap_or(source_id);
    let title = p.get("title").and_then(Value::as_str).unwrap_or("");
    let media_url = p.get("mediaUrl").and_then(Value::as_str).unwrap_or("");
    if media_url.trim().is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "missing mediaUrl".into(),
        });
    }
    let is_video = p.get("videoAttachment").and_then(Value::as_bool) == Some(true);
    let video_slot = is_video.then(|| video_attachment_slot(media_url));
    let key = video_slot.as_ref().map_or(requested_key.clone(), |slot| {
        format!("{source_id}:{native_id}:{slot}")
    });
    if let Some(existing) = get_task(conn, &key)? {
        let st = existing["state"].as_str().unwrap_or("");
        if st != "FAILED" && st != "CANCELLED" {
            return Ok((false, existing));
        }
    }
    let dest = p
        .get("destFilePath")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| {
            let root = p
                .get("rootDir")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(expand_tilde_path)
                .or_else(|| configured_downloads_root(Some(conn)));
            if let Some(slot) = video_slot {
                return video_attachment::destination(root, source_id, native_id, media_url, &slot)
                    .to_string_lossy()
                    .into_owned();
            }
            let root_owned = root.unwrap_or_else(freya_default_downloads_dir);
            resolve_destination_path(
                &root_owned.to_string_lossy(),
                source_id,
                native_id,
                media_url,
                p.get("ext").and_then(Value::as_str),
            )
            .to_string_lossy()
            .into_owned()
        });

    conn.execute(
        "INSERT OR REPLACE INTO ptilo_booru_downloads \
         (canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, destFilePath, \
          state, downloadedBytes, totalBytes, errorMessage, createdAt, updatedAt) \
         VALUES (?1,?2,?3,?4,?5,?6,?7,'QUEUED',0,0,NULL,?8,?8);",
        params![
            key, source_id, native_id, display, title, media_url, dest, now_ms
        ],
    )
    .map_err(sql_err)?;
    let task = get_task(conn, &key)?.unwrap_or_else(|| json!({ "canonicalKey": key }));
    Ok((true, task))
}

#[allow(clippy::too_many_arguments)]
pub fn upsert_download_task(
    conn: &Connection,
    canonical_key: &str,
    source_id: &str,
    native_id: &str,
    source_display_name: &str,
    title: &str,
    media_url: &str,
    dest_file_path: &str,
    state: &str,
    downloaded_bytes: i64,
    total_bytes: i64,
    error_message: Option<&str>,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let existing_created: Option<i64> = conn
        .query_row(
            "SELECT createdAt FROM ptilo_booru_downloads WHERE canonicalKey = ?1;",
            params![canonical_key],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let created_at = existing_created.unwrap_or(now_ms);
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_booru_downloads \
         (canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, destFilePath, \
          state, downloadedBytes, totalBytes, errorMessage, createdAt, updatedAt) \
         VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13);",
        params![
            canonical_key,
            source_id,
            native_id,
            source_display_name,
            title,
            media_url,
            dest_file_path,
            state,
            downloaded_bytes,
            total_bytes,
            error_message,
            created_at,
            now_ms,
        ],
    )
    .map_err(sql_err)?;
    Ok(())
}

pub fn normalize_bridge_status(state: &str) -> &'static str {
    match state.trim().to_ascii_uppercase().as_str() {
        "RUNNING" | "DOWNLOADING" => "downloading",
        "COMPLETED" | "SKIPPED" => "completed",
        "FAILED" => "failed",
        "PAUSED" => "paused",
        "CANCELLED" | "CANCELED" => "cancelled",
        _ => "queued",
    }
}

const DISMISSED_SHARED_KEYS_SETTING: &str = "download.dismissedSharedKeys";

fn load_dismissed_shared_keys(conn: &Connection) -> std::collections::HashMap<String, i64> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![DISMISSED_SHARED_KEYS_SETTING],
            |r| r.get(0),
        )
        .optional()
        .ok()
        .flatten();
    raw.and_then(|s| serde_json::from_str::<std::collections::HashMap<String, i64>>(&s).ok())
        .unwrap_or_default()
}

fn save_dismissed_shared_keys(
    conn: &Connection,
    map: &std::collections::HashMap<String, i64>,
) -> Result<(), PtiloError> {
    let serialized = serde_json::to_string(map).unwrap_or_else(|_| "{}".to_string());
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value) VALUES (?1, ?2);",
        params![DISMISSED_SHARED_KEYS_SETTING, serialized],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn now_unix_ms_local() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn pretty_source_display_name(source_id: &str) -> String {
    let trimmed = source_id.trim();
    if trimmed.is_empty() {
        return "Pixiv".to_string();
    }
    if trimmed.eq_ignore_ascii_case("pixiv") {
        return "Pixiv".to_string();
    }
    let mut chars = trimmed.chars();
    match chars.next() {
        Some(first) => format!("{}{}", first.to_uppercase(), chars.as_str()),
        None => trimmed.to_string(),
    }
}

pub fn list_unified_tasks_for_bridge(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    let items = list_tasks(conn, None, None)?;
    let mut out: Vec<Value> = items
        .into_iter()
        .map(|item| {
            let key = item["canonicalKey"].as_str().unwrap_or("").to_string();
            let source_id = item["sourceId"].as_str().unwrap_or("pixiv").to_string();
            let native_id = item["nativeId"].as_str().unwrap_or("").to_string();
            let work_id = native_id.parse::<i64>().unwrap_or(0);
            let state_raw = item["state"].as_str().unwrap_or("QUEUED");
            let status = normalize_bridge_status(state_raw);
            let dl = item["downloadedBytes"].as_i64().unwrap_or(0);
            let tot = item["totalBytes"].as_i64().unwrap_or(0);
            let progress = if status == "completed" {
                1.0
            } else if tot > 0 {
                (dl as f64 / tot as f64).clamp(0.0, 1.0)
            } else {
                0.0
            };
            let dest = item["destFilePath"].as_str().unwrap_or("").to_string();
            json!({
                "taskId": key,
                "canonicalKey": item["canonicalKey"],
                "sourceId": source_id,
                "sourceDisplayName": item["sourceDisplayName"],
                "nativeId": native_id,
                "workId": work_id,
                "title": item["title"],
                "mediaUrl": item["mediaUrl"],
                "destFilePath": dest,
                "outputPath": dest,
                "state": state_raw,
                "status": status,
                "downloadedBytes": dl,
                "totalBytes": tot,
                "progress": progress,
                "errorMessage": item["errorMessage"],
                "downloadedBy": "",
                "tags": [],
                "createdAt": item["createdAt"],
                "updatedAt": item["updatedAt"],
            })
        })
        .collect();

    if let Some(layout) = freya_download_core::active_freya_layout() {
        merge_shared_work_indices_into_bridge_tasks(conn, &layout, &mut out);
    }

    out.sort_by(|a, b| {
        let ta = a["updatedAt"]
            .as_i64()
            .filter(|&v| v > 0)
            .or_else(|| a["createdAt"].as_i64())
            .unwrap_or(0);
        let tb = b["updatedAt"]
            .as_i64()
            .filter(|&v| v > 0)
            .or_else(|| b["createdAt"].as_i64())
            .unwrap_or(0);
        tb.cmp(&ta)
    });
    Ok(out)
}

pub(crate) fn merge_shared_work_indices_into_bridge_tasks(
    conn: &Connection,
    layout: &freya_core::FreyaLayout,
    out: &mut Vec<Value>,
) {
    let mut existing_by_key = std::collections::HashMap::<String, usize>::new();
    for (idx, item) in out.iter().enumerate() {
        if let Some(k) = item["canonicalKey"].as_str() {
            existing_by_key.insert(k.to_ascii_lowercase(), idx);
        }
        let src = item["sourceId"].as_str().unwrap_or("").trim().to_ascii_lowercase();
        let nid = item["nativeId"].as_str().unwrap_or("").trim();
        if !src.is_empty() && !nid.is_empty() {
            existing_by_key.entry(format!("{src}:{nid}")).or_insert(idx);
        }
    }

    let dismissed = load_dismissed_shared_keys(conn);
    for index in freya_download_core::list_all_work_indices(layout) {
        let source_id = index.source.trim().to_ascii_lowercase();
        let work_id_str = index.work_id.trim().to_string();
        if source_id.is_empty() || work_id_str.is_empty() {
            continue;
        }
        let canonical_key = format!("{source_id}:{work_id_str}");
        let meta = index.metadata.as_ref();
        let downloaded_by = meta
            .map(|m| m.downloaded_by.trim().to_string())
            .unwrap_or_default();
        let mut tags = meta.map(|m| m.origin_tags.clone()).unwrap_or_default();
        if downloaded_by.eq_ignore_ascii_case("rossi")
            && !tags.iter().any(|t| t == "Rossi 下载")
        {
            tags.insert(0, "Rossi 下载".to_string());
        }

        if let Some(&existing_idx) = existing_by_key.get(&canonical_key) {
            if let Some(obj) = out[existing_idx].as_object_mut() {
                if !downloaded_by.is_empty() {
                    obj.insert("downloadedBy".to_string(), json!(downloaded_by));
                }
                if !tags.is_empty() {
                    obj.insert("tags".to_string(), json!(tags));
                }
            }
            continue;
        }

        let latest_asset_ms = index
            .assets
            .values()
            .map(|a| a.updated_at_ms)
            .max()
            .unwrap_or(0);
        let meta_ms = meta.map(|m| m.updated_at_ms).unwrap_or(0);
        let updated_at = latest_asset_ms.max(meta_ms);
        if let Some(&dismissed_at) = dismissed.get(&canonical_key)
            && dismissed_at >= updated_at
        {
            continue;
        }

        let primary_asset = index
            .assets
            .values()
            .find(|a| a.slot == "p0")
            .or_else(|| index.assets.values().find(|a| a.slot == "ugoira" || a.slot == "video"))
            .or_else(|| index.assets.values().next());
        let Some(primary) = primary_asset else {
            continue;
        };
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
            .or_else(|| meta.map(|m| m.preview_url.as_str()).filter(|s| !s.trim().is_empty()))
            .unwrap_or("")
            .to_string();
        let work_id = work_id_str.parse::<i64>().unwrap_or(0);
        let dest = primary.path.clone();
        let source_display_name = pretty_source_display_name(&source_id);

        existing_by_key.insert(canonical_key.clone(), out.len());
        out.push(json!({
            "taskId": canonical_key,
            "canonicalKey": canonical_key,
            "sourceId": source_id,
            "sourceDisplayName": source_display_name,
            "nativeId": work_id_str,
            "workId": work_id,
            "title": title,
            "mediaUrl": media_url,
            "destFilePath": dest,
            "outputPath": dest,
            "state": "COMPLETED",
            "status": "completed",
            "downloadedBytes": total_bytes,
            "totalBytes": total_bytes,
            "progress": 1.0,
            "errorMessage": Value::Null,
            "downloadedBy": downloaded_by,
            "tags": tags,
            "createdAt": updated_at,
            "updatedAt": updated_at,
        }));
    }
}

pub fn pause_task_by_key(conn: &Connection, key: &str, now_ms: i64) -> Result<bool, PtiloError> {
    let Some(task) = get_task(conn, key)? else {
        return Ok(false);
    };
    let st = task["state"].as_str().unwrap_or("");
    if st != "RUNNING" && st != "QUEUED" {
        return Ok(false);
    }
    let dest = task["destFilePath"].as_str().unwrap_or("");
    let part_size = std::fs::metadata(part_file_for(dest))
        .map(|m| m.len() as i64)
        .unwrap_or_else(|_| task["downloadedBytes"].as_i64().unwrap_or(0));
    conn.execute(
        "UPDATE ptilo_booru_downloads SET state = 'PAUSED', downloadedBytes = ?1, \
         errorMessage = NULL, updatedAt = ?2 WHERE canonicalKey = ?3;",
        params![part_size, now_ms, key],
    )
    .map_err(sql_err)?;
    Ok(true)
}

pub fn resume_task_by_key(conn: &Connection, key: &str, now_ms: i64) -> Result<bool, PtiloError> {
    let Some(task) = get_task(conn, key)? else {
        return Ok(false);
    };
    let st = task["state"].as_str().unwrap_or("");
    if matches!(st, "RUNNING" | "QUEUED" | "COMPLETED") {
        return Ok(false);
    }
    let dest = task["destFilePath"].as_str().unwrap_or("");
    let existing = std::fs::metadata(part_file_for(dest))
        .map(|m| m.len() as i64)
        .unwrap_or(0);
    conn.execute(
        "UPDATE ptilo_booru_downloads SET state = 'QUEUED', downloadedBytes = ?1, \
         errorMessage = NULL, updatedAt = ?2 WHERE canonicalKey = ?3;",
        params![existing, now_ms, key],
    )
    .map_err(sql_err)?;
    Ok(true)
}

pub fn cancel_task_by_key(conn: &Connection, key: &str, now_ms: i64) -> Result<bool, PtiloError> {
    let Some(task) = get_task(conn, key)? else {
        return Ok(false);
    };
    let dest = task["destFilePath"].as_str().unwrap_or("");
    let _ = std::fs::remove_file(part_file_for(dest));
    let affected = conn
        .execute(
            "UPDATE ptilo_booru_downloads SET state = 'CANCELLED', errorMessage = '已取消', \
             updatedAt = ?1 WHERE canonicalKey = ?2 AND state IN ('QUEUED', 'RUNNING', 'PAUSED');",
            params![now_ms, key],
        )
        .map_err(sql_err)?;
    Ok(affected > 0)
}

pub fn retry_task_by_key(conn: &Connection, key: &str, now_ms: i64) -> Result<bool, PtiloError> {
    let affected = conn
        .execute(
            "UPDATE ptilo_booru_downloads SET state = 'QUEUED', errorMessage = NULL, \
             updatedAt = ?1 WHERE canonicalKey = ?2 AND state IN ('FAILED', 'CANCELLED', 'PAUSED');",
            params![now_ms, key],
        )
        .map_err(sql_err)?;
    Ok(affected > 0)
}

pub fn retry_all_failed_tasks(conn: &Connection, now_ms: i64) -> Result<usize, PtiloError> {
    let affected = conn
        .execute(
            "UPDATE ptilo_booru_downloads SET state = 'QUEUED', errorMessage = NULL, \
             updatedAt = ?1 WHERE state IN ('FAILED', 'CANCELLED');",
            params![now_ms],
        )
        .map_err(sql_err)?;
    Ok(affected)
}

pub fn delete_task_by_key(conn: &Connection, key: &str) -> Result<bool, PtiloError> {
    if let Some(task) = get_task(conn, key)? {
        let dest = task["destFilePath"].as_str().unwrap_or("");
        if !dest.is_empty() {
            let _ = std::fs::remove_file(part_file_for(dest));
        }
    }
    let affected = conn
        .execute(
            "DELETE FROM ptilo_booru_downloads WHERE canonicalKey = ?1;",
            params![key],
        )
        .map_err(sql_err)?;
    if affected > 0 {
        return Ok(true);
    }
    let normalized = key.trim().to_ascii_lowercase();
    if !normalized.is_empty() {
        let mut dismissed = load_dismissed_shared_keys(conn);
        dismissed.insert(normalized, now_unix_ms_local());
        let _ = save_dismissed_shared_keys(conn, &dismissed);
        return Ok(true);
    }
    Ok(false)
}

pub fn clear_completed_tasks(conn: &Connection) -> Result<usize, PtiloError> {
    conn.execute(
        "DELETE FROM ptilo_booru_downloads WHERE state = 'COMPLETED';",
        [],
    )
    .map_err(sql_err)
}

fn get_task(conn: &Connection, key: &str) -> Result<Option<Value>, PtiloError> {
    conn.query_row(
        "SELECT canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, destFilePath, \
                state, downloadedBytes, totalBytes, errorMessage, createdAt, updatedAt \
         FROM ptilo_booru_downloads WHERE canonicalKey = ?1;",
        params![key],
        row_to_json,
    )
    .optional()
    .map_err(sql_err)
}

fn list_tasks(
    conn: &Connection,
    state: Option<&str>,
    source: Option<&str>,
) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, destFilePath, \
                    state, downloadedBytes, totalBytes, errorMessage, createdAt, updatedAt \
             FROM ptilo_booru_downloads ORDER BY createdAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt.query_map([], row_to_json).map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        let item = r.map_err(sql_err)?;
        if let Some(st) = state
            && !item["state"]
                .as_str()
                .unwrap_or("")
                .eq_ignore_ascii_case(st)
        {
            continue;
        }
        if let Some(src) = source
            && item["sourceId"].as_str() != Some(src)
        {
            continue;
        }
        out.push(item);
    }
    Ok(out)
}

fn row_to_json(r: &rusqlite::Row<'_>) -> rusqlite::Result<Value> {
    let dl = r.get::<_, i64>(8)?;
    let tot = r.get::<_, i64>(9)?;
    let progress = if tot > 0 {
        (dl as f64 / tot as f64).clamp(0.0, 1.0)
    } else {
        0.0
    };
    Ok(json!({
        "canonicalKey": r.get::<_, String>(0)?,
        "sourceId": r.get::<_, String>(1)?,
        "nativeId": r.get::<_, String>(2)?,
        "sourceDisplayName": r.get::<_, String>(3)?,
        "title": r.get::<_, String>(4)?,
        "mediaUrl": r.get::<_, String>(5)?,
        "destFilePath": r.get::<_, String>(6)?,
        "state": r.get::<_, String>(7)?,
        "downloadedBytes": dl,
        "totalBytes": tot,
        "progressFraction": progress,
        "errorMessage": r.get::<_, Option<String>>(10)?,
        "createdAt": r.get::<_, i64>(11)?,
        "updatedAt": r.get::<_, i64>(12)?,
    }))
}

fn req_key(p: &Value) -> Result<String, PtiloError> {
    if let Some(k) = p
        .get("canonicalKey")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
    {
        return Ok(k.trim().to_string());
    }
    let src = p
        .get("sourceId")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let nid = p
        .get("nativeId")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    if !src.is_empty() && !nid.is_empty() {
        return Ok(format!("{src}:{nid}"));
    }
    Err(PtiloError::InvalidArgument {
        message: "requires canonicalKey or sourceId + nativeId".into(),
    })
}

fn sanitize_id(raw: &str) -> String {
    raw.chars()
        .map(|c| {
            if c.is_ascii_alphanumeric() || matches!(c, '.' | '_' | '-') {
                c
            } else {
                '_'
            }
        })
        .collect()
}

fn guess_extension(url: &str, ext_hint: Option<&str>) -> String {
    if let Some(h) = ext_hint.map(|s| s.trim().trim_start_matches('.').to_ascii_lowercase())
        && !h.is_empty()
        && h.len() <= 5
    {
        return h;
    }
    let path = url.split(['?', '#']).next().unwrap_or(url);
    if let Some(dot) = path.rfind('.') {
        let cand = path[dot + 1..].to_ascii_lowercase();
        if matches!(
            cand.as_str(),
            "jpg" | "jpeg" | "png" | "webp" | "gif" | "webm" | "mp4"
        ) {
            return cand;
        }
    }
    "jpg".into()
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod shared_merge_tests {
    use super::*;
    use freya_core::FreyaLayout;
    use freya_download_core::{
        RegisterAssetRequest, SharedMediaKind, SharedWorkMetadata, atomic_write_bytes,
        register_asset, save_work_metadata,
    };

    #[test]
    fn merges_rossi_shared_downloads_with_tag_and_respects_dismissal() {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(BOORU_DOWNLOAD_TABLES_SQL).unwrap();
        conn.execute_batch(
            "CREATE TABLE IF NOT EXISTS ptilo_settings_kv (key TEXT PRIMARY KEY, value TEXT NOT NULL);",
        )
        .unwrap();

        let tmp_dir = std::env::temp_dir().join(format!(
            "ptilo_shared_merge_test_{}_{}",
            std::process::id(),
            now_unix_ms_local()
        ));
        let _ = std::fs::remove_dir_all(&tmp_dir);
        std::fs::create_dir_all(&tmp_dir).unwrap();
        let layout = FreyaLayout::new(tmp_dir.join(".freya"));
        freya_core::ensure_root_skeleton(&layout).unwrap();

        let img = tmp_dir.join("999111_p0.jpg");
        atomic_write_bytes(&img, b"rossi-downloaded-bytes", false).unwrap();
        register_asset(
            &layout,
            RegisterAssetRequest {
                source: "pixiv",
                work_id: "999111",
                slot: "p0",
                variant: "original",
                kind: SharedMediaKind::Image,
                format: "jpg",
                path: &img,
                source_url: Some("https://example.test/999111_p0.jpg"),
            },
        )
        .unwrap()
        .unwrap();
        save_work_metadata(
            &layout,
            "pixiv",
            "999111",
            SharedWorkMetadata {
                work_id: "999111".into(),
                source: "pixiv".into(),
                title: "Rossi Downloaded Work".into(),
                downloaded_by: "rossi".into(),
                origin_tags: vec!["Rossi 下载".into()],
                ..Default::default()
            },
        )
        .unwrap();

        let mut out = Vec::new();
        merge_shared_work_indices_into_bridge_tasks(&conn, &layout, &mut out);
        assert_eq!(out.len(), 1);
        assert_eq!(out[0]["canonicalKey"], "pixiv:999111");
        assert_eq!(out[0]["title"], "Rossi Downloaded Work");
        assert_eq!(out[0]["status"], "completed");
        assert_eq!(out[0]["downloadedBy"], "rossi");
        assert_eq!(out[0]["tags"], json!(["Rossi 下载"]));

        assert!(delete_task_by_key(&conn, "pixiv:999111").unwrap());
        let mut after_dismiss = Vec::new();
        merge_shared_work_indices_into_bridge_tasks(&conn, &layout, &mut after_dismiss);
        assert!(after_dismiss.is_empty());
        let _ = std::fs::remove_dir_all(&tmp_dir);
    }
}
