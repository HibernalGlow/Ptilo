use std::process::Command;

use ptilo_engine::VendorPixivService;
use ptilo_engine::direct_config::{DesktopProxyType, EffectiveNetworkConfig, PixivNetworkTarget};
use ptilo_engine::direct_tls::PixivDirectTransport;
use ptilo_engine::direct_tuner::RouteTier;
use serde_json::json;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpListener;

async fn serve(body: &'static str) -> String {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let url = format!("http://{}", listener.local_addr().unwrap());
    tokio::spawn(async move {
        while let Ok((mut socket, _)) = listener.accept().await {
            let mut request = [0u8; 4096];
            socket.read(&mut request).await.unwrap();
            let response = format!(
                "HTTP/1.1 200 OK\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
                body.len()
            );
            socket.write_all(response.as_bytes()).await.unwrap();
        }
    });
    url
}

#[tokio::test]
async fn desktop_proxy_switches() {
    // Isolate reqwest's environment discovery from other tests and from the host.
    let Ok(origin) = std::env::var("PTILO_TEST_ORIGIN") else {
        let origin = serve("origin").await;
        let proxy = serve("proxy").await;
        let result = tokio::task::spawn_blocking(move || {
            Command::new(std::env::current_exe().unwrap())
                .args(["--exact", "desktop_proxy_switches", "--nocapture"])
                .env("PTILO_TEST_ORIGIN", origin)
                .env("http_proxy", &proxy)
                .env("HTTP_PROXY", &proxy)
                .env("ALL_PROXY", &proxy)
                .env("all_proxy", &proxy)
                .env_remove("NO_PROXY")
                .env_remove("no_proxy")
                .env(
                    "PTILO_DIRECT_BIND_INTERFACE",
                    if cfg!(target_os = "macos") { "lo0" } else { "" },
                )
                .status()
                .unwrap()
        })
        .await
        .unwrap();
        assert!(result.success());
        return;
    };

    let dir = tempfile::tempdir().unwrap();
    let svc = VendorPixivService::with_db_path(&dir.path().join("test.db")).unwrap();
    for (i, (direct, bypass, expected)) in [
        (false, true, "proxy"),
        (true, true, "origin"),
        (true, false, "proxy"),
        (true, true, "origin"),
    ]
    .into_iter()
    .enumerate()
    {
        for (key, value) in [
            ("network.directConnect", direct),
            ("network.bypassSystemProxy", bypass),
        ] {
            svc.dispatch_json(
                "settings.set",
                &json!({"key": key, "value": value.to_string()}),
            )
            .await
            .unwrap();
        }
        let fetched = svc
            .dispatch_json(
                "media.fetch_image",
                &json!({"url": format!("{origin}/{i}.jpg"), "cacheDir": dir.path()}),
            )
            .await
            .unwrap();
        let path = fetched["path"].as_str().unwrap();
        assert_eq!(
            std::fs::read_to_string(path).unwrap(),
            expected,
            "media.fetch_image direct={direct} bypass={bypass}"
        );
    }

    let transport = PixivDirectTransport::new();
    for proxy_type in [
        DesktopProxyType::System,
        DesktopProxyType::Http,
        DesktopProxyType::Socks5,
    ] {
        let cfg = EffectiveNetworkConfig {
            desktop_proxy_type: proxy_type,
            desktop_proxy_host: std::env::var("http_proxy").unwrap(),
            ..Default::default()
        };
        for target in [
            PixivNetworkTarget::AppApi,
            PixivNetworkTarget::OAuth,
            PixivNetworkTarget::Web,
            PixivNetworkTarget::Image,
        ] {
            let (client, _, _) = transport
                .client_for_tier(target, RouteTier::DirectSystem, &cfg, None)
                .await
                .unwrap();
            let response = client.get(&origin).send().await.unwrap();
            assert_eq!(
                response.text().await.unwrap(),
                "origin",
                "{target:?} {proxy_type:?}"
            );
        }
    }
}
