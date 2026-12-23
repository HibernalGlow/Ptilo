//! Pure-Rust Shaft Discover & Ranking client (1:1 port of CMP `ShaftDiscoverClient.kt`).
//!
//! Exposes `shaft_discover.*` RPC methods directly on `VendorPixivService` with
//! zero Kotlin dependency, TTL response caching, and background thumbnail prefetch.

use std::sync::OnceLock;
use std::time::Duration;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};
use url::form_urlencoded;

use super::{VendorPixivService, envelope};

pub(crate) const DEFAULT_SHAFT_DISCOVER_BASE_URL: &str = "http://36.138.103.18:30009";
pub(crate) const UGOIRA_TAG: &str = "うごイラ";
const SHAFT_RANK_TTL: Duration = Duration::from_secs(120);

fn shaft_http_client() -> &'static reqwest::Client {
    static CLIENT: OnceLock<reqwest::Client> = OnceLock::new();
    CLIENT.get_or_init(|| {
        reqwest::Client::builder()
            .connect_timeout(Duration::from_secs(10))
            .timeout(Duration::from_secs(15))
            .build()
            .unwrap_or_else(|_| reqwest::Client::new())
    })
}

fn resolve_url(path_or_url: &str, base_url: &str) -> String {
    let trimmed = path_or_url.trim();
    if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        return trimmed.to_string();
    }
    let root = base_url.trim_end_matches('/');
    let clean = trimmed.trim_start_matches('/');
    format!("{root}/{clean}")
}

pub(crate) fn build_query(pairs: &[(&str, String)]) -> String {
    let mut ser = form_urlencoded::Serializer::new(String::new());
    for (k, v) in pairs {
        if !v.is_empty() {
            ser.append_pair(k, v);
        }
    }
    ser.finish()
}

pub(crate) fn build_most_bookmarked_path(
    work_type: &str,
    limit: u32,
    ai: Option<&str>,
    year: Option<&str>,
    month: Option<&str>,
    tag: Option<&str>,
    restrict: Option<&str>,
    q: Option<&str>,
    length: Option<&str>,
) -> String {
    let mut pairs = vec![
        ("type", work_type.to_string()),
        ("limit", limit.to_string()),
    ];
    if let Some(v) = ai.filter(|s| !s.trim().is_empty()) {
        pairs.push(("ai", v.trim().to_string()));
    }
    if let Some(v) = year.filter(|s| !s.trim().is_empty()) {
        pairs.push(("year", v.trim().to_string()));
    }
    if let Some(v) = month.filter(|s| !s.trim().is_empty()) {
        pairs.push(("month", v.trim().to_string()));
    }
    if let Some(v) = tag.filter(|s| !s.trim().is_empty()) {
        pairs.push(("tag", v.trim().to_string()));
    }
    if let Some(v) = restrict.filter(|s| !s.trim().is_empty()) {
        pairs.push(("restrict", v.trim().to_string()));
    }
    if let Some(v) = q.filter(|s| !s.trim().is_empty()) {
        pairs.push(("q", v.trim().to_string()));
    }
    if work_type == "novel"
        && let Some(v) = length.filter(|s| !s.trim().is_empty())
    {
        pairs.push(("length", v.trim().to_string()));
    }
    format!("api/v1/discover/most-bookmarked?{}", build_query(&pairs))
}

pub(crate) fn build_recent_works_path(
    work_type: &str,
    limit: u32,
    window: Option<&str>,
) -> String {
    let mut pairs = vec![
        ("type", work_type.to_string()),
        ("limit", limit.to_string()),
    ];
    if let Some(v) = window.filter(|s| !s.trim().is_empty()) {
        pairs.push(("window", v.trim().to_string()));
    }
    format!("api/v1/recent/works?{}", build_query(&pairs))
}

pub(crate) fn build_trending_works_path(
    work_type: &str,
    window: &str,
    limit: u32,
    sort: &str,
) -> String {
    let pairs = vec![
        ("type", work_type.to_string()),
        ("window", window.to_string()),
        ("limit", limit.to_string()),
        ("sort", sort.to_string()),
        ("include_meta", "1".to_string()),
    ];
    format!("api/v1/trending/works?{}", build_query(&pairs))
}

async fn fetch_json(url: &str) -> Result<Value, String> {
    let resp = shaft_http_client()
        .get(url)
        .send()
        .await
        .map_err(|e| format!("Shaft 榜单服务连接失败：{e}"))?;
    let status = resp.status();
    if !status.is_success() {
        return Err(format!("Shaft 榜单服务返回 HTTP {}", status.as_u16()));
    }
    let body = resp
        .text()
        .await
        .map_err(|e| format!("Shaft 榜单服务读取响应失败：{e}"))?;
    if body.trim().is_empty() {
        return Err("Shaft 榜单服务返回空响应".to_string());
    }
    serde_json::from_str::<Value>(&body).map_err(|e| format!("Shaft 榜单服务 JSON 解析失败：{e}"))
}

fn opt_str<'a>(obj: &'a Value, key: &str) -> Option<&'a str> {
    obj.get(key)
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty() && *s != "null")
}

fn parse_page_urls(bean: &Value) -> Vec<String> {
    if let Some(pages) = bean.get("meta_pages").and_then(Value::as_array) {
        let urls: Vec<String> = pages
            .iter()
            .filter_map(|p| {
                let imgs = p.get("image_urls")?;
                opt_str(imgs, "medium")
                    .or_else(|| opt_str(imgs, "large"))
                    .or_else(|| opt_str(imgs, "original"))
                    .map(ToOwned::to_owned)
            })
            .collect();
        if !urls.is_empty() {
            return urls;
        }
    }
    if let Some(single) = bean
        .get("meta_single_page")
        .and_then(|m| opt_str(m, "original_image_url"))
    {
        return vec![single.to_string()];
    }
    Vec::new()
}

