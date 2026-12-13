use ptilo_contracts::PtiloError;
use rusqlite::types::Value as SqlValue;
use rusqlite::{Connection, OptionalExtension, params, params_from_iter};
use serde_json::{Value, json};

mod maintenance;
mod sync;
pub(crate) use sync::ensure_sync_state_columns;

/// SQLite schema for the Local Bookmark Mirror Bookshelf (aligned with Ptilo `2e39a27de`).
pub const BOOKMARK_MIRROR_TABLES_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS bookmark_mirror_table (
    shelfKey TEXT NOT NULL,
    targetId INTEGER NOT NULL,
    bookmarkSeq INTEGER NOT NULL DEFAULT 0,
    workType TEXT NOT NULL DEFAULT 'illust',
    title TEXT NOT NULL DEFAULT '',
    authorId INTEGER NOT NULL DEFAULT 0,
    authorName TEXT NOT NULL DEFAULT '',
    tagsJson TEXT NOT NULL DEFAULT '[]',
    searchText TEXT NOT NULL DEFAULT '',
    coverUrl TEXT NOT NULL DEFAULT '',
    width INTEGER NOT NULL DEFAULT 0,
    height INTEGER NOT NULL DEFAULT 0,
    aspectRatio REAL NOT NULL DEFAULT 0.0,
    orientation INTEGER NOT NULL DEFAULT 0,
    pageCount INTEGER NOT NULL DEFAULT 1,
    aiType INTEGER NOT NULL DEFAULT 1,
    xRestrict INTEGER NOT NULL DEFAULT 0,
    isVisible INTEGER NOT NULL DEFAULT 1,
    totalBookmarks INTEGER NOT NULL DEFAULT 0,
    totalView INTEGER NOT NULL DEFAULT 0,
    textLength INTEGER NOT NULL DEFAULT 0,
    seriesId INTEGER NOT NULL DEFAULT 0,
    seriesTitle TEXT NOT NULL DEFAULT '',
    createDateMs INTEGER NOT NULL DEFAULT 0,
    syncedAt INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(shelfKey, targetId)
);
CREATE INDEX IF NOT EXISTS idx_bm_mirror_shelf_seq
    ON bookmark_mirror_table(shelfKey, bookmarkSeq DESC);
CREATE INDEX IF NOT EXISTS idx_bm_mirror_shelf_author
    ON bookmark_mirror_table(shelfKey, authorId);

CREATE TABLE IF NOT EXISTS bookmark_mirror_tag_table (
    shelfKey TEXT NOT NULL,
    targetId INTEGER NOT NULL,
    tagName TEXT NOT NULL,
    displayName TEXT NOT NULL DEFAULT '',
    translatedName TEXT NOT NULL DEFAULT '',
    PRIMARY KEY(shelfKey, targetId, tagName)
);
CREATE INDEX IF NOT EXISTS idx_bm_mirror_tag_lookup
    ON bookmark_mirror_tag_table(shelfKey, tagName, targetId);

CREATE TABLE IF NOT EXISTS bookmark_mirror_state_table (
    shelfKey TEXT NOT NULL PRIMARY KEY,
    totalCount INTEGER NOT NULL DEFAULT 0,
    lastSyncedAt INTEGER NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'IDLE',
    lastError TEXT NOT NULL DEFAULT ''
);
"#;

pub fn try_dispatch_bookmark_mirror(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    if !method.starts_with("mirror.") || method == "mirror.filter_library" {
        return Ok(None);
    }
    // Old unscoped rows have no trustworthy owner. Leave them intact and
    // backfill the signed-in shelf from Pixiv instead of guessing ownership.
    let owner = conn
        .query_row(
            "SELECT userId FROM ptilo_accounts WHERE isActive = 1 LIMIT 1",
            [],
            |row| row.get::<_, i64>(0),
        )
        .optional()
        .map_err(sql_err)?
        .unwrap_or(0);
    let mut scoped = params.clone();
    let filter = matches!(method, "mirror.query" | "mirror.facets") && params["filter"].is_object();
    let request = if filter {
        &mut scoped["filter"]
    } else {
        &mut scoped
    };
    if params["accountId"]
        .as_i64()
        .or_else(|| request["accountId"].as_i64())
        .is_some_and(|expected| expected != owner)
    {
        return Err(PtiloError::InvalidArgument {
            message: "Mirror account changed".into(),
        });
    }
    let key = shelf_key(request);
    let physical_key = format!("{owner}:{key}");
    request["shelfKey"] = json!(physical_key);
    if method == "mirror.remove_target" {
        scoped["contentType"] = json!(format!(
            "{owner}:{}",
            params["contentType"].as_str().unwrap_or("illust")
        ));
    }
    let mut result = dispatch_scoped(conn, method, &scoped, now_ms)?;
    if let Some(out) = &mut result {
        if out["data"]["shelfKey"].is_string() {
            out["data"]["shelfKey"] = json!(key);
        }
        out["data"]["accountId"] = json!(owner);
    }
    Ok(result)
}

