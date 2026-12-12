mod archive;
#[cfg(test)]
mod tests;

use std::collections::HashSet;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, Row, Transaction, params};
use serde::{Deserialize, Serialize};
use serde_json::Value;

pub use archive::{RecommendationArchive, SYNCED_RECOMMENDATION_PLACEHOLDER, SyncedBatch};

const SCHEMA: &str = include_str!("../migrations/recommendation_history_v1.sql");
const BATCH_COLUMNS: &str = "id,accountId,recommendationType,createdAt,updatedAt,lastFetchedAt,\
    status,nextCursor,itemCount,pageCount,schemaVersion,source";
const DAY: i64 = 86_400_000;

pub fn migrate(conn: &Connection) -> Result<(), PtiloError> {
    conn.execute_batch(SCHEMA).map_err(crate::sql_err)
}

#[derive(Debug, Clone, Copy, Eq, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RecommendationType {
    Illust,
    Manga,
    Novel,
    Artist,
}

impl RecommendationType {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Illust => "illust",
            Self::Manga => "manga",
            Self::Novel => "novel",
            Self::Artist => "artist",
        }
    }
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Batch {
    pub id: String,
    pub account_id: i64,
    pub recommendation_type: RecommendationType,
    pub created_at: i64,
    pub updated_at: i64,
    pub last_fetched_at: Option<i64>,
    pub status: String,
    pub next_cursor: Option<String>,
    pub item_count: i64,
    pub page_count: i64,
    pub schema_version: i64,
    pub source: String,
}

pub enum Lookup {
    IdPrefix(String),
    CreatedBetween(i64, i64),
}

pub struct NewBatch<'a> {
    pub id: &'a str,
    pub kind: RecommendationType,
    pub time: i64,
    pub last_fetched: Option<i64>,
    pub cursor: Option<&'a str>,
    pub source: &'a str,
    pub import_key: Option<&'a str>,
}

pub struct Retention {
    max_batches: i64,
    max_age_days: i64,
}

impl Retention {
    pub fn new(max_batches: i64, max_age_days: i64) -> Self {
        Self {
            max_batches: max_batches.clamp(1, 5000),
            max_age_days: max_age_days.clamp(0, 3650),
        }
    }
}

/// Account-scoped operations; mutations require a transaction supplied by the caller.
pub struct History<'a> {
    conn: &'a Connection,
    account: i64,
}

impl<'a> History<'a> {
    pub fn new(conn: &'a Connection, account: i64) -> Self {
        Self { conn, account }
    }

    pub fn batch(&self, id: &str) -> Result<Option<Batch>, PtiloError> {
        self.conn.query_row(
            &format!("SELECT {BATCH_COLUMNS} FROM recommendation_batches WHERE accountId=?1 AND id=?2"),
            params![self.account, id], decode_batch,
        ).optional().map_err(crate::sql_err)
    }

    pub fn list(
        &self,
        kinds: &[RecommendationType],
        lookup: Option<&Lookup>,
        offset: i64,
        limit: i64,
    ) -> Result<Vec<Batch>, PtiloError> {
        Ok(self
            .select_batches(kinds, lookup, offset, limit)
            .map_err(crate::sql_err)?)
    }

    /// Finds the newest local feed whose snapshots are ready to display.
    pub fn latest_displayable_feed(
        &self,
        kind: RecommendationType,
    ) -> Result<Option<Batch>, PtiloError> {
        self.conn
            .query_row(
                &format!(
                    "SELECT {BATCH_COLUMNS} FROM recommendation_batches b
                    WHERE b.accountId=?1 AND b.recommendationType=?2 AND b.itemCount>0
                    AND NOT EXISTS (
                        SELECT 1 FROM recommendation_items i
                        WHERE i.batchId=b.id AND json_extract(i.snapshot,'$.type')=?3
                    )
                    ORDER BY b.createdAt DESC,b.id DESC LIMIT 1"
                ),
                params![
                    self.account,
                    kind.as_str(),
                    SYNCED_RECOMMENDATION_PLACEHOLDER
                ],
                decode_batch,
            )
            .optional()
            .map_err(crate::sql_err)
    }

