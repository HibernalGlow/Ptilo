//! 同步/备份域：工作区、进度、保留、订阅、阅读存档、气泡、发现、可见性、布局与预设检查器。

#![allow(unused_imports)]
use super::*;

pub fn load_workspaces_value(conn: &Connection) -> Result<Value, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__workspaces__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let Some(s) = raw else {
        return Ok(Value::Null);
    };
    match serde_json::from_str::<Value>(&s) {
        Ok(v) if v.is_object() => Ok(v),
        _ => Ok(Value::Null),
    }
}

pub fn restore_workspaces(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    if obj
        .get("workspaces")
        .and_then(Value::as_array)
        .is_none_or(Vec::is_empty)
    {
        return Ok(0);
    }
    let encoded = serde_json::to_string(val).map_err(serde_err)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__workspaces__', ?1, ?2);",
        params![encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(1)
}

pub fn load_feed_progress_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut checkpoints = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, streamKey, payloadJson, updatedAt FROM ptilo_feed_progress \
         WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT 200;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "streamKey": r.get::<_, String>(1)?,
                    "payloadJson": r.get::<_, String>(2)?,
                    "updatedAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            checkpoints.push(r.map_err(sql_err)?);
        }
    }
    let mut tombstones = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, streamKey, deletedAt FROM ptilo_feed_progress \
         WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC LIMIT 200;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "streamKey": r.get::<_, String>(1)?,
                    "deletedAt": r.get::<_, i64>(2)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            tombstones.push(r.map_err(sql_err)?);
        }
    }
    Ok(json!({ "checkpoints": checkpoints, "tombstones": tombstones }))
}

pub fn restore_feed_progress(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    let mut tombstone_map: std::collections::HashMap<(i64, String), i64> =
        std::collections::HashMap::new();
    if let Some(tbs) = obj.get("tombstones").and_then(Value::as_array) {
        for tb in tbs {
            let aid = tb.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let key = tb
                .get("streamKey")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let del_at = tb
                .get("deletedAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            if key.is_empty() {
                continue;
            }
            tombstone_map.insert((aid, key.to_string()), del_at);
            let _ = conn.execute(
                "INSERT INTO ptilo_feed_progress (accountId, streamKey, payloadJson, deletedAt, updatedAt) \
                 VALUES (?1, ?2, '', ?3, ?3) \
                 ON CONFLICT(accountId, streamKey) DO UPDATE SET \
                   payloadJson = CASE WHEN excluded.deletedAt >= ptilo_feed_progress.updatedAt THEN '' ELSE ptilo_feed_progress.payloadJson END, \
                   deletedAt = CASE WHEN excluded.deletedAt >= ptilo_feed_progress.updatedAt THEN excluded.deletedAt ELSE ptilo_feed_progress.deletedAt END, \
                   updatedAt = MAX(ptilo_feed_progress.updatedAt, excluded.deletedAt);",
                params![aid, key, del_at],
            );
        }
    }
    if let Some(cps) = obj.get("checkpoints").and_then(Value::as_array) {
        for cp in cps {
            let aid = cp.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let key = cp
                .get("streamKey")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let payload = cp.get("payloadJson").and_then(Value::as_str).unwrap_or("");
            let updated = cp
                .get("updatedAt")
                .and_then(Value::as_i64)
                .unwrap_or(now_ms);
            if key.is_empty() || payload.is_empty() {
                continue;
            }
            if let Some(&del_at) = tombstone_map.get(&(aid, key.to_string()))
                && del_at >= updated
            {
                continue;
            }
            let _ = conn.execute(
                "INSERT OR REPLACE INTO ptilo_feed_progress (accountId, streamKey, payloadJson, deletedAt, updatedAt) \
                 VALUES (?1, ?2, ?3, NULL, ?4);",
                params![aid, key, payload, updated],
            );
            count += 1;
        }
    }
    Ok(count)
}

