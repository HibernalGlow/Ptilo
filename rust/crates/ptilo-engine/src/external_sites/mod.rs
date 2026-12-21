pub mod arena_adapter;
pub mod blacklist_and_dtext;
pub mod booruflow_adapters;
pub mod boorusama_adapters;
pub mod bulk_and_challenge;
pub mod capabilities_and_discovery;
mod classic_booru;
pub mod commentary_and_wiki;
pub mod download_headers;
pub mod fanout;
pub mod fapello_adapter;
mod gelbooru_public;
pub mod html_scrape_adapters;
pub mod hybooru_adapter;
pub mod longtail_adapters;
pub mod pawchive;
pub mod remote_actions;
mod site_network;
pub mod source_capabilities;
pub mod web_links;

use std::collections::BTreeMap;

use ptilo_contracts::PtiloError;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use crate::booru_client::BooruPostItem;

pub(crate) fn https_host(parts: &[&str]) -> String {
    format!("https://{}", parts.join("."))
}

/// Unified external site engine covering `vendor/BooruFlow`, `vendor/Prisma`,
/// and `vendor/Boorusama` adapters inside Ptilo's single-Rust engine.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ExternalSiteEngine {
    Danbooru,
    Moebooru,
    Gelbooru,
    E621,
    Wallhaven,
    AnimePictures,
    Pawchive,
    CreatorArchive,
    Zerochan,
    Sankaku,
    Philomena,
    Szurubooru,
    Hydrus,
    Shimmie2,
    Eshuushuu,
    Nozomi,
    Hybooru,
    Rule34Us,
    Paheal,
    Arena,
    Fapello,
}

impl ExternalSiteEngine {
    pub fn parse(raw: &str) -> Result<Self, PtiloError> {
        match raw.trim().to_ascii_lowercase().as_str() {
            "danbooru" | "danbooru_v2" | "aibooru" | "booru.danbooru" | "booru.aibooru" => {
                Ok(Self::Danbooru)
            }
            "moebooru" | "yandere" | "konachan" | "konachan_com" | "booru.yandere"
            | "booru.konachan" | "booru.konachan_com" => Ok(Self::Moebooru),
            "gelbooru" | "gelbooru_dapi" | "gelbooru_v02" | "safebooru" | "rule34"
            | "realbooru" | "tbib" | "booru.gelbooru" | "booru.safebooru" | "booru.rule34"
            | "booru.realbooru" | "booru.tbib" => Ok(Self::Gelbooru),
            "e621" | "e926" | "e621_json" | "booru.e621" => Ok(Self::E621),
            "wallhaven" | "booru.wallhaven" => Ok(Self::Wallhaven),
            "anime_pictures" | "anime-pictures" | "booru.anime_pictures" => Ok(Self::AnimePictures),
            "pawchive" | "pawarchive" | "prisma.pawchive" => Ok(Self::Pawchive),
            "kemono"
            | "coomer"
            | "creator_archive"
            | "creator_archive_rest"
            | "prisma.kemono"
            | "prisma.coomer" => Ok(Self::CreatorArchive),
            "zerochan" | "booru.zerochan" => Ok(Self::Zerochan),
            "sankaku" | "booru.sankaku" => Ok(Self::Sankaku),
            "philomena" | "derpibooru" | "furbooru" | "booru.philomena" | "booru.derpibooru" => {
                Ok(Self::Philomena)
            }
            "szurubooru" | "booru.szurubooru" => Ok(Self::Szurubooru),
            "hydrus" | "booru.hydrus" => Ok(Self::Hydrus),
            "shimmie2" | "shimmie" | "booru.shimmie2" => Ok(Self::Shimmie2),
            "eshuushuu" | "e-shuushuu" | "e_shuushuu" | "booru.eshuushuu" => Ok(Self::Eshuushuu),
            "nozomi" | "booru.nozomi" => Ok(Self::Nozomi),
            "hybooru" | "booru.hybooru" => Ok(Self::Hybooru),
            "rule34us" | "rule34_us" | "booru.rule34us" | "booru.rule34_us" => Ok(Self::Rule34Us),
            "paheal" | "rule34_paheal" | "booru.paheal" | "booru.rule34_paheal" => Ok(Self::Paheal),
            "arena" | "are.na" | "are_na" | "booru.arena" | "prisma.arena" => Ok(Self::Arena),
            "fapello" | "booru.fapello" | "prisma.fapello" => Ok(Self::Fapello),
            other => Err(PtiloError::InvalidArgument {
                message: format!("unsupported external site engine: {other}"),
            }),
        }
    }

