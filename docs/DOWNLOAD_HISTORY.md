# 下载记录与「清理已完成」二次确认

本文件记录 `vendor/ptilo` 内与 `ptilo-download-history`（OpenSpec 变更 `add-ptilo-download-history-and-clear-guard`，稳定 ID `feature.ptilo.download_history_and_clear_guard`）相关的精确改动边界。未新增外部补丁或独立应用壳。

## Rust 引擎（`rust/crates/ptilo-engine/src/`）

- `booru_download_and_diag/history.rs`：`ptilo_download_history` 建表、归档写入、`webpage` 来源 `mediaReferer` 脱敏、一次性幂等回填、存在性检测与筛选分页、单条删除与清空。
- `booru_download_and_diag/shared_tasks.rs`：修复 `save_dismissed_shared_keys` 遗漏 `updatedAt` 列的问题，并新增 `undismiss_shared_key`。
- `booru_download_and_diag/enqueue.rs`：支持 `forceRedownload` 参数并在入队时调用 `undismiss_shared_key`。
- `booru_download_and_diag.rs`：在 `upsert_download_task`、`delete_task_by_key`、`clear_completed_tasks` 中接入归档与共享索引隐藏逻辑；支持 `sourceId` / `taskIds` 过滤。
- `local_store/support.rs`：初始化 `DOWNLOAD_HISTORY_TABLES_SQL`。
- `local_store.rs`：在 `SUPPORTED_METHODS` 注册 `tasks.history.list`、`tasks.history.delete`、`tasks.history.clear`。
- `local_extended.rs`：路由 `tasks.history.*` 与带可选过滤参数的 `tasks.clear_completed`。
- `service/local_download_pages.rs`、`external_sites/bulk_and_challenge.rs`、`state_rpc.rs`：完成、失败、取消、清理已完成时同步归档。

## Flutter 与测试（`flutter/`）

- `lib/i18n/zh_CN.i18n.json`、`lib/i18n/en_US.i18n.json` 及生成文件。
- `lib/workspace/ptilo_workspace_controller.dart`、`lib/workspace/ptilo_workspace_download_history.dart`、`lib/workspace/ptilo_workspace_controller_actions.dart`、`lib/workspace/ptilo_bulk_download_manager.dart`。
- `lib/features/downloads/ptilo_download_history_widgets.dart`、`lib/features/downloads/ptilo_downloads_view.dart`、`lib/features/downloads/ptilo_download_center_tools.dart`。
- 回归测试：`test/media-reader/ptilo_download_history_and_clear_guard_test.dart`。
