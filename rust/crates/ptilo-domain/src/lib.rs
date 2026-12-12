pub mod downloads;
pub mod filter;
pub mod layout;
pub mod library;
pub mod models;
pub mod path_planner;
pub mod stats;

pub use downloads::{DownloadQueueSummary, DownloadTaskInput, summarize_download_queue};
pub use filter::{
    DanmakuClassifiedItem, DanmakuFilterItem, LocalRankingSecondaryFilter, TagBatchPlan,
    TagBatchPlanInput, accepts_date_range, extract_users_iri_bucket, filter_danmaku_items,
    has_ai_tag, is_danmaku_spam, normalize_tag_name, plan_tag_batch_actions, resolve_paged_dedup,
};
pub use layout::{
    WidgetPackResult, WidgetPlacementInput, WidgetSlotRect, cycle_widget_span,
    move_widget_placement, pack_widget_slots, resolve_widget_board,
};
pub use library::{
    ArtistSummaryEntry, LibraryFilterQuery, LibraryFilterResult, LibraryItemInput, TagCountEntry,
    filter_library_items,
};
pub use models::{
    CollectedWorkSummary, IllustContentType, MediaKey, ProviderCapabilities, ProviderSupport,
    RankingDimension, RatioPattern, ResolutionBucket, ShaftAiMode, ShaftR18Mode,
};
pub use path_planner::{
    DownloadPathContext, DownloadPathPlanner, PlannedMigrationStep, sanitize_segment,
};
pub use stats::{
    HeatmapCell, PeriodBreakdownEntry, RankedFacetEntry, SourceBreakdownEntry, StatsComputeInput,
    StatsOverviewMetrics, StatsOverviewResult, TrendPoint, compute_stats_overview,
};

#[cfg(test)]
mod tests {
    use serde::Deserialize;

    use super::*;

    #[derive(Debug, Deserialize)]
    #[serde(rename_all = "camelCase")]
    struct DomainParitySuite {
        works: Vec<CollectedWorkSummary>,
        filter_cases: Vec<FilterParityCase>,
    }

    #[derive(Debug, Deserialize)]
    #[serde(rename_all = "camelCase")]
    struct FilterParityCase {
        name: String,
        filter: LocalRankingSecondaryFilter,
        ai_tag_assist: bool,
        expected_ids: Vec<String>,
    }

    #[test]
    fn shared_domain_parity_fixtures_match_kotlin_rules() {
        let raw = include_str!("../../../../migration/contracts/domain/parity_cases.json");
        let suite: DomainParitySuite =
            serde_json::from_str(raw).expect("parse shared domain parity fixtures");

        for case in suite.filter_cases {
            let matched: Vec<String> = case
                .filter
                .filter_works(&suite.works, case.ai_tag_assist)
                .into_iter()
                .map(|w| w.key.native_id.clone())
                .collect();
            assert_eq!(
                matched, case.expected_ids,
                "filter case failed: {}",
                case.name
            );
        }
    }

    #[test]
    fn extracts_users_iri_bucket_without_corrupting_other_tags() {
        let (clean, bucket) = extract_users_iri_bucket("白面鸮 10000users入り アークナイツ");
        assert_eq!(clean, "白面鸮 アークナイツ");
        assert_eq!(bucket, Some(10000));

        let (clean2, bucket2) = extract_users_iri_bucket("Arknights 777users入り");
        assert_eq!(clean2, "Arknights 777users入り");
        assert_eq!(bucket2, None);
    }

    #[test]
    fn twelve_ranking_dimensions_cover_all_shaft_modes() {
        assert_eq!(RankingDimension::ALL.len(), 19);
        assert_eq!(RankingDimension::DayAi.api_mode(), "day_ai");
        assert_eq!(RankingDimension::DayR18Ai.api_mode(), "day_r18_ai");
        assert_eq!(RankingDimension::WeekR18g.api_mode(), "week_r18g");
        assert_eq!(
            RankingDimension::WeekRookieManga.api_mode(),
            "week_rookie_manga"
        );
        assert_eq!(RankingDimension::DayR18Manga.api_mode(), "day_r18_manga");
        assert!(RankingDimension::WeekR18.is_r18());
        assert!(RankingDimension::DayR18Manga.is_r18());
        assert!(RankingDimension::DayR18Manga.is_manga());
        assert!(!RankingDimension::Day.is_r18());
        assert_eq!(RankingDimension::for_category(false, true).len(), 14);
        assert_eq!(RankingDimension::for_category(false, false).len(), 8);
        assert_eq!(RankingDimension::for_category(true, true).len(), 5);
        assert_eq!(RankingDimension::for_category(true, false).len(), 4);
        assert_eq!(
            RankingDimension::from_api_mode("day_r18_manga"),
            Some(RankingDimension::DayR18Manga)
        );
    }

