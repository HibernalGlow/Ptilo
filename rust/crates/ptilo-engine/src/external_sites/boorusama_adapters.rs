use std::collections::BTreeMap;

use base64::Engine;
use base64::engine::general_purpose::STANDARD as BASE64_STD;
use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine, build_http_client, https_host,
};

const ENGINE_UA: &str = "Venire-Ptilo-Rust/1.0 (Boorusama+Prisma)";

// ─────────────────────────────────────────────────────────────────────────────
// 1. Zerochan (ported from vendor/Boorusama packages/booru_clients/zerochan)
// ─────────────────────────────────────────────────────────────────────────────

pub fn parse_zerochan_post(source_id: &str, value: &Value) -> Option<ExternalPostItem> {
    let id = value.get("id").and_then(|v| {
        v.as_u64()
            .map(|n| n.to_string())
            .or_else(|| v.as_str().map(ToOwned::to_owned))
    })?;
    let width = value.get("width").and_then(Value::as_i64).unwrap_or(900) as i32;
    let height = value.get("height").and_then(Value::as_i64).unwrap_or(1200) as i32;
    let tags: Vec<String> = value
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    let primary_tag = value
        .get("tag")
        .or_else(|| value.get("primary"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let preview_url = value
        .get("thumbnail")
        .or_else(|| value.get("medium"))
        .or_else(|| value.get("large"))
        .or_else(|| value.get("full"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let file_url = value
        .get("full")
        .or_else(|| value.get("large"))
        .or_else(|| value.get("medium"))
        .or_else(|| value.get("thumbnail"))
        .and_then(Value::as_str)
        .unwrap_or(&preview_url)
        .to_string();
    if preview_url.is_empty() && file_url.is_empty() {
        return None;
    }
    let fav = value.get("fav").and_then(Value::as_i64).unwrap_or(0) as i32;
    let title = if !primary_tag.is_empty() {
        primary_tag.clone()
    } else if !tags.is_empty() {
        tags.iter().take(3).cloned().collect::<Vec<_>>().join(" ")
    } else {
        format!("Zerochan #{id}")
    };
    let source_url = value
        .get("source")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| format!("{}/{id}", https_host(&["www", "zerochan", "net"])));

    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id,
        title,
        author_id: primary_tag.clone(),
        author_name: if primary_tag.is_empty() {
            "zerochan".into()
        } else {
            primary_tag
        },
        author_avatar_url: String::new(),
        rating: "g".into(),
        width,
        height,
        score: fav,
        favorite_count: fav,
        md5: value
            .get("md5")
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
        media_headers: BTreeMap::from([(
            "Referer".into(),
            format!("{}/", https_host(&["www", "zerochan", "net"])),
        )]),
        description: String::new(),
        source_url,
        primary_file_type: "photo".into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: None,
    })
}

pub async fn search_zerochan(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::Zerochan, &req.source_id, &req.base_url);
    let q = if !req.tags.is_empty() {
        req.tags.join(",")
    } else {
        req.query.trim().replace(' ', ",")
    };
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 100);
    let sort = match req.sort.to_ascii_lowercase().as_str() {
        "popular_desc" | "favorites" | "fav" | "score" => "fav",
        "random" => "random",
        _ => "id",
    };
    let path = if q.is_empty() {
        format!("{base}/?json&p={page}&l={limit}&s={sort}")
    } else {
        let encoded: String = url::form_urlencoded::byte_serialize(q.as_bytes()).collect();
        format!("{base}/{encoded}?json&p={page}&l={limit}&s={sort}")
    };
    let client = build_http_client(&req.credentials, 20)?;
    let resp = client
        .get(&path)
        .header("User-Agent", ENGINE_UA)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("zerochan request failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("zerochan HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("zerochan json parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = raw
        .get("items")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| parse_zerochan_post(&req.source_id, v))
                .collect()
        })
        .unwrap_or_default();
    let has_next = items.len() >= limit as usize;
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": path, "sort": sort }),
    })
}

