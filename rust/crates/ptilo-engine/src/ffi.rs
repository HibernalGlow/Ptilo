use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use std::sync::OnceLock;

use serde_json::{Value, json};
use tokio::runtime::Runtime;

use crate::VendorPixivService;

#[path = "freya_desktop_storage.rs"]
pub(crate) mod freya_desktop_storage;
#[path = "state_rpc.rs"]
pub mod state_rpc;
#[path = "translation_rpc.rs"]
mod translation_rpc;
#[path = "x_rpc.rs"]
mod x_rpc;

pub use venire_social_core::rpc::XService;
pub use x_rpc::{
    ProductionXService, dispatch_for_local as dispatch_x_with_local, new_production_x_service,
};

static RUNTIME: OnceLock<Runtime> = OnceLock::new();
static SERVICE: OnceLock<Result<VendorPixivService, String>> = OnceLock::new();

fn runtime() -> &'static Runtime {
    RUNTIME.get_or_init(|| {
        let workers = std::thread::available_parallelism()
            .map(|n| n.get().clamp(4, 8))
            .unwrap_or(4);
        tokio::runtime::Builder::new_multi_thread()
            .worker_threads(workers)
            .enable_all()
            .build()
            .expect("failed to build ptilo-engine tokio runtime")
    })
}

pub(crate) fn service() -> Result<&'static VendorPixivService, &'static str> {
    SERVICE
        .get_or_init(|| match freya_desktop_storage::active_rust_path()? {
            Some(db) => VendorPixivService::with_db_path(&db).map_err(|err| err.to_string()),
            None => Ok(VendorPixivService::new()),
        })
        .as_ref()
        .map_err(String::as_str)
}

/// Installs the host's writable SQLite path or `freya-init:{...}` spec before the first dispatch.
pub fn initialize_service_at(db_path: &std::path::Path) -> Result<(), String> {
    let resolved = freya_desktop_storage::resolve_android_init_path(db_path)?;
    if SERVICE.get().is_some() {
        return Ok(());
    }
    let mut service = VendorPixivService::with_db_path(&resolved).map_err(|err| err.to_string())?;
    if let Some(private) = freya_desktop_storage::private_database_path(db_path)? {
        service.telegram = crate::telegram::TelegramService::new(&private);
    }
    let _ = SERVICE.set(Ok(service));
    Ok(())
}

/// Typed direct image cache result for zero-JSON FRB fast-path.
#[derive(Debug, Clone)]
pub struct DirectImageCacheEntry {
    pub url: String,
    pub path: String,
    pub size_bytes: u64,
    pub cached: bool,
}

/// Shared synchronous JSON-RPC dispatch entrypoint used by both Flutter FRB worker pool
/// and Ptilo Compose Multiplatform (`ptilo-uniffi` / Gobley / JNA / JNI).
pub fn dispatch_json_string(method: &str, params_raw: &str) -> String {
    serialize_payload(dispatch_payload(method, params_raw))
}

/// Both generated bindings await the same engine runtime. Never expose the general
/// dispatcher through this entry or include request data in diagnostics.
pub async fn dispatch_telegram(method: String, params_json: String) -> String {
    let sending = method == "telegram.messages.send";
    let task = runtime().spawn(async move {
        let Some(operation) = method.strip_prefix("telegram.") else {
            return telegram_error("NOT_FOUND");
        };
        let Ok(params) = serde_json::from_str::<Value>(&params_json) else {
            return telegram_error("INVALID_JSON");
        };
        let Ok(service) = service() else {
            return telegram_error("STORAGE_UNAVAILABLE");
        };
        service
            .telegram
            .dispatch_with_local(operation, &params, Some(&service.local))
            .await
    });
    serialize_payload(task.await.unwrap_or_else(|_| {
        telegram_error(if sending {
            "SEND_RESULT_UNKNOWN"
        } else {
            "TELEGRAM_UNAVAILABLE"
        })
    }))
}

fn telegram_error(code: &str) -> Value {
    json!({"ok":false, "error":{"code":code,"message":"Telegram request failed","retryable":false}})
}

/// Direct zero-JSON async image fetch fast-path for Flutter Discover/Feed high-concurrency scrolling.
pub async fn fetch_image_direct_async(
    url: &str,
    cache_dir: Option<&str>,
) -> Result<DirectImageCacheEntry, String> {
    let started = std::time::Instant::now();
    let service = service().map_err(ToOwned::to_owned)?;
    let dir = cache_dir
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(std::path::PathBuf::from)
        .unwrap_or_else(crate::media_pipeline::MediaPipeline::default_cache_dir);
    let cfg = service.local.load_effective_network_config();
    let res = service
        .media
        .fetch_to_cache(&service.transport, url, &dir, &cfg, false)
        .await;
    let elapsed_ms = started.elapsed().as_millis() as u64;
    match res {
        Ok((target_path, size_bytes, cached)) => {
            if !cached && elapsed_ms >= 1500 {
                crate::diag_log::record(
                    "WARN",
                    "media.direct",
                    format!("slow image fetch ({elapsed_ms}ms, {size_bytes}B): {url}"),
                    Some(elapsed_ms),
                );
            }
            Ok(DirectImageCacheEntry {
                url: url.to_string(),
                path: target_path.to_string_lossy().into_owned(),
                size_bytes,
                cached,
            })
        }
        Err(err) => {
            let msg = err.to_string();
            crate::diag_log::record(
                "ERROR",
                "media.direct",
                format!("image fetch failed ({elapsed_ms}ms): {url} -> {msg}"),
                Some(elapsed_ms),
            );
            Err(msg)
        }
    }
}

