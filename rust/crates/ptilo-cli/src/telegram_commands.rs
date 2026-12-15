use std::io::{self, Write};
use std::path::{Path, PathBuf};

use async_trait::async_trait;
use ptilo_engine::{LocalEngine, VendorPixivService};
use serde_json::{Value, json};
use venire_cli_core::{
    ArgKind, ArgSpec, CliError, CliResult, CommandDescriptor, CommandHandler, OutputSink,
    Permissions, RuntimeContext,
};

fn telegram_session_path(db_path: &Path) -> Option<PathBuf> {
    db_path
        .parent()
        .filter(|dir| dir.is_absolute())
        .map(|dir| dir.join("telegram").join("session.db"))
}

fn open_service(ctx: &RuntimeContext) -> CliResult<VendorPixivService> {
    let local = LocalEngine::open_with_paths(
        &ctx.profile.ptilo_db_path,
        &ctx.profile.ptilo_dictionaries_dir,
        &ctx.profile.ptilo_tag_user_db_path,
        &ctx.profile.ptilo_agent_ops_db_path,
    )
    .map_err(|e| CliError::Backend {
        backend: "ptilo-telegram",
        message: e.to_string(),
    })?;
    Ok(VendorPixivService::with_local_engine(local))
}

fn unwrap_telegram_response(resp: Value) -> CliResult<Value> {
    if resp.get("ok").and_then(Value::as_bool) == Some(true) {
        return Ok(resp.get("data").cloned().unwrap_or_else(|| json!({})));
    }
    let code = resp
        .pointer("/error/code")
        .and_then(Value::as_str)
        .unwrap_or("TELEGRAM_ERROR");
    let message = resp
        .pointer("/error/message")
        .and_then(Value::as_str)
        .unwrap_or(code);
    Err(CliError::Backend {
        backend: "ptilo-telegram",
        message: if message == code {
            code.to_string()
        } else {
            format!("{code}: {message}")
        },
    })
}

async fn call_telegram(
    ctx: &RuntimeContext,
    method: &'static str,
    params: Value,
) -> CliResult<Value> {
    let db_path = ctx.profile.ptilo_db_path.clone();
    let dict_dir = ctx.profile.ptilo_dictionaries_dir.clone();
    let user_db = ctx.profile.ptilo_tag_user_db_path.clone();
    let ops_db = ctx.profile.ptilo_agent_ops_db_path.clone();
    let resp = tokio::task::spawn_blocking(move || {
        let rt = tokio::runtime::Builder::new_current_thread()
            .enable_all()
            .build()
            .map_err(|e| CliError::Internal(format!("创建异步运行时失败: {e}")))?;
        rt.block_on(async move {
            let local = LocalEngine::open_with_paths(&db_path, &dict_dir, &user_db, &ops_db)
                .map_err(|e| CliError::Backend {
                    backend: "ptilo-telegram",
                    message: e.to_string(),
                })?;
            let svc = VendorPixivService::with_local_engine(local);
            svc.dispatch_json(method, &params)
                .await
                .map_err(|e| CliError::Backend {
                    backend: "ptilo-telegram",
                    message: e.to_string(),
                })
        })
    })
    .await
    .map_err(|e| CliError::Internal(format!("执行 Telegram 任务失败: {e}")))??;
    unwrap_telegram_response(resp)
}

fn prompt_stderr(prompt: &str, trim_all: bool) -> CliResult<String> {
    let mut stderr = io::stderr();
    write!(stderr, "{prompt}").map_err(|e| CliError::Internal(e.to_string()))?;
    stderr
        .flush()
        .map_err(|e| CliError::Internal(e.to_string()))?;
    let mut line = String::new();
    io::stdin()
        .read_line(&mut line)
        .map_err(|e| CliError::Internal(format!("读取终端输入失败: {e}")))?;
    let cleaned = if trim_all {
        line.trim().to_string()
    } else {
        line.trim_end_matches(&['\r', '\n'][..]).to_string()
    };
    if cleaned.is_empty() {
        return Err(CliError::InvalidArgument("输入不能为空".into()));
    }
    Ok(cleaned)
}

// ── 1. `telegram status` ──
pub struct PtiloTelegramStatusHandler;

