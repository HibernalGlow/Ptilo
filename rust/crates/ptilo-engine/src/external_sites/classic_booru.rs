//! Shared Danbooru, Gelbooru DAPI and Moebooru search / detail / discovery.
use super::{
    ExternalPostItem, ExternalSearchRequest, ExternalSearchResponse, ExternalSiteCredentials,
    ExternalSiteEngine as Engine, build_http_client, gelbooru_public,
    longtail_adapters::infer_file_type_from_url, web_links::build_canonical_web_links,
};
use crate::booru_client::{booru_rows, normalize_single_post};
use ptilo_contracts::PtiloError;
use ptilo_network::{BooruEngineKind as Kind, BooruQueryPlan, plan_booru_query};
use serde_json::{Value, json};
use url::Url;

fn kind(engine: Engine) -> Kind {
    match engine {
        Engine::Moebooru => Kind::Moebooru,
        Engine::Gelbooru => Kind::Gelbooru,
        _ => Kind::Danbooru,
    }
}

pub(super) fn rating(engine: Engine, value: &str) -> &'static str {
    match value.trim().to_ascii_lowercase().as_str() {
        "s" if engine == Engine::Danbooru => "sensitive",
        "g" | "general" | "s" | "safe" | "sfw" => "general",
        "sensitive" | "sketchy" => "sensitive",
        "q" | "questionable" => "questionable",
        "e" | "explicit" | "nsfw" | "r18" => "explicit",
        _ => "unknown",
    }
}

fn sort_tag(engine: Engine, sort: &str) -> Option<&'static str> {
    Some(match (engine, sort) {
        (Engine::Gelbooru, "score" | "popular_desc") => "sort:score:desc",
        (Engine::Gelbooru, "date_asc") => "sort:id:asc",
        (Engine::Gelbooru, "random") => "sort:random",
        (Engine::Gelbooru, "updated") => "sort:updated:desc",
        (Engine::Gelbooru, _) => return None,
        (Engine::Danbooru, "favorites") => "order:favcount",
        (Engine::Danbooru, "hot") => "order:rank",
        (_, "score" | "popular_desc") => "order:score",
        (_, "date_asc") => "order:id",
        (_, "random") => "order:random",
        _ => return None,
    })
}

fn query_plan(req: &ExternalSearchRequest) -> Result<BooruQueryPlan, PtiloError> {
    let mut tags: Vec<String> = if req.tags.is_empty() {
        req.query.split_whitespace().map(str::to_owned).collect()
    } else {
        req.tags
            .iter()
            .map(|t| t.trim().to_owned())
            .filter(|t| !t.is_empty())
            .collect()
    };
    let engine = kind(req.engine);
    // Never treat a remote operator as a literal tag in the local overflow filter.
    let is_operator = |t: &String| t.contains(':') || t.contains('*') || t.starts_with('~');
    let operators = tags.iter().filter(|t| is_operator(t)).count();
    let budget = engine.max_query_tags().unwrap_or(usize::MAX);
    if operators > budget {
        return Err(PtiloError::InvalidArgument {
            message: format!("too many remote operators (maximum {budget})"),
        });
    }
    let prefix = if req.engine == Engine::Gelbooru {
        "sort:"
    } else {
        "order:"
    };
    if let Some(tag) = sort_tag(req.engine, &req.sort)
        && operators < budget
        && !tags
            .iter()
            .any(|t| t.to_ascii_lowercase().starts_with(prefix))
    {
        tags.push(tag.into());
    }
    // An empty query is the site's latest feed, not an invalid tag search.
    if tags.len() > budget {
        tags.sort_by_key(|t| !is_operator(t));
    }
    // Keep the user's tags in the remote query if possible. Always recheck the
    // returned rating locally (including on mirrors ignoring the metatag).
    if tags.len() < budget
        && req.ratings.len() == 1
        && rating(req.engine, &req.ratings[0]) == "general"
        && !tags.iter().any(|t| {
            t.trim_start_matches('-')
                .to_ascii_lowercase()
                .starts_with("rating:")
        })
    {
        let safe = match req.engine {
            Engine::Moebooru => "rating:safe",
            Engine::Gelbooru
                if !matches!(req.source_id.trim_start_matches("booru."), "gelbooru") =>
            {
                "rating:safe"
            }
            _ => "rating:general",
        };
        tags.push(safe.into());
    }
    if tags.is_empty() {
        return Ok(BooruQueryPlan {
            remote_tags: vec![],
            local_post_filter_tags: vec![],
            requires_local_pool_emulation: false,
        });
    }
    plan_booru_query(engine, &tags)
}

