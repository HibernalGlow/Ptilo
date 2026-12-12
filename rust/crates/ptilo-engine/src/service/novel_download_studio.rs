use super::*;
use crate::novel_merge_engine::{self, NovelMergeCandidate};
use sha2::{Digest, Sha256};
use std::collections::HashSet;
use std::path::PathBuf;

fn invalid(message: impl Into<String>) -> PtiloError {
    PtiloError::InvalidArgument {
        message: message.into(),
    }
}

pub(super) fn export_format(format: Option<&str>) -> Result<&'static str, PtiloError> {
    match format.unwrap_or("txt").to_ascii_lowercase().as_str() {
        "txt" => Ok("txt"),
        "md" => Ok("md"),
        "html" => Ok("html"),
        "epub" => Ok("epub"),
        _ => Err(invalid("unsupported novel export format")),
    }
}

pub(super) fn download_candidate(
    item: &Value,
    novel: &Value,
) -> Result<NovelMergeCandidate, PtiloError> {
    let mut item: NovelMergeCandidate =
        serde_json::from_value(item.clone()).map_err(|error| invalid(error.to_string()))?;
    item.content = required_str(novel, "text")?.to_owned();
    if item.title.trim().is_empty() {
        item.title = novel["title"].as_str().unwrap_or_default().to_owned();
    }
    if item.author_name.trim().is_empty() {
        item.author_name = novel["authorName"].as_str().unwrap_or_default().to_owned();
    }
    Ok(item)
}

pub(super) async fn write_novel_book(
    path: PathBuf,
    chapters: Vec<NovelMergeCandidate>,
    book_title: String,
    format: &'static str,
) -> Result<u64, PtiloError> {
    tokio::task::spawn_blocking(move || {
        let bytes = if format == "epub" {
            novel_merge_engine::build_merged_epub_bytes(&chapters, &book_title)?
        } else {
            novel_merge_engine::render_merged_text(&chapters, &book_title, format).into_bytes()
        };
        freya_download_core::atomic_write_bytes(&path, &bytes, false).map_err(|error| {
            PtiloError::Storage {
                message: error.to_string(),
            }
        })
    })
    .await
    .map_err(|error| PtiloError::Storage {
        message: error.to_string(),
    })?
}

impl VendorPixivService {
    pub(super) async fn load_novel_series(&self, params: &Value) -> Result<Value, PtiloError> {
        let id = required_u64(params, "seriesId")?;
        let mut cursor = None::<String>;
        let mut cursors = HashSet::new();
        let mut seen = HashSet::new();
        let mut items = Vec::new();
        let mut series_title = None;
        loop {
            let query = cursor.as_deref();
            let response = self
                .call_with_refresh(async |api| api.novel_series_page(id, query).await)
                .await?;
            let page = unwrap_api_data(response, "novel.series")?;
            if let Some(detail) = page.novel_series_detail {
                series_title = detail.title.or(series_title);
            }
            for novel in page.novels {
                if novel.id != 0 && seen.insert(novel.id) {
                    let mut item = mapper::map_novel_summary(&novel);
                    item["seriesId"] = json!(id);
                    item["createDate"] = json!(novel.create_date.map(|date| date.to_rfc3339()));
                    item["seriesOrderHint"] = json!(
                        novel
                            .series
                            .as_ref()
                            .and_then(|s| s.content_order.as_deref())
                            .and_then(|order| order.parse::<i64>().ok())
                            .filter(|&order| order > 0)
                            .unwrap_or(items.len() as i64 + 1)
                    );
                    items.push(item);
                }
            }
            let Some(next) = page.next_url.filter(|next| !next.is_empty()) else {
                break;
            };
            let url = url::Url::parse(&next).map_err(|_| invalid("invalid novel series cursor"))?;
            let cursor_ids: Vec<_> = url
                .query_pairs()
                .filter(|(key, _)| key == "series_id")
                .map(|(_, value)| value.parse::<u64>().ok())
                .collect();
            let query = url
                .query()
                .filter(|_| url.path() == "/v2/novel/series" && cursor_ids == [Some(id)])
                .ok_or_else(|| {
                    invalid("novel series cursor does not match the requested series")
                })?;
            if !cursors.insert(query.to_owned()) {
                return Err(invalid("repeated novel series cursor"));
            }
            cursor = Some(query.to_owned());
        }
        items.sort_by_key(|item| item["seriesOrderHint"].as_i64().unwrap_or_default());
        Ok(envelope(json!({"items":items, "seriesTitle":series_title})))
    }

