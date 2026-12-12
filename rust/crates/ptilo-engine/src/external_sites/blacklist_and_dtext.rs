use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use std::collections::{BTreeMap, HashSet};

use super::https_host;

// ─────────────────────────────────────────────────────────────────────────────
// 1. Unified Smart Blacklist Engine (Boorusama + Prisma grammar)
// ─────────────────────────────────────────────────────────────────────────────

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BlacklistSubject {
    #[serde(default)]
    pub id: String,
    #[serde(default)]
    pub source_id: String,
    #[serde(default)]
    pub rating: String,
    #[serde(default)]
    pub score: i32,
    #[serde(default)]
    pub width: i32,
    #[serde(default)]
    pub height: i32,
    #[serde(default)]
    pub file_type: String,
    #[serde(default)]
    pub tags: Vec<String>,
    #[serde(default)]
    pub tag_groups: BTreeMap<String, Vec<String>>,
}

impl BlacklistSubject {
    pub fn from_json(v: &Value) -> Self {
        let id = v
            .get("nativeId")
            .or_else(|| v.get("id"))
            .map(|x| {
                x.as_str()
                    .map(ToOwned::to_owned)
                    .or_else(|| x.as_u64().map(|n| n.to_string()))
                    .unwrap_or_default()
            })
            .unwrap_or_default();
        let source_id = v
            .get("sourceId")
            .or_else(|| v.get("providerId"))
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        let rating = v
            .get("rating")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| {
                if v.get("isR18").and_then(Value::as_bool) == Some(true) {
                    "e".to_string()
                } else {
                    "g".to_string()
                }
            });
        let score = v
            .get("score")
            .or_else(|| v.get("totalBookmarks"))
            .and_then(Value::as_i64)
            .unwrap_or(0) as i32;
        let width = v.get("width").and_then(Value::as_i64).unwrap_or(0) as i32;
        let height = v.get("height").and_then(Value::as_i64).unwrap_or(0) as i32;
        let file_type = v
            .get("primaryFileType")
            .or_else(|| v.get("fileType"))
            .or_else(|| v.get("type"))
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        let tags: Vec<String> = v
            .get("tags")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(Value::as_str)
                    .map(ToOwned::to_owned)
                    .collect()
            })
            .unwrap_or_default();
        let mut tag_groups = BTreeMap::new();
        if let Some(obj) = v.get("tagGroups").and_then(Value::as_object) {
            for (k, arr) in obj {
                if let Some(list) = arr.as_array() {
                    let vals: Vec<String> = list
                        .iter()
                        .filter_map(Value::as_str)
                        .map(ToOwned::to_owned)
                        .collect();
                    tag_groups.insert(k.to_ascii_lowercase(), vals);
                }
            }
        }
        if let Some(author) = v
            .get("authorName")
            .and_then(Value::as_str)
            .filter(|s| !s.trim().is_empty())
        {
            tag_groups
                .entry("artist".to_string())
                .or_default()
                .push(author.trim().to_string());
        }
        Self {
            id,
            source_id,
            rating,
            score,
            width,
            height,
            file_type,
            tags,
            tag_groups,
        }
    }

    fn all_tags_lower(&self) -> HashSet<String> {
        let mut set = HashSet::new();
        for t in &self.tags {
            let trimmed = t.trim();
            if !trimmed.is_empty() {
                set.insert(trimmed.to_ascii_lowercase());
            }
        }
        for group in self.tag_groups.values() {
            for t in group {
                let trimmed = t.trim();
                if !trimmed.is_empty() {
                    set.insert(trimmed.to_ascii_lowercase());
                }
            }
        }
        set
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BlacklistMatchResult {
    pub hidden: bool,
    pub matched_rules: Vec<String>,
}

/// Evaluates multi-line Boorusama + Prisma smart blacklist rules against a post.
pub fn evaluate_blacklist(subject: &BlacklistSubject, rules: &[String]) -> BlacklistMatchResult {
    let all_tags = subject.all_tags_lower();
    let mut matched = Vec::new();
    for raw_line in rules {
        for sub_line in raw_line.lines() {
            let line = sub_line.trim();
            if line.is_empty() || line.starts_with('#') || line.starts_with("//") {
                continue;
            }
            if matches_rule_line(subject, &all_tags, line) {
                matched.push(line.to_string());
            }
        }
    }
    BlacklistMatchResult {
        hidden: !matched.is_empty(),
        matched_rules: matched,
    }
}

pub fn matches_rule_line(
    subject: &BlacklistSubject,
    all_tags: &HashSet<String>,
    line: &str,
) -> bool {
    let mut required_tokens = Vec::new();
    let mut negated_tokens = Vec::new();
    let mut or_tokens = Vec::new();

    for raw in line.split_whitespace() {
        let tok = raw.trim().to_ascii_lowercase();
        if tok.is_empty() {
            continue;
        }
        if let Some(rest) = tok.strip_prefix('-') {
            if !rest.is_empty() {
                negated_tokens.push(rest.to_string());
            }
        } else if let Some(rest) = tok.strip_prefix('~') {
            if !rest.is_empty() {
                or_tokens.push(rest.to_string());
            }
        } else {
            required_tokens.push(tok);
        }
    }

    if required_tokens.is_empty() && negated_tokens.is_empty() && or_tokens.is_empty() {
        return false;
    }

    if !required_tokens
        .iter()
        .all(|t| matches_token(subject, all_tags, t))
    {
        return false;
    }
    if negated_tokens
        .iter()
        .any(|t| matches_token(subject, all_tags, t))
    {
        return false;
    }
    if !or_tokens.is_empty()
        && !or_tokens
            .iter()
            .any(|t| matches_token(subject, all_tags, t))
    {
        return false;
    }
    true
}

fn matches_token(subject: &BlacklistSubject, all_tags: &HashSet<String>, token: &str) -> bool {
    if let Some((key, val)) = token.split_once(':') {
        match key {
            "provider" | "source" => {
                let sid = subject.source_id.to_ascii_lowercase();
                sid == val || sid.ends_with(&format!(".{val}"))
            }
            "id" => subject.id.eq_ignore_ascii_case(val),
            "rating" => rating_matches(&subject.rating, val),
            "score" => compare_int(subject.score, val),
            "width" => compare_int(subject.width, val),
            "height" => compare_int(subject.height, val),
            "type" | "filetype" | "ext" => subject.file_type.to_ascii_lowercase().contains(val),
            "artist" | "character" | "copyright" | "meta" | "general" | "species" => subject
                .tag_groups
                .get(key)
                .is_some_and(|list| list.iter().any(|t| t.eq_ignore_ascii_case(val))),
            _ => all_tags.contains(token),
        }
    } else if token.contains('*') {
        all_tags.iter().any(|t| wildcard_match(token, t))
    } else {
        all_tags.contains(token)
    }
}

fn normalize_rating(raw: &str) -> &'static str {
    match raw.trim().to_ascii_lowercase().as_str() {
        "g" | "general" | "s" | "safe" | "sfw" => "safe",
        "q" | "questionable" | "sensitive" | "sketchy" => "questionable",
        "e" | "explicit" | "nsfw" | "r18" => "explicit",
        _ => "safe",
    }
}

