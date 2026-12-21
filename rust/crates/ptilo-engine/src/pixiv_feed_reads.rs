use chrono::NaiveDate;
use pixiv_client::models::illust::{Illust, TrendingTag};
use pixiv_client::models::search::SearchSort;
use ptilo_contracts::PtiloError;
use serde::Deserialize;
use serde_json::Value;
use url::Url;

use crate::mapper;
use crate::service::{VendorPixivService, envelope};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum SearchSortNotice {
    PopularPreviewDisabledForDateFilter,
    NonPremiumPopularFallbackForDateFilter,
}

impl SearchSortNotice {
    pub(crate) const fn code(self) -> &'static str {
        match self {
            Self::PopularPreviewDisabledForDateFilter => "popular_preview_disabled_for_date_filter",
            Self::NonPremiumPopularFallbackForDateFilter => {
                "non_premium_popular_fallback_for_date_filter"
            }
        }
    }
}

#[derive(Debug, Clone, Copy)]
pub(crate) struct ResolvedSearchRouting {
    pub(crate) use_popular_preview: bool,
    pub(crate) override_sort: Option<SearchSort>,
    pub(crate) effective_sort: &'static str,
    pub(crate) notice: Option<SearchSortNotice>,
}

fn parse_strict_iso_date(raw: &str) -> Result<NaiveDate, PtiloError> {
    let bytes = raw.as_bytes();
    let valid_shape = bytes.len() == 10
        && bytes[4] == b'-'
        && bytes[7] == b'-'
        && bytes[0..4].iter().all(u8::is_ascii_digit)
        && bytes[5..7].iter().all(u8::is_ascii_digit)
        && bytes[8..10].iter().all(u8::is_ascii_digit);
    if !valid_shape {
        return Err(PtiloError::InvalidArgument {
            message: "invalid_date_format: date must be YYYY-MM-DD".into(),
        });
    }
    NaiveDate::parse_from_str(raw, "%Y-%m-%d").map_err(|_| PtiloError::InvalidArgument {
        message: "invalid_date_format: date must be YYYY-MM-DD".into(),
    })
}

pub(crate) fn parse_and_validate_search_date_range(
    params: &Value,
) -> Result<(Option<NaiveDate>, Option<NaiveDate>), PtiloError> {
    let start = params
        .get("startDate")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(parse_strict_iso_date)
        .transpose()?;
    let end = params
        .get("endDate")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(parse_strict_iso_date)
        .transpose()?;
    if let (Some(s), Some(e)) = (start, end) {
        if s > e {
            return Err(PtiloError::InvalidArgument {
                message: "invalid_date_range: startDate cannot be after endDate".into(),
            });
        }
        if (e - s).num_days() > 366 {
            return Err(PtiloError::InvalidArgument {
                message: "date_range_too_long: Pixiv date range cannot exceed 1 year".into(),
            });
        }
    }
    Ok((start, end))
}

