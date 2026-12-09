mod history;
pub(crate) use history::{apply_sync_history, prune_synced_history};
pub use history::{load_history_value, restore_history};

use std::io::{Read, Write};
use std::path::Path;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Map, Value, json};
use zip::write::SimpleFileOptions;
use zip::{ZipArchive, ZipWriter};

use crate::local_extended::{count_widget_boards, save_account_full};
use crate::settings_compat::{
    export_settings_shaft_json, import_settings_shaft_json, sanitize_widget_boards_value,
};

#[derive(Debug, Clone, Copy)]
pub struct SyncIncludeFlags {
    pub settings: bool,
    pub search_presets: bool,
    pub history: bool,
    pub watch_later: bool,
    pub mutes: bool,
    pub collections: bool,
    pub widget_layouts: bool,
    pub downloads_in_zip: bool,
    pub account: bool,
}

impl SyncIncludeFlags {
    pub fn from_config_and_params(cfg: &Value, params: &Value) -> Self {
        let pick = |param_key: &str, cfg_key: &str, default: bool| -> bool {
            params
                .get(param_key)
                .and_then(Value::as_bool)
                .or_else(|| cfg.get(cfg_key).and_then(Value::as_bool))
                .unwrap_or(default)
        };
        Self {
            settings: pick("syncIncludeSettings", "syncIncludeSettings", true),
            search_presets: pick("syncIncludeSearchPresets", "syncIncludeSearchPresets", true),
            history: pick("syncIncludeHistory", "syncIncludeHistory", true),
            watch_later: pick("syncIncludeWatchLater", "syncIncludeWatchLater", true),
            mutes: pick("syncIncludeMutes", "syncIncludeMutes", true),
            collections: pick("syncIncludeCollections", "syncIncludeCollections", true),
            widget_layouts: pick("includeWidgetLayouts", "includeWidgetLayouts", true),
            downloads_in_zip: pick("includeDownloadsInZip", "includeDownloadsInZip", false),
            account: pick("includeAccount", "includeAccount", false),
        }
    }
}

pub fn load_search_history_terms_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT providerId, term, isPinned, updatedAt FROM ptilo_search_history_by_provider ORDER BY updatedAt DESC LIMIT 500;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "providerId": r.get::<_, String>(0)?,
                "term": r.get::<_, String>(1)?,
                "isPinned": r.get::<_, i64>(2)? != 0,
                "updatedAt": r.get::<_, i64>(3)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn load_search_presets_value(conn: &Connection) -> Result<Value, PtiloError> {
    let presets = crate::search_presets_and_ranking::load_search_presets_full(conn)?;
    Ok(Value::Array(presets))
}

pub fn load_favorite_tags_value(conn: &Connection) -> Result<Value, PtiloError> {
    let tags = crate::search_presets_and_ranking::load_favorite_tags(conn)?;
    Ok(json!(tags))
}

fn active_watch_later_account_id(conn: &Connection) -> i64 {
    conn.query_row(
        "SELECT userId FROM ptilo_accounts WHERE isActive = 1 ORDER BY updatedAt DESC LIMIT 1;",
        [],
        |r| r.get::<_, i64>(0),
    )
    .unwrap_or(0)
}

pub fn load_watch_later_value(conn: &Connection) -> Result<Value, PtiloError> {
    let active_aid = active_watch_later_account_id(conn);
    let mut by_key: std::collections::BTreeMap<(i64, String), Value> = std::collections::BTreeMap::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT workId, workType, title, authorName, coverUrl, addedAt \
         FROM ptilo_account_watch_later WHERE accountId = ?1 ORDER BY addedAt DESC LIMIT 500;",
    ) {
        let rows = stmt
            .query_map(params![active_aid], |r| {
                Ok((
                    r.get::<_, i64>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, String>(2)?,
                    r.get::<_, String>(3)?,
                    r.get::<_, String>(4)?,
                    r.get::<_, i64>(5)?,
                ))
            })
            .map_err(sql_err)?;
        for r in rows {
            let (work_id, work_type, title, author_name, cover_url, added_at) = r.map_err(sql_err)?;
            by_key.insert(
                (work_id, work_type.clone()),
                json!({
                    "workId": work_id,
                    "workType": work_type,
                    "title": title,
                    "authorName": author_name,
                    "coverUrl": cover_url,
                    "addedAt": added_at,
                }),
            );
        }
    }
    if active_aid == 0
        && let Ok(mut stmt) = conn.prepare(
            "SELECT workId, workType, title, authorName, coverUrl, addedAt \
             FROM ptilo_watch_later ORDER BY addedAt DESC LIMIT 500;",
        )
    {
        let rows = stmt
            .query_map([], |r| {
                Ok((
                    r.get::<_, i64>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, String>(2)?,
                    r.get::<_, String>(3)?,
                    r.get::<_, String>(4)?,
                    r.get::<_, i64>(5)?,
                ))
            })
            .map_err(sql_err)?;
        for r in rows {
            let (work_id, work_type, title, author_name, cover_url, added_at) = r.map_err(sql_err)?;
            let key = (work_id, work_type.clone());
            let existing_ts = by_key
                .get(&key)
                .and_then(|v| v.get("addedAt"))
                .and_then(Value::as_i64)
                .unwrap_or(i64::MIN);
            if added_at > existing_ts {
                by_key.insert(
                    key,
                    json!({
                        "workId": work_id,
                        "workType": work_type,
                        "title": title,
                        "authorName": author_name,
                        "coverUrl": cover_url,
                        "addedAt": added_at,
                    }),
                );
            }
        }
    }
    let mut items: Vec<Value> = by_key.into_values().collect();
    items.sort_by(|a, b| {
        b.get("addedAt")
            .and_then(Value::as_i64)
            .unwrap_or(0)
            .cmp(&a.get("addedAt").and_then(Value::as_i64).unwrap_or(0))
            .then_with(|| {
                b.get("workId")
                    .and_then(Value::as_i64)
                    .unwrap_or(0)
                    .cmp(&a.get("workId").and_then(Value::as_i64).unwrap_or(0))
            })
    });
    items.truncate(500);
    Ok(Value::Array(items))
}

pub fn load_mutes_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut tags = Vec::new();
    if let Ok(mut stmt) = conn.prepare("SELECT tagName, createdAt FROM ptilo_muted_tags ORDER BY createdAt DESC;") {
        let rows = stmt
            .query_map([], |r| Ok(json!({ "tagName": r.get::<_, String>(0)?, "createdAt": r.get::<_, i64>(1)? })))
            .map_err(sql_err)?;
        for r in rows {
            tags.push(r.map_err(sql_err)?);
        }
    }
    let mut users = Vec::new();
    if let Ok(mut stmt) = conn.prepare("SELECT userId, userName, createdAt FROM ptilo_muted_users ORDER BY createdAt DESC;") {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "userId": r.get::<_, i64>(0)?,
                    "userName": r.get::<_, String>(1)?,
                    "createdAt": r.get::<_, i64>(2)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            users.push(r.map_err(sql_err)?);
        }
    }
    let mut works = Vec::new();
    if let Ok(mut stmt) = conn.prepare("SELECT workId, workType, title, createdAt FROM ptilo_muted_works ORDER BY createdAt DESC;") {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "workId": r.get::<_, i64>(0)?,
                    "workType": r.get::<_, String>(1)?,
                    "title": r.get::<_, String>(2)?,
                    "createdAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            works.push(r.map_err(sql_err)?);
        }
    }
    Ok(json!({
        "tags": tags,
        "users": users,
        "works": works,
    }))
}

pub fn load_collections_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut pools = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT poolId, name, sourceId, seedQuery, maxRating, maxPagesPerRun, maxArtworks, status, createdAt, updatedAt \
         FROM local_collection_pools ORDER BY updatedAt DESC LIMIT 200;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "poolId": r.get::<_, String>(0)?,
                    "name": r.get::<_, String>(1)?,
                    "sourceId": r.get::<_, String>(2)?,
                    "seedQuery": r.get::<_, String>(3)?,
                    "maxRating": r.get::<_, String>(4)?,
                    "maxPagesPerRun": r.get::<_, i64>(5)?,
                    "maxArtworks": r.get::<_, i64>(6)?,
                    "status": r.get::<_, String>(7)?,
                    "createdAt": r.get::<_, i64>(8)?,
                    "updatedAt": r.get::<_, i64>(9)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            pools.push(r.map_err(sql_err)?);
        }
    }
    let mut bookmarks = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT canonicalKey, sourceId, nativeId, title, authorName, previewUrl, savedAt \
         FROM ptilo_local_source_bookmarks ORDER BY savedAt DESC LIMIT 500;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "canonicalKey": r.get::<_, String>(0)?,
                    "sourceId": r.get::<_, String>(1)?,
                    "nativeId": r.get::<_, String>(2)?,
                    "title": r.get::<_, String>(3)?,
                    "authorName": r.get::<_, String>(4)?,
                    "previewUrl": r.get::<_, String>(5)?,
                    "savedAt": r.get::<_, i64>(6)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            bookmarks.push(r.map_err(sql_err)?);
        }
    }
    let preset_works = crate::search_presets_and_ranking::load_all_preset_collected_works_sync(conn)?;
    Ok(json!({
        "pools": pools,
        "sourceBookmarks": bookmarks,
        "presetWorks": preset_works,
    }))
}

