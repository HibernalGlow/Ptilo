//! High-performance Rust media fetch pipeline:
//! - In-flight singleflight deduplication per image URL (no duplicate concurrent downloads)
//! - Two-tier priority concurrency limiter (foreground UI images > background prefetch)
//! - Automatic background thumbnail/avatar prefetcher triggered on feed & artist responses
//! - Pansy-style disk cache stats, clear, and LRU size-cap pruning

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::SystemTime;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};
use tokio::sync::{Mutex, Notify, Semaphore};

use crate::direct_config::EffectiveNetworkConfig;
use crate::direct_tls::PixivDirectTransport;

const MAX_FOREGROUND_CONCURRENCY: usize = 12;
const MAX_PREFETCH_CONCURRENCY: usize = 4;
const DEFAULT_PREFETCH_BATCH_LIMIT: usize = 12;

pub struct MediaPipeline {
    fg_semaphore: Arc<Semaphore>,
    bg_semaphore: Arc<Semaphore>,
    in_flight: Arc<Mutex<HashMap<String, Arc<Notify>>>>,
}

impl Default for MediaPipeline {
    fn default() -> Self {
        Self::new()
    }
}

impl MediaPipeline {
    pub fn new() -> Self {
        Self {
            fg_semaphore: Arc::new(Semaphore::new(MAX_FOREGROUND_CONCURRENCY)),
            bg_semaphore: Arc::new(Semaphore::new(MAX_PREFETCH_CONCURRENCY)),
            in_flight: Arc::new(Mutex::new(HashMap::new())),
        }
    }

    pub fn default_cache_dir() -> PathBuf {
        std::env::temp_dir().join("ptilo_vendor_image_cache")
    }

    pub fn stable_cache_filename(url: &str) -> String {
        let ext = pixiv_client::downloader::extract_ext(url);
        let mut hash: u64 = 0xcbf2_9ce4_8422_2325;
        for b in url.as_bytes() {
            hash ^= u64::from(*b);
            hash = hash.wrapping_mul(0x0100_0000_01b3);
        }
        format!("{hash:016x}.{ext}")
    }

    /// Fetches an image URL into `cache_dir` with singleflight deduplication and
    /// bounded concurrency. Returns `(path, size_bytes, was_cached)`.
    pub async fn fetch_to_cache(
        &self,
        transport: &Arc<PixivDirectTransport>,
        url: &str,
        cache_dir: &Path,
        cfg: &EffectiveNetworkConfig,
        is_prefetch: bool,
    ) -> Result<(PathBuf, u64, bool), PtiloError> {
        let trimmed = url.trim();
        if trimmed.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "image url is empty".into(),
            });
        }
        let target_path = cache_dir.join(Self::stable_cache_filename(trimmed));
        if let Ok(meta) = tokio::fs::metadata(&target_path).await
            && meta.len() > 0
        {
            return Ok((target_path, meta.len(), true));
        }

        // Singleflight deduplication: wait if another task is already fetching this URL.
        let leader_notify = {
            let mut map = self.in_flight.lock().await;
            if let Some(existing) = map.get(trimmed).cloned() {
                drop(map);
                existing.notified().await;
                if let Ok(meta) = tokio::fs::metadata(&target_path).await
                    && meta.len() > 0
                {
                    return Ok((target_path, meta.len(), true));
                }
                let mut map2 = self.in_flight.lock().await;
                let n = Arc::new(Notify::new());
                map2.insert(trimmed.to_string(), Arc::clone(&n));
                n
            } else {
                let n = Arc::new(Notify::new());
                map.insert(trimmed.to_string(), Arc::clone(&n));
                n
            }
        };

        let sem = if is_prefetch {
            &self.bg_semaphore
        } else {
            &self.fg_semaphore
        };
        let _permit = sem.acquire().await.map_err(|_| PtiloError::Internal {
            message: "media pipeline semaphore closed".into(),
        })?;

        // Double-check cache after acquiring semaphore.
        let result = if let Ok(meta) = tokio::fs::metadata(&target_path).await
            && meta.len() > 0
        {
            Ok((target_path.clone(), meta.len(), true))
        } else {
            transport
                .download_image_to_path(trimmed, &target_path, cfg)
                .await
                .map(|(bytes, _)| (target_path.clone(), bytes, false))
        };

        {
            let mut map = self.in_flight.lock().await;
            map.remove(trimmed);
        }
        leader_notify.notify_waiters();
        result
    }

    /// Spawns non-blocking background prefetch tasks for up to `max_count` unique URLs.
    pub fn spawn_prefetch(
        self: &Arc<Self>,
        transport: Arc<PixivDirectTransport>,
        urls: Vec<String>,
        cache_dir: PathBuf,
        cfg: EffectiveNetworkConfig,
        max_count: usize,
    ) -> usize {
        let limit = max_count.clamp(1, 32);
        let mut seen = std::collections::HashSet::new();
        let unique: Vec<String> = urls
            .into_iter()
            .map(|u| u.trim().to_string())
            .filter(|u| {
                (u.starts_with("http://") || u.starts_with("https://")) && seen.insert(u.clone())
            })
            .take(limit)
            .collect();
        let scheduled = unique.len();
        if scheduled == 0 {
            return 0;
        }
        let pipeline = Arc::clone(self);
        tokio::spawn(async move {
            for url in unique {
                let p = Arc::clone(&pipeline);
                let t = Arc::clone(&transport);
                let dir = cache_dir.clone();
                let c = cfg.clone();
                tokio::spawn(async move {
                    let _ = p.fetch_to_cache(&t, &url, &dir, &c, true).await;
                });
            }
        });
        scheduled
    }
}

