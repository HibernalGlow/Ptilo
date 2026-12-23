use super::*;

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct SyncApplyReport {
    /// True if at least one local domain or setting key was mutated in SQLite while
    /// the cloud sync network round-trip was in flight. Those local mutations are
    /// preserved and kept out of the sync base so the next sync pushes them.
    pub local_dirty_during_sync: bool,
    /// Non-sensitive setting keys whose existing local value was replaced by the
    /// merged cloud value during this apply: `(key, previous_local, applied)`.
    /// Lets hosts surface destructive background overwrites (e.g. PREFER_REMOTE).
    pub overwritten_settings: Vec<(String, String, String)>,
}

pub fn build_cloud_sync_snapshot_json(
    conn: &Connection,
    now_ms: i64,
) -> Result<String, PtiloError> {
    build_cloud_sync_snapshot_json_with_dict(conn, None, now_ms)
}

pub fn build_cloud_sync_snapshot_json_with_dict(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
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
        let settings_with_ts = load_non_sensitive_settings_with_ts(conn)?;
        let mut settings_map = serde_json::Map::new();
        let mut ts_map = serde_json::Map::new();
        for (k, (v, ts)) in settings_with_ts {
            settings_map.insert(k.clone(), Value::String(v));
            if ts > 0 {
                ts_map.insert(k, json!(ts));
            }
        }
        payload["settings"] = Value::Object(settings_map);
        if !ts_map.is_empty() {
            payload["settingsUpdatedAt"] = Value::Object(ts_map);
        }
        let workspaces = crate::sync_backup_domains::load_workspaces_value(conn)?;
        if !workspaces.is_null() {
            payload["workspaces"] = workspaces;
        }
        payload["workspaceBubbles"] =
            crate::sync_backup_domains::load_workspace_bubbles_value(conn)?;
        let discovery_profile = crate::sync_backup_domains::load_discovery_profile_value(conn)?;
        if !discovery_profile.is_null() {
            payload["discoveryProfile"] = discovery_profile;
        }
        payload["providerVisibility"] =
            crate::sync_backup_domains::load_provider_visibility_value(conn)?;
        payload["feedLayouts"] = crate::sync_backup_domains::load_feed_layouts_value(conn)?;
    }
    if flags.widget_layouts {
        let (boards_raw, boards_ts) = load_widget_boards_with_ts(conn)?;
        let boards: Value = serde_json::from_str(&boards_raw).unwrap_or_else(|_| json!({}));
        payload["widgetBoards"] = boards;
        if boards_ts > 0 {
            payload["widgetBoardsUpdatedAt"] = json!(boards_ts);
        }
    }
    if flags.search_presets {
        payload["searchPresets"] = crate::sync_backup_domains::load_search_presets_value(conn)?;
        payload["searchHistory"] =
            crate::sync_backup_domains::load_search_history_terms_value(conn)?;
        payload["favoriteTags"] = crate::sync_backup_domains::load_favorite_tags_value(conn)?;
        payload["presetCollections"] = json!({
            "presetWorks": crate::search_presets_and_ranking::load_all_preset_collected_works_sync(conn)?
        });
        payload["presetInspector"] = crate::sync_backup_domains::load_preset_inspector_value(conn)?;
    }
    if flags.history {
        payload["history"] = crate::sync_backup_domains::load_history_value(conn)?;
        payload["feedProgress"] = crate::sync_backup_domains::load_feed_progress_value(conn)?;
        payload["readerArchive"] = crate::sync_backup_domains::load_reader_archive_value(conn)?;
    }
    if flags.watch_later {
        payload["watchLater"] = crate::sync_backup_domains::load_watch_later_value(conn)?;
    }
    if flags.mutes {
        payload["mutes"] = crate::sync_backup_domains::load_mutes_value(conn)?;
    }
    if flags.collections {
        payload["collections"] = crate::sync_backup_domains::load_collections_value(conn)?;
        payload["keeps"] = crate::sync_backup_domains::load_keeps_value(conn)?;
        payload["bookmarkStates"] = crate::sync_backup_domains::load_bookmark_states_value(conn)?;
        payload["subscriptions"] = crate::sync_backup_domains::load_subscriptions_value(conn)?;
        if let Some(cf) = crate::sync_backup_domains::load_curation_folders_sync_value(conn)? {
            payload["curationFolders"] = cf;
        }
    }
    if flags.history || flags.settings {
        let qr_map = crate::ptilo_compat_sync::export_quick_review_states_map(conn)?;
        if !qr_map.is_empty() {
            payload["quickReviewStates"] = Value::Object(qr_map);
        }
    }
    if flags.tag_dictionary
        && let Some(d) = dict
    {
        payload["tagDictionaryUser"] =
            crate::sync_backup_domains::load_tag_dictionary_user_value(d)?;
    }
    if flags.emoji_reactions {
        payload["emojiReactions"] = crate::sync_backup_domains::load_emoji_reactions_value(conn)?;
    }
    crate::cloud_and_oauth::strip_cloud_credentials(&mut payload);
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

