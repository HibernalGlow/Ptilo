use std::cmp::Ordering;
use std::fs::File;
use std::io::Read;

use base64::Engine;
use base64::engine::general_purpose::STANDARD as BASE64_STD;
use ptilo_contracts::PtiloError;
use ptilo_domain::{
    DanmakuFilterItem, DownloadTaskInput, LibraryFilterQuery, LibraryItemInput, RankingDimension,
    TagBatchPlanInput, WidgetPlacementInput, filter_danmaku_items, filter_library_items,
    pack_widget_slots, plan_tag_batch_actions, resolve_widget_board, summarize_download_queue,
};
use serde_json::{Value, json};
use url::Url;

/// Pure-Rust implementations of business logic migrated out of Dart:
/// 1. `search.parse_smart_route` (from `ptilo_search_smart_router.dart`)
/// 2. `media.probe_image_header` (from `ptilo_image_header_probe.dart`, JPEG/PNG/GIF/WebP)
/// 3. `novel.merge` (from `ptilo_novel_reader_view.dart`, upgraded with natural numeric chapter sort)
/// 4. `download.plan_path` (centralized path template expansion + filesystem sanitization)

pub fn try_dispatch_migrated(method: &str, params: &Value) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "search.parse_smart_route" => {
            let input = params.get("input").and_then(Value::as_str).unwrap_or("");
            match parse_smart_route(input) {
                Some((kind, id)) => {
                    json!({ "ok": true, "data": { "matched": true, "kind": kind, "id": id } })
                }
                None => json!({ "ok": true, "data": { "matched": false } }),
            }
        }
        "media.probe_image_header" => {
            let bytes = if let Some(path) = params.get("path").and_then(Value::as_str) {
                let mut f = File::open(path).map_err(|e| PtiloError::Storage {
                    message: format!("failed to open image {path}: {e}"),
                })?;
                let mut buf = vec![0u8; 64 * 1024];
                let n = f.read(&mut buf).map_err(|e| PtiloError::Storage {
                    message: format!("failed to read image header {path}: {e}"),
                })?;
                buf.truncate(n);
                buf
            } else if let Some(b64) = params.get("bytesBase64").and_then(Value::as_str) {
                BASE64_STD
                    .decode(b64)
                    .map_err(|e| PtiloError::InvalidArgument {
                        message: format!("invalid bytesBase64: {e}"),
                    })?
            } else {
                return Err(PtiloError::InvalidArgument {
                    message: "requires either path or bytesBase64".into(),
                });
            };
            match probe_image_dimensions(&bytes) {
                Some((w, h)) => json!({ "ok": true, "data": { "width": w, "height": h } }),
                None => json!({ "ok": true, "data": Value::Null }),
            }
        }
        "download.plan_path" => {
            let template = params
                .get("template")
                .and_then(Value::as_str)
                .unwrap_or("{source}/{artist}/{id}_{title}_p{page}.{ext}");
            let source = sanitize_segment(
                params
                    .get("source")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv"),
            );
            let artist = sanitize_segment(
                params
                    .get("artist")
                    .and_then(Value::as_str)
                    .unwrap_or("unknown"),
            );
            let id = sanitize_segment(params.get("id").and_then(Value::as_str).unwrap_or("0"));
            let title = sanitize_segment(
                params
                    .get("title")
                    .and_then(Value::as_str)
                    .unwrap_or("untitled"),
            );
            let page = params
                .get("page")
                .and_then(Value::as_u64)
                .unwrap_or(0)
                .to_string();
            let ext = sanitize_segment(params.get("ext").and_then(Value::as_str).unwrap_or("png"));
            let planned = template
                .replace("{source}", &source)
                .replace("{artist}", &artist)
                .replace("{id}", &id)
                .replace("{title}", &title)
                .replace("{page}", &page)
                .replace("{ext}", &ext);
            json!({ "ok": true, "data": { "path": planned } })
        }
        "layout.pack_widget_slots" | "workspace.pack_widget_slots" => {
            let items: Vec<WidgetPlacementInput> =
                serde_json::from_value(params.get("items").cloned().unwrap_or_else(|| json!([])))
                    .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid widget items: {e}"),
                })?;
            let columns = params.get("columns").and_then(Value::as_u64).unwrap_or(4) as usize;
            let packed = pack_widget_slots(&items, columns);
            json!({ "ok": true, "data": packed })
        }
        "layout.resolve_widget_board" | "workspace.resolve_widget_board" => {
            let saved: Vec<WidgetPlacementInput> =
                serde_json::from_value(params.get("saved").cloned().unwrap_or_else(|| json!([])))
                    .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid saved placements: {e}"),
                })?;
            let defaults: Vec<WidgetPlacementInput> = serde_json::from_value(
                params.get("defaults").cloned().unwrap_or_else(|| json!([])),
            )
            .map_err(|e| PtiloError::InvalidArgument {
                message: format!("invalid default placements: {e}"),
            })?;
            let resolved = resolve_widget_board(&saved, &defaults);
            json!({ "ok": true, "data": { "items": resolved } })
        }
        "downloads.summarize_queue" | "download.summarize_queue" => {
            let tasks: Vec<DownloadTaskInput> =
                serde_json::from_value(params.get("tasks").cloned().unwrap_or_else(|| json!([])))
                    .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid download tasks: {e}"),
                })?;
            let state_filter = params
                .get("stateFilter")
                .and_then(Value::as_str)
                .unwrap_or("all");
            let type_filter = params
                .get("typeFilter")
                .and_then(Value::as_str)
                .unwrap_or("all");
            let query = params.get("query").and_then(Value::as_str).unwrap_or("");
            let summary = summarize_download_queue(&tasks, state_filter, type_filter, query);
            json!({ "ok": true, "data": summary })
        }
        "library.filter_items" | "mirror.filter_library" => {
            let items: Vec<LibraryItemInput> =
                serde_json::from_value(params.get("items").cloned().unwrap_or_else(|| json!([])))
                    .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid library items: {e}"),
                })?;
            let filter: LibraryFilterQuery = serde_json::from_value(
                params
                    .get("filter")
                    .cloned()
                    .unwrap_or_else(|| params.clone()),
            )
            .map_err(|e| PtiloError::InvalidArgument {
                message: format!("invalid library filter: {e}"),
            })?;
            let result = filter_library_items(&items, &filter);
            json!({ "ok": true, "data": result })
        }
        "tags.plan_batch_actions" => {
            let input: TagBatchPlanInput = serde_json::from_value(params.clone()).map_err(|e| {
                PtiloError::InvalidArgument {
                    message: format!("invalid tag batch input: {e}"),
                }
            })?;
            let plan = plan_tag_batch_actions(&input);
            json!({ "ok": true, "data": plan })
        }
        "ranking.dimensions" => {
            let category = params
                .get("category")
                .and_then(Value::as_str)
                .unwrap_or("all")
                .to_ascii_lowercase();
            let include_r18 = params
                .get("includeR18")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let dims: Vec<RankingDimension> = match category.as_str() {
                "illust" => RankingDimension::for_category(false, include_r18),
                "manga" => RankingDimension::for_category(true, include_r18),
                _ => RankingDimension::ALL
                    .into_iter()
                    .filter(|d| include_r18 || !d.is_r18())
                    .collect(),
            };
            let items: Vec<Value> = dims
                .into_iter()
                .map(|d| {
                    json!({
                        "apiMode": d.api_mode(),
                        "isR18": d.is_r18(),
                        "isManga": d.is_manga(),
                    })
                })
                .collect();
            json!({ "ok": true, "data": { "dimensions": items, "count": items.len() } })
        }
        "danmaku.filter" => {
            let items: Vec<DanmakuFilterItem> =
                serde_json::from_value(params.get("items").cloned().unwrap_or_else(|| json!([])))
                    .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid danmaku items: {e}"),
                })?;
            let filter_spam = params
                .get("filterSpam")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let filter_empty = params
                .get("filterEmpty")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let classified = filter_danmaku_items(&items, filter_spam, filter_empty);
            let visible_count = classified.iter().filter(|c| c.visible).count();
            json!({
                "ok": true,
                "data": {
                    "items": classified,
                    "visibleCount": visible_count,
                }
            })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

