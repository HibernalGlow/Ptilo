use super::*;

fn parse_illust_work_id(work_key: &str) -> Option<i64> {
    let trimmed = work_key.trim();
    let rest = trimmed
        .strip_prefix("illust:")
        .or_else(|| trimmed.strip_prefix("manga:"))?;
    rest.trim().parse::<i64>().ok().filter(|id| *id > 0)
}

pub(super) fn cmp_comic_archive_to_reader_archive(val: &Value) -> Option<Value> {
    let obj = val.as_object()?;
    let mut progress = Vec::new();
    if let Some(p_arr) = obj.get("p").and_then(Value::as_array) {
        for entry in p_arr {
            let Some(illust_id) = entry.get("i").and_then(Value::as_i64).filter(|id| *id > 0)
            else {
                continue;
            };
            let p_obj = entry.get("p").and_then(Value::as_object);
            let pos = p_obj
                .and_then(|m| m.get("p").or_else(|| m.get("page")))
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let total = p_obj
                .and_then(|m| m.get("t").or_else(|| m.get("total")))
                .and_then(Value::as_i64)
                .unwrap_or(0);
            let updated_at = p_obj
                .and_then(|m| m.get("u").or_else(|| m.get("updatedAt")))
                .and_then(Value::as_i64)
                .or_else(|| {
                    entry
                        .get("v")
                        .and_then(|v| v.get("t"))
                        .and_then(Value::as_i64)
                })
                .unwrap_or(0);
            progress.push(json!({
                "accountId": 0,
                "workKey": format!("illust:{illust_id}"),
                "workType": "manga",
                "position": pos,
                "total": total,
                "chapterIndex": 0,
                "scrollRatio": 0.0,
                "updatedAt": updated_at,
            }));
        }
    }
    let mut bookmarks = Vec::new();
    if let Some(b_arr) = obj.get("b").and_then(Value::as_array) {
        for entry in b_arr {
            let Some(entry_illust_id) = entry.get("i").and_then(Value::as_i64).filter(|id| *id > 0)
            else {
                continue;
            };
            let Some(items) = entry.get("b").and_then(Value::as_array) else {
                continue;
            };
            for bm in items {
                let illust_id = bm
                    .get("i")
                    .and_then(Value::as_i64)
                    .filter(|id| *id > 0)
                    .unwrap_or(entry_illust_id);
                let bid = bm.get("id").and_then(Value::as_str).unwrap_or("").trim();
                if bid.is_empty() {
                    continue;
                }
                let pos = bm.get("p").and_then(Value::as_i64).unwrap_or(0);
                let excerpt = bm.get("n").and_then(Value::as_str).unwrap_or("");
                let created_at = bm.get("c").and_then(Value::as_i64).unwrap_or(0);
                bookmarks.push(json!({
                    "accountId": 0,
                    "workKey": format!("illust:{illust_id}"),
                    "bookmarkId": bid,
                    "label": format!("P{}", pos + 1),
                    "position": pos,
                    "excerpt": excerpt,
                    "createdAt": created_at,
                }));
            }
        }
    }
    if progress.is_empty() && bookmarks.is_empty() {
        return None;
    }
    Some(json!({ "progress": progress, "bookmarks": bookmarks }))
}

