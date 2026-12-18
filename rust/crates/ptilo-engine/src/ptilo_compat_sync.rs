use std::collections::{BTreeMap, BTreeSet, HashMap, HashSet};
use std::io::{Read, Write};
use std::path::Path;
use std::time::Duration;

use flate2::Compression;
use flate2::read::GzDecoder;
use flate2::write::GzEncoder;
use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OpenFlags, OptionalExtension, params};
use serde_json::{Map, Value, json};
use sha2::{Digest, Sha256};

use crate::search_presets_and_ranking::{
    load_favorite_tags, load_search_presets_full, normalize_search_sort, restore_favorite_tags,
    restore_preset_collected_works_sync, upsert_collected_works_for_preset, upsert_search_preset,
};
use crate::settings_compat::{
    build_shaft_settings_json_value, is_sensitive_key, sanitize_widget_boards_value,
};
use crate::sync_backup_domains::{
    load_search_history_terms_value, restore_history, restore_mutes, restore_search_history_terms,
    restore_search_presets, restore_watch_later,
};

pub const MAX_ENVELOPE_CLEAR_BYTES: usize = 16 * 1024 * 1024;
const EXT_BACKFILL_MARKER_KEY: &str = "__compat_ext_backfill_v1__";
const ROOM_LEGACY_INHERIT_MARKER_KEY: &str = "__room_legacy_search_ranking_imported_v1__";
const QUICK_REVIEW_LEGACY_INHERIT_MARKER_KEY: &str = "__quick_review_legacy_file_imported_v1__";

#[derive(Debug, Clone, Default)]
pub struct QuickReviewLegacyImportReport {
    pub accounts: usize,
    pub illust_marks: usize,
    pub novel_marks: usize,
    pub seen_pages_entries: usize,
}

impl QuickReviewLegacyImportReport {
    pub fn to_json(&self) -> Value {
        json!({
            "accounts": self.accounts,
            "illustMarks": self.illust_marks,
            "novelMarks": self.novel_marks,
            "seenPagesEntries": self.seen_pages_entries,
        })
    }
}

#[derive(Debug, Clone, Default)]
pub struct ExtensionRestoreStats {
    pub presets: usize,
    pub history_terms: usize,
    pub pinned_terms: usize,
    pub widget_boards: usize,
}

#[derive(Debug, Clone, Default)]
pub struct RoomLegacyImportReport {
    pub presets: usize,
    pub history_terms: usize,
    pub pinned_terms: usize,
    pub collected_works: usize,
    pub widget_boards: usize,
    pub favorite_tags: usize,
}

impl RoomLegacyImportReport {
    pub fn to_json(&self) -> Value {
        json!({
            "presets": self.presets,
            "historyTerms": self.history_terms,
            "pinnedTerms": self.pinned_terms,
            "collectedWorks": self.collected_works,
            "widgetBoards": self.widget_boards,
            "favoriteTags": self.favorite_tags,
        })
    }
}

pub fn is_gzip(bytes: &[u8]) -> bool {
    bytes.len() >= 2 && bytes[0] == 0x1f && bytes[1] == 0x8b
}

/// Decodes either plain UTF-8 JSON or a GZIP-compressed JSON payload (capped at 16 MiB).
pub fn decode_maybe_gzip_json(bytes: &[u8]) -> Result<Value, PtiloError> {
    if bytes.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "empty sync payload".into(),
        });
    }
    if is_gzip(bytes) {
        let mut decoder = GzDecoder::new(bytes).take((MAX_ENVELOPE_CLEAR_BYTES + 1) as u64);
        let mut clear = Vec::new();
        decoder
            .read_to_end(&mut clear)
            .map_err(|e| PtiloError::InvalidArgument {
                message: format!("failed to decompress GZIP sync payload: {e}"),
            })?;
        if clear.len() > MAX_ENVELOPE_CLEAR_BYTES {
            return Err(PtiloError::InvalidArgument {
                message: "decompressed sync payload exceeds 16 MiB limit".into(),
            });
        }
        return serde_json::from_slice::<Value>(&clear).map_err(|e| PtiloError::InvalidArgument {
            message: format!("malformed JSON in GZIP sync payload: {e}"),
        });
    }
    if bytes.len() > MAX_ENVELOPE_CLEAR_BYTES {
        return Err(PtiloError::InvalidArgument {
            message: "sync payload exceeds 16 MiB limit".into(),
        });
    }
    serde_json::from_slice::<Value>(bytes).map_err(|e| PtiloError::InvalidArgument {
        message: format!("malformed JSON sync payload: {e}"),
    })
}

