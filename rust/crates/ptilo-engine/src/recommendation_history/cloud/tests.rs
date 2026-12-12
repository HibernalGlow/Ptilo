use super::*;
#[test]
fn recommendation_history_plain_archive_round_trips_without_key() {
    let archive = json!({"batches":[],"deleted":["dead"],"clearedThrough":23});
    let bytes = Codec::encode(&archive).unwrap();
    assert!(is_gzip(&bytes));
    assert_eq!(Codec::decode(&bytes).unwrap(), archive);
    assert!(resource_name(42).ends_with("-recommendations-v2.json.gz"));
}

#[test]
fn non_conditional_servers_use_the_compatibility_strategy() {
    assert_eq!(
        write_strategy(
            StatusCode::PRECONDITION_FAILED,
            StatusCode::PRECONDITION_FAILED
        ),
        WriteStrategy::Conditional
    );
    assert_eq!(
        write_strategy(StatusCode::OK, StatusCode::OK),
        WriteStrategy::CompareBeforeOverwrite
    );
}

#[test]
fn compare_before_overwrite_only_accepts_an_unchanged_remote() {
    let expected = RemoteSnapshot {
        bytes: vec![1, 2, 3],
        strong_etag: Some("\"old\"".into()),
    };
    let same = RemoteSnapshot {
        bytes: vec![1, 2, 3],
        strong_etag: None,
    };
    let changed = RemoteSnapshot {
        bytes: vec![1, 2, 4],
        strong_etag: expected.strong_etag.clone(),
    };
    assert!(same_remote(Some(&expected), Some(&same)));
    assert!(!same_remote(Some(&expected), Some(&changed)));
    assert!(same_remote(None, None));
    assert!(!same_remote(None, Some(&same)));
}

#[test]
fn recommendation_history_rejects_legacy_encrypted_envelope() {
    // Legacy v1 envelope: version byte 1 + nonce + ciphertext, not gzip.
    let legacy = [&[1u8][..], &[0u8; 40]].concat();
    assert!(Codec::decode(&legacy).is_err());
    assert!(strong_etag("\"tag\""));
    assert!(!strong_etag("W/\"tag\""));
}

use std::{path::Path, time::Duration};

use tokio::{
    io::{AsyncBufReadExt, AsyncReadExt, AsyncWriteExt, BufReader},
    net::TcpListener,
    task::JoinHandle,
};

const ACCOUNT: i64 = 42;

struct Exchange {
    method: &'static str,
    path_suffix: String,
    condition: Option<(&'static str, &'static str)>,
    status: &'static str,
    etag: Option<&'static str>,
    body: Vec<u8>,
    pushed_works: Vec<i64>,
}

impl Exchange {
    fn new(method: &'static str, path_suffix: impl Into<String>, status: &'static str) -> Self {
        Self {
            method,
            path_suffix: path_suffix.into(),
            condition: None,
            status,
            etag: None,
            body: vec![],
            pushed_works: vec![],
        }
    }

    fn pull(archive: &Value, etag: Option<&'static str>) -> Self {
        Self {
            etag,
            body: Codec::encode(archive).unwrap(),
            ..Self::new("GET", resource_name(ACCOUNT), "200 OK")
        }
    }

    fn conditioned(mut self, key: &'static str, value: &'static str) -> Self {
        self.condition = Some((key, value));
        self
    }
}

async fn serve(script: Vec<Exchange>) -> (Url, JoinHandle<()>) {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let url = Url::parse(&format!("http://{}", listener.local_addr().unwrap())).unwrap();
    let runner = tokio::spawn(async move {
        for exchange in script {
            let (stream, _) = listener.accept().await.unwrap();
            let mut stream = BufReader::new(stream);
            let mut line = String::new();
            stream.read_line(&mut line).await.unwrap();
            let mut fields = line.split_whitespace();
            assert_eq!(fields.next(), Some(exchange.method));
            let path = fields.next().unwrap();
            if exchange.path_suffix == "/probe-" {
                assert!(path.rsplit_once('/').unwrap().1.starts_with("probe-"));
            } else {
                assert!(path.ends_with(&exchange.path_suffix), "{path}");
            }
            let mut length = 0;
            let mut condition = None;
            loop {
                line.clear();
                assert!(stream.read_line(&mut line).await.unwrap() > 0);
                if line == "\r\n" {
                    break;
                }
                let (name, value) = line.trim_end().split_once(':').unwrap();
                match name.to_ascii_lowercase().as_str() {
                    "content-length" => length = value.trim().parse().unwrap(),
                    "if-match" | "if-none-match" => {
                        assert!(condition.is_none());
                        condition = Some((name.to_ascii_lowercase(), value.trim().to_owned()));
                    }
                    _ => {}
                }
            }
            assert_eq!(
                condition
                    .as_ref()
                    .map(|(key, value)| (key.as_str(), value.as_str())),
                exchange.condition
            );
            let mut body = vec![0; length];
            stream.read_exact(&mut body).await.unwrap();
            if !exchange.pushed_works.is_empty() {
                assert_eq!(works(&Codec::decode(&body).unwrap()), exchange.pushed_works);
            }
            let etag = exchange
                .etag
                .map(|tag| format!("ETag: {tag}\r\n"))
                .unwrap_or_default();
            let headers = format!(
                "HTTP/1.1 {}\r\n{etag}Content-Length: {}\r\nConnection: close\r\n\r\n",
                exchange.status,
                exchange.body.len()
            );
            stream.write_all(headers.as_bytes()).await.unwrap();
            stream.write_all(&exchange.body).await.unwrap();
        }
    });
    (url, runner)
}

