use std::path::PathBuf;

use pixiv_client::{ClientConfig, Config};
use serde_json::{Value, json};
use tokio::io::{AsyncBufReadExt, AsyncReadExt, AsyncWriteExt, BufReader};
use tokio::net::TcpListener;
use tokio::task::JoinHandle;

use crate::{LocalEngine, VendorPixivService};

#[path = "pixiv_regression_mirror.rs"]
mod mirror;

struct Fixture {
    path: PathBuf,
    config: Config,
    server: JoinHandle<()>,
}

impl Fixture {
    async fn launch(script: Vec<Reply>) -> Self {
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let host = Box::leak(format!("http://{}", listener.local_addr().unwrap()).into_boxed_str());
        let server = tokio::spawn(async move {
            for reply in script {
                let (stream, _) = listener.accept().await.unwrap();
                let mut stream = BufReader::new(stream);
                let mut line = String::new();
                stream.read_line(&mut line).await.unwrap();
                assert_eq!(line.split_whitespace().nth(1), Some(reply.path));
                assert_eq!(
                    line.split_whitespace().next(),
                    Some(if reply.oauth_form.is_some() {
                        "POST"
                    } else {
                        "GET"
                    })
                );
                let mut authorization = None;
                let mut length = 0;
                loop {
                    line.clear();
                    assert!(stream.read_line(&mut line).await.unwrap() > 0);
                    if line == "\r\n" {
                        break;
                    }
                    let (key, value) = line.trim_end().split_once(':').unwrap();
                    if key.eq_ignore_ascii_case("authorization") {
                        authorization = Some(value.trim().to_owned());
                    }
                    if key.eq_ignore_ascii_case("content-length") {
                        length = value.trim().parse().unwrap();
                    }
                }
                assert_eq!(authorization.as_deref(), reply.auth);
                let mut body = vec![0; length];
                stream.read_exact(&mut body).await.unwrap();
                if let Some(expected) = reply.oauth_form {
                    let form = url::form_urlencoded::parse(&body)
                        .collect::<std::collections::HashMap<_, _>>();
                    for (key, value) in expected {
                        assert_eq!(form.get(*key).map(|value| value.as_ref()), Some(*value));
                    }
                }
                stream
                    .write_all(
                        format!(
                            "HTTP/1.1 {}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                            reply.status,
                            reply.body.len(),
                            reply.body,
                        )
                        .as_bytes(),
                    )
                    .await
                    .unwrap();
            }
        });
        let path = std::env::temp_dir().join(format!("ptilo-test-{}", rand::random::<u64>()));
        std::fs::create_dir(&path).unwrap();
        Self {
            path,
            config: Config {
                host,
                auth_host: host,
                ..Default::default()
            },
            server,
        }
    }

    fn service(&self) -> VendorPixivService {
        VendorPixivService::with_config(
            LocalEngine::open(&self.path.join("test.db")).unwrap(),
            self.config.clone(),
            ClientConfig {
                timeout: std::time::Duration::from_secs(3),
                ..Default::default()
            },
        )
    }

    async fn verify(&mut self) {
        tokio::time::timeout(std::time::Duration::from_secs(3), &mut self.server)
            .await
            .unwrap()
            .unwrap();
    }
}

impl Drop for Fixture {
    fn drop(&mut self) {
        self.server.abort();
        let _ = std::fs::remove_dir_all(&self.path);
    }
}

struct Reply {
    path: &'static str,
    auth: Option<&'static str>,
    status: &'static str,
    body: &'static str,
    oauth_form: Option<&'static [(&'static str, &'static str)]>,
}

fn ok(path: &'static str, auth: Option<&'static str>, body: &'static str) -> Reply {
    Reply {
        path,
        auth,
        status: "200 OK",
        body,
        oauth_form: None,
    }
}

async fn data(service: &VendorPixivService, method: &str, params: Value) -> Value {
    service.dispatch_json(method, &params).await.unwrap()["data"].clone()
}

async fn save(service: &VendorPixivService, id: u64, token: &str) {
    assert_eq!(data(service, "auth.save_session", json!({
        "userId": id, "userName": "Author 🌸", "accessToken": token, "refreshToken": "stored-refresh",
    })).await["saved"], true);
}

