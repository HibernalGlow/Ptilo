use std::collections::{HashMap, HashSet};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

/// SQLite table for Multi-Source Subscriptions (aligned with Ptilo `6d4f67d09`).
pub const DISCOVERY_AND_SUBSCRIPTIONS_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_subscriptions (
    id TEXT NOT NULL PRIMARY KEY,
    name TEXT NOT NULL DEFAULT '',
    kind TEXT NOT NULL DEFAULT 'TAG_QUERY',
    query TEXT NOT NULL DEFAULT '',
    sourceIdsJson TEXT NOT NULL DEFAULT '[]',
    cadenceMode TEXT NOT NULL DEFAULT 'ADAPTIVE',
    effectiveIntervalMinutes INTEGER NOT NULL DEFAULT 360,
    paused INTEGER NOT NULL DEFAULT 0,
    lastCheckedAt INTEGER NOT NULL DEFAULT 0,
    lastNewCount INTEGER NOT NULL DEFAULT 0,
    unreadNewCount INTEGER NOT NULL DEFAULT 0,
    totalDiscoveredCount INTEGER NOT NULL DEFAULT 0,
    totalKeptCount INTEGER NOT NULL DEFAULT 0,
    seenKeysJson TEXT NOT NULL DEFAULT '[]',
    consecutiveFailures INTEGER NOT NULL DEFAULT 0,
    lastError TEXT,
    createdAt INTEGER NOT NULL DEFAULT 0
);
"#;

pub(crate) const BOORU_TO_PIXIV_JA: &[(&str, &str)] = &[
    ("blue_eyes", "青い目"),
    ("red_eyes", "赤い目"),
    ("golden_eyes", "金瞳"),
    ("long_hair", "ロングヘア"),
    ("short_hair", "ショートヘア"),
    ("silver_hair", "銀髪"),
    ("white_hair", "白髪"),
    ("black_hair", "黒髪"),
    ("blonde_hair", "金髪"),
    ("school_uniform", "制服"),
    ("dress", "ドレス"),
    ("glasses", "眼鏡"),
    ("wings", "翼"),
    ("scenery", "風景"),
    ("landscape", "風景"),
    ("sky", "空"),
    ("sunset", "夕焼け"),
    ("night", "夜"),
    ("starry_sky", "星空"),
    ("cityscape", "街並み"),
    ("ocean", "海"),
    ("forest", "森"),
    ("snow", "雪"),
    ("rain", "雨"),
    ("cherry_blossoms", "桜"),
    ("original", "オリジナル"),
    ("arknights", "アークナイツ"),
    ("ptilopsis_(arknights)", "フィリオプシス"),
    ("ptilopsis", "フィリオプシス"),
    ("genshin_impact", "原神"),
    ("honkai:_star_rail", "崩壊スターレイル"),
    ("blue_archive", "ブルーアーカイブ"),
    ("azur_lane", "アズールレーン"),
    ("fate/grand_order", "FGO"),
    ("touhou", "東方Project"),
    ("hatsune_miku", "初音ミク"),
    ("monochrome", "モノクロ"),
    ("sketch", "落書き"),
    ("cyberpunk", "サイバーパンク"),
    ("fantasy", "ファンタジー"),
    ("mecha", "メカ"),
    ("solo", "ソロ"),
    ("wallpaper", "壁紙"),
];

pub(crate) const ZH_TO_BOORU: &[(&str, &str)] = &[
    ("蓝瞳", "blue_eyes"),
    ("红瞳", "red_eyes"),
    ("金瞳", "golden_eyes"),
    ("长发", "long_hair"),
    ("短发", "short_hair"),
    ("银发", "silver_hair"),
    ("白发", "white_hair"),
    ("黑发", "black_hair"),
    ("金发", "blonde_hair"),
    ("校服", "school_uniform"),
    ("制服", "school_uniform"),
    ("连衣裙", "dress"),
    ("眼镜", "glasses"),
    ("风景", "scenery"),
    ("星空", "starry_sky"),
    ("樱花", "cherry_blossoms"),
    ("原创", "original"),
    ("明日方舟", "arknights"),
    ("白面鸮", "ptilopsis_(arknights)"),
    ("原神", "genshin_impact"),
    ("碧蓝档案", "blue_archive"),
    ("碧蓝航线", "azur_lane"),
    ("初音未来", "hatsune_miku"),
    ("赛博朋克", "cyberpunk"),
    ("壁纸", "wallpaper"),
];

