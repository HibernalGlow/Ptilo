use async_trait::async_trait;
use serde_json::{Value, json};
use venire_cli_core::{
    ArgKind, ArgSpec, CliError, CliResult, CommandDescriptor, CommandHandler, OutputSink,
    Permissions, RuntimeContext,
};

use crate::tags_commands::call_service;

pub struct PtiloBookmarksListHandler;
const BM_LIST_ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "source",
        "source",
        "数据源（pixiv / danbooru / pawchive 等）",
        ArgKind::String,
    )
    .with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option(
        "restrict",
        "restrict",
        "Pixiv 可见性（public / private）",
        ArgKind::String,
    )
    .with_default("public"),
    ArgSpec::option("tag", "tag", "按原始标签过滤", ArgKind::String),
    ArgSpec::option(
        "localTag",
        "local-tag",
        "按第 3 层本地组织标签过滤",
        ArgKind::String,
    ),
    ArgSpec::option("limit", "limit", "最大返回条数", ArgKind::Integer).with_default("50"),
    ArgSpec::option("remote", "remote", "从远端实时拉取", ArgKind::Boolean),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksListHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.list",
            namespace: "ptilo",
            path: &["bookmarks", "list"],
            summary: "跨站点列出收藏并附带翻译展示与本地组织标签",
            args: BM_LIST_ARGS,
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
        call_service(ctx, "bookmarks.list", input).await
    }
}

pub struct PtiloBookmarksInspectHandler;
const BM_INSPECT_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("workId", "作品 ID", ArgKind::String),
    ArgSpec::option("source", "source", "数据源", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option("locale", "locale", "译名语言", ArgKind::String).with_default("zh_CN"),
    ArgSpec::option(
        "offline",
        "offline",
        "仅读取本地镜像而不访问远端",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksInspectHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.inspect",
            namespace: "ptilo",
            path: &["bookmarks", "inspect"],
            summary: "检视单个收藏作品的远端标签、翻译展示与第 3 层本地标签",
            args: BM_INSPECT_ARGS,
            permissions: Permissions::ReadOnly,
            streaming: false,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        mut input: Value,
        _sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        if input.get("offline").and_then(Value::as_bool) == Some(true)
            && let Some(obj) = input.as_object_mut()
        {
            obj.insert("preferRemote".into(), json!(false));
        }
        call_service(ctx, "bookmarks.inspect", input).await
    }
}

pub struct PtiloBookmarksTagsListHandler;
const BM_TAGS_LIST_ARGS: &[ArgSpec] = &[
    ArgSpec::option("restrict", "restrict", "公开/悄悄可见性", ArgKind::String)
        .with_default("public"),
    ArgSpec::option("offset", "offset", "分页偏移", ArgKind::Integer),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksTagsListHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.tags.list",
            namespace: "ptilo",
            path: &["bookmarks", "tags", "list"],
            summary: "列出当前 Pixiv 账号全部收藏标签及计数",
            args: BM_TAGS_LIST_ARGS,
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
        call_service(ctx, "bookmark.tags.list", input).await
    }
}

pub struct PtiloBookmarksTagsRenameHandler;
const BM_TAGS_RENAME_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("fromTag", "原收藏标签", ArgKind::String),
    ArgSpec::positional("toTag", "目标收藏标签", ArgKind::String),
    ArgSpec::option("restrict", "restrict", "公开/悄悄", ArgKind::String).with_default("public"),
    ArgSpec::option(
        "illustIds",
        "illust-id",
        "限定作品 ID（可重复）",
        ArgKind::StringList,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksTagsRenameHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.tags.rename",
            namespace: "ptilo",
            path: &["bookmarks", "tags", "rename"],
            summary: "重命名 Pixiv 收藏标签并保留每部作品的其余现有标签与隐私状态",
            args: BM_TAGS_RENAME_ARGS,
            permissions: Permissions::RemoteWrite,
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
        call_service(ctx, "bookmark.tag.rename", input).await
    }
}

