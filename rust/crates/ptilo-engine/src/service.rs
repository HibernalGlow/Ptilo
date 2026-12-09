mod media_and_tools;
mod local_download_pages;
mod helpers;
pub(crate) use helpers::*;

use std::path::Path;
use std::sync::Arc;
use std::time::{Duration, Instant};

use futures_util::stream::{self, StreamExt};
use pixiv_client::{ClientConfig, Config, PixivApi, PixivError};
use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use crate::direct_config::PixivNetworkTarget;
use crate::direct_tls::PixivDirectTransport;
use crate::local_store::LocalEngine;
use crate::mapper;
use crate::media_pipeline::{self, MediaPipeline};
use crate::pixiv_session::PixivSession;
use crate::pixiv_web_reads::{self, PixivWebReads};
use crate::response_cache::ResponseCache;

const ARTIST_DETAIL_TTL: Duration = Duration::from_secs(180);
const ARTIST_LIST_TTL: Duration = Duration::from_secs(120);

/// Unified Single-Rust Ptilo backend service combining:
/// - Self-owned `LocalEngine` (`ptilo-core`, `ptilo-storage`, `ptilo-gesture`, `ptilo-domain`, `ptilo-network`)
/// - Pure-Rust direct transport (`rustls 0.23` HTTP/2 + ECH + Verified No-SNI TLS + AliDNS DoH + Auto Image Host Router)
/// - Rust TTL + Singleflight response cache & prioritized media prefetch pipeline
/// - `vendor/pixiv-api` (`pixiv-client v2.0.0`) for all Pixiv App API & downloads
/// - `vendor/freepiv` pure-Rust Ugoira ZIP/GIF pipeline
pub struct VendorPixivService {
    pub(crate) transport: Arc<PixivDirectTransport>,
    pub(crate) session: PixivSession,
    pub(crate) web: PixivWebReads,
    pub(crate) local: LocalEngine,
    pub(crate) cache: Arc<ResponseCache>,
    pub(crate) media: Arc<MediaPipeline>,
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
        let transport = Arc::new(PixivDirectTransport::new());
        Self {
            web: PixivWebReads::new(&config, &client_config, Arc::clone(&transport)),
            session: PixivSession::new(config, client_config, Arc::clone(&transport)),
            transport,
            local,
            cache: Arc::new(ResponseCache::new()),
            media: Arc::new(MediaPipeline::new()),
        }
    }

    fn spawn_item_thumbnail_prefetch(&self, data: &Value, extra_urls: Vec<String>) {
        if std::env::var_os("PTILO_DISABLE_AUTO_PREFETCH").is_some() {
            return;
        }
        let mut urls = extra_urls;
        if let Some(items) = data.get("items").and_then(Value::as_array) {
            urls.extend(media_pipeline::extract_prefetch_urls_from_items(
                items,
                media_pipeline::default_prefetch_limit(),
            ));
        }
        if urls.is_empty() {
            return;
        }
        let cfg = self.local.load_effective_network_config();
        self.media.spawn_prefetch(
            Arc::clone(&self.transport),
            urls,
            MediaPipeline::default_cache_dir(),
            cfg,
            media_pipeline::default_prefetch_limit(),
        );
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
                .mutate(&self.local, async |_| {
                    self.local
                        .try_dispatch(method, params)?
                        .ok_or_else(|| PtiloError::Internal {
                            message: format!("missing local handler for {method}"),
                        })
                })
                .await;
        }
        if crate::quick_review_sources::QUICK_REVIEW_SOURCE_METHODS.contains(&method) {
            return self.quick_review_fetch(method, params).await;
        }
        if let Some(operation) = method.strip_prefix("recommendation_history.") {
            match operation {
                "feed" => return self.recommendation_feed(params).await,
                "bookmark_related" => return self.recommendation_related(params).await,
                "bookmark_from_feed" => return self.recommendation_bookmark(params).await,
                "hydrate_visible" => return self.recommendation_hydrate(params).await,
                "sync_webdav" => return self.recommendation_sync(params).await,
                _ => {}
            }
        }
        let pre_net_ver = self.local.network_settings_version();
        if let Some(local_resp) = self.local.try_dispatch(method, params)? {
            if self.local.network_settings_version() != pre_net_ver {
                self.transport.bump_settings_version();
            }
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
                let (uid, access, refresh) =
                    self.session.auth_with_refresh(&self.local, rt).await?;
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
            }
            "auth.switch" => {
                let uid = required_u64(params, "userId")?;
                self.session
                    .mutate(&self.local, async |_| {
                        self.local.switch_account(uid)?;
                        Ok(envelope(json!({ "userId": uid, "switched": true })))
                    })
                    .await
            }
            "auth.login_complete" => {
                let code = required_str(params, "codeOrCallbackUrl")?;
                let verifier = required_str(params, "codeVerifier")?;
                let res = self
                    .web
                    .exchange_pkce(&self.local, self.session.config(), code, verifier)
                    .await?;
                self.session
                    .mutate(&self.local, async |_| {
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
                let captured_local: Value = serde_json::from_str(&snapshot).unwrap_or_else(|_| json!({}));
                let mut run_cfg = cfg.clone();
                if let Some(policy) = params
                    .get("conflictPolicy")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    && let Some(obj) = run_cfg.as_object_mut()
                {
                    obj.insert("conflictPolicy".into(), json!(policy));
                }
                let base_snapshot = self.local.load_sync_base_snapshot()?;
                let (ok, outcome) = crate::cloud_and_oauth::sync_cloud_three_way(
                    &run_cfg,
                    &secrets,
                    &snapshot,
                    base_snapshot.as_deref(),
                    self.local.clock_now_ms(),
                )
                .await?;
                let (ts, local_dirty_during_sync, overwritten) = if ok {
                    if let Some(remote_ts) = outcome
                        .merged_snapshot
                        .get("timestamp")
                        .and_then(Value::as_i64)
                    {
                        self.local.observe_remote_sync_timestamp(remote_ts);
                    }
                    let report = self.local.apply_merged_sync_snapshot_guarded(
                        &captured_local,
                        &outcome.merged_snapshot,
                    )?;
                    let ts = self.local.update_sync_status(cfg, &outcome.summary)?;
                    let overwritten: Vec<Value> = report
                        .overwritten_settings
                        .iter()
                        .map(|(k, prev, next)| json!({"key": k, "previous": prev, "applied": next}))
                        .collect();
                    (ts, report.local_dirty_during_sync, overwritten)
                } else {
                    (0, false, Vec::new())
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
                        "localDirtyDuringSync": local_dirty_during_sync,
                        "overwrittenSettings": overwritten,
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
                let response = self
                    .web
                    .get(&self.local, None, "/v1/walkthrough/illusts", &[])
                    .await
                    .map_err(map_pixiv_error)?;
                let page: pixiv_client::models::illust::IllustRankingResult = response.json().await
                    .map_err(|err| map_pixiv_error(PixivError::Request(err)))?;
                Ok(envelope(mapper::map_paged_illusts(&page.illusts, page.next_url.as_deref())))
            }
            "feed.home" | "feed.new_illusts" | "feed.following" | "ranking.feed" => {
                self.read_illust_feed(method, params).await
            }
            "search.trending_tags" => self.read_trending_tags().await,
            "search.illustrations" => {
                self.search_illustrations_smart(params).await
            }
            "search.novels" => {
                let query = required_str(params, "query")?.trim().trim_start_matches('#').trim();
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let sort_raw = params.get("sort").and_then(Value::as_str).unwrap_or("date_desc");
                let sort = match sort_raw {
                    "date_asc" => Some(pixiv_client::models::search::SearchSort::DateAsc),
                    "popular_desc" => Some(pixiv_client::models::search::SearchSort::PopularDesc),
                    _ => Some(pixiv_client::models::search::SearchSort::DateDesc),
                };
                let target = match params.get("searchTarget").and_then(Value::as_str) {
                    Some("exact" | "exact_match_for_tags") => {
                        Some(pixiv_client::models::search::SearchTarget::ExactMatchForTags)
                    }
                    Some("title" | "title_and_caption") => {
                        Some(pixiv_client::models::search::SearchTarget::TitleAndCaption)
                    }
                    _ => Some(pixiv_client::models::search::SearchTarget::PartialMatchForTags),
                };
                let resp = match self
                    .call_with_refresh(async |api| {
                        api.search_novel(query, sort, target, offset).await
                    })
                    .await
                {
                    Ok(r) => r,
                    Err(_) if sort_raw == "popular_desc" => {
                        self.call_with_refresh(async |api| {
                            api.search_novel(
                                query,
                                Some(pixiv_client::models::search::SearchSort::DateDesc),
                                target,
                                offset,
                            )
                            .await
                        })
                        .await?
                    }
                    Err(e) => return Err(e),
                };
                let data = unwrap_api_data(resp, method)?;
                let items: Vec<Value> = data.novels.iter().map(mapper::map_novel_summary).collect();
                Ok(envelope(json!({
                    "items": items,
                    "nextCursor": data.next_url,
                })))
            }
            "search.users" => {
                let query = required_str(params, "query")?.trim().trim_start_matches('#').trim();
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
                        let avatar = u
                            .profile_image_urls
                            .as_ref()
                            .and_then(|p| p.medium.as_deref())
                            .or_else(|| {
                                inner
                                    .and_then(|i| i.profile_image_urls.as_ref())
                                    .and_then(|p| p.medium.as_deref())
                            })
                            .unwrap_or_default();
                        json!({
                            "id": u.id.or_else(|| inner.map(|i| i.id)).unwrap_or(0),
                            "name": u.name.as_deref().or_else(|| inner.and_then(|i| i.name.as_deref())).unwrap_or_default(),
                            "account": u.account.as_deref().or_else(|| inner.and_then(|i| i.account.as_deref())).unwrap_or_default(),
                            "avatarUrl": avatar,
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
                let word = params.get("word").and_then(Value::as_str).unwrap_or("").trim();
                if word.is_empty() {
                    return Ok(envelope(Value::Array(Vec::new())));
                }
                let raw: Value = self
                    .session
                    .call_authenticated(&self.local, async |api| {
                        self.web
                            .read_json(
                                &self.local,
                                api.access_token().await.as_deref(),
                                "/v2/search/autocomplete",
                                &[("word", word), ("merge_plain_keyword_results", "true")],
                            )
                            .await
                    })
                    .await?;
                let tags: Vec<Value> = raw
                    .get("tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(|item| {
                                let name = item.get("name")?.as_str()?;
                                Some(json!({
                                    "name": name,
                                    "translatedName": item.get("translated_name").and_then(Value::as_str),
                                }))
                            })
                            .collect()
                    })
                    .unwrap_or_default();
                Ok(envelope(Value::Array(tags)))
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
                                &self.local,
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
                if ptilo_network::is_spam_comment(comment) {
                    return Err(PtiloError::InvalidArgument {
                        message: "评论为空或触发反垃圾拦截规则".into(),
                    });
                }
                let trimmed_comment = comment.trim().to_string();
                self.session
                    .call_authenticated(&self.local, async |api| {
                        let (client, base) = self
                            .web
                            .client_and_base(&self.local, PixivNetworkTarget::AppApi)
                            .await
                            .map_err(|e| PixivError::Other(e.to_string()))?;
                        let tok = api
                            .access_token()
                            .await
                            .ok_or_else(|| PixivError::Status(reqwest::StatusCode::UNAUTHORIZED))?;
                        let resp = client
                            .post(format!("{}/v1/illust/comment/add", base.trim_end_matches('/')))
                            .bearer_auth(tok)
                            .header("Referer", "https://app-api.pixiv.net/")
                            .form(&[
                                ("illust_id", illust_id.to_string()),
                                ("comment", trimmed_comment.clone()),
                            ])
                            .send()
                            .await?;
                        let status = resp.status();
                        if !status.is_success() {
                            if status == reqwest::StatusCode::BAD_REQUEST
                                && let Ok(body) = resp.json::<Value>().await
                                && body
                                    .pointer("/error/message")
                                    .and_then(Value::as_str)
                                    .is_some_and(|m| {
                                        m.contains("OAuth process") && m.contains("Access Token")
                                    })
                            {
                                return Err(PixivError::Status(reqwest::StatusCode::UNAUTHORIZED));
                            }
                            return Err(PixivError::Status(status));
                        }
                        Ok(())
                    })
                    .await?;
                Ok(envelope(json!({ "illustId": illust_id, "posted": true })))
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
                            .comments(
                                &self.local,
                                api.access_token().await.as_deref(),
                                illust_id,
                                offset,
                            )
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
                let restrict = params
                    .get("restrict")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .unwrap_or("public");
                self.call_with_refresh(async |api| {
                    api.illust_bookmark_add(illust_id, Some(restrict), None).await
                })
                .await?;
                self.cache.invalidate_prefix(&format!("illust:{illust_id}:")).await;
                Ok(envelope(
                    json!({ "illustId": illust_id, "bookmarked": true }),
                ))
            }
            "bookmark.remove" => {
                let illust_id = required_u64(params, "illustId")?;
                self.call_with_refresh(async |api| api.illust_bookmark_delete(illust_id).await)
                    .await?;
                self.cache.invalidate_prefix(&format!("illust:{illust_id}:")).await;
                Ok(envelope(
                    json!({ "illustId": illust_id, "bookmarked": false }),
                ))
            }
            "user.workspace_bundle" => {
                let user_id = required_u64(params, "userId")?;
                let force = params.get("forceRefresh").and_then(Value::as_bool).unwrap_or(false);
                let start = Instant::now();
                let detail_key = format!("user:{user_id}:detail");
                let illusts_key = format!("user:{user_id}:illust:0");
                let (profile_res, illusts_res) = tokio::join!(
                    self.cache.get_or_fetch(&detail_key, ARTIST_DETAIL_TTL, force, || async {
                        let resp = self
                            .call_with_refresh(async |api| api.user_detail(user_id).await)
                            .await?;
                        let data = unwrap_api_data(resp, "user.detail")?;
                        Ok(mapper::map_user_detail(&data))
                    }),
                    self.cache.get_or_fetch(&illusts_key, ARTIST_LIST_TTL, force, || async {
                        let resp = self
                            .call_with_refresh(async |api| {
                                api.user_illusts(user_id, Some("illust"), None).await
                            })
                            .await?;
                        let data = unwrap_api_data(resp, "user.illustrations")?;
                        Ok(mapper::map_paged_illusts(
                            &data.illusts,
                            data.next_url.as_deref(),
                        ))
                    })
                );
                let (profile, profile_cached) = profile_res?;
                let (illusts, illusts_cached) = illusts_res?;
                let mut extra_urls = Vec::new();
                if let Some(av) = profile.get("avatarUrl").and_then(Value::as_str) {
                    extra_urls.push(av.to_string());
                }
                if let Some(bg) = profile.get("backgroundImageUrl").and_then(Value::as_str) {
                    extra_urls.push(bg.to_string());
                }
                self.spawn_item_thumbnail_prefetch(&illusts, extra_urls);
                let artist_tags = illusts
                    .get("items")
                    .and_then(Value::as_array)
                    .map(|arr| crate::artist_tools::extract_artist_tag_summary(arr, 30))
                    .unwrap_or_default();
                Ok(envelope(json!({
                    "userId": user_id,
                    "profile": profile,
                    "illusts": illusts,
                    "artistTags": artist_tags,
                    "cached": profile_cached && illusts_cached,
                    "elapsedMs": start.elapsed().as_millis() as u64,
                })))
            }
            "user.detail" => {
                let user_id = required_u64(params, "userId")?;
                let force = params.get("forceRefresh").and_then(Value::as_bool).unwrap_or(false);
                let key = format!("user:{user_id}:detail");
                let (mapped, _) = self
                    .cache
                    .get_or_fetch(&key, ARTIST_DETAIL_TTL, force, || async {
                        let resp = self
                            .call_with_refresh(async |api| api.user_detail(user_id).await)
                            .await?;
                        let data = unwrap_api_data(resp, method)?;
                        Ok(mapper::map_user_detail(&data))
                    })
                    .await?;
                Ok(envelope(mapped))
            }
            "user.illustrations" | "user.manga" => {
                let user_id = required_u64(params, "userId")?;
                let force = params.get("forceRefresh").and_then(Value::as_bool).unwrap_or(false);
                let kind = if method == "user.manga" { "manga" } else { "illust" };
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let key = format!("user:{user_id}:{kind}:{}", offset.unwrap_or(0));
                let (mapped, _) = self
                    .cache
                    .get_or_fetch(&key, ARTIST_LIST_TTL, force, || async {
                        let resp = self
                            .call_with_refresh(async |api| {
                                api.user_illusts(user_id, Some(kind), offset).await
                            })
                            .await?;
                        let data = unwrap_api_data(resp, method)?;
                        Ok(mapper::map_paged_illusts(
                            &data.illusts,
                            data.next_url.as_deref(),
                        ))
                    })
                    .await?;
                self.spawn_item_thumbnail_prefetch(&mapped, Vec::new());
                Ok(envelope(mapped))
            }
            "user.novels" => {
                let user_id = required_u64(params, "userId")?;
                let force = params.get("forceRefresh").and_then(Value::as_bool).unwrap_or(false);
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let key = format!("user:{user_id}:novels:{}", offset.unwrap_or(0));
                let (mapped, _) = self
                    .cache
                    .get_or_fetch(&key, ARTIST_LIST_TTL, force, || async {
                        let resp = self
                            .call_with_refresh(async |api| api.user_novels(user_id, offset).await)
                            .await?;
                        let data = unwrap_api_data(resp, method)?;
                        let items: Vec<Value> =
                            data.novels.iter().map(mapper::map_novel_summary).collect();
                        Ok(json!({
                            "items": items,
                            "nextCursor": data.next_url,
                        }))
                    })
                    .await?;
                Ok(envelope(mapped))
            }
            "user.bookmarks" => {
                let user_id = required_u64(params, "userId")?;
                let force = params.get("forceRefresh").and_then(Value::as_bool).unwrap_or(false);
                let max_id = params.get("maxBookmarkId").and_then(Value::as_u64);
                let key = format!("user:{user_id}:bookmarks:{}", max_id.unwrap_or(0));
                let (mapped, _) = self
                    .cache
                    .get_or_fetch(&key, ARTIST_LIST_TTL, force, || async {
                        let resp = self
                            .call_with_refresh(async |api| {
                                api.user_bookmarks_illust(user_id, Some("public"), max_id, None)
                                    .await
                            })
                            .await?;
                        let data = unwrap_api_data(resp, method)?;
                        Ok(mapper::map_paged_illusts(
                            &data.illusts,
                            data.next_url.as_deref(),
                        ))
                    })
                    .await?;
                self.spawn_item_thumbnail_prefetch(&mapped, Vec::new());
                Ok(envelope(mapped))
            }
            "user.related" | "user.following" => {
                let user_id = required_u64(params, "userId")?;
                let force = params.get("forceRefresh").and_then(Value::as_bool).unwrap_or(false);
                let offset = params.get("offset").and_then(Value::as_u64).unwrap_or(0);
                let restrict = params.get("restrict").and_then(Value::as_str).unwrap_or("public");
                let path = if method == "user.related" {
                    "/v1/user/related"
                } else {
                    "/v1/user/following"
                };
                let key = format!("user:{user_id}:{method}:{restrict}:{offset}");
                let (mapped, _) = self
                    .cache
                    .get_or_fetch(&key, ARTIST_LIST_TTL, force, || async {
                        let uid_str = user_id.to_string();
                        let off_str = offset.to_string();
                        let mut query = vec![("filter", "for_ios")];
                        if method == "user.related" {
                            query.push(("seed_user_id", uid_str.as_str()));
                        } else {
                            query.push(("user_id", uid_str.as_str()));
                            query.push(("restrict", restrict));
                        }
                        if offset > 0 {
                            query.push(("offset", off_str.as_str()));
                        }
                        let raw: Value = self
                            .session
                            .call_authenticated(&self.local, async |api| {
                                self.web
                                    .read_json(
                                        &self.local,
                                        api.access_token().await.as_deref(),
                                        path,
                                        &query,
                                    )
                                    .await
                            })
                            .await?;
                        let previews = raw["user_previews"]
                            .as_array()
                            .cloned()
                            .unwrap_or_default();
                        let items: Vec<Value> = previews
                            .iter()
                            .map(|p| {
                                let u = &p["user"];
                                json!({
                                    "id": u["id"].as_u64().unwrap_or(0),
                                    "name": u["name"].as_str().unwrap_or_default(),
                                    "account": u["account"].as_str().unwrap_or_default(),
                                    "avatarUrl": u["profile_image_urls"]["medium"].as_str().unwrap_or_default(),
                                    "isFollowed": u["is_followed"].as_bool().unwrap_or(false),
                                })
                            })
                            .collect();
                        Ok(json!({
                            "items": items,
                            "nextCursor": raw["next_url"].as_str(),
                        }))
                    })
                    .await?;
                let avatar_urls: Vec<String> = mapped
                    .get("items")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(|u| u.get("avatarUrl").and_then(Value::as_str))
                            .filter(|s| !s.trim().is_empty())
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                self.spawn_item_thumbnail_prefetch(&json!({}), avatar_urls);
                Ok(envelope(mapped))
            }
            "user.follow" => {
                let user_id = required_u64(params, "userId")?;
                let restrict = params
                    .get("restrict")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .unwrap_or("public");
                self.call_with_refresh(async |api| api.user_follow_add(user_id, Some(restrict)).await)
                    .await?;
                self.cache.invalidate_prefix(&format!("user:{user_id}:")).await;
                Ok(envelope(json!({ "userId": user_id, "followed": true })))
            }
            "user.unfollow" => {
                let user_id = required_u64(params, "userId")?;
                self.call_with_refresh(async |api| api.user_follow_delete(user_id).await)
                    .await?;
                self.cache.invalidate_prefix(&format!("user:{user_id}:")).await;
                Ok(envelope(json!({ "userId": user_id, "followed": false })))
            }
            "download.local_pages" | "download.shared_paths" | "download.shared_page"
            | "download.find_shared_page" | "download.register_shared_page"
            | "download.find_shared_asset" | "download.register_shared_asset"
            | "download.list_shared_assets"
            | "download.illust" | "booru_download.execute_one" => {
                self.dispatch_file_download(method, params).await
            }
            "artist.resolve" => Ok(envelope(crate::artist_identity::rpc_resolve(params)?)),
            "artist.works" => Ok(envelope(crate::artist_works_rpc::rpc_works(params).await?)),
            _ => self.dispatch_media_and_tools(method, params).await,
        }
    }
}
