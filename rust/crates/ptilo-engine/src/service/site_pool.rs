use super::*;
mod tag_exchange;
use ptilo_storage::{LocalCollectedArtworkRow, SqliteLocalPoolRepository};
use rusqlite::OptionalExtension;
use std::collections::{BTreeMap, HashSet};

impl VendorPixivService {
    pub(super) async fn dispatch_site_or_media(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        if let Some(res) = crate::dictionary_rpc::try_dispatch_async(self, method, params).await {
            return res;
        }
        if matches!(
            method,
            "bookmark.detail_tags"
                | "bookmark.tags.list"
                | "bookmark.tag.rename"
                | "bookmark.tag.delete"
        ) {
            return self.dispatch_bookmark(method, params).await;
        }
        if let Some(res) = crate::unified_bookmarks::try_dispatch_async(self, method, params).await
        {
            return res;
        }
        if let Some(res) = crate::agent_ops::try_dispatch_async(self, method, params).await {
            return res;
        }
        if method == "pool.collect" && params.get("items").is_some() {
            return collect(&self.local, params).map(envelope);
        }
        if method == "booru.tag_candidates" {
            let credentials = self.external_site_credentials(params, "danbooru");
            return tag_exchange::candidates_with_dict(&self.local.dictionary, params, &credentials)
                .await
                .map(envelope);
        }
        if method == "tags.sites.sync_all" {
            return sync_all_site_tags(&self.local, params).map(envelope);
        }
        if method == "tags.sites.export_file" {
            return export_site_tags_file(&self.local, params).map(envelope);
        }
        if method == "tags.sites.import_file" {
            return import_site_tags_file(&self.local, params).map(envelope);
        }
        if method == "booru.save_tag_search" {
            let credentials = self.external_site_credentials(params, "danbooru");
            return tag_exchange::save(params, &credentials).await.map(envelope);
        }
        self.dispatch_media_and_tools(method, params).await
    }
}

fn resolve_site_tags_path(local: &LocalEngine, params: &Value) -> std::path::PathBuf {
    if let Some(p) = params
        .get("path")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        return std::path::PathBuf::from(p);
    }
    crate::search_presets_and_ranking::site_tags::default_site_tags_file_path(local.database_path())
}

fn export_site_tags_file(local: &LocalEngine, params: &Value) -> Result<Value, PtiloError> {
    let path = resolve_site_tags_path(local, params);
    local.with_conn(|conn| {
        crate::search_presets_and_ranking::site_tags::export_to_file(conn, &path)
    })
}

fn import_site_tags_file(local: &LocalEngine, params: &Value) -> Result<Value, PtiloError> {
    let path = resolve_site_tags_path(local, params);
    let replace = params
        .get("replace")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let now = chrono::Utc::now().timestamp_millis();
    local.with_conn(|conn| {
        crate::search_presets_and_ranking::site_tags::import_from_file(conn, &path, replace, now)
    })
}

