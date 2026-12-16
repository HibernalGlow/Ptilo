use super::*;

#[test]
fn preserves_sources_across_duplicates_and_more_results() {
    let hits = parse(r#"
    <table><tr><th>Your image</th></tr></table>
    <table><tr><td><a href="//danbooru.donmai.us/posts/7"><img src='/d.jpg'></a></td></tr>
    <tr><td>70% similarity</td></tr></table>
    <table><tr><td><a href="//danbooru.donmai.us/posts/7"><img src='/b.jpg' alt="Rating: g Tags: blue sky"></a></td></tr>
    <tr><td><a href="http://gelbooru.com/index.php?page=post&amp;s=view&amp;id=7">Gelbooru</a></td></tr>
    <tr><td>1280×960</td></tr><tr><td>96.4% similarity</td></tr></table>
    <table><a href="//zerochan.net/8"><img src='/z.jpg'></a>80% similarity</table>
    "#).unwrap();
    assert_eq!(hits.len(), 3);
    assert_eq!(hits[0].provider_id, "danbooru");
    assert_eq!(hits[0].tags, ["blue", "sky"]);
    assert_eq!(hits[1].provider_id, "gelbooru");
    assert_eq!(hits[1].original_id, "7");
    assert_eq!(
        hits[1].original_url,
        "https://gelbooru.com/index.php?page=post&s=view&id=7"
    );
    assert_eq!(hits[1].thumbnail_url, "https://iqdb.org/b.jpg");
    assert_eq!(hits[1].width, Some(1280));
    assert_eq!(hits[2].similarity, 80.0);
}

#[test]
fn distinguishes_no_results_from_errors() {
    assert!(parse("<th>No relevant matches</th>").unwrap().is_empty());
    assert!(parse("<div class='err'>Try later</div>").is_err());
    assert!(post("//other.org/posts/1").is_none());
    assert!(post("//danbooru.donmai.us/posts/new").is_none());
    assert!(post("//yande.re/post/show/987").is_some());
    assert!(post("//konachan.com/post/show/123").is_some());
    assert!(post("//e-shuushuu.net/image/54/").is_some());
    assert!(post("//anime-pictures.net/pictures/view_post/12").is_some());
    assert!(post("//chan.sankakucomplex.com/posts/abc123").is_some());
}

fn sample() -> Vec<u8> {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("image.png");
    image::RgbImage::from_fn(1024, 512, |x, y| {
        image::Rgb([(x / 4) as u8, (y / 2) as u8, 125])
    })
    .save(&path)
    .unwrap();
    thumbnail(&path).unwrap()
}

#[test]
fn resizes_and_encodes_as_jpeg() {
    let jpeg = sample();
    assert_eq!(
        image::guess_format(&jpeg).unwrap(),
        image::ImageFormat::Jpeg
    );
    assert_eq!(image::load_from_memory(&jpeg).unwrap().width(), 768);
}

#[tokio::test]
#[ignore = "uploads only a synthetic gradient to the public service"]
async fn public_iqdb_smoke() {
    let credentials = crate::external_sites::ExternalSiteCredentials::default();
    let client = crate::external_sites::build_http_client(&credentials, 35).unwrap();
    let hits = query(&client, sample()).await.unwrap();
    eprintln!("IQDB results: {}", hits.len());
    for hit in hits {
        assert!(hit.original_url.starts_with("https://"));
    }
}
