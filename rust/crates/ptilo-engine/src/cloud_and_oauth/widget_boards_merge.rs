//! Canonical per-board, per-item, and per-field three-way merge for `widgetBoards`.

use std::collections::{BTreeMap, BTreeSet};

use serde_json::{Map, Value, json};

use super::{SyncConflictPolicy, crdt_merge};
use crate::settings_compat::sanitize_widget_boards_value;

#[derive(Debug, Clone)]
pub(super) struct WidgetBoardsMergeResult {
    pub merged: Option<Value>,
    pub updated_at: i64,
    pub local_changed: usize,
    pub remote_changed: usize,
    pub conflicts_resolved: usize,
}

fn json_val_eq(a: Option<&Value>, b: Option<&Value>) -> bool {
    match (a, b) {
        (None, None) => true,
        (Some(Value::Number(na)), Some(Value::Number(nb))) => {
            na == nb
                || match (na.as_f64(), nb.as_f64()) {
                    (Some(fa), Some(fb)) => (fa - fb).abs() < 1e-6,
                    _ => false,
                }
        }
        (Some(x), Some(y)) => x == y,
        _ => false,
    }
}

/// Canonicalizes a `widgetBoards` JSON value into its inner `{ <boardId>: { ... } }` map.
/// Returns `None` if absent or empty.
pub(crate) fn canonical_widget_boards_map(val: Option<&Value>) -> Option<Map<String, Value>> {
    let raw = val?;
    let sanitized = sanitize_widget_boards_value(raw);
    let inner = sanitized.get("widgetBoards").and_then(Value::as_object)?;
    if inner.is_empty() {
        None
    } else {
        Some(inner.clone())
    }
}

fn wrap_boards(map: Map<String, Value>) -> Value {
    json!({ "widgetBoards": Value::Object(map) })
}

fn extract_items(board: Option<&Value>) -> (Vec<String>, BTreeMap<String, Map<String, Value>>) {
    let mut order = Vec::new();
    let mut map = BTreeMap::new();
    let Some(items) = board.and_then(|b| b.get("items")).and_then(Value::as_array) else {
        return (order, map);
    };
    for item in items {
        let Some(obj) = item.as_object() else {
            continue;
        };
        let id = obj.get("id").and_then(Value::as_str).unwrap_or("").trim();
        if id.is_empty() || map.contains_key(id) {
            continue;
        }
        order.push(id.to_string());
        map.insert(id.to_string(), obj.clone());
    }
    (order, map)
}

fn merge_item_objects(
    base: Option<&Map<String, Value>>,
    local: &Map<String, Value>,
    remote: &Map<String, Value>,
    local_ts: i64,
    remote_ts: i64,
) -> (Map<String, Value>, usize, usize, usize) {
    let mut keys = BTreeSet::new();
    if let Some(b) = base {
        keys.extend(b.keys().cloned());
    }
    keys.extend(local.keys().cloned());
    keys.extend(remote.keys().cloned());

    let mut out = Map::new();
    let mut lc = 0usize;
    let mut rc = 0usize;
    let mut conflicts = 0usize;

    for key in keys {
        let bv = base.and_then(|m| m.get(&key));
        let lv = local.get(&key);
        let rv = remote.get(&key);

        if json_val_eq(lv, rv) {
            if let Some(v) = lv {
                out.insert(key, v.clone());
            }
            continue;
        }
        if json_val_eq(lv, bv) {
            // Only remote changed (or deleted, e.g. cleared `customHeightDp`) this field.
            rc += 1;
            if let Some(v) = rv {
                out.insert(key, v.clone());
            }
            continue;
        }
        if json_val_eq(rv, bv) {
            // Only local changed (or deleted, e.g. cleared `customHeightDp`) this field.
            lc += 1;
            if let Some(v) = lv {
                out.insert(key, v.clone());
            }
            continue;
        }

        // True per-field conflict: resolve with LWW (local wins ties).
        conflicts += 1;
        match (lv, rv) {
            (Some(l_val), Some(r_val)) => {
                let (win, _win_ts, chose_remote) =
                    crdt_merge::merge_lww_value(l_val, local_ts, r_val, remote_ts);
                if chose_remote {
                    rc += 1;
                } else {
                    lc += 1;
                }
                out.insert(key, win);
            }
            (Some(l_val), None) => {
                if remote_ts > local_ts {
                    rc += 1;
                } else {
                    lc += 1;
                    out.insert(key, l_val.clone());
                }
            }
            (None, Some(r_val)) => {
                if remote_ts > local_ts {
                    rc += 1;
                    out.insert(key, r_val.clone());
                } else {
                    lc += 1;
                }
            }
            (None, None) => {}
        }
    }

    (out, lc, rc, conflicts)
}

