use std::collections::{BTreeMap, HashSet};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Map, Value, json};

use crate::local_extended::{load_account_profile, load_active_account, save_account_full};

const UNKNOWN_FIELDS_KEY: &str = "__unknown_settings__";

const KNOWN_GROUPS: &[&str] = &[
    "appearance",
    "cards",
    "browsing",
    "navigation",
    "network",
    "download",
    "cloudSync",
    "novelReader",
    "bookmark",
    "pulseHub",
    "ptiloExtensions",
    "ui",
    "search",
    "quickReview",
    "reader",
    "mirrorFilter",
    "detail",
    "contextMenu",
    "danmaku",
];

#[derive(Debug, Clone, Default)]
pub struct SettingsImportReport {
    pub imported_count: usize,
    pub stripped_sensitive_count: usize,
    pub preserved_unknown_count: usize,
    pub restored_accounts: usize,
}

pub fn is_sensitive_key(key: &str) -> bool {
    let lower = key.to_ascii_lowercase();
    lower.contains("token")
        || lower.contains("password")
        || lower.contains("secret")
        || lower.contains("cookie")
}

/// Clamps numeric setting values to safe domain bounds (matching ShaftSettingsCompat,
/// PulseHubSettingsCompat, and WidgetBoardSettingsCodec).
pub fn clamp_setting_value(dotted_key: &str, raw: &str) -> String {
    if let Some(v) = crate::settings_detail_media::clamp_detail_media_value(dotted_key, raw) {
        return v;
    }
    let trimmed = raw.trim();
    match dotted_key {
        "cards.detailSidebarWidthDp" | "ptiloExtensions.detailSidebarWidthDp" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(280, 820).to_string();
            }
        }
        "download.maxConcurrentDownloads" | "download.concurrent" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(1, 16).to_string();
            }
        }
        "network.imageReadTimeoutSeconds" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(5, 120).to_string();
            }
        }
        "cloudSync.syncIntervalMinutes" | "cloudSync.intervalMinutes" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(15, 360).to_string();
            }
        }
        "browsing.aiBlockStrength" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(0, 3).to_string();
            }
        }
        "cards.thumbnailSizeDp" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(24, 96).to_string();
            }
        }
        "cards.maxVisibleThumbnails" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(3, 20).to_string();
            }
        }
        "pulseHub.maxItems" | "navigation.pulseHubMaxItems" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(1, 20).to_string();
            }
        }
        "pulseHub.refreshMinutes" | "navigation.pulseHubRefreshMinutes" => {
            if let Ok(v) = trimmed.parse::<i64>() {
                return v.clamp(5, 1440).to_string();
            }
        }
        "search.collectionConditions" | "ptiloExtensions.presetCollectionConditions" => {
            if let Some(canonical) = canonicalize_collection_conditions_str(trimmed) {
                return canonical;
            }
        }
        _ => {}
    }
    raw.to_string()
}

pub(crate) fn canonicalize_collection_conditions_value(v: &Value) -> Option<Value> {
    let parsed_owned;
    let obj = match v {
        Value::Object(m) => m,
        Value::String(s) => {
            let trimmed = s.trim();
            if trimmed.is_empty() {
                return None;
            }
            parsed_owned = serde_json::from_str::<Value>(trimmed).ok()?;
            parsed_owned.as_object()?
        }
        _ => return None,
    };
    Some(json!({
        "wifiOnly": obj.get("wifiOnly").and_then(Value::as_bool).unwrap_or(false),
        "charging": obj.get("charging").and_then(Value::as_bool).unwrap_or(false),
        "batteryNotLow": obj.get("batteryNotLow").and_then(Value::as_bool).unwrap_or(true),
        "deviceIdle": obj.get("deviceIdle").and_then(Value::as_bool).unwrap_or(false),
    }))
}

pub(crate) fn canonicalize_collection_conditions_str(raw: &str) -> Option<String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    let val: Value = serde_json::from_str(trimmed).ok()?;
    let canonical = canonicalize_collection_conditions_value(&val)?;
    serde_json::to_string(&canonical).ok()
}

/// Converts a Shaft legacy numeric or string imageHostMode into canonical enum name.
fn normalize_image_host_mode(v: &Value) -> String {
    if let Some(n) = v.as_i64() {
        return match n {
            1 => "PIXIV_CAT",
            2 => "PIXIV_RE",
            3 => "PIXIV_NL",
            4 => "CUSTOM",
            _ => "PIXIV",
        }
        .to_string();
    }
    if let Some(s) = v.as_str() {
        let up = s.trim().to_ascii_uppercase();
        return match up.as_str() {
            "0" | "PIXIV" => "PIXIV",
            "1" | "PIXIV_CAT" => "PIXIV_CAT",
            "2" | "PIXIV_RE" => "PIXIV_RE",
            "3" | "PIXIV_NL" => "PIXIV_NL",
            "4" | "CUSTOM" => "CUSTOM",
            _ => s.trim(),
        }
        .to_string();
    }
    "PIXIV".to_string()
}

