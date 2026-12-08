mod cloud;
mod feed;
mod lookup;
mod shaft;
#[cfg(test)]
mod tests;

use ptilo_contracts::PtiloError;
use ptilo_storage::recommendation_history_repo::{
    Batch, History, HistoryWrite, NewBatch, RecommendationArchive, RecommendationType, Retention,
};
use rusqlite::{Connection, OptionalExtension, Transaction, TransactionBehavior};
use serde::Deserialize;
use serde_json::{Value, json};

use crate::local_extended::load_active_account;

const DEFAULT_MAX_BATCHES: i64 = 500;
const DEFAULT_MAX_AGE_DAYS: i64 = 0;

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct SavePage {
    recommendation_type: RecommendationType,
    batch_id: Option<String>,
    request_cursor: Option<String>,
    next_cursor: Option<String>,
    items: Vec<Value>,
}

pub(crate) fn dispatch(
    conn: &Connection,
    method: &str,
    params: &Value,
    now: i64,
) -> Result<Value, PtiloError> {
    // SQLite enforces the active account precondition inside the same transaction as the write.
    let behavior = match method {
        "latest" | "list" | "detail" | "retention" | "export_archive" => {
            TransactionBehavior::Deferred
        }
        _ => TransactionBehavior::Immediate,
    };
    let tx = Transaction::new_unchecked(conn, behavior).map_err(sql_error)?;
    let account = checked_account(&tx, params.get("accountId").and_then(Value::as_i64))?;
    let read = History::new(&tx, account);
    let repo = HistoryWrite::new(&tx, account);
    let kind: Option<RecommendationType> = optional(params, "recommendationType")?;
    let offset = params
        .get("offset")
        .and_then(Value::as_i64)
        .unwrap_or(0)
        .max(0);
    let id = || required_str(params, "batchId");
    let result = match method {
        "latest" => json!(
            read.list(
                &[kind.ok_or_else(|| invalid("missing recommendationType"))?],
                None,
                0,
                1
            )?
            .pop()
        ),
        "list" => list(&read, params, offset)?,
        "detail" => detail(&read, id()?, offset, page_limit(params, 60))?,
        "save_page" => json!(save_page(&repo, from_value(params)?, retention(&tx)?, now)?),
        "insert_related_after" => {
            let anchor = params
                .get("anchorArtworkId")
                .and_then(Value::as_i64)
                .ok_or_else(|| invalid("missing anchorArtworkId"))?;
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .ok_or_else(|| invalid("missing items"))?;
            json!({"inserted": repo.insert_related(id()?, anchor, items, now)?})
        }
        "hydrate" => {
            let items = params
                .get("items")
                .and_then(Value::as_array)
                .ok_or_else(|| invalid("missing items"))?;
            json!({"hydrated": repo.hydrate(id()?, items)?})
        }
        "delete" => json!({"deleted":repo.delete(id()?)?}),
        "clear" => {
            let types: Vec<RecommendationType> = optional(params, "types")?.unwrap_or_default();
            let deleted = if types.is_empty() {
                repo.clear(kind, now)?
            } else {
                let mut count = 0;
                for kind in types {
                    count += repo.clear(Some(kind), now)?;
                }
                count
            };
            json!({"deleted":deleted})
        }
        "retention" => json!({
            "maxBatches":setting_i64(&tx,"browsing.recommendationHistoryMaxBatches",DEFAULT_MAX_BATCHES)?.clamp(1,5000),
            "maxAgeDays":setting_i64(&tx,"browsing.recommendationHistoryMaxAgeDays",DEFAULT_MAX_AGE_DAYS)?.clamp(0,3650),
        }),
        "prune" => json!({"deleted":repo.prune(retention(&tx)?, now)?}),
        "open" => {
            repo.prune(retention(&tx)?, now)?;
            list(&read, params, offset)?
        }
        "import_shaft" => {
            let result = shaft::import(
                &repo,
                account,
                required_str(params, "fileName")?,
                required_str(params, "text")?,
                now,
            )?;
            repo.prune(retention(&tx)?, now)?;
            result
        }
        "export_archive" => json!(read.archive(now)?),
        "merge_archive" => {
            let archive: RecommendationArchive =
                optional(params, "archive")?.ok_or_else(|| invalid("missing archive"))?;
            json!(repo.merge_archive(archive, now)?)
        }
        _ => {
            return Err(PtiloError::NotFound {
                message: format!("unknown recommendation history method: {method}"),
            });
        }
    };
    tx.commit().map_err(sql_error)?;
    Ok(json!({"ok": true, "data": result}))
}

