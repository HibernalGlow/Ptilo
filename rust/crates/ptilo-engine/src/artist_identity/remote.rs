//! Remote external artist profile & wiki fetchers and pure JSON parsers.

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::{HandleKind, SourceHandle};
use crate::external_sites::{
    ExternalSiteCredentials, ExternalSiteEngine, blacklist_and_dtext, build_http_client,
    commentary_and_wiki::{self, ExternalWikiPage},
    pawchive,
};

const ENGINE_UA: &str = "Venire-Ptilo-Rust/1.0 (BooruFlow+Prisma+Boorusama)";

#[derive(Debug, Clone, Default)]
pub struct ExternalArtistRemoteProfile {
    pub display_name: Option<String>,
    pub bio: String,
    pub bio_markdown: String,
    pub avatar_url: Option<String>,
    pub banner_url: Option<String>,
    pub aliases: Vec<String>,
    /// `(url, is_active)` pairs from artist URL lists.
    pub urls: Vec<(String, bool)>,
    pub creator_links_json: Option<Value>,
    pub source_meta: Value,
}

fn push_unique(vec: &mut Vec<String>, candidate: &str) {
    let trimmed = candidate.trim();
    if !trimmed.is_empty() && !vec.iter().any(|existing| existing == trimmed) {
        vec.push(trimmed.to_string());
    }
}

fn pick_matching_entry<'a>(raw: &'a Value, target_name: &str) -> Option<&'a Value> {
    if let Some(arr) = raw.as_array() {
        let target = target_name.trim();
        if !target.is_empty()
            && let Some(exact) = arr.iter().find(|item| {
                item.get("name")
                    .and_then(Value::as_str)
                    .is_some_and(|n| n.eq_ignore_ascii_case(target))
            })
        {
            return Some(exact);
        }
        return arr.first();
    }
    raw.is_object().then_some(raw)
}

fn extract_other_names(entry: &Value) -> Vec<String> {
    let mut aliases = Vec::new();
    if let Some(arr) = entry.get("other_names").and_then(Value::as_array) {
        for v in arr {
            if let Some(s) = v.as_str() {
                push_unique(&mut aliases, s);
            }
        }
    } else if let Some(s) = entry.get("other_names_string").and_then(Value::as_str) {
        for part in s.split_whitespace() {
            push_unique(&mut aliases, part);
        }
    }
    aliases
}

fn extract_artist_urls_field(entry: &Value) -> Vec<(String, bool)> {
    let mut out = Vec::new();
    let Some(arr) = entry.get("urls").and_then(Value::as_array) else {
        return out;
    };
    for item in arr {
        if let Some(s) = item.as_str() {
            let trimmed = s.trim();
            if !trimmed.is_empty() {
                out.push((trimmed.to_string(), true));
            }
        } else if let Some(obj) = item.as_object()
            && let Some(url) = obj.get("url").and_then(Value::as_str)
        {
            let trimmed = url.trim();
            if !trimmed.is_empty() {
                let active = obj
                    .get("is_active")
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                out.push((trimmed.to_string(), active));
            }
        }
    }
    out
}

pub fn parse_danbooru_artist_json(
    raw: &Value,
    target_name: &str,
) -> Option<ExternalArtistRemoteProfile> {
    let entry = pick_matching_entry(raw, target_name)?;
    let name = entry
        .get("name")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string);
    let aliases = extract_other_names(entry);
    let urls = extract_artist_urls_field(entry);
    let artist_id = entry.get("id").and_then(Value::as_i64);
    let is_banned = entry
        .get("is_banned")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let is_deleted = entry
        .get("is_deleted")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let group_name = entry
        .get("group_name")
        .and_then(Value::as_str)
        .unwrap_or_default();
    Some(ExternalArtistRemoteProfile {
        display_name: name,
        bio: String::new(),
        bio_markdown: String::new(),
        avatar_url: None,
        banner_url: None,
        aliases,
        urls,
        creator_links_json: None,
        source_meta: json!({
            "artistRecordId": artist_id,
            "isBanned": is_banned,
            "isDeleted": is_deleted,
            "groupName": group_name,
        }),
    })
}

