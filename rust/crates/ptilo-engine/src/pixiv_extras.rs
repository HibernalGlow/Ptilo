use ptilo_contracts::PtiloError;
use ptilo_network::is_spam_comment;
use reqwest::Client;
use serde_json::{Value, json};

const PIXIV_API_HOST: &str = "https://app-api.pixiv.net";
const PIXIV_REFERER: &str = "https://app-api.pixiv.net/";

/// Calls `/v2/search/autocomplete` natively in Rust via the supplied `reqwest::Client`.
pub async fn search_autocomplete(
    client: &Client,
    api_base: &str,
    access_token: Option<&str>,
    word: &str,
) -> Result<Value, PtiloError> {
    let trimmed = word.trim();
    if trimmed.is_empty() {
        return Ok(Value::Array(Vec::new()));
    }
    let base = api_base.trim().trim_end_matches('/');
    let host = if base.is_empty() {
        PIXIV_API_HOST
    } else {
        base
    };
    let encoded = url::form_urlencoded::byte_serialize(trimmed.as_bytes()).collect::<String>();
    let url =
        format!("{host}/v2/search/autocomplete?word={encoded}&merge_plain_keyword_results=true");
    let mut req = client
        .get(&url)
        .header("Referer", PIXIV_REFERER)
        .header("Accept-Language", "zh_CN")
        .header("App-Accept-Language", "zh-hans");
    if let Some(tok) = access_token {
        req = req.bearer_auth(tok);
    }
    let resp = req.send().await.map_err(|e| PtiloError::Internal {
        message: format!("autocomplete request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("autocomplete HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("autocomplete parse failed: {e}"),
    })?;
    let tags: Vec<Value> = raw
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let name = item.get("name")?.as_str()?;
                    Some(json!({
                        "name": name,
                        "translatedName": item.get("translated_name").and_then(Value::as_str),
                    }))
                })
                .collect()
        })
        .unwrap_or_default();
    Ok(Value::Array(tags))
}

/// Calls `/v1/spotlight/articles` natively in Rust and maps to `PtiloSpotlightArticle`.
pub async fn spotlight_articles(
    client: &Client,
    api_base: &str,
    access_token: Option<&str>,
    category: &str,
    offset: Option<u32>,
) -> Result<Value, PtiloError> {
    let base = api_base.trim().trim_end_matches('/');
    let host = if base.is_empty() {
        PIXIV_API_HOST
    } else {
        base
    };
    let mut url = format!("{host}/v1/spotlight/articles?category={category}&filter=for_ios");
    if let Some(o) = offset
        && o > 0
    {
        url.push_str(&format!("&offset={o}"));
    }
    let mut req = client
        .get(&url)
        .header("Referer", PIXIV_REFERER)
        .header("Accept-Language", "zh_CN")
        .header("App-Accept-Language", "zh-hans");
    if let Some(tok) = access_token {
        req = req.bearer_auth(tok);
    }
    let resp = req.send().await.map_err(|e| PtiloError::Internal {
        message: format!("spotlight request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("spotlight HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("spotlight parse failed: {e}"),
    })?;
    Ok(map_spotlight_articles(&raw, category))
}

pub(crate) fn map_spotlight_articles(raw: &Value, category: &str) -> Value {
    let items: Vec<Value> = raw
        .get("spotlight_articles")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .map(|a| {
                    json!({
                        "id": a.get("id").and_then(Value::as_u64).unwrap_or(0),
                        "title": a.get("title").and_then(Value::as_str).unwrap_or_default(),
                        "category": a.get("category").and_then(Value::as_str).unwrap_or(category),
                        "subcategoryLabel": a.get("subcategory_label").and_then(Value::as_str).unwrap_or_default(),
                        "publishDate": a.get("publish_date").and_then(Value::as_str).unwrap_or_default(),
                        "thumbnailUrl": a.get("thumbnail").and_then(Value::as_str).unwrap_or_default(),
                        "articleUrl": a.get("article_url").and_then(Value::as_str).unwrap_or_default(),
                    })
                })
                .collect()
        })
        .unwrap_or_default();
    json!({
        "items": items,
        "nextCursor": raw.get("next_url").and_then(Value::as_str),
    })
}

/// Posts an illustration comment via `/v1/illust/comment/add` with `ptilo-network` spam guard.
pub async fn post_illust_comment(
    client: &Client,
    api_base: &str,
    access_token: Option<&str>,
    illust_id: u64,
    comment: &str,
) -> Result<Value, PtiloError> {
    if is_spam_comment(comment) {
        return Err(PtiloError::InvalidArgument {
            message: "评论为空或触发反垃圾拦截规则".into(),
        });
    }
    let tok = access_token.ok_or_else(|| PtiloError::Internal {
        message: "AUTH_REQUIRED: not authenticated".into(),
    })?;
    let base = api_base.trim().trim_end_matches('/');
    let host = if base.is_empty() {
        PIXIV_API_HOST
    } else {
        base
    };
    let resp = client
        .post(format!("{host}/v1/illust/comment/add"))
        .bearer_auth(tok)
        .header("Referer", PIXIV_REFERER)
        .form(&[
            ("illust_id", illust_id.to_string()),
            ("comment", comment.trim().to_string()),
        ])
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("post comment request failed: {e}"),
        })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("post comment HTTP {}", resp.status().as_u16()),
        });
    }
    Ok(json!({ "illustId": illust_id, "posted": true }))
}
