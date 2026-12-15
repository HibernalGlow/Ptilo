use std::path::PathBuf;

use async_trait::async_trait;
use ptilo_engine::{
    LocalEngine,
    ffi::{ProductionXService, dispatch_x_with_local, new_production_x_service},
};
use serde_json::{Value, json};
use venire_cli_core::{
    ArgKind, ArgSpec, CliError, CliResult, CommandDescriptor, CommandHandler, OutputSink,
    Permissions, RuntimeContext,
};

/// 仅用于进程内无 WebDAV 配置时的本地临时封装键（不持久化、不输出）。
const EPHEMERAL_CLI_SEAL_KEY: &str = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

struct SessionSource {
    cookies_path: Option<String>,
    pull_remote: bool,
    from_browser: bool,
    browser: Option<String>,
    profile_id: Option<String>,
}

fn unwrap_x_response(resp: Value) -> CliResult<Value> {
    if resp.get("ok").and_then(Value::as_bool) == Some(true) {
        return Ok(resp.get("data").cloned().unwrap_or_else(|| json!({})));
    }
    let code = resp
        .pointer("/error/code")
        .and_then(Value::as_str)
        .unwrap_or("X_ERROR");
    let message = resp
        .pointer("/error/message")
        .and_then(Value::as_str)
        .unwrap_or(code);
    Err(CliError::Backend {
        backend: "ptilo-x",
        message: if message == code {
            code.to_string()
        } else {
            format!("{code}: {message}")
        },
    })
}

fn open_optional_local(ctx: &RuntimeContext) -> Option<LocalEngine> {
    if !ctx.profile.ptilo_db_path.is_file() {
        return None;
    }
    LocalEngine::open_with_paths(
        &ctx.profile.ptilo_db_path,
        &ctx.profile.ptilo_dictionaries_dir,
        &ctx.profile.ptilo_tag_user_db_path,
        &ctx.profile.ptilo_agent_ops_db_path,
    )
    .ok()
}

async fn resolve_session_ref(
    local: Option<&LocalEngine>,
    x_service: &ProductionXService,
    source: &SessionSource,
) -> CliResult<Option<String>> {
    if let Some(path) = source
        .cookies_path
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        let raw = std::fs::read_to_string(PathBuf::from(path)).map_err(|e| {
            CliError::InvalidArgument(format!("读取 Cookie 文件失败 ({path}): {e}"))
        })?;
        let resp = dispatch_x_with_local(
            local,
            x_service,
            "x.session.importBrowserJson",
            json!({
                "key": EPHEMERAL_CLI_SEAL_KEY,
                "browserJson": raw,
            }),
        )
        .await;
        let data = unwrap_x_response(resp)?;
        let session_ref = data["sessionRef"]
            .as_str()
            .ok_or_else(|| CliError::Backend {
                backend: "ptilo-x",
                message: "导入会话未返回 sessionRef".into(),
            })?;
        return Ok(Some(session_ref.to_string()));
    }
    if source.from_browser || source.profile_id.is_some() || source.browser.is_some() {
        let resp = dispatch_x_with_local(
            local,
            x_service,
            "x.session.importFromBrowser",
            json!({
                "key": EPHEMERAL_CLI_SEAL_KEY,
                "browser": source.browser,
                "profileId": source.profile_id,
            }),
        )
        .await;
        let data = unwrap_x_response(resp)?;
        let session_ref = data["sessionRef"]
            .as_str()
            .ok_or_else(|| CliError::Backend {
                backend: "ptilo-x",
                message: "从浏览器读取会话未返回 sessionRef".into(),
            })?;
        return Ok(Some(session_ref.to_string()));
    }
    if source.pull_remote {
        let resp = dispatch_x_with_local(local, x_service, "x.session.pull", json!({})).await;
        let data = unwrap_x_response(resp)?;
        let session_ref = data["sessionRef"]
            .as_str()
            .ok_or_else(|| CliError::Backend {
                backend: "ptilo-x",
                message: "远端拉取会话未返回 sessionRef".into(),
            })?;
        return Ok(Some(session_ref.to_string()));
    }
    Ok(None)
}

