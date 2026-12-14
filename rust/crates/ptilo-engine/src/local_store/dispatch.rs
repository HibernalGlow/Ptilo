use super::*;

impl LocalEngine {
    /// Handles self-owned Rust methods. Returns `Ok(None)` if the method belongs
    /// to remote Pixiv API or an unmigrated legacy domain.
    pub fn try_dispatch(&self, method: &str, params: &Value) -> Result<Option<Value>, PtiloError> {
        if let Some(operation) = method.strip_prefix("bookmark_similarity.") {
            return bookmark_similarity::dispatch(self, operation, params).map(Some);
        }
        if let Some(parity) =
            crate::parity_and_domain::try_dispatch_parity(method, params, self.conn.lock().is_ok())?
        {
            return Ok(Some(parity));
        }
        if let Some(merged) = crate::novel_merge_engine::try_dispatch_novel_merge(method, params)? {
            return Ok(Some(merged));
        }
        if let Some(dict_res) =
            crate::dictionary_rpc::try_dispatch_local(&self.dictionary, method, params)?
        {
            return Ok(Some(dict_res));
        }
        if let Some(bm_res) =
            crate::unified_bookmarks::try_dispatch_local(self, method, params)?
        {
            return Ok(Some(bm_res));
        }
        if let Some(ops_res) = crate::agent_ops::try_dispatch_local(self, method, params)? {
            return Ok(Some(ops_res));
        }
        if method == "tags.map_query" {
            let q = params.get("query").and_then(Value::as_str).unwrap_or("");
            let sid = params
                .get("sourceId")
                .and_then(Value::as_str)
                .unwrap_or("pixiv");
            let eng = params.get("engineType").and_then(Value::as_str);
            return Ok(Some(json!({
                "ok": true,
                "data": crate::discovery_and_tags::map_query_for_source_with_dict(
                    q,
                    sid,
                    eng,
                    Some(&self.dictionary),
                )
            })));
        }
        if let Some(migrated) = crate::dart_migrated::try_dispatch_migrated(method, params)? {
            return Ok(Some(migrated));
        }
        {
            let conn = self.lock_conn()?;
            let ts = self.clock_now_ms();
            if let Some(operation) = method.strip_prefix("recommendation_history.") {
                return crate::recommendation_history::dispatch(&conn, operation, params, ts)
                    .map(Some);
            }
            if let Some(rm) =
                crate::reader_and_mute::try_dispatch_reader_and_mute(&conn, method, params, ts)?
            {
                return Ok(Some(rm));
            }
            if let Some(ss) =
                crate::source_and_search::try_dispatch_source_and_search(&conn, method, params, ts)?
            {
                return Ok(Some(ss));
            }
            if let Some(ai) = crate::artist_identity::store::try_dispatch_artist_identity_local(
                &conn, method, params, ts,
            )? {
                return Ok(Some(ai));
            }
            if let Some(sp) =
                crate::search_presets_and_ranking::try_dispatch_search_presets_and_ranking(
                    &conn, method, params, ts,
                )?
            {
                return Ok(Some(sp));
            }
            if let Some(bm) =
                crate::bookmark_mirror::try_dispatch_bookmark_mirror(&conn, method, params, ts)?
            {
                if method == "mirror.upsert_batch"
                    && let Some(items) = params.get("items").and_then(Value::as_array)
                {
                    crate::dictionary_enrichment::record_pixiv_value_tags(
                        &self.dictionary,
                        items,
                    );
                }
                return Ok(Some(bm));
            }
            if let Some(wr) = crate::workspace_registry::try_dispatch_workspace_registry(
                &conn, method, params, ts,
            )? {
                return Ok(Some(wr));
            }
            if let Some(wq) = crate::workspace_and_query::try_dispatch_workspace_and_query(
                &conn, method, params, ts,
            )? {
                return Ok(Some(wq));
            }
            if let Some(dt) = crate::discovery_and_tags::try_dispatch_discovery_and_tags(
                &conn, method, params, ts,
            )? {
                return Ok(Some(dt));
            }
            if let Some(bd) = crate::booru_download_and_diag::try_dispatch_booru_download_local(
                &conn, method, params, ts,
            )? {
                return Ok(Some(bd));
            }
            if let Some(w4) = crate::external_sites::bulk_and_challenge::try_dispatch_wave4_local(
                &conn, method, params, ts,
            )? {
                return Ok(Some(w4));
            }
            if let Some(ext) = local_extended::try_dispatch_extended_with_dict(
                &conn,
                Some(&self.dictionary),
                method,
                params,
                ts,
            )? {
                let is_network_write = method == "settings.import"
                    || (method == "settings.set"
                        && params
                            .get("key")
                            .and_then(Value::as_str)
                            .is_some_and(|k| k.starts_with("network.")));
                if is_network_write {
                    self.network_settings_version.fetch_add(1, Ordering::AcqRel);
                }
                return Ok(Some(ext));
            }
            if let Some(dse) = crate::desktop_storage_ext::try_dispatch_desktop_storage_ext(
                &conn, method, params, ts,
            )? {
                return Ok(Some(dse));
            }
            if let Some(qr) = crate::quick_review_store::try_dispatch_quick_review_store(
                &conn, method, params, ts,
            )? {
                return Ok(Some(qr));
            }
            if let Some(bs) = crate::workspace_bubbles_state::try_dispatch_bubble_state(
                &conn, method, params, ts,
            )? {
                return Ok(Some(bs));
            }
            if let Some(p1) = crate::p1_domains::try_dispatch_p1_domains(&conn, method, params, ts)?
            {
                return Ok(Some(p1));
            }
            if let Some(p2) = crate::p2_domains::try_dispatch_p2_domains(&conn, method, params, ts)?
            {
                return Ok(Some(p2));
            }
        }
        let out = match method {
            "system.ping" => json!({
                "pong": "true",
                "engine": "venire-single-rust",
                "core": self.facade.ping(),
            }),
            "system.capabilities" => {
                let mut methods: Vec<&str> = SUPPORTED_METHODS.to_vec();
                methods.extend_from_slice(crate::p1_domains::P1_SUPPORTED_METHODS);
                methods.extend_from_slice(crate::quick_review_store::QUICK_REVIEW_STORE_METHODS);
                methods.extend_from_slice(crate::quick_review_sources::QUICK_REVIEW_SOURCE_METHODS);
                methods.extend_from_slice(crate::workspace_bubbles_state::BUBBLE_STATE_METHODS);
                methods.extend_from_slice(crate::workspace_registry::WORKSPACE_REGISTRY_METHODS);
                methods.extend_from_slice(crate::p2_domains::P2_SUPPORTED_METHODS);
                json!({
                    "protocolVersion": "1.1",
                    "backendEngine": "venire-single-rust",
                    "supportedMethods": methods,
                    "mcpToolCount": 31,
                    "gestureTemplateCount": built_in_templates().len(),
                })
            }
            "keep.list" => {
                let conn = self.lock_conn()?;
                let has_scope =
                    params.get("accountId").is_some() || params.get("sourceId").is_some();
                if has_scope {
                    let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                    let src_filter = params.get("sourceId").and_then(Value::as_str);
                    let mut stmt = conn
                        .prepare("SELECT sourceId, nativeId, createdAt FROM ptilo_account_keeps WHERE accountId = ?1 ORDER BY createdAt DESC;")
                        .map_err(sql_err)?;
                    let mut items = Vec::new();
                    for row in stmt
                        .query_map(params![aid], |r| {
                            Ok((
                                r.get::<_, String>(0)?,
                                r.get::<_, String>(1)?,
                                r.get::<_, i64>(2)?,
                            ))
                        })
                        .map_err(sql_err)?
                    {
                        let (sid, nid, ts) = row.map_err(sql_err)?;
                        if let Some(sf) = src_filter
                            && sf != sid
                        {
                            continue;
                        }
                        items.push(json!({ "accountId": aid, "sourceId": sid, "nativeId": nid, "canonicalKey": format!("{sid}:{nid}"), "createdAt": ts }));
                    }
                    envelope(json!({ "items": items }))
                } else {
                    let items = SqliteKeepRepository::new(&conn).list()?;
                    envelope(json!({ "items": items }))
                }
            }
            "keep.add" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv");
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        params
                            .get("artworkId")
                            .and_then(Value::as_i64)
                            .map(|v| v.to_string())
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing artworkId or nativeId".into(),
                    })?;
                let ts = now_ms();
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_account_keeps (accountId, sourceId, nativeId, createdAt) VALUES (?1,?2,?3,?4);",
                    params![aid, sid, native_id, ts],
                )
                .map_err(sql_err)?;
                if aid == 0
                    && sid == "pixiv"
                    && let Ok(id_num) = native_id.parse::<i64>()
                {
                    let _ = SqliteKeepRepository::new(&conn).add(id_num, ts);
                }
                envelope(
                    json!({ "accountId": aid, "sourceId": sid, "nativeId": native_id, "kept": true }),
                )
            }
            "keep.remove" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv");
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        params
                            .get("artworkId")
                            .and_then(Value::as_i64)
                            .map(|v| v.to_string())
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing artworkId or nativeId".into(),
                    })?;
                conn.execute(
                    "DELETE FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                    params![aid, sid, native_id],
                )
                .map_err(sql_err)?;
                if aid == 0
                    && sid == "pixiv"
                    && let Ok(id_num) = native_id.parse::<i64>()
                {
                    let _ = SqliteKeepRepository::new(&conn).remove(id_num);
                }
                envelope(
                    json!({ "accountId": aid, "sourceId": sid, "nativeId": native_id, "kept": false }),
                )
            }
            "keep.toggle" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv");
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        params
                            .get("artworkId")
                            .and_then(Value::as_i64)
                            .map(|v| v.to_string())
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing artworkId or nativeId".into(),
                    })?;
                let exists: i64 = conn
                    .query_row(
                        "SELECT COUNT(*) FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                        params![aid, sid, native_id],
                        |r| r.get(0),
                    )
                    .map_err(sql_err)?;
                let ts = now_ms();
                let kept = if exists > 0 {
                    conn.execute(
                        "DELETE FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                        params![aid, sid, native_id],
                    )
                    .map_err(sql_err)?;
                    if aid == 0
                        && sid == "pixiv"
                        && let Ok(id_num) = native_id.parse::<i64>()
                    {
                        let _ = SqliteKeepRepository::new(&conn).remove(id_num);
                    }
                    false
                } else {
                    conn.execute(
                        "INSERT OR REPLACE INTO ptilo_account_keeps (accountId, sourceId, nativeId, createdAt) VALUES (?1,?2,?3,?4);",
                        params![aid, sid, native_id, ts],
                    )
                    .map_err(sql_err)?;
                    if aid == 0
                        && sid == "pixiv"
                        && let Ok(id_num) = native_id.parse::<i64>()
                    {
                        let _ = SqliteKeepRepository::new(&conn).add(id_num, ts);
                    }
                    true
                };
                envelope(
                    json!({ "accountId": aid, "sourceId": sid, "nativeId": native_id, "kept": kept }),
                )
            }
            "keep.status" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let sid = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("pixiv");
                let native_id = params
                    .get("nativeId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .or_else(|| {
                        params
                            .get("artworkId")
                            .and_then(Value::as_i64)
                            .map(|v| v.to_string())
                    })
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing artworkId or nativeId".into(),
                    })?;
                let exists: i64 = conn
                    .query_row(
                        "SELECT COUNT(*) FROM ptilo_account_keeps WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3;",
                        params![aid, sid, native_id],
                        |r| r.get(0),
                    )
                    .map_err(sql_err)?;
                envelope(
                    json!({ "accountId": aid, "sourceId": sid, "nativeId": native_id, "kept": exists > 0 }),
                )
            }
            "watch_later.list" => {
                let conn = self.lock_conn()?;
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let mut stmt = conn
                    .prepare(
                        "SELECT workId, workType, title, authorName, coverUrl, addedAt \
                         FROM ptilo_account_watch_later WHERE accountId = ?1 ORDER BY addedAt DESC;",
                    )
                    .map_err(sql_err)?;
                let rows = stmt
                    .query_map(params![aid], |r| {
                        Ok(json!({
                            "accountId": aid,
                            "workId": r.get::<_, i64>(0)?,
                            "workType": r.get::<_, String>(1)?,
                            "title": r.get::<_, String>(2)?,
                            "authorName": r.get::<_, String>(3)?,
                            "coverUrl": r.get::<_, String>(4)?,
                            "addedAt": r.get::<_, i64>(5)?,
                        }))
                    })
                    .map_err(sql_err)?;
                let mut items = Vec::new();
                for row in rows {
                    items.push(row.map_err(sql_err)?);
                }
                envelope(Value::Array(items))
            }
            "watch_later.add" => {
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let work_id = req_i64(params, "workId")?;
                let work_type = params
                    .get("workType")
                    .and_then(Value::as_str)
                    .unwrap_or("illust");
                let title = params.get("title").and_then(Value::as_str).unwrap_or("");
                let author = params
                    .get("authorName")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let cover = params.get("coverUrl").and_then(Value::as_str).unwrap_or("");
                let conn = self.lock_conn()?;
                let ts = now_ms();
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_account_watch_later \
                     (accountId, workId, workType, title, authorName, coverUrl, addedAt) \
                     VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7);",
                    params![aid, work_id, work_type, title, author, cover, ts],
                )
                .map_err(sql_err)?;
                if aid == 0 {
                    let _ = conn.execute(
                        "INSERT OR REPLACE INTO ptilo_watch_later (workId, workType, title, authorName, coverUrl, addedAt) VALUES (?1,?2,?3,?4,?5,?6);",
                        params![work_id, work_type, title, author, cover, ts],
                    );
                }
                envelope(json!({ "status": "added", "accountId": aid, "workId": work_id }))
            }
            "watch_later.remove" => {
                let aid = params.get("accountId").and_then(Value::as_i64).unwrap_or(0);
                let work_id = req_i64(params, "workId")?;
                let work_type = params
                    .get("workType")
                    .and_then(Value::as_str)
                    .unwrap_or("illust");
                let conn = self.lock_conn()?;
                conn.execute(
                    "DELETE FROM ptilo_account_watch_later WHERE accountId = ?1 AND workId = ?2 AND workType = ?3;",
                    params![aid, work_id, work_type],
                )
                .map_err(sql_err)?;
                if aid == 0 {
                    let _ = conn.execute(
                        "DELETE FROM ptilo_watch_later WHERE workId = ?1 AND workType = ?2;",
                        params![work_id, work_type],
                    );
                }
                envelope(json!({ "status": "removed", "accountId": aid, "workId": work_id }))
            }
            "mute.list" => {
                let conn = self.lock_conn()?;
                let mut stmt = conn
                    .prepare("SELECT tagName FROM ptilo_muted_tags ORDER BY createdAt DESC;")
                    .map_err(sql_err)?;
                let rows = stmt
                    .query_map([], |r| Ok(json!({ "tagName": r.get::<_, String>(0)? })))
                    .map_err(sql_err)?;
                let mut tags = Vec::new();
                for row in rows {
                    tags.push(row.map_err(sql_err)?);
                }
                let mut u_stmt = conn
                    .prepare(
                        "SELECT userId, userName FROM ptilo_muted_users ORDER BY createdAt DESC;",
                    )
                    .map_err(sql_err)?;
                let users: Vec<Value> = u_stmt
                    .query_map([], |r| {
                        Ok(json!({ "userId": r.get::<_, i64>(0)?, "userName": r.get::<_, String>(1)? }))
                    })
                    .map_err(sql_err)?
                    .filter_map(Result::ok)
                    .collect();
                let mut w_stmt = conn
                    .prepare("SELECT workId, workType, title FROM ptilo_muted_works ORDER BY createdAt DESC;")
                    .map_err(sql_err)?;
                let works: Vec<Value> = w_stmt
                    .query_map([], |r| {
                        Ok(json!({ "workId": r.get::<_, i64>(0)?, "workType": r.get::<_, String>(1)?, "title": r.get::<_, String>(2)? }))
                    })
                    .map_err(sql_err)?
                    .filter_map(Result::ok)
                    .collect();
                json!({
                    "tags": { "data": tags },
                    "users": { "data": users },
                    "works": { "data": works },
                })
            }
            "mute.tag.add" => {
                let tag = params
                    .get("tag")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing tag".into(),
                    })?;
                let conn = self.lock_conn()?;
                conn.execute(
                    "INSERT OR REPLACE INTO ptilo_muted_tags (tagName, createdAt) VALUES (?1, ?2);",
                    params![tag, now_ms()],
                )
                .map_err(sql_err)?;
                json!({ "ok": true })
            }
            "mute.tag.remove" => {
                let tag = params
                    .get("tag")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .unwrap_or("");
                let conn = self.lock_conn()?;
                conn.execute(
                    "DELETE FROM ptilo_muted_tags WHERE tagName = ?1;",
                    params![tag],
                )
                .map_err(sql_err)?;
                json!({ "ok": true })
            }
            "pool.list" => {
                let source_filter = params.get("sourceId").and_then(Value::as_str);
                let conn = self.lock_conn()?;
                let repo = SqliteLocalPoolRepository::new(&conn);
                let mut stmt = conn
                    .prepare(
                        "SELECT poolId, name, sourceId, seedQuery, maxRating, maxPagesPerRun, \
                                maxArtworks, status FROM local_collection_pools ORDER BY updatedAt DESC;",
                    )
                    .map_err(sql_err)?;
                let rows = stmt
                    .query_map([], |r| {
                        Ok((
                            r.get::<_, String>(0)?,
                            r.get::<_, String>(1)?,
                            r.get::<_, String>(2)?,
                            r.get::<_, String>(3)?,
                            r.get::<_, String>(4)?,
                            r.get::<_, i32>(5)?,
                            r.get::<_, i32>(6)?,
                            r.get::<_, String>(7)?,
                        ))
                    })
                    .map_err(sql_err)?;
                let mut pools = Vec::new();
                for row in rows {
                    let (pid, name, sid, seed, rating, pages, max_art, status) =
                        row.map_err(sql_err)?;
                    if let Some(f) = source_filter
                        && sid != f
                    {
                        continue;
                    }
                    let count = repo.count_pool_artworks(&pid).unwrap_or(0);
                    pools.push(json!({
                        "poolId": pid,
                        "name": name,
                        "sourceId": sid,
                        "seedQuery": seed,
                        "maxRating": rating,
                        "maxPagesPerRun": pages,
                        "maxArtworks": max_art,
                        "status": status,
                        "artworkCount": count,
                    }));
                }
                envelope(Value::Array(pools))
            }
            "pool.create" => {
                let source_id = params
                    .get("sourceId")
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let seed_query = params
                    .get("seedQuery")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let name = params
                    .get("name")
                    .and_then(Value::as_str)
                    .unwrap_or(seed_query);
                let ts = now_ms();
                let pool_id = params
                    .get("poolId")
                    .and_then(Value::as_str)
                    .map(ToOwned::to_owned)
                    .unwrap_or_else(|| format!("pool_{source_id}_{ts}"));
                let row = LocalCollectionPoolRow {
                    pool_id: pool_id.clone(),
                    name: name.to_string(),
                    source_id: source_id.to_string(),
                    seed_query: seed_query.to_string(),
                    max_rating: "sensitive".into(),
                    max_pages_per_run: params
                        .get("maxPagesPerRun")
                        .and_then(Value::as_i64)
                        .unwrap_or(20) as i32,
                    max_artworks: params
                        .get("maxArtworks")
                        .and_then(Value::as_i64)
                        .unwrap_or(5000) as i32,
                    auto_interval_minutes: 60,
                    enabled: true,
                    status: "IDLE".into(),
                    created_at: ts,
                    updated_at: ts,
                };
                let conn = self.lock_conn()?;
                SqliteLocalPoolRepository::new(&conn).upsert_pool(&row)?;
                json!({
                    "poolId": row.pool_id,
                    "name": row.name,
                    "sourceId": row.source_id,
                    "seedQuery": row.seed_query,
                    "status": row.status,
                    "maxPagesPerRun": row.max_pages_per_run,
                    "maxArtworks": row.max_artworks,
                    "artworkCount": 0,
                })
            }
            "pool.delete" => {
                let pool_id = params.get("poolId").and_then(Value::as_str).unwrap_or("");
                let conn = self.lock_conn()?;
                let affected = conn
                    .execute(
                        "DELETE FROM local_collection_pools WHERE poolId = ?1;",
                        params![pool_id],
                    )
                    .map_err(sql_err)?;
                json!({ "poolId": pool_id, "deleted": (affected > 0).to_string() })
            }
            "pool.query" => {
                let pool_id = params.get("poolId").and_then(Value::as_str).unwrap_or("");
                let raw_q = params.get("query").and_then(Value::as_str).unwrap_or("");
                let mut include = Vec::new();
                let mut exclude = Vec::new();
                for token in raw_q.split_whitespace() {
                    if let Some(exc) = token.strip_prefix('-') {
                        if !exc.is_empty() {
                            exclude.push(exc.to_string());
                        }
                    } else {
                        include.push(token.to_string());
                    }
                }
                let conn = self.lock_conn()?;
                let ids = SqliteLocalPoolRepository::new(&conn)
                    .query_pool_native_ids(pool_id, &include, &exclude)?;
                json!({ "poolId": pool_id, "nativeIds": ids, "count": ids.len() })
            }
            "pool.stats" => {
                let pool_id = params.get("poolId").and_then(Value::as_str).unwrap_or("");
                let conn = self.lock_conn()?;
                let count = SqliteLocalPoolRepository::new(&conn).count_pool_artworks(pool_id)?;
                json!({ "poolId": pool_id, "artworkCount": count })
            }
            "gesture.templates" => {
                let list: Vec<Value> = self
                    .facade
                    .list_gesture_templates()?
                    .into_iter()
                    .map(|t| {
                        json!({
                            "id": t.id,
                            "displayName": t.display_name,
                            "symbol": t.symbol,
                            "isBuiltIn": t.is_built_in,
                            "orientationMode": t.orientation_mode,
                            "closureRequirement": t.closure_requirement,
                        })
                    })
                    .collect();
                Value::Array(list)
            }
            "gesture.config.get" => {
                let cfg = self.facade.get_gesture_config()?;
                serde_json::to_value(cfg).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "gesture.config.set" => {
                let raw_cfg = params
                    .get("config")
                    .cloned()
                    .unwrap_or_else(|| params.clone());
                let cfg: GestureEngineConfig =
                    serde_json::from_value(raw_cfg).map_err(|e| PtiloError::InvalidArgument {
                        message: e.to_string(),
                    })?;
                self.facade.update_gesture_config(cfg.clone())?;
                let serialized = serde_json::to_string(&cfg).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?;
                let conn = self.lock_conn()?;
                let _ = conn.execute(
                    "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
                    params!["gesture.engineConfigJson", serialized, now_ms()],
                );
                serde_json::to_value(cfg).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "gesture.preview" => {
                let stroke: GestureStroke = serde_json::from_value(json!({
                    "points": params.get("points").cloned().unwrap_or_else(|| json!([]))
                }))
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let scopes: Vec<String> = params
                    .get("activeScopes")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_else(|| vec!["global".to_string()]);
                let (recognition, binding) = self.facade.preview_gesture(&stroke, &scopes)?;
                json!({ "recognition": recognition, "binding": binding })
            }
            "gesture.recognize" => {
                let stroke: GestureStroke = serde_json::from_value(json!({
                    "points": params.get("points").cloned().unwrap_or_else(|| json!([]))
                }))
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let scopes: Vec<String> = params
                    .get("activeScopes")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_else(|| vec!["global".to_string()]);
                let res = self.facade.recognize_gesture(&stroke, &scopes)?;
                serde_json::to_value(res).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "ranking.secondary_filter" => {
                let works: Vec<CollectedWorkSummary> = serde_json::from_value(
                    params.get("works").cloned().unwrap_or_else(|| json!([])),
                )
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let filter: LocalRankingSecondaryFilter = serde_json::from_value(
                    params.get("filter").cloned().unwrap_or_else(|| json!({})),
                )
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let ai_assist = params
                    .get("aiTagAssist")
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                let out = self
                    .facade
                    .filter_secondary_ranking(&works, &filter, ai_assist);
                serde_json::to_value(out).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "booru.plan_query" => {
                let engine = params
                    .get("engine")
                    .and_then(Value::as_str)
                    .unwrap_or("danbooru");
                let kind = match engine.to_ascii_lowercase().as_str() {
                    "danbooru" => BooruEngineKind::Danbooru,
                    "moebooru" => BooruEngineKind::Moebooru,
                    "gelbooru" => BooruEngineKind::Gelbooru,
                    other => {
                        return Err(PtiloError::InvalidArgument {
                            message: format!("unsupported booru engine: {other}"),
                        });
                    }
                };
                let tags: Vec<String> = params
                    .get("tags")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let plan = self.facade.plan_booru_search(kind, &tags)?;
                serde_json::to_value(plan).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "storage.inspect" => {
                let path = params.get("dbPath").and_then(Value::as_str).unwrap_or("");
                let snap = self.facade.inspect_sqlite_database(Path::new(path))?;
                serde_json::to_value(snap).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })?
            }
            "storage.import_room_legacy" => {
                let room_path = params
                    .get("roomDbPath")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(PathBuf::from)
                    .or_else(|| {
                        resolve_default_db_path()
                            .parent()
                            .map(|p| p.join("ptilo_room.db"))
                    })
                    .ok_or_else(|| PtiloError::NotFound {
                        message: "could not resolve ptilo_room.db path".into(),
                    })?;
                let conn = self.lock_conn()?;
                let report =
                    crate::ptilo_compat_sync::import_from_room_db(&conn, &room_path, now_ms())?;
                envelope(report.to_json())
            }
            "user.filter_works" => envelope(crate::artist_tools::filter_artist_works(params)),
            "collection.filter" => envelope(crate::collection_filter::filter_collection(params)),
            "offline_queue.enqueue" => {
                let m = params
                    .get("method")
                    .and_then(Value::as_str)
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing method".into(),
                    })?;
                let p = params.get("params").cloned().unwrap_or_else(|| json!({}));
                let conn = self.lock_conn()?;
                envelope(crate::offline_queue::enqueue_action(
                    &conn,
                    m,
                    &p,
                    now_ms(),
                )?)
            }
            "offline_queue.list" => {
                let conn = self.lock_conn()?;
                envelope(crate::offline_queue::list_actions_json(&conn)?)
            }
            "offline_queue.remove" => {
                let id = req_i64(params, "id")?;
                let conn = self.lock_conn()?;
                let removed = crate::offline_queue::remove_action(&conn, id)?;
                envelope(json!({ "id": id, "removed": removed }))
            }
            "offline_queue.clear" => {
                let conn = self.lock_conn()?;
                let cleared = crate::offline_queue::clear_actions(&conn)?;
                envelope(json!({ "cleared": cleared }))
            }
            _ => return Ok(None),
        };
        Ok(Some(out))
    }
}
