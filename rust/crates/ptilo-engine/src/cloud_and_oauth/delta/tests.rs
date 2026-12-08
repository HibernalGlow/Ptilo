use std::collections::BTreeMap;
use std::sync::{Arc, Mutex};

use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpListener;

use super::*;

#[derive(Default)]
struct WebDav {
    files: BTreeMap<String, (String, Vec<u8>)>,
    requests: Vec<(String, String, usize)>,
    reject_next_manifest: bool,
    hide_etag: bool,
}

async fn server() -> (String, Arc<Mutex<WebDav>>, tokio::task::JoinHandle<()>) {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let base = format!("http://{}", listener.local_addr().unwrap());
    let state = Arc::new(Mutex::new(WebDav::default()));
    let shared = state.clone();
    let task = tokio::spawn(async move {
        while let Ok((mut conn, _)) = listener.accept().await {
            let shared = shared.clone();
            tokio::spawn(async move {
                let mut request = Vec::new();
                let head_end = loop {
                    if let Some(idx) = request.windows(4).position(|w| w == b"\r\n\r\n") {
                        break idx + 4;
                    }
                    let mut buf = [0; 4096];
                    let n = conn.read(&mut buf).await.unwrap();
                    if n == 0 {
                        return;
                    }
                    request.extend_from_slice(&buf[..n]);
                };
                let head = std::str::from_utf8(&request[..head_end])
                    .unwrap()
                    .to_owned();
                let mut start = head.lines().next().unwrap().split_whitespace();
                let method = start.next().unwrap();
                let path = start.next().unwrap();
                let headers: BTreeMap<_, _> = head
                    .lines()
                    .skip(1)
                    .filter_map(|line| line.split_once(':'))
                    .map(|(k, v)| (k.to_ascii_lowercase(), v.trim()))
                    .collect();
                let length = headers
                    .get("content-length")
                    .and_then(|v| v.parse::<usize>().ok())
                    .unwrap_or(0);
                while request.len() < head_end + length {
                    let mut buf = [0; 4096];
                    let n = conn.read(&mut buf).await.unwrap();
                    if n == 0 {
                        return;
                    }
                    request.extend_from_slice(&buf[..n]);
                }
                let body = &request[head_end..head_end + length];
                let (status, etag, output) = {
                    let mut state = shared.lock().unwrap();
                    match method {
                        "GET" => {
                            let result = state
                                .files
                                .get(path)
                                .map(|(etag, data)| {
                                    (
                                        "200 OK",
                                        (!state.hide_etag).then(|| etag.clone()),
                                        data.clone(),
                                    )
                                })
                                .unwrap_or(("404 Not Found", None, vec![]));
                            state
                                .requests
                                .push((method.into(), path.into(), result.2.len()));
                            result
                        }
                        "PUT" => {
                            state
                                .requests
                                .push((method.into(), path.into(), body.len()));
                            let reject = path.ends_with(".delta")
                                && std::mem::take(&mut state.reject_next_manifest);
                            let previous = state.files.get(path);
                            let fail = reject
                                || (headers.get("if-none-match") == Some(&"*")
                                    && state.files.contains_key(path))
                                || headers.get("if-match").is_some_and(|v| {
                                    previous.map(|(tag, _)| tag.as_str()) != Some(v)
                                });
                            if fail {
                                ("412 Precondition Failed", None, vec![])
                            } else {
                                let tag = format!("\"{}\"", parts::hash(body));
                                state.files.insert(path.into(), (tag, body.to_vec()));
                                ("201 Created", None, vec![])
                            }
                        }
                        _ => panic!("unexpected request {method}"),
                    }
                };
                let etag = etag
                    .map(|tag| format!("ETag: {tag}\r\n"))
                    .unwrap_or_default();
                let hdr = format!(
                    "HTTP/1.1 {status}\r\n{etag}Content-Length: {}\r\nConnection: close\r\n\r\n",
                    output.len()
                );
                conn.write_all(hdr.as_bytes()).await.unwrap();
                conn.write_all(&output).await.unwrap();
            });
        }
    });
    (base, state, task)
}

