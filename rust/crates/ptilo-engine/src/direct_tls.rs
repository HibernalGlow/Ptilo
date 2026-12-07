use std::collections::HashMap;
use std::error::Error as StdError;
use std::path::Path;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, OnceLock};
use std::time::Duration;

use ptilo_contracts::PtiloError;
use reqwest::header::{REFERER, USER_AGENT};
use rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
use rustls::client::{EchConfig, EchMode};
use rustls::crypto::CryptoProvider;
use rustls::crypto::aws_lc_rs::{default_provider, hpke::ALL_SUPPORTED_SUITES};
use rustls::internal::msgs::codec::Codec;
use rustls::pki_types::{CertificateDer, EchConfigListBytes, ServerName, UnixTime};
use rustls::{ClientConfig, DigitallySignedStruct, Error as TlsError, RootCertStore, SignatureScheme};
use tokio::io::AsyncWriteExt;
use tokio::sync::RwLock;
use url::Url;

use crate::direct_config::{
    EffectiveNetworkConfig, ImageHostMode, PixivNetworkMode, PixivNetworkTarget, TransportStrategy,
    is_official_image_host, is_official_pixiv_host, rewrite_image_url,
};
use crate::direct_dns::{DirectDnsService, PixivDirectResolver};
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

pub fn build_no_sni_tls_config(verify_certs: bool) -> ClientConfig {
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
    tls.alpn_protocols = vec![b"h2".to_vec(), b"http/1.1".to_vec()];
    tls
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

pub struct PixivDirectTransport {
    dns: Arc<DirectDnsService>,
    image_router: Arc<ImageHostRouter>,
    clients: RwLock<HashMap<ClientCacheKey, (reqwest::Client, String)>>,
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
            clients: RwLock::new(HashMap::new()),
            settings_version: AtomicU64::new(1),
        }
    }

    pub fn dns(&self) -> &Arc<DirectDnsService> {
        &self.dns
    }

    pub fn image_router(&self) -> &Arc<ImageHostRouter> {
        &self.image_router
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
    }

    pub async fn handle_ech_rejection(&self, retry_configs: Option<Vec<u8>>) -> u64 {
        let generation = self.dns.invalidate_and_seed_ech(retry_configs).await;
        self.clients.write().await.clear();
        generation
    }

    pub async fn client_for(
        &self,
        target: PixivNetworkTarget,
        cfg: &EffectiveNetworkConfig,
        force_insecure_no_sni: bool,
    ) -> Result<(reqwest::Client, String, u64), PtiloError> {
        let plan = cfg.resolve_plan(target);
        if let TransportStrategy::Unavailable(reason) = &plan.strategy {
            return Err(PtiloError::Internal {
                message: reason.clone(),
            });
        }

        let mut ech_gen = 0u64;
        let mut ech_bytes: Option<Vec<u8>> = None;
        let mut effective_strategy = plan.strategy.clone();

        if let TransportStrategy::EchDirect { strict } = &plan.strategy {
            match self.dns.get_ech_config(cfg).await {
                Ok((bytes, generation)) => {
                    ech_bytes = Some(bytes);
                    ech_gen = generation;
                }
                Err(err) => {
                    if *strict || matches!(target, PixivNetworkTarget::AppApi | PixivNetworkTarget::OAuth) {
                        return Err(err);
                    }
                    // Web in non-strict mode falls back to Standard TLS with direct DoH DNS.
                    effective_strategy = TransportStrategy::Standard;
                }
            }
        }

        let sv = self.settings_version();
        let fp = cfg.fingerprint();
        let key = (target, fp, force_insecure_no_sni, sv, ech_gen);
        if let Some((client, label)) = self.clients.read().await.get(&key).cloned() {
            return Ok((client, label, ech_gen));
        }

        let (client, label) = self.build_client_for_strategy(
            target,
            cfg,
            &effective_strategy,
            ech_bytes.as_deref(),
            force_insecure_no_sni,
        )?;

        let mut cache = self.clients.write().await;
        if cache.len() >= 32 {
            cache.clear();
        }
        cache.insert(key, (client.clone(), label.clone()));
        Ok((client, label, ech_gen))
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

        let (client, label, _) = self.client_for(target, &cfg_for_url, false).await?;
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

        match send_once(client.clone(), rewritten.clone()).await {
            Ok(bytes) => Ok((bytes, label)),
            Err(ImageFetchErr::Reqwest(err))
                if is_official_img
                    && cfg.allow_insecure_no_sni_image_tls
                    && is_tls_error(&err) =>
            {
                let (fallback_client, fb_label, _) = self.client_for(target, &cfg_for_url, true).await?;
                match send_once(fallback_client, rewritten).await {
                    Ok(bytes) => Ok((bytes, fb_label)),
                    Err(e2) => Err(PtiloError::Internal {
                        message: format!("image fetch failed (insecure fallback): {e2}"),
                    }),
                }
            }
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
