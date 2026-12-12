use ptilo_contracts::PtiloError;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine, blacklist_and_dtext, booruflow_adapters, boorusama_adapters,
    build_http_client, pawchive, search_external_site,
};

const ENGINE_UA: &str = "Venire-Ptilo-Rust/1.0 (BooruFlow+Prisma+Boorusama)";

// ─────────────────────────────────────────────────────────────────────────────
// 1. Source Capabilities Matrix (from vendor/BooruFlow capabilities.rs & discovery.rs)
// ─────────────────────────────────────────────────────────────────────────────

pub fn site_capabilities_json(engine: ExternalSiteEngine, source_id: &str) -> Value {
    let (
        supports_autocomplete,
        autocomplete_min_chars,
        supports_popular,
        popular_ranges,
        supports_notes,
        supports_comments,
        supports_related,
        sorts,
    ) = match engine {
        ExternalSiteEngine::Danbooru => (
            true,
            1,
            true,
            vec!["day", "week", "month"],
            true,
            true,
            true,
            vec![
                "date_desc",
                "score",
                "favorites",
                "hot",
                "random",
                "date_asc",
            ],
        ),
        ExternalSiteEngine::Moebooru => (
            true,
            1,
            true,
            vec!["day", "week", "month", "year"],
            true,
            true,
            true,
            vec!["date_desc", "score", "random", "date_asc"],
        ),
        ExternalSiteEngine::Gelbooru => (
            true,
            2,
            false,
            vec![],
            false,
            false,
            true,
            vec!["date_desc", "score", "random", "date_asc"],
        ),
        ExternalSiteEngine::E621 => (
            true,
            2,
            true,
            vec!["day", "week", "month"],
            true,
            true,
            true,
            vec!["date_desc", "popular_desc", "score", "random"],
        ),
        ExternalSiteEngine::Wallhaven => (
            false,
            2,
            true,
            vec!["1d", "3d", "1w", "1M", "3M", "6M", "1y"],
            false,
            false,
            false,
            vec![
                "date_desc",
                "relevance",
                "hot",
                "views",
                "favorites",
                "random",
                "date_asc",
            ],
        ),
        ExternalSiteEngine::AnimePictures => (
            true,
            2,
            true,
            vec!["day", "week"],
            false,
            false,
            true,
            vec![
                "date_desc",
                "score",
                "views",
                "date_asc",
                "file_size",
                "tag_count",
            ],
        ),
        ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => (
            false,
            2,
            false,
            vec![],
            false,
            true,
            false,
            vec!["date_desc"],
        ),
        ExternalSiteEngine::Zerochan => (
            true,
            2,
            true,
            vec!["all"],
            false,
            false,
            true,
            vec!["date_desc", "popular_desc", "random"],
        ),
        ExternalSiteEngine::Sankaku => (
            true,
            2,
            true,
            vec!["day", "week", "month"],
            false,
            false,
            true,
            vec!["date_desc", "popular_desc", "score"],
        ),
        ExternalSiteEngine::Philomena => (
            true,
            2,
            true,
            vec!["all"],
            false,
            true,
            true,
            vec!["date_desc", "popular_desc", "favorites", "random"],
        ),
        ExternalSiteEngine::Szurubooru => (
            true,
            1,
            false,
            vec![],
            false,
            false,
            true,
            vec!["date_desc", "score"],
        ),
        ExternalSiteEngine::Hydrus => (
            false,
            1,
            false,
            vec![],
            false,
            false,
            false,
            vec!["date_desc"],
        ),
        ExternalSiteEngine::Shimmie2 => (
            true,
            2,
            false,
            vec![],
            false,
            false,
            true,
            vec!["date_desc", "score"],
        ),
        ExternalSiteEngine::Eshuushuu => {
            (true, 2, false, vec![], false, true, true, vec!["date_desc"])
        }
        ExternalSiteEngine::Nozomi => (
            false,
            2,
            true,
            vec!["all"],
            false,
            false,
            true,
            vec!["date_desc", "popular_desc"],
        ),
        ExternalSiteEngine::Hybooru => {
            (true, 2, false, vec![], true, false, true, vec!["date_desc"])
        }
        ExternalSiteEngine::Rule34Us => (
            true,
            2,
            true,
            vec!["all"],
            false,
            false,
            false,
            vec!["date_desc", "score"],
        ),
        ExternalSiteEngine::Paheal => (
            false,
            2,
            false,
            vec![],
            false,
            false,
            false,
            vec!["date_desc"],
        ),
        ExternalSiteEngine::Arena => (
            true,
            1,
            false,
            vec![],
            false,
            false,
            false,
            vec!["date_desc"],
        ),
        ExternalSiteEngine::Fapello => (
            false,
            2,
            false,
            vec![],
            false,
            true,
            false,
            vec!["date_desc", "score"],
        ),
    };

    json!({
        "sourceId": source_id,
        "engine": engine,
        "defaultBaseUrl": engine.default_base_url(source_id),
        "supportsAutocomplete": supports_autocomplete,
        "autocompleteMinChars": autocomplete_min_chars,
        "supportsPopular": supports_popular,
        "popularRanges": popular_ranges,
        "supportsNotes": supports_notes,
        "supportsComments": supports_comments,
        "supportsRelated": supports_related,
        "sorts": sorts,
    })
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. Unified Tag Autocomplete (BooruFlow + Prisma + Boorusama)
// ─────────────────────────────────────────────────────────────────────────────

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExternalTagSuggestion {
    pub name: String,
    pub label: String,
    pub category: String,
    pub post_count: u64,
    pub antecedent: Option<String>,
}

fn tag_category_from_code(code: i64) -> &'static str {
    match code {
        1 => "artist",
        3 => "copyright",
        4 => "character",
        5 => "meta",
        6 => "species",
        _ => "general",
    }
}

