pub mod agent_ops;
pub mod artist_identity;
pub mod artist_tools;
pub mod artist_works;
pub mod artist_works_rpc;
pub mod bookmark_mirror;
pub mod booru_client;
pub mod booru_download_and_diag;
pub mod cloud_and_oauth;
pub mod collection_filter;
mod collection_filter_reactions;
pub mod curation_folders;
pub mod dart_migrated;
pub mod desktop_storage_ext;
pub mod diag_log;
#[cfg(test)]
mod dictionary_and_bookmarks_tests;
pub mod dictionary_enrichment;
pub mod dictionary_rpc;
pub mod direct_config;
pub mod direct_dns;
pub mod direct_origin_race;
pub mod direct_origin_verify;
#[cfg(test)]
mod direct_tests;
pub mod direct_tls;
pub mod direct_tls_config;
pub mod direct_tuner;
pub mod discovery_and_tags;
pub mod external_sites;
pub mod ffi;
pub mod image_router;
pub mod layered_probe;
pub mod local_extended;
pub mod local_store;
pub mod mapper;
pub mod media_pipeline;
pub mod network_diag;
pub mod novel_merge_engine;
pub mod offline_queue;
pub mod p1_domains;
pub mod p2_domains;
pub mod parity_and_domain;
pub mod pixiv_extras;
mod pixiv_feed_reads;
#[cfg(test)]
mod pixiv_regression_tests;
mod pixiv_session;
mod pixiv_web_reads;
pub mod ptilo_compat_sync;
pub mod quick_review_sources;
pub mod quick_review_store;
pub mod reactions;
pub mod reader_and_mute;
mod recommendation_history;
pub mod response_cache;
pub mod room_favorite_tags_import;
pub mod search_presets_and_ranking;
pub mod service;
pub mod settings_compat;
pub mod settings_detail_media;
pub mod social_cache;
pub mod source_and_search;
pub mod sync_backup_domains;
pub mod tag_allowlist_and_conflict;
mod telegram;
pub mod timeline_rpc;
pub mod ugoira;
pub mod unified_bookmarks;
pub mod workspace_and_query;
pub mod workspace_bubbles_state;
pub mod workspace_registry;
pub(crate) mod x_session_storage;

pub use local_store::LocalEngine;
pub use service::VendorPixivService;
pub use ugoira::{
    UgoiraError, UgoiraExtractedFrame, encode_frames_to_gif, ugoira_zip_to_gif, unpack_ugoira_zip,
};

#[cfg(test)]
mod tests {
    use std::io::{Cursor, Write};

    use image::{DynamicImage, ImageFormat, Rgba, RgbaImage};
    use pixiv_client::models::illust::Illust;
    use serde_json::json;
    use zip::ZipWriter;
    use zip::write::SimpleFileOptions;

    use super::*;

    fn make_png_bytes(color: [u8; 4]) -> Vec<u8> {
        let img = DynamicImage::ImageRgba8(RgbaImage::from_pixel(8, 8, Rgba(color)));
        let mut out = Vec::new();
        img.write_to(&mut Cursor::new(&mut out), ImageFormat::Png)
            .expect("encode png");
        out
    }

    #[test]
    fn maps_pixiv_illust_into_ptilo_core_client_contract() {
        let raw = json!({
            "id": 12345678,
            "title": "Ptilopsis Afternoon",
            "type": "illust",
            "width": 1600,
            "height": 2400,
            "page_count": 2,
            "total_bookmarks": 4200,
            "total_view": 18000,
            "is_bookmarked": true,
            "illust_ai_type": 1,
            "x_restrict": 0,
            "user": {
                "id": 888,
                "name": "Ptilopsis",
                "profile_image_urls": { "medium": "https://cdn.example.invalid/user/avatar.jpg" }
            },
            "tags": [
                { "name": "ptilopsis", "translated_name": "白面鸮" }
            ],
            "image_urls": {
                "medium": "https://cdn.example.invalid/c/540x540/med.jpg",
                "large": "https://cdn.example.invalid/c/600x1200/large.jpg"
            },
            "meta_pages": [
                { "image_urls": { "original": "https://cdn.example.invalid/img-original/p0.png" } },
                { "image_urls": { "original": "https://cdn.example.invalid/img-original/p1.png" } }
            ]
        });

        let illust: Illust = serde_json::from_value(raw).expect("parse pixiv illust");
        let mapped = mapper::map_illust_summary(&illust);
        assert_eq!(mapped["id"], 12345678);
        assert_eq!(mapped["authorId"], 888);
        assert_eq!(mapped["pageCount"], 2);
        assert_eq!(mapped["isBookmarked"], true);
        assert_eq!(mapped["pageUrls"].as_array().expect("pages").len(), 2);
        assert_eq!(mapped["tagDetails"][0]["translatedName"], "白面鸮");
    }

    #[test]
    fn builds_search_options_from_ptilo_bridge_params() {
        let params = json!({
            "query": "ptilopsis",
            "sort": "popular_desc",
            "searchTarget": "exact",
            "contentType": "manga",
            "aiMode": "hide_ai",
            "offset": 60,
            "startDate": "2026-01-01",
            "widthMin": 1200,
            "ratioPattern": "portrait"
        });
        let opts = mapper::build_search_options(&params);
        assert_eq!(opts.sort.expect("sort").as_str(), "popular_desc");
        assert_eq!(
            opts.target.expect("target").as_str(),
            "exact_match_for_tags"
        );
        assert_eq!(opts.content_type.expect("type").as_str(), "manga");
        assert_eq!(opts.hide_ai_works, Some(true));
        assert_eq!(opts.offset, Some(60));
        assert_eq!(opts.width_min, Some(1200));
        assert_eq!(opts.ratio_pattern.expect("ratio").as_str(), "portrait");
    }

    #[test]
    fn unpacks_ugoira_zip_and_encodes_valid_animated_gif() {
        let frame0 = make_png_bytes([255, 0, 0, 255]);
        let frame1 = make_png_bytes([0, 0, 255, 255]);

        let mut cursor = Cursor::new(Vec::new());
        {
            let mut writer = ZipWriter::new(&mut cursor);
            let options = SimpleFileOptions::default();
            writer.start_file("000000.png", options).expect("start 0");
            writer.write_all(&frame0).expect("write 0");
            writer.start_file("000001.png", options).expect("start 1");
            writer.write_all(&frame1).expect("write 1");
            writer.finish().expect("finish zip");
        }

        let frames = unpack_ugoira_zip(cursor.get_ref()).expect("unpack ugoira");
        assert_eq!(frames.len(), 2);

        let gif = ugoira_zip_to_gif(
            cursor.get_ref(),
            &[("000000.png".into(), 60), ("000001.png".into(), 90)],
        )
        .expect("encode ugoira gif");
        assert!(gif.starts_with(b"GIF89a"), "expected valid GIF89a header");
    }

