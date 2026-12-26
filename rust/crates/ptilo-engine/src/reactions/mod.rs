pub mod keep_unification;
pub mod rating;
#[cfg(test)]
mod tests;

use std::sync::atomic::{AtomicU64, Ordering};

use ptilo_contracts::PtiloError;
use ptilo_storage::{
    ReactionEmojiRow, ReactionSubject, SavedViewRow, SqliteReactionRepository,
    rating_tenths_to_f64,
};
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

pub(crate) use keep_unification::set_keep_row;
pub use keep_unification::{
    consolidate_artist_reactions_for_identity, enrich_keep_items, handle_apply_artist_to_works,
    handle_batch_apply, handle_keep_vault_summary, handle_set, handle_toggle, handle_undo,
    resolve_keep_state, sync_keep_add, sync_keep_remove, sync_keep_toggle,
};

static ID_SEQ: AtomicU64 = AtomicU64::new(1);

fn next_uid(prefix: &str, now_ms: i64) -> String {
    let seq = ID_SEQ.fetch_add(1, Ordering::Relaxed);
    format!("{prefix}:{now_ms}_{seq}")
}

pub fn emoji_to_json(row: &ReactionEmojiRow) -> Value {
    json!({
        "emojiId": row.emoji_id,
        "glyph": row.glyph,
        "imageRef": row.image_ref,
        "label": row.label,
        "groupKey": row.group_key,
        "builtin": row.builtin,
        "sortOrder": row.sort_order,
        "equivalentTag": row.equivalent_tag,
        "updatedAt": row.updated_at,
        "deletedAt": row.deleted_at,
    })
}

pub fn saved_view_to_json(row: &SavedViewRow) -> Value {
    json!({
        "viewId": row.view_id,
        "name": row.name,
        "filterJson": row.filter_json,
        "sortOrder": row.sort_order,
        "createdAt": row.created_at,
        "updatedAt": row.updated_at,
        "deletedAt": row.deleted_at,
    })
}

pub fn parse_artwork_canonical_key(raw: &str) -> (String, String) {
    let trimmed = raw.trim();
    if let Some((sid, nid)) = trimmed.split_once(':') {
        let s = sid.trim();
        let n = nid.trim();
        if !s.is_empty() && !n.is_empty() {
            return (s.to_ascii_lowercase(), n.to_string());
        }
    }
    ("pixiv".to_string(), trimmed.to_string())
}

pub fn normalize_artwork_key(params: &Value) -> Result<(String, String, String), PtiloError> {
    if let Some(subject_key) = params
        .get("subjectKey")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        if subject_key.contains(':') && params.get("sourceId").is_none() {
            let (sid, nid) = parse_artwork_canonical_key(subject_key);
            return Ok((format!("{sid}:{nid}"), sid, nid));
        }
        let sid = params
            .get("sourceId")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or("pixiv")
            .to_ascii_lowercase();
        let (_, fallback_nid) = parse_artwork_canonical_key(subject_key);
        let nid = params
            .get("nativeId")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or(&fallback_nid)
            .to_string();
        return Ok((format!("{sid}:{nid}"), sid, nid));
    }
    let sid = params
        .get("sourceId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("pixiv")
        .to_ascii_lowercase();
    let nid = params
        .get("nativeId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
        .or_else(|| {
            params
                .get("artworkId")
                .and_then(Value::as_i64)
                .map(|v| v.to_string())
        })
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing subjectKey, nativeId, or artworkId".into(),
        })?;
    Ok((format!("{sid}:{nid}"), sid, nid))
}

pub(crate) fn has_table(conn: &Connection, table_name: &str) -> bool {
    conn.query_row(
        "SELECT EXISTS(SELECT 1 FROM sqlite_master WHERE type='table' AND name=?1);",
        params![table_name],
        |r| r.get::<_, i64>(0),
    )
    .map(|v| v != 0)
    .unwrap_or(false)
}