pub fn load_accounts_full_backup_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT userId, userName, userAccount, avatarUrl, accessToken, refreshToken, isActive, isPremium, updatedAt \
             FROM ptilo_accounts ORDER BY isActive DESC, updatedAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "userId": r.get::<_, i64>(0)?,
                "userName": r.get::<_, String>(1)?,
                "userAccount": r.get::<_, String>(2)?,
                "avatarUrl": r.get::<_, String>(3)?,
                "accessToken": r.get::<_, String>(4)?,
                "refreshToken": r.get::<_, String>(5)?,
                "isActive": r.get::<_, i64>(6)? != 0,
                "isPremium": r.get::<_, i64>(7)? != 0,
                "updatedAt": r.get::<_, i64>(8)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn load_downloads_backup_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT taskId, workId, title, authorName, workType, state, destFilePath FROM ptilo_download_tasks ORDER BY createdAt DESC LIMIT 500;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "taskId": r.get::<_, String>(0)?,
                "workId": r.get::<_, i64>(1)?,
                "title": r.get::<_, String>(2)?,
                "authorName": r.get::<_, String>(3)?,
                "workType": r.get::<_, String>(4)?,
                "state": r.get::<_, String>(5)?,
                "destFilePath": r.get::<_, String>(6)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn restore_search_history_terms(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let Some(obj) = item.as_object() else { continue };
        let pid = obj.get("providerId").and_then(Value::as_str).unwrap_or("pixiv");
        let term = obj.get("term").and_then(Value::as_str).unwrap_or("").trim();
        if term.is_empty() {
            continue;
        }
        let pinned = i64::from(obj.get("isPinned").and_then(Value::as_bool).unwrap_or(false));
        let updated = obj.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_search_history_by_provider (providerId, term, isPinned, updatedAt) \
             VALUES (?1, ?2, ?3, ?4);",
            params![pid, term, pinned, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub fn restore_search_presets(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Err(PtiloError::InvalidArgument {
            message: "search_presets.json must be a JSON array".into(),
        });
    };
    let mut count = 0usize;
    for (idx, item) in arr.iter().enumerate() {
        let Some(obj) = item.as_object() else { continue };
        if obj.get("query").and_then(Value::as_str).is_some_and(|s| !s.trim().is_empty()) {
            let mut with_order = obj.clone();
            with_order
                .entry("sortOrder".to_string())
                .or_insert_with(|| json!(idx as i64));
            if crate::search_presets_and_ranking::upsert_search_preset(
                conn,
                &Value::Object(with_order),
                now_ms,
            )
            .is_ok()
            {
                count += 1;
            }
            continue;
        }
        let pid = obj.get("providerId").and_then(Value::as_str).unwrap_or("pixiv");
        let term = obj.get("term").and_then(Value::as_str).unwrap_or("").trim();
        if term.is_empty() {
            continue;
        }
        let pinned = i64::from(obj.get("isPinned").and_then(Value::as_bool).unwrap_or(false));
        let updated = obj.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_search_history_by_provider (providerId, term, isPinned, updatedAt) \
             VALUES (?1, ?2, ?3, ?4);",
            params![pid, term, pinned, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub fn restore_watch_later(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Err(PtiloError::InvalidArgument {
            message: "watch_later.json must be a JSON array".into(),
        });
    };
    let active_aid = active_watch_later_account_id(conn);
    let mut count = 0usize;
    for item in arr {
        let Some(obj) = item.as_object() else { continue };
        let Some(work_id) = obj.get("workId").and_then(Value::as_i64) else { continue };
        let work_type = obj.get("workType").and_then(Value::as_str).unwrap_or("illust");
        let title = obj.get("title").and_then(Value::as_str).unwrap_or("");
        let author_name = obj.get("authorName").and_then(Value::as_str).unwrap_or("");
        let cover_url = obj.get("coverUrl").and_then(Value::as_str).unwrap_or("");
        let added_at = obj.get("addedAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_account_watch_later \
             (accountId, workId, workType, title, authorName, coverUrl, addedAt) \
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7);",
            params![active_aid, work_id, work_type, title, author_name, cover_url, added_at],
        );
        if active_aid == 0 {
            let _ = conn.execute(
                "INSERT OR REPLACE INTO ptilo_watch_later \
                 (workId, workType, title, authorName, coverUrl, addedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6);",
                params![work_id, work_type, title, author_name, cover_url, added_at],
            );
        }
        count += 1;
    }
    Ok(count)
}

pub fn restore_mutes(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Err(PtiloError::InvalidArgument {
            message: "mutes.json must be a JSON object".into(),
        });
    };
    let mut count = 0usize;
    if let Some(tags) = obj.get("tags").and_then(Value::as_array) {
        for t in tags {
            let name = t
                .as_str()
                .or_else(|| t.get("tagName").and_then(Value::as_str))
                .unwrap_or("")
                .trim();
            if name.is_empty() {
                continue;
            }
            let ts = t.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
            let _ = conn.execute(
                "INSERT OR REPLACE INTO ptilo_muted_tags (tagName, createdAt) VALUES (?1, ?2);",
                params![name, ts],
            );
            count += 1;
        }
    }
    if let Some(users) = obj.get("users").and_then(Value::as_array) {
        for u in users {
            let Some(uid) = u.get("userId").and_then(Value::as_i64) else { continue };
            let uname = u.get("userName").and_then(Value::as_str).unwrap_or("");
            let ts = u.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_muted_users (userId, userName, createdAt) VALUES (?1, ?2, ?3);",
                params![uid, uname, ts],
            )
            .map_err(sql_err)?;
            count += 1;
        }
    }
    if let Some(works) = obj.get("works").and_then(Value::as_array) {
        for w in works {
            let Some(wid) = w.get("workId").and_then(Value::as_i64) else { continue };
            let wtype = w.get("workType").and_then(Value::as_str).unwrap_or("illust");
            let title = w.get("title").and_then(Value::as_str).unwrap_or("");
            let ts = w.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_muted_works (workId, workType, title, createdAt) VALUES (?1, ?2, ?3, ?4);",
                params![wid, wtype, title, ts],
            )
            .map_err(sql_err)?;
            count += 1;
        }
    }
    Ok(count)
}

pub fn restore_collections(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Err(PtiloError::InvalidArgument {
            message: "collections.json must be a JSON object".into(),
        });
    };
    let mut count = 0usize;
    if let Some(pools) = obj.get("pools").and_then(Value::as_array) {
        for p in pools {
            let Some(po) = p.as_object() else { continue };
            let pid = po.get("poolId").and_then(Value::as_str).unwrap_or("").trim();
            if pid.is_empty() {
                continue;
            }
            let name = po.get("name").and_then(Value::as_str).unwrap_or(pid);
            let sid = po.get("sourceId").and_then(Value::as_str).unwrap_or("danbooru");
            let seed = po.get("seedQuery").and_then(Value::as_str).unwrap_or("");
            let rating = po.get("maxRating").and_then(Value::as_str).unwrap_or("sensitive");
            let pages = po.get("maxPagesPerRun").and_then(Value::as_i64).unwrap_or(20);
            let max_art = po.get("maxArtworks").and_then(Value::as_i64).unwrap_or(5000);
            let status = po.get("status").and_then(Value::as_str).unwrap_or("IDLE");
            let created = po.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
            let updated = po.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
            let _ = conn.execute(
                "INSERT OR REPLACE INTO local_collection_pools \
                 (poolId, name, sourceId, seedQuery, maxRating, maxPagesPerRun, maxArtworks, autoIntervalMinutes, enabled, status, createdAt, updatedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, 60, 1, ?8, ?9, ?10);",
                params![pid, name, sid, seed, rating, pages, max_art, status, created, updated],
            );
            count += 1;
        }
    }
    if let Some(bookmarks) = obj.get("sourceBookmarks").and_then(Value::as_array) {
        for b in bookmarks {
            let Some(bo) = b.as_object() else { continue };
            let key = bo.get("canonicalKey").and_then(Value::as_str).unwrap_or("").trim();
            if key.is_empty() {
                continue;
            }
            let sid = bo.get("sourceId").and_then(Value::as_str).unwrap_or("external");
            let nid = bo.get("nativeId").and_then(Value::as_str).unwrap_or(key);
            let title = bo.get("title").and_then(Value::as_str).unwrap_or("");
            let author = bo.get("authorName").and_then(Value::as_str).unwrap_or("");
            let preview = bo.get("previewUrl").and_then(Value::as_str).unwrap_or("");
            let saved = bo.get("savedAt").and_then(Value::as_i64).unwrap_or(now_ms);
            let _ = conn.execute(
                "INSERT OR REPLACE INTO ptilo_local_source_bookmarks \
                 (canonicalKey, sourceId, nativeId, title, authorName, previewUrl, savedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7);",
                params![key, sid, nid, title, author, preview, saved],
            );
            count += 1;
        }
    }
    count += crate::search_presets_and_ranking::restore_preset_collected_works_sync(conn, val, now_ms)?;
    Ok(count)
}

