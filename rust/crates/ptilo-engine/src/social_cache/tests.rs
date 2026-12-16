use std::time::Duration;

use serde_json::json;

use super::media::{MEDIA_KIND_AVATAR, MEDIA_KIND_IMAGE, sniff_image_mime};
use super::{SITE_TELEGRAM, SITE_X, SocialCacheStore};

#[test]
fn derives_isolated_freya_cache_paths_outside_ptilo_database() {
    let ptilo_db = std::path::Path::new("/tmp/freya/projects/ptilo/database/ptilo_rust.db");
    let (db_path, media_root) = SocialCacheStore::derive_paths(ptilo_db);
    assert_eq!(
        db_path,
        std::path::Path::new("/tmp/freya/projects/ptilo/cache/social_cache/social_cache.db")
    );
    assert_eq!(
        media_root,
        std::path::Path::new("/tmp/freya/projects/ptilo/cache/social_cache/media")
    );
}

#[test]
fn telegram_chats_messages_users_and_fts5_search_work() {
    let store = SocialCacheStore::open_in_memory().expect("open in-memory social cache");
    let chats = vec![
        json!({
            "id": -1001234567890i64,
            "title": "Arknights Art Channel",
            "username": "ark_art",
            "kind": "channel",
            "unreadCount": 3
        }),
        json!({
            "id": 987654321i64,
            "title": "Alice Artist",
            "username": "alice_draws",
            "kind": "user",
            "unreadCount": 0
        }),
    ];
    assert_eq!(store.tg_upsert_chats(None, &chats).unwrap(), 2);
    assert_eq!(
        store.tg_list_chats(None, Some("alice"), 10).unwrap().len(),
        1
    );

    let msgs = vec![
        json!({
            "id": 101,
            "chatId": -1001234567890i64,
            "senderId": 42,
            "senderName": "Ptilopsis",
            "senderUsername": "ptilopsis_owl",
            "text": "New watercolor commission finished!",
            "mediaType": "photo",
            "timestampMs": 1_700_000_000_000i64
        }),
        json!({
            "id": 102,
            "chatId": -1001234567890i64,
            "senderId": 42,
            "senderName": "Ptilopsis",
            "text": "Sketch wip for winter event",
            "timestampMs": 1_700_000_005_000i64
        }),
    ];
    assert_eq!(store.tg_upsert_messages(None, None, &msgs).unwrap(), 2);

    // Extracted sender identity automatically lands in tg_users
    let users = store.tg_list_users(None, Some("ptilopsis"), 10).unwrap();
    assert_eq!(users.len(), 1);
    assert_eq!(users[0]["userId"], 42);

    // History pagination matches Telegram newest-first order
    let page1 = store
        .tg_list_history(None, -1001234567890, None, 1)
        .unwrap();
    assert_eq!(page1["items"][0]["id"], 102);
    assert_eq!(page1["nextBeforeMessageId"], 102);
    let page2 = store
        .tg_list_history(None, -1001234567890, Some(102), 5)
        .unwrap();
    assert_eq!(page2["items"].as_array().unwrap().len(), 1);
    assert_eq!(page2["items"][0]["id"], 101);
    assert!(page2["nextBeforeMessageId"].is_null());

    // FTS5 search hits and reflects edits & deletes via triggers
    let hits = store
        .tg_search_messages(None, "watercolor", Some(-1001234567890), 10)
        .unwrap();
    assert_eq!(hits.len(), 1);
    assert_eq!(hits[0]["id"], 101);

    assert!(
        store
            .tg_update_message_text(None, -1001234567890, 101, "Oil painting finished!")
            .unwrap()
    );
    assert!(
        store
            .tg_search_messages(None, "watercolor", None, 10)
            .unwrap()
            .is_empty()
    );
    assert_eq!(
        store
            .tg_search_messages(None, "painting", None, 10)
            .unwrap()
            .len(),
        1
    );

    assert!(store.tg_delete_message(None, -1001234567890, 101).unwrap());
    assert!(
        store
            .tg_search_messages(None, "painting", None, 10)
            .unwrap()
            .is_empty()
    );
}

#[test]
fn x_timeline_dedup_fts5_users_and_dms_work() {
    let store = SocialCacheStore::open_in_memory().expect("open in-memory social cache");
    let post1 = json!({
        "id": "19001",
        "text": "Sunset over Rhodes Island #arknights",
        "createdAtMs": 1_700_000_010_000i64,
        "author": {
            "id": "u1",
            "handle": "artist_alpha",
            "displayName": "Artist Alpha"
        }
    });
    let post2 = json!({
        "id": "19002",
        "text": "Character sheet draft",
        "createdAtMs": 1_700_000_020_000i64,
        "author": {
            "id": "u2",
            "handle": "beta_ink",
            "displayName": "Beta Ink"
        }
    });

    assert_eq!(
        store
            .x_record_timeline_page(None, "for_you", &[post1.clone(), post2.clone()], Some("cur_1"))
            .unwrap(),
        2
    );
    // Recording a second batch containing post1 again deduplicates in x_posts and x_list_timeline
    assert_eq!(
        store
            .x_record_timeline_page(None, "for_you", &[post1], Some("cur_2"))
            .unwrap(),
        1
    );

    let timeline = store.x_list_timeline(None, "for_you", 20).unwrap();
    let items = timeline["items"].as_array().unwrap();
    assert_eq!(items.len(), 2);
    assert_eq!(items[0]["id"], "19001");
    assert_eq!(items[1]["id"], "19002");
    assert_eq!(timeline["nextCursor"], "cur_2");

    let by_handle = store
        .x_get_user(None, None, Some("@ARTIST_ALPHA"))
        .unwrap()
        .expect("cached user by handle");
    assert_eq!(by_handle["id"], "u1");

    let fts = store.x_search_posts(None, "Rhodes", 10).unwrap();
    assert_eq!(fts.len(), 1);
    assert_eq!(fts[0]["id"], "19001");

    let dms = vec![json!({
        "id": "dm_1",
        "senderId": "u1",
        "text": "Thanks for the commission inquiry!",
        "sentAtMs": 1_700_000_050_000i64
    })];
    assert_eq!(store.x_upsert_dm_messages(None, "room_42", &dms).unwrap(), 1);
    assert_eq!(store.x_list_dm_messages(None, "room_42", 10).unwrap().len(), 1);
}