fn parse_handle_key_fallback(raw: &str) -> Option<crate::artist_identity::SourceHandle> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    if let Ok(parsed) = crate::artist_identity::parse_workspace_id(trimmed) {
        return Some(parsed);
    }
    let parts: Vec<&str> = trimmed.split(':').collect();
    if parts.len() == 3 && parts[1].eq_ignore_ascii_case("tag") && !parts[2].is_empty() {
        return Some(crate::artist_identity::SourceHandle {
            engine: parts[0].to_ascii_lowercase(),
            kind: crate::artist_identity::HandleKind::Tag,
            native_id: parts[2].to_string(),
            service: None,
            confidence: 1.0,
            link_origin: crate::artist_identity::LinkOrigin::Primary,
        });
    }
    if parts.len() == 3
        && crate::artist_identity::PAWCHIVE_FAMILY.contains(&parts[0].to_ascii_lowercase().as_str())
        && !parts[1].is_empty()
        && !parts[2].is_empty()
    {
        return Some(crate::artist_identity::SourceHandle {
            engine: parts[0].to_ascii_lowercase(),
            kind: crate::artist_identity::HandleKind::Creator,
            native_id: parts[2].to_string(),
            service: Some(parts[1].to_ascii_lowercase()),
            confidence: 1.0,
            link_origin: crate::artist_identity::LinkOrigin::Primary,
        });
    }
    if parts.len() == 2 && !parts[0].is_empty() && !parts[1].is_empty() {
        let engine = parts[0].to_ascii_lowercase();
        let kind = if engine == "pixiv" || engine == "fanbox" {
            crate::artist_identity::HandleKind::User
        } else {
            crate::artist_identity::HandleKind::Tag
        };
        return Some(crate::artist_identity::SourceHandle {
            engine,
            kind,
            native_id: parts[1].to_string(),
            service: None,
            confidence: 1.0,
            link_origin: crate::artist_identity::LinkOrigin::Primary,
        });
    }
    None
}

/// Resolves an artist key/workspaceId/handle into the canonical reaction subject key:
/// - `identity:<identity_id>` when linked in `ptilo_artist_identities` / `ptilo_artist_platform_ids`
/// - `SourceHandle::key()` when unlinked
pub fn resolve_artist_subject_key(conn: &Connection, raw: &str) -> Result<String, PtiloError> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "artist subjectKey cannot be empty".into(),
        });
    }
    if trimmed.starts_with("identity:") {
        return Ok(trimmed.to_string());
    }
    let handle = parse_handle_key_fallback(trimmed);
    if has_table(conn, "ptilo_artist_platform_ids") {
        if let Some(ref h) = handle {
            if let Ok(Some(rec)) = crate::artist_identity::store::lookup_identity_by_platform(
                conn,
                &h.engine,
                h.service.as_deref().unwrap_or(""),
                &h.native_id,
            ) {
                return Ok(format!("identity:{}", rec.identity_id));
            }
        }
        if let Ok(Some(rec)) =
            crate::artist_identity::store::lookup_identity_by_workspace_id(conn, trimmed)
        {
            return Ok(format!("identity:{}", rec.identity_id));
        }
    }
    if let Some(h) = handle {
        return Ok(h.key());
    }
    Ok(trimmed.to_string())
}

pub fn resolve_subject_and_key(
    conn: &Connection,
    params: &Value,
) -> Result<(ReactionSubject, String, Option<(String, String)>), PtiloError> {
    let raw_subject = params
        .get("subjectType")
        .or_else(|| params.get("subject"))
        .and_then(Value::as_str)
        .unwrap_or("artwork");
    let subject = ReactionSubject::parse(raw_subject)?;
    match subject {
        ReactionSubject::Artwork => {
            let (key, sid, nid) = normalize_artwork_key(params)?;
            Ok((ReactionSubject::Artwork, key, Some((sid, nid))))
        }
        ReactionSubject::Artist => {
            let raw = params
                .get("subjectKey")
                .or_else(|| params.get("workspaceId"))
                .or_else(|| params.get("artistId"))
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing artist subjectKey or artistId".into(),
                })?;
            let resolved = resolve_artist_subject_key(conn, raw)?;
            Ok((ReactionSubject::Artist, resolved, None))
        }
    }
}

