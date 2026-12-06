use serde::{Deserialize, Serialize};

/// Canonical cross-source artwork identity matching Room v14 `(sourceId, nativeId)`.
#[derive(Debug, Clone, PartialEq, Eq, Hash, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MediaKey {
    pub source_id: String,
    pub native_id: String,
}

impl MediaKey {
    pub fn new(source_id: impl Into<String>, native_id: impl Into<String>) -> Self {
        Self {
            source_id: source_id.into(),
            native_id: native_id.into(),
        }
    }

    pub fn pixiv(illust_id: i64) -> Self {
        Self::new("pixiv", illust_id.to_string())
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ProviderSupport {
    Native,
    Emulated,
    Unsupported,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ProviderCapabilities {
    pub source_id: String,
    pub max_tags_per_query: Option<usize>,
    pub supports_popular_sort: ProviderSupport,
    pub supports_ugoira: ProviderSupport,
    pub supports_local_pool_collection: ProviderSupport,
    pub supports_notes_overlay: ProviderSupport,
}

/// 19-dimension ranking catalog aligned with CMP `PtiloDiscoverPage.kt` (14 illust + 5 manga).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RankingDimension {
    Day,
    Week,
    Month,
    DayMale,
    DayFemale,
    WeekOriginal,
    WeekRookie,
    DayAi,
    DayR18,
    DayMaleR18,
    DayFemaleR18,
    WeekR18,
    DayR18Ai,
    WeekR18g,
    DayManga,
    WeekManga,
    MonthManga,
    WeekRookieManga,
    DayR18Manga,
}

impl RankingDimension {
    pub const ALL: [RankingDimension; 19] = [
        Self::Day,
        Self::Week,
        Self::Month,
        Self::DayMale,
        Self::DayFemale,
        Self::WeekOriginal,
        Self::WeekRookie,
        Self::DayAi,
        Self::DayR18,
        Self::DayMaleR18,
        Self::DayFemaleR18,
        Self::WeekR18,
        Self::DayR18Ai,
        Self::WeekR18g,
        Self::DayManga,
        Self::WeekManga,
        Self::MonthManga,
        Self::WeekRookieManga,
        Self::DayR18Manga,
    ];

    pub const fn api_mode(self) -> &'static str {
        match self {
            Self::Day => "day",
            Self::Week => "week",
            Self::Month => "month",
            Self::DayMale => "day_male",
            Self::DayFemale => "day_female",
            Self::WeekOriginal => "week_original",
            Self::WeekRookie => "week_rookie",
            Self::DayAi => "day_ai",
            Self::DayR18 => "day_r18",
            Self::DayMaleR18 => "day_male_r18",
            Self::DayFemaleR18 => "day_female_r18",
            Self::WeekR18 => "week_r18",
            Self::DayR18Ai => "day_r18_ai",
            Self::WeekR18g => "week_r18g",
            Self::DayManga => "day_manga",
            Self::WeekManga => "week_manga",
            Self::MonthManga => "month_manga",
            Self::WeekRookieManga => "week_rookie_manga",
            Self::DayR18Manga => "day_r18_manga",
        }
    }

    pub const fn is_r18(self) -> bool {
        matches!(
            self,
            Self::DayR18
                | Self::DayMaleR18
                | Self::DayFemaleR18
                | Self::WeekR18
                | Self::DayR18Ai
                | Self::WeekR18g
                | Self::DayR18Manga
        )
    }

    pub const fn is_manga(self) -> bool {
        matches!(
            self,
            Self::DayManga
                | Self::WeekManga
                | Self::MonthManga
                | Self::WeekRookieManga
                | Self::DayR18Manga
        )
    }

    pub fn for_category(manga: bool, include_r18: bool) -> Vec<RankingDimension> {
        Self::ALL
            .into_iter()
            .filter(|d| d.is_manga() == manga && (include_r18 || !d.is_r18()))
            .collect()
    }

    pub fn from_api_mode(mode: &str) -> Option<Self> {
        let normalized = mode.trim().to_ascii_lowercase();
        Self::ALL.into_iter().find(|d| d.api_mode() == normalized)
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum IllustContentType {
    #[default]
    IllustAndMangaAndUgoira,
    IllustAndUgoira,
    Illust,
    Ugoira,
    Manga,
}

impl IllustContentType {
    pub fn accepts(self, work_type: &str) -> bool {
        match self {
            Self::IllustAndMangaAndUgoira => true,
            Self::IllustAndUgoira => {
                work_type.eq_ignore_ascii_case("illust") || work_type.eq_ignore_ascii_case("ugoira")
            }
            Self::Illust => work_type.eq_ignore_ascii_case("illust"),
            Self::Ugoira => work_type.eq_ignore_ascii_case("ugoira"),
            Self::Manga => work_type.eq_ignore_ascii_case("manga"),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum ShaftAiMode {
    #[default]
    All,
    ExcludeAi,
    OnlyAi,
}

impl ShaftAiMode {
    pub fn accepts(self, ai_type: i32) -> bool {
        match self {
            Self::All => true,
            Self::ExcludeAi => ai_type != 2,
            Self::OnlyAi => ai_type == 2,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum ShaftR18Mode {
    #[default]
    All,
    SafeOnly,
    R18Only,
}

impl ShaftR18Mode {
    /// Matches Pixiv `x_restrict` semantics: `0` = safe, `1` = R-18, `2` = R-18G.
    pub fn accepts(self, restriction: i32) -> bool {
        match self {
            Self::All => true,
            Self::SafeOnly => restriction == 0,
            Self::R18Only => restriction > 0,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum RatioPattern {
    Landscape,
    Portrait,
    Square,
}

impl RatioPattern {
    pub fn accepts(self, width: i32, height: i32) -> bool {
        if width <= 0 || height <= 0 {
            return true;
        }
        match self {
            Self::Landscape => width > height,
            Self::Portrait => height > width,
            Self::Square => width == height,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ResolutionBucket {
    Below1000,
    Between1000And2999,
    Above3000,
}

impl ResolutionBucket {
    pub fn accepts(self, width: i32, height: i32) -> bool {
        if width <= 0 || height <= 0 {
            return true;
        }
        let long_edge = width.max(height);
        match self {
            Self::Below1000 => long_edge < 1000,
            Self::Between1000And2999 => (1000..=2999).contains(&long_edge),
            Self::Above3000 => long_edge >= 3000,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CollectedWorkSummary {
    pub key: MediaKey,
    pub title: String,
    pub author: String,
    pub work_type: String,
    pub width: i32,
    pub height: i32,
    pub restriction: i32,
    pub ai_type: i32,
    pub bookmarks: Option<i32>,
    pub is_bookmarked: bool,
    pub tags: Vec<String>,
    pub create_date_iso: String,
}
