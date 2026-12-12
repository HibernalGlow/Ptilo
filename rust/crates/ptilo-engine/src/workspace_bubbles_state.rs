//! Workspace bubble persistence (ADR-0002 `workspace_bubbles_state`).
//! Per-account snapshot in `ptilo_kv_blob` with primary/backup recovery.

use std::collections::HashSet;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Map, Value, json};

pub const BUBBLE_STATE_METHODS: &[&str] = &["bubbles.load", "bubbles.save", "bubbles.clear"];
pub const MAX_PERSISTED_BUBBLES: usize = 32;
const NS_PRIMARY: &str = "workspace_bubbles_state";
const NS_BACKUP: &str = "workspace_bubbles_state_backup";
const KINDS: &[&str] = &["artist", "novel", "novelSeries", "manga", "specialPanel"];
const RUNTIME_FIELDS: &[&str] = &["dormant", "backgroundLoading"];

fn sql_err(e: rusqlite::Error) -> PtiloError {
    PtiloError::Internal {
        message: e.to_string(),
    }
}

fn get_blob(conn: &Connection, ns: &str, key: &str) -> Result<Option<String>, PtiloError> {
    conn.query_row(
        "SELECT value FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
        params![ns, key],
        |r| r.get(0),
    )
    .optional()
    .map_err(sql_err)
}

fn upsert_blob(
    conn: &Connection,
    ns: &str,
    key: &str,
    val: &str,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES (?1,?2,?3,?4);",
        params![ns, key, val, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn parse_obj(raw: Option<String>) -> Option<Map<String, Value>> {
    match raw.and_then(|s| serde_json::from_str::<Value>(&s).ok()) {
        Some(Value::Object(m)) => Some(m),
        _ => None,
    }
}

/// Normalizes a bubble snapshot: drops runtime fields, invalid/duplicate entries,
/// caps by most-recent `lastUsedAt`, and repairs dangling selection/focus refs.
pub fn sanitize(raw: &Value) -> Value {
    let mut seen = HashSet::new();
    let mut items: Vec<Value> = raw
        .get("workspaces")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default()
        .into_iter()
        .filter_map(|w| {
            let mut o = w.as_object()?.clone();
            let id = o.get("workspaceId")?.as_str()?.trim().to_string();
            let kind = o.get("kind")?.as_str()?;
            if id.is_empty() || !KINDS.contains(&kind) || !seen.insert(id) {
                return None;
            }
            for f in RUNTIME_FIELDS {
                o.remove(*f);
            }
            Some(Value::Object(o))
        })
        .collect();
    if items.len() > MAX_PERSISTED_BUBBLES {
        let mut ranked: Vec<(usize, i64)> = items
            .iter()
            .enumerate()
            .map(|(i, w)| (i, w.get("lastUsedAt").and_then(Value::as_i64).unwrap_or(0)))
            .collect();
        ranked.sort_by(|a, b| b.1.cmp(&a.1));
        let keep: HashSet<usize> = ranked
            .into_iter()
            .take(MAX_PERSISTED_BUBBLES)
            .map(|x| x.0)
            .collect();
        items = items
            .into_iter()
            .enumerate()
            .filter(|(i, _)| keep.contains(i))
            .map(|x| x.1)
            .collect();
    }
    let ids: HashSet<String> = items
        .iter()
        .filter_map(|w| w["workspaceId"].as_str().map(ToOwned::to_owned))
        .collect();
    let selected = raw
        .get("selectedWorkspaceId")
        .and_then(Value::as_str)
        .filter(|s| ids.contains(*s))
        .map_or(Value::Null, |s| json!(s));
    let focus: Vec<Value> = raw
        .get("focusStack")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter(|v| v.as_str().is_some_and(|s| ids.contains(s)))
                .cloned()
                .collect()
        })
        .unwrap_or_default();
    let mut out = Map::new();
    if let Some(extra) = raw.as_object() {
        for (k, v) in extra {
            if !matches!(
                k.as_str(),
                "workspaces" | "selectedWorkspaceId" | "focusStack"
            ) {
                out.insert(k.clone(), v.clone());
            }
        }
    }
    out.insert("workspaces".into(), Value::Array(items));
    out.insert("selectedWorkspaceId".into(), selected);
    out.insert("focusStack".into(), Value::Array(focus));
    Value::Object(out)
}

