use std::path::{Path, PathBuf};

use async_trait::async_trait;
use ptilo_engine::LocalEngine;
use serde_json::{Value, json};
use venire_cli_core::{
    ArgKind, ArgSpec, CliError, CliResult, CommandDescriptor, CommandHandler, OutputSink,
    Permissions, RuntimeContext, StreamEvent,
};

use crate::preset_store::{
    export_presets_bundle, import_presets_and_data, inspect_db_counts, list_presets_and_pools,
};

// ── 1. `venire ptilo preset list` ──

pub struct PtiloPresetListHandler;

const PRESET_LIST_ARGS: &[ArgSpec] = &[ArgSpec::option(
    "db",
    "db",
    "可选：指定要查看的数据库路径（支持 ptilo_rust.db 或老版 ptilo_room.db）",
    ArgKind::Path,
)];

#[async_trait]
impl CommandHandler for PtiloPresetListHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.preset.list",
            namespace: "ptilo",
            path: &["preset", "list"],
            summary: "列出本地采集预设、Booru 标签池及各自已采集作品条数",
            args: PRESET_LIST_ARGS,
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
        let db = input["db"]
            .as_str()
            .filter(|s| !s.trim().is_empty())
            .map(PathBuf::from)
            .unwrap_or_else(|| ctx.profile.ptilo_db_path.clone());
        list_presets_and_pools(&db)
    }
}

// ── 2. `venire ptilo preset export <output>` ──

pub struct PtiloPresetExportHandler;

const PRESET_EXPORT_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "output",
        "导出文件路径（支持 .json 或 .json.gz）",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "preset_id",
        "preset-id",
        "仅导出指定 presetId 的预设与采集数据（留空导出全部）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "from_room",
        "from-room",
        "直接从老版 Ptilo 的 ptilo_room.db 导出（无需启动 GUI）",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "gzip",
        "gzip",
        "强制使用 GZIP 压缩输出（.gz 后缀自动启用）",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloPresetExportHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.preset.export",
            namespace: "ptilo",
            path: &["preset", "export"],
            summary: "导出本地采集预设与全部已采集数据（支持直接从老版 ptilo_room.db 导出）",
            args: PRESET_EXPORT_ARGS,
            permissions: Permissions::LocalFsWrite,
            streaming: true,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        input: Value,
        sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let output = input["output"]
            .as_str()
            .filter(|s| !s.trim().is_empty())
            .ok_or_else(|| CliError::InvalidArgument("缺少 output 导出路径".into()))?;
        let preset_id = input["preset_id"]
            .as_str()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        let gzip = input["gzip"].as_bool().unwrap_or(false);
        let source_db = input["from_room"]
            .as_str()
            .filter(|s| !s.trim().is_empty())
            .map(PathBuf::from)
            .unwrap_or_else(|| ctx.profile.ptilo_db_path.clone());

        sink.emit_event(&StreamEvent::info(
            "ptilo.preset.export",
            format!(
                "正在从 {} 导出采集预设与数据至 {output}",
                source_db.display()
            ),
        ));
        export_presets_bundle(&source_db, Path::new(output), preset_id, gzip)
    }
}

// ── 3. `venire ptilo preset import <input>` ──

pub struct PtiloPresetImportHandler;

const PRESET_IMPORT_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "input",
        "导入来源：老版 ptilo_room.db、导出包 (.json / .json.gz) 或备份 (.zip)",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "preset_id",
        "preset-id",
        "仅导入指定 presetId 的预设与采集数据（留空导入全部）",
        ArgKind::String,
    ),
    ArgSpec::option(
        "include_account",
        "include-account",
        "当导入 ZIP 备份时一并恢复账号凭据（默认关闭）",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloPresetImportHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.preset.import",
            namespace: "ptilo",
            path: &["preset", "import"],
            summary: "将老版 ptilo_room.db / 导出包 / ZIP 备份中的采集预设与已采集数据直接导入 Freya Rust 库",
            args: PRESET_IMPORT_ARGS,
            permissions: Permissions::LocalFsWrite,
            streaming: true,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        input: Value,
        sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let input_path = input["input"]
            .as_str()
            .filter(|s| !s.trim().is_empty())
            .ok_or_else(|| CliError::InvalidArgument("缺少 input 导入路径".into()))?;
        let preset_id = input["preset_id"]
            .as_str()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        let include_account = input["include_account"].as_bool().unwrap_or(false);

        sink.emit_event(&StreamEvent::info(
            "ptilo.preset.import",
            format!(
                "正在将 {input_path} 导入至 {}",
                ctx.profile.ptilo_db_path.display()
            ),
        ));
        import_presets_and_data(
            &ctx.profile.ptilo_db_path,
            Path::new(input_path),
            preset_id,
            include_account,
        )
    }
}

