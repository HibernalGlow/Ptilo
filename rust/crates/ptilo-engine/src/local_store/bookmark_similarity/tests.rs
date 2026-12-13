use super::*;
use image::{ImageFormat, RgbImage};
use std::io::Cursor;

fn sample(reverse: bool, fmt: ImageFormat) -> String {
    let image = RgbImage::from_fn(144, 128, |x, y| {
        let l = if ((x / 16 + y / 24) % 2 == 0) ^ reverse {
            220
        } else {
            20
        };
        image::Rgb([l, (x + y) as u8, l])
    });
    let mut data = Cursor::new(Vec::new());
    image.write_to(&mut data, fmt).unwrap();
    STANDARD.encode(data.into_inner())
}
fn call(e: &LocalEngine, op: &str, p: Value) -> Value {
    e.try_dispatch(&format!("bookmark_similarity.{op}"), &p)
        .unwrap()
        .unwrap()["data"]
        .clone()
}
fn item(work: &str, page: u64) -> Value {
    json!({"scope":"user","source":"pixiv","work":work,"page":page,"image":sample(false,ImageFormat::Png)})
}
#[test]
fn reencoded_across_sources_and_reopen() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("test.db");
    let e = LocalEngine::open(&path).unwrap();
    let a = call(&e, "index", item("42", 0))["id"].clone();
    let mut next = item("42", 0);
    next["source"] = json!("danbooru");
    next["image"] = json!(sample(false, ImageFormat::Jpeg));
    let row = call(&e, "index", next.clone());
    assert_eq!(row["matches"], 1);
    let mut decision = json!({"scope":"user","a":a,"b":row["id"],"decision":"group"});
    call(&e, "decide", decision.clone());
    drop(e);
    let e = LocalEngine::open(&path).unwrap();
    assert_eq!(call(&e, "index", next)["unchanged"], true);
    assert_eq!(
        call(&e, "list", json!({"scope":"user","mode":"group"}))["items"][0]["decision"],
        "group"
    );
    for (action, count) in [
        ("left", 1),
        ("right", 1),
        ("unrelated", 2),
        ("both", 2),
        ("pending", 2),
    ] {
        decision["decision"] = json!(action);
        call(&e, "decide", decision.clone());
        let list = call(&e, "list", json!({"scope":"user","mode":"library"}));
        assert_eq!(list["items"].as_array().unwrap().len(), count);
        assert_eq!(list["pending"], if action == "pending" { 1 } else { 0 });
    }
}
#[test]
fn siblings_never_pair_but_each_can_match_another_work() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    for page in [2, 0, 1] {
        assert_eq!(call(&e, "index", item("work", page))["matches"], 0);
    }
    let list = call(&e, "list", json!({"scope":"user","mode":"library"}));
    assert_eq!(list["pending"], 0);
    assert_eq!(list["indexed"], 3);
    assert_eq!(call(&e, "index", item("another", 0))["matches"], 3);
    let mut other = item("work", 1);
    other["source"] = json!("other");
    assert_eq!(call(&e, "index", other)["matches"], 4);
    assert_eq!(call(&e, "list", json!({"scope":"user"}))["pending"], 7);
}

