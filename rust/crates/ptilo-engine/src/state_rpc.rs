use std::collections::BTreeSet;
use std::future::Future;
use std::pin::Pin;
use std::sync::{Arc, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

use ptilo_contracts::PtiloError;
use rusqlite::{OptionalExtension, params};
use serde_json::{Value, json};
use venire_state_core::{
    AccountLibraryState, AccountProfile, AccountSyncEvent, ArtistWorkspaceEvent, ArtworkMuteQuery,
    ContentSource, DownloadEvent, HostAck, HostEffectHandler, HostOperation, LibraryGuardEvent,
    NovelProgressEvent, RuntimeConfig, VenireEvent, VenireStateRuntime,
};

use crate::VendorPixivService;

static STATE_RUNTIME: OnceLock<VenireStateRuntime> = OnceLock::new();

#[derive(Clone)]
enum ServiceProvider {
    Global,
    Owned(Arc<VendorPixivService>),
}

/// In-process Crux `HostEffectHandler` backed by `VendorPixivService.local` SQLite.
/// Executes `HostOperation` side-effects inside Rust without crossing FFI boundaries.
#[derive(Clone)]
pub struct SqliteHostEffectHandler {
    provider: ServiceProvider,
}

impl SqliteHostEffectHandler {
    pub fn global() -> Self {
        Self {
            provider: ServiceProvider::Global,
        }
    }

    pub fn with_service(service: Arc<VendorPixivService>) -> Self {
        Self {
            provider: ServiceProvider::Owned(service),
        }
    }

    fn with_conn<T>(
        &self,
        f: impl FnOnce(&rusqlite::Connection) -> Result<T, PtiloError>,
    ) -> Result<T, String> {
        match &self.provider {
            ServiceProvider::Global => super::service()
                .map_err(ToOwned::to_owned)
                .and_then(|svc| svc.local.with_conn(f).map_err(|e| e.to_string())),
            ServiceProvider::Owned(svc) => svc.local.with_conn(f).map_err(|e| e.to_string()),
        }
    }
}

impl HostEffectHandler for SqliteHostEffectHandler {
    fn handle(
        &self,
        operation: HostOperation,
    ) -> Pin<Box<dyn Future<Output = HostAck> + Send + '_>> {
        let now_ms = unix_now_ms();
        let res = self.with_conn(|conn| persist_host_operation(conn, &operation, now_ms));
        Box::pin(async move {
            match res {
                Ok(()) => HostAck::Ok,
                Err(message) => HostAck::Failed { message },
            }
        })
    }
}

/// Canonical in-process Crux `VenireStateRuntime` shared across FRB (Flutter),
/// UniFFI/JNI (Kotlin CMP), and CLI inside `ptilo-engine`.
///
/// Cold-starts directly from SQLite via `hydrate_runtime_from_service` so
/// accounts, keeps, bookmarks, mutes, downloads, novel progress, and artist
/// follows are restored independently of UI shells.
pub fn state_runtime() -> &'static VenireStateRuntime {
    STATE_RUNTIME.get_or_init(|| {
        let _guard = super::runtime().enter();
        let runtime = VenireStateRuntime::new(
            Arc::new(SqliteHostEffectHandler::global()),
            RuntimeConfig::default(),
        );
        if let Ok(svc) = super::service() {
            hydrate_runtime_from_service(svc, &runtime);
        }
        runtime
    })
}

