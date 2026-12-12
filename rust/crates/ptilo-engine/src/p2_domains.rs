use std::collections::{BTreeMap, HashMap, HashSet};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

use crate::settings_compat::{read_bool_setting, read_string_setting};

pub const P2_DOMAINS_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_recommended_artist_batches (
    accountId INTEGER NOT NULL,
    batchId TEXT NOT NULL,
    generation INTEGER NOT NULL DEFAULT 0,
    itemsJson TEXT NOT NULL,
    createdAt INTEGER NOT NULL,
    PRIMARY KEY(accountId, batchId)
);
CREATE TABLE IF NOT EXISTS ptilo_recommended_artist_cache (
    accountId INTEGER NOT NULL,
    cacheKey TEXT NOT NULL,
    generation INTEGER NOT NULL DEFAULT 0,
    previewCount INTEGER NOT NULL DEFAULT 3,
    payloadJson TEXT NOT NULL,
    updatedAt INTEGER NOT NULL,
    PRIMARY KEY(accountId, cacheKey)
);
CREATE TABLE IF NOT EXISTS ptilo_ugoira_cache_index (
    illustId INTEGER NOT NULL PRIMARY KEY,
    filePath TEXT NOT NULL,
    byteSize INTEGER NOT NULL DEFAULT 0,
    checksum TEXT NOT NULL DEFAULT '',
    corrupt INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS ptilo_collected_ranking_snapshots (
    presetId TEXT NOT NULL PRIMARY KEY,
    lastCollectedAt INTEGER NOT NULL DEFAULT 0,
    cooldownSec INTEGER NOT NULL DEFAULT 300,
    mode TEXT NOT NULL DEFAULT 'incremental',
    snapshotJson TEXT NOT NULL DEFAULT '[]'
);
"#;

pub const P2_SUPPORTED_METHODS: &[&str] = &[
    "recommended_artists.save_batch",
    "recommended_artists.load",
    "recommended_artists.cache_put",
    "recommended_artists.cache_get",
    "tags.compose_detail_search",
    "tags.tokenize_paste",
    "tags.parse_prime_json",
    "danmaku.schedule_regions",
    "danmaku.detect_language",
    "ugoira.schedule_frame",
    "ugoira.quantize_gif_delays",
    "ugoira.cache_put",
    "ugoira.cache_get",
    "ugoira.cache_prune_corrupt",
    "ugoira.rife_status",
    "download.resolve_export_route",
    "novel.parse_embedded_images",
    "novel.search_text",
    "quick_review.recall_candidates",
    "search.unified_merge",
    "pool.rank_growth_and_dedup",
    "ranking.collected_snapshot",
];

pub fn try_dispatch_p2_domains(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        // GAP-WS-005 / GAP-DISC-008: Recommended artists batches & account-isolated cache
        "recommended_artists.save_batch" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let generation = params
                .get("generation")
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let active_gen = params
                .get("activeGeneration")
                .and_then(Value::as_i64)
                .unwrap_or(generation);
            if generation < active_gen {
                return Ok(Some(envelope(json!({
                    "dropped": true,
                    "reason": "stale_generation",
                    "accountId": aid,
                }))));
            }
            let batch_id = params
                .get("batchId")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| format!("rec_art_{now_ms}"));
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let preview_limit = params
                .get("previewCount")
                .and_then(Value::as_u64)
                .unwrap_or(3)
                .clamp(1, 10) as usize;
            let trimmed: Vec<Value> = items
                .into_iter()
                .map(|mut item| {
                    if let Some(obj) = item.as_object_mut()
                        && let Some(previews) = obj.get_mut("illusts").and_then(Value::as_array_mut)
                    {
                        previews.truncate(preview_limit);
                    }
                    item
                })
                .collect();
            let items_json = serde_json::to_string(&trimmed).unwrap_or_else(|_| "[]".into());
            let mut warning: Option<String> = None;
            if let Err(e) = conn.execute(
                "INSERT OR REPLACE INTO ptilo_recommended_artist_batches \
                 (accountId, batchId, generation, itemsJson, createdAt) VALUES (?1,?2,?3,?4,?5);",
                params![aid, batch_id, generation, items_json, now_ms],
            ) {
                warning = Some(format!("persist_failed: {e}"));
            }
            envelope(json!({
                "dropped": false,
                "accountId": aid,
                "batchId": batch_id,
                "count": trimmed.len(),
                "items": trimmed,
                "warning": warning,
            }))
        }
        "recommended_artists.load" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let limit = params
                .get("limit")
                .and_then(Value::as_i64)
                .unwrap_or(20)
                .clamp(1, 100);
            let mut stmt = conn
                .prepare(
                    "SELECT batchId, generation, itemsJson, createdAt \
                     FROM ptilo_recommended_artist_batches \
                     WHERE accountId = ?1 ORDER BY createdAt DESC LIMIT ?2;",
                )
                .map_err(sql_err)?;
            let mut batches = Vec::new();
            for row in stmt
                .query_map(params![aid, limit], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, i64>(1)?,
                        r.get::<_, String>(2)?,
                        r.get::<_, i64>(3)?,
                    ))
                })
                .map_err(sql_err)?
            {
                let (bid, gen_num, raw, ts) = row.map_err(sql_err)?;
                let items: Value = serde_json::from_str(&raw).unwrap_or_else(|_| json!([]));
                batches.push(json!({
                    "batchId": bid,
                    "generation": gen_num,
                    "items": items,
                    "createdAt": ts,
                }));
            }
            let feed_layout =
                read_string_setting(conn, "browsing.recommendedArtistsFeedLayout", "cards");
            let refresh_on_enter = read_bool_setting(
                conn,
                "browsing.refreshRecommendedArtistsOnFollowingEnter",
                false,
            );
            envelope(json!({
                "accountId": aid,
                "batches": batches,
                "recommendedArtistsFeedLayout": feed_layout,
                "refreshRecommendedArtistsOnFollowingEnter": refresh_on_enter,
            }))
        }
        "recommended_artists.cache_put" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let key = params
                .get("cacheKey")
                .and_then(Value::as_str)
                .unwrap_or("default");
            let generation = params
                .get("generation")
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let preview_count = params
                .get("previewCount")
                .and_then(Value::as_i64)
                .unwrap_or(3)
                .clamp(1, 10);
            let current_gen: Option<i64> = conn
                .query_row(
                    "SELECT generation FROM ptilo_recommended_artist_cache WHERE accountId = ?1 AND cacheKey = ?2;",
                    params![aid, key],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
            if let Some(cg) = current_gen
                && generation < cg
            {
                return Ok(Some(envelope(json!({
                    "written": false,
                    "dropped": true,
                    "reason": "stale_generation",
                }))));
            }
            let payload = serde_json::to_string(params.get("items").unwrap_or(&json!([])))
                .unwrap_or_else(|_| "[]".into());
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_recommended_artist_cache \
                 (accountId, cacheKey, generation, previewCount, payloadJson, updatedAt) \
                 VALUES (?1,?2,?3,?4,?5,?6);",
                params![aid, key, generation, preview_count, payload, now_ms],
            )
            .map_err(sql_err)?;
            envelope(
                json!({ "written": true, "dropped": false, "accountId": aid, "cacheKey": key }),
            )
        }
        "recommended_artists.cache_get" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let key = params
                .get("cacheKey")
                .and_then(Value::as_str)
                .unwrap_or("default");
            let ttl_ms = params
                .get("ttlMs")
                .and_then(Value::as_i64)
                .unwrap_or(600_000);
            let row: Option<(i64, i64, String, i64)> = conn
                .query_row(
                    "SELECT generation, previewCount, payloadJson, updatedAt \
                     FROM ptilo_recommended_artist_cache WHERE accountId = ?1 AND cacheKey = ?2;",
                    params![aid, key],
                    |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)),
                )
                .optional()
                .map_err(sql_err)?;
            if let Some((gen_num, pcnt, raw, ts)) = row {
                let expired = ttl_ms > 0 && now_ms - ts > ttl_ms;
                let items: Value = serde_json::from_str(&raw).unwrap_or_else(|_| json!([]));
                envelope(json!({
                    "hit": !expired,
                    "expired": expired,
                    "generation": gen_num,
                    "previewCount": pcnt,
                    "items": if expired { json!([]) } else { items },
                }))
            } else {
                envelope(json!({ "hit": false, "expired": false, "items": [] }))
            }
        }

        // GAP-DET-010: Detail multi-tag compose search
        "tags.compose_detail_search" => {
            let current = extract_str_list(params.get("selected"));
            let toggle = params.get("toggleTag").and_then(Value::as_str);
            let mut result: Vec<String> = Vec::new();
            let mut seen = HashSet::new();
            for t in current {
                let trimmed = t.trim();
                if !trimmed.is_empty() && seen.insert(trimmed.to_string()) {
                    result.push(trimmed.to_string());
                }
            }
            if let Some(tg) = toggle {
                let trimmed = tg.trim();
                if !trimmed.is_empty() {
                    if let Some(pos) = result.iter().position(|x| x == trimmed) {
                        result.remove(pos);
                    } else {
                        result.push(trimmed.to_string());
                    }
                }
            }
            let query = result.join(" ");
            envelope(json!({
                "selected": result,
                "query": query,
                "count": result.len(),
            }))
        }

        // GAP-TAG-011: Paste tokenization & dedup
        "tags.tokenize_paste" => {
            let raw = params.get("text").and_then(Value::as_str).unwrap_or("");
            let existing = extract_str_list(params.get("existing"));
            let mut out: Vec<String> = Vec::new();
            let mut seen = HashSet::new();
            for e in existing {
                let t = e.trim();
                if !t.is_empty() && seen.insert(t.to_ascii_lowercase()) {
                    out.push(t.to_string());
                }
            }
            let mut added = Vec::new();
            for token in raw.split(|c: char| c.is_whitespace() || c == ',' || c == '，' || c == ';')
            {
                let t = token.trim().trim_start_matches('#');
                if !t.is_empty() && seen.insert(t.to_ascii_lowercase()) {
                    out.push(t.to_string());
                    added.push(t.to_string());
                }
            }
            envelope(json!({
                "tags": out,
                "added": added,
                "query": out.join(" "),
            }))
        }

        // GAP-TAG-012: Prime tags JSON parser + settings truth source
        "tags.parse_prime_json" => {
            let raw_input = params
                .get("json")
                .and_then(Value::as_str)
                .map(ToOwned::to_owned);
            let raw = raw_input
                .unwrap_or_else(|| read_string_setting(conn, "search.primeTagsJson", "[]"));
            let parsed = parse_prime_tags_json(&raw);
            envelope(json!({
                "tags": parsed,
                "count": parsed.len(),
            }))
        }

        // GAP-DET-014: Danmaku multi-region scheduler + empty-text independent switch
        "danmaku.schedule_regions" => {
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let allow_empty_text = params
                .get("allowEmptyText")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let regions: Vec<String> = {
                let r = extract_str_list(params.get("regions"));
                if r.is_empty() {
                    vec!["top".into(), "middle".into(), "bottom".into()]
                } else {
                    r
                }
            };
            let tracks_per_region = params
                .get("tracksPerRegion")
                .and_then(Value::as_u64)
                .unwrap_or(3)
                .clamp(1, 12) as usize;
            let mut scheduled = Vec::new();
            let mut dropped_empty = 0usize;
            for (idx, item) in items.iter().enumerate() {
                let text = item
                    .get("text")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                if text.is_empty() && !allow_empty_text {
                    dropped_empty += 1;
                    continue;
                }
                let region = &regions[idx % regions.len()];
                let track = (idx / regions.len()) % tracks_per_region;
                let mut entry = item.clone();
                if let Some(obj) = entry.as_object_mut() {
                    obj.insert("region".into(), json!(region));
                    obj.insert("track".into(), json!(track));
                    obj.insert("language".into(), json!(detect_language_code(text)));
                }
                scheduled.push(entry);
            }
            envelope(json!({
                "scheduled": scheduled,
                "droppedEmpty": dropped_empty,
                "regions": regions,
                "tracksPerRegion": tracks_per_region,
            }))
        }
        "danmaku.detect_language" => {
            let text = params.get("text").and_then(Value::as_str).unwrap_or("");
            let target = params
                .get("targetLang")
                .and_then(Value::as_str)
                .unwrap_or("zh");
            let detected = detect_language_code(text);
            let needs_translation = detected != "unknown" && detected != target;
            envelope(json!({
                "language": detected,
                "targetLang": target,
                "needsTranslation": needs_translation,
            }))
        }

        // GAP-DET-017 / GAP-DET-018: Ugoira frame scheduling, GIF quantization, cache & RIFE status
        "ugoira.schedule_frame" => {
            let delays: Vec<u64> = params
                .get("delaysMs")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(Value::as_u64)
                        .map(|d| d.max(10))
                        .collect()
                })
                .unwrap_or_default();
            let elapsed_ms = params.get("elapsedMs").and_then(Value::as_u64).unwrap_or(0);
            let total_ms: u64 = delays.iter().sum();
            if delays.is_empty() || total_ms == 0 {
                return Ok(Some(envelope(json!({
                    "frameIndex": 0,
                    "totalDurationMs": 0,
                    "loopElapsedMs": 0,
                }))));
            }
            let pos = elapsed_ms % total_ms;
            let mut acc = 0u64;
            let mut frame_idx = 0usize;
            for (i, &d) in delays.iter().enumerate() {
                acc += d;
                if pos < acc {
                    frame_idx = i;
                    break;
                }
            }
            envelope(json!({
                "frameIndex": frame_idx,
                "totalDurationMs": total_ms,
                "loopElapsedMs": pos,
            }))
        }
        "ugoira.quantize_gif_delays" => {
            let delays: Vec<u64> = params
                .get("delaysMs")
                .and_then(Value::as_array)
                .map(|arr| arr.iter().filter_map(Value::as_u64).collect())
                .unwrap_or_default();
            // GIF stores delays in 10ms centiseconds; diffuse rounding error across frames.
            let mut err: i64 = 0;
            let mut centiseconds = Vec::with_capacity(delays.len());
            for d in &delays {
                let adj = (*d as i64) + err;
                let cs = ((adj + 5) / 10).max(2); // GIF viewers clamp <20ms to 100ms
                err = adj - cs * 10;
                centiseconds.push(cs as u64);
            }
            let total_quantized_ms: u64 = centiseconds.iter().map(|c| c * 10).sum();
            envelope(json!({
                "centiseconds": centiseconds,
                "totalQuantizedMs": total_quantized_ms,
            }))
        }
        "ugoira.cache_put" => {
            let illust_id = params.get("illustId").and_then(Value::as_i64).unwrap_or(0);
            let file_path = params.get("filePath").and_then(Value::as_str).unwrap_or("");
            let byte_size = params.get("byteSize").and_then(Value::as_i64).unwrap_or(0);
            let checksum = params.get("checksum").and_then(Value::as_str).unwrap_or("");
            let corrupt = params
                .get("corrupt")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_ugoira_cache_index \
                 (illustId, filePath, byteSize, checksum, corrupt, updatedAt) VALUES (?1,?2,?3,?4,?5,?6);",
                params![illust_id, file_path, byte_size, checksum, i32::from(corrupt), now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "illustId": illust_id, "cached": !corrupt }))
        }
        "ugoira.cache_get" => {
            let illust_id = params.get("illustId").and_then(Value::as_i64).unwrap_or(0);
            let row: Option<(String, i64, String, i32)> = conn
                .query_row(
                    "SELECT filePath, byteSize, checksum, corrupt \
                     FROM ptilo_ugoira_cache_index WHERE illustId = ?1;",
                    params![illust_id],
                    |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)),
                )
                .optional()
                .map_err(sql_err)?;
            if let Some((fp, sz, cs, corrupt)) = row {
                let valid = corrupt == 0 && sz > 0 && !fp.is_empty();
                envelope(json!({
                    "hit": valid,
                    "corrupt": !valid,
                    "filePath": fp,
                    "byteSize": sz,
                    "checksum": cs,
                }))
            } else {
                envelope(json!({ "hit": false, "corrupt": false }))
            }
        }
        "ugoira.cache_prune_corrupt" => {
            let removed = conn
                .execute(
                    "DELETE FROM ptilo_ugoira_cache_index WHERE corrupt != 0 OR byteSize <= 0 OR filePath = '';",
                    [],
                )
                .map_err(sql_err)?;
            envelope(json!({ "prunedCount": removed }))
        }
        "ugoira.rife_status" => {
            let enabled = read_bool_setting(conn, "browsing.ugoiraRifeEnabled", false);
            let model_path = read_string_setting(conn, "browsing.ugoiraRifeModelPath", "");
            let model_exists = !model_path.is_empty() && std::path::Path::new(&model_path).exists();
            envelope(json!({
                "enabled": enabled,
                "modelPath": model_path,
                "available": enabled && model_exists,
                "fallback": "native_frame_scheduler",
            }))
        }

        // GAP-DET-019 / GAP-READ-014: Export format, naming & directory routing
        "download.resolve_export_route" => {
            let kind = params
                .get("kind")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            let base_dir = params
                .get("baseDir")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty())
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| read_string_setting(conn, "download.dir", "downloads"));
            let artist = sanitize_segment(
                params
                    .get("artist")
                    .and_then(Value::as_str)
                    .unwrap_or("unknown"),
            );
            let title = sanitize_segment(
                params
                    .get("title")
                    .and_then(Value::as_str)
                    .unwrap_or("work"),
            );
            let work_id = params.get("workId").and_then(Value::as_str).unwrap_or("0");
            let ugoira_fmt = normalize_ugoira_format(
                params
                    .get("format")
                    .and_then(Value::as_str)
                    .unwrap_or(&read_string_setting(conn, "download.ugoiraFormat", "gif")),
            );
            let novel_fmt = normalize_novel_format(
                params
                    .get("format")
                    .and_then(Value::as_str)
                    .unwrap_or(&read_string_setting(conn, "download.novelFormat", "txt")),
            );
            let (subdir, ext) = match kind {
                "ugoira" => ("ugoira", ugoira_fmt),
                "novel" => ("novels", novel_fmt),
                "manga" => ("manga", "png"),
                _ => ("illusts", "png"),
            };
            let group_by_artist = read_bool_setting(conn, "download.groupByArtist", true);
            let relative_path = if group_by_artist {
                format!("{base_dir}/{subdir}/{artist}/{work_id}_{title}.{ext}")
            } else {
                format!("{base_dir}/{subdir}/{work_id}_{title}.{ext}")
            };
            envelope(json!({
                "kind": kind,
                "format": ext,
                "relativePath": relative_path,
                "groupByArtist": group_by_artist,
            }))
        }

        // GAP-READ-007: Parse [uploadedimage:id] & [pixivimage:id(-page)]
        "novel.parse_embedded_images" => {
            let text = params.get("text").and_then(Value::as_str).unwrap_or("");
            let images = parse_novel_embedded_images(text);
            envelope(json!({
                "images": images,
                "count": images.len(),
                "requestHeaders": {
                    "Referer": "https://www.pixiv.net/",
                    "User-Agent": "PixivAndroidApp/5.0.234 (Android 11; Pixel 5)",
                },
            }))
        }

        // GAP-READ-008: Novel full-text search (plain or regex) & bookmark offset
        "novel.search_text" => {
            let text = params.get("text").and_then(Value::as_str).unwrap_or("");
            let query = params.get("query").and_then(Value::as_str).unwrap_or("");
            let use_regex = params
                .get("regex")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let case_sensitive = params
                .get("caseSensitive")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let matches = search_novel_text(text, query, use_regex, case_sensitive)?;
            envelope(json!({
                "query": query,
                "regex": use_regex,
                "count": matches.len(),
                "matches": matches,
            }))
        }

        // GAP-REV-008: Multi-source recall engine for Quick Review
        "quick_review.recall_candidates" => {
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(30)
                .clamp(1, 200) as usize;
            let sources = params
                .get("sources")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let seen_keys: HashSet<String> = extract_str_list(params.get("seenKeys"))
                .into_iter()
                .collect();
            let mut merged = Vec::new();
            let mut emitted = HashSet::new();
            for src in sources {
                let origin = src
                    .get("origin")
                    .and_then(Value::as_str)
                    .unwrap_or("unknown");
                let weight = src.get("weight").and_then(Value::as_f64).unwrap_or(1.0);
                let items = src
                    .get("items")
                    .and_then(Value::as_array)
                    .cloned()
                    .unwrap_or_default();
                for item in items {
                    let key = canonical_work_key(&item);
                    if key.is_empty() || seen_keys.contains(&key) || !emitted.insert(key.clone()) {
                        continue;
                    }
                    merged.push(json!({
                        "canonicalKey": key,
                        "origin": origin,
                        "weight": weight,
                        "work": item,
                    }));
                }
            }
            merged.sort_by(|a, b| {
                let wa = a["weight"].as_f64().unwrap_or(0.0);
                let wb = b["weight"].as_f64().unwrap_or(0.0);
                wb.partial_cmp(&wa).unwrap_or(std::cmp::Ordering::Equal)
            });
            merged.truncate(limit);
            envelope(json!({
                "items": merged,
                "count": merged.len(),
            }))
        }

        // GAP-NAV-005 / GAP-SRCH-014: Unified multi-source search merge, dedup & fault isolation
        "search.unified_merge" => {
            let batches = params
                .get("batches")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let mut items = Vec::new();
            let mut seen = HashSet::new();
            let mut errors = Vec::new();
            let mut source_counts: BTreeMap<String, usize> = BTreeMap::new();
            for batch in batches {
                let source_id = batch
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("unknown")
                    .to_string();
                if let Some(err) = batch.get("error").and_then(Value::as_str)
                    && !err.trim().is_empty()
                {
                    errors.push(json!({ "sourceId": source_id, "error": err }));
                    continue;
                }
                let raw_items = batch
                    .get("items")
                    .and_then(Value::as_array)
                    .cloned()
                    .unwrap_or_default();
                let mut added = 0usize;
                for mut item in raw_items {
                    if let Some(obj) = item.as_object_mut() {
                        obj.entry("sourceId").or_insert_with(|| json!(source_id));
                    }
                    let key = canonical_work_key(&item);
                    if !key.is_empty() && seen.insert(key) {
                        items.push(item);
                        added += 1;
                    }
                }
                *source_counts.entry(source_id).or_insert(0) += added;
            }
            items.sort_by(|a, b| {
                let sa = a
                    .get("score")
                    .or_else(|| a.get("totalBookmarks"))
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let sb = b
                    .get("score")
                    .or_else(|| b.get("totalBookmarks"))
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                sb.cmp(&sa)
            });
            envelope(json!({
                "items": items,
                "count": items.len(),
                "sourceCounts": source_counts,
                "errors": errors,
                "partialSuccess": !items.is_empty() && !errors.is_empty(),
            }))
        }

        // GAP-ME-008: Local collection pool growth ranking & cross-source dedup
        "pool.rank_growth_and_dedup" => {
            let raw_items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let mut best_by_key: HashMap<String, (f64, Value)> = HashMap::new();
            let mut duplicate_count = 0usize;
            for item in raw_items {
                let key = canonical_work_key(&item);
                if key.is_empty() {
                    continue;
                }
                let bookmarks = item
                    .get("totalBookmarks")
                    .and_then(Value::as_f64)
                    .unwrap_or(0.0);
                let prev = item
                    .get("previousBookmarks")
                    .and_then(Value::as_f64)
                    .unwrap_or(0.0);
                let hours = item
                    .get("ageHours")
                    .and_then(Value::as_f64)
                    .unwrap_or(24.0)
                    .max(1.0);
                let growth_rate = (bookmarks - prev).max(0.0) / hours;
                let mut enriched = item.clone();
                if let Some(obj) = enriched.as_object_mut() {
                    obj.insert("canonicalKey".into(), json!(key));
                    obj.insert("growthRate".into(), json!(growth_rate));
                }
                if let Some((existing_rate, _)) = best_by_key.get(&key) {
                    duplicate_count += 1;
                    if growth_rate > *existing_rate {
                        best_by_key.insert(key, (growth_rate, enriched));
                    }
                } else {
                    best_by_key.insert(key, (growth_rate, enriched));
                }
            }
            let mut ranked: Vec<(f64, Value)> = best_by_key.into_values().collect();
            ranked.sort_by(|a, b| b.0.partial_cmp(&a.0).unwrap_or(std::cmp::Ordering::Equal));
            let items: Vec<Value> = ranked.into_iter().map(|(_, v)| v).collect();
            envelope(json!({
                "items": items,
                "count": items.len(),
                "deduplicatedCount": duplicate_count,
            }))
        }

        // GAP-SRCH-013: Collected ranking incremental/refresh/backfill + cooldown + heat snapshot
        "ranking.collected_snapshot" => {
            let preset_id = params
                .get("presetId")
                .and_then(Value::as_str)
                .unwrap_or("default");
            let mode = params
                .get("mode")
                .and_then(Value::as_str)
                .unwrap_or("incremental");
            let cooldown_sec = params
                .get("cooldownSec")
                .and_then(Value::as_i64)
                .unwrap_or(300)
                .max(0);
            let force = params
                .get("force")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let prev: Option<(i64, String)> = conn
                .query_row(
                    "SELECT lastCollectedAt, snapshotJson FROM ptilo_collected_ranking_snapshots WHERE presetId = ?1;",
                    params![preset_id],
                    |r| Ok((r.get(0)?, r.get(1)?)),
                )
                .optional()
                .map_err(sql_err)?;
            let last_ts = prev.as_ref().map(|p| p.0).unwrap_or(0);
            let elapsed_sec = (now_ms - last_ts) / 1000;
            if !force && last_ts > 0 && elapsed_sec < cooldown_sec && mode != "backfill" {
                let cached: Value = prev
                    .and_then(|(_, s)| serde_json::from_str(&s).ok())
                    .unwrap_or_else(|| json!([]));
                return Ok(Some(envelope(json!({
                    "presetId": preset_id,
                    "mode": mode,
                    "cooldownActive": true,
                    "remainingCooldownSec": cooldown_sec - elapsed_sec,
                    "items": cached,
                }))));
            }
            let incoming = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let mut merged_map: BTreeMap<String, Value> = BTreeMap::new();
            if mode != "refresh"
                && let Some((_, prev_raw)) = prev
                && let Ok(Value::Array(prev_arr)) = serde_json::from_str::<Value>(&prev_raw)
            {
                for item in prev_arr {
                    let k = canonical_work_key(&item);
                    if !k.is_empty() {
                        merged_map.insert(k, item);
                    }
                }
            }
            for mut item in incoming {
                let k = canonical_work_key(&item);
                if k.is_empty() {
                    continue;
                }
                let bm = item
                    .get("totalBookmarks")
                    .and_then(Value::as_f64)
                    .unwrap_or(0.0);
                let views = item
                    .get("totalView")
                    .and_then(Value::as_f64)
                    .unwrap_or(1.0)
                    .max(1.0);
                let heat = bm * (1.0 + (bm / views).min(1.0));
                if let Some(obj) = item.as_object_mut() {
                    obj.insert("heatScore".into(), json!(heat));
                    obj.insert("snapshotAt".into(), json!(now_ms));
                }
                merged_map.insert(k, item);
            }
            let mut items: Vec<Value> = merged_map.into_values().collect();
            items.sort_by(|a, b| {
                let ha = a["heatScore"].as_f64().unwrap_or(0.0);
                let hb = b["heatScore"].as_f64().unwrap_or(0.0);
                hb.partial_cmp(&ha).unwrap_or(std::cmp::Ordering::Equal)
            });
            let snap_json = serde_json::to_string(&items).unwrap_or_else(|_| "[]".into());
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_collected_ranking_snapshots \
                 (presetId, lastCollectedAt, cooldownSec, mode, snapshotJson) VALUES (?1,?2,?3,?4,?5);",
                params![preset_id, now_ms, cooldown_sec, mode, snap_json],
            )
            .map_err(sql_err)?;
            envelope(json!({
                "presetId": preset_id,
                "mode": mode,
                "cooldownActive": false,
                "remainingCooldownSec": 0,
                "count": items.len(),
                "items": items,
            }))
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn extract_str_list(val: Option<&Value>) -> Vec<String> {
    val.and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default()
}

