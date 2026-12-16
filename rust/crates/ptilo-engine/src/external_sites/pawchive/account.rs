use super::super::{
    ExternalSiteCredentials, build_http_client, build_http_client_without_redirects,
};
use serde_json::{Value, json};

const ACCOUNT_UA: &str = "Venire-Ptilo-Rust/1.0 (Pawchive account)";

fn normalize_cookie(raw: &str) -> Option<String> {
    let mut value = raw.trim();
    if let Some(rest) = value.strip_prefix("session=") {
        value = rest;
    }
    value = value.split(';').next().unwrap_or("").trim();
    (!value.is_empty()).then(|| value.to_owned())
}

fn account_error(kind: &str) -> Value {
    json!({ "ok": false, "error": kind })
}

fn session_from_headers(headers: &reqwest::header::HeaderMap) -> Option<String> {
    headers
        .get_all(reqwest::header::SET_COOKIE)
        .iter()
        .filter_map(|value| value.to_str().ok())
        .find_map(|value| {
            value.split(';').find_map(|field| {
                let (name, value) = field.trim().split_once('=')?;
                (name.eq_ignore_ascii_case("session") && !value.is_empty())
                    .then(|| value.to_owned())
            })
        })
}

fn session_carries_login_error(session: &str) -> bool {
    use std::io::Read;
    use base64::Engine;
    use base64::engine::general_purpose::URL_SAFE;
    let compressed = session.starts_with('.');
    let payload = session.strip_prefix('.').unwrap_or(session);
    let Some(encoded) = payload.split('.').next() else {
        return false;
    };
    let mut padded = encoded.to_owned();
    while padded.len() % 4 != 0 {
        padded.push('=');
    }
    let decoded = URL_SAFE
        .decode(padded)
        .ok()
        .and_then(|bytes| {
            if compressed {
                let mut text = String::new();
                flate2::read::ZlibDecoder::new(bytes.as_slice())
                    .read_to_string(&mut text)
                    .ok()?;
                Some(text)
            } else {
                String::from_utf8(bytes).ok()
            }
        });
    decoded.is_some_and(|text| text.contains("is incorrect") || text.contains("_flashes"))
}

async fn validate_cookie(
    client: &reqwest::Client,
    base_url: &str,
    cookie: &str,
) -> Result<Value, Value> {
    let url = format!(
        "{}/api/v1/account/favorites?type=artist",
        base_url.trim_end_matches('/')
    );
    let response = client
        .get(url)
        .header(reqwest::header::USER_AGENT, ACCOUNT_UA)
        .header(reqwest::header::ACCEPT, "application/json")
        .header(
            reqwest::header::REFERER,
            format!("{}/", base_url.trim_end_matches('/')),
        )
        .header(reqwest::header::COOKIE, format!("session={cookie}"))
        .send()
        .await
        .map_err(|_| account_error("network"))?;
    match response.status().as_u16() {
        401 | 403 => return Err(account_error("sessionExpired")),
        200 => {}
        _ => return Err(account_error("server")),
    }
    let favorites = response
        .json::<Value>()
        .await
        .map_err(|_| account_error("server"))?;
    if !favorites.is_array() {
        return Err(account_error("server"));
    }
    Ok(favorites)
}

