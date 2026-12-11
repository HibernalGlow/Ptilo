use std::sync::Arc;
use std::time::Instant;

use pixiv_client::models::novel::NovelDetail;
use pixiv_client::{ClientConfig, Config, PixivError};
use ptilo_contracts::PtiloError;
use reqwest::{Client, Response, StatusCode};
use serde::de::DeserializeOwned;
use serde_json::{Map, Value, json};
use url::Url;

use crate::cloud_and_oauth::{
    PkceTokenExchangeResult, extract_pkce_code, parse_pkce_token_response, send_pkce_token_post,
};
use crate::direct_config::{
    APP_API_HOST, DesktopProxyType, OAUTH_HOST, PixivNetworkTarget, rewrite_app_api_base,
};
use crate::direct_tls::PixivDirectTransport;
use crate::direct_tuner::{
    RouteTier, TransportFailureKind, classify_reqwest_error, is_failover_eligible,
};
use crate::local_store::LocalEngine;

/// Ptilo-owned App API extensions for paths not implemented by the upstream library.
pub(crate) struct PixivWebReads {
    host: &'static str,
    auth_host: &'static str,
    is_local_test_host: bool,
    proxy_override: Option<String>,
    fallback_client: Client,
    transport: Arc<PixivDirectTransport>,
}

impl PixivWebReads {
    pub fn new(
        config: &Config,
        client_config: &ClientConfig,
        transport: Arc<PixivDirectTransport>,
    ) -> Self {
        let mut builder = Client::builder()
            .timeout(client_config.timeout)
            .user_agent(&client_config.user_agent);
        if let Some(proxy) = &client_config.proxy
            && let Ok(proxy) = reqwest::Proxy::all(proxy)
        {
            builder = builder.proxy(proxy);
        }
        let is_local_test_host = config.host.starts_with("http://127.0.0.1")
            || config.host.starts_with("http://localhost");
        Self {
            host: config.host,
            auth_host: config.auth_host,
            is_local_test_host,
            proxy_override: client_config.proxy.clone(),
            fallback_client: builder.build().expect("failed to build Pixiv HTTP client"),
            transport,
        }
    }

    pub async fn client_and_base(
        &self,
        local: &LocalEngine,
        target: PixivNetworkTarget,
    ) -> Result<(Client, String), PtiloError> {
        let (client, base, _) = self.client_base_and_tier(local, target).await?;
        Ok((client, base))
    }

    async fn client_base_and_tier(
        &self,
        local: &LocalEngine,
        target: PixivNetworkTarget,
    ) -> Result<(Client, String, RouteTier), PtiloError> {
        if self.is_local_test_host {
            let base = if target == PixivNetworkTarget::OAuth {
                self.auth_host.to_string()
            } else {
                self.host.to_string()
            };
            return Ok((self.fallback_client.clone(), base, RouteTier::DirectSystem));
        }
        let mut cfg = local.load_effective_network_config();
        if let Some(proxy) = &self.proxy_override
            && !(cfg.direct_connect && cfg.bypass_system_proxy)
            && cfg.explicit_proxy_url().is_none()
        {
            let lower = proxy.to_ascii_lowercase();
            cfg.desktop_proxy_type = if lower.starts_with("socks") {
                DesktopProxyType::Socks5
            } else {
                DesktopProxyType::Http
            };
            cfg.desktop_proxy_host = proxy.clone();
            cfg.desktop_proxy_port = 1;
        }
        let (client, _, _, tier) = self
            .transport
            .client_for_best_tier(target, &cfg, false)
            .await?;
        let base = match target {
            PixivNetworkTarget::OAuth => rewrite_app_api_base(OAUTH_HOST, &cfg.app_api_proxy)
                .unwrap_or_else(|| self.auth_host.to_string()),
            PixivNetworkTarget::AppApi => rewrite_app_api_base(APP_API_HOST, &cfg.app_api_proxy)
                .unwrap_or_else(|| self.host.to_string()),
            PixivNetworkTarget::Web => "https://www.pixiv.net".to_string(),
            PixivNetworkTarget::Image => "https://i.pximg.net".to_string(),
        };
        Ok((client, base, tier))
    }

