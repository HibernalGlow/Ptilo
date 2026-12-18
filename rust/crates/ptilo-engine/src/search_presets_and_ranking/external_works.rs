//! External work IDs are opaque and local to a site. Never coerce them into
//! Pixiv's numeric workId or expose old Pixiv rows under a new provider.
use super::*;

pub(crate) fn provider(preset: &Value) -> String {
    let raw = ["providerId", "sourceId"]
        .into_iter()
        .filter_map(|key| preset[key].as_str().map(str::trim))
        .find(|v| !v.is_empty())
        .unwrap_or("pixiv")
        .to_ascii_lowercase();
    let short = raw
        .strip_prefix("booru.")
        .or_else(|| raw.strip_prefix("prisma."))
        .unwrap_or(&raw);
    match short {
        "danbooru_v2" => "danbooru",
        "gelbooru_dapi" | "gelbooru_v02" => "gelbooru",
        "pawarchive" => "pawchive",
        _ => short,
    }
    .to_owned()
}

pub(super) fn stored_provider(conn: &Connection, id: &str) -> Result<String, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT rawJson FROM ptilo_search_presets WHERE id = ?1",
            [id],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    Ok(provider(
        &raw.and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or(Value::Null),
    ))
}

pub(super) fn count(conn: &Connection, id: &str, source: &str) -> Result<i64, PtiloError> {
    conn.query_row(
        "SELECT COUNT(*) FROM ptilo_preset_site_works WHERE presetId=?1 AND sourceId=?2",
        params![id, source],
        |r| r.get(0),
    )
    .map_err(sql_err)
}

pub(super) fn list(conn: &Connection, id: &str, source: &str) -> Result<Vec<Value>, PtiloError> {
    read(
        conn,
        "SELECT summary FROM ptilo_preset_site_works WHERE presetId=?1 AND sourceId=?2 ORDER BY nativeId",
        params![id, source],
    )
}

pub(super) fn export(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    read(
        conn,
        "SELECT summary FROM ptilo_preset_site_works ORDER BY observedAt DESC LIMIT 20000",
        [],
    )
}

fn read(
    conn: &Connection,
    sql: &str,
    args: impl rusqlite::Params,
) -> Result<Vec<Value>, PtiloError> {
    let mut stmt = conn.prepare(sql).map_err(sql_err)?;
    let rows = stmt
        .query_map(args, |r| r.get::<_, String>(0))
        .map_err(sql_err)?;
    rows.map(|r| {
        serde_json::from_str(&r.map_err(sql_err)?).map_err(|e| PtiloError::Storage {
            message: e.to_string(),
        })
    })
    .collect()
}

pub(crate) fn store(
    conn: &Connection,
    id: &str,
    source: &str,
    items: &[Value],
    now: i64,
) -> Result<usize, PtiloError> {
    let mut added = 0;
    let mut insert = conn
        .prepare_cached(
            "INSERT INTO ptilo_preset_site_works(presetId,sourceId,nativeId,summary,observedAt)
         VALUES (?1,?2,?3,?4,?5) ON CONFLICT(presetId,sourceId,nativeId) DO NOTHING",
        )
        .map_err(sql_err)?;
    for item in items {
        let Some(native) = item["nativeId"].as_str().filter(|s| !s.is_empty()) else {
            continue;
        };
        let mut row = item.clone();
        row["presetId"] = json!(id);
        row["sourceId"] = json!(source);
        row["createDate"] = json!(resolve_published_at(item));
        let observed = item["observedAt"].as_i64().unwrap_or(now);
        row["observedAt"] = json!(observed);
        // Never persist authenticated request headers in rankings or backups.
        if let Some(headers) = row["mediaHeaders"].as_object_mut() {
            headers.retain(|k, _| k.eq_ignore_ascii_case("referer"));
        }
        let summary = row.to_string();
        if insert
            .execute(params![id, source, native, summary, observed])
            .map_err(sql_err)?
            == 1
        {
            added += 1;
        } else {
            conn.execute(
                "UPDATE ptilo_preset_site_works SET summary=?4,observedAt=?5
                WHERE presetId=?1 AND sourceId=?2 AND nativeId=?3 AND observedAt<=?5",
                params![id, source, native, summary, observed],
            )
            .map_err(sql_err)?;
        }
    }
    Ok(added)
}
