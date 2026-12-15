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

fn normalize_qr_status(raw: &str) -> &'static str {
    match raw.trim().to_ascii_lowercase().as_str() {
        "skipped" | "skip" => "skipped",
        "read" => "read",
        "viewed" | "automatic" => "viewed",
        _ => "unread",
    }
}

fn qr_status_rank(st: &str) -> u8 {
    match normalize_qr_status(st) {
        "skipped" => 3,
        "read" => 2,
        "viewed" => 1,
        _ => 0,
    }
}

fn normalize_qr_account_key(raw: &str) -> Option<String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    if trimmed.eq_ignore_ascii_case("guest") {
        return Some("0".to_string());
    }
    trimmed.parse::<i64>().ok().map(|n| n.to_string())
}

fn qr_work_id_str(v: &Value) -> Option<String> {
    if let Some(n) = v.as_i64() {
        return (n > 0).then(|| n.to_string());
    }
    v.as_str()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|s| s.strip_prefix("novel:").unwrap_or(s).to_string())
}

fn collect_seen_pages_set(val: Option<&Value>) -> BTreeSet<u64> {
    let mut set = BTreeSet::new();
    if let Some(arr) = val.and_then(Value::as_array) {
        for item in arr {
            if let Some(p) = item.as_i64()
                && p >= 0
            {
                set.insert(p as u64);
            }
        }
    }
    set
}

fn ensure_qr_state_shape(m: &mut Map<String, Value>, aid: i64) {
    m.insert("accountId".into(), json!(aid));
    for (k, d) in [
        ("batchSeq", json!(0)),
        ("batchHistoryIndex", json!(-1)),
        ("preferences", json!({})),
        ("batchHistory", json!([])),
        ("statuses", json!({})),
        ("seenPages", json!({})),
        ("novelStatuses", json!({})),
        ("novelSeenPages", json!({})),
        ("ignoreBookmarkRead", json!({})),
        ("novelIgnoreBookmarkRead", json!({})),
        ("undoStack", json!([])),
        ("resetTombstones", json!({})),
    ] {
        let ok = match m.get(k) {
            Some(v) => match &d {
                Value::Object(_) => v.is_object(),
                Value::Array(_) => v.is_array(),
                _ => v.is_number(),
            },
            None => false,
        };
        if !ok {
            m.insert(k.into(), d);
        }
    }
}

fn load_qr_blob_obj(
    conn: &Connection,
    key: &str,
) -> Result<Option<Map<String, Value>>, PtiloError> {
    for ns in ["quick_review_primary", "quick_review_backup"] {
        let raw: Option<String> = conn
            .query_row(
                "SELECT value FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
                params![ns, key],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?;
        if let Some(s) = raw
            && let Ok(Value::Object(m)) = serde_json::from_str::<Value>(&s)
        {
            return Ok(Some(m));
        }
    }
    Ok(None)
}

fn save_qr_blob_obj(
    conn: &Connection,
    key: &str,
    obj: &Map<String, Value>,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let existing_primary: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_kv_blob WHERE namespace = 'quick_review_primary' AND key = ?1;",
            params![key],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(prev) = existing_primary
        && serde_json::from_str::<Value>(&prev).is_ok()
    {
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES ('quick_review_backup', ?1, ?2, ?3);",
            params![key, prev, now_ms],
        )
        .map_err(sql_err)?;
    }
    let encoded = serde_json::to_string(obj).map_err(serde_err)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES ('quick_review_primary', ?1, ?2, ?3);",
        params![key, encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn normalize_qr_preferences(raw: &Map<String, Value>) -> Map<String, Value> {
    let mut out = Map::new();
    for (k, v) in raw {
        let normalized_val = match k.as_str() {
            "layout" | "source" | "media" => v
                .as_str()
                .map(|s| Value::String(s.trim().to_ascii_lowercase()))
                .unwrap_or_else(|| v.clone()),
            "batchSize" => v
                .as_i64()
                .map(|n| json!(n.max(0)))
                .unwrap_or_else(|| v.clone()),
            _ => v.clone(),
        };
        out.insert(k.clone(), normalized_val);
    }
    out
}

fn merge_legacy_mark_list(
    items: &[Value],
    statuses_map: &mut Map<String, Value>,
    seen_pages_map: &mut Map<String, Value>,
    ignore_bm_map: &mut Map<String, Value>,
    tombstones_map: Option<&mut Map<String, Value>>,
    seen_entries_out: &mut usize,
) -> usize {
    let mut count = 0usize;
    let mut tombstones_ref = tombstones_map;
    for item in items {
        let Some(wid) = item
            .get("workId")
            .or_else(|| item.get("id"))
            .and_then(qr_work_id_str)
        else {
            continue;
        };
        let st = normalize_qr_status(
            item.get("status")
                .and_then(Value::as_str)
                .unwrap_or("unread"),
        );
        if let Some(tick) = item
            .get("clearedStamp")
            .and_then(|c| c.get("tick"))
            .and_then(Value::as_i64)
            && tick > 0
            && let Some(tb) = tombstones_ref.as_deref_mut()
        {
            let prev = tb.get(&wid).and_then(Value::as_i64).unwrap_or(0);
            if tick > prev {
                tb.insert(wid.clone(), json!(tick));
            }
        }
        if item.get("ignoreBookmarkRead").and_then(Value::as_bool) == Some(true) {
            ignore_bm_map.insert(wid.clone(), json!(true));
        }
        let mut seen = collect_seen_pages_set(item.get("seenPages"));
        if seen.is_empty() && st == "viewed" {
            seen.insert(0);
        }
        if st != "unread" {
            let prev = statuses_map
                .get(&wid)
                .and_then(Value::as_str)
                .unwrap_or("unread");
            if qr_status_rank(st) > qr_status_rank(prev) {
                statuses_map.insert(wid.clone(), json!(st));
            }
            count += 1;
        }
        if !seen.is_empty() {
            let mut merged_seen = collect_seen_pages_set(seen_pages_map.get(&wid));
            let had_seen = !merged_seen.is_empty();
            merged_seen.extend(seen);
            let sorted: Vec<u64> = merged_seen.into_iter().collect();
            seen_pages_map.insert(wid, json!(sorted));
            if !had_seen {
                *seen_entries_out += 1;
            }
        }
    }
    count
}

/// Strictly read-only one-time automatic inheritance from Original Ptilo `quick-review-v1/state.json`.
pub fn inherit_from_sibling_quick_review_once(
    conn: &Connection,
    qr_dir: &Path,
    now_ms: i64,
) -> Result<Option<QuickReviewLegacyImportReport>, PtiloError> {
    let already: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![QUICK_REVIEW_LEGACY_INHERIT_MARKER_KEY],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if already.is_some() || !qr_dir.is_dir() {
        return Ok(None);
    }

    let primary = qr_dir.join("state.json");
    let backup = qr_dir.join("state.json.bak");
    if !primary.is_file() && !backup.is_file() {
        return Ok(None);
    }

    let report = import_from_quick_review_legacy_file(conn, qr_dir, now_ms)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, '1', ?2);",
        params![QUICK_REVIEW_LEGACY_INHERIT_MARKER_KEY, now_ms],
    )
    .map_err(sql_err)?;
    Ok(Some(report))
}

/// Strictly read-only import of Original Ptilo Quick Review marks and page-level progress from
/// either `quick-review-v1` directory or a specific `state.json` file path.
pub fn import_from_quick_review_legacy_file(
    conn: &Connection,
    path: &Path,
    now_ms: i64,
) -> Result<QuickReviewLegacyImportReport, PtiloError> {
    let candidates: Vec<std::path::PathBuf> = if path.is_dir() {
        vec![path.join("state.json"), path.join("state.json.bak")]
    } else {
        vec![path.to_path_buf()]
    };
    let mut parsed: Option<Value> = None;
    for candidate in &candidates {
        if !candidate.is_file() {
            continue;
        }
        if let Ok(raw) = std::fs::read_to_string(candidate)
            && let Ok(val) = serde_json::from_str::<Value>(&raw)
            && val.is_object()
        {
            parsed = Some(val);
            break;
        }
    }
    let root = parsed.ok_or_else(|| PtiloError::NotFound {
        message: format!(
            "No valid Quick Review state file found at {}",
            path.display()
        ),
    })?;
    import_from_quick_review_legacy_value(conn, &root, now_ms)
}

/// Merges an Original Ptilo `QuickReviewFileSnapshot` JSON value into `ptilo_kv_blob` (`quick_review_primary`)
/// without discarding existing Venire batches, preferences, or higher-rank read statuses.
pub fn import_from_quick_review_legacy_value(
    conn: &Connection,
    root: &Value,
    now_ms: i64,
) -> Result<QuickReviewLegacyImportReport, PtiloError> {
    let accounts = root
        .get("accounts")
        .and_then(Value::as_object)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "Quick Review snapshot missing 'accounts' object".into(),
        })?;

    conn.execute_batch("SAVEPOINT ptilo_qr_legacy_import;")
        .map_err(sql_err)?;
    let res = (|| -> Result<QuickReviewLegacyImportReport, PtiloError> {
        let mut report = QuickReviewLegacyImportReport::default();

        for (raw_acct_key, acct_val) in accounts {
            let Some(acct_key) = normalize_qr_account_key(raw_acct_key) else {
                continue;
            };
            let Some(acct_obj) = acct_val.as_object() else {
                continue;
            };
            let aid: i64 = acct_key.parse().unwrap_or(0);
            let mut state = load_qr_blob_obj(conn, &acct_key)?.unwrap_or_default();
            ensure_qr_state_shape(&mut state, aid);

            let mut statuses_map = state
                .get("statuses")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut seen_pages_map = state
                .get("seenPages")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut ignore_bm_map = state
                .get("ignoreBookmarkRead")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut novel_statuses_map = state
                .get("novelStatuses")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut novel_seen_pages_map = state
                .get("novelSeenPages")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut novel_ignore_bm_map = state
                .get("novelIgnoreBookmarkRead")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut tombstones_map = state
                .get("resetTombstones")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();

            let empty_vec = Vec::new();
            let works = acct_obj
                .get("works")
                .and_then(Value::as_array)
                .unwrap_or(&empty_vec);
            report.illust_marks += merge_legacy_mark_list(
                works,
                &mut statuses_map,
                &mut seen_pages_map,
                &mut ignore_bm_map,
                Some(&mut tombstones_map),
                &mut report.seen_pages_entries,
            );

            let novels = acct_obj
                .get("novels")
                .and_then(Value::as_array)
                .unwrap_or(&empty_vec);
            report.novel_marks += merge_legacy_mark_list(
                novels,
                &mut novel_statuses_map,
                &mut novel_seen_pages_map,
                &mut novel_ignore_bm_map,
                None,
                &mut report.seen_pages_entries,
            );

            if let Some(marks_cleared_tick) = acct_obj
                .get("sync")
                .and_then(|s| s.get("marksCleared"))
                .and_then(|c| c.get("tick"))
                .and_then(Value::as_i64)
                && marks_cleared_tick > 0
            {
                let prev_wm = state
                    .get("resetWatermarkMs")
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                if marks_cleared_tick > prev_wm {
                    state.insert("resetWatermarkMs".into(), json!(marks_cleared_tick));
                }
            }

            let existing_prefs_empty = state
                .get("preferences")
                .and_then(Value::as_object)
                .is_none_or(Map::is_empty);
            if existing_prefs_empty
                && let Some(raw_prefs) = acct_obj.get("preferences").and_then(Value::as_object)
                && !raw_prefs.is_empty()
            {
                state.insert(
                    "preferences".into(),
                    Value::Object(normalize_qr_preferences(raw_prefs)),
                );
            }

            state.insert("statuses".into(), Value::Object(statuses_map));
            state.insert("seenPages".into(), Value::Object(seen_pages_map));
            state.insert("ignoreBookmarkRead".into(), Value::Object(ignore_bm_map));
            state.insert("novelStatuses".into(), Value::Object(novel_statuses_map));
            state.insert("novelSeenPages".into(), Value::Object(novel_seen_pages_map));
            state.insert(
                "novelIgnoreBookmarkRead".into(),
                Value::Object(novel_ignore_bm_map),
            );
            state.insert("resetTombstones".into(), Value::Object(tombstones_map));

            save_qr_blob_obj(conn, &acct_key, &state, now_ms)?;
            report.accounts += 1;
        }

        Ok(report)
    })();

    match res {
        Ok(r) => {
            conn.execute_batch("RELEASE SAVEPOINT ptilo_qr_legacy_import;")
                .map_err(sql_err)?;
            Ok(r)
        }
        Err(e) => {
            let _ = conn.execute_batch(
                "ROLLBACK TO SAVEPOINT ptilo_qr_legacy_import; RELEASE SAVEPOINT ptilo_qr_legacy_import;",
            );
            Err(e)
        }
    }
}

fn qr_account_has_syncable_data(obj: &Map<String, Value>) -> bool {
    for key in [
        "statuses",
        "seenPages",
        "novelStatuses",
        "novelSeenPages",
        "resetTombstones",
        "ignoreBookmarkRead",
        "novelIgnoreBookmarkRead",
    ] {
        if obj
            .get(key)
            .and_then(Value::as_object)
            .is_some_and(|m| !m.is_empty())
        {
            return true;
        }
    }
    obj.get("resetWatermarkMs")
        .and_then(Value::as_i64)
        .is_some_and(|wm| wm > 0)
}

/// Exports per-account `quick_review_primary` states containing read marks/tombstones for sync and ZIP backups.
pub fn export_quick_review_states_map(conn: &Connection) -> Result<Map<String, Value>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT key, value, updatedAt FROM ptilo_kv_blob WHERE namespace = 'quick_review_primary' ORDER BY key ASC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, i64>(2)?,
            ))
        })
        .map_err(sql_err)?;
    let mut out = Map::new();
    for row in rows {
        let (key, raw, row_updated_at) = row.map_err(sql_err)?;
        let Ok(Value::Object(mut obj)) = serde_json::from_str::<Value>(&raw) else {
            continue;
        };
        if obj.get("updatedAt").and_then(Value::as_i64).unwrap_or(0) <= 0 && row_updated_at > 0 {
            obj.insert("updatedAt".into(), json!(row_updated_at));
        }
        if qr_account_has_syncable_data(&obj) {
            out.insert(key, Value::Object(obj));
        }
    }
    Ok(out)
}

fn merge_media_mark_maps(
    local_st: Option<&Map<String, Value>>,
    remote_st: Option<&Map<String, Value>>,
    local_sp: Option<&Map<String, Value>>,
    remote_sp: Option<&Map<String, Value>>,
    local_ig: Option<&Map<String, Value>>,
    remote_ig: Option<&Map<String, Value>>,
    tombstones: Option<&Map<String, Value>>,
    local_ts: i64,
    remote_ts: i64,
) -> (Map<String, Value>, Map<String, Value>, Map<String, Value>) {
    let mut keys = BTreeSet::new();
    for src in [
        local_st, remote_st, local_sp, remote_sp, local_ig, remote_ig,
    ] {
        if let Some(m) = src {
            keys.extend(m.keys().cloned());
        }
    }
    if let Some(tb) = tombstones {
        keys.extend(tb.keys().cloned());
    }

    let mut statuses = Map::new();
    let mut seen_pages = Map::new();
    let mut ignore_bm = Map::new();

    for k in keys {
        let tb_ts = tombstones
            .and_then(|tb| tb.get(&k))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let lv = local_st
            .and_then(|m| m.get(&k))
            .and_then(Value::as_str)
            .map(normalize_qr_status)
            .unwrap_or("unread");
        let rv = remote_st
            .and_then(|m| m.get(&k))
            .and_then(Value::as_str)
            .map(normalize_qr_status)
            .unwrap_or("unread");

        if tb_ts > 0 && tb_ts >= local_ts && tb_ts >= remote_ts {
            if lv == "skipped" || rv == "skipped" {
                statuses.insert(k.clone(), json!("skipped"));
            } else {
                statuses.insert(k.clone(), json!("unread"));
            }
            if local_ig.and_then(|m| m.get(&k)).and_then(Value::as_bool) == Some(true)
                || remote_ig.and_then(|m| m.get(&k)).and_then(Value::as_bool) == Some(true)
            {
                ignore_bm.insert(k, json!(true));
            }
            continue;
        }

        let chosen = if qr_status_rank(lv) >= qr_status_rank(rv) {
            lv
        } else {
            rv
        };
        if chosen != "unread" {
            statuses.insert(k.clone(), json!(chosen));
        }

        let mut merged_pages = collect_seen_pages_set(local_sp.and_then(|m| m.get(&k)));
        merged_pages.extend(collect_seen_pages_set(remote_sp.and_then(|m| m.get(&k))));
        if !merged_pages.is_empty() {
            let sorted: Vec<u64> = merged_pages.into_iter().collect();
            seen_pages.insert(k.clone(), json!(sorted));
        }

        let lig = local_ig
            .and_then(|m| m.get(&k))
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let rig = remote_ig
            .and_then(|m| m.get(&k))
            .and_then(Value::as_bool)
            .unwrap_or(false);
        if lig || rig {
            ignore_bm.insert(k, json!(true));
        }
    }

    (statuses, seen_pages, ignore_bm)
}

