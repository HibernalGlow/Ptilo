use serde_json::json;

use crate::LocalEngine;

fn ok_data(engine: &LocalEngine, method: &str, params: serde_json::Value) -> serde_json::Value {
    let resp = engine
        .try_dispatch(method, &params)
        .expect(method)
        .expect("method handled locally");
    assert_eq!(resp["ok"], true, "method {method} failed: {resp}");
    resp["data"].clone()
}

#[test]
fn keeps_v14_user_version_and_handles_catalog_and_custom_emojis() {
    let dir = std::env::temp_dir().join(format!("ptilo_reactions_v14_{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&dir);
    std::fs::create_dir_all(&dir).expect("create temp dir");
    let db_path = dir.join("ptilo_rust.db");
    let engine = LocalEngine::open(&db_path).expect("open on disk");

    let inspect = rusqlite::Connection::open(&db_path).expect("reopen for pragma");
    let version: i64 = inspect
        .query_row("PRAGMA user_version;", [], |r| r.get(0))
        .expect("query user_version");
    assert_eq!(version, 14);
    drop(inspect);

    let catalog = ok_data(&engine, "reactions.catalog.list", json!({}));
    assert_eq!(catalog["items"].as_array().expect("items").len(), 12);

    let upserted = ok_data(
        &engine,
        "reactions.emoji.upsert",
        json!({
            "emojiId": "custom:spark",
            "glyph": "⚡",
            "label": "张力",
            "groupKey": "composition",
            "equivalentTag": "dynamic_angle"
        }),
    );
    assert_eq!(upserted["emoji"]["emojiId"], "custom:spark");
    assert_eq!(upserted["emoji"]["equivalentTag"], "dynamic_angle");

    let reordered = ok_data(
        &engine,
        "reactions.emoji.reorder",
        json!({ "emojiIds": ["custom:spark", "fire", "heart"] }),
    );
    let items = reordered["items"].as_array().expect("items");
    assert_eq!(items[0]["emojiId"], "custom:spark");
    assert_eq!(items[1]["emojiId"], "fire");

    let deleted = ok_data(
        &engine,
        "reactions.emoji.delete",
        json!({ "emojiId": "custom:spark" }),
    );
    assert_eq!(deleted["deleted"], true);
    assert_eq!(
        ok_data(&engine, "reactions.catalog.list", json!({}))["items"]
            .as_array()
            .expect("items")
            .len(),
        12
    );
    drop(engine);
    let _ = std::fs::remove_dir_all(&dir);
}

#[test]
fn keep_unification_auto_enters_preserves_legacy_exits_and_undoes() {
    let engine = LocalEngine::open_in_memory().expect("open in memory");

    // 1. Legacy plain keep stays plain keep and does not gain fake emojis.
    ok_data(&engine, "keep.add", json!({ "artworkId": 1001 }));
    let st_plain = ok_data(
        &engine,
        "reactions.get",
        json!({ "subjectType": "artwork", "artworkId": 1001 }),
    );
    assert_eq!(st_plain["isKept"], true);
    assert_eq!(st_plain["explicitKeep"], true);
    assert!(st_plain["emojiIds"].as_array().expect("empty").is_empty());

    // Adding and removing an emoji on an explicit keep keeps the plain keep intact.
    let add_on_plain = ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artwork", "artworkId": 1001, "emojiId": "heart" }),
    );
    assert_eq!(add_on_plain["isKept"], true);
    assert_eq!(add_on_plain["explicitKeep"], true);
    assert_eq!(add_on_plain["autoEnteredKeep"], false);

    let rem_on_plain = ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artwork", "artworkId": 1001, "emojiId": "heart" }),
    );
    assert_eq!(rem_on_plain["isKept"], true);
    assert_eq!(rem_on_plain["explicitKeep"], true);
    assert_eq!(rem_on_plain["autoExitedKeep"], false);

    // 2. Non-kept artwork auto-enters Keep on first emoji, auto-exits when last removed, and undo restores both!
    let add_new = ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artwork", "sourceId": "danbooru", "nativeId": "2002", "emojiId": "style" }),
    );
    assert_eq!(add_new["isKept"], true);
    assert_eq!(add_new["explicitKeep"], false);
    assert_eq!(add_new["autoEnteredKeep"], true);

    let rem_last = ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artwork", "subjectKey": "danbooru:2002", "emojiId": "style" }),
    );
    assert_eq!(rem_last["isKept"], false);
    assert_eq!(rem_last["autoExitedKeep"], true);
    let undo_token = rem_last["undoToken"].as_str().expect("undo token");

    let undone = ok_data(
        &engine,
        "reactions.undo",
        json!({ "undoToken": undo_token }),
    );
    assert_eq!(undone["restored"], true);
    let after_undo = ok_data(
        &engine,
        "reactions.get",
        json!({ "subjectType": "artwork", "subjectKey": "danbooru:2002" }),
    );
    assert_eq!(after_undo["isKept"], true);
    assert_eq!(after_undo["explicitKeep"], false);
    assert_eq!(after_undo["emojiIds"], json!(["style"]));

    let summary = ok_data(&engine, "reactions.keep_vault.summary", json!({}));
    assert_eq!(summary["totalKept"], 2);
    assert_eq!(summary["plainKeepCount"], 1);
    assert_eq!(summary["reactedKeepCount"], 1);
    assert_eq!(summary["emojiCounts"]["style"], 1);
}

