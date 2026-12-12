use std::collections::HashSet;

use serde::{Deserialize, Serialize};

/// Input placement for a WidgetBoard card.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WidgetPlacementInput {
    pub id: String,
    #[serde(default = "default_cols")]
    pub cols: usize,
    #[serde(default = "default_rows")]
    pub rows: usize,
    #[serde(default = "default_visible")]
    pub visible: bool,
    /// Fields this crate does not model (e.g. `customHeightDp`, `groupId`,
    /// `shape`, `style`, `chrome`) are kept verbatim so a resolve/pack round
    /// trip never drops client-side layout state.
    #[serde(flatten, default)]
    pub extra: serde_json::Map<String, serde_json::Value>,
}

const fn default_cols() -> usize {
    2
}

const fn default_rows() -> usize {
    1
}

const fn default_visible() -> bool {
    true
}

/// Packed slot rectangle in 0-based grid coordinates.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WidgetSlotRect {
    pub id: String,
    pub index: usize,
    pub col: usize,
    pub row: usize,
    pub col_span: usize,
    pub row_span: usize,
}

/// Complete WidgetBoard packing result.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WidgetPackResult {
    pub rects: Vec<WidgetSlotRect>,
    pub total_rows: usize,
    pub columns: usize,
}

/// Packs visible widgets into a collision-free grid using monotonic reading order.
///
/// Mirrors `PtiloWidgetPacking.kt` (`packWidgetSlots`):
/// - Clamps `col_span` to `[1, safe_cols]` and `row_span` to `[1, 4]`
/// - Advances monotonically so drag/reorder feedback stays predictable
pub fn pack_widget_slots(items: &[WidgetPlacementInput], columns: usize) -> WidgetPackResult {
    let safe_cols = columns.max(1);
    let visible_items: Vec<&WidgetPlacementInput> = items.iter().filter(|i| i.visible).collect();
    if visible_items.is_empty() {
        return WidgetPackResult {
            rects: Vec::new(),
            total_rows: 0,
            columns: safe_cols,
        };
    }

    let mut occupied: Vec<Vec<bool>> = Vec::new();
    let ensure_rows = |occ: &mut Vec<Vec<bool>>, needed: usize| {
        while occ.len() < needed {
            occ.push(vec![false; safe_cols]);
        }
    };

    let can_place = |occ: &mut Vec<Vec<bool>>,
                     row: usize,
                     col: usize,
                     col_span: usize,
                     row_span: usize|
     -> bool {
        if col + col_span > safe_cols {
            return false;
        }
        ensure_rows(occ, row + row_span);
        occ[row..row + row_span]
            .iter()
            .all(|r| r[col..col + col_span].iter().all(|&used| !used))
    };

    let mut rects = Vec::with_capacity(visible_items.len());
    let mut cursor_row = 0usize;
    let mut cursor_col = 0usize;
    let mut max_row_used = 0usize;

    for (index, item) in visible_items.iter().enumerate() {
        let col_span = item.cols.clamp(1, safe_cols);
        let row_span = item.rows.clamp(1, 4);

        let mut r = cursor_row;
        let mut c = cursor_col;
        while !can_place(&mut occupied, r, c, col_span, row_span) {
            c += 1;
            if c + col_span > safe_cols {
                r += 1;
                c = 0;
            }
        }

        ensure_rows(&mut occupied, r + row_span);
        for row_slice in &mut occupied[r..r + row_span] {
            for cell in &mut row_slice[c..c + col_span] {
                *cell = true;
            }
        }

        rects.push(WidgetSlotRect {
            id: item.id.clone(),
            index,
            col: c,
            row: r,
            col_span,
            row_span,
        });

        max_row_used = max_row_used.max(r + row_span);
        cursor_row = r;
        cursor_col = c + col_span;
        if cursor_col >= safe_cols {
            cursor_row += 1;
            cursor_col = 0;
        }
    }

    WidgetPackResult {
        rects,
        total_rows: max_row_used,
        columns: safe_cols,
    }
}