    #[test]
    fn download_path_planner_sanitizes_and_plans_reversible_migration() {
        let ctx = DownloadPathContext {
            source_id: "pixiv".into(),
            artist_id: "42".into(),
            artist_name: "A/B:C*?".into(),
            work_id: "123456".into(),
            title: "Hello:World".into(),
            page_index: 0,
            extension: ".PNG".into(),
        };
        let old_p = DownloadPathPlanner::default();
        let new_p = DownloadPathPlanner::new("{artist}/{work_id}_{title}_p{page}.{ext}");
        assert_eq!(
            old_p.plan_relative_path(&ctx),
            "pixiv/A_B_C___42/123456_p0.png"
        );
        let plan = DownloadPathPlanner::plan_migration(&old_p, &new_p, &[ctx]);
        assert_eq!(plan.len(), 1);
        assert_eq!(
            plan[0].to_relative_path,
            "A_B_C__/123456_Hello_World_p0.png"
        );
    }

    #[test]
    fn pack_widget_slots_matches_me_board_zero_gap_layout() {
        let items = vec![
            WidgetPlacementInput {
                id: "me_library".into(),
                cols: 2,
                rows: 2,
                visible: true,
                extra: Default::default(),
            },
            WidgetPlacementInput {
                id: "me_downloads".into(),
                cols: 2,
                rows: 1,
                visible: true,
                extra: Default::default(),
            },
            WidgetPlacementInput {
                id: "me_card_style".into(),
                cols: 2,
                rows: 1,
                visible: true,
                extra: Default::default(),
            },
            WidgetPlacementInput {
                id: "me_appearance".into(),
                cols: 2,
                rows: 2,
                visible: true,
                extra: Default::default(),
            },
            WidgetPlacementInput {
                id: "me_dock_nav".into(),
                cols: 2,
                rows: 1,
                visible: true,
                extra: Default::default(),
            },
            WidgetPlacementInput {
                id: "me_system_quick".into(),
                cols: 2,
                rows: 1,
                visible: true,
                extra: Default::default(),
            },
            WidgetPlacementInput {
                id: "me_quick_review".into(),
                cols: 2,
                rows: 1,
                visible: true,
                extra: Default::default(),
            },
            WidgetPlacementInput {
                id: "me_statistics".into(),
                cols: 1,
                rows: 1,
                visible: true,
                extra: Default::default(),
            },
            WidgetPlacementInput {
                id: "me_following_artists".into(),
                cols: 1,
                rows: 1,
                visible: true,
                extra: Default::default(),
            },
        ];
        let packed = pack_widget_slots(&items, 4);
        assert_eq!(packed.total_rows, 5);
        assert_eq!(packed.rects[0].col, 0);
        assert_eq!(packed.rects[0].row, 0);
        assert_eq!(packed.rects[1].col, 2);
        assert_eq!(packed.rects[1].row, 0);
        assert_eq!(packed.rects[2].col, 2);
        assert_eq!(packed.rects[2].row, 1);

        let mobile = pack_widget_slots(&items, 2);
        assert_eq!(mobile.columns, 2);
        assert!(mobile.rects.iter().all(|r| r.col + r.col_span <= 2));
    }

    #[test]
    fn summarize_download_queue_counts_and_filters_accurately() {
        let tasks = vec![
            DownloadTaskInput {
                task_id: "t1".into(),
                work_id: 101,
                title: "夏きあちゃん".into(),
                author_name: "街子まき".into(),
                work_type: "illust".into(),
                status: "completed".into(),
                downloaded_bytes: 2048,
                total_bytes: 2048,
                output_path: "/tmp/101.png".into(),
            },
            DownloadTaskInput {
                task_id: "t2".into(),
                work_id: 102,
                title: "小游戏与雨夜".into(),
                author_name: "sheep".into(),
                work_type: "illust".into(),
                status: "downloading".into(),
                downloaded_bytes: 1024,
                total_bytes: 2048,
                output_path: "/tmp/102.png".into(),
            },
            DownloadTaskInput {
                task_id: "t3".into(),
                work_id: 103,
                title: "たまご寿司".into(),
                author_name: "チャイ".into(),
                work_type: "novel".into(),
                status: "failed".into(),
                downloaded_bytes: 0,
                total_bytes: 1024,
                output_path: "/tmp/103.txt".into(),
            },
        ];
        let summary = summarize_download_queue(&tasks, "all", "all", "");
        assert_eq!(summary.total, 3);
        assert_eq!(summary.completed, 1);
        assert_eq!(summary.running, 1);
        assert_eq!(summary.failed, 1);
        assert_eq!(summary.progress_percent, 33);
        assert!(summary.has_illusts && summary.has_novels);

        let novel_only = summarize_download_queue(&tasks, "failed", "novel", "たまご");
        assert_eq!(novel_only.filtered_task_ids, vec!["t3"]);
    }

