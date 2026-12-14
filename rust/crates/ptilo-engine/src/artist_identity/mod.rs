//! Unified artist identity across sites (ADR-0026 + cross-platform persistence).
//!
//! Framework-free: parses workspace IDs into `SourceHandle`s, extracts
//! multi-platform identities (`PlatformIdentity`) from creator links / artist
//! URLs / wiki bios / Pixiv profiles / post sources, fetches remote artist
//! records when available, and persists all collected platform IDs in SQLite
//! independently of follow state.

pub mod extract;
pub mod remote;
pub mod store;

use ptilo_contracts::PtiloError;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

pub const PAWCHIVE_FAMILY: &[&str] = &["pawchive", "pawarchive", "kemono", "coomer"];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum HandleKind {
    User,
    Creator,
    Tag,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case", tag = "type", content = "reason")]
pub enum LinkOrigin {
    Primary,
    Auto(String),
    Suggested(String),
    Manual,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SourceHandle {
    pub engine: String,
    pub kind: HandleKind,
    pub native_id: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub service: Option<String>,
    pub confidence: f32,
    pub link_origin: LinkOrigin,
}

impl SourceHandle {
    /// Stable key, e.g. `pixiv:123`, `kemono:fanbox:456`, `danbooru:tag:x`.
    pub fn key(&self) -> String {
        match (&self.kind, &self.service) {
            (HandleKind::Creator, Some(s)) => format!("{}:{s}:{}", self.engine, self.native_id),
            (HandleKind::Tag, _) => format!("{}:tag:{}", self.engine, self.native_id),
            _ => format!("{}:{}", self.engine, self.native_id),
        }
    }

    /// Workspace ID understood by the Flutter shell.
    pub fn workspace_id(&self) -> String {
        match (&self.kind, &self.service) {
            (HandleKind::User, _) if self.engine == "pixiv" => self.native_id.clone(),
            (HandleKind::Creator, Some(s)) => {
                format!("booru:{}:{s}:{}", self.engine, self.native_id)
            }
            _ => format!("booru:{}:{}", self.engine, self.native_id),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ArtistIdentity {
    pub identity_id: String,
    pub display_name: String,
    pub primary: SourceHandle,
    pub handles: Vec<SourceHandle>,
}

fn default_true() -> bool {
    true
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlatformIdentity {
    pub platform: String,
    #[serde(default)]
    pub service: String,
    pub native_id: String,
    pub handle_kind: String,
    #[serde(default)]
    pub workspace_id: String,
    #[serde(default)]
    pub profile_url: String,
    #[serde(default)]
    pub display_label: String,
    pub confidence: f32,
    pub link_origin: String,
    #[serde(default = "default_true")]
    pub is_active: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ArtistIdentityRecord {
    pub identity_id: String,
    pub display_name: String,
    pub primary: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub pixiv_user_id: Option<String>,
    pub bio: String,
    pub bio_markdown: String,
    pub avatar_url: String,
    pub banner_url: String,
    pub aliases: Vec<String>,
    pub raw_urls: Vec<String>,
    pub source_meta: Value,
    pub platform_ids: Vec<PlatformIdentity>,
    pub handles: Vec<Value>,
    pub fetched_from_remote: bool,
    pub updated_at: i64,
}

pub fn pixiv_uid_from_platform_ids(platforms: &[PlatformIdentity]) -> Option<String> {
    let best_active = platforms
        .iter()
        .filter(|p| {
            p.platform == "pixiv" && p.is_active && extract::is_ascii_positive_digits(&p.native_id)
        })
        .max_by(|a, b| a.confidence.total_cmp(&b.confidence));
    if let Some(p) = best_active {
        return Some(p.native_id.clone());
    }
    platforms
        .iter()
        .filter(|p| p.platform == "pixiv" && extract::is_ascii_positive_digits(&p.native_id))
        .max_by(|a, b| a.confidence.total_cmp(&b.confidence))
        .map(|p| p.native_id.clone())
}

fn primary(engine: &str, kind: HandleKind, id: &str, service: Option<&str>) -> SourceHandle {
    SourceHandle {
        engine: engine.to_ascii_lowercase(),
        kind,
        native_id: id.to_string(),
        service: service.map(str::to_string),
        confidence: 1.0,
        link_origin: LinkOrigin::Primary,
    }
}

/// Parses legacy workspace IDs: `artist:<uid>`, `<uid>`,
/// `booru:<engine>:<tag>`, `booru:<pawchive-family>:<service>:<id>`.
pub fn parse_workspace_id(raw: &str) -> Result<SourceHandle, PtiloError> {
    let raw = raw.trim();
    let bad = || PtiloError::InvalidArgument {
        message: format!("unrecognized artist workspace id: {raw}"),
    };
    let uid = raw.strip_prefix("artist:").unwrap_or(raw);
    if uid.parse::<u64>().map(|v| v > 0).unwrap_or(false) {
        return Ok(primary("pixiv", HandleKind::User, uid, None));
    }
    let rest = raw.strip_prefix("booru:").ok_or_else(bad)?;
    let mut parts = rest.splitn(2, ':');
    let engine = parts.next().filter(|s| !s.is_empty()).ok_or_else(bad)?;
    let tail = parts
        .next()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .ok_or_else(bad)?;
    if PAWCHIVE_FAMILY.contains(&engine.to_ascii_lowercase().as_str())
        && let Some((service, id)) = tail.split_once(':')
        && !service.is_empty()
        && !id.is_empty()
    {
        return Ok(primary(engine, HandleKind::Creator, id, Some(service)));
    }
    Ok(primary(engine, HandleKind::Tag, tail, None))
}

/// Extracts handles from URLs (creator_links / wiki URL lists).
pub fn handle_from_url(url: &str, reason: &str) -> Option<SourceHandle> {
    let u = url.trim().trim_end_matches('/');
    let path = u.split_once("://").map(|(_, p)| p).unwrap_or(u);
    let path = path.strip_prefix("www.").unwrap_or(path);
    let auto = |engine: &str, kind, id: &str, service: Option<&str>| SourceHandle {
        engine: engine.into(),
        kind,
        native_id: id.into(),
        service: service.map(str::to_string),
        confidence: 0.95,
        link_origin: LinkOrigin::Auto(reason.into()),
    };
    if let Some(rest) = path.strip_prefix("pixiv.net/") {
        let rest = rest.strip_prefix("en/").unwrap_or(rest);
        let id = rest
            .strip_prefix("users/")
            .or_else(|| rest.strip_prefix("member.php?id="))?;
        let id: String = id.chars().take_while(char::is_ascii_digit).collect();
        return (!id.is_empty()).then(|| auto("pixiv", HandleKind::User, &id, None));
    }
    if let Some(rest) = path.strip_prefix("fanbox.cc/@") {
        let id = rest.split('/').next()?;
        return (!id.is_empty()).then(|| auto("fanbox", HandleKind::User, id, None));
    }
    if let Some((sub, _)) = path.split_once(".fanbox.cc") {
        return (!sub.is_empty() && !sub.contains('/'))
            .then(|| auto("fanbox", HandleKind::User, sub, None));
    }
    for engine in PAWCHIVE_FAMILY {
        let host = path.split('/').next().unwrap_or("");
        if host.contains(engine) {
            let segs: Vec<&str> = path.split('/').collect();
            if segs.len() >= 4 && segs[2] == "user" {
                return Some(auto(engine, HandleKind::Creator, segs[3], Some(segs[1])));
            }
        }
    }
    None
}

/// Same-name match is only ever a suggestion (confidence < 0.5).
pub fn suggest_by_name(engine: &str, tag: &str) -> SourceHandle {
    SourceHandle {
        engine: engine.into(),
        kind: HandleKind::Tag,
        native_id: tag.into(),
        service: None,
        confidence: 0.42,
        link_origin: LinkOrigin::Suggested("same_name".into()),
    }
}

/// Builds an identity: primary + linked handles, deduped by key, highest
/// confidence kept, ordered by confidence.
pub fn resolve(
    workspace_id: &str,
    display_name: &str,
    link_urls: &[String],
    suggestions: &[SourceHandle],
) -> Result<ArtistIdentity, PtiloError> {
    let primary = parse_workspace_id(workspace_id)?;
    let mut handles: Vec<SourceHandle> = vec![primary.clone()];
    let mut push = |h: SourceHandle| {
        if let Some(e) = handles.iter_mut().find(|e| e.key() == h.key()) {
            if h.confidence > e.confidence {
                *e = h;
            }
        } else {
            handles.push(h);
        }
    };
    for url in link_urls {
        if let Some(h) = handle_from_url(url, "creator_links") {
            push(h);
        }
    }
    for s in suggestions {
        push(s.clone());
    }
    handles.sort_by(|a, b| b.confidence.total_cmp(&a.confidence));
    Ok(ArtistIdentity {
        identity_id: primary.key(),
        display_name: display_name.to_string(),
        primary,
        handles,
    })
}

/// Pure stateless `artist.resolve` fallback (kept for offline unit tests).
pub fn rpc_resolve(params: &Value) -> Result<Value, PtiloError> {
    let id = params
        .get("workspaceId")
        .or_else(|| params.get("artistId"))
        .and_then(Value::as_str)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "artist.resolve requires workspaceId".into(),
        })?;
    let name = params
        .get("displayName")
        .and_then(Value::as_str)
        .unwrap_or("");
    let links: Vec<String> = params
        .get("links")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(|v| v.as_str().or_else(|| v.get("url").and_then(Value::as_str)))
                .map(str::to_string)
                .collect()
        })
        .unwrap_or_default();
    let identity = resolve(id, name, &links, &[])?;
    let handles: Vec<Value> = identity
        .handles
        .iter()
        .map(|h| {
            let mut v = serde_json::to_value(h).unwrap_or(Value::Null);
            v["key"] = json!(h.key());
            v["workspaceId"] = json!(h.workspace_id());
            v
        })
        .collect();
    Ok(json!({
        "identityId": identity.identity_id,
        "displayName": identity.display_name,
        "primary": identity.primary.key(),
        "handles": handles,
    }))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_all_legacy_workspace_ids() {
        assert_eq!(parse_workspace_id("artist:123").unwrap().key(), "pixiv:123");
        assert_eq!(parse_workspace_id("123").unwrap().kind, HandleKind::User);
        let c = parse_workspace_id("booru:kemono:fanbox:456").unwrap();
        assert_eq!(c.kind, HandleKind::Creator);
        assert_eq!(c.key(), "kemono:fanbox:456");
        assert_eq!(c.workspace_id(), "booru:kemono:fanbox:456");
        let t = parse_workspace_id("booru:danbooru:alpha_owl").unwrap();
        assert_eq!(t.key(), "danbooru:tag:alpha_owl");
        assert!(parse_workspace_id("booru:").is_err());
        assert!(parse_workspace_id("nonsense").is_err());
    }

    #[test]
    fn extracts_handles_from_creator_links() {
        let p = handle_from_url("https://www.pixiv.net/en/users/123456", "x").unwrap();
        assert_eq!(p.key(), "pixiv:123456");
        assert!(p.confidence >= 0.9);
        assert_eq!(
            handle_from_url("https://fanbox.cc/@owl", "x")
                .unwrap()
                .key(),
            "fanbox:owl"
        );
        assert_eq!(
            handle_from_url("https://owl.fanbox.cc/", "x")
                .unwrap()
                .key(),
            "fanbox:owl"
        );
        let k = handle_from_url("https://kemono.su/patreon/user/789", "x").unwrap();
        assert_eq!(k.key(), "kemono:patreon:789");
        assert!(handle_from_url("https://x.com/owl", "x").is_none());
    }

    #[test]
    fn resolve_dedups_and_keeps_suggestions_low() {
        let links = vec![
            "https://pixiv.net/users/123".to_string(),
            "https://www.pixiv.net/users/123/".to_string(),
        ];
        let id = resolve(
            "booru:kemono:fanbox:456",
            "owl",
            &links,
            &[suggest_by_name("e621", "owl")],
        )
        .unwrap();
        assert_eq!(id.identity_id, "kemono:fanbox:456");
        assert_eq!(id.handles.len(), 3);
        assert_eq!(id.handles[0].link_origin, LinkOrigin::Primary);
        let sug = id.handles.iter().find(|h| h.engine == "e621").unwrap();
        assert!(sug.confidence < 0.5);
    }

    #[test]
    fn rpc_resolve_returns_workspace_ids() {
        let out = rpc_resolve(&json!({
            "workspaceId": "booru:kemono:fanbox:456",
            "links": [{"url": "https://pixiv.net/users/9"}]
        }))
        .unwrap();
        let ids: Vec<&str> = out["handles"]
            .as_array()
            .unwrap()
            .iter()
            .map(|h| h["workspaceId"].as_str().unwrap())
            .collect();
        assert!(ids.contains(&"9"));
        assert!(rpc_resolve(&json!({})).is_err());
    }
}
