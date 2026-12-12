use std::collections::BTreeMap;
use std::fs;
use std::path::Path;
use std::time::{SystemTime, UNIX_EPOCH};

use ptilo_engine::local_store::LocalEngine;
use ptilo_engine::ptilo_compat_sync::{
    build_cmp_sync_envelope_value, decode_maybe_gzip_json, encode_gzip_json,
    flatten_preset_collections_to_works, import_from_room_db, normalize_remote_snapshot,
};
use ptilo_engine::search_presets_and_ranking::{
    load_search_presets_full, restore_preset_collected_works_sync,
    upsert_collected_works_for_preset,
};
use ptilo_engine::sync_backup_domains::{import_backup_zip_transactional, restore_search_presets};
use rusqlite::{Connection, OpenFlags, OptionalExtension, params};
use serde_json::{Map, Value, json};
use venire_cli_core::{CliError, CliResult};

pub fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub fn is_sqlite_file(path: &Path) -> bool {
    let Ok(bytes) = fs::read(path) else {
        return false;
    };
    bytes.len() >= 16 && &bytes[..16] == b"SQLite format 3\0"
}

pub fn is_zip_file(path: &Path) -> bool {
    let Ok(bytes) = fs::read(path) else {
        return false;
    };
    bytes.len() >= 4 && &bytes[..4] == b"PK\x03\x04"
}

fn table_exists(conn: &Connection, table: &str) -> bool {
    conn.query_row(
        "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?1 LIMIT 1;",
        params![table],
        |_| Ok(()),
    )
    .optional()
    .ok()
    .flatten()
    .is_some()
}

fn count_table(conn: &Connection, table: &str) -> i64 {
    if !table_exists(conn, table) {
        return 0;
    }
    conn.query_row(&format!("SELECT COUNT(*) FROM \"{table}\";"), [], |r| {
        r.get(0)
    })
    .unwrap_or(0)
}

/// 统计指定 SQLite 数据库中的核心表行数（同时兼容 `ptilo_rust.db` 与老版 `ptilo_room.db`）。
pub fn inspect_db_counts(db_path: &Path) -> CliResult<Value> {
    if !db_path.is_file() {
        return Ok(json!({
            "exists": false,
            "path": db_path.display().to_string(),
        }));
    }
    let conn = Connection::open_with_flags(
        db_path,
        OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
    )
    .map_err(|e| CliError::Internal(format!("打开数据库失败 ({}): {e}", db_path.display())))?;
    let size_bytes = fs::metadata(db_path).map(|m| m.len()).unwrap_or(0);
    let user_version: i64 = conn
        .query_row("PRAGMA user_version;", [], |r| r.get(0))
        .unwrap_or(0);

    Ok(json!({
        "exists": true,
        "path": db_path.display().to_string(),
        "sizeBytes": size_bytes,
        "userVersion": user_version,
        "tables": {
            "ptilo_search_presets": count_table(&conn, "ptilo_search_presets"),
            "ptilo_preset_collected_works": count_table(&conn, "ptilo_preset_collected_works"),
            "room_collected_works": count_table(&conn, "collected_works"),
            "room_preset_collection_versions": count_table(&conn, "preset_collection_versions"),
            "room_preset_work_links": count_table(&conn, "preset_work_links"),
            "local_collection_pools": count_table(&conn, "local_collection_pools"),
            "local_collected_artworks": count_table(&conn, "local_collected_artworks"),
            "local_pool_artwork_links": count_table(&conn, "local_pool_artwork_links"),
            "ptilo_accounts": count_table(&conn, "ptilo_accounts"),
            "ptilo_browse_history": count_table(&conn, "ptilo_browse_history"),
            "ptilo_watch_later": count_table(&conn, "ptilo_watch_later"),
        }
    }))
}