#[test]
fn legacy_siblings_clear_only_pending_and_undo_does_not_requeue() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    call(&e, "list", json!({"scope":"user"}));
    e.lock_conn()
        .unwrap()
        .execute_batch(
            "INSERT INTO bm_image(scope,source,work,page,title,version,hash,thumb) VALUES
         ('user','site','A',0,'',1,X'01',X'01'),('user','site','A',1,'',1,X'01',X'01'),
         ('user','site','A',2,'',1,X'01',X'01'),('user','site','B',0,'',1,X'01',X'01'),
         ('other','site','A',0,'',1,X'01',X'01'),('other','site','A',1,'',1,X'01',X'01');
         INSERT INTO bm_pair VALUES (1,2,0,'pending'),(2,3,0,'group'),(1,4,1,'pending'),
          (3,4,0,'left'),(5,6,0,'pending');",
        )
        .unwrap();
    assert!(
        run(
            &e,
            "decide",
            &json!({"scope":"user","a":1,"b":2,"decision":"group"})
        )
        .is_err()
    );
    for _ in 0..2 {
        let list = call(&e, "list", json!({"scope":"user"}));
        assert_eq!(list["indexed"], 4);
        assert_eq!(list["pending"], 1);
        assert_eq!(list["items"][0]["b"], 4);
        assert_eq!(
            call(&e, "list", json!({"scope":"user","mode":"resolved"}))["items"]
                .as_array()
                .unwrap()
                .len(),
            2
        );
    }
    call(
        &e,
        "decide",
        json!({"scope":"user","a":2,"b":3,"decision":"pending"}),
    );
    let conn = e.lock_conn().unwrap();
    let remaining: Vec<i64> = conn
        .prepare("SELECT a FROM bm_pair ORDER BY a")
        .unwrap()
        .query_map([], |r| r.get(0))
        .unwrap()
        .collect::<rusqlite::Result<_>>()
        .unwrap();
    assert_eq!(remaining, [1, 3, 5]);
}

#[test]
fn accounts_pages_and_cleanup() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    call(&e, "index", item("A", 0));
    let mut other = item("A", 1);
    other["image"] = json!(sample(true, ImageFormat::Png));
    assert_eq!(call(&e, "index", other)["matches"], 0);
    let mut hidden = item("X", 0);
    hidden["scope"] = json!("other");
    assert_eq!(call(&e, "index", hidden)["matches"], 0);
    assert_eq!(call(&e, "index", item("B", 0))["matches"], 1);
    let listed = call(&e, "list", json!({"scope":"user"}));
    let mut wrong = listed["items"][0].clone();
    wrong["scope"] = json!("other");
    assert!(run(&e, "decide", &wrong).is_err());
    assert_eq!(
        call(
            &e,
            "remove",
            json!({"scope":"user","source":"pixiv","work":"A"})
        )["removed"],
        2
    );
    let list = call(&e, "list", json!({"scope":"user"}));
    assert_eq!(list["indexed"], 1);
    assert_eq!(list["pending"], 0);
}
#[test]
fn groups_merge_and_split_only_on_human_decisions() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    for work in ["A", "B", "C"] {
        call(&e, "index", item(work, 0));
    }
    let decide = |a, b, d| {
        call(
            &e,
            "decide",
            json!({"scope":"user","a":a,"b":b,"decision":d}),
        )
    };
    let library = || call(&e, "list", json!({"scope":"user","mode":"library"}))["items"].clone();
    assert_eq!(library().as_array().unwrap().len(), 3);
    decide(1, 2, "group");
    decide(2, 3, "group");
    assert_eq!(library().as_array().unwrap().len(), 1);
    let members = library()[0]["members"].clone();
    assert_eq!(members.as_array().unwrap().len(), 3);
    let result = call(
        &e,
        "list",
        json!({"scope":"user","mode":"members","ids":members}),
    );
    assert_eq!(result["items"].as_array().unwrap().len(), 3);
    decide(2, 3, "pending");
    assert_eq!(library().as_array().unwrap().len(), 2);
}

#[test]
fn pixiv_notices_skip_only_the_affected_pages_and_retry_on_recovery() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    let notice = "/common/images/limit_unknown_360.png";
    let mut unavailable = item("A", 1);
    unavailable["path"] = json!(notice);
    unavailable["image"] = Value::Null;
    assert_eq!(call(&e, "index", unavailable)["skipped"], "placeholder");
    call(&e, "index", item("A", 0));
    let lookup = |path| {
        call(
            &e,
            "cached",
            json!({"scope":"user","source":"pixiv","work":"A","paths":["/cover",path]}),
        )
    };
    assert_eq!(
        lookup(notice),
        json!({"pages":[0],"skippedPages":[1],"invalidPages":[]})
    );
    assert_eq!(
        lookup("/common/images/limit_mypixiv_360.png")["skippedPages"],
        json!([1])
    );
    assert_eq!(
        lookup("/normal/limit_unknown_360.png")["skippedPages"],
        json!([])
    );
    assert_eq!(call(&e, "index", item("A", 1))["matches"], 0);
    call(&e, "index", item("B", 0));
    call(
        &e,
        "decide",
        json!({"scope":"user","a":2,"b":3,"decision":"group"}),
    );
    let mut a = item("A", 1);
    a["path"] = json!(notice);
    assert_eq!(call(&e, "index", a.clone())["matches"], 0);
    assert_eq!(
        call(&e, "list", json!({"scope":"user","mode":"group"}))["items"][0]["a"],
        2
    );
    a["source"] = json!("other");
    assert_eq!(call(&e, "index", a)["matches"], 3);
}

