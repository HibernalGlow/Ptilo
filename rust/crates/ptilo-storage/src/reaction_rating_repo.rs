use std::collections::BTreeMap;

use ptilo_contracts::PtiloError;
use rusqlite::{OptionalExtension, params};
use serde::{Deserialize, Serialize};

use crate::reaction_repo::{ReactionSubject, SqliteReactionRepository};

pub const REACTION_RATINGS_TABLE_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_reaction_ratings (
    subjectType TEXT NOT NULL,
    subjectKey TEXT NOT NULL,
    scoreTenths INTEGER NOT NULL,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL,
    deletedAt INTEGER,
    PRIMARY KEY(subjectType, subjectKey)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_reaction_ratings_active
    ON ptilo_reaction_ratings(subjectType, deletedAt, scoreTenths DESC);
"#;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReactionRatingRow {
    pub subject_type: ReactionSubject,
    pub subject_key: String,
    pub score_tenths: i64,
    pub created_at: i64,
    pub updated_at: i64,
    pub deleted_at: Option<i64>,
}

/// Converts integer tenths (`0..=100`) to `f64` (`0.0..=10.0`).
#[inline]
pub fn rating_tenths_to_f64(tenths: i64) -> f64 {
    tenths.clamp(0, 100) as f64 / 10.0
}

/// Validates and quantizes a raw floating-point score into integer tenths (`0..=100`).
pub fn clamp_rating_to_tenths(raw: f64) -> Result<i64, PtiloError> {
    if !raw.is_finite() {
        return Err(PtiloError::InvalidArgument {
            message: format!("rating must be finite, got {raw}"),
        });
    }
    Ok((raw.clamp(0.0, 10.0) * 10.0).round() as i64)
}

impl<'a> SqliteReactionRepository<'a> {
    pub fn get_rating(
        &self,
        subject: ReactionSubject,
        subject_key: &str,
    ) -> Result<Option<i64>, PtiloError> {
        self.conn
            .query_row(
                "SELECT scoreTenths FROM ptilo_reaction_ratings \
                 WHERE subjectType = ?1 AND subjectKey = ?2 AND deletedAt IS NULL LIMIT 1;",
                params![subject.as_str(), subject_key.trim()],
                |r| r.get::<_, i64>(0),
            )
            .optional()
            .map_err(sql_err)
    }

    pub fn get_rating_row(
        &self,
        subject: ReactionSubject,
        subject_key: &str,
    ) -> Result<Option<ReactionRatingRow>, PtiloError> {
        self.conn
            .query_row(
                "SELECT subjectType, subjectKey, scoreTenths, createdAt, updatedAt, deletedAt \
                 FROM ptilo_reaction_ratings \
                 WHERE subjectType = ?1 AND subjectKey = ?2 LIMIT 1;",
                params![subject.as_str(), subject_key.trim()],
                map_rating_row,
            )
            .optional()
            .map_err(sql_err)
    }

    pub fn batch_get_ratings(
        &self,
        subject: ReactionSubject,
        keys: &[String],
    ) -> Result<BTreeMap<String, i64>, PtiloError> {
        let mut out = BTreeMap::new();
        for raw in keys {
            let trimmed = raw.trim();
            if trimmed.is_empty() || out.contains_key(trimmed) {
                continue;
            }
            if let Some(tenths) = self.get_rating(subject, trimmed)? {
                out.insert(trimmed.to_string(), tenths);
            }
        }
        Ok(out)
    }

    pub fn list_all_ratings(
        &self,
        include_deleted: bool,
    ) -> Result<Vec<ReactionRatingRow>, PtiloError> {
        let sql = if include_deleted {
            "SELECT subjectType, subjectKey, scoreTenths, createdAt, updatedAt, deletedAt \
             FROM ptilo_reaction_ratings ORDER BY updatedAt DESC, subjectType ASC, subjectKey ASC;"
        } else {
            "SELECT subjectType, subjectKey, scoreTenths, createdAt, updatedAt, deletedAt \
             FROM ptilo_reaction_ratings WHERE deletedAt IS NULL \
             ORDER BY scoreTenths DESC, updatedAt DESC, subjectType ASC, subjectKey ASC;"
        };
        let mut stmt = self.conn.prepare(sql).map_err(sql_err)?;
        let rows = stmt.query_map([], map_rating_row).map_err(sql_err)?;
        let mut out = Vec::new();
        for item in rows {
            out.push(item.map_err(sql_err)?);
        }
        Ok(out)
    }

