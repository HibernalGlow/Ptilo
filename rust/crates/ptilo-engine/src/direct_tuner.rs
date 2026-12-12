//! Adaptive multi-strategy direct-connection auto-tuner for Pixiv.
//!
//! Synthesizes best practices from Parfait (attempt-first route ladder, ECH front
//! discovery, OriginBook IP rotation, transport failure classification), Pixiv-Shaft
//! (HTTP/1.1 isolation on No-SNI image origin), and PiPixiv (ECH key-rotation retry).
//!
//! For each `PixivNetworkTarget` (`AppApi`, `OAuth`, `Web`, `Image`), the tuner:
//! - Maintains EWMA latency, consecutive failures, and exponential cooldowns per `RouteTier`.
//! - Never routes `AppApi`/`OAuth` to Pixiv's `210.140.139.x` origin (which returns 403).
//! - Allows `Image` (`i.pximg.net` / `s.pximg.net`) to seamlessly compete and fail over
//!   between Cloudflare ECH fronts (`h2`), Pixiv Origin No-SNI (`http/1.1` + IP rotation),
//!   DoH Real-SNI, and Direct system routing.
//! - Classifies transport errors so delivery-proven failures (DNS/connect/reset/TLS)
//!   advance the ladder even for non-idempotent requests (e.g. OAuth token POST), while
//!   timeouts advance only for idempotent reads/downloads.

use std::collections::HashMap;
use std::error::Error as StdError;
use std::net::IpAddr;
use std::sync::RwLock;
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use crate::direct_config::{EffectiveNetworkConfig, PixivNetworkMode, PixivNetworkTarget};
use crate::direct_tls::{extract_ech_rejection, is_tls_error};

const EWMA_ALPHA: f64 = 0.35;
const BASE_COOLDOWN_MS: i64 = 30_000;
const MAX_COOLDOWN_MULTIPLIER: i64 = 4;
const FAILURE_PENALTY_MS: f64 = 2_500.0;
const COOLDOWN_PENALTY_MS: f64 = 35_000.0;
const STALL_THRESHOLD_MS: u64 = 4_000;
const STALL_PENALTY_MS: f64 = 1_200.0;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RouteTier {
    /// Rust TLS 1.3 + ECH via `cloudflare-ech.com` HTTPS RR `ipv4hint` anycast front IPs (H2).
    EchFront,
    /// Rust TLS 1.3 + ECH via `<host>.cdn.cloudflare.net` DoH-resolved Cloudflare edge IPs (H2).
    EchCdnAlias,
    /// Rust Verified No-SNI TLS over HTTP/1.1 to Pixiv's OriginBook (`210.140.139.129-138`).
    /// Strictly for `i.pximg.net` / `s.pximg.net` (prevents H2 single-connection stalls).
    NoSniOriginHttp1,
    /// Opt-in unverified No-SNI TLS over HTTP/1.1 (`allowInsecureNoSniImageTls`).
    NoSniOriginInsecureHttp1,
    /// Standard TLS with real SNI + DoH-resolved IP (works overseas or with transparent proxy).
    DohRealSni,
    /// Standard TLS + system DNS (zero overhead when VPN/global network is active).
    DirectSystem,
}

impl RouteTier {
    pub fn as_code(self) -> &'static str {
        match self {
            Self::EchFront => "ech_front",
            Self::EchCdnAlias => "ech_cdn_alias",
            Self::NoSniOriginHttp1 => "no_sni_origin_h1",
            Self::NoSniOriginInsecureHttp1 => "no_sni_origin_insecure_h1",
            Self::DohRealSni => "doh_real_sni",
            Self::DirectSystem => "direct_system",
        }
    }

    pub fn display_label(self) -> &'static str {
        match self {
            Self::EchFront => "Rust TLS 1.3 · ECH Front",
            Self::EchCdnAlias => "Rust TLS 1.3 · ECH CDN",
            Self::NoSniOriginHttp1 => "Rust TLS · No-SNI Origin (H1)",
            Self::NoSniOriginInsecureHttp1 => "Rust TLS · No-SNI Insecure (H1)",
            Self::DohRealSni => "Rust TLS · DoH Real-SNI",
            Self::DirectSystem => "Standard HTTPS",
        }
    }

    pub fn uses_ech(self) -> bool {
        matches!(self, Self::EchFront | Self::EchCdnAlias)
    }

    pub fn uses_no_sni(self) -> bool {
        matches!(
            self,
            Self::NoSniOriginHttp1 | Self::NoSniOriginInsecureHttp1
        )
    }
}