#[test]
fn dual_scope_isolation_cross_platform_artist_consolidation_and_apply_to_works() {
    let engine = LocalEngine::open_in_memory().expect("open in memory");

    // Unlinked artist reactions stay on their single-site SourceHandle::key(), isolated from artwork.
    ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artist", "artistId": "123456", "emojiId": "style" }),
    );
    ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artist", "artistId": "booru:kemono:fanbox:123456", "emojiId": "fire" }),
    );
    ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artwork", "artworkId": 123456, "emojiId": "heart" }),
    );

    // Artwork 123456 only has heart; artist 123456 only has style.
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "artworkId": 123456 })
        )["emojiIds"],
        json!(["heart"])
    );

    // Link Pixiv 123456 + Kemono Fanbox 123456 -> consolidates into identity:pixiv:123456.
    ok_data(
        &engine,
        "artist.link",
        json!({
            "workspaceId": "123456",
            "targetWorkspaceId": "booru:kemono:fanbox:123456"
        }),
    );

    let pixiv_artist = ok_data(
        &engine,
        "reactions.get",
        json!({ "subjectType": "artist", "workspaceId": "123456" }),
    );
    let kemono_artist = ok_data(
        &engine,
        "reactions.get",
        json!({ "subjectType": "artist", "workspaceId": "booru:kemono:fanbox:123456" }),
    );
    assert_eq!(pixiv_artist["subjectKey"], "identity:pixiv:123456");
    assert_eq!(kemono_artist["subjectKey"], "identity:pixiv:123456");
    assert_eq!(pixiv_artist["emojiIds"], json!(["fire", "style"]));

    // Apply artist reactions explicitly to artist works, then undo.
    let applied = ok_data(
        &engine,
        "reactions.apply_artist_to_works",
        json!({
            "artistId": "123456",
            "artworkKeys": ["pixiv:123456", "kemono:fanbox:901"]
        }),
    );
    assert_eq!(applied["updatedCount"], 2);
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "subjectKey": "pixiv:123456" })
        )["emojiIds"],
        json!(["heart", "fire", "style"])
    );
    let undo_apply = applied["undoToken"].as_str().expect("undo token");
    ok_data(
        &engine,
        "reactions.undo",
        json!({ "undoToken": undo_apply }),
    );
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "subjectKey": "pixiv:123456" })
        )["emojiIds"],
        json!(["heart"])
    );
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "subjectKey": "kemono:fanbox:901" })
        )["isKept"],
        false
    );
}

#[test]
fn batch_apply_preserves_existing_and_saved_views_are_non_destructive() {
    let engine = LocalEngine::open_in_memory().expect("open in memory");
    ok_data(
        &engine,
        "reactions.set",
        json!({
            "subjectType": "artwork",
            "subjectKey": "pixiv:1",
            "emojiIds": ["heart"]
        }),
    );

    let batch = ok_data(
        &engine,
        "reactions.batch_apply",
        json!({
            "subjectType": "artwork",
            "subjectKeys": ["pixiv:1", "pixiv:2"],
            "addEmojiIds": ["style"],
            "removeEmojiIds": []
        }),
    );
    assert_eq!(batch["updatedCount"], 2);
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "subjectKey": "pixiv:1" })
        )["emojiIds"],
        json!(["heart", "style"])
    );
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "subjectKey": "pixiv:2" })
        )["emojiIds"],
        json!(["style"])
    );

    let view = ok_data(
        &engine,
        "saved_views.upsert",
        json!({
            "viewId": "view_style",
            "name": "画风留存",
            "filterJson": r#"{"artworkEmojiIds":["style"],"artworkReactionMatch":"any"}"#
        }),
    );
    assert_eq!(view["view"]["viewId"], "view_style");
    ok_data(
        &engine,
        "saved_views.delete",
        json!({ "viewId": "view_style" }),
    );
    assert!(
        ok_data(&engine, "saved_views.list", json!({}))["items"]
            .as_array()
            .expect("empty")
            .is_empty()
    );
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "subjectKey": "pixiv:1" })
        )["emojiIds"],
        json!(["heart", "style"])
    );
}