fn dispatch_scoped(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "mirror.upsert_batch" => {
            let shelf = shelf_key(params);
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            let count = upsert_mirror_batch(conn, &shelf, &items, now_ms)?;
            let total: i64 = conn
                .query_row(
                    "SELECT COUNT(*) FROM bookmark_mirror_table WHERE shelfKey = ?1;",
                    params![shelf],
                    |r| r.get(0),
                )
                .map_err(sql_err)?;
            conn.execute(
                "INSERT INTO bookmark_mirror_state_table (shelfKey, totalCount) VALUES (?1, ?2)
                 ON CONFLICT(shelfKey) DO UPDATE SET totalCount=excluded.totalCount;",
                params![shelf, total],
            )
            .map_err(sql_err)?;
            json!({
                "ok": true,
                "data": { "shelfKey": shelf, "upserted": count, "totalCount": total }
            })
        }
        "mirror.query" => {
            let filter = MirrorFilter::from_json(params);
            let limit = params
                .get("limit")
                .and_then(Value::as_i64)
                .unwrap_or(60)
                .clamp(1, 500);
            let offset = params
                .get("offset")
                .and_then(Value::as_i64)
                .unwrap_or(0)
                .max(0);
            let (items, total) = query_mirror_rows(conn, &filter, limit, offset)?;
            json!({
                "ok": true,
                "data": {
                    "shelfKey": filter.shelf_key,
                    "totalCount": total,
                    "activeConditionCount": filter.active_condition_count(),
                    "items": items,
                }
            })
        }
        "mirror.facets" => {
            let filter = MirrorFilter::from_json(params);
            let limit = params
                .get("limit")
                .and_then(Value::as_i64)
                .unwrap_or(30)
                .clamp(1, 200);
            let tags = query_tag_facets(conn, &filter, limit)?;
            let authors = query_author_facets(conn, &filter, limit)?;
            json!({
                "ok": true,
                "data": {
                    "shelfKey": filter.shelf_key,
                    "tags": tags,
                    "authors": authors,
                }
            })
        }
        "mirror.state" => {
            let shelf = shelf_key(params);
            json!({"ok": true, "data": sync::state_json(conn, &shelf)?})
        }
        "mirror.clear" => {
            let shelf = shelf_key(params);
            conn.execute(
                "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ?1;",
                params![shelf],
            )
            .map_err(sql_err)?;
            conn.execute(
                "DELETE FROM bookmark_mirror_table WHERE shelfKey = ?1;",
                params![shelf],
            )
            .map_err(sql_err)?;
            conn.execute(
                "DELETE FROM bookmark_mirror_state_table WHERE shelfKey = ?1;",
                params![shelf],
            )
            .map_err(sql_err)?;
            json!({ "ok": true, "data": { "shelfKey": shelf, "cleared": true } })
        }
        _ if method.starts_with("mirror.sync_") => {
            return sync::try_dispatch(conn, method, params, now_ms);
        }
        _ => return maintenance::try_dispatch(conn, method, params),
    };
    Ok(Some(out))
}

struct MirrorFilter {
    shelf_key: String,
    keyword: String,
    tag_names: Vec<String>,
    tag_match_all: bool,
    excluded_tag_names: Vec<String>,
    author_ids: Vec<i64>,
    work_types: Vec<String>,
    orientations: Vec<i64>,
    ai: String,
    age: String,
    pages: String,
    validity: String,
    min_bookmarks: Option<i64>,
    max_bookmarks: Option<i64>,
    min_text_length: Option<i64>,
    max_text_length: Option<i64>,
    created_from_ms: Option<i64>,
    created_to_ms: Option<i64>,
    series_only: bool,
    sort: String,
    random_seed: i64,
}

