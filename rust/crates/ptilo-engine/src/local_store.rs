use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::sync::atomic::{AtomicU64, Ordering};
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
    "booru.related_artists",
    "mirror.upsert_batch",
    "mirror.query",
    "mirror.facets",
    "mirror.state",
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
];

/// Self-owned Rust local engine backing SQLite persistence (Room v14 compatible),
/// gesture recognition, secondary ranking filter, and Booru query planning.
pub struct LocalEngine {
    facade: PtiloCoreFacade,
    conn: Mutex<Connection>,
    network_settings_version: AtomicU64,
    sync_clock: crate::cloud_and_oauth::crdt_merge::SyncClock,
}

impl Default for LocalEngine {
    fn default() -> Self {
        Self::new()
    }
}

impl LocalEngine {
    pub fn new() -> Self {
        let db_path = resolve_default_db_path();
        Self::open(&db_path).unwrap_or_else(|err| {
            eprintln!(
                "[ptilo-engine] LocalEngine::open({}) failed, falling back to in-memory store: {err:?}",
                db_path.display()
            );
            let conn = Connection::open_in_memory().expect("open in-memory sqlite");
            let _ = init_schema(&conn);
            Self {
                facade: PtiloCoreFacade::new(),
                conn: Mutex::new(conn),
                network_settings_version: AtomicU64::new(1),
                sync_clock: crate::cloud_and_oauth::crdt_merge::SyncClock::new(0),
            }
        })
    }

    pub fn open(db_path: &Path) -> Result<Self, PtiloError> {
        if let Some(parent) = db_path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let conn = Connection::open(db_path).map_err(sql_err)?;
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
        let hlc_watermark = local_extended::load_sync_hlc_watermark(&conn).unwrap_or(0);
        Ok(Self {
            facade,
            conn: Mutex::new(conn),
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
        let snapshot = local_extended::build_cloud_sync_snapshot_json(&conn, self.clock_now_ms())?;
        Ok((cfg, secrets, snapshot))
    }

    pub fn load_sync_base_snapshot(&self) -> Result<Option<String>, PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::load_sync_base_snapshot(&conn)
    }

    pub fn apply_merged_sync_snapshot(&self, merged: &Value) -> Result<(), PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::apply_merged_sync_snapshot(&conn, merged, self.clock_now_ms())
    }

