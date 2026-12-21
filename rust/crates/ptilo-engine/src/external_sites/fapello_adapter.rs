//! Fapello adapter ported from Prisma `fapello_provider.dart`.
//! Model-centric: the search query is a model slug. Media comes from the
//! `fapello.is` JSON API, falling back to the `/ajax/model/...` HTML grid.
//! Native ids are `slug:mediaId`.

use std::collections::BTreeMap;
use std::sync::LazyLock;

use ptilo_contracts::PtiloError;
use regex::Regex;
use serde_json::{Value, json};

use super::html_scrape_adapters::{decode_html, html_attr};
use super::longtail_adapters::build_headers;
use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine, build_http_client,
};

const API_HOST: &str = "https://fapello.is";
const CHALLENGE: &[&str] = &[
    "Just a moment...",
    "cf-mitigated",
    "challenges.cloudflare.com",
    "Enable JavaScript and cookies to continue",
];

fn re(p: &str) -> Regex {
    Regex::new(p).expect("static fapello regex")
}

static MEDIA_TILE: LazyLock<Regex> = LazyLock::new(|| {
    re(
        r#"(?is)<a\s[^>]*href=["'](https://fapello\.(?:com|is)/([a-z0-9][a-z0-9._-]*)/(\d+)/)["'][^>]*>(.*?)</a>"#,
    )
});
static IMG_SRC: LazyLock<Regex> = LazyLock::new(|| re(r#"<img[^>]+src=["']([^"']+)["']"#));
static PLAY_ICON: LazyLock<Regex> = LazyLock::new(|| re(r"assets/images/icon-play\.svg"));
static DURATION: LazyLock<Regex> = LazyLock::new(|| re(r"(\d{1,2}:\d{2}(?::\d{2})?)"));
static FULL_BTN: LazyLock<Regex> = LazyLock::new(|| {
    re(
        r#"(?i)<a\s[^>]*id=["']fullBtn["'][^>]*href=["']([^"']+)["']|<a\s[^>]*href=["']([^"']+)["'][^>]*id=["']fullBtn["']"#,
    )
});
static FULL_IMAGE: LazyLock<Regex> = LazyLock::new(|| {
    re(
        r#"(?is)<a\s[^>]*href=["']([^"']*fapello\.(?:com|is)/content/[^"']+\.(?:jpe?g|png|gif|webp))["'][^>]*target=["']_blank["'][^>]*>(.*?)</a>"#,
    )
});
static VIDEO_SRC: LazyLock<Regex> = LazyLock::new(|| {
    re(
        r#"(?i)<source[^>]+src=["']([^"']+\.mp4)["']|<source[^>]+type=["']video/mp4["'][^>]+src=["']([^"']+\.mp4)["']"#,
    )
});
static VIDEO_POSTER: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?i)<video[^>]+poster=["']([^"']+)["']"#));
static OG_IMAGE: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?i)<meta\s+property=["']og:image["']\s+content=["']([^"']+)["']"#));
static DETAIL_TAG: LazyLock<Regex> = LazyLock::new(|| {
    re(
        r#"(?is)<a\s[^>]*href=["']https://fapello\.(?:com|is)/tags/([a-z0-9][a-z0-9._-]*)/["'][^>]*class=["'][^"']*tags-chip[^"']*["']"#,
    )
});
static LIKES: LazyLock<Regex> =
    LazyLock::new(|| re(r#"id=["']count_likes_\d+["'][^>]*>\s*(\d+)\s*Like"#));
static TITLE: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<title>(.*?)</title>"));
static THUMB_SUFFIX: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)_300px(\.[a-z0-9]+)$"));

pub fn is_challenge(body: &str) -> bool {
    let head: String = body.chars().take(4000).collect();
    CHALLENGE.iter().any(|m| head.contains(m))
}

pub fn split_native_id(id: &str) -> Option<(String, String)> {
    let (slug, media) = id.rsplit_once(':').unwrap_or(("", id));
    (!media.is_empty() && media.chars().all(|c| c.is_ascii_digit()))
        .then(|| (slug.to_string(), media.to_string()))
}

fn full_from_thumb(url: &str) -> String {
    THUMB_SUFFIX.replace(url, "$1").into_owned()
}

fn video_from_thumb(url: &str) -> String {
    let full = full_from_thumb(url);
    let swapped = full.replacen("fapello.com/content", "cdn.fapello.com/content", 1);
    match swapped.rfind('.') {
        Some(i) => format!("{}.mp4", &swapped[..i]),
        None => swapped,
    }
}

fn item(source_id: &str, slug: &str, media_id: &str) -> ExternalPostItem {
    let mut headers = BTreeMap::new();
    headers.insert("Referer".into(), format!("{API_HOST}/"));
    ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: format!("{slug}:{media_id}"),
        title: if slug.is_empty() {
            format!("Fapello #{media_id}")
        } else {
            format!("{slug} #{media_id}")
        },
        author_id: slug.to_string(),
        author_name: slug.to_string(),
        author_avatar_url: String::new(),
        rating: "e".into(),
        width: 0,
        height: 0,
        score: 0,
        favorite_count: 0,
        md5: String::new(),
        preview_url: String::new(),
        sample_url: String::new(),
        file_url: String::new(),
        page_urls: Vec::new(),
        tags: Vec::new(),
        media_headers: headers,
        description: String::new(),
        source_url: format!("{API_HOST}/post/{media_id}"),
        primary_file_type: "photo".into(),
        creator_service: Some("fapello".into()),
        attachments: Vec::new(),
        published_at: None,
    }
}

/// Parses the `/api/media/{slug}/{page}/{order}` JSON array (12 per page).
pub fn parse_fapello_api(
    source_id: &str,
    slug: &str,
    raw: &Value,
    filter: Option<&str>,
) -> Vec<ExternalPostItem> {
    let Some(arr) = raw.as_array() else {
        return Vec::new();
    };
    arr.iter()
        .filter_map(|v| {
            let id = match v.get("id")? {
                Value::Number(n) => n.to_string(),
                Value::String(s) => s.clone(),
                _ => return None,
            };
            let str_of = |k: &str| {
                v.get(k)
                    .map(|x| {
                        x.as_str()
                            .map(str::to_string)
                            .unwrap_or_else(|| x.to_string())
                    })
                    .unwrap_or_default()
            };
            let video = str_of("type").trim_matches('"') == "2";
            match filter {
                Some("video") if !video => return None,
                Some("photo") if video => return None,
                _ => {}
            }
            let file = str_of("newUrl");
            if file.is_empty() {
                return None;
            }
            let thumb = str_of("newUrlThumb");
            let mut it = item(source_id, slug, &id);
            it.preview_url = if thumb.is_empty() {
                file.clone()
            } else {
                thumb
            };
            it.page_urls = vec![file.clone()];
            it.file_url = file;
            it.primary_file_type = if video { "video" } else { "photo" }.into();
            it.score = str_of("likes").trim_matches('"').parse().unwrap_or(0);
            it.favorite_count = it.score.max(0);
            it.tags = vec![slug.to_string(), it.primary_file_type.clone()];
            it.published_at = str_of("lastUpdate")
                .trim_matches('"')
                .parse::<i64>()
                .ok()
                .filter(|t| *t > 0)
                .and_then(|t| chrono::DateTime::from_timestamp(t, 0))
                .map(|d| d.to_rfc3339());
            Some(it)
        })
        .collect()
}

/// Parses the model grid (`/ajax/model/{slug}/...` fragment or full page).
pub fn parse_fapello_grid(
    source_id: &str,
    expected_slug: &str,
    html: &str,
) -> Vec<ExternalPostItem> {
    MEDIA_TILE
        .captures_iter(html)
        .filter_map(|c| {
            let (slug, media, body) = (&c[2], &c[3], &c[4]);
            if !expected_slug.is_empty() && slug != expected_slug {
                return None;
            }
            let thumb = IMG_SRC.captures(body)?.get(1)?.as_str().to_string();
            let video = PLAY_ICON.is_match(body) || DURATION.is_match(body);
            let mut it = item(source_id, slug, media);
            it.file_url = if video {
                video_from_thumb(&thumb)
            } else {
                full_from_thumb(&thumb)
            };
            it.page_urls = vec![it.file_url.clone()];
            it.preview_url = thumb;
            it.primary_file_type = if video { "video" } else { "photo" }.into();
            it.source_url = format!("https://fapello.com/{slug}/{media}/");
            Some(it)
        })
        .collect()
}

pub fn parse_fapello_detail(
    source_id: &str,
    slug: &str,
    media_id: &str,
    html: &str,
) -> Option<ExternalPostItem> {
    let (file, preview, kind) = if let Some(c) = FULL_BTN.captures(html) {
        let f = c.get(1).or(c.get(2))?.as_str().to_string();
        let og = OG_IMAGE
            .captures(html)
            .map(|c| c[1].to_string())
            .unwrap_or_else(|| f.clone());
        (f, og, "photo")
    } else if let Some(c) = FULL_IMAGE.captures(html) {
        let f = c[1].to_string();
        (f.clone(), f, "photo")
    } else if let Some(c) = VIDEO_SRC.captures(html) {
        let f = c.get(1).or(c.get(2))?.as_str().to_string();
        let poster = VIDEO_POSTER
            .captures(html)
            .map(|c| c[1].to_string())
            .unwrap_or_else(|| f.clone());
        (f, poster, "video")
    } else {
        return None;
    };
    let mut it = item(source_id, slug, media_id);
    let title = TITLE
        .captures(html)
        .map(|c| decode_html(c[1].trim()))
        .map(|t| {
            t.trim_end_matches("| Fapello")
                .trim_end_matches("- Fapello")
                .trim()
                .to_string()
        })
        .unwrap_or_default();
    if !title.is_empty() {
        it.title = title;
    }
    it.tags = DETAIL_TAG
        .captures_iter(html)
        .map(|c| c[1].to_string())
        .collect();
    it.score = LIKES
        .captures(html)
        .and_then(|c| c[1].parse().ok())
        .unwrap_or(0);
    it.favorite_count = it.score;
    it.preview_url = preview;
    it.page_urls = vec![file.clone()];
    it.file_url = file;
    it.primary_file_type = kind.into();
    let _ = html_attr; // shared helper kept for parity with grid parsing
    Some(it)
}

async fn get_text(
    url: &str,
    referer: &str,
    creds: &ExternalSiteCredentials,
) -> Result<(u16, String), PtiloError> {
    let client = build_http_client(creds, 20)?;
    let resp = client
        .get(url)
        .headers(build_headers(creds, Some(referer), None))
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("fapello request failed: {e}"),
        })?;
    let status = resp.status().as_u16();
    let body = resp.text().await.unwrap_or_default();
    if matches!(status, 403 | 503) && is_challenge(&body) {
        return Err(PtiloError::Internal {
            message: "fapello is behind a Cloudflare challenge; pages cannot be read automatically"
                .into(),
        });
    }
    Ok((status, body))
}