fn canonical_work_key(item: &Value) -> String {
    let source = item
        .get("sourceId")
        .and_then(Value::as_str)
        .unwrap_or("pixiv");
    let id = item
        .get("nativeId")
        .and_then(Value::as_str)
        .map(ToOwned::to_owned)
        .or_else(|| {
            item.get("id")
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
        })
        .or_else(|| {
            item.get("id")
                .and_then(Value::as_i64)
                .map(|v| v.to_string())
        })
        .unwrap_or_default();
    if id.is_empty() {
        String::new()
    } else {
        format!("{source}:{id}")
    }
}

fn detect_language_code(text: &str) -> &'static str {
    let mut ja_kana = 0usize;
    let mut ko_hangul = 0usize;
    let mut cjk = 0usize;
    let mut latin = 0usize;
    for ch in text.chars() {
        let u = ch as u32;
        if (0x3040..=0x30FF).contains(&u) {
            ja_kana += 1;
        } else if (0xAC00..=0xD7AF).contains(&u) {
            ko_hangul += 1;
        } else if (0x4E00..=0x9FFF).contains(&u) {
            cjk += 1;
        } else if ch.is_ascii_alphabetic() {
            latin += 1;
        }
    }
    if ja_kana > 0 {
        "ja"
    } else if ko_hangul > 0 {
        "ko"
    } else if cjk > 0 {
        "zh"
    } else if latin > 0 {
        "en"
    } else {
        "unknown"
    }
}