pub fn parse_e621_artist_json(
    raw: &Value,
    target_name: &str,
) -> Option<ExternalArtistRemoteProfile> {
    let entry = pick_matching_entry(raw, target_name)?;
    let name = entry
        .get("name")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string);
    let aliases = extract_other_names(entry);
    let urls = extract_artist_urls_field(entry);
    let notes = entry
        .get("notes")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim()
        .to_string();
    let bio_markdown = if notes.is_empty() {
        String::new()
    } else {
        blacklist_and_dtext::parse_dtext_to_markdown(&notes, Some("https://e621.net"))
    };
    Some(ExternalArtistRemoteProfile {
        display_name: name,
        bio: notes,
        bio_markdown,
        avatar_url: None,
        banner_url: None,
        aliases,
        urls,
        creator_links_json: None,
        source_meta: json!({
            "artistRecordId": entry.get("id").and_then(Value::as_i64),
            "linkedUserId": entry.get("linked_user_id").and_then(Value::as_i64),
        }),
    })
}

pub fn parse_moebooru_artist_json(
    raw: &Value,
    target_name: &str,
) -> Option<ExternalArtistRemoteProfile> {
    let entry = pick_matching_entry(raw, target_name)?;
    let name = entry
        .get("name")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string);
    let aliases = extract_other_names(entry);
    let urls = extract_artist_urls_field(entry);
    Some(ExternalArtistRemoteProfile {
        display_name: name,
        bio: String::new(),
        bio_markdown: String::new(),
        avatar_url: None,
        banner_url: None,
        aliases,
        urls,
        creator_links_json: None,
        source_meta: json!({
            "artistRecordId": entry.get("id").and_then(Value::as_i64),
            "aliasId": entry.get("alias_id").and_then(Value::as_i64),
        }),
    })
}

pub fn parse_pawchive_creator_profile_json(
    base_url: &str,
    service: &str,
    creator_id: &str,
    profile_val: &Value,
    links_val: &Value,
) -> ExternalArtistRemoteProfile {
    let base = base_url.trim_end_matches('/');
    let profile = profile_val.get("profile").unwrap_or(profile_val);
    let obj = profile.as_object();
    let display_name = obj
        .and_then(|m| {
            m.get("name")
                .or_else(|| m.get("display_name"))
                .or_else(|| m.get("username"))
                .and_then(Value::as_str)
        })
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string);
    let bio = obj
        .and_then(|m| {
            m.get("bio")
                .or_else(|| m.get("description"))
                .or_else(|| m.get("about"))
                .and_then(Value::as_str)
        })
        .unwrap_or_default()
        .trim()
        .to_string();
    let mut urls = Vec::new();
    let creator_page = format!("{base}/{service}/user/{creator_id}");
    if base.starts_with("http") {
        urls.push((creator_page, true));
    }
    let has_links = links_val.as_array().is_some_and(|a| !a.is_empty())
        || links_val
            .get("items")
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty());
    let avatar_url = if base.starts_with("http") {
        Some(format!("{base}/icons/{service}/{creator_id}"))
    } else {
        None
    };
    let banner_url = if base.starts_with("http") {
        Some(format!("{base}/banners/{service}/{creator_id}"))
    } else {
        None
    };
    ExternalArtistRemoteProfile {
        display_name,
        bio,
        bio_markdown: String::new(),
        avatar_url,
        banner_url,
        aliases: Vec::new(),
        urls,
        creator_links_json: has_links.then(|| links_val.clone()),
        source_meta: json!({
            "service": service,
            "creatorId": creator_id,
            "indexed": obj.and_then(|m| m.get("indexed")).cloned().unwrap_or(Value::Null),
            "updated": obj.and_then(|m| m.get("updated")).cloned().unwrap_or(Value::Null),
            "publicId": obj.and_then(|m| m.get("public_id")).cloned().unwrap_or(Value::Null),
        }),
    }
}

