pub mod keep_repo;
pub mod local_pool_repo;
pub mod reaction_rating_repo;
pub mod reaction_repo;
pub mod recommendation_history_repo;
pub mod takeover;

use std::fs;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OpenFlags};
use serde::{Deserialize, Serialize};

pub use keep_repo::{KeepEntry, SqliteKeepRepository};
pub use local_pool_repo::{
    LocalCollectedArtworkRow, LocalCollectionPoolRow, SqliteLocalPoolRepository,
};
pub use reaction_rating_repo::{
    REACTION_RATINGS_TABLE_SQL, ReactionRatingRow, clamp_rating_to_tenths, rating_tenths_to_f64,
};
pub use reaction_repo::{
    KeepFlagRow, REACTIONS_TABLES_SQL, ReactionEmojiRow, ReactionRow, ReactionSubject,
    SavedViewRow, SqliteReactionRepository, builtin_reaction_emojis,
    ensure_reactions_schema_and_seed,
};
pub use takeover::{ROOM_V14_BASELINE_SQL, TakeoverReport, execute_in_place_takeover};

/// Write-authority state enforcing ADR-0018's Single-Writer rule.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum WriteAuthority {
    RoomKotlin,
    RustStorage,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SqliteSchemaSnapshot {
    pub user_version: i64,
    pub tables: Vec<String>,
    pub indexes: Vec<String>,
    pub integrity_ok: bool,
    pub foreign_key_violations: usize,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BackupManifest {
    pub main_db_backup: PathBuf,
    pub wal_backup: Option<PathBuf>,
    pub shm_backup: Option<PathBuf>,
}

pub struct SingleWriterGuard {
    authority: WriteAuthority,
    active_writer: AtomicBool,
}

impl SingleWriterGuard {
    pub const fn new(authority: WriteAuthority) -> Self {
        Self {
            authority,
            active_writer: AtomicBool::new(false),
        }
    }

    pub fn authority(&self) -> WriteAuthority {
        self.authority
    }

    pub fn acquire_rust_write_lease(&self) -> Result<(), PtiloError> {
        if self.authority != WriteAuthority::RustStorage {
            return Err(PtiloError::WriteAuthorityConflict {
                message: "write authority is currently owned by RoomKotlin; only read-only shadow access is permitted".into(),
            });
        }
        if self.active_writer.swap(true, Ordering::SeqCst) {
            return Err(PtiloError::WriteAuthorityConflict {
                message: "another Rust writer lease is already active for this database".into(),
            });
        }
        Ok(())
    }

    pub fn release_rust_write_lease(&self) {
        self.active_writer.store(false, Ordering::SeqCst);
    }
}

pub fn backup_database_files(
    db_path: &Path,
    backup_dir: &Path,
) -> Result<BackupManifest, PtiloError> {
    if !db_path.exists() {
        return Err(PtiloError::NotFound {
            message: format!("SQLite database not found: {}", db_path.display()),
        });
    }
    fs::create_dir_all(backup_dir).map_err(io_err)?;

    let file_name = db_path
        .file_name()
        .and_then(|n| n.to_str())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "invalid database file path".into(),
        })?;

    let main_backup = backup_dir.join(format!("{file_name}.bak"));
    fs::copy(db_path, &main_backup).map_err(io_err)?;

    let wal_src = sidecar_path(db_path, "-wal");
    let wal_backup = if wal_src.exists() {
        let dst = backup_dir.join(format!("{file_name}-wal.bak"));
        fs::copy(&wal_src, &dst).map_err(io_err)?;
        Some(dst)
    } else {
        None
    };

    let shm_src = sidecar_path(db_path, "-shm");
    let shm_backup = if shm_src.exists() {
        let dst = backup_dir.join(format!("{file_name}-shm.bak"));
        fs::copy(&shm_src, &dst).map_err(io_err)?;
        Some(dst)
    } else {
        None
    };

    Ok(BackupManifest {
        main_db_backup: main_backup,
        wal_backup,
        shm_backup,
    })
}

pub fn inspect_existing_database(db_path: &Path) -> Result<SqliteSchemaSnapshot, PtiloError> {
    let conn = Connection::open_with_flags(
        db_path,
        OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
    )
    .map_err(sql_err)?;
    inspect_connection(&conn)
}