fn with_credentials(
    mut request: reqwest::RequestBuilder,
    engine: Engine,
    creds: &ExternalSiteCredentials,
) -> reqwest::RequestBuilder {
    if !creds.cookie.trim().is_empty() {
        request = request.header("Cookie", creds.cookie.trim());
    }
    if !creds.api_key.is_empty() {
        match engine {
            Engine::Danbooru if !creds.username.is_empty() => {
                request = request.basic_auth(&creds.username, Some(&creds.api_key));
            }
            Engine::Gelbooru if !creds.user_id.is_empty() => {
                request =
                    request.query(&[("api_key", &creds.api_key), ("user_id", &creds.user_id)]);
            }
            _ => {}
        }
    }
    request
}

pub(super) async fn get_response(
    engine: Engine,
    url: &str,
    creds: &ExternalSiteCredentials,
) -> Result<reqwest::Response, PtiloError> {
    let client = build_http_client(creds, 20)?;
    let user_agent = creds.user_agent.trim();
    let request = client.get(url).header(
        "User-Agent",
        if user_agent.is_empty() {
            "Venire-Ptilo-Rust/1.0 (BooruFlow+Prisma)"
        } else {
            user_agent
        },
    );
    with_credentials(request, engine, creds)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("booru request failed: {}", e.without_url()),
        })
}

pub(super) async fn get_json(
    engine: Engine,
    url: &str,
    creds: &ExternalSiteCredentials,
) -> Result<Value, PtiloError> {
    read_json(get_response(engine, url, creds).await?).await
}

async fn read_json(resp: reqwest::Response) -> Result<Value, PtiloError> {
    if !resp.status().is_success() {
        return Err(PtiloError::Internal {
            message: format!("booru HTTP {}", resp.status().as_u16()),
        });
    }
    let raw: Value = resp.json().await.map_err(|e| PtiloError::Internal {
        message: format!("booru json parse failed: {}", e.without_url()),
    })?;
    if raw.get("success") == Some(&Value::Bool(false))
        || raw.get("error").is_some_and(|e| !e.is_null() && e != false)
    {
        return Err(PtiloError::Internal {
            message: "booru API rejected the request".into(),
        });
    }
    Ok(raw)
}

pub(super) fn resolve_media(base: &Url, value: &str) -> Option<String> {
    if value.trim().is_empty() {
        return None;
    }
    base.join(value)
        .ok()
        .filter(|u| matches!(u.scheme(), "http" | "https"))
        .map(Into::into)
}

fn gelbooru_paths(raw: &Value) -> Option<(String, String)> {
    let directory = raw.get("directory")?;
    let directory = directory
        .as_str()
        .map(str::to_owned)
        .or_else(|| directory.as_u64().map(|n| n.to_string()))?;
    let image = raw.get("image")?.as_str()?;
    if directory.is_empty()
        || !directory.bytes().all(|b| b.is_ascii_digit())
        || image.contains(['/', '\\', '?', '#'])
    {
        return None;
    }
    let (stem, _) = image.rsplit_once('.')?;
    Some((
        format!("images/{directory}/{image}"),
        format!("thumbnails/{directory}/thumbnail_{stem}.jpg"),
    ))
}

