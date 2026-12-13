use super::*;

const HEAD: &str = "/v1/user/bookmarks/illust?user_id=5&restrict=public";
const TAIL: &str = "/v1/user/bookmarks/illust?user_id=5&restrict=public&max_bookmark_id=99";
const PRIVATE: &str = "/v1/user/bookmarks/illust?user_id=5&restrict=private";
const AUTH: Option<&str> = Some("Bearer saved");
const EMPTY: &str = r#"{"illusts":[],"next_url":null}"#;
const PAGE: &str = r#"{"illusts":[{"id":202,"title":"Head","user":{"id":9,"name":"P"},"illust_ai_type":2,"x_restrict":1}],"next_url":"https://app-api.pixiv.net/v1/user/bookmarks/illust?max_bookmark_id=99"}"#;
const END: &str =
    r#"{"illusts":[{"id":101,"title":"Tail","user":{"id":9,"name":"P"}}],"next_url":null}"#;

#[tokio::test]
async fn mirror_full_then_auto_reopen_is_local_and_account_scoped() {
    let mut fixture = Fixture::launch(vec![
        ok(HEAD, AUTH, PAGE),
        ok(TAIL, AUTH, END),
        ok(PRIVATE, AUTH, EMPTY),
        ok(PRIVATE, AUTH, EMPTY),
    ])
    .await;
    let svc = fixture.service();
    save(&svc, 5, "saved").await;
    let auto = json!({"mode":"auto","restrict":"public","accountId":5});
    let sync = data(&svc, "mirror.sync", auto.clone()).await;
    assert_eq!(sync["shelves"][0]["action"], "full_sweep");
    let state = data(&svc, "mirror.state", json!({})).await;
    assert_eq!(state["status"], "READY");
    assert_eq!(state["totalCount"], 2);
    assert_eq!(state["scannedCount"], 2);
    assert_eq!(state["pages"], 2);
    assert!(state["firstCompletedAt"].as_i64().unwrap() > 0);
    let local = data(&svc, "mirror.query", json!({"filter":{"keyword":"tail"}})).await;
    assert_eq!(local["items"][0]["targetId"], 101);
    let again = data(&fixture.service(), "mirror.sync", auto).await;
    assert_eq!(again["shelves"][0]["action"], "fresh");
    let private = data(
        &svc,
        "mirror.sync",
        json!({"mode":"auto","restrict":"private"}),
    )
    .await;
    assert_eq!(private["shelves"][0]["action"], "cleared");
    fixture.verify().await;
    save(&svc, 6, "second").await;
    assert_eq!(data(&svc, "mirror.query", json!({})).await["totalCount"], 0);
    assert!(
        svc.dispatch_json("mirror.state", &json!({"accountId":5}))
            .await
            .is_err()
    );
    save(&svc, 5, "saved").await;
    assert_eq!(data(&svc, "mirror.query", json!({})).await["totalCount"], 2);
}

#[tokio::test]
async fn mirror_bad_cursor_keeps_rows_and_resumes_at_last_committed_page() {
    let mut fixture = Fixture::launch(vec![
        ok(HEAD, AUTH, PAGE),
        ok(TAIL, AUTH, PAGE),
        ok(TAIL, AUTH, END),
    ])
    .await;
    let svc = fixture.service();
    save(&svc, 5, "saved").await;
    data(
        &svc,
        "mirror.upsert_batch",
        json!({"items":[{"targetId":777}]}),
    )
    .await;
    let auto = json!({"mode":"auto","restrict":"public"});
    let report = data(&svc, "mirror.sync", auto.clone()).await;
    assert_eq!(report["shelves"][0]["action"], "error");
    let state = data(&svc, "mirror.state", json!({})).await;
    assert_eq!(state["nextBookmarkId"], 99);
    assert_eq!(state["status"], "ERROR");
    assert_eq!(state["firstCompletedAt"], 0);
    assert_eq!(state["totalCount"], 2);
    tokio::time::sleep(std::time::Duration::from_millis(3)).await;
    let reopened = fixture.service();
    let report = data(&reopened, "mirror.sync", auto).await;
    assert_eq!(report["shelves"][0]["action"], "full_sweep");
    let rows = data(&reopened, "mirror.query", json!({})).await;
    assert_eq!(rows["items"][0]["targetId"], 202);
    assert_eq!(rows["items"][1]["targetId"], 101);
    assert_eq!(rows["totalCount"], 2);
    fixture.verify().await;
}
