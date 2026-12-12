use std::collections::VecDeque;
use std::sync::{Mutex, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

use serde::Serialize;
use serde_json::{Value, json};

const MAX_LOG_ENTRIES: usize = 400;

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct RustLogEntry {
    pub seq: u64,
    pub timestamp_ms: i64,
    pub level: String,
    pub target: String,
    pub message: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub duration_ms: Option<u64>,
}

#[derive(Default)]
struct DiagLogStore {
    next_seq: u64,
    entries: VecDeque<RustLogEntry>,
    total_rpc: u64,
    total_errors: u64,
    total_warns: u64,
    total_direct_images: u64,
    total_duration_ms: u64,
    timed_samples: u64,
}

static STORE: OnceLock<Mutex<DiagLogStore>> = OnceLock::new();

fn store() -> &'static Mutex<DiagLogStore> {
    STORE.get_or_init(|| Mutex::new(DiagLogStore::default()))
}

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

/// Redacts sensitive credential values before storing or exporting Rust diagnostic logs.
pub fn sanitize_log_text(raw: &str) -> String {
    let mut out = raw.to_string();
    for needle in [
        "access_token=",
        "refresh_token=",
        "accessToken\":\"",
        "refreshToken\":\"",
        "Authorization:",
        "Cookie:",
        "password=",
    ] {
        if let Some(pos) = out.find(needle) {
            let start = pos + needle.len();
            let end = out[start..]
                .find(|c: char| c == '&' || c == '"' || c == '\n' || c == ';' || c == ' ')
                .map(|offset| start + offset)
                .unwrap_or(out.len());
            out.replace_range(start..end, "<redacted>");
        }
    }
    if out.len() > 2000 {
        out.truncate(2000);
        out.push_str("...[truncated]");
    }
    out
}

/// Records an entry into the in-memory Rust diagnostic ring buffer (works in release builds).
pub fn record(level: &str, target: &str, message: impl AsRef<str>, duration_ms: Option<u64>) {
    let Ok(mut guard) = store().lock() else {
        return;
    };
    guard.next_seq = guard.next_seq.saturating_add(1);
    let seq = guard.next_seq;
    let norm_level = level.trim().to_ascii_uppercase();
    match norm_level.as_str() {
        "ERROR" => guard.total_errors = guard.total_errors.saturating_add(1),
        "WARN" => guard.total_warns = guard.total_warns.saturating_add(1),
        _ => {}
    }
    if target == "rpc" {
        guard.total_rpc = guard.total_rpc.saturating_add(1);
    } else if target == "media.direct" {
        guard.total_direct_images = guard.total_direct_images.saturating_add(1);
    }
    if let Some(ms) = duration_ms {
        guard.total_duration_ms = guard.total_duration_ms.saturating_add(ms);
        guard.timed_samples = guard.timed_samples.saturating_add(1);
    }
    if guard.entries.len() >= MAX_LOG_ENTRIES {
        guard.entries.pop_front();
    }
    guard.entries.push_back(RustLogEntry {
        seq,
        timestamp_ms: now_ms(),
        level: norm_level,
        target: target.to_string(),
        message: sanitize_log_text(message.as_ref()),
        duration_ms,
    });
}

/// Returns recent Rust logs + counters as JSON for `system.logs`.
pub fn query_logs_json(params: &Value) -> Value {
    let limit = params
        .get("limit")
        .and_then(Value::as_u64)
        .unwrap_or(200)
        .clamp(1, MAX_LOG_ENTRIES as u64) as usize;
    let level_filter = params
        .get("level")
        .and_then(Value::as_str)
        .unwrap_or("ALL")
        .trim()
        .to_ascii_uppercase();
    let query = params
        .get("query")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .to_ascii_lowercase();

    let Ok(guard) = store().lock() else {
        return json!({ "ok": true, "data": { "entries": [], "stats": {} } });
    };

    let filtered: Vec<RustLogEntry> = guard
        .entries
        .iter()
        .rev()
        .filter(|e| level_filter == "ALL" || level_filter.is_empty() || e.level == level_filter)
        .filter(|e| {
            query.is_empty()
                || e.message.to_ascii_lowercase().contains(&query)
                || e.target.to_ascii_lowercase().contains(&query)
        })
        .take(limit)
        .cloned()
        .collect::<Vec<_>>()
        .into_iter()
        .rev()
        .collect();

    let avg_ms = if guard.timed_samples > 0 {
        guard.total_duration_ms / guard.timed_samples
    } else {
        0
    };

    json!({
        "ok": true,
        "data": {
            "entries": filtered,
            "stats": {
                "bufferedCount": guard.entries.len(),
                "capacity": MAX_LOG_ENTRIES,
                "totalRpc": guard.total_rpc,
                "totalDirectImages": guard.total_direct_images,
                "totalErrors": guard.total_errors,
                "totalWarns": guard.total_warns,
                "avgDurationMs": avg_ms,
            }
        }
    })
}

/// Clears all buffered Rust diagnostic logs (`system.logs_clear`).
pub fn clear_logs_json() -> Value {
    if let Ok(mut guard) = store().lock() {
        guard.entries.clear();
    }
    json!({
        "ok": true,
        "data": { "cleared": true }
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn redacts_tokens_and_queries_ring_buffer() {
        let sanitized = sanitize_log_text("failed access_token=secret123&foo=bar");
        assert!(sanitized.contains("access_token=<redacted>&foo=bar"));
        assert!(!sanitized.contains("secret123"));

        record(
            "ERROR",
            "rpc",
            "bookmark.add failed: 400 Bad Request",
            Some(120),
        );
        let res = query_logs_json(&json!({ "limit": 50, "level": "ERROR" }));
        assert_eq!(res["ok"], true);
        let entries = res["data"]["entries"].as_array().expect("entries");
        assert!(entries.iter().any(|e| {
            e["message"]
                .as_str()
                .unwrap_or("")
                .contains("bookmark.add failed")
        }));
    }
}