pub struct PtiloBookmarksTagsDeleteHandler;
const BM_TAGS_DEL_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("tag", "要删除的收藏标签", ArgKind::String),
    ArgSpec::option("restrict", "restrict", "公开/悄悄", ArgKind::String).with_default("public"),
    ArgSpec::option(
        "illustIds",
        "illust-id",
        "限定作品 ID（可重复）",
        ArgKind::StringList,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksTagsDeleteHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.tags.delete",
            namespace: "ptilo",
            path: &["bookmarks", "tags", "delete"],
            summary: "从 Pixiv 收藏移除指定标签并保留其余现有标签",
            args: BM_TAGS_DEL_ARGS,
            permissions: Permissions::RemoteWrite,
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
        call_service(ctx, "bookmark.tag.delete", input).await
    }
}

pub struct PtiloBookmarksLocalTagsPatchHandler;
const BM_LOCAL_PATCH_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("workId", "作品 ID", ArgKind::String),
    ArgSpec::option("source", "source", "数据源", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option(
        "addTags",
        "add",
        "追加本地标签（可重复 --add）",
        ArgKind::StringList,
    ),
    ArgSpec::option(
        "removeTags",
        "remove",
        "移除本地标签（可重复 --remove）",
        ArgKind::StringList,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksLocalTagsPatchHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.local_tags.patch",
            namespace: "ptilo",
            path: &["bookmarks", "local-tags", "patch"],
            summary: "维护第 3 层本地组织标签而不改写远端原始标签",
            args: BM_LOCAL_PATCH_ARGS,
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
        call_service(ctx, "bookmarks.local_tags.patch", input).await
    }
}

pub struct PtiloBookmarksOrganizeHandler;
const BM_ORGANIZE_ARGS: &[ArgSpec] = &[
    ArgSpec::option("source", "source", "数据源", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("service", "service", "可选 Archive 服务名", ArgKind::String),
    ArgSpec::option(
        "targetScope",
        "target-scope",
        "写入目标（remote_bookmark_tags / local_tags / remote_favorite）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "mode",
        "mode",
        "远端标签守卫模式（strict_raw / resolve_to_canonical / allow_display_for_pixiv_bookmarks）",
        ArgKind::String,
    )
    .with_default("strict_raw"),
    ArgSpec::option(
        "workIds",
        "work-id",
        "作品 ID（可重复）",
        ArgKind::StringList,
    ),
    ArgSpec::option("addTags", "add", "添加标签（可重复）", ArgKind::StringList),
    ArgSpec::option(
        "removeTags",
        "remove",
        "移除标签（可重复）",
        ArgKind::StringList,
    ),
    ArgSpec::option(
        "expectedRestrict",
        "expected-restrict",
        "乐观校验公开/悄悄状态",
        ArgKind::String,
    ),
    ArgSpec::option(
        "items",
        "items-json",
        "批量条目 JSON 数组（或 @path.json）",
        ArgKind::Json,
    ),
    ArgSpec::option(
        "dryRun",
        "dry-run",
        "仅生成计划与 Diff 预览（默认行为）",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "apply",
        "apply",
        "执行已规划的操作（必须搭配 --confirm --plan-id --plan-hash --idempotency-key）",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "confirmedByUser",
        "confirm",
        "显式用户确认标记",
        ArgKind::Boolean,
    ),
    ArgSpec::option("planId", "plan-id", "要执行的计划 ID", ArgKind::String),
    ArgSpec::option(
        "expectedPlanHash",
        "plan-hash",
        "计划 SHA-256 哈希校验值",
        ArgKind::String,
    ),
    ArgSpec::option(
        "idempotencyKey",
        "idempotency-key",
        "幂等键",
        ArgKind::String,
    ),
    ArgSpec::option(
        "rateLimitMs",
        "rate-limit-ms",
        "写入节流间隔（毫秒）",
        ArgKind::Integer,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksOrganizeHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.organize",
            namespace: "ptilo",
            path: &["bookmarks", "organize"],
            summary: "Agent 两阶段收藏批量整理：默认 dry-run 生成可审计计划，--apply 需显式确认与哈希校验",
            args: BM_ORGANIZE_ARGS,
            permissions: Permissions::RemoteWrite,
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
        let apply = input.get("apply").and_then(Value::as_bool).unwrap_or(false);
        if apply {
            if input.get("dryRun").and_then(Value::as_bool) == Some(true) {
                return Err(CliError::InvalidArgument(
                    "--dry-run 与 --apply 不能同时指定".into(),
                ));
            }
            call_service(ctx, "agent_ops.bookmarks.apply", input).await
        } else {
            call_service(ctx, "agent_ops.bookmarks.plan", input).await
        }
    }
}

pub struct PtiloBookmarksOpsListHandler;
const BM_OPS_LIST_ARGS: &[ArgSpec] = &[
    ArgSpec::option("status", "status", "按状态过滤", ArgKind::String),
    ArgSpec::option("limit", "limit", "最大返回条数", ArgKind::Integer).with_default("50"),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksOpsListHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.ops.list",
            namespace: "ptilo",
            path: &["bookmarks", "ops", "list"],
            summary: "列出 Agent 收藏整理操作计划与执行审计记录",
            args: BM_OPS_LIST_ARGS,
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
        call_service(ctx, "agent_ops.bookmarks.list", input).await
    }
}