fn merge_single_qr_account_state(
    acct_key: &str,
    local: Option<&Map<String, Value>>,
    remote: Option<&Map<String, Value>>,
    now_ms: i64,
) -> Option<Map<String, Value>> {
    let (l, r) = match (local, remote) {
        (Some(l), Some(r)) => (l, r),
        (Some(l), None) => return Some(l.clone()),
        (None, Some(r)) => return Some(r.clone()),
        (None, None) => return None,
    };

    let local_ts = l.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
    let remote_ts = r.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
    let local_wm = l
        .get("resetWatermarkMs")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let remote_wm = r
        .get("resetWatermarkMs")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let merged_wm = local_wm.max(remote_wm);

    let mut tombstones = Map::new();
    for src in [l, r] {
        if let Some(tb) = src.get("resetTombstones").and_then(Value::as_object) {
            for (k, v) in tb {
                let ts = v.as_i64().unwrap_or(0);
                let prev = tombstones.get(k).and_then(Value::as_i64).unwrap_or(0);
                if ts >= prev {
                    tombstones.insert(k.clone(), json!(ts));
                }
            }
        }
    }

    let (statuses, seen_pages, ignore_bm) = merge_media_mark_maps(
        l.get("statuses").and_then(Value::as_object),
        r.get("statuses").and_then(Value::as_object),
        l.get("seenPages").and_then(Value::as_object),
        r.get("seenPages").and_then(Value::as_object),
        l.get("ignoreBookmarkRead").and_then(Value::as_object),
        r.get("ignoreBookmarkRead").and_then(Value::as_object),
        Some(&tombstones),
        local_ts,
        remote_ts,
    );
    let (novel_statuses, novel_seen_pages, novel_ignore_bm) = merge_media_mark_maps(
        l.get("novelStatuses").and_then(Value::as_object),
        r.get("novelStatuses").and_then(Value::as_object),
        l.get("novelSeenPages").and_then(Value::as_object),
        r.get("novelSeenPages").and_then(Value::as_object),
        l.get("novelIgnoreBookmarkRead").and_then(Value::as_object),
        r.get("novelIgnoreBookmarkRead").and_then(Value::as_object),
        None,
        local_ts,
        remote_ts,
    );

    let local_has_hist = l
        .get("batchHistory")
        .and_then(Value::as_array)
        .is_some_and(|a| !a.is_empty());
    let remote_has_hist = r
        .get("batchHistory")
        .and_then(Value::as_array)
        .is_some_and(|a| !a.is_empty());
    let use_remote_hist = remote_has_hist && (!local_has_hist || remote_ts > local_ts);
    let base_holder = if use_remote_hist {
        r
    } else if local_has_hist {
        l
    } else {
        r
    };
    let mut out = base_holder.clone();
    let aid = acct_key
        .parse::<i64>()
        .ok()
        .or_else(|| out.get("accountId").and_then(Value::as_i64))
        .unwrap_or(0);
    ensure_qr_state_shape(&mut out, aid);
    let local_seq = l.get("batchSeq").and_then(Value::as_i64).unwrap_or(0);
    let remote_seq = r.get("batchSeq").and_then(Value::as_i64).unwrap_or(0);
    out.insert("batchSeq".into(), json!(local_seq.max(remote_seq)));

    let local_prefs_non_empty = l
        .get("preferences")
        .and_then(Value::as_object)
        .is_some_and(|m| !m.is_empty());
    let prefs_holder = if local_prefs_non_empty { l } else { r };
    if let Some(prefs) = prefs_holder.get("preferences").and_then(Value::as_object) {
        out.insert(
            "preferences".into(),
            Value::Object(normalize_qr_preferences(prefs)),
        );
    }

    if merged_wm > 0 {
        out.insert("resetWatermarkMs".into(), json!(merged_wm));
    }
    let eff_ts = if now_ms > 0 {
        now_ms
    } else {
        local_ts.max(remote_ts)
    };
    if eff_ts > 0 {
        out.insert("updatedAt".into(), json!(eff_ts));
    }
    out.insert("statuses".into(), Value::Object(statuses));
    out.insert("seenPages".into(), Value::Object(seen_pages));
    out.insert("ignoreBookmarkRead".into(), Value::Object(ignore_bm));
    out.insert("novelStatuses".into(), Value::Object(novel_statuses));
    out.insert("novelSeenPages".into(), Value::Object(novel_seen_pages));
    out.insert(
        "novelIgnoreBookmarkRead".into(),
        Value::Object(novel_ignore_bm),
    );
    out.insert("resetTombstones".into(), Value::Object(tombstones));
    Some(out)
}

/// Merges two `{ "<acctKey>": { ...state } }` maps preserving per-work read marks, `seenPages`,
/// novel statuses, bookmark overrides, and reset tombstones.
pub fn merge_quick_review_state_maps(local: &Value, remote: &Value, now_ms: i64) -> Value {
    let l_map = local.as_object();
    let r_map = remote.as_object();
    let mut keys = BTreeSet::new();
    if let Some(m) = l_map {
        keys.extend(m.keys().cloned());
    }
    if let Some(m) = r_map {
        keys.extend(m.keys().cloned());
    }
    let mut out = Map::new();
    for k in keys {
        let l_acct = l_map.and_then(|m| m.get(&k)).and_then(Value::as_object);
        let r_acct = r_map.and_then(|m| m.get(&k)).and_then(Value::as_object);
        if let Some(merged) = merge_single_qr_account_state(&k, l_acct, r_acct, now_ms) {
            out.insert(k, Value::Object(merged));
        }
    }
    Value::Object(out)
}

/// Imports either a Venire `{ "<acctKey>": { ...state } }` map OR an Original Ptilo `QuickReviewFileSnapshot`
/// into `quick_review_primary`, merging per-account when `merge_with_existing == true`.
pub fn import_quick_review_states_value(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
    merge_with_existing: bool,
) -> Result<usize, PtiloError> {
    if val.get("accounts").and_then(Value::as_object).is_some() {
        let rep = import_from_quick_review_legacy_value(conn, val, now_ms)?;
        return Ok(rep.illust_marks + rep.novel_marks);
    }
    let Some(map) = val.as_object() else {
        return Ok(0);
    };
    let mut restored_marks = 0usize;
    for (raw_key, acct_val) in map {
        let Some(acct_key) = normalize_qr_account_key(raw_key) else {
            continue;
        };
        let Some(remote_obj) = acct_val.as_object() else {
            continue;
        };
        let aid: i64 = acct_key.parse().unwrap_or(0);
        let final_obj = if merge_with_existing {
            if let Some(local_obj) = load_qr_blob_obj(conn, &acct_key)? {
                merge_single_qr_account_state(&acct_key, Some(&local_obj), Some(remote_obj), now_ms)
                    .unwrap_or_else(|| remote_obj.clone())
            } else {
                let mut cloned = remote_obj.clone();
                ensure_qr_state_shape(&mut cloned, aid);
                cloned
            }
        } else {
            let mut cloned = remote_obj.clone();
            ensure_qr_state_shape(&mut cloned, aid);
            cloned
        };
        let illust_cnt = final_obj
            .get("statuses")
            .and_then(Value::as_object)
            .map(|m| {
                m.values()
                    .filter(|v| {
                        v.as_str()
                            .map(normalize_qr_status)
                            .is_some_and(|s| s != "unread")
                    })
                    .count()
            })
            .unwrap_or(0);
        let novel_cnt = final_obj
            .get("novelStatuses")
            .and_then(Value::as_object)
            .map(|m| {
                m.values()
                    .filter(|v| {
                        v.as_str()
                            .map(normalize_qr_status)
                            .is_some_and(|s| s != "unread")
                    })
                    .count()
            })
            .unwrap_or(0);
        restored_marks += illust_cnt + novel_cnt;
        save_qr_blob_obj(conn, &acct_key, &final_obj, now_ms)?;
    }
    Ok(restored_marks)
}

pub fn is_cmp_envelope(val: &Value) -> bool {
    let Some(obj) = val.as_object() else {
        return false;
    };
    obj.contains_key("schemaVersion")
        || obj.contains_key("exportedAt")
        || obj.contains_key("settingsJson")
        || obj.contains_key("browseHistory")
        || obj.contains_key("mutedTags")
        || obj.get("app").and_then(Value::as_str) == Some("Ptilo")
}

/// Converts a ShaftSettingsCompat JSON document into a flat KV map mirroring
/// `settings_compat::import_settings_shaft_json` without touching SQLite.
pub fn flatten_shaft_settings_to_kv(raw: &str) -> Map<String, Value> {
    let Ok(Value::Object(root)) = serde_json::from_str::<Value>(raw) else {
        return Map::new();
    };
    let mut kv = Map::new();
    for (k, v) in &root {
        if k == "ptiloAccount" || k.starts_with("__") || is_sensitive_key(k) {
            continue;
        }
        match k.as_str() {
            "autoFuckChina" => {
                kv.insert("network.directConnect".into(), v.clone());
            }
            "useSecureDns" => {
                kv.insert("network.useSecureDns".into(), v.clone());
            }
            "imageHostMode" => {
                kv.insert("network.imageHostMode".into(), v.clone());
            }
            "imageReadTimeoutSeconds" => {
                kv.insert("network.imageReadTimeoutSeconds".into(), v.clone());
            }
            "appApiProxy" => {
                kv.insert("network.appApiProxy".into(), v.clone());
            }
            "maxConcurrentDownloads" => {
                kv.insert("download.maxConcurrentDownloads".into(), v.clone());
                kv.insert("download.concurrent".into(), v.clone());
            }
            "aiBlockStrength" => {
                kv.insert("browsing.aiBlockStrength".into(), v.clone());
            }
            "aiBlockExemptAuthorIds" => {
                kv.insert("browsing.aiBlockExemptAuthorIds".into(), v.clone());
            }
            "appLanguage" => {
                kv.insert("appearance.legacyShaftAppLanguage".into(), v.clone());
            }
            "ptiloExtensions" => {
                if let Some(Value::Object(ext)) = parse_maybe_json_value(v) {
                    flatten_group_to_kv("ptiloExtensions", &ext, &mut kv);
                    if !kv.contains_key("search.collectionConditions")
                        && let Some(cond_val) = ext.get("presetCollectionConditions")
                        && let Some(canonical) =
                            crate::settings_compat::canonicalize_collection_conditions_value(
                                cond_val,
                            )
                        && let Ok(encoded) = serde_json::to_string(&canonical)
                    {
                        kv.insert("search.collectionConditions".into(), Value::String(encoded));
                    }
                }
            }
            _ => {
                if k.contains('.') {
                    kv.insert(k.clone(), v.clone());
                } else if let Some(group_obj) = v.as_object() {
                    flatten_group_to_kv(k, group_obj, &mut kv);
                }
            }
        }
    }
    kv
}

fn flatten_group_to_kv(prefix: &str, obj: &Map<String, Value>, out: &mut Map<String, Value>) {
    for (k, v) in obj {
        let full_key = format!("{prefix}.{k}");
        if is_sensitive_key(k) || is_sensitive_key(&full_key) {
            continue;
        }
        if prefix == "ptiloExtensions"
            && matches!(
                k.as_str(),
                "widgetBoards"
                    | "searchPresets"
                    | "searchHistory"
                    | "pinnedSearches"
                    | "searchHistoryByProvider"
                    | "pinnedSearchesByProvider"
                    | "lastLocalRankingPresetId"
                    | "presetCollectionConditions"
            )
        {
            continue;
        }
        if full_key == "search.collectionConditions"
            && let Some(canonical) =
                crate::settings_compat::canonicalize_collection_conditions_value(v)
            && let Ok(encoded) = serde_json::to_string(&canonical)
        {
            out.insert(full_key, Value::String(encoded));
            continue;
        }
        if let Value::Object(child) = v
            && crate::settings_compat::should_recurse_settings_subgroup(prefix, k)
        {
            flatten_group_to_kv(&full_key, child, out);
        } else {
            out.insert(full_key, v.clone());
        }
    }
}

fn extract_search_terms_from_extensions(ext: &Map<String, Value>, now_ms: i64) -> Vec<Value> {
    let mut out = Vec::new();
    let mut seen_history = HashSet::<(String, String)>::new();
    let mut seen_pinned = HashSet::<(String, String)>::new();

    if let Some(raw_by_prov) = ext
        .get("searchHistoryByProvider")
        .and_then(parse_maybe_json_value)
        && let Some(by_prov) = raw_by_prov.as_object()
    {
        for (pid, arr_val) in by_prov {
            let pid = pid.trim();
            if pid.is_empty() {
                continue;
            }
            if let Some(arr) = arr_val.as_array() {
                for (idx, item) in arr.iter().enumerate() {
                    let term = item.as_str().unwrap_or("").trim();
                    if term.is_empty() || !seen_history.insert((pid.to_string(), term.to_string()))
                    {
                        continue;
                    }
                    out.push(json!({
                        "providerId": pid,
                        "term": term,
                        "isPinned": false,
                        "updatedAt": now_ms.saturating_sub(idx as i64),
                    }));
                }
            }
        }
    }

    if let Some(raw_hist) = ext.get("searchHistory").and_then(parse_maybe_json_value)
        && let Some(arr) = raw_hist.as_array()
    {
        for (idx, item) in arr.iter().enumerate() {
            let term = item.as_str().unwrap_or("").trim();
            if term.is_empty() || !seen_history.insert(("pixiv".to_string(), term.to_string())) {
                continue;
            }
            out.push(json!({
                "providerId": "pixiv",
                "term": term,
                "isPinned": false,
                "updatedAt": now_ms.saturating_sub(1000 + idx as i64),
            }));
        }
    }

    if let Some(raw_pinned_by_prov) = ext
        .get("pinnedSearchesByProvider")
        .and_then(parse_maybe_json_value)
        && let Some(by_prov) = raw_pinned_by_prov.as_object()
    {
        for (pid, arr_val) in by_prov {
            let pid = pid.trim();
            if pid.is_empty() {
                continue;
            }
            if let Some(arr) = arr_val.as_array() {
                for (idx, item) in arr.iter().enumerate() {
                    let term = item.as_str().unwrap_or("").trim();
                    if term.is_empty() || !seen_pinned.insert((pid.to_string(), term.to_string())) {
                        continue;
                    }
                    out.push(json!({
                        "providerId": pid,
                        "term": term,
                        "isPinned": true,
                        "updatedAt": now_ms.saturating_sub(idx as i64),
                    }));
                }
            }
        }
    }

    if let Some(raw_pinned) = ext.get("pinnedSearches").and_then(parse_maybe_json_value)
        && let Some(arr) = raw_pinned.as_array()
    {
        for (idx, item) in arr.iter().enumerate() {
            let term = item.as_str().unwrap_or("").trim();
            if term.is_empty() || !seen_pinned.insert(("pixiv".to_string(), term.to_string())) {
                continue;
            }
            out.push(json!({
                "providerId": "pixiv",
                "term": term,
                "isPinned": true,
                "updatedAt": now_ms.saturating_sub(1000 + idx as i64),
            }));
        }
    }

    out
}

