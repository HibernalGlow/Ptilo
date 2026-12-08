use std::path::PathBuf;

use super::*;
use crate::LocalEngine;

struct Temp(PathBuf);
impl Drop for Temp {
    fn drop(&mut self) {
        let _ = std::fs::remove_dir_all(&self.0);
    }
}

#[test]
fn quick_review_import_is_read_only_on_sources_and_idempotent() {
    let tmp =
        Temp(std::env::temp_dir().join(format!("ptilo-review-import-{}", rand::random::<u64>())));
    std::fs::create_dir(&tmp.0).unwrap();
    let room = tmp.0.join("source.db");
    let snapshot = tmp.0.join("state.json");
    let target = tmp.0.join("target.db");
    Connection::open(&room).unwrap().execute_batch(
        "CREATE TABLE ptilo_behavior_events(accountId, workId, workType, eventType, occurredAt, pageCount);
         CREATE TABLE ptilo_browse_history(workId, workType, title, authorId, authorName, coverUrl, visitedAt);
         INSERT INTO ptilo_behavior_events VALUES
           (7,1,'artwork','RECALL_READ',10,1), (7,1,'artwork','RECALL_READ',15,1),
           (7,2,'manga','WORK_VIEW',11,9), (7,3,'illust','RECALL_READ',12,1),
           (7,4,'illust','RECALL_READ',13,1), (7,5,'illust','RECALL_SKIP',14,1),
           (8,1,'artwork','RECALL_READ',15,1), (8,2,'novel','WORK_VIEW',16,1);
         INSERT INTO ptilo_browse_history VALUES
           (1,'illust','old title',3,'A','cover',10), (2,'manga','old manga',3,'A','cover',11);",
    ).unwrap();
    std::fs::write(&snapshot, json!({"accounts":{"7":{
        "works":[{"workId":2,"status":"VIEWED","seenPages":[3]}, {"workId":4,"status":"SKIPPED"}],
        "novels":[{"workId":2,"status":"READ"}]
    }}}).to_string()).unwrap();
    let engine = LocalEngine::open(&target).unwrap();
    engine
        .try_dispatch("history.add", &json!({"workId":1,"title":"newer title"}))
        .unwrap();
    engine
        .try_dispatch(
            "quick_review.save",
            &json!({"accountId":7,"state":{
                "preferences":{"batchSize":6}, "batchHistory":[{"id":"keep", "workIds":["3"]}],
                "batchHistoryIndex":0, "statuses":{"3":"unread"}, "resetTombstones":{"3":20},
            }}),
        )
        .unwrap();
    let source_before = std::fs::read(&room).unwrap();
    let target_before = std::fs::read(&target).unwrap();
    let preview = import_read_marks(&target, Some(&room), Some(&snapshot), true, true).unwrap();
    assert_eq!(std::fs::read(&target).unwrap(), target_before);
    assert_eq!(
        preview["accounts"][0],
        json!({"accountId":7,"illustrationsMarkedRead":1,
        "novelsMarkedRead":1,"illustrationPagesAdded":2,"novelPagesAdded":0})
    );
    assert_eq!(preview["browseHistoryAdded"], 1);
    let live = import_read_marks(&target, Some(&room), Some(&snapshot), false, true).unwrap();
    assert_eq!(live["accounts"], preview["accounts"]);
    assert_eq!(live["browseHistoryAdded"], preview["browseHistoryAdded"]);
    assert_eq!(std::fs::read(&room).unwrap(), source_before);
    let load = |id| {
        engine
            .try_dispatch("quick_review.load", &json!({"accountId":id}))
            .unwrap()
            .unwrap()["data"]["state"]
            .clone()
    };
    let state = load(7);
    assert_eq!(
        state["statuses"],
        json!({"1":"read", "2":"viewed", "3":"unread"})
    );
    assert_eq!(state["seenPages"]["2"], json!([0, 3]));
    assert_eq!(state["novelStatuses"]["2"], "read");
    assert_eq!(state["preferences"]["batchSize"], 6);
    assert_eq!(state["batchHistory"][0]["id"], "keep");
    assert_eq!(load(8)["statuses"], json!({"1":"read"}));
    let history = engine
        .try_dispatch("history.list", &json!({}))
        .unwrap()
        .unwrap()["data"]
        .clone();
    assert_eq!(history[0]["title"], "newer title");
    assert_eq!(history[1]["pageCount"], 9);
    let repeat = import_read_marks(&target, Some(&room), Some(&snapshot), false, true).unwrap();
    assert_eq!(repeat["browseHistoryAdded"], 0);
    assert_eq!(repeat["accounts"][0]["illustrationsMarkedRead"], 0);
    assert_eq!(repeat["accounts"][0]["illustrationPagesAdded"], 0);
    assert_eq!(repeat["accounts"][0]["novelsMarkedRead"], 0);
    assert_eq!(load(7), state);
}
