//! Cross-platform artist URL, text, and profile extractors.

use std::collections::HashSet;

use serde_json::Value;
use url::Url;

use super::{HandleKind, PlatformIdentity, SourceHandle};
use crate::external_sites::ExternalSiteEngine;

const PAWCHIVE_HOSTS: &[(&str, &str)] = &[
    ("pawchive", "pawchive"),
    ("pawarchive", "pawarchive"),
    ("kemono", "kemono"),
    ("coomer", "coomer"),
];

const TWITTER_RESERVED: &[&str] = &[
    "home",
    "search",
    "explore",
    "hashtag",
    "i",
    "intent",
    "share",
    "settings",
    "notifications",
    "messages",
    "compose",
    "login",
    "signup",
    "tos",
    "privacy",
    "about",
];

const IGNORED_CDN_HOSTS: &[&str] = &[
    "i.pximg.net",
    "s.pximg.net",
    "cdn.donmai.us",
    "raikou1.donmai.us",
    "raikou2.donmai.us",
    "raikou3.donmai.us",
    "raikou4.donmai.us",
    "pbs.twimg.com",
    "abs.twimg.com",
    "files.yande.re",
    "assets.yande.re",
    "img.kemono.su",
    "img.kemono.cr",
    "img.coomer.su",
    "img.coomer.st",
    "img.pawchive.pw",
    "file.pawchive.pw",
    "static1.e621.net",
    "img3.gelbooru.com",
];

const ARCHIVE_DIRECT_SERVICES: &[&str] = &[
    "fanbox",
    "patreon",
    "fantia",
    "gumroad",
    "subscribestar",
    "boosty",
    "afdian",
    "dlsite",
    "onlyfans",
    "fansly",
];

pub fn is_ascii_positive_digits(s: &str) -> bool {
    !s.is_empty() && s.bytes().all(|b| b.is_ascii_digit()) && s.parse::<u64>().is_ok_and(|v| v > 0)
}

pub fn is_in_app_engine(engine: &str) -> bool {
    engine.eq_ignore_ascii_case("pixiv") || ExternalSiteEngine::parse(engine).is_ok()
}

fn origin_label(reason: &str) -> String {
    if reason == "primary" || reason == "manual" {
        reason.to_string()
    } else if reason.starts_with("auto:") {
        reason.to_string()
    } else {
        format!("auto:{reason}")
    }
}

fn make_identity(
    platform: &str,
    service: &str,
    native_id: &str,
    handle_kind: &str,
    workspace_id: &str,
    profile_url: &str,
    display_label: &str,
    confidence: f32,
    reason: &str,
    is_active: bool,
) -> PlatformIdentity {
    let effective_confidence = if reason == "post_source" || reason == "auto:post_source" {
        confidence.min(0.45)
    } else {
        confidence
    };
    PlatformIdentity {
        platform: platform.to_ascii_lowercase(),
        service: service.to_ascii_lowercase(),
        native_id: native_id.to_string(),
        handle_kind: handle_kind.to_string(),
        workspace_id: workspace_id.to_string(),
        profile_url: profile_url.to_string(),
        display_label: if display_label.is_empty() {
            native_id.to_string()
        } else {
            display_label.to_string()
        },
        confidence: effective_confidence,
        link_origin: origin_label(reason),
        is_active,
    }
}

/// Converts the primary workspace handle (plus implicit cross-platform links
/// such as Pawchive/Kemono Fanbox numeric creator IDs) into `PlatformIdentity`s.
pub fn extract_from_primary_handle(primary: &SourceHandle) -> Vec<PlatformIdentity> {
    let mut out = Vec::new();
    let kind = match primary.kind {
        HandleKind::User => "user",
        HandleKind::Creator => "creator",
        HandleKind::Tag => "tag",
    };
    let svc = primary.service.as_deref().unwrap_or("");
    let label = if !svc.is_empty() {
        format!("{svc}/{}", primary.native_id)
    } else if primary.engine == "pixiv" {
        format!("UID {}", primary.native_id)
    } else {
        primary.native_id.clone()
    };
    let profile_url = if primary.engine == "pixiv" {
        format!("https://www.pixiv.net/users/{}", primary.native_id)
    } else {
        String::new()
    };
    out.push(make_identity(
        &primary.engine,
        svc,
        &primary.native_id,
        kind,
        &primary.workspace_id(),
        &profile_url,
        &label,
        1.0,
        "primary",
        true,
    ));

    if primary.kind == HandleKind::Creator && !svc.is_empty() {
        let svc_low = svc.to_ascii_lowercase();
        if ARCHIVE_DIRECT_SERVICES.contains(&svc_low.as_str()) {
            let native_url = match svc_low.as_str() {
                "fanbox" => format!("https://www.pixiv.net/fanbox/creator/{}", primary.native_id),
                "fantia" => format!("https://fantia.jp/fanclubs/{}", primary.native_id),
                _ => String::new(),
            };
            out.push(make_identity(
                &svc_low,
                "",
                &primary.native_id,
                "creator",
                "",
                &native_url,
                &primary.native_id,
                0.95,
                "archive_service",
                true,
            ));
        }
        if svc_low == "fanbox" && is_ascii_positive_digits(&primary.native_id) {
            out.push(make_identity(
                "pixiv",
                "",
                &primary.native_id,
                "user",
                &primary.native_id,
                &format!("https://www.pixiv.net/users/{}", primary.native_id),
                &format!("UID {}", primary.native_id),
                0.90,
                "fanbox_creator_id",
                true,
            ));
        }
    }
    out
}

