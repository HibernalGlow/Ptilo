use pixiv_client::PixivError;
use pixiv_client::models::{illust::Illust, novel::Novel, user::UserPreview};
use serde::Deserialize;

use super::*;
use crate::mapper;
use crate::pixiv_feed_reads::continuation;
use crate::service::{VendorPixivService, current_unix_ms, envelope};
use ptilo_storage::recommendation_history_repo::SYNCED_RECOMMENDATION_PLACEHOLDER;

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FeedRequest {
    account_id: i64,
    recommendation_type: RecommendationType,
    batch_id: Option<String>,
    offset: Option<i64>,
    #[serde(default)]
    refresh: bool,
    #[serde(default)]
    on_enter: bool,
    #[serde(default)]
    continue_history: bool,
}

enum FeedStep {
    Saved(Batch, i64),
    Network(Option<Batch>),
}

fn plan(conn: &Connection, request: &FeedRequest) -> Result<FeedStep, PtiloError> {
    let account = checked_account(conn, Some(request.account_id))?;
    let read = History::new(conn, account);
    let kind = request.recommendation_type;
    let offset = request.offset.unwrap_or(0).max(0);
    if request.continue_history {
        let batch = request
            .batch_id
            .as_deref()
            .map(|id| read.batch(id))
            .transpose()?
            .flatten()
            .filter(|batch| {
                batch.recommendation_type == kind
                    && kind != RecommendationType::Manga
                    && batch.item_count == offset
                    && batch.next_cursor.is_some()
            })
            .ok_or_else(|| {
                invalid("the saved recommendation batch cannot be continued at this offset")
            })?;
        return Ok(FeedStep::Network(Some(batch)));
    }
    if request.refresh
        || (request.on_enter
            && kind == RecommendationType::Artist
            && setting_bool(conn, "browsing.recommendedArtistsRefreshOnEnter", false)?)
    {
        return Ok(FeedStep::Network(None));
    }
    if let Some(id) = &request.batch_id {
        let batch = read
            .batch(id)?
            .filter(|batch| batch.recommendation_type == kind)
            .ok_or_else(|| invalid("recommendation continuation batch not found"))?;
        if offset == batch.item_count && batch.next_cursor.is_some() {
            return Ok(FeedStep::Network(Some(batch)));
        }
        return Ok(FeedStep::Saved(batch, offset));
    }
    // Archive sync can introduce newer ID-only batches. Restore a displayable
    // feed first, while keeping those batches accessible from history.
    if let Some(batch) = read.latest_displayable_feed(kind)? {
        return Ok(FeedStep::Saved(batch, 0));
    }
    let batch = read.list(&[kind], None, 0, 1)?.pop();
    Ok(match batch {
        Some(batch) if batch.item_count > 0 || batch.next_cursor.is_some() => {
            FeedStep::Saved(batch, 0)
        }
        _ => FeedStep::Network(None),
    })
}

fn saved(read: &History<'_>, batch: &Batch, offset: i64, limit: i64) -> Result<Value, PtiloError> {
    let items = read.items(&batch.id, offset, limit)?;
    let end = offset.saturating_add(items.len() as i64);
    Ok(envelope(json!({"batchId":batch.id,"items":items,
        "nextOffset":(end < batch.item_count || batch.next_cursor.is_some()).then_some(end)})))
}