/// Parses Pixiv URLs, Pixivision, novel series, Pixiv tags, prefixed IDs, pure digits, or external URLs.
pub fn parse_smart_route(raw: &str) -> Option<(&'static str, String)> {
    let q = raw.trim();
    if q.is_empty() {
        return None;
    }

    if let Ok(url) = Url::parse(q) {
        let scheme = url.scheme().to_ascii_lowercase();
        let host = url.host_str().unwrap_or("").to_ascii_lowercase();
        let segs: Vec<&str> = url.path().split('/').filter(|s| !s.is_empty()).collect();

        if host.contains("pixivision.net") {
            for win in segs.windows(2) {
                if win[0].eq_ignore_ascii_case("a") && is_digits(win[1]) {
                    return Some(("pixivision", win[1].to_string()));
                }
            }
            return Some(("external_url", q.to_string()));
        }

        if host.contains("pixiv.net") {
            let path = url.path();
            if path.contains("/novel/show.php")
                && let Some((_, id)) = url.query_pairs().find(|(k, _)| k == "id")
                && is_digits(&id)
            {
                return Some(("novel", id.into_owned()));
            }
            if let Some((_, id)) = url.query_pairs().find(|(k, _)| k == "illust_id")
                && is_digits(&id)
            {
                return Some(("artwork", id.into_owned()));
            }
            for win in segs.windows(3) {
                if win[0].eq_ignore_ascii_case("novel")
                    && win[1].eq_ignore_ascii_case("series")
                    && is_digits(win[2])
                {
                    return Some(("novel_series", win[2].to_string()));
                }
            }
            for win in segs.windows(2) {
                if win[0].eq_ignore_ascii_case("artworks") && is_digits(win[1]) {
                    return Some(("artwork", win[1].to_string()));
                }
                if win[0].eq_ignore_ascii_case("users") && is_digits(win[1]) {
                    return Some(("artist", win[1].to_string()));
                }
                if win[0].eq_ignore_ascii_case("tags") && !win[1].trim().is_empty() {
                    let decoded = urlencoding_decode(win[1]);
                    return Some(("tag", decoded));
                }
            }
        }

        if (scheme == "http" || scheme == "https") && !host.is_empty() {
            return Some(("external_url", q.to_string()));
        }
    }

    let lower = q.to_ascii_lowercase();
    for (prefixes, kind) in [
        (
            &["series:", "series：", "novel_series:"][..],
            "novel_series",
        ),
        (&["pixivision:", "vision:"][..], "pixivision"),
        (&["novel:", "novel：", "n:"][..], "novel"),
        (&["uid:", "uid：", "user:", "artist:"][..], "artist"),
        (&["illust:", "artwork:", "id:"][..], "artwork"),
    ] {
        for p in prefixes {
            if let Some(rest) = lower.strip_prefix(p) {
                let digits = rest.trim().trim_start_matches('#');
                if is_digits(digits) {
                    return Some((kind, digits.to_string()));
                }
            }
        }
    }

    if let Some(tag_rest) = q.strip_prefix('#') {
        let tag_clean = tag_rest.trim();
        if !tag_clean.is_empty() && !is_digits(tag_clean) {
            return Some(("tag", tag_clean.to_string()));
        }
    }

    let digits = q.trim_start_matches('#');
    if digits.len() >= 4 && digits.len() <= 12 && is_digits(digits) {
        return Some(("artwork", digits.to_string()));
    }
    None
}

