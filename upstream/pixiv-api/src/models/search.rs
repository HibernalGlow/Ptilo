use chrono::NaiveDate;
use serde::{Deserialize, Serialize};
use std::str::FromStr;

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
pub struct SearchOptions {
    /// Sort results by popularity or recency. Defaults to `date_desc` on the API side.
    pub sort: Option<SearchSort>,

    /// How the keyword is matched against works. Defaults to `partial_match_for_tags`.
    pub target: Option<SearchTarget>,

    /// Page offset. Cannot go higher than 5000, so use it along side `start_date`/`end_date`.
    pub offset: Option<u32>,

    /// Include works that may violate the pixiv guidelines.
    ///
    /// Accepted by the API; the effect could not be exercised in live smoke tests.
    pub include_potential_violation_works: Option<bool>,

    /// Hide AI-generated works from the results (sends `search_ai_type=1`).
    ///
    /// Only takes effect for accounts that chose "display AI-generated work"
    /// in their pixiv settings — otherwise the account-level setting dominates
    /// and the parameter is ignored by the server.
    pub hide_ai_works: Option<bool>,

    /// Only include works posted on or after this date. Cannot make a range bigger than 1 year.
    ///
    /// Verified live: results are strictly restricted to the date range.
    pub start_date: Option<NaiveDate>,

    /// Only include works posted on or before this date. Cannot make a range bigger than 1 year.
    ///
    /// Verified live: results are strictly restricted to the date range.
    pub end_date: Option<NaiveDate>,

    /// The content type to return.
    ///
    /// Verified live: results strictly match the requested type (e.g. only manga).
    pub content_type: Option<SearchContentType>,

    /// Minimum width of the image. Verified live.
    pub width_min: Option<u64>,

    /// Maximum width of the image.
    pub width_max: Option<u64>,

    /// Minimum height of the image.
    pub height_min: Option<u64>,

    /// Maximum height of the image.
    pub height_max: Option<u64>,

    /// The aspect ratio of the image. Verified live.
    pub ratio_pattern: Option<SearchImageRatio>,

    /// The tool used to create the work (e.g. "CLIP STUDIO PAINT"). Verified live.
    pub tool: Option<String>,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SearchSort {
    DateDesc,
    DateAsc,
    PopularDesc,
    PopularMaleDesc,
    PopularFemaleDesc,
}

impl SearchSort {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::DateDesc => "date_desc",
            Self::DateAsc => "date_asc",
            Self::PopularDesc => "popular_desc",
            Self::PopularMaleDesc => "popular_male_desc",
            Self::PopularFemaleDesc => "popular_female_desc",
        }
    }
}

impl FromStr for SearchSort {
    type Err = String;

    fn from_str(s: &str) -> Result<Self, Self::Err> {
        match s {
            "date_desc" => Ok(Self::DateDesc),
            "date_asc" => Ok(Self::DateAsc),
            "popular_desc" => Ok(Self::PopularDesc),
            "popular_male_desc" => Ok(Self::PopularMaleDesc),
            "popular_female_desc" => Ok(Self::PopularFemaleDesc),
            _ => Err(format!("unknown SearchSort variant: {s}")),
        }
    }
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SearchTarget {
    PartialMatchForTags,
    ExactMatchForTags,
    TitleAndCaption,
    #[serde(rename = "keyword")]
    Keyword,
}

impl SearchTarget {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::PartialMatchForTags => "partial_match_for_tags",
            Self::ExactMatchForTags => "exact_match_for_tags",
            Self::TitleAndCaption => "title_and_caption",
            Self::Keyword => "keyword",
        }
    }
}

impl FromStr for SearchTarget {
    type Err = String;

    fn from_str(s: &str) -> Result<Self, Self::Err> {
        match s {
            "partial_match_for_tags" => Ok(Self::PartialMatchForTags),
            "exact_match_for_tags" => Ok(Self::ExactMatchForTags),
            "title_and_caption" => Ok(Self::TitleAndCaption),
            "keyword" => Ok(Self::Keyword),
            _ => Err(format!("unknown SearchTarget variant: {s}")),
        }
    }
}

/// The content type of works to include in the search results.
///
/// Accepted values mirror the app's search type filter. Verified live:
/// `illust_and_manga` and `manga_and_ugoira` are NOT accepted by
/// `/v1/search/illust` (HTTP 400), so they are intentionally absent.
#[derive(Debug, Clone, Copy, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum SearchContentType {
    Ugoira,
    Manga,
    Illust,

    IllustAndUgoira,

    #[default]
    IllustAndMangaAndUgoira,
}

impl SearchContentType {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Illust => "illust",
            Self::IllustAndMangaAndUgoira => "illust_and_manga_and_ugoira",
            Self::IllustAndUgoira => "illust_and_ugoira",
            Self::Manga => "manga",
            Self::Ugoira => "ugoira",
        }
    }
}

/// The aspect ratio of the image to filter by.
#[derive(Debug, Clone, Copy, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SearchImageRatio {
    Landscape,
    Portrait,
    Square,
}

impl SearchImageRatio {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Landscape => "landscape",
            Self::Portrait => "portrait",
            Self::Square => "square",
        }
    }
}

/// Response from search_illust endpoint.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchIllustResult {
    #[serde(default)]
    pub illusts: Vec<super::illust::Illust>,
    #[serde(default)]
    pub next_url: Option<String>,
    #[serde(default)]
    pub search_span_limit: Option<i32>,
    #[serde(default)]
    pub show_ai: Option<bool>,
}

/// Response from search_novel endpoint.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchNovelResult {
    #[serde(default)]
    pub novels: Vec<super::novel::Novel>,
    #[serde(default)]
    pub next_url: Option<String>,
    #[serde(default)]
    pub search_span_limit: Option<i32>,
    #[serde(default)]
    pub show_ai: Option<bool>,
}

/// Response from search_user endpoint.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchUserResult {
    #[serde(default)]
    pub user_previews: Vec<super::user::UserPreview>,
    #[serde(default)]
    pub next_url: Option<String>,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_search_sort_as_str() {
        assert_eq!(SearchSort::DateDesc.as_str(), "date_desc");
        assert_eq!(SearchSort::PopularDesc.as_str(), "popular_desc");
    }

    #[test]
    fn test_search_target_deserialize() {
        let json = r#""partial_match_for_tags""#;
        let target: SearchTarget = serde_json::from_str(json).unwrap();
        assert!(matches!(target, SearchTarget::PartialMatchForTags));
    }

    #[test]
    fn test_search_sort_from_str() {
        assert!(matches!(
            SearchSort::from_str("date_desc"),
            Ok(SearchSort::DateDesc)
        ));
        assert!(matches!(
            SearchSort::from_str("popular_female_desc"),
            Ok(SearchSort::PopularFemaleDesc)
        ));
        assert!(SearchSort::from_str("invalid").is_err());
    }

    #[test]
    fn test_search_target_from_str() {
        assert!(matches!(
            SearchTarget::from_str("partial_match_for_tags"),
            Ok(SearchTarget::PartialMatchForTags)
        ));
        assert!(matches!(
            SearchTarget::from_str("exact_match_for_tags"),
            Ok(SearchTarget::ExactMatchForTags)
        ));
        assert!(matches!(
            SearchTarget::from_str("title_and_caption"),
            Ok(SearchTarget::TitleAndCaption)
        ));
        assert!(matches!(
            SearchTarget::from_str("keyword"),
            Ok(SearchTarget::Keyword)
        ));
        assert!(SearchTarget::from_str("invalid").is_err());
    }
}