fn rating_matches(actual: &str, expected: &str) -> bool {
    let a = actual.trim().to_ascii_lowercase();
    let e = expected.trim().to_ascii_lowercase();
    if a == e || a.starts_with(&e) {
        return true;
    }
    normalize_rating(&a) == normalize_rating(&e)
}

fn compare_int(actual: i32, expr: &str) -> bool {
    let e = expr.trim();
    if let Some((lo_s, hi_s)) = e.split_once("..") {
        let lo_ok = lo_s.is_empty() || lo_s.parse::<i32>().is_ok_and(|lo| actual >= lo);
        let hi_ok = hi_s.is_empty() || hi_s.parse::<i32>().is_ok_and(|hi| actual <= hi);
        return lo_ok && hi_ok;
    }
    if let Some(rest) = e.strip_prefix(">=") {
        return rest.parse::<i32>().is_ok_and(|n| actual >= n);
    }
    if let Some(rest) = e.strip_prefix("<=") {
        return rest.parse::<i32>().is_ok_and(|n| actual <= n);
    }
    if let Some(rest) = e.strip_prefix('>') {
        return rest.parse::<i32>().is_ok_and(|n| actual > n);
    }
    if let Some(rest) = e.strip_prefix('<') {
        return rest.parse::<i32>().is_ok_and(|n| actual < n);
    }
    e.parse::<i32>().is_ok_and(|n| actual == n)
}

