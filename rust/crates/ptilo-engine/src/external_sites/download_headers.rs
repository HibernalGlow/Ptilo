//! `DownloadHeaderPolicy`: derives Referer / Cookie / User-Agent for a media
//! download from its source (design D3). Sessions come from `booru.session.*`
//! (which also stores the pawchive cookie); explicitly passed values always win.

use rusqlite::Connection;

use super::ExternalSiteEngine;
use super::bulk_and_challenge::{StoredSiteSession, load_site_session};

const PIXIV_REFERER: &str = "https://www.pixiv.net/";

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct DownloadHeaderPolicy {
    pub referer: Option<String>,
    pub cookie: Option<String>,
    pub user_agent: Option<String>,
}

fn non_blank(v: Option<&str>) -> Option<String> {
    v.map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
}

fn host_of(url: &str) -> Option<String> {
    let rest = url.split_once("://")?.1;
    let authority = rest.split(['/', '?', '#']).next()?;
    let authority = authority.rsplit('@').next()?;
    let host = authority.split(':').next()?.trim();
    if host.is_empty() {
        None
    } else {
        Some(host.to_ascii_lowercase())
    }
}

fn origin_of(url: &str) -> Option<String> {
    let (scheme, rest) = url.split_once("://")?;
    let authority = rest.split(['/', '?', '#']).next()?;
    if authority.is_empty() {
        None
    } else {
        Some(format!("{scheme}://{authority}"))
    }
}

fn registrable(host: &str) -> String {
    let labels: Vec<&str> = host.split('.').collect();
    if labels.len() <= 2 {
        host.to_string()
    } else {
        labels[labels.len() - 2..].join(".")
    }
}

/// Same site = same host or same last-two-label domain (CDN sub-hosts).
fn same_site(a: &str, b: &str) -> bool {
    a == b || registrable(a) == registrable(b)
}

impl DownloadHeaderPolicy {
    /// Referer derived from the source alone (no session). An empty `source_id`
    /// derives nothing; a source whose engine is unknown falls back to the
    /// media URL's own origin.
    pub fn for_source(source_id: &str, url: &str) -> Self {
        let sid = source_id.trim();
        if sid.is_empty() {
            return Self::default();
        }
        let referer = if sid.eq_ignore_ascii_case("pixiv") {
            Some(PIXIV_REFERER.to_string())
        } else {
            match ExternalSiteEngine::parse(sid) {
                Ok(engine) => Some(format!(
                    "{}/",
                    engine.default_base_url(sid).trim_end_matches('/')
                )),
                Err(_) => origin_of(url).map(|o| format!("{o}/")),
            }
        };
        Self {
            referer,
            cookie: None,
            user_agent: None,
        }
    }

    /// Adds the stored session (referer, user agent, cookie). Expired sessions
    /// are ignored. The cookie is only attached when the media URL is on the
    /// same site as the source base URL or the session referer, so a cleared
    /// Cloudflare cookie is never sent to unrelated hosts.
    pub fn for_source_with_session(
        source_id: &str,
        url: &str,
        session: Option<&StoredSiteSession>,
        now_ms: i64,
    ) -> Self {
        let mut policy = Self::for_source(source_id, url);
        let Some(sess) = session else {
            return policy;
        };
        if sess.expires_at_ms.is_some_and(|exp| exp <= now_ms) {
            return policy;
        }
        let mut site_hosts: Vec<String> = Vec::new();
        if let Some(h) = policy.referer.as_deref().and_then(host_of) {
            site_hosts.push(h);
        }
        let sess_referer = sess.referer.trim();
        if !sess_referer.is_empty() {
            if let Some(h) = host_of(sess_referer) {
                site_hosts.push(h);
            }
            policy.referer = Some(sess_referer.to_string());
        }
        policy.user_agent = non_blank(Some(&sess.user_agent));
        let cookie = sess.cookie.trim();
        if !cookie.is_empty()
            && let Some(url_host) = host_of(url)
            && site_hosts.iter().any(|h| same_site(&url_host, h))
        {
            policy.cookie = Some(cookie.to_string());
        }
        policy
    }

    /// Loads the stored session for `source_id` from SQLite, then derives.
    pub fn for_source_in(conn: &Connection, source_id: &str, url: &str, now_ms: i64) -> Self {
        let session = if source_id.trim().is_empty() {
            None
        } else {
            load_site_session(conn, source_id).ok().flatten()
        };
        Self::for_source_with_session(source_id, url, session.as_ref(), now_ms)
    }

    /// Explicit, non-blank caller values take priority over derived ones.
    pub fn merge_explicit(
        mut self,
        referer: Option<&str>,
        cookie: Option<&str>,
        user_agent: Option<&str>,
    ) -> Self {
        if let Some(v) = non_blank(referer) {
            self.referer = Some(v);
        }
        if let Some(v) = non_blank(cookie) {
            self.cookie = Some(v);
        }
        if let Some(v) = non_blank(user_agent) {
            self.user_agent = Some(v);
        }
        self
    }

