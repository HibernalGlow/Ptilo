use std::collections::HashMap;
use std::net::{IpAddr, Ipv4Addr, SocketAddr};
use std::sync::Arc;
use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{Duration, Instant};

use base64::Engine;
use base64::engine::general_purpose::STANDARD as BASE64_STD;
use ptilo_contracts::PtiloError;
use reqwest::dns::{Addrs, Name, Resolve, Resolving};
use reqwest::redirect::Policy;
use rustls::client::EchConfig;
use rustls::crypto::aws_lc_rs::hpke::ALL_SUPPORTED_SUITES;
use rustls::pki_types::EchConfigListBytes;
use serde_json::Value;
use tokio::sync::RwLock;
use url::Url;

use crate::direct_config::{
    ACCOUNTS_HOST, APP_API_HOST, EffectiveNetworkConfig, IMAGE_HOST, OAUTH_HOST, STATIC_IMAGE_HOST,
    WEB_HOST, is_official_pixiv_host,
};
use crate::direct_tls::build_standard_tls_config;

pub const ALIDNS_PRIMARY_DOH: &str = "https://223.5.5.5/resolve";
pub const DNSPOD_PRIMARY_DOH: &str = "https://1.12.12.12/dns-query";
pub const ALIDNS_BACKUP_DOH: &str = "https://223.6.6.6/resolve";
pub const CLOUDFLARE_DOH_IP_ENDPOINT: &str = "https://1.0.0.1/dns-query";
pub const CLOUDFLARE_DOH_HOST_ENDPOINT: &str = "https://1dot1dot1dot1.cloudflare-dns.com/dns-query";
pub const DNS_SB_DOH: &str = "https://doh.dns.sb/dns-query";
pub const ECH_BOOTSTRAP_HOST: &str = "cloudflare-ech.com";

const DOH_ENDPOINT_COOLDOWN: Duration = Duration::from_secs(30);

pub const FALLBACK_API_IPS: &[&str] = &[
    "104.18.42.239",
    "172.64.145.17",
    "104.18.10.118",
    "104.18.11.118",
];
/// ref/pixez-flutter `PixezNetworkSettings.forHost` ECH static DNS overrides.
pub const PIXEZ_ECH_EDGE_IPS: &[&str] = &["104.18.10.118", "104.18.11.118"];
pub const FALLBACK_WEB_IPS: &[&str] = &[
    "104.18.42.239",
    "172.64.145.17",
    "104.18.10.118",
    "104.18.11.118",
];
/// Multi-source image origin fallback chain, used in order when DoH for the real image host
/// yields nothing. Merged from reference clients (dedup, first source wins the position):
/// 1. ref/pixez-flutter `Hoster._constMap`: .133
/// 2. upstream/pixiv-shaft `HttpDns.FALLBACK_IMAGE_IPS`: .134, .131
/// 3. upstream/pipixiv `Constants.PIXIV_IMAGE_FALLBACK`: .129–.138
/// 4. 2026-12-10 en0 live probe (live_fallback_image_ips_each_pinned): .149, .150
/// Excluded: .151–.160 (No-SNI returns 421), .155 (pixez uses it for SNI API hosts),
/// .157 (shaft WebView only).
pub const FALLBACK_IMAGE_IPS: &[&str] = &[
    "210.140.139.133",
    "210.140.139.134",
    "210.140.139.131",
    "210.140.139.129",
    "210.140.139.130",
    "210.140.139.132",
    "210.140.139.135",
    "210.140.139.136",
    "210.140.139.137",
    "210.140.139.138",
    "210.140.139.149",
    "210.140.139.150",
];

/// Image origins that only answer with a real SNI + verified cert (2026-12-10 curl probe:
/// No-SNI times out, real SNI returns 200). Used only by the `DohRealSni` tier, after
/// `FALLBACK_IMAGE_IPS`. Sources: ref/pansy `pixiv_network.dart`, ref/freepiv `targetIp`.
pub const FALLBACK_IMAGE_REAL_SNI_IPS: &[&str] = &[
    "210.140.92.143",
    "210.140.92.140",
    "210.140.131.199",
    "210.140.170.179",
];

const DNS_CACHE_TTL: Duration = Duration::from_secs(300);

#[derive(Clone)]
struct CachedDnsEntry {
    ips: Vec<IpAddr>,
    expires_at: Instant,
}

#[derive(Debug, Clone)]
pub struct EchBundle {
    pub ech_bytes: Vec<u8>,
    pub front_ips: Vec<IpAddr>,
    pub ttl: Duration,
}

