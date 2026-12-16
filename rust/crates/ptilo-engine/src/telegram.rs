use std::path::{Path, PathBuf};
use std::time::Duration;

use base64::{Engine, engine::general_purpose::STANDARD};
use serde_json::{Value, json};
use tgcli_embedded::{EmbeddedTelegramClient as Client, MessageSummary, TelegramError};
use tokio::sync::{Mutex, Semaphore, watch};

#[cfg(test)]
mod tests;
mod video;
mod work;

pub(crate) struct TelegramService {
    session_path: Option<PathBuf>,
    client: Mutex<Option<Client>>,
    images: Semaphore,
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
    ChatPhoto(i64),
    Search(&'a str, Option<i64>, usize),
    History(i64, Option<i32>, usize),
    Image(i64, i32, bool),
    Play(i64, i32),
    Close(&'a str),
    Send(i64, &'a str),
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
        let chat = || {
            let id = object
                .get("chatId")
                .and_then(Value::as_i64)
                .ok_or(INVALID)?;
            // The peer kind is encoded in the signed dialog ID, including monoforums.
            match id {
                1..=0xff_ffff_ffff
                | -999_999_999_999..=-1
                | -1_997_852_516_352..=-1_000_000_000_001
                | -4_000_000_000_000..=-2_002_147_483_649 => Ok(id),
                _ => Err(INVALID),
            }
        };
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
            "chats.photo" => Self::ChatPhoto(chat()?),
            "messages.search" => Self::Search(
                string("query")?.trim(),
                object.contains_key("chatId").then(chat).transpose()?,
                limit(50)?,
            ),
            "messages.video.close" => Self::Close(string("id")?),
            "messages.image" | "messages.video" => {
                let id = object
                    .get("messageId")
                    .and_then(Value::as_i64)
                    .and_then(|n| i32::try_from(n).ok())
                    .filter(|n| *n > 0)
                    .ok_or(INVALID)?;
                if operation == "messages.video" {
                    return Ok(Self::Play(chat()?, id));
                }
                let full = object.get("full").and_then(Value::as_bool).ok_or(INVALID)?;
                Self::Image(chat()?, id, full)
            }
            "messages.history" => {
                let before = object
                    .get("beforeMessageId")
                    .map(|v| {
                        v.as_i64()
                            .and_then(|n| i32::try_from(n).ok())
                            .filter(|n| *n > 0)
                            .ok_or(INVALID)
                    })
                    .transpose()?;
                Self::History(chat()?, before, limit(50)?)
            }
            "messages.send" => Self::Send(chat()?, string("text")?),
            _ => return Err("NOT_FOUND"),
        })
    }
}

impl TelegramService {
    pub(crate) fn new(database: &Path) -> Self {
        let session_path = database
            .parent()
            .filter(|dir| dir.is_absolute())
            .map(|dir| dir.join("telegram").join("session.db"));
        Self {
            session_path,
            client: Mutex::new(None),
            images: Semaphore::new(3),
            playback: Mutex::new(None),
            logout: watch::channel(()).0,
        }
    }

    pub(crate) async fn dispatch(&self, operation: &str, params: &Value) -> Value {
        let request = match Request::parse(operation, params) {
            Ok(request) => request,
            Err(code) => return failure(code, false),
        };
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
                let playback = video::Playback::start(source.open_video().await?).await?;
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
            let load = async {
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
                photo.read().await
            };
            return tokio::select! {
                biased;
                _ = logout.changed() => error_payload(TelegramError::NotAuthorized, false),
                result = tokio::time::timeout(Duration::from_secs(20), load) => match result {
                    Ok(Ok(bytes)) => image_payload(&bytes),
                    Ok(Err(error)) => error_payload(error, false),
                    Err(_) => failure("TELEGRAM_TIMEOUT", false),
                }
            };
        }
        if let Request::Image(chat, id, full) = request {
            let mut logout = self.logout.subscribe();
            let read = async {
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
                request.read().await
            };
            return tokio::select! {
                biased;
                _ = logout.changed() => error_payload(TelegramError::NotAuthorized, false),
                result = tokio::time::timeout(Duration::from_secs(45), read) => match result {
                    Ok(Ok(bytes)) => image_payload(&bytes),
                    Ok(Err(error)) => error_payload(error, false),
                    Err(_) => failure("TELEGRAM_TIMEOUT", false),
                }
            };
        }
        let sending = matches!(request, Request::Send(..));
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
                    Logout => return Ok(json!({"loggedOut":true})),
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
            List(limit) => Ok(json!({"items":client.list_dialogs(limit).await?})),
            Chats(query, limit) => Ok(json!({"items":client.search_chats(query,limit).await?})),
            Search(query, chat, limit) => Ok(
                json!({"items":client.search_messages(query,chat,limit).await?.into_iter().map(work::project).collect::<Vec<_>>()}),
            ),
            History(chat, before, limit) => Ok(history_page(
                client.history(chat, before, limit + 1).await?,
                limit,
            )),
            Send(chat, text) => Ok(work::project(client.send_text(chat, text).await?)),
            Play(..) | Close(..) | Image(..) | ChatPhoto(..) | Logout => unreachable!(),
        }
    }
}

fn image_payload(bytes: &[u8]) -> Value {
    json!({"ok":true,"data":{"bytes":STANDARD.encode(bytes)}})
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