/// Decodes a stored KV string back to a typed JSON scalar/collection where appropriate.
fn decode_kv_to_json(raw: &str) -> Value {
    let t = raw.trim();
    if t.eq_ignore_ascii_case("true") {
        return Value::Bool(true);
    }
    if t.eq_ignore_ascii_case("false") {
        return Value::Bool(false);
    }
    if let Ok(i) = t.parse::<i64>() {
        return Value::Number(i.into());
    }
    if (t.starts_with('[') && t.ends_with(']')) || (t.starts_with('{') && t.ends_with('}')) {
        if let Ok(parsed) = serde_json::from_str::<Value>(t) {
            return parsed;
        }
    }
    Value::String(raw.to_string())
}

fn encode_json_to_kv(v: &Value) -> String {
    match v {
        Value::String(s) => s.clone(),
        Value::Bool(b) => b.to_string(),
        Value::Number(n) => n.to_string(),
        Value::Null => String::new(),
        other => other.to_string(),
    }
}

fn insert_nested(root: &mut Map<String, Value>, dotted_key: &str, val: Value) {
    let parts: Vec<&str> = dotted_key.split('.').collect();
    if parts.is_empty() {
        return;
    }
    let mut cur = root;
    for part in &parts[..parts.len() - 1] {
        let entry = cur
            .entry((*part).to_string())
            .or_insert_with(|| Value::Object(Map::new()));
        if !entry.is_object() {
            *entry = Value::Object(Map::new());
        }
        cur = entry.as_object_mut().expect("object inserted");
    }
    cur.insert(parts[parts.len() - 1].to_string(), val);
}

fn load_kv_map(conn: &Connection) -> Result<BTreeMap<String, String>, PtiloError> {
    let mut stmt = conn
        .prepare("SELECT key, value FROM ptilo_settings_kv ORDER BY key ASC;")
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))
        .map_err(sql_err)?;
    let mut map = BTreeMap::new();
    for row in rows {
        let (k, v) = row.map_err(sql_err)?;
        if !k.starts_with("__") && !is_sensitive_key(&k) {
            map.insert(k, v);
        }
    }
    Ok(map)
}

fn load_unknown_fields(conn: &Connection) -> Result<Map<String, Value>, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![UNKNOWN_FIELDS_KEY],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(s) = raw
        && let Ok(Value::Object(map)) = serde_json::from_str::<Value>(&s)
    {
        return Ok(map);
    }
    Ok(Map::new())
}

/// Pure builder that converts KV settings, unknown root fields, widget boards,
/// search extensions, and optional account object into a Shaft-compatible JSON document.
pub fn build_shaft_settings_json_value(
    kv: &BTreeMap<String, String>,
    unknown_fields: Map<String, Value>,
    boards_val: Option<&Value>,
    live_search_ext: Map<String, Value>,
    account_obj: Option<Value>,
) -> Value {
    let mut root = Map::new();

    // 1. Re-emit preserved unknown root fields first so known keys take precedence.
    for (k, v) in unknown_fields {
        if !is_sensitive_key(&k) {
            root.insert(k, v);
        }
    }

    // 2. Build nested grouped objects from dotted KV keys.
    for (k, v) in kv {
        let typed = decode_kv_to_json(v);
        if k.contains('.') {
            insert_nested(&mut root, k, typed);
        } else {
            root.insert(k.clone(), typed);
        }
    }

    // 3. Emit Shaft-compatible root fields mirroring canonical grouped keys.
    if let Some(v) = kv.get("network.directConnect") {
        root.insert("autoFuckChina".into(), decode_kv_to_json(v));
    }
    if let Some(v) = kv.get("network.useSecureDns") {
        root.insert("useSecureDns".into(), decode_kv_to_json(v));
    }
    if let Some(v) = kv.get("network.imageHostMode") {
        root.insert("imageHostMode".into(), Value::String(v.clone()));
    }
    if let Some(v) = kv.get("network.imageReadTimeoutSeconds") {
        root.insert("imageReadTimeoutSeconds".into(), decode_kv_to_json(v));
    }
    if let Some(v) = kv.get("network.appApiProxy") {
        root.insert("appApiProxy".into(), Value::String(v.clone()));
    }
    if let Some(v) = kv
        .get("download.maxConcurrentDownloads")
        .or_else(|| kv.get("download.concurrent"))
    {
        root.insert("maxConcurrentDownloads".into(), decode_kv_to_json(v));
    }
    if let Some(v) = kv.get("browsing.aiBlockStrength") {
        root.insert("aiBlockStrength".into(), decode_kv_to_json(v));
    }
    if let Some(v) = kv.get("browsing.aiBlockExemptAuthorIds") {
        root.insert("aiBlockExemptAuthorIds".into(), decode_kv_to_json(v));
    }
    if let Some(v) = kv.get("appearance.legacyShaftAppLanguage") {
        root.insert("appLanguage".into(), Value::String(v.clone()));
    }

    // 4. Ensure ptiloExtensions object exists (holds widgetBoards & live search extensions).
    let ext_entry = root
        .entry("ptiloExtensions".to_string())
        .or_insert_with(|| Value::Object(Map::new()));
    if !ext_entry.is_object() {
        *ext_entry = Value::Object(Map::new());
    }
    if let Some(ext_obj) = ext_entry.as_object_mut() {
        if let Some(parsed) = boards_val {
            let inner = parsed.get("widgetBoards").unwrap_or(parsed);
            if inner.is_object() {
                ext_obj.insert("widgetBoards".into(), inner.clone());
            }
        }
        for (k, v) in live_search_ext {
            ext_obj.insert(k, v);
        }
        if !ext_obj.contains_key("presetCollectionConditions")
            && let Some(raw_cond) = kv
                .get("search.collectionConditions")
                .or_else(|| kv.get("ptiloExtensions.presetCollectionConditions"))
            && let Ok(parsed) = serde_json::from_str::<Value>(raw_cond)
            && let Some(canonical) = canonicalize_collection_conditions_value(&parsed)
        {
            ext_obj.insert("presetCollectionConditions".into(), canonical);
        }
    }

    // 5. Account export is strictly opt-in.
    if let Some(acct) = account_obj {
        root.insert("ptiloAccount".into(), acct);
    }

    Value::Object(root)
}