#[tokio::test]
async fn webview_novel_preserves_text_navigation_and_images() {
    let mut fixture = Fixture::launch(vec![
        ok("/webview/v2/novel?id=7&viewer_version=20221031", Some("Bearer saved"), r#"
            <script>Object.defineProperty(window, 'pixiv', {value: {"novel": {
                "title":"Web title", "text":"🌸 }); \"quoted\" [uploadedimage:9]\n[pixivimage:9]",
                "seriesId":"4", "seriesTitle":"Web series",
                "seriesNavigation":{"prevNovel":{"id":"6"},"nextNovel":{"id":8}},
                "images":{"9":{"urls":{"1200x1200":"https://i.pximg.net/upload.jpg"}},
                          "10":{"urls":{"original":"file:///tmp/invalid"}}},
                "illusts":{"9":{"illust":{"images":{"medium":"https://i.pximg.net/pixiv.jpg"}}}},
            }}});</script>"#),
        ok("/v2/novel/detail?novel_id=7", Some("Bearer saved"), r#"
            {"novel":{"id":7,"title":"Detail title","user":{"id":5,"name":"Author"},"is_bookmarked":true}}"#),
    ]).await;
    save(&fixture.service(), 5, "saved").await;
    let engine = fixture.service(); // new process session, persisted database
    let result = data(&engine, "novel.read", json!({"novelId": 7})).await;
    assert_eq!(result["title"], "Detail title");
    assert_eq!(result["authorName"], "Author");
    assert_eq!(result["isBookmarked"], true);
    assert_eq!(
        result["text"],
        "🌸 }); \"quoted\" [uploadedimage:9]\n[pixivimage:9]"
    );
    assert_eq!(result["prevNovelId"], 6);
    assert_eq!(result["nextNovelId"], 8);
    assert_eq!(result["seriesId"], 4);
    assert_eq!(result["seriesTitle"], "Web series");
    assert_eq!(
        result["images"],
        json!({"uploadedimage:9":"https://i.pximg.net/upload.jpg", "pixivimage:9":"https://i.pximg.net/pixiv.jpg"})
    );
    fixture.verify().await;
}

#[tokio::test]
async fn webview_novel_parses_unquoted_js_object_literal_and_script_fallback() {
    let mut fixture = Fixture::launch(vec![
        ok(
            "/webview/v2/novel?id=29780277&viewer_version=20221031",
            Some("Bearer saved"),
            r#"<!DOCTYPE html><html><head><script>
                Object.defineProperty(window, 'pixiv', {
                  value: {
                    development: false,
                    user: {
                      id: '12345',
                      loggedIn: true,
                      note: "brace } and novel: { fake }",
                    },
                    novel: {
                      "id":"29780277",
                      "title":"Real WebView Novel",
                      "text":"正文第一段\n正文第二段 }); \"quoted\"",
                      "seriesId":"99",
                      "seriesTitle":"Real Series",
                      "seriesNavigation":{"prevNovel":{"id":"29780276"},"nextNovel":null},
                      "images":{},
                      "illusts":{},
                    },
                    isOwnWork: false,
                  },
                });
            </script></head></html>"#,
        ),
        ok(
            "/v2/novel/detail?novel_id=29780277",
            Some("Bearer saved"),
            r#"{"novel":{"id":29780277,"title":"Real WebView Novel","user":{"id":5,"name":"Author"},"is_bookmarked":false}}"#,
        ),
        ok(
            "/webview/v2/novel?id=29780278&viewer_version=20221031",
            Some("Bearer saved"),
            r#"<html><script>const preload = { novel: {"id":"29780278","title":"Fallback","text":"备用脚本正文"}, isOwnWork: false };</script></html>"#,
        ),
        ok(
            "/v2/novel/detail?novel_id=29780278",
            Some("Bearer saved"),
            r#"{"novel":{"id":29780278,"title":"Fallback","user":{"id":5,"name":"Author"},"is_bookmarked":false}}"#,
        ),
    ])
    .await;
    let engine = fixture.service();
    save(&engine, 5, "saved").await;
    let real = data(&engine, "novel.read", json!({"novelId": 29780277})).await;
    assert_eq!(real["title"], "Real WebView Novel");
    assert_eq!(real["text"], "正文第一段\n正文第二段 }); \"quoted\"");
    assert_eq!(real["prevNovelId"], 29780276);
    assert_eq!(real["seriesId"], 99);

    let fallback = data(&engine, "novel.read", json!({"novelId": 29780278})).await;
    assert_eq!(fallback["text"], "备用脚本正文");
    fixture.verify().await;
}

#[tokio::test]
async fn v3_comments_preserve_rich_fields_and_reject_missing_payload() {
    let mut fixture = Fixture::launch(vec![
        ok(
            "/v3/illust/comments?illust_id=7&offset=2",
            Some("Bearer saved"),
            r#"
        {"comments":[{"id":11,"comment":"🔥","date":"date","user":{"id":4,"name":"🌸",
          "profile_image_urls":{"medium":"avatar"}},"parent_comment":{"id":10},
          "has_replies":true,"reply_count":4,"stamp":{"stamp_id":301,"stamp_url":"stamp"}}]}"#,
        ),
        ok(
            "/v3/illust/comments?illust_id=8",
            Some("Bearer saved"),
            r#"{"comments":[]}"#,
        ),
        ok(
            "/v3/illust/comments?illust_id=9",
            Some("Bearer saved"),
            r#"{"error":{"message":"denied"}}"#,
        ),
        ok(
            "/webview/v2/novel?id=17&viewer_version=20221031",
            Some("Bearer saved"),
            "<html>unavailable</html>",
        ),
    ])
    .await;
    let engine = fixture.service();
    save(&engine, 5, "saved").await;
    let result = data(
        &engine,
        "illustration.comments",
        json!({"illustId":7,"offset":2}),
    )
    .await;
    assert_eq!(
        result,
        json!([{
            "id":11,"comment":"🔥","date":"date","userId":4,"userName":"🌸","userAvatarUrl":"avatar",
            "parentCommentId":10,"hasReplies":true,"replyCount":4,"stampId":301,"stampUrl":"stamp"
        }])
    );
    assert_eq!(
        data(&engine, "illustration.comments", json!({"illustId":8})).await,
        json!([])
    );
    assert!(
        engine
            .dispatch_json("illustration.comments", &json!({"illustId":9}))
            .await
            .unwrap_err()
            .to_string()
            .contains("comments payload")
    );
    assert!(
        engine
            .dispatch_json("novel.read", &json!({"novelId":17}))
            .await
            .unwrap_err()
            .to_string()
            .contains("WebView payload")
    );
    fixture.verify().await;
}

#[tokio::test]
async fn cold_session_refreshes_only_after_401_persists_and_clears_removed_account() {
    const COMMENTS: &str = "/v3/illust/comments?illust_id=9";
    const SPOTLIGHT: &str = "/v1/spotlight/articles?category=all&filter=for_ios";
    let mut fixture = Fixture::launch(vec![
        ok(
            SPOTLIGHT,
            Some("Bearer stored"),
            r#"{"spotlight_articles":[]}"#,
        ),
        Reply {
            status: "401 Unauthorized",
            ..ok(COMMENTS, Some("Bearer stored"), "")
        },
        Reply {
            oauth_form: Some(&[
                ("grant_type", "refresh_token"),
                ("refresh_token", "stored-refresh"),
            ]),
            ..ok(
                "/auth/token",
                None,
                r#"
            {"access_token":"fresh","refresh_token":"rotated","user":{"id":"5"}}"#,
            )
        },
        ok(COMMENTS, Some("Bearer fresh"), r#"{"comments":[]}"#),
        ok(COMMENTS, Some("Bearer fresh"), r#"{"comments":[]}"#),
        ok(COMMENTS, Some("Bearer secondary"), r#"{"comments":[]}"#),
        ok(COMMENTS, Some("Bearer updated"), r#"{"comments":[]}"#),
        Reply {
            status: "401 Unauthorized",
            ..ok(COMMENTS, None, "")
        },
    ])
    .await;
    let seed = fixture.service();
    save(&seed, 6, "secondary").await;
    save(&seed, 5, "stored").await;
    drop(seed);
    let engine = fixture.service();
    let initial_revision = engine.account_revision();
    assert_eq!(
        data(&engine, "spotlight.articles", json!({})).await["items"],
        json!([])
    );
    assert_eq!(engine.account_revision(), initial_revision);
    data(&engine, "illustration.comments", json!({"illustId":9})).await;
    assert_eq!(engine.account_revision(), initial_revision + 1);
    let accounts = data(&engine, "auth.list_full", json!({})).await;
    assert_eq!(accounts[0]["accessToken"], "fresh");
    assert_eq!(accounts[0]["refreshToken"], "rotated");
    assert_eq!(accounts[0]["userName"], "Author 🌸");
    drop(engine);
    let restarted = fixture.service();
    data(&restarted, "illustration.comments", json!({"illustId":9})).await;
    data(&restarted, "auth.switch", json!({"userId":6})).await;
    data(&restarted, "illustration.comments", json!({"illustId":9})).await;
    data(
        &restarted,
        "auth.update_tokens",
        json!({"userId":6,"accessToken":"updated","refreshToken":"another"}),
    )
    .await;
    data(&restarted, "illustration.comments", json!({"illustId":9})).await;
    data(&restarted, "auth.remove", json!({"userId":6})).await;
    assert_eq!(
        data(&restarted, "auth.status", json!({})).await["authenticated"],
        false
    );
    assert!(
        restarted
            .dispatch_json("illustration.comments", &json!({"illustId":9}))
            .await
            .unwrap_err()
            .to_string()
            .contains("401")
    );
    fixture.verify().await;
}

#[tokio::test]
async fn pkce_login_persists_account_and_authorizes_ranking_and_trending_after_restart() {
    const RANK: &str = "/v1/illust/ranking?mode=day";
    const TAGS: &str = "/v1/trending-tags/illust";
    let mut fixture = Fixture::launch(vec![
        ok(
            "/v1/walkthrough/illusts",
            None,
            r#"{"illusts":[{"id":41,"title":"Guest work"}]}"#,
        ),
        Reply {
            oauth_form: Some(&[
                ("grant_type", "authorization_code"),
                ("code", "fixture-code"),
                ("code_verifier", "fixture-verifier"),
                (
                    "redirect_uri",
                    "https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback",
                ),
            ]),
            ..ok(
                "/auth/token",
                None,
                r#"{"access_token":"fresh","refresh_token":"stored-refresh",
                "expires_in":7200,"user":{"id":55,"name":"Fixture artist","account":"fixture"}}"#,
            )
        },
        ok(
            RANK,
            Some("Bearer fresh"),
            r#"{"illusts":[{"id":42,"title":"Ranked work"}]}"#,
        ),
        ok(
            TAGS,
            Some("Bearer fresh"),
            r#"{"trend_tags":[{"tag":"Fixture tag","illust":{"id":42,"title":"Ranked work"}}]}"#,
        ),
    ])
    .await;
    let service = fixture.service();
    for method in ["ranking.feed", "search.trending_tags"] {
        let err = service.dispatch_json(method, &json!({})).await.unwrap_err();
        assert!(err.to_string().contains("AUTH_REQUIRED"));
    }
    let guest = data(&service, "feed.walkthrough", json!({})).await;
    assert_eq!(guest["items"][0]["id"], 41);
    let account = data(&service, "auth.login_complete", json!({
        "codeOrCallbackUrl":"pixiv://account/login?code=fixture-code&via=login", "codeVerifier":"fixture-verifier"
    })).await;
    assert_eq!(account["userId"], 55);
    assert_eq!(account["userName"], "Fixture artist");
    drop(service);
    let restarted = fixture.service();
    let ranking = data(&restarted, "ranking.feed", json!({"mode":"day"})).await;
    assert_eq!(ranking["items"][0]["id"], 42);
    let tags = data(&restarted, "search.trending_tags", json!({})).await;
    assert_eq!(tags[0]["tag"], "Fixture tag");
    assert_eq!(tags[0]["workId"], 42);
    fixture.verify().await;
}

#[tokio::test]
async fn illustration_feeds_preserve_query_cursor_and_auth() {
    const CURSOR: &str =
        "https://app-api.pixiv.net/v1/illust/recommended?offset=30&content_type=illust";
    let mut fixture = Fixture::launch(vec![
        ok("/v1/illust/recommended?content_type=illust&include_ranking_illusts=true", Some("Bearer saved"), r#"{
            "illusts":[{"id":81,"title":"Test work 81"}],"next_url":"https://app-api.pixiv.net/v1/illust/recommended?offset=30&content_type=illust"
        }"#),
        ok("/v1/illust/recommended?offset=30&content_type=illust", Some("Bearer saved"), r#"{"illusts":[{"id":82,"title":"Test work 82"}]}"#),
        ok("/v1/illust/new?filter=for_ios&content_type=manga", Some("Bearer saved"), r#"{"illusts":[{"id":83,"title":"Test work 83"}]}"#),
        ok("/v2/illust/follow?restrict=private&offset=30", Some("Bearer saved"), r#"{"illusts":[{"id":84,"title":"Test work 84"}]}"#),
        ok("/v1/illust/ranking?mode=week&offset=30", Some("Bearer saved"), r#"{"illusts":[{"id":85,"title":"Test work 85"}]}"#),
    ]).await;
    let engine = fixture.service();
    save(&engine, 5, "saved").await;
    let first = data(&engine, "feed.home", json!({})).await;
    assert_eq!(first["items"][0]["id"], 81);
    assert_eq!(first["nextCursor"], CURSOR);
    for cursor in [
        "https://bad.example/v1/illust/recommended?offset=30",
        "https://app-api.pixiv.net:444/v1/illust/recommended?offset=30",
        "https://app-api.pixiv.net/v1/illust/ranking?offset=30",
        "https://name@app-api.pixiv.net/v1/illust/recommended?offset=30",
    ] {
        assert!(matches!(
            engine
                .dispatch_json("feed.home", &json!({"cursor": cursor}))
                .await,
            Err(ptilo_contracts::PtiloError::InvalidArgument { .. })
        ));
    }
    assert_eq!(
        data(&engine, "feed.home", json!({"cursor": CURSOR})).await["items"][0]["id"],
        82
    );
    assert_eq!(
        data(&engine, "feed.new_illusts", json!({"contentType":"manga"})).await["items"][0]["id"],
        83
    );
    assert_eq!(data(&engine, "feed.following", json!({"cursor":"https://app-api.pixiv.net/v2/illust/follow?restrict=private&offset=30"})).await["items"][0]["id"], 84);
    assert_eq!(
        data(
            &engine,
            "ranking.feed",
            json!({"cursor":"https://app-api.pixiv.net/v1/illust/ranking?mode=week&offset=30"})
        )
        .await["items"][0]["id"],
        85
    );
    fixture.verify().await;
}

#[tokio::test]
async fn trending_recovers_from_pixiv_oauth_400_but_not_an_unrelated_400() {
    const TAGS: &str = "/v1/trending-tags/illust";
    let mut fixture = Fixture::launch(vec![
        Reply { status: "400 Bad Request", ..ok(TAGS, Some("Bearer stale"),
            r#"{"error":{"message":"Error occurred at the OAuth process. Please check your Access Token to fix this. Error Message: invalid_request"}}"#) },
        Reply { oauth_form: Some(&[("grant_type", "refresh_token"), ("refresh_token", "stored-refresh")]),
            ..ok("/auth/token", None, r#"{"access_token":"fresh","refresh_token":"rotated","user":{"id":"5"}}"#) },
        ok(TAGS, Some("Bearer fresh"), r#"{"trend_tags":[{"tag":"热门","translated_name":"Popular","illust":{"id":81,"title":"Tag preview","image_urls":{"square_medium":"https://i.pximg.net/tag.jpg"}}}]}"#),
        Reply { status: "400 Bad Request", ..ok(TAGS, Some("Bearer fresh"), r#"{"error":{"message":"Bad parameter"}}"#) },
        ok(TAGS, Some("Bearer fresh"), r#"{"trend_tags":[]}"#),
        ok(TAGS, Some("Bearer fresh"), r#"{}"#),
    ]).await;
    save(&fixture.service(), 5, "stale").await;
    let engine = fixture.service();
    let tags = data(&engine, "search.trending_tags", json!({})).await;
    assert_eq!(tags[0]["tag"], "热门");
    assert_eq!(tags[0]["translatedName"], "Popular");
    assert_eq!(tags[0]["previewUrl"], "https://i.pximg.net/tag.jpg");
    assert!(
        engine
            .dispatch_json("search.trending_tags", &json!({}))
            .await
            .is_err()
    );
    assert_eq!(
        data(&engine, "search.trending_tags", json!({})).await,
        json!([])
    );
    assert!(
        engine
            .dispatch_json("search.trending_tags", &json!({}))
            .await
            .is_err()
    );
    fixture.verify().await;
}

#[tokio::test]
async fn recommendation_history_drains_saved_pages_before_remote_and_reopens_same_batch() {
    let mut fixture = Fixture::launch(vec![ok(
        "/v1/illust/recommended?offset=30&content_type=illust",
        Some("Bearer saved"),
        r#"{"illusts":[{"id":13,"title":"Remote continuation"}]}"#,
    )])
    .await;
    let service = fixture.service();
    save(&service, 42, "saved").await;
    let batch = data(&service, "recommendation_history.save_page", json!({
        "accountId":42,"recommendationType":"illust","items":[{"id":10},{"id":11}],
        "nextCursor":"https://app-api.pixiv.net/v1/illust/recommended?offset=30&content_type=illust",
    })).await;
    let batch_id = &batch["id"];
    let start = data(
        &service,
        "recommendation_history.feed",
        json!({"accountId":42,
        "recommendationType":"illust","limit":1}),
    )
    .await;
    assert_eq!(start["batchId"], *batch_id);
    assert_eq!(start["items"][0]["id"], 10);
    assert_eq!(start["nextOffset"], 1);
    let local = data(
        &service,
        "recommendation_history.feed",
        json!({"accountId":42,
        "recommendationType":"illust","limit":1,"batchId":batch_id,"offset":1}),
    )
    .await;
    assert_eq!(local["items"][0]["id"], 11);
    assert_eq!(local["nextOffset"], 2);
    let stale = service
        .dispatch_json(
            "recommendation_history.feed",
            &json!({"accountId":42,
        "recommendationType":"illust","batchId":batch_id,"offset":1,"continueHistory":true}),
        )
        .await;
    assert!(stale.is_err(), "continuation must not use a stale offset");
    let remote = data(&service,"recommendation_history.feed",json!({"accountId":42,
        "recommendationType":"illust","limit":1,"batchId":batch_id,"offset":2,"continueHistory":true})).await;
    assert_eq!(remote["items"][0]["id"], 13);
    assert_eq!(remote["nextOffset"], Value::Null);
    fixture.verify().await;
    drop(service);
    let reopened = fixture.service();
    let restored = data(
        &reopened,
        "recommendation_history.feed",
        json!({"accountId":42,
        "recommendationType":"illust"}),
    )
    .await;
    assert_eq!(restored["batchId"], *batch_id);
    assert_eq!(restored["items"].as_array().unwrap().len(), 3);
}

#[tokio::test]
async fn quick_review_following_scans_past_five_filtered_pages_and_advances_without_recycling() {
    fn following_page(page: usize, ids: &[u64], next: Option<usize>) -> Reply {
        let path = if page == 0 {
            "/v2/illust/follow?restrict=all".to_owned()
        } else {
            format!("/v2/illust/follow?restrict=all&offset={}", page * 30)
        };
        let body = json!({
            "illusts": ids.iter().map(|id| json!({"id": id, "title": "Fixture work", "page_count": 1})).collect::<Vec<_>>(),
            "next_url": next.map(|n| format!("https://app-api.pixiv.net/v2/illust/follow?restrict=all&offset={}", n * 30)),
        });
        ok(
            Box::leak(path.into_boxed_str()),
            Some("Bearer saved"),
            Box::leak(body.to_string().into_boxed_str()),
        )
    }

    let mut script = Vec::new();
    for _ in 0..3 {
        for i in 0..6 {
            script.push(following_page(i, &[i as u64 + 1], Some(i + 1)));
        }
        script.push(following_page(6, &[71, 72], Some(7)));
    }
    // A repeated next cursor must not loop when no unseen items remain.
    script.push(following_page(7, &[72], Some(7)));
    let mut fixture = Fixture::launch(script).await;
    let service = fixture.service();
    save(&service, 5, "saved").await;
    data(
        &service,
        "quick_review.save",
        json!({"accountId":5,"state":{
            "preferences":{"source":"following","batchSize":1,"filterRead":true},
            "statuses": {"1":"read","2":"read","3":"read","4":"read","5":"read","6":"read"},
            "seenPages": {"6":[0]},
        }}),
    )
    .await;
    let first = data(&service, "quick_review.start", json!({"accountId":5})).await;
    assert_eq!(first["currentBatch"]["workIds"], json!(["71"]), "{first}");
    let mut state =
        data(&service, "quick_review.load", json!({"accountId":5})).await["state"].clone();
    for key in ["sourceOfferedIds", "seenPages"] {
        state.as_object_mut().unwrap().remove(key);
    }
    data(
        &service,
        "quick_review.save",
        json!({"accountId":5, "state":state}),
    )
    .await;
    let reopened = fixture.service();
    let state = data(&reopened, "quick_review.load", json!({"accountId":5})).await["state"].clone();
    assert_eq!(state["seenPages"]["6"], json!([0]));
    assert_eq!(state["sourceOfferedIds"], json!(["71"]));
    assert_eq!(
        data(&reopened, "quick_review.advance", json!({"accountId":5})).await["currentBatch"]["workIds"],
        json!(["72"])
    );
    assert_eq!(
        data(
            &reopened,
            "quick_review.previous_batch",
            json!({"accountId":5})
        )
        .await["currentBatch"]["workIds"],
        json!(["71"])
    );
    assert_eq!(
        data(&reopened, "quick_review.advance", json!({"accountId":5})).await["currentBatch"]["workIds"],
        json!(["72"])
    );
    let end = data(&reopened, "quick_review.advance", json!({"accountId":5})).await;
    assert_eq!(end["currentBatch"]["workIds"], json!(["72"]));
    assert!(end["error"].is_string());
    fixture.verify().await;
}

#[tokio::test]
async fn quick_review_history_reaches_past_500_with_tied_timestamps() {
    let mut fixture = Fixture::launch(vec![]).await;
    let service = fixture.service();
    let db = rusqlite::Connection::open(fixture.path.join("test.db")).unwrap();
    db.execute_batch("WITH RECURSIVE ids(n) AS (VALUES(1) UNION ALL SELECT n+1 FROM ids WHERE n<540)
        INSERT INTO ptilo_browse_history(workId, workType, visitedAt) SELECT n, 'illust', 1000 FROM ids;
        INSERT INTO ptilo_browse_history(workId, workType, visitedAt) VALUES (999, 'novel', 1001);").unwrap();
    let statuses: serde_json::Map<String, Value> = (3..=540)
        .map(|id| (id.to_string(), json!("read")))
        .collect();
    data(
        &service,
        "quick_review.save",
        json!({"accountId":0,"state":{
            "preferences":{"batchSize":1}, "statuses":statuses,
        }}),
    )
    .await;
    let first = data(&service, "quick_review.start", json!({"accountId":0})).await;
    assert_eq!(first["currentBatch"]["source"], "history");
    assert_eq!(first["currentBatch"]["workIds"], json!(["2"]));
    assert_eq!(first["works"][0]["workId"], 2);
    let next = data(&service, "quick_review.advance", json!({"accountId":0})).await;
    assert_eq!(next["currentBatch"]["workIds"], json!(["1"]));
    fixture.verify().await;
}

#[tokio::test]
async fn novel_bookmarks_use_novel_endpoints_and_separate_mirror_shelves() {
    let mut fixture = Fixture::launch(vec![
        Reply {
            oauth_form: Some(&[("novel_id", "201"), ("restrict", "private")]),
            ..ok("/v2/novel/bookmark/add", Some("Bearer saved"), "{}")
        },
        Reply {
            oauth_form: Some(&[("novel_id", "201")]),
            ..ok("/v1/novel/bookmark/delete", Some("Bearer saved"), "{}")
        },
        Reply {
            status: "403 Forbidden",
            oauth_form: Some(&[("novel_id", "202"), ("restrict", "public")]),
            ..ok("/v2/novel/bookmark/add", Some("Bearer saved"), "{}")
        },
    ])
    .await;
    let service = fixture.service();
    save(&service, 5, "saved").await;
    data(
        &service,
        "mirror.upsert_batch",
        json!({"shelfKey":"illust_public", "items":[{"targetId":201}]}),
    )
    .await;
    assert_eq!(
        data(
            &service,
            "novel.bookmarks.add",
            json!({"novelId":201,"restrict":"private"})
        )
        .await["bookmarked"],
        true
    );
    assert_eq!(
        data(
            &service,
            "mirror.query",
            json!({"shelfKey":"novel_private"})
        )
        .await["totalCount"],
        1
    );
    assert_eq!(
        data(&service, "novel.bookmarks.remove", json!({"novelId":201})).await["bookmarked"],
        false
    );
    assert_eq!(
        data(
            &service,
            "mirror.query",
            json!({"shelfKey":"novel_private"})
        )
        .await["totalCount"],
        0
    );
    assert_eq!(
        data(
            &service,
            "mirror.query",
            json!({"shelfKey":"illust_public"})
        )
        .await["totalCount"],
        1
    );
    assert!(
        service
            .dispatch_json("novel.bookmarks.add", &json!({"novelId":202}))
            .await
            .is_err()
    );
    assert_eq!(
        data(&service, "mirror.query", json!({"shelfKey":"novel_public"})).await["totalCount"],
        0
    );
    fixture.verify().await;
}

#[tokio::test]
async fn novel_download_exports_text_and_retries_failed_tasks() {
    let mut replies = Vec::new();
    for _ in 0..2 {
        replies.push(ok(
            "/webview/v2/novel?id=201&viewer_version=20221031",
            Some("Bearer saved"),
            r#"
            <script>Object.defineProperty(window, 'pixiv', {value: {"novel": {
                "title":"A story", "text":"完整正文 🌸\n第二行"
            }}});</script>"#,
        ));
        replies.push(ok(
            "/v2/novel/detail?novel_id=201",
            Some("Bearer saved"),
            r#"
            {"novel":{"id":201,"title":"A story","user":{"id":5,"name":"Author"}}}"#,
        ));
    }
    let mut fixture = Fixture::launch(replies).await;
    let service = fixture.service();
    save(&service, 5, "saved").await;
    let blocked = fixture.path.join("blocked");
    std::fs::write(&blocked, b"directory is a file").unwrap();
    let params =
        json!({"novelId":201,"outputDir":blocked,"relativePath":"../stories","tags":["StoryTag"]});
    assert!(
        service
            .dispatch_json("download.novel", &params)
            .await
            .is_err()
    );
    let tasks = data(&service, "tasks.list", json!({})).await;
    assert_eq!(tasks[0]["taskId"], "pixiv:novel:201");
    assert_eq!(tasks[0]["status"], "failed");
    let created = tasks[0]["createdAt"].clone();
    std::fs::remove_file(&blocked).unwrap();
    let path = blocked.join("stories/201.txt");
    let result = data(
        &service,
        "download.novel",
        json!({
            "novelId":201, "destPath":tasks[0]["outputPath"],
            "outputDir":fixture.path.join("changed-default"),
            "relativePath":"changed-template", "tags":["StoryTag"]
        }),
    )
    .await;
    assert_eq!(result["outputPath"], path.to_string_lossy().as_ref());
    assert_eq!(result["files"], json!([path.to_string_lossy()]));
    let text = std::fs::read_to_string(&path).unwrap();
    assert!(text.contains("A story\n作者: Author\nID: 201\n标签: StoryTag"));
    assert!(text.contains("完整正文 🌸\n第二行"));
    assert_eq!(result["totalBytes"], text.len());
    let tasks = data(&service, "tasks.list", json!({})).await;
    assert_eq!(tasks.as_array().unwrap().len(), 1);
    assert_eq!(tasks[0]["status"], "completed");
    assert_eq!(tasks[0]["nativeId"], "novel:201");
    assert_eq!(tasks[0]["createdAt"], created);
    fixture.verify().await;
}

#[tokio::test]
async fn novel_keep_and_same_numbered_illustration_are_independent() {
    let fixture = Fixture::launch(vec![]).await;
    let service = fixture.service();
    data(&service, "keep.add", json!({"artworkId":201})).await;
    assert_eq!(
        data(
            &service,
            "keep.toggle",
            json!({"artworkId":201,"nativeId":"novel:201"})
        )
        .await["kept"],
        true
    );
    data(&service, "keep.remove", json!({"artworkId":201})).await;
    assert_eq!(
        data(
            &service,
            "keep.status",
            json!({"artworkId":201,"nativeId":"novel:201"})
        )
        .await["kept"],
        true
    );
    assert_eq!(
        data(&service, "keep.status", json!({"artworkId":201})).await["kept"],
        false
    );
}

#[tokio::test]
async fn novel_download_series_follows_pages_and_deduplicates_chapters() {
    let mut fixture = Fixture::launch(vec![
        ok(
            "/v2/novel/series?series_id=42",
            Some("Bearer saved"),
            r#"{
            "novel_series_detail":{"id":42,"title":"The series"},
            "novels":[{"id":10,"title":"Last","series":{"id":42,"content_order":"3"}},
                      {"id":2,"title":"First","series":{"id":42,"content_order":"1"}}],
            "next_url":"https://app-api.pixiv.net/v2/novel/series?series_id=42&last_order=3"
        }"#,
        ),
        ok(
            "/v2/novel/series?series_id=42&last_order=3",
            Some("Bearer saved"),
            r#"{
            "novels":[{"id":10,"title":"Duplicate"},
                      {"id":8,"title":"Middle","series":{"id":42,"content_order":"2"}}]
        }"#,
        ),
    ])
    .await;
    let service = fixture.service();
    save(&service, 5, "saved").await;
    let result = data(&service, "novel.series", json!({"seriesId":42})).await;
    assert_eq!(result["seriesTitle"], "The series");
    let ids: Vec<_> = result["items"]
        .as_array()
        .unwrap()
        .iter()
        .map(|item| &item["id"])
        .collect();
    assert_eq!(ids, vec![&json!(2), &json!(8), &json!(10)]);
    fixture.verify().await;
}

#[tokio::test]
async fn novel_download_merge_resolves_real_body_and_preserves_selected_order() {
    let web = "/webview/v2/novel?id=2&viewer_version=20221031";
    let detail = "/v2/novel/detail?novel_id=2";
    let mut fixture = Fixture::launch(vec![
        ok(web, Some("Bearer saved"), r#"<script>Object.defineProperty(window, 'pixiv', {value: {"novel":{"title":"First","text":"Remote full text"}}});</script>"#),
        ok(detail, Some("Bearer saved"), r#"{"novel":{"id":2,"title":"First","user":{"id":5,"name":"Author"}}}"#),
    ]).await;
    let service = fixture.service();
    save(&service, 5, "saved").await;
    let export = data(
        &service,
        "download.novels",
        json!({
            "mode":"merge", "format":"epub", "outputDir":fixture.path.join("books"),
            "bookTitle":"Custom / title", "items":[
                {"id":"10","title":"Last","content":"Local full text"},
                {"id":"2","title":"First"},
                {"id":"2","title":"Duplicate"}
            ],
        }),
    )
    .await;
    assert_eq!(export["completedCount"], 2);
    let path = PathBuf::from(export["outputPath"].as_str().unwrap());
    assert!(
        path.file_name()
            .unwrap()
            .to_str()
            .unwrap()
            .starts_with("Custom _ title")
    );
    let mut zip = zip::ZipArchive::new(std::fs::File::open(&path).unwrap()).unwrap();
    for (number, expected) in [(1, "Local full text"), (2, "Remote full text")] {
        let mut chapter = String::new();
        std::io::Read::read_to_string(
            &mut zip
                .by_name(&format!("OEBPS/chapter_{number:04}.xhtml"))
                .unwrap(),
            &mut chapter,
        )
        .unwrap();
        assert!(chapter.contains(expected));
    }
    let tasks = data(&service, "tasks.list", json!({})).await;
    assert_eq!(tasks[0]["outputPath"], export["outputPath"]);
    assert_eq!(tasks[0]["status"], "completed");
    fixture.verify().await;
}

#[tokio::test]
async fn novel_download_failed_merge_does_not_publish_an_incomplete_book() {
    let mut fixture = Fixture::launch(vec![ok(
        "/webview/v2/novel?id=2&viewer_version=20221031", Some("Bearer saved"),
        r#"<script>Object.defineProperty(window, 'pixiv', {value: {"novel":{"title":"Unavailable","text":" "}}});</script>"#,
    ), ok("/v2/novel/detail?novel_id=2", Some("Bearer saved"), r#"{"novel":{"id":2,"title":"Unavailable"}}"#)]).await;
    let service = fixture.service();
    save(&service, 5, "saved").await;
    let output = fixture.path.join("books");
    let result = service
        .dispatch_json(
            "download.novels",
            &json!({
                "mode":"merge", "format":"txt", "outputDir":output,
                "items":[{"id":"1","title":"Local","content":"Body"},{"id":"2"}]
            }),
        )
        .await;
    assert!(result.is_err());
    assert!(!output.exists());
    assert_eq!(data(&service, "tasks.list", json!({})).await, json!([]));
    fixture.verify().await;
}

#[tokio::test]
async fn pixiv_user_follow_enforces_auth_detects_errors_refreshes_empty_access_and_invalidates_following_cache() {
    let mut fixture = Fixture::launch(vec![
        // 1. Seed user.following cache for active user 5 (empty initially)
        ok(
            "/v1/user/following?filter=for_ios&user_id=5&restrict=public",
            Some("Bearer saved"),
            r#"{"user_previews":[]}"#,
        ),
        // 2. Successful follow of artist 987654
        Reply {
            oauth_form: Some(&[("user_id", "987654"), ("restrict", "public")]),
            ..ok("/v1/user/follow/add", Some("Bearer saved"), r#"{}"#)
        },
        // 3. Re-querying user.following must hit the server again (cache invalidated)
        ok(
            "/v1/user/following?filter=for_ios&user_id=5&restrict=public",
            Some("Bearer saved"),
            r#"{"user_previews":[{"user":{"id":987654,"name":"Followed Artist","account":"fa","profile_image_urls":{"medium":""},"is_followed":true}}]}"#,
        ),
        // 4. HTTP 200 with Pixiv JSON error payload must fail
        Reply {
            oauth_form: Some(&[("user_id", "987655"), ("restrict", "public")]),
            ..ok(
                "/v1/user/follow/add",
                Some("Bearer saved"),
                r#"{"error":{"user_message":"Cannot follow user"}}"#,
            )
        },
        // 5. Successful unfollow of artist 987654
        Reply {
            oauth_form: Some(&[("user_id", "987654")]),
            ..ok("/v1/user/follow/delete", Some("Bearer saved"), r#"{}"#)
        },
        // 6. Account with empty access_token + valid refresh_token auto-refreshes before follow
        Reply {
            oauth_form: Some(&[
                ("grant_type", "refresh_token"),
                ("refresh_token", "stored-refresh"),
            ]),
            ..ok(
                "/auth/token",
                None,
                r#"{"access_token":"refreshed-tok","refresh_token":"rotated-refresh","user":{"id":"5"}}"#,
            )
        },
        Reply {
            oauth_form: Some(&[("user_id", "987656"), ("restrict", "public")]),
            ..ok("/v1/user/follow/add", Some("Bearer refreshed-tok"), r#"{}"#)
        },
    ])
    .await;

    let service = fixture.service();
    // Unauthenticated follow/unfollow must fail immediately with AUTH_REQUIRED
    let err = service
        .dispatch_json("user.follow", &json!({"userId": 987654}))
        .await
        .unwrap_err();
    assert!(err.to_string().contains("AUTH_REQUIRED"), "{err}");
    let err = service
        .dispatch_json("user.unfollow", &json!({"userId": 987654}))
        .await
        .unwrap_err();
    assert!(err.to_string().contains("AUTH_REQUIRED"), "{err}");

    save(&service, 5, "saved").await;
    let initial = data(&service, "user.following", json!({"userId": 5})).await;
    assert_eq!(initial["items"], json!([]));

    let followed = data(&service, "user.follow", json!({"userId": 987654})).await;
    assert_eq!(followed["followed"], true);

    let after_follow = data(&service, "user.following", json!({"userId": 5})).await;
    assert_eq!(after_follow["items"][0]["id"], 987654);

    let rejected = service
        .dispatch_json("user.follow", &json!({"userId": 987655}))
        .await
        .unwrap_err();
    assert!(
        rejected.to_string().contains("user.follow rejected"),
        "{rejected}"
    );

    let unfollowed = data(&service, "user.unfollow", json!({"userId": 987654})).await;
    assert_eq!(unfollowed["followed"], false);

    // Simulate a persisted session with empty access_token and valid refresh_token
    save(&service, 5, "").await;
    let restarted = fixture.service();
    let refreshed_follow = data(&restarted, "user.follow", json!({"userId": 987656})).await;
    assert_eq!(refreshed_follow["followed"], true);

    fixture.verify().await;
}

#[path = "pixiv_regression_novel_batch.rs"]
mod novel_batch;
