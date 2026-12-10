use std::path::{Path, PathBuf};

use super::*;

use freya_download_core::{
    RegisterAssetRequest, SharedMediaKind, active_freya_layout, atomic_write_bytes,
    extract_extension, find_asset, is_published_file, list_work_assets, register_asset,
};

pub(super) fn shared_dir(id: u64) -> Option<PathBuf> {
    if id == 0 {
        return None;
    }
    Some(active_freya_layout()?.shared_pixiv_download_dir(id))
}

pub(super) fn prepare_shared_dir(id: u64) -> Option<PathBuf> {
    if id == 0 {
        return None;
    }
    let layout = active_freya_layout()?;
    let root = layout.shared_pixiv_download_dir(id);
    freya_core::ensure_root_skeleton(&layout).ok()?;
    std::fs::create_dir_all(&root).ok()?;
    Some(root)
}

fn page_path(root: &Path, id: u64, index: usize, url: &str) -> PathBuf {
    let extension = pixiv_client::downloader::extract_ext(url);
    root.join(format!("{id}_p{index}.{extension}"))
}

pub(super) fn planned_paths(
    root: &Path,
    id: u64,
    urls: &[serde_json::Value],
) -> Vec<Option<String>> {
    urls.iter()
        .enumerate()
        .map(|(index, url)| {
            let url = url.as_str().filter(|url| !url.trim().is_empty())?;
            Some(
                page_path(root, id, index, url)
                    .to_string_lossy()
                    .into_owned(),
            )
        })
        .collect()
}

pub(super) async fn is_published(path: &Path) -> bool {
    let path = path.to_path_buf();
    tokio::task::spawn_blocking(move || is_published_file(&path))
        .await
        .unwrap_or(false)
}

pub(super) fn default_download_dir() -> PathBuf {
    crate::booru_download_and_diag::freya_default_downloads_dir()
}

/// Resolves complete local page files in `root`. Only a published, nonempty
/// file is reusable; a transfer's `.part` file never is.
pub(super) async fn find_local_download_pages(
    root: &Path,
    id: u64,
    urls: &[serde_json::Value],
) -> Vec<Option<String>> {
    let mut pages = Vec::with_capacity(urls.len());
    for (index, url) in urls.iter().enumerate() {
        let Some(url) = url.as_str().filter(|url| !url.trim().is_empty()) else {
            pages.push(None);
            continue;
        };
        let path = page_path(root, id, index, url);
        pages.push(
            is_published(&path)
                .await
                .then(|| path.to_string_lossy().into_owned()),
        );
    }
    pages
}

pub(super) async fn find_shared_asset_async(
    source: String,
    work_id: String,
    slot: String,
    preferred_formats: Vec<String>,
) -> Option<freya_download_core::SharedAssetEntry> {
    tokio::task::spawn_blocking(move || {
        let layout = active_freya_layout()?;
        let refs: Vec<&str> = preferred_formats.iter().map(String::as_str).collect();
        find_asset(&layout, &source, &work_id, &slot, &refs)
    })
    .await
    .ok()
    .flatten()
}

pub(super) async fn register_shared_asset_async(
    source: String,
    work_id: String,
    slot: String,
    variant: String,
    kind: SharedMediaKind,
    format: String,
    path: PathBuf,
    source_url: Option<String>,
) -> Result<Option<freya_download_core::SharedAssetEntry>, PtiloError> {
    tokio::task::spawn_blocking(move || {
        let Some(layout) = active_freya_layout() else {
            return Ok(None);
        };
        let _ = freya_core::ensure_root_skeleton(&layout);
        register_asset(
            &layout,
            RegisterAssetRequest {
                source: &source,
                work_id: &work_id,
                slot: &slot,
                variant: &variant,
                kind,
                format: &format,
                path: &path,
                source_url: source_url.as_deref(),
            },
        )
        .map_err(storage_error)
    })
    .await
    .map_err(storage_error)?
}

