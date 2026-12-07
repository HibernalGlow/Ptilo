use std::path::PathBuf;

// ADR-0019 desktop roots. Without ptilo.active the caller keeps its legacy store.
fn freya_root() -> Option<PathBuf> {
    #[cfg(target_os = "macos")]
    return std::env::var_os("HOME")
        .map(|h| PathBuf::from(h).join("Library/Application Support/Freya"));
    #[cfg(windows)]
    return std::env::var_os("LOCALAPPDATA")
        .map(PathBuf::from)
        .filter(|p| p.is_absolute())
        .map(|p| p.join("Freya"));
    #[cfg(target_os = "linux")]
    return std::env::var_os("XDG_DATA_HOME")
        .map(PathBuf::from)
        .filter(|p| p.is_absolute())
        .or_else(|| std::env::var_os("HOME").map(|h| PathBuf::from(h).join(".local/share")))
        .map(|p| p.join("freya"));
    #[allow(unreachable_code)]
    None
}

// ADR-0019 desktop contract covers macOS, Windows and Linux (sandboxed Linux
// distributions still need their own mount/permission check). Android and iOS
// are out of scope here and keep the legacy store. A room-v1 activation remains
// Kotlin-owned: never replace it with an empty Rust or in-memory store.
// dual-v1 keeps both engines' databases side by side; Rust owns ptilo_rust.db.
pub(crate) fn active_rust_path() -> Result<Option<PathBuf>, String> {
    if let Some(root) = freya_root() {
        if root
            .join("metadata/maintenance")
            .try_exists()
            .map_err(|e| e.to_string())?
        {
            return Err("Freya storage is under maintenance".into());
        }
        let marker = root.join("metadata/ptilo.active");
        match std::fs::read_to_string(marker) {
            Ok(mode) if mode.trim() == "dual-v1" => {
                let data = root.join("data/ptilo");
                let db = data.join("ptilo_rust.db");
                if !db.is_file() || !data.join("ptilo_room.db").is_file() {
                    return Err("Activated Freya Ptilo database is missing".into());
                }
                return Ok(Some(db));
            }
            Ok(mode) if mode.trim() == "rust-v1" => {
                let db = root.join("data/ptilo/ptilo_rust.db");
                if !db.is_file() {
                    return Err("Activated Freya Ptilo database is missing".into());
                }
                return Ok(Some(db));
            }
            Ok(mode) if mode.trim() == "room-v1" => {
                return Err("Freya Ptilo is Room-owned; Rust must use the Kotlin fallback".into());
            }
            Ok(_) => return Err("Invalid Freya Ptilo activation".into()),
            Err(err) if err.kind() == std::io::ErrorKind::NotFound => {
                if root
                    .join("data/ptilo")
                    .try_exists()
                    .map_err(|e| e.to_string())?
                    && !root.join("metadata/ptilo.rolled-back").is_file()
                {
                    return Err("Freya Ptilo cutover is incomplete".into());
                }
            }
            Err(err) => return Err(err.to_string()),
        }
    }
    Ok(None)
}
