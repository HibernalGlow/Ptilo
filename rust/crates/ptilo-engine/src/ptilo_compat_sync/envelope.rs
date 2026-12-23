use super::*;

/// Builds an Original Ptilo-compatible `PtiloSyncEnvelope` (schemaVersion 4) from a
/// merged canonical snapshot and current `settingsJson` string.
pub fn build_cmp_sync_envelope_value(
    merged: &Value,
    settings_json: Option<&str>,
    now_ms: i64,
) -> Value {
    let widget_boards = unwrap_widget_boards_map(merged.get("widgetBoards"));

    let search_presets: Vec<Value> = merged
        .get("searchPresets")
        .and_then(Value::as_array)
        .map(|arr| arr.iter().map(format_preset_for_cmp).collect())
        .unwrap_or_default();

    let browse_history: Vec<Value> = merged
        .get("history")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let work_id = item.get("workId").and_then(Value::as_i64)?;
                    let mut obj = Map::new();
                    obj.insert("workId".into(), json!(work_id));
                    obj.insert(
                        "title".into(),
                        json!(item.get("title").and_then(Value::as_str).unwrap_or("")),
                    );
                    obj.insert(
                        "authorId".into(),
                        json!(item.get("authorId").and_then(Value::as_i64).unwrap_or(0)),
                    );
                    obj.insert(
                        "authorName".into(),
                        json!(item.get("authorName").and_then(Value::as_str).unwrap_or("")),
                    );
                    obj.insert(
                        "coverUrl".into(),
                        json!(item.get("coverUrl").and_then(Value::as_str).unwrap_or("")),
                    );
                    obj.insert(
                        "workType".into(),
                        json!(
                            item.get("workType")
                                .and_then(Value::as_str)
                                .unwrap_or("illust")
                        ),
                    );
                    obj.insert(
                        "pageCount".into(),
                        json!(item.get("pageCount").and_then(Value::as_i64).unwrap_or(1)),
                    );
                    obj.insert(
                        "visitedAt".into(),
                        json!(
                            item.get("visitedAt")
                                .and_then(Value::as_i64)
                                .unwrap_or(now_ms)
                        ),
                    );
                    for field in ["width", "height"] {
                        if let Some(value) = item.get(field).and_then(Value::as_i64) {
                            obj.insert(field.into(), json!(value));
                        }
                    }
                    if let Some(tags) = item.get("tags").and_then(Value::as_array)
                        && !tags.is_empty()
                    {
                        obj.insert("tags".into(), Value::Array(tags.clone()));
                    }
                    if let Some(source_id) = item
                        .get("sourceId")
                        .and_then(Value::as_str)
                        .map(str::trim)
                        .filter(|s| !s.is_empty())
                    {
                        obj.insert("sourceId".into(), json!(source_id));
                    }
                    Some(Value::Object(obj))
                })
                .collect()
        })
        .unwrap_or_default();

    let watch_later: Vec<Value> = merged
        .get("watchLater")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|item| {
                    let work_id = item.get("workId").and_then(Value::as_i64)?;
                    Some(json!({
                        "workId": work_id,
                        "workType": item.get("workType").and_then(Value::as_str).unwrap_or("illust"),
                        "title": item.get("title").and_then(Value::as_str).unwrap_or(""),
                        "authorName": item.get("authorName").and_then(Value::as_str).unwrap_or(""),
                        "coverUrl": item.get("coverUrl").and_then(Value::as_str).unwrap_or(""),
                        "addedAt": item.get("addedAt").and_then(Value::as_i64).unwrap_or(now_ms),
                    }))
                })
                .collect()
        })
        .unwrap_or_default();

    let mutes_obj = merged.get("mutes").and_then(Value::as_object);
    let muted_tags = mutes_obj
        .and_then(|m| m.get("tags"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let allow_tags = mutes_obj
        .and_then(|m| m.get("allowTags"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let muted_users = mutes_obj
        .and_then(|m| m.get("users"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let muted_works = mutes_obj
        .and_then(|m| m.get("works"))
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();

    let favorite_tags: Vec<Value> = merged
        .get("favoriteTags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| {
                    let name = v
                        .as_str()
                        .or_else(|| v.get("name").and_then(Value::as_str))
                        .or_else(|| v.get("tag").and_then(Value::as_str))?
                        .trim();
                    if name.is_empty() {
                        return None;
                    }
                    let key = v
                        .get("key")
                        .and_then(Value::as_str)
                        .map(ToOwned::to_owned)
                        .unwrap_or_else(|| name.to_ascii_lowercase());
                    let updated_at = v.get("updatedAt").and_then(Value::as_i64).unwrap_or(now_ms);
                    let deleted = v.get("deleted").and_then(Value::as_bool).unwrap_or(false);
                    Some(json!({
                        "key": key,
                        "name": name,
                        "updatedAt": updated_at,
                        "deleted": deleted,
                    }))
                })
                .collect()
        })
        .unwrap_or_default();

    let preset_works = flatten_preset_collections_to_works(
        merged
            .get("presetCollections")
            .or_else(|| merged.get("collections")),
    );
    let preset_collections = build_cmp_preset_collection_archive(&preset_works, now_ms);

    let mut env = json!({
        "schemaVersion": 4,
        "app": "Ptilo",
        "deviceId": "venire-rust",
        "exportedAt": now_ms,
        "contentFingerprint": "",
        "widgetBoards": widget_boards,
        "searchPresets": search_presets,
        "browseHistory": browse_history,
        "watchLater": watch_later,
        "mutedTags": muted_tags,
        "favoriteTags": favorite_tags,
        "mutedUsers": muted_users,
        "mutedWorks": muted_works,
    });
    if !allow_tags.is_empty() {
        env["allowTags"] = Value::Array(allow_tags);
    }
    if let Some(cf) = merged.get("curationFolders").filter(|v| {
        v.as_object().is_some_and(|o| {
            o.get("groups").and_then(Value::as_array).is_some_and(|a| !a.is_empty())
                || o.get("folders").and_then(Value::as_array).is_some_and(|a| !a.is_empty())
        })
    }) {
        env["curationFolders"] = cf.clone();
    }
    let env_settings_json = settings_json
        .filter(|s| !s.trim().is_empty())
        .map(ToOwned::to_owned)
        .or_else(|| build_shaft_settings_json_from_merged(merged, now_ms));
    if let Some(s) = env_settings_json {
        env["settingsJson"] = Value::String(s);
    }
    if let Some(gesture_cfg) = merged
        .get("settings")
        .and_then(|s| s.get("gesture.engineConfigJson"))
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        env["gestureCommandsJson"] = Value::String(gesture_cfg.to_string());
    }
    let pinned_authors = normalize_pinned_authors_array(
        merged
            .get("settings")
            .and_then(|s| s.get("bookmark.pinnedAuthors")),
    );
    if !pinned_authors.is_empty() {
        env["pinnedAuthors"] = Value::Array(pinned_authors);
    }
    if let Some(comic_arch) = merged
        .get("readerArchive")
        .and_then(reader_archive_to_cmp_comic_archive)
    {
        env["comicReaderArchive"] = comic_arch;
    }
    if let Some(pc) = preset_collections {
        env["presetCollections"] = pc;
    }
    if let Some(col) = merged.get("collections").and_then(Value::as_object) {
        let has_pools = col
            .get("pools")
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty());
        let has_bookmarks = col
            .get("sourceBookmarks")
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty());
        if has_pools || has_bookmarks {
            env["collections"] = json!({
                "pools": col.get("pools").cloned().unwrap_or_else(|| json!([])),
                "sourceBookmarks": col.get("sourceBookmarks").cloned().unwrap_or_else(|| json!([])),
            });
        }
    }
    if let Some(qr) = merged
        .get("quickReviewStates")
        .filter(|v| v.as_object().is_some_and(|m| !m.is_empty()))
    {
        env["quickReviewStates"] = qr.clone();
    }
    if let Some(ts_map) = merged
        .get("settingsUpdatedAt")
        .filter(|v| v.as_object().is_some_and(|m| !m.is_empty()))
    {
        env["settingsUpdatedAt"] = ts_map.clone();
    }
    if let Some(wb_ts) = merged.get("widgetBoardsUpdatedAt").and_then(Value::as_i64)
        && wb_ts > 0
    {
        env["widgetBoardsUpdatedAt"] = json!(wb_ts);
    }
    for domain in [
        "workspaces",
        "feedProgress",
        "keeps",
        "bookmarkStates",
        "subscriptions",
        "readerArchive",
        "workspaceBubbles",
        "discoveryProfile",
        "providerVisibility",
        "feedLayouts",
        "presetInspector",
        "tagDictionaryUser",
        "emojiReactions",
    ] {
        if let Some(val) = merged.get(domain).filter(|v| !v.is_null()) {
            env[domain] = val.clone();
        }
    }

    crate::cloud_and_oauth::strip_cloud_credentials(&mut env);
    if let Ok(raw_no_fp) = serde_json::to_string(&env) {
        let mut hasher = Sha256::new();
        hasher.update(raw_no_fp.as_bytes());
        let fp: String = hasher
            .finalize()
            .iter()
            .map(|b| format!("{b:02x}"))
            .collect();
        env["contentFingerprint"] = Value::String(fp);
    }
    env
}

