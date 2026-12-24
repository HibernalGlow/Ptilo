use super::*;
use crate::novel_merge_engine::{self, NovelMergeCandidate};
use sha2::{Digest, Sha256};
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;

const SERIES_CACHE_TTL: Duration = Duration::from_secs(300);
const DEFAULT_SERIES_MAX_PAGES: usize = 50;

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

fn sanitize_book_stem(title: &str) -> String {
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
    let trimmed = stem.trim_matches(['.', ' ']);
    if trimmed.is_empty() {
        "novel_collection".to_owned()
    } else {
        trimmed.to_owned()
    }
}

fn series_group_key_for_item(item: &Value) -> Option<String> {
    if let Some(sid) = item.get("seriesId").and_then(Value::as_i64).filter(|&v| v > 0) {
        return Some(format!("sid:{sid}"));
    }
    if let Some(title) = item
        .get("seriesTitle")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        return Some(format!("stitle:{}", title.to_lowercase()));
    }
    None
}

impl VendorPixivService {
    /// Loads a full Pixiv novel series with TTL + singleflight caching (aligned with
    /// upstream Shaft `SeriesCache` + `NovelSeriesLoader`).
    pub(super) async fn load_novel_series(&self, params: &Value) -> Result<Value, PtiloError> {
        let id = required_u64(params, "seriesId")?;
        let force_refresh = params
            .get("forceRefresh")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let max_pages = params
            .get("maxPages")
            .and_then(Value::as_u64)
            .map(|v| (v as usize).clamp(1, DEFAULT_SERIES_MAX_PAGES))
            .unwrap_or(DEFAULT_SERIES_MAX_PAGES);
        let cache_key = format!("novel:series:{id}");
        let (mut data, cached) = self
            .cache
            .get_or_fetch(&cache_key, SERIES_CACHE_TTL, force_refresh, || async {
                self.fetch_novel_series_uncached(id, max_pages).await
            })
            .await?;
        if let Some(obj) = data.as_object_mut() {
            obj.insert("cached".to_owned(), json!(cached));
        }
        Ok(envelope(data))
    }