#[test]
#[ignore = "requires the public Pixiv access notice rendered by matcher v1"]
fn pixiv_notice_v1_upgrade_and_stale_decision() {
    let png = std::fs::read(std::env::var("PTILO_NOTICE_PNG").unwrap()).unwrap();
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    let (thumb, hash) = matcher::thumbnail(&png).unwrap();
    assert!(placeholder::known("pixiv", &hash, &thumb));
    let mut no_path = item("X", 0);
    no_path["image"] = json!(STANDARD.encode(&png));
    assert_eq!(call(&e, "index", no_path)["skipped"], "placeholder");
    {
        let conn = e.lock_conn().unwrap();
        for (id, scope) in [(1, "user"), (2, "user"), (3, "other"), (4, "user")] {
            conn.execute(
                "INSERT INTO bm_image(id,scope,source,work,page,title,version,hash,thumb)
                VALUES(?,?,'pixiv',?,0,'',1,?,?)",
                params![
                    id,
                    scope,
                    id,
                    hash,
                    if id == 4 { &b"collision"[..] } else { &png[..] }
                ],
            )
            .unwrap();
        }
        conn.execute_batch(
            "INSERT INTO bm_pair VALUES(1,2,0,'pending'),(1,4,0,'group');
            INSERT INTO bm_image_revision VALUES(1,X'0011');",
        )
        .unwrap();
    }
    assert!(
        run(
            &e,
            "decide",
            &json!({"scope":"user","a":1,"b":2,"decision":"group"})
        )
        .is_err()
    );
    for _ in 0..2 {
        let list = call(&e, "list", json!({"scope":"user","mode":"resolved"}));
        assert_eq!(list["indexed"], 1);
        assert_eq!(list["pending"], 0);
        assert_eq!(list["items"], json!([]));
    }
    let conn = e.lock_conn().unwrap();
    for (table, n) in [("bm_image", 2), ("bm_pair", 0), ("bm_image_revision", 0)] {
        assert_eq!(
            conn.query_row(&format!("SELECT count(*) FROM {table}"), [], |row| row
                .get::<_, i64>(0))
                .unwrap(),
            n
        );
    }
}

#[test]
fn bookmark_similarity_pixiv_missing_page_does_not_shift_later_pages() {
    let detail = serde_json::from_value(json!({"illust":{
        "id":42,"title":"pages","page_count":3,"tags":[],
        "meta_pages":[{"image_urls":{"original":"/42_p0.png"}},{},{"image_urls":{"original":"/42_p2.png"}}]
    }})).unwrap();
    let mapped = crate::mapper::map_illust_detail(&detail);
    assert_eq!(mapped["pageSlots"], json!(["/42_p0.png", "", "/42_p2.png"]));
    assert_eq!(mapped["pageUrls"], json!(["/42_p0.png", "/42_p2.png"]));
}

#[test]
fn pixiv_mismatched_paths_never_index() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    let cached = call(
        &e,
        "cached",
        json!({"scope":"user","source":"pixiv","work":"42",
        "paths":["/42_p0.png","/42_p0_master1200.jpg","/42_p2.jpg","/99_p3.png","/42_p0.png"]}),
    );
    assert_eq!(cached["invalidPages"], json!([1, 3, 4]));
    let mut page = item("42", 1);
    page["path"] = json!("/original/42_p0.jpg");
    assert!(run(&e, "index", &page).is_err());
    assert_eq!(call(&e, "list", json!({"scope":"user"}))["indexed"], 0);
    page["path"] = json!("/original/42_p1.jpg");
    assert_eq!(call(&e, "index", page)["matches"], 0);
}

