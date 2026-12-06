use std::net::Ipv4Addr;
use std::time::{Duration, Instant};

use ptilo_contracts::PtiloError;
use reqwest::Client;
use serde_json::{Value, json};
use url::Url;

pub const DEFAULT_DOH_ENDPOINT: &str = "https://223.5.5.5/resolve";
const DEFAULT_DIAG_UA: &str = "PixivAndroidApp/5.0.234 (Android 11; Pixel 5)";

/// Runs full Pixiv connectivity, throughput, and DoH diagnostics in Rust (`reqwest + rustls`).
pub async fn run_pixiv_diagnostics(params: &Value) -> Result<Value, PtiloError> {
    let mut builder = Client::builder().timeout(Duration::from_secs(8));
    if params.get("noProxy").and_then(Value::as_bool) == Some(true) {
        builder = builder.no_proxy();
    } else if let Some(proxy_url) = params
        .get("proxyUrl")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| s.starts_with("http://") || s.starts_with("https://"))
        && let Ok(proxy) = reqwest::Proxy::all(proxy_url)
    {
        builder = builder.proxy(proxy);
    }
    let client = builder.build().map_err(|e| PtiloError::Internal {
        message: format!("failed to build diagnostics client: {e}"),
    })?;

    let image_host_label = params
        .get("imageHostDisplayName")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("官方原生 (i.pximg.net)");
    let image_host_url = params
        .get("imageHostUrl")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("https://i.pximg.net/");
    let doh_endpoint = params
        .get("dohEndpoint")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty());

    let (app_item, sample_url) = probe_app_api(&client).await;
    let oauth_item = probe_head(&client, "OAuth", "https://oauth.secure.pixiv.net/", None).await;
    let web_item = probe_head(&client, "Web API", "https://www.pixiv.net/", None).await;
    let image_item = probe_head(
        &client,
        &format!("Image Host ({image_host_label})"),
        image_host_url,
        Some("https://www.pixiv.net/"),
    )
    .await;
    let throughput_target = sample_url
        .as_deref()
        .unwrap_or("https://www.pixiv.net/favicon.ico");
    let throughput_item = probe_throughput(
        &client,
        "Sample Throughput",
        throughput_target,
        sample_url.as_ref().map(|_| "https://www.pixiv.net/"),
    )
    .await;

    let doh_val = doh_resolve("app-api.pixiv.net", doh_endpoint).await?;
    let doh_item = json!({
        "name": "DoH (app-api.pixiv.net)",
        "targetUrl": doh_endpoint.unwrap_or(DEFAULT_DOH_ENDPOINT),
        "success": doh_val.get("ok").and_then(Value::as_bool).unwrap_or(false),
        "latencyMs": doh_val.get("latencyMs").and_then(Value::as_u64).unwrap_or(0),
        "httpStatus": Value::Null,
        "message": doh_val.get("message").and_then(Value::as_str).unwrap_or(""),
    });

    let items = vec![
        app_item,
        oauth_item,
        web_item,
        image_item,
        throughput_item,
        doh_item,
    ];
    let all_success = items
        .iter()
        .all(|item| item.get("success").and_then(Value::as_bool) == Some(true));
    Ok(json!({
        "allSuccess": all_success,
        "items": items,
    }))
}