#[test]
fn custom_emoji_image_edit_reorder_delete_and_equivalent_tag_collection_filter() {
    let engine = LocalEngine::open_in_memory().expect("open in memory");

    // 1. Built-in emoji cannot be deleted.
    assert!(
        engine
            .try_dispatch("reactions.emoji.delete", &json!({ "emojiId": "heart" }))
            .is_err()
    );

    // 2. Create custom emoji backed by local imageRef & equivalentTag.
    let created = ok_data(
        &engine,
        "reactions.emoji.upsert",
        json!({
            "emojiId": "custom_neon",
            "glyph": "",
            "imageRef": "/tmp/stickers/neon.png",
            "label": "霓虹构图",
            "groupKey": "style",
            "equivalentTag": "neon_cyber"
        }),
    );
    assert_eq!(created["emoji"]["imageRef"], "/tmp/stickers/neon.png");
    assert_eq!(created["emoji"]["equivalentTag"], "neon_cyber");

    // Edit label and reorder to highest display priority (sortOrder 0).
    let updated = ok_data(
        &engine,
        "reactions.emoji.upsert",
        json!({
            "emojiId": "custom_neon",
            "label": "赛博霓虹",
            "equivalentTag": "neon_cyber"
        }),
    );
    assert_eq!(updated["emoji"]["label"], "赛博霓虹");
    let reordered = ok_data(
        &engine,
        "reactions.emoji.reorder",
        json!({ "emojiIds": ["custom_neon", "heart", "fire"] }),
    );
    assert_eq!(reordered["items"][0]["emojiId"], "custom_neon");

    // Assign custom emoji + 'heart' to pixiv:501 -> custom_neon sorts first!
    ok_data(
        &engine,
        "reactions.set",
        json!({
            "subjectType": "artwork",
            "subjectKey": "pixiv:501",
            "emojiIds": ["heart", "custom_neon"]
        }),
    );
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "subjectKey": "pixiv:501" })
        )["emojiIds"],
        json!(["custom_neon", "heart"])
    );

    // 3. collection.filter interoperates via equivalentTag across tag, keyword, and query.
    let items = json!([
        {"id": "501", "sourceId": "pixiv", "title": "Cityscape", "tags": ["scenery"]},
        {"id": "502", "sourceId": "pixiv", "title": "Forest", "tags": ["nature"]}
    ]);
    for filter_params in [
        json!({ "items": items, "tag": "neon_cyber" }),
        json!({ "items": items, "keyword": "neon_cyber" }),
        json!({ "items": items, "query": "neon_cyber -nature" }),
    ] {
        let filtered = ok_data(&engine, "collection.filter", filter_params);
        assert_eq!(filtered["totalCount"], 1);
        assert_eq!(filtered["items"][0]["id"], "501");
    }

    // 4. Delete custom emoji -> disappears from active catalog and subject reactions.
    assert_eq!(
        ok_data(
            &engine,
            "reactions.emoji.delete",
            json!({ "emojiId": "custom_neon" })
        )["deleted"],
        true
    );
    assert_eq!(
        ok_data(
            &engine,
            "reactions.get",
            json!({ "subjectType": "artwork", "subjectKey": "pixiv:501" })
        )["emojiIds"],
        json!(["heart"])
    );
}

