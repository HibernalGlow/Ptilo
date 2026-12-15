use std::collections::BTreeSet;

use ptilo_contracts::PtiloError;
use ptilo_dictionary::normalize_site_scope;
use rusqlite::{OptionalExtension, params};
use serde_json::{Value, json};

use crate::dictionary_rpc::map_dict_error;
use crate::external_sites::source_capabilities::rpc_source_capabilities;
use crate::local_store::LocalEngine;
use crate::service::VendorPixivService;

fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
}

fn opt_str<'a>(params: &'a Value, key: &str) -> Option<&'a str> {
    params
        .get(key)
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
}

fn str_list(params: &Value, key: &str) -> Vec<String> {
    params
        .get(key)
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default()
}

fn translate_tags_display(
    local: &LocalEngine,
    site: &str,
    service: Option<&str>,
    raw_tags: &[String],
    locale: &str,
) -> Vec<Value> {
    raw_tags
        .iter()
        .map(|raw| {
            let display = local
                .dictionary
                .lookup(site, service, raw, locale)
                .ok()
                .flatten()
                .and_then(|card| card.preferred_display)
                .map(|d| d.display_name);
            json!({
                "rawTag": raw,
                "displayName": display,
            })
        })
        .collect()
}

/// Synchronous local bookmark tag operations (`bookmarks.local_tags.patch`).
pub(crate) fn try_dispatch_local(
    local: &LocalEngine,
    method: &str,
    params: &Value,
) -> Result<Option<Value>, PtiloError> {
    if method != "bookmarks.local_tags.patch" {
        return Ok(None);
    }
    let source = opt_str(params, "source")
        .or_else(|| opt_str(params, "sourceId"))
        .unwrap_or("pixiv");
    let service = opt_str(params, "service");
    let work_id = opt_str(params, "workId")
        .or_else(|| opt_str(params, "id"))
        .map(ToOwned::to_owned)
        .or_else(|| {
            params
                .get("workId")
                .and_then(Value::as_i64)
                .map(|n| n.to_string())
        })
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing required workId".into(),
        })?;
    let add_tags = str_list(params, "addTags");
    let remove_tags = str_list(params, "removeTags");
    let local_tags = local
        .dictionary
        .patch_bookmark_local_tags(source, service, &work_id, &add_tags, &remove_tags)
        .map_err(map_dict_error)?;
    let (ns, scope) = normalize_site_scope(source, service);
    Ok(Some(envelope(json!({
        "source": ns,
        "service": scope,
        "workId": work_id,
        "localTags": local_tags,
    }))))
}

/// Async cross-site unified bookmark operations (`bookmarks.list`, `bookmarks.inspect`, `bookmarks.sync`).
pub(crate) async fn try_dispatch_async(
    service: &VendorPixivService,
    method: &str,
    params: &Value,
) -> Option<Result<Value, PtiloError>> {
    match method {
        "bookmarks.list" => Some(handle_list(service, params).await.map(envelope)),
        "bookmarks.inspect" => Some(handle_inspect(service, params).await.map(envelope)),
        "bookmarks.sync" => Some(handle_sync(service, params).await.map(envelope)),
        _ => None,
    }
}

fn check_remote_sync_supported(source: &str, service: Option<&str>) -> bool {
    let mut query = json!({ "sourceId": source });
    if let Some(svc) = service {
        query["service"] = json!(svc);
    }
    rpc_source_capabilities(&query)
        .ok()
        .and_then(|v| {
            v["items"]
                .as_array()?
                .first()?
                .get("bookmark")?
                .get("remoteSync")?
                .as_bool()
        })
        .unwrap_or(source.eq_ignore_ascii_case("pixiv"))
}

