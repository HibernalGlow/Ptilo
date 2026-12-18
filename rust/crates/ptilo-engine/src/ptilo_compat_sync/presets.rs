use super::*;

pub fn to_kotlin_search_sort(raw: &str) -> &'static str {
    match normalize_search_sort(raw).as_str() {
        "popular_desc" => "POPULAR_DESC",
        "date_asc" => "DATE_ASC",
        "popular_male_desc" => "POPULAR_MALE_DESC",
        "popular_female_desc" => "POPULAR_FEMALE_DESC",
        _ => "DATE_DESC",
    }
}

pub fn to_kotlin_search_target(raw: &str) -> &'static str {
    match raw.trim().to_ascii_uppercase().as_str() {
        "EXACT_MATCH_FOR_TAGS" | "EXACT" => "EXACT_MATCH_FOR_TAGS",
        "TITLE_AND_CAPTION" => "TITLE_AND_CAPTION",
        _ => "PARTIAL_MATCH_FOR_TAGS",
    }
}

pub fn to_kotlin_ai_filter(raw: &str, hide_ai: bool) -> &'static str {
    match raw.trim().to_ascii_uppercase().as_str() {
        "HIDE_AI" | "EXCLUDE_AI" => "HIDE_AI",
        "SHOW_ONLY_AI" => "SHOW_ONLY_AI",
        "DO_NOT_FILTER" => {
            if hide_ai {
                "HIDE_AI"
            } else {
                "DO_NOT_FILTER"
            }
        }
        _ => {
            if hide_ai {
                "HIDE_AI"
            } else {
                "DO_NOT_FILTER"
            }
        }
    }
}

pub fn to_kotlin_r18_filter(raw: &str, hide_r18: bool) -> &'static str {
    match raw.trim().to_ascii_uppercase().as_str() {
        "SAFE_ONLY" | "SAFE" => "SAFE_ONLY",
        "R18_ONLY" => "R18_ONLY",
        "ALL" => "ALL",
        _ => {
            if hide_r18 {
                "SAFE_ONLY"
            } else {
                "ALL"
            }
        }
    }
}

pub fn to_kotlin_size_filter(raw: &str) -> &'static str {
    match raw.trim().to_ascii_uppercase().as_str() {
        "MEDIUM_OR_ABOVE" => "MEDIUM_OR_ABOVE",
        "LARGE_ONLY" => "LARGE_ONLY",
        "LANDSCAPE" => "LANDSCAPE",
        "PORTRAIT" => "PORTRAIT",
        _ => "ALL",
    }
}

