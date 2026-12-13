//! Verify-before-use for DoH-discovered Pixiv image origins (after ref/parfait `NET-21`).
//!
//! Built-in `FALLBACK_IMAGE_IPS` are trusted. Any other DoH answer must serve a No-SNI
//! `GET https://i.pximg.net/` (status < 500, not 421) before it is used. Results are cached:
//! success for 24 h, failure for 10 min.

use std::collections::HashMap;
use std::net::{IpAddr, SocketAddr};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::{Duration, Instant};

use crate::direct_config::{EffectiveNetworkConfig, IMAGE_HOST};
use crate::direct_dns::FALLBACK_IMAGE_IPS;
use crate::direct_tls_config::build_no_sni_tls_config_http1;

const OK_TTL: Duration = Duration::from_secs(24 * 3600);
const FAIL_TTL: Duration = Duration::from_secs(600);
const PROBE_TIMEOUT: Duration = Duration::from_secs(6);

fn verdicts() -> &'static Mutex<HashMap<IpAddr, (bool, Instant)>> {
    static CACHE: OnceLock<Mutex<HashMap<IpAddr, (bool, Instant)>>> = OnceLock::new();
    CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn builtin_origins() -> Vec<IpAddr> {
    FALLBACK_IMAGE_IPS
        .iter()
        .filter_map(|s| s.parse().ok())
        .collect()
}

fn cached_verdict(ip: IpAddr) -> Option<bool> {
    let map = verdicts().lock().ok()?;
    let (ok, at) = *map.get(&ip)?;
    let ttl = if ok { OK_TTL } else { FAIL_TTL };
    (at.elapsed() < ttl).then_some(ok)
}

fn store_verdict(ip: IpAddr, ok: bool) {
    if let Ok(mut map) = verdicts().lock() {
        map.insert(ip, (ok, Instant::now()));
    }
}

/// Returns true when a status from a No-SNI probe proves the IP serves the image host.
pub fn probe_status_is_usable(status: u16) -> bool {
    status < 500 && status != 421
}

async fn probe_origin(ip: IpAddr, cfg: &EffectiveNetworkConfig) -> bool {
    let mut builder = reqwest::Client::builder()
        .http1_only()
        .connect_timeout(PROBE_TIMEOUT)
        .timeout(PROBE_TIMEOUT)
        .tls_backend_preconfigured(build_no_sni_tls_config_http1(false))
        .resolve(IMAGE_HOST, SocketAddr::new(ip, 443));
    if cfg.bypass_system_proxy {
        builder = crate::direct_config::interface::bind(
            builder.no_proxy(),
            cfg.bind_interface.as_deref(),
        );
    }
    let Ok(client) = builder.build() else {
        return false;
    };
    match client
        .get(format!("https://{IMAGE_HOST}/"))
        .header("Referer", "https://app-api.pixiv.net/")
        .send()
        .await
    {
        Ok(resp) => probe_status_is_usable(resp.status().as_u16()),
        Err(_) => false,
    }
}

/// Keeps built-in and probe-proven origins (order preserved). Falls back to the built-in
/// chain when nothing survives. Custom `bypass_sni_hosts` entries are passed through as-is.
pub async fn keep_verified_origins(ips: Vec<IpAddr>, cfg: &EffectiveNetworkConfig) -> Vec<IpAddr> {
    if cfg
        .bypass_sni_hosts
        .get(IMAGE_HOST)
        .is_some_and(|c| !c.is_empty())
    {
        return ips;
    }
    let builtin = builtin_origins();
    let pending: Vec<IpAddr> = ips
        .iter()
        .copied()
        .filter(|ip| !builtin.contains(ip) && cached_verdict(*ip).is_none())
        .collect();
    let cfg = Arc::new(cfg.clone());
    let mut probes = tokio::task::JoinSet::new();
    for ip in pending {
        let cfg = Arc::clone(&cfg);
        probes.spawn(async move { (ip, probe_origin(ip, &cfg).await) });
    }
    while let Some(joined) = probes.join_next().await {
        if let Ok((ip, ok)) = joined {
            store_verdict(ip, ok);
        }
    }
    let kept: Vec<IpAddr> = ips
        .into_iter()
        .filter(|ip| builtin.contains(ip) || cached_verdict(*ip) == Some(true))
        .collect();
    if kept.is_empty() { builtin } else { kept }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn probe_status_rules() {
        assert!(probe_status_is_usable(200));
        assert!(probe_status_is_usable(403));
        assert!(!probe_status_is_usable(421));
        assert!(!probe_status_is_usable(502));
    }

    #[test]
    fn failed_verdict_is_cached_and_excluded() {
        let ip: IpAddr = "203.0.113.9".parse().unwrap();
        store_verdict(ip, false);
        assert_eq!(cached_verdict(ip), Some(false));
    }
}
