use pixiv_client::models::novel::NovelDetail;
use pixiv_client::{ClientConfig, Config, PixivError};
use reqwest::{Client, Response, StatusCode};
use serde::de::DeserializeOwned;
use serde_json::{Map, Value, json};
use url::Url;

/// Ptilo-owned App API extensions for paths not implemented by the upstream library.
pub(crate) struct PixivWebReads {
    host: &'static str,
    client: Client,
}

impl PixivWebReads {
    pub fn new(config: &Config, client_config: &ClientConfig) -> Self {
        let mut builder = Client::builder()
            .timeout(client_config.timeout)
            .user_agent(&client_config.user_agent);
        if let Some(proxy) = &client_config.proxy
            && let Ok(proxy) = reqwest::Proxy::all(proxy)
        {
            builder = builder.proxy(proxy);
        }
        Self {
            host: config.host,
            client: builder.build().expect("failed to build Pixiv HTTP client"),
        }
    }

    pub async fn exchange_pkce(
        &self,
        config: &Config,
        code: &str,
        verifier: &str,
    ) -> Result<crate::cloud_and_oauth::PkceTokenExchangeResult, ptilo_contracts::PtiloError> {
        crate::cloud_and_oauth::exchange_pkce_code(&self.client, config, code, verifier).await
    }

    pub async fn get(
        &self,
        token: Option<&str>,
        path: &str,
        params: &[(&str, &str)],
    ) -> pixiv_client::Result<Response> {
        let mut url = Url::parse(&format!("{}{path}", self.host))
            .map_err(|_| PixivError::Other("invalid Pixiv API URL".into()))?;
        if !params.is_empty() {
            url.query_pairs_mut().extend_pairs(params.iter().copied());
        }
        let mut request = self
            .client
            .get(url)
            .header("Referer", "https://app-api.pixiv.net/")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
        if let Some(token) = token {
            request = request.bearer_auth(token);
        }
        let response = request.send().await?;
        let status = response.status();
        if !status.is_success() {
            // Pixiv sometimes reports an invalid access token as HTTP 400 rather than 401.
            // Do not retry unrelated bad requests or include the response body in diagnostics.
            if token.is_some() && status == StatusCode::BAD_REQUEST
                && let Ok(body) = response.json::<Value>().await
                && body.pointer("/error/message").and_then(Value::as_str).is_some_and(|message| {
                    message.contains("OAuth process") && message.contains("Access Token")
                })
            {
                return Err(PixivError::Status(StatusCode::UNAUTHORIZED));
            }
            return Err(PixivError::Status(status));
        }
        Ok(response)
    }

    pub async fn read_json<T: DeserializeOwned>(
        &self,
        token: Option<&str>,
        path: &str,
        params: &[(&str, &str)],
    ) -> pixiv_client::Result<T> {
        let raw: Value = self.get(token, path, params).await?.json().await?;
        if raw.get("error").is_some_and(|value| !value.is_null()) {
            return Err(PixivError::Other("Pixiv returned an error response".into()));
        }
        Ok(serde_json::from_value(raw)?)
    }

    pub async fn novel(&self, token: Option<&str>, id: u64) -> pixiv_client::Result<Value> {
        let response = self
            .get(
                token,
                "/webview/v2/novel",
                &[("id", &id.to_string()), ("viewer_version", "20221031")],
            )
            .await?;
        parse_web_novel(&response.text().await?)
    }

    pub async fn comments(
        &self,
        token: Option<&str>,
        id: u64,
        offset: Option<u64>,
    ) -> pixiv_client::Result<Value> {
        let id = id.to_string();
        let offset = offset.map(|value| value.to_string());
        let mut query = vec![("illust_id", id.as_str())];
        if let Some(offset) = &offset {
            query.push(("offset", offset));
        }
        let response = self.get(token, "/v3/illust/comments", &query).await?;
        map_comments(&response.json().await?)
    }
}

fn parse_web_novel(html: &str) -> pixiv_client::Result<Value> {
    let roots = [
        "Object.defineProperty(window, 'pixiv'",
        "Object.defineProperty(window, \"pixiv\"",
    ];
    let root = roots
        .iter()
        .filter_map(|marker| html.split_once(marker).map(|(_, tail)| tail))
        .find_map(|tail| {
            // Keep the scan inside the script containing the property, not a later script.
            let script = tail.split("</script").next()?;
            let (_, after_value) = script.split_once("value:")?;
            let raw = after_value.trim_start();
            if !raw.starts_with('{') {
                return None;
            }
            let cleaned = object_without_trailing_commas(raw)?;
            serde_json::from_slice::<Value>(&cleaned).ok()
        })
        .ok_or_else(|| {
            PixivError::Other("missing or invalid Pixiv novel WebView payload".into())
        })?;
    let novel = root.get("novel").unwrap_or(&root);
    if novel.get("text").and_then(Value::as_str).is_none() {
        return Err(PixivError::Other(
            "missing Pixiv novel text in WebView payload".into(),
        ));
    }
    Ok(novel.clone())
}

