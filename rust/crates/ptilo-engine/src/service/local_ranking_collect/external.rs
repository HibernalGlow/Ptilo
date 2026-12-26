use super::*;
use crate::external_sites::{ExternalSearchRequest, ExternalSiteEngine, search_external_site};
use crate::search_presets_and_ranking::{collection_windows::in_window, external_works};
use sha2::{Digest, Sha256};

pub(super) struct SiteSearch {
    request: ExternalSearchRequest,
    min_bookmarks: i64,
    hide_ai: bool,
}

impl SiteSearch {
    pub(super) fn resolve(
        service: &VendorPixivService,
        preset: &Value,
        params: &Value,
        query: &str,
    ) -> Result<Option<Self>, PtiloError> {
        let source = external_works::provider(preset);
        if let Some(expected) = params["sourceId"].as_str()
            && expected != source
        {
            return Err(PtiloError::InvalidArgument {
                message: "preset site changed, reload before collecting".into(),
            });
        }
        if source == "pixiv" {
            return Ok(None);
        }
        let engine = ExternalSiteEngine::parse(&source)?;
        let credentials = service.external_site_credentials(params, &source);
        let safe = preset["hideR18"] == true
            || (matches!(
                engine,
                ExternalSiteEngine::Danbooru | ExternalSiteEngine::Gelbooru
            ) && !credentials.allow_nsfw);
        Ok(Some(Self {
            request: ExternalSearchRequest {
                engine,
                source_id: source,
                base_url: String::new(),
                tags: vec![],
                query: query.to_owned(),
                page: 1,
                limit: 100,
                sort: "date_desc".to_owned(),
                cursor: None,
                creator_service: None,
                ratings: if safe { vec!["general".into()] } else { vec![] },
                credentials,
            },
            min_bookmarks: preset["minBookmarks"].as_i64().unwrap_or(0),
            hide_ai: preset["hideAi"] == true,
        }))
    }

    pub(super) async fn collect_page(
        &mut self,
        service: &VendorPixivService,
        id: &str,
        run_id: &str,
        cp: &mut Checkpoint,
    ) -> Result<usize, PtiloError> {
        let req = &mut self.request;
        req.page = (cp.window_pages + 1) as u32;
        req.cursor = cp.cursor.clone();
        let page = search_external_site(req).await?;
        let window = &cp.windows[0];
        let mut kept = Vec::new();
        let mut ids = Vec::new();
        for post in page.items {
            ids.push(post.native_id.clone());
            let ai = post.tags.iter().any(|t| {
                matches!(
                    t.as_str(),
                    "ai-generated" | "ai_generated" | "ai-assisted" | "ai_assisted"
                )
            });
            if self.hide_ai && ai
                || i64::from(post.favorite_count.max(post.score)) < self.min_bookmarks
            {
                continue;
            }
            let day = post
                .published_at
                .as_deref()
                .and_then(|s| s.get(..10))
                .and_then(|s| chrono::NaiveDate::parse_from_str(s, "%Y-%m-%d").ok());
            if !in_window(window, day) {
                continue;
            }
            let mut row = post.to_summary_json();
            row["isAi"] = json!(ai);
            kept.push(row);
        }
        // A site can return a full raw page with no matches after filtering.
        // Stop only on upstream exhaustion or a repeated non-empty page.
        let signature = (!ids.is_empty()).then(|| {
            ids.sort_unstable();
            hex::encode(Sha256::digest(json!(ids).to_string().as_bytes()))
        });
        let stalled = signature
            .as_ref()
            .is_some_and(|s| cp.visited_cursors.contains(s));
        if let Some(s) = signature {
            cp.visited_cursors.push(s);
        }
        cp.cursor = page.next_cursor;
        cp.window_pages += 1;
        if !page.has_next_page || stalled {
            cp.windows.clear();
            cp.coverage_incomplete = stalled && page.has_next_page;
        }
        service.local.with_conn(|conn| {
            let tx = conn
                .unchecked_transaction()
                .map_err(crate::search_presets_and_ranking::sql_err)?;
            if !is_current(&tx, id, run_id, &req.source_id)? {
                return Ok(0);
            }
            let now = now_ms();
            let added = external_works::store(&tx, id, &req.source_id, &kept, now)?;
            crate::search_presets_and_ranking::refresh_work_counts(&tx, id, now)?;
            tx.commit()
                .map_err(crate::search_presets_and_ranking::sql_err)?;
            Ok(added)
        })
    }
}

pub(super) fn is_current(
    conn: &rusqlite::Connection,
    id: &str,
    run_id: &str,
    source: &str,
) -> Result<bool, PtiloError> {
    let sites = crate::search_presets_and_ranking::preset_sources::stored(conn, id)?;
    if !sites.iter().any(|site| site == source) {
        return Ok(false);
    }
    Ok(
        crate::search_presets_and_ranking::collection_runs::last_run_for(conn, id, source)?
            .is_some_and(|r| {
                r["id"] == run_id
                    && matches!(r["status"].as_str(), Some("DISCOVERING" | "UPDATING"))
            }),
    )
}