/// Canonicalizes a search preset into Rust's normalized representation so CMP enum casing
/// (`POPULAR_DESC`, `PARTIAL_MATCH_FOR_TAGS`) and Rust SQLite casing (`popular_desc`,
/// `partial_match_for_tags`) compare equal during 3-way merge without false diffs.
pub(crate) fn canonicalize_search_preset(preset: &Value) -> Value {
    let mut out = preset.as_object().cloned().unwrap_or_default();
    let id = preset
        .get("id")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let name = preset.get("name").and_then(Value::as_str).unwrap_or("");
    let query = preset.get("query").and_then(Value::as_str).unwrap_or("");
    let sort = normalize_search_sort(
        preset
            .get("sort")
            .and_then(Value::as_str)
            .unwrap_or("popular_desc"),
    );
    let search_target = match preset
        .get("searchTarget")
        .and_then(Value::as_str)
        .unwrap_or("partial_match_for_tags")
        .trim()
        .to_ascii_lowercase()
        .as_str()
    {
        "exact_match_for_tags" | "exact" => "exact_match_for_tags",
        "title_and_caption" => "title_and_caption",
        _ => "partial_match_for_tags",
    };
    let hide_ai_flag = preset
        .get("hideAi")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let ai_filter = to_kotlin_ai_filter(
        preset.get("aiFilter").and_then(Value::as_str).unwrap_or(""),
        hide_ai_flag,
    );
    let hide_r18_flag = preset
        .get("hideR18")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let r18_filter = to_kotlin_r18_filter(
        preset
            .get("r18Filter")
            .and_then(Value::as_str)
            .unwrap_or(""),
        hide_r18_flag,
    );
    let size_filter = to_kotlin_size_filter(
        preset
            .get("sizeFilter")
            .and_then(Value::as_str)
            .unwrap_or("ALL"),
    );
    let min_bookmarks = preset
        .get("minBookmarks")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let auto_check = preset
        .get("autoCheckEnabled")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let unread = preset
        .get("unreadNewCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let last_known = preset
        .get("lastKnownCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let sort_order = preset.get("sortOrder").and_then(Value::as_i64).unwrap_or(0);
    let updated_at = preset.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
    let last_checked_at = preset
        .get("lastCheckedAt")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    out.insert("id".into(), json!(id));
    out.insert("name".into(), json!(name));
    out.insert("query".into(), json!(query));
    out.insert(
        "providerId".into(),
        json!(crate::search_presets_and_ranking::external_works::provider(
            preset
        )),
    );
    out.insert("sort".into(), json!(sort));
    out.insert("searchTarget".into(), json!(search_target));
    out.insert("aiFilter".into(), json!(ai_filter));
    out.insert("r18Filter".into(), json!(r18_filter));
    out.insert("sizeFilter".into(), json!(size_filter));
    out.insert("minBookmarks".into(), json!(min_bookmarks));
    out.insert("autoCheckEnabled".into(), json!(auto_check));
    out.insert("unreadNewCount".into(), json!(unread));
    out.insert("lastKnownCount".into(), json!(last_known));
    out.insert("hideAi".into(), json!(ai_filter == "HIDE_AI"));
    out.insert("hideR18".into(), json!(r18_filter == "SAFE_ONLY"));
    out.insert("sortOrder".into(), json!(sort_order));
    out.insert("updatedAt".into(), json!(updated_at));
    out.insert("lastCheckedAt".into(), json!(last_checked_at));
    out.insert(
        "collectionConfig".into(),
        crate::search_presets_and_ranking::collection_runs::normalize_collection_config(
            preset.get("collectionConfig"),
        ),
    );
    // Remove derived/transient fields that differ purely by local SQLite count.
    out.remove("collectedCount");
    if out.get("startDate").is_some_and(Value::is_null) {
        out.remove("startDate");
    }
    if out.get("endDate").is_some_and(Value::is_null) {
        out.remove("endDate");
    }
    Value::Object(out)
}

/// Converts a preset JSON object (from Rust SQLite or sync snapshot) into Kotlin `SearchPreset`,
/// preserving extended Venire metadata (`sortOrder`, `updatedAt`, `startDate`, `endDate`, `lastCheckedAt`).
pub fn format_preset_for_cmp(preset: &Value) -> Value {
    let id = preset.get("id").and_then(Value::as_str).unwrap_or("");
    let name = preset.get("name").and_then(Value::as_str).unwrap_or("");
    let query = preset.get("query").and_then(Value::as_str).unwrap_or("");
    let sort = to_kotlin_search_sort(
        preset
            .get("sort")
            .and_then(Value::as_str)
            .unwrap_or("date_desc"),
    );
    let search_target = to_kotlin_search_target(
        preset
            .get("searchTarget")
            .and_then(Value::as_str)
            .unwrap_or("partial_match_for_tags"),
    );
    let hide_ai = preset
        .get("hideAi")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let ai_filter = to_kotlin_ai_filter(
        preset.get("aiFilter").and_then(Value::as_str).unwrap_or(""),
        hide_ai,
    );
    let hide_r18 = preset
        .get("hideR18")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let r18_filter = to_kotlin_r18_filter(
        preset
            .get("r18Filter")
            .and_then(Value::as_str)
            .unwrap_or(""),
        hide_r18,
    );
    let size_filter = to_kotlin_size_filter(
        preset
            .get("sizeFilter")
            .and_then(Value::as_str)
            .unwrap_or("ALL"),
    );
    let min_bookmarks = preset
        .get("minBookmarks")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let auto_check = preset
        .get("autoCheckEnabled")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let unread = preset
        .get("unreadNewCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let last_known = preset
        .get("lastKnownCount")
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let mut obj = serde_json::Map::new();
    obj.insert("id".into(), json!(id));
    obj.insert("name".into(), json!(name));
    obj.insert("query".into(), json!(query));
    obj.insert(
        "providerId".into(),
        json!(crate::search_presets_and_ranking::external_works::provider(
            preset
        )),
    );
    obj.insert("sort".into(), json!(sort));
    obj.insert("searchTarget".into(), json!(search_target));
    obj.insert("aiFilter".into(), json!(ai_filter));
    obj.insert("r18Filter".into(), json!(r18_filter));
    obj.insert("sizeFilter".into(), json!(size_filter));
    obj.insert("minBookmarks".into(), json!(min_bookmarks));
    obj.insert("lastKnownCount".into(), json!(last_known));
    obj.insert("unreadNewCount".into(), json!(unread));
    obj.insert("autoCheckEnabled".into(), json!(auto_check));
    if let Some(order) = preset.get("sortOrder").and_then(Value::as_i64) {
        obj.insert("sortOrder".into(), json!(order));
    }
    if let Some(updated_at) = preset.get("updatedAt").and_then(Value::as_i64) {
        obj.insert("updatedAt".into(), json!(updated_at));
    }
    if let Some(last_checked) = preset.get("lastCheckedAt").and_then(Value::as_i64) {
        obj.insert("lastCheckedAt".into(), json!(last_checked));
    }
    if let Some(start_date) = preset
        .get("startDate")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
    {
        obj.insert("startDate".into(), json!(start_date));
    }
    if let Some(end_date) = preset
        .get("endDate")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
    {
        obj.insert("endDate".into(), json!(end_date));
    }
    obj.insert(
        "collectionConfig".into(),
        crate::search_presets_and_ranking::collection_runs::normalize_collection_config(
            preset.get("collectionConfig"),
        ),
    );
    Value::Object(obj)
}

/// Flattens either `presetWorks` or CMP `{ v, w }` into deduplicated `(presetId, workId)` items.
pub fn flatten_preset_collections_to_works(val: Option<&Value>) -> Vec<Value> {
    let Some(v) = val else {
        return Vec::new();
    };
    if let Some(arr) = v.as_array() {
        return arr.clone();
    }
    let Some(obj) = v.as_object() else {
        return Vec::new();
    };
    let mut out = Vec::new();
    if let Some(arr) = obj.get("presetWorks").and_then(Value::as_array) {
        out.extend(arr.iter().cloned());
    }
    let works_arr = obj
        .get("w")
        .or_else(|| obj.get("works"))
        .and_then(Value::as_array);
    let versions_arr = obj
        .get("v")
        .or_else(|| obj.get("versions"))
        .and_then(Value::as_array);
    if let (Some(works), Some(versions)) = (works_arr, versions_arr) {
        let mut by_id = HashMap::<i64, &Value>::new();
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
        let mut by_preset = BTreeMap::<String, Vec<&Value>>::new();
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
            for ver in selected {
                let Some(links) = ver
                    .get("links")
                    .or_else(|| ver.get("l"))
                    .and_then(Value::as_array)
                else {
                    continue;
                };
                for link in links {
                    let Some(wid) = link
                        .get("workId")
                        .or_else(|| link.get("w"))
                        .or_else(|| link.get("id"))
                        .and_then(Value::as_i64)
                    else {
                        continue;
                    };
                    let Some(w) = by_id.get(&wid) else { continue };
                    let mut item = canonicalize_collected_work(&pid, w, link);
                    if let Some(m) = item.as_object_mut() {
                        m.insert("presetId".into(), json!(pid));
                    }
                    out.push(item);
                }
            }
        }
    }
    out
}

fn canonicalize_collected_work(preset_id: &str, w: &Value, link: &Value) -> Value {
    let wid = w
        .get("id")
        .or_else(|| w.get("workId"))
        .or_else(|| w.get("w"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let title = w
        .get("title")
        .or_else(|| w.get("t"))
        .and_then(Value::as_str)
        .unwrap_or("");
    let author_id = w
        .get("authorId")
        .or_else(|| w.get("au"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let author_name = w
        .get("authorName")
        .or_else(|| w.get("author"))
        .or_else(|| w.get("an"))
        .and_then(Value::as_str)
        .unwrap_or("");
    let preview_url = w
        .get("previewUrl")
        .or_else(|| w.get("coverUrl"))
        .or_else(|| w.get("thumb"))
        .or_else(|| w.get("th"))
        .and_then(Value::as_str)
        .unwrap_or("");
    let page_count = w
        .get("pageCount")
        .or_else(|| w.get("pc"))
        .and_then(Value::as_i64)
        .unwrap_or(1)
        .max(1);
    let width = w
        .get("width")
        .or_else(|| w.get("wd"))
        .and_then(Value::as_i64)
        .filter(|v| *v > 0)
        .unwrap_or(900);
    let height = w
        .get("height")
        .or_else(|| w.get("ht"))
        .and_then(Value::as_i64)
        .filter(|v| *v > 0)
        .unwrap_or(1200);
    let bookmarks = w
        .get("totalBookmarks")
        .or_else(|| w.get("bookmarks"))
        .or_else(|| w.get("b"))
        .or_else(|| link.get("frozenBookmarks"))
        .or_else(|| link.get("fb"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let views = w
        .get("totalViews")
        .or_else(|| w.get("views"))
        .or_else(|| w.get("v"))
        .or_else(|| link.get("frozenViews"))
        .or_else(|| link.get("fv"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    let work_type = w
        .get("type")
        .or_else(|| w.get("workType"))
        .and_then(Value::as_str)
        .unwrap_or("illust");
    let is_ai = w.get("isAi").and_then(Value::as_bool).unwrap_or_else(|| {
        w.get("aiType")
            .or_else(|| w.get("ai"))
            .and_then(Value::as_i64)
            .is_some_and(|x| x == 2)
    });
    let is_r18 = w.get("isR18").and_then(Value::as_bool).unwrap_or_else(|| {
        w.get("restriction")
            .or_else(|| w.get("r"))
            .and_then(Value::as_i64)
            .is_some_and(|x| x > 0)
    });
    let tags = w
        .get("tags")
        .or_else(|| w.get("tg"))
        .cloned()
        .unwrap_or_else(|| json!([]));
    let published_at = w
        .get("createDate")
        .or_else(|| w.get("publishedAt"))
        .and_then(Value::as_str)
        .map(ToOwned::to_owned)
        .or_else(|| {
            w.get("publishedAt")
                .or_else(|| w.get("pa"))
                .and_then(Value::as_i64)
                .and_then(chrono::DateTime::from_timestamp_millis)
                .map(|dt| dt.format("%Y-%m-%dT%H:%M:%SZ").to_string())
        })
        .or_else(|| {
            w.get("publishedDay")
                .or_else(|| w.get("pd"))
                .and_then(Value::as_str)
                .map(ToOwned::to_owned)
        })
        .unwrap_or_default();
    let observed_at = w
        .get("observedAt")
        .or_else(|| w.get("o"))
        .or_else(|| link.get("frozenObservedAt"))
        .or_else(|| link.get("fo"))
        .or_else(|| link.get("linkedAt"))
        .or_else(|| link.get("la"))
        .and_then(Value::as_i64)
        .unwrap_or(0);
    json!({
        "presetId": preset_id,
        "workId": wid,
        "title": title,
        "authorId": author_id,
        "authorName": author_name,
        "previewUrl": preview_url,
        "pageCount": page_count,
        "width": width,
        "height": height,
        "bookmarks": bookmarks,
        "views": views,
        "workType": work_type,
        "isAi": is_ai,
        "isR18": is_r18,
        "tags": tags,
        "publishedAt": published_at,
        "observedAt": observed_at,
    })
}
