use std::path::{Path, PathBuf};

use futures_util::stream::{self, StreamExt};
use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use crate::booru_download_and_diag::{execute_range_download_with_credentials, part_file_for};
use crate::local_store::LocalEngine;

use super::{ExternalSiteCredentials, ExternalSiteEngine, web_links};

const SESSION_KV_PREFIX: &str = "__booru_session__:";
const DEFAULT_CHALLENGE_UA: &str = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
const DEFAULT_BULK_TEMPLATE: &str = "{source}/{artist}_{id}.{ext}";

// ─────────────────────────────────────────────────────────────────────────────
// 1. Filename Template Engine & Conflict Resolution (Bulk Download Orchestrator)
// ─────────────────────────────────────────────────────────────────────────────

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BulkConflictPolicy {
    Skip,
    Overwrite,
    Rename,
}

impl BulkConflictPolicy {
    pub fn parse(raw: Option<&str>) -> Self {
        match raw.unwrap_or("skip").trim().to_ascii_lowercase().as_str() {
            "overwrite" | "replace" => Self::Overwrite,
            "rename" | "dedup" => Self::Rename,
            _ => Self::Skip,
        }
    }
}

#[derive(Debug, Clone, Default)]
pub struct BulkTemplateContext {
    pub source: String,
    pub artist: String,
    pub id: String,
    pub md5: String,
    pub rating: String,
    pub title: String,
    pub page: String,
    pub ext: String,
}

fn sanitize_filename_segment(raw: &str, max_len: usize) -> String {
    let cleaned: String = raw
        .trim()
        .chars()
        .map(|c| {
            if matches!(c, '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|') || c.is_control() {
                '_'
            } else {
                c
            }
        })
        .collect();
    let collapsed = cleaned.split_whitespace().collect::<Vec<_>>().join("_");
    let trimmed = collapsed.trim_matches(['.', '_', '-']);
    if trimmed.is_empty() {
        return "unknown".into();
    }
    trimmed.chars().take(max_len).collect()
}

fn guess_ext_from_url(url: &str, hint: Option<&str>) -> String {
    if let Some(h) = hint
        .map(|s| s.trim().trim_start_matches('.').to_ascii_lowercase())
        .filter(|s| !s.is_empty() && s.len() <= 5)
    {
        return h;
    }
    let path = url.split(['?', '#']).next().unwrap_or(url);
    if let Some(dot) = path.rfind('.') {
        let cand = path[dot + 1..].to_ascii_lowercase();
        if matches!(
            cand.as_str(),
            "jpg" | "jpeg" | "png" | "webp" | "gif" | "webm" | "mp4" | "avif"
        ) {
            return cand;
        }
    }
    "jpg".into()
}

pub fn render_filename_template(template: &str, ctx: &BulkTemplateContext) -> PathBuf {
    let tpl = if template.trim().is_empty() {
        DEFAULT_BULK_TEMPLATE
    } else {
        template.trim()
    };
    let source = sanitize_filename_segment(&ctx.source, 40);
    let artist = sanitize_filename_segment(
        if ctx.artist.trim().is_empty() {
            "unknown_artist"
        } else {
            &ctx.artist
        },
        48,
    );
    let id = sanitize_filename_segment(&ctx.id, 48);
    let md5 = sanitize_filename_segment(
        if ctx.md5.trim().is_empty() {
            &ctx.id
        } else {
            &ctx.md5
        },
        32,
    );
    let rating = sanitize_filename_segment(
        if ctx.rating.trim().is_empty() {
            "s"
        } else {
            &ctx.rating
        },
        12,
    );
    let title = sanitize_filename_segment(
        if ctx.title.trim().is_empty() {
            &ctx.id
        } else {
            &ctx.title
        },
        64,
    );
    let page = sanitize_filename_segment(
        if ctx.page.trim().is_empty() {
            "0"
        } else {
            &ctx.page
        },
        8,
    );
    let ext = sanitize_filename_segment(
        if ctx.ext.trim().is_empty() {
            "jpg"
        } else {
            &ctx.ext
        },
        8,
    );

    let mut out = PathBuf::new();
    for raw_seg in tpl.split(['/', '\\']) {
        let seg = raw_seg.trim();
        if seg.is_empty() || seg == "." || seg == ".." {
            continue;
        }
        let replaced = seg
            .replace("{source}", &source)
            .replace("{artist}", &artist)
            .replace("{id}", &id)
            .replace("{md5}", &md5)
            .replace("{rating}", &rating)
            .replace("{title}", &title)
            .replace("{page}", &page)
            .replace("{ext}", &ext);
        let safe = sanitize_filename_segment(&replaced, 120);
        out.push(safe);
    }
    if out.as_os_str().is_empty() {
        out.push(format!("{source}_{id}.{ext}"));
    }
    out
}