fn wildcard_match(pattern: &str, text: &str) -> bool {
    let parts: Vec<&str> = pattern.split('*').collect();
    if parts.len() == 1 {
        return pattern == text;
    }
    let mut rest = text;
    for (idx, part) in parts.iter().enumerate() {
        if part.is_empty() {
            continue;
        }
        if idx == 0 {
            if let Some(after) = rest.strip_prefix(part) {
                rest = after;
            } else {
                return false;
            }
        } else if idx == parts.len() - 1 {
            return rest.ends_with(part);
        } else if let Some(pos) = rest.find(part) {
            rest = &rest[pos + part.len()..];
        } else {
            return false;
        }
    }
    true
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. Danbooru / e621 DText Parser (ported from vendor/Boorusama core/dtext)
// ─────────────────────────────────────────────────────────────────────────────

pub fn parse_dtext_to_markdown(input: &str, base_url: Option<&str>) -> String {
    let base = base_url
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|s| s.trim_end_matches('/'));
    let mut out_lines = Vec::new();
    let mut in_quote = false;

    for raw_line in input.replace("\r\n", "\n").lines() {
        let trimmed = raw_line.trim();
        if trimmed.eq_ignore_ascii_case("[quote]") {
            in_quote = true;
            continue;
        }
        if trimmed.eq_ignore_ascii_case("[/quote]") {
            in_quote = false;
            continue;
        }
        let mut line = convert_dtext_inline(raw_line, base);
        if let Some(stripped) = strip_heading_prefix(&line) {
            line = stripped;
        }
        if in_quote {
            out_lines.push(format!("> {line}"));
        } else {
            out_lines.push(line);
        }
    }
    out_lines.join("\n").trim().to_string()
}

pub fn strip_dtext_and_html(input: &str) -> String {
    let md = parse_dtext_to_markdown(input, None);
    let no_html = strip_html_tags(&md);
    decode_html_entities(&no_html)
        .replace("**", "")
        .replace("~~", "")
        .trim()
        .to_string()
}

fn strip_heading_prefix(line: &str) -> Option<String> {
    let bytes = line.as_bytes();
    if bytes.len() >= 4
        && (bytes[0] == b'h' || bytes[0] == b'H')
        && (b'1'..=b'6').contains(&bytes[1])
        && bytes[2] == b'.'
        && bytes[3] == b' '
    {
        let level = (bytes[1] - b'0') as usize;
        let hashes = "#".repeat(level);
        return Some(format!("{hashes} {}", line[4..].trim()));
    }
    None
}

fn convert_dtext_inline(input: &str, base_url: Option<&str>) -> String {
    let mut s = input.to_string();
    for (open, close, md_open, md_close) in [
        ("[b]", "[/b]", "**", "**"),
        ("[B]", "[/B]", "**", "**"),
        ("[i]", "[/i]", "*", "*"),
        ("[I]", "[/I]", "*", "*"),
        ("[s]", "[/s]", "~~", "~~"),
        ("[S]", "[/S]", "~~", "~~"),
        ("[u]", "[/u]", "__", "__"),
        ("[U]", "[/U]", "__", "__"),
        ("[code]", "[/code]", "`", "`"),
        ("[spoiler]", "[/spoiler]", "||", "||"),
        ("[SPOILER]", "[/SPOILER]", "||", "||"),
        ("[tn]", "[/tn]", "*", "*"),
    ] {
        s = s.replace(open, md_open).replace(close, md_close);
    }

    s = replace_delimited(&s, "[[", "]]", |inner| {
        let (target, label) = match inner.split_once('|') {
            Some((t, l)) => (t.trim(), l.trim()),
            None => (inner.trim(), inner.trim()),
        };
        let display = if label.is_empty() { target } else { label };
        if let Some(base) = base_url {
            let slug = target.replace(' ', "_");
            format!("[{display}]({base}/wiki_pages/{slug})")
        } else {
            display.to_string()
        }
    });

    s = replace_delimited(&s, "{{", "}}", |inner| {
        let (tags, label) = match inner.split_once('|') {
            Some((t, l)) => (t.trim(), l.trim()),
            None => (inner.trim(), inner.trim()),
        };
        let display = if label.is_empty() { tags } else { label };
        if let Some(base) = base_url {
            let enc: String = url::form_urlencoded::byte_serialize(tags.as_bytes()).collect();
            format!("[{display}]({base}/posts?tags={enc})")
        } else {
            format!("`{display}`")
        }
    });

    replace_dtext_quoted_links(&s)
}

