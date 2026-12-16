use ptilo_contracts::PtiloError;
use ptilo_network::{BooruEngineKind, SourceNetworkPolicy, plan_booru_query};
use ptilo_storage::LocalCollectedArtworkRow;
use serde_json::{Value, json};

use crate::external_sites::{ExternalSiteCredentials, build_http_client};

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
    let credentials = ExternalSiteCredentials {
        network_policy: Some(SourceNetworkPolicy::default_for_source(source_id)),
        ..Default::default()
    };
    search_booru_posts_with_credentials(
        engine,
        source_id,
        base_url,
        raw_tags,
        page,
        limit,
        &credentials,
    )
    .await
}

/// Executes a Booru search using the caller's effective site credentials and
/// network profile. Runtime RPC paths should use this when persisted settings
/// are available.
#[allow(clippy::too_many_arguments)]
pub async fn search_booru_posts_with_credentials(
    engine: BooruEngineKind,
    source_id: &str,
    base_url: &str,
    raw_tags: &[String],
    page: u32,
    limit: u32,
    credentials: &ExternalSiteCredentials,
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

    let client = build_http_client(credentials, 20)?;
    let resp = client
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
    booru_rows(engine, raw)
        .iter()
        .filter_map(|row| normalize_single_post(source_id, row))
        .collect()
}

/// Gelbooru 0.2 variants wrap either a list or a single post, sometimes twice.
pub(crate) fn booru_rows(engine: BooruEngineKind, raw: &Value) -> &[Value] {
    let rows = if engine == BooruEngineKind::Gelbooru {
        raw.get("post")
            .or_else(|| raw.pointer("/posts/post"))
            .or_else(|| raw.get("posts"))
            .unwrap_or(raw)
    } else {
        raw
    };
    if let Some(list) = rows.as_array() {
        list
    } else if rows.get("id").is_some() {
        std::slice::from_ref(rows)
    } else {
        &[]
    }
}

pub(crate) fn normalize_single_post(source_id: &str, raw: &Value) -> Option<BooruPostItem> {
    let id = raw.get("id")?;
    let id = id
        .as_u64()
        .or_else(|| id.as_str()?.trim().parse().ok())?
        .to_string();
    let text = |keys: &[&str]| {
        keys.iter().find_map(|k| {
            raw.get(k)?
                .as_str()
                .map(str::trim)
                .filter(|s| !s.is_empty())
        })
    };
    let number = |keys: &[&str], default| {
        keys.iter()
            .find_map(|k| {
                let v = raw.get(k)?;
                v.as_i64()
                    .and_then(|n| i32::try_from(n).ok())
                    .or_else(|| v.as_str()?.trim().parse().ok())
            })
            .unwrap_or(default)
    };
    let tags: Vec<String> = match raw.get("tags").and_then(Value::as_array) {
        Some(list) => list
            .iter()
            .filter_map(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_owned)
            .collect(),
        None => text(&["tag_string", "tags"])
            .unwrap_or_default()
            .split_whitespace()
            .map(str::to_owned)
            .collect(),
    };
    let artist = text(&["tag_string_artist", "author"])
        .unwrap_or(source_id)
        .to_owned();
    let variant_url = |preferred: &[&str]| -> Option<String> {
        let variants = raw.pointer("/media_asset/variants")?.as_array()?;
        for target in preferred {
            if let Some(url) = variants.iter().find_map(|v| {
                let kind = v.get("type")?.as_str()?;
                let url = v.get("url")?.as_str()?.trim();
                (kind.eq_ignore_ascii_case(target) && !url.is_empty()).then(|| url.to_owned())
            }) {
                return Some(url);
            }
        }
        None
    };
    let preview_url = text(&[
        "preview_file_url",
        "preview_url",
        "previewUrl",
        "sample_url",
        "sampleUrl",
        "large_file_url",
        "file_url",
        "fileUrl",
    ])
    .map(str::to_owned)
    .or_else(|| variant_url(&["360x360", "180x180", "720x720", "sample", "original"]))
    .unwrap_or_default();
    let file_url = text(&[
        "file_url",
        "fileUrl",
        "large_file_url",
        "sample_url",
        "sampleUrl",
    ])
    .map(str::to_owned)
    .or_else(|| variant_url(&["original", "full", "sample", "720x720"]))
    .unwrap_or_else(|| preview_url.clone());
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
        rating: text(&["rating"]).unwrap_or("unknown").to_owned(),
        width: number(&["image_width", "width"], 900),
        height: number(&["image_height", "height"], 1200),
        score: number(&["score"], 0),
        favorite_count: number(&["fav_count"], 0),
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

#[cfg(test)]
mod tests {
    use super::*;
    use crate::external_sites::ExternalSiteCredentials;
    use ptilo_network::{DirectTransportMode, SourceNetworkPolicy};

    #[tokio::test]
    async fn public_search_path_uses_the_supplied_site_policy() {
        use tokio::io::{AsyncReadExt, AsyncWriteExt};

        let proxy = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let proxy_addr = proxy.local_addr().unwrap();
        let worker = tokio::spawn(async move {
            let (mut socket, _) = proxy.accept().await.unwrap();
            let mut request = [0; 2048];
            let read = socket.read(&mut request).await.unwrap();
            let request = String::from_utf8_lossy(&request[..read]).to_ascii_lowercase();
            assert!(request.starts_with("get http://upstream.example.test/posts.json?"));
            socket
                .write_all(b"HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 10\r\nConnection: close\r\n\r\n[{\"id\":1}]")
                .await
                .unwrap();
        });

        let credentials = ExternalSiteCredentials {
            network_policy: Some(SourceNetworkPolicy {
                source_id: "danbooru".into(),
                mode: DirectTransportMode::CustomProxy,
                proxy_url: Some(format!("http://{proxy_addr}")),
                ..SourceNetworkPolicy::default_booru("danbooru")
            }),
            ..Default::default()
        };
        let (posts, _) = search_booru_posts_with_credentials(
            BooruEngineKind::Danbooru,
            "danbooru",
            "http://upstream.example.test",
            &["cat".into()],
            1,
            10,
            &credentials,
        )
        .await
        .unwrap();
        assert_eq!(posts.len(), 1);
        assert_eq!(posts[0].native_id, "1");
        worker.await.unwrap();
    }
}
