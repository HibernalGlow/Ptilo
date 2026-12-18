//! Quick Review scans source pages until the *accepted* quota is filled, like CMP Recall.

use std::collections::HashSet;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use crate::quick_review_store::{batch_limit, candidate_accepted, candidate_id, offered_ids};
use crate::service::VendorPixivService;

pub const QUICK_REVIEW_SOURCE_METHODS: &[&str] = &["quick_review.start", "quick_review.advance"];
pub const NOVELS_UNSUPPORTED: &str = "小说回顾暂不支持，请在回顾设置中切换为图片。";
const END_OF_SOURCE: &str = "没有更多可回顾的新批次了，可调整来源或已读过滤。";

fn data_of(v: Value) -> Value {
    v.get("data").cloned().unwrap_or(v)
}

pub(crate) fn bookmark_cursor(next: &str) -> Option<u64> {
    url::Url::parse(next)
        .ok()?
        .query_pairs()
        .find_map(|(k, v)| {
            if k == "max_bookmark_id" {
                v.parse().ok()
            } else {
                None
            }
        })
}

fn interleave(mut bookmarks: Vec<Value>, mut history: Vec<Value>) -> Vec<Value> {
    let by_id: std::collections::HashMap<_, _> = bookmarks
        .iter()
        .filter_map(|work| candidate_id(work).map(|id| (id, work)))
        .collect();
    for work in &mut history {
        if let Some(bookmarked) = candidate_id(work).and_then(|id| by_id.get(&id)) {
            *work = (*bookmarked).clone();
        }
    }
    let mut items = Vec::with_capacity(bookmarks.len() + history.len());
    let mut history = history.into_iter();
    for item in bookmarks.drain(..) {
        items.push(item);
        items.extend(history.next());
    }
    items.extend(history);
    items
}

struct Candidates<'a> {
    state: &'a serde_json::Map<String, Value>,
    limit: usize,
    seen: HashSet<String>,
    works: Vec<Value>,
}

impl Candidates<'_> {
    fn add_page(&mut self, items: &Value, bookmarked: bool) {
        for item in items.as_array().into_iter().flatten() {
            if self.full() {
                break;
            }
            let Some(id) = candidate_id(item) else {
                continue;
            };
            if self.seen.contains(&id) {
                continue;
            }
            let mut work = item.clone();
            if bookmarked {
                work["isBookmarked"] = json!(true);
            }
            if candidate_accepted(self.state, &work, &id) && self.seen.insert(id) {
                self.works.push(work);
            }
        }
    }

    fn full(&self) -> bool {
        self.works.len() >= self.limit
    }
}

impl VendorPixivService {
    fn qr_local(&self, method: &str, params: Value) -> Result<Value, PtiloError> {
        let out =
            self.local
                .try_dispatch(method, &params)?
                .ok_or_else(|| PtiloError::Internal {
                    message: format!("missing local handler for {method}"),
                })?;
        Ok(data_of(out))
    }

    async fn qr_remote(
        &self,
        method: &str,
        params: Value,
        account_id: i64,
    ) -> Result<Value, PtiloError> {
        let ensure_account = || {
            if self
                .local
                .load_active_account()?
                .is_some_and(|a| i64::try_from(a.user_id) == Ok(account_id))
            {
                Ok(())
            } else {
                Err(PtiloError::InvalidArgument {
                    message: "Quick Review account is no longer active".into(),
                })
            }
        };
        ensure_account()?;
        let page = Box::pin(self.dispatch_json(method, &params)).await?;
        ensure_account()?;
        Ok(data_of(page))
    }

    async fn qr_collect(
        &self,
        source: &str,
        account_id: i64,
        candidates: &mut Candidates<'_>,
    ) -> Result<(), PtiloError> {
        if source == "both" {
            // CMP alternates between accepted bookmark and history results even when one
            // source could fill the entire batch by itself.
            let mut bookmarks = Candidates {
                state: candidates.state,
                limit: candidates.limit,
                seen: candidates.seen.clone(),
                works: Vec::new(),
            };
            self.qr_collect_remote(true, account_id, &mut bookmarks)
                .await?;
            let mut history = Candidates {
                state: candidates.state,
                limit: candidates.limit,
                seen: candidates.seen.clone(),
                works: Vec::new(),
            };
            self.qr_collect_history(&mut history)?;
            candidates.add_page(
                &Value::Array(interleave(bookmarks.works, history.works)),
                false,
            );
        } else if source == "history" {
            self.qr_collect_history(candidates)?;
        } else if matches!(source, "bookmarks" | "following") {
            self.qr_collect_remote(source == "bookmarks", account_id, candidates)
                .await?;
        }
        Ok(())
    }

    async fn qr_collect_remote(
        &self,
        bookmarks: bool,
        account_id: i64,
        candidates: &mut Candidates<'_>,
    ) -> Result<(), PtiloError> {
        let skip_bookmarks = bookmarks
            && candidates.state["preferences"]["filterRead"]
                .as_bool()
                .unwrap_or(true)
            && !candidates.state["preferences"]["includePartialImages"]
                .as_bool()
                .unwrap_or(true)
            && !candidates.state["ignoreBookmarkRead"]
                .as_object()
                .is_some_and(|marks| marks.values().any(|v| v.as_bool() == Some(true)));
        if !skip_bookmarks {
            let method = if bookmarks {
                "bookmark.list"
            } else {
                "feed.following"
            };
            let mut params = json!({});
            let mut cursors = HashSet::new();
            while !candidates.full() {
                let page = self.qr_remote(method, params, account_id).await?;
                candidates.add_page(&page["items"], bookmarks);
                let Some(next) = page["nextCursor"].as_str().filter(|s| !s.trim().is_empty())
                else {
                    break;
                };
                if bookmarks {
                    let Some(next) = bookmark_cursor(next) else {
                        break;
                    };
                    if !cursors.insert(next.to_string()) {
                        break;
                    }
                    params = json!({ "maxBookmarkId": next });
                } else {
                    if !cursors.insert(next.to_owned()) {
                        break;
                    }
                    params = json!({ "cursor": next });
                }
            }
        }
        Ok(())
    }