    #[tokio::test]
    async fn service_reports_unauthenticated_status_without_network() {
        let svc = VendorPixivService::with_db_path(std::path::Path::new(":memory:"))
            .expect("isolated auth database");
        let resp = svc
            .dispatch_json("auth.status", &json!({}))
            .await
            .expect("auth.status");
        assert_eq!(resp["ok"], true);
        assert_eq!(resp["data"]["authenticated"], false);
        assert_eq!(resp["data"]["totalAccounts"], 0);
    }

    #[tokio::test]
    async fn single_rust_engine_persists_keep_watch_later_mute_pool_and_gestures() {
        let db_path =
            std::env::temp_dir().join(format!("ptilo_single_rust_{}.db", std::process::id()));
        let _ = std::fs::remove_file(&db_path);
        let svc = VendorPixivService::with_db_path(&db_path).expect("open local db");

        let ping = svc
            .dispatch_json("system.ping", &json!({}))
            .await
            .expect("ping");
        assert_eq!(ping["engine"], "venire-single-rust");

        let toggled = svc
            .dispatch_json("keep.toggle", &json!({ "artworkId": 88001 }))
            .await
            .expect("keep.toggle");
        assert_eq!(toggled["data"]["kept"], true);
        let keeps = svc
            .dispatch_json("keep.list", &json!({}))
            .await
            .expect("keep.list");
        assert_eq!(keeps["data"]["items"].as_array().expect("items").len(), 1);

        svc.dispatch_json(
            "watch_later.add",
            &json!({ "workId": 99001, "title": "Test", "authorName": "Author" }),
        )
        .await
        .expect("watch_later.add");
        let wl = svc
            .dispatch_json("watch_later.list", &json!({}))
            .await
            .expect("wl");
        assert_eq!(wl["data"].as_array().expect("wl").len(), 1);

        svc.dispatch_json("mute.tag.add", &json!({ "tag": "R-18G" }))
            .await
            .expect("mute.tag.add");
        let mutes = svc
            .dispatch_json("mute.list", &json!({}))
            .await
            .expect("mute.list");
        assert_eq!(mutes["tags"]["data"][0]["tagName"], "R-18G");

        let templates = svc
            .dispatch_json("gesture.templates", &json!({}))
            .await
            .expect("gesture.templates");
        assert!(!templates.as_array().expect("templates").is_empty());

        let plan = svc
            .dispatch_json(
                "booru.plan_query",
                &json!({ "engine": "danbooru", "tags": ["a", "b", "c"] }),
            )
            .await
            .expect("booru.plan_query");
        assert_eq!(plan["requiresLocalPoolEmulation"], true);

        assert_eq!(
            cloud_and_oauth::extract_pkce_code("pixiv://account/login?code=abc123&via=login")
                .expect("code"),
            "abc123"
        );
        let sync_test = svc
            .dispatch_json("sync.test", &json!({}))
            .await
            .expect("sync.test");
        assert_eq!(sync_test["ok"], false);
        assert_eq!(sync_test["error"]["code"], "SYNC_FAILED");
        assert!(
            !sync_test["error"]["message"]
                .as_str()
                .unwrap_or("")
                .is_empty()
        );

        let pkce = svc
            .dispatch_json("auth.login_start", &json!({}))
            .await
            .expect("pkce");
        assert!(
            pkce["data"]["loginUrl"]
                .as_str()
                .unwrap_or("")
                .contains("code_challenge_method=S256")
        );

        svc.dispatch_json(
            "settings.set",
            &json!({ "key": "ui.theme", "value": "ptilopsis" }),
        )
        .await
        .expect("set");
        svc.dispatch_json(
            "settings.set",
            &json!({ "key": "auth.refresh_token", "value": "secret" }),
        )
        .await
        .expect("set secret");
        let got = svc
            .dispatch_json("settings.get", &json!({ "key": "ui.theme" }))
            .await
            .expect("get");
        assert_eq!(got["data"]["value"], "ptilopsis");
        let exported = svc
            .dispatch_json("settings.export", &json!({}))
            .await
            .expect("export");
        let exported_json = exported["data"]["json"].as_str().expect("json");
        assert!(exported_json.contains("ptilopsis"));
        assert!(!exported_json.contains("secret"));

        svc.dispatch_json(
            "history.add",
            &json!({ "workId": 55501, "title": "HistoryWork" }),
        )
        .await
        .expect("hist add");
        let hist = svc
            .dispatch_json("history.list", &json!({}))
            .await
            .expect("hist list");
        assert_eq!(hist["data"].as_array().expect("hist").len(), 1);

        let zip_path =
            std::env::temp_dir().join(format!("ptilo_backup_{}.zip", std::process::id()));
        let z = svc
            .dispatch_json(
                "sync.export_zip",
                &json!({ "destPath": zip_path.to_string_lossy() }),
            )
            .await
            .expect("zip");
        assert!(z["data"]["sizeBytes"].as_u64().unwrap_or(0) > 0);
        svc.dispatch_json(
            "sync.import_zip",
            &json!({ "sourcePath": zip_path.to_string_lossy() }),
        )
        .await
        .expect("unzip");

        let _ = std::fs::remove_file(&zip_path);
        let _ = std::fs::remove_file(&db_path);
    }