    fn select_batches(
        &self,
        kinds: &[RecommendationType],
        lookup: Option<&Lookup>,
        offset: i64,
        limit: i64,
    ) -> rusqlite::Result<Vec<Batch>> {
        let kinds = kinds
            .iter()
            .map(|kind| kind.as_str())
            .collect::<Vec<_>>()
            .join(",");
        let (prefix, start, end) = match lookup {
            Some(Lookup::IdPrefix(prefix)) => (Some(prefix.as_str()), None, None),
            Some(Lookup::CreatedBetween(start, end)) => (None, Some(start), Some(end)),
            None => (None, None, None),
        };
        let mut stmt = self.conn.prepare(&format!(
            "SELECT {BATCH_COLUMNS} FROM recommendation_batches
            WHERE accountId=?1 AND (?2='' OR instr(','||?2||',', ','||recommendationType||',')>0)
                AND (?3 IS NULL OR substr(lower(id),1,length(?3))=lower(?3))
                AND (?4 IS NULL OR (createdAt>=?4 AND createdAt<?5))
            ORDER BY createdAt DESC,id DESC LIMIT ?6 OFFSET ?7"
        ))?;
        stmt.query_map(
            params![
                self.account,
                kinds,
                prefix,
                start,
                end,
                limit.clamp(1, 101),
                offset.max(0)
            ],
            decode_batch,
        )?
        .collect()
    }

    pub fn items(&self, id: &str, offset: i64, limit: i64) -> Result<Vec<Value>, PtiloError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT i.snapshot,i.schemaVersion FROM recommendation_items i
            JOIN recommendation_batches b ON b.id=i.batchId WHERE b.accountId=?1 AND i.batchId=?2
            ORDER BY i.position LIMIT ?3 OFFSET ?4",
            )
            .map_err(crate::sql_err)?;
        let rows = stmt
            .query_map(
                params![self.account, id, limit.clamp(1, 101), offset.max(0)],
                |row| Ok((row.get::<_, String>(0)?, row.get::<_, i64>(1)?)),
            )
            .map_err(crate::sql_err)?;
        rows.map(|row| {
            let (json, version) = row.map_err(crate::sql_err)?;
            if version != 1 {
                return Err(invalid("unsupported recommendation snapshot version"));
            }
            serde_json::from_str(&json).map_err(|error| PtiloError::Storage {
                message: error.to_string(),
            })
        })
        .collect()
    }
}

pub struct HistoryWrite<'a>(History<'a>);

impl<'a> HistoryWrite<'a> {
    pub fn new(tx: &'a Transaction<'_>, account: i64) -> Self {
        Self(History::new(tx, account))
    }

