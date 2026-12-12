use std::collections::{BTreeMap, HashSet};
use std::time::Instant;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::{
    ExternalAttachment, ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse,
    ExternalSiteCredentials, ExternalSiteEngine, build_http_client, https_host,
};

const PAWCHIVE_UA: &str = "Venire-Ptilo-Rust/1.0 (Prisma/Pawchive)";

const VIDEO_EXTS: &[&str] = &[
    ".webm", ".mp4", ".mov", ".mkv", ".avi", ".flv", ".wmv", ".m4v", ".ts",
];
const AUDIO_EXTS: &[&str] = &[
    ".mp3", ".m4a", ".wav", ".ogg", ".flac", ".aac", ".opus", ".wma",
];
const ARCHIVE_EXTS: &[&str] = &[".zip", ".rar", ".7z", ".tar", ".gz", ".pdf", ".txt"];
const PHOTO_EXTS: &[&str] = &[
    ".png", ".jpg", ".jpeg", ".webp", ".avif", ".bmp", ".heic", ".tiff",
];

pub fn pawchive_default_base() -> String {
    https_host(&["pawchive", "pw"])
}

pub fn pawchive_thumbnail_host() -> String {
    https_host(&["img", "pawchive", "pw"])
}

pub fn pawchive_file_host() -> String {
    https_host(&["file", "pawchive", "pw"])
}

pub fn extract_extension(value: &str) -> String {
    let clean = value.split(['?', '#']).next().unwrap_or(value).trim();
    if let Some(dot) = clean.rfind('.')
        && dot + 1 < clean.len()
    {
        let ext = clean[dot..].to_ascii_lowercase();
        if ext.len() <= 6 {
            return ext;
        }
    }
    String::new()
}

pub fn classify_file_type(path: &str, file_name: &str) -> &'static str {
    let ext_name = extract_extension(file_name);
    let ext = if !ext_name.is_empty() {
        ext_name
    } else {
        extract_extension(path)
    };
    if VIDEO_EXTS.contains(&ext.as_str()) {
        "video"
    } else if AUDIO_EXTS.contains(&ext.as_str()) {
        "audio"
    } else if ext == ".gif" {
        "gif"
    } else if ext == ".swf" {
        "swf"
    } else if ARCHIVE_EXTS.contains(&ext.as_str()) {
        "archive"
    } else if PHOTO_EXTS.contains(&ext.as_str()) {
        "photo"
    } else {
        "unknown"
    }
}

pub fn normalize_thumbnail_path(path: &str) -> String {
    let clean = path.split(['?', '#']).next().unwrap_or(path).trim();
    if clean.is_empty() {
        return String::new();
    }
    let filename = clean.rsplit('/').next().unwrap_or(clean);
    if filename.len() >= 4 && filename.is_ascii() {
        let p1 = &filename[..2];
        let p2 = &filename[2..4];
        return format!("/{p1}/{p2}/{filename}");
    }
    if clean.starts_with('/') {
        clean.to_string()
    } else {
        format!("/{clean}")
    }
}

pub fn thumbnail_url_for(engine: ExternalSiteEngine, base_url: &str, path: &str) -> String {
    if path.is_empty() {
        return String::new();
    }
    let normalized = normalize_thumbnail_path(path);
    match engine {
        ExternalSiteEngine::Pawchive => {
            format!("{}/thumbnail/data{normalized}", pawchive_thumbnail_host())
        }
        _ => {
            let trimmed = base_url.trim_end_matches('/');
            let img_host = if let Some(rest) = trimmed.strip_prefix("https://") {
                if rest.starts_with("img.") {
                    trimmed.to_string()
                } else {
                    format!("https://img.{rest}")
                }
            } else {
                trimmed.to_string()
            };
            format!("{img_host}/thumbnail/data{normalized}")
        }
    }
}