/// Extracts visible thumbnail URLs from mapped artwork summary JSON arrays for auto-prefetch.
pub fn extract_prefetch_urls_from_items(items: &[Value], max_urls: usize) -> Vec<String> {
    let mut urls = Vec::new();
    for item in items.iter().take(max_urls) {
        if let Some(u) = item
            .get("imageUrl")
            .or_else(|| item.get("previewUrl"))
            .or_else(|| item.get("thumbnailUrl"))
            .and_then(Value::as_str)
            && !u.trim().is_empty()
        {
            urls.push(u.to_string());
        }
    }
    urls
}

pub fn default_prefetch_limit() -> usize {
    DEFAULT_PREFETCH_BATCH_LIMIT
}

/// Computes disk cache file count and total byte size.
pub async fn compute_cache_stats(cache_dir: &Path) -> Result<Value, PtiloError> {
    let dir = cache_dir.to_path_buf();
    tokio::task::spawn_blocking(move || {
        let mut file_count = 0u64;
        let mut total_bytes = 0u64;
        if let Ok(entries) = std::fs::read_dir(&dir) {
            for entry in entries.flatten() {
                if let Ok(meta) = entry.metadata()
                    && meta.is_file()
                {
                    file_count += 1;
                    total_bytes += meta.len();
                }
            }
        }
        json!({
            "cacheDir": dir.to_string_lossy(),
            "fileCount": file_count,
            "totalBytes": total_bytes,
            "totalMb": ((total_bytes as f64 / (1024.0 * 1024.0)) * 100.0).round() / 100.0,
        })
    })
    .await
    .map_err(|e| PtiloError::Internal {
        message: format!("cache stats task failed: {e}"),
    })
}

/// Deletes all cached image files in `cache_dir`.
pub async fn clear_disk_cache(cache_dir: &Path) -> Result<Value, PtiloError> {
    let dir = cache_dir.to_path_buf();
    tokio::task::spawn_blocking(move || {
        let mut removed_files = 0u64;
        let mut freed_bytes = 0u64;
        if let Ok(entries) = std::fs::read_dir(&dir) {
            for entry in entries.flatten() {
                if let Ok(meta) = entry.metadata()
                    && meta.is_file()
                {
                    let len = meta.len();
                    if std::fs::remove_file(entry.path()).is_ok() {
                        removed_files += 1;
                        freed_bytes += len;
                    }
                }
            }
        }
        json!({
            "cacheDir": dir.to_string_lossy(),
            "removedFiles": removed_files,
            "freedBytes": freed_bytes,
        })
    })
    .await
    .map_err(|e| PtiloError::Internal {
        message: format!("cache clear task failed: {e}"),
    })
}

