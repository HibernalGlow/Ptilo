use std::collections::HashMap;
use std::error::Error as StdError;
use std::net::IpAddr;
use std::path::Path;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, OnceLock};
use std::time::{Duration, Instant};

use ptilo_contracts::PtiloError;
use reqwest::header::{REFERER, USER_AGENT};
use rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
use rustls::client::{EchConfig, EchMode};
use rustls::crypto::CryptoProvider;
use rustls::crypto::aws_lc_rs::{default_provider, hpke::ALL_SUPPORTED_SUITES};
use rustls::internal::msgs::codec::Codec;
use rustls::pki_types::{CertificateDer, EchConfigListBytes, ServerName, UnixTime};
use rustls::{ClientConfig, DigitallySignedStruct, Error as TlsError, RootCertStore, SignatureScheme};
use serde_json::{Value, json};
use tokio::io::AsyncWriteExt;
use tokio::sync::RwLock;
use url::Url;

use crate::direct_config::{
    EffectiveNetworkConfig, ImageHostMode, PixivNetworkMode, PixivNetworkTarget, TransportStrategy,
    is_official_image_host, is_official_pixiv_host, rewrite_image_url,
};
use crate::direct_dns::{
    DirectDnsService, EchFrontResolver, FALLBACK_IMAGE_IPS, OriginImageResolver,
    PixivDirectResolver,
};
use crate::direct_tuner::{
    AutoTuner, RouteTier, TransportFailureKind, classify_reqwest_error,
};
use crate::image_router::ImageHostRouter;

pub const DEFAULT_PIXIV_UA: &str = "PixivAndroidApp/5.0.234 (Android 11; Pixel 5)";
pub const PIXIV_REFERER: &str = "https://app-api.pixiv.net/";

static WEB_ROOT_STORE: OnceLock<RootCertStore> = OnceLock::new();
static CRYPTO_PROVIDER: OnceLock<Arc<CryptoProvider>> = OnceLock::new();

pub fn crypto_provider() -> Arc<CryptoProvider> {
    Arc::clone(CRYPTO_PROVIDER.get_or_init(|| Arc::new(default_provider())))
}

pub fn webpki_root_store() -> RootCertStore {
    WEB_ROOT_STORE
        .get_or_init(|| {
            let mut store = RootCertStore::empty();
            for cert in webpki_root_certs::TLS_SERVER_ROOT_CERTS {
                let _ = store.add(cert.clone());
            }
            store
        })
        .clone()
}

pub fn build_standard_tls_config() -> ClientConfig {
    let mut tls = ClientConfig::builder_with_provider(crypto_provider())
        .with_safe_default_protocol_versions()
        .expect("default TLS protocol versions")
        .with_root_certificates(webpki_root_store())
        .with_no_client_auth();
    tls.alpn_protocols = vec![b"h2".to_vec(), b"http/1.1".to_vec()];
    tls
}

pub fn build_ech_tls_config(ech_config_list: &[u8]) -> Result<ClientConfig, PtiloError> {
    let ech_config = EchConfig::new(
        EchConfigListBytes::from(ech_config_list.to_vec()),
        ALL_SUPPORTED_SUITES,
    )
    .map_err(|e| PtiloError::Internal {
        message: format!("Invalid ECH config list: {e:?}"),
    })?;

    let mut tls = ClientConfig::builder_with_provider(crypto_provider())
        .with_ech(EchMode::Enable(ech_config))
        .map_err(|e| PtiloError::Internal {
            message: format!("Failed to configure rustls ECH mode: {e:?}"),
        })?
        .with_root_certificates(webpki_root_store())
        .with_no_client_auth();

    tls.enable_sni = true;
    tls.alpn_protocols = vec![b"h2".to_vec(), b"http/1.1".to_vec()];
    Ok(tls)
}

/// Builds a No-SNI TLS config pinned to HTTP/1.1 ALPN (Pixiv-Shaft strategy):
/// avoids single-connection HTTP/2 head-of-line stalls on Pixiv's `210.140.139.x` origin.
pub fn build_no_sni_tls_config_http1(verify_certs: bool) -> ClientConfig {
    let builder = ClientConfig::builder_with_provider(crypto_provider())
        .with_safe_default_protocol_versions()
        .expect("default TLS protocol versions");
    let mut tls = if verify_certs {
        builder
            .with_root_certificates(webpki_root_store())
            .with_no_client_auth()
    } else {
        builder
            .dangerous()
            .with_custom_certificate_verifier(Arc::new(NoVerifier))
            .with_no_client_auth()
    };
    tls.enable_sni = false;
    tls.alpn_protocols = vec![b"http/1.1".to_vec()];
    tls
}

pub fn build_no_sni_tls_config(verify_certs: bool) -> ClientConfig {
    build_no_sni_tls_config_http1(verify_certs)
}

