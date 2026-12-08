use super::*;

#[test]
fn three_way_merge_combines_non_overlapping_local_and_remote_edits() {
    let base = json!({
        "timestamp": 100,
        "settings": { "a": "1", "b": "2", "c": "3" },
        "widgetBoards": { "me": [] }
    });
    let local = json!({
        "timestamp": 200,
        "settings": { "a": "1-local", "b": "2", "c": "3" },
        "widgetBoards": { "me": [] }
    });
    let remote = json!({
        "timestamp": 250,
        "settings": { "a": "1", "b": "2-remote", "c": "3" },
        "widgetBoards": { "me": [] }
    });

    let out = merge_sync_snapshots(
        Some(&base),
        &local,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        300,
    );
    assert_eq!(out.direction, "MERGE");
    assert_eq!(out.local_changed, 1);
    assert_eq!(out.remote_changed, 1);
    assert_eq!(out.conflicts_resolved, 0);
    assert_eq!(out.merged_snapshot["settings"]["a"], "1-local");
    assert_eq!(out.merged_snapshot["settings"]["b"], "2-remote");
    assert_eq!(out.merged_snapshot["settings"]["c"], "3");
}

#[test]
fn conflict_policies_prefer_local_or_remote_deterministically() {
    let base = json!({ "timestamp": 100, "settings": { "theme": "light" } });
    let local = json!({ "timestamp": 200, "settings": { "theme": "dark" } });
    let remote = json!({ "timestamp": 300, "settings": { "theme": "amoled" } });

    let prefer_local = merge_sync_snapshots(
        Some(&base),
        &local,
        Some(&remote),
        SyncConflictPolicy::PreferLocal,
        400,
    );
    assert_eq!(prefer_local.merged_snapshot["settings"]["theme"], "dark");
    assert_eq!(prefer_local.conflicts_resolved, 1);

    let prefer_remote = merge_sync_snapshots(
        Some(&base),
        &local,
        Some(&remote),
        SyncConflictPolicy::PreferRemote,
        400,
    );
    assert_eq!(prefer_remote.merged_snapshot["settings"]["theme"], "amoled");
    assert_eq!(prefer_remote.conflicts_resolved, 1);
}

#[test]
fn identical_snapshots_produce_noop() {
    let snap = json!({ "timestamp": 100, "settings": { "k": "v" } });
    let out = merge_sync_snapshots(
        Some(&snap),
        &snap,
        Some(&snap),
        SyncConflictPolicy::MergeThreeWay,
        200,
    );
    assert_eq!(out.direction, "NO_OP");
    assert_eq!(out.local_changed, 0);
    assert_eq!(out.remote_changed, 0);
}

#[test]
fn first_sync_with_cmp_envelope_does_not_clobber_remote_presets_history_or_collections() {
    let cmp_raw = json!({
        "schemaVersion": 4,
        "app": "Ptilo",
        "exportedAt": 1000,
        "settingsJson": serde_json::to_string(&json!({
            "autoFuckChina": true,
            "ptiloExtensions": {
                "searchHistory": ["白面鸮", "风景"],
                "pinnedSearches": ["白面鸮"],
                "searchHistoryByProvider": { "pixiv": ["白面鸮", "风景"] },
                "lastLocalRankingPresetId": "p_cmp",
                "searchPresets": [{
                    "id": "p_cmp",
                    "name": "CMP Preset",
                    "query": "白面鸮 1000users入り",
                    "sort": "POPULAR_DESC",
                    "r18Filter": "ALL"
                }]
            }
        })).unwrap(),
        "widgetBoards": {
            "me": { "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true }] }
        },
        "searchPresets": [{
            "id": "p_cmp",
            "name": "CMP Preset",
            "query": "白面鸮 1000users入り",
            "sort": "POPULAR_DESC",
            "r18Filter": "ALL"
        }],
        "browseHistory": [{
            "workId": 555,
            "title": "History Work",
            "authorId": 7,
            "authorName": "Artist",
            "coverUrl": "https://img/555.jpg",
            "workType": "illust",
            "visitedAt": 900
        }],
        "mutedTags": [{ "tagName": "R-18G", "createdAt": 800 }],
        "favoriteTags": [{ "key": "厚塗り", "name": "厚塗り", "updatedAt": 950, "deleted": false }],
        "presetCollections": {
            "v": [{ "i": "rev1", "p": "p_cmp", "f": "fp1", "c": 950, "l": [{ "s": "pixiv", "w": 8888, "la": 950 }] }],
            "w": [{
                "s": "pixiv",
                "w": 8888,
                "t": "CMP Collected Work",
                "au": 11,
                "an": "Kuro",
                "th": "https://img/8888.jpg",
                "tg": ["白面鸮"],
                "r": 0,
                "ai": 1,
                "pd": "2026-10-01",
                "b": 7000,
                "v": 25000,
                "wd": 1200,
                "ht": 1600,
                "pc": 1,
                "o": 950
            }]
        }
    });
    let remote_norm = crate::ptilo_compat_sync::normalize_remote_snapshot(&cmp_raw, 2000);

    let local_empty = json!({
        "version": 2,
        "timestamp": 999999999,
        "settings": {},
        "widgetBoards": { "widgetBoards": {} },
        "searchPresets": [],
        "searchHistory": [],
        "favoriteTags": [],
        "history": [],
        "watchLater": [],
        "mutes": { "tags": [], "users": [], "works": [] },
        "presetCollections": { "presetWorks": [] }
    });

    let outcome = merge_sync_snapshots(
        None,
        &local_empty,
        Some(&remote_norm),
        SyncConflictPolicy::MergeThreeWay,
        1000000000,
    );
    assert!(outcome.remote_changed > 0);
    assert_eq!(outcome.merged_snapshot["searchPresets"].as_array().unwrap().len(), 1);
    assert_eq!(outcome.merged_snapshot["searchHistory"].as_array().unwrap().len(), 3);
    assert_eq!(outcome.merged_snapshot["history"].as_array().unwrap().len(), 1);
    assert_eq!(
        outcome.merged_snapshot["presetCollections"]["presetWorks"]
            .as_array()
            .unwrap()
            .len(),
        1
    );
    assert_eq!(
        outcome.merged_snapshot["widgetBoards"]["widgetBoards"]["me"]["items"][0]["id"],
        "me_library"
    );
}
