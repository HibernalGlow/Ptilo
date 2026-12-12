use std::collections::{BTreeMap, HashMap, HashSet};

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSiteCredentials, ExternalSiteEngine,
    build_http_client, pawchive, search_external_site,
};

const REMOTE_UA: &str = "Venire-Ptilo-Rust/1.0 (BooruFlow+Prisma)";

/// Generic high-frequency tags that do not identify an artist's niche/style.
const GENERIC_BOORU_TAGS: &[&str] = &[
    "1girl",
    "1boy",
    "2girls",
    "solo",
    "highres",
    "absurdres",
    "incredibly_absurdres",
    "commentary_request",
    "commentary",
    "translated",
    "translation_request",
    "check_translation",
    "long_hair",
    "short_hair",
    "looking_at_viewer",
    "blush",
    "smile",
    "open_mouth",
    "breasts",
    "thighhighs",
    "skirt",
    "dress",
    "simple_background",
    "white_background",
    "tagme",
    "bad_id",
    "bad_pixiv_id",
    "pixiv_id",
    "twitter_username",
    "artist_name",
    "signature",
    "watermark",
    "monochrome",
    "greyscale",
    "comic",
];

/// Pushes a post bookmark add/remove to the remote site when credentials are available.
/// Returns `Ok(true)` if remotely synced, `Ok(false)` if local-only (unsupported or no creds).
pub async fn toggle_remote_post_bookmark(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    native_id: &str,
    is_bookmark: bool,
    creds: &ExternalSiteCredentials,
) -> Result<bool, PtiloError> {
    let base = creds.effective_base(engine, source_id, base_url);
    match engine {
        ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
            let Some((service, user, post_id)) = pawchive::parse_composite_post_id(native_id)
            else {
                return Ok(false);
            };
            pawchive::favorites::toggle_remote_post_favorite(
                engine,
                &base,
                &service,
                &user,
                &post_id,
                is_bookmark,
                creds,
            )
            .await
        }
        ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621 => {
            if creds.username.trim().is_empty() || creds.api_key.trim().is_empty() {
                return Ok(false);
            }
            let pid = native_id.trim();
            if pid.is_empty() {
                return Ok(false);
            }
            let client = build_http_client(&creds.proxy_url, 20)?;
            let rb = if is_bookmark {
                let url = format!("{base}/favorites.json?post_id={pid}");
                client.post(url)
            } else {
                let url = format!("{base}/favorites/{pid}.json");
                client.delete(url)
            };
            let resp = rb
                .header("User-Agent", REMOTE_UA)
                .basic_auth(creds.username.trim(), Some(creds.api_key.trim()))
                .send()
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("remote favorite write failed: {e}"),
                })?;
            let status = resp.status().as_u16();
            if status == 401 || status == 403 {
                return Err(PtiloError::Internal {
                    message: format!("remote favorite unauthorized (HTTP {status})"),
                });
            }
            // Danbooru/e621 may return 422 if already favorited or 404 if already removed.
            Ok((200..300).contains(&status) || status == 422 || (!is_bookmark && status == 404))
        }
        _ => Ok(false),
    }
}

/// Fetches related/similar artists for both Pawchive/Kemono/Coomer and Booru-family sites.
#[allow(clippy::too_many_arguments)]
pub async fn fetch_related_artists(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    artist_id: &str,
    service: Option<&str>,
    seed_tags: &[String],
    limit: u32,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<Value>, PtiloError> {
    let base = creds.effective_base(engine, source_id, base_url);
    let clamped = limit.clamp(1, 30) as usize;
    match engine {
        ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
            fetch_pawchive_related_creators(
                engine, source_id, &base, artist_id, service, clamped, creds,
            )
            .await
        }
        _ => {
            fetch_booru_related_artists(
                engine, source_id, &base, artist_id, seed_tags, clamped, creds,
            )
            .await
        }
    }
}

