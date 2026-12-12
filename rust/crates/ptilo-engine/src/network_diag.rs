use std::net::Ipv4Addr;
use std::time::Instant;

use ptilo_contracts::PtiloError;
use reqwest::Client;
use serde_json::{Value, json};
use url::Url;

use crate::direct_config::{
    APP_API_HOST, DesktopProxyType, EffectiveNetworkConfig, OAUTH_HOST, PixivNetworkTarget,
    is_official_image_host, rewrite_app_api_base, rewrite_image_url,
};
use crate::direct_dns::DirectDnsService;
use crate::direct_tls::{
    DEFAULT_PIXIV_UA, PIXIV_REFERER, PixivDirectTransport, extract_ech_rejection,
};

pub const DEFAULT_DOH_ENDPOINT: &str = "https://223.5.5.5/resolve";

/// Runs full Pixiv connectivity, throughput, ECH, and DoH diagnostics in pure Rust (`rustls + reqwest`).
pub async fn run_pixiv_diagnostics(
    transport: &PixivDirectTransport,
    base_cfg: &EffectiveNetworkConfig,
    params: &Value,
) -> Result<Value, PtiloError> {
    let bypass_proxy = params.get("bypassProxy").and_then(Value::as_bool) == Some(true)
        || params.get("noProxy").and_then(Value::as_bool) == Some(true);
    let mut cfg = if bypass_proxy {
        base_cfg.bypass_proxy_for_diagnostics()
    } else {
        base_cfg.clone()
    };

    if !bypass_proxy
        && let Some(proxy_url) = params
            .get("proxyUrl")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| validate_proxy_url(s))
    {
        let lower = proxy_url.to_ascii_lowercase();
        cfg.desktop_proxy_type = if lower.starts_with("socks") {
            DesktopProxyType::Socks5
        } else {
            DesktopProxyType::Http
        };
        cfg.desktop_proxy_host = proxy_url.to_string();
        cfg.desktop_proxy_port = 1;
    }
    if let Some(ep) = params
        .get("dohEndpoint")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        cfg.doh_endpoint = Some(ep.to_string());
    }
    if let Some(iface) = params
        .get("bindInterface")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        cfg.bind_interface = Some(iface.to_string());
    }

    let skip_image = params.get("skipImage").and_then(Value::as_bool) == Some(true);
    let image_host_label = params
        .get("imageHostDisplayName")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("官方原生 (i.pximg.net)");
    let raw_image_url = params
        .get("imageHostUrl")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("https://i.pximg.net/");
    let effective_image_host_url =
        rewrite_image_url(raw_image_url, cfg.image_host_mode, &cfg.custom_image_host);

    let doh_item = probe_doh_and_ech(transport, &cfg).await;
    let (app_item, sample_url) = probe_app_api(transport, &cfg).await;
    let oauth_item = probe_oauth(transport, &cfg).await;
    let web_item = probe_web_api(transport, &cfg).await;

    let mut items = vec![doh_item, app_item, oauth_item, web_item];
    if !skip_image {
        let image_item = probe_image_host(
            transport,
            &cfg,
            &format!("Image Host ({image_host_label})"),
            &effective_image_host_url,
        )
        .await;
        let throughput_target = sample_url.as_deref().unwrap_or(
            "https://i.pximg.net/img-master/img/2023/01/01/00/00/00/104122245_p0_master1200.jpg",
        );
        let throughput_item =
            probe_throughput(transport, &cfg, "Sample Throughput", throughput_target).await;
        items.push(image_item);
        items.push(throughput_item);
    }

    let all_success = items
        .iter()
        .all(|item| item.get("success").and_then(Value::as_bool) == Some(true));
    Ok(json!({
        "allSuccess": all_success,
        "engine": "rust-direct-ech",
        "effectiveConfig": {
            "directConnect": cfg.direct_connect,
            "useSecureDns": cfg.use_secure_dns,
            "imageHostMode": cfg.image_host_mode.as_code(),
            "proxyType": cfg.desktop_proxy_type.as_code(),
            "bindInterface": cfg.bind_interface,
        },
        "items": items,
    }))
}

