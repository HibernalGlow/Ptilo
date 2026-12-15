use pixiv_client::{ClientConfig, Config};
use serde_json::json;
use tempfile::tempdir;
use tokio::io::{AsyncBufReadExt, AsyncReadExt, AsyncWriteExt, BufReader};
use tokio::net::TcpListener;

use crate::{LocalEngine, VendorPixivService};

#[derive(Clone)]
struct ScriptedHttp {
    method: &'static str,
    path: &'static str,
    status: &'static str,
    body: String,
}

async fn spawn_server(
    steps: Vec<ScriptedHttp>,
) -> (
    String,
    tokio::task::JoinHandle<Vec<(String, String, String)>>,
) {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let addr = listener.local_addr().unwrap();
    let handle = tokio::spawn(async move {
        let mut seen = Vec::new();
        for step in steps {
            let (stream, _) = listener.accept().await.unwrap();
            let mut reader = BufReader::new(stream);
            let mut req_line = String::new();
            reader.read_line(&mut req_line).await.unwrap();
            let mut parts = req_line.split_whitespace();
            let method = parts.next().unwrap_or("");
            let path = parts.next().unwrap_or("");
            assert_eq!(method, step.method, "method mismatch on {path}");
            assert_eq!(path, step.path, "path mismatch");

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
            let mut buf = vec![0u8; content_length];
            reader.read_exact(&mut buf).await.unwrap();
            let body = String::from_utf8_lossy(&buf).to_string();
            seen.push((method.to_string(), path.to_string(), body));

            let resp = format!(
                "HTTP/1.1 {}\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                step.status,
                step.body.len(),
                step.body
            );
            reader
                .into_inner()
                .write_all(resp.as_bytes())
                .await
                .unwrap();
        }
        seen
    });
    (format!("http://{addr}"), handle)
}

