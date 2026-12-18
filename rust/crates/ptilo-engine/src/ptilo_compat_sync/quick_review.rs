use super::*;

fn normalize_qr_status(raw: &str) -> &'static str {
    match raw.trim().to_ascii_lowercase().as_str() {
        "skipped" | "skip" => "skipped",
        "read" => "read",
        "viewed" | "automatic" => "viewed",
        _ => "unread",
    }
}

fn qr_status_rank(st: &str) -> u8 {
    match normalize_qr_status(st) {
        "skipped" => 3,
        "read" => 2,
        "viewed" => 1,
        _ => 0,
    }
}

fn normalize_qr_account_key(raw: &str) -> Option<String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    if trimmed.eq_ignore_ascii_case("guest") {
        return Some("0".to_string());
    }
    trimmed.parse::<i64>().ok().map(|n| n.to_string())
}

fn qr_work_id_str(v: &Value) -> Option<String> {
    if let Some(n) = v.as_i64() {
        return (n > 0).then(|| n.to_string());
    }
    v.as_str()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|s| s.strip_prefix("novel:").unwrap_or(s).to_string())
}

fn collect_seen_pages_set(val: Option<&Value>) -> BTreeSet<u64> {
    let mut set = BTreeSet::new();
    if let Some(arr) = val.and_then(Value::as_array) {
        for item in arr {
            if let Some(p) = item.as_i64()
                && p >= 0
            {
                set.insert(p as u64);
            }
        }
    }
    set
}

fn ensure_qr_state_shape(m: &mut Map<String, Value>, aid: i64) {
    m.insert("accountId".into(), json!(aid));
    for (k, d) in [
        ("batchSeq", json!(0)),
        ("batchHistoryIndex", json!(-1)),
        ("preferences", json!({})),
        ("batchHistory", json!([])),
        ("statuses", json!({})),
        ("seenPages", json!({})),
        ("novelStatuses", json!({})),
        ("novelSeenPages", json!({})),
        ("ignoreBookmarkRead", json!({})),
        ("novelIgnoreBookmarkRead", json!({})),
        ("undoStack", json!([])),
        ("resetTombstones", json!({})),
    ] {
        let ok = match m.get(k) {
            Some(v) => match &d {
                Value::Object(_) => v.is_object(),
                Value::Array(_) => v.is_array(),
                _ => v.is_number(),
            },
            None => false,
        };
        if !ok {
            m.insert(k.into(), d);
        }
    }
}

