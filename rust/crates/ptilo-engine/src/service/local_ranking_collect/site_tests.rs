use super::*;
use crate::search_presets_and_ranking as ranking;
use std::io::{BufRead, BufReader, Write};
use std::net::TcpListener;
use std::path::Path;

fn fixture(pages: Vec<Value>) -> (String, std::thread::JoinHandle<Vec<String>>) {
    let server = TcpListener::bind("127.0.0.1:0").unwrap();
    let base = format!("http://{}", server.local_addr().unwrap());
    let handle = std::thread::spawn(move || {
        let mut requests = vec![];
        for page in pages {
            let (mut socket, _) = server.accept().unwrap();
            let mut reader = BufReader::new(&socket);
            let mut lines = String::new();
            loop {
                let n = reader.read_line(&mut lines).unwrap();
                if n == 0 || lines.ends_with("\r\n\r\n") {
                    break;
                }
            }
            requests.push(lines);
            let body = page.to_string();
            write!(socket,"HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",body.len(),body).unwrap();
        }
        requests
    });
    (base, handle)
}

fn post(id: i32) -> Value {
    json!({"id":id,"rating":"g","tag_string":"si_(arknights)","score":12,
        "created_at":"2026-12-16T00:00:00Z","file_url":format!("/media/{id}.jpg")})
}

async fn save(s: &VendorPixivService, source: &str) -> Value {
    s.dispatch_json(
        "search.presets.save",
        &json!({"preset":{
            "id":"p","providerId":source,"query":"si_(arknights)","hideAi":true,
            "minBookmarks":1,"startDate":"2026-12-15"
        }}),
    )
    .await
    .unwrap()["data"]
        .clone()
}

#[tokio::test]
async fn local_ranking_uses_site_pagination_resume_and_rebind() {
    let s = VendorPixivService::with_db_path(Path::new(":memory:")).unwrap();
    assert_eq!(save(&s, "booru.danbooru").await["providerId"], "danbooru");
    let mut ai = post(103);
    ai["tag_string"] = json!("ai_generated");
    let mut early = post(104);
    early["created_at"] = json!("2025-01-01");
    let mut low = post(105);
    low["score"] = json!(0);
    let (url, server) = fixture(vec![
        json!((1..=100).map(post).collect::<Vec<_>>()),
        json!([post(100), post(101), ai, early, low]),
    ]);
    let mut args = json!({"presetId":"p","maxPages":1,"query":"wrong","sourceId":"danbooru",
        "credentials":{"customBaseUrl":url,"username":"fixture","apiKey":"test-only","allowNsfw":true}});
    let first = s
        .dispatch_json("local_ranking.collect", &args)
        .await
        .unwrap();
    let run = &first["data"]["run"];
    assert_eq!(run["status"], "PARTIAL");
    assert_eq!(first["data"]["totalCount"], 100);
    args["autoResumeRunId"] = run["id"].clone();
    let next = s
        .dispatch_json("local_ranking.collect", &args)
        .await
        .unwrap();
    assert_eq!(next["data"]["totalCount"], 101);
    assert_eq!(next["data"]["collectedThisRun"], 1);
    assert_eq!(next["data"]["run"]["pages"], 2);
    assert_eq!(next["data"]["run"]["status"], "COMPLETED");
    let requests = server.join().unwrap();
    assert!(requests[0].contains("/posts.json?tags=si_%28arknights%29"));
    assert!(requests[0].to_lowercase().contains("authorization: basic "));
    assert!(requests[1].contains("&page=2&"));
    assert_eq!(save(&s, "gelbooru").await["collectedCount"], 0);
    assert!(
        s.dispatch_json("local_ranking.collect", &args)
            .await
            .is_err()
    );
    let pid = json!({"presetId":"p"});
    assert!(
        s.dispatch_json("local_ranking.run.status", &pid)
            .await
            .unwrap()["data"]["run"]
            .is_null()
    );
    let mut gel = post(101);
    gel["created_at"] = json!("Wed Dec 16 11:20:00 +0000 2026");
    gel["rating"] = json!("general");
    let (url, server) = fixture(vec![json!({"post":[gel]})]);
    let collected=s.dispatch_json("local_ranking.collect",&json!({"presetId":"p","sourceId":"gelbooru","credentials":{"customBaseUrl":url,"userId":"123","apiKey":"test-only"}})).await.unwrap();
    let req = server.join().unwrap();
    assert!(req[0].contains("page=dapi"));
    assert!(req[0].contains("pid=0"));
    assert!(req[0].contains("user_id=123"));
    assert_eq!(collected["data"]["totalCount"], 1);
    let row = &collected["data"]["items"][0];
    assert_eq!(row["sourceId"], "gelbooru");
    assert_eq!(row["nativeId"], "101");
    assert!(
        row["createDate"]
            .as_str()
            .unwrap()
            .starts_with("2026-12-16")
    );
    assert!(
        row["originalUrl"]
            .as_str()
            .unwrap()
            .ends_with("/media/101.jpg")
    );
    assert!(!row.to_string().contains("test-only"));
    assert_eq!(save(&s, "danbooru").await["collectedCount"], 101);
    s.dispatch_json("local_ranking.clear", &pid).await.unwrap();
    assert_eq!(save(&s, "gelbooru").await["collectedCount"], 1);
}

