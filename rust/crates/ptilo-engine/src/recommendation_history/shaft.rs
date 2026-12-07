use ptilo_contracts::PtiloError;
use ptilo_storage::recommendation_history_repo::{HistoryWrite, NewBatch, RecommendationType};
use serde_json::{Value, json};

const MAX_PAYLOAD: usize = 1_000_000;
const MAX_AGE: i64 = 7 * 86_400_000;

pub(super) fn import(
    repo: &HistoryWrite<'_>,
    account: i64,
    file_name: &str,
    text: &str,
    now: i64,
) -> Result<Value, PtiloError> {
    let Some((spec, items)) = decode(file_name, text, account, now) else {
        return Ok(json!({"status":"ignored"}));
    };
    let import_key = format!("{}:{}", spec.key, spec.time);
    let batch = repo.create(
        NewBatch {
            id: &super::batch_id(),
            kind: spec.kind,
            time: spec.time,
            last_fetched: None,
            cursor: spec.cursor.as_deref(),
            source: "shaft-first-page",
            import_key: Some(&import_key),
        },
        &items,
    )?;
    Ok(match batch {
        Some(batch) => json!({"status":"imported","batch":batch}),
        None => json!({"status":"already_imported"}),
    })
}

struct Snapshot {
    key: String,
    kind: RecommendationType,
    time: i64,
    cursor: Option<String>,
}

fn decode(file_name: &str, text: &str, account: i64, now: i64) -> Option<(Snapshot, Vec<Value>)> {
    if text.len() > MAX_PAYLOAD * 6 + 100_000 {
        return None;
    }
    let file = text.split_once('\n').and_then(|(header, payload)| {
        let header = serde_json::from_str::<Value>(header).ok()?;
        header.get("v")?;
        Some((header, payload))
    });
    let (key, version, body, cursor, time) = if let Some((header, payload)) = file {
        if text.chars().count() > MAX_PAYLOAD + 100_000 {
            return None;
        }
        (
            file_name,
            number(&header["v"]),
            payload,
            string(&header["cursor"]),
            number(&header["savedAt"]),
        )
    } else {
        let row = serde_json::from_str::<Value>(text).ok()?;
        let key = row["cacheKey"].as_str()?;
        let kind = cache_kind(key, account)?;
        let time = number(&row["savedAt"]);
        let items = parse_items(
            row["payloadJson"].as_str()?,
            number(&row["schemaVersion"]),
            time,
            now,
        )?;
        return Some((
            Snapshot {
                key: key.to_owned(),
                kind,
                time,
                cursor: string(&row["nextCursor"]),
            },
            items,
        ));
    };
    let kind = cache_kind(key, account)?;
    Some((
        Snapshot {
            key: key.to_owned(),
            kind,
            time,
            cursor,
        },
        parse_items(body, version, time, now)?,
    ))
}

fn cache_kind(key: &str, account: i64) -> Option<RecommendationType> {
    let mut parts = key.split('#');
    let kind = match parts.next()? {
        "recmd-illust" => RecommendationType::Illust,
        "recmd-manga" => RecommendationType::Manga,
        _ => return None,
    };
    if parts.next()?.parse::<i64>().ok()? != account {
        return None;
    }
    if !matches!(
        parts.next()?,
        "ceui.pixiv.api.model.HomeIllustResponse" | "ceui.pixiv.api.model.IllustResponse"
    ) || parts.next().is_some()
    {
        return None;
    }
    Some(kind)
}

fn parse_items(payload: &str, version: i64, time: i64, now: i64) -> Option<Vec<Value>> {
    if version != 1
        || time <= 0
        || !(0..=MAX_AGE).contains(&now.saturating_sub(time))
        || payload.chars().count() > MAX_PAYLOAD
    {
        return None;
    }
    let payload = serde_json::from_str::<Value>(payload).ok()?;
    let items = payload["illusts"]
        .as_array()?
        .iter()
        .map(map)
        .collect::<Option<Vec<_>>>()?;
    (!items.is_empty()).then_some(items)
}

fn map(item: &Value) -> Option<Value> {
    let id = number(&item["id"]);
    if id <= 0 {
        return None;
    }
    let urls = &item["image_urls"];
    let user = &item["user"];
    let tags = item["tags"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();
    let mut page_urls = item["meta_pages"]
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(|page| {
            let images = &page["image_urls"];
            ["medium", "large", "original"]
                .into_iter()
                .find_map(|key| images[key].as_str())
        })
        .collect::<Vec<_>>();
    if page_urls.is_empty() {
        page_urls.extend(item["meta_single_page"]["original_image_url"].as_str());
    }
    Some(json!({
        "id":id,"title":item["title"].as_str().unwrap_or_default(),"authorId":number(&user["id"]),
        "authorName":user["name"].as_str().unwrap_or_default(),"width":number(&item["width"]),"height":number(&item["height"]),
        "pageCount":item["page_count"].as_i64().unwrap_or(1),"totalBookmarks":number(&item["total_bookmarks"]),
        "totalViews":number(&item["total_view"]),"isBookmarked":item["is_bookmarked"].as_bool().unwrap_or(false),
        "isAi":number(&item["illust_ai_type"])==2,"isR18":number(&item["x_restrict"])>0,
        "tags":tags.iter().filter_map(|tag| tag["translated_name"].as_str().or_else(|| tag["name"].as_str())).collect::<Vec<_>>(),
        "tagDetails":tags.iter().filter_map(|tag| tag["name"].as_str().filter(|name| !name.trim().is_empty())
            .map(|name| json!({"name":name,"translatedName":tag["translated_name"]}))).collect::<Vec<_>>(),
        "previewUrl":(["medium","square_medium","large"].into_iter().find_map(|key| urls[key].as_str()).unwrap_or_default()),
        "pageUrls":page_urls,"seriesId":item["series"]["id"].as_i64().filter(|id| *id>0),
        "seriesTitle":item["series"]["title"],"type":item["type"].as_str().unwrap_or("illust"),
    }))
}

fn string(value: &Value) -> Option<String> {
    value.as_str().map(str::to_owned)
}
fn number(value: &Value) -> i64 {
    value
        .as_i64()
        .or_else(|| value.as_str()?.parse().ok())
        .unwrap_or(0)
}
