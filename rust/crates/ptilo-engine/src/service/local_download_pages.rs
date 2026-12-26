use std::path::{Path, PathBuf};

pub(super) use super::download_paths::{default_download_dir, prepare_shared_dir, shared_dir};
use super::*;

use freya_download_core::{
    RegisterAssetRequest, SharedMediaKind, SharedWorkMetadata, SharedWorkTag, active_freya_layout,
    atomic_write_bytes, export_caption_sidecar, extract_extension, find_asset,
    inject_jpeg_xmp_keywords, is_published_file, list_work_assets, read_work_metadata,
    register_asset, save_work_metadata,
};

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
            "download.get_work_metadata" => {
                let source = params
                    .get("source")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv")
                    .to_string();
                let work_id = required_work_id(params)?;
                let (metadata, assets) = tokio::task::spawn_blocking(move || {
                    let Some(layout) = active_freya_layout() else {
                        return (None, Vec::new());
                    };
                    let meta = read_work_metadata(&layout, &source, &work_id);
                    let assets = list_work_assets(&layout, &source, &work_id);
                    (meta, assets)
                })
                .await
                .unwrap_or((None, Vec::new()));
                Ok(envelope(json!({
                    "metadata": metadata,
                    "assets": assets,
                })))
            }
            "download.save_work_metadata" => {
                let source = params
                    .get("source")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv")
                    .to_string();
                let work_id = required_work_id(params)?;
                let raw_meta = params
                    .get("metadata")
                    .cloned()
                    .unwrap_or_else(|| params.clone());
                let mut meta: SharedWorkMetadata =
                    serde_json::from_value(raw_meta).map_err(|e| PtiloError::InvalidArgument {
                        message: format!("invalid metadata payload: {e}"),
                    })?;
                if meta.work_id.trim().is_empty() {
                    meta.work_id = work_id.clone();
                }
                if meta.source.trim().is_empty() {
                    meta.source = source.clone();
                }
                let saved = tokio::task::spawn_blocking(move || {
                    let Some(layout) = active_freya_layout() else {
                        return Ok(None);
                    };
                    let _ = freya_core::ensure_root_skeleton(&layout);
                    save_work_metadata(&layout, &source, &work_id, meta)
                        .map(Some)
                        .map_err(storage_error)
                })
                .await
                .map_err(storage_error)??;
                Ok(envelope(json!({
                    "saved": saved.is_some(),
                    "metadata": saved,
                })))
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
                let credentials = self.external_site_credentials(params, source_id);
                let cache_path = params.get("existingCachePath").and_then(Value::as_str);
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
                let attachment_slot = canonical_key.as_deref().and_then(|key| {
                    let slot = crate::booru_download_and_diag::video_attachment_slot(media_url);
                    key.rsplit_once(':')
                        .is_some_and(|(_, suffix)| suffix == slot)
                        .then_some(slot)
                });
                if let Some(ref key) = canonical_key {
                    let claimed = self.local.with_conn(|c| {
                        c.execute(
                            "UPDATE ptilo_booru_downloads SET state = 'RUNNING', errorMessage = NULL, updatedAt = ?1 WHERE canonicalKey = ?2 AND state != 'RUNNING';",
                            rusqlite::params![now_ms, key],
                        )
                        .map_err(storage_error)
                    });
                    if attachment_slot.is_some() && claimed? == 0 {
                        return Err(storage_error("Video download is already running"));
                    }
                }
                let cache_reused = if let Some(cache_path) = cache_path {
                    super::external_cache::copy_external_image_cache(cache_path, dest).await?
                } else {
                    false
                };
                let dl_res = if cache_reused {
                    let size = tokio::fs::metadata(dest)
                        .await
                        .map(|metadata| metadata.len())
                        .unwrap_or(0);
                    Ok((size, size, false))
                } else {
                    crate::booru_download_and_diag::execute_range_download_with_credentials(
                        media_url,
                        dest,
                        policy.referer.as_deref(),
                        policy.cookie.as_deref(),
                        policy.user_agent.as_deref(),
                        &credentials,
                    )
                    .await
                };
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
                            let ts = current_unix_ms();
                            let _ = self.local.with_conn(|c| {
                                c.execute(
                                    "UPDATE ptilo_booru_downloads SET state = 'FAILED', downloadedBytes = ?1, errorMessage = ?2, updatedAt = ?3 WHERE canonicalKey = ?4;",
                                    rusqlite::params![part_len, err_msg, ts, key],
                                )
                                .map_err(storage_error)?;
                                let _ = crate::booru_download_and_diag::record_history_from_task_key(
                                    c, key, ts, None, false,
                                );
                                Ok(())
                            });
                        }
                        return Err(err);
                    }
                };
                if let Some(ref key) = canonical_key {
                    let ts = current_unix_ms();
                    let _ = self.local.with_conn(|c| {
                        c.execute(
                            "UPDATE ptilo_booru_downloads SET state = 'COMPLETED', downloadedBytes = ?1, totalBytes = ?2, destFilePath = ?3, errorMessage = NULL, updatedAt = ?4 WHERE canonicalKey = ?5;",
                            rusqlite::params![downloaded as i64, total.max(downloaded) as i64, dest, ts, key],
                        )
                        .map_err(storage_error)?;
                        let _ = crate::booru_download_and_diag::record_history_from_task_key(
                            c, key, ts, None, true,
                        );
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
                    let kind = if attachment_slot.is_some() {
                        SharedMediaKind::Video
                    } else {
                        SharedMediaKind::from_extension(&ext)
                    };
                    let slot = attachment_slot.unwrap_or_else(|| {
                        params
                            .get("slot")
                            .and_then(Value::as_str)
                            .unwrap_or(if kind == SharedMediaKind::Video {
                                "video"
                            } else {
                                "p0"
                            })
                            .to_string()
                    });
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
                    "cacheReused": cache_reused,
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
        let dir = super::download_paths::resolve_download_dir(
            &self.local,
            params,
            &Path::new("pixiv").join(id.to_string()),
        );
        let size = params
            .get("size")
            .and_then(Value::as_str)
            .unwrap_or("original");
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
                    Ok((
                        index,
                        job.url,
                        dest.to_string_lossy().into_owned(),
                        size_bytes,
                    ))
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

        let work_meta = build_shared_work_metadata(&detail.illust, &files);
        let write_xmp = params
            .get("writeTagsToImageExif")
            .and_then(Value::as_bool)
            .unwrap_or_else(|| {
                read_bool_setting(&self.local, "download.writeTagsToImageExif", true)
            });
        let auto_caption = params
            .get("autoExportIllustCaption")
            .and_then(Value::as_bool)
            .unwrap_or_else(|| {
                read_bool_setting(&self.local, "download.autoExportIllustCaption", false)
            });
        let meta_for_save = work_meta.clone();
        let files_for_post = files.clone();
        let caption_file = tokio::task::spawn_blocking(move || {
            if let Some(layout) = active_freya_layout() {
                let _ = freya_core::ensure_root_skeleton(&layout);
                let _ = save_work_metadata(
                    &layout,
                    "pixiv",
                    &meta_for_save.work_id.clone(),
                    meta_for_save.clone(),
                );
            }
            if write_xmp {
                let tag_names = meta_for_save.tag_names();
                if !tag_names.is_empty() {
                    for file_path in &files_for_post {
                        let _ = inject_jpeg_xmp_keywords(Path::new(file_path), &tag_names);
                    }
                }
            }
            if auto_caption
                && let Some(first_file) = files_for_post.first()
                && let Ok(txt_path) = export_caption_sidecar(Path::new(first_file), &meta_for_save)
            {
                return Some(txt_path.to_string_lossy().into_owned());
            }
            None::<String>
        })
        .await
        .ok()
        .flatten();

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
            "captionFile": caption_file,
            "metadata": work_meta,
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

fn read_bool_setting(local: &LocalEngine, key: &str, default_val: bool) -> bool {
    local
        .with_conn(|c| {
            let raw: Result<String, _> = c.query_row(
                "SELECT value FROM ptilo_settings_kv WHERE key = ?1 LIMIT 1;",
                rusqlite::params![key],
                |r| r.get(0),
            );
            match raw {
                Ok(v) => {
                    let lowered = v.trim().to_ascii_lowercase();
                    Ok(matches!(lowered.as_str(), "true" | "1" | "yes" | "on"))
                }
                Err(_) => Ok(default_val),
            }
        })
        .unwrap_or(default_val)
}

fn build_shared_work_metadata(
    illust: &pixiv_client::models::illust::Illust,
    local_files: &[String],
) -> SharedWorkMetadata {
    let author_id = illust
        .user
        .as_ref()
        .and_then(|u| u.id)
        .map(|id| id.to_string())
        .unwrap_or_default();
    let author_name = illust
        .user
        .as_ref()
        .and_then(|u| u.name.clone())
        .unwrap_or_default();
    let author_account = illust
        .user
        .as_ref()
        .and_then(|u| u.account.clone())
        .unwrap_or_default();
    let author_avatar_url = illust
        .user
        .as_ref()
        .and_then(|u| u.profile_image_urls.as_ref())
        .and_then(|p| p.medium.clone())
        .unwrap_or_default();
    let tags = illust
        .tags
        .as_ref()
        .map(|list| {
            list.iter()
                .map(|t| SharedWorkTag {
                    name: t.name.clone(),
                    translated_name: t.translated_name.clone(),
                })
                .collect()
        })
        .unwrap_or_default();
    let work_type = illust
        .r#type
        .as_ref()
        .map(|t| format!("{t:?}").to_ascii_lowercase())
        .unwrap_or_else(|| "illust".to_string());
    let preview_url = illust
        .image_urls
        .as_ref()
        .and_then(|u| {
            u.large
                .clone()
                .or_else(|| u.medium.clone())
                .or_else(|| u.square_medium.clone())
        })
        .unwrap_or_default();
    let mut page_urls: Vec<String> = Vec::new();
    if let Some(pages) = illust.meta_pages.as_ref() {
        for p in pages {
            if let Some(u) = p.image_urls.as_ref() {
                if let Some(url) = u
                    .original
                    .clone()
                    .or_else(|| u.large.clone())
                    .or_else(|| u.medium.clone())
                {
                    page_urls.push(url);
                }
            }
        }
    }
    if page_urls.is_empty()
        && let Some(single) = illust
            .meta_single_page
            .as_ref()
            .and_then(|m| m.original_image_url.clone())
    {
        page_urls.push(single);
    }
    if page_urls.is_empty() && !preview_url.is_empty() {
        page_urls.push(preview_url.clone());
    }
    let is_r18 = illust.x_restrict.unwrap_or(0) > 0
        || illust.tags.as_ref().is_some_and(|list| {
            list.iter().any(|t| {
                t.name.eq_ignore_ascii_case("R-18") || t.name.eq_ignore_ascii_case("R-18G")
            })
        });
    let is_ai = illust.illust_ai_type.unwrap_or(0) == 2;
    let create_date = illust
        .create_date
        .map(|d| d.to_rfc3339())
        .unwrap_or_default();
    SharedWorkMetadata {
        work_id: illust.id.to_string(),
        source: "pixiv".to_string(),
        title: illust.title.clone(),
        caption: illust.caption.clone().unwrap_or_default(),
        author_id,
        author_name,
        author_account,
        author_avatar_url,
        tags,
        work_type,
        page_count: illust
            .page_count
            .unwrap_or_else(|| local_files.len().max(1) as u32),
        width: illust.width.unwrap_or(0),
        height: illust.height.unwrap_or(0),
        total_bookmarks: illust.total_bookmarks.unwrap_or(0),
        total_views: illust.total_view.unwrap_or(0),
        create_date,
        is_r18,
        is_ai,
        source_url: format!("https://www.pixiv.net/artworks/{}", illust.id),
        preview_url,
        page_urls,
        series_id: illust.series.as_ref().map(|s| s.id.to_string()),
        series_title: illust.series.as_ref().map(|s| s.title.clone()),
        downloaded_by: "ptilo".to_string(),
        origin_tags: Vec::new(),
        updated_at_ms: current_unix_ms(),
    }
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
#[path = "local_download_pages_tests.rs"]
mod tests;
