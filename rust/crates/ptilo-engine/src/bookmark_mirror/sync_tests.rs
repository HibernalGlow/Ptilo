use super::*;
use serde_json::json;

const SHELF: &str = "illust_private";

fn conn() -> Connection {
    let c = Connection::open_in_memory().unwrap();
    c.execute_batch(super::super::BOOKMARK_MIRROR_TABLES_SQL)
        .unwrap();
    ensure_sync_state_columns(&c).unwrap();
    c
}

fn items(ids: &[i64]) -> Vec<Value> {
    ids.iter()
        .map(|id| json!({ "id": id, "title": format!("w{id}") }))
        .collect()
}

fn ordered_ids(c: &Connection) -> Vec<i64> {
    let mut s = c
        .prepare("SELECT targetId FROM bookmark_mirror_table WHERE shelfKey = ?1 ORDER BY bookmarkSeq DESC;")
        .unwrap();
    s.query_map(params![SHELF], |r| r.get(0))
        .unwrap()
        .map(Result::unwrap)
        .collect()
}

fn full_scan(c: &Connection, pages: &[&[i64]], now: i64) -> Value {
    begin(c, SHELF, SyncMode::Full, now).unwrap();
    for (i, p) in pages.iter().enumerate() {
        apply_page(c, SHELF, &items(p), now + i as i64).unwrap();
    }
    let head = pages.first().map(|p| p.to_vec()).unwrap_or_default();
    finish(
        c,
        SHELF,
        &FinishInput {
            complete: true,
            empty_response: head.is_empty(),
            head_ids: head,
            ..Default::default()
        },
        now + 100,
    )
    .unwrap()
}

#[test]
fn full_scan_keeps_remote_order_across_pages() {
    let c = conn();
    full_scan(&c, &[&[5, 4, 3], &[2, 1]], 1_000);
    assert_eq!(ordered_ids(&c), vec![5, 4, 3, 2, 1]);
}

#[test]
fn full_scan_restores_cloud_order_after_rebookmark() {
    let c = conn();
    full_scan(&c, &[&[5, 4, 3, 2, 1]], 1_000);
    full_scan(&c, &[&[2, 5, 4], &[6, 3, 1]], 2_000);
    assert_eq!(ordered_ids(&c), vec![2, 5, 4, 6, 3, 1]);
    assert_eq!(state_json(&c, SHELF).unwrap()["scannedCount"], 6);
}

#[test]
fn complete_full_scan_deletes_ids_gone_from_remote() {
    let c = conn();
    full_scan(&c, &[&[5, 4, 3], &[2, 1]], 1_000);
    let r = full_scan(&c, &[&[5, 3], &[1]], 2_000);
    assert_eq!(r["action"], "full_sweep");
    assert_eq!(r["removed"], 2);
    assert_eq!(ordered_ids(&c), vec![5, 3, 1]);
}

#[test]
fn incomplete_full_scan_never_deletes() {
    let c = conn();
    full_scan(&c, &[&[5, 4, 3], &[2, 1]], 1_000);
    begin(&c, SHELF, SyncMode::Full, 2_000).unwrap();
    apply_page(&c, SHELF, &items(&[5, 4]), 2_000).unwrap();
    let r = finish(
        &c,
        SHELF,
        &FinishInput {
            head_ids: vec![5, 4],
            ..Default::default()
        },
        2_100,
    )
    .unwrap();
    assert_eq!(r["action"], "partial_no_delete");
    assert_eq!(ordered_ids(&c).len(), 5);
}

#[test]
fn incremental_puts_new_on_top_and_closes_head_hole() {
    let c = conn();
    full_scan(&c, &[&[5, 4, 3, 2, 1]], 1_000);
    begin(&c, SHELF, SyncMode::Incremental, 2_000).unwrap();
    let head = [9, 5, 3, 2];
    apply_page(&c, SHELF, &items(&head), 2_000).unwrap();
    let r = finish(
        &c,
        SHELF,
        &FinishInput {
            head_ids: head.to_vec(),
            ..Default::default()
        },
        2_100,
    )
    .unwrap();
    assert_eq!(r["action"], "head_reconciled");
    assert_eq!(ordered_ids(&c), vec![9, 5, 3, 2, 1]);
}

#[test]
fn incremental_order_mismatch_skips_deletion() {
    let c = conn();
    full_scan(&c, &[&[5, 4, 3, 2, 1]], 1_000);
    begin(&c, SHELF, SyncMode::Incremental, 2_000).unwrap();
    let head = [3, 5, 2];
    apply_page(&c, SHELF, &items(&head), 2_000).unwrap();
    let r = finish(
        &c,
        SHELF,
        &FinishInput {
            head_ids: head.to_vec(),
            ..Default::default()
        },
        2_100,
    )
    .unwrap();
    assert_eq!(r["action"], "order_mismatch_skipped");
    assert_eq!(r["removed"], 0);
    assert_eq!(ordered_ids(&c).len(), 5);
}

#[test]
fn clears_only_after_two_consecutive_empty_responses() {
    let c = conn();
    full_scan(&c, &[&[3, 2, 1]], 1_000);
    let first = full_scan(&c, &[], 2_000);
    assert_eq!(first["action"], "empty_pending");
    assert_eq!(ordered_ids(&c).len(), 3);
    let second = full_scan(&c, &[], 3_000);
    assert_eq!(second["action"], "cleared");
    assert!(ordered_ids(&c).is_empty());
}

#[test]
fn non_empty_response_resets_empty_streak() {
    let c = conn();
    full_scan(&c, &[&[3, 2, 1]], 1_000);
    full_scan(&c, &[], 2_000);
    let r = full_scan(&c, &[&[3, 2, 1]], 3_000);
    assert_eq!(r["emptyStreak"], 0);
    let again = full_scan(&c, &[], 4_000);
    assert_eq!(again["action"], "empty_pending");
    assert_eq!(ordered_ids(&c).len(), 3);
}

#[test]
fn error_finish_keeps_rows_and_records_status() {
    let c = conn();
    full_scan(&c, &[&[2, 1]], 1_000);
    begin(&c, SHELF, SyncMode::Full, 2_000).unwrap();
    let r = finish(
        &c,
        SHELF,
        &FinishInput {
            error: "net".into(),
            complete: true,
            ..Default::default()
        },
        2_100,
    )
    .unwrap();
    assert_eq!(r["action"], "error");
    assert_eq!(ordered_ids(&c).len(), 2);
}

#[test]
fn shelves_are_isolated() {
    let c = conn();
    full_scan(&c, &[&[2, 1]], 1_000);
    apply_page(&c, "illust_public", &items(&[7]), 1_500).unwrap();
    full_scan(&c, &[], 2_000);
    full_scan(&c, &[], 3_000);
    assert!(ordered_ids(&c).is_empty());
    let n: i64 = c
        .query_row(
            "SELECT COUNT(*) FROM bookmark_mirror_table WHERE shelfKey = 'illust_public';",
            [],
            |r| r.get(0),
        )
        .unwrap();
    assert_eq!(n, 1);
}
