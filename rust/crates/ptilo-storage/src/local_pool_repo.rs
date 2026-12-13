use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LocalCollectionPoolRow {
    pub pool_id: String,
    pub name: String,
    pub source_id: String,
    pub seed_query: String,
    pub max_rating: String,
    pub max_pages_per_run: i32,
    pub max_artworks: i32,
    pub auto_interval_minutes: i32,
    pub enabled: bool,
    pub status: String,
    pub created_at: i64,
    pub updated_at: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LocalCollectedArtworkRow {
    pub source_id: String,
    pub native_id: String,
    pub title: String,
    pub author_name: String,
    pub rating: String,
    pub rating_severity: i32,
    pub media_type: String,
    pub score: i32,
    pub favorite_count: i32,
    pub width: i32,
    pub height: i32,
    pub md5: String,
    pub source_url: String,
    pub published_at: Option<i64>,
    pub collected_at: i64,
    pub updated_at: i64,
    pub payload_json: String,
}

/// Rust repository operating directly on Room v14's 5 on-demand local tag-pool tables.
pub struct SqliteLocalPoolRepository<'a> {
    conn: &'a Connection,
}

impl<'a> SqliteLocalPoolRepository<'a> {
    pub const fn new(conn: &'a Connection) -> Self {
        Self { conn }
    }

    pub fn upsert_pool(&self, pool: &LocalCollectionPoolRow) -> Result<(), PtiloError> {
        self.conn
            .execute(
                "INSERT OR REPLACE INTO local_collection_pools
                 (poolId, name, sourceId, seedQuery, maxRating, maxPagesPerRun, maxArtworks,
                  autoIntervalMinutes, enabled, status, createdAt, updatedAt)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12);",
                params![
                    pool.pool_id,
                    pool.name,
                    pool.source_id,
                    pool.seed_query,
                    pool.max_rating,
                    pool.max_pages_per_run,
                    pool.max_artworks,
                    pool.auto_interval_minutes,
                    if pool.enabled { 1 } else { 0 },
                    pool.status,
                    pool.created_at,
                    pool.updated_at,
                ],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn upsert_artwork_with_tags(
        &self,
        pool_id: &str,
        artwork: &LocalCollectedArtworkRow,
        tags: &[(String, String)],
        linked_at: i64,
    ) -> Result<(), PtiloError> {
        self.conn
            .execute(
                "INSERT OR REPLACE INTO local_collected_artworks
                 (sourceId, nativeId, title, authorName, rating, ratingSeverity, mediaType,
                  score, favoriteCount, width, height, md5, sourceUrl, publishedAt,
                  collectedAt, updatedAt, payloadJson)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17);",
                params![
                    artwork.source_id,
                    artwork.native_id,
                    artwork.title,
                    artwork.author_name,
                    artwork.rating,
                    artwork.rating_severity,
                    artwork.media_type,
                    artwork.score,
                    artwork.favorite_count,
                    artwork.width,
                    artwork.height,
                    artwork.md5,
                    artwork.source_url,
                    artwork.published_at,
                    artwork.collected_at,
                    artwork.updated_at,
                    artwork.payload_json,
                ],
            )
            .map_err(sql_err)?;

        self.conn
            .execute(
                "DELETE FROM local_collected_artwork_tags WHERE sourceId = ?1 AND nativeId = ?2;",
                params![artwork.source_id, artwork.native_id],
            )
            .map_err(sql_err)?;

        for (tag_name, category) in tags {
            self.conn
                .execute(
                    "INSERT OR REPLACE INTO local_collected_artwork_tags (sourceId, nativeId, tagName, category)
                     VALUES (?1, ?2, ?3, ?4);",
                    params![artwork.source_id, artwork.native_id, tag_name, category],
                )
                .map_err(sql_err)?;
        }

        self.conn
            .execute(
                "INSERT OR IGNORE INTO local_pool_artwork_links (poolId, sourceId, nativeId, linkedAt)
                 VALUES (?1, ?2, ?3, ?4);",
                params![pool_id, artwork.source_id, artwork.native_id, linked_at],
            )
            .map_err(sql_err)?;

        Ok(())
    }

    /// Multi-tag intersection + exclusion query bypassing upstream Danbooru/Moebooru tag limits.
    pub fn query_pool_native_ids(
        &self,
        pool_id: &str,
        include_tags: &[String],
        exclude_tags: &[String],
    ) -> Result<Vec<String>, PtiloError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT a.sourceId, a.nativeId, a.score
                 FROM local_collected_artworks a
                 INNER JOIN local_pool_artwork_links l
                   ON l.sourceId = a.sourceId AND l.nativeId = a.nativeId
                 WHERE l.poolId = ?1
                 ORDER BY CASE WHEN l.poolId GLOB 'snapshot:*' THEN l.linkedAt END ASC,
                          a.score DESC, a.nativeId ASC;",
            )
            .map_err(sql_err)?;

        let candidates: Vec<(String, String)> = stmt
            .query_map(params![pool_id], |row| Ok((row.get(0)?, row.get(1)?)))
            .map_err(sql_err)?
            .collect::<Result<_, _>>()
            .map_err(sql_err)?;

        let mut matched = Vec::new();
        for (source_id, native_id) in candidates {
            let mut tag_stmt = self
                .conn
                .prepare(
                    "SELECT tagName FROM local_collected_artwork_tags WHERE sourceId = ?1 AND nativeId = ?2;",
                )
                .map_err(sql_err)?;
            let work_tags: Vec<String> = tag_stmt
                .query_map(params![source_id, native_id], |row| row.get(0))
                .map_err(sql_err)?
                .collect::<Result<_, _>>()
                .map_err(sql_err)?;

            let has_all = include_tags
                .iter()
                .all(|req| work_tags.iter().any(|t| t.eq_ignore_ascii_case(req)));
            let has_excluded = exclude_tags
                .iter()
                .any(|exc| work_tags.iter().any(|t| t.eq_ignore_ascii_case(exc)));

            if has_all && !has_excluded {
                matched.push(native_id);
            }
        }
        Ok(matched)
    }

    pub fn count_pool_artworks(&self, pool_id: &str) -> Result<i64, PtiloError> {
        self.conn
            .query_row(
                "SELECT COUNT(*) FROM local_pool_artwork_links WHERE poolId = ?1;",
                params![pool_id],
                |row| row.get(0),
            )
            .map_err(sql_err)
    }
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
