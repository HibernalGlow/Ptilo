use std::collections::{BTreeMap, HashSet};

use ptilo_contracts::PtiloError;
use ptilo_storage::{
    KeepFlagRow, ReactionSubject, SqliteKeepRepository, SqliteReactionRepository,
    rating_tenths_to_f64,
};
use rusqlite::{Connection, OptionalExtension, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use super::{
    has_table, next_uid, parse_artwork_canonical_key, resolve_artist_subject_key,
    resolve_subject_and_key, sql_err,
};

const MAX_UNDO_SNAPSHOTS: usize = 32;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub(super) struct UndoSubjectSnapshot {
    pub(super) subject_type: String,
    pub(super) subject_key: String,
    pub(super) previous_emoji_ids: Vec<String>,
    #[serde(default)]
    pub(super) previous_rating_tenths: Option<i64>,
    pub(super) account_id: i64,
    pub(super) source_id: Option<String>,
    pub(super) native_id: Option<String>,
    pub(super) previous_kept: bool,
    pub(super) previous_explicit_keep: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub(super) struct UndoBundle {
    pub(super) created_at: i64,
    pub(super) items: Vec<UndoSubjectSnapshot>,
}

fn ensure_undo_meta_table(conn: &Connection) -> Result<(), PtiloError> {
    conn.execute_batch(
        "CREATE TABLE IF NOT EXISTS freya_storage_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);",
    )
    .map_err(sql_err)
}

pub(super) fn save_undo_bundle(
    conn: &Connection,
    bundle: &UndoBundle,
    now_ms: i64,
) -> Result<String, PtiloError> {
    ensure_undo_meta_table(conn)?;
    let token = next_uid("undo", now_ms);
    let key = format!("reaction_undo:{token}");
    let payload = serde_json::to_string(bundle).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO freya_storage_meta (key, value) VALUES (?1, ?2);",
        params![key, payload],
    )
    .map_err(sql_err)?;

    let mut stmt = conn
        .prepare("SELECT key FROM freya_storage_meta WHERE key LIKE 'reaction_undo:%';")
        .map_err(sql_err)?;
    let keys: Vec<String> = stmt
        .query_map([], |r| r.get::<_, String>(0))
        .map_err(sql_err)?
        .collect::<Result<Vec<_>, _>>()
        .map_err(sql_err)?;
    if keys.len() > MAX_UNDO_SNAPSHOTS {
        let mut stale: Vec<(i64, String)> = Vec::new();
        for k in keys {
            if let Ok(raw) = conn.query_row(
                "SELECT value FROM freya_storage_meta WHERE key = ?1;",
                params![k],
                |r| r.get::<_, String>(0),
            ) {
                let ts = serde_json::from_str::<UndoBundle>(&raw)
                    .map(|b| b.created_at)
                    .unwrap_or(0);
                stale.push((ts, k));
            }
        }
        stale.sort_by_key(|(ts, _)| *ts);
        let remove_count = stale.len().saturating_sub(MAX_UNDO_SNAPSHOTS);
        for (_, old_key) in stale.into_iter().take(remove_count) {
            let _ = conn.execute(
                "DELETE FROM freya_storage_meta WHERE key = ?1;",
                params![old_key],
            );
        }
    }
    Ok(token)
}

fn ensure_keep_tables_if_missing(conn: &Connection) -> Result<(), PtiloError> {
    if !has_table(conn, "ptilo_account_keeps") {
        conn.execute_batch(crate::p1_domains::P1_DOMAINS_SQL)
            .map_err(sql_err)?;
    }
    Ok(())
}

pub(crate) fn set_keep_row(
    conn: &Connection,
    account_id: i64,
    source_id: &str,
    native_id: &str,
    kept: bool,
    now_ms: i64,
) -> Result<(), PtiloError> {
    ensure_keep_tables_if_missing(conn)?;
    if kept {
        conn.execute(
            "INSERT OR IGNORE INTO ptilo_account_keeps (accountId, sourceId, nativeId, createdAt) \
             VALUES (?1, ?2, ?3, ?4);",
            params![account_id, source_id, native_id, now_ms],
        )
        .map_err(sql_err)?;
        if account_id == 0
            && source_id == "pixiv"
            && let Ok(id_num) = native_id.parse::<i64>()
        {
            let keep_repo = SqliteKeepRepository::new(conn);
            if !keep_repo.is_kept(id_num)? {
                keep_repo.add(id_num, now_ms)?;
            }
        }
    } else {
        conn.execute(
            "DELETE FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
            params![account_id, source_id, native_id],
        )
        .map_err(sql_err)?;
        if account_id == 0
            && source_id == "pixiv"
            && let Ok(id_num) = native_id.parse::<i64>()
        {
            let _ = SqliteKeepRepository::new(conn).remove(id_num)?;
        }
    }
    Ok(())
}

/// Returns `(is_kept, explicit_keep)` for `(account_id, source_id, native_id)`.
/// Pre-existing Keep rows without a `ptilo_keep_flags` row resolve as `explicit_keep = true`
/// so legacy plain Keeps stay in the "仅留存 / 未贴 Emoji" bucket without fake emojis.
pub fn resolve_keep_state(
    conn: &Connection,
    account_id: i64,
    source_id: &str,
    native_id: &str,
) -> Result<(bool, bool), PtiloError> {
    let in_account_keeps = if has_table(conn, "ptilo_account_keeps") {
        conn.query_row(
            "SELECT EXISTS(SELECT 1 FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3);",
            params![account_id, source_id, native_id],
            |r| r.get::<_, i64>(0),
        )
        .map_err(sql_err)?
            != 0
    } else {
        false
    };
    let in_legacy_keeps = if account_id == 0
        && source_id == "pixiv"
        && has_table(conn, "ptilo_keeps")
        && let Ok(id_num) = native_id.parse::<i64>()
    {
        SqliteKeepRepository::new(conn).is_kept(id_num)?
    } else {
        false
    };
    let is_kept = in_account_keeps || in_legacy_keeps;
    if !is_kept {
        return Ok((false, false));
    }
    let repo = SqliteReactionRepository::new(conn);
    let flag = repo.get_keep_flag(account_id, source_id, native_id)?;
    let explicit_keep = match flag {
        Some(f) if f.deleted_at.is_none() => f.explicit_keep,
        Some(_) => false,
        None => true,
    };
    Ok((true, explicit_keep))
}

fn apply_artwork_set_internal(
    conn: &Connection,
    account_id: i64,
    source_id: &str,
    native_id: &str,
    subject_key: &str,
    target_emoji_ids: &[String],
    now_ms: i64,
) -> Result<(UndoSubjectSnapshot, Vec<String>, bool, bool, bool, bool), PtiloError> {
    let repo = SqliteReactionRepository::new(conn);
    let prev_emojis = repo.list_subject_emoji_ids(ReactionSubject::Artwork, subject_key)?;
    let prev_rating = repo.get_rating(ReactionSubject::Artwork, subject_key)?;
    let (prev_kept, prev_explicit) = resolve_keep_state(conn, account_id, source_id, native_id)?;

    let prev_set: HashSet<&str> = prev_emojis.iter().map(String::as_str).collect();
    let mut target_unique = Vec::new();
    let mut target_set = HashSet::new();
    for eid in target_emoji_ids {
        let trimmed = eid.trim();
        if !trimmed.is_empty() && target_set.insert(trimmed.to_string()) {
            target_unique.push(trimmed.to_string());
        }
    }

    for eid in &target_unique {
        repo.upsert_reaction(ReactionSubject::Artwork, subject_key, eid, now_ms)?;
        if !prev_set.contains(eid.as_str()) {
            repo.touch_recent(ReactionSubject::Artwork, eid, now_ms)?;
        }
    }
    for old_id in &prev_emojis {
        if !target_set.contains(old_id.as_str()) {
            repo.tombstone_reaction(ReactionSubject::Artwork, subject_key, old_id, now_ms)?;
        }
    }

    let next_emojis = repo.list_subject_emoji_ids(ReactionSubject::Artwork, subject_key)?;
    let mut auto_entered_keep = false;
    let mut auto_exited_keep = false;
    let (next_kept, next_explicit) = if !next_emojis.is_empty() {
        if !prev_kept {
            set_keep_row(conn, account_id, source_id, native_id, true, now_ms)?;
            repo.upsert_keep_flag(&KeepFlagRow {
                account_id,
                source_id: source_id.to_string(),
                native_id: native_id.to_string(),
                explicit_keep: false,
                updated_at: now_ms,
                deleted_at: None,
            })?;
            auto_entered_keep = true;
            (true, false)
        } else {
            // Preserve existing explicit_keep (including legacy plain Keeps without a flag row).
            if repo
                .get_keep_flag(account_id, source_id, native_id)?
                .is_none()
            {
                repo.upsert_keep_flag(&KeepFlagRow {
                    account_id,
                    source_id: source_id.to_string(),
                    native_id: native_id.to_string(),
                    explicit_keep: prev_explicit,
                    updated_at: now_ms,
                    deleted_at: None,
                })?;
            }
            (true, prev_explicit)
        }
    } else if prev_kept {
        if prev_explicit || prev_rating.is_some() {
            (true, prev_explicit)
        } else {
            set_keep_row(conn, account_id, source_id, native_id, false, now_ms)?;
            repo.upsert_keep_flag(&KeepFlagRow {
                account_id,
                source_id: source_id.to_string(),
                native_id: native_id.to_string(),
                explicit_keep: false,
                updated_at: now_ms,
                deleted_at: Some(now_ms),
            })?;
            auto_exited_keep = true;
            (false, false)
        }
    } else {
        (false, false)
    };

    let snapshot = UndoSubjectSnapshot {
        subject_type: "artwork".into(),
        subject_key: subject_key.to_string(),
        previous_emoji_ids: prev_emojis,
        previous_rating_tenths: prev_rating,
        account_id,
        source_id: Some(source_id.to_string()),
        native_id: Some(native_id.to_string()),
        previous_kept: prev_kept,
        previous_explicit_keep: prev_explicit,
    };
    Ok((
        snapshot,
        next_emojis,
        next_kept,
        next_explicit,
        auto_entered_keep,
        auto_exited_keep,
    ))
}

fn apply_artist_set_internal(
    conn: &Connection,
    subject_key: &str,
    target_emoji_ids: &[String],
    now_ms: i64,
) -> Result<(UndoSubjectSnapshot, Vec<String>), PtiloError> {
    let repo = SqliteReactionRepository::new(conn);
    let prev_emojis = repo.list_subject_emoji_ids(ReactionSubject::Artist, subject_key)?;
    let prev_set: HashSet<&str> = prev_emojis.iter().map(String::as_str).collect();
    let mut target_unique = Vec::new();
    let mut target_set = HashSet::new();
    for eid in target_emoji_ids {
        let trimmed = eid.trim();
        if !trimmed.is_empty() && target_set.insert(trimmed.to_string()) {
            target_unique.push(trimmed.to_string());
        }
    }
    for eid in &target_unique {
        repo.upsert_reaction(ReactionSubject::Artist, subject_key, eid, now_ms)?;
        if !prev_set.contains(eid.as_str()) {
            repo.touch_recent(ReactionSubject::Artist, eid, now_ms)?;
        }
    }
    for old_id in &prev_emojis {
        if !target_set.contains(old_id.as_str()) {
            repo.tombstone_reaction(ReactionSubject::Artist, subject_key, old_id, now_ms)?;
        }
    }
    let next_emojis = repo.list_subject_emoji_ids(ReactionSubject::Artist, subject_key)?;
    let prev_rating = repo.get_rating(ReactionSubject::Artist, subject_key)?;
    let snapshot = UndoSubjectSnapshot {
        subject_type: "artist".into(),
        subject_key: subject_key.to_string(),
        previous_emoji_ids: prev_emojis,
        previous_rating_tenths: prev_rating,
        account_id: 0,
        source_id: None,
        native_id: None,
        previous_kept: false,
        previous_explicit_keep: false,
    };
    Ok((snapshot, next_emojis))
}

pub fn handle_toggle(conn: &Connection, params: &Value, now_ms: i64) -> Result<Value, PtiloError> {
    let account_id = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
    let emoji_id = params
        .get("emojiId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "emojiId is required".into(),
        })?;
    let (subject, key, art_parts) = resolve_subject_and_key(conn, params)?;
    let repo = SqliteReactionRepository::new(conn);
    let current = repo.list_subject_emoji_ids(subject, &key)?;
    let was_active = current.iter().any(|id| id == emoji_id);
    let mut next_target = current.clone();
    if was_active {
        next_target.retain(|id| id != emoji_id);
    } else {
        next_target.push(emoji_id.to_string());
    }

    match (subject, art_parts) {
        (ReactionSubject::Artwork, Some((sid, nid))) => {
            let (snapshot, next_emojis, is_kept, explicit_keep, auto_entered, auto_exited) =
                apply_artwork_set_internal(
                    conn,
                    account_id,
                    &sid,
                    &nid,
                    &key,
                    &next_target,
                    now_ms,
                )?;
            let undo_token = save_undo_bundle(
                conn,
                &UndoBundle {
                    created_at: now_ms,
                    items: vec![snapshot],
                },
                now_ms,
            )?;
            Ok(json!({
                "subjectType": "artwork",
                "subjectKey": key,
                "emojiId": emoji_id,
                "active": !was_active,
                "emojiIds": next_emojis,
                "isKept": is_kept,
                "explicitKeep": explicit_keep,
                "autoEnteredKeep": auto_entered,
                "autoExitedKeep": auto_exited,
                "undoToken": undo_token,
            }))
        }
        _ => {
            let (snapshot, next_emojis) =
                apply_artist_set_internal(conn, &key, &next_target, now_ms)?;
            let undo_token = save_undo_bundle(
                conn,
                &UndoBundle {
                    created_at: now_ms,
                    items: vec![snapshot],
                },
                now_ms,
            )?;
            Ok(json!({
                "subjectType": "artist",
                "subjectKey": key,
                "emojiId": emoji_id,
                "active": !was_active,
                "emojiIds": next_emojis,
                "isKept": false,
                "explicitKeep": false,
                "autoEnteredKeep": false,
                "autoExitedKeep": false,
                "undoToken": undo_token,
            }))
        }
    }
}

