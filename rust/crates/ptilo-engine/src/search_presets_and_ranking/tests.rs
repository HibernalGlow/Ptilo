use super::*;
use crate::local_store::LocalEngine;

fn mem_engine() -> LocalEngine {
    LocalEngine::open(std::path::Path::new(":memory:")).expect("in-memory local engine")
}

fn call(engine: &LocalEngine, method: &str, params: Value) -> Value {
    engine
        .try_dispatch(method, &params)
        .expect("dispatch ok")
        .expect("method handled")
}

#[test]
fn ranking_filters_the_entire_preset_before_paging() {
    let engine = mem_engine();
    let works: Vec<_> = (1..=2000)
        .map(|id| {
            json!({
                "id": id, "title": "daylight", "totalBookmarks": 2001 - id,
                "totalViews": id, "authorId": id, "tags": [if id > 1800 { "tail" } else { "head" }],
            })
        })
        .collect();
    engine
        .upsert_collected_works_for_preset("large", &works)
        .unwrap();
    let page = |offset, filter: Value| {
        call(
            &engine,
            "local_ranking.list",
            json!({
                "presetId": "large", "limit": 80, "offset": offset, "collectionFilter": filter
            }),
        )["data"]
            .take()
    };
    assert_eq!(page(1920, json!({}))["items"][79]["id"], 2000);
    let filter = json!({
        "tag": "tail", "query": "daylight", "hideBookmarked": true,
        "bookmarkedIds": ["2000"], "applyMutes": true, "mutedUserIds": [1999],
        "sortRules": [{"field": "formula", "descending": true}],
        "formulaWeights": {"views": 1, "bookmarks": 0, "rate": 0}
    });
    let mut ids = Vec::new();
    for offset in [0, 80, 160] {
        let result = page(offset, filter.clone());
        assert_eq!(result["totalCount"], 198);
        assert_eq!(result["collectedCount"], 2000);
        ids.extend(
            result["items"]
                .as_array()
                .unwrap()
                .iter()
                .map(|a| a["id"].as_i64().unwrap()),
        );
    }
    assert_eq!(ids, (1801..=1998).rev().collect::<Vec<_>>());
    let empty = page(0, json!({"tag": "missing"}));
    assert_eq!(empty["totalCount"], 0);
    assert_eq!(empty["items"], json!([]));
}

#[test]
fn presets_favorites_and_local_ranking_crud_and_sorting() {
    let engine = mem_engine();

    let p1 = call(
        &engine,
        "search.presets.save",
        json!({
            "id": "p_alpha",
            "name": "Blue Archive",
            "query": "ブルーアーカイブ",
            "hideAi": true,
            "hideR18": true,
            "sort": "popular_desc"
        }),
    );
    assert_eq!(p1["data"]["id"], "p_alpha");

    call(
        &engine,
        "search.presets.save",
        json!({
            "id": "p_beta",
            "name": "Landscape",
            "query": "風景",
            "autoCheckEnabled": false
        }),
    );

    call(
        &engine,
        "search.presets.reorder",
        json!({ "ids": ["p_beta", "p_alpha"] }),
    );
    call(
        &engine,
        "search.presets.mark_read",
        json!({ "id": "p_beta" }),
    );

    let listed = call(&engine, "search.presets.list", json!({}));
    let items = listed["data"]["items"].as_array().expect("items array");
    assert_eq!(items.len(), 2);
    assert_eq!(items[0]["id"], "p_beta");
    assert_eq!(listed["data"]["lastLocalRankingPresetId"], "p_beta");

    let t1 = call(&engine, "tags.favorites.toggle", json!({ "tag": "風景" }));
    assert_eq!(t1["data"]["favorited"], true);
    let t2 = call(&engine, "tags.favorites.list", json!({}));
    assert_eq!(t2["data"]["tags"], json!(["風景"]));

    let works = vec![
        json!({
            "id": 1001,
            "title": "Sunset Sea",
            "authorId": 10,
            "authorName": "Alice",
            "totalBookmarks": 500,
            "totalViews": 1000,
            "isAi": false,
            "tags": ["風景", "夕焼け"],
            "createDate": "2026-10-01T00:00:00Z"
        }),
        json!({
            "id": 1002,
            "title": "AI City",
            "authorId": 20,
            "authorName": "Bot",
            "totalBookmarks": 900,
            "totalViews": 9000,
            "isAi": true,
            "tags": ["風景", "AI"],
            "createDate": "2026-12-01T00:00:00Z"
        }),
    ];
    engine
        .upsert_collected_works_for_preset("p_beta", &works)
        .expect("upsert works");

    let by_bm = call(
        &engine,
        "local_ranking.list",
        json!({ "presetId": "p_beta", "sort": "bookmarks" }),
    );
    assert_eq!(by_bm["data"]["totalCount"], 2);
    assert_eq!(by_bm["data"]["items"][0]["id"], 1002);

    let by_rate = call(
        &engine,
        "local_ranking.list",
        json!({ "presetId": "p_beta", "sort": "rate" }),
    );
    assert_eq!(by_rate["data"]["items"][0]["id"], 1001);

    let filtered = call(
        &engine,
        "local_ranking.list",
        json!({ "presetId": "p_beta", "hideAi": true, "keyword": "sunset" }),
    );
    assert_eq!(filtered["data"]["totalCount"], 1);
    assert_eq!(filtered["data"]["items"][0]["id"], 1001);

    let cleared = call(
        &engine,
        "local_ranking.clear",
        json!({ "presetId": "p_beta" }),
    );
    assert_eq!(cleared["data"]["deleted"], 2);
}

