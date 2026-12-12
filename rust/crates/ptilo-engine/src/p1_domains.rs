use std::collections::{BTreeMap, HashSet};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Map, Value, json};

pub const MAX_BATCH_HISTORY: usize = 20;

pub const P1_DOMAINS_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_notification_claims (
    hostId TEXT NOT NULL PRIMARY KEY,
    owner TEXT NOT NULL DEFAULT '',
    claimedAt INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS ptilo_account_keeps (
    accountId INTEGER NOT NULL DEFAULT 0,
    sourceId TEXT NOT NULL DEFAULT 'pixiv',
    nativeId TEXT NOT NULL,
    createdAt INTEGER NOT NULL,
    PRIMARY KEY(accountId, sourceId, nativeId)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_account_keeps_acct
    ON ptilo_account_keeps(accountId, createdAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_account_watch_later (
    accountId INTEGER NOT NULL DEFAULT 0,
    workId INTEGER NOT NULL,
    workType TEXT NOT NULL DEFAULT 'illust',
    title TEXT NOT NULL DEFAULT '',
    authorName TEXT NOT NULL DEFAULT '',
    coverUrl TEXT NOT NULL DEFAULT '',
    addedAt INTEGER NOT NULL,
    PRIMARY KEY(accountId, workId, workType)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_acct_wl_acct
    ON ptilo_account_watch_later(accountId, addedAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_stats_events (
    eventId TEXT NOT NULL PRIMARY KEY,
    sessionId TEXT NOT NULL DEFAULT '',
    accountId INTEGER NOT NULL DEFAULT 0,
    eventType TEXT NOT NULL,
    workId INTEGER NOT NULL DEFAULT 0,
    workType TEXT NOT NULL DEFAULT 'illust',
    sourceId TEXT NOT NULL DEFAULT 'pixiv',
    durationMs INTEGER NOT NULL DEFAULT 0,
    metadataJson TEXT NOT NULL DEFAULT '{}',
    createdAt INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ptilo_stats_events_acct_ts
    ON ptilo_stats_events(accountId, createdAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_search_sessions (
    sessionId TEXT NOT NULL PRIMARY KEY,
    query TEXT NOT NULL DEFAULT '',
    cursor TEXT NOT NULL DEFAULT '',
    filtersJson TEXT NOT NULL DEFAULT '{}',
    resultsJson TEXT NOT NULL DEFAULT '[]',
    hibernated INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS ptilo_preset_inspector (
    presetId TEXT NOT NULL PRIMARY KEY,
    snapshotIdsJson TEXT NOT NULL DEFAULT '[]',
    readIdsJson TEXT NOT NULL DEFAULT '[]',
    resetWatermarkMs INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS ptilo_reader_progress (
    accountId INTEGER NOT NULL DEFAULT 0,
    workKey TEXT NOT NULL,
    workType TEXT NOT NULL DEFAULT 'novel',
    position INTEGER NOT NULL DEFAULT 0,
    total INTEGER NOT NULL DEFAULT 0,
    chapterIndex INTEGER NOT NULL DEFAULT 0,
    scrollRatio REAL NOT NULL DEFAULT 0.0,
    updatedAt INTEGER NOT NULL,
    PRIMARY KEY(accountId, workKey)
);

CREATE TABLE IF NOT EXISTS ptilo_reader_bookmarks (
    accountId INTEGER NOT NULL DEFAULT 0,
    workKey TEXT NOT NULL,
    bookmarkId TEXT NOT NULL,
    label TEXT NOT NULL DEFAULT '',
    position INTEGER NOT NULL DEFAULT 0,
    excerpt TEXT NOT NULL DEFAULT '',
    createdAt INTEGER NOT NULL,
    PRIMARY KEY(accountId, workKey, bookmarkId)
);

CREATE TABLE IF NOT EXISTS ptilo_reader_highlights (
    accountId INTEGER NOT NULL DEFAULT 0,
    workKey TEXT NOT NULL,
    highlightId TEXT NOT NULL,
    chapterIndex INTEGER NOT NULL DEFAULT 0,
    charOffset INTEGER NOT NULL DEFAULT 0,
    anchor TEXT NOT NULL DEFAULT '',
    quote TEXT NOT NULL DEFAULT '',
    color TEXT NOT NULL DEFAULT 'amber',
    style TEXT NOT NULL DEFAULT 'fill',
    note TEXT NOT NULL DEFAULT '',
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL,
    PRIMARY KEY(accountId, workKey, highlightId)
);

CREATE TABLE IF NOT EXISTS ptilo_novel_rec_batches (
    accountId INTEGER NOT NULL DEFAULT 0,
    recType TEXT NOT NULL DEFAULT 'recommended',
    batchId TEXT NOT NULL,
    itemsJson TEXT NOT NULL DEFAULT '[]',
    createdAt INTEGER NOT NULL,
    PRIMARY KEY(accountId, recType, batchId)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_novel_rec_acct
    ON ptilo_novel_rec_batches(accountId, recType, createdAt DESC);
"#;

pub const P1_SUPPORTED_METHODS: &[&str] = &[
    "quick_review.merge_sync",
    "quick_review.next_batch",
    "quick_review.mark_seen",
    "quick_review.checkpoint_save",
    "quick_review.checkpoint_restore",
    "notification_hub.claim",
    "notification_hub.release",
    "notification_hub.is_claimed",
    "notification_hub.should_emit",
    "keep.clear_account",
    "watch_later.clear_account",
    "stats.record_event",
    "stats.query_events",
    "tags.browse_catalog",
    "search_session.upsert",
    "search_session.get",
    "search_session.hibernate",
    "search_session.list",
    "search.filter_v3_local",
    "preset_inspector.snapshot",
    "preset_inspector.mark_read",
    "preset_inspector.reset",
    "preset_inspector.last",
    "feed.layout.get",
    "feed.layout.set",
    "illustration.ugoira_frames",
    "reader_progress.save",
    "reader_progress.get",
    "reader_progress.clear",
    "reader_progress.list",
    "reader_bookmark.add",
    "reader_bookmark.remove",
    "reader_bookmark.list",
    "reader_highlight.save",
    "reader_highlight.remove",
    "reader_highlight.list",
    "novel_rec_batches.save",
    "novel_rec_batches.load",
    "novel_rec_batches.clear",
];

/// Builds a canonical composite QuickReview read key: `{sourceId}:{workType}:{workId}`.
pub fn composite_review_key(source_id: &str, work_type: &str, work_id: &str) -> String {
    if work_id.contains(':') {
        return work_id.to_string();
    }
    let src = if source_id.trim().is_empty() {
        "pixiv"
    } else {
        source_id.trim()
    };
    let wt = if work_type.trim().is_empty() {
        "illust"
    } else {
        work_type.trim()
    };
    format!("{src}:{wt}:{work_id}")
}

pub fn try_dispatch_p1_domains(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        // ── GAP-REV-004: Multi-device LWW + tombstone merge for QuickReview ──
        "quick_review.merge_sync" => {
            let local = params.get("local").cloned().unwrap_or_else(|| json!({}));
            let remote = params.get("remote").cloned().unwrap_or_else(|| json!({}));
            let merged = merge_quick_review_states(&local, &remote, now_ms);
            envelope(merged)
        }

        // ── GAP-REV-005 & GAP-WS-004: Rust Recall Pager with batch cap ──
        "quick_review.next_batch" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let batch_size = params
                .get("batchSize")
                .and_then(Value::as_u64)
                .unwrap_or(100) as usize;
            let filter_read = params
                .get("filterRead")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let include_partial = params
                .get("includePartialImages")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let candidates = params
                .get("candidates")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let statuses = params
                .get("statuses")
                .and_then(Value::as_object)
                .cloned()
                .unwrap_or_default();

            let mut seen = HashSet::new();
            let mut selected = Vec::new();
            for c in candidates {
                let (key, raw_id) = if let Some(s) = c.as_str() {
                    (s.to_string(), s.to_string())
                } else if let Some(obj) = c.as_object() {
                    let wid = obj
                        .get("workId")
                        .or_else(|| obj.get("id"))
                        .map(|v| {
                            v.as_str()
                                .map(ToOwned::to_owned)
                                .unwrap_or_else(|| v.to_string())
                        })
                        .unwrap_or_default();
                    let src = obj
                        .get("sourceId")
                        .and_then(Value::as_str)
                        .unwrap_or("pixiv");
                    let wt = obj
                        .get("workType")
                        .and_then(Value::as_str)
                        .unwrap_or("illust");
                    (composite_review_key(src, wt, &wid), wid)
                } else {
                    continue;
                };
                if raw_id.is_empty() || !seen.insert(key.clone()) {
                    continue;
                }
                if filter_read {
                    let st = statuses
                        .get(&key)
                        .or_else(|| statuses.get(&raw_id))
                        .and_then(Value::as_str)
                        .unwrap_or("unread");
                    if st == "read" || st == "skipped" || (st == "viewed" && !include_partial) {
                        continue;
                    }
                }
                selected.push(key);
                if batch_size > 0 && selected.len() >= batch_size {
                    break;
                }
            }
            envelope(json!({
                "accountId": aid,
                "workKeys": selected,
                "count": selected.len(),
                "maxBatchHistory": MAX_BATCH_HISTORY,
            }))
        }

        // ── GAP-REV-006: Composite read key + page-level seen tracking ──
        "quick_review.mark_seen" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let src = params
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv");
            let wt = params
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            let wid = params
                .get("workId")
                .map(|v| {
                    v.as_str()
                        .map(ToOwned::to_owned)
                        .unwrap_or_else(|| v.to_string())
                })
                .unwrap_or_default();
            if wid.trim().is_empty() {
                return Err(PtiloError::InvalidArgument {
                    message: "missing workId".into(),
                });
            }
            let page_index = params.get("pageIndex").and_then(Value::as_u64).unwrap_or(0);
            let page_count = params
                .get("pageCount")
                .and_then(Value::as_u64)
                .unwrap_or(1)
                .max(1);
            let comp_key = composite_review_key(src, wt, &wid);
            let blob_key = format!("{aid}:{comp_key}");
            let mut seen_pages: Vec<u64> = get_kv_blob(conn, "qr_seen_pages", &blob_key)?
                .and_then(|s| serde_json::from_str(&s).ok())
                .unwrap_or_default();
            if !seen_pages.contains(&page_index) {
                seen_pages.push(page_index);
                seen_pages.sort_unstable();
            }
            let encoded = serde_json::to_string(&seen_pages).unwrap_or_else(|_| "[]".into());
            upsert_kv_blob(conn, "qr_seen_pages", &blob_key, &encoded, now_ms)?;
            let derived_state = if (seen_pages.len() as u64) >= page_count {
                "read"
            } else {
                "viewed"
            };
            envelope(json!({
                "accountId": aid,
                "compositeKey": comp_key,
                "seenPages": seen_pages,
                "pageCount": page_count,
                "derivedState": derived_state,
            }))
        }

        // ── GAP-WS-004: Account-isolated session checkpoint with requestKey matching ──
        "quick_review.checkpoint_save" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let req_key = req_str(params, "requestKey")?;
            let mut state = params.get("state").cloned().unwrap_or_else(|| json!({}));
            if let Some(hist) = state.get_mut("batchHistory").and_then(Value::as_array_mut)
                && hist.len() > MAX_BATCH_HISTORY
            {
                let trim = hist.len() - MAX_BATCH_HISTORY;
                hist.drain(0..trim);
            }
            let payload = json!({
                "accountId": aid,
                "requestKey": req_key,
                "savedAt": now_ms,
                "state": state,
            });
            upsert_kv_blob(
                conn,
                "qr_checkpoint",
                &format!("{aid}:{req_key}"),
                &payload.to_string(),
                now_ms,
            )?;
            envelope(json!({ "saved": true, "accountId": aid, "requestKey": req_key }))
        }
        "quick_review.checkpoint_restore" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let req_key = req_str(params, "requestKey")?;
            let found = get_kv_blob(conn, "qr_checkpoint", &format!("{aid}:{req_key}"))?
                .and_then(|s| serde_json::from_str::<Value>(&s).ok())
                .filter(|v| v.get("requestKey").and_then(Value::as_str) == Some(req_key));
            envelope(json!({
                "matched": found.is_some(),
                "checkpoint": found,
            }))
        }

        // ── GAP-WS-006: Notification Hub Claim Table & 3-Gate Emission Check ──
        "notification_hub.claim" => {
            let host_id = req_str(params, "hostId")?;
            let owner = params
                .get("owner")
                .and_then(Value::as_str)
                .unwrap_or("default");
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_notification_claims (hostId, owner, claimedAt) VALUES (?1, ?2, ?3);",
                params![host_id, owner, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "hostId": host_id, "claimed": true, "owner": owner }))
        }
        "notification_hub.release" => {
            let host_id = req_str(params, "hostId")?;
            let n = conn
                .execute(
                    "DELETE FROM ptilo_notification_claims WHERE hostId = ?1;",
                    params![host_id],
                )
                .map_err(sql_err)?;
            envelope(json!({ "hostId": host_id, "released": n > 0 }))
        }
        "notification_hub.is_claimed" => {
            let host_id = req_str(params, "hostId")?;
            let exists: i64 = conn
                .query_row(
                    "SELECT COUNT(*) FROM ptilo_notification_claims WHERE hostId = ?1;",
                    params![host_id],
                    |r| r.get(0),
                )
                .map_err(sql_err)?;
            envelope(json!({ "hostId": host_id, "claimed": exists > 0 }))
        }
        "notification_hub.should_emit" => {
            let host_id = params.get("hostId").and_then(Value::as_str).unwrap_or("");
            let global_enabled = params
                .get("globalEnabled")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let channel_enabled = params
                .get("channelEnabled")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let session_dnd = params
                .get("sessionDnd")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let progress_active = params
                .get("progressControllerActive")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let claimed = if host_id.is_empty() {
                false
            } else {
                conn.query_row(
                    "SELECT COUNT(*) FROM ptilo_notification_claims WHERE hostId = ?1;",
                    params![host_id],
                    |r| r.get::<_, i64>(0),
                )
                .unwrap_or(0)
                    > 0
            };
            let allowed = global_enabled && channel_enabled && !session_dnd && !progress_active;
            let blocked_reason = if !global_enabled || !channel_enabled {
                Some("disabled_by_setting")
            } else if session_dnd {
                Some("session_dnd")
            } else if progress_active {
                Some("progress_controller_active")
            } else {
                None
            };
            envelope(json!({
                "shouldEmit": allowed,
                "hostClaimed": claimed,
                "blockedReason": blocked_reason,
            }))
        }

        // ── GAP-ME-004 & GAP-ME-005: Account-isolated multi-source Keep & WatchLater ──
        "keep.clear_account" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let n = conn
                .execute(
                    "DELETE FROM ptilo_account_keeps WHERE accountId = ?1;",
                    params![aid],
                )
                .map_err(sql_err)?;
            envelope(json!({ "accountId": aid, "cleared": n }))
        }
        "watch_later.clear_account" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let n = conn
                .execute(
                    "DELETE FROM ptilo_account_watch_later WHERE accountId = ?1;",
                    params![aid],
                )
                .map_err(sql_err)?;
            envelope(json!({ "accountId": aid, "cleared": n }))
        }

        // ── GAP-ME-006: Stats Event & Session Repository ──
        "stats.record_event" => {
            let eid = params
                .get("eventId")
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| format!("evt_{now_ms}"));
            let sid = params
                .get("sessionId")
                .and_then(Value::as_str)
                .unwrap_or("default");
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let etype = req_str(params, "eventType")?;
            let wid = params.get("workId").and_then(Value::as_i64).unwrap_or(0);
            let wtype = params
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("illust");
            let src = params
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv");
            let dur = params
                .get("durationMs")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let meta = params
                .get("metadata")
                .map(Value::to_string)
                .unwrap_or_else(|| "{}".into());
            let ts = params
                .get("createdAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_stats_events \
                 (eventId, sessionId, accountId, eventType, workId, workType, sourceId, durationMs, metadataJson, createdAt) \
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10);",
                params![eid, sid, aid, etype, wid, wtype, src, dur, meta, ts],
            )
            .map_err(sql_err)?;
            envelope(json!({ "eventId": eid, "sessionId": sid, "recorded": true }))
        }
        "stats.query_events" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let limit = params
                .get("limit")
                .and_then(Value::as_i64)
                .unwrap_or(200)
                .clamp(1, 1000);
            let etype_filter = params
                .get("eventType")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty());
            let mut stmt = conn
                .prepare(
                    "SELECT eventId, sessionId, eventType, workId, workType, sourceId, durationMs, metadataJson, createdAt \
                     FROM ptilo_stats_events WHERE accountId = ?1 ORDER BY createdAt DESC LIMIT ?2;",
                )
                .map_err(sql_err)?;
            let mut events = Vec::new();
            let mut sessions = HashSet::new();
            let mut total_duration_ms = 0i64;
            for row in stmt
                .query_map(params![aid, limit], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, String>(2)?,
                        r.get::<_, i64>(3)?,
                        r.get::<_, String>(4)?,
                        r.get::<_, String>(5)?,
                        r.get::<_, i64>(6)?,
                        r.get::<_, String>(7)?,
                        r.get::<_, i64>(8)?,
                    ))
                })
                .map_err(sql_err)?
            {
                let (eid, sid, et, wid, wt, src, dur, meta_s, ts) = row.map_err(sql_err)?;
                if let Some(f) = etype_filter
                    && et != f
                {
                    continue;
                }
                sessions.insert(sid.clone());
                total_duration_ms += dur;
                let meta: Value = serde_json::from_str(&meta_s).unwrap_or_else(|_| json!({}));
                events.push(json!({
                    "eventId": eid,
                    "sessionId": sid,
                    "eventType": et,
                    "workId": wid,
                    "workType": wt,
                    "sourceId": src,
                    "durationMs": dur,
                    "metadata": meta,
                    "createdAt": ts,
                }));
            }
            envelope(json!({
                "accountId": aid,
                "count": events.len(),
                "sessionCount": sessions.len(),
                "totalDurationMs": total_duration_ms,
                "events": events,
            }))
        }

        // ── GAP-TAG-010: Tag Browser & Official Categories (grouping, overlap priority, representative work) ──
        "tags.browse_catalog" => {
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let mut by_tag: BTreeMap<String, (usize, Option<Value>)> = BTreeMap::new();
            for item in &items {
                let Some(tags) = item.get("tags").and_then(Value::as_array) else {
                    continue;
                };
                let bm = item
                    .get("bookmarks")
                    .or_else(|| item.get("totalBookmarks"))
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                for t in tags {
                    let name = t
                        .as_str()
                        .or_else(|| t.get("name").and_then(Value::as_str))
                        .unwrap_or("")
                        .trim();
                    if name.is_empty() {
                        continue;
                    }
                    let entry = by_tag.entry(name.to_string()).or_insert((0, None));
                    entry.0 += 1;
                    let replace = match &entry.1 {
                        None => true,
                        Some(prev) => {
                            let prev_bm = prev
                                .get("bookmarks")
                                .or_else(|| prev.get("totalBookmarks"))
                                .and_then(Value::as_i64)
                                .unwrap_or(0);
                            bm > prev_bm
                        }
                    };
                    if replace {
                        entry.1 = Some(item.clone());
                    }
                }
            }
            // Official category buckets with deterministic overlap priority: character > original > scenery > style
            let mut categories: BTreeMap<&str, Vec<Value>> = BTreeMap::from([
                ("character", Vec::new()),
                ("original", Vec::new()),
                ("scenery", Vec::new()),
                ("style", Vec::new()),
            ]);
            for (tag, (count, rep)) in &by_tag {
                let lower = tag.to_ascii_lowercase();
                let cat = if lower.contains("白面鸮")
                    || lower.contains("ptilopsis")
                    || lower.contains("arknights")
                    || lower.contains("少女")
                {
                    "character"
                } else if lower.contains("原创") || lower.contains("original") {
                    "original"
                } else if lower.contains("风景")
                    || lower.contains("星空")
                    || lower.contains("背景")
                    || lower.contains("landscape")
                {
                    "scenery"
                } else {
                    "style"
                };
                categories.get_mut(cat).unwrap().push(json!({
                    "tag": tag,
                    "count": count,
                    "representativeWorkId": rep.as_ref().and_then(|r| r.get("id")).cloned().unwrap_or(Value::Null),
                }));
            }
            envelope(json!({
                "totalTags": by_tag.len(),
                "categories": categories,
            }))
        }

        // ── GAP-SRCH-001 & GAP-SRCH-002: Multi-search bubble sessions & hibernation ──
        "search_session.upsert" => {
            let sid = req_str(params, "sessionId")?;
            let query = params.get("query").and_then(Value::as_str).unwrap_or("");
            let cursor = params.get("cursor").and_then(Value::as_str).unwrap_or("");
            let filters = params
                .get("filters")
                .map(Value::to_string)
                .unwrap_or_else(|| "{}".into());
            let results = params
                .get("results")
                .map(Value::to_string)
                .unwrap_or_else(|| "[]".into());
            let hibernated = i64::from(
                params
                    .get("hibernated")
                    .and_then(Value::as_bool)
                    .unwrap_or(false),
            );
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_search_sessions \
                 (sessionId, query, cursor, filtersJson, resultsJson, hibernated, updatedAt) \
                 VALUES (?1,?2,?3,?4,?5,?6,?7);",
                params![sid, query, cursor, filters, results, hibernated, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "sessionId": sid, "saved": true }))
        }
        "search_session.get" => {
            let sid = req_str(params, "sessionId")?;
            let row = conn
                .query_row(
                    "SELECT sessionId, query, cursor, filtersJson, resultsJson, hibernated, updatedAt \
                     FROM ptilo_search_sessions WHERE sessionId = ?1;",
                    params![sid],
                    |r| {
                        Ok(json!({
                            "sessionId": r.get::<_, String>(0)?,
                            "query": r.get::<_, String>(1)?,
                            "cursor": r.get::<_, String>(2)?,
                            "filters": serde_json::from_str::<Value>(&r.get::<_, String>(3)?).unwrap_or_else(|_| json!({})),
                            "results": serde_json::from_str::<Value>(&r.get::<_, String>(4)?).unwrap_or_else(|_| json!([])),
                            "hibernated": r.get::<_, i64>(5)? != 0,
                            "updatedAt": r.get::<_, i64>(6)?,
                        }))
                    },
                )
                .optional()
                .map_err(sql_err)?;
            envelope(row.unwrap_or(Value::Null))
        }
        "search_session.hibernate" => {
            let sid = req_str(params, "sessionId")?;
            let affected = conn
                .execute(
                    "UPDATE ptilo_search_sessions SET resultsJson = '[]', hibernated = 1, updatedAt = ?2 WHERE sessionId = ?1;",
                    params![sid, now_ms],
                )
                .map_err(sql_err)?;
            envelope(json!({ "sessionId": sid, "hibernated": affected > 0 }))
        }
        "search_session.list" => {
            let mut stmt = conn
                .prepare("SELECT sessionId, query, cursor, hibernated, updatedAt FROM ptilo_search_sessions ORDER BY updatedAt DESC;")
                .map_err(sql_err)?;
            let mut list = Vec::new();
            for row in stmt
                .query_map([], |r| {
                    Ok(json!({
                        "sessionId": r.get::<_, String>(0)?,
                        "query": r.get::<_, String>(1)?,
                        "cursor": r.get::<_, String>(2)?,
                        "hibernated": r.get::<_, i64>(3)? != 0,
                        "updatedAt": r.get::<_, i64>(4)?,
                    }))
                })
                .map_err(sql_err)?
            {
                list.push(row.map_err(sql_err)?);
            }
            envelope(Value::Array(list))
        }

        // ── GAP-SRCH-006: Search V3 client-side fallback filter in Rust ──
        "search.filter_v3_local" => {
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let min_bm = params
                .get("minBookmarks")
                .or_else(|| params.get("usersIn"))
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let ratio = params
                .get("ratioPattern")
                .and_then(Value::as_str)
                .unwrap_or("all");
            let ai_mode = params
                .get("aiMode")
                .and_then(Value::as_str)
                .unwrap_or("all");
            let start_date = params
                .get("startDate")
                .and_then(Value::as_str)
                .unwrap_or("");
            let end_date = params.get("endDate").and_then(Value::as_str).unwrap_or("");
            let filtered: Vec<Value> = items
                .into_iter()
                .filter(|it| {
                    let bm = it
                        .get("bookmarks")
                        .or_else(|| it.get("totalBookmarks"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0);
                    if bm < min_bm {
                        return false;
                    }
                    let is_ai = it.get("isAi").and_then(Value::as_bool).unwrap_or(false)
                        || it.get("aiType").and_then(Value::as_i64).unwrap_or(0) == 2;
                    if ai_mode == "hide_ai" && is_ai {
                        return false;
                    }
                    if ai_mode == "only_ai" && !is_ai {
                        return false;
                    }
                    let w = it.get("width").and_then(Value::as_i64).unwrap_or(1000);
                    let h = it.get("height").and_then(Value::as_i64).unwrap_or(1000);
                    match ratio {
                        "landscape" if w <= h => return false,
                        "portrait" if h <= w => return false,
                        "square" if (w - h).abs() * 10 > w.max(h) => return false,
                        _ => {}
                    }
                    if let Some(d) = it.get("createDate").and_then(Value::as_str) {
                        let date_part = d.get(..10).unwrap_or(d);
                        if !start_date.is_empty() && date_part < start_date {
                            return false;
                        }
                        if !end_date.is_empty() && date_part > end_date {
                            return false;
                        }
                    }
                    true
                })
                .collect();
            envelope(json!({ "count": filtered.len(), "items": filtered }))
        }

        // ── GAP-SRCH-009: Preset Inspector (snapshot, unread, reset, last preset) ──
        "preset_inspector.snapshot" => {
            let pid = req_str(params, "presetId")?;
            let ids: Vec<String> = params
                .get("workIds")
                .and_then(Value::as_array)
                .map(|a| {
                    a.iter()
                        .map(|v| {
                            v.as_str()
                                .map(ToOwned::to_owned)
                                .unwrap_or_else(|| v.to_string())
                        })
                        .collect()
                })
                .unwrap_or_default();
            let prev_read: HashSet<String> = conn
                .query_row(
                    "SELECT readIdsJson FROM ptilo_preset_inspector WHERE presetId = ?1;",
                    params![pid],
                    |r| r.get::<_, String>(0),
                )
                .optional()
                .map_err(sql_err)?
                .and_then(|s| serde_json::from_str(&s).ok())
                .unwrap_or_default();
            let unread_count = ids.iter().filter(|id| !prev_read.contains(*id)).count();
            let snap_json = serde_json::to_string(&ids).unwrap_or_else(|_| "[]".into());
            let read_vec: Vec<String> = prev_read.into_iter().collect();
            let read_json = serde_json::to_string(&read_vec).unwrap_or_else(|_| "[]".into());
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_preset_inspector (presetId, snapshotIdsJson, readIdsJson, resetWatermarkMs, updatedAt) \
                 VALUES (?1, ?2, ?3, COALESCE((SELECT resetWatermarkMs FROM ptilo_preset_inspector WHERE presetId = ?1), 0), ?4);",
                params![pid, snap_json, read_json, now_ms],
            )
            .map_err(sql_err)?;
            upsert_kv_blob(conn, "preset_inspector", "last_preset_id", pid, now_ms)?;
            envelope(
                json!({ "presetId": pid, "totalCount": ids.len(), "unreadCount": unread_count }),
            )
        }
        "preset_inspector.mark_read" => {
            let pid = req_str(params, "presetId")?;
            let mark_ids: Vec<String> = params
                .get("workIds")
                .and_then(Value::as_array)
                .map(|a| {
                    a.iter()
                        .map(|v| {
                            v.as_str()
                                .map(ToOwned::to_owned)
                                .unwrap_or_else(|| v.to_string())
                        })
                        .collect()
                })
                .unwrap_or_default();
            let row: Option<(String, String)> = conn
                .query_row(
                    "SELECT snapshotIdsJson, readIdsJson FROM ptilo_preset_inspector WHERE presetId = ?1;",
                    params![pid],
                    |r| Ok((r.get(0)?, r.get(1)?)),
                )
                .optional()
                .map_err(sql_err)?;
            let (snap_s, read_s) = row.unwrap_or_else(|| ("[]".into(), "[]".into()));
            let snap: Vec<String> = serde_json::from_str(&snap_s).unwrap_or_default();
            let mut read_set: HashSet<String> = serde_json::from_str(&read_s).unwrap_or_default();
            for id in mark_ids {
                read_set.insert(id);
            }
            let unread = snap.iter().filter(|id| !read_set.contains(*id)).count();
            let read_vec: Vec<String> = read_set.into_iter().collect();
            let read_json = serde_json::to_string(&read_vec).unwrap_or_else(|_| "[]".into());
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_preset_inspector (presetId, snapshotIdsJson, readIdsJson, resetWatermarkMs, updatedAt) \
                 VALUES (?1, ?2, ?3, COALESCE((SELECT resetWatermarkMs FROM ptilo_preset_inspector WHERE presetId = ?1), 0), ?4);",
                params![pid, snap_s, read_json, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "presetId": pid, "unreadCount": unread }))
        }
        "preset_inspector.reset" => {
            let pid = req_str(params, "presetId")?;
            conn.execute(
                "UPDATE ptilo_preset_inspector SET readIdsJson = '[]', resetWatermarkMs = ?2, updatedAt = ?2 WHERE presetId = ?1;",
                params![pid, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "presetId": pid, "reset": true, "resetWatermarkMs": now_ms }))
        }
        "preset_inspector.last" => {
            let last = get_kv_blob(conn, "preset_inspector", "last_preset_id")?;
            envelope(json!({ "lastPresetId": last }))
        }

        // ── GAP-DISC-003: Per-destination feed layout mode ──
        "feed.layout.get" => {
            let dest = req_str(params, "destination")?;
            let val = get_kv_blob(conn, "feed_layout", dest)?;
            envelope(
                json!({ "destination": dest, "layoutMode": val.unwrap_or_else(|| "masonry".into()) }),
            )
        }
        "feed.layout.set" => {
            let dest = req_str(params, "destination")?;
            let mode = req_str(params, "layoutMode")?;
            upsert_kv_blob(conn, "feed_layout", dest, mode, now_ms)?;
            envelope(json!({ "destination": dest, "layoutMode": mode }))
        }

        // ── GAP-DET-016: Ugoira frame timetable ──
        "illustration.ugoira_frames" => {
            let frames = params
                .get("frames")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let mut timetable = Vec::new();
            let mut total_ms = 0i64;
            for (idx, f) in frames.iter().enumerate() {
                let file = f.get("file").and_then(Value::as_str).unwrap_or("");
                let delay = f
                    .get("delay")
                    .or_else(|| f.get("delayMs"))
                    .and_then(Value::as_i64)
                    .unwrap_or(60)
                    .clamp(10, 5000);
                timetable.push(json!({
                    "index": idx,
                    "file": file,
                    "delayMs": delay,
                    "startMs": total_ms,
                }));
                total_ms += delay;
            }
            envelope(json!({
                "frameCount": timetable.len(),
                "totalDurationMs": total_ms,
                "frames": timetable,
            }))
        }

        // ── GAP-READ-003: Account-isolated reader progress & bookmarks ──
        "reader_progress.save" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = req_str(params, "workKey")?;
            let wt = params
                .get("workType")
                .and_then(Value::as_str)
                .unwrap_or("novel");
            let pos = params
                .get("position")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let total = params
                .get("total")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let chapter = params
                .get("chapterIndex")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let ratio = params
                .get("scrollRatio")
                .and_then(Value::as_f64)
                .unwrap_or(0.0)
                .clamp(0.0, 1.0);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_reader_progress \
                 (accountId, workKey, workType, position, total, chapterIndex, scrollRatio, updatedAt) \
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8);",
                params![aid, work_key, wt, pos, total, chapter, ratio, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "accountId": aid, "workKey": work_key, "saved": true }))
        }
        "reader_progress.get" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = req_str(params, "workKey")?;
            let row = conn
                .query_row(
                    "SELECT workKey, workType, position, total, chapterIndex, scrollRatio, updatedAt \
                     FROM ptilo_reader_progress WHERE accountId = ?1 AND workKey = ?2;",
                    params![aid, work_key],
                    |r| {
                        Ok(json!({
                            "accountId": aid,
                            "workKey": r.get::<_, String>(0)?,
                            "workType": r.get::<_, String>(1)?,
                            "position": r.get::<_, i64>(2)?,
                            "total": r.get::<_, i64>(3)?,
                            "chapterIndex": r.get::<_, i64>(4)?,
                            "scrollRatio": r.get::<_, f64>(5)?,
                            "updatedAt": r.get::<_, i64>(6)?,
                        }))
                    },
                )
                .optional()
                .map_err(sql_err)?;
            envelope(row.unwrap_or(Value::Null))
        }
        "reader_progress.clear" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = params.get("workKey").and_then(Value::as_str);
            let n = if let Some(wk) = work_key {
                conn.execute(
                    "DELETE FROM ptilo_reader_progress WHERE accountId = ?1 AND workKey = ?2;",
                    params![aid, wk],
                )
                .map_err(sql_err)?
            } else {
                conn.execute(
                    "DELETE FROM ptilo_reader_progress WHERE accountId = ?1;",
                    params![aid],
                )
                .map_err(sql_err)?
            };
            envelope(json!({ "accountId": aid, "cleared": n }))
        }
        "reader_progress.list" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let mut stmt = conn
                .prepare(
                    "SELECT workKey, workType, position, total, chapterIndex, scrollRatio, updatedAt \
                     FROM ptilo_reader_progress WHERE accountId = ?1 ORDER BY updatedAt DESC LIMIT 200;",
                )
                .map_err(sql_err)?;
            let mut list = Vec::new();
            for row in stmt
                .query_map(params![aid], |r| {
                    Ok(json!({
                        "workKey": r.get::<_, String>(0)?,
                        "workType": r.get::<_, String>(1)?,
                        "position": r.get::<_, i64>(2)?,
                        "total": r.get::<_, i64>(3)?,
                        "chapterIndex": r.get::<_, i64>(4)?,
                        "scrollRatio": r.get::<_, f64>(5)?,
                        "updatedAt": r.get::<_, i64>(6)?,
                    }))
                })
                .map_err(sql_err)?
            {
                list.push(row.map_err(sql_err)?);
            }
            envelope(Value::Array(list))
        }
        "reader_bookmark.add" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = req_str(params, "workKey")?;
            let bid = params
                .get("bookmarkId")
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| format!("bm_{now_ms}"));
            let label = params.get("label").and_then(Value::as_str).unwrap_or("");
            let pos = params
                .get("position")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let excerpt = params.get("excerpt").and_then(Value::as_str).unwrap_or("");
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_reader_bookmarks \
                 (accountId, workKey, bookmarkId, label, position, excerpt, createdAt) \
                 VALUES (?1,?2,?3,?4,?5,?6,?7);",
                params![aid, work_key, bid, label, pos, excerpt, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "bookmarkId": bid, "saved": true }))
        }
        "reader_bookmark.remove" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = req_str(params, "workKey")?;
            let bid = req_str(params, "bookmarkId")?;
            let n = conn
                .execute(
                    "DELETE FROM ptilo_reader_bookmarks WHERE accountId = ?1 AND workKey = ?2 AND bookmarkId = ?3;",
                    params![aid, work_key, bid],
                )
                .map_err(sql_err)?;
            envelope(json!({ "bookmarkId": bid, "removed": n > 0 }))
        }
        "reader_bookmark.list" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = req_str(params, "workKey")?;
            let mut stmt = conn
                .prepare(
                    "SELECT bookmarkId, label, position, excerpt, createdAt \
                     FROM ptilo_reader_bookmarks WHERE accountId = ?1 AND workKey = ?2 ORDER BY position ASC;",
                )
                .map_err(sql_err)?;
            let mut list = Vec::new();
            for row in stmt
                .query_map(params![aid, work_key], |r| {
                    Ok(json!({
                        "bookmarkId": r.get::<_, String>(0)?,
                        "label": r.get::<_, String>(1)?,
                        "position": r.get::<_, i64>(2)?,
                        "excerpt": r.get::<_, String>(3)?,
                        "createdAt": r.get::<_, i64>(4)?,
                    }))
                })
                .map_err(sql_err)?
            {
                list.push(row.map_err(sql_err)?);
            }
            envelope(Value::Array(list))
        }

        "reader_highlight.save" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = req_str(params, "workKey")?;
            let hid = params
                .get("highlightId")
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| format!("hl_{now_ms}"));
            let s = |k: &str, d: &'static str| {
                params
                    .get(k)
                    .and_then(Value::as_str)
                    .unwrap_or(d)
                    .to_owned()
            };
            let ch = params
                .get("chapterIndex")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let off = params
                .get("charOffset")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let created = params
                .get("createdAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_reader_highlights \
                 (accountId, workKey, highlightId, chapterIndex, charOffset, anchor, quote, color, style, note, createdAt, updatedAt) \
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12);",
                params![aid, work_key, hid, ch, off, s("anchor", ""), s("quote", ""), s("color", "amber"), s("style", "fill"), s("note", ""), created, now_ms],
            )
            .map_err(sql_err)?;
            envelope(json!({ "highlightId": hid, "saved": true }))
        }
        "reader_highlight.remove" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = req_str(params, "workKey")?;
            let hid = req_str(params, "highlightId")?;
            let n = conn
                .execute(
                    "DELETE FROM ptilo_reader_highlights WHERE accountId = ?1 AND workKey = ?2 AND highlightId = ?3;",
                    params![aid, work_key, hid],
                )
                .map_err(sql_err)?;
            envelope(json!({ "highlightId": hid, "removed": n > 0 }))
        }
        "reader_highlight.list" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let work_key = req_str(params, "workKey")?;
            let mut stmt = conn
                .prepare(
                    "SELECT highlightId, chapterIndex, charOffset, anchor, quote, color, style, note, createdAt, updatedAt \
                     FROM ptilo_reader_highlights WHERE accountId = ?1 AND workKey = ?2 ORDER BY chapterIndex ASC, charOffset ASC;",
                )
                .map_err(sql_err)?;
            let mut list = Vec::new();
            for row in stmt
                .query_map(params![aid, work_key], |r| {
                    Ok(json!({
                        "highlightId": r.get::<_, String>(0)?,
                        "chapterIndex": r.get::<_, i64>(1)?,
                        "charOffset": r.get::<_, i64>(2)?,
                        "anchor": r.get::<_, String>(3)?,
                        "quote": r.get::<_, String>(4)?,
                        "color": r.get::<_, String>(5)?,
                        "style": r.get::<_, String>(6)?,
                        "note": r.get::<_, String>(7)?,
                        "createdAt": r.get::<_, i64>(8)?,
                        "updatedAt": r.get::<_, i64>(9)?,
                    }))
                })
                .map_err(sql_err)?
            {
                list.push(row.map_err(sql_err)?);
            }
            envelope(Value::Array(list))
        }

        // ── GAP-READ-009: Novel Recommendation History Batches ──
        "novel_rec_batches.save" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let rec_type = params
                .get("recType")
                .and_then(Value::as_str)
                .unwrap_or("recommended");
            let bid = params
                .get("batchId")
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| format!("nrec_{now_ms}"));
            let items = params.get("items").cloned().unwrap_or_else(|| json!([]));
            let encoded = items.to_string();
            let write_res = conn.execute(
                "INSERT OR REPLACE INTO ptilo_novel_rec_batches (accountId, recType, batchId, itemsJson, createdAt) \
                 VALUES (?1,?2,?3,?4,?5);",
                params![aid, rec_type, bid, encoded, now_ms],
            );
            match write_res {
                Ok(_) => {
                    envelope(json!({ "batchId": bid, "saved": true, "writeWarning": Value::Null }))
                }
                Err(e) => envelope(
                    json!({ "batchId": bid, "saved": false, "writeWarning": e.to_string() }),
                ),
            }
        }
        "novel_rec_batches.load" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let rec_type = params
                .get("recType")
                .and_then(Value::as_str)
                .unwrap_or("recommended");
            let refresh_failed = params
                .get("refreshFailed")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            if refresh_failed {
                // Never silently replay stale batch on explicit refresh failure
                return Ok(Some(envelope(json!({
                    "accountId": aid,
                    "recType": rec_type,
                    "replayed": false,
                    "shouldShowRetry": true,
                    "batches": [],
                }))));
            }
            let limit = params
                .get("limit")
                .and_then(Value::as_i64)
                .unwrap_or(20)
                .clamp(1, 50);
            let mut stmt = conn
                .prepare(
                    "SELECT batchId, itemsJson, createdAt FROM ptilo_novel_rec_batches \
                     WHERE accountId = ?1 AND recType = ?2 ORDER BY createdAt DESC LIMIT ?3;",
                )
                .map_err(sql_err)?;
            let mut batches = Vec::new();
            for row in stmt
                .query_map(params![aid, rec_type, limit], |r| {
                    Ok(json!({
                        "batchId": r.get::<_, String>(0)?,
                        "items": serde_json::from_str::<Value>(&r.get::<_, String>(1)?).unwrap_or_else(|_| json!([])),
                        "createdAt": r.get::<_, i64>(2)?,
                    }))
                })
                .map_err(sql_err)?
            {
                batches.push(row.map_err(sql_err)?);
            }
            envelope(json!({
                "accountId": aid,
                "recType": rec_type,
                "replayed": !batches.is_empty(),
                "shouldShowRetry": false,
                "batches": batches,
            }))
        }
        "novel_rec_batches.clear" => {
            let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let rec_type = params.get("recType").and_then(Value::as_str);
            let n = if let Some(rt) = rec_type {
                conn.execute(
                    "DELETE FROM ptilo_novel_rec_batches WHERE accountId = ?1 AND recType = ?2;",
                    params![aid, rt],
                )
                .map_err(sql_err)?
            } else {
                conn.execute(
                    "DELETE FROM ptilo_novel_rec_batches WHERE accountId = ?1;",
                    params![aid],
                )
                .map_err(sql_err)?
            };
            envelope(json!({ "accountId": aid, "cleared": n }))
        }

        _ => return Ok(None),
    };
    Ok(Some(out))
}

