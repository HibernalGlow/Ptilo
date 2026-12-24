use super::*;

#[tokio::test]
async fn novel_download_batch_preserves_success_and_reports_failed_chapters() {
    let mut fixture = Fixture::launch(vec![
        ok(
            "/webview/v2/novel?id=2&viewer_version=20221031",
            Some("Bearer saved"),
            r#"<script>Object.defineProperty(window, 'pixiv', {value: {"novel":{"title":"First","text":"Full chapter"}}});</script>"#,
        ),
        ok(
            "/v2/novel/detail?novel_id=2",
            Some("Bearer saved"),
            r#"{"novel":{"id":2,"title":"First"}}"#,
        ),
        ok(
            "/webview/v2/novel?id=3&viewer_version=20221031",
            Some("Bearer saved"),
            r#"<script>Object.defineProperty(window, 'pixiv', {value: {"novel":{"title":"Failed","text":" "}}});</script>"#,
        ),
        ok(
            "/v2/novel/detail?novel_id=3",
            Some("Bearer saved"),
            r#"{"novel":{"id":3,"title":"Failed"}}"#,
        ),
    ]).await;
    let service = fixture.service();
    save(&service, 5, "saved").await;
    let result = data(
        &service,
        "download.novels",
        json!({
            "mode":"individual", "format":"epub", "outputDir":fixture.path.join("books"),
            "items":[{"id":"2","title":"First"},{"id":"3","title":"Failed"}]
        }),
    )
    .await;
    assert_eq!(result["completedCount"], 1);
    assert_eq!(result["failed"][0]["id"], "3");
    let file = std::fs::File::open(result["files"][0].as_str().unwrap()).unwrap();
    let mut archive = zip::ZipArchive::new(file).unwrap();
    let mut content = String::new();
    std::io::Read::read_to_string(
        &mut archive.by_name("OEBPS/chapter_0001.xhtml").unwrap(),
        &mut content,
    )
    .unwrap();
    assert!(content.contains("Full chapter"));
    let tasks = data(&service, "tasks.list", json!({})).await;
    let tasks = tasks.as_array().unwrap();
    assert!(
        tasks
            .iter()
            .any(|task| task["nativeId"] == "novel:2" && task["status"] == "completed")
    );
    assert!(
        tasks
            .iter()
            .any(|task| task["nativeId"] == "novel:3" && task["status"] == "failed")
    );
    fixture.verify().await;
}

#[tokio::test]
async fn novel_download_series_caches_responses_until_force_refresh() {
    let mut fixture = Fixture::launch(vec![
        ok(
            "/v2/novel/series?series_id=88",
            Some("Bearer saved"),
            r#"{"novel_series_detail":{"id":88,"title":"Cached Series","content_count":2,"total_character_count":1500,"is_concluded":true,"user":{"id":12,"name":"Writer"}},"novels":[{"id":101,"title":"Ch 1","text_length":700,"series":{"id":88,"title":"Cached Series","content_order":"1"}},{"id":102,"title":"Ch 2","text_length":800,"series":{"id":88,"title":"Cached Series","content_order":"2"}}],"next_url":null}"#,
        ),
        ok(
            "/v2/novel/series?series_id=88",
            Some("Bearer saved"),
            r#"{"novel_series_detail":{"id":88,"title":"Cached Series v2","content_count":2,"is_concluded":true},"novels":[{"id":101,"title":"Ch 1","series":{"id":88,"title":"Cached Series v2","content_order":"1"}}],"next_url":null}"#,
        ),
    ])
    .await;
    let service = fixture.service();
    save(&service, 5, "saved").await;

    let first = data(&service, "novel.series", json!({"seriesId": 88})).await;
    assert_eq!(first["cached"], false);
    assert_eq!(first["seriesTitle"], "Cached Series");
    assert_eq!(first["authorName"], "Writer");
    assert_eq!(first["isConcluded"], true);
    assert_eq!(first["items"].as_array().unwrap().len(), 2);

    let second = data(&service, "novel.series", json!({"seriesId": 88})).await;
    assert_eq!(second["cached"], true);
    assert_eq!(second["seriesTitle"], "Cached Series");

    let refreshed = data(
        &service,
        "novel.series",
        json!({"seriesId": 88, "forceRefresh": true}),
    )
    .await;
    assert_eq!(refreshed["cached"], false);
    assert_eq!(refreshed["seriesTitle"], "Cached Series v2");
    fixture.verify().await;
}

