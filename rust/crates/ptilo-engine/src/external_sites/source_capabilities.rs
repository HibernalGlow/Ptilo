//! `source.capabilities` RPC: one unified capability registry for Pixiv, the
//! creator-archive family (pawchive / kemono / coomer, per service) and every
//! registered booru engine (design D1 in `docs/design/external-sites-pixiv-parity.md`).
//!
//! Per-site flags that already exist in `site_capabilities_json`
//! (autocomplete / popular / notes / comments / related) are read back from it
//! instead of being duplicated; only the dimensions it does not carry are
//! derived here from the engine family.

use std::collections::HashSet;

use ptilo_contracts::PtiloError;
use serde::Serialize;
use serde_json::{Value, json};

use super::ExternalSiteEngine;
use super::capabilities_and_discovery::site_capabilities_json;

/// Services exposed by the Kemono-style archives (pawchive mirrors the same
/// service namespace). Static: the archives do not publish this list over API.
const KEMONO_SERVICES: &[&str] = &[
    "patreon",
    "fanbox",
    "discord",
    "fantia",
    "afdian",
    "boosty",
    "gumroad",
    "subscribestar",
    "dlsite",
];
const COOMER_SERVICES: &[&str] = &["onlyfans", "fansly", "candfans"];

/// Registered engines that have no entry in `booru_preset_sites()`; each gets a
/// default source so every `ExternalSiteEngine` variant is reachable.
const EXTRA_ENGINE_SOURCES: &[(&str, &str)] = &[
    ("zerochan", "Zerochan"),
    ("sankaku", "Sankaku"),
    ("philomena", "Derpibooru"),
    ("szurubooru", "Szurubooru"),
    ("hydrus", "Hydrus"),
    ("shimmie2", "Shimmie2"),
    ("eshuushuu", "E-Shuushuu"),
    ("nozomi", "Nozomi"),
    ("hybooru", "Hybooru"),
    ("rule34us", "Rule34.us"),
    ("paheal", "Rule34 Paheal"),
    ("arena", "Are.na"),
    ("fapello", "Fapello"),
];

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct ArtistPageCaps {
    pub works: bool,
    pub tags: bool,
    pub links: bool,
    pub announcements: bool,
}

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct BookmarkCaps {
    pub local: bool,
    pub remote_sync: bool,
}

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct DownloadCaps {
    pub referer: bool,
    pub needs_cookie: bool,
    pub original_quality: bool,
}

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct SourceCapabilities {
    pub source_id: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub service: Option<String>,
    pub engine: String,
    pub display_name: String,
    pub search: bool,
    pub autocomplete: bool,
    pub popular: bool,
    pub detail: bool,
    pub comments: bool,
    pub notes: bool,
    pub related: bool,
    pub wiki: bool,
    pub artist_page: ArtistPageCaps,
    pub bookmark: BookmarkCaps,
    pub account_login: bool,
    pub download: DownloadCaps,
    pub rating_filter: bool,
    pub blacklist: bool,
    /// `"page"` or `"cursor"`.
    pub pagination: String,
}

fn pixiv_capabilities() -> SourceCapabilities {
    SourceCapabilities {
        source_id: "pixiv".into(),
        service: None,
        engine: "pixiv".into(),
        display_name: "Pixiv".into(),
        search: true,
        autocomplete: true,
        popular: true,
        detail: true,
        comments: true,
        notes: false,
        related: true,
        wiki: false,
        artist_page: ArtistPageCaps {
            works: true,
            tags: false,
            links: false,
            announcements: false,
        },
        bookmark: BookmarkCaps {
            local: true,
            remote_sync: true,
        },
        account_login: true,
        download: DownloadCaps {
            referer: true,
            needs_cookie: false,
            original_quality: true,
        },
        rating_filter: true,
        blacklist: true,
        pagination: "cursor".into(),
    }
}

fn engine_label(engine: ExternalSiteEngine) -> String {
    serde_json::to_value(engine)
        .ok()
        .and_then(|v| v.as_str().map(str::to_string))
        .unwrap_or_default()
}