#[test]
fn malformed_input_keeps_existing_record() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    call(&e, "index", item("A", 0));
    let mut bad = item("A", 0);
    bad["image"] = json!("abcd");
    assert!(run(&e, "index", &bad).is_err());
    assert_eq!(call(&e, "list", json!({"scope":"user"}))["indexed"], 1);
}

#[test]
fn cached_pair_decisions_agree_with_czkawka() {
    let mut plain = Cursor::new(Vec::new());
    RgbImage::new(96, 96)
        .write_to(&mut plain, ImageFormat::Png)
        .unwrap();
    let plain = STANDARD.encode(plain.into_inner());
    let png = sample(false, ImageFormat::Png);
    for (left, right) in [
        (png.clone(), png.clone()),
        (png.clone(), sample(false, ImageFormat::Jpeg)),
        (png, sample(true, ImageFormat::Png)),
        (plain.clone(), plain),
    ] {
        let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
        let mut a = item("A", 0);
        let mut b = item("B", 0);
        let (x, _) = matcher::thumbnail(&STANDARD.decode(&left).unwrap()).unwrap();
        let (y, _) = matcher::thumbnail(&STANDARD.decode(&right).unwrap()).unwrap();
        let expected = matcher::confirm(&x, &y).unwrap();
        a["image"] = json!(left);
        b["image"] = json!(right);
        call(&e, "index", a);
        assert_eq!(call(&e, "index", b)["matches"], u64::from(expected));
    }
}

#[test]
fn cached_pages_respect_scope_source_path_and_algorithm() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    let mut a = item("A", 0);
    a["path"] = json!("/original.png");
    call(&e, "index", a);
    call(&e, "index", item("A", 2));
    let pages = |scope, source, path| {
        call(
            &e,
            "cached",
            json!({"scope":scope,"source":source,"work":"A","paths":[path]}),
        )["pages"]
            .clone()
    };
    assert_eq!(pages("user", "pixiv", "/original.png"), json!([0, 2]));
    assert_eq!(pages("user", "pixiv", "/revision.png"), json!([2]));
    assert_eq!(pages("user", "elsewhere", "/original.png"), json!([]));
    assert_eq!(pages("elsewhere", "pixiv", "/original.png"), json!([]));
    e.lock_conn()
        .unwrap()
        .execute("UPDATE bm_image SET version=0 WHERE page=2", [])
        .unwrap();
    assert_eq!(pages("user", "pixiv", "/original.png"), json!([0]));
    call(
        &e,
        "remove",
        json!({"scope":"user","source":"pixiv","work":"A"}),
    );
    assert_eq!(pages("user", "pixiv", "/original.png"), json!([]));
    let count: i64 = e
        .lock_conn()
        .unwrap()
        .query_row("SELECT count(*) FROM bm_image_revision", [], |row| {
            row.get(0)
        })
        .unwrap();
    assert_eq!(count, 0);
}

#[test]
fn old_database_upgrades_in_place_without_reindexing_pages() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("upgrade.db");
    {
        let e = LocalEngine::open(&path).unwrap();
        call(&e, "index", item("A", 0));
        call(&e, "index", item("B", 0));
        call(
            &e,
            "decide",
            json!({"scope":"user","a":1,"b":2,"decision":"group"}),
        );
        let mut other = item("C", 0);
        other["scope"] = json!("elsewhere");
        call(&e, "index", other);
        e.lock_conn()
            .unwrap()
            .execute_batch(
                "DROP INDEX bm_image_fingerprint;
             DROP INDEX bm_image_scope;
             DROP INDEX bm_pair_queue;",
            )
            .unwrap();
    }
    for _ in 0..2 {
        let e = LocalEngine::open(&path).unwrap();
        let library = call(&e, "list", json!({"scope":"user","mode":"library"}));
        assert_eq!(library["indexed"], 2);
        assert_eq!(library["pending"], 0);
        assert_eq!(library["items"][0]["members"], json!([2, 1]));
        assert_eq!(call(&e, "index", item("A", 0))["unchanged"], true);
        let other = call(&e, "list", json!({"scope":"elsewhere","mode":"resolved"}));
        assert_eq!(other["indexed"], 1);
        assert_eq!(other["items"], json!([]));
        let conn = e.lock_conn().unwrap();
        let indexes: i64 = conn
            .query_row(
                "SELECT count(*) FROM sqlite_master WHERE type='index' AND name IN
            ('bm_image_fingerprint','bm_image_scope','bm_pair_queue')",
                [],
                |r| r.get(0),
            )
            .unwrap();
        assert_eq!(indexes, 3);
    }
    let e = LocalEngine::open(&path).unwrap();
    assert_eq!(call(&e, "index", item("C", 0))["matches"], 2);
}

