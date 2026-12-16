//! X uses the same generated JSON dispatch as translations. Keep it independent
//! of the Pixiv database until an explicit WebDAV operation needs sync settings.
#[path = "x_browser_cookies.rs"]
mod browser_cookies;

use base64::Engine;
use ring::{digest, pbkdf2};
use serde_json::{Value, json};
use std::num::NonZeroU32;
use std::sync::OnceLock;
use venire_social_core::{
    EncryptedXSessionEnvelope, XSessionBroker, XTransport, XTransportError,
    rpc::{XService, error_payload},
};
use venire_sync_core::ManagedRoots;
use venire_xqt_transport::XqtTransport;

pub type ProductionXService = XService<XqtTransport>;

pub fn new_production_x_service() -> ProductionXService {
    XService::new(XqtTransport::from_env())
}

static X: OnceLock<ProductionXService> = OnceLock::new();

pub(super) async fn dispatch(method: &str, params: Value) -> Value {
    let service = X.get_or_init(new_production_x_service);
    let local = super::service().ok().map(|svc| &svc.local);
    dispatch_for_local(local, service, method, params).await
}

/// Dispatches an `x.*` RPC using a caller-owned `XService` and optional `LocalEngine`
/// so CLI invocations honor `--freya-root` isolation instead of the global FFI singleton.
pub async fn dispatch_for_local<T: XTransport>(
    local: Option<&crate::LocalEngine>,
    service: &XService<T>,
    method: &str,
    params: Value,
) -> Value {
    if method.starts_with("x.session.local.") {
        return match local {
            Some(local) => {
                let resp = crate::x_session_storage::dispatch(local.database_path(), method, &params);
                if method == "x.session.local.delete" && resp["ok"] == true {
                    let _ = local
                        .social_cache
                        .wipe_site(crate::social_cache::SITE_X, None);
                }
                resp
            }
            None => error_payload(XTransportError::SyncFailed),
        };
    }
    if method == "x.browser.profiles" {
        let listed = tokio::task::spawn_blocking(|| {
            let profiles = browser_cookies::list_browser_profiles()?;
            let default_profile_id = browser_cookies::load_default_profile_id()
                .filter(|saved| profiles.iter().any(|p| p.id == *saved));
            Ok::<_, XTransportError>((profiles, default_profile_id))
        })
        .await;
        return match listed {
            Ok(Ok((profiles, default_profile_id))) => json!({
                "ok": true,
                "data": {
                    "profiles": profiles,
                    "defaultProfileId": default_profile_id,
                }
            }),
            Ok(Err(err)) => error_payload(err),
            Err(_) => error_payload(XTransportError::Unavailable),
        };
    }
    if method == "x.browser.open" {
        return match browser_cookies::open_x_login_in_system_browser() {
            Ok(url) => json!({"ok": true, "data": {"opened": true, "url": url}}),
            Err(err) => error_payload(err),
        };
    }
    if method == "x.session.importFromBrowser" {
        let browser = params["browser"].as_str().map(str::to_owned);
        let profile_id = params["profileId"].as_str().map(str::to_owned);
        let extracted = tokio::task::spawn_blocking(move || {
            browser_cookies::read_x_cookies_from_browser(browser.as_deref(), profile_id.as_deref())
        })
        .await;
        let extracted = match extracted {
            Ok(Ok(data)) => data,
            Ok(Err(err)) => return error_payload(err),
            Err(_) => return error_payload(XTransportError::Unavailable),
        };
        let mut import_params = params;
        import_params["browserJson"] = json!(&*extracted.cookie_editor_json);
        let mut result = Box::pin(dispatch_for_local(
            local,
            service,
            "x.session.importBrowserJson",
            import_params,
        ))
        .await;
        if result["ok"] == true {
            browser_cookies::save_default_profile_id(
                &extracted.profile_id,
                &extracted.browser_label,
            );
            result["data"]["browser"] = json!(extracted.browser_label);
            result["data"]["profileId"] = json!(extracted.profile_id);
        }
        return result;
    }
    if method == "x.session.importBrowserJson" {
        match configured_x_key(local).await {
            Ok(Some(key)) => {
                let mut params = params;
                params["key"] = json!(key);
                let mut result = service.dispatch(method, &params).await;
                if result["ok"] == true {
                    result["data"]["key"] = json!(key);
                }
                return result;
            }
            Ok(None) => {}
            Err(err) => return error_payload(err),
        }
    }
    if matches!(
        method,
        "x.session.push" | "x.session.pull" | "x.session.removeRemote"
    ) {
        return remote(local, service, method, params)
            .await
            .unwrap_or_else(|| error_payload(XTransportError::SyncFailed));
    }
    let result = service.dispatch(method, &params).await;
    if let Some(local) = local {
        if method == "x.session.revoke" && result["ok"] == true {
            let _ = local
                .social_cache
                .wipe_site(crate::social_cache::SITE_X, None);
        } else if result["ok"] == true {
            write_through_x_cache(local, method, &params, &result["data"]);
        }
    }
    result
}

