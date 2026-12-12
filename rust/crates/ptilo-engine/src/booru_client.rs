use ptilo_contracts::PtiloError;
use ptilo_network::{BooruEngineKind, plan_booru_query};
use ptilo_storage::LocalCollectedArtworkRow;
use reqwest::Client;
use serde_json::{Value, json};

#[derive(Debug, Clone)]
pub struct BooruPostItem {
    pub source_id: String,
    pub native_id: String,
    pub title: String,
    pub author_name: String,
    pub rating: String,
    pub width: i32,
    pub height: i32,
    pub score: i32,
    pub favorite_count: i32,
    pub md5: String,
    pub preview_url: String,
    pub file_url: String,
    pub tags: Vec<String>,
}

pub fn parse_booru_engine(raw: &str) -> Result<BooruEngineKind, PtiloError> {
    match raw.trim().to_ascii_lowercase().as_str() {
        "danbooru" => Ok(BooruEngineKind::Danbooru),
        "moebooru" => Ok(BooruEngineKind::Moebooru),
        "gelbooru" => Ok(BooruEngineKind::Gelbooru),
        other => Err(PtiloError::InvalidArgument {
            message: format!("unsupported booru engine: {other}"),
        }),
    }
}

/// Executes a Booru HTTP search against the user-configured `base_url` via `reqwest (rustls)`,
/// applying `ptilo-network`'s tag-limit splitter and local post-filtering for overflow tags.
pub async fn search_booru_posts(
    engine: BooruEngineKind,
    source_id: &str,
    base_url: &str,
    raw_tags: &[String],
    page: u32,
    limit: u32,
) -> Result<(Vec<BooruPostItem>, Value), PtiloError> {
    let base = base_url.trim().trim_end_matches('/');
    if base.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "baseUrl is required for booru search".into(),
        });
    }
    let plan = plan_booru_query(engine, raw_tags)?;
    let remote_query = plan.remote_tags.join(" ");
    let encoded_tags =
        url::form_urlencoded::byte_serialize(remote_query.as_bytes()).collect::<String>();
    let clamped_limit = limit.clamp(1, 100);
    let url = match engine {
        BooruEngineKind::Danbooru => {
            format!("{base}/posts.json?tags={encoded_tags}&page={page}&limit={clamped_limit}")
        }
        BooruEngineKind::Moebooru => {
            format!("{base}/post.json?tags={encoded_tags}&page={page}&limit={clamped_limit}")
        }
        BooruEngineKind::Gelbooru => {
            let pid = page.saturating_sub(1);
            format!(
                "{base}/index.php?page=dapi&s=post&q=index&json=1&tags={encoded_tags}&pid={pid}&limit={clamped_limit}"
            )
        }
    };

    let resp = Client::new()
        .get(&url)
        .header("User-Agent", "Venire-Ptilo-Rust/1.0")
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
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

    let mut posts = normalize_booru_response(engine, source_id, &raw);
    if !plan.local_post_filter_tags.is_empty() {
        posts.retain(|p| {
            plan.local_post_filter_tags.iter().all(|req| {
                if let Some(exc) = req.strip_prefix('-') {
                    !p.tags.iter().any(|t| t.eq_ignore_ascii_case(exc))
                } else {
                    p.tags.iter().any(|t| t.eq_ignore_ascii_case(req))
                }
            })
        });
    }

    let plan_json = serde_json::to_value(&plan).unwrap_or_else(|_| json!({}));
    Ok((posts, plan_json))
}

pub fn normalize_booru_response(
    engine: BooruEngineKind,
    source_id: &str,
    raw: &Value,
) -> Vec<BooruPostItem> {
    let array = match engine {
        BooruEngineKind::Gelbooru => raw
            .get("post")
            .and_then(Value::as_array)
            .or_else(|| raw.as_array()),
        _ => raw.as_array(),
    };
    let Some(list) = array else {
        return Vec::new();
    };
    list.iter()
        .filter_map(|item| normalize_single_post(source_id, item))
        .collect()
}