fn external_capabilities(
    engine: ExternalSiteEngine,
    source_id: &str,
    display_name: &str,
    service: Option<&str>,
) -> SourceCapabilities {
    use ExternalSiteEngine as E;
    let caps = site_capabilities_json(engine, source_id);
    let flag = |key: &str| caps.get(key).and_then(Value::as_bool).unwrap_or(false);
    let creator_archive = matches!(engine, E::Pawchive | E::CreatorArchive);
    SourceCapabilities {
        source_id: source_id.to_string(),
        service: service.map(str::to_string),
        engine: engine_label(engine),
        display_name: display_name.to_string(),
        search: true,
        autocomplete: flag("supportsAutocomplete"),
        popular: flag("supportsPopular"),
        detail: true,
        comments: flag("supportsComments"),
        notes: flag("supportsNotes"),
        related: flag("supportsRelated"),
        // commentary_and_wiki.rs only implements wiki for these engines.
        wiki: matches!(engine, E::Danbooru | E::E621 | E::Moebooru),
        // Creator archives expose all four `pawchive.creator_*` sub-resources;
        // booru artist pages are tag-driven works lists (`artist.works`).
        artist_page: ArtistPageCaps {
            works: true,
            tags: creator_archive,
            links: creator_archive,
            announcements: creator_archive,
        },
        // Remote favorite sync is implemented in remote_actions.rs for these engines.
        bookmark: BookmarkCaps {
            local: true,
            remote_sync: matches!(
                engine,
                E::Danbooru | E::E621 | E::Pawchive | E::CreatorArchive
            ),
        },
        account_login: matches!(
            engine,
            E::Danbooru
                | E::Moebooru
                | E::Gelbooru
                | E::E621
                | E::Wallhaven
                | E::Sankaku
                | E::Philomena
                | E::Szurubooru
        ),
        download: DownloadCaps {
            referer: true,
            // pawchive.rs is the only family that forwards a Cookie header.
            needs_cookie: creator_archive,
            original_quality: true,
        },
        rating_filter: true,
        blacklist: true,
        pagination: if matches!(engine, E::Wallhaven) {
            "cursor"
        } else {
            "page"
        }
        .into(),
    }
}

fn creator_services(source_id: &str) -> &'static [&'static str] {
    match source_id.trim().to_ascii_lowercase().as_str() {
        "pawchive" | "kemono" => KEMONO_SERVICES,
        "coomer" => COOMER_SERVICES,
        _ => &[],
    }
}

/// Builds the full registry: Pixiv, preset sources (plus one entry per creator
/// service), then any engine not yet represented.
pub fn source_capability_registry() -> Vec<SourceCapabilities> {
    let mut out = vec![pixiv_capabilities()];
    let mut seen: HashSet<ExternalSiteEngine> = HashSet::new();
    if let Value::Array(presets) = crate::workspace_and_query::booru_preset_sites() {
        for item in &presets {
            let Some(id) = item.get("id").and_then(Value::as_str) else {
                continue;
            };
            let Ok(engine) = ExternalSiteEngine::parse(id) else {
                continue;
            };
            let name = item
                .get("displayName")
                .and_then(Value::as_str)
                .unwrap_or(id);
            seen.insert(engine);
            out.push(external_capabilities(engine, id, name, None));
            for svc in creator_services(id) {
                let label = format!("{name} · {svc}");
                out.push(external_capabilities(engine, id, &label, Some(svc)));
            }
        }
    }
    for (id, name) in EXTRA_ENGINE_SOURCES {
        if let Ok(engine) = ExternalSiteEngine::parse(id)
            && !seen.contains(&engine)
        {
            seen.insert(engine);
            out.push(external_capabilities(engine, id, name, None));
        }
    }
    out
}

fn normalize_id(raw: &str) -> String {
    raw.trim()
        .to_ascii_lowercase()
        .trim_start_matches("booru.")
        .trim_start_matches("prisma.")
        .to_string()
}

/// `source.capabilities` — optional `sourceId` (with or without the `booru.`
/// prefix) and optional `service` narrow the result; no params returns all.
pub fn rpc_source_capabilities(params: &Value) -> Result<Value, PtiloError> {
    let registry = source_capability_registry();
    let wanted = params
        .get("sourceId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(normalize_id);
    let service = params
        .get("service")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty());
    let items: Vec<&SourceCapabilities> = registry
        .iter()
        .filter(|c| match &wanted {
            Some(w) => normalize_id(&c.source_id) == *w,
            None => true,
        })
        .filter(|c| match service {
            Some(s) => c
                .service
                .as_deref()
                .is_some_and(|x| x.eq_ignore_ascii_case(s)),
            None => true,
        })
        .collect();
    if items.is_empty() && (wanted.is_some() || service.is_some()) {
        return Err(PtiloError::InvalidArgument {
            message: format!(
                "unknown source capabilities: sourceId={:?} service={:?}",
                wanted, service
            ),
        });
    }
    let encoded = serde_json::to_value(&items).map_err(|e| PtiloError::Internal {
        message: format!("serialize source capabilities failed: {e}"),
    })?;
    Ok(json!({ "items": encoded, "count": items.len() }))
}

#[cfg(test)]
mod tests {
    use super::*;
    use ExternalSiteEngine as E;