fn parse_tags(bean: &Value) -> (Vec<String>, Vec<Value>) {
    let mut names = Vec::new();
    let mut details = Vec::new();
    if let Some(arr) = bean.get("tags").and_then(Value::as_array) {
        for item in arr {
            if let Some(name) = opt_str(item, "name") {
                let translated = opt_str(item, "translated_name");
                names.push(name.to_string());
                details.push(json!({
                    "name": name,
                    "translatedName": translated,
                }));
            }
        }
    }
    (names, details)
}

pub(crate) fn parse_illust_bean(
    bean: &Value,
    target_id: u64,
    bookmark_count: Option<u64>,
    view_count: Option<u64>,
    meta: Option<&Value>,
) -> Value {
    let imgs = bean.get("image_urls");
    let preview = imgs
        .and_then(|i| opt_str(i, "medium").or_else(|| opt_str(i, "square_medium")))
        .or_else(|| meta.and_then(|m| opt_str(m, "thumb_url")))
        .unwrap_or_default();
    let user = bean.get("user");
    let author_id = user
        .and_then(|u| u.get("id").and_then(Value::as_u64))
        .or_else(|| meta.and_then(|m| m.get("user_id").and_then(Value::as_u64)))
        .unwrap_or(0);
    let author_name = user
        .and_then(|u| opt_str(u, "name"))
        .or_else(|| meta.and_then(|m| opt_str(m, "user_name")))
        .unwrap_or_default();
    let author_avatar = user
        .and_then(|u| u.get("profile_image_urls"))
        .and_then(|p| opt_str(p, "medium"))
        .unwrap_or_default();
    let title = opt_str(bean, "title")
        .or_else(|| meta.and_then(|m| opt_str(m, "title")))
        .unwrap_or_default();
    let x_restrict = bean
        .get("x_restrict")
        .and_then(Value::as_i64)
        .or_else(|| meta.and_then(|m| m.get("x_restrict").and_then(Value::as_i64)))
        .unwrap_or(0);
    let ai_type = bean.get("illust_ai_type").and_then(Value::as_i64).unwrap_or(0);
    let (tags, tag_details) = parse_tags(bean);
    let width = bean.get("width").and_then(Value::as_u64).unwrap_or(1200);
    let height = bean.get("height").and_then(Value::as_u64).unwrap_or(1200);
    let page_count = bean.get("page_count").and_then(Value::as_u64).unwrap_or(1);
    let work_type = opt_str(bean, "type").unwrap_or("illust");
    let page_urls = parse_page_urls(bean);
    let series = bean.get("series");
    let series_id = series.and_then(|s| s.get("id").and_then(Value::as_u64));
    let series_title = series.and_then(|s| opt_str(s, "title"));
    let total_bookmarks = bookmark_count
        .or_else(|| bean.get("total_bookmarks").and_then(Value::as_u64))
        .unwrap_or(0);
    let total_views = view_count
        .or_else(|| bean.get("total_view").and_then(Value::as_u64))
        .unwrap_or(0);
    let create_date = opt_str(bean, "create_date").unwrap_or_default();

    json!({
        "id": target_id,
        "title": title,
        "authorId": author_id,
        "authorName": author_name,
        "authorAvatarUrl": author_avatar,
        "width": width,
        "height": height,
        "pageCount": page_count,
        "totalBookmarks": total_bookmarks,
        "totalViews": total_views,
        "isBookmarked": false,
        "isAi": ai_type == 2,
        "isR18": x_restrict > 0,
        "tags": tags,
        "tagDetails": tag_details,
        "previewUrl": preview,
        "pageUrls": page_urls,
        "seriesId": series_id,
        "seriesTitle": series_title,
        "type": work_type,
        "createDate": create_date,
    })
}

pub(crate) fn parse_trending_works(arr: Option<&Vec<Value>>) -> Vec<Value> {
    let Some(items) = arr else {
        return Vec::new();
    };
    let mut out = Vec::with_capacity(items.len());
    for obj in items {
        let bean = obj.get("bean").filter(|v| v.is_object());
        let meta = obj.get("meta").filter(|v| v.is_object());
        let Some(target_id) = obj
            .get("target_id")
            .and_then(Value::as_u64)
            .or_else(|| bean.and_then(|b| b.get("id").and_then(Value::as_u64)))
        else {
            continue;
        };
        let bookmark_count = obj.get("bookmark_count").and_then(Value::as_u64);
        let view_count = obj.get("view_count").and_then(Value::as_u64);
        if let Some(b) = bean {
            out.push(parse_illust_bean(b, target_id, bookmark_count, view_count, meta));
        } else if let Some(m) = meta {
            let x_restrict = m.get("x_restrict").and_then(Value::as_i64).unwrap_or(0);
            let mut page_urls = Vec::new();
            if let Some(u) = opt_str(m, "original_url") {
                page_urls.push(u.to_string());
            }
            if let Some(u) = opt_str(m, "original_image_url")
                && !page_urls.iter().any(|p| p == u)
            {
                page_urls.push(u.to_string());
            }
            out.push(json!({
                "id": target_id,
                "title": opt_str(m, "title").unwrap_or_default(),
                "authorId": m.get("user_id").and_then(Value::as_u64).unwrap_or(0),
                "authorName": opt_str(m, "user_name").unwrap_or_default(),
                "authorAvatarUrl": "",
                "width": 1200,
                "height": 1200,
                "pageCount": 1,
                "totalBookmarks": bookmark_count.unwrap_or(0),
                "totalViews": view_count.unwrap_or(0),
                "isBookmarked": false,
                "isAi": false,
                "isR18": x_restrict > 0,
                "tags": [],
                "tagDetails": [],
                "previewUrl": opt_str(m, "thumb_url").unwrap_or_default(),
                "pageUrls": page_urls,
                "type": "illust",
                "createDate": "",
            }));
        }
    }
    out
}