/// Scans plain text, HTML (`href="..."`), DText (`"label":[url]`), and Markdown
/// (`[label](url)`) for `http(s)://` URLs.
pub fn extract_urls_from_text(text: &str) -> Vec<String> {
    let mut urls = Vec::new();
    let mut seen = HashSet::new();
    let mut cursor = 0usize;
    let bytes = text.as_bytes();
    while cursor < bytes.len() {
        let rest = &text[cursor..];
        let next_https = rest.find("https://");
        let next_http = rest.find("http://");
        let rel = match (next_https, next_http) {
            (Some(a), Some(b)) => a.min(b),
            (Some(a), None) => a,
            (None, Some(b)) => b,
            (None, None) => break,
        };
        let start = cursor + rel;
        let tail = &text[start..];
        let end_rel = tail
            .find(|c: char| {
                c.is_whitespace()
                    || matches!(c, '"' | '\'' | '<' | '>' | '[' | ']' | '{' | '}' | '`')
            })
            .unwrap_or(tail.len());
        let candidate = tail[..end_rel]
            .trim_end_matches(|c: char| matches!(c, '.' | ',' | ';' | ':' | '!' | '?' | ')'));
        if (candidate.starts_with("https://") || candidate.starts_with("http://"))
            && candidate.len() > 10
            && seen.insert(candidate.to_string())
        {
            urls.push(candidate.to_string());
        }
        cursor = start + end_rel.max(1);
    }
    urls
}

fn clean_segment(s: &str) -> String {
    s.trim()
        .trim_matches('/')
        .split(['?', '#'])
        .next()
        .unwrap_or("")
        .trim()
        .to_string()
}

fn normalize_url_str(raw: &str) -> Option<Url> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        Url::parse(trimmed).ok()
    } else if trimmed.contains('.') && !trimmed.contains(' ') {
        Url::parse(&format!("https://{trimmed}")).ok()
    } else {
        None
    }
}