#[tokio::test]
async fn plan_blocks_chinese_and_ambiguous_tags_and_enforces_confirmation_hash_ttl_and_idempotency()
{
    let tmp = tempdir().unwrap();
    let po_path = tmp.path().join("pixiv_ambig.jsonl");
    std::fs::write(
        &po_path,
        concat!(
            "{\"raw_tag\":\"初音ミク\",\"canonical_tag\":\"初音ミク\",\"cn_name\":\"初音未来\"}\n",
            "{\"raw_tag\":\"ドラゴンA\",\"canonical_tag\":\"ドラゴンA\",\"cn_name\":\"龙\"}\n",
            "{\"raw_tag\":\"ドラゴンB\",\"canonical_tag\":\"ドラゴンB\",\"cn_name\":\"龙\"}\n"
        ),
    )
    .unwrap();

    let svc = VendorPixivService::with_in_memory().unwrap();
    svc.dispatch_json(
        "dictionary.import",
        &json!({ "site": "pixiv", "format": "jsonl_patch", "path": po_path, "revision": "r1" }),
    )
    .await
    .unwrap();

    // 1. strict_raw blocks Simplified Chinese translation "初音未来"
    let strict_plan = svc
        .dispatch_json(
            "agent_ops.bookmarks.plan",
            &json!({
                "source": "pixiv",
                "targetScope": "remote_bookmark_tags",
                "tagResolutionMode": "strict_raw",
                "items": [{ "workId": "100", "addTags": ["初音未来"] }]
            }),
        )
        .await
        .unwrap();
    assert_eq!(strict_plan["data"]["unresolvedCount"], 1);
    assert_eq!(strict_plan["data"]["status"], "BLOCKED_UNRESOLVED");

    let blocked_apply = svc
        .dispatch_json(
            "agent_ops.bookmarks.apply",
            &json!({
                "planId": strict_plan["data"]["planId"],
                "expectedPlanHash": strict_plan["data"]["planHash"],
                "confirmedByUser": true,
                "idempotencyKey": "k-blocked"
            }),
        )
        .await
        .unwrap_err();
    assert!(blocked_apply.to_string().contains("unresolved"));

    // 2. resolve_to_canonical rejects ambiguous multi-match "龙"
    let ambig_plan = svc
        .dispatch_json(
            "agent_ops.bookmarks.plan",
            &json!({
                "source": "pixiv",
                "targetScope": "remote_bookmark_tags",
                "tagResolutionMode": "resolve_to_canonical",
                "items": [{ "workId": "100", "addTags": ["龙"] }]
            }),
        )
        .await
        .unwrap();
    assert_eq!(ambig_plan["data"]["unresolvedCount"], 1);
    assert_eq!(
        ambig_plan["data"]["items"][0]["resolutionStatus"],
        "AMBIGUOUS"
    );

    // 3. Valid local_tags plan checks confirmedByUser & planHash mismatch
    let ok_plan = svc
        .dispatch_json(
            "agent_ops.bookmarks.plan",
            &json!({
                "source": "danbooru",
                "targetScope": "local_tags",
                "items": [{ "workId": "200", "addTags": ["精选", "高分"] }]
            }),
        )
        .await
        .unwrap();
    let pid = ok_plan["data"]["planId"].as_str().unwrap().to_string();
    let phash = ok_plan["data"]["planHash"].as_str().unwrap().to_string();
    assert_eq!(ok_plan["data"]["unresolvedCount"], 0);

    // Unconfirmed rejected
    assert!(
        svc.dispatch_json(
            "agent_ops.bookmarks.apply",
            &json!({
                "planId": pid,
                "expectedPlanHash": phash,
                "confirmedByUser": false,
                "idempotencyKey": "k-1"
            }),
        )
        .await
        .is_err()
    );
    // Hash mismatch rejected
    assert!(
        svc.dispatch_json(
            "agent_ops.bookmarks.apply",
            &json!({
                "planId": pid,
                "expectedPlanHash": "deadbeef",
                "confirmedByUser": true,
                "idempotencyKey": "k-1"
            }),
        )
        .await
        .is_err()
    );

    // Valid apply + idempotent replay + local_tags rollback
    let applied = svc
        .dispatch_json(
            "agent_ops.bookmarks.apply",
            &json!({
                "planId": pid,
                "expectedPlanHash": phash,
                "confirmedByUser": true,
                "idempotencyKey": "k-1"
            }),
        )
        .await
        .unwrap();
    assert_eq!(applied["data"]["succeededCount"], 1);
    assert_eq!(applied["data"]["idempotentReplay"], false);

    let replayed = svc
        .dispatch_json(
            "agent_ops.bookmarks.apply",
            &json!({
                "planId": pid,
                "expectedPlanHash": phash,
                "confirmedByUser": true,
                "idempotencyKey": "k-1"
            }),
        )
        .await
        .unwrap();
    assert_eq!(replayed["data"]["idempotentReplay"], true);
    assert_eq!(
        svc.local
            .dictionary
            .list_bookmark_local_tags("danbooru", None, "200")
            .unwrap(),
        vec!["精选".to_string(), "高分".to_string()]
    );

    let rolled = svc
        .dispatch_json(
            "agent_ops.bookmarks.rollback",
            &json!({ "planId": pid, "confirmedByUser": true }),
        )
        .await
        .unwrap();
    assert_eq!(rolled["data"]["rolledBackCount"], 1);
    assert!(
        svc.local
            .dictionary
            .list_bookmark_local_tags("danbooru", None, "200")
            .unwrap()
            .is_empty()
    );
}

