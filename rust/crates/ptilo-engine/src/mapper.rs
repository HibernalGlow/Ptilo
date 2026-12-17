use std::str::FromStr;

use chrono::NaiveDate;
use pixiv_client::models::common::ImageUrls;
use pixiv_client::models::illust::{
    Comment, Illust, IllustDetail, IllustType, TrendingTag, UgoiraMetadata,
};
use pixiv_client::models::novel::{Novel, NovelDetail, NovelTextResult};
use pixiv_client::models::search::{
    SearchContentType, SearchImageRatio, SearchOptions, SearchSort, SearchTarget,
};
use pixiv_client::models::user::{UserDetail, UserPreview};
use serde_json::{Value, json};

fn first_non_empty<'a>(candidates: &[Option<&'a str>]) -> String {
    for c in candidates {
        if let Some(s) = c
            && !s.is_empty()
        {
            return (*s).to_string();
        }
    }
    String::new()
}

fn preview_url_from_image_urls(urls: Option<&ImageUrls>) -> String {
    match urls {
        Some(u) => first_non_empty(&[
            u.large.as_deref(),
            u.medium.as_deref(),
            u.square_medium.as_deref(),
            u.original.as_deref(),
        ]),
        None => String::new(),
    }
}

pub fn extract_page_urls(illust: &Illust) -> Vec<String> {
    let mut urls = page_slots(illust);
    urls.retain(|s| !s.is_empty());
    urls
}

fn page_slots(illust: &Illust) -> Vec<String> {
    if let Some(pages) = &illust.meta_pages
        && !pages.is_empty()
    {
        return pages
            .iter()
            .map(|p| {
                let Some(u) = p.image_urls.as_ref() else {
                    return String::new();
                };
                first_non_empty(&[
                    u.original.as_deref(),
                    u.large.as_deref(),
                    u.medium.as_deref(),
                    u.square_medium.as_deref(),
                ])
            })
            .collect();
    }

    let single = first_non_empty(&[
        illust
            .meta_single_page
            .as_ref()
            .and_then(|s| s.original_image_url.as_deref()),
        illust
            .image_urls
            .as_ref()
            .and_then(|u| u.original.as_deref()),
        illust.image_urls.as_ref().and_then(|u| u.large.as_deref()),
        illust.image_urls.as_ref().and_then(|u| u.medium.as_deref()),
    ]);
    if single.is_empty() {
        Vec::new()
    } else {
        vec![single]
    }
}

fn tag_details(tags: &[pixiv_client::models::common::Tag]) -> Vec<Value> {
    tags.iter()
        .map(|tag| json!({"name": tag.name, "translatedName": tag.translated_name}))
        .collect()
}

fn author_followed(user: Option<&UserPreview>) -> Option<bool> {
    let user = user?;
    user.is_followed
        .or_else(|| user.user.as_ref().and_then(|nested| nested.is_followed))
}

pub fn map_illust_summary(illust: &Illust) -> Value {
    let tags_raw = illust.tags.as_deref().unwrap_or(&[]);
    let tag_names: Vec<&str> = tags_raw.iter().map(|t| t.name.as_str()).collect();
    let tag_details = tag_details(tags_raw);

    let author_id = illust
        .user
        .as_ref()
        .and_then(|u| u.id.or_else(|| u.user.as_ref().map(|inner| inner.id)))
        .unwrap_or(0);
    let author_name = illust
        .user
        .as_ref()
        .and_then(|u| {
            u.name
                .as_deref()
                .or_else(|| u.user.as_ref().and_then(|inner| inner.name.as_deref()))
        })
        .unwrap_or_default();
    let author_avatar = illust
        .user
        .as_ref()
        .and_then(|u| {
            u.profile_image_urls
                .as_ref()
                .and_then(|p| p.medium.as_deref())
                .or_else(|| {
                    u.user
                        .as_ref()
                        .and_then(|inner| inner.profile_image_urls.as_ref())
                        .and_then(|p| p.medium.as_deref())
                })
        })
        .unwrap_or_default();

    let work_type = match illust.r#type {
        Some(IllustType::Manga) => "manga",
        Some(IllustType::Ugoira) => "ugoira",
        _ => "illust",
    };

    let page_urls = extract_page_urls(illust);
    let preview_url = preview_url_from_image_urls(illust.image_urls.as_ref());
    // Keep the same page order and skip the same empty entries as extract_page_urls.
    let page_previews: Vec<String> = illust
        .meta_pages
        .as_deref()
        .unwrap_or_default()
        .iter()
        .map(|page| preview_url_from_image_urls(page.image_urls.as_ref()))
        .filter(|url| !url.is_empty())
        .collect();

    json!({
        "id": illust.id,
        "title": illust.title,
        "authorId": author_id,
        "authorFollowed": author_followed(illust.user.as_ref()),
        "authorName": author_name,
        "width": illust.width.unwrap_or(0),
        "height": illust.height.unwrap_or(0),
        "pageCount": illust.page_count.unwrap_or(1),
        "totalBookmarks": illust.total_bookmarks.unwrap_or(0),
        "totalViews": illust.total_view.unwrap_or(0),
        "isBookmarked": illust.is_bookmarked.unwrap_or(false),
        "isAi": illust.illust_ai_type.unwrap_or(0) == 2,
        "isR18": illust.x_restrict.unwrap_or(0) > 0,
        "tags": tag_names,
        "tagDetails": tag_details,
        "previewUrl": preview_url,
        "pageUrls": page_urls,
        "pagePreviewUrls": page_previews,
        "seriesId": illust.series.as_ref().map(|s| s.id),
        "seriesTitle": illust.series.as_ref().map(|s| s.title.as_str()),
        "type": work_type,
        "authorAvatarUrl": author_avatar,
        "createDate": illust.create_date.map(|d| d.to_rfc3339()).unwrap_or_default(),
    })
}

