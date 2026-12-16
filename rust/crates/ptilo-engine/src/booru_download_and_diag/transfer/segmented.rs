use std::path::Path;
use std::sync::Arc;
use std::time::Duration;

use futures_util::stream::{self, StreamExt, TryStreamExt};
use ptilo_contracts::PtiloError;
use reqwest::header::{CONTENT_LENGTH, CONTENT_RANGE, HeaderMap, IF_RANGE, RANGE};
use reqwest::{Client, Response};
use tokio::io::{AsyncSeekExt, AsyncWriteExt};

use super::host_limiter::HostLimiter;
use super::{extract_validator, io_err, is_unexpected_html_response, parse_retry_after_secs};

const MAX_PARALLEL_RANGES: usize = 4;
const MAX_SEGMENT_ATTEMPTS: usize = 3;

pub(super) async fn download_segmented(
    mut initial_response: Response,
    client: Client,
    media_url: String,
    part_path: String,
    total_bytes: u64,
    validator: String,
    base_headers: HeaderMap,
    limiter: Arc<HostLimiter>,
    initial_permit: super::host_limiter::HostPermit,
) -> Result<u64, PtiloError> {
    let first_chunk = initial_response
        .chunk()
        .await
        .map_err(|error| PtiloError::Internal {
            message: format!("failed to read initial media chunk: {error}"),
        })?
        .ok_or_else(|| PtiloError::Internal {
            message: "下载失败：上游返回了空文件（0 字节）".into(),
        })?;
    let first_len = first_chunk.len() as u64;
    if first_len > total_bytes {
        return Err(PtiloError::Internal {
            message: "下载失败：首块长度超过 Content-Length".into(),
        });
    }

    let mut first_file = tokio::fs::OpenOptions::new()
        .create(true)
        .write(true)
        .truncate(true)
        .open(&part_path)
        .await
        .map_err(io_err)?;
    first_file.write_all(&first_chunk).await.map_err(io_err)?;
    first_file.set_len(total_bytes).await.map_err(io_err)?;
    first_file.flush().await.map_err(io_err)?;
    drop(first_file);
    drop(initial_permit);

    if first_len == total_bytes {
        return Ok(total_bytes);
    }

    let ranges = split_remaining_ranges(first_len, total_bytes);
    let part_path = Arc::<str>::from(part_path);
    stream::iter(ranges)
        .map(|(start, end)| {
            let client = client.clone();
            let media_url = media_url.clone();
            let part_path = part_path.clone();
            let validator = validator.clone();
            let headers = base_headers.clone();
            let limiter = limiter.clone();
            async move {
                fetch_segment_with_retries(
                    client,
                    media_url,
                    part_path,
                    start,
                    end,
                    total_bytes,
                    validator,
                    headers,
                    limiter,
                )
                .await
            }
        })
        .buffer_unordered(MAX_PARALLEL_RANGES)
        .try_collect::<Vec<_>>()
        .await?;

    let size = tokio::fs::metadata(&*part_path)
        .await
        .map_err(io_err)?
        .len();
    if size != total_bytes {
        return Err(PtiloError::Internal {
            message: format!("download segments produced {size} of {total_bytes} bytes"),
        });
    }
    Ok(size)
}

fn split_remaining_ranges(first_byte: u64, total_bytes: u64) -> Vec<(u64, u64)> {
    let remaining = total_bytes.saturating_sub(first_byte);
    let count = MAX_PARALLEL_RANGES
        .min(remaining.min(MAX_PARALLEL_RANGES as u64) as usize)
        .max(1);
    let width = remaining.div_ceil(count as u64);
    let mut ranges = Vec::with_capacity(count);
    let mut start = first_byte;
    while start < total_bytes {
        let end = start.saturating_add(width).min(total_bytes) - 1;
        ranges.push((start, end));
        start = end + 1;
    }
    ranges
}

