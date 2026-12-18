use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

/// SQLite tables for:
/// 1. Per-source isolated search history & pinned searches (Ptilo `d8bc2dcf5`)
/// 2. Per-source search entry & history visibility overrides (Ptilo `d8bc2dcf5`)
/// 3. Cross-source local site bookmarks (Ptilo `d2910f781`)
pub const SOURCE_AND_SEARCH_TABLES_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_search_history_by_provider (
    providerId TEXT NOT NULL,
    term TEXT NOT NULL,
    isPinned INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL,
    PRIMARY KEY(providerId, term, isPinned)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_search_hist_provider
    ON ptilo_search_history_by_provider(providerId, isPinned, updatedAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_provider_visibility (
    providerId TEXT NOT NULL PRIMARY KEY,
    entryMode TEXT NOT NULL DEFAULT 'follow_workspace',
    historyMode TEXT NOT NULL DEFAULT 'follow_workspace',
    updatedAt INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS ptilo_local_source_bookmarks (
    canonicalKey TEXT NOT NULL PRIMARY KEY,
    sourceId TEXT NOT NULL,
    nativeId TEXT NOT NULL,
    sourceDisplayName TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    authorName TEXT NOT NULL DEFAULT '',
    authorTag TEXT NOT NULL DEFAULT '',
    width INTEGER NOT NULL DEFAULT 1000,
    height INTEGER NOT NULL DEFAULT 1000,
    pageCount INTEGER NOT NULL DEFAULT 1,
    previewUrl TEXT NOT NULL DEFAULT '',
    pageUrlsJson TEXT NOT NULL DEFAULT '[]',
    tagsJson TEXT NOT NULL DEFAULT '[]',
    rating TEXT NOT NULL DEFAULT 'UNKNOWN',
    score INTEGER NOT NULL DEFAULT 0,
    favoriteCount INTEGER NOT NULL DEFAULT 0,
    sourceUrl TEXT,
    mediaType TEXT NOT NULL DEFAULT 'illust',
    mediaHeadersJson TEXT NOT NULL DEFAULT '{}',
    savedAt INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ptilo_local_src_bm_source
    ON ptilo_local_source_bookmarks(sourceId, savedAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_local_source_follows (
    canonicalKey TEXT NOT NULL PRIMARY KEY,
    sourceId TEXT NOT NULL,
    engine TEXT NOT NULL DEFAULT '',
    service TEXT NOT NULL DEFAULT '',
    artistId TEXT NOT NULL,
    artistName TEXT NOT NULL DEFAULT '',
    avatarUrl TEXT NOT NULL DEFAULT '',
    followedAt INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ptilo_local_src_follow_source
    ON ptilo_local_source_follows(sourceId, followedAt DESC);
"#;

const VIDEO_EXTS: &[&str] = &["mp4", "webm", "mov", "mkv", "m4v", "ogv"];
const GIF_EXTS: &[&str] = &["gif", "apng"];
const VIDEO_TAGS: &[&str] = &[
    "video",
    "webm",
    "mp4",
    "sound",
    "has_sound",
    "video_with_sound",
];
const GIF_TAGS: &[&str] = &[
    "animated_gif",
    "gif",
    "ugoira",
    "animated_png",
    "apng",
    "animated_webp",
];

/// Classifies an artwork JSON object into `"image"`, `"animated_gif"`, or `"video"`
/// (1:1 Rust port of Ptilo `4d3f3d1fa` `ArtworkMediaFilterSupport.classify`).
pub fn classify_media_kind(artwork: &Value) -> &'static str {
    if let Some(ext_meta) = artwork.get("extMetadata").and_then(Value::as_object) {
        let meta_type = ext_meta
            .get("type")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_ascii_lowercase();
        if meta_type == "ugoira" {
            return "animated_gif";
        }
        if meta_type == "video" {
            return "video";
        }
        let meta_ext = ext_meta
            .get("ext")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .trim_start_matches('.')
            .to_ascii_lowercase();
        if VIDEO_EXTS.contains(&meta_ext.as_str()) {
            return "video";
        }
        if GIF_EXTS.contains(&meta_ext.as_str()) {
            return "animated_gif";
        }
    }

    let media_type = artwork
        .get("mediaType")
        .or_else(|| artwork.get("type"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .to_ascii_lowercase();
    if media_type == "ugoira" {
        return "animated_gif";
    }
    if media_type == "video" {
        return "video";
    }

    let mut url_exts: Vec<String> = Vec::new();
    if let Some(assets) = artwork.get("mediaAssets").and_then(Value::as_array) {
        for asset in assets {
            let mime = asset
                .get("mimeType")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim()
                .to_ascii_lowercase();
            if mime.starts_with("video/") {
                return "video";
            }
            if mime == "image/gif" || mime == "image/apng" {
                return "animated_gif";
            }
            if let Some(ext) = asset
                .get("url")
                .and_then(Value::as_str)
                .and_then(extract_url_ext)
            {
                url_exts.push(ext);
            }
        }
    }
    for key in ["previewUrl", "originalUrl", "imageUrl"] {
        if let Some(ext) = artwork
            .get(key)
            .and_then(Value::as_str)
            .and_then(extract_url_ext)
        {
            url_exts.push(ext);
        }
    }
    if url_exts.iter().any(|e| VIDEO_EXTS.contains(&e.as_str())) {
        return "video";
    }
    if url_exts.iter().any(|e| GIF_EXTS.contains(&e.as_str())) {
        return "animated_gif";
    }

    let mut tag_names: Vec<String> = Vec::new();
    if let Some(tags) = artwork.get("tags").and_then(Value::as_array) {
        for t in tags {
            if let Some(s) = t.as_str() {
                tag_names.push(s.trim().to_ascii_lowercase());
            } else if let Some(s) = t.get("name").and_then(Value::as_str) {
                tag_names.push(s.trim().to_ascii_lowercase());
            }
        }
    }
    if tag_names.iter().any(|t| VIDEO_TAGS.contains(&t.as_str())) {
        return "video";
    }
    if tag_names.iter().any(|t| GIF_TAGS.contains(&t.as_str())) {
        return "animated_gif";
    }
    if tag_names.iter().any(|t| t == "animated") && url_exts.iter().any(|e| e == "webp") {
        return "animated_gif";
    }
    "image"
}

/// Translates media filter into native Booru/Pixiv remote query tokens and warnings.
pub fn translate_media_filter(engine: Option<&str>, site_name: &str, filter: &str) -> Value {
    let f = filter.trim().to_ascii_lowercase();
    if f.is_empty() || f == "all" {
        return json!({ "remoteTokens": [], "supportedBySite": true, "warning": Value::Null });
    }
    let eng = engine.map(|e| e.trim().to_ascii_lowercase());
    match eng.as_deref() {
        Some("danbooru_v2" | "danbooru") => match f.as_str() {
            "video" => {
                json!({ "remoteTokens": ["filetype:mp4,webm"], "supportedBySite": true, "warning": Value::Null })
            }
            "animated_gif" | "gif" => {
                json!({ "remoteTokens": ["filetype:gif"], "supportedBySite": true, "warning": Value::Null })
            }
            "image" => {
                json!({ "remoteTokens": ["-video", "-animated_gif"], "supportedBySite": true, "warning": Value::Null })
            }
            _ => json!({ "remoteTokens": [], "supportedBySite": true, "warning": Value::Null }),
        },
        Some("e621") => match f.as_str() {
            "video" => {
                json!({ "remoteTokens": ["type:webm,mp4"], "supportedBySite": true, "warning": Value::Null })
            }
            "animated_gif" | "gif" => {
                json!({ "remoteTokens": ["type:gif"], "supportedBySite": true, "warning": Value::Null })
            }
            "image" => {
                json!({ "remoteTokens": ["-animated"], "supportedBySite": true, "warning": Value::Null })
            }
            _ => json!({ "remoteTokens": [], "supportedBySite": true, "warning": Value::Null }),
        },
        Some("gelbooru_dapi" | "gelbooru") => match f.as_str() {
            "video" => {
                json!({ "remoteTokens": ["video"], "supportedBySite": true, "warning": Value::Null })
            }
            "animated_gif" | "gif" => {
                json!({ "remoteTokens": ["animated_gif"], "supportedBySite": true, "warning": Value::Null })
            }
            "image" => {
                json!({ "remoteTokens": ["-video", "-animated_gif"], "supportedBySite": true, "warning": Value::Null })
            }
            _ => json!({ "remoteTokens": [], "supportedBySite": true, "warning": Value::Null }),
        },
        Some("moebooru") => match f.as_str() {
            "video" => json!({
                "remoteTokens": [],
                "supportedBySite": true,
                "warning": format!("{site_name}（Moebooru）以静态图为主，已按本地视频格式尝试筛选")
            }),
            "animated_gif" | "gif" => json!({
                "remoteTokens": ["animated"],
                "supportedBySite": true,
                "warning": format!("{site_name} 已结合 animated 标签与本地动图识别过滤")
            }),
            _ => json!({ "remoteTokens": [], "supportedBySite": true, "warning": Value::Null }),
        },
        Some("anime_pictures") => match f.as_str() {
            "video" => json!({
                "remoteTokens": [],
                "supportedBySite": false,
                "warning": format!("{site_name}（Anime-Pictures）仅收录图片与动图，不支持视频筛选")
            }),
            _ => json!({ "remoteTokens": [], "supportedBySite": true, "warning": Value::Null }),
        },
        Some("wallhaven") => match f.as_str() {
            "video" | "animated_gif" | "gif" => json!({
                "remoteTokens": [],
                "supportedBySite": false,
                "warning": format!("{site_name}（Wallhaven）仅收录静态壁纸，不支持动图或视频筛选")
            }),
            _ => json!({ "remoteTokens": [], "supportedBySite": true, "warning": Value::Null }),
        },
        Some("pawchive" | "pawarchive" | "kemono" | "coomer" | "creator_archive") => json!({
            "remoteTokens": [],
            "supportedBySite": true,
            "warning": format!("{site_name} 已按附件与扩展名在本地完成媒体类型筛选")
        }),
        _ => match f.as_str() {
            "video" => json!({
                "remoteTokens": [],
                "supportedBySite": false,
                "warning": "Pixiv 仅支持插画与动图（Ugoira），不包含 MP4/WebM 视频"
            }),
            "animated_gif" | "gif" => json!({
                "remoteTokens": [],
                "supportedBySite": true,
                "warning": "Pixiv 已在结果中筛选动图（Ugoira）作品"
            }),
            _ => json!({ "remoteTokens": [], "supportedBySite": true, "warning": Value::Null }),
        },
    }
}

pub fn infer_mime_from_url_or_ext(url: Option<&str>, ext: Option<&str>) -> String {
    let resolved = ext
        .map(|s| s.trim().trim_start_matches('.').to_ascii_lowercase())
        .filter(|s| !s.is_empty())
        .or_else(|| url.and_then(extract_url_ext));
    match resolved.as_deref() {
        None => String::new(),
        Some("mp4" | "m4v") => "video/mp4".into(),
        Some("webm") => "video/webm".into(),
        Some("mov") => "video/quicktime".into(),
        Some("mkv") => "video/x-matroska".into(),
        Some("ogv") => "video/ogg".into(),
        Some("gif") => "image/gif".into(),
        Some("png") => "image/png".into(),
        Some("webp") => "image/webp".into(),
        Some("jpg" | "jpeg") => "image/jpeg".into(),
        Some(other) => format!("image/{other}"),
    }
}

pub fn try_dispatch_source_and_search(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        // ── Per-Source Search History & Pinned Searches (d8bc2dcf5) ──
        "search.history.list" => {
            let provider = provider_id(params);
            let history = load_terms(conn, &provider, false)?;
            let pinned = load_terms(conn, &provider, true)?;
            let history_entries = load_term_entries(conn, &provider, false)?;
            let pinned_entries = load_term_entries(conn, &provider, true)?;
            json!({ "ok": true, "data": { "providerId": provider, "history": history, "pinned": pinned, "historyEntries": history_entries, "pinnedEntries": pinned_entries } })
        }
        "search.history.record" => {
            let provider = provider_id(params);
            let term = params
                .get("term")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let max_items = params
                .get("maxPerProvider")
                .and_then(Value::as_u64)
                .unwrap_or(20) as usize;
            if !term.is_empty() {
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_search_history_by_provider \
                     (providerId, term, isPinned, updatedAt) VALUES (?1, ?2, 0, ?3);",
                    params![provider, term, now_ms],
                )
                .map_err(sql_err)?;
                trim_provider_terms(conn, &provider, false, max_items)?;
            }
            let history = load_terms(conn, &provider, false)?;
            let history_entries = load_term_entries(conn, &provider, false)?;
            json!({ "ok": true, "data": { "providerId": provider, "history": history, "historyEntries": history_entries } })
        }
        "search.history.remove" => {
            let provider = provider_id(params);
            let term = params.get("term").and_then(Value::as_str).unwrap_or("");
            conn.execute(
                "DELETE FROM ptilo_search_history_by_provider WHERE providerId = ?1 AND term = ?2 AND isPinned = 0;",
                params![provider, term],
            )
            .map_err(sql_err)?;
            let history = load_terms(conn, &provider, false)?;
            let history_entries = load_term_entries(conn, &provider, false)?;
            json!({ "ok": true, "data": { "providerId": provider, "history": history, "historyEntries": history_entries } })
        }
        "search.history.clear" => {
            if let Some(pid) = params
                .get("providerId")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
            {
                conn.execute(
                    "DELETE FROM ptilo_search_history_by_provider WHERE providerId = ?1 AND isPinned = 0;",
                    params![pid],
                )
                .map_err(sql_err)?;
            } else {
                conn.execute(
                    "DELETE FROM ptilo_search_history_by_provider WHERE isPinned = 0;",
                    [],
                )
                .map_err(sql_err)?;
            }
            json!({ "ok": true, "data": { "cleared": true } })
        }
        "search.history.pin_toggle" => {
            let provider = provider_id(params);
            let term = params
                .get("term")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let max_pinned = params
                .get("maxPerProvider")
                .and_then(Value::as_u64)
                .unwrap_or(16) as usize;
            let mut is_pinned = false;
            if !term.is_empty() {
                let exists: i64 = conn
                    .query_row(
                        "SELECT COUNT(*) FROM ptilo_search_history_by_provider \
                         WHERE providerId = ?1 AND term = ?2 AND isPinned = 1;",
                        params![provider, term],
                        |r| r.get(0),
                    )
                    .map_err(sql_err)?;
                if exists > 0 {
                    conn.execute(
                        "DELETE FROM ptilo_search_history_by_provider \
                         WHERE providerId = ?1 AND term = ?2 AND isPinned = 1;",
                        params![provider, term],
                    )
                    .map_err(sql_err)?;
                } else {
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_search_history_by_provider \
                         (providerId, term, isPinned, updatedAt) VALUES (?1, ?2, 1, ?3);",
                        params![provider, term, now_ms],
                    )
                    .map_err(sql_err)?;
                    trim_provider_terms(conn, &provider, true, max_pinned)?;
                    is_pinned = true;
                }
            }
            let pinned = load_terms(conn, &provider, true)?;
            let pinned_entries = load_term_entries(conn, &provider, true)?;
            json!({ "ok": true, "data": { "providerId": provider, "pinned": pinned, "pinnedEntries": pinned_entries, "isPinned": is_pinned } })
        }

        // ── Provider Search Entry & History Visibility (d8bc2dcf5) ──
        "search.visibility.get" => {
            let mut stmt = conn
                .prepare(
                    "SELECT providerId, entryMode, historyMode FROM ptilo_provider_visibility;",
                )
                .map_err(sql_err)?;
            let mut entry = serde_json::Map::new();
            let mut history = serde_json::Map::new();
            for row in stmt
                .query_map([], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, String>(2)?,
                    ))
                })
                .map_err(sql_err)?
            {
                let (pid, em, hm) = row.map_err(sql_err)?;
                if em != "follow_workspace" {
                    entry.insert(pid.clone(), Value::String(em));
                }
                if hm != "follow_workspace" {
                    history.insert(pid, Value::String(hm));
                }
            }
            json!({ "ok": true, "data": { "entryVisibility": entry, "historyVisibility": history } })
        }
        "search.visibility.set" => {
            let pid = provider_id(params);
            let existing: Option<(String, String)> = conn
                .query_row(
                    "SELECT entryMode, historyMode FROM ptilo_provider_visibility WHERE providerId = ?1;",
                    params![pid],
                    |r| Ok((r.get(0)?, r.get(1)?)),
                )
                .optional()
                .map_err(sql_err)?;
            let (mut em, mut hm) =
                existing.unwrap_or_else(|| ("follow_workspace".into(), "follow_workspace".into()));
            if let Some(m) = params.get("entryMode").and_then(Value::as_str) {
                em = normalize_visibility_mode(m).into();
            }
            if let Some(m) = params.get("historyMode").and_then(Value::as_str) {
                hm = normalize_visibility_mode(m).into();
            }
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_provider_visibility (providerId, entryMode, historyMode, updatedAt) \
                 VALUES (?1, ?2, ?3, ?4);",
                params![pid, em, hm, now_ms],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "providerId": pid, "entryMode": em, "historyMode": hm } })
        }
        "search.visibility.resolve" => {
            let pid = provider_id(params);
            let in_ws = params
                .get("inWorkspace")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let row: Option<(String, String)> = conn
                .query_row(
                    "SELECT entryMode, historyMode FROM ptilo_provider_visibility WHERE providerId = ?1;",
                    params![pid],
                    |r| Ok((r.get(0)?, r.get(1)?)),
                )
                .optional()
                .map_err(sql_err)?;
            let (em, hm) =
                row.unwrap_or_else(|| ("follow_workspace".into(), "follow_workspace".into()));
            json!({
                "ok": true,
                "data": {
                    "providerId": pid,
                    "entryVisible": resolve_vis(&em, in_ws),
                    "historyVisible": resolve_vis(&hm, in_ws),
                }
            })
        }

        // ── Cross-Source Media Type Classification & Filter Translation (4d3f3d1fa) ──
        "source.media.classify" => {
            let artwork = params.get("artwork").unwrap_or(params);
            let kind = classify_media_kind(artwork);
            let mime = infer_mime_from_url_or_ext(
                artwork
                    .get("url")
                    .or_else(|| artwork.get("previewUrl"))
                    .and_then(Value::as_str),
                artwork.get("ext").and_then(Value::as_str),
            );
            json!({ "ok": true, "data": { "kind": kind, "inferredMime": mime } })
        }
        "source.media.filter" => {
            let filter = params
                .get("filter")
                .and_then(Value::as_str)
                .unwrap_or("all")
                .to_ascii_lowercase();
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let filtered: Vec<Value> = if filter == "all" || filter.is_empty() {
                items
            } else {
                let target = if filter == "gif" {
                    "animated_gif"
                } else {
                    filter.as_str()
                };
                items
                    .into_iter()
                    .filter(|a| classify_media_kind(a) == target)
                    .collect()
            };
            json!({ "ok": true, "data": { "filter": filter, "count": filtered.len(), "items": filtered } })
        }
        "source.media.translate_query" => {
            let engine = params.get("engine").and_then(Value::as_str);
            let site_name = params
                .get("siteDisplayName")
                .and_then(Value::as_str)
                .unwrap_or("Source");
            let filter = params
                .get("filter")
                .and_then(Value::as_str)
                .unwrap_or("all");
            let data = translate_media_filter(engine, site_name, filter);
            json!({ "ok": true, "data": data })
        }

        // ── Cross-Source Local Site Bookmarks (d2910f781) ──
        "source_bookmark.list" => {
            let items = list_local_source_bookmarks(conn, params)?;
            json!({ "ok": true, "data": { "count": items.len(), "items": items } })
        }
        "source_bookmark.add" => {
            let key = upsert_local_source_bookmark(conn, params, now_ms)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "bookmarked": true } })
        }
        "source_bookmark.remove" => {
            let key = resolve_canonical_key(params)?;
            conn.execute(
                "DELETE FROM ptilo_local_source_bookmarks WHERE canonicalKey = ?1;",
                params![key],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "bookmarked": false } })
        }
        "source_bookmark.toggle" => {
            let key = resolve_canonical_key(params)?;
            let exists: i64 = conn
                .query_row(
                    "SELECT COUNT(*) FROM ptilo_local_source_bookmarks WHERE canonicalKey = ?1;",
                    params![key],
                    |r| r.get(0),
                )
                .map_err(sql_err)?;
            let bookmarked = if exists > 0 {
                conn.execute(
                    "DELETE FROM ptilo_local_source_bookmarks WHERE canonicalKey = ?1;",
                    params![key],
                )
                .map_err(sql_err)?;
                false
            } else {
                upsert_local_source_bookmark(conn, params, now_ms)?;
                true
            };
            json!({ "ok": true, "data": { "canonicalKey": key, "bookmarked": bookmarked } })
        }
        "source_bookmark.status" => {
            let key = resolve_canonical_key(params)?;
            let exists: i64 = conn
                .query_row(
                    "SELECT COUNT(*) FROM ptilo_local_source_bookmarks WHERE canonicalKey = ?1;",
                    params![key],
                    |r| r.get(0),
                )
                .map_err(sql_err)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "bookmarked": exists > 0 } })
        }
        "source_bookmark.export" => {
            let items = list_local_source_bookmarks(conn, &json!({}))?;
            let doc = json!({ "version": 1, "items": items });
            let serialized =
                serde_json::to_string_pretty(&doc).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?;
            json!({ "ok": true, "data": { "count": items.len(), "json": serialized } })
        }
        "source_bookmark.import" => {
            let raw = params.get("json").and_then(Value::as_str).unwrap_or("");
            let parsed: Value =
                serde_json::from_str(raw).map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid bookmark json: {e}"),
                })?;
            let list = parsed
                .get("items")
                .and_then(Value::as_array)
                .or_else(|| parsed.as_array())
                .cloned()
                .unwrap_or_default();
            let mut imported = 0usize;
            for item in &list {
                if upsert_local_source_bookmark(conn, item, now_ms).is_ok() {
                    imported += 1;
                }
            }
            json!({ "ok": true, "data": { "importedCount": imported } })
        }

        // ── Cross-Source Local Artist Follows ──
        "source_follow.list" => {
            let items = list_local_source_follows(conn, params)?;
            json!({ "ok": true, "data": { "count": items.len(), "items": items } })
        }
        "source_follow.add" => {
            let key = upsert_local_source_follow(conn, params, now_ms)?;
            if let Ok(primary) = crate::artist_identity::parse_workspace_id(&key) {
                let name = params
                    .get("artistName")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let (mut patch, pids) =
                    crate::artist_identity::store::collect_platform_ids_from_params(
                        params, &primary,
                    );
                if patch.avatar_url.is_empty()
                    && let Some(av) = params.get("avatarUrl").and_then(Value::as_str)
                {
                    patch.avatar_url = av.trim().to_string();
                }
                let _ = crate::artist_identity::store::upsert_artist_identity(
                    conn, &primary, name, &patch, &pids, false, false, now_ms,
                );
            }
            json!({ "ok": true, "data": { "canonicalKey": key, "following": true } })
        }
        "source_follow.remove" => {
            let key = remove_local_source_follow(conn, params)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "following": false } })
        }
        "source_follow.status" => {
            let key = resolve_follow_canonical_key(params)?;
            let exists: i64 = conn
                .query_row(
                    "SELECT COUNT(*) FROM ptilo_local_source_follows WHERE canonicalKey = ?1;",
                    params![key],
                    |r| r.get(0),
                )
                .map_err(sql_err)?;
            json!({ "ok": true, "data": { "canonicalKey": key, "following": exists > 0 } })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn provider_id(params: &Value) -> String {
    params
        .get("providerId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("pixiv")
        .to_string()
}

fn load_terms(conn: &Connection, provider: &str, pinned: bool) -> Result<Vec<String>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT term FROM ptilo_search_history_by_provider \
             WHERE providerId = ?1 AND isPinned = ?2 ORDER BY updatedAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map(params![provider, i32::from(pinned)], |r| {
            r.get::<_, String>(0)
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r.map_err(sql_err)?);
    }
    Ok(out)
}

fn load_term_entries(
    conn: &Connection,
    provider: &str,
    pinned: bool,
) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT term, updatedAt FROM ptilo_search_history_by_provider \
             WHERE providerId = ?1 AND isPinned = ?2 ORDER BY updatedAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map(params![provider, i32::from(pinned)], |r| {
            Ok((r.get::<_, String>(0)?, r.get::<_, i64>(1)?))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        let (term, updated_at) = r.map_err(sql_err)?;
        out.push(json!({ "term": term, "updatedAt": updated_at }));
    }
    Ok(out)
}

fn trim_provider_terms(
    conn: &Connection,
    provider: &str,
    pinned: bool,
    max_items: usize,
) -> Result<(), PtiloError> {
    conn.execute(
        "DELETE FROM ptilo_search_history_by_provider \
         WHERE providerId = ?1 AND isPinned = ?2 AND term NOT IN ( \
           SELECT term FROM ptilo_search_history_by_provider \
           WHERE providerId = ?1 AND isPinned = ?2 ORDER BY updatedAt DESC LIMIT ?3 \
         );",
        params![provider, i32::from(pinned), max_items as i64],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn normalize_visibility_mode(raw: &str) -> &'static str {
    match raw.trim().to_ascii_lowercase().as_str() {
        "force_show" => "force_show",
        "force_hide" => "force_hide",
        _ => "follow_workspace",
    }
}

fn resolve_vis(mode: &str, in_workspace: bool) -> bool {
    match mode {
        "force_show" => true,
        "force_hide" => false,
        _ => in_workspace,
    }
}

fn resolve_canonical_key(params: &Value) -> Result<String, PtiloError> {
    if let Some(k) = params
        .get("canonicalKey")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
    {
        return Ok(k.trim().to_string());
    }
    let src = params
        .get("sourceId")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let nid = params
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

/// Merge account favorites without replacing existing local bookmark metadata.
pub(crate) fn insert_new_source_bookmarks(
    conn: &Connection,
    items: &[Value],
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let transaction = conn.unchecked_transaction().map_err(sql_err)?;
    let mut added = 0;
    {
        let mut exists = transaction
            .prepare_cached(
                "SELECT EXISTS(SELECT 1 FROM ptilo_local_source_bookmarks WHERE canonicalKey = ?1)",
            )
            .map_err(sql_err)?;
        for item in items {
            let key = resolve_canonical_key(item)?;
            if !exists
                .query_row([key], |row| row.get::<_, bool>(0))
                .map_err(sql_err)?
            {
                upsert_local_source_bookmark(&transaction, item, now_ms)?;
                added += 1;
            }
        }
    }
    transaction.commit().map_err(sql_err)?;
    Ok(added)
}

pub(crate) fn remove_local_source_bookmark(
    conn: &Connection,
    params: &Value,
) -> Result<String, PtiloError> {
    let key = resolve_canonical_key(params)?;
    conn.execute(
        "DELETE FROM ptilo_local_source_bookmarks WHERE canonicalKey = ?1;",
        params![key],
    )
    .map_err(sql_err)?;
    Ok(key)
}

pub(crate) fn upsert_local_source_bookmark(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<String, PtiloError> {
    let key = resolve_canonical_key(params)?;
    let (src_default, nid_default) = key.split_once(':').unwrap_or(("external", key.as_str()));
    let source_id = params
        .get("sourceId")
        .and_then(Value::as_str)
        .unwrap_or(src_default);
    let native_id = params
        .get("nativeId")
        .and_then(Value::as_str)
        .unwrap_or(nid_default);
    let display = params
        .get("sourceDisplayName")
        .and_then(Value::as_str)
        .unwrap_or(source_id);
    let title = params.get("title").and_then(Value::as_str).unwrap_or("");
    let author = params
        .get("authorName")
        .and_then(Value::as_str)
        .unwrap_or("");
    let author_tag = params
        .get("authorTag")
        .and_then(Value::as_str)
        .unwrap_or("");
    let width = params.get("width").and_then(Value::as_i64).unwrap_or(1000);
    let height = params.get("height").and_then(Value::as_i64).unwrap_or(1000);
    let page_count = params.get("pageCount").and_then(Value::as_i64).unwrap_or(1);
    let preview_url = params
        .get("previewUrl")
        .and_then(Value::as_str)
        .unwrap_or("");
    let page_urls = serde_json::to_string(params.get("pageUrls").unwrap_or(&json!([])))
        .unwrap_or_else(|_| "[]".into());
    let tags = serde_json::to_string(params.get("tags").unwrap_or(&json!([])))
        .unwrap_or_else(|_| "[]".into());
    let rating = params
        .get("rating")
        .and_then(Value::as_str)
        .unwrap_or("UNKNOWN");
    let score = params.get("score").and_then(Value::as_i64).unwrap_or(0);
    let fav = params
        .get("favoriteCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let source_url = params.get("sourceUrl").and_then(Value::as_str);
    let media_type = params
        .get("mediaType")
        .and_then(Value::as_str)
        .unwrap_or("illust");
    let headers = serde_json::to_string(params.get("mediaHeaders").unwrap_or(&json!({})))
        .unwrap_or_else(|_| "{}".into());
    let saved_at = params
        .get("savedAtEpochMs")
        .and_then(Value::as_i64)
        .unwrap_or(now_ms);

    conn.execute(
        "INSERT OR REPLACE INTO ptilo_local_source_bookmarks \
         (canonicalKey, sourceId, nativeId, sourceDisplayName, title, authorName, authorTag, \
          width, height, pageCount, previewUrl, pageUrlsJson, tagsJson, rating, score, \
          favoriteCount, sourceUrl, mediaType, mediaHeadersJson, savedAt) \
         VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17,?18,?19,?20);",
        params![
            key,
            source_id,
            native_id,
            display,
            title,
            author,
            author_tag,
            width,
            height,
            page_count,
            preview_url,
            page_urls,
            tags,
            rating,
            score,
            fav,
            source_url,
            media_type,
            headers,
            saved_at
        ],
    )
    .map_err(sql_err)?;
    Ok(key)
}

fn list_local_source_bookmarks(
    conn: &Connection,
    params: &Value,
) -> Result<Vec<Value>, PtiloError> {
    let src_filter = params
        .get("sourceId")
        .and_then(Value::as_str)
        .map(normalize_source_filter_key)
        .filter(|s| !s.is_empty());
    let query_filter = params
        .get("query")
        .and_then(Value::as_str)
        .map(|s| s.trim().to_lowercase())
        .filter(|s| !s.is_empty());
    let media_filter = params
        .get("mediaType")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty() && *s != "all");
    let rating_filter = params
        .get("rating")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty() && *s != "all");

    let mut stmt = conn
        .prepare(
            "SELECT canonicalKey, sourceId, nativeId, sourceDisplayName, title, authorName, authorTag, \
                    width, height, pageCount, previewUrl, pageUrlsJson, tagsJson, rating, score, \
                    favoriteCount, sourceUrl, mediaType, mediaHeadersJson, savedAt \
             FROM ptilo_local_source_bookmarks ORDER BY savedAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            let page_urls: Value =
                serde_json::from_str(&r.get::<_, String>(11)?).unwrap_or_else(|_| json!([]));
            let tags: Value =
                serde_json::from_str(&r.get::<_, String>(12)?).unwrap_or_else(|_| json!([]));
            let headers: Value =
                serde_json::from_str(&r.get::<_, String>(18)?).unwrap_or_else(|_| json!({}));
            Ok(json!({
                "canonicalKey": r.get::<_, String>(0)?,
                "sourceId": r.get::<_, String>(1)?,
                "nativeId": r.get::<_, String>(2)?,
                "sourceDisplayName": r.get::<_, String>(3)?,
                "title": r.get::<_, String>(4)?,
                "authorName": r.get::<_, String>(5)?,
                "authorTag": r.get::<_, String>(6)?,
                "width": r.get::<_, i64>(7)?,
                "height": r.get::<_, i64>(8)?,
                "pageCount": r.get::<_, i64>(9)?,
                "previewUrl": r.get::<_, String>(10)?,
                "pageUrls": page_urls,
                "tags": tags,
                "rating": r.get::<_, String>(13)?,
                "score": r.get::<_, i64>(14)?,
                "favoriteCount": r.get::<_, i64>(15)?,
                "sourceUrl": r.get::<_, Option<String>>(16)?,
                "mediaType": r.get::<_, String>(17)?,
                "mediaHeaders": headers,
                "savedAtEpochMs": r.get::<_, i64>(19)?,
            }))
        })
        .map_err(sql_err)?;

    let mut out = Vec::new();
    for r in rows {
        let item = r.map_err(sql_err)?;
        if let Some(ref sf) = src_filter
            && normalize_source_filter_key(
                item.get("sourceId").and_then(Value::as_str).unwrap_or(""),
            ) != *sf
        {
            continue;
        }
        if let Some(mf) = media_filter
            && item.get("mediaType").and_then(Value::as_str) != Some(mf)
        {
            continue;
        }
        if let Some(rf) = rating_filter
            && !item
                .get("rating")
                .and_then(Value::as_str)
                .unwrap_or("")
                .eq_ignore_ascii_case(rf)
        {
            continue;
        }
        if let Some(ref q) = query_filter {
            let hay = format!(
                "{} {} {}",
                item.get("title").and_then(Value::as_str).unwrap_or(""),
                item.get("authorName").and_then(Value::as_str).unwrap_or(""),
                item.get("tags").map(Value::to_string).unwrap_or_default()
            )
            .to_lowercase();
            if !hay.contains(q) {
                continue;
            }
        }
        out.push(item);
    }
    Ok(out)
}

fn extract_url_ext(url: &str) -> Option<String> {
    let trimmed = url.trim();
    if trimmed.is_empty() {
        return None;
    }
    let path = trimmed.split(['?', '#']).next().unwrap_or(trimmed);
    let last_seg = path.rsplit('/').next().unwrap_or(path);
    let dot = last_seg.rfind('.')?;
    if dot == 0 || dot + 1 >= last_seg.len() {
        return None;
    }
    let ext = last_seg[dot + 1..].to_ascii_lowercase();
    if (2..=5).contains(&ext.len()) {
        Some(ext)
    } else {
        None
    }
}

pub(crate) fn resolve_follow_canonical_key(params: &Value) -> Result<String, PtiloError> {
    if let Some(k) = params
        .get("canonicalKey")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        return Ok(k.to_string());
    }
    let src = params
        .get("sourceId")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let svc = params
        .get("service")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let aid = params
        .get("artistId")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    if !src.is_empty() && !aid.is_empty() {
        if !svc.is_empty() {
            return Ok(format!("booru:{src}:{svc}:{aid}"));
        }
        return Ok(format!("booru:{src}:{aid}"));
    }
    Err(PtiloError::InvalidArgument {
        message: "requires canonicalKey or sourceId + artistId".into(),
    })
}

pub(crate) fn upsert_local_source_follow(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<String, PtiloError> {
    let key = resolve_follow_canonical_key(params)?;
    let stripped = key.strip_prefix("booru:").unwrap_or(&key);
    let parts: Vec<&str> = stripped.split(':').collect();
    let src_default = parts.first().copied().unwrap_or("external");
    let (svc_default, aid_default) = if parts.len() >= 3 {
        (parts[1], parts[2..].join(":"))
    } else if parts.len() == 2 {
        ("", parts[1].to_string())
    } else {
        ("", stripped.to_string())
    };
    let source_id = params
        .get("sourceId")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(src_default);
    let engine = params
        .get("engine")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(source_id);
    let service = params
        .get("service")
        .and_then(Value::as_str)
        .unwrap_or(svc_default);
    let artist_id = params
        .get("artistId")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(&aid_default);
    let artist_name = params
        .get("artistName")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(artist_id);
    let avatar_url = params
        .get("avatarUrl")
        .and_then(Value::as_str)
        .unwrap_or("");
    let followed_at = params
        .get("followedAtEpochMs")
        .and_then(Value::as_i64)
        .unwrap_or(now_ms);
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_local_source_follows \
         (canonicalKey, sourceId, engine, service, artistId, artistName, avatarUrl, followedAt) \
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8);",
        params![
            key,
            source_id,
            engine,
            service,
            artist_id,
            artist_name,
            avatar_url,
            followed_at
        ],
    )
    .map_err(sql_err)?;
    Ok(key)
}