fn write_through_x_cache(local: &crate::LocalEngine, method: &str, params: &Value, data: &Value) {
    let cache = &local.social_cache;
    match method {
        "x.homeTimeline" => {
            if let Some(items) = data.get("items").and_then(Value::as_array) {
                let cursor = data.get("nextCursor").and_then(Value::as_str);
                let _ = cache.x_record_timeline_page(None, "for_you", items, cursor);
            }
        }
        "x.followingTimeline" => {
            if let Some(items) = data.get("items").and_then(Value::as_array) {
                let cursor = data.get("nextCursor").and_then(Value::as_str);
                let _ = cache.x_record_timeline_page(None, "following", items, cursor);
            }
        }
        "x.bookmarkTimeline" => {
            if let Some(items) = data.get("items").and_then(Value::as_array) {
                let cursor = data.get("nextCursor").and_then(Value::as_str);
                let _ = cache.x_record_timeline_page(None, "bookmarks", items, cursor);
            }
        }
        "x.userTimeline" => {
            if let Some(items) = data.get("items").and_then(Value::as_array) {
                let uid = params.get("userId").and_then(Value::as_str).unwrap_or("unknown");
                let tab = params.get("tab").and_then(Value::as_str).unwrap_or("posts");
                let feed_key = format!("user:{uid}:{tab}");
                let cursor = data.get("nextCursor").and_then(Value::as_str);
                let _ = cache.x_record_timeline_page(None, &feed_key, items, cursor);
            }
        }
        "x.searchPosts" => {
            if let Some(items) = data.get("items").and_then(Value::as_array) {
                let _ = cache.x_upsert_posts(None, items);
            }
        }
        "x.postDetail" => {
            if let Some(post) = data.get("post") {
                let _ = cache.x_upsert_posts(None, std::slice::from_ref(post));
            } else {
                let _ = cache.x_upsert_posts(None, std::slice::from_ref(data));
            }
            if let Some(replies) = data.get("replies").and_then(Value::as_array) {
                let _ = cache.x_upsert_posts(None, replies);
            }
        }
        "x.userById" | "x.userByHandle" => {
            if let Some(user) = data.get("user") {
                let _ = cache.x_upsert_user(None, user);
            } else {
                let _ = cache.x_upsert_user(None, data);
            }
        }
        "x.dmMessages" => {
            if let Some(room_id) = params.get("roomId").and_then(Value::as_str)
                && let Some(items) = data.get("items").and_then(Value::as_array)
            {
                let _ = cache.x_upsert_dm_messages(None, room_id, items);
            }
        }
        _ => {}
    }
}

