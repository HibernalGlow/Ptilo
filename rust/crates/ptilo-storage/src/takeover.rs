use std::path::Path;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OpenFlags};

use crate::{
    BackupManifest, SingleWriterGuard, SqliteSchemaSnapshot, WriteAuthority, backup_database_files,
    inspect_connection,
};

pub const ROOM_V14_BASELINE_SQL: &str = include_str!("../migrations/V014__room_v14_baseline.sql");

#[derive(Debug, Clone)]
pub struct TakeoverReport {
    pub backup: BackupManifest,
    pub pre_takeover: SqliteSchemaSnapshot,
    pub post_takeover: SqliteSchemaSnapshot,
}

/// Executes ADR-0018's safe in-place Room 3.0.3 -> Rust SQLite takeover:
/// 1. Backs up `.db` + `-wal` + `-shm`;
/// 2. Acquires exclusive Rust `SingleWriterGuard` lease;
/// 3. Opens the existing SQLite file in-place (preserving user_version, schema, and rows);
/// 4. Verifies `PRAGMA integrity_check == ok` and `PRAGMA foreign_key_check == 0`.
pub fn execute_in_place_takeover(
    db_path: &Path,
    backup_dir: &Path,
    expected_min_version: i64,
    guard: &SingleWriterGuard,
) -> Result<(Connection, TakeoverReport), PtiloError> {
    if guard.authority() != WriteAuthority::RustStorage {
        return Err(PtiloError::WriteAuthorityConflict {
            message: "cannot execute takeover until Room connections are closed and authority is set to RustStorage".into(),
        });
    }

    let backup = backup_database_files(db_path, backup_dir)?;
    guard.acquire_rust_write_lease()?;

    let conn = Connection::open_with_flags(
        db_path,
        OpenFlags::SQLITE_OPEN_READ_WRITE | OpenFlags::SQLITE_OPEN_NO_MUTEX,
    )
    .map_err(|e| {
        guard.release_rust_write_lease();
        PtiloError::Storage {
            message: e.to_string(),
        }
    })?;

    let pre_takeover = inspect_connection(&conn).inspect_err(|_| {
        guard.release_rust_write_lease();
    })?;

    if pre_takeover.user_version < expected_min_version {
        guard.release_rust_write_lease();
        return Err(PtiloError::Storage {
            message: format!(
                "database user_version {} is older than expected {}",
                pre_takeover.user_version, expected_min_version
            ),
        });
    }
    if !pre_takeover.integrity_ok || pre_takeover.foreign_key_violations > 0 {
        guard.release_rust_write_lease();
        return Err(PtiloError::Storage {
            message: "pre-takeover SQLite integrity or foreign key check failed".into(),
        });
    }

    conn.execute_batch("PRAGMA foreign_keys = ON; PRAGMA journal_mode = WAL;")
        .map_err(|e| {
            guard.release_rust_write_lease();
            PtiloError::Storage {
                message: e.to_string(),
            }
        })?;

    let post_takeover = inspect_connection(&conn).inspect_err(|_| {
        guard.release_rust_write_lease();
    })?;

    Ok((
        conn,
        TakeoverReport {
            backup,
            pre_takeover,
            post_takeover,
        },
    ))
}
