use std::collections::{BTreeMap, HashSet};

use futures_util::stream::{self, StreamExt};
use ptilo_contracts::PtiloError;
use reqwest::header::{
    ACCEPT_ENCODING, COOKIE, HeaderMap, HeaderValue, ORIGIN, RANGE, REFERER, USER_AGENT,
};
use serde_json::{Value, json};

use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine, build_http_client, https_host,
};

const LONGTAIL_UA: &str = "Venire-Ptilo-Rust/1.0 (Boorusama-LongTail)";

fn nozomi_base_url() -> String {
    https_host(&["nozomi", "la"])
}

fn nozomi_index_url() -> String {
    format!("{}/index.nozomi", https_host(&["n", "nozomi", "la"]))
}

fn nozomi_content_url() -> String {
    https_host(&["j", "gold-usergeneratedcontent", "net"])
}

pub(super) fn build_headers(
    creds: &ExternalSiteCredentials,
    referer: Option<&str>,
    origin: Option<&str>,
) -> HeaderMap {
    let mut headers = HeaderMap::new();
    let ua = if creds.user_agent.trim().is_empty() {
        LONGTAIL_UA
    } else {
        creds.user_agent.trim()
    };
    if let Ok(v) = HeaderValue::from_str(ua) {
        headers.insert(USER_AGENT, v);
    }
    if !creds.cookie.trim().is_empty()
        && let Ok(v) = HeaderValue::from_str(creds.cookie.trim())
    {
        headers.insert(COOKIE, v);
    }
    if let Some(r) = referer.filter(|s| !s.trim().is_empty())
        && let Ok(v) = HeaderValue::from_str(r)
    {
        headers.insert(REFERER, v);
    }
    if let Some(o) = origin.filter(|s| !s.trim().is_empty())
        && let Ok(v) = HeaderValue::from_str(o)
    {
        headers.insert(ORIGIN, v);
    }
    headers
}

fn resolve_relative_url(base_url: &str, raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        return trimmed.to_string();
    }
    if trimmed.starts_with("//") {
        return format!("https:{trimmed}");
    }
    let base = base_url.trim().trim_end_matches('/');
    if trimmed.starts_with('/') {
        format!("{base}{trimmed}")
    } else {
        format!("{base}/{trimmed}")
    }
}