#[test]
fn disk_media_pool_video_chunks_lru_eviction_and_site_wipe_work() {
    let tmp = tempfile::tempdir().expect("tempdir");
    let db_path = tmp.path().join("social_cache.db");
    let media_dir = tmp.path().join("media");
    let store = SocialCacheStore::open(&db_path, &media_dir).expect("open disk social cache");

    let png_bytes = vec![0x89, b'P', b'N', b'G', 1, 2, 3, 4, 5, 6];
    assert_eq!(sniff_image_mime(&png_bytes), "image/png");

    let p1 = store
        .put_media(
            SITE_TELEGRAM,
            None,
            MEDIA_KIND_IMAGE,
            "tg:msg_img:1:10:full",
            "image/png",
            &png_bytes,
            None,
        )
        .unwrap()
        .expect("disk path");
    assert!(p1.exists());
    std::thread::sleep(Duration::from_millis(5));

    let p2 = store
        .put_media(
            SITE_TELEGRAM,
            None,
            MEDIA_KIND_AVATAR,
            "tg:chat_photo:1",
            "image/jpeg",
            &[0xFF, 0xD8, 0xFF, 9, 8, 7, 6, 5, 4, 3],
            None,
        )
        .unwrap()
        .expect("disk path");
    assert!(p2.exists());

    // Sparse video chunks
    store
        .put_video_chunk(SITE_TELEGRAM, None, "tg_vid_1_99", 0, &[1u8; 64])
        .unwrap();
    store
        .put_video_chunk(SITE_TELEGRAM, None, "tg_vid_1_99", 2, &[2u8; 64])
        .unwrap();
    assert_eq!(
        store
            .get_video_chunk(SITE_TELEGRAM, "tg_vid_1_99", 2)
            .unwrap()
            .as_deref(),
        Some(&[2u8; 64][..])
    );
    assert!(
        store
            .get_video_chunk(SITE_TELEGRAM, "tg_vid_1_99", 1)
            .unwrap()
            .is_none()
    );

    // Touch p1 so p2 becomes the oldest image/avatar, then prune image quota to 12 bytes
    std::thread::sleep(Duration::from_millis(5));
    let hit = store.get_media("tg:msg_img:1:10:full").unwrap().unwrap();
    assert_eq!(hit.bytes, png_bytes);

    let prune_report = store.prune_media(Some(12), Some(1024)).unwrap();
    assert_eq!(prune_report["evictedImageFiles"], 1);
    assert!(!p2.exists(), "LRU oldest file should be removed from disk");
    assert!(p1.exists(), "recently accessed file should survive");

    // Put an X media entry to verify site-scoped logout wipe does not touch X
    let x_path = store
        .put_media(
            SITE_X,
            None,
            MEDIA_KIND_IMAGE,
            "x:img:19001:0",
            "image/png",
            &png_bytes,
            None,
        )
        .unwrap()
        .expect("x disk path");
    assert!(x_path.exists());

    // Wiping Telegram removes all Telegram rows and disk files while keeping X intact
    let wipe = store.wipe_site(SITE_TELEGRAM, None).unwrap();
    assert!(wipe["removedMediaFiles"].as_u64().unwrap() >= 3);
    assert!(!p1.exists());
    assert!(x_path.exists());

    let stats = store.stats().unwrap();
    assert_eq!(stats["media"]["totalFiles"], 1);
}

#[tokio::test]
async fn local_engine_exposes_social_cache_rpcs_end_to_end() {
    let svc = crate::VendorPixivService::with_in_memory().expect("in-memory service");
    svc.local
        .social_cache
        .tg_upsert_chats(
            None,
            &[json!({ "id": 777, "title": "Studio Chat", "kind": "group" })],
        )
        .unwrap();

    let stats = svc
        .dispatch_json("social_cache.stats", &json!({}))
        .await
        .expect("stats rpc");
    assert_eq!(stats["ok"], true);
    assert_eq!(stats["data"]["telegram"]["chats"], 1);

    let chats = svc
        .dispatch_json("social_cache.telegram.chats", &json!({ "query": "Studio" }))
        .await
        .expect("chats rpc");
    assert_eq!(chats["data"]["items"].as_array().unwrap().len(), 1);

    let cleared = svc
        .dispatch_json("social_cache.clear", &json!({ "site": "telegram" }))
        .await
        .expect("clear rpc");
    assert_eq!(cleared["ok"], true);

    let stats_after = svc
        .dispatch_json("social_cache.stats", &json!({}))
        .await
        .expect("stats after");
    assert_eq!(stats_after["data"]["telegram"]["chats"], 0);
}