pub fn file_download_url_for(
    engine: ExternalSiteEngine,
    base_url: &str,
    path: &str,
    file_name: &str,
    server: &str,
) -> String {
    if path.is_empty() {
        return String::new();
    }
    let trimmed_path = if path.starts_with('/') {
        path.to_string()
    } else {
        format!("/{path}")
    };
    let host = if !server.trim().is_empty() && server.trim().starts_with("http") {
        server.trim().trim_end_matches('/').to_string()
    } else if engine == ExternalSiteEngine::Pawchive {
        pawchive_file_host()
    } else {
        base_url.trim_end_matches('/').to_string()
    };
    let base = format!("{host}/data{trimmed_path}");
    if file_name.trim().is_empty() {
        base
    } else {
        let encoded: String =
            url::form_urlencoded::byte_serialize(file_name.trim().as_bytes()).collect();
        format!("{base}?f={encoded}")
    }
}

pub fn pawchive_media_headers(base_url: &str) -> BTreeMap<String, String> {
    let mut headers = BTreeMap::new();
    headers.insert(
        "Referer".into(),
        format!("{}/", base_url.trim_end_matches('/')),
    );
    headers.insert("User-Agent".into(), PAWCHIVE_UA.into());
    headers
}

pub fn parse_composite_post_id(work_id: &str) -> Option<(String, String, String)> {
    let parts: Vec<&str> = work_id.split(':').collect();
    if parts.len() < 3 {
        return None;
    }
    let service = parts[0].trim();
    let artist_id = parts[1].trim();
    let post_id = parts[2].trim();
    if service.is_empty() || artist_id.is_empty() || post_id.is_empty() {
        return None;
    }
    Some((service.into(), artist_id.into(), post_id.into()))
}

