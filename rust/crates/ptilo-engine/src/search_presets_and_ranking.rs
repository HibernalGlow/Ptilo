use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

pub const SEARCH_PRESETS_AND_RANKING_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_search_presets (
    id TEXT NOT NULL PRIMARY KEY,
    name TEXT NOT NULL,
    query TEXT NOT NULL,
    sort TEXT NOT NULL DEFAULT 'popular_desc',
    searchTarget TEXT NOT NULL DEFAULT 'partial_match_for_tags',
    aiFilter TEXT NOT NULL DEFAULT 'DO_NOT_FILTER',
    r18Filter TEXT NOT NULL DEFAULT 'ALL',
    sizeFilter TEXT NOT NULL DEFAULT 'ALL',
    minBookmarks INTEGER NOT NULL DEFAULT 0,
    autoCheckEnabled INTEGER NOT NULL DEFAULT 1,
    unreadNewCount INTEGER NOT NULL DEFAULT 0,
    lastKnownCount INTEGER NOT NULL DEFAULT 0,
    collectedCount INTEGER NOT NULL DEFAULT 0,
    sortOrder INTEGER NOT NULL DEFAULT 0,
    rawJson TEXT NOT NULL DEFAULT '{}',
    updatedAt INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ptilo_search_presets_order
    ON ptilo_search_presets(sortOrder ASC, updatedAt DESC);

CREATE TABLE IF NOT EXISTS ptilo_favorite_tags (
    tag TEXT NOT NULL PRIMARY KEY,
    createdAt INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS ptilo_preset_collected_works (
    presetId TEXT NOT NULL,
    workId INTEGER NOT NULL,
    title TEXT NOT NULL DEFAULT '',
    authorId INTEGER NOT NULL DEFAULT 0,
    authorName TEXT NOT NULL DEFAULT '',
    previewUrl TEXT NOT NULL DEFAULT '',
    pageCount INTEGER NOT NULL DEFAULT 1,
    width INTEGER NOT NULL DEFAULT 900,
    height INTEGER NOT NULL DEFAULT 1200,
    bookmarks INTEGER NOT NULL DEFAULT 0,
    views INTEGER NOT NULL DEFAULT 0,
    workType TEXT NOT NULL DEFAULT 'illust',
    isAi INTEGER NOT NULL DEFAULT 0,
    isR18 INTEGER NOT NULL DEFAULT 0,
    tagsJson TEXT NOT NULL DEFAULT '[]',
    publishedAt TEXT NOT NULL DEFAULT '',
    observedAt INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(presetId, workId)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_preset_works_rank
    ON ptilo_preset_collected_works(presetId, bookmarks DESC, views DESC);
"#;

pub fn try_dispatch_search_presets_and_ranking(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "search.presets.list" => {
            let presets = load_search_presets_full(conn)?;
            let last_id: Option<String> = conn
                .query_row(
                    "SELECT value FROM ptilo_settings_kv WHERE key = 'search.lastLocalRankingPresetId';",
                    [],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
            json!({
                "ok": true,
                "data": {
                    "items": presets,
                    "lastLocalRankingPresetId": last_id,
                }
            })
        }
        "search.presets.save" => {
            let preset = params.get("preset").unwrap_or(params);
            let saved = upsert_search_preset(conn, preset, now_ms)?;
            json!({ "ok": true, "data": saved })
        }
        "search.presets.delete" => {
            let id = params
                .get("id")
                .or_else(|| params.get("presetId"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if id.is_empty() {
                return Err(PtiloError::InvalidArgument {
                    message: "missing preset id".into(),
                });
            }
            let affected = conn
                .execute("DELETE FROM ptilo_search_presets WHERE id = ?1;", params![id])
                .map_err(sql_err)?;
            let _ = conn.execute(
                "DELETE FROM ptilo_preset_collected_works WHERE presetId = ?1;",
                params![id],
            );
            json!({ "ok": true, "data": { "id": id, "deleted": affected > 0 } })
        }
        "search.presets.reorder" => {
            let ids: Vec<String> = params
                .get("ids")
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(Value::as_str)
                        .map(ToOwned::to_owned)
                        .collect()
                })
                .unwrap_or_default();
            for (idx, id) in ids.iter().enumerate() {
                let _ = conn.execute(
                    "UPDATE ptilo_search_presets SET sortOrder = ?1, updatedAt = ?2 WHERE id = ?3;",
                    params![idx as i64, now_ms, id],
                );
            }
            json!({ "ok": true, "data": { "reordered": ids.len() } })
        }
        "search.presets.mark_read" => {
            let id = params
                .get("id")
                .or_else(|| params.get("presetId"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if !id.is_empty() {
                let _ = conn.execute(
                    "UPDATE ptilo_search_presets SET unreadNewCount = 0, updatedAt = ?2 WHERE id = ?1;",
                    params![id, now_ms],
                );
                let _ = conn.execute(
                    "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) \
                     VALUES ('search.lastLocalRankingPresetId', ?1, ?2);",
                    params![id, now_ms],
                );
            }
            json!({ "ok": true, "data": { "id": id, "markedRead": true } })
        }
        "tags.favorites.list" => {
            let tags = load_favorite_tags(conn)?;
            json!({ "ok": true, "data": { "tags": tags } })
        }
        "tags.favorites.toggle" => {
            let tag = params
                .get("tag")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if tag.is_empty() {
                return Err(PtiloError::InvalidArgument {
                    message: "missing tag".into(),
                });
            }
            let exists: i64 = conn
                .query_row(
                    "SELECT COUNT(*) FROM ptilo_favorite_tags WHERE tag = ?1;",
                    params![tag],
                    |r| r.get(0),
                )
                .map_err(sql_err)?;
            let favorited = if exists > 0 {
                conn.execute("DELETE FROM ptilo_favorite_tags WHERE tag = ?1;", params![tag])
                    .map_err(sql_err)?;
                false
            } else {
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_favorite_tags (tag, createdAt) VALUES (?1, ?2);",
                    params![tag, now_ms],
                )
                .map_err(sql_err)?;
                true
            };
            let tags = load_favorite_tags(conn)?;
            json!({
                "ok": true,
                "data": { "tag": tag, "favorited": favorited, "tags": tags }
            })
        }
        "local_ranking.list" => {
            let preset_id = params
                .get("presetId")
                .or_else(|| params.get("id"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let sort = params
                .get("sort")
                .and_then(Value::as_str)
                .unwrap_or("bookmarks");
            let keyword = params
                .get("keyword")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim()
                .to_lowercase();
            let hide_ai = params.get("hideAi").and_then(Value::as_bool).unwrap_or(false);
            let hide_r18 = params.get("hideR18").and_then(Value::as_bool).unwrap_or(false);
            let min_bookmarks = params.get("minBookmarks").and_then(Value::as_i64).unwrap_or(0);
            let media_type = params
                .get("mediaType")
                .and_then(Value::as_str)
                .unwrap_or("all")
                .to_lowercase();
            let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(60).clamp(1, 500) as usize;
            let offset = params.get("offset").and_then(Value::as_u64).unwrap_or(0) as usize;

            let all = load_collected_works_for_preset(conn, preset_id)?;
            let mut filtered: Vec<Value> = all
                .into_iter()
                .filter(|item| {
                    if hide_ai && item.get("isAi").and_then(Value::as_bool).unwrap_or(false) {
                        return false;
                    }
                    if hide_r18 && item.get("isR18").and_then(Value::as_bool).unwrap_or(false) {
                        return false;
                    }
                    if min_bookmarks > 0
                        && item.get("totalBookmarks").and_then(Value::as_i64).unwrap_or(0) < min_bookmarks
                    {
                        return false;
                    }
                    if media_type != "all"
                        && !media_type.is_empty()
                        && item.get("type").and_then(Value::as_str).unwrap_or("illust").to_lowercase() != media_type
                    {
                        return false;
                    }
                    if !keyword.is_empty() {
                        let hay = format!(
                            "{} {} {}",
                            item.get("title").and_then(Value::as_str).unwrap_or(""),
                            item.get("authorName").and_then(Value::as_str).unwrap_or(""),
                            item.get("tags").map(Value::to_string).unwrap_or_default()
                        )
                        .to_lowercase();
                        if !hay.contains(&keyword) {
                            return false;
                        }
                    }
                    true
                })
                .collect();

            match sort {
                "views" => filtered.sort_by(|a, b| {
                    b.get("totalViews").and_then(Value::as_i64).unwrap_or(0)
                        .cmp(&a.get("totalViews").and_then(Value::as_i64).unwrap_or(0))
                }),
                "rate" => filtered.sort_by(|a, b| {
                    let rate = |v: &Value| {
                        let views = v.get("totalViews").and_then(Value::as_i64).unwrap_or(0).max(1) as f64;
                        let bm = v.get("totalBookmarks").and_then(Value::as_i64).unwrap_or(0) as f64;
                        bm / views
                    };
                    rate(b).total_cmp(&rate(a))
                }),
                "published" | "latest" => filtered.sort_by(|a, b| {
                    b.get("createDate").and_then(Value::as_str).unwrap_or("")
                        .cmp(a.get("createDate").and_then(Value::as_str).unwrap_or(""))
                        .then_with(|| {
                            b.get("id").and_then(Value::as_i64).unwrap_or(0)
                                .cmp(&a.get("id").and_then(Value::as_i64).unwrap_or(0))
                        })
                }),
                _ => filtered.sort_by(|a, b| {
                    b.get("totalBookmarks").and_then(Value::as_i64).unwrap_or(0)
                        .cmp(&a.get("totalBookmarks").and_then(Value::as_i64).unwrap_or(0))
                }),
            }

            let total_count = filtered.len();
            let page: Vec<Value> = filtered.into_iter().skip(offset).take(limit).collect();
            json!({
                "ok": true,
                "data": {
                    "presetId": preset_id,
                    "totalCount": total_count,
                    "items": page,
                }
            })
        }
        "local_ranking.clear" => {
            let preset_id = params
                .get("presetId")
                .or_else(|| params.get("id"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            let affected = conn
                .execute(
                    "DELETE FROM ptilo_preset_collected_works WHERE presetId = ?1;",
                    params![preset_id],
                )
                .map_err(sql_err)?;
            let _ = conn.execute(
                "UPDATE ptilo_search_presets SET collectedCount = 0, updatedAt = ?2 WHERE id = ?1;",
                params![preset_id, now_ms],
            );
            json!({ "ok": true, "data": { "presetId": preset_id, "deleted": affected } })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

pub fn load_search_preset_by_id(conn: &Connection, id: &str) -> Result<Option<Value>, PtiloError> {
    let all = load_search_presets_full(conn)?;
    Ok(all.into_iter().find(|v| v.get("id").and_then(Value::as_str) == Some(id)))
}

pub fn normalize_search_sort(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return "popular_desc".to_string();
    }
    match trimmed.to_ascii_uppercase().as_str() {
        "POPULAR_DESC" | "BOOKMARK_DESC" => "popular_desc".to_string(),
        "DATE_DESC" => "date_desc".to_string(),
        "DATE_ASC" => "date_asc".to_string(),
        "POPULAR_MALE_DESC" => "popular_male_desc".to_string(),
        "POPULAR_FEMALE_DESC" => "popular_female_desc".to_string(),
        _ => trimmed.to_string(),
    }
}

pub fn load_search_presets_full(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT id, name, query, sort, searchTarget, aiFilter, r18Filter, sizeFilter, \
                minBookmarks, autoCheckEnabled, unreadNewCount, lastKnownCount, collectedCount, \
                sortOrder, rawJson, updatedAt \
         FROM ptilo_search_presets ORDER BY sortOrder ASC, updatedAt DESC;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(Vec::new()),
    };
    let rows = stmt
        .query_map([], |r| {
            let id: String = r.get(0)?;
            let name: String = r.get(1)?;
            let query: String = r.get(2)?;
            let sort: String = r.get(3)?;
            let search_target: String = r.get(4)?;
            let ai_filter: String = r.get(5)?;
            let r18_filter: String = r.get(6)?;
            let size_filter: String = r.get(7)?;
            let min_bookmarks: i64 = r.get(8)?;
            let auto_check: bool = r.get::<_, i64>(9)? != 0;
            let unread: i64 = r.get(10)?;
            let last_known: i64 = r.get(11)?;
            let stored_collected: i64 = r.get(12)?;
            let sort_order: i64 = r.get(13)?;
            let updated_at: i64 = r.get(15)?;
            Ok((
                id, name, query, sort, search_target, ai_filter, r18_filter, size_filter,
                min_bookmarks, auto_check, unread, last_known, stored_collected, sort_order, updated_at,
            ))
        })
        .map_err(sql_err)?;

    let mut out = Vec::new();
    for row in rows {
        let (
            id, name, query, sort, search_target, ai_filter, r18_filter, size_filter,
            min_bookmarks, auto_check, unread, last_known, stored_collected, sort_order, updated_at,
        ) = row.map_err(sql_err)?;
        let actual_collected: i64 = conn
            .query_row(
                "SELECT COUNT(*) FROM ptilo_preset_collected_works WHERE presetId = ?1;",
                params![&id],
                |r| r.get(0),
            )
            .unwrap_or(stored_collected);
        let hide_ai = ai_filter.eq_ignore_ascii_case("HIDE_AI")
            || ai_filter.eq_ignore_ascii_case("exclude_ai")
            || ai_filter.eq_ignore_ascii_case("hide_ai");
        let hide_r18 = r18_filter.eq_ignore_ascii_case("SAFE_ONLY")
            || r18_filter.eq_ignore_ascii_case("safe");
        out.push(json!({
            "id": id,
            "name": name,
            "query": query,
            "sort": normalize_search_sort(&sort),
            "searchTarget": search_target,
            "aiFilter": ai_filter,
            "r18Filter": r18_filter,
            "sizeFilter": size_filter,
            "minBookmarks": min_bookmarks,
            "autoCheckEnabled": auto_check,
            "unreadNewCount": unread,
            "lastKnownCount": last_known,
            "collectedCount": actual_collected.max(stored_collected),
            "hideAi": hide_ai,
            "hideR18": hide_r18,
            "sortOrder": sort_order,
            "updatedAt": updated_at,
        }));
    }
    Ok(out)
}

pub fn upsert_search_preset(conn: &Connection, obj: &Value, now_ms: i64) -> Result<Value, PtiloError> {
    let query = obj.get("query").and_then(Value::as_str).unwrap_or("").trim();
    if query.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "search preset query is empty".into(),
        });
    }
    let id = obj
        .get("id")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| format!("preset_{now_ms}"));
    let name = obj
        .get("name")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(query);
    let sort = obj
        .get("sort")
        .and_then(Value::as_str)
        .map(normalize_search_sort)
        .unwrap_or_else(|| "popular_desc".to_string());
    let search_target = obj
        .get("searchTarget")
        .and_then(Value::as_str)
        .unwrap_or("partial_match_for_tags");
    let ai_filter = obj
        .get("aiFilter")
        .and_then(Value::as_str)
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| {
            if obj.get("hideAi").and_then(Value::as_bool).unwrap_or(false) {
                "HIDE_AI".into()
            } else {
                "DO_NOT_FILTER".into()
            }
        });
    let r18_filter = obj
        .get("r18Filter")
        .and_then(Value::as_str)
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| {
            match obj.get("hideR18").and_then(Value::as_bool) {
                Some(true) => "SAFE_ONLY".into(),
                Some(false) | None => "ALL".into(),
            }
        });
    let size_filter = obj
        .get("sizeFilter")
        .and_then(Value::as_str)
        .unwrap_or("ALL");
    let min_bookmarks = obj.get("minBookmarks").and_then(Value::as_i64).unwrap_or(0);
    let auto_check = obj
        .get("autoCheckEnabled")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let unread = obj.get("unreadNewCount").and_then(Value::as_i64).unwrap_or(0);
    let last_known = obj.get("lastKnownCount").and_then(Value::as_i64).unwrap_or(0);
    let collected = obj.get("collectedCount").and_then(Value::as_i64).unwrap_or(0);
    let existing_order: Option<i64> = conn
        .query_row(
            "SELECT sortOrder FROM ptilo_search_presets WHERE id = ?1;",
            params![&id],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    let sort_order = obj
        .get("sortOrder")
        .and_then(Value::as_i64)
        .or(existing_order)
        .unwrap_or(0);
    let raw_json = serde_json::to_string(obj).unwrap_or_else(|_| "{}".into());

    conn.execute(
        "INSERT OR REPLACE INTO ptilo_search_presets \
         (id, name, query, sort, searchTarget, aiFilter, r18Filter, sizeFilter, \
          minBookmarks, autoCheckEnabled, unreadNewCount, lastKnownCount, collectedCount, \
          sortOrder, rawJson, updatedAt) \
         VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16);",
        params![
            id,
            name,
            query,
            sort,
            search_target,
            ai_filter,
            r18_filter,
            size_filter,
            min_bookmarks,
            i64::from(auto_check),
            unread,
            last_known,
            collected,
            sort_order,
            raw_json,
            now_ms,
        ],
    )
    .map_err(sql_err)?;

    Ok(load_search_preset_by_id(conn, &id)?.unwrap_or_else(|| json!({ "id": id, "name": name, "query": query })))
}

pub fn load_favorite_tags(conn: &Connection) -> Result<Vec<String>, PtiloError> {
    let mut stmt = match conn.prepare("SELECT tag FROM ptilo_favorite_tags ORDER BY createdAt DESC;") {
        Ok(s) => s,
        Err(_) => return Ok(Vec::new()),
    };
    let rows = stmt
        .query_map([], |r| r.get::<_, String>(0))
        .map_err(sql_err)?;
    let mut tags = Vec::new();
    for r in rows {
        tags.push(r.map_err(sql_err)?);
    }
    Ok(tags)
}

pub fn restore_favorite_tags(conn: &Connection, val: &Value, now_ms: i64) -> Result<usize, PtiloError> {
    let list = val
        .as_array()
        .or_else(|| val.get("tags").and_then(Value::as_array));
    let Some(arr) = list else {
        return Ok(0);
    };
    let mut count = 0usize;
    for item in arr {
        let tag = item
            .as_str()
            .or_else(|| item.get("tag").and_then(Value::as_str))
            .or_else(|| item.get("name").and_then(Value::as_str))
            .unwrap_or("")
            .trim();
        if tag.is_empty() {
            continue;
        }
        if item.get("deleted").and_then(Value::as_bool) == Some(true) {
            let _ = conn.execute("DELETE FROM ptilo_favorite_tags WHERE tag = ?1;", params![tag]);
            continue;
        }
        let _ = conn.execute(
            "INSERT OR REPLACE INTO ptilo_favorite_tags (tag, createdAt) VALUES (?1, ?2);",
            params![tag, now_ms],
        );
        count += 1;
    }
    Ok(count)
}

pub fn load_collected_works_for_preset(
    conn: &Connection,
    preset_id: &str,
) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = match conn.prepare(
        "SELECT workId, title, authorId, authorName, previewUrl, pageCount, width, height, \
                bookmarks, views, workType, isAi, isR18, tagsJson, publishedAt, observedAt \
         FROM ptilo_preset_collected_works WHERE presetId = ?1 ORDER BY bookmarks DESC, views DESC;",
    ) {
        Ok(s) => s,
        Err(_) => return Ok(Vec::new()),
    };
    let rows = stmt
        .query_map(params![preset_id], |r| {
            let tags_raw: String = r.get(13)?;
            let tags: Vec<String> = serde_json::from_str(&tags_raw).unwrap_or_default();
            let preview: String = r.get(4)?;
            Ok(json!({
                "id": r.get::<_, i64>(0)?,
                "title": r.get::<_, String>(1)?,
                "authorId": r.get::<_, i64>(2)?,
                "authorName": r.get::<_, String>(3)?,
                "previewUrl": preview,
                "pageUrls": if preview.is_empty() { json!([]) } else { json!([preview]) },
                "pageCount": r.get::<_, i64>(5)?,
                "width": r.get::<_, i64>(6)?,
                "height": r.get::<_, i64>(7)?,
                "totalBookmarks": r.get::<_, i64>(8)?,
                "totalViews": r.get::<_, i64>(9)?,
                "type": r.get::<_, String>(10)?,
                "isAi": r.get::<_, i64>(11)? != 0,
                "isR18": r.get::<_, i64>(12)? != 0,
                "tags": tags,
                "createDate": r.get::<_, String>(14)?,
                "observedAt": r.get::<_, i64>(15)?,
            }))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r.map_err(sql_err)?);
    }
    Ok(out)
}

pub fn upsert_collected_works_for_preset(
    conn: &Connection,
    preset_id: &str,
    items: &[Value],
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let mut count = 0usize;
    for item in items {
        let Some(work_id) = item
            .get("id")
            .or_else(|| item.get("workId"))
            .or_else(|| item.get("w"))
            .and_then(Value::as_i64)
        else {
            continue;
        };
        if work_id <= 0 {
            continue;
        }
        let title = item
            .get("title")
            .or_else(|| item.get("t"))
            .and_then(Value::as_str)
            .unwrap_or("");
        let author_id = item
            .get("authorId")
            .or_else(|| item.get("au"))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let author_name = item
            .get("authorName")
            .or_else(|| item.get("author"))
            .or_else(|| item.get("an"))
            .and_then(Value::as_str)
            .unwrap_or("");
        let preview_url = item
            .get("previewUrl")
            .or_else(|| item.get("coverUrl"))
            .or_else(|| item.get("thumb"))
            .or_else(|| item.get("th"))
            .and_then(Value::as_str)
            .unwrap_or("");
        let page_count = item
            .get("pageCount")
            .or_else(|| item.get("pc"))
            .and_then(Value::as_i64)
            .unwrap_or(1)
            .max(1);
        let width = item
            .get("width")
            .or_else(|| item.get("wd"))
            .and_then(Value::as_i64)
            .filter(|w| *w > 0)
            .unwrap_or(900);
        let height = item
            .get("height")
            .or_else(|| item.get("ht"))
            .and_then(Value::as_i64)
            .filter(|h| *h > 0)
            .unwrap_or(1200);
        let bookmarks = item
            .get("totalBookmarks")
            .or_else(|| item.get("bookmarks"))
            .or_else(|| item.get("b"))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let views = item
            .get("totalViews")
            .or_else(|| item.get("views"))
            .or_else(|| item.get("v"))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let work_type = item
            .get("type")
            .or_else(|| item.get("workType"))
            .and_then(Value::as_str)
            .unwrap_or("illust");
        let is_ai = i64::from(
            item.get("isAi").and_then(Value::as_bool).unwrap_or_else(|| {
                item.get("aiType")
                    .or_else(|| item.get("ai"))
                    .and_then(Value::as_i64)
                    .is_some_and(|v| v == 2)
            }),
        );
        let is_r18 = i64::from(
            item.get("isR18").and_then(Value::as_bool).unwrap_or_else(|| {
                item.get("restriction")
                    .or_else(|| item.get("r"))
                    .and_then(Value::as_i64)
                    .is_some_and(|v| v > 0)
            }),
        );
        let tags: Vec<String> = item
            .get("tags")
            .or_else(|| item.get("tg"))
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(|t| t.as_str().or_else(|| t.get("name").and_then(Value::as_str)))
                    .map(ToOwned::to_owned)
                    .collect()
            })
            .unwrap_or_default();
        let tags_json = serde_json::to_string(&tags).unwrap_or_else(|_| "[]".into());
        let published_at_owned = resolve_published_at(item);
        let published_at = published_at_owned.as_str();
        let observed_at = item
            .get("observedAt")
            .or_else(|| item.get("o"))
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);

        conn.execute(
            "INSERT OR REPLACE INTO ptilo_preset_collected_works \
             (presetId, workId, title, authorId, authorName, previewUrl, pageCount, width, height, \
              bookmarks, views, workType, isAi, isR18, tagsJson, publishedAt, observedAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17);",
            params![
                preset_id,
                work_id,
                title,
                author_id,
                author_name,
                preview_url,
                page_count,
                width,
                height,
                bookmarks,
                views,
                work_type,
                is_ai,
                is_r18,
                tags_json,
                published_at,
                observed_at,
            ],
        )
        .map_err(sql_err)?;
        count += 1;
    }

    let total: i64 = conn
        .query_row(
            "SELECT COUNT(*) FROM ptilo_preset_collected_works WHERE presetId = ?1;",
            params![preset_id],
            |r| r.get(0),
        )
        .unwrap_or(count as i64);
    let _ = conn.execute(
        "UPDATE ptilo_search_presets SET collectedCount = ?2, lastKnownCount = ?2, updatedAt = ?3 WHERE id = ?1;",
        params![preset_id, total, now_ms],
    );
    Ok(count)
}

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
            let pid = item.get("presetId").and_then(Value::as_str).unwrap_or("").trim();
            if pid.is_empty() {
                continue;
            }
            count += upsert_collected_works_for_preset(conn, pid, std::slice::from_ref(item), now_ms)?;
        }
        return Ok(count);
    }
    if let Some(obj) = val.as_object() {
        if let Some(arr) = obj.get("presetWorks").and_then(Value::as_array) {
            for item in arr {
                let pid = item.get("presetId").and_then(Value::as_str).unwrap_or("").trim();
                if pid.is_empty() {
                    continue;
                }
                count += upsert_collected_works_for_preset(conn, pid, std::slice::from_ref(item), now_ms)?;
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
                                    let has_bm = wobj.get("totalBookmarks")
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
                                    let has_views = wobj.get("totalViews")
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
                                    let has_obs = wobj.get("observedAt")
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

fn resolve_published_at(item: &Value) -> String {
    for key in ["createDate", "publishedAt"] {
        if let Some(s) = item.get(key).and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()) {
            return s.to_string();
        }
    }
    for key in ["publishedAt", "pa"] {
        if let Some(ms) = item.get(key).and_then(Value::as_i64)
            && let Some(dt) = chrono::DateTime::from_timestamp_millis(ms)
        {
            return dt.format("%Y-%m-%dT%H:%M:%SZ").to_string();
        }
    }
    for key in ["publishedDay", "pd"] {
        if let Some(s) = item.get(key).and_then(Value::as_str).map(str::trim).filter(|s| !s.is_empty()) {
            return s.to_string();
        }
    }
    String::new()
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::local_store::LocalEngine;

    fn mem_engine() -> LocalEngine {
        LocalEngine::open(std::path::Path::new(":memory:")).expect("in-memory local engine")
    }

    fn call(engine: &LocalEngine, method: &str, params: Value) -> Value {
        engine
            .try_dispatch(method, &params)
            .expect("dispatch ok")
            .expect("method handled")
    }

    #[test]
    fn presets_favorites_and_local_ranking_crud_and_sorting() {
        let engine = mem_engine();

        let p1 = call(
            &engine,
            "search.presets.save",
            json!({
                "id": "p_alpha",
                "name": "Blue Archive",
                "query": "ブルーアーカイブ",
                "hideAi": true,
                "hideR18": true,
                "sort": "popular_desc"
            }),
        );
        assert_eq!(p1["data"]["id"], "p_alpha");

        call(
            &engine,
            "search.presets.save",
            json!({
                "id": "p_beta",
                "name": "Landscape",
                "query": "風景",
                "autoCheckEnabled": false
            }),
        );

        call(&engine, "search.presets.reorder", json!({ "ids": ["p_beta", "p_alpha"] }));
        call(&engine, "search.presets.mark_read", json!({ "id": "p_beta" }));

        let listed = call(&engine, "search.presets.list", json!({}));
        let items = listed["data"]["items"].as_array().expect("items array");
        assert_eq!(items.len(), 2);
        assert_eq!(items[0]["id"], "p_beta");
        assert_eq!(listed["data"]["lastLocalRankingPresetId"], "p_beta");

        let t1 = call(&engine, "tags.favorites.toggle", json!({ "tag": "風景" }));
        assert_eq!(t1["data"]["favorited"], true);
        let t2 = call(&engine, "tags.favorites.list", json!({}));
        assert_eq!(t2["data"]["tags"], json!(["風景"]));

        let works = vec![
            json!({
                "id": 1001,
                "title": "Sunset Sea",
                "authorId": 10,
                "authorName": "Alice",
                "totalBookmarks": 500,
                "totalViews": 1000,
                "isAi": false,
                "tags": ["風景", "夕焼け"],
                "createDate": "2026-10-01T00:00:00Z"
            }),
            json!({
                "id": 1002,
                "title": "AI City",
                "authorId": 20,
                "authorName": "Bot",
                "totalBookmarks": 900,
                "totalViews": 9000,
                "isAi": true,
                "tags": ["風景", "AI"],
                "createDate": "2026-12-01T00:00:00Z"
            }),
        ];
        engine
            .upsert_collected_works_for_preset("p_beta", &works)
            .expect("upsert works");

        let by_bm = call(
            &engine,
            "local_ranking.list",
            json!({ "presetId": "p_beta", "sort": "bookmarks" }),
        );
        assert_eq!(by_bm["data"]["totalCount"], 2);
        assert_eq!(by_bm["data"]["items"][0]["id"], 1002);

        let by_rate = call(
            &engine,
            "local_ranking.list",
            json!({ "presetId": "p_beta", "sort": "rate" }),
        );
        assert_eq!(by_rate["data"]["items"][0]["id"], 1001);

        let filtered = call(
            &engine,
            "local_ranking.list",
            json!({ "presetId": "p_beta", "hideAi": true, "keyword": "sunset" }),
        );
        assert_eq!(filtered["data"]["totalCount"], 1);
        assert_eq!(filtered["data"]["items"][0]["id"], 1001);

        let cleared = call(&engine, "local_ranking.clear", json!({ "presetId": "p_beta" }));
        assert_eq!(cleared["data"]["deleted"], 2);
    }

    #[test]
    fn cloud_sync_roundtrip_search_presets_history_favorites_and_cmp_preset_collections() {
        let src = mem_engine();
        call(
            &src,
            "search.history.record",
            json!({ "providerId": "pixiv", "term": "オリジナル" }),
        );
        call(
            &src,
            "search.presets.save",
            json!({ "id": "p_sync", "name": "Original 5000+", "query": "オリジナル 5000users入り" }),
        );
        call(&src, "tags.favorites.toggle", json!({ "tag": "厚塗り" }));
        src.upsert_collected_works_for_preset(
            "p_sync",
            &[json!({
                "id": 7777,
                "title": "Rainy Neon",
                "authorId": 42,
                "authorName": "Kuro",
                "totalBookmarks": 6200,
                "totalViews": 20000,
                "tags": ["オリジナル"]
            })],
        )
        .expect("upsert collected");

        let (_, _, snapshot_str) = src.load_sync_state().expect("export");
        let snapshot: Value = serde_json::from_str(&snapshot_str).expect("parse snapshot");

        let dst = mem_engine();
        dst.apply_merged_sync_snapshot(&snapshot)
            .expect("apply snapshot");

        let hist = call(&dst, "search.history.list", json!({ "providerId": "pixiv" }));
        assert_eq!(hist["data"]["history"], json!(["オリジナル"]));

        let presets = call(&dst, "search.presets.list", json!({}));
        assert_eq!(presets["data"]["items"].as_array().unwrap().len(), 1);
        assert_eq!(presets["data"]["items"][0]["id"], "p_sync");

        let favs = call(&dst, "tags.favorites.list", json!({}));
        assert_eq!(favs["data"]["tags"], json!(["厚塗り"]));

        let ranking = call(&dst, "local_ranking.list", json!({ "presetId": "p_sync" }));
        assert_eq!(ranking["data"]["totalCount"], 1);
        assert_eq!(ranking["data"]["items"][0]["id"], 7777);

        let cmp_snapshot = json!({
            "domains": {
                "presetCollections": {
                    "w": [
                        {
                            "id": 8888,
                            "title": "CMP Imported",
                            "authorId": 99,
                            "authorName": "CMPArtist",
                            "bookmarks": 3333,
                            "views": 10000,
                            "tags": ["風景"]
                        }
                    ],
                    "v": [
                        {
                            "p": "p_cmp",
                            "l": [{ "w": 8888 }]
                        }
                    ]
                }
            }
        });
        dst.apply_merged_sync_snapshot(&cmp_snapshot)
            .expect("apply cmp snapshot");
        let cmp_ranking = call(&dst, "local_ranking.list", json!({ "presetId": "p_cmp" }));
        assert_eq!(cmp_ranking["data"]["totalCount"], 1);
        assert_eq!(cmp_ranking["data"]["items"][0]["id"], 8888);
    }
}
