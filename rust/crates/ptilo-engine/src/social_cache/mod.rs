//! Unified local cache foundation (`social_cache.db` + private media pool) for
//! Telegram and X (Twitter).
//!
//! Design invariants:
//! - Physically isolated from `ptilo_rust.db` (never touches Room v14 schema or cloud sync).
//! - Scoped by `(site, account_id)` so multi-account state never leaks across sessions.
//! - Supports atomic media writes, sparse 512 KiB video chunk caching, LRU quota eviction,
//!   and complete per-site / per-account wipe on logout.

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Mutex, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde_json::{Value, json};

pub mod media;
pub mod rpc;
pub mod telegram;
pub mod x;

#[cfg(test)]
mod tests;

pub const DEFAULT_ACCOUNT_ID: &str = "default";
pub const SITE_TELEGRAM: &str = "telegram";
pub const SITE_X: &str = "x";

/// Default disk quota for cached images and avatars (512 MiB).
pub const DEFAULT_MAX_IMAGE_BYTES: u64 = 512 * 1024 * 1024;
/// Default disk quota for cached videos and sparse video chunks (1 GiB).
pub const DEFAULT_MAX_VIDEO_BYTES: u64 = 1024 * 1024 * 1024;

const SCHEMA_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS tg_chats (
    account_id TEXT NOT NULL,
    chat_id INTEGER NOT NULL,
    title TEXT NOT NULL DEFAULT '',
    username TEXT NOT NULL DEFAULT '',
    chat_type TEXT NOT NULL DEFAULT '',
    access_hash INTEGER,
    last_sync_message_id INTEGER NOT NULL DEFAULT 0,
    unread_count INTEGER NOT NULL DEFAULT 0,
    payload_json TEXT NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    PRIMARY KEY (account_id, chat_id)
);
CREATE INDEX IF NOT EXISTS idx_tg_chats_updated
    ON tg_chats(account_id, updated_at_ms DESC);