pub fn parse_autocomplete_response(
    engine: ExternalSiteEngine,
    raw: &Value,
) -> Vec<ExternalTagSuggestion> {
    match engine {
        ExternalSiteEngine::Danbooru => raw
            .as_array()
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| {
                        let name = v
                            .get("value")
                            .or_else(|| v.get("name"))
                            .and_then(Value::as_str)?
                            .to_string();
                        let label = v
                            .get("label")
                            .and_then(Value::as_str)
                            .unwrap_or(&name)
                            .to_string();
                        let cat = v
                            .get("category")
                            .and_then(Value::as_i64)
                            .map(tag_category_from_code)
                            .unwrap_or("general");
                        let count = v.get("post_count").and_then(Value::as_u64).unwrap_or(0);
                        let antecedent = v
                            .get("antecedent")
                            .and_then(Value::as_str)
                            .map(ToOwned::to_owned);
                        Some(ExternalTagSuggestion {
                            name,
                            label,
                            category: cat.into(),
                            post_count: count,
                            antecedent,
                        })
                    })
                    .collect()
            })
            .unwrap_or_default(),
        ExternalSiteEngine::Moebooru | ExternalSiteEngine::E621 => raw
            .as_array()
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| {
                        let name = v.get("name").and_then(Value::as_str)?.to_string();
                        let cat = v
                            .get("category")
                            .or_else(|| v.get("type"))
                            .and_then(Value::as_i64)
                            .map(tag_category_from_code)
                            .unwrap_or("general");
                        let count = v
                            .get("post_count")
                            .or_else(|| v.get("count"))
                            .and_then(Value::as_u64)
                            .unwrap_or(0);
                        let antecedent = v
                            .get("antecedent_name")
                            .and_then(Value::as_str)
                            .map(ToOwned::to_owned);
                        Some(ExternalTagSuggestion {
                            label: name.clone(),
                            name,
                            category: cat.into(),
                            post_count: count,
                            antecedent,
                        })
                    })
                    .collect()
            })
            .unwrap_or_default(),
        ExternalSiteEngine::Gelbooru => raw
            .get("tag")
            .and_then(Value::as_array)
            .or_else(|| raw.as_array())
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| {
                        let name = v
                            .get("name")
                            .or_else(|| v.get("value"))
                            .and_then(Value::as_str)?
                            .to_string();
                        let cat = v
                            .get("type")
                            .and_then(Value::as_i64)
                            .map(tag_category_from_code)
                            .unwrap_or("general");
                        let count = v
                            .get("count")
                            .or_else(|| v.get("post_count"))
                            .and_then(Value::as_u64)
                            .unwrap_or(0);
                        Some(ExternalTagSuggestion {
                            label: name.clone(),
                            name,
                            category: cat.into(),
                            post_count: count,
                            antecedent: None,
                        })
                    })
                    .collect()
            })
            .unwrap_or_default(),
        ExternalSiteEngine::AnimePictures => raw
            .get("tags")
            .and_then(Value::as_array)
            .or_else(|| raw.as_array())
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| {
                        let name = v
                            .get("t")
                            .or_else(|| v.get("tag"))
                            .or_else(|| v.get("name"))
                            .and_then(Value::as_str)?
                            .to_string();
                        let count = v
                            .get("c")
                            .or_else(|| v.get("num"))
                            .and_then(Value::as_u64)
                            .unwrap_or(0);
                        Some(ExternalTagSuggestion {
                            label: name.clone(),
                            name,
                            category: "general".into(),
                            post_count: count,
                            antecedent: None,
                        })
                    })
                    .collect()
            })
            .unwrap_or_default(),
        ExternalSiteEngine::Sankaku => raw
            .as_array()
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| {
                        let name = v.get("name").and_then(Value::as_str)?.to_string();
                        let cat = v
                            .get("type")
                            .and_then(Value::as_i64)
                            .map(tag_category_from_code)
                            .unwrap_or("general");
                        let count = v.get("count").and_then(Value::as_u64).unwrap_or(0);
                        Some(ExternalTagSuggestion {
                            label: name.clone(),
                            name,
                            category: cat.into(),
                            post_count: count,
                            antecedent: None,
                        })
                    })
                    .collect()
            })
            .unwrap_or_default(),
        ExternalSiteEngine::Philomena => raw
            .get("tags")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| {
                        let name = v.get("name").and_then(Value::as_str)?.to_string();
                        let cat = v
                            .get("category")
                            .and_then(Value::as_str)
                            .unwrap_or("general");
                        let count = v.get("images").and_then(Value::as_u64).unwrap_or(0);
                        Some(ExternalTagSuggestion {
                            label: name.clone(),
                            name,
                            category: cat.into(),
                            post_count: count,
                            antecedent: None,
                        })
                    })
                    .collect()
            })
            .unwrap_or_default(),
        ExternalSiteEngine::Szurubooru => raw
            .get("results")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| {
                        let name = v
                            .get("names")
                            .and_then(Value::as_array)
                            .and_then(|n| n.first())
                            .and_then(Value::as_str)?
                            .to_string();
                        let cat = v
                            .get("category")
                            .and_then(Value::as_str)
                            .unwrap_or("general");
                        let count = v.get("usages").and_then(Value::as_u64).unwrap_or(0);
                        Some(ExternalTagSuggestion {
                            label: name.clone(),
                            name,
                            category: cat.into(),
                            post_count: count,
                            antecedent: None,
                        })
                    })
                    .collect()
            })
            .unwrap_or_default(),
        _ => Vec::new(),
    }
}