impl VendorPixivService {
    pub(super) async fn dispatch_file_download(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        match method {
            "download.find_shared_asset" => {
                let source = params
                    .get("source")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv")
                    .to_string();
                let work_id = required_work_id(params)?;
                let slot = required_str(params, "slot")?.to_string();
                let preferred: Vec<String> = params
                    .get("preferredFormats")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let found = find_shared_asset_async(source, work_id, slot, preferred).await;
                Ok(envelope(json!({
                    "asset": found,
                    "path": found.as_ref().map(|a| a.path.as_str()),
                })))
            }
            "download.register_shared_asset" => {
                let source = params
                    .get("source")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv")
                    .to_string();
                let work_id = required_work_id(params)?;
                let slot = required_str(params, "slot")?.to_string();
                let path_str = required_str(params, "path")?.to_string();
                let format = params
                    .get("format")
                    .and_then(Value::as_str)
                    .filter(|s| !s.trim().is_empty())
                    .map(ToOwned::to_owned)
                    .unwrap_or_else(|| extract_extension(&path_str));
                let variant = params
                    .get("variant")
                    .and_then(Value::as_str)
                    .unwrap_or(&format)
                    .to_string();
                let kind = params
                    .get("kind")
                    .and_then(Value::as_str)
                    .map(|k| SharedMediaKind::parse_label(k, &format))
                    .unwrap_or_else(|| SharedMediaKind::from_extension(&format));
                let source_url = params
                    .get("sourceUrl")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned);
                let saved = register_shared_asset_async(
                    source,
                    work_id,
                    slot,
                    variant,
                    kind,
                    format,
                    PathBuf::from(&path_str),
                    source_url,
                )
                .await?;
                Ok(envelope(json!({
                    "registered": saved.is_some(),
                    "asset": saved,
                    "path": path_str,
                })))
            }
            "download.list_shared_assets" => {
                let source = params
                    .get("source")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv")
                    .to_string();
                let work_id = required_work_id(params)?;
                let assets = tokio::task::spawn_blocking(move || {
                    active_freya_layout()
                        .map(|layout| list_work_assets(&layout, &source, &work_id))
                        .unwrap_or_default()
                })
                .await
                .unwrap_or_default();
                Ok(envelope(json!({ "assets": assets })))
            }
            "download.find_shared_page" => {
                let id = required_u64(params, "illustId")?;
                let index = required_u64(params, "pageIndex")? as usize;
                let url = params.get("mediaUrl").and_then(Value::as_str).unwrap_or("");
                let mut preferred = Vec::new();
                if !url.trim().is_empty() {
                    preferred.push(pixiv_client::downloader::extract_ext(url).to_string());
                }
                let found = find_shared_asset_async(
                    "pixiv".into(),
                    id.to_string(),
                    format!("p{index}"),
                    preferred,
                )
                .await;
                Ok(envelope(json!({
                    "path": found.map(|a| a.path),
                })))
            }
            "download.register_shared_page" => {
                let id = required_u64(params, "illustId")?;
                let index = required_u64(params, "pageIndex")? as usize;
                let path_str = required_str(params, "path")?.to_string();
                let ext = extract_extension(&path_str);
                let saved = register_shared_asset_async(
                    "pixiv".into(),
                    id.to_string(),
                    format!("p{index}"),
                    "original".into(),
                    SharedMediaKind::from_extension(&ext),
                    ext,
                    PathBuf::from(&path_str),
                    None,
                )
                .await?;
                Ok(envelope(json!({
                    "registered": saved.is_some(),
                    "path": path_str,
                })))
            }
            "download.local_pages" | "download.shared_paths" => {
                let id = required_u64(params, "illustId")?;
                let urls = params
                    .get("pageUrls")
                    .and_then(Value::as_array)
                    .map(Vec::as_slice)
                    .unwrap_or_default();
                let pages = if method == "download.shared_paths" {
                    let root = tokio::task::spawn_blocking(move || prepare_shared_dir(id))
                        .await
                        .ok()
                        .flatten();
                    root.map(|root| planned_paths(&root, id, urls))
                        .unwrap_or_default()
                } else {
                    let mut pages =
                        find_local_download_pages(&default_download_dir(), id, urls).await;
                    let work_id = id.to_string();
                    for (index, slot) in pages.iter_mut().enumerate() {
                        if let Some(asset) = find_shared_asset_async(
                            "pixiv".into(),
                            work_id.clone(),
                            format!("p{index}"),
                            Vec::new(),
                        )
                        .await
                        {
                            *slot = Some(asset.path);
                        }
                    }
                    pages
                };
                Ok(envelope(json!({ "pages": pages })))
            }
            "download.shared_page" => {
                let id = required_u64(params, "illustId")?;
                let index = required_u64(params, "pageIndex")? as usize;
                let url = required_str(params, "mediaUrl")?;
                let root = shared_dir(id)
                    .ok_or_else(|| storage_error("Freya shared downloads unavailable"))?;
                let path = page_path(&root, id, index, url);
                let size = self.fetch_shared_page(url, &path).await?;
                Ok(envelope(json!({ "path": path, "downloadedBytes": size })))
            }
            "download.illust" => self.download_illustration_files(method, params).await,
            "booru_download.execute_one" => {
                let media_url = required_str(params, "mediaUrl")?;
                let dest = required_str(params, "destFilePath")?;
                let source_id = params.get("sourceId").and_then(Value::as_str).unwrap_or("");
                let stored = if !source_id.is_empty() {
                    self.local
                        .with_conn(|c| {
                            crate::external_sites::bulk_and_challenge::load_site_session(
                                c, source_id,
                            )
                        })
                        .ok()
                        .flatten()
                } else {
                    None
                };
                // Referer / Cookie / UA derive from the source + stored session;
                // explicitly passed params still take priority.
                let now_ms = std::time::SystemTime::now()
                    .duration_since(std::time::UNIX_EPOCH)
                    .map(|d| d.as_millis() as i64)
                    .unwrap_or(0);
                let policy = crate::external_sites::download_headers::DownloadHeaderPolicy::resolve(
                    source_id,
                    media_url,
                    stored.as_ref(),
                    now_ms,
                    params.get("referer").and_then(Value::as_str),
                    params
                        .get("cookieHeader")
                        .or_else(|| params.get("cookie"))
                        .and_then(Value::as_str),
                    params.get("userAgent").and_then(Value::as_str),
                );
                let proxy = params.get("proxyUrl").and_then(Value::as_str);
                let canonical_key = params
                    .get("canonicalKey")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        let nid = params
                            .get("workId")
                            .or_else(|| params.get("nativeId"))
                            .or_else(|| params.get("postId"))
                            .and_then(|v| {
                                v.as_str()
                                    .map(ToOwned::to_owned)
                                    .or_else(|| v.as_u64().map(|n| n.to_string()))
                            })?;
                        if source_id.is_empty() {
                            None
                        } else {
                            Some(format!("{source_id}:{nid}"))
                        }
                    });
                if let Some(ref key) = canonical_key {
                    let _ = self.local.with_conn(|c| {
                        c.execute(
                            "UPDATE ptilo_booru_downloads SET state = 'RUNNING', errorMessage = NULL, updatedAt = ?1 WHERE canonicalKey = ?2;",
                            rusqlite::params![now_ms, key],
                        )
                        .map_err(storage_error)?;
                        Ok(())
                    });
                }
                let dl_res = crate::booru_download_and_diag::execute_range_download(
                    media_url,
                    dest,
                    policy.referer.as_deref(),
                    policy.cookie.as_deref(),
                    policy.user_agent.as_deref(),
                    proxy,
                )
                .await;
                let (downloaded, total, resumed) = match dl_res {
                    Ok(ok) => ok,
                    Err(err) => {
                        if let Some(ref key) = canonical_key {
                            let err_msg = err.to_string();
                            let part_len = std::fs::metadata(
                                crate::booru_download_and_diag::part_file_for(dest),
                            )
                            .map(|m| m.len() as i64)
                            .unwrap_or(0);
                            let _ = self.local.with_conn(|c| {
                                c.execute(
                                    "UPDATE ptilo_booru_downloads SET state = 'FAILED', downloadedBytes = ?1, errorMessage = ?2, updatedAt = ?3 WHERE canonicalKey = ?4;",
                                    rusqlite::params![part_len, err_msg, current_unix_ms(), key],
                                )
                                .map_err(storage_error)?;
                                Ok(())
                            });
                        }
                        return Err(err);
                    }
                };
                if let Some(ref key) = canonical_key {
                    let _ = self.local.with_conn(|c| {
                        c.execute(
                            "UPDATE ptilo_booru_downloads SET state = 'COMPLETED', downloadedBytes = ?1, totalBytes = ?2, destFilePath = ?3, errorMessage = NULL, updatedAt = ?4 WHERE canonicalKey = ?5;",
                            rusqlite::params![downloaded as i64, total.max(downloaded) as i64, dest, current_unix_ms(), key],
                        )
                        .map_err(storage_error)?;
                        Ok(())
                    });
                }
                // Automatically register external-site image/video downloads in
                // the Freya shared index when sourceId & workId are provided.
                if !source_id.is_empty()
                    && let Some(work_id) = params
                        .get("workId")
                        .or_else(|| params.get("nativeId"))
                        .or_else(|| params.get("postId"))
                        .and_then(|v| {
                            v.as_str()
                                .map(ToOwned::to_owned)
                                .or_else(|| v.as_u64().map(|n| n.to_string()))
                        })
                {
                    let ext = extract_extension(dest);
                    let kind = SharedMediaKind::from_extension(&ext);
                    let slot = params
                        .get("slot")
                        .and_then(Value::as_str)
                        .unwrap_or(if kind == SharedMediaKind::Video {
                            "video"
                        } else {
                            "p0"
                        })
                        .to_string();
                    let _ = register_shared_asset_async(
                        source_id.to_string(),
                        work_id,
                        slot,
                        ext.clone(),
                        kind,
                        ext,
                        PathBuf::from(dest),
                        Some(media_url.to_string()),
                    )
                    .await;
                }
                Ok(envelope(json!({
                    "destFilePath": dest,
                    "downloadedBytes": downloaded,
                    "totalBytes": total,
                    "resumedFromPart": resumed,
                    "state": "COMPLETED",
                })))
            }
            _ => unreachable!("unrouted download method"),
        }
    }

    async fn download_illustration_files(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let id = required_u64(params, "illustId")?;
        let explicit = params
            .get("outputDir")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(crate::booru_download_and_diag::expand_tilde_path);
        let relative_sub = params
            .get("relativePath")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(sanitize_relative_subpath);
        let size = params
            .get("size")
            .and_then(Value::as_str)
            .unwrap_or("original");
        let base_root = explicit.unwrap_or_else(|| {
            self.local
                .with_conn(|c| Ok(crate::booru_download_and_diag::resolve_default_downloads_root(Some(c))))
                .unwrap_or_else(|_| default_download_dir())
        });
        let dir = match relative_sub {
            Some(sub) if !sub.as_os_str().is_empty() => base_root.join(sub),
            _ => base_root.join("pixiv").join(id.to_string()),
        };
        let canonical_key = format!("pixiv:{id}");
        let initial_title = params
            .get("title")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| format!("作品 #{id}"));
        let now_ms = current_unix_ms();
        let _ = self.local.with_conn(|c| {
            crate::booru_download_and_diag::upsert_download_task(
                c,
                &canonical_key,
                "pixiv",
                &id.to_string(),
                "Pixiv",
                &initial_title,
                "",
                &dir.to_string_lossy(),
                "RUNNING",
                0,
                0,
                None,
                now_ms,
            )
        });

        let response = match self
            .call_with_refresh(async |api| api.illust_detail(id).await)
            .await
        {
            Ok(r) => r,
            Err(err) => {
                let err_msg = err.to_string();
                let _ = self.local.with_conn(|c| {
                    crate::booru_download_and_diag::upsert_download_task(
                        c,
                        &canonical_key,
                        "pixiv",
                        &id.to_string(),
                        "Pixiv",
                        &initial_title,
                        "",
                        &dir.to_string_lossy(),
                        "FAILED",
                        0,
                        0,
                        Some(&err_msg),
                        current_unix_ms(),
                    )
                });
                return Err(err);
            }
        };
        let detail = unwrap_api_data(response, method)?;
        let resolved_title = if detail.illust.title.trim().is_empty() {
            initial_title
        } else {
            detail.illust.title.clone()
        };
        let jobs = pixiv_client::downloader::resolve_download_tasks(&detail.illust, size, None);
        if jobs.is_empty() {
            let err_msg = "未找到可下载的原图链接";
            let _ = self.local.with_conn(|c| {
                crate::booru_download_and_diag::upsert_download_task(
                    c,
                    &canonical_key,
                    "pixiv",
                    &id.to_string(),
                    "Pixiv",
                    &resolved_title,
                    "",
                    &dir.to_string_lossy(),
                    "FAILED",
                    0,
                    0,
                    Some(err_msg),
                    current_unix_ms(),
                )
            });
            return Err(PtiloError::NotFound {
                message: err_msg.into(),
            });
        }
        let first_url = jobs[0].url.clone();
        let first_dest = dir.join(&jobs[0].filename);
        let _ = self.local.with_conn(|c| {
            crate::booru_download_and_diag::upsert_download_task(
                c,
                &canonical_key,
                "pixiv",
                &id.to_string(),
                "Pixiv",
                &resolved_title,
                &first_url,
                &first_dest.to_string_lossy(),
                "RUNNING",
                0,
                0,
                None,
                current_unix_ms(),
            )
        });

        let results: Vec<Result<(usize, String, String, u64), PtiloError>> =
            stream::iter(jobs.into_iter().enumerate().map(|(index, job)| {
                let dest = dir.join(&job.filename);
                async move {
                    let size_bytes = self.fetch_shared_page(&job.url, &dest).await?;
                    Ok((index, job.url, dest.to_string_lossy().into_owned(), size_bytes))
                }
            }))
            .buffered(4)
            .collect()
            .await;

        let mut files = Vec::with_capacity(results.len());
        let mut total_bytes: u64 = 0;
        for item in results {
            match item {
                Ok((index, media_url, path_str, bytes)) => {
                    total_bytes += bytes;
                    let ext = extract_extension(&path_str);
                    let _ = register_shared_asset_async(
                        "pixiv".into(),
                        id.to_string(),
                        format!("p{index}"),
                        size.to_string(),
                        SharedMediaKind::from_extension(&ext),
                        ext,
                        PathBuf::from(&path_str),
                        Some(media_url),
                    )
                    .await;
                    files.push(path_str);
                }
                Err(err) => {
                    let err_msg = err.to_string();
                    let _ = self.local.with_conn(|c| {
                        crate::booru_download_and_diag::upsert_download_task(
                            c,
                            &canonical_key,
                            "pixiv",
                            &id.to_string(),
                            "Pixiv",
                            &resolved_title,
                            &first_url,
                            &first_dest.to_string_lossy(),
                            "FAILED",
                            total_bytes as i64,
                            total_bytes as i64,
                            Some(&err_msg),
                            current_unix_ms(),
                        )
                    });
                    return Err(err);
                }
            }
        }

        let final_dest = files
            .first()
            .cloned()
            .unwrap_or_else(|| first_dest.to_string_lossy().into_owned());
        let _ = self.local.with_conn(|c| {
            crate::booru_download_and_diag::upsert_download_task(
                c,
                &canonical_key,
                "pixiv",
                &id.to_string(),
                "Pixiv",
                &resolved_title,
                &first_url,
                &final_dest,
                "COMPLETED",
                total_bytes as i64,
                total_bytes as i64,
                None,
                current_unix_ms(),
            )
        });

        Ok(envelope(json!({
            "illustId": id,
            "taskId": canonical_key,
            "outputPath": final_dest,
            "totalBytes": total_bytes,
            "files": files,
        })))
    }

    async fn fetch_shared_page(&self, url: &str, path: &Path) -> Result<u64, PtiloError> {
        if is_published(path).await {
            return Ok(tokio::fs::metadata(path)
                .await
                .map_err(storage_error)?
                .len());
        }
        let cfg = self.local.load_effective_network_config();
        let (bytes, _) = self.transport.fetch_image_bytes(url, &cfg).await?;
        publish_shared_page(path, &bytes).await
    }
}