fn parse_prime_tags_json(raw: &str) -> Vec<String> {
    let Ok(val) = serde_json::from_str::<Value>(raw) else {
        return Vec::new();
    };
    let mut out = Vec::new();
    let mut seen = HashSet::new();
    let arr = match &val {
        Value::Array(a) => Some(a),
        Value::Object(o) => o.get("tags").and_then(Value::as_array),
        _ => None,
    };
    if let Some(items) = arr {
        for item in items {
            let name = item
                .as_str()
                .or_else(|| item.get("name").and_then(Value::as_str))
                .or_else(|| item.get("tag").and_then(Value::as_str))
                .unwrap_or("")
                .trim();
            if !name.is_empty() && seen.insert(name.to_string()) {
                out.push(name.to_string());
            }
        }
    }
    out
}

fn parse_novel_embedded_images(text: &str) -> Vec<Value> {
    let mut out = Vec::new();
    let mut cursor = 0usize;
    while cursor < text.len() {
        let rest = &text[cursor..];
        let Some(open) = rest.find('[') else { break };
        let abs_open = cursor + open;
        let after_open = &text[abs_open + 1..];
        let Some(close) = after_open.find(']') else {
            break;
        };
        let token = &after_open[..close];
        if let Some(id) = token.strip_prefix("uploadedimage:") {
            let trimmed = id.trim();
            if !trimmed.is_empty() {
                out.push(json!({
                    "kind": "uploaded",
                    "imageId": trimmed,
                    "offset": abs_open,
                    "rawMarker": format!("[{token}]"),
                }));
            }
        } else if let Some(spec) = token.strip_prefix("pixivimage:") {
            let trimmed = spec.trim();
            let (illust_id, page) = match trimmed.split_once('-') {
                Some((i, p)) => (i.trim(), p.trim().parse::<u32>().unwrap_or(1)),
                None => (trimmed, 1),
            };
            if !illust_id.is_empty() {
                out.push(json!({
                    "kind": "pixivimage",
                    "illustId": illust_id,
                    "page": page,
                    "offset": abs_open,
                    "rawMarker": format!("[{token}]"),
                }));
            }
        }
        cursor = abs_open + 1 + close + 1;
    }
    out
}

