use super::*;

pub(super) fn normalized_archive_cookie(creds: &ExternalSiteCredentials) -> Option<String> {
    let raw = if !creds.cookie.trim().is_empty() {
        creds.cookie.trim()
    } else {
        creds.api_key.trim()
    };
    if raw.is_empty() {
        return None;
    }
    if raw.contains('=') {
        Some(raw.to_string())
    } else {
        Some(format!("session={raw}"))
    }
}

pub(super) fn build_archive_request(
    client: &reqwest::Client,
    method: reqwest::Method,
    engine: ExternalSiteEngine,
    base_url: &str,
    url: &str,
    creds: &ExternalSiteCredentials,
) -> reqwest::RequestBuilder {
    let mut req = client
        .request(method, url)
        .header("User-Agent", PAWCHIVE_UA)
        .header("Referer", format!("{}/", base_url.trim_end_matches('/')));
    if engine == ExternalSiteEngine::CreatorArchive {
        req = req.header("Accept", "text/css");
    } else {
        req = req.header("Accept", "application/json");
    }
    if let Some(cookie) = normalized_archive_cookie(creds) {
        req = req.header("Cookie", cookie);
    }
    req
}

pub(crate) fn build_archive_get(
    client: &reqwest::Client,
    engine: ExternalSiteEngine,
    base_url: &str,
    url: &str,
    creds: &ExternalSiteCredentials,
) -> reqwest::RequestBuilder {
    build_archive_request(client, reqwest::Method::GET, engine, base_url, url, creds)
}

/// Toggles remote creator favorite on Pawchive / Kemono / Coomer when a session cookie is present.
pub(crate) async fn toggle_remote_creator_favorite(
    engine: ExternalSiteEngine,
    base_url: &str,
    service: &str,
    artist_id: &str,
    is_favorite: bool,
    creds: &ExternalSiteCredentials,
) -> Result<bool, PtiloError> {
    if normalized_archive_cookie(creds).is_none() {
        return Ok(false);
    }
    let clean_base = base_url.trim_end_matches('/');
    let url = format!(
        "{clean_base}/api/v1/favorites/creator/{}/{}",
        service.trim(),
        artist_id.trim()
    );
    let client = build_http_client(creds, 20)?;
    let method = if is_favorite {
        reqwest::Method::POST
    } else {
        reqwest::Method::DELETE
    };
    let resp = build_archive_request(&client, method, engine, clean_base, &url, creds)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("creator favorite sync failed: {e}"),
        })?;
    let status = resp.status().as_u16();
    if status == 401 || status == 403 {
        return Err(PtiloError::Internal {
            message: "session expired or unauthorized".into(),
        });
    }
    Ok((200..300).contains(&status))
}

/// Toggles remote post favorite on Pawchive / Kemono / Coomer when a session cookie is present.
pub(crate) async fn toggle_remote_post_favorite(
    engine: ExternalSiteEngine,
    base_url: &str,
    service: &str,
    user: &str,
    post_id: &str,
    is_favorite: bool,
    creds: &ExternalSiteCredentials,
) -> Result<bool, PtiloError> {
    if normalized_archive_cookie(creds).is_none() {
        return Ok(false);
    }
    let clean_base = base_url.trim_end_matches('/');
    let url = format!(
        "{clean_base}/api/v1/favorites/post/{}/{}/{}",
        service.trim(),
        user.trim(),
        post_id.trim()
    );
    let client = build_http_client(creds, 20)?;
    let method = if is_favorite {
        reqwest::Method::POST
    } else {
        reqwest::Method::DELETE
    };
    let resp = build_archive_request(&client, method, engine, clean_base, &url, creds)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("post favorite sync failed: {e}"),
        })?;
    let status = resp.status().as_u16();
    if status == 401 || status == 403 {
        return Err(PtiloError::Internal {
            message: "session expired or unauthorized".into(),
        });
    }
    Ok((200..300).contains(&status))
}

/// Fetches remote followed creators from Pawchive / Kemono / Coomer account.
pub(crate) async fn fetch_remote_favorite_creators(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Option<Vec<Value>>, PtiloError> {
    if normalized_archive_cookie(creds).is_none() {
        return Ok(None);
    }
    let clean_base = base_url.trim_end_matches('/');
    let url = format!("{clean_base}/api/v1/account/favorites?type=artist");
    let client = build_http_client(creds, 20)?;
    let resp = build_archive_get(&client, engine, clean_base, &url, creds)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("fetch remote favorite creators failed: {e}"),
        })?;
    match resp.status().as_u16() {
        401 | 403 => return Ok(None),
        200 => {}
        status => {
            return Err(PtiloError::Internal {
                message: format!("fetch remote favorite creators HTTP {status}"),
            });
        }
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("favorite creators json parse failed: {e}"),
    })?;
    let Some(rows) = raw.as_array() else {
        return Ok(Some(Vec::new()));
    };
    let mut out = Vec::new();
    for item in rows {
        let Some(id) = item
            .get("id")
            .and_then(value_to_string)
            .filter(|s| !s.is_empty())
        else {
            continue;
        };
        let Some(service) = item
            .get("service")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        else {
            continue;
        };
        let name = item
            .get("name")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or(&id);
        out.push(json!({
            "canonicalKey": format!("booru:{source_id}:{service}:{id}"),
            "sourceId": source_id,
            "artistId": id,
            "artistName": name,
            "service": service,
            "avatarUrl": format!("{clean_base}/icons/{service}/{id}"),
        }));
    }
    Ok(Some(out))
}