fn load_qr_blob_obj(
    conn: &Connection,
    key: &str,
) -> Result<Option<Map<String, Value>>, PtiloError> {
    for ns in ["quick_review_primary", "quick_review_backup"] {
        let raw: Option<String> = conn
            .query_row(
                "SELECT value FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
                params![ns, key],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?;
        if let Some(s) = raw
            && let Ok(Value::Object(m)) = serde_json::from_str::<Value>(&s)
        {
            return Ok(Some(m));
        }
    }
    Ok(None)
}

fn save_qr_blob_obj(
    conn: &Connection,
    key: &str,
    obj: &Map<String, Value>,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let existing_primary: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_kv_blob WHERE namespace = 'quick_review_primary' AND key = ?1;",
            params![key],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(prev) = existing_primary
        && serde_json::from_str::<Value>(&prev).is_ok()
    {
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES ('quick_review_backup', ?1, ?2, ?3);",
            params![key, prev, now_ms],
        )
        .map_err(sql_err)?;
    }
    let encoded = serde_json::to_string(obj).map_err(serde_err)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES ('quick_review_primary', ?1, ?2, ?3);",
        params![key, encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn normalize_qr_preferences(raw: &Map<String, Value>) -> Map<String, Value> {
    let mut out = Map::new();
    for (k, v) in raw {
        let normalized_val = match k.as_str() {
            "layout" | "source" | "media" => v
                .as_str()
                .map(|s| Value::String(s.trim().to_ascii_lowercase()))
                .unwrap_or_else(|| v.clone()),
            "batchSize" => v
                .as_i64()
                .map(|n| json!(n.max(0)))
                .unwrap_or_else(|| v.clone()),
            _ => v.clone(),
        };
        out.insert(k.clone(), normalized_val);
    }
    out
}

fn merge_legacy_mark_list(
    items: &[Value],
    statuses_map: &mut Map<String, Value>,
    seen_pages_map: &mut Map<String, Value>,
    ignore_bm_map: &mut Map<String, Value>,
    tombstones_map: Option<&mut Map<String, Value>>,
    seen_entries_out: &mut usize,
) -> usize {
    let mut count = 0usize;
    let mut tombstones_ref = tombstones_map;
    for item in items {
        let Some(wid) = item
            .get("workId")
            .or_else(|| item.get("id"))
            .and_then(qr_work_id_str)
        else {
            continue;
        };
        let st = normalize_qr_status(
            item.get("status")
                .and_then(Value::as_str)
                .unwrap_or("unread"),
        );
        if let Some(tick) = item
            .get("clearedStamp")
            .and_then(|c| c.get("tick"))
            .and_then(Value::as_i64)
            && tick > 0
            && let Some(tb) = tombstones_ref.as_deref_mut()
        {
            let prev = tb.get(&wid).and_then(Value::as_i64).unwrap_or(0);
            if tick > prev {
                tb.insert(wid.clone(), json!(tick));
            }
        }
        if item.get("ignoreBookmarkRead").and_then(Value::as_bool) == Some(true) {
            ignore_bm_map.insert(wid.clone(), json!(true));
        }
        let mut seen = collect_seen_pages_set(item.get("seenPages"));
        if seen.is_empty() && st == "viewed" {
            seen.insert(0);
        }
        if st != "unread" {
            let prev = statuses_map
                .get(&wid)
                .and_then(Value::as_str)
                .unwrap_or("unread");
            if qr_status_rank(st) > qr_status_rank(prev) {
                statuses_map.insert(wid.clone(), json!(st));
            }
            count += 1;
        }
        if !seen.is_empty() {
            let mut merged_seen = collect_seen_pages_set(seen_pages_map.get(&wid));
            let had_seen = !merged_seen.is_empty();
            merged_seen.extend(seen);
            let sorted: Vec<u64> = merged_seen.into_iter().collect();
            seen_pages_map.insert(wid, json!(sorted));
            if !had_seen {
                *seen_entries_out += 1;
            }
        }
    }
    count
}

/// Strictly read-only one-time automatic inheritance from Original Ptilo `quick-review-v1/state.json`.
pub fn inherit_from_sibling_quick_review_once(
    conn: &Connection,
    qr_dir: &Path,
    now_ms: i64,
) -> Result<Option<QuickReviewLegacyImportReport>, PtiloError> {
    let already: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![QUICK_REVIEW_LEGACY_INHERIT_MARKER_KEY],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if already.is_some() || !qr_dir.is_dir() {
        return Ok(None);
    }

    let primary = qr_dir.join("state.json");
    let backup = qr_dir.join("state.json.bak");
    if !primary.is_file() && !backup.is_file() {
        return Ok(None);
    }

    let report = import_from_quick_review_legacy_file(conn, qr_dir, now_ms)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, '1', ?2);",
        params![QUICK_REVIEW_LEGACY_INHERIT_MARKER_KEY, now_ms],
    )
    .map_err(sql_err)?;
    Ok(Some(report))
}

/// Strictly read-only import of Original Ptilo Quick Review marks and page-level progress from
/// either `quick-review-v1` directory or a specific `state.json` file path.
pub fn import_from_quick_review_legacy_file(
    conn: &Connection,
    path: &Path,
    now_ms: i64,
) -> Result<QuickReviewLegacyImportReport, PtiloError> {
    let candidates: Vec<std::path::PathBuf> = if path.is_dir() {
        vec![path.join("state.json"), path.join("state.json.bak")]
    } else {
        vec![path.to_path_buf()]
    };
    let mut parsed: Option<Value> = None;
    for candidate in &candidates {
        if !candidate.is_file() {
            continue;
        }
        if let Ok(raw) = std::fs::read_to_string(candidate)
            && let Ok(val) = serde_json::from_str::<Value>(&raw)
            && val.is_object()
        {
            parsed = Some(val);
            break;
        }
    }
    let root = parsed.ok_or_else(|| PtiloError::NotFound {
        message: format!(
            "No valid Quick Review state file found at {}",
            path.display()
        ),
    })?;
    import_from_quick_review_legacy_value(conn, &root, now_ms)
}

