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
    assert_eq!(
        outcome.merged_snapshot["searchPresets"]
            .as_array()
            .unwrap()
            .len(),
        1
    );
    assert_eq!(
        outcome.merged_snapshot["searchHistory"]
            .as_array()
            .unwrap()
            .len(),
        3
    );
    assert_eq!(
        outcome.merged_snapshot["history"].as_array().unwrap().len(),
        1
    );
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
    assert!(
        out.merged_snapshot["settings"]
            .get("cloudSync.syncIncludeHistory")
            .is_none()
    );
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
        tag_dictionary: true,
        emoji_reactions: true,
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
    // 收藏标签导出保留墓碑以传播删除：断言不存在存活标签。
    assert!(
        after["favoriteTags"]
            .as_array()
            .unwrap()
            .iter()
            .all(|t| t["deleted"].as_bool() == Some(true))
    );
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
    assert_eq!(
        env["collections"]["sourceBookmarks"][0]["canonicalKey"],
        "danbooru:42"
    );
    let norm = crate::ptilo_compat_sync::normalize_remote_snapshot(&env, 6000);
    assert_eq!(norm["collections"]["pools"][0]["poolId"], "pool_1");
    assert_eq!(
        norm["collections"]["sourceBookmarks"][0]["canonicalKey"],
        "danbooru:42"
    );
}

#[test]
fn lww_per_key_merge_preserves_newer_local_setting_even_when_remote_snapshot_is_newer() {
    let local = json!({
        "timestamp": 2000,
        "settings": {
            "browsing.feedLayout": "double",
            "appearance.theme": "light"
        },
        "settingsUpdatedAt": {
            "browsing.feedLayout": 5000,
            "appearance.theme": 1000
        }
    });
    let remote = json!({
        "timestamp": 6000,
        "settings": {
            "browsing.feedLayout": "single",
            "appearance.theme": "dark"
        },
        "settingsUpdatedAt": {
            "browsing.feedLayout": 1500,
            "appearance.theme": 6000
        }
    });

    let out = merge_sync_snapshots(
        None,
        &local,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        7000,
    );
    // Per-key LWWReg: local's feedLayout (5000 > 1500) wins, remote's theme (6000 > 1000) wins!
    assert_eq!(
        out.merged_snapshot["settings"]["browsing.feedLayout"],
        "double"
    );
    assert_eq!(out.merged_snapshot["settings"]["appearance.theme"], "dark");
    assert_eq!(
        out.merged_snapshot["settingsUpdatedAt"]["browsing.feedLayout"],
        5000
    );
    assert_eq!(
        out.merged_snapshot["settingsUpdatedAt"]["appearance.theme"],
        6000
    );
}

#[test]
fn in_flight_local_edits_during_sync_are_preserved_and_flagged_dirty() {
    let engine = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    engine
        .save_account_session(29371886, "Alice", "alice", "atk", "rtk")
        .unwrap();
    engine
        .try_dispatch(
            "settings.set",
            &json!({ "key": "browsing.feedLayout", "value": "single" }),
        )
        .unwrap();
    engine
        .try_dispatch(
            "watch_later.add",
            &json!({ "accountId": 29371886, "workId": 100, "workType": "illust", "title": "Base" }),
        )
        .unwrap();

    // 1. Capture local state before sync network round-trip starts
    let (_, _, captured_json) = engine.load_sync_state().unwrap();
    let captured: Value = serde_json::from_str(&captured_json).unwrap();

    // 2. While sync is in flight, user changes feedLayout -> "double" and adds watchLater workId 999
    engine
        .try_dispatch(
            "settings.set",
            &json!({ "key": "browsing.feedLayout", "value": "double" }),
        )
        .unwrap();
    engine
        .try_dispatch(
            "watch_later.add",
            &json!({ "accountId": 29371886, "workId": 999, "workType": "illust", "title": "JustAdded" }),
        )
        .unwrap();

    // 3. Cloud sync finishes with a merged snapshot that has remote's "compact" feedLayout,
    //    remote's theme="dark", and remote's watchLater [100, 200] (without 999).
    let merged_from_cloud = json!({
        "version": 2,
        "timestamp": 8000,
        "settings": {
            "browsing.feedLayout": "compact",
            "appearance.theme": "dark"
        },
        "settingsUpdatedAt": {
            "browsing.feedLayout": 7500,
            "appearance.theme": 7500
        },
        "watchLater": [
            { "workId": 100, "workType": "illust", "title": "Base", "authorName": "", "coverUrl": "", "addedAt": 1000 },
            { "workId": 200, "workType": "illust", "title": "FromRemote", "authorName": "", "coverUrl": "", "addedAt": 7500 }
        ]
    });

    let report = engine
        .apply_merged_sync_snapshot_guarded(&captured, &merged_from_cloud)
        .unwrap();
    assert!(report.local_dirty_during_sync);

    // Local in-flight setting edit MUST be preserved, while non-conflicting remote setting is applied
    let layout = engine
        .try_dispatch("settings.get", &json!({ "key": "browsing.feedLayout" }))
        .unwrap()
        .unwrap();
    assert_eq!(layout["data"]["value"], "double");
    let theme = engine
        .try_dispatch("settings.get", &json!({ "key": "appearance.theme" }))
        .unwrap()
        .unwrap();
    assert_eq!(theme["data"]["value"], "dark");

    // Local in-flight watchLater 999 MUST NOT be pruned, and remote 200 MUST be merged in
    let wl = engine
        .try_dispatch("watch_later.list", &json!({ "accountId": 29371886 }))
        .unwrap()
        .unwrap();
    let ids: std::collections::BTreeSet<i64> = wl["data"]
        .as_array()
        .unwrap()
        .iter()
        .filter_map(|v| v["workId"].as_i64())
        .collect();
    assert!(ids.contains(&100));
    assert!(ids.contains(&200));
    assert!(ids.contains(&999));

    // Saved base must NOT have overwritten feedLayout with "double" or "compact", so next sync pushes "double"
    let base: Value =
        serde_json::from_str(&engine.load_sync_base_snapshot().unwrap().unwrap()).unwrap();
    assert_eq!(base["settings"]["browsing.feedLayout"], "single");
}

