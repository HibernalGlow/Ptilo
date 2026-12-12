use super::*;

#[test]
fn pawchive_endpoints_and_media_classifier_match_prisma_contract() {
    let base = pawchive_default_base();
    let thumb = thumbnail_url_for(ExternalSiteEngine::Pawchive, &base, "/ab/cd/abcdef1234.png");
    assert!(thumb.ends_with("/thumbnail/data/ab/cd/abcdef1234.png"));
    let dl = file_download_url_for(
        ExternalSiteEngine::Pawchive,
        &base,
        "/ab/cd/abcdef1234.png",
        "my art.png",
        "",
    );
    assert!(dl.ends_with("/data/ab/cd/abcdef1234.png?f=my+art.png"));
    assert_eq!(classify_file_type("/a/b/clip.mp4", ""), "video");
    assert_eq!(classify_file_type("/a/b/pack.zip", ""), "archive");
    assert_eq!(classify_file_type("/a/b/voice.flac", ""), "audio");
    assert_eq!(classify_file_type("/a/b/anim.gif", ""), "gif");
    assert_eq!(classify_file_type("/a/b/img.webp", ""), "photo");
}

#[test]
fn pawchive_post_mapper_dedups_files_and_extracts_cloud_links() {
    let base = pawchive_default_base();
    let cloud = format!("{}/file/abc123", https_host(&["mega", "nz"]));
    let raw = json!({
        "id": "99001",
        "service": "fanbox",
        "user": "artist42",
        "title": "Rhine Concept Pack",
        "content": format!("<p>Full PSD on {cloud}</p>"),
        "file": { "name": "cover.png", "path": "/aa/bb/aabb1122.png" },
        "attachments": [
            { "name": "cover.png", "path": "/aa/bb/aabb1122.png" },
            { "name": "bonus.zip", "path": "/cc/dd/ccdd3344.zip" }
        ],
        "tags": ["ptilopsis", "fanbox"]
    });
    let mapped = map_post_json(
        &raw,
        ExternalSiteEngine::Pawchive,
        "pawchive",
        &base,
        "fanbox",
        "",
    )
    .expect("mapped post");
    assert_eq!(mapped.native_id, "fanbox:artist42:99001");
    assert_eq!(mapped.attachments.len(), 3);
    assert_eq!(mapped.page_urls.len(), 1);
    assert!(
        mapped
            .preview_url
            .ends_with("/thumbnail/data/aa/bb/aabb1122.png")
    );
    assert_eq!(
        mapped.media_headers.get("Referer").map(String::as_str),
        Some(format!("{base}/").as_str())
    );
}

#[test]
fn pawchive_creator_ranking_prioritizes_exact_and_prefix_matches() {
    let base = pawchive_default_base();
    let raw = json!([
        { "id": "1", "service": "fanbox", "name": "alpha_owl", "favorited": 500 },
        { "id": "2", "service": "patreon", "name": "owl", "favorited": 10 },
        { "id": "3", "service": "fanbox", "name": "owl_studio", "favorited": 100 }
    ]);
    let ranked = parse_and_rank_creators(&raw, "pawchive", &base, None, "owl", 1, 10);
    assert_eq!(ranked.len(), 3);
    assert_eq!(ranked[0]["name"], "owl");
    assert_eq!(ranked[1]["name"], "owl_studio");
    assert_eq!(ranked[2]["name"], "alpha_owl");
}