impl VendorPixivService {
    pub(crate) async fn recommendation_feed(&self, args: &Value) -> Result<Value, PtiloError> {
        let request: FeedRequest = from_value(args)?;
        let limit = page_limit(args, 30);
        let step = self.local.with_conn(|conn| plan(conn, &request))?;
        if let FeedStep::Saved(batch, offset) = step {
            return self.local.with_conn(|conn| {
                let account = checked_account(conn, Some(request.account_id))?;
                saved(&History::new(conn, account), &batch, offset, limit)
            });
        }
        let FeedStep::Network(previous) = step else {
            unreachable!()
        };
        let request_cursor = previous
            .as_ref()
            .and_then(|batch| batch.next_cursor.clone());
        let (items, next_cursor) = self
            .recommendation_remote(
                request.account_id,
                request.recommendation_type,
                request_cursor.as_deref(),
            )
            .await?;
        self.local.with_conn(|conn| {
            let tx = Transaction::new_unchecked(conn, TransactionBehavior::Immediate)
                .map_err(sql_error)?;
            let account = checked_account(&tx, Some(request.account_id))?;
            let page = SavePage {
                recommendation_type: request.recommendation_type,
                batch_id: previous.as_ref().map(|batch| batch.id.clone()),
                request_cursor,
                next_cursor,
                items,
            };
            let batch = save_page(
                &HistoryWrite::new(&tx, account),
                page,
                retention(&tx)?,
                current_unix_ms(),
            )?;
            let result = saved(
                &History::new(&tx, account),
                &batch,
                previous.map_or(0, |batch| batch.item_count),
                limit,
            )?;
            tx.commit().map_err(sql_error)?;
            Ok(result)
        })
    }

    async fn recommendation_remote(
        &self,
        account: i64,
        kind: RecommendationType,
        cursor: Option<&str>,
    ) -> Result<(Vec<Value>, Option<String>), PtiloError> {
        let path = match kind {
            RecommendationType::Illust | RecommendationType::Manga => "/v1/illust/recommended",
            RecommendationType::Novel => "/v1/novel/recommended",
            RecommendationType::Artist => "/v1/user/recommended",
        };
        let initial = match kind {
            RecommendationType::Illust | RecommendationType::Manga => vec![
                ("content_type", kind.as_str()),
                ("include_ranking_illusts", "true"),
            ],
            _ => vec![("filter", "for_ios")],
        };
        let pairs = cursor
            .map(|cursor| continuation(cursor, path))
            .transpose()?;
        let query = pairs
            .as_ref()
            .map(|pairs| {
                pairs
                    .iter()
                    .map(|(k, v)| (k.as_str(), v.as_str()))
                    .collect()
            })
            .unwrap_or(initial);
        let result: Value = self
            .session
            .call_authenticated(&self.local, async |api| {
                if api.user_id().await != Some(account as u64) {
                    return Err(account_changed());
                }
                self.web
                    .read_json(
                        &self.local,
                        api.access_token().await.as_deref(),
                        path,
                        &query,
                    )
                    .await
            })
            .await?;
        let next = result["next_url"].as_str().map(str::to_owned);
        let items = match kind {
            RecommendationType::Illust | RecommendationType::Manga => {
                from_value::<Vec<Illust>>(&result["illusts"])?
                    .iter()
                    .map(mapper::map_illust_summary)
                    .collect()
            }
            RecommendationType::Novel => from_value::<Vec<Novel>>(&result["novels"])?
                .iter()
                .map(mapper::map_novel_summary)
                .collect(),
            RecommendationType::Artist => from_value::<Vec<UserPreview>>(&result["user_previews"])?
                .iter()
                .filter_map(map_artist)
                .collect(),
        };
        Ok((items, next))
    }

    pub(crate) async fn recommendation_bookmark(&self, args: &Value) -> Result<Value, PtiloError> {
        let account = args["accountId"]
            .as_i64()
            .ok_or_else(|| invalid("missing accountId"))?;
        let work = args["anchorArtworkId"]
            .as_u64()
            .filter(|id| *id > 0)
            .ok_or_else(|| invalid("missing anchorArtworkId"))?;
        let restrict = args
            .get("restrict")
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or("public");
        self.local
            .with_conn(|conn| checked_account(conn, Some(account)))?;
        self.session
            .call_authenticated(&self.local, async |api| {
                if api.user_id().await != Some(account as u64) {
                    return Err(account_changed());
                }
                api.illust_bookmark_add(work, Some(restrict), None).await
            })
            .await?;
        self.cache
            .invalidate_prefix(&format!("illust:{work}:"))
            .await;
        Ok(envelope(json!({"bookmarked":true})))
    }