impl MirrorFilter {
    fn from_json(p: &Value) -> Self {
        let f = p.get("filter").unwrap_or(p);
        Self {
            shelf_key: shelf_key(f),
            keyword: f
                .get("keyword")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
            tag_names: str_list(f.get("tagNames")),
            tag_match_all: f
                .get("tagMatchAll")
                .and_then(Value::as_bool)
                .unwrap_or(true),
            excluded_tag_names: str_list(f.get("excludedTagNames")),
            author_ids: i64_list(f.get("authorIds")),
            work_types: str_list(f.get("workTypes")),
            orientations: i64_list(f.get("orientations")),
            ai: f
                .get("ai")
                .and_then(Value::as_str)
                .unwrap_or("ANY")
                .to_ascii_uppercase(),
            age: f
                .get("age")
                .and_then(Value::as_str)
                .unwrap_or("ANY")
                .to_ascii_uppercase(),
            pages: f
                .get("pages")
                .and_then(Value::as_str)
                .unwrap_or("ANY")
                .to_ascii_uppercase(),
            validity: f
                .get("validity")
                .and_then(Value::as_str)
                .unwrap_or("ANY")
                .to_ascii_uppercase(),
            min_bookmarks: f.get("minBookmarks").and_then(Value::as_i64),
            max_bookmarks: f.get("maxBookmarks").and_then(Value::as_i64),
            min_text_length: f.get("minTextLength").and_then(Value::as_i64),
            max_text_length: f.get("maxTextLength").and_then(Value::as_i64),
            created_from_ms: f.get("createdFromMs").and_then(Value::as_i64),
            created_to_ms: f.get("createdToMs").and_then(Value::as_i64),
            series_only: f
                .get("seriesOnly")
                .and_then(Value::as_bool)
                .unwrap_or(false),
            sort: f
                .get("sort")
                .and_then(Value::as_str)
                .unwrap_or("BOOKMARK_NEWEST")
                .to_ascii_uppercase(),
            random_seed: f.get("randomSeed").and_then(Value::as_i64).unwrap_or(1),
        }
    }

    fn active_condition_count(&self) -> usize {
        [
            !self.keyword.trim().is_empty(),
            !self.tag_names.is_empty(),
            !self.excluded_tag_names.is_empty(),
            !self.author_ids.is_empty(),
            !self.work_types.is_empty(),
            !self.orientations.is_empty(),
            self.ai != "ANY",
            self.age != "ANY",
            self.pages != "ANY",
            self.validity != "ANY",
            self.min_bookmarks.is_some() || self.max_bookmarks.is_some(),
            self.min_text_length.is_some() || self.max_text_length.is_some(),
            self.created_from_ms.is_some() || self.created_to_ms.is_some(),
            self.series_only,
        ]
        .into_iter()
        .filter(|&b| b)
        .count()
    }