/// 读取 `ptilo_rust.db` 全量采集作品（不设 20000 条云同步截断上限），可选按 `preset_id` 过滤。
fn load_all_rust_preset_works_unbounded(
    conn: &Connection,
    preset_filter: Option<&str>,
) -> CliResult<Vec<Value>> {
    if !table_exists(conn, "ptilo_preset_collected_works") {
        return Ok(Vec::new());
    }
    let sql = if preset_filter.is_some() {
        "SELECT presetId, workId, title, authorId, authorName, previewUrl, pageCount, width, height, \
                bookmarks, views, workType, isAi, isR18, tagsJson, publishedAt, observedAt \
         FROM ptilo_preset_collected_works WHERE presetId = ?1 ORDER BY bookmarks DESC, observedAt DESC;"
    } else {
        "SELECT presetId, workId, title, authorId, authorName, previewUrl, pageCount, width, height, \
                bookmarks, views, workType, isAi, isR18, tagsJson, publishedAt, observedAt \
         FROM ptilo_preset_collected_works ORDER BY presetId ASC, bookmarks DESC, observedAt DESC;"
    };
    let mut stmt = conn
        .prepare(sql)
        .map_err(|e| CliError::Internal(e.to_string()))?;
    let map_row = |r: &rusqlite::Row<'_>| -> rusqlite::Result<Value> {
        let tags_raw: String = r.get(14)?;
        let tags: Vec<String> = serde_json::from_str(&tags_raw).unwrap_or_default();
        Ok(json!({
            "presetId": r.get::<_, String>(0)?,
            "workId": r.get::<_, i64>(1)?,
            "title": r.get::<_, String>(2)?,
            "authorId": r.get::<_, i64>(3)?,
            "authorName": r.get::<_, String>(4)?,
            "previewUrl": r.get::<_, String>(5)?,
            "pageCount": r.get::<_, i64>(6)?,
            "width": r.get::<_, i64>(7)?,
            "height": r.get::<_, i64>(8)?,
            "bookmarks": r.get::<_, i64>(9)?,
            "views": r.get::<_, i64>(10)?,
            "workType": r.get::<_, String>(11)?,
            "isAi": r.get::<_, i64>(12)? != 0,
            "isR18": r.get::<_, i64>(13)? != 0,
            "tags": tags,
            "publishedAt": r.get::<_, String>(15)?,
            "observedAt": r.get::<_, i64>(16)?,
        }))
    };
    let mut out = Vec::new();
    if let Some(pid) = preset_filter {
        let rows = stmt
            .query_map(params![pid], map_row)
            .map_err(|e| CliError::Internal(e.to_string()))?;
        for r in rows {
            out.push(r.map_err(|e| CliError::Internal(e.to_string()))?);
        }
    } else {
        let rows = stmt
            .query_map([], map_row)
            .map_err(|e| CliError::Internal(e.to_string()))?;
        for r in rows {
            out.push(r.map_err(|e| CliError::Internal(e.to_string()))?);
        }
    }
    Ok(out)
}

