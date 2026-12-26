use std::collections::{BTreeMap, BTreeSet};

use ptilo_contracts::PtiloError;
use ptilo_storage::{
    KeepFlagRow, ReactionEmojiRow, ReactionRatingRow, ReactionRow, ReactionSubject, SavedViewRow,
    SqliteReactionRepository, ensure_reactions_schema_and_seed,
};
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

use crate::reactions::{has_table, parse_artwork_canonical_key, set_keep_row};

pub fn load_emoji_reactions_value(conn: &Connection) -> Result<Value, PtiloError> {
    if !has_table(conn, "ptilo_reactions") {
        return Ok(json!({
            "emojis": [],
            "reactions": [],
            "ratings": [],
            "keepFlags": [],
            "savedViews": [],
        }));
    }
    let repo = SqliteReactionRepository::new(conn);
    let emojis: Vec<ReactionEmojiRow> = repo
        .list_emojis(true)?
        .into_iter()
        .filter(|row| !(row.builtin && row.updated_at == 0 && row.deleted_at.is_none()))
        .collect();
    let reactions = repo.list_all_reactions(true)?;
    let ratings = if has_table(conn, "ptilo_reaction_ratings") {
        repo.list_all_ratings(true)?
    } else {
        Vec::new()
    };
    let keep_flags = repo.list_keep_flags(true)?;
    let saved_views = repo.list_saved_views(true)?;
    Ok(json!({
        "emojis": emojis,
        "reactions": reactions,
        "ratings": ratings,
        "keepFlags": keep_flags,
        "savedViews": saved_views,
    }))
}

pub fn restore_emoji_reactions(
    conn: &Connection,
    value: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(obj) = value.as_object() else {
        return Ok(0);
    };
    ensure_reactions_schema_and_seed(conn, 0)?;
    let repo = SqliteReactionRepository::new(conn);
    let mut restored = 0usize;

    if let Some(arr) = obj.get("emojis").and_then(Value::as_array) {
        for raw in arr {
            let Ok(mut row) = serde_json::from_value::<ReactionEmojiRow>(raw.clone()) else {
                continue;
            };
            if row.emoji_id.trim().is_empty() || row.label.trim().is_empty() {
                continue;
            }
            let existing = repo.get_emoji(&row.emoji_id)?;
            if let Some(cur) = &existing
                && cur.updated_at > row.updated_at
            {
                continue;
            }
            if existing.as_ref().is_some_and(|e| e.builtin) || row.builtin {
                row.builtin = true;
                row.deleted_at = None;
            }
            repo.upsert_emoji(&row)?;
            restored += 1;
        }
    }

    let mut active_artwork_reactions: Vec<ReactionRow> = Vec::new();
    if let Some(arr) = obj.get("reactions").and_then(Value::as_array) {
        for raw in arr {
            let Ok(row) = serde_json::from_value::<ReactionRow>(raw.clone()) else {
                continue;
            };
            if row.subject_key.trim().is_empty() || row.emoji_id.trim().is_empty() {
                continue;
            }
            let existing_ts: Option<i64> = conn
                .query_row(
                    "SELECT updatedAt FROM ptilo_reactions \
                     WHERE subjectType = ?1 AND subjectKey = ?2 AND emojiId = ?3 LIMIT 1;",
                    params![row.subject_type.as_str(), row.subject_key, row.emoji_id],
                    |r| r.get(0),
                )
                .optional()
                .map_err(super::sql_err)?;
            if existing_ts.is_some_and(|ts| ts > row.updated_at) {
                continue;
            }
            repo.upsert_reaction_row(&row)?;
            restored += 1;
            if row.subject_type == ReactionSubject::Artwork && row.deleted_at.is_none() {
                active_artwork_reactions.push(row);
            }
        }
    }

    let mut active_artwork_ratings: Vec<ReactionRatingRow> = Vec::new();
    if let Some(arr) = obj.get("ratings").and_then(Value::as_array) {
        for raw in arr {
            let Ok(row) = serde_json::from_value::<ReactionRatingRow>(raw.clone()) else {
                continue;
            };
            if row.subject_key.trim().is_empty() {
                continue;
            }
            if let Some(cur) = repo.get_rating_row(row.subject_type, &row.subject_key)?
                && cur.updated_at > row.updated_at
            {
                continue;
            }
            repo.upsert_rating_row(&row)?;
            restored += 1;
            if row.subject_type == ReactionSubject::Artwork && row.deleted_at.is_none() {
                active_artwork_ratings.push(row);
            }
        }
    }

    if let Some(arr) = obj.get("keepFlags").and_then(Value::as_array) {
        for raw in arr {
            let Ok(row) = serde_json::from_value::<KeepFlagRow>(raw.clone()) else {
                continue;
            };
            if row.native_id.trim().is_empty() {
                continue;
            }
            let existing = repo.get_keep_flag(row.account_id, &row.source_id, &row.native_id)?;
            if let Some(cur) = &existing
                && cur.updated_at > row.updated_at
            {
                continue;
            }
            repo.upsert_keep_flag(&row)?;
            restored += 1;
            let canonical = format!("{}:{}", row.source_id, row.native_id);
            let ts = row.updated_at.max(now_ms);
            if row.deleted_at.is_none() {
                set_keep_row(
                    conn,
                    row.account_id,
                    &row.source_id,
                    &row.native_id,
                    true,
                    ts,
                )?;
            } else {
                let has_active_art = !repo
                    .list_subject_emoji_ids(ReactionSubject::Artwork, &canonical)?
                    .is_empty();
                let has_active_rating = repo
                    .get_rating(ReactionSubject::Artwork, &canonical)?
                    .is_some();
                if !has_active_art && !has_active_rating {
                    set_keep_row(
                        conn,
                        row.account_id,
                        &row.source_id,
                        &row.native_id,
                        false,
                        ts,
                    )?;
                }
            }
        }
    }

    for art_row in active_artwork_reactions {
        let (sid, nid) = parse_artwork_canonical_key(&art_row.subject_key);
        if nid.is_empty() {
            continue;
        }
        let flag = repo.get_keep_flag(0, &sid, &nid)?;
        let should_enter = match flag {
            None => true,
            Some(f) if f.deleted_at.is_none() => {
                set_keep_row(conn, 0, &sid, &nid, true, art_row.updated_at.max(now_ms))?;
                false
            }
            Some(f) => art_row.updated_at >= f.updated_at,
        };
        if should_enter {
            let ts = art_row.updated_at.max(now_ms);
            set_keep_row(conn, 0, &sid, &nid, true, ts)?;
            repo.upsert_keep_flag(&KeepFlagRow {
                account_id: 0,
                source_id: sid,
                native_id: nid,
                explicit_keep: false,
                updated_at: ts,
                deleted_at: None,
            })?;
        }
    }

    for rating_row in active_artwork_ratings {
        let (sid, nid) = parse_artwork_canonical_key(&rating_row.subject_key);
        if nid.is_empty() {
            continue;
        }
        let flag = repo.get_keep_flag(0, &sid, &nid)?;
        let should_enter = match flag {
            None => true,
            Some(f) if f.deleted_at.is_none() => {
                set_keep_row(conn, 0, &sid, &nid, true, rating_row.updated_at.max(now_ms))?;
                false
            }
            Some(f) => rating_row.updated_at >= f.updated_at,
        };
        if should_enter {
            let ts = rating_row.updated_at.max(now_ms);
            set_keep_row(conn, 0, &sid, &nid, true, ts)?;
            repo.upsert_keep_flag(&KeepFlagRow {
                account_id: 0,
                source_id: sid,
                native_id: nid,
                explicit_keep: false,
                updated_at: ts,
                deleted_at: None,
            })?;
        }
    }

    if let Some(arr) = obj.get("savedViews").and_then(Value::as_array) {
        for raw in arr {
            let Ok(row) = serde_json::from_value::<SavedViewRow>(raw.clone()) else {
                continue;
            };
            if row.view_id.trim().is_empty() || row.name.trim().is_empty() {
                continue;
            }
            let existing_ts: Option<i64> = conn
                .query_row(
                    "SELECT updatedAt FROM ptilo_saved_views WHERE viewId = ?1 LIMIT 1;",
                    params![row.view_id],
                    |r| r.get(0),
                )
                .optional()
                .map_err(super::sql_err)?;
            if existing_ts.is_some_and(|ts| ts > row.updated_at) {
                continue;
            }
            repo.upsert_saved_view(&row)?;
            restored += 1;
        }
    }

    Ok(restored)
}

