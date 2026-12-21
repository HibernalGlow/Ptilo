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

// ── 7. `tags sites list|set|sync|export|import`：跨站收藏/屏蔽标签管理与本地 JSON 双向读写 ──

pub struct PtiloTagsSitesListHandler;

#[async_trait]
impl CommandHandler for PtiloTagsSitesListHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.sites.list",
            namespace: "ptilo",
            path: &["tags", "sites", "list"],
            summary: "列出各站点及共享 Booru 词典桶的收藏/屏蔽标签、搜索历史活跃站点与默认同步目标",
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
        let mut data = call_service(ctx, "tags.sites.list", json!({})).await?;
        let favs = call_service(ctx, "tags.favorites.list", json!({})).await?;
        if let Some(obj) = data.as_object_mut() {
            obj.insert("pixivFavorites".into(), favs["tags"].clone());
            let default_file = ctx
                .profile
                .ptilo_db_path
                .parent()
                .and_then(|p| p.parent())
                .unwrap_or_else(|| ctx.profile.freya_root.as_path())
                .join("site_favorite_tags.json");
            obj.insert(
                "defaultFilePath".into(),
                json!(default_file.display().to_string()),
            );
        }
        Ok(data)
    }
}

pub struct PtiloTagsSitesSetHandler;
const TAGS_SITES_SET_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "sourceId",
        "站点或共享词典桶（如 pixiv / booru / danbooru / pawchive）",
        ArgKind::String,
    ),
    ArgSpec::positional("tag", "要添加或移除的标签", ArgKind::String),
    ArgSpec::option(
        "kind",
        "kind",
        "标签类型（favorites 或 muted）",
        ArgKind::String,
    )
    .with_default("favorites"),
    ArgSpec::option("remove", "remove", "移除该标签而非添加", ArgKind::Boolean),
];

#[async_trait]
impl CommandHandler for PtiloTagsSitesSetHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.sites.set",
            namespace: "ptilo",
            path: &["tags", "sites", "set"],
            summary: "直接添加或移除指定站点（或共享 booru 桶）的收藏/屏蔽标签",
            args: TAGS_SITES_SET_ARGS,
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
        let enabled = !input["remove"].as_bool().unwrap_or(false);
        call_service(
            ctx,
            "tags.sites.set",
            json!({
                "sourceId": input["sourceId"],
                "kind": input["kind"].as_str().unwrap_or("favorites"),
                "tag": input["tag"],
                "enabled": enabled,
            }),
        )
        .await
    }
}

pub struct PtiloTagsSitesSyncHandler;
const TAGS_SITES_SYNC_ARGS: &[ArgSpec] = &[
    ArgSpec::option("sourceId", "source", "来源站点（默认 pixiv）", ArgKind::String)
        .with_default("pixiv"),
    ArgSpec::option(
        "targets",
        "target",
        "目标站点（可重复；缺省自动取有过搜索历史的站点，Booru 站共享 booru 词典桶）",
        ArgKind::StringList,
    ),
    ArgSpec::option(
        "kind",
        "kind",
        "标签类型（favorites 或 muted）",
        ArgKind::String,
    )
    .with_default("favorites"),
    ArgSpec::option(
        "noShareBooru",
        "no-share-booru",
        "禁用同词典 Booru 站点共享桶，按站点分别写入",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "autoSelectFirst",
        "auto-first",
        "遇多候选歧义时自动采用首个词典候选",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "dryRun",
        "dry-run",
        "仅预览词典翻译与同步计划，不写入数据库",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloTagsSitesSyncHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.sites.sync",
            namespace: "ptilo",
            path: &["tags", "sites", "sync"],
            summary: "通过本地翻译词典批量同步收藏/屏蔽标签到活跃站点（默认仅同步有过搜索历史的站点且 Booru 共享词典）",
            args: TAGS_SITES_SYNC_ARGS,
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
        let mut params = json!({
            "sourceId": input["sourceId"].as_str().unwrap_or("pixiv"),
            "kind": input["kind"].as_str().unwrap_or("favorites"),
            "shareBooruDialect": !input["noShareBooru"].as_bool().unwrap_or(false),
            "autoSelectFirst": input["autoSelectFirst"].as_bool().unwrap_or(false),
            "dryRun": input["dryRun"].as_bool().unwrap_or(false),
        });
        if let Some(arr) = input.get("targets").and_then(Value::as_array)
            && !arr.is_empty()
        {
            params["targets"] = Value::Array(arr.clone());
        }
        call_service(ctx, "tags.sites.sync_all", params).await
    }
}

pub struct PtiloTagsSitesExportHandler;
const TAGS_SITES_EXPORT_ARGS: &[ArgSpec] = &[ArgSpec::option(
    "path",
    "path",
    "导出 JSON 文件路径（缺省为 ~/.freya/projects/ptilo/site_favorite_tags.json）",
    ArgKind::String,
)];

#[async_trait]
impl CommandHandler for PtiloTagsSitesExportHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.sites.export",
            namespace: "ptilo",
            path: &["tags", "sites", "export"],
            summary: "导出各站点与共享 Booru 词典收藏标签为本地 JSON（方便 Agent 或人工直接编辑）",
            args: TAGS_SITES_EXPORT_ARGS,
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
        call_service(ctx, "tags.sites.export_file", input).await
    }
}

pub struct PtiloTagsSitesImportHandler;
const TAGS_SITES_IMPORT_ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "path",
        "path",
        "待导入的本地 JSON 文件路径（缺省为 ~/.freya/projects/ptilo/site_favorite_tags.json）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "replace",
        "replace",
        "用文件中的列表全量替换对应站点标签（默认增量合并）",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloTagsSitesImportHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.tags.sites.import",
            namespace: "ptilo",
            path: &["tags", "sites", "import"],
            summary: "将编辑后的本地站点收藏标签 JSON 导入回数据库",
            args: TAGS_SITES_IMPORT_ARGS,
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
        call_service(ctx, "tags.sites.import_file", input).await
    }
}