#[async_trait]
impl CommandHandler for PtiloTelegramStatusHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.telegram.status",
            namespace: "ptilo",
            path: &["telegram", "status"],
            summary: "检查 Freya 私有数据域内的 Telegram MTProto 登录状态",
            args: &[],
            permissions: Permissions::Network,
            streaming: false,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        _input: Value,
        _sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let session_path = telegram_session_path(&ctx.profile.ptilo_db_path);
        let session_exists = session_path.as_ref().is_some_and(|p| p.is_file());
        let mut data = call_telegram(ctx, "telegram.auth.status", json!({})).await?;
        if let Some(obj) = data.as_object_mut() {
            obj.insert(
                "sessionPath".into(),
                json!(session_path.map(|p| p.display().to_string())),
            );
            obj.insert("sessionExists".into(), json!(session_exists));
        }
        Ok(data)
    }
}

// ── 2. `telegram login` ──
pub struct PtiloTelegramLoginHandler;
const TELEGRAM_LOGIN_ARGS: &[ArgSpec] = &[ArgSpec::option(
    "phone",
    "phone",
    "国际格式手机号（如 +86...；省略时从终端交互输入）",
    ArgKind::String,
)];

#[async_trait]
impl CommandHandler for PtiloTelegramLoginHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.telegram.login",
            namespace: "ptilo",
            path: &["telegram", "login"],
            summary: "交互式登录 Telegram 并将 MTProto session 写入 Freya 私有目录",
            args: TELEGRAM_LOGIN_ARGS,
            permissions: Permissions::Network,
            streaming: false,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        input: Value,
        _sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let phone = match input
            .get("phone")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            Some(p) => p.to_string(),
            None => prompt_stderr(
                "Telegram phone number (international format, e.g. +86...): ",
                true,
            )?,
        };
        let session_path = telegram_session_path(&ctx.profile.ptilo_db_path);
        let svc = open_service(ctx)?;
        let mut data = tokio::task::spawn_blocking(move || {
            let rt = tokio::runtime::Builder::new_current_thread()
                .enable_all()
                .build()
                .map_err(|e| CliError::Internal(format!("创建异步运行时失败: {e}")))?;
            rt.block_on(async move {
                let req_resp = svc
                    .dispatch_json("telegram.auth.request_code", &json!({ "phone": phone }))
                    .await
                    .map_err(|e| CliError::Backend {
                        backend: "ptilo-telegram",
                        message: e.to_string(),
                    })?;
                unwrap_telegram_response(req_resp)?;

                let code = prompt_stderr("Login code sent via Telegram: ", true)?;
                let submit_resp = svc
                    .dispatch_json("telegram.auth.submit_code", &json!({ "code": code }))
                    .await
                    .map_err(|e| CliError::Backend {
                        backend: "ptilo-telegram",
                        message: e.to_string(),
                    })?;
                let step = unwrap_telegram_response(submit_resp)?;
                if step.get("step").and_then(Value::as_str) == Some("password_required") {
                    let hint = step.get("hint").and_then(Value::as_str).unwrap_or("");
                    let prompt = if hint.is_empty() {
                        "Telegram 2FA password: ".to_string()
                    } else {
                        format!("Telegram 2FA password (hint: {hint}): ")
                    };
                    let password = prompt_stderr(&prompt, false)?;
                    let pw_resp = svc
                        .dispatch_json(
                            "telegram.auth.submit_password",
                            &json!({ "password": password }),
                        )
                        .await
                        .map_err(|e| CliError::Backend {
                            backend: "ptilo-telegram",
                            message: e.to_string(),
                        })?;
                    return unwrap_telegram_response(pw_resp);
                }
                Ok(step)
            })
        })
        .await
        .map_err(|e| CliError::Internal(format!("执行 Telegram 登录失败: {e}")))??;
        if let Some(obj) = data.as_object_mut() {
            obj.insert(
                "sessionPath".into(),
                json!(session_path.map(|p| p.display().to_string())),
            );
        }
        Ok(data)
    }
}

// ── 3. `telegram logout` ──
pub struct PtiloTelegramLogoutHandler;

#[async_trait]
impl CommandHandler for PtiloTelegramLogoutHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.telegram.logout",
            namespace: "ptilo",
            path: &["telegram", "logout"],
            summary: "登出当前 Telegram 会话并清理 Freya 私有 session.db",
            args: &[],
            permissions: Permissions::Network,
            streaming: false,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        _input: Value,
        _sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        call_telegram(ctx, "telegram.auth.logout", json!({})).await
    }
}

// ── 4. `telegram chats` ──
pub struct PtiloTelegramChatsHandler;
const TELEGRAM_CHATS_ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "query",
        "query",
        "可选：按名称/用户名搜索会话（省略则列出最近会话）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "limit",
        "limit",
        "最大返回条数（1..=100）",
        ArgKind::Integer,
    )
    .with_short('n')
    .with_default("20"),
];