pub fn handle_set(conn: &Connection, params: &Value, now_ms: i64) -> Result<Value, PtiloError> {
    let account_id = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
    let target_ids: Vec<String> = params
        .get("emojiIds")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    let (subject, key, art_parts) = resolve_subject_and_key(conn, params)?;
    match (subject, art_parts) {
        (ReactionSubject::Artwork, Some((sid, nid))) => {
            let (snapshot, next_emojis, is_kept, explicit_keep, auto_entered, auto_exited) =
                apply_artwork_set_internal(
                    conn,
                    account_id,
                    &sid,
                    &nid,
                    &key,
                    &target_ids,
                    now_ms,
                )?;
            let undo_token = save_undo_bundle(
                conn,
                &UndoBundle {
                    created_at: now_ms,
                    items: vec![snapshot],
                },
                now_ms,
            )?;
            Ok(json!({
                "subjectType": "artwork",
                "subjectKey": key,
                "emojiIds": next_emojis,
                "isKept": is_kept,
                "explicitKeep": explicit_keep,
                "autoEnteredKeep": auto_entered,
                "autoExitedKeep": auto_exited,
                "undoToken": undo_token,
            }))
        }
        _ => {
            let (snapshot, next_emojis) =
                apply_artist_set_internal(conn, &key, &target_ids, now_ms)?;
            let undo_token = save_undo_bundle(
                conn,
                &UndoBundle {
                    created_at: now_ms,
                    items: vec![snapshot],
                },
                now_ms,
            )?;
            Ok(json!({
                "subjectType": "artist",
                "subjectKey": key,
                "emojiIds": next_emojis,
                "isKept": false,
                "explicitKeep": false,
                "autoEnteredKeep": false,
                "autoExitedKeep": false,
                "undoToken": undo_token,
            }))
        }
    }
}

