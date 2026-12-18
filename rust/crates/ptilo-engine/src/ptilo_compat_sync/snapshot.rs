use super::*;

pub fn is_cmp_envelope(val: &Value) -> bool {
    let Some(obj) = val.as_object() else {
        return false;
    };
    obj.contains_key("schemaVersion")
        || obj.contains_key("exportedAt")
        || obj.contains_key("settingsJson")
        || obj.contains_key("browseHistory")
        || obj.contains_key("mutedTags")
        || obj.get("app").and_then(Value::as_str) == Some("Ptilo")
}

/// Converts a ShaftSettingsCompat JSON document into a flat KV map mirroring
/// `settings_compat::import_settings_shaft_json` without touching SQLite.
pub fn flatten_shaft_settings_to_kv(raw: &str) -> Map<String, Value> {
    let Ok(Value::Object(root)) = serde_json::from_str::<Value>(raw) else {
        return Map::new();
    };
    let mut kv = Map::new();
    for (k, v) in &root {
        if k == "ptiloAccount" || k.starts_with("__") || is_sensitive_key(k) {
            continue;
        }
        match k.as_str() {
            "autoFuckChina" => {
                kv.insert("network.directConnect".into(), v.clone());
            }
            "useSecureDns" => {
                kv.insert("network.useSecureDns".into(), v.clone());
            }
            "imageHostMode" => {
                kv.insert("network.imageHostMode".into(), v.clone());
            }
            "imageReadTimeoutSeconds" => {
                kv.insert("network.imageReadTimeoutSeconds".into(), v.clone());
            }
            "appApiProxy" => {
                kv.insert("network.appApiProxy".into(), v.clone());
            }
            "maxConcurrentDownloads" => {
                kv.insert("download.maxConcurrentDownloads".into(), v.clone());
                kv.insert("download.concurrent".into(), v.clone());
            }
            "aiBlockStrength" => {
                kv.insert("browsing.aiBlockStrength".into(), v.clone());
            }
            "aiBlockExemptAuthorIds" => {
                kv.insert("browsing.aiBlockExemptAuthorIds".into(), v.clone());
            }
            "appLanguage" => {
                kv.insert("appearance.legacyShaftAppLanguage".into(), v.clone());
            }
            "ptiloExtensions" => {
                if let Some(Value::Object(ext)) = parse_maybe_json_value(v) {
                    flatten_group_to_kv("ptiloExtensions", &ext, &mut kv);
                    if !kv.contains_key("search.collectionConditions")
                        && let Some(cond_val) = ext.get("presetCollectionConditions")
                        && let Some(canonical) =
                            crate::settings_compat::canonicalize_collection_conditions_value(
                                cond_val,
                            )
                        && let Ok(encoded) = serde_json::to_string(&canonical)
                    {
                        kv.insert("search.collectionConditions".into(), Value::String(encoded));
                    }
                }
            }
            _ => {
                if k.contains('.') {
                    kv.insert(k.clone(), v.clone());
                } else if let Some(group_obj) = v.as_object() {
                    flatten_group_to_kv(k, group_obj, &mut kv);
                }
            }
        }
    }
    kv
}

fn flatten_group_to_kv(prefix: &str, obj: &Map<String, Value>, out: &mut Map<String, Value>) {
    for (k, v) in obj {
        let full_key = format!("{prefix}.{k}");
        if is_sensitive_key(k) || is_sensitive_key(&full_key) {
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
            continue;
        }
        if full_key == "search.collectionConditions"
            && let Some(canonical) =
                crate::settings_compat::canonicalize_collection_conditions_value(v)
            && let Ok(encoded) = serde_json::to_string(&canonical)
        {
            out.insert(full_key, Value::String(encoded));
            continue;
        }
        if let Value::Object(child) = v
            && crate::settings_compat::should_recurse_settings_subgroup(prefix, k)
        {
            flatten_group_to_kv(&full_key, child, out);
        } else {
            out.insert(full_key, v.clone());
        }
    }
}

