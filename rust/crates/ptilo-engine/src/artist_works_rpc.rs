//! `artist.works` RPC adapter (ADR-0026 M2): fans out per handle, keeps a
//! composite cursor and isolates per-source failures.

use ptilo_contracts::PtiloError;
use serde_json::Value;

use crate::artist_identity::{HandleKind, SourceHandle, parse_workspace_id};
use crate::artist_works::{
    CompositeCursor, HandleCursor, SourceState, SourceStatus, WorksSort, classify_error,
    filter_works, merge_works, works_to_json,
};
use crate::external_sites::{
    ExternalPostItem, ExternalSearchRequest, ExternalSiteCredentials, ExternalSiteEngine, pawchive,
    search_external_site,
};

fn s(v: &Value, k: &str) -> String {
    match v.get(k) {
        Some(Value::String(x)) => x.clone(),
        Some(Value::Number(n)) => n.to_string(),
        _ => String::new(),
    }
}

fn i(v: &Value, k: &str) -> i32 {
    v.get(k).and_then(Value::as_i64).unwrap_or(0) as i32
}

/// Inverse of `ExternalPostItem::to_summary_json` (creator feeds return summaries).
pub fn summary_to_item(v: &Value) -> ExternalPostItem {
    let strings = |k: &str| -> Vec<String> {
        v.get(k)
            .and_then(Value::as_array)
            .map(|a| {
                a.iter()
                    .filter_map(|x| x.as_str().map(str::to_string))
                    .collect()
            })
            .unwrap_or_default()
    };
    ExternalPostItem {
        source_id: s(v, "sourceId"),
        native_id: s(v, "nativeId"),
        title: s(v, "title"),
        author_id: s(v, "authorNativeId"),
        author_name: s(v, "authorName"),
        author_avatar_url: s(v, "authorAvatarUrl"),
        rating: s(v, "rating"),
        width: i(v, "width"),
        height: i(v, "height"),
        score: i(v, "score"),
        favorite_count: i(v, "totalBookmarks"),
        md5: s(v, "md5"),
        preview_url: s(v, "previewUrl"),
        sample_url: s(v, "sampleUrl"),
        file_url: s(v, "originalUrl"),
        page_urls: strings("pageUrls"),
        tags: strings("tags"),
        media_headers: v
            .get("mediaHeaders")
            .and_then(|m| serde_json::from_value(m.clone()).ok())
            .unwrap_or_default(),
        description: s(v, "caption"),
        source_url: s(v, "sourceUrl"),
        primary_file_type: s(v, "primaryFileType"),
        creator_service: v
            .get("creatorService")
            .and_then(Value::as_str)
            .map(str::to_string),
        attachments: v
            .get("attachments")
            .and_then(|m| serde_json::from_value(m.clone()).ok())
            .unwrap_or_default(),
        published_at: v
            .get("publishedAt")
            .and_then(Value::as_str)
            .map(str::to_string),
    }
}

/// `handles: [workspaceId]` or a single `workspaceId`.
pub fn parse_handles(params: &Value) -> Result<Vec<SourceHandle>, PtiloError> {
    let ids: Vec<String> = match params.get("handles").and_then(Value::as_array) {
        Some(a) => a
            .iter()
            .filter_map(|v| v.as_str().map(str::to_string))
            .collect(),
        None => params
            .get("workspaceId")
            .and_then(Value::as_str)
            .map(|s| vec![s.to_string()])
            .unwrap_or_default(),
    };
    if ids.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "artist.works requires handles or workspaceId".into(),
        });
    }
    ids.iter().map(|id| parse_workspace_id(id)).collect()
}

async fn fetch_handle(
    h: &SourceHandle,
    cur: &HandleCursor,
    limit: u32,
    sort: WorksSort,
    creds: &ExternalSiteCredentials,
) -> Result<Vec<ExternalPostItem>, PtiloError> {
    let engine = ExternalSiteEngine::parse(&h.engine)?;
    let base = creds.effective_base(engine, &h.engine, "");
    if let (HandleKind::Creator, Some(service)) = (&h.kind, &h.service) {
        let rows = pawchive::fetch_creator_posts(
            engine,
            &h.engine,
            &base,
            service,
            &h.native_id,
            cur.page.saturating_sub(1),
            limit,
            None,
            None,
            creds,
        )
        .await?;
        return Ok(rows.iter().map(summary_to_item).collect());
    }
    let req = ExternalSearchRequest {
        engine,
        source_id: h.engine.clone(),
        base_url: base,
        tags: vec![h.native_id.clone()],
        query: h.native_id.clone(),
        page: cur.page.max(1),
        limit,
        sort: serde_json::to_value(sort)
            .ok()
            .and_then(|v| v.as_str().map(str::to_string))
            .unwrap_or_default(),
        cursor: None,
        creator_service: None,
        ratings: Vec::new(),
        credentials: creds.clone(),
    };
    Ok(search_external_site(&req).await?.items)
}

