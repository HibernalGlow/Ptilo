//! Artist workspace & reader helper capabilities absorbed from Parfait & PixEz:
//! - Artist tag histogram + client-side filtering (tag, minBookmarks, AI, R18, keyword)
//! - Novel TXT export & local TXT import
//! - Artwork metadata TXT sidecar formatter for batch downloads

use std::collections::HashMap;
use std::path::Path;

use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

/// Extracts top tag frequency facets from mapped artwork summary JSON objects.
pub fn extract_artist_tag_summary(items: &[Value], max_tags: usize) -> Vec<Value> {
    let mut counts: HashMap<String, (usize, Option<String>)> = HashMap::new();
    for item in items {
        if let Some(details) = item.get("tagDetails").and_then(Value::as_array) {
            for td in details {
                if let Some(name) = td.get("name").and_then(Value::as_str) {
                    let clean = name.trim();
                    if clean.is_empty() {
                        continue;
                    }
                    let translated = td
                        .get("translatedName")
                        .and_then(Value::as_str)
                        .map(str::trim)
                        .filter(|s| !s.is_empty())
                        .map(ToOwned::to_owned);
                    let entry = counts
                        .entry(clean.to_string())
                        .or_insert((0, translated.clone()));
                    entry.0 += 1;
                    if entry.1.is_none() && translated.is_some() {
                        entry.1 = translated;
                    }
                }
            }
        } else if let Some(tags) = item.get("tags").and_then(Value::as_array) {
            for t in tags {
                if let Some(name) = t.as_str() {
                    let clean = name.trim();
                    if !clean.is_empty() {
                        counts.entry(clean.to_string()).or_insert((0, None)).0 += 1;
                    }
                }
            }
        }
    }
    let mut sorted: Vec<(String, usize, Option<String>)> =
        counts.into_iter().map(|(k, (c, tr))| (k, c, tr)).collect();
    sorted.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
    sorted
        .into_iter()
        .take(max_tags)
        .map(|(name, count, translated)| {
            json!({
                "name": name,
                "translatedName": translated,
                "count": count,
            })
        })
        .collect()
}

/// Parfait-style client-side artist works filter (tag, minBookmarks, r18Mode, aiMode, keyword).
pub fn filter_artist_works(params: &Value) -> Value {
    let items = params
        .get("items")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let tag_filter = params
        .get("tag")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_ascii_lowercase);
    let keyword = params
        .get("keyword")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_ascii_lowercase);
    let min_bookmarks = params
        .get("minBookmarks")
        .and_then(Value::as_u64)
        .unwrap_or(0);
    let r18_mode = params
        .get("r18Mode")
        .and_then(Value::as_str)
        .unwrap_or("all")
        .to_ascii_lowercase();
    let ai_mode = params
        .get("aiMode")
        .and_then(Value::as_str)
        .unwrap_or("all")
        .to_ascii_lowercase();

    let tags_summary = extract_artist_tag_summary(&items, 40);
    let filtered: Vec<Value> = items
        .into_iter()
        .filter(|item| {
            let bookmarks = item
                .get("totalBookmarks")
                .or_else(|| item.get("bookmarkCount"))
                .and_then(Value::as_u64)
                .unwrap_or(0);
            if bookmarks < min_bookmarks {
                return false;
            }
            let is_r18 = item.get("isR18").and_then(Value::as_bool).unwrap_or(false)
                || item.get("xRestrict").and_then(Value::as_u64).unwrap_or(0) > 0;
            if r18_mode == "safe" && is_r18 {
                return false;
            }
            if r18_mode == "r18" && !is_r18 {
                return false;
            }
            let is_ai = item
                .get("isAiGenerated")
                .and_then(Value::as_bool)
                .unwrap_or(false)
                || item.get("aiType").and_then(Value::as_u64).unwrap_or(0) == 2;
            if ai_mode == "hide_ai" && is_ai {
                return false;
            }
            if ai_mode == "only_ai" && !is_ai {
                return false;
            }
            if let Some(ref tf) = tag_filter {
                let matched_tag = item
                    .get("tags")
                    .and_then(Value::as_array)
                    .is_some_and(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .any(|t| t.to_ascii_lowercase() == *tf)
                    })
                    || item
                        .get("tagDetails")
                        .and_then(Value::as_array)
                        .is_some_and(|arr| {
                            arr.iter().any(|td| {
                                td.get("name")
                                    .and_then(Value::as_str)
                                    .is_some_and(|n| n.to_ascii_lowercase() == *tf)
                                    || td
                                        .get("translatedName")
                                        .and_then(Value::as_str)
                                        .is_some_and(|n| n.to_ascii_lowercase() == *tf)
                            })
                        });
                if !matched_tag {
                    return false;
                }
            }
            if let Some(ref kw) = keyword {
                let title = item
                    .get("title")
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_ascii_lowercase();
                let in_tags = item
                    .get("tags")
                    .and_then(Value::as_array)
                    .is_some_and(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .any(|t| t.to_ascii_lowercase().contains(kw))
                    });
                if !title.contains(kw) && !in_tags {
                    return false;
                }
            }
            true
        })
        .collect();

    json!({
        "totalCount": filtered.len(),
        "items": filtered,
        "artistTags": tags_summary,
    })
}