pub fn clean_commentary(raw_html: &str) -> String {
    let mut out = String::with_capacity(raw_html.len());
    let mut in_tag = false;
    for ch in raw_html.chars() {
        match ch {
            '<' => in_tag = true,
            '>' => {
                in_tag = false;
                out.push(' ');
            }
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    out.split_whitespace().collect::<Vec<_>>().join(" ")
}

pub fn extract_cloud_links(content: &str, embed: Option<&Value>) -> Vec<(String, String)> {
    let mut links = Vec::new();
    let mut seen = HashSet::new();
    if let Some(emb) = embed
        && let Some(u) = emb.get("url").and_then(Value::as_str).map(str::trim)
        && (u.starts_with("http://") || u.starts_with("https://"))
        && seen.insert(u.to_string())
    {
        let title = emb
            .get("subject")
            .and_then(Value::as_str)
            .filter(|s| !s.trim().is_empty())
            .unwrap_or("Embedded Link");
        links.push((title.to_string(), u.to_string()));
    }
    const CLOUD_HOSTS: &[(&str, &str)] = &[
        ("mega", "nz"),
        ("drive", "google.com"),
        ("dropbox", "com"),
        ("gofile", "io"),
        ("pixeldrain", "com"),
        ("catbox", "moe"),
        ("mediafire", "com"),
        ("1drv", "ms"),
    ];
    for token in content
        .split(|c: char| c.is_whitespace() || matches!(c, '"' | '\'' | '<' | '>' | '(' | ')'))
    {
        let trimmed = token.trim_end_matches(|c: char| matches!(c, '.' | ',' | ';' | ')'));
        if !(trimmed.starts_with("http://") || trimmed.starts_with("https://")) {
            continue;
        }
        let lower = trimmed.to_ascii_lowercase();
        if let Some((a, b)) = CLOUD_HOSTS
            .iter()
            .find(|(a, b)| lower.contains(&format!("{a}.{b}")))
            && seen.insert(trimmed.to_string())
        {
            links.push((format!("{a}.{b}"), trimmed.to_string()));
        }
    }
    links
}

pub fn extract_post_items(data: &Value) -> Vec<&Value> {
    if let Some(arr) = data.as_array() {
        return arr.iter().collect();
    }
    for key in ["posts", "data", "results"] {
        if let Some(arr) = data.get(key).and_then(Value::as_array) {
            return arr.iter().collect();
        }
    }
    Vec::new()
}

pub fn map_post_json(
    raw: &Value,
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    service_fallback: &str,
    artist_fallback: &str,
) -> Option<ExternalPostItem> {
    let post_id = raw
        .get("id")
        .or_else(|| raw.get("post_id"))
        .and_then(value_to_string)
        .filter(|s| !s.is_empty())?;
    let service = raw
        .get("service")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(service_fallback)
        .to_string();
    let artist_id = raw
        .get("user")
        .or_else(|| raw.get("artist_id"))
        .and_then(value_to_string)
        .filter(|s| !s.is_empty())
        .unwrap_or_else(|| artist_fallback.to_string());
    let raw_title = raw
        .get("title")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim()
        .to_string();
    let raw_content = raw
        .get("content")
        .and_then(Value::as_str)
        .unwrap_or_default();
    let clean_desc = clean_commentary(raw_content);
    let description = if !clean_desc.is_empty() {
        clean_desc
    } else {
        raw_content.trim().to_string()
    };
    let cloud_links = extract_cloud_links(raw_content, raw.get("embed"));

    let mut files: Vec<&Value> = Vec::new();
    let mut seen_paths = HashSet::new();
    if let Some(file) = raw
        .get("file")
        .filter(|v| v.is_object() && !v.as_object().unwrap().is_empty())
    {
        let p = file
            .get("path")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        if !p.is_empty() {
            seen_paths.insert(p);
        }
        files.push(file);
    }
    if let Some(atts) = raw.get("attachments").and_then(Value::as_array) {
        for att in atts.iter().filter(|v| v.is_object()) {
            let p = att.get("path").and_then(Value::as_str).unwrap_or_default();
            if !p.is_empty() && !seen_paths.insert(p.to_string()) {
                continue;
            }
            files.push(att);
        }
    }

    let post_cover_url = files.iter().find_map(|f| {
        let p = f.get("path").and_then(Value::as_str).unwrap_or_default();
        let n = f.get("name").and_then(Value::as_str).unwrap_or_default();
        let kind = classify_file_type(p, n);
        if !p.is_empty() && (kind == "photo" || kind == "gif") {
            Some(thumbnail_url_for(engine, base_url, p))
        } else {
            None
        }
    });

    let mut attachments = Vec::new();
    let mut photo_page_urls = Vec::new();
    let mut primary_file_type = String::new();

    for f in &files {
        let raw_path = f.get("path").and_then(Value::as_str).unwrap_or_default();
        let file_name = f.get("name").and_then(Value::as_str).unwrap_or_default();
        let server = f.get("server").and_then(Value::as_str).unwrap_or_default();
        let preview_only = f
            .get("preview_only")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let size_bytes = f.get("size").and_then(Value::as_u64).unwrap_or(0);
        let kind = classify_file_type(raw_path, file_name);
        let is_photo = kind == "photo" || kind == "gif";
        let thumb = if is_photo {
            thumbnail_url_for(engine, base_url, raw_path)
        } else {
            post_cover_url.clone().unwrap_or_default()
        };
        let original = file_download_url_for(engine, base_url, raw_path, file_name, server);
        let file_url = if preview_only && is_photo {
            thumb.clone()
        } else {
            original
        };
        if file_url.is_empty() {
            continue;
        }
        if primary_file_type.is_empty() {
            primary_file_type = kind.to_string();
        }
        if is_photo {
            photo_page_urls.push(file_url.clone());
        }
        let display_name = if !file_name.is_empty() {
            file_name.to_string()
        } else {
            raw_path.rsplit('/').next().unwrap_or(raw_path).to_string()
        };
        attachments.push(ExternalAttachment {
            name: display_name,
            url: file_url,
            kind: kind.to_string(),
            size_bytes,
            preview_url: thumb,
            preview_only,
        });
    }

    for (title, url) in &cloud_links {
        if attachments.iter().any(|a| a.url == *url) {
            continue;
        }
        let kind = if classify_file_type(url, title) == "video" {
            "video"
        } else {
            "link"
        };
        if primary_file_type.is_empty() {
            primary_file_type = kind.to_string();
        }
        attachments.push(ExternalAttachment {
            name: title.clone(),
            url: url.clone(),
            kind: kind.to_string(),
            size_bytes: 0,
            preview_url: String::new(),
            preview_only: false,
        });
    }

    if attachments.is_empty() && description.is_empty() && raw_title.is_empty() {
        return None;
    }
    if primary_file_type.is_empty() {
        primary_file_type = if cloud_links.is_empty() {
            "text".into()
        } else {
            "link".into()
        };
    }

    let artist_name = ["username", "user_name", "author", "artist_name"]
        .iter()
        .find_map(|k| {
            raw.get(*k)
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
        })
        .unwrap_or(&artist_id)
        .to_string();

    let mut tags = Vec::new();
    let mut seen_tags = HashSet::new();
    let mut push_tag = |t: &str| {
        let trimmed = t.trim();
        if !trimmed.is_empty() && seen_tags.insert(trimmed.to_string()) {
            tags.push(trimmed.to_string());
        }
    };
    push_tag(&service);
    push_tag(&artist_name);
    if let Some(arr) = raw.get("tags").and_then(Value::as_array) {
        for item in arr {
            if let Some(s) = item.as_str() {
                push_tag(s);
            }
        }
    }
    if primary_file_type == "audio" {
        push_tag("audio");
    }
    if files.is_empty() && !cloud_links.is_empty() {
        push_tag("cloud_mirror");
    }

    let original_url = photo_page_urls
        .first()
        .cloned()
        .or_else(|| attachments.first().map(|a| a.url.clone()))
        .unwrap_or_default();
    let title = if !raw_title.is_empty() {
        raw_title
    } else if !description.is_empty() {
        description.chars().take(80).collect()
    } else {
        post_id.clone()
    };
    let score = raw
        .get("favorited")
        .or_else(|| raw.get("score"))
        .and_then(Value::as_i64)
        .unwrap_or(0) as i32;
    let published_at = ["published", "added", "edited"].iter().find_map(|k| {
        raw.get(*k)
            .and_then(value_to_string)
            .filter(|s| !s.is_empty())
    });

    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: format!("{service}:{artist_id}:{post_id}"),
        title,
        author_id: format!("{service}:{artist_id}"),
        author_name: artist_name,
        author_avatar_url: format!(
            "{}/icons/{service}/{artist_id}",
            base_url.trim_end_matches('/')
        ),
        rating: "g".into(),
        width: 1000,
        height: 1200,
        score,
        favorite_count: score,
        md5: raw
            .get("md5")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        preview_url: post_cover_url.unwrap_or_default(),
        file_url: original_url,
        page_urls: photo_page_urls,
        tags,
        media_headers: pawchive_media_headers(base_url),
        description,
        source_url: format!(
            "{}/{service}/user/{artist_id}/post/{post_id}",
            base_url.trim_end_matches('/')
        ),
        primary_file_type,
        creator_service: if service.is_empty() {
            None
        } else {
            Some(service)
        },
        attachments,
        published_at,
    })
}

