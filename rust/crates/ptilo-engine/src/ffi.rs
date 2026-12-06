use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use std::sync::OnceLock;

use serde_json::{Value, json};
use tokio::runtime::Runtime;

use crate::VendorPixivService;

#[path = "freya_desktop_storage.rs"]
mod freya_desktop_storage;

static RUNTIME: OnceLock<Runtime> = OnceLock::new();
static SERVICE: OnceLock<Result<VendorPixivService, String>> = OnceLock::new();

fn runtime() -> &'static Runtime {
    RUNTIME.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()
            .expect("failed to build ptilo-engine tokio runtime")
    })
}

fn service() -> Result<&'static VendorPixivService, &'static str> {
    SERVICE
        .get_or_init(|| match freya_desktop_storage::active_rust_path()? {
            Some(db) => VendorPixivService::with_db_path(&db).map_err(|err| err.to_string()),
            None => Ok(VendorPixivService::new()),
        })
        .as_ref()
        .map_err(String::as_str)
}

/// Shared synchronous JSON-RPC dispatch entrypoint used by both Flutter (`dart:ffi`)
/// and Ptilo Compose Multiplatform (`ptilo-uniffi` / Gobley / JNA / JNI).
pub fn dispatch_json_string(method: &str, params_raw: &str) -> String {
    let params: Value = match serde_json::from_str(params_raw) {
        Ok(v) => v,
        Err(e) => {
            return serde_json::to_string(&json!({
                "ok": false,
                "error": {
                    "code": "INVALID_JSON",
                    "message": e.to_string(),
                    "retryable": false,
                }
            }))
            .unwrap_or_else(|_| r#"{"ok":false}"#.to_string());
        }
    };

    let service = match service() {
        Ok(service) => service,
        Err(message) => return json!({
            "ok": false,
            "error": { "code": "FREYA_STORAGE_UNAVAILABLE", "message": message, "retryable": false }
        })
        .to_string(),
    };
    let result = runtime().block_on(service.dispatch_json(method, &params));
    let payload = match result {
        Ok(val) => val,
        Err(err) => json!({
            "ok": false,
            "error": {
                "code": "VENDOR_PIXIV_ERROR",
                "message": err.to_string(),
                "retryable": false,
            }
        }),
    };

    serde_json::to_string(&payload).unwrap_or_else(|_| r#"{"ok":false}"#.to_string())
}

/// C-ABI JSON bridge entrypoint consumed directly by Venire Flutter (`dart:ffi`).
#[unsafe(no_mangle)]
pub unsafe extern "C" fn ptilo_vendor_pixiv_dispatch_json(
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
    into_c_string(dispatch_json_string(method, params_raw))
}

/// Releases a UTF-8 C string allocated by `ptilo_vendor_pixiv_dispatch_json`.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn ptilo_vendor_pixiv_free_string(ptr: *mut c_char) {
    if !ptr.is_null() {
        drop(unsafe { CString::from_raw(ptr) });
    }
}

pub(crate) fn into_c_string(s: String) -> *mut c_char {
    CString::new(s)
        .unwrap_or_else(|_| CString::new(r#"{"ok":false}"#).expect("fallback json"))
        .into_raw()
}
