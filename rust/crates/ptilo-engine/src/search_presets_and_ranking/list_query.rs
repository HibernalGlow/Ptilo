//! `local_ranking.list` 的时间窗口过滤与多条件排序链。
//! 必须在分页（limit/offset）之前对整个预设作品集执行，
//! 否则客户端只能在前 N 条热度作品里二次筛选，导致「1月内」等窗口返回 0 条。

use std::cmp::Ordering;

use chrono::{Duration, NaiveDate, Utc};
use serde_json::{Value, json};

pub(super) fn list_page(
    conn: &rusqlite::Connection,
    params: &Value,
) -> Result<Value, ptilo_contracts::PtiloError> {
    let preset_id = params
        .get("presetId")
        .or_else(|| params.get("id"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let sort = params
        .get("sort")
        .and_then(Value::as_str)
        .unwrap_or("bookmarks");
    let keyword = params
        .get("keyword")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .to_lowercase();
    let hide_ai = params
        .get("hideAi")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let hide_r18 = params
        .get("hideR18")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let min_bookmarks = params
        .get("minBookmarks")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let media_type = params
        .get("mediaType")
        .and_then(Value::as_str)
        .unwrap_or("all")
        .to_lowercase();
    let limit = params
        .get("limit")
        .and_then(Value::as_u64)
        .unwrap_or(60)
        .clamp(1, 500) as usize;
    let offset = params.get("offset").and_then(Value::as_u64).unwrap_or(0) as usize;

    let sites = super::preset_sources::scope(conn, preset_id, params)?;
    let mut all = Vec::new();
    for site in &sites {
        all.extend(super::load_site_works(conn, preset_id, site)?);
    }
    let collected_count = all.len();
    let mut filtered: Vec<Value> = all
        .into_iter()
        .filter(|item| {
            if hide_ai && item.get("isAi").and_then(Value::as_bool).unwrap_or(false) {
                return false;
            }
            if hide_r18 && item.get("isR18").and_then(Value::as_bool).unwrap_or(false) {
                return false;
            }
            if min_bookmarks > 0
                && item
                    .get("totalBookmarks")
                    .and_then(Value::as_i64)
                    .unwrap_or(0)
                    < min_bookmarks
            {
                return false;
            }
            if media_type != "all"
                && !media_type.is_empty()
                && item
                    .get("type")
                    .and_then(Value::as_str)
                    .unwrap_or("illust")
                    .to_lowercase()
                    != media_type
            {
                return false;
            }
            if !keyword.is_empty() {
                let hay = format!(
                    "{} {} {}",
                    item.get("title").and_then(Value::as_str).unwrap_or(""),
                    item.get("authorName").and_then(Value::as_str).unwrap_or(""),
                    item.get("tags").map(Value::to_string).unwrap_or_default()
                )
                .to_lowercase();
                if !hay.contains(&keyword) {
                    return false;
                }
            }
            true
        })
        .collect();

    if let Some(window) = parse_time_window(params, today_utc()) {
        filtered.retain(|item| in_window(item, &window));
    }
    let rules = parse_sort_rules(params, sort);
    sort_by_rules(&mut filtered, &rules);

    if let Some(filter) = params.get("collectionFilter").filter(|f| f.is_object()) {
        // Keep the stable preset order as the tie-breaker for custom ranking rules.
        let features =
            crate::collection_filter::CollectionFilterFeatures::for_scope("local_ranking");
        filtered = crate::collection_filter::filter_items(filter, filtered, &features);
    }
    if sites.len() > 1 {
        filtered = super::preset_sources::interleave(filtered, &sites);
    }
    let total_count = filtered.len();
    let page: Vec<Value> = filtered.into_iter().skip(offset).take(limit).collect();
    Ok(json!({
        "ok": true,
        "data": {
            "presetId": preset_id,
            "collectedCount": collected_count,
            "totalCount": total_count,
            "items": page,
        }
    }))
}

/// 单条排序规则（与 Flutter `PtiloSortRule` 契约一致）。
#[derive(Debug, Clone, PartialEq)]
pub struct SortRule {
    pub field: String,
    pub descending: bool,
}

/// 解析 `sortRules`；为空时回落到单字段 `sort`（兼容旧调用）。
pub fn parse_sort_rules(params: &Value, legacy_sort: &str) -> Vec<SortRule> {
    let rules: Vec<SortRule> = params
        .get("sortRules")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|r| {
                    let field = r.get("field").and_then(Value::as_str)?.trim().to_string();
                    if field.is_empty() {
                        return None;
                    }
                    let descending = r.get("descending").and_then(Value::as_bool).unwrap_or(true);
                    Some(SortRule { field, descending })
                })
                .collect()
        })
        .unwrap_or_default();
    if !rules.is_empty() {
        return rules;
    }
    let (field, descending) = match legacy_sort {
        "views" | "views_desc" => ("views", true),
        "rate" | "bookmark_rate_desc" => ("rate", true),
        "published" | "latest" | "date_desc" | "recent" => ("published", true),
        "date_asc" | "oldest" => ("published", false),
        _ => ("bookmarks", true),
    };
    vec![SortRule {
        field: field.to_string(),
        descending,
    }]
}