pub fn parse_comments(data: &Value, post_id: &str, source_id: &str) -> Vec<Value> {
    let arr = if let Some(a) = data.as_array() {
        a
    } else if let Some(a) = data
        .get("comments")
        .or_else(|| data.get("data"))
        .and_then(Value::as_array)
    {
        a
    } else {
        return Vec::new();
    };
    arr.iter()
        .filter_map(|item| {
            let id = item
                .get("id")
                .or_else(|| item.get("comment_id"))
                .and_then(value_to_string)?;
            let body = item
                .get("content")
                .or_else(|| item.get("body"))
                .or_else(|| item.get("comment"))
                .and_then(Value::as_str)
                .unwrap_or_default()
                .trim();
            if id.is_empty() || body.is_empty() {
                return None;
            }
            let author = item
                .get("commenter")
                .or_else(|| item.get("author"))
                .or_else(|| item.get("username"))
                .and_then(Value::as_str)
                .unwrap_or("user");
            Some(json!({
                "id": id,
                "workId": post_id,
                "sourceId": source_id,
                "authorName": author,
                "body": body,
                "publishedAt": item.get("published").or_else(|| item.get("added")),
            }))
        })
        .collect()
}

pub fn parse_and_rank_creators(
    data: &Value,
    source_id: &str,
    base_url: &str,
    service_filter: Option<&str>,
    query: &str,
    page: u32,
    limit: u32,
) -> Vec<Value> {
    let arr = data
        .as_array()
        .or_else(|| data.get("data").and_then(Value::as_array));
    let Some(list) = arr else {
        return Vec::new();
    };
    let q = query.trim().to_ascii_lowercase();
    let svc_filter = service_filter
        .map(|s| s.trim().to_ascii_lowercase())
        .filter(|s| !s.is_empty() && s != "all");

    let mut creators: Vec<(String, i64, i64, Value)> = list
        .iter()
        .filter_map(|item| {
            let service = item.get("service").and_then(Value::as_str)?.trim();
            let s_low = service.to_ascii_lowercase();
            if let Some(ref f) = svc_filter
                && s_low != *f
            {
                return None;
            }
            let id = item
                .get("id")
                .or_else(|| item.get("creator_id"))
                .or_else(|| item.get("user_id"))
                .and_then(value_to_string)?;
            if id.is_empty() {
                return None;
            }
            let name = item
                .get("name")
                .or_else(|| item.get("display_name"))
                .or_else(|| item.get("username"))
                .and_then(Value::as_str)
                .unwrap_or(&id)
                .trim()
                .to_string();
            let name_low = name.to_ascii_lowercase();
            if !q.is_empty() && !name_low.contains(&q) && !id.to_ascii_lowercase().contains(&q) {
                return None;
            }
            let fav = item.get("favorited").and_then(Value::as_i64).unwrap_or(0);
            let updated = item.get("updated").and_then(Value::as_i64).unwrap_or(0);
            let base = base_url.trim_end_matches('/');
            let val = json!({
                "id": id,
                "sourceId": source_id,
                "service": service,
                "name": name,
                "displayName": name,
                "avatarUrl": format!("{base}/icons/{service}/{id}"),
                "bannerUrl": format!("{base}/banners/{service}/{id}"),
                "url": format!("{base}/{service}/user/{id}"),
                "postCount": fav,
                "updatedAt": item.get("updated"),
            });
            Some((name_low, fav, updated, val))
        })
        .collect();

    creators.sort_by(|a, b| {
        if !q.is_empty() {
            let a_exact = a.0 == q;
            let b_exact = b.0 == q;
            if a_exact != b_exact {
                return b_exact.cmp(&a_exact);
            }
            let a_starts = a.0.starts_with(&q);
            let b_starts = b.0.starts_with(&q);
            if a_starts != b_starts {
                return b_starts.cmp(&a_starts);
            }
        }
        b.1.cmp(&a.1).then_with(|| b.2.cmp(&a.2))
    });

    let offset = (page.saturating_sub(1) as usize).saturating_mul(limit as usize);
    creators
        .into_iter()
        .skip(offset)
        .take(limit.clamp(1, 200) as usize)
        .map(|(_, _, _, v)| v)
        .collect()
}

