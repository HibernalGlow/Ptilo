//! Gelbooru's public post pages, used without API credentials (BooruFlow).
use std::{collections::HashSet, sync::LazyLock};

use ptilo_contracts::PtiloError;
use ptilo_network::BooruQueryPlan;
use regex::Regex;
use serde_json::json;
use url::Url;

use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine as Engine,
    classic_booru::{get_response, map_post, rating, resolve_media},
    html_scrape_adapters::html_attr,
};

const SITE_PAGE_SIZE: u32 = 42;
static LINK: LazyLock<Regex> =
    LazyLock::new(|| Regex::new(r"(?is)<a\b([^>]*)>(.*?)</a\s*>").unwrap());
static IMAGE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"(?i)<img\b([^>]*)>").unwrap());
static META: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"(?i)<meta\b([^>]*)>").unwrap());
static RATING: LazyLock<Regex> =
    LazyLock::new(|| Regex::new(r"(?i)<li\b[^>]*>\s*rating:\s*([a-z]+)").unwrap());
static ARTIST_TAG_LI: LazyLock<Regex> = LazyLock::new(|| {
    Regex::new(r#"(?is)<li\b[^>]*class=["'][^"']*\btag-type-artist\b[^"']*["'][^>]*>(.*?)</li\s*>"#)
        .unwrap()
});
static HTML_TAG: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"<[^>]*>").unwrap());

pub(super) fn anonymous(engine: Engine, source: &str, creds: &ExternalSiteCredentials) -> bool {
    engine == Engine::Gelbooru
        && matches!(source, "gelbooru" | "booru.gelbooru")
        && creds.api_key.trim().is_empty()
        && creds.user_id.trim().is_empty()
}

pub(super) fn official_url(base: &str) -> bool {
    Url::parse(base)
        .is_ok_and(|u| matches!(u.host_str(), Some("gelbooru.com" | "www.gelbooru.com")))
}

fn page_url(base: &str) -> Result<Url, PtiloError> {
    Url::parse(&format!("{base}/index.php")).map_err(|_| PtiloError::InvalidArgument {
        message: "invalid Gelbooru base URL".into(),
    })
}

async fn read_html(url: &Url, creds: &ExternalSiteCredentials) -> Result<String, PtiloError> {
    let resp = get_response(Engine::Gelbooru, url.as_str(), creds).await?;
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("Gelbooru public page HTTP {}", resp.status().as_u16()),
        });
    }
    resp.text().await.map_err(|e| PtiloError::Internal {
        message: format!("Gelbooru public page failed: {}", e.without_url()),
    })
}

fn public_media(base: &Url, value: &str) -> Option<String> {
    let url = resolve_media(base, value)?;
    let media = Url::parse(&url).ok()?;
    let host = media.host_str()?;
    (Some(host) == base.host_str() || host.ends_with(".gelbooru.com")).then_some(url)
}

fn extract_artist_tags(html: &str) -> Vec<String> {
    let mut artists = Vec::new();
    for row in ARTIST_TAG_LI.captures_iter(html) {
        for anchor in LINK.captures_iter(&row[1]) {
            let href = html_attr(&anchor[1], "href");
            if !href.contains("page=post") || !href.contains("tags=") {
                continue;
            }
            let text = HTML_TAG
                .replace_all(&anchor[2], "")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
            let tag = text.split_whitespace().collect::<Vec<_>>().join("_");
            if tag.is_empty()
                || matches!(
                    tag.to_ascii_lowercase().as_str(),
                    "+" | "-"
                        | "?"
                        | "unknown"
                        | "unknown_artist"
                        | "artist_unknown"
                        | "artist_request"
                        | "anonymous_artist"
                )
            {
                continue;
            }
            if !artists
                .iter()
                .any(|existing: &String| existing.eq_ignore_ascii_case(&tag))
            {
                artists.push(tag);
            }
        }
    }
    artists
}