    pub fn default_base_url(&self, source_id: &str) -> String {
        let sid = source_id.trim().to_ascii_lowercase();
        match sid.as_str() {
            "pawchive" | "pawarchive" | "prisma.pawchive" => https_host(&["pawchive", "pw"]),
            "kemono" | "prisma.kemono" => https_host(&["kemono", "cr"]),
            "coomer" | "prisma.coomer" => https_host(&["coomer", "st"]),
            "safebooru" | "booru.safebooru" => https_host(&["safebooru", "org"]),
            "tbib" | "booru.tbib" => https_host(&["tbib", "org"]),
            "rule34" | "booru.rule34" => https_host(&["api", "rule34", "xxx"]),
            "realbooru" | "booru.realbooru" => https_host(&["realbooru", "com"]),
            "e621" | "booru.e621" => https_host(&["e926", "net"]),
            "yandere" | "booru.yandere" => https_host(&["yande", "re"]),
            "konachan" | "booru.konachan" => https_host(&["konachan", "net"]),
            "konachan_com" | "booru.konachan_com" => https_host(&["konachan", "com"]),
            "aibooru" | "booru.aibooru" => https_host(&["aibooru", "online"]),
            "wallhaven" | "booru.wallhaven" => https_host(&["wallhaven", "cc"]),
            "anime_pictures" | "booru.anime_pictures" => {
                https_host(&["api", "anime-pictures", "net"])
            }
            "zerochan" | "booru.zerochan" => https_host(&["www", "zerochan", "net"]),
            "sankaku" | "booru.sankaku" => https_host(&["capi-v2", "sankakucomplex", "com"]),
            "philomena" | "derpibooru" | "booru.philomena" | "booru.derpibooru" => {
                https_host(&["derpibooru", "org"])
            }
            "furbooru" => https_host(&["furbooru", "org"]),
            "hydrus" | "booru.hydrus" => "http://localhost:45869".to_string(),
            "eshuushuu" | "e-shuushuu" | "booru.eshuushuu" => https_host(&["e-shuushuu", "net"]),
            "nozomi" | "booru.nozomi" => https_host(&["nozomi", "la"]),
            "shimmie2" | "booru.shimmie2" | "hybooru" | "booru.hybooru" => {
                "http://localhost:8080".to_string()
            }
            _ => match self {
                Self::Danbooru => https_host(&["danbooru", "donmai", "us"]),
                Self::Moebooru => https_host(&["yande", "re"]),
                Self::Gelbooru => https_host(&["gelbooru", "com"]),
                Self::E621 => https_host(&["e926", "net"]),
                Self::Wallhaven => https_host(&["wallhaven", "cc"]),
                Self::AnimePictures => https_host(&["api", "anime-pictures", "net"]),
                Self::Pawchive => https_host(&["pawchive", "pw"]),
                Self::CreatorArchive => https_host(&["kemono", "cr"]),
                Self::Zerochan => https_host(&["www", "zerochan", "net"]),
                Self::Sankaku => https_host(&["capi-v2", "sankakucomplex", "com"]),
                Self::Philomena => https_host(&["derpibooru", "org"]),
                Self::Szurubooru => "http://localhost:8080".to_string(),
                Self::Hydrus => "http://localhost:45869".to_string(),
                Self::Shimmie2 => "http://localhost:8080".to_string(),
                Self::Eshuushuu => https_host(&["e-shuushuu", "net"]),
                Self::Nozomi => https_host(&["nozomi", "la"]),
                Self::Hybooru => "http://localhost:8080".to_string(),
                Self::Rule34Us => https_host(&["rule34", "us"]),
                Self::Paheal => https_host(&["rule34", "paheal", "net"]),
                Self::Arena => https_host(&["api", "are", "na"]) + "/v2",
                Self::Fapello => https_host(&["fapello", "com"]),
            },
        }
    }
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExternalSiteCredentials {
    #[serde(default)]
    pub username: String,
    #[serde(default)]
    pub api_key: String,
    #[serde(default)]
    pub user_id: String,
    #[serde(default)]
    pub cookie: String,
    #[serde(default)]
    pub user_agent: String,
    #[serde(default)]
    pub custom_base_url: String,
    #[serde(default)]
    pub proxy_url: String,
    #[serde(skip)]
    pub network_policy: Option<ptilo_network::SourceNetworkPolicy>,
    #[serde(default)]
    pub allow_nsfw: bool,
}

impl ExternalSiteCredentials {
    pub fn from_params(params: &Value) -> Self {
        let cred = params.get("credentials").unwrap_or(params);
        Self {
            username: str_field(cred, &["username", "login"]),
            api_key: str_field(cred, &["apiKey", "api_key"]),
            user_id: str_field(cred, &["userId", "user_id"]),
            cookie: str_field(cred, &["cookie", "cookieHeader"]),
            user_agent: str_field(cred, &["userAgent", "user_agent"]),
            custom_base_url: str_field(cred, &["customBaseUrl", "baseUrl"]),
            proxy_url: str_field(cred, &["proxyUrl", "proxy_url"]),
            network_policy: None,
            allow_nsfw: cred
                .get("allowNsfw")
                .or_else(|| cred.get("includeR18"))
                .and_then(Value::as_bool)
                .unwrap_or(false),
        }
    }

