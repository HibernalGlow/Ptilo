//! 统一的「集合内筛选」core：与搜索筛选完全统一，所有局部集合（搜索结果二次筛选、
//! 画师作品、本地热度榜、Pixiv 榜单、收藏/镜像/留存/稍后再看、关注动态、推荐流、
//! 推荐历史批次等）共享全部搜索筛选能力，不再维护残缺子集。

use std::collections::HashSet;

use chrono::{Duration, NaiveDate, Utc};
use ptilo_domain::filter::{accepts_date_range, has_ai_tag};
use ptilo_domain::models::{RatioPattern, ResolutionBucket};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use crate::artist_tools::extract_artist_tag_summary;
use crate::workspace_and_query::{QueryExpr, evaluate_query_expr, parse_query_expression};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CollectionFilterFeatures {
    #[serde(default = "t")]
    pub tag: bool,
    #[serde(default = "t")]
    pub keyword: bool,
    #[serde(default = "t")]
    pub expression: bool,
    #[serde(default = "t")]
    pub min_bookmarks: bool,
    #[serde(default = "t")]
    pub max_bookmarks: bool,
    #[serde(default = "t")]
    pub users_threshold: bool,
    #[serde(default = "t")]
    pub time_range: bool,
    #[serde(default = "t")]
    pub ratio: bool,
    #[serde(default = "t")]
    pub resolution: bool,
    #[serde(default = "t")]
    pub r18: bool,
    #[serde(default = "t")]
    pub ai: bool,
    #[serde(default = "t")]
    pub media_type: bool,
    #[serde(default = "t")]
    pub hide_bookmarked: bool,
    #[serde(default = "t")]
    pub mutes: bool,
    #[serde(default = "t")]
    pub sort: bool,
    #[serde(default = "t")]
    pub facets: bool,
}

fn t() -> bool {
    true
}

impl Default for CollectionFilterFeatures {
    fn default() -> Self {
        serde_json::from_value(json!({})).expect("defaults")
    }
}

impl CollectionFilterFeatures {
    /// 所有场景默认启用完整搜索筛选能力；调用方仍可通过 `features` 显式关闭特定项。
    pub fn for_scope(_scope: &str) -> Self {
        Self::default()
    }
}

fn lower_str(params: &Value, key: &str) -> Option<String> {
    params
        .get(key)
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_lowercase)
}

fn opt_u64(params: &Value, key: &str) -> Option<u64> {
    let v = params.get(key)?;
    if let Some(n) = v.as_u64() {
        return (n > 0).then_some(n);
    }
    if let Some(s) = v.as_str() {
        let trimmed = s.trim();
        if trimmed.is_empty() || trimmed.eq_ignore_ascii_case("none") {
            return None;
        }
        return trimmed.parse::<u64>().ok().filter(|&n| n > 0);
    }
    None
}

/// 统一提取标签名（兼容字符串数组、`{name,translatedName}` 对象与 `tagDetails`）。
pub fn item_tag_names(item: &Value) -> Vec<String> {
    let mut out = Vec::new();
    for key in ["tags", "tagDetails"] {
        if let Some(arr) = item.get(key).and_then(Value::as_array) {
            for t in arr {
                if let Some(s) = t.as_str() {
                    out.push(s.trim().to_lowercase());
                } else {
                    for k in ["name", "translatedName"] {
                        if let Some(s) = t.get(k).and_then(Value::as_str) {
                            out.push(s.trim().to_lowercase());
                        }
                    }
                }
            }
        }
    }
    out.retain(|s| !s.is_empty());
    out
}

fn bookmarks(item: &Value) -> u64 {
    item.get("totalBookmarks")
        .or_else(|| item.get("bookmarkCount"))
        .or_else(|| item.get("bookmarks"))
        .and_then(Value::as_u64)
        .unwrap_or(0)
}

fn views(item: &Value) -> u64 {
    item.get("totalViews")
        .or_else(|| item.get("views"))
        .and_then(Value::as_u64)
        .unwrap_or(0)
}

fn page_count(item: &Value) -> u64 {
    item.get("pageCount").and_then(Value::as_u64).unwrap_or(1)
}

fn dimensions(item: &Value) -> (i32, i32) {
    let w = item.get("width").and_then(Value::as_i64).unwrap_or(0) as i32;
    let h = item.get("height").and_then(Value::as_i64).unwrap_or(0) as i32;
    (w, h)
}