pub fn map_illust_detail(detail: &IllustDetail) -> Value {
    let summary = map_illust_summary(&detail.illust);
    let slots = page_slots(&detail.illust);
    let mut result = json!({
        "pageUrls": summary["pageUrls"],
        "caption": detail.illust.caption.as_deref().unwrap_or_default(),
    });
    result["summary"] = summary;
    // Readers expect a compact list. Only sparse responses need a second map.
    if slots.iter().any(String::is_empty) {
        result["pageSlots"] = json!(slots);
    }
    result
}

pub fn map_paged_illusts(illusts: &[Illust], next_url: Option<&str>) -> Value {
    let items: Vec<Value> = illusts.iter().map(map_illust_summary).collect();
    json!({
        "items": items,
        "nextCursor": next_url,
    })
}

pub fn map_comment(comment: &Comment) -> Value {
    let user_id = comment
        .user
        .as_ref()
        .and_then(|u| u.id.or_else(|| u.user.as_ref().map(|inner| inner.id)))
        .unwrap_or(0);
    let user_name = comment
        .user
        .as_ref()
        .and_then(|u| {
            u.name
                .as_deref()
                .or_else(|| u.user.as_ref().and_then(|inner| inner.name.as_deref()))
        })
        .unwrap_or_default();
    let avatar = comment
        .user
        .as_ref()
        .and_then(|u| {
            u.profile_image_urls
                .as_ref()
                .and_then(|p| p.medium.as_deref())
        })
        .unwrap_or_default();

    json!({
        "id": comment.id,
        "comment": comment.comment,
        "date": comment.date.map(|d| d.to_rfc3339()).unwrap_or_default(),
        "userId": user_id,
        "userName": user_name,
        "userAvatarUrl": avatar,
    })
}

pub fn map_trending_tag(tag: &TrendingTag) -> Value {
    let preview = tag
        .illust
        .as_ref()
        .map(|i| preview_url_from_image_urls(i.image_urls.as_ref()))
        .unwrap_or_default();
    json!({
        "tag": tag.tag,
        "translatedName": tag.translated_name,
        "previewUrl": preview,
        "workId": tag.illust.as_ref().map(|i| i.id),
        "workTitle": tag.illust.as_ref().map(|i| i.title.as_str()).unwrap_or_default(),
    })
}

