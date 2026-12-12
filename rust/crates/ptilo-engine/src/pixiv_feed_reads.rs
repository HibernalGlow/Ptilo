use pixiv_client::models::illust::{Illust, TrendingTag};
use ptilo_contracts::PtiloError;
use serde::Deserialize;
use serde_json::Value;
use url::Url;

use crate::mapper;
use crate::service::{VendorPixivService, envelope};

#[derive(Deserialize)]
struct IllustPage {
    // Missing items indicate a malformed response, not a valid empty feed.
    illusts: Vec<Illust>,
    next_url: Option<String>,
}

#[derive(Deserialize)]
struct TrendingPage {
    trend_tags: Vec<TrendingTag>,
}

impl VendorPixivService {
    pub(crate) async fn read_illust_feed(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let mut initial_query = Vec::new();
        let string_param = |key| params.get(key).and_then(Value::as_str);
        let offset = params
            .get("offset")
            .and_then(Value::as_u64)
            .map(|n| n.to_string());
        let path = match method {
            "feed.home" => {
                initial_query.extend([
                    ("content_type", "illust"),
                    ("include_ranking_illusts", "true"),
                ]);
                "/v1/illust/recommended"
            }
            "feed.new_illusts" => {
                initial_query.extend([
                    ("filter", "for_ios"),
                    (
                        "content_type",
                        string_param("contentType").unwrap_or("illust"),
                    ),
                ]);
                "/v1/illust/new"
            }
            "feed.following" => {
                initial_query.push(("restrict", string_param("restrict").unwrap_or("all")));
                "/v2/illust/follow"
            }
            "ranking.feed" => {
                initial_query.push(("mode", string_param("mode").unwrap_or("day")));
                if let Some(date) = string_param("date") {
                    initial_query.push(("date", date));
                }
                if let Some(offset) = offset.as_deref() {
                    initial_query.push(("offset", offset));
                }
                "/v1/illust/ranking"
            }
            _ => unreachable!("feed dispatch must select an illustration feed"),
        };
        let cursor = string_param("cursor")
            .map(|cursor| continuation(cursor, path))
            .transpose()?;
        let continuation_query;
        let query = if let Some(pairs) = cursor.as_ref() {
            continuation_query = pairs
                .iter()
                .map(|(key, value)| (key.as_str(), value.as_str()))
                .collect::<Vec<_>>();
            &continuation_query
        } else {
            &initial_query
        };
        let page: IllustPage = self
            .session
            .call_authenticated(&self.local, async |api| {
                self.web
                    .read_json(
                        &self.local,
                        api.access_token().await.as_deref(),
                        path,
                        query,
                    )
                    .await
            })
            .await?;
        Ok(envelope(mapper::map_paged_illusts(
            &page.illusts,
            page.next_url.as_deref(),
        )))
    }

    pub(crate) async fn read_trending_tags(&self) -> Result<Value, PtiloError> {
        let page: TrendingPage = self
            .session
            .call_authenticated(&self.local, async |api| {
                self.web
                    .read_json(
                        &self.local,
                        api.access_token().await.as_deref(),
                        "/v1/trending-tags/illust",
                        &[],
                    )
                    .await
            })
            .await?;
        Ok(envelope(Value::Array(
            page.trend_tags
                .iter()
                .map(mapper::map_trending_tag)
                .collect(),
        )))
    }