pub(crate) fn prune_synced_feed_progress(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let mut keep = std::collections::HashSet::new();
    for cp in obj
        .get("checkpoints")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let aid = cp.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        if let Some(k) = cp
            .get("streamKey")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            keep.insert((aid, k.to_string()));
        }
    }
    for tb in obj
        .get("tombstones")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let aid = tb.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        if let Some(k) = tb
            .get("streamKey")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            keep.insert((aid, k.to_string()));
        }
    }
    let existing = load_feed_progress_value(conn)?;
    for item in existing
        .get("checkpoints")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        if let Some(k) = item.get("streamKey").and_then(Value::as_str)
            && !keep.contains(&(aid, k.to_string()))
        {
            let _ = conn.execute(
                "DELETE FROM ptilo_feed_progress WHERE accountId = ?1 AND streamKey = ?2;",
                params![aid, k],
            );
        }
    }
    Ok(())
}

pub fn load_keeps_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut account_keeps = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, sourceId, nativeId, createdAt FROM ptilo_account_keeps ORDER BY createdAt DESC LIMIT 1000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "sourceId": r.get::<_, String>(1)?,
                    "nativeId": r.get::<_, String>(2)?,
                    "createdAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            account_keeps.push(r.map_err(sql_err)?);
        }
    }
    let mut multi_source_keeps = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT canonicalKey, sourceId, nativeId, createdAt FROM ptilo_multi_source_keeps ORDER BY createdAt DESC LIMIT 1000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "canonicalKey": r.get::<_, String>(0)?,
                    "sourceId": r.get::<_, String>(1)?,
                    "nativeId": r.get::<_, String>(2)?,
                    "createdAt": r.get::<_, i64>(3)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            multi_source_keeps.push(r.map_err(sql_err)?);
        }
    }
    Ok(json!({ "accountKeeps": account_keeps, "multiSourceKeeps": multi_source_keeps }))
}

pub fn restore_keeps(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in obj
        .get("accountKeeps")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let sid = item
            .get("sourceId")
            .and_then(Value::as_str)
            .unwrap_or("pixiv");
        let nid = item
            .get("nativeId")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let ts = item
            .get("createdAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        if nid.is_empty() {
            continue;
        }
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_account_keeps (accountId, sourceId, nativeId, createdAt) VALUES (?1, ?2, ?3, ?4);",
            params![aid, sid, nid, ts],
        );
        count += 1;
    }
    for item in obj
        .get("multiSourceKeeps")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let key = item
            .get("canonicalKey")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let sid = item
            .get("sourceId")
            .and_then(Value::as_str)
            .unwrap_or("pixiv");
        let nid = item.get("nativeId").and_then(Value::as_str).unwrap_or(key);
        let ts = item
            .get("createdAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        if key.is_empty() {
            continue;
        }
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_multi_source_keeps (canonicalKey, sourceId, nativeId, createdAt) VALUES (?1, ?2, ?3, ?4);",
            params![key, sid, nid, ts],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_keeps(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let existing = load_keeps_value(conn)?;
    if let Some(arr) = obj.get("accountKeeps").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String, String)> = arr
            .iter()
            .filter_map(|x| {
                let aid = x.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = x.get("sourceId").and_then(Value::as_str)?.to_string();
                let nid = x.get("nativeId").and_then(Value::as_str)?.to_string();
                Some((aid, sid, nid))
            })
            .collect();
        for item in existing
            .get("accountKeeps")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let sid = item.get("sourceId").and_then(Value::as_str).unwrap_or("");
            let nid = item.get("nativeId").and_then(Value::as_str).unwrap_or("");
            if !keep.contains(&(aid, sid.to_string(), nid.to_string())) {
                let _ = conn.execute(
                    "DELETE FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                    params![aid, sid, nid],
                );
            }
        }
    }
    if let Some(arr) = obj.get("multiSourceKeeps").and_then(Value::as_array) {
        let keep: std::collections::HashSet<String> = arr
            .iter()
            .filter_map(|x| {
                x.get("canonicalKey")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
            })
            .collect();
        for item in existing
            .get("multiSourceKeeps")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            if let Some(k) = item.get("canonicalKey").and_then(Value::as_str)
                && !keep.contains(k)
            {
                let _ = conn.execute(
                    "DELETE FROM ptilo_multi_source_keeps WHERE canonicalKey = ?1;",
                    params![k],
                );
            }
        }
    }
    Ok(())
}