async fn run_x_call(
    ctx: &RuntimeContext,
    method: &'static str,
    mut params: Value,
    source: SessionSource,
) -> CliResult<Value> {
    let local = open_optional_local(ctx);
    tokio::task::spawn_blocking(move || {
        let rt = tokio::runtime::Builder::new_current_thread()
            .enable_all()
            .build()
            .map_err(|e| CliError::Internal(format!("创建异步运行时失败: {e}")))?;
        rt.block_on(async move {
            let x_service = new_production_x_service();
            if let Some(session_ref) =
                resolve_session_ref(local.as_ref(), &x_service, &source).await?
            {
                params["sessionRef"] = json!(session_ref);
            }
            let resp = dispatch_x_with_local(local.as_ref(), &x_service, method, params).await;
            unwrap_x_response(resp)
        })
    })
    .await
    .map_err(|e| CliError::Internal(format!("执行 X 适配器任务失败: {e}")))?
}

fn extract_session_opts(input: &Value) -> SessionSource {
    let cookies_path = input
        .get("cookies")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned);
    let pull_remote = input.get("pull").and_then(Value::as_bool).unwrap_or(false);
    let from_browser = input
        .get("from_browser")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let browser = input
        .get("browser")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned);
    let profile_id = input
        .get("profile")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned);
    SessionSource {
        cookies_path,
        pull_remote,
        from_browser,
        browser,
        profile_id,
    }
}

// ── 0. `x browser-profiles` ──
pub struct PtiloXBrowserProfilesHandler;

#[async_trait]
impl CommandHandler for PtiloXBrowserProfilesHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.browser_profiles",
            namespace: "ptilo",
            path: &["x", "browser-profiles"],
            summary: "列出本机可发现的桌面浏览器 Profile（不读取钥匙串与 Cookie）",
            args: &[],
            permissions: Permissions::ReadOnly,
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
        run_x_call(
            ctx,
            "x.browser.profiles",
            json!({}),
            SessionSource {
                cookies_path: None,
                pull_remote: false,
                from_browser: false,
                browser: None,
                profile_id: None,
            },
        )
        .await
    }
}