#[allow(clippy::too_many_arguments)]
async fn fetch_segment_with_retries(
    client: Client,
    media_url: String,
    part_path: Arc<str>,
    start: u64,
    end: u64,
    total_bytes: u64,
    validator: String,
    base_headers: HeaderMap,
    limiter: Arc<HostLimiter>,
) -> Result<u64, PtiloError> {
    let mut last_error = None;
    for attempt in 1..=MAX_SEGMENT_ATTEMPTS {
        let permit = limiter.acquire().await;
        let mut headers = base_headers.clone();
        headers.insert(
            RANGE,
            format!("bytes={start}-{end}")
                .parse()
                .map_err(|error| PtiloError::Internal {
                    message: format!("invalid media range header: {error}"),
                })?,
        );
        headers.insert(
            IF_RANGE,
            validator.parse().map_err(|error| PtiloError::Internal {
                message: format!("invalid media validator: {error}"),
            })?,
        );
        let response = client.get(&media_url).headers(headers).send().await;
        let response = match response {
            Ok(response) => response,
            Err(error) => {
                drop(permit);
                last_error = Some(PtiloError::Internal {
                    message: format!("range request failed: {error}"),
                });
                if attempt < MAX_SEGMENT_ATTEMPTS {
                    tokio::time::sleep(Duration::from_millis(300 * (1_u64 << (attempt - 1)))).await;
                    continue;
                }
                break;
            }
        };
        let status = response.status().as_u16();
        if matches!(status, 408 | 429 | 500 | 502 | 503 | 504) {
            let retry_after = parse_retry_after_secs(response.headers());
            if status == 429 {
                limiter
                    .rate_limited(Duration::from_secs(retry_after.unwrap_or(1)))
                    .await;
            }
            drop(permit);
            last_error = Some(PtiloError::Internal {
                message: format!("range download failed (HTTP {status})"),
            });
            if attempt < MAX_SEGMENT_ATTEMPTS {
                tokio::time::sleep(Duration::from_secs(retry_after.unwrap_or(0))).await;
                continue;
            }
            break;
        }
        if status != 206 {
            drop(permit);
            last_error = Some(PtiloError::Internal {
                message: format!("range download expected HTTP 206, got {status}"),
            });
            if attempt < MAX_SEGMENT_ATTEMPTS {
                tokio::time::sleep(Duration::from_millis(300 * (1_u64 << (attempt - 1)))).await;
                continue;
            }
            break;
        }
        if is_unexpected_html_response(response.headers(), Path::new(&*part_path)) {
            drop(permit);
            return Err(PtiloError::Internal {
                message:
                    "下载失败：上游返回了网页或过盾页面（text/html），请检查站点登录态或重新过盾"
                        .into(),
            });
        }
        if !is_exact_range(response.headers(), start, end, total_bytes)
            || extract_validator(response.headers()).as_deref() != Some(validator.as_str())
        {
            drop(permit);
            last_error = Some(PtiloError::Internal {
                message: "range response did not match requested bytes or entity validator".into(),
            });
            if attempt < MAX_SEGMENT_ATTEMPTS {
                tokio::time::sleep(Duration::from_millis(300 * (1_u64 << (attempt - 1)))).await;
                continue;
            }
            break;
        }
        let expected = end - start + 1;
        if response
            .headers()
            .get(CONTENT_LENGTH)
            .and_then(|value| value.to_str().ok())
            .and_then(|value| value.parse::<u64>().ok())
            .is_some_and(|length| length != expected)
        {
            drop(permit);
            last_error = Some(PtiloError::Internal {
                message: "range response Content-Length did not match requested bytes".into(),
            });
            if attempt < MAX_SEGMENT_ATTEMPTS {
                tokio::time::sleep(Duration::from_millis(300 * (1_u64 << (attempt - 1)))).await;
                continue;
            }
            break;
        }

        let mut file = tokio::fs::OpenOptions::new()
            .write(true)
            .open(&*part_path)
            .await
            .map_err(io_err)?;
        file.seek(std::io::SeekFrom::Start(start))
            .await
            .map_err(io_err)?;
        let mut response = response;
        let mut received = 0_u64;
        let mut stream_error = None;
        loop {
            match response.chunk().await {
                Ok(Some(chunk)) => {
                    received += chunk.len() as u64;
                    if received > expected {
                        stream_error = Some("range response exceeded requested length".to_string());
                        break;
                    }
                    file.write_all(&chunk).await.map_err(io_err)?;
                }
                Ok(None) => break,
                Err(error) => {
                    stream_error = Some(error.to_string());
                    break;
                }
            }
        }
        file.flush().await.map_err(io_err)?;
        drop(file);
        drop(permit);
        if stream_error.is_none() && received == expected {
            limiter.succeeded().await;
            return Ok(received);
        }
        last_error = Some(PtiloError::Internal {
            message: format!(
                "range stream ended after {received} of {expected} bytes{}",
                stream_error
                    .map(|message| format!(": {message}"))
                    .unwrap_or_default()
            ),
        });
        if attempt < MAX_SEGMENT_ATTEMPTS {
            tokio::time::sleep(Duration::from_millis(300 * (1_u64 << (attempt - 1)))).await;
        }
    }
    Err(last_error.unwrap_or_else(|| PtiloError::Internal {
        message: "range segment failed after retries".into(),
    }))
}

fn is_exact_range(headers: &HeaderMap, expected_start: u64, expected_end: u64, total: u64) -> bool {
    let Some(value) = headers
        .get(CONTENT_RANGE)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.strip_prefix("bytes "))
    else {
        return false;
    };
    let Some((span, raw_total)) = value.split_once('/') else {
        return false;
    };
    let Some((raw_start, raw_end)) = span.split_once('-') else {
        return false;
    };
    raw_start.parse::<u64>().ok() == Some(expected_start)
        && raw_end.parse::<u64>().ok() == Some(expected_end)
        && raw_total.parse::<u64>().ok() == Some(total)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ranges_cover_remaining_bytes_without_gaps_or_overlap() {
        let ranges = split_remaining_ranges(3, 12);
        assert_eq!(ranges, vec![(3, 5), (6, 8), (9, 11)]);
    }

    #[test]
    fn exact_range_validation_rejects_wrong_total_or_offset() {
        let mut headers = HeaderMap::new();
        headers.insert(CONTENT_RANGE, "bytes 10-19/100".parse().unwrap());
        assert!(is_exact_range(&headers, 10, 19, 100));
        assert!(!is_exact_range(&headers, 10, 20, 100));
        assert!(!is_exact_range(&headers, 10, 19, 101));
    }
}