#[derive(Clone)]
struct CachedEchConfig {
    bytes: Vec<u8>,
    front_ips: Vec<IpAddr>,
    expires_at: Instant,
}

#[derive(Debug, Clone)]
pub struct DohDiagResult {
    pub host: String,
    pub query_host: String,
    pub endpoint_used: String,
    pub ips: Vec<String>,
    pub latency_ms: u64,
    pub ok: bool,
    pub message: String,
}

pub fn is_fake_tun_ipv4(ip: Ipv4Addr) -> bool {
    let o = ip.octets();
    o[0] == 198 && (o[1] == 18 || o[1] == 19)
}

pub fn is_usable_direct_ip(ip: IpAddr, filter_fake: bool) -> bool {
    match ip {
        IpAddr::V4(v4) => !(filter_fake && is_fake_tun_ipv4(v4)),
        IpAddr::V6(_) => false,
    }
}

pub fn pixiv_direct_dns_alias(host: &str) -> Option<String> {
    let norm = host.trim().to_ascii_lowercase();
    match norm.as_str() {
        APP_API_HOST | OAUTH_HOST | WEB_HOST | ACCOUNTS_HOST | IMAGE_HOST | STATIC_IMAGE_HOST => {
            Some(format!("{norm}.cdn.cloudflare.net"))
        }
        _ => None,
    }
}

pub fn static_fallback_ips(host: &str) -> Vec<IpAddr> {
    let norm = host.trim().to_ascii_lowercase();
    if matches!(norm.as_str(), IMAGE_HOST | STATIC_IMAGE_HOST) {
        return FALLBACK_IMAGE_IPS
            .iter()
            .chain(FALLBACK_IMAGE_REAL_SNI_IPS.iter())
            .filter_map(|s| s.parse().ok())
            .collect();
    }
    let list = match norm.as_str() {
        WEB_HOST => FALLBACK_WEB_IPS,
        APP_API_HOST | OAUTH_HOST | ACCOUNTS_HOST | "comic.pixiv.net" | "api.fanbox.cc" => {
            FALLBACK_API_IPS
        }
        _ => &[],
    };
    list.iter().filter_map(|s| s.parse().ok()).collect()
}

pub fn parse_https_ech_bundle(body: &[u8]) -> Result<EchBundle, String> {
    let payload: Value =
        serde_json::from_slice(body).map_err(|e| format!("Invalid ECH DNS JSON: {e}"))?;
    let status = payload
        .get("Status")
        .and_then(Value::as_i64)
        .ok_or_else(|| "ECH DNS response missing Status".to_string())?;
    if status != 0 {
        return Err(format!("ECH DNS query returned status {status}"));
    }
    let answers = payload
        .get("Answer")
        .and_then(Value::as_array)
        .ok_or_else(|| "ECH DNS response missing Answer".to_string())?;

    for answer in answers {
        if let Some(rec_type) = answer.get("type").and_then(Value::as_u64)
            && rec_type != 65
        {
            continue;
        }
        let Some(data) = answer.get("data").and_then(Value::as_str) else {
            continue;
        };
        let Some(encoded_ech) = extract_https_rr_param(data, "ech=") else {
            continue;
        };
        let bytes = BASE64_STD
            .decode(encoded_ech)
            .map_err(|e| format!("Invalid ECH base64: {e}"))?;
        if !is_supported_ech_config_list(&bytes) {
            return Err("Invalid or unsupported ECHConfigList wire payload".into());
        }
        let front_ips = extract_ipv4_hints(data);
        let ttl_secs = answer
            .get("TTL")
            .or_else(|| answer.get("ttl"))
            .and_then(Value::as_u64)
            .unwrap_or(120)
            .clamp(60, 3600);
        return Ok(EchBundle {
            ech_bytes: bytes,
            front_ips,
            ttl: Duration::from_secs(ttl_secs),
        });
    }

    Err("ECH DNS response did not contain a type=65 ech parameter".into())
}

pub fn parse_https_ech_response(body: &[u8]) -> Result<(Vec<u8>, Duration), String> {
    let bundle = parse_https_ech_bundle(body)?;
    Ok((bundle.ech_bytes, bundle.ttl))
}

fn extract_https_rr_param<'a>(data: &'a str, prefix: &str) -> Option<&'a str> {
    let val = data
        .split_ascii_whitespace()
        .find_map(|token| token.strip_prefix(prefix))?;
    if let Some(quoted) = val.strip_prefix('"') {
        quoted.strip_suffix('"')
    } else {
        Some(val)
    }
}