fn replace_delimited<F>(input: &str, open: &str, close: &str, f: F) -> String
where
    F: Fn(&str) -> String,
{
    let mut out = String::with_capacity(input.len());
    let mut rest = input;
    while let Some(start) = rest.find(open) {
        out.push_str(&rest[..start]);
        let after_open = &rest[start + open.len()..];
        if let Some(end) = after_open.find(close) {
            let inner = &after_open[..end];
            out.push_str(&f(inner));
            rest = &after_open[end + close.len()..];
        } else {
            out.push_str(&rest[start..]);
            return out;
        }
    }
    out.push_str(rest);
    out
}

fn replace_dtext_quoted_links(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut rest = input;
    while let Some(mid) = rest.find("\":[") {
        let before = &rest[..mid];
        if let Some(quote_start) = before.rfind('"') {
            let after_mid = &rest[mid + 3..];
            if let Some(close_bracket) = after_mid.find(']') {
                let label = &before[quote_start + 1..];
                let href = &after_mid[..close_bracket];
                if href.starts_with("http://") || href.starts_with("https://") {
                    out.push_str(&before[..quote_start]);
                    out.push_str(&format!("[{label}]({href})"));
                    rest = &after_mid[close_bracket + 1..];
                    continue;
                }
            }
        }
        out.push_str(&rest[..mid + 3]);
        rest = &rest[mid + 3..];
    }
    out.push_str(rest);
    out
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. Cloud Link Extractor (ported from vendor/Prisma cloud_link_extractor.dart)
// ─────────────────────────────────────────────────────────────────────────────

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CloudMediaLink {
    pub url: String,
    pub service: String,
    pub title: String,
    pub direct_stream_url: Option<String>,
    pub is_folder: bool,
    pub is_streamable: bool,
    pub detected_code: Option<String>,
}

pub fn extract_archive_code(text: &str) -> Option<String> {
    let lower = text.to_ascii_lowercase();
    for marker in ["passcode", "pass", "pw", "提取码", "пароль"] {
        let mut offset = 0;
        while let Some(pos) = lower[offset..].find(marker) {
            let abs = offset + pos + marker.len();
            if abs >= text.len() {
                break;
            }
            let after = &text[abs..];
            let trimmed_sep = after.trim_start_matches([' ', '\t', ':', '=', '-', '_', '：']);
            if trimmed_sep.len() < after.len() {
                let candidate: String = trimmed_sep
                    .chars()
                    .take_while(|c| {
                        !c.is_whitespace()
                            && !matches!(
                                c,
                                ',' | ';' | '<' | '>' | '"' | '\'' | ')' | '）' | ']' | '】'
                            )
                    })
                    .collect();
                if candidate.len() >= 2
                    && candidate.len() <= 50
                    && !candidate.to_ascii_lowercase().starts_with("http")
                    && !candidate.eq_ignore_ascii_case("none")
                {
                    return Some(candidate);
                }
            }
            offset = abs;
        }
    }
    None
}

pub fn extract_cloud_links(
    content: Option<&str>,
    source: Option<&str>,
    embed_url: Option<&str>,
    embed_title: Option<&str>,
) -> Vec<CloudMediaLink> {
    let mut results = Vec::new();
    let mut seen = HashSet::new();
    let detected_code = content.and_then(extract_archive_code);

    let mut push_url = |raw: &str, custom_title: Option<&str>| {
        let Some(clean) = clean_url(raw) else {
            return;
        };
        if !seen.insert(clean.clone()) {
            return;
        }
        if let Some(link) = classify_cloud_link(&clean, custom_title, detected_code.as_deref()) {
            results.push(link);
        }
    };

    if let Some(c) = content {
        for url in scan_http_urls(c) {
            push_url(&url, None);
        }
    }
    if let Some(s) = source {
        for url in scan_http_urls(s) {
            push_url(&url, None);
        }
    }
    if let Some(eu) = embed_url
        && !eu.trim().is_empty()
    {
        push_url(eu, embed_title);
    }

    results
}

pub fn clean_commentary_html(raw: &str) -> String {
    let mut text = raw.replace("\r\n", "\n");
    for (pat, repl) in [
        ("<br>", "\n"),
        ("<br/>", "\n"),
        ("<br />", "\n"),
        ("</p>", "\n\n"),
        ("</div>", "\n"),
        ("<li>", "• "),
        ("</li>", "\n"),
    ] {
        text = text.replace(pat, repl);
    }
    let stripped = strip_html_tags(&text);
    let decoded = decode_html_entities(&stripped);
    let mut compact = String::with_capacity(decoded.len());
    let mut blank_run = 0usize;
    for line in decoded.lines() {
        if line.trim().is_empty() {
            blank_run += 1;
            if blank_run <= 1 {
                compact.push('\n');
            }
        } else {
            blank_run = 0;
            compact.push_str(line.trim_end());
            compact.push('\n');
        }
    }
    compact.trim().to_string()
}

fn scan_http_urls(text: &str) -> Vec<String> {
    let mut out = Vec::new();
    let mut rest = text;
    while let Some(pos) = rest.find("http://").or_else(|| rest.find("https://")) {
        let start = &rest[pos..];
        let end = start
            .find(|c: char| {
                c.is_whitespace()
                    || matches!(
                        c,
                        '<' | '>' | '"' | '\'' | '{' | '}' | '|' | '\\' | '^' | '`' | '[' | ']'
                    )
            })
            .unwrap_or(start.len());
        out.push(start[..end].to_string());
        rest = &start[end..];
    }
    out
}

fn clean_url(raw: &str) -> Option<String> {
    let cleaned = raw
        .trim()
        .trim_end_matches([')', '.', ',', ';', '>', ']'])
        .to_string();
    let parsed = reqwest::Url::parse(&cleaned).ok()?;
    if matches!(parsed.scheme(), "http" | "https") {
        Some(cleaned)
    } else {
        None
    }
}

fn classify_cloud_link(
    url: &str,
    custom_title: Option<&str>,
    code: Option<&str>,
) -> Option<CloudMediaLink> {
    let parsed = reqwest::Url::parse(url).ok()?;
    let host = parsed.host_str()?.to_ascii_lowercase();
    let path = parsed.path().to_ascii_lowercase();
    let title_or = |fallback: &str| {
        custom_title
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or(fallback)
            .to_string()
    };
    let code_owned = code.map(ToOwned::to_owned);

    if host.contains("drive.google.com") {
        let is_folder = path.contains("/folders/") || url.contains("folder");
        let file_id = parsed
            .path_segments()
            .and_then(|segs| {
                let v: Vec<&str> = segs.collect();
                v.windows(2).find(|w| w[0] == "d").map(|w| w[1].to_string())
            })
            .or_else(|| {
                parsed
                    .query_pairs()
                    .find(|(k, _)| k == "id")
                    .map(|(_, v)| v.into_owned())
            });
        let direct = (!is_folder).then_some(file_id).flatten().map(|id| {
            format!(
                "{}/uc?export=download&id={id}",
                https_host(&["drive", "google", "com"])
            )
        });
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "google_drive".into(),
            title: title_or(if is_folder {
                "Google Drive Folder"
            } else {
                "Google Drive File"
            }),
            is_streamable: direct.is_some(),
            direct_stream_url: direct,
            is_folder,
            detected_code: code_owned,
        });
    }

    if host.contains("mega.nz") || host.contains("mega.co.nz") {
        let is_folder = url.contains("/folder/") || url.contains("#F!");
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "mega".into(),
            title: title_or(if is_folder {
                "MEGA Cloud Folder"
            } else {
                "MEGA Archive"
            }),
            direct_stream_url: None,
            is_folder,
            is_streamable: false,
            detected_code: code_owned,
        });
    }

    if host.contains("dropbox.com") {
        let is_folder = path.contains("/sh/") || path.contains("/folder");
        let direct = if is_folder {
            None
        } else if url.contains("?dl=0") {
            Some(url.replace("?dl=0", "?raw=1"))
        } else if url.contains("?raw=1") {
            Some(url.to_string())
        } else if url.contains('?') {
            Some(format!("{url}&raw=1"))
        } else {
            Some(format!("{url}?raw=1"))
        };
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "dropbox".into(),
            title: title_or(if is_folder {
                "Dropbox Folder"
            } else {
                "Dropbox Media"
            }),
            is_streamable: direct.is_some(),
            direct_stream_url: direct,
            is_folder,
            detected_code: code_owned,
        });
    }

    if host.contains("pixeldrain.com") {
        let is_list = path.contains("/l/");
        let file_id = parsed.path_segments().and_then(|segs| {
            let v: Vec<&str> = segs.collect();
            v.windows(2).find(|w| w[0] == "u").map(|w| w[1].to_string())
        });
        let direct =
            file_id.map(|id| format!("{}/api/file/{id}", https_host(&["pixeldrain", "com"])));
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "pixeldrain".into(),
            title: title_or(if is_list {
                "Pixeldrain Gallery"
            } else {
                "Pixeldrain Media"
            }),
            is_streamable: direct.is_some(),
            direct_stream_url: direct,
            is_folder: is_list,
            detected_code: code_owned,
        });
    }

    if host.contains("catbox.moe") {
        let is_video = matches!(
            path.rsplit('.').next().unwrap_or(""),
            "mp4" | "webm" | "mov" | "m4v"
        );
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "catbox".into(),
            title: title_or("Catbox Upload"),
            direct_stream_url: Some(url.to_string()),
            is_folder: false,
            is_streamable: is_video,
            detected_code: code_owned,
        });
    }

    if host.contains("mediafire.com") {
        let is_folder = path.contains("/folder/");
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "mediafire".into(),
            title: title_or(if is_folder {
                "MediaFire Folder"
            } else {
                "MediaFire Download"
            }),
            direct_stream_url: None,
            is_folder,
            is_streamable: false,
            detected_code: code_owned,
        });
    }

    if host.contains("gofile.io") {
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "gofile".into(),
            title: title_or("GoFile Folder / Archive"),
            direct_stream_url: None,
            is_folder: true,
            is_streamable: false,
            detected_code: code_owned,
        });
    }

    if host.contains("terabox") || host.contains("1024tera") || host.contains("dubox") {
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "terabox".into(),
            title: title_or("TeraBox Cloud Share"),
            direct_stream_url: None,
            is_folder: true,
            is_streamable: false,
            detected_code: code_owned,
        });
    }

    if matches!(
        path.rsplit('.').next().unwrap_or(""),
        "mp4" | "webm" | "mov" | "m4v" | "mkv"
    ) {
        let fname = parsed
            .path_segments()
            .and_then(|mut s| s.next_back())
            .filter(|s| !s.is_empty())
            .unwrap_or("Video Stream");
        return Some(CloudMediaLink {
            url: url.to_string(),
            service: "generic_video".into(),
            title: title_or(fname),
            direct_stream_url: Some(url.to_string()),
            is_folder: false,
            is_streamable: true,
            detected_code: code_owned,
        });
    }

    None
}