pub(super) fn infer_file_type_from_url(url: &str) -> String {
    let path = url
        .split(['?', '#'])
        .next()
        .unwrap_or(url)
        .to_ascii_lowercase();
    if path.ends_with(".mp4") || path.ends_with(".webm") || path.ends_with(".mov") {
        "video".into()
    } else if path.ends_with(".gif") {
        "gif".into()
    } else {
        "photo".into()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1. Shimmie2 Adapter (XML /api/danbooru/find_posts)
// ─────────────────────────────────────────────────────────────────────────────

fn decode_xml_entities(input: &str) -> String {
    input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
}

fn extract_xml_attr(tag_body: &str, attr_name: &str) -> Option<String> {
    let patterns = [format!("{attr_name}=\""), format!("{attr_name}='")];
    for pat in patterns {
        let quote = pat.chars().last().unwrap_or('"');
        if let Some(idx) = tag_body.find(&pat) {
            let start = idx + pat.len();
            if let Some(end_rel) = tag_body[start..].find(quote) {
                return Some(decode_xml_entities(&tag_body[start..start + end_rel]));
            }
        }
    }
    None
}

pub fn parse_shimmie2_xml_posts(
    source_id: &str,
    base_url: &str,
    xml: &str,
) -> Vec<ExternalPostItem> {
    let mut items = Vec::new();
    let mut cursor = xml;
    while let Some(open_idx) = cursor.find('<') {
        cursor = &cursor[open_idx + 1..];
        let Some(close_idx) = cursor.find('>') else {
            break;
        };
        let tag_body = &cursor[..close_idx];
        cursor = &cursor[close_idx + 1..];
        let trimmed = tag_body.trim();
        if !(trimmed.starts_with("post ") || trimmed.starts_with("tag ")) {
            continue;
        }
        let Some(id) = extract_xml_attr(trimmed, "id").filter(|s| !s.is_empty()) else {
            continue;
        };
        let file_url = extract_xml_attr(trimmed, "file_url")
            .map(|u| resolve_relative_url(base_url, &u))
            .unwrap_or_default();
        let preview_url = extract_xml_attr(trimmed, "preview_url")
            .map(|u| resolve_relative_url(base_url, &u))
            .unwrap_or_else(|| file_url.clone());
        let width = extract_xml_attr(trimmed, "width")
            .and_then(|s| s.parse::<i32>().ok())
            .unwrap_or(0);
        let height = extract_xml_attr(trimmed, "height")
            .and_then(|s| s.parse::<i32>().ok())
            .unwrap_or(0);
        let score = extract_xml_attr(trimmed, "score")
            .and_then(|s| s.parse::<i32>().ok())
            .unwrap_or(0);
        let rating = extract_xml_attr(trimmed, "rating").unwrap_or_else(|| "s".into());
        let author = extract_xml_attr(trimmed, "author").unwrap_or_default();
        let md5 = extract_xml_attr(trimmed, "md5").unwrap_or_default();
        let source = extract_xml_attr(trimmed, "source").unwrap_or_default();
        let published_at = extract_xml_attr(trimmed, "date");
        let tags: Vec<String> = extract_xml_attr(trimmed, "tags")
            .unwrap_or_default()
            .split_whitespace()
            .map(ToOwned::to_owned)
            .collect();
        let file_type = infer_file_type_from_url(&file_url);
        let title = if !tags.is_empty() {
            tags.iter().take(4).cloned().collect::<Vec<_>>().join(" ")
        } else {
            format!("Shimmie2 #{id}")
        };
        items.push(ExternalPostItem {
            source_id: source_id.to_string(),
            native_id: id.clone(),
            title,
            author_id: author.clone(),
            author_name: author,
            author_avatar_url: String::new(),
            rating,
            width,
            height,
            score,
            favorite_count: score.max(0),
            md5,
            preview_url,
            sample_url: String::new(),
            file_url: file_url.clone(),
            page_urls: if file_url.is_empty() {
                vec![]
            } else {
                vec![file_url]
            },
            tags,
            media_headers: BTreeMap::new(),
            description: String::new(),
            source_url: if source.is_empty() {
                format!("{}/post/view/{id}", base_url.trim_end_matches('/'))
            } else {
                source
            },
            primary_file_type: file_type,
            creator_service: None,
            attachments: Vec::new(),
            published_at,
        });
    }
    items
}

pub async fn search_shimmie2(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::Shimmie2, &req.source_id, &req.base_url);
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 100);
    let mut joined_tags: Vec<String> = req.tags.clone();
    if !req.query.trim().is_empty() {
        joined_tags.extend(req.query.split_whitespace().map(ToOwned::to_owned));
    }
    let mut url = format!("{base}/api/danbooru/find_posts?page={page}&limit={limit}");
    if !joined_tags.is_empty() {
        let enc: String =
            url::form_urlencoded::byte_serialize(joined_tags.join(" ").as_bytes()).collect();
        url.push_str(&format!("&tags={enc}"));
    }
    if !req.credentials.api_key.trim().is_empty() {
        let enc: String =
            url::form_urlencoded::byte_serialize(req.credentials.api_key.trim().as_bytes())
                .collect();
        url.push_str(&format!("&api_key={enc}"));
    }
    let client = build_http_client(&req.credentials, 20)?;
    let headers = build_headers(&req.credentials, Some(&format!("{base}/")), None);
    let resp = client
        .get(&url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("shimmie2 request failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("shimmie2 HTTP {}", resp.status().as_u16()),
        });
    }
    let xml = resp.text().await.map_err(|e| PtiloError::Internal {
        message: format!("shimmie2 body read failed: {e}"),
    })?;
    let items = parse_shimmie2_xml_posts(&req.source_id, &base, &xml);
    let has_next = items.len() >= limit as usize;
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "engine": "shimmie2", "page": page }),
    })
}