fn sync_all_site_tags(local: &LocalEngine, params: &Value) -> Result<Value, PtiloError> {
    use crate::search_presets_and_ranking::site_tags::{
        BOORU_SHARED_DIALECT, active_history_sites, default_sync_targets, is_shared_booru_dialect,
        load, normalize_site_id, set,
    };

    let source = normalize_site_id(params["sourceId"].as_str().unwrap_or("pixiv"));
    if source == "all_prisma" {
        return Err(invalid("expected one source"));
    }
    let kind = match params["kind"].as_str().unwrap_or("favorites") {
        k @ ("favorites" | "muted") => k,
        _ => return Err(invalid("unknown tag kind")),
    };
    let share_booru = params
        .get("shareBooruDialect")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let dry_run = params
        .get("dryRun")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let auto_select_first = params
        .get("autoSelectFirst")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let now = chrono::Utc::now().timestamp_millis();

    let (source_tags, history_sites, targets) = local.with_conn(|conn| {
        let tags = load(conn, &source, kind)?;
        let history = active_history_sites(conn);
        let resolved_targets: Vec<String> = if let Some(arr) =
            params.get("targets").and_then(Value::as_array)
        {
            let mut seen = HashSet::new();
            let mut out = Vec::new();
            for raw in arr.iter().filter_map(Value::as_str) {
                let norm = normalize_site_id(raw);
                if norm.is_empty() || norm == "all_prisma" || norm == source {
                    continue;
                }
                let mapped = if share_booru && is_shared_booru_dialect(&norm) {
                    BOORU_SHARED_DIALECT.to_string()
                } else {
                    norm
                };
                if mapped != source && seen.insert(mapped.clone()) {
                    out.push(mapped);
                }
            }
            out
        } else {
            default_sync_targets(conn, &source, share_booru)
        };
        Ok((tags, history, resolved_targets))
    })?;

    let mut results = serde_json::Map::new();
    let mut total_added = 0usize;
    for target in &targets {
        let mut matched = serde_json::Map::new();
        let mut ambiguous = serde_json::Map::new();
        let mut unmatched = Vec::new();
        let mut to_add = Vec::new();
        for tag in &source_tags {
            let candidates = tag_exchange::translate_tag_local(
                Some(&local.dictionary),
                &source,
                target,
                tag,
            );
            if candidates.len() == 1 {
                let chosen = candidates.into_iter().next().unwrap();
                matched.insert(tag.clone(), json!(chosen));
                to_add.push(chosen);
            } else if candidates.len() > 1 {
                let list: Vec<String> = candidates.into_iter().collect();
                if auto_select_first {
                    let chosen = list[0].clone();
                    matched.insert(tag.clone(), json!(chosen));
                    to_add.push(chosen);
                } else {
                    ambiguous.insert(tag.clone(), json!(list));
                }
            } else {
                unmatched.push(tag.clone());
            }
        }
        let (added, total) = local.with_conn(|conn| {
            let mut existing: HashSet<String> = load(conn, target, kind)?.into_iter().collect();
            let mut count = 0usize;
            if !dry_run {
                let tx = conn.unchecked_transaction().map_err(database_error)?;
                for t in &to_add {
                    if existing.insert(t.clone()) {
                        set(&tx, target, kind, t, true, now)?;
                        count += 1;
                    }
                }
                tx.commit().map_err(database_error)?;
            } else {
                for t in &to_add {
                    if existing.insert(t.clone()) {
                        count += 1;
                    }
                }
            }
            Ok((count, existing.len()))
        })?;
        total_added += added;
        results.insert(
            target.clone(),
            json!({
                "added": added,
                "total": total,
                "matched": matched,
                "ambiguous": ambiguous,
                "unmatched": unmatched,
            }),
        );
    }

    Ok(json!({
        "sourceId": source,
        "kind": kind,
        "shareBooruDialect": share_booru,
        "dryRun": dry_run,
        "sourceTagCount": source_tags.len(),
        "historySites": history_sites,
        "targets": targets,
        "totalAdded": total_added,
        "results": results,
    }))
}

fn invalid(message: &str) -> PtiloError {
    PtiloError::InvalidArgument {
        message: message.into(),
    }
}

fn database_error(error: rusqlite::Error) -> PtiloError {
    PtiloError::Internal {
        message: format!("Pool storage: {error}"),
    }
}

fn canonical(source: &str) -> &str {
    source.strip_prefix("booru.").unwrap_or(source)
}

fn collect(local: &LocalEngine, params: &Value) -> Result<Value, PtiloError> {
    let items = params["items"]
        .as_array()
        .ok_or_else(|| invalid("Expected pool items"))?;
    let now = chrono::Utc::now().timestamp_millis();
    local.with_conn(|conn| {
        let transaction = conn.unchecked_transaction().map_err(database_error)?;
        let snapshot = params.get("snapshot").filter(|s|s.is_object());
        let pool_key;
        let pool = if let Some(spec)=snapshot {
            use sha2::{Digest,Sha256};
            if items.is_empty(){return Err(invalid("Empty snapshot"));}
            let site=required_str(params,"sourceId")?;
            let query=spec["query"].as_str().unwrap_or("");
            let name=required_str(spec,"name")?;
            let mut seen=HashSet::new();
            let ids:Vec<_>=items.iter().filter_map(|i|i["nativeId"].as_str()).filter(|id|seen.insert(*id)).collect();
            let identity=json!([site,query,spec["scope"],ids]);
            let digest:String=Sha256::digest(identity.to_string().as_bytes()).iter().map(|b|format!("{b:02x}")).collect();
            pool_key=format!("snapshot:{digest}");
            transaction.execute("INSERT OR IGNORE INTO local_collection_pools
              (poolId,name,sourceId,seedQuery,maxRating,maxPagesPerRun,maxArtworks,autoIntervalMinutes,enabled,status,createdAt,updatedAt)
              VALUES (?1,?2,?3,?4,'sensitive',1,?5,0,0,'IDLE',?6,?6)",
              rusqlite::params![pool_key,name,site,query,ids.len() as i64,now]).map_err(database_error)?;
            pool_key.as_str()
        } else {
            let id=required_str(params,"poolId")?;
            if id.starts_with("snapshot:"){return Err(invalid("Snapshot membership is fixed"));}
            id
        };
        let source: String = transaction
            .query_row(
                "SELECT sourceId FROM local_collection_pools WHERE poolId=?1",
                [pool],
                |row| row.get(0),
            )
            .optional()
            .map_err(database_error)?
            .ok_or_else(|| invalid("Unknown pool"))?;
        if params["sourceId"]
            .as_str()
            .is_some_and(|id| canonical(id) != canonical(&source))
        {
            return Err(invalid("Pool source mismatch"));
        }
        let repo = SqliteLocalPoolRepository::new(&transaction);
        let mut seen = HashSet::new();
        for item in items {
            let id = required_str(item, "nativeId")?.trim();
            if id.is_empty()
                || item["sourceId"]
                    .as_str()
                    .is_some_and(|value| canonical(value) != canonical(&source))
            {
                return Err(invalid("Invalid pool item identity"));
            }
            if !seen.insert(id) {
                continue;
            }
            let (row, tags) = map_item(item, &source, id, now)?;
            let linked_at=if snapshot.is_some(){now - items.len() as i64 + seen.len() as i64}else{now};
            repo.upsert_artwork_with_tags(pool, &row, &tags, linked_at)?;
        }
        let count = repo.count_pool_artworks(pool)?;
        transaction.commit().map_err(database_error)?;
        Ok(json!({"poolId":pool,"collectedCount":seen.len(),"artworkCount":count}))
    })
}

