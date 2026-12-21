use super::{load_favorite_tags, set_favorite_tag_state, sql_err};
use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde_json::{Value, json};
use std::collections::{BTreeMap, BTreeSet, HashSet};
use std::path::{Path, PathBuf};

pub(crate) const BOORU_SHARED_DIALECT: &str = "booru";

/// 共享 Danbooru/Booru 下划线英文标签词典体系的站点集合。
pub(crate) const SHARED_BOORU_SITES: &[&str] = &[
    "danbooru",
    "aibooru",
    "gelbooru",
    "safebooru",
    "yandere",
    "konachan",
    "sankaku",
    "rule34",
    "xbooru",
    "realbooru",
    "tbib",
    "hypnohub",
    "lolibooru",
    "atfbooru",
];

pub(crate) fn normalize_site_id(raw: &str) -> String {
    let trimmed = raw.trim().to_ascii_lowercase();
    let stripped = trimmed
        .strip_prefix("booru.")
        .or_else(|| trimmed.strip_prefix("prisma."))
        .unwrap_or(&trimmed);
    match stripped {
        "" => "pixiv".to_string(),
        "pawarchive" => "pawchive".to_string(),
        other => other.to_string(),
    }
}

pub(crate) fn is_shared_booru_dialect(source: &str) -> bool {
    let id = normalize_site_id(source);
    id == BOORU_SHARED_DIALECT || SHARED_BOORU_SITES.contains(&id.as_str())
}

pub(crate) fn dialect_group_for_site(source: &str) -> String {
    let id = normalize_site_id(source);
    if is_shared_booru_dialect(&id) {
        return BOORU_SHARED_DIALECT.to_string();
    }
    if matches!(id.as_str(), "e621" | "e926") {
        return "e621".to_string();
    }
    id
}

pub(crate) fn dictionary_site_for_target(target: &str) -> &str {
    match target {
        BOORU_SHARED_DIALECT => "danbooru",
        other => other,
    }
}

pub(crate) fn default_site_tags_file_path(db_path: &Path) -> PathBuf {
    let parent = db_path.parent().unwrap_or_else(|| Path::new("."));
    if parent.file_name().and_then(|s| s.to_str()) == Some("database")
        && let Some(proj_dir) = parent.parent()
    {
        return proj_dir.join("site_favorite_tags.json");
    }
    parent.join("site_favorite_tags.json")
}

/// 读取在 `ptilo_search_history_by_provider` 中有过搜索历史的站点（按最近搜索倒序去重）。
pub(crate) fn active_history_sites(conn: &Connection) -> Vec<String> {
    let Ok(mut stmt) = conn.prepare(
        "SELECT providerId FROM ptilo_search_history_by_provider \
         WHERE TRIM(providerId) != '' \
         GROUP BY providerId \
         ORDER BY MAX(updatedAt) DESC;",
    ) else {
        return Vec::new();
    };
    let Ok(rows) = stmt.query_map([], |r| r.get::<_, String>(0)) else {
        return Vec::new();
    };
    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for raw in rows.flatten() {
        let id = normalize_site_id(&raw);
        if id != "all_prisma" && seen.insert(id.clone()) {
            out.push(id);
        }
    }
    out
}

/// 根据用户搜索历史生成默认同步目标；开启 `share_booru_dialect` 时将同词典 Booru 站点折叠为共享桶 `booru`。
pub(crate) fn default_sync_targets(
    conn: &Connection,
    source: &str,
    share_booru_dialect: bool,
) -> Vec<String> {
    let src = normalize_site_id(source);
    let src_group = if share_booru_dialect {
        dialect_group_for_site(&src)
    } else {
        src.clone()
    };
    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for site_id in active_history_sites(conn) {
        let target = if share_booru_dialect && is_shared_booru_dialect(&site_id) {
            BOORU_SHARED_DIALECT.to_string()
        } else {
            site_id
        };
        if target == src || target == src_group {
            continue;
        }
        if seen.insert(target.clone()) {
            out.push(target);
        }
    }
    out
}