pub fn load_subscriptions_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT id, name, kind, query, sourceIdsJson, cadenceMode, effectiveIntervalMinutes, \
         paused, lastCheckedAt, lastNewCount, unreadNewCount, totalDiscoveredCount, totalKeptCount, \
         seenKeysJson, consecutiveFailures, lastError, createdAt FROM ptilo_subscriptions ORDER BY createdAt DESC LIMIT 200;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "id": r.get::<_, String>(0)?,
                "name": r.get::<_, String>(1)?,
                "kind": r.get::<_, String>(2)?,
                "query": r.get::<_, String>(3)?,
                "sourceIdsJson": r.get::<_, String>(4)?,
                "cadenceMode": r.get::<_, String>(5)?,
                "effectiveIntervalMinutes": r.get::<_, i64>(6)?,
                "paused": r.get::<_, i64>(7)? != 0,
                "lastCheckedAt": r.get::<_, i64>(8)?,
                "lastNewCount": r.get::<_, i64>(9)?,
                "unreadNewCount": r.get::<_, i64>(10)?,
                "totalDiscoveredCount": r.get::<_, i64>(11)?,
                "totalKeptCount": r.get::<_, i64>(12)?,
                "seenKeysJson": r.get::<_, String>(13)?,
                "consecutiveFailures": r.get::<_, i64>(14)?,
                "lastError": r.get::<_, Option<String>>(15)?,
                "createdAt": r.get::<_, i64>(16)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn restore_subscriptions(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let Some(id) = item
            .get("id")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        else {
            continue;
        };
        let name = item.get("name").and_then(Value::as_str).unwrap_or("");
        let kind = item
            .get("kind")
            .and_then(Value::as_str)
            .unwrap_or("TAG_QUERY");
        let query = item.get("query").and_then(Value::as_str).unwrap_or("");
        let source_ids_json = item
            .get("sourceIdsJson")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| {
                item.get("sourceIds")
                    .map(Value::to_string)
                    .unwrap_or_else(|| "[]".into())
            });
        let cadence = item
            .get("cadenceMode")
            .and_then(Value::as_str)
            .unwrap_or("ADAPTIVE");
        let interval = item
            .get("effectiveIntervalMinutes")
            .and_then(Value::as_i64)
            .unwrap_or(360);
        let paused = i64::from(item.get("paused").and_then(Value::as_bool).unwrap_or(false));
        let last_checked = item
            .get("lastCheckedAt")
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let last_new = item
            .get("lastNewCount")
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let unread = item
            .get("unreadNewCount")
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let total_disc = item
            .get("totalDiscoveredCount")
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let total_kept = item
            .get("totalKeptCount")
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let seen_keys = item
            .get("seenKeysJson")
            .and_then(Value::as_str)
            .unwrap_or("[]");
        let failures = item
            .get("consecutiveFailures")
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let last_err = item.get("lastError").and_then(Value::as_str);
        let created = item
            .get("createdAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_subscriptions \
             (id, name, kind, query, sourceIdsJson, cadenceMode, effectiveIntervalMinutes, paused, \
              lastCheckedAt, lastNewCount, unreadNewCount, totalDiscoveredCount, totalKeptCount, \
              seenKeysJson, consecutiveFailures, lastError, createdAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17);",
            params![
                id,
                name,
                kind,
                query,
                source_ids_json,
                cadence,
                interval,
                paused,
                last_checked,
                last_new,
                unread,
                total_disc,
                total_kept,
                seen_keys,
                failures,
                last_err,
                created
            ],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_subscriptions(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter_map(|x| {
            x.get("id")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
        })
        .map(ToOwned::to_owned)
        .collect();
    let existing = load_subscriptions_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        if let Some(id) = item.get("id").and_then(Value::as_str)
            && !keep.contains(id)
        {
            let _ = conn.execute(
                "DELETE FROM ptilo_subscriptions WHERE id = ?1;",
                params![id],
            );
        }
    }
    Ok(())
}