    #[tokio::test]
    async fn dart_migrated_router_probe_novel_merge_and_path_planner_work() {
        let svc = VendorPixivService::with_db_path(std::path::Path::new(":memory:"))
            .expect("open isolated test database");

        let r1 = svc
            .dispatch_json(
                "search.parse_smart_route",
                &json!({ "input": "https://www.pixiv.net/artworks/12345678" }),
            )
            .await
            .expect("route");
        assert_eq!(r1["data"]["kind"], "artwork");
        assert_eq!(r1["data"]["id"], "12345678");

        let r2 = svc
            .dispatch_json("search.parse_smart_route", &json!({ "input": "uid:9988" }))
            .await
            .expect("uid");
        assert_eq!(r2["data"]["kind"], "artist");

        let merged = svc
            .dispatch_json(
                "novel.merge",
                &json!({
                    "smartSort": true,
                    "format": "md",
                    "items": [
                        { "id": "10", "title": "第10话 终章", "authorName": "A", "content": "end" },
                        { "id": "2", "title": "第2话 启程", "authorName": "A", "content": "start" }
                    ]
                }),
            )
            .await
            .expect("merge");
        let text = merged["data"]["text"].as_str().expect("text");
        assert!(text.find("第2话").unwrap() < text.find("第10话").unwrap());

        let planned = svc
            .dispatch_json(
                "download.plan_path",
                &json!({ "source": "pixiv", "artist": "A/B", "id": "42", "title": "Hi:World", "page": 0, "ext": "png" }),
            )
            .await
            .expect("plan");
        assert_eq!(planned["data"]["path"], "pixiv/A_B/42_Hi_World_p0.png");

        let booru_raw = json!([
            { "id": 7001, "tag_string": "ptilopsis solo", "rating": "g", "score": 99, "image_width": 1200, "image_height": 1600, "file_url": "https://cdn.example.invalid/7001.png" }
        ]);
        let normalized = booru_client::normalize_booru_response(
            ptilo_network::BooruEngineKind::Danbooru,
            "danbooru",
            &booru_raw,
        );
        assert_eq!(normalized.len(), 1);
        assert_eq!(normalized[0].native_id, "7001");

        let doh_ips = network_diag::extract_sorted_ipv4_answers(&json!({
            "Answer": [
                { "data": "210.140.139.155", "TTL": 60 },
                { "data": "104.18.10.118", "TTL": 300 },
                { "data": "not-an-ip", "TTL": 999 }
            ]
        }));
        assert_eq!(doh_ips, vec!["104.18.10.118", "210.140.139.155"]);
        assert!(network_diag::validate_proxy_url("socks5://127.0.0.1:7890"));
        assert!(!network_diag::validate_proxy_url("ftp://127.0.0.1:21"));

        let diag = svc
            .dispatch_json("system.diagnostics", &json!({}))
            .await
            .expect("diag");
        assert_eq!(diag["data"]["kotlinFallbackRequired"], false);
        let tools = svc
            .dispatch_json("mcp.list_tools", &json!({}))
            .await
            .expect("mcp");
        assert_eq!(tools.as_array().expect("tools").len(), 31);
        let compiled = svc
            .dispatch_json(
                "ranking.secondary_filter_compile",
                &json!({ "keyword": "ptilopsis", "aiMode": "hide_ai" }),
            )
            .await
            .expect("compile");
        assert_eq!(compiled["activeCount"], 2);
        let pq = svc
            .dispatch_json(
                "pool.compile_query",
                &json!({ "query": "ptilopsis -nsfw (a|b) score>=50" }),
            )
            .await
            .expect("pq");
        assert_eq!(pq["data"]["minScore"], 50);
        let ranked = svc.dispatch_json("discovery.rank_for_you", &json!({ "tagWeights": { "ptilopsis": 5.0 }, "candidates": [{ "id": 1, "tags": ["other"] }, { "id": 2, "tags": ["ptilopsis"] }] })).await.expect("rank");
        assert_eq!(ranked["data"]["items"][0]["work"]["id"], 2);
        let tw = svc.dispatch_json("tags.workspace_analyze", &json!({ "groups": [{ "tags": ["ptilopsis", "solo"] }], "seedTag": "ptilopsis", "works": [{ "tags": ["ptilopsis", "white_hair"] }] })).await.expect("tw");
        assert_eq!(tw["data"]["cooccurrence"][0]["tag"], "white_hair");

        let packed = svc
            .dispatch_json(
                "workspace.pack_widget_slots",
                &json!({
                    "columns": 4,
                    "items": [
                        { "id": "me_library", "cols": 2, "rows": 2, "visible": true },
                        { "id": "me_downloads", "cols": 2, "rows": 1, "visible": true },
                        { "id": "me_card_style", "cols": 2, "rows": 1, "visible": true }
                    ]
                }),
            )
            .await
            .expect("pack_widget_slots");
        assert_eq!(packed["data"]["totalRows"], 2);
        assert_eq!(packed["data"]["rects"].as_array().expect("rects").len(), 3);

        let dl_summary = svc
            .dispatch_json(
                "download.summarize_queue",
                &json!({
                    "stateFilter": "failed",
                    "typeFilter": "all",
                    "query": "",
                    "tasks": [
                        { "taskId": "1", "workId": 10, "title": "A", "status": "completed", "downloadedBytes": 10, "totalBytes": 10 },
                        { "taskId": "2", "workId": 11, "title": "B", "status": "failed", "downloadedBytes": 0, "totalBytes": 20 }
                    ]
                }),
            )
            .await
            .expect("summarize_queue");
        assert_eq!(dl_summary["data"]["completed"], 1);
        assert_eq!(dl_summary["data"]["failed"], 1);
        assert_eq!(dl_summary["data"]["filteredTaskIds"], json!(["2"]));

        let lib_filtered = svc
            .dispatch_json(
                "library.filter_items",
                &json!({
                    "section": "r18",
                    "items": [
                        { "id": "10", "numericId": 10, "title": "Safe", "tags": ["風景"], "isR18": false },
                        { "id": "20", "numericId": 20, "title": "Spice", "tags": ["R-18"], "isR18": true }
                    ]
                }),
            )
            .await
            .expect("filter_items");
        assert_eq!(lib_filtered["data"]["matchedIds"], json!(["20"]));

        let stats_res = svc
            .dispatch_json(
                "stats.compute_overview",
                &json!({
                    "range": "7d",
                    "keptCount": 3,
                    "watchLaterCount": 2,
                    "historyItems": [{ "id": "10", "authorName": "maki", "tags": ["白面鸮"] }],
                    "bookmarks": [{ "id": "10", "authorName": "maki", "tags": ["白面鸮"] }]
                }),
            )
            .await
            .expect("compute_overview");
        assert_eq!(stats_res["data"]["overview"]["totalViews"], 1);
        assert_eq!(stats_res["data"]["overview"]["keptCount"], 3);
    }

