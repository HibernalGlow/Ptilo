//! Keep cold DoH and origin verification off the visible image path.
use std::net::IpAddr;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use reqwest::header::{REFERER, USER_AGENT};
use tokio::task::JoinHandle;

use super::{DEFAULT_PIXIV_UA, PIXIV_REFERER, PixivDirectTransport};

use crate::direct_config::{EffectiveNetworkConfig, IMAGE_HOST, PixivNetworkTarget};
use crate::direct_dns::{DirectDnsService, FALLBACK_IMAGE_IPS};
use crate::direct_origin_race::{ORIGIN_RACE_STAGGER, OriginAttempt, RaceOutcome, race_origins};
use crate::direct_origin_verify::keep_verified_origins;
use crate::direct_tuner::RouteTier;
use ptilo_contracts::PtiloError;
use std::sync::atomic::{AtomicU64, Ordering};

/// All hosts and retries share one startup budget. Only bytes from the selected
/// response extend it, up to an absolute bound even for a trickling peer.
pub(super) struct ImageDeadline {
    start: tokio::time::Instant,
    idle: Duration,
    limit_ms: AtomicU64,
}

impl ImageDeadline {
    pub(super) fn new(cfg: &EffectiveNetworkConfig) -> Self {
        Self {
            start: tokio::time::Instant::now(),
            idle: Duration::from_secs(cfg.image_read_timeout_secs),
            limit_ms: AtomicU64::new(25_000),
        }
    }

    fn advance(&self, elapsed: Duration) {
        let next = (elapsed + self.idle).as_millis().min(120_000) as u64;
        self.limit_ms.fetch_max(next, Ordering::Relaxed);
    }

    pub(super) async fn run<T>(
        &self,
        work: impl Future<Output = Result<T, PtiloError>>,
    ) -> Result<T, PtiloError> {
        tokio::pin!(work);
        loop {
            let ms = self.limit_ms.load(Ordering::Relaxed);
            if let Ok(result) =
                tokio::time::timeout_at(self.start + Duration::from_millis(ms), &mut work).await
            {
                return result;
            }
            if ms == self.limit_ms.load(Ordering::Relaxed) {
                return Err(PtiloError::Internal {
                    message: format!("image fetch timed out after {}s", ms / 1000),
                });
            }
        }
    }
}

#[derive(Default)]
pub(super) struct OriginCache(Mutex<Option<Entry>>);

struct Entry {
    key: String,
    ips: Arc<Mutex<Vec<IpAddr>>>,
    started: Instant,
    refresh: JoinHandle<()>,
}

impl Drop for Entry {
    fn drop(&mut self) {
        self.refresh.abort();
    }
}

impl OriginCache {
    pub(super) fn clear(&self) {
        self.0.lock().unwrap().take();
    }

    pub(super) fn candidates(
        &self,
        dns: &Arc<DirectDnsService>,
        cfg: &EffectiveNetworkConfig,
    ) -> Vec<IpAddr> {
        if let Some(custom) = cfg
            .bypass_sni_hosts
            .get(IMAGE_HOST)
            .filter(|ips| !ips.is_empty())
        {
            return custom.clone();
        }
        let dns = dns.clone();
        let cfg = cfg.clone();
        self.get_or_refresh(cfg.fingerprint(), async move {
            let ips = dns.resolve_image_origin_ips(IMAGE_HOST, &cfg).await;
            keep_verified_origins(ips, &cfg).await
        })
    }

    fn get_or_refresh(
        &self,
        key: String,
        lookup: impl Future<Output = Vec<IpAddr>> + Send + 'static,
    ) -> Vec<IpAddr> {
        let mut slot = self.0.lock().unwrap();
        let current = slot.as_ref().filter(|entry| entry.key == key);
        let ips = current
            .map(|entry| entry.ips.lock().unwrap().clone())
            .unwrap_or_else(|| {
                FALLBACK_IMAGE_IPS
                    .iter()
                    .filter_map(|ip| ip.parse().ok())
                    .collect()
            });
        if current.is_none_or(|entry| {
            entry.refresh.is_finished() && entry.started.elapsed() >= Duration::from_secs(60)
        }) {
            let updated = Arc::new(Mutex::new(ips.clone()));
            let output = updated.clone();
            *slot = Some(Entry {
                key,
                ips: updated,
                started: Instant::now(),
                refresh: tokio::spawn(async move {
                    let mut verified = lookup.await;
                    for ip in FALLBACK_IMAGE_IPS.iter().filter_map(|ip| ip.parse().ok()) {
                        if !verified.contains(&ip) {
                            verified.push(ip);
                        }
                    }
                    *output.lock().unwrap() = verified;
                }),
            });
        }
        ips
    }
}

