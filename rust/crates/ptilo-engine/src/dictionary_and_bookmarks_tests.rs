use std::collections::BTreeMap;

use freya_core::FreyaLayout;
use pixiv_client::{ClientConfig, Config};
use serde_json::json;
use tempfile::tempdir;
use tokio::io::{AsyncBufReadExt, AsyncReadExt, AsyncWriteExt, BufReader};
use tokio::net::TcpListener;

use crate::{LocalEngine, VendorPixivService};

#[derive(Clone)]
struct MockRule {
    expected_method: &'static str,
    expected_path: String,
    response_body: String,
}

async fn spawn_http_script(
    rules: Vec<MockRule>,
) -> (String, tokio::task::JoinHandle<Vec<(String, String)>>) {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let addr = listener.local_addr().unwrap();
    let handle = tokio::spawn(async move {
        let mut recorded = Vec::new();
        for rule in rules {
            let (stream, _) = listener.accept().await.unwrap();
            let mut reader = BufReader::new(stream);
            let mut req_line = String::new();
            reader.read_line(&mut req_line).await.unwrap();
            let mut parts = req_line.split_whitespace();
            let method = parts.next().unwrap_or("");
            let path = parts.next().unwrap_or("");
            assert_eq!(
                method, rule.expected_method,
                "unexpected HTTP method on {path}"
            );
            assert_eq!(path, rule.expected_path, "unexpected HTTP path");

            let mut content_length = 0usize;
            loop {
                let mut hdr = String::new();
                let n = reader.read_line(&mut hdr).await.unwrap();
                assert!(n > 0);
                if hdr == "\r\n" {
                    break;
                }
                if let Some((k, v)) = hdr.split_once(':')
                    && k.eq_ignore_ascii_case("content-length")
                {
                    content_length = v.trim().parse().unwrap_or(0);
                }
            }
            let mut body_bytes = vec![0u8; content_length];
            reader.read_exact(&mut body_bytes).await.unwrap();
            let body_str = String::from_utf8_lossy(&body_bytes).to_string();
            recorded.push((path.to_string(), body_str));

            let resp = format!(
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                rule.response_body.len(),
                rule.response_body
            );
            reader
                .into_inner()
                .write_all(resp.as_bytes())
                .await
                .unwrap();
        }
        recorded
    });
    (format!("http://{addr}"), handle)
}

