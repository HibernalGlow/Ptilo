use std::collections::HashMap;
use std::io;
use std::net::{IpAddr, SocketAddr};
use std::time::{Duration, Instant};

use futures_util::stream::{self, StreamExt};
use ptilo_contracts::PtiloError;
use ptilo_network::{
    DirectTransportMode, SiteNetworkBenchmarkResult, SourceNetworkPolicy,
    network_benchmark_candidates,
};
use reqwest::dns::{Addrs, Name, Resolve, Resolving};
use reqwest::Client;
use serde_json::Value;
use tokio::time::timeout;

use super::ExternalSiteCredentials;

pub(super) fn build_site_http_client(
    credentials: &ExternalSiteCredentials,
    timeout_secs: u64,
) -> Result<Client, PtiloError> {
    build_site_http_client_with_redirects(credentials, timeout_secs, true)
}

pub(super) fn build_site_http_client_with_redirects(
    credentials: &ExternalSiteCredentials,
    timeout_secs: u64,
    follow_redirects: bool,
) -> Result<Client, PtiloError> {
    let policy = credentials.network_policy.as_ref();
    let timeout = policy.map_or_else(
        || Duration::from_secs(timeout_secs),
        |profile| Duration::from_millis(profile.read_timeout_ms.max(1_000)),
    );
    build_site_http_client_inner(credentials, Some(timeout), None, false, follow_redirects)
}

pub(super) fn build_site_download_http_client(
    credentials: &ExternalSiteCredentials,
    force_http1: bool,
) -> Result<Client, PtiloError> {
    build_site_http_client_inner(
        credentials,
        None,
        Some(Duration::from_secs(120)),
        force_http1,
        true,
    )
}

pub(super) fn build_site_image_http_client(
    credentials: &ExternalSiteCredentials,
    is_thumbnail: bool,
) -> Result<Client, PtiloError> {
    let connect_timeout = if is_thumbnail {
        Duration::from_secs(6)
    } else {
        Duration::from_secs(15)
    };
    let read_timeout = if is_thumbnail {
        Duration::from_secs(10)
    } else {
        Duration::from_secs(30)
    };
    let policy = credentials.network_policy.as_ref();
    let mut builder = Client::builder()
        .tcp_nodelay(true)
        .pool_max_idle_per_host(12)
        .connect_timeout(connect_timeout)
        .read_timeout(read_timeout);

    if let Some(profile) = policy {
        if profile.enable_sni_bypass {
            builder = builder.tls_sni(false);
        }
        if profile.enable_doh || !profile.host_overrides.is_empty() {
            builder = builder.dns_resolver(SiteDnsResolver::new(profile)?);
        }
    }

    match policy.map(|profile| profile.mode) {
        Some(DirectTransportMode::RustRhttpDirect) => {
            builder = builder.no_proxy();
        }
        Some(DirectTransportMode::CustomProxy) => {
            let proxy_url = policy
                .and_then(|profile| profile.proxy_url.as_deref())
                .filter(|url| !url.trim().is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "site network policy requires a custom proxy URL".into(),
                })?;
            builder = builder.proxy(build_proxy(proxy_url)?);
        }
        Some(DirectTransportMode::SystemProxy | DirectTransportMode::LegacyJvmFallback) | None => {
            if !credentials.proxy_url.trim().is_empty() {
                builder = builder.proxy(build_proxy(&credentials.proxy_url)?);
            }
        }
    }

    builder.build().map_err(|e| PtiloError::Internal {
        message: format!("failed to build image http client: {e}"),
    })
}

