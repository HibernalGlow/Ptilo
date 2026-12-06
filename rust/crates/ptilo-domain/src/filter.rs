use serde::{Deserialize, Serialize};

use crate::models::{
    CollectedWorkSummary, IllustContentType, RatioPattern, ResolutionBucket, ShaftAiMode,
    ShaftR18Mode,
};

const DEFAULT_AI_TAGS: &[&str] = &[
    "ai生成",
    "ai-generated",
    "aiイラスト",
    "novelai",
    "stablediffusion",
    "stable_diffusion",
    "midjourney",
];

/// Non-destructive secondary filter matching `LocalRankingSecondaryFilter.kt`.
#[derive(Debug, Clone, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LocalRankingSecondaryFilter {
    #[serde(default)]
    pub keyword: String,
    #[serde(default)]
    pub content_type: IllustContentType,
    #[serde(default)]
    pub ai_mode: ShaftAiMode,
    #[serde(default)]
    pub r18_mode: ShaftR18Mode,
    #[serde(default)]
    pub ratio_pattern: Option<RatioPattern>,
    #[serde(default)]
    pub resolution_bucket: Option<ResolutionBucket>,
    #[serde(default)]
    pub min_bookmarks: Option<i32>,
    #[serde(default)]
    pub max_bookmarks: Option<i32>,
    #[serde(default)]
    pub hide_bookmarked: bool,
    #[serde(default)]
    pub start_date: Option<String>,
    #[serde(default)]
    pub end_date: Option<String>,
}

impl LocalRankingSecondaryFilter {
    pub fn active_count(&self) -> usize {
        let mut count = 0;
        if !self.keyword.trim().is_empty() {
            count += 1;
        }
        if self.content_type != IllustContentType::IllustAndMangaAndUgoira {
            count += 1;
        }
        if self.ai_mode != ShaftAiMode::All {
            count += 1;
        }
        if self.r18_mode != ShaftR18Mode::All {
            count += 1;
        }
        if self.ratio_pattern.is_some() {
            count += 1;
        }
        if self.resolution_bucket.is_some() {
            count += 1;
        }
        if self.min_bookmarks.is_some() || self.max_bookmarks.is_some() {
            count += 1;
        }
        if self.hide_bookmarked {
            count += 1;
        }
        if self.start_date.is_some() || self.end_date.is_some() {
            count += 1;
        }
        count
    }

    pub fn is_active(&self) -> bool {
        self.active_count() > 0
    }

    pub fn matches(&self, work: &CollectedWorkSummary, ai_tag_assist: bool) -> bool {
        if self.hide_bookmarked && work.is_bookmarked {
            return false;
        }
        if !self.content_type.accepts(&work.work_type) {
            return false;
        }
        if let Some(ratio) = self.ratio_pattern
            && !ratio.accepts(work.width, work.height)
        {
            return false;
        }
        if let Some(res) = self.resolution_bucket
            && !res.accepts(work.width, work.height)
        {
            return false;
        }
        if !self.r18_mode.accepts(work.restriction) {
            return false;
        }
        if self.min_bookmarks.is_some() || self.max_bookmarks.is_some() {
            let Some(bm) = work.bookmarks else {
                return false;
            };
            if let Some(min) = self.min_bookmarks
                && bm < min
            {
                return false;
            }
            if let Some(max) = self.max_bookmarks
                && bm > max
            {
                return false;
            }
        }
        if self.ai_mode != ShaftAiMode::All {
            let ai_tagged = ai_tag_assist && has_ai_tag(&work.tags);
            let effective_ai_type = if work.ai_type == 2 || ai_tagged {
                2
            } else {
                work.ai_type
            };
            if !self.ai_mode.accepts(effective_ai_type) {
                return false;
            }
        }
        if !accepts_date_range(
            &work.create_date_iso,
            self.start_date.as_deref(),
            self.end_date.as_deref(),
        ) {
            return false;
        }

        let needle = self.keyword.trim();
        if !needle.is_empty() {
            let tokens: Vec<String> = needle
                .split_whitespace()
                .map(|t| t.to_lowercase())
                .collect();
            let title_low = work.title.to_lowercase();
            let author_low = work.author.to_lowercase();
            let tags_low: Vec<String> = work.tags.iter().map(|t| t.to_lowercase()).collect();
            let matched_all = tokens.iter().all(|tok| {
                title_low.contains(tok)
                    || author_low.contains(tok)
                    || tags_low.iter().any(|tag| tag.contains(tok))
            });
            if !matched_all {
                return false;
            }
        }
        true
    }

    /// Applies non-destructive filtering over an existing slice without mutating the source list.
    pub fn filter_works<'a>(
        &self,
        works: &'a [CollectedWorkSummary],
        ai_tag_assist: bool,
    ) -> Vec<&'a CollectedWorkSummary> {
        works
            .iter()
            .filter(|w| self.matches(w, ai_tag_assist))
            .collect()
    }
}

pub fn has_ai_tag(tags: &[String]) -> bool {
    tags.iter().any(|tag| {
        let lower = tag.trim().to_lowercase();
        DEFAULT_AI_TAGS.iter().any(|&kw| lower == kw)
    })
}

/// Extracts `(\d+)users入り` popularity bucket from a Pixiv search query (aligned with `ShaftSearchFilterV3.kt`).
pub fn extract_users_iri_bucket(query: &str) -> (String, Option<i32>) {
    let mut kept = Vec::new();
    let mut bucket = None;
    for token in query.split_whitespace() {
        if let Some(prefix) = token.strip_suffix("users入り")
            && let Ok(val) = prefix.parse::<i32>()
            && matches!(val, 100 | 500 | 1000 | 5000 | 10000 | 30000 | 50000)
        {
            bucket = Some(val);
            continue;
        }
        kept.push(token);
    }
    (kept.join(" "), bucket)
}

pub fn accepts_date_range(
    create_date_iso: &str,
    start_date: Option<&str>,
    end_date: Option<&str>,
) -> bool {
    if start_date.is_none() && end_date.is_none() {
        return true;
    }
    let trimmed = create_date_iso.trim();
    if trimmed.len() < 10 {
        return true;
    }
    let day = &trimmed[..10];
    if !is_valid_iso_day(day) {
        return true;
    }
    if let Some(start) = start_date
        && day < start
    {
        return false;
    }
    if let Some(end) = end_date
        && day > end
    {
        return false;
    }
    true
}

fn is_valid_iso_day(day: &str) -> bool {
    let bytes = day.as_bytes();
    bytes.len() == 10
        && bytes[4] == b'-'
        && bytes[7] == b'-'
        && bytes[0..4].iter().all(u8::is_ascii_digit)
        && bytes[5..7].iter().all(u8::is_ascii_digit)
        && bytes[8..10].iter().all(u8::is_ascii_digit)
}