#[tokio::test]
async fn dictionary_rpc_import_lookup_override_rollback_and_map_query_use_freya_isolation() {
    let tmp = tempdir().unwrap();
    let freya_root = tmp.path().join(".freya");
    let layout = FreyaLayout::new(&freya_root);
    freya_core::ensure_root_skeleton(&layout).unwrap();

    // Seed ptilo_rust.db with user_version = 14 to verify zero interference
    if let Some(p) = layout.ptilo_rust_db_path().parent() {
        std::fs::create_dir_all(p).unwrap();
    }
    {
        let conn = rusqlite::Connection::open(layout.ptilo_rust_db_path()).unwrap();
        conn.execute_batch("PRAGMA user_version = 14;").unwrap();
    }

    let svc = VendorPixivService::with_freya_layout(&layout).unwrap();
    let dan_v1 = tmp.path().join("dan_v1.jsonl");
    let dan_v2 = tmp.path().join("dan_v2.jsonl");
    let cross = tmp.path().join("cross.jsonl");

    std::fs::write(
        &dan_v1,
        r#"{"raw_tag":"blue_eyes","canonical_tag":"blue_eyes","aliases":["azure_eyes"],"cn_name":"蓝眼睛","post_count":90000}"#,
    )
    .unwrap();
    std::fs::write(
        &dan_v2,
        r#"{"raw_tag":"blue_eyes","canonical_tag":"blue_eyes","aliases":["azure_eyes"],"cn_name":"蓝眸v2","post_count":91000}"#,
    )
    .unwrap();
    std::fs::write(
        &cross,
        r#"{"source_site":"e621","source_canonical":"amber_eyes","target_site":"pixiv","target_canonical":"琥珀眼","confidence":0.95}"#,
    )
    .unwrap();

    svc.dispatch_json(
        "dictionary.import",
        &json!({
            "site": "danbooru",
            "format": "jsonl_patch",
            "path": dan_v1,
            "revision": "rev1",
            "mergeWithActive": false,
        }),
    )
    .await
    .unwrap();
    svc.dispatch_json(
        "dictionary.import",
        &json!({
            "site": "cross_links",
            "format": "cross_links_jsonl",
            "path": cross,
            "revision": "cl1",
        }),
    )
    .await
    .unwrap();

    // Verify map_query and tag_exchange consume DictionaryStore first
    let mapped = svc
        .dispatch_json(
            "tags.map_query",
            &json!({ "query": "蓝眼睛", "sourceId": "booru.danbooru" }),
        )
        .await
        .unwrap();
    assert_eq!(mapped["data"]["effectiveQuery"], "blue_eyes");

    let cands = svc
        .dispatch_json(
            "booru.tag_candidates",
            &json!({ "sourceId": "e621", "targetId": "pixiv", "tags": ["amber_eyes"] }),
        )
        .await
        .unwrap();
    assert_eq!(cands["data"]["candidates"]["amber_eyes"], json!(["琥珀眼"]));

    // Override survives v2 import and rollback
    svc.dispatch_json(
        "dictionary.override.set",
        &json!({
            "site": "danbooru",
            "rawTag": "blue_eyes",
            "locale": "zh_CN",
            "displayName": "锁定蓝眼",
            "isLocked": true,
        }),
    )
    .await
    .unwrap();
    svc.dispatch_json(
        "dictionary.import",
        &json!({
            "site": "danbooru",
            "format": "jsonl_patch",
            "path": dan_v2,
            "revision": "rev2",
            "mergeWithActive": false,
        }),
    )
    .await
    .unwrap();
    let rb = svc
        .dispatch_json(
            "dictionary.rollback",
            &json!({ "site": "danbooru", "revision": "rev1" }),
        )
        .await
        .unwrap();
    assert_eq!(rb["data"]["activeRev"], "rev1");

    let lookup = svc
        .dispatch_json(
            "tags.lookup",
            &json!({ "site": "danbooru", "tag": "azure_eyes" }),
        )
        .await
        .unwrap();
    assert_eq!(lookup["data"]["found"], true);
    assert_eq!(lookup["data"]["card"]["canonicalTag"], "blue_eyes");
    assert_eq!(
        lookup["data"]["card"]["preferredDisplay"]["displayName"],
        "锁定蓝眼"
    );

    // Verify Layer 3 DB & shared manifest locations + Room v14 preserved
    assert!(
        layout
            .shared_ptilo_dictionaries_dir()
            .join("manifest.json")
            .is_file()
    );
    assert!(layout.ptilo_tag_user_db_path().is_file());
    let uv: i64 = rusqlite::Connection::open(layout.ptilo_rust_db_path())
        .unwrap()
        .query_row("PRAGMA user_version;", [], |r| r.get(0))
        .unwrap();
    assert_eq!(uv, 14);
}

