//! Per-account, per-page similarity. No network calls or cloud mutations.
mod matcher;
mod placeholder;
#[cfg(test)]
mod tests;

use super::LocalEngine;
use base64::{Engine, engine::general_purpose::STANDARD};
use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};
use std::collections::HashSet;
use std::sync::Mutex;

type Result<T> = std::result::Result<T, Box<dyn std::error::Error + Send + Sync>>;
static WRITER: Mutex<()> = Mutex::new(());

const SCHEMA: &str = "
CREATE TABLE IF NOT EXISTS bm_image(
 id INTEGER PRIMARY KEY AUTOINCREMENT, scope TEXT NOT NULL,
 source TEXT NOT NULL, work TEXT NOT NULL, page INTEGER NOT NULL,
 title TEXT NOT NULL, version INTEGER NOT NULL, hash BLOB NOT NULL, thumb BLOB NOT NULL,
 UNIQUE(scope,source,work,page)
);
CREATE INDEX IF NOT EXISTS bm_image_fingerprint ON bm_image(scope,version,hash);
-- Within a scope the implicit rowid is the image id, in library order.
CREATE INDEX IF NOT EXISTS bm_image_scope ON bm_image(scope);
CREATE TABLE IF NOT EXISTS bm_image_revision(
 image_id INTEGER PRIMARY KEY, digest BLOB NOT NULL
);
CREATE TRIGGER IF NOT EXISTS bm_revision_cleanup AFTER DELETE ON bm_image
BEGIN DELETE FROM bm_image_revision WHERE image_id=OLD.id; END;
CREATE TABLE IF NOT EXISTS bm_pair(
 a INTEGER NOT NULL, b INTEGER NOT NULL, distance INTEGER NOT NULL,
 decision TEXT NOT NULL DEFAULT 'pending', PRIMARY KEY(a,b), CHECK(a<b)
);
CREATE INDEX IF NOT EXISTS bm_pair_b ON bm_pair(b);
CREATE INDEX IF NOT EXISTS bm_pair_queue
 ON bm_pair((decision='pending'),b DESC,distance,a,decision);
CREATE TRIGGER IF NOT EXISTS bm_image_cleanup AFTER DELETE ON bm_image
BEGIN DELETE FROM bm_pair WHERE a=OLD.id OR b=OLD.id; END;";

const FINGERPRINTS: &str = "SELECT id,hash FROM bm_image WHERE scope=? AND version=?";
const LIBRARY_IDS: &str = "SELECT id FROM bm_image WHERE scope=? ORDER BY id DESC";
// Match the expression in bm_pair_queue exactly. All resolved decisions share
// a single chronological stream, with an optional filter for one decision.
const PENDING_COUNT: &str = "SELECT count(*) FROM bm_pair JOIN bm_image ON id=a
    WHERE scope=? AND (decision='pending')=1";
const LIBRARY_EDGES: &str = "SELECT a,b,decision FROM bm_pair JOIN bm_image ON id=a
    WHERE scope=? AND (decision='pending')=0 AND decision IN ('group','left','right')";
const PAIR_PAGE: &str = "SELECT a,b,distance,decision FROM bm_pair JOIN bm_image ON id=a
    WHERE scope=?1 AND (decision='pending')=?2 AND (?3='resolved' OR decision=?3)
    ORDER BY b DESC,distance,a LIMIT 13 OFFSET ?4";