type TaggedRow = (LocalCollectedArtworkRow, Vec<(String, String)>);

fn map_item(item: &Value, source: &str, id: &str, now: i64) -> Result<TaggedRow, PtiloError> {
    let mut tags = BTreeMap::new();
    let mut add = |values: &Value, category: &str| -> Result<(), PtiloError> {
        for value in values
            .as_array()
            .ok_or_else(|| invalid("Expected tag list"))?
        {
            let name = value
                .as_str()
                .ok_or_else(|| invalid("Expected tag name"))?
                .trim();
            if !name.is_empty() {
                tags.insert(name.to_owned(), category.to_owned());
            }
        }
        Ok(())
    };
    if !item["tags"].is_null() {
        add(&item["tags"], "general")?;
    }
    if !item["tagGroups"].is_null() {
        for (kind, names) in item["tagGroups"]
            .as_object()
            .ok_or_else(|| invalid("Expected tag groups"))?
        {
            add(names, kind)?;
        }
    }
    let mut payload = json!({"nativeId":id,"sourceId":source});
    for field in [
        "title",
        "authorName",
        "authorNativeId",
        "uploaderName",
        "rating",
        "primaryFileType",
        "score",
        "totalBookmarks",
        "width",
        "height",
        "fileSize",
        "md5",
        "sourceUrl",
        "originUrl",
        "originalUrl",
        "sampleUrl",
        "previewUrl",
        "publishedAt",
        "isR18",
        "description",
    ] {
        let value = &item[field];
        if value.is_string() || value.is_number() || value.is_boolean() {
            payload[field] = value.clone();
        }
    }
    payload["tags"] = json!(tags.keys().collect::<Vec<_>>());
    payload["tagGroups"] = item["tagGroups"].clone();
    let text = |field: &str| item[field].as_str().unwrap_or_default().to_owned();
    let number = |field: &str| {
        item[field]
            .as_i64()
            .and_then(|value| i32::try_from(value).ok())
            .unwrap_or_default()
    };
    let rating = text("rating");
    let published_at = item["publishedAt"].as_i64().or_else(|| {
        let raw = item["publishedAt"].as_str()?;
        chrono::DateTime::parse_from_rfc3339(raw)
            .map(|date| date.timestamp_millis())
            .ok()
            .or_else(|| {
                chrono::NaiveDateTime::parse_from_str(raw, "%Y-%m-%d %H:%M:%S")
                    .ok()
                    .map(|date| date.and_utc().timestamp_millis())
            })
    });
    let row = LocalCollectedArtworkRow {
        source_id: source.into(),
        native_id: id.into(),
        title: text("title"),
        author_name: text("authorName"),
        rating_severity: match rating.as_str() {
            "general" | "safe" | "g" => 0,
            "sensitive" | "s" | "questionable" | "q" => 1,
            _ => 2,
        },
        rating,
        media_type: item["primaryFileType"].as_str().unwrap_or("image").into(),
        score: number("score"),
        favorite_count: number("totalBookmarks"),
        width: number("width"),
        height: number("height"),
        md5: text("md5"),
        source_url: text("sourceUrl"),
        published_at,
        collected_at: now,
        updated_at: now,
        payload_json: payload.to_string(),
    };
    Ok((row, tags.into_iter().collect()))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn snapshot_round_trip_through_service() {
        let service = VendorPixivService::with_db_path(Path::new(":memory:")).unwrap();
        let saved = service
            .dispatch_json(
                "pool.collect",
                &json!({
                    "engine":"pawchive","sourceId":"pawchive",
                    "snapshot":{"query":"","scope":{"feed":"week"},"name":"week"},
                    "items":[{"nativeId":"s:u:9","score":1},{"nativeId":"s:u:3","score":8}]
                }),
            )
            .await
            .unwrap();
        let id = saved["data"]["poolId"].as_str().unwrap();
        let result = service
            .dispatch_json("pool.query", &json!({"poolId":id}))
            .await
            .unwrap();
        assert_eq!(result["nativeIds"], json!(["s:u:9", "s:u:3"]));
    }

    #[test]
    fn site_pool_preserves_metadata_and_typed_tags() {
        for site in ["gelbooru", "danbooru"] {
            let local = LocalEngine::open(Path::new(":memory:")).unwrap();
            local
                .try_dispatch("pool.create", &json!({"poolId":"test","sourceId":site}))
                .unwrap();
            let item = json!({"nativeId":"42","sourceId":site,"tags":["artist_a","sky"],"tagGroups":{"artist":["artist_a"]},
                "publishedAt":"2021-01-01T00:00:00Z","authorName":"artist_a","primaryFileType":"video",
                "originalUrl":"https://example.org/art.webm","cookie":"excluded","mediaHeaders":{"Cookie":"excluded"}});
            let params = json!({"poolId":"test","sourceId":site,"items":[item,item]});
            for _ in 0..2 {
                let result = collect(&local, &params).unwrap();
                assert_eq!(result["artworkCount"], 1);
                assert_eq!(result["collectedCount"], 1);
            }
            local.with_conn(|conn|{
                let (author,kind,published,raw):(String,String,i64,String)=conn.query_row("SELECT authorName,mediaType,publishedAt,payloadJson FROM local_collected_artworks",[],|row|Ok((row.get(0)?,row.get(1)?,row.get(2)?,row.get(3)?))).unwrap();
                assert_eq!(author,"artist_a");
                assert_eq!(kind,"video");
                assert_eq!(published,1609459200000);
                assert!(!raw.contains("excluded"));
                let saved:Value=serde_json::from_str(&raw).unwrap();
                assert_eq!(saved["originalUrl"],item["originalUrl"]);
                assert_eq!(saved["tagGroups"],item["tagGroups"]);
                let category:String=conn.query_row("SELECT category FROM local_collected_artwork_tags WHERE tagName='artist_a'",[],|row|row.get(0)).unwrap();
                assert_eq!(category,"artist");
                Ok(())
            }).unwrap();
        }
    }

    #[test]
    fn snapshot_order_identity_and_filtering() {
        let local = LocalEngine::open(Path::new(":memory:")).unwrap();
        let mut params = json!({"sourceId":"gelbooru","snapshot":{"query":"sky","scope":"latest","name":"sky"},
          "items":[{"nativeId":"9","tags":["sky"],"score":1},{"nativeId":"2","score":100},{"nativeId":"9"}]});
        let first = collect(&local, &params).unwrap();
        assert_eq!(first["artworkCount"], 2);
        assert_eq!(first, collect(&local, &params).unwrap());
        let pool = first["poolId"].as_str().unwrap();
        local
            .with_conn(|conn| {
                let repo = SqliteLocalPoolRepository::new(conn);
                assert_eq!(repo.query_pool_native_ids(pool, &[], &[])?, ["9", "2"]);
                assert_eq!(
                    repo.query_pool_native_ids(pool, &["sky".into()], &[])?,
                    ["9"]
                );
                Ok(())
            })
            .unwrap();
        params["snapshot"]["scope"] = json!("score_desc");
        assert_ne!(first["poolId"], collect(&local, &params).unwrap()["poolId"]);
    }

    #[test]
    fn site_pool_rolls_back_invalid_batch() {
        let local = LocalEngine::open(Path::new(":memory:")).unwrap();
        local
            .try_dispatch(
                "pool.create",
                &json!({"poolId":"test","sourceId":"gelbooru"}),
            )
            .unwrap();
        assert!(collect(&local,&json!({"poolId":"test","items":[{"nativeId":"2"},{"sourceId":"danbooru","nativeId":"3"}]})).is_err());
        let result = collect(&local, &json!({"poolId":"test","items":[]})).unwrap();
        assert_eq!(result["artworkCount"], 0);
    }
}
