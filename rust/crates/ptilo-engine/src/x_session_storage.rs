use serde_json::{Value, json};
use std::path::{Path, PathBuf};

const FILE_NAME: &str = "x-session.v1.json";
const MIGRATION_MARKER: &str = "x-session-migration.v1";
const MAX_SESSION_BYTES: u64 = 32 * 1024;

pub(crate) fn dispatch(db_path: &Path, method: &str, params: &Value) -> Value {
    let Some(path) = session_path(db_path) else {
        return error();
    };
    match method {
        "x.session.local.read" => read(&path),
        "x.session.local.write" => write(&path, params),
        "x.session.local.mark-checked" => {
            if mark_checked(&path).is_ok() {
                json!({"ok": true, "data": {"checked": true}})
            } else {
                error()
            }
        }
        "x.session.local.delete" => match std::fs::remove_file(path) {
            Ok(()) => json!({"ok": true, "data": {"deleted": true}}),
            Err(e) if e.kind() == std::io::ErrorKind::NotFound => {
                json!({"ok": true, "data": {"deleted": false}})
            }
            Err(_) => error(),
        },
        _ => error(),
    }
}

fn session_path(db_path: &Path) -> Option<PathBuf> {
    if db_path == Path::new(":memory:") {
        return None;
    }
    let project = db_path.parent()?.parent()?;
    if db_path.parent()?.file_name()?.to_str()? != "database"
        || project.file_name()?.to_str()? != "ptilo"
    {
        return None;
    }
    Some(project.join("config").join(FILE_NAME))
}

fn read(path: &Path) -> Value {
    match std::fs::symlink_metadata(path) {
        Ok(metadata) if metadata.file_type().is_file() && metadata.len() <= MAX_SESSION_BYTES => {}
        Ok(_) => return error(),
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => {
            return json!({
                "ok": true,
                "data": {
                    "session": null,
                    "migrationChecked": path.with_file_name(MIGRATION_MARKER).exists()
                }
            });
        }
        Err(_) => return error(),
    }
    match std::fs::read(path)
        .ok()
        .and_then(|bytes| serde_json::from_slice::<Value>(&bytes).ok())
        .filter(valid_session)
    {
        Some(session) => {
            json!({"ok": true, "data": {"session": session, "migrationChecked": true}})
        }
        None => error(),
    }
}

fn write(path: &Path, session: &Value) -> Value {
    if !valid_session(session) {
        return error();
    }
    let Ok(bytes) = serde_json::to_vec(session) else {
        return error();
    };
    if bytes.len() as u64 > MAX_SESSION_BYTES {
        return error();
    }
    let Some(parent) = path.parent() else {
        return error();
    };
    if std::fs::create_dir_all(parent).is_err() || set_private_dir(parent).is_err() {
        return error();
    }

    let temp = path.with_extension(format!(
        "tmp-{}-{}",
        std::process::id(),
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap_or_default()
            .as_nanos()
    ));
    let mut options = std::fs::OpenOptions::new();
    options.write(true).create_new(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt;
        options.mode(0o600);
    }
    let result = (|| {
        use std::io::Write;
        let mut file = options.open(&temp)?;
        file.write_all(&bytes)?;
        file.sync_all()?;
        atomic_replace(&temp, path)?;
        if let Ok(directory) = std::fs::File::open(parent) {
            let _ = directory.sync_all();
        }
        Ok::<_, std::io::Error>(())
    })();
    if result.is_err() {
        let _ = std::fs::remove_file(temp);
        return error();
    }
    let _ = mark_checked(path);
    json!({"ok": true, "data": {"written": true}})
}

#[cfg(not(windows))]
fn atomic_replace(temp: &Path, path: &Path) -> std::io::Result<()> {
    std::fs::rename(temp, path)
}

#[cfg(windows)]
fn atomic_replace(temp: &Path, path: &Path) -> std::io::Result<()> {
    use std::os::windows::ffi::OsStrExt;
    use windows_sys::Win32::Storage::FileSystem::{
        MOVEFILE_REPLACE_EXISTING, MOVEFILE_WRITE_THROUGH, MoveFileExW,
    };
    let from: Vec<u16> = temp.as_os_str().encode_wide().chain(Some(0)).collect();
    let to: Vec<u16> = path.as_os_str().encode_wide().chain(Some(0)).collect();
    let result = unsafe {
        MoveFileExW(
            from.as_ptr(),
            to.as_ptr(),
            MOVEFILE_REPLACE_EXISTING | MOVEFILE_WRITE_THROUGH,
        )
    };
    if result == 0 {
        Err(std::io::Error::last_os_error())
    } else {
        Ok(())
    }
}

