//! HTML-scraping adapters ported from Prisma (`rule34_us_provider.dart`,
//! `rule34_paheal_provider.dart`). Both sites expose no JSON post API, so
//! list and detail pages are parsed with regexes, mirroring the Dart logic.

use std::collections::{BTreeMap, BTreeSet};
use std::sync::LazyLock;

use ptilo_contracts::PtiloError;
use regex::Regex;
use serde_json::json;

use super::longtail_adapters::{build_headers, infer_file_type_from_url};
use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine, build_http_client,
};

fn re(p: &str) -> Regex {
    Regex::new(p).expect("static html regex")
}

pub(super) fn decode_html(v: &str) -> String {
    v.replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
}

/// `name="value"` / `name='value'` attribute lookup inside a tag snippet.
pub(super) fn html_attr(tag: &str, name: &str) -> String {
    let pat = format!(r#"(?i)\b{}\s*=\s*["']([^"']*)["']"#, regex::escape(name));
    Regex::new(&pat)
        .ok()
        .and_then(|r| r.captures(tag).map(|c| decode_html(&c[1])))
        .unwrap_or_default()
}

pub(super) fn absolute(url: &str, base: &str) -> String {
    let u = decode_html(url.trim());
    if u.is_empty() {
        return u;
    }
    if let Some(rest) = u.strip_prefix("//") {
        return format!("https://{rest}");
    }
    if u.starts_with("http://") || u.starts_with("https://") {
        return u;
    }
    let b = base.trim().trim_end_matches('/');
    if u.starts_with('/') {
        format!("{b}{u}")
    } else {
        format!("{b}/{u}")
    }
}

fn base_item(source_id: &str, id: &str) -> ExternalPostItem {
    ExternalPostItem {
        source_id: source_id.to_string(),
        native_id: id.to_string(),
        title: String::new(),
        author_id: String::new(),
        author_name: String::new(),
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
        media_headers: BTreeMap::new(),
        description: String::new(),
        source_url: String::new(),
        primary_file_type: "photo".into(),
        creator_service: None,
        attachments: Vec::new(),
        published_at: None,
    }
}

fn finish(mut item: ExternalPostItem, base: &str) -> ExternalPostItem {
    if item.title.is_empty() {
        item.title = if item.tags.is_empty() {
            format!("#{}", item.native_id)
        } else {
            item.tags
                .iter()
                .take(4)
                .cloned()
                .collect::<Vec<_>>()
                .join(" ")
        };
    }
    if !item.file_url.is_empty() {
        item.page_urls = vec![item.file_url.clone()];
    }
    item.media_headers
        .insert("Referer".into(), format!("{}/", base.trim_end_matches('/')));
    item
}

fn dedup(tags: impl IntoIterator<Item = String>) -> Vec<String> {
    let mut seen = BTreeSet::new();
    tags.into_iter()
        .filter(|t| !t.is_empty() && seen.insert(t.clone()))
        .collect()
}

fn split_tags(raw: &str, sep_comma_only: bool) -> Vec<String> {
    let decoded = decode_html(raw);
    let parts: Vec<String> = if sep_comma_only {
        decoded
            .split(',')
            .map(|t| t.trim().replace(' ', "_"))
            .collect()
    } else {
        decoded
            .replace(',', " ")
            .split_whitespace()
            .map(|t| t.to_ascii_lowercase())
            .collect()
    };
    dedup(parts)
}

// ───────────────────────────── Rule34.us ─────────────────────────────

static R34US_CARD: LazyLock<Regex> = LazyLock::new(|| {
    re(
        r#"(?i)<div\b([^>]*)>\s*<a\b[^>]*\bid=["']?(\d+)["']?[^>]*href=["']([^"']*id=\d+[^"']*)["'][^>]*>\s*<img\b([^>]*)>"#,
    )
});
static R34US_THUMB: LazyLock<Regex> =
    LazyLock::new(|| re(r"(?i)thumbnails/([a-f0-9]+)/([a-f0-9]+)/thumbnail_([a-f0-9]+)\."));
static R34US_ORIG_LI: LazyLock<Regex> = LazyLock::new(|| {
    re(r#"(?i)<a[^>]+href=["']([^"']+)["'][^>]*>\s*<li[^>]*>\s*Original\s*</li>\s*</a>"#)
});
static R34US_ORIG_A: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?i)<a[^>]+href=["']([^"']+)["'][^>]*>\s*Original\s*</a>"#));
static VIDEO_SOURCE: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?i)<source[^>]+src=["']([^"']+\.(?:webm|mp4)[^"']*)["']"#));
static VIDEO_TAG: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)<video\b[^>]*>"));
static R34US_IMG: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?i)<img\b[^>]*style=["'][^"']*max-width:\s*100%[^"']*["'][^>]*>"#));
static R34US_TAG: LazyLock<Regex> = LazyLock::new(|| {
    re(
        r#"(?is)<li\s+class=["']([^"']+-tag)["'][^>]*>.*?<a\b[^>]*href=["'][^"']*(?:[?&]|&amp;)q=([^"'&]+)[^"']*["'][^>]*>"#,
    )
});

fn r34us_media(thumb: &str, video: bool, gif: bool, png: bool) -> (String, String) {
    let Some(c) = R34US_THUMB.captures(thumb) else {
        return (thumb.to_string(), thumb.to_string());
    };
    let (d1, d2, h) = (&c[1], &c[2], &c[3]);
    let poster = format!("https://video.rule34.us/images/{d1}/{d2}/{h}.jpg");
    let media = if video {
        format!("https://video.rule34.us/images/{d1}/{d2}/{h}.mp4")
    } else {
        let ext = if gif {
            "gif"
        } else if png {
            "png"
        } else {
            "jpeg"
        };
        format!("https://img2.rule34.us/images/{d1}/{d2}/{h}.{ext}")
    };
    (media, poster)
}

pub fn parse_rule34us_list(source_id: &str, base: &str, html: &str) -> Vec<ExternalPostItem> {
    let mut out = Vec::new();
    for c in R34US_CARD.captures_iter(html) {
        let (div, id, img) = (&c[1], &c[2], &c[4]);
        let preview = absolute(&html_attr(img, "src"), base);
        if preview.is_empty() {
            continue;
        }
        let tags = split_tags(&html_attr(img, "title"), true);
        let has = |t: &str| tags.iter().any(|x| x == t);
        let video = div.contains("#0000ff") || has("video") || has("mp4") || has("webm");
        let gif = !video && (has("gif") || has("animated_gif"));
        let (media, poster) = r34us_media(&preview, video, gif, has("png"));
        let mut item = base_item(source_id, id);
        item.preview_url = if video { poster } else { preview };
        item.file_url = media;
        item.primary_file_type = if video {
            "video"
        } else if gif {
            "gif"
        } else {
            "photo"
        }
        .into();
        item.source_url = format!(
            "{}/index.php?r=posts/view&id={id}",
            base.trim_end_matches('/')
        );
        item.tags = tags;
        out.push(finish(item, base));
    }
    out
}

pub fn parse_rule34us_detail(
    source_id: &str,
    base: &str,
    id: &str,
    html: &str,
) -> Option<ExternalPostItem> {
    let original = R34US_ORIG_LI
        .captures(html)
        .or_else(|| R34US_ORIG_A.captures(html))
        .map(|c| absolute(&c[1], base))
        .unwrap_or_default();
    let mut videos: Vec<String> = VIDEO_SOURCE
        .captures_iter(html)
        .map(|c| absolute(&c[1], base))
        .collect();
    videos.sort_by_key(|u| !u.to_ascii_lowercase().contains(".mp4"));
    let video_tag = VIDEO_TAG.find(html).map(|m| m.as_str()).unwrap_or("");
    let img_tag = R34US_IMG.find(html).map(|m| m.as_str()).unwrap_or("");
    let img_src = absolute(&html_attr(img_tag, "src"), base);
    let dim = |k: &str| {
        html_attr(img_tag, k)
            .parse()
            .ok()
            .or_else(|| html_attr(video_tag, k).parse().ok())
            .unwrap_or(0)
    };
    let orig_ok = !original.is_empty() && !original.ends_with('/');
    let video = !videos.is_empty() || (orig_ok && infer_file_type_from_url(&original) == "video");
    let file = videos
        .first()
        .cloned()
        .or_else(|| orig_ok.then(|| original.clone()))
        .unwrap_or(img_src.clone());
    if file.is_empty() {
        return None;
    }
    let poster = absolute(&html_attr(video_tag, "poster"), base);
    let mut tags: Vec<String> = R34US_TAG
        .captures_iter(html)
        .map(|c| {
            let raw: String = url::form_urlencoded::parse(format!("q={}", &c[2]).as_bytes())
                .next()
                .map(|(_, v)| v.into_owned())
                .unwrap_or_default();
            raw.replace(' ', "_")
        })
        .collect();
    tags = dedup(tags);
    if tags.is_empty() {
        tags = split_tags(&html_attr(img_tag, "alt"), true);
    }
    let mut item = base_item(source_id, id);
    item.preview_url = if !poster.is_empty() {
        poster
    } else if !img_src.is_empty() {
        img_src
    } else {
        file.clone()
    };
    item.primary_file_type = if video {
        "video".into()
    } else {
        infer_file_type_from_url(&file)
    };
    item.file_url = file;
    item.width = dim("width");
    item.height = dim("height");
    item.tags = tags;
    item.source_url = format!(
        "{}/index.php?r=posts/view&id={id}",
        base.trim_end_matches('/')
    );
    Some(finish(item, base))
}

// ───────────────────────────── Paheal ─────────────────────────────

static PAHEAL_THUMB: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?is)<div[^>]+class=['"][^'"]*\bshm-thumb\b[^'"]*['"].*?</div>"#));
static PAHEAL_FILE_ONLY: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?i)<a[^>]+href=['"]([^'"]+)['"][^>]*>\s*(?:File|Image) Only\s*</a>"#));
static IMG_SRC: LazyLock<Regex> = LazyLock::new(|| re(r#"(?i)<img[^>]+src=['"]([^'"]+)['"]"#));
static DIMENSIONS: LazyLock<Regex> = LazyLock::new(|| re(r"(\d+)x(\d+)"));
static PAHEAL_MEDIA: LazyLock<Regex> = LazyLock::new(|| {
    re(r#"(?i)<(?:img|video|source)[^>]+src=['"]([^'"]+(?:jpg|jpeg|png|gif|webm|mp4)[^'"]*)['"]"#)
});
static OG_IMAGE: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?i)<meta[^>]+property=['"]og:image['"][^>]+content=['"]([^'"]+)['"]"#));
static KEYWORDS: LazyLock<Regex> =
    LazyLock::new(|| re(r#"(?i)<meta[^>]+name=['"]keywords['"][^>]+content=['"]([^'"]+)['"]"#));
static PAHEAL_VIEW: LazyLock<Regex> = LazyLock::new(|| re(r"/post/view/(\d+)"));

fn paheal_type(v: &str) -> String {
    let l = v.to_ascii_lowercase();
    if l.contains("webm") || l.contains("mp4") {
        "video"
    } else if l.contains("gif") {
        "gif"
    } else {
        "photo"
    }
    .into()
}

pub fn parse_paheal_list(source_id: &str, base: &str, html: &str) -> Vec<ExternalPostItem> {
    let mut out = Vec::new();
    for m in PAHEAL_THUMB.find_iter(html) {
        let block = m.as_str();
        let id = html_attr(block, "data-post-id");
        let file = PAHEAL_FILE_ONLY
            .captures(block)
            .map(|c| absolute(&c[1], base))
            .unwrap_or_default();
        let preview = IMG_SRC
            .captures(block)
            .map(|c| absolute(&c[1], base))
            .unwrap_or_default();
        if id.is_empty() || (file.is_empty() && preview.is_empty()) {
            continue;
        }
        let media = if file.is_empty() {
            preview.clone()
        } else {
            file
        };
        let title = html_attr(block, "title");
        let mut item = base_item(source_id, &id);
        if let Some(d) = DIMENSIONS.captures(&title) {
            item.width = d[1].parse().unwrap_or(0);
            item.height = d[2].parse().unwrap_or(0);
        }
        item.primary_file_type = paheal_type(&format!("{} {media}", html_attr(block, "data-ext")));
        item.preview_url = if preview.is_empty() {
            media.clone()
        } else {
            preview
        };
        item.file_url = media;
        item.tags = split_tags(&html_attr(block, "data-tags"), false);
        item.source_url = format!("{}/post/view/{id}", base.trim_end_matches('/'));
        out.push(finish(item, base));
    }
    if out.is_empty()
        && let Some(c) = PAHEAL_VIEW.captures(html)
        && let Some(single) = parse_paheal_detail(source_id, base, &c[1], html)
    {
        out.push(single);
    }
    out
}

pub fn parse_paheal_detail(
    source_id: &str,
    base: &str,
    id: &str,
    html: &str,
) -> Option<ExternalPostItem> {
    let file = PAHEAL_FILE_ONLY
        .captures(html)
        .or_else(|| PAHEAL_MEDIA.captures(html))
        .map(|c| absolute(&c[1], base))
        .unwrap_or_default();
    let preview = OG_IMAGE
        .captures(html)
        .map(|c| absolute(&c[1], base))
        .unwrap_or_default();
    let media = if file.is_empty() {
        preview.clone()
    } else {
        file
    };
    if media.is_empty() {
        return None;
    }
    let mut item = base_item(source_id, id);
    item.tags = KEYWORDS
        .captures(html)
        .map(|c| split_tags(&c[1], false))
        .unwrap_or_default();
    item.primary_file_type = paheal_type(&media);
    item.preview_url = if preview.is_empty() {
        media.clone()
    } else {
        preview
    };
    item.file_url = media;
    item.source_url = format!("{}/post/view/{id}", base.trim_end_matches('/'));
    Some(finish(item, base))
}

// ───────────────────────────── HTTP glue ─────────────────────────────

async fn get_html(
    url: &str,
    base: &str,
    creds: &ExternalSiteCredentials,
    label: &str,
) -> Result<Option<String>, PtiloError> {
    let client = build_http_client(creds, 20)?;
    let headers = build_headers(
        creds,
        Some(&format!("{}/", base.trim_end_matches('/'))),
        None,
    );
    let resp = client
        .get(url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("{label} request failed: {e}"),
        })?;
    if resp.status().as_u16() == 404 {
        return Ok(None);
    }
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("{label} HTTP {}", resp.status().as_u16()),
        });
    }
    resp.text()
        .await
        .map(Some)
        .map_err(|e| PtiloError::Internal {
            message: format!("{label} body read failed: {e}"),
        })
}

fn joined_tags(req: &ExternalSearchRequest) -> Vec<String> {
    let mut t: Vec<String> = req
        .tags
        .iter()
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty() && s != "all")
        .collect();
    t.extend(req.query.split_whitespace().map(ToOwned::to_owned));
    t
}

fn enc(s: &str) -> String {
    url::form_urlencoded::byte_serialize(s.as_bytes()).collect()
}

pub async fn search_rule34us(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::Rule34Us, &req.source_id, &req.base_url);
    let page = req.page.max(1);
    let mut tags = joined_tags(req);
    if req.sort == "score"
        && !tags
            .iter()
            .any(|t| t.starts_with("sort:") || t.starts_with("order:"))
    {
        tags.push("sort:score:desc".into());
    }
    // Site pages are 0-based.
    let mut url = format!("{base}/index.php?r=posts/index&page={}", page - 1);
    if !tags.is_empty() {
        url.push_str(&format!("&q={}", enc(&tags.join(" "))));
    }
    let html = get_html(&url, &base, &req.credentials, "rule34us")
        .await?
        .unwrap_or_default();
    let mut items = parse_rule34us_list(&req.source_id, &base, &html);
    let has_next = !items.is_empty();
    items.truncate(req.limit.clamp(1, 100) as usize);
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "engine": "rule34us", "page": page }),
    })
}

