//! Parfait-style automatic image host racing & EWMA latency/stall scoring router.
//!
//! Tracks per-route health across the official Pixiv image host (`i.pximg.net`)
//! and public mirrors (`i.pixiv.re`, `i.pixiv.nl`, `i.pixiv.cat`), selecting the
//! fastest healthy route in `ImageHostMode::Auto` and automatically failing over
//! when a route stalls or errors.

use std::collections::HashMap;
use std::sync::RwLock;
use std::time::{Instant, SystemTime, UNIX_EPOCH};

use futures_util::future::join_all;
use serde_json::{Value, json};

use crate::direct_config::{EffectiveNetworkConfig, ImageHostMode};
use crate::direct_tls::PixivDirectTransport;
use crate::network_diag::format_speed_text;

pub const AUTO_IMAGE_CANDIDATES: [ImageHostMode; 4] = [
    ImageHostMode::Pixiv,
    ImageHostMode::PixivRe,
    ImageHostMode::PixivNl,
    ImageHostMode::PixivCat,
];

const EWMA_ALPHA: f64 = 0.35;
const FAILURE_COOLDOWN_MS: i64 = 45_000;
const STALL_PENALTY_MS: f64 = 1_200.0;
const FAILURE_PENALTY_MS: f64 = 2_500.0;

#[derive(Debug, Clone)]
pub struct RouteMetrics {
    pub mode: ImageHostMode,
    pub ewma_latency_ms: f64,
    pub success_count: u64,
    pub failure_count: u64,
    pub stall_count: u64,
    pub consecutive_failures: u32,
    pub last_throughput_bps: u64,
    pub cooldown_until_ms: i64,
    pub last_updated_ms: i64,
}

impl RouteMetrics {
    fn new(mode: ImageHostMode, prior_latency_ms: f64) -> Self {
        Self {
            mode,
            ewma_latency_ms: prior_latency_ms,
            success_count: 0,
            failure_count: 0,
            stall_count: 0,
            consecutive_failures: 0,
            last_throughput_bps: 0,
            cooldown_until_ms: 0,
            last_updated_ms: 0,
        }
    }

