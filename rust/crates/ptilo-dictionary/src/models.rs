use serde::{Deserialize, Serialize};

/// Translation provenance & priority rank (higher number wins on ties within same lock status).
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum TranslationSource {
    LlmFallback,
    CrossSiteInherited,
    OnlineCache,
    CuratedCommunity,
    SiteNative,
    UserManual,
    UserManualLocked,
}

impl TranslationSource {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::UserManualLocked => "user_manual_locked",
            Self::UserManual => "user_manual",
            Self::SiteNative => "site_native",
            Self::CuratedCommunity => "curated_community",
            Self::OnlineCache => "online_cache",
            Self::CrossSiteInherited => "cross_site_inherited",
            Self::LlmFallback => "llm_fallback",
        }
    }

    pub fn priority_rank(self) -> i32 {
        match self {
            Self::UserManualLocked => 100,
            Self::UserManual => 90,
            Self::SiteNative => 80,
            Self::CuratedCommunity => 70,
            Self::OnlineCache => 50,
            Self::CrossSiteInherited => 30,
            Self::LlmFallback => 20,
        }
    }

    pub fn from_str_lossy(raw: &str) -> Self {
        match raw.trim().to_ascii_lowercase().as_str() {
            "user_manual_locked" => Self::UserManualLocked,
            "user_manual" => Self::UserManual,
            "site_native" | "pixiv_native" | "pixiv_app_api" | "pixiv_web_ajax" => Self::SiteNative,
            "curated_community" | "ffdkj" | "deepghs" | "community" | "galiais" => {
                Self::CuratedCommunity
            }
            "online_cache" => Self::OnlineCache,
            "cross_site_inherited" | "cross_link" => Self::CrossSiteInherited,
            "llm_fallback" | "llm" => Self::LlmFallback,
            _ => Self::CuratedCommunity,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ImportFormat {
    FfdkjPixivSqlite,
    FfdkjDanbooruSqlite,
    DeepghsSiteTagsSqlite,
    JsonlPatch,
    PoPatch,
    CrossLinksJsonl,
}

impl ImportFormat {
    pub fn parse(raw: &str) -> Option<Self> {
        match raw.trim().to_ascii_lowercase().as_str() {
            "ffdkj_pixiv_sqlite" | "ffdkj_pixiv" => Some(Self::FfdkjPixivSqlite),
            "ffdkj_danbooru_sqlite" | "ffdkj_danbooru" => Some(Self::FfdkjDanbooruSqlite),
            "deepghs_site_tags_sqlite" | "deepghs_site_tags" | "deepghs" => {
                Some(Self::DeepghsSiteTagsSqlite)
            }
            "jsonl_patch" | "jsonl" => Some(Self::JsonlPatch),
            "po_patch" | "po" => Some(Self::PoPatch),
            "cross_links_jsonl" | "cross_links" => Some(Self::CrossLinksJsonl),
            _ => None,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::FfdkjPixivSqlite => "ffdkj_pixiv_sqlite",
            Self::FfdkjDanbooruSqlite => "ffdkj_danbooru_sqlite",
            Self::DeepghsSiteTagsSqlite => "deepghs_site_tags_sqlite",
            Self::JsonlPatch => "jsonl_patch",
            Self::PoPatch => "po_patch",
            Self::CrossLinksJsonl => "cross_links_jsonl",
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TagTranslationEntry {
    pub display_name: String,
    pub locale: String,
    pub source: String,
    pub revision: String,
    pub confidence: f64,
    pub priority_rank: i32,
    pub is_locked: bool,
}

/// Five-concept resolved tag card: strictly distinguishes raw_tag, canonical_tag,
/// aliases (recall only), formal translations (display), and description/wiki.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ResolvedTagCard {
    pub site_namespace: String,
    pub sub_scope: String,
    pub raw_tag: String,
    pub canonical_tag: String,
    pub category: String,
    pub post_count: i64,
    pub description: String,
    pub en_name: String,
    pub aliases: Vec<String>,
    pub translations: Vec<TagTranslationEntry>,
    pub preferred_display: Option<TagTranslationEntry>,
    pub matched_via: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UserOverrideRecord {
    pub site_namespace: String,
    pub sub_scope: String,
    pub raw_tag: String,
    pub locale: String,
    pub display_name: String,
    pub is_locked: bool,
    pub note: String,
    pub updated_at: i64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UserAliasRecord {
    pub site_namespace: String,
    pub sub_scope: String,
    pub alias: String,
    pub target_canonical: String,
    pub locale: String,
    pub updated_at: i64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ObservedArchiveTagRecord {
    pub site_namespace: String,
    pub service: String,
    pub creator_id: String,
    pub raw_tag: String,
    pub post_count: i64,
    pub first_seen_at: i64,
    pub last_seen_at: i64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CrossLinkRecord {
    pub source_site: String,
    pub source_canonical: String,
    pub target_site: String,
    pub target_canonical: String,
    pub confidence: f64,
    pub source: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RemoteTagResolutionMode {
    StrictRaw,
    ResolveToCanonical,
    AllowDisplayForPixivBookmarks,
}

impl RemoteTagResolutionMode {
    pub fn parse(raw: Option<&str>) -> Option<Self> {
        match raw.map(str::trim).filter(|s| !s.is_empty()) {
            None => Some(Self::StrictRaw),
            Some(s) => match s.to_ascii_lowercase().as_str() {
                "strict_raw" | "strict" => Some(Self::StrictRaw),
                "resolve_to_canonical" | "canonical" => Some(Self::ResolveToCanonical),
                "allow_display_for_pixiv_bookmarks" => Some(Self::AllowDisplayForPixivBookmarks),
                _ => None,
            },
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::StrictRaw => "strict_raw",
            Self::ResolveToCanonical => "resolve_to_canonical",
            Self::AllowDisplayForPixivBookmarks => "allow_display_for_pixiv_bookmarks",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum RemoteTagItemStatus {
    ResolvedRaw,
    ResolvedCanonical,
    ResolvedDisplayExplicit,
    Unresolved,
    Ambiguous,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RemoteTagItemResult {
    pub input: String,
    pub normalized_input: String,
    pub status: RemoteTagItemStatus,
    pub resolved_tag: Option<String>,
    pub canonical_tag: Option<String>,
    pub display_name: Option<String>,
    pub warning: Option<String>,
    pub candidates: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RemoteTagResolutionReport {
    pub site_namespace: String,
    pub sub_scope: String,
    pub mode: RemoteTagResolutionMode,
    pub unresolved_count: usize,
    pub ambiguous_count: usize,
    pub resolved_tags: Vec<String>,
    pub items: Vec<RemoteTagItemResult>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ImportReport {
    pub site_namespace: String,
    pub format: String,
    pub revision: String,
    pub row_count: usize,
    pub alias_count: usize,
    pub translation_count: usize,
    pub sha256: String,
    pub release_path: String,
    pub rollback_available: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DictionaryStatusReport {
    pub dictionaries_dir: String,
    pub tag_user_db_in_memory: bool,
    pub schema_version: u32,
    pub site_count: usize,
    pub sites: Vec<crate::manifest::SiteManifestEntry>,
    pub user_override_count: usize,
    pub user_alias_count: usize,
    pub online_cache_count: usize,
    pub observed_archive_tag_count: usize,
    pub bookmark_local_tag_count: usize,
}
