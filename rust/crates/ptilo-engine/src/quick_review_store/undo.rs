//! A completion owns only its read deltas and the cursor into the retained
//! history. Never restore the entire account snapshot over unrelated activity.
use super::*;

pub(super) fn complete(state: &mut Map<String, Value>) -> usize {
    let Some(batch) = current_batch(state) else {
        return 0;
    };
    let id = batch["id"].clone();
    let mut before = Map::new();
    for work in batch_ids(batch) {
        let status = status_of(state, &work);
        if matches!(status, "unread" | "viewed") {
            before.insert(work.clone(), json!(status));
            set_status(state, &work, "read");
        }
    }
    let count = before.len();
    if count > 0 {
        push_undo(state, json!({"batchId": id, "previousStatuses": before}));
    }
    count
}

// An already-reviewed batch has no read deltas. Only record the navigation
// when completion actually advanced, never on an empty source or manual Next.
pub(super) fn record_advance(state: &mut Map<String, Value>, params: &Value) {
    if let Some(id) = params["undoFromBatchId"].as_str()
        && current_batch(state).is_some_and(|batch| batch["id"] != id)
    {
        push_undo(state, json!({"batchId": id, "previousStatuses": {}}));
    }
}

pub(super) fn prune(state: &mut Map<String, Value>) {
    let retained: std::collections::HashSet<_> = history(state)
        .iter()
        .filter_map(|b| b["id"].as_str().map(str::to_owned))
        .collect();
    if let Some(entries) = state.get_mut("undoStack").and_then(Value::as_array_mut) {
        entries.retain(|entry| {
            entry["batchId"]
                .as_str()
                .is_none_or(|id| retained.contains(id))
        });
    }
}

pub(super) fn restore(state: &mut Map<String, Value>, entry: &Value) -> bool {
    if let Some(id) = entry["batchId"].as_str() {
        let Some(index) = history(state).iter().position(|b| b["id"] == id) else {
            return false;
        };
        let Some(before) = entry["previousStatuses"].as_object() else {
            return false;
        };
        let works: std::collections::HashSet<_> =
            batch_ids(&history(state)[index]).into_iter().collect();
        if !before.iter().all(|(work, status)| {
            works.contains(work) && matches!(status.as_str(), Some("unread" | "viewed"))
        }) {
            return false;
        }
        for (work, status) in before {
            if status_of(state, work) == "read" {
                set_status(state, work, status.as_str().expect("checked status"));
            }
        }
        state.insert("batchHistoryIndex".into(), json!(index));
        return true;
    }
    // Existing single-item entries from both the engine and Flutter.
    if let Some(work) = entry.get("workId").and_then(candidate_id)
        && let Some(status) = entry["prev"].as_str()
        && STATES.contains(&status)
    {
        set_status(state, &work, status);
        return true;
    }
    false
}