/// Merges an Original Ptilo `QuickReviewFileSnapshot` JSON value into `ptilo_kv_blob` (`quick_review_primary`)
/// without discarding existing Venire batches, preferences, or higher-rank read statuses.
pub fn import_from_quick_review_legacy_value(
    conn: &Connection,
    root: &Value,
    now_ms: i64,
) -> Result<QuickReviewLegacyImportReport, PtiloError> {
    let accounts = root
        .get("accounts")
        .and_then(Value::as_object)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "Quick Review snapshot missing 'accounts' object".into(),
        })?;

    conn.execute_batch("SAVEPOINT ptilo_qr_legacy_import;")
        .map_err(sql_err)?;
    let res = (|| -> Result<QuickReviewLegacyImportReport, PtiloError> {
        let mut report = QuickReviewLegacyImportReport::default();

        for (raw_acct_key, acct_val) in accounts {
            let Some(acct_key) = normalize_qr_account_key(raw_acct_key) else {
                continue;
            };
            let Some(acct_obj) = acct_val.as_object() else {
                continue;
            };
            let aid: i64 = acct_key.parse().unwrap_or(0);
            let mut state = load_qr_blob_obj(conn, &acct_key)?.unwrap_or_default();
            ensure_qr_state_shape(&mut state, aid);

            let mut statuses_map = state
                .get("statuses")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut seen_pages_map = state
                .get("seenPages")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut ignore_bm_map = state
                .get("ignoreBookmarkRead")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut novel_statuses_map = state
                .get("novelStatuses")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut novel_seen_pages_map = state
                .get("novelSeenPages")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut novel_ignore_bm_map = state
                .get("novelIgnoreBookmarkRead")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();
            let mut tombstones_map = state
                .get("resetTombstones")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();

            let empty_vec = Vec::new();
            let works = acct_obj
                .get("works")
                .and_then(Value::as_array)
                .unwrap_or(&empty_vec);
            report.illust_marks += merge_legacy_mark_list(
                works,
                &mut statuses_map,
                &mut seen_pages_map,
                &mut ignore_bm_map,
                Some(&mut tombstones_map),
                &mut report.seen_pages_entries,
            );

            let novels = acct_obj
                .get("novels")
                .and_then(Value::as_array)
                .unwrap_or(&empty_vec);
            report.novel_marks += merge_legacy_mark_list(
                novels,
                &mut novel_statuses_map,
                &mut novel_seen_pages_map,
                &mut novel_ignore_bm_map,
                None,
                &mut report.seen_pages_entries,
            );

            if let Some(marks_cleared_tick) = acct_obj
                .get("sync")
                .and_then(|s| s.get("marksCleared"))
                .and_then(|c| c.get("tick"))
                .and_then(Value::as_i64)
                && marks_cleared_tick > 0
            {
                let prev_wm = state
                    .get("resetWatermarkMs")
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                if marks_cleared_tick > prev_wm {
                    state.insert("resetWatermarkMs".into(), json!(marks_cleared_tick));
                }
            }

            let existing_prefs_empty = state
                .get("preferences")
                .and_then(Value::as_object)
                .is_none_or(Map::is_empty);
            if existing_prefs_empty
                && let Some(raw_prefs) = acct_obj.get("preferences").and_then(Value::as_object)
                && !raw_prefs.is_empty()
            {
                state.insert(
                    "preferences".into(),
                    Value::Object(normalize_qr_preferences(raw_prefs)),
                );
            }

            state.insert("statuses".into(), Value::Object(statuses_map));
            state.insert("seenPages".into(), Value::Object(seen_pages_map));
            state.insert("ignoreBookmarkRead".into(), Value::Object(ignore_bm_map));
            state.insert("novelStatuses".into(), Value::Object(novel_statuses_map));
            state.insert("novelSeenPages".into(), Value::Object(novel_seen_pages_map));
            state.insert(
                "novelIgnoreBookmarkRead".into(),
                Value::Object(novel_ignore_bm_map),
            );
            state.insert("resetTombstones".into(), Value::Object(tombstones_map));

            save_qr_blob_obj(conn, &acct_key, &state, now_ms)?;
            report.accounts += 1;
        }

        Ok(report)
    })();

    match res {
        Ok(r) => {
            conn.execute_batch("RELEASE SAVEPOINT ptilo_qr_legacy_import;")
                .map_err(sql_err)?;
            Ok(r)
        }
        Err(e) => {
            let _ = conn.execute_batch(
                "ROLLBACK TO SAVEPOINT ptilo_qr_legacy_import; RELEASE SAVEPOINT ptilo_qr_legacy_import;",
            );
            Err(e)
        }
    }
}