    pub fn read(&self) -> &History<'a> {
        &self.0
    }

    pub fn create(&self, spec: NewBatch<'_>, items: &[Value]) -> Result<Option<Batch>, PtiloError> {
        let History { conn, account } = self.0;
        if let Some(key) = spec.import_key {
            let inserted = conn
                .execute(
                    "INSERT OR IGNORE INTO recommendation_imports VALUES (?1,?2)",
                    params![account, key],
                )
                .map_err(crate::sql_err)?;
            if inserted == 0 {
                return Ok(None);
            }
        }
        let cursor = clean_cursor(spec.cursor);
        conn.execute(
            "INSERT INTO recommendation_batches (
            id,accountId,recommendationType,createdAt,updatedAt,lastFetchedAt,status,nextCursor,
            itemCount,pageCount,schemaVersion,source) VALUES (?1,?2,?3,?4,?4,?5,?6,?7,0,1,1,?8)",
            params![
                spec.id,
                account,
                spec.kind.as_str(),
                spec.time,
                spec.last_fetched,
                status(cursor),
                cursor,
                spec.source
            ],
        )
        .map_err(crate::sql_err)?;
        let count = insert_items(conn, spec.id, items, 0, 0, spec.time)?;
        conn.execute(
            "UPDATE recommendation_batches SET itemCount=?2 WHERE id=?1",
            params![spec.id, count],
        )
        .map_err(crate::sql_err)?;
        self.0.batch(spec.id)
    }

    pub fn append(
        &self,
        id: &str,
        kind: RecommendationType,
        request: &str,
        items: &[Value],
        next: Option<&str>,
        time: i64,
    ) -> Result<Batch, PtiloError> {
        let batch = self.require_batch(id)?;
        if batch.recommendation_type != kind {
            return Err(invalid("recommendation type changed"));
        }
        if self.has_page(id, request)? {
            return Ok(batch);
        }
        if batch.next_cursor.as_deref() != Some(request) {
            return Err(invalid("recommendation cursor changed"));
        }
        let conn = self.0.conn;
        let count = insert_items(conn, id, items, batch.item_count, batch.page_count, time)?;
        conn.execute(
            "INSERT INTO recommendation_pages VALUES (?1,?2,?3)",
            params![id, request, batch.page_count],
        )
        .map_err(crate::sql_err)?;
        let cursor = match clean_cursor(next) {
            Some(cursor) if !self.has_page(id, cursor)? => Some(cursor),
            _ => None,
        };
        conn.execute(
            "UPDATE recommendation_batches SET itemCount=?2,pageCount=pageCount+1,
            updatedAt=max(updatedAt,?3),lastFetchedAt=?3,status=?4,nextCursor=?5 WHERE id=?1",
            params![id, count, time, status(clean_cursor(next)), cursor],
        )
        .map_err(crate::sql_err)?;
        self.require_batch(id)
    }

    pub fn insert_related(
        &self,
        id: &str,
        anchor: i64,
        items: &[Value],
        now: i64,
    ) -> Result<usize, PtiloError> {
        let batch = self.require_batch(id)?;
        if !matches!(
            batch.recommendation_type,
            RecommendationType::Illust | RecommendationType::Manga
        ) {
            return Err(invalid("related entries require an illustration batch"));
        }
        let conn = self.0.conn;
        let Some((position, page, snapshot)) = conn.query_row(
            "SELECT position,pageIndex,snapshot FROM recommendation_items WHERE batchId=?1 AND artworkId=?2",
            params![id, anchor], |row| Ok((row.get::<_, i64>(0)?, row.get::<_, i64>(1)?, row.get::<_, String>(2)?)),
        ).optional().map_err(crate::sql_err)? else { return Ok(0); };
        let snapshot: Value =
            serde_json::from_str(&snapshot).map_err(|error| PtiloError::Storage {
                message: error.to_string(),
            })?;
        let mut known = HashSet::new();
        let mut related = Vec::new();
        for item in items {
            let work = work_id(item)?;
            if known.insert(work) && !has_item(conn, id, work)? {
                let mut item = item.clone();
                item["recommendedFromIllustId"] = Value::from(anchor);
                item["recommendedFromTitle"] = snapshot["title"].clone();
                related.push(item);
                if related.len() == 8 {
                    break;
                }
            }
        }
        if related.is_empty() {
            return Ok(0);
        }
        let shift = batch.item_count + related.len() as i64;
        // The temporary range lies above BOTH the old and final ranges. SQLite checks uniqueness per row.
        conn.execute(
            "UPDATE recommendation_items SET position=position+?3 WHERE batchId=?1 AND position>?2",
            params![id, position, shift],
        )
        .map_err(crate::sql_err)?;
        conn.execute("UPDATE recommendation_items SET position=position-?3+?4 WHERE batchId=?1 AND position>?2",
            params![id, position + shift, shift, related.len() as i64]).map_err(crate::sql_err)?;
        insert_items(conn, id, &related, position + 1, page, now)?;
        conn.execute("UPDATE recommendation_batches SET itemCount=itemCount+?2,updatedAt=max(updatedAt,?3) WHERE id=?1",
            params![id, related.len() as i64, now]).map_err(crate::sql_err)?;
        Ok(related.len())
    }

    pub fn delete(&self, id: &str) -> Result<bool, PtiloError> {
        if !self.remove_batch(id)? {
            return Ok(false);
        }
        self.record_deletion(id)?;
        Ok(true)
    }

    pub fn clear(&self, kind: Option<RecommendationType>, now: i64) -> Result<usize, PtiloError> {
        if kind.is_none() {
            self.record_clear(now)?;
        }
        let ids = self.ids_where(
            "(?2 IS NULL OR recommendationType=?2)",
            [kind.map(RecommendationType::as_str)],
        )?;
        for id in &ids {
            self.delete(id)?;
        }
        Ok(ids.len())
    }

    pub fn roll_artist(&self, keep: &str) -> Result<(), PtiloError> {
        let ids = self.ids_where("recommendationType='artist' AND id<>?2", [keep])?;
        for id in ids {
            self.delete(&id)?;
        }
        Ok(())
    }

    pub fn prune(&self, retention: Retention, now: i64) -> Result<usize, PtiloError> {
        let cutoff = if retention.max_age_days == 0 {
            i64::MIN
        } else {
            now.saturating_sub(retention.max_age_days * DAY)
        };
        let ids = self.ids_where(
            "(createdAt<?2 OR id IN (SELECT id FROM recommendation_batches
            WHERE accountId=?1 ORDER BY createdAt DESC,id DESC LIMIT -1 OFFSET ?3))",
            [cutoff, retention.max_batches],
        )?;
        // Automatic device retention is not an explicit cloud delete (CMP semantics).
        for id in &ids {
            self.remove_batch(id)?;
        }
        Ok(ids.len())
    }

    fn remove_batch(&self, id: &str) -> Result<bool, PtiloError> {
        let conn = self.0.conn;
        if self.0.batch(id)?.is_none() {
            return Ok(false);
        }
        // Same as CMP: also works for installations whose connection has FK enforcement disabled.
        conn.execute("DELETE FROM recommendation_items WHERE batchId=?1", [id])
            .map_err(crate::sql_err)?;
        conn.execute("DELETE FROM recommendation_pages WHERE batchId=?1", [id])
            .map_err(crate::sql_err)?;
        conn.execute(
            "DELETE FROM recommendation_batches WHERE accountId=?1 AND id=?2",
            params![self.0.account, id],
        )
        .map_err(crate::sql_err)
        .map(|count| count != 0)
    }

    fn ids_where<P: rusqlite::ToSql>(
        &self,
        condition: &str,
        extra: impl IntoIterator<Item = P>,
    ) -> Result<Vec<String>, PtiloError> {
        let mut params: Vec<Box<dyn rusqlite::ToSql + '_>> = vec![Box::new(self.0.account)];
        params.extend(
            extra
                .into_iter()
                .map(|p| Box::new(p) as Box<dyn rusqlite::ToSql>),
        );
        let mut stmt = self
            .0
            .conn
            .prepare(&format!(
                "SELECT id FROM recommendation_batches WHERE accountId=?1 AND {condition}"
            ))
            .map_err(crate::sql_err)?;
        stmt.query_map(rusqlite::params_from_iter(params), |row| row.get(0))
            .map_err(crate::sql_err)?
            .collect::<Result<Vec<_>, _>>()
            .map_err(crate::sql_err)
    }

    fn require_batch(&self, id: &str) -> Result<Batch, PtiloError> {
        let batch = self.0.batch(id)?.ok_or_else(|| PtiloError::NotFound {
            message: "recommendation batch not found".into(),
        })?;
        if batch.schema_version != 1 {
            return Err(invalid("unsupported recommendation batch version"));
        }
        Ok(batch)
    }

    fn has_page(&self, id: &str, cursor: &str) -> Result<bool, PtiloError> {
        self.0.conn.query_row("SELECT EXISTS(SELECT 1 FROM recommendation_pages WHERE batchId=?1 AND requestCursor=?2)",
            params![id, cursor], |row| row.get(0)).map_err(crate::sql_err)
    }
}