pub fn load_reader_archive_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut progress = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, workKey, workType, position, total, chapterIndex, scrollRatio, updatedAt \
         FROM ptilo_reader_progress ORDER BY updatedAt DESC LIMIT 1000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "workKey": r.get::<_, String>(1)?,
                    "workType": r.get::<_, String>(2)?,
                    "position": r.get::<_, i64>(3)?,
                    "total": r.get::<_, i64>(4)?,
                    "chapterIndex": r.get::<_, i64>(5)?,
                    "scrollRatio": r.get::<_, f64>(6)?,
                    "updatedAt": r.get::<_, i64>(7)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            progress.push(r.map_err(sql_err)?);
        }
    }
    let mut bookmarks = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, workKey, bookmarkId, label, position, excerpt, createdAt \
         FROM ptilo_reader_bookmarks ORDER BY createdAt DESC LIMIT 2000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "workKey": r.get::<_, String>(1)?,
                    "bookmarkId": r.get::<_, String>(2)?,
                    "label": r.get::<_, String>(3)?,
                    "position": r.get::<_, i64>(4)?,
                    "excerpt": r.get::<_, String>(5)?,
                    "createdAt": r.get::<_, i64>(6)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            bookmarks.push(r.map_err(sql_err)?);
        }
    }
    let mut highlights = Vec::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT accountId, workKey, highlightId, chapterIndex, charOffset, anchor, quote, color, style, note, createdAt, updatedAt \
         FROM ptilo_reader_highlights ORDER BY updatedAt DESC LIMIT 5000;",
    ) {
        let rows = stmt
            .query_map([], |r| {
                Ok(json!({
                    "accountId": r.get::<_, i64>(0)?,
                    "workKey": r.get::<_, String>(1)?,
                    "highlightId": r.get::<_, String>(2)?,
                    "chapterIndex": r.get::<_, i64>(3)?,
                    "charOffset": r.get::<_, i64>(4)?,
                    "anchor": r.get::<_, String>(5)?,
                    "quote": r.get::<_, String>(6)?,
                    "color": r.get::<_, String>(7)?,
                    "style": r.get::<_, String>(8)?,
                    "note": r.get::<_, String>(9)?,
                    "createdAt": r.get::<_, i64>(10)?,
                    "updatedAt": r.get::<_, i64>(11)?,
                }))
            })
            .map_err(sql_err)?;
        for r in rows {
            highlights.push(r.map_err(sql_err)?);
        }
    }
    Ok(json!({ "progress": progress, "bookmarks": bookmarks, "highlights": highlights }))
}

