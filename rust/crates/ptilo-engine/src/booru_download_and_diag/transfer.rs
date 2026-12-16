use std::path::{Path, PathBuf};
use std::time::Duration;

use serde_json::{Value, json};

use ptilo_contracts::PtiloError;
use reqwest::header::{
    ACCEPT, ACCEPT_ENCODING, CONTENT_LENGTH, CONTENT_RANGE, CONTENT_TYPE, COOKIE, ETAG,
    HeaderMap, HeaderValue, IF_RANGE, LAST_MODIFIED, RANGE, REFERER, RETRY_AFTER, USER_AGENT,
};
use tokio::io::AsyncWriteExt;

use super::DEFAULT_UA;

const MAX_DOWNLOAD_ATTEMPTS: usize = 3;
const CONNECT_TIMEOUT_SECS: u64 = 30;
const READ_TIMEOUT_SECS: u64 = 120;

/// Builds a streaming media HTTP client with connect + per-chunk read timeouts
/// (never a total request timeout, which kills large original PNGs/videos mid-stream).
fn build_download_client(
    proxy_url: Option<&str>,
    force_http1: bool,
) -> Result<reqwest::Client, PtiloError> {
    let mut builder = reqwest::Client::builder()
        .connect_timeout(Duration::from_secs(CONNECT_TIMEOUT_SECS))
        .read_timeout(Duration::from_secs(READ_TIMEOUT_SECS));
    if force_http1 {
        builder = builder.http1_only();
    }
    if let Some(p) = proxy_url.filter(|s| !s.trim().is_empty()) {
        let proxy = reqwest::Proxy::all(p).map_err(|e| PtiloError::InvalidArgument {
            message: format!("invalid proxy url: {e}"),
        })?;
        builder = builder.proxy(proxy);
    }
    builder.build().map_err(|e| PtiloError::Internal {
        message: format!("failed to build download http client: {e}"),
    })
}