    /// Called only after a successful bookmark action originating in the recommendation stream.
    pub(crate) async fn recommendation_related(&self, args: &Value) -> Result<Value, PtiloError> {
        let account = args["accountId"]
            .as_i64()
            .ok_or_else(|| invalid("missing accountId"))?;
        let anchor = args["anchorArtworkId"]
            .as_i64()
            .filter(|id| *id > 0)
            .ok_or_else(|| invalid("missing anchorArtworkId"))?;
        let id = required_str(args, "batchId")?;
        let eligible = self.local.with_conn(|conn| {
            checked_account(conn, Some(account))?;
            Ok(
                setting_bool(conn, "browsing.insertRelatedOnBookmark", true)?
                    && History::new(conn, account).batch(id)?.is_some_and(|batch| {
                        matches!(
                            batch.recommendation_type,
                            RecommendationType::Illust | RecommendationType::Manga
                        )
                    })
                    && super::anchor_position(conn, id, anchor)?.is_some(),
            )
        })?;
        if !eligible {
            return Ok(envelope(json!({"items":[]})));
        }
        let response = self
            .session
            .call_authenticated(&self.local, async |api| {
                if api.user_id().await != Some(account as u64) {
                    return Err(account_changed());
                }
                api.illust_related(anchor as u64).await
            })
            .await?;
        let result = response
            .data
            .ok_or_else(|| invalid("missing related illustrations"))?;
        let items: Vec<Value> = result
            .illusts
            .iter()
            .map(mapper::map_illust_summary)
            .collect();
        self.local.with_conn(|conn| {
            let tx = Transaction::new_unchecked(conn, TransactionBehavior::Immediate)
                .map_err(sql_error)?;
            checked_account(&tx, Some(account))?;
            let Some(position) = super::anchor_position(&tx, id, anchor)? else {
                return Ok(envelope(json!({"items":[]})));
            };
            let count = HistoryWrite::new(&tx, account).insert_related(
                id,
                anchor,
                &items,
                current_unix_ms(),
            )?;
            let items = if count == 0 {
                vec![]
            } else {
                History::new(&tx, account).items(id, position + 1, count as i64)?
            };
            tx.commit().map_err(sql_error)?;
            Ok(envelope(json!({"items":items})))
        })
    }

    pub(crate) async fn recommendation_hydrate(&self, args: &Value) -> Result<Value, PtiloError> {
        let account = args["accountId"]
            .as_i64()
            .ok_or_else(|| invalid("missing accountId"))?;
        let id = required_str(args, "batchId")?;
        let offset = args["offset"].as_i64().unwrap_or(0).max(0);
        let limit = page_limit(args, 12).min(24);
        let (kind, items) = self.local.with_conn(|conn| {
            let read = History::new(conn, checked_account(conn, Some(account))?);
            let batch = read
                .batch(id)?
                .ok_or_else(|| invalid("recommendation batch not found"))?;
            Ok((batch.recommendation_type, read.items(id, offset, limit)?))
        })?;
        use futures_util::stream::{self, StreamExt};
        let hydrated = stream::iter(
            items
                .into_iter()
                .filter(|item| item["type"] == SYNCED_RECOMMENDATION_PLACEHOLDER),
        )
        .filter_map(|item| async move {
            let work = item["id"].as_u64()?;
            match kind {
                RecommendationType::Illust | RecommendationType::Manga => {
                    let result = self
                        .session
                        .call_authenticated(&self.local, async |api| {
                            if api.user_id().await != Some(account as u64) {
                                return Err(account_changed());
                            }
                            api.illust_detail(work).await
                        })
                        .await
                        .ok()?
                        .data?;
                    Some(mapper::map_illust_summary(&result.illust))
                }
                RecommendationType::Novel => {
                    let result = self
                        .session
                        .call_authenticated(&self.local, async |api| {
                            if api.user_id().await != Some(account as u64) {
                                return Err(account_changed());
                            }
                            api.novel_detail(work).await
                        })
                        .await
                        .ok()?
                        .data?;
                    Some(to_snapshot(kind, mapper::map_novel_summary(&result.novel)))
                }
                RecommendationType::Artist => {
                    let result = self
                        .session
                        .call_authenticated(&self.local, async |api| {
                            if api.user_id().await != Some(account as u64) {
                                return Err(account_changed());
                            }
                            api.user_detail(work).await
                        })
                        .await
                        .ok()?
                        .data?;
                    let user = result.user;
                    Some(to_snapshot(
                        kind,
                        json!({"id":user.id,"name":user.name,"account":user.account,
                            "avatarUrl":user.profile_image_urls.and_then(|urls| urls.medium)}),
                    ))
                }
            }
        })
        .collect::<Vec<_>>()
        .await;
        self.local.with_conn(|conn| {
            dispatch(
                conn,
                "hydrate",
                &json!({"accountId":account,"batchId":id,"items":hydrated}),
                current_unix_ms(),
            )?;
            dispatch(
                conn,
                "detail",
                &json!({"accountId":account,"batchId":id,"offset":offset,"limit":limit}),
                current_unix_ms(),
            )
        })
    }
}