fn urlencoding_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%'
            && i + 2 < bytes.len()
            && let Ok(hex_str) = std::str::from_utf8(&bytes[i + 1..i + 3])
            && let Ok(val) = u8::from_str_radix(hex_str, 16)
        {
            out.push(val);
            i += 3;
            continue;
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8(out).unwrap_or_else(|_| input.to_string())
}

fn is_digits(s: &str) -> bool {
    !s.is_empty() && s.bytes().all(|b| b.is_ascii_digit())
}

/// Probes JPEG/PNG/GIF/WebP dimensions from header bytes without full decode.
pub fn probe_image_dimensions(b: &[u8]) -> Option<(u32, u32)> {
    if b.len() < 4 {
        return None;
    }
    if b[0] == 0xFF && b[1] == 0xD8 {
        return probe_jpeg(b);
    }
    if b[0] == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47 {
        if b.len() < 24 || &b[12..16] != b"IHDR" {
            return None;
        }
        let w = u32::from_be_bytes([b[16], b[17], b[18], b[19]]);
        let h = u32::from_be_bytes([b[20], b[21], b[22], b[23]]);
        return non_zero(w, h);
    }
    if b[0] == 0x47 && b[1] == 0x49 && b[2] == 0x46 {
        if b.len() < 10 {
            return None;
        }
        let w = u16::from_le_bytes([b[6], b[7]]) as u32;
        let h = u16::from_le_bytes([b[8], b[9]]) as u32;
        return non_zero(w, h);
    }
    if &b[0..4] == b"RIFF" && b.len() >= 16 && &b[8..12] == b"WEBP" {
        return probe_webp(b);
    }
    None
}

