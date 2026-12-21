//! Are.na adapter ported from Prisma `arena_provider.dart`.
//! JSON API v2: `/search` -> up to 4 channels -> `/channels/{id}/contents`;
//! detail via `/blocks/{id}`.

use std::collections::{BTreeMap, HashSet};

use futures_util::future::join_all;
use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::longtail_adapters::{build_headers, infer_file_type_from_url};
use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine, build_http_client,
};

fn s<'a>(v: &'a Value, path: &[&str]) -> Option<&'a str> {
    let mut cur = v;
    for k in path {
        cur = cur.get(*k)?;
    }
    cur.as_str().filter(|x| !x.trim().is_empty())
}

fn n(v: &Value, path: &[&str]) -> Option<i32> {
    let mut cur = v;
    for k in path {
        cur = cur.get(*k)?;
    }
    cur.as_i64().map(|x| x as i32)
}

fn norm(raw: &str, dash: bool) -> String {
    let l = raw.trim().to_lowercase().replace(' ', "_");
    if dash { l.replace('-', "_") } else { l }
}

/// Maps one Are.na block (Image/Link with an `image`) to a post item.
pub fn map_arena_block(
    source_id: &str,
    block: &Value,
    channel_title: Option<&str>,
    channel_slug: Option<&str>,
) -> Option<ExternalPostItem> {
    let id = match block.get("id")? {
        Value::Number(x) => x.to_string(),
        Value::String(x) if !x.is_empty() => x.clone(),
        _ => return None,
    };
    let img = block.get("image").filter(|v| v.is_object())?;
    let original = s(img, &["original", "url"]);
    let display = s(img, &["display", "url"]);
    let thumb = s(img, &["thumb", "url"]);
    let preview = display.or(thumb).or(original)?.to_string();
    let file = original.or(display).or(thumb)?.to_string();
    let width = n(img, &["original", "width"])
        .or_else(|| n(img, &["display", "width"]))
        .unwrap_or(0);
    let height = n(img, &["original", "height"])
        .or_else(|| n(img, &["display", "height"]))
        .unwrap_or(0);

    let mut tags = vec!["are.na".to_string()];
    if let Some(t) = channel_title.filter(|t| !t.is_empty()) {
        tags.push(norm(t, false));
    }
    if let Some(t) = channel_slug.filter(|t| !t.is_empty()) {
        tags.push(norm(t, true));
    }
    let username = s(block, &["user", "username"]).unwrap_or("").to_string();
    if !username.is_empty() {
        tags.push(norm(&username, false));
    }
    let mut seen = HashSet::new();
    tags.retain(|t| seen.insert(t.clone()));

    let title = s(block, &["title"])
        .or_else(|| s(block, &["description"]))
        .or(channel_title)
        .map(str::to_string)
        .unwrap_or_else(|| format!("Are.na #{id}"));
    let mut headers = BTreeMap::new();
    headers.insert("Referer".to_string(), "https://www.are.na/".to_string());
    Some(ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.clone(),
        title,
        author_id: username.clone(),
        author_name: s(block, &["user", "full_name"])
            .map(str::to_string)
            .unwrap_or(username),
        author_avatar_url: s(block, &["user", "avatar"]).unwrap_or("").to_string(),
        rating: "s".into(),
        width,
        height,
        score: n(block, &["comment_count"]).unwrap_or(0),
        favorite_count: 0,
        md5: String::new(),
        preview_url: preview,
        sample_url: String::new(),
        file_url: file.clone(),
        page_urls: vec![file.clone()],
        tags,
        media_headers: headers,
        description: s(block, &["description"]).unwrap_or("").to_string(),
        source_url: s(block, &["source", "url"])
            .map(str::to_string)
            .unwrap_or_else(|| format!("https://www.are.na/block/{id}")),
        primary_file_type: infer_file_type_from_url(&file),
        creator_service: None,
        attachments: Vec::new(),
        published_at: s(block, &["created_at"]).map(str::to_string),
    })
}

pub fn parse_arena_channel_contents(
    source_id: &str,
    contents: &Value,
    channel_title: Option<&str>,
    channel_slug: Option<&str>,
) -> Vec<ExternalPostItem> {
    contents
        .get("contents")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter(|b| {
                    matches!(
                        b.get("class").and_then(Value::as_str),
                        Some("Image" | "Link")
                    )
                })
                .filter_map(|b| map_arena_block(source_id, b, channel_title, channel_slug))
                .collect()
        })
        .unwrap_or_default()
}