/// Exports settings as a Shaft-compatible grouped nested JSON object:
/// - Preserves grouped sections (`appearance`, `network`, `cards`, `download`, `browsing`, `navigation`, `cloudSync`, `ptiloExtensions`, ...)
/// - Emits legacy Shaft root fields (`autoFuckChina`, `useSecureDns`, `imageHostMode`, `imageReadTimeoutSeconds`, `appApiProxy`, `maxConcurrentDownloads`, `aiBlockStrength`, `aiBlockExemptAuthorIds`, `appLanguage`)
/// - Strips sensitive keys; includes `ptiloAccount` ONLY when `include_account == true` (opt-in)
/// - Re-emits preserved unknown fields from previous imports
pub fn export_settings_shaft_json(
    conn: &Connection,
    include_account: bool,
) -> Result<(Value, usize), PtiloError> {
    let kv = load_kv_map(conn)?;
    let unknown_fields = load_unknown_fields(conn)?;
    let boards_raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__widget_boards__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let boards_val = boards_raw
        .as_deref()
        .and_then(|raw| serde_json::from_str::<Value>(raw).ok());
    let live_search_ext = crate::ptilo_compat_sync::capture_live_search_extensions(conn)?;

    let account_obj = if include_account && let Some(active) = load_active_account(conn)? {
        let prof = load_account_profile(conn, active.user_id)?.unwrap_or_default();
        let exp: i64 = conn
            .query_row(
                "SELECT value FROM ptilo_kv_blob WHERE namespace = 'account_expires' AND key = ?1;",
                params![active.user_id.to_string()],
                |r| r.get::<_, String>(0),
            )
            .optional()
            .map_err(sql_err)?
            .and_then(|s| s.parse::<i64>().ok())
            .unwrap_or(0);
        Some(json!({
            "userId": active.user_id,
            "userName": prof.user_name,
            "userAccount": prof.user_account,
            "avatarUrl": prof.avatar_url,
            "accessToken": active.access_token,
            "refreshToken": active.refresh_token,
            "expiresAt": exp,
            "isPremium": prof.is_premium,
        }))
    } else {
        None
    };

    let doc = build_shaft_settings_json_value(
        &kv,
        unknown_fields,
        boards_val.as_ref(),
        live_search_ext,
        account_obj,
    );
    Ok((doc, kv.len()))
}