async fn probe_doh_and_ech(
    transport: &PixivDirectTransport,
    cfg: &EffectiveNetworkConfig,
) -> Value {
    let start = Instant::now();
    let doh = transport
        .dns()
        .resolve_doh_diagnostic(
            APP_API_HOST,
            cfg.doh_endpoint.as_deref(),
            cfg.direct_connect,
            cfg.bind_interface.as_deref(),
        )
        .await;
    let ech_res = transport.dns().get_ech_config(cfg).await;
    let ms = start.elapsed().as_millis() as u64;
    match ech_res {
        Ok((bytes, _)) if doh.ok => json!({
            "name": "DoH + ECH Bootstrap",
            "targetUrl": doh.endpoint_used,
            "success": true,
            "latencyMs": ms,
            "httpStatus": 200,
            "resolvedIps": doh.ips,
            "message": format!(
                "{} · ECH 公钥已就绪 ({}B, {ms}ms)",
                doh.ips.join(", "),
                bytes.len()
            ),
        }),
        Ok((bytes, _)) => json!({
            "name": "DoH + ECH Bootstrap",
            "targetUrl": doh.endpoint_used,
            "success": false,
            "latencyMs": ms,
            "httpStatus": Value::Null,
            "resolvedIps": doh.ips,
            "message": format!("{} (ECH={}B)", doh.message, bytes.len()),
        }),
        Err(err) => json!({
            "name": "DoH + ECH Bootstrap",
            "targetUrl": doh.endpoint_used,
            "success": false,
            "latencyMs": ms,
            "httpStatus": Value::Null,
            "resolvedIps": doh.ips,
            "message": format!("{} | {err}", doh.message),
        }),
    }
}

async fn send_with_ech_retry<F, Fut>(
    transport: &PixivDirectTransport,
    target: PixivNetworkTarget,
    cfg: &EffectiveNetworkConfig,
    make_req: F,
) -> Result<(reqwest::Response, String), String>
where
    F: Fn(Client) -> Fut,
    Fut: std::future::Future<Output = Result<reqwest::Response, reqwest::Error>>,
{
    let (client, label, _) = transport
        .client_for(target, cfg, false)
        .await
        .map_err(|e| e.to_string())?;
    match make_req(client).await {
        Ok(resp) => Ok((resp, label)),
        Err(err) if extract_ech_rejection(&err).is_some() => {
            transport
                .handle_ech_rejection(extract_ech_rejection(&err).flatten())
                .await;
            let (client2, label2, _) = transport
                .client_for(target, cfg, false)
                .await
                .map_err(|e| e.to_string())?;
            let resp = make_req(client2).await.map_err(|e| e.to_string())?;
            Ok((resp, label2))
        }
        Err(err) => Err(err.to_string()),
    }
}

async fn probe_app_api(
    transport: &PixivDirectTransport,
    cfg: &EffectiveNetworkConfig,
) -> (Value, Option<String>) {
    let base = rewrite_app_api_base(APP_API_HOST, &cfg.app_api_proxy)
        .unwrap_or_else(|| format!("https://{APP_API_HOST}"));
    let url = format!("{base}/v1/walkthrough/illusts");
    let start = Instant::now();
    match send_with_ech_retry(transport, PixivNetworkTarget::AppApi, cfg, |c| {
        let u = url.clone();
        async move {
            c.get(&u)
                .header("User-Agent", DEFAULT_PIXIV_UA)
                .header("Referer", PIXIV_REFERER)
                .send()
                .await
        }
    })
    .await
    {
        Ok((resp, label)) => {
            let status = resp.status().as_u16();
            let body = resp.text().await.unwrap_or_default();
            let ms = start.elapsed().as_millis() as u64;
            let sample = extract_sample_medium_url(&body);
            let parsed_ok = serde_json::from_str::<Value>(&body)
                .ok()
                .and_then(|v| {
                    v.get("illusts")
                        .and_then(Value::as_array)
                        .map(|a| !a.is_empty())
                })
                .unwrap_or(false);
            let ok = (200..=299).contains(&status) && parsed_ok;
            let item = json!({
                "name": "App API",
                "targetUrl": url,
                "success": ok,
                "latencyMs": ms,
                "httpStatus": status,
                "transport": label,
                "message": format!("HTTP {status} · {label} ({ms}ms)"),
            });
            (item, sample)
        }
        Err(e) => {
            let ms = start.elapsed().as_millis() as u64;
            let item = json!({
                "name": "App API",
                "targetUrl": url,
                "success": false,
                "latencyMs": ms,
                "httpStatus": Value::Null,
                "message": format!("RequestError: {e}"),
            });
            (item, None)
        }
    }
}

