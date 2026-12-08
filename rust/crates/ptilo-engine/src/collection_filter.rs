//! 统一的「集合内筛选」core：画师页内搜索、搜索结果二次筛选等共用。
//! 通过 `features` 开关按场景启用能力，新增场景只需打开对应开关。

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
    #[serde(default)]
    pub expression: bool,
    #[serde(default = "t")]
    pub min_bookmarks: bool,
    #[serde(default = "t")]
    pub r18: bool,
    #[serde(default = "t")]
    pub ai: bool,
    #[serde(default)]
    pub media_type: bool,
    #[serde(default)]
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
    /// 按场景给出默认开关；调用方可再用 `features` 覆盖。
    pub fn for_scope(scope: &str) -> Self {
        let mut f = Self::default();
        match scope {
            "search_refine" => {
                f.expression = true;
                f.media_type = true;
                f.sort = true;
            }
            "artist" => {
                f.expression = true;
                f.sort = true;
            }
            _ => {}
        }
        f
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
        .and_then(Value::as_u64)
        .unwrap_or(0)
}

fn is_r18(item: &Value) -> bool {
    item.get("isR18").and_then(Value::as_bool).unwrap_or(false)
        || item.get("xRestrict").and_then(Value::as_u64).unwrap_or(0) > 0
}

fn is_ai(item: &Value) -> bool {
    item.get("isAiGenerated").or_else(|| item.get("isAi")).and_then(Value::as_bool).unwrap_or(false)
        || item.get("aiType").and_then(Value::as_u64).unwrap_or(0) == 2
}

fn text_fields(item: &Value) -> Vec<String> {
    ["title", "translatedTitle", "authorName", "artistName"]
        .iter()
        .filter_map(|k| item.get(*k).and_then(Value::as_str))
        .map(str::to_lowercase)
        .collect()
}

/// 入口：`{ scope, features?, items, tag?, keyword?, expression?|query?, minBookmarks?,
/// r18Mode?, aiMode?, mediaType?, sort? }`。
pub fn filter_collection(params: &Value) -> Value {
    let scope = params.get("scope").and_then(Value::as_str).unwrap_or("generic");
    let mut features = CollectionFilterFeatures::for_scope(scope);
    if let Some(over) = params.get("features").and_then(Value::as_object) {
        let mut base = serde_json::to_value(&features).unwrap_or_default();
        for (k, v) in over {
            base[k] = v.clone();
        }
        features = serde_json::from_value(base).unwrap_or(features);
    }
    let items = params.get("items").and_then(Value::as_array).cloned().unwrap_or_default();
    let tag = features.tag.then(|| lower_str(params, "tag")).flatten();
    let keyword = features.keyword.then(|| lower_str(params, "keyword")).flatten();
    let expr: Option<QueryExpr> = if features.expression {
        params
            .get("expression")
            .filter(|v| !v.is_null())
            .cloned()
            .and_then(|v| serde_json::from_value(v).ok())
            .or_else(|| params.get("query").and_then(Value::as_str).and_then(parse_query_expression))
    } else {
        None
    };
    let min_bm = if features.min_bookmarks {
        params.get("minBookmarks").and_then(Value::as_u64).unwrap_or(0)
    } else {
        0
    };
    let r18_mode = if features.r18 { lower_str(params, "r18Mode") } else { None };
    let ai_mode = if features.ai { lower_str(params, "aiMode") } else { None };
    let media = if features.media_type { lower_str(params, "mediaType") } else { None };

    let facets = if features.facets { extract_artist_tag_summary(&items, 40) } else { Vec::new() };
    let total_before = items.len();
    let mut filtered: Vec<Value> = items
        .into_iter()
        .filter(|item| {
            if bookmarks(item) < min_bm {
                return false;
            }
            match r18_mode.as_deref() {
                Some("safe") if is_r18(item) => return false,
                Some("r18") if !is_r18(item) => return false,
                _ => {}
            }
            match ai_mode.as_deref() {
                Some("hide_ai") if is_ai(item) => return false,
                Some("only_ai") if !is_ai(item) => return false,
                _ => {}
            }
            if let Some(m) = media.as_deref().filter(|m| *m != "all") {
                let ty = item.get("type").or_else(|| item.get("mediaType")).and_then(Value::as_str).unwrap_or("illust");
                if !ty.eq_ignore_ascii_case(m) {
                    return false;
                }
            }
            let tags = item_tag_names(item);
            if let Some(tf) = tag.as_deref() && !tags.iter().any(|t| t == tf) {
                return false;
            }
            if let Some(kw) = keyword.as_deref() {
                let hit = text_fields(item).iter().any(|s| s.contains(kw))
                    || tags.iter().any(|t| t.contains(kw));
                if !hit {
                    return false;
                }
            }
            if let Some(ref e) = expr && !evaluate_query_expr(e, item) {
                return false;
            }
            true
        })
        .collect();

    if features.sort {
        match lower_str(params, "sort").as_deref() {
            Some("bookmarks_desc") => filtered.sort_by_key(|i| std::cmp::Reverse(bookmarks(i))),
            Some("date_desc") => filtered.sort_by(|a, b| {
                let d = |v: &Value| v.get("createDate").and_then(Value::as_str).unwrap_or("").to_string();
                d(b).cmp(&d(a))
            }),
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
            { "id": 1, "title": "Owl", "totalBookmarks": 1200, "tags": ["ptilopsis", "solo"], "type": "illust", "createDate": "2026-01-01" },
            { "id": 2, "title": "B", "totalBookmarks": 200, "tags": [{"name": "Ptilopsis", "translatedName": "白面鸮"}], "type": "manga", "createDate": "2026-03-01" },
            { "id": 3, "title": "C", "totalBookmarks": 900, "tags": ["ptilopsis"], "aiType": 2, "isR18": true, "createDate": "2026-02-01" }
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
    fn feature_switch_disables_capability() {
        let r = filter_collection(&json!({
            "scope": "artist", "items": sample(), "minBookmarks": 1000,
            "features": { "minBookmarks": false }
        }));
        assert_eq!(r["totalCount"], 3);
        let r = filter_collection(&json!({ "items": sample(), "sort": "bookmarks_desc" }));
        assert_eq!(r["items"][0]["id"], 1, "generic scope 默认不排序");
    }
}