/// Encodes a JSON value into compact GZIP-compressed bytes matching Kotlin `SyncCompression`.
pub fn encode_gzip_json(val: &Value) -> Result<Vec<u8>, PtiloError> {
    let plain = serde_json::to_vec(val).map_err(|e| PtiloError::Internal {
        message: format!("failed to serialize sync JSON: {e}"),
    })?;
    if plain.len() > MAX_ENVELOPE_CLEAR_BYTES {
        return Err(PtiloError::InvalidArgument {
            message: "sync payload exceeds 16 MiB limit".into(),
        });
    }
    let mut encoder = GzEncoder::new(Vec::new(), Compression::best());
    encoder.write_all(&plain).map_err(io_err)?;
    encoder.finish().map_err(io_err)
}

fn parse_maybe_json_value(v: &Value) -> Option<Value> {
    match v {
        Value::Null => None,
        Value::String(s) => {
            let t = s.trim();
            if t.starts_with('{') || t.starts_with('[') {
                serde_json::from_str::<Value>(t).ok()
            } else {
                None
            }
        }
        other => Some(other.clone()),
    }
}

fn record_term_preserving_order(
    conn: &Connection,
    provider_id: &str,
    term: &str,
    is_pinned: bool,
    ts: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "INSERT INTO ptilo_search_history_by_provider (providerId, term, isPinned, updatedAt) \
         VALUES (?1, ?2, ?3, ?4) \
         ON CONFLICT(providerId, term, isPinned) DO UPDATE SET updatedAt = MAX(updatedAt, excluded.updatedAt);",
        params![provider_id, term, i64::from(is_pinned), ts],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn preset_exists(conn: &Connection, id: &str) -> bool {
    conn.query_row(
        "SELECT 1 FROM ptilo_search_presets WHERE id = ?1 LIMIT 1;",
        params![id],
        |_| Ok(()),
    )
    .optional()
    .ok()
    .flatten()
    .is_some()
}

fn current_widget_board_count(conn: &Connection) -> usize {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__widget_boards__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .ok()
        .flatten();
    let Some(s) = raw else {
        return 0;
    };
    let Ok(val) = serde_json::from_str::<Value>(&s) else {
        return 0;
    };
    val.get("widgetBoards")
        .and_then(Value::as_object)
        .or_else(|| val.as_object())
        .map_or(0, Map::len)
}

/// Extracts `searchPresets`, `searchHistory`, `pinnedSearches`, `searchHistoryByProvider`,
/// `pinnedSearchesByProvider`, `lastLocalRankingPresetId`, and `widgetBoards` from an
/// Original Ptilo `ptiloExtensions` JSON object into the dedicated Rust SQLite tables.
pub fn extract_and_restore_from_ptilo_extensions(
    conn: &Connection,
    ext_obj: &Map<String, Value>,
    now_ms: i64,
    overwrite_existing: bool,
) -> Result<ExtensionRestoreStats, PtiloError> {
    let mut stats = ExtensionRestoreStats::default();

    let has_presets_table = room_table_exists(conn, "ptilo_search_presets");
    let has_history_table = room_table_exists(conn, "ptilo_search_history_by_provider");

    // 1. Search Presets
    if has_presets_table
        && let Some(raw_presets) = ext_obj
            .get("searchPresets")
            .and_then(parse_maybe_json_value)
        && let Some(arr) = raw_presets.as_array()
    {
        for (idx, item) in arr.iter().enumerate() {
            let Some(obj) = item.as_object() else {
                continue;
            };
            let query = obj
                .get("query")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if query.is_empty() {
                continue;
            }
            let pid = obj.get("id").and_then(Value::as_str).unwrap_or("").trim();
            if !overwrite_existing && !pid.is_empty() && preset_exists(conn, pid) {
                continue;
            }
            let mut normalized = obj.clone();
            normalized
                .entry("sortOrder".to_string())
                .or_insert_with(|| json!(idx as i64));
            if upsert_search_preset(conn, &Value::Object(normalized), now_ms).is_ok() {
                stats.presets += 1;
            }
        }
    }

    // 2. Last active local ranking preset ID
    if let Some(last_id) = ext_obj
        .get("lastLocalRankingPresetId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        let sql = if overwrite_existing {
            "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) \
             VALUES ('search.lastLocalRankingPresetId', ?1, ?2);"
        } else {
            "INSERT OR IGNORE INTO ptilo_settings_kv (key, value, updatedAt) \
             VALUES ('search.lastLocalRankingPresetId', ?1, ?2);"
        };
        conn.execute(sql, params![last_id, now_ms])
            .map_err(sql_err)?;
    }

    // 3. Per-provider search history & fallback legacy `searchHistory`
    let mut seen_pixiv_history = HashSet::<String>::new();
    if has_history_table
        && let Some(raw_by_prov) = ext_obj
            .get("searchHistoryByProvider")
            .and_then(parse_maybe_json_value)
        && let Some(by_prov) = raw_by_prov.as_object()
    {
        for (provider_id, list_val) in by_prov {
            let pid = provider_id.trim();
            if pid.is_empty() {
                continue;
            }
            let Some(terms) = list_val.as_array() else {
                continue;
            };
            for (idx, term_val) in terms.iter().enumerate() {
                let term = term_val.as_str().unwrap_or("").trim();
                if term.is_empty() {
                    continue;
                }
                if pid == "pixiv" {
                    seen_pixiv_history.insert(term.to_string());
                }
                let ts = now_ms.saturating_sub(idx as i64);
                record_term_preserving_order(conn, pid, term, false, ts)?;
                stats.history_terms += 1;
            }
        }
    }

    if has_history_table
        && let Some(raw_hist) = ext_obj
            .get("searchHistory")
            .and_then(parse_maybe_json_value)
        && let Some(terms) = raw_hist.as_array()
    {
        for (idx, term_val) in terms.iter().enumerate() {
            let term = term_val.as_str().unwrap_or("").trim();
            if term.is_empty() || seen_pixiv_history.contains(term) {
                continue;
            }
            seen_pixiv_history.insert(term.to_string());
            let ts = now_ms.saturating_sub(1000 + idx as i64);
            record_term_preserving_order(conn, "pixiv", term, false, ts)?;
            stats.history_terms += 1;
        }
    }

    // 4. Per-provider pinned searches & legacy `pinnedSearches`
    let mut seen_pixiv_pinned = HashSet::<String>::new();
    if has_history_table
        && let Some(raw_pinned_by_prov) = ext_obj
            .get("pinnedSearchesByProvider")
            .and_then(parse_maybe_json_value)
        && let Some(by_prov) = raw_pinned_by_prov.as_object()
    {
        for (provider_id, list_val) in by_prov {
            let pid = provider_id.trim();
            if pid.is_empty() {
                continue;
            }
            let Some(terms) = list_val.as_array() else {
                continue;
            };
            for (idx, term_val) in terms.iter().enumerate() {
                let term = term_val.as_str().unwrap_or("").trim();
                if term.is_empty() {
                    continue;
                }
                if pid == "pixiv" {
                    seen_pixiv_pinned.insert(term.to_string());
                }
                let ts = now_ms.saturating_sub(idx as i64);
                record_term_preserving_order(conn, pid, term, true, ts)?;
                stats.pinned_terms += 1;
            }
        }
    }

    if has_history_table
        && let Some(raw_pinned) = ext_obj
            .get("pinnedSearches")
            .and_then(parse_maybe_json_value)
        && let Some(terms) = raw_pinned.as_array()
    {
        for (idx, term_val) in terms.iter().enumerate() {
            let term = term_val.as_str().unwrap_or("").trim();
            if term.is_empty() || seen_pixiv_pinned.contains(term) {
                continue;
            }
            seen_pixiv_pinned.insert(term.to_string());
            let ts = now_ms.saturating_sub(1000 + idx as i64);
            record_term_preserving_order(conn, "pixiv", term, true, ts)?;
            stats.pinned_terms += 1;
        }
    }

    // 5. Widget boards
    if let Some(wb_val) = ext_obj.get("widgetBoards").and_then(parse_maybe_json_value)
        && wb_val.is_object()
    {
        let sanitized = sanitize_widget_boards_value(&wb_val);
        let board_count = sanitized
            .get("widgetBoards")
            .and_then(Value::as_object)
            .map_or(0, Map::len);
        if board_count > 0 && (overwrite_existing || current_widget_board_count(conn) == 0) {
            let encoded = serde_json::to_string(&sanitized).map_err(serde_err)?;
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                params![encoded, now_ms],
            )
            .map_err(sql_err)?;
            stats.widget_boards = board_count;
        }
    }

    Ok(stats)
}