pub async fn fetch_rule34us_post(
    source_id: &str,
    base: &str,
    id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let url = format!(
        "{}/index.php?r=posts/view&id={}",
        base.trim_end_matches('/'),
        enc(id)
    );
    get_html(&url, base, creds, "rule34us")
        .await?
        .and_then(|h| parse_rule34us_detail(source_id, base, id, &h))
        .ok_or_else(|| PtiloError::NotFound {
            message: format!("rule34us post {id} not found"),
        })
}

pub async fn search_paheal(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base =
        req.credentials
            .effective_base(ExternalSiteEngine::Paheal, &req.source_id, &req.base_url);
    let page = req.page.max(1);
    let q: Vec<String> = joined_tags(req)
        .iter()
        .map(|t| enc(&t.replace(' ', "_")))
        .collect();
    let b = base.trim_end_matches('/');
    let url = if q.is_empty() {
        format!("{b}/post/list/{page}")
    } else {
        format!("{b}/post/list/{}/{page}", q.join("%20"))
    };
    let html = get_html(&url, &base, &req.credentials, "paheal")
        .await?
        .unwrap_or_default();
    let mut items = parse_paheal_list(&req.source_id, &base, &html);
    let has_next = !items.is_empty();
    items.truncate(req.limit.clamp(1, 100) as usize);
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!({ "requestUrl": url, "engine": "paheal", "page": page }),
    })
}

