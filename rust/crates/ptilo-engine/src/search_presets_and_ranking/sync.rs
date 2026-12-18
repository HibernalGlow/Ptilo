use super::*;

pub fn load_all_preset_collected_works_sync(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT presetId, workId, title, authorId, authorName, previewUrl, pageCount, width, height, \
                bookmarks, views, workType, isAi, isR18, tagsJson, publishedAt, observedAt \
         FROM ptilo_preset_collected_works ORDER BY observedAt DESC LIMIT 20000;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(Vec::new()),
    };
    let rows = stmt
        .query_map([], |r| {
            let tags_raw: String = r.get(14)?;
            let tags: Vec<String> = serde_json::from_str(&tags_raw).unwrap_or_default();
            Ok(json!({
                "presetId": r.get::<_, String>(0)?,
                "workId": r.get::<_, i64>(1)?,
                "title": r.get::<_, String>(2)?,
                "authorId": r.get::<_, i64>(3)?,
                "authorName": r.get::<_, String>(4)?,
                "previewUrl": r.get::<_, String>(5)?,
                "pageCount": r.get::<_, i64>(6)?,
                "width": r.get::<_, i64>(7)?,
                "height": r.get::<_, i64>(8)?,
                "bookmarks": r.get::<_, i64>(9)?,
                "views": r.get::<_, i64>(10)?,
                "workType": r.get::<_, String>(11)?,
                "isAi": r.get::<_, i64>(12)? != 0,
                "isR18": r.get::<_, i64>(13)? != 0,
                "tags": tags,
                "publishedAt": r.get::<_, String>(15)?,
                "observedAt": r.get::<_, i64>(16)?,
            }))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r.map_err(sql_err)?);
    }
    out.extend(external_works::export(conn)?);
    Ok(out)
}