    /// One-shot used by the download call sites: derive from source + session,
    /// then let explicitly passed parameters override.
    #[allow(clippy::too_many_arguments)]
    pub fn resolve(
        source_id: &str,
        url: &str,
        session: Option<&StoredSiteSession>,
        now_ms: i64,
        explicit_referer: Option<&str>,
        explicit_cookie: Option<&str>,
        explicit_user_agent: Option<&str>,
    ) -> Self {
        Self::for_source_with_session(source_id, url, session, now_ms).merge_explicit(
            explicit_referer,
            explicit_cookie,
            explicit_user_agent,
        )
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::external_sites::bulk_and_challenge::save_site_session;
    use serde_json::json;

    fn session(cookie: &str, referer: &str, expires: Option<i64>) -> StoredSiteSession {
        StoredSiteSession {
            source_id: "kemono".into(),
            cookie: cookie.into(),
            user_agent: "UA/1".into(),
            referer: referer.into(),
            clearance_cookies: vec![],
            challenge_cleared: true,
            updated_at_ms: 0,
            expires_at_ms: expires,
        }
    }

    #[test]
    fn referer_is_derived_per_source() {
        let px = DownloadHeaderPolicy::for_source("pixiv", "https://i.pximg.net/a.png");
        assert_eq!(px.referer.as_deref(), Some("https://www.pixiv.net/"));
        let kemono = DownloadHeaderPolicy::for_source("kemono", "https://n1.kemono.cr/data/a.jpg");
        assert_eq!(kemono.referer.as_deref(), Some("https://kemono.cr/"));
        let dan = DownloadHeaderPolicy::for_source("booru.danbooru", "https://cdn.donmai.us/a.jpg");
        assert_eq!(dan.referer.as_deref(), Some("https://danbooru.donmai.us/"));
        assert!(kemono.cookie.is_none() && kemono.user_agent.is_none());
    }

    #[test]
    fn unknown_source_falls_back_to_media_origin_and_empty_source_derives_nothing() {
        let unk =
            DownloadHeaderPolicy::for_source("custom_site", "https://img.example.org/p/1.png?x=1");
        assert_eq!(unk.referer.as_deref(), Some("https://img.example.org/"));
        assert_eq!(
            DownloadHeaderPolicy::for_source("  ", "https://img.example.org/1.png"),
            DownloadHeaderPolicy::default()
        );
    }

    #[test]
    fn session_cookie_is_attached_only_on_same_site() {
        let s = session("cf_clearance=abc", "https://kemono.cr/", None);
        let ok = DownloadHeaderPolicy::for_source_with_session(
            "kemono",
            "https://n2.kemono.cr/data/a.jpg",
            Some(&s),
            1,
        );
        assert_eq!(ok.cookie.as_deref(), Some("cf_clearance=abc"));
        assert_eq!(ok.user_agent.as_deref(), Some("UA/1"));
        assert_eq!(ok.referer.as_deref(), Some("https://kemono.cr/"));
        let foreign = DownloadHeaderPolicy::for_source_with_session(
            "kemono",
            "https://evil.example.com/a.jpg",
            Some(&s),
            1,
        );
        assert!(foreign.cookie.is_none());
        assert_eq!(foreign.referer.as_deref(), Some("https://kemono.cr/"));
    }

    #[test]
    fn expired_session_is_ignored() {
        let s = session("cf_clearance=abc", "https://other.example/", Some(100));
        let p = DownloadHeaderPolicy::for_source_with_session(
            "kemono",
            "https://kemono.cr/a.jpg",
            Some(&s),
            100,
        );
        assert!(p.cookie.is_none() && p.user_agent.is_none());
        assert_eq!(p.referer.as_deref(), Some("https://kemono.cr/"));
    }

    #[test]
    fn explicit_parameters_win_over_derived_values() {
        let s = session("cf_clearance=abc", "https://kemono.cr/", None);
        let p = DownloadHeaderPolicy::resolve(
            "kemono",
            "https://kemono.cr/a.jpg",
            Some(&s),
            1,
            Some("https://explicit.example/"),
            Some("k=v"),
            Some("UA/explicit"),
        );
        assert_eq!(p.referer.as_deref(), Some("https://explicit.example/"));
        assert_eq!(p.cookie.as_deref(), Some("k=v"));
        assert_eq!(p.user_agent.as_deref(), Some("UA/explicit"));
        let blank = DownloadHeaderPolicy::resolve(
            "kemono",
            "https://kemono.cr/a.jpg",
            Some(&s),
            1,
            Some("  "),
            Some(""),
            None,
        );
        assert_eq!(blank.cookie.as_deref(), Some("cf_clearance=abc"));
        assert_eq!(blank.referer.as_deref(), Some("https://kemono.cr/"));
    }

    #[test]
    fn for_source_in_reads_the_persisted_booru_session() {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute(
            "CREATE TABLE ptilo_settings_kv (key TEXT PRIMARY KEY, value TEXT NOT NULL, updatedAt INTEGER NOT NULL DEFAULT 0);",
            [],
        )
        .unwrap();
        save_site_session(
            &conn,
            &json!({ "sourceId": "pawchive", "cookie": "session=s1", "referer": "https://pawchive.pw/", "userAgent": "UA/p" }),
            10,
        )
        .unwrap();
        let p = DownloadHeaderPolicy::for_source_in(
            &conn,
            "Pawchive",
            "https://data.pawchive.pw/x.png",
            20,
        );
        assert_eq!(p.cookie.as_deref(), Some("session=s1"));
        assert_eq!(p.user_agent.as_deref(), Some("UA/p"));
        assert_eq!(p.referer.as_deref(), Some("https://pawchive.pw/"));
        let none = DownloadHeaderPolicy::for_source_in(
            &conn,
            "danbooru",
            "https://cdn.donmai.us/a.jpg",
            20,
        );
        assert!(none.cookie.is_none());
    }
}
