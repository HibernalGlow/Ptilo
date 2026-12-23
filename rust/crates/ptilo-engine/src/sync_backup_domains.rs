mod history;
pub(crate) use history::{apply_sync_history, prune_synced_history};
pub use history::{load_history_value, restore_history};
mod extra_domains;
pub use extra_domains::*;
mod bookmark_states;
pub use bookmark_states::*;
mod tag_dictionary;
pub use tag_dictionary::*;
mod emoji_reactions;
pub use emoji_reactions::*;
mod backup_zip;
pub use backup_zip::*;
pub use crate::curation_folders::{
    load_curation_folders_sync_value, load_curation_folders_value, prune_synced_curation_folders,
    restore_curation_folders_sync,
};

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
    pub tag_dictionary: bool,
    pub emoji_reactions: bool,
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
            tag_dictionary: pick("syncIncludeTagDictionary", "syncIncludeTagDictionary", true),
            emoji_reactions: pick(
                "syncIncludeEmojiReactions",
                "syncIncludeEmojiReactions",
                true,
            ),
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
    let records = crate::search_presets_and_ranking::load_favorite_tag_records(conn)?;
    Ok(Value::Array(records))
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
    let mut by_key: std::collections::BTreeMap<(i64, String), Value> =
        std::collections::BTreeMap::new();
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
            let (work_id, work_type, title, author_name, cover_url, added_at) =
                r.map_err(sql_err)?;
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
            let (work_id, work_type, title, author_name, cover_url, added_at) =
                r.map_err(sql_err)?;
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
    if let Ok(mut stmt) =
        conn.prepare("SELECT tagName, createdAt FROM ptilo_muted_tags ORDER BY createdAt DESC;")
    {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({ "tagName": r.get::<_, String>(0)?, "createdAt": r.get::<_, i64>(1)? }))
            })
            .map_err(sql_err)?;
        for r in rows {
            tags.push(r.map_err(sql_err)?);
        }
    }
    let mut users = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT userId, userName, createdAt FROM ptilo_muted_users ORDER BY createdAt DESC;",
    ) {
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
    if let Ok(mut stmt) = conn.prepare(
        "SELECT workId, workType, title, createdAt FROM ptilo_muted_works ORDER BY createdAt DESC;",
    ) {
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
    let allow_tags = crate::tag_allowlist_and_conflict::load_allow_tags_sync_value(conn)
        .unwrap_or_default();
    Ok(json!({
        "tags": tags,
        "allowTags": allow_tags,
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
    let preset_works =
        crate::search_presets_and_ranking::load_all_preset_collected_works_sync(conn)?;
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

pub fn restore_search_history_terms(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let Some(obj) = item.as_object() else {
            continue;
        };
        let pid = obj
            .get("providerId")
            .and_then(Value::as_str)
            .unwrap_or("pixiv");
        let term = obj.get("term").and_then(Value::as_str).unwrap_or("").trim();
        if term.is_empty() {
            continue;
        }
        let pinned = i64::from(
            obj.get("isPinned")
                .and_then(Value::as_bool)
                .unwrap_or(false),
        );
        let updated = obj
            .get("updatedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_search_history_by_provider (providerId, term, isPinned, updatedAt) \
             VALUES (?1, ?2, ?3, ?4);",
            params![pid, term, pinned, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub fn restore_search_presets(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Err(PtiloError::InvalidArgument {
            message: "search_presets.json must be a JSON array".into(),
        });
    };
    let mut count = 0usize;
    for (idx, item) in arr.iter().enumerate() {
        let Some(obj) = item.as_object() else {
            continue;
        };
        if obj
            .get("query")
            .and_then(Value::as_str)
            .is_some_and(|s| !s.trim().is_empty())
        {
            let mut with_order = obj.clone();
            with_order
                .entry("sortOrder".to_string())
                .or_insert_with(|| json!(idx as i64));
            let item_ts = obj
                .get("updatedAt")
                .and_then(Value::as_i64)
                .filter(|ts| *ts > 0)
                .unwrap_or(now_ms);
            if crate::search_presets_and_ranking::upsert_search_preset(
                conn,
                &Value::Object(with_order),
                item_ts,
            )
            .is_ok()
            {
                count += 1;
            }
            continue;
        }
        let pid = obj
            .get("providerId")
            .and_then(Value::as_str)
            .unwrap_or("pixiv");
        let term = obj.get("term").and_then(Value::as_str).unwrap_or("").trim();
        if term.is_empty() {
            continue;
        }
        let pinned = i64::from(
            obj.get("isPinned")
                .and_then(Value::as_bool)
                .unwrap_or(false),
        );
        let updated = obj
            .get("updatedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_search_history_by_provider (providerId, term, isPinned, updatedAt) \
             VALUES (?1, ?2, ?3, ?4);",
            params![pid, term, pinned, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub fn restore_watch_later(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Err(PtiloError::InvalidArgument {
            message: "watch_later.json must be a JSON array".into(),
        });
    };
    let active_aid = active_watch_later_account_id(conn);
    let mut count = 0usize;
    for item in arr {
        let Some(obj) = item.as_object() else {
            continue;
        };
        let Some(work_id) = obj.get("workId").and_then(Value::as_i64) else {
            continue;
        };
        let work_type = obj
            .get("workType")
            .and_then(Value::as_str)
            .unwrap_or("illust");
        let title = obj.get("title").and_then(Value::as_str).unwrap_or("");
        let author_name = obj.get("authorName").and_then(Value::as_str).unwrap_or("");
        let cover_url = obj.get("coverUrl").and_then(Value::as_str).unwrap_or("");
        let added_at = obj.get("addedAt").and_then(Value::as_i64).unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_account_watch_later \
             (accountId, workId, workType, title, authorName, coverUrl, addedAt) \
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7);",
            params![
                active_aid,
                work_id,
                work_type,
                title,
                author_name,
                cover_url,
                added_at
            ],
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
    if let Some(allow_tags) = obj.get("allowTags").and_then(Value::as_array) {
        count += crate::tag_allowlist_and_conflict::restore_allow_tags_sync(
            conn,
            allow_tags,
            now_ms,
        )?;
    }
    if let Some(users) = obj.get("users").and_then(Value::as_array) {
        for u in users {
            let Some(uid) = u.get("userId").and_then(Value::as_i64) else {
                continue;
            };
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
            let Some(wid) = w.get("workId").and_then(Value::as_i64) else {
                continue;
            };
            let wtype = w
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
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

pub fn restore_collections(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Err(PtiloError::InvalidArgument {
            message: "collections.json must be a JSON object".into(),
        });
    };
    let mut count = 0usize;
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
            let name = po.get("name").and_then(Value::as_str).unwrap_or(pid);
            let sid = po
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("danbooru");
            let seed = po.get("seedQuery").and_then(Value::as_str).unwrap_or("");
            let rating = po
                .get("maxRating")
                .and_then(Value::as_str)
                .unwrap_or("sensitive");
            let pages = po
                .get("maxPagesPerRun")
                .and_then(Value::as_i64)
                .unwrap_or(20);
            let max_art = po
                .get("maxArtworks")
                .and_then(Value::as_i64)
                .unwrap_or(5000);
            let status = po.get("status").and_then(Value::as_str).unwrap_or("IDLE");
            let created = po
                .get("createdAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let updated = po
                .get("updatedAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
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
            let key = bo
                .get("canonicalKey")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if key.is_empty() {
                continue;
            }
            let sid = bo
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("external");
            let nid = bo.get("nativeId").and_then(Value::as_str).unwrap_or(key);
            let title = bo.get("title").and_then(Value::as_str).unwrap_or("");
            let author = bo.get("authorName").and_then(Value::as_str).unwrap_or("");
            let preview = bo.get("previewUrl").and_then(Value::as_str).unwrap_or("");
            let saved = bo.get("savedAt").and_then(Value::as_i64).unwrap_or(now_ms);
            let _ = conn.execute(
                "INSERT INTO ptilo_local_source_bookmarks \
                 (canonicalKey, sourceId, nativeId, title, authorName, previewUrl, savedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7) \
                 ON CONFLICT(canonicalKey) DO UPDATE SET \
                 sourceId = excluded.sourceId, \
                 nativeId = excluded.nativeId, \
                 title = CASE WHEN excluded.title != '' THEN excluded.title ELSE ptilo_local_source_bookmarks.title END, \
                 authorName = CASE WHEN excluded.authorName != '' THEN excluded.authorName ELSE ptilo_local_source_bookmarks.authorName END, \
                 previewUrl = CASE WHEN excluded.previewUrl != '' THEN excluded.previewUrl ELSE ptilo_local_source_bookmarks.previewUrl END, \
                 savedAt = MAX(ptilo_local_source_bookmarks.savedAt, excluded.savedAt);",
                params![key, sid, nid, title, author, preview, saved],
            );
            count += 1;
        }
    }
    count +=
        crate::search_presets_and_ranking::restore_preset_collected_works_sync(conn, val, now_ms)?;
    Ok(count)
}

pub(crate) use crate::search_presets_and_ranking::prune_synced_search_presets;

pub(crate) fn prune_synced_search_history_terms(
    conn: &Connection,
    val: &Value,
) -> Result<(), PtiloError> {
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
            let pinned = item
                .get("isPinned")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            Some((pid, term.to_string(), pinned))
        })
        .collect();
    let existing = load_search_history_terms_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        let pid = item
            .get("providerId")
            .and_then(Value::as_str)
            .unwrap_or("pixiv");
        let term = item.get("term").and_then(Value::as_str).unwrap_or("");
        let pinned = item
            .get("isPinned")
            .and_then(Value::as_bool)
            .unwrap_or(false);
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
    // 合并结果中缺席的存活标签转为墓碑（保留原时间戳，不物理删除），删除可继续跨设备传播。
    let existing = crate::search_presets_and_ranking::load_favorite_tags(conn)?;
    for tag in existing {
        if !keep.contains(&tag) {
            conn.execute(
                "UPDATE ptilo_favorite_tags SET deleted = 1 WHERE tag = ?1;",
                params![tag],
            )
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
        let wt = item
            .get("workType")
            .and_then(Value::as_str)
            .unwrap_or("illust");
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
        for item in existing
            .get("tags")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            if let Some(name) = item.get("tagName").and_then(Value::as_str)
                && !keep.contains(name)
            {
                conn.execute(
                    "DELETE FROM ptilo_muted_tags WHERE tagName = ?1;",
                    params![name],
                )
                .map_err(sql_err)?;
            }
        }
    }
    if let Some(allow_tags) = obj.get("allowTags").and_then(Value::as_array) {
        crate::tag_allowlist_and_conflict::prune_synced_allow_tags(conn, allow_tags)?;
    }
    if let Some(users) = obj.get("users").and_then(Value::as_array) {
        let keep: std::collections::HashSet<i64> = users
            .iter()
            .filter_map(|u| u.get("userId").and_then(Value::as_i64))
            .collect();
        for item in existing
            .get("users")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            if let Some(uid) = item.get("userId").and_then(Value::as_i64)
                && !keep.contains(&uid)
            {
                conn.execute(
                    "DELETE FROM ptilo_muted_users WHERE userId = ?1;",
                    params![uid],
                )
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
        for item in existing
            .get("works")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            let Some(wid) = item.get("workId").and_then(Value::as_i64) else {
                continue;
            };
            let wt = item
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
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
        for item in existing
            .get("pools")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            if let Some(pid) = item.get("poolId").and_then(Value::as_str)
                && !keep.contains(pid)
            {
                conn.execute(
                    "DELETE FROM local_collection_pools WHERE poolId = ?1;",
                    params![pid],
                )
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
        for item in existing
            .get("sourceBookmarks")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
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

fn zip_err(err: zip::result::ZipError) -> PtiloError {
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
mod tests;