/// Executes a resilient, HTTP Range-resumable download for a single persisted task.
///
/// Aligned with BooruFlow / Boorusama download hardening:
/// - Uses connect + per-chunk read timeout (no total timeout killing large originals).
/// - Sends `Accept: */*` and `Accept-Encoding: identity` to avoid proxy/CDN compression
///   and Range offset corruption.
/// - Automatically retries transient network / HTTP 5xx / mid-stream decode failures
///   (such as HTTP/2 `RST_STREAM` / `error decoding response body`), falling back to
///   HTTP/1.1 and resuming from the flushed `.part` file with `If-Range` / `Content-Range`
///   validation.
/// - Rejects `text/html` challenge/error pages instead of saving them as media files.
pub async fn execute_range_download(
    media_url: &str,
    dest_file_path: &str,
    referer: Option<&str>,
    cookie: Option<&str>,
    user_agent: Option<&str>,
    proxy_url: Option<&str>,
) -> Result<(u64, u64, bool), PtiloError> {
    let dest = PathBuf::from(dest_file_path);
    if let Some(parent) = dest.parent() {
        tokio::fs::create_dir_all(parent).await.map_err(io_err)?;
    }
    let part = part_file_for(dest_file_path);
    let initial_existing = tokio::fs::metadata(&part)
        .await
        .map(|m| m.len())
        .unwrap_or(0);

    let mut force_http1 = false;
    let mut validator: Option<String> = None;
    let mut resumed_any = false;
    let mut last_err: Option<PtiloError> = None;

    for attempt in 1..=MAX_DOWNLOAD_ATTEMPTS {
        let existing = tokio::fs::metadata(&part)
            .await
            .map(|m| m.len())
            .unwrap_or(0);
        let client = build_download_client(proxy_url, force_http1)?;
        let mut headers = HeaderMap::new();
        let ua = user_agent
            .filter(|s| !s.trim().is_empty())
            .unwrap_or(DEFAULT_UA);
        if let Ok(v) = HeaderValue::from_str(ua) {
            headers.insert(USER_AGENT, v);
        }
        headers.insert(ACCEPT, HeaderValue::from_static("*/*"));
        headers.insert(ACCEPT_ENCODING, HeaderValue::from_static("identity"));
        if let Some(r) = referer.filter(|s| !s.trim().is_empty())
            && let Ok(v) = HeaderValue::from_str(r)
        {
            headers.insert(REFERER, v);
        }
        if let Some(c) = cookie.filter(|s| !s.trim().is_empty())
            && let Ok(v) = HeaderValue::from_str(c)
        {
            headers.insert(COOKIE, v);
        }
        if existing > 0
            && let Ok(v) = HeaderValue::from_str(&format!("bytes={existing}-"))
        {
            headers.insert(RANGE, v);
            if let Some(ref val) = validator
                && let Ok(hv) = HeaderValue::from_str(val)
            {
                headers.insert(IF_RANGE, hv);
            }
        }

        let mut resp = match client.get(media_url).headers(headers).send().await {
            Ok(r) => r,
            Err(e) => {
                let err = PtiloError::Internal {
                    message: format!("download request failed: {e}"),
                };
                if attempt < MAX_DOWNLOAD_ATTEMPTS {
                    force_http1 = true;
                    last_err = Some(err);
                    tokio::time::sleep(retry_backoff(attempt, None)).await;
                    continue;
                }
                return Err(err);
            }
        };

        let status = resp.status().as_u16();
        if status == 416 && existing > 0 {
            if let Some(total) = parse_unsatisfiable_total(resp.headers())
                && total > 0
                && existing == total
            {
                if dest.exists() {
                    let _ = tokio::fs::remove_file(&dest).await;
                }
                tokio::fs::rename(&part, &dest).await.map_err(io_err)?;
                let len = tokio::fs::metadata(&dest)
                    .await
                    .map(|m| m.len())
                    .unwrap_or(existing);
                return Ok((len, len, true));
            }
            // Stale or mismatched .part file: discard and restart cleanly from byte 0.
            let _ = tokio::fs::remove_file(&part).await;
            validator = None;
            if attempt < MAX_DOWNLOAD_ATTEMPTS {
                continue;
            }
            return Err(PtiloError::Internal {
                message: "下载失败（HTTP 416：断点文件范围不匹配）".into(),
            });
        }

        if matches!(status, 408 | 429 | 500 | 502 | 503 | 504) && attempt < MAX_DOWNLOAD_ATTEMPTS {
            let retry_after = parse_retry_after_secs(resp.headers());
            last_err = Some(PtiloError::Internal {
                message: format!("下载失败（HTTP {status}）"),
            });
            tokio::time::sleep(retry_backoff(attempt, retry_after)).await;
            continue;
        }

        if !(200..=299).contains(&status) {
            return Err(PtiloError::Internal {
                message: format!("下载失败（HTTP {status}）"),
            });
        }

        if is_unexpected_html_response(resp.headers(), &dest) {
            return Err(PtiloError::Internal {
                message: "下载失败：上游返回了网页或过盾页面（text/html），请检查站点登录态或重新过盾".into(),
            });
        }

        let resp_validator = extract_validator(resp.headers());
        let valid_partial = status == 206
            && existing > 0
            && is_valid_partial_range(resp.headers(), existing)
            && (validator.is_none() || resp_validator == validator);
        if status == 206 && !valid_partial {
            // Server returned a mismatched 206 range; discard .part and restart cleanly.
            let _ = tokio::fs::remove_file(&part).await;
            validator = None;
            if attempt < MAX_DOWNLOAD_ATTEMPTS {
                continue;
            }
            return Err(PtiloError::Internal {
                message: "下载失败：断点续传区间校验不匹配".into(),
            });
        }

        if let Some(v) = resp_validator {
            validator = Some(v);
        }

        let is_partial = valid_partial;
        if is_partial && initial_existing > 0 {
            resumed_any = true;
        }
        let content_len = resp
            .headers()
            .get(CONTENT_LENGTH)
            .and_then(|v| v.to_str().ok())
            .and_then(|v| v.parse::<u64>().ok())
            .or_else(|| resp.content_length());
        let start_offset = if is_partial { existing } else { 0 };
        let expected_total = content_len.and_then(|n| n.checked_add(start_offset));

        let mut file = if is_partial {
            tokio::fs::OpenOptions::new()
                .create(true)
                .append(true)
                .open(&part)
                .await
                .map_err(io_err)?
        } else {
            tokio::fs::File::create(&part).await.map_err(io_err)?
        };

        let mut downloaded = start_offset;
        let mut stream_err: Option<String> = None;
        loop {
            match resp.chunk().await {
                Ok(Some(chunk)) => {
                    file.write_all(&chunk).await.map_err(io_err)?;
                    downloaded += chunk.len() as u64;
                }
                Ok(None) => break,
                Err(e) => {
                    stream_err = Some(e.to_string());
                    break;
                }
            }
        }
        file.flush().await.map_err(io_err)?;
        drop(file);

        if let Some(msg) = stream_err {
            let err = PtiloError::Internal {
                message: format!("download stream failed: {msg}"),
            };
            if attempt < MAX_DOWNLOAD_ATTEMPTS {
                // Switch to HTTP/1.1 on retry to bypass HTTP/2 RST_STREAM / proxy framing bugs.
                force_http1 = true;
                last_err = Some(err);
                tokio::time::sleep(retry_backoff(attempt, None)).await;
                continue;
            }
            return Err(err);
        }

        if let Some(expected) = expected_total
            && downloaded < expected
        {
            let err = PtiloError::Internal {
                message: format!(
                    "download stream truncated: received {downloaded} of {expected} bytes"
                ),
            };
            if attempt < MAX_DOWNLOAD_ATTEMPTS {
                force_http1 = true;
                last_err = Some(err);
                tokio::time::sleep(retry_backoff(attempt, None)).await;
                continue;
            }
            return Err(err);
        }

        if downloaded == 0 {
            let _ = tokio::fs::remove_file(&part).await;
            return Err(PtiloError::Internal {
                message: "下载失败：上游返回了空文件（0 字节）".into(),
            });
        }

        if dest.exists() {
            let _ = tokio::fs::remove_file(&dest).await;
        }
        tokio::fs::rename(&part, &dest).await.map_err(io_err)?;
        let final_size = tokio::fs::metadata(&dest)
            .await
            .map(|m| m.len())
            .unwrap_or(downloaded);
        return Ok((
            final_size,
            expected_total.unwrap_or(final_size).max(final_size),
            resumed_any,
        ));
    }

    Err(last_err.unwrap_or_else(|| PtiloError::Internal {
        message: "download failed after retries".into(),
    }))
}