    pub async fn exchange_pkce(
        &self,
        local: &LocalEngine,
        config: &Config,
        code_or_callback_url: &str,
        code_verifier: &str,
    ) -> Result<PkceTokenExchangeResult, PtiloError> {
        let code = extract_pkce_code(code_or_callback_url)?;
        let verifier = code_verifier.trim();
        if verifier.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "codeVerifier is empty".into(),
            });
        }

        let mut ech_retried = false;
        let mut attempts = 0u8;
        let resp = loop {
            let (client, base, tier) = self
                .client_base_and_tier(local, PixivNetworkTarget::OAuth)
                .await?;
            let started = Instant::now();
            match send_pkce_token_post(&client, config, &base, &code, verifier).await {
                Ok(r) => {
                    if !self.is_local_test_host {
                        let ms = (started.elapsed().as_millis() as u64).max(1);
                        self.transport
                            .tuner()
                            .record_success(PixivNetworkTarget::OAuth, tier, ms);
                    }
                    break r;
                }
                Err(err) if !self.is_local_test_host => {
                    let kind = classify_reqwest_error(&err);
                    if let TransportFailureKind::EchRejected(ref retry_configs) = kind
                        && !ech_retried
                    {
                        ech_retried = true;
                        self.transport
                            .handle_ech_rejection(retry_configs.clone())
                            .await;
                        continue;
                    }
                    let is_stall = matches!(kind, TransportFailureKind::Timeout);
                    self.transport.tuner().record_failure(
                        PixivNetworkTarget::OAuth,
                        tier,
                        is_stall,
                        Some(err.to_string()),
                    );
                    attempts += 1;
                    if attempts < 3 && is_failover_eligible(&kind, false) {
                        continue;
                    }
                    return Err(PtiloError::Internal {
                        message: format!("PKCE token exchange request failed: {err}"),
                    });
                }
                Err(err) => {
                    return Err(PtiloError::Internal {
                        message: format!("PKCE token exchange request failed: {err}"),
                    });
                }
            }
        };
        parse_pkce_token_response(resp).await
    }

    pub async fn get(
        &self,
        local: &LocalEngine,
        token: Option<&str>,
        path: &str,
        params: &[(&str, &str)],
    ) -> pixiv_client::Result<Response> {
        self.request(local, token, path, params, None).await
    }

    pub async fn post_form(
        &self,
        local: &LocalEngine,
        token: Option<&str>,
        path: &str,
        form: &[(&str, &str)],
    ) -> pixiv_client::Result<Value> {
        let raw: Value = self
            .request(local, token, path, &[], Some(form))
            .await?
            .json()
            .await?;
        if raw.get("error").is_some_and(|value| !value.is_null()) {
            return Err(PixivError::Other("Pixiv returned an error response".into()));
        }
        Ok(raw)
    }

    async fn request(
        &self,
        local: &LocalEngine,
        token: Option<&str>,
        path: &str,
        params: &[(&str, &str)],
        form: Option<&[(&str, &str)]>,
    ) -> pixiv_client::Result<Response> {
        let build_url = |b: &str| -> pixiv_client::Result<Url> {
            let mut url = Url::parse(&format!("{}{path}", b.trim_end_matches('/')))
                .map_err(|_| PixivError::Other("invalid Pixiv API URL".into()))?;
            if !params.is_empty() {
                url.query_pairs_mut().extend_pairs(params.iter().copied());
            }
            Ok(url)
        };
        let send_req = |c: Client, u: Url| async move {
            let request = match form {
                Some(form) => c.post(u).form(form),
                None => c.get(u),
            };
            let mut request = request
                .header("Referer", "https://app-api.pixiv.net/")
                .header("Accept-Language", "zh_CN")
                .header("App-Accept-Language", "zh-hans");
            if let Some(token) = token {
                request = request.bearer_auth(token);
            }
            request.send().await
        };

        let mut ech_retried = false;
        let mut attempts = 0u8;
        let response = loop {
            let (client, base, tier) = self
                .client_base_and_tier(local, PixivNetworkTarget::AppApi)
                .await
                .map_err(|e| PixivError::Other(e.to_string()))?;
            let started = Instant::now();
            match send_req(client, build_url(&base)?).await {
                Ok(r) => {
                    if !self.is_local_test_host {
                        let ms = (started.elapsed().as_millis() as u64).max(1);
                        self.transport
                            .tuner()
                            .record_success(PixivNetworkTarget::AppApi, tier, ms);
                    }
                    break r;
                }
                Err(err) if !self.is_local_test_host => {
                    let kind = classify_reqwest_error(&err);
                    if let TransportFailureKind::EchRejected(ref retry_configs) = kind
                        && !ech_retried
                    {
                        ech_retried = true;
                        self.transport
                            .handle_ech_rejection(retry_configs.clone())
                            .await;
                        continue;
                    }
                    let is_stall = matches!(kind, TransportFailureKind::Timeout);
                    self.transport.tuner().record_failure(
                        PixivNetworkTarget::AppApi,
                        tier,
                        is_stall,
                        Some(err.to_string()),
                    );
                    attempts += 1;
                    if attempts < 3 && is_failover_eligible(&kind, true) {
                        continue;
                    }
                    return Err(err.into());
                }
                Err(err) => return Err(err.into()),
            }
        };
        let status = response.status();
        if !status.is_success() {
            // Pixiv sometimes reports an invalid access token as HTTP 400 rather than 401.
            // Do not retry unrelated bad requests or include the response body in diagnostics.
            if token.is_some()
                && status == StatusCode::BAD_REQUEST
                && let Ok(body) = response.json::<Value>().await
                && body
                    .pointer("/error/message")
                    .and_then(Value::as_str)
                    .is_some_and(|message| {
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
        local: &LocalEngine,
        token: Option<&str>,
        path: &str,
        params: &[(&str, &str)],
    ) -> pixiv_client::Result<T> {
        let raw: Value = self.get(local, token, path, params).await?.json().await?;
        if raw.get("error").is_some_and(|value| !value.is_null()) {
            return Err(PixivError::Other("Pixiv returned an error response".into()));
        }
        Ok(serde_json::from_value(raw)?)
    }

    pub async fn novel(
        &self,
        local: &LocalEngine,
        token: Option<&str>,
        id: u64,
    ) -> pixiv_client::Result<Value> {
        let response = self
            .get(
                local,
                token,
                "/webview/v2/novel",
                &[("id", &id.to_string()), ("viewer_version", "20221031")],
            )
            .await?;
        parse_web_novel(&response.text().await?)
    }

    pub async fn comments(
        &self,
        local: &LocalEngine,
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
        let response = self
            .get(local, token, "/v3/illust/comments", &query)
            .await?;
        map_comments(&response.json().await?)
    }
}

fn parse_web_novel(html: &str) -> pixiv_client::Result<Value> {
    let roots = [
        "Object.defineProperty(window, 'pixiv'",
        "Object.defineProperty(window, \"pixiv\"",
    ];
    let parsed = roots
        .iter()
        .filter_map(|marker| html.split_once(marker).map(|(_, tail)| tail))
        .find_map(|tail| {
            // Keep the scan inside the script containing the property, not a later script.
            let script = tail.split("</script").next()?;
            let after_value = after_js_property(script, "value")?;
            let raw = after_value.trim_start();
            if !raw.starts_with('{') {
                return None;
            }
            // Real Pixiv WebView HTML embeds a JS object literal with unquoted keys
            // (`development: false, user: {...}, novel: {...}, isOwnWork: false`),
            // where only the nested `novel` value is strict JSON.
            if let Some(novel_raw) = extract_js_object_property(raw, "novel")
                && let Some(novel_val) = parse_json_object_prefix(novel_raw)
            {
                return Some(novel_val);
            }
            parse_json_object_prefix(raw).map(|root| root.get("novel").cloned().unwrap_or(root))
        })
        .or_else(|| find_novel_object_in_scripts(html))
        .ok_or_else(|| {
            PixivError::Other("missing or invalid Pixiv novel WebView payload".into())
        })?;
    if parsed.get("text").and_then(Value::as_str).is_none() {
        return Err(PixivError::Other(
            "missing Pixiv novel text in WebView payload".into(),
        ));
    }
    Ok(parsed)
}

fn parse_json_object_prefix(raw: &str) -> Option<Value> {
    let trimmed = raw.trim_start();
    if !trimmed.starts_with('{') {
        return None;
    }
    let cleaned = object_without_trailing_commas(trimmed)?;
    serde_json::from_slice::<Value>(&cleaned).ok()
}

fn after_js_property<'a>(input: &'a str, key: &str) -> Option<&'a str> {
    let bytes = input.as_bytes();
    let key_bytes = key.as_bytes();
    let mut i = 0;
    while i + key_bytes.len() <= bytes.len() {
        if &bytes[i..i + key_bytes.len()] == key_bytes {
            let prev_ok = i == 0 || !is_js_ident_continue(bytes[i - 1]);
            let mut j = i + key_bytes.len();
            if prev_ok {
                while j < bytes.len() && bytes[j].is_ascii_whitespace() {
                    j += 1;
                }
                if bytes.get(j) == Some(&b':') {
                    return Some(&input[j + 1..]);
                }
            }
        }
        i += 1;
    }
    None
}

