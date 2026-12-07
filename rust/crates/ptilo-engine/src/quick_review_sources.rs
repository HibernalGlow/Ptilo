//! QuickReview candidate sourcing (port of Ptilo `startReview` / `advanceToNextReviewBatch`
//! / `loadFreshReviewBatch` / `collectReviewBookmarks`). Fetches real works asynchronously,
//! then hands candidates to the synchronous `quick_review_store` state machine.

use std::collections::HashSet;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use crate::service::VendorPixivService;

pub const QUICK_REVIEW_SOURCE_METHODS: &[&str] = &["quick_review.start", "quick_review.advance"];
const MAX_FEED_PAGES: usize = 5;
const UNBOUNDED_CAP: usize = 500;
pub const NOVELS_UNSUPPORTED: &str = "小说回顾暂不支持，请在回顾设置中切换为图片。";

fn data_of(v: Value) -> Value {
    v.get("data").cloned().unwrap_or(v)
}

fn work_id(v: &Value) -> Option<String> {
    let raw = v.get("id").or_else(|| v.get("workId"))?;
    let s = match raw {
        Value::String(s) => s.trim().to_string(),
        Value::Number(n) => n.to_string(),
        _ => return None,
    };
    (!s.is_empty()).then_some(s)
}

fn bookmark_cursor(next: &str) -> Option<u64> {
    let tail = next.split("max_bookmark_id=").nth(1)?;
    let digits: String = tail.chars().take_while(char::is_ascii_digit).collect();
    digits.parse().ok()
}

impl VendorPixivService {
    fn qr_local(&self, method: &str, params: Value) -> Result<Value, PtiloError> {
        let out = self.local.try_dispatch(method, &params)?.ok_or_else(|| PtiloError::Internal {
            message: format!("missing local handler for {method}"),
        })?;
        Ok(data_of(out))
    }

    async fn qr_remote(&self, method: &str, params: Value) -> Result<Value, PtiloError> {
        Ok(data_of(Box::pin(self.dispatch_json(method, &params)).await?))
    }

    async fn qr_collect(&self, source: &str, limit: usize, exclude: &HashSet<String>) -> Result<Vec<Value>, PtiloError> {
        let mut out: Vec<Value> = Vec::new();
        let mut seen: HashSet<String> = HashSet::new();
        let mut push = |item: Value, out: &mut Vec<Value>| {
            if let Some(id) = work_id(&item)
                && !exclude.contains(&id)
                && seen.insert(id)
            {
                out.push(item);
            }
        };
        let want_bookmarks = matches!(source, "bookmarks" | "both");
        let want_history = matches!(source, "history" | "both");
        if source == "following" {
            let mut cursor: Option<String> = None;
            for _ in 0..MAX_FEED_PAGES {
                let mut p = json!({});
                if let Some(c) = &cursor {
                    p["cursor"] = json!(c);
                }
                let page = self.qr_remote("feed.following", p).await?;
                for it in page["items"].as_array().cloned().unwrap_or_default() {
                    push(it, &mut out);
                }
                cursor = page["nextCursor"].as_str().map(ToOwned::to_owned);
                if out.len() >= limit || cursor.is_none() {
                    break;
                }
            }
        }
        if want_bookmarks {
            let mut cursor: Option<u64> = None;
            let mut cursors = HashSet::new();
            loop {
                let mut p = json!({});
                if let Some(c) = cursor {
                    p["maxBookmarkId"] = json!(c);
                }
                let page = self.qr_remote("bookmark.list", p).await?;
                for it in page["items"].as_array().cloned().unwrap_or_default() {
                    push(it, &mut out);
                }
                if out.len() >= limit {
                    break;
                }
                match page["nextCursor"].as_str().and_then(bookmark_cursor) {
                    Some(next) if cursors.insert(next) => cursor = Some(next),
                    _ => break,
                }
            }
        }
        if want_history {
            let hist = self.qr_local("history.list", json!({ "limit": UNBOUNDED_CAP }))?;
            for it in hist.as_array().cloned().unwrap_or_default() {
                push(it, &mut out);
            }
        }
        Ok(out)
    }