#[tokio::test]
async fn enrichment_defaults_off_and_supports_opt_in_pixiv_web_ajax_and_llm_fallback() {
    let svc = VendorPixivService::with_in_memory().unwrap();

    // Default: offline-only, no network calls even for unknown tags
    let offline = svc
        .dispatch_json(
            "tags.translate_batch",
            &json!({ "site": "pixiv", "tags": ["星屑の海"] }),
        )
        .await
        .unwrap();
    assert_eq!(offline["data"]["onlineLookupUsed"], false);
    assert_eq!(offline["data"]["llmFallbackUsed"], false);
    assert_eq!(offline["data"]["items"][0]["found"], false);

    // Mock server for Pixiv Web AJAX + loopback OpenAI-compatible chat completions
    let (base, handle) = spawn_http_script(vec![
        MockRule {
            expected_method: "GET",
            expected_path: "/ajax/tag/info?tag=starry_ajax&lang=zh".into(),
            response_body: r#"{"error":false,"body":{"tagTranslation":{"starry_ajax":{"zh":"繁星","en":"starry","romaji":"hoshi"}}}}"#.into(),
        },
        MockRule {
            expected_method: "GET",
            expected_path: "/ajax/tag/info?tag=unknown_llm_tag&lang=zh".into(),
            response_body: r#"{"error":false,"body":{"tagTranslation":{}}}"#.into(),
        },
        MockRule {
            expected_method: "POST",
            expected_path: "/chat/completions".into(),
            response_body: r#"{"choices":[{"message":{"content":"星尘回退译名"}}]}"#.into(),
        },
    ])
    .await;

    let enriched = svc
        .dispatch_json(
            "tags.translate_batch",
            &json!({
                "site": "pixiv",
                "tags": ["starry_ajax", "unknown_llm_tag"],
                "allowOnlineLookup": true,
                "allowLlmFallback": true,
                "pixivWebBaseUrl": base,
                "llmProvider": {
                    "provider": "local_model",
                    "baseUrl": base,
                    "model": "qwen-test"
                }
            }),
        )
        .await
        .unwrap();

    let recorded = handle.await.unwrap();
    assert_eq!(recorded.len(), 3);
    assert_eq!(enriched["data"]["onlineLookupUsed"], true);
    assert_eq!(enriched["data"]["llmFallbackUsed"], true);
    assert_eq!(enriched["data"]["items"][0]["displayName"], "繁星");
    assert_eq!(
        enriched["data"]["items"][0]["card"]["preferredDisplay"]["source"],
        "site_native"
    );
    assert_eq!(enriched["data"]["items"][1]["displayName"], "星尘回退译名");
    assert_eq!(
        enriched["data"]["items"][1]["card"]["preferredDisplay"]["source"],
        "llm_fallback"
    );

    // User manual override cleanly outranks cached LLM & online translations
    svc.dispatch_json(
        "dictionary.override.set",
        &json!({
            "site": "pixiv",
            "rawTag": "unknown_llm_tag",
            "displayName": "人工定稿",
        }),
    )
    .await
    .unwrap();
    let after = svc
        .dispatch_json(
            "tags.lookup",
            &json!({ "site": "pixiv", "tag": "unknown_llm_tag" }),
        )
        .await
        .unwrap();
    assert_eq!(
        after["data"]["card"]["preferredDisplay"]["displayName"],
        "人工定稿"
    );
}