pub(super) fn dispatch(
    engine: &LocalEngine,
    op: &str,
    p: &Value,
) -> std::result::Result<Value, PtiloError> {
    run(engine, op, p)
        .map(|data| json!({"ok":true,"data":data}))
        .map_err(|e| PtiloError::Internal {
            message: format!("bookmark similarity: {e}"),
        })
}
fn text<'a>(p: &'a Value, key: &str) -> Result<&'a str> {
    p[key]
        .as_str()
        .filter(|s| !s.trim().is_empty() && s.len() <= 512)
        .ok_or_else(|| format!("missing {key}").into())
}
fn run(engine: &LocalEngine, op: &str, p: &Value) -> Result<Value> {
    let scope = text(p, "scope")?;
    let _write = if matches!(op, "list" | "cached") {
        None
    } else {
        Some(WRITER.lock().unwrap_or_else(|e| e.into_inner()))
    };
    {
        let conn = engine.lock_conn()?;
        conn.execute_batch(SCHEMA)?;
        // Also covers a stale UI submitting a decision before the first list.
        placeholder::purge_legacy(&conn, scope)?;
    }
    if op == "index" {
        return index(engine, p, scope);
    }
    let conn = engine.lock_conn()?;
    match op {
        "cached" => cached(&conn, scope, p),
        "remove" => {
            let removed = conn.execute(
                "DELETE FROM bm_image WHERE scope=? AND source=? AND work=?",
                params![scope, text(p, "source")?, text(p, "work")?],
            )?;
            Ok(json!({"removed":removed}))
        }
        "list" => list(&conn, scope, p),
        "decide" => {
            let d = text(p, "decision")?;
            if !matches!(
                d,
                "pending" | "both" | "group" | "left" | "right" | "unrelated"
            ) {
                return Err("invalid decision".into());
            }
            let same_work: bool = conn
                .query_row(
                    "SELECT l.source=r.source AND l.work=r.work FROM bm_image l,bm_image r
                 WHERE l.id=? AND r.id=? AND l.scope=? AND r.scope=?",
                    params![p["a"].as_i64(), p["b"].as_i64(), scope, scope],
                    |r| r.get(0),
                )
                .optional()?
                .ok_or("pair no longer exists")?;
            // Old manual decisions remain reversible, but undo cannot requeue siblings.
            let changed = if same_work {
                if d != "pending" {
                    return Err("pages belong to the same work".into());
                }
                conn.execute(
                    "DELETE FROM bm_pair WHERE a=? AND b=? AND decision<>'pending'",
                    params![p["a"].as_i64(), p["b"].as_i64()],
                )?
            } else {
                conn.execute(
                    "UPDATE bm_pair SET decision=? WHERE a=? AND b=? AND
                EXISTS(SELECT 1 FROM bm_image WHERE id=a AND scope=?)
                AND EXISTS(SELECT 1 FROM bm_image WHERE id=b AND scope=?)",
                    params![d, p["a"].as_i64(), p["b"].as_i64(), scope, scope],
                )?
            };
            if changed == 0 {
                return Err("pair no longer exists".into());
            }
            Ok(json!({"decision":d}))
        }
        _ => Err("unknown operation".into()),
    }
}

// Scope and source already identify the site. Don't store a signed URL or
// invalidate an unchanged image when the CDN host or token rotates.
fn revision(path: &Value) -> Option<Vec<u8>> {
    use sha2::{Digest, Sha256};
    let path = path.as_str()?;
    (path.len() > 1).then(|| Sha256::digest(path.as_bytes()).to_vec())
}

// Pixiv originals and previews share the <work>_p<page> filename prefix.
// A repeated cover (even at another size) must not stand in for a later page.
fn wrong_page(source: &str, work: &str, page: usize, path: &Value) -> bool {
    if source != "pixiv" {
        return false;
    }
    let Some(file) = path.as_str().and_then(|p| p.rsplit('/').next()) else {
        return false;
    };
    let Some((id, suffix)) = file.split_once("_p") else {
        return false;
    };
    if id.is_empty() || !id.bytes().all(|c| c.is_ascii_digit()) {
        return false;
    }
    let number = suffix
        .split(|c: char| !c.is_ascii_digit())
        .next()
        .unwrap_or_default();
    !number.is_empty() && (id != work || number.parse::<usize>() != Ok(page))
}

fn cached(conn: &Connection, scope: &str, p: &Value) -> Result<Value> {
    let source = text(p, "source")?;
    let work = text(p, "work")?;
    let mut invalid = Vec::new();
    for (page, path) in p["paths"].as_array().into_iter().flatten().enumerate() {
        if wrong_page(source, work, page, path)
            || (source == "pixiv"
                && page > 0
                && path == &p["paths"][0]
                && revision(path).is_some()
                && !placeholder::path(source, path))
        {
            invalid.push(page);
        }
    }
    let skipped: Vec<_> = p["paths"]
        .as_array()
        .into_iter()
        .flatten()
        .enumerate()
        .filter_map(|(page, path)| placeholder::path(source, path).then_some(page))
        .collect();
    let mut stmt = conn.prepare(
        "SELECT page,digest FROM bm_image LEFT JOIN bm_image_revision ON image_id=id
         WHERE scope=? AND source=? AND work=? AND version=? AND length(hash)=32",
    )?;
    let mut rows = stmt.query(params![scope, source, text(p, "work")?, matcher::VERSION])?;
    let mut pages = vec![];
    while let Some(row) = rows.next()? {
        let page = usize::try_from(row.get::<_, i64>(0)?)?;
        if skipped.binary_search(&page).is_ok() || invalid.binary_search(&page).is_ok() {
            continue;
        }
        let stored = row.get::<_, Option<Vec<u8>>>(1)?;
        if let (Some(old), Some(new)) = (stored, revision(&p["paths"][page]))
            && old != new
        {
            continue;
        }
        pages.push(page);
    }
    Ok(json!({"pages":pages, "skippedPages":skipped, "invalidPages":invalid}))
}

