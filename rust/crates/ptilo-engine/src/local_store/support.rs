//! local_store 支撑：schema 初始化、默认库路径与通用小工具。

use super::*;

pub(super) fn init_schema(conn: &Connection) -> Result<(), PtiloError> {
    ptilo_storage::recommendation_history_repo::migrate(conn)?;
    conn.execute_batch(ROOM_V14_BASELINE_SQL).map_err(sql_err)?;
    conn.execute_batch(EXTRA_LOCAL_TABLES_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(EXTENDED_TABLES_SQL).map_err(sql_err)?;
    conn.execute_batch(crate::source_and_search::SOURCE_AND_SEARCH_TABLES_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(crate::artist_identity::store::ARTIST_IDENTITY_TABLES_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(crate::search_presets_and_ranking::SEARCH_PRESETS_AND_RANKING_SQL)
        .map_err(sql_err)?;
    crate::search_presets_and_ranking::ensure_favorite_tags_schema(conn)?;
    conn.execute_batch(crate::bookmark_mirror::BOOKMARK_MIRROR_TABLES_SQL)
        .map_err(sql_err)?;
    crate::bookmark_mirror::ensure_sync_state_columns(conn)?;
    conn.execute_batch(crate::discovery_and_tags::DISCOVERY_AND_SUBSCRIPTIONS_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(crate::booru_download_and_diag::BOORU_DOWNLOAD_TABLES_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(crate::booru_download_and_diag::DOWNLOAD_HISTORY_TABLES_SQL)
        .map_err(sql_err)?;
    let has_referer: bool = conn
        .query_row(
            "SELECT EXISTS(SELECT 1 FROM pragma_table_info('ptilo_booru_downloads') WHERE name='mediaReferer')",
            [],
            |row| row.get(0),
        )
        .map_err(sql_err)?;
    if !has_referer {
        conn.execute_batch("ALTER TABLE ptilo_booru_downloads ADD COLUMN mediaReferer TEXT;")
            .map_err(sql_err)?;
    }
    conn.execute_batch(crate::desktop_storage_ext::DESKTOP_STORAGE_EXT_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(crate::p1_domains::P1_DOMAINS_SQL)
        .map_err(sql_err)?;
    ptilo_storage::ensure_reactions_schema_and_seed(conn, 0)?;
    conn.execute_batch(crate::p2_domains::P2_DOMAINS_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(crate::tag_allowlist_and_conflict::ALLOW_TAGS_TABLE_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(crate::curation_folders::CURATION_FOLDERS_TABLE_SQL)
        .map_err(sql_err)?;
    conn.execute_batch(
        "CREATE TABLE IF NOT EXISTS freya_storage_meta (
            key TEXT PRIMARY KEY,
            value TEXT NOT NULL
        );",
    )
    .map_err(sql_err)?;
    Ok(())
}

pub(super) fn resolve_default_db_path() -> PathBuf {
    if let Ok(env_path) = std::env::var("PTILO_RUST_DB_PATH")
        && !env_path.trim().is_empty()
    {
        return PathBuf::from(env_path);
    }
    if let Ok(Some(freya_db)) = crate::ffi::freya_desktop_storage::active_rust_path() {
        return freya_db;
    }
    if let Ok(home) = std::env::var("HOME") {
        return PathBuf::from(home).join(".ptilo").join("ptilo_rust.db");
    }
    std::env::temp_dir().join("ptilo_rust.db")
}

pub(super) fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub(super) fn req_i64(params: &Value, key: &str) -> Result<i64, PtiloError> {
    params
        .get(key)
        .and_then(Value::as_i64)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing required integer parameter: {key}"),
        })
}

pub(super) fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
}

pub(super) fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