    /// `quick_review.start` / `quick_review.advance`.
    pub(crate) async fn quick_review_fetch(&self, method: &str, params: &Value) -> Result<Value, PtiloError> {
        let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
        let refresh = params.get("refresh").and_then(Value::as_bool).unwrap_or(false);
        let state = self.qr_local("quick_review.page_state", json!({ "accountId": aid }))?;
        let current_ids: HashSet<String> = state["currentBatch"]["workIds"]
            .as_array()
            .map(|a| a.iter().filter_map(|v| v.as_str().map(ToOwned::to_owned)).collect())
            .unwrap_or_default();

        if method == "quick_review.start" && !refresh && !state["currentBatch"].is_null() {
            return Ok(json!({ "ok": true, "data": state }));
        }
        if method == "quick_review.advance" {
            let stepped = self.qr_local("quick_review.next_saved_batch", json!({ "accountId": aid }))?;
            if stepped["advanced"] == json!(true) {
                return Ok(json!({ "ok": true, "data": stepped }));
            }
        }

        let prefs = &state["preferences"];
        if prefs["media"].as_str() == Some("novels") {
            let mut d = state.clone();
            d["error"] = json!(NOVELS_UNSUPPORTED);
            return Ok(json!({ "ok": true, "data": d }));
        }
        // Guests have no remote feed/bookmarks: fall back to local history like Ptilo.
        let source = if aid == 0 { "history" } else { prefs["source"].as_str().unwrap_or("following") };
        let limit = match prefs["batchSize"].as_i64().unwrap_or(100) {
            0 => UNBOUNDED_CAP,
            n => (n.max(1) as usize).min(UNBOUNDED_CAP),
        };
        let exclude = if method == "quick_review.advance" { current_ids } else { HashSet::new() };

        let works = match self.qr_collect(source, limit, &exclude).await {
            Ok(w) => w,
            Err(e) => {
                let mut d = state.clone();
                d["error"] = json!(format!("{e}"));
                return Ok(json!({ "ok": true, "data": d }));
            }
        };
        let candidates: Vec<Value> = works
            .iter()
            .filter_map(|w| {
                let id = work_id(w)?;
                let page_count = w
                    .get("pageCount")
                    .or_else(|| w.get("page_count"))
                    .and_then(Value::as_u64)
                    .unwrap_or(1);
                let is_bookmarked = w
                    .get("isBookmarked")
                    .or_else(|| w.get("is_bookmarked"))
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                Some(json!({
                    "id": id,
                    "pageCount": page_count,
                    "isBookmarked": is_bookmarked,
                }))
            })
            .collect();
        let mut d = self.qr_local(
            "quick_review.start_batch",
            json!({ "accountId": aid, "candidates": candidates }),
        )?;
        let batch: HashSet<String> = d["currentBatch"]["workIds"]
            .as_array()
            .map(|a| a.iter().filter_map(|v| v.as_str().map(ToOwned::to_owned)).collect())
            .unwrap_or_default();
        d["works"] = Value::Array(
            works.into_iter().filter(|w| work_id(w).is_some_and(|id| batch.contains(&id))).collect(),
        );
        d["source"] = json!(source);
        Ok(json!({ "ok": true, "data": d }))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_bookmark_cursor() {
        assert_eq!(
            bookmark_cursor("https://app-api.pixiv.net/v1/user/bookmarks/illust?user_id=1&restrict=public&max_bookmark_id=12345"),
            Some(12345)
        );
        assert_eq!(bookmark_cursor("https://x/?offset=30"), None);
    }

    #[test]
    fn work_id_accepts_numeric_and_string() {
        assert_eq!(work_id(&json!({"id": 84})), Some("84".into()));
        assert_eq!(work_id(&json!({"workId": "9"})), Some("9".into()));
        assert_eq!(work_id(&json!({"title": "x"})), None);
    }
}