fn qr_account_has_syncable_data(obj: &Map<String, Value>) -> bool {
    for key in [
        "statuses",
        "seenPages",
        "novelStatuses",
        "novelSeenPages",
        "resetTombstones",
        "ignoreBookmarkRead",
        "novelIgnoreBookmarkRead",
    ] {
        if obj
            .get(key)
            .and_then(Value::as_object)
            .is_some_and(|m| !m.is_empty())
        {
            return true;
        }
    }
    obj.get("resetWatermarkMs")
        .and_then(Value::as_i64)
        .is_some_and(|wm| wm > 0)
}

/// Exports per-account `quick_review_primary` states containing read marks/tombstones for sync and ZIP backups.
pub fn export_quick_review_states_map(conn: &Connection) -> Result<Map<String, Value>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT key, value, updatedAt FROM ptilo_kv_blob WHERE namespace = 'quick_review_primary' ORDER BY key ASC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, i64>(2)?,
            ))
        })
        .map_err(sql_err)?;
    let mut out = Map::new();
    for row in rows {
        let (key, raw, row_updated_at) = row.map_err(sql_err)?;
        let Ok(Value::Object(mut obj)) = serde_json::from_str::<Value>(&raw) else {
            continue;
        };
        if obj.get("updatedAt").and_then(Value::as_i64).unwrap_or(0) <= 0 && row_updated_at > 0 {
            obj.insert("updatedAt".into(), json!(row_updated_at));
        }
        if qr_account_has_syncable_data(&obj) {
            out.insert(key, Value::Object(obj));
        }
    }
    Ok(out)
}

fn merge_media_mark_maps(
    local_st: Option<&Map<String, Value>>,
    remote_st: Option<&Map<String, Value>>,
    local_sp: Option<&Map<String, Value>>,
    remote_sp: Option<&Map<String, Value>>,
    local_ig: Option<&Map<String, Value>>,
    remote_ig: Option<&Map<String, Value>>,
    tombstones: Option<&Map<String, Value>>,
    local_ts: i64,
    remote_ts: i64,
) -> (Map<String, Value>, Map<String, Value>, Map<String, Value>) {
    let mut keys = BTreeSet::new();
    for src in [
        local_st, remote_st, local_sp, remote_sp, local_ig, remote_ig,
    ] {
        if let Some(m) = src {
            keys.extend(m.keys().cloned());
        }
    }
    if let Some(tb) = tombstones {
        keys.extend(tb.keys().cloned());
    }

    let mut statuses = Map::new();
    let mut seen_pages = Map::new();
    let mut ignore_bm = Map::new();

    for k in keys {
        let tb_ts = tombstones
            .and_then(|tb| tb.get(&k))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let lv = local_st
            .and_then(|m| m.get(&k))
            .and_then(Value::as_str)
            .map(normalize_qr_status)
            .unwrap_or("unread");
        let rv = remote_st
            .and_then(|m| m.get(&k))
            .and_then(Value::as_str)
            .map(normalize_qr_status)
            .unwrap_or("unread");

        if tb_ts > 0 && tb_ts >= local_ts && tb_ts >= remote_ts {
            if lv == "skipped" || rv == "skipped" {
                statuses.insert(k.clone(), json!("skipped"));
            } else {
                statuses.insert(k.clone(), json!("unread"));
            }
            if local_ig.and_then(|m| m.get(&k)).and_then(Value::as_bool) == Some(true)
                || remote_ig.and_then(|m| m.get(&k)).and_then(Value::as_bool) == Some(true)
            {
                ignore_bm.insert(k, json!(true));
            }
            continue;
        }

        let chosen = if qr_status_rank(lv) >= qr_status_rank(rv) {
            lv
        } else {
            rv
        };
        if chosen != "unread" {
            statuses.insert(k.clone(), json!(chosen));
        }

        let mut merged_pages = collect_seen_pages_set(local_sp.and_then(|m| m.get(&k)));
        merged_pages.extend(collect_seen_pages_set(remote_sp.and_then(|m| m.get(&k))));
        if !merged_pages.is_empty() {
            let sorted: Vec<u64> = merged_pages.into_iter().collect();
            seen_pages.insert(k.clone(), json!(sorted));
        }

        let lig = local_ig
            .and_then(|m| m.get(&k))
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let rig = remote_ig
            .and_then(|m| m.get(&k))
            .and_then(Value::as_bool)
            .unwrap_or(false);
        if lig || rig {
            ignore_bm.insert(k, json!(true));
        }
    }

    (statuses, seen_pages, ignore_bm)
}

