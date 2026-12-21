use std::collections::BTreeMap;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::longtail_adapters::{build_headers, infer_file_type_from_url};
use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine, build_http_client,
};

pub fn parse_hybooru_post_json(
    source_id: &str,
    base_url: &str,
    v: &Value,
) -> Option<ExternalPostItem> {
    let id = v.get("id").and_then(Value::as_u64)?.to_string();
    let base = base_url.trim_end_matches('/');
    let hash = v
        .get("sha256")
        .or_else(|| v.get("hash"))
        .and_then(Value::as_str)
        .unwrap_or_default();
    let ext = v
        .get("extension")
        .and_then(Value::as_str)
        .unwrap_or(".jpg")
        .trim_start_matches('.');
    let file_url = if !hash.is_empty() {
        format!("{base}/files/f{hash}.{ext}")
    } else {
        String::new()
    };
    let preview_url = if !hash.is_empty() {
        format!("{base}/files/t{hash}.thumbnail")
    } else {
        file_url.clone()
    };
    let tags: Vec<String> = v
        .get("tags")
        .and_then(Value::as_object)
        .map(|obj| obj.keys().cloned().collect())
        .or_else(|| {
            v.get("tags").and_then(Value::as_array).map(|arr| {
                arr.iter()
                    .filter_map(Value::as_str)
                    .map(ToOwned::to_owned)
                    .collect()
            })
        })
        .unwrap_or_default();
    let source_url = v
        .get("sources")
        .and_then(Value::as_array)
        .and_then(|arr| arr.first())
        .and_then(Value::as_str)
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| format!("{base}/posts/{id}"));
    let file_type = infer_file_type_from_url(&file_url);
    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title: format!("Hybooru #{id}"),
        author_id: String::new(),
        author_name: String::new(),
        author_avatar_url: String::new(),
        rating: "s".into(),
        width: v.get("width").and_then(Value::as_i64).unwrap_or(0) as i32,
        height: v.get("height").and_then(Value::as_i64).unwrap_or(0) as i32,
        score: 0,
        favorite_count: 0,
        md5: v
            .get("md5")
            .and_then(Value::as_str)
            .unwrap_or(hash)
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
        source_url,
        primary_file_type: file_type,
        creator_service: None,
        attachments: Vec::new(),
        published_at: v
            .get("posted")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    })
}

pub async fn search_hybooru(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::Hybooru, &req.source_id, &req.base_url);
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 100);
    let mut parts = req.tags.clone();
    if !req.query.trim().is_empty() {
        parts.push(req.query.trim().to_string());
    }
    let mut url = format!("{base}/api/post?page={page}&pageSize={limit}");
    if !parts.is_empty() {
        let enc: String =
            url::form_urlencoded::byte_serialize(parts.join(" ").as_bytes()).collect();
        url.push_str(&format!("&query={enc}"));
    }
    let client = build_http_client(&req.credentials, 20)?;
    let headers = build_headers(&req.credentials, Some(&format!("{base}/")), None);
    let resp = client
        .get(&url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("hybooru request failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("hybooru HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("hybooru parse failed: {e}"),
    })?;
    let items: Vec<ExternalPostItem> = raw
        .get("posts")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| parse_hybooru_post_json(&req.source_id, &base, v))
                .collect()
        })
        .unwrap_or_default();
    let has_next = items.len() >= limit as usize;
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "engine": "hybooru", "page": page }),
    })
}

pub async fn fetch_hybooru_post(
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let base = creds.effective_base(ExternalSiteEngine::Hybooru, source_id, base_url);
    let url = format!("{base}/api/post/{post_id}");
    let client = build_http_client(creds, 20)?;
    let headers = build_headers(creds, Some(&format!("{base}/")), None);
    let resp = client
        .get(&url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("hybooru detail failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::NotFound {
            message: format!("hybooru post {post_id} HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("hybooru detail parse failed: {e}"),
    })?;
    parse_hybooru_post_json(source_id, &base, &raw).ok_or_else(|| PtiloError::NotFound {
        message: format!("hybooru post {post_id} invalid payload"),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn hybooru_parser_extracts_core_fields() {
        let hy = parse_hybooru_post_json(
            "booru.hybooru",
            "http://localhost:8080",
            &json!({
                "id": 301,
                "sha256": "deadbeef",
                "extension": ".webp",
                "width": 800,
                "height": 600,
                "tags": { "arknights": 10, "owl": 4 }
            }),
        )
        .expect("hybooru post");
        assert_eq!(hy.native_id, "301");
        assert_eq!(hy.file_url, "http://localhost:8080/files/fdeadbeef.webp");
        assert_eq!(
            hy.preview_url,
            "http://localhost:8080/files/tdeadbeef.thumbnail"
        );
        assert_eq!(hy.tags.len(), 2);
    }
}