/// Direct zero-JSON async batch thumbnail prefetch fast-path for Flutter Discover/Feed scrolling.
pub async fn prefetch_images_direct_async(
    urls: Vec<String>,
    cache_dir: Option<&str>,
    max_count: usize,
) -> Result<usize, String> {
    let service = service().map_err(ToOwned::to_owned)?;
    let dir = cache_dir
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(std::path::PathBuf::from)
        .unwrap_or_else(crate::media_pipeline::MediaPipeline::default_cache_dir);
    let cfg = service.local.load_effective_network_config();
    let scheduled = service.media.spawn_prefetch(
        std::sync::Arc::clone(&service.transport),
        urls,
        dir,
        cfg,
        max_count,
    );
    Ok(scheduled)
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
    if method.starts_with("telegram.") {
        return telegram_error("ASYNC_BINDING_REQUIRED");
    }
    runtime().block_on(dispatch_payload_async(method, params_raw))
}

async fn dispatch_payload_async(method: &str, params_raw: &str) -> Value {
    let started = std::time::Instant::now();
    let skip_log =
        method.starts_with("x.") || method == "system.logs" || method == "system.logs_clear";
    let params: Value = match serde_json::from_str(params_raw) {
        Ok(v) => v,
        Err(e) => {
            let msg = e.to_string();
            if !skip_log {
                crate::diag_log::record(
                    "ERROR",
                    "rpc",
                    format!("{method} invalid json: {msg}"),
                    None,
                );
            }
            return json!({
                "ok": false,
                "error": { "code": "INVALID_JSON", "message": msg, "retryable": false }
            });
        }
    };
    if method.starts_with("x.") {
        return x_rpc::dispatch(method, params).await;
    }
    if method == "translation.translate" {
        return translation_rpc::translate(params).await;
    }
    if let Some(state_res) = state_rpc::handle_state_rpc(method, &params) {
        return state_res;
    }
    let service = match service() {
        Ok(service) => service,
        Err(message) => {
            if !skip_log {
                crate::diag_log::record(
                    "ERROR",
                    "rpc",
                    format!("{method} storage unavailable: {message}"),
                    None,
                );
            }
            return json!({
                "ok": false,
                "error": { "code": "FREYA_STORAGE_UNAVAILABLE", "message": message, "retryable": false }
            });
        }
    };
    let res = service.dispatch_json(method, &params).await;
    let elapsed_ms = started.elapsed().as_millis() as u64;
    match res {
        Ok(value) => {
            if !skip_log {
                if value.get("ok").and_then(Value::as_bool) == Some(false) {
                    let err_msg = value
                        .get("error")
                        .and_then(|e| e.get("message"))
                        .and_then(Value::as_str)
                        .filter(|s| !s.trim().is_empty())
                        .or_else(|| {
                            value
                                .get("data")
                                .and_then(|d| d.get("message").or_else(|| d.get("lastSummary")))
                                .and_then(Value::as_str)
                                .filter(|s| !s.trim().is_empty())
                        })
                        .unwrap_or("rpc returned ok=false");
                    crate::diag_log::record(
                        "ERROR",
                        "rpc",
                        format!("{method} failed ({elapsed_ms}ms): {err_msg}"),
                        Some(elapsed_ms),
                    );
                } else if elapsed_ms >= 1500 {
                    crate::diag_log::record(
                        "WARN",
                        "rpc",
                        format!("{method} slow ({elapsed_ms}ms)"),
                        Some(elapsed_ms),
                    );
                } else {
                    crate::diag_log::record(
                        "INFO",
                        "rpc",
                        format!("{method} ok ({elapsed_ms}ms)"),
                        Some(elapsed_ms),
                    );
                }
            }
            value
        }
        Err(err) => {
            let msg = err.to_string();
            if !skip_log {
                crate::diag_log::record(
                    "ERROR",
                    "rpc",
                    format!("{method} error ({elapsed_ms}ms): {msg}"),
                    Some(elapsed_ms),
                );
            }
            json!({
                "ok": false,
                "error": { "code": "VENDOR_PIXIV_ERROR", "message": msg, "retryable": false }
            })
        }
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
    let units: Vec<u16> = dispatch_cmp_json_string(&method, &params)
        .encode_utf16()
        .collect();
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