fn map_artist(preview: &UserPreview) -> Option<Value> {
    let user = preview.user.as_ref()?;
    Some(json!({"id":user.id,"name":user.name,"account":user.account,
        "avatarUrl":user.profile_image_urls.as_ref().and_then(|urls| urls.medium.as_deref()),"isFollowed":user.is_followed,
        "works":preview.illusts.iter().flatten().map(mapper::map_illust_summary).collect::<Vec<_>>() }))
}

fn account_changed() -> PixivError {
    PixivError::Status(reqwest::StatusCode::CONFLICT)
}

#[cfg(test)]
mod tests {
    use super::super::tests::setup;
    use super::*;
    use ptilo_storage::recommendation_history_repo::SyncedBatch;

    #[test]
    fn feed_restore_prefers_saved_works_over_newer_cloud_references() {
        let mut conn = setup();
        let tx = conn.transaction().unwrap();
        let repo = HistoryWrite::new(&tx, 1);
        let snapshot =
            json!({"id":10,"title":"Saved work","previewUrl":"https://i.pximg.net/saved.jpg"});
        let now = 1_800_000_000_000;
        save_page(
            &repo,
            SavePage {
                recommendation_type: RecommendationType::Illust,
                batch_id: None,
                request_cursor: None,
                next_cursor: None,
                items: vec![snapshot.clone()],
            },
            Retention::new(500, 0),
            now - 1000,
        )
        .unwrap();
        let synced_id = "synced-illust";
        repo.merge_archive(
            RecommendationArchive {
                batches: vec![SyncedBatch {
                    id: synced_id.into(),
                    kind: RecommendationType::Illust,
                    created_at: now,
                    updated_at: now,
                    works: vec![20, 21],
                }],
                ..Default::default()
            },
            now,
        )
        .unwrap();
        tx.commit().unwrap();

        let mut request: FeedRequest = from_value(&json!({
            "accountId":1,"recommendationType":"illust"
        }))
        .unwrap();
        let read = History::new(&conn, 1);
        let FeedStep::Saved(batch, offset) = plan(&conn, &request).unwrap() else {
            panic!("restore should use the saved feed");
        };
        assert_eq!(
            saved(&read, &batch, offset, 30).unwrap()["data"]["items"][0],
            snapshot
        );
        assert_eq!(
            read.list(&[RecommendationType::Illust], None, 0, 1)
                .unwrap()[0]
                .id,
            synced_id
        );

        request.batch_id = Some(synced_id.into());
        let FeedStep::Saved(batch, _) = plan(&conn, &request).unwrap() else {
            panic!("an explicit history batch should remain accessible");
        };
        assert_eq!(batch.id, synced_id);
    }
}