pub fn restore_reader_archive(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in obj
        .get("progress")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let wk = item
            .get("workKey")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        if wk.is_empty() {
            continue;
        }
        let wt = item
            .get("workType")
            .and_then(Value::as_str)
            .unwrap_or("novel");
        let pos = item
            .get("position")
            .and_then(Value::as_i64)
            .unwrap_or(0)
            .max(0);
        let tot = item
            .get("total")
            .and_then(Value::as_i64)
            .unwrap_or(0)
            .max(0);
        let ch = item
            .get("chapterIndex")
            .and_then(Value::as_i64)
            .unwrap_or(0)
            .max(0);
        let ratio = item
            .get("scrollRatio")
            .and_then(Value::as_f64)
            .unwrap_or(0.0)
            .clamp(0.0, 1.0);
        let updated = item
            .get("updatedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_reader_progress \
             (accountId, workKey, workType, position, total, chapterIndex, scrollRatio, updatedAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8);",
            params![aid, wk, wt, pos, tot, ch, ratio, updated],
        );
        count += 1;
    }
    for item in obj
        .get("bookmarks")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let wk = item
            .get("workKey")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let bid = item
            .get("bookmarkId")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        if wk.is_empty() || bid.is_empty() {
            continue;
        }
        let label = item.get("label").and_then(Value::as_str).unwrap_or("");
        let pos = item
            .get("position")
            .and_then(Value::as_i64)
            .unwrap_or(0)
            .max(0);
        let excerpt = item.get("excerpt").and_then(Value::as_str).unwrap_or("");
        let created = item
            .get("createdAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_reader_bookmarks \
             (accountId, workKey, bookmarkId, label, position, excerpt, createdAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7);",
            params![aid, wk, bid, label, pos, excerpt, created],
        );
        count += 1;
    }
    for item in obj
        .get("highlights")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let wk = item
            .get("workKey")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let hid = item
            .get("highlightId")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        if wk.is_empty() || hid.is_empty() {
            continue;
        }
        let st =
            |k: &str, d: &'static str| item.get(k).and_then(Value::as_str).unwrap_or(d).to_owned();
        let ch = item
            .get("chapterIndex")
            .and_then(Value::as_i64)
            .unwrap_or(0)
            .max(0);
        let off = item
            .get("charOffset")
            .and_then(Value::as_i64)
            .unwrap_or(0)
            .max(0);
        let created = item
            .get("createdAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let updated = item
            .get("updatedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_reader_highlights \
             (accountId, workKey, highlightId, chapterIndex, charOffset, anchor, quote, color, style, note, createdAt, updatedAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12);",
            params![aid, wk, hid, ch, off, st("anchor", ""), st("quote", ""), st("color", "amber"), st("style", "fill"), st("note", ""), created, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_reader_archive(
    conn: &Connection,
    val: &Value,
) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let existing = load_reader_archive_value(conn)?;
    if let Some(arr) = obj.get("progress").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String)> = arr
            .iter()
            .filter_map(|x| {
                let aid = x.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let wk = x.get("workKey").and_then(Value::as_str)?.to_string();
                Some((aid, wk))
            })
            .collect();
        for item in existing
            .get("progress")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("");
            if !keep.contains(&(aid, wk.to_string())) {
                let _ = conn.execute(
                    "DELETE FROM ptilo_reader_progress WHERE accountId = ?1 AND workKey = ?2;",
                    params![aid, wk],
                );
            }
        }
    }
    if let Some(arr) = obj.get("bookmarks").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String, String)> = arr
            .iter()
            .filter_map(|x| {
                let aid = x.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let wk = x.get("workKey").and_then(Value::as_str)?.to_string();
                let bid = x.get("bookmarkId").and_then(Value::as_str)?.to_string();
                Some((aid, wk, bid))
            })
            .collect();
        for item in existing
            .get("bookmarks")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("");
            let bid = item.get("bookmarkId").and_then(Value::as_str).unwrap_or("");
            if !keep.contains(&(aid, wk.to_string(), bid.to_string())) {
                let _ = conn.execute(
                    "DELETE FROM ptilo_reader_bookmarks WHERE accountId = ?1 AND workKey = ?2 AND bookmarkId = ?3;",
                    params![aid, wk, bid],
                );
            }
        }
    }
    if let Some(arr) = obj.get("highlights").and_then(Value::as_array) {
        let keep: std::collections::HashSet<(i64, String, String)> = arr
            .iter()
            .filter_map(|x| {
                let aid = x.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let wk = x.get("workKey").and_then(Value::as_str)?.to_string();
                let hid = x.get("highlightId").and_then(Value::as_str)?.to_string();
                Some((aid, wk, hid))
            })
            .collect();
        for item in existing
            .get("highlights")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            let aid = item.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wk = item.get("workKey").and_then(Value::as_str).unwrap_or("");
            let hid = item
                .get("highlightId")
                .and_then(Value::as_str)
                .unwrap_or("");
            if !keep.contains(&(aid, wk.to_string(), hid.to_string())) {
                let _ = conn.execute(
                    "DELETE FROM ptilo_reader_highlights WHERE accountId = ?1 AND workKey = ?2 AND highlightId = ?3;",
                    params![aid, wk, hid],
                );
            }
        }
    }
    Ok(())
}

pub fn load_workspace_bubbles_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT key, value, updatedAt FROM ptilo_kv_blob WHERE namespace = 'workspace_bubbles_state' ORDER BY key ASC;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!({})),
    };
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
        let (key, raw, updated_at) = row.map_err(sql_err)?;
        let Ok(parsed) = serde_json::from_str::<Value>(&raw) else {
            continue;
        };
        if !parsed.is_object() {
            continue;
        }
        let mut clean = crate::workspace_bubbles_state::sanitize(&parsed);
        if let Some(m) = clean.as_object_mut()
            && m.get("updatedAt").and_then(Value::as_i64).unwrap_or(0) <= 0
            && updated_at > 0
        {
            m.insert("updatedAt".into(), json!(updated_at));
        }
        out.insert(key, clean);
    }
    Ok(Value::Object(out))
}