pub async fn fetch_zerochan_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let client = build_http_client(creds, 20)?;
    let resp = client
        .get(format!("{base_url}/{post_id}?json"))
        .header("User-Agent", ENGINE_UA)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("zerochan detail failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("zerochan detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("zerochan detail parse failed: {e}"),
    })?;
    parse_zerochan_post(source_id, &raw).ok_or_else(|| PtiloError::NotFound {
        message: format!("zerochan post not found: {post_id}"),
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. Sankaku REST v2 (ported from vendor/Boorusama packages/booru_clients)
// ─────────────────────────────────────────────────────────────────────────────

pub fn parse_sankaku_post(source_id: &str, value: &Value) -> Option<ExternalPostItem> {
    let id = value.get("id").and_then(|v| {
        v.as_u64()
            .map(|n| n.to_string())
            .or_else(|| v.as_str().map(ToOwned::to_owned))
    })?;
    let preview_url = value
        .get("sample_url")
        .or_else(|| value.get("preview_url"))
        .or_else(|| value.get("file_url"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let file_url = value
        .get("file_url")
        .and_then(Value::as_str)
        .unwrap_or(&preview_url)
        .to_string();
    if preview_url.is_empty() && file_url.is_empty() {
        return None;
    }
    let mut tags = Vec::new();
    let mut artist = String::new();
    if let Some(arr) = value.get("tags").and_then(Value::as_array) {
        for t in arr {
            if let Some(name) = t
                .get("name")
                .or_else(|| t.get("tagName"))
                .and_then(Value::as_str)
            {
                if artist.is_empty() && t.get("type").and_then(Value::as_i64) == Some(1) {
                    artist = name.to_string();
                }
                tags.push(name.to_string());
            } else if let Some(s) = t.as_str() {
                tags.push(s.to_string());
            }
        }
    }
    if artist.is_empty() {
        artist = value
            .pointer("/author/name")
            .and_then(Value::as_str)
            .unwrap_or("sankaku")
            .to_string();
    }
    let file_type = value
        .get("file_type")
        .and_then(Value::as_str)
        .unwrap_or_default();
    let primary_type = if file_type.starts_with("video/") {
        "video"
    } else if file_type == "image/gif" {
        "gif"
    } else {
        "photo"
    };
    let score = value
        .get("total_score")
        .and_then(Value::as_i64)
        .unwrap_or(0) as i32;
    let fav = value.get("fav_count").and_then(Value::as_i64).unwrap_or(0) as i32;
    let title = if tags.is_empty() {
        format!("Sankaku #{id}")
    } else {
        tags.iter().take(3).cloned().collect::<Vec<_>>().join(" ")
    };

    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title,
        author_id: value
            .pointer("/author/id")
            .and_then(Value::as_u64)
            .map(|n| n.to_string())
            .unwrap_or_else(|| artist.clone()),
        author_name: artist,
        author_avatar_url: value
            .pointer("/author/avatar")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        rating: value
            .get("rating")
            .and_then(Value::as_str)
            .unwrap_or("s")
            .to_string(),
        width: value.get("width").and_then(Value::as_i64).unwrap_or(900) as i32,
        height: value.get("height").and_then(Value::as_i64).unwrap_or(1200) as i32,
        score,
        favorite_count: fav,
        md5: value
            .get("md5")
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
        media_headers: BTreeMap::from([(
            "Referer".into(),
            format!("{}/", https_host(&["chan", "sankakucomplex", "com"])),
        )]),
        description: String::new(),
        source_url: format!(
            "{}/posts/{id}",
            https_host(&["beta", "sankakucomplex", "com"])
        ),
        primary_file_type: primary_type.into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: value
            .pointer("/created_at/s")
            .and_then(Value::as_i64)
            .map(|s| s.to_string()),
    })
}

pub async fn search_sankaku(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::Sankaku, &req.source_id, &req.base_url);
    let mut tags = if !req.tags.is_empty() {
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
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 100);
    let encoded: String = url::form_urlencoded::byte_serialize(tags.join(" ").as_bytes()).collect();
    let url = format!("{base}/posts?tags={encoded}&page={page}&limit={limit}");
    let client = build_http_client(&req.credentials, 20)?;
    let mut rb = client.get(&url).header("User-Agent", ENGINE_UA);
    if !req.credentials.api_key.trim().is_empty() {
        rb = rb.bearer_auth(req.credentials.api_key.trim());
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("sankaku request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("sankaku HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("sankaku json parse failed: {e}"),
    })?;
    let arr = raw
        .as_array()
        .or_else(|| raw.get("data").and_then(Value::as_array));
    let items: Vec<ExternalPostItem> = arr
        .map(|a| {
            a.iter()
                .filter_map(|v| parse_sankaku_post(&req.source_id, v))
                .collect()
        })
        .unwrap_or_default();
    let has_next = items.len() >= limit as usize;
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url }),
    })
}

