use std::collections::BTreeMap;

use ptilo_contracts::PtiloError;
use ptilo_network::{BooruEngineKind, plan_booru_query};
use serde_json::{Value, json};

use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine, build_http_client, https_host,
};

const ENGINE_UA: &str = "Venire-Ptilo-Rust/1.0 (BooruFlow+Prisma)";

// ─────────────────────────────────────────────────────────────────────────────
// 1. Wallhaven (fused from vendor/BooruFlow/rust/src/booru/adapters/wallhaven.rs)
// ─────────────────────────────────────────────────────────────────────────────

pub fn wallhaven_purity_bits(ratings: &[String], allow_nsfw: bool) -> &'static str {
    if ratings.is_empty() {
        return if allow_nsfw { "111" } else { "110" };
    }
    let mut sfw = false;
    let mut sketchy = false;
    let mut nsfw = false;
    for r in ratings {
        match r.trim().to_ascii_lowercase().as_str() {
            "g" | "s" | "safe" | "general" | "sfw" => sfw = true,
            "q" | "sensitive" | "questionable" | "sketchy" => sketchy = true,
            "e" | "explicit" | "nsfw" => nsfw = true,
            _ => {}
        }
    }
    match (sfw, sketchy, nsfw) {
        (true, false, false) => "100",
        (false, true, false) => "010",
        (false, false, true) => "001",
        (true, true, false) => "110",
        (true, false, true) => "101",
        (false, true, true) => "011",
        _ => "111",
    }
}

pub fn wallhaven_sorting(sort: &str) -> (&'static str, &'static str) {
    match sort.trim().to_ascii_lowercase().as_str() {
        "oldest" | "date_asc" => ("date_added", "asc"),
        "relevance" => ("relevance", "desc"),
        "hot" => ("hot", "desc"),
        "views" => ("views", "desc"),
        "favorites" | "popular_desc" | "toplist" => ("favorites", "desc"),
        "random" => ("random", "desc"),
        _ => ("date_added", "desc"),
    }
}

pub fn parse_wallhaven_cursor(
    cursor: Option<&str>,
    fallback_page: u32,
) -> Result<(u32, Option<String>), PtiloError> {
    let Some(raw) = cursor.map(str::trim).filter(|s| !s.is_empty()) else {
        return Ok((fallback_page.max(1), None));
    };
    let mut parts = raw.splitn(2, ':');
    let page = parts
        .next()
        .and_then(|v| v.parse::<u32>().ok())
        .filter(|p| *p > 0)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("invalid wallhaven cursor: {raw}"),
        })?;
    let seed = parts
        .next()
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned);
    if seed
        .as_deref()
        .is_some_and(|s| !s.bytes().all(|b| b.is_ascii_alphanumeric()))
    {
        return Err(PtiloError::InvalidArgument {
            message: format!("unsafe wallhaven seed in cursor: {raw}"),
        });
    }
    Ok((page, seed))
}

pub fn format_wallhaven_cursor(page: u32, seed: Option<&str>) -> String {
    match seed {
        Some(s) if !s.is_empty() => format!("{page}:{s}"),
        _ => page.to_string(),
    }
}

