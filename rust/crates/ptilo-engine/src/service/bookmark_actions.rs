use super::*;

impl VendorPixivService {
    pub(super) async fn dispatch_bookmark(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        match method {
            "bookmark.add" => {
                let illust_id = required_u64(params, "illustId")?;
                let owner = self.local.load_active_account()?.map(|a| a.user_id);
                let restrict = params
                    .get("restrict")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .unwrap_or("public");
                self.call_with_refresh(async |api| {
                    api.illust_bookmark_add(illust_id, Some(restrict), None)
                        .await
                })
                .await?;
                // Preserve the visible work immediately, including before the next head scan.
                let shelf = if restrict == "private" {
                    "illust_private"
                } else {
                    "illust_public"
                };
                let now = std::time::SystemTime::now()
                    .duration_since(std::time::UNIX_EPOCH)
                    .map(|d| d.as_millis() as i64)
                    .unwrap_or(0);
                let mut row = params
                    .get("summary")
                    .filter(|v| v.is_object())
                    .cloned()
                    .unwrap_or(json!({}));
                row["targetId"] = json!(illust_id);
                row["bookmarkSeq"] = json!(now);
                let _ = self.local.try_dispatch(
                    "mirror.upsert_batch",
                    &json!({ "shelfKey": shelf, "accountId":owner, "items": [row] }),
                );
                self.cache
                    .invalidate_prefix(&format!("illust:{illust_id}:"))
                    .await;
                Ok(envelope(
                    json!({ "illustId": illust_id, "bookmarked": true }),
                ))
            }
            "bookmark.remove" => {
                let illust_id = required_u64(params, "illustId")?;
                let owner = self.local.load_active_account()?.map(|a| a.user_id);
                self.call_with_refresh(async |api| api.illust_bookmark_delete(illust_id).await)
                    .await?;
                // 服务端确认后跨公开/悄悄两架删除（对齐 Shaft onUnbookmarked）。
                let _ = self.local.try_dispatch(
                    "mirror.remove_target",
                    &json!({ "contentType": "illust", "targetId": illust_id, "accountId":owner }),
                );
                self.cache
                    .invalidate_prefix(&format!("illust:{illust_id}:"))
                    .await;
                Ok(envelope(
                    json!({ "illustId": illust_id, "bookmarked": false }),
                ))
            }
            "novel.bookmarks.add" | "novel.bookmarks.remove" => {
                let id = required_u64(params, "novelId")?;
                let adding = method == "novel.bookmarks.add";
                let restrict = params
                    .get("restrict")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|value| !value.is_empty())
                    .unwrap_or("public");
                self.call_with_refresh(async |api| {
                    let id_value = id.to_string();
                    let mut form = vec![("novel_id", id_value.as_str())];
                    let path = if adding {
                        form.push(("restrict", restrict));
                        "/v2/novel/bookmark/add"
                    } else {
                        "/v1/novel/bookmark/delete"
                    };
                    self.web
                        .post_form(
                            &self.local,
                            api.access_token().await.as_deref(),
                            path,
                            &form,
                        )
                        .await
                })
                .await?;
                if adding {
                    let shelf = if restrict == "private" {
                        "novel_private"
                    } else {
                        "novel_public"
                    };
                    let _ = self.local.try_dispatch("mirror.upsert_batch", &json!({
                        "shelfKey": shelf, "items": [{ "targetId": id, "bookmarkSeq": current_unix_ms() }],
                    }));
                } else {
                    let _ = self.local.try_dispatch(
                        "mirror.remove_target",
                        &json!({
                            "contentType": "novel", "targetId": id,
                        }),
                    );
                }
                self.cache.invalidate_prefix(&format!("novel:{id}:")).await;
                Ok(envelope(json!({ "novelId": id, "bookmarked": adding })))
            }
            _ => unreachable!("bookmark dispatcher received an unsupported method"),
        }
    }
}
