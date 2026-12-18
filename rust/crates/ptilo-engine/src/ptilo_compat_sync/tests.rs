use super::*;
use crate::local_store::LocalEngine;

fn mem_engine() -> LocalEngine {
    LocalEngine::open(Path::new(":memory:")).expect("mem engine")
}

#[test]
fn gzip_roundtrip_and_corrupt_rejection() {
    let payload = json!({ "schemaVersion": 4, "app": "Ptilo", "exportedAt": 12345 });
    let gz = encode_gzip_json(&payload).expect("encode gzip");
    assert!(is_gzip(&gz));
    assert_eq!(decode_maybe_gzip_json(&gz).expect("decode gzip"), payload);

    let plain = serde_json::to_vec(&payload).unwrap();
    assert!(!is_gzip(&plain));
    assert_eq!(
        decode_maybe_gzip_json(&plain).expect("decode plain"),
        payload
    );

    assert!(decode_maybe_gzip_json(b"").is_err());
    assert!(decode_maybe_gzip_json(b"\x1f\x8bcorrupt").is_err());
    assert!(decode_maybe_gzip_json(b"{corrupt").is_err());
}

#[test]
fn build_cmp_envelope_and_normalize_back_preserve_enums_and_preset_works() {
    let merged = json!({
        "version": 2,
        "timestamp": 5000,
        "widgetBoards": { "widgetBoards": { "me": { "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true }] } } },
        "searchPresets": [{
            "id": "p1",
            "name": "Original 5000+",
            "query": "オリジナル 5000users入り",
            "sort": "popular_desc",
            "searchTarget": "partial_match_for_tags",
            "hideAi": true,
            "hideR18": false,
            "autoCheckEnabled": true,
            "unreadNewCount": 2,
            "lastKnownCount": 100
        }],
        "favoriteTags": ["風景"],
        "history": [{ "workId": 10, "workType": "illust", "title": "Sky", "authorId": 1, "authorName": "A", "coverUrl": "", "visitedAt": 4000 }],
        "watchLater": [],
        "mutes": { "tags": [{ "tagName": "R-18G", "createdAt": 100 }], "users": [], "works": [] },
        "presetCollections": {
            "presetWorks": [{
                "presetId": "p1",
                "workId": 777,
                "title": "Neon",
                "authorId": 9,
                "authorName": "Kuro",
                "previewUrl": "https://img/777.jpg",
                "bookmarks": 6500,
                "views": 22000,
                "width": 1200,
                "height": 1600,
                "pageCount": 2,
                "isAi": false,
                "isR18": false,
                "tags": ["オリジナル"],
                "publishedAt": "2026-10-01T00:00:00Z",
                "observedAt": 4999
            }]
        }
    });
    let env = build_cmp_sync_envelope_value(&merged, Some(r#"{"autoFuckChina":true}"#), 5000);
    assert_eq!(env["schemaVersion"], 4);
    assert_eq!(env["searchPresets"][0]["sort"], "POPULAR_DESC");
    assert_eq!(env["searchPresets"][0]["aiFilter"], "HIDE_AI");
    assert_eq!(env["searchPresets"][0]["r18Filter"], "ALL");
    assert_eq!(env["presetCollections"]["w"][0]["w"], 777);
    assert_eq!(env["presetCollections"]["v"][0]["p"], "p1");
    assert_eq!(env["widgetBoards"]["me"]["items"][0]["id"], "me_library");

    let norm = normalize_remote_snapshot(&env, 6000);
    assert_eq!(norm["timestamp"], 5000);
    assert_eq!(norm["settings"]["network.directConnect"], json!(true));
    let engine = mem_engine();
    engine.apply_merged_sync_snapshot(&norm).unwrap();
    let listed = engine
        .try_dispatch("local_ranking.list", &json!({ "presetId": "p1" }))
        .unwrap()
        .unwrap();
    assert_eq!(listed["data"]["totalCount"], 1);
    assert_eq!(listed["data"]["items"][0]["id"], 777);
    assert_eq!(listed["data"]["items"][0]["totalBookmarks"], 6500);
    assert_eq!(
        listed["data"]["items"][0]["previewUrl"],
        "https://img/777.jpg"
    );
}

#[test]
fn explicit_room_import_works_and_reopen_does_not_resurrect() {
    let dir = std::env::temp_dir().join(format!("ptilo_room_inherit_{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&dir);
    std::fs::create_dir_all(&dir).unwrap();

    let room_path = dir.join("ptilo_room.db");
    {
        let rc = Connection::open(&room_path).unwrap();
        rc.execute_batch(
            "CREATE TABLE ptilo_preferences (prefKey TEXT PRIMARY KEY, prefValue TEXT NOT NULL, updatedAt INTEGER NOT NULL);
             CREATE TABLE collected_works (source TEXT NOT NULL, workId INTEGER NOT NULL, payload TEXT NOT NULL, publishedDay TEXT, publishedAt INTEGER, bookmarks INTEGER, views INTEGER, observedAt INTEGER, unchanged INTEGER NOT NULL, PRIMARY KEY(source, workId));
             CREATE TABLE preset_collection_versions (id TEXT PRIMARY KEY, accountId INTEGER NOT NULL, presetId TEXT NOT NULL, fingerprint TEXT NOT NULL, createdAt INTEGER NOT NULL, archivedAt INTEGER, seenAt INTEGER NOT NULL, waterTime INTEGER, waterId INTEGER);
             CREATE TABLE preset_work_links (revisionId TEXT NOT NULL, source TEXT NOT NULL, workId INTEGER NOT NULL, linkedAt INTEGER NOT NULL, frozenPayload TEXT, frozenDay TEXT, frozenPublishedAt INTEGER, frozenBookmarks INTEGER, frozenViews INTEGER, frozenObservedAt INTEGER, PRIMARY KEY(revisionId, source, workId));",
        )
        .unwrap();
        let settings_v2 = json!({
            "ptiloExtensions": {
                "searchHistory": ["白面鸮", "风景"],
                "pinnedSearches": ["白面鸮"],
                "searchHistoryByProvider": { "pixiv": ["白面鸮", "风景"], "danbooru": ["ptilopsis"] },
                "lastLocalRankingPresetId": "p_room",
                "searchPresets": [{
                    "id": "p_room",
                    "name": "Room Preset",
                    "query": "白面鸮",
                    "sort": "POPULAR_DESC",
                    "r18Filter": "ALL"
                }]
            }
        });
        rc.execute(
            "INSERT INTO ptilo_preferences VALUES ('ptilo_settings_v2', ?1, 1000);",
            params![settings_v2.to_string()],
        )
        .unwrap();
        let work_payload = json!({
            "id": 99001,
            "title": "Inherited Work",
            "authorId": 42,
            "author": "RoomArtist",
            "thumb": "https://img/99001.jpg",
            "tags": ["白面鸮"],
            "restriction": 0,
            "aiType": 1,
            "publishedAt": 1700000000000_i64,
            "publishedDay": "2023-11-14",
            "bookmarks": 3210,
            "views": 12000,
            "width": 0,
            "height": 0,
            "pageCount": 1
        });
        rc.execute(
            "INSERT INTO collected_works VALUES ('pixiv', 99001, ?1, '2023-11-14', 1700000000000, 3210, 12000, 5000, 0);",
            params![work_payload.to_string()],
        )
        .unwrap();
        rc.execute(
            "INSERT INTO preset_collection_versions VALUES ('rev1', 1, 'p_room', 'fp', 100, NULL, 100, NULL, NULL);",
            [],
        )
        .unwrap();
        rc.execute(
            "INSERT INTO preset_work_links VALUES ('rev1', 'pixiv', 99001, 200, NULL, NULL, NULL, NULL, NULL, NULL);",
            [],
        )
        .unwrap();
    }

    let rust_path = dir.join("ptilo_rust.db");
    {
        let engine = LocalEngine::open(&rust_path).unwrap();
        // 启动不再自动继承旧 Room 库：打开后应为空，须走显式离线导入入口。
        let before = engine
            .try_dispatch("search.presets.list", &json!({}))
            .unwrap()
            .unwrap();
        assert!(before["data"]["items"].as_array().unwrap().is_empty());
        let report = engine
            .try_dispatch(
                "storage.import_room_legacy",
                &json!({ "roomDbPath": room_path.to_string_lossy() }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(report["data"]["favoriteTags"], 0);
        let presets = engine
            .try_dispatch("search.presets.list", &json!({}))
            .unwrap()
            .unwrap();
        assert_eq!(presets["data"]["items"].as_array().unwrap().len(), 1);
        assert_eq!(presets["data"]["items"][0]["id"], "p_room");
        assert_eq!(presets["data"]["items"][0]["sort"], "popular_desc");
        assert_eq!(presets["data"]["lastLocalRankingPresetId"], "p_room");

        let hist = engine
            .try_dispatch("search.history.list", &json!({ "providerId": "pixiv" }))
            .unwrap()
            .unwrap();
        assert_eq!(hist["data"]["history"], json!(["白面鸮", "风景"]));
        assert_eq!(hist["data"]["pinned"], json!(["白面鸮"]));

        let ranking = engine
            .try_dispatch("local_ranking.list", &json!({ "presetId": "p_room" }))
            .unwrap()
            .unwrap();
        assert_eq!(ranking["data"]["totalCount"], 1);
        assert_eq!(ranking["data"]["items"][0]["id"], 99001);
        assert_eq!(ranking["data"]["items"][0]["width"], 900);
        assert_eq!(ranking["data"]["items"][0]["height"], 1200);

        // Delete preset & verify second open does NOT resurrect it
        engine
            .try_dispatch("search.presets.delete", &json!({ "id": "p_room" }))
            .unwrap();
    }
    {
        let engine2 = LocalEngine::open(&rust_path).unwrap();
        let presets2 = engine2
            .try_dispatch("search.presets.list", &json!({}))
            .unwrap()
            .unwrap();
        assert!(presets2["data"]["items"].as_array().unwrap().is_empty());
    }

    let _ = std::fs::remove_dir_all(&dir);
}

#[test]
fn inherit_from_sibling_quick_review_merges_without_clobbering_and_is_idempotent() {
    let dir = std::env::temp_dir().join(format!("ptilo_qr_inherit_{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&dir);
    let qr_dir = dir.join("quick-review-v1");
    std::fs::create_dir_all(&qr_dir).unwrap();

    let state_json = json!({
        "version": 1,
        "accounts": {
            "29371886": {
                "works": [
                    { "workId": 1001, "status": "VIEWED", "seenPages": [0], "ignoreBookmarkRead": false },
                    { "workId": 1002, "status": "VIEWED", "seenPages": [0, 2], "ignoreBookmarkRead": true },
                    { "workId": 1003, "status": "SKIPPED", "seenPages": [] },
                    { "workId": 1004, "status": "READ", "seenPages": [] }
                ],
                "novels": [
                    { "workId": 8801, "status": "VIEWED", "seenPages": [0] }
                ],
                "preferences": {
                    "layout": "GRID",
                    "source": "FOLLOWING",
                    "batchSize": 6,
                    "filterRead": true,
                    "includePartialImages": true,
                    "media": "ILLUSTRATIONS",
                    "openDetailOnImageTap": true
                },
                "sync": { "marksCleared": { "tick": 555 } }
            }
        }
    });
    std::fs::write(qr_dir.join("state.json"), state_json.to_string()).unwrap();

    let rust_path = dir.join("ptilo_rust.db");
    {
        let engine = LocalEngine::open(&rust_path).unwrap();
        // Pre-seed a Venire mark with higher rank ('read') on 1001 and custom batchHistory before simulating legacy inheritance
        engine
            .try_dispatch(
                "quick_review.save",
                &json!({
                    "accountId": 29371886,
                    "state": {
                        "accountId": 29371886,
                        "batchSeq": 2,
                        "batchHistoryIndex": 0,
                        "batchHistory": [{ "id": "qr-batch-2", "workIds": ["90001"] }],
                        "statuses": { "1001": "read", "90001": "read" },
                        "preferences": {}
                    }
                }),
            )
            .unwrap();
    }
    // Run import directly onto pre-existing DB (simulating first launch with updated binary on existing ptilo_rust.db)
    {
        let conn = Connection::open(&rust_path).unwrap();
        conn.execute(
            "DELETE FROM ptilo_settings_kv WHERE key = ?1;",
            params![QUICK_REVIEW_LEGACY_INHERIT_MARKER_KEY],
        )
        .unwrap();
        let rep = inherit_from_sibling_quick_review_once(&conn, &qr_dir, 9000)
            .unwrap()
            .unwrap();
        assert_eq!(rep.accounts, 1);
        assert_eq!(rep.illust_marks, 4);
        assert_eq!(rep.novel_marks, 1);
        // Sentinel blocks second run
        assert!(
            inherit_from_sibling_quick_review_once(&conn, &qr_dir, 9001)
                .unwrap()
                .is_none()
        );
    }
    {
        let engine = LocalEngine::open(&rust_path).unwrap();
        let loaded = engine
            .try_dispatch("quick_review.load", &json!({ "accountId": 29371886 }))
            .unwrap()
            .unwrap();
        let st = &loaded["data"]["state"];
        // 1001 keeps higher-rank 'read' rather than downgrading to legacy 'viewed'
        assert_eq!(st["statuses"]["1001"], "read");
        assert_eq!(st["statuses"]["1002"], "viewed");
        assert_eq!(st["statuses"]["1003"], "skipped");
        assert_eq!(st["statuses"]["1004"], "read");
        assert_eq!(st["statuses"]["90001"], "read");
        assert_eq!(st["seenPages"]["1001"], json!([0]));
        assert_eq!(st["seenPages"]["1002"], json!([0, 2]));
        assert_eq!(st["ignoreBookmarkRead"]["1002"], true);
        assert_eq!(st["novelStatuses"]["8801"], "viewed");
        assert_eq!(st["novelSeenPages"]["8801"], json!([0]));
        assert_eq!(st["resetWatermarkMs"], 555);
        assert_eq!(st["preferences"]["layout"], "grid");
        assert_eq!(st["batchHistory"][0]["id"], "qr-batch-2");
    }
    let _ = std::fs::remove_dir_all(&dir);
}

#[test]
fn merge_quick_review_state_maps_preserves_seen_pages_novels_and_tombstones() {
    let local = json!({
        "29371886": {
            "accountId": 29371886,
            "updatedAt": 1000,
            "statuses": { "101": "viewed", "102": "read", "103": "skipped" },
            "seenPages": { "101": [0], "104": [0, 1] },
            "novelStatuses": { "501": "viewed" },
            "novelSeenPages": { "501": [0] },
            "resetTombstones": { "105": 2000 }
        }
    });
    let remote = json!({
        "29371886": {
            "accountId": 29371886,
            "updatedAt": 1200,
            "statuses": { "101": "read", "105": "read", "106": "viewed" },
            "seenPages": { "101": [0, 1], "104": [2], "105": [0] },
            "novelStatuses": { "502": "read" },
            "resetWatermarkMs": 700
        }
    });
    let merged = merge_quick_review_state_maps(&local, &remote, 3000);
    let acct = &merged["29371886"];
    assert_eq!(acct["statuses"]["101"], "read");
    assert_eq!(acct["statuses"]["102"], "read");
    assert_eq!(acct["statuses"]["103"], "skipped");
    assert_eq!(acct["statuses"]["106"], "viewed");
    // Tombstone 2000 >= remote updatedAt 1200 & local 1000 -> cleared to unread
    assert_eq!(acct["statuses"]["105"], "unread");
    assert!(acct["seenPages"].get("105").is_none());
    assert_eq!(acct["seenPages"]["104"], json!([0, 1, 2]));
    assert_eq!(acct["novelStatuses"]["501"], "viewed");
    assert_eq!(acct["novelStatuses"]["502"], "read");
    assert_eq!(acct["resetWatermarkMs"], 700);
}

#[test]
fn merge_quick_review_prefers_newer_remote_batch_history_and_max_seq() {
    let local = json!({
        "29371886": {
            "accountId": 29371886,
            "updatedAt": 1000,
            "batchSeq": 2,
            "batchHistoryIndex": 0,
            "batchHistory": [
                { "id": "qr-batch-2", "workIds": ["101", "102"] }
            ],
            "statuses": { "101": "unread" }
        }
    });
    let remote = json!({
        "29371886": {
            "accountId": 29371886,
            "updatedAt": 2500,
            "batchSeq": 3,
            "batchHistoryIndex": 1,
            "batchHistory": [
                { "id": "qr-batch-2", "workIds": ["101", "102"] },
                { "id": "qr-batch-3", "workIds": ["201", "202"] }
            ],
            "statuses": { "101": "read", "102": "read" }
        }
    });
    let merged = merge_quick_review_state_maps(&local, &remote, 3000);
    let acct = &merged["29371886"];
    assert_eq!(acct["batchSeq"], 3);
    assert_eq!(acct["batchHistoryIndex"], 1);
    assert_eq!(acct["batchHistory"][1]["id"], "qr-batch-3");
    assert_eq!(acct["statuses"]["101"], "read");
    assert_eq!(acct["statuses"]["102"], "read");
}

#[test]
fn cmp_envelope_interop_maps_gesture_pinned_authors_and_comic_reader_archive() {
    let cmp_raw = json!({
        "schemaVersion": 4,
        "app": "Ptilo",
        "exportedAt": 9000,
        "gestureCommandsJson": "{\"version\":2,\"bindings\":[]}",
        "pinnedAuthors": [
            { "userId": 100, "name": "Alpha", "account": "alpha", "avatarUrl": "", "pinnedAt": 500 },
            { "userId": 200, "name": "Beta", "account": "beta", "avatarUrl": "", "pinnedAt": 800 }
        ],
        "comicReaderArchive": {
            "p": [{
                "i": 123456,
                "p": { "p": 7, "t": 20, "u": 8500 },
                "v": { "t": 8500 }
            }],
            "b": [{
                "i": 123456,
                "b": [{ "id": "bm_cmp_1", "i": 123456, "p": 4, "t": "Title", "u": "Author", "n": "nice page", "c": 8400 }],
                "v": { "t": 8400 }
            }]
        }
    });

    let norm = normalize_remote_snapshot(&cmp_raw, 9100);
    assert_eq!(
        norm["settings"]["gesture.engineConfigJson"],
        "{\"version\":2,\"bindings\":[]}"
    );
    let pinned_parsed: Vec<Value> =
        serde_json::from_str(norm["settings"]["bookmark.pinnedAuthors"].as_str().unwrap()).unwrap();
    assert_eq!(pinned_parsed[0]["userId"], 200);
    assert_eq!(pinned_parsed[1]["userId"], 100);
    assert_eq!(
        norm["readerArchive"]["progress"][0]["workKey"],
        "illust:123456"
    );
    assert_eq!(norm["readerArchive"]["progress"][0]["position"], 7);
    assert_eq!(norm["readerArchive"]["progress"][0]["total"], 20);
    assert_eq!(
        norm["readerArchive"]["bookmarks"][0]["bookmarkId"],
        "bm_cmp_1"
    );
    assert_eq!(norm["readerArchive"]["bookmarks"][0]["position"], 4);

    let engine = mem_engine();
    engine.apply_merged_sync_snapshot(&norm).unwrap();
    let (_, _, snap_json) = engine.load_sync_state().unwrap();
    let snap: Value = serde_json::from_str(&snap_json).unwrap();
    let env = build_cmp_sync_envelope_value(&snap, None, 9500);
    assert_eq!(
        env["gestureCommandsJson"],
        "{\"version\":2,\"bindings\":[]}"
    );
    assert_eq!(env["pinnedAuthors"].as_array().unwrap().len(), 2);
    assert_eq!(env["pinnedAuthors"][0]["userId"], 200);
    assert_eq!(env["comicReaderArchive"]["p"][0]["i"], 123456);
    assert_eq!(env["comicReaderArchive"]["p"][0]["p"]["p"], 7);
    assert_eq!(env["comicReaderArchive"]["p"][0]["p"]["t"], 20);
    assert_eq!(env["comicReaderArchive"]["b"][0]["i"], 123456);
    assert_eq!(env["comicReaderArchive"]["b"][0]["b"][0]["id"], "bm_cmp_1");
}

#[test]
fn cmp_envelope_roundtrip_preserves_history_tags_source_and_collection_filters() {
    let src = mem_engine();
    src.try_dispatch(
        "history.add",
        &json!({
            "workId": 884422,
            "workType": "illust",
            "title": "Blue Sky",
            "authorId": 77,
            "authorName": "ArtistB",
            "coverUrl": "https://img/884422.jpg",
            "pageCount": 3,
            "tags": ["blue_archive", "1girl"],
            "sourceId": "danbooru"
        }),
    )
    .unwrap();
    let filters_json = r#"{"library:bookmarks":{"sort":"bookmarks_desc","minBookmarks":1000}}"#;
    src.try_dispatch(
        "settings.set",
        &json!({ "key": "collection.unifiedFiltersJson", "value": filters_json }),
    )
    .unwrap();

    let (_, _, snap_json) = src.load_sync_state().unwrap();
    let snap: Value = serde_json::from_str(&snap_json).unwrap();
    let env = build_cmp_sync_envelope_value(&snap, None, 9900);
    assert_eq!(env["browseHistory"][0]["workId"], 884422);
    assert_eq!(env["browseHistory"][0]["sourceId"], "danbooru");
    assert_eq!(
        env["browseHistory"][0]["tags"],
        json!(["blue_archive", "1girl"])
    );

    let norm = normalize_remote_snapshot(&env, 9950);
    let dst = mem_engine();
    dst.apply_merged_sync_snapshot(&norm).unwrap();

    let listed = dst
        .try_dispatch("history.list", &json!({ "limit": 20 }))
        .unwrap()
        .unwrap();
    assert_eq!(listed["data"][0]["workId"], 884422);
    assert_eq!(listed["data"][0]["sourceId"], "danbooru");
    assert_eq!(listed["data"][0]["tags"], json!(["blue_archive", "1girl"]));

    let got_filter = dst
        .try_dispatch(
            "settings.get",
            &json!({ "key": "collection.unifiedFiltersJson" }),
        )
        .unwrap()
        .unwrap();
    let got_val: Value =
        serde_json::from_str(got_filter["data"]["value"].as_str().unwrap()).unwrap();
    let expected_val: Value = serde_json::from_str(filters_json).unwrap();
    assert_eq!(got_val, expected_val);
}

#[test]
fn local_ranking_preserves_provider_and_external_ids_through_cmp_merge() {
    let preset = json!({"id":"p","query":"example","providerId":"booru.danbooru"});
    let dan = json!({"presetId":"p","sourceId":"danbooru","nativeId":"42","observedAt":123});
    let gel = json!({"presetId":"p","sourceId":"gelbooru","nativeId":"42","observedAt":124});
    let snap = json!({"searchPresets":[preset], "presetCollections":{"presetWorks":[dan,gel]}});
    let env = build_cmp_sync_envelope_value(&snap, None, 1000);
    let back = normalize_remote_snapshot(&env, 1000);
    assert_eq!(back["searchPresets"][0]["providerId"], "danbooru");
    let works = flatten_preset_collections_to_works(back.get("presetCollections"));
    assert_eq!(works.len(), 2);
    for key in ["presetCollections", "collections"] {
        let (merged, _, _, _) = merge_domain_three_way(
            key,
            None,
            Some(&json!({"presetWorks":[dan]})),
            Some(&json!({"presetWorks":[gel]})),
            false,
        );
        let items = flatten_preset_collections_to_works(merged.as_ref());
        assert_eq!(items.len(), 2);
        assert!(items.contains(&dan) && items.contains(&gel));
    }
    let old = json!({"id":"p","query":"example"});
    let explicit = json!({"id":"p","query":"example","providerId":"pixiv"});
    assert_eq!(
        canonicalize_search_preset(&old),
        canonicalize_search_preset(&explicit)
    );
}
