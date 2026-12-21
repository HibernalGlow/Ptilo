use std::collections::HashSet;
use std::time::{Duration, Instant};

use futures_util::stream::{self, StreamExt};
use ptilo_contracts::PtiloError;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use super::blacklist_and_dtext::{BlacklistSubject, evaluate_blacklist};
use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSiteCredentials, ExternalSiteEngine,
    search_external_site,
};

/// Default per-provider search timeout (aligned with Prisma `ProviderSearchCoordinator`).
pub const DEFAULT_FANOUT_TIMEOUT_SECS: u64 = 14;
/// Delay before a single transient soft-retry.
const SOFT_RETRY_DELAY_MS: u64 = 450;

/// Single target site participating in a multi-source Fan-Out search.
#[derive(Debug, Clone)]
pub struct FanoutSourceTarget {
    pub engine: ExternalSiteEngine,
    pub source_id: String,
    pub base_url: String,
    pub timeout_secs: u64,
    pub max_search_tags: Option<usize>,
    pub credentials: ExternalSiteCredentials,
}

#[derive(Debug, Clone)]
pub struct FanoutSearchRequest {
    pub sources: Vec<FanoutSourceTarget>,
    pub tags: Vec<String>,
    pub query: String,
    pub page: u32,
    pub limit_per_source: u32,
    pub sort: String,
    pub creator_service: Option<String>,
    pub ratings: Vec<String>,
    pub deduplicate_by_md5: bool,
    pub interleave: bool,
    pub soft_retry: bool,
    pub concurrency: usize,
    pub blacklist_rules: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FanoutSourceStat {
    pub source_id: String,
    pub engine: ExternalSiteEngine,
    pub result_count: usize,
    #[serde(default)]
    pub has_next_page: bool,
    pub elapsed_ms: u64,
    pub retried: bool,
    pub timed_out: bool,
    pub error: Option<String>,
}

#[derive(Debug, Clone)]
pub struct FanoutSearchResponse {
    pub items: Vec<ExternalPostItem>,
    pub hidden_count: usize,
    pub deduplicated_count: usize,
    pub per_source_stats: Vec<FanoutSourceStat>,
}

/// Splits search tag lists containing `and` separators into independent branches
/// and distributes trailing modifier tags across all branches (1:1 port of
/// Prisma `TagGroupSplitter.split`).
pub fn split_tag_groups(raw_tags: &[String]) -> Vec<Vec<String>> {
    let mut segments: Vec<Vec<String>> = Vec::new();
    let mut current: Vec<String> = Vec::new();

    for raw in raw_tags {
        let mut token = raw.trim();
        if token.is_empty() {
            continue;
        }
        // Only strip unbalanced grouping parentheses; preserve paired ones like `ptilopsis_(arknights)`.
        if token.starts_with('(') && !token.contains(')') {
            token = token[1..].trim();
        }
        if token.ends_with(')') && !token.contains('(') {
            token = token[..token.len() - 1].trim();
        }
        if token.is_empty() {
            continue;
        }
        if token.eq_ignore_ascii_case("and") {
            if !current.is_empty() {
                segments.push(std::mem::take(&mut current));
            }
        } else {
            current.push(token.to_string());
        }
    }
    if !current.is_empty() {
        segments.push(current);
    }

    if segments.is_empty() {
        return vec![Vec::new()];
    }
    if segments.len() == 1 {
        return segments;
    }

    let last_len = segments.last().map_or(0, Vec::len);
    let prev_len = segments[segments.len() - 2].len();
    let branch_len = prev_len.clamp(1, last_len.max(1));

    if last_len > branch_len {
        let common_tail = segments.last().unwrap()[branch_len..].to_vec();
        let last_idx = segments.len() - 1;
        let mut adjusted = Vec::with_capacity(segments.len());
        for (idx, seg) in segments.into_iter().enumerate() {
            let combined = if idx == last_idx {
                seg
            } else {
                let mut v = seg;
                v.extend(common_tail.iter().cloned());
                v
            };
            let mut seen = HashSet::new();
            let mut deduped = Vec::with_capacity(combined.len());
            for tag in combined {
                if seen.insert(tag.to_ascii_lowercase()) {
                    deduped.push(tag);
                }
            }
            adjusted.push(deduped);
        }
        return adjusted;
    }

    segments
}

/// Deterministic FNV-1a 32-bit mix key over `source_id:native_id` so multi-source
/// results interleave stably across paginated refreshes without clustering by site.
pub fn fnv1a_mix_key(source_id: &str, native_id: &str) -> u32 {
    let mut hash: u32 = 0x811c_9dc5;
    for b in source_id
        .as_bytes()
        .iter()
        .chain(b":")
        .chain(native_id.as_bytes())
    {
        hash ^= u32::from(*b);
        hash = hash.wrapping_mul(0x0100_0193) & 0x7fff_ffff;
    }
    hash
}

/// Returns true when an error message represents a transient network/5xx/429 fault
/// worthy of a single soft retry, rather than a deterministic 4xx auth/validation failure.
pub fn is_retryable_error(err: &PtiloError) -> bool {
    let msg = err.to_string().to_ascii_lowercase();
    if msg.contains("http 400")
        || msg.contains("http 401")
        || msg.contains("http 403")
        || msg.contains("http 404")
        || msg.contains("http 422")
        || msg.contains("unsupported external site engine")
        || msg.contains("invalid")
    {
        return false;
    }
    true
}

/// Deduplicates and optionally interleaves multi-source results using FNV-1a keys.
pub fn merge_and_interleave(
    batches: Vec<Vec<ExternalPostItem>>,
    deduplicate_by_md5: bool,
    interleave: bool,
) -> (Vec<ExternalPostItem>, usize) {
    let mut seen_keys: HashSet<String> = HashSet::new();
    let mut seen_md5: HashSet<String> = HashSet::new();
    let mut merged: Vec<ExternalPostItem> = Vec::new();
    let mut dedup_count = 0usize;

    for batch in batches {
        for item in batch {
            let cache_key = format!("{}:{}", item.source_id, item.native_id);
            if !seen_keys.insert(cache_key) {
                dedup_count += 1;
                continue;
            }
            if deduplicate_by_md5 {
                let md5 = item.md5.trim().to_ascii_lowercase();
                if !md5.is_empty() && !seen_md5.insert(md5) {
                    dedup_count += 1;
                    continue;
                }
            }
            merged.push(item);
        }
    }

    if interleave {
        merged.sort_by_key(|item| fnv1a_mix_key(&item.source_id, &item.native_id));
    }

    (merged, dedup_count)
}

/// Interleaves independent tag-group result lists round-robin while deduplicating.
fn interleave_tag_groups(
    groups: Vec<Vec<ExternalPostItem>>,
    deduplicate_by_md5: bool,
) -> (Vec<ExternalPostItem>, usize) {
    let mut seen_keys: HashSet<String> = HashSet::new();
    let mut seen_md5: HashSet<String> = HashSet::new();
    let mut out = Vec::new();
    let mut dedup_count = 0usize;
    let max_len = groups.iter().map(Vec::len).max().unwrap_or(0);

    for idx in 0..max_len {
        for group in &groups {
            if let Some(item) = group.get(idx) {
                let cache_key = format!("{}:{}", item.source_id, item.native_id);
                if !seen_keys.insert(cache_key) {
                    dedup_count += 1;
                    continue;
                }
                if deduplicate_by_md5 {
                    let md5 = item.md5.trim().to_ascii_lowercase();
                    if !md5.is_empty() && !seen_md5.insert(md5) {
                        dedup_count += 1;
                        continue;
                    }
                }
                out.push(item.clone());
            }
        }
    }
    (out, dedup_count)
}

async fn execute_single_target(
    target: FanoutSourceTarget,
    tags: Vec<String>,
    query: String,
    page: u32,
    limit: u32,
    sort: String,
    creator_service: Option<String>,
    ratings: Vec<String>,
    soft_retry: bool,
) -> (Vec<ExternalPostItem>, FanoutSourceStat) {
    let started = Instant::now();
    let effective_tags = match target.max_search_tags {
        Some(max) if tags.len() > max => tags.into_iter().take(max).collect(),
        _ => tags,
    };
    let req = ExternalSearchRequest {
        engine: target.engine,
        source_id: target.source_id.clone(),
        base_url: target.base_url.clone(),
        tags: effective_tags,
        query,
        page,
        limit,
        sort,
        cursor: None,
        creator_service,
        ratings,
        credentials: target.credentials.clone(),
    };
    let timeout_dur = Duration::from_secs(target.timeout_secs.clamp(2, 60));

    let first_attempt = tokio::time::timeout(timeout_dur, search_external_site(&req)).await;
    let mut retried = false;
    let mut timed_out = false;

    let final_res = match first_attempt {
        Ok(Ok(res)) => Ok(res),
        Ok(Err(err)) if soft_retry && is_retryable_error(&err) => {
            retried = true;
            tokio::time::sleep(Duration::from_millis(SOFT_RETRY_DELAY_MS)).await;
            match tokio::time::timeout(timeout_dur, search_external_site(&req)).await {
                Ok(r) => r,
                Err(_) => {
                    timed_out = true;
                    Err(PtiloError::Internal {
                        message: format!("fanout retry timeout ({}s)", timeout_dur.as_secs()),
                    })
                }
            }
        }
        Ok(Err(err)) => Err(err),
        Err(_) => {
            timed_out = true;
            if soft_retry {
                retried = true;
                tokio::time::sleep(Duration::from_millis(SOFT_RETRY_DELAY_MS)).await;
                match tokio::time::timeout(timeout_dur, search_external_site(&req)).await {
                    Ok(r) => {
                        timed_out = false;
                        r
                    }
                    Err(_) => Err(PtiloError::Internal {
                        message: format!("fanout timeout ({}s)", timeout_dur.as_secs()),
                    }),
                }
            } else {
                Err(PtiloError::Internal {
                    message: format!("fanout timeout ({}s)", timeout_dur.as_secs()),
                })
            }
        }
    };

    let elapsed_ms = started.elapsed().as_millis() as u64;
    match final_res {
        Ok(res) => {
            let count = res.items.len();
            (
                res.items,
                FanoutSourceStat {
                    source_id: target.source_id,
                    engine: target.engine,
                    result_count: count,
                    has_next_page: res.has_next_page,
                    elapsed_ms,
                    retried,
                    timed_out: false,
                    error: None,
                },
            )
        }
        Err(err) => (
            Vec::new(),
            FanoutSourceStat {
                source_id: target.source_id,
                engine: target.engine,
                result_count: 0,
                has_next_page: false,
                elapsed_ms,
                retried,
                timed_out,
                error: Some(err.to_string()),
            },
        ),
    }
}

/// Executes concurrent multi-source Fan-Out search with tag-group splitting,
/// per-source timeout, transient soft-retry, MD5 dedup, FNV-1a interleaving,
/// and optional smart-blacklist filtering.
pub async fn fanout_search(req: &FanoutSearchRequest) -> Result<FanoutSearchResponse, PtiloError> {
    if req.sources.is_empty() {
        return Ok(FanoutSearchResponse {
            items: Vec::new(),
            hidden_count: 0,
            deduplicated_count: 0,
            per_source_stats: Vec::new(),
        });
    }

    let raw_tags = if !req.tags.is_empty() {
        req.tags.clone()
    } else {
        req.query
            .split_whitespace()
            .map(ToOwned::to_owned)
            .collect()
    };
    let tag_groups = split_tag_groups(&raw_tags);
    let concurrency = req.concurrency.clamp(1, 8);
    let mut all_stats: Vec<FanoutSourceStat> = Vec::new();
    let mut total_dedup = 0usize;

    let mut group_merged_lists: Vec<Vec<ExternalPostItem>> = Vec::with_capacity(tag_groups.len());
    let group_limit = if tag_groups.len() > 1 {
        ((req.limit_per_source as f32 / tag_groups.len() as f32).ceil() as u32).clamp(10, 50)
    } else {
        req.limit_per_source.clamp(1, 100)
    };

    for group_tags in tag_groups {
        let group_query = group_tags.join(" ");
        let results: Vec<(Vec<ExternalPostItem>, FanoutSourceStat)> =
            stream::iter(req.sources.iter().cloned().map(|target| {
                execute_single_target(
                    target,
                    group_tags.clone(),
                    group_query.clone(),
                    req.page.max(1),
                    group_limit,
                    req.sort.clone(),
                    req.creator_service.clone(),
                    req.ratings.clone(),
                    req.soft_retry,
                )
            }))
            .buffer_unordered(concurrency)
            .collect()
            .await;

        let mut batches = Vec::with_capacity(results.len());
        for (items, stat) in results {
            batches.push(items);
            all_stats.push(stat);
        }
        let (merged, deduped) =
            merge_and_interleave(batches, req.deduplicate_by_md5, req.interleave);
        total_dedup += deduped;
        group_merged_lists.push(merged);
    }

    let mut combined = if group_merged_lists.len() <= 1 {
        group_merged_lists.pop().unwrap_or_default()
    } else {
        let (interleaved, extra_dedup) =
            interleave_tag_groups(group_merged_lists, req.deduplicate_by_md5);
        total_dedup += extra_dedup;
        interleaved
    };

    let mut hidden_count = 0usize;
    if !req.blacklist_rules.is_empty() {
        let mut kept = Vec::with_capacity(combined.len());
        for item in combined {
            let subj = BlacklistSubject {
                id: item.native_id.clone(),
                source_id: item.source_id.clone(),
                rating: item.rating.clone(),
                score: item.score,
                width: item.width,
                height: item.height,
                file_type: item.primary_file_type.clone(),
                tags: item.tags.clone(),
                tag_groups: std::collections::BTreeMap::new(),
            };
            if evaluate_blacklist(&subj, &req.blacklist_rules).hidden {
                hidden_count += 1;
            } else {
                kept.push(item);
            }
        }
        combined = kept;
    }

    Ok(FanoutSearchResponse {
        items: combined,
        hidden_count,
        deduplicated_count: total_dedup,
        per_source_stats: all_stats,
    })
}

/// Parses JSON RPC params for `booru.fanout_search` into a `FanoutSearchRequest`.
pub fn parse_fanout_rpc_params(params: &Value) -> Result<FanoutSearchRequest, PtiloError> {
    let mut sources = Vec::new();
    if let Some(arr) = params.get("sources").and_then(Value::as_array) {
        for raw in arr {
            let engine_raw = raw
                .get("engine")
                .or_else(|| raw.get("sourceId"))
                .and_then(Value::as_str)
                .unwrap_or("danbooru");
            let Ok(engine) = ExternalSiteEngine::parse(engine_raw) else {
                continue;
            };
            let source_id = raw
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or(engine_raw)
                .to_string();
            let base_url = raw
                .get("baseUrl")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            let timeout_secs = raw
                .get("timeoutSecs")
                .and_then(Value::as_u64)
                .unwrap_or(DEFAULT_FANOUT_TIMEOUT_SECS);
            let max_search_tags = raw
                .get("maxSearchTags")
                .and_then(Value::as_u64)
                .map(|v| v as usize);
            let mut credentials = ExternalSiteCredentials::from_params(raw);
            credentials.network_policy = Some(
                ptilo_network::SourceNetworkPolicy::default_for_source(&source_id),
            );
            sources.push(FanoutSourceTarget {
                engine,
                source_id,
                base_url,
                timeout_secs,
                max_search_tags,
                credentials,
            });
        }
    }

    let tags: Vec<String> = params
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    let query = params
        .get("query")
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let page = params.get("page").and_then(Value::as_u64).unwrap_or(1) as u32;
    let limit_per_source = params
        .get("limitPerSource")
        .or_else(|| params.get("limit"))
        .and_then(Value::as_u64)
        .unwrap_or(24) as u32;
    let sort = params
        .get("sort")
        .and_then(Value::as_str)
        .unwrap_or("date_desc")
        .to_string();
    let creator_service = params
        .get("creatorService")
        .and_then(Value::as_str)
        .map(ToOwned::to_owned);
    let ratings: Vec<String> = params
        .get("ratings")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();
    let deduplicate_by_md5 = params
        .get("deduplicateByMd5")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let interleave = params
        .get("interleave")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let soft_retry = params
        .get("softRetry")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let concurrency = params
        .get("concurrency")
        .and_then(Value::as_u64)
        .unwrap_or(4) as usize;
    let blacklist_rules: Vec<String> = params
        .get("blacklistRules")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default();

    Ok(FanoutSearchRequest {
        sources,
        tags,
        query,
        page,
        limit_per_source,
        sort,
        creator_service,
        ratings,
        deduplicate_by_md5,
        interleave,
        soft_retry,
        concurrency,
        blacklist_rules,
    })
}

pub fn fanout_response_to_json(res: &FanoutSearchResponse) -> Value {
    let items: Vec<Value> = res
        .items
        .iter()
        .map(ExternalPostItem::to_summary_json)
        .collect();
    json!({
        "items": items,
        "hiddenCount": res.hidden_count,
        "deduplicatedCount": res.deduplicated_count,
        "perSourceStats": res.per_source_stats,
        "hasNextPage": res.per_source_stats.iter().any(|stat| stat.has_next_page),
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::BTreeMap;

    fn sample_post(source: &str, id: &str, md5: &str) -> ExternalPostItem {
        ExternalPostItem {
            source_id: source.into(),
            native_id: id.into(),
            title: format!("{source}#{id}"),
            author_id: "a1".into(),
            author_name: "artist".into(),
            author_avatar_url: String::new(),
            rating: "g".into(),
            width: 1000,
            height: 1200,
            score: 10,
            favorite_count: 10,
            md5: md5.into(),
            preview_url: String::new(),
            sample_url: String::new(),
            file_url: String::new(),
            page_urls: Vec::new(),
            tags: vec!["1girl".into()],
            media_headers: BTreeMap::new(),
            description: String::new(),
            source_url: String::new(),
            primary_file_type: "photo".into(),
            creator_service: None,
            attachments: Vec::new(),
            published_at: None,
        }
    }

    #[test]
    fn split_tag_groups_distributes_common_tail_and_preserves_paired_parens() {
        let tags: Vec<String> = vec![
            "(ptilopsis_(arknights)",
            "and",
            "silverash_(arknights))",
            "highres",
        ]
        .into_iter()
        .map(ToOwned::to_owned)
        .collect();
        let groups = split_tag_groups(&tags);
        assert_eq!(groups.len(), 2);
        assert_eq!(groups[0], vec!["(ptilopsis_(arknights)", "highres"]);
        assert_eq!(groups[1], vec!["silverash_(arknights))", "highres"]);

        let simple: Vec<String> = vec!["cat", "and", "dog", "anthro"]
            .into_iter()
            .map(ToOwned::to_owned)
            .collect();
        let g2 = split_tag_groups(&simple);
        assert_eq!(g2, vec![vec!["cat", "anthro"], vec!["dog", "anthro"]]);
    }

    #[test]
    fn fnv1a_interleave_and_md5_dedup_are_deterministic() {
        let batch_a = vec![
            sample_post("danbooru", "101", "md5_shared"),
            sample_post("danbooru", "102", "md5_a2"),
        ];
        let batch_b = vec![
            sample_post("gelbooru", "201", "md5_shared"),
            sample_post("gelbooru", "202", "md5_b2"),
        ];
        let (merged1, dedup1) =
            merge_and_interleave(vec![batch_a.clone(), batch_b.clone()], true, true);
        let (merged2, dedup2) = merge_and_interleave(vec![batch_a, batch_b], true, true);
        assert_eq!(dedup1, 1);
        assert_eq!(dedup2, 1);
        assert_eq!(merged1.len(), 3);
        let ids1: Vec<String> = merged1
            .iter()
            .map(|p| format!("{}:{}", p.source_id, p.native_id))
            .collect();
        let ids2: Vec<String> = merged2
            .iter()
            .map(|p| format!("{}:{}", p.source_id, p.native_id))
            .collect();
        assert_eq!(ids1, ids2);
        assert_eq!(
            fnv1a_mix_key("danbooru", "101"),
            fnv1a_mix_key("danbooru", "101")
        );
    }

    #[test]
    fn retryable_error_distinguishes_transient_from_deterministic_4xx() {
        assert!(!is_retryable_error(&PtiloError::Internal {
            message: "danbooru HTTP 401".into(),
        }));
        assert!(!is_retryable_error(&PtiloError::Internal {
            message: "HTTP 422 validation".into(),
        }));
        assert!(is_retryable_error(&PtiloError::Internal {
            message: "HTTP 429 rate limited".into(),
        }));
        assert!(is_retryable_error(&PtiloError::Internal {
            message: "HTTP 503 service unavailable".into(),
        }));
    }
}