fn find_novel_object_in_scripts(html: &str) -> Option<Value> {
    let mut rest = html;
    while let Some((_, after_open)) = rest.split_once("<script") {
        let Some((_, body_and_tail)) = after_open.split_once('>') else {
            break;
        };
        let (script, next_rest) = match body_and_tail.split_once("</script") {
            Some((s, tail)) => (s, tail),
            None => (body_and_tail, ""),
        };
        if let Some(after_novel) = after_js_property(script, "novel")
            && let Some(val) = parse_json_object_prefix(after_novel)
            && val.get("text").and_then(Value::as_str).is_some()
        {
            return Some(val);
        }
        rest = next_rest;
    }
    None
}

fn is_js_ident_start(b: u8) -> bool {
    b.is_ascii_alphabetic() || b == b'_' || b == b'$'
}

fn is_js_ident_continue(b: u8) -> bool {
    b.is_ascii_alphanumeric() || b == b'_' || b == b'$'
}

fn skip_js_ws_and_comments(bytes: &[u8], mut i: usize) -> usize {
    while i < bytes.len() {
        if bytes[i].is_ascii_whitespace() {
            i += 1;
        } else if i + 1 < bytes.len() && bytes[i] == b'/' && bytes[i + 1] == b'/' {
            i += 2;
            while i < bytes.len() && bytes[i] != b'\n' {
                i += 1;
            }
        } else if i + 1 < bytes.len() && bytes[i] == b'/' && bytes[i + 1] == b'*' {
            i += 2;
            while i + 1 < bytes.len() && !(bytes[i] == b'*' && bytes[i + 1] == b'/') {
                i += 1;
            }
            i = (i + 2).min(bytes.len());
        } else {
            break;
        }
    }
    i
}