pub fn try_dispatch_bubble_state(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    if !BUBBLE_STATE_METHODS.contains(&method) {
        return Ok(None);
    }
    let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
    let key = aid.to_string();
    let out = match method {
        "bubbles.load" => {
            let primary = get_blob(conn, NS_PRIMARY, &key)?;
            let had_primary = primary.is_some();
            let (state, recovered) = match parse_obj(primary) {
                Some(m) => (Some(sanitize(&Value::Object(m))), false),
                None => match parse_obj(get_blob(conn, NS_BACKUP, &key)?) {
                    Some(m) => (Some(sanitize(&Value::Object(m))), had_primary),
                    None => (None, false),
                },
            };
            json!({ "accountId": aid, "state": state, "recoveredFromBackup": recovered })
        }
        "bubbles.save" => {
            let raw = params
                .get("state")
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing state".into(),
                })?;
            if !raw.is_object() {
                return Err(PtiloError::InvalidArgument {
                    message: "state must be an object".into(),
                });
            }
            let clean = sanitize(raw);
            if let Some(prev) = get_blob(conn, NS_PRIMARY, &key)?
                && serde_json::from_str::<Value>(&prev).is_ok()
            {
                upsert_blob(conn, NS_BACKUP, &key, &prev, now_ms)?;
            }
            upsert_blob(conn, NS_PRIMARY, &key, &clean.to_string(), now_ms)?;
            let count = clean["workspaces"].as_array().map_or(0, Vec::len);
            json!({ "accountId": aid, "saved": true, "count": count, "state": clean })
        }
        "bubbles.clear" => {
            let n = conn
                .execute(
                    "DELETE FROM ptilo_kv_blob WHERE namespace IN (?1, ?2) AND key = ?3;",
                    params![NS_PRIMARY, NS_BACKUP, key],
                )
                .map_err(sql_err)?;
            json!({ "accountId": aid, "cleared": n > 0 })
        }
        _ => unreachable!(),
    };
    Ok(Some(json!({ "ok": true, "data": out })))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn mem_conn() -> Connection {
        let c = Connection::open_in_memory().unwrap();
        c.execute_batch(
            "CREATE TABLE ptilo_kv_blob (namespace TEXT NOT NULL, key TEXT NOT NULL, value TEXT NOT NULL, updatedAt INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(namespace, key));",
        )
        .unwrap();
        c
    }

    fn call(c: &Connection, m: &str, p: Value) -> Value {
        try_dispatch_bubble_state(c, m, &p, 1000).unwrap().unwrap()["data"].clone()
    }

    #[test]
    fn save_strips_runtime_fields_and_invalid_entries() {
        let c = mem_conn();
        let d = call(
            &c,
            "bubbles.save",
            json!({"accountId":1,"state":{
            "selectedWorkspaceId":"artist:1",
            "focusStack":["artist:1","gone"],
            "workspaces":[
                {"workspaceId":"artist:1","kind":"artist","dormant":true,"backgroundLoading":true,"localDetailStack":["401"]},
                {"workspaceId":"artist:1","kind":"artist"},
                {"workspaceId":"","kind":"artist"},
                {"workspaceId":"x","kind":"bogus"}
            ]}}),
        );
        assert_eq!(d["count"], json!(1));
        let w = &d["state"]["workspaces"][0];
        assert!(w.get("dormant").is_none() && w.get("backgroundLoading").is_none());
        assert_eq!(w["localDetailStack"], json!(["401"]));
        assert_eq!(d["state"]["focusStack"], json!(["artist:1"]));
    }

    #[test]
    fn dangling_selection_is_cleared_and_cap_keeps_recent() {
        let ws: Vec<Value> = (0..40)
            .map(
                |i| json!({"workspaceId": format!("artist:{i}"), "kind":"artist", "lastUsedAt": i}),
            )
            .collect();
        let s = sanitize(&json!({"workspaces": ws, "selectedWorkspaceId": "artist:0"}));
        assert_eq!(
            s["workspaces"].as_array().unwrap().len(),
            MAX_PERSISTED_BUBBLES
        );
        assert!(s["selectedWorkspaceId"].is_null());
        assert_eq!(s["workspaces"][0]["workspaceId"], json!("artist:8"));
    }

    #[test]
    fn load_recovers_from_backup_and_isolates_accounts() {
        let c = mem_conn();
        call(
            &c,
            "bubbles.save",
            json!({"accountId":2,"state":{"workspaces":[{"workspaceId":"novel:9","kind":"novel"}]}}),
        );
        call(
            &c,
            "bubbles.save",
            json!({"accountId":2,"state":{"workspaces":[]}}),
        );
        upsert_blob(&c, NS_PRIMARY, "2", "{corrupt", 1).unwrap();
        let d = call(&c, "bubbles.load", json!({"accountId":2}));
        assert_eq!(d["recoveredFromBackup"], json!(true));
        // Backup holds the snapshot preceding the last save.
        assert_eq!(d["state"]["workspaces"][0]["workspaceId"], json!("novel:9"));
        let other = call(&c, "bubbles.load", json!({"accountId":3}));
        assert!(other["state"].is_null());
    }

    #[test]
    fn clear_removes_both_copies() {
        let c = mem_conn();
        call(
            &c,
            "bubbles.save",
            json!({"accountId":4,"state":{"workspaces":[]}}),
        );
        call(
            &c,
            "bubbles.save",
            json!({"accountId":4,"state":{"workspaces":[]}}),
        );
        assert_eq!(
            call(&c, "bubbles.clear", json!({"accountId":4}))["cleared"],
            json!(true)
        );
        assert!(call(&c, "bubbles.load", json!({"accountId":4}))["state"].is_null());
    }
}