fn read_string_array(params: &Value, key: &str) -> Vec<String> {
    params
        .get(key)
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default()
}

pub fn handle_batch_apply(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let account_id = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
    let subject = ReactionSubject::parse(
        params
            .get("subjectType")
            .or_else(|| params.get("subject"))
            .and_then(Value::as_str)
            .unwrap_or("artwork"),
    )?;
    let subject_keys = read_string_array(params, "subjectKeys");
    let add_ids = read_string_array(params, "addEmojiIds");
    let remove_ids = read_string_array(params, "removeEmojiIds");
    let remove_set: HashSet<&str> = remove_ids.iter().map(String::as_str).collect();
    let repo = SqliteReactionRepository::new(conn);

    let mut snapshots = Vec::new();
    let mut results = Vec::new();
    for raw_key in subject_keys {
        match subject {
            ReactionSubject::Artwork => {
                let (sid, nid) = parse_artwork_canonical_key(&raw_key);
                let canonical = format!("{sid}:{nid}");
                let mut next = repo.list_subject_emoji_ids(ReactionSubject::Artwork, &canonical)?;
                for add in &add_ids {
                    if !next.iter().any(|x| x == add) {
                        next.push(add.clone());
                    }
                }
                next.retain(|x| !remove_set.contains(x.as_str()));
                let (snapshot, final_ids, is_kept, explicit_keep, _, _) =
                    apply_artwork_set_internal(
                        conn, account_id, &sid, &nid, &canonical, &next, now_ms,
                    )?;
                snapshots.push(snapshot);
                results.push(json!({
                    "subjectKey": canonical,
                    "emojiIds": final_ids,
                    "isKept": is_kept,
                    "explicitKeep": explicit_keep,
                }));
            }
            ReactionSubject::Artist => {
                let canonical = resolve_artist_subject_key(conn, &raw_key)?;
                let mut next = repo.list_subject_emoji_ids(ReactionSubject::Artist, &canonical)?;
                for add in &add_ids {
                    if !next.iter().any(|x| x == add) {
                        next.push(add.clone());
                    }
                }
                next.retain(|x| !remove_set.contains(x.as_str()));
                let (snapshot, final_ids) =
                    apply_artist_set_internal(conn, &canonical, &next, now_ms)?;
                snapshots.push(snapshot);
                results.push(json!({
                    "subjectKey": canonical,
                    "emojiIds": final_ids,
                    "isKept": false,
                    "explicitKeep": false,
                }));
            }
        }
    }
    let undo_token = save_undo_bundle(
        conn,
        &UndoBundle {
            created_at: now_ms,
            items: snapshots,
        },
        now_ms,
    )?;
    Ok(json!({
        "subjectType": subject.as_str(),
        "updatedCount": results.len(),
        "items": results,
        "undoToken": undo_token,
    }))
}