pub fn parse_wallhaven_post(source_id: &str, value: &Value) -> Option<ExternalPostItem> {
    let id = value.get("id").and_then(Value::as_str)?.trim();
    if id.is_empty() || !id.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'-') {
        return None;
    }
    let width = value
        .get("dimension_x")
        .and_then(Value::as_i64)
        .unwrap_or(1920) as i32;
    let height = value
        .get("dimension_y")
        .and_then(Value::as_i64)
        .unwrap_or(1080) as i32;
    let preview_url = value
        .pointer("/thumbs/original")
        .or_else(|| value.pointer("/thumbs/large"))
        .or_else(|| value.get("path"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let file_url = value
        .get("path")
        .and_then(Value::as_str)
        .unwrap_or(&preview_url)
        .to_string();
    let tags: Vec<String> = value
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|t| t.get("name").and_then(Value::as_str).or_else(|| t.as_str()))
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    let author = value
        .pointer("/uploader/username")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("wallhaven")
        .to_string();
    let purity = value.get("purity").and_then(Value::as_str).unwrap_or("sfw");
    let rating = match purity {
        "nsfw" => "e",
        "sketchy" => "q",
        _ => "g",
    };
    let favs = value.get("favorites").and_then(Value::as_i64).unwrap_or(0) as i32;
    let title = if tags.is_empty() {
        format!("Wallhaven #{id}")
    } else {
        tags.iter().take(3).cloned().collect::<Vec<_>>().join(" ")
    };

    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.to_string(),
        title,
        author_id: author.clone(),
        author_name: author,
        author_avatar_url: String::new(),
        rating: rating.into(),
        width,
        height,
        score: favs,
        favorite_count: favs,
        md5: String::new(),
        preview_url,
        file_url: file_url.clone(),
        page_urls: if file_url.is_empty() {
            vec![]
        } else {
            vec![file_url]
        },
        tags,
        media_headers: BTreeMap::new(),
        description: String::new(),
        source_url: value
            .get("url")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| format!("{}/w/{id}", https_host(&["wallhaven", "cc"]))),
        primary_file_type: "photo".into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: value
            .get("created_at")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    })
}

pub async fn search_wallhaven(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base = req.credentials.effective_base(
        ExternalSiteEngine::Wallhaven,
        &req.source_id,
        &req.base_url,
    );
    let api_base = if base.ends_with("/api/v1") {
        base
    } else {
        format!("{base}/api/v1")
    };
    let (page, seed) = parse_wallhaven_cursor(req.cursor.as_deref(), req.page)?;
    let (sorting, order) = wallhaven_sorting(&req.sort);
    let q = if !req.query.trim().is_empty() {
        req.query.trim().to_string()
    } else {
        req.tags.join(" ")
    };
    let purity = wallhaven_purity_bits(&req.ratings, req.credentials.allow_nsfw);
    let mut url = reqwest::Url::parse(&format!("{api_base}/search")).map_err(|e| {
        PtiloError::InvalidArgument {
            message: format!("invalid wallhaven base url: {e}"),
        }
    })?;
    {
        let mut qp = url.query_pairs_mut();
        qp.append_pair("sorting", sorting);
        qp.append_pair("order", order);
        qp.append_pair("categories", "010");
        qp.append_pair("purity", purity);
        qp.append_pair("page", &page.to_string());
        if !q.is_empty() {
            qp.append_pair("q", &q);
        }
        if let Some(ref s) = seed {
            qp.append_pair("seed", s);
        }
    }
    let client = build_http_client(&req.credentials.proxy_url, 20)?;
    let mut rb = client.get(url.clone()).header("User-Agent", ENGINE_UA);
    if !req.credentials.api_key.trim().is_empty() {
        rb = rb.header("X-API-Key", req.credentials.api_key.trim());
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("wallhaven request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("wallhaven HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("wallhaven json parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = raw
        .get("data")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| parse_wallhaven_post(&req.source_id, v))
                .collect()
        })
        .unwrap_or_default();
    let current = raw
        .pointer("/meta/current_page")
        .and_then(Value::as_u64)
        .unwrap_or(page as u64) as u32;
    let last = raw
        .pointer("/meta/last_page")
        .and_then(Value::as_u64)
        .unwrap_or(current as u64) as u32;
    let next_seed = raw
        .pointer("/meta/seed")
        .and_then(Value::as_str)
        .map(ToOwned::to_owned)
        .or(seed);
    let has_next = current < last && !items.is_empty();
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| format_wallhaven_cursor(current + 1, next_seed.as_deref())),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url.as_str(), "purity": purity }),
    })
}