/// Hydrates a `VenireStateRuntime` from `VendorPixivService`'s SQLite tables.
pub fn hydrate_runtime_from_service(service: &VendorPixivService, runtime: &VenireStateRuntime) {
    let _ = service.local.with_conn(|conn| {
        // 1. Accounts
        let mut account_rows: Vec<(i64, String, String, bool, String)> = Vec::new();
        if let Ok(mut stmt) = conn.prepare(
            "SELECT userId, userName, userAccount, isActive, source \
             FROM ptilo_accounts ORDER BY updatedAt ASC;",
        ) && let Ok(rows) = stmt.query_map([], |r| {
            Ok((
                r.get::<_, i64>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
                r.get::<_, i64>(3)? != 0,
                r.get::<_, String>(4)?,
            ))
        }) {
            for row in rows.flatten() {
                account_rows.push(row);
            }
        }

        let mut registered_accounts: Vec<(i64, String)> = Vec::new();
        for (user_id, user_name, user_account, is_active, source) in account_rows {
            let provider = if source.trim().is_empty() {
                "pixiv".to_string()
            } else {
                source.trim().to_ascii_lowercase()
            };
            let account_id = format!("{provider}:{user_id}");
            let display_name = if !user_name.trim().is_empty() {
                user_name
            } else if !user_account.trim().is_empty() {
                user_account
            } else {
                account_id.clone()
            };
            let _ = runtime.dispatch(VenireEvent::AccountSync(
                AccountSyncEvent::RegisterAccount {
                    profile: AccountProfile {
                        account_id: account_id.clone(),
                        display_name,
                        provider,
                    },
                    activate: is_active,
                },
            ));
            registered_accounts.push((user_id, account_id));
        }

        if registered_accounts.is_empty() {
            let guest_id = "pixiv:0".to_string();
            let _ = runtime.dispatch(VenireEvent::AccountSync(
                AccountSyncEvent::RegisterAccount {
                    profile: AccountProfile {
                        account_id: guest_id.clone(),
                        display_name: "Guest".to_string(),
                        provider: "pixiv".to_string(),
                    },
                    activate: true,
                },
            ));
            registered_accounts.push((0, guest_id));
        }

        // 2. Global Mute Rules
        let mut muted_tags = BTreeSet::new();
        if let Ok(mut stmt) = conn.prepare("SELECT tagName FROM ptilo_muted_tags;")
            && let Ok(rows) = stmt.query_map([], |r| r.get::<_, String>(0))
        {
            for tag in rows.flatten() {
                let norm = tag.trim().to_ascii_lowercase();
                if !norm.is_empty() {
                    muted_tags.insert(norm);
                }
            }
        }

        let mut muted_pixiv_user_ids = BTreeSet::new();
        if let Ok(mut stmt) = conn.prepare("SELECT userId FROM ptilo_muted_users;")
            && let Ok(rows) = stmt.query_map([], |r| r.get::<_, i64>(0))
        {
            for uid in rows.flatten() {
                muted_pixiv_user_ids.insert(uid.to_string());
            }
        }

        let mut muted_pixiv_work_ids = BTreeSet::new();
        let mut muted_external_keys = BTreeSet::new();
        if let Ok(mut stmt) = conn.prepare("SELECT workId, workType FROM ptilo_muted_works;")
            && let Ok(rows) =
                stmt.query_map([], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?)))
        {
            for (wid, wtype) in rows.flatten() {
                if wtype.contains(':') {
                    muted_external_keys.insert(wtype);
                } else {
                    muted_pixiv_work_ids.insert(wid.to_string());
                }
            }
        }

        // 3. Per-account Keeps & Bookmarks
        for (aid, account_id) in &registered_accounts {
            let mut kept_keys = BTreeSet::new();
            if let Ok(mut stmt) = conn.prepare(
                "SELECT sourceId, nativeId FROM ptilo_account_keeps WHERE accountId = ?1;",
            ) && let Ok(rows) =
                stmt.query_map(params![aid], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))
            {
                for (src, nid) in rows.flatten() {
                    let s = if src.trim().is_empty() { "pixiv" } else { src.trim() };
                    kept_keys.insert(format!("{s}:{}", nid.trim()));
                }
            }

            let mut bookmarked_ids = BTreeSet::new();
            if let Ok(mut stmt) = conn.prepare(
                "SELECT illustId FROM ptilo_bookmark_states WHERE accountId = ?1 AND bookmarked != 0;",
            ) && let Ok(rows) = stmt.query_map(params![aid], |r| r.get::<_, i64>(0))
            {
                for iid in rows.flatten() {
                    bookmarked_ids.insert(iid.to_string());
                }
            }
            let prefix = format!("{account_id}:");
            if let Ok(mut stmt) = conn.prepare(
                "SELECT key, value FROM ptilo_kv_blob WHERE namespace = 'venire_bookmark_states';",
            ) && let Ok(rows) =
                stmt.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))
            {
                for (k, v) in rows.flatten() {
                    if v == "1"
                        && let Some(art_id) = k.strip_prefix(&prefix)
                    {
                        bookmarked_ids.insert(art_id.to_string());
                    }
                }
            }

            let _ = runtime.dispatch(VenireEvent::LibraryGuard(
                LibraryGuardEvent::HydrateAccountLibrary {
                    account_id: account_id.clone(),
                    state: AccountLibraryState {
                        kept_keys,
                        bookmarked_ids,
                        muted_tags: muted_tags.clone(),
                        muted_pixiv_user_ids: muted_pixiv_user_ids.clone(),
                        muted_pixiv_work_ids: muted_pixiv_work_ids.clone(),
                        muted_external_keys: muted_external_keys.clone(),
                    },
                },
            ));
        }

        // 4. Download Queue (`ptilo_booru_downloads`)
        if let Ok(mut stmt) = conn.prepare(
            "SELECT canonicalKey, sourceId, mediaUrl, title, destFilePath, state, \
                    downloadedBytes, totalBytes, errorMessage \
             FROM ptilo_booru_downloads ORDER BY createdAt ASC LIMIT 200;",
        ) && let Ok(rows) = stmt.query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
                r.get::<_, String>(3)?,
                r.get::<_, String>(4)?,
                r.get::<_, String>(5)?,
                r.get::<_, i64>(6)?,
                r.get::<_, i64>(7)?,
                r.get::<_, Option<String>>(8)?,
            ))
        }) {
            for (key, source_id, media_url, title, dest_path, state, dl_bytes, tot_bytes, err_msg) in
                rows.flatten()
            {
                let src = if media_url.trim().is_empty() {
                    source_id
                } else {
                    media_url
                };
                let target = if dest_path.trim().is_empty() {
                    format!("/tmp/{key}")
                } else {
                    dest_path
                };
                if runtime
                    .dispatch(VenireEvent::Download(DownloadEvent::Enqueue {
                        task_id: key.clone(),
                        source: src,
                        title,
                        target_path: target,
                    }))
                    .is_err()
                {
                    continue;
                }
                match state.trim().to_ascii_uppercase().as_str() {
                    "PAUSED" => {
                        let _ = runtime.dispatch(VenireEvent::Download(DownloadEvent::Pause {
                            task_id: key,
                        }));
                    }
                    "RUNNING" => {
                        let _ = runtime.dispatch(VenireEvent::Download(
                            DownloadEvent::MarkRunning {
                                task_id: key.clone(),
                            },
                        ));
                        if tot_bytes > 0 {
                            let progress = (dl_bytes as f32 / tot_bytes as f32).clamp(0.0, 1.0);
                            let _ = runtime.dispatch(VenireEvent::Download(
                                DownloadEvent::UpdateProgress {
                                    task_id: key,
                                    progress,
                                    bytes_downloaded: dl_bytes.max(0) as u64,
                                    total_bytes: Some(tot_bytes.max(0) as u64),
                                },
                            ));
                        }
                    }
                    "COMPLETED" => {
                        let _ = runtime.dispatch(VenireEvent::Download(
                            DownloadEvent::MarkRunning {
                                task_id: key.clone(),
                            },
                        ));
                        let _ = runtime.dispatch(VenireEvent::Download(DownloadEvent::Complete {
                            task_id: key,
                            bytes_downloaded: (dl_bytes > 0).then_some(dl_bytes as u64),
                        }));
                    }
                    "FAILED" => {
                        let _ = runtime.dispatch(VenireEvent::Download(DownloadEvent::Fail {
                            task_id: key,
                            error: err_msg.unwrap_or_else(|| "failed".to_string()),
                        }));
                    }
                    "CANCELLED" => {
                        let _ = runtime.dispatch(VenireEvent::Download(DownloadEvent::Cancel {
                            task_id: key,
                        }));
                    }
                    _ => {}
                }
            }
        }

        // 5. Novel Reading Progress (`ptilo_reader_progress`)
        if let Ok(mut stmt) = conn.prepare(
            "SELECT workKey, chapterIndex, position, total, scrollRatio \
             FROM ptilo_reader_progress WHERE workType = 'novel' ORDER BY updatedAt ASC LIMIT 500;",
        ) && let Ok(rows) = stmt.query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, i64>(1)?,
                r.get::<_, i64>(2)?,
                r.get::<_, i64>(3)?,
                r.get::<_, f64>(4)?,
            ))
        }) {
            for (work_key, chapter_index, position, total, scroll_ratio) in rows.flatten() {
                let _ = runtime.dispatch(VenireEvent::NovelProgress(
                    NovelProgressEvent::UpdateProgress {
                        novel_id: work_key,
                        chapter_index: chapter_index.max(0) as u32,
                        char_offset: position.max(0) as u64,
                        total_chars: (total > 0).then_some(total as u64),
                        progress: (scroll_ratio as f32).clamp(0.0, 1.0),
                    },
                ));
            }
        }

        // 6. Artist Follows (`ptilo_kv_blob` namespace `venire_artist_follows`)
        if let Ok(mut stmt) = conn.prepare(
            "SELECT key FROM ptilo_kv_blob WHERE namespace = 'venire_artist_follows' AND value = '1';",
        ) && let Ok(rows) = stmt.query_map([], |r| r.get::<_, String>(0))
        {
            for full_key in rows.flatten() {
                if let Some((source_id, artist_id)) = full_key.split_once(':') {
                    let _ = runtime.dispatch(VenireEvent::ArtistWorkspace(
                        ArtistWorkspaceEvent::SetFollow {
                            source_id: source_id.to_string(),
                            artist_id: artist_id.to_string(),
                            following: true,
                        },
                    ));
                }
            }
        }

        Ok(())
    });
}