    pub fn upsert_rating(
        &self,
        subject: ReactionSubject,
        subject_key: &str,
        score_tenths: i64,
        now_ms: i64,
    ) -> Result<(), PtiloError> {
        let key = subject_key.trim();
        if key.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "subjectKey is required".into(),
            });
        }
        let clamped = score_tenths.clamp(0, 100);
        self.conn
            .execute(
                "INSERT INTO ptilo_reaction_ratings \
                 (subjectType, subjectKey, scoreTenths, createdAt, updatedAt, deletedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?4, NULL) \
                 ON CONFLICT(subjectType, subjectKey) DO UPDATE SET \
                     scoreTenths = excluded.scoreTenths, \
                     updatedAt = excluded.updatedAt, \
                     deletedAt = NULL;",
                params![subject.as_str(), key, clamped, now_ms],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn upsert_rating_row(&self, row: &ReactionRatingRow) -> Result<(), PtiloError> {
        let key = row.subject_key.trim();
        if key.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "subjectKey is required".into(),
            });
        }
        let clamped = row.score_tenths.clamp(0, 100);
        self.conn
            .execute(
                "INSERT INTO ptilo_reaction_ratings \
                 (subjectType, subjectKey, scoreTenths, createdAt, updatedAt, deletedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6) \
                 ON CONFLICT(subjectType, subjectKey) DO UPDATE SET \
                     scoreTenths = excluded.scoreTenths, \
                     createdAt = MIN(ptilo_reaction_ratings.createdAt, excluded.createdAt), \
                     updatedAt = excluded.updatedAt, \
                     deletedAt = excluded.deletedAt;",
                params![
                    row.subject_type.as_str(),
                    key,
                    clamped,
                    row.created_at,
                    row.updated_at,
                    row.deleted_at,
                ],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn tombstone_rating(
        &self,
        subject: ReactionSubject,
        subject_key: &str,
        now_ms: i64,
    ) -> Result<bool, PtiloError> {
        let affected = self
            .conn
            .execute(
                "UPDATE ptilo_reaction_ratings SET deletedAt = ?3, updatedAt = ?3 \
                 WHERE subjectType = ?1 AND subjectKey = ?2 AND deletedAt IS NULL;",
                params![subject.as_str(), subject_key.trim(), now_ms],
            )
            .map_err(sql_err)?;
        Ok(affected > 0)
    }

    pub fn merge_rating_subject_keys(
        &self,
        subject: ReactionSubject,
        from_keys: &[String],
        to_key: &str,
        now_ms: i64,
    ) -> Result<usize, PtiloError> {
        let target = to_key.trim();
        if target.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "target subjectKey is required".into(),
            });
        }
        let mut active_sources: Vec<ReactionRatingRow> = Vec::new();
        for raw_from in from_keys {
            let from = raw_from.trim();
            if from.is_empty() || from == target {
                continue;
            }
            if let Some(src) = self.get_rating_row(subject, from)?
                && src.deleted_at.is_none()
            {
                active_sources.push(src);
            }
        }
        let mut merged_count = 0_usize;
        if let Some(winner) = active_sources
            .iter()
            .max_by_key(|row| (row.updated_at, row.created_at, row.score_tenths))
        {
            let existing_target = self.get_rating_row(subject, target)?;
            let should_write = match existing_target {
                None => true,
                Some(ref cur) => {
                    let cur_ts = cur.deleted_at.unwrap_or(cur.updated_at).max(cur.updated_at);
                    winner.updated_at >= cur_ts
                }
            };
            if should_write {
                self.upsert_rating_row(&ReactionRatingRow {
                    subject_type: subject,
                    subject_key: target.to_string(),
                    score_tenths: winner.score_tenths,
                    created_at: winner.created_at,
                    updated_at: winner.updated_at.max(now_ms),
                    deleted_at: None,
                })?;
                merged_count = active_sources.len();
            }
        }
        for src in &active_sources {
            self.tombstone_rating(subject, &src.subject_key, now_ms)?;
        }
        Ok(merged_count)
    }
}

