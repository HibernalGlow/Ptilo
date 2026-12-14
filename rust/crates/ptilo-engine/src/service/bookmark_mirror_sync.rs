//! `mirror.sync`：公开/悄悄两架镜像的网络翻页循环。
//! 删除与安全规则（全量按 ID 清理、增量表头顺序校验、连续两次空响应才清空）
//! 全部由 `bookmark_mirror::sync` 状态机裁决，这里只负责翻页并如实上报事实。

use pixiv_client::PixivError;
use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::{VendorPixivService, envelope, unwrap_api_data};
use crate::mapper;

/// 全量扫描的翻页上限，防止异常 next_url 造成死循环。
const MAX_FULL_PAGES: usize = 2_000;

fn needs_sync(state: &Value, now: i64) -> Option<bool> {
    let age = |key: &str| now.saturating_sub(state[key].as_i64().unwrap_or(0));
    if state["firstCompletedAt"].as_i64().unwrap_or(0) == 0
        || state["status"] != "READY"
        || age("lastFullSweepAt") >= 14 * 86_400_000
    {
        Some(true)
    } else if age("lastSyncedAt") >= 6 * 3_600_000 {
        Some(false)
    } else {
        None
    }
}

impl VendorPixivService {
    pub(crate) async fn mirror_sync(&self, params: &Value) -> Result<Value, PtiloError> {
        let account = self
            .local
            .load_active_account()?
            .ok_or_else(|| PtiloError::InvalidArgument {
                message: "Sign in to sync Pixiv bookmarks".into(),
            })?
            .user_id;
        if params["accountId"]
            .as_u64()
            .is_some_and(|expected| expected != account)
        {
            return Err(PtiloError::InvalidArgument {
                message: "Mirror account changed".into(),
            });
        }
        let _run = self.local.mirror_run.lock().await;
        let restricts: Vec<&str> = match params.get("restrict").and_then(Value::as_str) {
            Some("public") => vec!["public"],
            Some("private") => vec!["private"],
            _ => vec!["public", "private"],
        };
        let mut reports = Vec::with_capacity(restricts.len());
        for restrict in restricts {
            let shelf = format!("illust_{restrict}");
            let state = self.local_mirror(
                "mirror.state",
                json!({"shelfKey":shelf,"accountId":account}),
            )?;
            let full = match params["mode"].as_str() {
                Some("auto") => match needs_sync(&state["data"], self.local.clock_now_ms()) {
                    Some(full) => full,
                    None => {
                        reports.push(json!({"shelfKey":shelf,"action":"fresh"}));
                        continue;
                    }
                },
                Some("full") => true,
                _ => false,
            };
            let mut report = self.mirror_sync_shelf(restrict, full, account).await?;
            if report["action"] == "empty_pending" && full {
                report = self.mirror_sync_shelf(restrict, true, account).await?;
            }
            reports.push(report);
        }
        Ok(envelope(json!({ "shelves": reports })))
    }