const BUILT_IN_RELATIONS: &[(&str, &str, &str, &str)] = &[
    ("fgo", "fate/grand_order", "ALIAS", "Danbooru 标准版权标签"),
    ("miku", "hatsune_miku", "ALIAS", "标准角色全称"),
    (
        "ptilopsis",
        "ptilopsis_(arknights)",
        "ALIAS",
        "Danbooru 角色消歧后缀",
    ),
    (
        "high_res",
        "highres",
        "DEPRECATED_TO",
        "Booru 规范元标签为 highres",
    ),
    (
        "1girl_solo",
        "1girl solo",
        "DEPRECATED_TO",
        "拆分为 1girl 与 solo 两个独立标签",
    ),
    (
        "school_uniform",
        "serafuku",
        "SIBLING",
        "水手服常与校服共现",
    ),
    ("blue_eyes", "long_hair", "SIBLING", "高频视觉共现标签"),
    (
        "ptilopsis_(arknights)",
        "arknights",
        "PARENT",
        "所属作品版权标签",
    ),
];

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct LocalInterestProfile {
    #[serde(default)]
    pub tag_weights: HashMap<String, f32>,
    #[serde(default)]
    pub artist_weights: HashMap<String, f32>,
    #[serde(default)]
    pub dismissed_artwork_keys: Vec<String>,
    #[serde(default)]
    pub updated_at: i64,
}

fn action_deltas(action: &str) -> (f32, f32, bool) {
    match action.trim().to_ascii_uppercase().as_str() {
        "BOOKMARK" => (3.0, 4.0, false),
        "KEEP" => (3.5, 4.5, false),
        "DOWNLOAD" => (2.5, 3.0, false),
        "VIEW_DETAIL" | "VIEW" => (0.8, 1.0, false),
        "QUICK_SKIP" | "SKIP" => (-0.5, -0.3, false),
        "NOT_INTERESTED" => (-4.0, -3.5, true),
        _ => (0.5, 0.5, false),
    }
}

pub fn record_discovery_feedback(
    profile: &mut LocalInterestProfile,
    artwork: &Value,
    action: &str,
    now_ms: i64,
) {
    let (tag_delta, artist_delta, dismiss) = action_deltas(action);
    for tag in extract_tag_names(artwork).into_iter().take(15) {
        if tag.starts_with("rating:") {
            continue;
        }
        let next = (*profile.tag_weights.get(&tag).unwrap_or(&0.0) + tag_delta).clamp(-20.0, 40.0);
        if next == 0.0 {
            profile.tag_weights.remove(&tag);
        } else {
            profile.tag_weights.insert(tag, next);
        }
    }
    if artist_delta != 0.0 {
        for artist in extract_artist_keys(artwork) {
            let next = (*profile.artist_weights.get(&artist).unwrap_or(&0.0) + artist_delta)
                .clamp(-20.0, 40.0);
            if next == 0.0 {
                profile.artist_weights.remove(&artist);
            } else {
                profile.artist_weights.insert(artist, next);
            }
        }
    }
    if dismiss && let Some(key) = canonical_key(artwork) {
        profile.dismissed_artwork_keys.retain(|k| k != &key);
        profile.dismissed_artwork_keys.insert(0, key);
        profile.dismissed_artwork_keys.truncate(500);
    }
    prune_weights(&mut profile.tag_weights, 300);
    prune_weights(&mut profile.artist_weights, 150);
    profile.updated_at = now_ms;
}