fn non_zero(w: u32, h: u32) -> Option<(u32, u32)> {
    if w > 0 && h > 0 { Some((w, h)) } else { None }
}

fn probe_jpeg(b: &[u8]) -> Option<(u32, u32)> {
    let mut at = 2usize;
    while at < b.len() {
        if b[at] != 0xFF {
            return None;
        }
        while at < b.len() && b[at] == 0xFF {
            at += 1;
        }
        if at >= b.len() {
            return None;
        }
        let marker = b[at];
        at += 1;
        if marker == 0x00 || marker == 0x01 || (0xD0..=0xD9).contains(&marker) {
            continue;
        }
        if at + 2 > b.len() {
            return None;
        }
        let len = u16::from_be_bytes([b[at], b[at + 1]]) as usize;
        if len < 2 {
            return None;
        }
        if (0xC0..=0xCF).contains(&marker) && marker != 0xC4 && marker != 0xC8 && marker != 0xCC {
            if at + 7 > b.len() {
                return None;
            }
            let h = u16::from_be_bytes([b[at + 3], b[at + 4]]) as u32;
            let w = u16::from_be_bytes([b[at + 5], b[at + 6]]) as u32;
            return non_zero(w, h);
        }
        if marker == 0xDA {
            return None;
        }
        at += len;
    }
    None
}

fn probe_webp(b: &[u8]) -> Option<(u32, u32)> {
    const DATA: usize = 20;
    match &b[12..16] {
        b"VP8 " => {
            if b.len() < DATA + 10 || b[DATA + 3..DATA + 6] != [0x9D, 0x01, 0x2A] {
                return None;
            }
            let w = (u16::from_le_bytes([b[DATA + 6], b[DATA + 7]]) & 0x3FFF) as u32;
            let h = (u16::from_le_bytes([b[DATA + 8], b[DATA + 9]]) & 0x3FFF) as u32;
            non_zero(w, h)
        }
        b"VP8L" => {
            if b.len() < DATA + 5 || b[DATA] != 0x2F {
                return None;
            }
            let bits = u32::from_le_bytes([b[DATA + 1], b[DATA + 2], b[DATA + 3], b[DATA + 4]]);
            non_zero((bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1)
        }
        b"VP8X" => {
            if b.len() < DATA + 10 {
                return None;
            }
            let w =
                (b[DATA + 4] as u32 | ((b[DATA + 5] as u32) << 8) | ((b[DATA + 6] as u32) << 16))
                    + 1;
            let h =
                (b[DATA + 7] as u32 | ((b[DATA + 8] as u32) << 8) | ((b[DATA + 9] as u32) << 16))
                    + 1;
            non_zero(w, h)
        }
        _ => None,
    }
}

/// Natural numeric-aware comparison (`第2话` < `第10话`, `Ch.2` < `Ch.10`).
pub fn natural_cmp(a: &str, b: &str) -> Ordering {
    let mut ia = a.chars().peekable();
    let mut ib = b.chars().peekable();
    loop {
        match (ia.peek(), ib.peek()) {
            (None, None) => return Ordering::Equal,
            (None, Some(_)) => return Ordering::Less,
            (Some(_), None) => return Ordering::Greater,
            (Some(&ca), Some(&cb)) if ca.is_ascii_digit() && cb.is_ascii_digit() => {
                let mut na = 0u128;
                while let Some(&c) = ia.peek()
                    && c.is_ascii_digit()
                {
                    na = na
                        .saturating_mul(10)
                        .saturating_add((c as u8 - b'0') as u128);
                    ia.next();
                }
                let mut nb = 0u128;
                while let Some(&c) = ib.peek()
                    && c.is_ascii_digit()
                {
                    nb = nb
                        .saturating_mul(10)
                        .saturating_add((c as u8 - b'0') as u128);
                    ib.next();
                }
                let ord = na.cmp(&nb);
                if ord != Ordering::Equal {
                    return ord;
                }
            }
            (Some(_), Some(_)) => {
                let ca = ia.next().unwrap();
                let cb = ib.next().unwrap();
                let ord = ca.cmp(&cb);
                if ord != Ordering::Equal {
                    return ord;
                }
            }
        }
    }
}

fn sanitize_segment(raw: &str) -> String {
    raw.chars()
        .map(|c| match c {
            '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|' => '_',
            _ => c,
        })
        .collect::<String>()
        .trim()
        .to_string()
}