    async fn fetch_novel_series_uncached(
        &self,
        id: u64,
        max_pages: usize,
    ) -> Result<Value, PtiloError> {
        let mut cursor = None::<String>;
        let mut cursors = HashSet::new();
        let mut seen = HashSet::new();
        let mut items = Vec::new();
        let mut series_title = None::<String>;
        let mut caption = None::<String>;
        let mut author_id = None::<u64>;
        let mut author_name = None::<String>;
        let mut cover_url = None::<String>;
        let mut content_count = None::<u64>;
        let mut total_character_count = None::<u64>;
        let mut is_concluded = None::<bool>;
        let mut is_original = None::<bool>;
        let mut novel_ai_type = None::<i32>;
        let mut first_novel_id = None::<u64>;
        let mut last_novel_id = None::<u64>;
        let mut page_count = 0usize;
        let mut fully_loaded = false;

        while page_count < max_pages {
            page_count += 1;
            let query = cursor.as_deref();
            let response = self
                .call_with_refresh(async |api| api.novel_series_page(id, query).await)
                .await?;
            let page = unwrap_api_data(response, "novel.series")?;
            if let Some(detail) = page.novel_series_detail {
                series_title = detail.title.or(series_title);
                caption = detail.caption.or(caption);
                if let Some(user) = detail.user {
                    if let Some(uid) = user.id.filter(|&v| v > 0) {
                        author_id = Some(uid);
                    }
                    author_name = user.name.or(author_name);
                }
                if cover_url.is_none() {
                    cover_url = detail
                        .cover_image_urls
                        .as_ref()
                        .and_then(|u| {
                            u.large
                                .as_deref()
                                .or(u.medium.as_deref())
                                .or(u.square_medium.as_deref())
                        })
                        .filter(|s| !s.is_empty())
                        .map(str::to_owned);
                }
                content_count = detail.content_count.or(content_count);
                total_character_count = detail.total_character_count.or(total_character_count);
                is_concluded = detail.is_concluded.or(is_concluded);
                is_original = detail.is_original.or(is_original);
                novel_ai_type = detail.novel_ai_type.or(novel_ai_type);
                first_novel_id = detail.first_novel_id.or(first_novel_id);
                last_novel_id = detail.last_novel_id.or(last_novel_id);
            }
            if first_novel_id.is_none() {
                first_novel_id = page.novel_series_first_novel.as_ref().map(|n| n.id);
            }
            if last_novel_id.is_none() {
                last_novel_id = page.novel_series_latest_novel.as_ref().map(|n| n.id);
            }
            if cover_url.is_none() {
                cover_url = page
                    .novel_series_first_novel
                    .as_ref()
                    .or(page.novel_series_latest_novel.as_ref())
                    .and_then(|n| n.image_urls.as_ref())
                    .and_then(|u| {
                        u.large
                            .as_deref()
                            .or(u.medium.as_deref())
                            .or(u.square_medium.as_deref())
                    })
                    .filter(|s| !s.is_empty())
                    .map(str::to_owned);
            }
            for novel in page.novels {
                if novel.id != 0 && seen.insert(novel.id) {
                    if cover_url.is_none() {
                        cover_url = novel
                            .image_urls
                            .as_ref()
                            .and_then(|u| {
                                u.large
                                    .as_deref()
                                    .or(u.medium.as_deref())
                                    .or(u.square_medium.as_deref())
                            })
                            .filter(|s| !s.is_empty())
                            .map(str::to_owned);
                    }
                    let mut item = mapper::map_novel_summary(&novel);
                    item["seriesId"] = json!(id);
                    if let Some(st) = series_title.as_deref()
                        && item["seriesTitle"].is_null()
                    {
                        item["seriesTitle"] = json!(st);
                    }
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
                fully_loaded = true;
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
        let resolved_count = content_count.unwrap_or(items.len() as u64);
        let resolved_chars = total_character_count.unwrap_or_else(|| {
            items
                .iter()
                .map(|item| item["textLength"].as_u64().unwrap_or(0))
                .sum()
        });
        Ok(json!({
            "seriesId": id,
            "seriesTitle": series_title,
            "caption": caption,
            "authorId": author_id,
            "authorName": author_name,
            "coverUrl": cover_url,
            "contentCount": resolved_count,
            "totalCharacterCount": resolved_chars,
            "isConcluded": is_concluded,
            "isOriginal": is_original,
            "novelAiType": novel_ai_type,
            "firstNovelId": first_novel_id,
            "lastNovelId": last_novel_id,
            "pageCount": page_count,
            "fullyLoaded": fully_loaded,
            "items": items,
        }))
    }

    /// Loads a full Pixiv manga/illust series (`/v1/illust/series`) with TTL + singleflight caching.
    pub(super) async fn load_illust_series(&self, params: &Value) -> Result<Value, PtiloError> {
        let id = required_u64(params, "seriesId")?;
        let force_refresh = params
            .get("forceRefresh")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let max_pages = params
            .get("maxPages")
            .and_then(Value::as_u64)
            .map(|v| (v as usize).clamp(1, DEFAULT_SERIES_MAX_PAGES))
            .unwrap_or(30);
        let cache_key = format!("illust:series:{id}");
        let (mut data, cached) = self
            .cache
            .get_or_fetch(&cache_key, SERIES_CACHE_TTL, force_refresh, || async {
                self.fetch_illust_series_uncached(id, max_pages).await
            })
            .await?;
        if let Some(obj) = data.as_object_mut() {
            obj.insert("cached".to_owned(), json!(cached));
        }
        Ok(envelope(data))
    }

    async fn fetch_illust_series_uncached(
        &self,
        id: u64,
        max_pages: usize,
    ) -> Result<Value, PtiloError> {
        let mut last_order: Option<usize> = None;
        let mut seen = HashSet::new();
        let mut items = Vec::new();
        let mut series_title = None::<String>;
        let mut caption = None::<String>;
        let mut author_id = None::<u64>;
        let mut author_name = None::<String>;
        let mut cover_url = None::<String>;
        let mut content_count = None::<u64>;
        let mut page_count = 0usize;
        let mut fully_loaded = false;

        while page_count < max_pages {
            page_count += 1;
            let id_str = id.to_string();
            let order_str = last_order.map(|v| v.to_string());
            let mut query = vec![("series_id", id_str.as_str()), ("filter", "for_ios")];
            if let Some(order) = order_str.as_deref() {
                query.push(("last_order", order));
            }
            let raw: Value = self
                .call_with_refresh(async |api| {
                    self.web
                        .read_json(
                            &self.local,
                            api.access_token().await.as_deref(),
                            "/v1/illust/series",
                            &query,
                        )
                        .await
                })
                .await?;
            if page_count == 1
                && let Some(detail) = raw.get("illust_series_detail").and_then(Value::as_object)
            {
                series_title = detail
                    .get("title")
                    .and_then(Value::as_str)
                    .map(str::to_owned);
                caption = detail
                    .get("caption")
                    .and_then(Value::as_str)
                    .map(str::to_owned);
                content_count = detail
                    .get("series_work_count")
                    .and_then(Value::as_u64)
                    .or_else(|| detail.get("content_count").and_then(Value::as_u64));
                if let Some(user) = detail.get("user").and_then(Value::as_object) {
                    author_id = user.get("id").and_then(Value::as_u64);
                    author_name = user.get("name").and_then(Value::as_str).map(str::to_owned);
                }
                cover_url = detail
                    .get("cover_image_urls")
                    .and_then(|u| u.get("medium").or_else(|| u.get("large")))
                    .and_then(Value::as_str)
                    .filter(|s| !s.is_empty())
                    .map(str::to_owned);
            }
            let page_illusts = raw
                .get("illusts")
                .and_then(Value::as_array)
                .cloned()
                .unwrap_or_default();
            if page_illusts.is_empty() {
                fully_loaded = true;
                break;
            }
            let mut added_this_page = 0usize;
            for raw_illust in page_illusts {
                if let Ok(illust) =
                    serde_json::from_value::<pixiv_client::models::illust::Illust>(raw_illust)
                    && illust.id != 0
                    && seen.insert(illust.id)
                {
                    let mut mapped = mapper::map_illust_summary(&illust);
                    mapped["seriesId"] = json!(id);
                    if let Some(st) = series_title.as_deref()
                        && mapped["seriesTitle"].is_null()
                    {
                        mapped["seriesTitle"] = json!(st);
                    }
                    if cover_url.is_none() {
                        cover_url = mapped
                            .get("previewUrl")
                            .and_then(Value::as_str)
                            .filter(|s| !s.is_empty())
                            .map(str::to_owned);
                    }
                    items.push(mapped);
                    added_this_page += 1;
                }
            }
            let next_url = raw
                .get("next_url")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty());
            if next_url.is_none() || added_this_page == 0 {
                fully_loaded = next_url.is_none();
                break;
            }
            last_order = Some(items.len());
        }

        // `/v1/illust/series` returns newest-first; reverse so episode 1 is first (matching Ptilo series UX).
        items.reverse();
        Ok(json!({
            "seriesId": id,
            "seriesTitle": series_title,
            "caption": caption,
            "authorId": author_id,
            "authorName": author_name,
            "coverUrl": cover_url,
            "contentCount": content_count.unwrap_or(items.len() as u64),
            "pageCount": page_count,
            "fullyLoaded": fully_loaded,
            "items": items,
        }))
    }

    async fn resolve_chapters_for_merge(
        &self,
        selected: Vec<(Option<u64>, Value, Option<String>)>,
        fast_text_only: bool,
        skip_failed: bool,
        concurrency: usize,
    ) -> Result<(Vec<NovelMergeCandidate>, Vec<Value>), PtiloError> {
        let concurrency = concurrency.clamp(1, 6);
        let results: Vec<Result<NovelMergeCandidate, (String, String, PtiloError)>> =
            stream::iter(selected.into_iter().map(|(id, item, local_text)| async move {
                let key = item["id"].as_str().unwrap_or_default().to_owned();
                let title = item["title"].as_str().unwrap_or_default().to_owned();
                let novel_res = match local_text {
                    Some(text) => Ok(json!({"text": text})),
                    None => {
                        let novel_id = id.expect("validated remote id");
                        let has_meta = !title.trim().is_empty()
                            && !item["authorName"]
                                .as_str()
                                .unwrap_or_default()
                                .trim()
                                .is_empty();
                        if fast_text_only && has_meta {
                            self.read_novel_text_only(novel_id).await
                        } else {
                            self.read_novel_content(novel_id).await
                        }
                    }
                };
                match novel_res.and_then(|novel| download_candidate(&item, &novel)) {
                    Ok(candidate) => Ok(candidate),
                    Err(error) => Err((key, title, error)),
                }
            }))
            .buffered(concurrency)
            .collect()
            .await;

        let mut chapters = Vec::new();
        let mut failed = Vec::new();
        for res in results {
            match res {
                Ok(candidate) => chapters.push(candidate),
                Err((key, title, error)) => {
                    if !skip_failed {
                        return Err(error);
                    }
                    failed.push(json!({
                        "id": key,
                        "title": title,
                        "message": error.to_string(),
                    }));
                }
            }
        }
        Ok((chapters, failed))
    }

    async fn publish_merged_book(
        &self,
        params: &Value,
        chapters: Vec<NovelMergeCandidate>,
        book_title: String,
        format: &'static str,
    ) -> Result<(String, usize), PtiloError> {
        let stem = sanitize_book_stem(&book_title);
        // Stable identity for retries; different titles/order/formats do not overwrite each other.
        let unique = json!([
            book_title,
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
        let filename = format!("{stem}-{suffix}.{format}");
        let folder = super::download_paths::resolve_download_dir(
            &self.local,
            params,
            Path::new("pixiv/novels/merged"),
        );
        let path = folder.join(filename);
        let count = chapters.len();
        let size = write_novel_book(path.clone(), chapters, book_title.clone(), format).await?;
        let path_str = path.to_string_lossy().into_owned();
        let native_id = format!("novel-merge:{suffix}");
        self.local.with_conn(|connection| {
            crate::booru_download_and_diag::upsert_download_task(
                connection,
                &format!("pixiv:{native_id}"),
                "pixiv",
                &native_id,
                "Pixiv",
                &book_title,
                "",
                &path_str,
                "COMPLETED",
                size as i64,
                size as i64,
                None,
                current_unix_ms(),
            )
        })?;
        Ok((path_str, count))
    }

    pub(super) async fn download_novels(&self, params: &Value) -> Result<Value, PtiloError> {
        let format = export_format(params["format"].as_str())?;
        let items = params["items"]
            .as_array()
            .filter(|items| !items.is_empty())
            .ok_or_else(|| invalid("select at least one novel"))?;
        let mode = match params["mode"].as_str() {
            Some("merge") => "merge",
            Some("merge_per_series") => "merge_per_series",
            Some("individual") => "individual",
            _ => return Err(invalid("unsupported novel download mode")),
        };
        let skip_failed = params
            .get("skipFailed")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let fast_text_only = params
            .get("fastTextOnly")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let concurrency = params
            .get("concurrency")
            .and_then(Value::as_u64)
            .map(|v| (v as usize).clamp(1, 6))
            .unwrap_or(1);

        let is_merge_mode = mode != "individual";
        let mut seen = HashSet::new();
        let mut selected = Vec::new();
        for item in items {
            let key = required_str(item, "id")?;
            let local_text = item["content"]
                .as_str()
                .filter(|text| !text.trim().is_empty())
                .map(str::to_owned);
            let id = key.parse::<u64>().ok().filter(|id| *id > 0);
            if id.is_none() && !(is_merge_mode && local_text.is_some()) {
                return Err(invalid(format!("invalid download novel id: {key}")));
            }
            if seen.insert(key.to_owned()) {
                selected.push((id, item.clone(), local_text));
            }
        }

        if mode == "individual" {
            let mut failed = Vec::new();
            let mut files = Vec::new();
            let results: Vec<(u64, String, Result<Value, PtiloError>)> =
                stream::iter(selected.into_iter().map(|(id, item, _)| async move {
                    let id = id.expect("validated remote id");
                    let title = item["title"].as_str().unwrap_or_default().to_owned();
                    let res = self
                        .download_novel(&json!({
                            "novelId": id, "format": format, "title": item["title"],
                            "authorName": item["authorName"], "tags": item["tags"],
                            "outputDir": params["outputDir"], "relativePath": params["relativePath"],
                        }))
                        .await;
                    (id, title, res)
                }))
                .buffered(concurrency)
                .collect()
                .await;
            for (id, title, res) in results {
                match res {
                    Ok(result) => files.push(result["data"]["outputPath"].clone()),
                    Err(error) => failed.push(json!({
                        "id": id.to_string(),
                        "title": title,
                        "message": error.to_string(),
                    })),
                }
            }
            return Ok(envelope(json!({
                "completedCount": files.len(),
                "failed": failed,
                "files": files,
            })));
        }

        if mode == "merge_per_series" {
            // Group by series preserving first-seen series order; standalone works stay individual.
            let mut group_order: Vec<String> = Vec::new();
            let mut grouped: HashMap<String, Vec<(Option<u64>, Value, Option<String>)>> =
                HashMap::new();
            let mut standalones: Vec<(Option<u64>, Value, Option<String>)> = Vec::new();
            for entry in selected {
                if let Some(gkey) = series_group_key_for_item(&entry.1) {
                    if !grouped.contains_key(&gkey) {
                        group_order.push(gkey.clone());
                    }
                    grouped.entry(gkey).or_default().push(entry);
                } else {
                    standalones.push(entry);
                }
            }

            let mut files = Vec::new();
            let mut all_failed = Vec::new();
            let mut total_completed = 0usize;
            let mut merged_books = 0usize;

            for gkey in group_order {
                let group_items = grouped.remove(&gkey).unwrap_or_default();
                let (chapters, failed) = self
                    .resolve_chapters_for_merge(
                        group_items,
                        fast_text_only,
                        skip_failed,
                        concurrency,
                    )
                    .await?;
                all_failed.extend(failed);
                if chapters.is_empty() {
                    continue;
                }
                let book_title = novel_merge_engine::suggest_book_title(&chapters);
                let (path_str, count) = self
                    .publish_merged_book(params, chapters, book_title, format)
                    .await?;
                files.push(json!(path_str));
                total_completed += count;
                merged_books += 1;
            }

            for (id, item, local_text) in standalones {
                if let Some(novel_id) = id {
                    match self
                        .download_novel(&json!({
                            "novelId": novel_id, "format": format, "title": item["title"],
                            "authorName": item["authorName"], "tags": item["tags"],
                            "outputDir": params["outputDir"], "relativePath": params["relativePath"],
                        }))
                        .await
                    {
                        Ok(result) => {
                            files.push(result["data"]["outputPath"].clone());
                            total_completed += 1;
                        }
                        Err(error) => {
                            if !skip_failed {
                                return Err(error);
                            }
                            all_failed.push(json!({
                                "id": novel_id.to_string(),
                                "title": item["title"].as_str().unwrap_or_default(),
                                "message": error.to_string(),
                            }));
                        }
                    }
                } else if let Some(text) = local_text {
                    let cand = download_candidate(&item, &json!({"text": text}))?;
                    let book_title = novel_merge_engine::suggest_book_title(std::slice::from_ref(&cand));
                    let (path_str, count) = self
                        .publish_merged_book(params, vec![cand], book_title, format)
                        .await?;
                    files.push(json!(path_str));
                    total_completed += count;
                    merged_books += 1;
                }
            }

            if total_completed == 0 {
                return Err(PtiloError::Internal {
                    message: "全部章节抓取失败，未生成任何文件".into(),
                });
            }

            return Ok(envelope(json!({
                "completedCount": total_completed,
                "mergedBooks": merged_books,
                "skippedCount": all_failed.len(),
                "failed": all_failed,
                "outputPath": files.first().cloned(),
                "files": files,
            })));
        }

        // Single merged anthology (`mode == "merge"`).
        let (chapters, failed) = self
            .resolve_chapters_for_merge(selected, fast_text_only, skip_failed, concurrency)
            .await?;
        if chapters.is_empty() {
            return Err(PtiloError::Internal {
                message: "全部章节抓取失败，无法生成合并文件".into(),
            });
        }
        let title = params["bookTitle"]
            .as_str()
            .map(str::trim)
            .filter(|title| !title.is_empty())
            .map(str::to_owned)
            .unwrap_or_else(|| novel_merge_engine::suggest_book_title(&chapters));
        let (path_str, count) = self
            .publish_merged_book(params, chapters, title, format)
            .await?;
        Ok(envelope(json!({
            "completedCount": count,
            "skippedCount": failed.len(),
            "failed": failed,
            "outputPath": path_str,
            "files": [path_str],
        })))
    }
}