CREATE TABLE IF NOT EXISTS tg_users (
    account_id TEXT NOT NULL,
    user_id INTEGER NOT NULL,
    username TEXT NOT NULL DEFAULT '',
    display_name TEXT NOT NULL DEFAULT '',
    access_hash INTEGER,
    payload_json TEXT NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    PRIMARY KEY (account_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_tg_users_username
    ON tg_users(account_id, username);

CREATE TABLE IF NOT EXISTS tg_messages (
    account_id TEXT NOT NULL,
    chat_id INTEGER NOT NULL,
    message_id INTEGER NOT NULL,
    sender_id INTEGER,
    sender_name TEXT NOT NULL DEFAULT '',
    text TEXT NOT NULL DEFAULT '',
    media_type TEXT NOT NULL DEFAULT '',
    sent_at_ms INTEGER NOT NULL DEFAULT 0,
    payload_json TEXT NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    PRIMARY KEY (account_id, chat_id, message_id)
);
CREATE INDEX IF NOT EXISTS idx_tg_messages_chat_id
    ON tg_messages(account_id, chat_id, message_id DESC);

CREATE VIRTUAL TABLE IF NOT EXISTS tg_messages_fts USING fts5(
    text,
    sender_name,
    content='tg_messages',
    content_rowid='rowid'
);

CREATE TRIGGER IF NOT EXISTS tg_messages_ai AFTER INSERT ON tg_messages BEGIN
    INSERT INTO tg_messages_fts(rowid, text, sender_name)
    VALUES (new.rowid, new.text, new.sender_name);
END;

CREATE TRIGGER IF NOT EXISTS tg_messages_ad AFTER DELETE ON tg_messages BEGIN
    INSERT INTO tg_messages_fts(tg_messages_fts, rowid, text, sender_name)
    VALUES ('delete', old.rowid, old.text, old.sender_name);
END;

CREATE TRIGGER IF NOT EXISTS tg_messages_au AFTER UPDATE ON tg_messages BEGIN
    INSERT INTO tg_messages_fts(tg_messages_fts, rowid, text, sender_name)
    VALUES ('delete', old.rowid, old.text, old.sender_name);
    INSERT INTO tg_messages_fts(rowid, text, sender_name)
    VALUES (new.rowid, new.text, new.sender_name);
END;

CREATE TABLE IF NOT EXISTS x_posts (
    account_id TEXT NOT NULL,
    post_id TEXT NOT NULL,
    author_id TEXT NOT NULL DEFAULT '',
    author_handle TEXT NOT NULL DEFAULT '',
    author_name TEXT NOT NULL DEFAULT '',
    text TEXT NOT NULL DEFAULT '',
    created_at_ms INTEGER NOT NULL DEFAULT 0,
    payload_json TEXT NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    PRIMARY KEY (account_id, post_id)
);
CREATE INDEX IF NOT EXISTS idx_x_posts_author
    ON x_posts(account_id, author_id, created_at_ms DESC);

CREATE VIRTUAL TABLE IF NOT EXISTS x_posts_fts USING fts5(
    text,
    author_handle,
    author_name,
    content='x_posts',
    content_rowid='rowid'
);

CREATE TRIGGER IF NOT EXISTS x_posts_ai AFTER INSERT ON x_posts BEGIN
    INSERT INTO x_posts_fts(rowid, text, author_handle, author_name)
    VALUES (new.rowid, new.text, new.author_handle, new.author_name);
END;

CREATE TRIGGER IF NOT EXISTS x_posts_ad AFTER DELETE ON x_posts BEGIN
    INSERT INTO x_posts_fts(x_posts_fts, rowid, text, author_handle, author_name)
    VALUES ('delete', old.rowid, old.text, old.author_handle, old.author_name);
END;

CREATE TRIGGER IF NOT EXISTS x_posts_au AFTER UPDATE ON x_posts BEGIN
    INSERT INTO x_posts_fts(x_posts_fts, rowid, text, author_handle, author_name)
    VALUES ('delete', old.rowid, old.text, old.author_handle, old.author_name);
    INSERT INTO x_posts_fts(rowid, text, author_handle, author_name)
    VALUES (new.rowid, new.text, new.author_handle, new.author_name);
END;

CREATE TABLE IF NOT EXISTS x_users (
    account_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    handle TEXT NOT NULL DEFAULT '',
    display_name TEXT NOT NULL DEFAULT '',
    payload_json TEXT NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    PRIMARY KEY (account_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_x_users_handle
    ON x_users(account_id, handle COLLATE NOCASE);

CREATE TABLE IF NOT EXISTS x_timeline_entries (
    account_id TEXT NOT NULL,
    feed_key TEXT NOT NULL,
    batch_id INTEGER NOT NULL,
    sort_index INTEGER NOT NULL,
    post_id TEXT NOT NULL,
    next_cursor TEXT,
    fetched_at_ms INTEGER NOT NULL,
    PRIMARY KEY (account_id, feed_key, batch_id, sort_index)
);
CREATE INDEX IF NOT EXISTS idx_x_timeline_lookup
    ON x_timeline_entries(account_id, feed_key, batch_id DESC, sort_index ASC);

CREATE TABLE IF NOT EXISTS x_dm_messages (
    account_id TEXT NOT NULL,
    room_id TEXT NOT NULL,
    message_id TEXT NOT NULL,
    sender_id TEXT NOT NULL DEFAULT '',
    text TEXT NOT NULL DEFAULT '',
    sent_at_ms INTEGER NOT NULL DEFAULT 0,
    payload_json TEXT NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    PRIMARY KEY (account_id, room_id, message_id)
);
CREATE INDEX IF NOT EXISTS idx_x_dm_room
    ON x_dm_messages(account_id, room_id, sent_at_ms DESC);

CREATE TABLE IF NOT EXISTS social_media_entries (
    cache_key TEXT NOT NULL PRIMARY KEY,
    site TEXT NOT NULL,
    account_id TEXT NOT NULL,
    media_kind TEXT NOT NULL,
    rel_path TEXT NOT NULL,
    mime_type TEXT NOT NULL DEFAULT 'application/octet-stream',
    size_bytes INTEGER NOT NULL,
    last_access_ms INTEGER NOT NULL,
    created_at_ms INTEGER NOT NULL,
    meta_json TEXT NOT NULL DEFAULT '{}'
);
CREATE INDEX IF NOT EXISTS idx_social_media_lru
    ON social_media_entries(media_kind, last_access_ms ASC);
CREATE INDEX IF NOT EXISTS idx_social_media_scope
    ON social_media_entries(site, account_id);
"#;

pub struct SocialCacheStore {
    db_path: Option<PathBuf>,
    media_root: Option<PathBuf>,
    /// Lazily opened SQLite connection so unopened/offline sessions never touch disk.
    conn: OnceLock<Mutex<Connection>>,
    /// In-memory byte pool used only when opened via `open_in_memory`.
    mem_media: Mutex<HashMap<String, Vec<u8>>>,
    write_seq: AtomicU64,
}

impl SocialCacheStore {
    /// Derives the isolated `(social_cache.db, media_dir)` paths from `ptilo_rust.db`.
    ///
    /// For standard Freya layout (`.../projects/ptilo/database/ptilo_rust.db`), places
    /// cache files under `.../projects/ptilo/cache/social_cache/`. Otherwise places them
    /// in a sibling `social_cache/` folder next to `db_path`.
    pub fn derive_paths(ptilo_db_path: &Path) -> (PathBuf, PathBuf) {
        let parent = ptilo_db_path.parent().unwrap_or_else(|| Path::new("."));
        let base_dir = if parent.file_name().and_then(|s| s.to_str()) == Some("database")
            && let Some(proj_dir) = parent.parent()
            && proj_dir.file_name().and_then(|s| s.to_str()) == Some(freya_core::PROJECT_PTILO)
        {
            proj_dir.join("cache").join("social_cache")
        } else {
            parent.join("social_cache")
        };
        (base_dir.join("social_cache.db"), base_dir.join("media"))
    }

    pub fn open_for_ptilo_db(ptilo_db_path: &Path) -> Result<Self, PtiloError> {
        if ptilo_db_path == Path::new(":memory:") {
            return Self::open_in_memory();
        }
        let (db_path, media_root) = Self::derive_paths(ptilo_db_path);
        Ok(Self::lazy_at(db_path, media_root))
    }

    /// Creates a lazily initialized disk-backed store without creating directories until first use.
    pub fn lazy_at(db_path: PathBuf, media_root: PathBuf) -> Self {
        Self {
            db_path: Some(db_path),
            media_root: Some(media_root),
            conn: OnceLock::new(),
            mem_media: Mutex::new(HashMap::new()),
            write_seq: AtomicU64::new(1),
        }
    }

    pub fn open(db_path: &Path, media_root: &Path) -> Result<Self, PtiloError> {
        let store = Self::lazy_at(db_path.to_path_buf(), media_root.to_path_buf());
        drop(store.lock_conn()?);
        Ok(store)
    }

    pub fn open_in_memory() -> Result<Self, PtiloError> {
        let conn = Connection::open_in_memory().map_err(sql_err)?;
        conn.execute_batch(SCHEMA_SQL).map_err(sql_err)?;
        let cell = OnceLock::new();
        let _ = cell.set(Mutex::new(conn));
        Ok(Self {
            db_path: None,
            media_root: None,
            conn: cell,
            mem_media: Mutex::new(HashMap::new()),
            write_seq: AtomicU64::new(1),
        })
    }

    pub fn db_path(&self) -> Option<&Path> {
        self.db_path.as_deref()
    }

    pub fn media_root(&self) -> Option<&Path> {
        self.media_root.as_deref()
    }

    pub(crate) fn has_backing_data(&self) -> bool {
        self.conn.get().is_some()
            || self.db_path.as_ref().is_some_and(|p| p.exists())
            || self.media_root.as_ref().is_some_and(|p| p.exists())
    }

    pub(crate) fn lock_conn(&self) -> Result<std::sync::MutexGuard<'_, Connection>, PtiloError> {
        if let Some(mutex) = self.conn.get() {
            return mutex.lock().map_err(|_| PtiloError::Internal {
                message: "social_cache sqlite lock poisoned".into(),
            });
        }
        let conn = if let Some(db_path) = &self.db_path {
            if let Some(parent) = db_path.parent() {
                std::fs::create_dir_all(parent).map_err(io_err)?;
            }
            if let Some(media_root) = &self.media_root {
                std::fs::create_dir_all(media_root).map_err(io_err)?;
            }
            let c = Connection::open(db_path).map_err(sql_err)?;
            let _ = freya_core::apply_sqlite_journal_pragmas(&c);
            c
        } else {
            Connection::open_in_memory().map_err(sql_err)?
        };
        conn.execute_batch(SCHEMA_SQL).map_err(sql_err)?;
        let mutex = self.conn.get_or_init(|| Mutex::new(conn));
        mutex.lock().map_err(|_| PtiloError::Internal {
            message: "social_cache sqlite lock poisoned".into(),
        })
    }

    pub(crate) fn next_write_seq(&self) -> u64 {
        self.write_seq.fetch_add(1, Ordering::Relaxed)
    }

    /// Returns aggregate counts and disk usage across Telegram, X, and the media pool.
    pub fn stats(&self) -> Result<Value, PtiloError> {
        let conn = self.lock_conn()?;
        let count_of = |sql: &str| -> i64 {
            conn.query_row(sql, [], |r| r.get::<_, i64>(0)).unwrap_or(0)
        };
        let tg_chats = count_of("SELECT COUNT(*) FROM tg_chats;");
        let tg_users = count_of("SELECT COUNT(*) FROM tg_users;");
        let tg_messages = count_of("SELECT COUNT(*) FROM tg_messages;");
        let x_posts = count_of("SELECT COUNT(*) FROM x_posts;");
        let x_users = count_of("SELECT COUNT(*) FROM x_users;");
        let x_timeline_entries = count_of("SELECT COUNT(*) FROM x_timeline_entries;");
        let x_dm_messages = count_of("SELECT COUNT(*) FROM x_dm_messages;");

        let mut media_by_kind = serde_json::Map::new();
        let mut total_media_bytes: i64 = 0;
        let mut total_media_files: i64 = 0;
        {
            let mut stmt = conn
                .prepare(
                    "SELECT media_kind, COUNT(*), COALESCE(SUM(size_bytes), 0) \
                     FROM social_media_entries GROUP BY media_kind;",
                )
                .map_err(sql_err)?;
            let rows = stmt
                .query_map([], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, i64>(1)?,
                        r.get::<_, i64>(2)?,
                    ))
                })
                .map_err(sql_err)?;
            for row in rows {
                let (kind, count, bytes) = row.map_err(sql_err)?;
                total_media_files += count;
                total_media_bytes += bytes;
                media_by_kind.insert(kind, json!({ "files": count, "bytes": bytes }));
            }
        }

        let db_size_bytes = self
            .db_path
            .as_ref()
            .and_then(|p| std::fs::metadata(p).ok())
            .map(|m| m.len())
            .unwrap_or(0);

        Ok(json!({
            "inMemory": self.db_path.is_none(),
            "dbPath": self.db_path.as_ref().map(|p| p.to_string_lossy().to_string()),
            "mediaRoot": self.media_root.as_ref().map(|p| p.to_string_lossy().to_string()),
            "dbSizeBytes": db_size_bytes,
            "telegram": {
                "chats": tg_chats,
                "users": tg_users,
                "messages": tg_messages,
            },
            "x": {
                "posts": x_posts,
                "users": x_users,
                "timelineEntries": x_timeline_entries,
                "dmMessages": x_dm_messages,
            },
            "media": {
                "totalFiles": total_media_files,
                "totalBytes": total_media_bytes,
                "byKind": media_by_kind,
                "defaultMaxImageBytes": DEFAULT_MAX_IMAGE_BYTES,
                "defaultMaxVideoBytes": DEFAULT_MAX_VIDEO_BYTES,
            },
        }))
    }

    /// Completely wipes all cached metadata and media for a site (`"telegram"` or `"x"`),
    /// optionally scoped to a single `account_id`.
    pub fn wipe_site(&self, site: &str, account_id: Option<&str>) -> Result<Value, PtiloError> {
        if !matches!(site, SITE_TELEGRAM | SITE_X) {
            return Err(PtiloError::InvalidArgument {
                message: format!("unsupported social_cache site: {site}"),
            });
        }
        if !self.has_backing_data() {
            return Ok(json!({
                "site": site,
                "accountId": account_id,
                "removedRows": 0,
                "removedMediaFiles": 0,
                "removedMediaBytes": 0,
            }));
        }
        let removed_media = self.wipe_media_scope(Some(site), account_id)?;
        let conn = self.lock_conn()?;
        let mut removed_rows: usize = 0;
        match site {
            SITE_TELEGRAM => {
                if let Some(acct) = account_id {
                    removed_rows += conn
                        .execute("DELETE FROM tg_messages WHERE account_id = ?1;", params![acct])
                        .map_err(sql_err)?;
                    removed_rows += conn
                        .execute("DELETE FROM tg_chats WHERE account_id = ?1;", params![acct])
                        .map_err(sql_err)?;
                    removed_rows += conn
                        .execute("DELETE FROM tg_users WHERE account_id = ?1;", params![acct])
                        .map_err(sql_err)?;
                } else {
                    removed_rows += conn.execute("DELETE FROM tg_messages;", []).map_err(sql_err)?;
                    removed_rows += conn.execute("DELETE FROM tg_chats;", []).map_err(sql_err)?;
                    removed_rows += conn.execute("DELETE FROM tg_users;", []).map_err(sql_err)?;
                }
            }
            SITE_X => {
                if let Some(acct) = account_id {
                    removed_rows += conn
                        .execute(
                            "DELETE FROM x_timeline_entries WHERE account_id = ?1;",
                            params![acct],
                        )
                        .map_err(sql_err)?;
                    removed_rows += conn
                        .execute("DELETE FROM x_posts WHERE account_id = ?1;", params![acct])
                        .map_err(sql_err)?;
                    removed_rows += conn
                        .execute("DELETE FROM x_users WHERE account_id = ?1;", params![acct])
                        .map_err(sql_err)?;
                    removed_rows += conn
                        .execute(
                            "DELETE FROM x_dm_messages WHERE account_id = ?1;",
                            params![acct],
                        )
                        .map_err(sql_err)?;
                } else {
                    removed_rows += conn
                        .execute("DELETE FROM x_timeline_entries;", [])
                        .map_err(sql_err)?;
                    removed_rows += conn.execute("DELETE FROM x_posts;", []).map_err(sql_err)?;
                    removed_rows += conn.execute("DELETE FROM x_users;", []).map_err(sql_err)?;
                    removed_rows += conn
                        .execute("DELETE FROM x_dm_messages;", [])
                        .map_err(sql_err)?;
                }
            }
            other => {
                return Err(PtiloError::InvalidArgument {
                    message: format!("unsupported social_cache site: {other}"),
                });
            }
        }
        Ok(json!({
            "site": site,
            "accountId": account_id,
            "removedRows": removed_rows,
            "removedMediaFiles": removed_media.files,
            "removedMediaBytes": removed_media.bytes,
        }))
    }

    /// Clears all sites and all cached media files.
    pub fn clear_all(&self) -> Result<Value, PtiloError> {
        let tg = self.wipe_site(SITE_TELEGRAM, None)?;
        let x = self.wipe_site(SITE_X, None)?;
        let orphan_media = self.wipe_media_scope(None, None)?;
        Ok(json!({
            "telegram": tg,
            "x": x,
            "extraMediaFiles": orphan_media.files,
            "extraMediaBytes": orphan_media.bytes,
        }))
    }
}

pub(crate) fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub(crate) fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

pub(crate) fn io_err(err: std::io::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

pub(crate) fn sanitize_account_id(account_id: Option<&str>) -> &str {
    account_id
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(DEFAULT_ACCOUNT_ID)
}

/// Builds a safe FTS5 MATCH query from arbitrary user text by quoting each token.
pub(crate) fn build_fts_query(raw: &str) -> Option<String> {
    let tokens: Vec<String> = raw
        .split_whitespace()
        .map(str::trim)
        .filter(|t| !t.is_empty())
        .map(|t| {
            let escaped = t.replace('"', "\"\"");
            format!("\"{escaped}\"*")
        })
        .collect();
    if tokens.is_empty() {
        None
    } else {
        Some(tokens.join(" AND "))
    }
}