fn merge_wiki_into_profile(
    profile: Option<ExternalArtistRemoteProfile>,
    wiki: Option<ExternalWikiPage>,
    base_url: &str,
) -> Option<ExternalArtistRemoteProfile> {
    match (profile, wiki) {
        (None, None) => None,
        (Some(mut p), Some(w)) => {
            if p.bio.is_empty() && !w.body.trim().is_empty() {
                p.bio = w.body.trim().to_string();
            }
            if p.bio_markdown.is_empty() && !w.markdown_body.trim().is_empty() {
                p.bio_markdown = w.markdown_body.trim().to_string();
            }
            for alias in w.other_names {
                push_unique(&mut p.aliases, &alias);
            }
            if let Some(obj) = p.source_meta.as_object_mut() {
                obj.insert("wikiTitle".into(), json!(w.title));
                obj.insert("wikiBaseUrl".into(), json!(base_url));
            }
            Some(p)
        }
        (Some(p), None) => Some(p),
        (None, Some(w)) => Some(ExternalArtistRemoteProfile {
            display_name: None,
            bio: w.body.trim().to_string(),
            bio_markdown: w.markdown_body.trim().to_string(),
            avatar_url: None,
            banner_url: None,
            aliases: w.other_names,
            urls: Vec::new(),
            creator_links_json: None,
            source_meta: json!({ "wikiTitle": w.title, "wikiBaseUrl": base_url }),
        }),
    }
}

async fn get_booru_json_with_auth(
    engine: ExternalSiteEngine,
    url: &str,
    creds: &ExternalSiteCredentials,
) -> Option<Value> {
    let client = build_http_client(&creds.proxy_url, 12).ok()?;
    let ua = if creds.user_agent.trim().is_empty() {
        ENGINE_UA
    } else {
        creds.user_agent.trim()
    };
    let mut rb = client.get(url).header("User-Agent", ua);
    if !creds.cookie.trim().is_empty() {
        rb = rb.header("Cookie", creds.cookie.trim());
    }
    if matches!(
        engine,
        ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621
    ) && !creds.username.is_empty()
        && !creds.api_key.is_empty()
    {
        rb = rb.basic_auth(&creds.username, Some(&creds.api_key));
    }
    let resp = rb.send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    resp.json::<Value>().await.ok()
}