fn extract_ipv4_hints(data: &str) -> Vec<IpAddr> {
    let Some(raw) = extract_https_rr_param(data, "ipv4hint=") else {
        return Vec::new();
    };
    let mut ips = Vec::new();
    for part in raw.split(',') {
        if let Ok(ip) = part.trim().parse::<IpAddr>()
            && is_usable_direct_ip(ip, true)
            && !ips.contains(&ip)
        {
            ips.push(ip);
        }
    }
    ips
}

pub fn is_supported_ech_config_list(bytes: &[u8]) -> bool {
    if bytes.len() < 6 {
        return false;
    }
    let total_len = u16::from_be_bytes([bytes[0], bytes[1]]) as usize;
    if total_len != bytes.len() - 2 {
        return false;
    }
    let mut offset = 2usize;
    let mut has_v18 = false;
    while offset < bytes.len() {
        if bytes.len() - offset < 4 {
            return false;
        }
        let version = u16::from_be_bytes([bytes[offset], bytes[offset + 1]]);
        let len = u16::from_be_bytes([bytes[offset + 2], bytes[offset + 3]]) as usize;
        offset += 4;
        if len == 0 || len > bytes.len() - offset {
            return false;
        }
        if version == 0xfe0d {
            has_v18 = true;
        }
        offset += len;
    }
    has_v18
}

pub fn build_doh_bootstrap_client(
    bind_interface: Option<&str>,
) -> Result<reqwest::Client, PtiloError> {
    let mut builder = reqwest::Client::builder()
        .no_proxy()
        .https_only(true)
        .redirect(Policy::none())
        .connect_timeout(Duration::from_secs(4))
        .timeout(Duration::from_secs(5))
        .tls_backend_preconfigured(build_standard_tls_config());

    // Pre-pin known Cloudflare DoH domain if someone configures its hostname.
    if let (Ok(a), Ok(b)) = (
        "104.16.248.249:443".parse::<SocketAddr>(),
        "104.16.249.249:443".parse::<SocketAddr>(),
    ) {
        builder = builder.resolve_to_addrs("1dot1dot1dot1.cloudflare-dns.com", &[a, b]);
    }

    #[cfg(any(
        target_os = "android",
        target_os = "fuchsia",
        target_os = "illumos",
        target_os = "ios",
        target_os = "linux",
        target_os = "macos",
        target_os = "solaris",
        target_os = "tvos",
        target_os = "visionos",
        target_os = "watchos",
    ))]
    if let Some(iface) = bind_interface.map(str::trim).filter(|s| !s.is_empty()) {
        builder = builder.interface(iface);
    }
    #[cfg(not(any(
        target_os = "android",
        target_os = "fuchsia",
        target_os = "illumos",
        target_os = "ios",
        target_os = "linux",
        target_os = "macos",
        target_os = "solaris",
        target_os = "tvos",
        target_os = "visionos",
        target_os = "watchos",
    )))]
    let _ = bind_interface;

    builder.build().map_err(|e| PtiloError::Internal {
        message: format!("failed to build DoH bootstrap client: {e}"),
    })
}

pub struct DirectDnsService {
    dns_cache: RwLock<HashMap<(String, String), CachedDnsEntry>>,
    ech_cache: RwLock<Option<CachedEchConfig>>,
    ech_generation: AtomicU64,
    bootstrap_clients: RwLock<HashMap<String, reqwest::Client>>,
    doh_cooldowns: RwLock<HashMap<String, Instant>>,
}

impl Default for DirectDnsService {
    fn default() -> Self {
        Self::new()
    }
}

impl DirectDnsService {
    pub fn new() -> Self {
        Self {
            dns_cache: RwLock::new(HashMap::new()),
            ech_cache: RwLock::new(None),
            ech_generation: AtomicU64::new(0),
            bootstrap_clients: RwLock::new(HashMap::new()),
            doh_cooldowns: RwLock::new(HashMap::new()),
        }
    }

    pub fn ech_generation(&self) -> u64 {
        self.ech_generation.load(Ordering::Acquire)
    }

    pub async fn clear_caches(&self) {
        self.dns_cache.write().await.clear();
        // 网络切换（VPN 开关）后旧引导客户端的连接池绑在已消失的路由上，必须丢弃重建。
        self.bootstrap_clients.write().await.clear();
        *self.ech_cache.write().await = None;
        self.doh_cooldowns.write().await.clear();
        self.ech_generation.fetch_add(1, Ordering::AcqRel);
    }

    async fn is_doh_cooled_down(&self, endpoint: &str) -> bool {
        self.doh_cooldowns
            .read()
            .await
            .get(endpoint)
            .is_some_and(|until| *until > Instant::now())
    }

