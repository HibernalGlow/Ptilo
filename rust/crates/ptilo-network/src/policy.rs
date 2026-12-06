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

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SourceNetworkPolicy {
    pub source_id: String,
    pub mode: DirectTransportMode,
    pub enable_doh: bool,
    pub enable_ech: bool,
    pub enable_sni_bypass: bool,
    pub doh_endpoint: String,
    pub proxy_url: Option<String>,
    pub connect_timeout_ms: u64,
    pub read_timeout_ms: u64,
}

impl SourceNetworkPolicy {
    pub fn default_pixiv() -> Self {
        Self {
            source_id: "pixiv".into(),
            mode: DirectTransportMode::RustRhttpDirect,
            enable_doh: true,
            enable_ech: true,
            enable_sni_bypass: true,
            doh_endpoint: "https://cloudflare-dns.com/dns-query".into(),
            proxy_url: None,
            connect_timeout_ms: 10_000,
            read_timeout_ms: 20_000,
        }
    }

    pub fn default_booru(source_id: impl Into<String>) -> Self {
        Self {
            source_id: source_id.into(),
            mode: DirectTransportMode::SystemProxy,
            enable_doh: true,
            enable_ech: false,
            enable_sni_bypass: false,
            doh_endpoint: "https://cloudflare-dns.com/dns-query".into(),
            proxy_url: None,
            connect_timeout_ms: 10_000,
            read_timeout_ms: 20_000,
        }
    }
}