fn build_shaft_settings_json_from_merged(merged: &Value, now_ms: i64) -> Option<String> {
    let mut kv = BTreeMap::new();
    if let Some(settings) = merged.get("settings").and_then(Value::as_object) {
        for (k, v) in settings {
            if k.starts_with("__") || is_sensitive_key(k) {
                continue;
            }
            let s = match v {
                Value::String(s) => s.clone(),
                Value::Bool(b) => b.to_string(),
                Value::Number(n) => n.to_string(),
                Value::Null => String::new(),
                other => other.to_string(),
            };
            kv.insert(k.clone(), s);
        }
    }
    let mut unknown = merged
        .get("settingsJson")
        .and_then(Value::as_str)
        .and_then(|raw| serde_json::from_str::<Value>(raw).ok())
        .and_then(|v| v.as_object().cloned())
        .unwrap_or_default();
    unknown.remove("ptiloAccount");
    if let Some(ext_obj) = unknown
        .get_mut("ptiloExtensions")
        .and_then(Value::as_object_mut)
    {
        for key in [
            "widgetBoards",
            "searchPresets",
            "searchHistory",
            "pinnedSearches",
            "searchHistoryByProvider",
            "pinnedSearchesByProvider",
            "lastLocalRankingPresetId",
            "presetCollectionConditions",
        ] {
            ext_obj.remove(key);
        }
    }
    let mut live_ext = Map::new();
    if let Some(presets) = merged.get("searchPresets").and_then(Value::as_array)
        && !presets.is_empty()
    {
        live_ext.insert(
            "searchPresets".into(),
            Value::Array(presets.iter().map(format_preset_for_cmp).collect()),
        );
    }
    if let Some(hist) = merged.get("searchHistory").and_then(Value::as_array) {
        let mut hist_by_prov: BTreeMap<String, Vec<String>> = BTreeMap::new();
        let mut pin_by_prov: BTreeMap<String, Vec<String>> = BTreeMap::new();
        for item in hist {
            let pid = item
                .get("providerId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv");
            let term = item
                .get("term")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if term.is_empty() {
                continue;
            }
            if item
                .get("isPinned")
                .and_then(Value::as_bool)
                .unwrap_or(false)
            {
                pin_by_prov
                    .entry(pid.to_string())
                    .or_default()
                    .push(term.to_string());
            } else {
                hist_by_prov
                    .entry(pid.to_string())
                    .or_default()
                    .push(term.to_string());
            }
        }
        if let Some(p) = hist_by_prov.get("pixiv") {
            live_ext.insert("searchHistory".into(), json!(p));
        }
        if !hist_by_prov.is_empty() {
            live_ext.insert("searchHistoryByProvider".into(), json!(hist_by_prov));
        }
        if let Some(p) = pin_by_prov.get("pixiv") {
            live_ext.insert("pinnedSearches".into(), json!(p));
        }
        if !pin_by_prov.is_empty() {
            live_ext.insert("pinnedSearchesByProvider".into(), json!(pin_by_prov));
        }
    }
    if let Some(last_id) = kv.get("search.lastLocalRankingPresetId")
        && !last_id.trim().is_empty()
    {
        live_ext.insert("lastLocalRankingPresetId".into(), json!(last_id));
    }
    if let Some(raw_cond) = kv
        .get("search.collectionConditions")
        .or_else(|| kv.get("ptiloExtensions.presetCollectionConditions"))
        && let Ok(parsed) = serde_json::from_str::<Value>(raw_cond)
        && let Some(canonical) =
            crate::settings_compat::canonicalize_collection_conditions_value(&parsed)
    {
        live_ext.insert("presetCollectionConditions".into(), canonical);
    }
    let _ = now_ms;
    let doc =
        build_shaft_settings_json_value(&kv, unknown, merged.get("widgetBoards"), live_ext, None);
    serde_json::to_string(&doc).ok()
}

