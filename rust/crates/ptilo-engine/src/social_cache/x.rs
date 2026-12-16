//! X (Twitter) structured cache: deduplicated posts (+ FTS5), users, timeline batches, and DMs.

use ptilo_contracts::PtiloError;
use rusqlite::{OptionalExtension, params};
use serde_json::{Value, json};

use super::{SocialCacheStore, build_fts_query, now_ms, sanitize_account_id, sql_err};

const MAX_TIMELINE_BATCHES_PER_FEED: i64 = 40;

impl SocialCacheStore {
    /// Records a timeline page (posts + extracted authors + ordered batch entries) atomically.
    pub fn x_record_timeline_page(
        &self,
        account_id: Option<&str>,
        feed_key: &str,
        items: &[Value],
        next_cursor: Option<&str>,
    ) -> Result<usize, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let feed = feed_key.trim();
        if feed.is_empty() || items.is_empty() {
            return Ok(0);
        }
        let ts = now_ms();
        let mut conn = self.lock_conn()?;
        let tx = conn.transaction().map_err(sql_err)?;
        let batch_id: i64 = tx
            .query_row(
                "SELECT COALESCE(MAX(batch_id), 0) + 1 FROM x_timeline_entries \
                 WHERE account_id = ?1 AND feed_key = ?2;",
                params![acct, feed],
                |r| r.get(0),
            )
            .map_err(sql_err)?;

