use async_trait::async_trait;
use serde_json::{Value, json};
use venire_cli_core::{
    ArgKind, ArgSpec, CliError, CliResult, CommandDescriptor, CommandHandler, OutputSink,
    Permissions, RuntimeContext,
};

pub(crate) async fn call_service(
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
            let local =
                ptilo_engine::LocalEngine::open_with_paths(&db_path, &dict_dir, &user_db, &ops_db)
                    .map_err(|e| CliError::Backend {
                        backend: "ptilo-engine",
                        message: e.to_string(),
                    })?;
            let svc = ptilo_engine::VendorPixivService::with_local_engine(local);
            svc.dispatch_json(method, &params)
                .await
                .map_err(|e| CliError::Backend {
                    backend: "ptilo-engine",
                    message: e.to_string(),
                })
        })
    })
    .await
    .map_err(|e| CliError::Internal(format!("执行 Ptilo 引擎任务失败: {e}")))??;
    Ok(resp.get("data").cloned().unwrap_or(resp))
}

// ── 1. `tags lookup` ──
pub struct PtiloTagsLookupHandler;
const TAGS_LOOKUP_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("tag", "要查询的标签/别名/译名", ArgKind::String),
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option(
        "service",
        "service",
        "可选 Archive 服务名（如 fanbox/patreon）",
        ArgKind::String,
    ),
    ArgSpec::option("locale", "locale", "目标语言", ArgKind::String).with_default("zh_CN"),
];

#[async_trait]
impl CommandHandler for PtiloTagsLookupHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.lookup",
            namespace: "ptilo",
            path: &["tags", "lookup"],
            summary: "精确查询标签词条、规范标签、别名与来源优先级译名",
            args: TAGS_LOOKUP_ARGS,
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
        call_service(ctx, "tags.lookup", input).await
    }
}

// ── 2. `tags search` ──
pub struct PtiloTagsSearchHandler;
const TAGS_SEARCH_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "query",
        "检索关键词（支持 FTS5 与中文/英文/别名模糊检索）",
        ArgKind::String,
    ),
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option("locale", "locale", "目标语言", ArgKind::String).with_default("zh_CN"),
    ArgSpec::option("limit", "limit", "最大返回条数", ArgKind::Integer).with_default("20"),
];

#[async_trait]
impl CommandHandler for PtiloTagsSearchHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.search",
            namespace: "ptilo",
            path: &["tags", "search"],
            summary: "按 FTS5 与别名/译名索引检索引擎内的标签词条",
            args: TAGS_SEARCH_ARGS,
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
        call_service(ctx, "tags.search", input).await
    }
}

// ── 3. `tags translate` ──
pub struct PtiloTagsTranslateHandler;
const TAGS_TRANSLATE_ARGS: &[ArgSpec] = &[
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option(
        "tags",
        "tag",
        "待翻译标签（可重复多次 --tag）",
        ArgKind::StringList,
    ),
    ArgSpec::option("locale", "locale", "目标语言", ArgKind::String).with_default("zh_CN"),
    ArgSpec::option(
        "allowOnlineLookup",
        "allow-online",
        "显式允许在线查询站点原生翻译",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "allowLlmFallback",
        "allow-llm",
        "显式允许 LLM 兜底翻译（最低优先级）",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "pixivWebBaseUrl",
        "pixiv-web-base-url",
        "可选：覆盖 Pixiv Web 基址",
        ArgKind::String,
    ),
    ArgSpec::option(
        "llmProvider",
        "llm-provider",
        "可选：LLM 提供方配置 JSON",
        ArgKind::Json,
    ),
];

#[async_trait]
impl CommandHandler for PtiloTagsTranslateHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.translate",
            namespace: "ptilo",
            path: &["tags", "translate"],
            summary: "批量解析标签翻译（离线优先，默认关闭在线与 LLM 兜底）",
            args: TAGS_TRANSLATE_ARGS,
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
        if input
            .get("tags")
            .and_then(Value::as_array)
            .is_none_or(Vec::is_empty)
        {
            return Err(CliError::InvalidArgument("至少提供一个 --tag".into()));
        }
        call_service(ctx, "tags.translate_batch", input).await
    }
}

// ── 4. `tags resolve` ──
pub struct PtiloTagsResolveHandler;
const TAGS_RESOLVE_ARGS: &[ArgSpec] = &[
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option(
        "tags",
        "tag",
        "待校验标签（可重复 --tag）",
        ArgKind::StringList,
    ),
    ArgSpec::option(
        "mode",
        "mode",
        "解析策略（strict_raw/resolve_to_canonical/allow_display_for_pixiv_bookmarks）",
        ArgKind::String,
    )
    .with_default("strict_raw"),
    ArgSpec::option("locale", "locale", "语言", ArgKind::String).with_default("zh_CN"),
];