/// Normalizes either an Original Ptilo `PtiloSyncEnvelope` (schemaVersion 4) or a Venire
/// `version: 2` snapshot into Venire's canonical snapshot structure for 3-way merge & restore.
pub fn normalize_remote_snapshot(raw: &Value, now_ms: i64) -> Value {
    if !is_cmp_envelope(raw) {
        let mut out = raw.clone();
        if let Some(obj) = out.as_object_mut()
            && !obj.contains_key("timestamp")
            && let Some(ts) = obj.get("exportedAt").cloned()
        {
            obj.insert("timestamp".into(), ts);
        }
        return out;
    }

    let exported_at = raw
        .get("exportedAt")
        .or_else(|| raw.get("timestamp"))
        .and_then(Value::as_i64)
        .unwrap_or(now_ms);
    let settings_json_str = raw
        .get("settingsJson")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .map(ToOwned::to_owned);

    let parsed_settings_doc: Option<Value> = settings_json_str
        .as_deref()
        .and_then(|s| serde_json::from_str::<Value>(s).ok());
    let ext_obj: Option<&Map<String, Value>> = parsed_settings_doc
        .as_ref()
        .and_then(|doc| doc.get("ptiloExtensions"))
        .and_then(Value::as_object);

    let mut settings_kv = settings_json_str
        .as_deref()
        .map(flatten_shaft_settings_to_kv)
        .unwrap_or_default();
    if let Some(gesture_json) = raw
        .get("gestureCommandsJson")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        settings_kv.insert(
            "gesture.engineConfigJson".into(),
            Value::String(gesture_json.to_string()),
        );
    }
    if let Some(pinned_val) = raw.get("pinnedAuthors") {
        let normalized_pinned = normalize_pinned_authors_array(Some(pinned_val));
        if !normalized_pinned.is_empty()
            && let Ok(encoded) = serde_json::to_string(&normalized_pinned)
        {
            settings_kv.insert("bookmark.pinnedAuthors".into(), Value::String(encoded));
        }
    }

    let mut search_presets = raw
        .get("searchPresets")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    if search_presets.is_empty()
        && let Some(arr) = ext_obj
            .and_then(|ext| ext.get("searchPresets"))
            .and_then(Value::as_array)
    {
        search_presets = arr.clone();
    }

    let search_history = ext_obj
        .map(|ext| extract_search_terms_from_extensions(ext, exported_at))
        .unwrap_or_default();

    let mut widget_boards_raw = raw.get("widgetBoards").filter(|v| v.is_object()).cloned();
    let is_wb_empty = widget_boards_raw
        .as_ref()
        .and_then(Value::as_object)
        .is_none_or(|m| m.is_empty());
    if is_wb_empty
        && let Some(ext_wb) = ext_obj
            .and_then(|ext| ext.get("widgetBoards"))
            .filter(|v| v.is_object())
    {
        widget_boards_raw = Some(ext_wb.clone());
    }
    let widget_boards = widget_boards_raw
        .map(|wb| sanitize_widget_boards_value(&wb))
        .unwrap_or_else(|| json!({ "widgetBoards": {} }));

    let history = raw
        .get("browseHistory")
        .or_else(|| raw.get("history"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let watch_later = raw
        .get("watchLater")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let favorite_tags = raw
        .get("favoriteTags")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();

    let mutes = if let Some(m) = raw.get("mutes").filter(|v| v.is_object()) {
        m.clone()
    } else {
        json!({
            "tags": raw.get("mutedTags").and_then(Value::as_array).cloned().unwrap_or_default(),
            "users": raw.get("mutedUsers").and_then(Value::as_array).cloned().unwrap_or_default(),
            "works": raw.get("mutedWorks").and_then(Value::as_array).cloned().unwrap_or_default(),
        })
    };

    let mut out = json!({
        "version": 2,
        "timestamp": exported_at,
        "settings": Value::Object(settings_kv),
        "widgetBoards": widget_boards,
        "searchPresets": search_presets,
        "searchHistory": search_history,
        "favoriteTags": favorite_tags,
        "history": history,
        "watchLater": watch_later,
        "mutes": mutes,
    });
    if let Some(s) = settings_json_str {
        out["settingsJson"] = Value::String(s);
    }
    if let Some(pc) = raw.get("presetCollections").filter(|v| !v.is_null()) {
        out["presetCollections"] = pc.clone();
    }
    if let Some(col) = raw.get("collections").filter(|v| !v.is_null()) {
        out["collections"] = col.clone();
    }
    if let Some(qr) = raw.get("quickReviewStates").filter(|v| v.is_object()) {
        out["quickReviewStates"] = qr.clone();
    }
    if let Some(ts_map) = raw.get("settingsUpdatedAt").filter(|v| v.is_object()) {
        out["settingsUpdatedAt"] = ts_map.clone();
    }
    if let Some(wb_ts) = raw.get("widgetBoardsUpdatedAt").and_then(Value::as_i64) {
        out["widgetBoardsUpdatedAt"] = json!(wb_ts);
    }
    let comic_archive = raw
        .get("comicReaderArchive")
        .and_then(cmp_comic_archive_to_reader_archive);
    let existing_reader_archive = raw.get("readerArchive").filter(|v| v.is_object());
    match (existing_reader_archive, comic_archive.as_ref()) {
        (Some(ra), Some(ca)) => {
            let (merged_ra, _, _, _) =
                merge_domain_three_way("readerArchive", None, Some(ra), Some(ca), false);
            if let Some(val) = merged_ra {
                out["readerArchive"] = val;
            }
        }
        (Some(ra), None) => {
            out["readerArchive"] = ra.clone();
        }
        (None, Some(ca)) => {
            out["readerArchive"] = ca.clone();
        }
        (None, None) => {}
    }
    for domain in [
        "workspaces",
        "feedProgress",
        "keeps",
        "bookmarkStates",
        "subscriptions",
        "workspaceBubbles",
        "discoveryProfile",
        "providerVisibility",
        "feedLayouts",
        "presetInspector",
        "tagDictionaryUser",
        "emojiReactions",
    ] {
        if let Some(val) = raw.get(domain).filter(|v| !v.is_null()) {
            out[domain] = val.clone();
        }
    }
    out
}

pub fn is_empty_widget_boards(val: Option<&Value>) -> bool {
    let Some(v) = val else {
        return true;
    };
    let Some(obj) = v.as_object() else {
        return true;
    };
    if let Some(inner) = obj.get("widgetBoards").and_then(Value::as_object) {
        return inner.is_empty();
    }
    obj.is_empty()
}

pub fn unwrap_widget_boards_map(val: Option<&Value>) -> Value {
    let Some(v) = val else {
        return json!({});
    };
    let Some(obj) = v.as_object() else {
        return json!({});
    };
    if let Some(inner) = obj.get("widgetBoards").filter(|w| w.is_object()) {
        return inner.clone();
    }
    Value::Object(obj.clone())
}

pub fn to_kotlin_search_sort(raw: &str) -> &'static str {
    match normalize_search_sort(raw).as_str() {
        "popular_desc" => "POPULAR_DESC",
        "date_asc" => "DATE_ASC",
        "popular_male_desc" => "POPULAR_MALE_DESC",
        "popular_female_desc" => "POPULAR_FEMALE_DESC",
        _ => "DATE_DESC",
    }
}

pub fn to_kotlin_search_target(raw: &str) -> &'static str {
    match raw.trim().to_ascii_uppercase().as_str() {
        "EXACT_MATCH_FOR_TAGS" | "EXACT" => "EXACT_MATCH_FOR_TAGS",
        "TITLE_AND_CAPTION" => "TITLE_AND_CAPTION",
        _ => "PARTIAL_MATCH_FOR_TAGS",
    }
}

pub fn to_kotlin_ai_filter(raw: &str, hide_ai: bool) -> &'static str {
    match raw.trim().to_ascii_uppercase().as_str() {
        "HIDE_AI" | "EXCLUDE_AI" => "HIDE_AI",
        "SHOW_ONLY_AI" => "SHOW_ONLY_AI",
        "DO_NOT_FILTER" => {
            if hide_ai {
                "HIDE_AI"
            } else {
                "DO_NOT_FILTER"
            }
        }
        _ => {
            if hide_ai {
                "HIDE_AI"
            } else {
                "DO_NOT_FILTER"
            }
        }
    }
}

pub fn to_kotlin_r18_filter(raw: &str, hide_r18: bool) -> &'static str {
    match raw.trim().to_ascii_uppercase().as_str() {
        "SAFE_ONLY" | "SAFE" => "SAFE_ONLY",
        "R18_ONLY" => "R18_ONLY",
        "ALL" => "ALL",
        _ => {
            if hide_r18 {
                "SAFE_ONLY"
            } else {
                "ALL"
            }
        }
    }
}

pub fn to_kotlin_size_filter(raw: &str) -> &'static str {
    match raw.trim().to_ascii_uppercase().as_str() {
        "MEDIUM_OR_ABOVE" => "MEDIUM_OR_ABOVE",
        "LARGE_ONLY" => "LARGE_ONLY",
        "LANDSCAPE" => "LANDSCAPE",
        "PORTRAIT" => "PORTRAIT",
        _ => "ALL",
    }
}