async fn probe_oauth(transport: &PixivDirectTransport, cfg: &EffectiveNetworkConfig) -> Value {
    let base = rewrite_app_api_base(OAUTH_HOST, &cfg.app_api_proxy)
        .unwrap_or_else(|| format!("https://{OAUTH_HOST}"));
    let url = format!("{base}/auth/token");
    let start = Instant::now();
    match send_with_ech_retry(transport, PixivNetworkTarget::OAuth, cfg, |c| {
        let u = url.clone();
        async move {
            c.post(&u)
                .header("User-Agent", DEFAULT_PIXIV_UA)
                .header("Referer", PIXIV_REFERER)
                .form(&[("grant_type", "ptilo_transport_smoke_test")])
                .send()
                .await
        }
    })
    .await
    {
        Ok((resp, label)) => {
            let status = resp.status().as_u16();
            let body = resp.text().await.unwrap_or_default();
            let ms = start.elapsed().as_millis() as u64;
            let has_oauth_error = serde_json::from_str::<Value>(&body)
                .ok()
                .is_some_and(|v| v.get("error").is_some() || v.get("errors").is_some());
            let ok = matches!(status, 400 | 401) && has_oauth_error;
            json!({
                "name": "OAuth",
                "targetUrl": url,
                "success": ok,
                "latencyMs": ms,
                "httpStatus": status,
                "transport": label,
                "message": format!("HTTP {status} · {label} ({ms}ms)"),
            })
        }
        Err(e) => json!({
            "name": "OAuth",
            "targetUrl": url,
            "success": false,
            "latencyMs": start.elapsed().as_millis() as u64,
            "httpStatus": Value::Null,
            "message": format!("RequestError: {e}"),
        }),
    }
}

async fn probe_web_api(transport: &PixivDirectTransport, cfg: &EffectiveNetworkConfig) -> Value {
    let url = "https://www.pixiv.net/ajax/illust/118193780?lang=zh";
    let start = Instant::now();
    match send_with_ech_retry(transport, PixivNetworkTarget::Web, cfg, |c| async move {
        c.get(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)",
            )
            .header("Referer", "https://www.pixiv.net/")
            .send()
            .await
    })
    .await
    {
        Ok((resp, label)) => {
            let status = resp.status().as_u16();
            let ms = start.elapsed().as_millis() as u64;
            let ok = (200..=404).contains(&status);
            json!({
                "name": "Web API",
                "targetUrl": url,
                "success": ok,
                "latencyMs": ms,
                "httpStatus": status,
                "transport": label,
                "message": format!("HTTP {status} · {label} ({ms}ms)"),
            })
        }
        Err(e) => json!({
            "name": "Web API",
            "targetUrl": url,
            "success": false,
            "latencyMs": start.elapsed().as_millis() as u64,
            "httpStatus": Value::Null,
            "message": format!("RequestError: {e}"),
        }),
    }
}

async fn probe_image_host(
    transport: &PixivDirectTransport,
    cfg: &EffectiveNetworkConfig,
    name: &str,
    url: &str,
) -> Value {
    let host = Url::parse(url)
        .ok()
        .and_then(|u| u.host_str().map(str::to_ascii_lowercase))
        .unwrap_or_default();
    let target = if is_official_image_host(&host) {
        PixivNetworkTarget::Image
    } else {
        PixivNetworkTarget::Web
    };
    let start = Instant::now();
    match transport.client_for(target, cfg, false).await {
        Ok((client, label, _)) => {
            match client
                .head(url)
                .header("User-Agent", DEFAULT_PIXIV_UA)
                .header("Referer", PIXIV_REFERER)
                .send()
                .await
            {
                Ok(resp) => {
                    let status = resp.status().as_u16();
                    let ms = start.elapsed().as_millis() as u64;
                    let ok = (200..=404).contains(&status);
                    json!({
                        "name": name,
                        "targetUrl": url,
                        "success": ok,
                        "latencyMs": ms,
                        "httpStatus": status,
                        "transport": label,
                        "message": format!("HTTP {status} · {label} ({ms}ms)"),
                    })
                }
                Err(e) => json!({
                    "name": name,
                    "targetUrl": url,
                    "success": false,
                    "latencyMs": start.elapsed().as_millis() as u64,
                    "httpStatus": Value::Null,
                    "message": format!("RequestError: {e}"),
                }),
            }
        }
        Err(e) => json!({
            "name": name,
            "targetUrl": url,
            "success": false,
            "latencyMs": start.elapsed().as_millis() as u64,
            "httpStatus": Value::Null,
            "message": format!("ClientError: {e}"),
        }),
    }
}