fn build_site_http_client_inner(
    credentials: &ExternalSiteCredentials,
    total_timeout: Option<Duration>,
    default_read_timeout: Option<Duration>,
    force_http1: bool,
    follow_redirects: bool,
) -> Result<Client, PtiloError> {
    let policy = credentials.network_policy.as_ref();
    let mut builder = Client::builder().tcp_nodelay(true).pool_max_idle_per_host(12);
    if let Some(timeout) = total_timeout {
        builder = builder.timeout(timeout);
    }
    if let Some(default_read_timeout) = default_read_timeout {
        let read_timeout = policy.map_or(default_read_timeout, |profile| {
            Duration::from_millis(profile.read_timeout_ms.max(1_000))
        });
        builder = builder.read_timeout(read_timeout);
    }
    if force_http1 {
        builder = builder.http1_only();
    }
    if !follow_redirects {
        builder = builder.redirect(reqwest::redirect::Policy::none());
    }

    if let Some(profile) = policy {
        builder =
            builder.connect_timeout(Duration::from_millis(profile.connect_timeout_ms.max(1_000)));
        if profile.enable_sni_bypass {
            // The URL hostname remains unchanged for Host and certificate verification.
            builder = builder.tls_sni(false);
        }
        if profile.enable_doh || !profile.host_overrides.is_empty() {
            builder = builder.dns_resolver(SiteDnsResolver::new(profile)?);
        }
    }

    match policy.map(|profile| profile.mode) {
        Some(DirectTransportMode::RustRhttpDirect) => {
            builder = builder.no_proxy();
        }
        Some(DirectTransportMode::CustomProxy) => {
            let proxy_url = policy
                .and_then(|profile| profile.proxy_url.as_deref())
                .filter(|url| !url.trim().is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "site network policy requires a custom proxy URL".into(),
                })?;
            builder = builder.proxy(build_proxy(proxy_url)?);
        }
        Some(DirectTransportMode::SystemProxy | DirectTransportMode::LegacyJvmFallback) | None => {
            if !credentials.proxy_url.trim().is_empty() {
                builder = builder.proxy(build_proxy(&credentials.proxy_url)?);
            }
        }
    }

    builder.build().map_err(|error| PtiloError::Internal {
        message: format!("failed to build external site HTTP client: {error}"),
    })
}

pub(super) async fn benchmark_site_network(
    credentials: &ExternalSiteCredentials,
    source_id: &str,
    base_url: &str,
    system_proxy_url: &str,
) -> Vec<SiteNetworkBenchmarkResult> {
    let profile = credentials
        .network_policy
        .clone()
        .unwrap_or_else(|| SourceNetworkPolicy::default_for_source(source_id));
    let candidates = network_benchmark_candidates(&profile);
    let candidates = stream::iter(candidates.into_iter().map(|candidate| {
        let mut probe_credentials = credentials.clone();
        let mut probe_policy = candidate.clone();
        probe_policy.connect_timeout_ms = probe_policy.connect_timeout_ms.min(5_000);
        probe_policy.read_timeout_ms = probe_policy.read_timeout_ms.min(8_000);
        probe_credentials.proxy_url = match candidate.mode {
            DirectTransportMode::SystemProxy | DirectTransportMode::LegacyJvmFallback => {
                system_proxy_url.to_string()
            }
            DirectTransportMode::RustRhttpDirect | DirectTransportMode::CustomProxy => String::new(),
        };
        probe_credentials.network_policy = Some(probe_policy);
        let url = base_url.to_string();
        async move {
            let started_at = Instant::now();
            let response = match build_site_http_client(&probe_credentials, 8) {
                Ok(client) => timeout(Duration::from_secs(8), client.head(&url).send()).await,
                Err(_) => {
                    return SiteNetworkBenchmarkResult {
                        policy: candidate,
                        latency_ms: None,
                        status_code: None,
                        error: Some("客户端配置无效".into()),
                    };
                }
            };
            match response {
                Ok(Ok(response)) => SiteNetworkBenchmarkResult {
                    policy: candidate,
                    latency_ms: Some(started_at.elapsed().as_millis() as u64),
                    status_code: Some(response.status().as_u16()),
                    error: None,
                },
                Ok(Err(error)) => SiteNetworkBenchmarkResult {
                    policy: candidate,
                    latency_ms: None,
                    status_code: None,
                    error: Some(error.without_url().to_string()),
                },
                Err(_) => SiteNetworkBenchmarkResult {
                    policy: candidate,
                    latency_ms: None,
                    status_code: None,
                    error: Some("连接超时".into()),
                },
            }
        }
    }))
    .buffer_unordered(3)
    .collect::<Vec<_>>()
    .await;

    let mut results = candidates;
    results.sort_by(|left, right| {
        transport_mode_order(left.policy.mode)
            .cmp(&transport_mode_order(right.policy.mode))
            .then_with(|| left.policy.enable_doh.cmp(&right.policy.enable_doh))
            .then_with(|| left.policy.enable_sni_bypass.cmp(&right.policy.enable_sni_bypass))
    });
    results
}