/// Evicts oldest cached files (by mtime) until total disk usage is `<= max_bytes`.
pub async fn prune_disk_cache_lru(cache_dir: &Path, max_bytes: u64) -> Result<Value, PtiloError> {
    let dir = cache_dir.to_path_buf();
    tokio::task::spawn_blocking(move || {
        let mut files: Vec<(PathBuf, u64, SystemTime)> = Vec::new();
        let mut total_bytes = 0u64;
        if let Ok(entries) = std::fs::read_dir(&dir) {
            for entry in entries.flatten() {
                if let Ok(meta) = entry.metadata()
                    && meta.is_file()
                {
                    let len = meta.len();
                    let mtime = meta.modified().unwrap_or(SystemTime::UNIX_EPOCH);
                    total_bytes += len;
                    files.push((entry.path(), len, mtime));
                }
            }
        }
        let mut removed_files = 0u64;
        let mut freed_bytes = 0u64;
        if total_bytes > max_bytes {
            files.sort_by_key(|(_, _, mtime)| *mtime);
            for (path, len, _) in files {
                if total_bytes <= max_bytes {
                    break;
                }
                if std::fs::remove_file(&path).is_ok() {
                    total_bytes = total_bytes.saturating_sub(len);
                    removed_files += 1;
                    freed_bytes += len;
                }
            }
        }
        json!({
            "cacheDir": dir.to_string_lossy(),
            "maxBytes": max_bytes,
            "remainingBytes": total_bytes,
            "removedFiles": removed_files,
            "freedBytes": freed_bytes,
        })
    })
    .await
    .map_err(|e| PtiloError::Internal {
        message: format!("cache prune task failed: {e}"),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn native_drag_lazy_cache_and_cancel_before_request() {
        let pipeline = MediaPipeline::new();
        let transport = Arc::new(PixivDirectTransport::new());
        let cfg = EffectiveNetworkConfig::default();
        let url = "https://i.pximg.net/img-original/42_p0.png";
        let dir = std::env::temp_dir().join(format!("ptilo_drag_{}", std::process::id()));
        let path = dir.join(MediaPipeline::stable_cache_filename(url));
        let request = || pipeline.fetch_to_cache(&transport, url, &dir, &cfg, false);
        drop(request());
        assert!(pipeline.in_flight.lock().await.is_empty());
        assert!(!path.exists());
        std::fs::create_dir_all(&dir).unwrap();
        std::fs::write(&path, b"original").unwrap();
        assert_eq!(request().await.unwrap(), (path.clone(), 8, true));
        assert_eq!(std::fs::read(&path).unwrap(), b"original");
        std::fs::remove_file(path).unwrap();
        std::fs::remove_dir(dir).unwrap();
    }

    #[tokio::test]
    async fn disk_cache_stats_prune_and_clear_work() {
        let dir = std::env::temp_dir().join(format!("ptilo_media_lru_{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        std::fs::write(dir.join("a.jpg"), vec![1u8; 1024]).unwrap();
        std::thread::sleep(std::time::Duration::from_millis(15));
        std::fs::write(dir.join("b.jpg"), vec![2u8; 2048]).unwrap();

        let stats = compute_cache_stats(&dir).await.unwrap();
        assert_eq!(stats["fileCount"], 2);
        assert_eq!(stats["totalBytes"], 3072);

        let pruned = prune_disk_cache_lru(&dir, 2048).await.unwrap();
        assert_eq!(pruned["removedFiles"], 1);
        assert_eq!(pruned["remainingBytes"], 2048);

        let cleared = clear_disk_cache(&dir).await.unwrap();
        assert_eq!(cleared["removedFiles"], 1);
        let _ = std::fs::remove_dir_all(&dir);
    }
}