    pub fn apply_merged_sync_snapshot_guarded(
        &self,
        captured_local: &Value,
        merged: &Value,
    ) -> Result<local_extended::SyncApplyReport, PtiloError> {
        let conn = self.lock_conn()?;
        local_extended::apply_merged_sync_snapshot_guarded(
            &conn,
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

    /// Handles self-owned Rust methods. Returns `Ok(None)` if the method belongs
    /// to remote Pixiv API or an unmigrated legacy domain.
    pub fn try_dispatch(&self, method: &str, params: &Value) -> Result<Option<Value>, PtiloError> {
        if let Some(parity) =
            crate::parity_and_domain::try_dispatch_parity(method, params, self.conn.lock().is_ok())?
        {
            return Ok(Some(parity));
        }
        if let Some(merged) = crate::novel_merge_engine::try_dispatch_novel_merge(method, params)? {
            return Ok(Some(merged));
        }
        if let Some(migrated) = crate::dart_migrated::try_dispatch_migrated(method, params)? {
            return Ok(Some(migrated));
        }
        {
            let conn = self.lock_conn()?;
            let ts = self.clock_now_ms();
            if let Some(operation) = method.strip_prefix("recommendation_history.") {
                return crate::recommendation_history::dispatch(&conn, operation, params, ts)
                    .map(Some);
            }
            if let Some(rm) =
                crate::reader_and_mute::try_dispatch_reader_and_mute(&conn, method, params, ts)?
            {
                return Ok(Some(rm));
            }
            if let Some(ss) =
                crate::source_and_search::try_dispatch_source_and_search(&conn, method, params, ts)?
            {
                return Ok(Some(ss));
            }
            if let Some(sp) =
                crate::search_presets_and_ranking::try_dispatch_search_presets_and_ranking(
                    &conn, method, params, ts,
                )?
            {
                return Ok(Some(sp));
            }
            if let Some(bm) =
                crate::bookmark_mirror::try_dispatch_bookmark_mirror(&conn, method, params, ts)?
            {
                return Ok(Some(bm));
            }
            if let Some(wr) = crate::workspace_registry::try_dispatch_workspace_registry(
                &conn, method, params, ts,
            )? {
                return Ok(Some(wr));
            }
            if let Some(wq) = crate::workspace_and_query::try_dispatch_workspace_and_query(
                &conn, method, params, ts,
            )? {
                return Ok(Some(wq));
            }
            if let Some(dt) = crate::discovery_and_tags::try_dispatch_discovery_and_tags(
                &conn, method, params, ts,
            )? {
                return Ok(Some(dt));
            }
            if let Some(bd) = crate::booru_download_and_diag::try_dispatch_booru_download_local(
                &conn, method, params, ts,
            )? {
                return Ok(Some(bd));
            }
            if let Some(w4) = crate::external_sites::bulk_and_challenge::try_dispatch_wave4_local(
                &conn, method, params, ts,
            )? {
                return Ok(Some(w4));
            }
            if let Some(ext) = local_extended::try_dispatch_extended(&conn, method, params, ts)? {
                let is_network_write = method == "settings.import"
                    || (method == "settings.set"
                        && params
                            .get("key")
                            .and_then(Value::as_str)
                            .is_some_and(|k| k.starts_with("network.")));
                if is_network_write {
                    self.network_settings_version.fetch_add(1, Ordering::AcqRel);
                }
                return Ok(Some(ext));
            }
            if let Some(dse) = crate::desktop_storage_ext::try_dispatch_desktop_storage_ext(
                &conn, method, params, ts,
            )? {
                return Ok(Some(dse));
            }
            if let Some(qr) = crate::quick_review_store::try_dispatch_quick_review_store(
                &conn, method, params, ts,
            )? {
                return Ok(Some(qr));
            }
            if let Some(bs) = crate::workspace_bubbles_state::try_dispatch_bubble_state(
                &conn, method, params, ts,
            )? {
                return Ok(Some(bs));
            }
            if let Some(p1) = crate::p1_domains::try_dispatch_p1_domains(&conn, method, params, ts)?
            {
                return Ok(Some(p1));
            }
            if let Some(p2) = crate::p2_domains::try_dispatch_p2_domains(&conn, method, params, ts)?
            {
                return Ok(Some(p2));
            }
        }
        let out = match method {
            "system.ping" => json!({
                "pong": "true",
                "engine": "venire-single-rust",
                "core": self.facade.ping(),
            }),
            "system.capabilities" => {
                let mut methods: Vec<&str> = SUPPORTED_METHODS.to_vec();
                methods.extend_from_slice(crate::p1_domains::P1_SUPPORTED_METHODS);
                methods.extend_from_slice(crate::quick_review_store::QUICK_REVIEW_STORE_METHODS);
                methods.extend_from_slice(crate::quick_review_sources::QUICK_REVIEW_SOURCE_METHODS);
                methods.extend_from_slice(crate::workspace_bubbles_state::BUBBLE_STATE_METHODS);
                methods.extend_from_slice(crate::workspace_registry::WORKSPACE_REGISTRY_METHODS);
                methods.extend_from_slice(crate::p2_domains::P2_SUPPORTED_METHODS);
                json!({
                    "protocolVersion": "1.1",
                    "backendEngine": "venire-single-rust",
                    "supportedMethods": methods,
                    "mcpToolCount": 31,
                    "gestureTemplateCount": built_in_templates().len(),
                })
            }
            "keep.list" => {
                let conn = self.lock_conn()?;
                let has_scope =
                    params.get("accountId").is_some() || params.get("sourceId").is_some();
                if has_scope {
                    let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                    let src_filter = params.get("sourceId").and_then(Value::as_str);
                    let mut stmt = conn
                        .prepare("SELECT sourceId, nativeId, createdAt FROM ptilo_account_keeps WHERE accountId = ?1 ORDER BY createdAt DESC;")
                        .map_err(sql_err)?;
                    let mut items = Vec::new();
                    for row in stmt
                        .query_map(params![aid], |r| {
                            Ok((
                                r.get::<_, String>(0)?,
                                r.get::<_, String>(1)?,
                                r.get::<_, i64>(2)?,
                            ))
                        })
                        .map_err(sql_err)?
                    {
                        let (sid, nid, ts) = row.map_err(sql_err)?;
                        if let Some(sf) = src_filter
                            && sf != sid
                        {
                            continue;
                        }
                        items.push(json!({ "accountId": aid, "sourceId": sid, "nativeId": nid, "canonicalKey": format!("{sid}:{nid}"), "createdAt": ts }));
                    }
                    envelope(json!({ "items": items }))
                } else {
                    let items = SqliteKeepRepository::new(&conn).list()?;
                    envelope(json!({ "items": items }))
                }
            }
            "keep.add" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv");
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        params
                            .get("artworkId")
                            .and_then(Value::as_i64)
                            .map(|v| v.to_string())
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing artworkId or nativeId".into(),
                    })?;
                let ts = now_ms();
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_account_keeps (accountId, sourceId, nativeId, createdAt) VALUES (?1,?2,?3,?4);",
                    params![aid, sid, native_id, ts],
                )
                .map_err(sql_err)?;
                if aid == 0
                    && sid == "pixiv"
                    && let Ok(id_num) = native_id.parse::<i64>()
                {
                    let _ = SqliteKeepRepository::new(&conn).add(id_num, ts);
                }
                envelope(
                    json!({ "accountId": aid, "sourceId": sid, "nativeId": native_id, "kept": true }),
                )
            }
            "keep.remove" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv");
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        params
                            .get("artworkId")
                            .and_then(Value::as_i64)
                            .map(|v| v.to_string())
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing artworkId or nativeId".into(),
                    })?;
                conn.execute(
                    "DELETE FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                    params![aid, sid, native_id],
                )
                .map_err(sql_err)?;
                if aid == 0
                    && sid == "pixiv"
                    && let Ok(id_num) = native_id.parse::<i64>()
                {
                    let _ = SqliteKeepRepository::new(&conn).remove(id_num);
                }
                envelope(
                    json!({ "accountId": aid, "sourceId": sid, "nativeId": native_id, "kept": false }),
                )
            }
            "keep.toggle" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv");
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        params
                            .get("artworkId")
                            .and_then(Value::as_i64)
                            .map(|v| v.to_string())
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing artworkId or nativeId".into(),
                    })?;
                let exists: i64 = conn
                    .query_row(
                        "SELECT COUNT(*) FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                        params![aid, sid, native_id],
                        |r| r.get(0),
                    )
                    .map_err(sql_err)?;
                let ts = now_ms();
                let kept = if exists > 0 {
                    conn.execute(
                        "DELETE FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                        params![aid, sid, native_id],
                    )
                    .map_err(sql_err)?;
                    if aid == 0
                        && sid == "pixiv"
                        && let Ok(id_num) = native_id.parse::<i64>()
                    {
                        let _ = SqliteKeepRepository::new(&conn).remove(id_num);
                    }
                    false
                } else {
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_account_keeps (accountId, sourceId, nativeId, createdAt) VALUES (?1,?2,?3,?4);",
                        params![aid, sid, native_id, ts],
                    )
                    .map_err(sql_err)?;
                    if aid == 0
                        && sid == "pixiv"
                        && let Ok(id_num) = native_id.parse::<i64>()
                    {
                        let _ = SqliteKeepRepository::new(&conn).add(id_num, ts);
                    }
                    true
                };
                envelope(
                    json!({ "accountId": aid, "sourceId": sid, "nativeId": native_id, "kept": kept }),
                )
            }
            "keep.status" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv");
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        params
                            .get("artworkId")
                            .and_then(Value::as_i64)
                            .map(|v| v.to_string())
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing artworkId or nativeId".into(),
                    })?;
                let exists: i64 = conn
                    .query_row(
                        "SELECT COUNT(*) FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                        params![aid, sid, native_id],
                        |r| r.get(0),
                    )
                    .map_err(sql_err)?;
                envelope(
                    json!({ "accountId": aid, "sourceId": sid, "nativeId": native_id, "kept": exists > 0 }),
                )
            }
            "watch_later.list" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let mut stmt = conn
                    .prepare(
                        "SELECT workId, workType, title, authorName, coverUrl, addedAt \
                         FROM ptilo_account_watch_later WHERE accountId = ?1 ORDER BY addedAt DESC;",
                    )
                    .map_err(sql_err)?;
                let rows = stmt
                    .query_map(params![aid], |r| {
                        Ok(json!({
                            "accountId": aid,
                            "workId": r.get::<_, i64>(0)?,
                            "workType": r.get::<_, String>(1)?,
                            "title": r.get::<_, String>(2)?,
                            "authorName": r.get::<_, String>(3)?,
                            "coverUrl": r.get::<_, String>(4)?,
                            "addedAt": r.get::<_, i64>(5)?,
                        }))
                    })
                    .map_err(sql_err)?;
                let mut items = Vec::new();
                for row in rows {
                    items.push(row.map_err(sql_err)?);
                }
                envelope(Value::Array(items))
            }
            "watch_later.add" => {
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let work_id = req_i64(params, "workId")?;
                let work_type = params
                    .get("workType")
                    .and_then(Value::as_str)
                    .unwrap_or("illust");
                let title = params.get("title").and_then(Value::as_str).unwrap_or("");
                let author = params
                    .get("authorName")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let cover = params.get("coverUrl").and_then(Value::as_str).unwrap_or("");
                let conn = self.lock_conn()?;
                let ts = now_ms();
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_account_watch_later \
                     (accountId, workId, workType, title, authorName, coverUrl, addedAt) \
                     VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7);",
                    params![aid, work_id, work_type, title, author, cover, ts],
                )
                .map_err(sql_err)?;
                if aid == 0 {
                    let _ = conn.execute(
                        "INSERT OR REPLACE INTO ptilo_watch_later (workId, workType, title, authorName, coverUrl, addedAt) VALUES (?1,?2,?3,?4,?5,?6);",
                        params![work_id, work_type, title, author, cover, ts],
                    );
                }
                envelope(json!({ "status": "added", "accountId": aid, "workId": work_id }))
            }
            "watch_later.remove" => {
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let work_id = req_i64(params, "workId")?;
                let work_type = params
                    .get("workType")
                    .and_then(Value::as_str)
                    .unwrap_or("illust");
                let conn = self.lock_conn()?;
                conn.execute(
                    "DELETE FROM ptilo_account_watch_later WHERE accountId = ?1 AND workId = ?2 AND workType = ?3;",
                    params![aid, work_id, work_type],
                )
                .map_err(sql_err)?;
                if aid == 0 {
                    let _ = conn.execute(
                        "DELETE FROM ptilo_watch_later WHERE workId = ?1 AND workType = ?2;",
                        params![work_id, work_type],
                    );
                }
                envelope(json!({ "status": "removed", "accountId": aid, "workId": work_id }))
            }
            "mute.list" => {
                let conn = self.lock_conn()?;
                let mut stmt = conn
                    .prepare("SELECT tagName FROM ptilo_muted_tags ORDER BY createdAt DESC;")
                    .map_err(sql_err)?;
                let rows = stmt
                    .query_map([], |r| Ok(json!({ "tagName": r.get::<_, String>(0)? })))
                    .map_err(sql_err)?;
                let mut tags = Vec::new();
                for row in rows {
                    tags.push(row.map_err(sql_err)?);
                }
                let mut u_stmt = conn
                    .prepare(
                        "SELECT userId, userName FROM ptilo_muted_users ORDER BY createdAt DESC;",
                    )
                    .map_err(sql_err)?;
                let users: Vec<Value> = u_stmt
                    .query_map([], |r| {
                        Ok(json!({ "userId": r.get::<_, i64>(0)?, "userName": r.get::<_, String>(1)? }))
                    })
                    .map_err(sql_err)?
                    .filter_map(Result::ok)
                    .collect();
                let mut w_stmt = conn
                    .prepare("SELECT workId, workType, title FROM ptilo_muted_works ORDER BY createdAt DESC;")
                    .map_err(sql_err)?;
                let works: Vec<Value> = w_stmt
                    .query_map([], |r| {
                        Ok(json!({ "workId": r.get::<_, i64>(0)?, "workType": r.get::<_, String>(1)?, "title": r.get::<_, String>(2)? }))
                    })
                    .map_err(sql_err)?
                    .filter_map(Result::ok)
                    .collect();
                json!({
                    "tags": { "data": tags },
                    "users": { "data": users },
                    "works": { "data": works },
                })
            }
            "mute.tag.add" => {
                let tag = params
                    .get("tag")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing tag".into(),
                    })?;
                let conn = self.lock_conn()?;
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_muted_tags (tagName, createdAt) VALUES (?1, ?2);",
                    params![tag, now_ms()],
                )
                .map_err(sql_err)?;
                json!({ "ok": true })
            }
            "mute.tag.remove" => {
                let tag = params
                    .get("tag")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .unwrap_or("");
                let conn = self.lock_conn()?;
                conn.execute(
                    "DELETE FROM ptilo_muted_tags WHERE tagName = ?1;",
                    params![tag],
                )
                .map_err(sql_err)?;
                json!({ "ok": true })
            }
            "pool.list" => {
                let source_filter = params.get("sourceId").and_then(Value::as_str);
                let conn = self.lock_conn()?;
                let repo = SqliteLocalPoolRepository::new(&conn);
                let mut stmt = conn
                    .prepare(
                        "SELECT poolId, name, sourceId, seedQuery, maxRating, maxPagesPerRun, \
                                maxArtworks, status FROM local_collection_pools ORDER BY updatedAt DESC;",
                    )
                    .map_err(sql_err)?;
                let rows = stmt
                    .query_map([], |r| {
                        Ok((
                            r.get::<_, String>(0)?,
                            r.get::<_, String>(1)?,
                            r.get::<_, String>(2)?,
                            r.get::<_, String>(3)?,
                            r.get::<_, String>(4)?,
                            r.get::<_, i32>(5)?,
                            r.get::<_, i32>(6)?,
                            r.get::<_, String>(7)?,
                        ))
                    })
                    .map_err(sql_err)?;
                let mut pools = Vec::new();
                for row in rows {
                    let (pid, name, sid, seed, rating, pages, max_art, status) =
                        row.map_err(sql_err)?;
                    if let Some(f) = source_filter
                        && sid != f
                    {
                        continue;
                    }
                    let count = repo.count_pool_artworks(&pid).unwrap_or(0);
                    pools.push(json!({
                        "poolId": pid,
                        "name": name,
                        "sourceId": sid,
                        "seedQuery": seed,
                        "maxRating": rating,
                        "maxPagesPerRun": pages,
                        "maxArtworks": max_art,
                        "status": status,
                        "artworkCount": count,
                    }));
                }
                envelope(Value::Array(pools))
            }
            "pool.create" => {
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let seed_query = params
                    .get("seedQuery")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let name = params
                    .get("name")
                    .and_then(Value::as_str)
                    .unwrap_or(seed_query);
                let ts = now_ms();
                let pool_id = params
                    .get("poolId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .unwrap_or_else(|| format!("pool_{source_id}_{ts}"));
                let row = LocalCollectionPoolRow {
                    pool_id: pool_id.clone(),
                    name: name.to_string(),
                    source_id: source_id.to_string(),
                    seed_query: seed_query.to_string(),
                    max_rating: "sensitive".into(),
                    max_pages_per_run: params
                        .get("maxPagesPerRun")
                        .and_then(Value::as_i64)
                        .unwrap_or(20) as i32,
                    max_artworks: params
                        .get("maxArtworks")
                        .and_then(Value::as_i64)
                        .unwrap_or(5000) as i32,
                    auto_interval_minutes: 60,
                    enabled: true,
                    status: "IDLE".into(),
                    created_at: ts,
                    updated_at: ts,
                };
                let conn = self.lock_conn()?;
                SqliteLocalPoolRepository::new(&conn).upsert_pool(&row)?;
                json!({
                    "poolId": row.pool_id,
                    "name": row.name,
                    "sourceId": row.source_id,
                    "seedQuery": row.seed_query,
                    "status": row.status,
                    "maxPagesPerRun": row.max_pages_per_run,
                    "maxArtworks": row.max_artworks,
                    "artworkCount": 0,
                })
            }
            "pool.delete" => {
                let pool_id = params.get("poolId").and_then(Value::as_str).unwrap_or("");
                let conn = self.lock_conn()?;
                let affected = conn
                    .execute(
                        "DELETE FROM local_collection_pools WHERE poolId = ?1;",
                        params![pool_id],
                    )
                    .map_err(sql_err)?;
                json!({ "poolId": pool_id, "deleted": (affected > 0).to_string() })
            }
            "pool.query" => {
                let pool_id = params.get("poolId").and_then(Value::as_str).unwrap_or("");
                let raw_q = params.get("query").and_then(Value::as_str).unwrap_or("");
                let mut include = Vec::new();
                let mut exclude = Vec::new();
                for token in raw_q.split_whitespace() {
                    if let Some(exc) = token.strip_prefix('-') {
                        if !exc.is_empty() {
                            exclude.push(exc.to_string());
                        }
                    } else {
                        include.push(token.to_string());
                    }
                }
                let conn = self.lock_conn()?;
                let ids = SqliteLocalPoolRepository::new(&conn)
                    .query_pool_native_ids(pool_id, &include, &exclude)?;
                json!({ "poolId": pool_id, "nativeIds": ids, "count": ids.len() })
            }
            "pool.stats" => {
                let pool_id = params.get("poolId").and_then(Value::as_str).unwrap_or("");
                let conn = self.lock_conn()?;
                let count = SqliteLocalPoolRepository::new(&conn).count_pool_artworks(pool_id)?;
                json!({ "poolId": pool_id, "artworkCount": count })
            }
            "gesture.templates" => {
                let list: Vec<Value> = self
                    .facade
                    .list_gesture_templates()?
                    .into_iter()
                    .map(|t| {
                        json!({
                            "id": t.id,
                            "displayName": t.display_name,
                            "symbol": t.symbol,
                            "isBuiltIn": t.is_built_in,
                            "orientationMode": t.orientation_mode,
                            "closureRequirement": t.closure_requirement,
                        })
                    })
                    .collect();
                Value::Array(list)
            }
            "gesture.config.get" => {
                let cfg = self.facade.get_gesture_config()?;
                serde_json::to_value(cfg).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "gesture.config.set" => {
                let raw_cfg = params
                    .get("config")
                    .cloned()
                    .unwrap_or_else(|| params.clone());
                let cfg: GestureEngineConfig =
                    serde_json::from_value(raw_cfg).map_err(|e| PtiloError::InvalidArgument {
                        message: e.to_string(),
                    })?;
                self.facade.update_gesture_config(cfg.clone())?;
                let serialized = serde_json::to_string(&cfg).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?;
                let conn = self.lock_conn()?;
                let _ = conn.execute(
                    "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                    params!["gesture.engineConfigJson", serialized, now_ms()],
                );
                serde_json::to_value(cfg).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "gesture.preview" => {
                let stroke: GestureStroke = serde_json::from_value(json!({
                    "points": params.get("points").cloned().unwrap_or_else(|| json!([]))
                }))
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let scopes: Vec<String> = params
                    .get("activeScopes")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_else(|| vec!["global".to_string()]);
                let (recognition, binding) = self.facade.preview_gesture(&stroke, &scopes)?;
                json!({ "recognition": recognition, "binding": binding })
            }
            "gesture.recognize" => {
                let stroke: GestureStroke = serde_json::from_value(json!({
                    "points": params.get("points").cloned().unwrap_or_else(|| json!([]))
                }))
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let scopes: Vec<String> = params
                    .get("activeScopes")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_else(|| vec!["global".to_string()]);
                let res = self.facade.recognize_gesture(&stroke, &scopes)?;
                serde_json::to_value(res).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "ranking.secondary_filter" => {
                let works: Vec<CollectedWorkSummary> = serde_json::from_value(
                    params.get("works").cloned().unwrap_or_else(|| json!([])),
                )
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let filter: LocalRankingSecondaryFilter = serde_json::from_value(
                    params.get("filter").cloned().unwrap_or_else(|| json!({})),
                )
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let ai_assist = params
                    .get("aiTagAssist")
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                let out = self
                    .facade
                    .filter_secondary_ranking(&works, &filter, ai_assist);
                serde_json::to_value(out).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "booru.plan_query" => {
                let engine = params
                    .get("engine")
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let kind = match engine.to_ascii_lowercase().as_str() {
                    "danbooru" => BooruEngineKind::Danbooru,
                    "moebooru" => BooruEngineKind::Moebooru,
                    "gelbooru" => BooruEngineKind::Gelbooru,
                    other => {
                        return Err(PtiloError::InvalidArgument {
                            message: format!("unsupported booru engine: {other}"),
                        });
                    }
                };
                let tags: Vec<String> = params
                    .get("tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let plan = self.facade.plan_booru_search(kind, &tags)?;
                serde_json::to_value(plan).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "storage.inspect" => {
                let path = params.get("dbPath").and_then(Value::as_str).unwrap_or("");
                let snap = self.facade.inspect_sqlite_database(Path::new(path))?;
                serde_json::to_value(snap).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "storage.import_room_legacy" => {
                let room_path = params
                    .get("roomDbPath")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(PathBuf::from)
                    .or_else(|| {
                        resolve_default_db_path()
                            .parent()
                            .map(|p| p.join("ptilo_room.db"))
                    })
                    .ok_or_else(|| PtiloError::NotFound {
                        message: "could not resolve ptilo_room.db path".into(),
                    })?;
                let conn = self.lock_conn()?;
                let report =
                    crate::ptilo_compat_sync::import_from_room_db(&conn, &room_path, now_ms())?;
                envelope(report.to_json())
            }
            "user.filter_works" => envelope(crate::artist_tools::filter_artist_works(params)),
            "collection.filter" => envelope(crate::collection_filter::filter_collection(params)),
            "offline_queue.enqueue" => {
                let m = params
                    .get("method")
                    .and_then(Value::as_str)
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing method".into(),
                    })?;
                let p = params.get("params").cloned().unwrap_or_else(|| json!({}));
                let conn = self.lock_conn()?;
                envelope(crate::offline_queue::enqueue_action(
                    &conn,
                    m,
                    &p,
                    now_ms(),
                )?)
            }
            "offline_queue.list" => {
                let conn = self.lock_conn()?;
                envelope(crate::offline_queue::list_actions_json(&conn)?)
            }
            "offline_queue.remove" => {
                let id = req_i64(params, "id")?;
                let conn = self.lock_conn()?;
                let removed = crate::offline_queue::remove_action(&conn, id)?;
                envelope(json!({ "id": id, "removed": removed }))
            }
            "offline_queue.clear" => {
                let conn = self.lock_conn()?;
                let cleared = crate::offline_queue::clear_actions(&conn)?;
                envelope(json!({ "cleared": cleared }))
            }
            _ => return Ok(None),
        };
        Ok(Some(out))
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
