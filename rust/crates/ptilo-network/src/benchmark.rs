use std::collections::HashSet;

use serde::{Deserialize, Serialize};

use crate::{DirectTransportMode, SourceNetworkPolicy};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SiteNetworkBenchmarkResult {
    pub policy: SourceNetworkPolicy,
    pub latency_ms: Option<u64>,
    pub status_code: Option<u16>,
    pub error: Option<String>,
}

impl SiteNetworkBenchmarkResult {
    pub fn is_reachable(&self) -> bool {
        self.latency_ms.is_some() && self.status_code.is_some()
    }
}

/// Creates a small matrix of transport, DNS, and SNI options for one site.
/// A custom proxy is tested only when the site's saved profile contains one.
pub fn network_benchmark_candidates(profile: &SourceNetworkPolicy) -> Vec<SourceNetworkPolicy> {
    let mut modes = vec![
        DirectTransportMode::RustRhttpDirect,
        DirectTransportMode::SystemProxy,
    ];
    if profile
        .proxy_url
        .as_deref()
        .is_some_and(|proxy| !proxy.trim().is_empty())
    {
        modes.push(DirectTransportMode::CustomProxy);
    }

    let mut seen = HashSet::new();
    let mut candidates = Vec::new();
    for mode in modes {
        for enable_doh in [false, true] {
            for enable_sni_bypass in [false, true] {
                let candidate = SourceNetworkPolicy {
                    mode,
                    enable_doh,
                    enable_sni_bypass,
                    ..profile.clone()
                }
                .normalized();
                let fingerprint = serde_json::to_string(&candidate).unwrap_or_default();
                if seen.insert(fingerprint) {
                    candidates.push(candidate);
                }
            }
        }
    }
    candidates
}

/// Pick the lowest-latency reachable result, with a bounded direct preference.
/// Direct wins when it is within max(50 ms, 10%) of the fastest candidate.
pub fn select_best_network_benchmark(results: &[SiteNetworkBenchmarkResult]) -> Option<usize> {
    let fastest = results
        .iter()
        .enumerate()
        .filter(|(_, result)| result.is_reachable())
        .filter_map(|(index, result)| result.latency_ms.map(|latency| (index, latency)))
        .min_by_key(|(_, latency)| *latency)?;
    let tolerance_ms = (fastest.1 / 10).max(50);
    let direct_limit = fastest.1.saturating_add(tolerance_ms);

    results
        .iter()
        .enumerate()
        .filter(|(_, result)| {
            result.is_reachable()
                && result.policy.mode == DirectTransportMode::RustRhttpDirect
                && result
                    .latency_ms
                    .is_some_and(|latency| latency <= direct_limit)
        })
        .min_by_key(|(_, result)| result.latency_ms.unwrap_or(u64::MAX))
        .map(|(index, _)| index)
        .or(Some(fastest.0))
}

#[cfg(test)]
mod tests {
    use std::collections::BTreeMap;

    use super::*;

    fn profile(mode: DirectTransportMode, proxy_url: Option<&str>) -> SourceNetworkPolicy {
        SourceNetworkPolicy {
            source_id: "danbooru".into(),
            mode,
            enable_doh: false,
            enable_ech: false,
            enable_sni_bypass: false,
            doh_endpoint: "https://dns.example.test/query".into(),
            proxy_url: proxy_url.map(ToOwned::to_owned),
            host_overrides: BTreeMap::new(),
            connect_timeout_ms: 10_000,
            read_timeout_ms: 20_000,
        }
    }

    fn result(mode: DirectTransportMode, latency_ms: Option<u64>) -> SiteNetworkBenchmarkResult {
        SiteNetworkBenchmarkResult {
            policy: profile(mode, None),
            latency_ms,
            status_code: latency_ms.map(|_| 403),
            error: latency_ms.is_none().then(|| "connection failed".into()),
        }
    }

    #[test]
    fn candidates_cover_routes_dns_and_sni_and_only_configured_custom_proxy() {
        let candidates = network_benchmark_candidates(&profile(
            DirectTransportMode::SystemProxy,
            Some("socks5h://127.0.0.1:1080"),
        ));
        assert_eq!(candidates.len(), 12);
        assert_eq!(
            candidates
                .iter()
                .filter(|candidate| candidate.mode == DirectTransportMode::CustomProxy)
                .count(),
            4
        );
        assert!(
            candidates
                .iter()
                .all(|candidate| candidate.source_id == "danbooru")
        );
        assert!(
            network_benchmark_candidates(&profile(DirectTransportMode::SystemProxy, None))
                .iter()
                .all(|candidate| candidate.mode != DirectTransportMode::CustomProxy)
        );
    }

    #[test]
    fn selection_prefers_direct_inside_latency_tolerance() {
        let results = [
            result(DirectTransportMode::RustRhttpDirect, Some(140)),
            result(DirectTransportMode::SystemProxy, Some(100)),
        ];
        assert_eq!(select_best_network_benchmark(&results), Some(0));
    }

    #[test]
    fn selection_uses_fastest_route_when_direct_is_outside_tolerance() {
        let results = [
            result(DirectTransportMode::RustRhttpDirect, Some(240)),
            result(DirectTransportMode::SystemProxy, Some(100)),
        ];
        assert_eq!(select_best_network_benchmark(&results), Some(1));
    }

    #[test]
    fn selection_ignores_failed_candidates_and_returns_none_if_all_fail() {
        let results = [
            result(DirectTransportMode::RustRhttpDirect, None),
            result(DirectTransportMode::SystemProxy, Some(90)),
        ];
        assert_eq!(select_best_network_benchmark(&results), Some(1));
        assert_eq!(
            select_best_network_benchmark(&[result(DirectTransportMode::RustRhttpDirect, None)]),
            None
        );
    }

    #[test]
    fn selection_ignores_latency_without_an_http_response() {
        let results = [
            SiteNetworkBenchmarkResult {
                policy: profile(DirectTransportMode::RustRhttpDirect, None),
                latency_ms: Some(1),
                status_code: None,
                error: Some("connection failed".into()),
            },
            result(DirectTransportMode::SystemProxy, Some(100)),
        ];
        assert_eq!(select_best_network_benchmark(&results), Some(1));
    }
}
