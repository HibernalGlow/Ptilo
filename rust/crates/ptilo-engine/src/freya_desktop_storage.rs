use std::collections::BTreeMap;
use std::path::{Path, PathBuf};

use freya_core::{
    FreyaLayout, FreyaPlatform, FreyaProjectPrepareRequest, FreyaStatus, PROJECT_PTILO,
    ensure_venire_project, legacy_v1_freya_root, load_manifest, prepare_ptilo_project,
    resolve_host_root,
};
use serde::Deserialize;

fn platform_str(platform: FreyaPlatform) -> &'static str {
    match platform {
        FreyaPlatform::MacOS => "macos",
        FreyaPlatform::Windows => "windows",
        FreyaPlatform::Linux => "linux",
        FreyaPlatform::Android => "android",
        FreyaPlatform::Ios => "ios",
    }
}

/// Resolves the Ptilo Rust SQLite database under ADR-0023 `.freya/projects/ptilo/`
/// without creating `$HOME/.freya` during unconfigured host tests.
pub(crate) fn active_rust_path() -> Result<Option<PathBuf>, String> {
    let Some(platform) = FreyaPlatform::current() else {
        return Ok(None);
    };
    let env: BTreeMap<String, String> = std::env::vars().collect();
    active_rust_path_with_env(platform, &env)
}

pub(crate) fn active_rust_path_with_env(
    platform: FreyaPlatform,
    env: &BTreeMap<String, String>,
) -> Result<Option<PathBuf>, String> {
    if env.get("PTILO_FREYA_DISABLE").map(String::as_str) == Some("1")
        || env
            .get("PTILO_RUST_DB_PATH")
            .is_some_and(|v| !v.trim().is_empty())
    {
        return Ok(None);
    }
    if matches!(platform, FreyaPlatform::Android | FreyaPlatform::Ios) {
        return Ok(None);
    }

    let Ok(root) = resolve_host_root(platform, env, None) else {
        return Ok(None);
    };
    let layout = FreyaLayout::new(&root);
    if layout
        .system_locks_dir()
        .join("maintenance")
        .try_exists()
        .map_err(|e| e.to_string())?
    {
        return Err("Freya storage is under maintenance".into());
    }

    if let Some(manifest) = load_manifest(&layout).map_err(|e| e.to_string())?
        && let Some(entry) = manifest.projects.get(PROJECT_PTILO)
    {
        if entry.status == "rolled_back" {
            return Ok(None);
        }
        if entry.status != "active" {
            return Err("Invalid Freya Ptilo activation".into());
        }
        let db_dir = layout.project_database_dir(PROJECT_PTILO);
        let rust_db = db_dir.join("ptilo_rust.db");
        match entry.mode.as_str() {
            "room-v1" => {
                return Err(
                    "Freya Ptilo Room runtime is retired; migrate offline to rust-v1".into(),
                );
            }
            "rust-v1" | "dual-v1" => {
                if !rust_db.is_file() {
                    return Err("Activated Freya Ptilo database is missing".into());
                }
            }
            _ => return Err("Invalid Freya Ptilo activation".into()),
        }
        let res = prepare_ptilo_with_env(platform, env, false)?;
        if res.status == FreyaStatus::UnderMaintenance {
            return Err(res
                .message
                .unwrap_or_else(|| "Freya storage is under maintenance".into()));
        }
        return Ok(res
            .database_dir
            .map(|dir| PathBuf::from(dir).join("ptilo_rust.db"))
            .or(Some(rust_db)));
    }

    if layout
        .project_dir(PROJECT_PTILO)
        .try_exists()
        .map_err(|e| e.to_string())?
    {
        return Err("Freya Ptilo cutover is incomplete".into());
    }

    if let Some(v1_root) = legacy_v1_freya_root(platform, env) {
        if v1_root
            .join("metadata/maintenance")
            .try_exists()
            .map_err(|e| e.to_string())?
        {
            return Err("Freya storage is under maintenance".into());
        }
        if v1_root.join("metadata/ptilo.active").is_file() {
            let res = prepare_ptilo_with_env(platform, env, false)?;
            return map_prepare_to_rust_db(res);
        }
        if v1_root
            .join("data/ptilo")
            .try_exists()
            .map_err(|e| e.to_string())?
            && !v1_root.join("metadata/ptilo.rolled-back").is_file()
        {
            return Err("Freya Ptilo cutover is incomplete".into());
        }
    }

    if env.get("PTILO_FREYA_AUTO_INIT").map(String::as_str) == Some("1") {
        let res = prepare_ptilo_with_env(platform, env, true)?;
        return map_prepare_to_rust_db(res);
    }

    Ok(None)
}