pub(crate) fn prune_synced_search_presets(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter_map(|item| item.get("id").and_then(Value::as_str).map(str::trim))
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
        .collect();
    let existing = crate::search_presets_and_ranking::load_search_presets_full(conn)?;
    for item in existing {
        let Some(id) = item.get("id").and_then(Value::as_str) else {
            continue;
        };
        if !keep.contains(id) {
            conn.execute("DELETE FROM ptilo_search_presets WHERE id = ?1;", params![id])
                .map_err(sql_err)?;
            let _ = conn.execute(
                "DELETE FROM ptilo_preset_collected_works WHERE presetId = ?1;",
                params![id],
            );
        }
    }
    Ok(())
}

pub(crate) fn prune_synced_search_history_terms(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<(String, String, bool)> = arr
        .iter()
        .filter_map(|item| {
            let term = item.get("term").and_then(Value::as_str)?.trim();
            if term.is_empty() {
                return None;
            }
            let pid = item
                .get("providerId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv")
                .to_string();
            let pinned = item.get("isPinned").and_then(Value::as_bool).unwrap_or(false);
            Some((pid, term.to_string(), pinned))
        })
        .collect();
    let existing = load_search_history_terms_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        let pid = item.get("providerId").and_then(Value::as_str).unwrap_or("pixiv");
        let term = item.get("term").and_then(Value::as_str).unwrap_or("");
        let pinned = item.get("isPinned").and_then(Value::as_bool).unwrap_or(false);
        if !keep.contains(&(pid.to_string(), term.to_string(), pinned)) {
            conn.execute(
                "DELETE FROM ptilo_search_history_by_provider WHERE providerId = ?1 AND term = ?2 AND isPinned = ?3;",
                params![pid, term, i64::from(pinned)],
            )
            .map_err(sql_err)?;
        }
    }
    Ok(())
}

pub(crate) fn prune_synced_favorite_tags(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let list = val
        .as_array()
        .or_else(|| val.get("tags").and_then(Value::as_array));
    let Some(arr) = list else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter(|item| item.get("deleted").and_then(Value::as_bool) != Some(true))
        .filter_map(|item| {
            item.as_str()
                .or_else(|| item.get("tag").and_then(Value::as_str))
                .or_else(|| item.get("name").and_then(Value::as_str))
                .map(str::trim)
        })
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
        .collect();
    let existing = crate::search_presets_and_ranking::load_favorite_tags(conn)?;
    for tag in existing {
        if !keep.contains(&tag) {
            conn.execute("DELETE FROM ptilo_favorite_tags WHERE tag = ?1;", params![tag])
                .map_err(sql_err)?;
        }
    }
    Ok(())
}

pub(crate) fn prune_synced_watch_later(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let active_aid = active_watch_later_account_id(conn);
    let keep: std::collections::HashSet<(i64, String)> = arr
        .iter()
        .filter_map(|item| {
            let wid = item.get("workId").and_then(Value::as_i64)?;
            let wt = item
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust")
                .to_string();
            Some((wid, wt))
        })
        .collect();
    let existing = load_watch_later_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        let Some(wid) = item.get("workId").and_then(Value::as_i64) else {
            continue;
        };
        let wt = item.get("workType").and_then(Value::as_str).unwrap_or("illust");
        if !keep.contains(&(wid, wt.to_string())) {
            let _ = conn.execute(
                "DELETE FROM ptilo_account_watch_later WHERE accountId = ?1 AND workId = ?2 AND workType = ?3;",
                params![active_aid, wid, wt],
            );
            if active_aid == 0 {
                let _ = conn.execute(
                    "DELETE FROM ptilo_watch_later WHERE workId = ?1 AND workType = ?2;",
                    params![wid, wt],
                );
            }
        }
    }
    Ok(())
}

pub(crate) fn prune_synced_mutes(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let existing = load_mutes_value(conn)?;
    if let Some(tags) = obj.get("tags").and_then(Value::as_array) {
        let keep: std::collections::HashSet<String> = tags
            .iter()
            .filter_map(|t| {
                t.as_str()
                    .or_else(|| t.get("tagName").and_then(Value::as_str))
                    .map(str::trim)
            })
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .collect();
        for item in existing.get("tags").and_then(Value::as_array).into_iter().flatten() {
            if let Some(name) = item.get("tagName").and_then(Value::as_str)
                && !keep.contains(name)
            {
                conn.execute("DELETE FROM ptilo_muted_tags WHERE tagName = ?1;", params![name])
                    .map_err(sql_err)?;
            }
        }
    }
    if let Some(users) = obj.get("users").and_then(Value::as_array) {
        let keep: std::collections::HashSet<i64> = users
            .iter()
            .filter_map(|u| u.get("userId").and_then(Value::as_i64))
            .collect();
        for item in existing.get("users").and_then(Value::as_array).into_iter().flatten() {
            if let Some(uid) = item.get("userId").and_then(Value::as_i64)
                && !keep.contains(&uid)
            {
                conn.execute("DELETE FROM ptilo_muted_users WHERE userId = ?1;", params![uid])
                    .map_err(sql_err)?;
            }
        }
    }
    if let Some(works) = obj.get("works").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String)> = works
            .iter()
            .filter_map(|w| {
                let wid = w.get("workId").and_then(Value::as_i64)?;
                let wt = w
                    .get("workType")
                    .and_then(Value::as_str)
                    .unwrap_or("illust")
                    .to_string();
                Some((wid, wt))
            })
            .collect();
        for item in existing.get("works").and_then(Value::as_array).into_iter().flatten() {
            let Some(wid) = item.get("workId").and_then(Value::as_i64) else {
                continue;
            };
            let wt = item.get("workType").and_then(Value::as_str).unwrap_or("illust");
            if !keep.contains(&(wid, wt.to_string())) {
                conn.execute(
                    "DELETE FROM ptilo_muted_works WHERE workId = ?1 AND workType = ?2;",
                    params![wid, wt],
                )
                .map_err(sql_err)?;
            }
        }
    }
    Ok(())
}

pub(crate) fn prune_synced_collections(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let existing = load_collections_value(conn)?;
    if let Some(pools) = obj.get("pools").and_then(Value::as_array) {
        let keep: std::collections::HashSet<String> = pools
            .iter()
            .filter_map(|p| p.get("poolId").and_then(Value::as_str).map(str::trim))
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .collect();
        for item in existing.get("pools").and_then(Value::as_array).into_iter().flatten() {
            if let Some(pid) = item.get("poolId").and_then(Value::as_str)
                && !keep.contains(pid)
            {
                conn.execute("DELETE FROM local_collection_pools WHERE poolId = ?1;", params![pid])
                    .map_err(sql_err)?;
            }
        }
    }
    if let Some(bookmarks) = obj.get("sourceBookmarks").and_then(Value::as_array) {
        let keep: std::collections::HashSet<String> = bookmarks
            .iter()
            .filter_map(|b| b.get("canonicalKey").and_then(Value::as_str).map(str::trim))
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned)
            .collect();
        for item in existing.get("sourceBookmarks").and_then(Value::as_array).into_iter().flatten() {
            if let Some(key) = item.get("canonicalKey").and_then(Value::as_str)
                && !keep.contains(key)
            {
                conn.execute(
                    "DELETE FROM ptilo_local_source_bookmarks WHERE canonicalKey = ?1;",
                    params![key],
                )
                .map_err(sql_err)?;
            }
        }
    }
    Ok(())
}

pub fn load_workspaces_value(conn: &Connection) -> Result<Value, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__workspaces__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let Some(s) = raw else {
        return Ok(Value::Null);
    };
    match serde_json::from_str::<Value>(&s) {
        Ok(v) if v.is_object() => Ok(v),
        _ => Ok(Value::Null),
    }
}

pub fn restore_workspaces(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    if obj.get("workspaces").and_then(Value::as_array).is_none_or(Vec::is_empty) {
        return Ok(0);
    }
    let encoded = serde_json::to_string(val).map_err(serde_err)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__workspaces__', ?1, ?2);",
        params![encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(1)
}

pub fn load_feed_progress_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut checkpoints = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, streamKey, payloadJson, updatedAt FROM ptilo_feed_progress \
         WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT 200;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "streamKey": r.get::<_, String>(1)?,
                    "payloadJson": r.get::<_, String>(2)?,
                    "updatedAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            checkpoints.push(r.map_err(sql_err)?);
        }
    }
    let mut tombstones = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, streamKey, deletedAt FROM ptilo_feed_progress \
         WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC LIMIT 200;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "streamKey": r.get::<_, String>(1)?,
                    "deletedAt": r.get::<_, i64>(2)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            tombstones.push(r.map_err(sql_err)?);
        }
    }
    Ok(json!({ "checkpoints": checkpoints, "tombstones": tombstones }))
}