pub fn handle_apply_artist_to_works(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let account_id = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
    let raw_artist = params
        .get("artistKey")
        .or_else(|| params.get("subjectKey"))
        .or_else(|| params.get("workspaceId"))
        .or_else(|| params.get("artistId"))
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "artistKey or artistId is required".into(),
        })?;
    let artist_key = resolve_artist_subject_key(conn, raw_artist)?;
    let repo = SqliteReactionRepository::new(conn);
    let explicit_emojis = read_string_array(params, "emojiIds");
    let emoji_ids = if explicit_emojis.is_empty() {
        repo.list_subject_emoji_ids(ReactionSubject::Artist, &artist_key)?
    } else {
        explicit_emojis
    };
    let artwork_keys = read_string_array(params, "artworkKeys");
    let mut snapshots = Vec::new();
    let mut results = Vec::new();
    for raw_art in artwork_keys {
        let (sid, nid) = parse_artwork_canonical_key(&raw_art);
        let canonical = format!("{sid}:{nid}");
        let mut next = repo.list_subject_emoji_ids(ReactionSubject::Artwork, &canonical)?;
        for eid in &emoji_ids {
            if !next.iter().any(|x| x == eid) {
                next.push(eid.clone());
            }
        }
        let (snapshot, final_ids, is_kept, explicit_keep, _, _) =
            apply_artwork_set_internal(conn, account_id, &sid, &nid, &canonical, &next, now_ms)?;
        snapshots.push(snapshot);
        results.push(json!({
            "subjectKey": canonical,
            "emojiIds": final_ids,
            "isKept": is_kept,
            "explicitKeep": explicit_keep,
        }));
    }
    let undo_token = save_undo_bundle(
        conn,
        &UndoBundle {
            created_at: now_ms,
            items: snapshots,
        },
        now_ms,
    )?;
    Ok(json!({
        "artistKey": artist_key,
        "appliedEmojiIds": emoji_ids,
        "updatedCount": results.len(),
        "items": results,
        "undoToken": undo_token,
    }))
}