async fn configured_x_key(
    local: Option<&crate::LocalEngine>,
) -> Result<Option<String>, XTransportError> {
    let Some(local) = local else {
        return Ok(None);
    };
    let (cfg, secrets, _) = local
        .load_sync_state()
        .map_err(|_| XTransportError::SyncFailed)?;
    let endpoint = cfg["webDavUrl"].as_str().unwrap_or_default().trim();
    if cfg["provider"] != "WEBDAV"
        || !endpoint.starts_with("https://")
        || secrets.webdav_password.is_empty()
    {
        return Ok(None);
    }
    let username = cfg["webDavUsername"]
        .as_str()
        .unwrap_or_default()
        .to_owned();
    let password = secrets.webdav_password;
    let endpoint = endpoint.to_owned();
    tokio::task::spawn_blocking(move || derive_x_sync_key(&endpoint, &username, &password))
        .await
        .map_err(|_| XTransportError::SyncFailed)
        .map(Some)
}

fn derive_x_sync_key(endpoint: &str, username: &str, password: &str) -> String {
    let salt = digest::digest(
        &digest::SHA256,
        format!("venire.x.session.v1\0{endpoint}\0{username}").as_bytes(),
    );
    let mut key = [0u8; 32];
    pbkdf2::derive(
        pbkdf2::PBKDF2_HMAC_SHA256,
        NonZeroU32::new(600_000).expect("nonzero PBKDF2 rounds"),
        salt.as_ref(),
        password.as_bytes(),
        &mut key,
    );
    base64::engine::general_purpose::STANDARD.encode(key)
}

async fn remote<T: XTransport>(
    local: Option<&crate::LocalEngine>,
    service: &XService<T>,
    method: &str,
    params: Value,
) -> Option<Value> {
    let (cfg, secrets, _) = local?.load_sync_state().ok()?;
    if cfg["provider"] != "WEBDAV" || !cfg["webDavUrl"].as_str()?.trim().starts_with("https://") {
        return None;
    }
    let (dav, remote) = crate::cloud_and_oauth::shared_webdav(&cfg, &secrets).ok()??;
    let mut params = params;
    let sync_key = configured_key_from_sync_state(&cfg, &secrets).await;
    if let Some(key) = sync_key.as_ref() {
        params["key"] = json!(key);
    }
    exchange(service, method, params, &dav, &remote, sync_key.as_deref()).await
}

async fn configured_key_from_sync_state(
    cfg: &Value,
    secrets: &crate::cloud_and_oauth::SyncSecrets,
) -> Option<String> {
    let endpoint = cfg["webDavUrl"].as_str()?.trim();
    if cfg["provider"] != "WEBDAV"
        || !endpoint.starts_with("https://")
        || secrets.webdav_password.is_empty()
    {
        return None;
    }
    let endpoint = endpoint.to_owned();
    let username = cfg["webDavUsername"]
        .as_str()
        .unwrap_or_default()
        .to_owned();
    let password = secrets.webdav_password.clone();
    tokio::task::spawn_blocking(move || derive_x_sync_key(&endpoint, &username, &password))
        .await
        .ok()
}

