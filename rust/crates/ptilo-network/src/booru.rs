use ptilo_contracts::PtiloError;
use ptilo_domain::{MediaKey, ProviderCapabilities, ProviderSupport};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BooruEngineKind {
    Danbooru,
    Moebooru,
    Gelbooru,
}

impl BooruEngineKind {
    pub const fn max_query_tags(self) -> Option<usize> {
        match self {
            Self::Danbooru => Some(2),
            Self::Moebooru => Some(6),
            Self::Gelbooru => None,
        }
    }

    pub fn capabilities(self, source_id: impl Into<String>) -> ProviderCapabilities {
        ProviderCapabilities {
            source_id: source_id.into(),
            max_tags_per_query: self.max_query_tags(),
            supports_popular_sort: match self {
                Self::Danbooru | Self::Moebooru => ProviderSupport::Native,
                Self::Gelbooru => ProviderSupport::Emulated,
            },
            supports_ugoira: match self {
                Self::Danbooru => ProviderSupport::Native,
                Self::Moebooru | Self::Gelbooru => ProviderSupport::Unsupported,
            },
            supports_local_pool_collection: ProviderSupport::Native,
            supports_notes_overlay: match self {
                Self::Danbooru | Self::Moebooru => ProviderSupport::Native,
                Self::Gelbooru => ProviderSupport::Unsupported,
            },
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BooruQueryPlan {
    pub remote_tags: Vec<String>,
    pub local_post_filter_tags: Vec<String>,
    pub requires_local_pool_emulation: bool,
}

/// Splits a multi-tag query respecting upstream Booru tag limits (Danbooru <=2, Moebooru <=6).
/// Overflow tags are moved to `local_post_filter_tags` for local pool / client-side filtering.
pub fn plan_booru_query(engine: BooruEngineKind, raw_tags: &[String]) -> Result<BooruQueryPlan, PtiloError> {
    let cleaned: Vec<String> = raw_tags
        .iter()
        .map(|t| t.trim().to_string())
        .filter(|t| !t.is_empty())
        .collect();
    if cleaned.is_empty() {
        return Err(PtiloError::InvalidArgument {
            message: "booru query requires at least one non-empty tag".into(),
        });
    }

    match engine.max_query_tags() {
        Some(limit) if cleaned.len() > limit => Ok(BooruQueryPlan {
            remote_tags: cleaned[..limit].to_vec(),
            local_post_filter_tags: cleaned[limit..].to_vec(),
            requires_local_pool_emulation: true,
        }),
        _ => Ok(BooruQueryPlan {
            remote_tags: cleaned,
            local_post_filter_tags: Vec::new(),
            requires_local_pool_emulation: false,
        }),
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct NormalizedBooruPost {
    pub key: MediaKey,
    pub rating: String,
    pub score: i32,
    pub width: i32,
    pub height: i32,
    pub md5: String,
    pub tags: Vec<String>,
    pub file_url: String,
}

/// Normalizes a Danbooru JSON post object into Ptilo's canonical `NormalizedBooruPost`.
pub fn normalize_danbooru_post(
    source_id: &str,
    raw: &serde_json::Value,
) -> Result<NormalizedBooruPost, PtiloError> {
    let id = raw
        .get("id")
        .and_then(serde_json::Value::as_i64)
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing integer `id` in Danbooru post".into(),
        })?;
    let tag_string = raw
        .get("tag_string")
        .and_then(serde_json::Value::as_str)
        .unwrap_or_default();
    let tags = tag_string
        .split_whitespace()
        .map(str::to_string)
        .collect();

    Ok(NormalizedBooruPost {
        key: MediaKey::new(source_id, id.to_string()),
        rating: raw
            .get("rating")
            .and_then(serde_json::Value::as_str)
            .unwrap_or("g")
            .to_string(),
        score: raw
            .get("score")
            .and_then(serde_json::Value::as_i64)
            .unwrap_or(0) as i32,
        width: raw
            .get("image_width")
            .and_then(serde_json::Value::as_i64)
            .unwrap_or(0) as i32,
        height: raw
            .get("image_height")
            .and_then(serde_json::Value::as_i64)
            .unwrap_or(0) as i32,
        md5: raw
            .get("md5")
            .and_then(serde_json::Value::as_str)
            .unwrap_or_default()
            .to_string(),
        tags,
        file_url: raw
            .get("file_url")
            .and_then(serde_json::Value::as_str)
            .unwrap_or_default()
            .to_string(),
    })
}