fn parse_listing(
    base: &Url,
    source: &str,
    html: &str,
    offset: u64,
) -> (Vec<ExternalPostItem>, bool) {
    let mut seen = HashSet::new();
    let mut posts = Vec::new();
    let mut next = false;
    for capture in LINK.captures_iter(html) {
        let href = html_attr(&capture[1], "href");
        if href.is_empty() {
            continue;
        }
        let Ok(link) = base.join(&href) else {
            continue;
        };
        if link.origin() != base.origin() || link.path() != base.path() {
            continue;
        }
        let pairs = link
            .query_pairs()
            .collect::<std::collections::HashMap<_, _>>();
        match pairs.get("s").map(|s| s.as_ref()) {
            Some("list") => {
                next |= pairs
                    .get("pid")
                    .and_then(|s| s.parse::<u64>().ok())
                    .is_some_and(|pid| pid > offset);
            }
            Some("view") => {
                let Some(id) = pairs.get("id").and_then(|s| s.parse::<u64>().ok()) else {
                    continue;
                };
                let Some(img) = IMAGE.captures(&capture[2]) else {
                    continue;
                };
                let Some(preview) = public_media(base, &html_attr(&img[1], "src"))
                    .filter(|u| u.contains("/thumbnails/"))
                else {
                    continue;
                };
                if !seen.insert(id) {
                    continue;
                }
                let title = html_attr(&img[1], "title");
                let mut rating = "unknown";
                let mut score = "0";
                let mut tags = Vec::new();
                for token in title.split_whitespace() {
                    if let Some(value) = token.strip_prefix("rating:") {
                        rating = value;
                    } else if let Some(value) = token.strip_prefix("score:") {
                        score = value;
                    } else if token.starts_with("user:") {
                        // `user:` in Gelbooru's thumbnail title is the uploader, not the artist.
                    } else {
                        tags.push(token);
                    }
                }
                let root = base.join(".").expect("HTTP base");
                let raw = json!({"id":id,"rating":rating,"score":score,"tags":tags,"preview_url":preview});
                if let Some(mut item) = map_post(Engine::Gelbooru, source, &root, &raw) {
                    // A public search card has only a thumbnail. Resolve the original through detail.
                    item.file_url.clear();
                    item.page_urls.clear();
                    posts.push(item);
                }
            }
            _ => {}
        }
    }
    (posts, next)
}

pub(super) async fn search(
    req: &ExternalSearchRequest,
    base: &str,
    plan: BooruQueryPlan,
) -> Result<ExternalSearchResponse, PtiloError> {
    let limit = req.limit.clamp(1, SITE_PAGE_SIZE);
    let page = req.page.max(1);
    let offset = u64::from(page - 1) * u64::from(limit);
    let mut url = page_url(base)?;
    let tags = if plan.remote_tags.is_empty() {
        "all".to_owned()
    } else {
        plan.remote_tags.join(" ")
    };
    url.query_pairs_mut()
        .append_pair("page", "post")
        .append_pair("s", "list")
        .append_pair("tags", &tags)
        .append_pair("pid", &offset.to_string());
    let html = read_html(&url, &req.credentials).await?;
    let (posts, next_link) = parse_listing(&url, &req.source_id, &html, offset);
    if posts.is_empty() && !html.contains("Nobody here but us chickens!") {
        return Err(PtiloError::Internal {
            message: "Gelbooru public listing did not contain posts or an empty result marker"
                .into(),
        });
    }
    let has_next = page < u32::MAX
        && (posts.len() > limit as usize || (posts.len() == limit as usize && next_link));
    let items = posts
        .into_iter()
        .take(limit as usize)
        .filter(|p| {
            req.ratings.is_empty()
                || (p.rating != "unknown"
                    && req
                        .ratings
                        .iter()
                        .any(|r| rating(req.engine, r) == p.rating))
        })
        .collect();
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!(plan),
    })
}

fn parse_detail(url: &Url, source: &str, id: u64, html: &str) -> Option<ExternalPostItem> {
    let mut video = None;
    let mut image = None;
    for meta in META.captures_iter(html) {
        match html_attr(&meta[1], "property").as_str() {
            "og:video" | "og:video:url" | "og:video:secure_url" => {
                video = public_media(url, &html_attr(&meta[1], "content")).or(video)
            }
            "og:image" => image = public_media(url, &html_attr(&meta[1], "content")).or(image),
            _ => {}
        }
    }
    let still = image
        .as_deref()
        .filter(|u| u.contains("/images/") || u.contains("/samples/"));
    let file = video.as_deref().or(still)?;
    let rating = RATING
        .captures(html)
        .and_then(|m| m.get(1))
        .map_or("unknown", |m| m.as_str());
    let img = IMAGE
        .captures_iter(html)
        .find(|c| html_attr(&c[1], "id") == "image");
    let (width, height, preview) = img
        .map(|m| {
            (
                html_attr(&m[1], "width"),
                html_attr(&m[1], "height"),
                public_media(url, &html_attr(&m[1], "src")),
            )
        })
        .unwrap_or_default();
    let artists = extract_artist_tags(html);
    let base = url.join(".").ok()?;
    let raw = json!({
        "id": id,
        "rating": rating,
        "width": width,
        "height": height,
        "tag_string_artist": artists.join(" "),
        "file_url": file,
        "preview_url": preview.or_else(|| still.map(str::to_owned)),
    });
    map_post(Engine::Gelbooru, source, &base, &raw)
}