pub async fn fetch_wallhaven_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let api_base = if base_url.ends_with("/api/v1") {
        base_url.to_string()
    } else {
        format!("{base_url}/api/v1")
    };
    let client = build_http_client(&creds.proxy_url, 20)?;
    let mut rb = client
        .get(format!("{api_base}/w/{post_id}"))
        .header("User-Agent", ENGINE_UA);
    if !creds.api_key.trim().is_empty() {
        rb = rb.header("X-API-Key", creds.api_key.trim());
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("wallhaven detail failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("wallhaven detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("wallhaven detail json parse failed: {e}"),
    })?;
    let data = raw.get("data").unwrap_or(&raw);
    parse_wallhaven_post(source_id, data).ok_or_else(|| PtiloError::NotFound {
        message: format!("wallhaven post not found: {post_id}"),
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. Anime-Pictures (fused from vendor/BooruFlow/rust/src/booru/adapters/anime_pictures.rs)
// ─────────────────────────────────────────────────────────────────────────────

pub fn anime_pictures_order_by(sort: &str) -> Option<&'static str> {
    match sort.trim().to_ascii_lowercase().as_str() {
        "oldest" | "date_asc" => Some("date_r"),
        "score" | "popular_desc" => Some("rating"),
        "views" => Some("views"),
        "file_size" => Some("size"),
        "tag_count" => Some("tag_num"),
        _ => None,
    }
}

pub fn anime_pictures_original_url(file_url: &str) -> Result<String, PtiloError> {
    if file_url.starts_with("https://") {
        return Ok(file_url.to_string());
    }
    let segments: Vec<&str> = file_url
        .trim_start_matches('/')
        .split('/')
        .filter(|s| !s.is_empty())
        .collect();
    if segments.is_empty() || segments.iter().any(|s| matches!(*s, "." | "..")) {
        return Err(PtiloError::InvalidArgument {
            message: format!("unsafe anime-pictures file_url: {file_url}"),
        });
    }
    let base = format!(
        "{}/pictures/download_image/",
        https_host(&["api", "anime-pictures", "net"])
    );
    let mut url = reqwest::Url::parse(&base).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    {
        let mut path = url.path_segments_mut().map_err(|_| PtiloError::Internal {
            message: "cannot build anime-pictures download url".into(),
        })?;
        path.pop_if_empty().extend(segments);
    }
    Ok(url.to_string())
}

pub fn parse_anime_pictures_post(source_id: &str, value: &Value) -> Option<ExternalPostItem> {
    let id = value.get("id").and_then(|v| {
        v.as_u64()
            .map(|n| n.to_string())
            .or_else(|| v.as_str().map(ToOwned::to_owned))
    })?;
    let md5 = value
        .get("md5")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let valid_md5 = md5.len() == 32 && md5.bytes().all(|b| b.is_ascii_hexdigit());
    let opreview_host = https_host(&["opreviews", "anime-pictures", "net"]);
    let preview_url = if valid_md5 {
        let prefix = &md5[..3];
        format!("{opreview_host}/{prefix}/{md5}_cp.avif")
    } else {
        String::new()
    };
    let sample_url = if valid_md5 {
        let prefix = &md5[..3];
        format!("{opreview_host}/{prefix}/{md5}_bp.avif")
    } else {
        String::new()
    };
    let file_url = value
        .get("file_url")
        .and_then(Value::as_str)
        .and_then(|u| anime_pictures_original_url(u).ok())
        .unwrap_or_else(|| {
            if !sample_url.is_empty() {
                sample_url.clone()
            } else {
                preview_url.clone()
            }
        });
    if preview_url.is_empty() && file_url.is_empty() {
        return None;
    }
    let rating = match value.get("erotics").and_then(Value::as_u64).unwrap_or(0) {
        0 => "g",
        1 => "s",
        2 => "q",
        _ => "e",
    };
    let tags: Vec<String> = value
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let inner = item.get("tag").unwrap_or(item);
                    inner
                        .get("tag")
                        .or_else(|| inner.get("name"))
                        .and_then(Value::as_str)
                        .map(ToOwned::to_owned)
                })
                .collect()
        })
        .unwrap_or_default();
    let author = value
        .pointer("/user/name")
        .or_else(|| value.get("user_name"))
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("anime-pictures")
        .to_string();
    let score = value.get("score").and_then(Value::as_i64).unwrap_or(0) as i32;
    let title = if tags.is_empty() {
        format!("Anime-Pictures #{id}")
    } else {
        tags.iter().take(3).cloned().collect::<Vec<_>>().join(" ")
    };

    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title,
        author_id: author.clone(),
        author_name: author,
        author_avatar_url: String::new(),
        rating: rating.into(),
        width: value.get("width").and_then(Value::as_i64).unwrap_or(900) as i32,
        height: value.get("height").and_then(Value::as_i64).unwrap_or(1200) as i32,
        score,
        favorite_count: score,
        md5,
        preview_url,
        file_url: file_url.clone(),
        page_urls: if file_url.is_empty() {
            vec![]
        } else {
            vec![file_url]
        },
        tags,
        media_headers: BTreeMap::new(),
        description: String::new(),
        source_url: format!("{}/posts/{id}", https_host(&["anime-pictures", "net"])),
        primary_file_type: "photo".into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: value
            .get("pubtime")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    })
}