pub async fn rpc_works(params: &Value) -> Result<Value, PtiloError> {
    rpc_works_with_credentials(params, |source_id| {
        let mut credentials = ExternalSiteCredentials::from_params(params);
        credentials.network_policy = Some(ptilo_network::SourceNetworkPolicy::default_for_source(
            source_id,
        ));
        credentials
    })
    .await
}

pub async fn rpc_works_with_credentials<F>(
    params: &Value,
    mut resolve_credentials: F,
) -> Result<Value, PtiloError>
where
    F: FnMut(&str) -> ExternalSiteCredentials,
{
    let handles = parse_handles(params)?;
    let sort = WorksSort::parse(
        params
            .get("sort")
            .and_then(Value::as_str)
            .unwrap_or("date_desc"),
    );
    let limit = params
        .get("limit")
        .and_then(Value::as_u64)
        .unwrap_or(30)
        .clamp(1, 100) as u32;
    let mut cursor = CompositeCursor::decode(params.get("cursor").and_then(Value::as_str))?;
    let creds = handles
        .iter()
        .map(|handle| resolve_credentials(&handle.engine))
        .collect::<Vec<_>>();
    let keys: Vec<String> = handles.iter().map(SourceHandle::key).collect();

    let jobs = handles.iter().zip(creds).map(|(h, creds)| {
        let cur = cursor.get(&h.key());
        async move {
            if h.engine == "pixiv"
                || !crate::artist_identity::extract::is_in_app_engine(&h.engine)
                || cur.exhausted
            {
                return (h, cur, None);
            }
            let res = fetch_handle(h, &cur, limit, sort, &creds).await;
            (h, cur, Some(res))
        }
    });
    let results = futures_util::future::join_all(jobs).await;

    let mut batches = Vec::new();
    let mut statuses = Vec::new();
    for (h, cur, res) in results {
        let key = h.key();
        let sort_local = !sort.server_side(&h.engine);
        match res {
            None => statuses.push(SourceStatus {
                handle: key.clone(),
                state: SourceState::Ok,
                count: 0,
                sort_local,
                message: (h.engine == "pixiv").then(|| "client_side".to_string()),
            }),
            Some(Ok(items)) => {
                let n = items.len();
                cursor.0.insert(
                    key.clone(),
                    HandleCursor {
                        page: cur.page + 1,
                        offset: 0,
                        exhausted: (n as u32) < limit,
                    },
                );
                statuses.push(SourceStatus {
                    handle: key,
                    state: SourceState::Ok,
                    count: n,
                    sort_local,
                    message: None,
                });
                batches.push(items);
            }
            Some(Err(e)) => {
                let msg = e.to_string();
                statuses.push(SourceStatus {
                    handle: key,
                    state: classify_error(&msg),
                    count: 0,
                    sort_local,
                    message: Some(msg),
                });
            }
        }
    }
    let (merged, deduped) = merge_works(batches, sort);
    let works = filter_works(
        merged,
        params.get("query").and_then(Value::as_str),
        params.get("tag").and_then(Value::as_str),
    );
    let external: Vec<String> = keys
        .into_iter()
        .filter(|k| !k.starts_with("pixiv:"))
        .collect();
    let done = cursor.all_exhausted(&external);
    Ok(works_to_json(&works, &statuses, &cursor, deduped, done))
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn summary_roundtrips_into_item() {
        let v = json!({
            "sourceId": "kemono", "nativeId": "fanbox:1:2", "title": "t",
            "authorNativeId": "fanbox:1", "totalBookmarks": 7, "tags": ["owl"],
            "pageUrls": ["u"], "publishedAt": "2026-12-01", "creatorService": "fanbox"
        });
        let it = summary_to_item(&v);
        assert_eq!(it.native_id, "fanbox:1:2");
        assert_eq!(it.favorite_count, 7);
        assert_eq!(it.tags, vec!["owl"]);
        assert_eq!(it.creator_service.as_deref(), Some("fanbox"));
        assert_eq!(it.to_summary_json()["nativeId"], "fanbox:1:2");
    }

    #[test]
    fn parses_handle_lists() {
        let h = parse_handles(&json!({"handles": ["123", "booru:kemono:fanbox:4"]})).unwrap();
        assert_eq!(h.len(), 2);
        assert_eq!(
            parse_handles(&json!({"workspaceId": "booru:e621:owl"})).unwrap()[0].key(),
            "e621:tag:owl"
        );
        assert!(parse_handles(&json!({})).is_err());
    }

    #[tokio::test]
    async fn pixiv_only_request_is_client_side_and_offline() {
        let out = rpc_works(&json!({"handles": ["123"]})).await.unwrap();
        assert_eq!(out["sources"][0]["message"], "client_side");
        assert_eq!(out["items"].as_array().unwrap().len(), 0);
    }
}