/// Sanitizes widget board placements (span clamp cols 1..=4, rows 1..=3,
/// `customHeightDp` clamp 96.0..=720.0, id dedup) while preserving ADR-0027
/// visual customization fields and any unmodeled extra item/board fields.
pub fn sanitize_widget_boards_value(raw: &Value) -> Value {
    let mut boards_map = match raw {
        Value::Object(obj) => {
            if let Some(Value::Object(inner)) = obj.get("widgetBoards") {
                inner.clone()
            } else {
                obj.clone()
            }
        }
        _ => Map::new(),
    };

    for (_board_id, board_val) in boards_map.iter_mut() {
        if let Some(items) = board_val.get_mut("items").and_then(Value::as_array_mut) {
            let mut seen = HashSet::new();
            let mut cleaned = Vec::new();
            for item in items.iter() {
                let Some(obj) = item.as_object() else {
                    continue;
                };
                let id = obj.get("id").and_then(Value::as_str).unwrap_or("").trim();
                if id.is_empty() || !seen.insert(id.to_string()) {
                    continue;
                }
                let cols = obj
                    .get("cols")
                    .and_then(Value::as_i64)
                    .unwrap_or(2)
                    .clamp(1, 4);
                let rows = obj
                    .get("rows")
                    .and_then(Value::as_i64)
                    .unwrap_or(1)
                    .clamp(1, 3);
                let visible = obj.get("visible").and_then(Value::as_bool).unwrap_or(true);
                let mut entry = obj.clone();
                entry.insert("id".into(), Value::String(id.to_string()));
                entry.insert("cols".into(), json!(cols));
                entry.insert("rows".into(), json!(rows));
                entry.insert("visible".into(), Value::Bool(visible));
                for key in ["surfaceStyle", "chromeMode", "shapeToken", "groupId"] {
                    match obj.get(key) {
                        Some(Value::String(raw_s)) => {
                            let trimmed = raw_s.trim();
                            if trimmed.is_empty() {
                                entry.remove(key);
                            } else {
                                entry.insert(key.into(), Value::String(trimmed.to_string()));
                            }
                        }
                        Some(Value::Null) => {
                            entry.remove(key);
                        }
                        _ => {}
                    }
                }
                if let Some(raw_h) = obj.get("customHeightDp") {
                    match raw_h.as_f64() {
                        Some(h) if h.is_finite() => {
                            let clamped = h.clamp(96.0, 720.0);
                            entry.insert("customHeightDp".into(), json!(clamped));
                        }
                        _ => {
                            entry.remove("customHeightDp");
                        }
                    }
                }
                cleaned.push(Value::Object(entry));
            }
            *items = cleaned;
        }
    }

    json!({ "widgetBoards": Value::Object(boards_map) })
}

pub(crate) fn should_recurse_settings_subgroup(prefix: &str, key: &str) -> bool {
    matches!(
        key,
        "thumbnailBar" | "pulseHub" | "widgetBoards" | "perTargetModes"
    ) || (prefix == "contextMenu" && key == "layout")
}

fn flatten_group_object(
    prefix: &str,
    obj: &Map<String, Value>,
    out_kv: &mut BTreeMap<String, String>,
    stripped: &mut usize,
) {
    for (k, v) in obj {
        let full_key = format!("{prefix}.{k}");
        if is_sensitive_key(k) || is_sensitive_key(&full_key) {
            *stripped += 1;
            continue;
        }
        if prefix == "ptiloExtensions"
            && matches!(
                k.as_str(),
                "widgetBoards"
                    | "searchPresets"
                    | "searchHistory"
                    | "pinnedSearches"
                    | "searchHistoryByProvider"
                    | "pinnedSearchesByProvider"
                    | "lastLocalRankingPresetId"
                    | "presetCollectionConditions"
            )
        {
            // Handled separately as dedicated tables / first-class widget boards.
            continue;
        }
        if let Value::Object(child) = v {
            // Keep nested maps like defaultByContext as JSON if leaf-like, or recurse for sub-groups.
            if should_recurse_settings_subgroup(prefix, k) {
                flatten_group_object(&full_key, child, out_kv, stripped);
            } else {
                let encoded = encode_json_to_kv(v);
                out_kv.insert(full_key.clone(), clamp_setting_value(&full_key, &encoded));
            }
        } else {
            let encoded = encode_json_to_kv(v);
            out_kv.insert(full_key.clone(), clamp_setting_value(&full_key, &encoded));
        }
    }
}

