use async_trait::async_trait;
use serde_json::{Value, json};
use venire_cli_core::{
    ArgKind, ArgSpec, CliResult, CommandDescriptor, CommandHandler, OutputSink, Permissions,
    RuntimeContext,
};

use crate::tags_commands::call_service;

fn sanitize_dict_format_input(mut input: Value) -> Value {
    if let Some(obj) = input.as_object_mut() {
        obj.remove("format");
    }
    input
}

pub struct PtiloDictPresetsHandler;
const DICT_PRESETS_ARGS: &[ArgSpec] = &[];

#[async_trait]
impl CommandHandler for PtiloDictPresetsHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.dictionary.presets",
            namespace: "ptilo",
            path: &["dictionary", "presets"],
            summary: "列出内置上游标签词典预设源与推荐格式",
            args: DICT_PRESETS_ARGS,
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
        call_service(ctx, "dictionary.presets", json!({})).await
    }
}

pub struct PtiloDictStatusHandler;
const DICT_STATUS_ARGS: &[ArgSpec] = &[];

#[async_trait]
impl CommandHandler for PtiloDictStatusHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.dictionary.status",
            namespace: "ptilo",
            path: &["dictionary", "status"],
            summary: "查看 Ptilo 多站点词典 manifest 状态与第 3 层用户库统计",
            args: DICT_STATUS_ARGS,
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
        call_service(ctx, "dictionary.status", json!({})).await
    }
}

pub struct PtiloDictImportHandler;
const DICT_IMPORT_ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "site",
        "site",
        "目标站点命名空间（如 pixiv / danbooru / cross_links）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "inputFormat",
        "input-format",
        "输入格式（ffdkj_pixiv_sqlite / ffdkj_danbooru_sqlite / deepghs_site_tags_sqlite / jsonl_patch / po_patch / cross_links_jsonl）",
        ArgKind::String,
    ),
    ArgSpec::option("path", "path", "本地词典文件路径", ArgKind::Path),
    ArgSpec::option(
        "url",
        "url",
        "可选：从远端下载后经零信任校验导入",
        ArgKind::String,
    ),
    ArgSpec::option(
        "mirror",
        "mirror",
        "可选 GitHub 镜像策略（DIRECT / GH_PROXY / GHFAST）",
        ArgKind::String,
    ),
    ArgSpec::option("revision", "revision", "自定义版本号", ArgKind::String),
    ArgSpec::option(
        "minRows",
        "min-rows",
        "最小允许导入行数阈值",
        ArgKind::Integer,
    )
    .with_default("1"),
    ArgSpec::option(
        "noMerge",
        "no-merge",
        "禁用补丁与当前活跃版本合并",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloDictImportHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.dictionary.import",
            namespace: "ptilo",
            path: &["dictionary", "import"],
            summary: "经零信任只读校验导入第三方 SQLite / JSONL / PO 词典并原子切换",
            args: DICT_IMPORT_ARGS,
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
        let mut sanitized = sanitize_dict_format_input(input);
        if sanitized.get("noMerge").and_then(Value::as_bool) == Some(true)
            && let Some(obj) = sanitized.as_object_mut()
        {
            obj.insert("mergeWithActive".into(), json!(false));
        }
        call_service(ctx, "dictionary.import", sanitized).await
    }
}

pub struct PtiloDictSyncHandler;
const DICT_SYNC_ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "preset",
        "preset",
        "上游词典预设（如 ffdkj_pixiv / ffdkj_danbooru / deepghs_e621）",
        ArgKind::String,
    ),
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String),
    ArgSpec::option(
        "inputFormat",
        "input-format",
        "输入数据格式",
        ArgKind::String,
    ),
    ArgSpec::option("url", "url", "上游下载地址覆盖", ArgKind::String),
    ArgSpec::option(
        "mirror",
        "mirror",
        "可选 GitHub 镜像策略（DIRECT / GH_PROXY / GHFAST）",
        ArgKind::String,
    ),
    ArgSpec::option("path", "path", "本地文件覆盖", ArgKind::Path),
    ArgSpec::option("revision", "revision", "版本号", ArgKind::String),
];

#[async_trait]
impl CommandHandler for PtiloDictSyncHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.dictionary.sync",
            namespace: "ptilo",
            path: &["dictionary", "sync"],
            summary: "从上游词典源增量下载并原子发布新版词典",
            args: DICT_SYNC_ARGS,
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
        let sanitized = sanitize_dict_format_input(input);
        call_service(ctx, "dictionary.sync", sanitized).await
    }
}

pub struct PtiloDictVersionsHandler;
const DICT_VERSIONS_ARGS: &[ArgSpec] = &[ArgSpec::option(
    "site",
    "site",
    "按站点过滤历史版本",
    ArgKind::String,
)];

#[async_trait]
impl CommandHandler for PtiloDictVersionsHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.dictionary.versions",
            namespace: "ptilo",
            path: &["dictionary", "versions"],
            summary: "列出各站点词典历史校验版本与活跃指针",
            args: DICT_VERSIONS_ARGS,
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
        call_service(ctx, "dictionary.list_versions", input).await
    }
}

pub struct PtiloDictRollbackHandler;
const DICT_ROLLBACK_ARGS: &[ArgSpec] = &[
    ArgSpec::option("site", "site", "站点命名空间", ArgKind::String),
    ArgSpec::option(
        "revision",
        "revision",
        "目标版本号（省略则回退至 prev_rev）",
        ArgKind::String,
    ),
];

#[async_trait]
impl CommandHandler for PtiloDictRollbackHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.dictionary.rollback",
            namespace: "ptilo",
            path: &["dictionary", "rollback"],
            summary: "校验 SHA-256 与完整性后原子回滚词典到先前版本",
            args: DICT_ROLLBACK_ARGS,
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
        call_service(ctx, "dictionary.rollback", input).await
    }
}

pub struct PtiloDictCrossLinkBuildHandler;
const DICT_CROSSLINK_BUILD_ARGS: &[ArgSpec] = &[
    ArgSpec::option("source", "source", "源站点（默认 pixiv）", ArgKind::String)
        .with_default("pixiv"),
    ArgSpec::option(
        "target",
        "target",
        "目标站点（默认 danbooru）",
        ArgKind::String,
    )
    .with_default("danbooru"),
];

#[async_trait]
impl CommandHandler for PtiloDictCrossLinkBuildHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.dictionary.crosslink.build",
            namespace: "ptilo",
            path: &["dictionary", "crosslink", "build"],
            summary: "从已导入词典派生跨站标签映射（名称 / 别名 / Other names）",
            args: DICT_CROSSLINK_BUILD_ARGS,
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
        call_service(
            ctx,
            "dictionary.crosslink.build",
            sanitize_dict_format_input(input),
        )
        .await
    }
}
