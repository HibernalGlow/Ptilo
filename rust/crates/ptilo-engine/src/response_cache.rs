//! Bounded TTL response cache with in-flight singleflight deduplication for
//! hot Pixiv read endpoints (`user.detail`, `user.illustrations`, `user.manga`,
//! `user.bookmarks`, `user.novels`, `user.related`, `illustration.detail`, etc.).

use std::collections::HashMap;
use std::future::Future;
use std::sync::Arc;
use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{Duration, Instant};

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};
use tokio::sync::{Mutex, Notify, RwLock};

const MAX_CACHE_ENTRIES: usize = 256;

#[derive(Clone)]
struct CacheEntry {
    value: Value,
    expires_at: Instant,
    last_access: Instant,
}

pub struct ResponseCache {
    entries: RwLock<HashMap<String, CacheEntry>>,
    in_flight: Mutex<HashMap<String, Arc<Notify>>>,
    hits: AtomicU64,
    misses: AtomicU64,
    coalesced: AtomicU64,
}

impl Default for ResponseCache {
    fn default() -> Self {
        Self::new()
    }
}

impl ResponseCache {
    pub fn new() -> Self {
        Self {
            entries: RwLock::new(HashMap::new()),
            in_flight: Mutex::new(HashMap::new()),
            hits: AtomicU64::new(0),
            misses: AtomicU64::new(0),
            coalesced: AtomicU64::new(0),
        }
    }

    pub async fn get(&self, key: &str) -> Option<Value> {
        let now = Instant::now();
        let hit = {
            let guard = self.entries.read().await;
            guard.get(key).and_then(|entry| {
                if entry.expires_at > now {
                    Some(entry.value.clone())
                } else {
                    None
                }
            })
        };
        if let Some(val) = hit {
            self.hits.fetch_add(1, Ordering::Relaxed);
            if let Ok(mut w) = self.entries.try_write()
                && let Some(e) = w.get_mut(key)
            {
                e.last_access = now;
            }
            return Some(val);
        }
        None
    }

    pub async fn put(&self, key: String, value: Value, ttl: Duration) {
        let now = Instant::now();
        let mut guard = self.entries.write().await;
        if guard.len() >= MAX_CACHE_ENTRIES && !guard.contains_key(&key) {
            guard.retain(|_, v| v.expires_at > now);
            if guard.len() >= MAX_CACHE_ENTRIES
                && let Some(oldest_key) = guard
                    .iter()
                    .min_by_key(|(_, v)| v.last_access)
                    .map(|(k, _)| k.clone())
            {
                guard.remove(&oldest_key);
            }
        }
        guard.insert(
            key,
            CacheEntry {
                value,
                expires_at: now + ttl,
                last_access: now,
            },
        );
    }

    /// Fetches a value through the TTL cache with singleflight coalescing so
    /// concurrent identical requests (e.g. rapid artist bubble open/refresh)
    /// only hit the upstream network once.
    pub async fn get_or_fetch<F, Fut>(
        &self,
        key: &str,
        ttl: Duration,
        force_refresh: bool,
        fetch: F,
    ) -> Result<(Value, bool), PtiloError>
    where
        F: FnOnce() -> Fut,
        Fut: Future<Output = Result<Value, PtiloError>>,
    {
        if !force_refresh && let Some(cached) = self.get(key).await {
            return Ok((cached, true));
        }

        // Singleflight: if another task is already fetching this key, wait for it
        // and then read the freshly populated cache entry.
        let leader_notify = {
            let mut map = self.in_flight.lock().await;
            if let Some(existing) = map.get(key).cloned() {
                drop(map);
                self.coalesced.fetch_add(1, Ordering::Relaxed);
                existing.notified().await;
                if !force_refresh && let Some(cached) = self.get(key).await {
                    return Ok((cached, true));
                }
                // Fall through if the leader failed.
                let mut map2 = self.in_flight.lock().await;
                let notify = Arc::new(Notify::new());
                map2.insert(key.to_string(), Arc::clone(&notify));
                notify
            } else {
                let notify = Arc::new(Notify::new());
                map.insert(key.to_string(), Arc::clone(&notify));
                notify
            }
        };

        self.misses.fetch_add(1, Ordering::Relaxed);
        let result = fetch().await;
        if let Ok(ref value) = result {
            self.put(key.to_string(), value.clone(), ttl).await;
        }
        {
            let mut map = self.in_flight.lock().await;
            map.remove(key);
        }
        leader_notify.notify_waiters();

        result.map(|v| (v, false))
    }

    pub async fn invalidate_prefix(&self, prefix: &str) {
        let mut guard = self.entries.write().await;
        guard.retain(|k, _| !k.starts_with(prefix));
    }

    pub async fn clear(&self) {
        self.entries.write().await.clear();
    }

    pub async fn stats_json(&self) -> Value {
        let now = Instant::now();
        let guard = self.entries.read().await;
        let active = guard.values().filter(|v| v.expires_at > now).count();
        json!({
            "activeEntries": active,
            "totalEntries": guard.len(),
            "capacity": MAX_CACHE_ENTRIES,
            "hits": self.hits.load(Ordering::Relaxed),
            "misses": self.misses.load(Ordering::Relaxed),
            "coalesced": self.coalesced.load(Ordering::Relaxed),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::AtomicUsize;

    #[tokio::test]
    async fn singleflight_and_ttl_cache_coalesce_concurrent_reads() {
        let cache = Arc::new(ResponseCache::new());
        let calls = Arc::new(AtomicUsize::new(0));

        let mut tasks = Vec::new();
        for _ in 0..4 {
            let c = Arc::clone(&cache);
            let cnt = Arc::clone(&calls);
            tasks.push(tokio::spawn(async move {
                c.get_or_fetch(
                    "user:42:detail",
                    Duration::from_secs(60),
                    false,
                    || async move {
                        cnt.fetch_add(1, Ordering::SeqCst);
                        tokio::time::sleep(Duration::from_millis(25)).await;
                        Ok(json!({ "id": 42 }))
                    },
                )
                .await
            }));
        }
        for t in tasks {
            let (val, _) = t.await.unwrap().unwrap();
            assert_eq!(val["id"], 42);
        }
        assert_eq!(calls.load(Ordering::SeqCst), 1);

        // Second read hits cache immediately
        let (val2, cached) = cache
            .get_or_fetch("user:42:detail", Duration::from_secs(60), false, || async {
                calls.fetch_add(1, Ordering::SeqCst);
                Ok(json!({ "id": 99 }))
            })
            .await
            .unwrap();
        assert!(cached);
        assert_eq!(val2["id"], 42);
        assert_eq!(calls.load(Ordering::SeqCst), 1);
    }
}
