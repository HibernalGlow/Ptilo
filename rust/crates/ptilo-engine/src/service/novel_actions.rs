use super::*;

impl VendorPixivService {
    pub(super) async fn dispatch_novel_actions(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        match method {
            "novel.recommended" => {
                let resp = self
                    .call_with_refresh(async |api| api.novel_recommended().await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                let items: Vec<Value> = data.novels.iter().map(mapper::map_novel_summary).collect();
                Ok(envelope(json!({
                    "items": items,
                    "nextCursor": data.next_url,
                })))
            }
            "novel.following" => {
                let restrict = params
                    .get("restrict")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .unwrap_or("all");
                let resp = self
                    .call_with_refresh(async |api| api.novel_follow(Some(restrict)).await)
                    .await?;
                let data = unwrap_api_data(resp, method)?;
                let items: Vec<Value> = data.novels.iter().map(mapper::map_novel_summary).collect();
                Ok(envelope(json!({
                    "items": items,
                    "nextCursor": data.next_url,
                })))
            }
            "novel.read" => {
                let novel_id = required_u64(params, "novelId")?;
                Ok(envelope(self.read_novel_content(novel_id).await?))
            }
            "novel.export_txt" => {
                let dest = required_str(params, "destPath")?;
                let title = params
                    .get("title")
                    .and_then(Value::as_str)
                    .unwrap_or("Novel");
                let author = params
                    .get("authorName")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let novel_id = params.get("novelId").and_then(Value::as_u64).unwrap_or(0);
                let text = required_str(params, "text")?;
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
                let out = crate::artist_tools::export_novel_to_txt(
                    Path::new(dest),
                    title,
                    author,
                    novel_id,
                    &tags,
                    text,
                )
                .await?;
                Ok(envelope(out))
            }
            "novel.import_txt" => {
                let src = required_str(params, "sourcePath")?;
                let out = crate::artist_tools::import_novel_from_txt(Path::new(src)).await?;
                Ok(envelope(out))
            }
            "novel.series" => self.load_novel_series(params).await,
            "illust.series" => self.load_illust_series(params).await,
            "download.novels" => self.download_novels(params).await,
            "download.novel" => self.download_novel(params).await,
            _ => unreachable!("novel dispatcher received an unsupported method"),
        }
    }

    pub(super) async fn read_novel_text_only(&self, novel_id: u64) -> Result<Value, PtiloError> {
        let text = self
            .call_with_refresh(async |api| {
                self.web
                    .novel(&self.local, api.access_token().await.as_deref(), novel_id)
                    .await
            })
            .await?;
        Ok(pixiv_web_reads::map_novel_read(&text, None, novel_id))
    }

    pub(super) async fn read_novel_content(&self, novel_id: u64) -> Result<Value, PtiloError> {
        let text = self
            .call_with_refresh(async |api| {
                self.web
                    .novel(&self.local, api.access_token().await.as_deref(), novel_id)
                    .await
            })
            .await?;
        let detail = self
            .call_with_refresh(async |api| api.novel_detail(novel_id).await)
            .await
            .ok()
            .and_then(|response| response.data);
        Ok(pixiv_web_reads::map_novel_read(
            &text,
            detail.as_ref(),
            novel_id,
        ))
    }

    pub(super) async fn download_novel(&self, params: &Value) -> Result<Value, PtiloError> {
        let id = required_u64(params, "novelId")?;
        let requested_format = params.get("format").and_then(Value::as_str);
        let dest_path = params.get("destPath").and_then(Value::as_str);
        let format = super::novel_download_studio::export_format(
            requested_format
                .or_else(|| dest_path.and_then(|path| Path::new(path).extension()?.to_str())),
        )?;
        let native_id = format!("novel:{id}");
        let task_id = format!("pixiv:{native_id}");
        let dir = super::download_paths::resolve_download_dir(
            &self.local,
            params,
            &Path::new("pixiv").join("novels").join(id.to_string()),
        );
        let dest = dest_path
            .map(str::trim)
            .filter(|path| !path.is_empty())
            .map(crate::booru_download_and_diag::expand_tilde_path)
            .unwrap_or_else(|| dir.join(format!("{id}.{format}")));
        let initial_title = params
            .get("title")
            .and_then(Value::as_str)
            .unwrap_or("Novel");
        let update_task = |status: &str, title: &str, bytes: i64, error: Option<&str>| {
            self.local.with_conn(|connection| {
                crate::booru_download_and_diag::upsert_download_task(
                    connection,
                    &task_id,
                    "pixiv",
                    &native_id,
                    "Pixiv",
                    title,
                    "",
                    &dest.to_string_lossy(),
                    status,
                    bytes,
                    bytes,
                    error,
                    current_unix_ms(),
                )
            })
        };
        update_task("RUNNING", initial_title, 0, None)?;
        let result: Result<Value, PtiloError> = async {
            let novel = self.read_novel_content(id).await?;
            let text = required_str(&novel, "text")?;
            let title = novel
                .get("title")
                .and_then(Value::as_str)
                .filter(|title| !title.trim().is_empty())
                .unwrap_or(initial_title);
            let author = novel
                .get("authorName")
                .and_then(Value::as_str)
                .filter(|author| !author.trim().is_empty())
                .or_else(|| params.get("authorName").and_then(Value::as_str))
                .unwrap_or("");
            let tags: Vec<String> = params
                .get("tags")
                .and_then(Value::as_array)
                .map(|tags| {
                    tags.iter()
                        .filter_map(Value::as_str)
                        .map(str::to_owned)
                        .collect()
                })
                .unwrap_or_default();
            let bytes = if format == "txt" {
                crate::artist_tools::export_novel_to_txt(&dest, title, author, id, &tags, text)
                    .await?["sizeBytes"]
                    .as_i64()
                    .unwrap_or(0)
            } else {
                let chapter = super::novel_download_studio::download_candidate(
                    &json!({"id":id.to_string(), "title":title, "authorName":author}),
                    &novel,
                )?;
                super::novel_download_studio::write_novel_book(
                    dest.clone(),
                    vec![chapter],
                    title.to_owned(),
                    format,
                )
                .await? as i64
            };
            update_task("COMPLETED", title, bytes, None)?;
            Ok(envelope(json!({
                "novelId": id, "taskId": task_id, "outputPath": dest.to_string_lossy(),
                "files": [dest.to_string_lossy()], "totalBytes": bytes,
            })))
        }
        .await;
        if let Err(error) = &result {
            update_task("FAILED", initial_title, 0, Some(&error.to_string()))?;
        }
        result
    }
}