#[test]
fn remote_overwrite_of_local_setting_is_reported_but_in_flight_edit_is_not() {
    let engine = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    engine
        .try_dispatch(
            "settings.set",
            &json!({ "key": "appearance.theme", "value": "light" }),
        )
        .unwrap();
    engine
        .try_dispatch(
            "settings.set",
            &json!({ "key": "browsing.feedLayout", "value": "single" }),
        )
        .unwrap();
    let (_, _, captured_json) = engine.load_sync_state().unwrap();
    let captured: Value = serde_json::from_str(&captured_json).unwrap();
    // In-flight local edit must be preserved, so it is not an overwrite.
    engine
        .try_dispatch(
            "settings.set",
            &json!({ "key": "browsing.feedLayout", "value": "double" }),
        )
        .unwrap();
    let merged = json!({
        "version": 2,
        "timestamp": 8000,
        "settings": { "appearance.theme": "dark", "browsing.feedLayout": "compact" },
        "settingsUpdatedAt": { "appearance.theme": 7500, "browsing.feedLayout": 7500 }
    });
    let report = engine
        .apply_merged_sync_snapshot_guarded(&captured, &merged)
        .unwrap();
    assert!(report.local_dirty_during_sync);
    assert_eq!(
        report.overwritten_settings,
        vec![(
            "appearance.theme".to_string(),
            "light".to_string(),
            "dark".to_string()
        )]
    );
}

#[test]
fn hlc_clock_skew_protection_keeps_subsequent_local_writes_ahead_of_remote() {
    let engine = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    let remote_ahead_ms = engine.clock_now_ms() + 60_000; // Remote device clock is 60s ahead
    engine.observe_remote_sync_timestamp(remote_ahead_ms);

    engine
        .try_dispatch(
            "settings.set",
            &json!({ "key": "browsing.feedLayout", "value": "double" }),
        )
        .unwrap();
    let (_, _, snap_json) = engine.load_sync_state().unwrap();
    let snap: Value = serde_json::from_str(&snap_json).unwrap();
    let local_key_ts = snap["settingsUpdatedAt"]["browsing.feedLayout"]
        .as_i64()
        .unwrap();
    assert!(
        local_key_ts >= remote_ahead_ms,
        "local HLC write timestamp ({local_key_ts}) must advance past skewed remote ({remote_ahead_ms})"
    );
}

#[test]
fn phase2_ten_domains_snapshot_roundtrip_merge_and_flags() {
    let src = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    src.save_account_session(29371886, "Alice", "alice", "atk", "rtk")
        .unwrap();

    let seeded = json!({
        "version": 2,
        "timestamp": 1000,
        "settings": {},
        "workspaces": {
            "activeWorkspaceId": "ws_1",
            "workspaces": [{ "id": "ws_1", "name": "Default", "updatedAt": 1000 }]
        },
        "feedProgress": {
            "checkpoints": [{ "accountId": 29371886, "streamKey": "following", "payloadJson": "{\"page\":3}", "updatedAt": 1000 }],
            "tombstones": []
        },
        "keeps": {
            "accountKeeps": [{ "accountId": 29371886, "sourceId": "pixiv", "nativeId": "111", "createdAt": 1000 }],
            "multiSourceKeeps": [{ "canonicalKey": "danbooru:222", "sourceId": "danbooru", "nativeId": "222", "createdAt": 1000 }]
        },
        "subscriptions": [{
            "id": "sub_1",
            "name": "Blue Sky",
            "kind": "tag",
            "query": "sky",
            "sourceIdsJson": "[\"pixiv\"]",
            "cadenceMode": "auto",
            "effectiveIntervalMinutes": 60,
            "paused": false,
            "lastCheckedAt": 1000,
            "lastNewCount": 2,
            "unreadNewCount": 2,
            "totalDiscoveredCount": 10,
            "totalKeptCount": 1,
            "seenKeysJson": "[]",
            "consecutiveFailures": 0,
            "lastError": null,
            "createdAt": 900
        }],
        "readerArchive": {
            "progress": [{ "accountId": 29371886, "workKey": "novel:99", "workType": "novel", "position": 120, "total": 500, "chapterIndex": 1, "scrollRatio": 0.24, "updatedAt": 1000 }],
            "bookmarks": [{ "accountId": 29371886, "workKey": "novel:99", "bookmarkId": "bm_1", "label": "Ch2", "position": 120, "excerpt": "hello", "createdAt": 1000 }]
        },
        "workspaceBubbles": {
            "29371886": { "bubbles": [{ "id": "b1", "title": "Search" }], "updatedAt": 1000 }
        },
        "discoveryProfile": {
            "tagWeights": { "sky": 1.5 },
            "artistWeights": { "42": 2.0 },
            "dismissedArtworkKeys": ["pixiv:77"],
            "updatedAt": 1000
        },
        "providerVisibility": [{
            "providerId": "danbooru",
            "entryMode": "visible",
            "historyMode": "record",
            "updatedAt": 1000
        }],
        "feedLayouts": {
            "layouts": { "home": { "value": "waterfall", "updatedAt": 1000 } },
            "mediaFilters": { "home": { "value": "illust", "updatedAt": 1000 } }
        },
        "presetInspector": [{
            "presetId": "p_1",
            "snapshotIds": ["s1"],
            "readIds": ["r1"],
            "resetWatermarkMs": 500,
            "updatedAt": 1000
        }]
    });
    src.apply_merged_sync_snapshot(&seeded).unwrap();
    let (_, _, snap_json) = src.load_sync_state().unwrap();
    let snap: Value = serde_json::from_str(&snap_json).unwrap();
    assert_eq!(snap["workspaces"]["activeWorkspaceId"], "ws_1");
    assert_eq!(
        snap["feedProgress"]["checkpoints"][0]["streamKey"],
        "following"
    );
    assert_eq!(snap["keeps"]["accountKeeps"][0]["nativeId"], "111");
    assert_eq!(snap["subscriptions"][0]["id"], "sub_1");
    assert_eq!(snap["readerArchive"]["progress"][0]["workKey"], "novel:99");
    assert_eq!(snap["workspaceBubbles"]["29371886"]["updatedAt"], 1000);
    assert_eq!(
        snap["discoveryProfile"]["dismissedArtworkKeys"][0],
        "pixiv:77"
    );
    assert_eq!(snap["providerVisibility"][0]["providerId"], "danbooru");
    assert_eq!(snap["feedLayouts"]["layouts"]["home"]["value"], "waterfall");
    assert_eq!(snap["presetInspector"][0]["presetId"], "p_1");

    // 3-way merge combines local & remote additions across new domains
    let remote = json!({
        "version": 2,
        "timestamp": 2000,
        "settings": {},
        "workspaces": {
            "activeWorkspaceId": "ws_2",
            "workspaces": [
                { "id": "ws_1", "name": "Default", "updatedAt": 1000 },
                { "id": "ws_2", "name": "Manga", "updatedAt": 2000 }
            ]
        },
        "subscriptions": [{
            "id": "sub_2",
            "name": "Night",
            "kind": "tag",
            "query": "night",
            "sourceIdsJson": "[\"pixiv\"]",
            "cadenceMode": "auto",
            "effectiveIntervalMinutes": 60,
            "paused": false,
            "lastCheckedAt": 2000,
            "lastNewCount": 0,
            "unreadNewCount": 0,
            "totalDiscoveredCount": 0,
            "totalKeptCount": 0,
            "seenKeysJson": "[]",
            "consecutiveFailures": 0,
            "lastError": null,
            "createdAt": 2000
        }],
        "discoveryProfile": {
            "tagWeights": { "night": 2.0 },
            "artistWeights": {},
            "dismissedArtworkKeys": ["pixiv:88"],
            "updatedAt": 2000
        }
    });
    let merged = merge_sync_snapshots(
        None,
        &snap,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        3000,
    );
    assert_eq!(
        merged.merged_snapshot["workspaces"]["activeWorkspaceId"],
        "ws_2"
    );
    assert_eq!(
        merged.merged_snapshot["workspaces"]["workspaces"]
            .as_array()
            .unwrap()
            .len(),
        2
    );
    let sub_ids: std::collections::BTreeSet<&str> = merged.merged_snapshot["subscriptions"]
        .as_array()
        .unwrap()
        .iter()
        .filter_map(|v| v["id"].as_str())
        .collect();
    assert!(sub_ids.contains("sub_1") && sub_ids.contains("sub_2"));
    assert_eq!(
        merged.merged_snapshot["discoveryProfile"]["dismissedArtworkKeys"],
        json!(["pixiv:77", "pixiv:88"])
    );

    // Flags gating strips disabled domains from merged_snapshot but preserves remote on wire
    let flags = crate::sync_backup_domains::SyncIncludeFlags {
        settings: false,
        search_presets: false,
        history: false,
        watch_later: true,
        mutes: true,
        collections: false,
        tag_dictionary: true,
        emoji_reactions: true,
        widget_layouts: true,
        downloads_in_zip: false,
        account: false,
    };
    let (flagged_out, wire) = merge_sync_snapshots_with_flags(
        None,
        &snap,
        Some(&remote),
        SyncConflictPolicy::PreferLocal,
        flags,
        4000,
    );
    assert!(flagged_out.merged_snapshot.get("workspaces").is_none());
    assert!(flagged_out.merged_snapshot.get("subscriptions").is_none());
    assert!(flagged_out.merged_snapshot.get("readerArchive").is_none());
    assert_eq!(wire["workspaces"]["activeWorkspaceId"], "ws_2");
    assert_eq!(wire["subscriptions"][0]["id"], "sub_2");
}

