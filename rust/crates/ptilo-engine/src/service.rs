use std::path::Path;
use std::time::{SystemTime, UNIX_EPOCH};

use pixiv_client::{ApiResponse, ClientConfig, Config, PixivApi, PixivError};
use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use crate::local_store::LocalEngine;
use crate::mapper;
use crate::pixiv_session::PixivSession;
use crate::pixiv_web_reads::{self, PixivWebReads};

/// Unified Single-Rust Ptilo backend service combining:
/// - Self-owned `LocalEngine` (`ptilo-core`, `ptilo-storage`, `ptilo-gesture`, `ptilo-domain`, `ptilo-network`)
/// - `vendor/pixiv-api` (`pixiv-client v2.0.0`) for all Pixiv App API & downloads
/// - `vendor/freepiv` pure-Rust Ugoira ZIP/GIF pipeline
pub struct VendorPixivService {
    pub(crate) session: PixivSession,
    pub(crate) web: PixivWebReads,
    pub(crate) local: LocalEngine,
}

impl Default for VendorPixivService {
    fn default() -> Self {
        Self::new()
    }
}

impl VendorPixivService {
    pub fn new() -> Self {
        Self::with_config(
            LocalEngine::new(),
            Config::default(),
            ClientConfig::default(),
        )
    }

    pub fn with_db_path(db_path: &Path) -> Result<Self, PtiloError> {
        Ok(Self::with_config(
            LocalEngine::open(db_path)?,
            Config::default(),
            ClientConfig::default(),
        ))
    }

    pub fn with_proxy(proxy_url: Option<String>) -> Self {
        let client_config = ClientConfig {
            proxy: proxy_url,
            ..Default::default()
        };
        Self::with_config(LocalEngine::new(), Config::default(), client_config)
    }

    pub(crate) fn with_config(
        local: LocalEngine,
        config: Config,
        client_config: ClientConfig,
    ) -> Self {
        Self {
            web: PixivWebReads::new(&config, &client_config),
            session: PixivSession::new(config, client_config),
            local,
        }
    }

    pub(crate) fn account_revision(&self) -> u64 {
        self.session.revision()
    }

    async fn call_with_refresh<T>(
        &self,
        op: impl AsyncFn(&PixivApi) -> pixiv_client::Result<T>,
    ) -> Result<T, PtiloError> {
        self.session.call(&self.local, op).await
    }

