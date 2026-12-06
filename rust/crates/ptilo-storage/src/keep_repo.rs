use ptilo_contracts::PtiloError;
use rusqlite::{Connection, params};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct KeepEntry {
    pub artwork_id: i64,
    pub created_at: i64,
}

/// Rust repository operating directly on Room's `ptilo_keeps(artworkId, createdAt)` table.
pub struct SqliteKeepRepository<'a> {
    conn: &'a Connection,
}

impl<'a> SqliteKeepRepository<'a> {
    pub const fn new(conn: &'a Connection) -> Self {
        Self { conn }
    }

    pub fn add(&self, artwork_id: i64, created_at: i64) -> Result<(), PtiloError> {
        self.conn
            .execute(
                "INSERT OR REPLACE INTO ptilo_keeps (artworkId, createdAt) VALUES (?1, ?2);",
                params![artwork_id, created_at],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn remove(&self, artwork_id: i64) -> Result<bool, PtiloError> {
        let affected = self
            .conn
            .execute(
                "DELETE FROM ptilo_keeps WHERE artworkId = ?1;",
                params![artwork_id],
            )
            .map_err(sql_err)?;
        Ok(affected > 0)
    }

    pub fn is_kept(&self, artwork_id: i64) -> Result<bool, PtiloError> {
        let count: i64 = self
            .conn
            .query_row(
                "SELECT COUNT(*) FROM ptilo_keeps WHERE artworkId = ?1;",
                params![artwork_id],
                |row| row.get(0),
            )
            .map_err(sql_err)?;
        Ok(count > 0)
    }

    pub fn toggle(&self, artwork_id: i64, now_ms: i64) -> Result<bool, PtiloError> {
        if self.is_kept(artwork_id)? {
            self.remove(artwork_id)?;
            Ok(false)
        } else {
            self.add(artwork_id, now_ms)?;
            Ok(true)
        }
    }

    pub fn list(&self) -> Result<Vec<KeepEntry>, PtiloError> {
        let mut stmt = self
            .conn
            .prepare("SELECT artworkId, createdAt FROM ptilo_keeps ORDER BY createdAt DESC;")
            .map_err(sql_err)?;
        let rows = stmt
            .query_map([], |row| {
                Ok(KeepEntry {
                    artwork_id: row.get(0)?,
                    created_at: row.get(1)?,
                })
            })
            .map_err(sql_err)?;
        let mut out = Vec::new();
        for r in rows {
            out.push(r.map_err(sql_err)?);
        }
        Ok(out)
    }
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