/// Imports Shaft-compatible nested JSON or flat dotted KV into `ptilo_settings_kv`:
/// - Strips sensitive keys everywhere (except opt-in `ptiloAccount`)
/// - Maps legacy Shaft root fields into canonical grouped keys
/// - Applies numeric range clamps
/// - Preserves unknown root fields for lossless round-trip
/// - Restores `ptiloAccount` into `ptilo_accounts` when present and `restore_account == true`
pub fn import_settings_shaft_json(
    conn: &Connection,
    raw: &str,
    restore_account: bool,
    now_ms: i64,
) -> Result<SettingsImportReport, PtiloError> {
    let root_val: Value = serde_json::from_str(raw).map_err(|e| PtiloError::InvalidArgument {
        message: format!("invalid settings json: {e}"),
    })?;
    let Some(root_obj) = root_val.as_object() else {
        return Err(PtiloError::InvalidArgument {
            message: "settings json root must be an object".into(),
        });
    };

    let mut report = SettingsImportReport::default();
    let mut kv_to_write: BTreeMap<String, String> = BTreeMap::new();
    let mut unknown_fields = load_unknown_fields(conn)?;
    let mut pending_widget_boards: Option<Value> = None;
    let mut pending_extensions: Option<Map<String, Value>> = None;

    for (k, v) in root_obj {
        // Opt-in account block
        if k == "ptiloAccount" {
            if restore_account && let Some(acct) = v.as_object() {
                let user_id = acct
                    .get("userId")
                    .and_then(|u| u.as_u64().or_else(|| u.as_str()?.parse().ok()))
                    .unwrap_or(0);
                let access = acct
                    .get("accessToken")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                let refresh = acct
                    .get("refreshToken")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                if user_id > 0 && (!refresh.is_empty() || !access.is_empty()) {
                    let user_name = acct.get("userName").and_then(Value::as_str).unwrap_or("");
                    let user_account = acct
                        .get("userAccount")
                        .and_then(Value::as_str)
                        .unwrap_or("");
                    let avatar_url = acct.get("avatarUrl").and_then(Value::as_str).unwrap_or("");
                    let is_premium = acct
                        .get("isPremium")
                        .and_then(Value::as_bool)
                        .unwrap_or(false);
                    let expires_at = acct
                        .get("expiresAt")
                        .and_then(Value::as_i64)
                        .unwrap_or(now_ms + 3_600_000);
                    save_account_full(
                        conn,
                        user_id,
                        user_name,
                        user_account,
                        avatar_url,
                        access,
                        refresh,
                        is_premium,
                        expires_at,
                        now_ms,
                    )?;
                    report.restored_accounts += 1;
                }
            }
            continue;
        }

        if k.starts_with("__") {
            continue;
        }
        if is_sensitive_key(k) {
            report.stripped_sensitive_count += 1;
            continue;
        }

        // Legacy Shaft root fields -> canonical grouped keys
        match k.as_str() {
            "autoFuckChina" => {
                let s = encode_json_to_kv(v);
                kv_to_write.insert("network.directConnect".into(), s);
                continue;
            }
            "useSecureDns" => {
                let s = encode_json_to_kv(v);
                kv_to_write.insert("network.useSecureDns".into(), s);
                continue;
            }
            "imageHostMode" => {
                kv_to_write.insert("network.imageHostMode".into(), normalize_image_host_mode(v));
                continue;
            }
            "imageReadTimeoutSeconds" => {
                let s =
                    clamp_setting_value("network.imageReadTimeoutSeconds", &encode_json_to_kv(v));
                kv_to_write.insert("network.imageReadTimeoutSeconds".into(), s);
                continue;
            }
            "appApiProxy" => {
                kv_to_write.insert("network.appApiProxy".into(), encode_json_to_kv(v));
                continue;
            }
            "maxConcurrentDownloads" => {
                let s =
                    clamp_setting_value("download.maxConcurrentDownloads", &encode_json_to_kv(v));
                kv_to_write.insert("download.maxConcurrentDownloads".into(), s.clone());
                kv_to_write.insert("download.concurrent".into(), s);
                continue;
            }
            "aiBlockStrength" => {
                let s = clamp_setting_value("browsing.aiBlockStrength", &encode_json_to_kv(v));
                kv_to_write.insert("browsing.aiBlockStrength".into(), s);
                continue;
            }
            "aiBlockExemptAuthorIds" => {
                kv_to_write.insert(
                    "browsing.aiBlockExemptAuthorIds".into(),
                    encode_json_to_kv(v),
                );
                continue;
            }
            "appLanguage" => {
                kv_to_write.insert(
                    "appearance.legacyShaftAppLanguage".into(),
                    encode_json_to_kv(v),
                );
                continue;
            }
            _ => {}
        }

        // Flat dotted KV key (e.g. "appearance.appTheme")
        if k.contains('.') {
            let encoded = encode_json_to_kv(v);
            kv_to_write.insert(k.clone(), clamp_setting_value(k, &encoded));
            continue;
        }

        // Known grouped nested object (e.g. "appearance": { ... }, "ptiloExtensions": { ... })
        let parsed_ext_str = if k == "ptiloExtensions" && v.is_string() {
            v.as_str()
                .and_then(|s| serde_json::from_str::<Value>(s).ok())
        } else {
            None
        };
        let group_obj_opt = v
            .as_object()
            .or_else(|| parsed_ext_str.as_ref().and_then(Value::as_object));
        if let Some(group_obj) = group_obj_opt
            && KNOWN_GROUPS.contains(&k.as_str())
        {
            if k == "ptiloExtensions" {
                if let Some(wb) = group_obj.get("widgetBoards") {
                    pending_widget_boards = Some(sanitize_widget_boards_value(wb));
                }
                pending_extensions = Some(group_obj.clone());
            }
            flatten_group_object(
                k,
                group_obj,
                &mut kv_to_write,
                &mut report.stripped_sensitive_count,
            );
            // Mirror ptiloExtensions.detailSidebarWidthDp into cards.detailSidebarWidthDp for UI reads
            if k == "ptiloExtensions"
                && let Some(width_str) = kv_to_write
                    .get("ptiloExtensions.detailSidebarWidthDp")
                    .cloned()
            {
                kv_to_write.insert("cards.detailSidebarWidthDp".into(), width_str);
            }
            if k == "ptiloExtensions"
                && !kv_to_write.contains_key("search.collectionConditions")
                && let Some(cond_val) = group_obj.get("presetCollectionConditions")
                && let Some(canonical) = canonicalize_collection_conditions_value(cond_val)
                && let Ok(encoded) = serde_json::to_string(&canonical)
            {
                kv_to_write.insert("search.collectionConditions".into(), encoded);
            }
            continue;
        }

        // Unknown non-sensitive root field: preserve for round-trip
        unknown_fields.insert(k.clone(), v.clone());
        report.preserved_unknown_count += 1;
    }

    for (k, v) in &kv_to_write {
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
            params![k, v, now_ms],
        )
        .map_err(sql_err)?;
        report.imported_count += 1;
    }

    if !unknown_fields.is_empty() {
        let encoded = serde_json::to_string(&Value::Object(unknown_fields)).map_err(|e| {
            PtiloError::Internal {
                message: e.to_string(),
            }
        })?;
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
            params![UNKNOWN_FIELDS_KEY, encoded, now_ms],
        )
        .map_err(sql_err)?;
    }

    if let Some(sanitized_boards) = pending_widget_boards {
        let encoded =
            serde_json::to_string(&sanitized_boards).map_err(|e| PtiloError::Internal {
                message: e.to_string(),
            })?;
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
            params![encoded, now_ms],
        )
        .map_err(sql_err)?;
    }

    if let Some(ext_obj) = pending_extensions {
        crate::ptilo_compat_sync::extract_and_restore_from_ptilo_extensions(
            conn, &ext_obj, now_ms, true,
        )?;
    }

    Ok(report)
}