pub async fn fetch_shimmie2_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let req = ExternalSearchRequest {
        engine: ExternalSiteEngine::Shimmie2,
        source_id: source_id.to_string(),
        base_url: base_url.to_string(),
        tags: vec![format!("id:{post_id}")],
        query: String::new(),
        page: 1,
        limit: 1,
        sort: "date_desc".into(),
        cursor: None,
        creator_service: None,
        ratings: Vec::new(),
        credentials: creds.clone(),
    };
    let res = search_shimmie2(&req).await?;
    res.items
        .into_iter()
        .next()
        .ok_or_else(|| PtiloError::NotFound {
            message: format!("shimmie2 post {post_id} not found"),
        })
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. Eshuushuu Adapter (JSON /api/v1/images)
// ─────────────────────────────────────────────────────────────────────────────

pub fn parse_eshuushuu_post_json(
    source_id: &str,
    base_url: &str,
    v: &Value,
) -> Option<ExternalPostItem> {
    let id = v.get("image_id").and_then(Value::as_u64)?.to_string();
    let file_url = v
        .get("url")
        .or_else(|| v.get("large_url"))
        .and_then(Value::as_str)
        .map(|u| resolve_relative_url(base_url, u))
        .unwrap_or_default();
    let preview_url = v
        .get("thumbnail_url")
        .or_else(|| v.get("medium_url"))
        .and_then(Value::as_str)
        .map(|u| resolve_relative_url(base_url, u))
        .unwrap_or_else(|| file_url.clone());
    let user = v.get("user");
    let author_id = user
        .and_then(|u| u.get("user_id"))
        .or_else(|| v.get("user_id"))
        .and_then(Value::as_u64)
        .map(|n| n.to_string())
        .unwrap_or_default();
    let author_name = user
        .and_then(|u| u.get("username"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let author_avatar = user
        .and_then(|u| u.get("avatar_url"))
        .and_then(Value::as_str)
        .map(|u| resolve_relative_url(base_url, u))
        .unwrap_or_default();
    let tags: Vec<String> = v
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|t| {
                    t.get("title")
                        .and_then(Value::as_str)
                        .map(ToOwned::to_owned)
                })
                .collect()
        })
        .unwrap_or_default();
    let caption = v
        .get("caption")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let title = if !caption.trim().is_empty() {
        caption.clone()
    } else {
        v.get("original_filename")
            .or_else(|| v.get("filename"))
            .and_then(Value::as_str)
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| format!("e-shuushuu #{id}"))
    };
    let favorites = v.get("favorites").and_then(Value::as_i64).unwrap_or(0) as i32;
    let file_type = infer_file_type_from_url(&file_url);
    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title,
        author_id,
        author_name,
        author_avatar_url: author_avatar,
        rating: "s".into(),
        width: v.get("width").and_then(Value::as_i64).unwrap_or(0) as i32,
        height: v.get("height").and_then(Value::as_i64).unwrap_or(0) as i32,
        score: favorites,
        favorite_count: favorites,
        md5: v
            .get("md5_hash")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        preview_url,
        sample_url: String::new(),
        file_url: file_url.clone(),
        page_urls: if file_url.is_empty() {
            vec![]
        } else {
            vec![file_url]
        },
        tags,
        media_headers: BTreeMap::new(),
        description: caption,
        source_url: format!("{}/image/{id}/", base_url.trim_end_matches('/')),
        primary_file_type: file_type,
        creator_service: None,
        attachments: Vec::new(),
        published_at: v
            .get("date_added")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    })
}