    fn build_where(&self, args: &mut Vec<SqlValue>) -> String {
        let mut clauses = vec!["shelfKey = ?".to_string()];
        args.push(SqlValue::Text(self.shelf_key.clone()));

        for term in self
            .keyword
            .trim()
            .to_lowercase()
            .split_whitespace()
            .take(8)
        {
            let like = format!("%{}%", escape_like(term));
            if let Ok(as_id) = term.parse::<i64>()
                && as_id > 0
            {
                clauses
                    .push("(searchText LIKE ? ESCAPE '\\' OR targetId = ? OR authorId = ?)".into());
                args.push(SqlValue::Text(like));
                args.push(SqlValue::Integer(as_id));
                args.push(SqlValue::Integer(as_id));
            } else {
                clauses.push("searchText LIKE ? ESCAPE '\\'".into());
                args.push(SqlValue::Text(like));
            }
        }

        let inc: Vec<String> = self
            .tag_names
            .iter()
            .map(|t| t.trim().to_lowercase())
            .filter(|t| !t.is_empty())
            .collect();
        if !inc.is_empty() {
            let ph = vec!["?"; inc.len()].join(",");
            if self.tag_match_all {
                clauses.push(format!(
                    "targetId IN (SELECT targetId FROM bookmark_mirror_tag_table \
                     WHERE shelfKey = ? AND tagName IN ({ph}) GROUP BY targetId HAVING COUNT(DISTINCT tagName) = ?)"
                ));
                args.push(SqlValue::Text(self.shelf_key.clone()));
                for t in &inc {
                    args.push(SqlValue::Text(t.clone()));
                }
                args.push(SqlValue::Integer(inc.len() as i64));
            } else {
                clauses.push(format!(
                    "targetId IN (SELECT targetId FROM bookmark_mirror_tag_table \
                     WHERE shelfKey = ? AND tagName IN ({ph}))"
                ));
                args.push(SqlValue::Text(self.shelf_key.clone()));
                for t in &inc {
                    args.push(SqlValue::Text(t.clone()));
                }
            }
        }

        let exc: Vec<String> = self
            .excluded_tag_names
            .iter()
            .map(|t| t.trim().to_lowercase())
            .filter(|t| !t.is_empty())
            .collect();
        if !exc.is_empty() {
            let ph = vec!["?"; exc.len()].join(",");
            clauses.push(format!(
                "targetId NOT IN (SELECT targetId FROM bookmark_mirror_tag_table \
                 WHERE shelfKey = ? AND tagName IN ({ph}))"
            ));
            args.push(SqlValue::Text(self.shelf_key.clone()));
            for t in &exc {
                args.push(SqlValue::Text(t.clone()));
            }
        }

        if !self.author_ids.is_empty() {
            let ph = vec!["?"; self.author_ids.len()].join(",");
            clauses.push(format!("authorId IN ({ph})"));
            for &id in &self.author_ids {
                args.push(SqlValue::Integer(id));
            }
        }
        if !self.work_types.is_empty() {
            let ph = vec!["?"; self.work_types.len()].join(",");
            clauses.push(format!("workType IN ({ph})"));
            for wt in &self.work_types {
                args.push(SqlValue::Text(wt.clone()));
            }
        }
        if !self.orientations.is_empty() {
            let ph = vec!["?"; self.orientations.len()].join(",");
            clauses.push(format!("orientation IN ({ph})"));
            for &o in &self.orientations {
                args.push(SqlValue::Integer(o));
            }
        }

        match self.ai.as_str() {
            "ONLY_AI" => clauses.push("aiType = 2".into()),
            "EXCLUDE_AI" => clauses.push("aiType != 2".into()),
            _ => {}
        }
        match self.age.as_str() {
            "ALL_AGES" => clauses.push("xRestrict = 0".into()),
            "R18" => clauses.push("xRestrict = 1".into()),
            "R18G" => clauses.push("xRestrict = 2".into()),
            _ => {}
        }
        match self.pages.as_str() {
            "SINGLE_PAGE" => clauses.push("pageCount <= 1".into()),
            "MULTI_PAGE" => clauses.push("pageCount > 1".into()),
            _ => {}
        }
        match self.validity.as_str() {
            "VALID_ONLY" => clauses.push("isVisible = 1".into()),
            "INVALID_ONLY" => clauses.push("isVisible = 0".into()),
            _ => {}
        }

        append_i64_range(
            &mut clauses,
            args,
            "totalBookmarks",
            self.min_bookmarks,
            self.max_bookmarks,
        );
        append_i64_range(
            &mut clauses,
            args,
            "textLength",
            self.min_text_length,
            self.max_text_length,
        );
        if self.created_from_ms.is_some() || self.created_to_ms.is_some() {
            clauses.push("createDateMs > 0".into());
        }
        append_i64_range(
            &mut clauses,
            args,
            "createDateMs",
            self.created_from_ms,
            self.created_to_ms,
        );

        if self.series_only {
            clauses.push("seriesId > 0".into());
        }
        if matches!(self.sort.as_str(), "RATIO_TALLEST" | "RATIO_WIDEST") {
            clauses.push("aspectRatio > 0".into());
        }
        clauses.join(" AND ")
    }