fn extract_search_terms_from_extensions(ext: &Map<String, Value>, now_ms: i64) -> Vec<Value> {
    let mut out = Vec::new();
    let mut seen_history = HashSet::<(String, String)>::new();
    let mut seen_pinned = HashSet::<(String, String)>::new();

    if let Some(raw_by_prov) = ext
        .get("searchHistoryByProvider")
        .and_then(parse_maybe_json_value)
        && let Some(by_prov) = raw_by_prov.as_object()
    {
        for (pid, arr_val) in by_prov {
            let pid = pid.trim();
            if pid.is_empty() {
                continue;
            }
            if let Some(arr) = arr_val.as_array() {
                for (idx, item) in arr.iter().enumerate() {
                    let term = item.as_str().unwrap_or("").trim();
                    if term.is_empty() || !seen_history.insert((pid.to_string(), term.to_string()))
                    {
                        continue;
                    }
                    out.push(json!({
                        "providerId": pid,
                        "term": term,
                        "isPinned": false,
                        "updatedAt": now_ms.saturating_sub(idx as i64),
                    }));
                }
            }
        }
    }

    if let Some(raw_hist) = ext.get("searchHistory").and_then(parse_maybe_json_value)
        && let Some(arr) = raw_hist.as_array()
    {
        for (idx, item) in arr.iter().enumerate() {
            let term = item.as_str().unwrap_or("").trim();
            if term.is_empty() || !seen_history.insert(("pixiv".to_string(), term.to_string())) {
                continue;
            }
            out.push(json!({
                "providerId": "pixiv",
                "term": term,
                "isPinned": false,
                "updatedAt": now_ms.saturating_sub(1000 + idx as i64),
            }));
        }
    }

    if let Some(raw_pinned_by_prov) = ext
        .get("pinnedSearchesByProvider")
        .and_then(parse_maybe_json_value)
        && let Some(by_prov) = raw_pinned_by_prov.as_object()
    {
        for (pid, arr_val) in by_prov {
            let pid = pid.trim();
            if pid.is_empty() {
                continue;
            }
            if let Some(arr) = arr_val.as_array() {
                for (idx, item) in arr.iter().enumerate() {
                    let term = item.as_str().unwrap_or("").trim();
                    if term.is_empty() || !seen_pinned.insert((pid.to_string(), term.to_string())) {
                        continue;
                    }
                    out.push(json!({
                        "providerId": pid,
                        "term": term,
                        "isPinned": true,
                        "updatedAt": now_ms.saturating_sub(idx as i64),
                    }));
                }
            }
        }
    }

    if let Some(raw_pinned) = ext.get("pinnedSearches").and_then(parse_maybe_json_value)
        && let Some(arr) = raw_pinned.as_array()
    {
        for (idx, item) in arr.iter().enumerate() {
            let term = item.as_str().unwrap_or("").trim();
            if term.is_empty() || !seen_pinned.insert(("pixiv".to_string(), term.to_string())) {
                continue;
            }
            out.push(json!({
                "providerId": "pixiv",
                "term": term,
                "isPinned": true,
                "updatedAt": now_ms.saturating_sub(1000 + idx as i64),
            }));
        }
    }

    out
}