async fn handle_list(service: &VendorPixivService, params: &Value) -> Result<Value, PtiloError> {
    let source = opt_str(params, "source")
        .or_else(|| opt_str(params, "sourceId"))
        .unwrap_or("pixiv");
    let svc_name = opt_str(params, "service");
    let locale = opt_str(params, "locale").unwrap_or("zh_CN");
    let restrict = opt_str(params, "restrict").unwrap_or("public");
    let tag_filter = opt_str(params, "tag");
    let local_tag_filter = opt_str(params, "localTag");
    let limit = params
        .get("limit")
        .and_then(Value::as_u64)
        .unwrap_or(50)
        .clamp(1, 200) as usize;
    let remote = params
        .get("remote")
        .and_then(Value::as_bool)
        .unwrap_or(false);

    let (ns, scope) = normalize_site_scope(source, svc_name);
    let local_filtered_ids: Option<BTreeSet<String>> = if let Some(lt) = local_tag_filter {
        let ids = service
            .local
            .dictionary
            .list_works_by_local_tag(&ns, (!scope.is_empty()).then_some(scope.as_str()), lt)
            .map_err(map_dict_error)?;
        Some(ids.into_iter().collect())
    } else {
        None
    };

    let mut out_items = Vec::new();
    if ns == "pixiv" {
        if remote {
            let remote_resp = service
                .bookmark_list(&json!({
                    "restrict": restrict,
                    "tag": tag_filter,
                    "maxBookmarkId": params.get("maxBookmarkId"),
                }))
                .await?;
            if let Some(arr) = remote_resp["data"]["items"].as_array() {
                for row in arr {
                    let wid = row["id"]
                        .as_u64()
                        .map(|n| n.to_string())
                        .or_else(|| row["id"].as_str().map(str::to_string))
                        .unwrap_or_default();
                    if let Some(ref allow) = local_filtered_ids
                        && !allow.contains(&wid)
                    {
                        continue;
                    }
                    let raw_tags: Vec<String> = row["tags"]
                        .as_array()
                        .map(|a| {
                            a.iter()
                                .filter_map(Value::as_str)
                                .map(ToOwned::to_owned)
                                .collect()
                        })
                        .unwrap_or_default();
                    let local_tags = service
                        .local
                        .dictionary
                        .list_bookmark_local_tags("pixiv", None, &wid)
                        .unwrap_or_default();
                    out_items.push(json!({
                        "source": "pixiv",
                        "workId": wid,
                        "title": row["title"],
                        "authorName": row["userName"],
                        "restrict": restrict,
                        "remoteTags": raw_tags,
                        "translatedTags": translate_tags_display(&service.local, "pixiv", None, &raw_tags, locale),
                        "localTags": local_tags,
                    }));
                }
            }
        } else {
            let shelf = if restrict == "private" {
                "illust_private"
            } else {
                "illust_public"
            };
            let mirror_rows = service.local.with_conn(|conn| {
                let mut stmt = conn
                    .prepare(
                        "SELECT targetId, title, authorName, tagsJson
                         FROM bookmark_mirror_table
                         WHERE shelfKey = ?1 AND isVisible = 1
                         ORDER BY bookmarkSeq DESC
                         LIMIT 500",
                    )
                    .map_err(|e| PtiloError::Storage {
                        message: e.to_string(),
                    })?;
                let rows = stmt
                    .query_map([shelf], |r| {
                        Ok((
                            r.get::<_, i64>(0)?,
                            r.get::<_, String>(1)?,
                            r.get::<_, String>(2)?,
                            r.get::<_, String>(3)?,
                        ))
                    })
                    .map_err(|e| PtiloError::Storage {
                        message: e.to_string(),
                    })?;
                let mut vec = Vec::new();
                for r in rows {
                    vec.push(r.map_err(|e| PtiloError::Storage {
                        message: e.to_string(),
                    })?);
                }
                Ok(vec)
            })?;
            for (tid, title, author, tags_json) in mirror_rows {
                let wid = tid.to_string();
                if let Some(ref allow) = local_filtered_ids
                    && !allow.contains(&wid)
                {
                    continue;
                }
                let raw_tags: Vec<String> = serde_json::from_str(&tags_json).unwrap_or_default();
                if let Some(tf) = tag_filter
                    && !raw_tags.iter().any(|t| t == tf)
                {
                    continue;
                }
                let local_tags = service
                    .local
                    .dictionary
                    .list_bookmark_local_tags("pixiv", None, &wid)
                    .unwrap_or_default();
                out_items.push(json!({
                    "source": "pixiv",
                    "workId": wid,
                    "title": title,
                    "authorName": author,
                    "restrict": restrict,
                    "remoteTags": raw_tags,
                    "translatedTags": translate_tags_display(&service.local, "pixiv", None, &raw_tags, locale),
                    "localTags": local_tags,
                }));
                if out_items.len() >= limit {
                    break;
                }
            }
        }
    } else {
        let rows = service.local.with_conn(|conn| {
            let mut stmt = conn
                .prepare(
                    "SELECT sourceId, nativeId, title, authorName, tagsJson, sourceUrl
                     FROM ptilo_local_source_bookmarks
                     ORDER BY savedAt DESC
                     LIMIT 500",
                )
                .map_err(|e| PtiloError::Storage {
                    message: e.to_string(),
                })?;
            let mapped = stmt
                .query_map([], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, String>(2)?,
                        r.get::<_, String>(3)?,
                        r.get::<_, String>(4)?,
                        r.get::<_, Option<String>>(5)?,
                    ))
                })
                .map_err(|e| PtiloError::Storage {
                    message: e.to_string(),
                })?;
            let mut vec = Vec::new();
            for item in mapped {
                vec.push(item.map_err(|e| PtiloError::Storage {
                    message: e.to_string(),
                })?);
            }
            Ok(vec)
        })?;
        for (src_id, native_id, title, author, tags_json, source_url) in rows {
            let (row_ns, _) = normalize_site_scope(&src_id, None);
            if row_ns != ns {
                continue;
            }
            if let Some(ref allow) = local_filtered_ids
                && !allow.contains(&native_id)
            {
                continue;
            }
            let raw_tags: Vec<String> = serde_json::from_str(&tags_json).unwrap_or_default();
            if let Some(tf) = tag_filter
                && !raw_tags.iter().any(|t| t == tf)
            {
                continue;
            }
            let svc_opt = (!scope.is_empty()).then_some(scope.as_str());
            let local_tags = service
                .local
                .dictionary
                .list_bookmark_local_tags(&ns, svc_opt, &native_id)
                .unwrap_or_default();
            out_items.push(json!({
                "source": ns,
                "service": scope,
                "workId": native_id,
                "title": title,
                "authorName": author,
                "sourceUrl": source_url,
                "remoteTags": raw_tags,
                "translatedTags": translate_tags_display(&service.local, &ns, svc_opt, &raw_tags, locale),
                "localTags": local_tags,
            }));
            if out_items.len() >= limit {
                break;
            }
        }
    }

    Ok(json!({
        "source": ns,
        "service": scope,
        "count": out_items.len(),
        "items": out_items,
    }))
}