#[test]
fn pinned_authors_three_way_merge_dedups_sorts_and_caps_at_60() {
    let base_list: Vec<Value> = (1..=30)
        .map(|i| json!({ "userId": i, "name": format!("U{i}"), "pinnedAt": i * 10 }))
        .collect();
    let mut local_list = base_list.clone();
    for i in 31..=50 {
        local_list.push(json!({ "userId": i, "name": format!("U{i}"), "pinnedAt": i * 100 }));
    }
    let mut remote_list = base_list.clone();
    for i in 51..=75 {
        remote_list.push(json!({ "userId": i, "name": format!("U{i}"), "pinnedAt": i * 100 }));
    }
    // Update user 1 on remote with newer pinnedAt
    remote_list[0] = json!({ "userId": 1, "name": "U1-new", "pinnedAt": 999999 });

    let base = json!({
        "timestamp": 100,
        "settings": { "bookmark.pinnedAuthors": serde_json::to_string(&base_list).unwrap() }
    });
    let local = json!({
        "timestamp": 200,
        "settings": { "bookmark.pinnedAuthors": serde_json::to_string(&local_list).unwrap() }
    });
    let remote = json!({
        "timestamp": 250,
        "settings": { "bookmark.pinnedAuthors": serde_json::to_string(&remote_list).unwrap() }
    });

    let out = merge_sync_snapshots(
        Some(&base),
        &local,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        300,
    );
    let merged_str = out.merged_snapshot["settings"]["bookmark.pinnedAuthors"]
        .as_str()
        .unwrap();
    let merged_arr: Vec<Value> = serde_json::from_str(merged_str).unwrap();
    assert_eq!(merged_arr.len(), 60);
    assert_eq!(merged_arr[0]["userId"], 1);
    assert_eq!(merged_arr[0]["pinnedAt"], 999999);
    // Descending order by pinnedAt
    assert!(
        merged_arr[1]["pinnedAt"].as_i64().unwrap() >= merged_arr[59]["pinnedAt"].as_i64().unwrap()
    );
}