fn transport_mode_order(mode: DirectTransportMode) -> u8 {
    match mode {
        DirectTransportMode::RustRhttpDirect => 0,
        DirectTransportMode::SystemProxy => 1,
        DirectTransportMode::CustomProxy => 2,
        DirectTransportMode::LegacyJvmFallback => 3,
    }
}

fn build_proxy(raw: &str) -> Result<reqwest::Proxy, PtiloError> {
    reqwest::Proxy::all(raw.trim()).map_err(|error| PtiloError::InvalidArgument {
        message: format!("invalid proxy url: {error}"),
    })
}

struct SiteDnsResolver {
    overrides: HashMap<String, Vec<SocketAddr>>,
    doh_endpoint: Option<String>,
    doh_client: Option<Client>,
}

impl SiteDnsResolver {
    fn new(policy: &SourceNetworkPolicy) -> Result<Self, PtiloError> {
        let mut overrides = HashMap::new();
        for (host, ips) in &policy.host_overrides {
            let addrs = ips
                .iter()
                .filter_map(|ip| ip.parse::<IpAddr>().ok())
                .map(|ip| SocketAddr::new(ip, 0))
                .collect::<Vec<_>>();
            if !addrs.is_empty() {
                overrides.insert(host.to_ascii_lowercase(), addrs);
            }
        }

        let doh_endpoint = policy
            .enable_doh
            .then(|| policy.doh_endpoint.trim().to_string())
            .filter(|endpoint| !endpoint.is_empty());
        let doh_client = if doh_endpoint.is_some() {
            Some(
                Client::builder()
                    .no_proxy()
                    .timeout(Duration::from_secs(5))
                    .build()
                    .map_err(|error| PtiloError::Internal {
                        message: format!("failed to build site DoH client: {error}"),
                    })?,
            )
        } else {
            None
        };

        Ok(Self {
            overrides,
            doh_endpoint,
            doh_client,
        })
    }
}

impl Resolve for SiteDnsResolver {
    fn resolve(&self, name: Name) -> Resolving {
        let hostname = name.as_str().trim_end_matches('.').to_ascii_lowercase();
        if let Some(addrs) = self.overrides.get(&hostname) {
            let addrs: Addrs = Box::new(addrs.clone().into_iter());
            return Box::pin(std::future::ready(Ok(addrs)));
        }

        let doh_endpoint = self.doh_endpoint.clone();
        let doh_client = self.doh_client.clone();
        Box::pin(async move {
            let mut addresses = if let (Some(endpoint), Some(client)) = (doh_endpoint, doh_client) {
                resolve_doh(&client, &endpoint, &hostname).await
            } else {
                Vec::new()
            };
            if addresses.is_empty() {
                if let Ok(resolved) = tokio::net::lookup_host((hostname.as_str(), 0)).await {
                    addresses.extend(resolved);
                }
            }
            if addresses.is_empty() {
                let error: Box<dyn std::error::Error + Send + Sync> = Box::new(io::Error::new(
                    io::ErrorKind::NotFound,
                    format!("no DNS addresses for {hostname}"),
                ));
                return Err(error);
            }
            let addrs: Addrs = Box::new(addresses.into_iter());
            Ok(addrs)
        })
    }
}

async fn resolve_doh(client: &Client, endpoint: &str, hostname: &str) -> Vec<SocketAddr> {
    let Ok(response) = client
        .get(endpoint)
        .query(&[("name", hostname), ("type", "A")])
        .header("accept", "application/dns-json")
        .send()
        .await
    else {
        return Vec::new();
    };
    let Ok(body) = response.json::<Value>().await else {
        return Vec::new();
    };
    body.get("Answer")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
        .filter_map(|answer| answer.get("data")?.as_str())
        .filter_map(|raw| raw.trim().parse::<IpAddr>().ok())
        .map(|ip| SocketAddr::new(ip, 0))
        .collect()
}

