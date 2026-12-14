//! 详情页媒体区设置（多图标签位置 + 缩略条外观）的校验与默认值。
//!
//! 单一真源（ADR-0018）：Flutter 经 FRB `settings.set`、CMP 经 UniFFI 共用这里的规则。
//! `cards.thumbnailBar.*` 为 Shaft 嵌套对象展开后的 key；`maxVisibleThumbnails`
//! 与 CMP 一致，0 = 不限，否则 3–20。

pub const TABS_PLACEMENT_KEY: &str = "cards.detailMediaTabsPlacement";
pub const TABS_PLACEMENT_DEFAULT: &str = "OVERLAY";
pub const CAROUSEL_DISTANCE_PAGING_KEY: &str = "appearance.detailCarouselDistancePaging";
pub const CAROUSEL_DISTANCE_PAGING_DEFAULT: &str = "false";
pub const CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY: &str =
    "appearance.detailCarouselDistanceThresholdPercent";
pub const CAROUSEL_DISTANCE_THRESHOLD_PERCENT_DEFAULT: &str = "35";

const BAR: &str = "cards.thumbnailBar.";

/// 返回 `Some(规范化值)` 表示本模块接管该 key；`None` 交回调用方。
pub fn clamp_detail_media_value(key: &str, raw: &str) -> Option<String> {
    let t = raw.trim().trim_matches('"');
    let up = t.to_ascii_uppercase();
    if key == TABS_PLACEMENT_KEY {
        return Some(pick(&up, &["OVERLAY", "OUTSIDE"], TABS_PLACEMENT_DEFAULT));
    }
    if key == CAROUSEL_DISTANCE_PAGING_KEY {
        return Some(if t.eq_ignore_ascii_case("true") {
            "true".to_string()
        } else {
            "false".to_string()
        });
    }
    if key == CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY {
        let parsed = t.parse::<i64>().ok().or_else(|| {
            t.parse::<f64>()
                .ok()
                .filter(|v| v.is_finite())
                .map(|v| v.round() as i64)
        });
        return Some(parsed.unwrap_or(35).clamp(10, 100).to_string());
    }
    let field = key.strip_prefix(BAR)?;
    Some(match field {
        "maxVisibleThumbnails" => match t.parse::<i64>() {
            Ok(v) if v <= 0 => "0".to_string(),
            Ok(v) => v.clamp(3, 20).to_string(),
            Err(_) => "0".to_string(),
        },
        "thumbnailSizeDp" => t
            .parse::<i64>()
            .map(|v| v.clamp(24, 96))
            .unwrap_or(40)
            .to_string(),
        "indicatorPosition" => pick(&up, &["RIGHT", "LEFT"], "RIGHT"),
        "containerStyle" => pick(
            &up,
            &[
                "CAPSULE",
                "ROUNDED_CARD",
                "TRANSLUCENT_GLASS",
                "SEAMLESS_FLAT",
            ],
            "CAPSULE",
        ),
        "itemShape" => pick(
            &up,
            &["EXPRESSIVE_MORPH", "CIRCLE", "ROUNDED_SQUARE"],
            "EXPRESSIVE_MORPH",
        ),
        _ => return None,
    })
}

/// 未持久化时的默认值。
pub fn default_detail_media_value(key: &str) -> Option<&'static str> {
    match key {
        TABS_PLACEMENT_KEY => Some(TABS_PLACEMENT_DEFAULT),
        CAROUSEL_DISTANCE_PAGING_KEY => Some(CAROUSEL_DISTANCE_PAGING_DEFAULT),
        CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY => {
            Some(CAROUSEL_DISTANCE_THRESHOLD_PERCENT_DEFAULT)
        }
        _ => None,
    }
}

fn pick(up: &str, allowed: &[&str], fallback: &str) -> String {
    allowed
        .iter()
        .find(|a| **a == up)
        .copied()
        .unwrap_or(fallback)
        .to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tabs_placement_normalizes_and_falls_back() {
        assert_eq!(
            clamp_detail_media_value(TABS_PLACEMENT_KEY, "outside").unwrap(),
            "OUTSIDE"
        );
        assert_eq!(
            clamp_detail_media_value(TABS_PLACEMENT_KEY, " OVERLAY ").unwrap(),
            "OVERLAY"
        );
        assert_eq!(
            clamp_detail_media_value(TABS_PLACEMENT_KEY, "bogus").unwrap(),
            "OVERLAY"
        );
        assert_eq!(
            default_detail_media_value(TABS_PLACEMENT_KEY),
            Some("OVERLAY")
        );
    }

    #[test]
    fn max_visible_keeps_zero_as_unlimited() {
        let k = "cards.thumbnailBar.maxVisibleThumbnails";
        assert_eq!(clamp_detail_media_value(k, "0").unwrap(), "0");
        assert_eq!(clamp_detail_media_value(k, "1").unwrap(), "3");
        assert_eq!(clamp_detail_media_value(k, "99").unwrap(), "20");
        assert_eq!(clamp_detail_media_value(k, "7").unwrap(), "7");
    }

    #[test]
    fn bar_size_and_enums() {
        assert_eq!(
            clamp_detail_media_value("cards.thumbnailBar.thumbnailSizeDp", "500").unwrap(),
            "96"
        );
        assert_eq!(
            clamp_detail_media_value("cards.thumbnailBar.indicatorPosition", "left").unwrap(),
            "LEFT"
        );
        assert_eq!(
            clamp_detail_media_value("cards.thumbnailBar.containerStyle", "x").unwrap(),
            "CAPSULE"
        );
        assert_eq!(
            clamp_detail_media_value("cards.thumbnailBar.itemShape", "circle").unwrap(),
            "CIRCLE"
        );
    }

    #[test]
    fn unrelated_keys_are_not_claimed() {
        assert!(clamp_detail_media_value("cards.thumbnailSizeDp", "10").is_none());
        assert!(clamp_detail_media_value("cards.thumbnailBar.enableSpringMorph", "true").is_none());
        assert!(clamp_detail_media_value("ui.theme", "x").is_none());
    }

    #[test]
    fn carousel_distance_paging_and_threshold_normalize_and_clamp() {
        assert_eq!(
            clamp_detail_media_value(CAROUSEL_DISTANCE_PAGING_KEY, " TRUE ").unwrap(),
            "true"
        );
        assert_eq!(
            clamp_detail_media_value(CAROUSEL_DISTANCE_PAGING_KEY, "yes").unwrap(),
            "false"
        );
        assert_eq!(
            default_detail_media_value(CAROUSEL_DISTANCE_PAGING_KEY),
            Some("false")
        );

        assert_eq!(
            clamp_detail_media_value(CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY, "0").unwrap(),
            "10"
        );
        assert_eq!(
            clamp_detail_media_value(CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY, "180").unwrap(),
            "100"
        );
        assert_eq!(
            clamp_detail_media_value(CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY, "25.4").unwrap(),
            "25"
        );
        assert_eq!(
            clamp_detail_media_value(CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY, "bogus").unwrap(),
            "35"
        );
        assert_eq!(
            clamp_detail_media_value(CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY, "NaN").unwrap(),
            "35"
        );
        assert_eq!(
            default_detail_media_value(CAROUSEL_DISTANCE_THRESHOLD_PERCENT_KEY),
            Some("35")
        );
    }
}