#[test]
fn widget_boards_custom_height_dp_and_extra_fields_survive_sync_apply_and_cmp_roundtrip() {
    let engine = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();

    // 1. Seed initial synced state (base == remote == local, without customHeightDp)
    let initial_boards = json!({
        "widgetBoards": {
            "me": {
                "items": [
                    { "id": "me_library", "cols": 2, "rows": 2, "visible": true, "surfaceStyle": "ambient" }
                ]
            }
        }
    });
    engine
        .try_dispatch(
            "sync.widget_boards.import",
            &json!({ "json": initial_boards.to_string() }),
        )
        .unwrap();
    let (_, _, base_json) = engine.load_sync_state().unwrap();
    let base_val: Value = serde_json::from_str(&base_json).unwrap();
    engine
        .apply_merged_sync_snapshot_guarded(&base_val, &base_val)
        .unwrap();

    // 2. User sets customHeightDp = 280.0 (and an extra future field) locally
    let edited_boards = json!({
        "widgetBoards": {
            "me": {
                "items": [
                    {
                        "id": "me_library",
                        "cols": 2,
                        "rows": 2,
                        "visible": true,
                        "surfaceStyle": "ambient",
                        "customHeightDp": 280.0,
                        "autoHeightMode": "manual"
                    }
                ]
            }
        }
    });
    engine
        .try_dispatch(
            "sync.widget_boards.import",
            &json!({ "json": edited_boards.to_string() }),
        )
        .unwrap();

    // 3. Manual sync (MERGE_THREE_WAY) against unchanged remote -> MUST PUSH and preserve customHeightDp
    let (_, _, captured_json) = engine.load_sync_state().unwrap();
    let captured_local: Value = serde_json::from_str(&captured_json).unwrap();
    let stored_base: Value =
        serde_json::from_str(&engine.load_sync_base_snapshot().unwrap().unwrap()).unwrap();
    let out = merge_sync_snapshots(
        Some(&stored_base),
        &captured_local,
        Some(&base_val),
        SyncConflictPolicy::MergeThreeWay,
        engine.clock_now_ms(),
    );
    assert_eq!(out.direction, "PUSH");
    assert_eq!(
        out.merged_snapshot["widgetBoards"]["widgetBoards"]["me"]["items"][0]["customHeightDp"],
        json!(280.0)
    );

    // 4. Apply merged snapshot back to SQLite (exactly what sync.now does) & verify customHeightDp survives
    let report = engine
        .apply_merged_sync_snapshot_guarded(&captured_local, &out.merged_snapshot)
        .unwrap();
    assert!(!report.local_dirty_during_sync);

    let exported = engine
        .try_dispatch("sync.widget_boards.export", &json!({}))
        .unwrap()
        .unwrap();
    let exported_val: Value =
        serde_json::from_str(exported["data"]["json"].as_str().unwrap()).unwrap();
    let item = &exported_val["widgetBoards"]["me"]["items"][0];
    assert_eq!(item["customHeightDp"], json!(280.0));
    assert_eq!(item["autoHeightMode"], json!("manual"));

    // 5. CMP v4 envelope roundtrip & subsequent startup auto-sync MUST be NO_OP and keep customHeightDp
    let cmp_env = crate::ptilo_compat_sync::build_cmp_sync_envelope_value(
        &out.merged_snapshot,
        None,
        engine.clock_now_ms(),
    );
    let remote_after_push =
        crate::ptilo_compat_sync::normalize_remote_snapshot(&cmp_env, engine.clock_now_ms());
    assert_eq!(
        remote_after_push["widgetBoards"]["widgetBoards"]["me"]["items"][0]["customHeightDp"],
        json!(280.0)
    );

    let (_, _, next_local_json) = engine.load_sync_state().unwrap();
    let next_local: Value = serde_json::from_str(&next_local_json).unwrap();
    let next_base: Value =
        serde_json::from_str(&engine.load_sync_base_snapshot().unwrap().unwrap()).unwrap();
    let startup_out = merge_sync_snapshots(
        Some(&next_base),
        &next_local,
        Some(&remote_after_push),
        SyncConflictPolicy::MergeThreeWay,
        engine.clock_now_ms(),
    );
    assert_eq!(startup_out.direction, "NO_OP");
    assert_eq!(
        startup_out.merged_snapshot["widgetBoards"]["widgetBoards"]["me"]["items"][0]["customHeightDp"],
        json!(280.0)
    );
}

#[test]
fn widget_boards_clearing_custom_height_to_auto_survives_three_way_merge() {
    let base = json!({
        "timestamp": 1000,
        "settings": {},
        "widgetBoardsUpdatedAt": 1000,
        "widgetBoards": {
            "widgetBoards": {
                "me": {
                    "items": [
                        { "id": "me_library", "cols": 2, "rows": 2, "visible": true, "customHeightDp": 280.0 }
                    ]
                }
            }
        }
    });
    // User clicks "恢复自动高度" locally (customHeightDp removed)
    let local = json!({
        "timestamp": 2000,
        "settings": {},
        "widgetBoardsUpdatedAt": 2000,
        "widgetBoards": {
            "widgetBoards": {
                "me": {
                    "items": [
                        { "id": "me_library", "cols": 2, "rows": 2, "visible": true }
                    ]
                }
            }
        }
    });
    // Remote still has old customHeightDp, AND remote edited another field (surfaceStyle)
    let remote = json!({
        "timestamp": 2500,
        "settings": {},
        "widgetBoardsUpdatedAt": 2500,
        "widgetBoards": {
            "widgetBoards": {
                "me": {
                    "items": [
                        { "id": "me_library", "cols": 2, "rows": 2, "visible": true, "customHeightDp": 280.0, "surfaceStyle": "glass" }
                    ]
                }
            }
        }
    });

    let out = merge_sync_snapshots(
        Some(&base),
        &local,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        3000,
    );
    assert_eq!(out.direction, "MERGE");
    assert_eq!(out.conflicts_resolved, 0);
    let item = &out.merged_snapshot["widgetBoards"]["widgetBoards"]["me"]["items"][0];
    assert!(
        item.get("customHeightDp").is_none(),
        "local clearing of customHeightDp (auto-height) must not be overwritten by remote"
    );
    assert_eq!(item["surfaceStyle"], json!("glass"));
}

