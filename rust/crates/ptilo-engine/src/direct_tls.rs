use std::collections::HashMap;
use std::net::IpAddr;
use std::path::Path;
use std::sync::Arc;
use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{Duration, Instant};

use ptilo_contracts::PtiloError;
use reqwest::header::{REFERER, USER_AGENT};
use serde_json::{Value, json};
use tokio::io::AsyncWriteExt;
use tokio::sync::RwLock;
use url::Url;

use crate::direct_config::{
    EffectiveNetworkConfig, IMAGE_HOST, ImageHostMode, PixivNetworkMode, PixivNetworkTarget,
    TransportStrategy, is_official_image_host, is_official_pixiv_host, rewrite_image_url,
};
use crate::direct_dns::{
    DirectDnsService, EchFrontResolver, OriginImageResolver, PixivDirectResolver,
};
use crate::direct_tuner::{AutoTuner, RouteTier, TransportFailureKind, classify_reqwest_error};
use crate::image_router::ImageHostRouter;

/// Overall per-image deadline (pixiv-shaft uses 30s for Cronet); caps Auto host × tier × IP walks.
const IMAGE_FETCH_DEADLINE_SECS: u64 = 25;

pub use crate::direct_tls_config::*;

type ClientCacheKey = (PixivNetworkTarget, String, bool, u64, u64);
type TierClientCacheKey = (
    PixivNetworkTarget,
    RouteTier,
    String,
    Option<IpAddr>,
    u64,
    u64,
);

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
            return self
                .client_for_legacy_plan(target, cfg, &plan.strategy, false)
                .await;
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
        // ref/pixez-flutter: DoH on the real image host, else single origin fallback.
        let image_origins: Vec<IpAddr> = if tier.uses_no_sni() && pinned_origin_ip.is_none() {
            {
                let ips = self.dns.resolve_image_origin_ips(IMAGE_HOST, cfg).await;
                crate::direct_origin_verify::keep_verified_origins(ips, cfg).await
            }
        } else {
            Vec::new()
        };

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
            &image_origins,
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

        if force_insecure_no_sni
            && target == PixivNetworkTarget::Image
            && cfg.allow_insecure_no_sni_image_tls
        {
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
        image_origins: &[IpAddr],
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
                    builder =
                        apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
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
                    builder =
                        apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
                }
            }
            RouteTier::NoSniOriginHttp1 | RouteTier::NoSniOriginInsecureHttp1 => {
                let verify_certs = tier == RouteTier::NoSniOriginHttp1;
                let tls = build_no_sni_tls_config_http1(verify_certs);
                let default_origins: Vec<IpAddr> = image_origins.to_vec();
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
                    builder =
                        apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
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
                    builder =
                        apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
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
                    builder =
                        apply_interface_binding(builder.no_proxy(), cfg.bind_interface.as_deref());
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
                let proxy =
                    reqwest::Proxy::all(proxy_url).map_err(|e| PtiloError::InvalidArgument {
                        message: format!("invalid proxy url {proxy_url}: {e}"),
                    })?;
                builder = builder.proxy(proxy);
                (
                    format!("Proxy ({proxy_url})"),
                    build_standard_tls_config(),
                    false,
                    false,
                )
            }
            TransportStrategy::AppApiReverseProxy => (
                "AppAPI Reverse Proxy".to_string(),
                build_standard_tls_config(),
                false,
                matches!(
                    cfg.desktop_proxy_type,
                    crate::direct_config::DesktopProxyType::Direct
                ),
            ),
            TransportStrategy::Standard => (
                "Standard HTTPS".to_string(),
                build_standard_tls_config(),
                cfg.use_secure_dns,
                (cfg.direct_connect && cfg.bypass_system_proxy)
                    || matches!(
                        cfg.desktop_proxy_type,
                        crate::direct_config::DesktopProxyType::Direct
                    ),
            ),
            TransportStrategy::EchDirect { .. } => {
                let bytes = ech_bytes.ok_or_else(|| PtiloError::Internal {
                    message: "missing ECH config bytes".into(),
                })?;
                let tls = build_ech_tls_config(bytes)?;
                let bypass = cfg.bypass_system_proxy;
                ("Rust TLS 1.3 · ECH".to_string(), tls, bypass, bypass)
            }
            TransportStrategy::NoSniVerified {
                allow_insecure_fallback,
            } => {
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
        // pixiv-shaft keeps a hard 30s Cronet deadline; without an overall cap the Auto host
        // walk × tier ladder × origin IPs can stack connect/read timeouts into minutes.
        match tokio::time::timeout(
            Duration::from_secs(IMAGE_FETCH_DEADLINE_SECS),
            self.fetch_image_bytes_inner(raw_url, cfg),
        )
        .await
        {
            Ok(res) => res,
            Err(_) => {
                eprintln!(
                    "[ptilo-image] deadline {IMAGE_FETCH_DEADLINE_SECS}s exceeded: {raw_url}"
                );
                Err(PtiloError::Internal {
                    message: format!("image fetch timed out after {IMAGE_FETCH_DEADLINE_SECS}s"),
                })
            }
        }
    }

    async fn fetch_image_bytes_inner(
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
                match self
                    .fetch_image_bytes_single_host(raw_url, &attempt_cfg)
                    .await
                {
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
                self.image_router
                    .record_success(cfg.image_host_mode, ms, bytes.len());
            }
            Err(err) => {
                let is_stall = err.to_string().to_ascii_lowercase().contains("timed out");
                self.image_router
                    .record_failure(cfg.image_host_mode, is_stall);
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
            let tiers = self
                .tuner
                .ordered_tiers(PixivNetworkTarget::Image, &cfg_for_url);
            // ref/pixez-flutter: DoH on the real image host, else single origin fallback.
            let default_origins: Vec<IpAddr> = self
                .dns
                .resolve_image_origin_ips(IMAGE_HOST, &cfg_for_url)
                .await;
            let default_origins =
                crate::direct_origin_verify::keep_verified_origins(default_origins, &cfg_for_url)
                    .await;
            let mut last_err_msg = String::new();

            for tier in tiers {
                if tier.uses_no_sni() {
                    use crate::direct_origin_race::{
                        ORIGIN_RACE_STAGGER, OriginAttempt, RaceOutcome, race_origins,
                    };
                    let candidate_ips = self.tuner.origin_book().order_ips(&default_origins);
                    // Staggered race (pipixiv RacingOriginDnsResolver / Happy Eyeballs): a stalled
                    // IP no longer burns the full connect timeout before the healthy one is tried.
                    let start = Instant::now();
                    let cfg_ref = &cfg_for_url;
                    let url_ref = &rewritten;
                    let send_ref = &send_once;
                    let outcome =
                        race_origins(candidate_ips, ORIGIN_RACE_STAGGER, |ip| async move {
                            let (client, label, _) = match self
                                .client_for_tier(PixivNetworkTarget::Image, tier, cfg_ref, Some(ip))
                                .await
                            {
                                Ok(v) => v,
                                Err(e) => return OriginAttempt::Failed(e.to_string()),
                            };
                            match send_ref(client, url_ref.clone()).await {
                                Ok(bytes) => OriginAttempt::Done((bytes, label)),
                                // 421 Misdirected: this origin IP doesn't serve the host; rotate.
                                Err(ImageFetchErr::Http(421)) => {
                                    OriginAttempt::Failed("HTTP 421".into())
                                }
                                Err(ImageFetchErr::Http(code)) if (400..500).contains(&code) => {
                                    OriginAttempt::Abort(format!("HTTP {code}"))
                                }
                                Err(err) => OriginAttempt::Failed(err.to_string()),
                            }
                        })
                        .await;
                    let failures = match outcome {
                        RaceOutcome::Won {
                            ip,
                            value: (bytes, label),
                            failures,
                        } => {
                            for (bad, _) in &failures {
                                self.tuner.origin_book().record_failure(*bad);
                            }
                            let ms = (start.elapsed().as_millis() as u64).max(1);
                            self.tuner.origin_book().record_success(ip);
                            self.tuner
                                .record_success(PixivNetworkTarget::Image, tier, ms);
                            return Ok((bytes, format!("{label} ({ip})")));
                        }
                        RaceOutcome::Aborted { ip, reason, .. } => {
                            eprintln!("[ptilo-image] {tier:?} {ip}: {reason} (abort)");
                            return Err(PtiloError::Internal {
                                message: format!("image fetch failed: {reason}"),
                            });
                        }
                        RaceOutcome::AllFailed(f) => f,
                    };
                    for (bad, reason) in &failures {
                        self.tuner.origin_book().record_failure(*bad);
                        eprintln!("[ptilo-image] {tier:?} {bad}: {reason}");
                        last_err_msg = format!("{bad}: {reason}");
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
                        self.tuner
                            .record_success(PixivNetworkTarget::Image, tier, ms);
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
                                    .client_for_tier(
                                        PixivNetworkTarget::Image,
                                        tier,
                                        &cfg_for_url,
                                        None,
                                    )
                                    .await
                                    && let Ok(bytes) = send_once(c2, rewritten.clone()).await
                                {
                                    let ms = (start.elapsed().as_millis() as u64).max(1);
                                    self.tuner
                                        .record_success(PixivNetworkTarget::Image, tier, ms);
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
                    let built = transport
                        .client_for_tier(target, tier, &cfg_clone, None)
                        .await;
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
                    // Must exceed the per-IP connect timeout (8s) so a stalled first edge IP
                    // can fail over to the next one before the probe is declared a timeout.
                    match tokio::time::timeout(Duration::from_secs(20), req.send()).await {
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
                                transport.tuner.record_failure(
                                    target,
                                    tier,
                                    false,
                                    Some(msg.clone()),
                                );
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
                            transport.tuner.record_failure(
                                target,
                                tier,
                                is_stall,
                                Some(msg.clone()),
                            );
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
        let mut file =
            tokio::fs::File::create(&part_path)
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
