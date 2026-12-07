use std::path::PathBuf;

// Only macOS has passed the layout design gate. A room-v1 activation remains
// Kotlin-owned: never replace it with an empty Rust or in-memory store.
// dual-v1 keeps both engines' databases side by side; Rust owns ptilo_rust.db.
pub(crate) fn active_rust_path() -> Result<Option<PathBuf>, String> {
    #[cfg(target_os = "macos")]
    if let Some(home) = std::env::var_os("HOME") {
        let root = PathBuf::from(home).join("Library/Application Support/Freya");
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