pub fn merge_emoji_reactions_three_way(
    _base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    if local.is_none() && remote.is_none() {
        return (None, 0, 0, 0);
    }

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

    let (emojis, lc1, rc1, c1) = merge_rows("emojis", &|v| {
        v.get("emojiId")
            .and_then(Value::as_str)
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty())
    });
    let (reactions, lc2, rc2, c2) = merge_rows("reactions", &|v| {
        let st = v.get("subjectType").and_then(Value::as_str)?.trim();
        let sk = v.get("subjectKey").and_then(Value::as_str)?.trim();
        let eid = v.get("emojiId").and_then(Value::as_str)?.trim();
        if st.is_empty() || sk.is_empty() || eid.is_empty() {
            return None;
        }
        Some(format!("{st}\x1f{sk}\x1f{eid}"))
    });
    let (ratings, lc_r, rc_r, c_r) = merge_rows("ratings", &|v| {
        let st = v.get("subjectType").and_then(Value::as_str)?.trim();
        let sk = v.get("subjectKey").and_then(Value::as_str)?.trim();
        if st.is_empty() || sk.is_empty() {
            return None;
        }
        Some(format!("{st}\x1f{sk}"))
    });
    let (keep_flags, lc3, rc3, c3) = merge_rows("keepFlags", &|v| {
        let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let src = v.get("sourceId").and_then(Value::as_str)?.trim();
        let nid = v.get("nativeId").and_then(Value::as_str)?.trim();
        if src.is_empty() || nid.is_empty() {
            return None;
        }
        Some(format!("{aid}\x1f{src}\x1f{nid}"))
    });
    let (saved_views, lc4, rc4, c4) = merge_rows("savedViews", &|v| {
        v.get("viewId")
            .and_then(Value::as_str)
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty())
    });

    (
        Some(json!({
            "emojis": emojis,
            "reactions": reactions,
            "ratings": ratings,
            "keepFlags": keep_flags,
            "savedViews": saved_views,
        })),
        lc1 + lc2 + lc_r + lc3 + lc4,
        rc1 + rc2 + rc_r + rc3 + rc4,
        c1 + c2 + c_r + c3 + c4,
    )
}
