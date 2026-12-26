use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{SystemTime, UNIX_EPOCH};

use ptilo_contracts::PtiloError;
use ptilo_core::PtiloCoreFacade;
use ptilo_domain::{CollectedWorkSummary, LocalRankingSecondaryFilter};
use ptilo_gesture::{GestureEngineConfig, GestureStroke, built_in_templates};
use ptilo_network::BooruEngineKind;
use ptilo_storage::{
    LocalCollectionPoolRow, ROOM_V14_BASELINE_SQL, SqliteKeepRepository, SqliteLocalPoolRepository,
};
use rusqlite::{Connection, params};
use serde_json::{Value, json};

use crate::local_extended::{self, EXTENDED_TABLES_SQL, StoredAccountProfile, StoredAccountTokens};

mod bookmark_similarity;
mod dispatch;
mod support;
use support::*;

const EXTRA_LOCAL_TABLES_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_watch_later (
    workId INTEGER NOT NULL,
    workType TEXT NOT NULL DEFAULT 'illust',
    title TEXT NOT NULL DEFAULT '',
    authorName TEXT NOT NULL DEFAULT '',
    coverUrl TEXT NOT NULL DEFAULT '',
    addedAt INTEGER NOT NULL,
    PRIMARY KEY(workId, workType)
);
CREATE TABLE IF NOT EXISTS ptilo_muted_tags (
    tagName TEXT NOT NULL PRIMARY KEY,
    createdAt INTEGER NOT NULL
);
"#;