pub(super) enum OriginResult {
    Image(Vec<u8>, String),
    Exhausted(String),
    Abort(String),
}

struct StartedImage {
    label: String,
    response: reqwest::Response,
    bytes: Vec<u8>,
}

impl PixivDirectTransport {
    async fn start_origin(
        &self,
        url: &str,
        tier: RouteTier,
        cfg: &EffectiveNetworkConfig,
        ip: IpAddr,
    ) -> OriginAttempt<StartedImage> {
        let (client, label, _) = match self
            .client_for_tier(PixivNetworkTarget::Image, tier, cfg, Some(ip))
            .await
        {
            Ok(value) => value,
            Err(err) => return OriginAttempt::Failed(err.to_string()),
        };
        let mut response = match client
            .get(url)
            .header(USER_AGENT, DEFAULT_PIXIV_UA)
            .header(REFERER, PIXIV_REFERER)
            .send()
            .await
        {
            Ok(response) => response,
            Err(err) => return OriginAttempt::Failed(err.to_string()),
        };
        let status = response.status();
        if status.is_client_error() && status.as_u16() != 421 {
            return OriginAttempt::Abort(format!("HTTP {status}"));
        }
        if !status.is_success() {
            return OriginAttempt::Failed(format!("HTTP {status}"));
        }
        match response.chunk().await {
            Ok(Some(chunk)) => OriginAttempt::Done(StartedImage {
                label,
                response,
                bytes: chunk.to_vec(),
            }),
            Ok(None) => OriginAttempt::Failed("empty image response".into()),
            Err(err) => OriginAttempt::Failed(err.to_string()),
        }
    }

    pub(super) async fn fetch_from_origins(
        &self,
        url: &str,
        tier: RouteTier,
        cfg: &EffectiveNetworkConfig,
        deadline: &ImageDeadline,
    ) -> OriginResult {
        let book = self.tuner.origin_book();
        let mut ips = book.order_ips(&self.origins.candidates(&self.dns, cfg));
        let start = Instant::now();
        let mut last_error = String::from("no usable image origin");
        while !ips.is_empty() {
            let outcome = race_origins(ips.clone(), ORIGIN_RACE_STAGGER, |ip| {
                self.start_origin(url, tier, cfg, ip)
            })
            .await;
            let (winner, failures) = match outcome {
                RaceOutcome::Aborted { reason, .. } => return OriginResult::Abort(reason),
                RaceOutcome::AllFailed(failures) => (None, failures),
                RaceOutcome::Won {
                    ip,
                    value,
                    failures,
                } => (Some((ip, value)), failures),
            };
            for (bad, reason) in failures {
                ips.retain(|ip| *ip != bad);
                book.record_failure(bad);
                last_error = format!("{bad}: {reason}");
            }
            let Some((ip, mut image)) = winner else { break };
            // The other requests have been dropped. Discard a partial body on error
            // and allow previously cancelled origins to compete for the retry.
            loop {
                deadline.advance(deadline.start.elapsed());
                match image.response.chunk().await {
                    Ok(Some(chunk)) => image.bytes.extend_from_slice(&chunk),
                    Ok(None) => {
                        book.record_success(ip);
                        self.tuner.record_success(
                            PixivNetworkTarget::Image,
                            tier,
                            start.elapsed().as_millis() as u64,
                        );
                        return OriginResult::Image(image.bytes, format!("{} ({ip})", image.label));
                    }
                    Err(err) => {
                        book.record_failure(ip);
                        ips.retain(|origin| *origin != ip);
                        last_error = format!("{ip}: {err}");
                        break;
                    }
                }
            }
        }
        self.tuner.record_failure(
            PixivNetworkTarget::Image,
            tier,
            last_error.contains("timed out"),
            Some(last_error.clone()),
        );
        OriginResult::Exhausted(last_error)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicUsize, Ordering};

