use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::Duration;

use base64::{Engine, engine::general_purpose::STANDARD};
use serde_json::{Value, json};
use tgcli_embedded::{EmbeddedTelegramClient as Client, MessageSummary, TelegramError};
use tokio::sync::{Mutex, Semaphore, watch};

use crate::social_cache::media::{MEDIA_KIND_AVATAR, MEDIA_KIND_IMAGE, sniff_image_mime};
use crate::social_cache::{SITE_TELEGRAM, SocialCacheStore};

mod download;
#[cfg(test)]
mod tests;
mod video;
mod work;

pub(crate) struct TelegramService {
    session_path: Option<PathBuf>,
    social_cache: Arc<SocialCacheStore>,
    client: Mutex<Option<Client>>,
    images: Semaphore,
    downloads: Semaphore,
    playback: Mutex<Option<video::Playback>>,
    logout: watch::Sender<()>,
}

// Borrow the request for the duration of the call. Never log the request or derive Debug.
enum Request<'a> {
    Status,
    RequestCode(&'a str),
    SubmitCode(&'a str),
    Password(&'a str),
    Logout,
    List(usize),
    Chats(&'a str, usize),
    ResolveUsername(&'a str),
    ChatPhoto(i64),
    MarkRead(i64),
    PinChat(i64, bool),
    MuteChat(i64, bool),
    Search(&'a str, Option<i64>, usize),
    History(i64, Option<i32>, Option<i32>, usize),
    Discussion(i64, i32, Option<i32>, usize),
    Image(i64, i32, bool),
    Play(i64, i32),
    Close(&'a str),
    Download(i64, i32, Option<&'a str>, Option<&'a str>),
    Send(i64, &'a str, Option<i32>),
    Edit(i64, i32, &'a str),
    Delete(i64, i32),
    React(i64, i32, Option<&'a str>),
    Forward(i64, i64, i32),
}

fn validate_chat_id(id: i64) -> Result<i64, &'static str> {
    // The peer kind is encoded in the signed dialog ID, including monoforums.
    match id {
        1..=0xff_ffff_ffff
        | -999_999_999_999..=-1
        | -1_997_852_516_352..=-1_000_000_000_001
        | -4_000_000_000_000..=-2_002_147_483_649 => Ok(id),
        _ => Err("INVALID_ARGUMENT"),
    }
}

impl<'a> Request<'a> {
    fn parse(operation: &str, params: &'a Value) -> Result<Self, &'static str> {
        const INVALID: &str = "INVALID_ARGUMENT";
        let object = params.as_object().ok_or(INVALID)?;
        let string = |key: &str| {
            object
                .get(key)
                .and_then(Value::as_str)
                .filter(|v| !v.trim().is_empty())
                .ok_or(INVALID)
        };
        let limit = |default| match object.get("limit") {
            None => Ok(default),
            Some(value) => value
                .as_u64()
                .filter(|n| (1..=100).contains(n))
                .map(|n| n as usize)
                .ok_or(INVALID),
        };
        let chat_field = |key: &str| {
            let id = object.get(key).and_then(Value::as_i64).ok_or(INVALID)?;
            validate_chat_id(id)
        };
        let chat = || chat_field("chatId");
        let message_id = |key: &str| {
            object
                .get(key)
                .and_then(Value::as_i64)
                .and_then(|n| i32::try_from(n).ok())
                .filter(|n| *n > 0)
                .ok_or(INVALID)
        };
        let opt_message_id = |key: &str| match object.get(key) {
            None | Some(Value::Null) => Ok(None),
            Some(v) => v
                .as_i64()
                .and_then(|n| i32::try_from(n).ok())
                .filter(|n| *n > 0)
                .map(Some)
                .ok_or(INVALID),
        };
        let bool_field = |key: &str| object.get(key).and_then(Value::as_bool).ok_or(INVALID);
        Ok(match operation {
            "auth.status" => Self::Status,
            "auth.request_code" => {
                let phone = string("phone")?.trim();
                let digits = phone.strip_prefix('+').unwrap_or(phone);
                if !(5..=15).contains(&digits.len()) || !digits.bytes().all(|b| b.is_ascii_digit())
                {
                    return Err(INVALID);
                }
                Self::RequestCode(phone)
            }
            "auth.submit_code" => Self::SubmitCode(string("code")?.trim()),
            "auth.submit_password" => Self::Password(string("password")?),
            "auth.logout" => Self::Logout,
            "chats.list" => Self::List(limit(100)?),
            "chats.search" => Self::Chats(string("query")?.trim(), limit(50)?),
            "chats.resolve" => Self::ResolveUsername(string("username")?.trim()),
            "chats.photo" => Self::ChatPhoto(chat()?),
            "chats.mark_read" => Self::MarkRead(chat()?),
            "chats.pin" => Self::PinChat(chat()?, bool_field("pinned")?),
            "chats.mute" => Self::MuteChat(chat()?, bool_field("muted")?),
            "messages.search" => Self::Search(
                string("query")?.trim(),
                object.contains_key("chatId").then(chat).transpose()?,
                limit(50)?,
            ),
            "messages.video.close" => Self::Close(string("id")?),
            "messages.download" => {
                let opt_str = |key: &str| match object.get(key) {
                    None | Some(Value::Null) => Ok(None),
                    Some(v) => v.as_str().map(Some).ok_or(INVALID),
                };
                Self::Download(
                    chat()?,
                    message_id("messageId")?,
                    opt_str("title")?,
                    opt_str("rootDir")?,
                )
            }
            "messages.image" | "messages.video" => {
                let id = message_id("messageId")?;
                if operation == "messages.video" {
                    return Ok(Self::Play(chat()?, id));
                }
                let full = bool_field("full")?;
                Self::Image(chat()?, id, full)
            }
            "messages.history" => {
                let before = opt_message_id("beforeMessageId")?;
                let around = opt_message_id("aroundMessageId")?;
                Self::History(chat()?, before, around, limit(50)?)
            }
            "messages.discussion" => Self::Discussion(
                chat()?,
                message_id("messageId")?,
                opt_message_id("beforeMessageId")?,
                limit(50)?,
            ),
            "messages.send" => Self::Send(chat()?, string("text")?, opt_message_id("replyToId")?),
            "messages.edit" => Self::Edit(chat()?, message_id("messageId")?, string("text")?),
            "messages.delete" => Self::Delete(chat()?, message_id("messageId")?),
            "messages.react" => {
                let emoji = match object.get("emoji") {
                    None | Some(Value::Null) => None,
                    Some(v) => {
                        let s = v.as_str().ok_or(INVALID)?.trim();
                        if s.is_empty() { None } else { Some(s) }
                    }
                };
                Self::React(chat()?, message_id("messageId")?, emoji)
            }
            "messages.forward" => Self::Forward(
                chat_field("fromChatId")?,
                chat_field("toChatId")?,
                message_id("messageId")?,
            ),
            _ => return Err("NOT_FOUND"),
        })
    }
}

impl TelegramService {
    pub(crate) fn new(database: &Path) -> Self {
        let cache = Arc::new(
            SocialCacheStore::open_for_ptilo_db(database)
                .or_else(|_| SocialCacheStore::open_in_memory())
                .expect("open social cache for telegram"),
        );
        Self::new_with_cache(database, cache)
    }

    pub(crate) fn new_with_cache(database: &Path, social_cache: Arc<SocialCacheStore>) -> Self {
        let session_path = database
            .parent()
            .filter(|dir| dir.is_absolute())
            .map(|dir| dir.join("telegram").join("session.db"));
        Self {
            session_path,
            social_cache,
            client: Mutex::new(None),
            images: Semaphore::new(3),
            downloads: Semaphore::new(2),
            playback: Mutex::new(None),
            logout: watch::channel(()).0,
        }
    }

    pub(crate) async fn dispatch(&self, operation: &str, params: &Value) -> Value {
        self.dispatch_with_local(operation, params, None).await
    }

    pub(crate) async fn dispatch_with_local(
        &self,
        operation: &str,
        params: &Value,
        local: Option<&crate::local_store::LocalEngine>,
    ) -> Value {
        let request = match Request::parse(operation, params) {
            Ok(request) => request,
            Err(code) => return failure(code, false),
        };
        if let Request::Download(chat, id, title, root_dir) = request {
            return download::execute(self, local, chat, id, title, root_dir).await;
        }
        if let Request::Close(id) = request {
            let mut slot = self.playback.lock().await;
            if slot.as_ref().is_some_and(|v| v.id == id) {
                slot.take();
            }
            return json!({"ok":true,"data":{"closed":true}});
        }
        if let Request::Play(chat, id) = request {
            let mut logout = self.logout.subscribe();
            let open = async {
                let source = self
                    .client
                    .lock()
                    .await
                    .as_ref()
                    .filter(|c| c.pending_step().is_none())
                    .ok_or(TelegramError::NotAuthorized)?
                    .message_image(chat, id, true)?;
                // Always resolve the client before locking playback, just as logout does.
                let mut slot = self.playback.lock().await;
                let media_key = format!("tg_vid_{chat}_{id}");
                let playback = video::Playback::start(
                    source.open_video().await?,
                    Some((Arc::clone(&self.social_cache), media_key)),
                )
                .await?;
                let result = json!({"ok":true,"data":{"url":playback.url,"id":playback.id}});
                *slot = Some(playback);
                Ok(result)
            };
            return tokio::select! {
                biased;
                _=logout.changed()=>error_payload(TelegramError::NotAuthorized,false),
                result=tokio::time::timeout(Duration::from_secs(45),open)=>match result{
                    Ok(Ok(result))=>result,
                    Ok(Err(error))=>error_payload(error,false),
                    Err(_)=>failure("TELEGRAM_TIMEOUT",false),
                }
            };
        }
        if let Request::ChatPhoto(chat) = request {
            let mut logout = self.logout.subscribe();
            let cache_key = format!("tg:chat_photo:{chat}");
            let load = async {
                let is_authed = self
                    .client
                    .lock()
                    .await
                    .as_ref()
                    .is_some_and(|c| c.pending_step().is_none());
                if !is_authed {
                    return Err(TelegramError::NotAuthorized);
                }
                if let Ok(Some(hit)) = self.social_cache.get_media(&cache_key) {
                    return Ok((hit.bytes, hit.path, true));
                }
                let _permit = self
                    .images
                    .acquire()
                    .await
                    .map_err(|_| TelegramError::Unavailable)?;
                let photo = self
                    .client
                    .lock()
                    .await
                    .as_ref()
                    .filter(|c| c.pending_step().is_none())
                    .ok_or(TelegramError::NotAuthorized)?
                    .chat_photo(chat)?
                    .ok_or(TelegramError::Unavailable)?;
                let bytes = photo.read().await?;
                let mime = sniff_image_mime(&bytes);
                let path = self
                    .social_cache
                    .put_media(
                        SITE_TELEGRAM,
                        None,
                        MEDIA_KIND_AVATAR,
                        &cache_key,
                        mime,
                        &bytes,
                        Some(&json!({ "chatId": chat })),
                    )
                    .ok()
                    .flatten();
                Ok((bytes, path, false))
            };
            return tokio::select! {
                biased;
                _ = logout.changed() => error_payload(TelegramError::NotAuthorized, false),
                result = tokio::time::timeout(Duration::from_secs(20), load) => match result {
                    Ok(Ok((bytes, path, cached))) => image_payload_with_meta(&bytes, path.as_deref(), cached),
                    Ok(Err(error)) => error_payload(error, false),
                    Err(_) => failure("TELEGRAM_TIMEOUT", false),
                }
            };
        }
        if let Request::Image(chat, id, full) = request {
            let mut logout = self.logout.subscribe();
            let variant = if full { "full" } else { "thumb" };
            let cache_key = format!("tg:msg_img:{chat}:{id}:{variant}");
            let read = async {
                let is_authed = self
                    .client
                    .lock()
                    .await
                    .as_ref()
                    .is_some_and(|c| c.pending_step().is_none());
                if !is_authed {
                    return Err(TelegramError::NotAuthorized);
                }
                if let Ok(Some(hit)) = self.social_cache.get_media(&cache_key) {
                    return Ok((hit.bytes, hit.path, true));
                }
                let _permit = self
                    .images
                    .acquire()
                    .await
                    .map_err(|_| TelegramError::Unavailable)?;
                // Only peers resolved by a prior authenticated query have an access reference.
                // Telegram checks current authorization again on get_messages_by_id.
                let request = self
                    .client
                    .lock()
                    .await
                    .as_ref()
                    .filter(|c| c.pending_step().is_none())
                    .ok_or(TelegramError::NotAuthorized)?
                    .message_image(chat, id, full)?;
                let bytes = request.read().await?;
                let mime = sniff_image_mime(&bytes);
                let path = self
                    .social_cache
                    .put_media(
                        SITE_TELEGRAM,
                        None,
                        MEDIA_KIND_IMAGE,
                        &cache_key,
                        mime,
                        &bytes,
                        Some(&json!({ "chatId": chat, "messageId": id, "full": full })),
                    )
                    .ok()
                    .flatten();
                Ok((bytes, path, false))
            };
            return tokio::select! {
                biased;
                _ = logout.changed() => error_payload(TelegramError::NotAuthorized, false),
                result = tokio::time::timeout(Duration::from_secs(45), read) => match result {
                    Ok(Ok((bytes, path, cached))) => image_payload_with_meta(&bytes, path.as_deref(), cached),
                    Ok(Err(error)) => error_payload(error, false),
                    Err(_) => failure("TELEGRAM_TIMEOUT", false),
                }
            };
        }
        let sending = matches!(
            request,
            Request::Send(..) | Request::Edit(..) | Request::Forward(..)
        );
        // Don't enqueue a send indefinitely behind another network request.
        let Ok(mut guard) = tokio::time::timeout(Duration::from_secs(15), self.client.lock()).await
        else {
            return failure("TELEGRAM_BUSY", false);
        };
        match tokio::time::timeout(Duration::from_secs(60), self.execute(&mut guard, request)).await
        {
            Ok(Ok(data)) => json!({"ok":true,"data":data}),
            Ok(Err(error)) => error_payload(error, sending),
            Err(_) if sending => error_payload(TelegramError::SendResultUnknown, true),
            Err(_) => failure("TELEGRAM_TIMEOUT", false),
        }
    }

    async fn execute(
        &self,
        slot: &mut Option<Client>,
        request: Request<'_>,
    ) -> Result<Value, TelegramError> {
        use Request::*;
        use TelegramError as Error;
        if slot.is_none() {
            if matches!(request, SubmitCode(_) | Password(_)) {
                return Err(Error::NoChallenge);
            }
            let exists = match &self.session_path {
                Some(path) => path.try_exists().map_err(|_| Error::Storage)?,
                None => false,
            };
            if !exists {
                match request {
                    Status => return Ok(json!({"authenticated":false,"step":null})),
                    Logout => {
                        let _ = self.social_cache.wipe_site(SITE_TELEGRAM, None);
                        return Ok(json!({"loggedOut":true}));
                    }
                    RequestCode(_) => (),
                    _ => return Err(Error::NotAuthorized),
                }
            }
            *slot = Some(Client::connect(
                self.session_path.as_deref().ok_or(Error::Storage)?,
            )?);
        }
        if matches!(request, Logout) {
            self.logout.send_replace(());
            self.playback.lock().await.take();
            let _ = self.social_cache.wipe_site(SITE_TELEGRAM, None);
            slot.take().ok_or(Error::Storage)?.logout().await?;
            return Ok(json!({"loggedOut":true}));
        }
        let client = slot.as_mut().ok_or(Error::Storage)?;
        match request {
            Status => {
                let step = client.pending_step();
                let authenticated = step.is_none() && client.is_authorized().await?;
                Ok(json!({"authenticated":authenticated,"step":step}))
            }
            RequestCode(phone) => Ok(json!(client.request_login_code(phone).await?)),
            SubmitCode(code) => Ok(json!(client.submit_login_code(code).await?)),
            Password(password) => Ok(json!(client.submit_2fa_password(password).await?)),
            _ if client.pending_step().is_some() || !client.is_authorized().await? => {
                Err(Error::NotAuthorized)
            }
            List(limit) => {
                let dialogs = client.list_dialogs(limit).await?;
                let items_val = json!(dialogs);
                if let Some(arr) = items_val.as_array() {
                    let _ = self.social_cache.tg_upsert_chats(None, arr);
                }
                Ok(json!({"items": items_val}))
            }
            Chats(query, limit) => {
                let dialogs = client.search_chats(query, limit).await?;
                let items_val = json!(dialogs);
                if let Some(arr) = items_val.as_array() {
                    let _ = self.social_cache.tg_upsert_chats(None, arr);
                }
                Ok(json!({"items": items_val}))
            }
            ResolveUsername(username) => {
                let resolved = json!(client.resolve_username(username).await?);
                let _ = self.social_cache.tg_upsert_chats(None, std::slice::from_ref(&resolved));
                Ok(resolved)
            }
            MarkRead(chat) => {
                client.mark_read(chat).await?;
                Ok(json!({"ok":true}))
            }
            PinChat(chat, pinned) => {
                client.pin_chat(chat, pinned).await?;
                Ok(json!({"pinned":pinned}))
            }
            MuteChat(chat, muted) => {
                client.mute_chat(chat, muted).await?;
                Ok(json!({"muted":muted}))
            }
            Search(query, chat, limit) => {
                let projected: Vec<Value> = client
                    .search_messages(query, chat, limit)
                    .await?
                    .into_iter()
                    .map(work::project)
                    .collect();
                let _ = self.social_cache.tg_upsert_messages(None, chat, &projected);
                Ok(json!({"items": projected}))
            }
            History(chat, before, around, limit) => {
                let items = if let Some(around_id) = around {
                    client.history_around(chat, around_id, limit + 1).await?
                } else {
                    client.history(chat, before, limit + 1).await?
                };
                let page = history_page(items, limit);
                if let Some(arr) = page.get("items").and_then(Value::as_array) {
                    let _ = self.social_cache.tg_upsert_messages(None, Some(chat), arr);
                }
                Ok(page)
            }
            Discussion(chat, message_id, before, limit) => {
                let page = client
                    .discussion_replies(chat, message_id, before, limit)
                    .await?;
                let projected: Vec<Value> = page.items.into_iter().map(work::project).collect();
                let _ = self.social_cache.tg_upsert_messages(
                    None,
                    page.discussion_chat_id,
                    &projected,
                );
                Ok(json!({
                    "items": projected,
                    "discussionChatId": page.discussion_chat_id,
                    "discussionMessageId": page.discussion_message_id,
                    "totalCount": page.total_count,
                }))
            }
            Send(chat, text, reply_to_id) => {
                let sent = work::project(client.send_text(chat, text, reply_to_id).await?);
                let _ = self
                    .social_cache
                    .tg_upsert_messages(None, Some(chat), std::slice::from_ref(&sent));
                Ok(sent)
            }
            Edit(chat, id, text) => {
                client.edit_message(chat, id, text).await?;
                let _ = self
                    .social_cache
                    .tg_update_message_text(None, chat, i64::from(id), text);
                Ok(json!({"edited":true}))
            }
            Delete(chat, id) => {
                client.delete_message(chat, id).await?;
                let _ = self
                    .social_cache
                    .tg_delete_message(None, chat, i64::from(id));
                Ok(json!({"deleted":true}))
            }
            React(chat, id, emoji) => {
                client.react_message(chat, id, emoji).await?;
                Ok(json!({"reacted":true}))
            }
            Forward(from, to, id) => {
                client.forward_message(from, to, id).await?;
                Ok(json!({"forwarded":true}))
            }
            Play(..) | Close(..) | Download(..) | Image(..) | ChatPhoto(..) | Logout => {
                unreachable!()
            }
        }
    }
}

#[cfg(test)]
fn image_payload(bytes: &[u8]) -> Value {
    json!({"ok":true,"data":{"bytes":STANDARD.encode(bytes)}})
}

fn image_payload_with_meta(bytes: &[u8], path: Option<&Path>, cached: bool) -> Value {
    let mut data = json!({
        "bytes": STANDARD.encode(bytes),
        "cached": cached,
    });
    if let Some(p) = path
        && let Some(obj) = data.as_object_mut()
    {
        obj.insert("path".into(), json!(p.to_string_lossy()));
    }
    json!({"ok":true,"data":data})
}

fn history_page(mut items: Vec<MessageSummary>, limit: usize) -> Value {
    let has_more = items.len() > limit;
    items.truncate(limit);
    let next = items.last().filter(|_| has_more).map(|item| item.id);
    json!({"items":items.into_iter().map(work::project).collect::<Vec<_>>(), "nextBeforeMessageId":next})
}

fn error_payload(error: TelegramError, sending: bool) -> Value {
    use TelegramError::*;
    let code = match error {
        Storage => "STORAGE_UNAVAILABLE",
        Unavailable => "TELEGRAM_UNAVAILABLE",
        NotAuthorized => "AUTHENTICATION_REQUIRED",
        AlreadyAuthorized => "ALREADY_AUTHENTICATED",
        NoChallenge => "LOGIN_CHALLENGE_REQUIRED",
        InvalidCode => "INVALID_OR_EXPIRED_CODE",
        InvalidPassword => "INVALID_PASSWORD",
        RateLimited => "RATE_LIMITED",
        Rejected => "TELEGRAM_REJECTED",
        ChatUnavailable => "CHAT_UNAVAILABLE",
        SendResultUnknown => "SEND_RESULT_UNKNOWN",
    };
    failure(
        code,
        !sending && matches!(error, InvalidCode | InvalidPassword | NoChallenge),
    )
}

fn failure(code: &str, retryable: bool) -> Value {
    json!({"ok":false, "error":{"code":code,"message":code,"retryable":retryable}})
}