pub async fn fetch_sankaku_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let client = build_http_client(creds, 20)?;
    let mut rb = client
        .get(format!("{base_url}/posts/{post_id}"))
        .header("User-Agent", ENGINE_UA);
    if !creds.api_key.trim().is_empty() {
        rb = rb.bearer_auth(creds.api_key.trim());
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("sankaku detail failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("sankaku detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("sankaku detail parse failed: {e}"),
    })?;
    parse_sankaku_post(source_id, &raw).ok_or_else(|| PtiloError::NotFound {
        message: format!("sankaku post not found: {post_id}"),
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. Philomena Engine (REST v1 JSON API)
// ─────────────────────────────────────────────────────────────────────────────

pub fn parse_philomena_post(
    source_id: &str,
    base_url: &str,
    value: &Value,
) -> Option<ExternalPostItem> {
    let id = value.get("id")?.as_u64()?.to_string();
    let preview_url = value
        .pointer("/representations/medium")
        .or_else(|| value.pointer("/representations/thumb"))
        .or_else(|| value.pointer("/representations/full"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let file_url = value
        .pointer("/representations/full")
        .or_else(|| value.get("view_url"))
        .and_then(Value::as_str)
        .unwrap_or(&preview_url)
        .to_string();
    if preview_url.is_empty() && file_url.is_empty() {
        return None;
    }
    let tags: Vec<String> = value
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    let artist = tags
        .iter()
        .find_map(|t| t.strip_prefix("artist:").map(ToOwned::to_owned))
        .or_else(|| {
            value
                .get("uploader")
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
        })
        .unwrap_or_else(|| source_id.to_string());
    let rating = if tags.iter().any(|t| t.eq_ignore_ascii_case("explicit")) {
        "e"
    } else if tags
        .iter()
        .any(|t| t.eq_ignore_ascii_case("questionable") || t.eq_ignore_ascii_case("suggestive"))
    {
        "q"
    } else {
        "g"
    };
    let fmt = value.get("format").and_then(Value::as_str).unwrap_or("");
    let primary_type = match fmt {
        "webm" | "mp4" => "video",
        "gif" => "gif",
        _ => "photo",
    };
    let score = value.get("score").and_then(Value::as_i64).unwrap_or(0) as i32;
    let fav = value.get("faves").and_then(Value::as_i64).unwrap_or(0) as i32;
    let title = if tags.is_empty() {
        format!("#{id}")
    } else {
        tags.iter().take(3).cloned().collect::<Vec<_>>().join(", ")
    };

    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title,
        author_id: artist.clone(),
        author_name: artist,
        author_avatar_url: String::new(),
        rating: rating.into(),
        width: value.get("width").and_then(Value::as_i64).unwrap_or(900) as i32,
        height: value.get("height").and_then(Value::as_i64).unwrap_or(1200) as i32,
        score,
        favorite_count: fav,
        md5: value
            .get("sha512_hash")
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
        description: value
            .get("description")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        source_url: format!("{base_url}/images/{id}"),
        primary_file_type: primary_type.into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: value
            .get("created_at")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    })
}

pub async fn search_philomena(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base = req.credentials.effective_base(
        ExternalSiteEngine::Philomena,
        &req.source_id,
        &req.base_url,
    );
    let q_raw = if !req.tags.is_empty() {
        req.tags.join(", ")
    } else if !req.query.trim().is_empty() {
        req.query.trim().to_string()
    } else {
        "*".to_string()
    };
    let page = req.page.max(1);
    let per_page = req.limit.clamp(1, 50);
    let sf = match req.sort.to_ascii_lowercase().as_str() {
        "popular_desc" | "score" => "wilson_score",
        "favorites" => "faves",
        "random" => "random",
        _ => "created_at",
    };
    let encoded: String = url::form_urlencoded::byte_serialize(q_raw.as_bytes()).collect();
    let mut url = format!(
        "{base}/api/v1/json/search/images?q={encoded}&page={page}&per_page={per_page}&sf={sf}"
    );
    if !req.credentials.api_key.trim().is_empty() {
        url.push_str(&format!("&key={}", req.credentials.api_key.trim()));
    }
    let client = build_http_client(&req.credentials, 20)?;
    let resp = client
        .get(&url)
        .header("User-Agent", ENGINE_UA)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("philomena request failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("philomena HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("philomena json parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = raw
        .get("images")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| parse_philomena_post(&req.source_id, &base, v))
                .collect()
        })
        .unwrap_or_default();
    let total = raw.get("total").and_then(Value::as_u64).unwrap_or(0);
    let has_next = (page as u64 * per_page as u64) < total && !items.is_empty();
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "total": total }),
    })
}

