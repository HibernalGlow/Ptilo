mod bookmarks_commands;
mod dictionary_commands;
mod preset_commands;
pub mod preset_store;
mod review_commands;
mod tags_commands;
mod telegram_commands;
mod x_commands;

use std::sync::Arc;

use async_trait::async_trait;
use preset_commands::{
    PtiloBackupExportHandler, PtiloBackupImportHandler, PtiloPresetExportHandler,
    PtiloPresetImportHandler, PtiloPresetListHandler, PtiloStorageImportRoomHandler,
    PtiloStorageStatusHandler, PtiloSyncRunHandler, PtiloSyncStatusHandler,
};
use ptilo_engine::{LocalEngine, VendorPixivService};
use serde_json::{Value, json};
use venire_cli_core::{
    ArgKind, ArgSpec, CapabilityRegistry, CliError, CliModule, CliResult, CommandDescriptor,
    CommandHandler, MediaSearchHit, OutputSink, Permissions, RuntimeContext, StreamEvent,
    TaskManagerProvider, TaskSummary, UnifiedSearchProvider, VenireProfile,
};

/// Ptilo 跨项目搜索适配器：在单 Rust 架构下直连 Freya 共享 `ptilo_rust.db` 中的本地已采集作品索引。
pub struct PtiloSearchAdapter;

#[async_trait]
impl UnifiedSearchProvider for PtiloSearchAdapter {
    fn source_id(&self) -> &'static str {
        "ptilo"
    }

    async fn search(&self, query: &str, limit: usize) -> CliResult<Vec<MediaSearchHit>> {
        let profile = VenireProfile::default_for_host("venire");
        if !profile.ptilo_db_path.is_file() {
            return Ok(Vec::new());
        }
        let Ok(engine) = LocalEngine::open(&profile.ptilo_db_path) else {
            return Ok(Vec::new());
        };
        let presets = engine
            .try_dispatch("search.presets.list", &json!({}))
            .ok()
            .flatten()
            .and_then(|v| v["data"]["items"].as_array().cloned())
            .unwrap_or_default();
        let mut hits = Vec::new();
        for preset in presets {
            if hits.len() >= limit {
                break;
            }
            let Some(pid) = preset.get("id").and_then(Value::as_str) else {
                continue;
            };
            let remaining = limit.saturating_sub(hits.len());
            let Ok(Some(resp)) = engine.try_dispatch(
                "local_ranking.list",
                &json!({
                    "presetId": pid,
                    "keyword": query,
                    "limit": remaining,
                }),
            ) else {
                continue;
            };
            if let Some(items) = resp["data"]["items"].as_array() {
                for item in items {
                    let id = item
                        .get("id")
                        .and_then(Value::as_i64)
                        .map(|n| n.to_string())
                        .unwrap_or_default();
                    let title = item
                        .get("title")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .to_string();
                    let author = item
                        .get("authorName")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .to_string();
                    let kind = item
                        .get("type")
                        .and_then(Value::as_str)
                        .unwrap_or("illust")
                        .to_string();
                    let tags = item
                        .get("tags")
                        .and_then(Value::as_array)
                        .map(|arr| {
                            arr.iter()
                                .filter_map(Value::as_str)
                                .map(ToOwned::to_owned)
                                .collect()
                        })
                        .unwrap_or_default();
                    hits.push(MediaSearchHit {
                        source: "ptilo".to_string(),
                        id,
                        title,
                        author,
                        tags,
                        kind,
                    });
                    if hits.len() >= limit {
                        break;
                    }
                }
            }
        }
        Ok(hits)
    }
}

/// Ptilo 下载任务适配器：直连 Freya 共享 `ptilo_rust.db` 的 `task.list`。
pub struct PtiloTaskAdapter;

#[async_trait]
impl TaskManagerProvider for PtiloTaskAdapter {
    fn source_id(&self) -> &'static str {
        "ptilo"
    }

    async fn list_tasks(&self) -> CliResult<Vec<TaskSummary>> {
        let profile = VenireProfile::default_for_host("venire");
        if !profile.ptilo_db_path.is_file() {
            return Ok(Vec::new());
        }
        let Ok(engine) = LocalEngine::open(&profile.ptilo_db_path) else {
            return Ok(Vec::new());
        };
        let mut out = Vec::new();
        if let Ok(Some(resp)) = engine.try_dispatch("task.list", &json!({ "limit": 100 }))
            && let Some(items) = resp["data"].as_array()
        {
            for item in items {
                let dl = item["downloadedBytes"].as_f64().unwrap_or(0.0);
                let total = item["totalBytes"].as_f64().unwrap_or(0.0);
                let progress = if total > 0.0 {
                    (dl / total).clamp(0.0, 1.0) as f32
                } else {
                    0.0
                };
                out.push(TaskSummary {
                    source: "ptilo".to_string(),
                    task_id: item["taskId"].as_str().unwrap_or("").to_string(),
                    title: item["title"].as_str().unwrap_or("").to_string(),
                    state: item["state"].as_str().unwrap_or("UNKNOWN").to_string(),
                    progress,
                });
            }
        }
        Ok(out)
    }
}