fn persist_host_operation(
    conn: &rusqlite::Connection,
    op: &HostOperation,
    now_ms: i64,
) -> Result<(), PtiloError> {
    match op {
        HostOperation::PersistKeepState {
            account_id,
            key,
            kept,
        } => {
            let aid = parse_account_id(account_id);
            let (source_id, native_id) = split_source_and_id(key);
            if *kept {
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_account_keeps \
                     (accountId, sourceId, nativeId, createdAt) VALUES (?1, ?2, ?3, ?4);",
                    params![aid, source_id, native_id, now_ms],
                )
                .map_err(sql_err)?;
            } else {
                conn.execute(
                    "DELETE FROM ptilo_account_keeps \
                     WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                    params![aid, source_id, native_id],
                )
                .map_err(sql_err)?;
            }
        }
        HostOperation::PersistBookmarkState {
            account_id,
            artwork_id,
            bookmarked,
        } => {
            let aid = parse_account_id(account_id);
            if let Ok(illust_id) = artwork_id.trim().parse::<i64>() {
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_bookmark_states \
                     (accountId, illustId, bookmarked, updatedAt) VALUES (?1, ?2, ?3, ?4);",
                    params![aid, illust_id, i64::from(*bookmarked), now_ms],
                )
                .map_err(sql_err)?;
            } else {
                let blob_key = format!("{account_id}:{}", artwork_id.trim());
                crate::desktop_storage_ext::upsert_blob(
                    conn,
                    "venire_bookmark_states",
                    &blob_key,
                    if *bookmarked { "1" } else { "0" },
                    now_ms,
                )?;
            }
        }
        HostOperation::PersistMuteRules {
            muted_tags,
            muted_pixiv_user_ids,
            muted_pixiv_work_ids,
            muted_external_keys,
            ..
        } => {
            conn.execute("DELETE FROM ptilo_muted_tags;", [])
                .map_err(sql_err)?;
            for tag in muted_tags {
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_muted_tags (tagName, createdAt) VALUES (?1, ?2);",
                    params![tag, now_ms],
                )
                .map_err(sql_err)?;
            }
            conn.execute("DELETE FROM ptilo_muted_users;", [])
                .map_err(sql_err)?;
            for uid_str in muted_pixiv_user_ids {
                if let Ok(uid) = uid_str.trim().parse::<i64>() {
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_muted_users (userId, userName, createdAt) VALUES (?1, '', ?2);",
                        params![uid, now_ms],
                    )
                    .map_err(sql_err)?;
                }
            }
            conn.execute("DELETE FROM ptilo_muted_works;", [])
                .map_err(sql_err)?;
            for wid_str in muted_pixiv_work_ids {
                if let Ok(wid) = wid_str.trim().parse::<i64>() {
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_muted_works (workId, workType, title, createdAt) VALUES (?1, 'illust', '', ?2);",
                        params![wid, now_ms],
                    )
                    .map_err(sql_err)?;
                }
            }
            for ext_key in muted_external_keys {
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_muted_works (workId, workType, title, createdAt) VALUES (0, ?1, '', ?2);",
                    params![ext_key, now_ms],
                )
                .map_err(sql_err)?;
            }
        }
        HostOperation::TriggerSync { account_id } => {
            crate::desktop_storage_ext::upsert_blob(
                conn,
                "venire_sync_meta",
                account_id,
                &now_ms.to_string(),
                now_ms,
            )?;
        }
        HostOperation::ScheduleDownload {
            task_id,
            source,
            target_path,
        } => {
            let (source_id, native_id) = split_source_and_id(task_id);
            conn.execute(
                "INSERT INTO ptilo_booru_downloads \
                 (canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, \
                  destFilePath, state, downloadedBytes, totalBytes, errorMessage, createdAt, updatedAt) \
                 VALUES (?1, ?2, ?3, ?2, ?1, ?4, ?5, 'QUEUED', 0, 0, NULL, ?6, ?6) \
                 ON CONFLICT(canonicalKey) DO UPDATE SET \
                     mediaUrl = excluded.mediaUrl, \
                     destFilePath = CASE WHEN ptilo_booru_downloads.state = 'COMPLETED' \
                         THEN ptilo_booru_downloads.destFilePath ELSE excluded.destFilePath END, \
                     state = CASE WHEN ptilo_booru_downloads.state = 'COMPLETED' \
                         THEN 'COMPLETED' ELSE 'QUEUED' END, \
                     errorMessage = CASE WHEN ptilo_booru_downloads.state = 'COMPLETED' \
                         THEN ptilo_booru_downloads.errorMessage ELSE NULL END, \
                     updatedAt = excluded.updatedAt;",
                params![task_id, source_id, native_id, source, target_path, now_ms],
            )
            .map_err(sql_err)?;
        }
        HostOperation::PauseDownload { task_id } => {
            conn.execute(
                "UPDATE ptilo_booru_downloads SET state = 'PAUSED', updatedAt = ?1 \
                 WHERE canonicalKey = ?2;",
                params![now_ms, task_id],
            )
            .map_err(sql_err)?;
        }
        HostOperation::CancelDownload { task_id } => {
            conn.execute(
                "UPDATE ptilo_booru_downloads SET state = 'CANCELLED', updatedAt = ?1 \
                 WHERE canonicalKey = ?2;",
                params![now_ms, task_id],
            )
            .map_err(sql_err)?;
            let _ = crate::booru_download_and_diag::record_history_from_task_key(
                conn, task_id, now_ms, None, false,
            );
        }
        HostOperation::CompleteDownload {
            task_id,
            bytes_downloaded,
        } => {
            let dl = bytes_downloaded.unwrap_or(0) as i64;
            conn.execute(
                "UPDATE ptilo_booru_downloads \
                 SET state = 'COMPLETED', downloadedBytes = CASE WHEN ?1 > 0 THEN ?1 ELSE downloadedBytes END, \
                     errorMessage = NULL, updatedAt = ?2 \
                 WHERE canonicalKey = ?3;",
                params![dl, now_ms, task_id],
            )
            .map_err(sql_err)?;
            let _ = crate::booru_download_and_diag::record_history_from_task_key(
                conn, task_id, now_ms, None, true,
            );
        }
        HostOperation::FailDownload { task_id, error } => {
            conn.execute(
                "UPDATE ptilo_booru_downloads SET state = 'FAILED', errorMessage = ?1, updatedAt = ?2 \
                 WHERE canonicalKey = ?3;",
                params![error, now_ms, task_id],
            )
            .map_err(sql_err)?;
            let _ = crate::booru_download_and_diag::record_history_from_task_key(
                conn, task_id, now_ms, None, false,
            );
        }
        HostOperation::ClearFinishedDownloads => {
            let _ = crate::booru_download_and_diag::archive_tasks_to_history(
                conn,
                &["COMPLETED", "CANCELLED"],
                None,
                None,
                now_ms,
                true,
            );
            conn.execute(
                "DELETE FROM ptilo_booru_downloads WHERE state IN ('COMPLETED', 'CANCELLED');",
                [],
            )
            .map_err(sql_err)?;
        }
        HostOperation::PersistNovelProgress {
            novel_id,
            chapter_index,
            char_offset,
            progress_bps,
            finished,
        } => {
            let active_aid: i64 = conn
                .query_row(
                    "SELECT userId FROM ptilo_accounts WHERE isActive = 1 LIMIT 1;",
                    [],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?
                .unwrap_or(0);
            let ratio = if *finished {
                1.0
            } else {
                f64::from(*progress_bps) / 10_000.0
            };
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_reader_progress \
                 (accountId, workKey, workType, position, total, chapterIndex, scrollRatio, updatedAt) \
                 VALUES (?1, ?2, 'novel', ?3, 0, ?4, ?5, ?6);",
                params![
                    active_aid,
                    novel_id,
                    *char_offset as i64,
                    i64::from(*chapter_index),
                    ratio,
                    now_ms
                ],
            )
            .map_err(sql_err)?;
        }
        HostOperation::PersistArtistFollow {
            source_id,
            artist_id,
            following,
        } => {
            let key = format!(
                "{}:{}",
                source_id.trim().to_ascii_lowercase(),
                artist_id.trim()
            );
            if *following {
                crate::desktop_storage_ext::upsert_blob(
                    conn,
                    "venire_artist_follows",
                    &key,
                    "1",
                    now_ms,
                )?;
            } else {
                conn.execute(
                    "DELETE FROM ptilo_kv_blob WHERE namespace = 'venire_artist_follows' AND key = ?1;",
                    params![key],
                )
                .map_err(sql_err)?;
            }
        }
    }
    Ok(())
}