    pub(super) async fn download_novels(&self, params: &Value) -> Result<Value, PtiloError> {
        let format = export_format(params["format"].as_str())?;
        let items = params["items"]
            .as_array()
            .filter(|items| !items.is_empty())
            .ok_or_else(|| invalid("select at least one novel"))?;
        let merge = match params["mode"].as_str() {
            Some("merge") => true,
            Some("individual") => false,
            _ => return Err(invalid("unsupported novel download mode")),
        };
        let mut seen = HashSet::new();
        let mut selected = Vec::new();
        for item in items {
            let key = required_str(item, "id")?;
            let local_text = item["content"]
                .as_str()
                .filter(|text| !text.trim().is_empty());
            let id = key.parse::<u64>().ok().filter(|id| *id > 0);
            if id.is_none() && !(merge && local_text.is_some()) {
                return Err(invalid(format!("invalid download novel id: {key}")));
            }
            if seen.insert(key) {
                selected.push((id, item, local_text));
            }
        }
        if !merge {
            let mut failed = Vec::new();
            let mut files = Vec::new();
            for (id, item, _) in selected {
                let id = id.expect("validated remote id");
                match self
                    .download_novel(&json!({
                        "novelId":id, "format":format, "title":item["title"],
                        "authorName":item["authorName"], "tags":item["tags"],
                        "outputDir":params["outputDir"], "relativePath":params["relativePath"],
                    }))
                    .await
                {
                    Ok(result) => files.push(result["data"]["outputPath"].clone()),
                    Err(error) => {
                        failed.push(json!({"id": id.to_string(), "message":error.to_string()}))
                    }
                }
            }
            return Ok(envelope(
                json!({"completedCount":files.len(), "failed":failed, "files":files}),
            ));
        }

        // Resolve every selected chapter before publishing one atomic file. A failed
        // chapter must not leave a seemingly complete (but truncated) anthology.
        let mut chapters = Vec::new();
        for (id, item, local_text) in selected {
            let novel = match local_text {
                Some(text) => json!({"text":text}),
                None => {
                    self.read_novel_content(id.expect("validated remote id"))
                        .await?
                }
            };
            chapters.push(download_candidate(item, &novel)?);
        }
        let title = params["bookTitle"]
            .as_str()
            .map(str::trim)
            .filter(|title| !title.is_empty())
            .map(str::to_owned)
            .unwrap_or_else(|| novel_merge_engine::suggest_book_title(&chapters));
        let stem: String = title
            .chars()
            .take(48)
            .map(|c| {
                if c.is_control() || "\\/:*?\"<>|".contains(c) {
                    '_'
                } else {
                    c
                }
            })
            .collect();
        // Stable identity for retries, different titles/order/formats do not overwrite each other.
        let unique = json!([
            title,
            format,
            chapters
                .iter()
                .map(|chapter| &chapter.id)
                .collect::<Vec<_>>()
        ]);
        let digest = Sha256::digest(unique.to_string());
        let suffix: String = digest[..8]
            .iter()
            .map(|byte| format!("{byte:02x}"))
            .collect();
        let filename = format!("{}-{suffix}.{format}", stem.trim_matches(['.', ' ']));
        let folder = super::download_paths::resolve_download_dir(
            &self.local,
            params,
            Path::new("pixiv/novels/merged"),
        );
        let path = folder.join(filename);
        let count = chapters.len();
        let size = write_novel_book(path.clone(), chapters, title.clone(), format).await?;
        let path = path.to_string_lossy();
        let native_id = format!("novel-merge:{suffix}");
        self.local.with_conn(|connection| {
            crate::booru_download_and_diag::upsert_download_task(
                connection,
                &format!("pixiv:{native_id}"),
                "pixiv",
                &native_id,
                "Pixiv",
                &title,
                "",
                &path,
                "COMPLETED",
                size as i64,
                size as i64,
                None,
                current_unix_ms(),
            )
        })?;
        Ok(envelope(
            json!({"completedCount":count, "outputPath":path, "files":[path]}),
        ))
    }
}