pub async fn search_anime_pictures(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base = req.credentials.effective_base(
        ExternalSiteEngine::AnimePictures,
        &req.source_id,
        &req.base_url,
    );
    let api_base = if base.ends_with("/api/v3") {
        base
    } else {
        format!("{base}/api/v3")
    };
    let page = req
        .cursor
        .as_deref()
        .and_then(|c| c.parse::<u32>().ok())
        .unwrap_or_else(|| req.page.saturating_sub(1));
    let q = if !req.query.trim().is_empty() {
        req.query.trim().to_string()
    } else {
        req.tags.join(" ")
    };
    let mut url = reqwest::Url::parse(&format!("{api_base}/posts")).map_err(|e| {
        PtiloError::InvalidArgument {
            message: format!("invalid anime-pictures base url: {e}"),
        }
    })?;
    {
        let mut qp = url.query_pairs_mut();
        qp.append_pair("page", &page.to_string());
        qp.append_pair("lang", "en");
        qp.append_pair("ldate", "0");
        if !q.is_empty() {
            qp.append_pair("search_tag", &q);
        }
        if let Some(ob) = anime_pictures_order_by(&req.sort) {
            qp.append_pair("order_by", ob);
        }
    }
    let client = build_http_client(&req.credentials.proxy_url, 20)?;
    let resp = client
        .get(url.clone())
        .header("User-Agent", ENGINE_UA)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("anime-pictures request failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("anime-pictures HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("anime-pictures json parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = raw
        .get("posts")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| parse_anime_pictures_post(&req.source_id, v))
                .collect()
        })
        .unwrap_or_default();
    let max_pages = raw
        .get("max_pages")
        .or_else(|| raw.get("pages"))
        .and_then(Value::as_u64)
        .map(|n| n as u32);
    let exhausted = items.is_empty() || max_pages.is_some_and(|m| page + 1 >= m);
    Ok(ExternalSearchResponse {
        items,
        next_cursor: (!exhausted).then(|| (page + 1).to_string()),
        has_next_page: !exhausted,
        plan: json!({ "requestUrl": url.as_str(), "page": page }),
    })
}