#[tokio::test]
async fn apply_optimistic_conflict_partial_failure_retry_and_reverse_rollback_over_http() {
    let (host, handle) = spawn_server(vec![
        // Item 1 (workId 101): live detail matches expectedRestrict "public", adds "new_tag" -> SUCCEEDED
        ScriptedHttp {
            method: "GET",
            path: "/v2/illust/bookmark/detail?illust_id=101",
            status: "200 OK",
            body: r#"{"bookmark_detail":{"is_bookmarked":true,"restrict":"public","tags":[{"name":"keep","is_registered":true}]}}"#.into(),
        },
        ScriptedHttp {
            method: "POST",
            path: "/v2/illust/bookmark/add",
            status: "200 OK",
            body: "{}".into(),
        },
        // Item 2 (workId 102): live restrict drifted to "private" vs expected "public" -> FAILED_CONFLICT (NO POST)
        ScriptedHttp {
            method: "GET",
            path: "/v2/illust/bookmark/detail?illust_id=102",
            status: "200 OK",
            body: r#"{"bookmark_detail":{"is_bookmarked":true,"restrict":"private","tags":[{"name":"orig2","is_registered":true}]}}"#.into(),
        },
        // Item 3 (workId 103): live detail 500 error -> FAILED
        ScriptedHttp {
            method: "GET",
            path: "/v2/illust/bookmark/detail?illust_id=103",
            status: "500 Internal Server Error",
            body: r#"{"error":"temporary"}"#.into(),
        },
        // Retry run: ONLY retries failed items 102 & 103 (Item 101 is NOT touched again!)
        // Wait: 102 still conflicts (still private), 103 now succeeds!
        ScriptedHttp {
            method: "GET",
            path: "/v2/illust/bookmark/detail?illust_id=102",
            status: "200 OK",
            body: r#"{"bookmark_detail":{"is_bookmarked":true,"restrict":"private","tags":[{"name":"orig2","is_registered":true}]}}"#.into(),
        },
        ScriptedHttp {
            method: "GET",
            path: "/v2/illust/bookmark/detail?illust_id=103",
            status: "200 OK",
            body: r#"{"bookmark_detail":{"is_bookmarked":true,"restrict":"public","tags":[{"name":"orig3","is_registered":true}]}}"#.into(),
        },
        ScriptedHttp {
            method: "POST",
            path: "/v2/illust/bookmark/add",
            status: "200 OK",
            body: "{}".into(),
        },
        // Reverse rollback: restores 103 FIRST, then 101 SECOND!
        ScriptedHttp {
            method: "POST",
            path: "/v2/illust/bookmark/add",
            status: "200 OK",
            body: "{}".into(),
        },
        ScriptedHttp {
            method: "POST",
            path: "/v2/illust/bookmark/add",
            status: "200 OK",
            body: "{}".into(),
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

    let plan = svc
        .dispatch_json(
            "agent_ops.bookmarks.plan",
            &json!({
                "source": "pixiv",
                "targetScope": "remote_bookmark_tags",
                "items": [
                    { "workId": "101", "expectedRestrict": "public", "addTags": ["new_tag"] },
                    { "workId": "102", "expectedRestrict": "public", "addTags": ["x"] },
                    { "workId": "103", "expectedRestrict": "public", "addTags": ["new_3"] }
                ]
            }),
        )
        .await
        .unwrap();
    let pid = plan["data"]["planId"].as_str().unwrap().to_string();
    let phash = plan["data"]["planHash"].as_str().unwrap().to_string();

    let apply_res = svc
        .dispatch_json(
            "agent_ops.bookmarks.apply",
            &json!({
                "planId": pid,
                "expectedPlanHash": phash,
                "confirmedByUser": true,
                "idempotencyKey": "k-multi",
            }),
        )
        .await
        .unwrap();
    assert_eq!(apply_res["data"]["status"], "PARTIAL_FAILED");
    assert_eq!(apply_res["data"]["succeededCount"], 1);
    assert_eq!(apply_res["data"]["failedCount"], 2);
    assert_eq!(apply_res["data"]["items"][1]["status"], "FAILED_CONFLICT");

    let retry_res = svc
        .dispatch_json(
            "agent_ops.bookmarks.retry",
            &json!({ "planId": pid, "confirmedByUser": true }),
        )
        .await
        .unwrap();
    assert_eq!(retry_res["data"]["succeededCount"], 2);
    assert_eq!(retry_res["data"]["failedCount"], 1);
    assert_eq!(retry_res["data"]["items"][0]["skippedPreviouslyDone"], true);

    let rb = svc
        .dispatch_json(
            "agent_ops.bookmarks.rollback",
            &json!({ "planId": pid, "confirmedByUser": true }),
        )
        .await
        .unwrap();
    assert_eq!(rb["data"]["rolledBackCount"], 2);

    let recorded = handle.await.unwrap();
    // Reverse order: 103 restored before 101
    assert!(recorded[7].2.contains("illust_id=103"));
    assert!(recorded[7].2.contains("tags%5B%5D=orig3"));
    assert!(recorded[8].2.contains("illust_id=101"));
    assert!(recorded[8].2.contains("tags%5B%5D=keep"));
    assert!(!recorded[8].2.contains("new_tag"));
}