// ── 4. `venire ptilo storage status` ──

pub struct PtiloStorageStatusHandler;

#[async_trait]
impl CommandHandler for PtiloStorageStatusHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.storage.status",
            namespace: "ptilo",
            path: &["storage", "status"],
            summary: "查看 Freya 共享目录与 Ptilo Rust/Room 数据库状态及各表行数",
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
        let rust_info = inspect_db_counts(&ctx.profile.ptilo_db_path)?;
        let discovered_room = ctx.profile.discover_legacy_room_db();
        let room_info = match &discovered_room {
            Some(p) => inspect_db_counts(p)?,
            None => {
                json!({ "exists": false, "path": ctx.profile.ptilo_room_db_path.display().to_string() })
            }
        };
        let manifest_exists = ctx.profile.freya_layout().manifest_path().is_file();

        Ok(json!({
            "backend": "venire-single-rust",
            "freyaRoot": ctx.profile.freya_root.display().to_string(),
            "freyaManifestExists": manifest_exists,
            "sharedDownloadsDir": ctx.profile.shared_downloads_dir.display().to_string(),
            "ptiloRustDb": rust_info,
            "legacyRoomDb": room_info,
        }))
    }
}

// ── 5. `venire ptilo storage import-room [room_db]` ──

pub struct PtiloStorageImportRoomHandler;

const IMPORT_ROOM_ARGS: &[ArgSpec] = &[ArgSpec::positional(
    "room_db",
    "可选：老版 Ptilo 的 ptilo_room.db 路径（省略时自动探测 Freya 同级或 ~/.ptilo/ptilo_room.db）",
    ArgKind::Path,
)
.optional()];

#[async_trait]
impl CommandHandler for PtiloStorageImportRoomHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.storage.import_room",
            namespace: "ptilo",
            path: &["storage", "import-room"],
            summary: "一键只读导入老版 Ptilo ptilo_room.db 中的预设、已采集作品、搜索历史与 Booru 标签池",
            args: IMPORT_ROOM_ARGS,
            permissions: Permissions::LocalFsWrite,
            streaming: true,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        input: Value,
        sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        let room_path = input["room_db"]
            .as_str()
            .filter(|s| !s.trim().is_empty())
            .map(PathBuf::from)
            .or_else(|| ctx.profile.discover_legacy_room_db())
            .ok_or_else(|| {
                CliError::NotFound(
                    "未找到老版 ptilo_room.db，请显式传入路径，例如: venire ptilo storage import-room ~/.ptilo/ptilo_room.db".into(),
                )
            })?;

        sink.emit_event(&StreamEvent::info(
            "ptilo.storage.import_room",
            format!(
                "正在从老版 Room 数据库 {} 导入至 {}",
                room_path.display(),
                ctx.profile.ptilo_db_path.display()
            ),
        ));
        import_presets_and_data(&ctx.profile.ptilo_db_path, &room_path, None, false)
    }
}

// ── 6. `venire ptilo backup export <dest_zip>` & `import <src_zip>` ──

pub struct PtiloBackupExportHandler;