fn fixture(n: u32) -> Value {
    json!({"version":2,"timestamp":100,"settings":{},"history":(1..=n).rev().map(|i| json!({
        "workId":i,"workType":"illust","visitedAt":i,"pageCount":3,
        "title":format!("Art {i}: {}", parts::hash(&i.to_le_bytes())),
    })).collect::<Vec<_>>(),"quickReviewStates":{"1":{"accountId":1,"updatedAt":100,
        "statuses":(1..=n).map(|i|(i.to_string(),json!("read"))).collect::<serde_json::Map<_,_>>()
    }}})
}

fn config(base: &str, policy: &str) -> Value {
    json!({"provider":"WEBDAV","webDavUrl":base,"webDavRemotePath":"/Ptilo/backup.json.delta","conflictPolicy":policy,"syncIncludeHistory":true})
}

#[tokio::test]
async fn delta_sync_puts_only_changed_chunks_and_downloads_only_changed_chunks() {
    let (base, server, task) = server().await;
    let cfg = config(&base, "MERGE_THREE_WAY");
    let secret = SyncSecrets::default();
    let first = fixture(2500);
    let a = sync(&cfg, &secret, first.clone(), None, 100)
        .await
        .unwrap()
        .1;
    assert_eq!(a.direction, "PUSH");
    let original_upload = server
        .lock()
        .unwrap()
        .requests
        .iter()
        .filter(|(m, p, _)| m == "PUT" && p.ends_with(".gz"))
        .map(|(_, _, b)| b)
        .sum::<usize>();
    server.lock().unwrap().requests.clear();

    let b = sync(&cfg, &secret, first.clone(), Some(&a.merged_snapshot), 200)
        .await
        .unwrap()
        .1;
    assert_eq!(b.direction, "NO_OP");
    let req = std::mem::take(&mut server.lock().unwrap().requests);
    assert_eq!(req.len(), 1);
    assert_eq!(req[0].0, "GET");
    let noop_bytes = req[0].2;
    assert!(noop_bytes < 2300);

    let mut changed = first.clone();
    changed["history"][0]["pageCount"] = json!(9);
    let envelope = crate::ptilo_compat_sync::build_cmp_sync_envelope_value(&changed, None, 300);
    let full = crate::ptilo_compat_sync::encode_gzip_json(&envelope)
        .unwrap()
        .len();
    let c = sync(&cfg, &secret, changed, Some(&a.merged_snapshot), 300)
        .await
        .unwrap()
        .1;
    assert_eq!(c.direction, "PUSH");
    let req = std::mem::take(&mut server.lock().unwrap().requests);
    let chunks: Vec<_> = req
        .iter()
        .filter(|(m, p, _)| m == "PUT" && p.ends_with(".gz"))
        .collect();
    assert_eq!(chunks.len(), 1);
    let delta_bytes = req.iter().map(|(_, _, n)| *n).sum::<usize>();
    eprintln!(
        "initial chunk upload={original_upload} B; idle manifest={noop_bytes} B; single-edit HTTP bodies={delta_bytes} B; legacy full upload alone={full} B"
    );
    assert!(delta_bytes * 5 < full);

    let d = sync(&cfg, &secret, first, Some(&a.merged_snapshot), 400)
        .await
        .unwrap()
        .1;
    assert_eq!(d.direction, "PULL");
    assert_eq!(d.merged_snapshot["history"][0]["pageCount"], 9);
    assert_eq!(d.merged_snapshot["history"].as_array().unwrap().len(), 2500);
    assert_eq!(
        d.merged_snapshot["quickReviewStates"]["1"]["statuses"]
            .as_object()
            .unwrap()
            .len(),
        2500
    );
    let req = std::mem::take(&mut server.lock().unwrap().requests);
    assert!(req.iter().all(|(m, _, _)| m == "GET"));
    assert_eq!(req.iter().filter(|(_, p, _)| p.ends_with(".gz")).count(), 1);
    task.abort();
}

