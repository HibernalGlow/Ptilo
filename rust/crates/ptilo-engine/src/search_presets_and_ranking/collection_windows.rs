//! 采集日期窗口与发现断点（1:1 对齐 CMP `PresetCollectionDates.kt` /
//! `PresetCollectionCheckpoint.advanceDiscovery`）。纯函数，无 IO。
//!
//! - 范围按 7 天切片，最近优先；INCREMENTAL 只取「水位线 -6 天 → 今天」单窗口。
//! - 窗口内沿 cursor 翻页；cursor 重复 / 已访问 / 单窗满 50 页即二分窗口，
//!   绕开 Pixiv 搜索 offset 上限；单日无法再拆时记 `coverageIncomplete`。

use chrono::{DateTime, Duration, FixedOffset, NaiveDate};
use serde::{Deserialize, Serialize};

pub const WINDOW_PAGE_LIMIT: i64 = 50;
const KNOWN_TAIL_STOP: usize = 5;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, Default)]
pub struct DateWindow {
    pub from: Option<String>,
    pub to: Option<String>,
}

impl DateWindow {
    pub fn new(from: Option<NaiveDate>, to: Option<NaiveDate>) -> Self {
        Self {
            from: from.map(|d| d.to_string()),
            to: to.map(|d| d.to_string()),
        }
    }
    pub fn is_unrestricted(&self) -> bool {
        self.from.is_none() && self.to.is_none()
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Watermark {
    pub published_at: i64,
    pub work_id: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase", default)]
pub struct Checkpoint {
    pub anchor_day: String,
    pub windows: Vec<DateWindow>,
    pub cursor: Option<String>,
    pub window_pages: i64,
    pub visited_cursors: Vec<String>,
    pub known_tail_ids: Vec<i64>,
    pub observed_watermark: Option<Watermark>,
    pub coverage_incomplete: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Mode {
    Backfill,
    Incremental,
    SnapshotRefresh,
}

impl Mode {
    pub fn parse(raw: &str) -> Self {
        match raw.to_ascii_uppercase().as_str() {
            "BACKFILL" => Self::Backfill,
            "SNAPSHOT_REFRESH" => Self::SnapshotRefresh,
            _ => Self::Incremental,
        }
    }
}

/// 采集中的一条作品（只保留窗口推进需要的字段）。
#[derive(Debug, Clone)]
pub struct SeenWork {
    pub id: i64,
    pub published_at: Option<i64>,
}

fn tokyo() -> FixedOffset {
    FixedOffset::east_opt(9 * 3600).expect("valid offset")
}

/// Pixiv 发布日（Asia/Tokyo，无夏令时）。
pub fn pixiv_publication_day(epoch_ms: i64) -> NaiveDate {
    DateTime::from_timestamp_millis(epoch_ms)
        .unwrap_or_default()
        .with_timezone(&tokyo())
        .date_naive()
}

/// RFC3339 / `yyyy-MM-dd` → epoch ms。
pub fn parse_published_ms(raw: &str) -> Option<i64> {
    let s = raw.trim();
    if s.is_empty() {
        return None;
    }
    if let Ok(dt) = DateTime::parse_from_rfc3339(s) {
        return Some(dt.timestamp_millis());
    }
    NaiveDate::parse_from_str(s, "%Y-%m-%d")
        .ok()
        .and_then(|d| d.and_hms_opt(0, 0, 0))
        .and_then(|dt| dt.and_local_timezone(tokyo()).single())
        .map(|dt| dt.timestamp_millis())
}

fn parse_day(raw: Option<&str>) -> Option<NaiveDate> {
    raw.and_then(|s| NaiveDate::parse_from_str(s.trim(), "%Y-%m-%d").ok())
}

fn slice_seven_day(from: NaiveDate, to: NaiveDate) -> Vec<DateWindow> {
    let mut out = Vec::new();
    let mut last = to;
    while last >= from {
        let piece = from.max(last - Duration::days(6));
        out.push(DateWindow::new(Some(piece), Some(last)));
        last = piece - Duration::days(1);
    }
    out
}

/// 对齐 `presetCollectionWindows`。`filter_*` 为预设自身日期范围，`requested` 为补采请求。
pub fn collection_windows(
    filter_start: Option<&str>,
    filter_end: Option<&str>,
    mode: Mode,
    today: NaiveDate,
    requested: Option<&DateWindow>,
    watermark: Option<Watermark>,
    unrestricted: bool,
) -> Vec<DateWindow> {
    let (fs, fe) = if unrestricted {
        (None, None)
    } else {
        (parse_day(filter_start), parse_day(filter_end))
    };
    if mode == Mode::Backfill
        && let Some(req) = requested
    {
        if req.is_unrestricted() {
            return vec![DateWindow::default()];
        }
        let from = [parse_day(req.from.as_deref()), fs]
            .into_iter()
            .flatten()
            .max();
        let to = [Some(today), fe, parse_day(req.to.as_deref())]
            .into_iter()
            .flatten()
            .min()
            .unwrap_or(today);
        let Some(from) = from else {
            return vec![DateWindow::new(None, Some(to))];
        };
        if to < from {
            return Vec::new();
        }
        return slice_seven_day(from, to);
    }
    if unrestricted && mode == Mode::Incremental && watermark.is_none() {
        return vec![DateWindow::default()];
    }
    let first = match mode {
        Mode::Backfill => match fs {
            Some(d) => d,
            None => {
                return vec![DateWindow::new(
                    None,
                    Some(fe.map_or(today, |e| e.min(today))),
                )];
            }
        },
        Mode::Incremental => watermark
            .map(|w| pixiv_publication_day(w.published_at) - Duration::days(6))
            .unwrap_or(today - Duration::days(6)),
        Mode::SnapshotRefresh => today - Duration::days(6),
    };
    let from = first.max(fs.unwrap_or(first));
    let to = today.min(fe.unwrap_or(today));
    if to < from {
        return Vec::new();
    }
    if mode == Mode::Incremental {
        return vec![DateWindow::new(Some(from), Some(to))];
    }
    slice_seven_day(from, to)
}

/// 对齐 `splitMostRecentFirst`：二分窗口，较新的一半在前；单日或开放区间返回空。
pub fn split_most_recent_first(w: &DateWindow) -> Vec<DateWindow> {
    let (Some(start), Some(end)) = (parse_day(w.from.as_deref()), parse_day(w.to.as_deref()))
    else {
        return Vec::new();
    };
    if start >= end {
        return Vec::new();
    }
    let mid = start + Duration::days((end - start).num_days() / 2);
    vec![
        DateWindow::new(Some(mid + Duration::days(1)), Some(end)),
        DateWindow::new(Some(start), Some(mid)),
    ]
}

/// 作品是否落在窗口内（无发布日时放行，与 CMP 一致）。
pub fn in_window(w: &DateWindow, published_day: Option<NaiveDate>) -> bool {
    let Some(day) = published_day else {
        return true;
    };
    parse_day(w.from.as_deref()).is_none_or(|f| day >= f)
        && parse_day(w.to.as_deref()).is_none_or(|t| day <= t)
}

impl Checkpoint {
    pub fn new(anchor_day: NaiveDate, windows: Vec<DateWindow>) -> Self {
        Self {
            anchor_day: anchor_day.to_string(),
            windows,
            ..Default::default()
        }
    }

    /// 对齐 `advanceDiscovery`。`linked` 为本页中库内已存在的作品 id。
    pub fn advance_discovery(
        &self,
        mode: Mode,
        works: &[SeenWork],
        linked: &std::collections::HashSet<i64>,
        watermark: Option<Watermark>,
        next: Option<&str>,
    ) -> Self {
        let mut candidate = self.observed_watermark;
        let mut tail = self.known_tail_ids.clone();
        let mut page_ids = std::collections::HashSet::new();
        for w in works {
            if !page_ids.insert(w.id) {
                continue;
            }
            if let Some(t) = w.published_at
                && candidate
                    .is_none_or(|c| t > c.published_at || (t == c.published_at && w.id > c.work_id))
            {
                candidate = Some(Watermark {
                    published_at: t,
                    work_id: w.id,
                });
            }
            if mode != Mode::Incremental || tail.len() >= KNOWN_TAIL_STOP {
                continue;
            }
            match (watermark, w.published_at) {
                (Some(wm), Some(t)) if t < wm.published_at && linked.contains(&w.id) => {
                    if !tail.contains(&w.id) {
                        tail.push(w.id);
                    }
                }
                _ => tail.clear(),
            }
        }
        let next = next.filter(|s| !s.is_empty());
        let stuck = next.is_some_and(|n| {
            self.cursor.as_deref() == Some(n)
                || self.visited_cursors.iter().any(|v| v == n)
                || self.window_pages + 1 >= WINDOW_PAGE_LIMIT
        });
        let exhausted = next.is_none() || tail.len() >= KNOWN_TAIL_STOP;
        let split = if stuck && !exhausted {
            self.windows
                .first()
                .map(split_most_recent_first)
                .unwrap_or_default()
        } else {
            Vec::new()
        };
        let advance = stuck || exhausted;
        let mut visited = self.visited_cursors.clone();
        if !advance && let Some(c) = &self.cursor {
            visited.push(c.clone());
        }
        Self {
            anchor_day: self.anchor_day.clone(),
            windows: if advance {
                split
                    .iter()
                    .cloned()
                    .chain(self.windows.iter().skip(1).cloned())
                    .collect()
            } else {
                self.windows.clone()
            },
            cursor: if advance {
                None
            } else {
                next.map(ToOwned::to_owned)
            },
            visited_cursors: if advance { Vec::new() } else { visited },
            window_pages: if advance { 0 } else { self.window_pages + 1 },
            known_tail_ids: tail,
            observed_watermark: candidate,
            coverage_incomplete: self.coverage_incomplete
                || (stuck && !exhausted && split.is_empty()),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::HashSet;

    fn d(s: &str) -> NaiveDate {
        NaiveDate::parse_from_str(s, "%Y-%m-%d").unwrap()
    }

    #[test]
    fn backfill_slices_seven_days_most_recent_first() {
        let req = DateWindow {
            from: Some("2026-11-20".into()),
            to: Some("2026-12-09".into()),
        };
        let w = collection_windows(
            None,
            None,
            Mode::Backfill,
            d("2026-12-09"),
            Some(&req),
            None,
            false,
        );
        assert_eq!(w.len(), 3);
        assert_eq!(
            w[0],
            DateWindow {
                from: Some("2026-12-03".into()),
                to: Some("2026-12-09".into())
            }
        );
        assert_eq!(
            w[2],
            DateWindow {
                from: Some("2026-11-20".into()),
                to: Some("2026-11-25".into())
            }
        );
    }

    #[test]
    fn incremental_single_window_from_watermark() {
        let wm = Watermark {
            published_at: parse_published_ms("2026-12-01").unwrap(),
            work_id: 1,
        };
        let w = collection_windows(
            None,
            None,
            Mode::Incremental,
            d("2026-12-09"),
            None,
            Some(wm),
            false,
        );
        assert_eq!(
            w,
            vec![DateWindow {
                from: Some("2026-11-25".into()),
                to: Some("2026-12-09".into())
            }]
        );
    }

    #[test]
    fn backfill_respects_preset_range_and_empty_when_inverted() {
        let req = DateWindow {
            from: Some("2026-01-01".into()),
            to: Some("2026-01-03".into()),
        };
        let w = collection_windows(
            Some("2026-02-01"),
            None,
            Mode::Backfill,
            d("2026-12-09"),
            Some(&req),
            None,
            false,
        );
        assert!(w.is_empty());
    }

    #[test]
    fn split_halves_and_single_day_cannot_split() {
        let w = DateWindow {
            from: Some("2026-12-01".into()),
            to: Some("2026-12-07".into()),
        };
        let s = split_most_recent_first(&w);
        assert_eq!(
            s[0],
            DateWindow {
                from: Some("2026-12-05".into()),
                to: Some("2026-12-07".into())
            }
        );
        assert_eq!(
            s[1],
            DateWindow {
                from: Some("2026-12-01".into()),
                to: Some("2026-12-04".into())
            }
        );
        let one = DateWindow {
            from: Some("2026-12-01".into()),
            to: Some("2026-12-01".into()),
        };
        assert!(split_most_recent_first(&one).is_empty());
    }

    #[test]
    fn cursor_advances_then_window_drops_when_exhausted() {
        let cp = Checkpoint::new(
            d("2026-12-09"),
            slice_seven_day(d("2026-11-26"), d("2026-12-09")),
        );
        let works = vec![SeenWork {
            id: 10,
            published_at: Some(1_000),
        }];
        let a = cp.advance_discovery(Mode::Backfill, &works, &HashSet::new(), None, Some("c1"));
        assert_eq!(a.cursor.as_deref(), Some("c1"));
        assert_eq!(a.windows.len(), 2);
        let b = a.advance_discovery(Mode::Backfill, &[], &HashSet::new(), None, None);
        assert_eq!(b.windows.len(), 1);
        assert!(b.cursor.is_none());
        assert_eq!(
            b.observed_watermark,
            Some(Watermark {
                published_at: 1_000,
                work_id: 10
            })
        );
    }

    #[test]
    fn repeated_cursor_splits_window_and_single_day_marks_incomplete() {
        let mut cp = Checkpoint::new(
            d("2026-12-09"),
            vec![DateWindow {
                from: Some("2026-12-01".into()),
                to: Some("2026-12-07".into()),
            }],
        );
        cp.cursor = Some("same".into());
        let s = cp.advance_discovery(Mode::Backfill, &[], &HashSet::new(), None, Some("same"));
        assert_eq!(s.windows.len(), 2);
        assert!(!s.coverage_incomplete);
        let mut one = Checkpoint::new(
            d("2026-12-09"),
            vec![DateWindow {
                from: Some("2026-12-01".into()),
                to: Some("2026-12-01".into()),
            }],
        );
        one.window_pages = WINDOW_PAGE_LIMIT - 1;
        let r = one.advance_discovery(Mode::Backfill, &[], &HashSet::new(), None, Some("x"));
        assert!(r.windows.is_empty());
        assert!(r.coverage_incomplete);
    }

    #[test]
    fn incremental_stops_after_five_known_older_works() {
        let cp = Checkpoint::new(d("2026-12-09"), vec![DateWindow::default()]);
        let wm = Watermark {
            published_at: 10_000,
            work_id: 99,
        };
        let works: Vec<SeenWork> = (1..=5)
            .map(|i| SeenWork {
                id: i,
                published_at: Some(100),
            })
            .collect();
        let linked: HashSet<i64> = (1..=5).collect();
        let r = cp.advance_discovery(Mode::Incremental, &works, &linked, Some(wm), Some("more"));
        assert!(r.windows.is_empty());
        assert!(!r.coverage_incomplete);
    }

    #[test]
    fn checkpoint_json_roundtrip_camel_case() {
        let cp = Checkpoint::new(d("2026-12-09"), vec![DateWindow::default()]);
        let v = serde_json::to_value(&cp).unwrap();
        assert!(v.get("anchorDay").is_some() && v.get("coverageIncomplete").is_some());
        let back: Checkpoint = serde_json::from_value(v).unwrap();
        assert_eq!(back, cp);
    }
}