    fn order_clause(&self) -> String {
        match self.sort.as_str() {
            "BOOKMARK_NEWEST" => "bookmarkSeq DESC".into(),
            "BOOKMARK_OLDEST" => "bookmarkSeq ASC".into(),
            "CREATED_NEWEST" => "createDateMs DESC, targetId DESC".into(),
            "CREATED_OLDEST" => "createDateMs ASC, targetId DESC".into(),
            "POPULAR_DESC" => "totalBookmarks DESC, targetId DESC".into(),
            "POPULAR_ASC" => "totalBookmarks ASC, targetId DESC".into(),
            "VIEWS_DESC" => "totalView DESC, targetId DESC".into(),
            "PAGES_DESC" => "pageCount DESC, targetId DESC".into(),
            "RATIO_TALLEST" => "aspectRatio ASC, targetId DESC".into(),
            "RATIO_WIDEST" => "aspectRatio DESC, targetId DESC".into(),
            "LENGTH_DESC" => "textLength DESC, targetId DESC".into(),
            "LENGTH_ASC" => "textLength ASC, targetId DESC".into(),
            "TITLE_ASC" => "title ASC, targetId DESC".into(),
            "RANDOM" => format!(
                "(targetId * 2654435761 + {}) % 1000000007, targetId DESC",
                self.random_seed
            ),
            _ => "bookmarkSeq DESC".into(),
        }
    }
}

fn upsert_mirror_batch(
    conn: &Connection,
    shelf: &str,
    items: &[Value],
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let mut count = 0usize;
    for (idx, item) in items.iter().enumerate() {
        let target_id = item
            .get("targetId")
            .or_else(|| item.get("id"))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        if target_id <= 0 {
            continue;
        }
        let seq = item
            .get("bookmarkSeq")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms - idx as i64);
        let work_type = item
            .get("workType")
            .or_else(|| item.get("type"))
            .and_then(Value::as_str)
            .unwrap_or("illust");
        let title = item.get("title").and_then(Value::as_str).unwrap_or("");
        let author_id = item.get("authorId").and_then(Value::as_i64).unwrap_or(0);
        let author_name = item.get("authorName").and_then(Value::as_str).unwrap_or("");
        let cover_url = item
            .get("coverUrl")
            .and_then(Value::as_str)
            .filter(|url| !url.is_empty())
            .or_else(|| item.get("previewUrl").and_then(Value::as_str))
            .unwrap_or("");
        let width = item.get("width").and_then(Value::as_i64).unwrap_or(0);
        let height = item.get("height").and_then(Value::as_i64).unwrap_or(0);
        let ratio = if width > 0 && height > 0 {
            width as f64 / height as f64
        } else {
            item.get("aspectRatio")
                .and_then(Value::as_f64)
                .unwrap_or(0.0)
        };
        let orientation = item
            .get("orientation")
            .and_then(Value::as_i64)
            .unwrap_or_else(|| {
                if width <= 0 || height <= 0 {
                    0
                } else if ratio > 1.08 {
                    1
                } else if ratio < 0.92 {
                    2
                } else {
                    3
                }
            });
        let page_count = item.get("pageCount").and_then(Value::as_i64).unwrap_or(1);
        let ai_type = item
            .get("aiType")
            .and_then(Value::as_i64)
            .unwrap_or(if item["isAi"] == true { 2 } else { 1 });
        let x_restrict = item
            .get("xRestrict")
            .and_then(Value::as_i64)
            .unwrap_or(i64::from(item["isR18"] == true));
        let is_visible = i64::from(
            item.get("isVisible")
                .and_then(Value::as_bool)
                .unwrap_or(true),
        );
        let total_bookmarks = item
            .get("totalBookmarks")
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let total_view = item
            .get("totalView")
            .or_else(|| item.get("totalViews"))
            .and_then(Value::as_i64)
            .unwrap_or(0);
        let text_length = item.get("textLength").and_then(Value::as_i64).unwrap_or(0);
        let series_id = item.get("seriesId").and_then(Value::as_i64).unwrap_or(0);
        let series_title = item
            .get("seriesTitle")
            .and_then(Value::as_str)
            .unwrap_or("");
        let create_date_ms = item
            .get("createDateMs")
            .and_then(Value::as_i64)
            .or_else(|| {
                chrono::DateTime::parse_from_rfc3339(item["createDate"].as_str()?)
                    .ok()
                    .map(|d| d.timestamp_millis())
            })
            .unwrap_or(0);

        let tags_val = item.get("tags").cloned().unwrap_or_else(|| json!([]));
        let tags_json = serde_json::to_string(&tags_val).unwrap_or_else(|_| "[]".into());
        let mut tag_rows: Vec<(String, String, String)> = Vec::new();
        let mut search_parts = vec![
            title.to_lowercase(),
            author_name.to_lowercase(),
            series_title.to_lowercase(),
        ];
        if let Some(arr) = tags_val.as_array() {
            for t in arr {
                if let Some(s) = t.as_str() {
                    let norm = s.trim().to_lowercase();
                    if !norm.is_empty() {
                        search_parts.push(norm.clone());
                        tag_rows.push((norm, s.trim().to_string(), String::new()));
                    }
                } else if let Some(obj) = t.as_object() {
                    let name = obj.get("name").and_then(Value::as_str).unwrap_or("").trim();
                    let tr = obj
                        .get("translatedName")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .trim();
                    let norm = name.to_lowercase();
                    if !norm.is_empty() {
                        search_parts.push(norm.clone());
                        if !tr.is_empty() {
                            search_parts.push(tr.to_lowercase());
                        }
                        tag_rows.push((norm, name.to_string(), tr.to_string()));
                    }
                }
            }
        }
        let search_text = search_parts.join(" ");

        conn.execute(
            "INSERT OR REPLACE INTO bookmark_mirror_table \
             (shelfKey, targetId, bookmarkSeq, workType, title, authorId, authorName, tagsJson, \
              searchText, coverUrl, width, height, aspectRatio, orientation, pageCount, aiType, \
              xRestrict, isVisible, totalBookmarks, totalView, textLength, seriesId, seriesTitle, \
              createDateMs, syncedAt) \
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17,?18,?19,?20,?21,?22,?23,?24,?25);",
            params![
                shelf, target_id, seq, work_type, title, author_id, author_name, tags_json,
                search_text, cover_url, width, height, ratio, orientation, page_count, ai_type,
                x_restrict, is_visible, total_bookmarks, total_view, text_length, series_id,
                series_title, create_date_ms, now_ms
            ],
        )
        .map_err(sql_err)?;

        conn.execute(
            "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ?1 AND targetId = ?2;",
            params![shelf, target_id],
        )
        .map_err(sql_err)?;
        for (tag_name, display, translated) in tag_rows {
            conn.execute(
                "INSERT OR REPLACE INTO bookmark_mirror_tag_table \
                 (shelfKey, targetId, tagName, displayName, translatedName) VALUES (?1,?2,?3,?4,?5);",
                params![shelf, target_id, tag_name, display, translated],
            )
            .map_err(sql_err)?;
        }
        count += 1;
    }
    Ok(count)
}