pub fn restore_feed_progress(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    let mut tombstone_map: std::collections::HashMap<(i64, String), i64> = std::collections::HashMap::new();
    if let Some(tbs) = obj.get("tombstones").and_then(Value::as_array) {
        for tb in tbs {
            let aid = tb.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let key = tb.get("streamKey").and_then(Value::as_str).unwrap_or("").trim();
            let del_at = tb.get("deletedAt").and_then(Value::as_i64).unwrap_or(now_ms);
            if key.is_empty() {
                continue;
            }
            tombstone_map.insert((aid, key.to_string()), del_at);
            let _ = conn.execute(
                "INSERT INTO ptilo_feed_progress (accountId, streamKey, payloadJson, deletedAt, updatedAt) \
                 VALUES (?1, ?2, '', ?3, ?3) \
                 ON CONFLICT(accountId, streamKey) DO UPDATE SET \
                   payloadJson = CASE WHEN excluded.deletedAt >= ptilo_feed_progress.updatedAt THEN '' ELSE ptilo_feed_progress.payloadJson END, \
                   deletedAt = CASE WHEN excluded.deletedAt >= ptilo_feed_progress.updatedAt THEN excluded.deletedAt ELSE ptilo_feed_progress.deletedAt END, \
                   updatedAt = MAX(ptilo_feed_progress.updatedAt, excluded.deletedAt);",
                params![aid, key, del_at],
            );
        }
    }
    if let Some(cps) = obj.get("checkpoints").and_then(Value::as_array) {
        for cp in cps {
            let aid = cp.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let key = cp.get("streamKey").and_then(Value::as_str).unwrap_or("").trim();
            let payload = cp.get("payloadJson").and_then(Value::as_str).unwrap_or("");
            let updated = cp.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
            if key.is_empty() || payload.is_empty() {
                continue;
            }
            if let Some(&del_at) = tombstone_map.get(&(aid, key.to_string()))
                && del_at >= updated
            {
                continue;
            }
            let _ = conn.execute(
                "INSERT OR REPLACE INTO ptilo_feed_progress (accountId, streamKey, payloadJson, deletedAt, updatedAt) \
                 VALUES (?1, ?2, ?3, NULL, ?4);",
                params![aid, key, payload, updated],
            );
            count += 1;
        }
    }
    Ok(count)
}

pub(crate) fn prune_synced_feed_progress(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let mut keep = std::collections::HashSet::new();
    for cp in obj.get("checkpoints").and_then(Value::as_array).into_iter().flatten() {
        let aid = cp.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        if let Some(k) = cp.get("streamKey").and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()) {
            keep.insert((aid, k.to_string()));
        }
    }
    for tb in obj.get("tombstones").and_then(Value::as_array).into_iter().flatten() {
        let aid = tb.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        if let Some(k) = tb.get("streamKey").and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()) {
            keep.insert((aid, k.to_string()));
        }
    }
    let existing = load_feed_progress_value(conn)?;
    for item in existing.get("checkpoints").and_then(Value::as_array).into_iter().flatten() {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        if let Some(k) = item.get("streamKey").and_then(Value::as_str)
            && !keep.contains(&(aid, k.to_string()))
        {
            let _ = conn.execute(
                "DELETE FROM ptilo_feed_progress WHERE accountId = ?1 AND streamKey = ?2;",
                params![aid, k],
            );
        }
    }
    Ok(())
}

pub fn load_keeps_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut account_keeps = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, sourceId, nativeId, createdAt FROM ptilo_account_keeps ORDER BY createdAt DESC LIMIT 1000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "sourceId": r.get::<_, String>(1)?,
                    "nativeId": r.get::<_, String>(2)?,
                    "createdAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            account_keeps.push(r.map_err(sql_err)?);
        }
    }
    let mut multi_source_keeps = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT canonicalKey, sourceId, nativeId, createdAt FROM ptilo_multi_source_keeps ORDER BY createdAt DESC LIMIT 1000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "canonicalKey": r.get::<_, String>(0)?,
                    "sourceId": r.get::<_, String>(1)?,
                    "nativeId": r.get::<_, String>(2)?,
                    "createdAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            multi_source_keeps.push(r.map_err(sql_err)?);
        }
    }
    Ok(json!({ "accountKeeps": account_keeps, "multiSourceKeeps": multi_source_keeps }))
}

pub fn restore_keeps(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in obj.get("accountKeeps").and_then(Value::as_array).into_iter().flatten() {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let sid = item.get("sourceId").and_then(Value::as_str).unwrap_or("pixiv");
        let nid = item.get("nativeId").and_then(Value::as_str).unwrap_or("").trim();
        let ts = item.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
        if nid.is_empty() {
            continue;
        }
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_account_keeps (accountId, sourceId, nativeId, createdAt) VALUES (?1, ?2, ?3, ?4);",
            params![aid, sid, nid, ts],
        );
        count += 1;
    }
    for item in obj.get("multiSourceKeeps").and_then(Value::as_array).into_iter().flatten() {
        let key = item.get("canonicalKey").and_then(Value::as_str).unwrap_or("").trim();
        let sid = item.get("sourceId").and_then(Value::as_str).unwrap_or("pixiv");
        let nid = item.get("nativeId").and_then(Value::as_str).unwrap_or(key);
        let ts = item.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
        if key.is_empty() {
            continue;
        }
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_multi_source_keeps (canonicalKey, sourceId, nativeId, createdAt) VALUES (?1, ?2, ?3, ?4);",
            params![key, sid, nid, ts],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_keeps(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let existing = load_keeps_value(conn)?;
    if let Some(arr) = obj.get("accountKeeps").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String, String)> = arr
            .iter()
            .filter_map(|x| {
                let aid = x.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = x.get("sourceId").and_then(Value::as_str)?.to_string();
                let nid = x.get("nativeId").and_then(Value::as_str)?.to_string();
                Some((aid, sid, nid))
            })
            .collect();
        for item in existing.get("accountKeeps").and_then(Value::as_array).into_iter().flatten() {
            let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let sid = item.get("sourceId").and_then(Value::as_str).unwrap_or("");
            let nid = item.get("nativeId").and_then(Value::as_str).unwrap_or("");
            if !keep.contains(&(aid, sid.to_string(), nid.to_string())) {
                let _ = conn.execute(
                    "DELETE FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                    params![aid, sid, nid],
                );
            }
        }
    }
    if let Some(arr) = obj.get("multiSourceKeeps").and_then(Value::as_array) {
        let keep: std::collections::HashSet<String> = arr
            .iter()
            .filter_map(|x| x.get("canonicalKey").and_then(Value::as_str).map(ToOwned::to_owned))
            .collect();
        for item in existing.get("multiSourceKeeps").and_then(Value::as_array).into_iter().flatten() {
            if let Some(k) = item.get("canonicalKey").and_then(Value::as_str)
                && !keep.contains(k)
            {
                let _ = conn.execute(
                    "DELETE FROM ptilo_multi_source_keeps WHERE canonicalKey = ?1;",
                    params![k],
                );
            }
        }
    }
    Ok(())
}

pub fn load_subscriptions_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT id, name, kind, query, sourceIdsJson, cadenceMode, effectiveIntervalMinutes, \
         paused, lastCheckedAt, lastNewCount, unreadNewCount, totalDiscoveredCount, totalKeptCount, \
         seenKeysJson, consecutiveFailures, lastError, createdAt FROM ptilo_subscriptions ORDER BY createdAt DESC LIMIT 200;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "id": r.get::<_, String>(0)?,
                "name": r.get::<_, String>(1)?,
                "kind": r.get::<_, String>(2)?,
                "query": r.get::<_, String>(3)?,
                "sourceIdsJson": r.get::<_, String>(4)?,
                "cadenceMode": r.get::<_, String>(5)?,
                "effectiveIntervalMinutes": r.get::<_, i64>(6)?,
                "paused": r.get::<_, i64>(7)? != 0,
                "lastCheckedAt": r.get::<_, i64>(8)?,
                "lastNewCount": r.get::<_, i64>(9)?,
                "unreadNewCount": r.get::<_, i64>(10)?,
                "totalDiscoveredCount": r.get::<_, i64>(11)?,
                "totalKeptCount": r.get::<_, i64>(12)?,
                "seenKeysJson": r.get::<_, String>(13)?,
                "consecutiveFailures": r.get::<_, i64>(14)?,
                "lastError": r.get::<_, Option<String>>(15)?,
                "createdAt": r.get::<_, i64>(16)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn restore_subscriptions(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let Some(id) = item.get("id").and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()) else {
            continue;
        };
        let name = item.get("name").and_then(Value::as_str).unwrap_or("");
        let kind = item.get("kind").and_then(Value::as_str).unwrap_or("TAG_QUERY");
        let query = item.get("query").and_then(Value::as_str).unwrap_or("");
        let source_ids_json = item
            .get("sourceIdsJson")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| {
                item.get("sourceIds")
                    .map(Value::to_string)
                    .unwrap_or_else(|| "[]".into())
            });
        let cadence = item.get("cadenceMode").and_then(Value::as_str).unwrap_or("ADAPTIVE");
        let interval = item.get("effectiveIntervalMinutes").and_then(Value::as_i64).unwrap_or(360);
        let paused = i64::from(item.get("paused").and_then(Value::as_bool).unwrap_or(false));
        let last_checked = item.get("lastCheckedAt").and_then(Value::as_i64).unwrap_or(0);
        let last_new = item.get("lastNewCount").and_then(Value::as_i64).unwrap_or(0);
        let unread = item.get("unreadNewCount").and_then(Value::as_i64).unwrap_or(0);
        let total_disc = item.get("totalDiscoveredCount").and_then(Value::as_i64).unwrap_or(0);
        let total_kept = item.get("totalKeptCount").and_then(Value::as_i64).unwrap_or(0);
        let seen_keys = item.get("seenKeysJson").and_then(Value::as_str).unwrap_or("[]");
        let failures = item.get("consecutiveFailures").and_then(Value::as_i64).unwrap_or(0);
        let last_err = item.get("lastError").and_then(Value::as_str);
        let created = item.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_subscriptions \
             (id, name, kind, query, sourceIdsJson, cadenceMode, effectiveIntervalMinutes, paused, \
              lastCheckedAt, lastNewCount, unreadNewCount, totalDiscoveredCount, totalKeptCount, \
              seenKeysJson, consecutiveFailures, lastError, createdAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17);",
            params![
                id, name, kind, query, source_ids_json, cadence, interval, paused,
                last_checked, last_new, unread, total_disc, total_kept, seen_keys,
                failures, last_err, created
            ],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_subscriptions(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter_map(|x| x.get("id").and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()))
        .map(ToOwned::to_owned)
        .collect();
    let existing = load_subscriptions_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        if let Some(id) = item.get("id").and_then(Value::as_str)
            && !keep.contains(id)
        {
            let _ = conn.execute("DELETE FROM ptilo_subscriptions WHERE id = ?1;", params![id]);
        }
    }
    Ok(())
}