pub fn rank_discovery_for_you(
    candidates: &[Value],
    profile: &LocalInterestProfile,
    favorite_tags: &[String],
    diversity_penalty: f32,
) -> Vec<Value> {
    let dismissed: HashSet<&str> = profile
        .dismissed_artwork_keys
        .iter()
        .map(String::as_str)
        .collect();
    let fav_set: HashSet<String> = favorite_tags
        .iter()
        .map(|t| t.trim().to_lowercase())
        .filter(|t| !t.is_empty())
        .collect();

    let mut seen_keys = HashSet::new();
    let mut scored: Vec<(f32, Vec<String>, Vec<String>, Value)> = Vec::new();

    for work in candidates {
        let key = canonical_key(work).unwrap_or_default();
        if !key.is_empty() && (!seen_keys.insert(key.clone()) || dismissed.contains(key.as_str())) {
            continue;
        }
        let mut score = 0.0f32;
        let mut reasons: Vec<String> = Vec::new();
        let mut matched_pos: Vec<(String, f32)> = Vec::new();

        let best_artist = extract_artist_keys(work)
            .into_iter()
            .filter_map(|a| profile.artist_weights.get(&a).map(|&w| (a, w)))
            .max_by(|a, b| a.1.total_cmp(&b.1));
        if let Some((artist, w)) = best_artist {
            score += w;
            if w >= 2.0 {
                reasons.push(format!("因为你常收藏画师「{artist}」"));
            }
        }

        let mut seen_tags = HashSet::new();
        for tag in extract_tag_names(work) {
            if !seen_tags.insert(tag.clone()) {
                continue;
            }
            if let Some(&w) = profile.tag_weights.get(&tag)
                && w != 0.0
            {
                score += w;
                if w > 0.0 {
                    matched_pos.push((tag.clone(), w));
                }
            }
            if fav_set.contains(&tag) {
                score += 2.0;
                if !matched_pos.iter().any(|(t, _)| t == &tag) {
                    matched_pos.push((tag, 2.0));
                }
            }
        }

        matched_pos.sort_by(|a, b| b.1.total_cmp(&a.1));
        let top_tags: Vec<String> = matched_pos.into_iter().take(2).map(|(t, _)| t).collect();
        if !top_tags.is_empty() {
            reasons.push(format!("匹配你的偏好标签：{}", top_tags.join(" / ")));
        }

        let raw_score = work
            .get("score")
            .or_else(|| work.get("totalBookmarks"))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        if raw_score > 0 {
            score += ((raw_score as f64 + 1.0).ln() * 0.65) as f32;
        }
        if reasons.is_empty() {
            if raw_score >= 100 {
                reasons.push(format!("高热度精选作品（★ {raw_score}）"));
            } else {
                reasons.push("跨图源新鲜发现".into());
            }
        }
        reasons.truncate(2);
        scored.push((score, reasons, top_tags, work.clone()));
    }

    scored.sort_by(|a, b| b.0.total_cmp(&a.0));
    if diversity_penalty <= 0.0 || scored.len() <= 2 {
        return scored
            .into_iter()
            .map(|(s, r, m, w)| json!({ "artwork": w, "score": s, "reasons": r, "matchedTags": m }))
            .collect();
    }

    let mut remaining = scored;
    let mut ordered = Vec::with_capacity(remaining.len());
    let mut artist_counts: HashMap<String, usize> = HashMap::new();

    while !remaining.is_empty() {
        let mut best_idx = 0usize;
        let mut best_adj = f32::NEG_INFINITY;
        for (i, item) in remaining.iter().enumerate() {
            let repeat = extract_artist_keys(&item.3)
                .first()
                .and_then(|a| artist_counts.get(a))
                .copied()
                .unwrap_or(0);
            let adj = item.0 - (repeat as f32) * diversity_penalty;
            if adj > best_adj {
                best_adj = adj;
                best_idx = i;
            }
        }
        let chosen = remaining.remove(best_idx);
        if let Some(a) = extract_artist_keys(&chosen.3).first() {
            *artist_counts.entry(a.clone()).or_insert(0) += 1;
        }
        ordered.push(json!({
            "artwork": chosen.3,
            "score": best_adj,
            "reasons": chosen.1,
            "matchedTags": chosen.2,
        }));
    }
    ordered
}

/// Maps a raw tag query across Pixiv / Booru sources with safe degradation.
pub fn map_query_for_source(raw_query: &str, source_id: &str, engine_type: Option<&str>) -> Value {
    map_query_for_source_with_dict(raw_query, source_id, engine_type, None)
}

