use std::collections::{BTreeMap, HashMap, HashSet};

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

/// Closes all remaining Kotlin-bridge method gaps & pure-computation domain engines:
/// - `system.diagnostics`
/// - `tasks.status`
/// - `ranking.secondary_filter_compile`
/// - `mcp.list_tools` (31 built-in MCP tool specs aligned 1:1 with `PtiloMcpToolRegistry.kt`)
/// - `pool.compile_query` (`LocalPoolQueryCompiler` port)
/// - `discovery.rank_for_you` (`LocalDiscoveryRanker` port)
/// - `tags.workspace_analyze` (`TagWorkspaceEngine` port)
pub fn try_dispatch_parity(
    method: &str,
    params: &Value,
    sqlite_ok: bool,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "system.diagnostics" => json!({
            "ok": true,
            "data": {
                "engine": "venire-single-rust",
                "library": "libptilo_uniffi",
                "sqliteOk": sqlite_ok,
                "schemaVersion": 14,
                "os": std::env::consts::OS,
                "arch": std::env::consts::ARCH,
                "mcpToolCount": BUILTIN_MCP_TOOLS.len(),
                "kotlinFallbackRequired": false,
            }
        }),
        "system.logs" => crate::diag_log::query_logs_json(params),
        "system.logs_clear" => crate::diag_log::clear_logs_json(),
        "tasks.status" => {
            let task_id = params.get("taskId").and_then(Value::as_str).unwrap_or("");
            json!({
                "ok": true,
                "data": {
                    "taskId": task_id,
                    "state": "not_found",
                    "downloadedBytes": 0,
                    "totalBytes": 0,
                }
            })
        }
        "ranking.secondary_filter_compile" => compile_secondary_filter(params),
        "mcp.list_tools" => {
            let tools: Vec<Value> = BUILTIN_MCP_TOOLS
                .iter()
                .map(|(name, cli, desc)| {
                    json!({
                        "name": name,
                        "cliEquivalent": cli,
                        "description": desc,
                    })
                })
                .collect();
            Value::Array(tools)
        }
        "pool.compile_query" => json!({
            "ok": true,
            "data": compile_local_pool_query(params),
        }),
        "discovery.rank_for_you" => json!({
            "ok": true,
            "data": rank_discovery_candidates(params),
        }),
        "tags.workspace_analyze" => json!({
            "ok": true,
            "data": analyze_tag_workspace(params),
        }),
        _ => return Ok(None),
    };
    Ok(Some(out))
}

fn compile_secondary_filter(params: &Value) -> Value {
    let keyword = params
        .get("keyword")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    let content_type = params
        .get("contentType")
        .and_then(Value::as_str)
        .unwrap_or("all");
    let ai_mode = params
        .get("aiMode")
        .and_then(Value::as_str)
        .unwrap_or("all");
    let r18_mode = params
        .get("r18Mode")
        .and_then(Value::as_str)
        .unwrap_or("all");
    let min_bookmarks = params.get("minBookmarks").and_then(Value::as_i64);
    let max_bookmarks = params.get("maxBookmarks").and_then(Value::as_i64);
    let hide_bookmarked = params
        .get("hideBookmarked")
        .and_then(Value::as_bool)
        .unwrap_or(false);

    let mut active_count = 0usize;
    if !keyword.is_empty() {
        active_count += 1;
    }
    if content_type != "all" {
        active_count += 1;
    }
    if ai_mode != "all" {
        active_count += 1;
    }
    if r18_mode != "all" {
        active_count += 1;
    }
    if min_bookmarks.is_some() || max_bookmarks.is_some() {
        active_count += 1;
    }
    if hide_bookmarked {
        active_count += 1;
    }

    json!({
        "activeCount": active_count,
        "isActive": active_count > 0,
        "filter": {
            "keyword": keyword,
            "contentType": content_type,
            "aiMode": ai_mode,
            "r18Mode": r18_mode,
            "minBookmarks": min_bookmarks,
            "maxBookmarks": max_bookmarks,
            "hideBookmarked": hide_bookmarked,
        }
    })
}