pub fn load_reader_archive_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut progress = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, workKey, workType, position, total, chapterIndex, scrollRatio, updatedAt \
         FROM ptilo_reader_progress ORDER BY updatedAt DESC LIMIT 1000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "workKey": r.get::<_, String>(1)?,
                    "workType": r.get::<_, String>(2)?,
                    "position": r.get::<_, i64>(3)?,
                    "total": r.get::<_, i64>(4)?,
                    "chapterIndex": r.get::<_, i64>(5)?,
                    "scrollRatio": r.get::<_, f64>(6)?,
                    "updatedAt": r.get::<_, i64>(7)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            progress.push(r.map_err(sql_err)?);
        }
    }
    let mut bookmarks = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, workKey, bookmarkId, label, position, excerpt, createdAt \
         FROM ptilo_reader_bookmarks ORDER BY createdAt DESC LIMIT 2000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "workKey": r.get::<_, String>(1)?,
                    "bookmarkId": r.get::<_, String>(2)?,
                    "label": r.get::<_, String>(3)?,
                    "position": r.get::<_, i64>(4)?,
                    "excerpt": r.get::<_, String>(5)?,
                    "createdAt": r.get::<_, i64>(6)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            bookmarks.push(r.map_err(sql_err)?);
        }
    }
    let mut highlights = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, workKey, highlightId, chapterIndex, charOffset, anchor, quote, color, style, note, createdAt, updatedAt \
         FROM ptilo_reader_highlights ORDER BY updatedAt DESC LIMIT 5000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "workKey": r.get::<_, String>(1)?,
                    "highlightId": r.get::<_, String>(2)?,
                    "chapterIndex": r.get::<_, i64>(3)?,
                    "charOffset": r.get::<_, i64>(4)?,
                    "anchor": r.get::<_, String>(5)?,
                    "quote": r.get::<_, String>(6)?,
                    "color": r.get::<_, String>(7)?,
                    "style": r.get::<_, String>(8)?,
                    "note": r.get::<_, String>(9)?,
                    "createdAt": r.get::<_, i64>(10)?,
                    "updatedAt": r.get::<_, i64>(11)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            highlights.push(r.map_err(sql_err)?);
        }
    }
    Ok(json!({ "progress": progress, "bookmarks": bookmarks, "highlights": highlights }))
}

pub fn restore_reader_archive(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in obj.get("progress").and_then(Value::as_array).into_iter().flatten() {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("").trim();
        if wk.is_empty() {
            continue;
        }
        let wt = item.get("workType").and_then(Value::as_str).unwrap_or("novel");
        let pos = item.get("position").and_then(Value::as_i64).unwrap_or(0).max(0);
        let tot = item.get("total").and_then(Value::as_i64).unwrap_or(0).max(0);
        let ch = item.get("chapterIndex").and_then(Value::as_i64).unwrap_or(0).max(0);
        let ratio = item.get("scrollRatio").and_then(Value::as_f64).unwrap_or(0.0).clamp(0.0, 1.0);
        let updated = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_reader_progress \
             (accountId, workKey, workType, position, total, chapterIndex, scrollRatio, updatedAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8);",
            params![aid, wk, wt, pos, tot, ch, ratio, updated],
        );
        count += 1;
    }
    for item in obj.get("bookmarks").and_then(Value::as_array).into_iter().flatten() {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("").trim();
        let bid = item.get("bookmarkId").and_then(Value::as_str).unwrap_or("").trim();
        if wk.is_empty() || bid.is_empty() {
            continue;
        }
        let label = item.get("label").and_then(Value::as_str).unwrap_or("");
        let pos = item.get("position").and_then(Value::as_i64).unwrap_or(0).max(0);
        let excerpt = item.get("excerpt").and_then(Value::as_str).unwrap_or("");
        let created = item.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_reader_bookmarks \
             (accountId, workKey, bookmarkId, label, position, excerpt, createdAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7);",
            params![aid, wk, bid, label, pos, excerpt, created],
        );
        count += 1;
    }
    for item in obj.get("highlights").and_then(Value::as_array).into_iter().flatten() {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("").trim();
        let hid = item.get("highlightId").and_then(Value::as_str).unwrap_or("").trim();
        if wk.is_empty() || hid.is_empty() {
            continue;
        }
        let st = |k: &str, d: &'static str| item.get(k).and_then(Value::as_str).unwrap_or(d).to_owned();
        let ch = item.get("chapterIndex").and_then(Value::as_i64).unwrap_or(0).max(0);
        let off = item.get("charOffset").and_then(Value::as_i64).unwrap_or(0).max(0);
        let created = item.get("createdAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let updated = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_reader_highlights \
             (accountId, workKey, highlightId, chapterIndex, charOffset, anchor, quote, color, style, note, createdAt, updatedAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12);",
            params![aid, wk, hid, ch, off, st("anchor", ""), st("quote", ""), st("color", "amber"), st("style", "fill"), st("note", ""), created, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_reader_archive(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let existing = load_reader_archive_value(conn)?;
    if let Some(arr) = obj.get("progress").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String)> = arr
            .iter()
            .filter_map(|x| {
                let aid = x.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let wk = x.get("workKey").and_then(Value::as_str)?.to_string();
                Some((aid, wk))
            })
            .collect();
        for item in existing.get("progress").and_then(Value::as_array).into_iter().flatten() {
            let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("");
            if !keep.contains(&(aid, wk.to_string())) {
                let _ = conn.execute(
                    "DELETE FROM ptilo_reader_progress WHERE accountId = ?1 AND workKey = ?2;",
                    params![aid, wk],
                );
            }
        }
    }
    if let Some(arr) = obj.get("bookmarks").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String, String)> = arr
            .iter()
            .filter_map(|x| {
                let aid = x.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let wk = x.get("workKey").and_then(Value::as_str)?.to_string();
                let bid = x.get("bookmarkId").and_then(Value::as_str)?.to_string();
                Some((aid, wk, bid))
            })
            .collect();
        for item in existing.get("bookmarks").and_then(Value::as_array).into_iter().flatten() {
            let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("");
            let bid = item.get("bookmarkId").and_then(Value::as_str).unwrap_or("");
            if !keep.contains(&(aid, wk.to_string(), bid.to_string())) {
                let _ = conn.execute(
                    "DELETE FROM ptilo_reader_bookmarks WHERE accountId = ?1 AND workKey = ?2 AND bookmarkId = ?3;",
                    params![aid, wk, bid],
                );
            }
        }
    }
    if let Some(arr) = obj.get("highlights").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String, String)> = arr
            .iter()
            .filter_map(|x| {
                let aid = x.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let wk = x.get("workKey").and_then(Value::as_str)?.to_string();
                let hid = x.get("highlightId").and_then(Value::as_str)?.to_string();
                Some((aid, wk, hid))
            })
            .collect();
        for item in existing.get("highlights").and_then(Value::as_array).into_iter().flatten() {
            let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("");
            let hid = item.get("highlightId").and_then(Value::as_str).unwrap_or("");
            if !keep.contains(&(aid, wk.to_string(), hid.to_string())) {
                let _ = conn.execute(
                    "DELETE FROM ptilo_reader_highlights WHERE accountId = ?1 AND workKey = ?2 AND highlightId = ?3;",
                    params![aid, wk, hid],
                );
            }
        }
    }
    Ok(())
}