pub async fn fetch_paheal_post(
    source_id: &str,
    base: &str,
    id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let url = format!("{}/post/view/{}", base.trim_end_matches('/'), enc(id));
    get_html(&url, base, creds, "paheal")
        .await?
        .and_then(|h| parse_paheal_detail(source_id, base, id, &h))
        .ok_or_else(|| PtiloError::NotFound {
            message: format!("paheal post {id} not found"),
        })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rule34us_list_derives_media_from_thumbnail() {
        let html = r#"<div style="border: 3px solid #0000ff;"><a id="42" href="index.php?r=posts/view&id=42"><img src="https://img2.rule34.us/thumbnails/f1/44/thumbnail_abc123.jpg" title="owl, video"></a></div>
<div><a id="43" href="index.php?r=posts/view&id=43"><img src="https://img2.rule34.us/thumbnails/aa/bb/thumbnail_def456.jpg" title="cat, png"></a></div>"#;
        let items = parse_rule34us_list("booru.rule34us", "https://rule34.us", html);
        assert_eq!(items.len(), 2);
        assert_eq!(items[0].primary_file_type, "video");
        assert_eq!(
            items[0].file_url,
            "https://video.rule34.us/images/f1/44/abc123.mp4"
        );
        assert_eq!(
            items[1].file_url,
            "https://img2.rule34.us/images/aa/bb/def456.png"
        );
        assert_eq!(items[1].tags, vec!["cat", "png"]);
    }

    #[test]
    fn rule34us_detail_prefers_mp4_and_reads_tags() {
        let html = r#"<video width="640" height="480" poster="/p.jpg"><source src="/a.webm"><source src="/a.mp4"></video>
<li class="artist-tag"><a href="index.php?r=posts/index&amp;q=some+artist">x</a></li>"#;
        let item = parse_rule34us_detail("booru.rule34us", "https://rule34.us", "9", html).unwrap();
        assert_eq!(item.file_url, "https://rule34.us/a.mp4");
        assert_eq!(item.preview_url, "https://rule34.us/p.jpg");
        assert_eq!((item.width, item.height), (640, 480));
        assert_eq!(item.tags, vec!["some_artist"]);
    }

    #[test]
    fn paheal_list_and_detail_fallback() {
        let html = r#"<div class="shm-thumb thumb" data-post-id="7" data-tags="Owl Night" data-ext="jpg" title="Owl // 800x600 // 1MB"><img src="/thumbs/7.jpg"><a href="https://r34i.paheal-cdn.net/7.jpg">File Only</a></div>"#;
        let items = parse_paheal_list("booru.paheal", "https://rule34.paheal.net", html);
        assert_eq!(items.len(), 1);
        assert_eq!((items[0].width, items[0].height), (800, 600));
        assert_eq!(items[0].tags, vec!["owl", "night"]);
        assert_eq!(
            items[0].preview_url,
            "https://rule34.paheal.net/thumbs/7.jpg"
        );

        let single = r#"<a href="/post/view/8">x</a><meta property="og:image" content="https://cdn/8.png"><meta name="keywords" content="a, b">"#;
        let items = parse_paheal_list("booru.paheal", "https://rule34.paheal.net", single);
        assert_eq!(items[0].native_id, "8");
        assert_eq!(items[0].file_url, "https://cdn/8.png");
        assert_eq!(items[0].tags, vec!["a", "b"]);
    }
}