fn search_novel_text(
    text: &str,
    query: &str,
    use_regex: bool,
    case_sensitive: bool,
) -> Result<Vec<Value>, PtiloError> {
    if query.is_empty() {
        return Ok(Vec::new());
    }
    let mut matches = Vec::new();
    if use_regex {
        let branches: Vec<&str> = query.split('|').filter(|b| !b.is_empty()).collect();
        if branches.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "invalid empty regex".into(),
            });
        }
        let chars: Vec<(usize, char)> = text.char_indices().collect();
        let mut i = 0usize;
        while i < chars.len() {
            let mut best_end: Option<usize> = None;
            for branch in &branches {
                let pat: Vec<char> = branch.chars().collect();
                if let Some(end_idx) = match_regex_at(&chars, i, &pat, 0, case_sensitive)
                    && end_idx > i
                {
                    best_end = Some(best_end.map_or(end_idx, |cur| cur.max(end_idx)));
                }
            }
            if let Some(end_idx) = best_end {
                let byte_start = chars[i].0;
                let byte_end = if end_idx < chars.len() {
                    chars[end_idx].0
                } else {
                    text.len()
                };
                matches.push(json!({
                    "byteStart": byte_start,
                    "byteEnd": byte_end,
                    "charOffset": i,
                    "matched": &text[byte_start..byte_end],
                }));
                i = end_idx;
            } else {
                i += 1;
            }
        }
    } else {
        let haystack = if case_sensitive {
            text.to_string()
        } else {
            text.to_lowercase()
        };
        let needle = if case_sensitive {
            query.to_string()
        } else {
            query.to_lowercase()
        };
        let mut start = 0usize;
        while let Some(pos) = haystack[start..].find(&needle) {
            let abs = start + pos;
            let end = abs + needle.len();
            let char_offset = haystack[..abs].chars().count();
            matches.push(json!({
                "byteStart": abs,
                "byteEnd": end,
                "charOffset": char_offset,
                "matched": &haystack[abs..end],
            }));
            start = end.max(abs + 1);
        }
    }
    Ok(matches)
}

