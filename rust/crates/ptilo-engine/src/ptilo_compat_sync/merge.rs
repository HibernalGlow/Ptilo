use super::*;

pub(super) fn item_key_merge_arrays(
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    key_fn: impl Fn(&Value) -> Option<String>,
    score_fn: impl Fn(&Value) -> i64,
    remote_preferred: bool,
) -> (Vec<Value>, usize, usize, usize) {
    let to_map = |val: Option<&Value>| -> BTreeMap<String, Value> {
        let mut m = BTreeMap::new();
        if let Some(arr) = val.and_then(Value::as_array) {
            for item in arr {
                if let Some(k) = key_fn(item) {
                    m.insert(k, item.clone());
                }
            }
        }
        m
    };
    let bm = to_map(base);
    let lm = to_map(local);
    let rm = to_map(remote);
    let mut keys = BTreeSet::new();
    keys.extend(lm.keys().cloned());
    keys.extend(rm.keys().cloned());

    let mut out = Vec::new();
    let mut local_changed = 0usize;
    let mut remote_changed = 0usize;
    let mut conflicts = 0usize;

    for k in keys {
        let bv = bm.get(&k);
        let lv = lm.get(&k);
        let rv = rm.get(&k);
        match (lv, rv) {
            (Some(l), Some(r)) if l == r => out.push(l.clone()),
            (Some(l), Some(r)) => {
                let ls = score_fn(l);
                let rs = score_fn(r);
                let choose_remote = if Some(l) == bv && Some(r) != bv {
                    true
                } else if Some(r) == bv && Some(l) != bv {
                    false
                } else {
                    conflicts += 1;
                    if rs != ls { rs > ls } else { remote_preferred }
                };
                if choose_remote {
                    remote_changed += 1;
                    out.push(r.clone());
                } else {
                    local_changed += 1;
                    out.push(l.clone());
                }
            }
            (Some(l), None) => {
                if let Some(b) = bv
                    && b == l
                {
                    // Deleted remotely while unchanged locally.
                    remote_changed += 1;
                    continue;
                }
                local_changed += 1;
                out.push(l.clone());
            }
            (None, Some(r)) => {
                if let Some(b) = bv
                    && b == r
                {
                    // Deleted locally while unchanged remotely.
                    local_changed += 1;
                    continue;
                }
                remote_changed += 1;
                out.push(r.clone());
            }
            (None, None) => {}
        }
    }
    (out, local_changed, remote_changed, conflicts)
}

