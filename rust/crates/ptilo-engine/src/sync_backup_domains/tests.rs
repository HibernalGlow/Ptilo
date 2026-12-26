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

#[tokio::test]
async fn emoji_reactions_sync_lww_tombstones_flags_pending_and_zip_roundtrip() {
    use freya_core::FreyaLayout;
    use tempfile::tempdir;

    use crate::VendorPixivService;
    use crate::cloud_and_oauth::{
        SyncConflictPolicy, merge_sync_snapshots, merge_sync_snapshots_with_flags,
    };
    use crate::sync_backup_domains::SyncIncludeFlags;

    let tmp_a = tempdir().unwrap();
    let layout_a = FreyaLayout::new(tmp_a.path().join(".freya"));
    freya_core::ensure_root_skeleton(&layout_a).unwrap();
    std::fs::create_dir_all(layout_a.ptilo_rust_db_path().parent().unwrap()).unwrap();
    {
        let c = rusqlite::Connection::open(layout_a.ptilo_rust_db_path()).unwrap();
        c.execute_batch("PRAGMA user_version = 14;").unwrap();
    }
    let svc_a = VendorPixivService::with_freya_layout(&layout_a).unwrap();

    // Seed custom emoji, artwork & artist reactions, and saved view on Device A.
    svc_a
        .dispatch_json(
            "reactions.emoji.upsert",
            &json!({
                "emojiId": "custom_star",
                "glyph": "🌠",
                "label": "星光",
                "groupKey": "mood",
                "equivalentTag": "starry_sky"
            }),
        )
        .await
        .unwrap();
    svc_a
        .dispatch_json(
            "reactions.set",
            &json!({
                "subjectType": "artwork",
                "subjectKey": "pixiv:701",
                "emojiIds": ["heart", "custom_star"]
            }),
        )
        .await
        .unwrap();
    svc_a
        .dispatch_json(
            "reactions.toggle",
            &json!({
                "subjectType": "artist",
                "artistId": "50",
                "emojiId": "style"
            }),
        )
        .await
        .unwrap();
    svc_a
        .dispatch_json(
            "saved_views.upsert",
            &json!({
                "viewId": "view_star",
                "name": "星光精选",
                "filterJson": r#"{"reactionFilter":{"artworkEmojiIds":["custom_star"]}}"#
            }),
        )
        .await
        .unwrap();

    let (_, _, snap_a_str) = svc_a.local.load_sync_state().unwrap();
    let snap_a: Value = serde_json::from_str(&snap_a_str).unwrap();

    // Device B pulls snapshot -> all reactions, custom emoji, keep, and saved view appear cleanly.
    let tmp_b = tempdir().unwrap();
    let layout_b = FreyaLayout::new(tmp_b.path().join(".freya"));
    freya_core::ensure_root_skeleton(&layout_b).unwrap();
    let svc_b = VendorPixivService::with_freya_layout(&layout_b).unwrap();
    let (_, _, snap_b_init_str) = svc_b.local.load_sync_state().unwrap();
    let snap_b_init: Value = serde_json::from_str(&snap_b_init_str).unwrap();
    let pull_b = merge_sync_snapshots(
        None,
        &snap_b_init,
        Some(&snap_a),
        SyncConflictPolicy::MergeThreeWay,
        2000,
    );
    svc_b
        .local
        .apply_merged_sync_snapshot(&pull_b.merged_snapshot)
        .unwrap();

    let status_b = svc_b
        .dispatch_json("sync.status", &json!({}))
        .await
        .unwrap();
    assert_eq!(status_b["data"]["pendingChanges"], 0);

    let b_art = svc_b
        .dispatch_json(
            "reactions.get",
            &json!({ "subjectType": "artwork", "subjectKey": "pixiv:701" }),
        )
        .await
        .unwrap();
    assert_eq!(b_art["data"]["emojiIds"], json!(["heart", "custom_star"]));
    assert_eq!(b_art["data"]["isKept"], true);

    // Advance wall clock strictly past t_A, then tombstone 'heart', custom emoji, and saved view on Device B.
    tokio::time::sleep(std::time::Duration::from_millis(8)).await;
    svc_b
        .dispatch_json(
            "reactions.toggle",
            &json!({
                "subjectType": "artwork",
                "subjectKey": "pixiv:701",
                "emojiId": "heart"
            }),
        )
        .await
        .unwrap();
    svc_b
        .dispatch_json("saved_views.delete", &json!({ "viewId": "view_star" }))
        .await
        .unwrap();

    // Pending changes count reflects local mutations relative to base snapshot.
    let status_b_pending = svc_b
        .dispatch_json("sync.status", &json!({}))
        .await
        .unwrap();
    assert!(
        status_b_pending["data"]["pendingChanges"]
            .as_i64()
            .unwrap_or(0)
            >= 2
    );

    // Merge stale Device A with newer Device B tombstones -> tombstones prevent resurrection!
    let (_, _, snap_b2_str) = svc_b.local.load_sync_state().unwrap();
    let snap_b2: Value = serde_json::from_str(&snap_b2_str).unwrap();
    let pull_a = merge_sync_snapshots(
        Some(&pull_b.merged_snapshot),
        &snap_a,
        Some(&snap_b2),
        SyncConflictPolicy::MergeThreeWay,
        3000,
    );
    svc_a
        .local
        .apply_merged_sync_snapshot(&pull_a.merged_snapshot)
        .unwrap();
    let a_art = svc_a
        .dispatch_json(
            "reactions.get",
            &json!({ "subjectType": "artwork", "subjectKey": "pixiv:701" }),
        )
        .await
        .unwrap();
    assert_eq!(a_art["data"]["emojiIds"], json!(["custom_star"]));
    let a_views = svc_a
        .dispatch_json("saved_views.list", &json!({}))
        .await
        .unwrap();
    assert!(a_views["data"]["items"].as_array().unwrap().is_empty());

    // Re-adding 'heart' later strictly wins over the older tombstone when merged.
    tokio::time::sleep(std::time::Duration::from_millis(8)).await;
    svc_a
        .dispatch_json(
            "reactions.toggle",
            &json!({
                "subjectType": "artwork",
                "subjectKey": "pixiv:701",
                "emojiId": "heart"
            }),
        )
        .await
        .unwrap();
    let (_, _, snap_a3_str) = svc_a.local.load_sync_state().unwrap();
    let snap_a3: Value = serde_json::from_str(&snap_a3_str).unwrap();
    let pull_b3 = merge_sync_snapshots(
        Some(&pull_a.merged_snapshot),
        &snap_b2,
        Some(&snap_a3),
        SyncConflictPolicy::MergeThreeWay,
        4000,
    );
    svc_b
        .local
        .apply_merged_sync_snapshot(&pull_b3.merged_snapshot)
        .unwrap();
    let b_art_readded = svc_b
        .dispatch_json(
            "reactions.get",
            &json!({ "subjectType": "artwork", "subjectKey": "pixiv:701" }),
        )
        .await
        .unwrap();
    assert_eq!(
        b_art_readded["data"]["emojiIds"],
        json!(["heart", "custom_star"])
    );

    // SyncIncludeFlags { emoji_reactions: false } omits domain from merged_snapshot while keeping remote wire intact.
    let flags_off = SyncIncludeFlags {
        settings: true,
        search_presets: true,
        history: true,
        watch_later: true,
        mutes: true,
        collections: true,
        tag_dictionary: true,
        emoji_reactions: false,
        widget_layouts: true,
        downloads_in_zip: false,
        account: false,
    };
    let (flagged_out, wire) = merge_sync_snapshots_with_flags(
        None,
        &snap_b2,
        Some(&snap_a3),
        SyncConflictPolicy::PreferLocal,
        flags_off,
        5000,
    );
    assert!(flagged_out.merged_snapshot.get("emojiReactions").is_none());
    assert!(wire.get("emojiReactions").is_some());

    // Transactional ZIP backup & restore on fresh Device C preserves PRAGMA user_version = 14.
    let zip_path = tmp_a.path().join("backup_reactions.zip");
    svc_a
        .dispatch_json("sync.export_zip", &json!({ "destPath": zip_path }))
        .await
        .unwrap();
    let tmp_c = tempdir().unwrap();
    let layout_c = FreyaLayout::new(tmp_c.path().join(".freya"));
    freya_core::ensure_root_skeleton(&layout_c).unwrap();
    let svc_c = VendorPixivService::with_freya_layout(&layout_c).unwrap();
    let zip_imp = svc_c
        .dispatch_json("sync.import_zip", &json!({ "sourcePath": zip_path }))
        .await
        .unwrap();
    assert!(
        zip_imp["data"]["restoredEmojiReactions"]
            .as_u64()
            .unwrap_or(0)
            > 0
    );
    let c_art = svc_c
        .dispatch_json(
            "reactions.get",
            &json!({ "subjectType": "artwork", "subjectKey": "pixiv:701" }),
        )
        .await
        .unwrap();
    assert_eq!(c_art["data"]["emojiIds"], json!(["heart", "custom_star"]));
    let c_artist = svc_c
        .dispatch_json(
            "reactions.get",
            &json!({ "subjectType": "artist", "artistId": "50" }),
        )
        .await
        .unwrap();
    assert_eq!(c_artist["data"]["emojiIds"], json!(["style"]));

    let uv_a: i64 = rusqlite::Connection::open(layout_a.ptilo_rust_db_path())
        .unwrap()
        .query_row("PRAGMA user_version;", [], |r| r.get(0))
        .unwrap();
    let uv_c: i64 = rusqlite::Connection::open(layout_c.ptilo_rust_db_path())
        .unwrap()
        .query_row("PRAGMA user_version;", [], |r| r.get(0))
        .unwrap();
    assert_eq!(uv_a, 14);
    assert_eq!(uv_c, 14);
}