pub fn restore_workspace_bubbles(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(map) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for (key, state) in map {
        if !state.is_object() {
            continue;
        }
        let clean = crate::workspace_bubbles_state::sanitize(state);
        let updated = clean
            .get("updatedAt")
            .and_then(Value::as_i64)
            .filter(|ts| *ts > 0)
            .unwrap_or(now_ms);
        let encoded = serde_json::to_string(&clean).map_err(serde_err)?;
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES ('workspace_bubbles_state', ?1, ?2, ?3);",
            params![key, encoded, updated],
        )
        .map_err(sql_err)?;
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_workspace_bubbles(
    conn: &Connection,
    val: &Value,
) -> Result<(), PtiloError> {
    let Some(map) = val.as_object() else {
        return Ok(());
    };
    let existing = load_workspace_bubbles_value(conn)?;
    for key in existing.as_object().into_iter().flat_map(|m| m.keys()) {
        if !map.contains_key(key) {
            let _ = conn.execute(
                "DELETE FROM ptilo_kv_blob WHERE namespace = 'workspace_bubbles_state' AND key = ?1;",
                params![key],
            );
        }
    }
    Ok(())
}

pub fn load_discovery_profile_value(conn: &Connection) -> Result<Value, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__discovery_profile__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let Some(s) = raw else {
        return Ok(Value::Null);
    };
    match serde_json::from_str::<Value>(&s) {
        Ok(v) if v.is_object() => Ok(v),
        _ => Ok(Value::Null),
    }
}

pub fn restore_discovery_profile(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    if !val.is_object() {
        return Ok(0);
    }
    let updated = val
        .get("updatedAt")
        .and_then(Value::as_i64)
        .filter(|ts| *ts > 0)
        .unwrap_or(now_ms);
    let encoded = serde_json::to_string(val).map_err(serde_err)?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__discovery_profile__', ?1, ?2);",
        params![encoded, updated],
    )
    .map_err(sql_err)?;
    Ok(1)
}

pub fn load_provider_visibility_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT providerId, entryMode, historyMode, updatedAt FROM ptilo_provider_visibility ORDER BY providerId ASC;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            Ok(json!({
                "providerId": r.get::<_, String>(0)?,
                "entryMode": r.get::<_, String>(1)?,
                "historyMode": r.get::<_, String>(2)?,
                "updatedAt": r.get::<_, i64>(3)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn restore_provider_visibility(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let Some(pid) = item
            .get("providerId")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        else {
            continue;
        };
        let em = item
            .get("entryMode")
            .and_then(Value::as_str)
            .unwrap_or("follow_workspace");
        let hm = item
            .get("historyMode")
            .and_then(Value::as_str)
            .unwrap_or("follow_workspace");
        let updated = item
            .get("updatedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_provider_visibility (providerId, entryMode, historyMode, updatedAt) VALUES (?1, ?2, ?3, ?4);",
            params![pid, em, hm, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_provider_visibility(
    conn: &Connection,
    val: &Value,
) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter_map(|x| {
            x.get("providerId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
        })
        .map(ToOwned::to_owned)
        .collect();
    let existing = load_provider_visibility_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        if let Some(pid) = item.get("providerId").and_then(Value::as_str)
            && !keep.contains(pid)
        {
            let _ = conn.execute(
                "DELETE FROM ptilo_provider_visibility WHERE providerId = ?1;",
                params![pid],
            );
        }
    }
    Ok(())
}

pub fn load_feed_layouts_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut layouts = Map::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT key, value, updatedAt FROM ptilo_kv_blob WHERE namespace = 'feed_layout' ORDER BY key ASC;",
    ) {
        let rows = stmt
            .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?)))
            .map_err(sql_err)?;
        for r in rows {
            let (k, v, ts) = r.map_err(sql_err)?;
            layouts.insert(k, json!({ "value": v, "updatedAt": ts }));
        }
    }
    let mut media_filters = Map::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT key, value, updatedAt FROM ptilo_kv_blob WHERE namespace = 'feed_media_filter' ORDER BY key ASC;",
    ) {
        let rows = stmt
            .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?)))
            .map_err(sql_err)?;
        for r in rows {
            let (k, v, ts) = r.map_err(sql_err)?;
            media_filters.insert(k, json!({ "value": v, "updatedAt": ts }));
        }
    }
    Ok(json!({ "layouts": layouts, "mediaFilters": media_filters }))
}

