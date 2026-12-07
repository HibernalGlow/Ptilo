use base64::{Engine, engine::general_purpose::URL_SAFE_NO_PAD};
use reqwest::{Client, Method, StatusCode, Url, header};
use ring::aead::{AES_256_GCM, Aad, LessSafeKey, Nonce, UnboundKey};
use ring::rand::{SecureRandom, SystemRandom};
use sha2::{Digest, Sha256};

use super::*;
use crate::local_extended::{load_sync_config, load_sync_secrets};
use crate::ptilo_compat_sync::{decode_maybe_gzip_json, encode_gzip_json, is_gzip};
use crate::service::{VendorPixivService, current_unix_ms, envelope};

const MAX_BYTES: usize = 4 * 1024 * 1024;
const RESOURCE: &str = "recommendations";

struct Codec(LessSafeKey);
impl Codec {
    fn new(key: &str) -> Result<Self, PtiloError> {
        let encoded = key
            .trim()
            .strip_prefix("pt1_")
            .ok_or_else(|| invalid("invalid reading sync key"))?;
        let bytes = URL_SAFE_NO_PAD
            .decode(encoded)
            .map_err(|_| invalid("invalid reading sync key"))?;
        if URL_SAFE_NO_PAD.encode(&bytes) != encoded {
            return Err(invalid("invalid reading sync key"));
        }
        Ok(Self(LessSafeKey::new(
            UnboundKey::new(&AES_256_GCM, &bytes)
                .map_err(|_| invalid("invalid reading sync key"))?,
        )))
    }

    fn encode(&self, account: i64, value: &Value) -> Result<Vec<u8>, PtiloError> {
        let mut data = encode_gzip_json(value)?;
        let mut nonce = [0; 12];
        SystemRandom::new()
            .fill(&mut nonce)
            .map_err(|_| invalid("cannot generate reading sync nonce"))?;
        let aad = format!("ptilo-reading/1/{account}/{RESOURCE}");
        self.0
            .seal_in_place_append_tag(
                Nonce::assume_unique_for_key(nonce),
                Aad::from(aad),
                &mut data,
            )
            .map_err(|_| invalid("cannot encrypt recommendation archive"))?;
        let result = [&[1][..], &nonce, &data].concat();
        if result.len() > MAX_BYTES {
            return Err(invalid("recommendation archive exceeds sync limit"));
        }
        Ok(result)
    }

    fn decode(&self, account: i64, mut bytes: Vec<u8>) -> Result<Value, PtiloError> {
        if !(29..=MAX_BYTES).contains(&bytes.len()) || bytes[0] != 1 {
            return Err(invalid("unsupported recommendation sync envelope"));
        }
        let nonce = Nonce::try_assume_unique_for_key(&bytes[1..13])
            .map_err(|_| invalid("invalid reading sync nonce"))?;
        let aad = format!("ptilo-reading/1/{account}/{RESOURCE}");
        let clear = self
            .0
            .open_in_place(nonce, Aad::from(aad), &mut bytes[13..])
            .map_err(|_| {
                invalid("cannot decrypt recommendation archive; remote was not overwritten")
            })?;
        if !is_gzip(clear) {
            return Err(invalid("invalid recommendation archive compression"));
        }
        decode_maybe_gzip_json(clear)
    }
}

struct WebDav {
    http: Client,
    base: Url,
    directories: Vec<String>,
    username: String,
    password: String,
}

impl WebDav {
    fn new(config: &Value, password: String) -> Result<Self, PtiloError> {
        let base = Url::parse(required_str(config, "webDavUrl")?.trim())
            .map_err(|_| invalid("invalid WebDAV URL"))?;
        if base.scheme() != "https"
            || !base.username().is_empty()
            || base.password().is_some()
            || base.query().is_some()
            || base.fragment().is_some()
        {
            return Err(invalid(
                "reading sync requires an HTTPS WebDAV URL without embedded credentials",
            ));
        }
        let mut directories: Vec<_> = config["webDavRemotePath"]
            .as_str()
            .unwrap_or("/Ptilo/ptilo-sync.json")
            .split('/')
            .filter(|segment| !segment.trim().is_empty())
            .map(str::to_owned)
            .collect();
        directories.pop();
        directories.push("ptilo-reading-v1".into());
        if directories
            .iter()
            .any(|segment| matches!(segment.as_str(), "." | ".."))
        {
            return Err(invalid("invalid WebDAV remote path"));
        }
        let http = Client::builder()
            .redirect(reqwest::redirect::Policy::none())
            .timeout(std::time::Duration::from_secs(25))
            .build()
            .map_err(network_error)?;
        Ok(Self {
            http,
            base,
            directories,
            username: config["webDavUsername"]
                .as_str()
                .unwrap_or_default()
                .to_owned(),
            password,
        })
    }

