//! Explicit, read-only-source migration of CMP Review marks and Room behavior events.

use std::{
    collections::{BTreeMap, BTreeSet},
    path::Path,
    time::{Duration, SystemTime, UNIX_EPOCH},
};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OpenFlags, TransactionBehavior};
use serde_json::{Value, json};

use super::{load_state, save_state, sql_err};

mod room_history;

#[derive(Default)]
struct Evidence {
    read_at: Option<i64>,
    pages: BTreeMap<u64, i64>,
    cleared_at: Option<i64>,
    skipped: bool,
}

type Accounts = BTreeMap<i64, BTreeMap<(bool, i64), Evidence>>;

fn input_error(message: String) -> PtiloError {
    PtiloError::InvalidArgument { message }
}

fn read_room(path: &Path, accounts: &mut Accounts) -> Result<(), PtiloError> {
    let conn =
        Connection::open_with_flags(path, OpenFlags::SQLITE_OPEN_READ_ONLY).map_err(sql_err)?;
    conn.busy_timeout(Duration::from_secs(5)).map_err(sql_err)?;
    let mut stmt = conn.prepare(
        "SELECT accountId, workId, workType, eventType, MAX(occurredAt)
         FROM ptilo_behavior_events WHERE workId > 0 AND accountId >= 0
           AND ((eventType = 'RECALL_READ' AND workType IN ('artwork','illust','manga','ugoira','novel'))
             OR (eventType = 'WORK_VIEW' AND workType IN ('artwork','illust','manga','ugoira')))
         GROUP BY accountId, workId, workType, eventType;",
    ).map_err(|err| input_error(format!("Cannot read Room behavior events in {}: {err}", path.display())))?;
    let mut rows = stmt.query([]).map_err(sql_err)?;
    while let Some(r) = rows.next().map_err(sql_err)? {
        let aid = r.get::<_, i64>(0).map_err(sql_err)?;
        let wid = r.get::<_, i64>(1).map_err(sql_err)?;
        let novel = r.get::<_, String>(2).map_err(sql_err)? == "novel";
        let event: String = r.get(3).map_err(sql_err)?;
        let at = r.get::<_, i64>(4).map_err(sql_err)?;
        let mark = accounts
            .entry(aid)
            .or_default()
            .entry((novel, wid))
            .or_default();
        if event == "RECALL_READ" {
            mark.read_at = mark.read_at.max(Some(at));
        } else {
            // CMP also imports historical WORK_VIEW as cover-page evidence, not a read decision.
            record_page(mark, 0, at);
        }
    }
    Ok(())
}

fn record_page(mark: &mut Evidence, page: u64, at: i64) {
    let previous = mark.pages.entry(page).or_insert(at);
    *previous = (*previous).max(at);
}

fn read_snapshot(path: &Path, accounts: &mut Accounts) -> Result<(), PtiloError> {
    let paths = if path.is_dir() {
        vec![path.join("state.json"), path.join("state.json.bak")]
    } else {
        vec![path.to_owned()]
    };
    let snapshot = paths
        .iter()
        .find_map(|p| {
            let v: Value = serde_json::from_slice(&std::fs::read(p).ok()?).ok()?;
            v.get("accounts")?.as_object()?;
            Some(v)
        })
        .ok_or_else(|| {
            input_error(format!(
                "No valid CMP Quick Review snapshot at {}",
                path.display()
            ))
        })?;
    for (account, state) in snapshot["accounts"]
        .as_object()
        .expect("validated accounts")
    {
        let aid = if account.eq_ignore_ascii_case("guest") {
            0
        } else {
            let Ok(id) = account.parse::<i64>() else {
                continue;
            };
            if id < 0 {
                continue;
            }
            id
        };
        let marks = accounts.entry(aid).or_default();
        let cleared = state["sync"]["marksCleared"]["tick"]
            .as_i64()
            .filter(|tick| *tick > 0);
        if let Some(at) = cleared {
            for mark in marks.values_mut() {
                mark.cleared_at = mark.cleared_at.max(Some(at));
            }
        }
        for (novel, key) in [(false, "works"), (true, "novels")] {
            for item in state[key].as_array().into_iter().flatten() {
                let Some(wid) = item["workId"].as_i64().filter(|id| *id > 0) else {
                    continue;
                };
                let mark = marks.entry((novel, wid)).or_default();
                let status = item["status"].as_str().unwrap_or("");
                let at = item["updatedAt"]
                    .as_i64()
                    .unwrap_or(0)
                    .max(item["version"]["tick"].as_i64().unwrap_or(0));
                mark.cleared_at = mark.cleared_at.max(cleared).max(
                    item["clearedStamp"]["tick"]
                        .as_i64()
                        .filter(|tick| *tick > 0),
                );
                if status.eq_ignore_ascii_case("skipped") {
                    mark.skipped = true;
                }
                if status.eq_ignore_ascii_case("unread") && item["clearedStamp"].is_object() {
                    mark.skipped = true;
                }
                if status.eq_ignore_ascii_case("read") {
                    mark.read_at = mark.read_at.max(Some(at));
                }
                let mut pages = item["seenPages"]
                    .as_array()
                    .into_iter()
                    .flatten()
                    .filter_map(Value::as_u64)
                    .peekable();
                if pages.peek().is_none() && status.eq_ignore_ascii_case("viewed") {
                    record_page(mark, 0, at);
                }
                for page in pages {
                    record_page(mark, page, at);
                }
            }
        }
    }
    Ok(())
}