// ── 0.5. `x login` ──
pub struct PtiloXLoginHandler;
const X_LOGIN_ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "open",
        "open",
        "在系统默认浏览器打开 https://x.com/i/flow/login 登录页",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "browser",
        "browser",
        "指定浏览器（auto/chrome/arc/dia/brave/edge/vivaldi/chromium/firefox）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "profile",
        "profile",
        "指定浏览器 Profile ID（可先通过 `ptilo x browser-profiles` 查看）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "push",
        "push",
        "导入后立即加密推送至已配置的 WebDAV（/ptilo-x/session.v1.json）",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "skip_verify",
        "skip-verify",
        "跳过在线 x.account 校验（仅验证本地 Cookie 提取与密封）",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloXLoginHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.login",
            namespace: "ptilo",
            path: &["x", "login"],
            summary: "打开系统浏览器登录 X 并自动从本机浏览器 Profile 获取会话",
            args: X_LOGIN_ARGS,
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
        let should_open = input.get("open").and_then(Value::as_bool).unwrap_or(false);
        let browser = input
            .get("browser")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned);
        let profile_id = input
            .get("profile")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(ToOwned::to_owned);
        let push = input.get("push").and_then(Value::as_bool).unwrap_or(false);
        let skip_verify = input
            .get("skip_verify")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let local = open_optional_local(ctx);

        tokio::task::spawn_blocking(move || {
            let rt = tokio::runtime::Builder::new_current_thread()
                .enable_all()
                .build()
                .map_err(|e| CliError::Internal(format!("创建异步运行时失败: {e}")))?;
            rt.block_on(async move {
                let x_service = new_production_x_service();
                let mut opened_url: Option<String> = None;
                if should_open {
                    let open_resp = dispatch_x_with_local(
                        local.as_ref(),
                        &x_service,
                        "x.browser.open",
                        json!({}),
                    )
                    .await;
                    let open_data = unwrap_x_response(open_resp)?;
                    opened_url = open_data["url"].as_str().map(ToOwned::to_owned);
                }

                let import_resp = dispatch_x_with_local(
                    local.as_ref(),
                    &x_service,
                    "x.session.importFromBrowser",
                    json!({
                        "key": EPHEMERAL_CLI_SEAL_KEY,
                        "browser": browser,
                        "profileId": profile_id,
                    }),
                )
                .await;

                if import_resp.get("ok").and_then(Value::as_bool) != Some(true) {
                    if let Some(url) = opened_url {
                        return Ok(json!({
                            "opened": true,
                            "url": url,
                            "authenticated": false,
                            "hint": "已在系统浏览器打开 X 登录页；登录完成后再次运行 `ptilo x login` 即可自动读取会话。",
                        }));
                    }
                    return unwrap_x_response(import_resp);
                }

                let data = unwrap_x_response(import_resp)?;
                let session_ref = data["sessionRef"].as_str().unwrap_or_default().to_owned();
                let browser_label = data["browser"].as_str().unwrap_or_default().to_owned();
                let matched_profile = data["profileId"].as_str().unwrap_or_default().to_owned();
                let has_webdav_key = data.get("key").and_then(Value::as_str).is_some();

                let mut pushed = false;
                if push {
                    if !has_webdav_key {
                        return Err(CliError::Backend {
                            backend: "ptilo-x",
                            message: "未检测到 HTTPS WebDAV 同步配置，无法推送 X 加密会话".into(),
                        });
                    }
                    let push_resp = dispatch_x_with_local(
                        local.as_ref(),
                        &x_service,
                        "x.session.push",
                        json!({ "envelope": data["envelope"].clone() }),
                    )
                    .await;
                    unwrap_x_response(push_resp)?;
                    pushed = true;
                }

                let caps_resp = dispatch_x_with_local(
                    local.as_ref(),
                    &x_service,
                    "x.capabilities",
                    json!({ "sessionRef": session_ref }),
                )
                .await;
                let capabilities = unwrap_x_response(caps_resp)?;

                let account = if skip_verify {
                    Value::Null
                } else {
                    let acc_resp = dispatch_x_with_local(
                        local.as_ref(),
                        &x_service,
                        "x.account",
                        json!({ "sessionRef": session_ref }),
                    )
                    .await;
                    unwrap_x_response(acc_resp)?
                };

                Ok(json!({
                    "opened": opened_url.is_some(),
                    "url": opened_url,
                    "authenticated": true,
                    "browser": browser_label,
                    "profileId": matched_profile,
                    "pushed": pushed,
                    "hasWebDavSyncKey": has_webdav_key,
                    "capabilities": capabilities,
                    "account": account,
                }))
            })
        })
        .await
        .map_err(|e| CliError::Internal(format!("执行 X 浏览器登录失败: {e}")))?
    }
}

// ── 1. `x capabilities` ──
pub struct PtiloXCapabilitiesHandler;
const X_CAPABILITIES_ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "cookies",
        "cookies",
        "可选：Cookie Editor JSON 文件路径（用于验证认证态）",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "pull",
        "pull",
        "可选：从已配置的 WebDAV 同步拉取加密 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "from_browser",
        "from-browser",
        "可选：从本机桌面浏览器自动读取 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "browser",
        "browser",
        "可选：指定浏览器（auto/chrome/arc/dia/brave/edge/vivaldi/chromium/firefox）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "profile",
        "profile",
        "可选：指定浏览器 Profile ID",
        ArgKind::String,
    ),
];

#[async_trait]
impl CommandHandler for PtiloXCapabilitiesHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.capabilities",
            namespace: "ptilo",
            path: &["x", "capabilities"],
            summary: "检查 X 后端可用性与当前能力",
            args: X_CAPABILITIES_ARGS,
            permissions: Permissions::ReadOnly,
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
        run_x_call(
            ctx,
            "x.capabilities",
            json!({}),
            extract_session_opts(&input),
        )
        .await
    }
}