fn is_r18(item: &Value) -> bool {
    item.get("isR18").and_then(Value::as_bool).unwrap_or(false)
        || item.get("xRestrict").and_then(Value::as_u64).unwrap_or(0) > 0
}

fn is_ai(item: &Value, tags: &[String], ai_tag_assist: bool) -> bool {
    let flag = item
        .get("isAiGenerated")
        .or_else(|| item.get("isAi"))
        .and_then(Value::as_bool)
        .unwrap_or(false)
        || item.get("aiType").and_then(Value::as_u64).unwrap_or(0) == 2;
    flag || (ai_tag_assist && has_ai_tag(tags))
}

fn is_bookmarked(item: &Value) -> bool {
    item.get("isBookmarked")
        .and_then(Value::as_bool)
        .unwrap_or(false)
}

fn item_work_id(item: &Value) -> Option<i64> {
    let v = item.get("numericId").or_else(|| item.get("id"))?;
    if let Some(n) = v.as_i64() {
        return (n > 0).then_some(n);
    }
    let s = v.as_str()?.trim();
    let stripped = s.strip_prefix("novel:").unwrap_or(s);
    stripped.parse::<i64>().ok().filter(|&n| n > 0)
}

fn item_author_id(item: &Value) -> Option<i64> {
    let v = item
        .get("numericArtistId")
        .or_else(|| item.get("authorId"))
        .or_else(|| item.get("artistId"))?;
    if let Some(n) = v.as_i64() {
        return (n > 0).then_some(n);
    }
    let s = v.as_str()?.trim();
    let stripped = s.strip_prefix("artist:").unwrap_or(s);
    stripped.parse::<i64>().ok().filter(|&n| n > 0)
}

fn text_fields(item: &Value) -> Vec<String> {
    ["title", "translatedTitle", "authorName", "artistName"]
        .iter()
        .filter_map(|k| item.get(*k).and_then(Value::as_str))
        .map(str::to_lowercase)
        .collect()
}

fn parse_ratio_pattern(raw: Option<&str>) -> Option<RatioPattern> {
    match raw? {
        "landscape" | "wide" => Some(RatioPattern::Landscape),
        "portrait" | "tall" => Some(RatioPattern::Portrait),
        "square" => Some(RatioPattern::Square),
        _ => None,
    }
}

fn parse_resolution_bucket(raw: Option<&str>) -> Option<ResolutionBucket> {
    match raw? {
        "gt3000" | "above3000" => Some(ResolutionBucket::Above3000),
        "1k_3k" | "between1000and2999" => Some(ResolutionBucket::Between1000And2999),
        "le999" | "below1000" => Some(ResolutionBucket::Below1000),
        _ => None,
    }
}

fn resolve_date_window(params: &Value) -> (Option<String>, Option<String>) {
    let explicit_start = lower_str(params, "startDate");
    let explicit_end = lower_str(params, "endDate");
    if explicit_start.is_some() || explicit_end.is_some() {
        return (explicit_start, explicit_end);
    }
    let range = match lower_str(params, "timeRange") {
        Some(r) if r != "all" && r != "custom" => r,
        _ => return (None, None),
    };
    let days: i64 = match range.as_str() {
        "24h" => 1,
        "7d" => 7,
        "1m" => 30,
        "6m" => 180,
        "1y" => 365,
        _ => return (None, None),
    };
    let today = params
        .get("nowDate")
        .and_then(Value::as_str)
        .and_then(|s| NaiveDate::parse_from_str(s.trim(), "%Y-%m-%d").ok())
        .unwrap_or_else(|| Utc::now().date_naive());
    let start = today - Duration::days(days);
    (
        Some(start.format("%Y-%m-%d").to_string()),
        Some(today.format("%Y-%m-%d").to_string()),
    )
}

fn accepts_media_type(filter: &str, item: &Value) -> bool {
    let ty = item
        .get("type")
        .or_else(|| item.get("mediaType"))
        .or_else(|| item.get("workType"))
        .and_then(Value::as_str)
        .unwrap_or("illust");
    match filter {
        "all" => true,
        "illust_ugoira" => ty.eq_ignore_ascii_case("illust") || ty.eq_ignore_ascii_case("ugoira"),
        other => ty.eq_ignore_ascii_case(other),
    }
}