pub async fn fetch_anime_pictures_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let api_base = if base_url.ends_with("/api/v3") {
        base_url.to_string()
    } else {
        format!("{base_url}/api/v3")
    };
    let client = build_http_client(&creds.proxy_url, 20)?;
    let resp = client
        .get(format!("{api_base}/posts/{post_id}"))
        .header("User-Agent", ENGINE_UA)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("anime-pictures detail failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("anime-pictures detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("anime-pictures detail json parse failed: {e}"),
    })?;
    let mut post = raw.get("post").cloned().unwrap_or_else(|| raw.clone());
    if let Some(obj) = post.as_object_mut() {
        for key in ["file_url", "tags", "user", "user_name"] {
            if let Some(v) = raw.get(key) {
                obj.insert(key.to_string(), v.clone());
            }
        }
    }
    parse_anime_pictures_post(source_id, &post).ok_or_else(|| PtiloError::NotFound {
        message: format!("anime-pictures post not found: {post_id}"),
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. e621 / e926 (fused from vendor/Prisma e621Json dialect)
// ─────────────────────────────────────────────────────────────────────────────

pub fn parse_e621_post(source_id: &str, value: &Value) -> Option<ExternalPostItem> {
    let id = value.get("id")?.as_u64()?.to_string();
    let file_url = value
        .pointer("/file/url")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let preview_url = value
        .pointer("/sample/url")
        .or_else(|| value.pointer("/preview/url"))
        .or_else(|| value.pointer("/file/url"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let mut tags = Vec::new();
    let mut artist = String::new();
    if let Some(tag_obj) = value.get("tags").and_then(Value::as_object) {
        if let Some(artists) = tag_obj.get("artist").and_then(Value::as_array) {
            for a in artists.iter().filter_map(Value::as_str) {
                if artist.is_empty() && a != "conditional_dnp" {
                    artist = a.to_string();
                }
                tags.push(a.to_string());
            }
        }
        for group in ["character", "copyright", "species", "general", "meta"] {
            if let Some(arr) = tag_obj.get(group).and_then(Value::as_array) {
                for t in arr.iter().filter_map(Value::as_str) {
                    tags.push(t.to_string());
                }
            }
        }
    }
    if artist.is_empty() {
        artist = source_id.to_string();
    }
    let ext = value
        .pointer("/file/ext")
        .and_then(Value::as_str)
        .unwrap_or("");
    let primary_type = match ext {
        "webm" | "mp4" => "video",
        "gif" => "gif",
        _ => "photo",
    };
    let score = value
        .pointer("/score/total")
        .and_then(Value::as_i64)
        .unwrap_or(0) as i32;
    let fav = value.get("fav_count").and_then(Value::as_i64).unwrap_or(0) as i32;
    let title = if tags.is_empty() {
        format!("#{id}")
    } else {
        tags.iter().take(3).cloned().collect::<Vec<_>>().join(" ")
    };

    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title,
        author_id: artist.clone(),
        author_name: artist,
        author_avatar_url: String::new(),
        rating: value
            .get("rating")
            .and_then(Value::as_str)
            .unwrap_or("s")
            .to_string(),
        width: value
            .pointer("/file/width")
            .and_then(Value::as_i64)
            .unwrap_or(900) as i32,
        height: value
            .pointer("/file/height")
            .and_then(Value::as_i64)
            .unwrap_or(1200) as i32,
        score,
        favorite_count: fav,
        md5: value
            .pointer("/file/md5")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        preview_url,
        file_url: file_url.clone(),
        page_urls: if file_url.is_empty() {
            vec![]
        } else {
            vec![file_url]
        },
        tags,
        media_headers: BTreeMap::new(),
        description: value
            .get("description")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        source_url: format!("{}/posts/{id}", https_host(&["e926", "net"])),
        primary_file_type: primary_type.into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: value
            .get("created_at")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    })
}

pub async fn search_e621(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::E621, &req.source_id, &req.base_url);
    let mut tags: Vec<String> = if !req.tags.is_empty() {
        req.tags.clone()
    } else {
        req.query
            .split_whitespace()
            .map(ToOwned::to_owned)
            .collect()
    };
    if !req.credentials.allow_nsfw && !tags.iter().any(|t| t.starts_with("rating:")) {
        tags.push("rating:s".into());
    }
    if req.sort == "popular_desc" && !tags.iter().any(|t| t.starts_with("order:")) {
        tags.push("order:favcount".into());
    }
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 100);
    let encoded: String = url::form_urlencoded::byte_serialize(tags.join(" ").as_bytes()).collect();
    let url = format!("{base}/posts.json?tags={encoded}&page={page}&limit={limit}");
    let client = build_http_client(&req.credentials.proxy_url, 20)?;
    let mut rb = client.get(&url).header("User-Agent", ENGINE_UA);
    if !req.credentials.username.is_empty() && !req.credentials.api_key.is_empty() {
        rb = rb.basic_auth(&req.credentials.username, Some(&req.credentials.api_key));
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("e621 request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("e621 HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("e621 json parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = raw
        .get("posts")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| parse_e621_post(&req.source_id, v))
                .collect()
        })
        .unwrap_or_default();
    let has_next = items.len() >= limit as usize;
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "tags": tags }),
    })
}

