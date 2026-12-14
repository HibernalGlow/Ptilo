use super::*;
use crate::artist_identity::{PAWCHIVE_FAMILY, extract, parse_workspace_id, remote, store};
use crate::external_sites::{ExternalPostItem, ExternalSiteEngine};

const REMOTE_REFRESH_TTL_MS: i64 = 15 * 60 * 1000;

impl VendorPixivService {
    pub(super) async fn resolve_artist_identity(
        &self,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let workspace_id = params
            .get("workspaceId")
            .or_else(|| params.get("artistId"))
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .ok_or_else(|| PtiloError::InvalidArgument {
                message: "artist.resolve requires workspaceId".into(),
            })?;
        let primary = parse_workspace_id(workspace_id)?;
        let caller_name = params
            .get("displayName")
            .and_then(Value::as_str)
            .unwrap_or("");
        let force_refresh = params
            .get("forceRefresh")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let fetch_remote = params
            .get("fetchRemote")
            .and_then(Value::as_bool)
            .unwrap_or(primary.engine != "pixiv");
        let now_ms = self.local.clock_now_ms();

        let remote_fetched_at = self
            .local
            .with_conn(|conn| store::lookup_remote_fetched_at(conn, workspace_id))
            .unwrap_or(0);
        let is_stale = force_refresh
            || remote_fetched_at == 0
            || now_ms.saturating_sub(remote_fetched_at) > REMOTE_REFRESH_TTL_MS;

        let supports_remote = ExternalSiteEngine::parse(&primary.engine).is_ok_and(|eng| {
            matches!(
                eng,
                ExternalSiteEngine::Danbooru
                    | ExternalSiteEngine::E621
                    | ExternalSiteEngine::Moebooru
                    | ExternalSiteEngine::Pawchive
                    | ExternalSiteEngine::CreatorArchive
            )
        });

        let mut remote_profile = None;
        if fetch_remote && is_stale && supports_remote {
            let source_id = params
                .get("sourceId")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
                .unwrap_or(&primary.engine);
            let base_url = params.get("baseUrl").and_then(Value::as_str).unwrap_or("");
            let creds = self.external_site_credentials(params, source_id);
            remote_profile =
                remote::fetch_external_artist_profile(&primary, source_id, base_url, &creds)
                    .await
                    .ok()
                    .flatten();
        }

        let (mut patch, mut pids) = store::collect_platform_ids_from_params(params, &primary);
        let mut eff_name = caller_name.trim().to_string();
        let fetched_from_remote = remote_profile.is_some();
        let mark_remote_fetched = fetched_from_remote || (fetch_remote && !supports_remote);

        if let Some(rp) = remote_profile {
            if let Some(ref dn) = rp.display_name
                && (eff_name.is_empty() || eff_name == primary.native_id)
            {
                eff_name = dn.clone();
            }
            if patch.bio.is_empty() && !rp.bio.is_empty() {
                patch.bio = rp.bio.clone();
            }
            if patch.bio_markdown.is_empty() && !rp.bio_markdown.is_empty() {
                patch.bio_markdown = rp.bio_markdown.clone();
            }
            if patch.avatar_url.is_empty()
                && let Some(ref av) = rp.avatar_url
            {
                patch.avatar_url = av.clone();
            }
            if patch.banner_url.is_empty()
                && let Some(ref bn) = rp.banner_url
            {
                patch.banner_url = bn.clone();
            }
            for alias in rp.aliases {
                if !alias.is_empty() && !patch.aliases.contains(&alias) {
                    patch.aliases.push(alias);
                }
            }
            for (url, active) in rp.urls {
                if !patch.raw_urls.contains(&url) {
                    patch.raw_urls.push(url.clone());
                }
                pids.extend(extract::extract_platform_ids_from_url(
                    &url,
                    "artist_urls",
                    active,
                ));
            }
            if !rp.bio.is_empty() {
                for url in extract::extract_urls_from_text(&rp.bio) {
                    if !patch.raw_urls.contains(&url) {
                        patch.raw_urls.push(url.clone());
                    }
                    pids.extend(extract::extract_platform_ids_from_url(
                        &url, "wiki_bio", true,
                    ));
                }
            }
            if let Some(ref cl) = rp.creator_links_json {
                let (lp, lu) = extract::extract_from_pawchive_links(&primary.engine, cl);
                pids.extend(lp);
                for url in lu {
                    if !patch.raw_urls.contains(&url) {
                        patch.raw_urls.push(url);
                    }
                }
            }
            if let Value::Object(meta_map) = rp.source_meta {
                let target = match patch.source_meta {
                    Value::Object(ref mut m) => m,
                    _ => {
                        patch.source_meta = json!({});
                        patch.source_meta.as_object_mut().expect("object")
                    }
                };
                for (k, v) in meta_map {
                    if !v.is_null() {
                        target.insert(k, v);
                    }
                }
            }
        }

        let record = self.local.with_conn(|conn| {
            store::upsert_artist_identity(
                conn,
                &primary,
                &eff_name,
                &patch,
                &pids,
                mark_remote_fetched,
                fetched_from_remote,
                now_ms,
            )
        })?;

        serde_json::to_value(record).map_err(|e| PtiloError::Internal {
            message: format!("serialize artist identity failed: {e}"),
        })
    }