fn parse_account_id(account_id: &str) -> i64 {
    let trimmed = account_id.trim();
    let numeric_part = trimmed
        .split_once(':')
        .map(|(_, rhs)| rhs)
        .unwrap_or(trimmed);
    numeric_part.parse::<i64>().unwrap_or(0)
}

fn split_source_and_id(key: &str) -> (&str, &str) {
    let trimmed = key.trim();
    if let Some((src, id)) = trimmed.split_once(':')
        && !src.trim().is_empty()
        && !id.trim().is_empty()
    {
        return (src.trim(), id.trim());
    }
    ("pixiv", trimmed)
}

fn unix_now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

pub fn handle_state_rpc(method: &str, params: &Value) -> Option<Value> {
    match method {
        "state.view" => {
            let snapshot = state_runtime().view();
            Some(json!({
                "ok": true,
                "data": snapshot,
            }))
        }
        "state.dispatch" => Some(dispatch_event_value(params)),
        "state.is_artwork_muted" => Some(check_artwork_muted(params)),
        "state.hydrate" => {
            let _guard = super::runtime().enter();
            if let Ok(svc) = super::service() {
                hydrate_runtime_from_service(svc, state_runtime());
            }
            let snapshot = state_runtime().view();
            Some(json!({
                "ok": true,
                "data": snapshot,
            }))
        }
        _ => None,
    }
}

