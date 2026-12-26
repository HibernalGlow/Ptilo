use super::*;

pub(crate) fn public_media_referer(item: &Value) -> Result<Option<String>, PtiloError> {
    let invalid = || PtiloError::InvalidArgument {
        message: "Expected a public origin as media Referer".into(),
    };
    let Some(headers) = item.get("mediaHeaders") else {
        return Ok(None);
    };
    let headers = headers.as_object().ok_or_else(invalid)?;
    let Some((key, value)) = headers.iter().next() else {
        return Ok(None);
    };
    if headers.len() != 1 || !key.eq_ignore_ascii_case("referer") {
        return Err(invalid());
    }
    let raw = value.as_str().ok_or_else(invalid)?;
    let url = url::Url::parse(raw).map_err(|_| invalid())?;
    let origin = url.origin().ascii_serialization();
    if !matches!(url.scheme(), "https" | "http") || !(raw == origin || raw == format!("{origin}/"))
    {
        return Err(invalid());
    }
    Ok(Some(format!("{origin}/")))
}

pub(super) fn enqueue_one(
    conn: &Connection,
    p: &Value,
    now_ms: i64,
) -> Result<(bool, Value), PtiloError> {
    let requested_key = req_key(p)?;
    let referer = public_media_referer(p)?;
    let (src_def, nid_def) = requested_key
        .split_once(':')
        .unwrap_or(("booru", requested_key.as_str()));
    let source_id = p.get("sourceId").and_then(Value::as_str).unwrap_or(src_def);
    let native_id = p.get("nativeId").and_then(Value::as_str).unwrap_or(nid_def);
    let display = p
        .get("sourceDisplayName")
        .and_then(Value::as_str)
        .unwrap_or(source_id);
    let title = p.get("title").and_then(Value::as_str).unwrap_or("");
    let media_url = p.get("mediaUrl").and_then(Value::as_str).unwrap_or("");
    if media_url.trim().is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "missing mediaUrl".into(),
        });
    }
    let is_video = p.get("videoAttachment").and_then(Value::as_bool) == Some(true);
    let video_slot = if is_video {
        Some(video_attachment_slot(media_url))
    } else if p["fileAttachment"].as_bool() == Some(true) {
        let url = url::Url::parse(media_url).map_err(|_| PtiloError::InvalidArgument {
            message: "Invalid attachment".into(),
        })?;
        if !matches!(url.scheme(), "http" | "https")
            || !url.username().is_empty()
            || url.password().is_some()
        {
            return Err(PtiloError::InvalidArgument {
                message: "Invalid attachment URL".into(),
            });
        }
        Some(video_attachment_slot(url.as_str()).replacen("video-", "file-", 1))
    } else {
        None
    };
    let key = video_slot.as_ref().map_or(requested_key.clone(), |slot| {
        format!("{source_id}:{native_id}:{slot}")
    });
    let force_redownload = p
        .get("forceRedownload")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    if !force_redownload && let Some(existing) = get_task(conn, &key)? {
        let st = existing["state"].as_str().unwrap_or("");
        if st != "FAILED" && st != "CANCELLED" {
            return Ok((false, existing));
        }
    }
    let dest = p
        .get("destFilePath")
        .and_then(Value::as_str)
        .filter(|s| !s.trim().is_empty())
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| {
            let root = p
                .get("rootDir")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(expand_tilde_path)
                .or_else(|| configured_downloads_root(Some(conn)));
            if let Some(slot) = video_slot {
                return video_attachment::destination(root, source_id, native_id, media_url, &slot)
                    .to_string_lossy()
                    .into_owned();
            }
            let root_owned = root.unwrap_or_else(freya_default_downloads_dir);
            resolve_destination_path(
                &root_owned.to_string_lossy(),
                source_id,
                native_id,
                media_url,
                p.get("ext").and_then(Value::as_str),
            )
            .to_string_lossy()
            .into_owned()
        });

    conn.execute(
        "INSERT OR REPLACE INTO ptilo_booru_downloads \
         (canonicalKey, sourceId, nativeId, sourceDisplayName, title, mediaUrl, destFilePath, \
          state, downloadedBytes, totalBytes, errorMessage, createdAt, updatedAt, mediaReferer) \
         VALUES (?1,?2,?3,?4,?5,?6,?7,'QUEUED',0,0,NULL,?8,?8,?9);",
        params![
            key, source_id, native_id, display, title, media_url, dest, now_ms, referer
        ],
    )
    .map_err(sql_err)?;
    shared_tasks::undismiss_shared_key(conn, &key);
    let task = get_task(conn, &key)?.unwrap_or_else(|| json!({ "canonicalKey": key }));
    Ok((true, task))
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn only_public_media_origins_can_be_queued() {
        for headers in [
            json!({"Cookie":"invalid"}),
            json!({"Referer":"https://a.test/","Authorization":"invalid"}),
            json!({"Referer":"https://a.test/path"}),
            json!({"Referer":"https://a.test/?key=test"}),
            json!({"Referer":"https://name@a.test/"}),
        ] {
            assert!(public_media_referer(&json!({"mediaHeaders":headers})).is_err());
        }
        let local = crate::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
        local
            .with_conn(|conn| {
                let (_, task) = enqueue_one(
                    conn,
                    &json!({
                        "canonicalKey":"gelbooru:11", "mediaUrl":"https://cdn.test/11.jpg",
                        "mediaHeaders":{"Referer":"https://a.test/"}
                    }),
                    123,
                )?;
                assert_eq!(task["mediaReferer"], "https://a.test/");
                Ok(())
            })
            .unwrap();
    }
    #[test]
    fn file_attachments_have_independent_tasks() {
        let local = crate::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
        local.with_conn(|conn| {
            let enqueue = |name: &str| enqueue_one(conn, &json!({
                "canonicalKey":"pawchive:s:u:p","sourceId":"pawchive","nativeId":"s:u:p",
                "mediaUrl": format!("https://example.org/{name}"),"fileAttachment":true
            }), 123);
            let (_,a)=enqueue("a.jpg")?;
            let (_,b)=enqueue("b.jpg")?;
            let (_,c)=enqueue("c.zip")?;
            assert_ne!(a["canonicalKey"],b["canonicalKey"]);
            assert_ne!(a["destFilePath"],b["destFilePath"]);
            assert!(c["destFilePath"].as_str().unwrap().ends_with(".zip"));
            assert!(!enqueue("a.jpg")?.0);
            Ok(())
        }).unwrap();
    }

    #[test]
    fn external_image_destination_uses_media_file_extension() {
        let local = crate::LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
        let root = tempfile::tempdir().unwrap();
        local
            .with_conn(|conn| {
                let (_, task) = enqueue_one(
                    conn,
                    &json!({
                        "canonicalKey":"danbooru:6426063",
                        "sourceId":"danbooru",
                        "nativeId":"6426063",
                        "mediaUrl":"https://cdn.example/6426063.png",
                        "rootDir":root.path().to_string_lossy()
                    }),
                    123,
                )?;
                assert!(
                    task["destFilePath"]
                        .as_str()
                        .unwrap()
                        .ends_with("/danbooru/6426063.png")
                );
                Ok(())
            })
            .unwrap();
    }
}