/// 读取 Booru 按需本地标签池（`local_collection_pools` + `local_collected_artworks` + tags + links）。
pub fn load_booru_pools_bundle(conn: &Connection) -> CliResult<Value> {
    let mut pools = Vec::new();
    if table_exists(conn, "local_collection_pools") {
        let mut stmt = conn
            .prepare(
                "SELECT poolId, name, sourceId, seedQuery, maxRating, maxPagesPerRun, maxArtworks, \
                        autoIntervalMinutes, enabled, status, createdAt, updatedAt \
                 FROM local_collection_pools ORDER BY updatedAt DESC;",
            )
            .map_err(|e| CliError::Internal(e.to_string()))?;
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "poolId": r.get::<_, String>(0)?,
                    "name": r.get::<_, String>(1)?,
                    "sourceId": r.get::<_, String>(2)?,
                    "seedQuery": r.get::<_, String>(3)?,
                    "maxRating": r.get::<_, String>(4)?,
                    "maxPagesPerRun": r.get::<_, i32>(5)?,
                    "maxArtworks": r.get::<_, i32>(6)?,
                    "autoIntervalMinutes": r.get::<_, i32>(7)?,
                    "enabled": r.get::<_, i64>(8)? != 0,
                    "status": r.get::<_, String>(9)?,
                    "createdAt": r.get::<_, i64>(10)?,
                    "updatedAt": r.get::<_, i64>(11)?,
                }))
            })
            .map_err(|e| CliError::Internal(e.to_string()))?;
        for r in rows {
            pools.push(r.map_err(|e| CliError::Internal(e.to_string()))?);
        }
    }

    let mut artworks = Vec::new();
    if table_exists(conn, "local_collected_artworks") {
        let mut stmt = conn
            .prepare(
                "SELECT sourceId, nativeId, title, authorName, rating, ratingSeverity, mediaType, \
                        score, favoriteCount, width, height, md5, sourceUrl, publishedAt, \
                        collectedAt, updatedAt, payloadJson \
                 FROM local_collected_artworks;",
            )
            .map_err(|e| CliError::Internal(e.to_string()))?;
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "sourceId": r.get::<_, String>(0)?,
                    "nativeId": r.get::<_, String>(1)?,
                    "title": r.get::<_, String>(2)?,
                    "authorName": r.get::<_, String>(3)?,
                    "rating": r.get::<_, String>(4)?,
                    "ratingSeverity": r.get::<_, i32>(5)?,
                    "mediaType": r.get::<_, String>(6)?,
                    "score": r.get::<_, i32>(7)?,
                    "favoriteCount": r.get::<_, i32>(8)?,
                    "width": r.get::<_, i32>(9)?,
                    "height": r.get::<_, i32>(10)?,
                    "md5": r.get::<_, String>(11)?,
                    "sourceUrl": r.get::<_, String>(12)?,
                    "publishedAt": r.get::<_, Option<i64>>(13)?,
                    "collectedAt": r.get::<_, i64>(14)?,
                    "updatedAt": r.get::<_, i64>(15)?,
                    "payloadJson": r.get::<_, String>(16)?,
                }))
            })
            .map_err(|e| CliError::Internal(e.to_string()))?;
        for r in rows {
            artworks.push(r.map_err(|e| CliError::Internal(e.to_string()))?);
        }
    }

    let mut tags = Vec::new();
    if table_exists(conn, "local_collected_artwork_tags") {
        let mut stmt = conn
            .prepare(
                "SELECT sourceId, nativeId, tagName, category FROM local_collected_artwork_tags;",
            )
            .map_err(|e| CliError::Internal(e.to_string()))?;
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "sourceId": r.get::<_, String>(0)?,
                    "nativeId": r.get::<_, String>(1)?,
                    "tagName": r.get::<_, String>(2)?,
                    "category": r.get::<_, String>(3)?,
                }))
            })
            .map_err(|e| CliError::Internal(e.to_string()))?;
        for r in rows {
            tags.push(r.map_err(|e| CliError::Internal(e.to_string()))?);
        }
    }

    let mut links = Vec::new();
    if table_exists(conn, "local_pool_artwork_links") {
        let mut stmt = conn
            .prepare("SELECT poolId, sourceId, nativeId, linkedAt FROM local_pool_artwork_links;")
            .map_err(|e| CliError::Internal(e.to_string()))?;
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "poolId": r.get::<_, String>(0)?,
                    "sourceId": r.get::<_, String>(1)?,
                    "nativeId": r.get::<_, String>(2)?,
                    "linkedAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(|e| CliError::Internal(e.to_string()))?;
        for r in rows {
            links.push(r.map_err(|e| CliError::Internal(e.to_string()))?);
        }
    }

    Ok(json!({
        "pools": pools,
        "artworks": artworks,
        "tags": tags,
        "links": links,
    }))
}

