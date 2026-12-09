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

#[test]
fn settings_string_and_typed_values_match_and_skip_cloud_sync_keys() {
    let local = json!({
        "timestamp": 200,
        "settings": {
            "network.directConnect": "true",
            "download.concurrent": "4",
            "cloudSync.syncIncludeHistory": "false"
        }
    });
    let remote = json!({
        "timestamp": 100,
        "settings": {
            "network.directConnect": true,
            "download.concurrent": 4,
            "cloudSync.syncIncludeHistory": true
        }
    });
    let out = merge_sync_snapshots(
        None,
        &local,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        300,
    );
    assert_eq!(out.direction, "NO_OP");
    assert_eq!(out.conflicts_resolved, 0);
    assert!(out.merged_snapshot["settings"].get("cloudSync.syncIncludeHistory").is_none());
}

#[test]
fn merge_with_flags_excludes_disabled_domains_and_preserves_remote_on_wire() {
    let flags = crate::sync_backup_domains::SyncIncludeFlags {
        settings: true,
        search_presets: true,
        history: false,
        watch_later: true,
        mutes: true,
        collections: true,
        widget_layouts: true,
        downloads_in_zip: false,
        account: false,
    };
    let local = json!({
        "timestamp": 500,
        "settings": { "appearance.theme": "dark" },
        "history": [{ "workId": 1, "workType": "illust", "title": "LocalOnly", "visitedAt": 400 }]
    });
    let remote = json!({
        "timestamp": 400,
        "settings": { "appearance.theme": "light" },
        "history": [{ "workId": 2, "workType": "illust", "title": "RemoteOnly", "visitedAt": 300 }]
    });
    let (outcome, wire) = merge_sync_snapshots_with_flags(
        None,
        &local,
        Some(&remote),
        SyncConflictPolicy::PreferLocal,
        flags,
        600,
    );
    assert_eq!(outcome.direction, "PUSH");
    assert!(outcome.merged_snapshot.get("history").is_none());
    assert_eq!(wire["history"][0]["workId"], 2);

    let (pull_outcome, _) = merge_sync_snapshots_with_flags(
        None,
        &local,
        Some(&remote),
        SyncConflictPolicy::PreferRemote,
        flags,
        600,
    );
    assert!(pull_outcome.merged_snapshot.get("history").is_none());
}

#[test]
fn watch_later_sync_roundtrip_for_logged_in_account() {
    let src = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    src.save_account_session(29371886, "Alice", "alice", "atk", "rtk")
        .unwrap();
    src.try_dispatch(
        "watch_later.add",
        &json!({
            "accountId": 29371886,
            "workId": 123456,
            "workType": "illust",
            "title": "Starry Sky",
            "authorName": "Bob",
            "coverUrl": "https://img/123456.jpg"
        }),
    )
    .unwrap();
    let (_, _, snap_json) = src.load_sync_state().unwrap();
    let snap: Value = serde_json::from_str(&snap_json).unwrap();
    assert_eq!(snap["watchLater"].as_array().unwrap().len(), 1);
    assert_eq!(snap["watchLater"][0]["workId"], 123456);

    let dst = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    dst.save_account_session(29371886, "Alice", "alice", "atk", "rtk")
        .unwrap();
    dst.apply_merged_sync_snapshot(&snap).unwrap();
    let listed = dst
        .try_dispatch("watch_later.list", &json!({ "accountId": 29371886 }))
        .unwrap()
        .unwrap();
    assert_eq!(listed["data"].as_array().unwrap().len(), 1);
    assert_eq!(listed["data"][0]["workId"], 123456);
}

#[test]
fn cloud_sync_deletion_propagates_without_resurrection() {
    let engine = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    engine
        .save_account_session(29371886, "Alice", "alice", "atk", "rtk")
        .unwrap();
    engine
        .try_dispatch(
            "search.presets.save",
            &json!({ "id": "p_del", "name": "Temp", "query": "sky" }),
        )
        .unwrap();
    engine
        .try_dispatch(
            "watch_later.add",
            &json!({ "accountId": 29371886, "workId": 777, "workType": "illust", "title": "T" }),
        )
        .unwrap();
    engine
        .try_dispatch("mute.tag.add", &json!({ "tag": "spoiler" }))
        .unwrap();
    engine
        .try_dispatch("tags.favorites.toggle", &json!({ "tag": "landscape" }))
        .unwrap();
    engine
        .try_dispatch(
            "history.record",
            &json!({ "workId": 888, "workType": "illust", "title": "Old" }),
        )
        .unwrap();

    let empty_merged = json!({
        "version": 2,
        "timestamp": 9000,
        "settings": {},
        "searchPresets": [],
        "searchHistory": [],
        "favoriteTags": [],
        "history": [],
        "watchLater": [],
        "mutes": { "tags": [], "users": [], "works": [] },
        "collections": { "pools": [], "sourceBookmarks": [] }
    });
    engine.apply_merged_sync_snapshot(&empty_merged).unwrap();

    let (_, _, after_json) = engine.load_sync_state().unwrap();
    let after: Value = serde_json::from_str(&after_json).unwrap();
    assert!(after["searchPresets"].as_array().unwrap().is_empty());
    assert!(after["watchLater"].as_array().unwrap().is_empty());
    assert!(after["mutes"]["tags"].as_array().unwrap().is_empty());
    assert!(after["favoriteTags"].as_array().unwrap().is_empty());
    assert!(after["history"].as_array().unwrap().is_empty());
}

#[test]
fn build_cmp_envelope_preserves_collections_pools_and_bookmarks() {
    let merged = json!({
        "version": 2,
        "timestamp": 5000,
        "collections": {
            "pools": [{
                "poolId": "pool_1",
                "name": "Danbooru Sky",
                "sourceId": "danbooru",
                "seedQuery": "sky",
                "maxRating": "sensitive",
                "maxPagesPerRun": 10,
                "maxArtworks": 1000,
                "status": "IDLE",
                "createdAt": 1000,
                "updatedAt": 2000
            }],
            "sourceBookmarks": [{
                "canonicalKey": "danbooru:42",
                "sourceId": "danbooru",
                "nativeId": "42",
                "title": "Blue Sky",
                "authorName": "Artist",
                "previewUrl": "https://img/42.jpg",
                "savedAt": 3000
            }]
        }
    });
    let env = crate::ptilo_compat_sync::build_cmp_sync_envelope_value(&merged, None, 5000);
    assert_eq!(env["collections"]["pools"][0]["poolId"], "pool_1");
    assert_eq!(env["collections"]["sourceBookmarks"][0]["canonicalKey"], "danbooru:42");
    let norm = crate::ptilo_compat_sync::normalize_remote_snapshot(&env, 6000);
    assert_eq!(norm["collections"]["pools"][0]["poolId"], "pool_1");
    assert_eq!(norm["collections"]["sourceBookmarks"][0]["canonicalKey"], "danbooru:42");
}