fn build_cmp_preset_collection_archive(works: &[Value], now_ms: i64) -> Option<Value> {
    if works.is_empty() {
        return None;
    }
    let mut by_preset: BTreeMap<String, Vec<Value>> = BTreeMap::new();
    let mut dedup_works: BTreeMap<i64, Value> = BTreeMap::new();

    let mut external = Vec::new();
    for item in works {
        if item["nativeId"].is_string() && item["sourceId"].as_str().is_some_and(|s| s != "pixiv") {
            external.push(item);
            continue;
        }
        let pid = item
            .get("presetId")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let wid = item
            .get("workId")
            .or_else(|| item.get("id"))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        if pid.is_empty() || wid <= 0 {
            continue;
        }
        let observed = item
            .get("observedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        by_preset
            .entry(pid.to_string())
            .or_default()
            .push(json!({ "s": "pixiv", "w": wid, "la": observed }));

        let is_r18 = item.get("isR18").and_then(Value::as_bool).unwrap_or(false);
        let is_ai = item.get("isAi").and_then(Value::as_bool).unwrap_or(false);
        let pub_str = item
            .get("publishedAt")
            .or_else(|| item.get("createDate"))
            .and_then(Value::as_str)
            .unwrap_or("");
        let pub_day = pub_str.get(..10).unwrap_or("");
        let compact = json!({
            "s": "pixiv",
            "w": wid,
            "t": item.get("title").and_then(Value::as_str).unwrap_or(""),
            "au": item.get("authorId").and_then(Value::as_i64).unwrap_or(0),
            "an": item.get("authorName").and_then(Value::as_str).unwrap_or(""),
            "th": item.get("previewUrl").and_then(Value::as_str).unwrap_or(""),
            "tg": item.get("tags").cloned().unwrap_or_else(|| json!([])),
            "r": if is_r18 { 1 } else { 0 },
            "ai": if is_ai { 2 } else { 0 },
            "pd": pub_day,
            "b": item.get("bookmarks").or_else(|| item.get("totalBookmarks")).and_then(Value::as_i64).unwrap_or(0),
            "v": item.get("views").or_else(|| item.get("totalViews")).and_then(Value::as_i64).unwrap_or(0),
            "wd": item.get("width").and_then(Value::as_i64).unwrap_or(900),
            "ht": item.get("height").and_then(Value::as_i64).unwrap_or(1200),
            "pc": item.get("pageCount").and_then(Value::as_i64).unwrap_or(1),
            "o": observed,
        });
        dedup_works.insert(wid, compact);
    }

    if by_preset.is_empty() && external.is_empty() {
        return None;
    }
    let versions: Vec<Value> = by_preset
        .into_iter()
        .map(|(pid, links)| {
            json!({
                "i": format!("rust_{pid}"),
                "p": pid,
                "f": format!("rust_{pid}"),
                "c": now_ms,
                "l": links,
            })
        })
        .collect();
    let works_vec: Vec<Value> = dedup_works.into_values().collect();
    let mut archive = json!({ "v": versions, "w": works_vec });
    // CMP links only support Pixiv integer IDs. Keep other sites in the
    // existing extended array, which the restore path already understands.
    if !external.is_empty() {
        archive["presetWorks"] = json!(external);
    }
    Some(archive)
}

/// Captures live search presets, search history, pinned searches, and `lastLocalRankingPresetId`
/// from Rust SQLite tables in Shaft/CMP `ptiloExtensions` shape.
pub fn capture_live_search_extensions(conn: &Connection) -> Result<Map<String, Value>, PtiloError> {
    let mut out = Map::new();
    let presets = load_search_presets_full(conn)?;
    if !presets.is_empty() {
        out.insert(
            "searchPresets".into(),
            Value::Array(presets.iter().map(format_preset_for_cmp).collect()),
        );
    }
    if let Ok(Some(last_id)) = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = 'search.lastLocalRankingPresetId';",
            [],
            |r| r.get::<_, String>(0),
        )
        .optional()
        && !last_id.trim().is_empty()
    {
        out.insert("lastLocalRankingPresetId".into(), json!(last_id));
    }

    let terms_val = load_search_history_terms_value(conn)?;
    let mut history_by_provider: BTreeMap<String, Vec<String>> = BTreeMap::new();
    let mut pinned_by_provider: BTreeMap<String, Vec<String>> = BTreeMap::new();
    if let Some(arr) = terms_val.as_array() {
        for item in arr {
            let pid = item
                .get("providerId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv");
            let term = item
                .get("term")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if term.is_empty() {
                continue;
            }
            let pinned = item
                .get("isPinned")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            if pinned {
                pinned_by_provider
                    .entry(pid.to_string())
                    .or_default()
                    .push(term.to_string());
            } else {
                history_by_provider
                    .entry(pid.to_string())
                    .or_default()
                    .push(term.to_string());
            }
        }
    }
    if !history_by_provider.is_empty() {
        if let Some(pixiv) = history_by_provider.get("pixiv") {
            out.insert("searchHistory".into(), json!(pixiv));
        }
        out.insert("searchHistoryByProvider".into(), json!(history_by_provider));
    }
    if !pinned_by_provider.is_empty() {
        if let Some(pixiv_pin) = pinned_by_provider.get("pixiv") {
            out.insert("pinnedSearches".into(), json!(pixiv_pin));
        }
        out.insert("pinnedSearchesByProvider".into(), json!(pinned_by_provider));
    }
    let favs = load_favorite_tags(conn)?;
    if !favs.is_empty() {
        out.insert("favoriteTags".into(), json!(favs));
    }
    Ok(out)
}