fn query_mirror_rows(
    conn: &Connection,
    filter: &MirrorFilter,
    limit: i64,
    offset: i64,
) -> Result<(Vec<Value>, i64), PtiloError> {
    let mut count_args = Vec::new();
    let where_sql = filter.build_where(&mut count_args);
    let total: i64 = conn
        .query_row(
            &format!("SELECT COUNT(*) FROM bookmark_mirror_table WHERE {where_sql};"),
            params_from_iter(count_args.iter()),
            |r| r.get(0),
        )
        .map_err(sql_err)?;

    let mut row_args = Vec::new();
    let where_sql2 = filter.build_where(&mut row_args);
    row_args.push(SqlValue::Integer(limit));
    row_args.push(SqlValue::Integer(offset));
    let sql = format!(
        "SELECT targetId, bookmarkSeq, workType, title, authorId, authorName, tagsJson, \
                coverUrl, width, height, aspectRatio, orientation, pageCount, aiType, xRestrict, \
                isVisible, totalBookmarks, totalView, textLength, seriesId, seriesTitle, createDateMs \
         FROM bookmark_mirror_table WHERE {where_sql2} ORDER BY {} LIMIT ? OFFSET ?;",
        filter.order_clause()
    );
    let mut stmt = conn.prepare(&sql).map_err(sql_err)?;
    let rows = stmt
        .query_map(params_from_iter(row_args.iter()), |r| {
            let tags: Value =
                serde_json::from_str(&r.get::<_, String>(6)?).unwrap_or_else(|_| json!([]));
            Ok(json!({
                "targetId": r.get::<_, i64>(0)?,
                "bookmarkSeq": r.get::<_, i64>(1)?,
                "workType": r.get::<_, String>(2)?,
                "title": r.get::<_, String>(3)?,
                "authorId": r.get::<_, i64>(4)?,
                "authorName": r.get::<_, String>(5)?,
                "tags": tags,
                "coverUrl": r.get::<_, String>(7)?,
                "width": r.get::<_, i64>(8)?,
                "height": r.get::<_, i64>(9)?,
                "aspectRatio": r.get::<_, f64>(10)?,
                "orientation": r.get::<_, i64>(11)?,
                "pageCount": r.get::<_, i64>(12)?,
                "aiType": r.get::<_, i64>(13)?,
                "xRestrict": r.get::<_, i64>(14)?,
                "isVisible": r.get::<_, i64>(15)? != 0,
                "totalBookmarks": r.get::<_, i64>(16)?,
                "totalView": r.get::<_, i64>(17)?,
                "textLength": r.get::<_, i64>(18)?,
                "seriesId": r.get::<_, i64>(19)?,
                "seriesTitle": r.get::<_, String>(20)?,
                "createDateMs": r.get::<_, i64>(21)?,
            }))
        })
        .map_err(sql_err)?;
    let mut items = Vec::new();
    for r in rows {
        items.push(r.map_err(sql_err)?);
    }
    Ok((items, total))
}