/// 在独立阻塞线程的单线程 Tokio 运行时中调用 `VendorPixivService::dispatch_json`，
/// 以满足 `CommandHandler` 异步 trait 的 `Send` 约束。
pub(crate) async fn dispatch_pixiv_service(
    db_path: std::path::PathBuf,
    method: &'static str,
    params: Value,
) -> CliResult<Value> {
    tokio::task::spawn_blocking(move || {
        let rt = tokio::runtime::Builder::new_current_thread()
            .enable_all()
            .build()
            .map_err(|e| CliError::Internal(format!("创建异步运行时失败: {e}")))?;
        rt.block_on(async move {
            let svc = VendorPixivService::with_db_path(&db_path)
                .map_err(|e| CliError::Internal(e.to_string()))?;
            svc.dispatch_json(method, &params)
                .await
                .map_err(|e| CliError::Internal(e.to_string()))
        })
    })
    .await
    .map_err(|e| CliError::Internal(format!("执行 Ptilo 引擎任务失败: {e}")))?
}

struct PtiloSearchHandler;

const SEARCH_ARGS: &[ArgSpec] = &[
    ArgSpec::positional(
        "query",
        "Pixiv / 本地采集库搜索关键词或标签",
        ArgKind::String,
    ),
    ArgSpec::option("limit", "limit", "最大返回条数", ArgKind::Integer)
        .with_short('n')
        .with_default("20"),
    ArgSpec::option(
        "preset_id",
        "preset-id",
        "指定本地采集预设 ID 进行离线二次筛选（省略时走 Pixiv 在线搜索）",
        ArgKind::String,
    ),
];

#[async_trait]
impl CommandHandler for PtiloSearchHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.search",
            namespace: "ptilo",
            path: &["search"],
            summary: "通过单 Rust `ptilo-engine` 执行 Pixiv 搜索或本地采集库离线检索",
            args: SEARCH_ARGS,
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
        let query = input["query"].as_str().unwrap_or_default();
        let limit = input["limit"].as_u64().unwrap_or(20);
        if let Some(pid) = input["preset_id"]
            .as_str()
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            let engine = LocalEngine::open(&ctx.profile.ptilo_db_path)
                .map_err(|e| CliError::Internal(e.to_string()))?;
            let resp = engine
                .try_dispatch(
                    "local_ranking.list",
                    &json!({
                        "presetId": pid,
                        "keyword": query,
                        "limit": limit,
                    }),
                )
                .map_err(|e| CliError::Internal(e.to_string()))?
                .ok_or_else(|| CliError::Internal("local_ranking.list 未命中".into()))?;
            return Ok(resp);
        }

        dispatch_pixiv_service(
            ctx.profile.ptilo_db_path.clone(),
            "search.illustrations",
            json!({ "query": query, "limit": limit }),
        )
        .await
    }
}

struct PtiloDiagnosticsHandler;

#[async_trait]
impl CommandHandler for PtiloDiagnosticsHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.diagnostics",
            namespace: "ptilo",
            path: &["diagnostics"],
            summary: "调用单 Rust `ptilo-engine` 检查 Freya 共享目录、数据库与引擎状态",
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
        let db_exists = ctx.profile.ptilo_db_path.is_file();
        let ping = if db_exists {
            let engine = LocalEngine::open(&ctx.profile.ptilo_db_path)
                .map_err(|e| CliError::Internal(e.to_string()))?;
            engine
                .try_dispatch("system.ping", &json!({}))
                .map_err(|e| CliError::Internal(e.to_string()))?
                .unwrap_or_else(|| json!({ "pong": "true", "engine": "venire-single-rust" }))
        } else {
            json!({ "pong": "true", "engine": "venire-single-rust", "dbInitialized": false })
        };

        Ok(json!({
            "source": "ptilo",
            "architecture": "single-rust-frb-freya",
            "freyaRoot": ctx.profile.freya_root.display().to_string(),
            "ptiloDbPath": ctx.profile.ptilo_db_path.display().to_string(),
            "ptiloDbExists": db_exists,
            "legacyRoomDbDetected": ctx.profile.discover_legacy_room_db().map(|p| p.display().to_string()),
            "ping": ping,
        }))
    }
}