    #[tokio::test]
    async fn cold_burst_uses_builtins_and_one_background_lookup() {
        let cache = OriginCache::default();
        let calls = Arc::new(AtomicUsize::new(0));
        for _ in 0..12 {
            let count = calls.clone();
            let ips = cache.get_or_refresh("one".into(), async move {
                count.fetch_add(1, Ordering::SeqCst);
                std::future::pending().await
            });
            assert_eq!(ips[0].to_string(), FALLBACK_IMAGE_IPS[0]);
            tokio::task::yield_now().await;
        }
        assert_eq!(calls.load(Ordering::SeqCst), 1);
        let verified = IpAddr::from([210, 140, 139, 170]);
        cache.get_or_refresh("two".into(), async move { vec![verified] });
        tokio::task::yield_now().await;
        let ips = cache.get_or_refresh("two".into(), std::future::pending());
        assert_eq!(ips[0], verified);
        assert_eq!(ips.len(), FALLBACK_IMAGE_IPS.len() + 1);
        cache.clear();
        assert!(
            !cache
                .get_or_refresh("two".into(), std::future::pending())
                .contains(&verified)
        );
    }

    #[tokio::test]
    async fn explicit_origins_are_exclusive() {
        let mut cfg = EffectiveNetworkConfig::default();
        let custom = vec![IpAddr::from([192, 0, 2, 1])];
        cfg.bypass_sni_hosts
            .insert(IMAGE_HOST.into(), custom.clone());
        let cache = OriginCache::default();
        assert_eq!(
            cache.candidates(&Arc::new(DirectDnsService::new()), &cfg),
            custom
        );
        assert!(cache.0.lock().unwrap().is_none());
    }

    #[tokio::test]
    async fn partial_image_is_discarded_before_retry() {
        use tokio::io::{AsyncReadExt, AsyncWriteExt};
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let url = format!("http://{}/image", listener.local_addr().unwrap());
        let server = tokio::spawn(async move {
            for body in ["bad", "second"] {
                let (mut socket, _) = listener.accept().await.unwrap();
                let mut request = [0; 2048];
                socket.read(&mut request).await.unwrap();
                let response = format!(
                    "HTTP/1.1 200 OK\r\nContent-Length: 6\r\nConnection: close\r\n\r\n{body}"
                );
                socket.write_all(response.as_bytes()).await.unwrap();
                if body == "bad" {
                    tokio::time::sleep(Duration::from_millis(20)).await;
                }
            }
        });
        let mut cfg = EffectiveNetworkConfig {
            direct_connect: true,
            bypass_system_proxy: true,
            bind_interface: None,
            ..Default::default()
        };
        cfg.bypass_sni_hosts.insert(
            IMAGE_HOST.into(),
            vec![IpAddr::from([127, 0, 0, 1]), IpAddr::from([127, 0, 0, 2])],
        );
        let transport = PixivDirectTransport::new();
        let result = transport
            .fetch_from_origins(
                &url,
                RouteTier::NoSniOriginInsecureHttp1,
                &cfg,
                &ImageDeadline::new(&cfg),
            )
            .await;
        let OriginResult::Image(bytes, _) = result else {
            panic!("retry failed")
        };
        assert_eq!(bytes, b"second");
        server.await.unwrap();
    }

    #[tokio::test]
    async fn only_body_progress_extends_the_shared_budget_with_a_hard_cap() {
        let cfg = EffectiveNetworkConfig {
            image_read_timeout_secs: 10,
            ..Default::default()
        };
        let deadline = ImageDeadline::new(&cfg);
        deadline.advance(Duration::from_secs(1));
        assert_eq!(deadline.limit_ms.load(Ordering::Relaxed), 25_000);
        deadline.advance(Duration::from_secs(22));
        assert_eq!(deadline.limit_ms.load(Ordering::Relaxed), 32_000);
        deadline.advance(Duration::from_secs(116));
        assert_eq!(deadline.limit_ms.load(Ordering::Relaxed), 120_000);
    }
}