/// One-time self-heal on startup: extracts presets, search history, pinned searches,
/// and widgetBoards from any pre-existing `ptiloExtensions` KV entries into Rust tables.
pub fn backfill_from_settings_kv_extensions(
    conn: &Connection,
    now_ms: i64,
) -> Result<ExtensionRestoreStats, PtiloError> {
    let already: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![EXT_BACKFILL_MARKER_KEY],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if already.is_some() {
        return Ok(ExtensionRestoreStats::default());
    }

    let mut ext_map = Map::new();
    let blob_raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = 'ptiloExtensions';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(raw) = blob_raw
        && let Ok(Value::Object(map)) = serde_json::from_str::<Value>(&raw)
    {
        ext_map.extend(map);
    }

    for field in [
        "searchPresets",
        "searchHistory",
        "pinnedSearches",
        "searchHistoryByProvider",
        "pinnedSearchesByProvider",
        "lastLocalRankingPresetId",
        "widgetBoards",
    ] {
        let kv_key = format!("ptiloExtensions.{field}");
        let val_opt: Option<String> = conn
            .query_row(
                "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
                params![kv_key],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?;
        if let Some(raw_val) = val_opt {
            let parsed =
                serde_json::from_str::<Value>(&raw_val).unwrap_or_else(|_| Value::String(raw_val));
            ext_map.insert(field.to_string(), parsed);
        }
    }

    conn.execute_batch("SAVEPOINT ptilo_ext_backfill;")
        .map_err(sql_err)?;
    let res = (|| -> Result<ExtensionRestoreStats, PtiloError> {
        let stats = if ext_map.is_empty() {
            ExtensionRestoreStats::default()
        } else {
            extract_and_restore_from_ptilo_extensions(conn, &ext_map, now_ms, false)?
        };
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, '1', ?2);",
            params![EXT_BACKFILL_MARKER_KEY, now_ms],
        )
        .map_err(sql_err)?;
        Ok(stats)
    })();

    match res {
        Ok(stats) => {
            conn.execute_batch("RELEASE SAVEPOINT ptilo_ext_backfill;")
                .map_err(sql_err)?;
            Ok(stats)
        }
        Err(e) => {
            let _ = conn.execute_batch(
                "ROLLBACK TO SAVEPOINT ptilo_ext_backfill; RELEASE SAVEPOINT ptilo_ext_backfill;",
            );
            Err(e)
        }
    }
}

