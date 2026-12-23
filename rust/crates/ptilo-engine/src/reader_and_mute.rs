use std::collections::HashSet;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

/// All 8 independent browsing contexts for mute filtering (aligned with Ptilo `fa5096a28`).
pub const BROWSING_CONTEXTS: &[(&str, bool)] = &[
    ("discover", true),
    ("following", true),
    ("search", true),
    ("localRanking", true),
    ("quickReview", true),
    ("related", true),
    ("artistWorks", false),
    ("library", false),
];

/// Framework-agnostic desktop wheel inertia absorption & asymmetric cooldown state machine
/// (aligned with Ptilo `4bc8da324` `ComicWheelPageStepper` & Rossi `reader_input_controller`).
#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct WheelStepperState {
    pub last_event_ms: i64,
    pub last_trigger_ms: i64,
    pub last_direction: i8,
    pub last_abs_delta: f64,
    pub absorbing_inertia: bool,
    pub accumulated_delta: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WheelStepperConfig {
    pub trigger_threshold: f64,
    pub gesture_gap_ms: i64,
    pub forward_cooldown_ms: i64,
    pub reverse_cooldown_ms: i64,
    pub impulse_ratio: f64,
    pub min_impulse_delta: f64,
}

impl Default for WheelStepperConfig {
    fn default() -> Self {
        Self {
            trigger_threshold: 28.0,
            gesture_gap_ms: 90,
            forward_cooldown_ms: 280,
            reverse_cooldown_ms: 120,
            impulse_ratio: 1.5,
            min_impulse_delta: 12.0,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WheelStepOutput {
    /// `-1` = previous page, `0` = no page turn, `+1` = next page
    pub step: i8,
    pub reason: &'static str,
    pub next_state: WheelStepperState,
}

/// Pure, deterministic wheel step transition. Zero UI framework dependency.
pub fn step_wheel_inertia(
    state: &WheelStepperState,
    delta: f64,
    now_ms: i64,
    cfg: &WheelStepperConfig,
) -> WheelStepOutput {
    let mut next = state.clone();
    let abs_delta = delta.abs();
    if abs_delta < 0.001 {
        return WheelStepOutput {
            step: 0,
            reason: "zero_delta",
            next_state: next,
        };
    }

    let dir: i8 = if delta > 0.0 { 1 } else { -1 };
    let gap_ms = if next.last_event_ms > 0 {
        now_ms.saturating_sub(next.last_event_ms)
    } else {
        i64::MAX
    };

    // Release inertia absorption after a clean gesture pause.
    if gap_ms >= cfg.gesture_gap_ms {
        next.absorbing_inertia = false;
        next.accumulated_delta = 0.0;
    }

    // Reverse direction always breaks inertia absorption for snappy backtrack.
    let is_reverse = next.last_direction != 0 && dir != next.last_direction;
    if is_reverse {
        next.absorbing_inertia = false;
        next.accumulated_delta = 0.0;
    }

    // While absorbing inertia in the same direction, require a clear new impulse spike.
    if next.absorbing_inertia {
        let is_new_impulse = abs_delta > next.last_abs_delta * cfg.impulse_ratio
            && abs_delta >= cfg.min_impulse_delta;
        next.last_event_ms = now_ms;
        next.last_abs_delta = abs_delta;
        if !is_new_impulse {
            return WheelStepOutput {
                step: 0,
                reason: "inertia_absorbed",
                next_state: next,
            };
        }
        next.absorbing_inertia = false;
        next.accumulated_delta = 0.0;
    }

    let cooldown = if is_reverse {
        cfg.reverse_cooldown_ms
    } else {
        cfg.forward_cooldown_ms
    };
    let since_trigger = if next.last_trigger_ms > 0 {
        now_ms.saturating_sub(next.last_trigger_ms)
    } else {
        i64::MAX
    };

    next.last_event_ms = now_ms;
    next.last_abs_delta = abs_delta;
    next.accumulated_delta += delta;

    if since_trigger < cooldown {
        return WheelStepOutput {
            step: 0,
            reason: "cooldown",
            next_state: next,
        };
    }

    if next.accumulated_delta.abs() >= cfg.trigger_threshold {
        let step_dir: i8 = if next.accumulated_delta > 0.0 { 1 } else { -1 };
        next.last_trigger_ms = now_ms;
        next.last_direction = step_dir;
        next.accumulated_delta = 0.0;
        next.absorbing_inertia = true;
        return WheelStepOutput {
            step: step_dir,
            reason: if is_reverse { "reverse_turn" } else { "turn" },
            next_state: next,
        };
    }

    WheelStepOutput {
        step: 0,
        reason: "accumulating",
        next_state: next,
    }
}

pub fn try_dispatch_reader_and_mute(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "reader.wheel.step" => {
            let state: WheelStepperState = params
                .get("state")
                .cloned()
                .map(serde_json::from_value)
                .transpose()
                .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid wheel state: {e}"),
                })?
                .unwrap_or_default();
            let cfg: WheelStepperConfig = params
                .get("config")
                .cloned()
                .map(serde_json::from_value)
                .transpose()
                .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("invalid wheel config: {e}"),
                })?
                .unwrap_or_default();
            let delta = params.get("delta").and_then(Value::as_f64).unwrap_or(0.0);
            let ts = params
                .get("nowMs")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            let output = step_wheel_inertia(&state, delta, ts, &cfg);
            let data = serde_json::to_value(output).map_err(|e| PtiloError::Internal {
                message: e.to_string(),
            })?;
            json!({ "ok": true, "data": data })
        }
        "mute.context.get" => {
            let settings = load_browsing_mute_settings(conn)?;
            json!({ "ok": true, "data": settings })
        }
        "mute.context.set" => {
            if let Some(enabled) = params.get("enabled").and_then(Value::as_bool) {
                upsert_kv(
                    conn,
                    "mute.browsing.enabled",
                    if enabled { "true" } else { "false" },
                    now_ms,
                )?;
            }
            if let Some(ctx) = params.get("context").and_then(Value::as_str)
                && let Some(enabled) = params.get("contextEnabled").and_then(Value::as_bool)
            {
                let key = format!("mute.browsing.context.{ctx}");
                upsert_kv(conn, &key, if enabled { "true" } else { "false" }, now_ms)?;
            }
            if let Some(map) = params.get("contexts").and_then(Value::as_object) {
                for (ctx, val) in map {
                    if let Some(b) = val.as_bool() {
                        let key = format!("mute.browsing.context.{ctx}");
                        upsert_kv(conn, &key, if b { "true" } else { "false" }, now_ms)?;
                    }
                }
            }
            let settings = load_browsing_mute_settings(conn)?;
            json!({ "ok": true, "data": settings })
        }
        "mute.filter_works" => {
            let context = params
                .get("context")
                .and_then(Value::as_str)
                .unwrap_or("discover");
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let active = is_context_mute_enabled(conn, context)?;
            if !active {
                return Ok(Some(json!({
                    "ok": true,
                    "data": {
                        "context": context,
                        "contextEnabled": false,
                        "hiddenCount": 0,
                        "items": items,
                    }
                })));
            }
            let (muted_tags, muted_users, muted_works) = load_mute_sets(conn)?;
            let pixiv_allow =
                crate::tag_allowlist_and_conflict::load_allow_rules(conn, Some("pixiv"))?;
            let mut by_source = std::collections::HashMap::new();
            let mut allow_by_source = std::collections::HashMap::new();
            let empty_ids = HashSet::new();
            let mut kept = Vec::with_capacity(items.len());
            let mut hidden = 0usize;
            for item in items {
                let source = item["sourceId"].as_str().unwrap_or("pixiv");
                let muted = if source.is_empty() || source == "pixiv" {
                    is_work_muted(&item, &muted_tags, &pixiv_allow, &muted_users, &muted_works)
                } else {
                    let tags = match by_source.entry(source.to_owned()) {
                        std::collections::hash_map::Entry::Occupied(e) => e.into_mut(),
                        std::collections::hash_map::Entry::Vacant(e) => e.insert(
                            crate::search_presets_and_ranking::site_tags::load(
                                conn, source, "muted",
                            )?
                            .into_iter()
                            .map(|s| s.to_lowercase())
                            .collect(),
                        ),
                    };
                    let allow = match allow_by_source.entry(source.to_owned()) {
                        std::collections::hash_map::Entry::Occupied(e) => e.into_mut(),
                        std::collections::hash_map::Entry::Vacant(e) => e.insert(
                            crate::tag_allowlist_and_conflict::load_allow_rules(
                                conn,
                                Some(source),
                            )?,
                        ),
                    };
                    is_work_muted(&item, tags, allow, &empty_ids, &empty_ids)
                };
                if muted {
                    hidden += 1;
                } else {
                    kept.push(item);
                }
            }
            json!({
                "ok": true,
                "data": {
                    "context": context,
                    "contextEnabled": true,
                    "hiddenCount": hidden,
                    "items": kept,
                }
            })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn load_browsing_mute_settings(conn: &Connection) -> Result<Value, PtiloError> {
    let global_enabled = get_kv_bool(conn, "mute.browsing.enabled", true)?;
    let mut contexts = serde_json::Map::new();
    for &(ctx, default_on) in BROWSING_CONTEXTS {
        let key = format!("mute.browsing.context.{ctx}");
        let on = get_kv_bool(conn, &key, default_on)?;
        contexts.insert(ctx.to_string(), Value::Bool(on));
    }
    Ok(json!({
        "enabled": global_enabled,
        "contexts": Value::Object(contexts),
    }))
}

fn is_context_mute_enabled(conn: &Connection, context: &str) -> Result<bool, PtiloError> {
    if !get_kv_bool(conn, "mute.browsing.enabled", true)? {
        return Ok(false);
    }
    let default_on = BROWSING_CONTEXTS
        .iter()
        .find(|(name, _)| *name == context)
        .map(|(_, d)| *d)
        .unwrap_or(true);
    let key = format!("mute.browsing.context.{context}");
    get_kv_bool(conn, &key, default_on)
}

fn load_mute_sets(
    conn: &Connection,
) -> Result<(HashSet<String>, HashSet<i64>, HashSet<i64>), PtiloError> {
    let mut tags = HashSet::new();
    let mut stmt = conn
        .prepare("SELECT tagName FROM ptilo_muted_tags;")
        .map_err(sql_err)?;
    for row in stmt
        .query_map([], |r| r.get::<_, String>(0))
        .map_err(sql_err)?
    {
        if let Ok(t) = row {
            tags.insert(t.trim().to_lowercase());
        }
    }

    let mut users = HashSet::new();
    let mut u_stmt = conn
        .prepare("SELECT userId FROM ptilo_muted_users;")
        .map_err(sql_err)?;
    for row in u_stmt
        .query_map([], |r| r.get::<_, i64>(0))
        .map_err(sql_err)?
    {
        if let Ok(id) = row {
            users.insert(id);
        }
    }

    let mut works = HashSet::new();
    let mut w_stmt = conn
        .prepare("SELECT workId FROM ptilo_muted_works;")
        .map_err(sql_err)?;
    for row in w_stmt
        .query_map([], |r| r.get::<_, i64>(0))
        .map_err(sql_err)?
    {
        if let Ok(id) = row {
            works.insert(id);
        }
    }

    Ok((tags, users, works))
}

fn is_work_muted(
    item: &Value,
    muted_tags: &HashSet<String>,
    allow_rules: &[crate::tag_allowlist_and_conflict::TagRule],
    muted_users: &HashSet<i64>,
    muted_works: &HashSet<i64>,
) -> bool {
    let work_id = item.get("id").and_then(|v| {
        v.as_i64()
            .or_else(|| v.as_str().and_then(|s| s.parse().ok()))
    });
    if let Some(wid) = work_id
        && muted_works.contains(&wid)
    {
        return true;
    }

    let author_id = item
        .get("authorId")
        .or_else(|| item.get("userId"))
        .and_then(|v| {
            v.as_i64()
                .or_else(|| v.as_str().and_then(|s| s.parse().ok()))
        });
    if let Some(uid) = author_id
        && muted_users.contains(&uid)
    {
        return true;
    }

    if !allow_rules.is_empty() {
        let raw_tags = crate::tag_allowlist_and_conflict::extract_item_raw_tags(item);
        if crate::tag_allowlist_and_conflict::matches_any_allow_rule(&raw_tags, allow_rules) {
            return false;
        }
    }

    if !muted_tags.is_empty()
        && let Some(tags) = item.get("tags").and_then(Value::as_array)
    {
        for tag in tags {
            if let Some(s) = tag.as_str()
                && muted_tags.contains(&s.trim().to_lowercase())
            {
                return true;
            }
            if let Some(obj) = tag.as_object() {
                for field in ["name", "translatedName"] {
                    if let Some(s) = obj.get(field).and_then(Value::as_str)
                        && muted_tags.contains(&s.trim().to_lowercase())
                    {
                        return true;
                    }
                }
            }
        }
    }
    false
}

fn get_kv_bool(conn: &Connection, key: &str, default_val: bool) -> Result<bool, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![key],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(match raw.as_deref() {
        Some("true") | Some("1") => true,
        Some("false") | Some("0") => false,
        _ => default_val,
    })
}

fn upsert_kv(conn: &Connection, key: &str, value: &str, now_ms: i64) -> Result<(), PtiloError> {
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
        params![key, value, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
