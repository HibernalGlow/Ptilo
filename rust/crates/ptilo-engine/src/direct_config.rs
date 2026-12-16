use std::collections::{BTreeMap, HashMap};
use std::net::IpAddr;

use rusqlite::Connection;
use serde::{Deserialize, Serialize};
use url::Url;

pub(crate) mod interface;
mod site_network;

pub use site_network::parse_site_network_policies;

pub const APP_API_HOST: &str = "app-api.pixiv.net";
pub const OAUTH_HOST: &str = "oauth.secure.pixiv.net";
pub const WEB_HOST: &str = "www.pixiv.net";
pub const ACCOUNTS_HOST: &str = "accounts.pixiv.net";
pub const IMAGE_HOST: &str = "i.pximg.net";
pub const STATIC_IMAGE_HOST: &str = "s.pximg.net";

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PixivNetworkTarget {
    AppApi,
    OAuth,
    Web,
    Image,
}

impl PixivNetworkTarget {
    pub fn primary_host(self) -> &'static str {
        match self {
            Self::AppApi => APP_API_HOST,
            Self::OAuth => OAUTH_HOST,
            Self::Web => WEB_HOST,
            Self::Image => IMAGE_HOST,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum PixivNetworkMode {
    #[default]
    Auto,
    Enhanced,
    Quic,
    Compatible,
    Standard,
}

impl PixivNetworkMode {
    pub fn from_str_compat(raw: &str) -> Self {
        match raw.trim().to_ascii_uppercase().as_str() {
            "ENHANCED" | "PIPIXIV_ECH" | "ECH" => Self::Enhanced,
            "QUIC" | "SHAFT_QUIC" => Self::Quic,
            "COMPATIBLE" | "COMPAT_DIRECT" => Self::Compatible,
            "STANDARD" => Self::Standard,
            _ => Self::Auto,
        }
    }

    pub fn as_code(self) -> &'static str {
        match self {
            Self::Auto => "AUTO",
            Self::Enhanced => "ENHANCED",
            Self::Quic => "QUIC",
            Self::Compatible => "COMPATIBLE",
            Self::Standard => "STANDARD",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Default, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ImageHostMode {
    #[default]
    Pixiv,
    PixivCat,
    PixivRe,
    PixivNl,
    Custom,
    Auto,
}

impl ImageHostMode {
    pub fn from_str_compat(raw: &str) -> Self {
        match raw.trim().to_ascii_uppercase().as_str() {
            "1" | "PIXIV_CAT" => Self::PixivCat,
            "2" | "PIXIV_RE" => Self::PixivRe,
            "3" | "PIXIV_NL" => Self::PixivNl,
            "4" | "CUSTOM" => Self::Custom,
            "5" | "AUTO" => Self::Auto,
            _ => Self::Pixiv,
        }
    }

    pub fn as_code(self) -> &'static str {
        match self {
            Self::Pixiv => "PIXIV",
            Self::PixivCat => "PIXIV_CAT",
            Self::PixivRe => "PIXIV_RE",
            Self::PixivNl => "PIXIV_NL",
            Self::Custom => "CUSTOM",
            Self::Auto => "AUTO",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum DesktopProxyType {
    Direct,
    #[default]
    System,
    Http,
    Socks5,
}

impl DesktopProxyType {
    pub fn from_str_compat(raw: &str) -> Self {
        match raw.trim().to_ascii_uppercase().as_str() {
            "DIRECT" => Self::Direct,
            "HTTP" => Self::Http,
            "SOCKS5" | "SOCKS" => Self::Socks5,
            _ => Self::System,
        }
    }

    pub fn as_code(self) -> &'static str {
        match self {
            Self::Direct => "DIRECT",
            Self::System => "SYSTEM",
            Self::Http => "HTTP",
            Self::Socks5 => "SOCKS5",
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum TransportStrategy {
    Standard,
    ExplicitProxy(String),
    AppApiReverseProxy,
    EchDirect { strict: bool },
    NoSniVerified { allow_insecure_fallback: bool },
    Unavailable(String),
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct TargetTransportPlan {
    pub target: PixivNetworkTarget,
    pub requested_mode: PixivNetworkMode,
    pub strategy: TransportStrategy,
}

impl TargetTransportPlan {
    pub fn uses_direct_dns(&self) -> bool {
        matches!(
            self.strategy,
            TransportStrategy::EchDirect { .. } | TransportStrategy::NoSniVerified { .. }
        )
    }

    pub fn bypasses_system_proxy(&self) -> bool {
        self.uses_direct_dns() || matches!(self.strategy, TransportStrategy::Standard)
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EffectiveNetworkConfig {
    pub direct_connect: bool,
    pub use_secure_dns: bool,
    pub app_api_mode: PixivNetworkMode,
    pub oauth_mode: PixivNetworkMode,
    pub web_mode: PixivNetworkMode,
    pub image_mode: PixivNetworkMode,
    pub image_host_mode: ImageHostMode,
    pub custom_image_host: String,
    pub app_api_proxy: String,
    pub image_read_timeout_secs: u64,
    pub image_load_retry_on_stall: bool,
    pub allow_insecure_no_sni_image_tls: bool,
    pub desktop_proxy_type: DesktopProxyType,
    pub desktop_proxy_host: String,
    pub desktop_proxy_port: u16,
    pub doh_endpoint: Option<String>,
    pub ech_lookup_url: Option<String>,
    pub bypass_sni_hosts: BTreeMap<String, Vec<IpAddr>>,
    pub bind_interface: Option<String>,
    /// 直连（ECH / No-SNI / directConnect）时是否绕过系统代理与环境代理（`network.bypassSystemProxy`）。
    /// 关闭时交给系统代理隧道，TLS 策略保留但不再使用自定义 DNS。
    pub bypass_system_proxy: bool,
    /// Explicit network profiles keyed by normalized registered source ID.
    pub site_network_policies: BTreeMap<String, ptilo_network::SourceNetworkPolicy>,
}

impl Default for EffectiveNetworkConfig {
    fn default() -> Self {
        Self {
            direct_connect: true,
            use_secure_dns: true,
            app_api_mode: PixivNetworkMode::Auto,
            oauth_mode: PixivNetworkMode::Auto,
            web_mode: PixivNetworkMode::Auto,
            image_mode: PixivNetworkMode::Auto,
            image_host_mode: ImageHostMode::Pixiv,
            custom_image_host: String::new(),
            app_api_proxy: String::new(),
            image_read_timeout_secs: 20,
            image_load_retry_on_stall: true,
            allow_insecure_no_sni_image_tls: false,
            desktop_proxy_type: DesktopProxyType::System,
            desktop_proxy_host: "127.0.0.1".to_string(),
            desktop_proxy_port: 7890,
            doh_endpoint: None,
            ech_lookup_url: None,
            bypass_sni_hosts: BTreeMap::new(),
            bind_interface: env_bind_interface().or_else(interface::primary),
            bypass_system_proxy: true,
            site_network_policies: BTreeMap::new(),
        }
    }
}

fn env_bind_interface() -> Option<String> {
    std::env::var("PTILO_DIRECT_BIND_INTERFACE")
        .ok()
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
}

impl EffectiveNetworkConfig {
    pub fn from_sqlite(conn: &Connection) -> Self {
        let mut kv = HashMap::<String, String>::new();
        if let Ok(mut stmt) =
            conn.prepare("SELECT key, value FROM ptilo_settings_kv WHERE key LIKE 'network.%';")
            && let Ok(rows) =
                stmt.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))
        {
            for row in rows.flatten() {
                kv.insert(row.0, row.1);
            }
        }
        Self::from_kv_map(&kv)
    }

    pub fn from_kv_map(kv: &HashMap<String, String>) -> Self {
        let mut cfg = Self::default();
        if let Some(b) = read_bool_kv(kv, &["network.directConnect", "network.direct_connect"]) {
            cfg.direct_connect = b;
        }
        if let Some(b) = read_bool_kv(kv, &["network.useSecureDns", "network.secure_dns"]) {
            cfg.use_secure_dns = b;
        }
        if let Some(s) = read_str_kv(kv, &["network.imageHostMode", "network.image_host_mode"]) {
            cfg.image_host_mode = ImageHostMode::from_str_compat(&s);
        }
        if let Some(s) = read_str_kv(kv, &["network.customImageHost"]) {
            cfg.custom_image_host = s;
        }
        if let Some(s) = read_str_kv(kv, &["network.appApiProxy"]) {
            cfg.app_api_proxy = s;
        }
        let default_timeout = if cfg.direct_connect { 20 } else { 15 };
        cfg.image_read_timeout_secs = read_i64_kv(
            kv,
            &[
                "network.imageReadTimeoutSeconds",
                "network.imageReadTimeout",
            ],
        )
        .unwrap_or(default_timeout)
        .clamp(5, 120) as u64;
        if let Some(b) = read_bool_kv(kv, &["network.imageLoadRetryOnStall"]) {
            cfg.image_load_retry_on_stall = b;
        }
        if let Some(b) = read_bool_kv(kv, &["network.allowInsecureNoSniImageTls"]) {
            cfg.allow_insecure_no_sni_image_tls = b;
        }
        if let Some(s) = read_str_kv(kv, &["network.desktopProxyType"]) {
            cfg.desktop_proxy_type = DesktopProxyType::from_str_compat(&s);
        }
        if let Some(s) = read_str_kv(kv, &["network.desktopProxyHost"])
            && !s.is_empty()
        {
            cfg.desktop_proxy_host = s;
        }
        if let Some(p) = read_i64_kv(kv, &["network.desktopProxyPort"]) {
            cfg.desktop_proxy_port = p.clamp(1, 65535) as u16;
        }
        if let Some(b) = read_bool_kv(
            kv,
            &["network.bypassSystemProxy", "network.bypass_system_proxy"],
        ) {
            cfg.bypass_system_proxy = b;
        }

        let policy_json = kv
            .get("network.pixivNetworkPolicy")
            .and_then(|raw| serde_json::from_str::<serde_json::Value>(raw).ok());
        cfg.app_api_mode = read_target_mode(
            kv,
            policy_json.as_ref(),
            "network.appApiMode",
            "network.pixivNetworkPolicy.appApi",
            "appApi",
            true,
        );
        cfg.oauth_mode = read_target_mode(
            kv,
            policy_json.as_ref(),
            "network.oauthMode",
            "network.pixivNetworkPolicy.oauth",
            "oauth",
            false,
        );
        cfg.web_mode = read_target_mode(
            kv,
            policy_json.as_ref(),
            "network.webMode",
            "network.pixivNetworkPolicy.web",
            "web",
            false,
        );
        cfg.image_mode = read_target_mode(
            kv,
            policy_json.as_ref(),
            "network.imageMode",
            "network.pixivNetworkPolicy.image",
            "image",
            false,
        );

        cfg.doh_endpoint = read_str_kv(kv, &["network.dohEndpoint"]).filter(|s| !s.is_empty());
        cfg.ech_lookup_url = read_str_kv(kv, &["network.echLookupUrl"]).filter(|s| !s.is_empty());
        if let Some(raw_hosts) = read_str_kv(kv, &["network.bypassSniHosts"]) {
            cfg.bypass_sni_hosts = parse_bypass_sni_hosts(&raw_hosts);
        }
        if let Some(raw_policies) = read_str_kv(kv, &["network.sitePolicies"]) {
            cfg.site_network_policies = parse_site_network_policies(&raw_policies);
        }
        if !cfg.force_direct() {
            cfg.bind_interface = env_bind_interface();
        }
        cfg
    }

    pub fn force_direct(&self) -> bool {
        self.direct_connect && self.bypass_system_proxy
    }

    pub(crate) fn bypass_proxy(&self, direct_tier: bool) -> bool {
        self.desktop_proxy_type == DesktopProxyType::Direct
            || ((self.direct_connect || direct_tier) && self.bypass_system_proxy)
    }

    pub fn bypass_proxy_for_diagnostics(&self) -> Self {
        Self {
            direct_connect: true,
            use_secure_dns: true,
            app_api_mode: PixivNetworkMode::Auto,
            oauth_mode: PixivNetworkMode::Auto,
            web_mode: PixivNetworkMode::Auto,
            image_mode: PixivNetworkMode::Auto,
            image_host_mode: ImageHostMode::Pixiv,
            custom_image_host: String::new(),
            app_api_proxy: String::new(),
            desktop_proxy_type: DesktopProxyType::Direct,
            bypass_system_proxy: true,
            bind_interface: self.bind_interface.clone().or_else(interface::primary),
            ..self.clone()
        }
    }

    pub fn mode_for(&self, target: PixivNetworkTarget) -> PixivNetworkMode {
        match target {
            PixivNetworkTarget::AppApi => self.app_api_mode,
            PixivNetworkTarget::OAuth => self.oauth_mode,
            PixivNetworkTarget::Web => self.web_mode,
            PixivNetworkTarget::Image => self.image_mode,
        }
    }

    pub fn site_network_policy(&self, source_id: &str) -> ptilo_network::SourceNetworkPolicy {
        let source_id = ptilo_network::normalize_source_id(source_id);
        self.site_network_policies
            .get(&source_id)
            .cloned()
            .unwrap_or_else(|| ptilo_network::SourceNetworkPolicy::default_for_source(&source_id))
    }

    pub fn explicit_proxy_url(&self) -> Option<String> {
        let host = self.desktop_proxy_host.trim();
        if host.is_empty() || self.desktop_proxy_port == 0 {
            return None;
        }
        match self.desktop_proxy_type {
            DesktopProxyType::Http => Some(if host.contains("://") {
                host.to_string()
            } else {
                format!("http://{host}:{}", self.desktop_proxy_port)
            }),
            DesktopProxyType::Socks5 => Some(if host.contains("://") {
                host.to_string()
            } else {
                format!("socks5h://{host}:{}", self.desktop_proxy_port)
            }),
            DesktopProxyType::Direct | DesktopProxyType::System => None,
        }
    }

    pub fn active_proxy_url(&self) -> Option<String> {
        // 对齐 pixiv-shaft：直连开启且绕过代理时，桌面代理（HTTP/SOCKS5）一律不生效；
        // 否则保存过的 127.0.0.1:7890 会在代理软件关闭后让所有请求失败。
        if self.force_direct() {
            None
        } else {
            self.explicit_proxy_url()
        }
    }

    pub fn resolve_plan(&self, target: PixivNetworkTarget) -> TargetTransportPlan {
        let requested_mode = self.mode_for(target);
        let explicit_proxy = self.active_proxy_url();
        // App API 反代与直连共存（同 shaft 的 AppApiProxyInterceptor）。
        let reverse_proxy = !self.app_api_proxy.trim().is_empty()
            && matches!(
                target,
                PixivNetworkTarget::AppApi | PixivNetworkTarget::OAuth
            );

        if explicit_proxy.is_some() || reverse_proxy {
            let strategy = if requested_mode == PixivNetworkMode::Enhanced {
                TransportStrategy::Unavailable("ECH 不能与显式代理或 API 反代同时使用".into())
            } else if let Some(proxy) = explicit_proxy {
                TransportStrategy::ExplicitProxy(proxy)
            } else {
                TransportStrategy::AppApiReverseProxy
            };
            return TargetTransportPlan {
                target,
                requested_mode,
                strategy,
            };
        }

        if requested_mode == PixivNetworkMode::Standard
            || (requested_mode == PixivNetworkMode::Auto && !self.direct_connect)
        {
            return TargetTransportPlan {
                target,
                requested_mode,
                strategy: TransportStrategy::Standard,
            };
        }

        let strategy = match target {
            PixivNetworkTarget::Image => TransportStrategy::NoSniVerified {
                allow_insecure_fallback: self.allow_insecure_no_sni_image_tls,
            },
            PixivNetworkTarget::AppApi | PixivNetworkTarget::OAuth => {
                if requested_mode == PixivNetworkMode::Compatible
                    && self.allow_insecure_no_sni_image_tls
                    && self.bypass_sni_hosts.contains_key(target.primary_host())
                {
                    TransportStrategy::NoSniVerified {
                        allow_insecure_fallback: true,
                    }
                } else {
                    TransportStrategy::EchDirect {
                        strict: requested_mode == PixivNetworkMode::Enhanced,
                    }
                }
            }
            PixivNetworkTarget::Web => TransportStrategy::EchDirect {
                strict: requested_mode == PixivNetworkMode::Enhanced,
            },
        };

        TargetTransportPlan {
            target,
            requested_mode,
            strategy,
        }
    }

    pub fn fingerprint(&self) -> String {
        format!(
            "dc={};doh={};modes={},{},{},{};ih={}:{},ap={};to={};ins={};px={}:{}:{};de={};eu={};bs={:?};if={:?};bsp={}",
            self.direct_connect,
            self.use_secure_dns,
            self.app_api_mode.as_code(),
            self.oauth_mode.as_code(),
            self.web_mode.as_code(),
            self.image_mode.as_code(),
            self.image_host_mode.as_code(),
            self.custom_image_host,
            self.app_api_proxy,
            self.image_read_timeout_secs,
            self.allow_insecure_no_sni_image_tls,
            self.desktop_proxy_type.as_code(),
            self.desktop_proxy_host,
            self.desktop_proxy_port,
            self.doh_endpoint.as_deref().unwrap_or(""),
            self.ech_lookup_url.as_deref().unwrap_or(""),
            self.bypass_sni_hosts,
            self.bind_interface,
            self.bypass_system_proxy,
        )
    }
}

pub fn is_official_image_host(host: &str) -> bool {
    matches!(
        host.trim().to_ascii_lowercase().as_str(),
        IMAGE_HOST | STATIC_IMAGE_HOST
    )
}

pub fn is_official_pixiv_host(host: &str) -> bool {
    matches!(
        host.trim().to_ascii_lowercase().as_str(),
        APP_API_HOST
            | OAUTH_HOST
            | WEB_HOST
            | ACCOUNTS_HOST
            | IMAGE_HOST
            | STATIC_IMAGE_HOST
            | "comic.pixiv.net"
            | "api.fanbox.cc"
    )
}

/// 1:1 parity with `upstream/pixiv-shaft` `ImageHostManager.rewrite`.
pub fn rewrite_image_url(raw_url: &str, mode: ImageHostMode, custom_host: &str) -> String {
    let trimmed = raw_url.trim();
    if trimmed.is_empty() || mode == ImageHostMode::Pixiv {
        return raw_url.to_string();
    }
    let Ok(parsed) = Url::parse(trimmed) else {
        return raw_url.to_string();
    };
    if !matches!(parsed.scheme(), "http" | "https") {
        return raw_url.to_string();
    }
    let Some(host) = parsed.host_str().map(str::to_ascii_lowercase) else {
        return raw_url.to_string();
    };
    let port_ok = parsed.port().is_none() || parsed.port() == Some(443);
    if !port_ok {
        return raw_url.to_string();
    }

    let suffix = extract_path_and_query_suffix(trimmed);

    match mode {
        ImageHostMode::Pixiv | ImageHostMode::Auto => raw_url.to_string(),
        ImageHostMode::PixivCat => {
            if host == IMAGE_HOST {
                format!("https://i.pixiv.cat{suffix}")
            } else {
                raw_url.to_string()
            }
        }
        ImageHostMode::PixivRe => {
            if host == IMAGE_HOST {
                format!("https://i.pixiv.re{suffix}")
            } else {
                raw_url.to_string()
            }
        }
        ImageHostMode::PixivNl => {
            if host == IMAGE_HOST {
                format!("https://i.pixiv.nl{suffix}")
            } else {
                raw_url.to_string()
            }
        }
        ImageHostMode::Custom => {
            if host != IMAGE_HOST && host != STATIC_IMAGE_HOST {
                return raw_url.to_string();
            }
            let normalized = normalize_custom_host_prefix(custom_host);
            if normalized.is_empty() {
                raw_url.to_string()
            } else {
                format!("{normalized}{suffix}")
            }
        }
    }
}

fn extract_path_and_query_suffix(url: &str) -> &str {
    let Some(scheme_pos) = url.find("://") else {
        return "";
    };
    let after_scheme = &url[scheme_pos + 3..];
    match after_scheme.find(['/', '?', '#']) {
        Some(idx) => &after_scheme[idx..],
        None => "",
    }
}

pub fn normalize_custom_host_prefix(raw: &str) -> String {
    let clean = raw.trim().trim_end_matches('/');
    if clean.is_empty() {
        return String::new();
    }
    if clean.contains("://") {
        clean.to_string()
    } else {
        format!("https://{clean}")
    }
}

/// 1:1 parity with `AppApiProxyRewriter` in `PixivUrlRewriters.kt`.
pub fn rewrite_app_api_base(target_host: &str, proxy_root: &str) -> Option<String> {
    let prefix = match target_host.trim().to_ascii_lowercase().as_str() {
        APP_API_HOST => "pixiv-app-api",
        OAUTH_HOST => "pixiv-oauth",
        _ => return None,
    };
    let clean = proxy_root.trim().trim_end_matches('/');
    if clean.is_empty() {
        return None;
    }
    let candidate = if clean.contains("://") {
        clean.to_string()
    } else {
        format!("https://{clean}")
    };
    let parsed = Url::parse(&candidate).ok()?;
    if !matches!(parsed.scheme(), "http" | "https") || parsed.host_str().is_none() {
        return None;
    }
    let trimmed = candidate.trim_end_matches('/');
    if trimmed.ends_with(&format!("/{prefix}")) {
        Some(trimmed.to_string())
    } else {
        Some(format!("{trimmed}/{prefix}"))
    }
}

fn read_str_kv(kv: &HashMap<String, String>, keys: &[&str]) -> Option<String> {
    keys.iter()
        .find_map(|k| kv.get(*k))
        .map(|s| s.trim().to_string())
}

fn read_bool_kv(kv: &HashMap<String, String>, keys: &[&str]) -> Option<bool> {
    for k in keys {
        if let Some(raw) = kv.get(*k) {
            match raw.trim().to_ascii_lowercase().as_str() {
                "true" | "1" => return Some(true),
                "false" | "0" => return Some(false),
                _ => {}
            }
        }
    }
    None
}

fn read_i64_kv(kv: &HashMap<String, String>, keys: &[&str]) -> Option<i64> {
    keys.iter()
        .find_map(|k| kv.get(*k))
        .and_then(|s| s.trim().parse::<i64>().ok())
}

fn read_target_mode(
    kv: &HashMap<String, String>,
    policy_json: Option<&serde_json::Value>,
    primary_key: &str,
    legacy_dotted_key: &str,
    policy_field: &str,
    allow_scalar_policy: bool,
) -> PixivNetworkMode {
    if let Some(v) = kv.get(primary_key).filter(|s| !s.trim().is_empty()) {
        return PixivNetworkMode::from_str_compat(v);
    }
    if let Some(v) = kv.get(legacy_dotted_key).filter(|s| !s.trim().is_empty()) {
        return PixivNetworkMode::from_str_compat(v);
    }
    if let Some(obj) = policy_json.and_then(serde_json::Value::as_object)
        && let Some(v) = obj.get(policy_field).and_then(serde_json::Value::as_str)
    {
        return PixivNetworkMode::from_str_compat(v);
    }
    if allow_scalar_policy
        && let Some(raw) = kv.get("network.pixivNetworkPolicy")
        && !raw.trim_start().starts_with('{')
        && !raw.trim().is_empty()
    {
        return PixivNetworkMode::from_str_compat(raw);
    }
    PixivNetworkMode::Auto
}

pub fn parse_bypass_sni_hosts(raw: &str) -> BTreeMap<String, Vec<IpAddr>> {
    let mut out = BTreeMap::new();
    let Ok(serde_json::Value::Object(map)) = serde_json::from_str::<serde_json::Value>(raw) else {
        return out;
    };
    for (host, val) in map {
        let host_norm = host.trim().to_ascii_lowercase();
        if host_norm.is_empty() {
            continue;
        }
        let mut ips = Vec::new();
        match val {
            serde_json::Value::String(s) => {
                for part in s.split([',', ';', ' ']) {
                    if let Ok(ip) = part.trim().parse::<IpAddr>() {
                        ips.push(ip);
                    }
                }
            }
            serde_json::Value::Array(arr) => {
                for item in arr {
                    if let Some(s) = item.as_str()
                        && let Ok(ip) = s.trim().parse::<IpAddr>()
                    {
                        ips.push(ip);
                    }
                }
            }
            _ => {}
        }
        if !ips.is_empty() {
            out.insert(host_norm, ips);
        }
    }
    out
}
