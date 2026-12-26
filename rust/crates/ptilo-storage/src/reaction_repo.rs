use std::collections::BTreeMap;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde::{Deserialize, Serialize};

pub const REACTIONS_TABLES_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_reaction_emojis (
    emojiId TEXT NOT NULL PRIMARY KEY,
    glyph TEXT NOT NULL,
    imageRef TEXT NOT NULL DEFAULT '',
    label TEXT NOT NULL,
    groupKey TEXT NOT NULL,
    builtin INTEGER NOT NULL DEFAULT 0,
    sortOrder INTEGER NOT NULL DEFAULT 0,
    equivalentTag TEXT,
    updatedAt INTEGER NOT NULL,
    deletedAt INTEGER
);
CREATE INDEX IF NOT EXISTS idx_ptilo_reaction_emojis_order
    ON ptilo_reaction_emojis(deletedAt, sortOrder, emojiId);

CREATE TABLE IF NOT EXISTS ptilo_reactions (
    subjectType TEXT NOT NULL,
    subjectKey TEXT NOT NULL,
    emojiId TEXT NOT NULL,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL,
    deletedAt INTEGER,
    PRIMARY KEY(subjectType, subjectKey, emojiId)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_reactions_subject
    ON ptilo_reactions(subjectType, subjectKey, deletedAt);
CREATE INDEX IF NOT EXISTS idx_ptilo_reactions_emoji
    ON ptilo_reactions(subjectType, emojiId, deletedAt);

CREATE TABLE IF NOT EXISTS ptilo_keep_flags (
    accountId INTEGER NOT NULL DEFAULT 0,
    sourceId TEXT NOT NULL DEFAULT 'pixiv',
    nativeId TEXT NOT NULL,
    explicitKeep INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL,
    deletedAt INTEGER,
    PRIMARY KEY(accountId, sourceId, nativeId)
);

CREATE TABLE IF NOT EXISTS ptilo_reaction_recent (
    subjectType TEXT NOT NULL,
    emojiId TEXT NOT NULL,
    lastUsedAt INTEGER NOT NULL,
    PRIMARY KEY(subjectType, emojiId)
);

CREATE TABLE IF NOT EXISTS ptilo_saved_views (
    viewId TEXT NOT NULL PRIMARY KEY,
    name TEXT NOT NULL,
    filterJson TEXT NOT NULL,
    sortOrder INTEGER NOT NULL DEFAULT 0,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL,
    deletedAt INTEGER
);
CREATE INDEX IF NOT EXISTS idx_ptilo_saved_views_order
    ON ptilo_saved_views(deletedAt, sortOrder, createdAt);
"#;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ReactionSubject {
    Artwork,
    Artist,
}

