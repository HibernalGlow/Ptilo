use std::path::PathBuf;
use std::time::Instant;

use ptilo_engine::VendorPixivService;
use serde_json::json;

#[tokio::test]
#[ignore = "live Pixiv network verification for artwork 85761382"]
async fn live_verify_ugoira_85761382() {
    let out_dir = PathBuf::from("/tmp/ugoira_85761382");
    let db_dir = out_dir.join("db");
    let _ = std::fs::remove_dir_all(&db_dir);
    std::fs::create_dir_all(&db_dir).expect("create db_dir");

    let src_dir = PathBuf::from("/Users/glow/.freya/projects/ptilo/database");
    for name in ["ptilo_rust.db", "ptilo_rust.db-wal", "ptilo_rust.db-shm"] {
        let src = src_dir.join(name);
        if src.exists() {
            std::fs::copy(&src, db_dir.join(name)).expect("copy db file");
        }
    }

    let svc = VendorPixivService::with_db_path(&db_dir.join("ptilo_rust.db"))
        .expect("open VendorPixivService");

    // 1. Fetch real illust detail for 85761382
    let detail = svc
        .dispatch_json("illustration.detail", &json!({ "illustId": 85761382u64 }))
        .await
        .expect("illustration.detail 85761382");
    let summary = &detail["data"]["summary"];
    println!(
        "DETAIL title={:?} author={:?} type={:?} size={}x{}",
        summary["title"].as_str().unwrap_or(""),
        summary["authorName"].as_str().unwrap_or(""),
        summary["type"].as_str().unwrap_or(""),
        summary["width"].as_u64().unwrap_or(0),
        summary["height"].as_u64().unwrap_or(0),
    );
    assert_eq!(summary["type"].as_str(), Some("ugoira"));
    std::fs::write(
        out_dir.join("detail.json"),
        serde_json::to_string_pretty(&detail["data"]).unwrap(),
    )
    .expect("write detail.json");

    // 2. Fetch real ugoira metadata (proves wrapped {"ugoira_metadata": ...} fix!)
    let meta = svc
        .dispatch_json(
            "illustration.ugoira_metadata",
            &json!({ "illustId": 85761382u64 }),
        )
        .await
        .expect("illustration.ugoira_metadata 85761382");
    let zip_url = meta["data"]["zipUrl"].as_str().unwrap_or("");
    let frame_count = meta["data"]["frames"]
        .as_array()
        .map(Vec::len)
        .unwrap_or(0);
    println!("UGOIRA_META zipUrl={zip_url} frameCount={frame_count}");
    assert!(!zip_url.is_empty(), "zipUrl must not be empty");
    assert!(frame_count > 1, "ugoira must have multiple frames");

    // 3. Resolve ugoira GIF end-to-end
    let t0 = Instant::now();
    let gif_res = svc
        .dispatch_json(
            "illustration.ugoira_resolve_gif",
            &json!({
                "illustId": 85761382u64,
                "cacheDir": out_dir.to_string_lossy(),
            }),
        )
        .await
        .expect("illustration.ugoira_resolve_gif 85761382");
    let elapsed_ms = t0.elapsed().as_millis();
    let gif_path = gif_res["data"]["gifPath"].as_str().unwrap_or("");
    let size_bytes = gif_res["data"]["sizeBytes"].as_u64().unwrap_or(0);
    println!(
        "UGOIRA_GIF path={gif_path} sizeBytes={size_bytes} elapsedMs={elapsed_ms}"
    );
    let gif_bytes = std::fs::read(gif_path).expect("read resolved gif");
    assert!(gif_bytes.starts_with(b"GIF8"), "must be valid GIF header");
    assert!(gif_bytes.len() > 10_000, "gif must contain real frame data");

    // 4. Download preview thumbnail for real UI screenshot tests
    if let Some(preview_url) = summary["previewUrl"].as_str()
        && !preview_url.is_empty()
    {
        let img_res = svc
            .dispatch_json(
                "media.fetch_image",
                &json!({
                    "url": preview_url,
                    "cacheDir": out_dir.to_string_lossy(),
                }),
            )
            .await
            .expect("media.fetch_image preview");
        if let Some(cached_path) = img_res["path"].as_str() {
            std::fs::copy(cached_path, out_dir.join("preview.jpg")).expect("copy preview.jpg");
            println!("PREVIEW_IMG copied from {cached_path}");
        }
    }
}