pub async fn search_eshuushuu(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base = req.credentials.effective_base(
        ExternalSiteEngine::Eshuushuu,
        &req.source_id,
        &req.base_url,
    );
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 50);
    let client = build_http_client(&req.credentials, 20)?;
    let headers = build_headers(&req.credentials, Some(&format!("{base}/")), None);

    let mut raw_tags: Vec<String> = req.tags.clone();
    if !req.query.trim().is_empty() {
        raw_tags.push(req.query.trim().to_string());
    }
    let mut tag_ids: Vec<String> = Vec::new();
    for raw in raw_tags {
        let t = raw.trim();
        if t.is_empty() {
            continue;
        }
        if t.chars().all(|c| c.is_ascii_digit()) {
            tag_ids.push(t.to_string());
            continue;
        }
        let enc: String = url::form_urlencoded::byte_serialize(t.as_bytes()).collect();
        let tag_url = format!("{base}/api/v1/tags/?search={enc}&limit=1");
        if let Ok(resp) = client.get(&tag_url).headers(headers.clone()).send().await
            && resp.status().is_success()
            && let Ok(val) = resp.json::<Value>().await
        {
            let maybe_id = val
                .get("tags")
                .and_then(Value::as_array)
                .or_else(|| val.as_array())
                .and_then(|arr| arr.first())
                .and_then(|first| first.get("tag_id").or_else(|| first.get("id")))
                .and_then(Value::as_u64);
            if let Some(tid) = maybe_id {
                tag_ids.push(tid.to_string());
            }
        }
    }

    let mut url = format!("{base}/api/v1/images?per_page={limit}");
    if page > 1 {
        url.push_str(&format!("&page={page}"));
    }
    if !tag_ids.is_empty() {
        url.push_str(&format!("&tags={}", tag_ids.join("+")));
    }

    let resp = client
        .get(&url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("eshuushuu request failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("eshuushuu HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("eshuushuu parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = raw
        .get("images")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| parse_eshuushuu_post_json(&req.source_id, &base, v))
                .collect()
        })
        .unwrap_or_default();
    let has_next = items.len() >= limit as usize;
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "engine": "eshuushuu", "page": page, "resolvedTagIds": tag_ids }),
    })
}