    /// Dispatches a `PtiloCoreClient` bridge method onto self-owned Rust local
    /// engines first, then `vendor/pixiv-api` + `vendor/freepiv`.
    pub async fn dispatch_json(&self, method: &str, params: &Value) -> Result<Value, PtiloError> {
        if matches!(
            method,
            "auth.save_session" | "auth.update_tokens" | "auth.remove"
        ) {
            return self
                .session
                .mutate(async |_| {
                    self.local
                        .try_dispatch(method, params)?
                        .ok_or_else(|| PtiloError::Internal {
                            message: format!("missing local handler for {method}"),
                        })
                })
                .await;
        }
        if let Some(local_resp) = self.local.try_dispatch(method, params)? {
            return Ok(local_resp);
        }
        match method {
            "auth.status" => {
                let (authenticated, uid) = self
                    .session
                    .inspect(&self.local, async |api| {
                        (api.is_authenticated().await, api.user_id().await)
                    })
                    .await?;
                let active = uid.map(|id| {
                    json!({
                        "userId": id,
                        "userName": "",
                        "userAccount": "",
                        "avatarUrl": "",
                    })
                });
                Ok(envelope(json!({
                    "authenticated": authenticated,
                    "activeAccount": active,
                    "totalAccounts": usize::from(authenticated),
                })))
            }
            "auth.login_refresh_token" => {
                let rt = required_str(params, "refreshToken")?;
                self.session
                    .mutate(async |api| {
                        api.auth(rt).await.map_err(map_pixiv_error)?;
                        let uid = api.user_id().await.ok_or_else(|| PtiloError::Internal {
                            message: "missing Pixiv account ID in OAuth response".into(),
                        })?;
                        let access = api.access_token().await.unwrap_or_default();
                        let refresh = api
                            .current_refresh_token()
                            .await
                            .unwrap_or_else(|| rt.to_string());
                        let prof = self.local.load_account_profile(uid)?.unwrap_or_default();
                        let expires_at = current_unix_ms() + 3_600_000;
                        self.local.save_account_session_full(
                            uid,
                            &prof.user_name,
                            &prof.user_account,
                            &prof.avatar_url,
                            &access,
                            &refresh,
                            prof.is_premium,
                            expires_at,
                        )?;
                        Ok(envelope(json!({
                            "userId": uid,
                            "userName": prof.user_name,
                            "userAccount": prof.user_account,
                            "avatarUrl": prof.avatar_url,
                            "accessToken": access,
                            "refreshToken": refresh,
                            "expiresAt": expires_at,
                            "isPremium": prof.is_premium,
                            "isActive": true,
                        })))
                    })
                    .await
            }
            "auth.switch" => {
                let uid = required_u64(params, "userId")?;
                self.session
                    .mutate(async |_| {
                        self.local.switch_account(uid)?;
                        Ok(envelope(json!({ "userId": uid, "switched": true })))
                    })
                    .await
            }
            "auth.login_complete" => {
                let code = required_str(params, "codeOrCallbackUrl")?;
                let verifier = required_str(params, "codeVerifier")?;
                let res = self.web.exchange_pkce(self.session.config(), code, verifier).await?;
                self.session
                    .mutate(async |_| {
                        let expires_at = current_unix_ms() + res.expires_in * 1000;
                        self.local.save_account_session_full(
                            res.user_id,
                            &res.user_name,
                            &res.user_account,
                            &res.avatar_url,
                            &res.access_token,
                            &res.refresh_token,
                            res.is_premium,
                            expires_at,
                        )?;
                        Ok(envelope(json!({
                            "userId": res.user_id,
                            "userName": res.user_name,
                            "userAccount": res.user_account,
                            "avatarUrl": res.avatar_url,
                            "accessToken": res.access_token,
                            "refreshToken": res.refresh_token,
                            "expiresAt": expires_at,
                            "isPremium": res.is_premium,
                            "isActive": true,
                        })))
                    })
                    .await
            }
            "sync.test" => {
                let (cfg, secrets, _) = self.local.load_sync_state()?;
                let (ok, message) = crate::cloud_and_oauth::test_cloud_sync(&cfg, &secrets).await?;
                Ok(json!({
                    "ok": ok,
                    "data": { "ok": ok, "message": message },
                }))
            }
            "sync.now" => {
                let (cfg, secrets, snapshot) = self.local.load_sync_state()?;
                let base_snapshot = self.local.load_sync_base_snapshot()?;
                let (ok, outcome) = crate::cloud_and_oauth::sync_cloud_three_way(
                    &cfg,
                    &secrets,
                    &snapshot,
                    base_snapshot.as_deref(),
                    current_unix_ms(),
                )
                .await?;
                let ts = if ok {
                    self.local.apply_merged_sync_snapshot(&outcome.merged_snapshot)?;
                    self.local.update_sync_status(cfg, &outcome.summary)?
                } else {
                    0
                };
                Ok(json!({
                    "ok": ok,
                    "data": {
                        "ok": ok,
                        "direction": outcome.direction,
                        "message": outcome.summary,
                        "localChanged": outcome.local_changed,
                        "remoteChanged": outcome.remote_changed,
                        "conflictsResolved": outcome.conflicts_resolved,
                        "lastTimestamp": ts,
                        "lastSummary": outcome.summary,
                    },
                }))
            }
            "sync.github.create_repo" => {
                let repo_name = required_str(params, "repoName")?;
                let (mut cfg, secrets, _) = self.local.load_sync_state()?;
                let (full_name, message) = crate::cloud_and_oauth::create_github_private_repo(
                    repo_name,
                    &secrets.github_token,
                )
                .await?;
                if let Some(obj) = cfg.as_object_mut() {
                    obj.insert("githubRepo".into(), json!(full_name));
                }
                let _ = self.local.update_sync_status(cfg, &message);
                Ok(envelope(json!({
                    "fullName": full_name,
                    "message": message,
                })))
            }
            "feed.walkthrough" => {
                let response = self.web.get(None, "/v1/walkthrough/illusts", &[]).await.map_err(map_pixiv_error)?;
                let page: pixiv_client::models::illust::IllustRankingResult = response.json().await
                    .map_err(|err| map_pixiv_error(PixivError::Request(err)))?;
                Ok(envelope(mapper::map_paged_illusts(&page.illusts, page.next_url.as_deref())))
            }
            "feed.home" | "feed.new_illusts" | "feed.following" | "ranking.feed" => {
                self.read_illust_feed(method, params).await
            }
            "search.trending_tags" => self.read_trending_tags().await,
            "search.illustrations" => {
                let query = required_str(params, "query")?;
                let options = mapper::build_search_options(params);
                let resp = self
                    .call_with_refresh(async |api| api.search_illust(query, options.clone()).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                Ok(envelope(mapper::map_paged_illusts(
                    &data.illusts,
                    data.next_url.as_deref(),
                )))
            }
            "search.novels" => {
                let query = required_str(params, "query")?;
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let resp = self
                    .call_with_refresh(async |api| {
                        api.search_novel(query, None, None, offset).await
                    })
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                let items: Vec<Value> = data.novels.iter().map(mapper::map_novel_summary).collect();
                Ok(envelope(json!({
                    "items": items,
                    "nextCursor": data.next_url,
                })))
            }
            "search.users" => {
                let query = required_str(params, "query")?;
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let resp = self
                    .call_with_refresh(async |api| api.search_user(query, offset).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                let users: Vec<Value> = data
                    .user_previews
                    .iter()
                    .map(|u| {
                        let inner = u.user.as_ref();
                        json!({
                            "id": u.id.or_else(|| inner.map(|i| i.id)).unwrap_or(0),
                            "name": u.name.as_deref().or_else(|| inner.and_then(|i| i.name.as_deref())).unwrap_or_default(),
                            "account": u.account.as_deref().or_else(|| inner.and_then(|i| i.account.as_deref())).unwrap_or_default(),
                            "isFollowed": u.is_followed.or_else(|| inner.and_then(|i| i.is_followed)).unwrap_or(false),
                        })
                    })
                    .collect();
                Ok(envelope(json!({
                    "items": users,
                    "nextCursor": data.next_url,
                })))
            }
            "search.autocomplete" => {
                let word = params.get("word").and_then(Value::as_str).unwrap_or("");
                let tok = self
                    .session
                    .inspect(&self.local, async |api| api.access_token().await)
                    .await?;
                let list = crate::pixiv_extras::search_autocomplete(tok.as_deref(), word).await?;
                Ok(envelope(list))
            }
            "local_ranking.collect" => {
                let preset_id = required_str(params, "presetId")?;
                let max_pages = params
                    .get("maxPages")
                    .and_then(Value::as_u64)
                    .unwrap_or(3)
                    .clamp(1, 10) as u32;
                let preset = self.local.load_search_preset_by_id(preset_id)?;
                let query = params
                    .get("query")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        preset
                            .as_ref()
                            .and_then(|p| p.get("query").and_then(Value::as_str))
                            .map(ToOwned::to_owned)
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: format!("preset not found or empty query: {preset_id}"),
                    })?;
                let mut search_params = params.clone();
                if let Some(obj) = search_params.as_object_mut() {
                    obj.entry("sort".to_string()).or_insert_with(|| {
                        preset
                            .as_ref()
                            .and_then(|p| p.get("sort").cloned())
                            .unwrap_or_else(|| json!("popular_desc"))
                    });
                    if !obj.contains_key("aiMode")
                        && preset
                            .as_ref()
                            .and_then(|p| p.get("hideAi").and_then(Value::as_bool))
                            .unwrap_or(false)
                    {
                        obj.insert("aiMode".into(), json!("hide_ai"));
                    }
                    if !obj.contains_key("r18Mode")
                        && preset
                            .as_ref()
                            .and_then(|p| p.get("hideR18").and_then(Value::as_bool))
                            .unwrap_or(false)
                    {
                        obj.insert("r18Mode".into(), json!("safe"));
                    }
                }
                let mut collected_all: Vec<Value> = Vec::new();
                for page_idx in 0..max_pages {
                    let mut page_params = search_params.clone();
                    if let Some(obj) = page_params.as_object_mut() {
                        obj.insert("offset".into(), json!(u64::from(page_idx) * 30));
                    }
                    let options = mapper::build_search_options(&page_params);
                    let resp = self
                        .call_with_refresh(async |api| {
                            api.search_illust(&query, options.clone()).await
                        })
                        .await?;
                    let data = unwrap_api_data(resp, method)?;
                    let mapped: Vec<Value> = data
                        .illusts
                        .iter()
                        .map(mapper::map_illust_summary)
                        .collect();
                    if mapped.is_empty() {
                        break;
                    }
                    collected_all.extend(mapped);
                    if data.next_url.as_deref().unwrap_or("").is_empty() {
                        break;
                    }
                }
                let saved = self
                    .local
                    .upsert_collected_works_for_preset(preset_id, &collected_all)?;
                let listed = self
                    .local
                    .try_dispatch("local_ranking.list", &json!({ "presetId": preset_id, "limit": 60 }))?
                    .unwrap_or_else(|| json!({ "data": { "totalCount": saved, "items": collected_all } }));
                Ok(envelope(json!({
                    "presetId": preset_id,
                    "collectedThisRun": saved,
                    "totalCount": listed["data"]["totalCount"],
                    "items": listed["data"]["items"],
                })))
            }
            "spotlight.articles" => {
                let category = params
                    .get("category")
                    .and_then(Value::as_str)
                    .unwrap_or("all");
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let offset = offset
                    .filter(|offset| *offset > 0)
                    .map(|offset| offset.to_string());
                let mut query = vec![("category", category), ("filter", "for_ios")];
                if let Some(offset) = &offset {
                    query.push(("offset", offset));
                }
                let raw = self
                    .call_with_refresh(async |api| {
                        self.web
                            .get(
                                api.access_token().await.as_deref(),
                                "/v1/spotlight/articles",
                                &query,
                            )
                            .await?
                            .json()
                            .await
                            .map_err(PixivError::from)
                    })
                    .await?;
                let data = crate::pixiv_extras::map_spotlight_articles(&raw, category);
                Ok(envelope(data))
            }
            "illustration.comment.add" => {
                let illust_id = required_u64(params, "illustId")?;
                let comment = required_str(params, "comment")?;
                let tok = self
                    .session
                    .inspect(&self.local, async |api| api.access_token().await)
                    .await?;
                let data =
                    crate::pixiv_extras::post_illust_comment(tok.as_deref(), illust_id, comment)
                        .await?;
                Ok(envelope(data))
            }
            "illustration.detail" => {
                let illust_id = required_u64(params, "illustId")?;
                let resp = self
                    .call_with_refresh(async |api| api.illust_detail(illust_id).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                Ok(envelope(mapper::map_illust_detail(&data)))
            }
            "illustration.related" => {
                let illust_id = required_u64(params, "illustId")?;
                let resp = self
                    .call_with_refresh(async |api| api.illust_related(illust_id).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                Ok(envelope(mapper::map_paged_illusts(
                    &data.illusts,
                    data.next_url.as_deref(),
                )))
            }
            "illustration.comments" => {
                let illust_id = required_u64(params, "illustId")?;
                let offset = params.get("offset").and_then(Value::as_u64);
                let comments = self
                    .call_with_refresh(async |api| {
                        self.web
                            .comments(api.access_token().await.as_deref(), illust_id, offset)
                            .await
                    })
                    .await?;
                Ok(envelope(comments))
            }
            "illustration.ugoira_metadata" => {
                let illust_id = required_u64(params, "illustId")?;
                let resp = self
                    .call_with_refresh(async |api| api.ugoira_metadata(illust_id).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                Ok(envelope(mapper::map_ugoira_metadata(&data)))
            }
            "bookmark.list" => {
                let max_id = params.get("maxBookmarkId").and_then(Value::as_u64);
                let resp = self
                    .call_with_refresh(async |api| {
                        let uid = api
                            .user_id()
                            .await
                            .ok_or_else(|| PixivError::Auth("not authenticated".into()))?;
                        api.user_bookmarks_illust(uid, Some("public"), max_id, None)
                            .await
                    })
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                Ok(envelope(mapper::map_paged_illusts(
                    &data.illusts,
                    data.next_url.as_deref(),
                )))
            }
            "bookmark.add" => {
                let illust_id = required_u64(params, "illustId")?;
                let restrict = params.get("restrict").and_then(Value::as_str);
                self.call_with_refresh(async |api| {
                    api.illust_bookmark_add(illust_id, restrict, None).await
                })
                .await?;
                Ok(envelope(
                    json!({ "illustId": illust_id, "bookmarked": true }),
                ))
            }
            "bookmark.remove" => {
                let illust_id = required_u64(params, "illustId")?;
                self.call_with_refresh(async |api| api.illust_bookmark_delete(illust_id).await)
                    .await?;
                Ok(envelope(
                    json!({ "illustId": illust_id, "bookmarked": false }),
                ))
            }
            "user.detail" => {
                let user_id = required_u64(params, "userId")?;
                let resp = self
                    .call_with_refresh(async |api| api.user_detail(user_id).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                Ok(envelope(mapper::map_user_detail(&data)))
            }
            "user.illustrations" | "user.manga" => {
                let user_id = required_u64(params, "userId")?;
                let work_type = if method == "user.manga" {
                    Some("manga")
                } else {
                    Some("illust")
                };
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let resp = self
                    .call_with_refresh(async |api| {
                        api.user_illusts(user_id, work_type, offset).await
                    })
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                Ok(envelope(mapper::map_paged_illusts(
                    &data.illusts,
                    data.next_url.as_deref(),
                )))
            }
            "user.novels" => {
                let user_id = required_u64(params, "userId")?;
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let resp = self
                    .call_with_refresh(async |api| api.user_novels(user_id, offset).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                let items: Vec<Value> = data.novels.iter().map(mapper::map_novel_summary).collect();
                Ok(envelope(json!({
                    "items": items,
                    "nextCursor": data.next_url,
                })))
            }
            "user.bookmarks" => {
                let user_id = required_u64(params, "userId")?;
                let max_id = params.get("maxBookmarkId").and_then(Value::as_u64);
                let resp = self
                    .call_with_refresh(async |api| {
                        api.user_bookmarks_illust(user_id, Some("public"), max_id, None)
                            .await
                    })
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                Ok(envelope(mapper::map_paged_illusts(
                    &data.illusts,
                    data.next_url.as_deref(),
                )))
            }
            "user.follow" => {
                let user_id = required_u64(params, "userId")?;
                let restrict = params.get("restrict").and_then(Value::as_str);
                self.call_with_refresh(async |api| api.user_follow_add(user_id, restrict).await)
                    .await?;
                Ok(envelope(json!({ "userId": user_id, "followed": true })))
            }
            "user.unfollow" => {
                let user_id = required_u64(params, "userId")?;
                self.call_with_refresh(async |api| api.user_follow_delete(user_id).await)
                    .await?;
                Ok(envelope(json!({ "userId": user_id, "followed": false })))
            }
            "novel.recommended" => {
                let resp = self
                    .call_with_refresh(async |api| api.novel_recommended().await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                let items: Vec<Value> = data.novels.iter().map(mapper::map_novel_summary).collect();
                Ok(envelope(json!({
                    "items": items,
                    "nextCursor": data.next_url,
                })))
            }
            "novel.following" => {
                let restrict = params.get("restrict").and_then(Value::as_str);
                let resp = self
                    .call_with_refresh(async |api| api.novel_follow(restrict).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                let items: Vec<Value> = data.novels.iter().map(mapper::map_novel_summary).collect();
                Ok(envelope(json!({
                    "items": items,
                    "nextCursor": data.next_url,
                })))
            }
            "novel.read" => {
                let novel_id = required_u64(params, "novelId")?;
                let text = self
                    .call_with_refresh(async |api| {
                        self.web
                            .novel(api.access_token().await.as_deref(), novel_id)
                            .await
                    })
                    .await?;
                let detail = self
                    .call_with_refresh(async |api| api.novel_detail(novel_id).await)
                    .await
                    .ok()
                    .and_then(|r| r.data);
                Ok(envelope(pixiv_web_reads::map_novel_read(
                    &text,
                    detail.as_ref(),
                    novel_id,
                )))
            }
            "media.fetch_image" => {
                let url = required_str(params, "url")?;
                let cache_dir = params
                    .get("cacheDir")
                    .and_then(Value::as_str)
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(|| std::env::temp_dir().join("ptilo_vendor_image_cache"));
                let filename = stable_cache_filename(url);
                let target_path = cache_dir.join(&filename);
                if let Ok(meta) = tokio::fs::metadata(&target_path).await {
                    return Ok(json!({
                        "url": url,
                        "path": target_path.to_string_lossy(),
                        "sizeBytes": meta.len(),
                        "cached": true,
                    }));
                }
                let dm = pixiv_client::downloader::DownloadManager::new(
                    reqwest::Client::new(),
                    cache_dir,
                );
                let saved = dm.download(url, &filename).await.map_err(map_pixiv_error)?;
                let size_bytes = tokio::fs::metadata(&saved)
                    .await
                    .map(|m| m.len())
                    .unwrap_or(0);
                Ok(json!({
                    "url": url,
                    "path": saved.to_string_lossy(),
                    "sizeBytes": size_bytes,
                    "cached": false,
                }))
            }
            "download.illust" => {
                let illust_id = required_u64(params, "illustId")?;
                let output_dir = params
                    .get("outputDir")
                    .and_then(Value::as_str)
                    .map(std::path::PathBuf::from)
                    .unwrap_or_else(|| std::env::temp_dir().join("ptilo_downloads"));
                let size = params
                    .get("size")
                    .and_then(Value::as_str)
                    .unwrap_or("original");
                let resp = self
                    .call_with_refresh(async |api| api.illust_detail(illust_id).await)
                    .await?;
                let detail = unwrap_api_data(resp, method)?;
                let tasks =
                    pixiv_client::downloader::resolve_download_tasks(&detail.illust, size, None);
                let dm = pixiv_client::downloader::DownloadManager::new(
                    reqwest::Client::new(),
                    output_dir,
                );
                let results = dm.download_all(&tasks, 4, |_| {}).await;
                let mut saved_paths = Vec::with_capacity(results.len());
                for r in results {
                    let path = r.map_err(map_pixiv_error)?;
                    saved_paths.push(path.to_string_lossy().into_owned());
                }
                Ok(envelope(json!({
                    "illustId": illust_id,
                    "files": saved_paths,
                })))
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
                let gif_bytes = crate::ugoira::ugoira_zip_to_gif(&zip_bytes, &frame_delays)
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
            "booru.diagnose_site" => {
                let data = crate::booru_download_and_diag::diagnose_booru_site(params).await?;
                Ok(envelope(data))
            }
            "booru.verify_account" => {
                let data = crate::booru_download_and_diag::verify_booru_account(params).await?;
                Ok(envelope(data))
            }
            "booru_download.execute_one" => {
                let media_url = required_str(params, "mediaUrl")?;
                let dest = required_str(params, "destFilePath")?;
                let referer = params.get("referer").and_then(Value::as_str);
                let cookie = params.get("cookieHeader").and_then(Value::as_str);
                let ua = params.get("userAgent").and_then(Value::as_str);
                let proxy = params.get("proxyUrl").and_then(Value::as_str);
                let (downloaded, total, resumed) =
                    crate::booru_download_and_diag::execute_range_download(
                        media_url, dest, referer, cookie, ua, proxy,
                    )
                    .await?;
                Ok(envelope(json!({
                    "destFilePath": dest,
                    "downloadedBytes": downloaded,
                    "totalBytes": total,
                    "resumedFromPart": resumed,
                    "state": "COMPLETED",
                })))
            }
            "system.resolve_pixiv_ip" => {
                let ip = self
                    .session
                    .inspect(&self.local, async |api| api.resolve_pixiv_ip().await)
                    .await?
                    .map_err(map_pixiv_error)?;
                Ok(envelope(json!({ "ip": ip })))
            }
            "booru.search" => {
                let engine_raw = params
                    .get("engine")
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::booru_client::parse_booru_engine(engine_raw)?;
                let base_url = required_str(params, "baseUrl")?;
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
                let page = params.get("page").and_then(Value::as_u64).unwrap_or(1) as u32;
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(30) as u32;
                let (posts, plan) = crate::booru_client::search_booru_posts(
                    engine, source_id, base_url, &tags, page, limit,
                )
                .await?;
                let items: Vec<Value> = posts
                    .iter()
                    .map(crate::booru_client::post_to_summary_json)
                    .collect();
                Ok(envelope(json!({ "items": items, "plan": plan })))
            }
            "pool.collect" => {
                let pool_id = required_str(params, "poolId")?;
                let engine_raw = params
                    .get("engine")
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let engine = crate::booru_client::parse_booru_engine(engine_raw)?;
                let base_url = required_str(params, "baseUrl")?;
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
                let mut total_collected = 0usize;
                for page in 1..=max_pages {
                    let (posts, _) = crate::booru_client::search_booru_posts(
                        engine, source_id, base_url, &tags, page, limit,
                    )
                    .await?;
                    if posts.is_empty() {
                        break;
                    }
                    total_collected += self.local.upsert_pool_posts(pool_id, &posts)?;
                }
                Ok(envelope(json!({
                    "poolId": pool_id,
                    "collectedCount": total_collected,
                })))
            }
            "network.doh_resolve" => {
                let host = required_str(params, "host")?;
                let endpoint = params.get("endpoint").and_then(Value::as_str);
                let res = crate::network_diag::doh_resolve(host, endpoint).await?;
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
                let res = crate::network_diag::run_pixiv_diagnostics(params).await?;
                Ok(envelope(res))
            }
            other => Err(PtiloError::NotFound {
                message: format!("method not handled by ptilo-vendor-pixiv: {other}"),
            }),
        }
    }
}

pub(crate) fn current_unix_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn stable_cache_filename(url: &str) -> String {
    let ext = pixiv_client::downloader::extract_ext(url);
    let mut hash: u64 = 0xcbf2_9ce4_8422_2325;
    for b in url.as_bytes() {
        hash ^= u64::from(*b);
        hash = hash.wrapping_mul(0x0100_0000_01b3);
    }
    format!("{hash:016x}.{ext}")
}

fn unwrap_api_data<T>(resp: ApiResponse<T>, ctx: &str) -> Result<T, PtiloError> {
    resp.data.ok_or_else(|| PtiloError::Internal {
        message: format!("unexpected pixiv response payload for {ctx}"),
    })
}

pub(crate) fn envelope(data: Value) -> Value {
    json!({
        "ok": true,
        "data": data,
    })
}

fn required_str<'a>(params: &'a Value, key: &str) -> Result<&'a str, PtiloError> {
    params
        .get(key)
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing required string parameter: {key}"),
        })
}

fn required_u64(params: &Value, key: &str) -> Result<u64, PtiloError> {
    params
        .get(key)
        .and_then(Value::as_u64)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing required integer parameter: {key}"),
        })
}

pub(crate) fn map_pixiv_error(err: PixivError) -> PtiloError {
    if err.is_auth_error() {
        return PtiloError::Internal {
            message: format!("AUTH_REQUIRED: {err}"),
        };
    }
    PtiloError::Internal {
        message: format!("PIXIV_NETWORK_ERROR: {err}"),
    }
}