/// Only the Pawchive account host receives the session. Redirects are disabled.
pub(crate) async fn fetch(
    session: &str,
    credentials: &ExternalSiteCredentials,
) -> Result<Option<(Vec<Value>, usize)>, PtiloError> {
    let base = pawchive_default_base();
    fetch_with_site_policy(&base, session, credentials).await
}

async fn fetch_with_site_policy(
    base: &str,
    session: &str,
    credentials: &ExternalSiteCredentials,
) -> Result<Option<(Vec<Value>, usize)>, PtiloError> {
    let mut credentials = credentials.clone();
    credentials.cookie = if session.contains('=') {
        session.to_string()
    } else {
        format!("session={session}")
    };
    let client = build_http_client_without_redirects(&credentials, 20)?;
    fetch_from(&client, base, &credentials).await
}

async fn fetch_from(
    client: &reqwest::Client,
    base: &str,
    credentials: &ExternalSiteCredentials,
) -> Result<Option<(Vec<Value>, usize)>, PtiloError> {
    let response = build_archive_get(
        client,
        ExternalSiteEngine::Pawchive,
        base,
        &format!("{base}/api/v1/account/favorites?type=post"),
        credentials,
    )
    .send()
    .await
    .map_err(|_| favorites_error("request failed"))?;
    match response.status().as_u16() {
        401 | 403 => return Ok(None),
        200 => {}
        status => return Err(favorites_error(&format!("HTTP {status}"))),
    }
    let data: Value = response
        .json()
        .await
        .map_err(|_| favorites_error("expected JSON"))?;
    parse_bookmarks(&data, base).map(Some)
}

fn favorites_error(message: &str) -> PtiloError {
    PtiloError::Internal {
        message: format!("Pawchive post favorites: {message}"),
    }
}