pub fn handle_undo(conn: &Connection, params: &Value, now_ms: i64) -> Result<Value, PtiloError> {
    let token = params
        .get("undoToken")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "undoToken is required".into(),
        })?;
    ensure_undo_meta_table(conn)?;
    let meta_key = format!("reaction_undo:{token}");
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM freya_storage_meta WHERE key = ?1 LIMIT 1;",
            params![meta_key],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let payload = raw.ok_or_else(|| PtiloError::NotFound {
        message: format!("undo token not found: {token}"),
    })?;
    let bundle: UndoBundle = serde_json::from_str(&payload).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "DELETE FROM freya_storage_meta WHERE key = ?1;",
        params![meta_key],
    )
    .map_err(sql_err)?;

    let repo = SqliteReactionRepository::new(conn);
    let mut restored_items = Vec::new();
    for snap in bundle.items {
        let subject = ReactionSubject::parse(&snap.subject_type)?;
        let current = repo.list_subject_emoji_ids(subject, &snap.subject_key)?;
        let prev_set: HashSet<&str> = snap.previous_emoji_ids.iter().map(String::as_str).collect();
        for cur in &current {
            if !prev_set.contains(cur.as_str()) {
                repo.tombstone_reaction(subject, &snap.subject_key, cur, now_ms)?;
            }
        }
        for prev in &snap.previous_emoji_ids {
            repo.upsert_reaction(subject, &snap.subject_key, prev, now_ms)?;
        }
        if let Some(tenths) = snap.previous_rating_tenths {
            repo.upsert_rating(subject, &snap.subject_key, tenths, now_ms)?;
        } else {
            repo.tombstone_rating(subject, &snap.subject_key, now_ms)?;
        }
        if subject == ReactionSubject::Artwork
            && let (Some(sid), Some(nid)) = (snap.source_id.as_deref(), snap.native_id.as_deref())
        {
            set_keep_row(conn, snap.account_id, sid, nid, snap.previous_kept, now_ms)?;
            repo.upsert_keep_flag(&KeepFlagRow {
                account_id: snap.account_id,
                source_id: sid.to_string(),
                native_id: nid.to_string(),
                explicit_keep: snap.previous_explicit_keep,
                updated_at: now_ms,
                deleted_at: (!snap.previous_kept).then_some(now_ms),
            })?;
        }
        let final_ids = repo.list_subject_emoji_ids(subject, &snap.subject_key)?;
        restored_items.push(json!({
            "subjectType": subject.as_str(),
            "subjectKey": snap.subject_key,
            "emojiIds": final_ids,
            "rating": snap.previous_rating_tenths.map(rating_tenths_to_f64),
            "isKept": snap.previous_kept,
            "explicitKeep": snap.previous_explicit_keep,
        }));
    }
    Ok(json!({
        "restored": true,
        "restoredCount": restored_items.len(),
        "items": restored_items,
    }))
}