pub async fn autocomplete_tags(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    query: &str,
    limit: u32,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<ExternalTagSuggestion>, PtiloError> {
    let q = query.trim();
    if q.is_empty() {
        return Ok(Vec::new());
    }
    let base = creds.effective_base(engine, source_id, base_url);
    let clamped = limit.clamp(1, 50);
    let enc: String = url::form_urlencoded::byte_serialize(q.as_bytes()).collect();
    let url = match engine {
        ExternalSiteEngine::Danbooru => format!(
            "{base}/autocomplete.json?search[query]={enc}&search[type]=tag_query&limit={clamped}"
        ),
        ExternalSiteEngine::Moebooru => {
            format!("{base}/tag.json?order=count&limit={clamped}&name={enc}*")
        }
        ExternalSiteEngine::Gelbooru => {
            let mut u = format!(
                "{base}/index.php?page=dapi&s=tag&q=index&json=1&orderby=count&limit={clamped}&name_pattern={enc}%"
            );
            if !creds.api_key.is_empty() && !creds.user_id.is_empty() {
                u.push_str(&format!(
                    "&api_key={}&user_id={}",
                    creds.api_key, creds.user_id
                ));
            }
            u
        }
        ExternalSiteEngine::E621 => {
            format!("{base}/tags/autocomplete.json?search[name_matches]={enc}")
        }
        ExternalSiteEngine::AnimePictures => {
            format!("{base}/api/v3/tags/autocomplete?tag={enc}")
        }
        ExternalSiteEngine::Sankaku => {
            format!("{base}/tags/autosuggestCreating?tag={enc}&show_meta=1")
        }
        ExternalSiteEngine::Philomena => {
            format!("{base}/api/v1/json/search/tags?q=name:{enc}*&per_page={clamped}")
        }
        ExternalSiteEngine::Szurubooru => {
            format!("{base}/api/tags/?query={enc}*&limit={clamped}")
        }
        _ => return Ok(Vec::new()),
    };

    let client = build_http_client(&creds.proxy_url, 12)?;
    let mut rb = client.get(&url).header("User-Agent", ENGINE_UA);
    if engine == ExternalSiteEngine::E621 && !creds.username.is_empty() && !creds.api_key.is_empty()
    {
        rb = rb.basic_auth(&creds.username, Some(&creds.api_key));
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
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
    let mut items = parse_autocomplete_response(engine, &raw);
    items.truncate(clamped as usize);
    Ok(items)
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. Popular / Discovery Feeds (BooruFlow discovery.rs)
// ─────────────────────────────────────────────────────────────────────────────

pub async fn fetch_popular_posts(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    range: &str,
    date: Option<&str>,
    page: u32,
    limit: u32,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base = creds.effective_base(engine, source_id, base_url);
    let scale = match range.trim().to_ascii_lowercase().as_str() {
        "week" | "1w" => "week",
        "month" | "1m" => "month",
        _ => "day",
    };
    let page = page.max(1);
    let limit = limit.clamp(1, 100);

    match engine {
        ExternalSiteEngine::Danbooru => {
            let mut url = format!(
                "{base}/explore/posts/popular.json?scale={scale}&page={page}&limit={limit}"
            );
            if let Some(d) = date.filter(|s| !s.trim().is_empty()) {
                url.push_str(&format!("&date={}", d.trim()));
            }
            let client = build_http_client(&creds.proxy_url, 20)?;
            let resp = client
                .get(&url)
                .header("User-Agent", ENGINE_UA)
                .send()
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("danbooru popular failed: {e}"),
                })?;
            if !resp.status().is_success() {
                return Err(PtiloError::Internal {
                    message: format!("danbooru popular HTTP {}", resp.status().as_u16()),
                });
            }
            let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
                message: format!("danbooru popular parse failed: {e}"),
            })?;
            let posts = crate::booru_client::normalize_booru_response(
                ptilo_network::BooruEngineKind::Danbooru,
                source_id,
                &raw,
            );
            let items: Vec<ExternalPostItem> = posts
                .into_iter()
                .map(|p| booru_post_to_external(p, &base))
                .collect();
            let has_next = items.len() >= limit as usize;
            Ok(ExternalSearchResponse {
                items,
                next_cursor: has_next.then(|| (page + 1).to_string()),
                has_next_page: has_next,
                plan: json!({ "requestUrl": url, "scale": scale }),
            })
        }
        ExternalSiteEngine::Moebooru => {
            let endpoint = match scale {
                "week" => "popular_by_week.json",
                "month" => "popular_by_month.json",
                _ => "popular_by_day.json",
            };
            let url = format!("{base}/post/{endpoint}");
            let client = build_http_client(&creds.proxy_url, 20)?;
            let resp = client
                .get(&url)
                .header("User-Agent", ENGINE_UA)
                .send()
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("moebooru popular failed: {e}"),
                })?;
            if !resp.status().is_success() {
                return Err(PtiloError::Internal {
                    message: format!("moebooru popular HTTP {}", resp.status().as_u16()),
                });
            }
            let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
                message: format!("moebooru popular parse failed: {e}"),
            })?;
            let posts = crate::booru_client::normalize_booru_response(
                ptilo_network::BooruEngineKind::Moebooru,
                source_id,
                &raw,
            );
            let items: Vec<ExternalPostItem> = posts
                .into_iter()
                .map(|p| booru_post_to_external(p, &base))
                .collect();
            Ok(ExternalSearchResponse {
                items,
                next_cursor: None,
                has_next_page: false,
                plan: json!({ "requestUrl": url, "scale": scale }),
            })
        }
        _ => {
            let req = ExternalSearchRequest {
                engine,
                source_id: source_id.to_string(),
                base_url: base_url.to_string(),
                tags: Vec::new(),
                query: String::new(),
                page,
                limit,
                sort: "popular_desc".into(),
                cursor: None,
                creator_service: None,
                ratings: Vec::new(),
                credentials: creds.clone(),
            };
            search_external_site(&req).await
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. Danbooru / Moebooru / e621 Translation Notes (from vendor/Prisma & Boorusama)
// ─────────────────────────────────────────────────────────────────────────────

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExternalPostNote {
    pub id: u64,
    pub post_id: String,
    pub x: i32,
    pub y: i32,
    pub width: i32,
    pub height: i32,
    pub body: String,
    pub plain_body: String,
    pub is_active: bool,
}

pub fn parse_post_notes(post_id: &str, raw: &Value) -> Vec<ExternalPostNote> {
    let Some(arr) = raw.as_array() else {
        return Vec::new();
    };
    arr.iter()
        .filter_map(|v| {
            let id = v.get("id").and_then(Value::as_u64)?;
            let is_active = v.get("is_active").and_then(Value::as_bool).unwrap_or(true);
            if !is_active {
                return None;
            }
            let body = v
                .get("body")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            let plain_body = blacklist_and_dtext::strip_dtext_and_html(&body);
            Some(ExternalPostNote {
                id,
                post_id: post_id.to_string(),
                x: v.get("x").and_then(Value::as_i64).unwrap_or(0) as i32,
                y: v.get("y").and_then(Value::as_i64).unwrap_or(0) as i32,
                width: v.get("width").and_then(Value::as_i64).unwrap_or(0) as i32,
                height: v.get("height").and_then(Value::as_i64).unwrap_or(0) as i32,
                body,
                plain_body,
                is_active,
            })
        })
        .collect()
}

pub async fn fetch_post_notes(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<ExternalPostNote>, PtiloError> {
    let base = creds.effective_base(engine, source_id, base_url);
    let url = match engine {
        ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621 => {
            format!("{base}/notes.json?search[post_id]={post_id}&limit=100")
        }
        ExternalSiteEngine::Moebooru => format!("{base}/note.json?post_id={post_id}"),
        _ => return Ok(Vec::new()),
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
        message: format!("notes request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("notes HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("notes parse failed: {e}"),
    })?;
    Ok(parse_post_notes(post_id, &raw))
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. Unified Post Comments across ALL Booru + CreatorArchive Engines
// ─────────────────────────────────────────────────────────────────────────────

pub fn parse_booru_comments(engine: ExternalSiteEngine, raw: &Value) -> Vec<Value> {
    let list = match engine {
        ExternalSiteEngine::Philomena => raw.get("comments").and_then(Value::as_array),
        _ => raw.as_array(),
    };
    let Some(arr) = list else {
        return Vec::new();
    };
    arr.iter()
        .filter_map(|v| {
            let id = v.get("id").and_then(|x| {
                x.as_u64()
                    .map(|n| n.to_string())
                    .or_else(|| x.as_str().map(ToOwned::to_owned))
            })?;
            let body = v
                .get("body")
                .or_else(|| v.get("content"))
                .and_then(Value::as_str)
                .unwrap_or_default();
            let author = v
                .get("creator_name")
                .or_else(|| v.get("author"))
                .or_else(|| v.get("creator"))
                .and_then(Value::as_str)
                .unwrap_or("anonymous");
            let created_at = v
                .get("created_at")
                .and_then(Value::as_str)
                .unwrap_or_default();
            Some(json!({
                "id": id,
                "authorName": author,
                "body": body,
                "markdownBody": blacklist_and_dtext::parse_dtext_to_markdown(body, None),
                "publishedAt": created_at,
            }))
        })
        .collect()
}

pub async fn fetch_unified_post_comments(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<Value>, PtiloError> {
    let base = creds.effective_base(engine, source_id, base_url);
    match engine {
        ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
            pawchive::fetch_post_comments(engine, source_id, &base, post_id, creds).await
        }
        ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621 => {
            let url = format!("{base}/comments.json?search[post_id]={post_id}&limit=50");
            fetch_comments_json(engine, &url, creds).await
        }
        ExternalSiteEngine::Moebooru => {
            let url = format!("{base}/comment.json?post_id={post_id}");
            fetch_comments_json(engine, &url, creds).await
        }
        ExternalSiteEngine::Philomena => {
            let url =
                format!("{base}/api/v1/json/search/comments?q=image_id:{post_id}&per_page=50");
            fetch_comments_json(engine, &url, creds).await
        }
        _ => Ok(Vec::new()),
    }
}

async fn fetch_comments_json(
    engine: ExternalSiteEngine,
    url: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<Value>, PtiloError> {
    let client = build_http_client(&creds.proxy_url, 15)?;
    let mut rb = client.get(url).header("User-Agent", ENGINE_UA);
    if matches!(
        engine,
        ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621
    ) && !creds.username.is_empty()
        && !creds.api_key.is_empty()
    {
        rb = rb.basic_auth(&creds.username, Some(&creds.api_key));
    }
    let resp = rb.send().await.map_err(|e| PtiloError::Internal {
        message: format!("comments request failed: {e}"),
    })?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("comments HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("comments parse failed: {e}"),
    })?;
    Ok(parse_booru_comments(engine, &raw))
}

// ─────────────────────────────────────────────────────────────────────────────
// 6. Related / Similar Posts (Parent/Children + Similar-Tag Fallback)
// ─────────────────────────────────────────────────────────────────────────────

pub async fn fetch_related_posts(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    post_id: &str,
    seed_tags: &[String],
    limit: u32,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<ExternalPostItem>, PtiloError> {
    let tags = match engine {
        ExternalSiteEngine::Danbooru
        | ExternalSiteEngine::Moebooru
        | ExternalSiteEngine::Gelbooru
        | ExternalSiteEngine::E621 => vec![format!("parent:{post_id}")],
        _ => seed_tags.iter().take(2).cloned().collect(),
    };
    let mut items = Vec::new();
    if !tags.is_empty() {
        let req = ExternalSearchRequest {
            engine,
            source_id: source_id.to_string(),
            base_url: base_url.to_string(),
            tags,
            query: String::new(),
            page: 1,
            limit: limit.clamp(1, 30),
            sort: "date_desc".into(),
            cursor: None,
            creator_service: None,
            ratings: Vec::new(),
            credentials: creds.clone(),
        };
        if let Ok(res) = search_external_site(&req).await {
            items = res
                .items
                .into_iter()
                .filter(|p| p.native_id != post_id)
                .collect();
        }
    }
    // Fallback to top seed tags if parent query returned empty.
    if items.is_empty() && !seed_tags.is_empty() {
        let fallback_tags: Vec<String> = seed_tags.iter().take(2).cloned().collect();
        let req = ExternalSearchRequest {
            engine,
            source_id: source_id.to_string(),
            base_url: base_url.to_string(),
            tags: fallback_tags,
            query: String::new(),
            page: 1,
            limit: limit.clamp(1, 30),
            sort: "popular_desc".into(),
            cursor: None,
            creator_service: None,
            ratings: Vec::new(),
            credentials: creds.clone(),
        };
        if let Ok(res) = search_external_site(&req).await {
            items = res
                .items
                .into_iter()
                .filter(|p| p.native_id != post_id)
                .collect();
        }
    }
    Ok(items)
}

fn booru_post_to_external(p: crate::booru_client::BooruPostItem, base: &str) -> ExternalPostItem {
    let _ = booruflow_adapters::wallhaven_sorting;
    let _ = boorusama_adapters::parse_zerochan_post;
    ExternalPostItem {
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
        media_headers: std::collections::BTreeMap::new(),
        description: String::new(),
        source_url: format!("{base}/posts/{}", p.native_id),
        primary_file_type: "photo".into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn autocomplete_and_notes_and_comments_parsers_work() {
        let danbooru_ac = parse_autocomplete_response(
            ExternalSiteEngine::Danbooru,
            &json!([{
                "value": "ptilopsis_(arknights)",
                "label": "ptilopsis (arknights)",
                "category": 4,
                "post_count": 3200,
                "antecedent": "ptilopsis"
            }]),
        );
        assert_eq!(danbooru_ac.len(), 1);
        assert_eq!(danbooru_ac[0].category, "character");
        assert_eq!(danbooru_ac[0].post_count, 3200);

        let notes = parse_post_notes(
            "777",
            &json!([
                { "id": 1, "x": 10, "y": 20, "width": 120, "height": 60, "body": "[b]Hello[/b] <tn>note</tn>", "is_active": true },
                { "id": 2, "x": 0, "y": 0, "width": 10, "height": 10, "body": "deleted", "is_active": false }
            ]),
        );
        assert_eq!(notes.len(), 1);
        assert_eq!(notes[0].plain_body, "Hello note");

        let comments = parse_booru_comments(
            ExternalSiteEngine::Danbooru,
            &json!([{ "id": 9, "creator_name": "alice", "body": "[b]Nice![/b]", "created_at": "2026-12-07" }]),
        );
        assert_eq!(comments.len(), 1);
        assert_eq!(comments[0]["markdownBody"], "**Nice!**");

        let caps = site_capabilities_json(ExternalSiteEngine::Danbooru, "booru.danbooru");
        assert_eq!(caps["supportsNotes"], true);
        assert_eq!(caps["supportsPopular"], true);
    }
}
