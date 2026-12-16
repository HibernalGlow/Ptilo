use std::collections::BTreeMap;
use std::net::IpAddr;

use serde::{Deserialize, Serialize};

/// Cross-platform direct-network transport mode aligned with ADR-0010 (`venire_network_direct`).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum DirectTransportMode {
    #[default]
    RustRhttpDirect,
    SystemProxy,
    CustomProxy,
    LegacyJvmFallback,
}

impl DirectTransportMode {
    pub const fn bypasses_system_proxy(self) -> bool {
        matches!(self, Self::RustRhttpDirect)
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
#[serde(rename_all = "camelCase")]
pub struct SourceNetworkPolicy {
    pub source_id: String,
    pub mode: DirectTransportMode,
    pub enable_doh: bool,
    pub enable_ech: bool,
    pub enable_sni_bypass: bool,
    pub doh_endpoint: String,
    pub proxy_url: Option<String>,
    pub host_overrides: BTreeMap<String, Vec<String>>,
    pub connect_timeout_ms: u64,
    pub read_timeout_ms: u64,
}

impl SourceNetworkPolicy {
    pub fn default_for_source(source_id: &str) -> Self {
        let source_id = normalize_source_id(source_id);
        if source_id == "pixiv" {
            Self::default_pixiv()
        } else {
            Self::default_booru(source_id)
        }
    }

    pub fn default_pixiv() -> Self {
        Self {
            source_id: "pixiv".into(),
            mode: DirectTransportMode::RustRhttpDirect,
            enable_doh: true,
            enable_ech: true,
            enable_sni_bypass: true,
            doh_endpoint: "https://cloudflare-dns.com/dns-query".into(),
            proxy_url: None,
            host_overrides: BTreeMap::new(),
            connect_timeout_ms: 10_000,
            read_timeout_ms: 20_000,
        }
    }

    pub fn default_booru(source_id: impl Into<String>) -> Self {
        Self {
            source_id: source_id.into(),
            mode: DirectTransportMode::SystemProxy,
            // Unconfigured external sites keep their previous resolver behavior.
            enable_doh: false,
            enable_ech: false,
            enable_sni_bypass: false,
            doh_endpoint: "https://cloudflare-dns.com/dns-query".into(),
            proxy_url: None,
            host_overrides: BTreeMap::new(),
            connect_timeout_ms: 10_000,
            read_timeout_ms: 20_000,
        }
    }

    /// Normalizes the source key and accepts only hostnames mapped to valid IP addresses.
    pub fn normalized(mut self) -> Self {
        self.source_id = normalize_source_id(&self.source_id);
        self.doh_endpoint = self.doh_endpoint.trim().to_string();
        self.proxy_url = self
            .proxy_url
            .map(|url| url.trim().to_string())
            .filter(|url| !url.is_empty());
        let mut overrides = BTreeMap::<String, Vec<String>>::new();
        for (host, ips) in self.host_overrides {
            let host = normalize_network_host(&host);
            if host.is_empty() {
                continue;
            }
            let mut normalized_ips = Vec::new();
            for ip in ips {
                let ip = ip.trim();
                if ip.parse::<IpAddr>().is_ok() && !normalized_ips.iter().any(|v| v == ip) {
                    normalized_ips.push(ip.to_string());
                }
            }
            if !normalized_ips.is_empty() {
                overrides.insert(host, normalized_ips);
            }
        }
        self.host_overrides = overrides;
        self.connect_timeout_ms = self.connect_timeout_ms.clamp(1_000, 120_000);
        self.read_timeout_ms = self.read_timeout_ms.clamp(1_000, 300_000);
        self
    }
}

impl Default for SourceNetworkPolicy {
    fn default() -> Self {
        Self::default_booru("")
    }
}

pub fn normalize_source_id(source_id: &str) -> String {
    source_id.trim().to_ascii_lowercase()
}

pub fn normalize_network_host(host: &str) -> String {
    let host = host.trim().trim_end_matches('.').to_ascii_lowercase();
    if host.is_empty()
        || host.chars().any(char::is_whitespace)
        || host.contains(['/', ':', '@', '?', '#'])
    {
        return String::new();
    }
    host
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn defaults_keep_pixiv_specialized_and_other_sites_on_system_proxy() {
        let pixiv = SourceNetworkPolicy::default_for_source(" Pixiv ");
        assert_eq!(pixiv.source_id, "pixiv");
        assert_eq!(pixiv.mode, DirectTransportMode::RustRhttpDirect);
        assert!(pixiv.enable_ech);
        assert!(pixiv.enable_sni_bypass);

        let booru = SourceNetworkPolicy::default_for_source(" Danbooru ");
        assert_eq!(booru.source_id, "danbooru");
        assert_eq!(booru.mode, DirectTransportMode::SystemProxy);
        assert!(!booru.enable_ech);
        assert!(!booru.enable_sni_bypass);
    }

    #[test]
    fn old_policy_json_defaults_new_fields_and_keeps_camel_case_contract() {
        let raw = r#"{
            "sourceId":"Danbooru",
            "mode":"system_proxy",
            "enableDoh":true,
            "enableEch":false,
            "enableSniBypass":false,
            "dohEndpoint":"https://cloudflare-dns.com/dns-query",
            "connectTimeoutMs":10000,
            "readTimeoutMs":20000
        }"#;
        let policy: SourceNetworkPolicy = serde_json::from_str(raw).unwrap();
        assert!(policy.host_overrides.is_empty());
        assert_eq!(policy.clone().normalized().source_id, "danbooru");
        let serialized = serde_json::to_value(policy).unwrap();
        assert!(serialized.get("hostOverrides").is_some());
        assert!(serialized.get("host_overrides").is_none());
    }

    #[test]
    fn normalized_policy_filters_invalid_host_ip_values_and_clamps_timeouts() {
        let policy = SourceNetworkPolicy {
            source_id: " Danbooru ".into(),
            host_overrides: BTreeMap::from([
                (
                    " CDN.Example.COM. ".into(),
                    vec!["192.0.2.10".into(), "invalid".into(), "192.0.2.10".into()],
                ),
                ("bad/host".into(), vec!["192.0.2.1".into()]),
            ]),
            connect_timeout_ms: 20,
            read_timeout_ms: 500_000,
            ..SourceNetworkPolicy::default()
        }
        .normalized();

        assert_eq!(policy.source_id, "danbooru");
        assert_eq!(
            policy.host_overrides,
            BTreeMap::from([("cdn.example.com".into(), vec!["192.0.2.10".into()])])
        );
        assert_eq!(policy.connect_timeout_ms, 1_000);
        assert_eq!(policy.read_timeout_ms, 300_000);
    }
}