fn lookup_dict_mapped_token(
    dict: &ptilo_dictionary::DictionaryStore,
    bare: &str,
    norm: &str,
    source_id: &str,
    is_pixiv: bool,
) -> Option<(String, &'static str)> {
    if is_pixiv {
        if let Ok(Some(card)) = dict.lookup("pixiv", None, bare, "zh_CN")
            && card.canonical_tag != bare
        {
            return Some((card.canonical_tag, "Dictionary → Pixiv 规范标签"));
        }
        for src in ["danbooru", "e621", "gelbooru"] {
            if let Ok(links) = dict.cross_site_links(src, "pixiv", norm)
                && let Some(first) = links.first()
                && !first.target_canonical.is_empty()
            {
                return Some((
                    first.target_canonical.clone(),
                    "Dictionary cross_links → Pixiv",
                ));
            }
        }
        if let Ok(hits) = dict.search("pixiv", None, bare, "zh_CN", 5) {
            for card in hits {
                if card
                    .preferred_display
                    .as_ref()
                    .is_some_and(|d| d.display_name.eq_ignore_ascii_case(bare))
                    || card.aliases.iter().any(|a| a.eq_ignore_ascii_case(bare))
                {
                    return Some((card.raw_tag, "Dictionary → Pixiv 原始标签"));
                }
            }
        }
        return None;
    }

    let (site_ns, sub_scope) = ptilo_dictionary::normalize_site_scope(source_id, None);
    let svc_opt = (!sub_scope.is_empty()).then_some(sub_scope.as_str());
    if let Ok(Some(card)) = dict.lookup(&site_ns, svc_opt, bare, "zh_CN")
        && card.canonical_tag != bare
    {
        return Some((card.canonical_tag, "Dictionary → Booru/站点规范标签"));
    }
    if let Ok(hits) = dict.search(&site_ns, svc_opt, bare, "zh_CN", 5) {
        for card in hits {
            if card
                .translations
                .iter()
                .any(|t| t.display_name.eq_ignore_ascii_case(bare))
                || card.aliases.iter().any(|a| a.eq_ignore_ascii_case(bare))
            {
                return Some((card.canonical_tag, "Dictionary → 规范原始标签"));
            }
        }
    }
    if let Ok(links) = dict.cross_site_links("pixiv", &site_ns, bare)
        && let Some(first) = links.first()
        && !first.target_canonical.is_empty()
    {
        return Some((
            first.target_canonical.clone(),
            "Dictionary cross_links → 站点标签",
        ));
    }
    None
}

