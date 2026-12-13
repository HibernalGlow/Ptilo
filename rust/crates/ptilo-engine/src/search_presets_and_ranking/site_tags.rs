use super::{load_favorite_tags, set_favorite_tag_state, sql_err};
use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde_json::{Value, json};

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

fn set(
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
        return Ok(json!({"ok":true,"data":{"sites":sites}}));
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
}