fn map_rating_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<ReactionRatingRow> {
    let raw_subject: String = row.get(0)?;
    let subject_type = match raw_subject.as_str() {
        "artist" => ReactionSubject::Artist,
        _ => ReactionSubject::Artwork,
    };
    Ok(ReactionRatingRow {
        subject_type,
        subject_key: row.get(1)?,
        score_tenths: row.get(2)?,
        created_at: row.get(3)?,
        updated_at: row.get(4)?,
        deleted_at: row.get(5)?,
    })
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use rusqlite::Connection;

    use super::*;
    use crate::ROOM_V14_BASELINE_SQL;
    use crate::reaction_repo::ensure_reactions_schema_and_seed;

    fn open_db() -> Connection {
        let conn = Connection::open_in_memory().expect("open memory db");
        conn.execute_batch(ROOM_V14_BASELINE_SQL)
            .expect("room v14 baseline");
        ensure_reactions_schema_and_seed(&conn, 1_765_000_000_000).expect("seed reactions");
        conn
    }

    #[test]
    fn rating_quantization_rejects_non_finite_and_clamps_bounds() {
        assert!(clamp_rating_to_tenths(f64::NAN).is_err());
        assert!(clamp_rating_to_tenths(f64::INFINITY).is_err());
        assert_eq!(clamp_rating_to_tenths(-1.5).unwrap(), 0);
        assert_eq!(clamp_rating_to_tenths(12.3).unwrap(), 100);
        assert_eq!(clamp_rating_to_tenths(8.64).unwrap(), 86);
        assert_eq!(clamp_rating_to_tenths(8.66).unwrap(), 87);
        assert_eq!(rating_tenths_to_f64(86), 8.6);
        assert_eq!(rating_tenths_to_f64(100), 10.0);
    }

    #[test]
    fn rating_crud_scope_isolation_and_identity_merge_keep_v14() {
        let conn = open_db();
        let version: i64 = conn
            .query_row("PRAGMA user_version;", [], |r| r.get(0))
            .unwrap();
        assert_eq!(version, 14);

        let repo = SqliteReactionRepository::new(&conn);
        repo.upsert_rating(ReactionSubject::Artwork, "pixiv:101", 86, 100)
            .unwrap();
        repo.upsert_rating(ReactionSubject::Artist, "pixiv:101", 92, 200)
            .unwrap();
        assert_eq!(
            repo.get_rating(ReactionSubject::Artwork, "pixiv:101")
                .unwrap(),
            Some(86)
        );
        assert_eq!(
            repo.get_rating(ReactionSubject::Artist, "pixiv:101")
                .unwrap(),
            Some(92)
        );

        repo.upsert_rating(ReactionSubject::Artist, "kemono:fanbox:5", 95, 300)
            .unwrap();
        let merged = repo
            .merge_rating_subject_keys(
                ReactionSubject::Artist,
                &["pixiv:101".into(), "kemono:fanbox:5".into()],
                "identity:artist_1",
                400,
            )
            .unwrap();
        assert_eq!(merged, 2);
        assert_eq!(
            repo.get_rating(ReactionSubject::Artist, "identity:artist_1")
                .unwrap(),
            Some(95)
        );
        assert_eq!(
            repo.get_rating(ReactionSubject::Artist, "pixiv:101")
                .unwrap(),
            None
        );
        assert!(
            repo.tombstone_rating(ReactionSubject::Artwork, "pixiv:101", 500)
                .unwrap()
        );
        assert_eq!(
            repo.get_rating(ReactionSubject::Artwork, "pixiv:101")
                .unwrap(),
            None
        );
    }
}