/// Performs Pawchive's password-login form exchange and validates the returned
/// session with the account favorites endpoint. Redirects are deliberately not
/// followed because the login response's Location distinguishes failed logins.
pub(crate) async fn login(
    base_url: &str,
    username: &str,
    password: &str,
    credentials: &ExternalSiteCredentials,
) -> Value {
    let username = username.trim();
    if username.is_empty() || password.is_empty() {
        return account_error("emptyInput");
    }
    let base = base_url.trim_end_matches('/');
    let client = match build_http_client_without_redirects(credentials, 20) {
        Ok(client) => client,
        Err(_) => return account_error("network"),
    };
    let response = match client
        .post(format!("{base}/account/login"))
        .header(reqwest::header::USER_AGENT, ACCOUNT_UA)
        .header(
            reqwest::header::ACCEPT,
            "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        )
        .form(&[
            ("username", username),
            ("password", password),
            ("location", "/artists"),
        ])
        .send()
        .await
    {
        Ok(response) => response,
        Err(_) => return account_error("network"),
    };
    let status = response.status().as_u16();
    if status == 401 || status == 403 {
        return account_error("invalidCredentials");
    }
    if status >= 400 {
        return account_error("server");
    }
    let location = response
        .headers()
        .get(reqwest::header::LOCATION)
        .and_then(|value| value.to_str().ok())
        .unwrap_or("")
        .to_ascii_lowercase();
    let Some(cookie) = session_from_headers(response.headers()) else {
        return account_error("invalidCredentials");
    };
    if location.contains("/login") || session_carries_login_error(&cookie) {
        return account_error("invalidCredentials");
    }
    let favorites = match validate_cookie(&client, base, &cookie).await {
        Ok(favorites) => favorites,
        Err(error) => return error,
    };
    json!({ "ok": true, "username": username, "cookie": cookie, "favorites": favorites })
}

/// Validates an existing pasted or stored Pawchive session without rewriting it.
pub(crate) async fn validate(
    base_url: &str,
    raw_cookie: &str,
    username: &str,
    credentials: &ExternalSiteCredentials,
) -> Value {
    let Some(cookie) = normalize_cookie(raw_cookie) else {
        return account_error("emptyInput");
    };
    let client = match build_http_client(credentials, 20) {
        Ok(client) => client,
        Err(_) => return account_error("network"),
    };
    match validate_cookie(&client, base_url.trim_end_matches('/'), &cookie).await {
        Ok(favorites) => json!({
            "ok": true,
            "username": if username.trim().is_empty() { "Pawchive" } else { username.trim() },
            "cookie": cookie,
            "favorites": favorites,
        }),
        Err(error) => error,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::{BufRead, BufReader, Write};

    fn reply(stream: &mut std::net::TcpStream, status: &str, headers: &[&str], body: &str) {
        write!(stream, "HTTP/1.1 {status}\r\n").unwrap();
        for header in headers {
            write!(stream, "{header}\r\n").unwrap();
        }
        write!(
            stream,
            "Content-Length: {}\r\nConnection: close\r\n\r\n{body}",
            body.len()
        )
        .unwrap();
    }

    fn accept_request(
        server: &std::net::TcpListener,
    ) -> (std::net::TcpStream, Vec<String>, String) {
        let (mut stream, _) = server.accept().unwrap();
        let mut reader = BufReader::new(stream.try_clone().unwrap());
        let mut headers = Vec::new();
        loop {
            let mut line = String::new();
            reader.read_line(&mut line).unwrap();
            if line == "\r\n" || line.is_empty() {
                break;
            }
            headers.push(line.trim_end().to_owned());
        }
        let length = headers
            .iter()
            .find_map(|line| {
                let (name, value) = line.split_once(':')?;
                name.eq_ignore_ascii_case("content-length")
                    .then(|| value.trim().parse::<usize>().ok())
                    .flatten()
            })
            .unwrap_or(0);
        let mut body = vec![0; length];
        std::io::Read::read_exact(&mut reader, &mut body).unwrap();
        (stream, headers, String::from_utf8(body).unwrap())
    }

    #[tokio::test]
    async fn password_login_posts_form_does_not_follow_redirect_and_validates_cookie() {
        let server = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
        let base = format!("http://{}", server.local_addr().unwrap());
        let worker = std::thread::spawn(move || {
            let (mut login, headers, body) = accept_request(&server);
            assert_eq!(headers[0], "POST /account/login HTTP/1.1");
            assert!(headers.iter().any(|h| {
                h.eq_ignore_ascii_case("content-type: application/x-www-form-urlencoded")
            }));
            assert!(body.contains("username=River"));
            assert!(body.contains("password=pw"));
            assert!(body.contains("location=%2Fartists"));
            reply(
                &mut login,
                "302 Found",
                &[
                    "Set-Cookie: session=valid-cookie; Path=/",
                    "Location: /artists",
                ],
                "",
            );

            let (mut favorites, headers, _) = accept_request(&server);
            assert_eq!(
                headers[0],
                "GET /api/v1/account/favorites?type=artist HTTP/1.1"
            );
            assert!(
                headers
                    .iter()
                    .any(|h| h.eq_ignore_ascii_case("cookie: session=valid-cookie"))
            );
            reply(
                &mut favorites,
                "200 OK",
                &["Content-Type: application/json"],
                r#"[{"id":"12","service":"fanbox","name":"River"}]"#,
            );
        });
        let result = login(&base, " River ", "pw", &ExternalSiteCredentials::default()).await;
        assert_eq!(result["ok"], true);
        assert_eq!(result["username"], "River");
        assert_eq!(result["cookie"], "valid-cookie");
        assert_eq!(result["favorites"][0]["id"], "12");
        worker.join().unwrap();
    }

    #[tokio::test]
    async fn cookie_validation_keeps_cookie_login_path_and_maps_expired_session() {
        let server = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
        let base = format!("http://{}", server.local_addr().unwrap());
        let worker = std::thread::spawn(move || {
            let (mut request, headers, _) = accept_request(&server);
            assert_eq!(
                headers[0],
                "GET /api/v1/account/favorites?type=artist HTTP/1.1"
            );
            assert!(
                headers
                    .iter()
                    .any(|h| h.eq_ignore_ascii_case("cookie: session=stored"))
            );
            reply(&mut request, "401 Unauthorized", &[], "{}");
        });
        let result = validate(
            &base,
            "session=stored; Path=/",
            "",
            &ExternalSiteCredentials::default(),
        )
        .await;
        assert_eq!(result["ok"], false);
        assert_eq!(result["error"], "sessionExpired");
        worker.join().unwrap();
    }
}
