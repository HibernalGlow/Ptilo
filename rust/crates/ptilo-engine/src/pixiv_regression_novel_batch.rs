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