pub struct PtiloBookmarksOpsInspectHandler;
const BM_OPS_INSPECT_ARGS: &[ArgSpec] =
    &[ArgSpec::positional("planId", "计划 ID", ArgKind::String)];

#[async_trait]
impl CommandHandler for PtiloBookmarksOpsInspectHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.ops.inspect",
            namespace: "ptilo",
            path: &["bookmarks", "ops", "inspect"],
            summary: "检视单个 Agent 操作计划的逐条前镜像、后镜像与状态",
            args: BM_OPS_INSPECT_ARGS,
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
        call_service(ctx, "agent_ops.bookmarks.inspect", input).await
    }
}

pub struct PtiloBookmarksOpsRetryHandler;
const BM_OPS_RETRY_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("planId", "计划 ID", ArgKind::String),
    ArgSpec::option(
        "confirmedByUser",
        "confirm",
        "显式确认重跑",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksOpsRetryHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.ops.retry",
            namespace: "ptilo",
            path: &["bookmarks", "ops", "retry"],
            summary: "仅重跑部分失败计划中的未完成条目（跳过已成功条目）",
            args: BM_OPS_RETRY_ARGS,
            permissions: Permissions::RemoteWrite,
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
        call_service(ctx, "agent_ops.bookmarks.retry", input).await
    }
}

pub struct PtiloBookmarksOpsRollbackHandler;
const BM_OPS_ROLLBACK_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("planId", "计划 ID", ArgKind::String),
    ArgSpec::option(
        "confirmedByUser",
        "confirm",
        "显式确认回滚",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksOpsRollbackHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.ops.rollback",
            namespace: "ptilo",
            path: &["bookmarks", "ops", "rollback"],
            summary: "按逆序从前镜像快照回滚已成功修改的收藏条目",
            args: BM_OPS_ROLLBACK_ARGS,
            permissions: Permissions::RemoteWrite,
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
        call_service(ctx, "agent_ops.bookmarks.rollback", input).await
    }
}

pub struct PtiloBookmarksSyncHandler;
const BM_SYNC_ARGS: &[ArgSpec] = &[
    ArgSpec::option("source", "source", "数据源", ArgKind::String).with_default("pixiv"),
    ArgSpec::option("restrict", "restrict", "公开/悄悄", ArgKind::String).with_default("public"),
    ArgSpec::option("mode", "mode", "同步模式", ArgKind::String).with_default("auto"),
];

#[async_trait]
impl CommandHandler for PtiloBookmarksSyncHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.bookmarks.sync",
            namespace: "ptilo",
            path: &["bookmarks", "sync"],
            summary: "同步本地收藏镜像与远端收藏状态",
            args: BM_SYNC_ARGS,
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
        call_service(ctx, "bookmarks.sync", input).await
    }
}