    fn qr_collect_history(&self, candidates: &mut Candidates<'_>) -> Result<(), PtiloError> {
        let mut cursor = Value::Null;
        while !candidates.full() {
            let page = self.qr_local("quick_review.history_page", json!({ "cursor": cursor }))?;
            candidates.add_page(&page["items"], false);
            cursor = page["nextCursor"].clone();
            if cursor.is_null() {
                break;
            }
        }
        Ok(())
    }

    pub(crate) async fn quick_review_fetch(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let aid = params["accountId"].as_i64().unwrap_or(0);
        let refresh = params["refresh"].as_bool().unwrap_or(false);
        let advance = method == "quick_review.advance";
        if advance {
            let stepped = self.qr_local(
                "quick_review.next_saved_batch",
                json!({
                    "accountId": aid, "undoFromBatchId": params["undoFromBatchId"]
                }),
            )?;
            if stepped["advanced"] == json!(true) {
                return Ok(json!({ "ok": true, "data": stepped }));
            }
        }
        let mut state = self.qr_local(
            "quick_review.page_state",
            json!({ "accountId": aid, "includeState": true }),
        )?;
        let raw = state
            .as_object_mut()
            .and_then(|obj| obj.remove("state"))
            .expect("review snapshot");
        if !advance && !refresh && !state["currentBatch"].is_null() {
            return Ok(json!({ "ok": true, "data": state }));
        }
        let prefs = &state["preferences"];
        if prefs["media"].as_str() == Some("novels") {
            state["error"] = json!(NOVELS_UNSUPPORTED);
            return Ok(json!({ "ok": true, "data": state }));
        }
        let source = if aid == 0 {
            "history"
        } else {
            prefs["source"].as_str().unwrap_or("following")
        };
        let raw = raw.as_object().expect("review snapshot object");
        let seen = if advance {
            offered_ids(raw, source)
        } else {
            HashSet::new()
        };
        let mut candidates = Candidates {
            state: raw,
            limit: batch_limit(raw),
            seen,
            works: Vec::new(),
        };
        if let Err(e) = self.qr_collect(source, aid, &mut candidates).await {
            state["error"] = json!(e.to_string());
            return Ok(json!({ "ok": true, "data": state }));
        }
        let works = candidates.works;
        let mut data = self.qr_local(
            "quick_review.start_batch",
            json!({
                "accountId": aid, "candidates": works, "source": source, "trackSource": true,
                "continueSource": advance, "expectedPreferences": prefs,
                "undoFromBatchId": params["undoFromBatchId"],
                "expectedBatchSeq": raw["batchSeq"], "expectedBatchIndex": raw["batchHistoryIndex"],
            }),
        )?;
        if data["changed"] == json!(true) {
            let ids: HashSet<_> = data["currentBatch"]["workIds"]
                .as_array()
                .into_iter()
                .flatten()
                .filter_map(candidate_id)
                .collect();
            data["works"] = json!(
                works
                    .into_iter()
                    .filter(|w| candidate_id(w).is_some_and(|id| ids.contains(&id)))
                    .collect::<Vec<_>>()
            );
        } else if advance && data["error"].is_string() {
            data["error"] = json!(END_OF_SOURCE);
        }
        data["source"] = json!(source);
        Ok(json!({ "ok": true, "data": data }))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn quick_review_mixed_source_alternates_and_keeps_bookmark_metadata() {
        let mixed = interleave(
            vec![
                json!({"id": 1, "isBookmarked": true}),
                json!({"id": 2, "isBookmarked": true}),
            ],
            vec![json!({"id": 3}), json!({"id": 1}), json!({"id": 4})],
        );
        let state = serde_json::Map::new();
        let mut selected = Candidates {
            state: &state,
            limit: 4,
            seen: HashSet::new(),
            works: vec![],
        };
        selected.add_page(&Value::Array(mixed), false);
        assert_eq!(
            selected
                .works
                .iter()
                .map(|v| v["id"].as_i64().unwrap())
                .collect::<Vec<_>>(),
            [3, 4]
        );
        let state = json!({"preferences":{"filterRead":false}})
            .as_object()
            .unwrap()
            .clone();
        let mut selected = Candidates {
            state: &state,
            limit: 4,
            seen: HashSet::new(),
            works: vec![],
        };
        selected.add_page(
            &Value::Array(interleave(
                vec![json!({"id":1}), json!({"id":2, "isBookmarked":true})],
                vec![json!({"id":2}), json!({"id":3}), json!({"id":4})],
            )),
            false,
        );
        assert_eq!(
            selected
                .works
                .iter()
                .map(|v| v["id"].as_i64().unwrap())
                .collect::<Vec<_>>(),
            [1, 2, 3, 4]
        );
        assert_eq!(selected.works[1]["isBookmarked"], true);
    }
}
