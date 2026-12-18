//! GitHub Contents with SHA-bound reads and conditional writes.
use super::*;
type Result<T> = std::result::Result<T, PtiloError>;
fn error(msg: impl Into<String>) -> PtiloError {
    PtiloError::InvalidArgument {
        message: msg.into(),
    }
}
fn validate_path(path: &str) -> Result<()> {
    if path.split('/').any(|s| {
        matches!(s, "" | "." | "..")
            || !s
                .bytes()
                .all(|b| b.is_ascii_alphanumeric() || b"-_.".contains(&b))
    }) {
        return Err(error("Invalid GitHub repository, branch or file path"));
    }
    Ok(())
}

struct Api<'a> {
    cli: bool,
    token: &'a str,
    client: Client,
}
impl Api<'_> {
    async fn request(&self, endpoint: &str, body: Option<Value>) -> Result<(u16, Vec<u8>)> {
        #[cfg(target_os = "macos")]
        if self.cli {
            let path = endpoint.to_owned();
            return tokio::task::spawn_blocking(move || gh(&path, body))
                .await
                .map_err(|_| error("GitHub CLI failed"))?;
        }
        if self.cli || self.token.trim().is_empty() {
            return Err(error("GitHub token required on this device"));
        }
        let url = format!("https://api.github.com/{endpoint}");
        let request = match body {
            Some(data) => self.client.put(url).json(&data),
            None => self.client.get(url),
        };
        let r = request
            .bearer_auth(self.token)
            .header("User-Agent", "Venire-Ptilo-Rust")
            .send()
            .await
            .map_err(|_| error("GitHub connection failed"))?;
        Ok((
            r.status().as_u16(),
            r.bytes()
                .await
                .map_err(|_| error("GitHub read failed"))?
                .to_vec(),
        ))
    }
    async fn read(&self, path: &str, missing_ok: bool) -> Result<Option<Value>> {
        let (status, bytes) = self.request(path, None).await?;
        if status == 404 && missing_ok {
            return Ok(None);
        }
        if status != 200 {
            return Err(error(format!("GitHub read HTTP {status}")));
        }
        serde_json::from_slice(&bytes)
            .map(Some)
            .map_err(|_| error("Invalid GitHub metadata"))
    }
}

// Desktop opt-in. gh handles authentication itself. No credentials in argv or storage.
#[cfg(target_os = "macos")]
fn gh(path: &str, body: Option<Value>) -> Result<(u16, Vec<u8>)> {
    use std::process::{Command, Stdio};
    let bin = [
        "/opt/homebrew/bin/gh",
        "/usr/local/bin/gh",
        "/opt/local/bin/gh",
    ]
    .into_iter()
    .find(|p| std::path::Path::new(p).is_file())
    .ok_or_else(|| error("Install GitHub CLI or use a token"))?;
    let mut cmd = Command::new(bin);
    cmd.args(["api", "--hostname", "github.com", "--include", path])
        .env("GH_PROMPT_DISABLED", "1")
        .env_remove("GH_DEBUG")
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .stderr(Stdio::null());
    if body.is_some() {
        cmd.args(["--method", "PUT", "--input", "-"]);
    }
    let mut child = cmd.spawn().map_err(|_| error("Cannot run GitHub CLI"))?;
    if let Some(data) = body {
        serde_json::to_writer(child.stdin.take().unwrap(), &data)
            .map_err(|_| error("GitHub CLI input failed"))?;
    }
    let out = child
        .wait_with_output()
        .map_err(|_| error("GitHub CLI failed"))?;
    let bytes = out.stdout;
    let start = bytes
        .windows(4)
        .position(|w| w == b"\r\n\r\n")
        .map(|i| i + 4)
        .or_else(|| bytes.windows(2).position(|w| w == b"\n\n").map(|i| i + 2))
        .ok_or_else(|| error("Check GitHub CLI login and connection"))?;
    let status = String::from_utf8_lossy(&bytes[..start])
        .split_whitespace()
        .nth(1)
        .and_then(|s| s.parse::<u16>().ok())
        .ok_or_else(|| error("GitHub CLI response invalid"))?;
    if !out.status.success() && status != 404 {
        return Err(error(format!("GitHub CLI HTTP {status}")));
    }
    Ok((status, bytes[start..].to_vec()))
}