pub fn load_workspace_bubbles_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT key, value, updatedAt FROM ptilo_kv_blob WHERE namespace = 'workspace_bubbles_state' ORDER BY key ASC;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!({})),
    };
    let rows = stmt
        .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?)))
        .map_err(sql_err)?;
    let mut out = Map::new();
    for row in rows {
        let (key, raw, updated_at) = row.map_err(sql_err)?;
        let Ok(parsed) = serde_json::from_str::<Value>(&raw) else {
            continue;
        };
        if !parsed.is_object() {
            continue;
        }
        let mut clean = crate::workspace_bubbles_state::sanitize(&parsed);
        if let Some(m) = clean.as_object_mut()
            && m.get("updatedAt").and_then(Value::as_i64).unwrap_or(0) <= 0
            && updated_at > 0
        {
            m.insert("updatedAt".into(), json!(updated_at));
        }
        out.insert(key, clean);
    }
    Ok(Value::Object(out))
}

pub fn restore_workspace_bubbles(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(map) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for (key, state) in map {
        if !state.is_object() {
            continue;
        }
        let clean = crate::workspace_bubbles_state::sanitize(state);
        let updated = clean
            .get("updatedAt")
            .and_then(Value::as_i64)
            .filter(|ts| *ts > 0)
            .unwrap_or(now_ms);
        let encoded = serde_json::to_string(&clean).map_err(serde_err)?;
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES ('workspace_bubbles_state', ?1, ?2, ?3);",
            params![key, encoded, updated],
        )
        .map_err(sql_err)?;
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_workspace_bubbles(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(map) = val.as_object() else {
        return Ok(());
    };
    let existing = load_workspace_bubbles_value(conn)?;
    for key in existing.as_object().into_iter().flat_map(|m| m.keys()) {
        if !map.contains_key(key) {
            let _ = conn.execute(
                "DELETE FROM ptilo_kv_blob WHERE namespace = 'workspace_bubbles_state' AND key = ?1;",
                params![key],
            );
        }
    }
    Ok(())
}

pub fn load_discovery_profile_value(conn: &Connection) -> Result<Value, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__discovery_profile__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let Some(s) = raw else {
        return Ok(Value::Null);
    };
    match serde_json::from_str::<Value>(&s) {
        Ok(v) if v.is_object() => Ok(v),
        _ => Ok(Value::Null),
    }
}

pub fn restore_discovery_profile(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    if !val.is_object() {
        return Ok(0);
    }
    let updated = val
        .get("updatedAt")
        .and_then(Value::as_i64)
        .filter(|ts| *ts > 0)
        .unwrap_or(now_ms);
    let encoded = serde_json::to_string(val).map_err(serde_err)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__discovery_profile__', ?1, ?2);",
        params![encoded, updated],
    )
    .map_err(sql_err)?;
    Ok(1)
}

pub fn load_provider_visibility_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT providerId, entryMode, historyMode, updatedAt FROM ptilo_provider_visibility ORDER BY providerId ASC;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "providerId": r.get::<_, String>(0)?,
                "entryMode": r.get::<_, String>(1)?,
                "historyMode": r.get::<_, String>(2)?,
                "updatedAt": r.get::<_, i64>(3)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn restore_provider_visibility(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let Some(pid) = item.get("providerId").and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()) else {
            continue;
        };
        let em = item.get("entryMode").and_then(Value::as_str).unwrap_or("follow_workspace");
        let hm = item.get("historyMode").and_then(Value::as_str).unwrap_or("follow_workspace");
        let updated = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_provider_visibility (providerId, entryMode, historyMode, updatedAt) VALUES (?1, ?2, ?3, ?4);",
            params![pid, em, hm, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_provider_visibility(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter_map(|x| x.get("providerId").and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()))
        .map(ToOwned::to_owned)
        .collect();
    let existing = load_provider_visibility_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        if let Some(pid) = item.get("providerId").and_then(Value::as_str)
            && !keep.contains(pid)
        {
            let _ = conn.execute(
                "DELETE FROM ptilo_provider_visibility WHERE providerId = ?1;",
                params![pid],
            );
        }
    }
    Ok(())
}

pub fn load_feed_layouts_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut layouts = Map::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT key, value, updatedAt FROM ptilo_kv_blob WHERE namespace = 'feed_layout' ORDER BY key ASC;",
    ) {
        let rows = stmt
            .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?)))
            .map_err(sql_err)?;
        for r in rows {
            let (k, v, ts) = r.map_err(sql_err)?;
            layouts.insert(k, json!({ "value": v, "updatedAt": ts }));
        }
    }
    let mut media_filters = Map::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT key, value, updatedAt FROM ptilo_kv_blob WHERE namespace = 'feed_media_filter' ORDER BY key ASC;",
    ) {
        let rows = stmt
            .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?)))
            .map_err(sql_err)?;
        for r in rows {
            let (k, v, ts) = r.map_err(sql_err)?;
            media_filters.insert(k, json!({ "value": v, "updatedAt": ts }));
        }
    }
    Ok(json!({ "layouts": layouts, "mediaFilters": media_filters }))
}

pub fn restore_feed_layouts(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for (ns, field) in [("feed_layout", "layouts"), ("feed_media_filter", "mediaFilters")] {
        if let Some(map) = obj.get(field).and_then(Value::as_object) {
            for (key, item) in map {
                let (val_str, ts) = if let Some(s) = item.as_str() {
                    (s.to_string(), now_ms)
                } else {
                    let s = item.get("value").and_then(Value::as_str).unwrap_or("").to_string();
                    let t = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
                    (s, t)
                };
                if key.trim().is_empty() || val_str.is_empty() {
                    continue;
                }
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES (?1, ?2, ?3, ?4);",
                    params![ns, key, val_str, ts],
                )
                .map_err(sql_err)?;
                count += 1;
            }
        }
    }
    Ok(count)
}

pub(crate) fn prune_synced_feed_layouts(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let existing = load_feed_layouts_value(conn)?;
    for (ns, field) in [("feed_layout", "layouts"), ("feed_media_filter", "mediaFilters")] {
        if let Some(keep_map) = obj.get(field).and_then(Value::as_object) {
            for key in existing.get(field).and_then(Value::as_object).into_iter().flat_map(|m| m.keys()) {
                if !keep_map.contains_key(key) {
                    let _ = conn.execute(
                        "DELETE FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
                        params![ns, key],
                    );
                }
            }
        }
    }
    Ok(())
}