const SUPPORTED_METHODS: &[&str] = &[
    "telegram.auth.status",
    "telegram.auth.request_code",
    "telegram.auth.submit_code",
    "telegram.auth.submit_password",
    "telegram.auth.logout",
    "telegram.chats.list",
    "telegram.chats.search",
    "telegram.chats.photo",
    "telegram.messages.search",
    "telegram.messages.history",
    "telegram.messages.image",
    "telegram.messages.video",
    "telegram.messages.video.close",
    "telegram.messages.download",
    "telegram.messages.send",
    "system.ping",
    "system.capabilities",
    "system.resolve_pixiv_ip",
    "auth.status",
    "auth.login_refresh_token",
    "auth.save_session",
    "auth.update_tokens",
    "auth.list_full",
    "feed.home",
    "feed.walkthrough",
    "feed.new_illusts",
    "feed.following",
    "ranking.feed",
    "ranking.secondary_filter",
    "search.trending_tags",
    "search.illustrations",
    "illustration.detail",
    "illustration.related",
    "illustration.comments",
    "illustration.ugoira_metadata",
    "illustration.ugoira_to_gif",
    "illustration.ugoira_resolve_gif",
    "bookmark.list",
    "bookmark.add",
    "bookmark.remove",
    "user.detail",
    "user.illustrations",
    "user.manga",
    "user.novels",
    "user.bookmarks",
    "user.follow",
    "user.unfollow",
    "user.workspace_bundle",
    "user.related",
    "user.following",
    "user.filter_works",
    "collection.filter",
    "novel.recommended",
    "novel.following",
    "novel.read",
    "novel.export_txt",
    "novel.import_txt",
    "media.fetch_image",
    "media.prefetch_images",
    "media.cache_stats",
    "media.cache_clear",
    "media.cache_prune",
    "download.illust",
    "download.local_pages",
    "download.get_work_metadata",
    "download.save_work_metadata",
    "network.race_image_hosts",
    "network.image_host_stats",
    "network.layered_probe",
    "cache.stats",
    "cache.clear",
    "offline_queue.enqueue",
    "offline_queue.list",
    "offline_queue.remove",
    "offline_queue.clear",
    "offline_queue.flush",
    "keep.list",
    "keep.add",
    "keep.remove",
    "keep.toggle",
    "keep.status",
    "watch_later.list",
    "watch_later.add",
    "watch_later.remove",
    "mute.list",
    "mute.tag.add",
    "mute.tag.remove",
    "mute.context.get",
    "mute.context.set",
    "mute.filter_works",
    "pool.list",
    "pool.create",
    "pool.delete",
    "pool.query",
    "pool.stats",
    "gesture.templates",
    "gesture.config.get",
    "gesture.config.set",
    "gesture.preview",
    "gesture.recognize",
    "booru.plan_query",
    "storage.inspect",
    "storage.import_room_legacy",
    "reader.wheel.step",
    "novel.merge.sort",
    "novel.merge",
    "search.history.list",
    "search.history.record",
    "search.history.remove",
    "search.history.clear",
    "search.history.pin_toggle",
    "search.visibility.get",
    "search.visibility.set",
    "search.visibility.resolve",
    "search.presets.list",
    "search.presets.save",
    "search.presets.delete",
    "search.presets.reorder",
    "search.presets.mark_read",
    "tags.favorites.list",
    "tags.favorites.toggle",
    "tags.sites.list",
    "tags.sites.set",
    "tags.sites.merge",
    "tags.sites.sync_all",
    "tags.sites.export_file",
    "tags.sites.import_file",
    "local_ranking.list",
    "local_ranking.collect",
    "local_ranking.clear",
    "source.media.classify",
    "source.media.filter",
    "source.media.translate_query",
    "source_bookmark.list",
    "source_bookmark.add",
    "source_bookmark.remove",
    "source_bookmark.toggle",
    "source_bookmark.status",
    "source_bookmark.export",
    "source_bookmark.import",
    "source_bookmark.sync_toggle",
    "source_follow.list",
    "source_follow.add",
    "source_follow.remove",
    "source_follow.status",
    "source_follow.toggle_remote",
    "source_follow.sync_remote",
    "pawchive.account_login",
    "pawchive.account_validate",
    "booru.related_artists",
    "bookmark_similarity.index",
    "bookmark_similarity.cached",
    "bookmark_similarity.list",
    "bookmark_similarity.decide",
    "bookmark_similarity.remove",
    "mirror.upsert_batch",
    "mirror.query",
    "mirror.facets",
    "mirror.state",
    "mirror.sync",
    "mirror.clear",
    "mirror.remove_target",
    "mirror.reconcile_window",
    "booru.presets",
    "query.plan",
    "query.filter_local",
    "source.capabilities",
    "workspace.list",
    "workspace.switch",
    "workspace.upsert",
    "workspace.delete",
    "workspace.nav.back",
    "discovery.feedback",
    "discovery.rank",
    "tags.map_query",
    "tags.analyze_hints",
    "tags.cooccurrence",
    "subscription.list",
    "subscription.upsert",
    "subscription.record_check",
    "subscription.delete",
    "booru_download.list",
    "booru_download.restore_pending",
    "booru_download.enqueue",
    "booru_download.enqueue_batch",
    "booru_download.pause",
    "booru_download.resume",
    "booru_download.plan_range",
    "booru_download.cancel",
    "booru_download.clear_completed",
    "tasks.list",
    "tasks.cancel",
    "tasks.pause",
    "tasks.resume",
    "tasks.retry",
    "tasks.retry_all",
    "tasks.delete",
    "tasks.clear_completed",
    "tasks.history.list",
    "tasks.history.delete",
    "tasks.history.clear",
    "booru_download.execute_one",
    "booru_download.plan_bulk",
    "booru_download.execute_batch",
    "booru.probe_url",
    "booru.diagnose_site",
    "booru.verify_account",
    "booru.web_links",
    "booru.session.save",
    "booru.session.get",
    "booru.session.clear",
    "booru.session.list",
    "booru.challenge_plan",
    "task.save",
    "task.get",
    "task.list",
    "task.delete",
    "bookmark_state.get",
    "bookmark_state.list",
    "bookmark_state.set",
    "bookmark_state.remove",
    "bookmark_state.clear_account",
    "feed_filter.get",
    "feed_filter.set",
    "feed_progress.get",
    "feed_progress.save",
    "feed_progress.delete",
    "feed_progress.clear",
    "feed_progress.list",
    "feed_progress.archive",
    "feed_progress.replace_archive",
    "network.doh_resolve",
    "network.validate_proxy",
    "network.diagnose",
    "layout.pack_widget_slots",
    "workspace.pack_widget_slots",
    "layout.resolve_widget_board",
    "workspace.resolve_widget_board",
    "downloads.summarize_queue",
    "download.summarize_queue",
    "library.filter_items",
    "mirror.filter_library",
    "stats.compute_overview",
    "history.compute_stats",
    "tags.plan_batch_actions",
    "ranking.dimensions",
    "danmaku.filter",
    "quick_review.load",
    "quick_review.save",
    "quick_review.reset",
    "settings.effective",
    "artist.resolve",
    "artist.works",
    "artist.identities.get",
    "artist.identities.list",
    "artist.identities.upsert",
    "artist.link",
    "artist.unlink",
    "dictionary.status",
    "dictionary.list_versions",
    "dictionary.import",
    "dictionary.sync",
    "dictionary.sync_progress",
    "dictionary.check_updates",
    "dictionary.rollback",
    "dictionary.crosslink.build",
    "dictionary.override.set",
    "dictionary.override.delete",
    "dictionary.override.list",
    "dictionary.alias.add",
    "dictionary.alias.delete",
    "tags.lookup",
    "tags.correspond",
    "tags.search",
    "tags.translate_batch",
    "tags.resolve_for_remote",
    "tags.archive.observed_list",
    "bookmark.detail_tags",
    "bookmark.tags.list",
    "bookmark.tag.rename",
    "bookmark.tag.delete",
    "bookmarks.list",
    "bookmarks.inspect",
    "bookmarks.local_tags.patch",
    "bookmarks.sync",
    "agent_ops.bookmarks.plan",
    "agent_ops.bookmarks.apply",
    "agent_ops.bookmarks.retry",
    "agent_ops.bookmarks.rollback",
    "agent_ops.bookmarks.list",
    "agent_ops.bookmarks.inspect",
    "reactions.catalog.list",
    "reactions.emoji.upsert",
    "reactions.emoji.delete",
    "reactions.emoji.reorder",
    "reactions.get",
    "reactions.batch_get",
    "reactions.toggle",
    "reactions.set",
    "reactions.rating.set",
    "reactions.batch_apply",
    "reactions.apply_artist_to_works",
    "reactions.undo",
    "reactions.recent.list",
    "reactions.keep_vault.summary",
    "saved_views.list",
    "saved_views.upsert",
    "saved_views.delete",
];