fn normalize_single_post(source_id: &str, raw: &Value) -> Option<BooruPostItem> {
    let id = raw.get("id").and_then(|v| {
        v.as_u64()
            .map(|n| n.to_string())
            .or_else(|| v.as_str().map(ToOwned::to_owned))
    })?;
    let tag_str = raw
        .get("tag_string")
        .or_else(|| raw.get("tags"))
        .and_then(Value::as_str)
        .unwrap_or_default();
    let tags: Vec<String> = tag_str
        .split_whitespace()
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
        .collect();
    let artist = raw
        .get("tag_string_artist")
        .or_else(|| raw.get("author"))
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .unwrap_or(source_id)
        .to_string();
    let preview_url = raw
        .get("large_file_url")
        .or_else(|| raw.get("sample_url"))
        .or_else(|| raw.get("preview_file_url"))
        .or_else(|| raw.get("preview_url"))
        .or_else(|| raw.get("file_url"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let file_url = raw
        .get("file_url")
        .and_then(Value::as_str)
        .unwrap_or(&preview_url)
        .to_string();
    let title = tags.iter().take(3).cloned().collect::<Vec<_>>().join(" ");

    Some(BooruPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title: if title.is_empty() {
            format!("#{id}")
        } else {
            title
        },
        author_name: artist,
        rating: raw
            .get("rating")
            .and_then(Value::as_str)
            .unwrap_or("g")
            .to_string(),
        width: raw
            .get("image_width")
            .or_else(|| raw.get("width"))
            .and_then(Value::as_i64)
            .unwrap_or(900) as i32,
        height: raw
            .get("image_height")
            .or_else(|| raw.get("height"))
            .and_then(Value::as_i64)
            .unwrap_or(1200) as i32,
        score: raw.get("score").and_then(Value::as_i64).unwrap_or(0) as i32,
        favorite_count: raw.get("fav_count").and_then(Value::as_i64).unwrap_or(0) as i32,
        md5: raw
            .get("md5")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        preview_url,
        file_url,
        tags,
    })
}

pub fn post_to_summary_json(p: &BooruPostItem) -> Value {
    let is_r18 = matches!(p.rating.as_str(), "e" | "explicit");
    json!({
        "id": p.native_id.parse::<u64>().unwrap_or(0),
        "nativeId": p.native_id,
        "sourceId": p.source_id,
        "title": p.title,
        "authorId": 0,
        "authorName": p.author_name,
        "width": p.width,
        "height": p.height,
        "pageCount": 1,
        "totalBookmarks": p.favorite_count.max(p.score),
        "isR18": is_r18,
        "tags": p.tags,
        "previewUrl": p.preview_url,
        "pageUrls": if p.file_url.is_empty() { vec![] } else { vec![p.file_url.clone()] },
        "md5": p.md5,
        "type": "illust",
    })
}

pub fn post_to_storage_row(p: &BooruPostItem, now_ms: i64) -> LocalCollectedArtworkRow {
    let severity = match p.rating.as_str() {
        "g" | "s" | "safe" | "general" => 0,
        "q" | "questionable" | "sensitive" => 1,
        _ => 2,
    };
    LocalCollectedArtworkRow {
        source_id: p.source_id.clone(),
        native_id: p.native_id.clone(),
        title: p.title.clone(),
        author_name: p.author_name.clone(),
        rating: p.rating.clone(),
        rating_severity: severity,
        media_type: "image".into(),
        score: p.score,
        favorite_count: p.favorite_count,
        width: p.width,
        height: p.height,
        md5: p.md5.clone(),
        source_url: p.file_url.clone(),
        published_at: None,
        collected_at: now_ms,
        updated_at: now_ms,
        payload_json: post_to_summary_json(p).to_string(),
    }
}