    pub fn effective_score_ms(&self, now_ms: i64) -> f64 {
        let mut score = self.ewma_latency_ms;
        if self.cooldown_until_ms > now_ms {
            score += 30_000.0;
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

pub struct ImageHostRouter {
    routes: RwLock<HashMap<ImageHostMode, RouteMetrics>>,
}

impl Default for ImageHostRouter {
    fn default() -> Self {
        Self::new()
    }
}

impl ImageHostRouter {
    pub fn new() -> Self {
        let mut map = HashMap::new();
        // Official host gets a slight initial preference before racing.
        map.insert(
            ImageHostMode::Pixiv,
            RouteMetrics::new(ImageHostMode::Pixiv, 180.0),
        );
        map.insert(
            ImageHostMode::PixivRe,
            RouteMetrics::new(ImageHostMode::PixivRe, 220.0),
        );
        map.insert(
            ImageHostMode::PixivNl,
            RouteMetrics::new(ImageHostMode::PixivNl, 250.0),
        );
        map.insert(
            ImageHostMode::PixivCat,
            RouteMetrics::new(ImageHostMode::PixivCat, 280.0),
        );
        Self {
            routes: RwLock::new(map),
        }
    }

    /// Returns candidate image hosts sorted from best (lowest effective score) to worst.
    pub fn ordered_candidates(&self) -> Vec<ImageHostMode> {
        let now = now_unix_ms();
        let guard = self.routes.read().expect("image router lock");
        // Bucket 0: proven (has successes, not cooling down); 1: never sampled; 2: failing.
        // Prior latencies of unsampled mirrors must not outrank a measured working route —
        // otherwise a slow-but-working official origin loses to dead mirrors on every image.
        let mut list: Vec<(ImageHostMode, u8, f64)> = AUTO_IMAGE_CANDIDATES
            .iter()
            .map(|&mode| match guard.get(&mode) {
                Some(m) => {
                    let bucket = if m.cooldown_until_ms > now || m.consecutive_failures > 0 {
                        2
                    } else if m.success_count > 0 {
                        0
                    } else {
                        1
                    };
                    (mode, bucket, m.effective_score_ms(now))
                }
                None => (mode, 1, 500.0),
            })
            .collect();
        list.sort_by(|a, b| a.1.cmp(&b.1).then(a.2.total_cmp(&b.2)));
        list.into_iter().map(|(m, _, _)| m).collect()
    }

    pub fn best_candidate(&self) -> ImageHostMode {
        self.ordered_candidates()
            .into_iter()
            .next()
            .unwrap_or(ImageHostMode::Pixiv)
    }

    pub fn record_success(&self, mode: ImageHostMode, latency_ms: u64, bytes: usize) {
        if !AUTO_IMAGE_CANDIDATES.contains(&mode) {
            return;
        }
        let now = now_unix_ms();
        let mut guard = self.routes.write().expect("image router lock");
        let entry = guard
            .entry(mode)
            .or_insert_with(|| RouteMetrics::new(mode, latency_ms as f64));
        let sample = (latency_ms.max(1)) as f64;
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
        if latency_ms > 0 {
            entry.last_throughput_bps = ((bytes as u128 * 1000) / u128::from(latency_ms)) as u64;
        }
        if latency_ms >= 4_000 {
            entry.stall_count += 1;
        }
    }

    pub fn record_failure(&self, mode: ImageHostMode, is_stall: bool) {
        if !AUTO_IMAGE_CANDIDATES.contains(&mode) {
            return;
        }
        let now = now_unix_ms();
        let mut guard = self.routes.write().expect("image router lock");
        let entry = guard
            .entry(mode)
            .or_insert_with(|| RouteMetrics::new(mode, 1_500.0));
        entry.failure_count += 1;
        entry.consecutive_failures = entry.consecutive_failures.saturating_add(1);
        if is_stall {
            entry.stall_count += 1;
        }
        let backoff = FAILURE_COOLDOWN_MS * i64::from(entry.consecutive_failures.min(4));
        entry.cooldown_until_ms = now + backoff;
        entry.last_updated_ms = now;
    }

    pub fn stats_json(&self) -> Value {
        let now = now_unix_ms();
        let ordered = self.ordered_candidates();
        let guard = self.routes.read().expect("image router lock");
        let routes: Vec<Value> = ordered
            .iter()
            .filter_map(|mode| guard.get(mode))
            .map(|m| {
                json!({
                    "mode": m.mode.as_code(),
                    "ewmaLatencyMs": m.ewma_latency_ms.round() as u64,
                    "effectiveScoreMs": m.effective_score_ms(now).round() as u64,
                    "successCount": m.success_count,
                    "failureCount": m.failure_count,
                    "stallCount": m.stall_count,
                    "consecutiveFailures": m.consecutive_failures,
                    "inCooldown": m.cooldown_until_ms > now,
                    "lastThroughputBps": m.last_throughput_bps,
                })
            })
            .collect();
        json!({
            "bestMode": ordered.first().copied().unwrap_or(ImageHostMode::Pixiv).as_code(),
            "routes": routes,
        })
    }

    /// Races all 4 candidate image hosts in parallel against a sample URL and updates EWMA scores.
    pub async fn race_candidates(
        &self,
        transport: &PixivDirectTransport,
        base_cfg: &EffectiveNetworkConfig,
        sample_url: &str,
    ) -> Value {
        let probes = AUTO_IMAGE_CANDIDATES.iter().map(|&mode| {
            let mut cfg = base_cfg.clone();
            cfg.image_host_mode = mode;
            cfg.image_read_timeout_secs = cfg.image_read_timeout_secs.min(10);
            cfg.image_load_retry_on_stall = false;
            let url = sample_url.to_string();
            async move {
                let start = Instant::now();
                match transport.fetch_image_bytes_single_host(&url, &cfg).await {
                    Ok((bytes, label)) => {
                        let ms = (start.elapsed().as_millis() as u64).max(1);
                        self.record_success(mode, ms, bytes.len());
                        json!({
                            "mode": mode.as_code(),
                            "ok": true,
                            "latencyMs": ms,
                            "sizeBytes": bytes.len(),
                            "speed": format_speed_text(bytes.len(), ms),
                            "transport": label,
                        })
                    }
                    Err(err) => {
                        let ms = start.elapsed().as_millis() as u64;
                        let is_stall = err.to_string().to_ascii_lowercase().contains("timed out");
                        self.record_failure(mode, is_stall);
                        json!({
                            "mode": mode.as_code(),
                            "ok": false,
                            "latencyMs": ms,
                            "error": err.to_string(),
                        })
                    }
                }
            }
        });
        let results = join_all(probes).await;
        json!({
            "sampleUrl": sample_url,
            "bestMode": self.best_candidate().as_code(),
            "results": results,
            "stats": self.stats_json(),
        })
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
    fn router_prefers_faster_route_and_penalizes_failures() {
        let router = ImageHostRouter::new();
        router.record_success(ImageHostMode::Pixiv, 420, 40_000);
        router.record_success(ImageHostMode::PixivRe, 95, 40_000);
        router.record_success(ImageHostMode::PixivNl, 160, 40_000);
        assert_eq!(router.best_candidate(), ImageHostMode::PixivRe);

        router.record_failure(ImageHostMode::PixivRe, true);
        assert_eq!(router.best_candidate(), ImageHostMode::PixivNl);
    }

    #[test]
    fn proven_slow_route_outranks_unsampled_mirrors() {
        let router = ImageHostRouter::new();
        // Slow-but-working official origin (≈8.6s No-SNI) vs. mirrors with only prior latencies.
        router.record_success(ImageHostMode::Pixiv, 8_600, 40_000);
        let order = router.ordered_candidates();
        assert_eq!(order[0], ImageHostMode::Pixiv);

        // Once the official route fails, unsampled mirrors are tried before it again.
        router.record_failure(ImageHostMode::Pixiv, true);
        let order = router.ordered_candidates();
        assert_eq!(order.last().copied(), Some(ImageHostMode::Pixiv));
        assert_ne!(order[0], ImageHostMode::Pixiv);
    }
}