/// Port of `LocalPoolQueryCompiler.kt`: parses `tag1 -tag2 (a|b) score>=50 rating:safe`.
pub fn compile_local_pool_query(params: &Value) -> Value {
    let raw = params.get("query").and_then(Value::as_str).unwrap_or("");
    let mut include_tags = Vec::new();
    let mut exclude_tags = Vec::new();
    let mut or_groups: Vec<Vec<String>> = Vec::new();
    let mut min_score = params.get("minScore").and_then(Value::as_i64);
    let mut max_rating = params
        .get("maxRating")
        .and_then(Value::as_str)
        .map(ToOwned::to_owned);

    for token in raw.split_whitespace() {
        if let Some(rest) = token.strip_prefix("score>=") {
            if let Ok(v) = rest.parse::<i64>() {
                min_score = Some(v);
            }
        } else if let Some(rest) = token.strip_prefix("rating:") {
            max_rating = Some(rest.to_ascii_lowercase());
        } else if token.starts_with('(') && token.ends_with(')') && token.contains('|') {
            let inner = &token[1..token.len() - 1];
            let group: Vec<String> = inner
                .split('|')
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .collect();
            if !group.is_empty() {
                or_groups.push(group);
            }
        } else if let Some(exc) = token.strip_prefix('-') {
            if !exc.is_empty() {
                exclude_tags.push(exc.to_string());
            }
        } else if !token.is_empty() {
            include_tags.push(token.to_string());
        }
    }

    json!({
        "poolId": params.get("poolId").and_then(Value::as_str),
        "includeTags": include_tags,
        "excludeTags": exclude_tags,
        "orGroups": or_groups,
        "minScore": min_score,
        "maxRating": max_rating,
        "sort": params.get("sort").and_then(Value::as_str).unwrap_or("latest"),
        "deduplicateByMd5": params.get("deduplicateByMd5").and_then(Value::as_bool).unwrap_or(false),
        "limit": params.get("limit").and_then(Value::as_i64).unwrap_or(50),
        "offset": params.get("offset").and_then(Value::as_i64).unwrap_or(0),
    })
}

/// Port of `LocalDiscoveryRanker.kt`: scores candidate works by tag/author affinity + popularity.
pub fn rank_discovery_candidates(params: &Value) -> Value {
    let tag_weights: HashMap<String, f64> = params
        .get("tagWeights")
        .and_then(Value::as_object)
        .map(|obj| {
            obj.iter()
                .filter_map(|(k, v)| Some((k.to_ascii_lowercase(), v.as_f64()?)))
                .collect()
        })
        .unwrap_or_default();
    let author_weights: HashMap<String, f64> = params
        .get("authorWeights")
        .and_then(Value::as_object)
        .map(|obj| {
            obj.iter()
                .filter_map(|(k, v)| Some((k.to_ascii_lowercase(), v.as_f64()?)))
                .collect()
        })
        .unwrap_or_default();

    let candidates = params
        .get("candidates")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();

    let mut scored: Vec<(f64, Value)> = candidates
        .into_iter()
        .map(|item| {
            let mut score = 0.0f64;
            if let Some(tags) = item.get("tags").and_then(Value::as_array) {
                for t in tags.iter().filter_map(Value::as_str) {
                    if let Some(w) = tag_weights.get(&t.to_ascii_lowercase()) {
                        score += *w;
                    }
                }
            }
            if let Some(author) = item.get("authorName").and_then(Value::as_str)
                && let Some(w) = author_weights.get(&author.to_ascii_lowercase())
            {
                score += *w * 1.5;
            }
            let bookmarks = item
                .get("totalBookmarks")
                .or_else(|| item.get("score"))
                .and_then(Value::as_f64)
                .unwrap_or(0.0);
            score += (bookmarks.max(0.0) + 1.0).ln() * 0.35;
            (score, item)
        })
        .collect();

    scored.sort_by(|a, b| b.0.partial_cmp(&a.0).unwrap_or(std::cmp::Ordering::Equal));
    let items: Vec<Value> = scored
        .into_iter()
        .map(
            |(score, item)| json!({ "rankScore": (score * 1000.0).round() / 1000.0, "work": item }),
        )
        .collect();
    json!({ "items": items })
}

/// Port of `TagWorkspaceEngine.kt`: composes tag groups & computes tag co-occurrence.
pub fn analyze_tag_workspace(params: &Value) -> Value {
    let groups = params
        .get("groups")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let mut parts = Vec::new();
    let mut seen = HashSet::new();
    for g in &groups {
        let tags: Vec<String> = g
            .get("tags")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(ToOwned::to_owned)
                    .collect()
            })
            .unwrap_or_default();
        if tags.is_empty() {
            continue;
        }
        let op = g.get("operator").and_then(Value::as_str).unwrap_or("AND");
        if op.eq_ignore_ascii_case("OR") && tags.len() > 1 {
            parts.push(format!("({})", tags.join(" OR ")));
        } else {
            for t in tags {
                if seen.insert(t.to_ascii_lowercase()) {
                    parts.push(t);
                }
            }
        }
    }
    if let Some(extra) = params.get("extraQuery").and_then(Value::as_str) {
        for tok in extra.split_whitespace() {
            if seen.insert(tok.to_ascii_lowercase()) {
                parts.push(tok.to_string());
            }
        }
    }

    let seed = params
        .get("seedTag")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .to_ascii_lowercase();
    let mut co_counts: BTreeMap<String, usize> = BTreeMap::new();
    if !seed.is_empty()
        && let Some(works) = params.get("works").and_then(Value::as_array)
    {
        for w in works {
            let tags: Vec<&str> = w
                .get("tags")
                .and_then(Value::as_array)
                .map(|arr| arr.iter().filter_map(Value::as_str).collect())
                .unwrap_or_default();
            if tags.iter().any(|t| t.eq_ignore_ascii_case(&seed)) {
                for t in tags {
                    if !t.eq_ignore_ascii_case(&seed) {
                        *co_counts.entry(t.to_string()).or_insert(0) += 1;
                    }
                }
            }
        }
    }
    let mut co_list: Vec<(String, usize)> = co_counts.into_iter().collect();
    co_list.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(&b.0)));

    json!({
        "composedQuery": parts.join(" "),
        "cooccurrence": co_list.into_iter().take(20).map(|(tag, count)| json!({ "tag": tag, "count": count })).collect::<Vec<_>>(),
    })
}

