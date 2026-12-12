use std::path::{Path, PathBuf};

use serde_json::{Value, json};

use ptilo_contracts::PtiloError;
use reqwest::header::{COOKIE, HeaderMap, HeaderValue, RANGE, REFERER, USER_AGENT};
use tokio::io::AsyncWriteExt;

use super::{DEFAULT_UA, build_http_client};

/// Executes an actual HTTP Range-resumable download for a single persisted task.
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
    let existing = tokio::fs::metadata(&part)
        .await
        .map(|m| m.len())
        .unwrap_or(0);

    let client = build_http_client(proxy_url, 30)?;
    let mut headers = HeaderMap::new();
    let ua = user_agent
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(DEFAULT_UA);
    if let Ok(v) = HeaderValue::from_str(ua) {
        headers.insert(USER_AGENT, v);
    }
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
    }

    let mut resp = client
        .get(media_url)
        .headers(headers)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("download request failed: {e}"),
        })?;

    let status = resp.status().as_u16();
    if status == 416 && existing > 0 {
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
    if !(200..=299).contains(&status) {
        return Err(PtiloError::Internal {
            message: format!("下载失败（HTTP {status}）"),
        });
    }

    let is_partial = status == 206 && existing > 0;
    let content_len = resp.content_length().unwrap_or(0);
    let start_offset = if is_partial { existing } else { 0 };
    let total = if content_len > 0 {
        start_offset + content_len
    } else {
        0
    };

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
    while let Some(chunk) = resp.chunk().await.map_err(|e| PtiloError::Internal {
        message: format!("download stream failed: {e}"),
    })? {
        file.write_all(&chunk).await.map_err(io_err)?;
        downloaded += chunk.len() as u64;
    }
    file.flush().await.map_err(io_err)?;
    drop(file);

    if dest.exists() {
        let _ = tokio::fs::remove_file(&dest).await;
    }
    tokio::fs::rename(&part, &dest).await.map_err(io_err)?;
    let final_size = tokio::fs::metadata(&dest)
        .await
        .map(|m| m.len())
        .unwrap_or(downloaded);
    Ok((final_size, total.max(final_size), is_partial))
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