    /// Smart Pixiv illustration search:
    /// - Strips leading `#` from tag queries.
    /// - Supports `cursor` (`next_url`) pagination for `/v1/search/illust` and
    ///   `/v1/search/popular-preview/illust`.
    /// - Automatically routes non-premium `popular_desc` / `popular_male_desc` /
    ///   `popular_female_desc` / `popular_preview` requests to `/v1/search/popular-preview/illust`,
    ///   with transparent fallback to `date_desc` if popular-preview is unavailable.
    /// - Enforces client-side `r18Mode` (`safe` / `r18`) and `only_ai` filters.
    pub(crate) async fn search_illustrations_smart(
        &self,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let raw_query = params
            .get("query")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let query = raw_query.trim_start_matches('#').trim();
        if query.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "missing required string parameter: query".into(),
            });
        }

        let r18_mode = params
            .get("r18Mode")
            .and_then(Value::as_str)
            .unwrap_or("all")
            .to_ascii_lowercase();
        let ai_mode = params
            .get("aiMode")
            .and_then(Value::as_str)
            .unwrap_or("all")
            .to_ascii_lowercase();
        let min_bookmarks = params
            .get("minBookmarks")
            .and_then(Value::as_u64)
            .unwrap_or(0);

        let filter_illusts = |mut illusts: Vec<Illust>| -> Vec<Illust> {
            illusts.retain(|item| {
                let is_r18 = item.x_restrict.unwrap_or(0) > 0;
                if r18_mode == "safe" && is_r18 {
                    return false;
                }
                if r18_mode == "r18" && !is_r18 {
                    return false;
                }
                let is_ai = item.illust_ai_type.unwrap_or(0) == 2;
                if ai_mode == "hide_ai" && is_ai {
                    return false;
                }
                if ai_mode == "only_ai" && !is_ai {
                    return false;
                }
                if min_bookmarks > 0 && item.total_bookmarks.unwrap_or(0) < min_bookmarks {
                    return false;
                }
                true
            });
            illusts
        };

        if let Some(cursor) = params
            .get("cursor")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            let target_path = if cursor.contains("/v1/search/popular-preview/illust") {
                "/v1/search/popular-preview/illust"
            } else {
                "/v1/search/illust"
            };
            let pairs = continuation(cursor, target_path)?;
            let query_refs: Vec<(&str, &str)> = pairs
                .iter()
                .map(|(k, v)| (k.as_str(), v.as_str()))
                .collect();
            let page: IllustPage = self
                .session
                .call_authenticated(&self.local, async |api| {
                    self.web
                        .read_json(
                            &self.local,
                            api.access_token().await.as_deref(),
                            target_path,
                            &query_refs,
                        )
                        .await
                })
                .await?;
            let illusts = filter_illusts(page.illusts);
            return Ok(envelope(mapper::map_paged_illusts(
                &illusts,
                page.next_url.as_deref(),
            )));
        }

        let sort_raw = params
            .get("sort")
            .and_then(Value::as_str)
            .unwrap_or("date_desc")
            .to_ascii_lowercase();
        let wants_premium_sort = matches!(
            sort_raw.as_str(),
            "popular_desc" | "popular_male_desc" | "popular_female_desc"
        );
        let is_premium = self
            .local
            .load_active_account()
            .ok()
            .flatten()
            .and_then(|acc| self.local.load_account_profile(acc.user_id).ok().flatten())
            .is_some_and(|prof| prof.is_premium);
        let use_popular_preview =
            sort_raw == "popular_preview" || (wants_premium_sort && !is_premium);

        let search_target = match params.get("searchTarget").and_then(Value::as_str) {
            Some("exact" | "exact_match_for_tags") => "exact_match_for_tags",
            Some("title" | "title_and_caption") => "title_and_caption",
            Some("keyword") => "keyword",
            _ => "partial_match_for_tags",
        };

        let fetch_popular_preview = || async {
            let mut preview_query = vec![
                ("word", query),
                ("search_target", search_target),
                ("filter", "for_ios"),
                ("include_translated_tag_results", "true"),
            ];
            if ai_mode == "hide_ai" {
                preview_query.push(("search_ai_type", "1"));
            }
            let page: IllustPage = self
                .session
                .call_authenticated(&self.local, async |api| {
                    self.web
                        .read_json(
                            &self.local,
                            api.access_token().await.as_deref(),
                            "/v1/search/popular-preview/illust",
                            &preview_query,
                        )
                        .await
                })
                .await?;
            Ok::<IllustPage, PtiloError>(page)
        };

        let fetch_standard = |override_sort: Option<pixiv_client::models::search::SearchSort>| async move {
            let mut options = mapper::build_search_options(params);
            if let Some(s) = override_sort {
                options.sort = Some(s);
            }
            let resp = self
                .session
                .call(&self.local, async |api| {
                    api.search_illust(query, options.clone()).await
                })
                .await?;
            let data = resp.data.ok_or_else(|| PtiloError::Internal {
                message: "unexpected pixiv response payload for search.illustrations".into(),
            })?;
            Ok::<IllustPage, PtiloError>(IllustPage {
                illusts: data.illusts,
                next_url: data.next_url,
            })
        };

        let page = if use_popular_preview {
            match fetch_popular_preview().await {
                Ok(p) => p,
                Err(_) => {
                    fetch_standard(Some(pixiv_client::models::search::SearchSort::DateDesc)).await?
                }
            }
        } else {
            match fetch_standard(None).await {
                Ok(p) => p,
                Err(err) if wants_premium_sort => match fetch_popular_preview().await {
                    Ok(p) => p,
                    Err(_) => {
                        fetch_standard(Some(pixiv_client::models::search::SearchSort::DateDesc))
                            .await
                            .map_err(|_| err)?
                    }
                },
                Err(err) => return Err(err),
            }
        };

        let illusts = filter_illusts(page.illusts);
        Ok(envelope(mapper::map_paged_illusts(
            &illusts,
            page.next_url.as_deref(),
        )))
    }
}

// The cursor only supplies query parameters. Never use it as the request URL or bearer destination.
pub(crate) fn continuation(cursor: &str, path: &str) -> Result<Vec<(String, String)>, PtiloError> {
    let valid = Url::parse(cursor).ok().filter(|url| {
        url.scheme() == "https"
            && url.host_str() == Some("app-api.pixiv.net")
            && url.port().is_none()
            && url.username().is_empty()
            && url.password().is_none()
            && url.path() == path
            && url.fragment().is_none()
            && url.query().is_some_and(|q| !q.is_empty())
    });
    valid
        .map(|url| url.query_pairs().into_owned().collect())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "invalid Pixiv feed continuation cursor".into(),
        })
}