struct PtiloDownloadHandler;

const DOWNLOAD_ARGS: &[ArgSpec] = &[ArgSpec::positional(
    "work_id",
    "Pixiv 作品 ID",
    ArgKind::Integer,
)];

#[async_trait]
impl CommandHandler for PtiloDownloadHandler {
    fn descriptor(&self) -> CommandDescriptor {
        CommandDescriptor {
            id: "ptilo.download",
            namespace: "ptilo",
            path: &["download"],
            summary: "通过单 Rust `ptilo-engine` 下载 Pixiv 作品至 Freya 共享下载目录",
            args: DOWNLOAD_ARGS,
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
        let work_id = input["work_id"]
            .as_i64()
            .ok_or_else(|| CliError::InvalidArgument("缺少合法整数 work_id".into()))?;
        sink.emit_event(&StreamEvent::info(
            "ptilo.download",
            format!("正在通过 Rust 引擎下载作品 {work_id}"),
        ));
        dispatch_pixiv_service(
            ctx.profile.ptilo_db_path.clone(),
            "download.illust",
            json!({
                "illustId": work_id,
                "destDir": ctx.profile.shared_downloads_dir.display().to_string(),
            }),
        )
        .await
    }
}

/// Ptilo 可组合 CLI 模块（单 Rust 引擎 + Freya 共享存储，ADR-0018 / ADR-0023）。
pub struct PtiloCliModule;

impl CliModule for PtiloCliModule {
    fn name(&self) -> &'static str {
        "ptilo"
    }

    fn about(&self) -> &'static str {
        "Ptilo 插画/小说与多图源引擎（单 Rust ptilo-engine + Freya 共享目录）"
    }

    fn handlers(&self) -> Vec<Box<dyn CommandHandler>> {
        vec![
            Box::new(PtiloSearchHandler),
            Box::new(PtiloDownloadHandler),
            Box::new(PtiloDiagnosticsHandler),
            Box::new(PtiloPresetListHandler),
            Box::new(PtiloPresetExportHandler),
            Box::new(PtiloPresetImportHandler),
            Box::new(PtiloStorageStatusHandler),
            Box::new(PtiloStorageImportRoomHandler),
            Box::new(review_commands::PtiloImportReadMarksHandler),
            Box::new(PtiloBackupExportHandler),
            Box::new(PtiloBackupImportHandler),
            Box::new(PtiloSyncStatusHandler),
            Box::new(PtiloSyncRunHandler),
            Box::new(tags_commands::PtiloTagsLookupHandler),
            Box::new(tags_commands::PtiloTagsSearchHandler),
            Box::new(tags_commands::PtiloTagsTranslateHandler),
            Box::new(tags_commands::PtiloTagsResolveHandler),
            Box::new(tags_commands::PtiloTagsCorrespondHandler),
            Box::new(tags_commands::PtiloTagsSitesListHandler),
            Box::new(tags_commands::PtiloTagsSitesSetHandler),
            Box::new(tags_commands::PtiloTagsSitesSyncHandler),
            Box::new(tags_commands::PtiloTagsSitesExportHandler),
            Box::new(tags_commands::PtiloTagsSitesImportHandler),
            Box::new(tags_commands::PtiloTagsOverrideSetHandler),
            Box::new(tags_commands::PtiloTagsOverrideDeleteHandler),
            Box::new(tags_commands::PtiloTagsOverrideListHandler),
            Box::new(tags_commands::PtiloTagsAliasAddHandler),
            Box::new(tags_commands::PtiloTagsAliasDeleteHandler),
            Box::new(dictionary_commands::PtiloDictPresetsHandler),
            Box::new(dictionary_commands::PtiloDictStatusHandler),
            Box::new(dictionary_commands::PtiloDictImportHandler),
            Box::new(dictionary_commands::PtiloDictSyncHandler),
            Box::new(dictionary_commands::PtiloDictVersionsHandler),
            Box::new(dictionary_commands::PtiloDictRollbackHandler),
            Box::new(dictionary_commands::PtiloDictCrossLinkBuildHandler),
            Box::new(bookmarks_commands::PtiloBookmarksListHandler),
            Box::new(bookmarks_commands::PtiloBookmarksInspectHandler),
            Box::new(bookmarks_commands::PtiloBookmarksTagsListHandler),
            Box::new(bookmarks_commands::PtiloBookmarksTagsRenameHandler),
            Box::new(bookmarks_commands::PtiloBookmarksTagsDeleteHandler),
            Box::new(bookmarks_commands::PtiloBookmarksLocalTagsPatchHandler),
            Box::new(bookmarks_commands::PtiloBookmarksOrganizeHandler),
            Box::new(bookmarks_commands::PtiloBookmarksOpsListHandler),
            Box::new(bookmarks_commands::PtiloBookmarksOpsInspectHandler),
            Box::new(bookmarks_commands::PtiloBookmarksOpsRetryHandler),
            Box::new(bookmarks_commands::PtiloBookmarksOpsRollbackHandler),
            Box::new(bookmarks_commands::PtiloBookmarksSyncHandler),
            Box::new(telegram_commands::PtiloTelegramStatusHandler),
            Box::new(telegram_commands::PtiloTelegramLoginHandler),
            Box::new(telegram_commands::PtiloTelegramLogoutHandler),
            Box::new(telegram_commands::PtiloTelegramChatsHandler),
            Box::new(telegram_commands::PtiloTelegramSearchHandler),
            Box::new(telegram_commands::PtiloTelegramHistoryHandler),
            Box::new(telegram_commands::PtiloTelegramSendHandler),
            Box::new(x_commands::PtiloXBrowserProfilesHandler),
            Box::new(x_commands::PtiloXLoginHandler),
            Box::new(x_commands::PtiloXCapabilitiesHandler),
            Box::new(x_commands::PtiloXSessionImportHandler),
            Box::new(x_commands::PtiloXSessionPullHandler),
            Box::new(x_commands::PtiloXSessionRemoveRemoteHandler),
            Box::new(x_commands::PtiloXAccountHandler),
            Box::new(x_commands::PtiloXSearchPostsHandler),
            Box::new(x_commands::PtiloXSearchUsersHandler),
            Box::new(x_commands::PtiloXTimelineHandler),
            Box::new(x_commands::PtiloXActionHandler),
        ]
    }

    fn register_capabilities(&self, registry: &mut CapabilityRegistry) {
        registry.register_search(Arc::new(PtiloSearchAdapter));
        registry.register_tasks(Arc::new(PtiloTaskAdapter));
    }
}

