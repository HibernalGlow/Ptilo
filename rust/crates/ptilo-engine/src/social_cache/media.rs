//! Unified private media disk pool with atomic writes, sparse video chunk caching,
//! LRU quota eviction, and per-site/account wipe.

use std::path::{Path, PathBuf};

use ptilo_contracts::PtiloError;
use rusqlite::{OptionalExtension, params};
use serde_json::{Value, json};
use sha2::{Digest, Sha256};

use super::{
    DEFAULT_MAX_IMAGE_BYTES, DEFAULT_MAX_VIDEO_BYTES, SocialCacheStore, io_err, now_ms,
    sanitize_account_id, sql_err,
};

pub const MEDIA_KIND_IMAGE: &str = "image";
pub const MEDIA_KIND_AVATAR: &str = "avatar";
pub const MEDIA_KIND_VIDEO_CHUNK: &str = "video_chunk";
pub const MEDIA_KIND_VIDEO: &str = "video";

#[derive(Debug, Clone)]
pub struct CachedMedia {
    pub bytes: Vec<u8>,
    pub path: Option<PathBuf>,
    pub mime_type: String,
}

#[derive(Debug, Default, Clone, Copy)]
pub struct WipeMediaReport {
    pub files: usize,
    pub bytes: u64,
}

impl SocialCacheStore {
    /// Stores media bytes atomically and updates the SQLite LRU index.
    /// Returns the on-disk path when backed by a filesystem directory.
    #[allow(clippy::too_many_arguments)]
    pub fn put_media(
        &self,
        site: &str,
        account_id: Option<&str>,
        media_kind: &str,
        cache_key: &str,
        mime_type: &str,
        bytes: &[u8],
        meta_json: Option<&Value>,
    ) -> Result<Option<PathBuf>, PtiloError> {
        let acct = sanitize_account_id(account_id);
        let rel_path = build_rel_path(site, acct, media_kind, cache_key, mime_type);
        let abs_path = if let Some(root) = &self.media_root {
            let target = root.join(&rel_path);
            if let Some(parent) = target.parent() {
                std::fs::create_dir_all(parent).map_err(io_err)?;
            }
            let seq = self.next_write_seq();
            let part = target.with_extension(format!("part.{}.{seq}", std::process::id()));
            std::fs::write(&part, bytes).map_err(io_err)?;
            std::fs::rename(&part, &target).map_err(io_err)?;
            Some(target)
        } else {
            let mut mem = self.mem_media.lock().map_err(|_| PtiloError::Internal {
                message: "social_cache mem_media lock poisoned".into(),
            })?;
            mem.insert(rel_path.clone(), bytes.to_vec());
            None
        };

        let ts = now_ms();
        let meta = meta_json
            .map(ToString::to_string)
            .unwrap_or_else(|| "{}".into());
        let conn = self.lock_conn()?;
        conn.execute(
            "INSERT INTO social_media_entries (
                cache_key, site, account_id, media_kind, rel_path, mime_type,
                size_bytes, last_access_ms, created_at_ms, meta_json
             ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)
             ON CONFLICT(cache_key) DO UPDATE SET
                rel_path = excluded.rel_path,
                mime_type = excluded.mime_type,
                size_bytes = excluded.size_bytes,
                last_access_ms = excluded.last_access_ms,
                meta_json = excluded.meta_json;",
            params![
                cache_key,
                site,
                acct,
                media_kind,
                rel_path,
                mime_type,
                bytes.len() as i64,
                ts,
                ts,
                meta
            ],
        )
        .map_err(sql_err)?;
        Ok(abs_path)
    }

    /// Reads cached media bytes by `cache_key` and bumps `last_access_ms` for LRU.
    /// Automatically cleans up stale index rows if the underlying file was deleted externally.
    pub fn get_media(&self, cache_key: &str) -> Result<Option<CachedMedia>, PtiloError> {
        let entry: Option<(String, String)> = {
            let conn = self.lock_conn()?;
            conn.query_row(
                "SELECT rel_path, mime_type FROM social_media_entries WHERE cache_key = ?1;",
                params![cache_key],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()
            .map_err(sql_err)?
        };
        let Some((rel_path, mime_type)) = entry else {
            return Ok(None);
        };

        let loaded = if let Some(root) = &self.media_root {
            let full_path = root.join(&rel_path);
            match std::fs::read(&full_path) {
                Ok(bytes) => Some((bytes, Some(full_path))),
                Err(_) => None,
            }
        } else {
            let mem = self.mem_media.lock().map_err(|_| PtiloError::Internal {
                message: "social_cache mem_media lock poisoned".into(),
            })?;
            mem.get(&rel_path).cloned().map(|b| (b, None))
        };

        let Some((bytes, path)) = loaded else {
            let conn = self.lock_conn()?;
            let _ = conn.execute(
                "DELETE FROM social_media_entries WHERE cache_key = ?1;",
                params![cache_key],
            );
            return Ok(None);
        };

        let conn = self.lock_conn()?;
        let _ = conn.execute(
            "UPDATE social_media_entries SET last_access_ms = ?2 WHERE cache_key = ?1;",
            params![cache_key, now_ms()],
        );
        Ok(Some(CachedMedia {
            bytes,
            path,
            mime_type,
        }))
    }

    /// Builds a deterministic cache key for a sparse video chunk (e.g. Telegram 512 KiB chunks).
    pub fn video_chunk_key(site: &str, media_id: &str, chunk_index: u64) -> String {
        format!("{site}:vchunk:{media_id}:{chunk_index}")
    }

    pub fn get_video_chunk(
        &self,
        site: &str,
        media_id: &str,
        chunk_index: u64,
    ) -> Result<Option<Vec<u8>>, PtiloError> {
        let key = Self::video_chunk_key(site, media_id, chunk_index);
        Ok(self.get_media(&key)?.map(|m| m.bytes))
    }

    pub fn put_video_chunk(
        &self,
        site: &str,
        account_id: Option<&str>,
        media_id: &str,
        chunk_index: u64,
        bytes: &[u8],
    ) -> Result<(), PtiloError> {
        let key = Self::video_chunk_key(site, media_id, chunk_index);
        let _ = self.put_media(
            site,
            account_id,
            MEDIA_KIND_VIDEO_CHUNK,
            &key,
            "application/octet-stream",
            bytes,
            Some(&json!({ "mediaId": media_id, "chunkIndex": chunk_index })),
        )?;
        Ok(())
    }

    /// Enforces LRU disk quotas separately for image/avatar assets and video/chunk assets.
    pub fn prune_media(
        &self,
        max_image_bytes: Option<u64>,
        max_video_bytes: Option<u64>,
    ) -> Result<Value, PtiloError> {
        let img_cap = max_image_bytes.unwrap_or(DEFAULT_MAX_IMAGE_BYTES);
        let vid_cap = max_video_bytes.unwrap_or(DEFAULT_MAX_VIDEO_BYTES);
        let img_evicted = self.prune_group(&[MEDIA_KIND_IMAGE, MEDIA_KIND_AVATAR], img_cap)?;
        let vid_evicted =
            self.prune_group(&[MEDIA_KIND_VIDEO_CHUNK, MEDIA_KIND_VIDEO], vid_cap)?;
        Ok(json!({
            "imageQuotaBytes": img_cap,
            "videoQuotaBytes": vid_cap,
            "evictedImageFiles": img_evicted.files,
            "evictedImageBytes": img_evicted.bytes,
            "evictedVideoFiles": vid_evicted.files,
            "evictedVideoBytes": vid_evicted.bytes,
        }))
    }

    fn prune_group(&self, kinds: &[&str], max_bytes: u64) -> Result<WipeMediaReport, PtiloError> {
        let candidates: Vec<(String, String, u64)> = {
            let conn = self.lock_conn()?;
            let mut stmt = conn
                .prepare(
                    "SELECT cache_key, rel_path, size_bytes \
                     FROM social_media_entries \
                     WHERE media_kind = ?1 OR media_kind = ?2 \
                     ORDER BY last_access_ms ASC, created_at_ms ASC;",
                )
                .map_err(sql_err)?;
            let k0 = kinds.first().copied().unwrap_or("");
            let k1 = kinds.get(1).copied().unwrap_or(k0);
            let rows = stmt
                .query_map(params![k0, k1], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, i64>(2)?.max(0) as u64,
                    ))
                })
                .map_err(sql_err)?;
            let mut list = Vec::new();
            for row in rows {
                list.push(row.map_err(sql_err)?);
            }
            list
        };

        let mut total: u64 = candidates.iter().map(|(_, _, sz)| *sz).sum();
        if total <= max_bytes {
            return Ok(WipeMediaReport::default());
        }

        let mut to_remove = Vec::new();
        let mut report = WipeMediaReport::default();
        for (key, rel_path, sz) in candidates {
            if total <= max_bytes {
                break;
            }
            total = total.saturating_sub(sz);
            report.files += 1;
            report.bytes += sz;
            to_remove.push((key, rel_path));
        }

        self.remove_media_entries(&to_remove)?;
        Ok(report)
    }

    pub(crate) fn wipe_media_scope(
        &self,
        site: Option<&str>,
        account_id: Option<&str>,
    ) -> Result<WipeMediaReport, PtiloError> {
        let entries: Vec<(String, String, u64)> = {
            let conn = self.lock_conn()?;
            let mut list = Vec::new();
            match (site, account_id) {
                (Some(s), Some(a)) => {
                    let mut stmt = conn
                        .prepare(
                            "SELECT cache_key, rel_path, size_bytes FROM social_media_entries \
                             WHERE site = ?1 AND account_id = ?2;",
                        )
                        .map_err(sql_err)?;
                    for row in stmt
                        .query_map(params![s, a], |r| {
                            Ok((
                                r.get::<_, String>(0)?,
                                r.get::<_, String>(1)?,
                                r.get::<_, i64>(2)?.max(0) as u64,
                            ))
                        })
                        .map_err(sql_err)?
                    {
                        list.push(row.map_err(sql_err)?);
                    }
                }
                (Some(s), None) => {
                    let mut stmt = conn
                        .prepare(
                            "SELECT cache_key, rel_path, size_bytes FROM social_media_entries \
                             WHERE site = ?1;",
                        )
                        .map_err(sql_err)?;
                    for row in stmt
                        .query_map(params![s], |r| {
                            Ok((
                                r.get::<_, String>(0)?,
                                r.get::<_, String>(1)?,
                                r.get::<_, i64>(2)?.max(0) as u64,
                            ))
                        })
                        .map_err(sql_err)?
                    {
                        list.push(row.map_err(sql_err)?);
                    }
                }
                _ => {
                    let mut stmt = conn
                        .prepare("SELECT cache_key, rel_path, size_bytes FROM social_media_entries;")
                        .map_err(sql_err)?;
                    for row in stmt
                        .query_map([], |r| {
                            Ok((
                                r.get::<_, String>(0)?,
                                r.get::<_, String>(1)?,
                                r.get::<_, i64>(2)?.max(0) as u64,
                            ))
                        })
                        .map_err(sql_err)?
                    {
                        list.push(row.map_err(sql_err)?);
                    }
                }
            }
            list
        };

        let report = WipeMediaReport {
            files: entries.len(),
            bytes: entries.iter().map(|(_, _, sz)| *sz).sum(),
        };
        let pairs: Vec<(String, String)> = entries.into_iter().map(|(k, p, _)| (k, p)).collect();
        self.remove_media_entries(&pairs)?;

        // Also remove empty site/account directories on disk so logout leaves zero residual files.
        if let Some(root) = &self.media_root
            && let Some(s) = site
        {
            let dir = match account_id {
                Some(a) => root.join(safe_segment(s)).join(safe_segment(a)),
                None => root.join(safe_segment(s)),
            };
            if dir.exists() {
                let _ = std::fs::remove_dir_all(&dir);
            }
        }
        Ok(report)
    }

    fn remove_media_entries(&self, entries: &[(String, String)]) -> Result<(), PtiloError> {
        if entries.is_empty() {
            return Ok(());
        }
        if let Some(root) = &self.media_root {
            for (_, rel) in entries {
                let path = root.join(rel);
                if path.exists() {
                    let _ = std::fs::remove_file(&path);
                }
            }
        } else if let Ok(mut mem) = self.mem_media.lock() {
            for (_, rel) in entries {
                mem.remove(rel);
            }
        }
        let mut conn = self.lock_conn()?;
        let tx = conn.transaction().map_err(sql_err)?;
        {
            let mut stmt = tx
                .prepare("DELETE FROM social_media_entries WHERE cache_key = ?1;")
                .map_err(sql_err)?;
            for (key, _) in entries {
                let _ = stmt.execute(params![key]);
            }
        }
        tx.commit().map_err(sql_err)?;
        Ok(())
    }
}