pub(crate) fn parse_trending_novels(arr: Option<&Vec<Value>>) -> Vec<Value> {
    let Some(items) = arr else {
        return Vec::new();
    };
    let mut out = Vec::with_capacity(items.len());
    for obj in items {
        let Some(bean) = obj.get("bean").filter(|v| v.is_object()) else {
            continue;
        };
        let Some(target_id) = obj
            .get("target_id")
            .and_then(Value::as_u64)
            .or_else(|| bean.get("id").and_then(Value::as_u64))
        else {
            continue;
        };
        let imgs = bean.get("image_urls");
        let cover_url = imgs
            .and_then(|i| {
                opt_str(i, "medium")
                    .or_else(|| opt_str(i, "square_medium"))
                    .or_else(|| opt_str(i, "large"))
            })
            .unwrap_or_default();
        let user = bean.get("user");
        let author_id = user.and_then(|u| u.get("id").and_then(Value::as_u64)).unwrap_or(0);
        let author_name = user.and_then(|u| opt_str(u, "name")).unwrap_or_default();
        let author_avatar = user
            .and_then(|u| u.get("profile_image_urls"))
            .and_then(|p| opt_str(p, "medium"))
            .unwrap_or_default();
        let series = bean.get("series");
        let series_id = series.and_then(|s| s.get("id").and_then(Value::as_u64));
        let series_title = series.and_then(|s| opt_str(s, "title"));
        let (tags, tag_details) = parse_tags(bean);
        let total_bookmarks = obj
            .get("bookmark_count")
            .and_then(Value::as_u64)
            .or_else(|| bean.get("total_bookmarks").and_then(Value::as_u64))
            .unwrap_or(0);
        out.push(json!({
            "id": target_id,
            "title": opt_str(bean, "title").unwrap_or_default(),
            "authorId": author_id,
            "authorName": author_name,
            "authorAvatarUrl": author_avatar,
            "textLength": bean.get("text_length").and_then(Value::as_u64).unwrap_or(0),
            "totalBookmarks": total_bookmarks,
            "isBookmarked": false,
            "seriesId": series_id,
            "seriesTitle": series_title,
            "tags": tags,
            "tagDetails": tag_details,
            "coverUrl": cover_url,
            "caption": opt_str(bean, "caption").unwrap_or_default(),
            "type": "novel",
        }));
    }
    out
}

pub(crate) fn parse_artist_rankings_response(root: &Value) -> Value {
    let mut items = Vec::new();
    if let Some(arr) = root.get("user_previews").and_then(Value::as_array) {
        for preview in arr {
            let Some(user) = preview.get("user").filter(|v| v.is_object()) else {
                continue;
            };
            let uid = user
                .get("id")
                .and_then(Value::as_u64)
                .or_else(|| preview.get("user_id").and_then(Value::as_u64))
                .unwrap_or(0);
            if uid == 0 {
                continue;
            }
            let avatar_url = user
                .get("profile_image_urls")
                .and_then(|p| opt_str(p, "medium"))
                .unwrap_or_default();
            let previews: Vec<Value> = preview
                .get("illusts")
                .and_then(Value::as_array)
                .map(|illusts| {
                    illusts
                        .iter()
                        .filter_map(|bean| {
                            let id = bean.get("id").and_then(Value::as_u64)?;
                            Some(parse_illust_bean(bean, id, None, None, None))
                        })
                        .collect()
                })
                .unwrap_or_default();
            items.push(json!({
                "user": {
                    "id": uid,
                    "name": opt_str(user, "name").unwrap_or_default(),
                    "account": opt_str(user, "account").unwrap_or_default(),
                    "avatarUrl": avatar_url,
                    "isFollowed": false,
                },
                "previews": previews,
                "totalBookmarks": preview.get("total_bookmarks").and_then(Value::as_u64).unwrap_or(0),
                "workCount": preview.get("work_count").and_then(Value::as_u64).unwrap_or(0),
                "followCount": 0,
            }));
        }
    }
    json!({
        "items": items,
        "nextCursor": opt_str(root, "next_url"),
    })
}

pub(crate) fn parse_trending_artists_response(root: &Value) -> Value {
    let mut items = Vec::new();
    if let Some(arr) = root.get("items").and_then(Value::as_array) {
        for obj in arr {
            let uid = obj.get("target_id").and_then(Value::as_u64).unwrap_or(0);
            if uid == 0 {
                continue;
            }
            let Some(meta) = obj.get("meta").filter(|v| v.is_object()) else {
                continue;
            };
            let name = opt_str(meta, "name").unwrap_or_default();
            let account = opt_str(meta, "account").unwrap_or_default();
            if name.is_empty() && account.is_empty() {
                continue;
            }
            let avatar_url = opt_str(meta, "avatar_url").unwrap_or_default();
            let follow_count = obj.get("follow_count").and_then(Value::as_u64).unwrap_or(0);
            items.push(json!({
                "user": {
                    "id": uid,
                    "name": if name.is_empty() { account } else { name },
                    "account": account,
                    "avatarUrl": avatar_url,
                    "isFollowed": false,
                },
                "previews": [],
                "totalBookmarks": 0,
                "workCount": 0,
                "followCount": follow_count,
            }));
        }
    }
    json!({
        "items": items,
        "nextCursor": opt_str(root, "next_url"),
    })
}

