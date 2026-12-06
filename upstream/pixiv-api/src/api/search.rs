use crate::PixivApi;
use crate::models::ApiResponse;
use crate::models::illust::TrendingTagsResult;
use crate::models::search::SearchOptions;
use crate::models::search::{
    SearchIllustResult, SearchNovelResult, SearchSort, SearchTarget, SearchUserResult,
};

use reqwest::Method;
use urlencoding::encode;

impl PixivApi {
    /// Search illustrations.
    ///
    /// Pass [`SearchOptions::default()`] (or the struct-update syntax
    /// `SearchOptions { sort: Some(..), ..Default::default() }`) for defaults.
    pub async fn search_illust(
        &self,
        word: &str,
        options: SearchOptions,
    ) -> crate::Result<ApiResponse<SearchIllustResult>> {
        let encoded_word = encode(word);
        let mut path = format!("/v1/search/illust?word={encoded_word}");

        if let Some(s) = options.sort {
            path.push_str(&format!("&sort={}", s.as_str()));
        }

        if let Some(t) = options.target {
            path.push_str(&format!("&search_target={}", t.as_str()));
        }

        if let Some(o) = options.offset {
            path.push_str(&format!("&offset={o}"));
        }

        match options.include_potential_violation_works {
            Some(true) => path.push_str("&include_potential_violation_works=true"),
            Some(false) => path.push_str("&include_potential_violation_works=false"),
            None => {}
        }

        match options.hide_ai_works {
            Some(true) => path.push_str("&search_ai_type=1"),
            Some(false) => path.push_str("&search_ai_type=0"),
            None => {}
        }

        if let Some(o) = options.start_date {
            path.push_str(&format!("&start_date={}", o.format("%Y-%m-%d")));
        }

        if let Some(o) = options.end_date {
            path.push_str(&format!("&end_date={}", o.format("%Y-%m-%d")));
        }

        if let Some(o) = options.content_type {
            path.push_str(&format!("&content_type={}", o.as_str()));
        }

        if let Some(o) = options.width_min {
            path.push_str(&format!("&width_min={o}"));
        }

        if let Some(o) = options.width_max {
            path.push_str(&format!("&width_max={o}"));
        }

        if let Some(o) = options.height_min {
            path.push_str(&format!("&height_min={o}"));
        }

        if let Some(o) = options.height_max {
            path.push_str(&format!("&height_max={o}"));
        }

        if let Some(o) = options.ratio_pattern {
            path.push_str(&format!("&ratio_pattern={}", o.as_str()));
        }

        if let Some(o) = options.tool {
            path.push_str(&format!("&tool={}", urlencoding::encode(&o)));
        }

        self.request(Method::GET, &path).await
    }

    /// Search novels.
    pub async fn search_novel(
        &self,
        word: &str,
        sort: Option<SearchSort>,
        search_target: Option<SearchTarget>,
        offset: Option<u32>,
    ) -> crate::Result<ApiResponse<SearchNovelResult>> {
        let encoded_word = encode(word);
        let mut path = format!("/v1/search/novel?word={encoded_word}");
        if let Some(s) = sort {
            path.push_str(&format!("&sort={}", s.as_str()));
        }
        if let Some(t) = search_target {
            path.push_str(&format!("&search_target={}", t.as_str()));
        }
        if let Some(o) = offset {
            path.push_str(&format!("&offset={o}"));
        }
        self.request(Method::GET, &path).await
    }

    /// Search users.
    pub async fn search_user(
        &self,
        word: &str,
        offset: Option<u32>,
    ) -> crate::Result<ApiResponse<SearchUserResult>> {
        let encoded_word = encode(word);
        let mut path = format!("/v1/search/user?word={encoded_word}");
        if let Some(o) = offset {
            path.push_str(&format!("&offset={o}"));
        }
        self.request(Method::GET, &path).await
    }

    /// Get trending illustration tags.
    pub async fn trending_tags_illust(&self) -> crate::Result<ApiResponse<TrendingTagsResult>> {
        self.request(Method::GET, "/v1/trending-tags/illust").await
    }
}
