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

impl VendorPixivService {
    pub(crate) async fn mirror_sync(&self, params: &Value) -> Result<Value, PtiloError> {
        let full = params.get("mode").and_then(Value::as_str) == Some("full");
        let restricts: Vec<&str> = match params.get("restrict").and_then(Value::as_str) {
            Some("public") => vec!["public"],
            Some("private") => vec!["private"],
            _ => vec!["public", "private"],
        };
        let mut reports = Vec::with_capacity(restricts.len());
        for restrict in restricts {
            reports.push(self.mirror_sync_shelf(restrict, full).await?);
        }
        Ok(envelope(json!({ "shelves": reports })))
    }

    async fn mirror_sync_shelf(&self, restrict: &str, full: bool) -> Result<Value, PtiloError> {
        let shelf = format!("illust_{restrict}");
        let mode = if full { "full" } else { "incremental" };
        self.local_mirror(
            "mirror.sync_begin",
            json!({ "shelfKey": shelf, "mode": mode }),
        )?;

        let mut cursor: Option<u64> = None;
        let mut head_ids: Vec<i64> = Vec::new();
        let mut first = true;
        let mut empty_response = false;
        let mut complete = false;
        let mut pages = 0usize;
        let failure = loop {
            let page = match self.fetch_bookmark_page(restrict, cursor).await {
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
            if !items.is_empty() {
                self.local_mirror(
                    "mirror.sync_page",
                    json!({ "shelfKey": shelf, "items": items }),
                )?;
            }
            let next = page
                .get("nextCursor")
                .and_then(Value::as_str)
                .and_then(crate::quick_review_sources::bookmark_cursor);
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

    async fn fetch_bookmark_page(
        &self,
        restrict: &str,
        max_id: Option<u64>,
    ) -> Result<Value, PtiloError> {
        let resp = self
            .call_with_refresh(async |api| {
                let uid = api
                    .user_id()
                    .await
                    .ok_or_else(|| PixivError::Auth("not authenticated".into()))?;
                api.user_bookmarks_illust(uid, Some(restrict), max_id, None)
                    .await
            })
            .await?;
        let data = unwrap_api_data(resp, "mirror.sync")?;
        Ok(mapper::map_paged_illusts(
            &data.illusts,
            data.next_url.as_deref(),
        ))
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