#[test]
fn cloud_sync_roundtrip_search_presets_history_favorites_and_cmp_preset_collections() {
    let src = mem_engine();
    call(
        &src,
        "search.history.record",
        json!({ "providerId": "pixiv", "term": "オリジナル" }),
    );
    call(
        &src,
        "search.presets.save",
        json!({ "id": "p_sync", "name": "Original 5000+", "query": "オリジナル 5000users入り" }),
    );
    call(&src, "tags.favorites.toggle", json!({ "tag": "厚塗り" }));
    src.upsert_collected_works_for_preset(
        "p_sync",
        &[json!({
            "id": 7777,
            "title": "Rainy Neon",
            "authorId": 42,
            "authorName": "Kuro",
            "totalBookmarks": 6200,
            "totalViews": 20000,
            "tags": ["オリジナル"]
        })],
    )
    .expect("upsert collected");

    let (_, _, snapshot_str) = src.load_sync_state().expect("export");
    let snapshot: Value = serde_json::from_str(&snapshot_str).expect("parse snapshot");

    let dst = mem_engine();
    dst.apply_merged_sync_snapshot(&snapshot)
        .expect("apply snapshot");

    let hist = call(
        &dst,
        "search.history.list",
        json!({ "providerId": "pixiv" }),
    );
    assert_eq!(hist["data"]["history"], json!(["オリジナル"]));

    let presets = call(&dst, "search.presets.list", json!({}));
    assert_eq!(presets["data"]["items"].as_array().unwrap().len(), 1);
    assert_eq!(presets["data"]["items"][0]["id"], "p_sync");

    let favs = call(&dst, "tags.favorites.list", json!({}));
    assert_eq!(favs["data"]["tags"], json!(["厚塗り"]));

    let ranking = call(&dst, "local_ranking.list", json!({ "presetId": "p_sync" }));
    assert_eq!(ranking["data"]["totalCount"], 1);
    assert_eq!(ranking["data"]["items"][0]["id"], 7777);

    let cmp_snapshot = json!({
        "domains": {
            "presetCollections": {
                "w": [
                    {
                        "id": 8888,
                        "title": "CMP Imported",
                        "authorId": 99,
                        "authorName": "CMPArtist",
                        "bookmarks": 3333,
                        "views": 10000,
                        "tags": ["風景"]
                    }
                ],
                "v": [
                    {
                        "p": "p_cmp",
                        "l": [{ "w": 8888 }]
                    }
                ]
            }
        }
    });
    dst.apply_merged_sync_snapshot(&cmp_snapshot)
        .expect("apply cmp snapshot");
    let cmp_ranking = call(&dst, "local_ranking.list", json!({ "presetId": "p_cmp" }));
    assert_eq!(cmp_ranking["data"]["totalCount"], 1);
    assert_eq!(cmp_ranking["data"]["items"][0]["id"], 8888);
}