    async fn mark_doh_failed(&self, endpoint: &str) {
        self.doh_cooldowns
            .write()
            .await
            .insert(endpoint.to_string(), Instant::now() + DOH_ENDPOINT_COOLDOWN);
    }

    async fn mark_doh_healthy(&self, endpoint: &str) {
        self.doh_cooldowns.write().await.remove(endpoint);
    }

    async fn bootstrap_client(
        &self,
        bind_interface: Option<&str>,
    ) -> Result<reqwest::Client, PtiloError> {
        let key = bind_interface.map(str::trim).unwrap_or("").to_string();
        if let Some(client) = self.bootstrap_clients.read().await.get(&key).cloned() {
            return Ok(client);
        }
        let client = build_doh_bootstrap_client((!key.is_empty()).then_some(key.as_str()))?;
        self.bootstrap_clients
            .write()
            .await
            .insert(key, client.clone());
        Ok(client)
    }

    pub async fn resolve_host_ips(&self, host: &str, cfg: &EffectiveNetworkConfig) -> Vec<IpAddr> {
        let norm = host.trim().to_ascii_lowercase();
        if norm.is_empty() {
            return Vec::new();
        }
        if let Ok(ip) = norm.parse::<IpAddr>() {
            return vec![ip];
        }
        if let Some(custom) = cfg.bypass_sni_hosts.get(&norm)
            && !custom.is_empty()
        {
            return custom.clone();
        }

        let is_pixiv = is_official_pixiv_host(&norm);
        if !is_pixiv {
            return system_lookup_ipv4_first(&norm).await;
        }

        let lookup_name = if cfg.direct_connect {
            pixiv_direct_dns_alias(&norm).unwrap_or_else(|| norm.clone())
        } else {
            norm.clone()
        };
        let fallback = if cfg.direct_connect {
            static_fallback_ips(&norm)
        } else {
            Vec::new()
        };

        let mut result = Vec::new();
        if cfg.use_secure_dns {
            let endpoints = build_doh_endpoint_list(cfg.doh_endpoint.as_deref());
            let cache_key = (endpoints.join("|"), lookup_name.clone());
            if let Some(cached) = self.dns_cache.read().await.get(&cache_key).cloned()
                && cached.expires_at > Instant::now()
            {
                result = cached.ips;
            } else {
                for ep in &endpoints {
                    if self.is_doh_cooled_down(ep).await {
                        continue;
                    }
                    match self
                        .query_doh_a(
                            ep,
                            &lookup_name,
                            cfg.direct_connect,
                            cfg.bind_interface.as_deref(),
                        )
                        .await
                    {
                        Ok((ips, ttl)) if !ips.is_empty() => {
                            self.mark_doh_healthy(ep).await;
                            self.dns_cache.write().await.insert(
                                cache_key,
                                CachedDnsEntry {
                                    ips: ips.clone(),
                                    expires_at: Instant::now() + ttl,
                                },
                            );
                            result = ips;
                            break;
                        }
                        _ => {
                            self.mark_doh_failed(ep).await;
                        }
                    }
                }
            }
        }

        if result.is_empty() {
            let sys = system_lookup_ipv4_first(&lookup_name).await;
            result = sys
                .into_iter()
                .filter(|ip| is_usable_direct_ip(*ip, cfg.direct_connect))
                .collect();
        }

        for ip in fallback {
            if !result.contains(&ip) {
                result.push(ip);
            }
        }
        result
    }

    /// ref/pixez-flutter image origin lookup: DoH A query on the real image host name
    /// (never the Cloudflare CDN alias, which rejects No-SNI), falling back to the single
    /// origin chain `FALLBACK_IMAGE_IPS` when DoH yields nothing.
    pub async fn resolve_image_origin_ips(
        &self,
        host: &str,
        cfg: &EffectiveNetworkConfig,
    ) -> Vec<IpAddr> {
        let norm = host.trim().to_ascii_lowercase();
        if let Some(custom) = cfg.bypass_sni_hosts.get(&norm)
            && !custom.is_empty()
        {
            return custom.clone();
        }
        let endpoints = build_image_doh_endpoint_list(cfg.doh_endpoint.as_deref());
        let cache_key = (endpoints.join("|"), norm.clone());
        if let Some(cached) = self.dns_cache.read().await.get(&cache_key).cloned()
            && cached.expires_at > Instant::now()
        {
            let ips = filter_pixiv_image_origin_ips(cached.ips);
            if !ips.is_empty() {
                return ips;
            }
        }
        for ep in &endpoints {
            if self.is_doh_cooled_down(ep).await {
                continue;
            }
            // Reject poisoned answers (e.g. 223.5.5.5 -> 66.220.149.32): only Pixiv origin /24.
            match self
                .query_doh_a(ep, &norm, cfg.direct_connect, cfg.bind_interface.as_deref())
                .await
                .map(|(ips, ttl)| (filter_pixiv_image_origin_ips(ips), ttl))
            {
                Ok((ips, ttl)) if !ips.is_empty() => {
                    self.mark_doh_healthy(ep).await;
                    self.dns_cache.write().await.insert(
                        cache_key,
                        CachedDnsEntry {
                            ips: ips.clone(),
                            expires_at: Instant::now() + ttl,
                        },
                    );
                    return ips;
                }
                // Poisoned-but-reachable answers are not endpoint failures; don't cool down
                // the endpoint for API lookups that share the cooldown table.
                Ok(_) => {}
                Err(_) => self.mark_doh_failed(ep).await,
            }
        }
        FALLBACK_IMAGE_IPS
            .iter()
            .filter_map(|s| s.parse().ok())
            .collect()
    }