#[async_trait]
impl CommandHandler for PtiloTagsResolveHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.resolve",
            namespace: "ptilo",
            path: &["tags", "resolve"],
            summary: "运行远端原始标签守卫预检，拦截未映射中文或歧义别名",
            args: TAGS_RESOLVE_ARGS,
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
        if input
            .get("tags")
            .and_then(Value::as_array)
            .is_none_or(Vec::is_empty)
        {
            return Err(CliError::InvalidArgument("至少提供一个 --tag".into()));
        }
        call_service(ctx, "tags.resolve_for_remote", input).await
    }
}

// ── 5. `tags override set|delete|list` ──
pub struct PtiloTagsOverrideSetHandler;
const TAGS_OVERRIDE_SET_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("rawTag", "原始站内标签", ArgKind::String),
    ArgSpec::positional("displayName", "人工中文显示译名", ArgKind::String),
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option("locale", "locale", "语言", ArgKind::String).with_default("zh_CN"),
    ArgSpec::option(
        "isLocked",
        "locked",
        "锁定最高优先级（100）",
        ArgKind::Boolean,
    ),
    ArgSpec::option("note", "note", "修订说明", ArgKind::String),
];

#[async_trait]
impl CommandHandler for PtiloTagsOverrideSetHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.override.set",
            namespace: "ptilo",
            path: &["tags", "override", "set"],
            summary: "在第 3 层用户库保存标签人工译名覆盖（不被公共词典升级覆盖）",
            args: TAGS_OVERRIDE_SET_ARGS,
            permissions: Permissions::LocalFsWrite,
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
        call_service(ctx, "dictionary.override.set", input).await
    }
}

pub struct PtiloTagsOverrideDeleteHandler;
const TAGS_OVERRIDE_DEL_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("rawTag", "原始站内标签", ArgKind::String),
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option("locale", "locale", "语言", ArgKind::String).with_default("zh_CN"),
];

#[async_trait]
impl CommandHandler for PtiloTagsOverrideDeleteHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.override.delete",
            namespace: "ptilo",
            path: &["tags", "override", "delete"],
            summary: "删除指定用户标签译名覆盖",
            args: TAGS_OVERRIDE_DEL_ARGS,
            permissions: Permissions::LocalFsWrite,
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
        call_service(ctx, "dictionary.override.delete", input).await
    }
}

pub struct PtiloTagsOverrideListHandler;
const TAGS_OVERRIDE_LIST_ARGS: &[ArgSpec] = &[
    ArgSpec::option("site", "site", "按站点过滤", ArgKind::String),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option("locale", "locale", "按语言过滤", ArgKind::String),
];

#[async_trait]
impl CommandHandler for PtiloTagsOverrideListHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.override.list",
            namespace: "ptilo",
            path: &["tags", "override", "list"],
            summary: "列出用户自定义标签译名覆盖列表",
            args: TAGS_OVERRIDE_LIST_ARGS,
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
        call_service(ctx, "dictionary.override.list", input).await
    }
}

// ── 6. `tags alias add|delete` ──
pub struct PtiloTagsAliasAddHandler;
const TAGS_ALIAS_ADD_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("alias", "检索别名", ArgKind::String),
    ArgSpec::positional("targetCanonical", "指向的规范站内标签", ArgKind::String),
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option("locale", "locale", "语言", ArgKind::String).with_default("zh_CN"),
];

#[async_trait]
impl CommandHandler for PtiloTagsAliasAddHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.alias.add",
            namespace: "ptilo",
            path: &["tags", "alias", "add"],
            summary: "添加用户自定义标签检索别名（不污染展示译名）",
            args: TAGS_ALIAS_ADD_ARGS,
            permissions: Permissions::LocalFsWrite,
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
        call_service(ctx, "dictionary.alias.add", input).await
    }
}

pub struct PtiloTagsAliasDeleteHandler;
const TAGS_ALIAS_DEL_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("alias", "检索别名", ArgKind::String),
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option("locale", "locale", "语言", ArgKind::String).with_default("zh_CN"),
];

#[async_trait]
impl CommandHandler for PtiloTagsAliasDeleteHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.alias.delete",
            namespace: "ptilo",
            path: &["tags", "alias", "delete"],
            summary: "删除用户自定义标签检索别名",
            args: TAGS_ALIAS_DEL_ARGS,
            permissions: Permissions::LocalFsWrite,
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
        call_service(ctx, "dictionary.alias.delete", input).await
    }
}
// ── `tags correspond`：跨站标签对应（Pixiv ⇄ Danbooru 映射层） ──
pub struct PtiloTagsCorrespondHandler;
const TAGS_CORRESPOND_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("tag", "要解析的标签", ArgKind::String),
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option("locale", "locale", "目标语言", ArgKind::String).with_default("zh_CN"),
    ArgSpec::option(
        "target",
        "target",
        "目标站点（可重复；缺省使用映射层全部站点）",
        ArgKind::StringList,
    ),
];

#[async_trait]
impl CommandHandler for PtiloTagsCorrespondHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.correspond",
            namespace: "ptilo",
            path: &["tags", "correspond"],
            summary: "解析标签并返回跨站对应词条（Danbooru 分类/别名/Other names/热度）",
            args: TAGS_CORRESPOND_ARGS,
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
        call_service(ctx, "tags.correspond", input).await
    }
}