/// Self-owned Rust local engine backing SQLite persistence (Room v14 compatible),
/// gesture recognition, secondary ranking filter, and Booru query planning.
pub struct LocalEngine {
    pub(crate) mirror_run: tokio::sync::Mutex<()>,
    facade: PtiloCoreFacade,
    database_path: PathBuf,
    conn: Mutex<Connection>,
    pub(crate) dictionary: Arc<ptilo_dictionary::DictionaryStore>,
    pub(crate) agent_ops: Arc<crate::agent_ops::AgentOpsStore>,
    pub(crate) social_cache: Arc<crate::social_cache::SocialCacheStore>,
    network_settings_version: AtomicU64,
    sync_clock: crate::cloud_and_oauth::crdt_merge::SyncClock,
}

impl Default for LocalEngine {
    fn default() -> Self {
        Self::new()
    }
}

fn derive_companion_paths(db_path: &Path) -> (PathBuf, PathBuf, PathBuf) {
    let parent = db_path.parent().unwrap_or_else(|| Path::new("."));
    let dict_dir = if parent.file_name().and_then(|s| s.to_str()) == Some("database")
        && let Some(proj_dir) = parent.parent()
        && proj_dir.file_name().and_then(|s| s.to_str()) == Some(freya_core::PROJECT_PTILO)
        && let Some(projects_dir) = proj_dir.parent()
        && projects_dir.file_name().and_then(|s| s.to_str()) == Some("projects")
        && let Some(freya_root) = projects_dir.parent()
    {
        freya_root
            .join("shared")
            .join("dictionaries")
            .join(freya_core::PROJECT_PTILO)
    } else {
        parent.join("dictionaries").join(freya_core::PROJECT_PTILO)
    };
    (
        dict_dir,
        parent.join("ptilo_tag_user.db"),
        parent.join("ptilo_agent_ops.db"),
    )
}