    #[tokio::test]
    async fn rust_wheel_inertia_context_mute_novel_merge_and_source_features_work() {
        let db_path =
            std::env::temp_dir().join(format!("ptilo_commit_hist_{}.db", std::process::id()));
        let _ = std::fs::remove_file(&db_path);
        let svc = VendorPixivService::with_db_path(&db_path).expect("open db");

        // 1. Rossi wheel inertia stepper (4bc8da324): turn -> inertia absorbed -> reverse fast backtrack
        let s1 = svc
            .dispatch_json(
                "reader.wheel.step",
                &json!({ "delta": 32.0, "nowMs": 1000 }),
            )
            .await
            .expect("step1");
        assert_eq!(s1["data"]["step"], 1);
        let st1 = s1["data"]["nextState"].clone();
        let s2 = svc
            .dispatch_json(
                "reader.wheel.step",
                &json!({ "state": st1, "delta": 24.0, "nowMs": 1020 }),
            )
            .await
            .expect("step2");
        assert_eq!(s2["data"]["step"], 0);
        assert_eq!(s2["data"]["reason"], "inertia_absorbed");
        let st2 = s2["data"]["nextState"].clone();
        let s3 = svc
            .dispatch_json(
                "reader.wheel.step",
                &json!({ "state": st2, "delta": -35.0, "nowMs": 1150 }),
            )
            .await
            .expect("step3");
        assert_eq!(s3["data"]["step"], -1);
        assert_eq!(s3["data"]["reason"], "reverse_turn");

        // 2. Browsing-context mute filter (fa5096a28): discover enabled, artistWorks disabled by default
        svc.dispatch_json("mute.tag.add", &json!({ "tag": "spoiler" }))
            .await
            .expect("mute tag");
        let sample_works = json!([
            { "id": 1, "authorId": 10, "tags": ["ptilopsis"] },
            { "id": 2, "authorId": 11, "tags": ["spoiler"] }
        ]);
        let f_disc = svc
            .dispatch_json(
                "mute.filter_works",
                &json!({ "context": "discover", "items": sample_works }),
            )
            .await
            .expect("disc");
        assert_eq!(f_disc["data"]["hiddenCount"], 1);
        let f_art = svc
            .dispatch_json(
                "mute.filter_works",
                &json!({ "context": "artistWorks", "items": sample_works }),
            )
            .await
            .expect("art");
        assert_eq!(f_art["data"]["hiddenCount"], 0);

        // 3. Cross-series novel smart sort & EPUB export (7ff4aa32f + c9a57783c)
        let novels = json!([
            { "id": "3", "title": "番外 幕间", "authorName": "A", "seriesId": 1, "seriesTitle": "S", "content": "extra" },
            { "id": "2", "title": "第十章 决战", "authorName": "A", "seriesId": 1, "seriesTitle": "S", "content": "ch10" },
            { "id": "1", "title": "序章 启程", "authorName": "A", "seriesId": 1, "seriesTitle": "S", "content": "intro" },
            { "id": "4", "title": "第二章 相遇", "authorName": "A", "seriesId": 1, "seriesTitle": "S", "content": "ch2" }
        ]);
        let sorted = svc
            .dispatch_json(
                "novel.merge.sort",
                &json!({ "sortMode": "smart_auto", "items": novels }),
            )
            .await
            .expect("sort");
        let titles: Vec<&str> = sorted["data"]["items"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v["title"].as_str().unwrap())
            .collect();
        assert_eq!(
            titles,
            vec!["序章 启程", "第二章 相遇", "第十章 决战", "番外 幕间"]
        );
        let epub_path =
            std::env::temp_dir().join(format!("ptilo_merge_{}.epub", std::process::id()));
        let epub = svc.dispatch_json("novel.merge", &json!({ "format": "epub", "outputPath": epub_path.to_string_lossy(), "items": novels })).await.expect("epub");
        assert!(epub["data"]["sizeBytes"].as_u64().unwrap() > 200);
        let _ = std::fs::remove_file(&epub_path);

        // 4. Per-source search history & visibility (d8bc2dcf5)
        svc.dispatch_json(
            "search.history.record",
            &json!({ "providerId": "pixiv", "term": "白面鸮" }),
        )
        .await
        .expect("h1");
        svc.dispatch_json(
            "search.history.record",
            &json!({ "providerId": "danbooru", "term": "ptilopsis" }),
        )
        .await
        .expect("h2");
        let h_dan = svc
            .dispatch_json("search.history.list", &json!({ "providerId": "danbooru" }))
            .await
            .expect("hl");
        assert_eq!(h_dan["data"]["history"], json!(["ptilopsis"]));
        svc.dispatch_json(
            "search.visibility.set",
            &json!({ "providerId": "danbooru", "entryMode": "force_hide" }),
        )
        .await
        .expect("vs");
        let vis = svc
            .dispatch_json(
                "search.visibility.resolve",
                &json!({ "providerId": "danbooru", "inWorkspace": true }),
            )
            .await
            .expect("vr");
        assert_eq!(vis["data"]["entryVisible"], false);

        // 5. Cross-source media classification & Booru filter translation (4d3f3d1fa)
        let cls = svc
            .dispatch_json(
                "source.media.classify",
                &json!({ "previewUrl": "https://x.invalid/a.webm" }),
            )
            .await
            .expect("cls");
        assert_eq!(cls["data"]["kind"], "video");
        let tr = svc
            .dispatch_json(
                "source.media.translate_query",
                &json!({ "engine": "danbooru_v2", "filter": "video" }),
            )
            .await
            .expect("tr");
        assert_eq!(tr["data"]["remoteTokens"], json!(["filetype:mp4,webm"]));
        let wh = svc
            .dispatch_json(
                "source.media.translate_query",
                &json!({ "engine": "wallhaven", "filter": "video" }),
            )
            .await
            .expect("wh");
        assert_eq!(wh["data"]["supportedBySite"], false);

        // 6. Cross-source local site bookmarks (d2910f781)
        svc.dispatch_json("source_bookmark.add", &json!({ "sourceId": "danbooru", "nativeId": "9001", "title": "Owl", "rating": "SAFE" })).await.expect("sb");
        let sb_list = svc
            .dispatch_json(
                "source_bookmark.list",
                &json!({ "sourceId": "danbooru", "query": "owl" }),
            )
            .await
            .expect("sbl");
        assert_eq!(sb_list["data"]["count"], 1);

        let _ = std::fs::remove_file(&db_path);
    }