pub async fn fetch_philomena_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let mut url = format!("{base_url}/api/v1/json/images/{post_id}");
    if !creds.api_key.trim().is_empty() {
        url.push_str(&format!("?key={}", creds.api_key.trim()));
    }
    let client = build_http_client(creds, 20)?;
    let resp = client
        .get(&url)
        .header("User-Agent", ENGINE_UA)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("philomena detail failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("philomena detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("philomena detail parse failed: {e}"),
    })?;
    let image = raw.get("image").unwrap_or(&raw);
    parse_philomena_post(source_id, base_url, image).ok_or_else(|| PtiloError::NotFound {
        message: format!("philomena image not found: {post_id}"),
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. Szurubooru (self-hosted REST + Token auth)
// ─────────────────────────────────────────────────────────────────────────────

fn resolve_relative_url(base_url: &str, raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        return trimmed.to_string();
    }
    format!(
        "{}/{}",
        base_url.trim_end_matches('/'),
        trimmed.trim_start_matches('/')
    )
}

pub fn parse_szurubooru_post(
    source_id: &str,
    base_url: &str,
    value: &Value,
) -> Option<ExternalPostItem> {
    let id = value.get("id")?.as_u64()?.to_string();
    let preview_url = resolve_relative_url(
        base_url,
        value
            .get("thumbnailUrl")
            .or_else(|| value.get("contentUrl"))
            .and_then(Value::as_str)
            .unwrap_or_default(),
    );
    let file_url = resolve_relative_url(
        base_url,
        value
            .get("contentUrl")
            .and_then(Value::as_str)
            .unwrap_or(&preview_url),
    );
    let tags: Vec<String> = value
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|t| {
                    t.get("names")
                        .and_then(Value::as_array)
                        .and_then(|n| n.first())
                        .and_then(Value::as_str)
                        .or_else(|| t.as_str())
                })
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    let safety = value
        .get("safety")
        .and_then(Value::as_str)
        .unwrap_or("safe");
    let rating = match safety {
        "unsafe" => "e",
        "sketchy" => "q",
        _ => "g",
    };
    let post_type = value.get("type").and_then(Value::as_str).unwrap_or("image");
    let primary_type = match post_type {
        "video" => "video",
        "animation" => "gif",
        _ => "photo",
    };
    let author = value
        .pointer("/user/name")
        .and_then(Value::as_str)
        .unwrap_or("szurubooru")
        .to_string();
    let score = value.get("score").and_then(Value::as_i64).unwrap_or(0) as i32;
    let fav = value
        .get("favoriteCount")
        .and_then(Value::as_i64)
        .unwrap_or(0) as i32;
    let title = if tags.is_empty() {
        format!("Szurubooru #{id}")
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
        width: value
            .get("canvasWidth")
            .and_then(Value::as_i64)
            .unwrap_or(900) as i32,
        height: value
            .get("canvasHeight")
            .and_then(Value::as_i64)
            .unwrap_or(1200) as i32,
        score,
        favorite_count: fav,
        md5: value
            .get("checksumMD5")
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
        description: String::new(),
        source_url: format!("{}/post/{id}", base_url.trim_end_matches('/')),
        primary_file_type: primary_type.into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: value
            .get("creationTime")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    })
}

