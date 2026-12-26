//! A preset owns one ordered set of concrete sites. Combined is a read scope only.
use super::*;
use std::collections::{HashMap, VecDeque};

pub(crate) fn sites(raw: &Value) -> Vec<String> {
    let mut ids = vec![external_works::provider(raw)];
    if let Some(extra) = raw["providerIds"].as_array() {
        for id in extra
            .iter()
            .filter_map(Value::as_str)
            .filter(|s| !s.trim().is_empty())
        {
            let site = external_works::provider(&json!({"providerId": id}));
            if !ids.contains(&site) {
                ids.push(site);
            }
        }
    }
    ids
}

pub(crate) fn stored(conn: &Connection, id: &str) -> Result<Vec<String>, PtiloError> {
    Ok(sites(
        &collection_runs::load_raw(conn, id)?.unwrap_or_default(),
    ))
}

pub(crate) fn select(ids: &[String], params: &Value) -> Result<String, PtiloError> {
    let requested = params["sourceId"]
        .as_str()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(|s| external_works::provider(&json!({"sourceId": s})))
        .unwrap_or_else(|| ids[0].clone());
    ids.iter()
        .find(|s| **s == requested)
        .cloned()
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "preset site changed, reload before collecting".into(),
        })
}

pub(super) fn scope(
    conn: &Connection,
    id: &str,
    params: &Value,
) -> Result<Vec<String>, PtiloError> {
    let ids = stored(conn, id)?;
    if params["sourceId"] == "all_prisma" {
        Ok(ids)
    } else {
        Ok(vec![select(&ids, params)?])
    }
}

pub(crate) fn count(conn: &Connection, id: &str, ids: &[String]) -> Result<i64, PtiloError> {
    let mut total = 0;
    for source in ids {
        total += if source == "pixiv" {
            conn.query_row(
                "SELECT COUNT(*) FROM ptilo_preset_collected_works WHERE presetId=?1",
                [id],
                |r| r.get::<_, i64>(0),
            )
            .map_err(sql_err)?
        } else {
            external_works::count(conn, id, source)?
        };
    }
    Ok(total)
}

// Keep within-site order and consume empty buckets without reserving page slots.
pub(super) fn interleave(items: Vec<Value>, sites: &[String]) -> Vec<Value> {
    let mut ordered = Vec::with_capacity(items.len());
    let mut buckets: HashMap<String, VecDeque<Value>> = HashMap::new();
    for row in items {
        let site = row["sourceId"].as_str().unwrap_or("pixiv").to_owned();
        buckets.entry(site).or_default().push_back(row);
    }
    let mut queues: VecDeque<_> = sites.iter().filter_map(|s| buckets.remove(s)).collect();
    while let Some(mut queue) = queues.pop_front() {
        if let Some(item) = queue.pop_front() {
            ordered.push(item);
        }
        if !queue.is_empty() {
            queues.push_back(queue);
        }
    }
    ordered
}