#[tokio::test]
async fn novel_download_merge_per_series_fast_text_and_skip_failed() {
    let mut fixture = Fixture::launch(vec![
        ok(
            "/webview/v2/novel?id=201&viewer_version=20221031",
            Some("Bearer saved"),
            r#"<script>Object.defineProperty(window, 'pixiv', {value: {"novel":{"title":"A1","text":"Alpha chapter 1"}}});</script>"#,
        ),
        ok(
            "/webview/v2/novel?id=202&viewer_version=20221031",
            Some("Bearer saved"),
            r#"<script>Object.defineProperty(window, 'pixiv', {value: {"novel":{"title":"A2","text":"   "}}});</script>"#,
        ),
        ok(
            "/webview/v2/novel?id=301&viewer_version=20221031",
            Some("Bearer saved"),
            r#"<script>Object.defineProperty(window, 'pixiv', {value: {"novel":{"title":"B1","text":"Beta chapter 1"}}});</script>"#,
        ),
    ])
    .await;
    let service = fixture.service();
    save(&service, 5, "saved").await;

    let result = data(
        &service,
        "download.novels",
        json!({
            "mode": "merge_per_series",
            "format": "txt",
            "skipFailed": true,
            "fastTextOnly": true,
            "concurrency": 1,
            "outputDir": fixture.path.join("books"),
            "items": [
                {"id": "201", "title": "A1", "authorName": "AuthorA", "seriesId": 10, "seriesTitle": "Series Alpha"},
                {"id": "202", "title": "A2", "authorName": "AuthorA", "seriesId": 10, "seriesTitle": "Series Alpha"},
                {"id": "301", "title": "B1", "authorName": "AuthorB", "seriesId": 20, "seriesTitle": "Series Beta"}
            ]
        }),
    )
    .await;
    assert_eq!(result["completedCount"], 2);
    assert_eq!(result["mergedBooks"], 2);
    assert_eq!(result["skippedCount"], 1);
    assert_eq!(result["failed"][0]["id"], "202");
    let files = result["files"].as_array().unwrap();
    assert_eq!(files.len(), 2);
    let alpha = std::fs::read_to_string(files[0].as_str().unwrap()).unwrap();
    let beta = std::fs::read_to_string(files[1].as_str().unwrap()).unwrap();
    assert!(alpha.contains("Alpha chapter 1"));
    assert!(!alpha.contains("Beta chapter 1"));
    assert!(beta.contains("Beta chapter 1"));
    fixture.verify().await;
}

#[tokio::test]
async fn novel_download_illust_series_loads_in_episode_order_with_cache() {
    let mut fixture = Fixture::launch(vec![ok(
        "/v1/illust/series?series_id=55&filter=for_ios",
        Some("Bearer saved"),
        r#"{"illust_series_detail":{"id":55,"title":"Manga Saga","series_work_count":2,"user":{"id":7,"name":"Mangaka"}},"illusts":[{"id":902,"title":"Ep 2","type":"manga","page_count":8,"width":800,"height":1200,"user":{"id":7,"name":"Mangaka"},"tags":[],"image_urls":{}},{"id":901,"title":"Ep 1","type":"manga","page_count":6,"width":800,"height":1200,"user":{"id":7,"name":"Mangaka"},"tags":[],"image_urls":{}}],"next_url":null}"#,
    )])
    .await;
    let service = fixture.service();
    save(&service, 5, "saved").await;

    let first = data(&service, "illust.series", json!({"seriesId": 55})).await;
    assert_eq!(first["cached"], false);
    assert_eq!(first["seriesTitle"], "Manga Saga");
    let items = first["items"].as_array().unwrap();
    assert_eq!(items.len(), 2);
    assert_eq!(items[0]["id"], 901);
    assert_eq!(items[1]["id"], 902);

    let second = data(&service, "illust.series", json!({"seriesId": 55})).await;
    assert_eq!(second["cached"], true);
    fixture.verify().await;
}