// Extract one JSON object and tolerate trailing commas in the HTML's JS literal.
// Quotes and escapes shield prose (including `});`, commas and emoji) from the scanner.
fn object_without_trailing_commas(raw: &str) -> Option<Vec<u8>> {
    let mut out = Vec::new();
    let mut depth = 0;
    let mut quoted = false;
    let mut escaped = false;
    let mut input = raw.bytes().peekable();
    while let Some(byte) = input.next() {
        if quoted {
            if escaped {
                escaped = false;
            } else if byte == b'\\' {
                escaped = true;
            } else if byte == b'"' {
                quoted = false;
            }
        } else {
            match byte {
                b'"' => quoted = true,
                b'{' => depth += 1,
                b'}' => {
                    depth -= 1;
                    if depth == 0 {
                        out.push(byte);
                        return Some(out);
                    }
                }
                b',' => {
                    while input.peek().is_some_and(u8::is_ascii_whitespace) {
                        input.next();
                    }
                    if matches!(input.peek(), Some(b'}' | b']')) {
                        continue;
                    }
                }
                _ => {}
            }
        }
        out.push(byte);
    }
    None
}

pub(crate) fn map_novel_read(novel: &Value, detail: Option<&NovelDetail>, id: u64) -> Value {
    let detail = detail.map(|d| &d.novel);
    let series = detail.and_then(|n| n.series.as_ref());
    let mut images = Map::new();
    for (field, prefix, keys) in [
        (
            "images",
            "uploadedimage",
            &["1200x1200", "original", "480mw", "240mw", "128x128"][..],
        ),
        (
            "illusts",
            "pixivimage",
            &["medium", "large", "original", "small", "url"][..],
        ),
    ] {
        if let Some(entries) = novel[field].as_object() {
            for (id, entry) in entries {
                let urls = if field == "images" {
                    &entry["urls"]
                } else {
                    &entry["illust"]["images"]
                };
                if let Some(url) = keys.iter().find_map(|key| http_url(&urls[*key])) {
                    images.insert(format!("{prefix}:{id}"), json!(url));
                }
            }
        }
    }
    json!({
        "id": id,
        "title": detail.map(|n| n.title.as_str()).filter(|s| !s.trim().is_empty())
            .or_else(|| novel["title"].as_str()).unwrap_or_default(),
        "coverUrl": novel["coverUrl"].as_str(),
        "authorName": detail.and_then(|n| n.user.as_ref()).and_then(|u| u.name.as_deref()).unwrap_or_default(),
        "text": novel["text"],
        "prevNovelId": positive_id(&novel["seriesNavigation"]["prevNovel"]["id"]),
        "nextNovelId": positive_id(&novel["seriesNavigation"]["nextNovel"]["id"]),
        "isBookmarked": detail.and_then(|n| n.is_bookmarked).unwrap_or(false),
        "seriesId": series.and_then(|s| s.id).or_else(|| positive_id(&novel["seriesId"])),
        "seriesTitle": series.and_then(|s| s.title.as_deref()).filter(|s| !s.trim().is_empty())
            .or_else(|| novel["seriesTitle"].as_str()),
        "images": images,
    })
}

fn http_url(value: &Value) -> Option<&str> {
    let raw = value.as_str()?.trim();
    let parsed = Url::parse(raw).ok()?;
    (matches!(parsed.scheme(), "http" | "https")
        && parsed.has_host()
        && !raw
            .chars()
            .any(|ch| ch.is_whitespace() || ch.is_control() || ch == '\\'))
    .then_some(raw)
}

fn positive_id(value: &Value) -> Option<u64> {
    value
        .as_u64()
        .or_else(|| value.as_str()?.parse().ok())
        .filter(|id| *id > 0)
}

fn map_comments(raw: &Value) -> pixiv_client::Result<Value> {
    let comments = raw["comments"]
        .as_array()
        .ok_or_else(|| PixivError::Other("unexpected Pixiv v3 comments payload".into()))?;
    Ok(Value::Array(comments.iter().map(|comment| {
        let user = &comment["user"];
        let stamp = &comment["stamp"];
        json!({
            "id": positive_id(&comment["id"]).unwrap_or(0),
            "comment": comment["comment"].as_str().unwrap_or_default(),
            "date": comment["date"].as_str().unwrap_or_default(),
            "userId": positive_id(&user["id"]).unwrap_or(0),
            "userName": user["name"].as_str().unwrap_or("Pixiv User"),
            "userAvatarUrl": user["profile_image_urls"]["medium"].as_str().unwrap_or_default(),
            "parentCommentId": positive_id(&comment["parent_comment"]["id"])
                .or_else(|| positive_id(&comment["parent_comment_id"])),
            "hasReplies": comment["has_replies"].as_bool().unwrap_or(false),
            "replyCount": comment["reply_count"].as_u64().unwrap_or(0),
            "stampId": positive_id(&stamp["stamp_id"]),
            "stampUrl": stamp["stamp_url"].as_str(),
        })
    }).collect()))
}