pub(super) struct Target<'a> {
    api: Api<'a>,
    repo: String,
    branch: String,
    contents: String,
}
impl<'a> Target<'a> {
    pub(super) async fn open(cfg: &Value, secrets: &'a SyncSecrets) -> Result<Self> {
        let api = Api {
            cli: cfg["githubUseCli"] == true,
            token: &secrets.github_token,
            client: Client::new(),
        };
        let name = cfg["githubRepo"].as_str().unwrap_or("").trim();
        let branch = cfg["githubBranch"].as_str().unwrap_or("main");
        let file = cfg["githubFilePath"]
            .as_str()
            .unwrap_or("ptilo-sync.json")
            .trim_start_matches('/');
        validate_path(name)?;
        validate_path(branch)?;
        validate_path(file)?;
        let repo = if !name.contains('/') {
            let user = api.read("user", false).await?.unwrap();
            format!(
                "{}/{name}",
                user["login"]
                    .as_str()
                    .ok_or_else(|| error("GitHub login missing"))?
            )
        } else {
            name.to_owned()
        };
        validate_path(&repo)?;
        if repo.split('/').count() != 2 {
            return Err(error("Use owner/repo"));
        }
        let info = api.read(&format!("repos/{repo}"), false).await?.unwrap();
        if info["private"] != true
            || !info["full_name"]
                .as_str()
                .is_some_and(|n| n.eq_ignore_ascii_case(&repo))
        {
            return Err(error("GitHub private repository required"));
        }
        let contents = format!("repos/{repo}/contents/{file}");
        Ok(Self {
            api,
            repo,
            branch: branch.into(),
            contents,
        })
    }
    pub(super) async fn read(&self) -> Result<(Option<Value>, Option<String>)> {
        let Some(meta) = self
            .api
            .read(&format!("{}?ref={}", self.contents, self.branch), true)
            .await?
        else {
            self.api
                .read(
                    &format!("repos/{}/branches/{}", self.repo, self.branch),
                    false,
                )
                .await?;
            return Ok((None, None));
        };
        let sha = meta["sha"]
            .as_str()
            .filter(|s| s.len() == 40 && s.bytes().all(|c| c.is_ascii_hexdigit()))
            .ok_or_else(|| error("Invalid GitHub file SHA"))?;
        // Contents omits base64 for larger files. Fetch the exact immutable blob.
        let blob =
            if meta["encoding"] == "none" || meta["content"].as_str().unwrap_or("").is_empty() {
                self.api
                    .read(&format!("repos/{}/git/blobs/{sha}", self.repo), false)
                    .await?
                    .unwrap()
            } else {
                meta.clone()
            };
        let raw = decode(&blob)?;
        let value = crate::ptilo_compat_sync::decode_maybe_gzip_json(&raw)?;
        if !value.is_object()
            || !(value["app"] == "Ptilo"
                || value.get("settings").is_some()
                || value.get("schemaVersion").is_some())
        {
            return Err(error("Unexpected GitHub backup format"));
        }
        Ok((
            Some(crate::ptilo_compat_sync::normalize_remote_snapshot(
                &value,
                Utc::now().timestamp_millis(),
            )),
            Some(sha.into()),
        ))
    }
    pub(super) async fn write(
        &self,
        bytes: &[u8],
        sha: Option<String>,
    ) -> Result<(bool, String, String)> {
        let mut body =
            json!({"branch":self.branch,"message":"Ptilo sync","content":BASE64_STD.encode(bytes)});
        if let Some(sha) = sha {
            body["sha"] = json!(sha);
        }
        let (status, _) = self.api.request(&self.contents, Some(body)).await?;
        match status {
            200 | 201 => Ok((true, "PUSH".into(), format!("GitHub {}", self.repo))),
            _ => Ok((false, "ERROR".into(), format!("GitHub write HTTP {status}"))),
        }
    }
}
fn decode(blob: &Value) -> Result<Vec<u8>> {
    let encoded = blob["content"]
        .as_str()
        .unwrap_or("")
        .replace(['\n', '\r'], "");
    if encoded.is_empty() || blob["encoding"] != "base64" {
        return Err(error("GitHub backup is empty or unreadable"));
    }
    BASE64_STD
        .decode(encoded)
        .map_err(|_| error("Invalid GitHub backup encoding"))
}
#[test]
fn github_large_blob_and_invalid_paths() {
    let bytes = vec![1; 1_100_000];
    assert_eq!(
        decode(&json!({"content":BASE64_STD.encode(&bytes),"encoding":"base64"})).unwrap(),
        bytes
    );
    assert!(decode(&json!({"content":""})).is_err());
    for path in ["../repo", "repo?ref=main", "file#test", "https://host"] {
        assert!(validate_path(path).is_err());
    }
}