    pub async fn resolve_doh_diagnostic(
        &self,
        host: &str,
        endpoint: Option<&str>,
        direct_alias: bool,
        bind_interface: Option<&str>,
    ) -> DohDiagResult {
        let clean = host.trim().to_ascii_lowercase();
        let query_host = if direct_alias {
            pixiv_direct_dns_alias(&clean).unwrap_or_else(|| clean.clone())
        } else {
            clean.clone()
        };
        let endpoints = build_doh_endpoint_list(endpoint);
        let start = Instant::now();
        let mut last_err = String::new();

        for ep in &endpoints {
            match self
                .query_doh_a(ep, &query_host, true, bind_interface)
                .await
            {
                Ok((ips, _)) if !ips.is_empty() => {
                    let ms = start.elapsed().as_millis() as u64;
                    let ip_strs: Vec<String> = ips.into_iter().map(|ip| ip.to_string()).collect();
                    return DohDiagResult {
                        host: clean,
                        query_host,
                        endpoint_used: ep.clone(),
                        latency_ms: ms,
                        ok: true,
                        message: format!("DoH 解析成功 ({ms}ms via {ep}): {}", ip_strs.join(", ")),
                        ips: ip_strs,
                    };
                }
                Ok(_) => last_err = format!("{ep}: DoH 返回无有效 IPv4 记录"),
                Err(e) => last_err = format!("{ep}: {e}"),
            }
        }

        DohDiagResult {
            host: clean,
            query_host,
            endpoint_used: endpoints.into_iter().next().unwrap_or_default(),
            ips: Vec::new(),
            latency_ms: start.elapsed().as_millis() as u64,
            ok: false,
            message: if last_err.is_empty() {
                "DoH 解析失败".into()
            } else {
                last_err
            },
        }
    }