pub fn state_view_json_string() -> String {
    serde_json::to_string(&state_runtime().view()).unwrap_or_else(|_| "{}".to_string())
}

pub fn state_dispatch_json_string(event_json: &str) -> Result<String, String> {
    let event: VenireEvent =
        serde_json::from_str(event_json).map_err(|e| format!("invalid VenireEvent JSON: {e}"))?;
    let _guard = super::runtime().enter();
    state_runtime().dispatch(event).map_err(|e| e.to_string())?;
    serde_json::to_string(&state_runtime().view()).map_err(|e| e.to_string())
}

fn dispatch_event_value(params: &Value) -> Value {
    let event_value = params.get("event").unwrap_or(params);
    let event: VenireEvent = match serde_json::from_value(event_value.clone()) {
        Ok(ev) => ev,
        Err(err) => {
            return json!({
                "ok": false,
                "error": {
                    "code": "INVALID_STATE_EVENT",
                    "message": err.to_string(),
                    "retryable": false,
                }
            });
        }
    };

    let _guard = super::runtime().enter();
    match state_runtime().dispatch(event) {
        Ok(revision) => json!({
            "ok": true,
            "data": {
                "revision": revision,
                "snapshot": state_runtime().view(),
            }
        }),
        Err(err) => json!({
            "ok": false,
            "error": {
                "code": "STATE_TRANSITION_ERROR",
                "message": err.to_string(),
                "retryable": false,
            }
        }),
    }
}