pub fn resolve_conflict_path(target: &Path, policy: BulkConflictPolicy) -> (PathBuf, &'static str) {
    if !target.exists() {
        return (target.to_path_buf(), "write");
    }
    match policy {
        BulkConflictPolicy::Skip => (target.to_path_buf(), "skip"),
        BulkConflictPolicy::Overwrite => (target.to_path_buf(), "overwrite"),
        BulkConflictPolicy::Rename => {
            let stem = target
                .file_stem()
                .and_then(|s| s.to_str())
                .unwrap_or("file");
            let ext = target.extension().and_then(|s| s.to_str());
            for idx in 1..=9999 {
                let candidate_name = match ext {
                    Some(e) if !e.is_empty() => format!("{stem}_{idx}.{e}"),
                    _ => format!("{stem}_{idx}"),
                };
                let cand = target.with_file_name(candidate_name);
                if !cand.exists() {
                    return (cand, "rename");
                }
            }
            (target.to_path_buf(), "overwrite")
        }
    }
}

pub fn plan_bulk_downloads(params: &Value) -> Result<Value, PtiloError> {
    let default_root = crate::booru_download_and_diag::freya_default_downloads_dir();
    let root_dir_owned = params
        .get("rootDir")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(crate::booru_download_and_diag::expand_tilde_path)
        .unwrap_or(default_root);
    let root_dir = root_dir_owned.to_string_lossy().into_owned();
    let template = params
        .get("template")
        .and_then(Value::as_str)
        .unwrap_or(DEFAULT_BULK_TEMPLATE);
    let policy = BulkConflictPolicy::parse(params.get("conflictPolicy").and_then(Value::as_str));
    let items = params
        .get("items")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();

    let mut planned = Vec::with_capacity(items.len());
    let mut to_download = 0usize;
    let mut skipped = 0usize;
    let mut renamed = 0usize;
    let mut overwritten = 0usize;

    for (idx, item) in items.iter().enumerate() {
        let source_id = item
            .get("sourceId")
            .and_then(Value::as_str)
            .unwrap_or("booru");
        let native_id = item
            .get("nativeId")
            .or_else(|| item.get("id"))
            .and_then(|v| {
                v.as_str()
                    .map(ToOwned::to_owned)
                    .or_else(|| v.as_u64().map(|n| n.to_string()))
            })
            .unwrap_or_else(|| format!("item_{idx}"));
        let media_url = item
            .get("mediaUrl")
            .or_else(|| item.get("originalUrl"))
            .or_else(|| item.get("fileUrl"))
            .and_then(Value::as_str)
            .unwrap_or("");
        if media_url.trim().is_empty() {
            continue;
        }
        let ctx = BulkTemplateContext {
            source: source_id.to_string(),
            artist: item
                .get("authorName")
                .or_else(|| item.get("artist"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
            id: native_id.clone(),
            md5: item
                .get("md5")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
            rating: item
                .get("rating")
                .and_then(Value::as_str)
                .unwrap_or("s")
                .to_string(),
            title: item
                .get("title")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
            page: item
                .get("page")
                .and_then(Value::as_u64)
                .map(|p| p.to_string())
                .unwrap_or_else(|| "0".into()),
            ext: guess_ext_from_url(media_url, item.get("ext").and_then(Value::as_str)),
        };
        let rel = render_filename_template(template, &ctx);
        let raw_dest = Path::new(&root_dir).join(&rel);
        let (final_dest, action) = resolve_conflict_path(&raw_dest, policy);
        match action {
            "skip" => skipped += 1,
            "rename" => {
                renamed += 1;
                to_download += 1;
            }
            "overwrite" => {
                overwritten += 1;
                to_download += 1;
            }
            _ => to_download += 1,
        }
        let canonical_key = item
            .get("canonicalKey")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| format!("{source_id}:{native_id}"));
        let referer = crate::booru_download_and_diag::public_media_referer(item)?;
        let mut planned_item = json!({
            "canonicalKey": canonical_key,
            "sourceId": source_id,
            "nativeId": native_id,
            "title": ctx.title,
            "mediaUrl": media_url,
            "destFilePath": final_dest.to_string_lossy(),
            "action": action,
            "exists": raw_dest.exists(),
        });
        if let Some(origin) = referer {
            planned_item["mediaHeaders"] = json!({"Referer":origin});
        }
        planned.push(planned_item);
    }

    Ok(json!({
        "rootDir": root_dir,
        "template": template,
        "conflictPolicy": policy,
        "summary": {
            "total": planned.len(),
            "toDownload": to_download,
            "skipped": skipped,
            "renamed": renamed,
            "overwritten": overwritten,
        },
        "items": planned,
    }))
}

/// Executes queued tasks from `ptilo_booru_downloads` with bounded concurrency,
/// merging WebView-synced cookies/UA per site and persisting final states back to SQLite.
pub async fn execute_bulk_download_batch<F>(
    local: &LocalEngine,
    params: &Value,
    resolve_credentials: F,
) -> Result<Value, PtiloError>
where
    F: Fn(&Value, &str) -> ExternalSiteCredentials,
{
    let concurrency = params
        .get("concurrency")
        .and_then(Value::as_u64)
        .unwrap_or(3)
        .clamp(1, 6) as usize;
    let max_tasks = params
        .get("maxTasks")
        .and_then(Value::as_u64)
        .unwrap_or(20)
        .clamp(1, 100) as usize;
    let source_filter = params
        .get("sourceId")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .map(ToOwned::to_owned);
    let policy = BulkConflictPolicy::parse(params.get("conflictPolicy").and_then(Value::as_str));

    // Optional plan-and-enqueue inline if caller passes `items`.
    if let Some(items) = params.get("items").and_then(Value::as_array)
        && !items.is_empty()
    {
        let plan = plan_bulk_downloads(params)?;
        if let Some(planned_items) = plan.get("items").and_then(Value::as_array) {
            let to_enqueue: Vec<Value> = planned_items
                .iter()
                .filter(|it| it["action"].as_str() != Some("skip"))
                .cloned()
                .collect();
            if !to_enqueue.is_empty() {
                let _ = local.try_dispatch(
                    "booru_download.enqueue_batch",
                    &json!({ "items": to_enqueue }),
                )?;
            }
        }
    }

    let list_res = local
        .try_dispatch(
            "booru_download.list",
            &json!({
                "state": "QUEUED",
                "sourceId": source_filter,
            }),
        )?
        .unwrap_or_else(|| json!({ "data": { "items": [] } }));
    let queued: Vec<Value> = list_res["data"]["items"]
        .as_array()
        .cloned()
        .unwrap_or_default()
        .into_iter()
        .take(max_tasks)
        .collect();

    let total = queued.len();
    let mut jobs = Vec::with_capacity(total);
    for task in queued {
        let key = task["canonicalKey"].as_str().unwrap_or("").to_string();
        let source_id = task["sourceId"].as_str().unwrap_or("booru").to_string();
        let credentials = resolve_credentials(params, &source_id);
        let media_url = task["mediaUrl"].as_str().unwrap_or("").to_string();
        let dest = task["destFilePath"].as_str().unwrap_or("").to_string();
        let session = local
            .with_conn(|c| load_site_session(c, &source_id))
            .ok()
            .flatten();
        // Referer / Cookie / UA are derived from the source + stored session;
        // explicitly passed params still take priority.
        let now_ms = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_millis() as i64)
            .unwrap_or(0);
        let policy = super::download_headers::DownloadHeaderPolicy::resolve(
            &source_id,
            &media_url,
            session.as_ref(),
            now_ms,
            task["mediaReferer"]
                .as_str()
                .or_else(|| params.get("referer").and_then(Value::as_str)),
            params.get("cookieHeader").and_then(Value::as_str),
            params.get("userAgent").and_then(Value::as_str),
        );
        let cookie = policy.cookie;
        let ua = policy.user_agent;
        let referer = policy.referer;

        let _ = local.with_conn(|c| {
            c.execute(
                "UPDATE ptilo_booru_downloads SET state = 'RUNNING', errorMessage = NULL WHERE canonicalKey = ?1;",
                params![key],
            )
            .map_err(sql_err)?;
            Ok(())
        });
        jobs.push((
            key,
            source_id,
            media_url,
            dest,
            referer,
            cookie,
            ua,
            credentials,
        ));
    }

    let results: Vec<Value> = stream::iter(jobs.into_iter().map(
        |(key, source_id, media_url, dest, referer, cookie, ua, credentials)| async move {
            let (effective_dest, action) = resolve_conflict_path(Path::new(&dest), policy);
            if action == "skip" {
                let len = tokio::fs::metadata(&effective_dest)
                    .await
                    .map(|m| m.len())
                    .unwrap_or(0);
                return json!({
                    "canonicalKey": key,
                    "sourceId": source_id,
                    "destFilePath": effective_dest.to_string_lossy(),
                    "state": "SKIPPED",
                    "downloadedBytes": len,
                    "totalBytes": len,
                });
            }
            let dest_str = effective_dest.to_string_lossy().into_owned();
            match execute_range_download_with_credentials(
                &media_url,
                &dest_str,
                referer.as_deref(),
                cookie.as_deref(),
                ua.as_deref(),
                &credentials,
            )
            .await
            {
                Ok((downloaded, total_bytes, resumed)) => json!({
                    "canonicalKey": key,
                    "sourceId": source_id,
                    "destFilePath": dest_str,
                    "state": "COMPLETED",
                    "downloadedBytes": downloaded,
                    "totalBytes": total_bytes,
                    "resumedFromPart": resumed,
                }),
                Err(err) => {
                    let part_len = std::fs::metadata(part_file_for(&dest_str))
                        .map(|m| m.len())
                        .unwrap_or(0);
                    json!({
                        "canonicalKey": key,
                        "sourceId": source_id,
                        "destFilePath": dest_str,
                        "state": "FAILED",
                        "downloadedBytes": part_len,
                        "errorMessage": err.to_string(),
                    })
                }
            }
        },
    ))
    .buffer_unordered(concurrency)
    .collect()
    .await;

    let mut completed = 0usize;
    let mut skipped = 0usize;
    let mut failed = 0usize;
    for res in &results {
        let key = res["canonicalKey"].as_str().unwrap_or("");
        let st = res["state"].as_str().unwrap_or("FAILED");
        let db_state = if st == "SKIPPED" { "COMPLETED" } else { st };
        let dl = res["downloadedBytes"].as_i64().unwrap_or(0);
        let tot = res["totalBytes"].as_i64().unwrap_or(dl);
        let err = res["errorMessage"].as_str();
        match st {
            "COMPLETED" => completed += 1,
            "SKIPPED" => skipped += 1,
            _ => failed += 1,
        }
        let dest_path = res["destFilePath"].as_str().unwrap_or("");
        let source_id = res["sourceId"].as_str().unwrap_or("");
        let ts = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_millis() as i64)
            .unwrap_or(0);
        let _ = local.with_conn(|c| {
            c.execute(
                "UPDATE ptilo_booru_downloads SET state = ?1, downloadedBytes = ?2, totalBytes = ?3, \
                 errorMessage = ?4, destFilePath = CASE WHEN ?6 != '' THEN ?6 ELSE destFilePath END, \
                 updatedAt = ?7 WHERE canonicalKey = ?5;",
                params![db_state, dl, tot, err, key, dest_path, ts],
            )
            .map_err(sql_err)?;
            if matches!(db_state, "COMPLETED" | "FAILED" | "CANCELLED") {
                let _ = crate::booru_download_and_diag::record_history_from_task_key(
                    c,
                    key,
                    ts,
                    None,
                    db_state == "COMPLETED",
                );
            }
            Ok(())
        });
        if matches!(st, "COMPLETED" | "SKIPPED") && !source_id.is_empty() && !dest_path.is_empty() {
            let work_id = key.split_once(':').map(|(_, id)| id).unwrap_or(key);
            if !work_id.is_empty()
                && let Some(layout) = freya_download_core::active_freya_layout()
            {
                let ext = freya_download_core::extract_extension(dest_path);
                let kind = freya_download_core::SharedMediaKind::from_extension(&ext);
                let slot = if kind == freya_download_core::SharedMediaKind::Video {
                    "video"
                } else {
                    "p0"
                };
                let _ = freya_download_core::register_asset(
                    &layout,
                    freya_download_core::RegisterAssetRequest {
                        source: source_id,
                        work_id,
                        slot,
                        variant: &ext,
                        kind,
                        format: &ext,
                        path: Path::new(dest_path),
                        source_url: None,
                    },
                );
            }
        }
    }

    Ok(json!({
        "total": total,
        "completed": completed,
        "skipped": skipped,
        "failed": failed,
        "concurrency": concurrency,
        "results": results,
    }))
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. WebView Challenge (Cloudflare/WAF) & Cookie/UA Session Sync
// ─────────────────────────────────────────────────────────────────────────────

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StoredSiteSession {
    pub source_id: String,
    pub cookie: String,
    pub user_agent: String,
    pub referer: String,
    pub clearance_cookies: Vec<String>,
    pub challenge_cleared: bool,
    pub updated_at_ms: i64,
    pub expires_at_ms: Option<i64>,
}