fn room_table_exists(room_conn: &Connection, table_name: &str) -> bool {
    room_conn
        .query_row(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?1 LIMIT 1;",
            params![table_name],
            |_| Ok(()),
        )
        .optional()
        .ok()
        .flatten()
        .is_some()
}

/// One-time automatic read-only inheritance from a sibling Original Ptilo `ptilo_room.db`.
pub fn inherit_from_sibling_room_db_once(
    conn: &Connection,
    room_db_path: &Path,
    now_ms: i64,
) -> Result<Option<RoomLegacyImportReport>, PtiloError> {
    let already: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![ROOM_LEGACY_INHERIT_MARKER_KEY],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if already.is_some() || !room_db_path.is_file() {
        return Ok(None);
    }

    let report = import_from_room_db(conn, room_db_path, now_ms)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, '1', ?2);",
        params![ROOM_LEGACY_INHERIT_MARKER_KEY, now_ms],
    )
    .map_err(sql_err)?;
    Ok(Some(report))
}

/// Strictly read-only import of Original Ptilo search history, search presets, widget boards,
/// and local ranking collected works from a Room 3.0.3 SQLite database (`ptilo_room.db`).
pub fn import_from_room_db(
    conn: &Connection,
    room_db_path: &Path,
    now_ms: i64,
) -> Result<RoomLegacyImportReport, PtiloError> {
    if !room_db_path.is_file() {
        return Err(PtiloError::NotFound {
            message: format!("Room database does not exist: {}", room_db_path.display()),
        });
    }
    let room_conn = Connection::open_with_flags(
        room_db_path,
        OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
    )
    .map_err(sql_err)?;
    let _ = room_conn.busy_timeout(Duration::from_millis(1000));

    let mut report = RoomLegacyImportReport::default();

    conn.execute_batch("SAVEPOINT ptilo_room_legacy_import;")
        .map_err(sql_err)?;
    let res = (|| -> Result<RoomLegacyImportReport, PtiloError> {
        // 1. Settings JSON -> ptiloExtensions (searchPresets, searchHistory, pinnedSearches, widgetBoards)
        if room_table_exists(&room_conn, "ptilo_preferences") {
            let pref_raw: Option<String> = room_conn
                .query_row(
                    "SELECT prefValue FROM ptilo_preferences WHERE prefKey = 'ptilo_settings_v2' LIMIT 1;",
                    [],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
            if let Some(raw) = pref_raw
                && let Ok(doc) = serde_json::from_str::<Value>(&raw)
                && let Some(ext) = doc.get("ptiloExtensions").and_then(Value::as_object)
            {
                let ext_stats =
                    extract_and_restore_from_ptilo_extensions(conn, ext, now_ms, false)?;
                report.presets = ext_stats.presets;
                report.history_terms = ext_stats.history_terms;
                report.pinned_terms = ext_stats.pinned_terms;
                report.widget_boards = ext_stats.widget_boards;
            }
        }

        // 2. Local ranking collected works: preset_collection_versions + preset_work_links + collected_works
        if room_table_exists(&room_conn, "preset_collection_versions")
            && room_table_exists(&room_conn, "preset_work_links")
        {
            let has_collected_works = room_table_exists(&room_conn, "collected_works");
            let mut ver_stmt = room_conn
                .prepare(
                    "SELECT id, presetId, archivedAt, createdAt FROM preset_collection_versions;",
                )
                .map_err(sql_err)?;
            let mut by_preset: BTreeMap<String, Vec<(String, Option<i64>, i64)>> = BTreeMap::new();
            let ver_rows = ver_stmt
                .query_map([], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, Option<i64>>(2)?,
                        r.get::<_, i64>(3)?,
                    ))
                })
                .map_err(sql_err)?;
            for row in ver_rows {
                let (id, pid, archived_at, created_at) = row.map_err(sql_err)?;
                if !pid.trim().is_empty() && !id.trim().is_empty() {
                    by_preset
                        .entry(pid)
                        .or_default()
                        .push((id, archived_at, created_at));
                }
            }

            let link_sql = if has_collected_works {
                "SELECT l.workId, \
                        COALESCE(NULLIF(w.payload, ''), l.frozenPayload, '{}'), \
                        COALESCE(w.publishedDay, l.frozenDay), \
                        COALESCE(w.publishedAt, l.frozenPublishedAt), \
                        COALESCE(w.bookmarks, l.frozenBookmarks, 0), \
                        COALESCE(w.views, l.frozenViews, 0), \
                        COALESCE(w.observedAt, l.frozenObservedAt, l.linkedAt) \
                 FROM preset_work_links l \
                 LEFT JOIN collected_works w ON w.source = l.source AND w.workId = l.workId \
                 WHERE l.revisionId = ?1;"
            } else {
                "SELECT l.workId, \
                        COALESCE(l.frozenPayload, '{}'), \
                        l.frozenDay, \
                        l.frozenPublishedAt, \
                        COALESCE(l.frozenBookmarks, 0), \
                        COALESCE(l.frozenViews, 0), \
                        COALESCE(l.frozenObservedAt, l.linkedAt) \
                 FROM preset_work_links l \
                 WHERE l.revisionId = ?1;"
            };
            let mut link_stmt = room_conn.prepare(link_sql).map_err(sql_err)?;

            for (preset_id, versions) in by_preset {
                let active: Vec<&str> = versions
                    .iter()
                    .filter(|(_, arch, _)| arch.is_none())
                    .map(|(id, _, _)| id.as_str())
                    .collect();
                let selected_ids: Vec<&str> = if !active.is_empty() {
                    active
                } else if let Some((id, _, _)) = versions
                    .iter()
                    .max_by_key(|(_, arch, created)| (arch.unwrap_or(0), *created))
                {
                    vec![id.as_str()]
                } else {
                    Vec::new()
                };

                let mut batch = Vec::new();
                for rev_id in selected_ids {
                    let rows = link_stmt
                        .query_map(params![rev_id], |r| {
                            Ok((
                                r.get::<_, i64>(0)?,
                                r.get::<_, String>(1)?,
                                r.get::<_, Option<String>>(2)?,
                                r.get::<_, Option<i64>>(3)?,
                                r.get::<_, i64>(4)?,
                                r.get::<_, i64>(5)?,
                                r.get::<_, i64>(6)?,
                            ))
                        })
                        .map_err(sql_err)?;
                    for row in rows {
                        let (work_id, payload_str, pub_day, pub_at, bm, views, obs_at) =
                            row.map_err(sql_err)?;
                        if work_id <= 0 {
                            continue;
                        }
                        let mut obj = match serde_json::from_str::<Value>(&payload_str) {
                            Ok(Value::Object(m)) => m,
                            _ => Map::new(),
                        };
                        obj.entry("id".to_string())
                            .or_insert_with(|| json!(work_id));
                        if bm > 0 || !obj.contains_key("bookmarks") {
                            obj.insert("bookmarks".into(), json!(bm));
                        }
                        if views > 0 || !obj.contains_key("views") {
                            obj.insert("views".into(), json!(views));
                        }
                        obj.insert("observedAt".into(), json!(obs_at));
                        if let Some(pa) = pub_at {
                            obj.entry("publishedAt".to_string())
                                .or_insert_with(|| json!(pa));
                        }
                        if let Some(pd) = pub_day {
                            obj.entry("publishedDay".to_string())
                                .or_insert_with(|| json!(pd));
                        }
                        batch.push(Value::Object(obj));
                    }
                }
                if !batch.is_empty() {
                    report.collected_works +=
                        upsert_collected_works_for_preset(conn, &preset_id, &batch, now_ms)?;
                }
            }
        }

        // 3. 收藏标签：旧版存于同目录 tomato `app_database` 的 string_preference。
        report.favorite_tags = crate::room_favorite_tags_import::import_sibling_favorite_tags(
            conn,
            room_db_path,
            now_ms,
        )?;

        Ok(report)
    })();

    match res {
        Ok(r) => {
            conn.execute_batch("RELEASE SAVEPOINT ptilo_room_legacy_import;")
                .map_err(sql_err)?;
            Ok(r)
        }
        Err(e) => {
            let _ = conn.execute_batch(
                "ROLLBACK TO SAVEPOINT ptilo_room_legacy_import; RELEASE SAVEPOINT ptilo_room_legacy_import;",
            );
            Err(e)
        }
    }
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn io_err(err: std::io::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn serde_err(err: serde_json::Error) -> PtiloError {
    PtiloError::Internal {
        message: err.to_string(),
    }
}

mod quick_review;
pub use quick_review::*;
mod snapshot;
pub use snapshot::*;
mod presets;
pub use presets::*;
mod merge;
pub use merge::*;
mod domains;
use domains::*;
mod envelope;
pub use envelope::*;

#[cfg(test)]
mod tests;
