//! 同步/备份：ZIP 备份导出与事务化导入。

#![allow(unused_imports)]
use super::*;

/// Exports enabled domains into a ZIP backup file (honors all 6 `syncInclude*` flags + legacy flags).
pub fn export_backup_zip(
    conn: &Connection,
    dest: &Path,
    flags: SyncIncludeFlags,
    boards_raw: &str,
) -> Result<Value, PtiloError> {
    export_backup_zip_with_dict(conn, None, dest, flags, boards_raw)
}

pub fn export_backup_zip_with_dict(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    dest: &Path,
    flags: SyncIncludeFlags,
    boards_raw: &str,
) -> Result<Value, PtiloError> {
    if let Some(parent) = dest.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let file = std::fs::File::create(dest).map_err(io_err)?;
    let mut writer = ZipWriter::new(file);
    let opts = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated);
    let mut included_domains: Vec<&str> = Vec::new();

    if flags.settings {
        let (settings_val, _) = export_settings_shaft_json(conn, false)?;
        let bytes = serde_json::to_vec_pretty(&settings_val).map_err(serde_err)?;
        writer.start_file("settings.json", opts).map_err(zip_err)?;
        writer.write_all(&bytes).map_err(io_err)?;
        included_domains.push("settings");

        let ws_val = load_workspaces_value(conn)?;
        if ws_val.is_object() {
            writer
                .start_file("workspaces.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&ws_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("workspaces");
        }
        let bubbles_val = load_workspace_bubbles_value(conn)?;
        if bubbles_val.as_object().is_some_and(|m| !m.is_empty()) {
            writer
                .start_file("workspace_bubbles.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&bubbles_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("workspaceBubbles");
        }
        let disc_val = load_discovery_profile_value(conn)?;
        if disc_val.is_object() {
            writer
                .start_file("discovery_profile.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&disc_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("discoveryProfile");
        }
        let vis_val = load_provider_visibility_value(conn)?;
        if vis_val.as_array().is_some_and(|a| !a.is_empty()) {
            writer
                .start_file("provider_visibility.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&vis_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("providerVisibility");
        }
        let layouts_val = load_feed_layouts_value(conn)?;
        let has_layouts = layouts_val
            .get("layouts")
            .and_then(Value::as_object)
            .is_some_and(|m| !m.is_empty())
            || layouts_val
                .get("mediaFilters")
                .and_then(Value::as_object)
                .is_some_and(|m| !m.is_empty());
        if has_layouts {
            writer
                .start_file("feed_layouts.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&layouts_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("feedLayouts");
        }
    }

    let widget_count = if flags.widget_layouts {
        writer
            .start_file("widget_boards.json", opts)
            .map_err(zip_err)?;
        writer.write_all(boards_raw.as_bytes()).map_err(io_err)?;
        included_domains.push("widgetBoards");
        count_widget_boards(boards_raw)
    } else {
        0
    };

    if flags.search_presets {
        let val = load_search_presets_value(conn)?;
        writer
            .start_file("search_presets.json", opts)
            .map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("searchPresets");

        let hist_val = load_search_history_terms_value(conn)?;
        writer
            .start_file("search_history.json", opts)
            .map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&hist_val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("searchHistory");

        let fav_val = load_favorite_tags_value(conn)?;
        writer
            .start_file("favorite_tags.json", opts)
            .map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&fav_val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("favoriteTags");

        let pi_val = load_preset_inspector_value(conn)?;
        if pi_val.as_array().is_some_and(|a| !a.is_empty()) {
            writer
                .start_file("preset_inspector.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&pi_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("presetInspector");
        }
    }

    if flags.history {
        let val = load_history_value(conn)?;
        writer.start_file("history.json", opts).map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("history");

        let fp_val = load_feed_progress_value(conn)?;
        let has_fp = fp_val
            .get("checkpoints")
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty())
            || fp_val
                .get("tombstones")
                .and_then(Value::as_array)
                .is_some_and(|a| !a.is_empty());
        if has_fp {
            writer
                .start_file("feed_progress.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&fp_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("feedProgress");
        }

        let ra_val = load_reader_archive_value(conn)?;
        let has_ra = ra_val
            .get("progress")
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty())
            || ra_val
                .get("bookmarks")
                .and_then(Value::as_array)
                .is_some_and(|a| !a.is_empty());
        if has_ra {
            writer
                .start_file("reader_archive.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&ra_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("readerArchive");
        }
    }

    if flags.history || flags.settings {
        let qr_map = crate::ptilo_compat_sync::export_quick_review_states_map(conn)?;
        if !qr_map.is_empty() {
            writer
                .start_file("quick_review_states.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&Value::Object(qr_map)).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("quickReviewStates");
        }
    }

    if flags.watch_later {
        let val = load_watch_later_value(conn)?;
        writer
            .start_file("watch_later.json", opts)
            .map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("watchLater");
    }

    if flags.mutes {
        let val = load_mutes_value(conn)?;
        writer.start_file("mutes.json", opts).map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("mutes");
    }

    if flags.collections {
        let val = load_collections_value(conn)?;
        writer
            .start_file("collections.json", opts)
            .map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("collections");

        let keeps_val = load_keeps_value(conn)?;
        let has_keeps = keeps_val
            .get("accountKeeps")
            .and_then(Value::as_array)
            .is_some_and(|a| !a.is_empty())
            || keeps_val
                .get("multiSourceKeeps")
                .and_then(Value::as_array)
                .is_some_and(|a| !a.is_empty());
        if has_keeps {
            writer.start_file("keeps.json", opts).map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&keeps_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("keeps");
        }

        let subs_val = load_subscriptions_value(conn)?;
        if subs_val.as_array().is_some_and(|a| !a.is_empty()) {
            writer
                .start_file("subscriptions.json", opts)
                .map_err(zip_err)?;
            writer
                .write_all(&serde_json::to_vec_pretty(&subs_val).map_err(serde_err)?)
                .map_err(io_err)?;
            included_domains.push("subscriptions");
        }
    }

    if flags.tag_dictionary
        && let Some(d) = dict
    {
        let val = load_tag_dictionary_user_value(d)?;
        writer
            .start_file("tag_dictionary_user.json", opts)
            .map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("tagDictionaryUser");
    }

    if flags.emoji_reactions {
        let val = load_emoji_reactions_value(conn)?;
        writer
            .start_file("emoji_reactions.json", opts)
            .map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("emojiReactions");
    }

    if flags.downloads_in_zip {
        let val = load_downloads_backup_value(conn)?;
        writer.start_file("downloads.json", opts).map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("downloads");
    }

    if flags.account {
        let val = load_accounts_full_backup_value(conn)?;
        writer.start_file("accounts.json", opts).map_err(zip_err)?;
        writer
            .write_all(&serde_json::to_vec_pretty(&val).map_err(serde_err)?)
            .map_err(io_err)?;
        included_domains.push("accounts");
    }

    writer.finish().map_err(zip_err)?;
    let size = std::fs::metadata(dest).map(|m| m.len()).unwrap_or(0);
    Ok(json!({
        "path": dest.to_string_lossy(),
        "sizeBytes": size,
        "widgetBoardCount": widget_count,
        "includedWidgetLayouts": flags.widget_layouts,
        "includedDownloads": flags.downloads_in_zip,
        "includedAccount": flags.account,
        "includedDomains": included_domains,
    }))
}

pub(super) struct ParsedZipBackup {
    cmp_envelope: Option<Value>,
    settings_raw: Option<String>,
    widget_boards: Option<Value>,
    search_presets: Option<Value>,
    search_history: Option<Value>,
    favorite_tags: Option<Value>,
    history: Option<Value>,
    watch_later: Option<Value>,
    mutes: Option<Value>,
    collections: Option<Value>,
    accounts: Option<Value>,
    quick_review_states: Option<Value>,
    quick_review_legacy: Option<Value>,
    workspaces: Option<Value>,
    feed_progress: Option<Value>,
    keeps: Option<Value>,
    subscriptions: Option<Value>,
    reader_archive: Option<Value>,
    workspace_bubbles: Option<Value>,
    discovery_profile: Option<Value>,
    provider_visibility: Option<Value>,
    feed_layouts: Option<Value>,
    preset_inspector: Option<Value>,
    tag_dictionary_user: Option<Value>,
    emoji_reactions: Option<Value>,
}

pub(super) fn read_zip_bytes_entry(
    archive: &mut ZipArchive<std::fs::File>,
    name: &str,
) -> Result<Option<Vec<u8>>, PtiloError> {
    let mut entry = match archive.by_name(name) {
        Ok(e) => e,
        Err(zip::result::ZipError::FileNotFound) => return Ok(None),
        Err(e) => return Err(zip_err(e)),
    };
    let mut buf = Vec::new();
    entry.read_to_end(&mut buf).map_err(io_err)?;
    Ok(Some(buf))
}

pub(super) fn read_zip_json_entry(
    archive: &mut ZipArchive<std::fs::File>,
    name: &str,
) -> Result<Option<(String, Value)>, PtiloError> {
    let mut entry = match archive.by_name(name) {
        Ok(e) => e,
        Err(zip::result::ZipError::FileNotFound) => return Ok(None),
        Err(e) => return Err(zip_err(e)),
    };
    let mut buf = String::new();
    entry.read_to_string(&mut buf).map_err(io_err)?;
    let parsed: Value = serde_json::from_str(&buf).map_err(|e| PtiloError::InvalidArgument {
        message: format!("malformed JSON in ZIP entry '{name}': {e}"),
    })?;
    Ok(Some((buf, parsed)))
}

/// Two-phase validate-then-commit ZIP backup import (GAP-SYNC-004):
/// - Phase 1 parses & validates all present JSON entries before touching SQLite.
/// - Phase 2 writes atomically inside a SQLite SAVEPOINT; rolls back completely on error.
/// - Account restore is strictly opt-in (`include_account == true`).
pub fn import_backup_zip_transactional(
    conn: &Connection,
    src: &Path,
    include_account: bool,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    import_backup_zip_transactional_with_dict(conn, None, src, include_account, now_ms)
}

pub fn import_backup_zip_transactional_with_dict(
    conn: &Connection,
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    src: &Path,
    include_account: bool,
    now_ms: i64,
) -> Result<Value, PtiloError> {
    let file = std::fs::File::open(src).map_err(io_err)?;
    let mut archive = ZipArchive::new(file).map_err(|e| PtiloError::InvalidArgument {
        message: format!("invalid backup ZIP archive: {e}"),
    })?;

    // Phase 1: Validate all present entries in memory
    let mut parsed = ParsedZipBackup {
        cmp_envelope: None,
        settings_raw: None,
        widget_boards: None,
        search_presets: None,
        search_history: None,
        favorite_tags: None,
        history: None,
        watch_later: None,
        mutes: None,
        collections: None,
        accounts: None,
        quick_review_states: None,
        quick_review_legacy: None,
        workspaces: None,
        feed_progress: None,
        keeps: None,
        subscriptions: None,
        reader_archive: None,
        workspace_bubbles: None,
        discovery_profile: None,
        provider_visibility: None,
        feed_layouts: None,
        preset_inspector: None,
        tag_dictionary_user: None,
        emoji_reactions: None,
    };
    let mut recognized = 0usize;

    if let Some(raw_bytes) = read_zip_bytes_entry(&mut archive, "ptilo-sync.json")? {
        let val = crate::ptilo_compat_sync::decode_maybe_gzip_json(&raw_bytes)?;
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "ptilo-sync.json root must be a JSON object".into(),
            });
        }
        parsed.cmp_envelope = Some(val);
        recognized += 1;
    }

    if let Some((raw, val)) = read_zip_json_entry(&mut archive, "settings.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "settings.json root must be a JSON object".into(),
            });
        }
        parsed.settings_raw = Some(raw);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "widget_boards.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "widget_boards.json root must be a JSON object".into(),
            });
        }
        parsed.widget_boards = Some(sanitize_widget_boards_value(&val));
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "search_presets.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "search_presets.json must be a JSON array".into(),
            });
        }
        parsed.search_presets = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "search_history.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "search_history.json must be a JSON array".into(),
            });
        }
        parsed.search_history = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "favorite_tags.json")? {
        if !val.is_array() && !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "favorite_tags.json must be a JSON array or object".into(),
            });
        }
        parsed.favorite_tags = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "history.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "history.json must be a JSON array".into(),
            });
        }
        parsed.history = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "watch_later.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "watch_later.json must be a JSON array".into(),
            });
        }
        parsed.watch_later = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "mutes.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "mutes.json must be a JSON object".into(),
            });
        }
        parsed.mutes = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "collections.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "collections.json must be a JSON object".into(),
            });
        }
        parsed.collections = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "accounts.json")? {
        if !val.is_array() {
            return Err(PtiloError::InvalidArgument {
                message: "accounts.json must be a JSON array".into(),
            });
        }
        parsed.accounts = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "quick_review_states.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "quick_review_states.json must be a JSON object".into(),
            });
        }
        parsed.quick_review_states = Some(val);
        recognized += 1;
    }
    if let Some((_, val)) = read_zip_json_entry(&mut archive, "quick-review-v1/state.json")? {
        if !val.is_object() {
            return Err(PtiloError::InvalidArgument {
                message: "quick-review-v1/state.json must be a JSON object".into(),
            });
        }
        parsed.quick_review_legacy = Some(val);
        recognized += 1;
    }
    for (file_name, slot, expect_array) in [
        ("workspaces.json", &mut parsed.workspaces, false),
        ("feed_progress.json", &mut parsed.feed_progress, false),
        ("keeps.json", &mut parsed.keeps, false),
        ("subscriptions.json", &mut parsed.subscriptions, true),
        ("reader_archive.json", &mut parsed.reader_archive, false),
        (
            "workspace_bubbles.json",
            &mut parsed.workspace_bubbles,
            false,
        ),
        (
            "discovery_profile.json",
            &mut parsed.discovery_profile,
            false,
        ),
        (
            "provider_visibility.json",
            &mut parsed.provider_visibility,
            true,
        ),
        ("feed_layouts.json", &mut parsed.feed_layouts, false),
        ("preset_inspector.json", &mut parsed.preset_inspector, true),
        (
            "tag_dictionary_user.json",
            &mut parsed.tag_dictionary_user,
            false,
        ),
        ("emoji_reactions.json", &mut parsed.emoji_reactions, false),
    ] {
        if let Some((_, val)) = read_zip_json_entry(&mut archive, file_name)? {
            let ok = if expect_array {
                val.is_array()
            } else {
                val.is_object()
            };
            if !ok {
                return Err(PtiloError::InvalidArgument {
                    message: format!("{file_name} has invalid JSON root type"),
                });
            }
            *slot = Some(val);
            recognized += 1;
        }
    }

    if recognized == 0 {
        return Err(PtiloError::InvalidArgument {
            message: "ZIP archive contains no recognized Ptilo backup files".into(),
        });
    }

    // Phase 2: Atomic transactional apply via SQLite SAVEPOINT
    conn.execute_batch("SAVEPOINT ptilo_zip_import;")
        .map_err(sql_err)?;
    let apply_res = (|| -> Result<Map<String, Value>, PtiloError> {
        let mut restored_settings = 0usize;
        let mut stripped_sensitive = 0usize;
        let mut restored_accounts = 0usize;
        let mut imported_boards = 0usize;
        let mut restored_search_presets = 0usize;
        let mut restored_search_history = 0usize;
        let mut restored_history = 0usize;
        let mut restored_watch_later = 0usize;
        let mut restored_mutes = 0usize;
        let mut restored_collections = 0usize;
        let mut restored_read_marks = 0usize;
        let mut restored_tag_dict = 0usize;
        let mut restored_emoji_reactions = 0usize;

        if let Some(cmp_env) = &parsed.cmp_envelope {
            let normalized = crate::ptilo_compat_sync::normalize_remote_snapshot(cmp_env, now_ms);
            let cmp_stats = crate::ptilo_compat_sync::apply_cmp_envelope_domains(
                conn,
                &normalized,
                include_account,
                now_ms,
            )?;
            restored_settings += cmp_stats.restored_settings;
            stripped_sensitive += cmp_stats.stripped_sensitive;
            restored_accounts += cmp_stats.restored_accounts;
            imported_boards += cmp_stats.imported_boards;
            restored_search_presets += cmp_stats.restored_search_presets;
            restored_search_history += cmp_stats.restored_search_history;
            restored_history += cmp_stats.restored_history;
            restored_watch_later += cmp_stats.restored_watch_later;
            restored_mutes += cmp_stats.restored_mutes;
            restored_collections += cmp_stats.restored_collections;
            restored_read_marks += cmp_stats.restored_read_marks;
            if let Some(val) = normalized.get("tagDictionaryUser")
                && let Some(d) = dict
            {
                restored_tag_dict += restore_tag_dictionary_user(d, val)?;
            }
            if let Some(val) = normalized.get("emojiReactions") {
                restored_emoji_reactions += restore_emoji_reactions(conn, val, now_ms)?;
            }
        }

        if let Some(raw) = &parsed.settings_raw {
            let rep = import_settings_shaft_json(conn, raw, include_account, now_ms)?;
            restored_settings += rep.imported_count;
            stripped_sensitive += rep.stripped_sensitive_count;
            restored_accounts += rep.restored_accounts;
        }

        if let Some(boards) = &parsed.widget_boards {
            let encoded = serde_json::to_string(boards).map_err(serde_err)?;
            imported_boards = count_widget_boards(&encoded);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__widget_boards__', ?1, ?2);",
                params![encoded, now_ms],
            )
            .map_err(sql_err)?;
        }

        if let Some(val) = &parsed.search_presets {
            restored_search_presets += restore_search_presets(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.search_history {
            restored_search_history += restore_search_history_terms(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.favorite_tags {
            let _ = crate::search_presets_and_ranking::restore_favorite_tags(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.history {
            restored_history += restore_history(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.watch_later {
            restored_watch_later += restore_watch_later(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.mutes {
            restored_mutes += restore_mutes(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.collections {
            restored_collections += restore_collections(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.quick_review_states {
            restored_read_marks += crate::ptilo_compat_sync::import_quick_review_states_value(
                conn, val, now_ms, true,
            )?;
        }
        if let Some(val) = &parsed.quick_review_legacy {
            let rep =
                crate::ptilo_compat_sync::import_from_quick_review_legacy_value(conn, val, now_ms)?;
            restored_read_marks += rep.illust_marks + rep.novel_marks;
        }
        if let Some(val) = &parsed.workspaces {
            let _ = restore_workspaces(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.feed_progress {
            let _ = restore_feed_progress(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.keeps {
            restored_collections += restore_keeps(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.subscriptions {
            restored_collections += restore_subscriptions(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.reader_archive {
            let _ = restore_reader_archive(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.workspace_bubbles {
            let _ = restore_workspace_bubbles(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.discovery_profile {
            let _ = restore_discovery_profile(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.provider_visibility {
            let _ = restore_provider_visibility(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.feed_layouts {
            let _ = restore_feed_layouts(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.preset_inspector {
            let _ = restore_preset_inspector(conn, val, now_ms)?;
        }
        if let Some(val) = &parsed.tag_dictionary_user
            && let Some(d) = dict
        {
            restored_tag_dict += restore_tag_dictionary_user(d, val)?;
        }
        if let Some(val) = &parsed.emoji_reactions {
            restored_emoji_reactions += restore_emoji_reactions(conn, val, now_ms)?;
        }

        if include_account && let Some(accts) = parsed.accounts.as_ref().and_then(Value::as_array) {
            for a in accts {
                let Some(ao) = a.as_object() else { continue };
                let uid = ao.get("userId").and_then(Value::as_u64).unwrap_or(0);
                let access = ao.get("accessToken").and_then(Value::as_str).unwrap_or("");
                let refresh = ao.get("refreshToken").and_then(Value::as_str).unwrap_or("");
                if uid == 0 || (access.is_empty() && refresh.is_empty()) {
                    continue;
                }
                save_account_full(
                    conn,
                    uid,
                    ao.get("userName").and_then(Value::as_str).unwrap_or(""),
                    ao.get("userAccount").and_then(Value::as_str).unwrap_or(""),
                    ao.get("avatarUrl").and_then(Value::as_str).unwrap_or(""),
                    access,
                    refresh,
                    ao.get("isPremium")
                        .and_then(Value::as_bool)
                        .unwrap_or(false),
                    now_ms + 3_600_000,
                    now_ms,
                )?;
                restored_accounts += 1;
            }
        }

        let mut summary = Map::new();
        summary.insert(
            "message".into(),
            json!("已通过单 Rust 引擎完成事务级 ZIP 恢复"),
        );
        summary.insert("restoredSettings".into(), json!(restored_settings));
        summary.insert("strippedSensitiveCount".into(), json!(stripped_sensitive));
        summary.insert("widgetBoardCount".into(), json!(imported_boards));
        summary.insert(
            "restoredSearchPresets".into(),
            json!(restored_search_presets),
        );
        summary.insert(
            "restoredSearchHistory".into(),
            json!(restored_search_history),
        );
        summary.insert("restoredHistory".into(), json!(restored_history));
        summary.insert("restoredWatchLater".into(), json!(restored_watch_later));
        summary.insert("restoredMutes".into(), json!(restored_mutes));
        summary.insert("restoredCollections".into(), json!(restored_collections));
        summary.insert("restoredReadMarks".into(), json!(restored_read_marks));
        summary.insert("restoredAccounts".into(), json!(restored_accounts));
        summary.insert(
            "restoredTagDictionaryEntries".into(),
            json!(restored_tag_dict),
        );
        summary.insert(
            "restoredEmojiReactions".into(),
            json!(restored_emoji_reactions),
        );
        summary.insert("failedCount".into(), json!(0));
        Ok(summary)
    })();

    match apply_res {
        Ok(summary) => {
            conn.execute_batch("RELEASE SAVEPOINT ptilo_zip_import;")
                .map_err(sql_err)?;
            Ok(Value::Object(summary))
        }
        Err(e) => {
            let _ = conn.execute_batch(
                "ROLLBACK TO SAVEPOINT ptilo_zip_import; RELEASE SAVEPOINT ptilo_zip_import;",
            );
            Err(e)
        }
    }
}
