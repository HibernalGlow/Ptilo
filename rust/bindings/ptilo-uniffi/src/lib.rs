use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use std::path::Path;
use std::sync::OnceLock;

use ptilo_contracts::PtiloError;
use ptilo_core::PtiloCoreFacade;
use ptilo_gesture::GestureStroke;

// Link the generated FRB exports into the canonical native library so both
// host bindings share one engine, including the same SQLite writer.
pub use ptilo_frb as flutter_bindings;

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

/// Zero-dependency JNI bridge shared by Ptilo Compose Multiplatform on Desktop JVM and Android.
///
/// Maps to `org.ptilo.core.application.rust.PtiloNativeBridge.nativeDispatchUtf8(ByteArray, ByteArray): ByteArray`.
/// Uses raw UTF-8 `jbyteArray` rather than `jstring` to avoid Modified UTF-8 issues on 4-byte emoji.
/// Standard JNI `JNINativeInterface_` table slots (stable since JDK 1.1 across JVM & Android ART):
/// - 171: `GetArrayLength(JNIEnv*, jarray) -> jsize`
/// - 176: `NewByteArray(JNIEnv*, jsize) -> jbyteArray`
/// - 200: `GetByteArrayRegion(JNIEnv*, jbyteArray, jsize, jsize, jbyte*)`
/// - 208: `SetByteArrayRegion(JNIEnv*, jbyteArray, jsize, jsize, const jbyte*)`
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_org_ptilo_core_application_rust_PtiloNativeBridge_nativeDispatchUtf8(
    env: *mut *const *const std::ffi::c_void,
    _clazz: *mut std::ffi::c_void,
    method_bytes: *mut std::ffi::c_void,
    params_bytes: *mut std::ffi::c_void,
) -> *mut std::ffi::c_void {
    type GetArrayLengthFn = unsafe extern "system" fn(
        *mut *const *const std::ffi::c_void,
        *mut std::ffi::c_void,
    ) -> i32;
    type NewByteArrayFn = unsafe extern "system" fn(
        *mut *const *const std::ffi::c_void,
        i32,
    ) -> *mut std::ffi::c_void;
    type GetByteArrayRegionFn = unsafe extern "system" fn(
        *mut *const *const std::ffi::c_void,
        *mut std::ffi::c_void,
        i32,
        i32,
        *mut i8,
    );
    type SetByteArrayRegionFn = unsafe extern "system" fn(
        *mut *const *const std::ffi::c_void,
        *mut std::ffi::c_void,
        i32,
        i32,
        *const i8,
    );

    if env.is_null() {
        return std::ptr::null_mut();
    }
    let vtable = unsafe { *env };
    if vtable.is_null() {
        return std::ptr::null_mut();
    }

    let get_len: GetArrayLengthFn = unsafe { std::mem::transmute(*vtable.add(171)) };
    let new_byte_array: NewByteArrayFn = unsafe { std::mem::transmute(*vtable.add(176)) };
    let get_region: GetByteArrayRegionFn = unsafe { std::mem::transmute(*vtable.add(200)) };
    let set_region: SetByteArrayRegionFn = unsafe { std::mem::transmute(*vtable.add(208)) };

    let read_utf8 = |arr: *mut std::ffi::c_void, default: &str| -> String {
        if arr.is_null() {
            return default.to_string();
        }
        let len = unsafe { get_len(env, arr) };
        if len <= 0 {
            return default.to_string();
        }
        let mut buf = vec![0u8; len as usize];
        unsafe { get_region(env, arr, 0, len, buf.as_mut_ptr() as *mut i8) };
        String::from_utf8(buf).unwrap_or_else(|_| default.to_string())
    };

    let method = read_utf8(method_bytes, "");
    let params = read_utf8(params_bytes, "{}");
    let response = dispatch_json_string(&method, &params);
    let out_bytes = response.as_bytes();
    let out_len = i32::try_from(out_bytes.len()).unwrap_or(0);
    let out_arr = unsafe { new_byte_array(env, out_len) };
    if !out_arr.is_null() && out_len > 0 {
        unsafe { set_region(env, out_arr, 0, out_len, out_bytes.as_ptr() as *const i8) };
    }
    out_arr
}

#[cfg(target_os = "android")]
mod android_tls;

uniffi::setup_scaffolding!();

#[uniffi::export]
pub fn open_android_database(db_path: String) -> Option<String> {
    ptilo_engine::ffi::initialize_service_at(Path::new(&db_path)).err()
}