impl LocalEngine {
    pub fn new() -> Self {
        let db_path = resolve_default_db_path();
        Self::open_internal(&db_path, None, None).unwrap_or_else(|err| {
            eprintln!(
                "[ptilo-engine] LocalEngine::open({}) failed, falling back to in-memory store: {err:?}",
                db_path.display()
            );
            Self::open_in_memory().expect("open in-memory ptilo local engine")
        })
    }

    pub fn open_in_memory() -> Result<Self, PtiloError> {
        let dict = Arc::new(
            ptilo_dictionary::DictionaryStore::new_in_memory().map_err(|e| {
                PtiloError::Storage {
                    message: e.to_string(),
                }
            })?,
        );
        let agent_ops = Arc::new(crate::agent_ops::AgentOpsStore::new_in_memory()?);
        Self::open_internal(Path::new(":memory:"), Some(dict), Some(agent_ops))
    }

    pub fn open(db_path: &Path) -> Result<Self, PtiloError> {
        if db_path == Path::new(":memory:") {
            return Self::open_in_memory();
        }
        let (dict_dir, tag_user_db, agent_ops_db) = derive_companion_paths(db_path);
        let dict = Arc::new(
            ptilo_dictionary::DictionaryStore::open(&dict_dir, &tag_user_db).map_err(|e| {
                PtiloError::Storage {
                    message: e.to_string(),
                }
            })?,
        );
        let agent_ops = Arc::new(crate::agent_ops::AgentOpsStore::open(&agent_ops_db)?);
        Self::open_internal(db_path, Some(dict), Some(agent_ops))
    }

    pub fn open_with_paths(
        db_path: &Path,
        dict_dir: &Path,
        tag_user_db: &Path,
        agent_ops_db: &Path,
    ) -> Result<Self, PtiloError> {
        let dict = Arc::new(
            ptilo_dictionary::DictionaryStore::open(dict_dir, tag_user_db).map_err(|e| {
                PtiloError::Storage {
                    message: e.to_string(),
                }
            })?,
        );
        let agent_ops = Arc::new(crate::agent_ops::AgentOpsStore::open(agent_ops_db)?);
        Self::open_internal(db_path, Some(dict), Some(agent_ops))
    }

    pub fn dictionary(&self) -> &Arc<ptilo_dictionary::DictionaryStore> {
        &self.dictionary
    }

    pub(crate) fn database_path(&self) -> &Path {
        &self.database_path
    }