async fn fetch_pawchive_related_creators(
    engine: ExternalSiteEngine,
    source_id: &str,
    base: &str,
    artist_id: &str,
    service: Option<&str>,
    limit: usize,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<Value>, PtiloError> {
    let (svc, clean_id) = if let Some(s) = service.filter(|s| !s.trim().is_empty()) {
        (s.trim().to_string(), artist_id.trim().to_string())
    } else if let Some((s, id)) = artist_id.split_once(':') {
        (s.trim().to_string(), id.trim().to_string())
    } else {
        ("fanbox".to_string(), artist_id.trim().to_string())
    };
    if clean_id.is_empty() {
        return Ok(Vec::new());
    }

    let rec_url = format!("{base}/api/v1/{svc}/user/{clean_id}/recommended");
    let client = build_http_client(&creds.proxy_url, 15)?;
    let mut results = Vec::new();
    if let Ok(resp) =
        pawchive::favorites::build_archive_get(&client, engine, base, &rec_url, creds)
            .send()
            .await
        && resp.status().is_success()
        && let Ok(val) = resp.json::<Value>().await
    {
        results = map_pawchive_creators_to_related(
            &val,
            source_id,
            base,
            &svc,
            &clean_id,
            limit,
        );
    }

    if results.is_empty()
        && let Ok(popular) = pawchive::list_creators(
            engine,
            source_id,
            base,
            Some(&svc),
            "",
            1,
            (limit + 4) as u32,
            creds,
        )
        .await
    {
        results = map_pawchive_creators_to_related(
            &Value::Array(popular),
            source_id,
            base,
            &svc,
            &clean_id,
            limit,
        );
    }

    Ok(results)
}

fn map_pawchive_creators_to_related(
    raw: &Value,
    source_id: &str,
    base: &str,
    self_service: &str,
    self_id: &str,
    limit: usize,
) -> Vec<Value> {
    let list = raw
        .as_array()
        .or_else(|| raw.get("data").and_then(Value::as_array));
    let Some(arr) = list else {
        return Vec::new();
    };
    let clean_base = base.trim_end_matches('/');
    let mut out = Vec::new();
    let mut seen = HashSet::new();
    for item in arr {
        let id = item
            .get("id")
            .or_else(|| item.get("creator_id"))
            .or_else(|| item.get("user_id"))
            .and_then(|v| {
                v.as_str()
                    .map(str::trim)
                    .map(ToOwned::to_owned)
                    .or_else(|| v.as_u64().map(|n| n.to_string()))
            })
            .unwrap_or_default();
        if id.is_empty() {
            continue;
        }
        let svc = item
            .get("service")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or(self_service);
        if id.eq_ignore_ascii_case(self_id) && svc.eq_ignore_ascii_case(self_service) {
            continue;
        }
        let artist_key = format!("booru:{source_id}:{svc}:{id}");
        if !seen.insert(artist_key.clone()) {
            continue;
        }
        let name = item
            .get("name")
            .or_else(|| item.get("displayName"))
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or(&id);
        let avatar_url = item
            .get("avatarUrl")
            .and_then(Value::as_str)
            .filter(|s| !s.trim().is_empty())
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| format!("{clean_base}/icons/{svc}/{id}"));
        let banner_url = item
            .get("bannerUrl")
            .and_then(Value::as_str)
            .filter(|s| !s.trim().is_empty())
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| format!("{clean_base}/banners/{svc}/{id}"));
        out.push(json!({
            "id": 0,
            "artistKey": artist_key,
            "sourceId": source_id,
            "service": svc,
            "name": name,
            "account": format!("{svc}/{id}"),
            "avatarUrl": avatar_url,
            "isFollowed": false,
            "sampleIllustUrls": [banner_url],
            "sharedTags": [svc],
        }));
        if out.len() >= limit {
            break;
        }
    }
    out
}