/// Canonicalizes a search preset into Rust's normalized representation so CMP enum casing
/// (`POPULAR_DESC`, `PARTIAL_MATCH_FOR_TAGS`) and Rust SQLite casing (`popular_desc`,
/// `partial_match_for_tags`) compare equal during 3-way merge without false diffs.
pub(crate) fn canonicalize_search_preset(preset: &Value) -> Value {
    let mut out = preset.as_object().cloned().unwrap_or_default();
    let id = preset
        .get("id")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let name = preset.get("name").and_then(Value::as_str).unwrap_or("");
    let query = preset.get("query").and_then(Value::as_str).unwrap_or("");
    let sort = normalize_search_sort(
        preset
            .get("sort")
            .and_then(Value::as_str)
            .unwrap_or("popular_desc"),
    );
    let search_target = match preset
        .get("searchTarget")
        .and_then(Value::as_str)
        .unwrap_or("partial_match_for_tags")
        .trim()
        .to_ascii_lowercase()
        .as_str()
    {
        "exact_match_for_tags" | "exact" => "exact_match_for_tags",
        "title_and_caption" => "title_and_caption",
        _ => "partial_match_for_tags",
    };
    let hide_ai_flag = preset
        .get("hideAi")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let ai_filter = to_kotlin_ai_filter(
        preset.get("aiFilter").and_then(Value::as_str).unwrap_or(""),
        hide_ai_flag,
    );
    let hide_r18_flag = preset
        .get("hideR18")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let r18_filter = to_kotlin_r18_filter(
        preset
            .get("r18Filter")
            .and_then(Value::as_str)
            .unwrap_or(""),
        hide_r18_flag,
    );
    let size_filter = to_kotlin_size_filter(
        preset
            .get("sizeFilter")
            .and_then(Value::as_str)
            .unwrap_or("ALL"),
    );
    let min_bookmarks = preset
        .get("minBookmarks")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let auto_check = preset
        .get("autoCheckEnabled")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let unread = preset
        .get("unreadNewCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let last_known = preset
        .get("lastKnownCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let sort_order = preset.get("sortOrder").and_then(Value::as_i64).unwrap_or(0);
    let updated_at = preset.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
    let last_checked_at = preset
        .get("lastCheckedAt")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    out.insert("id".into(), json!(id));
    out.insert("name".into(), json!(name));
    out.insert("query".into(), json!(query));
    out.insert("sort".into(), json!(sort));
    out.insert("searchTarget".into(), json!(search_target));
    out.insert("aiFilter".into(), json!(ai_filter));
    out.insert("r18Filter".into(), json!(r18_filter));
    out.insert("sizeFilter".into(), json!(size_filter));
    out.insert("minBookmarks".into(), json!(min_bookmarks));
    out.insert("autoCheckEnabled".into(), json!(auto_check));
    out.insert("unreadNewCount".into(), json!(unread));
    out.insert("lastKnownCount".into(), json!(last_known));
    out.insert("hideAi".into(), json!(ai_filter == "HIDE_AI"));
    out.insert("hideR18".into(), json!(r18_filter == "SAFE_ONLY"));
    out.insert("sortOrder".into(), json!(sort_order));
    out.insert("updatedAt".into(), json!(updated_at));
    out.insert("lastCheckedAt".into(), json!(last_checked_at));
    out.insert(
        "collectionConfig".into(),
        crate::search_presets_and_ranking::collection_runs::normalize_collection_config(
            preset.get("collectionConfig"),
        ),
    );
    // Remove derived/transient fields that differ purely by local SQLite count.
    out.remove("collectedCount");
    if out.get("startDate").is_some_and(Value::is_null) {
        out.remove("startDate");
    }
    if out.get("endDate").is_some_and(Value::is_null) {
        out.remove("endDate");
    }
    Value::Object(out)
}

/// Converts a preset JSON object (from Rust SQLite or sync snapshot) into Kotlin `SearchPreset`,
/// preserving extended Venire metadata (`sortOrder`, `updatedAt`, `startDate`, `endDate`, `lastCheckedAt`).
pub fn format_preset_for_cmp(preset: &Value) -> Value {
    let id = preset.get("id").and_then(Value::as_str).unwrap_or("");
    let name = preset.get("name").and_then(Value::as_str).unwrap_or("");
    let query = preset.get("query").and_then(Value::as_str).unwrap_or("");
    let sort = to_kotlin_search_sort(
        preset
            .get("sort")
            .and_then(Value::as_str)
            .unwrap_or("date_desc"),
    );
    let search_target = to_kotlin_search_target(
        preset
            .get("searchTarget")
            .and_then(Value::as_str)
            .unwrap_or("partial_match_for_tags"),
    );
    let hide_ai = preset
        .get("hideAi")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let ai_filter = to_kotlin_ai_filter(
        preset.get("aiFilter").and_then(Value::as_str).unwrap_or(""),
        hide_ai,
    );
    let hide_r18 = preset
        .get("hideR18")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let r18_filter = to_kotlin_r18_filter(
        preset
            .get("r18Filter")
            .and_then(Value::as_str)
            .unwrap_or(""),
        hide_r18,
    );
    let size_filter = to_kotlin_size_filter(
        preset
            .get("sizeFilter")
            .and_then(Value::as_str)
            .unwrap_or("ALL"),
    );
    let min_bookmarks = preset
        .get("minBookmarks")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let auto_check = preset
        .get("autoCheckEnabled")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let unread = preset
        .get("unreadNewCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let last_known = preset
        .get("lastKnownCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let mut obj = serde_json::Map::new();
    obj.insert("id".into(), json!(id));
    obj.insert("name".into(), json!(name));
    obj.insert("query".into(), json!(query));
    obj.insert("sort".into(), json!(sort));
    obj.insert("searchTarget".into(), json!(search_target));
    obj.insert("aiFilter".into(), json!(ai_filter));
    obj.insert("r18Filter".into(), json!(r18_filter));
    obj.insert("sizeFilter".into(), json!(size_filter));
    obj.insert("minBookmarks".into(), json!(min_bookmarks));
    obj.insert("lastKnownCount".into(), json!(last_known));
    obj.insert("unreadNewCount".into(), json!(unread));
    obj.insert("autoCheckEnabled".into(), json!(auto_check));
    if let Some(order) = preset.get("sortOrder").and_then(Value::as_i64) {
        obj.insert("sortOrder".into(), json!(order));
    }
    if let Some(updated_at) = preset.get("updatedAt").and_then(Value::as_i64) {
        obj.insert("updatedAt".into(), json!(updated_at));
    }
    if let Some(last_checked) = preset.get("lastCheckedAt").and_then(Value::as_i64) {
        obj.insert("lastCheckedAt".into(), json!(last_checked));
    }
    if let Some(start_date) = preset
        .get("startDate")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
    {
        obj.insert("startDate".into(), json!(start_date));
    }
    if let Some(end_date) = preset
        .get("endDate")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
    {
        obj.insert("endDate".into(), json!(end_date));
    }
    obj.insert(
        "collectionConfig".into(),
        crate::search_presets_and_ranking::collection_runs::normalize_collection_config(
            preset.get("collectionConfig"),
        ),
    );
    Value::Object(obj)
}

/// Flattens either `presetWorks` or CMP `{ v, w }` into deduplicated `(presetId, workId)` items.
pub fn flatten_preset_collections_to_works(val: Option<&Value>) -> Vec<Value> {
    let Some(v) = val else {
        return Vec::new();
    };
    if let Some(arr) = v.as_array() {
        return arr.clone();
    }
    let Some(obj) = v.as_object() else {
        return Vec::new();
    };
    let mut out = Vec::new();
    if let Some(arr) = obj.get("presetWorks").and_then(Value::as_array) {
        out.extend(arr.iter().cloned());
    }
    let works_arr = obj
        .get("w")
        .or_else(|| obj.get("works"))
        .and_then(Value::as_array);
    let versions_arr = obj
        .get("v")
        .or_else(|| obj.get("versions"))
        .and_then(Value::as_array);
    if let (Some(works), Some(versions)) = (works_arr, versions_arr) {
        let mut by_id = HashMap::<i64, &Value>::new();
        for w in works {
            if let Some(wid) = w
                .get("id")
                .or_else(|| w.get("w"))
                .or_else(|| w.get("workId"))
                .and_then(Value::as_i64)
            {
                by_id.insert(wid, w);
            }
        }
        let mut by_preset = BTreeMap::<String, Vec<&Value>>::new();
        for ver in versions {
            let pid = ver
                .get("presetId")
                .or_else(|| ver.get("p"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if !pid.is_empty() {
                by_preset.entry(pid.to_string()).or_default().push(ver);
            }
        }
        for (pid, vers) in by_preset {
            let active: Vec<&Value> = vers
                .iter()
                .copied()
                .filter(|ver| {
                    ver.get("archivedAt")
                        .or_else(|| ver.get("a"))
                        .is_none_or(Value::is_null)
                })
                .collect();
            let selected: Vec<&Value> = if !active.is_empty() {
                active
            } else if let Some(latest) = vers.iter().copied().max_by_key(|ver| {
                let arch = ver
                    .get("archivedAt")
                    .or_else(|| ver.get("a"))
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let created = ver
                    .get("createdAt")
                    .or_else(|| ver.get("c"))
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                (arch, created)
            }) {
                vec![latest]
            } else {
                Vec::new()
            };
            for ver in selected {
                let Some(links) = ver
                    .get("links")
                    .or_else(|| ver.get("l"))
                    .and_then(Value::as_array)
                else {
                    continue;
                };
                for link in links {
                    let Some(wid) = link
                        .get("workId")
                        .or_else(|| link.get("w"))
                        .or_else(|| link.get("id"))
                        .and_then(Value::as_i64)
                    else {
                        continue;
                    };
                    let Some(w) = by_id.get(&wid) else { continue };
                    let mut item = canonicalize_collected_work(&pid, w, link);
                    if let Some(m) = item.as_object_mut() {
                        m.insert("presetId".into(), json!(pid));
                    }
                    out.push(item);
                }
            }
        }
    }
    out
}

fn canonicalize_collected_work(preset_id: &str, w: &Value, link: &Value) -> Value {
    let wid = w
        .get("id")
        .or_else(|| w.get("workId"))
        .or_else(|| w.get("w"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let title = w
        .get("title")
        .or_else(|| w.get("t"))
        .and_then(Value::as_str)
        .unwrap_or("");
    let author_id = w
        .get("authorId")
        .or_else(|| w.get("au"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let author_name = w
        .get("authorName")
        .or_else(|| w.get("author"))
        .or_else(|| w.get("an"))
        .and_then(Value::as_str)
        .unwrap_or("");
    let preview_url = w
        .get("previewUrl")
        .or_else(|| w.get("coverUrl"))
        .or_else(|| w.get("thumb"))
        .or_else(|| w.get("th"))
        .and_then(Value::as_str)
        .unwrap_or("");
    let page_count = w
        .get("pageCount")
        .or_else(|| w.get("pc"))
        .and_then(Value::as_i64)
        .unwrap_or(1)
        .max(1);
    let width = w
        .get("width")
        .or_else(|| w.get("wd"))
        .and_then(Value::as_i64)
        .filter(|v| *v > 0)
        .unwrap_or(900);
    let height = w
        .get("height")
        .or_else(|| w.get("ht"))
        .and_then(Value::as_i64)
        .filter(|v| *v > 0)
        .unwrap_or(1200);
    let bookmarks = w
        .get("totalBookmarks")
        .or_else(|| w.get("bookmarks"))
        .or_else(|| w.get("b"))
        .or_else(|| link.get("frozenBookmarks"))
        .or_else(|| link.get("fb"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let views = w
        .get("totalViews")
        .or_else(|| w.get("views"))
        .or_else(|| w.get("v"))
        .or_else(|| link.get("frozenViews"))
        .or_else(|| link.get("fv"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let work_type = w
        .get("type")
        .or_else(|| w.get("workType"))
        .and_then(Value::as_str)
        .unwrap_or("illust");
    let is_ai = w.get("isAi").and_then(Value::as_bool).unwrap_or_else(|| {
        w.get("aiType")
            .or_else(|| w.get("ai"))
            .and_then(Value::as_i64)
            .is_some_and(|x| x == 2)
    });
    let is_r18 = w.get("isR18").and_then(Value::as_bool).unwrap_or_else(|| {
        w.get("restriction")
            .or_else(|| w.get("r"))
            .and_then(Value::as_i64)
            .is_some_and(|x| x > 0)
    });
    let tags = w
        .get("tags")
        .or_else(|| w.get("tg"))
        .cloned()
        .unwrap_or_else(|| json!([]));
    let published_at = w
        .get("createDate")
        .or_else(|| w.get("publishedAt"))
        .and_then(Value::as_str)
        .map(ToOwned::to_owned)
        .or_else(|| {
            w.get("publishedAt")
                .or_else(|| w.get("pa"))
                .and_then(Value::as_i64)
                .and_then(chrono::DateTime::from_timestamp_millis)
                .map(|dt| dt.format("%Y-%m-%dT%H:%M:%SZ").to_string())
        })
        .or_else(|| {
            w.get("publishedDay")
                .or_else(|| w.get("pd"))
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
        })
        .unwrap_or_default();
    let observed_at = w
        .get("observedAt")
        .or_else(|| w.get("o"))
        .or_else(|| link.get("frozenObservedAt"))
        .or_else(|| link.get("fo"))
        .or_else(|| link.get("linkedAt"))
        .or_else(|| link.get("la"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    json!({
        "presetId": preset_id,
        "workId": wid,
        "title": title,
        "authorId": author_id,
        "authorName": author_name,
        "previewUrl": preview_url,
        "pageCount": page_count,
        "width": width,
        "height": height,
        "bookmarks": bookmarks,
        "views": views,
        "workType": work_type,
        "isAi": is_ai,
        "isR18": is_r18,
        "tags": tags,
        "publishedAt": published_at,
        "observedAt": observed_at,
    })
}

fn item_key_merge_arrays(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    key_fn: impl Fn(&Value) -> Option<String>,
    score_fn: impl Fn(&Value) -> i64,
    remote_preferred: bool,
) -> (Vec<Value>, usize, usize, usize) {
    let to_map = |val: Option<&Value>| -> BTreeMap<String, Value> {
        let mut m = BTreeMap::new();
        if let Some(arr) = val.and_then(Value::as_array) {
            for item in arr {
                if let Some(k) = key_fn(item) {
                    m.insert(k, item.clone());
                }
            }
        }
        m
    };
    let bm = to_map(base);
    let lm = to_map(local);
    let rm = to_map(remote);
    let mut keys = BTreeSet::new();
    keys.extend(lm.keys().cloned());
    keys.extend(rm.keys().cloned());

    let mut out = Vec::new();
    let mut local_changed = 0usize;
    let mut remote_changed = 0usize;
    let mut conflicts = 0usize;

    for k in keys {
        let bv = bm.get(&k);
        let lv = lm.get(&k);
        let rv = rm.get(&k);
        match (lv, rv) {
            (Some(l), Some(r)) if l == r => out.push(l.clone()),
            (Some(l), Some(r)) => {
                let ls = score_fn(l);
                let rs = score_fn(r);
                let choose_remote = if Some(l) == bv && Some(r) != bv {
                    true
                } else if Some(r) == bv && Some(l) != bv {
                    false
                } else {
                    conflicts += 1;
                    if rs != ls { rs > ls } else { remote_preferred }
                };
                if choose_remote {
                    remote_changed += 1;
                    out.push(r.clone());
                } else {
                    local_changed += 1;
                    out.push(l.clone());
                }
            }
            (Some(l), None) => {
                if let Some(b) = bv
                    && b == l
                {
                    // Deleted remotely while unchanged locally.
                    remote_changed += 1;
                    continue;
                }
                local_changed += 1;
                out.push(l.clone());
            }
            (None, Some(r)) => {
                if let Some(b) = bv
                    && b == r
                {
                    // Deleted locally while unchanged remotely.
                    local_changed += 1;
                    continue;
                }
                remote_changed += 1;
                out.push(r.clone());
            }
            (None, None) => {}
        }
    }
    (out, local_changed, remote_changed, conflicts)
}

/// Performs item-level three-way merge for collection domains so empty local lists
/// never clobber populated remote CMP domains.
pub fn merge_domain_three_way(
    domain: &str,
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    match domain {
        "searchPresets" => {
            let canon = |src: Option<&Value>| -> Option<Value> {
                let arr = src?.as_array()?;
                Some(Value::Array(
                    arr.iter().map(canonicalize_search_preset).collect(),
                ))
            };
            let b_c = canon(base);
            let l_c = canon(local);
            let r_c = canon(remote);
            let (items, lc, rc, c) = item_key_merge_arrays(
                b_c.as_ref(),
                l_c.as_ref(),
                r_c.as_ref(),
                |v| {
                    v.get("id")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().to_string())
                        .filter(|s| !s.is_empty())
                },
                |v| {
                    v.get("updatedAt")
                        .or_else(|| v.get("lastCheckedAt"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0)
                },
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "searchHistory" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    let term = v.get("term").and_then(Value::as_str)?.trim();
                    if term.is_empty() {
                        return None;
                    }
                    let pid = v
                        .get("providerId")
                        .and_then(Value::as_str)
                        .unwrap_or("pixiv");
                    let pinned = v.get("isPinned").and_then(Value::as_bool).unwrap_or(false);
                    Some(format!("{pid}:{pinned}:{term}"))
                },
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "favoriteTags" => {
            let normalize_favs = |val: Option<&Value>| -> Option<Value> {
                let arr = val?.as_array()?;
                let mapped: Vec<Value> = arr
                    .iter()
                    .filter_map(|v| {
                        let name = v
                            .as_str()
                            .or_else(|| v.get("name").and_then(Value::as_str))
                            .or_else(|| v.get("tag").and_then(Value::as_str))?
                            .trim();
                        if name.is_empty() {
                            return None;
                        }
                        let key = v
                            .get("key")
                            .and_then(Value::as_str)
                            .map(|s| s.to_ascii_lowercase())
                            .unwrap_or_else(|| name.to_ascii_lowercase());
                        let ts = v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                        let del = v.get("deleted").and_then(Value::as_bool).unwrap_or(false);
                        Some(json!({ "key": key, "name": name, "updatedAt": ts, "deleted": del }))
                    })
                    .collect();
                Some(Value::Array(mapped))
            };
            let b_norm = normalize_favs(base);
            let l_norm = normalize_favs(local);
            let r_norm = normalize_favs(remote);
            let (items, lc, rc, c) = item_key_merge_arrays(
                b_norm.as_ref(),
                l_norm.as_ref(),
                r_norm.as_ref(),
                |v| v.get("key").and_then(Value::as_str).map(ToOwned::to_owned),
                |v| {
                    let ts = v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    let del = i64::from(v.get("deleted").and_then(Value::as_bool).unwrap_or(false));
                    ts.saturating_mul(2).saturating_add(del)
                },
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "history" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    let wid = v.get("workId").and_then(Value::as_i64)?;
                    let wt = v
                        .get("workType")
                        .and_then(Value::as_str)
                        .unwrap_or("illust");
                    Some(format!("{wt}:{wid}"))
                },
                |v| v.get("visitedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "watchLater" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    let wid = v.get("workId").and_then(Value::as_i64)?;
                    let wt = v
                        .get("workType")
                        .and_then(Value::as_str)
                        .unwrap_or("illust");
                    Some(format!("{wt}:{wid}"))
                },
                |v| v.get("addedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "mutes" => {
            let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
                src?.get(field)
                    .and_then(Value::as_array)
                    .map(|a| Value::Array(a.clone()))
            };
            let (tags, lc1, rc1, c1) = item_key_merge_arrays(
                get_arr(base, "tags").as_ref(),
                get_arr(local, "tags").as_ref(),
                get_arr(remote, "tags").as_ref(),
                |v| {
                    v.as_str()
                        .or_else(|| v.get("tagName").and_then(Value::as_str))
                        .map(|s| s.trim().to_ascii_lowercase())
                        .filter(|s| !s.is_empty())
                },
                |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let (users, lc2, rc2, c2) = item_key_merge_arrays(
                get_arr(base, "users").as_ref(),
                get_arr(local, "users").as_ref(),
                get_arr(remote, "users").as_ref(),
                |v| {
                    v.get("userId")
                        .and_then(Value::as_i64)
                        .map(|id| id.to_string())
                },
                |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let (works, lc3, rc3, c3) = item_key_merge_arrays(
                get_arr(base, "works").as_ref(),
                get_arr(local, "works").as_ref(),
                get_arr(remote, "works").as_ref(),
                |v| {
                    let wid = v.get("workId").and_then(Value::as_i64)?;
                    let wt = v
                        .get("workType")
                        .and_then(Value::as_str)
                        .unwrap_or("illust");
                    Some(format!("{wt}:{wid}"))
                },
                |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (
                Some(json!({ "tags": tags, "users": users, "works": works })),
                lc1 + lc2 + lc3,
                rc1 + rc2 + rc3,
                c1 + c2 + c3,
            )
        }
        "presetCollections" => {
            let b_flat = Value::Array(flatten_preset_collections_to_works(base));
            let l_flat = Value::Array(flatten_preset_collections_to_works(local));
            let r_flat = Value::Array(flatten_preset_collections_to_works(remote));
            let (works, lc, rc, c) = item_key_merge_arrays(
                base.map(|_| &b_flat),
                local.map(|_| &l_flat),
                remote.map(|_| &r_flat),
                |v| {
                    let pid = v.get("presetId").and_then(Value::as_str)?.trim();
                    let wid = v
                        .get("workId")
                        .or_else(|| v.get("id"))
                        .and_then(Value::as_i64)?;
                    if pid.is_empty() || wid <= 0 {
                        return None;
                    }
                    Some(format!("{pid}:{wid}"))
                },
                |v| v.get("observedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(json!({ "presetWorks": works })), lc, rc, c)
        }
        "collections" => {
            let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
                src?.get(field)
                    .and_then(Value::as_array)
                    .map(|a| Value::Array(a.clone()))
            };
            let (pools, lc1, rc1, c1) = item_key_merge_arrays(
                get_arr(base, "pools").as_ref(),
                get_arr(local, "pools").as_ref(),
                get_arr(remote, "pools").as_ref(),
                |v| {
                    v.get("poolId")
                        .and_then(Value::as_str)
                        .map(ToOwned::to_owned)
                },
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let (bookmarks, lc2, rc2, c2) = item_key_merge_arrays(
                get_arr(base, "sourceBookmarks").as_ref(),
                get_arr(local, "sourceBookmarks").as_ref(),
                get_arr(remote, "sourceBookmarks").as_ref(),
                |v| {
                    v.get("canonicalKey")
                        .and_then(Value::as_str)
                        .map(ToOwned::to_owned)
                },
                |v| v.get("savedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let b_pw = get_arr(base, "presetWorks");
            let l_pw = get_arr(local, "presetWorks");
            let r_pw = get_arr(remote, "presetWorks");
            let (pworks, lc3, rc3, c3) = item_key_merge_arrays(
                b_pw.as_ref(),
                l_pw.as_ref(),
                r_pw.as_ref(),
                |v| {
                    let pid = v.get("presetId").and_then(Value::as_str)?.trim();
                    let wid = v
                        .get("workId")
                        .or_else(|| v.get("id"))
                        .and_then(Value::as_i64)?;
                    Some(format!("{pid}:{wid}"))
                },
                |v| v.get("observedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (
                Some(json!({
                    "pools": pools,
                    "sourceBookmarks": bookmarks,
                    "presetWorks": pworks,
                })),
                lc1 + lc2 + lc3,
                rc1 + rc2 + rc3,
                c1 + c2 + c3,
            )
        }
        "quickReviewStates" => {
            let merged = match (local, remote) {
                (Some(l), Some(r)) => Some(merge_quick_review_state_maps(l, r, 0)),
                (Some(l), None) => Some(l.clone()),
                (None, Some(r)) => Some(r.clone()),
                (None, None) => None,
            };
            let lc = usize::from(local.is_some() && merged.as_ref() != remote);
            let rc = usize::from(remote.is_some() && merged.as_ref() != local);
            (merged, lc, rc, 0)
        }
        "workspaces" => merge_workspaces_three_way(base, local, remote, remote_preferred),
        "feedProgress" => merge_feed_progress_three_way(base, local, remote, remote_preferred),
        "keeps" => merge_keeps_three_way(base, local, remote, remote_preferred),
        "bookmarkStates" => merge_bookmark_states_three_way(base, local, remote, remote_preferred),
        "subscriptions" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    v.get("id")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().to_string())
                        .filter(|s| !s.is_empty())
                },
                |v| {
                    let checked = v.get("lastCheckedAt").and_then(Value::as_i64).unwrap_or(0);
                    let created = v.get("createdAt").and_then(Value::as_i64).unwrap_or(0);
                    checked.max(created)
                },
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "readerArchive" => merge_reader_archive_three_way(base, local, remote, remote_preferred),
        "workspaceBubbles" => merge_keyed_lww_map_three_way(base, local, remote, remote_preferred),
        "discoveryProfile" => {
            merge_discovery_profile_three_way(base, local, remote, remote_preferred)
        }
        "providerVisibility" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    v.get("providerId")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().to_string())
                        .filter(|s| !s.is_empty())
                },
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "feedLayouts" => merge_feed_layouts_three_way(base, local, remote, remote_preferred),
        "presetInspector" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    v.get("presetId")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().to_string())
                        .filter(|s| !s.is_empty())
                },
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "tagDictionaryUser" => {
            merge_tag_dictionary_user_three_way(base, local, remote, remote_preferred)
        }
        "emojiReactions" => crate::sync_backup_domains::merge_emoji_reactions_three_way(
            base,
            local,
            remote,
            remote_preferred,
        ),
        _ => (local.or(remote).cloned(), 0, 0, 0),
    }
}

const PINNED_AUTHORS_CAP: usize = 60;

fn normalize_pinned_authors_array(val: Option<&Value>) -> Vec<Value> {
    let parsed: Option<Vec<Value>> = match val {
        Some(Value::Array(arr)) => Some(arr.clone()),
        Some(Value::String(s)) => serde_json::from_str::<Value>(s)
            .ok()
            .and_then(|v| v.as_array().cloned()),
        _ => None,
    };
    let Some(arr) = parsed else {
        return Vec::new();
    };
    let mut by_uid: BTreeMap<i64, Value> = BTreeMap::new();
    for item in arr {
        let uid = item
            .get("userId")
            .and_then(|v| v.as_i64().or_else(|| v.as_str()?.trim().parse().ok()))
            .unwrap_or(0);
        if uid <= 0 {
            continue;
        }
        let pinned_at = item.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let prev_ts = by_uid
            .get(&uid)
            .and_then(|v| v.get("pinnedAt").and_then(Value::as_i64))
            .unwrap_or(-1);
        if pinned_at >= prev_ts {
            let mut obj = item.as_object().cloned().unwrap_or_default();
            obj.insert("userId".into(), json!(uid));
            obj.insert("pinnedAt".into(), json!(pinned_at));
            by_uid.insert(uid, Value::Object(obj));
        }
    }
    let mut out: Vec<Value> = by_uid.into_values().collect();
    out.sort_by(|a, b| {
        let ta = a.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let tb = b.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let ua = a.get("userId").and_then(Value::as_i64).unwrap_or(0);
        let ub = b.get("userId").and_then(Value::as_i64).unwrap_or(0);
        tb.cmp(&ta).then_with(|| ua.cmp(&ub))
    });
    out.truncate(PINNED_AUTHORS_CAP);
    out
}

pub fn merge_pinned_authors_setting_values(
    base: Option<&Value>,
    local: &Value,
    remote: &Value,
    remote_preferred: bool,
) -> (Value, bool) {
    let b_arr = Value::Array(normalize_pinned_authors_array(base));
    let l_arr = Value::Array(normalize_pinned_authors_array(Some(local)));
    let r_arr = Value::Array(normalize_pinned_authors_array(Some(remote)));
    let (mut merged, _lc, rc, _conf) = item_key_merge_arrays(
        base.map(|_| &b_arr),
        Some(&l_arr),
        Some(&r_arr),
        |v| {
            v.get("userId")
                .and_then(Value::as_i64)
                .map(|id| id.to_string())
        },
        |v| v.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    merged.sort_by(|a, b| {
        let ta = a.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let tb = b.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let ua = a.get("userId").and_then(Value::as_i64).unwrap_or(0);
        let ub = b.get("userId").and_then(Value::as_i64).unwrap_or(0);
        tb.cmp(&ta).then_with(|| ua.cmp(&ub))
    });
    merged.truncate(PINNED_AUTHORS_CAP);
    let encoded = serde_json::to_string(&merged).unwrap_or_else(|_| "[]".to_string());
    (Value::String(encoded), rc > 0)
}

fn parse_illust_work_id(work_key: &str) -> Option<i64> {
    let trimmed = work_key.trim();
    let rest = trimmed
        .strip_prefix("illust:")
        .or_else(|| trimmed.strip_prefix("manga:"))?;
    rest.trim().parse::<i64>().ok().filter(|id| *id > 0)
}

fn cmp_comic_archive_to_reader_archive(val: &Value) -> Option<Value> {
    let obj = val.as_object()?;
    let mut progress = Vec::new();
    if let Some(p_arr) = obj.get("p").and_then(Value::as_array) {
        for entry in p_arr {
            let Some(illust_id) = entry.get("i").and_then(Value::as_i64).filter(|id| *id > 0)
            else {
                continue;
            };
            let p_obj = entry.get("p").and_then(Value::as_object);
            let pos = p_obj
                .and_then(|m| m.get("p").or_else(|| m.get("page")))
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let total = p_obj
                .and_then(|m| m.get("t").or_else(|| m.get("total")))
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let updated_at = p_obj
                .and_then(|m| m.get("u").or_else(|| m.get("updatedAt")))
                .and_then(Value::as_i64)
                .or_else(|| {
                    entry
                        .get("v")
                        .and_then(|v| v.get("t"))
                        .and_then(Value::as_i64)
                })
                .unwrap_or(0);
            progress.push(json!({
                "accountId": 0,
                "workKey": format!("illust:{illust_id}"),
                "workType": "manga",
                "position": pos,
                "total": total,
                "chapterIndex": 0,
                "scrollRatio": 0.0,
                "updatedAt": updated_at,
            }));
        }
    }
    let mut bookmarks = Vec::new();
    if let Some(b_arr) = obj.get("b").and_then(Value::as_array) {
        for entry in b_arr {
            let Some(entry_illust_id) = entry.get("i").and_then(Value::as_i64).filter(|id| *id > 0)
            else {
                continue;
            };
            let Some(items) = entry.get("b").and_then(Value::as_array) else {
                continue;
            };
            for bm in items {
                let illust_id = bm
                    .get("i")
                    .and_then(Value::as_i64)
                    .filter(|id| *id > 0)
                    .unwrap_or(entry_illust_id);
                let bid = bm.get("id").and_then(Value::as_str).unwrap_or("").trim();
                if bid.is_empty() {
                    continue;
                }
                let pos = bm.get("p").and_then(Value::as_i64).unwrap_or(0);
                let excerpt = bm.get("n").and_then(Value::as_str).unwrap_or("");
                let created_at = bm.get("c").and_then(Value::as_i64).unwrap_or(0);
                bookmarks.push(json!({
                    "accountId": 0,
                    "workKey": format!("illust:{illust_id}"),
                    "bookmarkId": bid,
                    "label": format!("P{}", pos + 1),
                    "position": pos,
                    "excerpt": excerpt,
                    "createdAt": created_at,
                }));
            }
        }
    }
    if progress.is_empty() && bookmarks.is_empty() {
        return None;
    }
    Some(json!({ "progress": progress, "bookmarks": bookmarks }))
}

fn reader_archive_to_cmp_comic_archive(val: &Value) -> Option<Value> {
    let obj = val.as_object()?;
    let mut p_by_id: BTreeMap<i64, Value> = BTreeMap::new();
    if let Some(arr) = obj.get("progress").and_then(Value::as_array) {
        for item in arr {
            let Some(wk) = item.get("workKey").and_then(Value::as_str) else {
                continue;
            };
            let Some(illust_id) = parse_illust_work_id(wk) else {
                continue;
            };
            let pos = item.get("position").and_then(Value::as_i64).unwrap_or(0);
            let total = item.get("total").and_then(Value::as_i64).unwrap_or(0);
            let updated_at = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
            let prev_ts = p_by_id
                .get(&illust_id)
                .and_then(|v| v.get("p").and_then(|p| p.get("u")).and_then(Value::as_i64))
                .unwrap_or(-1);
            if updated_at >= prev_ts {
                p_by_id.insert(
                    illust_id,
                    json!({
                        "i": illust_id,
                        "p": { "p": pos, "t": total, "u": updated_at },
                        "v": { "t": updated_at },
                    }),
                );
            }
        }
    }
    let mut b_by_id: BTreeMap<i64, Vec<Value>> = BTreeMap::new();
    if let Some(arr) = obj.get("bookmarks").and_then(Value::as_array) {
        for item in arr {
            let Some(wk) = item.get("workKey").and_then(Value::as_str) else {
                continue;
            };
            let Some(illust_id) = parse_illust_work_id(wk) else {
                continue;
            };
            let bid = item
                .get("bookmarkId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if bid.is_empty() {
                continue;
            }
            let pos = item.get("position").and_then(Value::as_i64).unwrap_or(0);
            let excerpt = item.get("excerpt").and_then(Value::as_str).unwrap_or("");
            let created_at = item.get("createdAt").and_then(Value::as_i64).unwrap_or(0);
            b_by_id.entry(illust_id).or_default().push(json!({
                "id": bid,
                "i": illust_id,
                "p": pos,
                "t": "",
                "u": "",
                "n": excerpt,
                "c": created_at,
            }));
        }
    }
    if p_by_id.is_empty() && b_by_id.is_empty() {
        return None;
    }
    let p_vec: Vec<Value> = p_by_id.into_values().collect();
    let b_vec: Vec<Value> = b_by_id
        .into_iter()
        .map(|(illust_id, list)| {
            let max_c = list
                .iter()
                .filter_map(|v| v.get("c").and_then(Value::as_i64))
                .max()
                .unwrap_or(0);
            json!({
                "i": illust_id,
                "b": list,
                "v": { "t": max_c },
            })
        })
        .collect();
    Some(json!({ "p": p_vec, "b": b_vec }))
}

fn merge_workspaces_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    match (local, remote) {
        (Some(l), None) => (Some(l.clone()), 1, 0, 0),
        (None, Some(r)) => (Some(r.clone()), 0, 1, 0),
        (None, None) => (None, 0, 0, 0),
        (Some(l), Some(r)) => {
            if Some(l) == base {
                return (Some(r.clone()), 0, 1, 0);
            }
            if Some(r) == base {
                return (Some(l.clone()), 1, 0, 0);
            }
            let get_arr = |src: Option<&Value>| -> Option<Value> {
                src?.get("workspaces")
                    .and_then(Value::as_array)
                    .map(|a| Value::Array(a.clone()))
            };
            let (workspaces, lc, rc, c) = item_key_merge_arrays(
                get_arr(base).as_ref(),
                get_arr(Some(l)).as_ref(),
                get_arr(Some(r)).as_ref(),
                |v| v.get("id").and_then(Value::as_str).map(ToOwned::to_owned),
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let max_ts = |src: &Value| -> i64 {
                src.get("workspaces")
                    .and_then(Value::as_array)
                    .map(|a| {
                        a.iter()
                            .filter_map(|w| w.get("updatedAt").and_then(Value::as_i64))
                            .max()
                            .unwrap_or(0)
                    })
                    .unwrap_or(0)
            };
            let l_ts = max_ts(l);
            let r_ts = max_ts(r);
            let pick_remote_active = if r_ts != l_ts {
                r_ts > l_ts
            } else {
                remote_preferred
            };
            let active = if pick_remote_active {
                r.get("activeWorkspaceId")
                    .or_else(|| l.get("activeWorkspaceId"))
            } else {
                l.get("activeWorkspaceId")
                    .or_else(|| r.get("activeWorkspaceId"))
            }
            .cloned()
            .unwrap_or(Value::Null);
            (
                Some(json!({ "activeWorkspaceId": active, "workspaces": workspaces })),
                lc,
                rc,
                c,
            )
        }
    }
}

fn merge_feed_progress_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
        src?.get(field)
            .and_then(Value::as_array)
            .map(|a| Value::Array(a.clone()))
    };
    let cp_key = |v: &Value| -> Option<String> {
        let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let sk = v.get("streamKey").and_then(Value::as_str)?.trim();
        if sk.is_empty() {
            return None;
        }
        Some(format!("{aid}:{sk}"))
    };
    let (mut checkpoints, lc1, rc1, c1) = item_key_merge_arrays(
        get_arr(base, "checkpoints").as_ref(),
        get_arr(local, "checkpoints").as_ref(),
        get_arr(remote, "checkpoints").as_ref(),
        cp_key,
        |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    let (tombstones, lc2, rc2, c2) = item_key_merge_arrays(
        get_arr(base, "tombstones").as_ref(),
        get_arr(local, "tombstones").as_ref(),
        get_arr(remote, "tombstones").as_ref(),
        cp_key,
        |v| v.get("deletedAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    let tb_map: HashMap<String, i64> = tombstones
        .iter()
        .filter_map(|t| {
            Some((
                cp_key(t)?,
                t.get("deletedAt").and_then(Value::as_i64).unwrap_or(0),
            ))
        })
        .collect();
    checkpoints.retain(|cp| {
        let Some(k) = cp_key(cp) else {
            return false;
        };
        let upd = cp.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
        tb_map.get(&k).is_none_or(|del| upd > *del)
    });
    (
        Some(json!({ "checkpoints": checkpoints, "tombstones": tombstones })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

/// 本机收藏状态按 `(accountId, illustId)` / blob `key` 做 LWW 并集合并。
/// 墓碑（`bookmarked = false` / `value = "0"`）是显式记录，参与比较；
/// 某一端缺少键只表示该端还没有这条状态，SHALL NOT 视为删除，
/// 否则设备间状态条数不同时会互相清空。
fn merge_bookmark_states_three_way(
    _base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let merge_records = |field: &str,
                         key_fn: &dyn Fn(&Value) -> Option<String>|
     -> (Vec<Value>, usize, usize, usize) {
        let to_map = |src: Option<&Value>| -> BTreeMap<String, Value> {
            let mut map = BTreeMap::new();
            if let Some(rows) = src.and_then(|v| v.get(field)).and_then(Value::as_array) {
                for row in rows {
                    if let Some(key) = key_fn(row) {
                        map.insert(key, row.clone());
                    }
                }
            }
            map
        };
        let lm = to_map(local);
        let rm = to_map(remote);
        let mut keys = BTreeSet::new();
        keys.extend(lm.keys().cloned());
        keys.extend(rm.keys().cloned());
        let mut out = Vec::new();
        let (mut lc, mut rc, mut conflicts) = (0usize, 0usize, 0usize);
        for key in keys {
            match (lm.get(&key), rm.get(&key)) {
                (Some(l), Some(r)) if l == r => out.push(l.clone()),
                (Some(l), Some(r)) => {
                    let ls = l.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    let rs = r.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    let choose_remote = if rs != ls { rs > ls } else { remote_preferred };
                    if rs == ls {
                        conflicts += 1;
                    }
                    if choose_remote {
                        rc += 1;
                        out.push(r.clone());
                    } else {
                        lc += 1;
                        out.push(l.clone());
                    }
                }
                (Some(l), None) => {
                    lc += 1;
                    out.push(l.clone());
                }
                (None, Some(r)) => {
                    rc += 1;
                    out.push(r.clone());
                }
                (None, None) => {}
            }
        }
        (out, lc, rc, conflicts)
    };

    let (states, lc1, rc1, c1) = merge_records("states", &|v| {
        let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let iid = v.get("illustId").and_then(Value::as_i64)?;
        Some(format!("{aid}:{iid}"))
    });
    let (blobs, lc2, rc2, c2) = merge_records("blobs", &|v| {
        v.get("key")
            .and_then(Value::as_str)
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty())
    });

    (
        Some(json!({ "states": states, "blobs": blobs })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

fn merge_tag_dictionary_user_three_way(
    _base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let merge_rows = |field: &str,
                      key_fn: &dyn Fn(&Value) -> Option<String>|
     -> (Vec<Value>, usize, usize, usize) {
        let to_map = |src: Option<&Value>| -> BTreeMap<String, Value> {
            let mut map = BTreeMap::new();
            if let Some(rows) = src.and_then(|v| v.get(field)).and_then(Value::as_array) {
                for row in rows {
                    if let Some(k) = key_fn(row) {
                        map.insert(k, row.clone());
                    }
                }
            }
            map
        };
        let lm = to_map(local);
        let rm = to_map(remote);
        let mut keys = BTreeSet::new();
        keys.extend(lm.keys().cloned());
        keys.extend(rm.keys().cloned());
        let mut out = Vec::new();
        let (mut lc, mut rc, mut conflicts) = (0usize, 0usize, 0usize);
        for key in keys {
            match (lm.get(&key), rm.get(&key)) {
                (Some(l), Some(r)) if l == r => out.push(l.clone()),
                (Some(l), Some(r)) => {
                    let ls = l
                        .get("updatedAt")
                        .or_else(|| l.get("createdAt"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0);
                    let rs = r
                        .get("updatedAt")
                        .or_else(|| r.get("createdAt"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0);
                    let choose_remote = if rs != ls { rs > ls } else { remote_preferred };
                    if rs == ls {
                        conflicts += 1;
                    }
                    if choose_remote {
                        rc += 1;
                        out.push(r.clone());
                    } else {
                        lc += 1;
                        out.push(l.clone());
                    }
                }
                (Some(l), None) => {
                    lc += 1;
                    out.push(l.clone());
                }
                (None, Some(r)) => {
                    rc += 1;
                    out.push(r.clone());
                }
                (None, None) => {}
            }
        }
        (out, lc, rc, conflicts)
    };

    let (overrides, lc1, rc1, c1) = merge_rows("overrides", &|v| {
        let ns = v.get("siteNamespace").and_then(Value::as_str)?.trim();
        let sub = v
            .get("subScope")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let raw = v.get("rawTag").and_then(Value::as_str)?.trim();
        let loc = v
            .get("locale")
            .and_then(Value::as_str)
            .unwrap_or("zh_CN")
            .trim();
        Some(format!("{ns}\x1f{sub}\x1f{raw}\x1f{loc}"))
    });
    let (aliases, lc2, rc2, c2) = merge_rows("aliases", &|v| {
        let ns = v.get("siteNamespace").and_then(Value::as_str)?.trim();
        let sub = v
            .get("subScope")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let alias = v.get("alias").and_then(Value::as_str)?.trim();
        let loc = v
            .get("locale")
            .and_then(Value::as_str)
            .unwrap_or("zh_CN")
            .trim();
        Some(format!("{ns}\x1f{sub}\x1f{alias}\x1f{loc}"))
    });
    let (local_tags, lc3, rc3, c3) = merge_rows("bookmarkLocalTags", &|v| {
        let src = v.get("sourceId").and_then(Value::as_str)?.trim();
        let svc = v
            .get("service")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let wid = v.get("workId").and_then(Value::as_str)?.trim();
        let tag = v.get("tag").and_then(Value::as_str)?.trim();
        Some(format!("{src}\x1f{svc}\x1f{wid}\x1f{tag}"))
    });
    (
        Some(json!({
            "overrides": overrides,
            "aliases": aliases,
            "bookmarkLocalTags": local_tags,
        })),
        lc1 + lc2 + lc3,
        rc1 + rc2 + rc3,
        c1 + c2 + c3,
    )
}

fn merge_keeps_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
        src?.get(field)
            .and_then(Value::as_array)
            .map(|a| Value::Array(a.clone()))
    };
    let (acct_keeps, lc1, rc1, c1) = item_key_merge_arrays(
        get_arr(base, "accountKeeps").as_ref(),
        get_arr(local, "accountKeeps").as_ref(),
        get_arr(remote, "accountKeeps").as_ref(),
        |v| {
            let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let sid = v.get("sourceId").and_then(Value::as_str)?.trim();
            let nid = v.get("nativeId").and_then(Value::as_str)?.trim();
            Some(format!("{aid}:{sid}:{nid}"))
        },
        |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    let (multi_keeps, lc2, rc2, c2) = item_key_merge_arrays(
        get_arr(base, "multiSourceKeeps").as_ref(),
        get_arr(local, "multiSourceKeeps").as_ref(),
        get_arr(remote, "multiSourceKeeps").as_ref(),
        |v| {
            let ck = v.get("canonicalKey").and_then(Value::as_str)?.trim();
            let sid = v.get("sourceId").and_then(Value::as_str)?.trim();
            let nid = v.get("nativeId").and_then(Value::as_str)?.trim();
            Some(format!("{ck}:{sid}:{nid}"))
        },
        |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    (
        Some(json!({ "accountKeeps": acct_keeps, "multiSourceKeeps": multi_keeps })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

fn merge_reader_archive_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
        src?.get(field)
            .and_then(Value::as_array)
            .map(|a| Value::Array(a.clone()))
    };
    let (progress, lc1, rc1, c1) = item_key_merge_arrays(
        get_arr(base, "progress").as_ref(),
        get_arr(local, "progress").as_ref(),
        get_arr(remote, "progress").as_ref(),
        |v| {
            let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wt = v.get("workType").and_then(Value::as_str).unwrap_or("novel");
            let wk = v.get("workKey").and_then(Value::as_str)?.trim();
            Some(format!("{aid}:{wt}:{wk}"))
        },
        |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    let (bookmarks, lc2, rc2, c2) = item_key_merge_arrays(
        get_arr(base, "bookmarks").as_ref(),
        get_arr(local, "bookmarks").as_ref(),
        get_arr(remote, "bookmarks").as_ref(),
        |v| {
            let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wk = v.get("workKey").and_then(Value::as_str)?.trim();
            let bid = v.get("bookmarkId").and_then(Value::as_str)?.trim();
            Some(format!("{aid}:{wk}:{bid}"))
        },
        |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    (
        Some(json!({ "progress": progress, "bookmarks": bookmarks })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

fn merge_keyed_lww_map_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let bm = base.and_then(Value::as_object);
    let lm = local.and_then(Value::as_object);
    let rm = remote.and_then(Value::as_object);
    let mut keys = BTreeSet::new();
    if let Some(m) = lm {
        keys.extend(m.keys().cloned());
    }
    if let Some(m) = rm {
        keys.extend(m.keys().cloned());
    }
    let mut out = Map::new();
    let mut lc = 0usize;
    let mut rc = 0usize;
    let mut conf = 0usize;
    for k in keys {
        let bv = bm.and_then(|m| m.get(&k));
        let lv = lm.and_then(|m| m.get(&k));
        let rv = rm.and_then(|m| m.get(&k));
        match (lv, rv) {
            (Some(l), Some(r)) if l == r => {
                out.insert(k, l.clone());
            }
            (Some(l), Some(r)) => {
                let choose_remote = if Some(l) == bv && Some(r) != bv {
                    true
                } else if Some(r) == bv && Some(l) != bv {
                    false
                } else {
                    conf += 1;
                    let lt = l.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    let rt = r.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    if rt != lt { rt > lt } else { remote_preferred }
                };
                if choose_remote {
                    rc += 1;
                    out.insert(k, r.clone());
                } else {
                    lc += 1;
                    out.insert(k, l.clone());
                }
            }
            (Some(l), None) => {
                if let Some(b) = bv
                    && b == l
                {
                    rc += 1;
                    continue;
                }
                lc += 1;
                out.insert(k, l.clone());
            }
            (None, Some(r)) => {
                if let Some(b) = bv
                    && b == r
                {
                    lc += 1;
                    continue;
                }
                rc += 1;
                out.insert(k, r.clone());
            }
            (None, None) => {}
        }
    }
    (Some(Value::Object(out)), lc, rc, conf)
}

fn merge_discovery_profile_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    match (local, remote) {
        (Some(l), None) => (Some(l.clone()), 1, 0, 0),
        (None, Some(r)) => (Some(r.clone()), 0, 1, 0),
        (None, None) => (None, 0, 0, 0),
        (Some(l), Some(r)) => {
            if Some(l) == base {
                return (Some(r.clone()), 0, 1, 0);
            }
            if Some(r) == base {
                return (Some(l.clone()), 1, 0, 0);
            }
            let l_ts = l.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
            let r_ts = r.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
            let choose_remote = if r_ts != l_ts {
                r_ts > l_ts
            } else {
                remote_preferred
            };
            let mut out = if choose_remote { r.clone() } else { l.clone() };
            let mut dismissed = BTreeSet::<String>::new();
            for src in [l, r] {
                if let Some(arr) = src.get("dismissedArtworkKeys").and_then(Value::as_array) {
                    for k in arr {
                        if let Some(s) = k.as_str() {
                            dismissed.insert(s.to_string());
                        }
                    }
                }
            }
            out["dismissedArtworkKeys"] = json!(dismissed.into_iter().collect::<Vec<_>>());
            if choose_remote {
                (Some(out), 0, 1, 1)
            } else {
                (Some(out), 1, 0, 1)
            }
        }
    }
}

fn merge_feed_layouts_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let sub_obj = |src: Option<&Value>, key: &str| -> Option<Value> {
        src?.get(key).filter(|v| v.is_object()).cloned()
    };
    let (layouts, lc1, rc1, c1) = merge_keyed_lww_map_three_way(
        sub_obj(base, "layouts").as_ref(),
        sub_obj(local, "layouts").as_ref(),
        sub_obj(remote, "layouts").as_ref(),
        remote_preferred,
    );
    let (filters, lc2, rc2, c2) = merge_keyed_lww_map_three_way(
        sub_obj(base, "mediaFilters").as_ref(),
        sub_obj(local, "mediaFilters").as_ref(),
        sub_obj(remote, "mediaFilters").as_ref(),
        remote_preferred,
    );
    (
        Some(json!({
            "layouts": layouts.unwrap_or_else(|| json!({})),
            "mediaFilters": filters.unwrap_or_else(|| json!({})),
        })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

/// Builds an Original Ptilo-compatible `PtiloSyncEnvelope` (schemaVersion 4) from a
/// merged canonical snapshot and current `settingsJson` string.
pub fn build_cmp_sync_envelope_value(
    merged: &Value,
    settings_json: Option<&str>,
    now_ms: i64,
) -> Value {
    let widget_boards = unwrap_widget_boards_map(merged.get("widgetBoards"));

    let search_presets: Vec<Value> = merged
        .get("searchPresets")
        .and_then(Value::as_array)
        .map(|arr| arr.iter().map(format_preset_for_cmp).collect())
        .unwrap_or_default();

    let browse_history: Vec<Value> = merged
        .get("history")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let work_id = item.get("workId").and_then(Value::as_i64)?;
                    let mut obj = Map::new();
                    obj.insert("workId".into(), json!(work_id));
                    obj.insert(
                        "title".into(),
                        json!(item.get("title").and_then(Value::as_str).unwrap_or("")),
                    );
                    obj.insert(
                        "authorId".into(),
                        json!(item.get("authorId").and_then(Value::as_i64).unwrap_or(0)),
                    );
                    obj.insert(
                        "authorName".into(),
                        json!(item.get("authorName").and_then(Value::as_str).unwrap_or("")),
                    );
                    obj.insert(
                        "coverUrl".into(),
                        json!(item.get("coverUrl").and_then(Value::as_str).unwrap_or("")),
                    );
                    obj.insert(
                        "workType".into(),
                        json!(
                            item.get("workType")
                                .and_then(Value::as_str)
                                .unwrap_or("illust")
                        ),
                    );
                    obj.insert(
                        "pageCount".into(),
                        json!(item.get("pageCount").and_then(Value::as_i64).unwrap_or(1)),
                    );
                    obj.insert(
                        "visitedAt".into(),
                        json!(
                            item.get("visitedAt")
                                .and_then(Value::as_i64)
                                .unwrap_or(now_ms)
                        ),
                    );
                    if let Some(tags) = item.get("tags").and_then(Value::as_array)
                        && !tags.is_empty()
                    {
                        obj.insert("tags".into(), Value::Array(tags.clone()));
                    }
                    if let Some(source_id) = item
                        .get("sourceId")
                        .and_then(Value::as_str)
                        .map(str::trim)
                        .filter(|s| !s.is_empty())
                    {
                        obj.insert("sourceId".into(), json!(source_id));
                    }
                    Some(Value::Object(obj))
                })
                .collect()
        })
        .unwrap_or_default();

    let watch_later: Vec<Value> = merged
        .get("watchLater")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let work_id = item.get("workId").and_then(Value::as_i64)?;
                    Some(json!({
                        "workId": work_id,
                        "workType": item.get("workType").and_then(Value::as_str).unwrap_or("illust"),
                        "title": item.get("title").and_then(Value::as_str).unwrap_or(""),
                        "authorName": item.get("authorName").and_then(Value::as_str).unwrap_or(""),
                        "coverUrl": item.get("coverUrl").and_then(Value::as_str).unwrap_or(""),
                        "addedAt": item.get("addedAt").and_then(Value::as_i64).unwrap_or(now_ms),
                    }))
                })
                .collect()
        })
        .unwrap_or_default();

    let mutes_obj = merged.get("mutes").and_then(Value::as_object);
    let muted_tags = mutes_obj
        .and_then(|m| m.get("tags"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let muted_users = mutes_obj
        .and_then(|m| m.get("users"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let muted_works = mutes_obj
        .and_then(|m| m.get("works"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();

    let favorite_tags: Vec<Value> = merged
        .get("favoriteTags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| {
                    let name = v
                        .as_str()
                        .or_else(|| v.get("name").and_then(Value::as_str))
                        .or_else(|| v.get("tag").and_then(Value::as_str))?
                        .trim();
                    if name.is_empty() {
                        return None;
                    }
                    let key = v
                        .get("key")
                        .and_then(Value::as_str)
                        .map(ToOwned::to_owned)
                        .unwrap_or_else(|| name.to_ascii_lowercase());
                    let updated_at = v.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
                    let deleted = v.get("deleted").and_then(Value::as_bool).unwrap_or(false);
                    Some(json!({
                        "key": key,
                        "name": name,
                        "updatedAt": updated_at,
                        "deleted": deleted,
                    }))
                })
                .collect()
        })
        .unwrap_or_default();

    let preset_works = flatten_preset_collections_to_works(
        merged
            .get("presetCollections")
            .or_else(|| merged.get("collections")),
    );
    let preset_collections = build_cmp_preset_collection_archive(&preset_works, now_ms);

    let mut env = json!({
        "schemaVersion": 4,
        "app": "Ptilo",
        "deviceId": "venire-rust",
        "exportedAt": now_ms,
        "contentFingerprint": "",
        "widgetBoards": widget_boards,
        "searchPresets": search_presets,
        "browseHistory": browse_history,
        "watchLater": watch_later,
        "mutedTags": muted_tags,
        "favoriteTags": favorite_tags,
        "mutedUsers": muted_users,
        "mutedWorks": muted_works,
    });
    let env_settings_json = settings_json
        .filter(|s| !s.trim().is_empty())
        .map(ToOwned::to_owned)
        .or_else(|| build_shaft_settings_json_from_merged(merged, now_ms));
    if let Some(s) = env_settings_json {
        env["settingsJson"] = Value::String(s);
    }
    if let Some(gesture_cfg) = merged
        .get("settings")
        .and_then(|s| s.get("gesture.engineConfigJson"))
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        env["gestureCommandsJson"] = Value::String(gesture_cfg.to_string());
    }
    let pinned_authors = normalize_pinned_authors_array(
        merged
            .get("settings")
            .and_then(|s| s.get("bookmark.pinnedAuthors")),
    );
    if !pinned_authors.is_empty() {
        env["pinnedAuthors"] = Value::Array(pinned_authors);
    }
    if let Some(comic_arch) = merged
        .get("readerArchive")
        .and_then(reader_archive_to_cmp_comic_archive)
    {
        env["comicReaderArchive"] = comic_arch;
    }
    if let Some(pc) = preset_collections {
        env["presetCollections"] = pc;
    }
    if let Some(col) = merged.get("collections").and_then(Value::as_object) {
        let has_pools = col
            .get("pools")
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty());
        let has_bookmarks = col
            .get("sourceBookmarks")
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty());
        if has_pools || has_bookmarks {
            env["collections"] = json!({
                "pools": col.get("pools").cloned().unwrap_or_else(|| json!([])),
                "sourceBookmarks": col.get("sourceBookmarks").cloned().unwrap_or_else(|| json!([])),
            });
        }
    }
    if let Some(qr) = merged
        .get("quickReviewStates")
        .filter(|v| v.as_object().is_some_and(|m| !m.is_empty()))
    {
        env["quickReviewStates"] = qr.clone();
    }
    if let Some(ts_map) = merged
        .get("settingsUpdatedAt")
        .filter(|v| v.as_object().is_some_and(|m| !m.is_empty()))
    {
        env["settingsUpdatedAt"] = ts_map.clone();
    }
    if let Some(wb_ts) = merged.get("widgetBoardsUpdatedAt").and_then(Value::as_i64)
        && wb_ts > 0
    {
        env["widgetBoardsUpdatedAt"] = json!(wb_ts);
    }
    for domain in [
        "workspaces",
        "feedProgress",
        "keeps",
        "bookmarkStates",
        "subscriptions",
        "readerArchive",
        "workspaceBubbles",
        "discoveryProfile",
        "providerVisibility",
        "feedLayouts",
        "presetInspector",
        "tagDictionaryUser",
        "emojiReactions",
    ] {
        if let Some(val) = merged.get(domain).filter(|v| !v.is_null()) {
            env[domain] = val.clone();
        }
    }

    if let Ok(raw_no_fp) = serde_json::to_string(&env) {
        let mut hasher = Sha256::new();
        hasher.update(raw_no_fp.as_bytes());
        let fp: String = hasher
            .finalize()
            .iter()
            .map(|b| format!("{b:02x}"))
            .collect();
        env["contentFingerprint"] = Value::String(fp);
    }
    env
}

fn build_shaft_settings_json_from_merged(merged: &Value, now_ms: i64) -> Option<String> {
    let mut kv = BTreeMap::new();
    if let Some(settings) = merged.get("settings").and_then(Value::as_object) {
        for (k, v) in settings {
            if k.starts_with("__") || is_sensitive_key(k) {
                continue;
            }
            let s = match v {
                Value::String(s) => s.clone(),
                Value::Bool(b) => b.to_string(),
                Value::Number(n) => n.to_string(),
                Value::Null => String::new(),
                other => other.to_string(),
            };
            kv.insert(k.clone(), s);
        }
    }
    let mut unknown = merged
        .get("settingsJson")
        .and_then(Value::as_str)
        .and_then(|raw| serde_json::from_str::<Value>(raw).ok())
        .and_then(|v| v.as_object().cloned())
        .unwrap_or_default();
    unknown.remove("ptiloAccount");
    if let Some(ext_obj) = unknown
        .get_mut("ptiloExtensions")
        .and_then(Value::as_object_mut)
    {
        for key in [
            "widgetBoards",
            "searchPresets",
            "searchHistory",
            "pinnedSearches",
            "searchHistoryByProvider",
            "pinnedSearchesByProvider",
            "lastLocalRankingPresetId",
            "presetCollectionConditions",
        ] {
            ext_obj.remove(key);
        }
    }
    let mut live_ext = Map::new();
    if let Some(presets) = merged.get("searchPresets").and_then(Value::as_array)
        && !presets.is_empty()
    {
        live_ext.insert(
            "searchPresets".into(),
            Value::Array(presets.iter().map(format_preset_for_cmp).collect()),
        );
    }
    if let Some(hist) = merged.get("searchHistory").and_then(Value::as_array) {
        let mut hist_by_prov: BTreeMap<String, Vec<String>> = BTreeMap::new();
        let mut pin_by_prov: BTreeMap<String, Vec<String>> = BTreeMap::new();
        for item in hist {
            let pid = item
                .get("providerId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv");
            let term = item
                .get("term")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if term.is_empty() {
                continue;
            }
            if item
                .get("isPinned")
                .and_then(Value::as_bool)
                .unwrap_or(false)
            {
                pin_by_prov
                    .entry(pid.to_string())
                    .or_default()
                    .push(term.to_string());
            } else {
                hist_by_prov
                    .entry(pid.to_string())
                    .or_default()
                    .push(term.to_string());
            }
        }
        if let Some(p) = hist_by_prov.get("pixiv") {
            live_ext.insert("searchHistory".into(), json!(p));
        }
        if !hist_by_prov.is_empty() {
            live_ext.insert("searchHistoryByProvider".into(), json!(hist_by_prov));
        }
        if let Some(p) = pin_by_prov.get("pixiv") {
            live_ext.insert("pinnedSearches".into(), json!(p));
        }
        if !pin_by_prov.is_empty() {
            live_ext.insert("pinnedSearchesByProvider".into(), json!(pin_by_prov));
        }
    }
    if let Some(last_id) = kv.get("search.lastLocalRankingPresetId")
        && !last_id.trim().is_empty()
    {
        live_ext.insert("lastLocalRankingPresetId".into(), json!(last_id));
    }
    if let Some(raw_cond) = kv
        .get("search.collectionConditions")
        .or_else(|| kv.get("ptiloExtensions.presetCollectionConditions"))
        && let Ok(parsed) = serde_json::from_str::<Value>(raw_cond)
        && let Some(canonical) =
            crate::settings_compat::canonicalize_collection_conditions_value(&parsed)
    {
        live_ext.insert("presetCollectionConditions".into(), canonical);
    }
    let _ = now_ms;
    let doc =
        build_shaft_settings_json_value(&kv, unknown, merged.get("widgetBoards"), live_ext, None);
    serde_json::to_string(&doc).ok()
}

fn build_cmp_preset_collection_archive(works: &[Value], now_ms: i64) -> Option<Value> {
    if works.is_empty() {
        return None;
    }
    let mut by_preset: BTreeMap<String, Vec<Value>> = BTreeMap::new();
    let mut dedup_works: BTreeMap<i64, Value> = BTreeMap::new();

    for item in works {
        let pid = item
            .get("presetId")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let wid = item
            .get("workId")
            .or_else(|| item.get("id"))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        if pid.is_empty() || wid <= 0 {
            continue;
        }
        let observed = item
            .get("observedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        by_preset
            .entry(pid.to_string())
            .or_default()
            .push(json!({ "s": "pixiv", "w": wid, "la": observed }));

        let is_r18 = item.get("isR18").and_then(Value::as_bool).unwrap_or(false);
        let is_ai = item.get("isAi").and_then(Value::as_bool).unwrap_or(false);
        let pub_str = item
            .get("publishedAt")
            .or_else(|| item.get("createDate"))
            .and_then(Value::as_str)
            .unwrap_or("");
        let pub_day = pub_str.get(..10).unwrap_or("");
        let compact = json!({
            "s": "pixiv",
            "w": wid,
            "t": item.get("title").and_then(Value::as_str).unwrap_or(""),
            "au": item.get("authorId").and_then(Value::as_i64).unwrap_or(0),
            "an": item.get("authorName").and_then(Value::as_str).unwrap_or(""),
            "th": item.get("previewUrl").and_then(Value::as_str).unwrap_or(""),
            "tg": item.get("tags").cloned().unwrap_or_else(|| json!([])),
            "r": if is_r18 { 1 } else { 0 },
            "ai": if is_ai { 2 } else { 0 },
            "pd": pub_day,
            "b": item.get("bookmarks").or_else(|| item.get("totalBookmarks")).and_then(Value::as_i64).unwrap_or(0),
            "v": item.get("views").or_else(|| item.get("totalViews")).and_then(Value::as_i64).unwrap_or(0),
            "wd": item.get("width").and_then(Value::as_i64).unwrap_or(900),
            "ht": item.get("height").and_then(Value::as_i64).unwrap_or(1200),
            "pc": item.get("pageCount").and_then(Value::as_i64).unwrap_or(1),
            "o": observed,
        });
        dedup_works.insert(wid, compact);
    }

    if by_preset.is_empty() {
        return None;
    }
    let versions: Vec<Value> = by_preset
        .into_iter()
        .map(|(pid, links)| {
            json!({
                "i": format!("rust_{pid}"),
                "p": pid,
                "f": format!("rust_{pid}"),
                "c": now_ms,
                "l": links,
            })
        })
        .collect();
    let works_vec: Vec<Value> = dedup_works.into_values().collect();
    Some(json!({ "v": versions, "w": works_vec }))
}

/// Captures live search presets, search history, pinned searches, and `lastLocalRankingPresetId`
/// from Rust SQLite tables in Shaft/CMP `ptiloExtensions` shape.
pub fn capture_live_search_extensions(conn: &Connection) -> Result<Map<String, Value>, PtiloError> {
    let mut out = Map::new();
    let presets = load_search_presets_full(conn)?;
    if !presets.is_empty() {
        out.insert(
            "searchPresets".into(),
            Value::Array(presets.iter().map(format_preset_for_cmp).collect()),
        );
    }
    if let Ok(Some(last_id)) = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = 'search.lastLocalRankingPresetId';",
            [],
            |r| r.get::<_, String>(0),
        )
        .optional()
        && !last_id.trim().is_empty()
    {
        out.insert("lastLocalRankingPresetId".into(), json!(last_id));
    }

    let terms_val = load_search_history_terms_value(conn)?;
    let mut history_by_provider: BTreeMap<String, Vec<String>> = BTreeMap::new();
    let mut pinned_by_provider: BTreeMap<String, Vec<String>> = BTreeMap::new();
    if let Some(arr) = terms_val.as_array() {
        for item in arr {
            let pid = item
                .get("providerId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv");
            let term = item
                .get("term")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if term.is_empty() {
                continue;
            }
            let pinned = item
                .get("isPinned")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            if pinned {
                pinned_by_provider
                    .entry(pid.to_string())
                    .or_default()
                    .push(term.to_string());
            } else {
                history_by_provider
                    .entry(pid.to_string())
                    .or_default()
                    .push(term.to_string());
            }
        }
    }
    if !history_by_provider.is_empty() {
        if let Some(pixiv) = history_by_provider.get("pixiv") {
            out.insert("searchHistory".into(), json!(pixiv));
        }
        out.insert("searchHistoryByProvider".into(), json!(history_by_provider));
    }
    if !pinned_by_provider.is_empty() {
        if let Some(pixiv_pin) = pinned_by_provider.get("pixiv") {
            out.insert("pinnedSearches".into(), json!(pixiv_pin));
        }
        out.insert("pinnedSearchesByProvider".into(), json!(pinned_by_provider));
    }
    let favs = load_favorite_tags(conn)?;
    if !favs.is_empty() {
        out.insert("favoriteTags".into(), json!(favs));
    }
    Ok(out)
}

#[derive(Debug, Clone, Default)]
pub struct CmpEnvelopeApplyStats {
    pub restored_settings: usize,
    pub stripped_sensitive: usize,
    pub restored_accounts: usize,
    pub imported_boards: usize,
    pub restored_search_presets: usize,
    pub restored_search_history: usize,
    pub restored_history: usize,
    pub restored_watch_later: usize,
    pub restored_mutes: usize,
    pub restored_collections: usize,
    pub restored_read_marks: usize,
}

/// Applies a normalized `PtiloSyncEnvelope` directly to SQLite (used by `ptilo-sync.json` ZIP import).
pub fn apply_cmp_envelope_domains(
    conn: &Connection,
    normalized: &Value,
    include_account: bool,
    now_ms: i64,
) -> Result<CmpEnvelopeApplyStats, PtiloError> {
    let mut stats = CmpEnvelopeApplyStats::default();

    if let Some(raw_settings) = normalized.get("settingsJson").and_then(Value::as_str)
        && !raw_settings.trim().is_empty()
    {
        let rep = crate::settings_compat::import_settings_shaft_json(
            conn,
            raw_settings,
            include_account,
            now_ms,
        )?;
        stats.restored_settings += rep.imported_count;
        stats.stripped_sensitive += rep.stripped_sensitive_count;
        stats.restored_accounts += rep.restored_accounts;
    }

    if let Some(boards) = normalized.get("widgetBoards") {
        let sanitized = sanitize_widget_boards_value(boards);
        let cnt = sanitized
            .get("widgetBoards")
            .and_then(Value::as_object)
            .map_or(0, Map::len);
        if cnt > 0 {
            let encoded = serde_json::to_string(&sanitized).map_err(serde_err)?;
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                params![encoded, now_ms],
            )
            .map_err(sql_err)?;
            stats.imported_boards = cnt;
        }
    }

    if let Some(v) = normalized.get("searchPresets")
        && let Some(arr) = v.as_array()
        && !arr.is_empty()
    {
        stats.restored_search_presets += restore_search_presets(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("searchHistory") {
        stats.restored_search_history += restore_search_history_terms(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("favoriteTags") {
        let _ = restore_favorite_tags(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("history") {
        stats.restored_history += restore_history(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("watchLater") {
        stats.restored_watch_later += restore_watch_later(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("mutes") {
        stats.restored_mutes += restore_mutes(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("presetCollections") {
        stats.restored_collections += restore_preset_collected_works_sync(conn, v, now_ms)?;
    }
    if let Some(qr) = normalized.get("quickReviewStates")
        && qr.is_object()
    {
        stats.restored_read_marks += import_quick_review_states_value(conn, qr, now_ms, true)?;
    }
    if let Some(settings_obj) = normalized.get("settings").and_then(Value::as_object) {
        for key in ["gesture.engineConfigJson", "bookmark.pinnedAuthors"] {
            if let Some(val) = settings_obj.get(key) {
                let val_str = val
                    .as_str()
                    .map(ToOwned::to_owned)
                    .unwrap_or_else(|| val.to_string());
                if !val_str.trim().is_empty() {
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                        params![key, val_str, now_ms],
                    )
                    .map_err(sql_err)?;
                    stats.restored_settings += 1;
                }
            }
        }
    }
    if let Some(v) = normalized.get("readerArchive") {
        let _ = crate::sync_backup_domains::restore_reader_archive(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("workspaces").filter(|v| !v.is_null()) {
        let _ = crate::sync_backup_domains::restore_workspaces(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("feedProgress") {
        let _ = crate::sync_backup_domains::restore_feed_progress(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("keeps") {
        let _ = crate::sync_backup_domains::restore_keeps(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("bookmarkStates") {
        let _ = crate::sync_backup_domains::restore_bookmark_states(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("subscriptions") {
        let _ = crate::sync_backup_domains::restore_subscriptions(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("workspaceBubbles") {
        let _ = crate::sync_backup_domains::restore_workspace_bubbles(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("discoveryProfile").filter(|v| !v.is_null()) {
        let _ = crate::sync_backup_domains::restore_discovery_profile(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("providerVisibility") {
        let _ = crate::sync_backup_domains::restore_provider_visibility(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("feedLayouts") {
        let _ = crate::sync_backup_domains::restore_feed_layouts(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("presetInspector") {
        let _ = crate::sync_backup_domains::restore_preset_inspector(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("emojiReactions") {
        let _ = crate::sync_backup_domains::restore_emoji_reactions(conn, v, now_ms)?;
    }

    Ok(stats)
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

#[cfg(test)]
mod tests {
    use super::*;
    use crate::local_store::LocalEngine;

    fn mem_engine() -> LocalEngine {
        LocalEngine::open(Path::new(":memory:")).expect("mem engine")
    }

    #[test]
    fn gzip_roundtrip_and_corrupt_rejection() {
        let payload = json!({ "schemaVersion": 4, "app": "Ptilo", "exportedAt": 12345 });
        let gz = encode_gzip_json(&payload).expect("encode gzip");
        assert!(is_gzip(&gz));
        assert_eq!(decode_maybe_gzip_json(&gz).expect("decode gzip"), payload);

        let plain = serde_json::to_vec(&payload).unwrap();
        assert!(!is_gzip(&plain));
        assert_eq!(
            decode_maybe_gzip_json(&plain).expect("decode plain"),
            payload
        );

        assert!(decode_maybe_gzip_json(b"").is_err());
        assert!(decode_maybe_gzip_json(b"\x1f\x8bcorrupt").is_err());
        assert!(decode_maybe_gzip_json(b"{corrupt").is_err());
    }

    #[test]
    fn build_cmp_envelope_and_normalize_back_preserve_enums_and_preset_works() {
        let merged = json!({
            "version": 2,
            "timestamp": 5000,
            "widgetBoards": { "widgetBoards": { "me": { "items": [{ "id": "me_library", "cols": 2, "rows": 2, "visible": true }] } } },
            "searchPresets": [{
                "id": "p1",
                "name": "Original 5000+",
                "query": "オリジナル 5000users入り",
                "sort": "popular_desc",
                "searchTarget": "partial_match_for_tags",
                "hideAi": true,
                "hideR18": false,
                "autoCheckEnabled": true,
                "unreadNewCount": 2,
                "lastKnownCount": 100
            }],
            "favoriteTags": ["風景"],
            "history": [{ "workId": 10, "workType": "illust", "title": "Sky", "authorId": 1, "authorName": "A", "coverUrl": "", "visitedAt": 4000 }],
            "watchLater": [],
            "mutes": { "tags": [{ "tagName": "R-18G", "createdAt": 100 }], "users": [], "works": [] },
            "presetCollections": {
                "presetWorks": [{
                    "presetId": "p1",
                    "workId": 777,
                    "title": "Neon",
                    "authorId": 9,
                    "authorName": "Kuro",
                    "previewUrl": "https://img/777.jpg",
                    "bookmarks": 6500,
                    "views": 22000,
                    "width": 1200,
                    "height": 1600,
                    "pageCount": 2,
                    "isAi": false,
                    "isR18": false,
                    "tags": ["オリジナル"],
                    "publishedAt": "2026-10-01T00:00:00Z",
                    "observedAt": 4999
                }]
            }
        });
        let env = build_cmp_sync_envelope_value(&merged, Some(r#"{"autoFuckChina":true}"#), 5000);
        assert_eq!(env["schemaVersion"], 4);
        assert_eq!(env["searchPresets"][0]["sort"], "POPULAR_DESC");
        assert_eq!(env["searchPresets"][0]["aiFilter"], "HIDE_AI");
        assert_eq!(env["searchPresets"][0]["r18Filter"], "ALL");
        assert_eq!(env["presetCollections"]["w"][0]["w"], 777);
        assert_eq!(env["presetCollections"]["v"][0]["p"], "p1");
        assert_eq!(env["widgetBoards"]["me"]["items"][0]["id"], "me_library");

        let norm = normalize_remote_snapshot(&env, 6000);
        assert_eq!(norm["timestamp"], 5000);
        assert_eq!(norm["settings"]["network.directConnect"], json!(true));
        let engine = mem_engine();
        engine.apply_merged_sync_snapshot(&norm).unwrap();
        let listed = engine
            .try_dispatch("local_ranking.list", &json!({ "presetId": "p1" }))
            .unwrap()
            .unwrap();
        assert_eq!(listed["data"]["totalCount"], 1);
        assert_eq!(listed["data"]["items"][0]["id"], 777);
        assert_eq!(listed["data"]["items"][0]["totalBookmarks"], 6500);
        assert_eq!(
            listed["data"]["items"][0]["previewUrl"],
            "https://img/777.jpg"
        );
    }

    #[test]
    fn explicit_room_import_works_and_reopen_does_not_resurrect() {
        let dir = std::env::temp_dir().join(format!("ptilo_room_inherit_{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();

        let room_path = dir.join("ptilo_room.db");
        {
            let rc = Connection::open(&room_path).unwrap();
            rc.execute_batch(
                "CREATE TABLE ptilo_preferences (prefKey TEXT PRIMARY KEY, prefValue TEXT NOT NULL, updatedAt INTEGER NOT NULL);
                 CREATE TABLE collected_works (source TEXT NOT NULL, workId INTEGER NOT NULL, payload TEXT NOT NULL, publishedDay TEXT, publishedAt INTEGER, bookmarks INTEGER, views INTEGER, observedAt INTEGER, unchanged INTEGER NOT NULL, PRIMARY KEY(source, workId));
                 CREATE TABLE preset_collection_versions (id TEXT PRIMARY KEY, accountId INTEGER NOT NULL, presetId TEXT NOT NULL, fingerprint TEXT NOT NULL, createdAt INTEGER NOT NULL, archivedAt INTEGER, seenAt INTEGER NOT NULL, waterTime INTEGER, waterId INTEGER);
                 CREATE TABLE preset_work_links (revisionId TEXT NOT NULL, source TEXT NOT NULL, workId INTEGER NOT NULL, linkedAt INTEGER NOT NULL, frozenPayload TEXT, frozenDay TEXT, frozenPublishedAt INTEGER, frozenBookmarks INTEGER, frozenViews INTEGER, frozenObservedAt INTEGER, PRIMARY KEY(revisionId, source, workId));",
            )
            .unwrap();
            let settings_v2 = json!({
                "ptiloExtensions": {
                    "searchHistory": ["白面鸮", "风景"],
                    "pinnedSearches": ["白面鸮"],
                    "searchHistoryByProvider": { "pixiv": ["白面鸮", "风景"], "danbooru": ["ptilopsis"] },
                    "lastLocalRankingPresetId": "p_room",
                    "searchPresets": [{
                        "id": "p_room",
                        "name": "Room Preset",
                        "query": "白面鸮",
                        "sort": "POPULAR_DESC",
                        "r18Filter": "ALL"
                    }]
                }
            });
            rc.execute(
                "INSERT INTO ptilo_preferences VALUES ('ptilo_settings_v2', ?1, 1000);",
                params![settings_v2.to_string()],
            )
            .unwrap();
            let work_payload = json!({
                "id": 99001,
                "title": "Inherited Work",
                "authorId": 42,
                "author": "RoomArtist",
                "thumb": "https://img/99001.jpg",
                "tags": ["白面鸮"],
                "restriction": 0,
                "aiType": 1,
                "publishedAt": 1700000000000_i64,
                "publishedDay": "2023-11-14",
                "bookmarks": 3210,
                "views": 12000,
                "width": 0,
                "height": 0,
                "pageCount": 1
            });
            rc.execute(
                "INSERT INTO collected_works VALUES ('pixiv', 99001, ?1, '2023-11-14', 1700000000000, 3210, 12000, 5000, 0);",
                params![work_payload.to_string()],
            )
            .unwrap();
            rc.execute(
                "INSERT INTO preset_collection_versions VALUES ('rev1', 1, 'p_room', 'fp', 100, NULL, 100, NULL, NULL);",
                [],
            )
            .unwrap();
            rc.execute(
                "INSERT INTO preset_work_links VALUES ('rev1', 'pixiv', 99001, 200, NULL, NULL, NULL, NULL, NULL, NULL);",
                [],
            )
            .unwrap();
        }

        let rust_path = dir.join("ptilo_rust.db");
        {
            let engine = LocalEngine::open(&rust_path).unwrap();
            // 启动不再自动继承旧 Room 库：打开后应为空，须走显式离线导入入口。
            let before = engine
                .try_dispatch("search.presets.list", &json!({}))
                .unwrap()
                .unwrap();
            assert!(before["data"]["items"].as_array().unwrap().is_empty());
            let report = engine
                .try_dispatch(
                    "storage.import_room_legacy",
                    &json!({ "roomDbPath": room_path.to_string_lossy() }),
                )
                .unwrap()
                .unwrap();
            assert_eq!(report["data"]["favoriteTags"], 0);
            let presets = engine
                .try_dispatch("search.presets.list", &json!({}))
                .unwrap()
                .unwrap();
            assert_eq!(presets["data"]["items"].as_array().unwrap().len(), 1);
            assert_eq!(presets["data"]["items"][0]["id"], "p_room");
            assert_eq!(presets["data"]["items"][0]["sort"], "popular_desc");
            assert_eq!(presets["data"]["lastLocalRankingPresetId"], "p_room");

            let hist = engine
                .try_dispatch("search.history.list", &json!({ "providerId": "pixiv" }))
                .unwrap()
                .unwrap();
            assert_eq!(hist["data"]["history"], json!(["白面鸮", "风景"]));
            assert_eq!(hist["data"]["pinned"], json!(["白面鸮"]));

            let ranking = engine
                .try_dispatch("local_ranking.list", &json!({ "presetId": "p_room" }))
                .unwrap()
                .unwrap();
            assert_eq!(ranking["data"]["totalCount"], 1);
            assert_eq!(ranking["data"]["items"][0]["id"], 99001);
            assert_eq!(ranking["data"]["items"][0]["width"], 900);
            assert_eq!(ranking["data"]["items"][0]["height"], 1200);

            // Delete preset & verify second open does NOT resurrect it
            engine
                .try_dispatch("search.presets.delete", &json!({ "id": "p_room" }))
                .unwrap();
        }
        {
            let engine2 = LocalEngine::open(&rust_path).unwrap();
            let presets2 = engine2
                .try_dispatch("search.presets.list", &json!({}))
                .unwrap()
                .unwrap();
            assert!(presets2["data"]["items"].as_array().unwrap().is_empty());
        }

        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn inherit_from_sibling_quick_review_merges_without_clobbering_and_is_idempotent() {
        let dir = std::env::temp_dir().join(format!("ptilo_qr_inherit_{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        let qr_dir = dir.join("quick-review-v1");
        std::fs::create_dir_all(&qr_dir).unwrap();

        let state_json = json!({
            "version": 1,
            "accounts": {
                "29371886": {
                    "works": [
                        { "workId": 1001, "status": "VIEWED", "seenPages": [0], "ignoreBookmarkRead": false },
                        { "workId": 1002, "status": "VIEWED", "seenPages": [0, 2], "ignoreBookmarkRead": true },
                        { "workId": 1003, "status": "SKIPPED", "seenPages": [] },
                        { "workId": 1004, "status": "READ", "seenPages": [] }
                    ],
                    "novels": [
                        { "workId": 8801, "status": "VIEWED", "seenPages": [0] }
                    ],
                    "preferences": {
                        "layout": "GRID",
                        "source": "FOLLOWING",
                        "batchSize": 6,
                        "filterRead": true,
                        "includePartialImages": true,
                        "media": "ILLUSTRATIONS",
                        "openDetailOnImageTap": true
                    },
                    "sync": { "marksCleared": { "tick": 555 } }
                }
            }
        });
        std::fs::write(qr_dir.join("state.json"), state_json.to_string()).unwrap();

        let rust_path = dir.join("ptilo_rust.db");
        {
            let engine = LocalEngine::open(&rust_path).unwrap();
            // Pre-seed a Venire mark with higher rank ('read') on 1001 and custom batchHistory before simulating legacy inheritance
            engine
                .try_dispatch(
                    "quick_review.save",
                    &json!({
                        "accountId": 29371886,
                        "state": {
                            "accountId": 29371886,
                            "batchSeq": 2,
                            "batchHistoryIndex": 0,
                            "batchHistory": [{ "id": "qr-batch-2", "workIds": ["90001"] }],
                            "statuses": { "1001": "read", "90001": "read" },
                            "preferences": {}
                        }
                    }),
                )
                .unwrap();
        }
        // Run import directly onto pre-existing DB (simulating first launch with updated binary on existing ptilo_rust.db)
        {
            let conn = Connection::open(&rust_path).unwrap();
            conn.execute(
                "DELETE FROM ptilo_settings_kv WHERE key = ?1;",
                params![QUICK_REVIEW_LEGACY_INHERIT_MARKER_KEY],
            )
            .unwrap();
            let rep = inherit_from_sibling_quick_review_once(&conn, &qr_dir, 9000)
                .unwrap()
                .unwrap();
            assert_eq!(rep.accounts, 1);
            assert_eq!(rep.illust_marks, 4);
            assert_eq!(rep.novel_marks, 1);
            // Sentinel blocks second run
            assert!(
                inherit_from_sibling_quick_review_once(&conn, &qr_dir, 9001)
                    .unwrap()
                    .is_none()
            );
        }
        {
            let engine = LocalEngine::open(&rust_path).unwrap();
            let loaded = engine
                .try_dispatch("quick_review.load", &json!({ "accountId": 29371886 }))
                .unwrap()
                .unwrap();
            let st = &loaded["data"]["state"];
            // 1001 keeps higher-rank 'read' rather than downgrading to legacy 'viewed'
            assert_eq!(st["statuses"]["1001"], "read");
            assert_eq!(st["statuses"]["1002"], "viewed");
            assert_eq!(st["statuses"]["1003"], "skipped");
            assert_eq!(st["statuses"]["1004"], "read");
            assert_eq!(st["statuses"]["90001"], "read");
            assert_eq!(st["seenPages"]["1001"], json!([0]));
            assert_eq!(st["seenPages"]["1002"], json!([0, 2]));
            assert_eq!(st["ignoreBookmarkRead"]["1002"], true);
            assert_eq!(st["novelStatuses"]["8801"], "viewed");
            assert_eq!(st["novelSeenPages"]["8801"], json!([0]));
            assert_eq!(st["resetWatermarkMs"], 555);
            assert_eq!(st["preferences"]["layout"], "grid");
            assert_eq!(st["batchHistory"][0]["id"], "qr-batch-2");
        }
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn merge_quick_review_state_maps_preserves_seen_pages_novels_and_tombstones() {
        let local = json!({
            "29371886": {
                "accountId": 29371886,
                "updatedAt": 1000,
                "statuses": { "101": "viewed", "102": "read", "103": "skipped" },
                "seenPages": { "101": [0], "104": [0, 1] },
                "novelStatuses": { "501": "viewed" },
                "novelSeenPages": { "501": [0] },
                "resetTombstones": { "105": 2000 }
            }
        });
        let remote = json!({
            "29371886": {
                "accountId": 29371886,
                "updatedAt": 1200,
                "statuses": { "101": "read", "105": "read", "106": "viewed" },
                "seenPages": { "101": [0, 1], "104": [2], "105": [0] },
                "novelStatuses": { "502": "read" },
                "resetWatermarkMs": 700
            }
        });
        let merged = merge_quick_review_state_maps(&local, &remote, 3000);
        let acct = &merged["29371886"];
        assert_eq!(acct["statuses"]["101"], "read");
        assert_eq!(acct["statuses"]["102"], "read");
        assert_eq!(acct["statuses"]["103"], "skipped");
        assert_eq!(acct["statuses"]["106"], "viewed");
        // Tombstone 2000 >= remote updatedAt 1200 & local 1000 -> cleared to unread
        assert_eq!(acct["statuses"]["105"], "unread");
        assert!(acct["seenPages"].get("105").is_none());
        assert_eq!(acct["seenPages"]["104"], json!([0, 1, 2]));
        assert_eq!(acct["novelStatuses"]["501"], "viewed");
        assert_eq!(acct["novelStatuses"]["502"], "read");
        assert_eq!(acct["resetWatermarkMs"], 700);
    }

    #[test]
    fn merge_quick_review_prefers_newer_remote_batch_history_and_max_seq() {
        let local = json!({
            "29371886": {
                "accountId": 29371886,
                "updatedAt": 1000,
                "batchSeq": 2,
                "batchHistoryIndex": 0,
                "batchHistory": [
                    { "id": "qr-batch-2", "workIds": ["101", "102"] }
                ],
                "statuses": { "101": "unread" }
            }
        });
        let remote = json!({
            "29371886": {
                "accountId": 29371886,
                "updatedAt": 2500,
                "batchSeq": 3,
                "batchHistoryIndex": 1,
                "batchHistory": [
                    { "id": "qr-batch-2", "workIds": ["101", "102"] },
                    { "id": "qr-batch-3", "workIds": ["201", "202"] }
                ],
                "statuses": { "101": "read", "102": "read" }
            }
        });
        let merged = merge_quick_review_state_maps(&local, &remote, 3000);
        let acct = &merged["29371886"];
        assert_eq!(acct["batchSeq"], 3);
        assert_eq!(acct["batchHistoryIndex"], 1);
        assert_eq!(acct["batchHistory"][1]["id"], "qr-batch-3");
        assert_eq!(acct["statuses"]["101"], "read");
        assert_eq!(acct["statuses"]["102"], "read");
    }

    #[test]
    fn cmp_envelope_interop_maps_gesture_pinned_authors_and_comic_reader_archive() {
        let cmp_raw = json!({
            "schemaVersion": 4,
            "app": "Ptilo",
            "exportedAt": 9000,
            "gestureCommandsJson": "{\"version\":2,\"bindings\":[]}",
            "pinnedAuthors": [
                { "userId": 100, "name": "Alpha", "account": "alpha", "avatarUrl": "", "pinnedAt": 500 },
                { "userId": 200, "name": "Beta", "account": "beta", "avatarUrl": "", "pinnedAt": 800 }
            ],
            "comicReaderArchive": {
                "p": [{
                    "i": 123456,
                    "p": { "p": 7, "t": 20, "u": 8500 },
                    "v": { "t": 8500 }
                }],
                "b": [{
                    "i": 123456,
                    "b": [{ "id": "bm_cmp_1", "i": 123456, "p": 4, "t": "Title", "u": "Author", "n": "nice page", "c": 8400 }],
                    "v": { "t": 8400 }
                }]
            }
        });

        let norm = normalize_remote_snapshot(&cmp_raw, 9100);
        assert_eq!(
            norm["settings"]["gesture.engineConfigJson"],
            "{\"version\":2,\"bindings\":[]}"
        );
        let pinned_parsed: Vec<Value> =
            serde_json::from_str(norm["settings"]["bookmark.pinnedAuthors"].as_str().unwrap())
                .unwrap();
        assert_eq!(pinned_parsed[0]["userId"], 200);
        assert_eq!(pinned_parsed[1]["userId"], 100);
        assert_eq!(
            norm["readerArchive"]["progress"][0]["workKey"],
            "illust:123456"
        );
        assert_eq!(norm["readerArchive"]["progress"][0]["position"], 7);
        assert_eq!(norm["readerArchive"]["progress"][0]["total"], 20);
        assert_eq!(
            norm["readerArchive"]["bookmarks"][0]["bookmarkId"],
            "bm_cmp_1"
        );
        assert_eq!(norm["readerArchive"]["bookmarks"][0]["position"], 4);

        let engine = mem_engine();
        engine.apply_merged_sync_snapshot(&norm).unwrap();
        let (_, _, snap_json) = engine.load_sync_state().unwrap();
        let snap: Value = serde_json::from_str(&snap_json).unwrap();
        let env = build_cmp_sync_envelope_value(&snap, None, 9500);
        assert_eq!(
            env["gestureCommandsJson"],
            "{\"version\":2,\"bindings\":[]}"
        );
        assert_eq!(env["pinnedAuthors"].as_array().unwrap().len(), 2);
        assert_eq!(env["pinnedAuthors"][0]["userId"], 200);
        assert_eq!(env["comicReaderArchive"]["p"][0]["i"], 123456);
        assert_eq!(env["comicReaderArchive"]["p"][0]["p"]["p"], 7);
        assert_eq!(env["comicReaderArchive"]["p"][0]["p"]["t"], 20);
        assert_eq!(env["comicReaderArchive"]["b"][0]["i"], 123456);
        assert_eq!(env["comicReaderArchive"]["b"][0]["b"][0]["id"], "bm_cmp_1");
    }

    #[test]
    fn cmp_envelope_roundtrip_preserves_history_tags_source_and_collection_filters() {
        let src = mem_engine();
        src.try_dispatch(
            "history.add",
            &json!({
                "workId": 884422,
                "workType": "illust",
                "title": "Blue Sky",
                "authorId": 77,
                "authorName": "ArtistB",
                "coverUrl": "https://img/884422.jpg",
                "pageCount": 3,
                "tags": ["blue_archive", "1girl"],
                "sourceId": "danbooru"
            }),
        )
        .unwrap();
        let filters_json = r#"{"library:bookmarks":{"sort":"bookmarks_desc","minBookmarks":1000}}"#;
        src.try_dispatch(
            "settings.set",
            &json!({ "key": "collection.unifiedFiltersJson", "value": filters_json }),
        )
        .unwrap();

        let (_, _, snap_json) = src.load_sync_state().unwrap();
        let snap: Value = serde_json::from_str(&snap_json).unwrap();
        let env = build_cmp_sync_envelope_value(&snap, None, 9900);
        assert_eq!(env["browseHistory"][0]["workId"], 884422);
        assert_eq!(env["browseHistory"][0]["sourceId"], "danbooru");
        assert_eq!(
            env["browseHistory"][0]["tags"],
            json!(["blue_archive", "1girl"])
        );

        let norm = normalize_remote_snapshot(&env, 9950);
        let dst = mem_engine();
        dst.apply_merged_sync_snapshot(&norm).unwrap();

        let listed = dst
            .try_dispatch("history.list", &json!({ "limit": 20 }))
            .unwrap()
            .unwrap();
        assert_eq!(listed["data"][0]["workId"], 884422);
        assert_eq!(listed["data"][0]["sourceId"], "danbooru");
        assert_eq!(listed["data"][0]["tags"], json!(["blue_archive", "1girl"]));

        let got_filter = dst
            .try_dispatch(
                "settings.get",
                &json!({ "key": "collection.unifiedFiltersJson" }),
            )
            .unwrap()
            .unwrap();
        let got_val: Value =
            serde_json::from_str(got_filter["data"]["value"].as_str().unwrap()).unwrap();
        let expected_val: Value = serde_json::from_str(filters_json).unwrap();
        assert_eq!(got_val, expected_val);
    }
}