fn mark_checked(session_path: &Path) -> std::io::Result<()> {
    let parent = session_path.parent().ok_or_else(|| {
        std::io::Error::new(std::io::ErrorKind::InvalidInput, "missing config directory")
    })?;
    std::fs::create_dir_all(parent)?;
    set_private_dir(parent)?;
    let marker = session_path.with_file_name(MIGRATION_MARKER);
    match std::fs::OpenOptions::new()
        .write(true)
        .create_new(true)
        .open(marker)
    {
        Ok(mut file) => {
            use std::io::Write;
            file.write_all(b"checked")?;
            file.sync_all()
        }
        Err(error) if error.kind() == std::io::ErrorKind::AlreadyExists => Ok(()),
        Err(error) => Err(error),
    }
}

fn valid_session(value: &Value) -> bool {
    value
        .get("key")
        .and_then(Value::as_str)
        .is_some_and(|v| !v.is_empty())
        && value.get("envelope").is_some_and(Value::is_object)
}

#[cfg(unix)]
fn set_private_dir(path: &Path) -> std::io::Result<()> {
    use std::os::unix::fs::PermissionsExt;
    std::fs::set_permissions(path, std::fs::Permissions::from_mode(0o700))
}

#[cfg(not(unix))]
fn set_private_dir(_: &Path) -> std::io::Result<()> {
    Ok(())
}

fn error() -> Value {
    json!({"ok":false,"error":{"code":"X_SYNC_FAILED","message":"X session storage unavailable","retryable":false}})
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn db_path(root: &Path) -> PathBuf {
        root.join("projects/ptilo/database/ptilo_rust.db")
    }

    fn session() -> Value {
        json!({"key":"random-32-byte-key","envelope":{"version":1,"ciphertext":"sealed"}})
    }

    #[test]
    fn freya_file_round_trips_and_deletes() {
        let temp = tempfile::tempdir().unwrap();
        let db = db_path(temp.path());
        let file = session_path(&db).unwrap();
        assert_eq!(
            dispatch(&db, "x.session.local.read", &json!({}))["data"]["session"],
            Value::Null
        );
        assert_eq!(
            dispatch(&db, "x.session.local.write", &session())["ok"],
            true
        );
        assert_eq!(
            dispatch(&db, "x.session.local.read", &json!({}))["data"]["session"],
            session()
        );
        let replacement = json!({"key":"replacement","envelope":{"version":1,"ciphertext":"new"}});
        assert_eq!(
            dispatch(&db, "x.session.local.write", &replacement)["ok"],
            true
        );
        assert_eq!(
            dispatch(&db, "x.session.local.read", &json!({}))["data"]["session"],
            replacement
        );
        assert_eq!(
            dispatch(&db, "x.session.local.delete", &json!({}))["ok"],
            true
        );
        assert!(!file.exists());
    }

    #[test]
    fn refuses_invalid_paths_payloads_and_corrupt_files() {
        assert_eq!(
            dispatch(Path::new(":memory:"), "x.session.local.read", &json!({}))["ok"],
            false
        );
        let temp = tempfile::tempdir().unwrap();
        let db = temp.path().join("projects/rossi/database/app.db");
        assert_eq!(
            dispatch(&db, "x.session.local.write", &session())["ok"],
            false
        );
        let db = db_path(temp.path());
        assert_eq!(
            dispatch(&db, "x.session.local.write", &json!({"key":"k"}))["ok"],
            false
        );
        let file = session_path(&db).unwrap();
        std::fs::create_dir_all(file.parent().unwrap()).unwrap();
        std::fs::write(&file, b"{").unwrap();
        assert_eq!(
            dispatch(&db, "x.session.local.read", &json!({}))["ok"],
            false
        );
        let external = temp.path().join("external-session.json");
        std::fs::write(&external, session().to_string()).unwrap();
        let _ = std::fs::remove_file(&file);
        #[cfg(unix)]
        std::os::unix::fs::symlink(&external, &file).unwrap();
        #[cfg(unix)]
        assert_eq!(
            dispatch(&db, "x.session.local.read", &json!({}))["ok"],
            false
        );
    }

    #[cfg(unix)]
    #[test]
    fn session_config_has_owner_only_permissions() {
        use std::os::unix::fs::PermissionsExt;
        let temp = tempfile::tempdir().unwrap();
        let db = db_path(temp.path());
        assert_eq!(
            dispatch(&db, "x.session.local.write", &session())["ok"],
            true
        );
        let path = session_path(&db).unwrap();
        assert_eq!(
            std::fs::metadata(&path).unwrap().permissions().mode() & 0o777,
            0o600
        );
        assert_eq!(
            std::fs::metadata(path.parent().unwrap())
                .unwrap()
                .permissions()
                .mode()
                & 0o777,
            0o700
        );
    }
}
