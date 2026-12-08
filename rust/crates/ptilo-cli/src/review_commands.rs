use std::path::PathBuf;

use async_trait::async_trait;
use ptilo_engine::quick_review_store::import_read_marks;
use serde_json::{Value, json};
use venire_cli_core::{
    ArgKind, ArgSpec, CliError, CliResult, CommandDescriptor, CommandHandler, OutputSink,
    Permissions, RuntimeContext,
};

pub struct PtiloImportReadMarksHandler;

const ARGS: &[ArgSpec] = &[
    ArgSpec::option(
        "room_db",
        "room-db",
        "旧 Ptilo Room 数据库路径",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "snapshot",
        "snapshot",
        "CMP 的 quick-review-v1 目录或 state.json 路径",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "with_history",
        "with-history",
        "同时补入 Room 的浏览历史，保留目标库已有记录",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "dry_run",
        "dry-run",
        "只预览差异，不写数据库",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloImportReadMarksHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.storage.import_read_marks",
            namespace: "ptilo",
            path: &["storage", "import-read-marks"],
            summary: "按账号导入旧回顾已读标记及看图进度；不指定来源时自动查找 CMP 快照和 Room 库",
            args: ARGS,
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
        let target = ctx.profile.ptilo_db_path.clone();
        if !target.is_file() {
            return Err(CliError::NotFound(format!(
                "Ptilo Rust 数据库不存在，请先启动应用：{}",
                target.display()
            )));
        }
        let mut room = input["room_db"].as_str().map(PathBuf::from);
        let mut snapshot = input["snapshot"].as_str().map(PathBuf::from);
        if room.is_none() && snapshot.is_none() {
            room = ctx.profile.discover_legacy_room_db();
            let config = ctx.profile.freya_layout().project_config_dir("ptilo");
            snapshot = std::iter::once(&config)
                .chain(&ctx.profile.legacy_ptilo_roots)
                .map(|root| root.join("quick-review-v1"))
                .find(|dir| {
                    dir.join("state.json").is_file() || dir.join("state.json.bak").is_file()
                });
        }
        let dry_run = input["dry_run"].as_bool().unwrap_or(false);
        let with_history = input["with_history"].as_bool().unwrap_or(false);
        tokio::task::spawn_blocking(move || {
            import_read_marks(
                &target,
                room.as_deref(),
                snapshot.as_deref(),
                dry_run,
                with_history,
            )
        })
        .await
        .map_err(|e| CliError::Internal(e.to_string()))?
        .map_err(|e| CliError::Internal(e.to_string()))
    }
}