pub async fn fetch_eshuushuu_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let base = creds.effective_base(ExternalSiteEngine::Eshuushuu, source_id, base_url);
    let url = format!("{base}/api/v1/images/{post_id}");
    let client = build_http_client(creds, 20)?;
    let headers = build_headers(creds, Some(&format!("{base}/")), None);
    let resp = client
        .get(&url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("eshuushuu detail failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::NotFound {
            message: format!("eshuushuu post {post_id} HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("eshuushuu detail parse failed: {e}"),
    })?;
    parse_eshuushuu_post_json(source_id, &base, &raw).ok_or_else(|| PtiloError::NotFound {
        message: format!("eshuushuu post {post_id} invalid payload"),
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. Nozomi Adapter (Binary .nozomi index + /post/<dataPath>.json)
// ─────────────────────────────────────────────────────────────────────────────

pub fn nozomi_data_path(id: &str) -> String {
    let trimmed = id.trim();
    if trimmed.len() < 3 {
        return trimmed.to_string();
    }
    let last = &trimmed[trimmed.len() - 1..];
    let prev_two = &trimmed[trimmed.len() - 3..trimmed.len() - 1];
    format!("{last}/{prev_two}/{trimmed}")
}

pub fn decode_nozomi_u32_ids(bytes: &[u8]) -> Vec<u32> {
    bytes
        .chunks_exact(4)
        .map(|chunk| u32::from_be_bytes([chunk[0], chunk[1], chunk[2], chunk[3]]))
        .collect()
}

pub fn nozomi_media_url(data_id: &str, media_type: &str, is_video: bool) -> String {
    let ext = if is_video {
        media_type
    } else if media_type.eq_ignore_ascii_case("gif") {
        "gif"
    } else {
        "webp"
    };
    let subdomain = if is_video {
        "v"
    } else if media_type.eq_ignore_ascii_case("gif") {
        "g"
    } else {
        "w"
    };
    format!(
        "{}/{}.{ext}",
        https_host(&[subdomain, "gold-usergeneratedcontent", "net"]),
        nozomi_data_path(data_id)
    )
}

pub fn nozomi_thumb_url(data_id: &str, media_type: &str) -> String {
    format!(
        "{}/{}.{media_type}.webp",
        https_host(&["qtn", "gold-usergeneratedcontent", "net"]),
        nozomi_data_path(data_id)
    )
}

pub fn parse_nozomi_post_json(source_id: &str, raw: &Value) -> Option<ExternalPostItem> {
    let id = raw.get("postid").and_then(Value::as_u64)?.to_string();
    let media_entries = raw.get("imageurls").and_then(Value::as_array);
    let primary = media_entries.and_then(|arr| arr.first()).unwrap_or(raw);
    let data_id = primary
        .get("dataid")
        .or_else(|| raw.get("dataid"))
        .and_then(Value::as_str)
        .unwrap_or_default();
    let media_type = primary
        .get("type")
        .or_else(|| raw.get("type"))
        .and_then(Value::as_str)
        .unwrap_or("jpg");
    let is_video = matches!(
        primary.get("is_video").or_else(|| raw.get("is_video")),
        Some(Value::Bool(true))
    ) || primary.get("is_video").and_then(Value::as_i64).unwrap_or(0) != 0;
    let file_url = if data_id.is_empty() {
        String::new()
    } else {
        nozomi_media_url(data_id, media_type, is_video)
    };
    let preview_url = if data_id.is_empty() {
        String::new()
    } else {
        nozomi_thumb_url(data_id, media_type)
    };
    let mut page_urls = Vec::new();
    if let Some(arr) = media_entries {
        for m in arr {
            if let Some(did) = m
                .get("dataid")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
            {
                let mt = m.get("type").and_then(Value::as_str).unwrap_or("jpg");
                let vid = m.get("is_video").and_then(Value::as_bool).unwrap_or(false);
                page_urls.push(nozomi_media_url(did, mt, vid));
            }
        }
    }
    if page_urls.is_empty() && !file_url.is_empty() {
        page_urls.push(file_url.clone());
    }

    let mut tags = Vec::new();
    let mut artist_name = String::new();
    for field in ["artist", "copyright", "character", "general"] {
        if let Some(arr) = raw.get(field).and_then(Value::as_array) {
            for entry in arr {
                if let Some(t) = entry
                    .get("tag")
                    .and_then(Value::as_str)
                    .filter(|s| !s.is_empty())
                {
                    if field == "artist" && artist_name.is_empty() {
                        artist_name = t.to_string();
                    }
                    tags.push(t.to_string());
                }
            }
        }
    }
    let nozomi_base = nozomi_base_url();
    let mut media_headers = BTreeMap::new();
    media_headers.insert("Origin".into(), nozomi_base.clone());
    media_headers.insert("Referer".into(), format!("{nozomi_base}/"));
    let primary_file_type = if is_video {
        "video"
    } else if media_type.eq_ignore_ascii_case("gif") {
        "gif"
    } else {
        "photo"
    };
    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title: if !artist_name.is_empty() {
            format!("{artist_name} #{id}")
        } else {
            format!("Nozomi #{id}")
        },
        author_id: artist_name.clone(),
        author_name: artist_name,
        author_avatar_url: String::new(),
        rating: "q".into(),
        width: primary
            .get("width")
            .or_else(|| raw.get("width"))
            .and_then(Value::as_i64)
            .unwrap_or(0) as i32,
        height: primary
            .get("height")
            .or_else(|| raw.get("height"))
            .and_then(Value::as_i64)
            .unwrap_or(0) as i32,
        score: 0,
        favorite_count: 0,
        md5: data_id.to_string(),
        preview_url,
        sample_url: String::new(),
        file_url,
        page_urls,
        tags,
        media_headers,
        description: String::new(),
        source_url: format!("{nozomi_base}/post/{id}.html"),
        primary_file_type: primary_file_type.into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: raw
            .get("date")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    })
}

fn sanitize_nozomi_tag(tag: &str) -> String {
    tag.trim()
        .to_ascii_lowercase()
        .replace(' ', "_")
        .replace(['/', '#', '%'], "")
}

async fn fetch_nozomi_index_ids(
    client: &reqwest::Client,
    url: &str,
    range: Option<(usize, usize)>,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<u32>, PtiloError> {
    let base = nozomi_base_url();
    let mut headers = build_headers(creds, Some(&format!("{base}/")), Some(&base));
    headers.insert(ACCEPT_ENCODING, HeaderValue::from_static("identity"));
    if let Some((start, end)) = range
        && let Ok(v) = HeaderValue::from_str(&format!("bytes={start}-{end}"))
    {
        headers.insert(RANGE, v);
    }
    let resp = client
        .get(url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("nozomi index request failed: {e}"),
        })?;
    let status = resp.status().as_u16();
    if status == 404 || status == 416 {
        return Ok(Vec::new());
    }
    if status != 200 && status != 206 {
        return Err(PtiloError::Internal {
            message: format!("nozomi index HTTP {status}"),
        });
    }
    let bytes = resp.bytes().await.map_err(|e| PtiloError::Internal {
        message: format!("nozomi index read failed: {e}"),
    })?;
    Ok(decode_nozomi_u32_ids(&bytes))
}

pub async fn search_nozomi(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let page = req.page.max(1) as usize;
    let limit = req.limit.clamp(1, 64) as usize;
    let popular =
        req.sort.eq_ignore_ascii_case("popular_desc") || req.sort.eq_ignore_ascii_case("popular");
    let client = build_http_client(&req.credentials, 20)?;
    let content_base = nozomi_content_url();
    let nozomi_base = nozomi_base_url();

    let mut positive = Vec::new();
    let mut negative = Vec::new();
    let mut raw_tokens = req.tags.clone();
    if !req.query.trim().is_empty() {
        raw_tokens.extend(req.query.split_whitespace().map(ToOwned::to_owned));
    }
    for tok in raw_tokens {
        let t = tok.trim();
        if let Some(neg) = t.strip_prefix('-') {
            let s = sanitize_nozomi_tag(neg);
            if !s.is_empty() {
                negative.push(s);
            }
        } else {
            let s = sanitize_nozomi_tag(t);
            if !s.is_empty() {
                positive.push(s);
            }
        }
    }

    let tag_url = |tag: &str| {
        let enc: String = url::form_urlencoded::byte_serialize(tag.as_bytes()).collect();
        if popular {
            format!("{content_base}/nozomi/popular/{enc}-Popular.nozomi")
        } else {
            format!("{content_base}/nozomi/{enc}.nozomi")
        }
    };

    let offset_bytes = (page - 1) * limit * 4;
    let end_bytes = offset_bytes + (limit * 4) - 1;
    let base_index = if popular {
        format!("{content_base}/index-Popular.nozomi")
    } else {
        nozomi_index_url()
    };

    let ids: Vec<u32> = if positive.is_empty() && negative.is_empty() {
        fetch_nozomi_index_ids(
            &client,
            &base_index,
            Some((offset_bytes, end_bytes)),
            &req.credentials,
        )
        .await?
        .into_iter()
        .take(limit)
        .collect()
    } else if positive.len() == 1 && negative.is_empty() {
        fetch_nozomi_index_ids(
            &client,
            &tag_url(&positive[0]),
            Some((offset_bytes, end_bytes)),
            &req.credentials,
        )
        .await?
        .into_iter()
        .take(limit)
        .collect()
    } else {
        let mut neg_set: HashSet<u32> = HashSet::new();
        for ntag in &negative {
            if let Ok(nids) =
                fetch_nozomi_index_ids(&client, &tag_url(ntag), None, &req.credentials).await
            {
                neg_set.extend(nids);
            }
        }
        let mut base_ids = if positive.is_empty() {
            fetch_nozomi_index_ids(
                &client,
                &base_index,
                Some((0, (page * limit * 8).saturating_sub(1))),
                &req.credentials,
            )
            .await?
        } else {
            let mut acc =
                fetch_nozomi_index_ids(&client, &tag_url(&positive[0]), None, &req.credentials)
                    .await?;
            for ptag in positive.iter().skip(1) {
                let next_set: HashSet<u32> =
                    fetch_nozomi_index_ids(&client, &tag_url(ptag), None, &req.credentials)
                        .await?
                        .into_iter()
                        .collect();
                acc.retain(|id| next_set.contains(id));
            }
            acc
        };
        if !neg_set.is_empty() {
            base_ids.retain(|id| !neg_set.contains(id));
        }
        base_ids
            .into_iter()
            .skip((page - 1) * limit)
            .take(limit)
            .collect()
    };

    let source_id = req.source_id.clone();
    let creds = req.credentials.clone();
    let posts: Vec<ExternalPostItem> = stream::iter(ids.iter().copied().map(|id| {
        let c = client.clone();
        let sid = source_id.clone();
        let cr = creds.clone();
        let cbase = content_base.clone();
        let nbase = nozomi_base.clone();
        async move {
            let post_url = format!("{cbase}/post/{}.json", nozomi_data_path(&id.to_string()));
            let headers = build_headers(&cr, Some(&format!("{nbase}/")), Some(&nbase));
            let resp = c.get(&post_url).headers(headers).send().await.ok()?;
            if !resp.status().is_success() {
                return None;
            }
            let val: Value = resp.json().await.ok()?;
            parse_nozomi_post_json(&sid, &val)
        }
    }))
    .buffer_unordered(8)
    .filter_map(|opt| async move { opt })
    .collect()
    .await;

    let has_next = ids.len() >= limit;
    Ok(ExternalSearchResponse {
        items: posts,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "engine": "nozomi", "page": page, "resolvedIds": ids.len() }),
    })
}

