//! Sync domain include/exclude filtering and settings value comparison helpers.

use serde_json::Value;

use super::{SyncConflictPolicy, SyncMergeOutcome, merge_sync_snapshots};

pub(super) fn setting_value_to_canonical_str(v: &Value) -> String {
    match v {
        Value::String(s) => s.clone(),
        Value::Bool(b) => b.to_string(),
        Value::Number(n) => n.to_string(),
        Value::Null => String::new(),
        other => other.to_string(),
    }
}

pub(crate) fn settings_value_eq(a: Option<&Value>, b: Option<&Value>) -> bool {
    match (a, b) {
        (None, None) => true,
        (Some(x), Some(y)) => {
            x == y || setting_value_to_canonical_str(x) == setting_value_to_canonical_str(y)
        }
        _ => false,
    }
}

fn disabled_domain_keys(flags: crate::sync_backup_domains::SyncIncludeFlags) -> Vec<&'static str> {
    let mut disabled = Vec::new();
    if !flags.settings {
        disabled.push("settings");
        disabled.push("settingsJson");
        disabled.push("settingsUpdatedAt");
        disabled.push("workspaces");
        disabled.push("workspaceBubbles");
        disabled.push("discoveryProfile");
        disabled.push("providerVisibility");
        disabled.push("feedLayouts");
    }
    if !flags.widget_layouts {
        disabled.push("widgetBoards");
        disabled.push("widgetBoardsUpdatedAt");
    }
    if !flags.search_presets {
        disabled.push("searchPresets");
        disabled.push("searchHistory");
        disabled.push("favoriteTags");
        disabled.push("presetCollections");
        disabled.push("presetInspector");
    }
    if !flags.history {
        disabled.push("history");
        disabled.push("feedProgress");
        disabled.push("readerArchive");
    }
    if !flags.watch_later {
        disabled.push("watchLater");
    }
    if !flags.mutes {
        disabled.push("mutes");
    }
    if !flags.collections {
        disabled.push("collections");
        disabled.push("keeps");
        disabled.push("bookmarkStates");
        disabled.push("subscriptions");
    }
    if !(flags.history || flags.settings) {
        disabled.push("quickReviewStates");
    }
    if !flags.tag_dictionary {
        disabled.push("tagDictionaryUser");
    }
    if !flags.emoji_reactions {
        disabled.push("emojiReactions");
    }
    disabled
}

fn strip_disabled_domains(val: &Value, disabled: &[&str]) -> Value {
    let mut out = val.clone();
    if let Some(obj) = out.as_object_mut() {
        for key in disabled {
            obj.remove(*key);
        }
    }
    out
}

/// Three-way merge respecting `SyncIncludeFlags` for non-delta sync:
/// - Disabled domains are excluded from merging and omitted from `outcome.merged_snapshot`
///   (so local SQLite is never overwritten for disabled domains).
/// - The returned `wire_snapshot` preserves remote values for disabled domains so pushing
///   (even with `PREFER_LOCAL`) never wipes remote data for unchecked domains.
pub fn merge_sync_snapshots_with_flags(
    base: Option<&Value>,
    local: &Value,
    remote: Option<&Value>,
    policy: SyncConflictPolicy,
    flags: crate::sync_backup_domains::SyncIncludeFlags,
    now_ms: i64,
) -> (SyncMergeOutcome, Value) {
    let disabled = disabled_domain_keys(flags);
    let filtered_local = strip_disabled_domains(local, &disabled);
    let filtered_remote = remote.map(|r| strip_disabled_domains(r, &disabled));
    let filtered_base = base.map(|b| strip_disabled_domains(b, &disabled));

    let mut outcome = merge_sync_snapshots(
        filtered_base.as_ref(),
        &filtered_local,
        filtered_remote.as_ref(),
        policy,
        now_ms,
    );
    if let Some(obj) = outcome.merged_snapshot.as_object_mut() {
        for key in &disabled {
            obj.remove(*key);
        }
    }
    let mut wire_snapshot = outcome.merged_snapshot.clone();
    if let (Some(wire_obj), Some(remote_obj)) = (
        wire_snapshot.as_object_mut(),
        remote.and_then(Value::as_object),
    ) {
        for key in &disabled {
            if let Some(v) = remote_obj.get(*key) {
                wire_obj.insert((*key).to_string(), v.clone());
            }
        }
    }
    (outcome, wire_snapshot)
}