pub(super) async fn detail(
    source: &str,
    base: &str,
    id: u64,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let mut url = page_url(base)?;
    url.query_pairs_mut()
        .append_pair("page", "post")
        .append_pair("s", "view")
        .append_pair("id", &id.to_string());
    let html = read_html(&url, creds).await?;
    parse_detail(&url, source, id, &html).ok_or_else(|| PtiloError::NotFound {
        message: format!("Gelbooru public post has no media: {id}"),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn public_listing_keeps_per_post_rating_and_does_not_invent_originals() {
        let url = page_url("https://gelbooru.com").unwrap();
        let html = r#"
            <a href="?page=post&amp;s=view&amp;id=12">Text link</a>
            <a href="?page=post&amp;s=view&amp;id=13"><img src="//img4.gelbooru.com/thumbnails/13.jpg" title="blue_sky score:17 rating:general"></a>
            <a href="?page=post&amp;s=view&amp;id=14"><img src="/thumbnails/14.jpg" title="rating:questionable"></a>
            <a href="?page=post&amp;s=view&amp;id=15"><img src="https://unrelated.example/thumbnails/15.jpg"></a>
            <a href="?page=post&amp;s=list&amp;pid=42">Next</a>
        "#;
        let (posts, next) = parse_listing(&url, "gelbooru", html, 0);
        assert!(next);
        assert_eq!(posts.len(), 2);
        assert_eq!((&*posts[0].native_id, &*posts[0].rating), ("13", "general"));
        assert_eq!(posts[0].tags, ["blue_sky"]);
        assert_eq!(posts[0].score, 17);
        assert_eq!(
            posts[0].preview_url,
            "https://img4.gelbooru.com/thumbnails/13.jpg"
        );
        assert!(posts[0].file_url.is_empty() && posts[0].page_urls.is_empty());
        assert_eq!(posts[1].rating, "questionable");
    }

    #[test]
    fn public_detail_prefers_the_original_to_the_visible_sample() {
        let url = page_url("https://gelbooru.com").unwrap();
        let post = parse_detail(
            &url,
            "gelbooru",
            13,
            r#"
            <meta content="https://img4.gelbooru.com//images/13.png" property="og:image">
            <img id="image" src="https://img4.gelbooru.com/samples/13.jpg" width="850" height="520">
            <li>Rating: General</li>
        "#,
        )
        .unwrap();
        assert_eq!(post.file_url, "https://img4.gelbooru.com//images/13.png");
        assert_eq!(post.preview_url, "https://img4.gelbooru.com/samples/13.jpg");
        assert_eq!(
            post.source_url,
            "https://gelbooru.com/index.php?page=post&s=view&id=13"
        );
        assert_eq!(post.author_name, "");
        assert_eq!(post.author_id, "");
    }

    #[test]
    fn public_detail_extracts_artist_tags_and_listing_skips_uploader() {
        let url = page_url("https://example.test").unwrap();
        let listing_html = r#"
            <a href="?page=post&amp;s=view&amp;id=21">
                <img src="/thumbnails/21.jpg" title="1girl user:some_uploader rating:general">
            </a>
        "#;
        let (posts, _) = parse_listing(&url, "gelbooru", listing_html, 0);
        assert_eq!(posts.len(), 1);
        assert_eq!(posts[0].author_name, "");
        assert_eq!(posts[0].author_id, "");

        let detail_html = r#"
            <meta content="/images/21.png" property="og:image">
            <img id="image" src="/samples/21.jpg" width="800" height="600">
            <ul>
                <li class="tag-type-artist"><a href="?page=post&amp;s=list&amp;tags=unknown_artist">unknown artist</a></li>
                <li class="tag-type-artist"><a href="?page=post&amp;s=list&amp;tags=wlop">wlop</a></li>
            </ul>
            <li>Rating: General</li>
        "#;
        let detail = parse_detail(&url, "gelbooru", 21, detail_html).unwrap();
        assert_eq!(detail.author_name, "wlop");
        assert_eq!(detail.author_id, "wlop");
    }
}