fn query_tag_facets(
    conn: &Connection,
    filter: &MirrorFilter,
    limit: i64,
) -> Result<Vec<Value>, PtiloError> {
    let mut args = vec![SqlValue::Text(filter.shelf_key.clone())];
    let where_sql = filter.build_where(&mut args);
    args.push(SqlValue::Integer(limit));
    let sql = format!(
        "SELECT t.tagName, MAX(t.displayName), MAX(t.translatedName), COUNT(*) AS hitCount \
         FROM bookmark_mirror_tag_table t \
         WHERE t.shelfKey = ? AND t.targetId IN (SELECT targetId FROM bookmark_mirror_table WHERE {where_sql}) \
         GROUP BY t.tagName ORDER BY hitCount DESC, t.tagName ASC LIMIT ?;"
    );
    let mut stmt = conn.prepare(&sql).map_err(sql_err)?;
    let rows = stmt
        .query_map(params_from_iter(args.iter()), |r| {
            Ok(json!({
                "tagName": r.get::<_, String>(0)?,
                "displayName": r.get::<_, String>(1)?,
                "translatedName": r.get::<_, String>(2)?,
                "hitCount": r.get::<_, i64>(3)?,
            }))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r.map_err(sql_err)?);
    }
    Ok(out)
}

fn query_author_facets(
    conn: &Connection,
    filter: &MirrorFilter,
    limit: i64,
) -> Result<Vec<Value>, PtiloError> {
    let mut args = Vec::new();
    let where_sql = filter.build_where(&mut args);
    args.push(SqlValue::Integer(limit));
    let sql = format!(
        "SELECT authorId, MAX(authorName), COUNT(*) AS hitCount \
         FROM bookmark_mirror_table WHERE {where_sql} AND authorId > 0 AND authorName != '' \
         GROUP BY authorId ORDER BY hitCount DESC, MAX(authorName) ASC LIMIT ?;"
    );
    let mut stmt = conn.prepare(&sql).map_err(sql_err)?;
    let rows = stmt
        .query_map(params_from_iter(args.iter()), |r| {
            Ok(json!({
                "authorId": r.get::<_, i64>(0)?,
                "authorName": r.get::<_, String>(1)?,
                "hitCount": r.get::<_, i64>(2)?,
            }))
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r.map_err(sql_err)?);
    }
    Ok(out)
}

fn shelf_key(p: &Value) -> String {
    p.get("shelfKey")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("illust_public")
        .to_string()
}

fn str_list(v: Option<&Value>) -> Vec<String> {
    v.and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default()
}

fn i64_list(v: Option<&Value>) -> Vec<i64> {
    v.and_then(Value::as_array)
        .map(|arr| arr.iter().filter_map(Value::as_i64).collect())
        .unwrap_or_default()
}

fn append_i64_range(
    clauses: &mut Vec<String>,
    args: &mut Vec<SqlValue>,
    col: &str,
    min: Option<i64>,
    max: Option<i64>,
) {
    if let Some(lo) = min {
        clauses.push(format!("{col} >= ?"));
        args.push(SqlValue::Integer(lo));
    }
    if let Some(hi) = max {
        clauses.push(format!("{col} <= ?"));
        args.push(SqlValue::Integer(hi));
    }
}

fn escape_like(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len() + 4);
    for ch in raw.chars() {
        if matches!(ch, '%' | '_' | '\\') {
            out.push('\\');
        }
        out.push(ch);
    }
    out
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
