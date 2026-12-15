use crate::PixivApi;
use crate::models::ApiResponse;
use crate::models::illust::{
    IllustBookmarkDetailResult, IllustCommentsResult, IllustDetail, IllustFollowResult,
    IllustNewResult, IllustRankingResult, IllustRecommendedResult, IllustRelatedResult,
};
use reqwest::Method;

impl PixivApi {
    /// Get illustration details.
    pub async fn illust_detail(&self, illust_id: u64) -> crate::Result<ApiResponse<IllustDetail>> {
        self.request(
            Method::GET,
            &format!("/v1/illust/detail?illust_id={illust_id}"),
        )
        .await
    }

    /// Get illustration comments.
    pub async fn illust_comments(
        &self,
        illust_id: u64,
        offset: Option<u32>,
    ) -> crate::Result<ApiResponse<IllustCommentsResult>> {
        let mut path = format!("/v1/illust/comments?illust_id={illust_id}");
        if let Some(o) = offset {
            path.push_str(&format!("&offset={o}"));
        }
        self.request(Method::GET, &path).await
    }

    /// Get related illustrations.
    pub async fn illust_related(
        &self,
        illust_id: u64,
    ) -> crate::Result<ApiResponse<IllustRelatedResult>> {
        self.request(
            Method::GET,
            &format!("/v2/illust/related?illust_id={illust_id}"),
        )
        .await
    }

    /// Get recommended illustrations.
    pub async fn illust_recommended(&self) -> crate::Result<ApiResponse<IllustRecommendedResult>> {
        self.request(Method::GET, "/v1/illust/recommended").await
    }

    /// Get illustration ranking.
    pub async fn illust_ranking(
        &self,
        mode: Option<&str>,
        date: Option<&str>,
        offset: Option<u32>,
    ) -> crate::Result<ApiResponse<IllustRankingResult>> {
        let mut path = "/v1/illust/ranking?".to_string();
        if let Some(m) = mode {
            path.push_str(&format!("mode={m}&"));
        }
        if let Some(d) = date {
            path.push_str(&format!("date={d}&"));
        }
        if let Some(o) = offset {
            path.push_str(&format!("offset={o}"));
        }
        self.request(Method::GET, &path).await
    }

    /// Get illustrations from followed artists.
    pub async fn illust_follow(
        &self,
        restrict: Option<&str>,
    ) -> crate::Result<ApiResponse<IllustFollowResult>> {
        let r = restrict
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or("all");
        self.request(Method::GET, &format!("/v2/illust/follow?restrict={r}"))
            .await
    }

    /// Get newest illustrations.
    pub async fn illust_new(&self) -> crate::Result<ApiResponse<IllustNewResult>> {
        self.request(Method::GET, "/v1/illust/new").await
    }

    /// Get bookmark detail for an illustration.
    pub async fn illust_bookmark_detail(
        &self,
        illust_id: u64,
    ) -> crate::Result<ApiResponse<IllustBookmarkDetailResult>> {
        self.request(
            Method::GET,
            &format!("/v2/illust/bookmark/detail?illust_id={illust_id}"),
        )
        .await
    }

    /// Build form parameters for `/v2/illust/bookmark/add`.
    pub fn build_bookmark_add_form_params(
        illust_id: u64,
        restrict: Option<&str>,
        tags: Option<&[&str]>,
    ) -> Vec<(String, String)> {
        let effective_restrict = restrict
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .unwrap_or("public");
        let mut params = vec![
            ("illust_id".to_string(), illust_id.to_string()),
            ("restrict".to_string(), effective_restrict.to_string()),
        ];
        if let Some(t) = tags {
            for tag in t {
                let trimmed = tag.trim();
                if !trimmed.is_empty() {
                    params.push(("tags[]".to_string(), trimmed.to_string()));
                }
            }
        }
        params
    }

    /// Add an illustration bookmark.
    pub async fn illust_bookmark_add(
        &self,
        illust_id: u64,
        restrict: Option<&str>,
        tags: Option<&[&str]>,
    ) -> crate::Result<ApiResponse<serde_json::Value>> {
        let params = Self::build_bookmark_add_form_params(illust_id, restrict, tags);
        self.post_form("/v2/illust/bookmark/add", params).await
    }

    /// Remove an illustration bookmark.
    pub async fn illust_bookmark_delete(
        &self,
        illust_id: u64,
    ) -> crate::Result<ApiResponse<serde_json::Value>> {
        self.post_form(
            "/v1/illust/bookmark/delete",
            vec![("illust_id".to_string(), illust_id.to_string())],
        )
        .await
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use tokio::io::{AsyncReadExt, AsyncWriteExt};
    use tokio::net::TcpListener;

    #[test]
    fn bookmark_add_form_params_use_repeated_tags_brackets_and_trim_blanks() {
        let params = PixivApi::build_bookmark_add_form_params(
            12345,
            Some(" private "),
            Some(&["初音ミク", "blue eyes", "   ", "  vocaloid "]),
        );
        assert_eq!(
            params,
            vec![
                ("illust_id".to_string(), "12345".to_string()),
                ("restrict".to_string(), "private".to_string()),
                ("tags[]".to_string(), "初音ミク".to_string()),
                ("tags[]".to_string(), "blue eyes".to_string()),
                ("tags[]".to_string(), "vocaloid".to_string()),
            ]
        );
    }

    #[tokio::test]
    async fn illust_bookmark_add_posts_repeated_tags_brackets_over_http() {
        let listener = TcpListener::bind("127.0.0.1:0").await.expect("bind");
        let addr = listener.local_addr().expect("addr");

        let server = tokio::spawn(async move {
            let (mut socket, _) = listener.accept().await.expect("accept");
            let mut buf = vec![0u8; 4096];
            let n = socket.read(&mut buf).await.expect("read");
            let req = String::from_utf8_lossy(&buf[..n]).to_string();
            let resp =
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\n\r\n{}";
            socket.write_all(resp.as_bytes()).await.expect("write");
            req
        });

        let api = PixivApi::with_clients(
            crate::Config::default(),
            reqwest::Client::new(),
            reqwest::Client::new(),
            Some(format!("http://{addr}")),
            None,
        );
        api.set_auth("acc_tok", "ref_tok", 1).await;
        api.illust_bookmark_add(98765, Some("public"), Some(&["初音ミク", "blue eyes"]))
            .await
            .expect("bookmark add");

        let req = server.await.expect("server join");
        let body = req.split("\r\n\r\n").nth(1).unwrap_or("");
        assert!(req.starts_with("POST /v2/illust/bookmark/add "));
        assert!(
            body.contains("illust_id=98765")
                && body.contains("restrict=public")
                && body.contains("tags%5B%5D=%E5%88%9D%E9%9F%B3%E3%83%9F%E3%82%AF")
                && body.contains("tags%5B%5D=blue+eyes"),
            "unexpected form body: {body}"
        );
    }
}
