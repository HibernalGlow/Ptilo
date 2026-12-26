use ptilo_contracts::PtiloError;
use ptilo_storage::{
    KeepFlagRow, ReactionSubject, SqliteReactionRepository, clamp_rating_to_tenths,
    rating_tenths_to_f64,
};
use rusqlite::Connection;
use serde_json::{Value, json};

use super::keep_unification::{
    UndoBundle, UndoSubjectSnapshot, resolve_keep_state, save_undo_bundle, set_keep_row,
};
use super::resolve_subject_and_key;

pub fn handle_set_rating(
    conn: &Connection,
    params: &Value,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let account_id = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
    let next_tenths: Option<i64> = match params.get("rating") {
        None | Some(Value::Null) => None,
        Some(v) => {
            let raw = v.as_f64().ok_or_else(|| PtiloError::InvalidArgument {
                message: "rating must be a number or null".into(),
            })?;
            Some(clamp_rating_to_tenths(raw)?)
        }
    };

    let (subject, key, art_parts) = resolve_subject_and_key(conn, params)?;
    let repo = SqliteReactionRepository::new(conn);
    let prev_tenths = repo.get_rating(subject, &key)?;

    match (subject, art_parts) {
        (ReactionSubject::Artwork, Some((sid, nid))) => {
            let prev_emojis = repo.list_subject_emoji_ids(ReactionSubject::Artwork, &key)?;
            let (prev_kept, prev_explicit) =
                resolve_keep_state(conn, account_id, &sid, &nid)?;

            let mut auto_entered_keep = false;
            let mut auto_exited_keep = false;
            let (next_kept, next_explicit) = if let Some(tenths) = next_tenths {
                repo.upsert_rating(ReactionSubject::Artwork, &key, tenths, now_ms)?;
                if !prev_kept {
                    set_keep_row(conn, account_id, &sid, &nid, true, now_ms)?;
                    repo.upsert_keep_flag(&KeepFlagRow {
                        account_id,
                        source_id: sid.clone(),
                        native_id: nid.clone(),
                        explicit_keep: false,
                        updated_at: now_ms,
                        deleted_at: None,
                    })?;
                    auto_entered_keep = true;
                    (true, false)
                } else {
                    if repo.get_keep_flag(account_id, &sid, &nid)?.is_none() {
                        repo.upsert_keep_flag(&KeepFlagRow {
                            account_id,
                            source_id: sid.clone(),
                            native_id: nid.clone(),
                            explicit_keep: prev_explicit,
                            updated_at: now_ms,
                            deleted_at: None,
                        })?;
                    }
                    (true, prev_explicit)
                }
            } else {
                repo.tombstone_rating(ReactionSubject::Artwork, &key, now_ms)?;
                if prev_kept && !prev_explicit && prev_emojis.is_empty() {
                    set_keep_row(conn, account_id, &sid, &nid, false, now_ms)?;
                    repo.upsert_keep_flag(&KeepFlagRow {
                        account_id,
                        source_id: sid.clone(),
                        native_id: nid.clone(),
                        explicit_keep: false,
                        updated_at: now_ms,
                        deleted_at: Some(now_ms),
                    })?;
                    auto_exited_keep = true;
                    (false, false)
                } else {
                    (prev_kept, prev_explicit)
                }
            };

            let undo_token = save_undo_bundle(
                conn,
                &UndoBundle {
                    created_at: now_ms,
                    items: vec![UndoSubjectSnapshot {
                        subject_type: "artwork".into(),
                        subject_key: key.clone(),
                        previous_emoji_ids: prev_emojis.clone(),
                        previous_rating_tenths: prev_tenths,
                        account_id,
                        source_id: Some(sid),
                        native_id: Some(nid),
                        previous_kept: prev_kept,
                        previous_explicit_keep: prev_explicit,
                    }],
                },
                now_ms,
            )?;

            Ok(json!({
                "subjectType": "artwork",
                "subjectKey": key,
                "rating": next_tenths.map(rating_tenths_to_f64),
                "emojiIds": prev_emojis,
                "isKept": next_kept,
                "explicitKeep": next_explicit,
                "autoEnteredKeep": auto_entered_keep,
                "autoExitedKeep": auto_exited_keep,
                "undoToken": undo_token,
            }))
        }
        _ => {
            let emojis = repo.list_subject_emoji_ids(ReactionSubject::Artist, &key)?;
            if let Some(tenths) = next_tenths {
                repo.upsert_rating(ReactionSubject::Artist, &key, tenths, now_ms)?;
            } else {
                repo.tombstone_rating(ReactionSubject::Artist, &key, now_ms)?;
            }
            let undo_token = save_undo_bundle(
                conn,
                &UndoBundle {
                    created_at: now_ms,
                    items: vec![UndoSubjectSnapshot {
                        subject_type: "artist".into(),
                        subject_key: key.clone(),
                        previous_emoji_ids: emojis.clone(),
                        previous_rating_tenths: prev_tenths,
                        account_id: 0,
                        source_id: None,
                        native_id: None,
                        previous_kept: false,
                        previous_explicit_keep: false,
                    }],
                },
                now_ms,
            )?;
            Ok(json!({
                "subjectType": "artist",
                "subjectKey": key,
                "rating": next_tenths.map(rating_tenths_to_f64),
                "emojiIds": emojis,
                "isKept": false,
                "explicitKeep": false,
                "autoEnteredKeep": false,
                "autoExitedKeep": false,
                "undoToken": undo_token,
            }))
        }
    }
}