    #[tokio::test]
    async fn rust_bookmark_mirror_query_planner_workspaces_and_keep_alive_nav_work() {
        let db_path =
            std::env::temp_dir().join(format!("ptilo_mirror_ws_{}.db", std::process::id()));
        let _ = std::fs::remove_file(&db_path);
        let svc = VendorPixivService::with_db_path(&db_path).expect("open db");

        svc.dispatch_json("mirror.upsert_batch", &json!({
            "shelfKey": "illust_public",
            "items": [
                { "targetId": 101, "title": "Ptilopsis Dawn", "authorId": 50, "authorName": "Alpha", "width": 1600, "height": 900, "totalBookmarks": 5000, "aiType": 1, "xRestrict": 0, "tags": ["ptilopsis", "arknights"] },
                { "targetId": 102, "title": "AI Sketch", "authorId": 51, "authorName": "Beta", "width": 800, "height": 1200, "totalBookmarks": 120, "aiType": 2, "xRestrict": 1, "tags": ["ptilopsis", "ai"] }
            ]
        })).await.expect("upsert");
        let mq = svc
            .dispatch_json(
                "mirror.query",
                &json!({
                    "shelfKey": "illust_public",
                    "tagNames": ["ptilopsis"],
                    "ai": "EXCLUDE_AI",
                    "minBookmarks": 1000
                }),
            )
            .await
            .expect("mirror.query");
        assert_eq!(mq["data"]["totalCount"], 1);
        assert_eq!(mq["data"]["items"][0]["targetId"], 101);
        let facets = svc
            .dispatch_json("mirror.facets", &json!({ "shelfKey": "illust_public" }))
            .await
            .expect("facets");
        assert_eq!(facets["data"]["tags"][0]["tagName"], "ptilopsis");
        assert_eq!(facets["data"]["tags"][0]["hitCount"], 2);

        let presets = svc
            .dispatch_json("booru.presets", &json!({}))
            .await
            .expect("presets");
        assert_eq!(presets["data"].as_array().unwrap().len(), 15);
        let plan = svc.dispatch_json("query.plan", &json!({
            "query": "rating:general ptilopsis solo -sketch",
            "capabilities": { "maxTags": 2, "supportsExclude": true, "freeMetatagPrefixes": ["rating:"] }
        })).await.expect("plan");
        assert_eq!(plan["data"]["appliedLocalFilter"], true);
        assert_eq!(plan["data"]["truncatedTagCount"], 1);
        let local_filtered = svc
            .dispatch_json(
                "query.filter_local",
                &json!({
                    "expression": plan["data"]["localExpression"],
                    "items": [
                        { "id": 1, "tags": ["ptilopsis", "solo"] },
                        { "id": 2, "tags": ["ptilopsis", "sketch"] }
                    ]
                }),
            )
            .await
            .expect("local_filtered");
        assert_eq!(local_filtered["data"]["count"], 1);

        let sw = svc
            .dispatch_json("workspace.switch", &json!({ "workspaceId": "booruflow" }))
            .await
            .expect("sw");
        assert_eq!(sw["data"]["activeWorkspaceId"], "booruflow");

        let nav1 = svc.dispatch_json("workspace.nav.back", &json!({
            "state": { "activeSpecialPanel": "quick_review", "detailOverlayId": "12345", "keepAlivePanels": [] }
        })).await.expect("nav1");
        assert_eq!(nav1["data"]["action"], "close_detail");
        assert_eq!(nav1["data"]["preservedKeepAlive"], true);
        assert_eq!(
            nav1["data"]["nextState"]["activeSpecialPanel"],
            "quick_review"
        );
        assert_eq!(nav1["data"]["nextState"]["detailOverlayId"], json!(null));

        svc.dispatch_json("discovery.feedback", &json!({
            "action": "BOOKMARK",
            "artwork": { "id": "1", "authorName": "OwlMaster", "tags": ["ptilopsis", "starry_sky"] }
        })).await.expect("fb");
        let ranked = svc.dispatch_json("discovery.rank", &json!({
            "candidates": [
                { "id": "10", "authorName": "Other", "score": 10, "tags": ["landscape"] },
                { "id": "11", "authorName": "OwlMaster", "score": 50, "tags": ["ptilopsis"] }
            ]
        })).await.expect("rank");
        assert_eq!(ranked["data"]["items"][0]["artwork"]["id"], "11");

        let mapped = svc
            .dispatch_json(
                "tags.map_query",
                &json!({
                    "query": "白面鸮 星空",
                    "sourceId": "booru.danbooru",
                    "engineType": "DANBOORU_V2"
                }),
            )
            .await
            .expect("map");
        assert_eq!(
            mapped["data"]["effectiveQuery"],
            "ptilopsis_(arknights) starry_sky"
        );

        let hints = svc
            .dispatch_json(
                "tags.analyze_hints",
                &json!({
                    "query": "fgo high_res"
                }),
            )
            .await
            .expect("hints");
        assert_eq!(hints["data"].as_array().unwrap().len(), 2);

        svc.dispatch_json("subscription.upsert", &json!({
            "id": "sub_owl", "name": "白面鸮订阅", "query": "ptilopsis", "cadenceMode": "ADAPTIVE"
        })).await.expect("sub_up");
        let chk = svc
            .dispatch_json(
                "subscription.record_check",
                &json!({
                    "id": "sub_owl", "newCount": 12, "failed": false
                }),
            )
            .await
            .expect("chk");
        assert_eq!(chk["data"]["nextIntervalMinutes"], 60);

        // 6. Booru Download Queue Persistence, Range Resume & Diagnostics (51d5aa4a1)
        let dl_dest =
            std::env::temp_dir().join(format!("ptilo_dl_test_{}.png", std::process::id()));
        let dl_part = booru_download_and_diag::part_file_for(&dl_dest.to_string_lossy());
        let _ = std::fs::remove_file(&dl_dest);
        let _ = std::fs::remove_file(&dl_part);
        let enq = svc
            .dispatch_json(
                "booru_download.enqueue",
                &json!({
                    "sourceId": "booru.danbooru",
                    "nativeId": "778899",
                    "title": "Owl Test",
                    "mediaUrl": "https://cdn.example.invalid/778899.png",
                    "destFilePath": dl_dest.to_string_lossy()
                }),
            )
            .await
            .expect("enq");
        assert_eq!(enq["data"]["added"], true);
        // Duplicate enqueue while QUEUED is rejected
        let enq2 = svc
            .dispatch_json(
                "booru_download.enqueue",
                &json!({
                    "sourceId": "booru.danbooru",
                    "nativeId": "778899",
                    "mediaUrl": "https://cdn.example.invalid/778899.png",
                    "destFilePath": dl_dest.to_string_lossy()
                }),
            )
            .await
            .expect("enq2");
        assert_eq!(enq2["data"]["added"], false);
        // Simulate partial download on disk -> pause -> resume computes exact HTTP Range header
        std::fs::write(&dl_part, vec![1u8; 4096]).expect("write part");
        let paused = svc
            .dispatch_json(
                "booru_download.pause",
                &json!({ "canonicalKey": "booru.danbooru:778899" }),
            )
            .await
            .expect("pause");
        assert_eq!(paused["data"]["paused"], true);
        assert_eq!(paused["data"]["downloadedBytes"], 4096);
        let resumed = svc
            .dispatch_json(
                "booru_download.resume",
                &json!({ "canonicalKey": "booru.danbooru:778899" }),
            )
            .await
            .expect("resume");
        assert_eq!(resumed["data"]["resumed"], true);
        assert_eq!(resumed["data"]["rangePlan"]["rangeHeader"], "bytes=4096-");
        // Cancel removes .part file
        svc.dispatch_json(
            "booru_download.cancel",
            &json!({ "canonicalKey": "booru.danbooru:778899" }),
        )
        .await
        .expect("cancel");
        assert!(!dl_part.exists());
        // Probe URL & HTTP status classification
        let probe = svc
            .dispatch_json(
                "booru.probe_url",
                &json!({
                    "engineType": "WALLHAVEN",
                    "baseUrl": "https://wallhaven.cc",
                    "apiKey": "secret_key"
                }),
            )
            .await
            .expect("probe");
        assert!(
            probe["data"]["probeUrl"]
                .as_str()
                .unwrap()
                .contains("apikey=secret_key")
        );
        let (ok403, waf403, _) = booru_download_and_diag::classify_diagnostic_status(403, 50);
        assert!(!ok403 && waf403);

        let _ = std::fs::remove_file(&db_path);
    }

