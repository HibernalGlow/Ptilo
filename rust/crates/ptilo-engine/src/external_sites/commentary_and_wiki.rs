use ptilo_contracts::PtiloError;
use serde::{Deserialize, Serialize};
use serde_json::Value;

use super::{ExternalSiteCredentials, ExternalSiteEngine, blacklist_and_dtext, build_http_client};

const ENGINE_UA: &str = "Venire-Ptilo-Rust/1.0 (BooruFlow+Prisma+Boorusama)";

/// Danbooru-style artist commentary (original + translated + DText Markdown).
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExternalArtistCommentary {
    pub post_id: String,
    pub original_title: String,
    pub original_description: String,
    pub translated_title: String,
    pub translated_description: String,
    pub original_markdown: String,
    pub translated_markdown: String,
}

pub fn parse_artist_commentary(
    post_id: &str,
    raw: &Value,
    base_url: Option<&str>,
) -> Option<ExternalArtistCommentary> {
    let entry = if let Some(arr) = raw.as_array() {
        arr.first()?
    } else if raw.is_object() {
        raw
    } else {
        return None;
    };
    let original_title = entry
        .get("original_title")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim()
        .to_string();
    let original_description = entry
        .get("original_description")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim()
        .to_string();
    let translated_title = entry
        .get("translated_title")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim()
        .to_string();
    let translated_description = entry
        .get("translated_description")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim()
        .to_string();
    if original_title.is_empty()
        && original_description.is_empty()
        && translated_title.is_empty()
        && translated_description.is_empty()
    {
        return None;
    }
    let original_markdown =
        blacklist_and_dtext::parse_dtext_to_markdown(&original_description, base_url);
    let translated_markdown =
        blacklist_and_dtext::parse_dtext_to_markdown(&translated_description, base_url);
    Some(ExternalArtistCommentary {
        post_id: post_id.to_string(),
        original_title,
        original_description,
        translated_title,
        translated_description,
        original_markdown,
        translated_markdown,
    })
}

pub async fn fetch_artist_commentary(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Option<ExternalArtistCommentary>, PtiloError> {
    if engine != ExternalSiteEngine::Danbooru {
        return Ok(None);
    }
    let base = creds.effective_base(engine, source_id, base_url);
    let url = format!("{base}/artist_commentaries.json?search[post_id]={post_id}");
    let client = build_http_client(&creds.proxy_url, 15)?;
    let mut rb = client.get(&url).header("User-Agent", ENGINE_UA);
    if !creds.username.is_empty() && !creds.api_key.is_empty() {
        rb = rb.basic_auth(&creds.username, Some(&creds.api_key));
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("artist commentary request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("artist commentary HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("artist commentary parse failed: {e}"),
    })?;
    Ok(parse_artist_commentary(post_id, &raw, Some(&base)))
}

/// Tag wiki page across Danbooru / Moebooru / e621.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExternalWikiPage {
    pub title: String,
    pub body: String,
    pub markdown_body: String,
    pub other_names: Vec<String>,
    pub is_locked: bool,
}

pub fn parse_wiki_page(
    engine: ExternalSiteEngine,
    raw: &Value,
    base_url: Option<&str>,
) -> Option<ExternalWikiPage> {
    let entry = match engine {
        ExternalSiteEngine::Moebooru => {
            if raw.is_object() {
                raw
            } else {
                raw.as_array()?.first()?
            }
        }
        _ => raw
            .as_array()
            .and_then(|a| a.first())
            .or_else(|| raw.is_object().then_some(raw))?,
    };
    let title = entry
        .get("title")
        .and_then(Value::as_str)?
        .trim()
        .to_string();
    if title.is_empty() {
        return None;
    }
    let body = entry
        .get("body")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    let markdown_body = blacklist_and_dtext::parse_dtext_to_markdown(&body, base_url);
    let other_names: Vec<String> = entry
        .get("other_names")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(|s| s.trim().to_string())
                .filter(|s| !s.is_empty())
                .collect()
        })
        .unwrap_or_default();
    let is_locked = entry
        .get("is_locked")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    Some(ExternalWikiPage {
        title,
        body,
        markdown_body,
        other_names,
        is_locked,
    })
}

pub async fn fetch_wiki_page(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    title: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Option<ExternalWikiPage>, PtiloError> {
    let trimmed = title.trim();
    if trimmed.is_empty() {
        return Ok(None);
    }
    let base = creds.effective_base(engine, source_id, base_url);
    let enc: String = url::form_urlencoded::byte_serialize(trimmed.as_bytes()).collect();
    let url = match engine {
        ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621 => {
            format!("{base}/wiki_pages.json?search[title]={enc}&limit=1")
        }
        ExternalSiteEngine::Moebooru => format!("{base}/wiki/show.json?title={enc}"),
        _ => return Ok(None),
    };
    let client = build_http_client(&creds.proxy_url, 15)?;
    let mut rb = client.get(&url).header("User-Agent", ENGINE_UA);
    if matches!(
        engine,
        ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621
    ) && !creds.username.is_empty()
        && !creds.api_key.is_empty()
    {
        rb = rb.basic_auth(&creds.username, Some(&creds.api_key));
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("wiki request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("wiki HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("wiki parse failed: {e}"),
    })?;
    Ok(parse_wiki_page(engine, &raw, Some(&base)))
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn artist_commentary_and_wiki_parsers_work() {
        let commentary = parse_artist_commentary(
            "777",
            &json!([{
                "original_title": "白面鸮",
                "original_description": "[b]落書き[/b]",
                "translated_title": "Ptilopsis",
                "translated_description": "[[arknights|Arknights]] doodle"
            }]),
            Some("https://board.example.invalid"),
        )
        .expect("commentary parsed");
        assert_eq!(commentary.original_markdown, "**落書き**");
        assert!(
            commentary
                .translated_markdown
                .contains("[Arknights](https://board.example.invalid/wiki_pages/arknights)")
        );

        let wiki = parse_wiki_page(
            ExternalSiteEngine::Danbooru,
            &json!([{
                "title": "ptilopsis_(arknights)",
                "body": "h2. Overview\n[b]Medic[/b] operator.",
                "other_names": ["白面鸮", "フィリオプシス"],
                "is_locked": false
            }]),
            Some("https://board.example.invalid"),
        )
        .expect("wiki parsed");
        assert_eq!(wiki.other_names.len(), 2);
        assert!(wiki.markdown_body.contains("## Overview"));
    }
}
