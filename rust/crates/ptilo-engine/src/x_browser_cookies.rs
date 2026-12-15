//! Unified desktop `BrowserSession` module: separates local browser profile discovery
//! from on-demand, domain-scoped cookie extraction.
//!
//! Credentials never leave the Rust process in plaintext: extracted values are wrapped
//! in `Zeroizing<String>` and handed directly to connectors (such as `XSessionBroker`)
//! for validation and encrypted envelope sealing.

use serde::Serialize;
use serde_json::json;
use venire_social_core::XTransportError;
use zeroize::Zeroizing;

pub const X_LOGIN_URL: &str = "https://x.com/i/flow/login";

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct BrowserProfile {
    /// Stable selector such as `chrome:Default`, `chrome:Profile 1`, `arc:Default`, `firefox:abc.default-release`.
    pub id: String,
    pub browser: String,
    pub browser_name: String,
    pub profile_dir: String,
    pub profile_name: String,
    pub display_label: String,
}

pub struct BrowserCookie {
    pub domain: String,
    pub name: String,
    pub value: Zeroizing<String>,
}

pub struct ExtractedCookieJar {
    pub profile: BrowserProfile,
    pub cookies: Vec<BrowserCookie>,
}

pub struct ExtractedBrowserCookies {
    pub profile_id: String,
    pub browser_label: String,
    pub cookie_editor_json: Zeroizing<String>,
}

/// Launches the user's default system browser to X's login page (desktop only).
pub fn open_x_login_in_system_browser() -> Result<&'static str, XTransportError> {
    #[cfg(target_os = "macos")]
    {
        let status = std::process::Command::new("open")
            .arg(X_LOGIN_URL)
            .status()
            .map_err(|_| XTransportError::Unavailable)?;
        return if status.success() {
            Ok(X_LOGIN_URL)
        } else {
            Err(XTransportError::Unavailable)
        };
    }
    #[cfg(target_os = "linux")]
    {
        let status = std::process::Command::new("xdg-open")
            .arg(X_LOGIN_URL)
            .status()
            .map_err(|_| XTransportError::Unavailable)?;
        return if status.success() {
            Ok(X_LOGIN_URL)
        } else {
            Err(XTransportError::Unavailable)
        };
    }
    #[cfg(target_os = "windows")]
    {
        let status = std::process::Command::new("cmd")
            .args(["/C", "start", "", X_LOGIN_URL])
            .status()
            .map_err(|_| XTransportError::Unavailable)?;
        return if status.success() {
            Ok(X_LOGIN_URL)
        } else {
            Err(XTransportError::Unavailable)
        };
    }
    #[cfg(not(any(target_os = "macos", target_os = "linux", target_os = "windows")))]
    {
        Err(XTransportError::Unsupported)
    }
}

fn preferred_profile_store_path() -> Option<std::path::PathBuf> {
    let home = std::env::var_os("HOME").map(std::path::PathBuf::from)?;
    Some(home.join(".freya/projects/ptilo/x_browser_profile.json"))
}