    pub(super) fn record_pixiv_profile_identity(&self, profile: &Value) {
        let Some(uid) = profile.get("id").and_then(Value::as_u64).filter(|&v| v > 0) else {
            return;
        };
        let Ok(primary) = parse_workspace_id(&uid.to_string()) else {
            return;
        };
        let name = profile
            .get("name")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string();
        let account = profile
            .get("account")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string();
        let comment = profile
            .get("comment")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string();
        let avatar = profile
            .get("avatarUrl")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string();
        let banner = profile
            .get("backgroundImageUrl")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string();
        let (pids, raw_urls) = extract::extract_from_pixiv_profile(profile);
        let mut aliases = Vec::new();
        if !account.is_empty() {
            aliases.push(format!("@{account}"));
        }
        let patch = store::IdentityMetadataPatch {
            bio: comment,
            bio_markdown: String::new(),
            avatar_url: avatar,
            banner_url: banner,
            aliases,
            raw_urls,
            source_meta: json!({
                "region": profile.get("region").and_then(Value::as_str).unwrap_or(""),
                "account": account,
            }),
        };
        let now_ms = self.local.clock_now_ms();
        let _ = self.local.with_conn(|conn| {
            store::upsert_artist_identity(
                conn, &primary, &name, &patch, &pids, false, false, now_ms,
            )
        });
    }

    pub(super) fn record_follow_identity(
        &self,
        workspace_id: &str,
        display_name: &str,
        avatar_url: &str,
        extra_params: &Value,
    ) {
        let Ok(primary) = parse_workspace_id(workspace_id) else {
            return;
        };
        let (mut patch, pids) = store::collect_platform_ids_from_params(extra_params, &primary);
        if patch.avatar_url.is_empty() && !avatar_url.trim().is_empty() {
            patch.avatar_url = avatar_url.trim().to_string();
        }
        let now_ms = self.local.clock_now_ms();
        let _ = self.local.with_conn(|conn| {
            store::upsert_artist_identity(
                conn,
                &primary,
                display_name,
                &patch,
                &pids,
                false,
                false,
                now_ms,
            )
        });
    }

    pub(super) fn record_external_post_identity(&self, source_id: &str, post: &ExternalPostItem) {
        let author_id = post.author_id.trim();
        if author_id.is_empty() || author_id == "unknown" {
            return;
        }
        let sid = source_id.trim().to_ascii_lowercase();
        let ws_id = if author_id.starts_with("booru:") {
            author_id.to_string()
        } else if let Some(ref svc) = post.creator_service
            && !svc.trim().is_empty()
            && (PAWCHIVE_FAMILY.contains(&sid.as_str()) || sid == "creator_archive")
        {
            let svc_clean = svc.trim();
            if author_id.starts_with(&format!("{svc_clean}:")) {
                format!("booru:{sid}:{author_id}")
            } else {
                format!("booru:{sid}:{svc_clean}:{author_id}")
            }
        } else {
            format!("booru:{sid}:{author_id}")
        };
        let Ok(primary) = parse_workspace_id(&ws_id) else {
            return;
        };
        let mut raw_urls = Vec::new();
        let mut pids = Vec::new();
        for text in [&post.source_url, &post.description] {
            for url in extract::extract_urls_from_text(text) {
                if !raw_urls.contains(&url) {
                    raw_urls.push(url.clone());
                }
                pids.extend(extract::extract_platform_ids_from_url(
                    &url,
                    "post_source",
                    true,
                ));
            }
        }
        let patch = store::IdentityMetadataPatch {
            avatar_url: post.author_avatar_url.trim().to_string(),
            raw_urls,
            ..Default::default()
        };
        let now_ms = self.local.clock_now_ms();
        let _ = self.local.with_conn(|conn| {
            store::upsert_artist_identity(
                conn,
                &primary,
                &post.author_name,
                &patch,
                &pids,
                false,
                false,
                now_ms,
            )
        });
    }
}