fn check_artwork_muted(params: &Value) -> Value {
    let source_raw = params
        .get("source")
        .and_then(Value::as_str)
        .unwrap_or("pixiv")
        .trim();
    let source = if source_raw.eq_ignore_ascii_case("pixiv") || source_raw.is_empty() {
        ContentSource::Pixiv
    } else {
        ContentSource::External(source_raw.to_string())
    };
    let work_id = params
        .get("workId")
        .or_else(|| params.get("work_id"))
        .and_then(Value::as_str)
        .unwrap_or("");
    let user_id = params
        .get("userId")
        .or_else(|| params.get("user_id"))
        .and_then(Value::as_str);
    let tag_strings: Vec<String> = params
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    let tag_refs: Vec<&str> = tag_strings.iter().map(String::as_str).collect();

    let snapshot = state_runtime().view();
    let guard = &snapshot.data.library_guard;
    let muted = {
        let lower_tags: Vec<String> = tag_refs
            .iter()
            .map(|t| t.trim().to_ascii_lowercase())
            .collect();
        let tag_hit = lower_tags
            .iter()
            .any(|t| guard.muted_tags.binary_search(t).is_ok());
        if tag_hit {
            true
        } else {
            match &source {
                ContentSource::Pixiv => {
                    let wid = work_id.trim();
                    let work_hit = !wid.is_empty()
                        && guard
                            .muted_pixiv_work_ids
                            .binary_search(&wid.to_string())
                            .is_ok();
                    let user_hit = user_id
                        .map(str::trim)
                        .filter(|u| !u.is_empty())
                        .is_some_and(|uid| {
                            guard
                                .muted_pixiv_user_ids
                                .binary_search(&uid.to_string())
                                .is_ok()
                        });
                    work_hit || user_hit
                }
                ContentSource::External(name) => {
                    let key = ContentSource::canonical_external_key(name, work_id);
                    guard.muted_external_keys.binary_search(&key).is_ok()
                }
            }
        }
    };
    let _ = ArtworkMuteQuery {
        source: &source,
        work_id,
        user_id,
        tags: &tag_refs,
    };

    json!({
        "ok": true,
        "data": {
            "revision": snapshot.revision,
            "muted": muted,
        }
    })
}

#[cfg(test)]
#[path = "state_rpc_tests.rs"]
mod tests;