async fn probe_app_api(client: &Client) -> (Value, Option<String>) {
    let url = "https://app-api.pixiv.net/v1/walkthrough/illusts";
    let start = Instant::now();
    match client
        .get(url)
        .header("User-Agent", DEFAULT_DIAG_UA)
        .send()
        .await
    {
        Ok(resp) => {
            let status = resp.status().as_u16();
            let body = resp.text().await.unwrap_or_default();
            let ms = start.elapsed().as_millis() as u64;
            let sample = extract_sample_medium_url(&body);
            let ok = (200..=404).contains(&status);
            let item = json!({
                "name": "App API",
                "targetUrl": url,
                "success": ok,
                "latencyMs": ms,
                "httpStatus": status,
                "message": format!("HTTP {status} · rustls ({ms}ms)"),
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

async fn probe_head(client: &Client, name: &str, url: &str, referer: Option<&str>) -> Value {
    let start = Instant::now();
    let mut req = client.head(url).header("User-Agent", DEFAULT_DIAG_UA);
    if let Some(r) = referer {
        req = req.header("Referer", r);
    }
    match req.send().await {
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
                "message": format!("HTTP {status} · rustls ({ms}ms)"),
            })
        }
        Err(e) => {
            let ms = start.elapsed().as_millis() as u64;
            json!({
                "name": name,
                "targetUrl": url,
                "success": false,
                "latencyMs": ms,
                "httpStatus": Value::Null,
                "message": format!("RequestError: {e}"),
            })
        }
    }
}

async fn probe_throughput(client: &Client, name: &str, url: &str, referer: Option<&str>) -> Value {
    let start = Instant::now();
    let mut req = client.get(url).header("User-Agent", DEFAULT_DIAG_UA);
    if let Some(r) = referer {
        req = req.header("Referer", r);
    }
    match req.send().await {
        Ok(resp) => {
            let status = resp.status().as_u16();
            let is_success = resp.status().is_success();
            let bytes = resp.bytes().await.map(|b| b.len()).unwrap_or(0);
            let ms = (start.elapsed().as_millis() as u64).max(1);
            let ok = is_success && bytes > 0;
            let speed = format_speed_text(bytes, ms);
            json!({
                "name": name,
                "targetUrl": url,
                "success": ok,
                "latencyMs": ms,
                "httpStatus": status,
                "message": format!("HTTP {status} · {}KB · {speed} ({ms}ms)", bytes / 1024),
            })
        }
        Err(e) => {
            let ms = start.elapsed().as_millis() as u64;
            json!({
                "name": name,
                "targetUrl": url,
                "success": false,
                "latencyMs": ms,
                "httpStatus": Value::Null,
                "message": format!("RequestError: {e}"),
            })
        }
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

/// Resolves IPv4 A records via DNS-over-HTTPS (`application/dns-json`) natively in Rust,
/// returning records sorted by descending TTL (aligned with `PixezDohClient`).
pub async fn doh_resolve(
    host: &str,
    endpoint: Option<&str>,
) -> Result<Value, PtiloError> {
    let clean_host = host.trim();
    if clean_host.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "host is empty".into(),
        });
    }
    let base = endpoint
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(DEFAULT_DOH_ENDPOINT);
    let sep = if base.contains('?') { '&' } else { '?' };
    let url = format!("{base}{sep}name={clean_host}&type=A");

    let start = Instant::now();
    let client = Client::builder()
        .timeout(Duration::from_secs(6))
        .build()
        .map_err(|e| PtiloError::Internal {
            message: format!("failed to build DoH client: {e}"),
        })?;

    let resp = match client
        .get(&url)
        .header("Accept", "application/dns-json")
        .send()
        .await
    {
        Ok(r) => r,
        Err(e) => {
            return Ok(json!({
                "host": clean_host,
                "ok": false,
                "resolvedIps": [],
                "latencyMs": start.elapsed().as_millis() as u64,
                "message": format!("DoH 查询失败: {e}"),
            }));
        }
    };

    let status = resp.status();
    let latency = start.elapsed().as_millis() as u64;
    if !status.is_success() {
        return Ok(json!({
            "host": clean_host,
            "ok": false,
            "resolvedIps": [],
            "latencyMs": latency,
            "message": format!("DoH HTTP {}", status.as_u16()),
        }));
    }

    let body: Value = resp.json().await.unwrap_or_else(|_| json!({}));
    let ips = extract_sorted_ipv4_answers(&body);
    let ok = !ips.is_empty();
    let message = if ok {
        format!("DoH 解析成功 ({latency}ms): {}", ips.join(", "))
    } else {
        "DoH 返回无有效 IPv4 记录".to_string()
    };
    Ok(json!({
        "host": clean_host,
        "ok": ok,
        "resolvedIps": ips,
        "latencyMs": latency,
        "message": message,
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