    fn request(&self, method: Method, url: Url) -> reqwest::RequestBuilder {
        let request = self.http.request(method, url);
        if self.username.is_empty() && self.password.is_empty() {
            request
        } else {
            request.basic_auth(&self.username, Some(&self.password))
        }
    }

    fn url(&self, name: &str) -> Result<Url, PtiloError> {
        let mut url = self.base.clone();
        url.path_segments_mut()
            .map_err(|_| invalid("invalid WebDAV path"))?
            .pop_if_empty()
            .extend(&self.directories)
            .push(name);
        Ok(url)
    }

    async fn pull(&self, name: &str) -> Result<Option<(Vec<u8>, String)>, PtiloError> {
        let mut response = self
            .request(Method::GET, self.url(name)?)
            .send()
            .await
            .map_err(network_error)?;
        if response.status() == StatusCode::NOT_FOUND {
            return Ok(None);
        }
        if response.status() != StatusCode::OK {
            return Err(http_error("pull", response.status()));
        }
        let etag = response
            .headers()
            .get(header::ETAG)
            .and_then(|v| v.to_str().ok())
            .filter(|v| strong_etag(v))
            .ok_or_else(|| invalid("WebDAV did not return a strong ETag"))?
            .to_owned();
        let mut bytes = Vec::new();
        while let Some(chunk) = response.chunk().await.map_err(network_error)? {
            if bytes.len() + chunk.len() > MAX_BYTES {
                return Err(invalid("recommendation archive exceeds sync limit"));
            }
            bytes.extend_from_slice(&chunk);
        }
        Ok(Some((bytes, etag)))
    }

    async fn put(
        &self,
        name: &str,
        bytes: Vec<u8>,
        etag: Option<&str>,
    ) -> Result<StatusCode, PtiloError> {
        let request = self
            .request(Method::PUT, self.url(name)?)
            .header(header::CONTENT_TYPE, "application/octet-stream");
        let request = match etag {
            Some(etag) => request.header(header::IF_MATCH, etag),
            None => request.header(header::IF_NONE_MATCH, "*"),
        };
        Ok(request
            .body(bytes)
            .send()
            .await
            .map_err(network_error)?
            .status())
    }

    async fn verify_writes(&self) -> Result<(), PtiloError> {
        let method = Method::from_bytes(b"MKCOL").expect("valid WebDAV method");
        let mut url = self.base.clone();
        for directory in &self.directories {
            url.path_segments_mut()
                .map_err(|_| invalid("invalid WebDAV path"))?
                .pop_if_empty()
                .push(directory);
            let status = self
                .request(method.clone(), url.clone())
                .send()
                .await
                .map_err(network_error)?
                .status();
            if !written(status) && status != StatusCode::METHOD_NOT_ALLOWED {
                return Err(http_error("create directory", status));
            }
        }
        let name = format!("probe-{}", super::batch_id());
        let result = async {
            if !written(self.put(&name, vec![0x54], None).await?)
                || self.put(&name, vec![0x54], None).await? != StatusCode::PRECONDITION_FAILED
                || self.put(&name, vec![0x54], Some("\"not-current\"")).await?
                    != StatusCode::PRECONDITION_FAILED
            {
                return Err(invalid("WebDAV does not enforce conditional writes"));
            }
            let (_, etag) = self
                .pull(&name)
                .await?
                .ok_or_else(|| invalid("WebDAV probe disappeared"))?;
            if !written(self.put(&name, vec![0x54], Some(&etag)).await?) {
                return Err(invalid("WebDAV cannot update a matched ETag"));
            }
            Ok(())
        }
        .await;
        let _ = self.request(Method::DELETE, self.url(&name)?).send().await;
        result
    }
}

