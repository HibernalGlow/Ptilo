use super::*;

impl VendorPixivService {
    pub(crate) async fn dispatch_bookmark(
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
                let tags: Vec<String> = params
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
                let tags_cloned = tags.clone();
                self.call_with_refresh(async move |api| {
                    let tag_refs: Vec<&str> = tags_cloned.iter().map(String::as_str).collect();
                    let arg = (!tag_refs.is_empty()).then_some(tag_refs.as_slice());
                    api.illust_bookmark_add(illust_id, Some(restrict), arg)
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
                if !tags.is_empty() {
                    row["tags"] = json!(tags);
                    row["tagDetails"] = Value::Array(
                        tags.iter()
                            .map(|t| json!({ "name": t, "translatedName": Value::Null }))
                            .collect(),
                    );
                }
                let _ = self.local.try_dispatch(
                    "mirror.upsert_batch",
                    &json!({ "shelfKey": shelf, "accountId":owner, "items": [row] }),
                );
                self.cache
                    .invalidate_prefix(&format!("illust:{illust_id}:"))
                    .await;
                Ok(envelope(json!({
                    "illustId": illust_id,
                    "bookmarked": true,
                    "restrict": restrict,
                    "tags": tags,
                })))
            }
            "bookmark.detail_tags" => {
                let illust_id = required_u64(params, "illustId")?;
                let resp = self
                    .call_with_refresh(async |api| api.illust_bookmark_detail(illust_id).await)
                    .await?;
                let raw = unwrap_api_data(resp, "bookmark.detail_tags")?;
                let detail = raw.bookmark_detail;
                let (is_bookmarked, restrict, tags): (bool, String, Vec<Value>) = match detail {
                    Some(d) => (
                        d.is_bookmarked,
                        d.restrict.unwrap_or_else(|| "public".to_string()),
                        d.tags
                            .into_iter()
                            .map(|t| {
                                json!({
                                    "name": t.name,
                                    "isRegistered": t.is_registered.unwrap_or(false),
                                })
                            })
                            .collect(),
                    ),
                    None => (false, "public".to_string(), Vec::new()),
                };
                Ok(envelope(json!({
                    "illustId": illust_id,
                    "isBookmarked": is_bookmarked,
                    "restrict": restrict,
                    "tags": tags,
                })))
            }
            "bookmark.tags.list" => {
                let restrict = params
                    .get("restrict")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .unwrap_or("public");
                let offset = params
                    .get("offset")
                    .and_then(Value::as_u64)
                    .map(|n| n as u32);
                let resp = self
                    .call_with_refresh(async |api| {
                        let uid = api
                            .user_id()
                            .await
                            .ok_or_else(|| PixivError::Auth("not authenticated".into()))?;
                        api.user_bookmark_tags_illust_page(uid, Some(restrict), offset)
                            .await
                    })
                    .await?;
                let data = unwrap_api_data(resp, "bookmark.tags.list")?;
                let tags: Vec<Value> = data
                    .get("bookmark_tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(|item| {
                                let name = item.get("name").and_then(Value::as_str)?.trim();
                                if name.is_empty() {
                                    return None;
                                }
                                Some(json!({
                                    "name": name,
                                    "count": item.get("count").and_then(Value::as_u64).unwrap_or(0),
                                }))
                            })
                            .collect()
                    })
                    .unwrap_or_default();
                let next_url = data.get("next_url").and_then(Value::as_str);
                let next_offset = next_url.and_then(|u| {
                    pixiv_client::models::common::parse_next_url(u)?
                        .get("offset")?
                        .parse::<u32>()
                        .ok()
                });
                Ok(envelope(json!({
                    "restrict": restrict,
                    "tags": tags,
                    "nextOffset": next_offset,
                    "nextUrl": next_url,
                })))
            }
            "bookmark.tag.rename" | "bookmark.tag.delete" => {
                self.dispatch_bookmark_tag_mutation(method == "bookmark.tag.rename", params)
                    .await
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

    async fn dispatch_bookmark_tag_mutation(
        &self,
        is_rename: bool,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let from_tag = if is_rename {
            required_str(params, "fromTag")?
        } else {
            params
                .get("tag")
                .or_else(|| params.get("fromTag"))
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing required string parameter: tag".into(),
                })?
        };
        let to_tag = if is_rename {
            Some(required_str(params, "toTag")?.to_string())
        } else {
            None
        };
        let restrict = params
            .get("restrict")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or("public");
        let explicit_ids: Vec<u64> = params
            .get("illustIds")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| v.as_u64().or_else(|| v.as_str()?.parse().ok()))
                    .collect()
            })
            .unwrap_or_default();

        let target_ids = if !explicit_ids.is_empty() {
            explicit_ids
        } else {
            let mut collected = Vec::new();
            let mut cursor: Option<u64> = None;
            for _ in 0..20 {
                let page_cursor = cursor;
                let tag_owned = from_tag.to_string();
                let resp = self
                    .call_with_refresh(async move |api| {
                        let uid = api
                            .user_id()
                            .await
                            .ok_or_else(|| PixivError::Auth("not authenticated".into()))?;
                        api.user_bookmarks_illust(
                            uid,
                            Some(restrict),
                            page_cursor,
                            Some(&tag_owned),
                        )
                        .await
                    })
                    .await?;
                let data = unwrap_api_data(resp, "bookmark.tag.scan")?;
                for ill in &data.illusts {
                    collected.push(ill.id);
                }
                let next = data
                    .next_url
                    .as_deref()
                    .and_then(crate::quick_review_sources::bookmark_cursor);
                if next.is_none() || next == cursor {
                    break;
                }
                cursor = next;
            }
            collected
        };

        let mut updated_ids = Vec::new();
        let mut failed_ids = Vec::new();
        for illust_id in target_ids {
            let detail_res = self
                .call_with_refresh(async |api| api.illust_bookmark_detail(illust_id).await)
                .await;
            let Ok(resp) = detail_res else {
                failed_ids.push(illust_id);
                continue;
            };
            let Some(detail) = resp.data.and_then(|d| d.bookmark_detail) else {
                failed_ids.push(illust_id);
                continue;
            };
            if !detail.is_bookmarked {
                continue;
            }
            let live_restrict = detail
                .restrict
                .as_deref()
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .unwrap_or(restrict)
                .to_string();
            let mut next_tags: Vec<String> = detail
                .tags
                .into_iter()
                .filter(|t| t.is_registered.unwrap_or(false))
                .map(|t| t.name.trim().to_string())
                .filter(|name| !name.is_empty() && name != from_tag)
                .collect();
            if let Some(ref replacement) = to_tag
                && !next_tags.iter().any(|t| t == replacement)
            {
                next_tags.push(replacement.clone());
            }
            let tags_for_req = next_tags.clone();
            let restrict_for_req = live_restrict.clone();
            let write_res = self
                .call_with_refresh(async move |api| {
                    let refs: Vec<&str> = tags_for_req.iter().map(String::as_str).collect();
                    let arg = (!refs.is_empty()).then_some(refs.as_slice());
                    api.illust_bookmark_add(illust_id, Some(&restrict_for_req), arg)
                        .await
                })
                .await;
            match write_res {
                Ok(_) => {
                    self.cache
                        .invalidate_prefix(&format!("illust:{illust_id}:"))
                        .await;
                    updated_ids.push(illust_id);
                }
                Err(_) => failed_ids.push(illust_id),
            }
        }
        Ok(envelope(json!({
            "action": if is_rename { "rename" } else { "delete" },
            "fromTag": from_tag,
            "toTag": to_tag,
            "restrict": restrict,
            "updatedCount": updated_ids.len(),
            "updatedIllustIds": updated_ids,
            "failedIds": failed_ids,
        })))
    }
}