#[tokio::test]
async fn pixiv_bookmark_tags_add_list_detail_rename_delete_and_unified_inspect() {
    let (host, handle) = spawn_http_script(vec![
        MockRule {
            expected_method: "POST",
            expected_path: "/v2/illust/bookmark/add".into(),
            response_body: "{}".into(),
        },
        MockRule {
            expected_method: "GET",
            expected_path: "/v1/user/bookmarks/illust?user_id=7&restrict=public&tag=%E5%88%9D%E9%9F%B3%E3%83%9F%E3%82%AF".into(),
            response_body: r#"{"illusts":[{"id":101,"title":"T1","user":{"id":2,"name":"U1"},"tags":[{"name":"初音ミク","translated_name":"初音未来"}]}],"next_url":null}"#.into(),
        },
        MockRule {
            expected_method: "GET",
            expected_path: "/v1/user/bookmark-tags/illust?user_id=7&restrict=public".into(),
            response_body: r#"{"bookmark_tags":[{"name":"old_label","count":3},{"name":"keep_label","count":1}],"next_url":null}"#.into(),
        },
        MockRule {
            expected_method: "GET",
            expected_path: "/v2/illust/bookmark/detail?illust_id=101".into(),
            response_body: r#"{"bookmark_detail":{"is_bookmarked":true,"restrict":"private","tags":[{"name":"old_label","is_registered":true},{"name":"keep_label","is_registered":true},{"name":"unselected_tag","is_registered":false}]}}"#.into(),
        },
        MockRule {
            expected_method: "POST",
            expected_path: "/v2/illust/bookmark/add".into(),
            response_body: "{}".into(),
        },
        MockRule {
            expected_method: "GET",
            expected_path: "/v2/illust/bookmark/detail?illust_id=101".into(),
            response_body: r#"{"bookmark_detail":{"is_bookmarked":true,"restrict":"private","tags":[{"name":"keep_label","is_registered":true},{"name":"new_label","is_registered":true}]}}"#.into(),
        },
    ])
    .await;

    let leak_host = Box::leak(host.into_boxed_str());
    let svc = VendorPixivService::with_config(
        LocalEngine::open_in_memory().unwrap(),
        Config {
            host: leak_host,
            auth_host: leak_host,
            ..Default::default()
        },
        ClientConfig {
            timeout: std::time::Duration::from_secs(3),
            ..Default::default()
        },
    );
    svc.dispatch_json(
        "auth.save_session",
        &json!({ "userId": 7, "userName": "Tester", "accessToken": "tok", "refreshToken": "ref" }),
    )
    .await
    .unwrap();

    // 1. bookmark.add sends repeated tags[]
    let add_res = svc
        .dispatch_json(
            "bookmark.add",
            &json!({ "illustId": 101, "restrict": "public", "tags": ["初音ミク", "blue eyes"] }),
        )
        .await
        .unwrap();
    assert_eq!(add_res["data"]["bookmarked"], true);

    // 2. bookmark.list passes tag filter AND passively caches translated_name ("初音ミク" -> "初音未来")
    let list_res = svc
        .dispatch_json(
            "bookmark.list",
            &json!({ "restrict": "public", "tag": "初音ミク" }),
        )
        .await
        .unwrap();
    assert_eq!(list_res["data"]["items"][0]["id"], 101);

    let cached_miku = svc
        .dispatch_json(
            "tags.lookup",
            &json!({ "site": "pixiv", "tag": "初音ミク" }),
        )
        .await
        .unwrap();
    assert_eq!(
        cached_miku["data"]["card"]["preferredDisplay"]["displayName"],
        "初音未来"
    );

    // 3. bookmark.tags.list
    let tags_res = svc
        .dispatch_json("bookmark.tags.list", &json!({ "restrict": "public" }))
        .await
        .unwrap();
    assert_eq!(tags_res["data"]["tags"][0]["name"], "old_label");
    assert_eq!(tags_res["data"]["tags"][0]["count"], 3);

    // 4. bookmark.tag.rename fetches live detail, preserves private restrict & keep_label, removes unselected_tag & old_label
    let rename_res = svc
        .dispatch_json(
            "bookmark.tag.rename",
            &json!({ "fromTag": "old_label", "toTag": "new_label", "restrict": "public", "illustIds": [101] }),
        )
        .await
        .unwrap();
    assert_eq!(rename_res["data"]["updatedCount"], 1);

    // 5. bookmarks.local_tags.patch + bookmarks.inspect keep remote & local tags separated
    svc.dispatch_json(
        "bookmarks.local_tags.patch",
        &json!({ "source": "pixiv", "workId": "101", "addTags": ["精选构图"] }),
    )
    .await
    .unwrap();
    let inspected = svc
        .dispatch_json(
            "bookmarks.inspect",
            &json!({ "source": "pixiv", "workId": "101" }),
        )
        .await
        .unwrap();
    assert_eq!(inspected["data"]["restrict"], "private");
    assert_eq!(
        inspected["data"]["remoteTags"],
        json!(["keep_label", "new_label"])
    );
    assert_eq!(inspected["data"]["localTags"], json!(["精选构图"]));

    let recorded = handle.await.unwrap();
    let add_pairs: Vec<(String, String)> = url::form_urlencoded::parse(recorded[0].1.as_bytes())
        .map(|(k, v)| (k.into_owned(), v.into_owned()))
        .collect();
    assert!(add_pairs.contains(&("tags[]".into(), "初音ミク".into())));
    assert!(add_pairs.contains(&("tags[]".into(), "blue eyes".into())));

    let rename_pairs: Vec<(String, String)> = url::form_urlencoded::parse(recorded[4].1.as_bytes())
        .map(|(k, v)| (k.into_owned(), v.into_owned()))
        .collect();
    assert!(rename_pairs.contains(&("restrict".into(), "private".into())));
    assert!(rename_pairs.contains(&("tags[]".into(), "keep_label".into())));
    assert!(rename_pairs.contains(&("tags[]".into(), "new_label".into())));
    assert!(
        !rename_pairs
            .iter()
            .any(|(_, v)| v == "old_label" || v == "unselected_tag")
    );

    // Keep unused warning away for BTreeMap import check
    let _ = BTreeMap::<String, String>::new();
}