fn build_archive_get(
    client: &reqwest::Client,
    engine: ExternalSiteEngine,
    base_url: &str,
    url: &str,
    creds: &ExternalSiteCredentials,
) -> reqwest::RequestBuilder {
    let mut req = client
        .get(url)
        .header("User-Agent", PAWCHIVE_UA)
        .header("Referer", format!("{}/", base_url.trim_end_matches('/')));
    if engine == ExternalSiteEngine::CreatorArchive {
        req = req.header("Accept", "text/css");
    } else {
        req = req.header("Accept", "application/json");
    }
    let cookie = if !creds.cookie.trim().is_empty() {
        creds.cookie.trim()
    } else {
        creds.api_key.trim()
    };
    if !cookie.is_empty() {
        req = req.header("Cookie", cookie);
    }
    req
}

pub async fn search_posts(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base = req
        .credentials
        .effective_base(req.engine, &req.source_id, &req.base_url);
    let q = if !req.query.trim().is_empty() {
        req.query.trim().to_string()
    } else {
        req.tags.join(" ").trim().to_string()
    };
    let limit = req.limit.clamp(1, 100);
    let zero_page = if req.engine == ExternalSiteEngine::Pawchive {
        req.page
    } else {
        req.page.saturating_sub(1)
    };
    let offset = zero_page.saturating_mul(limit);
    let mut url = format!("{base}/api/v1/posts?o={offset}");
    if !q.is_empty() {
        let enc: String = url::form_urlencoded::byte_serialize(q.as_bytes()).collect();
        url.push_str(&format!("&q={enc}"));
    }

    let client = build_http_client(&req.credentials.proxy_url, 25)?;
    let resp = build_archive_get(&client, req.engine, &base, &url, &req.credentials)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("creator archive search failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("creator archive HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("creator archive json parse failed: {e}"),
    })?;

    let raw_items = extract_post_items(&raw);
    let raw_count = raw_items.len();
    let svc_filter = req
        .creator_service
        .as_deref()
        .map(|s| s.trim().to_ascii_lowercase())
        .filter(|s| !s.is_empty() && s != "all");

    let mut items: Vec<ExternalPostItem> = raw_items
        .into_iter()
        .filter_map(|item| map_post_json(item, req.engine, &req.source_id, &base, "fanbox", ""))
        .filter(|post| {
            if let Some(ref f) = svc_filter {
                post.creator_service
                    .as_deref()
                    .is_some_and(|s| s.eq_ignore_ascii_case(f))
            } else {
                true
            }
        })
        .collect();

    if req.sort == "popular_desc" {
        items.sort_by(|a, b| b.score.cmp(&a.score));
    }

    let has_next = raw_count >= limit as usize;
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (req.page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({
            "requestUrl": url,
            "offset": offset,
            "engine": req.engine,
        }),
    })
}