/// Maps a raw tag query across Pixiv / Booru sources using `DictionaryStore` first,
/// falling back to built-in seed tables.
pub fn map_query_for_source_with_dict(
    raw_query: &str,
    source_id: &str,
    engine_type: Option<&str>,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
) -> Value {
    let tokens: Vec<&str> = raw_query
        .split_whitespace()
        .filter(|t| !t.is_empty())
        .collect();
    if tokens.is_empty() {
        return json!({
            "sourceId": source_id,
            "effectiveQuery": "",
            "status": "EXACT_MATCH",
            "mappings": [],
            "degradedConditions": [],
        });
    }
    let is_pixiv = source_id.eq_ignore_ascii_case("pixiv");
    let eng = engine_type.unwrap_or("").to_ascii_lowercase();
    let is_wallhaven = eng == "wallhaven";
    let is_anime_pic = eng == "anime_pictures";

    let mut mapped_tokens = Vec::new();
    let mut mappings = Vec::new();
    let mut degraded = Vec::new();
    let mut translated_count = 0usize;

    for raw in tokens {
        let negated = raw.starts_with('-') && raw.len() > 1;
        let bare = if negated { &raw[1..] } else { raw };
        let norm = bare.to_lowercase();
        let is_meta = ["score:", "order:", "rating:", "width:", "height:"]
            .iter()
            .any(|p| norm.starts_with(p));

        if is_meta && (is_pixiv || is_wallhaven || is_anime_pic) {
            degraded.push(format!("已降级忽略不支持条件「{raw}」"));
            mappings
                .push(json!({ "originalTag": raw, "mappedTag": "", "status": "PARTIAL_DEGRADED" }));
            continue;
        }
        if negated && (is_pixiv || is_anime_pic) {
            degraded.push(format!("「{raw}」将转由本地结果过滤器排除"));
            mappings
                .push(json!({ "originalTag": raw, "mappedTag": "", "status": "PARTIAL_DEGRADED" }));
            continue;
        }

        if is_pixiv {
            if let Some(d) = dict
                && let Some((mapped, note)) =
                    lookup_dict_mapped_token(d, bare, &norm, source_id, true)
            {
                mapped_tokens.push(mapped.clone());
                translated_count += 1;
                mappings.push(json!({ "originalTag": raw, "mappedTag": mapped, "status": "TRANSLATED_MAPPING", "note": note }));
            } else if let Some(&(_, ja)) = BOORU_TO_PIXIV_JA.iter().find(|&&(b, _)| b == norm) {
                mapped_tokens.push(ja.to_string());
                translated_count += 1;
                mappings.push(json!({ "originalTag": raw, "mappedTag": ja, "status": "TRANSLATED_MAPPING", "note": "Booru → Pixiv 日文标签" }));
            } else {
                let spaced = bare.replace('_', " ");
                let changed = spaced != bare;
                if changed {
                    translated_count += 1;
                }
                mapped_tokens.push(spaced.clone());
                mappings.push(json!({
                    "originalTag": raw,
                    "mappedTag": spaced,
                    "status": if changed { "TRANSLATED_MAPPING" } else { "EXACT_MATCH" }
                }));
            }
        } else {
            let dict_hit =
                dict.and_then(|d| lookup_dict_mapped_token(d, bare, &norm, source_id, false));
            if let Some((booru, note)) = dict_hit {
                let final_tok = if negated { format!("-{booru}") } else { booru };
                mapped_tokens.push(final_tok.clone());
                translated_count += 1;
                mappings.push(json!({ "originalTag": raw, "mappedTag": final_tok, "status": "TRANSLATED_MAPPING", "note": note }));
            } else {
                let mapped = ZH_TO_BOORU
                    .iter()
                    .find(|&&(zh, _)| zh == norm)
                    .map(|&(_, b)| b)
                    .or_else(|| {
                        BOORU_TO_PIXIV_JA
                            .iter()
                            .find(|&&(_, ja)| ja.to_lowercase() == norm)
                            .map(|&(b, _)| b)
                    });
                if let Some(booru) = mapped {
                    let final_tok = if negated {
                        format!("-{booru}")
                    } else {
                        booru.to_string()
                    };
                    mapped_tokens.push(final_tok.clone());
                    translated_count += 1;
                    mappings.push(json!({ "originalTag": raw, "mappedTag": final_tok, "status": "TRANSLATED_MAPPING", "note": "中文/日文 → Booru 规范标签" }));
                } else {
                    let final_tok = if negated {
                        format!("-{bare}")
                    } else {
                        bare.to_string()
                    };
                    mapped_tokens.push(final_tok.clone());
                    mappings.push(
                        json!({ "originalTag": raw, "mappedTag": final_tok, "status": "EXACT_MATCH" }),
                    );
                }
            }
        }
    }

    let status = if mapped_tokens.is_empty() && !degraded.is_empty() {
        "UNSUPPORTED"
    } else if !degraded.is_empty() {
        "PARTIAL_DEGRADED"
    } else if translated_count > 0 {
        "TRANSLATED_MAPPING"
    } else {
        "EXACT_MATCH"
    };

    json!({
        "sourceId": source_id,
        "effectiveQuery": mapped_tokens.join(" "),
        "status": status,
        "mappings": mappings,
        "degradedConditions": degraded,
    })
}

