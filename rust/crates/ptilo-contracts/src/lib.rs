use serde::{Deserialize, Serialize};
use serde_json::Value;
use thiserror::Error;

/// Shared error taxonomy across Kotlin (Gobley/UniFFI) and Flutter (FRB) bindings.
#[derive(Debug, Error, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(tag = "code", rename_all = "snake_case")]
pub enum PtiloError {
    #[error("invalid argument: {message}")]
    InvalidArgument { message: String },

    #[error("not found: {message}")]
    NotFound { message: String },

    #[error("task cancelled: {task_id}")]
    Cancelled { task_id: String },

    #[error("storage error: {message}")]
    Storage { message: String },

    #[error("single-writer lock conflict: {message}")]
    WriteAuthorityConflict { message: String },

    #[error("internal error: {message}")]
    Internal { message: String },
}

/// Request frame aligned with ADR-0014 v1.1 single-channel bridge protocol.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BridgeRequest {
    pub id: String,
    pub method: String,
    #[serde(default)]
    pub params: Value,
}

/// Response frame aligned with ADR-0014 v1.1 (defaults `frame_type` to `"response"`).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BridgeResponse {
    #[serde(rename = "type", default = "default_response_type")]
    pub frame_type: String,
    pub id: String,
    pub ok: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub result: Option<Value>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub error: Option<PtiloError>,
}

fn default_response_type() -> String {
    "response".to_string()
}

/// Server-pushed event frame aligned with ADR-0014 v1.1.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BridgeEvent {
    #[serde(rename = "type", default = "default_event_type")]
    pub frame_type: String,
    pub seq: u64,
    pub topic: String,
    #[serde(rename = "timestampMs")]
    pub timestamp_ms: i64,
    pub payload: Value,
}

fn default_event_type() -> String {
    "event".to_string()
}

impl BridgeEvent {
    pub fn new(seq: u64, topic: impl Into<String>, timestamp_ms: i64, payload: Value) -> Self {
        Self {
            frame_type: default_event_type(),
            seq,
            topic: topic.into(),
            timestamp_ms,
            payload,
        }
    }
}

/// Standard ADR-0014 event topic constants.
pub mod topics {
    pub const DOWNLOAD_PROGRESS: &str = "download.progress";
    pub const BOOKMARK_CHANGED: &str = "bookmark.changed";
    pub const KEEP_CHANGED: &str = "keep.changed";
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum TaskStatus {
    Queued,
    Running,
    Paused,
    Completed,
    Failed,
    Cancelled,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadProgressPayload {
    pub task_id: String,
    pub work_id: String,
    pub title: String,
    pub status: TaskStatus,
    pub progress: f32,
    pub downloaded_bytes: u64,
    pub total_bytes: u64,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub output_path: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub error: Option<String>,
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn bridge_event_serializes_v1_1_shape() {
        let ev = BridgeEvent::new(
            42,
            topics::DOWNLOAD_PROGRESS,
            1_764_920_000_123,
            json!({ "taskId": "t1", "progress": 0.5 }),
        );
        let raw = serde_json::to_value(&ev).expect("serialize event");
        assert_eq!(raw["type"], "event");
        assert_eq!(raw["seq"], 42);
        assert_eq!(raw["topic"], "download.progress");
        assert_eq!(raw["timestampMs"], 1_764_920_000_123i64);
    }

    #[test]
    fn legacy_bridge_response_without_type_still_deserializes() {
        let raw = r#"{"id":"req-1","ok":true,"result":{"pong":true}}"#;
        let resp: BridgeResponse = serde_json::from_str(raw).expect("deserialize legacy");
        assert_eq!(resp.frame_type, "response");
        assert!(resp.ok);
    }
}