    fn find<'a>(
        reg: &'a [SourceCapabilities],
        id: &str,
        svc: Option<&str>,
    ) -> &'a SourceCapabilities {
        reg.iter()
            .find(|c| c.source_id == id && c.service.as_deref() == svc)
            .unwrap_or_else(|| panic!("missing {id} {svc:?}"))
    }

    #[test]
    fn registry_covers_pixiv_and_every_engine() {
        let reg = source_capability_registry();
        assert_eq!(reg[0].source_id, "pixiv");
        let all = [
            E::Danbooru,
            E::Moebooru,
            E::Gelbooru,
            E::E621,
            E::Wallhaven,
            E::AnimePictures,
            E::Pawchive,
            E::CreatorArchive,
            E::Zerochan,
            E::Sankaku,
            E::Philomena,
            E::Szurubooru,
            E::Hydrus,
            E::Shimmie2,
            E::Eshuushuu,
            E::Nozomi,
            E::Hybooru,
            E::Rule34Us,
            E::Paheal,
            E::Arena,
            E::Fapello,
        ];
        for engine in all {
            let label = engine_label(engine);
            assert!(
                reg.iter().any(|c| c.engine == label),
                "engine {label} not covered"
            );
        }
    }

    #[test]
    fn registry_has_no_duplicate_source_service_pairs() {
        let reg = source_capability_registry();
        let mut keys = HashSet::new();
        for c in &reg {
            assert!(
                keys.insert((c.source_id.clone(), c.service.clone())),
                "dup {}",
                c.source_id
            );
        }
    }

    #[test]
    fn creator_archive_services_are_enumerated() {
        let reg = source_capability_registry();
        for svc in ["fanbox", "patreon"] {
            let c = find(&reg, "pawchive", Some(svc));
            assert_eq!(c.engine, "pawchive");
            assert!(
                c.artist_page.works
                    && c.artist_page.tags
                    && c.artist_page.links
                    && c.artist_page.announcements
            );
            assert!(c.bookmark.remote_sync && c.bookmark.local);
            assert!(c.download.needs_cookie);
            assert!(!c.autocomplete);
            assert!(c.comments);
        }
        assert!(find(&reg, "coomer", Some("onlyfans")).service.is_some());
        assert!(
            reg.iter()
                .any(|c| c.source_id == "kemono" && c.service.is_none())
        );
    }

    #[test]
    fn booru_flags_come_from_existing_capability_matrix() {
        let reg = source_capability_registry();
        let dan = find(&reg, "booru.danbooru", None);
        assert!(dan.autocomplete && dan.popular && dan.notes && dan.comments && dan.related);
        assert!(dan.wiki && dan.account_login);
        assert_eq!(dan.pagination, "page");
        assert!(dan.bookmark.remote_sync && dan.bookmark.local);
        let e621 = find(&reg, "booru.e621", None);
        assert!(e621.bookmark.remote_sync && e621.bookmark.local);
        let gel = find(&reg, "booru.gelbooru", None);
        assert!(!gel.bookmark.remote_sync && gel.bookmark.local);
        assert!(!gel.popular && !gel.notes && !gel.comments && !gel.wiki);
        assert_eq!(find(&reg, "booru.wallhaven", None).pagination, "cursor");
        assert!(!find(&reg, "booru.wallhaven", None).autocomplete);
    }

    #[test]
    fn pixiv_is_registered_in_the_same_shape() {
        let v = serde_json::to_value(pixiv_capabilities()).unwrap();
        assert_eq!(v["sourceId"], "pixiv");
        assert_eq!(v["artistPage"]["works"], true);
        assert_eq!(v["bookmark"]["remoteSync"], true);
        assert_eq!(v["download"]["originalQuality"], true);
        assert!(v.get("service").is_none());
    }

    #[test]
    fn rpc_filters_by_source_id_prefix_and_service() {
        let all = rpc_source_capabilities(&json!({})).unwrap();
        assert_eq!(
            all["count"].as_u64().unwrap() as usize,
            source_capability_registry().len()
        );
        for raw in ["booru.gelbooru", "gelbooru", " Gelbooru "] {
            let one = rpc_source_capabilities(&json!({ "sourceId": raw })).unwrap();
            assert_eq!(one["count"], 1);
            assert_eq!(one["items"][0]["sourceId"], "booru.gelbooru");
        }
        let svc = rpc_source_capabilities(&json!({ "sourceId": "pawchive", "service": "FANBOX" }))
            .unwrap();
        assert_eq!(svc["count"], 1);
        assert_eq!(svc["items"][0]["service"], "fanbox");
        assert!(rpc_source_capabilities(&json!({ "sourceId": "nope" })).is_err());
    }
}