pub fn load_sync_local_base_snapshot(conn: &Connection) -> Result<Option<String>, PtiloError> {
    conn.query_row(
        "SELECT value FROM ptilo_settings_kv WHERE key = '__sync_local_base_snapshot__';",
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

fn save_sync_local_base_snapshot(
    conn: &Connection,
    snapshot_json: Option<&str>,
    now_ms: i64,
) -> Result<(), PtiloError> {
    match snapshot_json {
        Some(raw) => {
            conn.execute(
                "INSERT INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__sync_local_base_snapshot__', ?1, ?2) \
                 ON CONFLICT(key) DO UPDATE SET value = excluded.value, updatedAt = excluded.updatedAt \
                 WHERE ptilo_settings_kv.value <> excluded.value;",
                params![raw, now_ms],
            )
            .map_err(sql_err)?;
        }
        None => {
            conn.execute(
                "DELETE FROM ptilo_settings_kv WHERE key = '__sync_local_base_snapshot__';",
                [],
            )
            .map_err(sql_err)?;
        }
    }
    Ok(())
}

pub fn load_sync_hlc_watermark(conn: &Connection) -> Result<i64, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__sync_hlc_watermark__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(raw.and_then(|s| s.parse::<i64>().ok()).unwrap_or(0))
}

pub fn save_sync_hlc_watermark(
    conn: &Connection,
    watermark_ms: i64,
    now_ms: i64,
) -> Result<(), PtiloError> {
    if watermark_ms <= 0 {
        return Ok(());
    }
    conn.execute(
        "INSERT INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__sync_hlc_watermark__', ?1, ?2) \
         ON CONFLICT(key) DO UPDATE SET value = excluded.value, updatedAt = excluded.updatedAt \
         WHERE CAST(ptilo_settings_kv.value AS INTEGER) < CAST(excluded.value AS INTEGER);",
        params![watermark_ms.to_string(), now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

pub fn apply_merged_sync_snapshot(
    conn: &Connection,
    merged: &Value,
    now_ms: i64,
) -> Result<(), PtiloError> {
    apply_merged_sync_snapshot_guarded_with_dict(conn, None, None, merged, now_ms).map(|_| ())
}

pub fn apply_merged_sync_snapshot_with_dict(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    merged: &Value,
    now_ms: i64,
) -> Result<(), PtiloError> {
    apply_merged_sync_snapshot_guarded_with_dict(conn, dict, None, merged, now_ms).map(|_| ())
}

pub fn apply_merged_sync_snapshot_guarded(
    conn: &Connection,
    captured_local: Option<&Value>,
    merged: &Value,
    now_ms: i64,
) -> Result<SyncApplyReport, PtiloError> {
    apply_merged_sync_snapshot_guarded_with_dict(conn, None, captured_local, merged, now_ms)
}

/// Transactionally applies a merged cloud sync snapshot to SQLite while guarding against
/// overwriting or pruning any local edits that happened while the sync request was in flight.
///
/// When `captured_local` (the local snapshot taken before the network round-trip) is provided
/// — or when delta mode supplies per-domain `prior` values in `DELTA_APPLY_KEY` — any key or
/// domain that changed locally since capture is preserved (or re-merged with local winning ties)
/// and `SyncApplyReport::local_dirty_during_sync` is set to `true` so the caller can schedule
/// an immediate follow-up push.
pub fn apply_merged_sync_snapshot_guarded_with_dict(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    captured_local: Option<&Value>,
    merged: &Value,
    now_ms: i64,
) -> Result<SyncApplyReport, PtiloError> {
    let tx = conn.unchecked_transaction().map_err(sql_err)?;
    let mut report = SyncApplyReport::default();

    // Safety net (Insurance 1): archive the pre-sync local snapshot before applying
    // any merged/remote cloud changes so the user can always roll back to prior state.
    if let Some(captured) = captured_local {
        let _ = super::sync_safety::save_pre_sync_backup(&tx, captured, "pre_sync_apply", now_ms);
    }

    if let Some(plan) = merged
        .get(crate::cloud_and_oauth::DELTA_APPLY_KEY)
        .and_then(Value::as_object)
    {
        let mut effective_base = merged.clone();
        if let Some(obj) = effective_base.as_object_mut() {
            obj.remove(crate::cloud_and_oauth::DELTA_APPLY_KEY);
        }

        let mut changes = serde_json::Map::new();
        let mut prior_map = serde_json::Map::new();
        for (name, plan_prior) in plan {
            if matches!(name.as_str(), "history" | "quickReviewStates") {
                continue;
            }
            if let Some(value) = merged.get(name) {
                changes.insert(name.to_owned(), value.clone());
                let resolved_prior = if !plan_prior.is_null() {
                    Some(plan_prior.clone())
                } else {
                    captured_local.and_then(|c| c.get(name)).cloned()
                };
                if let Some(p) = resolved_prior {
                    prior_map.insert(name.to_owned(), p);
                }
            }
        }
        if let Some(ts_map) = merged.get("settingsUpdatedAt") {
            changes.insert("settingsUpdatedAt".into(), ts_map.clone());
        }
        if let Some(wb_ts) = merged.get("widgetBoardsUpdatedAt") {
            changes.insert("widgetBoardsUpdatedAt".into(), wb_ts.clone());
        }
        let prior_val = if prior_map.is_empty() {
            captured_local.cloned()
        } else {
            Some(Value::Object(prior_map))
        };
        apply_snapshot_domains_guarded(
            &tx,
            dict,
            prior_val.as_ref(),
            &Value::Object(changes),
            &mut effective_base,
            now_ms,
            true,
            &mut report,
        )?;

        if let Some(prior) = plan.get("history") {
            let current_before = crate::sync_backup_domains::load_history_value(&tx)?;
            if &current_before != prior {
                report.local_dirty_during_sync = true;
            }
            crate::sync_backup_domains::apply_sync_history(&tx, prior, &merged["history"], now_ms)?;
        }
        if let Some(prior) = plan.get("quickReviewStates") {
            let current = Value::Object(crate::ptilo_compat_sync::export_quick_review_states_map(
                &tx,
            )?);
            let remote = &merged["quickReviewStates"];
            let unchanged = &current == prior
                || (prior.is_null() && current.as_object().is_some_and(|m| m.is_empty()));
            let value = if unchanged {
                remote.clone()
            } else {
                report.local_dirty_during_sync = true;
                crate::ptilo_compat_sync::merge_quick_review_state_maps(&current, remote, 0)
            };
            crate::ptilo_compat_sync::import_quick_review_states_value(&tx, &value, now_ms, false)?;
        }
        save_sync_base_snapshot(&tx, &effective_base.to_string(), now_ms)?;
        let local_base = if !report.local_dirty_during_sync {
            Some(build_cloud_sync_snapshot_json_with_dict(&tx, dict, now_ms)?)
        } else {
            None
        };
        save_sync_local_base_snapshot(&tx, local_base.as_deref(), now_ms)?;
        tx.commit().map_err(sql_err)?;
        return Ok(report);
    }

    let mut effective_base = merged.clone();
    apply_snapshot_domains_guarded(
        &tx,
        dict,
        captured_local,
        merged,
        &mut effective_base,
        now_ms,
        false,
        &mut report,
    )?;
    save_sync_base_snapshot(&tx, &effective_base.to_string(), now_ms)?;
    // Anchor pending-change counting to the canonical post-apply local snapshot
    // when no in-flight local edits occurred, while keeping `__sync_base_snapshot__`
    // in remote-compatible merged shape for three-way merge NO_OP stability.
    let local_base = if !report.local_dirty_during_sync {
        Some(build_cloud_sync_snapshot_json_with_dict(&tx, dict, now_ms)?)
    } else {
        None
    };
    save_sync_local_base_snapshot(&tx, local_base.as_deref(), now_ms)?;
    tx.commit().map_err(sql_err)?;
    Ok(report)
}

fn load_current_domain_value(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    domain: &str,
) -> Result<Value, PtiloError> {
    match domain {
        "searchPresets" => crate::sync_backup_domains::load_search_presets_value(conn),
        "searchHistory" => crate::sync_backup_domains::load_search_history_terms_value(conn),
        "favoriteTags" => crate::sync_backup_domains::load_favorite_tags_value(conn),
        "history" => crate::sync_backup_domains::load_history_value(conn),
        "watchLater" => crate::sync_backup_domains::load_watch_later_value(conn),
        "mutes" => crate::sync_backup_domains::load_mutes_value(conn),
        "collections" => crate::sync_backup_domains::load_collections_value(conn),
        "curationFolders" => crate::sync_backup_domains::load_curation_folders_value(conn),
        "presetCollections" => Ok(json!({
            "presetWorks": crate::search_presets_and_ranking::load_all_preset_collected_works_sync(conn)?
        })),
        "workspaces" => crate::sync_backup_domains::load_workspaces_value(conn),
        "feedProgress" => crate::sync_backup_domains::load_feed_progress_value(conn),
        "keeps" => crate::sync_backup_domains::load_keeps_value(conn),
        "bookmarkStates" => crate::sync_backup_domains::load_bookmark_states_value(conn),
        "subscriptions" => crate::sync_backup_domains::load_subscriptions_value(conn),
        "readerArchive" => crate::sync_backup_domains::load_reader_archive_value(conn),
        "workspaceBubbles" => crate::sync_backup_domains::load_workspace_bubbles_value(conn),
        "discoveryProfile" => crate::sync_backup_domains::load_discovery_profile_value(conn),
        "providerVisibility" => crate::sync_backup_domains::load_provider_visibility_value(conn),
        "feedLayouts" => crate::sync_backup_domains::load_feed_layouts_value(conn),
        "presetInspector" => crate::sync_backup_domains::load_preset_inspector_value(conn),
        "tagDictionaryUser" => match dict {
            Some(d) => crate::sync_backup_domains::load_tag_dictionary_user_value(d),
            None => Ok(Value::Null),
        },
        "emojiReactions" => crate::sync_backup_domains::load_emoji_reactions_value(conn),
        _ => Ok(Value::Null),
    }
}

fn resolve_in_flight_collection(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    domain: &str,
    captured_local: Option<&Value>,
    target: &Value,
    report: &mut SyncApplyReport,
) -> Result<Value, PtiloError> {
    let Some(captured) = captured_local else {
        return Ok(target.clone());
    };
    let current = load_current_domain_value(conn, dict, domain)?;
    let prior = captured.get(domain);
    let unchanged = match prior {
        Some(p) => p == &current,
        None => {
            current.is_null()
                || current.as_array().is_some_and(Vec::is_empty)
                || current.as_object().is_some_and(|m| m.is_empty())
        }
    };
    if unchanged {
        return Ok(target.clone());
    }
    report.local_dirty_during_sync = true;
    // Re-merge with base = captured, local = current (in-flight local edits), remote = target,
    // preferring local on any tie so recent local edits are never clobbered.
    let (remerged, _, _, _) = crate::ptilo_compat_sync::merge_domain_three_way(
        domain,
        prior,
        Some(&current),
        Some(target),
        false,
    );
    Ok(remerged.unwrap_or(current))
}

#[allow(clippy::too_many_arguments)]
fn apply_snapshot_domains_guarded(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    captured_local: Option<&Value>,
    merged: &Value,
    effective_base: &mut Value,
    now_ms: i64,
    delta: bool,
    report: &mut SyncApplyReport,
) -> Result<(), PtiloError> {
    // Only apply raw `settingsJson` fallback when there is no captured_local guard
    // (e.g., initial ZIP/legacy import). During live sync, canonical per-key `settings`
    // below handles every key safely with in-flight CAS checks.
    if captured_local.is_none()
        && let Some(raw_settings_json) = merged.get("settingsJson").and_then(Value::as_str)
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
        let current_settings = if captured_local.is_some() {
            Some(load_non_sensitive_settings_with_ts(conn)?)
        } else {
            None
        };
        let captured_settings = captured_local
            .and_then(|c| c.get("settings"))
            .and_then(Value::as_object);
        let merged_ts_map = merged.get("settingsUpdatedAt").and_then(Value::as_object);

        for (k, v) in settings {
            if k.starts_with("__") || is_sensitive_key(k) {
                continue;
            }
            // In-flight CAS guard: if this setting key was edited locally while sync was
            // in flight, preserve the local value and keep base at the captured value so
            // the next sync pushes the local edit to the cloud.
            if let Some(cur_map) = current_settings.as_ref() {
                let cur_val = cur_map.get(k).map(|(s, _)| Value::String(s.clone()));
                let cap_val = captured_settings.and_then(|m| m.get(k));
                if !crate::cloud_and_oauth::settings_value_eq(cur_val.as_ref(), cap_val) {
                    report.local_dirty_during_sync = true;
                    if let Some(base_settings) = effective_base
                        .get_mut("settings")
                        .and_then(Value::as_object_mut)
                    {
                        match cap_val {
                            Some(cv) => {
                                base_settings.insert(k.clone(), cv.clone());
                            }
                            None => {
                                base_settings.remove(k);
                            }
                        }
                    }
                    continue;
                }
                if crate::cloud_and_oauth::settings_value_eq(cur_val.as_ref(), Some(v)) {
                    continue;
                }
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
            if let Some(cur_map) = current_settings.as_ref()
                && let Some((prev, _)) = cur_map.get(k)
                && prev != &val_str
            {
                report
                    .overwritten_settings
                    .push((k.clone(), prev.clone(), val_str.clone()));
            }
            let write_ts = merged_ts_map
                .and_then(|m| m.get(k))
                .and_then(Value::as_i64)
                .filter(|ts| *ts > 0)
                .unwrap_or(now_ms);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                params![k, val_str, write_ts],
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
        let (current_raw, _) = load_widget_boards_with_ts(conn)?;
        let current_val: Value = serde_json::from_str(&current_raw).unwrap_or_else(|_| json!({}));
        let current_canonical =
            crate::cloud_and_oauth::canonical_widget_boards_map(Some(&current_val));
        let mut skip_boards = false;
        if let Some(captured) = captured_local {
            let captured_boards = captured.get("widgetBoards");
            let captured_canonical =
                crate::cloud_and_oauth::canonical_widget_boards_map(captured_boards);
            if captured_canonical != current_canonical {
                report.local_dirty_during_sync = true;
                skip_boards = true;
                if let Some(base_obj) = effective_base.as_object_mut() {
                    match captured_boards {
                        Some(cb) => {
                            base_obj.insert("widgetBoards".into(), cb.clone());
                        }
                        None => {
                            base_obj.remove("widgetBoards");
                        }
                    }
                }
            }
        }
        if !skip_boards {
            let sanitized = crate::settings_compat::sanitize_widget_boards_value(boards);
            let has_sanitized = sanitized
                .get("widgetBoards")
                .and_then(Value::as_object)
                .is_some_and(|m| !m.is_empty());
            let to_store = if has_sanitized { &sanitized } else { boards };
            let target_canonical =
                crate::cloud_and_oauth::canonical_widget_boards_map(Some(to_store));
            if let Some(base_obj) = effective_base.as_object_mut() {
                base_obj.insert("widgetBoards".into(), to_store.clone());
            }
            if current_canonical != target_canonical {
                let encoded =
                    serde_json::to_string(to_store).map_err(|e| PtiloError::Internal {
                        message: e.to_string(),
                    })?;
                let wb_ts = merged
                    .get("widgetBoardsUpdatedAt")
                    .and_then(Value::as_i64)
                    .filter(|ts| *ts > 0)
                    .unwrap_or(now_ms);
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                    params![encoded, wb_ts],
                )
                .map_err(sql_err)?;
            }
        }
    }
    // Legacy imports are best-effort. The delta base must not advance after
    // a failed write, or its change detector will consider unapplied data saved.
    let applied = |result: Result<usize, PtiloError>| {
        if delta { result.map(|_| ()) } else { Ok(()) }
    };
    if let Some(v) = merged.get("searchPresets") {
        let safe =
            resolve_in_flight_collection(conn, dict, "searchPresets", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_search_presets(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_search_presets(conn, &safe);
    }
    if let Some(v) = merged.get("searchHistory") {
        let safe =
            resolve_in_flight_collection(conn, dict, "searchHistory", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_search_history_terms(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_search_history_terms(conn, &safe);
    }
    if let Some(v) = merged.get("favoriteTags") {
        let safe =
            resolve_in_flight_collection(conn, dict, "favoriteTags", captured_local, v, report)?;
        applied(crate::search_presets_and_ranking::restore_favorite_tags(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_favorite_tags(conn, &safe);
    }
    if let Some(v) = merged
        .get("history")
        .or_else(|| merged.get("browseHistory"))
    {
        if let Some(captured) = captured_local {
            let prior = captured
                .get("history")
                .cloned()
                .unwrap_or_else(|| json!([]));
            let current = crate::sync_backup_domains::load_history_value(conn)?;
            if current != prior {
                report.local_dirty_during_sync = true;
            }
            crate::sync_backup_domains::apply_sync_history(conn, &prior, v, now_ms)?;
        } else {
            let _ = crate::sync_backup_domains::restore_history(conn, v, now_ms);
            if !delta {
                let _ = crate::sync_backup_domains::prune_synced_history(conn, v);
            }
        }
    }
    if let Some(v) = merged.get("watchLater") {
        let safe =
            resolve_in_flight_collection(conn, dict, "watchLater", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_watch_later(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_watch_later(conn, &safe);
    }
    if let Some(v) = merged.get("mutes") {
        let safe = resolve_in_flight_collection(conn, dict, "mutes", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_mutes(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_mutes(conn, &safe);
    } else if merged.get("mutedTags").is_some()
        || merged.get("mutedUsers").is_some()
        || merged.get("mutedWorks").is_some()
    {
        let mutes_obj = json!({
            "tags": merged.get("mutedTags").cloned().unwrap_or_else(|| json!([])),
            "users": merged.get("mutedUsers").cloned().unwrap_or_else(|| json!([])),
            "works": merged.get("mutedWorks").cloned().unwrap_or_else(|| json!([])),
        });
        let safe =
            resolve_in_flight_collection(conn, dict, "mutes", captured_local, &mutes_obj, report)?;
        let _ = crate::sync_backup_domains::restore_mutes(conn, &safe, now_ms);
        let _ = crate::sync_backup_domains::prune_synced_mutes(conn, &safe);
    }
    if let Some(v) = merged.get("collections") {
        let safe =
            resolve_in_flight_collection(conn, dict, "collections", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_collections(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_collections(conn, &safe);
    }
    if let Some(v) = merged.get("curationFolders") {
        let safe = resolve_in_flight_collection(
            conn,
            dict,
            "curationFolders",
            captured_local,
            v,
            report,
        )?;
        applied(crate::sync_backup_domains::restore_curation_folders_sync(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_curation_folders(conn, &safe);
    }
    if let Some(v) = merged.get("presetCollections").or_else(|| {
        merged
            .get("domains")
            .and_then(|d| d.get("presetCollections"))
    }) {
        let safe = resolve_in_flight_collection(
            conn,
            dict,
            "presetCollections",
            captured_local,
            v,
            report,
        )?;
        applied(
            crate::search_presets_and_ranking::restore_preset_collected_works_sync(
                conn, &safe, now_ms,
            ),
        )?;
    }
    if let Some(v) = merged.get("quickReviewStates")
        && v.is_object()
    {
        if let Some(captured) = captured_local {
            let current = Value::Object(crate::ptilo_compat_sync::export_quick_review_states_map(
                conn,
            )?);
            let prior = captured.get("quickReviewStates");
            let unchanged = match prior {
                Some(p) => p == &current,
                None => current.as_object().is_some_and(|m| m.is_empty()),
            };
            if !unchanged {
                report.local_dirty_during_sync = true;
            }
        }
        crate::ptilo_compat_sync::import_quick_review_states_value(conn, v, now_ms, true)?;
    }
    if let Some(v) = merged.get("workspaces") {
        let safe =
            resolve_in_flight_collection(conn, dict, "workspaces", captured_local, v, report)?;
        if !safe.is_null() {
            applied(crate::sync_backup_domains::restore_workspaces(
                conn, &safe, now_ms,
            ))?;
        }
    }
    if let Some(v) = merged.get("feedProgress") {
        let safe =
            resolve_in_flight_collection(conn, dict, "feedProgress", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_feed_progress(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_feed_progress(conn, &safe);
    }
    if let Some(v) = merged.get("keeps") {
        let safe = resolve_in_flight_collection(conn, dict, "keeps", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_keeps(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_keeps(conn, &safe);
    }
    if let Some(v) = merged.get("bookmarkStates") {
        let safe =
            resolve_in_flight_collection(conn, dict, "bookmarkStates", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_bookmark_states(
            conn, &safe, now_ms,
        ))?;
    }
    if let Some(v) = merged.get("subscriptions") {
        let safe =
            resolve_in_flight_collection(conn, dict, "subscriptions", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_subscriptions(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_subscriptions(conn, &safe);
    }
    if let Some(v) = merged.get("readerArchive") {
        let safe =
            resolve_in_flight_collection(conn, dict, "readerArchive", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_reader_archive(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_reader_archive(conn, &safe);
    }
    if let Some(v) = merged.get("workspaceBubbles") {
        let safe = resolve_in_flight_collection(
            conn,
            dict,
            "workspaceBubbles",
            captured_local,
            v,
            report,
        )?;
        applied(crate::sync_backup_domains::restore_workspace_bubbles(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_workspace_bubbles(conn, &safe);
    }
    if let Some(v) = merged.get("discoveryProfile") {
        let safe = resolve_in_flight_collection(
            conn,
            dict,
            "discoveryProfile",
            captured_local,
            v,
            report,
        )?;
        if !safe.is_null() {
            applied(crate::sync_backup_domains::restore_discovery_profile(
                conn, &safe, now_ms,
            ))?;
        }
    }
    if let Some(v) = merged.get("providerVisibility") {
        let safe = resolve_in_flight_collection(
            conn,
            dict,
            "providerVisibility",
            captured_local,
            v,
            report,
        )?;
        applied(crate::sync_backup_domains::restore_provider_visibility(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_provider_visibility(conn, &safe);
    }
    if let Some(v) = merged.get("feedLayouts") {
        let safe =
            resolve_in_flight_collection(conn, dict, "feedLayouts", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_feed_layouts(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_feed_layouts(conn, &safe);
    }
    if let Some(v) = merged.get("presetInspector") {
        let safe =
            resolve_in_flight_collection(conn, dict, "presetInspector", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_preset_inspector(
            conn, &safe, now_ms,
        ))?;
        let _ = crate::sync_backup_domains::prune_synced_preset_inspector(conn, &safe);
    }
    if let Some(v) = merged.get("tagDictionaryUser")
        && let Some(d) = dict
    {
        let safe = resolve_in_flight_collection(
            conn,
            dict,
            "tagDictionaryUser",
            captured_local,
            v,
            report,
        )?;
        applied(crate::sync_backup_domains::restore_tag_dictionary_user(
            d, &safe,
        ))?;
    }
    if let Some(v) = merged.get("emojiReactions") {
        let safe =
            resolve_in_flight_collection(conn, dict, "emojiReactions", captured_local, v, report)?;
        applied(crate::sync_backup_domains::restore_emoji_reactions(
            conn, &safe, now_ms,
        ))?;
    }
    Ok(())
}