async fn fetch_booru_related_artists(
    engine: ExternalSiteEngine,
    source_id: &str,
    base: &str,
    artist_tag: &str,
    seed_tags: &[String],
    limit: usize,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<Value>, PtiloError> {
    let clean_artist = artist_tag.trim();
    let mut candidate_tags: Vec<String> = seed_tags
        .iter()
        .map(|t| t.trim().to_string())
        .filter(|t| is_distinctive_tag(t, clean_artist))
        .collect();

    if candidate_tags.is_empty() && !clean_artist.is_empty() {
        let req = ExternalSearchRequest {
            engine,
            source_id: source_id.to_string(),
            base_url: base.to_string(),
            tags: vec![clean_artist.to_string()],
            query: String::new(),
            page: 1,
            limit: 24,
            sort: "date_desc".into(),
            cursor: None,
            creator_service: None,
            ratings: Vec::new(),
            credentials: creds.clone(),
        };
        if let Ok(res) = search_external_site(&req).await {
            candidate_tags = extract_distinctive_tags(&res.items, clean_artist, 3);
        }
    }

    if candidate_tags.is_empty() {
        return Ok(Vec::new());
    }

    let query_tags: Vec<String> = candidate_tags.iter().take(2).cloned().collect();
    let search_req = ExternalSearchRequest {
        engine,
        source_id: source_id.to_string(),
        base_url: base.to_string(),
        tags: query_tags.clone(),
        query: String::new(),
        page: 1,
        limit: 40,
        sort: "popular_desc".into(),
        cursor: None,
        creator_service: None,
        ratings: Vec::new(),
        credentials: creds.clone(),
    };
    let res = search_external_site(&search_req).await?;
    Ok(aggregate_related_artists_from_posts(
        &res.items,
        source_id,
        clean_artist,
        &query_tags,
        limit,
    ))
}

pub fn is_distinctive_tag(tag: &str, self_artist: &str) -> bool {
    let lower = tag.trim().to_ascii_lowercase();
    if lower.is_empty() || lower.len() < 2 {
        return false;
    }
    if !self_artist.is_empty() && lower == self_artist.trim().to_ascii_lowercase() {
        return false;
    }
    if lower.starts_with("rating:") || lower.starts_with("order:") || lower.starts_with("score:") {
        return false;
    }
    !GENERIC_BOORU_TAGS.contains(&lower.as_str())
}

pub fn extract_distinctive_tags(
    posts: &[ExternalPostItem],
    self_artist: &str,
    max_tags: usize,
) -> Vec<String> {
    let mut counts: HashMap<String, usize> = HashMap::new();
    for post in posts {
        for tag in &post.tags {
            if is_distinctive_tag(tag, self_artist) {
                *counts.entry(tag.trim().to_string()).or_insert(0) += 1;
            }
        }
    }
    let mut ranked: Vec<(String, usize)> = counts.into_iter().collect();
    ranked.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
    ranked
        .into_iter()
        .take(max_tags)
        .map(|(tag, _)| tag)
        .collect()
}

pub fn aggregate_related_artists_from_posts(
    posts: &[ExternalPostItem],
    source_id: &str,
    self_artist: &str,
    seed_tags: &[String],
    limit: usize,
) -> Vec<Value> {
    let self_lower = self_artist.trim().to_ascii_lowercase();
    let seed_set: HashSet<String> = seed_tags.iter().map(|t| t.to_ascii_lowercase()).collect();

    struct Bucket {
        author_id: String,
        author_name: String,
        avatar_url: String,
        hits: usize,
        score_sum: i64,
        samples: Vec<String>,
        shared_tags: BTreeMap<String, usize>,
    }

    let mut buckets: HashMap<String, Bucket> = HashMap::new();
    for post in posts {
        let raw_author = if !post.author_id.trim().is_empty() {
            post.author_id.trim()
        } else {
            post.author_name.trim()
        };
        let lower = raw_author.to_ascii_lowercase();
        if lower.is_empty()
            || lower == self_lower
            || lower == source_id.to_ascii_lowercase()
            || lower == "unknown"
            || lower == "anonymous"
        {
            continue;
        }
        let entry = buckets.entry(lower).or_insert_with(|| Bucket {
            author_id: raw_author.to_string(),
            author_name: if !post.author_name.trim().is_empty() {
                post.author_name.trim().to_string()
            } else {
                raw_author.to_string()
            },
            avatar_url: post.author_avatar_url.clone(),
            hits: 0,
            score_sum: 0,
            samples: Vec::new(),
            shared_tags: BTreeMap::new(),
        });
        entry.hits += 1;
        entry.score_sum += i64::from(post.score.max(0));
        if entry.samples.len() < 3 && !post.preview_url.trim().is_empty() {
            if !entry.samples.contains(&post.preview_url) {
                entry.samples.push(post.preview_url.clone());
            }
        }
        for tag in &post.tags {
            let tl = tag.trim().to_ascii_lowercase();
            if seed_set.contains(&tl) {
                *entry.shared_tags.entry(tag.trim().to_string()).or_insert(0) += 1;
            }
        }
    }

    let mut ranked: Vec<Bucket> = buckets.into_values().collect();
    ranked.sort_by(|a, b| {
        b.hits
            .cmp(&a.hits)
            .then_with(|| b.score_sum.cmp(&a.score_sum))
            .then_with(|| a.author_name.cmp(&b.author_name))
    });

    ranked
        .into_iter()
        .take(limit)
        .map(|b| {
            let shared: Vec<String> = b.shared_tags.into_keys().take(4).collect();
            json!({
                "id": 0,
                "artistKey": format!("booru:{source_id}:{}", b.author_id),
                "sourceId": source_id,
                "name": b.author_name,
                "account": if shared.is_empty() {
                    source_id.to_string()
                } else {
                    shared.iter().map(|t| format!("#{t}")).collect::<Vec<_>>().join(" ")
                },
                "avatarUrl": b.avatar_url,
                "isFollowed": false,
                "sampleIllustUrls": b.samples,
                "sharedTags": shared,
            })
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_post(author: &str, score: i32, preview: &str, tags: &[&str]) -> ExternalPostItem {
        ExternalPostItem {
            source_id: "danbooru".into(),
            native_id: format!("{author}_{score}"),
            title: "t".into(),
            author_id: author.into(),
            author_name: author.into(),
            author_avatar_url: String::new(),
            rating: "g".into(),
            width: 800,
            height: 1000,
            score,
            favorite_count: score,
            md5: String::new(),
            preview_url: preview.into(),
            file_url: preview.into(),
            page_urls: vec![preview.into()],
            tags: tags.iter().map(|t| (*t).to_string()).collect(),
            media_headers: BTreeMap::new(),
            description: String::new(),
            source_url: String::new(),
            primary_file_type: "photo".into(),
            creator_service: None,
            attachments: Vec::new(),
            published_at: None,
        }
    }

    #[test]
    fn distinctive_tags_and_related_artist_aggregation_exclude_self_and_generics() {
        let posts = vec![
            sample_post(
                "self_artist",
                100,
                "https://img/0.jpg",
                &["1girl", "solo", "arknights", "ptilopsis", "self_artist"],
            ),
            sample_post(
                "peer_a",
                80,
                "https://img/a1.jpg",
                &["arknights", "ptilopsis"],
            ),
            sample_post(
                "peer_a",
                50,
                "https://img/a2.jpg",
                &["arknights"],
            ),
            sample_post(
                "peer_b",
                200,
                "https://img/b1.jpg",
                &["ptilopsis"],
            ),
        ];
        let tags = extract_distinctive_tags(&posts, "self_artist", 2);
        assert!(tags.contains(&"arknights".to_string()));
        assert!(tags.contains(&"ptilopsis".to_string()));

        let related = aggregate_related_artists_from_posts(
            &posts,
            "danbooru",
            "self_artist",
            &tags,
            5,
        );
        assert_eq!(related.len(), 2);
        assert_eq!(related[0]["artistKey"], "booru:danbooru:peer_a");
        assert_eq!(related[0]["sampleIllustUrls"].as_array().unwrap().len(), 2);
        assert_eq!(related[1]["artistKey"], "booru:danbooru:peer_b");
    }
}