pub(crate) fn parse_series_rankings_response(root: &Value, default_type: &str) -> Value {
    let offset = root.get("offset").and_then(Value::as_u64).unwrap_or(0);
    let complete = root.get("complete").and_then(Value::as_bool).unwrap_or(true);
    let resolved_type = opt_str(root, "type").unwrap_or(default_type);
    let mut items = Vec::new();
    if let Some(arr) = root.get("items").and_then(Value::as_array) {
        for (index, obj) in arr.iter().enumerate() {
            let series_id = obj.get("series_id").and_then(Value::as_u64).unwrap_or(0);
            if series_id == 0 {
                continue;
            }
            let user = obj.get("user").filter(|v| v.is_object());
            let user_name = user
                .and_then(|u| opt_str(u, "name").or_else(|| opt_str(u, "account")))
                .unwrap_or_default();
            let user_avatar = user
                .and_then(|u| u.get("profile_image_urls"))
                .and_then(|p| opt_str(p, "medium"))
                .unwrap_or_default();
            let cover_imgs = obj.get("cover_bean").and_then(|c| c.get("image_urls"));
            let cover_url = cover_imgs
                .and_then(|i| {
                    opt_str(i, "square_medium")
                        .or_else(|| opt_str(i, "medium"))
                        .or_else(|| opt_str(i, "large"))
                })
                .unwrap_or_default();
            items.push(json!({
                "type": resolved_type,
                "seriesId": series_id,
                "title": opt_str(obj, "title").unwrap_or_default(),
                "workCount": obj.get("work_count").and_then(Value::as_u64).unwrap_or(0),
                "totalBookmarks": obj.get("total_bookmarks").and_then(Value::as_u64).unwrap_or(0),
                "userId": user.and_then(|u| u.get("id").and_then(Value::as_u64)).unwrap_or(0),
                "userName": user_name,
                "userAvatarUrl": user_avatar,
                "coverUrl": cover_url,
                "rank": offset + (index as u64) + 1,
            }));
        }
    }
    json!({
        "items": items,
        "nextCursor": opt_str(root, "next_url"),
        "complete": complete,
    })
}

impl VendorPixivService {
    pub(crate) async fn dispatch_shaft_discover(
        &self,
        op: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let base_url = params
            .get("baseUrl")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or(DEFAULT_SHAFT_DISCOVER_BASE_URL);
        let force = params
            .get("forceRefresh")
            .and_then(Value::as_bool)
            .unwrap_or(false)
            || base_url != DEFAULT_SHAFT_DISCOVER_BASE_URL;
        let limit = params
            .get("limit")
            .and_then(Value::as_u64)
            .map(|v| v.clamp(1, 100) as u32)
            .unwrap_or(30);
        let cursor = params
            .get("cursor")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty());