#[tokio::test]
async fn local_ranking_stops_repeated_pages() {
    let s = VendorPixivService::with_db_path(Path::new(":memory:")).unwrap();
    save(&s, "danbooru").await;
    let page = json!((1..=100).map(post).collect::<Vec<_>>());
    let (base, server) = fixture(vec![page.clone(), page]);
    let args = json!({"presetId":"p","baseUrl":base,"maxPages":2});
    let res = s
        .dispatch_json("local_ranking.collect", &args)
        .await
        .unwrap();
    assert_eq!(server.join().unwrap().len(), 2);
    assert_eq!(res["data"]["totalCount"], 100);
    assert_eq!(res["data"]["run"]["autoResume"], false);
    assert_eq!(res["data"]["run"]["reason"], "coverage_incomplete");
}

#[test]
fn local_ranking_sync_isolates_opaque_ids_and_headers() {
    let db = rusqlite::Connection::open_in_memory().unwrap();
    db.execute_batch(ranking::SEARCH_PRESETS_AND_RANKING_SQL)
        .unwrap();
    let preset = json!({"id":"p","query":"q","providerId":"pawchive"});
    ranking::upsert_search_preset(&db, &preset, 1).unwrap();
    let item = json!({"presetId":"p","sourceId":"pawchive","nativeId":"service:user:42",
        "mediaHeaders":{"Referer":"https://example.test/","Cookie":"test-only","Authorization":"test-only"}});
    assert_eq!(
        ranking::restore_preset_collected_works_sync(&db, &json!([item]), 2).unwrap(),
        1
    );
    let rows = ranking::load_all_preset_collected_works_sync(&db).unwrap();
    assert_eq!(rows[0]["nativeId"], "service:user:42");
    assert_eq!(rows[0]["mediaHeaders"].as_object().unwrap().len(), 1);
    assert!(!rows[0].to_string().contains("test-only"));
    let saved = ranking::upsert_search_preset(&db, &json!({"id":"p","query":"q"}), 3).unwrap();
    assert_eq!(saved["providerId"], "pawchive");
    assert_eq!(saved["collectedCount"], 1);
    assert!(
        ranking::upsert_search_preset(&db, &json!({"query":"q","providerId":"all_prisma"}), 4)
            .is_err()
    );
}

#[tokio::test]
async fn multi_site_preset_resumes_each_site_and_interleaves_before_paging() {
    let s = VendorPixivService::with_db_path(Path::new(":memory:")).unwrap();
    let saved = s.dispatch_json("search.presets.save",&json!({"preset":{
        "id":"m","providerId":"danbooru","providerIds":["danbooru","gelbooru","booru.danbooru"],
        "query":"sky blue"
    }})).await.unwrap();
    assert_eq!(
        saved["data"]["providerIds"],
        json!(["danbooru", "gelbooru"])
    );
    let (url, server) = fixture(vec![
        json!((1..=100).map(post).collect::<Vec<_>>()),
        json!([post(101)]),
    ]);
    let args = json!({"presetId":"m","maxPages":1,"sourceId":"danbooru","credentials":{"customBaseUrl":url}});
    let first = s
        .dispatch_json("local_ranking.collect", &args)
        .await
        .unwrap();
    let mut gel = post(1);
    gel["rating"] = json!("general");
    let (url, gel_server) = fixture(vec![json!({"post":[gel,post(2)]})]);
    let second = s
        .dispatch_json(
            "local_ranking.collect",
            &json!({"presetId":"m","sourceId":"gelbooru","credentials":{"customBaseUrl":url}}),
        )
        .await
        .unwrap();
    assert_ne!(first["data"]["run"]["id"], second["data"]["run"]["id"]);
    let next = s
        .dispatch_json("local_ranking.collect", &args)
        .await
        .unwrap();
    assert_eq!(next["data"]["run"]["pages"], 2);
    let requests = server.join().unwrap();
    assert!(requests[0].contains("sky") && requests[0].contains("blue"));
    assert!(requests[1].contains("&page=2&"));
    assert!(gel_server.join().unwrap()[0].contains("sky"));
    let mixed = json!({"presetId":"m","sourceId":"all_prisma","limit":3,"offset":1});
    let page = s.dispatch_json("local_ranking.list", &mixed).await.unwrap();
    assert_eq!(page["data"]["totalCount"], 103);
    assert_eq!(page["data"]["items"][0]["sourceId"], "gelbooru");
    assert_eq!(page["data"]["items"][1]["sourceId"], "danbooru");
    assert_eq!(page["data"]["items"][2]["sourceId"], "gelbooru");
    assert!(
        s.dispatch_json(
            "local_ranking.list",
            &json!({"presetId":"m","sourceId":"pixiv"})
        )
        .await
        .is_err()
    );
    assert_eq!(
        s.dispatch_json(
            "local_ranking.list",
            &json!({"presetId":"m","sourceId":"booru.danbooru"})
        )
        .await
        .unwrap()["data"]["totalCount"],
        101
    );
    assert!(
        s.dispatch_json("local_ranking.collect", &mixed)
            .await
            .is_err()
    );
    s.dispatch_json(
        "local_ranking.clear",
        &json!({"presetId":"m","sourceId":"gelbooru"}),
    )
    .await
    .unwrap();
    assert_eq!(
        s.dispatch_json("local_ranking.list", &mixed).await.unwrap()["data"]["totalCount"],
        101
    );
}
