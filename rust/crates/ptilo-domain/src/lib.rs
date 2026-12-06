pub mod filter;
pub mod models;
pub mod path_planner;

pub use filter::{
    LocalRankingSecondaryFilter, accepts_date_range, extract_users_iri_bucket, has_ai_tag,
};
pub use models::{
    CollectedWorkSummary, IllustContentType, MediaKey, ProviderCapabilities, ProviderSupport,
    RankingDimension, RatioPattern, ResolutionBucket, ShaftAiMode, ShaftR18Mode,
};
pub use path_planner::{
    DownloadPathContext, DownloadPathPlanner, PlannedMigrationStep, sanitize_segment,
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
            assert_eq!(matched, case.expected_ids, "filter case failed: {}", case.name);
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
        assert_eq!(RankingDimension::ALL.len(), 12);
        assert_eq!(RankingDimension::DayAi.api_mode(), "day_ai");
        assert!(RankingDimension::WeekR18.is_r18());
        assert!(!RankingDimension::Day.is_r18());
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
        assert_eq!(plan[0].to_relative_path, "A_B_C__/123456_Hello_World_p0.png");
    }
}