pub fn analyze_tag_hints(raw_query: &str, known_tags: &[String]) -> Vec<Value> {
    let mut vocab: HashSet<String> = BOORU_TO_PIXIV_JA
        .iter()
        .map(|&(b, _)| b.to_string())
        .collect();
    for t in known_tags {
        let low = t.trim().to_lowercase();
        if low.len() >= 3 {
            vocab.insert(low);
        }
    }

    let mut seen = HashSet::new();
    let mut hints = Vec::new();
    for raw in raw_query.split_whitespace() {
        let bare = raw.trim_start_matches('-').trim();
        let lower = bare.to_lowercase();
        if lower.len() < 2 || !seen.insert(lower.clone()) {
            continue;
        }
        if let Some(&(_, target, kind, note)) = BUILT_IN_RELATIONS
            .iter()
            .find(|&&(src, _, k, _)| src == lower && (k == "ALIAS" || k == "DEPRECATED_TO"))
        {
            hints.push(json!({
                "originalTag": bare,
                "kind": if kind == "DEPRECATED_TO" { "DEPRECATED" } else { "ALIAS" },
                "suggestedTag": target,
                "reason": note,
            }));
            continue;
        }
        if !vocab.contains(&lower) && lower.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
            let best = vocab
                .iter()
                .filter(|cand| cand.len().abs_diff(lower.len()) <= 2)
                .map(|cand| (cand, levenshtein(&lower, cand)))
                .filter(|&(_, d)| (1..=2).contains(&d))
                .min_by_key(|&(_, d)| d);
            if let Some((cand, _)) = best {
                hints.push(json!({
                    "originalTag": bare,
                    "kind": "SPELLING",
                    "suggestedTag": cand,
                    "reason": format!("可能拼写有误，是否想搜「{cand}」？"),
                }));
            }
        }
    }
    hints
}

pub fn compute_next_subscription_interval(
    mode: &str,
    new_count: i64,
    prev_min: i64,
    failed: bool,
) -> i64 {
    let fixed = match mode.to_ascii_uppercase().as_str() {
        "HOURLY" => Some(60),
        "EVERY_6_HOURS" => Some(360),
        "DAILY" => Some(1440),
        "WEEKLY" => Some(10080),
        _ => None,
    };
    if let Some(f) = fixed {
        return if failed { (f * 2).min(10080) } else { f };
    }
    if failed {
        return (prev_min.max(60) * 2).min(4320);
    }
    match new_count {
        n if n >= 10 => 60,
        3..=9 => 240,
        1..=2 => 720,
        _ => (prev_min.max(360) * 3 / 2).min(4320),
    }
}