pub fn inspect_connection(conn: &Connection) -> Result<SqliteSchemaSnapshot, PtiloError> {
    let user_version: i64 = conn
        .query_row("PRAGMA user_version;", [], |row| row.get(0))
        .map_err(sql_err)?;

    let mut tables = Vec::new();
    {
        let mut stmt = conn
            .prepare(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map([], |row| row.get::<_, String>(0))
            .map_err(sql_err)?;
        for row in rows {
            tables.push(row.map_err(sql_err)?);
        }
    }

    let mut indexes = Vec::new();
    {
        let mut stmt = conn
            .prepare(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name NOT LIKE 'sqlite_%' ORDER BY name;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map([], |row| row.get::<_, String>(0))
            .map_err(sql_err)?;
        for row in rows {
            indexes.push(row.map_err(sql_err)?);
        }
    }

    let integrity_result: String = conn
        .query_row("PRAGMA integrity_check;", [], |row| row.get(0))
        .map_err(sql_err)?;

    let mut fk_violations = 0usize;
    {
        let mut stmt = conn.prepare("PRAGMA foreign_key_check;").map_err(sql_err)?;
        let mut rows = stmt.query([]).map_err(sql_err)?;
        while rows.next().map_err(sql_err)?.is_some() {
            fk_violations += 1;
        }
    }

    Ok(SqliteSchemaSnapshot {
        user_version,
        tables,
        indexes,
        integrity_ok: integrity_result.eq_ignore_ascii_case("ok"),
        foreign_key_violations: fk_violations,
    })
}

fn sidecar_path(db_path: &Path, suffix: &str) -> PathBuf {
    let mut os = db_path.as_os_str().to_os_string();
    os.push(suffix);
    PathBuf::from(os)
}

fn io_err(err: std::io::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn single_writer_blocks_rust_write_when_room_owns_authority() {
        let guard = SingleWriterGuard::new(WriteAuthority::RoomKotlin);
        let err = guard
            .acquire_rust_write_lease()
            .expect_err("must block Rust write when Room owns authority");
        assert!(matches!(err, PtiloError::WriteAuthorityConflict { .. }));
    }

    #[test]
    fn executes_full_room_v14_in_place_takeover_with_zero_data_loss() {
        let dir = std::env::temp_dir().join(format!("ptilo_m3_takeover_{}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).expect("create temp dir");
        let db_path = dir.join("ptilo_room_v14.db");
        let backup_dir = dir.join("backups");

        // 1. Seed authentic Room v14 schema + pre-existing Room user data.
        {
            let conn = Connection::open(&db_path).expect("open room db");
            conn.execute_batch(ROOM_V14_BASELINE_SQL)
                .expect("apply room v14 baseline");
            conn.execute(
                "INSERT INTO ptilo_keeps (artworkId, createdAt) VALUES (120002, 1764700000000);",
                [],
            )
            .expect("seed keep row");
        }

        // 2. Execute in-place takeover after closing Room connection.
        let guard = SingleWriterGuard::new(WriteAuthority::RustStorage);
        let (conn, report) =
            execute_in_place_takeover(&db_path, &backup_dir, 14, &guard).expect("takeover");
        assert!(report.backup.main_db_backup.exists());
        assert_eq!(report.post_takeover.user_version, 14);
        assert!(report.post_takeover.integrity_ok);
        assert_eq!(report.post_takeover.foreign_key_violations, 0);

        // 3. Verify pre-existing Room Keep row survives intact and Rust CRUD works in-place.
        let keep_repo = SqliteKeepRepository::new(&conn);
        assert!(keep_repo.is_kept(120002).expect("check pre-existing keep"));
        assert!(keep_repo.toggle(990001, 1764920000000).expect("toggle on"));
        assert_eq!(keep_repo.list().expect("list keeps").len(), 2);

        // 4. Verify 5-table on-demand local tag pool multi-tag intersection/exclusion queries.
        let pool_repo = SqliteLocalPoolRepository::new(&conn);
        pool_repo
            .upsert_pool(&LocalCollectionPoolRow {
                pool_id: "pool_ptilopsis".into(),
                name: "白面鸮标签池".into(),
                source_id: "danbooru".into(),
                seed_query: "ptilopsis_(arknights)".into(),
                max_rating: "safe".into(),
                max_pages_per_run: 10,
                max_artworks: 2000,
                auto_interval_minutes: 60,
                enabled: true,
                status: "COMPLETED".into(),
                created_at: 1764900000000,
                updated_at: 1764920000000,
            })
            .expect("upsert pool");

        pool_repo
            .upsert_artwork_with_tags(
                "pool_ptilopsis",
                &LocalCollectedArtworkRow {
                    source_id: "danbooru".into(),
                    native_id: "5001".into(),
                    title: "Ptilopsis".into(),
                    author_name: "ArtistA".into(),
                    rating: "g".into(),
                    rating_severity: 0,
                    media_type: "image".into(),
                    score: 210,
                    favorite_count: 400,
                    width: 2000,
                    height: 1500,
                    md5: "aaa".into(),
                    source_url: "".into(),
                    published_at: Some(1764900000000),
                    collected_at: 1764920000000,
                    updated_at: 1764920000000,
                    payload_json: "{}".into(),
                },
                &[
                    ("ptilopsis_(arknights)".into(), "character".into()),
                    ("solo".into(), "general".into()),
                    ("white_hair".into(), "general".into()),
                ],
                1764920000000,
            )
            .expect("upsert artwork 5001");

        let hits = pool_repo
            .query_pool_native_ids(
                "pool_ptilopsis",
                &[
                    "ptilopsis_(arknights)".into(),
                    "solo".into(),
                    "white_hair".into(),
                ],
                &["nsfw".into()],
            )
            .expect("query multi-tag intersection");
        assert_eq!(hits, vec!["5001"]);
        assert_eq!(
            pool_repo
                .count_pool_artworks("pool_ptilopsis")
                .expect("count pool"),
            1
        );

        let _ = fs::remove_dir_all(&dir);
    }
}