    async fn query_doh_a(
        &self,
        endpoint: &str,
        hostname: &str,
        filter_fake: bool,
        bind_interface: Option<&str>,
    ) -> Result<(Vec<IpAddr>, Duration), String> {
        let client = self
            .bootstrap_client(bind_interface)
            .await
            .map_err(|e| e.to_string())?;
        let url = format_doh_query_url(endpoint, hostname, "A")?;
        let accept = if endpoint.starts_with("https://223.") {
            "application/json"
        } else {
            "application/dns-json"
        };
        let resp = client
            .get(url)
            .header("Accept", accept)
            .send()
            .await
            .map_err(|e| e.to_string())?;
        if !resp.status().is_success() {
            return Err(format!("HTTP {}", resp.status().as_u16()));
        }
        let body: Value = resp.json().await.map_err(|e| e.to_string())?;
        let mut records: Vec<(u64, IpAddr)> = body
            .get("Answer")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(|item| {
                        let ip = item.get("data")?.as_str()?.trim().parse::<IpAddr>().ok()?;
                        if !is_usable_direct_ip(ip, filter_fake) {
                            return None;
                        }
                        let ttl = item
                            .get("TTL")
                            .or_else(|| item.get("ttl"))
                            .and_then(Value::as_u64)
                            .unwrap_or(60);
                        Some((ttl, ip))
                    })
                    .collect()
            })
            .unwrap_or_default();
        records.sort_by(|a, b| b.0.cmp(&a.0));
        let min_ttl = records
            .iter()
            .map(|(ttl, _)| *ttl)
            .max()
            .unwrap_or(120)
            .clamp(30, 600);
        let mut ips = Vec::new();
        for (_, ip) in records {
            if !ips.contains(&ip) {
                ips.push(ip);
            }
        }
        Ok((ips, Duration::from_secs(min_ttl).min(DNS_CACHE_TTL)))
    }

    pub async fn get_ech_bundle(
        &self,
        cfg: &EffectiveNetworkConfig,
    ) -> Result<(Vec<u8>, Vec<IpAddr>, u64), PtiloError> {
        if let Some(cached) = self.ech_cache.read().await.as_ref().cloned()
            && cached.expires_at > Instant::now()
        {
            return Ok((cached.bytes, cached.front_ips, self.ech_generation()));
        }

        let client = self.bootstrap_client(cfg.bind_interface.as_deref()).await?;
        let mut endpoints = build_doh_endpoint_list(
            cfg.ech_lookup_url
                .as_deref()
                .or(cfg.doh_endpoint.as_deref()),
        );
        let mut ordered = Vec::with_capacity(endpoints.len());
        let mut deferred = Vec::new();
        for ep in endpoints.drain(..) {
            if self.is_doh_cooled_down(&ep).await {
                deferred.push(ep);
            } else {
                ordered.push(ep);
            }
        }
        ordered.extend(deferred);

        let mut last_error = String::new();
        for ep in ordered {
            let Ok(url) = format_doh_query_url(&ep, ECH_BOOTSTRAP_HOST, "HTTPS") else {
                continue;
            };
            let accept = if ep.starts_with("https://223.") {
                "application/json"
            } else {
                "application/dns-json"
            };
            match client.get(url).header("Accept", accept).send().await {
                Ok(resp) if resp.status().is_success() => match resp.bytes().await {
                    Ok(bytes) => match parse_https_ech_bundle(&bytes) {
                        Ok(bundle) => {
                            self.mark_doh_healthy(&ep).await;
                            *self.ech_cache.write().await = Some(CachedEchConfig {
                                bytes: bundle.ech_bytes.clone(),
                                front_ips: bundle.front_ips.clone(),
                                expires_at: Instant::now() + bundle.ttl,
                            });
                            let generation = self.ech_generation.fetch_add(1, Ordering::AcqRel) + 1;
                            return Ok((bundle.ech_bytes, bundle.front_ips, generation));
                        }
                        Err(e) => {
                            self.mark_doh_failed(&ep).await;
                            last_error = format!("{ep}: {e}");
                        }
                    },
                    Err(e) => {
                        self.mark_doh_failed(&ep).await;
                        last_error = format!("{ep}: {e}");
                    }
                },
                Ok(resp) => {
                    self.mark_doh_failed(&ep).await;
                    last_error = format!("{ep}: HTTP {}", resp.status().as_u16());
                }
                Err(e) => {
                    self.mark_doh_failed(&ep).await;
                    last_error = format!("{ep}: {e}");
                }
            }
        }

        Err(PtiloError::Internal {
            message: format!("ECH config lookup failed: {last_error}"),
        })
    }

    pub async fn get_ech_config(
        &self,
        cfg: &EffectiveNetworkConfig,
    ) -> Result<(Vec<u8>, u64), PtiloError> {
        let (bytes, _, generation) = self.get_ech_bundle(cfg).await?;
        Ok((bytes, generation))
    }

    pub async fn invalidate_and_seed_ech(&self, retry_configs: Option<Vec<u8>>) -> u64 {
        let mut cache = self.ech_cache.write().await;
        let existing_fronts = cache
            .as_ref()
            .map(|c| c.front_ips.clone())
            .unwrap_or_default();
        *cache = retry_configs.and_then(|bytes| {
            EchConfig::new(
                EchConfigListBytes::from(bytes.clone()),
                ALL_SUPPORTED_SUITES,
            )
            .ok()
            .map(|_| CachedEchConfig {
                bytes,
                front_ips: existing_fronts.clone(),
                expires_at: Instant::now() + Duration::from_secs(300),
            })
        });
        self.ech_generation.fetch_add(1, Ordering::AcqRel) + 1
    }
}

pub struct PixivDirectResolver {
    dns: Arc<DirectDnsService>,
    cfg: EffectiveNetworkConfig,
}

impl PixivDirectResolver {
    pub fn new(dns: Arc<DirectDnsService>, cfg: EffectiveNetworkConfig) -> Self {
        Self { dns, cfg }
    }
}