pub fn try_dispatch_discovery_and_tags(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "discovery.feedback" => {
            let mut profile = load_profile(conn)?;
            let artwork = params.get("artwork").unwrap_or(params);
            let action = params
                .get("action")
                .and_then(Value::as_str)
                .unwrap_or("VIEW");
            record_discovery_feedback(&mut profile, artwork, action, now_ms);
            save_profile(conn, &profile, now_ms)?;
            json!({ "ok": true, "data": profile })
        }
        "discovery.rank" => {
            let profile = load_profile(conn)?;
            let candidates = params
                .get("candidates")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let favs = str_vec(params.get("favoriteTags"));
            let penalty = params
                .get("diversityPenalty")
                .and_then(Value::as_f64)
                .unwrap_or(2.5) as f32;
            let ranked = rank_discovery_for_you(&candidates, &profile, &favs, penalty);
            json!({ "ok": true, "data": { "count": ranked.len(), "items": ranked } })
        }
        "tags.map_query" => {
            let q = params.get("query").and_then(Value::as_str).unwrap_or("");
            let sid = params
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv");
            let eng = params.get("engineType").and_then(Value::as_str);
            json!({ "ok": true, "data": map_query_for_source(q, sid, eng) })
        }
        "tags.analyze_hints" => {
            let q = params.get("query").and_then(Value::as_str).unwrap_or("");
            let known = str_vec(params.get("knownTags"));
            json!({ "ok": true, "data": analyze_tag_hints(q, &known) })
        }
        "tags.cooccurrence" => {
            let anchor = params
                .get("anchorTag")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim()
                .to_lowercase();
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(20)
                .max(1) as usize;
            let works = params
                .get("artworks")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let mut counts: HashMap<String, usize> = HashMap::new();
            let mut anchor_works = 0usize;
            for w in &works {
                let tags = extract_tag_names(w);
                if tags.iter().any(|t| t == &anchor) {
                    anchor_works += 1;
                    let mut seen = HashSet::new();
                    for t in tags {
                        if t != anchor && seen.insert(t.clone()) {
                            *counts.entry(t).or_insert(0) += 1;
                        }
                    }
                }
            }
            let mut list: Vec<(String, usize)> = counts.into_iter().collect();
            list.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
            let items: Vec<Value> = list
                .into_iter()
                .take(limit)
                .map(|(tag, c)| json!({ "tag": tag, "cooccurrenceCount": c, "totalAnchorWorks": anchor_works }))
                .collect();
            json!({ "ok": true, "data": { "anchorTag": anchor, "totalAnchorWorks": anchor_works, "items": items } })
        }
        "subscription.list" => {
            let items = list_subscriptions(conn)?;
            json!({ "ok": true, "data": items })
        }
        "subscription.upsert" => {
            let id = params
                .get("id")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| format!("sub_{now_ms}"));
            let name = params
                .get("name")
                .and_then(Value::as_str)
                .unwrap_or("未命名订阅");
            let kind = params
                .get("kind")
                .and_then(Value::as_str)
                .unwrap_or("TAG_QUERY");
            let query = params.get("query").and_then(Value::as_str).unwrap_or("");
            let sources = serde_json::to_string(params.get("sourceIds").unwrap_or(&json!([])))
                .unwrap_or_else(|_| "[]".into());
            let mode = params
                .get("cadenceMode")
                .and_then(Value::as_str)
                .unwrap_or("ADAPTIVE");
            let interval = params
                .get("effectiveIntervalMinutes")
                .and_then(Value::as_i64)
                .unwrap_or(360);
            let paused = i64::from(
                params
                    .get("paused")
                    .and_then(Value::as_bool)
                    .unwrap_or(false),
            );
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_subscriptions \
                 (id, name, kind, query, sourceIdsJson, cadenceMode, effectiveIntervalMinutes, paused, createdAt) \
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9);",
                params![id, name, kind, query, sources, mode, interval, paused, now_ms],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "id": id, "name": name, "effectiveIntervalMinutes": interval } })
        }
        "subscription.record_check" => {
            let id = params.get("id").and_then(Value::as_str).unwrap_or("");
            let new_count = params.get("newCount").and_then(Value::as_i64).unwrap_or(0);
            let failed = params
                .get("failed")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let row: Option<(String, i64, i64, i64)> = conn
                .query_row(
                    "SELECT cadenceMode, effectiveIntervalMinutes, totalDiscoveredCount, totalKeptCount \
                     FROM ptilo_subscriptions WHERE id = ?1;",
                    params![id],
                    |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)),
                )
                .optional()
                .map_err(sql_err)?;
            let (mode, prev_int, discovered, kept) = row.ok_or_else(|| PtiloError::NotFound {
                message: format!("subscription not found: {id}"),
            })?;
            let next_int = compute_next_subscription_interval(&mode, new_count, prev_int, failed);
            let next_disc = discovered + new_count.max(0);
            conn.execute(
                "UPDATE ptilo_subscriptions SET effectiveIntervalMinutes = ?1, lastCheckedAt = ?2, \
                 lastNewCount = ?3, unreadNewCount = unreadNewCount + ?3, totalDiscoveredCount = ?4 \
                 WHERE id = ?5;",
                params![next_int, now_ms, new_count.max(0), next_disc, id],
            )
            .map_err(sql_err)?;
            let advice = if next_disc >= 30 && (kept as f64 / next_disc as f64) < 0.05 {
                Some("建议补充排除标签（如 -sketch / -monochrome）或降低检查频率")
            } else {
                None
            };
            json!({
                "ok": true,
                "data": {
                    "id": id,
                    "nextIntervalMinutes": next_int,
                    "totalDiscoveredCount": next_disc,
                    "qualityAdvice": advice,
                }
            })
        }
        "subscription.delete" => {
            let id = params.get("id").and_then(Value::as_str).unwrap_or("");
            conn.execute(
                "DELETE FROM ptilo_subscriptions WHERE id = ?1;",
                params![id],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "id": id, "deleted": true } })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn load_profile(conn: &Connection) -> Result<LocalInterestProfile, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__discovery_profile__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(raw
        .and_then(|s| serde_json::from_str(&s).ok())
        .unwrap_or_default())
}