/// Parfait-style novel TXT export with header metadata.
pub async fn export_novel_to_txt(
    dest_path: &Path,
    title: &str,
    author: &str,
    novel_id: u64,
    tags: &[String],
    text: &str,
) -> Result<Value, PtiloError> {
    if let Some(parent) = dest_path.parent() {
        tokio::fs::create_dir_all(parent)
            .await
            .map_err(|e| PtiloError::Storage {
                message: format!("failed to create novel export dir: {e}"),
            })?;
    }
    let header = format!(
        "{title}\n作者: {author}\nID: {novel_id}\n标签: {}\n{}\n\n{text}\n",
        tags.join(", "),
        "=".repeat(32)
    );
    let destination = dest_path.to_path_buf();
    let bytes = header.clone().into_bytes();
    tokio::task::spawn_blocking(move || {
        freya_download_core::atomic_write_bytes(&destination, &bytes, false)
    })
    .await
    .map_err(|error| PtiloError::Storage {
        message: error.to_string(),
    })?
    .map_err(|error| PtiloError::Storage {
        message: error.to_string(),
    })?;
    Ok(json!({
        "destPath": dest_path.to_string_lossy(),
        "sizeBytes": header.len(),
    }))
}

/// Parfait-style local TXT novel import.
pub async fn import_novel_from_txt(source_path: &Path) -> Result<Value, PtiloError> {
    let raw = tokio::fs::read_to_string(source_path)
        .await
        .map_err(|e| PtiloError::Storage {
            message: format!("failed to read local txt novel: {e}"),
        })?;
    let title = source_path
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("Imported Novel")
        .to_string();
    let char_count = raw.chars().count();
    Ok(json!({
        "title": title,
        "sourcePath": source_path.to_string_lossy(),
        "charCount": char_count,
        "text": raw,
    }))
}

/// Formats a Parfait-style TXT metadata sidecar for a downloaded artwork.
pub fn format_artwork_metadata_txt(illust: &Value) -> String {
    let id = illust.get("id").and_then(Value::as_u64).unwrap_or(0);
    let title = illust.get("title").and_then(Value::as_str).unwrap_or("");
    let author = illust
        .get("authorName")
        .and_then(Value::as_str)
        .unwrap_or("");
    let author_id = illust.get("authorId").and_then(Value::as_u64).unwrap_or(0);
    let caption = illust.get("caption").and_then(Value::as_str).unwrap_or("");
    let tags: Vec<&str> = illust
        .get("tags")
        .and_then(Value::as_array)
        .map(|arr| arr.iter().filter_map(Value::as_str).collect())
        .unwrap_or_default();
    format!(
        "Title: {title}\nID: {id}\nURL: https://www.pixiv.net/artworks/{id}\nAuthor: {author} (UID: {author_id})\nTags: {}\n\nCaption:\n{caption}\n",
        tags.join(", ")
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn artist_works_filter_extracts_tags_and_filters_by_bookmarks() {
        let res = filter_artist_works(&json!({
            "minBookmarks": 500,
            "tag": "ptilopsis",
            "aiMode": "hide_ai",
            "items": [
                { "id": 1, "title": "A", "totalBookmarks": 1200, "tags": ["ptilopsis", "solo"], "aiType": 1 },
                { "id": 2, "title": "B", "totalBookmarks": 200, "tags": ["ptilopsis"], "aiType": 1 },
                { "id": 3, "title": "C", "totalBookmarks": 900, "tags": ["ptilopsis"], "aiType": 2 }
            ]
        }));
        assert_eq!(res["totalCount"], 1);
        assert_eq!(res["items"][0]["id"], 1);
        assert_eq!(res["artistTags"][0]["name"], "ptilopsis");
        assert_eq!(res["artistTags"][0]["count"], 3);
    }

    #[tokio::test]
    async fn novel_txt_export_and_import_roundtrip() {
        let path = std::env::temp_dir().join(format!("ptilo_novel_txt_{}.txt", std::process::id()));
        let _ = std::fs::remove_file(&path);
        export_novel_to_txt(
            &path,
            "白面鸮的午后",
            "Author",
            1001,
            &["ptilopsis".into()],
            "正文第一段。",
        )
        .await
        .unwrap();
        let imported = import_novel_from_txt(&path).await.unwrap();
        assert!(imported["text"].as_str().unwrap().contains("正文第一段。"));
        let _ = std::fs::remove_file(&path);
    }
}