/// Normalizes either an Original Ptilo `PtiloSyncEnvelope` (schemaVersion 4) or a Venire
/// `version: 2` snapshot into Venire's canonical snapshot structure for 3-way merge & restore.
pub fn normalize_remote_snapshot(raw: &Value, now_ms: i64) -> Value {
    if !is_cmp_envelope(raw) {
        let mut out = raw.clone();
        if let Some(obj) = out.as_object_mut()
            && !obj.contains_key("timestamp")
            && let Some(ts) = obj.get("exportedAt").cloned()
        {
            obj.insert("timestamp".into(), ts);
        }
        return out;
    }

    let exported_at = raw
        .get("exportedAt")
        .or_else(|| raw.get("timestamp"))
        .and_then(Value::as_i64)
        .unwrap_or(now_ms);
    let settings_json_str = raw
        .get("settingsJson")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .map(ToOwned::to_owned);

    let parsed_settings_doc: Option<Value> = settings_json_str
        .as_deref()
        .and_then(|s| serde_json::from_str::<Value>(s).ok());
    let ext_obj: Option<&Map<String, Value>> = parsed_settings_doc
        .as_ref()
        .and_then(|doc| doc.get("ptiloExtensions"))
        .and_then(Value::as_object);

    let mut settings_kv = settings_json_str
        .as_deref()
        .map(flatten_shaft_settings_to_kv)
        .unwrap_or_default();
    if let Some(gesture_json) = raw
        .get("gestureCommandsJson")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        settings_kv.insert(
            "gesture.engineConfigJson".into(),
            Value::String(gesture_json.to_string()),
        );
    }
    if let Some(pinned_val) = raw.get("pinnedAuthors") {
        let normalized_pinned = normalize_pinned_authors_array(Some(pinned_val));
        if !normalized_pinned.is_empty()
            && let Ok(encoded) = serde_json::to_string(&normalized_pinned)
        {
            settings_kv.insert("bookmark.pinnedAuthors".into(), Value::String(encoded));
        }
    }

    let mut search_presets = raw
        .get("searchPresets")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    if search_presets.is_empty()
        && let Some(arr) = ext_obj
            .and_then(|ext| ext.get("searchPresets"))
            .and_then(Value::as_array)
    {
        search_presets = arr.clone();
    }

    let search_history = ext_obj
        .map(|ext| extract_search_terms_from_extensions(ext, exported_at))
        .unwrap_or_default();

    let mut widget_boards_raw = raw.get("widgetBoards").filter(|v| v.is_object()).cloned();
    let is_wb_empty = widget_boards_raw
        .as_ref()
        .and_then(Value::as_object)
        .is_none_or(|m| m.is_empty());
    if is_wb_empty
        && let Some(ext_wb) = ext_obj
            .and_then(|ext| ext.get("widgetBoards"))
            .filter(|v| v.is_object())
    {
        widget_boards_raw = Some(ext_wb.clone());
    }
    let widget_boards = widget_boards_raw
        .map(|wb| sanitize_widget_boards_value(&wb))
        .unwrap_or_else(|| json!({ "widgetBoards": {} }));

    let history = raw
        .get("browseHistory")
        .or_else(|| raw.get("history"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let watch_later = raw
        .get("watchLater")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let favorite_tags = raw
        .get("favoriteTags")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();

    let mutes = if let Some(m) = raw.get("mutes").filter(|v| v.is_object()) {
        m.clone()
    } else {
        json!({
            "tags": raw.get("mutedTags").and_then(Value::as_array).cloned().unwrap_or_default(),
            "users": raw.get("mutedUsers").and_then(Value::as_array).cloned().unwrap_or_default(),
            "works": raw.get("mutedWorks").and_then(Value::as_array).cloned().unwrap_or_default(),
        })
    };

    let mut out = json!({
        "version": 2,
        "timestamp": exported_at,
        "settings": Value::Object(settings_kv),
        "widgetBoards": widget_boards,
        "searchPresets": search_presets,
        "searchHistory": search_history,
        "favoriteTags": favorite_tags,
        "history": history,
        "watchLater": watch_later,
        "mutes": mutes,
    });
    if let Some(s) = settings_json_str {
        out["settingsJson"] = Value::String(s);
    }
    if let Some(pc) = raw.get("presetCollections").filter(|v| !v.is_null()) {
        out["presetCollections"] = pc.clone();
    }
    if let Some(col) = raw.get("collections").filter(|v| !v.is_null()) {
        out["collections"] = col.clone();
    }
    if let Some(qr) = raw.get("quickReviewStates").filter(|v| v.is_object()) {
        out["quickReviewStates"] = qr.clone();
    }
    if let Some(ts_map) = raw.get("settingsUpdatedAt").filter(|v| v.is_object()) {
        out["settingsUpdatedAt"] = ts_map.clone();
    }
    if let Some(wb_ts) = raw.get("widgetBoardsUpdatedAt").and_then(Value::as_i64) {
        out["widgetBoardsUpdatedAt"] = json!(wb_ts);
    }
    let comic_archive = raw
        .get("comicReaderArchive")
        .and_then(cmp_comic_archive_to_reader_archive);
    let existing_reader_archive = raw.get("readerArchive").filter(|v| v.is_object());
    match (existing_reader_archive, comic_archive.as_ref()) {
        (Some(ra), Some(ca)) => {
            let (merged_ra, _, _, _) =
                merge_domain_three_way("readerArchive", None, Some(ra), Some(ca), false);
            if let Some(val) = merged_ra {
                out["readerArchive"] = val;
            }
        }
        (Some(ra), None) => {
            out["readerArchive"] = ra.clone();
        }
        (None, Some(ca)) => {
            out["readerArchive"] = ca.clone();
        }
        (None, None) => {}
    }
    for domain in [
        "workspaces",
        "feedProgress",
        "keeps",
        "bookmarkStates",
        "subscriptions",
        "workspaceBubbles",
        "discoveryProfile",
        "providerVisibility",
        "feedLayouts",
        "presetInspector",
        "tagDictionaryUser",
        "emojiReactions",
    ] {
        if let Some(val) = raw.get(domain).filter(|v| !v.is_null()) {
            out[domain] = val.clone();
        }
    }
    out
}

pub fn is_empty_widget_boards(val: Option<&Value>) -> bool {
    let Some(v) = val else {
        return true;
    };
    let Some(obj) = v.as_object() else {
        return true;
    };
    if let Some(inner) = obj.get("widgetBoards").and_then(Value::as_object) {
        return inner.is_empty();
    }
    obj.is_empty()
}

pub fn unwrap_widget_boards_map(val: Option<&Value>) -> Value {
    let Some(v) = val else {
        return json!({});
    };
    let Some(obj) = v.as_object() else {
        return json!({});
    };
    if let Some(inner) = obj.get("widgetBoards").filter(|w| w.is_object()) {
        return inner.clone();
    }
    Value::Object(obj.clone())
}