impl ReactionSubject {
    pub const fn as_str(self) -> &'static str {
        match self {
            Self::Artwork => "artwork",
            Self::Artist => "artist",
        }
    }

    pub fn parse(raw: &str) -> Result<Self, PtiloError> {
        match raw.trim().to_ascii_lowercase().as_str() {
            "artwork" | "work" => Ok(Self::Artwork),
            "artist" | "user" => Ok(Self::Artist),
            _ => Err(PtiloError::InvalidArgument {
                message: format!("invalid reaction subjectType: {raw}"),
            }),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReactionEmojiRow {
    pub emoji_id: String,
    pub glyph: String,
    pub image_ref: String,
    pub label: String,
    pub group_key: String,
    pub builtin: bool,
    pub sort_order: i64,
    pub equivalent_tag: Option<String>,
    pub updated_at: i64,
    pub deleted_at: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReactionRow {
    pub subject_type: ReactionSubject,
    pub subject_key: String,
    pub emoji_id: String,
    pub created_at: i64,
    pub updated_at: i64,
    pub deleted_at: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct KeepFlagRow {
    pub account_id: i64,
    pub source_id: String,
    pub native_id: String,
    pub explicit_keep: bool,
    pub updated_at: i64,
    pub deleted_at: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SavedViewRow {
    pub view_id: String,
    pub name: String,
    pub filter_json: String,
    pub sort_order: i64,
    pub created_at: i64,
    pub updated_at: i64,
    pub deleted_at: Option<i64>,
}

pub fn builtin_reaction_emojis() -> Vec<ReactionEmojiRow> {
    const SPECS: &[(&str, &str, &str, &str, i64)] = &[
        ("heart", "❤️", "喜欢", "favorite", 0),
        ("fire", "🔥", "强烈", "favorite", 1),
        ("style", "🎨", "画风", "style", 2),
        ("comp", "✨", "构图", "composition", 3),
        ("color", "🌸", "色彩", "color", 4),
        ("pin", "📌", "重看", "use", 5),
        ("laugh", "😂", "好笑", "mood", 6),
        ("touch", "😢", "触动", "mood", 7),
        ("dark", "🖤", "暗黑", "color", 8),
        ("world", "🧠", "设定", "other", 9),
        ("story", "📖", "剧情", "other", 10),
        ("later", "⏳", "待定", "use", 11),
    ];
    SPECS
        .iter()
        .map(
            |(id, glyph, label, group_key, sort_order)| ReactionEmojiRow {
                emoji_id: (*id).to_string(),
                glyph: (*glyph).to_string(),
                image_ref: String::new(),
                label: (*label).to_string(),
                group_key: (*group_key).to_string(),
                builtin: true,
                sort_order: *sort_order,
                equivalent_tag: None,
                updated_at: 0,
                deleted_at: None,
            },
        )
        .collect()
}

pub fn ensure_reactions_schema_and_seed(conn: &Connection, now_ms: i64) -> Result<(), PtiloError> {
    conn.execute_batch(REACTIONS_TABLES_SQL).map_err(sql_err)?;
    conn.execute_batch(crate::reaction_rating_repo::REACTION_RATINGS_TABLE_SQL)
        .map_err(sql_err)?;
    let mut stmt = conn
        .prepare(
            "INSERT OR IGNORE INTO ptilo_reaction_emojis \
             (emojiId, glyph, imageRef, label, groupKey, builtin, sortOrder, equivalentTag, updatedAt, deletedAt) \
             VALUES (?1, ?2, ?3, ?4, ?5, 1, ?6, NULL, ?7, NULL);",
        )
        .map_err(sql_err)?;
    for row in builtin_reaction_emojis() {
        stmt.execute(params![
            row.emoji_id,
            row.glyph,
            row.image_ref,
            row.label,
            row.group_key,
            row.sort_order,
            now_ms,
        ])
        .map_err(sql_err)?;
    }
    Ok(())
}

pub struct SqliteReactionRepository<'a> {
    pub(crate) conn: &'a Connection,
}

impl<'a> SqliteReactionRepository<'a> {
    pub const fn new(conn: &'a Connection) -> Self {
        Self { conn }
    }

    pub fn list_emojis(&self, include_deleted: bool) -> Result<Vec<ReactionEmojiRow>, PtiloError> {
        let sql = if include_deleted {
            "SELECT emojiId, glyph, imageRef, label, groupKey, builtin, sortOrder, equivalentTag, updatedAt, deletedAt \
             FROM ptilo_reaction_emojis ORDER BY sortOrder ASC, emojiId ASC;"
        } else {
            "SELECT emojiId, glyph, imageRef, label, groupKey, builtin, sortOrder, equivalentTag, updatedAt, deletedAt \
             FROM ptilo_reaction_emojis WHERE deletedAt IS NULL ORDER BY sortOrder ASC, emojiId ASC;"
        };
        let mut stmt = self.conn.prepare(sql).map_err(sql_err)?;
        let rows = stmt.query_map([], map_emoji_row).map_err(sql_err)?;
        collect_rows(rows)
    }

    pub fn get_emoji(&self, emoji_id: &str) -> Result<Option<ReactionEmojiRow>, PtiloError> {
        self.conn
            .query_row(
                "SELECT emojiId, glyph, imageRef, label, groupKey, builtin, sortOrder, equivalentTag, updatedAt, deletedAt \
                 FROM ptilo_reaction_emojis WHERE emojiId = ?1 LIMIT 1;",
                params![emoji_id],
                map_emoji_row,
            )
            .optional()
            .map_err(sql_err)
    }

    pub fn upsert_emoji(&self, emoji: &ReactionEmojiRow) -> Result<(), PtiloError> {
        if emoji.emoji_id.trim().is_empty() || emoji.label.trim().is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "emojiId and label are required".into(),
            });
        }
        if emoji.glyph.trim().is_empty() && emoji.image_ref.trim().is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "glyph or imageRef is required".into(),
            });
        }
        self.conn
            .execute(
                "INSERT INTO ptilo_reaction_emojis \
                 (emojiId, glyph, imageRef, label, groupKey, builtin, sortOrder, equivalentTag, updatedAt, deletedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10) \
                 ON CONFLICT(emojiId) DO UPDATE SET \
                     glyph = excluded.glyph, \
                     imageRef = excluded.imageRef, \
                     label = excluded.label, \
                     groupKey = excluded.groupKey, \
                     builtin = excluded.builtin, \
                     sortOrder = excluded.sortOrder, \
                     equivalentTag = excluded.equivalentTag, \
                     updatedAt = excluded.updatedAt, \
                     deletedAt = excluded.deletedAt;",
                params![
                    emoji.emoji_id.trim(),
                    emoji.glyph.trim(),
                    emoji.image_ref.trim(),
                    emoji.label.trim(),
                    emoji.group_key.trim(),
                    i64::from(emoji.builtin),
                    emoji.sort_order,
                    emoji
                        .equivalent_tag
                        .as_deref()
                        .map(str::trim)
                        .filter(|s| !s.is_empty()),
                    emoji.updated_at,
                    emoji.deleted_at,
                ],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn delete_custom_emoji(&self, emoji_id: &str, now_ms: i64) -> Result<bool, PtiloError> {
        let existing = self.get_emoji(emoji_id)?;
        let Some(row) = existing else {
            return Ok(false);
        };
        if row.builtin {
            return Err(PtiloError::InvalidArgument {
                message: format!("cannot delete builtin emoji: {emoji_id}"),
            });
        }
        let affected = self
            .conn
            .execute(
                "UPDATE ptilo_reaction_emojis SET deletedAt = ?2, updatedAt = ?2 \
                 WHERE emojiId = ?1 AND builtin = 0 AND deletedAt IS NULL;",
                params![emoji_id, now_ms],
            )
            .map_err(sql_err)?;
        self.conn
            .execute(
                "UPDATE ptilo_reactions SET deletedAt = ?2, updatedAt = ?2 \
                 WHERE emojiId = ?1 AND deletedAt IS NULL;",
                params![emoji_id, now_ms],
            )
            .map_err(sql_err)?;
        self.conn
            .execute(
                "DELETE FROM ptilo_reaction_recent WHERE emojiId = ?1;",
                params![emoji_id],
            )
            .map_err(sql_err)?;
        Ok(affected > 0)
    }

    pub fn reorder_emojis(&self, ordered_ids: &[String], now_ms: i64) -> Result<(), PtiloError> {
        let mut next_order = 0_i64;
        let mut seen = std::collections::HashSet::new();
        for id in ordered_ids {
            let trimmed = id.trim();
            if trimmed.is_empty() || !seen.insert(trimmed.to_string()) {
                continue;
            }
            self.conn
                .execute(
                    "UPDATE ptilo_reaction_emojis SET sortOrder = ?2, updatedAt = ?3 \
                     WHERE emojiId = ?1;",
                    params![trimmed, next_order, now_ms],
                )
                .map_err(sql_err)?;
            next_order += 1;
        }
        let remaining = self.list_emojis(false)?;
        for row in remaining {
            if !seen.contains(&row.emoji_id) {
                self.conn
                    .execute(
                        "UPDATE ptilo_reaction_emojis SET sortOrder = ?2, updatedAt = ?3 \
                         WHERE emojiId = ?1;",
                        params![row.emoji_id, next_order, now_ms],
                    )
                    .map_err(sql_err)?;
                next_order += 1;
            }
        }
        Ok(())
    }

    pub fn list_subject_emoji_ids(
        &self,
        subject: ReactionSubject,
        subject_key: &str,
    ) -> Result<Vec<String>, PtiloError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT r.emojiId \
                 FROM ptilo_reactions r \
                 INNER JOIN ptilo_reaction_emojis e ON e.emojiId = r.emojiId \
                 WHERE r.subjectType = ?1 AND r.subjectKey = ?2 \
                   AND r.deletedAt IS NULL AND e.deletedAt IS NULL \
                 ORDER BY e.sortOrder ASC, r.createdAt ASC, r.emojiId ASC;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![subject.as_str(), subject_key], |r| {
                r.get::<_, String>(0)
            })
            .map_err(sql_err)?;
        collect_rows(rows)
    }

    pub fn batch_list_subject_emoji_ids(
        &self,
        subject: ReactionSubject,
        keys: &[String],
    ) -> Result<BTreeMap<String, Vec<String>>, PtiloError> {
        let mut out = BTreeMap::new();
        for k in keys {
            let trimmed = k.trim();
            if trimmed.is_empty() || out.contains_key(trimmed) {
                continue;
            }
            out.insert(
                trimmed.to_string(),
                self.list_subject_emoji_ids(subject, trimmed)?,
            );
        }
        Ok(out)
    }

    pub fn list_all_reactions(
        &self,
        include_deleted: bool,
    ) -> Result<Vec<ReactionRow>, PtiloError> {
        let sql = if include_deleted {
            "SELECT subjectType, subjectKey, emojiId, createdAt, updatedAt, deletedAt \
             FROM ptilo_reactions ORDER BY updatedAt DESC, subjectType ASC, subjectKey ASC, emojiId ASC;"
        } else {
            "SELECT subjectType, subjectKey, emojiId, createdAt, updatedAt, deletedAt \
             FROM ptilo_reactions WHERE deletedAt IS NULL \
             ORDER BY createdAt DESC, subjectType ASC, subjectKey ASC, emojiId ASC;"
        };
        let mut stmt = self.conn.prepare(sql).map_err(sql_err)?;
        let rows = stmt.query_map([], map_reaction_row).map_err(sql_err)?;
        collect_rows(rows)
    }

    pub fn list_active_subject_emoji_map(
        &self,
        subject: ReactionSubject,
    ) -> Result<BTreeMap<String, Vec<String>>, PtiloError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT r.subjectKey, r.emojiId \
                 FROM ptilo_reactions r \
                 INNER JOIN ptilo_reaction_emojis e ON e.emojiId = r.emojiId \
                 WHERE r.subjectType = ?1 AND r.deletedAt IS NULL AND e.deletedAt IS NULL \
                 ORDER BY r.subjectKey ASC, e.sortOrder ASC, r.createdAt ASC, r.emojiId ASC;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![subject.as_str()], |r| {
                Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?))
            })
            .map_err(sql_err)?;
        let mut out: BTreeMap<String, Vec<String>> = BTreeMap::new();
        for item in rows {
            let (subject_key, emoji_id) = item.map_err(sql_err)?;
            out.entry(subject_key).or_default().push(emoji_id);
        }
        Ok(out)
    }

    pub fn upsert_reaction(
        &self,
        subject: ReactionSubject,
        subject_key: &str,
        emoji_id: &str,
        now_ms: i64,
    ) -> Result<(), PtiloError> {
        let key = subject_key.trim();
        let eid = emoji_id.trim();
        if key.is_empty() || eid.is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "subjectKey and emojiId are required".into(),
            });
        }
        let emoji = self.get_emoji(eid)?;
        if emoji.as_ref().is_none_or(|e| e.deleted_at.is_some()) {
            return Err(PtiloError::NotFound {
                message: format!("reaction emoji not found: {eid}"),
            });
        }
        self.conn
            .execute(
                "INSERT INTO ptilo_reactions \
                 (subjectType, subjectKey, emojiId, createdAt, updatedAt, deletedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?4, NULL) \
                 ON CONFLICT(subjectType, subjectKey, emojiId) DO UPDATE SET \
                     updatedAt = excluded.updatedAt, \
                     deletedAt = NULL;",
                params![subject.as_str(), key, eid, now_ms],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn upsert_reaction_row(&self, row: &ReactionRow) -> Result<(), PtiloError> {
        self.conn
            .execute(
                "INSERT INTO ptilo_reactions \
                 (subjectType, subjectKey, emojiId, createdAt, updatedAt, deletedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6) \
                 ON CONFLICT(subjectType, subjectKey, emojiId) DO UPDATE SET \
                     createdAt = MIN(ptilo_reactions.createdAt, excluded.createdAt), \
                     updatedAt = excluded.updatedAt, \
                     deletedAt = excluded.deletedAt;",
                params![
                    row.subject_type.as_str(),
                    row.subject_key,
                    row.emoji_id,
                    row.created_at,
                    row.updated_at,
                    row.deleted_at,
                ],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn tombstone_reaction(
        &self,
        subject: ReactionSubject,
        subject_key: &str,
        emoji_id: &str,
        now_ms: i64,
    ) -> Result<bool, PtiloError> {
        let affected = self
            .conn
            .execute(
                "UPDATE ptilo_reactions SET deletedAt = ?4, updatedAt = ?4 \
                 WHERE subjectType = ?1 AND subjectKey = ?2 AND emojiId = ?3 AND deletedAt IS NULL;",
                params![subject.as_str(), subject_key.trim(), emoji_id.trim(), now_ms],
            )
            .map_err(sql_err)?;
        Ok(affected > 0)
    }

    pub fn list_subject_keys_by_emoji(
        &self,
        subject: ReactionSubject,
        emoji_id: &str,
    ) -> Result<Vec<String>, PtiloError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT subjectKey FROM ptilo_reactions \
                 WHERE subjectType = ?1 AND emojiId = ?2 AND deletedAt IS NULL \
                 ORDER BY updatedAt DESC, subjectKey ASC;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![subject.as_str(), emoji_id.trim()], |r| {
                r.get::<_, String>(0)
            })
            .map_err(sql_err)?;
        collect_rows(rows)
    }

    pub fn merge_subject_keys(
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
        let mut merged_count = 0_usize;
        for raw_from in from_keys {
            let from = raw_from.trim();
            if from.is_empty() || from == target {
                continue;
            }
            let mut stmt = self
                .conn
                .prepare(
                    "SELECT subjectType, subjectKey, emojiId, createdAt, updatedAt, deletedAt \
                     FROM ptilo_reactions WHERE subjectType = ?1 AND subjectKey = ?2;",
                )
                .map_err(sql_err)?;
            let source_rows: Vec<ReactionRow> = collect_rows(
                stmt.query_map(params![subject.as_str(), from], map_reaction_row)
                    .map_err(sql_err)?,
            )?;
            for src in source_rows {
                if src.deleted_at.is_none() {
                    let existing_target = self
                        .conn
                        .query_row(
                            "SELECT subjectType, subjectKey, emojiId, createdAt, updatedAt, deletedAt \
                             FROM ptilo_reactions WHERE subjectType = ?1 AND subjectKey = ?2 AND emojiId = ?3 LIMIT 1;",
                            params![subject.as_str(), target, src.emoji_id],
                            map_reaction_row,
                        )
                        .optional()
                        .map_err(sql_err)?;
                    let should_write = match existing_target {
                        None => true,
                        Some(ref cur) => {
                            let cur_ts =
                                cur.deleted_at.unwrap_or(cur.updated_at).max(cur.updated_at);
                            src.updated_at >= cur_ts
                        }
                    };
                    if should_write {
                        self.upsert_reaction_row(&ReactionRow {
                            subject_type: subject,
                            subject_key: target.to_string(),
                            emoji_id: src.emoji_id.clone(),
                            created_at: src.created_at,
                            updated_at: src.updated_at.max(now_ms),
                            deleted_at: None,
                        })?;
                        merged_count += 1;
                    }
                    self.tombstone_reaction(subject, from, &src.emoji_id, now_ms)?;
                }
            }
        }
        Ok(merged_count)
    }

    pub fn touch_recent(
        &self,
        subject: ReactionSubject,
        emoji_id: &str,
        now_ms: i64,
    ) -> Result<(), PtiloError> {
        let eid = emoji_id.trim();
        if eid.is_empty() {
            return Ok(());
        }
        self.conn
            .execute(
                "INSERT INTO ptilo_reaction_recent (subjectType, emojiId, lastUsedAt) \
                 VALUES (?1, ?2, ?3) \
                 ON CONFLICT(subjectType, emojiId) DO UPDATE SET lastUsedAt = excluded.lastUsedAt;",
                params![subject.as_str(), eid, now_ms],
            )
            .map_err(sql_err)?;
        self.conn
            .execute(
                "DELETE FROM ptilo_reaction_recent \
                 WHERE subjectType = ?1 AND emojiId NOT IN ( \
                     SELECT emojiId FROM ptilo_reaction_recent \
                     WHERE subjectType = ?1 ORDER BY lastUsedAt DESC, emojiId ASC LIMIT 12 \
                 );",
                params![subject.as_str()],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn list_recent(
        &self,
        subject: ReactionSubject,
        limit: usize,
    ) -> Result<Vec<String>, PtiloError> {
        let capped = limit.clamp(1, 12) as i64;
        let mut stmt = self
            .conn
            .prepare(
                "SELECT r.emojiId \
                 FROM ptilo_reaction_recent r \
                 INNER JOIN ptilo_reaction_emojis e ON e.emojiId = r.emojiId \
                 WHERE r.subjectType = ?1 AND e.deletedAt IS NULL \
                 ORDER BY r.lastUsedAt DESC, r.emojiId ASC LIMIT ?2;",
            )
            .map_err(sql_err)?;
        let rows = stmt
            .query_map(params![subject.as_str(), capped], |r| r.get::<_, String>(0))
            .map_err(sql_err)?;
        collect_rows(rows)
    }

    pub fn get_keep_flag(
        &self,
        account_id: i64,
        source_id: &str,
        native_id: &str,
    ) -> Result<Option<KeepFlagRow>, PtiloError> {
        self.conn
            .query_row(
                "SELECT accountId, sourceId, nativeId, explicitKeep, updatedAt, deletedAt \
                 FROM ptilo_keep_flags \
                 WHERE accountId = ?1 AND sourceId = ?2 AND nativeId = ?3 LIMIT 1;",
                params![account_id, source_id, native_id],
                map_keep_flag_row,
            )
            .optional()
            .map_err(sql_err)
    }

    pub fn list_keep_flags(&self, include_deleted: bool) -> Result<Vec<KeepFlagRow>, PtiloError> {
        let sql = if include_deleted {
            "SELECT accountId, sourceId, nativeId, explicitKeep, updatedAt, deletedAt \
             FROM ptilo_keep_flags ORDER BY updatedAt DESC;"
        } else {
            "SELECT accountId, sourceId, nativeId, explicitKeep, updatedAt, deletedAt \
             FROM ptilo_keep_flags WHERE deletedAt IS NULL ORDER BY updatedAt DESC;"
        };
        let mut stmt = self.conn.prepare(sql).map_err(sql_err)?;
        let rows = stmt.query_map([], map_keep_flag_row).map_err(sql_err)?;
        collect_rows(rows)
    }

    pub fn upsert_keep_flag(&self, row: &KeepFlagRow) -> Result<(), PtiloError> {
        self.conn
            .execute(
                "INSERT INTO ptilo_keep_flags \
                 (accountId, sourceId, nativeId, explicitKeep, updatedAt, deletedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6) \
                 ON CONFLICT(accountId, sourceId, nativeId) DO UPDATE SET \
                     explicitKeep = excluded.explicitKeep, \
                     updatedAt = excluded.updatedAt, \
                     deletedAt = excluded.deletedAt;",
                params![
                    row.account_id,
                    row.source_id,
                    row.native_id,
                    i64::from(row.explicit_keep),
                    row.updated_at,
                    row.deleted_at,
                ],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn list_saved_views(&self, include_deleted: bool) -> Result<Vec<SavedViewRow>, PtiloError> {
        let sql = if include_deleted {
            "SELECT viewId, name, filterJson, sortOrder, createdAt, updatedAt, deletedAt \
             FROM ptilo_saved_views ORDER BY sortOrder ASC, createdAt DESC;"
        } else {
            "SELECT viewId, name, filterJson, sortOrder, createdAt, updatedAt, deletedAt \
             FROM ptilo_saved_views WHERE deletedAt IS NULL ORDER BY sortOrder ASC, createdAt DESC;"
        };
        let mut stmt = self.conn.prepare(sql).map_err(sql_err)?;
        let rows = stmt.query_map([], map_saved_view_row).map_err(sql_err)?;
        collect_rows(rows)
    }

    pub fn upsert_saved_view(&self, view: &SavedViewRow) -> Result<(), PtiloError> {
        if view.view_id.trim().is_empty() || view.name.trim().is_empty() {
            return Err(PtiloError::InvalidArgument {
                message: "viewId and name are required".into(),
            });
        }
        self.conn
            .execute(
                "INSERT INTO ptilo_saved_views \
                 (viewId, name, filterJson, sortOrder, createdAt, updatedAt, deletedAt) \
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7) \
                 ON CONFLICT(viewId) DO UPDATE SET \
                     name = excluded.name, \
                     filterJson = excluded.filterJson, \
                     sortOrder = excluded.sortOrder, \
                     updatedAt = excluded.updatedAt, \
                     deletedAt = excluded.deletedAt;",
                params![
                    view.view_id.trim(),
                    view.name.trim(),
                    view.filter_json,
                    view.sort_order,
                    view.created_at,
                    view.updated_at,
                    view.deleted_at,
                ],
            )
            .map_err(sql_err)?;
        Ok(())
    }

    pub fn tombstone_saved_view(&self, view_id: &str, now_ms: i64) -> Result<bool, PtiloError> {
        let affected = self
            .conn
            .execute(
                "UPDATE ptilo_saved_views SET deletedAt = ?2, updatedAt = ?2 \
                 WHERE viewId = ?1 AND deletedAt IS NULL;",
                params![view_id.trim(), now_ms],
            )
            .map_err(sql_err)?;
        Ok(affected > 0)
    }
}

fn map_emoji_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<ReactionEmojiRow> {
    Ok(ReactionEmojiRow {
        emoji_id: row.get(0)?,
        glyph: row.get(1)?,
        image_ref: row.get(2)?,
        label: row.get(3)?,
        group_key: row.get(4)?,
        builtin: row.get::<_, i64>(5)? != 0,
        sort_order: row.get(6)?,
        equivalent_tag: row.get(7)?,
        updated_at: row.get(8)?,
        deleted_at: row.get(9)?,
    })
}

fn map_reaction_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<ReactionRow> {
    let raw_subject: String = row.get(0)?;
    let subject_type = match raw_subject.as_str() {
        "artist" => ReactionSubject::Artist,
        _ => ReactionSubject::Artwork,
    };
    Ok(ReactionRow {
        subject_type,
        subject_key: row.get(1)?,
        emoji_id: row.get(2)?,
        created_at: row.get(3)?,
        updated_at: row.get(4)?,
        deleted_at: row.get(5)?,
    })
}

fn map_keep_flag_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<KeepFlagRow> {
    Ok(KeepFlagRow {
        account_id: row.get(0)?,
        source_id: row.get(1)?,
        native_id: row.get(2)?,
        explicit_keep: row.get::<_, i64>(3)? != 0,
        updated_at: row.get(4)?,
        deleted_at: row.get(5)?,
    })
}

fn map_saved_view_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<SavedViewRow> {
    Ok(SavedViewRow {
        view_id: row.get(0)?,
        name: row.get(1)?,
        filter_json: row.get(2)?,
        sort_order: row.get(3)?,
        created_at: row.get(4)?,
        updated_at: row.get(5)?,
        deleted_at: row.get(6)?,
    })
}

fn collect_rows<T>(
    rows: rusqlite::MappedRows<'_, impl FnMut(&rusqlite::Row<'_>) -> rusqlite::Result<T>>,
) -> Result<Vec<T>, PtiloError> {
    let mut out = Vec::new();
    for item in rows {
        out.push(item.map_err(sql_err)?);
    }
    Ok(out)
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::ROOM_V14_BASELINE_SQL;

    fn open_v14_with_reactions() -> Connection {
        let conn = Connection::open_in_memory().expect("open memory db");
        conn.execute_batch(ROOM_V14_BASELINE_SQL)
            .expect("apply room v14 baseline");
        ensure_reactions_schema_and_seed(&conn, 1_765_000_000_000).expect("seed reactions schema");
        conn
    }

    #[test]
    fn keeps_room_v14_user_version_and_seeds_12_builtins_idempotently() {
        let conn = open_v14_with_reactions();
        ensure_reactions_schema_and_seed(&conn, 1_765_000_000_100).expect("idempotent second seed");
        let version: i64 = conn
            .query_row("PRAGMA user_version;", [], |r| r.get(0))
            .expect("query user_version");
        assert_eq!(version, 14);

        let repo = SqliteReactionRepository::new(&conn);
        let emojis = repo.list_emojis(false).expect("list emojis");
        assert_eq!(emojis.len(), 12);
        assert_eq!(emojis[0].emoji_id, "heart");
        assert_eq!(emojis[11].emoji_id, "later");
    }

    #[test]
    fn custom_emoji_crud_reorder_and_builtin_delete_protection() {
        let conn = open_v14_with_reactions();
        let repo = SqliteReactionRepository::new(&conn);

        let err = repo
            .delete_custom_emoji("heart", 100)
            .expect_err("builtin delete must fail");
        assert!(matches!(err, PtiloError::InvalidArgument { .. }));

        repo.upsert_emoji(&ReactionEmojiRow {
            emoji_id: "custom:1".into(),
            glyph: "🦋".into(),
            image_ref: String::new(),
            label: "蝶".into(),
            group_key: "style".into(),
            builtin: false,
            sort_order: 12,
            equivalent_tag: Some("butterfly".into()),
            updated_at: 200,
            deleted_at: None,
        })
        .expect("upsert custom emoji");
        repo.reorder_emojis(&["custom:1".into(), "fire".into()], 300)
            .expect("reorder");
        let list = repo.list_emojis(false).expect("list");
        assert_eq!(list[0].emoji_id, "custom:1");
        assert_eq!(list[1].emoji_id, "fire");

        assert!(
            repo.delete_custom_emoji("custom:1", 400)
                .expect("tombstone")
        );
        assert_eq!(repo.list_emojis(false).expect("active").len(), 12);
        assert_eq!(repo.list_emojis(true).expect("with deleted").len(), 13);
    }

    #[test]
    fn isolates_artwork_and_artist_caps_recent_at_12_and_merges_subject_keys() {
        let conn = open_v14_with_reactions();
        let repo = SqliteReactionRepository::new(&conn);

        repo.upsert_reaction(ReactionSubject::Artwork, "pixiv:101", "heart", 10)
            .expect("artwork heart");
        repo.upsert_reaction(ReactionSubject::Artist, "pixiv:101", "style", 20)
            .expect("artist style");
        assert_eq!(
            repo.list_subject_emoji_ids(ReactionSubject::Artwork, "pixiv:101")
                .expect("art"),
            vec!["heart"]
        );
        assert_eq!(
            repo.list_subject_emoji_ids(ReactionSubject::Artist, "pixiv:101")
                .expect("artist"),
            vec!["style"]
        );

        let emojis = repo.list_emojis(false).expect("all 12");
        for (idx, e) in emojis.iter().enumerate() {
            repo.touch_recent(ReactionSubject::Artwork, &e.emoji_id, 100 + idx as i64)
                .expect("touch artwork");
        }
        repo.upsert_emoji(&ReactionEmojiRow {
            emoji_id: "custom:13".into(),
            glyph: "🌟".into(),
            image_ref: String::new(),
            label: "十三".into(),
            group_key: "other".into(),
            builtin: false,
            sort_order: 13,
            equivalent_tag: None,
            updated_at: 200,
            deleted_at: None,
        })
        .expect("custom 13");
        repo.touch_recent(ReactionSubject::Artwork, "custom:13", 999)
            .expect("touch 13th");
        let recent_art = repo
            .list_recent(ReactionSubject::Artwork, 20)
            .expect("recent art");
        assert_eq!(recent_art.len(), 12);
        assert_eq!(recent_art[0], "custom:13");
        assert!(
            repo.list_recent(ReactionSubject::Artist, 20)
                .expect("recent artist")
                .is_empty()
        );

        repo.upsert_reaction(ReactionSubject::Artist, "kemono:fanbox:99", "fire", 300)
            .expect("kemono artist fire");
        let merged = repo
            .merge_subject_keys(
                ReactionSubject::Artist,
                &["pixiv:101".into(), "kemono:fanbox:99".into()],
                "identity:unified_1",
                400,
            )
            .expect("merge artist keys");
        assert_eq!(merged, 2);
        assert_eq!(
            repo.list_subject_emoji_ids(ReactionSubject::Artist, "identity:unified_1")
                .expect("merged target"),
            vec!["fire", "style"]
        );
        assert!(
            repo.list_subject_emoji_ids(ReactionSubject::Artist, "pixiv:101")
                .expect("old key tombstoned")
                .is_empty()
        );

        repo.upsert_saved_view(&SavedViewRow {
            view_id: "v1".into(),
            name: "喜欢与画风".into(),
            filter_json: r#"{"artworkEmojiIds":["heart"]}"#.into(),
            sort_order: 0,
            created_at: 500,
            updated_at: 500,
            deleted_at: None,
        })
        .expect("upsert view");
        assert!(repo.tombstone_saved_view("v1", 600).expect("delete view"));
        assert!(repo.list_saved_views(false).expect("views").is_empty());
        assert_eq!(
            repo.list_subject_emoji_ids(ReactionSubject::Artwork, "pixiv:101")
                .expect("reactions untouched"),
            vec!["heart"]
        );
    }
}