/// 解析时间窗口为闭区间 `[start, end]`（`YYYY-MM-DD`）；`all` / 空返回 `None`。
pub fn parse_time_window(
    params: &Value,
    today: NaiveDate,
) -> Option<(Option<NaiveDate>, Option<NaiveDate>)> {
    let range = params
        .get("timeRange")
        .and_then(Value::as_str)
        .unwrap_or("all")
        .trim();
    let days = match range {
        "24h" => 1,
        "7d" => 7,
        "1m" => 30,
        "6m" => 180,
        "1y" => 365,
        "custom" => {
            let date = |k: &str| {
                params
                    .get(k)
                    .and_then(Value::as_str)
                    .and_then(|s| NaiveDate::parse_from_str(s.trim().get(..10)?, "%Y-%m-%d").ok())
            };
            let (s, e) = (date("startDate"), date("endDate"));
            return if s.is_none() && e.is_none() {
                None
            } else {
                Some((s, e))
            };
        }
        _ => return None,
    };
    Some((Some(today - Duration::days(days)), None))
}

pub fn today_utc() -> NaiveDate {
    Utc::now().date_naive()
}

fn published_day(item: &Value) -> Option<NaiveDate> {
    let s = item.get("createDate").and_then(Value::as_str)?.trim();
    NaiveDate::parse_from_str(s.get(..10)?, "%Y-%m-%d").ok()
}

/// 窗口内保留；无发布日期的作品在启用窗口时剔除。
pub fn in_window(item: &Value, window: &(Option<NaiveDate>, Option<NaiveDate>)) -> bool {
    let Some(day) = published_day(item) else {
        return false;
    };
    window.0.is_none_or(|s| day >= s) && window.1.is_none_or(|e| day <= e)
}

fn int(v: &Value, k: &str) -> i64 {
    v.get(k).and_then(Value::as_i64).unwrap_or(0)
}

fn compare_field(a: &Value, b: &Value, field: &str) -> Ordering {
    match field {
        "views" | "views_desc" => int(a, "totalViews").cmp(&int(b, "totalViews")),
        "rate" | "bookmark_rate_desc" => {
            let rate =
                |v: &Value| int(v, "totalBookmarks") as f64 / int(v, "totalViews").max(1) as f64;
            rate(a).total_cmp(&rate(b))
        }
        "published" | "date_desc" | "date_asc" => {
            let s = |v: &Value| {
                v.get("createDate")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .to_string()
            };
            s(a).cmp(&s(b))
        }
        "pages" | "pages_desc" => int(a, "pageCount").cmp(&int(b, "pageCount")),
        "title" | "title_asc" => {
            let s = |v: &Value| {
                v.get("title")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .to_lowercase()
            };
            s(a).cmp(&s(b))
        }
        _ => int(a, "totalBookmarks").cmp(&int(b, "totalBookmarks")),
    }
}

/// 按优先级链排序；全部相等时以 id 降序稳定收尾。
pub fn sort_by_rules(items: &mut [Value], rules: &[SortRule]) {
    items.sort_by(|a, b| {
        for rule in rules {
            let ord = compare_field(a, b, &rule.field);
            let ord = if rule.descending { ord.reverse() } else { ord };
            if ord != Ordering::Equal {
                return ord;
            }
        }
        int(b, "id").cmp(&int(a, "id"))
    });
}

#[cfg(test)]
mod list_query_tests {
    use super::*;
    use serde_json::json;

    fn day(s: &str) -> NaiveDate {
        NaiveDate::parse_from_str(s, "%Y-%m-%d").unwrap()
    }

    #[test]
    fn one_month_window_keeps_recent_only() {
        let w = parse_time_window(&json!({ "timeRange": "1m" }), day("2026-12-09")).unwrap();
        assert!(in_window(
            &json!({ "createDate": "2026-12-05T01:00:00Z" }),
            &w
        ));
        assert!(!in_window(
            &json!({ "createDate": "2026-10-01T01:00:00Z" }),
            &w
        ));
        assert!(!in_window(&json!({}), &w));
        assert!(parse_time_window(&json!({ "timeRange": "all" }), day("2026-12-09")).is_none());
    }

    #[test]
    fn rule_chain_falls_through_ties() {
        let rules = parse_sort_rules(
            &json!({ "sortRules": [
                { "field": "published", "descending": true },
                { "field": "rate", "descending": true }
            ] }),
            "bookmarks",
        );
        let mut items = vec![
            json!({ "id": 1, "createDate": "2026-12-01", "totalBookmarks": 1, "totalViews": 100 }),
            json!({ "id": 2, "createDate": "2026-12-01", "totalBookmarks": 50, "totalViews": 100 }),
            json!({ "id": 3, "createDate": "2026-12-05", "totalBookmarks": 0, "totalViews": 100 }),
        ];
        sort_by_rules(&mut items, &rules);
        let ids: Vec<i64> = items.iter().map(|v| v["id"].as_i64().unwrap()).collect();
        assert_eq!(ids, vec![3, 2, 1]);
    }

    #[test]
    fn legacy_sort_fallback() {
        assert_eq!(parse_sort_rules(&json!({}), "views")[0].field, "views");
        assert_eq!(parse_sort_rules(&json!({}), "")[0].field, "bookmarks");
    }
}
