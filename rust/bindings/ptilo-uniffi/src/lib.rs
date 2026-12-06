use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use std::path::Path;
use std::sync::OnceLock;

use ptilo_contracts::PtiloError;
use ptilo_core::PtiloCoreFacade;
use ptilo_gesture::GestureStroke;

pub use ptilo_engine::ffi::{
    dispatch_json_string, ptilo_vendor_pixiv_dispatch_json, ptilo_vendor_pixiv_free_string,
};

static FACADE: OnceLock<PtiloCoreFacade> = OnceLock::new();

fn facade() -> &'static PtiloCoreFacade {
    FACADE.get_or_init(PtiloCoreFacade::new)
}

/// Unified single-library entrypoint shared by:
/// - Ptilo Compose Multiplatform (Android JNI / Desktop JVM JNA / Gobley UniFFI)
/// - Venire Flutter (`dart:ffi` loading `libptilo_uniffi.{dylib,so,dll}`)
pub fn ptilo_uniffi_ping() -> String {
    facade().ping().to_string()
}

/// Full 24-domain unified JSON-RPC dispatcher backed by `ptilo-engine`.
pub fn ptilo_uniffi_dispatch_json(
    method: String,
    params_json: String,
) -> Result<String, PtiloError> {
    Ok(dispatch_json_string(&method, &params_json))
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

/// C-ABI JSON bridge entrypoint for Desktop JVM JNA / Android JNI direct loading.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn ptilo_uniffi_c_dispatch_json(
    method_ptr: *const c_char,
    params_json_ptr: *const c_char,
) -> *mut c_char {
    let method = if method_ptr.is_null() {
        ""
    } else {
        unsafe { CStr::from_ptr(method_ptr) }.to_str().unwrap_or("")
    };
    let params_raw = if params_json_ptr.is_null() {
        "{}"
    } else {
        unsafe { CStr::from_ptr(params_json_ptr) }
            .to_str()
            .unwrap_or("{}")
    };
    let payload = dispatch_json_string(method, params_raw);
    CString::new(payload)
        .unwrap_or_else(|_| CString::new(r#"{"ok":false}"#).expect("fallback json"))
        .into_raw()
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn ptilo_uniffi_c_free_string(ptr: *mut c_char) {
    if !ptr.is_null() {
        drop(unsafe { CString::from_raw(ptr) });
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn unified_library_serves_all_domains_for_both_flutter_and_cmp() {
        assert_eq!(ptilo_uniffi_ping(), "ptilo-core:m4:ready");
        let ping = ptilo_uniffi_dispatch_json("system.ping".into(), "{}".into()).expect("ping");
        assert!(ping.contains("venire-single-rust"));
        let route = ptilo_uniffi_dispatch_json(
            "search.parse_smart_route".into(),
            r#"{"input":"https://www.pixiv.net/artworks/42"}"#.into(),
        )
        .expect("route");
        assert!(route.contains(r#""kind":"artwork""#));
    }
}