fn skip_js_string(bytes: &[u8], mut i: usize) -> usize {
    let quote = bytes[i];
    i += 1;
    let mut escaped = false;
    while i < bytes.len() {
        let b = bytes[i];
        i += 1;
        if escaped {
            escaped = false;
        } else if b == b'\\' {
            escaped = true;
        } else if b == quote {
            break;
        }
    }
    i
}

/// Scans top-level properties of a JS object literal (`{ key: value, ... }`) with
/// quoted or unquoted keys and returns the slice starting at `target_key`'s value.
fn extract_js_object_property<'a>(js_obj: &'a str, target_key: &str) -> Option<&'a str> {
    let bytes = js_obj.as_bytes();
    if bytes.first() != Some(&b'{') {
        return None;
    }
    let mut i = 1;
    loop {
        i = skip_js_ws_and_comments(bytes, i);
        if i >= bytes.len() || bytes[i] == b'}' {
            return None;
        }
        let key_slice = if matches!(bytes[i], b'"' | b'\'') {
            let start = i + 1;
            let end_after_quote = skip_js_string(bytes, i);
            if end_after_quote <= start || end_after_quote > bytes.len() {
                return None;
            }
            i = end_after_quote;
            &js_obj[start..end_after_quote - 1]
        } else if is_js_ident_start(bytes[i]) {
            let start = i;
            i += 1;
            while i < bytes.len() && is_js_ident_continue(bytes[i]) {
                i += 1;
            }
            &js_obj[start..i]
        } else {
            return None;
        };

        i = skip_js_ws_and_comments(bytes, i);
        if bytes.get(i) != Some(&b':') {
            return None;
        }
        i = skip_js_ws_and_comments(bytes, i + 1);
        if key_slice == target_key {
            return Some(&js_obj[i..]);
        }

        // Skip this property's value until the next top-level `,` or closing `}`.
        let mut depth = 0usize;
        while i < bytes.len() {
            let b = bytes[i];
            if matches!(b, b'"' | b'\'' | b'`') {
                i = skip_js_string(bytes, i);
                continue;
            }
            if b == b'/' && i + 1 < bytes.len() && matches!(bytes[i + 1], b'/' | b'*') {
                i = skip_js_ws_and_comments(bytes, i);
                continue;
            }
            match b {
                b'{' | b'[' | b'(' => {
                    depth += 1;
                    i += 1;
                }
                b'}' | b']' | b')' => {
                    if depth == 0 {
                        return None;
                    }
                    depth -= 1;
                    i += 1;
                }
                b',' if depth == 0 => {
                    i += 1;
                    break;
                }
                _ => i += 1,
            }
        }
    }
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
