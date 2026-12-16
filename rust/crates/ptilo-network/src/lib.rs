pub mod benchmark;
pub mod booru;
pub mod downloader;
pub mod pixiv_auth;
pub mod policy;

pub use benchmark::{
    SiteNetworkBenchmarkResult, network_benchmark_candidates, select_best_network_benchmark,
};
pub use booru::{
    BooruEngineKind, BooruQueryPlan, NormalizedBooruPost, normalize_danbooru_post, plan_booru_query,
};
pub use downloader::{
    DownloadControlHandle, DownloadScheduler, ProgressThrottlePolicy, RangeDownloadSpec,
};
pub use pixiv_auth::{
    PkceLoginRequest, RefreshTokenForm, build_pkce_login_request, build_ranking_endpoint,
    is_spam_comment,
};
pub use policy::{
    DirectTransportMode, SourceNetworkPolicy, normalize_network_host, normalize_source_id,
};

#[cfg(test)]
mod tests {
    use std::sync::Arc;
    use std::time::Duration;

    use ptilo_domain::RankingDimension;
    use serde_json::json;

    use super::*;

    #[test]
    fn danbooru_splits_overflow_tags_for_local_pool_emulation() {
        let tags = vec![
            "ptilopsis_(arknights)".to_string(),
            "solo".to_string(),
            "white_hair".to_string(),
            "highres".to_string(),
        ];
        let plan = plan_booru_query(BooruEngineKind::Danbooru, &tags).expect("plan query");
        assert_eq!(plan.remote_tags, vec!["ptilopsis_(arknights)", "solo"]);
        assert_eq!(plan.local_post_filter_tags, vec!["white_hair", "highres"]);
        assert!(plan.requires_local_pool_emulation);
    }

    #[test]
    fn normalizes_danbooru_post_and_builds_pixiv_endpoints() {
        let raw = json!({
            "id": 998877,
            "rating": "g",
            "score": 142,
            "image_width": 2400,
            "image_height": 1600,
            "md5": "abcdef0123456789",
            "tag_string": "ptilopsis_(arknights) solo",
            "file_url": "https://cdn.example.invalid/original/abcdef0123456789.png"
        });
        let post = normalize_danbooru_post("danbooru", &raw).expect("normalize post");
        assert_eq!(post.key.source_id, "danbooru");
        assert_eq!(post.key.native_id, "998877");
        assert_eq!(post.tags.len(), 2);

        let url = build_ranking_endpoint(RankingDimension::DayAi, Some("2026-12-05"), 30);
        assert!(url.contains("mode=day_ai"));
        assert!(url.contains("date=2026-12-05"));
        assert!(url.contains("offset=30"));
        assert!(is_spam_comment("visit https://promo.example.invalid"));
        assert!(!is_spam_comment("好可爱的白面鸮！"));
    }

    #[tokio::test]
    async fn download_scheduler_supports_range_resume_pause_and_completion() {
        let scheduler = Arc::new(DownloadScheduler::new(2, ProgressThrottlePolicy::default()));
        let mut rx = scheduler.subscribe();

        let handle = scheduler
            .enqueue(
                RangeDownloadSpec {
                    task_id: "dl-1".into(),
                    work_id: "1001".into(),
                    title: "Ptilopsis".into(),
                    total_bytes: 1000,
                    resume_from_bytes: 500,
                    chunk_bytes: 100,
                    output_path: "downloads/1001.png".into(),
                },
                Duration::from_millis(5),
            )
            .expect("enqueue");

        handle.pause();
        let mut saw_paused = false;
        let mut saw_completed = false;

        for _ in 0..20 {
            if let Ok(Ok(ev)) = tokio::time::timeout(Duration::from_millis(120), rx.recv()).await {
                let status = ev.payload["status"].as_str().unwrap_or_default();
                if status == "paused" {
                    saw_paused = true;
                    handle.resume();
                } else if status == "completed" {
                    saw_completed = true;
                    assert_eq!(ev.payload["downloadedBytes"], 1000);
                    break;
                }
            }
        }
        assert!(saw_paused, "expected paused transition");
        assert!(saw_completed, "expected completed terminal event");
    }
}