fn save_revision(conn: &Connection, id: i64, p: &Value) -> Result<()> {
    if let Some(digest) = revision(&p["path"]) {
        conn.execute(
            "INSERT OR REPLACE INTO bm_image_revision(image_id,digest) VALUES(?,?)",
            params![id, digest],
        )?;
    }
    Ok(())
}

fn index(engine: &LocalEngine, p: &Value, scope: &str) -> Result<Value> {
    let source = text(p, "source")?;
    let work = text(p, "work")?;
    let page = p["page"]
        .as_u64()
        .filter(|n| *n < 100000)
        .ok_or("invalid page")? as i64;
    if placeholder::path(source, &p["path"]) {
        return Ok(json!({"matches":0, "skipped":"placeholder"}));
    }
    if wrong_page(source, work, page as usize, &p["path"]) {
        return Err("image does not belong to the requested work page".into());
    }
    let title = p["title"]
        .as_str()
        .unwrap_or_default()
        .chars()
        .take(512)
        .collect::<String>();
    let encoded = p["image"]
        .as_str()
        .filter(|s| s.len() <= 16 * 1024 * 1024)
        .ok_or("invalid image size")?;
    let (thumb, hash) = matcher::thumbnail(&STANDARD.decode(encoded)?)?;
    if placeholder::known(source, &hash, &thumb) {
        return Ok(json!({"matches":0, "skipped":"placeholder"}));
    }
    let mut pairs = vec![];
    let previous;
    {
        let conn = engine.lock_conn()?;
        previous = conn
            .query_row(
                "SELECT id FROM bm_image WHERE scope=? AND source=? AND work=? AND page=?",
                params![scope, source, work, page],
                |r| r.get::<_, i64>(0),
            )
            .optional()?;
        if let Some(id) = previous {
            if conn.execute(
                "UPDATE bm_image SET title=? WHERE id=? AND version=? AND thumb=? AND hash=?",
                params![title, id, matcher::VERSION, thumb, hash],
            )? == 1
            {
                save_revision(&conn, id, p)?;
                return Ok(json!({"id":id,"matches":0,"unchanged":true}));
            }
        }
        if matcher::valid(&hash) {
            // Use the identity index once, keeping the hot hash scan covering.
            let siblings = conn
                .prepare_cached("SELECT id FROM bm_image WHERE scope=? AND source=? AND work=?")?
                .query_map(params![scope, source, work], |row| row.get::<_, i64>(0))?
                .collect::<rusqlite::Result<HashSet<_>>>()?;
            let tolerance = matcher::tolerance();
            let mut stmt = conn.prepare(FINGERPRINTS)?;
            let mut rows = stmt.query(params![scope, matcher::VERSION])?;
            while let Some(row) = rows.next()? {
                let id: i64 = row.get(0)?;
                let old = row.get_ref(1)?.as_blob()?;
                if old.len() != hash.len() {
                    continue;
                }
                let distance: u32 = old
                    .iter()
                    .zip(&hash)
                    .map(|(a, b)| (a ^ b).count_ones())
                    .sum();
                if distance <= tolerance && !siblings.contains(&id) && matcher::valid(old) {
                    pairs.push((id, distance))
                }
            }
        }
    }
    let conn = engine.lock_conn()?;
    let tx = conn.unchecked_transaction()?;
    if let Some(id) = previous {
        tx.execute("DELETE FROM bm_image WHERE id=?", [id])?;
    }
    tx.execute("INSERT INTO bm_image(scope,source,work,page,title,version,hash,thumb) VALUES(?,?,?,?,?,?,?,?)",
        params![scope,source,work,page,title,matcher::VERSION,hash,thumb])?;
    let id = tx.last_insert_rowid();
    save_revision(&tx, id, p)?;
    for (old, distance) in &pairs {
        tx.execute(
            "INSERT INTO bm_pair(a,b,distance) VALUES(?,?,?)",
            params![old, id, distance],
        )?;
    }
    tx.commit()?;
    Ok(json!({"id":id,"matches":pairs.len()}))
}