#[cfg(test)]
mod tests {
    use std::collections::BTreeMap;
    use std::net::{IpAddr, Ipv4Addr};

    use super::*;

    #[tokio::test]
    async fn direct_site_ignores_inherited_proxy_and_keeps_original_host_header() {
        use tokio::io::{AsyncReadExt, AsyncWriteExt};

        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let local_addr = listener.local_addr().unwrap();
        let local_ip = local_addr.ip();
        let server = tokio::spawn(async move {
            let (mut socket, _) = listener.accept().await.unwrap();
            let mut request = [0; 1024];
            let read = socket.read(&mut request).await.unwrap();
            let request = String::from_utf8_lossy(&request[..read]).to_ascii_lowercase();
            assert!(request.starts_with("get /probe http/1.1"));
            assert!(request.contains("host: direct.example.test"));
            socket
                .write_all(b"HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok")
                .await
                .unwrap();
        });

        let credentials = ExternalSiteCredentials {
            proxy_url: "http://127.0.0.1:1".into(),
            network_policy: Some(SourceNetworkPolicy {
                source_id: "direct-site".into(),
                mode: DirectTransportMode::RustRhttpDirect,
                enable_doh: false,
                enable_sni_bypass: true,
                host_overrides: BTreeMap::from([(
                    "direct.example.test".into(),
                    vec![local_ip.to_string()],
                )]),
                ..SourceNetworkPolicy::default_booru("direct-site")
            }),
            ..Default::default()
        };
        let client = build_site_http_client(&credentials, 3).unwrap();
        let response = client
            .get(format!("http://direct.example.test:{}/probe", local_addr.port()))
            .send()
            .await
            .unwrap();
        assert_eq!(response.status(), reqwest::StatusCode::OK);
        assert_eq!(response.text().await.unwrap(), "ok");
        server.await.unwrap();
    }

    #[tokio::test]
    async fn custom_proxy_is_used_only_when_the_site_selects_it() {
        use tokio::io::{AsyncReadExt, AsyncWriteExt};

        let proxy = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let proxy_addr = proxy.local_addr().unwrap();
        let server = tokio::spawn(async move {
            let (mut socket, _) = proxy.accept().await.unwrap();
            let mut request = [0; 1024];
            let read = socket.read(&mut request).await.unwrap();
            let request = String::from_utf8_lossy(&request[..read]).to_ascii_lowercase();
            assert!(request.starts_with("get http://upstream.example.test/proxy-check"));
            socket
                .write_all(b"HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok")
                .await
                .unwrap();
        });

        let credentials = ExternalSiteCredentials {
            network_policy: Some(SourceNetworkPolicy {
                source_id: "proxied-site".into(),
                mode: DirectTransportMode::CustomProxy,
                proxy_url: Some(format!("http://{proxy_addr}")),
                host_overrides: BTreeMap::new(),
                enable_doh: false,
                enable_sni_bypass: false,
                ..SourceNetworkPolicy::default_booru("proxied-site")
            }),
            ..Default::default()
        };
        let client = build_site_http_client(&credentials, 3).unwrap();
        let response = client
            .get("http://upstream.example.test/proxy-check")
            .send()
            .await
            .unwrap();
        assert_eq!(response.status(), reqwest::StatusCode::OK);
        assert_eq!(response.text().await.unwrap(), "ok");
        server.await.unwrap();
    }

    #[test]
    fn doh_json_parser_keeps_ip_answers_and_discards_non_ip_records() {
        let body = serde_json::json!({
            "Answer": [
                {"data": "192.0.2.5"},
                {"data": "2001:db8::5"},
                {"data": "not-an-ip"}
            ]
        });
        let ips: Vec<IpAddr> = body["Answer"]
            .as_array()
            .unwrap()
            .iter()
            .filter_map(|answer| answer["data"].as_str()?.parse().ok())
            .collect();
        assert_eq!(
            ips,
            vec![
                IpAddr::V4(Ipv4Addr::new(192, 0, 2, 5)),
                "2001:db8::5".parse().unwrap()
            ]
        );
    }
}