pub(super) fn reader_archive_to_cmp_comic_archive(val: &Value) -> Option<Value> {
    let obj = val.as_object()?;
    let mut p_by_id: BTreeMap<i64, Value> = BTreeMap::new();
    if let Some(arr) = obj.get("progress").and_then(Value::as_array) {
        for item in arr {
            let Some(wk) = item.get("workKey").and_then(Value::as_str) else {
                continue;
            };
            let Some(illust_id) = parse_illust_work_id(wk) else {
                continue;
            };
            let pos = item.get("position").and_then(Value::as_i64).unwrap_or(0);
            let total = item.get("total").and_then(Value::as_i64).unwrap_or(0);
            let updated_at = item.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
            let prev_ts = p_by_id
                .get(&illust_id)
                .and_then(|v| v.get("p").and_then(|p| p.get("u")).and_then(Value::as_i64))
                .unwrap_or(-1);
            if updated_at >= prev_ts {
                p_by_id.insert(
                    illust_id,
                    json!({
                        "i": illust_id,
                        "p": { "p": pos, "t": total, "u": updated_at },
                        "v": { "t": updated_at },
                    }),
                );
            }
        }
    }
    let mut b_by_id: BTreeMap<i64, Vec<Value>> = BTreeMap::new();
    if let Some(arr) = obj.get("bookmarks").and_then(Value::as_array) {
        for item in arr {
            let Some(wk) = item.get("workKey").and_then(Value::as_str) else {
                continue;
            };
            let Some(illust_id) = parse_illust_work_id(wk) else {
                continue;
            };
            let bid = item
                .get("bookmarkId")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim();
            if bid.is_empty() {
                continue;
            }
            let pos = item.get("position").and_then(Value::as_i64).unwrap_or(0);
            let excerpt = item.get("excerpt").and_then(Value::as_str).unwrap_or("");
            let created_at = item.get("createdAt").and_then(Value::as_i64).unwrap_or(0);
            b_by_id.entry(illust_id).or_default().push(json!({
                "id": bid,
                "i": illust_id,
                "p": pos,
                "t": "",
                "u": "",
                "n": excerpt,
                "c": created_at,
            }));
        }
    }
    if p_by_id.is_empty() && b_by_id.is_empty() {
        return None;
    }
    let p_vec: Vec<Value> = p_by_id.into_values().collect();
    let b_vec: Vec<Value> = b_by_id
        .into_iter()
        .map(|(illust_id, list)| {
            let max_c = list
                .iter()
                .filter_map(|v| v.get("c").and_then(Value::as_i64))
                .max()
                .unwrap_or(0);
            json!({
                "i": illust_id,
                "b": list,
                "v": { "t": max_c },
            })
        })
        .collect();
    Some(json!({ "p": p_vec, "b": b_vec }))
}

pub(super) fn merge_workspaces_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    match (local, remote) {
        (Some(l), None) => (Some(l.clone()), 1, 0, 0),
        (None, Some(r)) => (Some(r.clone()), 0, 1, 0),
        (None, None) => (None, 0, 0, 0),
        (Some(l), Some(r)) => {
            if Some(l) == base {
                return (Some(r.clone()), 0, 1, 0);
            }
            if Some(r) == base {
                return (Some(l.clone()), 1, 0, 0);
            }
            let get_arr = |src: Option<&Value>| -> Option<Value> {
                src?.get("workspaces")
                    .and_then(Value::as_array)
                    .map(|a| Value::Array(a.clone()))
            };
            let (workspaces, lc, rc, c) = item_key_merge_arrays(
                get_arr(base).as_ref(),
                get_arr(Some(l)).as_ref(),
                get_arr(Some(r)).as_ref(),
                |v| v.get("id").and_then(Value::as_str).map(ToOwned::to_owned),
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let max_ts = |src: &Value| -> i64 {
                src.get("workspaces")
                    .and_then(Value::as_array)
                    .map(|a| {
                        a.iter()
                            .filter_map(|w| w.get("updatedAt").and_then(Value::as_i64))
                            .max()
                            .unwrap_or(0)
                    })
                    .unwrap_or(0)
            };
            let l_ts = max_ts(l);
            let r_ts = max_ts(r);
            let pick_remote_active = if r_ts != l_ts {
                r_ts > l_ts
            } else {
                remote_preferred
            };
            let active = if pick_remote_active {
                r.get("activeWorkspaceId")
                    .or_else(|| l.get("activeWorkspaceId"))
            } else {
                l.get("activeWorkspaceId")
                    .or_else(|| r.get("activeWorkspaceId"))
            }
            .cloned()
            .unwrap_or(Value::Null);
            (
                Some(json!({ "activeWorkspaceId": active, "workspaces": workspaces })),
                lc,
                rc,
                c,
            )
        }
    }
}

