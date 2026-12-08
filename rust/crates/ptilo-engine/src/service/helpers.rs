//! Shared helpers for `VendorPixivService` dispatch (split out of service.rs
//! to keep it under the 1000-line limit; behaviour unchanged).

use std::time::{SystemTime, UNIX_EPOCH};

use pixiv_client::{ApiResponse, PixivError};
use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

pub(crate) fn current_unix_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub(crate) fn unwrap_api_data<T>(resp: ApiResponse<T>, ctx: &str) -> Result<T, PtiloError> {
    resp.data.ok_or_else(|| PtiloError::Internal {
        message: format!("unexpected pixiv response payload for {ctx}"),
    })
}

pub(crate) fn envelope(data: Value) -> Value {
    json!({
        "ok": true,
        "data": data,
    })
}

pub(crate) fn required_str<'a>(params: &'a Value, key: &str) -> Result<&'a str, PtiloError> {
    params
        .get(key)
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing required string parameter: {key}"),
        })
}

pub(crate) fn required_u64(params: &Value, key: &str) -> Result<u64, PtiloError> {
    params
        .get(key)
        .and_then(Value::as_u64)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing required integer parameter: {key}"),
        })
}

pub(crate) fn map_pixiv_error(err: PixivError) -> PtiloError {
    if err.is_auth_error() {
        return PtiloError::Internal {
            message: format!("AUTH_REQUIRED: {err}"),
        };
    }
    PtiloError::Internal {
        message: format!("PIXIV_NETWORK_ERROR: {err}"),
    }
}