impl Resolve for PixivDirectResolver {
    fn resolve(&self, name: Name) -> Resolving {
        let dns = Arc::clone(&self.dns);
        let cfg = self.cfg.clone();
        Box::pin(async move {
            let ips = dns.resolve_host_ips(name.as_str(), &cfg).await;
            let addrs: Vec<SocketAddr> = ips.into_iter().map(|ip| SocketAddr::new(ip, 0)).collect();
            if addrs.is_empty() {
                return Err(Box::new(std::io::Error::new(
                    std::io::ErrorKind::NotFound,
                    format!("No usable IP addresses resolved for {}", name.as_str()),
                ))
                    as Box<dyn std::error::Error + Send + Sync>);
            }
            let iter: Addrs = Box::new(addrs.into_iter());
            Ok(iter)
        })
    }
}

/// Resolves official Pixiv hosts directly to `cloudflare-ech.com` anycast front IPs
/// discovered via HTTPS RR `ipv4hint` (with fallback to Cloudflare edge IPs).
pub struct EchFrontResolver {
    dns: Arc<DirectDnsService>,
    cfg: EffectiveNetworkConfig,
    front_ips: Vec<IpAddr>,
}

impl EchFrontResolver {
    pub fn new(
        dns: Arc<DirectDnsService>,
        cfg: EffectiveNetworkConfig,
        front_ips: Vec<IpAddr>,
    ) -> Self {
        Self {
            dns,
            cfg,
            front_ips,
        }
    }
}

impl Resolve for EchFrontResolver {
    fn resolve(&self, name: Name) -> Resolving {
        let dns = Arc::clone(&self.dns);
        let cfg = self.cfg.clone();
        let front_ips = self.front_ips.clone();
        Box::pin(async move {
            let norm = name.as_str().trim().to_ascii_lowercase();
            let ips = if let Some(custom) = cfg.bypass_sni_hosts.get(&norm)
                && !custom.is_empty()
            {
                custom.clone()
            } else if matches!(norm.as_str(), APP_API_HOST | OAUTH_HOST | ACCOUNTS_HOST) {
                PIXEZ_ECH_EDGE_IPS
                    .iter()
                    .filter_map(|s| s.parse().ok())
                    .collect()
            } else if is_official_pixiv_host(&norm) {
                if !front_ips.is_empty() {
                    front_ips
                } else {
                    let mut fallback = dns.resolve_host_ips(&norm, &cfg).await;
                    if fallback.is_empty() {
                        fallback = FALLBACK_API_IPS
                            .iter()
                            .filter_map(|s| s.parse().ok())
                            .collect();
                    }
                    fallback
                }
            } else {
                dns.resolve_host_ips(&norm, &cfg).await
            };
            let addrs: Vec<SocketAddr> = ips.into_iter().map(|ip| SocketAddr::new(ip, 0)).collect();
            if addrs.is_empty() {
                return Err(Box::new(std::io::Error::new(
                    std::io::ErrorKind::NotFound,
                    format!("No usable ECH front IPs for {}", name.as_str()),
                ))
                    as Box<dyn std::error::Error + Send + Sync>);
            }
            let iter: Addrs = Box::new(addrs.into_iter());
            Ok(iter)
        })
    }
}

/// Strictly resolves `i.pximg.net` / `s.pximg.net` to Pixiv origin IPs (`210.140.139.129-138`)
/// for Verified No-SNI TLS — NEVER Cloudflare CDN alias IPs (which reject No-SNI).
pub struct OriginImageResolver {
    dns: Arc<DirectDnsService>,
    cfg: EffectiveNetworkConfig,
    origin_ips: Vec<IpAddr>,
}

impl OriginImageResolver {
    pub fn new(
        dns: Arc<DirectDnsService>,
        cfg: EffectiveNetworkConfig,
        origin_ips: Vec<IpAddr>,
    ) -> Self {
        Self {
            dns,
            cfg,
            origin_ips,
        }
    }

    pub fn resolve_origin_ips(
        host: &str,
        cfg: &EffectiveNetworkConfig,
        ordered: &[IpAddr],
    ) -> Vec<IpAddr> {
        let norm = host.trim().to_ascii_lowercase();
        if let Some(custom) = cfg.bypass_sni_hosts.get(&norm)
            && !custom.is_empty()
        {
            return custom.clone();
        }
        if !ordered.is_empty() {
            return ordered.to_vec();
        }
        FALLBACK_IMAGE_IPS
            .iter()
            .filter_map(|s| s.parse().ok())
            .collect()
    }
}