/// Performs item-level three-way merge for collection domains so empty local lists
/// never clobber populated remote CMP domains.
pub fn merge_domain_three_way(
    domain: &str,
    base: Option<&Value>,
    local: Option<&Value>,
    remote: Option<&Value>,
    remote_preferred: bool,
) -> (Option<Value>, usize, usize, usize) {
    match domain {
        "searchPresets" => {
            let canon = |src: Option<&Value>| -> Option<Value> {
                let arr = src?.as_array()?;
                Some(Value::Array(
                    arr.iter().map(canonicalize_search_preset).collect(),
                ))
            };
            let b_c = canon(base);
            let l_c = canon(local);
            let r_c = canon(remote);
            let (items, lc, rc, c) = item_key_merge_arrays(
                b_c.as_ref(),
                l_c.as_ref(),
                r_c.as_ref(),
                |v| {
                    v.get("id")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().to_string())
                        .filter(|s| !s.is_empty())
                },
                |v| {
                    v.get("updatedAt")
                        .or_else(|| v.get("lastCheckedAt"))
                        .and_then(Value::as_i64)
                        .unwrap_or(0)
                },
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "searchHistory" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    let term = v.get("term").and_then(Value::as_str)?.trim();
                    if term.is_empty() {
                        return None;
                    }
                    let pid = v
                        .get("providerId")
                        .and_then(Value::as_str)
                        .unwrap_or("pixiv");
                    let pinned = v.get("isPinned").and_then(Value::as_bool).unwrap_or(false);
                    Some(format!("{pid}:{pinned}:{term}"))
                },
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "favoriteTags" => {
            let normalize_favs = |val: Option<&Value>| -> Option<Value> {
                let arr = val?.as_array()?;
                let mapped: Vec<Value> = arr
                    .iter()
                    .filter_map(|v| {
                        let name = v
                            .as_str()
                            .or_else(|| v.get("name").and_then(Value::as_str))
                            .or_else(|| v.get("tag").and_then(Value::as_str))?
                            .trim();
                        if name.is_empty() {
                            return None;
                        }
                        let key = v
                            .get("key")
                            .and_then(Value::as_str)
                            .map(|s| s.to_ascii_lowercase())
                            .unwrap_or_else(|| name.to_ascii_lowercase());
                        let ts = v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                        let del = v.get("deleted").and_then(Value::as_bool).unwrap_or(false);
                        Some(json!({ "key": key, "name": name, "updatedAt": ts, "deleted": del }))
                    })
                    .collect();
                Some(Value::Array(mapped))
            };
            let b_norm = normalize_favs(base);
            let l_norm = normalize_favs(local);
            let r_norm = normalize_favs(remote);
            let (items, lc, rc, c) = item_key_merge_arrays(
                b_norm.as_ref(),
                l_norm.as_ref(),
                r_norm.as_ref(),
                |v| v.get("key").and_then(Value::as_str).map(ToOwned::to_owned),
                |v| {
                    let ts = v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
                    let del = i64::from(v.get("deleted").and_then(Value::as_bool).unwrap_or(false));
                    ts.saturating_mul(2).saturating_add(del)
                },
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "history" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    let wid = v.get("workId").and_then(Value::as_i64)?;
                    let wt = v
                        .get("workType")
                        .and_then(Value::as_str)
                        .unwrap_or("illust");
                    Some(format!("{wt}:{wid}"))
                },
                |v| v.get("visitedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "watchLater" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    let wid = v.get("workId").and_then(Value::as_i64)?;
                    let wt = v
                        .get("workType")
                        .and_then(Value::as_str)
                        .unwrap_or("illust");
                    Some(format!("{wt}:{wid}"))
                },
                |v| v.get("addedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "mutes" => {
            let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
                src?.get(field)
                    .and_then(Value::as_array)
                    .map(|a| Value::Array(a.clone()))
            };
            let (tags, lc1, rc1, c1) = item_key_merge_arrays(
                get_arr(base, "tags").as_ref(),
                get_arr(local, "tags").as_ref(),
                get_arr(remote, "tags").as_ref(),
                |v| {
                    v.as_str()
                        .or_else(|| v.get("tagName").and_then(Value::as_str))
                        .map(|s| s.trim().to_ascii_lowercase())
                        .filter(|s| !s.is_empty())
                },
                |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let (users, lc2, rc2, c2) = item_key_merge_arrays(
                get_arr(base, "users").as_ref(),
                get_arr(local, "users").as_ref(),
                get_arr(remote, "users").as_ref(),
                |v| {
                    v.get("userId")
                        .and_then(Value::as_i64)
                        .map(|id| id.to_string())
                },
                |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let (works, lc3, rc3, c3) = item_key_merge_arrays(
                get_arr(base, "works").as_ref(),
                get_arr(local, "works").as_ref(),
                get_arr(remote, "works").as_ref(),
                |v| {
                    let wid = v.get("workId").and_then(Value::as_i64)?;
                    let wt = v
                        .get("workType")
                        .and_then(Value::as_str)
                        .unwrap_or("illust");
                    Some(format!("{wt}:{wid}"))
                },
                |v| v.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (
                Some(json!({ "tags": tags, "users": users, "works": works })),
                lc1 + lc2 + lc3,
                rc1 + rc2 + rc3,
                c1 + c2 + c3,
            )
        }
        "presetCollections" => {
            let b_flat = Value::Array(flatten_preset_collections_to_works(base));
            let l_flat = Value::Array(flatten_preset_collections_to_works(local));
            let r_flat = Value::Array(flatten_preset_collections_to_works(remote));
            let (works, lc, rc, c) = item_key_merge_arrays(
                base.map(|_| &b_flat),
                local.map(|_| &l_flat),
                remote.map(|_| &r_flat),
                preset_work_key,
                |v| v.get("observedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(json!({ "presetWorks": works })), lc, rc, c)
        }
        "collections" => {
            let get_arr = |src: Option<&Value>, field: &str| -> Option<Value> {
                src?.get(field)
                    .and_then(Value::as_array)
                    .map(|a| Value::Array(a.clone()))
            };
            let (pools, lc1, rc1, c1) = item_key_merge_arrays(
                get_arr(base, "pools").as_ref(),
                get_arr(local, "pools").as_ref(),
                get_arr(remote, "pools").as_ref(),
                |v| {
                    v.get("poolId")
                        .and_then(Value::as_str)
                        .map(ToOwned::to_owned)
                },
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let (bookmarks, lc2, rc2, c2) = item_key_merge_arrays(
                get_arr(base, "sourceBookmarks").as_ref(),
                get_arr(local, "sourceBookmarks").as_ref(),
                get_arr(remote, "sourceBookmarks").as_ref(),
                |v| {
                    v.get("canonicalKey")
                        .and_then(Value::as_str)
                        .map(ToOwned::to_owned)
                },
                |v| v.get("savedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            let b_pw = get_arr(base, "presetWorks");
            let l_pw = get_arr(local, "presetWorks");
            let r_pw = get_arr(remote, "presetWorks");
            let (pworks, lc3, rc3, c3) = item_key_merge_arrays(
                b_pw.as_ref(),
                l_pw.as_ref(),
                r_pw.as_ref(),
                preset_work_key,
                |v| v.get("observedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (
                Some(json!({
                    "pools": pools,
                    "sourceBookmarks": bookmarks,
                    "presetWorks": pworks,
                })),
                lc1 + lc2 + lc3,
                rc1 + rc2 + rc3,
                c1 + c2 + c3,
            )
        }
        "quickReviewStates" => {
            let merged = match (local, remote) {
                (Some(l), Some(r)) => Some(merge_quick_review_state_maps(l, r, 0)),
                (Some(l), None) => Some(l.clone()),
                (None, Some(r)) => Some(r.clone()),
                (None, None) => None,
            };
            let lc = usize::from(local.is_some() && merged.as_ref() != remote);
            let rc = usize::from(remote.is_some() && merged.as_ref() != local);
            (merged, lc, rc, 0)
        }
        "workspaces" => merge_workspaces_three_way(base, local, remote, remote_preferred),
        "feedProgress" => merge_feed_progress_three_way(base, local, remote, remote_preferred),
        "keeps" => merge_keeps_three_way(base, local, remote, remote_preferred),
        "bookmarkStates" => merge_bookmark_states_three_way(base, local, remote, remote_preferred),
        "subscriptions" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    v.get("id")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().to_string())
                        .filter(|s| !s.is_empty())
                },
                |v| {
                    let checked = v.get("lastCheckedAt").and_then(Value::as_i64).unwrap_or(0);
                    let created = v.get("createdAt").and_then(Value::as_i64).unwrap_or(0);
                    checked.max(created)
                },
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "readerArchive" => merge_reader_archive_three_way(base, local, remote, remote_preferred),
        "workspaceBubbles" => merge_keyed_lww_map_three_way(base, local, remote, remote_preferred),
        "discoveryProfile" => {
            merge_discovery_profile_three_way(base, local, remote, remote_preferred)
        }
        "providerVisibility" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    v.get("providerId")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().to_string())
                        .filter(|s| !s.is_empty())
                },
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "feedLayouts" => merge_feed_layouts_three_way(base, local, remote, remote_preferred),
        "presetInspector" => {
            let (items, lc, rc, c) = item_key_merge_arrays(
                base,
                local,
                remote,
                |v| {
                    v.get("presetId")
                        .and_then(Value::as_str)
                        .map(|s| s.trim().to_string())
                        .filter(|s| !s.is_empty())
                },
                |v| v.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
                remote_preferred,
            );
            (Some(Value::Array(items)), lc, rc, c)
        }
        "tagDictionaryUser" => {
            merge_tag_dictionary_user_three_way(base, local, remote, remote_preferred)
        }
        "emojiReactions" => crate::sync_backup_domains::merge_emoji_reactions_three_way(
            base,
            local,
            remote,
            remote_preferred,
        ),
        _ => (local.or(remote).cloned(), 0, 0, 0),
    }
}

const PINNED_AUTHORS_CAP: usize = 60;

pub(super) fn normalize_pinned_authors_array(val: Option<&Value>) -> Vec<Value> {
    let parsed: Option<Vec<Value>> = match val {
        Some(Value::Array(arr)) => Some(arr.clone()),
        Some(Value::String(s)) => serde_json::from_str::<Value>(s)
            .ok()
            .and_then(|v| v.as_array().cloned()),
        _ => None,
    };
    let Some(arr) = parsed else {
        return Vec::new();
    };
    let mut by_uid: BTreeMap<i64, Value> = BTreeMap::new();
    for item in arr {
        let uid = item
            .get("userId")
            .and_then(|v| v.as_i64().or_else(|| v.as_str()?.trim().parse().ok()))
            .unwrap_or(0);
        if uid <= 0 {
            continue;
        }
        let pinned_at = item.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let prev_ts = by_uid
            .get(&uid)
            .and_then(|v| v.get("pinnedAt").and_then(Value::as_i64))
            .unwrap_or(-1);
        if pinned_at >= prev_ts {
            let mut obj = item.as_object().cloned().unwrap_or_default();
            obj.insert("userId".into(), json!(uid));
            obj.insert("pinnedAt".into(), json!(pinned_at));
            by_uid.insert(uid, Value::Object(obj));
        }
    }
    let mut out: Vec<Value> = by_uid.into_values().collect();
    out.sort_by(|a, b| {
        let ta = a.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let tb = b.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let ua = a.get("userId").and_then(Value::as_i64).unwrap_or(0);
        let ub = b.get("userId").and_then(Value::as_i64).unwrap_or(0);
        tb.cmp(&ta).then_with(|| ua.cmp(&ub))
    });
    out.truncate(PINNED_AUTHORS_CAP);
    out
}

pub fn merge_pinned_authors_setting_values(
    base: Option<&Value>,
    local: &Value,
    remote: &Value,
    remote_preferred: bool,
) -> (Value, bool) {
    let b_arr = Value::Array(normalize_pinned_authors_array(base));
    let l_arr = Value::Array(normalize_pinned_authors_array(Some(local)));
    let r_arr = Value::Array(normalize_pinned_authors_array(Some(remote)));
    let (mut merged, _lc, rc, _conf) = item_key_merge_arrays(
        base.map(|_| &b_arr),
        Some(&l_arr),
        Some(&r_arr),
        |v| {
            v.get("userId")
                .and_then(Value::as_i64)
                .map(|id| id.to_string())
        },
        |v| v.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0),
        remote_preferred,
    );
    merged.sort_by(|a, b| {
        let ta = a.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let tb = b.get("pinnedAt").and_then(Value::as_i64).unwrap_or(0);
        let ua = a.get("userId").and_then(Value::as_i64).unwrap_or(0);
        let ub = b.get("userId").and_then(Value::as_i64).unwrap_or(0);
        tb.cmp(&ta).then_with(|| ua.cmp(&ub))
    });
    merged.truncate(PINNED_AUTHORS_CAP);
    let encoded = serde_json::to_string(&merged).unwrap_or_else(|_| "[]".to_string());
    (Value::String(encoded), rc > 0)
}

fn preset_work_key(v: &Value) -> Option<String> {
    let pid = v.get("presetId")?.as_str()?.trim();
    if pid.is_empty() {
        return None;
    }
    let source = crate::search_presets_and_ranking::external_works::provider(v);
    if source != "pixiv" {
        let native = v.get("nativeId")?.as_str()?.trim();
        return (!native.is_empty()).then(|| json!([pid, source, native]).to_string());
    }
    let wid = v.get("workId").or_else(|| v.get("id"))?.as_i64()?;
    (wid > 0).then(|| format!("{pid}:{wid}"))
}
