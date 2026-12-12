use super::*;
use ptilo_storage::recommendation_history_repo::Lookup;

const NOW: i64 = 1_800_000_000_000;

pub(super) fn setup() -> Connection {
    let conn = Connection::open_in_memory().unwrap();
    conn.execute_batch("CREATE TABLE ptilo_accounts (userId INTEGER,accessToken TEXT,refreshToken TEXT,isActive INTEGER);
        INSERT INTO ptilo_accounts VALUES (1,'a','r',1),(2,'b','r',0);
        CREATE TABLE ptilo_settings_kv (key TEXT PRIMARY KEY,value TEXT);").unwrap();
    ptilo_storage::recommendation_history_repo::migrate(&conn).unwrap();
    conn
}

fn rpc(conn: &Connection, method: &str, params: Value) -> Value {
    dispatch(conn, method, &params, NOW).unwrap()["data"].clone()
}

#[test]
fn account_switch_rejects_late_save_and_keeps_previous_batch() {
    let conn = setup();
    let page = json!({"accountId":1,"recommendationType":"illust","items":[{"id":10}],"nextCursor":"next"});
    let batch = rpc(&conn, "save_page", page.clone());
    conn.execute_batch("UPDATE ptilo_accounts SET isActive=(userId=2)")
        .unwrap();
    assert!(dispatch(&conn, "save_page", &page, NOW).is_err());
    assert_eq!(
        rpc(
            &conn,
            "latest",
            json!({"accountId":2,"recommendationType":"illust"})
        ),
        Value::Null
    );
    conn.execute_batch("UPDATE ptilo_accounts SET isActive=(userId=1)")
        .unwrap();
    assert_eq!(
        rpc(
            &conn,
            "latest",
            json!({"accountId":1,"recommendationType":"illust"})
        ),
        batch
    );
    let detail = rpc(
        &conn,
        "detail",
        json!({"accountId":1,"batchId":batch["id"]}),
    );
    assert_eq!(detail["items"][0]["id"], 10);
}

#[test]
fn lookup_handles_utc_precision_and_numeric_ids() {
    for (text, start, duration) in [
        ("2026-01-01", 1_767_225_600_000, 86_400_000),
        ("2026-01-01 00:00 UTC", 1_767_225_600_000, 60_000),
        ("2026-01-01T00:00:00", 1_767_225_600_000, 1_000),
        ("1767225600", 1_767_225_600_000, 1_000),
        ("1767225600123", 1_767_225_600_123, 1),
    ] {
        assert!(
            matches!(lookup::parse(text).unwrap(),Lookup::CreatedBetween(a,b) if a==start && b-a==duration),
            "{text}"
        );
    }
    assert!(matches!(lookup::parse("#1234567890").unwrap(),Lookup::IdPrefix(s) if s=="1234567890"));
    for invalid in ["123", "2026-02-30", "123456789", "bad%prefix"] {
        assert!(lookup::parse(invalid).is_err());
    }
}

#[test]
fn shaft_import_is_idempotent_even_after_clear() {
    let conn = setup();
    let key = "recmd-illust#1#ceui.pixiv.api.model.HomeIllustResponse";
    let text = format!(
        "{}\n{}",
        json!({"v":1,"savedAt":NOW-100,"cursor":"cursor"}),
        json!({"illusts":[{"id":11}],"ranking_illusts":[{"id":99}]})
    );
    let args = json!({"accountId":1,"fileName":key,"text":text});
    let imported = rpc(&conn, "import_shaft", args.clone());
    assert_eq!(imported["status"], "imported");
    assert_eq!(imported["batch"]["itemCount"], 1);
    assert_eq!(imported["batch"]["lastFetchedAt"], Value::Null);
    rpc(&conn, "clear", json!({"accountId":1}));
    assert_eq!(
        rpc(&conn, "import_shaft", args)["status"],
        "already_imported"
    );
}

#[test]
fn open_applies_cmp_retention_defaults_and_respects_saved_policy() {
    let mut conn = setup();
    assert_eq!(
        rpc(&conn, "retention", json!({"accountId":1})),
        json!({"maxBatches":500,"maxAgeDays":0})
    );
    let day = 86_400_000;
    let old = dispatch(
        &conn,
        "save_page",
        &json!({"accountId":1,"recommendationType":"novel","items":[{"id":10,"title":"Old"}]}),
        NOW - 90 * day,
    )
    .unwrap();
    let recent = rpc(
        &conn,
        "save_page",
        json!({"accountId":1,"recommendationType":"illust","items":[{"id":20}]}),
    );
    let other = {
        let tx = conn.transaction().unwrap();
        let other = HistoryWrite::new(&tx, 2)
            .create(
                NewBatch {
                    id: "other-account",
                    kind: RecommendationType::Illust,
                    time: NOW - 90 * day,
                    last_fetched: None,
                    cursor: None,
                    source: "pixiv",
                    import_key: None,
                },
                &[json!({"id":30})],
            )
            .unwrap()
            .unwrap();
        tx.commit().unwrap();
        other
    };
    assert_eq!(
        rpc(&conn, "open", json!({"accountId":1}))["entries"]
            .as_array()
            .unwrap()
            .len(),
        2
    );
    conn.execute(
        "INSERT INTO ptilo_settings_kv VALUES ('browsing.recommendationHistoryMaxAgeDays','7')",
        [],
    )
    .unwrap();
    let opened = rpc(&conn, "open", json!({"accountId":1}));
    assert_eq!(opened["entries"][0]["batch"]["id"], recent["id"]);
    assert_eq!(opened["entries"].as_array().unwrap().len(), 1);
    assert!(
        History::new(&conn, 1)
            .batch(old["data"]["id"].as_str().unwrap())
            .unwrap()
            .is_none()
    );
    assert!(History::new(&conn, 2).batch(&other.id).unwrap().is_some());
}

#[test]
fn locator_crosses_media_lenses_but_clear_is_type_scoped() {
    let conn = setup();
    let novel = rpc(
        &conn,
        "save_page",
        json!({"accountId":1,"recommendationType":"novel","items":[{"id":10,"textLength":88,"coverUrl":"cover"}]}),
    );
    let manga = rpc(
        &conn,
        "save_page",
        json!({"accountId":1,"recommendationType":"manga","items":[{"id":20}],"nextCursor":"remote"}),
    );
    let args = json!({"accountId":1,"types":["illust","manga","artist"]});
    assert_eq!(
        rpc(&conn, "list", args.clone())["entries"][0]["batch"]["id"],
        manga["id"]
    );
    let result = rpc(
        &conn,
        "list",
        json!({"accountId":1,"types":["illust"],"query":novel["id"]}),
    );
    assert_eq!(result["entries"][0]["preview"][0]["width"], 88);
    assert_eq!(result["entries"][0]["preview"][0]["previewUrl"], "cover");
    assert_eq!(
        rpc(
            &conn,
            "detail",
            json!({"accountId":1,"batchId":manga["id"]})
        )["canContinue"],
        false
    );
    rpc(&conn, "clear", args);
    assert!(
        rpc(&conn, "list", json!({"accountId":1,"types":["manga"]}))["entries"]
            .as_array()
            .unwrap()
            .is_empty()
    );
    assert_eq!(
        rpc(
            &conn,
            "detail",
            json!({"accountId":1,"batchId":novel["id"]})
        )["batch"]["id"],
        novel["id"]
    );
}
