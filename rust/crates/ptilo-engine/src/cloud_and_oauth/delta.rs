//! Opt-in incremental WebDAV: a small CAS manifest references immutable GZIP chunks.
//! The .delta path is intentionally separate from the legacy CMP snapshot.

mod parts;
mod wire;

use std::collections::BTreeSet;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::{SyncConflictPolicy, SyncMergeOutcome, SyncSecrets, merge_sync_snapshots};
use wire::{Dav, Manifest};

use crate::sync_backup_domains::SyncIncludeFlags;

pub(crate) const APPLY_KEY: &str = "__delta_apply__";
pub(crate) const SCOPE_KEY: &str = "__delta_scope__";
pub(super) type Result<T> = std::result::Result<T, PtiloError>;

fn invalid(message: impl Into<String>) -> PtiloError {
    PtiloError::InvalidArgument {
        message: message.into(),
    }
}

fn config_str<'a>(cfg: &'a Value, key: &str) -> &'a str {
    cfg[key].as_str().unwrap_or("").trim()
}

pub(super) fn is_enabled(cfg: &Value) -> bool {
    config_str(cfg, "provider") == "WEBDAV"
        && config_str(cfg, "webDavRemotePath").ends_with(".delta")
}

pub(super) async fn test_connection(cfg: &Value, secrets: &SyncSecrets) -> Result<(bool, String)> {
    let dav = Dav::new(
        config_str(cfg, "webDavUrl"),
        config_str(cfg, "webDavRemotePath"),
        config_str(cfg, "webDavUsername"),
        secrets,
    )?;
    let message = match dav.manifest().await? {
        Some((_, None)) => return Err(missing_etag()),
        Some((_, Some(_))) => "WebDAV 增量清单可读取",
        None => "WebDAV 可连接，首次同步将创建增量清单",
    };
    Ok((true, message.into()))
}

fn missing_etag() -> PtiloError {
    invalid("WebDAV 服务器没有提供可安全更新增量清单的强 ETag")
}

