//! 跨站标签白名单存储、安全正则容错、两层规则冲突判定与向后兼容云同步。
//!
//! 参考上游 `Pixiv-Shaft` PR #1466 (`feat/tag-allowlist`)，以纯 Rust 单一真源实现：
//! - 独立表 `ptilo_allow_tags(sourceId, tagName, filterMode, enabled, createdAt)`，不动既有 `ptilo_muted_tags`。
//! - 过滤优先级：作品/作者直接屏蔽 > 标签白名单放行 > 标签黑名单屏蔽。
//! - 两层冲突判定：`hits_each_other`（真实对抗）与 `shared_topic`（语义重叠），支持改名自排除。
//! - 云同步使用独立字段 `allowTags`，绝不混入 `mutedTags`。

use std::collections::{HashMap, HashSet};
use std::sync::{Mutex, OnceLock};

use ptilo_contracts::PtiloError;
use regex::Regex;
use rusqlite::{Connection, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

pub const ALLOW_TAGS_TABLE_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_allow_tags (
    sourceId TEXT NOT NULL DEFAULT 'pixiv',
    tagName TEXT NOT NULL,
    filterMode INTEGER NOT NULL DEFAULT 0,
    enabled INTEGER NOT NULL DEFAULT 1,
    createdAt INTEGER NOT NULL,
    PRIMARY KEY (sourceId, tagName, filterMode)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_allow_tags_source
    ON ptilo_allow_tags (sourceId, createdAt DESC);
"#;

pub const ALLOWLIST_SUPPORTED_METHODS: &[&str] = &[
    "mute.allow_tags.list",
    "mute.allow_tags.add",
    "mute.allow_tags.update",
    "mute.allow_tags.remove",
    "mute.check_conflicts",
];

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TagRule {
    pub source_id: String,
    pub tag_name: String,
    /// `0` = 精确文本匹配（忽略大小写），`1` = 正则匹配。
    pub filter_mode: i32,
    pub enabled: bool,
    pub is_allow: bool,
    pub created_at: i64,
}

impl TagRule {
    pub fn is_regex(&self) -> bool {
        self.filter_mode == 1
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ConflictLevel {
    HitsEachOther,
    SharedTopic,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ConflictHit {
    pub incoming: TagRule,
    pub existing: TagRule,
    pub level: ConflictLevel,
    pub same_list: bool,
    /// 冲突弹窗左按钮推荐保留侧：`"incoming"` 或 `"existing"`。
    pub recommended_left_keep: String,
}

pub fn normalize_source_id(raw: Option<&str>) -> String {
    let s = raw.unwrap_or("pixiv").trim().to_ascii_lowercase();
    if s.is_empty() {
        "pixiv".to_string()
    } else {
        s
    }
}

/// 缓存并安全编译用户正则；语法非法时记住 `None`，热路径绝不 panic 或中断过滤。
pub fn compile_safe_regex(pattern: &str) -> Option<Regex> {
    static CACHE: OnceLock<Mutex<HashMap<String, Option<Regex>>>> = OnceLock::new();
    let cache = CACHE.get_or_init(|| Mutex::new(HashMap::new()));
    if let Ok(guard) = cache.lock()
        && let Some(cached) = guard.get(pattern)
    {
        return cached.clone();
    }
    let compiled = if pattern.is_empty() {
        None
    } else {
        Regex::new(pattern).ok()
    };
    if let Ok(mut guard) = cache.lock() {
        if guard.len() > 2048 {
            guard.clear();
        }
        guard.insert(pattern.to_string(), compiled.clone());
    }
    compiled
}

/// 判定同一规则：模式相同，且正则区分大小写、文本忽略大小写。
pub fn is_same_rule(a: &TagRule, b: &TagRule) -> bool {
    if a.filter_mode != b.filter_mode {
        return false;
    }
    let an = a.tag_name.trim();
    let bn = b.tag_name.trim();
    if a.is_regex() {
        an == bn
    } else {
        an.to_lowercase() == bn.to_lowercase()
    }
}

/// 弹窗左按钮留哪一边：同名单重复留 `incoming`；跨名单恒定代表「保留黑名单」。
pub fn recommended_left_keep(incoming_allow: bool, same_list: bool) -> &'static str {
    if same_list {
        "incoming"
    } else if incoming_allow {
        "existing"
    } else {
        "incoming"
    }
}

fn hits_name(regex_pattern: &str, candidate_name: &str) -> bool {
    compile_safe_regex(regex_pattern).is_some_and(|re| re.is_match(candidate_name))
}

/// 两层冲突判定：第一层 `HitsEachOther`（真实对抗），第二层 `SharedTopic`（语义子串重叠）。
pub fn conflict_level(a: &TagRule, b: &TagRule, cross_list: bool) -> Option<ConflictLevel> {
    let an = a.tag_name.trim();
    let bn = b.tag_name.trim();
    if an.is_empty() || bn.is_empty() {
        return None;
    }
    let a_regex = a.is_regex();
    let b_regex = b.is_regex();

    if a_regex && b_regex {
        if hits_name(an, bn) || hits_name(bn, an) {
            return Some(ConflictLevel::HitsEachOther);
        }
    } else if a_regex {
        if hits_name(an, bn) {
            return Some(ConflictLevel::HitsEachOther);
        }
    } else if b_regex {
        if hits_name(bn, an) {
            return Some(ConflictLevel::HitsEachOther);
        }
    } else if cross_list && an.to_lowercase() == bn.to_lowercase() {
        return Some(ConflictLevel::HitsEachOther);
    }

    let al = an.to_lowercase();
    let bl = bn.to_lowercase();
    if al.contains(&bl) || bl.contains(&al) {
        return Some(ConflictLevel::SharedTopic);
    }
    None
}

/// 新增（或批量新增）前冲突检测：跨名单不跳过同名规则；同名单跳过 `is_same_rule`；不做本批内部裁决。
pub fn find_incoming_conflicts(
    incoming: &[TagRule],
    incoming_allow: bool,
    block_tags: &[TagRule],
    allow_tags: &[TagRule],
) -> Vec<ConflictHit> {
    let (same_pool, other_pool) = if incoming_allow {
        (allow_tags, block_tags)
    } else {
        (block_tags, allow_tags)
    };
    let mut hits = Vec::new();
    for one in incoming {
        if one.tag_name.trim().is_empty() {
            continue;
        }
        for existing in other_pool {
            if let Some(level) = conflict_level(one, existing, true) {
                hits.push(ConflictHit {
                    incoming: one.clone(),
                    existing: existing.clone(),
                    level,
                    same_list: false,
                    recommended_left_keep: recommended_left_keep(incoming_allow, false).to_string(),
                });
            }
        }
        for existing in same_pool {
            if is_same_rule(one, existing) {
                continue;
            }
            if let Some(level) = conflict_level(one, existing, false) {
                hits.push(ConflictHit {
                    incoming: one.clone(),
                    existing: existing.clone(),
                    level,
                    same_list: true,
                    recommended_left_keep: recommended_left_keep(incoming_allow, true).to_string(),
                });
            }
        }
    }
    hits
}

/// 改名前冲突检测：先按值语义 (`is_same_rule`) 摘除同名单里的旧自身，再复用 `find_incoming_conflicts`。
pub fn find_rename_conflicts(
    old_rule: &TagRule,
    new_rule: &TagRule,
    is_allow: bool,
    block_tags: &[TagRule],
    allow_tags: &[TagRule],
) -> Vec<ConflictHit> {
    let filter_self = |pool: &[TagRule]| -> Vec<TagRule> {
        pool.iter()
            .filter(|r| !is_same_rule(old_rule, r))
            .cloned()
            .collect()
    };
    if is_allow {
        let allow_without_self = filter_self(allow_tags);
        find_incoming_conflicts(
            std::slice::from_ref(new_rule),
            true,
            block_tags,
            &allow_without_self,
        )
    } else {
        let block_without_self = filter_self(block_tags);
        find_incoming_conflicts(
            std::slice::from_ref(new_rule),
            false,
            &block_without_self,
            allow_tags,
        )
    }
}

/// 作品提取出的标签列表是否命中任一条启用中的白名单规则。
pub fn matches_any_allow_rule(item_tags: &[String], allow_rules: &[TagRule]) -> bool {
    if item_tags.is_empty() || allow_rules.is_empty() {
        return false;
    }
    for rule in allow_rules {
        if !rule.enabled {
            continue;
        }
        let pat = rule.tag_name.trim();
        if pat.is_empty() {
            continue;
        }
        if rule.is_regex() {
            if let Some(re) = compile_safe_regex(pat)
                && item_tags.iter().any(|t| re.is_match(t))
            {
                return true;
            }
        } else {
            let target = pat.to_lowercase();
            if item_tags.iter().any(|t| t.trim().to_lowercase() == target) {
                return true;
            }
        }
    }
    false
}

/// 提取作品原始标签（保留大小写供正则匹配，同时兼容字符串数组与 `{name, translatedName}`）。
pub fn extract_item_raw_tags(item: &Value) -> Vec<String> {
    let mut out = Vec::new();
    for key in ["tags", "tagDetails"] {
        if let Some(arr) = item.get(key).and_then(Value::as_array) {
            for tag in arr {
                if let Some(s) = tag.as_str() {
                    let trimmed = s.trim();
                    if !trimmed.is_empty() {
                        out.push(trimmed.to_string());
                    }
                } else if let Some(obj) = tag.as_object() {
                    for field in ["name", "translatedName"] {
                        if let Some(s) = obj.get(field).and_then(Value::as_str) {
                            let trimmed = s.trim();
                            if !trimmed.is_empty() {
                                out.push(trimmed.to_string());
                            }
                        }
                    }
                }
            }
        }
    }
    out
}

pub fn load_allow_rules(
    conn: &Connection,
    source_filter: Option<&str>,
) -> Result<Vec<TagRule>, PtiloError> {
    let mut out = Vec::new();
    if let Some(src) = source_filter {
        let norm = normalize_source_id(Some(src));
        let mut stmt = conn
            .prepare(
                "SELECT sourceId, tagName, filterMode, enabled, createdAt \
                 FROM ptilo_allow_tags WHERE sourceId = ?1 ORDER BY createdAt DESC, tagName;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![norm], map_allow_row)
            .map_err(sql_err)?;
        for r in rows {
            out.push(r.map_err(sql_err)?);
        }
    } else {
        let mut stmt = conn
            .prepare(
                "SELECT sourceId, tagName, filterMode, enabled, createdAt \
                 FROM ptilo_allow_tags ORDER BY createdAt DESC, tagName;",
            )
            .map_err(sql_err)?;
        let rows = stmt.query_map([], map_allow_row).map_err(sql_err)?;
        for r in rows {
            out.push(r.map_err(sql_err)?);
        }
    }
    Ok(out)
}

pub fn load_block_rules_for_source(
    conn: &Connection,
    source_id: &str,
) -> Result<Vec<TagRule>, PtiloError> {
    let norm = normalize_source_id(Some(source_id));
    if norm == "pixiv" {
        let mut stmt = conn
            .prepare("SELECT tagName, createdAt FROM ptilo_muted_tags ORDER BY createdAt DESC;")
            .map_err(sql_err)?;
        let rows = stmt
            .query_map([], |r| {
                Ok(TagRule {
                    source_id: "pixiv".to_string(),
                    tag_name: r.get(0)?,
                    filter_mode: 0,
                    enabled: true,
                    is_allow: false,
                    created_at: r.get(1)?,
                })
            })
            .map_err(sql_err)?;
        let mut out = Vec::new();
        for r in rows {
            out.push(r.map_err(sql_err)?);
        }
        Ok(out)
    } else {
        let mut stmt = conn
            .prepare(
                "SELECT tag, createdAt FROM ptilo_site_tags \
                 WHERE source = ?1 AND kind = 'muted' ORDER BY createdAt DESC, tag;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![norm], |r| {
                Ok(TagRule {
                    source_id: norm.clone(),
                    tag_name: r.get(0)?,
                    filter_mode: 0,
                    enabled: true,
                    is_allow: false,
                    created_at: r.get(1)?,
                })
            })
            .map_err(sql_err)?;
        let mut out = Vec::new();
        for r in rows {
            out.push(r.map_err(sql_err)?);
        }
        Ok(out)
    }
}

pub fn load_allow_tags_sync_value(conn: &Connection) -> Result<Vec<Value>, PtiloError> {
    let rules = load_allow_rules(conn, None)?;
    Ok(rules
        .into_iter()
        .map(|r| {
            json!({
                "sourceId": r.source_id,
                "tagName": r.tag_name,
                "filterMode": r.filter_mode,
                "enabled": r.enabled,
                "createdAt": r.created_at,
            })
        })
        .collect())
}

pub fn restore_allow_tags_sync(
    conn: &Connection,
    arr: &[Value],
    now_ms: i64,
) -> Result<usize, PtiloError> {
    let mut count = 0usize;
    for item in arr {
        let name = item
            .as_str()
            .or_else(|| item.get("tagName").and_then(Value::as_str))
            .unwrap_or("")
            .trim();
        if name.is_empty() {
            continue;
        }
        let source_id = normalize_source_id(item.get("sourceId").and_then(Value::as_str));
        let filter_mode = item.get("filterMode").and_then(Value::as_i64).unwrap_or(0) as i32;
        let enabled = i64::from(item.get("enabled").and_then(Value::as_bool).unwrap_or(true));
        let created_at = item
            .get("createdAt")
            .and_then(Value::as_i64)
            .unwrap_or(now_ms);
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_allow_tags \
             (sourceId, tagName, filterMode, enabled, createdAt) VALUES (?1, ?2, ?3, ?4, ?5);",
            params![source_id, name, filter_mode, enabled, created_at],
        )
        .map_err(sql_err)?;
        count += 1;
    }
    Ok(count)
}

pub fn prune_synced_allow_tags(conn: &Connection, arr: &[Value]) -> Result<(), PtiloError> {
    let keep: HashSet<(String, String, i32)> = arr
        .iter()
        .filter_map(|item| {
            let name = item
                .as_str()
                .or_else(|| item.get("tagName").and_then(Value::as_str))?
                .trim();
            if name.is_empty() {
                return None;
            }
            let source_id = normalize_source_id(item.get("sourceId").and_then(Value::as_str));
            let filter_mode = item.get("filterMode").and_then(Value::as_i64).unwrap_or(0) as i32;
            Some((source_id, name.to_string(), filter_mode))
        })
        .collect();
    let existing = load_allow_rules(conn, None)?;
    for row in existing {
        if !keep.contains(&(row.source_id.clone(), row.tag_name.clone(), row.filter_mode)) {
            conn.execute(
                "DELETE FROM ptilo_allow_tags WHERE sourceId = ?1 AND tagName = ?2 AND filterMode = ?3;",
                params![row.source_id, row.tag_name, row.filter_mode],
            )
            .map_err(sql_err)?;
        }
    }
    Ok(())
}

pub fn try_dispatch_allowlist_and_conflicts(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "mute.allow_tags.list" => {
            let source_filter = params
                .get("sourceId")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty());
            let rules = load_allow_rules(conn, source_filter)?;
            json!({ "ok": true, "data": rules })
        }
        "mute.allow_tags.add" => {
            let tag = params
                .get("tag")
                .or_else(|| params.get("tagName"))
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing tag".into(),
                })?;
            let source_id = normalize_source_id(params.get("sourceId").and_then(Value::as_str));
            let filter_mode = params.get("filterMode").and_then(Value::as_i64).unwrap_or(0) as i32;
            let enabled = params
                .get("enabled")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_allow_tags \
                 (sourceId, tagName, filterMode, enabled, createdAt) VALUES (?1, ?2, ?3, ?4, ?5);",
                params![source_id, tag, filter_mode, i64::from(enabled), now_ms],
            )
            .map_err(sql_err)?;
            json!({
                "ok": true,
                "data": {
                    "sourceId": source_id,
                    "tagName": tag,
                    "filterMode": filter_mode,
                    "enabled": enabled,
                    "createdAt": now_ms,
                }
            })
        }
        "mute.allow_tags.update" => {
            let source_id = normalize_source_id(params.get("sourceId").and_then(Value::as_str));
            let old_tag = params
                .get("oldTag")
                .or_else(|| params.get("tag"))
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing oldTag".into(),
                })?;
            let old_mode = params
                .get("oldFilterMode")
                .or_else(|| params.get("filterMode"))
                .and_then(Value::as_i64)
                .unwrap_or(0) as i32;
            let new_tag = params
                .get("newTag")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .unwrap_or(old_tag);
            let new_mode = params
                .get("newFilterMode")
                .and_then(Value::as_i64)
                .map(|v| v as i32)
                .unwrap_or(old_mode);
            let enabled = params
                .get("enabled")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let tx = conn.unchecked_transaction().map_err(sql_err)?;
            tx.execute(
                "DELETE FROM ptilo_allow_tags WHERE sourceId = ?1 AND tagName = ?2 AND filterMode = ?3;",
                params![source_id, old_tag, old_mode],
            )
            .map_err(sql_err)?;
            tx.execute(
                "INSERT OR REPLACE INTO ptilo_allow_tags \
                 (sourceId, tagName, filterMode, enabled, createdAt) VALUES (?1, ?2, ?3, ?4, ?5);",
                params![source_id, new_tag, new_mode, i64::from(enabled), now_ms],
            )
            .map_err(sql_err)?;
            tx.commit().map_err(sql_err)?;
            json!({
                "ok": true,
                "data": {
                    "sourceId": source_id,
                    "tagName": new_tag,
                    "filterMode": new_mode,
                    "enabled": enabled,
                }
            })
        }
        "mute.allow_tags.remove" => {
            let tag = params
                .get("tag")
                .or_else(|| params.get("tagName"))
                .and_then(Value::as_str)
                .map(str::trim)
                .unwrap_or("");
            let source_id = normalize_source_id(params.get("sourceId").and_then(Value::as_str));
            let affected = if let Some(mode) = params.get("filterMode").and_then(Value::as_i64) {
                conn.execute(
                    "DELETE FROM ptilo_allow_tags WHERE sourceId = ?1 AND tagName = ?2 AND filterMode = ?3;",
                    params![source_id, tag, mode as i32],
                )
                .map_err(sql_err)?
            } else {
                conn.execute(
                    "DELETE FROM ptilo_allow_tags WHERE sourceId = ?1 AND tagName = ?2;",
                    params![source_id, tag],
                )
                .map_err(sql_err)?
            };
            json!({ "ok": true, "data": { "removed": affected > 0 } })
        }
        "mute.check_conflicts" => {
            let source_id = normalize_source_id(params.get("sourceId").and_then(Value::as_str));
            let incoming_allow = params
                .get("incomingAllow")
                .or_else(|| params.get("isAllow"))
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let block_tags = load_block_rules_for_source(conn, &source_id)?;
            let allow_tags = load_allow_rules(conn, Some(&source_id))?;

            let hits = if let (Some(old_val), Some(new_val)) =
                (params.get("oldRule"), params.get("newRule"))
            {
                let old_rule = parse_rule_input(old_val, &source_id, incoming_allow)?;
                let new_rule = parse_rule_input(new_val, &source_id, incoming_allow)?;
                find_rename_conflicts(&old_rule, &new_rule, incoming_allow, &block_tags, &allow_tags)
            } else {
                let incoming_arr = params
                    .get("incoming")
                    .and_then(Value::as_array)
                    .cloned()
                    .unwrap_or_else(|| {
                        params
                            .get("tag")
                            .or_else(|| params.get("tagName"))
                            .and_then(Value::as_str)
                            .map(|_| vec![params.clone()])
                            .unwrap_or_default()
                    });
                let mut incoming = Vec::with_capacity(incoming_arr.len());
                for v in &incoming_arr {
                    incoming.push(parse_rule_input(v, &source_id, incoming_allow)?);
                }
                find_incoming_conflicts(&incoming, incoming_allow, &block_tags, &allow_tags)
            };
            json!({
                "ok": true,
                "data": {
                    "sourceId": source_id,
                    "incomingAllow": incoming_allow,
                    "hasConflict": !hits.is_empty(),
                    "hits": hits,
                }
            })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn parse_rule_input(v: &Value, source_id: &str, is_allow: bool) -> Result<TagRule, PtiloError> {
    let tag_name = v
        .as_str()
        .or_else(|| v.get("tagName").and_then(Value::as_str))
        .or_else(|| v.get("tag").and_then(Value::as_str))
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing tagName in rule".into(),
        })?
        .to_string();
    let filter_mode = v.get("filterMode").and_then(Value::as_i64).unwrap_or(0) as i32;
    let enabled = v.get("enabled").and_then(Value::as_bool).unwrap_or(true);
    Ok(TagRule {
        source_id: source_id.to_string(),
        tag_name,
        filter_mode,
        enabled,
        is_allow,
        created_at: 0,
    })
}