fn invalid(message: &str) -> PtiloError {
    PtiloError::InvalidArgument {
        message: message.into(),
    }
}

fn site(value: &Value) -> Result<&str, PtiloError> {
    match value.as_str().unwrap_or_default().trim() {
        "" | "all_prisma" => Err(invalid("expected one source")),
        s => Ok(s),
    }
}

// Keep Pixiv in its original tables so existing sync records and tombstones survive.
pub(crate) fn load(conn: &Connection, source: &str, kind: &str) -> Result<Vec<String>, PtiloError> {
    if source == "pixiv" {
        if kind == "favorites" {
            return load_favorite_tags(conn);
        }
        return conn
            .prepare("SELECT tagName FROM ptilo_muted_tags ORDER BY createdAt DESC,tagName")
            .map_err(sql_err)?
            .query_map([], |r| r.get(0))
            .map_err(sql_err)?
            .collect::<Result<_, _>>()
            .map_err(sql_err);
    }
    conn.prepare(
        "SELECT tag FROM ptilo_site_tags WHERE source=?1 AND kind=?2 ORDER BY createdAt DESC,tag",
    )
    .map_err(sql_err)?
    .query_map(params![source, kind], |r| r.get(0))
    .map_err(sql_err)?
    .collect::<Result<_, _>>()
    .map_err(sql_err)
}

pub(crate) fn set(
    conn: &Connection,
    source: &str,
    kind: &str,
    tag: &str,
    enabled: bool,
    now: i64,
) -> Result<(), PtiloError> {
    if source == "pixiv" {
        if kind == "favorites" {
            return set_favorite_tag_state(conn, tag, enabled, now);
        }
        if enabled {
            conn.execute(
                "INSERT OR IGNORE INTO ptilo_muted_tags(tagName,createdAt) VALUES (?1,?2)",
                params![tag, now],
            )
            .map_err(sql_err)?;
        } else {
            conn.execute("DELETE FROM ptilo_muted_tags WHERE tagName=?1", [tag])
                .map_err(sql_err)?;
        }
    } else if enabled {
        conn.execute(
            "INSERT OR IGNORE INTO ptilo_site_tags(source,kind,tag,createdAt) VALUES (?1,?2,?3,?4)",
            params![source, kind, tag, now],
        )
        .map_err(sql_err)?;
    } else {
        conn.execute(
            "DELETE FROM ptilo_site_tags WHERE source=?1 AND kind=?2 AND tag=?3",
            [source, kind, tag],
        )
        .map_err(sql_err)?;
    }
    Ok(())
}

pub(crate) fn build_export_document(conn: &Connection) -> Result<Value, PtiloError> {
    let mut sites: BTreeMap<String, BTreeMap<String, Vec<String>>> = BTreeMap::new();
    let pixiv_favs = load(conn, "pixiv", "favorites")?;
    let pixiv_muted = load(conn, "pixiv", "muted")?;
    sites.insert(
        "pixiv".to_string(),
        BTreeMap::from([
            ("favorites".to_string(), pixiv_favs),
            ("muted".to_string(), pixiv_muted),
        ]),
    );
    let mut stmt = conn
        .prepare("SELECT source,kind,tag FROM ptilo_site_tags ORDER BY createdAt DESC,tag")
        .map_err(sql_err)?;
    let mut rows = stmt.query([]).map_err(sql_err)?;
    while let Some(row) = rows.next().map_err(sql_err)? {
        let (source, kind, tag): (String, String, String) = (
            row.get(0).map_err(sql_err)?,
            row.get(1).map_err(sql_err)?,
            row.get(2).map_err(sql_err)?,
        );
        let entry = sites.entry(source).or_insert_with(|| {
            BTreeMap::from([
                ("favorites".to_string(), Vec::new()),
                ("muted".to_string(), Vec::new()),
            ])
        });
        entry.entry(kind).or_default().push(tag);
    }
    let history_sites = active_history_sites(conn);
    let default_targets = default_sync_targets(conn, "pixiv", true);
    Ok(json!({
        "schemaVersion": 1,
        "booruSharedDialect": true,
        "sharedBooruSites": SHARED_BOORU_SITES,
        "historySites": history_sites,
        "defaultTargets": default_targets,
        "sites": sites,
    }))
}

