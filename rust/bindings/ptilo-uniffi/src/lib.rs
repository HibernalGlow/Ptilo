use std::path::Path;
use std::sync::OnceLock;

use ptilo_contracts::PtiloError;
use ptilo_core::PtiloCoreFacade;
use ptilo_gesture::GestureStroke;

static FACADE: OnceLock<PtiloCoreFacade> = OnceLock::new();

fn facade() -> &'static PtiloCoreFacade {
    FACADE.get_or_init(PtiloCoreFacade::new)
}

/// Thin UniFFI/Gobley entrypoint for Compose Multiplatform (Android JNI + Desktop JVM JNA).
pub fn ptilo_uniffi_ping() -> String {
    facade().ping().to_string()
}

pub fn ptilo_uniffi_recognize_gesture_json(
    stroke_json: String,
    active_scopes: Vec<String>,
) -> Result<String, PtiloError> {
    let stroke: GestureStroke =
        serde_json::from_str(&stroke_json).map_err(|e| PtiloError::InvalidArgument {
            message: e.to_string(),
        })?;
    let res = facade().recognize_gesture(&stroke, &active_scopes)?;
    serde_json::to_string(&res).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })
}

pub fn ptilo_uniffi_inspect_sqlite_json(db_path: String) -> Result<String, PtiloError> {
    let snapshot = facade().inspect_sqlite_database(Path::new(&db_path))?;
    serde_json::to_string(&snapshot).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn uniffi_thin_entrypoints_respond_cleanly() {
        assert_eq!(ptilo_uniffi_ping(), "ptilo-core:m4:ready");
    }
}