/// 统一入口：`{ scope?, features?, items, tag?, keyword?, expression?|query?,
/// usersThreshold?, minBookmarks?, maxBookmarks?, timeRange?, startDate?, endDate?, nowDate?,
/// ratioPattern?, resolutionBucket?, r18Mode?, aiMode?, aiTagAssist?, mediaType?|workType?,
/// hideBookmarked?, applyMutes?, mutedTags?, mutedUserIds?, mutedWorkIds?, sort? }`。
pub fn filter_collection(params: &Value) -> Value {
    let scope = params
        .get("scope")
        .and_then(Value::as_str)
        .unwrap_or("generic");
    let mut features = CollectionFilterFeatures::for_scope(scope);
    if let Some(over) = params.get("features").and_then(Value::as_object) {
        let mut base = serde_json::to_value(&features).unwrap_or_default();
        for (k, v) in over {
            base[k] = v.clone();
        }
        features = serde_json::from_value(base).unwrap_or(features);
    }
    let items = params
        .get("items")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let tag = features.tag.then(|| lower_str(params, "tag")).flatten();
    let keyword = features
        .keyword
        .then(|| lower_str(params, "keyword"))
        .flatten();
    let expr: Option<QueryExpr> = if features.expression {
        params
            .get("expression")
            .filter(|v| !v.is_null())
            .cloned()
            .and_then(|v| serde_json::from_value(v).ok())
            .or_else(|| {
                params
                    .get("query")
                    .and_then(Value::as_str)
                    .and_then(parse_query_expression)
            })
    } else {
        None
    };
    let users_threshold = if features.users_threshold {
        opt_u64(params, "usersThreshold")
    } else {
        None
    };
    let users_tag = users_threshold.map(|n| format!("{n}users入り"));
    let min_bm = if features.min_bookmarks {
        opt_u64(params, "minBookmarks").unwrap_or(0)
    } else {
        0
    };
    let max_bm = if features.max_bookmarks {
        opt_u64(params, "maxBookmarks")
    } else {
        None
    };
    let (start_date, end_date) = if features.time_range {
        resolve_date_window(params)
    } else {
        (None, None)
    };
    let ratio = if features.ratio {
        parse_ratio_pattern(
            lower_str(params, "ratioPattern")
                .or_else(|| lower_str(params, "aspect"))
                .as_deref(),
        )
    } else {
        None
    };
    let resolution = if features.resolution {
        parse_resolution_bucket(
            lower_str(params, "resolutionBucket")
                .or_else(|| lower_str(params, "resolution"))
                .as_deref(),
        )
    } else {
        None
    };
    let r18_mode = if features.r18 {
        lower_str(params, "r18Mode")
    } else {
        None
    };
    let ai_mode = if features.ai {
        lower_str(params, "aiMode")
    } else {
        None
    };
    let ai_tag_assist = params
        .get("aiTagAssist")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let media = if features.media_type {
        lower_str(params, "mediaType").or_else(|| lower_str(params, "workType"))
    } else {
        None
    };
    let hide_bookmarked = features.hide_bookmarked
        && params
            .get("hideBookmarked")
            .and_then(Value::as_bool)
            .unwrap_or(false);
    let apply_mutes = features.mutes
        && params
            .get("applyMutes")
            .and_then(Value::as_bool)
            .unwrap_or(false);
    let muted_tags: HashSet<String> = if apply_mutes {
        params
            .get("mutedTags")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
            .filter_map(Value::as_str)
            .map(|s| s.trim().to_lowercase())
            .filter(|s| !s.is_empty())
            .collect()
    } else {
        HashSet::new()
    };
    let muted_users: HashSet<i64> = if apply_mutes {
        params
            .get("mutedUserIds")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
            .filter_map(Value::as_i64)
            .collect()
    } else {
        HashSet::new()
    };
    let muted_works: HashSet<i64> = if apply_mutes {
        params
            .get("mutedWorkIds")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
            .filter_map(Value::as_i64)
            .collect()
    } else {
        HashSet::new()
    };

    let facets = if features.facets {
        extract_artist_tag_summary(&items, 40)
    } else {
        Vec::new()
    };
    let total_before = items.len();
    let mut filtered: Vec<Value> = items
        .into_iter()
        .filter(|item| {
            if hide_bookmarked && is_bookmarked(item) {
                return false;
            }
            let bm = bookmarks(item);
            if bm < min_bm {
                return false;
            }
            if let Some(max) = max_bm
                && bm > max
            {
                return false;
            }
            let (w, h) = dimensions(item);
            if let Some(rp) = ratio
                && !rp.accepts(w, h)
            {
                return false;
            }
            if let Some(rb) = resolution
                && !rb.accepts(w, h)
            {
                return false;
            }
            if start_date.is_some() || end_date.is_some() {
                let date_str = item
                    .get("createDate")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                if !accepts_date_range(date_str, start_date.as_deref(), end_date.as_deref()) {
                    return false;
                }
            }
            match r18_mode.as_deref() {
                Some("safe") if is_r18(item) => return false,
                Some("r18") if !is_r18(item) => return false,
                _ => {}
            }
            if let Some(m) = media.as_deref().filter(|m| *m != "all")
                && !accepts_media_type(m, item)
            {
                return false;
            }
            let tags = item_tag_names(item);
            match ai_mode.as_deref() {
                Some("hide_ai" | "exclude_ai") if is_ai(item, &tags, ai_tag_assist) => {
                    return false;
                }
                Some("only_ai") if !is_ai(item, &tags, ai_tag_assist) => return false,
                _ => {}
            }
            if let Some(threshold) = users_threshold {
                let has_tag = users_tag
                    .as_deref()
                    .is_some_and(|ut| tags.iter().any(|t| t == ut));
                if bm < threshold && !has_tag {
                    return false;
                }
            }
            if apply_mutes {
                if let Some(wid) = item_work_id(item)
                    && muted_works.contains(&wid)
                {
                    return false;
                }
                if let Some(aid) = item_author_id(item)
                    && muted_users.contains(&aid)
                {
                    return false;
                }
                if !muted_tags.is_empty() && tags.iter().any(|t| muted_tags.contains(t)) {
                    return false;
                }
            }
            if let Some(tf) = tag.as_deref()
                && !tags.iter().any(|t| t == tf)
            {
                return false;
            }
            if let Some(kw) = keyword.as_deref() {
                let hit = text_fields(item).iter().any(|s| s.contains(kw))
                    || tags.iter().any(|t| t.contains(kw));
                if !hit {
                    return false;
                }
            }
            if let Some(ref e) = expr
                && !evaluate_query_expr(e, item)
            {
                return false;
            }
            true
        })
        .collect();

    if features.sort {
        match lower_str(params, "sort").as_deref() {
            Some("popular_desc" | "bookmarks_desc" | "bookmarks") => {
                filtered.sort_by_key(|i| std::cmp::Reverse(bookmarks(i)));
            }
            Some("date_desc" | "published" | "recent") => {
                filtered.sort_by(|a, b| {
                    let d = |v: &Value| {
                        v.get("createDate")
                            .and_then(Value::as_str)
                            .unwrap_or("")
                            .to_string()
                    };
                    d(b).cmp(&d(a))
                });
            }
            Some("date_asc" | "oldest") => {
                filtered.sort_by(|a, b| {
                    let d = |v: &Value| {
                        v.get("createDate")
                            .and_then(Value::as_str)
                            .unwrap_or("")
                            .to_string()
                    };
                    d(a).cmp(&d(b))
                });
            }
            Some("views_desc" | "views") => {
                filtered.sort_by_key(|i| std::cmp::Reverse(views(i)));
            }
            Some("bookmark_rate_desc" | "rate") => {
                filtered.sort_by(|a, b| {
                    let rate = |v: &Value| {
                        let vw = views(v);
                        if vw == 0 {
                            0.0
                        } else {
                            bookmarks(v) as f64 / vw as f64
                        }
                    };
                    rate(b)
                        .partial_cmp(&rate(a))
                        .unwrap_or(std::cmp::Ordering::Equal)
                });
            }
            Some("pages_desc" | "pages") => {
                filtered.sort_by_key(|i| std::cmp::Reverse(page_count(i)));
            }
            Some("title_asc" | "title") => {
                filtered.sort_by(|a, b| {
                    let t = |v: &Value| {
                        v.get("title")
                            .and_then(Value::as_str)
                            .unwrap_or("")
                            .to_lowercase()
                    };
                    t(a).cmp(&t(b))
                });
            }
            _ => {}
        }
    }

    json!({
        "scope": scope,
        "features": features,
        "totalBefore": total_before,
        "totalCount": filtered.len(),
        "items": filtered,
        "facets": facets,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample() -> Value {
        json!([
            {
                "id": 1, "title": "Owl", "totalBookmarks": 1200, "totalViews": 10000,
                "width": 3200, "height": 1800, "pageCount": 1, "isBookmarked": false,
                "tags": ["ptilopsis", "solo"], "type": "illust", "createDate": "2026-12-08"
            },
            {
                "id": 2, "title": "B", "totalBookmarks": 200, "totalViews": 500,
                "width": 1200, "height": 1800, "pageCount": 12, "isBookmarked": true,
                "tags": [{"name": "Ptilopsis", "translatedName": "白面鸮"}],
                "type": "manga", "createDate": "2026-11-20"
            },
            {
                "id": 3, "title": "C", "totalBookmarks": 5500, "totalViews": 20000,
                "width": 800, "height": 800, "pageCount": 3, "isBookmarked": false,
                "tags": ["ptilopsis", "AI生成"], "aiType": 2, "isR18": true,
                "type": "ugoira", "createDate": "2026-01-15"
            }
        ])
    }

    #[test]
    fn object_tags_match_translated_name() {
        let r = filter_collection(&json!({ "scope": "artist", "items": sample(), "tag": "白面鸮" }));
        assert_eq!(r["totalCount"], 1);
        assert_eq!(r["items"][0]["id"], 2);
    }

    #[test]
    fn search_refine_combines_expression_media_and_sort() {
        let r = filter_collection(&json!({
            "scope": "search_refine", "items": sample(),
            "query": "ptilopsis -solo", "aiMode": "hide_ai", "sort": "date_desc"
        }));
        assert_eq!(r["totalCount"], 1);
        assert_eq!(r["items"][0]["id"], 2);
        let r = filter_collection(&json!({ "scope": "search_refine", "items": sample(), "mediaType": "manga" }));
        assert_eq!(r["totalCount"], 1);
    }

    #[test]
    fn unified_search_filter_capabilities_work_in_any_scope() {
        // Ratio + resolution
        let r = filter_collection(&json!({
            "scope": "artist", "items": sample(),
            "ratioPattern": "landscape", "resolutionBucket": "gt3000"
        }));
        assert_eq!(r["totalCount"], 1);
        assert_eq!(r["items"][0]["id"], 1);

        // usersThreshold
        let r = filter_collection(&json!({
            "scope": "local_ranking", "items": sample(),
            "usersThreshold": "5000"
        }));
        assert_eq!(r["totalCount"], 1);
        assert_eq!(r["items"][0]["id"], 3);

        // timeRange relative to nowDate
        let r = filter_collection(&json!({
            "scope": "following", "items": sample(),
            "timeRange": "7d", "nowDate": "2026-12-09"
        }));
        assert_eq!(r["totalCount"], 1);
        assert_eq!(r["items"][0]["id"], 1);

        // illust_ugoira + hideBookmarked + mutes
        let r = filter_collection(&json!({
            "scope": "recommend", "items": sample(),
            "workType": "illust_ugoira", "hideBookmarked": true,
            "applyMutes": true, "mutedTags": ["ai生成"]
        }));
        assert_eq!(r["totalCount"], 1);
        assert_eq!(r["items"][0]["id"], 1);

        // Generic scope now supports sort by default
        let r = filter_collection(&json!({ "items": sample(), "sort": "popular_desc" }));
        assert_eq!(r["items"][0]["id"], 3);
    }

    #[test]
    fn feature_switch_disables_capability() {
        let r = filter_collection(&json!({
            "scope": "artist", "items": sample(), "minBookmarks": 1000,
            "features": { "minBookmarks": false }
        }));
        assert_eq!(r["totalCount"], 3);
        let r = filter_collection(&json!({
            "items": sample(), "sort": "bookmarks_desc",
            "features": { "sort": false }
        }));
        assert_eq!(r["items"][0]["id"], 1, "显式关闭 sort 时保持原序");
    }
}