const BACKUP_EXPORT_ARGS: &[ArgSpec] = &[
    ArgSpec::positional("dest", "导出 ZIP 备份文件路径", ArgKind::Path),
    ArgSpec::option(
        "include_account",
        "include-account",
        "是否包含登录账号凭据（默认关闭）",
        ArgKind::Boolean,
    ),
    ArgSpec::option(
        "include_downloads",
        "include-downloads",
        "是否包含下载任务记录（默认关闭）",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBackupExportHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.backup.export",
            namespace: "ptilo",
            path: &["backup", "export"],
            summary: "将 Ptilo 设置、小组件、采集预设与采集数据打包导出为 ZIP 备份",
            args: BACKUP_EXPORT_ARGS,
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
        let dest = input["dest"]
            .as_str()
            .filter(|s| !s.trim().is_empty())
            .ok_or_else(|| CliError::InvalidArgument("缺少 dest 路径".into()))?;
        let engine = LocalEngine::open(&ctx.profile.ptilo_db_path)
            .map_err(|e| CliError::Internal(e.to_string()))?;
        let resp = engine
            .try_dispatch(
                "sync.export_zip",
                &json!({
                    "destPath": dest,
                    "includeAccount": input["include_account"].as_bool().unwrap_or(false),
                    "includeDownloadsInZip": input["include_downloads"].as_bool().unwrap_or(false),
                    "syncIncludeSearchPresets": true,
                    "syncIncludeCollections": true,
                }),
            )
            .map_err(|e| CliError::Internal(e.to_string()))?
            .ok_or_else(|| CliError::Internal("sync.export_zip 未命中本地引擎".into()))?;
        Ok(resp)
    }
}

pub struct PtiloBackupImportHandler;

const BACKUP_IMPORT_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "src",
        "待导入的 ZIP 备份文件路径（兼容原版 Ptilo CMP 备份）",
        ArgKind::Path,
    ),
    ArgSpec::option(
        "include_account",
        "include-account",
        "是否一并恢复账号凭据（默认关闭）",
        ArgKind::Boolean,
    ),
];

#[async_trait]
impl CommandHandler for PtiloBackupImportHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.backup.import",
            namespace: "ptilo",
            path: &["backup", "import"],
            summary: "事务级导入 Venire 或原版 Ptilo CMP 的 ZIP 备份至当前 Freya Rust 数据库",
            args: BACKUP_IMPORT_ARGS,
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
        let src = input["src"]
            .as_str()
            .filter(|s| !s.trim().is_empty())
            .ok_or_else(|| CliError::InvalidArgument("缺少 src 路径".into()))?;
        let engine = LocalEngine::open(&ctx.profile.ptilo_db_path)
            .map_err(|e| CliError::Internal(e.to_string()))?;
        let resp = engine
            .try_dispatch(
                "sync.import_zip",
                &json!({
                    "sourcePath": src,
                    "includeAccount": input["include_account"].as_bool().unwrap_or(false),
                }),
            )
            .map_err(|e| CliError::Internal(e.to_string()))?
            .ok_or_else(|| CliError::Internal("sync.import_zip 未命中本地引擎".into()))?;
        Ok(resp)
    }
}

// ── 7. `venire ptilo sync status` & `run` ──

pub struct PtiloSyncStatusHandler;

#[async_trait]
impl CommandHandler for PtiloSyncStatusHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.sync.status",
            namespace: "ptilo",
            path: &["sync", "status"],
            summary: "查看当前 Ptilo 云同步配置（WebDAV/GitHub、采集域开关与上次同步摘要）",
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
        let engine = LocalEngine::open(&ctx.profile.ptilo_db_path)
            .map_err(|e| CliError::Internal(e.to_string()))?;
        let resp = engine
            .try_dispatch("sync.status", &json!({}))
            .map_err(|e| CliError::Internal(e.to_string()))?
            .ok_or_else(|| CliError::Internal("sync.status 未命中本地引擎".into()))?;
        Ok(resp)
    }
}

pub struct PtiloSyncRunHandler;

#[async_trait]
impl CommandHandler for PtiloSyncRunHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.sync.run",
            namespace: "ptilo",
            path: &["sync", "run"],
            summary: "通过 Rust 引擎直接执行一次三路云同步（包含搜索预设与已采集作品）",
            args: &[],
            permissions: Permissions::Network,
            streaming: true,
            output_schema: json!({"type": "object"}),
        }
    }

    async fn execute(
        &self,
        ctx: &RuntimeContext,
        _input: Value,
        sink: &dyn OutputSink,
    ) -> CliResult<Value> {
        sink.emit_event(&StreamEvent::info(
            "ptilo.sync.run",
            format!(
                "正在对 {} 执行三路云同步",
                ctx.profile.ptilo_db_path.display()
            ),
        ));
        crate::dispatch_pixiv_service(ctx.profile.ptilo_db_path.clone(), "sync.now", json!({}))
            .await
    }
}