impl VendorPixivService {
    /// Same independently encrypted recommendations resource as CMP. Never includes local cursors.
    pub(crate) async fn recommendation_sync(&self, args: &Value) -> Result<Value, PtiloError> {
        let account = args["accountId"]
            .as_i64()
            .ok_or_else(|| invalid("missing accountId"))?;
        let codec = Codec::new(required_str(args, "recoveryKey")?)?;
        let (config, password) = self.local.with_conn(|conn| {
            checked_account(conn, Some(account))?;
            Ok((
                load_sync_config(conn)?,
                load_sync_secrets(conn)?.webdav_password,
            ))
        })?;
        let check = || {
            self.local.with_conn(|conn| {
                checked_account(conn, Some(account))?;
                let current = load_sync_config(conn)?;
                for key in ["webDavUrl", "webDavRemotePath", "webDavUsername"] {
                    if current[key] != config[key] {
                        return Err(invalid(
                            "WebDAV configuration changed during recommendation sync",
                        ));
                    }
                }
                Ok(())
            })
        };
        let webdav = WebDav::new(&config, password)?;
        let name = resource_name(account);
        let mut verified = false;
        for _ in 0..3 {
            check()?;
            let remote = webdav.pull(&name).await?;
            let before = match &remote {
                Some((bytes, _)) => codec.decode(account, bytes.clone())?,
                None => json!(RecommendationArchive::default()),
            };
            check()?;
            let result = self.local.with_conn(|conn| {
                dispatch(
                    conn,
                    "merge_archive",
                    &json!({"accountId":account,"archive":before}),
                    current_unix_ms(),
                )
            })?;
            let merged = &result["data"];
            if from_value::<RecommendationArchive>(merged)?
                == from_value::<RecommendationArchive>(&before)?
            {
                return Ok(envelope(json!({"changed":false})));
            }
            if !verified {
                webdav.verify_writes().await?;
                verified = true;
            }
            let bytes = codec.encode(account, merged)?;
            check()?;
            let status = webdav
                .put(&name, bytes, remote.as_ref().map(|(_, etag)| etag.as_str()))
                .await?;
            if written(status) {
                return Ok(envelope(json!({"changed":true})));
            }
            if status != StatusCode::PRECONDITION_FAILED {
                return Err(http_error("push", status));
            }
        }
        Err(invalid(
            "the recommendation archive changed remotely; retry sync",
        ))
    }
}

fn resource_name(account: i64) -> String {
    let namespace = Sha256::digest(format!("ptilo-reading-v1/{account}"));
    format!("{}-{RESOURCE}.bin", hex::encode(&namespace[..16]))
}
fn strong_etag(value: &str) -> bool {
    value.len() >= 2
        && value.starts_with('"')
        && value.ends_with('"')
        && value.as_bytes()[1..value.len() - 1]
            .iter()
            .all(|b| matches!(b, b'!' | b'#'..=b'~'))
}
fn written(status: StatusCode) -> bool {
    matches!(
        status,
        StatusCode::OK | StatusCode::CREATED | StatusCode::NO_CONTENT
    )
}
fn http_error(operation: &str, status: StatusCode) -> PtiloError {
    invalid(&format!("reading sync {operation} failed (HTTP {status})"))
}
fn network_error(error: reqwest::Error) -> PtiloError {
    invalid(&format!(
        "reading sync request failed: {}",
        error.without_url()
    ))
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn recommendation_history_cmp_envelope_authenticates_account_and_ciphertext() {
        let codec = Codec::new(&format!("pt1_{}", URL_SAFE_NO_PAD.encode([0; 32]))).unwrap();
        let archive = json!({"batches":[],"deleted":["dead"],"clearedThrough":23});
        let mut bytes = codec.encode(42, &archive).unwrap();
        assert_eq!(bytes[0], 1);
        assert_eq!(codec.decode(42, bytes.clone()).unwrap(), archive);
        assert!(codec.decode(43, bytes.clone()).is_err());
        bytes[15] ^= 1;
        assert!(codec.decode(42, bytes).is_err());
        assert!(strong_etag("\"tag\""));
        assert!(!strong_etag("W/\"tag\""));
    }
}