#[test]
fn emoji_reactions_lww_merges_and_restores_ratings_with_keep_backfill() {
    use super::emoji_reactions::{
        load_emoji_reactions_value, merge_emoji_reactions_three_way, restore_emoji_reactions,
    };

    let local = json!({
        "emojis": [],
        "reactions": [],
        "ratings": [
            { "subjectType": "artwork", "subjectKey": "pixiv:801", "scoreTenths": 75, "createdAt": 100, "updatedAt": 200, "deletedAt": null },
            { "subjectType": "artist", "subjectKey": "pixiv:10", "scoreTenths": 80, "createdAt": 100, "updatedAt": 300, "deletedAt": null }
        ],
        "keepFlags": [],
        "savedViews": []
    });
    let remote = json!({
        "emojis": [],
        "reactions": [],
        "ratings": [
            { "subjectType": "artwork", "subjectKey": "pixiv:801", "scoreTenths": 92, "createdAt": 100, "updatedAt": 250, "deletedAt": null },
            { "subjectType": "artist", "subjectKey": "pixiv:10", "scoreTenths": 60, "createdAt": 100, "updatedAt": 280, "deletedAt": null }
        ],
        "keepFlags": [],
        "savedViews": []
    });
    let (merged, lc, rc, _conflicts) =
        merge_emoji_reactions_three_way(None, Some(&local), Some(&remote), false);
    assert_eq!(lc, 1);
    assert_eq!(rc, 1);
    let merged = merged.expect("merged value");

    let conn = rusqlite::Connection::open_in_memory().unwrap();
    conn.execute_batch(ptilo_storage::ROOM_V14_BASELINE_SQL)
        .unwrap();
    let restored = restore_emoji_reactions(&conn, &merged, 500).unwrap();
    assert_eq!(restored, 2);

    let repo = ptilo_storage::SqliteReactionRepository::new(&conn);
    assert_eq!(
        repo.get_rating(ptilo_storage::ReactionSubject::Artwork, "pixiv:801")
            .unwrap(),
        Some(92)
    );
    assert_eq!(
        repo.get_rating(ptilo_storage::ReactionSubject::Artist, "pixiv:10")
            .unwrap(),
        Some(80)
    );
    let (is_kept, explicit) = crate::reactions::resolve_keep_state(&conn, 0, "pixiv", "801").unwrap();
    assert!(is_kept);
    assert!(!explicit);

    let exported = load_emoji_reactions_value(&conn).unwrap();
    assert_eq!(exported["ratings"].as_array().unwrap().len(), 2);
}