fn prepare_ptilo_with_env(
    platform: FreyaPlatform,
    env: &BTreeMap<String, String>,
    allow_fresh_init: bool,
) -> Result<freya_core::FreyaProjectPrepareResult, String> {
    let req = FreyaProjectPrepareRequest {
        platform: Some(platform_str(platform).to_string()),
        platform_override_root: None,
        has_storage_permission: true,
        app_private_root: None,
        legacy_db_paths: Vec::new(),
        allow_fresh_init,
        env_overrides: env.clone(),
    };
    Ok(prepare_ptilo_project(&req))
}

fn map_prepare_to_rust_db(
    res: freya_core::FreyaProjectPrepareResult,
) -> Result<Option<PathBuf>, String> {
    match res.status {
        FreyaStatus::UnderMaintenance => Err(res
            .message
            .unwrap_or_else(|| "Freya storage is under maintenance".into())),
        FreyaStatus::Active | FreyaStatus::Migrated | FreyaStatus::InitializedFresh => {
            if res.mode.as_deref() == Some("room-v1") {
                return Err(
                    "Freya Ptilo Room runtime is retired; migrate offline to rust-v1".into(),
                );
            }
            Ok(res
                .database_dir
                .map(|dir| PathBuf::from(dir).join("ptilo_rust.db")))
        }
        FreyaStatus::Unavailable => {
            if let Some(ref msg) = res.message
                && msg.contains("rolled back")
            {
                return Ok(None);
            }
            Err(res
                .message
                .unwrap_or_else(|| "Freya Ptilo storage unavailable".into()))
        }
        _ => Ok(None),
    }
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct AndroidFreyaInitSpec {
    #[serde(default)]
    platform_override_root: Option<String>,
    #[serde(default)]
    app_private_root: Option<String>,
    fallback_db_path: String,
    #[serde(default)]
    legacy_db_paths: Vec<String>,
    #[serde(default)]
    has_storage_permission: bool,
    #[serde(default)]
    register_venire: bool,
}

const FREYA_INIT_PREFIX: &str = "freya-init:";

/// The Android host supplies its app-private SQLite fallback even when the live
/// Pixiv database is on shared storage. Telegram keys must stay inside the sandbox.
pub(crate) fn private_database_path(spec: &Path) -> Result<Option<PathBuf>, String> {
    let Some(raw) = spec
        .to_str()
        .and_then(|s| s.strip_prefix(FREYA_INIT_PREFIX))
    else {
        return Ok(None);
    };
    let init: AndroidFreyaInitSpec =
        serde_json::from_str(raw).map_err(|_| "Invalid Android storage spec".to_string())?;
    let path = PathBuf::from(init.fallback_db_path.trim());
    if !path.is_absolute() {
        return Err("Private database path must be absolute".into());
    }
    Ok(Some(path))
}

/// Resolves an Android storage initialization spec (`freya-init:{...}`) or raw path.
pub(crate) fn resolve_android_init_path(db_path: &Path) -> Result<PathBuf, String> {
    let Some(raw) = db_path.to_str() else {
        return Err("Rust SQLite path must be valid UTF-8".into());
    };
    if let Some(spec_json) = raw.strip_prefix(FREYA_INIT_PREFIX) {
        let spec: AndroidFreyaInitSpec =
            serde_json::from_str(spec_json).map_err(|e| format!("Invalid freya-init spec: {e}"))?;
        let fallback = PathBuf::from(spec.fallback_db_path.trim());
        if spec.fallback_db_path.trim().is_empty() || !fallback.is_absolute() {
            return Err("Rust SQLite fallbackDbPath must be absolute".into());
        }
        if !spec.has_storage_permission {
            return Ok(fallback);
        }
        let req = FreyaProjectPrepareRequest {
            platform: Some("android".to_string()),
            platform_override_root: spec
                .platform_override_root
                .filter(|s| !s.trim().is_empty())
                .map(PathBuf::from),
            has_storage_permission: true,
            app_private_root: spec
                .app_private_root
                .filter(|s| !s.trim().is_empty())
                .map(PathBuf::from),
            legacy_db_paths: spec
                .legacy_db_paths
                .into_iter()
                .filter(|s| !s.trim().is_empty())
                .map(PathBuf::from)
                .filter(|p| p.file_name().and_then(|n| n.to_str()) != Some("ptilo_room.db"))
                .collect(),
            allow_fresh_init: true,
            env_overrides: BTreeMap::new(),
        };
        let res = prepare_ptilo_project(&req);
        if spec.register_venire {
            let _ = ensure_venire_project(&req);
        }
        if matches!(
            res.status,
            FreyaStatus::Active | FreyaStatus::Migrated | FreyaStatus::InitializedFresh
        ) && res.mode.as_deref() != Some("room-v1")
            && let Some(dir) = res.database_dir
        {
            return Ok(PathBuf::from(dir).join("ptilo_rust.db"));
        }
        return Ok(fallback);
    }

    if !db_path.is_absolute() {
        return Err("Rust SQLite path must be absolute".into());
    }
    Ok(db_path.to_path_buf())
}

#[cfg(test)]
mod tests {
    use super::*;
    use freya_core::{
        FREYA_DATA_LAYOUT_VERSION, FREYA_PRODUCT_NAME, FreyaManifest, PTILO_TARGET_DATA_VERSION,
        PTILO_TARGET_SCHEMA_VERSION, ProjectManifestEntry, ensure_root_skeleton,
        save_manifest_atomic,
    };
    use rusqlite::Connection;
    use std::sync::atomic::{AtomicU64, Ordering};

    struct TestTempDir(PathBuf);

    impl TestTempDir {
        fn new() -> Self {
            static SEQ: AtomicU64 = AtomicU64::new(0);
            let id = SEQ.fetch_add(1, Ordering::Relaxed);
            let dir = std::env::temp_dir().join(format!(
                "ptilo-freya-test-{}-{}",
                std::process::id(),
                id
            ));
            let _ = std::fs::remove_dir_all(&dir);
            std::fs::create_dir_all(&dir).unwrap();
            Self(dir)
        }

        fn path(&self) -> &Path {
            &self.0
        }
    }

    impl Drop for TestTempDir {
        fn drop(&mut self) {
            let _ = std::fs::remove_dir_all(&self.0);
        }
    }

    fn touch_sqlite(path: &Path) {
        if let Some(parent) = path.parent() {
            std::fs::create_dir_all(parent).unwrap();
        }
        let conn = Connection::open(path).unwrap();
        conn.execute_batch("CREATE TABLE IF NOT EXISTS t(id INTEGER PRIMARY KEY);")
            .unwrap();
    }

    fn write_ptilo_manifest(root: &Path, status: &str, mode: &str) {
        let layout = FreyaLayout::new(root);
        ensure_root_skeleton(&layout).unwrap();
        std::fs::create_dir_all(layout.project_database_dir(PROJECT_PTILO)).unwrap();
        let mut manifest = FreyaManifest {
            product: FREYA_PRODUCT_NAME.to_string(),
            data_layout_version: FREYA_DATA_LAYOUT_VERSION,
            projects: BTreeMap::new(),
            ..Default::default()
        };
        manifest.projects.insert(
            PROJECT_PTILO.to_string(),
            ProjectManifestEntry {
                schema_version: PTILO_TARGET_SCHEMA_VERSION,
                data_version: PTILO_TARGET_DATA_VERSION,
                status: status.to_string(),
                mode: mode.to_string(),
                migrated_from: None,
                migrated_at: None,
                cutover_token: None,
            },
        );
        save_manifest_atomic(&layout, &mut manifest).unwrap();
    }

    #[test]
    fn desktop_active_rust_dual_room_rolled_back_and_locks() {
        let tmp = TestTempDir::new();
        let mut env = BTreeMap::new();
        env.insert("HOME".to_string(), tmp.path().display().to_string());
        let freya = tmp.path().join(".freya");

        // Uninitialized host returns None without creating .freya.
        assert_eq!(
            active_rust_path_with_env(FreyaPlatform::MacOS, &env).unwrap(),
            None
        );
        assert!(!freya.exists());

        // Active rust-v1 resolves to projects/ptilo/database/ptilo_rust.db.
        write_ptilo_manifest(&freya, "active", "rust-v1");
        let rust_db = freya.join("projects/ptilo/database/ptilo_rust.db");
        touch_sqlite(&rust_db);
        assert_eq!(
            active_rust_path_with_env(FreyaPlatform::MacOS, &env).unwrap(),
            Some(rust_db.clone())
        );

        // Dual mode now resolves directly to ptilo_rust.db without requiring ptilo_room.db.
        write_ptilo_manifest(&freya, "active", "dual-v1");
        assert_eq!(
            active_rust_path_with_env(FreyaPlatform::MacOS, &env).unwrap(),
            Some(rust_db.clone())
        );

        // Room-only mode is retired and requires explicit offline migration.
        write_ptilo_manifest(&freya, "active", "room-v1");
        assert!(active_rust_path_with_env(FreyaPlatform::MacOS, &env).is_err());

        // Rolled back returns None.
        write_ptilo_manifest(&freya, "rolled_back", "rust-v1");
        assert_eq!(
            active_rust_path_with_env(FreyaPlatform::MacOS, &env).unwrap(),
            None
        );

        // Maintenance lock blocks activation.
        std::fs::create_dir_all(freya.join("system/locks")).unwrap();
        std::fs::write(freya.join("system/locks/maintenance"), "locked\n").unwrap();
        assert!(active_rust_path_with_env(FreyaPlatform::MacOS, &env).is_err());
    }

    #[test]
    fn desktop_incomplete_cutover_and_v1_migration() {
        let tmp = TestTempDir::new();
        let mut env = BTreeMap::new();
        env.insert("HOME".to_string(), tmp.path().display().to_string());
        let freya = tmp.path().join(".freya");

        // Incomplete cutover (project dir without manifest entry).
        std::fs::create_dir_all(freya.join("projects/ptilo")).unwrap();
        assert!(active_rust_path_with_env(FreyaPlatform::Linux, &env).is_err());
        std::fs::remove_dir_all(&freya).unwrap();

        // Legacy v1 -> .freya/projects/ptilo migration.
        let v1_root = tmp.path().join("Library/Application Support/Freya");
        std::fs::create_dir_all(v1_root.join("metadata")).unwrap();
        std::fs::write(v1_root.join("metadata/ptilo.active"), "rust-v1\n").unwrap();
        touch_sqlite(&v1_root.join("data/ptilo/ptilo_rust.db"));

        let resolved = active_rust_path_with_env(FreyaPlatform::MacOS, &env).unwrap();
        assert_eq!(
            resolved,
            Some(freya.join("projects/ptilo/database/ptilo_rust.db"))
        );
    }

    #[test]
    fn android_init_spec_respects_permission_and_registers_venire() {
        let tmp = TestTempDir::new();
        let override_root = tmp.path().join("sdcard/.freya");
        let fallback = tmp.path().join("app_private/ptilo_rust.db");
        touch_sqlite(&fallback);

        // Without permission, keeps private fallback without creating .freya.
        let denied_spec = serde_json::json!({
            "platformOverrideRoot": override_root,
            "fallbackDbPath": fallback,
            "hasStoragePermission": false,
            "registerVenire": true
        });
        let denied_path = PathBuf::from(format!("{FREYA_INIT_PREFIX}{denied_spec}"));
        assert_eq!(resolve_android_init_path(&denied_path).unwrap(), fallback);
        assert!(!override_root.exists());

        // With permission, prepares .freya/projects/ptilo and registers venire in manifest.json.
        let granted_spec = serde_json::json!({
            "platformOverrideRoot": override_root,
            "appPrivateRoot": tmp.path().join("app_private"),
            "fallbackDbPath": fallback,
            "legacyDbPaths": [&fallback],
            "hasStoragePermission": true,
            "registerVenire": true
        });
        let granted_path = PathBuf::from(format!("{FREYA_INIT_PREFIX}{granted_spec}"));
        let expected_db = override_root.join("projects/ptilo/database/ptilo_rust.db");
        assert_eq!(
            resolve_android_init_path(&granted_path).unwrap(),
            expected_db
        );
        assert!(expected_db.is_file());
        let manifest: serde_json::Value = serde_json::from_str(
            &std::fs::read_to_string(override_root.join("manifest.json")).unwrap(),
        )
        .unwrap();
        assert!(manifest["projects"]["ptilo"].is_object());
        assert!(manifest["projects"]["venire"].is_object());
    }
}