pub fn handle_keep_vault_summary(conn: &Connection, params: &Value) -> Result<Value, PtiloError> {
    let account_id = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
    let src_filter = params
        .get("sourceId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty());

    let mut entries: Vec<(String, String, i64)> = Vec::new();
    let mut seen_keys = HashSet::new();
    if has_table(conn, "ptilo_account_keeps") {
        let mut stmt = conn
            .prepare(
                "SELECT sourceId, nativeId, createdAt FROM ptilo_account_keeps \
                 WHERE accountId = ?1 ORDER BY createdAt DESC;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![account_id], |r| {
                Ok((
                    r.get::<_, String>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, i64>(2)?,
                ))
            })
            .map_err(sql_err)?;
        for r in rows {
            let (sid, nid, ts) = r.map_err(sql_err)?;
            let canonical = format!("{sid}:{nid}");
            if seen_keys.insert(canonical) {
                entries.push((sid, nid, ts));
            }
        }
    }
    if account_id == 0 && has_table(conn, "ptilo_keeps") {
        for legacy in SqliteKeepRepository::new(conn).list()? {
            let nid = legacy.artwork_id.to_string();
            let canonical = format!("pixiv:{nid}");
            if seen_keys.insert(canonical) {
                entries.push(("pixiv".to_string(), nid, legacy.created_at));
            }
        }
    }

    let repo = SqliteReactionRepository::new(conn);
    let mut plain_keep_count = 0_usize;
    let mut reacted_keep_count = 0_usize;
    let mut rated_keep_count = 0_usize;
    let mut emoji_counts: BTreeMap<String, usize> = BTreeMap::new();
    let mut items = Vec::new();

    for (sid, nid, ts) in entries {
        if let Some(sf) = src_filter
            && sf != sid
        {
            continue;
        }
        let canonical = format!("{sid}:{nid}");
        let emoji_ids = repo.list_subject_emoji_ids(ReactionSubject::Artwork, &canonical)?;
        let rating_tenths = repo.get_rating(ReactionSubject::Artwork, &canonical)?;
        let (_, explicit_keep) = resolve_keep_state(conn, account_id, &sid, &nid)?;
        if rating_tenths.is_some() {
            rated_keep_count += 1;
        }
        if emoji_ids.is_empty() && rating_tenths.is_none() {
            plain_keep_count += 1;
        } else if !emoji_ids.is_empty() {
            reacted_keep_count += 1;
            for eid in &emoji_ids {
                *emoji_counts.entry(eid.clone()).or_insert(0) += 1;
            }
        }
        items.push(json!({
            "subjectKey": canonical,
            "sourceId": sid,
            "nativeId": nid,
            "explicitKeep": explicit_keep,
            "emojiIds": emoji_ids,
            "rating": rating_tenths.map(rating_tenths_to_f64),
            "createdAt": ts,
        }));
    }

    Ok(json!({
        "accountId": account_id,
        "totalKept": items.len(),
        "plainKeepCount": plain_keep_count,
        "reactedKeepCount": reacted_keep_count,
        "ratedKeepCount": rated_keep_count,
        "emojiCounts": emoji_counts,
        "items": items,
    }))
}

