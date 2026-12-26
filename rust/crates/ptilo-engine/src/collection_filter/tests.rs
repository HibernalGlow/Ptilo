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
fn artist_query_filters_mixed_works_and_novel_only_collections() {
    let novels = json!([
        { "id": "novel:201", "title": "A short story", "mediaType": "novel", "tags": ["NovelTag"] },
        { "id": "novel:202", "title": "Another story", "mediaType": "novel", "tags": ["OtherTag"] }
    ]);
    let mut mixed = novels.as_array().unwrap().clone();
    mixed.insert(
        0,
        json!({ "id": "101", "title": "Short drawing", "mediaType": "illust" }),
    );
    let filtered = filter_collection(&json!({
        "scope": "artist", "items": mixed, "query": "short"
    }));
    assert_eq!(filtered["totalCount"], 2);
    assert_eq!(filtered["items"][0]["id"], "101");
    assert_eq!(filtered["items"][1]["id"], "novel:201");

    let filtered = filter_collection(&json!({
        "scope": "artist", "items": novels, "query": "short"
    }));
    assert_eq!(filtered["totalCount"], 1);
    assert_eq!(filtered["items"][0]["id"], "novel:201");
    let filtered = filter_collection(&json!({
        "scope": "artist", "items": mixed, "mediaType": "novel", "tag": "NovelTag"
    }));
    assert_eq!(filtered["totalCount"], 1);
    assert_eq!(filtered["items"][0]["id"], "novel:201");
    let filtered = filter_collection(&json!({
        "scope": "artist", "items": novels, "query": "missing"
    }));
    assert_eq!(filtered["totalCount"], 0);
}

#[test]
fn object_tags_match_translated_name() {
    let r =
        filter_collection(&json!({ "scope": "artist", "items": sample(), "tag": "白面鸮" }));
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
    let r = filter_collection(
        &json!({ "scope": "search_refine", "items": sample(), "mediaType": "manga" }),
    );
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

#[test]
fn multi_priority_sort_breaks_ties_and_supports_formula() {
    let tied = json!([
        { "id": 10, "title": "LowRate", "totalBookmarks": 1000, "totalViews": 20000, "pageCount": 2, "createDate": "2026-12-01" },
        { "id": 11, "title": "HighRate", "totalBookmarks": 1000, "totalViews": 2000, "pageCount": 2, "createDate": "2026-11-01" },
        { "id": 12, "title": "TopBm", "totalBookmarks": 2500, "totalViews": 50000, "pageCount": 1, "createDate": "2026-10-01" }
    ]);
    // 优先级：1. 收藏数降序 -> 2. 收藏率降序
    let r = filter_collection(&json!({
        "scope": "local_ranking",
        "items": tied,
        "sortRules": [
            { "field": "bookmarks", "descending": true },
            { "field": "rate", "descending": true }
        ]
    }));
    let ids: Vec<i64> = r["items"]
        .as_array()
        .unwrap()
        .iter()
        .map(|v| v["id"].as_i64().unwrap())
        .collect();
    assert_eq!(ids, vec![12, 11, 10]);

    // 优先级：1. 页数降序 -> 2. 发布日期升序
    let r = filter_collection(&json!({
        "scope": "local_ranking",
        "items": tied,
        "sortRules": [
            { "field": "pages", "descending": true },
            { "field": "published", "descending": false }
        ]
    }));
    let ids: Vec<i64> = r["items"]
        .as_array()
        .unwrap()
        .iter()
        .map(|v| v["id"].as_i64().unwrap())
        .collect();
    assert_eq!(ids, vec![11, 10, 12]);

    // 自定义公式权重（偏重收藏率百分点）
    let r = filter_collection(&json!({
        "scope": "local_ranking",
        "items": tied,
        "sort": "formula",
        "formulaWeights": { "bookmarks": 0.0, "views": 0.0, "rate": 100.0 }
    }));
    assert_eq!(r["items"][0]["id"], 11);
}
