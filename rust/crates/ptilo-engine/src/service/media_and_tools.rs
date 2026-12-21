mod external_credentials;

use super::*;

impl VendorPixivService {
    pub(super) async fn dispatch_media_and_tools(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        match method {
            "pawchive.account_login" | "pawchive.account_validate" => {
                let source_id = params.get("sourceId").and_then(Value::as_str).unwrap_or("pawchive");
                let engine_raw = params.get("engine").and_then(Value::as_str).unwrap_or("pawchive");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                if engine != crate::external_sites::ExternalSiteEngine::Pawchive {
                    return Err(PtiloError::InvalidArgument { message: "Pawchive account RPC requires the pawchive engine".into() });
                }
                // Account credentials are only sent to Pawchive's official origin.
                // Browsing mirrors must never receive a pasted cookie or password.
                let base_url = crate::external_sites::pawchive::pawchive_default_base();
                let creds = self.external_site_credentials(params, source_id);
                let result = if method == "pawchive.account_login" {
                    crate::external_sites::pawchive::account::login(
                        &base_url,
                        params.get("username").and_then(Value::as_str).unwrap_or(""),
                        params.get("password").and_then(Value::as_str).unwrap_or(""),
                        &creds,
                    ).await
                } else {
                    crate::external_sites::pawchive::account::validate(
                        &base_url,
                        params.get("cookie").and_then(Value::as_str).unwrap_or(""),
                        params.get("username").and_then(Value::as_str).unwrap_or(""),
                        &creds,
                    ).await
                };
                Ok(envelope(result))
            }
            "media.fetch_image" => {
                let url = required_str(params, "url")?;
                let cache_dir = params
                    .get("cacheDir")
                    .and_then(Value::as_str)
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(MediaPipeline::default_cache_dir);
                let cfg = self.local.load_effective_network_config();
                let (target_path, size_bytes, cached) = self
                    .media
                    .fetch_to_cache(&self.transport, url, &cache_dir, &cfg, false)
                    .await?;
                Ok(json!({
                    "url": url,
                    "path": target_path.to_string_lossy(),
                    "sizeBytes": size_bytes,
                    "cached": cached,
                }))
            }
            "media.fetch_external_image" => {
                let url = required_str(params, "url")?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("external");
                let cache_dir = params
                    .get("cacheDir")
                    .and_then(Value::as_str)
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(MediaPipeline::default_cache_dir);
                let cache_key = params.get("cacheKey").and_then(Value::as_str);
                let is_thumbnail = params
                    .get("isThumbnail")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let headers: Vec<(String, String)> = params
                    .get("headers")
                    .and_then(Value::as_object)
                    .map(|obj| {
                        obj.iter()
                            .filter_map(|(k, v)| {
                                v.as_str().map(|s| (k.clone(), s.to_owned()))
                            })
                            .collect()
                    })
                    .unwrap_or_default();
                let creds = self.external_site_credentials(params, source_id);
                let (target_path, size_bytes, cached) = self
                    .media
                    .fetch_external_to_cache(
                        source_id,
                        url,
                        &headers,
                        &cache_dir,
                        cache_key,
                        is_thumbnail,
                        &creds,
                    )
                    .await?;
                Ok(json!({
                    "url": url,
                    "path": target_path.to_string_lossy(),
                    "sizeBytes": size_bytes,
                    "cached": cached,
                }))
            }
            "media.prefetch_images" => {
                let urls: Vec<String> = params
                    .get("urls")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let cache_dir = params
                    .get("cacheDir")
                    .and_then(Value::as_str)
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(MediaPipeline::default_cache_dir);
                let max_count =
                    params.get("maxCount").and_then(Value::as_u64).unwrap_or(12) as usize;
                let cfg = self.local.load_effective_network_config();
                let scheduled = self.media.spawn_prefetch(
                    Arc::clone(&self.transport),
                    urls,
                    cache_dir,
                    cfg,
                    max_count,
                );
                Ok(envelope(json!({ "scheduled": scheduled })))
            }
            "media.cache_stats" => {
                let cache_dir = params
                    .get("cacheDir")
                    .and_then(Value::as_str)
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(MediaPipeline::default_cache_dir);
                Ok(envelope(
                    media_pipeline::compute_cache_stats(&cache_dir).await?,
                ))
            }
            "media.cache_clear" => {
                let cache_dir = params
                    .get("cacheDir")
                    .and_then(Value::as_str)
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(MediaPipeline::default_cache_dir);
                Ok(envelope(
                    media_pipeline::clear_disk_cache(&cache_dir).await?,
                ))
            }
            "media.cache_prune" => {
                let cache_dir = params
                    .get("cacheDir")
                    .and_then(Value::as_str)
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(MediaPipeline::default_cache_dir);
                let max_bytes = params
                    .get("maxBytes")
                    .and_then(Value::as_u64)
                    .unwrap_or(512 * 1024 * 1024);
                Ok(envelope(
                    media_pipeline::prune_disk_cache_lru(&cache_dir, max_bytes).await?,
                ))
            }
            "illustration.ugoira_to_gif" => {
                let zip_path = required_str(params, "zipPath")?;
                let output_gif_path = required_str(params, "outputGifPath")?;
                let frame_delays: Vec<(String, u32)> = params
                    .get("frames")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(|item| {
                                let file = item.get("file")?.as_str()?.to_string();
                                let delay = item.get("delay")?.as_u64()? as u32;
                                Some((file, delay))
                            })
                            .collect()
                    })
                    .unwrap_or_default();
                let zip_bytes =
                    tokio::fs::read(zip_path)
                        .await
                        .map_err(|e| PtiloError::Storage {
                            message: format!("failed to read ugoira zip {zip_path}: {e}"),
                        })?;
                let gif_bytes = tokio::task::spawn_blocking(move || {
                    crate::ugoira::ugoira_zip_to_gif(&zip_bytes, &frame_delays)
                })
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("ugoira gif encode task join failed: {e}"),
                })?
                .map_err(|e| PtiloError::Internal {
                    message: format!("ugoira gif encode failed: {e}"),
                })?;
                tokio::fs::write(output_gif_path, &gif_bytes)
                    .await
                    .map_err(|e| PtiloError::Storage {
                        message: format!("failed to write gif {output_gif_path}: {e}"),
                    })?;
                Ok(envelope(json!({
                    "outputGifPath": output_gif_path,
                    "sizeBytes": gif_bytes.len(),
                })))
            }
            "illustration.ugoira_resolve_gif" => {
                let illust_id = required_u64(params, "illustId")?;
                if let Some(shared_gif) = local_download_pages::find_shared_asset_async(
                    "pixiv".into(),
                    illust_id.to_string(),
                    "ugoira".into(),
                    vec!["gif".into()],
                )
                .await
                {
                    if let Ok(existing_bytes) = tokio::fs::read(&shared_gif.path).await
                        && existing_bytes.starts_with(b"GIF8")
                    {
                        let _ = self.local.try_dispatch(
                            "ugoira.cache_put",
                            &json!({
                                "illustId": illust_id,
                                "filePath": shared_gif.path,
                                "byteSize": existing_bytes.len(),
                                "corrupt": false,
                            }),
                        );
                        return Ok(envelope(json!({
                            "illustId": illust_id,
                            "gifPath": shared_gif.path,
                            "sizeBytes": existing_bytes.len(),
                            "cached": true,
                        })));
                    }
                }
                let cache_dir = params
                    .get("cacheDir")
                    .and_then(Value::as_str)
                    .filter(|s| !s.trim().is_empty())
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(|| std::env::temp_dir().join("ptilo_ugoira_gif_cache"));
                tokio::fs::create_dir_all(&cache_dir)
                    .await
                    .map_err(|e| PtiloError::Storage {
                        message: format!("failed to create ugoira cache dir: {e}"),
                    })?;
                let gif_path = cache_dir.join(format!("ugoira_{illust_id}.gif"));
                if let Ok(existing_bytes) = tokio::fs::read(&gif_path).await
                    && existing_bytes.starts_with(b"GIF8")
                {
                    let gif_str = gif_path.to_string_lossy().into_owned();
                    let _ = local_download_pages::register_shared_asset_async(
                        "pixiv".into(),
                        illust_id.to_string(),
                        "ugoira".into(),
                        "gif".into(),
                        freya_download_core::SharedMediaKind::Animation,
                        "gif".into(),
                        gif_path.clone(),
                        None,
                    )
                    .await;
                    let _ = self.local.try_dispatch(
                        "ugoira.cache_put",
                        &json!({
                            "illustId": illust_id,
                            "filePath": gif_str,
                            "byteSize": existing_bytes.len(),
                            "corrupt": false,
                        }),
                    );
                    return Ok(envelope(json!({
                        "illustId": illust_id,
                        "gifPath": gif_str,
                        "sizeBytes": existing_bytes.len(),
                        "cached": true,
                    })));
                }
                let meta_resp = self
                    .call_with_refresh(async |api| api.ugoira_metadata(illust_id).await)
                    .await?;
                let meta_data = unwrap_api_data(meta_resp, method)?;
                let mapped_meta = mapper::map_ugoira_metadata(&meta_data);
                let zip_url = mapped_meta
                    .get("zipUrl")
                    .and_then(Value::as_str)
                    .filter(|s| !s.trim().is_empty())
                    .ok_or_else(|| PtiloError::NotFound {
                        message: format!("missing ugoira zipUrl for illust {illust_id}"),
                    })?;
                let frame_delays: Vec<(String, u32)> = mapped_meta
                    .get("frames")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(|item| {
                                let file = item.get("file")?.as_str()?.to_string();
                                let delay = item.get("delay")?.as_u64()? as u32;
                                Some((file, delay))
                            })
                            .collect()
                    })
                    .unwrap_or_default();
                let total_duration_ms: u64 = frame_delays.iter().map(|(_, d)| u64::from(*d)).sum();
                let zip_filename = format!("ugoira_{illust_id}.zip");
                let zip_path = cache_dir.join(&zip_filename);
                let zip_bytes = if let Ok(bytes) = tokio::fs::read(&zip_path).await
                    && !bytes.is_empty()
                {
                    bytes
                } else {
                    let cfg = self.local.load_effective_network_config();
                    self.transport
                        .download_image_to_path(zip_url, &zip_path, &cfg)
                        .await?;
                    tokio::fs::read(&zip_path)
                        .await
                        .map_err(|e| PtiloError::Storage {
                            message: format!("failed to read downloaded ugoira zip: {e}"),
                        })?
                };
                let frame_count = frame_delays.len();
                let gif_bytes = tokio::task::spawn_blocking(move || {
                    crate::ugoira::ugoira_zip_to_gif(&zip_bytes, &frame_delays)
                })
                .await
                .map_err(|e| PtiloError::Internal {
                    message: format!("ugoira gif encode task join failed for {illust_id}: {e}"),
                })?
                .map_err(|e| PtiloError::Internal {
                    message: format!("ugoira gif encode failed for {illust_id}: {e}"),
                })?;
                let tmp_path = cache_dir.join(format!("ugoira_{illust_id}.gif.tmp"));
                tokio::fs::write(&tmp_path, &gif_bytes)
                    .await
                    .map_err(|e| PtiloError::Storage {
                        message: format!("failed to write temp gif: {e}"),
                    })?;
                tokio::fs::rename(&tmp_path, &gif_path)
                    .await
                    .map_err(|e| PtiloError::Storage {
                        message: format!("failed to commit ugoira gif: {e}"),
                    })?;
                let gif_str = gif_path.to_string_lossy().into_owned();
                let _ = local_download_pages::register_shared_asset_async(
                    "pixiv".into(),
                    illust_id.to_string(),
                    "ugoira".into(),
                    "gif".into(),
                    freya_download_core::SharedMediaKind::Animation,
                    "gif".into(),
                    gif_path.clone(),
                    None,
                )
                .await;
                let _ = self.local.try_dispatch(
                    "ugoira.cache_put",
                    &json!({
                        "illustId": illust_id,
                        "filePath": gif_str,
                        "byteSize": gif_bytes.len(),
                        "corrupt": false,
                    }),
                );
                Ok(envelope(json!({
                    "illustId": illust_id,
                    "gifPath": gif_str,
                    "frameCount": frame_count,
                    "totalDurationMs": total_duration_ms,
                    "frames": mapped_meta["frames"],
                    "sizeBytes": gif_bytes.len(),
                    "cached": false,
                })))
            }
            "booru.diagnose_site" => {
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("booru");
                let credentials = self.external_site_credentials(params, source_id);
                let data = crate::booru_download_and_diag::diagnose_booru_site(
                    params,
                    &credentials,
                )
                .await?;
                Ok(envelope(data))
            }
            "booru.network_benchmark" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let credentials = self.external_site_credentials(params, source_id);
                let base_url = credentials.effective_base(
                    engine,
                    source_id,
                    params.get("baseUrl").and_then(Value::as_str).unwrap_or(""),
                );
                let system_proxy_url = self
                    .local
                    .load_effective_network_config()
                    .explicit_proxy_url()
                    .unwrap_or_default();
                let results = crate::external_sites::benchmark_site_network(
                    &credentials,
                    source_id,
                    &base_url,
                    &system_proxy_url,
                )
                .await;
                let selected_index = ptilo_network::select_best_network_benchmark(&results);
                Ok(envelope(json!({
                    "sourceId": ptilo_network::normalize_source_id(source_id),
                    "results": results,
                    "selectedIndex": selected_index,
                    "selectedPolicy": selected_index.and_then(|index| results.get(index)).map(|result| result.policy.clone()),
                })))
            }
            "booru.verify_account" => {
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("booru");
                let credentials = self.external_site_credentials(params, source_id);
                let data = crate::booru_download_and_diag::verify_booru_account(
                    params,
                    &credentials,
                )
                .await?;
                Ok(envelope(data))
            }
            "booru_download.execute_batch" => {
                let out = crate::external_sites::bulk_and_challenge::execute_bulk_download_batch(
                    &self.local,
                    params,
                    |params, source_id| self.external_site_credentials(params, source_id),
                )
                .await?;
                Ok(envelope(out))
            }
            "system.resolve_pixiv_ip" => {
                let cfg = self.local.load_effective_network_config();
                let ips = self
                    .transport
                    .dns()
                    .resolve_host_ips("app-api.pixiv.net", &cfg)
                    .await;
                let ip = ips
                    .into_iter()
                    .next()
                    .map(|ip| ip.to_string())
                    .ok_or_else(|| PtiloError::Internal {
                        message: "failed to resolve app-api.pixiv.net IP".into(),
                    })?;
                Ok(envelope(json!({ "ip": ip })))
            }
            "booru.search" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let tags: Vec<String> = params
                    .get("tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let query = params
                    .get("query")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .to_string();
                let page = params.get("page").and_then(Value::as_u64).unwrap_or(1) as u32;
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(30) as u32;
                let sort = params
                    .get("sort")
                    .and_then(Value::as_str)
                    .unwrap_or("date_desc")
                    .to_string();
                let cursor = params
                    .get("cursor")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned);
                let creator_service = params
                    .get("creatorService")
                    .or_else(|| params.get("service"))
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned);
                let ratings: Vec<String> = params
                    .get("ratings")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let force_refresh = params
                    .get("forceRefresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let cache_key = format!(
                    "booru_search:{}:{}:{}:{}:{}:{}:{}:{}:{:?}",
                    source_id,
                    engine_raw,
                    base_url,
                    tags.join(","),
                    query,
                    page,
                    limit,
                    sort,
                    (cursor.as_deref(), creator_service.as_deref(), &ratings),
                );
                let (data, _) = self
                    .cache
                    .get_or_fetch(
                        &cache_key,
                        std::time::Duration::from_secs(90),
                        force_refresh,
                        || async {
                            let creds = self.external_site_credentials(params, source_id);
                            let req = crate::external_sites::ExternalSearchRequest {
                                engine,
                                source_id: source_id.to_string(),
                                base_url: base_url.to_string(),
                                tags,
                                query,
                                page,
                                limit,
                                sort,
                                cursor,
                                creator_service,
                                ratings,
                                credentials: creds,
                            };
                            let res = crate::external_sites::search_external_site(&req).await?;
                            if matches!(
                                engine,
                                crate::external_sites::ExternalSiteEngine::Pawchive
                                    | crate::external_sites::ExternalSiteEngine::CreatorArchive
                            ) {
                                crate::dictionary_enrichment::record_pawchive_posts(
                                    &self.local.dictionary,
                                    source_id,
                                    &res.items,
                                );
                            }
                            let items: Vec<Value> = res
                                .items
                                .iter()
                                .map(crate::external_sites::ExternalPostItem::to_summary_json)
                                .collect();
                            Ok(json!({
                                "items": items,
                                "nextCursor": res.next_cursor,
                                "hasNextPage": res.has_next_page,
                                "plan": res.plan,
                            }))
                        },
                    )
                    .await?;
                Ok(envelope(data))
            }
            "booru.post_detail" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let post_id = required_str(params, "postId")?;
                let creds = self.external_site_credentials(params, source_id);
                let post = crate::external_sites::fetch_external_post_detail(
                    engine, source_id, base_url, post_id, &creds,
                )
                .await?;
                self.record_external_post_identity(source_id, &post);
                Ok(envelope(post.to_summary_json()))
            }
            "booru.post_comments" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let creds = self.external_site_credentials(params, source_id);
                let post_id = required_str(params, "postId")?;
                let comments =
                    crate::external_sites::capabilities_and_discovery::fetch_unified_post_comments(
                        engine, source_id, base_url, post_id, &creds,
                    )
                    .await?;
                Ok(envelope(json!({ "items": comments })))
            }
            "booru.capabilities" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                Ok(envelope(
                    crate::external_sites::capabilities_and_discovery::site_capabilities_json(
                        engine, source_id,
                    ),
                ))
            }
            "booru.autocomplete" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let query = params.get("query").and_then(Value::as_str).unwrap_or("");
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(20) as u32;
                let creds = self.external_site_credentials(params, source_id);
                let items = crate::external_sites::capabilities_and_discovery::autocomplete_tags(
                    engine, source_id, base_url, query, limit, &creds,
                )
                .await?;
                Ok(envelope(json!({ "items": items })))
            }
            "booru.popular" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let range = params.get("range").and_then(Value::as_str).unwrap_or("day");
                let date = params.get("date").and_then(Value::as_str);
                let page = params.get("page").and_then(Value::as_u64).unwrap_or(1) as u32;
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(30) as u32;
                let ratings = params
                    .get("ratings")
                    .and_then(Value::as_array)
                    .into_iter()
                    .flatten()
                    .filter_map(Value::as_str)
                    .map(str::to_owned)
                    .collect::<Vec<_>>();
                let force_refresh = params
                    .get("forceRefresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let cache_key = format!(
                    "booru_popular:{}:{}:{}:{}:{:?}:{}:{}:{:?}",
                    source_id, engine_raw, base_url, range, date, page, limit, &ratings
                );
                let (data, _) = self
                    .cache
                    .get_or_fetch(
                        &cache_key,
                        std::time::Duration::from_secs(90),
                        force_refresh,
                        || async {
                            let creds = self.external_site_credentials(params, source_id);
                            let res = crate::external_sites::capabilities_and_discovery::fetch_popular_posts(
                                engine, source_id, base_url, range, date, page, limit, &ratings, &creds,
                            )
                            .await?;
                            let items: Vec<Value> = res
                                .items
                                .iter()
                                .map(crate::external_sites::ExternalPostItem::to_summary_json)
                                .collect();
                            Ok(json!({
                                "items": items,
                                "nextCursor": res.next_cursor,
                                "hasNextPage": res.has_next_page,
                                "plan": res.plan,
                            }))
                        },
                    )
                    .await?;
                Ok(envelope(data))
            }
            "booru.post_notes" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let post_id = required_str(params, "postId")?;
                let creds = self.external_site_credentials(params, source_id);
                let notes = crate::external_sites::capabilities_and_discovery::fetch_post_notes(
                    engine, source_id, base_url, post_id, &creds,
                )
                .await?;
                Ok(envelope(json!({ "items": notes })))
            }
            "booru.related_posts" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let post_id = required_str(params, "postId")?;
                let seed_tags: Vec<String> = params
                    .get("tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(18) as u32;
                let creds = self.external_site_credentials(params, source_id);
                let posts = crate::external_sites::capabilities_and_discovery::fetch_related_posts(
                    engine, source_id, base_url, post_id, &seed_tags, limit, &creds,
                )
                .await?;
                let items: Vec<Value> = posts
                    .iter()
                    .map(crate::external_sites::ExternalPostItem::to_summary_json)
                    .collect();
                Ok(envelope(json!({ "items": items })))
            }
            "booru.blacklist_eval" => Ok(envelope(
                crate::external_sites::blacklist_and_dtext::eval_blacklist_rpc(params),
            )),
            "booru.parse_dtext" => {
                let text = params.get("text").and_then(Value::as_str).unwrap_or("");
                let base_url = params.get("baseUrl").and_then(Value::as_str);
                let markdown = crate::external_sites::blacklist_and_dtext::parse_dtext_to_markdown(
                    text, base_url,
                );
                let plain = crate::external_sites::blacklist_and_dtext::strip_dtext_and_html(text);
                Ok(envelope(json!({
                    "markdown": markdown,
                    "plain": plain,
                })))
            }
            "booru.extract_cloud_links" => {
                let content = params.get("content").and_then(Value::as_str);
                let source = params.get("source").and_then(Value::as_str);
                let embed_url = params.get("embedUrl").and_then(Value::as_str);
                let embed_title = params.get("embedTitle").and_then(Value::as_str);
                let links = crate::external_sites::blacklist_and_dtext::extract_cloud_links(
                    content,
                    source,
                    embed_url,
                    embed_title,
                );
                let cleaned = content
                    .map(crate::external_sites::blacklist_and_dtext::clean_commentary_html)
                    .unwrap_or_default();
                Ok(envelope(json!({
                    "items": links,
                    "cleanedText": cleaned,
                })))
            }
            "booru.fanout_search" => {
                let mut req = crate::external_sites::fanout::parse_fanout_rpc_params(params)?;
                for target in &mut req.sources {
                    let raw = serde_json::to_value(&target.credentials).unwrap_or_default();
                    target.credentials = self.external_site_credentials(&raw, &target.source_id);
                }
                let res = crate::external_sites::fanout::fanout_search(&req).await?;
                Ok(envelope(
                    crate::external_sites::fanout::fanout_response_to_json(&res),
                ))
            }
            "booru.artist_commentary" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let post_id = required_str(params, "postId")?;
                let creds = self.external_site_credentials(params, source_id);
                let commentary =
                    crate::external_sites::commentary_and_wiki::fetch_artist_commentary(
                        engine, source_id, base_url, post_id, &creds,
                    )
                    .await?;
                Ok(envelope(json!({ "commentary": commentary })))
            }
            "booru.wiki" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let title = required_str(params, "title")?;
                let creds = self.external_site_credentials(params, source_id);
                let wiki = crate::external_sites::commentary_and_wiki::fetch_wiki_page(
                    engine, source_id, base_url, title, &creds,
                )
                .await?;
                if let Some(ref w) = wiki {
                    crate::dictionary_enrichment::record_booru_wiki(
                        &self.local.dictionary,
                        source_id,
                        title,
                        &w.markdown_body,
                    );
                }
                Ok(envelope(json!({ "wiki": wiki })))
            }
            "booru.tag_metadata" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let tags: Vec<String> = params
                    .get("tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let creds = self.external_site_credentials(params, source_id);
                let items = crate::external_sites::commentary_and_wiki::fetch_tags_metadata(
                    engine, source_id, base_url, &tags, &creds,
                )
                .await?;
                crate::dictionary_enrichment::record_booru_tag_metadata(
                    &self.local.dictionary,
                    source_id,
                    &items,
                );
                Ok(envelope(json!({ "items": items })))
            }
            "pawchive.import_post_favorites" => {
                let session = required_str(params, "session")?;
                let credentials = self.external_site_credentials(params, "pawchive");
                match crate::external_sites::pawchive::favorites::fetch(session, &credentials)
                    .await?
                {
                    Some((items, skipped)) => self.local.with_conn(|conn| {
                        let added = crate::source_and_search::insert_new_source_bookmarks(
                            conn, &items, self.local.clock_now_ms(),
                        )?;
                        Ok(envelope(json!({"added": added, "existing": items.len() - added, "skipped": skipped})))
                    }),
                    None => Ok(envelope(json!({"sessionExpired": true}))),
                }
            }
            "source_follow.toggle_remote" => {
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let engine_raw = params
                    .get("engine")
                    .and_then(Value::as_str)
                    .unwrap_or(source_id);
                let following = params
                    .get("following")
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                let now_ms = self.local.clock_now_ms();
                let key = self.local.with_conn(|conn| {
                    if following {
                        crate::source_and_search::upsert_local_source_follow(conn, params, now_ms)
                    } else {
                        crate::source_and_search::remove_local_source_follow(conn, params)
                    }
                })?;
                if following {
                    let name = params
                        .get("artistName")
                        .and_then(Value::as_str)
                        .unwrap_or("");
                    let avatar = params
                        .get("avatarUrl")
                        .and_then(Value::as_str)
                        .unwrap_or("");
                    self.record_follow_identity(&key, name, avatar, params);
                }
                let mut remote_synced = false;
                let mut remote_error: Option<String> = None;
                if let Ok(engine) = crate::external_sites::ExternalSiteEngine::parse(engine_raw)
                    && matches!(
                        engine,
                        crate::external_sites::ExternalSiteEngine::Pawchive
                            | crate::external_sites::ExternalSiteEngine::CreatorArchive
                    )
                {
                    let creds = self.external_site_credentials(params, source_id);
                    let base = creds.effective_base(
                        engine,
                        source_id,
                        params.get("baseUrl").and_then(Value::as_str).unwrap_or(""),
                    );
                    let service = params
                        .get("service")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .trim();
                    let artist_id = params
                        .get("artistId")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .trim();
                    let (resolved_svc, resolved_aid) =
                        if !service.is_empty() && !artist_id.is_empty() {
                            (service.to_string(), artist_id.to_string())
                        } else {
                            let stripped = key.strip_prefix("booru:").unwrap_or(&key);
                            let parts: Vec<&str> = stripped.split(':').collect();
                            if parts.len() >= 3 {
                                (parts[1].to_string(), parts[2..].join(":"))
                            } else {
                                (String::new(), String::new())
                            }
                        };
                    if !resolved_svc.is_empty() && !resolved_aid.is_empty() {
                        match crate::external_sites::pawchive::favorites::toggle_remote_creator_favorite(
                            engine,
                            &base,
                            &resolved_svc,
                            &resolved_aid,
                            following,
                            &creds,
                        )
                        .await
                        {
                            Ok(synced) => remote_synced = synced,
                            Err(err) => remote_error = Some(err.to_string()),
                        }
                    }
                }
                Ok(envelope(json!({
                    "canonicalKey": key,
                    "following": following,
                    "remoteSynced": remote_synced,
                    "remoteError": remote_error,
                })))
            }
            "source_follow.sync_remote" => {
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let engine_raw = params
                    .get("engine")
                    .and_then(Value::as_str)
                    .unwrap_or(source_id);
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let creds = self.external_site_credentials(params, source_id);
                let base = creds.effective_base(
                    engine,
                    source_id,
                    params.get("baseUrl").and_then(Value::as_str).unwrap_or(""),
                );
                let push_local = params
                    .get("pushLocal")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let Some(remote_items) =
                    crate::external_sites::pawchive::favorites::fetch_remote_favorite_creators(
                        engine, source_id, &base, &creds,
                    )
                    .await?
                else {
                    return Ok(envelope(json!({
                        "synced": false,
                        "sessionExpired": true,
                        "added": 0,
                        "pushed": 0,
                    })));
                };
                let now_ms = self.local.clock_now_ms();
                let mut added = 0usize;
                let mut remote_keys = std::collections::HashSet::new();
                self.local.with_conn(|conn| {
                    for item in &remote_items {
                        if let Ok(key) =
                            crate::source_and_search::upsert_local_source_follow(conn, item, now_ms)
                        {
                            remote_keys.insert(key.clone());
                            if let Ok(primary) = crate::artist_identity::parse_workspace_id(&key) {
                                let name =
                                    item.get("artistName").and_then(Value::as_str).unwrap_or("");
                                let (mut patch, pids) =
                                    crate::artist_identity::store::collect_platform_ids_from_params(
                                        item, &primary,
                                    );
                                if patch.avatar_url.is_empty()
                                    && let Some(av) = item.get("avatarUrl").and_then(Value::as_str)
                                {
                                    patch.avatar_url = av.trim().to_string();
                                }
                                let _ = crate::artist_identity::store::upsert_artist_identity(
                                    conn, &primary, name, &patch, &pids, false, false, now_ms,
                                );
                            }
                            added += 1;
                        }
                    }
                    Ok(())
                })?;
                let mut pushed = 0usize;
                if push_local {
                    let local_items = self.local.with_conn(|conn| {
                        crate::source_and_search::list_local_source_follows(
                            conn,
                            &json!({ "sourceId": source_id }),
                        )
                    })?;
                    for item in &local_items {
                        let key = item
                            .get("canonicalKey")
                            .and_then(Value::as_str)
                            .unwrap_or("");
                        if remote_keys.contains(key) {
                            continue;
                        }
                        let svc = item.get("service").and_then(Value::as_str).unwrap_or("");
                        let aid = item.get("artistId").and_then(Value::as_str).unwrap_or("");
                        if !svc.is_empty()
                            && !aid.is_empty()
                            && crate::external_sites::pawchive::favorites::toggle_remote_creator_favorite(
                                engine, &base, svc, aid, true, &creds,
                            )
                            .await
                            .unwrap_or(false)
                        {
                            pushed += 1;
                        }
                    }
                }
                Ok(envelope(json!({
                    "synced": true,
                    "added": added,
                    "pushed": pushed,
                    "totalRemote": remote_items.len(),
                })))
            }
            "source_bookmark.sync_toggle" => {
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine_raw = params
                    .get("engine")
                    .and_then(Value::as_str)
                    .unwrap_or(source_id);
                let bookmarked = params
                    .get("bookmarked")
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                let now_ms = self.local.clock_now_ms();
                let key = self.local.with_conn(|conn| {
                    if bookmarked {
                        crate::source_and_search::upsert_local_source_bookmark(conn, params, now_ms)
                    } else {
                        crate::source_and_search::remove_local_source_bookmark(conn, params)
                    }
                })?;
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .unwrap_or_else(|| key.split_once(':').map(|(_, r)| r).unwrap_or(&key));
                let mut remote_synced = false;
                let mut remote_error: Option<String> = None;
                if let Ok(engine) = crate::external_sites::ExternalSiteEngine::parse(engine_raw) {
                    let creds = self.external_site_credentials(params, source_id);
                    let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                    match crate::external_sites::remote_actions::toggle_remote_post_bookmark(
                        engine, source_id, base_url, native_id, bookmarked, &creds,
                    )
                    .await
                    {
                        Ok(synced) => remote_synced = synced,
                        Err(err) => remote_error = Some(err.to_string()),
                    }
                }
                Ok(envelope(json!({
                    "canonicalKey": key,
                    "bookmarked": bookmarked,
                    "remoteSynced": remote_synced,
                    "remoteError": remote_error,
                })))
            }
            "booru.related_artists" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let artist_id = params.get("artistId").and_then(Value::as_str).unwrap_or("");
                let service = params
                    .get("service")
                    .or_else(|| params.get("creatorService"))
                    .and_then(Value::as_str);
                let seed_tags: Vec<String> = params
                    .get("tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(12) as u32;
                let creds = self.external_site_credentials(params, source_id);
                let items = crate::external_sites::remote_actions::fetch_related_artists(
                    engine, source_id, base_url, artist_id, service, &seed_tags, limit, &creds,
                )
                .await?;
                Ok(envelope(json!({ "items": items })))
            }
            "pawchive.creators" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let creds = self.external_site_credentials(params, source_id);
                let base = creds.effective_base(
                    engine,
                    source_id,
                    params.get("baseUrl").and_then(Value::as_str).unwrap_or(""),
                );
                let service = params.get("service").and_then(Value::as_str);
                let query = params.get("query").and_then(Value::as_str).unwrap_or("");
                let page = params.get("page").and_then(Value::as_u64).unwrap_or(1) as u32;
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(30) as u32;
                let items = crate::external_sites::pawchive::list_creators(
                    engine, source_id, &base, service, query, page, limit, &creds,
                )
                .await?;
                Ok(envelope(json!({ "items": items })))
            }
            "pawchive.creator_posts" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let creds = self.external_site_credentials(params, source_id);
                let base = creds.effective_base(
                    engine,
                    source_id,
                    params.get("baseUrl").and_then(Value::as_str).unwrap_or(""),
                );
                let service = required_str(params, "service")?;
                let artist_id = required_str(params, "artistId")?;
                let page = params.get("page").and_then(Value::as_u64).unwrap_or(0) as u32;
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(50) as u32;
                let tag = params.get("tag").and_then(Value::as_str);
                let query = params.get("query").and_then(Value::as_str);
                let items = crate::external_sites::pawchive::fetch_creator_posts(
                    engine, source_id, &base, service, artist_id, page, limit, tag, query, &creds,
                )
                .await?;
                crate::dictionary_enrichment::record_pawchive_json_posts(
                    &self.local.dictionary,
                    source_id,
                    service,
                    artist_id,
                    &items,
                );
                Ok(envelope(json!({ "items": items })))
            }
            "pawchive.creator_tags"
            | "pawchive.creator_links"
            | "pawchive.creator_announcements" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let creds = self.external_site_credentials(params, source_id);
                let base = creds.effective_base(
                    engine,
                    source_id,
                    params.get("baseUrl").and_then(Value::as_str).unwrap_or(""),
                );
                let service = required_str(params, "service")?;
                let artist_id = required_str(params, "artistId")?;
                let sub = match method {
                    "pawchive.creator_tags" => "tags",
                    "pawchive.creator_links" => "links",
                    _ => "announcements",
                };
                let data = crate::external_sites::pawchive::fetch_creator_subresource(
                    engine, &base, service, artist_id, sub, &creds,
                )
                .await?;
                Ok(envelope(json!({ "items": data })))
            }
            "pawchive.health" => {
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pawchive");
                let creds = self.external_site_credentials(params, source_id);
                let base = creds.effective_base(
                    engine,
                    source_id,
                    params.get("baseUrl").and_then(Value::as_str).unwrap_or(""),
                );
                let report =
                    crate::external_sites::pawchive::check_health(engine, &base, &creds).await;
                Ok(envelope(report))
            }
            "pool.collect" => {
                let pool_id = required_str(params, "poolId")?;
                let engine_raw = params
                    .get("engine")
                    .or_else(|| params.get("sourceId"))
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::external_sites::ExternalSiteEngine::parse(engine_raw)?;
                let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or(engine_raw);
                let tags: Vec<String> = params
                    .get("tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let max_pages = params
                    .get("maxPages")
                    .and_then(Value::as_u64)
                    .unwrap_or(3)
                    .clamp(1, 20) as u32;
                let limit = params
                    .get("limitPerPage")
                    .and_then(Value::as_u64)
                    .unwrap_or(40) as u32;
                let creds = self.external_site_credentials(params, source_id);
                let mut total_collected = 0usize;
                let mut cursor: Option<String> = None;
                for page in 1..=max_pages {
                    let req = crate::external_sites::ExternalSearchRequest {
                        engine,
                        source_id: source_id.to_string(),
                        base_url: base_url.to_string(),
                        tags: tags.clone(),
                        query: String::new(),
                        page,
                        limit,
                        sort: "date_desc".into(),
                        cursor: cursor.clone(),
                        creator_service: None,
                        ratings: Vec::new(),
                        credentials: creds.clone(),
                    };
                    let res = crate::external_sites::search_external_site(&req).await?;
                    if matches!(
                        engine,
                        crate::external_sites::ExternalSiteEngine::Pawchive
                            | crate::external_sites::ExternalSiteEngine::CreatorArchive
                    ) {
                        crate::dictionary_enrichment::record_pawchive_posts(
                            &self.local.dictionary,
                            source_id,
                            &res.items,
                        );
                    }
                    if res.items.is_empty() {
                        break;
                    }
                    let booru_posts: Vec<crate::booru_client::BooruPostItem> = res
                        .items
                        .iter()
                        .map(crate::external_sites::ExternalPostItem::to_booru_post_item)
                        .collect();
                    total_collected += self.local.upsert_pool_posts(pool_id, &booru_posts)?;
                    cursor = res.next_cursor;
                    if !res.has_next_page {
                        break;
                    }
                }
                Ok(envelope(json!({
                    "poolId": pool_id,
                    "collectedCount": total_collected,
                })))
            }
            "network.doh_resolve" => {
                let host = required_str(params, "host")?;
                let endpoint = params.get("endpoint").and_then(Value::as_str);
                let cfg = self.local.load_effective_network_config();
                let res = crate::network_diag::doh_resolve(
                    self.transport.dns(),
                    host,
                    endpoint.or(cfg.doh_endpoint.as_deref()),
                    cfg.direct_connect,
                    cfg.bind_interface.as_deref(),
                )
                .await?;
                Ok(envelope(res))
            }
            "network.validate_proxy" => {
                let raw = params
                    .get("url")
                    .or_else(|| params.get("proxyUrl"))
                    .and_then(Value::as_str)
                    .unwrap_or("");
                Ok(envelope(json!({
                    "valid": crate::network_diag::validate_proxy_url(raw),
                })))
            }
            "network.diagnose" => {
                let cfg = self.local.load_effective_network_config();
                let res = crate::network_diag::run_pixiv_diagnostics(&self.transport, &cfg, params)
                    .await?;
                Ok(envelope(res))
            }
            "network.race_image_hosts" => {
                let cfg = self.local.load_effective_network_config();
                let sample_url = params
                    .get("sampleUrl")
                    .and_then(Value::as_str)
                    .filter(|s| !s.trim().is_empty())
                    .unwrap_or("https://i.pximg.net/img-master/img/2023/01/01/00/00/00/104122245_p0_master1200.jpg");
                let report = self
                    .transport
                    .image_router()
                    .race_candidates(&self.transport, &cfg, sample_url)
                    .await;
                Ok(envelope(report))
            }
            "network.image_host_stats" => Ok(envelope(self.transport.image_router().stats_json())),
            "network.auto_tune" => {
                let bypass_proxy = params.get("bypassProxy").and_then(Value::as_bool) == Some(true);
                let include_image = params
                    .get("includeImageProbe")
                    .or_else(|| params.get("includeImage"))
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                let base_cfg = self.local.load_effective_network_config();
                let cfg = if bypass_proxy {
                    base_cfg.bypass_proxy_for_diagnostics()
                } else {
                    base_cfg
                };
                let report = self.transport.auto_tune(&cfg, include_image).await;
                Ok(envelope(report))
            }
            "network.tuner_stats" => {
                let cfg = self.local.load_effective_network_config();
                Ok(envelope(self.transport.tuner().stats_json(&cfg)))
            }
            "network.on_network_change" => {
                self.transport.on_network_change().await;
                Ok(envelope(json!({
                    "reset": true,
                    "settingsVersion": self.transport.settings_version(),
                })))
            }
            "network.layered_probe" => {
                let bypass_proxy = params.get("bypassProxy").and_then(Value::as_bool) == Some(true);
                let base_cfg = self.local.load_effective_network_config();
                let cfg = if bypass_proxy {
                    base_cfg.bypass_proxy_for_diagnostics()
                } else {
                    base_cfg
                };
                let include_race = params
                    .get("includeImageRace")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let report = crate::layered_probe::run_layered_connectivity_probe(
                    &self.transport,
                    self.transport.image_router(),
                    &cfg,
                    include_race,
                )
                .await;
                Ok(envelope(report))
            }
            "cache.stats" => Ok(envelope(self.cache.stats_json().await)),
            "cache.clear" => {
                self.cache.clear().await;
                Ok(envelope(json!({ "cleared": true })))
            }
            "offline_queue.flush" => {
                let pending = self.local.with_conn(crate::offline_queue::list_actions)?;
                let mut succeeded = 0usize;
                let mut failed = 0usize;
                for item in pending {
                    let payload: Value =
                        serde_json::from_str(&item.params_json).unwrap_or_else(|_| json!({}));
                    match Box::pin(self.dispatch_json(&item.method, &payload)).await {
                        Ok(_) => {
                            let _ = self
                                .local
                                .with_conn(|c| crate::offline_queue::remove_action(c, item.id));
                            succeeded += 1;
                        }
                        Err(err) => {
                            let msg = err.to_string();
                            let _ = self.local.with_conn(|c| {
                                crate::offline_queue::record_retry_failure(c, item.id, &msg)
                            });
                            failed += 1;
                        }
                    }
                }
                Ok(envelope(json!({
                    "succeeded": succeeded,
                    "failed": failed,
                })))
            }
            other => Err(PtiloError::NotFound {
                message: format!("method not handled by ptilo-vendor-pixiv: {other}"),
            }),
        }
    }
}