pub async fn fetch_post_detail(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    work_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let (service, artist_id, post_id) =
        parse_composite_post_id(work_id).ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("expected service:artistId:postId, got: {work_id}"),
        })?;
    let client = build_http_client(&creds.proxy_url, 25)?;
    let url = format!("{base_url}/api/v1/{service}/user/{artist_id}/post/{post_id}");
    let mut post_json: Option<Value> = None;

    if let Ok(resp) = build_archive_get(&client, engine, base_url, &url, creds)
        .send()
        .await
        && resp.status().is_success()
        && let Ok(val) = resp.json::<Value>().await
    {
        post_json = Some(val.get("post").cloned().unwrap_or(val));
    }

    if post_json.is_none() {
        let fallback_url = format!("{base_url}/api/v1/{service}/user/{artist_id}/posts?o=0");
        if let Ok(resp) = build_archive_get(&client, engine, base_url, &fallback_url, creds)
            .send()
            .await
            && resp.status().is_success()
            && let Ok(val) = resp.json::<Value>().await
        {
            for item in extract_post_items(&val) {
                let id = item
                    .get("id")
                    .or_else(|| item.get("post_id"))
                    .and_then(value_to_string)
                    .unwrap_or_default();
                if id == post_id {
                    post_json = Some(item.clone());
                    break;
                }
            }
        }
    }

    let raw = post_json.ok_or_else(|| PtiloError::NotFound {
        message: format!("creator archive post not found: {work_id}"),
    })?;
    map_post_json(&raw, engine, source_id, base_url, &service, &artist_id).ok_or_else(|| {
        PtiloError::Internal {
            message: format!("failed to map creator archive post: {work_id}"),
        }
    })
}

pub async fn fetch_post_comments(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    work_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<Value>, PtiloError> {
    let (service, artist_id, post_id) =
        parse_composite_post_id(work_id).ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("expected service:artistId:postId, got: {work_id}"),
        })?;
    let client = build_http_client(&creds.proxy_url, 15)?;
    let url = format!("{base_url}/api/v1/{service}/user/{artist_id}/post/{post_id}/comments");
    let resp = build_archive_get(&client, engine, base_url, &url, creds)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("comments request failed: {e}"),
        })?;
    if resp.status().as_u16() == 404 {
        return Ok(Vec::new());
    }
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("comments HTTP {}", resp.status().as_u16()),
        });
    }
    let val: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("comments json parse failed: {e}"),
    })?;
    Ok(parse_comments(&val, &post_id, source_id))
}

