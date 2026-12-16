use super::*;
use image::{ImageReader, Limits, codecs::jpeg::JpegEncoder};
use regex::Regex;
use serde::Serialize;
use std::collections::HashSet;
use url::Url;

const ORIGIN: &str = "https://iqdb.org/";
const SERVICES: &[u8] = &[1, 2, 3, 4, 5, 6, 11, 13];

fn failure(reason: &str) -> PtiloError {
    PtiloError::Internal {
        message: format!("IQDB: {reason}"),
    }
}

impl VendorPixivService {
    pub(super) async fn search_iqdb(&self, params: &Value) -> Result<Value, PtiloError> {
        let url = required_str(params, "imageUrl")?.trim();
        if !Url::parse(url).is_ok_and(|u| matches!(u.scheme(), "https" | "http") && u.has_host()) {
            return Err(PtiloError::InvalidArgument {
                message: "IQDB requires an image URL".into(),
            });
        }
        let cache_dir = params
            .get("cacheDir")
            .and_then(Value::as_str)
            .map(std::path::PathBuf::from)
            .unwrap_or_else(MediaPipeline::default_cache_dir);
        let cfg = self.local.load_effective_network_config();
        let (path, size, _) = self
            .media
            .fetch_to_cache(&self.transport, url, &cache_dir, &cfg, false)
            .await?;
        if size > 64 * 1024 * 1024 {
            return Err(failure("image too large"));
        }
        let jpeg = tokio::task::spawn_blocking(move || thumbnail(&path))
            .await
            .map_err(|_| failure("image worker stopped"))??;
        let credentials = self.external_site_credentials(params, "iqdb");
        let client = crate::external_sites::build_http_client(&credentials, 35)?;
        let result = query(&client, jpeg).await?;
        Ok(envelope(
            serde_json::to_value(result).map_err(|_| failure("invalid results"))?,
        ))
    }
}

fn thumbnail(path: &Path) -> Result<Vec<u8>, PtiloError> {
    let mut reader = ImageReader::open(path)
        .and_then(|r| r.with_guessed_format())
        .map_err(|_| failure("image unavailable"))?;
    let mut limits = Limits::default();
    limits.max_alloc = Some(192 * 1024 * 1024);
    limits.max_image_width = Some(16384);
    limits.max_image_height = Some(16384);
    reader.limits(limits);
    let image = reader
        .decode()
        .map_err(|_| failure("cannot decode image"))?;
    let mut out = Vec::new();
    JpegEncoder::new_with_quality(&mut out, 90)
        .encode_image(&image.thumbnail(768, 768).to_rgb8())
        .map_err(|_| failure("cannot encode image"))?;
    Ok(out)
}