    #[tokio::test]
    async fn desktop_storage_ext_repositories_and_network_diag_helpers_work() {
        let db_path =
            std::env::temp_dir().join(format!("ptilo_desktop_ext_{}.db", std::process::id()));
        let _ = std::fs::remove_file(&db_path);
        let svc = VendorPixivService::with_db_path(&db_path).expect("open db");

        // 1. AccountRepository full CRUD
        svc.dispatch_json(
            "auth.save_session",
            &json!({
                "userId": 1001,
                "userName": "Alice",
                "userAccount": "alice_px",
                "avatarUrl": "https://cdn.example.invalid/a.jpg",
                "accessToken": "tok_a",
                "refreshToken": "ref_a",
                "expiresAt": 2_000_000,
                "isPremium": false,
                "updatedAt": 1000
            }),
        )
        .await
        .expect("save a");
        svc.dispatch_json(
            "auth.save_session",
            &json!({
                "userId": 1002,
                "userName": "Bob",
                "userAccount": "bob_px",
                "avatarUrl": "https://cdn.example.invalid/b.jpg",
                "accessToken": "tok_b",
                "refreshToken": "ref_b",
                "expiresAt": 3_000_000,
                "isPremium": true,
                "updatedAt": 2000
            }),
        )
        .await
        .expect("save b");
        let list_full = svc
            .dispatch_json("auth.list_full", &json!({}))
            .await
            .expect("list_full");
        let accts = list_full["data"].as_array().expect("accts");
        assert_eq!(accts.len(), 2);
        assert_eq!(accts[0]["userId"], 1002);
        assert_eq!(accts[0]["isActive"], true);
        assert_eq!(accts[0]["expiresAt"], 3_000_000);
        assert_eq!(accts[0]["isPremium"], true);
        assert_eq!(accts[1]["isActive"], false);
        assert_eq!(accts[1]["expiresAt"], 2_000_000);

        let upd_ok = svc
            .dispatch_json(
                "auth.update_tokens",
                &json!({
                    "userId": 1001,
                    "accessToken": "tok_a2",
                    "refreshToken": "ref_a2",
                    "expiresAt": 4_000_000
                }),
            )
            .await
            .expect("upd_ok");
        assert_eq!(upd_ok["data"]["updated"], true);
        let upd_miss = svc
            .dispatch_json(
                "auth.update_tokens",
                &json!({
                    "userId": 9999,
                    "accessToken": "x",
                    "refreshToken": "y",
                    "expiresAt": 5_000_000
                }),
            )
            .await
            .expect("upd_miss");
        assert_eq!(upd_miss["data"]["updated"], false);

        let switched = svc
            .dispatch_json("auth.switch", &json!({ "userId": 1001 }))
            .await
            .expect("switch");
        assert_eq!(switched["data"]["switched"], true);
        let list_after_sw = svc
            .dispatch_json("auth.list_full", &json!({}))
            .await
            .expect("list after switch");
        assert_eq!(list_after_sw["data"][0]["userId"], 1001);
        assert_eq!(list_after_sw["data"][0]["accessToken"], "tok_a2");
        assert_eq!(list_after_sw["data"][0]["expiresAt"], 4_000_000);

        let rem_ok = svc
            .dispatch_json("auth.remove", &json!({ "userId": 1002 }))
            .await
            .expect("rem_ok");
        assert_eq!(rem_ok["data"]["removed"], true);
        let rem_miss = svc
            .dispatch_json("auth.remove", &json!({ "userId": 1002 }))
            .await
            .expect("rem_miss");
        assert_eq!(rem_miss["data"]["removed"], false);

        // 2. TaskRepository CRUD
        svc.dispatch_json(
            "task.save",
            &json!({
                "taskId": "t1",
                "workId": 11,
                "title": "First",
                "authorName": "A",
                "workType": "illust",
                "sourceUrl": "https://cdn.example.invalid/11.jpg",
                "destFilePath": "/tmp/11.jpg",
                "format": "jpg",
                "downloadedBytes": 100,
                "totalBytes": 200,
                "state": "RUNNING",
                "errorMessage": null,
                "createdAt": 1000,
                "completedAt": null
            }),
        )
        .await
        .expect("task save 1");
        svc.dispatch_json(
            "task.save",
            &json!({
                "taskId": "t2",
                "workId": 22,
                "title": "Second",
                "authorName": "B",
                "workType": "ugoira",
                "sourceUrl": "https://cdn.example.invalid/22.zip",
                "destFilePath": "/tmp/22.gif",
                "format": "gif",
                "downloadedBytes": 512,
                "totalBytes": 512,
                "state": "FAILED",
                "errorMessage": "timeout",
                "createdAt": 2000,
                "completedAt": 2500
            }),
        )
        .await
        .expect("task save 2");

        let t_get = svc
            .dispatch_json("task.get", &json!({ "taskId": "t2" }))
            .await
            .expect("task get");
        assert_eq!(t_get["data"]["state"], "FAILED");
        assert_eq!(t_get["data"]["errorMessage"], "timeout");
        assert_eq!(t_get["data"]["completedAt"], 2500);
        let t_miss = svc
            .dispatch_json("task.get", &json!({ "taskId": "missing" }))
            .await
            .expect("task miss");
        assert_eq!(t_miss["data"], json!(null));

        let t_list = svc
            .dispatch_json("task.list", &json!({ "limit": 1, "offset": 0 }))
            .await
            .expect("task list 1");
        assert_eq!(t_list["data"].as_array().unwrap().len(), 1);
        assert_eq!(t_list["data"][0]["taskId"], "t2");
        let t_list_p2 = svc
            .dispatch_json("task.list", &json!({ "limit": 10, "offset": 1 }))
            .await
            .expect("task list p2");
        assert_eq!(t_list_p2["data"][0]["taskId"], "t1");
        assert_eq!(t_list_p2["data"][0]["errorMessage"], json!(null));

        let t_del = svc
            .dispatch_json("task.delete", &json!({ "taskId": "t1" }))
            .await
            .expect("task del");
        assert_eq!(t_del["data"]["deleted"], true);
        let t_del2 = svc
            .dispatch_json("task.delete", &json!({ "taskId": "t1" }))
            .await
            .expect("task del2");
        assert_eq!(t_del2["data"]["deleted"], false);

        // 3. BookmarkStateRepository
        svc.dispatch_json(
            "bookmark_state.set",
            &json!({ "accountId": 1, "illustId": 501, "bookmarked": true }),
        )
        .await
        .expect("bs1");
        svc.dispatch_json(
            "bookmark_state.set",
            &json!({ "accountId": 1, "illustId": 502, "bookmarked": false }),
        )
        .await
        .expect("bs2");
        svc.dispatch_json(
            "bookmark_state.set",
            &json!({ "accountId": 2, "illustId": 501, "bookmarked": false }),
        )
        .await
        .expect("bs3");
        assert_eq!(
            svc.dispatch_json(
                "bookmark_state.get",
                &json!({ "accountId": 1, "illustId": 501 })
            )
            .await
            .unwrap()["data"]["bookmarked"],
            true
        );
        assert_eq!(
            svc.dispatch_json(
                "bookmark_state.get",
                &json!({ "accountId": 1, "illustId": 502 })
            )
            .await
            .unwrap()["data"]["bookmarked"],
            false
        );
        assert_eq!(
            svc.dispatch_json(
                "bookmark_state.get",
                &json!({ "accountId": 1, "illustId": 999 })
            )
            .await
            .unwrap()["data"]["bookmarked"],
            json!(null)
        );
        let bs_list = svc
            .dispatch_json("bookmark_state.list", &json!({ "accountId": 1 }))
            .await
            .unwrap();
        assert_eq!(bs_list["data"]["501"], true);
        assert_eq!(bs_list["data"]["502"], false);
        assert_eq!(
            svc.dispatch_json(
                "bookmark_state.remove",
                &json!({ "accountId": 1, "illustId": 502 })
            )
            .await
            .unwrap()["data"]["removed"],
            true
        );
        assert_eq!(
            svc.dispatch_json(
                "bookmark_state.remove",
                &json!({ "accountId": 1, "illustId": 502 })
            )
            .await
            .unwrap()["data"]["removed"],
            false
        );
        svc.dispatch_json("bookmark_state.clear_account", &json!({ "accountId": 1 }))
            .await
            .unwrap();
        assert_eq!(
            svc.dispatch_json("bookmark_state.list", &json!({ "accountId": 1 }))
                .await
                .unwrap()["data"],
            json!({})
        );
        assert_eq!(
            svc.dispatch_json(
                "bookmark_state.get",
                &json!({ "accountId": 2, "illustId": 501 })
            )
            .await
            .unwrap()["data"]["bookmarked"],
            false
        );

        // 4. FeedMediaFilterRepository
        assert_eq!(
            svc.dispatch_json("feed_filter.get", &json!({ "surface": "following" }))
                .await
                .unwrap()["data"]["filter"],
            json!(null)
        );
        svc.dispatch_json(
            "feed_filter.set",
            &json!({ "surface": "following", "filter": "NOVELS" }),
        )
        .await
        .unwrap();
        svc.dispatch_json(
            "feed_filter.set",
            &json!({ "surface": "ranking", "filter": "PICTURES" }),
        )
        .await
        .unwrap();
        assert_eq!(
            svc.dispatch_json("feed_filter.get", &json!({ "surface": "following" }))
                .await
                .unwrap()["data"]["filter"],
            "NOVELS"
        );
        assert_eq!(
            svc.dispatch_json("feed_filter.get", &json!({ "surface": "ranking" }))
                .await
                .unwrap()["data"]["filter"],
            "PICTURES"
        );

        // 5. FeedProgressRepository (TTL + tombstones + archive sync)
        let base_now = 1_700_000_000_000i64;
        let ttl_ms = 30i64 * 24 * 60 * 60 * 1000;
        let save_ok = svc
            .dispatch_json(
                "feed_progress.save",
                &json!({
                    "accountId": 1,
                    "streamKey": "home:all",
                    "payloadJson": "{\"streamKey\":\"home:all\",\"anchorWorkId\":101}",
                    "updatedAt": base_now,
                    "nowMs": base_now
                }),
            )
            .await
            .unwrap();
        assert_eq!(save_ok["data"]["saved"], true);
        let got_cp = svc
            .dispatch_json(
                "feed_progress.get",
                &json!({
                    "accountId": 1,
                    "streamKey": "home:all",
                    "nowMs": base_now + 1000
                }),
            )
            .await
            .unwrap();
        assert!(
            got_cp["data"]["payloadJson"]
                .as_str()
                .unwrap()
                .contains("101")
        );

        // Deleting a non-existent key still creates a tombstone and blocks stale saves
        svc.dispatch_json(
            "feed_progress.delete",
            &json!({
                "accountId": 1,
                "streamKey": "never_existed",
                "deletedAt": base_now + 5000
            }),
        )
        .await
        .unwrap();
        let stale_save = svc
            .dispatch_json(
                "feed_progress.save",
                &json!({
                    "accountId": 1,
                    "streamKey": "never_existed",
                    "payloadJson": "{\"streamKey\":\"never_existed\"}",
                    "updatedAt": base_now + 4000,
                    "nowMs": base_now + 6000
                }),
            )
            .await
            .unwrap();
        assert_eq!(stale_save["data"]["saved"], false);

        // Clear marks active rows as tombstones without clobbering earlier tombstones
        svc.dispatch_json(
            "feed_progress.clear",
            &json!({
                "accountId": 1,
                "deletedAt": base_now + 2000
            }),
        )
        .await
        .unwrap();
        let archive = svc
            .dispatch_json(
                "feed_progress.archive",
                &json!({
                    "accountId": 1,
                    "nowMs": base_now + 6000
                }),
            )
            .await
            .unwrap();
        assert_eq!(archive["data"]["checkpoints"].as_array().unwrap().len(), 0);
        assert_eq!(
            archive["data"]["tombstones"]["never_existed"],
            base_now + 5000
        );
        assert_eq!(archive["data"]["tombstones"]["home:all"], base_now + 2000);

        // Replace archive & verify TTL pruning
        svc.dispatch_json("feed_progress.replace_archive", &json!({
            "accountId": 1,
            "nowMs": base_now,
            "checkpoints": [
                { "streamKey": "fresh", "payloadJson": "{\"streamKey\":\"fresh\"}", "updatedAt": base_now }
            ],
            "tombstones": { "tb": base_now }
        })).await.unwrap();
        assert_eq!(
            svc.dispatch_json(
                "feed_progress.list",
                &json!({ "accountId": 1, "nowMs": base_now })
            )
            .await
            .unwrap()["data"]
                .as_array()
                .unwrap()
                .len(),
            1
        );
        assert_eq!(
            svc.dispatch_json(
                "feed_progress.get",
                &json!({
                    "accountId": 1,
                    "streamKey": "fresh",
                    "nowMs": base_now + ttl_ms + 1
                })
            )
            .await
            .unwrap()["data"]["payloadJson"],
            json!(null)
        );

        // 6. Network diagnostics pure helpers
        let sample = network_diag::extract_sample_medium_url(
            r#"{"illusts":[{"image_urls":{"square_medium":"http://x","medium":"https:\/\/i.pximg.net\/c\/540x540\/img.jpg"}}]}"#,
        );
        assert_eq!(
            sample.as_deref(),
            Some("https://i.pximg.net/c/540x540/img.jpg")
        );
        assert_eq!(
            network_diag::format_speed_text(512 * 1024, 1000),
            "512.0 KB/s"
        );
        assert_eq!(
            network_diag::format_speed_text(2 * 1024 * 1024, 1000),
            "2.00 MB/s"
        );

        let _ = std::fs::remove_file(&db_path);
    }