#[test]
fn ratings_unify_with_keep_undo_artist_merge_filter_and_sort_unrated_last() {
    let engine = LocalEngine::open_in_memory().expect("open in memory");

    // 1. Setting artwork rating auto-enters Keep (explicitKeep=false).
    let rated = ok_data(
        &engine,
        "reactions.rating.set",
        json!({ "subjectType": "artwork", "subjectKey": "pixiv:901", "rating": 8.64 }),
    );
    assert_eq!(rated["rating"], 8.6);
    assert_eq!(rated["isKept"], true);
    assert_eq!(rated["explicitKeep"], false);
    assert_eq!(rated["autoEnteredKeep"], true);

    // 2. Adding and removing the last emoji preserves Keep while rating remains.
    ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artwork", "subjectKey": "pixiv:901", "emojiId": "fire" }),
    );
    let rem_emoji = ok_data(
        &engine,
        "reactions.toggle",
        json!({ "subjectType": "artwork", "subjectKey": "pixiv:901", "emojiId": "fire" }),
    );
    assert_eq!(rem_emoji["isKept"], true);
    assert_eq!(rem_emoji["autoExitedKeep"], false);

    // 3. Clearing rating when no emojis remain auto-exits Keep; undo restores both rating and Keep.
    let cleared = ok_data(
        &engine,
        "reactions.rating.set",
        json!({ "subjectType": "artwork", "subjectKey": "pixiv:901", "rating": null }),
    );
    assert_eq!(cleared["rating"], serde_json::Value::Null);
    assert_eq!(cleared["isKept"], false);
    assert_eq!(cleared["autoExitedKeep"], true);
    let undo_tok = cleared["undoToken"].as_str().expect("undo token");
    ok_data(&engine, "reactions.undo", json!({ "undoToken": undo_tok }));
    let restored = ok_data(
        &engine,
        "reactions.get",
        json!({ "subjectType": "artwork", "subjectKey": "pixiv:901" }),
    );
    assert_eq!(restored["rating"], 8.6);
    assert_eq!(restored["isKept"], true);

    // 4. Plain keep vs rated keep counts in vault summary.
    ok_data(
        &engine,
        "keep.add",
        json!({ "artworkId": 902, "sourceId": "pixiv", "nativeId": "902" }),
    );
    ok_data(
        &engine,
        "reactions.rating.set",
        json!({ "subjectType": "artwork", "subjectKey": "pixiv:903", "rating": 9.8 }),
    );
    let summary = ok_data(&engine, "reactions.keep_vault.summary", json!({}));
    assert_eq!(summary["totalKept"], 3);
    assert_eq!(summary["plainKeepCount"], 1);
    assert_eq!(summary["ratedKeepCount"], 2);

    // 5. Artist cross-site link merges artist ratings while isolating from artwork scope.
    ok_data(
        &engine,
        "reactions.rating.set",
        json!({ "subjectType": "artist", "artistId": "77", "rating": 7.5 }),
    );
    ok_data(
        &engine,
        "reactions.rating.set",
        json!({ "subjectType": "artist", "artistId": "booru:kemono:fanbox:77", "rating": 9.2 }),
    );
    ok_data(
        &engine,
        "artist.link",
        json!({ "workspaceId": "77", "targetWorkspaceId": "booru:kemono:fanbox:77" }),
    );
    let linked_artist = ok_data(
        &engine,
        "reactions.get",
        json!({ "subjectType": "artist", "workspaceId": "77" }),
    );
    assert_eq!(linked_artist["subjectKey"], "identity:pixiv:77");
    assert_eq!(linked_artist["rating"], 9.2);

    // 6. Collection filter & sorting keep unrated items last in both desc and asc.
    let items = json!([
        { "id": "902", "sourceId": "pixiv", "title": "Plain" },
        { "id": "901", "sourceId": "pixiv", "title": "Mid" },
        { "id": "903", "sourceId": "pixiv", "title": "High" }
    ]);
    let desc = ok_data(
        &engine,
        "collection.filter",
        json!({ "items": items, "sort": "rating_desc" }),
    );
    assert_eq!(
        desc["items"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v["id"].as_str().unwrap())
            .collect::<Vec<_>>(),
        vec!["903", "901", "902"]
    );
    let asc = ok_data(
        &engine,
        "collection.filter",
        json!({ "items": items, "sort": "rating_asc" }),
    );
    assert_eq!(
        asc["items"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v["id"].as_str().unwrap())
            .collect::<Vec<_>>(),
        vec!["901", "903", "902"]
    );
    let ranged = ok_data(
        &engine,
        "collection.filter",
        json!({ "items": items, "reactionFilter": { "minRating": 9.0, "maxRating": 10.0 } }),
    );
    assert_eq!(ranged["totalCount"], 1);
    assert_eq!(ranged["items"][0]["id"], "903");
    let plain_only = ok_data(
        &engine,
        "collection.filter",
        json!({ "items": items, "reactionFilter": { "keepScope": "plain_keep_only" } }),
    );
    assert_eq!(plain_only["totalCount"], 1);
    assert_eq!(plain_only["items"][0]["id"], "902");
}