/// Classification of transport errors for safe ladder failover.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum TransportFailureKind {
    /// Server rejected ECH (key rotation); includes optional server-provided retry configs.
    EchRejected(Option<Vec<u8>>),
    /// Request provably never reached the HTTP layer (DNS, connect, reset, TLS handshake).
    /// Safe to fail over to the next `RouteTier` even for non-idempotent POST/OAuth requests.
    UnsentTransport,
    /// Request timed out; safe to fail over for idempotent GET/HEAD/Image fetches.
    Timeout,
    /// Other/application-level error (do not blindly fail over).
    Terminal,
}

pub fn classify_reqwest_error(err: &reqwest::Error) -> TransportFailureKind {
    if let Some(retry_configs) = extract_ech_rejection(err) {
        return TransportFailureKind::EchRejected(retry_configs);
    }
    if err.is_timeout() {
        return TransportFailureKind::Timeout;
    }
    if err.is_connect() || is_tls_error(err) {
        return TransportFailureKind::UnsentTransport;
    }
    if has_transport_reset_or_dns_io_error(err) {
        return TransportFailureKind::UnsentTransport;
    }
    TransportFailureKind::Terminal
}

pub fn is_failover_eligible(kind: &TransportFailureKind, idempotent: bool) -> bool {
    match kind {
        TransportFailureKind::UnsentTransport => true,
        TransportFailureKind::Timeout => idempotent,
        TransportFailureKind::EchRejected(_) | TransportFailureKind::Terminal => false,
    }
}

