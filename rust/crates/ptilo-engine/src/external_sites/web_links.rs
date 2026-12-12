use serde_json::{Value, json};

use super::{ExternalSiteEngine, https_host};

/// Canonical browser web link builder (BooruFlow `web_links.rs` parity)
/// covering all 17 `ExternalSiteEngine` variants.
pub fn build_canonical_web_links(
    engine: ExternalSiteEngine,
    source_id: &str,
    base_url: &str,
    post_id: Option<&str>,
    tag: Option<&str>,
    artist: Option<&str>,
    creator_service: Option<&str>,
) -> Value {
    let effective = if base_url.trim().is_empty() {
        engine.default_base_url(source_id)
    } else {
        base_url.trim().trim_end_matches('/').to_string()
    };
    let enc =
        |s: &str| -> String { url::form_urlencoded::byte_serialize(s.trim().as_bytes()).collect() };
    let nozomi_base = https_host(&["nozomi", "la"]);
    let sankaku_web = https_host(&["chan", "sankakucomplex", "com"]);

    let post_url = post_id.filter(|s| !s.trim().is_empty()).map(|pid| {
        let pid = pid.trim();
        match engine {
            ExternalSiteEngine::Danbooru
            | ExternalSiteEngine::E621
            | ExternalSiteEngine::Hybooru => {
                format!("{effective}/posts/{pid}")
            }
            ExternalSiteEngine::Moebooru => format!("{effective}/post/show/{pid}"),
            ExternalSiteEngine::Gelbooru => {
                format!("{effective}/index.php?page=post&s=view&id={pid}")
            }
            ExternalSiteEngine::Wallhaven => format!("{effective}/w/{pid}"),
            ExternalSiteEngine::AnimePictures => {
                let web = effective.replace("api.anime-pictures.net", "anime-pictures.net");
                format!("{web}/posts/{pid}")
            }
            ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
                let svc = creator_service.unwrap_or("fanbox").trim();
                if let Some(a) = artist.filter(|s| !s.trim().is_empty()) {
                    format!("{effective}/{svc}/user/{}/post/{pid}", a.trim())
                } else {
                    format!("{effective}/posts?q={}", enc(pid))
                }
            }
            ExternalSiteEngine::Zerochan => format!("{effective}/{pid}"),
            ExternalSiteEngine::Sankaku => format!("{sankaku_web}/posts/{pid}"),
            ExternalSiteEngine::Philomena => format!("{effective}/images/{pid}"),
            ExternalSiteEngine::Szurubooru => format!("{effective}/post/{pid}"),
            ExternalSiteEngine::Hydrus => format!("{effective}/get_files/file?file_id={pid}"),
            ExternalSiteEngine::Shimmie2 => format!("{effective}/post/view/{pid}"),
            ExternalSiteEngine::Eshuushuu => format!("{effective}/image/{pid}/"),
            ExternalSiteEngine::Nozomi => format!("{nozomi_base}/post/{pid}.html"),
            ExternalSiteEngine::Rule34Us => format!("{effective}/index.php?r=posts/view&id={pid}"),
            ExternalSiteEngine::Paheal => format!("{effective}/post/view/{pid}"),
            ExternalSiteEngine::Arena => format!("https://www.are.na/block/{pid}"),
            ExternalSiteEngine::Fapello => match pid.rsplit_once(':') {
                Some((slug, m)) if !slug.is_empty() => format!("{effective}/{slug}/{m}/"),
                Some((_, m)) => format!("https://fapello.is/post/{m}"),
                None => format!("https://fapello.is/post/{pid}"),
            },
        }
    });

    let tag_url = tag.filter(|s| !s.trim().is_empty()).map(|t| {
        let e = enc(t);
        match engine {
            ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621 => {
                format!("{effective}/posts?tags={e}")
            }
            ExternalSiteEngine::Moebooru => format!("{effective}/post?tags={e}"),
            ExternalSiteEngine::Gelbooru => {
                format!("{effective}/index.php?page=post&s=list&tags={e}")
            }
            ExternalSiteEngine::Wallhaven => format!("{effective}/search?q={e}"),
            ExternalSiteEngine::AnimePictures => {
                let web = effective.replace("api.anime-pictures.net", "anime-pictures.net");
                format!("{web}/posts?search_tag={e}")
            }
            ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
                format!("{effective}/posts?q={e}")
            }
            ExternalSiteEngine::Zerochan => format!("{effective}/{e}"),
            ExternalSiteEngine::Sankaku => format!("{sankaku_web}/?tags={e}"),
            ExternalSiteEngine::Philomena => format!("{effective}/search?q={e}"),
            ExternalSiteEngine::Szurubooru => format!("{effective}/posts/query={e}"),
            ExternalSiteEngine::Hydrus => format!("{effective}/get_files/search_files?tags={e}"),
            ExternalSiteEngine::Shimmie2 => format!("{effective}/post/list/{e}/1"),
            ExternalSiteEngine::Eshuushuu => format!("{effective}/tags/?search={e}"),
            ExternalSiteEngine::Nozomi => format!("{nozomi_base}/search.html?{e}#1"),
            ExternalSiteEngine::Hybooru => format!("{effective}/posts?query={e}"),
            ExternalSiteEngine::Rule34Us => format!("{effective}/index.php?r=posts/index&q={e}"),
            ExternalSiteEngine::Paheal => format!("{effective}/post/list/{e}/1"),
            ExternalSiteEngine::Arena => format!("https://www.are.na/search/{e}"),
            ExternalSiteEngine::Fapello => format!("{effective}/tags/{e}/"),
        }
    });

    let artist_url = artist.filter(|s| !s.trim().is_empty()).map(|a| {
        let e = enc(a);
        match engine {
            ExternalSiteEngine::Pawchive | ExternalSiteEngine::CreatorArchive => {
                let svc = creator_service.unwrap_or("fanbox").trim();
                format!("{effective}/{svc}/user/{}", a.trim())
            }
            ExternalSiteEngine::Danbooru | ExternalSiteEngine::E621 => {
                format!("{effective}/artists?search[name]={e}")
            }
            _ => tag_url
                .clone()
                .unwrap_or_else(|| format!("{effective}/posts?tags={e}")),
        }
    });

    json!({
        "sourceId": source_id,
        "engine": engine,
        "baseUrl": effective,
        "homeUrl": effective,
        "postUrl": post_url,
        "tagUrl": tag_url,
        "artistUrl": artist_url,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn canonical_web_links_cover_classic_and_longtail_engines() {
        let links = build_canonical_web_links(
            ExternalSiteEngine::Danbooru,
            "booru.danbooru",
            "https://board.example",
            Some("888"),
            Some("ptilopsis"),
            Some("lm7"),
            None,
        );
        assert_eq!(links["postUrl"], "https://board.example/posts/888");
        assert_eq!(
            links["tagUrl"],
            "https://board.example/posts?tags=ptilopsis"
        );

        let shimmie = build_canonical_web_links(
            ExternalSiteEngine::Shimmie2,
            "booru.shimmie2",
            "https://shimmie.example",
            Some("77"),
            Some("owl"),
            None,
            None,
        );
        assert_eq!(shimmie["postUrl"], "https://shimmie.example/post/view/77");
        assert_eq!(shimmie["tagUrl"], "https://shimmie.example/post/list/owl/1");
    }
}
