//! X uses the same generated JSON dispatch as translations. Keep it independent
//! of the Pixiv database until an explicit WebDAV operation needs sync settings.
use base64::Engine;
use ring::{digest, pbkdf2};
use serde_json::{Value, json};
use std::num::NonZeroU32;
use std::sync::OnceLock;
use venire_social_core::{
    EncryptedXSessionEnvelope, XSessionBroker, XTransportError,
    rpc::{XService, error_payload},
};
use venire_sync_core::ManagedRoots;

static X: OnceLock<XService> = OnceLock::new();

pub(super) async fn dispatch(method: &str, params: Value) -> Value {
    let service = X.get_or_init(XService::default);
    if method == "x.session.importBrowserJson" {
        match configured_x_key().await {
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
        return remote(service, method, params)
            .await
            .unwrap_or_else(|| error_payload(XTransportError::SyncFailed));
    }
    service.dispatch(method, &params).await
}

async fn configured_x_key() -> Result<Option<String>, XTransportError> {
    let (cfg, secrets, _) = super::service()
        .map_err(|_| XTransportError::SyncFailed)?
        .local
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

async fn remote(service: &XService, method: &str, params: Value) -> Option<Value> {
    let (cfg, secrets, _) = super::service().ok()?.local.load_sync_state().ok()?;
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

async fn exchange(
    service: &XService,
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
}

#[cfg(test)]
#[path = "x_sync_test.rs"]
mod sync_test;