pub async fn list_creators(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    service_filter: Option<&str>,
    query: &str,
    page: u32,
    limit: u32,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<Value>, PtiloError> {
    let client = build_http_client(&creds.proxy_url, 25)?;
    let url = format!("{base_url}/api/v1/creators");
    let resp = build_archive_get(&client, engine, base_url, &url, creds)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("creators request failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("creators HTTP {}", resp.status().as_u16()),
        });
    }
    let val: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("creators json parse failed: {e}"),
    })?;
    Ok(parse_and_rank_creators(
        &val,
        source_id,
        base_url,
        service_filter,
        query,
        page,
        limit,
    ))
}

pub async fn fetch_creator_posts(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    service: &str,
    artist_id: &str,
    page: u32,
    limit: u32,
    tag_filter: Option<&str>,
    query: Option<&str>,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<Value>, PtiloError> {
    let offset = page.saturating_mul(limit.clamp(1, 100));
    let mut url = format!("{base_url}/api/v1/{service}/user/{artist_id}/posts?o={offset}");
    if let Some(t) = tag_filter.filter(|s| !s.trim().is_empty()) {
        let enc: String = url::form_urlencoded::byte_serialize(t.trim().as_bytes()).collect();
        url.push_str(&format!("&tag={enc}"));
    }
    if let Some(q) = query.filter(|s| !s.trim().is_empty()) {
        let enc: String = url::form_urlencoded::byte_serialize(q.trim().as_bytes()).collect();
        url.push_str(&format!("&q={enc}"));
    }
    let client = build_http_client(&creds.proxy_url, 25)?;
    let resp = build_archive_get(&client, engine, base_url, &url, creds)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("creator posts failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("creator posts HTTP {}", resp.status().as_u16()),
        });
    }
    let val: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("creator posts json parse failed: {e}"),
    })?;
    Ok(extract_post_items(&val)
        .into_iter()
        .filter_map(|item| map_post_json(item, engine, source_id, base_url, service, artist_id))
        .map(|p| p.to_summary_json())
        .collect())
}

