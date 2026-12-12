//! 从原版 Ptilo（CMP）同目录的 tomato `app_database` 只读导入收藏标签。
//!
//! 旧版 `PtiloFavoriteTagStore` 通过 `PreferenceRepository` 写入 `string_preference(key, value)`：
//! - `ptilo_favorite_tags_sync_v1`：`[{key, name, updatedAt, deleted}]`，带删除墓碑，优先使用；
//! - `ptilo_favorite_tags`：`["name", ...]`，仅在同步记录缺失时回退。

use std::path::{Path, PathBuf};
use std::time::Duration;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OpenFlags, OptionalExtension, params};
use serde_json::Value;

use crate::search_presets_and_ranking::restore_favorite_tags;

pub const TOMATO_APP_DATABASE_NAME: &str = "app_database";
const SYNC_PREF_KEY: &str = "ptilo_favorite_tags_sync_v1";
const PLAIN_PREF_KEY: &str = "ptilo_favorite_tags";

/// 与 `ptilo_room.db` 同目录的 tomato 偏好库路径。
pub fn sibling_app_database_path(room_db_path: &Path) -> PathBuf {
    room_db_path.with_file_name(TOMATO_APP_DATABASE_NAME)
}

/// 读取旧版收藏标签 JSON（同步记录优先）；库或表不存在时返回 `None`。
pub fn read_legacy_favorite_tags(app_db_path: &Path) -> Option<Value> {
    if !app_db_path.is_file() {
        return None;
    }
    let conn = Connection::open_with_flags(
        app_db_path,
        OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX,
    )
    .ok()?;
    let _ = conn.busy_timeout(Duration::from_millis(1000));
    let read = |key: &str| -> Option<Value> {
        let raw: String = conn
            .query_row(
                "SELECT value FROM string_preference WHERE `key` = ?1 LIMIT 1;",
                params![key],
                |r| r.get(0),
            )
            .optional()
            .ok()??;
        let val: Value = serde_json::from_str(&raw).ok()?;
        val.as_array().filter(|a| !a.is_empty())?;
        Some(val)
    };
    read(SYNC_PREF_KEY).or_else(|| read(PLAIN_PREF_KEY))
}

/// 导入到 `ptilo_favorite_tags`，返回写入（非删除）条数；之后随现有 `favoriteTags` 云同步上云。
pub fn import_sibling_favorite_tags(
    conn: &Connection,
    room_db_path: &Path,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    match read_legacy_favorite_tags(&sibling_app_database_path(room_db_path)) {
        Some(val) => restore_favorite_tags(conn, &val, now_ms),
        None => Ok(0),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp_dir(tag: &str) -> PathBuf {
        let dir =
            std::env::temp_dir().join(format!("ptilo_fav_import_{tag}_{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    fn seed_app_db(dir: &Path, rows: &[(&str, &str)]) {
        let c = Connection::open(dir.join(TOMATO_APP_DATABASE_NAME)).unwrap();
        c.execute_batch(
            "CREATE TABLE string_preference (`key` TEXT NOT NULL PRIMARY KEY, value TEXT NOT NULL);",
        )
        .unwrap();
        for (k, v) in rows {
            c.execute(
                "INSERT INTO string_preference VALUES (?1, ?2);",
                params![k, v],
            )
            .unwrap();
        }
    }

    fn target() -> Connection {
        let c = Connection::open_in_memory().unwrap();
        c.execute_batch(
            "CREATE TABLE ptilo_favorite_tags (tag TEXT NOT NULL PRIMARY KEY, createdAt INTEGER NOT NULL);",
        )
        .unwrap();
        c
    }

    #[test]
    fn prefers_sync_records_and_skips_tombstones() {
        let dir = temp_dir("sync");
        seed_app_db(
            &dir,
            &[
                (PLAIN_PREF_KEY, r#"["plain_only"]"#),
                (
                    SYNC_PREF_KEY,
                    r#"[{"key":"a","name":"原神","updatedAt":1,"deleted":false},
                       {"key":"b","name":"gone","updatedAt":2,"deleted":true}]"#,
                ),
            ],
        );
        let conn = target();
        let n = import_sibling_favorite_tags(&conn, &dir.join("ptilo_room.db"), 10).unwrap();
        assert_eq!(n, 1);
        let tags = crate::search_presets_and_ranking::load_favorite_tags(&conn).unwrap();
        assert_eq!(tags, vec!["原神".to_string()]);
    }

    #[test]
    fn falls_back_to_plain_list() {
        let dir = temp_dir("plain");
        seed_app_db(&dir, &[(PLAIN_PREF_KEY, r#"["x","y"]"#)]);
        let conn = target();
        assert_eq!(
            import_sibling_favorite_tags(&conn, &dir.join("ptilo_room.db"), 10).unwrap(),
            2
        );
    }

    #[test]
    fn missing_database_is_noop() {
        let dir = temp_dir("missing");
        let conn = target();
        assert_eq!(
            import_sibling_favorite_tags(&conn, &dir.join("ptilo_room.db"), 10).unwrap(),
            0
        );
    }
}