fn match_regex_at(
    chars: &[(usize, char)],
    ci: usize,
    pat: &[char],
    pi: usize,
    case_sensitive: bool,
) -> Option<usize> {
    if pi >= pat.len() {
        return Some(ci);
    }
    let (atom_len, is_escape, expected) = if pat[pi] == '\\' && pi + 1 < pat.len() {
        (2, true, pat[pi + 1])
    } else {
        (1, false, pat[pi])
    };
    let next_pi = pi + atom_len;
    let quant = pat.get(next_pi).copied();
    let atom_matches = |c: char| -> bool {
        if is_escape {
            match expected {
                'd' => c.is_ascii_digit(),
                's' => c.is_whitespace(),
                'w' => c.is_alphanumeric() || c == '_',
                other => {
                    if case_sensitive {
                        c == other
                    } else {
                        c.to_lowercase().eq(other.to_lowercase())
                    }
                }
            }
        } else if expected == '.' {
            c != '\n'
        } else if case_sensitive {
            c == expected
        } else {
            c.to_lowercase().eq(expected.to_lowercase())
        }
    };
    match quant {
        Some('*') | Some('+') => {
            let min_rep = if quant == Some('+') { 1 } else { 0 };
            let mut max_ci = ci;
            while max_ci < chars.len() && atom_matches(chars[max_ci].1) {
                max_ci += 1;
            }
            for k in (ci + min_rep..=max_ci).rev() {
                if let Some(end) = match_regex_at(chars, k, pat, next_pi + 1, case_sensitive) {
                    return Some(end);
                }
            }
            None
        }
        Some('?') => {
            if ci < chars.len()
                && atom_matches(chars[ci].1)
                && let Some(end) = match_regex_at(chars, ci + 1, pat, next_pi + 1, case_sensitive)
            {
                return Some(end);
            }
            match_regex_at(chars, ci, pat, next_pi + 1, case_sensitive)
        }
        _ => {
            if ci < chars.len() && atom_matches(chars[ci].1) {
                match_regex_at(chars, ci + 1, pat, next_pi, case_sensitive)
            } else {
                None
            }
        }
    }
}

