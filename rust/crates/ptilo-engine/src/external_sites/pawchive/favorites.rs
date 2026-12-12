use super::*;

pub(super) fn build_archive_get(
    client: &reqwest::Client,
    engine: ExternalSiteEngine,
    base_url: &str,
    url: &str,
    creds: &ExternalSiteCredentials,
) -> reqwest::RequestBuilder {
    let mut req = client
        .get(url)
        .header("User-Agent", PAWCHIVE_UA)
        .header("Referer", format!("{}/", base_url.trim_end_matches('/')));
    if engine == ExternalSiteEngine::CreatorArchive {
        req = req.header("Accept", "text/css");
    } else {
        req = req.header("Accept", "application/json");
    }
    let cookie = if !creds.cookie.trim().is_empty() {
        creds.cookie.trim()
    } else {
        creds.api_key.trim()
    };
    if !cookie.is_empty() {
        req = req.header("Cookie", cookie);
    }
    req
}

/// Only the Pawchive account host receives the session. Redirects are disabled.
pub(crate) async fn fetch(session: &str) -> Result<Option<(Vec<Value>, usize)>, PtiloError> {
    let base = pawchive_default_base();
    let client = reqwest::Client::builder()
        .redirect(reqwest::redirect::Policy::none())
        .timeout(std::time::Duration::from_secs(20))
        .build()
        .map_err(|_| favorites_error("could not initialize the HTTP client"))?;
    let credentials = ExternalSiteCredentials {
        cookie: format!("session={session}"),
        ..Default::default()
    };
    fetch_from(&client, &base, &credentials).await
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