async fn exchange<T: XTransport>(
    service: &XService<T>,
    method: &str,
    mut params: Value,
    dav: &venire_sync_core::WebDavClient,
    remote: &str,
    derived_key: Option<&str>,
) -> Option<Value> {
    let dir = remote
        .rsplit_once('/')
        .map_or("", |(d, _)| d)
        .trim_matches('/');
    let root = if dir.is_empty() {
        "/ptilo-x".to_owned()
    } else {
        format!("/{dir}/ptilo-x")
    };
    let path = format!("{root}/session.v1.json");
    match method {
        "x.session.push" => {
            let envelope: EncryptedXSessionEnvelope =
                serde_json::from_value(params["envelope"].take()).ok()?;
            // Never upload arbitrary host JSON, even if a caller accidentally passes a browser export.
            XSessionBroker::new()
                .restore(envelope.clone(), params["key"].as_str()?)
                .ok()?;
            let data = serde_json::to_vec(&envelope).ok()?;
            dav.upload(&path, data, "application/json").await.ok()?;
        }
        "x.session.pull" => {
            let bytes = dav.download(&path).await.ok()??;
            if bytes.len() > 32768 {
                return None;
            }
            let envelope: EncryptedXSessionEnvelope = serde_json::from_slice(&bytes).ok()?;
            params["envelope"] = json!(envelope);
            let mut result = service.dispatch("x.session.sync", &params).await;
            if result["ok"] == true {
                result["data"]["envelope"] = params["envelope"].take();
                if let Some(key) = derived_key {
                    result["data"]["key"] = json!(key);
                }
            }
            return Some(result);
        }
        "x.session.removeRemote" => {
            let roots = ManagedRoots {
                sync_root: root,
                legacy_roots: Vec::new(),
            };
            dav.delete_many(&roots, vec![path]).await.ok()?;
        }
        _ => return None,
    }
    Some(json!({"ok":true,"data":{}}))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn x_sync_key_is_stable_and_scoped_to_webdav_identity() {
        let first = derive_x_sync_key("https://dav.example/Ptilo", "glow", "strong-passphrase");
        assert_eq!(
            first,
            derive_x_sync_key("https://dav.example/Ptilo", "glow", "strong-passphrase")
        );
        assert_ne!(
            first,
            derive_x_sync_key("https://other.example/Ptilo", "glow", "strong-passphrase")
        );
        assert_ne!(
            first,
            derive_x_sync_key("https://dav.example/Ptilo", "other", "strong-passphrase")
        );
        assert_ne!(
            first,
            derive_x_sync_key("https://dav.example/Ptilo", "glow", "other-passphrase")
        );
    }

    #[test]
    fn x_engine_dispatch_keeps_session_private() {
        let run = |method: &str, params: Value| -> Value {
            serde_json::from_str(&super::super::dispatch_json_string(
                method,
                &params.to_string(),
            ))
            .unwrap()
        };
        let resp = run(
            "x.session.importBrowserJson",
            json!({
                "key":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                "browserJson":json!([{"name":"auth_token","value":"fixture-token","domain":".x.com"},{"name":"ct0","value":"fixture-csrf","domain":".x.com"}]).to_string()
            }),
        );
        assert_eq!(resp["ok"], true);
        assert!(!resp.to_string().contains("fixture"));
        let p = json!({"targetId":"42","sessionRef":resp["data"]["sessionRef"]});
        assert_eq!(
            run("x.capabilities", p.clone())["data"]["authenticated"],
            true
        );
        assert_eq!(run("x.session.revoke", p.clone())["data"]["revoked"], true);
        assert_eq!(
            run("x.like", p)["error"]["code"],
            "X_AUTHENTICATION_REQUIRED"
        );
    }

    #[tokio::test]
    async fn local_session_rpc_uses_the_initialized_freya_ptilo_path() {
        let root = tempfile::tempdir().unwrap();
        let db = root.path().join("projects/ptilo/database/ptilo_rust.db");
        let engine = crate::VendorPixivService::with_db_path(&db).unwrap();
        let x = new_production_x_service();
        let session = json!({
            "key":"fixture-local-key",
            "envelope":{"version":1,"ciphertext":"fixture-sealed"}
        });
        let written = dispatch_for_local(
            Some(&engine.local),
            &x,
            "x.session.local.write",
            session.clone(),
        )
        .await;
        assert_eq!(written["ok"], true);
        let loaded =
            dispatch_for_local(Some(&engine.local), &x, "x.session.local.read", json!({})).await;
        assert_eq!(loaded["data"]["session"], session);
        assert_eq!(loaded["data"]["migrationChecked"], true);
        assert_eq!(
            dispatch_for_local(Some(&engine.local), &x, "x.session.local.delete", json!({})).await
                ["ok"],
            true
        );
    }
}

#[cfg(test)]
#[path = "x_sync_test.rs"]
mod sync_test;