fn parse_bookmarks(data: &Value, base: &str) -> Result<(Vec<Value>, usize), PtiloError> {
    let rows = data
        .as_array()
        .ok_or_else(|| favorites_error("expected a list"))?;
    let mut items = Vec::new();
    let mut seen = HashSet::new();
    let mut skipped = 0;
    for row in rows {
        let raw = row.get("post").unwrap_or(row);
        let Some(item) = map_post_json(raw, ExternalSiteEngine::Pawchive, "pawchive", base, "", "")
            .filter(|item| parse_composite_post_id(&item.native_id).is_some())
        else {
            skipped += 1;
            continue;
        };
        if !seen.insert(item.native_id.clone()) {
            continue;
        }
        let mut bookmark = item.to_summary_json();
        let mut pages = Vec::new();
        let mut media_seen = HashSet::new();
        for url in &item.page_urls {
            if media_seen.insert(url) {
                pages.push(url.clone());
            }
        }
        for attachment in &item.attachments {
            if attachment.kind == "video"
                && !attachment.preview_only
                && media_seen.insert(&attachment.url)
            {
                pages.push(attachment.url.clone());
            }
        }
        if pages.is_empty()
            && !item.file_url.is_empty()
            && !item.attachments.iter().any(|attachment| {
                attachment.url == item.file_url
                    && attachment.kind == "video"
                    && attachment.preview_only
            })
        {
            pages.push(item.file_url.clone());
        }
        bookmark["pageCount"] = json!(pages.len().max(1));
        bookmark["pageUrls"] = json!(pages);
        bookmark["sourceDisplayName"] = json!("Pawchive");
        bookmark["authorTag"] = json!(item.author_id);
        bookmark["favoriteCount"] = json!(item.favorite_count);
        bookmark["mediaType"] = bookmark["type"].clone();
        items.push(bookmark);
    }
    Ok((items, skipped))
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::source_and_search::{
        SOURCE_AND_SEARCH_TABLES_SQL, insert_new_source_bookmarks, try_dispatch_source_and_search,
    };

    #[tokio::test]
    async fn favorites_import_uses_the_pawchive_site_proxy_profile() {
        use tokio::io::{AsyncReadExt, AsyncWriteExt};

        let proxy = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let proxy_addr = proxy.local_addr().unwrap();
        let worker = tokio::spawn(async move {
            let (mut socket, _) = proxy.accept().await.unwrap();
            let mut request = [0; 2048];
            let read = socket.read(&mut request).await.unwrap();
            let request = String::from_utf8_lossy(&request[..read]).to_ascii_lowercase();
            assert!(request.starts_with(
                "get http://upstream.example.test/api/v1/account/favorites?type=post"
            ));
            assert!(request.contains("cookie: session=test-session"));
            socket
                .write_all(b"HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\nConnection: close\r\n\r\n[]")
                .await
                .unwrap();
        });

        let credentials = ExternalSiteCredentials {
            network_policy: Some(ptilo_network::SourceNetworkPolicy {
                source_id: "pawchive".into(),
                mode: ptilo_network::DirectTransportMode::CustomProxy,
                proxy_url: Some(format!("http://{proxy_addr}")),
                ..ptilo_network::SourceNetworkPolicy::default_booru("pawchive")
            }),
            ..Default::default()
        };
        let result =
            fetch_with_site_policy("http://upstream.example.test", "test-session", &credentials)
                .await
                .unwrap();
        assert_eq!(result, Some((Vec::new(), 0)));
        worker.await.unwrap();
    }

    #[tokio::test]
    async fn favorites_request_and_repeat_import_preserve_bookmarks() {
        use std::io::{BufRead, BufReader, Write};
        let server = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
        let base = format!("http://{}", server.local_addr().unwrap());
        let worker = std::thread::spawn(move || {
            for (status, body) in [
                (
                    "200 OK",
                    r#"[{"id":"12","user":"34","service":"patreon","title":"A work","file":{"path":"/ab/cover.jpg","server":"https://images.example.invalid"},"attachments":[{"path":"/cd/clip.mp4","server":"https://videos.example.invalid"},{"path":"/ef/preview.mp4","preview_only":true}]},{"id":"bad"}]"#,
                ),
                ("200 OK", "[]"),
                ("401 Unauthorized", "{}"),
                ("200 OK", "<html>Sign in</html>"),
            ] {
                let (mut stream, _) = server.accept().unwrap();
                let headers: Vec<_> = BufReader::new(&stream)
                    .lines()
                    .map(Result::unwrap)
                    .take_while(|line| !line.is_empty())
                    .collect();
                assert_eq!(
                    headers[0],
                    "GET /api/v1/account/favorites?type=post HTTP/1.1"
                );
                assert!(headers.iter().any(|line| line == "cookie: session=test"));
                write!(stream, "HTTP/1.1 {status}\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}", body.len()).unwrap();
            }
        });
        let client = reqwest::Client::builder()
            .no_proxy()
            .timeout(std::time::Duration::from_secs(3))
            .build()
            .unwrap();
        let creds = ExternalSiteCredentials {
            cookie: "session=test".into(),
            ..Default::default()
        };
        let (items, skipped) = fetch_from(&client, &base, &creds).await.unwrap().unwrap();
        assert_eq!(skipped, 1);
        let conn = rusqlite::Connection::open_in_memory().unwrap();
        conn.execute_batch(SOURCE_AND_SEARCH_TABLES_SQL).unwrap();
        assert_eq!(insert_new_source_bookmarks(&conn, &items, 10).unwrap(), 1);
        assert_eq!(insert_new_source_bookmarks(&conn, &items, 20).unwrap(), 0);
        let saved = try_dispatch_source_and_search(
            &conn,
            "source_bookmark.list",
            &json!({"sourceId": "pawchive"}),
            20,
        )
        .unwrap()
        .unwrap();
        let work = &saved["data"]["items"][0];
        assert_eq!(saved["data"]["count"], 1);
        assert_eq!(work["canonicalKey"], "pawchive:patreon:34:12");
        assert_eq!(work["authorTag"], "patreon:34");
        assert_eq!(work["savedAtEpochMs"], 10);
        assert_eq!(work["sourceUrl"], format!("{base}/patreon/user/34/post/12"));
        assert_eq!(work["pageCount"], 2);
        assert_eq!(
            work["pageUrls"],
            json!([
                "https://images.example.invalid/data/ab/cover.jpg",
                "https://videos.example.invalid/data/cd/clip.mp4"
            ])
        );
        assert_eq!(work["mediaHeaders"]["Referer"], format!("{base}/"));
        assert_eq!(
            fetch_from(&client, &base, &creds).await.unwrap(),
            Some((vec![], 0))
        );
        assert!(fetch_from(&client, &base, &creds).await.unwrap().is_none());
        assert!(fetch_from(&client, &base, &creds).await.is_err());
        worker.join().unwrap();
    }
}