/// Extracts all recognizable platform identities from a single profile/source URL.
/// Never treats Pixiv artwork URLs (`pixiv.net/artworks/<id>`) or CDN asset URLs
/// (`i.pximg.net/...`) as Pixiv user IDs.
pub fn extract_platform_ids_from_url(
    raw_url: &str,
    reason: &str,
    is_active: bool,
) -> Vec<PlatformIdentity> {
    let Some(parsed) = normalize_url_str(raw_url) else {
        return Vec::new();
    };
    let Some(host_raw) = parsed.host_str() else {
        return Vec::new();
    };
    let host = host_raw.to_ascii_lowercase();
    let host_no_www = host.strip_prefix("www.").unwrap_or(&host);
    if IGNORED_CDN_HOSTS.contains(&host_no_www) {
        return Vec::new();
    }

    let segs: Vec<String> = parsed
        .path_segments()
        .map(|s| s.filter(|p| !p.is_empty()).map(str::to_string).collect())
        .unwrap_or_default();
    let mut out = Vec::new();

    // 1. Pixiv & Fanbox & pixiv.me
    if host_no_www == "pixiv.net" || host_no_www == "touch.pixiv.net" {
        let mut slice: &[String] = &segs;
        if slice
            .first()
            .is_some_and(|s| s == "en" || s == "ja" || s == "zh")
        {
            slice = &slice[1..];
        }
        match slice {
            // Explicitly ignore /artworks/<id> so illust IDs never pollute user UIDs.
            [first, ..] if first == "artworks" || first == "novel" => return Vec::new(),
            [first, uid, ..] if first == "users" && is_ascii_positive_digits(uid) => {
                out.push(make_identity(
                    "pixiv",
                    "",
                    uid,
                    "user",
                    uid,
                    &format!("https://www.pixiv.net/users/{uid}"),
                    &format!("UID {uid}"),
                    0.95,
                    reason,
                    is_active,
                ));
                return out;
            }
            [first, second, uid, ..]
                if first == "fanbox" && second == "creator" && is_ascii_positive_digits(uid) =>
            {
                out.push(make_identity(
                    "fanbox",
                    "",
                    uid,
                    "creator",
                    "",
                    &format!("https://www.pixiv.net/fanbox/creator/{uid}"),
                    uid,
                    0.95,
                    reason,
                    is_active,
                ));
                out.push(make_identity(
                    "pixiv",
                    "",
                    uid,
                    "user",
                    uid,
                    &format!("https://www.pixiv.net/users/{uid}"),
                    &format!("UID {uid}"),
                    0.92,
                    "fanbox_creator_url",
                    is_active,
                ));
                return out;
            }
            [first, ..] if first == "member.php" || first == "member_illust.php" => {
                if let Some((_, uid)) = parsed
                    .query_pairs()
                    .find(|(k, _)| k == "id")
                    .filter(|(_, v)| is_ascii_positive_digits(v))
                {
                    out.push(make_identity(
                        "pixiv",
                        "",
                        &uid,
                        "user",
                        &uid,
                        &format!("https://www.pixiv.net/users/{uid}"),
                        &format!("UID {uid}"),
                        0.95,
                        reason,
                        is_active,
                    ));
                    return out;
                }
            }
            _ => {}
        }
        return out;
    }
    if host_no_www == "pixiv.me" {
        if let Some(slug) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "pixiv_me",
                "",
                &slug,
                "social",
                "",
                &format!("https://pixiv.me/{slug}"),
                &slug,
                0.85,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if host_no_www == "fanbox.cc" {
        if let Some(first) = segs.first() {
            let handle = clean_segment(first.strip_prefix('@').unwrap_or(first));
            if !handle.is_empty() && handle != "creators" {
                out.push(make_identity(
                    "fanbox",
                    "",
                    &handle,
                    "user",
                    "",
                    &format!("https://{handle}.fanbox.cc"),
                    &format!("@{handle}"),
                    0.95,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }
    if let Some(sub) = host_no_www.strip_suffix(".fanbox.cc")
        && !sub.is_empty()
        && sub != "www"
        && !sub.contains('.')
    {
        out.push(make_identity(
            "fanbox",
            "",
            sub,
            "user",
            "",
            &format!("https://{sub}.fanbox.cc"),
            &format!("@{sub}"),
            0.95,
            reason,
            is_active,
        ));
        return out;
    }

    // 2. Pawchive / Kemono / Coomer
    for (needle, engine) in PAWCHIVE_HOSTS {
        if host_no_www.contains(needle) {
            if segs.len() >= 3 && segs[1] == "user" {
                let svc = segs[0].to_ascii_lowercase();
                let cid = clean_segment(&segs[2]);
                if !svc.is_empty() && !cid.is_empty() {
                    let ws_id = format!("booru:{engine}:{svc}:{cid}");
                    out.push(make_identity(
                        engine,
                        &svc,
                        &cid,
                        "creator",
                        &ws_id,
                        parsed.as_str(),
                        &format!("{svc}/{cid}"),
                        0.95,
                        reason,
                        is_active,
                    ));
                    if svc == "fanbox" && is_ascii_positive_digits(&cid) {
                        out.push(make_identity(
                            "pixiv",
                            "",
                            &cid,
                            "user",
                            &cid,
                            &format!("https://www.pixiv.net/users/{cid}"),
                            &format!("UID {cid}"),
                            0.90,
                            "fanbox_creator_id",
                            is_active,
                        ));
                    }
                }
            }
            return out;
        }
    }

    // 3. Twitter / X
    if matches!(
        host_no_www,
        "twitter.com" | "x.com" | "mobile.twitter.com" | "mobile.x.com"
    ) {
        if segs.len() >= 3
            && segs[0] == "i"
            && segs[1] == "user"
            && is_ascii_positive_digits(&segs[2])
        {
            out.push(make_identity(
                "twitter_id",
                "",
                &segs[2],
                "user",
                "",
                parsed.as_str(),
                &format!("ID {}", segs[2]),
                0.90,
                reason,
                is_active,
            ));
            return out;
        }
        if let Some((_, uid)) = parsed
            .query_pairs()
            .find(|(k, _)| k == "user_id")
            .filter(|(_, v)| is_ascii_positive_digits(v))
        {
            out.push(make_identity(
                "twitter_id",
                "",
                &uid,
                "user",
                "",
                parsed.as_str(),
                &format!("ID {uid}"),
                0.90,
                reason,
                is_active,
            ));
            return out;
        }
        if let Some(first) = segs.first() {
            let handle = clean_segment(first.strip_prefix('@').unwrap_or(first));
            let lower = handle.to_ascii_lowercase();
            if !handle.is_empty() && !TWITTER_RESERVED.contains(&lower.as_str()) {
                out.push(make_identity(
                    "twitter",
                    "",
                    &handle,
                    "social",
                    "",
                    &format!("https://x.com/{handle}"),
                    &format!("@{handle}"),
                    0.95,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }

    // 4. Booru sites (Danbooru / AIBooru / e621 / Moebooru / Gelbooru / Sankaku)
    if matches!(
        host_no_www,
        "danbooru.donmai.us"
            | "safebooru.donmai.us"
            | "aibooru.online"
            | "e621.net"
            | "e926.net"
            | "yande.re"
            | "konachan.com"
            | "konachan.net"
            | "gelbooru.com"
            | "chan.sankakucomplex.com"
            | "sankakucomplex.com"
    ) {
        let site = if host_no_www.contains("donmai.us") {
            "danbooru"
        } else if host_no_www == "aibooru.online" {
            "aibooru"
        } else if host_no_www == "e621.net" || host_no_www == "e926.net" {
            "e621"
        } else if host_no_www == "yande.re" {
            "yandere"
        } else if host_no_www.starts_with("konachan.") {
            "konachan"
        } else if host_no_www == "gelbooru.com" {
            "gelbooru"
        } else {
            "sankaku"
        };
        if let Some((_, tag)) = parsed
            .query_pairs()
            .find(|(k, _)| k == "tags")
            .filter(|(_, v)| !v.trim().is_empty() && !v.contains(' '))
        {
            let tag_str = tag.trim().to_string();
            out.push(make_identity(
                site,
                "",
                &tag_str,
                "tag",
                &format!("booru:{site}:{tag_str}"),
                parsed.as_str(),
                &tag_str,
                0.85,
                reason,
                is_active,
            ));
            return out;
        }
        if segs.len() >= 2 && (segs[0] == "artists" || segs[0] == "artist") {
            let id = clean_segment(&segs[1]);
            if !id.is_empty() {
                let ws_id = if is_ascii_positive_digits(&id) {
                    String::new()
                } else {
                    format!("booru:{site}:{id}")
                };
                out.push(make_identity(
                    site,
                    "",
                    &id,
                    if ws_id.is_empty() { "user" } else { "tag" },
                    &ws_id,
                    parsed.as_str(),
                    &id,
                    0.88,
                    reason,
                    is_active,
                ));
            }
            return out;
        }
    }

    // 5. Patreon
    if host_no_www == "patreon.com" {
        if let Some((_, uid)) = parsed
            .query_pairs()
            .find(|(k, _)| k == "u")
            .filter(|(_, v)| is_ascii_positive_digits(v))
        {
            out.push(make_identity(
                "patreon",
                "",
                &uid,
                "creator",
                "",
                &format!("https://www.patreon.com/user?u={uid}"),
                &format!("UID {uid}"),
                0.92,
                reason,
                is_active,
            ));
            return out;
        }
        let handle = match segs.as_slice() {
            [first, second, ..] if first == "c" => clean_segment(second),
            [first, ..] if !matches!(first.as_str(), "posts" | "join" | "home" | "login") => {
                clean_segment(first)
            }
            _ => String::new(),
        };
        if !handle.is_empty() {
            out.push(make_identity(
                "patreon",
                "",
                &handle,
                "creator",
                "",
                &format!("https://www.patreon.com/{handle}"),
                &handle,
                0.92,
                reason,
                is_active,
            ));
        }
        return out;
    }

    // 6. Fantia
    if host_no_www == "fantia.jp" {
        if segs.len() >= 2 && segs[0] == "fanclubs" {
            let id = clean_segment(&segs[1]);
            if !id.is_empty() {
                out.push(make_identity(
                    "fantia",
                    "",
                    &id,
                    "creator",
                    "",
                    &format!("https://fantia.jp/fanclubs/{id}"),
                    &format!("Fanclub {id}"),
                    0.95,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }

    // 7. Skeb
    if host_no_www == "skeb.jp" {
        if let Some(first) = segs.first()
            && let Some(handle) = first.strip_prefix('@')
        {
            let h = clean_segment(handle);
            if !h.is_empty() {
                out.push(make_identity(
                    "skeb",
                    "",
                    &h,
                    "creator",
                    "",
                    &format!("https://skeb.jp/@{h}"),
                    &format!("@{h}"),
                    0.95,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }

    // 8. BOOTH
    if let Some(sub) = host_no_www.strip_suffix(".booth.pm")
        && !sub.is_empty()
        && sub != "www"
        && !sub.contains('.')
    {
        out.push(make_identity(
            "booth",
            "",
            sub,
            "creator",
            "",
            &format!("https://{sub}.booth.pm"),
            sub,
            0.90,
            reason,
            is_active,
        ));
        return out;
    }
    if host_no_www == "booth.pm" {
        if let Some(pos) = segs.iter().position(|s| s == "users")
            && let Some(uid) = segs
                .get(pos + 1)
                .map(|s| clean_segment(s))
                .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "booth",
                "",
                &uid,
                "user",
                "",
                parsed.as_str(),
                &format!("UID {uid}"),
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }

    // 9. Bluesky / Fediverse
    if host_no_www == "bsky.app" {
        if segs.len() >= 2 && segs[0] == "profile" {
            let handle = clean_segment(&segs[1]);
            if !handle.is_empty() {
                out.push(make_identity(
                    "bsky",
                    "",
                    &handle,
                    "social",
                    "",
                    &format!("https://bsky.app/profile/{handle}"),
                    &format!("@{handle}"),
                    0.95,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }
    if matches!(host_no_www, "misskey.io" | "pawoo.net" | "baraag.net") {
        let platform = host_no_www.split('.').next().unwrap_or(host_no_www);
        if let Some(first) = segs.first() {
            let h = clean_segment(first.strip_prefix('@').unwrap_or(first));
            if !h.is_empty() {
                out.push(make_identity(
                    platform,
                    "",
                    &h,
                    "social",
                    "",
                    &format!("https://{host_no_www}/@{h}"),
                    &format!("@{h}"),
                    0.90,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }

    // 10. Bilibili / Weibo / Afdian / Niconico
    if host_no_www == "space.bilibili.com" {
        if let Some(uid) = segs.first().filter(|s| is_ascii_positive_digits(s)) {
            out.push(make_identity(
                "bilibili",
                "",
                uid,
                "user",
                "",
                &format!("https://space.bilibili.com/{uid}"),
                &format!("UID {uid}"),
                0.95,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if matches!(host_no_www, "weibo.com" | "weibo.cn" | "m.weibo.cn") {
        let id = match segs.as_slice() {
            [first, uid, ..] if first == "u" || first == "n" => clean_segment(uid),
            [first, ..] => clean_segment(first),
            _ => String::new(),
        };
        if !id.is_empty() {
            out.push(make_identity(
                "weibo",
                "",
                &id,
                "social",
                "",
                parsed.as_str(),
                &id,
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if matches!(host_no_www, "afdian.com" | "afdian.net") {
        if segs.len() >= 2 && (segs[0] == "a" || segs[0] == "u") {
            let h = clean_segment(&segs[1]);
            if !h.is_empty() {
                out.push(make_identity(
                    "afdian",
                    "",
                    &h,
                    "creator",
                    "",
                    &format!("https://afdian.com/a/{h}"),
                    &h,
                    0.92,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }
    if host_no_www == "nicovideo.jp" || host_no_www == "seiga.nicovideo.jp" {
        let uid = match segs.as_slice() {
            [a, b, c, ..] if a == "user" && b == "illust" && is_ascii_positive_digits(c) => {
                c.clone()
            }
            [a, b, ..] if a == "user" && is_ascii_positive_digits(b) => b.clone(),
            _ => String::new(),
        };
        if !uid.is_empty() {
            out.push(make_identity(
                "nicovideo",
                "",
                &uid,
                "user",
                "",
                parsed.as_str(),
                &format!("UID {uid}"),
                0.92,
                reason,
                is_active,
            ));
        }
        return out;
    }

    // 11. YouTube / Twitch / Instagram / Tumblr / DeviantArt / ArtStation / Gumroad / SubscribeStar / Ci-en / DLsite
    if matches!(host_no_www, "youtube.com" | "m.youtube.com") {
        let id = match segs.as_slice() {
            [first, ..] if first.starts_with('@') => clean_segment(first),
            [a, b, ..] if a == "channel" || a == "c" || a == "user" => clean_segment(b),
            _ => String::new(),
        };
        if !id.is_empty() {
            out.push(make_identity(
                "youtube",
                "",
                &id,
                "social",
                "",
                parsed.as_str(),
                &id,
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if host_no_www == "twitch.tv" {
        if let Some(h) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "twitch",
                "",
                &h,
                "social",
                "",
                &format!("https://www.twitch.tv/{h}"),
                &h,
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if host_no_www == "instagram.com" {
        if let Some(h) = segs.first().map(|s| clean_segment(s)).filter(|s| {
            !s.is_empty() && !matches!(s.as_str(), "p" | "reel" | "stories" | "explore")
        }) {
            out.push(make_identity(
                "instagram",
                "",
                &h,
                "social",
                "",
                &format!("https://www.instagram.com/{h}"),
                &format!("@{h}"),
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if let Some(sub) = host_no_www.strip_suffix(".tumblr.com")
        && !sub.is_empty()
        && sub != "www"
    {
        out.push(make_identity(
            "tumblr",
            "",
            sub,
            "social",
            "",
            &format!("https://{sub}.tumblr.com"),
            sub,
            0.88,
            reason,
            is_active,
        ));
        return out;
    }
    if host_no_www == "tumblr.com" {
        if let Some(h) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "tumblr",
                "",
                &h,
                "social",
                "",
                &format!("https://www.tumblr.com/{h}"),
                &h,
                0.88,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if host_no_www == "deviantart.com" {
        if let Some(h) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "deviantart",
                "",
                &h,
                "creator",
                "",
                &format!("https://www.deviantart.com/{h}"),
                &h,
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if let Some(sub) = host_no_www.strip_suffix(".deviantart.com")
        && !sub.is_empty()
        && sub != "www"
    {
        out.push(make_identity(
            "deviantart",
            "",
            sub,
            "creator",
            "",
            &format!("https://www.deviantart.com/{sub}"),
            sub,
            0.90,
            reason,
            is_active,
        ));
        return out;
    }
    if host_no_www == "artstation.com" {
        if let Some(h) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty() && s != "artwork")
        {
            out.push(make_identity(
                "artstation",
                "",
                &h,
                "creator",
                "",
                &format!("https://www.artstation.com/{h}"),
                &h,
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if let Some(sub) = host_no_www.strip_suffix(".artstation.com")
        && !sub.is_empty()
        && sub != "www"
    {
        out.push(make_identity(
            "artstation",
            "",
            sub,
            "creator",
            "",
            &format!("https://www.artstation.com/{sub}"),
            sub,
            0.90,
            reason,
            is_active,
        ));
        return out;
    }
    if let Some(sub) = host_no_www.strip_suffix(".gumroad.com")
        && !sub.is_empty()
        && sub != "www"
    {
        out.push(make_identity(
            "gumroad",
            "",
            sub,
            "creator",
            "",
            &format!("https://{sub}.gumroad.com"),
            sub,
            0.90,
            reason,
            is_active,
        ));
        return out;
    }
    if host_no_www == "gumroad.com" {
        if let Some(h) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "gumroad",
                "",
                &h,
                "creator",
                "",
                &format!("https://gumroad.com/{h}"),
                &h,
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if matches!(host_no_www, "subscribestar.adult" | "subscribestar.com") {
        if let Some(h) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "subscribestar",
                "",
                &h,
                "creator",
                "",
                parsed.as_str(),
                &h,
                0.90,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if matches!(host_no_www, "ci-en.dlsite.com" | "ci-en.net") {
        if segs.len() >= 2 && segs[0] == "creator" {
            let id = clean_segment(&segs[1]);
            if !id.is_empty() {
                out.push(make_identity(
                    "ci_en",
                    "",
                    &id,
                    "creator",
                    "",
                    parsed.as_str(),
                    &id,
                    0.92,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }
    if host_no_www == "dlsite.com" {
        if let Some(pos) = segs.iter().position(|s| s == "maker_id")
            && let Some(raw_id) = segs.get(pos + 1)
        {
            let id = clean_segment(raw_id.trim_end_matches(".html"));
            if !id.is_empty() {
                out.push(make_identity(
                    "dlsite",
                    "",
                    &id,
                    "creator",
                    "",
                    parsed.as_str(),
                    &id,
                    0.90,
                    reason,
                    is_active,
                ));
            }
        }
        return out;
    }

    // 12. Link hubs (Linktree, lit.link, Carrd, Potofu, Discord)
    if host_no_www == "linktr.ee" {
        if let Some(h) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "linktree",
                "",
                &h,
                "social",
                "",
                &format!("https://linktr.ee/{h}"),
                &h,
                0.85,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if host_no_www == "lit.link" {
        let h = segs.last().map(|s| clean_segment(s)).unwrap_or_default();
        if !h.is_empty() {
            out.push(make_identity(
                "litlink",
                "",
                &h,
                "social",
                "",
                &format!("https://lit.link/{h}"),
                &h,
                0.85,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if let Some(sub) = host_no_www.strip_suffix(".carrd.co")
        && !sub.is_empty()
        && sub != "www"
    {
        out.push(make_identity(
            "carrd",
            "",
            sub,
            "social",
            "",
            &format!("https://{sub}.carrd.co"),
            sub,
            0.85,
            reason,
            is_active,
        ));
        return out;
    }
    if host_no_www == "potofu.me" {
        if let Some(h) = segs
            .first()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "potofu",
                "",
                &h,
                "social",
                "",
                &format!("https://potofu.me/{h}"),
                &h,
                0.85,
                reason,
                is_active,
            ));
        }
        return out;
    }
    if matches!(host_no_www, "discord.gg" | "discord.com") {
        if let Some(code) = segs
            .last()
            .map(|s| clean_segment(s))
            .filter(|s| !s.is_empty())
        {
            out.push(make_identity(
                "discord",
                "",
                &code,
                "social",
                "",
                parsed.as_str(),
                &code,
                0.82,
                reason,
                is_active,
            ));
        }
        return out;
    }

    // 13. Fallback generic website link (host + path) for unknown artist homepage URLs
    let clean_path = if segs.is_empty() {
        host_no_www.to_string()
    } else {
        format!("{host_no_www}/{}", segs.join("/"))
    };
    out.push(make_identity(
        "website",
        "",
        &clean_path,
        "url",
        "",
        parsed.as_str(),
        host_no_www,
        0.70,
        reason,
        is_active,
    ));
    out
}

/// Parses Pawchive/Kemono/Coomer `/links` payloads (`[{url}]` or `[{service, id, name, public_id}]`).
pub fn extract_from_pawchive_links(
    archive_engine: &str,
    links_val: &Value,
) -> (Vec<PlatformIdentity>, Vec<String>) {
    let mut out = Vec::new();
    let mut raw_urls = Vec::new();
    let arr = if let Some(a) = links_val.as_array() {
        a.as_slice()
    } else if let Some(a) = links_val.get("items").and_then(Value::as_array) {
        a.as_slice()
    } else if let Some(a) = links_val.get("links").and_then(Value::as_array) {
        a.as_slice()
    } else {
        &[]
    };
    for entry in arr {
        if let Some(url) = entry
            .as_str()
            .or_else(|| entry.get("url").and_then(Value::as_str))
        {
            let trimmed = url.trim();
            if !trimmed.is_empty() {
                raw_urls.push(trimmed.to_string());
                out.extend(extract_platform_ids_from_url(
                    trimmed,
                    "creator_links",
                    true,
                ));
            }
        }
        if let Some(obj) = entry.as_object() {
            let svc = obj
                .get("service")
                .and_then(Value::as_str)
                .map(str::trim)
                .unwrap_or_default()
                .to_ascii_lowercase();
            let cid = obj
                .get("id")
                .and_then(|v| {
                    v.as_str()
                        .map(str::to_string)
                        .or_else(|| v.as_u64().map(|n| n.to_string()))
                })
                .unwrap_or_default();
            let cid = cid.trim().to_string();
            if !svc.is_empty() && !cid.is_empty() {
                let name = obj
                    .get("name")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .unwrap_or_default();
                let eng = archive_engine.trim().to_ascii_lowercase();
                let engine_key = if eng.is_empty() {
                    "pawchive"
                } else {
                    eng.as_str()
                };
                let label = if name.is_empty() {
                    format!("{svc}/{cid}")
                } else {
                    format!("{name} ({svc}/{cid})")
                };
                out.push(make_identity(
                    engine_key,
                    &svc,
                    &cid,
                    "creator",
                    &format!("booru:{engine_key}:{svc}:{cid}"),
                    "",
                    &label,
                    0.95,
                    "creator_links",
                    true,
                ));
                if ARCHIVE_DIRECT_SERVICES.contains(&svc.as_str()) {
                    let profile_url = match svc.as_str() {
                        "fanbox" => format!("https://www.pixiv.net/fanbox/creator/{cid}"),
                        "fantia" => format!("https://fantia.jp/fanclubs/{cid}"),
                        _ => String::new(),
                    };
                    out.push(make_identity(
                        &svc,
                        "",
                        &cid,
                        "creator",
                        "",
                        &profile_url,
                        if name.is_empty() { &cid } else { name },
                        0.93,
                        "creator_links",
                        true,
                    ));
                }
                if svc == "fanbox" && is_ascii_positive_digits(&cid) {
                    out.push(make_identity(
                        "pixiv",
                        "",
                        &cid,
                        "user",
                        &cid,
                        &format!("https://www.pixiv.net/users/{cid}"),
                        &format!("UID {cid}"),
                        0.90,
                        "fanbox_creator_id",
                        true,
                    ));
                }
            }
        }
    }
    (out, raw_urls)
}

/// Extracts platform IDs and URLs from a mapped Pixiv `user.detail` profile object.
pub fn extract_from_pixiv_profile(profile: &Value) -> (Vec<PlatformIdentity>, Vec<String>) {
    let mut out = Vec::new();
    let mut raw_urls = Vec::new();
    if let Some(webpage) = profile.get("webpage").and_then(Value::as_str) {
        let w = webpage.trim();
        if !w.is_empty() {
            raw_urls.push(w.to_string());
            out.extend(extract_platform_ids_from_url(w, "pixiv_webpage", true));
        }
    }
    if let Some(twitter) = profile
        .get("twitterAccount")
        .or_else(|| profile.get("twitter_account"))
        .and_then(Value::as_str)
    {
        let h = twitter.trim().trim_start_matches('@');
        if !h.is_empty() {
            let url = format!("https://x.com/{h}");
            raw_urls.push(url.clone());
            out.push(make_identity(
                "twitter",
                "",
                h,
                "social",
                "",
                &url,
                &format!("@{h}"),
                0.98,
                "pixiv_twitter",
                true,
            ));
        }
    }
    if let Some(t_url) = profile.get("twitterUrl").and_then(Value::as_str) {
        let u = t_url.trim();
        if !u.is_empty() {
            raw_urls.push(u.to_string());
            out.extend(extract_platform_ids_from_url(u, "pixiv_twitter", true));
        }
    }
    if let Some(comment) = profile.get("comment").and_then(Value::as_str) {
        for url in extract_urls_from_text(comment) {
            raw_urls.push(url.clone());
            out.extend(extract_platform_ids_from_url(&url, "pixiv_bio", true));
        }
    }
    (out, raw_urls)
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn extracts_pixiv_and_rejects_artwork_urls() {
        assert!(
            extract_platform_ids_from_url(
                "https://www.pixiv.net/artworks/999888",
                "post_source",
                true
            )
            .is_empty()
        );
        assert!(
            extract_platform_ids_from_url(
                "https://www.pixiv.net/en/artworks/999888",
                "post_source",
                true
            )
            .is_empty()
        );
        assert!(
            extract_platform_ids_from_url(
                "https://i.pximg.net/img-original/img/2026/01/01/999888_p0.png",
                "post_source",
                true
            )
            .is_empty()
        );

        let user = extract_platform_ids_from_url(
            "https://www.pixiv.net/en/users/123456",
            "artist_urls",
            true,
        );
        assert_eq!(user.len(), 1);
        assert_eq!(user[0].platform, "pixiv");
        assert_eq!(user[0].native_id, "123456");
        assert_eq!(user[0].workspace_id, "123456");

        let old = extract_platform_ids_from_url(
            "https://www.pixiv.net/member_illust.php?id=777",
            "artist_urls",
            true,
        );
        assert_eq!(old[0].native_id, "777");
        assert_eq!(old[0].platform, "pixiv");

        let fb = extract_platform_ids_from_url(
            "https://www.pixiv.net/fanbox/creator/555666",
            "artist_urls",
            true,
        );
        assert_eq!(fb.len(), 2);
        assert!(
            fb.iter()
                .any(|p| p.platform == "fanbox" && p.native_id == "555666")
        );
        assert!(
            fb.iter()
                .any(|p| p.platform == "pixiv" && p.native_id == "555666")
        );
    }

    #[test]
    fn extracts_social_and_patron_platforms() {
        let x = extract_platform_ids_from_url(
            "https://twitter.com/river_owl/status/12345",
            "artist_urls",
            true,
        );
        assert_eq!(x[0].platform, "twitter");
        assert_eq!(x[0].native_id, "river_owl");

        let x_intent = extract_platform_ids_from_url(
            "https://twitter.com/intent/user?user_id=987654",
            "artist_urls",
            true,
        );
        assert_eq!(x_intent[0].platform, "twitter_id");
        assert_eq!(x_intent[0].native_id, "987654");

        assert_eq!(
            extract_platform_ids_from_url("https://skeb.jp/@owl_art", "x", true)[0].platform,
            "skeb"
        );
        assert_eq!(
            extract_platform_ids_from_url("https://fantia.jp/fanclubs/4321", "x", true)[0]
                .native_id,
            "4321"
        );
        assert_eq!(
            extract_platform_ids_from_url("https://bsky.app/profile/owl.bsky.social", "x", true)[0]
                .platform,
            "bsky"
        );
        assert_eq!(
            extract_platform_ids_from_url("https://owl.booth.pm/", "x", true)[0].platform,
            "booth"
        );
        assert_eq!(
            extract_platform_ids_from_url("https://space.bilibili.com/112233", "x", true)[0]
                .native_id,
            "112233"
        );
        assert_eq!(
            extract_platform_ids_from_url("https://www.patreon.com/c/owl_studio", "x", true)[0]
                .native_id,
            "owl_studio"
        );
        assert_eq!(
            extract_platform_ids_from_url("https://afdian.com/a/owl", "x", true)[0].platform,
            "afdian"
        );
        assert_eq!(
            extract_platform_ids_from_url("https://lit.link/en/owl", "x", true)[0].native_id,
            "owl"
        );
    }

    #[test]
    fn extracts_pawchive_structured_links_and_fanbox_pixiv_uid() {
        let primary = SourceHandle {
            engine: "kemono".into(),
            kind: HandleKind::Creator,
            native_id: "888999".into(),
            service: Some("fanbox".into()),
            confidence: 1.0,
            link_origin: super::super::LinkOrigin::Primary,
        };
        let p_ids = extract_from_primary_handle(&primary);
        assert!(
            p_ids
                .iter()
                .any(|p| p.platform == "pixiv" && p.native_id == "888999")
        );
        assert!(
            p_ids
                .iter()
                .any(|p| p.platform == "fanbox" && p.native_id == "888999")
        );

        let links = json!([
            { "service": "patreon", "id": "4455", "name": "Owl Patreon" },
            { "service": "fanbox", "id": "123456", "name": "Owl Fanbox" },
            { "url": "https://x.com/owl_handle" }
        ]);
        let (extracted, urls) = extract_from_pawchive_links("pawchive", &links);
        assert_eq!(urls, vec!["https://x.com/owl_handle"]);
        assert!(
            extracted.iter().any(|p| p.platform == "pawchive"
                && p.service == "patreon"
                && p.native_id == "4455")
        );
        assert!(
            extracted
                .iter()
                .any(|p| p.platform == "pixiv" && p.native_id == "123456")
        );
        assert!(
            extracted
                .iter()
                .any(|p| p.platform == "twitter" && p.native_id == "owl_handle")
        );
    }

    #[test]
    fn extracts_urls_from_dtext_markdown_and_pixiv_bio() {
        let dtext =
            r#""Pixiv":[https://www.pixiv.net/users/12345] and [Skeb](https://skeb.jp/@owl)."#;
        let urls = extract_urls_from_text(dtext);
        assert_eq!(
            urls,
            vec!["https://www.pixiv.net/users/12345", "https://skeb.jp/@owl",]
        );

        let profile = json!({
            "twitterAccount": "@owl_x",
            "webpage": "https://owl.fanbox.cc/",
            "comment": "Requests: https://skeb.jp/@owl_skeb\nBsky: https://bsky.app/profile/owl.bsky.social"
        });
        let (ids, _) = extract_from_pixiv_profile(&profile);
        assert!(
            ids.iter()
                .any(|p| p.platform == "twitter" && p.native_id == "owl_x")
        );
        assert!(
            ids.iter()
                .any(|p| p.platform == "fanbox" && p.native_id == "owl")
        );
        assert!(
            ids.iter()
                .any(|p| p.platform == "skeb" && p.native_id == "owl_skeb")
        );
        assert!(
            ids.iter()
                .any(|p| p.platform == "bsky" && p.native_id == "owl.bsky.social")
        );
    }
}