pub async fn fetch_external_artist_profile(
    primary: &SourceHandle,
    source_id: &str,
    base_url: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Option<ExternalArtistRemoteProfile>, PtiloError> {
    let engine = match ExternalSiteEngine::parse(&primary.engine) {
        Ok(e) => e,
        Err(_) => return Ok(None),
    };
    let eff_source = if source_id.trim().is_empty() {
        primary.engine.as_str()
    } else {
        source_id.trim()
    };
    let base = creds.effective_base(engine, eff_source, base_url);

    match engine {
        ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
            let (HandleKind::Creator, Some(service)) = (&primary.kind, &primary.service) else {
                return Ok(None);
            };
            let (prof_res, links_res) = tokio::join!(
                pawchive::fetch_creator_subresource(
                    engine,
                    &base,
                    service,
                    &primary.native_id,
                    "profile",
                    creds,
                ),
                pawchive::fetch_creator_subresource(
                    engine,
                    &base,
                    service,
                    &primary.native_id,
                    "links",
                    creds,
                ),
            );
            let prof_val = prof_res.unwrap_or(Value::Null);
            let links_val = links_res.unwrap_or_else(|_| json!([]));
            if prof_val.is_null()
                && links_val.as_array().is_none_or(|a| a.is_empty())
                && !base.starts_with("http")
            {
                return Ok(None);
            }
            Ok(Some(parse_pawchive_creator_profile_json(
                &base,
                service,
                &primary.native_id,
                &prof_val,
                &links_val,
            )))
        }
        ExternalSiteEngine::Danbooru => {
            let tag = primary.native_id.trim();
            if tag.is_empty() {
                return Ok(None);
            }
            let enc: String = url::form_urlencoded::byte_serialize(tag.as_bytes()).collect();
            let artist_url = format!(
                "{base}/artists.json?search[name]={enc}&only=id,name,other_names,group_name,is_banned,is_deleted,urls"
            );
            let (artist_json, wiki_res) = tokio::join!(
                get_booru_json_with_auth(engine, &artist_url, creds),
                commentary_and_wiki::fetch_wiki_page(engine, eff_source, base_url, tag, creds),
            );
            let artist = artist_json
                .as_ref()
                .and_then(|v| parse_danbooru_artist_json(v, tag));
            let wiki = wiki_res.ok().flatten();
            Ok(merge_wiki_into_profile(artist, wiki, &base))
        }
        ExternalSiteEngine::E621 => {
            let tag = primary.native_id.trim();
            if tag.is_empty() {
                return Ok(None);
            }
            let enc: String = url::form_urlencoded::byte_serialize(tag.as_bytes()).collect();
            let artist_url = format!("{base}/artists.json?search[name]={enc}");
            let (artist_json, wiki_res) = tokio::join!(
                get_booru_json_with_auth(engine, &artist_url, creds),
                commentary_and_wiki::fetch_wiki_page(engine, eff_source, base_url, tag, creds),
            );
            let artist = artist_json
                .as_ref()
                .and_then(|v| parse_e621_artist_json(v, tag));
            let wiki = wiki_res.ok().flatten();
            Ok(merge_wiki_into_profile(artist, wiki, &base))
        }
        ExternalSiteEngine::Moebooru => {
            let tag = primary.native_id.trim();
            if tag.is_empty() {
                return Ok(None);
            }
            let enc: String = url::form_urlencoded::byte_serialize(tag.as_bytes()).collect();
            let artist_url = format!("{base}/artist.json?name={enc}");
            let (artist_json, wiki_res) = tokio::join!(
                get_booru_json_with_auth(engine, &artist_url, creds),
                commentary_and_wiki::fetch_wiki_page(engine, eff_source, base_url, tag, creds),
            );
            let artist = artist_json
                .as_ref()
                .and_then(|v| parse_moebooru_artist_json(v, tag));
            let wiki = wiki_res.ok().flatten();
            Ok(merge_wiki_into_profile(artist, wiki, &base))
        }
        _ => Ok(None),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn parses_danbooru_e621_and_moebooru_artists() {
        let dan = json!([{
            "id": 91,
            "name": "river_owl",
            "other_names": ["リバーオウル", "河鸮"],
            "is_banned": false,
            "is_deleted": false,
            "urls": [
                {"url": "https://www.pixiv.net/users/123456", "is_active": true},
                {"url": "https://twitter.com/old_river", "is_active": false}
            ]
        }]);
        let parsed_dan = parse_danbooru_artist_json(&dan, "river_owl").unwrap();
        assert_eq!(parsed_dan.aliases, vec!["リバーオウル", "河鸮"]);
        assert_eq!(parsed_dan.urls.len(), 2);
        assert!(parsed_dan.urls[0].1);
        assert!(!parsed_dan.urls[1].1);

        let e621 = json!([{
            "id": 7,
            "name": "owl_artist",
            "other_names": ["owl2"],
            "notes": "[b]Commissions open[/b]",
            "urls": [{"url": "https://bsky.app/profile/owl.bsky.social", "is_active": true}]
        }]);
        let parsed_e621 = parse_e621_artist_json(&e621, "owl_artist").unwrap();
        assert_eq!(parsed_e621.aliases, vec!["owl2"]);
        assert!(parsed_e621.bio_markdown.contains("**Commissions open**"));
        assert_eq!(
            parsed_e621.urls[0].0,
            "https://bsky.app/profile/owl.bsky.social"
        );

        let moe = json!([{
            "id": 55,
            "name": "kanon",
            "urls": ["https://www.pixiv.net/member.php?id=888"]
        }]);
        let parsed_moe = parse_moebooru_artist_json(&moe, "kanon").unwrap();
        assert_eq!(
            parsed_moe.urls[0].0,
            "https://www.pixiv.net/member.php?id=888"
        );
    }

    #[test]
    fn parses_pawchive_profile_and_links() {
        let profile = json!({
            "id": "45678",
            "name": "Owl Studio",
            "service": "fanbox",
            "bio": "Weekly illustrations",
            "public_id": "owl"
        });
        let links = json!([
            {"service": "patreon", "id": "999", "name": "Owl Patreon"}
        ]);
        let parsed = parse_pawchive_creator_profile_json(
            "https://kemono.su",
            "fanbox",
            "45678",
            &profile,
            &links,
        );
        assert_eq!(parsed.display_name.as_deref(), Some("Owl Studio"));
        assert_eq!(parsed.bio, "Weekly illustrations");
        assert!(parsed.creator_links_json.is_some());
        assert_eq!(
            parsed.avatar_url.as_deref(),
            Some("https://kemono.su/icons/fanbox/45678")
        );
    }
}
