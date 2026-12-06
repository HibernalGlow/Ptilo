use std::net::Ipv4Addr;
use std::time::{Duration, Instant};

use ptilo_contracts::PtiloError;
use reqwest::Client;
use serde_json::{Value, json};
use url::Url;

pub const DEFAULT_DOH_ENDPOINT: &str = "https://223.5.5.5/resolve";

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