// ── 2. `x session import` ──
pub struct PtiloXSessionImportHandler;
const X_SESSION_IMPORT_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "cookies",
        "Cookie Editor JSON 文件路径（包含 auth_token 与 ct0）",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "push",
        "push",
        "导入校验后立即加密上传至已配置的 WebDAV（/ptilo-x/session.v1.json）",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloXSessionImportHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.session.import",
            namespace: "ptilo",
            path: &["x", "session", "import"],
            summary: "校验 X Cookie Editor JSON 并可选加密推送至 WebDAV 跨设备同步",
            args: X_SESSION_IMPORT_ARGS,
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
        let path = input["cookies"]
            .as_str()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .ok_or_else(|| CliError::InvalidArgument("缺少 Cookie JSON 文件路径".into()))?;
        let push = input.get("push").and_then(Value::as_bool).unwrap_or(false);
        let raw = std::fs::read_to_string(PathBuf::from(path)).map_err(|e| {
            CliError::InvalidArgument(format!("读取 Cookie 文件失败 ({path}): {e}"))
        })?;
        let local = open_optional_local(ctx);

        tokio::task::spawn_blocking(move || {
            let rt = tokio::runtime::Builder::new_current_thread()
                .enable_all()
                .build()
                .map_err(|e| CliError::Internal(format!("创建异步运行时失败: {e}")))?;
            rt.block_on(async move {
                let x_service = new_production_x_service();
                let resp = dispatch_x_with_local(
                    local.as_ref(),
                    &x_service,
                    "x.session.importBrowserJson",
                    json!({
                        "key": EPHEMERAL_CLI_SEAL_KEY,
                        "browserJson": raw,
                    }),
                )
                .await;
                let data = unwrap_x_response(resp)?;
                let has_webdav_key = data.get("key").and_then(Value::as_str).is_some();
                let mut pushed = false;
                if push {
                    if !has_webdav_key {
                        return Err(CliError::Backend {
                            backend: "ptilo-x",
                            message: "未检测到 HTTPS WebDAV 同步配置，无法推送 X 加密会话".into(),
                        });
                    }
                    let push_resp = dispatch_x_with_local(
                        local.as_ref(),
                        &x_service,
                        "x.session.push",
                        json!({ "envelope": data["envelope"].clone() }),
                    )
                    .await;
                    unwrap_x_response(push_resp)?;
                    pushed = true;
                }
                // 严禁输出原始 Cookie、派生密钥或密文信封。
                Ok(json!({
                    "imported": true,
                    "pushed": pushed,
                    "hasWebDavSyncKey": has_webdav_key,
                }))
            })
        })
        .await
        .map_err(|e| CliError::Internal(format!("执行 X 会话导入失败: {e}")))?
    }
}

// ── 3. `x session pull` ──
pub struct PtiloXSessionPullHandler;

#[async_trait]
impl CommandHandler for PtiloXSessionPullHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.session.pull",
            namespace: "ptilo",
            path: &["x", "session", "pull"],
            summary: "从已配置的 WebDAV 拉取并验证解密 X 加密会话",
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
        let caps = run_x_call(
            ctx,
            "x.capabilities",
            json!({}),
            SessionSource {
                cookies_path: None,
                pull_remote: true,
                from_browser: false,
                browser: None,
                profile_id: None,
            },
        )
        .await?;
        Ok(json!({
            "restored": true,
            "capabilities": caps,
        }))
    }
}

// ── 4. `x session remove-remote` ──
pub struct PtiloXSessionRemoveRemoteHandler;

#[async_trait]
impl CommandHandler for PtiloXSessionRemoveRemoteHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.session.remove_remote",
            namespace: "ptilo",
            path: &["x", "session", "remove-remote"],
            summary: "删除 WebDAV 远端的 X 加密会话文件",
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
        run_x_call(
            ctx,
            "x.session.removeRemote",
            json!({}),
            SessionSource {
                cookies_path: None,
                pull_remote: false,
                from_browser: false,
                browser: None,
                profile_id: None,
            },
        )
        .await
    }
}

// ── 5. `x account` ──
pub struct PtiloXAccountHandler;
const X_ACCOUNT_ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "cookies",
        "cookies",
        "Cookie Editor JSON 文件路径",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "pull",
        "pull",
        "从已配置的 WebDAV 拉取加密 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "from_browser",
        "from-browser",
        "从本机桌面浏览器自动读取 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "browser",
        "browser",
        "指定浏览器（auto/chrome/arc/dia/brave/edge/vivaldi/chromium/firefox）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "profile",
        "profile",
        "指定浏览器 Profile ID",
        ArgKind::String,
    ),
];

