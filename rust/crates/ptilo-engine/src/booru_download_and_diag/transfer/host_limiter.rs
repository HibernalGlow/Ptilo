use std::collections::HashMap;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::{Duration, Instant};

use reqwest::Url;
use tokio::sync::{Mutex as AsyncMutex, Notify};

const MAX_TRACKED_HOSTS: usize = 256;
const DEFAULT_HOST_LIMIT: usize = 3;
const MAX_JITTER_MILLIS: u64 = 40;
const RECOVERY_INTERVAL: Duration = Duration::from_secs(5);

struct HostState {
    cooldown_until: Option<Instant>,
    last_recovery: Instant,
}

pub(super) struct HostLimiter {
    base_limit: usize,
    current_limit: AtomicUsize,
    active: AtomicUsize,
    state: AsyncMutex<HostState>,
    notify: Notify,
}

pub(super) struct HostPermit {
    limiter: Arc<HostLimiter>,
}

impl HostLimiter {
    fn new(base_limit: usize) -> Self {
        Self {
            base_limit,
            current_limit: AtomicUsize::new(base_limit),
            active: AtomicUsize::new(0),
            state: AsyncMutex::new(HostState {
                cooldown_until: None,
                last_recovery: Instant::now(),
            }),
            notify: Notify::new(),
        }
    }

    pub(super) async fn acquire(self: &Arc<Self>) -> HostPermit {
        loop {
            let notified = self.notify.notified();
            if let Some(wait) = self.cooldown_remaining().await {
                tokio::select! {
                    _ = tokio::time::sleep(wait) => {},
                    _ = notified => {},
                }
                continue;
            }

            let mut active = self.active.load(Ordering::Acquire);
            loop {
                if active >= self.current_limit.load(Ordering::Acquire) {
                    break;
                }
                match self.active.compare_exchange_weak(
                    active,
                    active + 1,
                    Ordering::AcqRel,
                    Ordering::Acquire,
                ) {
                    Ok(_) => {
                        let permit = HostPermit {
                            limiter: self.clone(),
                        };
                        let jitter = rand::random::<u8>() as u64 % (MAX_JITTER_MILLIS + 1);
                        tokio::time::sleep(Duration::from_millis(jitter)).await;
                        return permit;
                    }
                    Err(actual) => active = actual,
                }
            }
            notified.await;
        }
    }

    async fn cooldown_remaining(&self) -> Option<Duration> {
        let mut state = self.state.lock().await;
        let until = state.cooldown_until?;
        let now = Instant::now();
        if until <= now {
            state.cooldown_until = None;
            return None;
        }
        Some(until.duration_since(now))
    }

    pub(super) async fn rate_limited(&self, retry_after: Duration) {
        let mut state = self.state.lock().await;
        let current = self.current_limit.load(Ordering::Acquire);
        self.current_limit
            .store((current / 2).max(1), Ordering::Release);
        state.cooldown_until = Some(Instant::now() + retry_after.max(Duration::from_secs(1)));
        state.last_recovery = Instant::now();
        drop(state);
        self.notify.notify_waiters();
    }

    pub(super) async fn succeeded(&self) {
        let mut state = self.state.lock().await;
        let now = Instant::now();
        if state.cooldown_until.is_some_and(|until| until > now)
            || now.duration_since(state.last_recovery) < RECOVERY_INTERVAL
        {
            return;
        }
        state.cooldown_until = None;
        let current = self.current_limit.load(Ordering::Acquire);
        if current < self.base_limit {
            self.current_limit.store(current + 1, Ordering::Release);
            state.last_recovery = now;
            self.notify.notify_one();
        }
    }
}

impl Drop for HostPermit {
    fn drop(&mut self) {
        self.limiter.active.fetch_sub(1, Ordering::AcqRel);
        self.limiter.notify.notify_one();
    }
}

static HOST_LIMITERS: OnceLock<Mutex<HashMap<String, Arc<HostLimiter>>>> = OnceLock::new();
static OVERFLOW_LIMITER: OnceLock<Arc<HostLimiter>> = OnceLock::new();

fn host_limiters() -> &'static Mutex<HashMap<String, Arc<HostLimiter>>> {
    HOST_LIMITERS.get_or_init(|| Mutex::new(HashMap::new()))
}

pub(super) fn limiter_for_url(media_url: &str) -> Arc<HostLimiter> {
    let host = Url::parse(media_url)
        .ok()
        .and_then(|url| url.host_str().map(str::to_ascii_lowercase))
        .unwrap_or_else(|| "invalid-host".into());
    let mut limiters = host_limiters()
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    if let Some(limiter) = limiters.get(&host) {
        return limiter.clone();
    }
    if limiters.len() >= MAX_TRACKED_HOSTS {
        return OVERFLOW_LIMITER
            .get_or_init(|| Arc::new(HostLimiter::new(DEFAULT_HOST_LIMIT)))
            .clone();
    }
    let limiter = Arc::new(HostLimiter::new(default_limit_for_host(&host)));
    limiters.insert(host, limiter.clone());
    limiter
}

fn default_limit_for_host(host: &str) -> usize {
    if host.contains("kemono") || host.contains("coomer") || host.contains("pawchive") {
        3
    } else if host.contains("booru")
        || host.contains("rule34")
        || host == "donmai.us"
        || host.ends_with(".donmai.us")
    {
        4
    } else {
        DEFAULT_HOST_LIMIT
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn assigns_conservative_defaults_by_host_class() {
        assert_eq!(default_limit_for_host("danbooru.donmai.us"), 4);
        assert_eq!(default_limit_for_host("n1.kemono.cr"), 3);
        assert_eq!(default_limit_for_host("cdn.example.test"), 3);
    }

    #[tokio::test]
    async fn rate_limit_cools_down_and_reduces_limit() {
        let limiter = Arc::new(HostLimiter::new(4));
        limiter.rate_limited(Duration::from_secs(1)).await;
        assert_eq!(limiter.current_limit.load(Ordering::Acquire), 2);
        assert!(limiter.cooldown_remaining().await.is_some());
        tokio::time::sleep(Duration::from_millis(1_010)).await;
        assert!(limiter.cooldown_remaining().await.is_none());
    }

    #[tokio::test]
    async fn acquire_never_exceeds_the_host_limit() {
        let limiter = Arc::new(HostLimiter::new(2));
        let first = limiter.acquire().await;
        let second = limiter.acquire().await;
        let waiting_limiter = limiter.clone();
        let waiting = tokio::spawn(async move { waiting_limiter.acquire().await });
        tokio::time::sleep(Duration::from_millis(20)).await;
        assert_eq!(limiter.active.load(Ordering::Acquire), 2);
        assert!(!waiting.is_finished());

        drop(first);
        let third = tokio::time::timeout(Duration::from_secs(1), waiting)
            .await
            .expect("waiting request should receive a released permit")
            .expect("permit task should not panic");
        assert_eq!(limiter.active.load(Ordering::Acquire), 2);
        drop((second, third));
    }
}
