use std::collections::{BTreeSet, HashMap, HashSet};

use rusqlite::{OptionalExtension, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use super::{
    DAY, History, HistoryWrite, NewBatch, PtiloError, RecommendationType, insert_items, invalid,
};

const SYNC_SOURCE: &str = "ptilo-reading-cloud";
pub const SYNCED_RECOMMENDATION_PLACEHOLDER: &str = "ptilo-reading-cloud-ref";

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default, rename_all = "camelCase")]
pub struct RecommendationArchive {
    pub batches: Vec<SyncedBatch>,
    pub deleted: BTreeSet<String>,
    pub cleared_through: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncedBatch {
    pub id: String,
    #[serde(rename = "type")]
    pub kind: RecommendationType,
    pub created_at: i64,
    pub updated_at: i64,
    pub works: Vec<i64>,
}

impl RecommendationArchive {
    pub fn merge(mut self, other: Self, now: i64) -> Self {
        self.cleared_through = self.cleared_through.max(other.cleared_through);
        self.deleted.extend(other.deleted);
        let mut by_id = HashMap::<String, SyncedBatch>::new();
        for batch in self.batches.into_iter().chain(other.batches) {
            if self.deleted.contains(&batch.id)
                || batch.created_at <= self.cleared_through
                || batch.created_at < now.saturating_sub(30 * DAY)
            {
                continue;
            }
            match by_id.entry(batch.id.clone()) {
                std::collections::hash_map::Entry::Vacant(entry) => {
                    entry.insert(batch);
                }
                std::collections::hash_map::Entry::Occupied(mut entry) => {
                    if compare_versions(&batch, entry.get()).is_gt() {
                        entry.insert(batch);
                    }
                }
            }
        }
        self.batches = by_id.into_values().collect();
        self.batches
            .sort_unstable_by(|a, b| (b.created_at, &b.id).cmp(&(a.created_at, &a.id)));
        self.batches.truncate(100);
        self
    }
}

fn compare_versions(a: &SyncedBatch, b: &SyncedBatch) -> std::cmp::Ordering {
    (a.updated_at, a.works.len())
        .cmp(&(b.updated_at, b.works.len()))
        .then_with(|| {
            a.works
                .iter()
                .map(i64::to_string)
                .collect::<Vec<_>>()
                .join(",")
                .cmp(
                    &b.works
                        .iter()
                        .map(i64::to_string)
                        .collect::<Vec<_>>()
                        .join(","),
                )
        })
        .then_with(|| (a.created_at, a.kind.as_str()).cmp(&(b.created_at, b.kind.as_str())))
}

impl History<'_> {
    pub fn archive(&self, now: i64) -> Result<RecommendationArchive, PtiloError> {
        let mut archive = RecommendationArchive::default();
        let mut stmt = self
            .conn
            .prepare("SELECT key,clearedThrough FROM recommendation_sync_meta WHERE accountId=?1")
            .map_err(crate::sql_err)?;
        for row in stmt
            .query_map([self.account], |row| {
                Ok((row.get::<_, String>(0)?, row.get::<_, i64>(1)?))
            })
            .map_err(crate::sql_err)?
        {
            let (key, time) = row.map_err(crate::sql_err)?;
            if key == "clear" {
                archive.cleared_through = time;
            } else if let Some(id) = key.strip_prefix("d:") {
                archive.deleted.insert(id.to_owned());
            }
        }
        let bounds = super::Lookup::CreatedBetween(now.saturating_sub(30 * DAY), i64::MAX);
        let mut items = self
            .conn
            .prepare_cached(
                "SELECT artworkId FROM recommendation_items WHERE batchId=?1 ORDER BY position",
            )
            .map_err(crate::sql_err)?;
        for batch in self.list(&[], Some(&bounds), 0, 100)? {
            let works = items
                .query_map([&batch.id], |row| row.get(0))
                .map_err(crate::sql_err)?
                .collect::<Result<Vec<_>, _>>()
                .map_err(crate::sql_err)?;
            archive.batches.push(SyncedBatch {
                id: batch.id,
                kind: batch.recommendation_type,
                created_at: batch.created_at,
                updated_at: batch.updated_at,
                works,
            });
        }
        Ok(archive.merge(RecommendationArchive::default(), now))
    }
}