pub(crate) fn remove_local_source_follow(
    conn: &Connection,
    params: &Value,
) -> Result<String, PtiloError> {
    let key = resolve_follow_canonical_key(params)?;
    conn.execute(
        "DELETE FROM ptilo_local_source_follows WHERE canonicalKey = ?1;",
        params![key],
    )
    .map_err(sql_err)?;
    Ok(key)
}

pub(crate) fn list_local_source_follows(
    conn: &Connection,
    params: &Value,
) -> Result<Vec<Value>, PtiloError> {
    let src_filter = params
        .get("sourceId")
        .and_then(Value::as_str)
        .map(normalize_source_filter_key)
        .filter(|s| !s.is_empty());
    let mut stmt = conn
        .prepare(
            "SELECT canonicalKey, sourceId, engine, service, artistId, artistName, avatarUrl, followedAt \
             FROM ptilo_local_source_follows ORDER BY followedAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "canonicalKey": r.get::<_, String>(0)?,
                "sourceId": r.get::<_, String>(1)?,
                "engine": r.get::<_, String>(2)?,
                "service": r.get::<_, String>(3)?,
                "artistId": r.get::<_, String>(4)?,
                "artistName": r.get::<_, String>(5)?,
                "avatarUrl": r.get::<_, String>(6)?,
                "followedAtEpochMs": r.get::<_, i64>(7)?,
            }))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        let item = r.map_err(sql_err)?;
        if let Some(ref sf) = src_filter
            && normalize_source_filter_key(
                item.get("sourceId").and_then(Value::as_str).unwrap_or(""),
            ) != *sf
        {
            continue;
        }
        out.push(item);
    }
    Ok(out)
}