fn checked_account(conn: &Connection, expected: Option<i64>) -> Result<i64, PtiloError> {
    let account = load_active_account(conn)?
        .and_then(|a| i64::try_from(a.user_id).ok())
        .filter(|a| *a > 0);
    match (account, expected) {
        (Some(active), Some(expected)) if active == expected => Ok(active),
        _ => Err(invalid(
            "the request must belong to the active recommendation account",
        )),
    }
}

fn list(read: &History<'_>, params: &Value, offset: i64) -> Result<Value, PtiloError> {
    let lookup = params
        .get("query")
        .and_then(Value::as_str)
        .map(lookup::parse)
        .transpose()?;
    // CMP's locator searches all local media for the active account, even
    // when opened from the pictures, novels or artist lens.
    let kinds: Vec<RecommendationType> = if lookup.is_some() {
        vec![]
    } else {
        optional(params, "types")?.unwrap_or_default()
    };
    let limit = page_limit(params, 30);
    let mut batches = read.list(&kinds, lookup.as_ref(), offset, limit + 1)?;
    let next = (batches.len() as i64 > limit).then(|| offset.saturating_add(limit));
    batches.truncate(limit as usize);
    let entries = batches
        .into_iter()
        .map(|batch| {
            let preview = read.items(&batch.id, 0, 4)?;
            Ok(json!({"batch":batch,"preview":preview}))
        })
        .collect::<Result<Vec<_>, PtiloError>>()?;
    Ok(json!({"entries":entries,"nextOffset":next}))
}

fn detail(read: &History<'_>, id: &str, offset: i64, limit: i64) -> Result<Value, PtiloError> {
    let batch = read.batch(id)?.ok_or_else(|| PtiloError::NotFound {
        message: "recommendation batch not found".into(),
    })?;
    let items = read.items(id, offset, limit)?;
    let end = offset.saturating_add(items.len() as i64);
    Ok(
        json!({"batch":batch,"items":items,"nextOffset":(end < batch.item_count).then_some(end),
        "canContinue": batch.next_cursor.is_some() && batch.recommendation_type != RecommendationType::Manga}),
    )
}

fn save_page(
    repo: &HistoryWrite<'_>,
    page: SavePage,
    retention: Retention,
    now: i64,
) -> Result<Batch, PtiloError> {
    let kind = page.recommendation_type;
    let items = page
        .items
        .into_iter()
        .map(|item| to_snapshot(kind, item))
        .collect::<Vec<_>>();
    let batch = if let Some(request) = page.request_cursor.as_deref() {
        let id = page
            .batch_id
            .as_deref()
            .ok_or_else(|| invalid("a continuation requires its batch ID"))?;
        repo.append(id, kind, request, &items, page.next_cursor.as_deref(), now)?
    } else {
        if page.batch_id.is_some() {
            return Err(invalid("a new recommendation batch has no batch ID"));
        }
        let batch = repo
            .create(
                NewBatch {
                    id: &batch_id(),
                    kind,
                    time: now,
                    last_fetched: Some(now),
                    cursor: page.next_cursor.as_deref(),
                    source: "pixiv",
                    import_key: None,
                },
                &items,
            )?
            .ok_or_else(|| PtiloError::Internal {
                message: "no batch created".into(),
            })?;
        if kind == RecommendationType::Artist {
            repo.roll_artist(&batch.id)?;
        }
        batch
    };
    repo.prune(retention, now)?;
    Ok(batch)
}