pub(super) fn merge_feed_progress_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
        src?.get(field)
            .and_then(Value::as_array)
            .map(|a| Value::Array(a.clone()))
    };
    let cp_key = |v: &Value| -> Option<String> {
        let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let sk = v.get("streamKey").and_then(Value::as_str)?.trim();
        if sk.is_empty() {
            return None;
        }
        Some(format!("{aid}:{sk}"))
    };
    let (mut checkpoints, lc1, rc1, c1) = item_key_merge_arrays(
        get_arr(base, "checkpoints").as_ref(),
        get_arr(local, "checkpoints").as_ref(),
        get_arr(remote, "checkpoints").as_ref(),
        cp_key,
        |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    let (tombstones, lc2, rc2, c2) = item_key_merge_arrays(
        get_arr(base, "tombstones").as_ref(),
        get_arr(local, "tombstones").as_ref(),
        get_arr(remote, "tombstones").as_ref(),
        cp_key,
        |v| v.get("deletedAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    let tb_map: HashMap<String, i64> = tombstones
        .iter()
        .filter_map(|t| {
            Some((
                cp_key(t)?,
                t.get("deletedAt").and_then(Value::as_i64).unwrap_or(0),
            ))
        })
        .collect();
    checkpoints.retain(|cp| {
        let Some(k) = cp_key(cp) else {
            return false;
        };
        let upd = cp.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
        tb_map.get(&k).is_none_or(|del| upd > *del)
    });
    (
        Some(json!({ "checkpoints": checkpoints, "tombstones": tombstones })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

/// 本机收藏状态按 `(accountId, illustId)` / blob `key` 做 LWW 并集合并。
/// 墓碑（`bookmarked = false` / `value = "0"`）是显式记录，参与比较；
/// 某一端缺少键只表示该端还没有这条状态，SHALL NOT 视为删除，
/// 否则设备间状态条数不同时会互相清空。
pub(super) fn merge_bookmark_states_three_way(
    _base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let merge_records = |field: &str,
                         key_fn: &dyn Fn(&Value) -> Option<String>|
     -> (Vec<Value>, usize, usize, usize) {
        let to_map = |src: Option<&Value>| -> BTreeMap<String, Value> {
            let mut map = BTreeMap::new();
            if let Some(rows) = src.and_then(|v| v.get(field)).and_then(Value::as_array) {
                for row in rows {
                    if let Some(key) = key_fn(row) {
                        map.insert(key, row.clone());
                    }
                }
            }
            map
        };
        let lm = to_map(local);
        let rm = to_map(remote);
        let mut keys = BTreeSet::new();
        keys.extend(lm.keys().cloned());
        keys.extend(rm.keys().cloned());
        let mut out = Vec::new();
        let (mut lc, mut rc, mut conflicts) = (0usize, 0usize, 0usize);
        for key in keys {
            match (lm.get(&key), rm.get(&key)) {
                (Some(l), Some(r)) if l == r => out.push(l.clone()),
                (Some(l), Some(r)) => {
                    let ls = l.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    let rs = r.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    let choose_remote = if rs != ls { rs > ls } else { remote_preferred };
                    if rs == ls {
                        conflicts += 1;
                    }
                    if choose_remote {
                        rc += 1;
                        out.push(r.clone());
                    } else {
                        lc += 1;
                        out.push(l.clone());
                    }
                }
                (Some(l), None) => {
                    lc += 1;
                    out.push(l.clone());
                }
                (None, Some(r)) => {
                    rc += 1;
                    out.push(r.clone());
                }
                (None, None) => {}
            }
        }
        (out, lc, rc, conflicts)
    };

    let (states, lc1, rc1, c1) = merge_records("states", &|v| {
        let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let iid = v.get("illustId").and_then(Value::as_i64)?;
        Some(format!("{aid}:{iid}"))
    });
    let (blobs, lc2, rc2, c2) = merge_records("blobs", &|v| {
        v.get("key")
            .and_then(Value::as_str)
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty())
    });

    (
        Some(json!({ "states": states, "blobs": blobs })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

pub(super) fn merge_tag_dictionary_user_three_way(
    _base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let merge_rows = |field: &str,
                      key_fn: &dyn Fn(&Value) -> Option<String>|
     -> (Vec<Value>, usize, usize, usize) {
        let to_map = |src: Option<&Value>| -> BTreeMap<String, Value> {
            let mut map = BTreeMap::new();
            if let Some(rows) = src.and_then(|v| v.get(field)).and_then(Value::as_array) {
                for row in rows {
                    if let Some(k) = key_fn(row) {
                        map.insert(k, row.clone());
                    }
                }
            }
            map
        };
        let lm = to_map(local);
        let rm = to_map(remote);
        let mut keys = BTreeSet::new();
        keys.extend(lm.keys().cloned());
        keys.extend(rm.keys().cloned());
        let mut out = Vec::new();
        let (mut lc, mut rc, mut conflicts) = (0usize, 0usize, 0usize);
        for key in keys {
            match (lm.get(&key), rm.get(&key)) {
                (Some(l), Some(r)) if l == r => out.push(l.clone()),
                (Some(l), Some(r)) => {
                    let ls = l
                        .get("updatedAt")
                        .or_else(|| l.get("createdAt"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0);
                    let rs = r
                        .get("updatedAt")
                        .or_else(|| r.get("createdAt"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0);
                    let choose_remote = if rs != ls { rs > ls } else { remote_preferred };
                    if rs == ls {
                        conflicts += 1;
                    }
                    if choose_remote {
                        rc += 1;
                        out.push(r.clone());
                    } else {
                        lc += 1;
                        out.push(l.clone());
                    }
                }
                (Some(l), None) => {
                    lc += 1;
                    out.push(l.clone());
                }
                (None, Some(r)) => {
                    rc += 1;
                    out.push(r.clone());
                }
                (None, None) => {}
            }
        }
        (out, lc, rc, conflicts)
    };

    let (overrides, lc1, rc1, c1) = merge_rows("overrides", &|v| {
        let ns = v.get("siteNamespace").and_then(Value::as_str)?.trim();
        let sub = v
            .get("subScope")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let raw = v.get("rawTag").and_then(Value::as_str)?.trim();
        let loc = v
            .get("locale")
            .and_then(Value::as_str)
            .unwrap_or("zh_CN")
            .trim();
        Some(format!("{ns}\x1f{sub}\x1f{raw}\x1f{loc}"))
    });
    let (aliases, lc2, rc2, c2) = merge_rows("aliases", &|v| {
        let ns = v.get("siteNamespace").and_then(Value::as_str)?.trim();
        let sub = v
            .get("subScope")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let alias = v.get("alias").and_then(Value::as_str)?.trim();
        let loc = v
            .get("locale")
            .and_then(Value::as_str)
            .unwrap_or("zh_CN")
            .trim();
        Some(format!("{ns}\x1f{sub}\x1f{alias}\x1f{loc}"))
    });
    let (local_tags, lc3, rc3, c3) = merge_rows("bookmarkLocalTags", &|v| {
        let src = v.get("sourceId").and_then(Value::as_str)?.trim();
        let svc = v
            .get("service")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim();
        let wid = v.get("workId").and_then(Value::as_str)?.trim();
        let tag = v.get("tag").and_then(Value::as_str)?.trim();
        Some(format!("{src}\x1f{svc}\x1f{wid}\x1f{tag}"))
    });
    (
        Some(json!({
            "overrides": overrides,
            "aliases": aliases,
            "bookmarkLocalTags": local_tags,
        })),
        lc1 + lc2 + lc3,
        rc1 + rc2 + rc3,
        c1 + c2 + c3,
    )
}

pub(super) fn merge_keeps_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
        src?.get(field)
            .and_then(Value::as_array)
            .map(|a| Value::Array(a.clone()))
    };
    let (acct_keeps, lc1, rc1, c1) = item_key_merge_arrays(
        get_arr(base, "accountKeeps").as_ref(),
        get_arr(local, "accountKeeps").as_ref(),
        get_arr(remote, "accountKeeps").as_ref(),
        |v| {
            let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let sid = v.get("sourceId").and_then(Value::as_str)?.trim();
            let nid = v.get("nativeId").and_then(Value::as_str)?.trim();
            Some(format!("{aid}:{sid}:{nid}"))
        },
        |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    let (multi_keeps, lc2, rc2, c2) = item_key_merge_arrays(
        get_arr(base, "multiSourceKeeps").as_ref(),
        get_arr(local, "multiSourceKeeps").as_ref(),
        get_arr(remote, "multiSourceKeeps").as_ref(),
        |v| {
            let ck = v.get("canonicalKey").and_then(Value::as_str)?.trim();
            let sid = v.get("sourceId").and_then(Value::as_str)?.trim();
            let nid = v.get("nativeId").and_then(Value::as_str)?.trim();
            Some(format!("{ck}:{sid}:{nid}"))
        },
        |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    (
        Some(json!({ "accountKeeps": acct_keeps, "multiSourceKeeps": multi_keeps })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

pub(super) fn merge_reader_archive_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
        src?.get(field)
            .and_then(Value::as_array)
            .map(|a| Value::Array(a.clone()))
    };
    let (progress, lc1, rc1, c1) = item_key_merge_arrays(
        get_arr(base, "progress").as_ref(),
        get_arr(local, "progress").as_ref(),
        get_arr(remote, "progress").as_ref(),
        |v| {
            let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wt = v.get("workType").and_then(Value::as_str).unwrap_or("novel");
            let wk = v.get("workKey").and_then(Value::as_str)?.trim();
            Some(format!("{aid}:{wt}:{wk}"))
        },
        |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    let (bookmarks, lc2, rc2, c2) = item_key_merge_arrays(
        get_arr(base, "bookmarks").as_ref(),
        get_arr(local, "bookmarks").as_ref(),
        get_arr(remote, "bookmarks").as_ref(),
        |v| {
            let aid = v.get("accountId").and_then(Value::as_i64).unwrap_or(0);
            let wk = v.get("workKey").and_then(Value::as_str)?.trim();
            let bid = v.get("bookmarkId").and_then(Value::as_str)?.trim();
            Some(format!("{aid}:{wk}:{bid}"))
        },
        |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    (
        Some(json!({ "progress": progress, "bookmarks": bookmarks })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}

pub(super) fn merge_keyed_lww_map_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let bm = base.and_then(Value::as_object);
    let lm = local.and_then(Value::as_object);
    let rm = remote.and_then(Value::as_object);
    let mut keys = BTreeSet::new();
    if let Some(m) = lm {
        keys.extend(m.keys().cloned());
    }
    if let Some(m) = rm {
        keys.extend(m.keys().cloned());
    }
    let mut out = Map::new();
    let mut lc = 0usize;
    let mut rc = 0usize;
    let mut conf = 0usize;
    for k in keys {
        let bv = bm.and_then(|m| m.get(&k));
        let lv = lm.and_then(|m| m.get(&k));
        let rv = rm.and_then(|m| m.get(&k));
        match (lv, rv) {
            (Some(l), Some(r)) if l == r => {
                out.insert(k, l.clone());
            }
            (Some(l), Some(r)) => {
                let choose_remote = if Some(l) == bv && Some(r) != bv {
                    true
                } else if Some(r) == bv && Some(l) != bv {
                    false
                } else {
                    conf += 1;
                    let lt = l.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    let rt = r.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    if rt != lt { rt > lt } else { remote_preferred }
                };
                if choose_remote {
                    rc += 1;
                    out.insert(k, r.clone());
                } else {
                    lc += 1;
                    out.insert(k, l.clone());
                }
            }
            (Some(l), None) => {
                if let Some(b) = bv
                    && b == l
                {
                    rc += 1;
                    continue;
                }
                lc += 1;
                out.insert(k, l.clone());
            }
            (None, Some(r)) => {
                if let Some(b) = bv
                    && b == r
                {
                    lc += 1;
                    continue;
                }
                rc += 1;
                out.insert(k, r.clone());
            }
            (None, None) => {}
        }
    }
    (Some(Value::Object(out)), lc, rc, conf)
}

pub(super) fn merge_discovery_profile_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    match (local, remote) {
        (Some(l), None) => (Some(l.clone()), 1, 0, 0),
        (None, Some(r)) => (Some(r.clone()), 0, 1, 0),
        (None, None) => (None, 0, 0, 0),
        (Some(l), Some(r)) => {
            if Some(l) == base {
                return (Some(r.clone()), 0, 1, 0);
            }
            if Some(r) == base {
                return (Some(l.clone()), 1, 0, 0);
            }
            let l_ts = l.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
            let r_ts = r.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
            let choose_remote = if r_ts != l_ts {
                r_ts > l_ts
            } else {
                remote_preferred
            };
            let mut out = if choose_remote { r.clone() } else { l.clone() };
            let mut dismissed = BTreeSet::<String>::new();
            for src in [l, r] {
                if let Some(arr) = src.get("dismissedArtworkKeys").and_then(Value::as_array) {
                    for k in arr {
                        if let Some(s) = k.as_str() {
                            dismissed.insert(s.to_string());
                        }
                    }
                }
            }
            out["dismissedArtworkKeys"] = json!(dismissed.into_iter().collect::<Vec<_>>());
            if choose_remote {
                (Some(out), 0, 1, 1)
            } else {
                (Some(out), 1, 0, 1)
            }
        }
    }
}

pub(super) fn merge_feed_layouts_three_way(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    let sub_obj = |src: Option<&Value>, key: &str| -> Option<Value> {
        src?.get(key).filter(|v| v.is_object()).cloned()
    };
    let (layouts, lc1, rc1, c1) = merge_keyed_lww_map_three_way(
        sub_obj(base, "layouts").as_ref(),
        sub_obj(local, "layouts").as_ref(),
        sub_obj(remote, "layouts").as_ref(),
        remote_preferred,
    );
    let (filters, lc2, rc2, c2) = merge_keyed_lww_map_three_way(
        sub_obj(base, "mediaFilters").as_ref(),
        sub_obj(local, "mediaFilters").as_ref(),
        sub_obj(remote, "mediaFilters").as_ref(),
        remote_preferred,
    );
    (
        Some(json!({
            "layouts": layouts.unwrap_or_else(|| json!({})),
            "mediaFilters": filters.unwrap_or_else(|| json!({})),
        })),
        lc1 + lc2,
        rc1 + rc2,
        c1 + c2,
    )
}