fn normalize_source_key(source_id: &str) -> String {
    source_id.trim().to_ascii_lowercase()
}

fn session_kv_key(source_id: &str) -> String {
    format!("{SESSION_KV_PREFIX}{}", normalize_source_key(source_id))
}

fn extract_clearance_cookie_names(cookie_header: &str) -> Vec<String> {
    const KNOWN: &[&str] = &[
        "cf_clearance",
        "__cf_bm",
        "cf_chl_2",
        "cf_chl_prog",
        "_dd_s",
        "PHPSESSID",
        "session",
    ];
    let mut found = Vec::new();
    for pair in cookie_header.split(';') {
        if let Some((k, _)) = pair.split_once('=') {
            let name = k.trim();
            if KNOWN.iter().any(|known| known.eq_ignore_ascii_case(name))
                && !found.iter().any(|x: &String| x.eq_ignore_ascii_case(name))
            {
                found.push(name.to_string());
            }
        }
    }
    found
}

pub fn save_site_session(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<StoredSiteSession, PtiloError> {
    let source_id = params
        .get("sourceId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing sourceId".into(),
        })?;
    let cookie = params
        .get("cookie")
        .or_else(|| params.get("cookieHeader"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .to_string();
    let user_agent = params
        .get("userAgent")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(DEFAULT_CHALLENGE_UA)
        .to_string();
    let referer = params
        .get("referer")
        .or_else(|| params.get("baseUrl"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .to_string();
    let ttl_secs = params.get("ttlSeconds").and_then(Value::as_i64);
    let expires_at_ms = params
        .get("expiresAtMs")
        .and_then(Value::as_i64)
        .or_else(|| ttl_secs.map(|s| now_ms + s * 1000));
    let clearance = extract_clearance_cookie_names(&cookie);
    let challenge_cleared = params
        .get("challengeCleared")
        .and_then(Value::as_bool)
        .unwrap_or_else(|| !cookie.is_empty());

    let session = StoredSiteSession {
        source_id: normalize_source_key(source_id),
        cookie,
        user_agent,
        referer,
        clearance_cookies: clearance,
        challenge_cleared,
        updated_at_ms: now_ms,
        expires_at_ms,
    };
    let encoded = serde_json::to_string(&session).map_err(|e| PtiloError::Internal {
        message: format!("serialize site session failed: {e}"),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
        params![session_kv_key(source_id), encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(session)
}

pub fn load_site_session(
    conn: &Connection,
    source_id: &str,
) -> Result<Option<StoredSiteSession>, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![session_kv_key(source_id)],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(raw.and_then(|s| serde_json::from_str::<StoredSiteSession>(&s).ok()))
}

pub fn clear_site_session(conn: &Connection, source_id: &str) -> Result<bool, PtiloError> {
    let affected = conn
        .execute(
            "DELETE FROM ptilo_settings_kv WHERE key = ?1;",
            params![session_kv_key(source_id)],
        )
        .map_err(sql_err)?;
    Ok(affected > 0)
}

pub fn list_site_sessions(conn: &Connection) -> Result<Vec<StoredSiteSession>, PtiloError> {
    let pattern = format!("{SESSION_KV_PREFIX}%");
    let mut stmt = conn
        .prepare("SELECT value FROM ptilo_settings_kv WHERE key LIKE ?1 ORDER BY updatedAt DESC;")
        .map_err(sql_err)?;
    let rows = stmt
        .query_map(params![pattern], |r| r.get::<_, String>(0))
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        if let Ok(raw) = r
            && let Ok(sess) = serde_json::from_str::<StoredSiteSession>(&raw)
        {
            out.push(sess);
        }
    }
    Ok(out)
}

/// Automatically merges persisted WebView cookie & User-Agent into caller credentials
/// whenever the caller did not explicitly override them.
pub fn merge_stored_session_into_credentials(
    conn: &Connection,
    source_id: &str,
    creds: &mut ExternalSiteCredentials,
) {
    if let Ok(Some(sess)) = load_site_session(conn, source_id) {
        if creds.cookie.trim().is_empty() && !sess.cookie.trim().is_empty() {
            creds.cookie = sess.cookie;
        }
        if creds.user_agent.trim().is_empty() && !sess.user_agent.trim().is_empty() {
            creds.user_agent = sess.user_agent;
        }
    }
}

pub fn build_web_challenge_plan(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let engine_raw = params
        .get("engine")
        .or_else(|| params.get("sourceId"))
        .and_then(Value::as_str)
        .unwrap_or("danbooru");
    let engine = ExternalSiteEngine::parse(engine_raw)?;
    let source_id = params
        .get("sourceId")
        .and_then(Value::as_str)
        .unwrap_or(engine_raw);
    let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
    let effective_base = if base_url.trim().is_empty() {
        engine.default_base_url(source_id)
    } else {
        base_url.trim().trim_end_matches('/').to_string()
    };
    let existing = load_site_session(conn, source_id)?;
    let session_expired = existing
        .as_ref()
        .and_then(|s| s.expires_at_ms)
        .is_some_and(|exp| exp <= now_ms);
    let has_active_session = existing
        .as_ref()
        .is_some_and(|s| !s.cookie.trim().is_empty() && !session_expired);

    Ok(json!({
        "sourceId": source_id,
        "engine": engine,
        "challengeUrl": effective_base,
        "recommendedUserAgent": DEFAULT_CHALLENGE_UA,
        "expectedClearanceCookies": ["cf_clearance", "__cf_bm"],
        "hasActiveSession": has_active_session,
        "sessionExpired": session_expired,
        "currentSession": existing,
    }))
}

/// Synchronous local/SQLite dispatch for Wave 4 RPCs.
pub fn try_dispatch_wave4_local(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "booru.web_links" => {
            let engine_raw = params
                .get("engine")
                .or_else(|| params.get("sourceId"))
                .and_then(Value::as_str)
                .unwrap_or("danbooru");
            let engine = ExternalSiteEngine::parse(engine_raw)?;
            let source_id = params
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or(engine_raw);
            let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
            let data = web_links::build_canonical_web_links(
                engine,
                source_id,
                base_url,
                params.get("postId").and_then(Value::as_str),
                params.get("tag").and_then(Value::as_str),
                params.get("artist").and_then(Value::as_str),
                params.get("creatorService").and_then(Value::as_str),
            );
            json!({ "ok": true, "data": data })
        }
        "booru_download.plan_bulk" => {
            let data = plan_bulk_downloads(params)?;
            json!({ "ok": true, "data": data })
        }
        "booru.session.save" => {
            let session = save_site_session(conn, params, now_ms)?;
            json!({ "ok": true, "data": session })
        }
        "booru.session.get" => {
            let source_id = params.get("sourceId").and_then(Value::as_str).unwrap_or("");
            let session = load_site_session(conn, source_id)?;
            json!({ "ok": true, "data": { "sourceId": source_id, "session": session } })
        }
        "booru.session.clear" => {
            let source_id = params.get("sourceId").and_then(Value::as_str).unwrap_or("");
            let cleared = clear_site_session(conn, source_id)?;
            json!({ "ok": true, "data": { "sourceId": source_id, "cleared": cleared } })
        }
        "booru.session.list" => {
            let items = list_site_sessions(conn)?;
            json!({ "ok": true, "data": { "count": items.len(), "items": items } })
        }
        "booru.challenge_plan" => {
            let data = build_web_challenge_plan(conn, params, now_ms)?;
            json!({ "ok": true, "data": data })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn setup_mem_db() -> Connection {
        let conn = Connection::open_in_memory().expect("mem db");
        conn.execute_batch(
            "CREATE TABLE ptilo_settings_kv (
                key TEXT NOT NULL PRIMARY KEY,
                value TEXT NOT NULL,
                updatedAt INTEGER NOT NULL
            );",
        )
        .expect("schema");
        conn
    }

    #[test]
    fn template_rendering_and_bulk_plan_sanitize_paths() {
        let ctx = BulkTemplateContext {
            source: "booru.danbooru".into(),
            artist: "a/b:c*artist".into(),
            id: "12345".into(),
            md5: "deadbeef".into(),
            rating: "s".into(),
            title: "Hello <World>".into(),
            page: "0".into(),
            ext: "png".into(),
        };
        let rel = render_filename_template("{source}/{artist}/{id}_{title}.{ext}", &ctx);
        assert_eq!(
            rel.to_string_lossy(),
            "booru.danbooru/a_b_c_artist/12345_Hello__World.png"
        );

        let plan = plan_bulk_downloads(&json!({
            "rootDir": "/tmp/venire_bulk_test_nonexistent",
            "template": "{source}/{id}.{ext}",
            "conflictPolicy": "rename",
            "items": [
                { "sourceId": "booru.danbooru", "nativeId": "100", "mediaUrl": "https://cdn.example/100.png" },
                { "sourceId": "booru.danbooru", "nativeId": "101", "mediaUrl": "https://cdn.example/101.webp" }
            ]
        }))
        .expect("plan");
        assert_eq!(plan["summary"]["total"], 2);
        assert_eq!(plan["summary"]["toDownload"], 2);
        assert_eq!(
            plan["items"][0]["destFilePath"],
            "/tmp/venire_bulk_test_nonexistent/booru.danbooru/100.png"
        );
    }

    #[test]
    fn site_session_save_get_merge_and_challenge_plan_work() {
        let conn = setup_mem_db();
        let saved = save_site_session(
            &conn,
            &json!({
                "sourceId": "booru.danbooru",
                "cookie": "cf_clearance=abc123; session=xyz",
                "userAgent": "Custom-UA/2.0",
                "ttlSeconds": 3600
            }),
            1_000_000,
        )
        .expect("save");
        assert!(saved.challenge_cleared);
        assert_eq!(saved.clearance_cookies, vec!["cf_clearance", "session"]);

        let mut creds = ExternalSiteCredentials::default();
        merge_stored_session_into_credentials(&conn, "booru.danbooru", &mut creds);
        assert_eq!(creds.cookie, "cf_clearance=abc123; session=xyz");
        assert_eq!(creds.user_agent, "Custom-UA/2.0");

        let plan = build_web_challenge_plan(
            &conn,
            &json!({ "engine": "danbooru", "sourceId": "booru.danbooru" }),
            1_000_500,
        )
        .expect("challenge plan");
        assert_eq!(plan["hasActiveSession"], true);
        assert_eq!(plan["sessionExpired"], false);

        assert!(clear_site_session(&conn, "booru.danbooru").expect("clear"));
        assert!(
            load_site_session(&conn, "booru.danbooru")
                .expect("get")
                .is_none()
        );
    }
}