fn to_snapshot(kind: RecommendationType, mut item: Value) -> Value {
    match kind {
        RecommendationType::Artist => {
            let account = item["account"]
                .as_str()
                .filter(|text| !text.trim().is_empty());
            json!({"id":item["id"],"type":"artist","title":item["name"],"authorId":item["id"],
                "authorName":item["name"],"previewUrl":item["avatarUrl"],"authorAvatarUrl":item["avatarUrl"],
                "tags":account.into_iter().collect::<Vec<_>>(),"pageCount":0,"isFollowed":item["isFollowed"],"works":item["works"]})
        }
        RecommendationType::Novel if item.is_object() => {
            item["type"] = json!("novel");
            item["width"] = item["textLength"].clone();
            item["previewUrl"] = item["coverUrl"].clone();
            item["pageCount"] = json!(1);
            item
        }
        _ => item,
    }
}

fn batch_id() -> String {
    let mut bytes = rand::random::<[u8; 16]>();
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    let hex = hex::encode(bytes);
    format!(
        "{}-{}-{}-{}-{}",
        &hex[..8],
        &hex[8..12],
        &hex[12..16],
        &hex[16..20],
        &hex[20..]
    )
}

fn retention(conn: &Connection) -> Result<Retention, PtiloError> {
    Ok(Retention::new(
        setting_i64(
            conn,
            "browsing.recommendationHistoryMaxBatches",
            DEFAULT_MAX_BATCHES,
        )?,
        setting_i64(
            conn,
            "browsing.recommendationHistoryMaxAgeDays",
            DEFAULT_MAX_AGE_DAYS,
        )?,
    ))
}

fn setting_i64(conn: &Connection, key: &str, default: i64) -> Result<i64, PtiloError> {
    let value = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key=?1",
            [key],
            |row| row.get::<_, String>(0),
        )
        .optional()
        .map_err(sql_error)?;
    Ok(value
        .and_then(|v| v.trim_matches('"').parse().ok())
        .unwrap_or(default))
}

fn page_limit(params: &Value, default: i64) -> i64 {
    params
        .get("limit")
        .and_then(Value::as_i64)
        .unwrap_or(default)
        .clamp(1, 100)
}

fn optional<T: serde::de::DeserializeOwned>(
    params: &Value,
    key: &str,
) -> Result<Option<T>, PtiloError> {
    params
        .get(key)
        .filter(|v| !v.is_null())
        .map(from_value)
        .transpose()
}

fn from_value<T: serde::de::DeserializeOwned>(value: &Value) -> Result<T, PtiloError> {
    T::deserialize(value).map_err(|error| invalid(&error.to_string()))
}

fn required_str<'a>(params: &'a Value, key: &str) -> Result<&'a str, PtiloError> {
    params
        .get(key)
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| invalid(&format!("missing {key}")))
}

fn sql_error(error: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: error.to_string(),
    }
}
fn invalid(message: &str) -> PtiloError {
    PtiloError::InvalidArgument {
        message: message.into(),
    }
}

fn anchor_position(conn: &Connection, batch: &str, id: i64) -> Result<Option<i64>, PtiloError> {
    conn.query_row(
        "SELECT position FROM recommendation_items WHERE batchId=?1 AND artworkId=?2",
        rusqlite::params![batch, id],
        |row| row.get(0),
    )
    .optional()
    .map_err(sql_error)
}

fn setting_bool(conn: &Connection, key: &str, default: bool) -> Result<bool, PtiloError> {
    let value = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key=?1",
            [key],
            |row| row.get::<_, String>(0),
        )
        .optional()
        .map_err(sql_error)?;
    Ok(value
        .and_then(|value| match value.trim_matches('"') {
            "true" | "1" => Some(true),
            "false" | "0" => Some(false),
            _ => None,
        })
        .unwrap_or(default))
}