fn image(conn: &Connection, id: i64) -> rusqlite::Result<Value> {
    conn.query_row("SELECT source,work,page,title,thumb FROM bm_image WHERE id=?",[id],|r|{
        let bytes:Vec<u8>=r.get(4)?;
        Ok(json!({"id":id,"source":r.get::<_,String>(0)?,"work":r.get::<_,String>(1)?,
            "page":r.get::<_,i64>(2)?,"title":r.get::<_,String>(3)?,"image":STANDARD.encode(bytes)}))
    })
}
// Only explicit group decisions are transitive. Keep their edges so
// undoing an edge or removing a page can split the group again.
fn library(conn: &Connection, scope: &str, offset: usize) -> Result<Vec<Value>> {
    use std::collections::{HashMap, HashSet};
    let mut links: HashMap<i64, Vec<i64>> = HashMap::new();
    let mut hidden = HashSet::new();
    let mut query = conn.prepare(LIBRARY_EDGES)?;
    let mut rows = query.query([scope])?;
    while let Some(row) = rows.next()? {
        let a: i64 = row.get(0)?;
        let b: i64 = row.get(1)?;
        match row.get::<_, String>(2)?.as_str() {
            "left" => {
                hidden.insert(b);
            }
            "right" => {
                hidden.insert(a);
            }
            _ => {
                links.entry(a).or_default().push(b);
                links.entry(b).or_default().push(a);
            }
        }
    }
    let mut ids = conn.prepare(LIBRARY_IDS)?;
    let mut seen = HashSet::new();
    let mut result = vec![];
    let mut skipped = 0;
    for row in ids.query_map([scope], |r| r.get::<_, i64>(0))? {
        let id = row?;
        if hidden.contains(&id) || !seen.insert(id) {
            continue;
        }
        let mut stack = vec![id];
        let mut members = vec![];
        while let Some(node) = stack.pop() {
            if !hidden.contains(&node) {
                members.push(node);
            }
            for &peer in links.get(&node).into_iter().flatten() {
                if seen.insert(peer) {
                    stack.push(peer);
                }
            }
        }
        if skipped < offset {
            skipped += 1;
            continue;
        }
        let mut item = image(conn, id)?;
        if members.len() > 1 {
            item["members"] = json!(members);
        }
        result.push(item);
        if result.len() == 13 {
            break;
        }
    }
    Ok(result)
}

fn list(conn: &Connection, scope: &str, p: &Value) -> Result<Value> {
    // Limit legacy cleanup to the active account's pending queue. Keep the
    // source images and all explicit decisions, even across app downgrades.
    conn.execute(
        "DELETE FROM bm_pair WHERE (a,b) IN (
            SELECT q.a,q.b FROM bm_pair q
            JOIN bm_image l ON l.id=q.a JOIN bm_image r ON r.id=q.b
            WHERE (q.decision='pending')=1 AND l.scope=?1 AND r.scope=?1
            AND l.source=r.source AND l.work=r.work
        )",
        [scope],
    )?;
    let mode = p["mode"].as_str().unwrap_or("pending");
    let offset = p["offset"].as_u64().unwrap_or(0).min(i64::MAX as u64) as i64;
    let mut items = vec![];
    let indexed: i64 = conn.query_row(
        "SELECT count(*) FROM bm_image WHERE scope=?",
        [scope],
        |r| r.get(0),
    )?;
    let pending: i64 = conn.query_row(PENDING_COUNT, [scope], |r| r.get(0))?;
    if mode == "members" {
        let ids = p["ids"].as_array().ok_or("missing version ids")?;
        for id in ids
            .iter()
            .skip(offset as usize)
            .take(13)
            .filter_map(Value::as_i64)
        {
            let owned: bool = conn.query_row(
                "SELECT EXISTS(SELECT 1 FROM bm_image WHERE scope=? AND id=?)",
                params![scope, id],
                |r| r.get(0),
            )?;
            if owned {
                items.push(image(conn, id)?);
            }
        }
    } else if mode == "library" {
        items = library(conn, scope, offset as usize)?;
    } else {
        let mut stmt = conn.prepare(PAIR_PAGE)?;
        let mut rows = stmt.query(params![scope, mode == "pending", mode, offset])?;
        while let Some(row) = rows.next()? {
            let a: i64 = row.get(0)?;
            let b: i64 = row.get(1)?;
            items.push(json!({"a":a,"b":b,"distance":row.get::<_,i64>(2)?,"decision":row.get::<_,String>(3)?,
                "left":image(conn,a)?,"right":image(conn,b)?}));
        }
    }
    let more = items.len() > 12;
    items.truncate(12);
    Ok(json!({"items":items,"hasNext":more,"indexed":indexed,"pending":pending}))
}
