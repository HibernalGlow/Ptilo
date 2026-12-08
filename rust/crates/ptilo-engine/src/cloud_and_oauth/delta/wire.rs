use std::io::{Read, Write};
use std::time::Duration;

use flate2::{Compression, read::GzDecoder, write::GzEncoder};
use reqwest::{Client, Method, Response, StatusCode, header};
use serde::{Deserialize, Serialize};
use url::Url;

use super::{Result, invalid, parts};
use crate::cloud_and_oauth::SyncSecrets;

const MANIFEST_LIMIT: usize = 8192;
const MAX_WIRE_CHUNK: usize = parts::PART_LIMIT + 128 * 1024;

#[derive(Serialize, Deserialize)]
pub(super) struct Manifest {
    pub version: u32,
    pub timestamp: i64,
    pub parts: Vec<Option<String>>,
}

impl Manifest {
    fn validate(&self) -> Result<()> {
        if self.version != 1
            || self.parts.len() != parts::SLOTS
            || self.parts[0].is_none()
            || self.parts.iter().flatten().any(|s| {
                s.len() != 64
                    || !s
                        .bytes()
                        .all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b))
            })
        {
            return Err(invalid("invalid WebDAV sync manifest"));
        }
        Ok(())
    }
}

pub(super) struct Dav<'a> {
    client: Client,
    target: Url,
    user: &'a str,
    password: &'a str,
}

fn network(e: reqwest::Error) -> ptilo_contracts::PtiloError {
    invalid(format!("WebDAV sync request failed: {}", e.without_url()))
}

impl<'a> Dav<'a> {
    pub fn new(base: &str, path: &str, user: &'a str, secrets: &'a SyncSecrets) -> Result<Self> {
        let target = Url::parse(&format!(
            "{}/{}",
            base.trim_end_matches('/'),
            path.trim_start_matches('/')
        ))
        .map_err(|_| invalid("invalid WebDAV sync URL"))?;
        let https = target.scheme() == "https";
        let test_loopback =
            cfg!(test) && target.scheme() == "http" && target.host_str() == Some("127.0.0.1");
        if (!https && !test_loopback)
            || target.host_str().is_none()
            || !target.username().is_empty()
            || target.password().is_some()
            || target.query().is_some()
            || target.fragment().is_some()
            || !target.path().ends_with(".delta")
        {
            return Err(invalid(
                "incremental WebDAV requires an HTTPS URL and a .delta file path",
            ));
        }
        let client = Client::builder()
            .redirect(reqwest::redirect::Policy::none())
            .connect_timeout(Duration::from_secs(15))
            .timeout(Duration::from_secs(90))
            .build()
            .map_err(network)?;
        Ok(Self {
            client,
            target,
            user,
            password: &secrets.webdav_password,
        })
    }

    pub fn scope(&self) -> String {
        parts::hash(format!("{}\n{}", self.target, self.user).as_bytes())
    }

    fn req(&self, method: Method, url: &Url) -> reqwest::RequestBuilder {
        self.client
            .request(method, url.clone())
            .basic_auth(self.user, Some(self.password))
    }

    pub async fn manifest(&self) -> Result<Option<(Manifest, Option<header::HeaderValue>)>> {
        let resp = self
            .req(Method::GET, &self.target)
            .send()
            .await
            .map_err(network)?;
        if resp.status() == StatusCode::NOT_FOUND {
            return Ok(None);
        }
        let etag = resp
            .headers()
            .get(header::ETAG)
            .filter(|v| {
                let s = v.as_bytes();
                s.len() >= 2 && s.first() == Some(&b'"') && s.last() == Some(&b'"')
            })
            .cloned();
        let data = receive(resp, MANIFEST_LIMIT).await?;
        let manifest: Manifest =
            serde_json::from_slice(&data).map_err(|_| invalid("invalid WebDAV sync manifest"))?;
        manifest.validate()?;
        Ok(Some((manifest, etag)))
    }

