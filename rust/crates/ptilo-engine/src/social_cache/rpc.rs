//! `social_cache.*` RPC dispatch surface exposed through `LocalEngine`.

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::SocialCacheStore;

pub const SOCIAL_CACHE_METHODS: &[&str] = &[
    "social_cache.stats",
    "social_cache.prune",
    "social_cache.clear",
    "social_cache.telegram.chats",
    "social_cache.telegram.history",
    "social_cache.telegram.search",
    "social_cache.telegram.users",
    "social_cache.x.timeline",
    "social_cache.x.post",
    "social_cache.x.user",
    "social_cache.x.search",
    "social_cache.x.dm_messages",
];

pub fn try_dispatch(
    store: &SocialCacheStore,
    method: &str,
    params: &Value,
) -> Result<Option<Value>, PtiloError> {
    if !method.starts_with("social_cache.") {
        return Ok(None);
    }
    let account_id = params.get("accountId").and_then(Value::as_str);
    let data = match method {
        "social_cache.stats" => store.stats()?,
        "social_cache.prune" => {
            let max_img = params.get("maxImageBytes").and_then(Value::as_u64);
            let max_vid = params.get("maxVideoBytes").and_then(Value::as_u64);
            store.prune_media(max_img, max_vid)?
        }
        "social_cache.clear" => {
            if let Some(site) = params
                .get("site")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
            {
                store.wipe_site(site, account_id)?
            } else {
                store.clear_all()?
            }
        }
        "social_cache.telegram.chats" => {
            let query = params.get("query").and_then(Value::as_str);
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(100) as usize;
            let items = store.tg_list_chats(account_id, query, limit)?;
            json!({ "items": items, "cached": true })
        }
        "social_cache.telegram.history" => {
            let chat_id = params
                .get("chatId")
                .and_then(Value::as_i64)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing chatId".into(),
                })?;
            let before_id = params.get("beforeMessageId").and_then(Value::as_i64);
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(50) as usize;
            store.tg_list_history(account_id, chat_id, before_id, limit)?
        }
        "social_cache.telegram.search" => {
            let query = params
                .get("query")
                .and_then(Value::as_str)
                .unwrap_or_default();
            let chat_id = params.get("chatId").and_then(Value::as_i64);
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(50) as usize;
            let items = store.tg_search_messages(account_id, query, chat_id, limit)?;
            json!({ "items": items, "cached": true })
        }
        "social_cache.telegram.users" => {
            let query = params.get("query").and_then(Value::as_str);
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(100) as usize;
            let items = store.tg_list_users(account_id, query, limit)?;
            json!({ "items": items, "cached": true })
        }
        "social_cache.x.timeline" => {
            let feed_key = params
                .get("feedKey")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing feedKey".into(),
                })?;
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(100) as usize;
            store.x_list_timeline(account_id, feed_key, limit)?
        }
        "social_cache.x.post" => {
            let post_id = params
                .get("postId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing postId".into(),
                })?;
            let post = store.x_get_post(account_id, post_id)?;
            json!({ "post": post, "cached": post.is_some() })
        }
        "social_cache.x.user" => {
            let user_id = params.get("userId").and_then(Value::as_str);
            let handle = params.get("handle").and_then(Value::as_str);
            let user = store.x_get_user(account_id, user_id, handle)?;
            json!({ "user": user, "cached": user.is_some() })
        }
        "social_cache.x.search" => {
            let query = params
                .get("query")
                .and_then(Value::as_str)
                .unwrap_or_default();
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(50) as usize;
            let items = store.x_search_posts(account_id, query, limit)?;
            json!({ "items": items, "cached": true })
        }
        "social_cache.x.dm_messages" => {
            let room_id = params
                .get("roomId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing roomId".into(),
                })?;
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(100) as usize;
            let items = store.x_list_dm_messages(account_id, room_id, limit)?;
            json!({ "items": items, "cached": true })
        }
        _ => return Ok(None),
    };
    Ok(Some(json!({ "ok": true, "data": data })))
}
