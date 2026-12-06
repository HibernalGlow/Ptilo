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
    SERVICE.get_or_init(|| match freya_desktop_storage::active_rust_path()? {
        Some(db) => VendorPixivService::with_db_path(&db).map_err(|err| err.to_string()),
        None => Ok(VendorPixivService::new()),
    }).as_ref().map_err(String::as_str)
}

/// Installs the CMP host's writable SQLite path before the first JNI dispatch.
/// Do not let Android tests pass against the default backend's in-memory fallback.
pub fn initialize_service_at(db_path: &std::path::Path) -> Result<(), String> {
    if !db_path.is_absolute() {
        return Err("Rust SQLite path must be absolute".into());
    }
    if SERVICE.get().is_some() {
        return Err("Rust engine is already initialized".into());
    }
    let service = VendorPixivService::with_db_path(db_path).map_err(|err| err.to_string())?;
    SERVICE.set(Ok(service)).map_err(|_| "Rust engine is already initialized".into())
}

/// Shared synchronous JSON-RPC dispatch entrypoint used by both Flutter (`dart:ffi`)
/// and Ptilo Compose Multiplatform (`ptilo-uniffi` / Gobley / JNA / JNI).
pub fn dispatch_json_string(method: &str, params_raw: &str) -> String {
    serialize_payload(dispatch_payload(method, params_raw))
}

/// CMP transport metadata used to invalidate Kotlin account snapshots without polling SQLite.
pub fn dispatch_cmp_json_string(method: &str, params_raw: &str) -> String {
    let mut payload = dispatch_payload(method, params_raw);
    if let Some(object) = payload.as_object_mut() {
        object.insert(
            "_accountRevision".into(),
            json!(service().ok().map(VendorPixivService::account_revision)),
        );
    }
    serialize_payload(payload)
}

fn dispatch_payload(method: &str, params_raw: &str) -> Value {
    let params: Value = match serde_json::from_str(params_raw) {
        Ok(v) => v,
        Err(e) => {
            return json!({
                "ok": false,
                "error": { "code": "INVALID_JSON", "message": e.to_string(), "retryable": false }
            });
        }
    };
    let service = match service() {
        Ok(service) => service,
        Err(message) => return json!({
            "ok": false,
            "error": { "code": "FREYA_STORAGE_UNAVAILABLE", "message": message, "retryable": false }
        }),
    };
    match runtime().block_on(service.dispatch_json(method, &params)) {
        Ok(value) => value,
        Err(err) => json!({
            "ok": false,
            "error": { "code": "VENDOR_PIXIV_ERROR", "message": err.to_string(), "retryable": false }
        }),
    }
}

fn serialize_payload(payload: Value) -> String {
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

type JniEnv = *mut *const *const std::ffi::c_void;
type JniString = *mut std::ffi::c_void;

/// The UTF-named JNI functions use Modified UTF-8, not Rust's standard UTF-8.
/// Pass UTF-16 code units instead, including supplementary characters and NUL.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_org_nsh07_pomodoro_di_PtiloRustEngineBridge_nativeDispatchJson(
    env: JniEnv,
    _receiver: *mut std::ffi::c_void,
    method: JniString,
    params_json: JniString,
) -> JniString {
    if env.is_null() {
        return std::ptr::null_mut();
    }
    let Some(method) = (unsafe { read_java_string(env, method, "") }) else {
        return std::ptr::null_mut();
    };
    let Some(params) = (unsafe { read_java_string(env, params_json, "{}") }) else {
        return std::ptr::null_mut();
    };
    let units: Vec<u16> = dispatch_cmp_json_string(&method, &params).encode_utf16().collect();
    let Ok(len) = i32::try_from(units.len()) else {
        return std::ptr::null_mut();
    };
    // NewString (163), as specified in the JNI function table.
    let new_string: unsafe extern "system" fn(JniEnv, *const u16, i32) -> JniString =
        unsafe { std::mem::transmute(*(*env).add(163)) };
    unsafe { new_string(env, units.as_ptr(), len) }
}

unsafe fn read_java_string(env: JniEnv, string: JniString, default: &str) -> Option<String> {
    if string.is_null() {
        return Some(default.to_owned());
    }
    let table = unsafe { *env };
    // GetStringLength (164), GetStringChars (165), ReleaseStringChars (166).
    let length: unsafe extern "system" fn(JniEnv, JniString) -> i32 =
        unsafe { std::mem::transmute(*table.add(164)) };
    let chars: unsafe extern "system" fn(JniEnv, JniString, *mut u8) -> *const u16 =
        unsafe { std::mem::transmute(*table.add(165)) };
    let release: unsafe extern "system" fn(JniEnv, JniString, *const u16) =
        unsafe { std::mem::transmute(*table.add(166)) };
    let len = unsafe { length(env, string) };
    let ptr = unsafe { chars(env, string, std::ptr::null_mut()) };
    if ptr.is_null() {
        // The VM may have raised an exception. Do not make any additional JNI calls.
        return None;
    }
    let decoded =
        String::from_utf16_lossy(unsafe { std::slice::from_raw_parts(ptr, len as usize) });
    unsafe { release(env, string, ptr) };
    Some(decoded)
}

pub(crate) fn into_c_string(s: String) -> *mut c_char {
    CString::new(s)
        .unwrap_or_else(|_| CString::new(r#"{"ok":false}"#).expect("fallback json"))
        .into_raw()
}