#[async_trait]
impl CommandHandler for PtiloXAccountHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.account",
            namespace: "ptilo",
            path: &["x", "account"],
            summary: "查询当前 X 账号信息（纯 Rust Twikit 传输层）",
            args: X_ACCOUNT_ARGS,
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
        run_x_call(ctx, "x.account", json!({}), extract_session_opts(&input)).await
    }
}

// ── 6. `x search-posts` ──
pub struct PtiloXSearchPostsHandler;
const X_SEARCH_POSTS_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("query", "推文搜索关键词", ArgKind::String),
    ArgSpec::option("limit", "limit", "最大返回条数", ArgKind::Integer)
        .with_short('n')
        .with_default("20"),
    ArgSpec::option("cursor", "cursor", "可选分页游标", ArgKind::String),
    ArgSpec::option(
        "cookies",
        "cookies",
        "Cookie Editor JSON 文件路径",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "pull",
        "pull",
        "从已配置的 WebDAV 拉取加密 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "from_browser",
        "from-browser",
        "从本机桌面浏览器自动读取 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option("browser", "browser", "指定浏览器", ArgKind::String),
    ArgSpec::option(
        "profile",
        "profile",
        "指定浏览器 Profile ID",
        ArgKind::String,
    ),
];

#[async_trait]
impl CommandHandler for PtiloXSearchPostsHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.search_posts",
            namespace: "ptilo",
            path: &["x", "search-posts"],
            summary: "搜索 X 帖子（纯 Rust Twikit 传输层）",
            args: X_SEARCH_POSTS_ARGS,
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
        let cursor = input
            .get("cursor")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty());
        run_x_call(
            ctx,
            "x.searchPosts",
            json!({ "query": query, "limit": limit, "cursor": cursor }),
            extract_session_opts(&input),
        )
        .await
    }
}

// ── 7. `x search-users` ──
pub struct PtiloXSearchUsersHandler;
const X_SEARCH_USERS_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("query", "用户搜索关键词", ArgKind::String),
    ArgSpec::option("limit", "limit", "最大返回条数", ArgKind::Integer)
        .with_short('n')
        .with_default("20"),
    ArgSpec::option("cursor", "cursor", "可选分页游标", ArgKind::String),
    ArgSpec::option(
        "cookies",
        "cookies",
        "Cookie Editor JSON 文件路径",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "pull",
        "pull",
        "从已配置的 WebDAV 拉取加密 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "from_browser",
        "from-browser",
        "从本机桌面浏览器自动读取 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option("browser", "browser", "指定浏览器", ArgKind::String),
    ArgSpec::option(
        "profile",
        "profile",
        "指定浏览器 Profile ID",
        ArgKind::String,
    ),
];

#[async_trait]
impl CommandHandler for PtiloXSearchUsersHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.search_users",
            namespace: "ptilo",
            path: &["x", "search-users"],
            summary: "搜索 X 用户（纯 Rust Twikit 传输层）",
            args: X_SEARCH_USERS_ARGS,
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
        let cursor = input
            .get("cursor")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty());
        run_x_call(
            ctx,
            "x.searchUsers",
            json!({ "query": query, "limit": limit, "cursor": cursor }),
            extract_session_opts(&input),
        )
        .await
    }
}

// ── 8. `x timeline` ──
pub struct PtiloXTimelineHandler;
const X_TIMELINE_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "userId",
        "feed=user 时的目标用户 ID 或 handle",
        ArgKind::String,
    )
    .optional(),
    ArgSpec::option(
        "feed",
        "feed",
        "时间线类型（user / home / following）",
        ArgKind::String,
    )
    .with_default("user")
    .with_choices(&["user", "home", "following"]),
    ArgSpec::option("limit", "limit", "最大返回条数", ArgKind::Integer)
        .with_short('n')
        .with_default("20"),
    ArgSpec::option("cursor", "cursor", "可选分页游标", ArgKind::String),
    ArgSpec::option(
        "cookies",
        "cookies",
        "Cookie Editor JSON 文件路径",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "pull",
        "pull",
        "从已配置的 WebDAV 拉取加密 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "from_browser",
        "from-browser",
        "从本机桌面浏览器自动读取 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option("browser", "browser", "指定浏览器", ArgKind::String),
    ArgSpec::option(
        "profile",
        "profile",
        "指定浏览器 Profile ID",
        ArgKind::String,
    ),
];