/// LWW + tombstone merge for QuickReview state (GAP-REV-004).
pub fn merge_quick_review_states(local: &Value, remote: &Value, now_ms: i64) -> Value {
    let local_ts = local.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
    let remote_ts = remote.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
    let local_wm = local
        .get("resetWatermarkMs")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let remote_wm = remote
        .get("resetWatermarkMs")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let merged_wm = local_wm.max(remote_wm);

    let mut tombstones = Map::new();
    for src in [local, remote] {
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

    let mut keys = HashSet::new();
    if let Some(m) = local.get("statuses").and_then(Value::as_object) {
        keys.extend(m.keys().cloned());
    }
    if let Some(m) = remote.get("statuses").and_then(Value::as_object) {
        keys.extend(m.keys().cloned());
    }

    let mut statuses = Map::new();
    for k in keys {
        let tb_ts = tombstones.get(&k).and_then(Value::as_i64).unwrap_or(0);
        let lv = local
            .get("statuses")
            .and_then(Value::as_object)
            .and_then(|m| m.get(&k))
            .and_then(Value::as_str);
        let rv = remote
            .get("statuses")
            .and_then(Value::as_object)
            .and_then(|m| m.get(&k))
            .and_then(Value::as_str);

        let chosen = if tb_ts > 0 && tb_ts >= local_ts && tb_ts >= remote_ts {
            if lv == Some("skipped") || rv == Some("skipped") {
                "skipped"
            } else {
                "unread"
            }
        } else if remote_ts > local_ts {
            rv.or(lv).unwrap_or("unread")
        } else {
            lv.or(rv).unwrap_or("unread")
        };
        statuses.insert(k, json!(chosen));
    }

    json!({
        "updatedAt": now_ms,
        "resetWatermarkMs": merged_wm,
        "resetTombstones": Value::Object(tombstones),
        "statuses": Value::Object(statuses),
    })
}

fn upsert_kv_blob(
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

fn get_kv_blob(conn: &Connection, ns: &str, key: &str) -> Result<Option<String>, PtiloError> {
    conn.query_row(
        "SELECT value FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
        params![ns, key],
        |r| r.get(0),
    )
    .optional()
    .map_err(sql_err)
}

fn req_str<'a>(p: &'a Value, k: &str) -> Result<&'a str, PtiloError> {
    p.get(k)
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("missing string param: {k}"),
        })
}

fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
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

    fn mem_conn() -> Connection {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(DESKTOP_STORAGE_EXT_SQL).unwrap();
        conn.execute_batch(P1_DOMAINS_SQL).unwrap();
        conn
    }

    #[test]
    fn quick_review_sync_pager_seen_and_checkpoint_work() {
        let conn = mem_conn();
        // GAP-REV-004: tombstone wins over stale read
        let merged = try_dispatch_p1_domains(
            &conn,
            "quick_review.merge_sync",
            &json!({
                "local": { "updatedAt": 1000, "statuses": { "101": "read", "102": "skipped" }, "resetTombstones": { "101": 1500 } },
                "remote": { "updatedAt": 1200, "statuses": { "101": "read", "103": "read" } }
            }),
            2000,
        )
        .unwrap()
        .unwrap();
        assert_eq!(merged["data"]["statuses"]["101"], json!("unread"));
        assert_eq!(merged["data"]["statuses"]["103"], json!("read"));

        // GAP-REV-006: composite key & page-level seen
        let s1 = try_dispatch_p1_domains(
            &conn,
            "quick_review.mark_seen",
            &json!({ "accountId": 1, "sourceId": "danbooru", "workType": "illust", "workId": "99", "pageIndex": 0, "pageCount": 2 }),
            2100,
        )
        .unwrap()
        .unwrap();
        assert_eq!(s1["data"]["compositeKey"], json!("danbooru:illust:99"));
        assert_eq!(s1["data"]["derivedState"], json!("viewed"));
        let s2 = try_dispatch_p1_domains(
            &conn,
            "quick_review.mark_seen",
            &json!({ "accountId": 1, "sourceId": "danbooru", "workType": "illust", "workId": "99", "pageIndex": 1, "pageCount": 2 }),
            2200,
        )
        .unwrap()
        .unwrap();
        assert_eq!(s2["data"]["derivedState"], json!("read"));

        // GAP-WS-004: checkpoint requestKey match & history cap
        let big_hist: Vec<Value> = (0..30).map(|i| json!({ "id": format!("b{i}") })).collect();
        try_dispatch_p1_domains(
            &conn,
            "quick_review.checkpoint_save",
            &json!({ "accountId": 5, "requestKey": "following:illust", "state": { "batchHistory": big_hist } }),
            2300,
        )
        .unwrap();
        let restored = try_dispatch_p1_domains(
            &conn,
            "quick_review.checkpoint_restore",
            &json!({ "accountId": 5, "requestKey": "following:illust" }),
            2400,
        )
        .unwrap()
        .unwrap();
        assert_eq!(restored["data"]["matched"], json!(true));
        assert_eq!(
            restored["data"]["checkpoint"]["state"]["batchHistory"]
                .as_array()
                .unwrap()
                .len(),
            MAX_BATCH_HISTORY
        );
    }

    #[test]
    fn notification_hub_stats_search_sessions_presets_reader_and_novel_rec_batches_work() {
        let conn = mem_conn();

        // GAP-WS-006
        try_dispatch_p1_domains(
            &conn,
            "notification_hub.claim",
            &json!({ "hostId": "win_1", "owner": "ptilo" }),
            1000,
        )
        .unwrap();
        let claimed = try_dispatch_p1_domains(
            &conn,
            "notification_hub.is_claimed",
            &json!({ "hostId": "win_1" }),
            1001,
        )
        .unwrap()
        .unwrap();
        assert_eq!(claimed["data"]["claimed"], json!(true));
        let blocked = try_dispatch_p1_domains(
            &conn,
            "notification_hub.should_emit",
            &json!({ "hostId": "win_1", "sessionDnd": true }),
            1002,
        )
        .unwrap()
        .unwrap();
        assert_eq!(blocked["data"]["shouldEmit"], json!(false));

        // GAP-ME-006
        try_dispatch_p1_domains(
            &conn,
            "stats.record_event",
            &json!({ "accountId": 7, "sessionId": "s1", "eventType": "view", "workId": 100, "durationMs": 5000 }),
            1100,
        )
        .unwrap();
        let q = try_dispatch_p1_domains(
            &conn,
            "stats.query_events",
            &json!({ "accountId": 7 }),
            1101,
        )
        .unwrap()
        .unwrap();
        assert_eq!(q["data"]["count"], json!(1));
        assert_eq!(q["data"]["totalDurationMs"], json!(5000));

        // GAP-SRCH-001 & GAP-SRCH-002
        try_dispatch_p1_domains(
            &conn,
            "search_session.upsert",
            &json!({ "sessionId": "bubble_a", "query": "ptilopsis", "results": [1, 2] }),
            1200,
        )
        .unwrap();
        try_dispatch_p1_domains(
            &conn,
            "search_session.upsert",
            &json!({ "sessionId": "bubble_b", "query": "landscape", "results": [3, 4] }),
            1201,
        )
        .unwrap();
        try_dispatch_p1_domains(
            &conn,
            "search_session.hibernate",
            &json!({ "sessionId": "bubble_a" }),
            1202,
        )
        .unwrap();
        let sa = try_dispatch_p1_domains(
            &conn,
            "search_session.get",
            &json!({ "sessionId": "bubble_a" }),
            1203,
        )
        .unwrap()
        .unwrap();
        let sb = try_dispatch_p1_domains(
            &conn,
            "search_session.get",
            &json!({ "sessionId": "bubble_b" }),
            1204,
        )
        .unwrap()
        .unwrap();
        assert_eq!(sa["data"]["hibernated"], json!(true));
        assert_eq!(sa["data"]["results"].as_array().unwrap().len(), 0);
        assert_eq!(sb["data"]["results"].as_array().unwrap().len(), 2);

        // GAP-SRCH-009
        let snap = try_dispatch_p1_domains(
            &conn,
            "preset_inspector.snapshot",
            &json!({ "presetId": "p1", "workIds": ["1", "2", "3"] }),
            1300,
        )
        .unwrap()
        .unwrap();
        assert_eq!(snap["data"]["unreadCount"], json!(3));
        let mr = try_dispatch_p1_domains(
            &conn,
            "preset_inspector.mark_read",
            &json!({ "presetId": "p1", "workIds": ["1"] }),
            1301,
        )
        .unwrap()
        .unwrap();
        assert_eq!(mr["data"]["unreadCount"], json!(2));

        // GAP-READ-003: account-isolated progress & bookmarks
        try_dispatch_p1_domains(
            &conn,
            "reader_progress.save",
            &json!({ "accountId": 1, "workKey": "novel:55", "position": 1200, "total": 4000 }),
            1400,
        )
        .unwrap();
        let p_other = try_dispatch_p1_domains(
            &conn,
            "reader_progress.get",
            &json!({ "accountId": 2, "workKey": "novel:55" }),
            1401,
        )
        .unwrap()
        .unwrap();
        assert!(p_other["data"].is_null());

        // GAP-READ-009: novel rec batches do not silently replay on refreshFailed
        try_dispatch_p1_domains(
            &conn,
            "novel_rec_batches.save",
            &json!({ "accountId": 1, "recType": "recommended", "batchId": "b1", "items": [{"id": 10}] }),
            1500,
        )
        .unwrap();
        let failed_load = try_dispatch_p1_domains(
            &conn,
            "novel_rec_batches.load",
            &json!({ "accountId": 1, "recType": "recommended", "refreshFailed": true }),
            1501,
        )
        .unwrap()
        .unwrap();
        assert_eq!(failed_load["data"]["shouldShowRetry"], json!(true));
        assert_eq!(failed_load["data"]["batches"].as_array().unwrap().len(), 0);
    }
}