/// Walks an error chain to detect `rustls::Error::ServerRejectedEncryptedClientHello`.
/// Returns `Some(Some(wire_bytes))` when the server provided retry configs, or `Some(None)`
/// when rejected without usable retry configs.
pub fn extract_ech_rejection(err: &(dyn StdError + 'static)) -> Option<Option<Vec<u8>>> {
    let mut cur: Option<&(dyn StdError + 'static)> = Some(err);
    while let Some(e) = cur {
        if let Some(tls_err) = downcast_tls_error(e)
            && let TlsError::PeerIncompatible(
                rustls::PeerIncompatible::ServerRejectedEncryptedClientHello(retry_configs),
            ) = tls_err
        {
            let encoded = retry_configs
                .as_ref()
                .filter(|list| !list.is_empty())
                .map(|list| list.get_encoding());
            return Some(encoded);
        }
        cur = e.source();
    }
    None
}

pub fn is_tls_error(err: &(dyn StdError + 'static)) -> bool {
    let mut cur: Option<&(dyn StdError + 'static)> = Some(err);
    while let Some(e) = cur {
        if downcast_tls_error(e).is_some() {
            return true;
        }
        cur = e.source();
    }
    false
}

fn downcast_tls_error<'a>(err: &'a (dyn StdError + 'static)) -> Option<&'a TlsError> {
    if let Some(tls) = err.downcast_ref::<TlsError>() {
        return Some(tls);
    }
    if let Some(io_err) = err.downcast_ref::<std::io::Error>()
        && let Some(inner) = io_err.get_ref()
    {
        return inner.downcast_ref::<TlsError>();
    }
    None
}

type ClientCacheKey = (PixivNetworkTarget, String, bool, u64, u64);
type TierClientCacheKey = (PixivNetworkTarget, RouteTier, String, Option<IpAddr>, u64, u64);

pub struct PixivDirectTransport {
    dns: Arc<DirectDnsService>,
    image_router: Arc<ImageHostRouter>,
    tuner: Arc<AutoTuner>,
    clients: RwLock<HashMap<ClientCacheKey, (reqwest::Client, String)>>,
    tier_clients: RwLock<HashMap<TierClientCacheKey, (reqwest::Client, String)>>,
    settings_version: AtomicU64,
}

impl Default for PixivDirectTransport {
    fn default() -> Self {
        Self::new()
    }
}

impl PixivDirectTransport {
    pub fn new() -> Self {
        Self {
            dns: Arc::new(DirectDnsService::new()),
            image_router: Arc::new(ImageHostRouter::new()),
            tuner: Arc::new(AutoTuner::new()),
            clients: RwLock::new(HashMap::new()),
            tier_clients: RwLock::new(HashMap::new()),
            settings_version: AtomicU64::new(1),
        }
    }

    pub fn dns(&self) -> &Arc<DirectDnsService> {
        &self.dns
    }

    pub fn image_router(&self) -> &Arc<ImageHostRouter> {
        &self.image_router
    }

    pub fn tuner(&self) -> &Arc<AutoTuner> {
        &self.tuner
    }

    pub fn ech_generation(&self) -> u64 {
        self.dns.ech_generation()
    }

    pub fn settings_version(&self) -> u64 {
        self.settings_version.load(Ordering::Acquire)
    }

    pub fn bump_settings_version(&self) {
        self.settings_version.fetch_add(1, Ordering::AcqRel);
        if let Ok(mut guard) = self.clients.try_write() {
            guard.clear();
        }
        if let Ok(mut guard) = self.tier_clients.try_write() {
            guard.clear();
        }
    }

    /// Call when the mobile device switches networks (Wi-Fi <-> 5G / VPN toggle).
    /// Clears stale DNS/ECH caches, resets route-tier cooldowns, and drops old sockets.
    pub async fn on_network_change(&self) {
        self.tuner.reset();
        self.dns.clear_caches().await;
        self.clients.write().await.clear();
        self.tier_clients.write().await.clear();
        self.settings_version.fetch_add(1, Ordering::AcqRel);
    }

    pub async fn handle_ech_rejection(&self, retry_configs: Option<Vec<u8>>) -> u64 {
        let generation = self.dns.invalidate_and_seed_ech(retry_configs).await;
        self.clients.write().await.clear();
        self.tier_clients.write().await.clear();
        generation
    }

    /// Returns a cached or newly built `reqwest::Client` for a specific `RouteTier`.
    pub async fn client_for_tier(
        &self,
        target: PixivNetworkTarget,
        tier: RouteTier,
        cfg: &EffectiveNetworkConfig,
        pinned_origin_ip: Option<IpAddr>,
    ) -> Result<(reqwest::Client, String, u64), PtiloError> {
        let plan = cfg.resolve_plan(target);
        if let TransportStrategy::Unavailable(reason) = &plan.strategy {
            return Err(PtiloError::Internal {
                message: reason.clone(),
            });
        }
        if matches!(
            plan.strategy,
            TransportStrategy::ExplicitProxy(_) | TransportStrategy::AppApiReverseProxy
        ) {
            return self.client_for_legacy_plan(target, cfg, &plan.strategy, false).await;
        }

        let mut ech_gen = 0u64;
        let mut ech_bytes: Option<Vec<u8>> = None;
        let mut front_ips: Vec<IpAddr> = Vec::new();
        if tier.uses_ech() {
            let (bytes, fronts, generation) = self.dns.get_ech_bundle(cfg).await?;
            ech_bytes = Some(bytes);
            front_ips = fronts;
            ech_gen = generation;
        }

        let sv = self.settings_version();
        let fp = cfg.fingerprint();
        let key = (target, tier, fp, pinned_origin_ip, sv, ech_gen);
        if let Some((client, label)) = self.tier_clients.read().await.get(&key).cloned() {
            return Ok((client, label, ech_gen));
        }

        let (client, label) = self.build_client_for_tier(
            target,
            tier,
            cfg,
            ech_bytes.as_deref(),
            &front_ips,
            pinned_origin_ip,
        )?;

        let mut cache = self.tier_clients.write().await;
        if cache.len() >= 48 {
            cache.clear();
        }
        cache.insert(key, (client.clone(), label.clone()));
        Ok((client, label, ech_gen))
    }

    /// Returns the best currently ranked client for `target` according to `AutoTuner`,
    /// falling back down the ladder if an ECH config lookup fails.
    pub async fn client_for_best_tier(
        &self,
        target: PixivNetworkTarget,
        cfg: &EffectiveNetworkConfig,
        force_insecure_no_sni: bool,
    ) -> Result<(reqwest::Client, String, u64, RouteTier), PtiloError> {
        let plan = cfg.resolve_plan(target);
        if let TransportStrategy::Unavailable(reason) = &plan.strategy {
            return Err(PtiloError::Internal {
                message: reason.clone(),
            });
        }
        if matches!(
            plan.strategy,
            TransportStrategy::ExplicitProxy(_) | TransportStrategy::AppApiReverseProxy
        ) {
            let (c, l, g) = self
                .client_for_legacy_plan(target, cfg, &plan.strategy, force_insecure_no_sni)
                .await?;
            return Ok((c, l, g, RouteTier::DirectSystem));
        }

        if force_insecure_no_sni && target == PixivNetworkTarget::Image && cfg.allow_insecure_no_sni_image_tls {
            let (c, l, g) = self
                .client_for_tier(target, RouteTier::NoSniOriginInsecureHttp1, cfg, None)
                .await?;
            return Ok((c, l, g, RouteTier::NoSniOriginInsecureHttp1));
        }

        let tiers = self.tuner.ordered_tiers(target, cfg);
        let mut last_err: Option<PtiloError> = None;
        for tier in tiers {
            match self.client_for_tier(target, tier, cfg, None).await {
                Ok((c, l, g)) => return Ok((c, l, g, tier)),
                Err(err) => {
                    self.tuner
                        .record_failure(target, tier, false, Some(err.to_string()));
                    last_err = Some(err);
                }
            }
        }
        Err(last_err.unwrap_or_else(|| PtiloError::Internal {
            message: format!("no usable transport tier available for {target:?}"),
        }))
    }

    pub async fn client_for(
        &self,
        target: PixivNetworkTarget,
        cfg: &EffectiveNetworkConfig,
        force_insecure_no_sni: bool,
    ) -> Result<(reqwest::Client, String, u64), PtiloError> {
        let (c, l, g, _) = self
            .client_for_best_tier(target, cfg, force_insecure_no_sni)
            .await?;
        Ok((c, l, g))
    }

    async fn client_for_legacy_plan(
        &self,
        target: PixivNetworkTarget,
        cfg: &EffectiveNetworkConfig,
        strategy: &TransportStrategy,
        force_insecure_no_sni: bool,
    ) -> Result<(reqwest::Client, String, u64), PtiloError> {
        let sv = self.settings_version();
        let fp = cfg.fingerprint();
        let key = (target, fp, force_insecure_no_sni, sv, 0u64);
        if let Some((client, label)) = self.clients.read().await.get(&key).cloned() {
            return Ok((client, label, 0));
        }
        let (client, label) =
            self.build_client_for_strategy(target, cfg, strategy, None, force_insecure_no_sni)?;
        let mut cache = self.clients.write().await;
        if cache.len() >= 32 {
            cache.clear();
        }
        cache.insert(key, (client.clone(), label.clone()));
        Ok((client, label, 0))
    }

    fn build_client_for_tier(
        &self,
        target: PixivNetworkTarget,
        tier: RouteTier,
        cfg: &EffectiveNetworkConfig,
        ech_bytes: Option<&[u8]>,
        front_ips: &[IpAddr],
        pinned_origin_ip: Option<IpAddr>,
    ) -> Result<(reqwest::Client, String), PtiloError> {
        let timeout_secs = match target {
            PixivNetworkTarget::Image => cfg.image_read_timeout_secs,
            _ => 30,
        };
        let mut builder = reqwest::Client::builder()
            .connect_timeout(Duration::from_secs(8))
            .timeout(Duration::from_secs(timeout_secs))
            .tcp_nodelay(true)
            .pool_max_idle_per_host(16)
            .pool_idle_timeout(Duration::from_secs(90))
            .user_agent(DEFAULT_PIXIV_UA);

        match tier {
            RouteTier::EchFront => {
                let bytes = ech_bytes.ok_or_else(|| PtiloError::Internal {
                    message: "missing ECH config bytes".into(),
                })?;
                let tls = build_ech_tls_config(bytes)?;
                builder = builder
                    .http2_adaptive_window(true)
                    .http2_keep_alive_interval(Some(Duration::from_secs(30)))
                    .tls_backend_preconfigured(tls)
                    .dns_resolver(Arc::new(EchFrontResolver::new(
                        Arc::clone(&self.dns),
                        cfg.clone(),
                        front_ips.to_vec(),
                    )));
                if cfg.bypass_system_proxy {
                    builder = apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
                }
            }
            RouteTier::EchCdnAlias => {
                let bytes = ech_bytes.ok_or_else(|| PtiloError::Internal {
                    message: "missing ECH config bytes".into(),
                })?;
                let tls = build_ech_tls_config(bytes)?;
                builder = builder
                    .http2_adaptive_window(true)
                    .http2_keep_alive_interval(Some(Duration::from_secs(30)))
                    .tls_backend_preconfigured(tls)
                    .dns_resolver(Arc::new(PixivDirectResolver::new(
                        Arc::clone(&self.dns),
                        cfg.clone(),
                    )));
                if cfg.bypass_system_proxy {
                    builder = apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
                }
            }
            RouteTier::NoSniOriginHttp1 | RouteTier::NoSniOriginInsecureHttp1 => {
                let verify_certs = tier == RouteTier::NoSniOriginHttp1;
                let tls = build_no_sni_tls_config_http1(verify_certs);
                let default_origins: Vec<IpAddr> = FALLBACK_IMAGE_IPS
                    .iter()
                    .filter_map(|s| s.parse().ok())
                    .collect();
                let origin_ips = if let Some(ip) = pinned_origin_ip {
                    vec![ip]
                } else {
                    self.tuner.origin_book().order_ips(&default_origins)
                };
                builder = builder
                    .http1_only()
                    .tls_backend_preconfigured(tls)
                    .dns_resolver(Arc::new(OriginImageResolver::new(
                        Arc::clone(&self.dns),
                        cfg.clone(),
                        origin_ips,
                    )));
                if cfg.bypass_system_proxy {
                    builder = apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
                }
            }
            RouteTier::DohRealSni => {
                let tls = build_standard_tls_config();
                builder = builder
                    .http2_adaptive_window(true)
                    .http2_keep_alive_interval(Some(Duration::from_secs(30)))
                    .tls_backend_preconfigured(tls)
                    .dns_resolver(Arc::new(PixivDirectResolver::new(
                        Arc::clone(&self.dns),
                        cfg.clone(),
                    )));
                if cfg.bypass_system_proxy {
                    builder = apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
                }
            }
            RouteTier::DirectSystem => {
                let tls = build_standard_tls_config();
                builder = builder
                    .http2_adaptive_window(true)
                    .http2_keep_alive_interval(Some(Duration::from_secs(30)))
                    .tls_backend_preconfigured(tls);
                if matches!(
                    cfg.desktop_proxy_type,
                    crate::direct_config::DesktopProxyType::Direct
                ) {
                    builder = apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
                }
            }
        }

        let client = builder.build().map_err(|e| PtiloError::Internal {
            message: format!("failed to build Rust tier client ({}): {e}", tier.as_code()),
        })?;
        Ok((client, tier.display_label().to_string()))
    }

    fn build_client_for_strategy(
        &self,
        target: PixivNetworkTarget,
        cfg: &EffectiveNetworkConfig,
        strategy: &TransportStrategy,
        ech_bytes: Option<&[u8]>,
        force_insecure_no_sni: bool,
    ) -> Result<(reqwest::Client, String), PtiloError> {
        let timeout_secs = match target {
            PixivNetworkTarget::Image => cfg.image_read_timeout_secs,
            _ => 30,
        };
        let mut builder = reqwest::Client::builder()
            .connect_timeout(Duration::from_secs(10))
            .timeout(Duration::from_secs(timeout_secs))
            .tcp_nodelay(true)
            .pool_max_idle_per_host(16)
            .pool_idle_timeout(Duration::from_secs(90))
            .http2_adaptive_window(true)
            .http2_keep_alive_interval(Some(Duration::from_secs(30)))
            .user_agent(DEFAULT_PIXIV_UA);

        let (label, tls_config, use_direct_dns, bypass_proxy) = match strategy {
            TransportStrategy::ExplicitProxy(proxy_url) => {
                let proxy = reqwest::Proxy::all(proxy_url).map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid proxy url {proxy_url}: {e}"),
                })?;
                builder = builder.proxy(proxy);
                (format!("Proxy ({proxy_url})"), build_standard_tls_config(), false, false)
            }
            TransportStrategy::AppApiReverseProxy => (
                "AppAPI Reverse Proxy".to_string(),
                build_standard_tls_config(),
                false,
                matches!(cfg.desktop_proxy_type, crate::direct_config::DesktopProxyType::Direct),
            ),
            TransportStrategy::Standard => (
                "Standard HTTPS".to_string(),
                build_standard_tls_config(),
                cfg.use_secure_dns,
                (cfg.direct_connect && cfg.bypass_system_proxy)
                    || matches!(cfg.desktop_proxy_type, crate::direct_config::DesktopProxyType::Direct),
            ),
            TransportStrategy::EchDirect { .. } => {
                let bytes = ech_bytes.ok_or_else(|| PtiloError::Internal {
                    message: "missing ECH config bytes".into(),
                })?;
                let tls = build_ech_tls_config(bytes)?;
                let bypass = cfg.bypass_system_proxy;
                ("Rust TLS 1.3 · ECH".to_string(), tls, bypass, bypass)
            }
            TransportStrategy::NoSniVerified { allow_insecure_fallback } => {
                let insecure = force_insecure_no_sni && *allow_insecure_fallback;
                let tls = build_no_sni_tls_config(!insecure);
                let lbl = if insecure {
                    "Rust TLS · No-SNI Insecure"
                } else {
                    "Rust TLS · No-SNI Verified"
                };
                let bypass = cfg.bypass_system_proxy;
                (lbl.to_string(), tls, bypass, bypass)
            }
            TransportStrategy::Unavailable(msg) => {
                return Err(PtiloError::Internal {
                    message: msg.clone(),
                });
            }
        };

        builder = builder.tls_backend_preconfigured(tls_config);

        if bypass_proxy {
            builder = builder.no_proxy();
            builder = apply_interface_binding(builder, cfg.bind_interface.as_deref());
        }
        if use_direct_dns {
            builder = builder.dns_resolver(Arc::new(PixivDirectResolver::new(
                Arc::clone(&self.dns),
                cfg.clone(),
            )));
        }

        let client = builder.build().map_err(|e| PtiloError::Internal {
            message: format!("failed to build Rust direct HTTP client: {e}"),
        })?;
        Ok((client, label))
    }

    /// Executes an image/ugoira GET fetch respecting `imageHostMode` (including Parfait-style
    /// `Auto` fastest-route selection & automatic failover), Verified No-SNI TLS,
    /// `imageLoadRetryOnStall`, and opt-in `allowInsecureNoSniImageTls`.
    pub async fn fetch_image_bytes(
        &self,
        raw_url: &str,
        cfg: &EffectiveNetworkConfig,
    ) -> Result<(Vec<u8>, String), PtiloError> {
        if cfg.image_host_mode == ImageHostMode::Auto {
            let candidates = self.image_router.ordered_candidates();
            let mut last_err: Option<PtiloError> = None;
            for mode in candidates {
                let mut attempt_cfg = cfg.clone();
                attempt_cfg.image_host_mode = mode;
                let start = std::time::Instant::now();
                match self.fetch_image_bytes_single_host(raw_url, &attempt_cfg).await {
                    Ok((bytes, label)) => {
                        let ms = (start.elapsed().as_millis() as u64).max(1);
                        self.image_router.record_success(mode, ms, bytes.len());
                        return Ok((bytes, format!("{label} [AUTO:{}]", mode.as_code())));
                    }
                    Err(err) => {
                        let is_stall = err.to_string().to_ascii_lowercase().contains("timed out");
                        self.image_router.record_failure(mode, is_stall);
                        last_err = Some(err);
                    }
                }
            }
            return Err(last_err.unwrap_or_else(|| PtiloError::Internal {
                message: "all auto image hosts failed".into(),
            }));
        }
        let start = std::time::Instant::now();
        let res = self.fetch_image_bytes_single_host(raw_url, cfg).await;
        match &res {
            Ok((bytes, _)) => {
                let ms = (start.elapsed().as_millis() as u64).max(1);
                self.image_router.record_success(cfg.image_host_mode, ms, bytes.len());
            }
            Err(err) => {
                let is_stall = err.to_string().to_ascii_lowercase().contains("timed out");
                self.image_router.record_failure(cfg.image_host_mode, is_stall);
            }
        }
        res
    }

    pub async fn fetch_image_bytes_single_host(
        &self,
        raw_url: &str,
        cfg: &EffectiveNetworkConfig,
    ) -> Result<(Vec<u8>, String), PtiloError> {
        let rewritten = rewrite_image_url(raw_url, cfg.image_host_mode, &cfg.custom_image_host);
        let parsed = Url::parse(rewritten.trim()).map_err(|e| PtiloError::InvalidArgument {
            message: format!("invalid image URL: {e}"),
        })?;
        let host = parsed.host_str().unwrap_or_default().to_ascii_lowercase();
        let is_official_img = is_official_image_host(&host);
        let target = if is_official_img {
            PixivNetworkTarget::Image
        } else {
            PixivNetworkTarget::Web
        };

        let mut cfg_for_url = cfg.clone();
        if !is_official_img && cfg.mode_for(PixivNetworkTarget::Web) != PixivNetworkMode::Enhanced {
            // Mirrors / custom reverse proxies / external Booru hosts do not require Pixiv ECH.
            if cfg.explicit_proxy_url().is_none() {
                cfg_for_url.web_mode = PixivNetworkMode::Standard;
            }
        }

        let send_referer = is_official_img || is_official_pixiv_host(&host);
        let send_once = |c: reqwest::Client, u: String| async move {
            let mut req = c.get(&u).header(USER_AGENT, DEFAULT_PIXIV_UA);
            if send_referer || u.contains("pixiv.") {
                req = req.header(REFERER, PIXIV_REFERER);
            }
            let resp = req.send().await?;
            let status = resp.status();
            if !status.is_success() {
                return Err(ImageFetchErr::Http(status.as_u16()));
            }
            let bytes = resp.bytes().await?;
            Ok::<Vec<u8>, ImageFetchErr>(bytes.to_vec())
        };

        // Official Pixiv image hosts walk the AutoTuner ladder (ECH Front <-> Origin No-SNI H1
        // with OriginBook IP rotation <-> ECH CDN <-> DoH Real-SNI <-> DirectSystem).
        if is_official_img && cfg_for_url.explicit_proxy_url().is_none() {
            let tiers = self.tuner.ordered_tiers(PixivNetworkTarget::Image, &cfg_for_url);
            let default_origins: Vec<IpAddr> = FALLBACK_IMAGE_IPS
                .iter()
                .filter_map(|s| s.parse().ok())
                .collect();
            let mut last_err_msg = String::new();

            for tier in tiers {
                if tier.uses_no_sni() {
                    let candidate_ips = self.tuner.origin_book().order_ips(&default_origins);
                    for origin_ip in candidate_ips.into_iter().take(2) {
                        let start = Instant::now();
                        let (client, label, _) = match self
                            .client_for_tier(PixivNetworkTarget::Image, tier, &cfg_for_url, Some(origin_ip))
                            .await
                        {
                            Ok(v) => v,
                            Err(e) => {
                                last_err_msg = e.to_string();
                                continue;
                            }
                        };
                        match send_once(client, rewritten.clone()).await {
                            Ok(bytes) => {
                                let ms = (start.elapsed().as_millis() as u64).max(1);
                                self.tuner.origin_book().record_success(origin_ip);
                                self.tuner.record_success(PixivNetworkTarget::Image, tier, ms);
                                return Ok((bytes, format!("{label} ({origin_ip})")));
                            }
                            Err(ImageFetchErr::Http(code)) if (400..500).contains(&code) => {
                                return Err(PtiloError::Internal {
                                    message: format!("image fetch failed: HTTP {code}"),
                                });
                            }
                            Err(err) => {
                                self.tuner.origin_book().record_failure(origin_ip);
                                last_err_msg = err.to_string();
                            }
                        }
                    }
                    self.tuner.record_failure(
                        PixivNetworkTarget::Image,
                        tier,
                        last_err_msg.to_ascii_lowercase().contains("timed out"),
                        Some(last_err_msg.clone()),
                    );
                    continue;
                }

                let start = Instant::now();
                let (client, label, _) = match self
                    .client_for_tier(PixivNetworkTarget::Image, tier, &cfg_for_url, None)
                    .await
                {
                    Ok(v) => v,
                    Err(e) => {
                        self.tuner.record_failure(
                            PixivNetworkTarget::Image,
                            tier,
                            false,
                            Some(e.to_string()),
                        );
                        last_err_msg = e.to_string();
                        continue;
                    }
                };

                match send_once(client, rewritten.clone()).await {
                    Ok(bytes) => {
                        let ms = (start.elapsed().as_millis() as u64).max(1);
                        self.tuner.record_success(PixivNetworkTarget::Image, tier, ms);
                        return Ok((bytes, label));
                    }
                    Err(ImageFetchErr::Http(code)) if (400..500).contains(&code) => {
                        return Err(PtiloError::Internal {
                            message: format!("image fetch failed: HTTP {code}"),
                        });
                    }
                    Err(ImageFetchErr::Reqwest(err)) => {
                        match classify_reqwest_error(&err) {
                            TransportFailureKind::EchRejected(retry_configs) => {
                                self.handle_ech_rejection(retry_configs).await;
                                if let Ok((c2, l2, _)) = self
                                    .client_for_tier(PixivNetworkTarget::Image, tier, &cfg_for_url, None)
                                    .await
                                    && let Ok(bytes) = send_once(c2, rewritten.clone()).await
                                {
                                    let ms = (start.elapsed().as_millis() as u64).max(1);
                                    self.tuner.record_success(PixivNetworkTarget::Image, tier, ms);
                                    return Ok((bytes, l2));
                                }
                                self.tuner.record_failure(
                                    PixivNetworkTarget::Image,
                                    tier,
                                    false,
                                    Some(err.to_string()),
                                );
                            }
                            TransportFailureKind::Timeout => {
                                self.tuner.record_failure(
                                    PixivNetworkTarget::Image,
                                    tier,
                                    true,
                                    Some(err.to_string()),
                                );
                            }
                            _ => {
                                self.tuner.record_failure(
                                    PixivNetworkTarget::Image,
                                    tier,
                                    false,
                                    Some(err.to_string()),
                                );
                            }
                        }
                        last_err_msg = err.to_string();
                    }
                    Err(err) => {
                        self.tuner.record_failure(
                            PixivNetworkTarget::Image,
                            tier,
                            false,
                            Some(err.to_string()),
                        );
                        last_err_msg = err.to_string();
                    }
                }
            }

            return Err(PtiloError::Internal {
                message: format!("image fetch failed across all direct tiers: {last_err_msg}"),
            });
        }

        let (client, label, _) = self.client_for(target, &cfg_for_url, false).await?;
        match send_once(client.clone(), rewritten.clone()).await {
            Ok(bytes) => Ok((bytes, label)),
            Err(ImageFetchErr::Reqwest(err)) if cfg.image_load_retry_on_stall => {
                match send_once(client, rewritten).await {
                    Ok(bytes) => Ok((bytes, label)),
                    Err(_) => Err(PtiloError::Internal {
                        message: format!("image fetch failed after retry: {err}"),
                    }),
                }
            }
            Err(err) => Err(PtiloError::Internal {
                message: format!("image fetch failed: {err}"),
            }),
        }
    }

    /// Actively probes candidate direct-connect tiers in parallel for `AppApi`, `OAuth`, and
    /// optionally `Image`, feeding real carrier latencies into `AutoTuner` so subsequent
    /// requests immediately lock onto the fastest working route.
    pub async fn auto_tune(
        self: &Arc<Self>,
        cfg: &EffectiveNetworkConfig,
        include_image_probe: bool,
    ) -> Value {
        let started = Instant::now();
        let mut targets = vec![
            (
                PixivNetworkTarget::AppApi,
                "https://app-api.pixiv.net/v1/walkthrough/illusts".to_string(),
            ),
            (
                PixivNetworkTarget::OAuth,
                "https://oauth.secure.pixiv.net/auth/token".to_string(),
            ),
        ];
        if include_image_probe {
            targets.push((
                PixivNetworkTarget::Image,
                "https://i.pximg.net/img-master/img/2023/01/01/00/00/00/104122245_p0_master1200.jpg"
                    .to_string(),
            ));
        }

        let mut join_set = tokio::task::JoinSet::new();
        for (target, probe_url) in targets {
            let tiers = self.tuner.ordered_tiers(target, cfg);
            for tier in tiers {
                let transport = Arc::clone(self);
                let cfg_clone = cfg.clone();
                let url_clone = probe_url.clone();
                join_set.spawn(async move {
                    let t0 = Instant::now();
                    let built = transport.client_for_tier(target, tier, &cfg_clone, None).await;
                    let (client, label, _) = match built {
                        Ok(v) => v,
                        Err(e) => {
                            let msg = e.to_string();
                            transport
                                .tuner
                                .record_failure(target, tier, false, Some(msg.clone()));
                            return json!({
                                "target": format!("{target:?}"),
                                "tier": tier.as_code(),
                                "label": tier.display_label(),
                                "ok": false,
                                "latencyMs": t0.elapsed().as_millis() as u64,
                                "error": msg,
                            });
                        }
                    };
                    let req = client
                        .head(&url_clone)
                        .header(USER_AGENT, DEFAULT_PIXIV_UA)
                        .header(REFERER, PIXIV_REFERER);
                    match tokio::time::timeout(Duration::from_secs(6), req.send()).await {
                        Ok(Ok(resp)) => {
                            let ms = (t0.elapsed().as_millis() as u64).max(1);
                            let status = resp.status().as_u16();
                            // Any non-5xx HTTP response proves DNS + TCP + TLS + HTTP reached Pixiv.
                            if status < 500 {
                                transport.tuner.record_success(target, tier, ms);
                                json!({
                                    "target": format!("{target:?}"),
                                    "tier": tier.as_code(),
                                    "label": label,
                                    "ok": true,
                                    "status": status,
                                    "latencyMs": ms,
                                })
                            } else {
                                let msg = format!("HTTP {status}");
                                transport
                                    .tuner
                                    .record_failure(target, tier, false, Some(msg.clone()));
                                json!({
                                    "target": format!("{target:?}"),
                                    "tier": tier.as_code(),
                                    "label": label,
                                    "ok": false,
                                    "status": status,
                                    "latencyMs": ms,
                                    "error": msg,
                                })
                            }
                        }
                        Ok(Err(err)) => {
                            let msg = err.to_string();
                            let is_stall = err.is_timeout();
                            transport
                                .tuner
                                .record_failure(target, tier, is_stall, Some(msg.clone()));
                            json!({
                                "target": format!("{target:?}"),
                                "tier": tier.as_code(),
                                "label": label,
                                "ok": false,
                                "latencyMs": t0.elapsed().as_millis() as u64,
                                "error": msg,
                            })
                        }
                        Err(_) => {
                            let msg = "probe timed out (6s)".to_string();
                            transport
                                .tuner
                                .record_failure(target, tier, true, Some(msg.clone()));
                            json!({
                                "target": format!("{target:?}"),
                                "tier": tier.as_code(),
                                "label": label,
                                "ok": false,
                                "latencyMs": t0.elapsed().as_millis() as u64,
                                "error": msg,
                            })
                        }
                    }
                });
            }
        }

        let mut probes = Vec::new();
        while let Some(res) = join_set.join_next().await {
            if let Ok(item) = res {
                probes.push(item);
            }
        }
        json!({
            "elapsedMs": started.elapsed().as_millis() as u64,
            "probes": probes,
            "tuner": self.tuner.stats_json(cfg),
        })
    }

    pub async fn download_image_to_path(
        &self,
        raw_url: &str,
        target_path: &Path,
        cfg: &EffectiveNetworkConfig,
    ) -> Result<(u64, String), PtiloError> {
        let (bytes, label) = self.fetch_image_bytes(raw_url, cfg).await?;
        if let Some(parent) = target_path.parent() {
            tokio::fs::create_dir_all(parent)
                .await
                .map_err(|e| PtiloError::Storage {
                    message: format!("failed to create dir: {e}"),
                })?;
        }
        let file_name = target_path
            .file_name()
            .and_then(|s| s.to_str())
            .unwrap_or("image.bin");
        let part_path = target_path.with_file_name(format!("{file_name}.part"));
        let mut file = tokio::fs::File::create(&part_path)
            .await
            .map_err(|e| PtiloError::Storage {
                message: format!("failed to create temp file: {e}"),
            })?;
        if let Err(e) = file.write_all(&bytes).await {
            let _ = tokio::fs::remove_file(&part_path).await;
            return Err(PtiloError::Storage {
                message: format!("failed to write image bytes: {e}"),
            });
        }
        file.flush().await.map_err(|e| PtiloError::Storage {
            message: format!("failed to flush image file: {e}"),
        })?;
        drop(file);
        if target_path.exists() {
            let _ = tokio::fs::remove_file(target_path).await;
        }
        tokio::fs::rename(&part_path, target_path)
            .await
            .map_err(|e| PtiloError::Storage {
                message: format!("failed to commit image file: {e}"),
            })?;
        Ok((bytes.len() as u64, label))
    }
}

enum ImageFetchErr {
    Http(u16),
    Reqwest(reqwest::Error),
}

impl From<reqwest::Error> for ImageFetchErr {
    fn from(value: reqwest::Error) -> Self {
        Self::Reqwest(value)
    }
}

impl std::fmt::Display for ImageFetchErr {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Self::Http(code) => write!(f, "HTTP {code}"),
            Self::Reqwest(e) => write!(f, "{e}"),
        }
    }
}

fn apply_interface_binding(
    builder: reqwest::ClientBuilder,
    bind_interface: Option<&str>,
) -> reqwest::ClientBuilder {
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
        return builder.interface(iface);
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
    builder
}

#[derive(Debug)]
struct NoVerifier;

impl ServerCertVerifier for NoVerifier {
    fn verify_server_cert(
        &self,
        _end_entity: &CertificateDer<'_>,
        _intermediates: &[CertificateDer<'_>],
        _server_name: &ServerName<'_>,
        _ocsp_response: &[u8],
        _now: UnixTime,
    ) -> Result<ServerCertVerified, TlsError> {
        Ok(ServerCertVerified::assertion())
    }

    fn verify_tls12_signature(
        &self,
        _message: &[u8],
        _cert: &CertificateDer<'_>,
        _dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, TlsError> {
        Ok(HandshakeSignatureValid::assertion())
    }

    fn verify_tls13_signature(
        &self,
        _message: &[u8],
        _cert: &CertificateDer<'_>,
        _dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, TlsError> {
        Ok(HandshakeSignatureValid::assertion())
    }

    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        vec![
            SignatureScheme::RSA_PKCS1_SHA1,
            SignatureScheme::ECDSA_SHA1_Legacy,
            SignatureScheme::RSA_PKCS1_SHA256,
            SignatureScheme::ECDSA_NISTP256_SHA256,
            SignatureScheme::RSA_PKCS1_SHA384,
            SignatureScheme::ECDSA_NISTP384_SHA384,
            SignatureScheme::RSA_PKCS1_SHA512,
            SignatureScheme::ECDSA_NISTP521_SHA512,
            SignatureScheme::RSA_PSS_SHA256,
            SignatureScheme::RSA_PSS_SHA384,
            SignatureScheme::RSA_PSS_SHA512,
            SignatureScheme::ED25519,
            SignatureScheme::ED448,
        ]
    }
}