/// Reads a single setting with typed fallback (used by Rust business consumers for GAP-SET-006).
pub fn read_bool_setting(conn: &Connection, key: &str, default: bool) -> bool {
    conn.query_row(
        "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
        params![key],
        |r| r.get::<_, String>(0),
    )
    .optional()
    .ok()
    .flatten()
    .and_then(|v| match v.trim().to_ascii_lowercase().as_str() {
        "true" | "1" => Some(true),
        "false" | "0" => Some(false),
        _ => None,
    })
    .unwrap_or(default)
}

pub fn read_i64_setting(conn: &Connection, key: &str, default: i64, min: i64, max: i64) -> i64 {
    conn.query_row(
        "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
        params![key],
        |r| r.get::<_, String>(0),
    )
    .optional()
    .ok()
    .flatten()
    .and_then(|v| v.trim().parse::<i64>().ok())
    .unwrap_or(default)
    .clamp(min, max)
}

pub fn read_string_setting(conn: &Connection, key: &str, default: &str) -> String {
    conn.query_row(
        "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
        params![key],
        |r| r.get::<_, String>(0),
    )
    .optional()
    .ok()
    .flatten()
    .filter(|s| !s.trim().is_empty())
    .unwrap_or_else(|| default.to_string())
}

/// Returns the typed, clamped effective settings consumed by Rust & Dart business logic (GAP-SET-006).
pub fn read_effective_settings(conn: &Connection) -> Value {
    let max_concurrent = {
        let primary = conn
            .query_row(
                "SELECT value FROM ptilo_settings_kv WHERE key = 'download.maxConcurrentDownloads';",
                [],
                |r| r.get::<_, String>(0),
            )
            .optional()
            .ok()
            .flatten()
            .and_then(|v| v.trim().parse::<i64>().ok());
        primary
            .unwrap_or_else(|| read_i64_setting(conn, "download.concurrent", 3, 1, 16))
            .clamp(1, 16)
    };

    let net_cfg = crate::direct_config::EffectiveNetworkConfig::from_sqlite(conn);
    json!({
        "download": {
            "maxConcurrentDownloads": max_concurrent,
            "downloadDir": read_string_setting(conn, "download.dir", ""),
        },
        "network": {
            "directConnect": net_cfg.direct_connect,
            "useSecureDns": net_cfg.use_secure_dns,
            "imageHostMode": net_cfg.image_host_mode.as_code(),
            "customImageHost": net_cfg.custom_image_host,
            "imageReadTimeoutSeconds": net_cfg.image_read_timeout_secs,
            "imageLoadRetryOnStall": net_cfg.image_load_retry_on_stall,
            "allowInsecureNoSniImageTls": net_cfg.allow_insecure_no_sni_image_tls,
            "appApiProxy": net_cfg.app_api_proxy,
            "githubProxy": read_string_setting(conn, "network.githubProxy", ""),
            "desktopProxyType": net_cfg.desktop_proxy_type.as_code(),
            "desktopProxyHost": net_cfg.desktop_proxy_host,
            "desktopProxyPort": net_cfg.desktop_proxy_port,
            "appApiMode": net_cfg.app_api_mode.as_code(),
            "oauthMode": net_cfg.oauth_mode.as_code(),
            "webMode": net_cfg.web_mode.as_code(),
            "imageMode": net_cfg.image_mode.as_code(),
            "dohEndpoint": net_cfg.doh_endpoint,
            "echLookupUrl": net_cfg.ech_lookup_url,
            "bypassSniHosts": net_cfg.bypass_sni_hosts,
        },
        "navigation": {
            "quickReviewInBubble": read_bool_setting(conn, "navigation.quickReviewInBubble", true),
            "searchInBubble": read_bool_setting(conn, "navigation.searchInBubble", false),
            "recommendedArtistsInBubble": read_bool_setting(conn, "navigation.recommendedArtistsInBubble", false),
            "settingsInBubble": read_bool_setting(conn, "navigation.settingsInBubble", false),
            "tagSearchInBubble": read_bool_setting(conn, "navigation.tagSearchInBubble", true),
            "pulseHubEnabled": read_bool_setting(conn, "navigation.pulseHubEnabled", true),
            "floatingStageStyle": read_string_setting(conn, "navigation.floatingStageStyle", "floating"),
        },
        "browsing": {
            "filterMutedInFeeds": read_bool_setting(conn, "browsing.filterMutedInFeeds", true),
            "aiBlockStrength": read_i64_setting(conn, "browsing.aiBlockStrength", 0, 0, 3),
            "recommendedArtistsFeedLayout": read_string_setting(conn, "browsing.recommendedArtistsFeedLayout", "cards"),
            "refreshRecommendedArtistsOnFollowingEnter": read_bool_setting(conn, "browsing.refreshRecommendedArtistsOnFollowingEnter", false),
        },
        "cloudSync": {
            "syncIncludeSettings": read_bool_setting(conn, "cloudSync.syncIncludeSettings", true),
            "syncIncludeSearchPresets": read_bool_setting(conn, "cloudSync.syncIncludeSearchPresets", true),
            "syncIncludeHistory": read_bool_setting(conn, "cloudSync.syncIncludeHistory", true),
            "syncIncludeWatchLater": read_bool_setting(conn, "cloudSync.syncIncludeWatchLater", true),
            "syncIncludeMutes": read_bool_setting(conn, "cloudSync.syncIncludeMutes", true),
            "syncIncludeCollections": read_bool_setting(conn, "cloudSync.syncIncludeCollections", true),
            "syncIncludeTagDictionary": read_bool_setting(conn, "cloudSync.syncIncludeTagDictionary", true),
            "syncIncludeEmojiReactions": read_bool_setting(conn, "cloudSync.syncIncludeEmojiReactions", true),
            "syncIncludeWidgetLayouts": read_bool_setting(conn, "cloudSync.syncIncludeWidgetLayouts", true),
            "syncIncludeDownloadsInZip": read_bool_setting(conn, "cloudSync.syncIncludeDownloadsInZip", false),
            "syncIncludeAccount": read_bool_setting(conn, "cloudSync.syncIncludeAccount", false),
        }
    })
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::desktop_storage_ext::DESKTOP_STORAGE_EXT_SQL;
    use crate::local_extended::EXTENDED_TABLES_SQL;

    fn mem_conn() -> Connection {
        let conn = Connection::open_in_memory().expect("in-memory sqlite");
        conn.execute_batch(EXTENDED_TABLES_SQL).unwrap();
        conn.execute_batch(DESKTOP_STORAGE_EXT_SQL).unwrap();
        conn
    }

    #[test]
    fn shaft_import_strips_sensitive_preserves_unknown_and_clamps_ranges() {
        let conn = mem_conn();
        let raw = r#"{
            "autoFuckChina": true,
            "useSecureDns": false,
            "imageHostMode": 2,
            "appApiProxy": "https://proxy.example.com",
            "maxConcurrentDownloads": 99,
            "accessToken": "secret_value",
            "cookie": "PHPSESSID=123",
            "unknownFutureFlag": 42,
            "ptiloExtensions": {
                "detailSidebarWidthDp": 9999,
                "widgetBoards": {
                    "me": {
                        "items": [
                            { "id": "me_library", "cols": 9, "rows": 5, "visible": true },
                            { "id": "me_library", "cols": 1, "rows": 1, "visible": false }
                        ]
                    }
                }
            }
        }"#;
        let report = import_settings_shaft_json(&conn, raw, true, 1000).unwrap();
        assert_eq!(report.stripped_sensitive_count, 2);
        assert_eq!(report.preserved_unknown_count, 1);
        assert_eq!(report.restored_accounts, 0);

        let eff = read_effective_settings(&conn);
        assert_eq!(eff["network"]["directConnect"], json!(true));
        assert_eq!(eff["network"]["useSecureDns"], json!(false));
        assert_eq!(eff["network"]["imageHostMode"], json!("PIXIV_RE"));
        assert_eq!(
            eff["network"]["appApiProxy"],
            json!("https://proxy.example.com")
        );
        assert_eq!(eff["download"]["maxConcurrentDownloads"], json!(16));

        let (exported, _) = export_settings_shaft_json(&conn, false).unwrap();
        assert_eq!(exported["autoFuckChina"], json!(true));
        assert_eq!(exported["unknownFutureFlag"], json!(42));
        assert_eq!(
            exported["ptiloExtensions"]["detailSidebarWidthDp"],
            json!(820)
        );
        assert_eq!(exported["cards"]["detailSidebarWidthDp"], json!(820));
        assert!(exported.get("accessToken").is_none());
        assert!(exported.get("ptiloAccount").is_none());

        // Widget boards sanitized: deduped, clamped to cols 4, rows 3, and preserves ADR-0027 style fields
        let items = exported["ptiloExtensions"]["widgetBoards"]["me"]["items"]
            .as_array()
            .unwrap();
        assert_eq!(items.len(), 1);
        assert_eq!(items[0]["cols"], json!(4));
        assert_eq!(items[0]["rows"], json!(3));
    }

    #[test]
    fn account_export_is_opt_in_and_round_trips() {
        let conn = mem_conn();
        save_account_full(
            &conn,
            42,
            "tester",
            "tester_account",
            "https://example.com/a.png",
            "access_tok",
            "refresh_tok",
            true,
            9000,
            1000,
        )
        .unwrap();

        // Default export must NOT include account tokens
        let (without_acct, _) = export_settings_shaft_json(&conn, false).unwrap();
        assert!(without_acct.get("ptiloAccount").is_none());

        // Opt-in export includes ptiloAccount
        let (with_acct, _) = export_settings_shaft_json(&conn, true).unwrap();
        assert_eq!(with_acct["ptiloAccount"]["userId"], json!(42));
        assert_eq!(
            with_acct["ptiloAccount"]["refreshToken"],
            json!("refresh_tok")
        );

        // Import into fresh DB restores account and reports restoredAccounts = 1
        let conn2 = mem_conn();
        let serialized = serde_json::to_string(&with_acct).unwrap();
        let report = import_settings_shaft_json(&conn2, &serialized, true, 2000).unwrap();
        assert_eq!(report.restored_accounts, 1);
        let active = load_active_account(&conn2).unwrap().unwrap();
        assert_eq!(active.user_id, 42);
        assert_eq!(active.refresh_token, "refresh_tok");
    }

    #[test]
    fn shaft_import_extracts_search_history_pinned_and_presets_into_tables() {
        let conn = mem_conn();
        conn.execute_batch(crate::source_and_search::SOURCE_AND_SEARCH_TABLES_SQL)
            .unwrap();
        conn.execute_batch(crate::search_presets_and_ranking::SEARCH_PRESETS_AND_RANKING_SQL)
            .unwrap();
        let raw = r#"{
            "ptiloExtensions": {
                "searchHistory": ["白面鸮", "风景"],
                "pinnedSearches": ["白面鸮"],
                "searchHistoryByProvider": {
                    "pixiv": ["白面鸮", "风景"],
                    "danbooru": ["ptilopsis"]
                },
                "lastLocalRankingPresetId": "p_1",
                "searchPresets": [
                    {
                        "id": "p_1",
                        "name": "白面鸮 5000+",
                        "query": "白面鸮 5000users入り",
                        "sort": "POPULAR_DESC",
                        "aiFilter": "HIDE_AI",
                        "r18Filter": "ALL"
                    }
                ]
            }
        }"#;
        import_settings_shaft_json(&conn, raw, false, 5000).unwrap();

        let presets = crate::search_presets_and_ranking::load_search_presets_full(&conn).unwrap();
        assert_eq!(presets.len(), 1);
        assert_eq!(presets[0]["id"], "p_1");
        assert_eq!(presets[0]["sort"], "popular_desc");
        assert_eq!(presets[0]["hideAi"], json!(true));
        assert_eq!(presets[0]["hideR18"], json!(false));

        let pixiv_hist = crate::source_and_search::try_dispatch_source_and_search(
            &conn,
            "search.history.list",
            &json!({ "providerId": "pixiv" }),
            5001,
        )
        .unwrap()
        .unwrap();
        assert_eq!(pixiv_hist["data"]["history"], json!(["白面鸮", "风景"]));
        assert_eq!(pixiv_hist["data"]["pinned"], json!(["白面鸮"]));

        let dan_hist = crate::source_and_search::try_dispatch_source_and_search(
            &conn,
            "search.history.list",
            &json!({ "providerId": "danbooru" }),
            5001,
        )
        .unwrap()
        .unwrap();
        assert_eq!(dan_hist["data"]["history"], json!(["ptilopsis"]));

        let (exported, _) = export_settings_shaft_json(&conn, false).unwrap();
        assert_eq!(
            exported["ptiloExtensions"]["lastLocalRankingPresetId"],
            "p_1"
        );
        assert_eq!(
            exported["ptiloExtensions"]["searchPresets"][0]["sort"],
            "POPULAR_DESC"
        );
        assert_eq!(
            exported["ptiloExtensions"]["searchHistory"],
            json!(["白面鸮", "风景"])
        );
    }
}