    async fn mirror_sync_shelf(
        &self,
        restrict: &str,
        full: bool,
        account: u64,
    ) -> Result<Value, PtiloError> {
        let shelf = format!("illust_{restrict}");
        let mode = if full { "full" } else { "incremental" };
        let start = self.local_mirror(
            "mirror.sync_begin",
            json!({ "shelfKey": shelf, "mode": mode, "accountId": account }),
        )?;

        let mut cursor = start["data"]["nextBookmarkId"].as_u64();
        let mut head_ids: Vec<i64> = Vec::new();
        let mut first = cursor.is_none();
        let mut empty_response = false;
        let mut complete = false;
        let mut pages = 0usize;
        let failure = loop {
            let page = match self
                .fetch_bookmark_page(restrict, cursor, Some(account))
                .await
            {
                Ok(page) => page,
                Err(err) => break Some(err.to_string()),
            };
            pages += 1;
            let items = page
                .get("items")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            if first {
                head_ids = items.iter().filter_map(item_id).collect();
                empty_response = items.is_empty();
                first = false;
            }
            let next = page["nextBookmarkId"].as_u64();
            if (next.is_some() && items.is_empty())
                || items.iter().any(|it| item_id(it).is_none())
                || next.zip(cursor).is_some_and(|(n, prev)| n >= prev)
            {
                break Some("Invalid Pixiv bookmark page".to_owned());
            }
            if let Err(err) = self.local_mirror(
                "mirror.sync_page",
                json!({ "shelfKey": shelf, "items": items, "accountId":account,
                    "nextBookmarkId": if full { next } else { None } }),
            ) {
                break Some(err.to_string());
            }
            match next {
                None => {
                    complete = true;
                    break None;
                }
                // 增量只看表头首页；全量一直翻到 next_url 为空。
                Some(_) if !full => break None,
                Some(_) if pages >= MAX_FULL_PAGES => break None,
                Some(n) => cursor = Some(n),
            }
        };

        let finish = json!({
            "shelfKey": shelf,
            "accountId":account,
            "complete": complete,
            "emptyResponse": empty_response,
            "headIds": head_ids,
            "error": failure.unwrap_or_default(),
        });
        let out = self.local_mirror("mirror.sync_finish", finish)?;
        let mut data = out.get("data").cloned().unwrap_or(out);
        if let Some(obj) = data.as_object_mut() {
            obj.insert("pages".into(), json!(pages));
            obj.insert("mode".into(), json!(mode));
        }
        Ok(data)
    }

    pub(crate) async fn bookmark_list(&self, params: &Value) -> Result<Value, PtiloError> {
        let restrict = if params["restrict"] == "private" {
            "private"
        } else {
            "public"
        };
        let tag = params
            .get("tag")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty());
        self.fetch_bookmark_page_with_tag(
            restrict,
            params["maxBookmarkId"].as_u64(),
            params["accountId"].as_u64(),
            tag,
        )
        .await
        .map(envelope)
    }

    async fn fetch_bookmark_page(
        &self,
        restrict: &str,
        max_id: Option<u64>,
        account: Option<u64>,
    ) -> Result<Value, PtiloError> {
        self.fetch_bookmark_page_with_tag(restrict, max_id, account, None)
            .await
    }

    async fn fetch_bookmark_page_with_tag(
        &self,
        restrict: &str,
        max_id: Option<u64>,
        account: Option<u64>,
        tag: Option<&str>,
    ) -> Result<Value, PtiloError> {
        let tag_owned = tag.map(ToOwned::to_owned);
        let resp = self
            .call_with_refresh(async move |api| {
                let uid = api
                    .user_id()
                    .await
                    .ok_or_else(|| PixivError::Auth("not authenticated".into()))?;
                if account.is_some_and(|id| id != uid) {
                    return Err(PixivError::Auth("Mirror account changed".into()));
                }
                api.user_bookmarks_illust(uid, Some(restrict), max_id, tag_owned.as_deref())
                    .await
            })
            .await?;
        let data = unwrap_api_data(resp, "mirror.sync")?;
        for illust in &data.illusts {
            crate::dictionary_enrichment::record_pixiv_illust_tags(&self.local.dictionary, illust);
        }
        let mut page = mapper::map_paged_illusts(&data.illusts, data.next_url.as_deref());
        if let Some(url) = data.next_url.as_deref().filter(|s| !s.is_empty()) {
            let next = crate::quick_review_sources::bookmark_cursor(url)
                .filter(|n| *n > 0 && max_id.is_none_or(|prev| *n < prev))
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "Invalid Pixiv bookmark cursor".into(),
                })?;
            page["nextBookmarkId"] = json!(next);
        }
        Ok(page)
    }

    fn local_mirror(&self, method: &str, params: Value) -> Result<Value, PtiloError> {
        self.local
            .try_dispatch(method, &params)?
            .ok_or_else(|| PtiloError::Internal {
                message: format!("missing local handler for {method}"),
            })
    }
}

fn item_id(item: &Value) -> Option<i64> {
    let v = item.get("targetId").or_else(|| item.get("id"))?;
    v.as_i64()
        .or_else(|| v.as_str().and_then(|s| s.parse().ok()))
        .filter(|id| *id > 0)
}