        match op {
            "discover" => {
                let url = resolve_url("api/v1/discover", base_url);
                let (data, _) = self
                    .cache
                    .get_or_fetch(&format!("shaft:discover:{url}"), SHAFT_RANK_TTL, force, || async {
                        match fetch_json(&url).await {
                            Ok(root) => {
                                let site = parse_trending_works(
                                    root.pointer("/site/items").and_then(Value::as_array),
                                );
                                let recent = parse_trending_works(
                                    root.pointer("/recent/items").and_then(Value::as_array),
                                );
                                Ok(json!({ "site": site, "recent": recent }))
                            }
                            Err(err) => Ok(json!({ "site": [], "recent": [], "error": err })),
                        }
                    })
                    .await?;
                Ok(envelope(data))
            }
            "artists" => {
                let sort = params
                    .get("sort")
                    .and_then(Value::as_str)
                    .filter(|s| *s == "avg" || *s == "total")
                    .unwrap_or("total");
                let path = cursor.map(ToOwned::to_owned).unwrap_or_else(|| {
                    format!(
                        "api/v1/discover/artists?{}",
                        build_query(&[("sort", sort.to_string()), ("limit", limit.to_string())])
                    )
                });
                let url = resolve_url(&path, base_url);
                let (data, _) = self
                    .cache
                    .get_or_fetch(&format!("shaft:artists:{url}"), SHAFT_RANK_TTL, force, || async {
                        match fetch_json(&url).await {
                            Ok(root) => Ok(parse_artist_rankings_response(&root)),
                            Err(err) => Ok(json!({ "items": [], "nextCursor": null, "error": err })),
                        }
                    })
                    .await?;
                self.prefetch_shaft_artist_previews(&data);
                Ok(envelope(data))
            }
            "trending_artists" => {
                let window = params
                    .get("window")
                    .and_then(Value::as_str)
                    .filter(|s| matches!(*s, "day" | "week" | "month"))
                    .unwrap_or("week");
                let path = cursor.map(ToOwned::to_owned).unwrap_or_else(|| {
                    format!(
                        "api/v1/trending/users?{}",
                        build_query(&[
                            ("window", window.to_string()),
                            ("limit", limit.to_string()),
                        ])
                    )
                });
                let url = resolve_url(&path, base_url);
                let (data, _) = self
                    .cache
                    .get_or_fetch(
                        &format!("shaft:trending_artists:{url}"),
                        SHAFT_RANK_TTL,
                        force,
                        || async {
                            match fetch_json(&url).await {
                                Ok(root) => Ok(parse_trending_artists_response(&root)),
                                Err(err) => {
                                    Ok(json!({ "items": [], "nextCursor": null, "error": err }))
                                }
                            }
                        },
                    )
                    .await?;
                self.prefetch_shaft_artist_previews(&data);
                Ok(envelope(data))
            }
            "series" => {
                let work_type = params
                    .get("type")
                    .and_then(Value::as_str)
                    .filter(|s| matches!(*s, "manga" | "novel"))
                    .unwrap_or("manga");
                let path = cursor.map(ToOwned::to_owned).unwrap_or_else(|| {
                    format!(
                        "api/v1/discover/series?{}",
                        build_query(&[
                            ("type", work_type.to_string()),
                            ("limit", limit.to_string()),
                        ])
                    )
                });
                let url = resolve_url(&path, base_url);
                let (data, _) = self
                    .cache
                    .get_or_fetch(&format!("shaft:series:{url}"), SHAFT_RANK_TTL, force, || async {
                        match fetch_json(&url).await {
                            Ok(root) => Ok(parse_series_rankings_response(&root, work_type)),
                            Err(err) => Ok(json!({
                                "items": [],
                                "nextCursor": null,
                                "complete": true,
                                "error": err,
                            })),
                        }
                    })
                    .await?;
                Ok(envelope(data))
            }
            "works" => {
                let channel = params
                    .get("channel")
                    .and_then(Value::as_str)
                    .unwrap_or("bookmark_rank");
                let work_type = params
                    .get("workType")
                    .or_else(|| params.get("type"))
                    .and_then(Value::as_str)
                    .filter(|s| matches!(*s, "illust" | "manga" | "novel"))
                    .unwrap_or(if channel == "novel_length_rank" {
                        "novel"
                    } else {
                        "illust"
                    });
                let is_novel = work_type == "novel";
                let path = cursor.map(ToOwned::to_owned).unwrap_or_else(|| match channel {
                    "view_rank" => format!(
                        "api/v1/discover/most-viewed?{}",
                        build_query(&[
                            ("type", work_type.to_string()),
                            ("limit", limit.to_string()),
                        ])
                    ),
                    "wallpaper_rank" => {
                        let screen = params
                            .get("screen")
                            .and_then(Value::as_str)
                            .filter(|s| matches!(*s, "phone" | "desktop"))
                            .unwrap_or("phone");
                        format!(
                            "api/v1/discover/wallpapers?{}",
                            build_query(&[
                                ("screen", screen.to_string()),
                                ("limit", limit.to_string()),
                            ])
                        )
                    }
                    "bookmark_rank" => build_most_bookmarked_path(
                        work_type,
                        limit,
                        None,
                        None,
                        None,
                        None,
                        None,
                        params.get("query").and_then(Value::as_str),
                        None,
                    ),
                    "ai_rank" => build_most_bookmarked_path(
                        work_type,
                        limit,
                        Some("only"),
                        None,
                        None,
                        None,
                        None,
                        None,
                        None,
                    ),
                    "sfw_rank" => build_most_bookmarked_path(
                        work_type,
                        limit,
                        None,
                        None,
                        None,
                        None,
                        Some("sfw"),
                        None,
                        None,
                    ),
                    "ugoira_rank" => build_most_bookmarked_path(
                        "illust",
                        limit,
                        None,
                        None,
                        None,
                        Some(UGOIRA_TAG),
                        None,
                        None,
                        None,
                    ),
                    "novel_length_rank" => build_most_bookmarked_path(
                        "novel",
                        limit,
                        None,
                        None,
                        None,
                        None,
                        None,
                        None,
                        Some(
                            params
                                .get("length")
                                .and_then(Value::as_str)
                                .filter(|s| matches!(*s, "long" | "medium" | "short"))
                                .unwrap_or("long"),
                        ),
                    ),
                    "year_rank" => build_most_bookmarked_path(
                        work_type,
                        limit,
                        None,
                        params.get("year").and_then(Value::as_str),
                        None,
                        None,
                        None,
                        None,
                        None,
                    ),
                    "month_rank" => build_most_bookmarked_path(
                        work_type,
                        limit,
                        None,
                        None,
                        params.get("month").and_then(Value::as_str),
                        None,
                        None,
                        None,
                        None,
                    ),
                    "tag_rank" => build_most_bookmarked_path(
                        work_type,
                        limit,
                        None,
                        None,
                        None,
                        params.get("tag").and_then(Value::as_str),
                        None,
                        None,
                        None,
                    ),
                    "recent_hot" => build_recent_works_path(
                        work_type,
                        limit,
                        params.get("window").and_then(Value::as_str),
                    ),
                    "site_recommend" => build_trending_works_path(
                        work_type,
                        params
                            .get("window")
                            .and_then(Value::as_str)
                            .unwrap_or("month"),
                        limit,
                        "bookmark",
                    ),
                    _ => build_most_bookmarked_path(
                        work_type, limit, None, None, None, None, None, None, None,
                    ),
                });
                let url = resolve_url(&path, base_url);
                let (data, _) = self
                    .cache
                    .get_or_fetch(
                        &format!("shaft:works:{is_novel}:{url}"),
                        SHAFT_RANK_TTL,
                        force,
                        || async {
                            match fetch_json(&url).await {
                                Ok(root) => {
                                    let items = if is_novel {
                                        parse_trending_novels(
                                            root.get("items").and_then(Value::as_array),
                                        )
                                    } else {
                                        parse_trending_works(
                                            root.get("items").and_then(Value::as_array),
                                        )
                                    };
                                    Ok(json!({
                                        "items": items,
                                        "kind": if is_novel { "novel" } else { "illust" },
                                        "nextCursor": opt_str(&root, "next_url"),
                                        "complete": root.get("complete").and_then(Value::as_bool).unwrap_or(true),
                                    }))
                                }
                                Err(err) => Ok(json!({
                                    "items": [],
                                    "kind": if is_novel { "novel" } else { "illust" },
                                    "nextCursor": null,
                                    "complete": true,
                                    "error": err,
                                })),
                            }
                        },
                    )
                    .await?;
                if !is_novel {
                    self.spawn_item_thumbnail_prefetch(&data, Vec::new());
                }
                Ok(envelope(data))
            }
            "years" => {
                let work_type = params
                    .get("type")
                    .and_then(Value::as_str)
                    .unwrap_or("illust");
                let url = resolve_url(
                    &format!(
                        "api/v1/discover/years?{}",
                        build_query(&[("type", work_type.to_string())])
                    ),
                    base_url,
                );
                let (data, _) = self
                    .cache
                    .get_or_fetch(&format!("shaft:years:{url}"), SHAFT_RANK_TTL, force, || async {
                        match fetch_json(&url).await {
                            Ok(root) => {
                                let items: Vec<Value> = root
                                    .get("years")
                                    .and_then(Value::as_array)
                                    .map(|arr| {
                                        arr.iter()
                                            .filter_map(|el| {
                                                let year = opt_str(el, "year")?;
                                                let count =
                                                    el.get("count").and_then(Value::as_u64).unwrap_or(0);
                                                Some(json!({ "year": year, "count": count }))
                                            })
                                            .collect()
                                    })
                                    .unwrap_or_default();
                                Ok(json!({ "items": items }))
                            }
                            Err(err) => Ok(json!({ "items": [], "error": err })),
                        }
                    })
                    .await?;
                Ok(envelope(data))
            }
            "months" => {
                let work_type = params
                    .get("type")
                    .and_then(Value::as_str)
                    .unwrap_or("illust");
                let url = resolve_url(
                    &format!(
                        "api/v1/discover/months?{}",
                        build_query(&[("type", work_type.to_string())])
                    ),
                    base_url,
                );
                let (data, _) = self
                    .cache
                    .get_or_fetch(&format!("shaft:months:{url}"), SHAFT_RANK_TTL, force, || async {
                        match fetch_json(&url).await {
                            Ok(root) => {
                                let items: Vec<Value> = root
                                    .get("months")
                                    .and_then(Value::as_array)
                                    .map(|arr| {
                                        arr.iter()
                                            .filter_map(|el| {
                                                let month = opt_str(el, "month")?;
                                                let count =
                                                    el.get("count").and_then(Value::as_u64).unwrap_or(0);
                                                Some(json!({ "month": month, "count": count }))
                                            })
                                            .collect()
                                    })
                                    .unwrap_or_default();
                                Ok(json!({ "items": items }))
                            }
                            Err(err) => Ok(json!({ "items": [], "error": err })),
                        }
                    })
                    .await?;
                Ok(envelope(data))
            }
            "tags" => {
                let work_type = params
                    .get("type")
                    .and_then(Value::as_str)
                    .unwrap_or("illust");
                let tag_limit = params
                    .get("limit")
                    .and_then(Value::as_u64)
                    .map(|v| v.clamp(1, 200) as u32)
                    .unwrap_or(50);
                let mut pairs = vec![
                    ("type", work_type.to_string()),
                    ("limit", tag_limit.to_string()),
                ];
                if let Some(q) = params
                    .get("query")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                {
                    pairs.push(("q", q.to_string()));
                }
                let url = resolve_url(
                    &format!("api/v1/discover/tags?{}", build_query(&pairs)),
                    base_url,
                );
                let (data, _) = self
                    .cache
                    .get_or_fetch(&format!("shaft:tags:{url}"), SHAFT_RANK_TTL, force, || async {
                        match fetch_json(&url).await {
                            Ok(root) => {
                                let items: Vec<Value> = root
                                    .get("tags")
                                    .and_then(Value::as_array)
                                    .map(|arr| {
                                        arr.iter()
                                            .filter_map(|el| {
                                                let tag = opt_str(el, "tag")?;
                                                let translated = opt_str(el, "translated");
                                                let display_name = translated.unwrap_or(tag);
                                                let count =
                                                    el.get("count").and_then(Value::as_u64).unwrap_or(0);
                                                Some(json!({
                                                    "tag": tag,
                                                    "translated": translated,
                                                    "displayName": display_name,
                                                    "count": count,
                                                }))
                                            })
                                            .collect()
                                    })
                                    .unwrap_or_default();
                                Ok(json!({ "items": items }))
                            }
                            Err(err) => Ok(json!({ "items": [], "error": err })),
                        }
                    })
                    .await?;
                Ok(envelope(data))
            }
            _ => Err(PtiloError::InvalidArgument {
                message: format!("unknown shaft_discover operation: {op}"),
            }),
        }
    }

    fn prefetch_shaft_artist_previews(&self, data: &Value) {
        let mut urls = Vec::new();
        if let Some(items) = data.get("items").and_then(Value::as_array) {
            for item in items.iter().take(6) {
                if let Some(av) = item.pointer("/user/avatarUrl").and_then(Value::as_str)
                    && !av.is_empty()
                {
                    urls.push(av.to_string());
                }
                if let Some(previews) = item.get("previews").and_then(Value::as_array) {
                    for p in previews.iter().take(3) {
                        if let Some(u) = p.get("previewUrl").and_then(Value::as_str)
                            && !u.is_empty()
                        {
                            urls.push(u.to_string());
                        }
                    }
                }
            }
        }
        if !urls.is_empty() {
            self.spawn_item_thumbnail_prefetch(&json!({}), urls);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use http_body_util::Full;
    use hyper::body::Bytes;
    use hyper::server::conn::http1;
    use hyper::service::service_fn;
    use hyper::{Request, Response};
    use hyper_util::rt::TokioIo;
    use std::convert::Infallible;
    use tokio::net::TcpListener;

    async fn spawn_mock_shaft_server() -> String {
        let listener = TcpListener::bind("127.0.0.1:0").await.expect("bind");
        let addr = listener.local_addr().expect("addr");
        tokio::spawn(async move {
            loop {
                let Ok((stream, _)) = listener.accept().await else {
                    break;
                };
                tokio::spawn(async move {
                    let io = TokioIo::new(stream);
                    let _ = http1::Builder::new()
                        .serve_connection(
                            io,
                            service_fn(|req: Request<hyper::body::Incoming>| async move {
                                let path = req.uri().path();
                                let body = match path {
                                    "/api/v1/discover/artists" => json!({
                                        "user_previews": [{
                                            "user": {
                                                "id": 42,
                                                "name": "PtiloArtist",
                                                "account": "ptilo_art",
                                                "profile_image_urls": { "medium": "https://img.example/a.jpg" }
                                            },
                                            "illusts": [{
                                                "id": 9001,
                                                "title": "Cloud Owl",
                                                "type": "illust",
                                                "width": 1200,
                                                "height": 1600,
                                                "page_count": 1,
                                                "total_bookmarks": 3200,
                                                "total_view": 15000,
                                                "x_restrict": 0,
                                                "illust_ai_type": 1,
                                                "user": { "id": 42, "name": "PtiloArtist" },
                                                "image_urls": { "medium": "https://img.example/9001.jpg" },
                                                "tags": [{ "name": "arknights", "translated_name": "明日方舟" }]
                                            }],
                                            "total_bookmarks": 88000,
                                            "work_count": 120
                                        }],
                                        "next_url": "/api/v1/discover/artists?sort=total&offset=30"
                                    }),
                                    "/api/v1/trending/users" => json!({
                                        "items": [{
                                            "target_id": 77,
                                            "follow_count": 512,
                                            "meta": {
                                                "name": "RisingStar",
                                                "account": "rising_star",
                                                "avatar_url": "https://img.example/77.jpg"
                                            }
                                        }],
                                        "next_url": null
                                    }),
                                    "/api/v1/discover/series" => json!({
                                        "type": "manga",
                                        "offset": 0,
                                        "complete": true,
                                        "items": [{
                                            "series_id": 500,
                                            "title": "Rhodes Chronicles",
                                            "work_count": 12,
                                            "total_bookmarks": 45000,
                                            "user": {
                                                "id": 42,
                                                "name": "PtiloArtist",
                                                "profile_image_urls": { "medium": "https://img.example/a.jpg" }
                                            },
                                            "cover_bean": {
                                                "image_urls": { "square_medium": "https://img.example/s500.jpg" }
                                            }
                                        }]
                                    }),
                                    "/api/v1/discover/most-bookmarked" => json!({
                                        "complete": false,
                                        "items": [{
                                            "target_id": 10001,
                                            "bookmark_count": 9999,
                                            "view_count": 50000,
                                            "bean": {
                                                "id": 10001,
                                                "title": "Starry Night",
                                                "type": "illust",
                                                "width": 1920,
                                                "height": 1080,
                                                "page_count": 1,
                                                "user": { "id": 42, "name": "PtiloArtist" },
                                                "image_urls": { "medium": "https://img.example/10001.jpg" },
                                                "tags": []
                                            }
                                        }],
                                        "next_url": "/api/v1/discover/most-bookmarked?offset=30"
                                    }),
                                    "/api/v1/discover/years" => json!({
                                        "years": [{ "year": "2026", "count": 4200 }]
                                    }),
                                    "/api/v1/discover/months" => json!({
                                        "months": [{ "month": "2026-12", "count": 980 }]
                                    }),
                                    "/api/v1/discover/tags" => json!({
                                        "tags": [{ "tag": "アークナイツ", "translated": "明日方舟", "count": 12000 }]
                                    }),
                                    _ => json!({}),
                                };
                                Ok::<_, Infallible>(
                                    Response::builder()
                                        .header("content-type", "application/json")
                                        .body(Full::new(Bytes::from(body.to_string())))
                                        .unwrap(),
                                )
                            }),
                        )
                        .await;
                });
            }
        });
        format!("http://{addr}")
    }

    #[test]
    fn builds_most_bookmarked_and_recent_paths() {
        let p = build_most_bookmarked_path(
            "novel",
            30,
            None,
            Some("2026"),
            None,
            None,
            None,
            Some("白面鸮"),
            Some("long"),
        );
        assert!(p.starts_with("api/v1/discover/most-bookmarked?"));
        assert!(p.contains("type=novel"));
        assert!(p.contains("year=2026"));
        assert!(p.contains("length=long"));
        assert!(p.contains("q="));

        let recent = build_recent_works_path("illust", 30, Some("week"));
        assert_eq!(recent, "api/v1/recent/works?type=illust&limit=30&window=week");
    }

    #[test]
    fn parses_artist_trending_series_and_work_payloads_offline() {
        let artists = parse_artist_rankings_response(&json!({
            "user_previews": [{
                "user": {
                    "id": 42,
                    "name": "PtiloArtist",
                    "account": "ptilo_art",
                    "profile_image_urls": { "medium": "https://img.example/a.jpg" }
                },
                "illusts": [{
                    "id": 9001,
                    "title": "Cloud Owl",
                    "type": "illust",
                    "width": 1200,
                    "height": 1600,
                    "page_count": 1,
                    "total_bookmarks": 3200,
                    "user": { "id": 42, "name": "PtiloArtist" },
                    "image_urls": { "medium": "https://img.example/9001.jpg" }
                }],
                "total_bookmarks": 88000,
                "work_count": 120
            }],
            "next_url": "/api/v1/discover/artists?sort=total&offset=30"
        }));
        assert_eq!(artists["items"][0]["user"]["id"], 42);
        assert_eq!(artists["items"][0]["totalBookmarks"], 88000);
        assert_eq!(artists["items"][0]["previews"][0]["id"], 9001);
        assert_eq!(
            artists["nextCursor"],
            "/api/v1/discover/artists?sort=total&offset=30"
        );

        let trending = parse_trending_artists_response(&json!({
            "items": [{
                "target_id": 77,
                "follow_count": 512,
                "meta": {
                    "name": "RisingStar",
                    "account": "rising_star",
                    "avatar_url": "https://img.example/77.jpg"
                }
            }]
        }));
        assert_eq!(trending["items"][0]["user"]["name"], "RisingStar");
        assert_eq!(trending["items"][0]["followCount"], 512);

        let series = parse_series_rankings_response(
            &json!({
                "type": "manga",
                "offset": 0,
                "complete": true,
                "items": [{
                    "series_id": 500,
                    "title": "Rhodes Chronicles",
                    "work_count": 12,
                    "total_bookmarks": 45000,
                    "user": {
                        "id": 42,
                        "name": "PtiloArtist",
                        "profile_image_urls": { "medium": "https://img.example/a.jpg" }
                    },
                    "cover_bean": {
                        "image_urls": { "square_medium": "https://img.example/s500.jpg" }
                    }
                }]
            }),
            "manga",
        );
        assert_eq!(series["items"][0]["seriesId"], 500);
        assert_eq!(series["items"][0]["rank"], 1);
        assert_eq!(series["items"][0]["coverUrl"], "https://img.example/s500.jpg");

        let works = parse_trending_works(
            json!([{
                "target_id": 10001,
                "bookmark_count": 9999,
                "view_count": 50000,
                "bean": {
                    "id": 10001,
                    "title": "Starry Night",
                    "type": "illust",
                    "width": 1920,
                    "height": 1080,
                    "page_count": 1,
                    "user": { "id": 42, "name": "PtiloArtist" },
                    "image_urls": { "medium": "https://img.example/10001.jpg" }
                }
            }])
            .as_array(),
        );
        assert_eq!(works.len(), 1);
        assert_eq!(works[0]["id"], 10001);
        assert_eq!(works[0]["totalBookmarks"], 9999);
    }

    #[tokio::test]
    async fn dispatches_all_shaft_discover_endpoints_in_pure_rust() {
        let base = spawn_mock_shaft_server().await;
        let svc = VendorPixivService::with_db_path(std::path::Path::new(":memory:"))
            .expect("mem db");

        let artists = svc
            .dispatch_json(
                "shaft_discover.artists",
                &json!({ "sort": "total", "baseUrl": base }),
            )
            .await
            .expect("artists");
        assert_eq!(artists["ok"], true);
        assert_eq!(artists["data"]["items"][0]["user"]["id"], 42);
        assert_eq!(artists["data"]["items"][0]["totalBookmarks"], 88000);
        assert_eq!(artists["data"]["items"][0]["previews"][0]["id"], 9001);
        assert_eq!(
            artists["data"]["nextCursor"],
            "/api/v1/discover/artists?sort=total&offset=30"
        );

        let trending = svc
            .dispatch_json(
                "shaft_discover.trending_artists",
                &json!({ "window": "week", "baseUrl": base }),
            )
            .await
            .expect("trending");
        assert_eq!(trending["data"]["items"][0]["user"]["name"], "RisingStar");
        assert_eq!(trending["data"]["items"][0]["followCount"], 512);

        let series = svc
            .dispatch_json(
                "shaft_discover.series",
                &json!({ "type": "manga", "baseUrl": base }),
            )
            .await
            .expect("series");
        assert_eq!(series["data"]["items"][0]["seriesId"], 500);
        assert_eq!(series["data"]["items"][0]["rank"], 1);

        let works = svc
            .dispatch_json(
                "shaft_discover.works",
                &json!({ "channel": "bookmark_rank", "workType": "illust", "baseUrl": base }),
            )
            .await
            .expect("works");
        assert_eq!(works["data"]["items"][0]["id"], 10001);
        assert_eq!(works["data"]["complete"], false);

        let years = svc
            .dispatch_json("shaft_discover.years", &json!({ "baseUrl": base }))
            .await
            .expect("years");
        assert_eq!(years["data"]["items"][0]["year"], "2026");

        let months = svc
            .dispatch_json("shaft_discover.months", &json!({ "baseUrl": base }))
            .await
            .expect("months");
        assert_eq!(months["data"]["items"][0]["month"], "2026-12");

        let tags = svc
            .dispatch_json("shaft_discover.tags", &json!({ "baseUrl": base }))
            .await
            .expect("tags");
        assert_eq!(tags["data"]["items"][0]["displayName"], "明日方舟");
    }
}