fn merge_single_board(
    base: Option<&Value>,
    local: &Value,
    remote: &Value,
    local_ts: i64,
    remote_ts: i64,
) -> (Value, usize, usize, usize) {
    let (Some(lo), Some(ro)) = (local.as_object(), remote.as_object()) else {
        let (win, _, chose_remote) =
            crdt_merge::merge_lww_value(local, local_ts, remote, remote_ts);
        return if chose_remote {
            (win, 0, 1, 1)
        } else {
            (win, 1, 0, 1)
        };
    };
    let bo = base.and_then(Value::as_object);

    let mut out = Map::new();
    let mut lc = 0usize;
    let mut rc = 0usize;
    let mut conflicts = 0usize;

    // 1. Merge non-`items` board metadata keys via 3-way merge.
    let mut meta_keys = BTreeSet::new();
    if let Some(b) = bo {
        meta_keys.extend(b.keys().filter(|k| k.as_str() != "items").cloned());
    }
    meta_keys.extend(lo.keys().filter(|k| k.as_str() != "items").cloned());
    meta_keys.extend(ro.keys().filter(|k| k.as_str() != "items").cloned());

    for key in meta_keys {
        let bv = bo.and_then(|m| m.get(&key));
        let lv = lo.get(&key);
        let rv = ro.get(&key);
        if json_val_eq(lv, rv) {
            if let Some(v) = lv {
                out.insert(key, v.clone());
            }
        } else if json_val_eq(lv, bv) {
            rc += 1;
            if let Some(v) = rv {
                out.insert(key, v.clone());
            }
        } else if json_val_eq(rv, bv) {
            lc += 1;
            if let Some(v) = lv {
                out.insert(key, v.clone());
            }
        } else {
            conflicts += 1;
            match (lv, rv) {
                (Some(l_val), Some(r_val)) => {
                    let (win, _, chose_remote) =
                        crdt_merge::merge_lww_value(l_val, local_ts, r_val, remote_ts);
                    if chose_remote {
                        rc += 1;
                    } else {
                        lc += 1;
                    }
                    out.insert(key, win);
                }
                (Some(l_val), None) => {
                    if remote_ts > local_ts {
                        rc += 1;
                    } else {
                        lc += 1;
                        out.insert(key, l_val.clone());
                    }
                }
                (None, Some(r_val)) => {
                    if remote_ts > local_ts {
                        rc += 1;
                        out.insert(key, r_val.clone());
                    } else {
                        lc += 1;
                    }
                }
                (None, None) => {}
            }
        }
    }

    // 2. Per-item, per-field 3-way merge for `items`.
    let (base_order, base_items) = extract_items(base);
    let (local_order, local_items) = extract_items(Some(local));
    let (remote_order, remote_items) = extract_items(Some(remote));

    let mut all_ids = BTreeSet::new();
    all_ids.extend(local_items.keys().cloned());
    all_ids.extend(remote_items.keys().cloned());

    let mut merged_items: BTreeMap<String, Value> = BTreeMap::new();
    for id in all_ids {
        let bi = base_items.get(&id);
        let li = local_items.get(&id);
        let ri = remote_items.get(&id);
        match (li, ri) {
            (Some(l), Some(r)) if l == r => {
                merged_items.insert(id, Value::Object(l.clone()));
            }
            (Some(l), Some(r)) => {
                if bi == Some(l) {
                    rc += 1;
                    merged_items.insert(id, Value::Object(r.clone()));
                } else if bi == Some(r) {
                    lc += 1;
                    merged_items.insert(id, Value::Object(l.clone()));
                } else {
                    let (item_obj, ilc, irc, iconf) =
                        merge_item_objects(bi, l, r, local_ts, remote_ts);
                    lc += ilc;
                    rc += irc;
                    conflicts += iconf;
                    merged_items.insert(id, Value::Object(item_obj));
                }
            }
            (Some(l), None) => {
                if bi == Some(l) {
                    // Deleted remotely while unchanged locally.
                    rc += 1;
                } else {
                    lc += 1;
                    merged_items.insert(id, Value::Object(l.clone()));
                }
            }
            (None, Some(r)) => {
                if bi == Some(r) {
                    // Deleted locally while unchanged remotely.
                    lc += 1;
                } else {
                    rc += 1;
                    merged_items.insert(id, Value::Object(r.clone()));
                }
            }
            (None, None) => {}
        }
    }

    // 3. Preserve item order cleanly using 3-way order comparison.
    let (primary_order, secondary_order) = if local_order == remote_order {
        (&local_order, &remote_order)
    } else if local_order == base_order {
        rc += usize::from(rc == 0);
        (&remote_order, &local_order)
    } else if remote_order == base_order {
        lc += usize::from(lc == 0);
        (&local_order, &remote_order)
    } else if remote_ts > local_ts {
        (&remote_order, &local_order)
    } else {
        (&local_order, &remote_order)
    };

    let mut ordered_items = Vec::with_capacity(merged_items.len());
    let mut emitted = BTreeSet::new();
    for id in primary_order.iter().chain(secondary_order.iter()) {
        if emitted.insert(id.clone())
            && let Some(item) = merged_items.get(id)
        {
            ordered_items.push(item.clone());
        }
    }
    for (id, item) in &merged_items {
        if emitted.insert(id.clone()) {
            ordered_items.push(item.clone());
        }
    }
    if lo.contains_key("items") || ro.contains_key("items") || !ordered_items.is_empty() {
        out.insert("items".into(), Value::Array(ordered_items));
    }

    (Value::Object(out), lc, rc, conflicts)
}