async fn get_json(url: &str, creds: &ExternalSiteCredentials) -> Result<Option<Value>, PtiloError> {
    let client = build_http_client(creds, 20)?;
    let mut req = client.get(url).headers(build_headers(creds, None, None));
    if !creds.api_key.trim().is_empty() {
        req = req.bearer_auth(creds.api_key.trim());
    }
    let resp = req.send().await.map_err(|e| PtiloError::Internal {
        message: format!("arena request failed: {e}"),
    })?;
    if resp.status().as_u16() == 404 {
        return Ok(None);
    }
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("arena HTTP {}", resp.status().as_u16()),
        });
    }
    resp.json::<Value>()
        .await
        .map(Some)
        .map_err(|e| PtiloError::Internal {
            message: format!("arena json decode failed: {e}"),
        })
}

pub async fn search_arena(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::Arena, &req.source_id, &req.base_url);
    let base = base.trim_end_matches('/').to_string();
    let page = req.page.max(1);
    let mut words: Vec<String> = req.tags.clone();
    words.extend(req.query.split_whitespace().map(ToOwned::to_owned));
    let q = if words.is_empty() {
        "moodboard".to_string()
    } else {
        words.join(" ")
    };
    let enc: String = url::form_urlencoded::byte_serialize(q.as_bytes()).collect();
    let per = req.limit.clamp(1, 20);
    let url = format!("{base}/search?q={enc}&page={page}&per={per}");
    let data = get_json(&url, &req.credentials)
        .await?
        .unwrap_or(Value::Null);
    let channels: Vec<Value> = data
        .get("channels")
        .and_then(Value::as_array)
        .map(|a| a.iter().take(4).cloned().collect())
        .unwrap_or_default();
    let fetches = channels.iter().map(|ch| {
        let base = base.clone();
        async move {
            let id = ch.get("id")?.to_string();
            let url = format!(
                "{base}/channels/{}/contents?per=15&page={page}",
                id.trim_matches('"')
            );
            let contents = get_json(&url, &req.credentials).await.ok().flatten()?;
            Some(parse_arena_channel_contents(
                &req.source_id,
                &contents,
                ch.get("title").and_then(Value::as_str),
                ch.get("slug").and_then(Value::as_str),
            ))
        }
    });
    let mut seen = HashSet::new();
    let items: Vec<ExternalPostItem> = join_all(fetches)
        .await
        .into_iter()
        .flatten()
        .flatten()
        .filter(|p| seen.insert(p.native_id.clone()))
        .collect();
    let has_next = !items.is_empty();
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "engine": "arena", "page": page, "channels": channels.len() }),
    })
}

pub async fn fetch_arena_post(
    source_id: &str,
    base: &str,
    id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let enc: String = url::form_urlencoded::byte_serialize(id.as_bytes()).collect();
    let url = format!("{}/blocks/{enc}", base.trim_end_matches('/'));
    get_json(&url, creds)
        .await?
        .and_then(|b| map_arena_block(source_id, &b, None, None))
        .ok_or_else(|| PtiloError::NotFound {
            message: format!("arena block {id} not found"),
        })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn arena_contents_keep_image_blocks_and_build_tags() {
        let contents = json!({ "contents": [
            { "id": 11, "class": "Image", "title": "Poster", "comment_count": 3,
              "user": { "username": "Ann Lee" },
              "image": { "original": { "url": "https://d2w9.cloudfront.net/o.png", "width": 800, "height": 600 },
                         "display": { "url": "https://d2w9.cloudfront.net/d.jpg" } } },
            { "id": 12, "class": "Text", "content": "no image" },
            { "id": 13, "class": "Link" }
        ]});
        let items = parse_arena_channel_contents(
            "prisma.arena",
            &contents,
            Some("Swiss Design"),
            Some("swiss-design"),
        );
        assert_eq!(items.len(), 1);
        let it = &items[0];
        assert_eq!(it.native_id, "11");
        assert_eq!(it.file_url, "https://d2w9.cloudfront.net/o.png");
        assert_eq!(it.preview_url, "https://d2w9.cloudfront.net/d.jpg");
        assert_eq!((it.width, it.height, it.score), (800, 600, 3));
        assert_eq!(it.tags, vec!["are.na", "swiss_design", "ann_lee"]);
        assert_eq!(it.source_url, "https://www.are.na/block/11");
    }
}