pub(super) fn map_post(
    engine: Engine,
    source: &str,
    base: &Url,
    raw: &Value,
) -> Option<ExternalPostItem> {
    let mut p = normalize_single_post(source, raw)?;
    if engine == Engine::Gelbooru
        && raw
            .get("file_url")
            .and_then(Value::as_str)
            .is_none_or(str::is_empty)
        && raw.get("fileUrl").is_none()
        && let Some((file, preview)) = gelbooru_paths(raw)
    {
        p.file_url = file;
        if p.preview_url.is_empty() {
            p.preview_url = preview;
        }
    }
    let file_url =
        resolve_media(base, &p.file_url).or_else(|| resolve_media(base, &p.preview_url))?;
    let primary_file_type = infer_file_type_from_url(&file_url);
    let preview_url = resolve_media(base, &p.preview_url)
        .filter(|url| infer_file_type_from_url(url) != "video")
        .unwrap_or_else(|| {
            if primary_file_type == "video" {
                String::new()
            } else {
                file_url.clone()
            }
        });
    let sample_url = resolve_media(base, &p.sample_url)
        .filter(|url| {
            let kind = infer_file_type_from_url(url);
            kind != "video" && kind != "gif"
        })
        .unwrap_or_default();
    let links = build_canonical_web_links(
        engine,
        source,
        base.as_str(),
        Some(&p.native_id),
        None,
        None,
        None,
    );
    Some(ExternalPostItem {
        source_id: p.source_id,
        native_id: p.native_id,
        title: p.title,
        author_id: p.author_name.clone(),
        author_name: p.author_name,
        author_avatar_url: String::new(),
        rating: rating(engine, &p.rating).into(),
        width: p.width,
        height: p.height,
        score: p.score,
        favorite_count: p.favorite_count,
        md5: p.md5,
        preview_url,
        sample_url,
        page_urls: vec![file_url.clone()],
        file_url,
        tags: p.tags,
        media_headers: std::collections::BTreeMap::from([(
            "Referer".into(),
            format!("{}/", base.as_str().trim_end_matches('/')),
        )]),
        description: String::new(),
        source_url: links["postUrl"].as_str().unwrap_or_default().into(),
        primary_file_type,
        creator_service: None,
        attachments: Vec::new(),
        published_at: raw.get("created_at").and_then(|v| {
            if let Some(epoch) = v.as_i64() {
                return chrono::DateTime::from_timestamp(epoch, 0).map(|d| d.to_rfc3339());
            }
            let s = v.as_str()?;
            Some(
                chrono::DateTime::parse_from_str(s, "%a %b %d %H:%M:%S %z %Y")
                    .map(|d| d.to_rfc3339())
                    .unwrap_or_else(|_| s.to_owned()),
            )
        }),
    })
}

pub(super) fn parse_page(
    engine: Engine,
    source: &str,
    base: &str,
    raw: &Value,
    ratings: &[String],
    local_tags: &[String],
) -> Result<(Vec<ExternalPostItem>, usize), PtiloError> {
    let base = Url::parse(&format!("{}/", base.trim_end_matches('/'))).map_err(|_| {
        PtiloError::InvalidArgument {
            message: "invalid booru base URL".into(),
        }
    })?;
    let rows = booru_rows(kind(engine), raw);
    let items = rows
        .iter()
        .filter_map(|row| map_post(engine, source, &base, row))
        .filter(|post| {
            ratings.is_empty()
                || (post.rating != "unknown"
                    && ratings.iter().any(|r| rating(engine, r) == post.rating))
        })
        .filter(|post| {
            local_tags.iter().all(|tag| {
                let name = tag.strip_prefix('-').unwrap_or(tag);
                post.tags.iter().any(|t| t.eq_ignore_ascii_case(name)) != tag.starts_with('-')
            })
        })
        .collect();
    Ok((items, rows.len()))
}