#[async_trait]
impl CommandHandler for PtiloTelegramChatsHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.telegram.chats",
            namespace: "ptilo",
            path: &["telegram", "chats"],
            summary: "列出或搜索当前 Telegram 账号的会话与频道",
            args: TELEGRAM_CHATS_ARGS,
            permissions: Permissions::Network,
            streaming: false,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        input: Value,
        _sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let limit = input["limit"].as_u64().unwrap_or(20);
        if let Some(q) = input
            .get("query")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            call_telegram(
                ctx,
                "telegram.chats.search",
                json!({ "query": q, "limit": limit }),
            )
            .await
        } else {
            call_telegram(ctx, "telegram.chats.list", json!({ "limit": limit })).await
        }
    }
}

// ── 5. `telegram search` ──
pub struct PtiloTelegramSearchHandler;
const TELEGRAM_SEARCH_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("query", "消息检索关键词", ArgKind::String),
    ArgSpec::option(
        "chatId",
        "chat-id",
        "可选：限定在某个会话 ID 内搜索",
        ArgKind::Integer,
    ),
    ArgSpec::option(
        "limit",
        "limit",
        "最大返回条数（1..=100）",
        ArgKind::Integer,
    )
    .with_short('n')
    .with_default("20"),
];

#[async_trait]
impl CommandHandler for PtiloTelegramSearchHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.telegram.search",
            namespace: "ptilo",
            path: &["telegram", "search"],
            summary: "全局或在指定会话内搜索 Telegram 消息",
            args: TELEGRAM_SEARCH_ARGS,
            permissions: Permissions::Network,
            streaming: false,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        input: Value,
        _sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let query = input["query"]
            .as_str()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .ok_or_else(|| CliError::InvalidArgument("缺少检索关键词 query".into()))?;
        let limit = input["limit"].as_u64().unwrap_or(20);
        let mut params = json!({ "query": query, "limit": limit });
        if let Some(chat_id) = input.get("chatId").and_then(Value::as_i64) {
            params["chatId"] = json!(chat_id);
        }
        call_telegram(ctx, "telegram.messages.search", params).await
    }
}

// ── 6. `telegram history` ──
pub struct PtiloTelegramHistoryHandler;
const TELEGRAM_HISTORY_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "chatId",
        "目标会话 ID（如正数用户 ID 或 -100... 频道/群组 ID）",
        ArgKind::Integer,
    ),
    ArgSpec::option(
        "beforeMessageId",
        "before",
        "分页游标：返回该消息 ID 之前的历史",
        ArgKind::Integer,
    ),
    ArgSpec::option(
        "limit",
        "limit",
        "最大返回条数（1..=100）",
        ArgKind::Integer,
    )
    .with_short('n')
    .with_default("20"),
];

#[async_trait]
impl CommandHandler for PtiloTelegramHistoryHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.telegram.history",
            namespace: "ptilo",
            path: &["telegram", "history"],
            summary: "分页读取指定 Telegram 会话的历史消息",
            args: TELEGRAM_HISTORY_ARGS,
            permissions: Permissions::Network,
            streaming: false,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        input: Value,
        _sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let chat_id = input["chatId"]
            .as_i64()
            .ok_or_else(|| CliError::InvalidArgument("缺少合法整数 chatId".into()))?;
        let limit = input["limit"].as_u64().unwrap_or(20);
        let mut params = json!({ "chatId": chat_id, "limit": limit });
        if let Some(before) = input.get("beforeMessageId").and_then(Value::as_i64) {
            params["beforeMessageId"] = json!(before);
        }
        call_telegram(ctx, "telegram.messages.history", params).await
    }
}

// ── 7. `telegram send` ──
pub struct PtiloTelegramSendHandler;
const TELEGRAM_SEND_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("chatId", "目标会话 ID", ArgKind::Integer),
    ArgSpec::positional("text", "待发送的纯文本内容", ArgKind::String),
];

#[async_trait]
impl CommandHandler for PtiloTelegramSendHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.telegram.send",
            namespace: "ptilo",
            path: &["telegram", "send"],
            summary: "向指定 Telegram 会话发送文本消息",
            args: TELEGRAM_SEND_ARGS,
            permissions: Permissions::Network,
            streaming: false,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        input: Value,
        _sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let chat_id = input["chatId"]
            .as_i64()
            .ok_or_else(|| CliError::InvalidArgument("缺少合法整数 chatId".into()))?;
        let text = input["text"]
            .as_str()
            .filter(|s| !s.trim().is_empty())
            .ok_or_else(|| CliError::InvalidArgument("发送文本不能为空".into()))?;
        call_telegram(
            ctx,
            "telegram.messages.send",
            json!({ "chatId": chat_id, "text": text }),
        )
        .await
    }
}