async fn probe_throughput(
    transport: &PixivDirectTransport,
    cfg: &EffectiveNetworkConfig,
    name: &str,
    url: &str,
) -> Value {
    let start = Instant::now();
    match transport.fetch_image_bytes(url, cfg).await {
        Ok((bytes, label)) => {
            let ms = (start.elapsed().as_millis() as u64).max(1);
            let len = bytes.len();
            let speed = format_speed_text(len, ms);
            json!({
                "name": name,
                "targetUrl": url,
                "success": len > 0,
                "latencyMs": ms,
                "httpStatus": 200,
                "transport": label,
                "message": format!("HTTP 200 · {}KB · {speed} · {label} ({ms}ms)", len / 1024),
            })
        }
        Err(e) => json!({
            "name": name,
            "targetUrl": url,
            "success": false,
            "latencyMs": start.elapsed().as_millis() as u64,
            "httpStatus": Value::Null,
            "message": format!("RequestError: {e}"),
        }),
    }
}

pub fn extract_sample_medium_url(body: &str) -> Option<String> {
    let key = "\"medium\"";
    let mut rest = body;
    while let Some(pos) = rest.find(key) {
        let after_key = &rest[pos + key.len()..];
        let trimmed = after_key.trim_start();
        if let Some(after_colon) = trimmed.strip_prefix(':') {
            let after_ws = after_colon.trim_start();
            if let Some(after_quote) = after_ws.strip_prefix('"')
                && let Some(end_quote) = after_quote.find('"')
            {
                let candidate = after_quote[..end_quote].replace("\\/", "/");
                if candidate.starts_with("https:") {
                    return Some(candidate);
                }
            }
        }
        rest = after_key;
    }
    None
}

pub fn format_speed_text(bytes: usize, elapsed_ms: u64) -> String {
    let ms = elapsed_ms.max(1) as f64;
    let kb_per_sec = (bytes as f64 / 1024.0) / (ms / 1000.0);
    if kb_per_sec >= 1024.0 {
        format!("{:.2} MB/s", kb_per_sec / 1024.0)
    } else {
        format!("{kb_per_sec:.1} KB/s")
    }
}

/// Resolves IPv4 A records via DNS-over-HTTPS (`application/dns-json`) natively in Rust.
pub async fn doh_resolve(
    dns: &DirectDnsService,
    host: &str,
    endpoint: Option<&str>,
    direct_alias: bool,
    bind_interface: Option<&str>,
) -> Result<Value, PtiloError> {
    let clean_host = host.trim();
    if clean_host.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "host is empty".into(),
        });
    }
    let res = dns
        .resolve_doh_diagnostic(clean_host, endpoint, direct_alias, bind_interface)
        .await;
    Ok(json!({
        "host": res.host,
        "queryHost": res.query_host,
        "endpointUsed": res.endpoint_used,
        "ok": res.ok,
        "resolvedIps": res.ips,
        "latencyMs": res.latency_ms,
        "message": res.message,
    }))
}

pub fn extract_sorted_ipv4_answers(body: &Value) -> Vec<String> {
    let mut records: Vec<(u64, String)> = body
        .get("Answer")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let ip = item.get("data")?.as_str()?.trim();
                    if ip.parse::<Ipv4Addr>().is_err() {
                        return None;
                    }
                    let ttl = item
                        .get("TTL")
                        .or_else(|| item.get("ttl"))
                        .and_then(Value::as_u64)
                        .unwrap_or(0);
                    Some((ttl, ip.to_string()))
                })
                .collect()
        })
        .unwrap_or_default();
    records.sort_by(|a, b| b.0.cmp(&a.0));
    let mut seen = std::collections::HashSet::new();
    records
        .into_iter()
        .map(|(_, ip)| ip)
        .filter(|ip| seen.insert(ip.clone()))
        .collect()
}

pub fn validate_proxy_url(raw: &str) -> bool {
    if raw.chars().any(char::is_whitespace) {
        return false;
    }
    let Ok(url) = Url::parse(raw) else {
        return false;
    };
    matches!(url.scheme(), "http" | "https" | "socks5" | "socks5h")
        && url.host_str().is_some_and(|h| !h.is_empty())
        && url.port().is_some_and(|p| p > 0)
        && url.query().is_none()
        && url.fragment().is_none()
}