fn strip_html_tags(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut in_tag = false;
    for c in input.chars() {
        match c {
            '<' => in_tag = true,
            '>' => in_tag = false,
            _ if !in_tag => out.push(c),
            _ => {}
        }
    }
    out
}

fn decode_html_entities(input: &str) -> String {
    input
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
}

/// RPC helper for `booru.blacklist_eval`.
pub fn eval_blacklist_rpc(params: &Value) -> Value {
    let rules: Vec<String> = params
        .get("rules")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    if let Some(posts) = params.get("posts").and_then(Value::as_array) {
        let mut kept = Vec::new();
        let mut hidden_ids = Vec::new();
        for p in posts {
            let subj = BlacklistSubject::from_json(p);
            let res = evaluate_blacklist(&subj, &rules);
            if res.hidden {
                hidden_ids.push(json!({
                    "id": subj.id,
                    "matchedRules": res.matched_rules,
                }));
            } else {
                kept.push(p.clone());
            }
        }
        return json!({
            "kept": kept,
            "hidden": hidden_ids,
            "hiddenCount": hidden_ids.len(),
            "keptCount": kept.len(),
        });
    }
    let subj = BlacklistSubject::from_json(params.get("post").unwrap_or(params));
    let res = evaluate_blacklist(&subj, &rules);
    serde_json::to_value(res).unwrap_or_else(|_| json!({ "hidden": false, "matchedRules": [] }))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn blacklist_supports_and_not_or_and_metatags() {
        let post = BlacklistSubject {
            id: "12345".into(),
            source_id: "booru.danbooru".into(),
            rating: "e".into(),
            score: 15,
            width: 1200,
            height: 1600,
            file_type: "video".into(),
            tags: vec!["1girl".into(), "cat_ears".into(), "ai_generated".into()],
            tag_groups: BTreeMap::from([("artist".into(), vec!["spam_bot".into()])]),
        };

        let rules = vec![
            "# comment line".into(),
            "1girl -cat_ears".into(),
            "1girl ~dog_ears ~cat_ears".into(),
            "rating:explicit score:<20".into(),
            "source:danbooru artist:spam_bot".into(),
            "width:1000..1500 type:video".into(),
            "ai_*".into(),
        ];
        let res = evaluate_blacklist(&post, &rules);
        assert!(res.hidden);
        assert_eq!(res.matched_rules.len(), 5);
    }

    #[test]
    fn dtext_parser_handles_wiki_tags_formatting_and_quotes() {
        let base = "https://board.example.invalid";
        let src = "[quote]\nh2. Notes\n[b]Bold[/b] [[ptilopsis_(arknights)|Ptilopsis]] {{1girl}} \"Source\":[https://cdn.example.invalid]\n[/quote]";
        let md = parse_dtext_to_markdown(src, Some(base));
        assert!(md.contains("> ## Notes"));
        assert!(md.contains("**Bold**"));
        assert!(md.contains(
            "[Ptilopsis](https://board.example.invalid/wiki_pages/ptilopsis_(arknights))"
        ));
        assert!(md.contains("[1girl](https://board.example.invalid/posts?tags=1girl)"));
        assert!(md.contains("[Source](https://cdn.example.invalid)"));
    }

    #[test]
    fn cloud_link_extractor_classifies_hosts_and_detects_code() {
        let gdrive = format!(
            "{}/file/d/AbC_123/view",
            https_host(&["drive", "google", "com"])
        );
        let pdrain = format!("{}/u/XyZ987", https_host(&["pixeldrain", "com"]));
        let content = format!("Download: {gdrive} and {pdrain} (提取码: abcd)");
        let links = extract_cloud_links(Some(&content), None, None, None);
        assert_eq!(links.len(), 2);
        assert_eq!(links[0].service, "google_drive");
        assert!(
            links[0]
                .direct_stream_url
                .as_deref()
                .unwrap_or_default()
                .ends_with("/uc?export=download&id=AbC_123")
        );
        assert_eq!(links[0].detected_code.as_deref(), Some("abcd"));
        assert_eq!(links[1].service, "pixeldrain");
        assert!(
            links[1]
                .direct_stream_url
                .as_deref()
                .unwrap_or_default()
                .ends_with("/api/file/XyZ987")
        );
    }
}