fn decode_batch(row: &Row<'_>) -> rusqlite::Result<Batch> {
    let kind = row.get::<_, String>(2)?;
    let kind = match kind.as_str() {
        "illust" => RecommendationType::Illust,
        "manga" => RecommendationType::Manga,
        "novel" => RecommendationType::Novel,
        "artist" => RecommendationType::Artist,
        _ => return Err(rusqlite::Error::InvalidQuery),
    };
    Ok(Batch {
        id: row.get(0)?,
        account_id: row.get(1)?,
        recommendation_type: kind,
        created_at: row.get(3)?,
        updated_at: row.get(4)?,
        last_fetched_at: row.get(5)?,
        status: row.get(6)?,
        next_cursor: row.get(7)?,
        item_count: row.get(8)?,
        page_count: row.get(9)?,
        schema_version: row.get(10)?,
        source: row.get(11)?,
    })
}

fn insert_items(
    conn: &Connection,
    id: &str,
    items: &[Value],
    mut position: i64,
    page: i64,
    time: i64,
) -> Result<i64, PtiloError> {
    let mut stmt = conn
        .prepare_cached(
            "INSERT INTO recommendation_items VALUES (?1,?2,?3,?4,?5,?6,1)
        ON CONFLICT(batchId,artworkId) DO NOTHING",
        )
        .map_err(crate::sql_err)?;
    for item in items {
        let work = work_id(item)?;
        position += stmt
            .execute(params![id, work, position, page, item.to_string(), time])
            .map_err(crate::sql_err)? as i64;
    }
    Ok(position)
}

fn has_item(conn: &Connection, batch: &str, id: i64) -> Result<bool, PtiloError> {
    conn.query_row(
        "SELECT EXISTS(SELECT 1 FROM recommendation_items WHERE batchId=?1 AND artworkId=?2)",
        params![batch, id],
        |row| row.get(0),
    )
    .map_err(crate::sql_err)
}

fn work_id(item: &Value) -> Result<i64, PtiloError> {
    item.get("id")
        .and_then(Value::as_i64)
        .filter(|id| *id > 0)
        .ok_or_else(|| invalid("invalid recommendation item id"))
}

fn clean_cursor(cursor: Option<&str>) -> Option<&str> {
    cursor.filter(|cursor| !cursor.trim().is_empty())
}
fn status(cursor: Option<&str>) -> &'static str {
    if cursor.is_some() {
        "PARTIAL"
    } else {
        "COMPLETE"
    }
}
fn invalid(message: &str) -> PtiloError {
    PtiloError::InvalidArgument {
        message: message.into(),
    }
}