fn map_allow_row(r: &rusqlite::Row<'_>) -> rusqlite::Result<TagRule> {
    Ok(TagRule {
        source_id: r.get(0)?,
        tag_name: r.get(1)?,
        filter_mode: r.get(2)?,
        enabled: r.get::<_, i64>(3)? != 0,
        is_allow: true,
        created_at: r.get(4)?,
    })
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::local_store::LocalEngine;
    use crate::ptilo_compat_sync::build_cmp_sync_envelope_value;
    use crate::sync_backup_domains::{load_mutes_value, prune_synced_mutes, restore_mutes};

    #[test]
    fn allowlist_precedence_and_invalid_regex_safety() {
        let db = LocalEngine::open_in_memory().expect("open mem db");
        db.try_dispatch("mute.tag.add", &json!({ "tag": "spoiler" }))
            .unwrap();
        db.try_dispatch(
            "mute.allow_tags.add",
            &json!({ "tag": "ptilopsis", "filterMode": 0, "enabled": true }),
        )
        .unwrap();
        // 非法正则不应崩溃或误放行
        db.try_dispatch(
            "mute.allow_tags.add",
            &json!({ "tag": "[unclosed(", "filterMode": 1, "enabled": true }),
        )
        .unwrap();
        // 合法正则白名单
        db.try_dispatch(
            "mute.allow_tags.add",
            &json!({ "tag": "(?i)^arknights_.*", "filterMode": 1, "enabled": true }),
        )
        .unwrap();
        // 停用白名单不生效
        db.try_dispatch(
            "mute.allow_tags.add",
            &json!({ "tag": "disabled_allow", "filterMode": 0, "enabled": false }),
        )
        .unwrap();

        // 直接屏蔽作品 999 与画师 888
        db.with_conn(|conn| {
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_muted_works (workId, workType, title, createdAt) VALUES (999, 'illust', 'bad', 1);",
                [],
            )
            .unwrap();
            conn.execute(
                "INSERT OR REPLACE INTO ptilo_muted_users (userId, userName, createdAt) VALUES (888, 'bad_artist', 1);",
                [],
            )
            .unwrap();
            Ok(())
        })
        .unwrap();

        let items = json!([
            { "id": 1, "authorId": 10, "tags": ["spoiler", "ptilopsis"] },
            { "id": 2, "authorId": 11, "tags": ["spoiler", "Arknights_2026"] },
            { "id": 3, "authorId": 12, "tags": ["spoiler", "disabled_allow"] },
            { "id": 999, "authorId": 13, "tags": ["spoiler", "ptilopsis"] },
            { "id": 4, "authorId": 888, "tags": ["spoiler", "ptilopsis"] },
            { "id": 5, "authorId": 14, "tags": ["spoiler"] }
        ]);
        let res = db
            .try_dispatch(
                "mute.filter_works",
                &json!({ "context": "discover", "items": items }),
            )
            .unwrap()
            .unwrap();
        let kept_ids: Vec<i64> = res["data"]["items"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v["id"].as_i64().unwrap())
            .collect();
        // 1 命中精确白名单放行；2 命中正则白名单放行；3 停用白名单不放行；999/4 被直接作品/作者屏蔽覆盖；5 命中黑名单隐藏
        assert_eq!(kept_ids, vec![1, 2]);
        assert_eq!(res["data"]["hiddenCount"], 4);
    }

    #[test]
    fn allowlist_isolates_across_sites() {
        let db = LocalEngine::open_in_memory().expect("open mem db");
        db.try_dispatch(
            "tags.sites.set",
            &json!({ "sourceId": "danbooru", "kind": "muted", "tag": "cat", "enabled": true }),
        )
        .unwrap();
        db.try_dispatch(
            "tags.sites.set",
            &json!({ "sourceId": "gelbooru", "kind": "muted", "tag": "cat", "enabled": true }),
        )
        .unwrap();
        db.try_dispatch(
            "mute.allow_tags.add",
            &json!({ "sourceId": "danbooru", "tag": "cat" }),
        )
        .unwrap();

        let items = json!([
            { "id": 10, "sourceId": "danbooru", "tags": ["cat"] },
            { "id": 20, "sourceId": "gelbooru", "tags": ["cat"] }
        ]);
        let res = db
            .try_dispatch(
                "mute.filter_works",
                &json!({ "context": "discover", "items": items }),
            )
            .unwrap()
            .unwrap();
        let kept_ids: Vec<i64> = res["data"]["items"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v["id"].as_i64().unwrap())
            .collect();
        assert_eq!(kept_ids, vec![10]);
    }

    #[test]
    fn conflict_detection_handles_cross_list_same_list_regex_and_rename() {
        let db = LocalEngine::open_in_memory().expect("open mem db");
        db.try_dispatch("mute.tag.add", &json!({ "tag": "gore" }))
            .unwrap();
        db.try_dispatch(
            "mute.allow_tags.add",
            &json!({ "tag": "arknights", "filterMode": 0 }),
        )
        .unwrap();

        // 1. 跨名单同名 -> hits_each_other, left keep = existing (保留黑名单)
        let c1 = db
            .try_dispatch(
                "mute.check_conflicts",
                &json!({ "incomingAllow": true, "tag": "GORE" }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(c1["data"]["hasConflict"], true);
        assert_eq!(c1["data"]["hits"][0]["level"], "hits_each_other");
        assert_eq!(c1["data"]["hits"][0]["sameList"], false);
        assert_eq!(c1["data"]["hits"][0]["recommendedLeftKeep"], "existing");

        // 2. 同名单完全相同规则 -> 跳过（走原有 toast）
        let c2 = db
            .try_dispatch(
                "mute.check_conflicts",
                &json!({ "incomingAllow": true, "tag": "ARKNIGHTS" }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(c2["data"]["hasConflict"], false);

        // 3. 改名自排除：arknights -> arknights_fanart 不报自身冲突
        let c3 = db
            .try_dispatch(
                "mute.check_conflicts",
                &json!({
                    "incomingAllow": true,
                    "oldRule": { "tag": "arknights", "filterMode": 0 },
                    "newRule": { "tag": "arknights_fanart", "filterMode": 0 }
                }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(c3["data"]["hasConflict"], false);

        // 4. 正则 vs 黑名单文本 -> hits_each_other
        let c4 = db
            .try_dispatch(
                "mute.check_conflicts",
                &json!({ "incomingAllow": true, "tag": "^go.*", "filterMode": 1 }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(c4["data"]["hasConflict"], true);
        assert_eq!(c4["data"]["hits"][0]["level"], "hits_each_other");
    }

    #[test]
    fn cloud_sync_isolates_allow_tags_from_muted_tags() {
        let db = LocalEngine::open_in_memory().expect("open mem db");
        db.try_dispatch("mute.tag.add", &json!({ "tag": "blocked_tag" }))
            .unwrap();
        db.try_dispatch(
            "mute.allow_tags.add",
            &json!({ "sourceId": "pixiv", "tag": "allowed_tag", "filterMode": 0 }),
        )
        .unwrap();

        let mutes = db.with_conn(load_mutes_value).unwrap();
        assert_eq!(mutes["tags"].as_array().unwrap().len(), 1);
        assert_eq!(mutes["allowTags"].as_array().unwrap().len(), 1);

        let envelope = build_cmp_sync_envelope_value(&json!({ "mutes": mutes }), None, 1000);
        // 旧客户端读取的 mutedTags 绝不能包含白名单
        assert_eq!(envelope["mutedTags"].as_array().unwrap().len(), 1);
        assert_eq!(envelope["mutedTags"][0]["tagName"], "blocked_tag");
        assert_eq!(envelope["allowTags"].as_array().unwrap().len(), 1);
        assert_eq!(envelope["allowTags"][0]["tagName"], "allowed_tag");

        // 恢复与剪枝往返
        let db2 = LocalEngine::open_in_memory().expect("open mem db2");
        db2.with_conn(|conn| restore_mutes(conn, &mutes, 2000))
            .unwrap();
        let listed = db2
            .try_dispatch("mute.allow_tags.list", &json!({}))
            .unwrap()
            .unwrap();
        assert_eq!(listed["data"].as_array().unwrap().len(), 1);
        assert_eq!(listed["data"][0]["tagName"], "allowed_tag");

        db2.with_conn(|conn| prune_synced_mutes(conn, &json!({ "allowTags": [] })))
            .unwrap();
        let after_prune = db2
            .try_dispatch("mute.allow_tags.list", &json!({}))
            .unwrap()
            .unwrap();
        assert_eq!(after_prune["data"].as_array().unwrap().len(), 0);
    }
}