pub async fn search_classic_booru(
    req: &ExternalSearchRequest,
) -> Result<ExternalSearchResponse, PtiloError> {
    let base = req
        .credentials
        .effective_base(req.engine, &req.source_id, &req.base_url);
    let plan = query_plan(req)?;
    let tags: String =
        url::form_urlencoded::byte_serialize(plan.remote_tags.join(" ").as_bytes()).collect();
    let page = req.page.max(1);
    let limit = req.limit.clamp(1, 100);
    let url = match kind(req.engine) {
        Kind::Danbooru => format!("{base}/posts.json?tags={tags}&page={page}&limit={limit}"),
        Kind::Moebooru => format!("{base}/post.json?tags={tags}&page={page}&limit={limit}"),
        Kind::Gelbooru => format!(
            "{base}/index.php?page=dapi&s=post&q=index&json=1&tags={tags}&pid={}&limit={limit}",
            page - 1
        ),
    };
    let anonymous = gelbooru_public::anonymous(req.engine, &req.source_id, &req.credentials);
    if anonymous && gelbooru_public::official_url(&base) {
        return gelbooru_public::search(req, &base, plan).await;
    }
    let response = get_response(req.engine, &url, &req.credentials).await?;
    if anonymous && response.status() == reqwest::StatusCode::UNAUTHORIZED {
        return gelbooru_public::search(req, &base, plan).await;
    }
    let raw = read_json(response).await?;
    let (items, raw_count) = parse_page(
        req.engine,
        &req.source_id,
        &base,
        &raw,
        &req.ratings,
        &plan.local_post_filter_tags,
    )?;
    // A full upstream page can yield no visible results after filtering.
    let total = raw
        .pointer("/@attributes/count")
        .and_then(|v| v.as_u64().or_else(|| v.as_str()?.parse().ok()));
    let has_next = page < u32::MAX
        && raw_count >= limit as usize
        && total.is_none_or(|n| u64::from(page) * u64::from(limit) < n);
    Ok(ExternalSearchResponse {
        items,
        next_cursor: has_next.then(|| (page + 1).to_string()),
        has_next_page: has_next,
        plan: json!(plan),
    })
}

