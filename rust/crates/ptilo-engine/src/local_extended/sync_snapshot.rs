use super::*;

pub fn build_cloud_sync_snapshot_json(
    conn: &Connection,
    now_ms: i64,
) -> Result<String, PtiloError> {
    let cfg = load_sync_config(conn)?;
    let flags =
        crate::sync_backup_domains::SyncIncludeFlags::from_config_and_params(&cfg, &json!({}));
    let mut payload = json!({
        "version": 2,
        "timestamp": now_ms,
    });
    if flags.settings {
        let settings = load_non_sensitive_settings(conn)?;
        payload["settings"] = serde_json::to_value(settings).map_err(|e| PtiloError::Internal {
            message: e.to_string(),
        })?;
    }
    if flags.widget_layouts {
        let boards_raw = load_widget_boards_json(conn)?;
        let boards: Value = serde_json::from_str(&boards_raw).unwrap_or_else(|_| json!({}));
        payload["widgetBoards"] = boards;
    }
    if flags.search_presets {
        payload["searchPresets"] = crate::sync_backup_domains::load_search_presets_value(conn)?;
        payload["searchHistory"] =
            crate::sync_backup_domains::load_search_history_terms_value(conn)?;
        payload["favoriteTags"] = crate::sync_backup_domains::load_favorite_tags_value(conn)?;
        payload["presetCollections"] = json!({
            "presetWorks": crate::search_presets_and_ranking::load_all_preset_collected_works_sync(conn)?
        });
    }
    if flags.history {
        payload["history"] = crate::sync_backup_domains::load_history_value(conn)?;
    }
    if flags.watch_later {
        payload["watchLater"] = crate::sync_backup_domains::load_watch_later_value(conn)?;
    }
    if flags.mutes {
        payload["mutes"] = crate::sync_backup_domains::load_mutes_value(conn)?;
    }
    if flags.collections {
        payload["collections"] = crate::sync_backup_domains::load_collections_value(conn)?;
    }
    if flags.history || flags.settings {
        let qr_map = crate::ptilo_compat_sync::export_quick_review_states_map(conn)?;
        if !qr_map.is_empty() {
            payload["quickReviewStates"] = Value::Object(qr_map);
        }
    }
    serde_json::to_string(&payload).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })
}

pub fn load_sync_base_snapshot(conn: &Connection) -> Result<Option<String>, PtiloError> {
    conn.query_row(
        "SELECT value FROM ptilo_settings_kv WHERE key = '__sync_base_snapshot__';",
        [],
        |r| r.get(0),
    )
    .optional()
    .map_err(sql_err)
}