pub fn sync_keep_add(
    conn: &Connection,
    account_id: i64,
    source_id: &str,
    native_id: &str,
    now_ms: i64,
) -> Result<(), PtiloError> {
    set_keep_row(conn, account_id, source_id, native_id, true, now_ms)?;
    SqliteReactionRepository::new(conn).upsert_keep_flag(&KeepFlagRow {
        account_id,
        source_id: source_id.to_string(),
        native_id: native_id.to_string(),
        explicit_keep: true,
        updated_at: now_ms,
        deleted_at: None,
    })
}

pub fn sync_keep_remove(
    conn: &Connection,
    account_id: i64,
    source_id: &str,
    native_id: &str,
    clear_reactions: bool,
    now_ms: i64,
) -> Result<bool, PtiloError> {
    let repo = SqliteReactionRepository::new(conn);
    let canonical = format!("{source_id}:{native_id}");
    if clear_reactions {
        let active = repo.list_subject_emoji_ids(ReactionSubject::Artwork, &canonical)?;
        for eid in active {
            repo.tombstone_reaction(ReactionSubject::Artwork, &canonical, &eid, now_ms)?;
        }
        repo.tombstone_rating(ReactionSubject::Artwork, &canonical, now_ms)?;
    }
    let remaining = repo.list_subject_emoji_ids(ReactionSubject::Artwork, &canonical)?;
    let remaining_rating = repo.get_rating(ReactionSubject::Artwork, &canonical)?;
    if remaining.is_empty() && remaining_rating.is_none() {
        set_keep_row(conn, account_id, source_id, native_id, false, now_ms)?;
        repo.upsert_keep_flag(&KeepFlagRow {
            account_id,
            source_id: source_id.to_string(),
            native_id: native_id.to_string(),
            explicit_keep: false,
            updated_at: now_ms,
            deleted_at: Some(now_ms),
        })?;
        Ok(false)
    } else {
        repo.upsert_keep_flag(&KeepFlagRow {
            account_id,
            source_id: source_id.to_string(),
            native_id: native_id.to_string(),
            explicit_keep: false,
            updated_at: now_ms,
            deleted_at: None,
        })?;
        Ok(true)
    }
}