impl HistoryWrite<'_> {
    pub fn merge_archive(
        &self,
        remote: RecommendationArchive,
        now: i64,
    ) -> Result<RecommendationArchive, PtiloError> {
        let local = self.0.archive(now)?;
        let merged = local.clone().merge(remote, now);
        for id in &merged.deleted {
            if !local.deleted.contains(id) {
                self.record_deletion(id)?;
            }
            self.remove_batch(id)?;
        }
        if merged.cleared_through > 0 {
            self.record_clear(merged.cleared_through)?;
            for id in self.ids_where("createdAt<=?2", [merged.cleared_through])? {
                self.remove_batch(&id)?;
            }
        }
        for batch in &merged.batches {
            if !local.batches.contains(batch) {
                self.import_cloud(batch)?;
            }
        }
        Ok(merged)
    }

    pub(super) fn record_deletion(&self, id: &str) -> Result<(), PtiloError> {
        self.0
            .conn
            .execute(
                "INSERT OR IGNORE INTO recommendation_sync_meta (accountId,key) VALUES (?1,?2)",
                params![self.0.account, format!("d:{id}")],
            )
            .map_err(crate::sql_err)?;
        Ok(())
    }

    pub(super) fn record_clear(&self, now: i64) -> Result<(), PtiloError> {
        self.0.conn.execute("INSERT INTO recommendation_sync_meta VALUES (?1,'clear',?2)
            ON CONFLICT(accountId,key) DO UPDATE SET clearedThrough=max(clearedThrough,excluded.clearedThrough)",
            params![self.0.account, now]).map_err(crate::sql_err)?;
        Ok(())
    }

    fn import_cloud(&self, batch: &SyncedBatch) -> Result<(), PtiloError> {
        let mut ids = HashSet::new();
        if batch.id.trim().is_empty()
            || batch.id.len() > 128
            || !batch.works.iter().all(|id| *id > 0 && ids.insert(*id))
        {
            return Err(invalid("invalid recommendation archive batch"));
        }
        let conn = self.0.conn;
        let existing = conn
            .query_row(
                "SELECT accountId,source FROM recommendation_batches WHERE id=?1",
                [&batch.id],
                |row| Ok((row.get::<_, i64>(0)?, row.get::<_, String>(1)?)),
            )
            .optional()
            .map_err(crate::sql_err)?;
        if let Some((account, source)) = &existing
            && (*account != self.0.account || source != SYNC_SOURCE)
        {
            return Ok(());
        }
        if existing.is_none() {
            self.create(
                NewBatch {
                    id: &batch.id,
                    kind: batch.kind,
                    time: batch.created_at,
                    last_fetched: None,
                    cursor: None,
                    source: SYNC_SOURCE,
                    import_key: None,
                },
                &[],
            )?;
        }
        let mut stmt = conn
            .prepare_cached("SELECT artworkId,snapshot FROM recommendation_items WHERE batchId=?1")
            .map_err(crate::sql_err)?;
        let cached = stmt
            .query_map([&batch.id], |row| {
                Ok((row.get::<_, i64>(0)?, row.get::<_, String>(1)?))
            })
            .map_err(crate::sql_err)?
            .collect::<Result<HashMap<_, _>, _>>()
            .map_err(crate::sql_err)?;
        let items: Vec<Value> = batch
            .works
            .iter()
            .map(|id| {
                cached
                    .get(id)
                    .and_then(|text| serde_json::from_str(text).ok())
                    .unwrap_or_else(|| json!({"id":id,"type":SYNCED_RECOMMENDATION_PLACEHOLDER}))
            })
            .collect();
        conn.execute(
            "DELETE FROM recommendation_items WHERE batchId=?1",
            [&batch.id],
        )
        .map_err(crate::sql_err)?;
        insert_items(conn, &batch.id, &items, 0, 0, batch.updated_at)?;
        conn.execute(
            "UPDATE recommendation_batches SET updatedAt=?2,itemCount=?3 WHERE id=?1",
            params![batch.id, batch.updated_at, items.len() as i64],
        )
        .map_err(crate::sql_err)?;
        Ok(())
    }

    pub fn hydrate(&self, id: &str, items: &[Value]) -> Result<usize, PtiloError> {
        self.require_batch(id)?;
        let mut count = 0;
        for item in items {
            let work = super::work_id(item)?;
            if item.get("type").and_then(Value::as_str) == Some(SYNCED_RECOMMENDATION_PLACEHOLDER) {
                continue;
            }
            count += self
                .0
                .conn
                .execute(
                    "UPDATE recommendation_items SET snapshot=?3
                WHERE batchId=?1 AND artworkId=?2 AND json_extract(snapshot,'$.type')=?4",
                    params![
                        id,
                        work,
                        item.to_string(),
                        SYNCED_RECOMMENDATION_PLACEHOLDER
                    ],
                )
                .map_err(crate::sql_err)?;
        }
        Ok(count)
    }
}