#[tokio::test]
async fn pawchive_passive_tag_observation_is_isolated_by_service() {
    let (base, handle) = spawn_http_script(vec![MockRule {
        expected_method: "GET",
        expected_path: "/api/v1/fanbox/user/999/posts?o=0".into(),
        response_body: r#"[{"id":"11","user":"999","service":"fanbox","title":"Post1","tags":["fanbox_tag","差分"]}]"#.into(),
    }])
    .await;

    let svc = VendorPixivService::with_in_memory().unwrap();
    let posts = svc
        .dispatch_json(
            "pawchive.creator_posts",
            &json!({
                "sourceId": "pawchive",
                "baseUrl": base,
                "service": "fanbox",
                "artistId": "999",
                "limit": 20,
            }),
        )
        .await
        .unwrap();
    assert_eq!(posts["data"]["items"].as_array().unwrap().len(), 1);
    let _ = handle.await.unwrap();

    let fanbox_obs = svc
        .dispatch_json(
            "tags.archive.observed_list",
            &json!({ "site": "pawchive", "service": "fanbox" }),
        )
        .await
        .unwrap();
    assert_eq!(fanbox_obs["data"]["count"], 4);
    let obs_tags: Vec<&str> = fanbox_obs["data"]["items"]
        .as_array()
        .unwrap()
        .iter()
        .filter_map(|i| i["rawTag"].as_str())
        .collect();
    assert!(obs_tags.contains(&"fanbox_tag"));
    assert!(obs_tags.contains(&"差分"));

    let patreon_obs = svc
        .dispatch_json(
            "tags.archive.observed_list",
            &json!({ "site": "pawchive", "service": "patreon" }),
        )
        .await
        .unwrap();
    assert_eq!(patreon_obs["data"]["count"], 0);
}