pub fn try_dispatch_reactions(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let repo = SqliteReactionRepository::new(conn);
    let out = match method {
        "reactions.catalog.list" => {
            let include_deleted = params
                .get("includeDeleted")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let items: Vec<Value> = repo
                .list_emojis(include_deleted)?
                .iter()
                .map(emoji_to_json)
                .collect();
            json!({
                "ok": true,
                "data": {
                    "items": items,
                    "groups": ["favorite", "style", "composition", "color", "mood", "use", "other"],
                }
            })
        }
        "reactions.emoji.upsert" => {
            let raw_id = params
                .get("emojiId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty());
            let emoji_id = raw_id
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| next_uid("custom", now_ms));
            let existing = repo.get_emoji(&emoji_id)?;
            let is_builtin = existing.as_ref().is_some_and(|e| e.builtin);
            let next_order = params
                .get("sortOrder")
                .and_then(Value::as_i64)
                .or_else(|| existing.as_ref().map(|e| e.sort_order))
                .unwrap_or_else(|| repo.list_emojis(true).map(|v| v.len() as i64).unwrap_or(12));
            let glyph = params
                .get("glyph")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .or_else(|| existing.as_ref().map(|e| e.glyph.clone()))
                .unwrap_or_default();
            let image_ref = params
                .get("imageRef")
                .and_then(Value::as_str)
                .map(str::trim)
                .map(ToOwned::to_owned)
                .or_else(|| existing.as_ref().map(|e| e.image_ref.clone()))
                .unwrap_or_default();
            let label = params
                .get("label")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .or_else(|| existing.as_ref().map(|e| e.label.clone()))
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "label is required".into(),
                })?;
            let group_key = params
                .get("groupKey")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .or_else(|| existing.as_ref().map(|e| e.group_key.clone()))
                .unwrap_or_else(|| "other".to_string());
            let equivalent_tag = if params.get("equivalentTag").is_some() {
                params
                    .get("equivalentTag")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(ToOwned::to_owned)
            } else {
                existing.as_ref().and_then(|e| e.equivalent_tag.clone())
            };
            let row = ReactionEmojiRow {
                emoji_id: emoji_id.clone(),
                glyph,
                image_ref,
                label,
                group_key,
                builtin: is_builtin,
                sort_order: next_order,
                equivalent_tag,
                updated_at: now_ms,
                deleted_at: None,
            };
            repo.upsert_emoji(&row)?;
            let saved = repo.get_emoji(&emoji_id)?.unwrap_or(row);
            json!({ "ok": true, "data": { "emoji": emoji_to_json(&saved) } })
        }
        "reactions.emoji.delete" => {
            let emoji_id = params
                .get("emojiId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "emojiId is required".into(),
                })?;
            let deleted = repo.delete_custom_emoji(emoji_id, now_ms)?;
            json!({ "ok": true, "data": { "emojiId": emoji_id, "deleted": deleted } })
        }
        "reactions.emoji.reorder" => {
            let ids: Vec<String> = params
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
            repo.reorder_emojis(&ids, now_ms)?;
            let items: Vec<Value> = repo.list_emojis(false)?.iter().map(emoji_to_json).collect();
            json!({ "ok": true, "data": { "items": items } })
        }
        "reactions.get" => {
            let account_id = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let (subject, key, art_parts) = resolve_subject_and_key(conn, params)?;
            let emoji_ids = repo.list_subject_emoji_ids(subject, &key)?;
            let rating = repo.get_rating(subject, &key)?.map(rating_tenths_to_f64);
            let (is_kept, explicit_keep) = if let Some((sid, nid)) = art_parts {
                resolve_keep_state(conn, account_id, &sid, &nid)?
            } else {
                (false, false)
            };
            json!({
                "ok": true,
                "data": {
                    "subjectType": subject.as_str(),
                    "subjectKey": key,
                    "emojiIds": emoji_ids,
                    "rating": rating,
                    "isKept": is_kept,
                    "explicitKeep": explicit_keep,
                }
            })
        }
        "reactions.batch_get" => {
            let account_id = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let subject = ReactionSubject::parse(
                params
                    .get("subjectType")
                    .or_else(|| params.get("subject"))
                    .and_then(Value::as_str)
                    .unwrap_or("artwork"),
            )?;
            let raw_keys: Vec<String> = params
                .get("subjectKeys")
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
            let mut resolved_map = serde_json::Map::new();
            let mut keep_map = serde_json::Map::new();
            let mut ratings_map = serde_json::Map::new();
            for raw in raw_keys {
                let key = match subject {
                    ReactionSubject::Artwork => {
                        let (sid, nid) = parse_artwork_canonical_key(&raw);
                        let canonical = format!("{sid}:{nid}");
                        let (is_kept, explicit_keep) =
                            resolve_keep_state(conn, account_id, &sid, &nid)?;
                        keep_map.insert(
                            raw.clone(),
                            json!({ "subjectKey": canonical, "isKept": is_kept, "explicitKeep": explicit_keep }),
                        );
                        canonical
                    }
                    ReactionSubject::Artist => resolve_artist_subject_key(conn, &raw)?,
                };
                let ids = repo.list_subject_emoji_ids(subject, &key)?;
                resolved_map.insert(raw.clone(), json!(ids));
                if let Some(tenths) = repo.get_rating(subject, &key)? {
                    ratings_map.insert(raw, json!(rating_tenths_to_f64(tenths)));
                }
            }
            json!({
                "ok": true,
                "data": {
                    "subjectType": subject.as_str(),
                    "items": resolved_map,
                    "keepFlags": keep_map,
                    "ratings": ratings_map,
                }
            })
        }
        "reactions.toggle" => json!({ "ok": true, "data": handle_toggle(conn, params, now_ms)? }),
        "reactions.set" => json!({ "ok": true, "data": handle_set(conn, params, now_ms)? }),
        "reactions.rating.set" => {
            json!({ "ok": true, "data": rating::handle_set_rating(conn, params, now_ms)? })
        }
        "reactions.batch_apply" => {
            json!({ "ok": true, "data": handle_batch_apply(conn, params, now_ms)? })
        }
        "reactions.apply_artist_to_works" => {
            json!({ "ok": true, "data": handle_apply_artist_to_works(conn, params, now_ms)? })
        }
        "reactions.undo" => json!({ "ok": true, "data": handle_undo(conn, params, now_ms)? }),
        "reactions.recent.list" => {
            let subject = ReactionSubject::parse(
                params
                    .get("subjectType")
                    .or_else(|| params.get("subject"))
                    .and_then(Value::as_str)
                    .unwrap_or("artwork"),
            )?;
            let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(12) as usize;
            let emoji_ids = repo.list_recent(subject, limit)?;
            json!({
                "ok": true,
                "data": {
                    "subjectType": subject.as_str(),
                    "emojiIds": emoji_ids,
                }
            })
        }
        "reactions.keep_vault.summary" => {
            json!({ "ok": true, "data": handle_keep_vault_summary(conn, params)? })
        }
        "saved_views.list" => {
            let include_deleted = params
                .get("includeDeleted")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let items: Vec<Value> = repo
                .list_saved_views(include_deleted)?
                .iter()
                .map(saved_view_to_json)
                .collect();
            json!({ "ok": true, "data": { "items": items } })
        }
        "saved_views.upsert" => {
            let view_id = params
                .get("viewId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| next_uid("view", now_ms));
            let name = params
                .get("name")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "view name is required".into(),
                })?
                .to_string();
            let filter_json = params
                .get("filterJson")
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| "{}".to_string());
            let sort_order = params.get("sortOrder").and_then(Value::as_i64).unwrap_or(0);
            let existing_created_at: Option<i64> = conn
                .query_row(
                    "SELECT createdAt FROM ptilo_saved_views WHERE viewId = ?1 LIMIT 1;",
                    params![view_id],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
            let row = SavedViewRow {
                view_id: view_id.clone(),
                name,
                filter_json,
                sort_order,
                created_at: existing_created_at.unwrap_or(now_ms),
                updated_at: now_ms,
                deleted_at: None,
            };
            repo.upsert_saved_view(&row)?;
            json!({ "ok": true, "data": { "view": saved_view_to_json(&row) } })
        }
        "saved_views.delete" => {
            let view_id = params
                .get("viewId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "viewId is required".into(),
                })?;
            let deleted = repo.tombstone_saved_view(view_id, now_ms)?;
            json!({ "ok": true, "data": { "viewId": view_id, "deleted": deleted } })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