    #[test]
    fn filter_library_items_handles_r18_watch_later_and_artists() {
        let items = vec![
            LibraryItemInput {
                id: "1".into(),
                numeric_id: 1,
                title: "白面鸮 R-18".into(),
                author_id: "a1".into(),
                author_name: "街子まき".into(),
                work_type: "illust".into(),
                tags: vec!["白面鸮".into(), "R-18".into()],
                bookmarks: 2400,
                is_r18: true,
                is_ai: false,
                is_bookmarked: true,
                added_at: 100,
                batch_id: "b1".into(),
                source_id: "pixiv".into(),
            },
            LibraryItemInput {
                id: "2".into(),
                numeric_id: 2,
                title: "海岸物语".into(),
                author_id: "a2".into(),
                author_name: "墨叶".into(),
                work_type: "manga".into(),
                tags: vec!["漫画".into(), "海岸".into()],
                bookmarks: 5120,
                is_r18: false,
                is_ai: false,
                is_bookmarked: false,
                added_at: 200,
                batch_id: "b1".into(),
                source_id: "pixiv".into(),
            },
        ];

        let r18 = filter_library_items(
            &items,
            &LibraryFilterQuery {
                section: "r18".into(),
                ..Default::default()
            },
        );
        assert_eq!(r18.matched_ids, vec!["1"]);

        let sorted = filter_library_items(
            &items,
            &LibraryFilterQuery {
                section: "watch_later".into(),
                sort: "bookmarks".into(),
                ..Default::default()
            },
        );
        assert_eq!(sorted.matched_ids, vec!["2", "1"]);
        assert_eq!(sorted.artists.len(), 2);
    }

    #[test]
    fn compute_stats_overview_aggregates_metrics_heatmap_and_facets() {
        let item = LibraryItemInput {
            id: "1".into(),
            numeric_id: 1,
            title: "Test".into(),
            author_id: "a1".into(),
            author_name: "街子まき".into(),
            work_type: "illust".into(),
            tags: vec!["白面鸮".into()],
            bookmarks: 100,
            is_r18: false,
            is_ai: false,
            is_bookmarked: true,
            added_at: 10,
            batch_id: "".into(),
            source_id: "pixiv".into(),
        };
        let res = compute_stats_overview(&StatsComputeInput {
            range: "30d".into(),
            history_items: vec![item.clone()],
            bookmarks: vec![item.clone()],
            downloads: vec![],
            kept_count: 2,
            watch_later_count: 1,
            following_artist_count: 3,
            known_pool: vec![item],
        });
        assert_eq!(res.overview.total_views, 1);
        assert_eq!(res.overview.total_bookmarks, 1);
        assert_eq!(res.overview.conversion_rate_percent, 100);
        assert_eq!(res.heatmap_cells.len(), 84);
        assert_eq!(res.period_comparison.len(), 3);
        assert_eq!(res.top_tags_by_views[0].name, "白面鸮");
    }

    #[test]
    fn danmaku_filter_separates_spam_and_empty_toggles() {
        let items = vec![
            DanmakuFilterItem {
                text: "好耶！构图太棒了".into(),
                source: "comments".into(),
            },
            DanmakuFilterItem {
                text: "12345!!!".into(),
                source: "comments".into(),
            },
            DanmakuFilterItem {
                text: "wwwwwwww".into(),
                source: "comments".into(),
            },
            DanmakuFilterItem {
                text: "   ".into(),
                source: "comments".into(),
            },
        ];
        let strict = filter_danmaku_items(&items, true, true);
        assert_eq!(strict.iter().filter(|i| i.visible).count(), 1);
        assert!(strict[1].is_spam);
        assert!(strict[2].is_spam);
        assert!(strict[3].is_empty);

        let allow_spam = filter_danmaku_items(&items, false, true);
        assert_eq!(allow_spam.iter().filter(|i| i.visible).count(), 3);
    }

    #[test]
    fn paged_dedup_drops_duplicates_and_breaks_same_cursor_loop() {
        let existing = vec!["pixiv:1".into(), "pixiv:2".into()];
        let incoming = vec!["pixiv:2".into(), "pixiv:3".into()];
        let (fresh, next) = resolve_paged_dedup(&existing, &incoming, Some("c1"), Some("c1"));
        assert_eq!(fresh, vec!["pixiv:3"]);
        assert_eq!(next, None);
    }
}
