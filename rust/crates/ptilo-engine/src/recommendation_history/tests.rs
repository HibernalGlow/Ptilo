use super::*;
use ptilo_storage::recommendation_history_repo::Lookup;

const NOW: i64 = 1_800_000_000_000;

fn setup() -> Connection {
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