pub async fn fetch_e621_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let client = build_http_client(&creds.proxy_url, 20)?;
    let mut rb = client
        .get(format!("{base_url}/posts/{post_id}.json"))
        .header("User-Agent", ENGINE_UA);
    if !creds.username.is_empty() && !creds.api_key.is_empty() {
        rb = rb.basic_auth(&creds.username, Some(&creds.api_key));
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("e621 detail failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("e621 detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("e621 detail json parse failed: {e}"),
    })?;
    let post = raw.get("post").unwrap_or(&raw);
    parse_e621_post(source_id, post).ok_or_else(|| PtiloError::NotFound {
        message: format!("e621 post not found: {post_id}"),
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. Classic Booru (Danbooru / Moebooru / Gelbooru + Safebooru / Rule34 / Realbooru)
// ─────────────────────────────────────────────────────────────────────────────

fn to_classic_engine(engine: ExternalSiteEngine) -> BooruEngineKind {
    match engine {
        ExternalSiteEngine::Moebooru => BooruEngineKind::Moebooru,
        ExternalSiteEngine::Gelbooru => BooruEngineKind::Gelbooru,
        _ => BooruEngineKind::Danbooru,
    }
}

pub async fn search_classic_booru(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let classic = to_classic_engine(req.engine);
    let base = req
        .credentials
        .effective_base(req.engine, &req.source_id, &req.base_url);
    let raw_tags: Vec<String> = if !req.tags.is_empty() {
        req.tags.clone()
    } else {
        req.query
            .split_whitespace()
            .map(ToOwned::to_owned)
            .collect()
    };
    let plan = plan_booru_query(classic, &raw_tags)?;
    let remote_query = plan.remote_tags.join(" ");
    let encoded: String = url::form_urlencoded::byte_serialize(remote_query.as_bytes()).collect();
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 100);
    let mut url = match classic {
        BooruEngineKind::Danbooru => {
            format!("{base}/posts.json?tags={encoded}&page={page}&limit={limit}")
        }
        BooruEngineKind::Moebooru => {
            format!("{base}/post.json?tags={encoded}&page={page}&limit={limit}")
        }
        BooruEngineKind::Gelbooru => {
            let pid = page.saturating_sub(1);
            let mut u = format!(
                "{base}/index.php?page=dapi&s=post&q=index&json=1&tags={encoded}&pid={pid}&limit={limit}"
            );
            if !req.credentials.api_key.is_empty() && !req.credentials.user_id.is_empty() {
                u.push_str(&format!(
                    "&api_key={}&user_id={}",
                    req.credentials.api_key, req.credentials.user_id
                ));
            }
            u
        }
    };
    if classic == BooruEngineKind::Danbooru
        && !req.credentials.username.is_empty()
        && !req.credentials.api_key.is_empty()
    {
        url.push_str(&format!(
            "&login={}&api_key={}",
            req.credentials.username, req.credentials.api_key
        ));
    }

    let client = build_http_client(&req.credentials.proxy_url, 20)?;
    let mut rb = client.get(&url).header("User-Agent", ENGINE_UA);
    if !req.credentials.cookie.is_empty() {
        rb = rb.header("Cookie", req.credentials.cookie.trim());
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("booru request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("booru HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("booru json parse failed: {e}"),
    })?;
    let mut posts = crate::booru_client::normalize_booru_response(classic, &req.source_id, &raw);
    if !plan.local_post_filter_tags.is_empty() {
        posts.retain(|p| {
            plan.local_post_filter_tags.iter().all(|req_tag| {
                if let Some(exc) = req_tag.strip_prefix('-') {
                    !p.tags.iter().any(|t| t.eq_ignore_ascii_case(exc))
                } else {
                    p.tags.iter().any(|t| t.eq_ignore_ascii_case(req_tag))
                }
            })
        });
    }
    let has_next = posts.len() >= limit as usize;
    let items: Vec<ExternalPostItem> = posts
        .into_iter()
        .map(|p| ExternalPostItem {
            source_id: p.source_id,
            native_id: p.native_id.clone(),
            title: p.title,
            author_id: p.author_name.clone(),
            author_name: p.author_name,
            author_avatar_url: String::new(),
            rating: p.rating,
            width: p.width,
            height: p.height,
            score: p.score,
            favorite_count: p.favorite_count,
            md5: p.md5,
            preview_url: p.preview_url,
            file_url: p.file_url.clone(),
            page_urls: if p.file_url.is_empty() {
                vec![]
            } else {
                vec![p.file_url]
            },
            tags: p.tags,
            media_headers: BTreeMap::new(),
            description: String::new(),
            source_url: format!("{base}/posts/{}", p.native_id),
            primary_file_type: "photo".into(),
            creator_service: None,
            attachments: Vec::new(),
            published_at: None,
        })
        .collect();

    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: serde_json::to_value(&plan).unwrap_or_else(|_| json!({})),
    })
}