/// Restores collected local-ranking works from EITHER Venire Rust's `presetWorks` array
/// OR Ptilo CMP's `PresetCollectionSyncArchive` (`versions` + `works`).
pub fn restore_preset_collected_works_sync(
    conn: &Connection,
    val: &Value,
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let mut count = 0usize;
    if let Some(arr) = val.as_array() {
        for item in arr {
            let pid = item
                .get("presetId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if pid.is_empty() {
                continue;
            }
            count +=
                upsert_collected_works_for_preset(conn, pid, std::slice::from_ref(item), now_ms)?;
        }
        return Ok(count);
    }
    if let Some(obj) = val.as_object() {
        if let Some(arr) = obj.get("presetWorks").and_then(Value::as_array) {
            for item in arr {
                let pid = item
                    .get("presetId")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                if pid.is_empty() {
                    continue;
                }
                count += upsert_collected_works_for_preset(
                    conn,
                    pid,
                    std::slice::from_ref(item),
                    now_ms,
                )?;
            }
        }
        // Ptilo CMP `PresetCollectionSyncArchive`: { v / versions: [...], w / works: [...] }
        let works_arr = obj
            .get("w")
            .or_else(|| obj.get("works"))
            .and_then(Value::as_array);
        let versions_arr = obj
            .get("v")
            .or_else(|| obj.get("versions"))
            .and_then(Value::as_array);
        if let (Some(works), Some(versions)) = (works_arr, versions_arr) {
            let mut by_id = std::collections::HashMap::<i64, &Value>::new();
            for w in works {
                if let Some(wid) = w
                    .get("id")
                    .or_else(|| w.get("w"))
                    .or_else(|| w.get("workId"))
                    .and_then(Value::as_i64)
                {
                    by_id.insert(wid, w);
                }
            }
            let mut by_preset = std::collections::BTreeMap::<String, Vec<&Value>>::new();
            for ver in versions {
                let pid = ver
                    .get("presetId")
                    .or_else(|| ver.get("p"))
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim();
                if !pid.is_empty() {
                    by_preset.entry(pid.to_string()).or_default().push(ver);
                }
            }
            for (pid, vers) in by_preset {
                let active: Vec<&Value> = vers
                    .iter()
                    .copied()
                    .filter(|ver| {
                        ver.get("archivedAt")
                            .or_else(|| ver.get("a"))
                            .is_none_or(Value::is_null)
                    })
                    .collect();
                let selected: Vec<&Value> = if !active.is_empty() {
                    active
                } else if let Some(latest) = vers.iter().copied().max_by_key(|ver| {
                    let arch = ver
                        .get("archivedAt")
                        .or_else(|| ver.get("a"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0);
                    let created = ver
                        .get("createdAt")
                        .or_else(|| ver.get("c"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0);
                    (arch, created)
                }) {
                    vec![latest]
                } else {
                    Vec::new()
                };
                let mut batch = Vec::new();
                for ver in selected {
                    let links = ver
                        .get("links")
                        .or_else(|| ver.get("l"))
                        .and_then(Value::as_array);
                    if let Some(links) = links {
                        for link in links {
                            let wid = link
                                .get("workId")
                                .or_else(|| link.get("w"))
                                .or_else(|| link.get("id"))
                                .and_then(Value::as_i64);
                            if let Some(wid) = wid
                                && let Some(w) = by_id.get(&wid)
                            {
                                let mut merged_work = (*w).clone();
                                if let Some(wobj) = merged_work.as_object_mut() {
                                    let has_bm = wobj
                                        .get("totalBookmarks")
                                        .or_else(|| wobj.get("bookmarks"))
                                        .or_else(|| wobj.get("b"))
                                        .and_then(Value::as_i64)
                                        .is_some();
                                    if !has_bm
                                        && let Some(fb) = link
                                            .get("frozenBookmarks")
                                            .or_else(|| link.get("fb"))
                                            .and_then(Value::as_i64)
                                    {
                                        wobj.insert("bookmarks".into(), json!(fb));
                                    }
                                    let has_views = wobj
                                        .get("totalViews")
                                        .or_else(|| wobj.get("views"))
                                        .or_else(|| wobj.get("v"))
                                        .and_then(Value::as_i64)
                                        .is_some();
                                    if !has_views
                                        && let Some(fv) = link
                                            .get("frozenViews")
                                            .or_else(|| link.get("fv"))
                                            .and_then(Value::as_i64)
                                    {
                                        wobj.insert("views".into(), json!(fv));
                                    }
                                    let has_obs = wobj
                                        .get("observedAt")
                                        .or_else(|| wobj.get("o"))
                                        .and_then(Value::as_i64)
                                        .is_some();
                                    if !has_obs
                                        && let Some(obs) = link
                                            .get("frozenObservedAt")
                                            .or_else(|| link.get("fo"))
                                            .or_else(|| link.get("linkedAt"))
                                            .or_else(|| link.get("la"))
                                            .and_then(Value::as_i64)
                                    {
                                        wobj.insert("observedAt".into(), json!(obs));
                                    }
                                }
                                batch.push(merged_work);
                            }
                        }
                    }
                }
                if !batch.is_empty() {
                    count += upsert_collected_works_for_preset(conn, &pid, &batch, now_ms)?;
                }
            }
        }
    }
    Ok(count)
}

pub(crate) fn prune_synced_search_presets(
    conn: &Connection,
    val: &Value,
) -> Result<(), PtiloError> {
    let Some(arr) = val.as_array() else {
        return Ok(());
    };
    let keep: std::collections::HashSet<String> = arr
        .iter()
        .filter_map(|item| item.get("id").and_then(Value::as_str).map(str::trim))
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
        .collect();
    let existing = crate::search_presets_and_ranking::load_search_presets_full(conn)?;
    for item in existing {
        let Some(id) = item.get("id").and_then(Value::as_str) else {
            continue;
        };
        if !keep.contains(id) {
            conn.execute(
                "DELETE FROM ptilo_search_presets WHERE id = ?1;",
                params![id],
            )
            .map_err(sql_err)?;
            conn.execute(
                "DELETE FROM ptilo_preset_site_works WHERE presetId = ?1;",
                params![id],
            )
            .map_err(sql_err)?;
            let _ = conn.execute(
                "DELETE FROM ptilo_preset_collected_works WHERE presetId = ?1;",
                params![id],
            );
        }
    }
    Ok(())
}