pub fn restore_feed_layouts(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for (ns, field) in [
        ("feed_layout", "layouts"),
        ("feed_media_filter", "mediaFilters"),
    ] {
        if let Some(map) = obj.get(field).and_then(Value::as_object) {
            for (key, item) in map {
                let (val_str, ts) = if let Some(s) = item.as_str() {
                    (s.to_string(), now_ms)
                } else {
                    let s = item
                        .get("value")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .to_string();
                    let t = item
                        .get("updatedAt")
                        .and_then(Value::as_i64)
                        .unwrap_or(now_ms);
                    (s, t)
                };
                if key.trim().is_empty() || val_str.is_empty() {
                    continue;
                }
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_kv_blob (namespace, key, value, updatedAt) VALUES (?1, ?2, ?3, ?4);",
                    params![ns, key, val_str, ts],
                )
                .map_err(sql_err)?;
                count += 1;
            }
        }
    }
    Ok(count)
}

pub(crate) fn prune_synced_feed_layouts(conn: &Connection, val: &Value) -> Result<(), PtiloError> {
    let Some(obj) = val.as_object() else {
        return Ok(());
    };
    let existing = load_feed_layouts_value(conn)?;
    for (ns, field) in [
        ("feed_layout", "layouts"),
        ("feed_media_filter", "mediaFilters"),
    ] {
        if let Some(keep_map) = obj.get(field).and_then(Value::as_object) {
            for key in existing
                .get(field)
                .and_then(Value::as_object)
                .into_iter()
                .flat_map(|m| m.keys())
            {
                if !keep_map.contains_key(key) {
                    let _ = conn.execute(
                        "DELETE FROM ptilo_kv_blob WHERE namespace = ?1 AND key = ?2;",
                        params![ns, key],
                    );
                }
            }
        }
    }
    Ok(())
}

pub fn load_preset_inspector_value(conn: &Connection) -> Result<Value, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT presetId, snapshotIdsJson, readIdsJson, resetWatermarkMs, updatedAt FROM ptilo_preset_inspector ORDER BY updatedAt DESC LIMIT 200;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(json!([])),
    };
    let rows = stmt
        .query_map([], |r| {
            let snap: Value =
                serde_json::from_str(&r.get::<_, String>(1)?).unwrap_or_else(|_| json!([]));
            let read: Value =
                serde_json::from_str(&r.get::<_, String>(2)?).unwrap_or_else(|_| json!([]));
            Ok(json!({
                "presetId": r.get::<_, String>(0)?,
                "snapshotIds": snap,
                "readIds": read,
                "resetWatermarkMs": r.get::<_, i64>(3)?,
                "updatedAt": r.get::<_, i64>(4)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok(Value::Array(items))
}

pub fn restore_preset_inspector(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let Some(pid) = item
            .get("presetId")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
        else {
            continue;
        };
        let snap = item
            .get("snapshotIds")
            .map(Value::to_string)
            .unwrap_or_else(|| "[]".into());
        let read = item
            .get("readIds")
            .map(Value::to_string)
            .unwrap_or_else(|| "[]".into());
        let wm = item
            .get("resetWatermarkMs")
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let updated = item
            .get("updatedAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_preset_inspector (presetId, snapshotIdsJson, readIdsJson, resetWatermarkMs, updatedAt) VALUES (?1,?2,?3,?4,?5);",
            params![pid, snap, read, wm, updated],
        );
        count += 1;
    }
    Ok(count)
}

pub(crate) fn prune_synced_preset_inspector(
    conn: &Connection,
    val: &Value,
) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter_map(|x| {
            x.get("presetId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
        })
        .map(ToOwned::to_owned)
        .collect();
    let existing = load_preset_inspector_value(conn)?;
    for item in existing.as_array().into_iter().flatten() {
        if let Some(pid) = item.get("presetId").and_then(Value::as_str)
            && !keep.contains(pid)
        {
            let _ = conn.execute(
                "DELETE FROM ptilo_preset_inspector WHERE presetId = ?1;",
                params![pid],
            );
        }
    }
    Ok(())
}