fn extract_validator(headers: &HeaderMap) -> Option<String> {
    headers
        .get(ETAG)
        .and_then(|v| v.to_str().ok())
        .filter(|v| !v.starts_with("W/"))
        .or_else(|| headers.get(LAST_MODIFIED).and_then(|v| v.to_str().ok()))
        .map(str::to_owned)
}

fn is_valid_partial_range(headers: &HeaderMap, expected_start: u64) -> bool {
    let Some(range) = headers
        .get(CONTENT_RANGE)
        .and_then(|v| v.to_str().ok())
        .and_then(|v| v.strip_prefix("bytes "))
    else {
        return false;
    };
    let Some((span, total_str)) = range.split_once('/') else {
        return false;
    };
    let Some((start_str, end_str)) = span.split_once('-') else {
        return false;
    };
    let (Ok(start), Ok(end)) = (start_str.parse::<u64>(), end_str.parse::<u64>()) else {
        return false;
    };
    if start != expected_start || end < start {
        return false;
    }
    if total_str != "*" {
        let Ok(total) = total_str.parse::<u64>() else {
            return false;
        };
        if end >= total {
            return false;
        }
    }
    true
}

fn parse_unsatisfiable_total(headers: &HeaderMap) -> Option<u64> {
    headers
        .get(CONTENT_RANGE)
        .and_then(|v| v.to_str().ok())
        .and_then(|v| v.strip_prefix("bytes */"))
        .and_then(|v| v.trim().parse::<u64>().ok())
}

fn is_unexpected_html_response(headers: &HeaderMap, dest: &Path) -> bool {
    let ext = dest
        .extension()
        .and_then(|s| s.to_str())
        .unwrap_or("")
        .to_ascii_lowercase();
    if matches!(ext.as_str(), "html" | "htm") {
        return false;
    }
    headers
        .get(CONTENT_TYPE)
        .and_then(|v| v.to_str().ok())
        .is_some_and(|ct| ct.to_ascii_lowercase().contains("text/html"))
}

fn parse_retry_after_secs(headers: &HeaderMap) -> Option<u64> {
    headers
        .get(RETRY_AFTER)
        .and_then(|v| v.to_str().ok())
        .and_then(|v| v.trim().parse::<u64>().ok())
        .map(|s| s.min(10))
}

fn retry_backoff(attempt: usize, retry_after_secs: Option<u64>) -> Duration {
    if let Some(secs) = retry_after_secs {
        return Duration::from_secs(secs);
    }
    Duration::from_millis(300 * (1_u64 << attempt.saturating_sub(1)))
}