// IQDB's public form accepts repeated service[] fields and a single file.
// Only the re-encoded pixels and a fixed filename leave the image pipeline.
async fn query(client: &reqwest::Client, jpeg: Vec<u8>) -> Result<Vec<Hit>, PtiloError> {
    let boundary = format!("ptilo-{:032x}", rand::random::<u128>());
    let mut body = Vec::new();
    for id in SERVICES {
        body.extend_from_slice(
            format!(
                "--{boundary}\r\nContent-Disposition: form-data; name=\"service[]\"\r\n\r\n{id}\r\n"
            )
            .as_bytes(),
        );
    }
    body.extend_from_slice(format!("--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"query.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n").as_bytes());
    body.extend(jpeg);
    body.extend_from_slice(format!("\r\n--{boundary}--\r\n").as_bytes());
    let mut response = client
        .post(ORIGIN)
        .header(
            reqwest::header::CONTENT_TYPE,
            format!("multipart/form-data; boundary={boundary}"),
        )
        .body(body)
        .send()
        .await
        .and_then(reqwest::Response::error_for_status)
        .map_err(|_| failure("query failed"))?;
    let mut html = Vec::new();
    while let Some(chunk) = response
        .chunk()
        .await
        .map_err(|_| failure("incomplete response"))?
    {
        if html.len() + chunk.len() > 2 * 1024 * 1024 {
            return Err(failure("response too large"));
        }
        html.extend_from_slice(&chunk);
    }
    parse(&String::from_utf8_lossy(&html))
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
struct Hit {
    provider_id: &'static str,
    original_id: String,
    original_url: String,
    thumbnail_url: String,
    similarity: f64,
    width: Option<u32>,
    height: Option<u32>,
    rating: String,
    tags: Vec<String>,
}

fn post(raw: &str) -> Option<(&'static str, String, String)> {
    let mut u = Url::parse(ORIGIN)
        .ok()?
        .join(&raw.replace("&amp;", "&"))
        .ok()?;
    if !matches!(u.scheme(), "http" | "https")
        || !u.username().is_empty()
        || u.password().is_some()
        || u.port().is_some()
    {
        return None;
    }
    u.set_scheme("https").ok()?;
    let path: Vec<_> = u.path().trim_matches('/').split('/').collect();
    let host = u.host_str()?.trim_start_matches("www.");
    let (site, id) = match (host, path.as_slice()) {
        ("danbooru.donmai.us", ["posts", id, ..] | ["post", "show", id, ..]) => {
            ("danbooru", id.to_string())
        }
        ("gelbooru.com", ["index.php"])
            if u.query_pairs().any(|(k, v)| k == "s" && v == "view") =>
        {
            (
                "gelbooru",
                u.query_pairs().find(|(k, _)| k == "id")?.1.into_owned(),
            )
        }
        ("konachan.com" | "konachan.net", ["post", "show", id, ..]) => ("konachan", id.to_string()),
        ("yande.re", ["post", "show", id, ..]) => ("yandere", id.to_string()),
        ("zerochan.net", [id]) => ("zerochan", id.to_string()),
        ("e-shuushuu.net", ["image", id, ..]) => ("eshuushuu", id.to_string()),
        ("anime-pictures.net", ["pictures", "view_post", id, ..] | ["posts", id, ..]) => {
            ("anime_pictures", id.split('-').next()?.to_owned())
        }
        (
            "chan.sankakucomplex.com" | "sankakucomplex.com",
            ["post", "show", id, ..] | ["posts", id, ..] | [_, "posts", id, ..],
        ) => ("sankaku", id.to_string()),
        _ => return None,
    };
    let valid = if site == "sankaku" {
        !id.is_empty() && id.len() <= 32 && id.bytes().all(|b| b.is_ascii_alphanumeric())
    } else {
        id.bytes().all(|b| b.is_ascii_digit()) && id.parse::<u64>().is_ok_and(|i| i > 0)
    };
    valid.then(|| (site, id, u.to_string()))
}

fn parse(html: &str) -> Result<Vec<Hit>, PtiloError> {
    let origin = Url::parse(ORIGIN).unwrap();
    let table = Regex::new(r"(?is)<table\b[^>]*>(.*?)</table>").unwrap();
    let score = Regex::new(r"(?i)([0-9]{1,3}(?:\.[0-9]+)?)\s*%\s*similarity").unwrap();
    let size = Regex::new(r"(?i)\b([0-9]+)\s*(?:×|x|&times;)\s*([0-9]+)\b").unwrap();
    let link = Regex::new(r#"(?i)<a\s[^>]*?\bhref\s*=\s*["']([^"']+)["']"#).unwrap();
    let image = Regex::new(r#"(?i)<img\s[^>]*?\bsrc\s*=\s*["']([^"']+)["']"#).unwrap();
    let meta = Regex::new(r#"(?i)\balt=["']Rating:\s*([a-z]+)[^"']*?Tags:\s*([^"']*)"#).unwrap();
    let mut hits = vec![];
    for section in table.captures_iter(html) {
        let text = &section[1];
        let Some(value) = score.captures(text) else {
            continue;
        };
        let Ok(similarity) = value[1].parse::<f64>() else {
            continue;
        };
        if similarity > 100.0 {
            continue;
        }
        let Some(thumb) = image
            .captures(text)
            .and_then(|c| origin.join(&c[1]).ok())
            .filter(|u| {
                u.origin() == origin.origin() && u.username().is_empty() && u.password().is_none()
            })
        else {
            continue;
        };
        let dimensions = size.captures(text);
        let info = meta.captures(text);
        for (provider_id, original_id, original_url) in
            link.captures_iter(text).filter_map(|c| post(&c[1]))
        {
            hits.push(Hit {
                provider_id,
                original_id,
                original_url,
                thumbnail_url: thumb.to_string(),
                similarity,
                width: dimensions.as_ref().and_then(|d| d[1].parse().ok()),
                height: dimensions.as_ref().and_then(|d| d[2].parse().ok()),
                rating: info
                    .as_ref()
                    .map(|i| i[1].to_lowercase())
                    .unwrap_or_default(),
                tags: info
                    .as_ref()
                    .map(|i| {
                        i[2].split_whitespace()
                            .take(128)
                            .map(str::to_owned)
                            .collect()
                    })
                    .unwrap_or_default(),
            });
        }
    }
    if hits.is_empty() && !html.contains("No relevant matches") {
        return Err(failure("unrecognized response"));
    }
    hits.sort_by(|a, b| b.similarity.total_cmp(&a.similarity));
    let mut seen = HashSet::new();
    hits.retain(|hit| seen.insert((hit.provider_id, hit.original_id.clone())));
    Ok(hits)
}

#[cfg(test)]
mod tests;