pub fn sync_keep_toggle(
    conn: &Connection,
    account_id: i64,
    source_id: &str,
    native_id: &str,
    clear_reactions: bool,
    now_ms: i64,
) -> Result<(bool, bool), PtiloError> {
    let (is_kept, explicit_keep) = resolve_keep_state(conn, account_id, source_id, native_id)?;
    let repo = SqliteReactionRepository::new(conn);
    let canonical = format!("{source_id}:{native_id}");
    let active = repo.list_subject_emoji_ids(ReactionSubject::Artwork, &canonical)?;
    let active_rating = repo.get_rating(ReactionSubject::Artwork, &canonical)?;
    if !is_kept {
        sync_keep_add(conn, account_id, source_id, native_id, now_ms)?;
        return Ok((true, true));
    }
    if (active.is_empty() && active_rating.is_none()) || clear_reactions {
        let still_kept = sync_keep_remove(
            conn,
            account_id,
            source_id,
            native_id,
            clear_reactions,
            now_ms,
        )?;
        return Ok((still_kept, false));
    }
    let next_explicit = !explicit_keep;
    repo.upsert_keep_flag(&KeepFlagRow {
        account_id,
        source_id: source_id.to_string(),
        native_id: native_id.to_string(),
        explicit_keep: next_explicit,
        updated_at: now_ms,
        deleted_at: None,
    })?;
    Ok((true, next_explicit))
}

pub fn enrich_keep_items(
    conn: &Connection,
    account_id: i64,
    items: Vec<(String, String, i64)>,
) -> Result<Vec<Value>, PtiloError> {
    let repo = SqliteReactionRepository::new(conn);
    let mut out = Vec::with_capacity(items.len());
    for (sid, nid, ts) in items {
        let canonical = format!("{sid}:{nid}");
        let emoji_ids = repo.list_subject_emoji_ids(ReactionSubject::Artwork, &canonical)?;
        let rating = repo
            .get_rating(ReactionSubject::Artwork, &canonical)?
            .map(rating_tenths_to_f64);
        let (_, explicit_keep) = resolve_keep_state(conn, account_id, &sid, &nid)?;
        out.push(json!({
            "accountId": account_id,
            "sourceId": sid,
            "nativeId": nid,
            "canonicalKey": canonical,
            "createdAt": ts,
            "explicitKeep": explicit_keep,
            "emojiIds": emoji_ids,
            "rating": rating,
        }));
    }
    Ok(out)
}

pub fn consolidate_artist_reactions_for_identity(
    conn: &Connection,
    canonical_id: &str,
    candidate_keys: &[String],
    now_ms: i64,
) -> Result<usize, PtiloError> {
    if !has_table(conn, "ptilo_reactions") {
        return Ok(0);
    }
    let target = format!("identity:{}", canonical_id.trim());
    let mut normalized_candidates = Vec::new();
    for raw in candidate_keys {
        let trimmed = raw.trim();
        if trimmed.is_empty() || trimmed == target {
            continue;
        }
        normalized_candidates.push(trimmed.to_string());
    }
    if normalized_candidates.is_empty() {
        return Ok(0);
    }
    let repo = SqliteReactionRepository::new(conn);
    let merged_emojis = repo.merge_subject_keys(
        ReactionSubject::Artist,
        &normalized_candidates,
        &target,
        now_ms,
    )?;
    let merged_ratings = repo.merge_rating_subject_keys(
        ReactionSubject::Artist,
        &normalized_candidates,
        &target,
        now_ms,
    )?;
    Ok(merged_emojis + merged_ratings)
}