/// Merges `widgetBoards` across `base`, `local`, and `remote` using canonicalized
/// per-board, per-item, and per-field three-way merge.
pub(super) fn merge_widget_boards_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    local_wb_ts: i64,
    remote_wb_ts: i64,
    explicit_max_ts: i64,
    policy: SyncConflictPolicy,
) -> WidgetBoardsMergeResult {
    let base_map = canonical_widget_boards_map(base);
    let local_map = canonical_widget_boards_map(local);
    let remote_map = canonical_widget_boards_map(remote);

    if local_map == remote_map {
        return WidgetBoardsMergeResult {
            merged: local_map.map(wrap_boards).or_else(|| local.cloned()),
            updated_at: explicit_max_ts,
            local_changed: 0,
            remote_changed: 0,
            conflicts_resolved: 0,
        };
    }

    match policy {
        SyncConflictPolicy::PreferLocal => WidgetBoardsMergeResult {
            merged: local_map.map(wrap_boards).or_else(|| local.cloned()),
            updated_at: local_wb_ts,
            local_changed: 1,
            remote_changed: 0,
            conflicts_resolved: 1,
        },
        SyncConflictPolicy::PreferRemote => WidgetBoardsMergeResult {
            merged: remote_map.map(wrap_boards).or_else(|| remote.cloned()),
            updated_at: remote_wb_ts,
            local_changed: 0,
            remote_changed: 1,
            conflicts_resolved: 1,
        },
        SyncConflictPolicy::MergeThreeWay => {
            // Anti-clobber guard: an empty/missing remote `widgetBoards` (e.g. legacy client
            // or a peer with widget layout sync disabled) must never wipe populated local boards.
            if remote_map.is_none() && local_map.is_some() {
                return WidgetBoardsMergeResult {
                    merged: local_map.map(wrap_boards),
                    updated_at: local_wb_ts,
                    local_changed: 1,
                    remote_changed: 0,
                    conflicts_resolved: 0,
                };
            }
            if local_map == base_map {
                return WidgetBoardsMergeResult {
                    merged: remote_map.map(wrap_boards).or_else(|| remote.cloned()),
                    updated_at: remote_wb_ts,
                    local_changed: 0,
                    remote_changed: 1,
                    conflicts_resolved: 0,
                };
            }
            if remote_map == base_map {
                return WidgetBoardsMergeResult {
                    merged: local_map.map(wrap_boards).or_else(|| local.cloned()),
                    updated_at: local_wb_ts,
                    local_changed: 1,
                    remote_changed: 0,
                    conflicts_resolved: 0,
                };
            }

            let bm = base_map.as_ref();
            let lm = local_map.as_ref();
            let rm = remote_map.as_ref();

            let mut board_ids = BTreeSet::new();
            if let Some(m) = lm {
                board_ids.extend(m.keys().cloned());
            }
            if let Some(m) = rm {
                board_ids.extend(m.keys().cloned());
            }

            let mut out = Map::new();
            let mut lc = 0usize;
            let mut rc = 0usize;
            let mut conflicts = 0usize;

            for board_id in board_ids {
                let bb = bm.and_then(|m| m.get(&board_id));
                let lb = lm.and_then(|m| m.get(&board_id));
                let rb = rm.and_then(|m| m.get(&board_id));

                match (lb, rb) {
                    (Some(l), Some(r)) if l == r => {
                        out.insert(board_id, l.clone());
                    }
                    (Some(l), Some(r)) => {
                        if bb == Some(l) {
                            rc += 1;
                            out.insert(board_id, r.clone());
                        } else if bb == Some(r) {
                            lc += 1;
                            out.insert(board_id, l.clone());
                        } else {
                            let (merged_board, blc, brc, bconf) =
                                merge_single_board(bb, l, r, local_wb_ts, remote_wb_ts);
                            lc += blc;
                            rc += brc;
                            conflicts += bconf;
                            out.insert(board_id, merged_board);
                        }
                    }
                    (Some(l), None) => {
                        if bb == Some(l) {
                            rc += 1;
                        } else {
                            lc += 1;
                            out.insert(board_id, l.clone());
                        }
                    }
                    (None, Some(r)) => {
                        if bb == Some(r) {
                            lc += 1;
                        } else {
                            rc += 1;
                            out.insert(board_id, r.clone());
                        }
                    }
                    (None, None) => {}
                }
            }

            let merged_val = if out.is_empty() {
                None
            } else {
                Some(sanitize_widget_boards_value(&wrap_boards(out)))
            };
            let merged_ts = if lc > 0 || rc > 0 {
                local_wb_ts.max(remote_wb_ts)
            } else {
                explicit_max_ts
            };
            WidgetBoardsMergeResult {
                merged: merged_val,
                updated_at: merged_ts,
                local_changed: lc,
                remote_changed: rc,
                conflicts_resolved: conflicts,
            }
        }
    }
}