    #[tokio::test]
    async fn account_profile_preserved_across_save_full() {
        let db_path =
            std::env::temp_dir().join(format!("ptilo_acct_prof_{}.db", std::process::id()));
        let _ = std::fs::remove_file(&db_path);
        let engine = LocalEngine::open(&db_path).expect("open engine");
        engine
            .save_account_session_full(
                4242,
                "Ptilopsis",
                "ptilopsis_ac",
                "https://cdn.example.invalid/avatar_170.png",
                "access_v1",
                "refresh_v1",
                true,
                9_876_543_210,
            )
            .expect("save full");

        let prof = engine
            .load_account_profile(4242)
            .expect("load prof")
            .expect("some prof");
        assert_eq!(prof.user_name, "Ptilopsis");
        assert_eq!(prof.user_account, "ptilopsis_ac");
        assert_eq!(
            prof.avatar_url,
            "https://cdn.example.invalid/avatar_170.png"
        );
        assert!(prof.is_premium);

        let list = engine
            .try_dispatch("auth.list_full", &json!({}))
            .expect("dispatch")
            .expect("some");
        assert_eq!(list["data"][0]["userId"], 4242);
        assert_eq!(
            list["data"][0]["avatarUrl"],
            "https://cdn.example.invalid/avatar_170.png"
        );
        assert_eq!(list["data"][0]["isPremium"], true);
        assert_eq!(list["data"][0]["expiresAt"], 9_876_543_210i64);

        let _ = std::fs::remove_file(&db_path);
    }