fn merge_single_qr_account_state(
    acct_key: &str,
    local: Option<&Map<String, Value>>,
    remote: Option<&Map<String, Value>>,
    now_ms: i64,
) -> Option<Map<String, Value>> {
    let (l, r) = match (local, remote) {
        (Some(l), Some(r)) => (l, r),
        (Some(l), None) => return Some(l.clone()),
        (None, Some(r)) => return Some(r.clone()),
        (None, None) => return None,
    };

    let local_ts = l.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
    let remote_ts = r.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
    let local_wm = l
        .get("resetWatermarkMs")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let remote_wm = r
        .get("resetWatermarkMs")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let merged_wm = local_wm.max(remote_wm);

    let mut tombstones = Map::new();
    for src in [l, r] {
        if let Some(tb) = src.get("resetTombstones").and_then(Value::as_object) {
            for (k, v) in tb {
                let ts = v.as_i64().unwrap_or(0);
                let prev = tombstones.get(k).and_then(Value::as_i64).unwrap_or(0);
                if ts >= prev {
                    tombstones.insert(k.clone(), json!(ts));
                }
            }
        }
    }

    let (statuses, seen_pages, ignore_bm) = merge_media_mark_maps(
        l.get("statuses").and_then(Value::as_object),
        r.get("statuses").and_then(Value::as_object),
        l.get("seenPages").and_then(Value::as_object),
        r.get("seenPages").and_then(Value::as_object),
        l.get("ignoreBookmarkRead").and_then(Value::as_object),
        r.get("ignoreBookmarkRead").and_then(Value::as_object),
        Some(&tombstones),
        local_ts,
        remote_ts,
    );
    let (novel_statuses, novel_seen_pages, novel_ignore_bm) = merge_media_mark_maps(
        l.get("novelStatuses").and_then(Value::as_object),
        r.get("novelStatuses").and_then(Value::as_object),
        l.get("novelSeenPages").and_then(Value::as_object),
        r.get("novelSeenPages").and_then(Value::as_object),
        l.get("novelIgnoreBookmarkRead").and_then(Value::as_object),
        r.get("novelIgnoreBookmarkRead").and_then(Value::as_object),
        None,
        local_ts,
        remote_ts,
    );

    let local_has_hist = l
        .get("batchHistory")
        .and_then(Value::as_array)
        .is_some_and(|a| !a.is_empty());
    let remote_has_hist = r
        .get("batchHistory")
        .and_then(Value::as_array)
        .is_some_and(|a| !a.is_empty());
    let use_remote_hist = remote_has_hist && (!local_has_hist || remote_ts > local_ts);
    let base_holder = if use_remote_hist {
        r
    } else if local_has_hist {
        l
    } else {
        r
    };
    let mut out = base_holder.clone();
    let aid = acct_key
        .parse::<i64>()
        .ok()
        .or_else(|| out.get("accountId").and_then(Value::as_i64))
        .unwrap_or(0);
    ensure_qr_state_shape(&mut out, aid);
    let local_seq = l.get("batchSeq").and_then(Value::as_i64).unwrap_or(0);
    let remote_seq = r.get("batchSeq").and_then(Value::as_i64).unwrap_or(0);
    out.insert("batchSeq".into(), json!(local_seq.max(remote_seq)));

    let local_prefs_non_empty = l
        .get("preferences")
        .and_then(Value::as_object)
        .is_some_and(|m| !m.is_empty());
    let prefs_holder = if local_prefs_non_empty { l } else { r };
    if let Some(prefs) = prefs_holder.get("preferences").and_then(Value::as_object) {
        out.insert(
            "preferences".into(),
            Value::Object(normalize_qr_preferences(prefs)),
        );
    }

    if merged_wm > 0 {
        out.insert("resetWatermarkMs".into(), json!(merged_wm));
    }
    let eff_ts = if now_ms > 0 {
        now_ms
    } else {
        local_ts.max(remote_ts)
    };
    if eff_ts > 0 {
        out.insert("updatedAt".into(), json!(eff_ts));
    }
    out.insert("statuses".into(), Value::Object(statuses));
    out.insert("seenPages".into(), Value::Object(seen_pages));
    out.insert("ignoreBookmarkRead".into(), Value::Object(ignore_bm));
    out.insert("novelStatuses".into(), Value::Object(novel_statuses));
    out.insert("novelSeenPages".into(), Value::Object(novel_seen_pages));
    out.insert(
        "novelIgnoreBookmarkRead".into(),
        Value::Object(novel_ignore_bm),
    );
    out.insert("resetTombstones".into(), Value::Object(tombstones));
    Some(out)
}