pub fn map_user_detail(detail: &UserDetail) -> Value {
    let profile = detail.profile.as_ref().or(detail.user.profile.as_ref());
    json!({
        "id": detail.user.id,
        "name": detail.user.name.as_deref().unwrap_or_default(),
        "account": detail.user.account.as_deref().unwrap_or_default(),
        "avatarUrl": detail
            .user
            .profile_image_urls
            .as_ref()
            .and_then(|p| p.medium.as_deref())
            .unwrap_or_default(),
        "comment": detail.user.comment.as_deref().unwrap_or_default(),
        "isFollowed": detail.user.is_followed.unwrap_or(false),
        "totalIllusts": profile.and_then(|p| p.total_illusts).unwrap_or(0),
        "totalManga": profile.and_then(|p| p.total_manga).unwrap_or(0),
        "totalNovels": profile.and_then(|p| p.total_novels).unwrap_or(0),
        "totalFollowUsers": profile.and_then(|p| p.total_follow_users).unwrap_or(0),
        "totalIllustBookmarksPublic": profile.and_then(|p| p.total_illust_bookmarks_public).unwrap_or(0),
        "backgroundImageUrl": profile.and_then(|p| p.background_image_url.as_deref()).unwrap_or_default(),
        "region": profile.and_then(|p| p.region.as_deref()).unwrap_or_default(),
        "webpage": profile.and_then(|p| p.webpage.as_deref()).unwrap_or_default(),
        "twitterAccount": profile.and_then(|p| p.twitter_account.as_deref()).unwrap_or_default(),
        "isPremium": profile.and_then(|p| p.is_premium).unwrap_or(false),
    })
}

pub fn map_novel_summary(novel: &Novel) -> Value {
    let author_id = novel
        .user
        .as_ref()
        .and_then(|u| u.id.or_else(|| u.user.as_ref().map(|inner| inner.id)))
        .unwrap_or(0);
    let author_name = novel
        .user
        .as_ref()
        .and_then(|u| {
            u.name
                .as_deref()
                .or_else(|| u.user.as_ref().and_then(|inner| inner.name.as_deref()))
        })
        .unwrap_or_default();
    let author_avatar = novel
        .user
        .as_ref()
        .and_then(|u| {
            u.profile_image_urls
                .as_ref()
                .and_then(|p| p.medium.as_deref())
        })
        .unwrap_or_default();
    let tags: Vec<&str> = novel
        .tags
        .as_deref()
        .unwrap_or(&[])
        .iter()
        .map(|t| t.name.as_str())
        .collect();

    json!({
        "id": novel.id,
        "title": novel.title,
        "authorId": author_id,
        "authorFollowed": author_followed(novel.user.as_ref()),
        "authorName": author_name,
        "textLength": novel.text_length.unwrap_or(0),
        "totalBookmarks": novel.total_bookmarks.unwrap_or(0),
        "isBookmarked": novel.is_bookmarked.unwrap_or(false),
        "seriesId": novel.series.as_ref().and_then(|s| s.id),
        "seriesTitle": novel.series.as_ref().and_then(|s| s.title.as_deref()),
        "tags": tags,
        "tagDetails": tag_details(novel.tags.as_deref().unwrap_or(&[])),
        "coverUrl": preview_url_from_image_urls(novel.image_urls.as_ref()),
        "caption": novel.caption.as_deref().unwrap_or_default(),
        "authorAvatarUrl": author_avatar,
    })
}

pub fn map_novel_read(
    detail: Option<&NovelDetail>,
    text: &NovelTextResult,
    novel_id: u64,
) -> Value {
    let novel = detail.map(|d| &d.novel);
    let author_name = novel
        .and_then(|n| n.user.as_ref())
        .and_then(|u| u.name.as_deref())
        .unwrap_or_default();
    json!({
        "id": novel.map(|n| n.id).unwrap_or(novel_id),
        "title": novel.map(|n| n.title.as_str()).unwrap_or_default(),
        "authorName": author_name,
        "text": text.novel_text.as_deref().unwrap_or_default(),
        "isBookmarked": novel.and_then(|n| n.is_bookmarked).unwrap_or(false),
        "seriesId": novel.and_then(|n| n.series.as_ref()).and_then(|s| s.id),
        "seriesTitle": novel.and_then(|n| n.series.as_ref()).and_then(|s| s.title.as_deref()),
    })
}

pub fn map_ugoira_metadata(meta: &UgoiraMetadata) -> Value {
    let frames: Vec<Value> = meta
        .frames
        .as_deref()
        .unwrap_or(&[])
        .iter()
        .map(|f| json!({ "file": f.file, "delay": f.delay }))
        .collect();
    let zip_url = meta
        .zip_urls
        .as_ref()
        .and_then(|z| z.medium.as_deref().or(z.original.as_deref()))
        .unwrap_or_default();
    json!({
        "zipUrl": zip_url,
        "frames": frames,
    })
}