#[test]
fn queue_pages_preserve_ties_decision_filters_and_scope() {
    let e = LocalEngine::open(std::path::Path::new(":memory:")).unwrap();
    call(&e, "list", json!({"scope":"user"}));
    e.lock_conn().unwrap().execute_batch(
        "WITH RECURSIVE ids(i) AS (VALUES(1) UNION ALL SELECT i+1 FROM ids WHERE i < 20)
         INSERT INTO bm_image(id,scope,source,work,page,title,version,hash,thumb)
         SELECT i,CASE WHEN i>18 THEN 'elsewhere' ELSE 'user' END,'site',i,0,'',1,X'00',X'01' FROM ids;
         INSERT INTO bm_pair(a,b,distance,decision)
         SELECT id,17,id%2,CASE WHEN id%2=0 THEN 'both' ELSE 'unrelated' END FROM bm_image WHERE id<17;
         INSERT INTO bm_pair(a,b,distance,decision) VALUES
           (1,18,7,'group'),(2,18,0,'pending'),(19,20,0,'both');"
    ).unwrap();
    let page = |mode, offset| {
        call(
            &e,
            "list",
            json!({"scope":"user","mode":mode,"offset":offset}),
        )
    };
    let first = page("resolved", 0);
    let next = page("resolved", 12);
    assert_eq!(first["pending"], 1);
    assert_eq!(first["hasNext"], true);
    assert_eq!(next["hasNext"], false);
    let ids: Vec<_> = [&first, &next]
        .into_iter()
        .flat_map(|p| p["items"].as_array().unwrap())
        .map(|pair| pair["a"].as_i64().unwrap())
        .collect();
    assert_eq!(
        ids,
        [1, 2, 4, 6, 8, 10, 12, 14, 16, 1, 3, 5, 7, 9, 11, 13, 15]
    );
    assert_eq!(page("pending", 0)["items"][0]["a"], 2);
    assert_eq!(page("both", 0)["items"].as_array().unwrap().len(), 8);
    assert_eq!(page("library", 12)["items"][0]["id"], 6);
}

#[test]
fn hot_queries_use_covering_indexes_without_temp_sort() {
    let conn = Connection::open_in_memory().unwrap();
    conn.execute_batch(SCHEMA).unwrap();
    for (sql, index) in [
        (FINGERPRINTS, "bm_image_fingerprint"),
        (LIBRARY_IDS, "bm_image_scope"),
        (LIBRARY_EDGES, "bm_pair_queue"),
        (PENDING_COUNT, "bm_pair_queue"),
        (PAIR_PAGE, "bm_pair_queue"),
    ] {
        let mut stmt = conn.prepare(&format!("EXPLAIN QUERY PLAN {sql}")).unwrap();
        let mut rows = stmt.raw_query();
        let mut plan = Vec::new();
        while let Some(row) = rows.next().unwrap() {
            plan.push(row.get::<_, String>(3).unwrap());
        }
        assert!(
            plan.iter()
                .any(|s| s.contains(&format!("COVERING INDEX {index}"))),
            "{sql}: {plan:?}"
        );
        assert!(
            !plan.iter().any(|s| s.contains("TEMP B-TREE")),
            "{sql}: {plan:?}"
        );
    }
}