fn szurubooru_auth_header(creds: &ExternalSiteCredentials) -> Option<String> {
    let user = creds.username.trim();
    let token = creds.api_key.trim();
    if user.is_empty() || token.is_empty() {
        return None;
    }
    Some(format!(
        "Token {}",
        BASE64_STD.encode(format!("{user}:{token}"))
    ))
}

pub async fn search_szurubooru(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base = req.credentials.effective_base(
        ExternalSiteEngine::Szurubooru,
        &req.source_id,
        &req.base_url,
    );
    let q = if !req.tags.is_empty() {
        req.tags.join(" ")
    } else {
        req.query.trim().to_string()
    };
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 100);
    let offset = (page - 1) * limit;
    let encoded: String = url::form_urlencoded::byte_serialize(q.as_bytes()).collect();
    let url = format!("{base}/api/posts/?query={encoded}&offset={offset}&limit={limit}");
    let client = build_http_client(&req.credentials, 20)?;
    let mut rb = client
        .get(&url)
        .header("User-Agent", ENGINE_UA)
        .header("Accept", "application/json");
    if let Some(auth) = szurubooru_auth_header(&req.credentials) {
        rb = rb.header("Authorization", auth);
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("szurubooru request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("szurubooru HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("szurubooru json parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = raw
        .get("results")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| parse_szurubooru_post(&req.source_id, &base, v))
                .collect()
        })
        .unwrap_or_default();
    let total = raw.get("total").and_then(Value::as_u64).unwrap_or(0);
    let has_next = (offset as u64 + items.len() as u64) < total && !items.is_empty();
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "total": total }),
    })
}

pub async fn fetch_szurubooru_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let client = build_http_client(creds, 20)?;
    let mut rb = client
        .get(format!("{base_url}/api/post/{post_id}"))
        .header("User-Agent", ENGINE_UA)
        .header("Accept", "application/json");
    if let Some(auth) = szurubooru_auth_header(creds) {
        rb = rb.header("Authorization", auth);
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("szurubooru detail failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("szurubooru detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("szurubooru detail parse failed: {e}"),
    })?;
    parse_szurubooru_post(source_id, base_url, &raw).ok_or_else(|| PtiloError::NotFound {
        message: format!("szurubooru post not found: {post_id}"),
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. Hydrus Network (self-hosted local Client API)
// ─────────────────────────────────────────────────────────────────────────────

pub fn parse_hydrus_file(
    source_id: &str,
    base_url: &str,
    api_key: &str,
    value: &Value,
) -> Option<ExternalPostItem> {
    let id = value.get("file_id")?.as_u64()?.to_string();
    let trimmed_base = base_url.trim_end_matches('/');
    let preview_url = format!("{trimmed_base}/get_files/thumbnail?file_id={id}");
    let file_url = format!("{trimmed_base}/get_files/file?file_id={id}");
    let mut tags = Vec::new();
    if let Some(services) = value.get("tags").and_then(Value::as_object) {
        for svc in services.values() {
            if let Some(display) = svc
                .pointer("/display_tags/0")
                .or_else(|| svc.pointer("/storage_tags/0"))
                .and_then(Value::as_array)
            {
                for t in display.iter().filter_map(Value::as_str) {
                    if !tags.iter().any(|existing| existing == t) {
                        tags.push(t.to_string());
                    }
                }
            }
        }
    }
    let mime = value.get("mime").and_then(Value::as_str).unwrap_or("");
    let primary_type = if mime.starts_with("video/") {
        "video"
    } else if mime == "image/gif" {
        "gif"
    } else {
        "photo"
    };
    let mut media_headers = BTreeMap::new();
    if !api_key.trim().is_empty() {
        media_headers.insert(
            "Hydrus-Client-API-Access-Key".into(),
            api_key.trim().to_string(),
        );
    }
    let title = if tags.is_empty() {
        format!("Hydrus #{id}")
    } else {
        tags.iter().take(3).cloned().collect::<Vec<_>>().join(" ")
    };

    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id,
        title,
        author_id: "hydrus".into(),
        author_name: "hydrus".into(),
        author_avatar_url: String::new(),
        rating: "g".into(),
        width: value.get("width").and_then(Value::as_i64).unwrap_or(900) as i32,
        height: value.get("height").and_then(Value::as_i64).unwrap_or(1200) as i32,
        score: 0,
        favorite_count: 0,
        md5: value
            .get("hash")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        preview_url,
        sample_url: String::new(),
        file_url: file_url.clone(),
        page_urls: vec![file_url],
        tags,
        media_headers,
        description: String::new(),
        source_url: String::new(),
        primary_file_type: primary_type.into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: None,
    })
}