pub async fn fetch_creator_subresource(
    engine: ExternalSiteEngine,
    base_url: &str,
    service: &str,
    artist_id: &str,
    subresource: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Value, PtiloError> {
    let client = build_http_client(&creds.proxy_url, 15)?;
    let url = format!("{base_url}/api/v1/{service}/user/{artist_id}/{subresource}");
    let resp = build_archive_get(&client, engine, base_url, &url, creds)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("creator {subresource} failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Ok(json!([]));
    }
    Ok(resp.json::<Value>().await.unwrap_or_else(|_| json!([])))
}

pub async fn check_health(
    engine: ExternalSiteEngine,
    base_url: &str,
    creds: &ExternalSiteCredentials,
) -> Value {
    let started = Instant::now();
    let client = match build_http_client(&creds.proxy_url, 10) {
        Ok(c) => c,
        Err(e) => {
            return json!({
                "online": false,
                "pingMs": started.elapsed().as_millis() as u64,
                "apiVersion": "pawchive",
                "errorMessage": e.to_string(),
            });
        }
    };
    let url = format!("{}/api/v1/app_version", base_url.trim_end_matches('/'));
    match build_archive_get(&client, engine, base_url, &url, creds)
        .send()
        .await
    {
        Ok(resp) if resp.status().is_success() => {
            let body = resp.text().await.unwrap_or_default();
            let ver = if body.trim().is_empty() {
                "ok"
            } else {
                body.trim()
            };
            json!({
                "online": true,
                "pingMs": started.elapsed().as_millis() as u64,
                "apiVersion": format!("pawchive-{ver}"),
            })
        }
        Ok(resp) => json!({
            "online": false,
            "pingMs": started.elapsed().as_millis() as u64,
            "apiVersion": "pawchive",
            "errorMessage": format!("HTTP {}", resp.status().as_u16()),
        }),
        Err(e) => json!({
            "online": false,
            "pingMs": started.elapsed().as_millis() as u64,
            "apiVersion": "pawchive",
            "errorMessage": e.to_string(),
        }),
    }
}

fn value_to_string(v: &Value) -> Option<String> {
    if let Some(s) = v.as_str() {
        Some(s.trim().to_string())
    } else if let Some(n) = v.as_u64() {
        Some(n.to_string())
    } else {
        v.as_i64().map(|n| n.to_string())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pawchive_endpoints_and_media_classifier_match_prisma_contract() {
        let base = pawchive_default_base();
        let thumb = thumbnail_url_for(ExternalSiteEngine::Pawchive, &base, "/ab/cd/abcdef1234.png");
        assert!(thumb.ends_with("/thumbnail/data/ab/cd/abcdef1234.png"));
        let dl = file_download_url_for(
            ExternalSiteEngine::Pawchive,
            &base,
            "/ab/cd/abcdef1234.png",
            "my art.png",
            "",
        );
        assert!(dl.ends_with("/data/ab/cd/abcdef1234.png?f=my+art.png"));
        assert_eq!(classify_file_type("/a/b/clip.mp4", ""), "video");
        assert_eq!(classify_file_type("/a/b/pack.zip", ""), "archive");
        assert_eq!(classify_file_type("/a/b/voice.flac", ""), "audio");
        assert_eq!(classify_file_type("/a/b/anim.gif", ""), "gif");
        assert_eq!(classify_file_type("/a/b/img.webp", ""), "photo");
    }

    #[test]
    fn pawchive_post_mapper_dedups_files_and_extracts_cloud_links() {
        let base = pawchive_default_base();
        let cloud = format!("{}/file/abc123", https_host(&["mega", "nz"]));
        let raw = json!({
            "id": "99001",
            "service": "fanbox",
            "user": "artist42",
            "title": "Rhine Concept Pack",
            "content": format!("<p>Full PSD on {cloud}</p>"),
            "file": { "name": "cover.png", "path": "/aa/bb/aabb1122.png" },
            "attachments": [
                { "name": "cover.png", "path": "/aa/bb/aabb1122.png" },
                { "name": "bonus.zip", "path": "/cc/dd/ccdd3344.zip" }
            ],
            "tags": ["ptilopsis", "fanbox"]
        });
        let mapped = map_post_json(
            &raw,
            ExternalSiteEngine::Pawchive,
            "pawchive",
            &base,
            "fanbox",
            "",
        )
        .expect("mapped post");
        assert_eq!(mapped.native_id, "fanbox:artist42:99001");
        assert_eq!(mapped.attachments.len(), 3);
        assert_eq!(mapped.page_urls.len(), 1);
        assert!(
            mapped
                .preview_url
                .ends_with("/thumbnail/data/aa/bb/aabb1122.png")
        );
        assert_eq!(
            mapped.media_headers.get("Referer").map(String::as_str),
            Some(format!("{base}/").as_str())
        );
    }

    #[test]
    fn pawchive_creator_ranking_prioritizes_exact_and_prefix_matches() {
        let base = pawchive_default_base();
        let raw = json!([
            { "id": "1", "service": "fanbox", "name": "alpha_owl", "favorited": 500 },
            { "id": "2", "service": "patreon", "name": "owl", "favorited": 10 },
            { "id": "3", "service": "fanbox", "name": "owl_studio", "favorited": 100 }
        ]);
        let ranked = parse_and_rank_creators(&raw, "pawchive", &base, None, "owl", 1, 10);
        assert_eq!(ranked.len(), 3);
        assert_eq!(ranked[0]["name"], "owl");
        assert_eq!(ranked[1]["name"], "owl_studio");
        assert_eq!(ranked[2]["name"], "alpha_owl");
    }
}