/// Maps `PtiloCoreClient.searchIllustrations` JSON parameters into `pixiv_client::SearchOptions`.
pub fn build_search_options(params: &Value) -> SearchOptions {
    let sort = params
        .get("sort")
        .and_then(Value::as_str)
        .and_then(|s| SearchSort::from_str(s).ok());

    let target = params
        .get("searchTarget")
        .and_then(Value::as_str)
        .map(|s| match s {
            "partial" | "partial_match_for_tags" => SearchTarget::PartialMatchForTags,
            "exact" | "exact_match_for_tags" => SearchTarget::ExactMatchForTags,
            "title_and_caption" => SearchTarget::TitleAndCaption,
            "keyword" => SearchTarget::Keyword,
            _ => SearchTarget::PartialMatchForTags,
        });

    let content_type = params
        .get("contentType")
        .and_then(Value::as_str)
        .and_then(|s| match s {
            "illust" => Some(SearchContentType::Illust),
            "manga" => Some(SearchContentType::Manga),
            "ugoira" => Some(SearchContentType::Ugoira),
            "illust_and_ugoira" => Some(SearchContentType::IllustAndUgoira),
            _ => None,
        });

    let hide_ai_works = params
        .get("aiMode")
        .and_then(Value::as_str)
        .and_then(|s| match s {
            "hide_ai" => Some(true),
            "all" | "show_ai" => Some(false),
            _ => None,
        });

    let start_date = params
        .get("startDate")
        .and_then(Value::as_str)
        .and_then(|s| NaiveDate::parse_from_str(s, "%Y-%m-%d").ok());
    let end_date = params
        .get("endDate")
        .and_then(Value::as_str)
        .and_then(|s| NaiveDate::parse_from_str(s, "%Y-%m-%d").ok());

    let ratio_pattern = params
        .get("ratioPattern")
        .and_then(Value::as_str)
        .and_then(|s| match s {
            "landscape" => Some(SearchImageRatio::Landscape),
            "portrait" => Some(SearchImageRatio::Portrait),
            "square" => Some(SearchImageRatio::Square),
            _ => None,
        });

    SearchOptions {
        sort,
        target,
        offset: params
            .get("offset")
            .and_then(Value::as_u64)
            .map(|v| v as u32),
        include_potential_violation_works: None,
        hide_ai_works,
        start_date,
        end_date,
        content_type,
        width_min: params.get("widthMin").and_then(Value::as_u64),
        width_max: params.get("widthMax").and_then(Value::as_u64),
        height_min: params.get("heightMin").and_then(Value::as_u64),
        height_max: params.get("heightMax").and_then(Value::as_u64),
        ratio_pattern,
        tool: params
            .get("tool")
            .and_then(Value::as_str)
            .map(ToOwned::to_owned),
    }
}

#[test]
fn page_previews_stay_aligned_with_originals() {
    let illust: Illust = serde_json::from_value(json!({
        "id": 42, "title": "multi", "type": "illust", "page_count": 3,
        "meta_pages": [
            {"image_urls": {"original": "p0.png", "large": "p0.jpg"}},
            {"image_urls": {}},
            {"image_urls": {"original": "p1.png", "medium": "p1.jpg"}},
            {"image_urls": {"original": "p2.png"}}
        ]
    }))
    .unwrap();
    let mapped = map_illust_summary(&illust);
    assert_eq!(
        mapped["pagePreviewUrls"],
        json!(["p0.jpg", "p1.jpg", "p2.png"])
    );
    assert_eq!(mapped["pageUrls"], json!(["p0.png", "p1.png", "p2.png"]));
}

#[test]
fn feed_author_follow_state_preserves_unknown_and_nested_users() {
    for (user, expected) in [
        (json!({"id": 2, "is_followed": true}), json!(true)),
        (
            json!({"user": {"id": 2, "is_followed": false}}),
            json!(false),
        ),
        (json!({"user": {"id": 2, "is_followed": true}}), json!(true)),
        (json!({"id": 2}), Value::Null),
    ] {
        let work = json!({
            "id": 1, "title": "test", "user": user,
            "tags": [{"name":"夜", "translated_name":"night"}],
        });
        let illust: Illust = serde_json::from_value(work.clone()).unwrap();
        let novel: Novel = serde_json::from_value(work).unwrap();
        assert_eq!(map_illust_summary(&illust)["authorFollowed"], expected);
        assert_eq!(map_novel_summary(&novel)["authorFollowed"], expected);
        for item in [map_novel_summary(&novel), map_illust_summary(&illust)] {
            assert_eq!(item["tagDetails"][0]["translatedName"], "night");
        }
    }
}
