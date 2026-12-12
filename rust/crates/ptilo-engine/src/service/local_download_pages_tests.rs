use super::*;
use serde_json::json;

#[tokio::test]
async fn preserves_published_originals_and_rejects_empty_pages() {
    let root = std::env::temp_dir().join(format!("ptilo-shared-publish-{}", std::process::id()));
    let path = root.join("42_p0.jpg");
    assert!(publish_shared_page(&path, b"").await.is_err());
    assert_eq!(publish_shared_page(&path, b"first").await.unwrap(), 5);
    assert_eq!(publish_shared_page(&path, b"second").await.unwrap(), 5);
    assert_eq!(tokio::fs::read(&path).await.unwrap(), b"first");
    let mut contents = tokio::fs::read_dir(&root).await.unwrap();
    assert_eq!(contents.next_entry().await.unwrap().unwrap().path(), path);
    assert!(contents.next_entry().await.unwrap().is_none());
    tokio::fs::remove_dir_all(root).await.unwrap();
}

#[tokio::test]
async fn reuses_only_complete_original_pages_in_their_own_slots() {
    let root = std::env::temp_dir().join(format!("ptilo-local-pages-{}", std::process::id()));
    tokio::fs::create_dir(&root).await.unwrap();
    tokio::fs::write(root.join("42_p0.jpg"), b"original")
        .await
        .unwrap();
    tokio::fs::write(root.join("42_p1.png.part"), b"partial")
        .await
        .unwrap();
    tokio::fs::write(root.join("42_p2.jpg"), b"").await.unwrap();
    tokio::fs::write(root.join("99_p1.png"), b"other work")
        .await
        .unwrap();
    let urls = [json!("a.jpg"), json!("b.png"), json!("c.jpg")];
    let pages = find_local_download_pages(&root, 42, &urls).await;
    tokio::fs::remove_dir_all(&root).await.unwrap();
    assert_eq!(
        pages,
        vec![
            Some(root.join("42_p0.jpg").to_string_lossy().into_owned()),
            None,
            None
        ]
    );
}