#[test]
fn widget_boards_three_way_merge_combines_edits_across_boards_items_and_fields() {
    let base = json!({
        "timestamp": 1000,
        "settings": {},
        "widgetBoardsUpdatedAt": 1000,
        "widgetBoards": {
            "widgetBoards": {
                "me": {
                    "items": [
                        { "id": "me_library", "cols": 2, "rows": 2, "visible": true },
                        { "id": "me_stats", "cols": 2, "rows": 1, "visible": true }
                    ]
                },
                "search": {
                    "items": [
                        { "id": "search_bar", "cols": 4, "rows": 1, "visible": true }
                    ]
                }
            }
        }
    });
    // Device A (local): adjusts customHeightDp on me_library
    let local = json!({
        "timestamp": 2000,
        "settings": {},
        "widgetBoardsUpdatedAt": 2000,
        "widgetBoards": {
            "widgetBoards": {
                "me": {
                    "items": [
                        { "id": "me_library", "cols": 2, "rows": 2, "visible": true, "customHeightDp": 320.0 },
                        { "id": "me_stats", "cols": 2, "rows": 1, "visible": true }
                    ]
                },
                "search": {
                    "items": [
                        { "id": "search_bar", "cols": 4, "rows": 1, "visible": true }
                    ]
                }
            }
        }
    });
    // Device B (remote): changes me_library surfaceStyle, me_stats cols, and search_bar customHeightDp
    let remote = json!({
        "timestamp": 2500,
        "settings": {},
        "widgetBoardsUpdatedAt": 2500,
        "widgetBoards": {
            "widgetBoards": {
                "me": {
                    "items": [
                        { "id": "me_library", "cols": 2, "rows": 2, "visible": true, "surfaceStyle": "glass" },
                        { "id": "me_stats", "cols": 4, "rows": 1, "visible": true }
                    ]
                },
                "search": {
                    "items": [
                        { "id": "search_bar", "cols": 4, "rows": 1, "visible": true, "customHeightDp": 180.0 }
                    ]
                }
            }
        }
    });

    let out = merge_sync_snapshots(
        Some(&base),
        &local,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        3000,
    );
    assert_eq!(out.direction, "MERGE");
    assert_eq!(out.conflicts_resolved, 0);
    let me_items = out.merged_snapshot["widgetBoards"]["widgetBoards"]["me"]["items"]
        .as_array()
        .unwrap();
    assert_eq!(me_items[0]["id"], "me_library");
    assert_eq!(me_items[0]["customHeightDp"], json!(320.0));
    assert_eq!(me_items[0]["surfaceStyle"], json!("glass"));
    assert_eq!(me_items[1]["id"], "me_stats");
    assert_eq!(me_items[1]["cols"], json!(4));
    let search_items = out.merged_snapshot["widgetBoards"]["widgetBoards"]["search"]["items"]
        .as_array()
        .unwrap();
    assert_eq!(search_items[0]["customHeightDp"], json!(180.0));
}

#[test]
fn widget_boards_wrapper_shape_differences_do_not_trigger_false_conflicts() {
    let local = json!({
        "timestamp": 2000,
        "settings": {},
        "widgetBoards": {
            "widgetBoards": {
                "me": {
                    "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true, "customHeightDp": 240.0 }]
                }
            }
        }
    });
    let remote = json!({
        "timestamp": 1000,
        "settings": {},
        "widgetBoards": {
            "me": {
                "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true, "customHeightDp": 240 }]
            }
        }
    });
    let out = merge_sync_snapshots(
        None,
        &local,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        3000,
    );
    assert_eq!(out.direction, "NO_OP");
    assert_eq!(out.conflicts_resolved, 0);
}

#[test]
fn remote_max_ts_captures_skewed_remote_key_and_board_timestamps() {
    let local = json!({ "timestamp": 1000, "settings": {} });
    let remote = json!({
        "timestamp": 1500,
        "settings": { "a": "1" },
        "settingsUpdatedAt": { "a": 5000 },
        "widgetBoardsUpdatedAt": 7500
    });
    let out = merge_sync_snapshots(
        None,
        &local,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        2000,
    );
    assert_eq!(out.remote_max_ts, 7500);
}