#[uniffi::export]
pub fn dispatch(method: String, params_json: String) -> String {
    ptilo_engine::ffi::dispatch_cmp_json_string(&method, &params_json)
}

#[uniffi::export]
pub async fn dispatch_telegram(method: String, params_json: String) -> String {
    ptilo_engine::ffi::dispatch_telegram(method, params_json).await
}

#[uniffi::export]
pub fn state_view_json() -> String {
    ptilo_engine::ffi::state_rpc::state_view_json_string()
}

#[uniffi::export]
pub fn state_dispatch_json(event_json: String) -> String {
    match ptilo_engine::ffi::state_rpc::state_dispatch_json_string(&event_json) {
        Ok(snapshot_json) => format!(r#"{{"ok":true,"data":{snapshot_json}}}"#),
        Err(message) => serde_json::json!({
            "ok": false,
            "error": {
                "code": "STATE_TRANSITION_ERROR",
                "message": message,
                "retryable": false,
            }
        })
        .to_string(),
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
        assert!(!ping.contains("_accountRevision"));
        let cmp_ping = dispatch("system.ping".into(), "{}".into());
        let payload: serde_json::Value = serde_json::from_str(&cmp_ping).expect("CMP ping JSON");
        assert_eq!(payload["engine"], "venire-single-rust");
        assert!(payload["_accountRevision"].is_u64());
        let route = ptilo_uniffi_dispatch_json(
            "search.parse_smart_route".into(),
            r#"{"input":"https://www.pixiv.net/artworks/42"}"#.into(),
        )
        .expect("route");
        assert!(route.contains(r#""kind":"artwork""#));

        let packed = ptilo_uniffi_dispatch_json(
            "layout.pack_widget_slots".into(),
            r#"{"columns":4,"items":[{"id":"me_library","cols":2,"rows":2,"visible":true}]}"#
                .into(),
        )
        .expect("pack");
        assert!(packed.contains(r#""totalRows":2"#));

        let stats = ptilo_uniffi_dispatch_json(
            "stats.compute_overview".into(),
            r#"{"range":"30d","keptCount":4}"#.into(),
        )
        .expect("stats");
        assert!(stats.contains(r#""keptCount":4"#));
    }

    #[test]
    fn crux_state_rpc_and_uniffi_exports_work_end_to_end() {
        let initial: serde_json::Value =
            serde_json::from_str(&state_view_json()).expect("initial view json");
        assert!(initial["revision"].is_u64());

        // Register account via RPC dispatch.
        let reg = ptilo_uniffi_dispatch_json(
            "state.dispatch".into(),
            r#"{"event":{"domain":"account_sync","payload":{"type":"register_account","profile":{"account_id":"m1_user","display_name":"M1","provider":"pixiv"},"activate":true}}}"#.into(),
        )
        .expect("register dispatch");
        let reg_val: serde_json::Value = serde_json::from_str(&reg).unwrap();
        assert_eq!(reg_val["ok"], true);
        assert_eq!(
            reg_val["data"]["snapshot"]["data"]["account_sync"]["active_account_id"],
            "m1_user"
        );

        // Mute Pixiv work 12345 via UniFFI direct export.
        let mute_res = state_dispatch_json(
            r#"{"domain":"library_guard","payload":{"type":"add_muted_pixiv_work","work_id":"12345"}}"#.into(),
        );
        let mute_val: serde_json::Value = serde_json::from_str(&mute_res).unwrap();
        assert_eq!(mute_val["ok"], true);

        // Verify Pixiv vs external isolation via state.is_artwork_muted.
        let pixiv_muted: serde_json::Value = serde_json::from_str(
            &ptilo_uniffi_dispatch_json(
                "state.is_artwork_muted".into(),
                r#"{"source":"pixiv","workId":"12345"}"#.into(),
            )
            .unwrap(),
        )
        .unwrap();
        assert_eq!(pixiv_muted["data"]["muted"], true);

        let gelbooru_muted: serde_json::Value = serde_json::from_str(
            &ptilo_uniffi_dispatch_json(
                "state.is_artwork_muted".into(),
                r#"{"source":"gelbooru","workId":"12345"}"#.into(),
            )
            .unwrap(),
        )
        .unwrap();
        assert_eq!(gelbooru_muted["data"]["muted"], false);
    }
}