fn probe(etag: Option<&'static str>) -> Vec<Exchange> {
    let mut exchanges = vec![
        Exchange::new("MKCOL", "/Ptilo", "405 Method Not Allowed"),
        Exchange::new("MKCOL", "/ptilo-reading-v1", "405 Method Not Allowed"),
        Exchange::new("PUT", "/probe-", "201 Created").conditioned("if-none-match", "*"),
        Exchange::new("PUT", "/probe-", "412 Precondition Failed")
            .conditioned("if-none-match", "*"),
        Exchange::new("PUT", "/probe-", "412 Precondition Failed")
            .conditioned("if-match", "\"not-current\""),
        Exchange {
            etag,
            body: vec![0x54],
            ..Exchange::new("GET", "/probe-", "200 OK")
        },
    ];
    if let Some(tag) = etag.filter(|tag| strong_etag(tag)) {
        exchanges
            .push(Exchange::new("PUT", "/probe-", "204 No Content").conditioned("if-match", tag));
    }
    exchanges.push(Exchange::new("DELETE", "/probe-", "204 No Content"));
    exchanges
}

fn archive(work: i64) -> Value {
    let now = current_unix_ms();
    json!({"batches":[{"id":format!("cloud-{work}"),"type":"illust",
        "createdAt":now,"updatedAt":now,"works":[work]}]})
}

fn works(archive: &Value) -> Vec<i64> {
    let mut ids = archive["batches"]
        .as_array()
        .unwrap()
        .iter()
        .flat_map(|batch| batch["works"].as_array().unwrap().iter())
        .map(|id| id.as_i64().unwrap())
        .collect::<Vec<_>>();
    ids.sort_unstable();
    ids
}

async fn sync(script: Vec<Exchange>, has_local: bool) -> (Value, Vec<i64>) {
    let local = crate::LocalEngine::open(Path::new(":memory:")).unwrap();
    let service = VendorPixivService::with_config(local, Default::default(), Default::default());
    service.dispatch_json("auth.save_session", &json!({
        "userId":ACCOUNT, "userName":"Fixture", "accessToken":"local", "refreshToken":"local",
    })).await.unwrap();
    if has_local {
        service
            .dispatch_json(
                "recommendation_history.save_page",
                &json!({
                    "accountId":ACCOUNT, "recommendationType":"illust", "items":[{"id":1}],
                }),
            )
            .await
            .unwrap();
    }
    let config = service.local.with_conn(load_sync_config).unwrap();
    let mut webdav = WebDav::new(&json!({"webDavUrl":"https://localhost"}), String::new()).unwrap();
    let (base, runner) = serve(script).await;
    // Use local HTTP only for this fixture. Production construction requires HTTPS.
    webdav.base = base;
    let result = tokio::time::timeout(
        Duration::from_secs(3),
        service.sync_recommendation_archive(&webdav, &config, ACCOUNT),
    )
    .await
    .unwrap()
    .unwrap();
    tokio::time::timeout(Duration::from_secs(3), runner)
        .await
        .unwrap()
        .unwrap();
    let saved = service
        .dispatch_json(
            "recommendation_history.export_archive",
            &json!({"accountId":ACCOUNT}),
        )
        .await
        .unwrap();
    (result["data"]["changed"].clone(), works(&saved["data"]))
}

#[tokio::test]
async fn pull_without_strong_etag_imports_without_a_probe_or_write() {
    for etag in [None, Some("W/\"archive\"")] {
        assert_eq!(
            sync(vec![Exchange::pull(&archive(2), etag)], false).await,
            (json!(false), vec![2])
        );
    }
}

#[tokio::test]
async fn a_missing_or_weak_probe_etag_uses_content_comparison() {
    for etag in [None, Some("W/\"probe\"")] {
        let remote = archive(2);
        let mut script = vec![Exchange::pull(&remote, None)];
        script.extend(probe(etag));
        script.push(Exchange::pull(&remote, Some("W/\"archive\"")));
        script.push(Exchange {
            pushed_works: vec![1, 2],
            ..Exchange::new("PUT", resource_name(ACCOUNT), "204 No Content")
        });
        assert_eq!(sync(script, true).await, (json!(true), vec![1, 2]));
    }
}

#[tokio::test]
async fn missing_resource_etag_remerges_when_the_remote_changes_before_overwrite() {
    let initial = archive(2);
    let latest = archive(3);
    let mut script = vec![Exchange::pull(&initial, None)];
    script.extend(probe(Some("\"probe\"")));
    script.extend([
        Exchange::pull(&latest, Some("W/\"latest\"")),
        Exchange::pull(&latest, Some("W/\"latest\"")),
        Exchange::pull(&latest, None),
        Exchange {
            pushed_works: vec![1, 2, 3],
            ..Exchange::new("PUT", resource_name(ACCOUNT), "204 No Content")
        },
    ]);
    assert_eq!(sync(script, true).await, (json!(true), vec![1, 2, 3]));
}

#[tokio::test]
async fn strong_resource_etag_keeps_conditional_writes() {
    let mut script = vec![Exchange::pull(&archive(2), Some("\"archive\""))];
    script.extend(probe(Some("\"probe\"")));
    script.push(Exchange {
        pushed_works: vec![1, 2],
        ..Exchange::new("PUT", resource_name(ACCOUNT), "204 No Content")
            .conditioned("if-match", "\"archive\"")
    });
    assert_eq!(sync(script, true).await, (json!(true), vec![1, 2]));
}