fn timeline_call(feed: &str, user_id: Option<&str>) -> CliResult<(&'static str, Value)> {
    match feed {
        "home" => Ok(("x.homeTimeline", json!({}))),
        "following" => Ok(("x.followingTimeline", json!({}))),
        "user" => {
            let user_id = user_id
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| CliError::InvalidArgument("feed=user 时必须提供 userId".into()))?;
            Ok(("x.userTimeline", json!({ "userId": user_id })))
        }
        _ => Err(CliError::InvalidArgument(
            "feed 仅支持 user / home / following".into(),
        )),
    }
}

#[async_trait]
impl CommandHandler for PtiloXTimelineHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.timeline",
            namespace: "ptilo",
            path: &["x", "timeline"],
            summary: "读取 X 用户、Home 或 Following 时间线（纯 Rust Twikit 传输层）",
            args: X_TIMELINE_ARGS,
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
        let feed = input
            .get("feed")
            .and_then(Value::as_str)
            .unwrap_or("user")
            .trim();
        let user_id = input["userId"]
            .as_str()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        let (method, mut params) = timeline_call(feed, user_id)?;
        let limit = input["limit"].as_u64().unwrap_or(20);
        let cursor = input
            .get("cursor")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty());
        let mut params = params;
        params["limit"] = json!(limit);
        params["cursor"] = json!(cursor);
        run_x_call(ctx, method, params, extract_session_opts(&input)).await
    }
}

#[cfg(test)]
mod x_timeline_tests {
    use super::*;

    #[test]
    fn timeline_feed_selects_only_read_operations_and_validates_user_target() {
        assert_eq!(timeline_call("home", None).unwrap().0, "x.homeTimeline");
        assert_eq!(
            timeline_call("following", None).unwrap().0,
            "x.followingTimeline"
        );
        let (method, params) = timeline_call("user", Some(" 123 ")).unwrap();
        assert_eq!(method, "x.userTimeline");
        assert_eq!(params["userId"], "123");
        assert!(timeline_call("user", None).is_err());
        assert!(timeline_call("unknown", None).is_err());
    }
}

// ── 9. `x action` ──
pub struct PtiloXActionHandler;
const X_ACTION_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "action",
        "互动动作（like / unlike / follow / unfollow）",
        ArgKind::String,
    ),
    ArgSpec::positional("targetId", "目标帖子 ID 或用户 ID", ArgKind::String),
    ArgSpec::option(
        "cookies",
        "cookies",
        "Cookie Editor JSON 文件路径",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "pull",
        "pull",
        "从已配置的 WebDAV 拉取加密 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "from_browser",
        "from-browser",
        "从本机桌面浏览器自动读取 X 会话",
        ArgKind::Boolean,
    ),
    ArgSpec::option("browser", "browser", "指定浏览器", ArgKind::String),
    ArgSpec::option(
        "profile",
        "profile",
        "指定浏览器 Profile ID",
        ArgKind::String,
    ),
];

#[async_trait]
impl CommandHandler for PtiloXActionHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.x.action",
            namespace: "ptilo",
            path: &["x", "action"],
            summary: "执行 X 点赞或关注动作（纯 Rust Twikit 传输层）",
            args: X_ACTION_ARGS,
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
        let method = match input["action"].as_str().map(str::trim) {
            Some("like") => "x.like",
            Some("unlike") => "x.unlike",
            Some("follow") => "x.follow",
            Some("unfollow") => "x.unfollow",
            _ => {
                return Err(CliError::InvalidArgument(
                    "action 仅支持 like / unlike / follow / unfollow".into(),
                ));
            }
        };
        let target_id = input["targetId"]
            .as_str()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .ok_or_else(|| CliError::InvalidArgument("缺少 targetId".into()))?;
        run_x_call(
            ctx,
            method,
            json!({ "targetId": target_id }),
            extract_session_opts(&input),
        )
        .await
    }
}