    pub fn effective_base(
        &self,
        engine: ExternalSiteEngine,
        source_id: &str,
        base_url: &str,
    ) -> String {
        let candidate = if !self.custom_base_url.trim().is_empty() {
            self.custom_base_url.trim()
        } else if !base_url.trim().is_empty() {
            base_url.trim()
        } else {
            ""
        };
        if !candidate.is_empty() {
            return candidate.trim_end_matches('/').to_string();
        }
        engine.default_base_url(source_id)
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExternalAttachment {
    pub name: String,
    pub url: String,
    pub kind: String,
    pub size_bytes: u64,
    pub preview_url: String,
    pub preview_only: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExternalPostItem {
    pub source_id: String,
    pub native_id: String,
    pub title: String,
    pub author_id: String,
    pub author_name: String,
    pub author_avatar_url: String,
    pub rating: String,
    pub width: i32,
    pub height: i32,
    pub score: i32,
    pub favorite_count: i32,
    pub md5: String,
    pub preview_url: String,
    #[serde(default)]
    pub sample_url: String,
    pub file_url: String,
    pub page_urls: Vec<String>,
    pub tags: Vec<String>,
    pub media_headers: BTreeMap<String, String>,
    pub description: String,
    pub source_url: String,
    pub primary_file_type: String,
    pub creator_service: Option<String>,
    pub attachments: Vec<ExternalAttachment>,
    pub published_at: Option<String>,
}

impl ExternalPostItem {
    pub fn to_summary_json(&self) -> Value {
        let is_r18 = matches!(
            self.rating.to_ascii_lowercase().as_str(),
            "e" | "explicit" | "nsfw" | "r18"
        );
        let page_urls = if !self.page_urls.is_empty() {
            self.page_urls.clone()
        } else if !self.file_url.is_empty() {
            vec![self.file_url.clone()]
        } else {
            Vec::new()
        };
        let page_count = page_urls.len().max(self.attachments.len()).max(1);
        let media_type = match self.primary_file_type.as_str() {
            "video" => "video",
            "gif" => "ugoira",
            "audio" => "audio",
            _ => "illust",
        };
        let effective_sample = if self.primary_file_type == "video" || self.primary_file_type == "gif"
        {
            ""
        } else {
            self.sample_url.as_str()
        };
        json!({
            "id": self.native_id.parse::<u64>().unwrap_or(0),
            "nativeId": self.native_id,
            "sourceId": self.source_id,
            "title": self.title,
            "authorId": self.author_id.parse::<u64>().unwrap_or(0),
            "authorNativeId": self.author_id,
            "authorName": self.author_name,
            "authorAvatarUrl": self.author_avatar_url,
            "width": self.width,
            "height": self.height,
            "pageCount": page_count,
            "score": self.score,
            "totalBookmarks": self.favorite_count.max(self.score),
            "isR18": is_r18,
            "rating": self.rating,
            "tags": self.tags,
            "previewUrl": self.preview_url,
            "sampleUrl": effective_sample,
            "originalUrl": self.file_url,
            "pageUrls": page_urls,
            "md5": self.md5,
            "mediaHeaders": self.media_headers,
            "caption": self.description,
            "sourceUrl": self.source_url,
            "primaryFileType": self.primary_file_type,
            "creatorService": self.creator_service,
            "attachments": self.attachments,
            "publishedAt": self.published_at,
            "type": media_type,
        })
    }

    pub fn to_booru_post_item(&self) -> BooruPostItem {
        BooruPostItem {
            source_id: self.source_id.clone(),
            native_id: self.native_id.clone(),
            title: self.title.clone(),
            author_name: self.author_name.clone(),
            rating: self.rating.clone(),
            width: self.width,
            height: self.height,
            score: self.score,
            favorite_count: self.favorite_count,
            md5: self.md5.clone(),
            preview_url: self.preview_url.clone(),
            sample_url: self.sample_url.clone(),
            file_url: self.file_url.clone(),
            tags: self.tags.clone(),
        }
    }
}

#[derive(Debug, Clone)]
pub struct ExternalSearchRequest {
    pub engine: ExternalSiteEngine,
    pub source_id: String,
    pub base_url: String,
    pub tags: Vec<String>,
    pub query: String,
    pub page: u32,
    pub limit: u32,
    pub sort: String,
    pub cursor: Option<String>,
    pub creator_service: Option<String>,
    pub ratings: Vec<String>,
    pub credentials: ExternalSiteCredentials,
}

#[derive(Debug, Clone)]
pub struct ExternalSearchResponse {
    pub items: Vec<ExternalPostItem>,
    pub next_cursor: Option<String>,
    pub has_next_page: bool,
    pub plan: Value,
}

pub(crate) fn build_http_client(
    credentials: &ExternalSiteCredentials,
    timeout_secs: u64,
) -> Result<Client, PtiloError> {
    site_network::build_site_http_client(credentials, timeout_secs)
}

pub(crate) fn build_http_client_without_redirects(
    credentials: &ExternalSiteCredentials,
    timeout_secs: u64,
) -> Result<Client, PtiloError> {
    site_network::build_site_http_client_with_redirects(credentials, timeout_secs, false)
}

pub(crate) fn build_download_http_client(
    credentials: &ExternalSiteCredentials,
    force_http1: bool,
) -> Result<Client, PtiloError> {
    site_network::build_site_download_http_client(credentials, force_http1)
}

pub(crate) fn build_image_http_client(
    credentials: &ExternalSiteCredentials,
    is_thumbnail: bool,
) -> Result<Client, PtiloError> {
    site_network::build_site_image_http_client(credentials, is_thumbnail)
}

pub async fn benchmark_site_network(
    credentials: &ExternalSiteCredentials,
    source_id: &str,
    base_url: &str,
    system_proxy_url: &str,
) -> Vec<ptilo_network::SiteNetworkBenchmarkResult> {
    site_network::benchmark_site_network(credentials, source_id, base_url, system_proxy_url).await
}

/// Unified async search across all 13 Prisma + BooruFlow + Boorusama engines.
pub async fn search_external_site(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    // Keep direct callers on the same route planner as RPC callers. The RPC
    // service supplies the persisted profile, while library callers without a
    // service context still receive the source's compatibility default.
    let mut effective_request;
    let req = if req.credentials.network_policy.is_none() {
        effective_request = req.clone();
        effective_request.credentials.network_policy = Some(
            ptilo_network::SourceNetworkPolicy::default_for_source(&req.source_id),
        );
        &effective_request
    } else {
        req
    };
    match req.engine {
        ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
            pawchive::search_posts(req).await
        }
        ExternalSiteEngine::Wallhaven => booruflow_adapters::search_wallhaven(req).await,
        ExternalSiteEngine::AnimePictures => booruflow_adapters::search_anime_pictures(req).await,
        ExternalSiteEngine::E621 => booruflow_adapters::search_e621(req).await,
        ExternalSiteEngine::Zerochan => boorusama_adapters::search_zerochan(req).await,
        ExternalSiteEngine::Sankaku => boorusama_adapters::search_sankaku(req).await,
        ExternalSiteEngine::Philomena => boorusama_adapters::search_philomena(req).await,
        ExternalSiteEngine::Szurubooru => boorusama_adapters::search_szurubooru(req).await,
        ExternalSiteEngine::Hydrus => boorusama_adapters::search_hydrus(req).await,
        ExternalSiteEngine::Shimmie2 => longtail_adapters::search_shimmie2(req).await,
        ExternalSiteEngine::Eshuushuu => longtail_adapters::search_eshuushuu(req).await,
        ExternalSiteEngine::Nozomi => longtail_adapters::search_nozomi(req).await,
        ExternalSiteEngine::Hybooru => hybooru_adapter::search_hybooru(req).await,
        ExternalSiteEngine::Rule34Us => html_scrape_adapters::search_rule34us(req).await,
        ExternalSiteEngine::Paheal => html_scrape_adapters::search_paheal(req).await,
        ExternalSiteEngine::Arena => arena_adapter::search_arena(req).await,
        ExternalSiteEngine::Fapello => fapello_adapter::search_fapello(req).await,
        ExternalSiteEngine::Danbooru
        | ExternalSiteEngine::Moebooru
        | ExternalSiteEngine::Gelbooru => booruflow_adapters::search_classic_booru(req).await,
    }
}

/// Unified async single-post detail across all 17 Prisma + BooruFlow + Boorusama engines.
pub async fn fetch_external_post_detail(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    post_id: &str,
    credentials: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let base = credentials.effective_base(engine, source_id, base_url);
    match engine {
        ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
            pawchive::fetch_post_detail(engine, source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Wallhaven => {
            booruflow_adapters::fetch_wallhaven_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::AnimePictures => {
            booruflow_adapters::fetch_anime_pictures_post(source_id, &base, post_id, credentials)
                .await
        }
        ExternalSiteEngine::E621 => {
            booruflow_adapters::fetch_e621_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Zerochan => {
            boorusama_adapters::fetch_zerochan_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Sankaku => {
            boorusama_adapters::fetch_sankaku_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Philomena => {
            boorusama_adapters::fetch_philomena_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Szurubooru => {
            boorusama_adapters::fetch_szurubooru_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Hydrus => {
            boorusama_adapters::fetch_hydrus_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Shimmie2 => {
            longtail_adapters::fetch_shimmie2_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Eshuushuu => {
            longtail_adapters::fetch_eshuushuu_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Nozomi => {
            longtail_adapters::fetch_nozomi_post(source_id, post_id, credentials).await
        }
        ExternalSiteEngine::Hybooru => {
            hybooru_adapter::fetch_hybooru_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Rule34Us => {
            html_scrape_adapters::fetch_rule34us_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Paheal => {
            html_scrape_adapters::fetch_paheal_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Arena => {
            arena_adapter::fetch_arena_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Fapello => {
            fapello_adapter::fetch_fapello_post(source_id, &base, post_id, credentials).await
        }
        ExternalSiteEngine::Danbooru
        | ExternalSiteEngine::Moebooru
        | ExternalSiteEngine::Gelbooru => {
            booruflow_adapters::fetch_classic_booru_post(
                engine,
                source_id,
                &base,
                post_id,
                credentials,
            )
            .await
        }
    }
}

fn str_field(v: &Value, keys: &[&str]) -> String {
    for k in keys {
        if let Some(s) = v.get(*k).and_then(Value::as_str) {
            let trimmed = s.trim();
            if !trimmed.is_empty() {
                return trimmed.to_string();
            }
        }
    }
    String::new()
}