    #[tokio::test]
    async fn ugoira_resolve_gif_returns_cached_gif_and_updates_cache_index() {
        let svc = VendorPixivService::with_db_path(std::path::Path::new(":memory:"))
            .expect("open mem db");
        let cache_dir =
            std::env::temp_dir().join(format!("ptilo_ugoira_resolve_test_{}", std::process::id()));
        let _ = std::fs::create_dir_all(&cache_dir);
        let gif_path = cache_dir.join("ugoira_777888.gif");
        std::fs::write(&gif_path, b"GIF89a\x01\x00\x01\x00\x00\x00\x00;").expect("write gif");

        let res = svc
            .dispatch_json(
                "illustration.ugoira_resolve_gif",
                &json!({
                    "illustId": 777888,
                    "cacheDir": cache_dir.to_string_lossy(),
                }),
            )
            .await
            .expect("resolve gif");
        assert_eq!(res["data"]["cached"], true);
        assert_eq!(res["data"]["gifPath"], gif_path.to_string_lossy().as_ref());

        let idx = svc
            .dispatch_json("ugoira.cache_get", &json!({ "illustId": 777888 }))
            .await
            .expect("cache_get");
        assert_eq!(idx["data"]["hit"], true);

        let _ = std::fs::remove_dir_all(&cache_dir);
    }
}