#[tokio::test]
async fn layer3_tag_dictionary_cloud_sync_tombstones_flags_and_zip_roundtrip() {
    use crate::cloud_and_oauth::{
        SyncConflictPolicy, merge_sync_snapshots, merge_sync_snapshots_with_flags,
    };
    use crate::sync_backup_domains::SyncIncludeFlags;

    let tmp_a = tempdir().unwrap();
    let freya_a = tmp_a.path().join(".freya");
    let layout_a = FreyaLayout::new(&freya_a);
    freya_core::ensure_root_skeleton(&layout_a).unwrap();
    std::fs::create_dir_all(layout_a.ptilo_rust_db_path().parent().unwrap()).unwrap();
    {
        let c = rusqlite::Connection::open(layout_a.ptilo_rust_db_path()).unwrap();
        c.execute_batch("PRAGMA user_version = 14;").unwrap();
    }
    let svc_a = VendorPixivService::with_freya_layout(&layout_a).unwrap();

    // Seed Layer 1/2 public dictionary + Layer 3 online cache + Layer 3 user assets
    let dan_jsonl = tmp_a.path().join("dan.jsonl");
    std::fs::write(
        &dan_jsonl,
        r#"{"raw_tag":"blue_eyes","canonical_tag":"blue_eyes","cn_name":"蓝瞳","post_count":1000}"#,
    )
    .unwrap();
    svc_a
        .dispatch_json(
            "dictionary.import",
            &json!({
                "site": "danbooru",
                "inputFormat": "jsonl_patch",
                "path": dan_jsonl,
                "revision": "pub1",
            }),
        )
        .await
        .unwrap();
    svc_a
        .local
        .dictionary()
        .upsert_online_cache(
            "pixiv",
            None,
            "transient_only",
            "zh_CN",
            "不应同步",
            "",
            "",
            "",
            ptilo_dictionary::TranslationSource::OnlineCache,
            "r1",
            0.7,
            None,
        )
        .unwrap();
    svc_a
        .local
        .dictionary()
        .record_observed_archive_tags("pawchive", "fanbox", "c1", &["transient_obs".into()])
        .unwrap();

    svc_a
        .dispatch_json(
            "dictionary.override.set",
            &json!({
                "site": "danbooru",
                "rawTag": "blue_eyes",
                "locale": "zh_CN",
                "displayName": "碧眼覆盖",
                "isLocked": true,
                "note": "cloud sync note",
            }),
        )
        .await
        .unwrap();
    svc_a
        .dispatch_json(
            "dictionary.alias.add",
            &json!({
                "site": "danbooru",
                "alias": "cobalt_eyes",
                "targetCanonical": "blue_eyes",
                "locale": "zh_CN",
            }),
        )
        .await
        .unwrap();
    svc_a
        .dispatch_json(
            "bookmarks.local_tags.patch",
            &json!({
                "source": "danbooru",
                "workId": "777",
                "addTags": ["精选", "高光参考"],
            }),
        )
        .await
        .unwrap();

    // Snapshot includes Layer 3 overrides/aliases/localTags, never public dict or transient caches
    let (_, _, snap_a_str) = svc_a.local.load_sync_state().unwrap();
    let snap_a: serde_json::Value = serde_json::from_str(&snap_a_str).unwrap();
    assert!(!snap_a_str.contains("transient_only"));
    assert!(!snap_a_str.contains("transient_obs"));
    assert_eq!(
        snap_a["tagDictionaryUser"]["overrides"]
            .as_array()
            .unwrap()
            .len(),
        1
    );
    assert_eq!(
        snap_a["tagDictionaryUser"]["aliases"]
            .as_array()
            .unwrap()
            .len(),
        1
    );
    assert_eq!(
        snap_a["tagDictionaryUser"]["bookmarkLocalTags"]
            .as_array()
            .unwrap()
            .len(),
        2
    );

    // Device B pulls snapshot -> restores all Layer 3 user assets -> pending changes == 0
    let tmp_b = tempdir().unwrap();
    let freya_b = tmp_b.path().join(".freya");
    let layout_b = FreyaLayout::new(&freya_b);
    freya_core::ensure_root_skeleton(&layout_b).unwrap();
    let svc_b = VendorPixivService::with_freya_layout(&layout_b).unwrap();
    let (_, _, snap_b_init_str) = svc_b.local.load_sync_state().unwrap();
    let snap_b_init: serde_json::Value = serde_json::from_str(&snap_b_init_str).unwrap();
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
    assert_eq!(
        svc_b
            .local
            .dictionary()
            .list_user_overrides(None, None, None)
            .unwrap()
            .len(),
        1
    );
    assert_eq!(
        svc_b
            .local
            .dictionary()
            .list_user_aliases(None, None, None)
            .unwrap()
            .len(),
        1
    );
    assert_eq!(
        svc_b
            .local
            .dictionary()
            .list_bookmark_local_tags("danbooru", None, "777")
            .unwrap(),
        vec!["精选".to_string(), "高光参考".to_string()]
    );
    let status_b = svc_b
        .dispatch_json("sync.status", &json!({}))
        .await
        .unwrap();
    assert_eq!(status_b["data"]["pendingChanges"], 0);

    // Device A deletes override & removes local tag -> tombstone propagates to B and prevents resurrection
    svc_a
        .dispatch_json(
            "dictionary.override.delete",
            &json!({ "site": "danbooru", "rawTag": "blue_eyes", "locale": "zh_CN" }),
        )
        .await
        .unwrap();
    svc_a
        .dispatch_json(
            "bookmarks.local_tags.patch",
            &json!({ "source": "danbooru", "workId": "777", "removeTags": ["高光参考"] }),
        )
        .await
        .unwrap();
    let (_, _, snap_a2_str) = svc_a.local.load_sync_state().unwrap();
    let snap_a2: serde_json::Value = serde_json::from_str(&snap_a2_str).unwrap();
    let (_, _, snap_b2_str) = svc_b.local.load_sync_state().unwrap();
    let snap_b2: serde_json::Value = serde_json::from_str(&snap_b2_str).unwrap();
    let pull_b2 = merge_sync_snapshots(
        Some(&pull_b.merged_snapshot),
        &snap_b2,
        Some(&snap_a2),
        SyncConflictPolicy::MergeThreeWay,
        3000,
    );
    svc_b
        .local
        .apply_merged_sync_snapshot(&pull_b2.merged_snapshot)
        .unwrap();
    assert!(
        svc_b
            .local
            .dictionary()
            .list_user_overrides(None, None, None)
            .unwrap()
            .is_empty()
    );
    assert_eq!(
        svc_b
            .local
            .dictionary()
            .list_bookmark_local_tags("danbooru", None, "777")
            .unwrap(),
        vec!["精选".to_string()]
    );

    // Flag disabled protects local state while keeping wire domain intact
    let flags_off = SyncIncludeFlags {
        settings: true,
        search_presets: true,
        history: true,
        watch_later: true,
        mutes: true,
        collections: true,
        tag_dictionary: false,
        emoji_reactions: true,
        widget_layouts: true,
        downloads_in_zip: false,
        account: false,
    };
    let (flagged_out, wire) = merge_sync_snapshots_with_flags(
        None,
        &snap_b2,
        Some(&snap_a),
        SyncConflictPolicy::PreferLocal,
        flags_off,
        4000,
    );
    assert!(
        flagged_out
            .merged_snapshot
            .get("tagDictionaryUser")
            .is_none()
    );
    assert!(wire.get("tagDictionaryUser").is_some());

    // Transactional ZIP backup & restore on fresh device C
    let zip_path = tmp_b.path().join("backup_dict.zip");
    svc_b
        .dispatch_json("sync.export_zip", &json!({ "destPath": zip_path }))
        .await
        .unwrap();
    let tmp_c = tempdir().unwrap();
    let freya_c = tmp_c.path().join(".freya");
    let layout_c = FreyaLayout::new(&freya_c);
    freya_core::ensure_root_skeleton(&layout_c).unwrap();
    let svc_c = VendorPixivService::with_freya_layout(&layout_c).unwrap();
    let zip_res = svc_c
        .dispatch_json("sync.import_zip", &json!({ "sourcePath": zip_path }))
        .await
        .unwrap();
    assert!(
        zip_res["data"]["restoredTagDictionaryEntries"]
            .as_u64()
            .unwrap_or(0)
            >= 2
    );
    assert_eq!(
        svc_c
            .local
            .dictionary()
            .list_bookmark_local_tags("danbooru", None, "777")
            .unwrap(),
        vec!["精选".to_string()]
    );

    // Verify ptilo_rust.db stayed strictly at PRAGMA user_version = 14
    let uv: i64 = rusqlite::Connection::open(layout_a.ptilo_rust_db_path())
        .unwrap()
        .query_row("PRAGMA user_version;", [], |r| r.get(0))
        .unwrap();
    assert_eq!(uv, 14);
}