fn normalize_source_filter_key(raw: &str) -> String {
    let mut lower = raw.trim().to_ascii_lowercase();
    if let Some(rest) = lower.strip_prefix("booru.") {
        lower = rest.to_string();
    }
    if let Some(rest) = lower.strip_prefix("prisma.") {
        lower = rest.to_string();
    }
    if lower == "pawarchive" {
        return "pawchive".to_string();
    }
    lower
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn source_bookmark_and_follow_list_match_booru_prefix_aliases() {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(SOURCE_AND_SEARCH_TABLES_SQL).unwrap();

        upsert_local_source_bookmark(
            &conn,
            &json!({
                "canonicalKey": "danbooru:12345",
                "sourceId": "danbooru",
                "nativeId": "12345",
                "title": "Test Danbooru Post",
                "authorName": "artist_a",
                "previewUrl": ""
            }),
            1_000,
        )
        .unwrap();

        let by_alias = list_local_source_bookmarks(&conn, &json!({ "sourceId": "booru.danbooru" })).unwrap();
        assert_eq!(by_alias.len(), 1);
        assert_eq!(by_alias[0]["nativeId"], "12345");

        let by_short = list_local_source_bookmarks(&conn, &json!({ "sourceId": "danbooru" })).unwrap();
        assert_eq!(by_short.len(), 1);

        let other = list_local_source_bookmarks(&conn, &json!({ "sourceId": "booru.gelbooru" })).unwrap();
        assert!(other.is_empty());

        upsert_local_source_follow(
            &conn,
            &json!({
                "sourceId": "danbooru",
                "artistId": "artist_a",
                "artistName": "Artist A"
            }),
            2_000,
        )
        .unwrap();
        let follows_by_alias = list_local_source_follows(&conn, &json!({ "sourceId": "booru.danbooru" })).unwrap();
        assert_eq!(follows_by_alias.len(), 1);
        assert_eq!(follows_by_alias[0]["artistId"], "artist_a");
    }
}