fn media_filter(req: &ExternalSearchRequest) -> Option<&'static str> {
    let words = req
        .tags
        .iter()
        .map(String::as_str)
        .chain(req.query.split_whitespace());
    let mut f = None;
    for w in words {
        match w.to_ascii_lowercase().as_str() {
            "video" | "videos" => f = Some("video"),
            "photo" | "photos" => f = Some("photo"),
            _ => {}
        }
    }
    f
}

fn slug_of(req: &ExternalSearchRequest) -> String {
    req.tags
        .iter()
        .map(String::as_str)
        .chain(req.query.split_whitespace())
        .find(|w| {
            !matches!(
                w.to_ascii_lowercase().as_str(),
                "video" | "videos" | "photo" | "photos" | "all"
            )
        })
        .unwrap_or("")
        .trim()
        .to_ascii_lowercase()
}

pub async fn search_fapello(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let slug = slug_of(req);
    let page = req.page.max(1);
    if slug.is_empty() {
        return Ok(ExternalSearchResponse {
            items: Vec::new(),
            next_cursor: None,
            has_next_page: false,
            plan: json!({ "engine": "fapello", "note": "model slug required" }),
        });
    }
    let filter = media_filter(req);
    let order = if filter == Some("video") { 2 } else { 1 };
    let enc: String = url::form_urlencoded::byte_serialize(slug.as_bytes()).collect();
    let api_url = format!("{API_HOST}/api/media/{enc}/{page}/{order}");
    let referer = format!("{API_HOST}/model/{enc}");
    let mut items = Vec::new();
    if let Ok((200, body)) = get_text(&api_url, &referer, &req.credentials).await
        && let Ok(v) = serde_json::from_str::<Value>(body.trim())
    {
        items = parse_fapello_api(&req.source_id, &slug, &v, filter);
    }
    let mut url = api_url;
    if items.is_empty() {
        let base = req.credentials.effective_base(
            ExternalSiteEngine::Fapello,
            &req.source_id,
            &req.base_url,
        );
        let seg = match filter {
            Some("video") => "videos/",
            Some("photo") => "photos/",
            _ => "",
        };
        url = format!(
            "{}/ajax/model/{enc}/{seg}page-{page}/",
            base.trim_end_matches('/')
        );
        let (status, body) = get_text(
            &url,
            &format!("{}/", base.trim_end_matches('/')),
            &req.credentials,
        )
        .await?;
        if (200..300).contains(&status) {
            items = parse_fapello_grid(&req.source_id, &slug, &body);
        }
    }
    items.truncate(req.limit.clamp(1, 100) as usize);
    let has_next = !items.is_empty();
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "engine": "fapello", "page": page, "slug": slug }),
    })
}