pub async fn fetch_nozomi_post(
    source_id: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let url = format!(
        "{}/post/{}.json",
        nozomi_content_url(),
        nozomi_data_path(post_id)
    );
    let client = build_http_client(creds, 20)?;
    let base = nozomi_base_url();
    let headers = build_headers(creds, Some(&format!("{base}/")), Some(&base));
    let resp = client
        .get(&url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("nozomi detail failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::NotFound {
            message: format!("nozomi post {post_id} HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("nozomi detail parse failed: {e}"),
    })?;
    parse_nozomi_post_json(source_id, &raw).ok_or_else(|| PtiloError::NotFound {
        message: format!("nozomi post {post_id} invalid payload"),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn shimmie2_xml_parser_handles_posts_and_relative_urls() {
        let xml = r#"<posts count="1">
            <post id="4201" md5="abc123" file_url="/_images/abc123/4201.png"
                  preview_url="/_thumbs/abc123/thumb.jpg" width="1920" height="1080"
                  rating="s" tags="arknights ptilopsis &amp;owl" score="17" author="hibernal" />
        </posts>"#;
        let items = parse_shimmie2_xml_posts("booru.shimmie2", "https://shimmie.example", xml);
        assert_eq!(items.len(), 1);
        assert_eq!(items[0].native_id, "4201");
        assert_eq!(
            items[0].file_url,
            "https://shimmie.example/_images/abc123/4201.png"
        );
        assert_eq!(items[0].tags, vec!["arknights", "ptilopsis", "&owl"]);
        assert_eq!(items[0].score, 17);
    }

    #[test]
    fn eshuushuu_and_hybooru_parsers_extract_core_fields() {
        let es_base = https_host(&["e-shuushuu", "net"]);
        let es = parse_eshuushuu_post_json(
            "booru.eshuushuu",
            &es_base,
            &json!({
                "image_id": 9981,
                "url": "/images/2026-12-07-9981.png",
                "thumbnail_url": "/images/thumbs/2026-12-07-9981.jpeg",
                "width": 1200,
                "height": 1600,
                "favorites": 55,
                "user": { "user_id": 7, "username": "alice" },
                "tags": [{ "tag_id": 1, "title": "blue eyes" }]
            }),
        )
        .expect("eshuushuu post");
        assert_eq!(es.native_id, "9981");
        assert_eq!(es.file_url, format!("{es_base}/images/2026-12-07-9981.png"));
        assert_eq!(es.author_name, "alice");
        assert_eq!(es.tags, vec!["blue eyes"]);
    }

    #[test]
    fn nozomi_binary_index_and_post_parser_work() {
        assert_eq!(nozomi_data_path("123456"), "6/45/123456");
        let bytes = [0, 0, 0, 10, 0, 0, 1, 2];
        assert_eq!(decode_nozomi_u32_ids(&bytes), vec![10, 258]);

        let post = parse_nozomi_post_json(
            "booru.nozomi",
            &json!({
                "postid": 123456,
                "dataid": "abcdef987",
                "type": "png",
                "width": 1440,
                "height": 2560,
                "artist": [{ "tag": "demo_artist" }],
                "general": [{ "tag": "solo" }]
            }),
        )
        .expect("nozomi post");
        assert_eq!(post.native_id, "123456");
        assert!(post.file_url.ends_with("/7/98/abcdef987.webp"));
        assert_eq!(post.author_name, "demo_artist");
        assert_eq!(
            post.media_headers.get("Referer").map(String::as_str),
            Some(format!("{}/", nozomi_base_url()).as_str())
        );
    }
}