pub(crate) fn resolve_search_routing(
    sort_raw: &str,
    is_premium: bool,
    has_date_filter: bool,
) -> ResolvedSearchRouting {
    match sort_raw {
        "popular_preview" | "preview" => {
            if has_date_filter {
                ResolvedSearchRouting {
                    use_popular_preview: false,
                    override_sort: Some(SearchSort::DateDesc),
                    effective_sort: "date_desc",
                    notice: Some(SearchSortNotice::PopularPreviewDisabledForDateFilter),
                }
            } else {
                ResolvedSearchRouting {
                    use_popular_preview: true,
                    override_sort: None,
                    effective_sort: "popular_preview",
                    notice: None,
                }
            }
        }
        "popular_desc" | "popular_male_desc" | "popular_female_desc" => {
            if !is_premium && has_date_filter {
                ResolvedSearchRouting {
                    use_popular_preview: false,
                    override_sort: Some(SearchSort::DateDesc),
                    effective_sort: "date_desc",
                    notice: Some(SearchSortNotice::NonPremiumPopularFallbackForDateFilter),
                }
            } else if !is_premium {
                ResolvedSearchRouting {
                    use_popular_preview: true,
                    override_sort: None,
                    effective_sort: "popular_preview",
                    notice: None,
                }
            } else {
                let effective_sort = match sort_raw {
                    "popular_male_desc" => "popular_male_desc",
                    "popular_female_desc" => "popular_female_desc",
                    _ => "popular_desc",
                };
                ResolvedSearchRouting {
                    use_popular_preview: false,
                    override_sort: None,
                    effective_sort,
                    notice: None,
                }
            }
        }
        "date_asc" => ResolvedSearchRouting {
            use_popular_preview: false,
            override_sort: None,
            effective_sort: "date_asc",
            notice: None,
        },
        _ => ResolvedSearchRouting {
            use_popular_preview: false,
            override_sort: None,
            effective_sort: "date_desc",
            notice: None,
        },
    }
}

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
        let force_refresh = params
            .get("forceRefresh")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        if method == "ranking.feed" {
            let cache_key = format!(
                "ranking:{}:{}:{}:{}:{}",
                self.account_revision(),
                string_param("mode").unwrap_or("day"),
                string_param("date").unwrap_or(""),
                offset.as_deref().unwrap_or(""),
                string_param("cursor").unwrap_or(""),
            );
            let (mapped, _) = self
                .cache
                .get_or_fetch(
                    &cache_key,
                    std::time::Duration::from_secs(120),
                    force_refresh,
                    || async {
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
                        Ok(mapper::map_paged_illusts(
                            &page.illusts,
                            page.next_url.as_deref(),
                        ))
                    },
                )
                .await?;
            self.spawn_item_thumbnail_prefetch(&mapped, Vec::new());
            return Ok(envelope(mapped));
        }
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

        let (start_date, end_date) = parse_and_validate_search_date_range(params)?;
        let has_date_filter = start_date.is_some() || end_date.is_some();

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
        let routing = resolve_search_routing(&sort_raw, is_premium, has_date_filter);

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

        let fetch_standard = |override_sort: Option<SearchSort>| async move {
            let mut options = mapper::build_search_options(params);
            options.start_date = start_date;
            options.end_date = end_date;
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

        let mut effective_sort = routing.effective_sort;
        let mut notice = routing.notice;
        let page = if routing.use_popular_preview {
            match fetch_popular_preview().await {
                Ok(p) => p,
                Err(_) => {
                    effective_sort = "date_desc";
                    fetch_standard(Some(SearchSort::DateDesc)).await?
                }
            }
        } else {
            match fetch_standard(routing.override_sort).await {
                Ok(p) => p,
                Err(err) if wants_premium_sort && routing.override_sort.is_none() => {
                    if has_date_filter {
                        effective_sort = "date_desc";
                        notice = Some(SearchSortNotice::NonPremiumPopularFallbackForDateFilter);
                        fetch_standard(Some(SearchSort::DateDesc))
                            .await
                            .map_err(|_| err)?
                    } else {
                        match fetch_popular_preview().await {
                            Ok(p) => {
                                effective_sort = "popular_preview";
                                p
                            }
                            Err(_) => {
                                effective_sort = "date_desc";
                                fetch_standard(Some(SearchSort::DateDesc))
                                    .await
                                    .map_err(|_| err)?
                            }
                        }
                    }
                }
                Err(err) => return Err(err),
            }
        };

        let illusts = filter_illusts(page.illusts);
        let mut payload = mapper::map_paged_illusts(&illusts, page.next_url.as_deref());
        if let Some(obj) = payload.as_object_mut() {
            obj.insert("effectiveSort".into(), Value::String(effective_sort.into()));
            if let Some(n) = notice {
                obj.insert("noticeCode".into(), Value::String(n.code().into()));
            }
        }
        Ok(envelope(payload))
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

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn routing_disables_popular_preview_when_date_filter_is_active() {
        for is_premium in [false, true] {
            let r = resolve_search_routing("popular_preview", is_premium, true);
            assert!(!r.use_popular_preview);
            assert_eq!(r.effective_sort, "date_desc");
            assert!(matches!(r.override_sort, Some(SearchSort::DateDesc)));
            assert_eq!(
                r.notice,
                Some(SearchSortNotice::PopularPreviewDisabledForDateFilter)
            );
        }
        let preview_alias = resolve_search_routing("preview", false, true);
        assert!(!preview_alias.use_popular_preview);
        assert_eq!(preview_alias.effective_sort, "date_desc");
        assert_eq!(
            preview_alias.notice,
            Some(SearchSortNotice::PopularPreviewDisabledForDateFilter)
        );
    }

    #[test]
    fn routing_falls_back_non_premium_popular_sorts_to_date_desc_when_dated() {
        for sort in ["popular_desc", "popular_male_desc", "popular_female_desc"] {
            let dated = resolve_search_routing(sort, false, true);
            assert!(!dated.use_popular_preview);
            assert_eq!(dated.effective_sort, "date_desc");
            assert!(matches!(dated.override_sort, Some(SearchSort::DateDesc)));
            assert_eq!(
                dated.notice,
                Some(SearchSortNotice::NonPremiumPopularFallbackForDateFilter)
            );

            let undated = resolve_search_routing(sort, false, false);
            assert!(undated.use_popular_preview);
            assert_eq!(undated.effective_sort, "popular_preview");
            assert!(undated.override_sort.is_none());
            assert!(undated.notice.is_none());
        }
    }

    #[test]
    fn routing_keeps_premium_popular_and_date_sorts_intact_when_dated() {
        let prem = resolve_search_routing("popular_desc", true, true);
        assert!(!prem.use_popular_preview);
        assert_eq!(prem.effective_sort, "popular_desc");
        assert!(prem.override_sort.is_none());
        assert!(prem.notice.is_none());

        let date_asc = resolve_search_routing("date_asc", false, true);
        assert!(!date_asc.use_popular_preview);
        assert_eq!(date_asc.effective_sort, "date_asc");
        assert!(date_asc.override_sort.is_none());
        assert!(date_asc.notice.is_none());
    }

    #[test]
    fn validates_search_date_range_strictly() {
        assert_eq!(
            parse_and_validate_search_date_range(&json!({
                "startDate": "2026-10-01",
                "endDate": "2026-12-15"
            }))
            .unwrap(),
            (
                NaiveDate::from_ymd_opt(2026, 10, 1),
                NaiveDate::from_ymd_opt(2026, 12, 15)
            )
        );
        assert_eq!(
            parse_and_validate_search_date_range(&json!({
                "startDate": "2026-01-01",
                "endDate": "2027-01-01"
            }))
            .unwrap(),
            (
                NaiveDate::from_ymd_opt(2026, 1, 1),
                NaiveDate::from_ymd_opt(2027, 1, 1)
            )
        );

        let bad_fmt = parse_and_validate_search_date_range(&json!({
            "startDate": "2026-1-1"
        }))
        .unwrap_err();
        assert!(bad_fmt.to_string().contains("invalid_date_format"));

        let bad_calendar = parse_and_validate_search_date_range(&json!({
            "startDate": "2026-02-30"
        }))
        .unwrap_err();
        assert!(bad_calendar.to_string().contains("invalid_date_format"));

        let inverted = parse_and_validate_search_date_range(&json!({
            "startDate": "2026-12-15",
            "endDate": "2026-10-01"
        }))
        .unwrap_err();
        assert!(inverted.to_string().contains("invalid_date_range"));

        let too_long = parse_and_validate_search_date_range(&json!({
            "startDate": "2025-01-01",
            "endDate": "2026-01-03"
        }))
        .unwrap_err();
        assert!(too_long.to_string().contains("date_range_too_long"));
    }
}