    fn open_internal(
        db_path: &Path,
        dict_override: Option<Arc<ptilo_dictionary::DictionaryStore>>,
        agent_ops_override: Option<Arc<crate::agent_ops::AgentOpsStore>>,
    ) -> Result<Self, PtiloError> {
        if db_path != Path::new(":memory:")
            && let Some(parent) = db_path.parent()
        {
            let _ = std::fs::create_dir_all(parent);
        }
        let conn = if db_path == Path::new(":memory:") {
            Connection::open_in_memory().map_err(sql_err)?
        } else {
            Connection::open(db_path).map_err(sql_err)?
        };
        if db_path != Path::new(":memory:") {
            let _ = freya_core::apply_sqlite_journal_pragmas(&conn);
        }
        init_schema(&conn)?;
        let ts = now_ms();
        let _ = crate::ptilo_compat_sync::backfill_from_settings_kv_extensions(&conn, ts);
        // 旧版 ptilo_room.db 不再在启动时自动导入（也不删除），保留显式离线导入入口。
        let facade = PtiloCoreFacade::new();
        if let Ok(raw_cfg) = conn.query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = 'gesture.engineConfigJson' LIMIT 1;",
            [],
            |r| r.get::<_, String>(0),
        ) && let Ok(cfg) = serde_json::from_str::<GestureEngineConfig>(&raw_cfg)
        {
            let _ = facade.update_gesture_config(cfg);
        }
        let dictionary =
            match dict_override {
                Some(d) => d,
                None => Arc::new(ptilo_dictionary::DictionaryStore::new_in_memory().map_err(
                    |e| PtiloError::Storage {
                        message: e.to_string(),
                    },
                )?),
            };
        let agent_ops = match agent_ops_override {
            Some(a) => a,
            None => Arc::new(crate::agent_ops::AgentOpsStore::new_in_memory()?),
        };
        let social_cache = Arc::new(
            crate::social_cache::SocialCacheStore::open_for_ptilo_db(db_path)
                .or_else(|_| crate::social_cache::SocialCacheStore::open_in_memory())?,
        );
        let hlc_watermark = local_extended::load_sync_hlc_watermark(&conn).unwrap_or(0);
        Ok(Self {
            mirror_run: Default::default(),
            facade,
            database_path: db_path.to_path_buf(),
            conn: Mutex::new(conn),
            dictionary,
            agent_ops,
            social_cache,
            network_settings_version: AtomicU64::new(1),
            sync_clock: crate::cloud_and_oauth::crdt_merge::SyncClock::new(hlc_watermark),
        })
    }

    /// Returns a monotonic unix millisecond timestamp backed by `uhlc::HLC`.
    pub fn clock_now_ms(&self) -> i64 {
        self.sync_clock.now_ms()
    }

    /// Advances the local `uhlc::HLC` using a remote sync timestamp and persists the watermark.
    pub fn observe_remote_sync_timestamp(&self, remote_ts_ms: i64) {
        if let Some(advanced) = self.sync_clock.observe_remote_ms(remote_ts_ms)
            && let Ok(conn) = self.lock_conn()
        {
            let _ = local_extended::save_sync_hlc_watermark(&conn, advanced, advanced);
        }
    }

    pub fn network_settings_version(&self) -> u64 {
        self.network_settings_version.load(Ordering::Acquire)
    }

    pub fn load_effective_network_config(&self) -> crate::direct_config::EffectiveNetworkConfig {
        self.lock_conn()
            .map(|conn| crate::direct_config::EffectiveNetworkConfig::from_sqlite(&conn))
            .unwrap_or_default()
    }

    pub fn save_account_session(
        &self,
        user_id: u64,
        user_name: &str,
        user_account: &str,
        access_token: &str,
        refresh_token: &str,
    ) -> Result<(), PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::save_account(
            &conn,
            user_id,
            user_name,
            user_account,
            access_token,
            refresh_token,
            now_ms(),
        )
    }

    pub fn load_account_profile(
        &self,
        user_id: u64,
    ) -> Result<Option<StoredAccountProfile>, PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::load_account_profile(&conn, user_id)
    }

    pub fn update_account_profile(
        &self,
        user_id: u64,
        user_name: &str,
        user_account: &str,
        avatar_url: &str,
        is_premium: bool,
    ) -> Result<(), PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::update_account_profile(
            &conn,
            user_id,
            user_name,
            user_account,
            avatar_url,
            is_premium,
            now_ms(),
        )
    }

    pub fn count_accounts(&self) -> Result<usize, PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::count_accounts(&conn)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn save_account_session_full(
        &self,
        user_id: u64,
        user_name: &str,
        user_account: &str,
        avatar_url: &str,
        access_token: &str,
        refresh_token: &str,
        is_premium: bool,
        expires_at: i64,
    ) -> Result<(), PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::save_account_full(
            &conn,
            user_id,
            user_name,
            user_account,
            avatar_url,
            access_token,
            refresh_token,
            is_premium,
            expires_at,
            now_ms(),
        )
    }

    pub fn load_active_account(&self) -> Result<Option<StoredAccountTokens>, PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::load_active_account(&conn)
    }

    pub fn switch_account(&self, user_id: u64) -> Result<Option<StoredAccountTokens>, PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::switch_account_in_db(&conn, user_id, now_ms())
    }

    pub fn load_sync_state(
        &self,
    ) -> Result<(Value, crate::cloud_and_oauth::SyncSecrets, String), PtiloError> {
        let conn = self.lock_conn()?;
        let cfg = local_extended::load_sync_config(&conn)?;
        let secrets = local_extended::load_sync_secrets(&conn)?;
        let snapshot = local_extended::build_cloud_sync_snapshot_json_with_dict(
            &conn,
            Some(&self.dictionary),
            self.clock_now_ms(),
        )?;
        Ok((cfg, secrets, snapshot))
    }

    pub fn load_sync_base_snapshot(&self) -> Result<Option<String>, PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::load_sync_base_snapshot(&conn)
    }

    pub fn apply_merged_sync_snapshot(&self, merged: &Value) -> Result<(), PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::apply_merged_sync_snapshot_with_dict(
            &conn,
            Some(&self.dictionary),
            merged,
            self.clock_now_ms(),
        )
    }

    pub fn apply_merged_sync_snapshot_guarded(
        &self,
        captured_local: &Value,
        merged: &Value,
    ) -> Result<local_extended::SyncApplyReport, PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::apply_merged_sync_snapshot_guarded_with_dict(
            &conn,
            Some(&self.dictionary),
            Some(captured_local),
            merged,
            self.clock_now_ms(),
        )
    }

    pub fn update_sync_status(&self, mut cfg: Value, summary: &str) -> Result<i64, PtiloError> {
        let ts = now_ms();
        let conn = self.lock_conn()?;
        let secrets = local_extended::load_sync_secrets(&conn)?;
        if let Some(obj) = cfg.as_object_mut() {
            obj.insert("lastTimestamp".into(), json!(ts));
            obj.insert("lastSummary".into(), json!(summary));
        }
        local_extended::save_sync_config_and_secrets(&conn, &cfg, &secrets, ts)?;
        Ok(ts)
    }

    pub fn upsert_pool_posts(
        &self,
        pool_id: &str,
        posts: &[crate::booru_client::BooruPostItem],
    ) -> Result<usize, PtiloError> {
        let ts = now_ms();
        let conn = self.lock_conn()?;
        let repo = SqliteLocalPoolRepository::new(&conn);
        for post in posts {
            let row = crate::booru_client::post_to_storage_row(post, ts);
            let tags: Vec<(String, String)> = post
                .tags
                .iter()
                .map(|t| (t.clone(), "general".to_string()))
                .collect();
            repo.upsert_artwork_with_tags(pool_id, &row, &tags, ts)?;
        }
        Ok(posts.len())
    }

    pub fn load_search_preset_by_id(&self, id: &str) -> Result<Option<Value>, PtiloError> {
        let conn = self.lock_conn()?;
        crate::search_presets_and_ranking::load_search_preset_by_id(&conn, id)
    }

    pub fn upsert_collected_works_for_preset(
        &self,
        preset_id: &str,
        items: &[Value],
    ) -> Result<usize, PtiloError> {
        let conn = self.lock_conn()?;
        crate::search_presets_and_ranking::upsert_collected_works_for_preset(
            &conn,
            preset_id,
            items,
            now_ms(),
        )
    }

    pub(crate) fn with_conn<T>(
        &self,
        f: impl FnOnce(&Connection) -> Result<T, PtiloError>,
    ) -> Result<T, PtiloError> {
        let conn = self.lock_conn()?;
        f(&conn)
    }

    fn lock_conn(&self) -> Result<std::sync::MutexGuard<'_, Connection>, PtiloError> {
        self.conn.lock().map_err(|_| PtiloError::Internal {
            message: "sqlite connection lock poisoned".into(),
        })
    }
}