pub async fn fetch_classic_booru_post(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let classic = to_classic_engine(engine);
    let url = match classic {
        BooruEngineKind::Danbooru => format!("{base_url}/posts/{post_id}.json"),
        BooruEngineKind::Moebooru => format!("{base_url}/post.json?tags=id:{post_id}"),
        BooruEngineKind::Gelbooru => {
            let mut u =
                format!("{base_url}/index.php?page=dapi&s=post&q=index&json=1&id={post_id}");
            if !creds.api_key.is_empty() && !creds.user_id.is_empty() {
                u.push_str(&format!(
                    "&api_key={}&user_id={}",
                    creds.api_key, creds.user_id
                ));
            }
            u
        }
    };
    let client = build_http_client(&creds.proxy_url, 20)?;
    let resp = client
        .get(&url)
        .header("User-Agent", ENGINE_UA)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("booru detail failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("booru detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("booru detail parse failed: {e}"),
    })?;
    let wrapped = if raw.is_object() && classic == BooruEngineKind::Danbooru {
        json!([raw])
    } else {
        raw
    };
    let mut posts = crate::booru_client::normalize_booru_response(classic, source_id, &wrapped);
    let p = posts.pop().ok_or_else(|| PtiloError::NotFound {
        message: format!("booru post not found: {post_id}"),
    })?;
    Ok(ExternalPostItem {
        source_id: p.source_id,
        native_id: p.native_id.clone(),
        title: p.title,
        author_id: p.author_name.clone(),
        author_name: p.author_name,
        author_avatar_url: String::new(),
        rating: p.rating,
        width: p.width,
        height: p.height,
        score: p.score,
        favorite_count: p.favorite_count,
        md5: p.md5,
        preview_url: p.preview_url,
        file_url: p.file_url.clone(),
        page_urls: if p.file_url.is_empty() {
            vec![]
        } else {
            vec![p.file_url]
        },
        tags: p.tags,
        media_headers: BTreeMap::new(),
        description: String::new(),
        source_url: format!("{base_url}/posts/{}", p.native_id),
        primary_file_type: "photo".into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn wallhaven_purity_sorting_cursor_and_parser_match_booruflow() {
        assert_eq!(wallhaven_purity_bits(&[], false), "110");
        assert_eq!(
            wallhaven_purity_bits(&["questionable".into(), "explicit".into()], true),
            "011"
        );
        assert_eq!(wallhaven_sorting("popular_desc"), ("favorites", "desc"));
        assert_eq!(
            parse_wallhaven_cursor(Some("2:abc123"), 1).unwrap(),
            (2, Some("abc123".into()))
        );
        assert!(parse_wallhaven_cursor(Some("2:../bad"), 1).is_err());

        let fixture = json!({
            "id": "94x38z",
            "url": "https://cdn.example.invalid/w/94x38z",
            "purity": "sketchy",
            "dimension_x": 1920,
            "dimension_y": 1080,
            "favorites": 88,
            "path": "https://cdn.example.invalid/full/94/94x38z.jpg",
            "uploader": { "username": "Alice" },
            "thumbs": { "original": "https://cdn.example.invalid/orig/94/94x38z.jpg" }
        });
        let post = parse_wallhaven_post("booru.wallhaven", &fixture).unwrap();
        assert_eq!(post.native_id, "94x38z");
        assert_eq!(post.author_name, "Alice");
        assert_eq!(post.rating, "q");
        assert_eq!(
            post.preview_url,
            "https://cdn.example.invalid/orig/94/94x38z.jpg"
        );
    }

    #[test]
    fn anime_pictures_preview_download_url_and_rating_match_booruflow() {
        assert_eq!(anime_pictures_order_by("views"), Some("views"));
        let dl = anime_pictures_original_url("folder/a b.jpg").unwrap();
        assert!(dl.ends_with("/pictures/download_image/folder/a%20b.jpg"));
        assert!(anime_pictures_original_url("../secret.jpg").is_err());

        let fixture = json!({
            "id": 834153,
            "width": 1309,
            "height": 2000,
            "md5": "abcdef0123456789abcdef0123456789",
            "erotics": 1,
            "file_url": "834153-image.png",
            "user": { "name": "Alice" },
            "tags": [{ "tag": { "tag": "ptilopsis", "type": 1 } }]
        });
        let post = parse_anime_pictures_post("booru.anime_pictures", &fixture).unwrap();
        assert_eq!(post.rating, "s");
        assert_eq!(post.author_name, "Alice");
        assert!(
            post.preview_url
                .ends_with("/abc/abcdef0123456789abcdef0123456789_cp.avif")
        );
        assert!(
            post.file_url
                .ends_with("/pictures/download_image/834153-image.png")
        );
    }

    #[test]
    fn e621_parser_maps_nested_tags_and_media() {
        let fixture = json!({
            "id": 481209,
            "rating": "s",
            "score": { "total": 845 },
            "fav_count": 1420,
            "file": {
                "width": 1600,
                "height": 2000,
                "ext": "png",
                "md5": "0123456789abcdef0123456789abcdef",
                "url": "https://cdn.example.invalid/data/481209.png"
            },
            "sample": { "url": "https://cdn.example.invalid/sample/481209.jpg" },
            "tags": { "artist": ["feather_quill"], "general": ["owl", "library"] }
        });
        let post = parse_e621_post("e621", &fixture).unwrap();
        assert_eq!(post.author_name, "feather_quill");
        assert_eq!(post.score, 845);
        assert_eq!(post.favorite_count, 1420);
        assert!(post.tags.contains(&"owl".to_string()));
    }
}