fn build_rel_path(
    site: &str,
    account_id: &str,
    media_kind: &str,
    cache_key: &str,
    mime_type: &str,
) -> String {
    let mut hasher = Sha256::new();
    hasher.update(cache_key.as_bytes());
    let hash = hex::encode(hasher.finalize());
    let shard = &hash[..2];
    let ext = extension_for_mime(mime_type);
    Path::new(&safe_segment(site))
        .join(safe_segment(account_id))
        .join(safe_segment(media_kind))
        .join(shard)
        .join(format!("{hash}.{ext}"))
        .to_string_lossy()
        .to_string()
}

fn safe_segment(input: &str) -> String {
    let cleaned: String = input
        .chars()
        .map(|c| {
            if c.is_ascii_alphanumeric() || matches!(c, '_' | '-') {
                c
            } else {
                '_'
            }
        })
        .collect();
    if cleaned.is_empty() {
        "default".into()
    } else {
        cleaned
    }
}

fn extension_for_mime(mime: &str) -> &'static str {
    match mime.to_ascii_lowercase().as_str() {
        "image/jpeg" | "image/jpg" => "jpg",
        "image/png" => "png",
        "image/webp" => "webp",
        "image/gif" => "gif",
        "video/mp4" => "mp4",
        "video/webm" => "webm",
        _ => "bin",
    }
}

/// Sniffs basic image MIME type from magic bytes so cached Telegram photos get clean extensions.
pub fn sniff_image_mime(bytes: &[u8]) -> &'static str {
    if bytes.starts_with(&[0x89, b'P', b'N', b'G']) {
        "image/png"
    } else if bytes.starts_with(&[0xFF, 0xD8, 0xFF]) {
        "image/jpeg"
    } else if bytes.starts_with(b"GIF8") {
        "image/gif"
    } else if bytes.len() >= 12 && &bytes[0..4] == b"RIFF" && &bytes[8..12] == b"WEBP" {
        "image/webp"
    } else {
        "application/octet-stream"
    }
}