pub async fn fetch_fapello_post(
    source_id: &str,
    base: &str,
    id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let (slug, media) = split_native_id(id).ok_or_else(|| PtiloError::InvalidArgument {
        message: format!("invalid fapello id: {id}"),
    })?;
    let b = base.trim_end_matches('/');
    let url = if b.contains("fapello.is") || slug.is_empty() {
        format!("{b}/post/{media}")
    } else {
        format!("{b}/{slug}/{media}/")
    };
    let (status, body) = get_text(&url, &format!("{b}/"), creds).await?;
    if !(200..300).contains(&status) {
        return Err(PtiloError::NotFound {
            message: format!("fapello post {id} HTTP {status}"),
        });
    }
    parse_fapello_detail(source_id, &slug, &media, &body).ok_or_else(|| PtiloError::NotFound {
        message: format!("fapello post {id} not found"),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn api_items_respect_media_filter() {
        let raw = json!([
            { "id": 5, "type": "1", "newUrl": "https://fapello.is/c/5.jpg", "newUrlThumb": "https://fapello.is/c/5_t.jpg", "likes": "7", "lastUpdate": "1700000000" },
            { "id": 6, "type": "2", "newUrl": "https://cdn.fapello.com/c/6.mp4" }
        ]);
        let all = parse_fapello_api("prisma.fapello", "anna", &raw, None);
        assert_eq!(all.len(), 2);
        assert_eq!(all[0].native_id, "anna:5");
        assert_eq!(all[0].score, 7);
        assert!(all[0].published_at.is_some());
        let vids = parse_fapello_api("prisma.fapello", "anna", &raw, Some("video"));
        assert_eq!(vids.len(), 1);
        assert_eq!(vids[0].primary_file_type, "video");
    }

    #[test]
    fn grid_derives_full_and_video_urls() {
        let html = r#"<a href="https://fapello.com/anna/12/"><img src="https://fapello.com/content/a/anna/1000/anna_0012_300px.jpg"></a>
<a href="https://fapello.com/anna/13/"><img src="https://fapello.com/content/a/anna/1000/anna_0013_300px.jpg"><img src="assets/images/icon-play.svg"></a>
<a href="https://fapello.com/other/14/"><img src="x.jpg"></a>"#;
        let items = parse_fapello_grid("prisma.fapello", "anna", html);
        assert_eq!(items.len(), 2);
        assert_eq!(
            items[0].file_url,
            "https://fapello.com/content/a/anna/1000/anna_0012.jpg"
        );
        assert_eq!(
            items[1].file_url,
            "https://cdn.fapello.com/content/a/anna/1000/anna_0013.mp4"
        );
    }

    #[test]
    fn detail_and_challenge_and_ids() {
        let html = r#"<title>Anna | Fapello</title><a id="fullBtn" href="https://fapello.com/content/x.jpg">Full</a>
<a href="https://fapello.com/tags/blonde/" class="tags-chip">#blonde</a><span id="count_likes_1">42 Like</span>"#;
        let it = parse_fapello_detail("prisma.fapello", "anna", "12", html).unwrap();
        assert_eq!(it.file_url, "https://fapello.com/content/x.jpg");
        assert_eq!(it.title, "Anna");
        assert_eq!(it.tags, vec!["blonde"]);
        assert_eq!(it.score, 42);
        assert!(is_challenge("<html>Just a moment...</html>"));
        assert_eq!(
            split_native_id("anna:12"),
            Some(("anna".into(), "12".into()))
        );
        assert_eq!(split_native_id("99"), Some((String::new(), "99".into())));
        assert_eq!(split_native_id("anna:x"), None);
    }
}