fn has_transport_reset_or_dns_io_error(err: &(dyn StdError + 'static)) -> bool {
    let mut cur: Option<&(dyn StdError + 'static)> = Some(err);
    while let Some(e) = cur {
        if let Some(io_err) = e.downcast_ref::<std::io::Error>() {
            use std::io::ErrorKind;
            if matches!(
                io_err.kind(),
                ErrorKind::ConnectionReset
                    | ErrorKind::ConnectionRefused
                    | ErrorKind::ConnectionAborted
                    | ErrorKind::NotConnected
                    | ErrorKind::BrokenPipe
                    | ErrorKind::UnexpectedEof
                    | ErrorKind::AddrNotAvailable
                    | ErrorKind::NetworkUnreachable
                    | ErrorKind::HostUnreachable
            ) {
                return true;
            }
        }
        let msg = e.to_string().to_ascii_lowercase();
        if msg.contains("dns error")
            || msg.contains("failed to lookup address")
            || msg.contains("connection reset")
            || msg.contains("unexpected eof")
            || msg.contains("handshake")
            || msg.contains("certificate")
        {
            return true;
        }
        cur = e.source();
    }
    false
}

#[derive(Debug, Clone)]
pub struct TierMetrics {
    pub tier: RouteTier,
    pub ewma_latency_ms: f64,
    pub success_count: u64,
    pub failure_count: u64,
    pub stall_count: u64,
    pub consecutive_failures: u32,
    pub cooldown_until_ms: i64,
    pub last_updated_ms: i64,
    pub last_error: Option<String>,
}

impl TierMetrics {
    fn new(tier: RouteTier, prior_ms: f64) -> Self {
        Self {
            tier,
            ewma_latency_ms: prior_ms,
            success_count: 0,
            failure_count: 0,
            stall_count: 0,
            consecutive_failures: 0,
            cooldown_until_ms: 0,
            last_updated_ms: 0,
            last_error: None,
        }
    }

    pub fn effective_score_ms(&self, now_ms: i64) -> f64 {
        let mut score = self.ewma_latency_ms;
        if self.cooldown_until_ms > now_ms {
            score += COOLDOWN_PENALTY_MS;
        }
        score += f64::from(self.consecutive_failures) * FAILURE_PENALTY_MS;
        let total = self.success_count + self.failure_count;
        if total > 0 {
            let stall_ratio = self.stall_count as f64 / total as f64;
            score += stall_ratio * STALL_PENALTY_MS;
        }
        score
    }
}

/// Health-tracked rotating origin IP pool for `i.pximg.net` / `s.pximg.net` No-SNI TLS.
pub struct OriginBook {
    cooldowns: RwLock<HashMap<IpAddr, (u32, i64)>>,
    preferred: RwLock<Option<IpAddr>>,
}

impl Default for OriginBook {
    fn default() -> Self {
        Self::new()
    }
}

impl OriginBook {
    pub fn new() -> Self {
        Self {
            cooldowns: RwLock::new(HashMap::new()),
            preferred: RwLock::new(None),
        }
    }

    /// Orders candidate origin IPs with the last-known-good IP first, then healthy IPs,
    /// then cooled-down IPs sorted by fewest consecutive failures.
    pub fn order_ips(&self, candidates: &[IpAddr]) -> Vec<IpAddr> {
        let now = now_unix_ms();
        let pref = *self.preferred.read().expect("origin preferred lock");
        let health = self.cooldowns.read().expect("origin cooldown lock");
        let mut scored: Vec<(usize, u8, u32, IpAddr)> = candidates
            .iter()
            .enumerate()
            .map(|(idx, &ip)| {
                let (fails, until) = health.get(&ip).copied().unwrap_or((0, 0));
                let in_cooldown = until > now;
                let bucket = if Some(ip) == pref && !in_cooldown {
                    0u8
                } else if !in_cooldown {
                    1u8
                } else {
                    2u8
                };
                (idx, bucket, fails, ip)
            })
            .collect();
        scored.sort_by_key(|&(idx, bucket, fails, _)| (bucket, fails, idx));
        scored.into_iter().map(|(_, _, _, ip)| ip).collect()
    }

    pub fn record_success(&self, ip: IpAddr) {
        *self.preferred.write().expect("origin preferred lock") = Some(ip);
        self.cooldowns
            .write()
            .expect("origin cooldown lock")
            .remove(&ip);
    }

    pub fn record_failure(&self, ip: IpAddr) {
        let now = now_unix_ms();
        {
            let mut pref = self.preferred.write().expect("origin preferred lock");
            if *pref == Some(ip) {
                *pref = None;
            }
        }
        let mut map = self.cooldowns.write().expect("origin cooldown lock");
        let entry = map.entry(ip).or_insert((0, 0));
        entry.0 = entry.0.saturating_add(1);
        let mult = i64::from(entry.0.min(MAX_COOLDOWN_MULTIPLIER as u32));
        entry.1 = now + BASE_COOLDOWN_MS * mult;
    }

    pub fn reset(&self) {
        *self.preferred.write().expect("origin preferred lock") = None;
        self.cooldowns
            .write()
            .expect("origin cooldown lock")
            .clear();
    }

    pub fn stats_json(&self) -> Value {
        let now = now_unix_ms();
        let pref = self
            .preferred
            .read()
            .expect("origin preferred lock")
            .map(|ip| ip.to_string());
        let health = self.cooldowns.read().expect("origin cooldown lock");
        let cooled: Vec<Value> = health
            .iter()
            .filter(|(_, (_, until))| *until > now)
            .map(|(ip, (fails, until))| {
                json!({
                    "ip": ip.to_string(),
                    "consecutiveFailures": fails,
                    "cooldownRemainingMs": (*until - now).max(0),
                })
            })
            .collect();
        json!({
            "preferredIp": pref,
            "cooledDownIps": cooled,
        })
    }
}

/// Per-target adaptive route ladder & EWMA latency/health scorer.
pub struct AutoTuner {
    metrics: RwLock<HashMap<(PixivNetworkTarget, RouteTier), TierMetrics>>,
    origin_book: OriginBook,
}

impl Default for AutoTuner {
    fn default() -> Self {
        Self::new()
    }
}

impl AutoTuner {
    pub fn new() -> Self {
        Self {
            metrics: RwLock::new(HashMap::new()),
            origin_book: OriginBook::new(),
        }
    }

    pub fn origin_book(&self) -> &OriginBook {
        &self.origin_book
    }

    /// Returns the allowed candidate tiers for `target` under `cfg`, sorted from
    /// best (lowest effective EWMA score) to worst.
    pub fn ordered_tiers(
        &self,
        target: PixivNetworkTarget,
        cfg: &EffectiveNetworkConfig,
    ) -> Vec<RouteTier> {
        // Fixed per-host routing (ported from pipixiv): no score ranking, no cooldown skipping.
        // Metrics are still recorded for diagnostics only.
        allowed_tiers_for(target, cfg)
    }

    pub fn best_tier(&self, target: PixivNetworkTarget, cfg: &EffectiveNetworkConfig) -> RouteTier {
        self.ordered_tiers(target, cfg)
            .into_iter()
            .next()
            .unwrap_or(RouteTier::DirectSystem)
    }

    pub fn record_success(&self, target: PixivNetworkTarget, tier: RouteTier, latency_ms: u64) {
        let now = now_unix_ms();
        let sample = latency_ms.max(1) as f64;
        let mut guard = self.metrics.write().expect("tuner metrics lock");
        let entry = guard
            .entry((target, tier))
            .or_insert_with(|| TierMetrics::new(tier, prior_latency_ms(target, tier)));
        if entry.success_count == 0 {
            entry.ewma_latency_ms = sample;
        } else {
            entry.ewma_latency_ms =
                EWMA_ALPHA * sample + (1.0 - EWMA_ALPHA) * entry.ewma_latency_ms;
        }
        entry.success_count += 1;
        entry.consecutive_failures = 0;
        entry.cooldown_until_ms = 0;
        entry.last_updated_ms = now;
        entry.last_error = None;
        if latency_ms >= STALL_THRESHOLD_MS {
            entry.stall_count += 1;
        }
    }

    pub fn record_failure(
        &self,
        target: PixivNetworkTarget,
        tier: RouteTier,
        is_stall: bool,
        reason: Option<String>,
    ) {
        let now = now_unix_ms();
        let mut guard = self.metrics.write().expect("tuner metrics lock");
        let entry = guard
            .entry((target, tier))
            .or_insert_with(|| TierMetrics::new(tier, prior_latency_ms(target, tier)));
        entry.failure_count += 1;
        entry.consecutive_failures = entry.consecutive_failures.saturating_add(1);
        if is_stall {
            entry.stall_count += 1;
        }
        let mult = i64::from(
            entry
                .consecutive_failures
                .min(MAX_COOLDOWN_MULTIPLIER as u32),
        );
        entry.cooldown_until_ms = now + BASE_COOLDOWN_MS * mult;
        entry.last_updated_ms = now;
        entry.last_error = reason;
    }

    /// Resets all cooldowns, EWMA scores, and OriginBook health (e.g. on Wi-Fi <-> 5G switch).
    pub fn reset(&self) {
        self.metrics.write().expect("tuner metrics lock").clear();
        self.origin_book.reset();
    }

    pub fn stats_json(&self, cfg: &EffectiveNetworkConfig) -> Value {
        let now = now_unix_ms();
        let guard = self.metrics.read().expect("tuner metrics lock");
        let targets = [
            PixivNetworkTarget::AppApi,
            PixivNetworkTarget::OAuth,
            PixivNetworkTarget::Web,
            PixivNetworkTarget::Image,
        ];
        let mut target_map = serde_json::Map::new();
        for target in targets {
            let ordered = self.ordered_tiers(target, cfg);
            let tiers: Vec<Value> = ordered
                .iter()
                .map(|&tier| {
                    if let Some(m) = guard.get(&(target, tier)) {
                        json!({
                            "tier": tier.as_code(),
                            "label": tier.display_label(),
                            "ewmaLatencyMs": m.ewma_latency_ms.round() as u64,
                            "effectiveScoreMs": m.effective_score_ms(now).round() as u64,
                            "successCount": m.success_count,
                            "failureCount": m.failure_count,
                            "stallCount": m.stall_count,
                            "consecutiveFailures": m.consecutive_failures,
                            "inCooldown": m.cooldown_until_ms > now,
                            "lastError": m.last_error,
                        })
                    } else {
                        let prior = prior_latency_ms(target, tier).round() as u64;
                        json!({
                            "tier": tier.as_code(),
                            "label": tier.display_label(),
                            "ewmaLatencyMs": prior,
                            "effectiveScoreMs": prior,
                            "successCount": 0,
                            "failureCount": 0,
                            "stallCount": 0,
                            "consecutiveFailures": 0,
                            "inCooldown": false,
                            "lastError": Value::Null,
                        })
                    }
                })
                .collect();
            let key = match target {
                PixivNetworkTarget::AppApi => "appApi",
                PixivNetworkTarget::OAuth => "oauth",
                PixivNetworkTarget::Web => "web",
                PixivNetworkTarget::Image => "image",
            };
            target_map.insert(
                key.to_string(),
                json!({
                    "bestTier": ordered.first().copied().unwrap_or(RouteTier::DirectSystem).as_code(),
                    "tiers": tiers,
                }),
            );
        }
        json!({
            "targets": target_map,
            "originBook": self.origin_book.stats_json(),
        })
    }
}

/// Computes the allowed `RouteTier` candidates for a given target & user config.
pub fn allowed_tiers_for(
    target: PixivNetworkTarget,
    cfg: &EffectiveNetworkConfig,
) -> Vec<RouteTier> {
    let mode = cfg.mode_for(target);
    if mode == PixivNetworkMode::Standard || (mode == PixivNetworkMode::Auto && !cfg.direct_connect)
    {
        return if cfg.use_secure_dns {
            vec![RouteTier::DirectSystem, RouteTier::DohRealSni]
        } else {
            vec![RouteTier::DirectSystem]
        };
    }

    // Fixed routes ported from pipixiv (OkHttpEch.kt) for every direct mode:
    // - API/OAuth: ECH via `<host>.cdn.cloudflare.net`, strict cert verification, no plaintext SNI.
    // - Images: No-SNI to origin IPs (verified first; insecure only if user opted in, as pixiv-shaft).
    // - Web: ECH front.
    if mode != PixivNetworkMode::Standard {
        return match target {
            // pixez-flutter forHost(NetworkMode.ech): requireEch, static edge IPs, webpki verify.
            PixivNetworkTarget::AppApi | PixivNetworkTarget::OAuth => vec![RouteTier::EchFront],
            // pixez-flutter compatible(): verifyCertificates=false, sni=false.
            // Then real-SNI with verified certs (Pansy/freepiv origins answer only with SNI).
            PixivNetworkTarget::Image => {
                vec![RouteTier::NoSniOriginInsecureHttp1, RouteTier::DohRealSni]
            }
            PixivNetworkTarget::Web => vec![RouteTier::EchFront],
        };
    }

    match mode {
        PixivNetworkMode::Enhanced => match target {
            PixivNetworkTarget::Image => vec![RouteTier::EchFront, RouteTier::EchCdnAlias],
            _ => vec![RouteTier::EchFront, RouteTier::EchCdnAlias],
        },
        PixivNetworkMode::Compatible => match target {
            PixivNetworkTarget::Image => {
                let mut v = vec![RouteTier::NoSniOriginHttp1];
                if cfg.allow_insecure_no_sni_image_tls {
                    v.push(RouteTier::NoSniOriginInsecureHttp1);
                }
                v.push(RouteTier::EchFront);
                v.push(RouteTier::DohRealSni);
                v.push(RouteTier::DirectSystem);
                v
            }
            _ => {
                let mut v = vec![RouteTier::EchFront, RouteTier::EchCdnAlias];
                if cfg.allow_insecure_no_sni_image_tls
                    && cfg.bypass_sni_hosts.contains_key(target.primary_host())
                {
                    v.insert(0, RouteTier::NoSniOriginInsecureHttp1);
                }
                v.push(RouteTier::DohRealSni);
                v.push(RouteTier::DirectSystem);
                v
            }
        },
        PixivNetworkMode::Auto | PixivNetworkMode::Quic => match target {
            PixivNetworkTarget::Image => {
                let mut v = vec![
                    RouteTier::EchFront,
                    RouteTier::NoSniOriginHttp1,
                    RouteTier::EchCdnAlias,
                    RouteTier::DohRealSni,
                    RouteTier::DirectSystem,
                ];
                if cfg.allow_insecure_no_sni_image_tls {
                    v.push(RouteTier::NoSniOriginInsecureHttp1);
                }
                v
            }
            // AppApi / OAuth / Web: NEVER route to 210.140.139.x origin (returns 403).
            PixivNetworkTarget::AppApi | PixivNetworkTarget::OAuth | PixivNetworkTarget::Web => {
                vec![
                    RouteTier::EchFront,
                    RouteTier::EchCdnAlias,
                    RouteTier::DohRealSni,
                    RouteTier::DirectSystem,
                ]
            }
        },
        PixivNetworkMode::Standard => vec![RouteTier::DirectSystem],
    }
}

fn prior_latency_ms(target: PixivNetworkTarget, tier: RouteTier) -> f64 {
    match (target, tier) {
        // For images, ECH Front (H2 multiplexing) and Origin No-SNI (H1) start nearly tied,
        // so real latency on the user's carrier immediately selects the true winner.
        (PixivNetworkTarget::Image, RouteTier::EchFront) => 160.0,
        (PixivNetworkTarget::Image, RouteTier::NoSniOriginHttp1) => 180.0,
        (PixivNetworkTarget::Image, RouteTier::EchCdnAlias) => 220.0,
        (PixivNetworkTarget::Image, RouteTier::DohRealSni) => 300.0,
        (PixivNetworkTarget::Image, RouteTier::DirectSystem) => 360.0,
        (PixivNetworkTarget::Image, RouteTier::NoSniOriginInsecureHttp1) => 450.0,
        // For API / OAuth / Web: ECH Front (via cloudflare-ech.com ipv4hint) leads,
        // followed by ECH CDN alias, then DoH Real-SNI, then DirectSystem.
        (_, RouteTier::EchFront) => 150.0,
        (_, RouteTier::EchCdnAlias) => 200.0,
        (_, RouteTier::DohRealSni) => 320.0,
        (_, RouteTier::DirectSystem) => 380.0,
        (_, RouteTier::NoSniOriginHttp1) => 420.0,
        (_, RouteTier::NoSniOriginInsecureHttp1) => 500.0,
    }
}

fn now_unix_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn api_ladder_never_includes_no_sni_origin_by_default() {
        let cfg = EffectiveNetworkConfig::default();
        let api_tiers = allowed_tiers_for(PixivNetworkTarget::AppApi, &cfg);
        // pixez-flutter routing: API/OAuth only use ECH via static edge IPs.
        assert_eq!(api_tiers, vec![RouteTier::EchFront]);
        assert!(!api_tiers.contains(&RouteTier::NoSniOriginHttp1));
    }

    #[test]
    fn image_route_is_fixed_no_sni_origin_and_ignores_failures() {
        let cfg = EffectiveNetworkConfig::default();
        let tuner = AutoTuner::new();
        assert_eq!(
            tuner.best_tier(PixivNetworkTarget::Image, &cfg),
            RouteTier::NoSniOriginInsecureHttp1
        );

        // Fixed routing: a recorded failure must NOT demote or cool down the route.
        tuner.record_failure(
            PixivNetworkTarget::Image,
            RouteTier::NoSniOriginInsecureHttp1,
            true,
            Some("probe timed out".into()),
        );
        assert_eq!(
            tuner.best_tier(PixivNetworkTarget::Image, &cfg),
            RouteTier::NoSniOriginInsecureHttp1
        );

        tuner.record_success(
            PixivNetworkTarget::Image,
            RouteTier::NoSniOriginInsecureHttp1,
            95,
        );
        assert_eq!(
            tuner.best_tier(PixivNetworkTarget::Image, &cfg),
            RouteTier::NoSniOriginInsecureHttp1
        );
    }

    #[test]
    fn origin_book_rotates_away_from_failed_ip_and_pins_healthy_ip() {
        let book = OriginBook::new();
        let ips: Vec<IpAddr> = vec![
            "210.140.139.133".parse().unwrap(),
            "210.140.139.134".parse().unwrap(),
            "210.140.139.135".parse().unwrap(),
        ];
        assert_eq!(book.order_ips(&ips)[0], ips[0]);

        book.record_failure(ips[0]);
        let after_fail = book.order_ips(&ips);
        assert_eq!(after_fail[0], ips[1]);
        assert_eq!(*after_fail.last().unwrap(), ips[0]);

        book.record_success(ips[2]);
        assert_eq!(book.order_ips(&ips)[0], ips[2]);
    }
}