#[test]
fn full_domain_lossless_roundtrip_and_second_sync_is_noop() {
    let engine = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    engine
        .save_account_session(29371886, "Alice", "alice", "atk", "rtk")
        .unwrap();

    // 1. Nested settings (including contextMenu.layout.* & cards.thumbnailBar.*)
    for (k, v) in [
        ("appearance.appTheme", "amoled"),
        ("cards.thumbnailBar.enabled", "true"),
        (
            "contextMenu.layout.ptilo_detail_more",
            r#"["save","share"]"#,
        ),
    ] {
        engine
            .try_dispatch("settings.set", &json!({ "key": k, "value": v }))
            .unwrap();
    }

    // 2. Widget boards with customHeightDp & visual fields
    let boards = json!({
        "widgetBoards": {
            "me": {
                "items": [{
                    "id": "me_library",
                    "cols": 2,
                    "rows": 2,
                    "visible": true,
                    "customHeightDp": 264.0,
                    "surfaceStyle": "ambient",
                    "chromeMode": "minimal",
                    "shapeToken": "squircle",
                    "groupId": "grp_main"
                }]
            }
        }
    });
    engine
        .try_dispatch(
            "sync.widget_boards.import",
            &json!({ "json": boards.to_string() }),
        )
        .unwrap();

    // 3. Search presets with sortOrder, startDate, endDate, lastCheckedAt, updatedAt
    engine
        .try_dispatch(
            "search.presets.save",
            &json!({
                "id": "p_roundtrip",
                "name": "Roundtrip Preset",
                "query": "landscape 5000users入り",
                "sort": "popular_desc",
                "searchTarget": "partial_match_for_tags",
                "aiFilter": "hide_ai",
                "r18Filter": "safe_only",
                "startDate": "2026-01-01",
                "endDate": "2026-12-31",
                "sortOrder": 3
            }),
        )
        .unwrap();

    // 4. Browse history with pageCount = 7
    engine
        .try_dispatch(
            "history.add",
            &json!({
                "workId": 424242,
                "workType": "manga",
                "title": "Seven Page Manga",
                "authorId": 77,
                "authorName": "Mangaka",
                "coverUrl": "https://img/424242.jpg",
                "pageCount": 7,
                "tags": ["manga", "sky"]
            }),
        )
        .unwrap();

    // 5. Watch later, mutes, favorite tags
    engine
        .try_dispatch(
            "watch_later.add",
            &json!({ "accountId": 29371886, "workId": 9001, "workType": "illust", "title": "WL" }),
        )
        .unwrap();
    engine
        .try_dispatch("mute.tag.add", &json!({ "tag": "spoilers" }))
        .unwrap();
    engine
        .try_dispatch("tags.favorites.toggle", &json!({ "tag": "watercolor" }))
        .unwrap();

    // Export -> CMP v4 envelope -> gzip -> decode -> normalize -> merge -> apply
    let (_, _, local_json) = engine.load_sync_state().unwrap();
    let local_snap: Value = serde_json::from_str(&local_json).unwrap();
    let now = engine.clock_now_ms();
    let cmp_env = crate::ptilo_compat_sync::build_cmp_sync_envelope_value(&local_snap, None, now);
    let gz = crate::ptilo_compat_sync::encode_gzip_json(&cmp_env).unwrap();
    let decoded = crate::ptilo_compat_sync::decode_maybe_gzip_json(&gz).unwrap();
    let remote_norm = crate::ptilo_compat_sync::normalize_remote_snapshot(&decoded, now);

    // Verify zero field loss across CMP wire round-trip
    assert!(settings_value_eq(
        remote_norm["settings"].get("contextMenu.layout.ptilo_detail_more"),
        Some(&json!(r#"["save","share"]"#))
    ));
    assert_eq!(
        remote_norm["widgetBoards"]["widgetBoards"]["me"]["items"][0]["customHeightDp"],
        json!(264.0)
    );
    assert_eq!(
        remote_norm["widgetBoards"]["widgetBoards"]["me"]["items"][0]["groupId"],
        json!("grp_main")
    );
    assert_eq!(remote_norm["history"][0]["pageCount"], json!(7));
    assert_eq!(remote_norm["searchPresets"][0]["sortOrder"], json!(3));
    assert_eq!(
        remote_norm["searchPresets"][0]["startDate"],
        json!("2026-01-01")
    );
    assert_eq!(
        remote_norm["searchPresets"][0]["endDate"],
        json!("2026-12-31")
    );

    // First sync sets base; immediate second sync against same remote MUST be NO_OP
    let out1 = merge_sync_snapshots(
        None,
        &local_snap,
        Some(&remote_norm),
        SyncConflictPolicy::MergeThreeWay,
        now + 10,
    );
    engine
        .apply_merged_sync_snapshot_guarded(&local_snap, &out1.merged_snapshot)
        .unwrap();

    let (_, _, local_after_json) = engine.load_sync_state().unwrap();
    let local_after: Value = serde_json::from_str(&local_after_json).unwrap();
    let base_after: Value =
        serde_json::from_str(&engine.load_sync_base_snapshot().unwrap().unwrap()).unwrap();
    let out2 = merge_sync_snapshots(
        Some(&base_after),
        &local_after,
        Some(&remote_norm),
        SyncConflictPolicy::MergeThreeWay,
        now + 20,
    );
    let mut diff_keys = Vec::new();
    for k in [
        "settings",
        "widgetBoards",
        "searchPresets",
        "searchHistory",
        "favoriteTags",
        "history",
        "watchLater",
        "mutes",
    ] {
        if local_after.get(k) != remote_norm.get(k) {
            diff_keys.push(format!(
                "{k}: local={:?} remote={:?}",
                local_after.get(k),
                remote_norm.get(k)
            ));
        }
    }
    assert_eq!(
        out2.direction, "NO_OP",
        "second sync after lossless round-trip must be NO_OP (local_changed={}, remote_changed={}) diffs={:?}",
        out2.local_changed, out2.remote_changed, diff_keys
    );
}

#[test]
fn insurance1_pre_sync_backup_and_rollback_restores_local_and_pushes_on_next_sync() {
    let engine = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    engine
        .try_dispatch(
            "settings.set",
            &json!({ "key": "appearance.appTheme", "value": "local_dark" }),
        )
        .unwrap();
    let local_boards = json!({
        "widgetBoards": {
            "me": {
                "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true, "customHeightDp": 310.0 }]
            }
        }
    });
    engine
        .try_dispatch(
            "sync.widget_boards.import",
            &json!({ "json": local_boards.to_string() }),
        )
        .unwrap();

    let (_, _, captured_json) = engine.load_sync_state().unwrap();
    let captured_local: Value = serde_json::from_str(&captured_json).unwrap();

    // Simulate a remote overwrite (e.g. PREFER_REMOTE) replacing local theme & widget height
    let remote_overwrite = json!({
        "version": 2,
        "timestamp": engine.clock_now_ms() + 100,
        "settings": { "appearance.appTheme": "remote_light" },
        "settingsUpdatedAt": { "appearance.appTheme": engine.clock_now_ms() + 100 },
        "widgetBoards": {
            "widgetBoards": {
                "me": {
                    "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true }]
                }
            }
        },
        "widgetBoardsUpdatedAt": engine.clock_now_ms() + 100
    });
    engine
        .apply_merged_sync_snapshot_guarded(&captured_local, &remote_overwrite)
        .unwrap();

    // Verify backup was automatically recorded
    let backups = engine
        .try_dispatch("sync.backups.list", &json!({}))
        .unwrap()
        .unwrap();
    let list = backups["data"].as_array().unwrap();
    assert_eq!(list.len(), 1);
    let backup_id = list[0]["id"].as_str().unwrap().to_string();

    // Roll back to pre-sync snapshot
    let restored = engine
        .try_dispatch("sync.backups.restore", &json!({ "id": backup_id }))
        .unwrap()
        .unwrap();
    assert_eq!(restored["data"]["restored"], json!(true));

    // Confirm local values are 100% restored
    let theme = engine
        .try_dispatch("settings.get", &json!({ "key": "appearance.appTheme" }))
        .unwrap()
        .unwrap();
    assert_eq!(theme["data"]["value"], json!("local_dark"));
    let exported = engine
        .try_dispatch("sync.widget_boards.export", &json!({}))
        .unwrap()
        .unwrap();
    let exported_val: Value =
        serde_json::from_str(exported["data"]["json"].as_str().unwrap()).unwrap();
    assert_eq!(
        exported_val["widgetBoards"]["me"]["items"][0]["customHeightDp"],
        json!(310.0)
    );

    // Next 3-way sync against the same remote MUST PUSH the restored local state (not re-overwrite)
    let (_, _, restored_local_json) = engine.load_sync_state().unwrap();
    let restored_local: Value = serde_json::from_str(&restored_local_json).unwrap();
    let preserved_base: Value =
        serde_json::from_str(&engine.load_sync_base_snapshot().unwrap().unwrap()).unwrap();
    let next_out = merge_sync_snapshots(
        Some(&preserved_base),
        &restored_local,
        Some(&remote_overwrite),
        SyncConflictPolicy::MergeThreeWay,
        engine.clock_now_ms() + 200,
    );
    assert_eq!(next_out.direction, "PUSH");
    assert_eq!(
        next_out.merged_snapshot["settings"]["appearance.appTheme"],
        json!("local_dark")
    );
    assert_eq!(
        next_out.merged_snapshot["widgetBoards"]["widgetBoards"]["me"]["items"][0]["customHeightDp"],
        json!(310.0)
    );
}

#[test]
fn insurance2_partial_or_legacy_remote_cannot_clobber_populated_local_domains() {
    let base = json!({
        "version": 2,
        "timestamp": 1000,
        "settings": { "appearance.appTheme": "dark", "browsing.feedLayout": "double" },
        "widgetBoards": {
            "widgetBoards": {
                "me": { "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true, "customHeightDp": 260.0 }] }
            }
        },
        "searchPresets": [{ "id": "p1", "name": "KeepMe", "query": "sky" }],
        "watchLater": [{ "workId": 55, "workType": "illust", "title": "KeepWL", "addedAt": 900 }]
    });
    let local = base.clone();
    // Legacy or partially written remote: empty settings, empty widgetBoards, omitted extended domains
    let legacy_remote = json!({
        "version": 1,
        "timestamp": 2000,
        "settings": {},
        "widgetBoards": {}
    });

    let out = merge_sync_snapshots(
        Some(&base),
        &local,
        Some(&legacy_remote),
        SyncConflictPolicy::MergeThreeWay,
        3000,
    );
    assert_eq!(
        out.merged_snapshot["settings"]["appearance.appTheme"],
        json!("dark")
    );
    assert_eq!(
        out.merged_snapshot["settings"]["browsing.feedLayout"],
        json!("double")
    );
    assert_eq!(
        out.merged_snapshot["widgetBoards"]["widgetBoards"]["me"]["items"][0]["customHeightDp"],
        json!(260.0)
    );
    assert_eq!(
        out.merged_snapshot["searchPresets"]
            .as_array()
            .unwrap()
            .len(),
        1
    );
    assert_eq!(
        out.merged_snapshot["watchLater"].as_array().unwrap().len(),
        1
    );
}

#[test]
fn collection_config_and_conditions_survive_cmp_roundtrip_and_three_way_merge() {
    let dir_a = std::env::temp_dir().join(format!("ptilo_collect_sync_a_{}", std::process::id()));
    let dir_b = std::env::temp_dir().join(format!("ptilo_collect_sync_b_{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&dir_a);
    let _ = std::fs::remove_dir_all(&dir_b);
    std::fs::create_dir_all(&dir_a).unwrap();
    std::fs::create_dir_all(&dir_b).unwrap();

    let eng_a = crate::LocalEngine::open(&dir_a.join("a.db")).unwrap();
    let eng_b = crate::LocalEngine::open(&dir_b.join("b.db")).unwrap();

    eng_a
        .try_dispatch(
            "search.presets.save",
            &json!({ "id": "p_sync", "name": "Sky", "query": "sky" }),
        )
        .unwrap();
    eng_a
        .try_dispatch(
            "local_ranking.config.set",
            &json!({
                "presetId": "p_sync",
                "config": {
                    "automatic": true,
                    "onOpen": true,
                    "maxPages": 88,
                    "unrestrictedTimeRange": true
                }
            }),
        )
        .unwrap();
    eng_a
        .try_dispatch(
            "settings.set",
            &json!({
                "key": "search.collectionConditions",
                "value": r#"{"wifiOnly":true,"charging":true,"batteryNotLow":false,"deviceIdle":true}"#
            }),
        )
        .unwrap();

    let (_, _, local_a_json) = eng_a.load_sync_state().unwrap();
    let local_a: Value = serde_json::from_str(&local_a_json).unwrap();
    let now = eng_a.clock_now_ms();
    let cmp_env = crate::ptilo_compat_sync::build_cmp_sync_envelope_value(&local_a, None, now);
    let remote_norm = crate::ptilo_compat_sync::normalize_remote_snapshot(&cmp_env, now);

    assert_eq!(
        remote_norm["searchPresets"][0]["collectionConfig"]["automatic"],
        json!(true)
    );
    assert_eq!(
        remote_norm["searchPresets"][0]["collectionConfig"]["maxPages"],
        json!(88)
    );
    assert_eq!(
        remote_norm["searchPresets"][0]["collectionConfig"]["unrestrictedTimeRange"],
        json!(true)
    );

    // Device B pulls from CMP envelope -> local_ranking.config.get & search.collectionConditions must match A
    let (_, _, local_b_json) = eng_b.load_sync_state().unwrap();
    let local_b: Value = serde_json::from_str(&local_b_json).unwrap();
    let pull_out = merge_sync_snapshots(
        None,
        &local_b,
        Some(&remote_norm),
        SyncConflictPolicy::MergeThreeWay,
        now + 10,
    );
    eng_b
        .apply_merged_sync_snapshot_guarded(&local_b, &pull_out.merged_snapshot)
        .unwrap();

    let cfg_b = eng_b
        .try_dispatch("local_ranking.config.get", &json!({ "presetId": "p_sync" }))
        .unwrap()
        .unwrap();
    assert_eq!(cfg_b["data"]["config"]["automatic"], json!(true));
    assert_eq!(cfg_b["data"]["config"]["onOpen"], json!(true));
    assert_eq!(cfg_b["data"]["config"]["maxPages"], json!(88));
    assert_eq!(
        cfg_b["data"]["config"]["unrestrictedTimeRange"],
        json!(true)
    );
    let cond_b = eng_b
        .try_dispatch(
            "settings.get",
            &json!({ "key": "search.collectionConditions" }),
        )
        .unwrap()
        .unwrap();
    let cond_val: Value = serde_json::from_str(cond_b["data"]["value"].as_str().unwrap()).unwrap();
    assert_eq!(cond_val["wifiOnly"], json!(true));
    assert_eq!(cond_val["charging"], json!(true));
    assert_eq!(cond_val["batteryNotLow"], json!(false));
    assert_eq!(cond_val["deviceIdle"], json!(true));

    // Device B immediate second sync against same remote must be NO_OP
    let (_, _, b_after_json) = eng_b.load_sync_state().unwrap();
    let b_after: Value = serde_json::from_str(&b_after_json).unwrap();
    let b_base: Value =
        serde_json::from_str(&eng_b.load_sync_base_snapshot().unwrap().unwrap()).unwrap();
    let second = merge_sync_snapshots(
        Some(&b_base),
        &b_after,
        Some(&remote_norm),
        SyncConflictPolicy::MergeThreeWay,
        now + 20,
    );
    assert_eq!(second.direction, "NO_OP");

    // Device B modifies collectionConfig -> 3-way merge must PUSH B's change to remote
    eng_b
        .try_dispatch(
            "local_ranking.config.set",
            &json!({ "presetId": "p_sync", "config": { "maxPages": 120 } }),
        )
        .unwrap();
    let (_, _, b_edited_json) = eng_b.load_sync_state().unwrap();
    let b_edited: Value = serde_json::from_str(&b_edited_json).unwrap();
    let push_out = merge_sync_snapshots(
        Some(&b_base),
        &b_edited,
        Some(&remote_norm),
        SyncConflictPolicy::MergeThreeWay,
        now + 30,
    );
    assert_eq!(push_out.direction, "PUSH");
    assert_eq!(
        push_out.merged_snapshot["searchPresets"][0]["collectionConfig"]["maxPages"],
        json!(120)
    );

    let _ = std::fs::remove_dir_all(&dir_a);
    let _ = std::fs::remove_dir_all(&dir_b);
}

#[test]
fn bookmark_states_are_synced_and_merged_by_updated_at() {
    let src = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    src.save_account_session(29371886, "Alice", "alice", "atk", "rtk")
        .unwrap();

    let seeded = json!({
        "version": 2,
        "timestamp": 1000,
        "settings": {},
        "bookmarkStates": {
            "states": [
                { "accountId": 29371886, "illustId": 150408603, "bookmarked": true, "updatedAt": 1200 },
                { "accountId": 29371886, "illustId": 999, "bookmarked": true, "updatedAt": 1100 },
                { "accountId": 29371886, "illustId": 888, "bookmarked": false, "updatedAt": 2000 }
            ],
            "blobs": [
                { "key": "pixiv:29371886:patreon:1:2", "value": "1", "updatedAt": 1100 }
            ]
        }
    });
    src.apply_merged_sync_snapshot(&seeded).unwrap();
    let (_, _, snap_json) = src.load_sync_state().unwrap();
    let snap: Value = serde_json::from_str(&snap_json).unwrap();
    assert_eq!(
        snap["bookmarkStates"]["states"].as_array().unwrap().len(),
        3
    );
    assert_eq!(snap["bookmarkStates"]["blobs"].as_array().unwrap().len(), 1);

    // Remote only knows a newer unbookmark for 999 and a brand-new 777;
    // it is an older client and lacks 150408603 / 888.
    let remote = json!({
        "timestamp": 2000,
        "settings": {},
        "bookmarkStates": {
            "states": [
                { "accountId": 29371886, "illustId": 999, "bookmarked": false, "updatedAt": 1900 },
                { "accountId": 29371886, "illustId": 777, "bookmarked": true, "updatedAt": 1500 },
                { "accountId": 29371886, "illustId": 888, "bookmarked": true, "updatedAt": 1500 }
            ],
            "blobs": []
        }
    });
    let merged = merge_sync_snapshots(
        Some(&seeded),
        &snap,
        Some(&remote),
        SyncConflictPolicy::MergeThreeWay,
        3000,
    );
    let merged_states = merged.merged_snapshot["bookmarkStates"]["states"]
        .as_array()
        .unwrap();
    let find = |id: i64| {
        merged_states
            .iter()
            .find(|row| row["illustId"] == json!(id))
            .cloned()
            .unwrap()
    };
    assert_eq!(find(150408603)["bookmarked"], json!(true));
    assert_eq!(find(999)["bookmarked"], json!(false));
    assert_eq!(find(777)["bookmarked"], json!(true));
    // 888: local false@2000 beats remote true@1500.
    assert_eq!(find(888)["bookmarked"], json!(false));
    assert_eq!(
        merged.merged_snapshot["bookmarkStates"]["blobs"][0]["key"],
        json!("pixiv:29371886:patreon:1:2")
    );
    let cmp_env = crate::ptilo_compat_sync::build_cmp_sync_envelope_value(
        &merged.merged_snapshot,
        None,
        3000,
    );
    assert_eq!(
        cmp_env["bookmarkStates"]["states"].as_array().map(Vec::len),
        Some(4)
    );

    // Disabling collections must strip the local domain from the apply set but
    // keep the remote value on the wire so another device can still consume it.
    let flags = crate::sync_backup_domains::SyncIncludeFlags {
        settings: true,
        search_presets: true,
        history: true,
        watch_later: true,
        mutes: true,
        collections: false,
        tag_dictionary: true,
        emoji_reactions: true,
        widget_layouts: true,
        downloads_in_zip: false,
        account: false,
    };
    let (flagged, wire) = merge_sync_snapshots_with_flags(
        None,
        &snap,
        Some(&remote),
        SyncConflictPolicy::PreferLocal,
        flags,
        3000,
    );
    assert!(flagged.merged_snapshot.get("bookmarkStates").is_none());
    assert_eq!(
        wire["bookmarkStates"]["states"].as_array().unwrap().len(),
        3
    );

    // Apply merged snapshot on another device: rows restore with LWW guard.
    let dst = crate::local_store::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    dst.apply_merged_sync_snapshot(&merged.merged_snapshot)
        .unwrap();
    let listed = dst
        .try_dispatch("bookmark_state.list", &json!({ "accountId": 29371886 }))
        .unwrap()
        .unwrap();
    assert_eq!(listed["data"]["150408603"], json!(true));
    assert_eq!(listed["data"]["999"], json!(false));
    assert_eq!(listed["data"]["777"], json!(true));
    assert_eq!(listed["data"]["888"], json!(false));

    // A stale remote pull must not overwrite the newer local tombstone.
    let stale_pull = json!({
        "version": 2,
        "timestamp": 4000,
        "settings": {},
        "bookmarkStates": {
            "states": [
                { "accountId": 29371886, "illustId": 888, "bookmarked": true, "updatedAt": 1500 }
            ],
            "blobs": []
        }
    });
    dst.apply_merged_sync_snapshot(&stale_pull).unwrap();
    let after = dst
        .try_dispatch(
            "bookmark_state.get",
            &json!({ "accountId": 29371886, "illustId": 888 }),
        )
        .unwrap()
        .unwrap();
    assert_eq!(after["data"]["bookmarked"], json!(false));
}