pub async fn search_hydrus(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::Hydrus, &req.source_id, &req.base_url);
    let tags: Vec<String> = if !req.tags.is_empty() {
        req.tags.clone()
    } else {
        req.query
            .split_whitespace()
            .map(ToOwned::to_owned)
            .collect()
    };
    let tags_json = serde_json::to_string(&tags).unwrap_or_else(|_| "[]".into());
    let encoded_tags: String = url::form_urlencoded::byte_serialize(tags_json.as_bytes()).collect();
    let search_url = format!("{base}/get_files/search_files?tags={encoded_tags}");
    let client = build_http_client(&req.credentials, 20)?;
    let mut rb = client.get(&search_url).header("User-Agent", ENGINE_UA);
    if !req.credentials.api_key.trim().is_empty() {
        rb = rb.header(
            "Hydrus-Client-API-Access-Key",
            req.credentials.api_key.trim(),
        );
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("hydrus search failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("hydrus search HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("hydrus search parse failed: {e}"),
    })?;
    let all_ids: Vec<u64> = raw
        .get("file_ids")
        .and_then(Value::as_array)
        .map(|arr| arr.iter().filter_map(Value::as_u64).collect())
        .unwrap_or_default();
    let page = req.page.max(1) as usize;
    let limit = req.limit.clamp(1, 100) as usize;
    let start = (page - 1) * limit;
    let slice: Vec<u64> = all_ids.iter().skip(start).take(limit).copied().collect();
    if slice.is_empty() {
        return Ok(ExternalSearchResponse {
            items: Vec::new(),
            next_cursor: None,
            has_next_page: false,
            plan: json!({ "requestUrl": search_url, "total": all_ids.len() }),
        });
    }
    let ids_json = serde_json::to_string(&slice).unwrap_or_else(|_| "[]".into());
    let enc_ids: String = url::form_urlencoded::byte_serialize(ids_json.as_bytes()).collect();
    let meta_url = format!("{base}/get_files/file_metadata?file_ids={enc_ids}");
    let mut mrb = client.get(&meta_url).header("User-Agent", ENGINE_UA);
    if !req.credentials.api_key.trim().is_empty() {
        mrb = mrb.header(
            "Hydrus-Client-API-Access-Key",
            req.credentials.api_key.trim(),
        );
    }
    let mresp = mrb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("hydrus metadata failed: {e}"),
    })?;
    let mraw: Value = mresp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("hydrus metadata parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = mraw
        .get("metadata")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| {
                    parse_hydrus_file(&req.source_id, &base, &req.credentials.api_key, v)
                })
                .collect()
        })
        .unwrap_or_default();
    let has_next = start + slice.len() < all_ids.len();
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": search_url, "total": all_ids.len() }),
    })
}