fn required_work_id(params: &Value) -> Result<String, PtiloError> {
    if let Some(s) = params
        .get("workId")
        .or_else(|| params.get("illustId"))
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
    {
        return Ok(s.trim().to_string());
    }
    if let Some(n) = params
        .get("workId")
        .or_else(|| params.get("illustId"))
        .and_then(Value::as_u64)
    {
        return Ok(n.to_string());
    }
    Err(PtiloError::InvalidArgument {
        message: "missing required workId or illustId".into(),
    })
}

fn sanitize_relative_subpath(raw: &str) -> PathBuf {
    let mut out = PathBuf::new();
    for seg in raw.split(['/', '\\']) {
        let trimmed = seg.trim();
        if trimmed.is_empty() || trimmed == "." || trimmed == ".." {
            continue;
        }
        let cleaned: String = trimmed
            .chars()
            .map(|c| {
                if matches!(c, ':' | '*' | '?' | '"' | '<' | '>' | '|') || c.is_control() {
                    '_'
                } else {
                    c
                }
            })
            .collect();
        if !cleaned.is_empty() {
            out.push(cleaned);
        }
    }
    out
}

fn storage_error(error: impl std::fmt::Display) -> PtiloError {
    PtiloError::Storage {
        message: error.to_string(),
    }
}

