use super::*;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::TcpListener;

// The production entry only accepts HTTPS. This loopback server exercises the
// real WebDAV transport independently from platform trust and database setup.
#[tokio::test]
async fn encrypted_webdav_roundtrip() {
    let socket = TcpListener::bind("127.0.0.1:0").unwrap();
    let url = format!("http://{}", socket.local_addr().unwrap());
    let first_device_key =
        derive_x_sync_key("https://dav.example/Ptilo", "test-user", "test-passphrase");
    let second_device_key =
        derive_x_sync_key("https://dav.example/Ptilo", "test-user", "test-passphrase");
    assert_eq!(first_device_key, second_device_key);
    let key = first_device_key.as_str();
    let key_for_assert = first_device_key.clone();
    let server = std::thread::spawn(move || {
        let mut data = Vec::new();
        for method in ["PROPFIND", "PUT", "GET", "DELETE"] {
            let (mut stream, _) = socket.accept().unwrap();
            let mut reader = BufReader::new(&stream);
            let mut first = String::new();
            reader.read_line(&mut first).unwrap();
            assert!(first.starts_with(&format!("{method} /ptilo-x/")));
            let mut n = 0;
            for line in reader.by_ref().lines() {
                let line = line.unwrap();
                if line.is_empty() {
                    break;
                }
                if let Some(v) = line.to_ascii_lowercase().strip_prefix("content-length: ") {
                    n = v.parse().unwrap()
                }
            }
            let mut body = vec![0; n];
            reader.read_exact(&mut body).unwrap();
            if method == "PUT" {
                let text = std::str::from_utf8(&body).unwrap();
                assert!(
                    !text.contains("fixture")
                        && !text.contains(&key_for_assert)
                        && !text.contains("auth_token")
                );
                data = body;
            }
            let response = if method == "GET" {
                data.as_slice()
            } else {
                &[]
            };
            write!(
                stream,
                "HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: {}\r\n\r\n",
                response.len()
            )
            .unwrap();
            stream.write_all(response).unwrap();
        }
    });
    let client = reqwest::Client::builder()
        .no_proxy()
        .timeout(std::time::Duration::from_secs(5))
        .build()
        .unwrap();
    let dav = venire_sync_core::WebDavClient::new(
        reqwest_middleware::ClientBuilder::new(client).build(),
        &url,
        "test",
        "test",
    )
    .unwrap();
    let first = XService::default();
    let second = XService::default();
    let result = first
        .dispatch(
            "x.session.importBrowserJson",
            &json!({"key":key,"browserJson":json!([
        {"name":"auth_token","value":"fixture-token","domain":"x.com"},
        {"name":"ct0","value":"fixture-csrf","domain":"x.com"}
    ]).to_string()}),
        )
        .await;
    let params = json!({"key":key,"envelope":result["data"]["envelope"]});
    let path = "/sync.json";
    assert_eq!(
        exchange(&first, "x.session.push", params, &dav, path, Some(key))
            .await
            .unwrap()["ok"],
        true
    );
    let restored = exchange(
        &second,
        "x.session.pull",
        json!({"key":second_device_key}),
        &dav,
        path,
        Some(&second_device_key),
    )
    .await
    .unwrap();
    assert_eq!(restored["ok"], true);
    assert_eq!(restored["data"]["sessionRef"], result["data"]["sessionRef"]);
    assert_eq!(
        exchange(
            &second,
            "x.session.removeRemote",
            json!({}),
            &dav,
            path,
            Some(&second_device_key)
        )
        .await
        .unwrap()["ok"],
        true
    );
    server.join().unwrap();
}
