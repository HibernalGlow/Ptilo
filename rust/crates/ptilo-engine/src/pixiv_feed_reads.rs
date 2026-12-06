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
                    .read_json(api.access_token().await.as_deref(), path, query)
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
}

// The cursor only supplies query parameters. Never use it as the request URL or bearer destination.
fn continuation(cursor: &str, path: &str) -> Result<Vec<(String, String)>, PtiloError> {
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