async fn handle_inspect(service: &VendorPixivService, params: &Value) -> Result<Value, PtiloError> {
    let source = opt_str(params, "source")
        .or_else(|| opt_str(params, "sourceId"))
        .unwrap_or("pixiv");
    let svc_name = opt_str(params, "service");
    let locale = opt_str(params, "locale").unwrap_or("zh_CN");
    let work_id = opt_str(params, "workId")
        .or_else(|| opt_str(params, "illustId"))
        .or_else(|| opt_str(params, "id"))
        .map(ToOwned::to_owned)
        .or_else(|| {
            params
                .get("workId")
                .or_else(|| params.get("illustId"))
                .and_then(Value::as_u64)
                .map(|n| n.to_string())
        })
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing required workId".into(),
        })?;
    let (ns, scope) = normalize_site_scope(source, svc_name);
    let svc_opt = (!scope.is_empty()).then_some(scope.as_str());
    let remote_sync_supported = check_remote_sync_supported(&ns, svc_opt);
    let local_tags = service
        .local
        .dictionary
        .list_bookmark_local_tags(&ns, svc_opt, &work_id)
        .map_err(map_dict_error)?;

    if ns == "pixiv" {
        let illust_id = work_id
            .parse::<u64>()
            .map_err(|_| PtiloError::InvalidArgument {
                message: format!("invalid Pixiv workId: {work_id}"),
            })?;
        let prefer_remote = params
            .get("preferRemote")
            .and_then(Value::as_bool)
            .unwrap_or(true);
        if prefer_remote
            && let Ok(detail_resp) = service
                .dispatch_bookmark("bookmark.detail_tags", &json!({ "illustId": illust_id }))
                .await
        {
            let data = &detail_resp["data"];
            let remote_tags: Vec<String> = data["tags"]
                .as_array()
                .map(|arr| {
                    arr.iter()
                        .filter(|t| t["isRegistered"] == true)
                        .filter_map(|t| t["name"].as_str().map(str::to_string))
                        .collect()
                })
                .unwrap_or_default();
            return Ok(json!({
                "source": "pixiv",
                "workId": work_id,
                "isBookmarked": data["isBookmarked"].as_bool().unwrap_or(false),
                "restrict": data["restrict"].as_str().unwrap_or("public"),
                "stateSource": "remote_live",
                "remoteSyncSupported": remote_sync_supported,
                "remoteTags": remote_tags,
                "translatedTags": translate_tags_display(&service.local, "pixiv", None, &remote_tags, locale),
                "localTags": local_tags,
            }));
        }

        // Local mirror fallback when offline/unauthenticated
        let mirror_hit = service.local.with_conn(|conn| {
            conn.query_row(
                "SELECT shelfKey, tagsJson FROM bookmark_mirror_table WHERE targetId = ?1 LIMIT 1",
                params![illust_id as i64],
                |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)),
            )
            .optional()
            .map_err(|e| PtiloError::Storage {
                message: e.to_string(),
            })
        })?;
        let (is_bookmarked, restrict, remote_tags) = match mirror_hit {
            Some((shelf, tags_json)) => (
                true,
                if shelf.contains("private") {
                    "private"
                } else {
                    "public"
                },
                serde_json::from_str::<Vec<String>>(&tags_json).unwrap_or_default(),
            ),
            None => (false, "public", Vec::new()),
        };
        return Ok(json!({
            "source": "pixiv",
            "workId": work_id,
            "isBookmarked": is_bookmarked,
            "restrict": restrict,
            "stateSource": "local_mirror",
            "remoteSyncSupported": remote_sync_supported,
            "remoteTags": remote_tags,
            "translatedTags": translate_tags_display(&service.local, "pixiv", None, &remote_tags, locale),
            "localTags": local_tags,
        }));
    }

    // External site inspect from local_source_bookmarks
    let found = service.local.with_conn(|conn| {
        let mut stmt = conn
            .prepare(
                "SELECT sourceId, tagsJson, title FROM ptilo_local_source_bookmarks WHERE nativeId = ?1",
            )
            .map_err(|e| PtiloError::Storage {
                message: e.to_string(),
            })?;
        let rows = stmt
            .query_map([&work_id], |r| {
                Ok((
                    r.get::<_, String>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, String>(2)?,
                ))
            })
            .map_err(|e| PtiloError::Storage {
                message: e.to_string(),
            })?;
        for r in rows {
            let (src_id, tags_json, title) = r.map_err(|e| PtiloError::Storage {
                message: e.to_string(),
            })?;
            let (row_ns, _) = normalize_site_scope(&src_id, None);
            if row_ns == ns {
                return Ok(Some((tags_json, title)));
            }
        }
        Ok(None)
    })?;
    let (is_bookmarked, remote_tags, title) = match found {
        Some((tags_json, title)) => (
            true,
            serde_json::from_str::<Vec<String>>(&tags_json).unwrap_or_default(),
            Some(title),
        ),
        None => (false, Vec::new(), None),
    };
    Ok(json!({
        "source": ns,
        "service": scope,
        "workId": work_id,
        "title": title,
        "isBookmarked": is_bookmarked,
        "stateSource": "local_source_bookmark",
        "remoteSyncSupported": remote_sync_supported,
        "remoteTags": remote_tags,
        "translatedTags": translate_tags_display(&service.local, &ns, svc_opt, &remote_tags, locale),
        "localTags": local_tags,
    }))
}

async fn handle_sync(service: &VendorPixivService, params: &Value) -> Result<Value, PtiloError> {
    let source = opt_str(params, "source")
        .or_else(|| opt_str(params, "sourceId"))
        .unwrap_or("pixiv");
    let svc_name = opt_str(params, "service");
    let (ns, _) = normalize_site_scope(source, svc_name);
    if ns == "pixiv" {
        let sync_res = Box::pin(service.dispatch_json("mirror.sync", params)).await?;
        return Ok(sync_res.get("data").cloned().unwrap_or(sync_res));
    }
    if ns == "pawchive" {
        let res = Box::pin(service.dispatch_json("pawchive.import_post_favorites", params)).await?;
        return Ok(res.get("data").cloned().unwrap_or(res));
    }
    Ok(json!({
        "source": ns,
        "remoteSyncSupported": check_remote_sync_supported(&ns, svc_name),
        "synced": false,
        "message": format!("local bookmark store ready for '{ns}'"),
    }))
}