pub(crate) fn export_to_file(conn: &Connection, path: &Path) -> Result<Value, PtiloError> {
    let doc = build_export_document(conn)?;
    if let Some(parent) = path.parent() {
        std::fs::create_dir_all(parent).map_err(|e| PtiloError::Storage {
            message: format!("创建导出目录失败: {e}"),
        })?;
    }
    let pretty = serde_json::to_string_pretty(&doc).map_err(|e| PtiloError::Internal {
        message: format!("序列化站点标签 JSON 失败: {e}"),
    })?;
    std::fs::write(path, format!("{pretty}\n")).map_err(|e| PtiloError::Storage {
        message: format!("写入站点标签文件失败: {e}"),
    })?;
    Ok(json!({
        "path": path.display().to_string(),
        "document": doc,
    }))
}

pub(crate) fn import_from_file(
    conn: &Connection,
    path: &Path,
    replace: bool,
    now: i64,
) -> Result<Value, PtiloError> {
    let raw = std::fs::read_to_string(path).map_err(|e| PtiloError::Storage {
        message: format!("读取站点标签文件失败 ({}): {e}", path.display()),
    })?;
    let doc: Value = serde_json::from_str(&raw).map_err(|e| PtiloError::InvalidArgument {
        message: format!("解析站点标签 JSON 失败: {e}"),
    })?;
    let sites_obj = doc
        .get("sites")
        .and_then(Value::as_object)
        .ok_or_else(|| invalid("expected top-level `sites` object"))?;

    let tx = conn.unchecked_transaction().map_err(sql_err)?;
    let mut added = 0usize;
    let mut removed = 0usize;
    let mut updated_sites = Vec::new();
    for (raw_site, entry) in sites_obj {
        let source = normalize_site_id(raw_site);
        if source.is_empty() || source == "all_prisma" {
            continue;
        }
        let Some(entry_obj) = entry.as_object() else {
            continue;
        };
        updated_sites.push(source.clone());
        for kind in ["favorites", "muted"] {
            let Some(arr) = entry_obj.get(kind).and_then(Value::as_array) else {
                continue;
            };
            let desired: BTreeSet<String> = arr
                .iter()
                .filter_map(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .collect();
            let existing: BTreeSet<String> = load(&tx, &source, kind)?.into_iter().collect();
            for tag in desired.difference(&existing) {
                set(&tx, &source, kind, tag, true, now)?;
                added += 1;
            }
            if replace {
                for tag in existing.difference(&desired) {
                    set(&tx, &source, kind, tag, false, now)?;
                    removed += 1;
                }
            }
        }
    }
    tx.commit().map_err(sql_err)?;
    Ok(json!({
        "path": path.display().to_string(),
        "replace": replace,
        "updatedSites": updated_sites,
        "added": added,
        "removed": removed,
    }))
}

pub(super) fn dispatch(
    conn: &Connection,
    method: &str,
    args: &Value,
    now: i64,
) -> Result<Value, PtiloError> {
    if method == "tags.sites.list" {
        let mut sites = json!({});
        let mut stmt = conn
            .prepare("SELECT source,kind,tag FROM ptilo_site_tags ORDER BY createdAt DESC,tag")
            .map_err(sql_err)?;
        let mut rows = stmt.query([]).map_err(sql_err)?;
        while let Some(row) = rows.next().map_err(sql_err)? {
            let (source, kind, tag): (String, String, String) = (
                row.get(0).map_err(sql_err)?,
                row.get(1).map_err(sql_err)?,
                row.get(2).map_err(sql_err)?,
            );
            let list = &mut sites[source][kind];
            if list.is_null() {
                *list = json!([]);
            }
            if let Some(tags) = list.as_array_mut() {
                tags.push(json!(tag));
            }
        }
        let history_sites = active_history_sites(conn);
        let default_targets = default_sync_targets(conn, "pixiv", true);
        return Ok(json!({
            "ok": true,
            "data": {
                "sites": sites,
                "historySites": history_sites,
                "defaultTargets": default_targets,
                "sharedBooruSites": SHARED_BOORU_SITES,
            }
        }));
    }
    let source = site(&args["sourceId"])?;
    let kind = match args["kind"].as_str() {
        Some(k @ ("muted" | "favorites")) => k,
        _ => return Err(invalid("unknown tag kind")),
    };
    let tx = conn.unchecked_transaction().map_err(sql_err)?;
    let mut added = 0;
    let target = if method == "tags.sites.merge" {
        let target = site(&args["targetId"])?;
        if source == target {
            return Err(invalid("same source"));
        }
        let mut existing: std::collections::HashSet<_> =
            load(&tx, target, kind)?.into_iter().collect();
        let originals = load(&tx, source, kind)?;
        let selected = if let Some(mapping) = args.get("selected") {
            let mapping = mapping
                .as_object()
                .ok_or_else(|| invalid("expected tag mapping"))?;
            if mapping.keys().any(|k| !originals.contains(k)) {
                return Err(invalid("source tags changed"));
            }
            mapping
                .values()
                .map(|v| {
                    v.as_str()
                        .map(str::trim)
                        .filter(|s| !s.is_empty())
                        .map(String::from)
                        .ok_or_else(|| invalid("missing target tag"))
                })
                .collect::<Result<Vec<_>, _>>()?
        } else {
            originals
        };
        for tag in selected {
            if existing.insert(tag.clone()) {
                set(&tx, target, kind, &tag, true, now)?;
                added += 1;
            }
        }
        target
    } else {
        let tag = args["tag"].as_str().unwrap_or_default().trim();
        if tag.is_empty() {
            return Err(invalid("missing tag"));
        }
        let enabled = args["enabled"]
            .as_bool()
            .ok_or_else(|| invalid("missing enabled"))?;
        set(&tx, source, kind, tag, enabled, now)?;
        source
    };
    let tags = load(&tx, target, kind)?;
    tx.commit().map_err(sql_err)?;
    Ok(json!({"ok":true,"data":{"sourceId":target,"kind":kind,"tags":tags,"added":added}}))
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::local_store::LocalEngine;

    #[test]
    fn site_tags_isolate_merge_and_filter() {
        let db = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
        let call = |method: &str, args: Value| {
            db.try_dispatch(method, &args).unwrap().unwrap()["data"].clone()
        };
        call("tags.favorites.toggle", json!({"tag":"sea"}));
        call("mute.tag.add", json!({"tag":"snow"}));
        for (source, kind, tag) in [
            ("a", "favorites", "sky"),
            ("a", "muted", "sun"),
            ("b", "muted", "snow"),
        ] {
            call(
                "tags.sites.set",
                json!({"sourceId":source,"kind":kind,"tag":tag,"enabled":true}),
            );
        }
        let sites = call("tags.sites.list", json!({}));
        assert_eq!(sites["sites"]["a"]["favorites"], json!(["sky"]));
        let items = json!([{"sourceId":"a","tags":["snow"]},{"sourceId":"a","tags":["Sun"]},{"sourceId":"b","tags":["sun"]},{"tags":["snow"]}]);
        assert_eq!(
            call("mute.filter_works", json!({"items":items}))["items"],
            json!([items[0], items[2]])
        );
        for (kind, target) in [("favorites", "pixiv"), ("muted", "b")] {
            let merge = || {
                call(
                    "tags.sites.merge",
                    json!({"sourceId":"a","kind":kind,"targetId":target}),
                )
            };
            assert_eq!(merge()["added"], 1);
            let again = merge();
            assert_eq!(again["added"], 0);
            assert_eq!(again["tags"].as_array().unwrap().len(), 2);
        }
        call(
            "tags.sites.set",
            json!({"sourceId":"a","kind":"favorites","tag":"sky","enabled":false}),
        );
        assert_eq!(
            call("tags.favorites.list", json!({}))["tags"]
                .as_array()
                .unwrap()
                .len(),
            2
        );
        assert!(
            db.try_dispatch(
                "tags.sites.merge",
                &json!({"sourceId":"a","targetId":"a","kind":"muted"})
            )
            .is_err()
        );
    }

    #[test]
    fn site_tags_history_default_targets_collapse_booru_and_json_roundtrip() {
        let dir = std::env::temp_dir().join(format!(
            "ptilo_site_tags_roundtrip_{}",
            std::process::id()
        ));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        let db_path = dir.join("database").join("ptilo_rust.db");
        std::fs::create_dir_all(db_path.parent().unwrap()).unwrap();

        let db = LocalEngine::open(&db_path).unwrap();
        for (provider, term) in [
            ("danbooru", "1girl"),
            ("gelbooru", "blue_eyes"),
            ("wallhaven", "cyberpunk"),
        ] {
            db.try_dispatch(
                "search.history.record",
                &json!({"providerId": provider, "term": term}),
            )
            .unwrap();
        }
        db.try_dispatch("tags.favorites.toggle", &json!({"tag": "白丝"}))
            .unwrap();
        db.try_dispatch(
            "tags.sites.set",
            &json!({"sourceId": "booru", "kind": "favorites", "tag": "white_thighhighs", "enabled": true}),
        )
        .unwrap();

        let listed = db
            .try_dispatch("tags.sites.list", &json!({}))
            .unwrap()
            .unwrap()["data"]
            .clone();
        let targets: Vec<String> = listed["defaultTargets"]
            .as_array()
            .unwrap()
            .iter()
            .filter_map(Value::as_str)
            .map(ToOwned::to_owned)
            .collect();
        assert!(targets.contains(&"booru".to_string()));
        assert!(targets.contains(&"wallhaven".to_string()));
        assert!(!targets.contains(&"danbooru".to_string()));
        assert!(!targets.contains(&"gelbooru".to_string()));

        let json_path = default_site_tags_file_path(&db_path);
        let exported = db
            .with_conn(|conn| export_to_file(conn, &json_path))
            .unwrap();
        assert_eq!(exported["path"], json_path.display().to_string());
        assert!(json_path.is_file());

        let mut doc: Value =
            serde_json::from_str(&std::fs::read_to_string(&json_path).unwrap()).unwrap();
        doc["sites"]["booru"]["favorites"]
            .as_array_mut()
            .unwrap()
            .push(json!("blue_archive"));
        std::fs::write(&json_path, serde_json::to_string_pretty(&doc).unwrap()).unwrap();

        let imported = db
            .with_conn(|conn| import_from_file(conn, &json_path, false, 12345))
            .unwrap();
        assert_eq!(imported["added"], 1);
        assert_eq!(imported["removed"], 0);

        let after_merge = db
            .with_conn(|conn| load(conn, "booru", "favorites"))
            .unwrap();
        assert!(after_merge.contains(&"white_thighhighs".to_string()));
        assert!(after_merge.contains(&"blue_archive".to_string()));

        doc["sites"]["booru"]["favorites"] = json!(["blue_archive"]);
        std::fs::write(&json_path, serde_json::to_string_pretty(&doc).unwrap()).unwrap();
        let replaced = db
            .with_conn(|conn| import_from_file(conn, &json_path, true, 12346))
            .unwrap();
        assert_eq!(replaced["removed"], 1);
        assert_eq!(
            db.with_conn(|conn| load(conn, "booru", "favorites"))
                .unwrap(),
            vec!["blue_archive".to_string()]
        );

        let _ = std::fs::remove_dir_all(&dir);
    }
}
