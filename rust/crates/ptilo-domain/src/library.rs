use std::collections::{HashMap, HashSet};

use serde::{Deserialize, Serialize};

/// Generic library artwork descriptor used across Bookmarks, Mirror, Keep, Watch Later, R-18, and History.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LibraryItemInput {
    pub id: String,
    #[serde(default)]
    pub numeric_id: i64,
    #[serde(default)]
    pub title: String,
    #[serde(default)]
    pub author_id: String,
    #[serde(default)]
    pub author_name: String,
    #[serde(default = "default_work_type")]
    pub work_type: String,
    #[serde(default)]
    pub tags: Vec<String>,
    #[serde(default)]
    pub bookmarks: i64,
    #[serde(default)]
    pub is_r18: bool,
    #[serde(default)]
    pub is_ai: bool,
    #[serde(default)]
    pub is_bookmarked: bool,
    #[serde(default)]
    pub added_at: i64,
    #[serde(default)]
    pub batch_id: String,
    #[serde(default)]
    pub source_id: String,
}

fn default_work_type() -> String {
    "illust".to_string()
}

/// Multi-dimensional filter & sort parameters for library shelves.
#[derive(Debug, Clone, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LibraryFilterQuery {
    #[serde(default)]
    pub section: String,
    #[serde(default)]
    pub query: String,
    #[serde(default)]
    pub tag: Option<String>,
    #[serde(default)]
    pub media_type: String,
    #[serde(default)]
    pub r18_mode: String,
    #[serde(default)]
    pub sort: String,
    #[serde(default)]
    pub muted_tags: Vec<String>,
    #[serde(default)]
    pub kept_ids: Vec<i64>,
    #[serde(default)]
    pub bookmarked_ids: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TagCountEntry {
    pub tag: String,
    pub count: usize,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ArtistSummaryEntry {
    pub artist_id: String,
    pub artist_name: String,
    pub works_count: usize,
    pub total_bookmarks: i64,
    pub sample_work_id: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LibraryFilterResult {
    pub matched_ids: Vec<String>,
    pub matched_indices: Vec<usize>,
    pub total_count: usize,
    pub matched_count: usize,
    pub top_tags: Vec<TagCountEntry>,
    pub artists: Vec<ArtistSummaryEntry>,
}

/// Filters, sorts, and aggregates library items across Bookmarks, Mirror, Keep, Watch Later, R-18, and Artists.
pub fn filter_library_items(
    items: &[LibraryItemInput],
    query: &LibraryFilterQuery,
) -> LibraryFilterResult {
    let section = query.section.trim().to_ascii_lowercase();
    let media_type = query.media_type.trim().to_ascii_lowercase();
    let r18_mode = query.r18_mode.trim().to_ascii_lowercase();
    let sort = query.sort.trim().to_ascii_lowercase();
    let needle = query.query.trim().to_ascii_lowercase();
    let selected_tag = query
        .tag
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_ascii_lowercase);

    let muted_set: HashSet<String> = query
        .muted_tags
        .iter()
        .map(|t| t.trim().to_ascii_lowercase())
        .filter(|t| !t.is_empty())
        .collect();
    let kept_set: HashSet<i64> = query.kept_ids.iter().copied().collect();
    let bookmarked_set: HashSet<&str> = query.bookmarked_ids.iter().map(String::as_str).collect();

    let mut tag_counts: HashMap<String, usize> = HashMap::new();
    let mut artist_map: HashMap<String, ArtistSummaryEntry> = HashMap::new();
    let mut matched: Vec<(usize, &LibraryItemInput)> = Vec::new();

    for (idx, item) in items.iter().enumerate() {
        let section_ok = match section.as_str() {
            "r18" => item_matches_r18(item, &r18_mode),
            "keep" => kept_set.is_empty() || kept_set.contains(&item.numeric_id),
            "bookmarks" => {
                bookmarked_set.is_empty()
                    || item.is_bookmarked
                    || bookmarked_set.contains(item.id.as_str())
            }
            _ => true,
        };
        if !section_ok {
            continue;
        }

        if section != "mute"
            && !muted_set.is_empty()
            && item
                .tags
                .iter()
                .any(|t| muted_set.contains(&t.trim().to_ascii_lowercase()))
        {
            continue;
        }

        if !matches_media_lens(&item.work_type, &media_type) {
            continue;
        }

        // Accumulate facets from section+media eligible items before tag/keyword narrowing.
        for tag in &item.tags {
            let trimmed = tag.trim();
            if !trimmed.is_empty() {
                *tag_counts.entry(trimmed.to_string()).or_insert(0) += 1;
            }
        }
        if !item.author_id.is_empty() {
            let entry =
                artist_map
                    .entry(item.author_id.clone())
                    .or_insert_with(|| ArtistSummaryEntry {
                        artist_id: item.author_id.clone(),
                        artist_name: item.author_name.clone(),
                        works_count: 0,
                        total_bookmarks: 0,
                        sample_work_id: item.id.clone(),
                    });
            entry.works_count += 1;
            entry.total_bookmarks = entry.total_bookmarks.saturating_add(item.bookmarks.max(0));
        }

        if let Some(ref req_tag) = selected_tag {
            let has_tag = item
                .tags
                .iter()
                .any(|t| t.trim().to_ascii_lowercase() == *req_tag);
            if !has_tag {
                continue;
            }
        }

        if !needle.is_empty() {
            let matched_q = item.title.to_ascii_lowercase().contains(&needle)
                || item.author_name.to_ascii_lowercase().contains(&needle)
                || item.author_id.to_ascii_lowercase().contains(&needle)
                || item.id.to_ascii_lowercase().contains(&needle)
                || item
                    .tags
                    .iter()
                    .any(|t| t.to_ascii_lowercase().contains(&needle));
            if !matched_q {
                continue;
            }
        }

        matched.push((idx, item));
    }

    match sort.as_str() {
        "oldest" => matched.sort_by(|a, b| a.1.added_at.cmp(&b.1.added_at).then(a.0.cmp(&b.0))),
        "recent" => matched.sort_by(|a, b| b.1.added_at.cmp(&a.1.added_at).then(a.0.cmp(&b.0))),
        "bookmarks" => {
            matched.sort_by(|a, b| b.1.bookmarks.cmp(&a.1.bookmarks).then(a.0.cmp(&b.0)))
        }
        "title" => matched.sort_by(|a, b| {
            a.1.title
                .to_ascii_lowercase()
                .cmp(&b.1.title.to_ascii_lowercase())
                .then(a.0.cmp(&b.0))
        }),
        _ => {}
    }

    let mut top_tags: Vec<TagCountEntry> = tag_counts
        .into_iter()
        .map(|(tag, count)| TagCountEntry { tag, count })
        .collect();
    top_tags.sort_by(|a, b| b.count.cmp(&a.count).then(a.tag.cmp(&b.tag)));
    top_tags.truncate(15);

    let mut artists: Vec<ArtistSummaryEntry> = artist_map.into_values().collect();
    artists.sort_by(|a, b| {
        b.works_count
            .cmp(&a.works_count)
            .then(b.total_bookmarks.cmp(&a.total_bookmarks))
            .then(a.artist_name.cmp(&b.artist_name))
    });

    let matched_ids = matched.iter().map(|(_, it)| it.id.clone()).collect();
    let matched_indices = matched.iter().map(|(idx, _)| *idx).collect();

    LibraryFilterResult {
        matched_ids,
        matched_indices,
        total_count: items.len(),
        matched_count: matched.len(),
        top_tags,
        artists,
    }
}

fn matches_media_lens(work_type: &str, media_type: &str) -> bool {
    match media_type {
        "" | "all" => true,
        "pictures" => !work_type.eq_ignore_ascii_case("novel"),
        "illust" => work_type.eq_ignore_ascii_case("illust"),
        "manga" => work_type.eq_ignore_ascii_case("manga"),
        "ugoira" => work_type.eq_ignore_ascii_case("ugoira"),
        "novel" | "novels" => work_type.eq_ignore_ascii_case("novel"),
        _ => true,
    }
}

fn item_matches_r18(item: &LibraryItemInput, r18_mode: &str) -> bool {
    let has_r18_tag = item
        .tags
        .iter()
        .any(|t| t.to_ascii_uppercase().contains("R-18"));
    let has_r18g_tag = item
        .tags
        .iter()
        .any(|t| t.to_ascii_uppercase().contains("R-18G"));
    let is_r18 = item.is_r18 || has_r18_tag;
    if !is_r18 {
        return false;
    }
    match r18_mode {
        "week_r18g" | "r18g" => has_r18g_tag,
        _ => true,
    }
}