#[tokio::test]
async fn delta_keeps_legacy_intact_and_refuses_missing_etag_or_concurrent_write() {
    let (base, server, task) = server().await;
    let cfg = config(&base, "PREFER_REMOTE");
    let secret = SyncSecrets::default();
    let legacy_path = "/Ptilo/backup.json";
    let legacy = serde_json::to_vec(&json!({"app":"Ptilo","schemaVersion":4,"exportedAt":50,
        "browseHistory":[{"workId":999,"workType":"illust","visitedAt":2,"pageCount":4},{"workId":2,"workType":"illust","visitedAt":2,"pageCount":8}]}))
    .unwrap();
    server
        .lock()
        .unwrap()
        .files
        .insert(legacy_path.into(), ("legacy".into(), legacy.clone()));
    let a = sync(&cfg, &secret, fixture(2), None, 100).await.unwrap().1;
    assert_eq!(a.merged_snapshot["history"].as_array().unwrap().len(), 3);
    assert_eq!(a.merged_snapshot["history"][1]["pageCount"], 8);
    assert_eq!(server.lock().unwrap().files[legacy_path].1, legacy);
    let seeded = server.lock().unwrap().files["/Ptilo/backup.json.delta"]
        .1
        .clone();
    let cfg = config(&base, "PREFER_LOCAL");
    let local = fixture(3);
    server.lock().unwrap().hide_etag = true;
    server.lock().unwrap().requests.clear();
    assert!(
        sync(&cfg, &secret, local.clone(), Some(&a.merged_snapshot), 200)
            .await
            .is_err()
    );
    assert!(
        server
            .lock()
            .unwrap()
            .requests
            .iter()
            .all(|(m, _, _)| m == "GET")
    );
    {
        let mut s = server.lock().unwrap();
        s.hide_etag = false;
        s.reject_next_manifest = true;
    }
    assert!(
        sync(&cfg, &secret, local, Some(&a.merged_snapshot), 300)
            .await
            .is_err()
    );
    assert_eq!(
        server.lock().unwrap().files["/Ptilo/backup.json.delta"].1,
        seeded
    );
    assert_eq!(server.lock().unwrap().files[legacy_path].1, legacy);
    task.abort();
}

#[tokio::test]
async fn delta_rejects_corrupted_chunks_before_changes_are_applied() {
    let (base, server, task) = server().await;
    let cfg = config(&base, "PREFER_REMOTE");
    let secret = SyncSecrets::default();
    sync(&cfg, &secret, fixture(4), None, 100).await.unwrap();
    let mut s = server.lock().unwrap();
    for (path, (_, data)) in &mut s.files {
        if path.ends_with(".gz") {
            data[0] = 0;
        }
    }
    s.requests.clear();
    drop(s);
    let empty = json!({"version":2,"timestamp":200,"settings":{},"history":[]});
    assert!(sync(&cfg, &secret, empty, None, 200).await.is_err());
    assert!(
        server
            .lock()
            .unwrap()
            .requests
            .iter()
            .all(|(m, _, _)| m == "GET")
    );
    task.abort();
}

async fn sync_engine(
    engine: &crate::local_store::LocalEngine,
    now: i64,
) -> super::SyncMergeOutcome {
    let (cfg, secrets, local) = engine.load_sync_state().unwrap();
    let base = engine.load_sync_base_snapshot().unwrap();
    let (ok, outcome) =
        super::super::sync_cloud_three_way(&cfg, &secrets, &local, base.as_deref(), now)
            .await
            .unwrap();
    assert!(ok);
    engine
        .apply_merged_sync_snapshot(&outcome.merged_snapshot)
        .unwrap();
    outcome
}