impl Resolve for OriginImageResolver {
    fn resolve(&self, name: Name) -> Resolving {
        let dns = Arc::clone(&self.dns);
        let cfg = self.cfg.clone();
        let origin_ips = self.origin_ips.clone();
        Box::pin(async move {
            let norm = name.as_str().trim().to_ascii_lowercase();
            let ips = if matches!(norm.as_str(), IMAGE_HOST | STATIC_IMAGE_HOST) {
                Self::resolve_origin_ips(&norm, &cfg, &origin_ips)
            } else {
                dns.resolve_host_ips(&norm, &cfg).await
            };
            let addrs: Vec<SocketAddr> = ips.into_iter().map(|ip| SocketAddr::new(ip, 0)).collect();
            if addrs.is_empty() {
                return Err(Box::new(std::io::Error::new(
                    std::io::ErrorKind::NotFound,
                    format!("No usable origin IPs for {}", name.as_str()),
                ))
                    as Box<dyn std::error::Error + Send + Sync>);
            }
            let iter: Addrs = Box::new(addrs.into_iter());
            Ok(iter)
        })
    }
}

/// Keeps only Pixiv image origin addresses (`210.140.139.0/24`); drops polluted DoH answers.
pub fn filter_pixiv_image_origin_ips(ips: Vec<IpAddr>) -> Vec<IpAddr> {
    ips.into_iter()
        .filter(|ip| match ip {
            IpAddr::V4(v4) => {
                let o = v4.octets();
                o[0] == 210 && o[1] == 140 && o[2] == 139
            }
            IpAddr::V6(_) => false,
        })
        .collect()
}

fn build_doh_endpoint_list(custom: Option<&str>) -> Vec<String> {
    let mut endpoints = Vec::new();
    if let Some(ep) = custom.map(str::trim).filter(|s| is_valid_https_url(s)) {
        endpoints.push(ep.to_string());
    }
    for default_ep in [
        ALIDNS_PRIMARY_DOH,
        DNSPOD_PRIMARY_DOH,
        ALIDNS_BACKUP_DOH,
        CLOUDFLARE_DOH_IP_ENDPOINT,
        CLOUDFLARE_DOH_HOST_ENDPOINT,
        DNS_SB_DOH,
    ] {
        if !endpoints.iter().any(|e| e == default_ep) {
            endpoints.push(default_ep.to_string());
        }
    }
    endpoints
}

/// Image origin lookups: AliDNS answers `i.pximg.net` with poisoned IPs, so query
/// overseas resolvers first and keep AliDNS last.
fn build_image_doh_endpoint_list(custom: Option<&str>) -> Vec<String> {
    let mut endpoints = Vec::new();
    if let Some(ep) = custom.map(str::trim).filter(|s| is_valid_https_url(s)) {
        endpoints.push(ep.to_string());
    }
    for default_ep in [
        CLOUDFLARE_DOH_IP_ENDPOINT,
        CLOUDFLARE_DOH_HOST_ENDPOINT,
        DNS_SB_DOH,
        DNSPOD_PRIMARY_DOH,
        ALIDNS_PRIMARY_DOH,
        ALIDNS_BACKUP_DOH,
    ] {
        if !endpoints.iter().any(|e| e == default_ep) {
            endpoints.push(default_ep.to_string());
        }
    }
    endpoints
}

fn is_valid_https_url(raw: &str) -> bool {
    Url::parse(raw.trim())
        .ok()
        .is_some_and(|u| u.scheme() == "https" && u.host_str().is_some())
}

fn format_doh_query_url(endpoint: &str, name: &str, qtype: &str) -> Result<Url, String> {
    let mut url = Url::parse(endpoint.trim()).map_err(|e| format!("Invalid DoH URL: {e}"))?;
    if url.scheme() != "https" || url.host_str().is_none() {
        return Err("DoH endpoint must be HTTPS with host".into());
    }
    let retained: Vec<(String, String)> = url
        .query_pairs()
        .filter(|(k, _)| k != "name" && k != "type")
        .map(|(k, v)| (k.into_owned(), v.into_owned()))
        .collect();
    url.query_pairs_mut()
        .clear()
        .extend_pairs(retained)
        .append_pair("name", name)
        .append_pair("type", qtype);
    Ok(url)
}

async fn system_lookup_ipv4_first(host: &str) -> Vec<IpAddr> {
    let Ok(addrs) = tokio::net::lookup_host((host, 0)).await else {
        return Vec::new();
    };
    let mut v4 = Vec::new();
    let mut v6 = Vec::new();
    for sa in addrs {
        match sa.ip() {
            ip @ IpAddr::V4(_) if !v4.contains(&ip) => v4.push(ip),
            ip @ IpAddr::V6(_) if !v6.contains(&ip) => v6.push(ip),
            _ => {}
        }
    }
    if v4.is_empty() { v6 } else { v4 }
}