#[cfg(test)]
mod tests {
    use std::path::PathBuf;
    use std::sync::atomic::{AtomicU64, Ordering};

    use rusqlite::{Connection, params};
    use serde_json::json;
    use venire_cli_core::{CliHost, MountMode};

    use super::*;

    fn temp_dir(tag: &str) -> PathBuf {
        static SEQ: AtomicU64 = AtomicU64::new(0);
        let id = SEQ.fetch_add(1, Ordering::Relaxed);
        let dir = std::env::temp_dir().join(format!(
            "venire_cli_ptilo_{tag}_{}_{}",
            std::process::id(),
            id
        ));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    fn seed_legacy_room_db(room_path: &std::path::Path) {
        let conn = Connection::open(room_path).unwrap();
        conn.execute_batch(
            "CREATE TABLE ptilo_preferences (prefKey TEXT PRIMARY KEY, prefValue TEXT NOT NULL, updatedAt INTEGER NOT NULL);
             CREATE TABLE collected_works (source TEXT NOT NULL, workId INTEGER NOT NULL, payload TEXT NOT NULL, publishedDay TEXT, publishedAt INTEGER, bookmarks INTEGER, views INTEGER, observedAt INTEGER, unchanged INTEGER NOT NULL, PRIMARY KEY(source, workId));
             CREATE TABLE preset_collection_versions (id TEXT PRIMARY KEY, accountId INTEGER NOT NULL, presetId TEXT NOT NULL, fingerprint TEXT NOT NULL, createdAt INTEGER NOT NULL, archivedAt INTEGER, seenAt INTEGER NOT NULL, waterTime INTEGER, waterId INTEGER);
             CREATE TABLE preset_work_links (revisionId TEXT NOT NULL, source TEXT NOT NULL, workId INTEGER NOT NULL, linkedAt INTEGER NOT NULL, frozenPayload TEXT, frozenDay TEXT, frozenPublishedAt INTEGER, frozenBookmarks INTEGER, frozenViews INTEGER, frozenObservedAt INTEGER, PRIMARY KEY(revisionId, source, workId));
             CREATE TABLE local_collection_pools (poolId TEXT PRIMARY KEY, name TEXT NOT NULL, sourceId TEXT NOT NULL, seedQuery TEXT NOT NULL, maxRating TEXT NOT NULL, maxPagesPerRun INTEGER NOT NULL, maxArtworks INTEGER NOT NULL, autoIntervalMinutes INTEGER NOT NULL, enabled INTEGER NOT NULL, status TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL);
             CREATE TABLE local_collected_artworks (sourceId TEXT NOT NULL, nativeId TEXT NOT NULL, title TEXT NOT NULL, authorName TEXT NOT NULL, rating TEXT NOT NULL, ratingSeverity INTEGER NOT NULL, mediaType TEXT NOT NULL, score INTEGER NOT NULL, favoriteCount INTEGER NOT NULL, width INTEGER NOT NULL, height INTEGER NOT NULL, md5 TEXT NOT NULL, sourceUrl TEXT NOT NULL, publishedAt INTEGER, collectedAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, payloadJson TEXT NOT NULL, PRIMARY KEY(sourceId, nativeId));
             CREATE TABLE local_collected_artwork_tags (sourceId TEXT NOT NULL, nativeId TEXT NOT NULL, tagName TEXT NOT NULL, category TEXT NOT NULL, PRIMARY KEY(sourceId, nativeId, tagName));
             CREATE TABLE local_pool_artwork_links (poolId TEXT NOT NULL, sourceId TEXT NOT NULL, nativeId TEXT NOT NULL, linkedAt INTEGER NOT NULL, PRIMARY KEY(poolId, sourceId, nativeId));",
        )
        .unwrap();

        let settings_v2 = json!({
            "ptiloExtensions": {
                "lastLocalRankingPresetId": "p_owl",
                "searchPresets": [
                    { "id": "p_owl", "name": "白面鸮精选", "query": "白面鸮 1000users入り", "sort": "POPULAR_DESC", "r18Filter": "ALL" },
                    { "id": "p_sky", "name": "星空风景", "query": "星空 風景", "sort": "POPULAR_DESC", "r18Filter": "SAFE_ONLY" }
                ]
            }
        });
        conn.execute(
            "INSERT INTO ptilo_preferences VALUES ('ptilo_settings_v2', ?1, 1000);",
            params![settings_v2.to_string()],
        )
        .unwrap();

        let w1 = json!({
            "id": 100001, "title": "Ptilopsis Dawn", "authorId": 42, "author": "ArtistA",
            "thumb": "https://cdn.example.invalid/100001.jpg", "tags": ["白面鸮", "アークナイツ"],
            "bookmarks": 5400, "views": 21000, "width": 1200, "height": 1600, "pageCount": 1
        });
        let w2 = json!({
            "id": 100002, "title": "Starry Ridge", "authorId": 43, "author": "ArtistB",
            "thumb": "https://cdn.example.invalid/100002.jpg", "tags": ["星空", "風景"],
            "bookmarks": 3200, "views": 12000, "width": 1920, "height": 1080, "pageCount": 1
        });
        conn.execute(
            "INSERT INTO collected_works VALUES ('pixiv', 100001, ?1, '2026-10-01', 1790812800000, 5400, 21000, 5000, 0);",
            params![w1.to_string()],
        ).unwrap();
        conn.execute(
            "INSERT INTO collected_works VALUES ('pixiv', 100002, ?1, '2026-10-02', 1790899200000, 3200, 12000, 5001, 0);",
            params![w2.to_string()],
        ).unwrap();
        conn.execute(
            "INSERT INTO preset_collection_versions VALUES ('rev_owl', 1, 'p_owl', 'fp1', 100, NULL, 100, NULL, NULL);",
            [],
        ).unwrap();
        conn.execute(
            "INSERT INTO preset_collection_versions VALUES ('rev_sky', 1, 'p_sky', 'fp2', 101, NULL, 101, NULL, NULL);",
            [],
        ).unwrap();
        conn.execute(
            "INSERT INTO preset_work_links VALUES ('rev_owl', 'pixiv', 100001, 5000, NULL, NULL, NULL, NULL, NULL, NULL);",
            [],
        ).unwrap();
        conn.execute(
            "INSERT INTO preset_work_links VALUES ('rev_sky', 'pixiv', 100002, 5001, NULL, NULL, NULL, NULL, NULL, NULL);",
            [],
        ).unwrap();

        conn.execute(
            "INSERT INTO local_collection_pools VALUES ('pool_dan_1', 'Danbooru Owl', 'danbooru', 'ptilopsis_(arknights)', 'sensitive', 20, 5000, 60, 1, 'IDLE', 1000, 2000);",
            [],
        ).unwrap();
        conn.execute(
            "INSERT INTO local_collected_artworks VALUES ('danbooru', '778899', 'Owl Pool Work', 'dan_author', 'general', 0, 'image', 99, 50, 1200, 1600, 'abc123', 'https://cdn.example.invalid/778899', 1700000000000, 2000, 2000, '{}');",
            [],
        ).unwrap();
        conn.execute(
            "INSERT INTO local_collected_artwork_tags VALUES ('danbooru', '778899', 'ptilopsis_(arknights)', 'character');",
            [],
        ).unwrap();
        conn.execute(
            "INSERT INTO local_pool_artwork_links VALUES ('pool_dan_1', 'danbooru', '778899', 2000);",
            [],
        ).unwrap();
    }

    #[tokio::test]
    async fn cli_roundtrip_export_from_legacy_room_db_and_import_into_freya_rust_db() {
        let dir = temp_dir("roundtrip");
        let room_db = dir.join("ptilo_room.db");
        seed_legacy_room_db(&room_db);

        let bundle_gz = dir.join("presets_with_data.json.gz");
        let freya_root = dir.join("freya");

        let exp = preset_store::export_presets_bundle(&room_db, &bundle_gz, None, true).unwrap();
        assert_eq!(exp["sourceKind"], "legacy_room");
        assert_eq!(exp["exportedPresets"], 2);
        assert_eq!(exp["exportedCollectedWorks"], 2);
        assert_eq!(exp["exportedLocalPools"], 1);
        assert_eq!(exp["exportedLocalPoolArtworks"], 1);
        assert!(bundle_gz.is_file());

        let mut host = CliHost::new("venire", "Venire CLI", "0.1.0");
        host.mount_module(Box::new(PtiloCliModule), MountMode::Namespaced);
        let code = host
            .run_with_args([
                "venire",
                "--format",
                "json",
                "--freya-root",
                freya_root.to_str().unwrap(),
                "ptilo",
                "preset",
                "import",
                bundle_gz.to_str().unwrap(),
            ])
            .await;
        assert_eq!(code, 0);

        let target_db = freya_root.join(".freya/projects/ptilo/database/ptilo_rust.db");
        assert!(target_db.is_file());

        let listed = preset_store::list_presets_and_pools(&target_db).unwrap();
        assert_eq!(listed["searchPresets"].as_array().unwrap().len(), 2);
        assert_eq!(listed["localPools"].as_array().unwrap().len(), 1);
        assert_eq!(listed["localPools"][0]["artworkCount"], 1);

        let engine = LocalEngine::open(&target_db).unwrap();
        let owl = engine
            .try_dispatch("local_ranking.list", &json!({ "presetId": "p_owl" }))
            .unwrap()
            .unwrap();
        assert_eq!(owl["data"]["totalCount"], 1);
        assert_eq!(owl["data"]["items"][0]["id"], 100001);
        assert_eq!(owl["data"]["items"][0]["totalBookmarks"], 5400);

        let pool_q = engine
            .try_dispatch(
                "pool.query",
                &json!({ "poolId": "pool_dan_1", "query": "ptilopsis_(arknights)" }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(pool_q["count"], 1);
        assert_eq!(pool_q["nativeIds"][0], "778899");

        let _ = std::fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn cli_direct_import_from_legacy_room_db_with_single_preset_filter() {
        let dir = temp_dir("direct_room");
        let room_db = dir.join("legacy").join("ptilo_room.db");
        std::fs::create_dir_all(room_db.parent().unwrap()).unwrap();
        seed_legacy_room_db(&room_db);
        let target_db = dir.join("target").join("ptilo_rust.db");

        let rep = preset_store::import_presets_and_data(&target_db, &room_db, Some("p_sky"), false)
            .unwrap();
        assert_eq!(rep["inputKind"], "legacy_room_sqlite");
        assert_eq!(rep["roomImport"]["presets"], 1);
        assert_eq!(rep["roomImport"]["collectedWorks"], 1);

        let engine = LocalEngine::open(&target_db).unwrap();
        let presets = engine
            .try_dispatch("search.presets.list", &json!({}))
            .unwrap()
            .unwrap();
        assert_eq!(presets["data"]["items"].as_array().unwrap().len(), 1);
        assert_eq!(presets["data"]["items"][0]["id"], "p_sky");

        let sky = engine
            .try_dispatch("local_ranking.list", &json!({ "presetId": "p_sky" }))
            .unwrap()
            .unwrap();
        assert_eq!(sky["data"]["totalCount"], 1);
        assert_eq!(sky["data"]["items"][0]["id"], 100002);

        let _ = std::fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn cli_dictionary_tags_and_agent_bookmark_workflow_isolated_by_freya_root() {
        let dir = temp_dir("dict_agent_e2e");
        let freya_root = dir.join("freya");
        let jsonl = dir.join("danbooru.jsonl");
        std::fs::write(
            &jsonl,
            r#"{"raw_tag":"blue_eyes","canonical_tag":"blue_eyes","aliases":["azure_eyes"],"cn_name":"蓝眼睛","post_count":100}"#,
        )
        .unwrap();

        let build_ptilo = || {
            let mut host = CliHost::new("ptilo", "Ptilo CLI", "0.1.0");
            host.mount_module(Box::new(PtiloCliModule), MountMode::RootPromoted);
            host
        };
        let root_str = freya_root.to_str().unwrap();

        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "dictionary",
                    "import",
                    "--site",
                    "danbooru",
                    "--input-format",
                    "jsonl_patch",
                    "--path",
                    jsonl.to_str().unwrap(),
                    "--revision",
                    "cli_r1",
                ])
                .await,
            0
        );
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "tags",
                    "lookup",
                    "--site",
                    "danbooru",
                    "azure_eyes",
                ])
                .await,
            0
        );
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "tags",
                    "search",
                    "--site",
                    "danbooru",
                    "蓝眼",
                ])
                .await,
            0
        );
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "tags",
                    "override",
                    "set",
                    "--site",
                    "danbooru",
                    "--locked",
                    "blue_eyes",
                    "人工蓝眼",
                ])
                .await,
            0
        );
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "bookmarks",
                    "local-tags",
                    "patch",
                    "--source",
                    "danbooru",
                    "555",
                    "--add",
                    "精选",
                ])
                .await,
            0
        );
        // Dry-run organize produces plan persisted in ptilo_agent_ops.db
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "bookmarks",
                    "organize",
                    "--source",
                    "danbooru",
                    "--target-scope",
                    "local_tags",
                    "--work-id",
                    "555",
                    "--add",
                    "待分类",
                ])
                .await,
            0
        );

        let db = freya_root.join(".freya/projects/ptilo/database/ptilo_rust.db");
        let engine = LocalEngine::open(&db).unwrap();
        let plans = engine
            .try_dispatch("agent_ops.bookmarks.list", &json!({}))
            .unwrap()
            .unwrap();
        let pid = plans["data"]["items"][0]["planId"]
            .as_str()
            .unwrap()
            .to_string();
        let phash = plans["data"]["items"][0]["planHash"]
            .as_str()
            .unwrap()
            .to_string();

        // Missing --confirm fails non-zero
        assert_ne!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "bookmarks",
                    "organize",
                    "--apply",
                    "--plan-id",
                    &pid,
                    "--plan-hash",
                    &phash,
                    "--idempotency-key",
                    "cli-k1",
                ])
                .await,
            0
        );

        // With --confirm applies cleanly, then rollback restores pre-image
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "bookmarks",
                    "organize",
                    "--apply",
                    "--confirm",
                    "--plan-id",
                    &pid,
                    "--plan-hash",
                    &phash,
                    "--idempotency-key",
                    "cli-k1",
                ])
                .await,
            0
        );
        assert_eq!(
            engine
                .dictionary()
                .list_bookmark_local_tags("danbooru", None, "555")
                .unwrap(),
            vec!["待分类".to_string(), "精选".to_string()]
        );

        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "bookmarks",
                    "ops",
                    "rollback",
                    "--confirm",
                    &pid,
                ])
                .await,
            0
        );
        assert_eq!(
            engine
                .dictionary()
                .list_bookmark_local_tags("danbooru", None, "555")
                .unwrap(),
            vec!["精选".to_string()]
        );

        assert!(
            freya_root
                .join(".freya/shared/dictionaries/ptilo/manifest.json")
                .is_file()
        );
        assert!(
            freya_root
                .join(".freya/projects/ptilo/database/ptilo_tag_user.db")
                .is_file()
        );
        assert!(
            freya_root
                .join(".freya/projects/ptilo/database/ptilo_agent_ops.db")
                .is_file()
        );
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn cli_telegram_and_x_commands_work_offline_with_freya_isolation() {
        let dir = temp_dir("tg_x_offline");
        let freya_root = dir.join("freya");
        let root_str = freya_root.to_str().unwrap();
        let cookies_path = dir.join("x_cookies.json");
        std::fs::write(
            &cookies_path,
            r#"[{"name":"auth_token","value":"cli-fixture-token","domain":".x.com"},{"name":"ct0","value":"cli-fixture-csrf","domain":".x.com"}]"#,
        )
        .unwrap();

        let build_ptilo = || {
            let mut host = CliHost::new("ptilo", "Ptilo CLI", "0.1.0");
            host.mount_module(Box::new(PtiloCliModule), MountMode::RootPromoted);
            host
        };

        // Telegram status without session.db returns authenticated=false offline.
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "telegram",
                    "status",
                ])
                .await,
            0
        );
        assert!(
            !freya_root
                .join(".freya/projects/ptilo/database/telegram/session.db")
                .exists()
        );

        // X capabilities works offline with and without Cookie Editor JSON.
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "x",
                    "capabilities",
                ])
                .await,
            0
        );
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "x",
                    "capabilities",
                    "--cookies",
                    cookies_path.to_str().unwrap(),
                ])
                .await,
            0
        );
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "x",
                    "session",
                    "import",
                    cookies_path.to_str().unwrap(),
                ])
                .await,
            0
        );

        let _ = std::fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn cli_site_tags_sync_default_history_and_json_edit_roundtrip() {
        let dir = temp_dir("site_tags_cli");
        let freya_root = dir.join("freya");
        let root_str = freya_root.to_str().unwrap();

        let build_ptilo = || {
            let mut host = CliHost::new("ptilo", "Ptilo CLI", "0.1.0");
            host.mount_module(Box::new(PtiloCliModule), MountMode::RootPromoted);
            host
        };

        let jsonl = dir.join("danbooru.jsonl");
        std::fs::write(
            &jsonl,
            r#"{"raw_tag":"blue_eyes","canonical_tag":"blue_eyes","aliases":[],"cn_name":"蓝眼睛","post_count":100}"#,
        )
        .unwrap();
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "dictionary",
                    "import",
                    "--site",
                    "danbooru",
                    "--input-format",
                    "jsonl_patch",
                    "--path",
                    jsonl.to_str().unwrap(),
                    "--revision",
                    "site_tags_r1",
                ])
                .await,
            0
        );

        let db_path = freya_root.join(".freya/projects/ptilo/database/ptilo_rust.db");
        {
            let engine = LocalEngine::open(&db_path).unwrap();
            for (provider, term) in [
                ("danbooru", "1girl"),
                ("gelbooru", "solo"),
                ("wallhaven", "anime"),
            ] {
                engine
                    .try_dispatch(
                        "search.history.record",
                        &json!({"providerId": provider, "term": term}),
                    )
                    .unwrap();
            }
        }

        for tag in ["ブルーアーカイブ", "蓝眼睛"] {
            assert_eq!(
                build_ptilo()
                    .run_with_args([
                        "ptilo",
                        "--format",
                        "json",
                        "--freya-root",
                        root_str,
                        "tags",
                        "sites",
                        "set",
                        "pixiv",
                        tag,
                    ])
                    .await,
                0
            );
        }

        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "tags",
                    "sites",
                    "sync",
                    "--source",
                    "pixiv",
                ])
                .await,
            0
        );

        let exported_path = freya_root.join(".freya/projects/ptilo/site_favorite_tags.json");
        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "tags",
                    "sites",
                    "export",
                ])
                .await,
            0
        );
        assert!(exported_path.is_file());

        let mut doc: Value =
            serde_json::from_str(&std::fs::read_to_string(&exported_path).unwrap()).unwrap();
        let booru_favs = doc["sites"]["booru"]["favorites"].as_array_mut().unwrap();
        assert!(booru_favs.contains(&json!("blue_archive")));
        assert!(booru_favs.contains(&json!("blue_eyes")));
        booru_favs.push(json!("silver_hair"));
        std::fs::write(&exported_path, serde_json::to_string_pretty(&doc).unwrap()).unwrap();

        assert_eq!(
            build_ptilo()
                .run_with_args([
                    "ptilo",
                    "--format",
                    "json",
                    "--freya-root",
                    root_str,
                    "tags",
                    "sites",
                    "import",
                ])
                .await,
            0
        );

        let engine = LocalEngine::open(&db_path).unwrap();
        let listed = engine
            .try_dispatch("tags.sites.list", &json!({}))
            .unwrap()
            .unwrap()["data"]
            .clone();
        let final_booru: Vec<String> = listed["sites"]["booru"]["favorites"]
            .as_array()
            .unwrap()
            .iter()
            .filter_map(Value::as_str)
            .map(ToOwned::to_owned)
            .collect();
        assert!(final_booru.contains(&"blue_archive".to_string()));
        assert!(final_booru.contains(&"blue_eyes".to_string()));
        assert!(final_booru.contains(&"silver_hair".to_string()));

        let _ = std::fs::remove_dir_all(&dir);
    }
}
