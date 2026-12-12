use super::*;
use crate::local_store::LocalEngine;
use serde_json::json;
use std::path::Path;

#[test]
fn imports_original_cmp_ptilo_sync_zip_including_history_presets_and_ranking_works() {
    let dir = std::env::temp_dir().join(format!("ptilo_cmp_zip_test_{}", std::process::id()));
    let _ = std::fs::create_dir_all(&dir);
    let zip_path = dir.join("cmp_backup.zip");
    let cmp_env = json!({
        "schemaVersion": 4,
        "app": "Ptilo",
        "exportedAt": 1700000000000_i64,
        "settingsJson": serde_json::to_string(&json!({
            "autoFuckChina": true,
            "ptiloExtensions": {
                "searchHistory": ["白面鸮", "风景"],
                "pinnedSearches": ["白面鸮"],
                "searchHistoryByProvider": { "pixiv": ["白面鸮", "风景"], "danbooru": ["ptilopsis"] },
                "lastLocalRankingPresetId": "p_cmp_zip",
                "searchPresets": [{
                    "id": "p_cmp_zip",
                    "name": "CMP ZIP Preset",
                    "query": "白面鸮",
                    "sort": "POPULAR_DESC",
                    "r18Filter": "ALL"
                }]
            }
        })).unwrap(),
        "searchPresets": [{
            "id": "p_cmp_zip",
            "name": "CMP ZIP Preset",
            "query": "白面鸮",
            "sort": "POPULAR_DESC",
            "r18Filter": "ALL"
        }],
        "favoriteTags": [
            { "key": "厚塗り", "name": "厚塗り", "updatedAt": 100, "deleted": false },
            { "key": "deleted_tag", "name": "deleted_tag", "updatedAt": 200, "deleted": true }
        ],
        "presetCollections": {
            "v": [{ "i": "r1", "p": "p_cmp_zip", "f": "fp", "c": 100, "l": [{ "s": "pixiv", "w": 424242, "la": 500 }] }],
            "w": [{
                "s": "pixiv",
                "w": 424242,
                "t": "Zip Collected",
                "au": 12,
                "an": "Artist",
                "th": "https://img/424242.jpg",
                "tg": ["白面鸮"],
                "b": 8800,
                "v": 30000,
                "wd": 1000,
                "ht": 1400,
                "pc": 1,
                "o": 500
            }]
        }
    });
    {
        let f = std::fs::File::create(&zip_path).unwrap();
        let mut w = ZipWriter::new(f);
        let opts = SimpleFileOptions::default();
        w.start_file("ptilo-sync.json", opts).unwrap();
        w.write_all(serde_json::to_string(&cmp_env).unwrap().as_bytes())
            .unwrap();
        w.finish().unwrap();
    }

    let engine = LocalEngine::open(Path::new(":memory:")).unwrap();
    let res = engine
        .try_dispatch(
            "sync.import_zip",
            &json!({ "sourcePath": zip_path.to_string_lossy() }),
        )
        .unwrap()
        .unwrap();
    assert_eq!(res["data"]["restoredSearchPresets"], 1);
    assert!(res["data"]["restoredSearchHistory"].as_u64().unwrap() >= 3);
    assert_eq!(res["data"]["restoredCollections"], 1);

    let presets = engine
        .try_dispatch("search.presets.list", &json!({}))
        .unwrap()
        .unwrap();
    assert_eq!(presets["data"]["items"][0]["id"], "p_cmp_zip");
    assert_eq!(presets["data"]["items"][0]["sort"], "popular_desc");
    assert_eq!(presets["data"]["lastLocalRankingPresetId"], "p_cmp_zip");

    let hist = engine
        .try_dispatch("search.history.list", &json!({ "providerId": "pixiv" }))
        .unwrap()
        .unwrap();
    assert_eq!(hist["data"]["history"], json!(["白面鸮", "风景"]));
    assert_eq!(hist["data"]["pinned"], json!(["白面鸮"]));

    let favs = engine
        .try_dispatch("tags.favorites.list", &json!({}))
        .unwrap()
        .unwrap();
    assert_eq!(favs["data"]["tags"], json!(["厚塗り"]));

    let ranking = engine
        .try_dispatch("local_ranking.list", &json!({ "presetId": "p_cmp_zip" }))
        .unwrap()
        .unwrap();
    assert_eq!(ranking["data"]["totalCount"], 1);
    assert_eq!(ranking["data"]["items"][0]["id"], 424242);
    assert_eq!(ranking["data"]["items"][0]["totalBookmarks"], 8800);

    let _ = std::fs::remove_dir_all(&dir);
}

#[test]
fn zip_export_import_preserves_quick_review_states_and_legacy_entry() {
    let dir = std::env::temp_dir().join(format!("ptilo_zip_qr_{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&dir);
    std::fs::create_dir_all(&dir).unwrap();
    let zip_venire = dir.join("venire_backup.zip");
    let zip_legacy = dir.join("legacy_qr.zip");

    let e1 = LocalEngine::open(Path::new(":memory:")).unwrap();
    e1.try_dispatch(
        "quick_review.save",
        &json!({
            "accountId": 42,
            "state": {
                "accountId": 42,
                "statuses": { "7001": "read", "7002": "viewed" },
                "seenPages": { "7002": [0, 1] },
                "novelStatuses": { "8001": "viewed" },
                "novelSeenPages": { "8001": [0] },
                "preferences": { "layout": "grid" }
            }
        }),
    )
    .unwrap();
    e1.try_dispatch(
        "sync.export_zip",
        &json!({ "destPath": zip_venire.to_string_lossy() }),
    )
    .unwrap();

    let e2 = LocalEngine::open(Path::new(":memory:")).unwrap();
    let imp = e2
        .try_dispatch(
            "sync.import_zip",
            &json!({ "sourcePath": zip_venire.to_string_lossy() }),
        )
        .unwrap()
        .unwrap();
    assert_eq!(imp["data"]["restoredReadMarks"], 3);
    let qr2 = e2
        .try_dispatch("quick_review.load", &json!({ "accountId": 42 }))
        .unwrap()
        .unwrap();
    assert_eq!(qr2["data"]["state"]["statuses"]["7001"], "read");
    assert_eq!(qr2["data"]["state"]["seenPages"]["7002"], json!([0, 1]));
    assert_eq!(qr2["data"]["state"]["novelStatuses"]["8001"], "viewed");

    // Also test quick-review-v1/state.json entry inside ZIP
    let legacy_json = json!({
        "version": 1,
        "accounts": {
            "42": {
                "works": [{ "workId": 7003, "status": "SKIPPED", "seenPages": [] }],
                "novels": []
            }
        }
    });
    {
        let f = std::fs::File::create(&zip_legacy).unwrap();
        let mut w = ZipWriter::new(f);
        let opts = SimpleFileOptions::default();
        w.start_file("quick-review-v1/state.json", opts).unwrap();
        w.write_all(legacy_json.to_string().as_bytes()).unwrap();
        w.finish().unwrap();
    }
    let imp2 = e2
        .try_dispatch(
            "sync.import_zip",
            &json!({ "sourcePath": zip_legacy.to_string_lossy() }),
        )
        .unwrap()
        .unwrap();
    assert_eq!(imp2["data"]["restoredReadMarks"], 1);
    let qr3 = e2
        .try_dispatch("quick_review.load", &json!({ "accountId": 42 }))
        .unwrap()
        .unwrap();
    assert_eq!(qr3["data"]["state"]["statuses"]["7001"], "read");
    assert_eq!(qr3["data"]["state"]["statuses"]["7003"], "skipped");

    let _ = std::fs::remove_dir_all(&dir);
}