/// Merges saved placements with current version defaults:
/// preserves user order/spans/visibility, drops unknown IDs, appends new defaults.
pub fn resolve_widget_board(
    saved: &[WidgetPlacementInput],
    defaults: &[WidgetPlacementInput],
) -> Vec<WidgetPlacementInput> {
    if saved.is_empty() {
        return defaults.to_vec();
    }
    let known: HashSet<&str> = defaults.iter().map(|d| d.id.as_str()).collect();
    let mut seen = HashSet::new();
    let mut merged = Vec::with_capacity(defaults.len());

    for item in saved {
        if known.contains(item.id.as_str()) && seen.insert(item.id.as_str()) {
            merged.push(WidgetPlacementInput {
                cols: item.cols.clamp(1, 4),
                rows: item.rows.clamp(1, 4),
                ..item.clone()
            });
        }
    }
    for fallback in defaults {
        if seen.insert(fallback.id.as_str()) {
            merged.push(fallback.clone());
        }
    }
    merged
}

/// Cycles a widget's `(cols, rows)` span through `allowed_spans`.
pub fn cycle_widget_span(
    items: &[WidgetPlacementInput],
    id: &str,
    allowed_spans: &[(usize, usize)],
) -> Vec<WidgetPlacementInput> {
    if allowed_spans.is_empty() {
        return items.to_vec();
    }
    items
        .iter()
        .map(|item| {
            if item.id != id {
                return item.clone();
            }
            let pos = allowed_spans
                .iter()
                .position(|&(c, r)| c == item.cols && r == item.rows)
                .unwrap_or(0);
            let (next_cols, next_rows) = allowed_spans[(pos + 1) % allowed_spans.len()];
            WidgetPlacementInput {
                cols: next_cols,
                rows: next_rows,
                ..item.clone()
            }
        })
        .collect()
}

/// Moves a widget by `delta` steps within the ordered placement list.
pub fn move_widget_placement(
    items: &[WidgetPlacementInput],
    id: &str,
    delta: isize,
) -> Vec<WidgetPlacementInput> {
    let Some(idx) = items.iter().position(|i| i.id == id) else {
        return items.to_vec();
    };
    let len = items.len();
    if len <= 1 || delta == 0 {
        return items.to_vec();
    }
    let target = (idx as isize + delta).clamp(0, (len - 1) as isize) as usize;
    if target == idx {
        return items.to_vec();
    }
    let mut out = items.to_vec();
    let item = out.remove(idx);
    out.insert(target, item);
    out
}

#[cfg(test)]
mod extra_field_tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn resolve_and_cycle_preserve_unmodelled_fields() {
        let saved: Vec<WidgetPlacementInput> = serde_json::from_value(json!([
            {"id": "a", "cols": 2, "rows": 1, "visible": true,
             "customHeightDp": 312.0, "groupId": "stack_search",
             "shape": "pill", "style": "tonal", "chrome": "none"}
        ]))
        .unwrap();
        let defaults: Vec<WidgetPlacementInput> = serde_json::from_value(json!([
            {"id": "a"}, {"id": "b"}
        ]))
        .unwrap();

        let resolved = resolve_widget_board(&saved, &defaults);
        let out = serde_json::to_value(&resolved).unwrap();
        assert_eq!(out[0]["customHeightDp"], json!(312.0));
        assert_eq!(out[0]["groupId"], json!("stack_search"));
        assert_eq!(out[0]["shape"], json!("pill"));
        assert_eq!(out[0]["style"], json!("tonal"));
        assert_eq!(out[0]["chrome"], json!("none"));
        assert_eq!(out[1]["id"], json!("b"));
        assert!(out[1].get("customHeightDp").is_none());

        let cycled = cycle_widget_span(&resolved, "a", &[(2, 1), (4, 2)]);
        let out = serde_json::to_value(&cycled).unwrap();
        assert_eq!(out[0]["cols"], json!(4));
        assert_eq!(out[0]["rows"], json!(2));
        assert_eq!(out[0]["customHeightDp"], json!(312.0));
        assert_eq!(out[0]["groupId"], json!("stack_search"));
    }
}