fn sanitize_segment(raw: &str) -> String {
    let cleaned: String = raw
        .trim()
        .chars()
        .map(|c| match c {
            '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|' => '_',
            _ => c,
        })
        .collect();
    if cleaned.is_empty() {
        "untitled".to_string()
    } else {
        cleaned
    }
}

fn normalize_ugoira_format(raw: &str) -> &'static str {
    match raw.trim().to_ascii_lowercase().as_str() {
        "mp4" => "mp4",
        "webm" => "webm",
        "zip" => "zip",
        _ => "gif",
    }
}

fn normalize_novel_format(raw: &str) -> &'static str {
    match raw.trim().to_ascii_lowercase().as_str() {
        "md" | "markdown" => "md",
        "epub" => "epub",
        _ => "txt",
    }
}

fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::desktop_storage_ext::DESKTOP_STORAGE_EXT_SQL;
    use crate::local_extended::EXTENDED_TABLES_SQL;
    use crate::network_diag;
    use crate::settings_compat::{
        export_settings_shaft_json, import_settings_shaft_json, read_effective_settings,
    };
    use crate::sync_backup_domains;

    fn mem_conn() -> Connection {
        let conn = Connection::open_in_memory().expect("in-memory sqlite");
        conn.execute_batch(EXTENDED_TABLES_SQL).unwrap();
        conn.execute_batch(DESKTOP_STORAGE_EXT_SQL).unwrap();
        conn.execute_batch(P2_DOMAINS_SQL).unwrap();
        conn
    }

    #[test]
    fn recommended_artists_isolation_and_stale_generation_drop() {
        let conn = mem_conn();
        let dropped = try_dispatch_p2_domains(
            &conn,
            "recommended_artists.save_batch",
            &json!({ "accountId": 1, "generation": 1, "activeGeneration": 2, "items": [{"id": 10}] }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(dropped["data"]["dropped"], true);

        let saved = try_dispatch_p2_domains(
            &conn,
            "recommended_artists.save_batch",
            &json!({
                "accountId": 1,
                "generation": 2,
                "previewCount": 2,
                "items": [{ "id": 10, "illusts": [1, 2, 3, 4] }]
            }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(
            saved["data"]["items"][0]["illusts"]
                .as_array()
                .unwrap()
                .len(),
            2
        );

        let other = try_dispatch_p2_domains(
            &conn,
            "recommended_artists.load",
            &json!({ "accountId": 2 }),
            1100,
        )
        .unwrap()
        .unwrap();
        assert_eq!(other["data"]["batches"].as_array().unwrap().len(), 0);
    }

    #[test]
    fn detail_tag_compose_danmaku_ugoira_and_novel_search_work() {
        let conn = mem_conn();
        let composed = try_dispatch_p2_domains(
            &conn,
            "tags.compose_detail_search",
            &json!({ "selected": [" 白面鸮 ", "arknights", "白面鸮"], "toggleTag": "solo" }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(composed["data"]["query"], "白面鸮 arknights solo");

        let sched = try_dispatch_p2_domains(
            &conn,
            "danmaku.schedule_regions",
            &json!({
                "allowEmptyText": false,
                "items": [
                    { "text": "   " },
                    { "text": "こんにちは" },
                    { "text": "hello" }
                ]
            }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(sched["data"]["droppedEmpty"], 1);
        assert_eq!(sched["data"]["scheduled"][0]["language"], "ja");

        let quant = try_dispatch_p2_domains(
            &conn,
            "ugoira.quantize_gif_delays",
            &json!({ "delaysMs": [33, 33, 34] }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(quant["data"]["totalQuantizedMs"], 100);

        let emb = try_dispatch_p2_domains(
            &conn,
            "novel.parse_embedded_images",
            &json!({ "text": "A [uploadedimage:991] B [pixivimage:12345-2]" }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(emb["data"]["count"], 2);
        assert_eq!(emb["data"]["images"][1]["page"], 2);

        let found = try_dispatch_p2_domains(
            &conn,
            "novel.search_text",
            &json!({ "text": "第一章 白面鸮在黎明中醒来", "query": "白面鸮" }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(found["data"]["count"], 1);
        assert_eq!(found["data"]["matches"][0]["charOffset"], 4);
    }

    #[test]
    fn recall_unified_search_pool_growth_and_collected_ranking_work() {
        let conn = mem_conn();
        let rec = try_dispatch_p2_domains(
            &conn,
            "quick_review.recall_candidates",
            &json!({
                "seenKeys": ["pixiv:1"],
                "sources": [
                    { "origin": "following", "weight": 2.0, "items": [{ "id": 1 }, { "id": 2 }] },
                    { "origin": "bookmarks", "weight": 1.0, "items": [{ "id": 2 }, { "id": 3 }] }
                ]
            }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(rec["data"]["count"], 2);
        assert_eq!(rec["data"]["items"][0]["canonicalKey"], "pixiv:2");

        let unified = try_dispatch_p2_domains(
            &conn,
            "search.unified_merge",
            &json!({
                "batches": [
                    { "sourceId": "pixiv", "items": [{ "id": "10", "score": 100 }] },
                    { "sourceId": "danbooru", "error": "HTTP 403" }
                ]
            }),
            1000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(unified["data"]["partialSuccess"], true);
        assert_eq!(unified["data"]["count"], 1);
        assert_eq!(unified["data"]["errors"].as_array().unwrap().len(), 1);

        let snap1 = try_dispatch_p2_domains(
            &conn,
            "ranking.collected_snapshot",
            &json!({
                "presetId": "p1",
                "mode": "incremental",
                "cooldownSec": 300,
                "items": [{ "id": 42, "totalBookmarks": 500, "totalView": 1000 }]
            }),
            10_000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(snap1["data"]["cooldownActive"], false);
        let snap2 = try_dispatch_p2_domains(
            &conn,
            "ranking.collected_snapshot",
            &json!({ "presetId": "p1", "mode": "incremental", "cooldownSec": 300 }),
            20_000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(snap2["data"]["cooldownActive"], true);
    }

    #[test]
    fn gap_set_008_sync_005_net_007_three_layer_anchors() {
        let conn = mem_conn();
        // GAP-SET-008: grouped round-trip & clamping
        let raw = r#"{"appearance":{"appTheme":"ptilopsis"},"network":{"imageReadTimeoutSeconds":999},"browsing":{"recommendedArtistsFeedLayout":"grid","refreshRecommendedArtistsOnFollowingEnter":true}}"#;
        import_settings_shaft_json(&conn, raw, false, 1000).unwrap();
        let eff = read_effective_settings(&conn);
        assert_eq!(eff["network"]["imageReadTimeoutSeconds"], 120);
        let (exported, _) = export_settings_shaft_json(&conn, false).unwrap();
        assert_eq!(exported["appearance"]["appTheme"], "ptilopsis");

        // GAP-SYNC-005: domain toggles respected in sync snapshot
        let toggles =
            sync_backup_domains::SyncIncludeFlags::from_config_and_params(&json!({}), &json!({}));
        assert!(toggles.settings);
        assert!(!toggles.account);

        // GAP-NET-007: proxy & DoH validation
        assert!(network_diag::validate_proxy_url("socks5://127.0.0.1:7890"));
        assert!(!network_diag::validate_proxy_url("invalid://bad"));
        let ips = network_diag::extract_sorted_ipv4_answers(&json!({
            "Answer": [{ "data": "210.140.139.155", "TTL": 120 }]
        }));
        assert_eq!(ips, vec!["210.140.139.155"]);
    }
}