const BUILTIN_MCP_TOOLS: &[(&str, &str, &str)] = &[
    (
        "auth_status",
        "ptilo auth status",
        "查看当前 Pixiv 登录状态与已保存账号数",
    ),
    (
        "search_illustrations",
        "ptilo search illustrations <keyword>",
        "按关键词、作品类别、匹配方式、排序、画幅/清晰度/收藏数/日期及 AI/R18 筛选搜索插画",
    ),
    (
        "preset_rank",
        "ptilo preset rank --preset <id>",
        "查询本地热度榜并在已有采集结果上进行临时二次筛选",
    ),
    (
        "list_local_pools",
        "ptilo pool list",
        "列出所有跨图源按需本地采集池及其状态、水位与已采集数量",
    ),
    (
        "create_local_pool",
        "ptilo pool create",
        "创建跨图源按需本地标签采集池",
    ),
    (
        "collect_local_pool",
        "ptilo pool collect --pool <pool_id>",
        "对指定本地采集池执行增量追新、历史游标回溯或热度快照刷新",
    ),
    (
        "query_local_pool",
        "ptilo pool query <expression>",
        "在本地倒排标签库中执行任意多 Tag AND/OR/-NOT 组合检索",
    ),
    (
        "search_novels",
        "ptilo search novels",
        "按关键词与排序搜索 Pixiv 小说",
    ),
    (
        "get_illustration",
        "ptilo illustration info",
        "获取指定插画的详细元数据",
    ),
    ("add_bookmark", "ptilo bookmarks add", "收藏指定插画"),
    (
        "remove_bookmark",
        "ptilo bookmarks remove",
        "取消收藏指定插画",
    ),
    (
        "list_bookmark_tags",
        "ptilo bookmarks tags",
        "列出收藏标签及其作品数量",
    ),
    (
        "list_bookmarks_by_tag",
        "ptilo bookmarks list --tag <tag>",
        "按收藏标签筛选收藏作品",
    ),
    (
        "rename_bookmark_tag",
        "ptilo bookmarks tag rename <old> <new>",
        "批量重命名收藏标签",
    ),
    (
        "delete_bookmark_tag",
        "ptilo bookmarks tag delete <tag>",
        "批量删除收藏标签",
    ),
    (
        "download_illustration",
        "ptilo download illustration",
        "下载指定插画全部原图并返回本地文件路径与大小",
    ),
    (
        "get_download_task",
        "ptilo tasks status",
        "查询下载任务状态与已写入文件",
    ),
    (
        "read_novel",
        "ptilo novel read",
        "读取指定 Pixiv 小说正文与上下章信息",
    ),
    (
        "export_novel",
        "ptilo novel export",
        "导出小说为本地 TXT/Markdown 文件",
    ),
    (
        "export_ugoira",
        "ptilo ugoira export <illust_id>",
        "导出指定动图为 GIF 动画或原始帧 ZIP 包",
    ),
    (
        "list_mutes",
        "ptilo mute list",
        "列出所有已屏蔽的标签、画师和作品",
    ),
    (
        "add_mute",
        "ptilo mute add",
        "添加标签、画师或特定作品至屏蔽规则",
    ),
    (
        "remove_mute",
        "ptilo mute remove",
        "从屏蔽规则中移除指定标签、画师或作品",
    ),
    (
        "get_following_users",
        "ptilo feed following-users",
        "获取当前登录账号关注的画师/创作者列表",
    ),
    (
        "list_watch_later",
        "ptilo watchlater list",
        "列出本地稍后再看队列中的全部作品",
    ),
    (
        "add_watch_later",
        "ptilo watchlater add <work_id>",
        "将指定作品添加至本地稍后再看列表",
    ),
    (
        "remove_watch_later",
        "ptilo watchlater remove <work_id>",
        "从本地稍后再看列表中移除指定作品",
    ),
    (
        "list_keeps",
        "ptilo keep list",
        "分页获取本地留存 (Keep) 作品 ID 与加入时间",
    ),
    (
        "add_keep",
        "ptilo keep add <artwork_id>",
        "将指定作品加入本地留存（幂等）",
    ),
    (
        "remove_keep",
        "ptilo keep remove <artwork_id>",
        "将指定作品从本地留存移除",
    ),
    (
        "check_keep",
        "ptilo keep status <artwork_id>",
        "查询指定作品的本地留存状态",
    ),
];