        let mut recorded = 0usize;
        for (idx, item) in items.iter().enumerate() {
            let Some(post_id) = extract_post_id(item) else {
                continue;
            };
            upsert_post_in_tx(&tx, acct, &post_id, item, ts)?;
            if let Some((uid, handle, display_name, user_json)) = extract_author_user(item) {
                upsert_user_in_tx(&tx, acct, &uid, &handle, &display_name, &user_json, ts)?;
            }
            tx.execute(
                "INSERT OR REPLACE INTO x_timeline_entries (
                    account_id, feed_key, batch_id, sort_index, post_id, next_cursor, fetched_at_ms
                 ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7);",
                params![acct, feed, batch_id, idx as i64, post_id, next_cursor, ts],
            )
            .map_err(sql_err)?;
            recorded += 1;
        }

        // Keep at most MAX_TIMELINE_BATCHES_PER_FEED batches per feed_key to bound growth.
        let cutoff = batch_id - MAX_TIMELINE_BATCHES_PER_FEED;
        if cutoff > 0 {
            let _ = tx.execute(
                "DELETE FROM x_timeline_entries \
                 WHERE account_id = ?1 AND feed_key = ?2 AND batch_id <= ?3;",
                params![acct, feed, cutoff],
            );
        }
        tx.commit().map_err(sql_err)?;
        Ok(recorded)
    }

    /// Upserts one or more X posts directly (e.g. `x.postDetail`).
    pub fn x_upsert_posts(
        &self,
        account_id: Option<&str>,
        items: &[Value],
    ) -> Result<usize, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let ts = now_ms();
        let mut conn = self.lock_conn()?;
        let tx = conn.transaction().map_err(sql_err)?;
        let mut count = 0usize;
        for item in items {
            let Some(post_id) = extract_post_id(item) else {
                continue;
            };
            upsert_post_in_tx(&tx, acct, &post_id, item, ts)?;
            if let Some((uid, handle, display_name, user_json)) = extract_author_user(item) {
                upsert_user_in_tx(&tx, acct, &uid, &handle, &display_name, &user_json, ts)?;
            }
            count += 1;
        }
        tx.commit().map_err(sql_err)?;
        Ok(count)
    }

    pub fn x_get_post(
        &self,
        account_id: Option<&str>,
        post_id: &str,
    ) -> Result<Option<Value>, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let conn = self.lock_conn()?;
        let raw: Option<String> = conn
            .query_row(
                "SELECT payload_json FROM x_posts WHERE account_id = ?1 AND post_id = ?2;",
                params![acct, post_id.trim()],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?;
        Ok(raw.and_then(|s| serde_json::from_str::<Value>(&s).ok()))
    }

    /// Reads cached timeline items for `feed_key`, newest batch first, deduplicating post IDs.
    pub fn x_list_timeline(
        &self,
        account_id: Option<&str>,
        feed_key: &str,
        limit: usize,
    ) -> Result<Value, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let lim = limit.clamp(1, 500);
        let conn = self.lock_conn()?;
        let mut stmt = conn
            .prepare(
                "SELECT e.post_id, e.next_cursor, e.fetched_at_ms, p.payload_json \
                 FROM x_timeline_entries e \
                 JOIN x_posts p ON p.account_id = e.account_id AND p.post_id = e.post_id \
                 WHERE e.account_id = ?1 AND e.feed_key = ?2 \
                 ORDER BY e.batch_id DESC, e.sort_index ASC LIMIT ?3;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![acct, feed_key.trim(), (lim * 2) as i64], |r| {
                Ok((
                    r.get::<_, String>(0)?,
                    r.get::<_, Option<String>>(1)?,
                    r.get::<_, i64>(2)?,
                    r.get::<_, String>(3)?,
                ))
            })
            .map_err(sql_err)?;

        let mut seen = std::collections::HashSet::new();
        let mut items = Vec::new();
        let mut latest_cursor: Option<String> = None;
        let mut latest_fetched_ms: i64 = 0;

        for row in rows {
            let (post_id, cursor, fetched_ms, raw) = row.map_err(sql_err)?;
            if latest_fetched_ms == 0 {
                latest_fetched_ms = fetched_ms;
                latest_cursor = cursor;
            }
            if !seen.insert(post_id) {
                continue;
            }
            if let Ok(val) = serde_json::from_str::<Value>(&raw) {
                items.push(val);
                if items.len() >= lim {
                    break;
                }
            }
        }
        Ok(json!({
            "feedKey": feed_key,
            "items": items,
            "nextCursor": latest_cursor,
            "fetchedAtMs": latest_fetched_ms,
            "cached": true,
        }))
    }

    pub fn x_search_posts(
        &self,
        account_id: Option<&str>,
        query: &str,
        limit: usize,
    ) -> Result<Vec<Value>, PtiloError> {
        let Some(fts_query) = build_fts_query(query) else {
            return Ok(Vec::new());
        };
        let acct = sanitize_account_id(account_id);
        let lim = limit.clamp(1, 200) as i64;
        let conn = self.lock_conn()?;
        let mut stmt = conn
            .prepare(
                "SELECT p.payload_json \
                 FROM x_posts_fts f \
                 JOIN x_posts p ON p.rowid = f.rowid \
                 WHERE x_posts_fts MATCH ?1 AND p.account_id = ?2 \
                 ORDER BY p.created_at_ms DESC, p.updated_at_ms DESC LIMIT ?3;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![fts_query, acct, lim], |r| r.get::<_, String>(0))
            .map_err(sql_err)?;
        let mut out = Vec::new();
        for row in rows {
            if let Ok(val) = serde_json::from_str::<Value>(&row.map_err(sql_err)?) {
                out.push(val);
            }
        }
        Ok(out)
    }

    pub fn x_upsert_user(
        &self,
        account_id: Option<&str>,
        user: &Value,
    ) -> Result<bool, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let Some(uid) = user
            .get("id")
            .or_else(|| user.get("userId"))
            .and_then(value_to_id_string)
        else {
            return Ok(false);
        };
        let handle = user
            .get("handle")
            .or_else(|| user.get("screenName"))
            .or_else(|| user.get("username"))
            .and_then(Value::as_str)
            .unwrap_or_default()
            .trim_start_matches('@');
        let display_name = user
            .get("displayName")
            .or_else(|| user.get("name"))
            .and_then(Value::as_str)
            .unwrap_or_default();
        let mut conn = self.lock_conn()?;
        let tx = conn.transaction().map_err(sql_err)?;
        upsert_user_in_tx(&tx, acct, &uid, handle, display_name, user, now_ms())?;
        tx.commit().map_err(sql_err)?;
        Ok(true)
    }

    pub fn x_get_user(
        &self,
        account_id: Option<&str>,
        user_id: Option<&str>,
        handle: Option<&str>,
    ) -> Result<Option<Value>, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let conn = self.lock_conn()?;
        let raw: Option<String> = if let Some(uid) = user_id.map(str::trim).filter(|s| !s.is_empty())
        {
            conn.query_row(
                "SELECT payload_json FROM x_users WHERE account_id = ?1 AND user_id = ?2;",
                params![acct, uid],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?
        } else if let Some(h) = handle
            .map(|s| s.trim().trim_start_matches('@'))
            .filter(|s| !s.is_empty())
        {
            conn.query_row(
                "SELECT payload_json FROM x_users \
                 WHERE account_id = ?1 AND handle = ?2 COLLATE NOCASE \
                 ORDER BY updated_at_ms DESC LIMIT 1;",
                params![acct, h],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?
        } else {
            None
        };
        Ok(raw.and_then(|s| serde_json::from_str::<Value>(&s).ok()))
    }

    pub fn x_upsert_dm_messages(
        &self,
        account_id: Option<&str>,
        room_id: &str,
        items: &[Value],
    ) -> Result<usize, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let room = room_id.trim();
        if room.is_empty() || items.is_empty() {
            return Ok(0);
        }
        let ts = now_ms();
        let mut conn = self.lock_conn()?;
        let tx = conn.transaction().map_err(sql_err)?;
        let mut count = 0usize;
        {
            let mut stmt = tx
                .prepare(
                    "INSERT INTO x_dm_messages (
                        account_id, room_id, message_id, sender_id, text, sent_at_ms, payload_json, updated_at_ms
                     ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)
                     ON CONFLICT(account_id, room_id, message_id) DO UPDATE SET
                        text = excluded.text,
                        sent_at_ms = CASE WHEN excluded.sent_at_ms > 0 THEN excluded.sent_at_ms ELSE x_dm_messages.sent_at_ms END,
                        payload_json = excluded.payload_json,
                        updated_at_ms = excluded.updated_at_ms;",
                )
                .map_err(sql_err)?;
            for item in items {
                let Some(mid) = item
                    .get("id")
                    .or_else(|| item.get("messageId"))
                    .and_then(value_to_id_string)
                else {
                    continue;
                };
                let sender_id = item
                    .get("senderId")
                    .or_else(|| item.get("authorId"))
                    .and_then(value_to_id_string)
                    .unwrap_or_default();
                let text = item
                    .get("text")
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let sent_at_ms = item
                    .get("sentAtMs")
                    .or_else(|| item.get("timestampMs"))
                    .or_else(|| item.get("createdAtMs"))
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let payload = serde_json::to_string(item).unwrap_or_else(|_| "{}".into());
                stmt.execute(params![
                    acct, room, mid, sender_id, text, sent_at_ms, payload, ts
                ])
                .map_err(sql_err)?;
                count += 1;
            }
        }
        tx.commit().map_err(sql_err)?;
        Ok(count)
    }

    pub fn x_list_dm_messages(
        &self,
        account_id: Option<&str>,
        room_id: &str,
        limit: usize,
    ) -> Result<Vec<Value>, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let lim = limit.clamp(1, 300) as i64;
        let conn = self.lock_conn()?;
        let mut stmt = conn
            .prepare(
                "SELECT payload_json FROM x_dm_messages \
                 WHERE account_id = ?1 AND room_id = ?2 \
                 ORDER BY sent_at_ms DESC, updated_at_ms DESC LIMIT ?3;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![acct, room_id.trim(), lim], |r| r.get::<_, String>(0))
            .map_err(sql_err)?;
        let mut out = Vec::new();
        for row in rows {
            if let Ok(val) = serde_json::from_str::<Value>(&row.map_err(sql_err)?) {
                out.push(val);
            }
        }
        Ok(out)
    }
}

