//! Telegram structured cache (chats, users, messages, FTS5 search).

use ptilo_contracts::PtiloError;
use rusqlite::{OptionalExtension, params};
use serde_json::{Value, json};

use super::{SocialCacheStore, build_fts_query, now_ms, sanitize_account_id, sql_err};

impl SocialCacheStore {
    /// Upserts a list of Telegram chat/dialog JSON items (from `chats.list` or `chats.search`).
    pub fn tg_upsert_chats(
        &self,
        account_id: Option<&str>,
        items: &[Value],
    ) -> Result<usize, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let ts = now_ms();
        let mut conn = self.lock_conn()?;
        let tx = conn.transaction().map_err(sql_err)?;
        let mut count = 0usize;
        {
            let mut stmt = tx
                .prepare(
                    "INSERT INTO tg_chats (
                        account_id, chat_id, title, username, chat_type,
                        access_hash, last_sync_message_id, unread_count, payload_json, updated_at_ms
                     ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)
                     ON CONFLICT(account_id, chat_id) DO UPDATE SET
                        title = excluded.title,
                        username = excluded.username,
                        chat_type = excluded.chat_type,
                        access_hash = COALESCE(excluded.access_hash, tg_chats.access_hash),
                        last_sync_message_id = MAX(tg_chats.last_sync_message_id, excluded.last_sync_message_id),
                        unread_count = excluded.unread_count,
                        payload_json = excluded.payload_json,
                        updated_at_ms = excluded.updated_at_ms;",
                )
                .map_err(sql_err)?;
            for item in items {
                let Some(chat_id) = item
                    .get("id")
                    .or_else(|| item.get("chatId"))
                    .and_then(Value::as_i64)
                else {
                    continue;
                };
                let title = item
                    .get("title")
                    .or_else(|| item.get("name"))
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let username = item
                    .get("username")
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let chat_type = item
                    .get("kind")
                    .or_else(|| item.get("type"))
                    .or_else(|| item.get("chatType"))
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let access_hash = item
                    .get("accessHash")
                    .or_else(|| item.get("access_hash"))
                    .and_then(Value::as_i64);
                let last_msg_id = item
                    .get("lastMessageId")
                    .or_else(|| item.get("last_sync_message_id"))
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let unread = item
                    .get("unreadCount")
                    .or_else(|| item.get("unread_count"))
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let payload = serde_json::to_string(item).unwrap_or_else(|_| "{}".into());
                stmt.execute(params![
                    acct,
                    chat_id,
                    title,
                    username,
                    chat_type,
                    access_hash,
                    last_msg_id,
                    unread,
                    payload,
                    ts
                ])
                .map_err(sql_err)?;
                count += 1;
            }
        }
        tx.commit().map_err(sql_err)?;
        Ok(count)
    }

    pub fn tg_list_chats(
        &self,
        account_id: Option<&str>,
        query: Option<&str>,
        limit: usize,
    ) -> Result<Vec<Value>, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let lim = limit.clamp(1, 500) as i64;
        let conn = self.lock_conn()?;
        let q = query.map(str::trim).filter(|s| !s.is_empty());
        let mut out = Vec::new();
        if let Some(q) = q {
            let pattern = format!("%{}%", q.to_lowercase());
            let mut stmt = conn
                .prepare(
                    "SELECT payload_json FROM tg_chats \
                     WHERE account_id = ?1 \
                       AND (LOWER(title) LIKE ?2 OR LOWER(username) LIKE ?2) \
                     ORDER BY updated_at_ms DESC LIMIT ?3;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![acct, pattern, lim], |r| r.get::<_, String>(0))
                .map_err(sql_err)?;
            for row in rows {
                if let Ok(val) = serde_json::from_str::<Value>(&row.map_err(sql_err)?) {
                    out.push(val);
                }
            }
        } else {
            let mut stmt = conn
                .prepare(
                    "SELECT payload_json FROM tg_chats \
                     WHERE account_id = ?1 \
                     ORDER BY updated_at_ms DESC LIMIT ?2;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![acct, lim], |r| r.get::<_, String>(0))
                .map_err(sql_err)?;
            for row in rows {
                if let Ok(val) = serde_json::from_str::<Value>(&row.map_err(sql_err)?) {
                    out.push(val);
                }
            }
        }
        Ok(out)
    }

    /// Upserts Telegram messages (projected JSON items from `messages.history`, `messages.search`,
    /// or `messages.send`). Also extracts sender identities into `tg_users` when available.
    pub fn tg_upsert_messages(
        &self,
        account_id: Option<&str>,
        fallback_chat_id: Option<i64>,
        items: &[Value],
    ) -> Result<usize, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let ts = now_ms();
        let mut conn = self.lock_conn()?;
        let tx = conn.transaction().map_err(sql_err)?;
        let mut count = 0usize;
        {
            let mut msg_stmt = tx
                .prepare(
                    "INSERT INTO tg_messages (
                        account_id, chat_id, message_id, sender_id, sender_name,
                        text, media_type, sent_at_ms, payload_json, updated_at_ms
                     ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)
                     ON CONFLICT(account_id, chat_id, message_id) DO UPDATE SET
                        sender_id = COALESCE(excluded.sender_id, tg_messages.sender_id),
                        sender_name = CASE WHEN excluded.sender_name != '' THEN excluded.sender_name ELSE tg_messages.sender_name END,
                        text = excluded.text,
                        media_type = CASE WHEN excluded.media_type != '' THEN excluded.media_type ELSE tg_messages.media_type END,
                        sent_at_ms = CASE WHEN excluded.sent_at_ms > 0 THEN excluded.sent_at_ms ELSE tg_messages.sent_at_ms END,
                        payload_json = excluded.payload_json,
                        updated_at_ms = excluded.updated_at_ms;",
                )
                .map_err(sql_err)?;
            let mut user_stmt = tx
                .prepare(
                    "INSERT INTO tg_users (
                        account_id, user_id, username, display_name, access_hash, payload_json, updated_at_ms
                     ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)
                     ON CONFLICT(account_id, user_id) DO UPDATE SET
                        username = CASE WHEN excluded.username != '' THEN excluded.username ELSE tg_users.username END,
                        display_name = CASE WHEN excluded.display_name != '' THEN excluded.display_name ELSE tg_users.display_name END,
                        access_hash = COALESCE(excluded.access_hash, tg_users.access_hash),
                        payload_json = excluded.payload_json,
                        updated_at_ms = excluded.updated_at_ms;",
                )
                .map_err(sql_err)?;
            let mut sync_stmt = tx
                .prepare(
                    "UPDATE tg_chats \
                     SET last_sync_message_id = MAX(last_sync_message_id, ?3) \
                     WHERE account_id = ?1 AND chat_id = ?2;",
                )
                .map_err(sql_err)?;

            for item in items {
                let Some(chat_id) = item
                    .get("chatId")
                    .or_else(|| item.get("chat_id"))
                    .and_then(Value::as_i64)
                    .or(fallback_chat_id)
                else {
                    continue;
                };
                let Some(msg_id) = item
                    .get("id")
                    .or_else(|| item.get("messageId"))
                    .and_then(Value::as_i64)
                else {
                    continue;
                };
                let sender_id = item
                    .get("senderId")
                    .or_else(|| item.get("sender_id"))
                    .or_else(|| item.get("authorId"))
                    .and_then(Value::as_i64);
                let sender_name = item
                    .get("senderName")
                    .or_else(|| item.get("sender"))
                    .or_else(|| item.get("authorName"))
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let sender_username = item
                    .get("senderUsername")
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let text = item
                    .get("text")
                    .or_else(|| item.get("caption"))
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let media_type = item
                    .get("mediaType")
                    .or_else(|| item.get("media"))
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let sent_at_ms = item
                    .get("timestampMs")
                    .or_else(|| item.get("dateMs"))
                    .or_else(|| item.get("date"))
                    .and_then(Value::as_i64)
                    .map(|v| if v > 0 && v < 10_000_000_000 { v * 1000 } else { v })
                    .unwrap_or(0);
                let payload = serde_json::to_string(item).unwrap_or_else(|_| "{}".into());

                msg_stmt
                    .execute(params![
                        acct,
                        chat_id,
                        msg_id,
                        sender_id,
                        sender_name,
                        text,
                        media_type,
                        sent_at_ms,
                        payload,
                        ts
                    ])
                    .map_err(sql_err)?;
                let _ = sync_stmt.execute(params![acct, chat_id, msg_id]);

                if let Some(uid) = sender_id.filter(|id| *id > 0) {
                    let user_payload = json!({
                        "userId": uid,
                        "username": sender_username,
                        "displayName": sender_name,
                        "lastSeenChatId": chat_id,
                    });
                    let _ = user_stmt.execute(params![
                        acct,
                        uid,
                        sender_username,
                        sender_name,
                        Option::<i64>::None,
                        user_payload.to_string(),
                        ts
                    ]);
                }
                count += 1;
            }
        }
        tx.commit().map_err(sql_err)?;
        Ok(count)
    }

    /// Reads cached Telegram message history for a chat, matching `telegram.messages.history` pagination.
    pub fn tg_list_history(
        &self,
        account_id: Option<&str>,
        chat_id: i64,
        before_message_id: Option<i64>,
        limit: usize,
    ) -> Result<Value, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let lim = limit.clamp(1, 200);
        let fetch_lim = (lim + 1) as i64;
        let conn = self.lock_conn()?;
        let mut items: Vec<(i64, Value)> = Vec::new();
        if let Some(before_id) = before_message_id {
            let mut stmt = conn
                .prepare(
                    "SELECT message_id, payload_json FROM tg_messages \
                     WHERE account_id = ?1 AND chat_id = ?2 AND message_id < ?3 \
                     ORDER BY message_id DESC LIMIT ?4;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![acct, chat_id, before_id, fetch_lim], |r| {
                    Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?))
                })
                .map_err(sql_err)?;
            for row in rows {
                let (id, raw) = row.map_err(sql_err)?;
                if let Ok(val) = serde_json::from_str::<Value>(&raw) {
                    items.push((id, val));
                }
            }
        } else {
            let mut stmt = conn
                .prepare(
                    "SELECT message_id, payload_json FROM tg_messages \
                     WHERE account_id = ?1 AND chat_id = ?2 \
                     ORDER BY message_id DESC LIMIT ?3;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![acct, chat_id, fetch_lim], |r| {
                    Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?))
                })
                .map_err(sql_err)?;
            for row in rows {
                let (id, raw) = row.map_err(sql_err)?;
                if let Ok(val) = serde_json::from_str::<Value>(&raw) {
                    items.push((id, val));
                }
            }
        }
        let has_more = items.len() > lim;
        items.truncate(lim);
        let next_before = if has_more {
            items.last().map(|(id, _)| *id)
        } else {
            None
        };
        let payload_items: Vec<Value> = items.into_iter().map(|(_, v)| v).collect();
        Ok(json!({
            "items": payload_items,
            "nextBeforeMessageId": next_before,
            "cached": true,
        }))
    }

    /// Full-text search across locally cached Telegram messages using FTS5.
    pub fn tg_search_messages(
        &self,
        account_id: Option<&str>,
        query: &str,
        chat_id: Option<i64>,
        limit: usize,
    ) -> Result<Vec<Value>, PtiloError> {
        let Some(fts_query) = build_fts_query(query) else {
            return Ok(Vec::new());
        };
        let acct = sanitize_account_id(account_id);
        let lim = limit.clamp(1, 200) as i64;
        let conn = self.lock_conn()?;
        let mut out = Vec::new();
        if let Some(cid) = chat_id {
            let mut stmt = conn
                .prepare(
                    "SELECT m.payload_json \
                     FROM tg_messages_fts f \
                     JOIN tg_messages m ON m.rowid = f.rowid \
                     WHERE tg_messages_fts MATCH ?1 AND m.account_id = ?2 AND m.chat_id = ?3 \
                     ORDER BY m.message_id DESC LIMIT ?4;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![fts_query, acct, cid, lim], |r| r.get::<_, String>(0))
                .map_err(sql_err)?;
            for row in rows {
                if let Ok(val) = serde_json::from_str::<Value>(&row.map_err(sql_err)?) {
                    out.push(val);
                }
            }
        } else {
            let mut stmt = conn
                .prepare(
                    "SELECT m.payload_json \
                     FROM tg_messages_fts f \
                     JOIN tg_messages m ON m.rowid = f.rowid \
                     WHERE tg_messages_fts MATCH ?1 AND m.account_id = ?2 \
                     ORDER BY m.sent_at_ms DESC, m.message_id DESC LIMIT ?3;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![fts_query, acct, lim], |r| r.get::<_, String>(0))
                .map_err(sql_err)?;
            for row in rows {
                if let Ok(val) = serde_json::from_str::<Value>(&row.map_err(sql_err)?) {
                    out.push(val);
                }
            }
        }
        Ok(out)
    }

    pub fn tg_update_message_text(
        &self,
        account_id: Option<&str>,
        chat_id: i64,
        message_id: i64,
        new_text: &str,
    ) -> Result<bool, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let conn = self.lock_conn()?;
        let existing: Option<String> = conn
            .query_row(
                "SELECT payload_json FROM tg_messages \
                 WHERE account_id = ?1 AND chat_id = ?2 AND message_id = ?3;",
                params![acct, chat_id, message_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?;
        let Some(raw) = existing else {
            return Ok(false);
        };
        let mut val: Value = serde_json::from_str(&raw).unwrap_or_else(|_| json!({}));
        if let Some(obj) = val.as_object_mut() {
            obj.insert("text".into(), json!(new_text));
        }
        let updated = conn
            .execute(
                "UPDATE tg_messages SET text = ?4, payload_json = ?5, updated_at_ms = ?6 \
                 WHERE account_id = ?1 AND chat_id = ?2 AND message_id = ?3;",
                params![acct, chat_id, message_id, new_text, val.to_string(), now_ms()],
            )
            .map_err(sql_err)?;
        Ok(updated > 0)
    }

    pub fn tg_delete_message(
        &self,
        account_id: Option<&str>,
        chat_id: i64,
        message_id: i64,
    ) -> Result<bool, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let conn = self.lock_conn()?;
        let deleted = conn
            .execute(
                "DELETE FROM tg_messages \
                 WHERE account_id = ?1 AND chat_id = ?2 AND message_id = ?3;",
                params![acct, chat_id, message_id],
            )
            .map_err(sql_err)?;
        Ok(deleted > 0)
    }

    pub fn tg_list_users(
        &self,
        account_id: Option<&str>,
        query: Option<&str>,
        limit: usize,
    ) -> Result<Vec<Value>, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let lim = limit.clamp(1, 500) as i64;
        let conn = self.lock_conn()?;
        let q = query.map(str::trim).filter(|s| !s.is_empty());
        let mut out = Vec::new();
        if let Some(q) = q {
            let pattern = format!("%{}%", q.to_lowercase());
            let mut stmt = conn
                .prepare(
                    "SELECT payload_json FROM tg_users \
                     WHERE account_id = ?1 \
                       AND (LOWER(username) LIKE ?2 OR LOWER(display_name) LIKE ?2) \
                     ORDER BY updated_at_ms DESC LIMIT ?3;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![acct, pattern, lim], |r| r.get::<_, String>(0))
                .map_err(sql_err)?;
            for row in rows {
                if let Ok(val) = serde_json::from_str::<Value>(&row.map_err(sql_err)?) {
                    out.push(val);
                }
            }
        } else {
            let mut stmt = conn
                .prepare(
                    "SELECT payload_json FROM tg_users \
                     WHERE account_id = ?1 \
                     ORDER BY updated_at_ms DESC LIMIT ?2;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map(params![acct, lim], |r| r.get::<_, String>(0))
                .map_err(sql_err)?;
            for row in rows {
                if let Ok(val) = serde_json::from_str::<Value>(&row.map_err(sql_err)?) {
                    out.push(val);
                }
            }
        }
        Ok(out)
    }
}