pub async fn fetch_classic_booru_post(
    engine: Engine,
    source_id: &str,
    base_url: &str,
    post_id: &str,
    creds: &ExternalSiteCredentials,
) -> Result<ExternalPostItem, PtiloError> {
    let id = post_id
        .parse::<u64>()
        .map_err(|_| PtiloError::InvalidArgument {
            message: "invalid booru post id".into(),
        })?;
    let url = match kind(engine) {
        Kind::Danbooru => format!("{base_url}/posts/{id}.json"),
        Kind::Moebooru => format!("{base_url}/post.json?tags=id:{id}"),
        Kind::Gelbooru => format!("{base_url}/index.php?page=dapi&s=post&q=index&json=1&id={id}"),
    };
    let anonymous = gelbooru_public::anonymous(engine, source_id, creds);
    if anonymous && gelbooru_public::official_url(base_url) {
        return gelbooru_public::detail(source_id, base_url, id, creds).await;
    }
    let response = get_response(engine, &url, creds).await?;
    if anonymous && response.status() == reqwest::StatusCode::UNAUTHORIZED {
        return gelbooru_public::detail(source_id, base_url, id, creds).await;
    }
    let raw = read_json(response).await?;
    let (items, _) = parse_page(engine, source_id, base_url, &raw, &[], &[])?;
    items
        .into_iter()
        .find(|p| p.native_id == post_id)
        .ok_or_else(|| PtiloError::NotFound {
            message: format!("booru post not found: {post_id}"),
        })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn request(engine: Engine, source: &str) -> ExternalSearchRequest {
        ExternalSearchRequest {
            engine,
            source_id: source.into(),
            base_url: String::new(),
            tags: vec![],
            query: String::new(),
            page: 1,
            limit: 30,
            sort: "date_desc".into(),
            cursor: None,
            creator_service: None,
            ratings: vec![],
            credentials: ExternalSiteCredentials::default(),
        }
    }

    #[test]
    fn latest_sorts_and_dialects_keep_remote_operators_out_of_local_filters() {
        let mut dan = request(Engine::Danbooru, "danbooru");
        assert!(query_plan(&dan).unwrap().remote_tags.is_empty());
        dan.query = "miku solo -lowres".into();
        dan.sort = "popular_desc".into();
        dan.ratings = vec!["safe".into()];
        let plan = query_plan(&dan).unwrap();
        assert_eq!(plan.remote_tags, ["order:score", "miku"]);
        assert_eq!(plan.local_post_filter_tags, ["solo", "-lowres"]);
        dan.query = "miku order:id rating:general and_more".into();
        let plan = query_plan(&dan).unwrap();
        assert_eq!(plan.remote_tags, ["order:id", "rating:general"]);
        assert_eq!(plan.local_post_filter_tags, ["miku", "and_more"]);

        let mut gel = request(Engine::Gelbooru, "gelbooru");
        gel.query = "miku -lowres".into();
        gel.sort = "popular_desc".into();
        gel.ratings = vec!["safe".into()];
        assert_eq!(
            query_plan(&gel).unwrap().remote_tags,
            ["miku", "-lowres", "sort:score:desc", "rating:general"]
        );
        gel.query = "miku sort:id:asc".into();
        assert_eq!(
            query_plan(&gel).unwrap().remote_tags,
            ["miku", "sort:id:asc", "rating:general"]
        );
        gel.source_id = "safebooru".into();
        assert_eq!(
            query_plan(&gel).unwrap().remote_tags.last().unwrap(),
            "rating:safe"
        );
    }

    #[test]
    fn rating_filter_distinguishes_danbooru_sensitive_from_legacy_safe() {
        let rows = json!([
            {"id": 1, "rating": "s", "file_url": "/one.jpg"},
            {"id": 2, "rating": "g", "file_url": "/two.jpg"},
            {"id": 3, "rating": "g", "file_url": "/three.jpg", "tag_string": "lowres"},
            {"id": 4, "file_url": "/four.jpg"},
            {"id": 5, "rating": "g", "file_url": null}
        ]);
        let (items, count) = parse_page(
            Engine::Danbooru,
            "danbooru",
            "https://example.test",
            &rows,
            &["safe".into()],
            &["-lowres".into()],
        )
        .unwrap();
        assert_eq!(count, 5);
        assert_eq!(items.len(), 1);
        assert_eq!((&*items[0].native_id, &*items[0].rating), ("2", "general"));
        let (items, _) = parse_page(
            Engine::Moebooru,
            "yandere",
            "https://example.test",
            &rows,
            &["safe".into()],
            &[],
        )
        .unwrap();
        assert_eq!(items.len(), 3);
        assert_eq!(items[0].source_url, "https://example.test/post/show/1");
    }

    #[test]
    fn dapi_nested_single_post_preserves_media_variants_dimensions_and_links() {
        let fixture = json!({"posts": {"post": {
            "id": "7", "rating": "general", "width": "1920", "height": "1080", "score": "15",
            "file_url": "//media.example.test/video.webm", "preview_url": "", "sample_url": "/still.jpg",
            "tags": ["one", "two"], "md5": "fixture-md5"
        }}});
        let (items, count) = parse_page(
            Engine::Gelbooru,
            "gelbooru",
            "https://board.example.test",
            &fixture,
            &[],
            &[],
        )
        .unwrap();
        assert_eq!(count, 1);
        let item = &items[0];
        assert_eq!(item.file_url, "https://media.example.test/video.webm");
        assert_eq!(item.preview_url, "https://board.example.test/still.jpg");
        assert_eq!(item.primary_file_type, "video");
        assert_eq!((item.width, item.height, item.score), (1920, 1080, 15));
        assert_eq!(item.tags, ["one", "two"]);
        assert_eq!(item.md5, "fixture-md5");
        assert_eq!(
            item.source_url,
            "https://board.example.test/index.php?page=post&s=view&id=7"
        );
    }

    #[test]
    fn legacy_dapi_post_can_reconstruct_file_and_thumbnail() {
        let fixture = json!([{"id": 42, "directory": "23", "image": "sample.png", "rating": "s"}]);
        let (items, _) = parse_page(
            Engine::Gelbooru,
            "safebooru",
            "https://mirror.example.test",
            &fixture,
            &["safe".into()],
            &[],
        )
        .unwrap();
        assert_eq!(
            items[0].file_url,
            "https://mirror.example.test/images/23/sample.png"
        );
        assert_eq!(
            items[0].preview_url,
            "https://mirror.example.test/thumbnails/23/thumbnail_sample.jpg"
        );
    }
}