fn io_err(err: std::io::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

pub fn part_file_for(dest_path: &str) -> PathBuf {
    let dest = Path::new(dest_path);
    let fname = dest
        .file_name()
        .and_then(|s| s.to_str())
        .unwrap_or("download.bin");
    dest.with_file_name(format!("{fname}.part"))
}

pub fn plan_http_range_resume(dest_file_path: &str) -> Value {
    let part = part_file_for(dest_file_path);
    let existing = std::fs::metadata(&part).map(|m| m.len()).unwrap_or(0);
    let range_header = if existing > 0 {
        Some(format!("bytes={existing}-"))
    } else {
        None
    };
    json!({
        "destFilePath": dest_file_path,
        "partFilePath": part.to_string_lossy(),
        "existingBytes": existing,
        "isResume": existing > 0,
        "rangeHeader": range_header,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use tokio::io::{AsyncReadExt, AsyncWriteExt};

    #[tokio::test]
    async fn retries_and_resumes_after_mid_stream_truncation() {
        let listener = tokio::net::TcpListener::bind(("127.0.0.1", 0))
            .await
            .unwrap();
        let addr = listener.local_addr().unwrap();
        let payload: Vec<u8> = (0..16_384).map(|i| (i % 251) as u8).collect();
        let server_payload = payload.clone();

        let server = tokio::spawn(async move {
            for attempt in 0..2 {
                let (mut socket, _) = listener.accept().await.unwrap();
                let mut req = Vec::new();
                let mut buf = [0u8; 1];
                while !req.ends_with(b"\r\n\r\n") {
                    if socket.read(&mut buf).await.unwrap() == 0 {
                        break;
                    }
                    req.push(buf[0]);
                }
                let req_text = String::from_utf8_lossy(&req).to_ascii_lowercase();
                assert!(req_text.contains("accept-encoding: identity"));
                if attempt == 0 {
                    let header = format!(
                        "HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nETag: \"v1\"\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                        server_payload.len()
                    );
                    socket.write_all(header.as_bytes()).await.unwrap();
                    // Abruptly cut off halfway to trigger reqwest body decode / truncation error.
                    socket.write_all(&server_payload[..8192]).await.unwrap();
                    drop(socket);
                } else {
                    assert!(req_text.contains("range: bytes=8192-"));
                    assert!(req_text.contains("if-range: \"v1\""));
                    let rest = &server_payload[8192..];
                    let header = format!(
                        "HTTP/1.1 206 Partial Content\r\nContent-Type: image/png\r\nETag: \"v1\"\r\nContent-Range: bytes 8192-{}/{}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                        server_payload.len() - 1,
                        server_payload.len(),
                        rest.len()
                    );
                    socket.write_all(header.as_bytes()).await.unwrap();
                    socket.write_all(rest).await.unwrap();
                }
            }
        });

        let dir = tempfile::tempdir().unwrap();
        let dest = dir.path().join("6426063.png");
        let (size, total, _) = execute_range_download(
            &format!("http://{addr}/6426063.png"),
            dest.to_str().unwrap(),
            Some("https://booru.example.test/"),
            None,
            None,
            None,
        )
        .await
        .unwrap();

        server.await.unwrap();
        assert_eq!(size, payload.len() as u64);
        assert_eq!(total, payload.len() as u64);
        assert_eq!(std::fs::read(&dest).unwrap(), payload);
    }

    #[tokio::test]
    async fn rejects_html_challenge_page_instead_of_saving_corrupt_image() {
        let listener = tokio::net::TcpListener::bind(("127.0.0.1", 0))
            .await
            .unwrap();
        let addr = listener.local_addr().unwrap();
        let server = tokio::spawn(async move {
            let (mut socket, _) = listener.accept().await.unwrap();
            let mut req = Vec::new();
            let mut buf = [0u8; 1];
            while !req.ends_with(b"\r\n\r\n") {
                if socket.read(&mut buf).await.unwrap() == 0 {
                    break;
                }
                req.push(buf[0]);
            }
            let body = b"<html><body>Just a moment...</body></html>";
            let header = format!(
                "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                body.len()
            );
            socket.write_all(header.as_bytes()).await.unwrap();
            socket.write_all(body).await.unwrap();
        });

        let dir = tempfile::tempdir().unwrap();
        let dest = dir.path().join("challenge.jpg");
        let err = execute_range_download(
            &format!("http://{addr}/challenge.jpg"),
            dest.to_str().unwrap(),
            None,
            None,
            None,
            None,
        )
        .await
        .unwrap_err();

        server.await.unwrap();
        assert!(err.to_string().contains("text/html"));
        assert!(!dest.exists());
    }
}