pub fn save_sync_base_snapshot(
    conn: &Connection,
    snapshot_json: &str,
    now_ms: i64,
) -> Result<(), PtiloError> {
    conn.execute(
        "INSERT INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__sync_base_snapshot__', ?1, ?2) \
         ON CONFLICT(key) DO UPDATE SET value = excluded.value, updatedAt = excluded.updatedAt \
         WHERE ptilo_settings_kv.value <> excluded.value;",
        params![snapshot_json, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

pub fn apply_merged_sync_snapshot(
    conn: &Connection,
    merged: &Value,
    now_ms: i64,
) -> Result<(), PtiloError> {
    if let Some(plan) = merged
        .get(crate::cloud_and_oauth::DELTA_APPLY_KEY)
        .and_then(Value::as_object)
    {
        let tx = conn.unchecked_transaction().map_err(sql_err)?;
        let mut changes = serde_json::Map::new();
        for name in plan
            .keys()
            .filter(|name| !matches!(name.as_str(), "history" | "quickReviewStates"))
        {
            if let Some(value) = merged.get(name) {
                changes.insert(name.to_owned(), value.clone());
            }
        }
        apply_snapshot_domains(&tx, &Value::Object(changes), now_ms, true)?;
        if let Some(prior) = plan.get("history") {
            crate::sync_backup_domains::apply_sync_history(&tx, prior, &merged["history"], now_ms)?;
        }
        if let Some(prior) = plan.get("quickReviewStates") {
            let current = Value::Object(crate::ptilo_compat_sync::export_quick_review_states_map(
                &tx,
            )?);
            let remote = &merged["quickReviewStates"];
            let value = if &current == prior
                || (prior.is_null() && current.as_object().unwrap().is_empty())
            {
                remote.clone()
            } else {
                // Changes made on this device while WebDAV was in flight still
                // participate in the next sync rather than being lost locally.
                crate::ptilo_compat_sync::merge_quick_review_state_maps(&current, remote, 0)
            };
            crate::ptilo_compat_sync::import_quick_review_states_value(&tx, &value, now_ms, false)?;
        }
        let mut base = merged.clone();
        base.as_object_mut()
            .unwrap()
            .remove(crate::cloud_and_oauth::DELTA_APPLY_KEY);
        save_sync_base_snapshot(&tx, &base.to_string(), now_ms)?;
        return tx.commit().map_err(sql_err);
    }
    apply_snapshot_domains(conn, merged, now_ms, false)?;
    save_sync_base_snapshot(conn, &merged.to_string(), now_ms)
}

fn apply_snapshot_domains(
    conn: &Connection,
    merged: &Value,
    now_ms: i64,
    delta: bool,
) -> Result<(), PtiloError> {
    if let Some(raw_settings_json) = merged.get("settingsJson").and_then(Value::as_str)
        && !raw_settings_json.trim().is_empty()
    {
        let _ = crate::settings_compat::import_settings_shaft_json(
            conn,
            raw_settings_json,
            false,
            now_ms,
        );
    }
    let mut deferred_ext: Option<serde_json::Map<String, Value>> = None;
    if let Some(settings) = merged.get("settings").and_then(Value::as_object) {
        for (k, v) in settings {
            if k.starts_with("__") || is_sensitive_key(k) {
                continue;
            }
            if k == "ptiloExtensions" && !delta {
                let parsed = match v {
                    Value::Object(m) => Some(m.clone()),
                    Value::String(s) => serde_json::from_str::<Value>(s)
                        .ok()
                        .and_then(|val| val.as_object().cloned()),
                    _ => None,
                };
                if let Some(ext) = parsed {
                    deferred_ext = Some(ext);
                }
            }
            let val_str = v
                .as_str()
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| v.to_string());
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                params![k, val_str, now_ms],
            )
            .map_err(sql_err)?;
        }
    }
    if let Some(ext) = deferred_ext {
        let _ = crate::ptilo_compat_sync::extract_and_restore_from_ptilo_extensions(
            conn, &ext, now_ms, false,
        );
    }
    if let Some(boards) = merged.get("widgetBoards") {
        let sanitized = crate::settings_compat::sanitize_widget_boards_value(boards);
        let has_sanitized = sanitized
            .get("widgetBoards")
            .and_then(Value::as_object)
            .is_some_and(|m| !m.is_empty());
        let to_store = if has_sanitized { &sanitized } else { boards };
        let encoded = serde_json::to_string(to_store).map_err(|e| PtiloError::Internal {
            message: e.to_string(),
        })?;
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
            params![encoded, now_ms],
        )
        .map_err(sql_err)?;
    }
    // Legacy imports are best-effort. The delta base must not advance after
    // a failed write, or its change detector will consider unapplied data saved.
    let applied = |result: Result<usize, PtiloError>| {
        if delta { result.map(|_| ()) } else { Ok(()) }
    };
    if let Some(v) = merged.get("searchPresets") {
        applied(crate::sync_backup_domains::restore_search_presets(
            conn, v, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_search_presets(conn, v);
    }
    if let Some(v) = merged.get("searchHistory") {
        applied(crate::sync_backup_domains::restore_search_history_terms(
            conn, v, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_search_history_terms(conn, v);
    }
    if let Some(v) = merged.get("favoriteTags") {
        applied(crate::search_presets_and_ranking::restore_favorite_tags(
            conn, v, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_favorite_tags(conn, v);
    }
    if let Some(v) = merged
        .get("history")
        .or_else(|| merged.get("browseHistory"))
    {
        let _ = crate::sync_backup_domains::restore_history(conn, v, now_ms);
        if !delta {
            let _ = crate::sync_backup_domains::prune_synced_history(conn, v);
        }
    }
    if let Some(v) = merged.get("watchLater") {
        applied(crate::sync_backup_domains::restore_watch_later(
            conn, v, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_watch_later(conn, v);
    }
    if let Some(v) = merged.get("mutes") {
        applied(crate::sync_backup_domains::restore_mutes(conn, v, now_ms))?;
        let _ = crate::sync_backup_domains::prune_synced_mutes(conn, v);
    } else if merged.get("mutedTags").is_some()
        || merged.get("mutedUsers").is_some()
        || merged.get("mutedWorks").is_some()
    {
        let mutes_obj = json!({
            "tags": merged.get("mutedTags").cloned().unwrap_or_else(|| json!([])),
            "users": merged.get("mutedUsers").cloned().unwrap_or_else(|| json!([])),
            "works": merged.get("mutedWorks").cloned().unwrap_or_else(|| json!([])),
        });
        let _ = crate::sync_backup_domains::restore_mutes(conn, &mutes_obj, now_ms);
        let _ = crate::sync_backup_domains::prune_synced_mutes(conn, &mutes_obj);
    }
    if let Some(v) = merged.get("collections") {
        applied(crate::sync_backup_domains::restore_collections(
            conn, v, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_collections(conn, v);
    }
    if let Some(v) = merged.get("presetCollections").or_else(|| {
        merged
            .get("domains")
            .and_then(|d| d.get("presetCollections"))
    }) {
        applied(
            crate::search_presets_and_ranking::restore_preset_collected_works_sync(conn, v, now_ms),
        )?;
    }
    if let Some(v) = merged.get("quickReviewStates")
        && v.is_object()
    {
        crate::ptilo_compat_sync::import_quick_review_states_value(conn, v, now_ms, true)?;
    }
    Ok(())
}
