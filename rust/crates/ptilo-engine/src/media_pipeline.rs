//! High-performance Rust media fetch pipeline:
//! - In-flight singleflight deduplication per image URL (no duplicate concurrent downloads)
//! - Two-tier priority concurrency limiter (foreground UI images > background prefetch)
//! - Automatic background thumbnail/avatar prefetcher triggered on feed & artist responses
//! - Pansy-style disk cache stats, clear, and LRU size-cap pruning

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::SystemTime;

use crate::response_cache::singleflight::Flights;
use ptilo_contracts::PtiloError;
use reqwest::Client;
use serde_json::{Value, json};
use tokio::io::AsyncWriteExt;
use tokio::sync::Semaphore;

use crate::direct_config::EffectiveNetworkConfig;
use crate::direct_tls::PixivDirectTransport;
use crate::external_sites::{ExternalSiteCredentials, build_image_http_client};

const MAX_FOREGROUND_CONCURRENCY: usize = 16;
const MAX_THUMBNAIL_CONCURRENCY: usize = 16;
const MAX_PREFETCH_CONCURRENCY: usize = 4;
const DEFAULT_PREFETCH_BATCH_LIMIT: usize = 12;

pub struct MediaPipeline {
    fg_semaphore: Arc<Semaphore>,
    thumb_semaphore: Arc<Semaphore>,
    bg_semaphore: Arc<Semaphore>,
    in_flight: Flights<PathBuf, Result<u64, PtiloError>>,
    external_clients: Mutex<HashMap<(String, bool), Client>>,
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
            thumb_semaphore: Arc::new(Semaphore::new(MAX_THUMBNAIL_CONCURRENCY)),
            bg_semaphore: Arc::new(Semaphore::new(MAX_PREFETCH_CONCURRENCY)),
            in_flight: Flights::new(),
            external_clients: Mutex::new(HashMap::new()),
        }
    }

    fn get_or_build_external_client(
        &self,
        source_id: &str,
        is_thumbnail: bool,
        credentials: &ExternalSiteCredentials,
    ) -> Result<Client, PtiloError> {
        let key = (source_id.trim().to_ascii_lowercase(), is_thumbnail);
        if let Ok(guard) = self.external_clients.lock()
            && let Some(existing) = guard.get(&key)
        {
            return Ok(existing.clone());
        }
        let client = build_image_http_client(credentials, is_thumbnail)?;
        if let Ok(mut guard) = self.external_clients.lock() {
            guard.insert(key, client.clone());
        }
        Ok(client)
    }

    /// Fetches an external (non-Pixiv) image via pooled `reqwest` (rustls + HTTP/2
    /// multiplexing) into `cache_dir` with singleflight deduplication and separate
    /// concurrency / timeout budgets for thumbnails vs full images.
    #[allow(clippy::too_many_arguments)]
    pub async fn fetch_external_to_cache(
        &self,
        source_id: &str,
        url: &str,
        headers: &[(String, String)],
        cache_dir: &Path,
        cache_key: Option<&str>,
        is_thumbnail: bool,
        credentials: &ExternalSiteCredentials,
    ) -> Result<(PathBuf, u64, bool), PtiloError> {
        let trimmed = url.trim();
        if trimmed.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "image url is empty".into(),
            });
        }
        let filename = if let Some(k) = cache_key.map(str::trim).filter(|s| !s.is_empty()) {
            let ext = pixiv_client::downloader::extract_ext(trimmed);
            format!("{k}.{ext}")
        } else {
            Self::stable_cache_filename(trimmed)
        };
        let target_path = cache_dir.join(filename);
        if let Ok(meta) = tokio::fs::metadata(&target_path).await
            && meta.len() > 0
        {
            return Ok((target_path, meta.len(), true));
        }
        let client = self.get_or_build_external_client(source_id, is_thumbnail, credentials)?;
        let sem = if is_thumbnail {
            Arc::clone(&self.thumb_semaphore)
        } else {
            Arc::clone(&self.fg_semaphore)
        };
        let headers = headers.to_vec();
        let url_owned = trimmed.to_owned();
        let flight = self.in_flight.join(target_path.clone());
        let mut downloaded = false;
        let size = flight
            .value
            .get_or_init(|| async {
                let _permit = sem.acquire().await.map_err(|_| PtiloError::Internal {
                    message: "media pipeline semaphore closed".into(),
                })?;
                if let Ok(meta) = tokio::fs::metadata(&target_path).await
                    && meta.len() > 0
                {
                    return Ok(meta.len());
                }
                downloaded = true;
                if let Some(parent) = target_path.parent() {
                    tokio::fs::create_dir_all(parent).await.map_err(|e| {
                        PtiloError::Internal {
                            message: format!("failed to create image cache dir: {e}"),
                        }
                    })?;
                }
                let mut req = client.get(&url_owned);
                let mut has_ua = false;
                let mut has_accept = false;
                for (k, v) in &headers {
                    let lower = k.to_ascii_lowercase();
                    if lower == "user-agent" {
                        has_ua = true;
                    } else if lower == "accept" {
                        has_accept = true;
                    }
                    req = req.header(k.as_str(), v.as_str());
                }
                if !has_ua {
                    req = req.header(
                        reqwest::header::USER_AGENT,
                        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                    );
                }
                if !has_accept {
                    req = req.header(
                        reqwest::header::ACCEPT,
                        "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                    );
                }
                let resp = req.send().await.map_err(|e| PtiloError::Internal {
                    message: format!("external image request failed: {}", e.without_url()),
                })?;
                if !resp.status().is_success() {
                    return Err(PtiloError::Internal {
                        message: format!("external image HTTP {}", resp.status().as_u16()),
                    });
                }
                let bytes = resp.bytes().await.map_err(|e| PtiloError::Internal {
                    message: format!("external image read failed: {}", e.without_url()),
                })?;
                if bytes.is_empty() {
                    return Err(PtiloError::Internal {
                        message: "external image body is empty".into(),
                    });
                }
                let tmp = target_path.with_extension("part");
                let mut file = tokio::fs::File::create(&tmp).await.map_err(|e| {
                    PtiloError::Internal {
                        message: format!("failed to create temp image file: {e}"),
                    }
                })?;
                file.write_all(&bytes).await.map_err(|e| PtiloError::Internal {
                    message: format!("failed to write temp image file: {e}"),
                })?;
                file.flush().await.map_err(|e| PtiloError::Internal {
                    message: format!("failed to flush temp image file: {e}"),
                })?;
                drop(file);
                tokio::fs::rename(&tmp, &target_path).await.map_err(|e| {
                    PtiloError::Internal {
                        message: format!("failed to finalize cached image: {e}"),
                    }
                })?;
                Ok(bytes.len() as u64)
            })
            .await
            .clone()?;
        Ok((target_path, size, !downloaded))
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

        self.fetch_miss(target_path, is_prefetch, |path| async move {
            transport
                .download_image_to_path(trimmed, &path, cfg)
                .await
                .map(|(bytes, _)| bytes)
        })
        .await
    }

    async fn fetch_miss<F: Future<Output = Result<u64, PtiloError>>>(
        &self,
        target_path: PathBuf,
        is_prefetch: bool,
        download: impl FnOnce(PathBuf) -> F,
    ) -> Result<(PathBuf, u64, bool), PtiloError> {
        // A queued prefetch must never own a foreground caller's cache key.
        let closed = |_| PtiloError::Internal {
            message: "media pipeline semaphore closed".into(),
        };
        let _background = if is_prefetch {
            Some(self.bg_semaphore.acquire().await.map_err(closed)?)
        } else {
            None
        };
        let flight = self.in_flight.join(target_path.clone());
        let mut downloaded = false;
        let size = flight
            .value
            .get_or_init(|| async {
                let _foreground = if is_prefetch {
                    None
                } else {
                    Some(self.fg_semaphore.acquire().await.map_err(closed)?)
                };
                if let Ok(meta) = tokio::fs::metadata(&target_path).await
                    && meta.len() > 0
                {
                    return Ok(meta.len());
                }
                downloaded = true;
                download(target_path.clone()).await
            })
            .await
            .clone()?;
        Ok((target_path, size, !downloaded))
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
    async fn foreground_passes_saturated_prefetch_and_background_rechecks_disk() {
        let pipeline = MediaPipeline::new();
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("image");
        let permits = pipeline
            .bg_semaphore
            .acquire_many(MAX_PREFETCH_CONCURRENCY as u32)
            .await
            .unwrap();
        let mut prefetch = Box::pin(
            pipeline.fetch_miss(path.clone(), true, |_| async { panic!("already cached") }),
        );
        assert!(futures_util::poll!(&mut prefetch).is_pending());
        let foreground = pipeline.fetch_miss(path.clone(), false, |target| async move {
            tokio::fs::write(target, b"data").await.unwrap();
            Ok(4)
        });
        let result = tokio::time::timeout(std::time::Duration::from_secs(2), foreground)
            .await
            .unwrap()
            .unwrap();
        assert_eq!(result, (path.clone(), 4, false));
        drop(permits);
        assert_eq!(prefetch.await.unwrap(), (path, 4, true));
        assert!(pipeline.in_flight.is_empty());
    }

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
        assert!(pipeline.in_flight.is_empty());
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