pub fn load_preset_inspector_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT presetId, snapshotIdsJson, readIdsJson, resetWatermarkMs, updatedAt FROM ptilo_preset_inspector ORDER BY updatedAt DESC LIMIT 200;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            let snap: Value = serde_json::from_str(&r.get::<_, String>(1)?).unwrap_or_else(|_| json!([]));
            let read: Value = serde_json::from_str(&r.get::<_, String>(2)?).unwrap_or_else(|_| json!([]));
            Ok(json!({
                "presetId": r.get::<_, String>(0)?,
                "snapshotIds": snap,
                "readIds": read,
                "resetWatermarkMs": r.get::<_, i64>(3)?,
                "updatedAt": r.get::<_, i64>(4)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn restore_preset_inspector(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let Some(pid) = item.get("presetId").and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()) else {
            continue;
        };
        let snap = item.get("snapshotIds").map(Value::to_string).unwrap_or_else(|| "[]".into());
        let read = item.get("readIds").map(Value::to_string).unwrap_or_else(|| "[]".into());
        let wm = item.get("resetWatermarkMs").and_then(Value::as_i64).unwrap_or(0);
        let updated = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_preset_inspector (presetId, snapshotIdsJson, readIdsJson, resetWatermarkMs, updatedAt) VALUES (?1,?2,?3,?4,?5);",
            params![pid, snap, read, wm, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_preset_inspector(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter_map(|x| x.get("presetId").and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()))
        .map(ToOwned::to_owned)
        .collect();
    let existing = load_preset_inspector_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        if let Some(pid) = item.get("presetId").and_then(Value::as_str)
            && !keep.contains(pid)
        {
            let _ = conn.execute(
                "DELETE FROM ptilo_preset_inspector WHERE presetId = ?1;",
                params![pid],
            );
        }
    }
    Ok(())
}

/// Exports enabled domains into a ZIP backup file (honors all 6 `syncInclude*` flags + legacy flags).
pub fn export_backup_zip(
    conn: &Connection,
    dest: &Path,
    flags: SyncIncludeFlags,
    boards_raw: &str,
) -> Result<Value, PtiloError> {
    if let Some(parent) = dest.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let file = std::fs::File::create(dest).map_err(io_err)?;
    let mut writer = ZipWriter::new(file);
    let opts = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated);
    let mut included_domains: Vec<&str> = Vec::new();

    if flags.settings {
        let (settings_val, _) = export_settings_shaft_json(conn, false)?;
        let bytes = serde_json::to_vec_pretty(&settings_val).map_err(serde_err)?;
        writer.start_file("settings.json", opts).map_err(zip_err)?;
        writer.write_all(&bytes).map_err(io_err)?;
        included_domains.push("settings");

        let ws_val = load_workspaces_value(conn)?;
        if ws_val.is_object() {
            writer.start_file("workspaces.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&ws_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("workspaces");
        }
        let bubbles_val = load_workspace_bubbles_value(conn)?;
        if bubbles_val.as_object().is_some_and(|m| !m.is_empty()) {
            writer.start_file("workspace_bubbles.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&bubbles_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("workspaceBubbles");
        }
        let disc_val = load_discovery_profile_value(conn)?;
        if disc_val.is_object() {
            writer.start_file("discovery_profile.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&disc_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("discoveryProfile");
        }
        let vis_val = load_provider_visibility_value(conn)?;
        if vis_val.as_array().is_some_and(|a| !a.is_empty()) {
            writer.start_file("provider_visibility.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&vis_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("providerVisibility");
        }
        let layouts_val = load_feed_layouts_value(conn)?;
        let has_layouts = layouts_val.get("layouts").and_then(Value::as_object).is_some_and(|m| !m.is_empty())
            || layouts_val.get("mediaFilters").and_then(Value::as_object).is_some_and(|m| !m.is_empty());
        if has_layouts {
            writer.start_file("feed_layouts.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&layouts_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("feedLayouts");
        }
    }

    let widget_count = if flags.widget_layouts {
        writer.start_file("widget_boards.json", opts).map_err(zip_err)?;
        writer.write_all(boards_raw.as_bytes()).map_err(io_err)?;
        included_domains.push("widgetBoards");
        count_widget_boards(boards_raw)
    } else {
        0
    };

    if flags.search_presets {
        let val = load_search_presets_value(conn)?;
        writer.start_file("search_presets.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("searchPresets");

        let hist_val = load_search_history_terms_value(conn)?;
        writer.start_file("search_history.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&hist_val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("searchHistory");

        let fav_val = load_favorite_tags_value(conn)?;
        writer.start_file("favorite_tags.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&fav_val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("favoriteTags");

        let pi_val = load_preset_inspector_value(conn)?;
        if pi_val.as_array().is_some_and(|a| !a.is_empty()) {
            writer.start_file("preset_inspector.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&pi_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("presetInspector");
        }
    }

    if flags.history {
        let val = load_history_value(conn)?;
        writer.start_file("history.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("history");

        let fp_val = load_feed_progress_value(conn)?;
        let has_fp = fp_val.get("checkpoints").and_then(Value::as_array).is_some_and(|a| !a.is_empty())
            || fp_val.get("tombstones").and_then(Value::as_array).is_some_and(|a| !a.is_empty());
        if has_fp {
            writer.start_file("feed_progress.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&fp_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("feedProgress");
        }

        let ra_val = load_reader_archive_value(conn)?;
        let has_ra = ra_val.get("progress").and_then(Value::as_array).is_some_and(|a| !a.is_empty())
            || ra_val.get("bookmarks").and_then(Value::as_array).is_some_and(|a| !a.is_empty());
        if has_ra {
            writer.start_file("reader_archive.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&ra_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("readerArchive");
        }
    }

    if flags.history || flags.settings {
        let qr_map = crate::ptilo_compat_sync::export_quick_review_states_map(conn)?;
        if !qr_map.is_empty() {
            writer.start_file("quick_review_states.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&Value::Object(qr_map)).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("quickReviewStates");
        }
    }

    if flags.watch_later {
        let val = load_watch_later_value(conn)?;
        writer.start_file("watch_later.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("watchLater");
    }

    if flags.mutes {
        let val = load_mutes_value(conn)?;
        writer.start_file("mutes.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("mutes");
    }

    if flags.collections {
        let val = load_collections_value(conn)?;
        writer.start_file("collections.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("collections");

        let keeps_val = load_keeps_value(conn)?;
        let has_keeps = keeps_val.get("accountKeeps").and_then(Value::as_array).is_some_and(|a| !a.is_empty())
            || keeps_val.get("multiSourceKeeps").and_then(Value::as_array).is_some_and(|a| !a.is_empty());
        if has_keeps {
            writer.start_file("keeps.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&keeps_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("keeps");
        }

        let subs_val = load_subscriptions_value(conn)?;
        if subs_val.as_array().is_some_and(|a| !a.is_empty()) {
            writer.start_file("subscriptions.json", opts).map_err(zip_err)?;
            writer.write_all(&serde_json::to_vec_pretty(&subs_val).map_err(serde_err)?).map_err(io_err)?;
            included_domains.push("subscriptions");
        }
    }

    if flags.downloads_in_zip {
        let val = load_downloads_backup_value(conn)?;
        writer.start_file("downloads.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("downloads");
    }

    if flags.account {
        let val = load_accounts_full_backup_value(conn)?;
        writer.start_file("accounts.json", opts).map_err(zip_err)?;
        writer.write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?).map_err(io_err)?;
        included_domains.push("accounts");
    }

    writer.finish().map_err(zip_err)?;
    let size = std::fs::metadata(dest).map(|m| m.len()).unwrap_or(0);
    Ok(json!({
        "path": dest.to_string_lossy(),
        "sizeBytes": size,
        "widgetBoardCount": widget_count,
        "includedWidgetLayouts": flags.widget_layouts,
        "includedDownloads": flags.downloads_in_zip,
        "includedAccount": flags.account,
        "includedDomains": included_domains,
    }))
}

struct ParsedZipBackup {
    cmp_envelope: Option<Value>,
    settings_raw: Option<String>,
    widget_boards: Option<Value>,
    search_presets: Option<Value>,
    search_history: Option<Value>,
    favorite_tags: Option<Value>,
    history: Option<Value>,
    watch_later: Option<Value>,
    mutes: Option<Value>,
    collections: Option<Value>,
    accounts: Option<Value>,
    quick_review_states: Option<Value>,
    quick_review_legacy: Option<Value>,
    workspaces: Option<Value>,
    feed_progress: Option<Value>,
    keeps: Option<Value>,
    subscriptions: Option<Value>,
    reader_archive: Option<Value>,
    workspace_bubbles: Option<Value>,
    discovery_profile: Option<Value>,
    provider_visibility: Option<Value>,
    feed_layouts: Option<Value>,
    preset_inspector: Option<Value>,
}

fn read_zip_bytes_entry(archive: &mut ZipArchive<std::fs::File>, name: &str) -> Result<Option<Vec<u8>>, PtiloError> {
    let mut entry = match archive.by_name(name) {
        Ok(e) => e,
        Err(zip::result::ZipError::FileNotFound) => return Ok(None),
        Err(e) => return Err(zip_err(e)),
    };
    let mut buf = Vec::new();
    entry.read_to_end(&mut buf).map_err(io_err)?;
    Ok(Some(buf))
}

fn read_zip_json_entry(archive: &mut ZipArchive<std::fs::File>, name: &str) -> Result<Option<(String, Value)>, PtiloError> {
    let mut entry = match archive.by_name(name) {
        Ok(e) => e,
        Err(zip::result::ZipError::FileNotFound) => return Ok(None),
        Err(e) => return Err(zip_err(e)),
    };
    let mut buf = String::new();
    entry.read_to_string(&mut buf).map_err(io_err)?;
    let parsed: Value = serde_json::from_str(&buf).map_err(|e| PtiloError::InvalidArgument {
        message: format!("malformed JSON in ZIP entry '{name}': {e}"),
    })?;
    Ok(Some((buf, parsed)))
}

/// Two-phase validate-then-commit ZIP backup import (GAP-SYNC-004):
/// - Phase 1 parses & validates all present JSON entries before touching SQLite.
/// - Phase 2 writes atomically inside a SQLite SAVEPOINT; rolls back completely on error.
/// - Account restore is strictly opt-in (`include_account == true`).
pub fn import_backup_zip_transactional(
    conn: &Connection,
    src: &Path,
    include_account: bool,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let file = std::fs::File::open(src).map_err(io_err)?;
    let mut archive = ZipArchive::new(file).map_err(|e| PtiloError::InvalidArgument {
        message: format!("invalid backup ZIP archive: {e}"),
    })?;

    // Phase 1: Validate all present entries in memory
    let mut parsed = ParsedZipBackup {
        cmp_envelope: None,
        settings_raw: None,
        widget_boards: None,
        search_presets: None,
        search_history: None,
        favorite_tags: None,
        history: None,
        watch_later: None,
        mutes: None,
        collections: None,
        accounts: None,
        quick_review_states: None,
        quick_review_legacy: None,
        workspaces: None,
        feed_progress: None,
        keeps: None,
        subscriptions: None,
        reader_archive: None,
        workspace_bubbles: None,
        discovery_profile: None,
        provider_visibility: None,
        feed_layouts: None,
        preset_inspector: None,
    };
    let mut recognized = 0usize;

    if let Some(raw_bytes) = read_zip_bytes_entry(&mut archive, "ptilo-sync.json")? {
        let val = crate::ptilo_compat_sync::decode_maybe_gzip_json(&raw_bytes)?;
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "ptilo-sync.json root must be a JSON object".into(),
            });
        }
        parsed.cmp_envelope = Some(val);
        recognized += 1;
    }

    if let Some((raw, val)) = read_zip_json_entry(&mut archive, "settings.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "settings.json root must be a JSON object".into(),
            });
        }
        parsed.settings_raw = Some(raw);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "widget_boards.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "widget_boards.json root must be a JSON object".into(),
            });
        }
        parsed.widget_boards = Some(sanitize_widget_boards_value(&val));
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "search_presets.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "search_presets.json must be a JSON array".into(),
            });
        }
        parsed.search_presets = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "search_history.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "search_history.json must be a JSON array".into(),
            });
        }
        parsed.search_history = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "favorite_tags.json")? {
        if !val.is_array() && !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "favorite_tags.json must be a JSON array or object".into(),
            });
        }
        parsed.favorite_tags = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "history.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "history.json must be a JSON array".into(),
            });
        }
        parsed.history = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "watch_later.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "watch_later.json must be a JSON array".into(),
            });
        }
        parsed.watch_later = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "mutes.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "mutes.json must be a JSON object".into(),
            });
        }
        parsed.mutes = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "collections.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "collections.json must be a JSON object".into(),
            });
        }
        parsed.collections = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "accounts.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "accounts.json must be a JSON array".into(),
            });
        }
        parsed.accounts = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "quick_review_states.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "quick_review_states.json must be a JSON object".into(),
            });
        }
        parsed.quick_review_states = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "quick-review-v1/state.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "quick-review-v1/state.json must be a JSON object".into(),
            });
        }
        parsed.quick_review_legacy = Some(val);
        recognized += 1;
    }
    for (file_name, slot, expect_array) in [
        ("workspaces.json", &mut parsed.workspaces, false),
        ("feed_progress.json", &mut parsed.feed_progress, false),
        ("keeps.json", &mut parsed.keeps, false),
        ("subscriptions.json", &mut parsed.subscriptions, true),
        ("reader_archive.json", &mut parsed.reader_archive, false),
        ("workspace_bubbles.json", &mut parsed.workspace_bubbles, false),
        ("discovery_profile.json", &mut parsed.discovery_profile, false),
        ("provider_visibility.json", &mut parsed.provider_visibility, true),
        ("feed_layouts.json", &mut parsed.feed_layouts, false),
        ("preset_inspector.json", &mut parsed.preset_inspector, true),
    ] {
        if let Some((_, val)) = read_zip_json_entry(&mut archive, file_name)? {
            let ok = if expect_array { val.is_array() } else { val.is_object() };
            if !ok {
                return Err(PtiloError::InvalidArgument {
                    message: format!("{file_name} has invalid JSON root type"),
                });
            }
            *slot = Some(val);
            recognized += 1;
        }
    }

    if recognized == 0 {
        return Err(PtiloError::InvalidArgument {
            message: "ZIP archive contains no recognized Ptilo backup files".into(),
        });
    }

    // Phase 2: Atomic transactional apply via SQLite SAVEPOINT
    conn.execute_batch("SAVEPOINT ptilo_zip_import;").map_err(sql_err)?;
    let apply_res = (|| -> Result<Map<String, Value>, PtiloError> {
        let mut restored_settings = 0usize;
        let mut stripped_sensitive = 0usize;
        let mut restored_accounts = 0usize;
        let mut imported_boards = 0usize;
        let mut restored_search_presets = 0usize;
        let mut restored_search_history = 0usize;
        let mut restored_history = 0usize;
        let mut restored_watch_later = 0usize;
        let mut restored_mutes = 0usize;
        let mut restored_collections = 0usize;
        let mut restored_read_marks = 0usize;

        if let Some(cmp_env) = &parsed.cmp_envelope {
            let normalized = crate::ptilo_compat_sync::normalize_remote_snapshot(cmp_env, now_ms);
            let cmp_stats = crate::ptilo_compat_sync::apply_cmp_envelope_domains(
                conn,
                &normalized,
                include_account,
                now_ms,
            )?;
            restored_settings += cmp_stats.restored_settings;
            stripped_sensitive += cmp_stats.stripped_sensitive;
            restored_accounts += cmp_stats.restored_accounts;
            imported_boards += cmp_stats.imported_boards;
            restored_search_presets += cmp_stats.restored_search_presets;
            restored_search_history += cmp_stats.restored_search_history;
            restored_history += cmp_stats.restored_history;
            restored_watch_later += cmp_stats.restored_watch_later;
            restored_mutes += cmp_stats.restored_mutes;
            restored_collections += cmp_stats.restored_collections;
            restored_read_marks += cmp_stats.restored_read_marks;
        }

        if let Some(raw) = &parsed.settings_raw {
            let rep = import_settings_shaft_json(conn, raw, include_account, now_ms)?;
            restored_settings += rep.imported_count;
            stripped_sensitive += rep.stripped_sensitive_count;
            restored_accounts += rep.restored_accounts;
        }

        if let Some(boards) = &parsed.widget_boards {
            let encoded = serde_json::to_string(boards).map_err(serde_err)?;
            imported_boards = count_widget_boards(&encoded);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                params![encoded, now_ms],
            )
            .map_err(sql_err)?;
        }

        if let Some(val) = &parsed.search_presets {
            restored_search_presets += restore_search_presets(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.search_history {
            restored_search_history += restore_search_history_terms(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.favorite_tags {
            let _ = crate::search_presets_and_ranking::restore_favorite_tags(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.history {
            restored_history += restore_history(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.watch_later {
            restored_watch_later += restore_watch_later(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.mutes {
            restored_mutes += restore_mutes(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.collections {
            restored_collections += restore_collections(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.quick_review_states {
            restored_read_marks += crate::ptilo_compat_sync::import_quick_review_states_value(
                conn,
                val,
                now_ms,
                true,
            )?;
        }
        if let Some(val) = &parsed.quick_review_legacy {
            let rep = crate::ptilo_compat_sync::import_from_quick_review_legacy_value(
                conn,
                val,
                now_ms,
            )?;
            restored_read_marks += rep.illust_marks + rep.novel_marks;
        }
        if let Some(val) = &parsed.workspaces {
            let _ = restore_workspaces(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.feed_progress {
            let _ = restore_feed_progress(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.keeps {
            restored_collections += restore_keeps(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.subscriptions {
            restored_collections += restore_subscriptions(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.reader_archive {
            let _ = restore_reader_archive(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.workspace_bubbles {
            let _ = restore_workspace_bubbles(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.discovery_profile {
            let _ = restore_discovery_profile(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.provider_visibility {
            let _ = restore_provider_visibility(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.feed_layouts {
            let _ = restore_feed_layouts(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.preset_inspector {
            let _ = restore_preset_inspector(conn, val, now_ms)?;
        }

        if include_account
            && let Some(accts) = parsed.accounts.as_ref().and_then(Value::as_array)
        {
            for a in accts {
                let Some(ao) = a.as_object() else { continue };
                let uid = ao.get("userId").and_then(Value::as_u64).unwrap_or(0);
                let access = ao.get("accessToken").and_then(Value::as_str).unwrap_or("");
                let refresh = ao.get("refreshToken").and_then(Value::as_str).unwrap_or("");
                if uid == 0 || (access.is_empty() && refresh.is_empty()) {
                    continue;
                }
                save_account_full(
                    conn,
                    uid,
                    ao.get("userName").and_then(Value::as_str).unwrap_or(""),
                    ao.get("userAccount").and_then(Value::as_str).unwrap_or(""),
                    ao.get("avatarUrl").and_then(Value::as_str).unwrap_or(""),
                    access,
                    refresh,
                    ao.get("isPremium").and_then(Value::as_bool).unwrap_or(false),
                    now_ms + 3_600_000,
                    now_ms,
                )?;
                restored_accounts += 1;
            }
        }

        let mut summary = Map::new();
        summary.insert("message".into(), json!("已通过单 Rust 引擎完成事务级 ZIP 恢复"));
        summary.insert("restoredSettings".into(), json!(restored_settings));
        summary.insert("strippedSensitiveCount".into(), json!(stripped_sensitive));
        summary.insert("widgetBoardCount".into(), json!(imported_boards));
        summary.insert("restoredSearchPresets".into(), json!(restored_search_presets));
        summary.insert("restoredSearchHistory".into(), json!(restored_search_history));
        summary.insert("restoredHistory".into(), json!(restored_history));
        summary.insert("restoredWatchLater".into(), json!(restored_watch_later));
        summary.insert("restoredMutes".into(), json!(restored_mutes));
        summary.insert("restoredCollections".into(), json!(restored_collections));
        summary.insert("restoredReadMarks".into(), json!(restored_read_marks));
        summary.insert("restoredAccounts".into(), json!(restored_accounts));
        summary.insert("failedCount".into(), json!(0));
        Ok(summary)
    })();

    match apply_res {
        Ok(summary) => {
            conn.execute_batch("RELEASE SAVEPOINT ptilo_zip_import;").map_err(sql_err)?;
            Ok(Value::Object(summary))
        }
        Err(e) => {
            let _ = conn.execute_batch("ROLLBACK TO SAVEPOINT ptilo_zip_import; RELEASE SAVEPOINT ptilo_zip_import;");
            Err(e)
        }
    }
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage { message: err.to_string() }
}

fn io_err(err: std::io::Error) -> PtiloError {
    PtiloError::Storage { message: err.to_string() }
}

fn zip_err(err: zip::result::ZipError) -> PtiloError {
    PtiloError::Storage { message: err.to_string() }
}

fn serde_err(err: serde_json::Error) -> PtiloError {
    PtiloError::Internal { message: err.to_string() }
}

#[cfg(test)]
mod tests;
