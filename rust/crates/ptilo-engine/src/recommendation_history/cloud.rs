use reqwest::{Client, Method, StatusCode, Url, header};
use sha2::{Digest, Sha256};

use super::*;
use crate::local_extended::{load_sync_config, load_sync_secrets};
use crate::ptilo_compat_sync::{decode_maybe_gzip_json, encode_gzip_json, is_gzip};
use crate::service::{VendorPixivService, current_unix_ms, envelope};

const MAX_BYTES: usize = 4 * 1024 * 1024;
const RESOURCE: &str = "recommendations";

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
enum WriteStrategy {
    /// The server enforces If-Match/If-None-Match and can provide a real CAS.
    Conditional,
    /// The server ignores conditional headers. Re-read before each overwrite so
    /// compatible services such as Nutstore do not overwrite a newer snapshot
    /// observed before the merge.
    CompareBeforeOverwrite,
}

/// Plain gzip JSON archive; no recovery key. Transport security relies on HTTPS + WebDAV auth.
struct Codec;
impl Codec {
    fn encode(value: &Value) -> Result<Vec<u8>, PtiloError> {
        let data = encode_gzip_json(value)?;
        if data.len() > MAX_BYTES {
            return Err(invalid("recommendation archive exceeds sync limit"));
        }
        Ok(data)
    }

    fn decode(bytes: &[u8]) -> Result<Value, PtiloError> {
        if bytes.len() > MAX_BYTES || !is_gzip(bytes) {
            return Err(invalid(
                "unsupported recommendation sync archive; remote was not overwritten",
            ));
        }
        decode_maybe_gzip_json(bytes)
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

    async fn put_unconditional(
        &self,
        name: &str,
        bytes: Vec<u8>,
    ) -> Result<StatusCode, PtiloError> {
        Ok(self
            .request(Method::PUT, self.url(name)?)
            .header(header::CONTENT_TYPE, "application/octet-stream")
            .body(bytes)
            .send()
            .await
            .map_err(network_error)?
            .status())
    }

    async fn detect_write_strategy(&self) -> Result<WriteStrategy, PtiloError> {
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
            let first = self.put(&name, vec![0x54], None).await?;
            if !written(first) {
                return Err(http_error("probe", first));
            }
            let create_again = self.put(&name, vec![0x54], None).await?;
            let stale_update = self.put(&name, vec![0x54], Some("\"not-current\"")).await?;
            let strategy = write_strategy(create_again, stale_update);
            if strategy == WriteStrategy::CompareBeforeOverwrite {
                // A number of WebDAV services, notably Nutstore-compatible
                // endpoints, accept the headers but do not enforce them. Their
                // archives are still usable when we re-read before every
                // overwrite, so keep the compatibility path instead of
                // rejecting an otherwise working sync provider.
                return Ok(strategy);
            }
            let (_, etag) = self
                .pull(&name)
                .await?
                .ok_or_else(|| invalid("WebDAV probe disappeared"))?;
            if !written(self.put(&name, vec![0x54], Some(&etag)).await?) {
                return Err(invalid("WebDAV cannot update a matched ETag"));
            }
            Ok(WriteStrategy::Conditional)
        }
        .await;
        let _ = self.request(Method::DELETE, self.url(&name)?).send().await;
        result
    }

    async fn unchanged(
        &self,
        name: &str,
        expected: Option<&(Vec<u8>, String)>,
    ) -> Result<bool, PtiloError> {
        let current = self.pull(name).await?;
        Ok(same_remote(expected, current.as_ref()))
    }
}

impl VendorPixivService {
    /// Plain (unencrypted) recommendations resource; no recovery key. Never includes local cursors.
    pub(crate) async fn recommendation_sync(&self, args: &Value) -> Result<Value, PtiloError> {
        let account = args["accountId"]
            .as_i64()
            .ok_or_else(|| invalid("missing accountId"))?;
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
        let mut strategy = None;
        for _ in 0..3 {
            check()?;
            let remote = webdav.pull(&name).await?;
            let before = match &remote {
                Some((bytes, _)) => Codec::decode(bytes)?,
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
            if strategy.is_none() {
                strategy = Some(webdav.detect_write_strategy().await?);
            }
            let bytes = Codec::encode(merged)?;
            check()?;
            let status = match strategy.expect("write strategy verified") {
                WriteStrategy::Conditional => {
                    webdav
                        .put(&name, bytes, remote.as_ref().map(|(_, etag)| etag.as_str()))
                        .await?
                }
                WriteStrategy::CompareBeforeOverwrite => {
                    // The provider cannot do a server-side CAS. Do not blindly
                    // overwrite a snapshot that changed after the initial pull.
                    if !webdav.unchanged(&name, remote.as_ref()).await? {
                        continue;
                    }
                    webdav.put_unconditional(&name, bytes).await?
                }
            };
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

fn write_strategy(create_again: StatusCode, stale_update: StatusCode) -> WriteStrategy {
    if create_again == StatusCode::PRECONDITION_FAILED
        && stale_update == StatusCode::PRECONDITION_FAILED
    {
        WriteStrategy::Conditional
    } else {
        WriteStrategy::CompareBeforeOverwrite
    }
}

fn same_remote(expected: Option<&(Vec<u8>, String)>, current: Option<&(Vec<u8>, String)>) -> bool {
    match (expected, current) {
        (None, None) => true,
        (Some((expected, _)), Some((actual, _))) => expected == actual,
        _ => false,
    }
}

fn resource_name(account: i64) -> String {
    let namespace = Sha256::digest(format!("ptilo-reading-v1/{account}"));
    // v2: plain gzip JSON. Legacy encrypted `.bin` archives are intentionally left untouched.
    format!("{}-{RESOURCE}-v2.json.gz", hex::encode(&namespace[..16]))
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
    fn recommendation_history_plain_archive_round_trips_without_key() {
        let archive = json!({"batches":[],"deleted":["dead"],"clearedThrough":23});
        let bytes = Codec::encode(&archive).unwrap();
        assert!(is_gzip(&bytes));
        assert_eq!(Codec::decode(&bytes).unwrap(), archive);
        assert!(resource_name(42).ends_with("-recommendations-v2.json.gz"));
    }

    #[test]
    fn non_conditional_servers_use_the_compatibility_strategy() {
        assert_eq!(
            write_strategy(
                StatusCode::PRECONDITION_FAILED,
                StatusCode::PRECONDITION_FAILED
            ),
            WriteStrategy::Conditional
        );
        assert_eq!(
            write_strategy(StatusCode::OK, StatusCode::OK),
            WriteStrategy::CompareBeforeOverwrite
        );
    }

    #[test]
    fn compare_before_overwrite_only_accepts_an_unchanged_remote() {
        let expected = (vec![1, 2, 3], String::from("\"old\""));
        let same = (vec![1, 2, 3], String::from("\"new\""));
        let changed = (vec![1, 2, 4], String::from("\"old\""));
        assert!(same_remote(Some(&expected), Some(&same)));
        assert!(!same_remote(Some(&expected), Some(&changed)));
        assert!(same_remote(None, None));
        assert!(!same_remote(None, Some(&same)));
    }

    #[test]
    fn recommendation_history_rejects_legacy_encrypted_envelope() {
        // Legacy v1 envelope: version byte 1 + nonce + ciphertext, not gzip.
        let legacy = [&[1u8][..], &[0u8; 40]].concat();
        assert!(Codec::decode(&legacy).is_err());
        assert!(strong_etag("\"tag\""));
        assert!(!strong_etag("W/\"tag\""));
    }
}
