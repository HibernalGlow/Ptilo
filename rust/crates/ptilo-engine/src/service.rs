mod artist_identity;
mod bookmark_actions;
mod bookmark_mirror_sync;
mod download_paths;
mod external_cache;
mod helpers;
mod initialization;
mod iqdb;
mod local_download_pages;
mod local_ranking_collect;
mod media_and_tools;
mod novel_actions;
mod novel_download_studio;
mod site_pool;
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
use crate::media_pipeline::{self, MediaPipeline};
use crate::pixiv_session::PixivSession;
use crate::pixiv_web_reads::{self, PixivWebReads};
use crate::response_cache::ResponseCache;
use crate::{mapper, telegram::TelegramService};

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
    pub(crate) telegram: TelegramService,
}

impl VendorPixivService {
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
        if let Some(operation) = method.strip_prefix("telegram.") {
            return Ok(self
                .telegram
                .dispatch_with_local(operation, params, Some(&self.local))
                .await);
        }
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
        if method == "mirror.sync" {
            return self.mirror_sync(params).await;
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
                let active = if let Some(id) = uid {
                    let mut prof = self.local.load_account_profile(id)?.unwrap_or_default();
                    if authenticated
                        && (prof.user_name.trim().is_empty()
                            || prof.user_account.trim().is_empty()
                            || prof.avatar_url.trim().is_empty())
                        && let Ok(resp) = self
                            .call_with_refresh(async |api| api.user_detail(id).await)
                            .await
                        && let Some(detail) = resp.data.as_ref()
                    {
                        let name = detail.user.name.as_deref().unwrap_or_default().trim();
                        let account = detail.user.account.as_deref().unwrap_or_default().trim();
                        let avatar = detail
                            .user
                            .profile_image_urls
                            .as_ref()
                            .and_then(|p| p.medium.as_deref())
                            .unwrap_or_default()
                            .trim();
                        let premium = detail
                            .profile
                            .as_ref()
                            .or(detail.user.profile.as_ref())
                            .and_then(|p| p.is_premium)
                            .unwrap_or(prof.is_premium);
                        if !name.is_empty() {
                            prof.user_name = name.to_string();
                        }
                        if !account.is_empty() {
                            prof.user_account = account.to_string();
                        }
                        if !avatar.is_empty() {
                            prof.avatar_url = avatar.to_string();
                        }
                        prof.is_premium = premium;
                        let _ = self.local.update_account_profile(
                            id,
                            &prof.user_name,
                            &prof.user_account,
                            &prof.avatar_url,
                            prof.is_premium,
                        );
                    }
                    Some(json!({
                        "userId": id,
                        "userName": prof.user_name,
                        "userAccount": prof.user_account,
                        "avatarUrl": prof.avatar_url,
                        "isPremium": prof.is_premium,
                    }))
                } else {
                    None
                };
                let total_accounts = self
                    .local
                    .count_accounts()
                    .unwrap_or_else(|_| usize::from(authenticated))
                    .max(usize::from(authenticated));
                Ok(envelope(json!({
                    "authenticated": authenticated,
                    "activeAccount": active,
                    "totalAccounts": total_accounts,
                })))
            }
            "auth.login_refresh_token" => {
                let rt = required_str(params, "refreshToken")?;
                let (uid, access, refresh) =
                    self.session.auth_with_refresh(&self.local, rt).await?;
                let mut prof = self.local.load_account_profile(uid)?.unwrap_or_default();
                if (prof.user_name.trim().is_empty()
                    || prof.user_account.trim().is_empty()
                    || prof.avatar_url.trim().is_empty())
                    && let Ok(resp) = self
                        .call_with_refresh(async |api| api.user_detail(uid).await)
                        .await
                    && let Some(detail) = resp.data.as_ref()
                {
                    let name = detail.user.name.as_deref().unwrap_or_default().trim();
                    let account = detail.user.account.as_deref().unwrap_or_default().trim();
                    let avatar = detail
                        .user
                        .profile_image_urls
                        .as_ref()
                        .and_then(|p| p.medium.as_deref())
                        .unwrap_or_default()
                        .trim();
                    let premium = detail
                        .profile
                        .as_ref()
                        .or(detail.user.profile.as_ref())
                        .and_then(|p| p.is_premium)
                        .unwrap_or(prof.is_premium);
                    if !name.is_empty() {
                        prof.user_name = name.to_string();
                    }
                    if !account.is_empty() {
                        prof.user_account = account.to_string();
                    }
                    if !avatar.is_empty() {
                        prof.avatar_url = avatar.to_string();
                    }
                    prof.is_premium = premium;
                }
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
                let mut resp = json!({
                    "ok": ok,
                    "data": { "ok": ok, "message": message },
                });
                if !ok {
                    resp["error"] = json!({
                        "code": "SYNC_FAILED",
                        "message": message,
                        "retryable": false,
                    });
                }
                Ok(resp)
            }
            "sync.now" => {
                let (cfg, secrets, snapshot) = self.local.load_sync_state()?;
                let captured_local: Value =
                    serde_json::from_str(&snapshot).unwrap_or_else(|_| json!({}));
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
                    let observe_ts = outcome.remote_max_ts.max(
                        outcome
                            .merged_snapshot
                            .get("timestamp")
                            .and_then(Value::as_i64)
                            .unwrap_or(0),
                    );
                    if observe_ts > 0 {
                        self.local.observe_remote_sync_timestamp(observe_ts);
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
                let mut resp = json!({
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
                });
                if !ok {
                    resp["error"] = json!({
                        "code": "SYNC_FAILED",
                        "message": outcome.summary,
                        "retryable": false,
                    });
                }
                Ok(resp)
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
                let page: pixiv_client::models::illust::IllustRankingResult = response
                    .json()
                    .await
                    .map_err(|err| map_pixiv_error(PixivError::Request(err)))?;
                Ok(envelope(mapper::map_paged_illusts(
                    &page.illusts,
                    page.next_url.as_deref(),
                )))
            }
            "feed.home" | "feed.new_illusts" | "feed.following" | "ranking.feed" => {
                self.read_illust_feed(method, params).await
            }
            "search.trending_tags" => self.read_trending_tags().await,
            "search.iqdb" => self.search_iqdb(params).await,
            "search.illustrations" => self.search_illustrations_smart(params).await,
            "search.novels" => {
                let query = required_str(params, "query")?
                    .trim()
                    .trim_start_matches('#')
                    .trim();
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|v| v as u32);
                let sort_raw = params
                    .get("sort")
                    .and_then(Value::as_str)
                    .unwrap_or("date_desc");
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
                let query = required_str(params, "query")?
                    .trim()
                    .trim_start_matches('#')
                    .trim();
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
                let word = params
                    .get("word")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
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
            "local_ranking.collect" => self.local_ranking_collect(method, params).await,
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
                            .post(format!(
                                "{}/v1/illust/comment/add",
                                base.trim_end_matches('/')
                            ))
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
            "bookmark.list" => self.bookmark_list(params).await,
            "bookmark.add"
            | "bookmark.remove"
            | "novel.bookmarks.add"
            | "novel.bookmarks.remove" => self.dispatch_bookmark(method, params).await,
            "user.workspace_bundle" => {
                let user_id = required_u64(params, "userId")?;
                let force = params
                    .get("forceRefresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let start = Instant::now();
                let detail_key = format!("user:{user_id}:detail");
                let illusts_key = format!("user:{user_id}:illust:0");
                let (profile_res, illusts_res) = tokio::join!(
                    self.cache
                        .get_or_fetch(&detail_key, ARTIST_DETAIL_TTL, force, || async {
                            let resp = self
                                .call_with_refresh(async |api| api.user_detail(user_id).await)
                                .await?;
                            let data = unwrap_api_data(resp, "user.detail")?;
                            Ok(mapper::map_user_detail(&data))
                        }),
                    self.cache
                        .get_or_fetch(&illusts_key, ARTIST_LIST_TTL, force, || async {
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
                self.record_pixiv_profile_identity(&profile);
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
                let force = params
                    .get("forceRefresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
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
                self.record_pixiv_profile_identity(&mapped);
                Ok(envelope(mapped))
            }
            "user.illustrations" | "user.manga" => {
                let user_id = required_u64(params, "userId")?;
                let force = params
                    .get("forceRefresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let kind = if method == "user.manga" {
                    "manga"
                } else {
                    "illust"
                };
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
                let force = params
                    .get("forceRefresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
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
                let force = params
                    .get("forceRefresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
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
                let force = params
                    .get("forceRefresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let offset = params.get("offset").and_then(Value::as_u64).unwrap_or(0);
                let restrict = params
                    .get("restrict")
                    .and_then(Value::as_str)
                    .unwrap_or("public");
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
                self.call_with_refresh(async |api| {
                    api.user_follow_add(user_id, Some(restrict)).await
                })
                .await?;
                self.cache
                    .invalidate_prefix(&format!("user:{user_id}:"))
                    .await;
                let name = params
                    .get("artistName")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let avatar = params
                    .get("avatarUrl")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                self.record_follow_identity(&user_id.to_string(), name, avatar, params);
                Ok(envelope(json!({ "userId": user_id, "followed": true })))
            }
            "user.unfollow" => {
                let user_id = required_u64(params, "userId")?;
                self.call_with_refresh(async |api| api.user_follow_delete(user_id).await)
                    .await?;
                self.cache
                    .invalidate_prefix(&format!("user:{user_id}:"))
                    .await;
                Ok(envelope(json!({ "userId": user_id, "followed": false })))
            }
            "download.local_pages"
            | "download.shared_paths"
            | "download.shared_page"
            | "download.find_shared_page"
            | "download.register_shared_page"
            | "download.find_shared_asset"
            | "download.register_shared_asset"
            | "download.list_shared_assets"
            | "download.get_work_metadata"
            | "download.save_work_metadata"
            | "download.illust"
            | "booru_download.execute_one" => self.dispatch_file_download(method, params).await,
            "novel.recommended" | "novel.following" | "novel.read" | "novel.export_txt"
            | "novel.import_txt" | "download.novel" | "novel.series" | "download.novels" => {
                self.dispatch_novel_actions(method, params).await
            }
            "artist.resolve" => self.resolve_artist_identity(params).await,
            "artist.works" => Ok(envelope(
                crate::artist_works_rpc::rpc_works_with_credentials(params, |source_id| {
                    self.external_site_credentials(params, source_id)
                })
                .await?,
            )),
            "source.capabilities" => Ok(envelope(
                crate::external_sites::source_capabilities::rpc_source_capabilities(params)?,
            )),
            _ => self.dispatch_site_or_media(method, params).await,
        }
    }
}