    pub async fn legacy(&self, now: i64) -> Result<Option<serde_json::Value>> {
        let mut url = self.target.clone();
        let path = url.path().strip_suffix(".delta").unwrap().to_owned();
        url.set_path(&path);
        let resp = self.req(Method::GET, &url).send().await.map_err(network)?;
        if resp.status() == StatusCode::NOT_FOUND {
            return Ok(None);
        }
        let data = receive(resp, 17 * 1024 * 1024).await?;
        let value = crate::ptilo_compat_sync::decode_maybe_gzip_json(&data)?;
        Ok(Some(crate::ptilo_compat_sync::normalize_remote_snapshot(
            &value, now,
        )))
    }

    fn chunk_url(&self, hash: &str) -> Url {
        let mut url = self.target.clone();
        url.set_path(&format!("{}.{}.gz", self.target.path(), hash));
        url
    }

    pub async fn get_chunk(&self, id: &str, limit: usize) -> Result<Vec<u8>> {
        let resp = self
            .req(Method::GET, &self.chunk_url(id))
            .send()
            .await
            .map_err(network)?;
        let compressed = receive(resp, MAX_WIRE_CHUNK).await?;
        let mut clear = Vec::new();
        let limit = limit.min(parts::PART_LIMIT);
        GzDecoder::new(compressed.as_slice())
            .take((limit + 1) as u64)
            .read_to_end(&mut clear)
            .map_err(|_| invalid("cannot decompress sync chunk"))?;
        if clear.len() > limit || parts::hash(&clear) != id {
            return Err(invalid("WebDAV sync chunk failed size or integrity check"));
        }
        Ok(clear)
    }

    pub async fn put_chunk(&self, part: &parts::Part) -> Result<bool> {
        let mut encoder = GzEncoder::new(Vec::new(), Compression::default());
        encoder
            .write_all(&part.clear)
            .map_err(|e| invalid(e.to_string()))?;
        let body = encoder.finish().map_err(|e| invalid(e.to_string()))?;
        let resp = self
            .req(Method::PUT, &self.chunk_url(&part.hash))
            .header(header::IF_NONE_MATCH, "*")
            .header(header::CONTENT_TYPE, "application/gzip")
            .body(body)
            .send()
            .await
            .map_err(network)?;
        if resp.status() == StatusCode::PRECONDITION_FAILED {
            // A retry or another client may have created it. Do not publish a
            // manifest that points at a corrupt object already at this URL.
            self.get_chunk(&part.hash, parts::PART_LIMIT).await?;
            return Ok(false);
        }
        status(&resp)?;
        Ok(true)
    }

    pub async fn put_manifest(
        &self,
        manifest: &Manifest,
        etag: Option<&header::HeaderValue>,
    ) -> Result<()> {
        manifest.validate()?;
        let raw = serde_json::to_vec(manifest).map_err(|e| invalid(e.to_string()))?;
        let req = self
            .req(Method::PUT, &self.target)
            .header(header::CONTENT_TYPE, "application/json");
        let req = match etag {
            Some(tag) => req.header(header::IF_MATCH, tag),
            None => req.header(header::IF_NONE_MATCH, "*"),
        };
        let resp = req.body(raw).send().await.map_err(network)?;
        if matches!(
            resp.status(),
            StatusCode::PRECONDITION_FAILED | StatusCode::CONFLICT
        ) {
            return Err(invalid("云端在同步期间有变更，未覆盖远端，请重试"));
        }
        status(&resp)
    }
}

fn status(resp: &Response) -> Result<()> {
    if resp.status().is_success() {
        Ok(())
    } else {
        Err(invalid(format!(
            "WebDAV sync returned HTTP {}",
            resp.status().as_u16()
        )))
    }
}

async fn receive(mut resp: Response, limit: usize) -> Result<Vec<u8>> {
    status(&resp)?;
    let mut bytes = Vec::new();
    while let Some(chunk) = resp.chunk().await.map_err(network)? {
        if chunk.len() > limit - bytes.len() {
            return Err(invalid("WebDAV response exceeds sync size limit"));
        }
        bytes.extend_from_slice(&chunk);
    }
    Ok(bytes)
}