pub async fn fetch_hydrus_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let url = format!("{base_url}/get_files/file_metadata?file_ids=[{post_id}]");
    let client = build_http_client(creds, 20)?;
    let mut rb = client.get(&url).header("User-Agent", ENGINE_UA);
    if !creds.api_key.trim().is_empty() {
        rb = rb.header("Hydrus-Client-API-Access-Key", creds.api_key.trim());
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("hydrus detail failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("hydrus detail HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("hydrus detail parse failed: {e}"),
    })?;
    raw.get("metadata")
        .and_then(Value::as_array)
        .and_then(|arr| arr.first())
        .and_then(|v| parse_hydrus_file(source_id, base_url, &creds.api_key, v))
        .ok_or_else(|| PtiloError::NotFound {
            message: format!("hydrus file not found: {post_id}"),
        })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn zerochan_sankaku_philomena_szurubooru_hydrus_parsers_normalize_posts() {
        let zc = parse_zerochan_post(
            "booru.zerochan",
            &json!({
                "id": 4123456,
                "width": 1600,
                "height": 2200,
                "tag": "Ptilopsis",
                "tags": ["Ptilopsis", "Arknights"],
                "thumbnail": "https://cdn.example.invalid/thumb/4123456.jpg",
                "full": "https://cdn.example.invalid/full/4123456.png",
                "fav": 120
            }),
        )
        .unwrap();
        assert_eq!(zc.native_id, "4123456");
        assert_eq!(zc.favorite_count, 120);
        assert_eq!(zc.title, "Ptilopsis");

        let sk = parse_sankaku_post(
            "booru.sankaku",
            &json!({
                "id": 998877,
                "width": 1200,
                "height": 1800,
                "rating": "s",
                "total_score": 42,
                "fav_count": 30,
                "file_type": "video/mp4",
                "sample_url": "https://cdn.example.invalid/sample.jpg",
                "file_url": "https://cdn.example.invalid/video.mp4",
                "tags": [{"name": "artist_alpha", "type": 1}, {"name": "owl", "type": 0}]
            }),
        )
        .unwrap();
        assert_eq!(sk.author_name, "artist_alpha");
        assert_eq!(sk.primary_file_type, "video");

        let ph = parse_philomena_post(
            "booru.philomena",
            "https://board.example.invalid",
            &json!({
                "id": 554433,
                "width": 1920,
                "height": 1080,
                "score": 88,
                "faves": 64,
                "format": "png",
                "tags": ["safe", "artist:feather", "owl"],
                "representations": {
                    "medium": "https://cdn.example.invalid/med.png",
                    "full": "https://cdn.example.invalid/full.png"
                }
            }),
        )
        .unwrap();
        assert_eq!(ph.author_name, "feather");
        assert_eq!(ph.rating, "g");

        let sz = parse_szurubooru_post(
            "booru.szurubooru",
            "https://board.example.invalid",
            &json!({
                "id": 77,
                "safety": "sketchy",
                "type": "animation",
                "canvasWidth": 800,
                "canvasHeight": 600,
                "score": 9,
                "favoriteCount": 3,
                "thumbnailUrl": "data/thumbs/77.jpg",
                "contentUrl": "data/posts/77.gif",
                "tags": [{"names": ["ptilopsis"]}],
                "user": {"name": "admin"}
            }),
        )
        .unwrap();
        assert_eq!(sz.rating, "q");
        assert_eq!(sz.primary_file_type, "gif");
        assert_eq!(
            sz.file_url,
            "https://board.example.invalid/data/posts/77.gif"
        );

        let hy = parse_hydrus_file(
            "booru.hydrus",
            "http://localhost:45869",
            "demo-local-token",
            &json!({
                "file_id": 101,
                "hash": "deadbeef",
                "width": 1000,
                "height": 1000,
                "mime": "image/png",
                "tags": {
                    "svc1": { "display_tags": { "0": ["character:ptilopsis", "1girl"] } }
                }
            }),
        )
        .unwrap();
        assert_eq!(hy.native_id, "101");
        assert_eq!(
            hy.media_headers
                .get("Hydrus-Client-API-Access-Key")
                .map(String::as_str),
            Some("demo-local-token")
        );
        assert!(hy.tags.contains(&"1girl".to_string()));
    }
}