#[tokio::test]
async fn delta_sqlite_pull_converges_and_keeps_excluded_history() {
    use crate::local_store::LocalEngine;
    use std::path::Path;

    let (base, remote, task) = server().await;
    let a = LocalEngine::open(Path::new(":memory:")).unwrap();
    let b = LocalEngine::open(Path::new(":memory:")).unwrap();
    let cfg = config(&base, "MERGE_THREE_WAY");
    for engine in [&a, &b] {
        engine
            .try_dispatch("sync.config.save", &cfg)
            .unwrap()
            .unwrap();
    }
    a.try_dispatch(
        "history.add",
        &json!({"workId": 123, "title": "Old visit", "pageCount": 9}),
    )
    .unwrap();
    assert_eq!(sync_engine(&a, 100).await.direction, "PUSH");
    assert_eq!(sync_engine(&b, 200).await.direction, "PULL");
    remote.lock().unwrap().requests.clear();
    assert_eq!(sync_engine(&b, 300).await.direction, "NO_OP");
    assert_eq!(remote.lock().unwrap().requests.len(), 1);
    let view = |engine: &LocalEngine| -> Value {
        serde_json::from_str(&engine.load_sync_state().unwrap().2).unwrap()
    };
    assert_eq!(view(&b)["history"][0]["pageCount"], 9);

    let mut excluded = config(&base, "PREFER_LOCAL");
    excluded["syncIncludeHistory"] = json!(false);
    b.try_dispatch("sync.config.save", &excluded)
        .unwrap()
        .unwrap();
    remote.lock().unwrap().requests.clear();
    assert_eq!(sync_engine(&b, 400).await.direction, "NO_OP");
    assert_eq!(remote.lock().unwrap().requests.len(), 1);

    // A deletion propagates only to a peer that has opted in to history.
    a.try_dispatch("history.clear", &json!({})).unwrap();
    assert_eq!(sync_engine(&a, 500).await.direction, "PUSH");
    assert_eq!(sync_engine(&b, 600).await.direction, "NO_OP");
    assert_eq!(
        b.try_dispatch("history.list", &json!({})).unwrap().unwrap()["data"][0]["workId"],
        123
    );
    b.try_dispatch("sync.config.save", &cfg).unwrap().unwrap();
    // A peer that skipped a domain has no common baseline for its local edits.
    // Establish the previous known version for the enabled-peer deletion test.
    assert_eq!(sync_engine(&b, 700).await.direction, "PUSH");
    assert_eq!(sync_engine(&a, 800).await.direction, "PULL");
    a.try_dispatch("history.clear", &json!({})).unwrap();
    assert_eq!(sync_engine(&a, 900).await.direction, "PUSH");
    assert_eq!(sync_engine(&b, 1000).await.direction, "PULL");
    assert_eq!(view(&b)["history"], json!([]));
    assert_eq!(sync_engine(&b, 1100).await.direction, "NO_OP");
    task.abort();
}

#[tokio::test]
async fn delta_roundtrips_review_marks_from_two_sqlite_devices() {
    use crate::local_store::LocalEngine;
    use std::path::Path;

    let (base, remote, task) = server().await;
    let a = LocalEngine::open(Path::new(":memory:")).unwrap();
    let b = LocalEngine::open(Path::new(":memory:")).unwrap();
    let cfg = config(&base, "MERGE_THREE_WAY");
    for engine in [&a, &b] {
        engine
            .try_dispatch("sync.config.save", &cfg)
            .unwrap()
            .unwrap();
    }
    a.try_dispatch(
        "quick_review.save",
        &json!({"accountId": 42, "state": {
            "accountId": 42, "statuses": {"7001":"read"}, "seenPages":{"7001":[0, 1]}
        }}),
    )
    .unwrap()
    .unwrap();
    b.try_dispatch(
        "quick_review.save",
        &json!({"accountId": 42, "state": {
            "accountId": 42, "statuses": {"7002":"read"}, "novelStatuses": {"7001":"viewed"},
            "novelSeenPages":{"7001":[3]}
        }}),
    )
    .unwrap()
    .unwrap();
    assert_eq!(sync_engine(&a, 100).await.direction, "PUSH");
    assert_eq!(sync_engine(&b, 200).await.direction, "MERGE");
    assert_eq!(sync_engine(&a, 300).await.direction, "PULL");
    remote.lock().unwrap().requests.clear();
    for engine in [&a, &b] {
        let loaded = engine
            .try_dispatch("quick_review.load", &json!({"accountId": 42}))
            .unwrap()
            .unwrap();
        let state = &loaded["data"]["state"];
        assert_eq!(state["statuses"], json!({"7001":"read", "7002":"read"}));
        assert_eq!(state["seenPages"]["7001"], json!([0, 1]));
        assert_eq!(state["novelStatuses"]["7001"], "viewed");
        assert_eq!(state["novelSeenPages"]["7001"], json!([3]));
        assert_eq!(sync_engine(engine, 400).await.direction, "NO_OP");
    }
    assert_eq!(remote.lock().unwrap().requests.len(), 2);
    task.abort();
}