async fn publish_shared_page(path: &Path, bytes: &[u8]) -> Result<u64, PtiloError> {
    let path = path.to_path_buf();
    let bytes = bytes.to_vec();
    tokio::task::spawn_blocking(move || atomic_write_bytes(&path, &bytes, true))
        .await
        .map_err(storage_error)?
        .map_err(storage_error)
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[tokio::test]
    async fn preserves_published_originals_and_rejects_empty_pages() {
        let root =
            std::env::temp_dir().join(format!("ptilo-shared-publish-{}", std::process::id()));
        let path = root.join("42_p0.jpg");
        assert!(publish_shared_page(&path, b"").await.is_err());
        assert_eq!(publish_shared_page(&path, b"first").await.unwrap(), 5);
        assert_eq!(publish_shared_page(&path, b"second").await.unwrap(), 5);
        assert_eq!(tokio::fs::read(&path).await.unwrap(), b"first");
        let mut contents = tokio::fs::read_dir(&root).await.unwrap();
        assert_eq!(contents.next_entry().await.unwrap().unwrap().path(), path);
        assert!(contents.next_entry().await.unwrap().is_none());
        tokio::fs::remove_dir_all(root).await.unwrap();
    }

    #[tokio::test]
    async fn reuses_only_complete_original_pages_in_their_own_slots() {
        let root = std::env::temp_dir().join(format!("ptilo-local-pages-{}", std::process::id()));
        tokio::fs::create_dir(&root).await.unwrap();
        tokio::fs::write(root.join("42_p0.jpg"), b"original")
            .await
            .unwrap();
        tokio::fs::write(root.join("42_p1.png.part"), b"partial")
            .await
            .unwrap();
        tokio::fs::write(root.join("42_p2.jpg"), b"").await.unwrap();
        tokio::fs::write(root.join("99_p1.png"), b"other work")
            .await
            .unwrap();
        let urls = [json!("a.jpg"), json!("b.png"), json!("c.jpg")];
        let pages = find_local_download_pages(&root, 42, &urls).await;
        tokio::fs::remove_dir_all(&root).await.unwrap();
        assert_eq!(
            pages,
            vec![
                Some(root.join("42_p0.jpg").to_string_lossy().into_owned()),
                None,
                None
            ]
        );
    }
}