#[derive(Debug, Clone, Default)]
pub struct CmpEnvelopeApplyStats {
    pub restored_settings: usize,
    pub stripped_sensitive: usize,
    pub restored_accounts: usize,
    pub imported_boards: usize,
    pub restored_search_presets: usize,
    pub restored_search_history: usize,
    pub restored_history: usize,
    pub restored_watch_later: usize,
    pub restored_mutes: usize,
    pub restored_collections: usize,
    pub restored_read_marks: usize,
}

/// Applies a normalized `PtiloSyncEnvelope` directly to SQLite (used by `ptilo-sync.json` ZIP import).
pub fn apply_cmp_envelope_domains(
    conn: &Connection,
    normalized: &Value,
    include_account: bool,
    now_ms: i64,
) -> Result<CmpEnvelopeApplyStats, PtiloError> {
    let mut stats = CmpEnvelopeApplyStats::default();

    if let Some(raw_settings) = normalized.get("settingsJson").and_then(Value::as_str)
        && !raw_settings.trim().is_empty()
    {
        let rep = crate::settings_compat::import_settings_shaft_json(
            conn,
            raw_settings,
            include_account,
            now_ms,
        )?;
        stats.restored_settings += rep.imported_count;
        stats.stripped_sensitive += rep.stripped_sensitive_count;
        stats.restored_accounts += rep.restored_accounts;
    }

    if let Some(boards) = normalized.get("widgetBoards") {
        let sanitized = sanitize_widget_boards_value(boards);
        let cnt = sanitized
            .get("widgetBoards")
            .and_then(Value::as_object)
            .map_or(0, Map::len);
        if cnt > 0 {
            let encoded = serde_json::to_string(&sanitized).map_err(serde_err)?;
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                params![encoded, now_ms],
            )
            .map_err(sql_err)?;
            stats.imported_boards = cnt;
        }
    }

    if let Some(v) = normalized.get("searchPresets")
        && let Some(arr) = v.as_array()
        && !arr.is_empty()
    {
        stats.restored_search_presets += restore_search_presets(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("searchHistory") {
        stats.restored_search_history += restore_search_history_terms(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("favoriteTags") {
        let _ = restore_favorite_tags(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("history") {
        stats.restored_history += restore_history(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("watchLater") {
        stats.restored_watch_later += restore_watch_later(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("mutes") {
        stats.restored_mutes += restore_mutes(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("presetCollections") {
        stats.restored_collections += restore_preset_collected_works_sync(conn, v, now_ms)?;
    }
    if let Some(qr) = normalized.get("quickReviewStates")
        && qr.is_object()
    {
        stats.restored_read_marks += import_quick_review_states_value(conn, qr, now_ms, true)?;
    }
    if let Some(settings_obj) = normalized.get("settings").and_then(Value::as_object) {
        for key in ["gesture.engineConfigJson", "bookmark.pinnedAuthors"] {
            if let Some(val) = settings_obj.get(key) {
                let val_str = val
                    .as_str()
                    .map(ToOwned::to_owned)
                    .unwrap_or_else(|| val.to_string());
                if !val_str.trim().is_empty() {
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                        params![key, val_str, now_ms],
                    )
                    .map_err(sql_err)?;
                    stats.restored_settings += 1;
                }
            }
        }
    }
    if let Some(v) = normalized.get("readerArchive") {
        let _ = crate::sync_backup_domains::restore_reader_archive(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("workspaces").filter(|v| !v.is_null()) {
        let _ = crate::sync_backup_domains::restore_workspaces(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("feedProgress") {
        let _ = crate::sync_backup_domains::restore_feed_progress(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("keeps") {
        let _ = crate::sync_backup_domains::restore_keeps(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("bookmarkStates") {
        let _ = crate::sync_backup_domains::restore_bookmark_states(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("subscriptions") {
        let _ = crate::sync_backup_domains::restore_subscriptions(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("workspaceBubbles") {
        let _ = crate::sync_backup_domains::restore_workspace_bubbles(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("discoveryProfile").filter(|v| !v.is_null()) {
        let _ = crate::sync_backup_domains::restore_discovery_profile(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("providerVisibility") {
        let _ = crate::sync_backup_domains::restore_provider_visibility(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("feedLayouts") {
        let _ = crate::sync_backup_domains::restore_feed_layouts(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("presetInspector") {
        let _ = crate::sync_backup_domains::restore_preset_inspector(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("emojiReactions") {
        let _ = crate::sync_backup_domains::restore_emoji_reactions(conn, v, now_ms)?;
    }
    if let Some(v) = normalized.get("curationFolders") {
        let _ = crate::curation_folders::restore_curation_folders_sync(conn, v, now_ms)?;
    }

    Ok(stats)
}