fn domains(cfg: &Value) -> [(&'static str, bool); 26] {
    let flags = SyncIncludeFlags::from_config_and_params(cfg, &Value::Null);
    [
        ("settings", flags.settings),
        ("settingsUpdatedAt", flags.settings),
        ("workspaces", flags.settings),
        ("workspaceBubbles", flags.settings),
        ("discoveryProfile", flags.settings),
        ("providerVisibility", flags.settings),
        ("feedLayouts", flags.settings),
        ("widgetBoards", flags.widget_layouts),
        ("widgetBoardsUpdatedAt", flags.widget_layouts),
        ("searchPresets", flags.search_presets),
        ("searchHistory", flags.search_presets),
        ("favoriteTags", flags.search_presets),
        ("presetCollections", flags.search_presets),
        ("presetInspector", flags.search_presets),
        ("history", flags.history),
        ("feedProgress", flags.history),
        ("readerArchive", flags.history),
        ("watchLater", flags.watch_later),
        ("mutes", flags.mutes),
        ("collections", flags.collections),
        ("keeps", flags.collections),
        ("bookmarkStates", flags.collections),
        ("subscriptions", flags.collections),
        ("quickReviewStates", flags.history || flags.settings),
        ("tagDictionaryUser", flags.tag_dictionary),
        ("emojiReactions", flags.emoji_reactions),
    ]
}

fn normalize(snapshot: &mut Value) {
    super::strip_cloud_credentials(snapshot);
    if let Some(settings) = snapshot.get_mut("settings").and_then(Value::as_object_mut) {
        settings.retain(|k, _| {
            !k.starts_with("__")
                && !k.starts_with("cloudSync.")
                && !crate::settings_compat::is_sensitive_key(k)
        });
        for v in settings.values_mut().filter(|v| !v.is_string()) {
            *v = json!(v.to_string());
        }
    }
    parts::sort_history(snapshot);
}

pub(super) async fn sync(
    cfg: &Value,
    secrets: &SyncSecrets,
    mut local: Value,
    base: Option<&Value>,
    now: i64,
) -> Result<(bool, SyncMergeOutcome)> {
    let dav = Dav::new(
        config_str(cfg, "webDavUrl"),
        config_str(cfg, "webDavRemotePath"),
        config_str(cfg, "webDavUsername"),
        secrets,
    )?;
    let scope = dav.scope();
    let base = base.filter(|v| v[SCOPE_KEY].as_str() == Some(&scope));
    let published = dav.manifest().await?;
    let known = published.as_ref().map(|(m, _)| m);
    normalize(&mut local);
    let domains = domains(cfg);
    local
        .as_object_mut()
        .unwrap()
        .retain(|key, _| !domains.contains(&(key.as_str(), false)));
    let local_parts = parts::encode(&local)?;
    let local_ids = parts::ids(&local_parts);
    if let Some(m) = known.filter(|m| m.parts == local_ids) {
        local["timestamp"] = json!(m.timestamp);
        return Ok((
            true,
            finish(
                local,
                &scope,
                false,
                Default::default(),
                0,
                (0, 0, 0),
                m.timestamp,
            ),
        ));
    }
    let mut remote = if let Some(m) = known {
        let cached = base.map(parts::encode).transpose()?.unwrap_or_default();
        let mut downloaded = Vec::with_capacity(parts::SLOTS);
        let mut available = parts::TOTAL_LIMIT;
        for (i, id) in m.parts.iter().enumerate() {
            let Some(id) = id else {
                downloaded.push(None);
                continue;
            };
            let prior = local_parts[i]
                .as_ref()
                .filter(|p| &p.hash == id)
                .or_else(|| {
                    cached
                        .get(i)
                        .and_then(Option::as_ref)
                        .filter(|p| &p.hash == id)
                });
            let clear = if let Some(p) = prior {
                p.clear.clone()
            } else {
                dav.get_chunk(id, available).await?
            };
            available = available
                .checked_sub(clear.len())
                .ok_or_else(|| invalid("sync snapshot exceeds its total size limit"))?;
            downloaded.push(Some(clear));
        }
        let slices = downloaded.iter().map(|p| p.as_deref()).collect::<Vec<_>>();
        let snapshot = parts::assemble(&slices, m.timestamp)?;
        if parts::ids(&parts::encode(&snapshot)?) != m.parts {
            return Err(invalid("non-canonical WebDAV sync chunks"));
        }
        Some(snapshot)
    } else {
        // One-time import. Never write to the existing full-snapshot path.
        let mut legacy = dav.legacy(now).await?;
        if let Some(rows) = legacy.as_mut().and_then(|v| v.get_mut("history")) {
            parts::normalize_legacy_history(rows)?;
        }
        legacy
    };
    if let Some(snapshot) = &mut remote {
        normalize(snapshot);
    }

    let mut outcome = merge_sync_snapshots(
        base,
        &local,
        remote.as_ref(),
        SyncConflictPolicy::from_config(cfg),
        now,
    );
    if let Some(snapshot) = &remote {
        // Merge read marks and tombstones per work instead of replacing an entire
        // account when switching between devices or migrating the legacy backup.
        if let (Some(l), Some(r)) = (
            local.get("quickReviewStates"),
            snapshot.get("quickReviewStates"),
        ) {
            outcome.merged_snapshot["quickReviewStates"] = if l == r {
                l.clone()
            } else {
                crate::ptilo_compat_sync::merge_quick_review_state_maps(l, r, 0)
            };
        } else if let Some(marks) = local
            .get("quickReviewStates")
            .or_else(|| snapshot.get("quickReviewStates"))
        {
            outcome.merged_snapshot["quickReviewStates"] = marks.clone();
        }
        if known.is_none() {
            if let (Some(l), Some(r)) = (local.get("history"), snapshot.get("history")) {
                outcome.merged_snapshot["history"] = parts::merge_legacy_history(l, r)?;
            }
        }
    }
    // Legacy settings already have a sanitized canonical projection in `settings`.
    // Don't duplicate the blob (which can contain its own export timestamp).
    outcome
        .merged_snapshot
        .as_object_mut()
        .unwrap()
        .remove("settingsJson");
    parts::sort_history(&mut outcome.merged_snapshot);
    // An excluded domain is not a deletion. Keep its published value on the wire
    // and omit it from the local apply plan, even with an explicit preference.
    let mut changes = serde_json::Map::new();
    let merged = outcome.merged_snapshot.as_object_mut().unwrap();
    for (name, included) in domains {
        if !included {
            if let Some(v) = remote.as_ref().and_then(|r| r.get(name)) {
                merged.insert(name.into(), v.clone());
            } else {
                merged.remove(name);
            }
        } else if !matches!(name, "settingsUpdatedAt" | "widgetBoardsUpdatedAt")
            && let Some(next) = merged.get(name)
            && local.get(name) != Some(next)
        {
            changes.insert(name.into(), local.get(name).cloned().unwrap_or(Value::Null));
        }
    }
    let pending = parts::encode(&outcome.merged_snapshot)?;
    let pending_ids = parts::ids(&pending);
    // Excluded domains do not count as local changes applied from the cloud.
    if changes.is_empty() {
        outcome.remote_changed = 0;
    }
    let upload = known.is_none_or(|m| m.parts != pending_ids);
    let mut uploaded_chunks = 0;
    if upload {
        let etag = match &published {
            Some((_, Some(tag))) => Some(tag),
            Some((_, None)) => {
                return Err(missing_etag());
            }
            None => None,
        };
        let mut available: BTreeSet<&str> = known
            .into_iter()
            .flat_map(|m| m.parts.iter().flatten().map(String::as_str))
            .collect();
        for part in pending.iter().flatten() {
            if available.insert(&part.hash) && dav.put_chunk(part).await? {
                uploaded_chunks += 1;
            }
        }
        dav.put_manifest(
            &Manifest {
                version: 1,
                timestamp: now,
                parts: pending_ids,
            },
            etag,
        )
        .await?;
    }
    Ok((
        true,
        finish(
            outcome.merged_snapshot,
            &scope,
            upload,
            changes,
            uploaded_chunks,
            (
                outcome.local_changed,
                outcome.remote_changed,
                outcome.conflicts_resolved,
            ),
            outcome.remote_max_ts,
        ),
    ))
}

fn finish(
    mut merged_snapshot: Value,
    scope: &str,
    upload: bool,
    changes: serde_json::Map<String, Value>,
    uploaded_chunks: usize,
    (local_changed, remote_changed, conflicts_resolved): (usize, usize, usize),
    remote_max_ts: i64,
) -> SyncMergeOutcome {
    let apply = !changes.is_empty();
    let (direction, summary) = match (upload, apply) {
        (true, apply) => (
            if apply { "MERGE" } else { "PUSH" },
            format!("增量同步完成：上传 {uploaded_chunks} 个压缩分块"),
        ),
        (false, true) => ("PULL", "增量同步完成：已拉取云端变更".into()),
        (false, false) => ("NO_OP", "本地与云端已一致，无需传输数据分块".into()),
    };
    // The saved base doubles as the verified chunk cache. Neither local marker is
    // included in the wire data, and the apply plan is not persisted in the base.
    merged_snapshot[SCOPE_KEY] = json!(scope);
    merged_snapshot[APPLY_KEY] = Value::Object(changes);
    SyncMergeOutcome {
        merged_snapshot,
        direction: direction.into(),
        local_changed,
        remote_changed,
        conflicts_resolved,
        summary,
        remote_max_ts,
    }
}

#[cfg(test)]
mod tests;
