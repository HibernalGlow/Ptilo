use super::*;

impl VendorPixivService {
    pub(super) async fn dispatch_novel_bookmark(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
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
            let _ = self.local.try_dispatch(
                "mirror.upsert_batch",
                &json!({
                    "shelfKey": shelf,
                    "items": [{ "targetId": id, "bookmarkSeq": current_unix_ms() }],
                }),
            );
        } else {
            let _ = self.local.try_dispatch(
                "mirror.remove_target",
                &json!({ "contentType": "novel", "targetId": id }),
            );
        }
        self.cache.invalidate_prefix(&format!("novel:{id}:")).await;
        Ok(envelope(json!({ "novelId": id, "bookmarked": adding })))
    }
}
