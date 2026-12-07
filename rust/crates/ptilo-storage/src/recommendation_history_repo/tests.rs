use super::*;
use serde_json::json;

const NOW: i64 = 1_800_000_000_000;

fn setup() -> Connection {
    let conn = Connection::open_in_memory().unwrap();
    migrate(&conn).unwrap();
    conn
}

fn works(ids: &[i64]) -> Vec<Value> {
    ids.iter()
        .map(|id| json!({"id":id,"title":format!("work {id}")}))
        .collect()
}

fn create(repo: &HistoryWrite<'_>, id: &str, kind: RecommendationType, at: i64, ids: &[i64]) {
    repo.create(
        NewBatch {
            id,
            kind,
            time: at,
            last_fetched: Some(at),
            cursor: Some("page-2"),
            source: "pixiv",
            import_key: None,
        },
        &works(ids),
    )
    .unwrap()
    .unwrap();
}

fn ids(repo: &HistoryWrite<'_>, batch: &str) -> Vec<i64> {
    repo.read()
        .items(batch, 0, 100)
        .unwrap()
        .iter()
        .map(|item| item["id"].as_i64().unwrap())
        .collect()
}

#[test]
fn insertion_and_page_retries_preserve_dense_positions() {
    let mut conn = setup();
    let tx = conn.transaction().unwrap();
    let repo = HistoryWrite::new(&tx, 1);
    create(
        &repo,
        "first",
        RecommendationType::Illust,
        NOW,
        &[1, 2, 3, 4],
    );
    assert_eq!(
        repo.insert_related(
            "first",
            2,
            &works(&[2, 6, 6, 7, 8, 9, 10, 11, 12, 13, 14]),
            NOW + 1
        )
        .unwrap(),
        8
    );
    assert_eq!(
        ids(&repo, "first"),
        vec![1, 2, 6, 7, 8, 9, 10, 11, 12, 13, 3, 4]
    );
    assert_eq!(
        repo.read().items("first", 2, 1).unwrap()[0]["recommendedFromTitle"],
        "work 2"
    );
    let batch = repo
        .append(
            "first",
            RecommendationType::Illust,
            "page-2",
            &works(&[7, 15]),
            Some("page-3"),
            NOW + 2,
        )
        .unwrap();
    assert_eq!(batch.item_count, 13);
    let replay = repo
        .append(
            "first",
            RecommendationType::Illust,
            "page-2",
            &works(&[16]),
            None,
            NOW + 3,
        )
        .unwrap();
    assert_eq!(replay.next_cursor.as_deref(), Some("page-3"));
    assert_eq!(replay.item_count, 13);
    assert!(
        repo.append(
            "first",
            RecommendationType::Illust,
            "stale",
            &works(&[17]),
            None,
            NOW + 3
        )
        .is_err()
    );
    assert_eq!(
        repo.append(
            "first",
            RecommendationType::Illust,
            "page-3",
            &[],
            Some("page-2"),
            NOW + 3
        )
        .unwrap()
        .next_cursor,
        None
    );
    tx.commit().unwrap();
    let positions = conn
        .prepare("SELECT position FROM recommendation_items ORDER BY position")
        .unwrap()
        .query_map([], |row| row.get::<_, i64>(0))
        .unwrap()
        .collect::<Result<Vec<_>, _>>()
        .unwrap();
    assert_eq!(positions, (0..13).collect::<Vec<_>>());
}

#[test]
fn account_isolation_artist_roll_and_prune() {
    let mut conn = setup();
    let tx = conn.transaction().unwrap();
    let a = HistoryWrite::new(&tx, 1);
    let b = HistoryWrite::new(&tx, 2);
    create(&a, "artist1", RecommendationType::Artist, NOW - 2, &[1]);
    create(
        &a,
        "illustration",
        RecommendationType::Illust,
        NOW - 1,
        &[2],
    );
    create(
        &b,
        "other-account",
        RecommendationType::Artist,
        NOW - 3,
        &[3],
    );
    create(&a, "artist2", RecommendationType::Artist, NOW, &[4]);
    a.roll_artist("artist2").unwrap();
    assert_eq!(a.read().list(&[], None, 0, 30).unwrap().len(), 2);
    assert!(a.read().batch("artist1").unwrap().is_none());
    assert!(b.read().batch("other-account").unwrap().is_some());
    assert!(!b.delete("artist2").unwrap());
    assert!(b.read().items("artist2", 0, 10).unwrap().is_empty());
    assert!(
        b.append(
            "artist2",
            RecommendationType::Artist,
            "page-2",
            &works(&[50]),
            None,
            NOW
        )
        .is_err()
    );
    assert!(a.read().archive(NOW).unwrap().deleted.contains("artist1"));
    a.prune(Retention::new(1, 0), NOW).unwrap();
    assert_eq!(a.read().list(&[], None, 0, 30).unwrap().len(), 1);
    assert!(
        !a.read()
            .archive(NOW)
            .unwrap()
            .deleted
            .contains("illustration")
    );
    assert!(b.read().batch("other-account").unwrap().is_some());
}

#[test]
fn archive_never_exports_snapshots_or_cursors_and_deletions_win() {
    let mut conn = setup();
    let tx = conn.transaction().unwrap();
    let repo = HistoryWrite::new(&tx, 1);
    create(
        &repo,
        "local-batch",
        RecommendationType::Illust,
        NOW - 10,
        &[1, 2],
    );
    let mut remote = RecommendationArchive::default();
    remote.batches.push(SyncedBatch {
        id: "remote-batch".into(),
        kind: RecommendationType::Novel,
        created_at: NOW - 5,
        updated_at: NOW - 1,
        works: vec![2, 3],
    });
    let archive = repo.merge_archive(remote.clone(), NOW).unwrap();
    let wire = serde_json::to_string(&archive).unwrap();
    assert!(!wire.contains("page-2"));
    assert!(!wire.contains("work 1"));
    assert_eq!(
        repo.read().items("remote-batch", 0, 1).unwrap()[0]["type"],
        SYNCED_RECOMMENDATION_PLACEHOLDER
    );
    assert_eq!(repo.hydrate("remote-batch", &works(&[2])).unwrap(), 1);
    assert_eq!(
        repo.read().items("remote-batch", 0, 1).unwrap()[0]["title"],
        "work 2"
    );
    repo.delete("remote-batch").unwrap();
    let merged = repo.merge_archive(remote, NOW).unwrap();
    assert!(merged.deleted.contains("remote-batch"));
    assert!(repo.read().batch("remote-batch").unwrap().is_none());
    assert_eq!(
        repo.read()
            .batch("local-batch")
            .unwrap()
            .unwrap()
            .next_cursor
            .as_deref(),
        Some("page-2")
    );
    repo.clear(None, NOW).unwrap();
    let replay = repo.merge_archive(archive, NOW + 1).unwrap();
    assert!(replay.batches.is_empty());
    assert_eq!(replay.cleared_through, NOW);
}