/// This opens the selected Rust database directly, so dry-run cannot trigger unrelated auto-imports.
pub fn import_read_marks(
    target: &Path,
    room: Option<&Path>,
    snapshot: Option<&Path>,
    dry_run: bool,
    with_history: bool,
) -> Result<Value, PtiloError> {
    let mut accounts = Accounts::new();
    if room.is_none() && snapshot.is_none() {
        return Err(input_error(
            "Supply a Room database or a CMP Quick Review snapshot".into(),
        ));
    }
    let history = if with_history {
        let room =
            room.ok_or_else(|| input_error("--with-history requires a Room database".into()))?;
        room_history::read(room)?
    } else {
        Vec::new()
    };
    if let Some(path) = room {
        read_room(path, &mut accounts)?;
    }
    if let Some(path) = snapshot {
        read_snapshot(path, &mut accounts)?;
    }
    let flags = if dry_run {
        OpenFlags::SQLITE_OPEN_READ_ONLY
    } else {
        OpenFlags::SQLITE_OPEN_READ_WRITE
    };
    let mut conn = Connection::open_with_flags(target, flags).map_err(sql_err)?;
    conn.busy_timeout(Duration::from_secs(5)).map_err(sql_err)?;
    let tx = conn
        .transaction_with_behavior(if dry_run {
            TransactionBehavior::Deferred
        } else {
            TransactionBehavior::Immediate
        })
        .map_err(sql_err)?;
    let now = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_millis() as i64;
    let mut report = Vec::new();
    for (aid, marks) in accounts {
        let mut state = load_state(&tx, aid)?;
        let mut read = [0usize; 2];
        let mut pages_added = [0usize; 2];
        for ((novel, work_id), mark) in marks {
            let id = work_id.to_string();
            let i = usize::from(novel);
            let status_key = if novel { "novelStatuses" } else { "statuses" };
            let pages_key = if novel { "novelSeenPages" } else { "seenPages" };
            let existing = state[status_key][&id]
                .as_str()
                .unwrap_or("unread")
                .to_owned();
            // Skip decisions and local explicit resets are deliberate. Never undo them on re-import.
            if mark.skipped
                || existing == "skipped"
                || state
                    .get("resetTombstones")
                    .and_then(|v| v.get(&id))
                    .is_some()
                || (!novel && state["ignoreBookmarkRead"][&id].as_bool() == Some(true))
                || (novel && state["novelIgnoreBookmarkRead"][&id].as_bool() == Some(true))
            {
                continue;
            }
            let cutoff = mark
                .cleared_at
                .max(state.get("resetWatermarkMs").and_then(Value::as_i64));
            let valid = |at| cutoff.is_none_or(|threshold| at > threshold);
            if existing != "read" && mark.read_at.is_some_and(valid) {
                state.get_mut(status_key).unwrap()[&id] = json!("read");
                read[i] += 1;
            }
            let mut pages: BTreeSet<_> = state[pages_key][&id]
                .as_array()
                .into_iter()
                .flatten()
                .filter_map(Value::as_u64)
                .collect();
            let before = pages.len();
            pages.extend(
                mark.pages
                    .into_iter()
                    .filter_map(|(page, at)| valid(at).then_some(page)),
            );
            if pages.len() > before {
                pages_added[i] += pages.len() - before;
                state.get_mut(pages_key).unwrap()[&id] = json!(pages);
                if state[status_key][&id]
                    .as_str()
                    .is_none_or(|s| s == "unread")
                {
                    state.get_mut(status_key).unwrap()[&id] = json!("viewed");
                }
            }
        }
        if !dry_run && (read.iter().sum::<usize>() + pages_added.iter().sum::<usize>() > 0) {
            save_state(&tx, aid, &state, now)?;
        }
        report.push(json!({ "accountId": aid, "illustrationsMarkedRead": read[0], "novelsMarkedRead": read[1],
            "illustrationPagesAdded": pages_added[0], "novelPagesAdded": pages_added[1] }));
    }
    let history_added = room_history::merge(&tx, history, dry_run)?;
    tx.commit().map_err(sql_err)?;
    Ok(
        json!({ "dryRun": dry_run, "dbPath": target, "roomDbPath": room, "snapshotPath": snapshot, "browseHistoryAdded": history_added, "accounts": report }),
    )
}

#[cfg(test)]
mod tests;