/// 将 Booru 按需本地标签池（含全部采集作品、标签与关联关系）幂等写入目标 SQLite。
pub fn restore_booru_pools_bundle(
    conn: &Connection,
    bundle: &Value,
    ts: i64,
) -> CliResult<(usize, usize)> {
    let Some(obj) = bundle.as_object() else {
        return Ok((0, 0));
    };
    let mut pool_count = 0usize;
    let mut artwork_count = 0usize;

    if let Some(pools) = obj.get("pools").and_then(Value::as_array) {
        for p in pools {
            let Some(po) = p.as_object() else { continue };
            let pid = po
                .get("poolId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if pid.is_empty() {
                continue;
            }
            conn.execute(
                "INSERT OR REPLACE INTO local_collection_pools \
                 (poolId, name, sourceId, seedQuery, maxRating, maxPagesPerRun, maxArtworks, \
                  autoIntervalMinutes, enabled, status, createdAt, updatedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12);",
                params![
                    pid,
                    po.get("name").and_then(Value::as_str).unwrap_or(pid),
                    po.get("sourceId")
                        .and_then(Value::as_str)
                        .unwrap_or("danbooru"),
                    po.get("seedQuery").and_then(Value::as_str).unwrap_or(""),
                    po.get("maxRating")
                        .and_then(Value::as_str)
                        .unwrap_or("sensitive"),
                    po.get("maxPagesPerRun")
                        .and_then(Value::as_i64)
                        .unwrap_or(20),
                    po.get("maxArtworks")
                        .and_then(Value::as_i64)
                        .unwrap_or(5000),
                    po.get("autoIntervalMinutes")
                        .and_then(Value::as_i64)
                        .unwrap_or(60),
                    i64::from(po.get("enabled").and_then(Value::as_bool).unwrap_or(true)),
                    po.get("status").and_then(Value::as_str).unwrap_or("IDLE"),
                    po.get("createdAt").and_then(Value::as_i64).unwrap_or(ts),
                    po.get("updatedAt").and_then(Value::as_i64).unwrap_or(ts),
                ],
            )
            .map_err(|e| CliError::Internal(e.to_string()))?;
            pool_count += 1;
        }
    }

    if let Some(artworks) = obj.get("artworks").and_then(Value::as_array) {
        for a in artworks {
            let Some(ao) = a.as_object() else { continue };
            let sid = ao
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let nid = ao
                .get("nativeId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if sid.is_empty() || nid.is_empty() {
                continue;
            }
            conn.execute(
                "INSERT OR REPLACE INTO local_collected_artworks \
                 (sourceId, nativeId, title, authorName, rating, ratingSeverity, mediaType, \
                  score, favoriteCount, width, height, md5, sourceUrl, publishedAt, \
                  collectedAt, updatedAt, payloadJson) \
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17);",
                params![
                    sid,
                    nid,
                    ao.get("title").and_then(Value::as_str).unwrap_or(""),
                    ao.get("authorName").and_then(Value::as_str).unwrap_or(""),
                    ao.get("rating")
                        .and_then(Value::as_str)
                        .unwrap_or("general"),
                    ao.get("ratingSeverity")
                        .and_then(Value::as_i64)
                        .unwrap_or(0),
                    ao.get("mediaType")
                        .and_then(Value::as_str)
                        .unwrap_or("image"),
                    ao.get("score").and_then(Value::as_i64).unwrap_or(0),
                    ao.get("favoriteCount").and_then(Value::as_i64).unwrap_or(0),
                    ao.get("width").and_then(Value::as_i64).unwrap_or(0),
                    ao.get("height").and_then(Value::as_i64).unwrap_or(0),
                    ao.get("md5").and_then(Value::as_str).unwrap_or(""),
                    ao.get("sourceUrl").and_then(Value::as_str).unwrap_or(""),
                    ao.get("publishedAt").and_then(Value::as_i64),
                    ao.get("collectedAt").and_then(Value::as_i64).unwrap_or(ts),
                    ao.get("updatedAt").and_then(Value::as_i64).unwrap_or(ts),
                    ao.get("payloadJson")
                        .and_then(Value::as_str)
                        .unwrap_or("{}"),
                ],
            )
            .map_err(|e| CliError::Internal(e.to_string()))?;
            artwork_count += 1;
        }
    }

    if let Some(tags) = obj.get("tags").and_then(Value::as_array) {
        for t in tags {
            let Some(to) = t.as_object() else { continue };
            let sid = to
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let nid = to
                .get("nativeId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let tag = to
                .get("tagName")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if sid.is_empty() || nid.is_empty() || tag.is_empty() {
                continue;
            }
            conn.execute(
                "INSERT OR REPLACE INTO local_collected_artwork_tags \
                 (sourceId, nativeId, tagName, category) VALUES (?1, ?2, ?3, ?4);",
                params![
                    sid,
                    nid,
                    tag,
                    to.get("category")
                        .and_then(Value::as_str)
                        .unwrap_or("general"),
                ],
            )
            .map_err(|e| CliError::Internal(e.to_string()))?;
        }
    }

    if let Some(links) = obj.get("links").and_then(Value::as_array) {
        for l in links {
            let Some(lo) = l.as_object() else { continue };
            let pid = lo
                .get("poolId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let sid = lo
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let nid = lo
                .get("nativeId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if pid.is_empty() || sid.is_empty() || nid.is_empty() {
                continue;
            }
            conn.execute(
                "INSERT OR IGNORE INTO local_pool_artwork_links \
                 (poolId, sourceId, nativeId, linkedAt) VALUES (?1, ?2, ?3, ?4);",
                params![
                    pid,
                    sid,
                    nid,
                    lo.get("linkedAt").and_then(Value::as_i64).unwrap_or(ts),
                ],
            )
            .map_err(|e| CliError::Internal(e.to_string()))?;
        }
    }

    Ok((pool_count, artwork_count))
}

/// 列出指定数据库（`ptilo_rust.db` 或老版 `ptilo_room.db`）中的本地采集预设及已采集数据条数。
pub fn list_presets_and_pools(db_path: &Path) -> CliResult<Value> {
    if !db_path.is_file() {
        return Ok(json!({
            "dbPath": db_path.display().to_string(),
            "exists": false,
            "searchPresets": [],
            "localPools": [],
        }));
    }

    // 如果是老版 Room DB（含 `preset_collection_versions` 但无 `ptilo_search_presets`），通过临时内存引擎只读投影列出
    let conn = Connection::open_with_flags(
        db_path,
        OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
    )
    .map_err(|e| CliError::Internal(format!("打开数据库失败: {e}")))?;

    let is_room_only = !table_exists(&conn, "ptilo_search_presets")
        && (table_exists(&conn, "preset_collection_versions")
            || table_exists(&conn, "ptilo_preferences"));

    if is_room_only {
        drop(conn);
        let mem = LocalEngine::open(Path::new(":memory:"))
            .map_err(|e| CliError::Internal(e.to_string()))?;
        let ts = now_ms();
        let room_conn = Connection::open_with_flags(
            db_path,
            OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
        )
        .map_err(|e| CliError::Internal(e.to_string()))?;
        let booru = load_booru_pools_bundle(&room_conn)?;
        drop(room_conn);
        let report = import_room_into_local_engine(&mem, db_path, &booru, ts)?;
        let presets = mem
            .try_dispatch("search.presets.list", &json!({}))
            .map_err(|e| CliError::Internal(e.to_string()))?
            .unwrap_or_else(|| json!({ "data": { "items": [] } }));
        let pools = mem
            .try_dispatch("pool.list", &json!({}))
            .map_err(|e| CliError::Internal(e.to_string()))?
            .unwrap_or_else(|| json!({ "data": [] }));
        return Ok(json!({
            "dbPath": db_path.display().to_string(),
            "dbKind": "legacy_room",
            "exists": true,
            "searchPresets": presets["data"]["items"],
            "localPools": pools["data"],
            "roomSummary": report,
        }));
    }

    let presets = load_search_presets_full(&conn).map_err(|e| CliError::Internal(e.to_string()))?;
    let booru = load_booru_pools_bundle(&conn)?;
    let pool_link_counts = count_links_per_pool(&booru);
    let local_pools: Vec<Value> = booru["pools"]
        .as_array()
        .cloned()
        .unwrap_or_default()
        .into_iter()
        .map(|mut p| {
            let pid = p
                .get("poolId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let cnt = pool_link_counts.get(&pid).copied().unwrap_or(0);
            if let Some(obj) = p.as_object_mut() {
                obj.insert("artworkCount".into(), json!(cnt));
            }
            p
        })
        .collect();

    Ok(json!({
        "dbPath": db_path.display().to_string(),
        "dbKind": "ptilo_rust",
        "exists": true,
        "searchPresets": presets,
        "localPools": local_pools,
    }))
}

fn count_links_per_pool(booru: &Value) -> BTreeMap<String, usize> {
    let mut map = BTreeMap::new();
    if let Some(links) = booru.get("links").and_then(Value::as_array) {
        for l in links {
            if let Some(pid) = l.get("poolId").and_then(Value::as_str) {
                *map.entry(pid.to_string()).or_insert(0) += 1;
            }
        }
    }
    map
}

fn import_room_into_local_engine(
    engine: &LocalEngine,
    room_db_path: &Path,
    booru_bundle: &Value,
    ts: i64,
) -> CliResult<Value> {
    let room_report = engine
        .try_dispatch(
            "storage.import_room_legacy",
            &json!({ "roomDbPath": room_db_path.display().to_string() }),
        )
        .map_err(|e| CliError::Internal(e.to_string()))?
        .unwrap_or_else(|| json!({ "data": {} }));
    let _ = (booru_bundle, ts);
    Ok(room_report["data"].clone())
}

/// 导出本地采集预设 + 全部已采集作品（同时覆盖 Pixiv 本地热门采集与 Booru 本地标签池）。
/// 支持直接从当前 `ptilo_rust.db` 或老版 `ptilo_room.db` 导出为 `.json` 或 `.json.gz`。
pub fn export_presets_bundle(
    source_db: &Path,
    output_path: &Path,
    preset_filter: Option<&str>,
    gzip: bool,
) -> CliResult<Value> {
    if !source_db.is_file() {
        return Err(CliError::NotFound(format!(
            "源数据库不存在: {}",
            source_db.display()
        )));
    }
    let ts = now_ms();
    let src_conn = Connection::open_with_flags(
        source_db,
        OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
    )
    .map_err(|e| CliError::Internal(format!("打开源数据库失败: {e}")))?;

    let is_room_db = !table_exists(&src_conn, "ptilo_search_presets")
        && (table_exists(&src_conn, "preset_collection_versions")
            || table_exists(&src_conn, "ptilo_preferences"));

    let (presets, preset_works, booru_bundle) = if is_room_db {
        let booru = load_booru_pools_bundle(&src_conn)?;
        drop(src_conn);
        // 在内存 SQLite 中借助 `import_from_room_db` 完整读取老版 Room 预设与采集数据
        let tmp_db = std::env::temp_dir().join(format!(
            "venire_cli_room_export_{}_{}.db",
            std::process::id(),
            ts
        ));
        let _ = fs::remove_file(&tmp_db);
        let engine = LocalEngine::open(&tmp_db).map_err(|e| CliError::Internal(e.to_string()))?;
        let _ = engine
            .try_dispatch(
                "storage.import_room_legacy",
                &json!({ "roomDbPath": source_db.display().to_string() }),
            )
            .map_err(|e| CliError::Internal(e.to_string()))?;
        drop(engine);
        let mem_conn = Connection::open_with_flags(
            &tmp_db,
            OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
        )
        .map_err(|e| CliError::Internal(e.to_string()))?;
        let mut p =
            load_search_presets_full(&mem_conn).map_err(|e| CliError::Internal(e.to_string()))?;
        if let Some(pid) = preset_filter {
            p.retain(|item| item.get("id").and_then(Value::as_str) == Some(pid));
        }
        let w = load_all_rust_preset_works_unbounded(&mem_conn, preset_filter)?;
        drop(mem_conn);
        let _ = fs::remove_file(&tmp_db);
        let _ = fs::remove_file(format!("{}-wal", tmp_db.display()));
        let _ = fs::remove_file(format!("{}-shm", tmp_db.display()));
        (p, w, booru)
    } else {
        let mut p =
            load_search_presets_full(&src_conn).map_err(|e| CliError::Internal(e.to_string()))?;
        if let Some(pid) = preset_filter {
            p.retain(|item| item.get("id").and_then(Value::as_str) == Some(pid));
        }
        let w = load_all_rust_preset_works_unbounded(&src_conn, preset_filter)?;
        let booru = load_booru_pools_bundle(&src_conn)?;
        (p, w, booru)
    };

    // 同时构造 CMP v4 兼容结构（含 `presetCollections.{v,w}`）与 Venire 完整结构（含 `presetWorks` + `localPools`）
    let merged_for_cmp = json!({
        "version": 2,
        "timestamp": ts,
        "searchPresets": presets,
        "presetCollections": {
            "presetWorks": preset_works,
        },
    });
    let mut envelope = build_cmp_sync_envelope_value(&merged_for_cmp, None, ts);
    if let Some(obj) = envelope.as_object_mut() {
        obj.insert("venireCliBundleVersion".into(), json!(1));
        obj.insert(
            "exportedPresetWorks".into(),
            Value::Array(preset_works.clone()),
        );
        obj.insert("localPools".into(), booru_bundle.clone());
    }

    if let Some(parent) = output_path.parent()
        && !parent.as_os_str().is_empty()
    {
        fs::create_dir_all(parent)?;
    }

    let use_gzip = gzip
        || output_path
            .extension()
            .and_then(|e| e.to_str())
            .is_some_and(|e| e.eq_ignore_ascii_case("gz"));

    let bytes = if use_gzip {
        encode_gzip_json(&envelope).map_err(|e| CliError::Internal(e.to_string()))?
    } else {
        serde_json::to_vec_pretty(&envelope)?
    };
    fs::write(output_path, &bytes)?;

    let pools_count = booru_bundle["pools"].as_array().map_or(0, Vec::len);
    let pool_artworks_count = booru_bundle["artworks"].as_array().map_or(0, Vec::len);

    Ok(json!({
        "sourceDb": source_db.display().to_string(),
        "sourceKind": if is_room_db { "legacy_room" } else { "ptilo_rust" },
        "outputPath": output_path.display().to_string(),
        "gzip": use_gzip,
        "sizeBytes": bytes.len(),
        "exportedPresets": presets.len(),
        "exportedCollectedWorks": preset_works.len(),
        "exportedLocalPools": pools_count,
        "exportedLocalPoolArtworks": pool_artworks_count,
    }))
}

/// 将任意受支持的来源导入到目标 `ptilo_rust.db`：
/// 1. 老版 Ptilo `ptilo_room.db`（直接 SQLite 只读提取预设 + 采集作品 + Booru 标签池作品）
/// 2. 便携 `.json` / `.json.gz`（Venire CLI 导出包、CMP `ptilo-sync.json` 或 `PresetCollectionSyncArchive`）
/// 3. 备份 `.zip`（Venire 备份 ZIP 或原版 Ptilo CMP 备份 ZIP）
pub fn import_presets_and_data(
    target_db: &Path,
    input_path: &Path,
    preset_filter: Option<&str>,
    include_account: bool,
) -> CliResult<Value> {
    if !input_path.is_file() {
        return Err(CliError::NotFound(format!(
            "导入文件不存在: {}",
            input_path.display()
        )));
    }

    // 先通过 LocalEngine::open 确保目标库完成全量建表与 Freya PRAGMA 初始化
    let _engine = LocalEngine::open(target_db).map_err(|e| CliError::Internal(e.to_string()))?;
    drop(_engine);

    let conn = Connection::open(target_db)
        .map_err(|e| CliError::Internal(format!("打开目标数据库失败: {e}")))?;
    let ts = now_ms();

    // 情况 1：老版 Room SQLite 数据库直导
    if is_sqlite_file(input_path) {
        let room_conn = Connection::open_with_flags(
            input_path,
            OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
        )
        .map_err(|e| CliError::Internal(format!("打开源 SQLite 失败: {e}")))?;
        let booru = load_booru_pools_bundle(&room_conn)?;
        drop(room_conn);

        let room_report = if let Some(pid) = preset_filter {
            // 若指定了单个 preset_id，先导入到临时库再过滤写回，避免污染无关预设
            import_filtered_room_preset(&conn, input_path, pid, ts)?
        } else {
            import_from_room_db(&conn, input_path, ts)
                .map_err(|e| CliError::Internal(e.to_string()))?
                .to_json()
        };
        let (pools_imported, pool_artworks_imported) =
            restore_booru_pools_bundle(&conn, &booru, ts)?;

        return Ok(json!({
            "inputKind": "legacy_room_sqlite",
            "inputPath": input_path.display().to_string(),
            "targetDb": target_db.display().to_string(),
            "roomImport": room_report,
            "importedLocalPools": pools_imported,
            "importedLocalPoolArtworks": pool_artworks_imported,
        }));
    }

    // 情况 2：ZIP 备份直导
    if is_zip_file(input_path) {
        let summary = import_backup_zip_transactional(&conn, input_path, include_account, ts)
            .map_err(|e| CliError::Internal(e.to_string()))?;
        return Ok(json!({
            "inputKind": "backup_zip",
            "inputPath": input_path.display().to_string(),
            "targetDb": target_db.display().to_string(),
            "summary": summary,
        }));
    }

    // 情况 3：JSON / GZIP JSON（Venire CLI 包、CMP PtiloSyncEnvelope、或裸 PresetCollectionSyncArchive）
    let raw_bytes = fs::read(input_path)?;
    let raw_val = decode_maybe_gzip_json(&raw_bytes)
        .map_err(|e| CliError::InvalidArgument(format!("解析导入文件失败: {e}")))?;

    let normalized = normalize_remote_snapshot(&raw_val, ts);

    conn.execute_batch("SAVEPOINT venire_cli_preset_import;")
        .map_err(|e| CliError::Internal(e.to_string()))?;

    let apply_res = (|| -> CliResult<Value> {
        let mut imported_presets = 0usize;
        let mut imported_works = 0usize;

        // 1. 恢复搜索/采集预设
        let mut presets_arr = normalized
            .get("searchPresets")
            .and_then(Value::as_array)
            .cloned()
            .unwrap_or_default();
        if let Some(pid) = preset_filter {
            presets_arr.retain(|p| p.get("id").and_then(Value::as_str) == Some(pid));
        }
        if !presets_arr.is_empty() {
            imported_presets += restore_search_presets(&conn, &Value::Array(presets_arr), ts)
                .map_err(|e| CliError::Internal(e.to_string()))?;
        }

        // 2. 恢复已采集作品（优先 Venire 无损 `exportedPresetWorks`，其次 `presetCollections`，其次裸 `{v,w}`）
        let mut works_list = raw_val
            .get("exportedPresetWorks")
            .and_then(Value::as_array)
            .cloned()
            .unwrap_or_default();
        if works_list.is_empty() {
            works_list = flatten_preset_collections_to_works(
                normalized
                    .get("presetCollections")
                    .or_else(|| raw_val.get("presetCollections"))
                    .or_else(|| {
                        if raw_val.get("v").is_some() || raw_val.get("presetWorks").is_some() {
                            Some(&raw_val)
                        } else {
                            None
                        }
                    }),
            );
        }
        if let Some(pid) = preset_filter {
            works_list.retain(|w| w.get("presetId").and_then(Value::as_str) == Some(pid));
        }
        if !works_list.is_empty() {
            let mut grouped: BTreeMap<String, Vec<Value>> = BTreeMap::new();
            for item in works_list {
                if let Some(pid) = item
                    .get("presetId")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                {
                    grouped.entry(pid.to_string()).or_default().push(item);
                }
            }
            for (pid, batch) in grouped {
                imported_works += upsert_collected_works_for_preset(&conn, &pid, &batch, ts)
                    .map_err(|e| CliError::Internal(e.to_string()))?;
            }
        } else if let Some(pc) = normalized.get("presetCollections")
            && preset_filter.is_none()
        {
            imported_works += restore_preset_collected_works_sync(&conn, pc, ts)
                .map_err(|e| CliError::Internal(e.to_string()))?;
        }

        // 3. 恢复 Booru 按需标签池与已采集作品
        let (imported_pools, imported_pool_artworks) = if let Some(lp) = raw_val.get("localPools") {
            restore_booru_pools_bundle(&conn, lp, ts)?
        } else {
            (0, 0)
        };

        Ok(json!({
            "inputKind": "json_or_gzip_bundle",
            "inputPath": input_path.display().to_string(),
            "targetDb": target_db.display().to_string(),
            "importedPresets": imported_presets,
            "importedCollectedWorks": imported_works,
            "importedLocalPools": imported_pools,
            "importedLocalPoolArtworks": imported_pool_artworks,
        }))
    })();

    match apply_res {
        Ok(res) => {
            conn.execute_batch("RELEASE SAVEPOINT venire_cli_preset_import;")
                .map_err(|e| CliError::Internal(e.to_string()))?;
            Ok(res)
        }
        Err(e) => {
            let _ = conn.execute_batch(
                "ROLLBACK TO SAVEPOINT venire_cli_preset_import; RELEASE SAVEPOINT venire_cli_preset_import;",
            );
            Err(e)
        }
    }
}

fn import_filtered_room_preset(
    target_conn: &Connection,
    room_db: &Path,
    preset_id: &str,
    ts: i64,
) -> CliResult<Value> {
    let tmp = std::env::temp_dir().join(format!(
        "venire_cli_room_filter_{}_{}.db",
        std::process::id(),
        ts
    ));
    let _ = fs::remove_file(&tmp);
    let _eng = LocalEngine::open(&tmp).map_err(|e| CliError::Internal(e.to_string()))?;
    drop(_eng);
    let tmp_conn = Connection::open(&tmp).map_err(|e| CliError::Internal(e.to_string()))?;
    let _ = import_from_room_db(&tmp_conn, room_db, ts)
        .map_err(|e| CliError::Internal(e.to_string()))?;
    let mut presets =
        load_search_presets_full(&tmp_conn).map_err(|e| CliError::Internal(e.to_string()))?;
    presets.retain(|p| p.get("id").and_then(Value::as_str) == Some(preset_id));
    let works = load_all_rust_preset_works_unbounded(&tmp_conn, Some(preset_id))?;
    drop(tmp_conn);
    let _ = fs::remove_file(&tmp);
    let _ = fs::remove_file(format!("{}-wal", tmp.display()));
    let _ = fs::remove_file(format!("{}-shm", tmp.display()));

    let mut restored_presets = 0usize;
    if !presets.is_empty() {
        restored_presets = restore_search_presets(target_conn, &Value::Array(presets), ts)
            .map_err(|e| CliError::Internal(e.to_string()))?;
    }
    let restored_works = if !works.is_empty() {
        upsert_collected_works_for_preset(target_conn, preset_id, &works, ts)
            .map_err(|e| CliError::Internal(e.to_string()))?
    } else {
        0
    };
    let mut m = Map::new();
    m.insert("presetId".into(), json!(preset_id));
    m.insert("presets".into(), json!(restored_presets));
    m.insert("collectedWorks".into(), json!(restored_works));
    Ok(Value::Object(m))
}