/// Merges two `{ "<acctKey>": { ...state } }` maps preserving per-work read marks, `seenPages`,
/// novel statuses, bookmark overrides, and reset tombstones.
pub fn merge_quick_review_state_maps(local: &Value, remote: &Value, now_ms: i64) -> Value {
    let l_map = local.as_object();
    let r_map = remote.as_object();
    let mut keys = BTreeSet::new();
    if let Some(m) = l_map {
        keys.extend(m.keys().cloned());
    }
    if let Some(m) = r_map {
        keys.extend(m.keys().cloned());
    }
    let mut out = Map::new();
    for k in keys {
        let l_acct = l_map.and_then(|m| m.get(&k)).and_then(Value::as_object);
        let r_acct = r_map.and_then(|m| m.get(&k)).and_then(Value::as_object);
        if let Some(merged) = merge_single_qr_account_state(&k, l_acct, r_acct, now_ms) {
            out.insert(k, Value::Object(merged));
        }
    }
    Value::Object(out)
}

/// Imports either a Venire `{ "<acctKey>": { ...state } }` map OR an Original Ptilo `QuickReviewFileSnapshot`
/// into `quick_review_primary`, merging per-account when `merge_with_existing == true`.
pub fn import_quick_review_states_value(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
    merge_with_existing: bool,
) -> Result<usize, PtiloError> {
    if val.get("accounts").and_then(Value::as_object).is_some() {
        let rep = import_from_quick_review_legacy_value(conn, val, now_ms)?;
        return Ok(rep.illust_marks + rep.novel_marks);
    }
    let Some(map) = val.as_object() else {
        return Ok(0);
    };
    let mut restored_marks = 0usize;
    for (raw_key, acct_val) in map {
        let Some(acct_key) = normalize_qr_account_key(raw_key) else {
            continue;
        };
        let Some(remote_obj) = acct_val.as_object() else {
            continue;
        };
        let aid: i64 = acct_key.parse().unwrap_or(0);
        let final_obj = if merge_with_existing {
            if let Some(local_obj) = load_qr_blob_obj(conn, &acct_key)? {
                merge_single_qr_account_state(&acct_key, Some(&local_obj), Some(remote_obj), now_ms)
                    .unwrap_or_else(|| remote_obj.clone())
            } else {
                let mut cloned = remote_obj.clone();
                ensure_qr_state_shape(&mut cloned, aid);
                cloned
            }
        } else {
            let mut cloned = remote_obj.clone();
            ensure_qr_state_shape(&mut cloned, aid);
            cloned
        };
        let illust_cnt = final_obj
            .get("statuses")
            .and_then(Value::as_object)
            .map(|m| {
                m.values()
                    .filter(|v| {
                        v.as_str()
                            .map(normalize_qr_status)
                            .is_some_and(|s| s != "unread")
                    })
                    .count()
            })
            .unwrap_or(0);
        let novel_cnt = final_obj
            .get("novelStatuses")
            .and_then(Value::as_object)
            .map(|m| {
                m.values()
                    .filter(|v| {
                        v.as_str()
                            .map(normalize_qr_status)
                            .is_some_and(|s| s != "unread")
                    })
                    .count()
            })
            .unwrap_or(0);
        restored_marks += illust_cnt + novel_cnt;
        save_qr_blob_obj(conn, &acct_key, &final_obj, now_ms)?;
    }
    Ok(restored_marks)
}