fn upsert_post_in_tx(
    tx: &rusqlite::Transaction<'_>,
    acct: &str,
    post_id: &str,
    item: &Value,
    ts: i64,
) -> Result<(), PtiloError> {
    let author_obj = item.get("author").and_then(Value::as_object);
    let author_id = item
        .get("authorId")
        .or_else(|| author_obj.and_then(|a| a.get("id")))
        .and_then(value_to_id_string)
        .unwrap_or_default();
    let author_handle = item
        .get("authorHandle")
        .or_else(|| author_obj.and_then(|a| a.get("handle").or_else(|| a.get("screenName"))))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim_start_matches('@');
    let author_name = item
        .get("authorName")
        .or_else(|| author_obj.and_then(|a| a.get("displayName").or_else(|| a.get("name"))))
        .and_then(Value::as_str)
        .unwrap_or_default();
    let text = item
        .get("text")
        .or_else(|| item.get("fullText"))
        .and_then(Value::as_str)
        .unwrap_or_default();
    let created_at_ms = item
        .get("createdAtMs")
        .or_else(|| item.get("timestampMs"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let payload = serde_json::to_string(item).unwrap_or_else(|_| "{}".into());

    tx.execute(
        "INSERT INTO x_posts (
            account_id, post_id, author_id, author_handle, author_name,
            text, created_at_ms, payload_json, updated_at_ms
         ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
         ON CONFLICT(account_id, post_id) DO UPDATE SET
            author_id = CASE WHEN excluded.author_id != '' THEN excluded.author_id ELSE x_posts.author_id END,
            author_handle = CASE WHEN excluded.author_handle != '' THEN excluded.author_handle ELSE x_posts.author_handle END,
            author_name = CASE WHEN excluded.author_name != '' THEN excluded.author_name ELSE x_posts.author_name END,
            text = CASE WHEN excluded.text != '' THEN excluded.text ELSE x_posts.text END,
            created_at_ms = CASE WHEN excluded.created_at_ms > 0 THEN excluded.created_at_ms ELSE x_posts.created_at_ms END,
            payload_json = excluded.payload_json,
            updated_at_ms = excluded.updated_at_ms;",
        params![
            acct,
            post_id,
            author_id,
            author_handle,
            author_name,
            text,
            created_at_ms,
            payload,
            ts
        ],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn upsert_user_in_tx(
    tx: &rusqlite::Transaction<'_>,
    acct: &str,
    user_id: &str,
    handle: &str,
    display_name: &str,
    payload: &Value,
    ts: i64,
) -> Result<(), PtiloError> {
    let raw = serde_json::to_string(payload).unwrap_or_else(|_| "{}".into());
    tx.execute(
        "INSERT INTO x_users (
            account_id, user_id, handle, display_name, payload_json, updated_at_ms
         ) VALUES (?1, ?2, ?3, ?4, ?5, ?6)
         ON CONFLICT(account_id, user_id) DO UPDATE SET
            handle = CASE WHEN excluded.handle != '' THEN excluded.handle ELSE x_users.handle END,
            display_name = CASE WHEN excluded.display_name != '' THEN excluded.display_name ELSE x_users.display_name END,
            payload_json = excluded.payload_json,
            updated_at_ms = excluded.updated_at_ms;",
        params![acct, user_id, handle, display_name, raw, ts],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn extract_post_id(item: &Value) -> Option<String> {
    item.get("id")
        .or_else(|| item.get("postId"))
        .and_then(value_to_id_string)
}

fn extract_author_user(item: &Value) -> Option<(String, String, String, Value)> {
    let author = item.get("author")?;
    let uid = author
        .get("id")
        .or_else(|| author.get("userId"))
        .and_then(value_to_id_string)?;
    let handle = author
        .get("handle")
        .or_else(|| author.get("screenName"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim_start_matches('@')
        .to_string();
    let display_name = author
        .get("displayName")
        .or_else(|| author.get("name"))
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();
    Some((uid, handle, display_name, author.clone()))
}

fn value_to_id_string(v: &Value) -> Option<String> {
    match v {
        Value::String(s) => {
            let trimmed = s.trim();
            if trimmed.is_empty() {
                None
            } else {
                Some(trimmed.to_string())
            }
        }
        Value::Number(n) => Some(n.to_string()),
        _ => None,
    }
}