/// Reads the last successfully used non-secret browser profile ID (e.g. `edge:Default`).
pub fn load_default_profile_id() -> Option<String> {
    let path = preferred_profile_store_path()?;
    let raw = std::fs::read_to_string(path).ok()?;
    let val: serde_json::Value = serde_json::from_str(&raw).ok()?;
    val.get("profileId")
        .and_then(|v| v.as_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
}

/// Persists the last successfully used non-secret browser profile ID for next login.
pub fn save_default_profile_id(profile_id: &str, browser_label: &str) {
    let Some(path) = preferred_profile_store_path() else {
        return;
    };
    if let Some(parent) = path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let payload = json!({
        "profileId": profile_id,
        "browserLabel": browser_label,
    });
    let _ = std::fs::write(path, payload.to_string());
}

/// Lists discovered desktop browser profiles without reading Keychain or cookie values.
pub fn list_browser_profiles() -> Result<Vec<BrowserProfile>, XTransportError> {
    #[cfg(target_os = "macos")]
    {
        Ok(macos::discover_profiles()
            .into_iter()
            .map(|p| p.meta)
            .collect())
    }
    #[cfg(not(target_os = "macos"))]
    {
        Err(XTransportError::Unsupported)
    }
}

/// Reads `auth_token` and `ct0` for `x.com` / `twitter.com` from installed desktop
/// browsers (Chromium family + Firefox), optionally scoped to a specific `profile_id`
/// (e.g. `chrome:Profile 1`) or `browser` (e.g. `chrome`, `arc`, `firefox`, `auto`).
pub fn read_x_cookies_from_browser(
    preferred_browser: Option<&str>,
    profile_id: Option<&str>,
) -> Result<ExtractedBrowserCookies, XTransportError> {
    let jar = extract_domain_cookies(
        preferred_browser,
        profile_id,
        &[".x.com", "x.com", ".twitter.com", "twitter.com"],
        &["auth_token", "ct0"],
    )?;

    let mut x_auth: Option<&str> = None;
    let mut x_ct0: Option<&str> = None;
    let mut tw_auth: Option<&str> = None;
    let mut tw_ct0: Option<&str> = None;

    for c in &jar.cookies {
        let is_x = c.domain.ends_with("x.com");
        match (is_x, c.name.as_str()) {
            (true, "auth_token") if x_auth.is_none() => x_auth = Some(&c.value),
            (true, "ct0") if x_ct0.is_none() => x_ct0 = Some(&c.value),
            (false, "auth_token") if tw_auth.is_none() => tw_auth = Some(&c.value),
            (false, "ct0") if tw_ct0.is_none() => tw_ct0 = Some(&c.value),
            _ => {}
        }
    }

    let (domain, auth_token, ct0) = match (x_auth, x_ct0, tw_auth, tw_ct0) {
        (Some(a), Some(c), _, _) => (".x.com", a, c),
        (_, _, Some(a), Some(c)) => (".twitter.com", a, c),
        _ => return Err(XTransportError::AuthenticationRequired),
    };

    let payload = json!([
        {
            "name": "auth_token",
            "value": auth_token,
            "domain": domain,
            "path": "/"
        },
        {
            "name": "ct0",
            "value": ct0,
            "domain": domain,
            "path": "/"
        }
    ]);
    Ok(ExtractedBrowserCookies {
        profile_id: jar.profile.id,
        browser_label: jar.profile.display_label,
        cookie_editor_json: Zeroizing::new(payload.to_string()),
    })
}

/// Generic domain/name cookie extractor reusable by any connector.
pub fn extract_domain_cookies(
    preferred_browser: Option<&str>,
    profile_id: Option<&str>,
    domains: &[&str],
    names: &[&str],
) -> Result<ExtractedCookieJar, XTransportError> {
    #[cfg(target_os = "macos")]
    {
        macos::extract_macos_domain_cookies(preferred_browser, profile_id, domains, names)
    }
    #[cfg(not(target_os = "macos"))]
    {
        let _ = (preferred_browser, profile_id, domains, names);
        Err(XTransportError::Unsupported)
    }
}

#[cfg(target_os = "macos")]
mod macos {
    use super::*;
    use aes::Aes128;
    use aes::cipher::{BlockDecrypt, KeyInit, generic_array::GenericArray};
    use ring::pbkdf2;
    use rusqlite::{Connection, OpenFlags};
    use std::collections::HashMap;
    use std::num::NonZeroU32;
    use std::path::{Path, PathBuf};
    use std::process::Command;

    struct ChromiumBrowserSpec {
        id: &'static str,
        display_name: &'static str,
        rel_user_data: &'static str,
        keychain_service: &'static str,
        keychain_account: &'static str,
    }

    const MACOS_CHROMIUM_BROWSERS: &[ChromiumBrowserSpec] = &[
        ChromiumBrowserSpec {
            id: "chrome",
            display_name: "Google Chrome",
            rel_user_data: "Library/Application Support/Google/Chrome",
            keychain_service: "Chrome Safe Storage",
            keychain_account: "Chrome",
        },
        ChromiumBrowserSpec {
            id: "arc",
            display_name: "Arc",
            rel_user_data: "Library/Application Support/Arc/User Data",
            keychain_service: "Arc Safe Storage",
            keychain_account: "Arc",
        },
        ChromiumBrowserSpec {
            id: "dia",
            display_name: "Dia",
            rel_user_data: "Library/Application Support/Dia/User Data",
            keychain_service: "Dia Safe Storage",
            keychain_account: "Dia",
        },
        ChromiumBrowserSpec {
            id: "brave",
            display_name: "Brave",
            rel_user_data: "Library/Application Support/BraveSoftware/Brave-Browser",
            keychain_service: "Brave Safe Storage",
            keychain_account: "Brave",
        },
        ChromiumBrowserSpec {
            id: "edge",
            display_name: "Microsoft Edge",
            rel_user_data: "Library/Application Support/Microsoft Edge",
            keychain_service: "Microsoft Edge Safe Storage",
            keychain_account: "Microsoft Edge",
        },
        ChromiumBrowserSpec {
            id: "vivaldi",
            display_name: "Vivaldi",
            rel_user_data: "Library/Application Support/Vivaldi",
            keychain_service: "Vivaldi Safe Storage",
            keychain_account: "Vivaldi",
        },
        ChromiumBrowserSpec {
            id: "chromium",
            display_name: "Chromium",
            rel_user_data: "Library/Application Support/Chromium",
            keychain_service: "Chromium Safe Storage",
            keychain_account: "Chromium",
        },
    ];

    pub(super) enum ProfileKind {
        Chromium {
            keychain_service: &'static str,
            keychain_account: &'static str,
        },
        Firefox,
    }

    pub(super) struct DiscoveredProfile {
        pub meta: BrowserProfile,
        pub cookies_path: PathBuf,
        pub kind: ProfileKind,
    }

    pub(super) fn discover_profiles() -> Vec<DiscoveredProfile> {
        let Some(home) = std::env::var_os("HOME").map(PathBuf::from) else {
            return Vec::new();
        };
        let mut out = Vec::new();

        for spec in MACOS_CHROMIUM_BROWSERS {
            let user_data_dir = home.join(spec.rel_user_data);
            if !user_data_dir.is_dir() {
                continue;
            }
            let display_names = read_chromium_profile_names(&user_data_dir);
            for (profile_dir, cookies_path) in collect_chromium_profile_dirs(&user_data_dir) {
                let profile_name = display_names
                    .get(&profile_dir)
                    .cloned()
                    .filter(|s| !s.trim().is_empty())
                    .unwrap_or_else(|| profile_dir.clone());
                let display_label = format!("{} · {profile_name}", spec.display_name);
                out.push(DiscoveredProfile {
                    meta: BrowserProfile {
                        id: format!("{}:{profile_dir}", spec.id),
                        browser: spec.id.to_owned(),
                        browser_name: spec.display_name.to_owned(),
                        profile_dir,
                        profile_name,
                        display_label,
                    },
                    cookies_path,
                    kind: ProfileKind::Chromium {
                        keychain_service: spec.keychain_service,
                        keychain_account: spec.keychain_account,
                    },
                });
            }
        }

        // Firefox profiles (unencrypted SQLite cookies.sqlite)
        let firefox_profiles_dir = home.join("Library/Application Support/Firefox/Profiles");
        if let Ok(entries) = std::fs::read_dir(&firefox_profiles_dir) {
            let mut dirs: Vec<PathBuf> = entries
                .filter_map(|e| e.ok())
                .map(|e| e.path())
                .filter(|p| p.is_dir())
                .collect();
            dirs.sort();
            for dir in dirs {
                let cookies_path = dir.join("cookies.sqlite");
                if !cookies_path.is_file() {
                    continue;
                }
                let Some(dir_name) = dir.file_name().and_then(|n| n.to_str()) else {
                    continue;
                };
                let profile_name = dir_name
                    .split_once('.')
                    .map(|(_, rest)| rest.to_owned())
                    .unwrap_or_else(|| dir_name.to_owned());
                out.push(DiscoveredProfile {
                    meta: BrowserProfile {
                        id: format!("firefox:{dir_name}"),
                        browser: "firefox".to_owned(),
                        browser_name: "Firefox".to_owned(),
                        profile_dir: dir_name.to_owned(),
                        profile_name: profile_name.clone(),
                        display_label: format!("Firefox · {profile_name}"),
                    },
                    cookies_path,
                    kind: ProfileKind::Firefox,
                });
            }
        }

        out
    }

    fn read_chromium_profile_names(user_data_dir: &Path) -> HashMap<String, String> {
        let mut map = HashMap::new();
        let Ok(raw) = std::fs::read_to_string(user_data_dir.join("Local State")) else {
            return map;
        };
        let Ok(val) = serde_json::from_str::<serde_json::Value>(&raw) else {
            return map;
        };
        if let Some(cache) = val.pointer("/profile/info_cache").and_then(|v| v.as_object()) {
            for (dir, info) in cache {
                if let Some(name) = info.get("name").and_then(|v| v.as_str()) {
                    map.insert(dir.clone(), name.to_owned());
                }
            }
        }
        map
    }

    pub(super) fn extract_macos_domain_cookies(
        preferred_browser: Option<&str>,
        profile_id: Option<&str>,
        domains: &[&str],
        names: &[&str],
    ) -> Result<ExtractedCookieJar, XTransportError> {
        let profile_filter = profile_id.map(str::trim).filter(|s| !s.is_empty());
        let browser_filter = preferred_browser
            .map(str::trim)
            .filter(|s| !s.is_empty() && !s.eq_ignore_ascii_case("auto"))
            .map(str::to_ascii_lowercase);

        if let Some(ref b) = browser_filter {
            let known = b == "firefox" || MACOS_CHROMIUM_BROWSERS.iter().any(|s| s.id == b);
            if !known {
                return Err(XTransportError::InvalidArgument);
            }
        }

        let mut profiles = discover_profiles();
        if profile_filter.is_none()
            && browser_filter.is_none()
            && let Some(saved_id) = load_default_profile_id()
            && let Some(pos) = profiles.iter().position(|p| p.meta.id == saved_id)
        {
            let preferred = profiles.remove(pos);
            profiles.insert(0, preferred);
        }
        let mut keychain_cache: HashMap<(&'static str, &'static str), Option<[u8; 16]>> =
            HashMap::new();
        let mut matched_profile = false;

        for profile in profiles {
            if let Some(pid) = profile_filter {
                if profile.meta.id != pid {
                    continue;
                }
            } else if let Some(ref b) = browser_filter
                && profile.meta.browser != *b
            {
                continue;
            }
            matched_profile = true;

            let cookies = match profile.kind {
                ProfileKind::Chromium {
                    keychain_service,
                    keychain_account,
                } => {
                    let aes_key = *keychain_cache
                        .entry((keychain_service, keychain_account))
                        .or_insert_with(|| {
                            fetch_safe_storage_key(keychain_service, keychain_account)
                        });
                    let Some(aes_key) = aes_key else {
                        continue;
                    };
                    extract_from_chromium_sqlite(&profile.cookies_path, &aes_key, domains, names)
                }
                ProfileKind::Firefox => {
                    extract_from_firefox_sqlite(&profile.cookies_path, domains, names)
                }
            };

            if let Some(cookies) = cookies {
                let has_all = names
                    .iter()
                    .all(|wanted| cookies.iter().any(|c| c.name == *wanted));
                if has_all {
                    return Ok(ExtractedCookieJar {
                        profile: profile.meta,
                        cookies,
                    });
                }
            }
        }

        if profile_filter.is_some() && !matched_profile {
            return Err(XTransportError::InvalidArgument);
        }
        Err(XTransportError::AuthenticationRequired)
    }

    fn collect_chromium_profile_dirs(user_data_dir: &Path) -> Vec<(String, PathBuf)> {
        let mut results = Vec::new();
        let mut candidates = vec!["Default".to_owned()];
        if let Ok(entries) = std::fs::read_dir(user_data_dir) {
            let mut extras: Vec<String> = entries
                .filter_map(|e| e.ok())
                .filter_map(|e| e.file_name().into_string().ok())
                .filter(|name| name.starts_with("Profile "))
                .collect();
            extras.sort();
            candidates.extend(extras);
        }
        for profile in candidates {
            let dir = user_data_dir.join(&profile);
            let cookies = dir.join("Cookies");
            if cookies.is_file() {
                results.push((profile, cookies));
            } else {
                let net_cookies = dir.join("Network").join("Cookies");
                if net_cookies.is_file() {
                    results.push((profile, net_cookies));
                }
            }
        }
        results
    }

    fn fetch_safe_storage_key(service: &str, account: &str) -> Option<[u8; 16]> {
        let output = Command::new("security")
            .args(["find-generic-password", "-w", "-s", service, "-a", account])
            .output()
            .ok()?;
        if !output.status.success() {
            return None;
        }
        let password = Zeroizing::new(
            String::from_utf8(output.stdout)
                .ok()?
                .trim_end_matches(&['\r', '\n'][..])
                .to_owned(),
        );
        if password.is_empty() {
            return None;
        }
        let mut key = [0u8; 16];
        pbkdf2::derive(
            pbkdf2::PBKDF2_HMAC_SHA1,
            NonZeroU32::new(1003).expect("nonzero pbkdf2 rounds"),
            b"saltysalt",
            password.as_bytes(),
            &mut key,
        );
        Some(key)
    }

    fn copy_sqlite_to_temp(src: &Path, filename: &str) -> Option<(tempfile::TempDir, PathBuf)> {
        let tmp = tempfile::tempdir().ok()?;
        let dst = tmp.path().join(filename);
        std::fs::copy(src, &dst).ok()?;
        for suffix in ["-wal", "-shm"] {
            let src_side = PathBuf::from(format!("{}{suffix}", src.display()));
            if src_side.is_file() {
                let dst_side = PathBuf::from(format!("{}{suffix}", dst.display()));
                let _ = std::fs::copy(src_side, dst_side);
            }
        }
        Some((tmp, dst))
    }

    fn extract_from_chromium_sqlite(
        cookies_path: &Path,
        aes_key: &[u8; 16],
        domains: &[&str],
        names: &[&str],
    ) -> Option<Vec<BrowserCookie>> {
        let (_tmp, dst) = copy_sqlite_to_temp(cookies_path, "Cookies")?;
        let conn = Connection::open_with_flags(&dst, OpenFlags::SQLITE_OPEN_READ_ONLY).ok()?;
        let db_version: i64 = conn
            .query_row(
                "SELECT CAST(value AS INTEGER) FROM meta WHERE key = 'version'",
                [],
                |row| row.get(0),
            )
            .unwrap_or(0);

        let mut stmt = conn
            .prepare(
                "SELECT host_key, name, value, encrypted_value \
                 FROM cookies \
                 ORDER BY last_access_utc DESC",
            )
            .ok()?;

        let rows = stmt
            .query_map([], |row| {
                let host: String = row.get(0)?;
                let name: String = row.get(1)?;
                let plain: String = row.get(2)?;
                let enc: Vec<u8> = row.get(3)?;
                Ok((host, name, plain, enc))
            })
            .ok()?;

        let mut out = Vec::new();
        for row in rows.flatten() {
            let (host, name, plain, enc) = row;
            if !domains.iter().any(|d| host.eq_ignore_ascii_case(d))
                || !names.iter().any(|n| name == *n)
            {
                continue;
            }
            let value = if !plain.is_empty() {
                plain
            } else if let Some(dec) = decrypt_chromium_v10(&enc, aes_key, db_version >= 24) {
                dec
            } else {
                continue;
            };
            if !is_valid_cookie_token(&value) {
                continue;
            }
            out.push(BrowserCookie {
                domain: host,
                name,
                value: Zeroizing::new(value),
            });
        }
        if out.is_empty() { None } else { Some(out) }
    }

    fn extract_from_firefox_sqlite(
        cookies_path: &Path,
        domains: &[&str],
        names: &[&str],
    ) -> Option<Vec<BrowserCookie>> {
        let (_tmp, dst) = copy_sqlite_to_temp(cookies_path, "cookies.sqlite")?;
        let conn = Connection::open_with_flags(&dst, OpenFlags::SQLITE_OPEN_READ_ONLY).ok()?;
        let mut stmt = conn
            .prepare(
                "SELECT host, name, value \
                 FROM moz_cookies \
                 ORDER BY lastAccessed DESC",
            )
            .ok()?;
        let rows = stmt
            .query_map([], |row| {
                let host: String = row.get(0)?;
                let name: String = row.get(1)?;
                let value: String = row.get(2)?;
                Ok((host, name, value))
            })
            .ok()?;

        let mut out = Vec::new();
        for row in rows.flatten() {
            let (host, name, value) = row;
            if !domains.iter().any(|d| host.eq_ignore_ascii_case(d))
                || !names.iter().any(|n| name == *n)
                || !is_valid_cookie_token(&value)
            {
                continue;
            }
            out.push(BrowserCookie {
                domain: host,
                name,
                value: Zeroizing::new(value),
            });
        }
        if out.is_empty() { None } else { Some(out) }
    }

    pub(super) fn decrypt_chromium_v10(
        encrypted: &[u8],
        aes_key: &[u8; 16],
        strip_host_hash_prefix: bool,
    ) -> Option<String> {
        if encrypted.len() < 3 + 16 || !encrypted.starts_with(b"v10") {
            return None;
        }
        let body = &encrypted[3..];
        if body.is_empty() || !body.len().is_multiple_of(16) {
            return None;
        }
        let cipher = Aes128::new(GenericArray::from_slice(aes_key));
        let mut prev = [0x20u8; 16];
        let mut out = Vec::with_capacity(body.len());
        for chunk in body.chunks_exact(16) {
            let mut block = GenericArray::clone_from_slice(chunk);
            cipher.decrypt_block(&mut block);
            for (b, p) in block.iter_mut().zip(prev.iter()) {
                *b ^= *p;
            }
            out.extend_from_slice(&block);
            prev.copy_from_slice(chunk);
        }
        let pad = *out.last()? as usize;
        if pad == 0 || pad > 16 || pad > out.len() {
            return None;
        }
        if !out[out.len() - pad..].iter().all(|&b| b as usize == pad) {
            return None;
        }
        out.truncate(out.len() - pad);

        // Chromium >= 130 (meta DB version >= 24) prepends a 32-byte SHA-256(host_key).
        let payload = if strip_host_hash_prefix && out.len() > 32 {
            &out[32..]
        } else {
            &out[..]
        };
        if let Ok(s) = std::str::from_utf8(payload)
            && is_valid_cookie_token(s)
        {
            return Some(s.to_owned());
        }
        if !strip_host_hash_prefix
            && out.len() > 32
            && let Ok(s) = std::str::from_utf8(&out[32..])
            && is_valid_cookie_token(s)
        {
            return Some(s.to_owned());
        }
        None
    }

    fn is_valid_cookie_token(value: &str) -> bool {
        (8..=4096).contains(&value.len())
            && value
                .bytes()
                .all(|b| b.is_ascii_graphic() && !matches!(b, b'"' | b',' | b';' | b'\\'))
    }

    #[cfg(test)]
    mod tests {
        use super::*;
        use aes::cipher::BlockEncrypt;

        fn encrypt_v10(plain: &[u8], key: &[u8; 16]) -> Vec<u8> {
            let cipher = Aes128::new(GenericArray::from_slice(key));
            let pad = 16 - (plain.len() % 16);
            let mut buf = plain.to_vec();
            buf.extend(std::iter::repeat_n(pad as u8, pad));
            let mut prev = [0x20u8; 16];
            let mut out = b"v10".to_vec();
            for chunk in buf.chunks_exact(16) {
                let mut block = GenericArray::clone_from_slice(chunk);
                for (b, p) in block.iter_mut().zip(prev.iter()) {
                    *b ^= *p;
                }
                cipher.encrypt_block(&mut block);
                out.extend_from_slice(&block);
                prev.copy_from_slice(&block);
            }
            out
        }

        #[test]
        fn decrypts_v10_cookie_with_and_without_v24_host_hash_prefix() {
            let key = [0x42u8; 16];
            let token = "0123456789abcdef0123456789abcdef";
            let ct_legacy = encrypt_v10(token.as_bytes(), &key);
            assert_eq!(
                decrypt_chromium_v10(&ct_legacy, &key, false).as_deref(),
                Some(token)
            );

            let mut prefixed = vec![0xAAu8; 32];
            prefixed.extend_from_slice(token.as_bytes());
            let ct_v24 = encrypt_v10(&prefixed, &key);
            assert_eq!(
                decrypt_chromium_v10(&ct_v24, &key, true).as_deref(),
                Some(token)
            );
        }

        #[test]
        fn extracts_firefox_sqlite_cookies_cleanly() {
            let tmp = tempfile::tempdir().unwrap();
            let db = tmp.path().join("cookies.sqlite");
            let conn = Connection::open(&db).unwrap();
            conn.execute_batch(
                "CREATE TABLE moz_cookies (host TEXT, name TEXT, value TEXT, lastAccessed INTEGER);
                 INSERT INTO moz_cookies VALUES ('.x.com', 'auth_token', 'ff_auth_token_12345', 200);
                 INSERT INTO moz_cookies VALUES ('.x.com', 'ct0', 'ff_ct0_token_67890', 200);
                 INSERT INTO moz_cookies VALUES ('.example.com', 'other', 'ignored_12345', 300);",
            )
            .unwrap();
            let found = extract_from_firefox_sqlite(
                &db,
                &[".x.com", "x.com"],
                &["auth_token", "ct0"],
            )
            .unwrap();
            assert_eq!(found.len(), 2);
            assert_eq!(found[0].name, "auth_token");
            assert_eq!(&*found[0].value, "ff_auth_token_12345");
            assert_eq!(found[1].name, "ct0");
            assert_eq!(&*found[1].value, "ff_ct0_token_67890");
        }
    }
}