fn save_profile(
    conn: &Connection,
    profile: &LocalInterestProfile,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let encoded = serde_json::to_string(profile).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__discovery_profile__', ?1, ?2);",
        params![encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn list_subscriptions(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT id, name, kind, query, sourceIdsJson, cadenceMode, effectiveIntervalMinutes, \
                    paused, lastCheckedAt, lastNewCount, unreadNewCount, totalDiscoveredCount, totalKeptCount \
             FROM ptilo_subscriptions ORDER BY createdAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            let sources: Value =
                serde_json::from_str(&r.get::<_, String>(4)?).unwrap_or_else(|_| json!([]));
            Ok(json!({
                "id": r.get::<_, String>(0)?,
                "name": r.get::<_, String>(1)?,
                "kind": r.get::<_, String>(2)?,
                "query": r.get::<_, String>(3)?,
                "sourceIds": sources,
                "cadenceMode": r.get::<_, String>(5)?,
                "effectiveIntervalMinutes": r.get::<_, i64>(6)?,
                "paused": r.get::<_, i64>(7)? != 0,
                "lastCheckedAt": r.get::<_, i64>(8)?,
                "lastNewCount": r.get::<_, i64>(9)?,
                "unreadNewCount": r.get::<_, i64>(10)?,
                "totalDiscoveredCount": r.get::<_, i64>(11)?,
                "totalKeptCount": r.get::<_, i64>(12)?,
            }))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r.map_err(sql_err)?);
    }
    Ok(out)
}

fn canonical_key(work: &Value) -> Option<String> {
    if let Some(k) = work
        .get("canonicalKey")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
    {
        return Some(k.to_string());
    }
    work.get("id").and_then(|v| {
        v.as_str()
            .map(ToOwned::to_owned)
            .or_else(|| v.as_i64().map(|n| n.to_string()))
    })
}

fn extract_tag_names(work: &Value) -> Vec<String> {
    let mut out = Vec::new();
    if let Some(arr) = work.get("tags").and_then(Value::as_array) {
        for t in arr {
            if let Some(s) = t.as_str() {
                let n = s.trim().to_lowercase();
                if !n.is_empty() {
                    out.push(n);
                }
            } else if let Some(s) = t.get("name").and_then(Value::as_str) {
                let n = s.trim().to_lowercase();
                if !n.is_empty() {
                    out.push(n);
                }
            }
        }
    }
    out
}

fn extract_artist_keys(work: &Value) -> Vec<String> {
    let mut out = Vec::new();
    if let Some(a) = work.get("authorName").and_then(Value::as_str) {
        let n = a.trim().to_lowercase();
        if !n.is_empty() {
            out.push(n);
        }
    }
    out
}

fn prune_weights(map: &mut HashMap<String, f32>, limit: usize) {
    if map.len() <= limit {
        return;
    }
    let mut entries: Vec<(String, f32)> = map.drain().collect();
    entries.sort_by(|a, b| b.1.abs().total_cmp(&a.1.abs()));
    entries.truncate(limit);
    *map = entries.into_iter().collect();
}

fn levenshtein(a: &str, b: &str) -> usize {
    let ac: Vec<char> = a.chars().collect();
    let bc: Vec<char> = b.chars().collect();
    let mut dp: Vec<usize> = (0..=bc.len()).collect();
    for i in 1..=ac.len() {
        let mut prev = dp[0];
        dp[0] = i;
        for j in 1..=bc.len() {
            let temp = dp[j];
            let cost = usize::from(ac[i - 1] != bc[j - 1]);
            dp[j] = (dp[j] + 1).min(dp[j - 1] + 1).min(prev + cost);
            prev = temp;
        }
    }
    dp[bc.len()]
}

fn str_vec(v: Option<&Value>) -> Vec<String> {
    v.and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default()
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
