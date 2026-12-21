//! SQLite persistence for cross-platform artist identities & collected platform IDs.
//!
//! Follow state never deletes rows from these tables; collected platform IDs and
//! artist metadata remain persisted for downstream resolution and discovery.

use std::collections::{HashMap, HashSet};

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde_json::{Value, json};

use super::extract::{
    extract_from_pawchive_links, extract_from_primary_handle, extract_platform_ids_from_url,
    extract_urls_from_text, is_ascii_positive_digits, is_in_app_engine,
};
use super::{
    ArtistIdentityRecord, HandleKind, LinkOrigin, PlatformIdentity, SourceHandle,
    parse_workspace_id, pixiv_uid_from_platform_ids,
};

pub const ARTIST_IDENTITY_TABLES_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS ptilo_artist_identities (
    identityId TEXT NOT NULL PRIMARY KEY,
    displayName TEXT NOT NULL DEFAULT '',
    bio TEXT NOT NULL DEFAULT '',
    bioMarkdown TEXT NOT NULL DEFAULT '',
    avatarUrl TEXT NOT NULL DEFAULT '',
    bannerUrl TEXT NOT NULL DEFAULT '',
    aliasesJson TEXT NOT NULL DEFAULT '[]',
    rawUrlsJson TEXT NOT NULL DEFAULT '[]',
    sourceMetaJson TEXT NOT NULL DEFAULT '{}',
    remoteFetchedAt INTEGER NOT NULL DEFAULT 0,
    createdAt INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS ptilo_artist_platform_ids (
    platform TEXT NOT NULL,
    service TEXT NOT NULL DEFAULT '',
    nativeId TEXT NOT NULL,
    identityId TEXT NOT NULL,
    handleKind TEXT NOT NULL DEFAULT 'user',
    workspaceId TEXT NOT NULL DEFAULT '',
    profileUrl TEXT NOT NULL DEFAULT '',
    displayLabel TEXT NOT NULL DEFAULT '',
    confidence REAL NOT NULL DEFAULT 0.9,
    linkOrigin TEXT NOT NULL DEFAULT 'auto',
    isActive INTEGER NOT NULL DEFAULT 1,
    firstSeenAt INTEGER NOT NULL DEFAULT 0,
    updatedAt INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(platform, service, nativeId)
);
CREATE INDEX IF NOT EXISTS idx_ptilo_artist_platform_identity
    ON ptilo_artist_platform_ids(identityId);
CREATE INDEX IF NOT EXISTS idx_ptilo_artist_platform_workspace
    ON ptilo_artist_platform_ids(workspaceId);
CREATE INDEX IF NOT EXISTS idx_ptilo_artist_platform_lookup
    ON ptilo_artist_platform_ids(platform, nativeId);
"#;

#[derive(Debug, Clone, Default)]
pub struct IdentityMetadataPatch {
    pub bio: String,
    pub bio_markdown: String,
    pub avatar_url: String,
    pub banner_url: String,
    pub aliases: Vec<String>,
    pub raw_urls: Vec<String>,
    pub source_meta: Value,
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn push_unique_string(vec: &mut Vec<String>, raw: &str) {
    let trimmed = raw.trim();
    if !trimmed.is_empty() && !vec.iter().any(|item| item == trimmed) {
        vec.push(trimmed.to_string());
    }
}

fn parse_string_array_json(raw: &str) -> Vec<String> {
    serde_json::from_str::<Vec<String>>(raw).unwrap_or_default()
}

fn merge_json_objects(existing: &Value, incoming: &Value) -> Value {
    match (existing, incoming) {
        (Value::Object(a), Value::Object(b)) => {
            let mut merged = a.clone();
            for (k, v) in b {
                if !v.is_null() {
                    merged.insert(k.clone(), v.clone());
                }
            }
            Value::Object(merged)
        }
        (_, Value::Object(_)) => incoming.clone(),
        (Value::Object(_), _) => existing.clone(),
        _ => json!({}),
    }
}

fn link_origin_from_str(raw: &str) -> LinkOrigin {
    if raw == "primary" {
        LinkOrigin::Primary
    } else if raw == "manual" {
        LinkOrigin::Manual
    } else if let Some(reason) = raw.strip_prefix("auto:") {
        LinkOrigin::Auto(reason.to_string())
    } else if let Some(reason) = raw.strip_prefix("suggested:") {
        LinkOrigin::Suggested(reason.to_string())
    } else {
        LinkOrigin::Auto(raw.to_string())
    }
}

fn platform_to_source_handle(p: &PlatformIdentity) -> Option<Value> {
    if p.workspace_id.trim().is_empty() || !is_in_app_engine(&p.platform) {
        return None;
    }
    let kind = match p.handle_kind.as_str() {
        "creator" => HandleKind::Creator,
        "tag" => HandleKind::Tag,
        _ => HandleKind::User,
    };
    let service = (!p.service.is_empty()).then(|| p.service.clone());
    let handle = SourceHandle {
        engine: p.platform.clone(),
        kind,
        native_id: p.native_id.clone(),
        service,
        confidence: p.confidence,
        link_origin: link_origin_from_str(&p.link_origin),
    };
    let mut val = serde_json::to_value(&handle).ok()?;
    val["key"] = json!(handle.key());
    val["workspaceId"] = json!(p.workspace_id);
    Some(val)
}

fn build_handles_for_record(
    primary: Option<&SourceHandle>,
    platforms: &[PlatformIdentity],
) -> Vec<Value> {
    let mut handles = Vec::new();
    let mut seen_keys = HashSet::new();
    if let Some(p) = primary {
        let key = p.key();
        if seen_keys.insert(key.clone()) {
            let mut v = serde_json::to_value(p).unwrap_or(Value::Null);
            v["key"] = json!(key);
            v["workspaceId"] = json!(p.workspace_id());
            handles.push(v);
        }
    }
    for item in platforms {
        if let Some(val) = platform_to_source_handle(item) {
            let key = val.get("key").and_then(Value::as_str).unwrap_or("");
            if !key.is_empty() && seen_keys.insert(key.to_string()) {
                handles.push(val);
            }
        }
    }
    handles
}

fn load_platform_ids_for_identity(
    conn: &Connection,
    identity_id: &str,
) -> Result<Vec<PlatformIdentity>, PtiloError> {
    let mut stmt = conn
        .prepare(
            "SELECT platform, service, nativeId, handleKind, workspaceId, profileUrl, displayLabel, \
                    confidence, linkOrigin, isActive \
             FROM ptilo_artist_platform_ids \
             WHERE identityId = ?1 \
             ORDER BY confidence DESC, isActive DESC, platform ASC, nativeId ASC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map(params![identity_id], |r| {
            Ok(PlatformIdentity {
                platform: r.get(0)?,
                service: r.get(1)?,
                native_id: r.get(2)?,
                handle_kind: r.get(3)?,
                workspace_id: r.get(4)?,
                profile_url: r.get(5)?,
                display_label: r.get(6)?,
                confidence: r.get::<_, f64>(7)? as f32,
                link_origin: r.get(8)?,
                is_active: r.get::<_, i64>(9)? != 0,
            })
        })
        .map_err(sql_err)?;
    let mut out = Vec::new();
    for row in rows {
        out.push(row.map_err(sql_err)?);
    }
    Ok(out)
}

pub fn load_identity_by_id(
    conn: &Connection,
    identity_id: &str,
    primary_override: Option<&SourceHandle>,
    fetched_from_remote: bool,
) -> Result<Option<ArtistIdentityRecord>, PtiloError> {
    let row = conn
        .query_row(
            "SELECT identityId, displayName, bio, bioMarkdown, avatarUrl, bannerUrl, \
                    aliasesJson, rawUrlsJson, sourceMetaJson, remoteFetchedAt, updatedAt \
             FROM ptilo_artist_identities WHERE identityId = ?1 LIMIT 1;",
            params![identity_id],
            |r| {
                Ok((
                    r.get::<_, String>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, String>(2)?,
                    r.get::<_, String>(3)?,
                    r.get::<_, String>(4)?,
                    r.get::<_, String>(5)?,
                    r.get::<_, String>(6)?,
                    r.get::<_, String>(7)?,
                    r.get::<_, String>(8)?,
                    r.get::<_, i64>(9)?,
                    r.get::<_, i64>(10)?,
                ))
            },
        )
        .optional()
        .map_err(sql_err)?;
    let Some((
        id,
        display_name,
        bio,
        bio_markdown,
        avatar_url,
        banner_url,
        aliases_json,
        raw_urls_json,
        meta_json,
        _remote_fetched_at,
        updated_at,
    )) = row
    else {
        return Ok(None);
    };
    let platform_ids = load_platform_ids_for_identity(conn, &id)?;
    let pixiv_user_id = pixiv_uid_from_platform_ids(&platform_ids);
    let handles = build_handles_for_record(primary_override, &platform_ids);
    let primary = primary_override
        .map(SourceHandle::key)
        .unwrap_or_else(|| id.clone());
    Ok(Some(ArtistIdentityRecord {
        identity_id: id,
        display_name,
        primary,
        pixiv_user_id,
        bio,
        bio_markdown,
        avatar_url,
        banner_url,
        aliases: parse_string_array_json(&aliases_json),
        raw_urls: parse_string_array_json(&raw_urls_json),
        source_meta: serde_json::from_str(&meta_json).unwrap_or_else(|_| json!({})),
        platform_ids,
        handles,
        fetched_from_remote,
        updated_at,
    }))
}

pub fn lookup_remote_fetched_at(conn: &Connection, workspace_id: &str) -> Result<i64, PtiloError> {
    if let Some(rec) = lookup_identity_by_workspace_id(conn, workspace_id)? {
        let ts: i64 = conn
            .query_row(
                "SELECT remoteFetchedAt FROM ptilo_artist_identities WHERE identityId = ?1;",
                params![rec.identity_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?
            .unwrap_or(0);
        return Ok(ts);
    }
    Ok(0)
}

pub fn lookup_identity_by_platform(
    conn: &Connection,
    platform: &str,
    service: &str,
    native_id: &str,
) -> Result<Option<ArtistIdentityRecord>, PtiloError> {
    let id: Option<String> = conn
        .query_row(
            "SELECT identityId FROM ptilo_artist_platform_ids \
             WHERE platform = ?1 AND service = ?2 AND nativeId = ?3 LIMIT 1;",
            params![
                platform.trim().to_ascii_lowercase(),
                service.trim().to_ascii_lowercase(),
                native_id.trim(),
            ],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    match id {
        Some(identity_id) => load_identity_by_id(conn, &identity_id, None, false),
        None => Ok(None),
    }
}

pub fn lookup_identity_by_workspace_id(
    conn: &Connection,
    workspace_id: &str,
) -> Result<Option<ArtistIdentityRecord>, PtiloError> {
    let trimmed = workspace_id.trim();
    if trimmed.is_empty() {
        return Ok(None);
    }
    let parsed = parse_workspace_id(trimmed).ok();
    let normalized_ws = parsed
        .as_ref()
        .map(SourceHandle::workspace_id)
        .unwrap_or_else(|| trimmed.to_string());

    let mut matched_id: Option<String> = conn
        .query_row(
            "SELECT identityId FROM ptilo_artist_platform_ids \
             WHERE workspaceId = ?1 OR workspaceId = ?2 LIMIT 1;",
            params![trimmed, normalized_ws],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;

    if matched_id.is_none()
        && let Some(ref handle) = parsed
    {
        matched_id = conn
            .query_row(
                "SELECT identityId FROM ptilo_artist_platform_ids \
                 WHERE platform = ?1 AND service = ?2 AND nativeId = ?3 LIMIT 1;",
                params![
                    handle.engine.to_ascii_lowercase(),
                    handle.service.as_deref().unwrap_or("").to_ascii_lowercase(),
                    handle.native_id,
                ],
                |r| r.get(0),
            )
            .optional()
            .map_err(sql_err)?;
        if matched_id.is_none() {
            let key = handle.key();
            matched_id = conn
                .query_row(
                    "SELECT identityId FROM ptilo_artist_identities WHERE identityId = ?1 LIMIT 1;",
                    params![key],
                    |r| r.get(0),
                )
                .optional()
                .map_err(sql_err)?;
        }
    }

    match matched_id {
        Some(identity_id) => load_identity_by_id(conn, &identity_id, parsed.as_ref(), false),
        None => Ok(None),
    }
}

fn find_matching_identity_ids(
    conn: &Connection,
    primary: &SourceHandle,
    platforms: &[PlatformIdentity],
) -> Result<Vec<String>, PtiloError> {
    let mut ids = Vec::new();
    let lookup_platform_id =
        |platform: &str, service: &str, native_id: &str| -> Result<Option<String>, PtiloError> {
            if native_id.trim().is_empty() {
                return Ok(None);
            }
            conn.query_row(
                "SELECT identityId FROM ptilo_artist_platform_ids \
             WHERE platform = ?1 AND service = ?2 AND nativeId = ?3 LIMIT 1;",
                params![
                    platform.to_ascii_lowercase(),
                    service.to_ascii_lowercase(),
                    native_id.trim(),
                ],
                |r| r.get::<_, String>(0),
            )
            .optional()
            .map_err(sql_err)
        };

    if let Some(found) = lookup_platform_id(
        &primary.engine,
        primary.service.as_deref().unwrap_or(""),
        &primary.native_id,
    )? {
        push_unique_string(&mut ids, &found);
    }

    let primary_key = primary.key();
    if let Some(found) = conn
        .query_row(
            "SELECT identityId FROM ptilo_artist_identities WHERE identityId = ?1 LIMIT 1;",
            params![primary_key],
            |r| r.get::<_, String>(0),
        )
        .optional()
        .map_err(sql_err)?
    {
        push_unique_string(&mut ids, &found);
    }

    for p in platforms {
        if p.confidence >= 0.85
            && p.platform != "website"
            && p.link_origin != "auto:post_source"
            && let Some(found) = lookup_platform_id(&p.platform, &p.service, &p.native_id)?
        {
            push_unique_string(&mut ids, &found);
        }
    }
    Ok(ids)
}

pub fn upsert_artist_identity(
    conn: &Connection,
    primary: &SourceHandle,
    display_name: &str,
    patch: &IdentityMetadataPatch,
    platform_ids: &[PlatformIdentity],
    mark_remote_fetched: bool,
    fetched_from_remote: bool,
    now_ms: i64,
) -> Result<ArtistIdentityRecord, PtiloError> {
    let mut all_platforms = extract_from_primary_handle(primary);
    for p in platform_ids {
        let key = (
            p.platform.to_ascii_lowercase(),
            p.service.to_ascii_lowercase(),
            p.native_id.trim().to_string(),
        );
        if key.2.is_empty() {
            continue;
        }
        if let Some(existing) = all_platforms
            .iter_mut()
            .find(|item| item.platform == key.0 && item.service == key.1 && item.native_id == key.2)
        {
            if p.confidence > existing.confidence {
                existing.confidence = p.confidence;
                existing.link_origin = p.link_origin.clone();
            }
            if existing.workspace_id.is_empty() && !p.workspace_id.is_empty() {
                existing.workspace_id = p.workspace_id.clone();
            }
            if existing.profile_url.is_empty() && !p.profile_url.is_empty() {
                existing.profile_url = p.profile_url.clone();
            }
            if !p.is_active {
                existing.is_active = false;
            }
        } else {
            let mut normalized = p.clone();
            normalized.platform = key.0;
            normalized.service = key.1;
            normalized.native_id = key.2;
            all_platforms.push(normalized);
        }
    }

    let existing_ids = find_matching_identity_ids(conn, primary, &all_platforms)?;
    let pixiv_uid = pixiv_uid_from_platform_ids(&all_platforms);
    let canonical_id =
        if let Some(existing_pixiv) = existing_ids.iter().find(|id| id.starts_with("pixiv:")) {
            existing_pixiv.clone()
        } else if let Some(ref uid) = pixiv_uid {
            format!("pixiv:{uid}")
        } else if let Some(first) = existing_ids.first() {
            first.clone()
        } else {
            primary.key()
        };

    let mut eff_display_name = display_name.trim().to_string();
    let mut eff_bio = patch.bio.trim().to_string();
    let mut eff_bio_md = patch.bio_markdown.trim().to_string();
    let mut eff_avatar = patch.avatar_url.trim().to_string();
    let mut eff_banner = patch.banner_url.trim().to_string();
    let mut eff_aliases: Vec<String> = Vec::new();
    for a in &patch.aliases {
        push_unique_string(&mut eff_aliases, a);
    }
    let mut eff_urls: Vec<String> = Vec::new();
    for u in &patch.raw_urls {
        push_unique_string(&mut eff_urls, u);
    }
    let mut eff_meta = patch.source_meta.clone();
    let mut eff_remote_fetched_at = if mark_remote_fetched { now_ms } else { 0 };
    let mut eff_created_at = now_ms;

    // Load and merge all existing identity rows into canonical_id.
    for old_id in &existing_ids {
        let row = conn
            .query_row(
                "SELECT displayName, bio, bioMarkdown, avatarUrl, bannerUrl, \
                        aliasesJson, rawUrlsJson, sourceMetaJson, remoteFetchedAt, createdAt \
                 FROM ptilo_artist_identities WHERE identityId = ?1 LIMIT 1;",
                params![old_id],
                |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, String>(2)?,
                        r.get::<_, String>(3)?,
                        r.get::<_, String>(4)?,
                        r.get::<_, String>(5)?,
                        r.get::<_, String>(6)?,
                        r.get::<_, String>(7)?,
                        r.get::<_, i64>(8)?,
                        r.get::<_, i64>(9)?,
                    ))
                },
            )
            .optional()
            .map_err(sql_err)?;
        if let Some((dn, b, bm, av, bn, al_j, url_j, meta_j, rfa, ca)) = row {
            if eff_display_name.is_empty() && !dn.trim().is_empty() {
                eff_display_name = dn.trim().to_string();
            }
            if eff_bio.is_empty() && !b.trim().is_empty() {
                eff_bio = b.trim().to_string();
            }
            if eff_bio_md.is_empty() && !bm.trim().is_empty() {
                eff_bio_md = bm.trim().to_string();
            }
            if eff_avatar.is_empty() && !av.trim().is_empty() {
                eff_avatar = av.trim().to_string();
            }
            if eff_banner.is_empty() && !bn.trim().is_empty() {
                eff_banner = bn.trim().to_string();
            }
            for a in parse_string_array_json(&al_j) {
                push_unique_string(&mut eff_aliases, &a);
            }
            for u in parse_string_array_json(&url_j) {
                push_unique_string(&mut eff_urls, &u);
            }
            let old_meta: Value = serde_json::from_str(&meta_j).unwrap_or_else(|_| json!({}));
            eff_meta = merge_json_objects(&old_meta, &eff_meta);
            eff_remote_fetched_at = eff_remote_fetched_at.max(rfa);
            if ca > 0 && ca < eff_created_at {
                eff_created_at = ca;
            }
        }
    }

    conn.execute(
        "INSERT OR REPLACE INTO ptilo_artist_identities \
         (identityId, displayName, bio, bioMarkdown, avatarUrl, bannerUrl, \
          aliasesJson, rawUrlsJson, sourceMetaJson, remoteFetchedAt, createdAt, updatedAt) \
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12);",
        params![
            canonical_id,
            eff_display_name,
            eff_bio,
            eff_bio_md,
            eff_avatar,
            eff_banner,
            serde_json::to_string(&eff_aliases).unwrap_or_else(|_| "[]".into()),
            serde_json::to_string(&eff_urls).unwrap_or_else(|_| "[]".into()),
            serde_json::to_string(&eff_meta).unwrap_or_else(|_| "{}".into()),
            eff_remote_fetched_at,
            eff_created_at,
            now_ms,
        ],
    )
    .map_err(sql_err)?;

    for old_id in &existing_ids {
        if old_id != &canonical_id {
            conn.execute(
                "UPDATE ptilo_artist_platform_ids SET identityId = ?1, updatedAt = ?2 WHERE identityId = ?3;",
                params![canonical_id, now_ms, old_id],
            )
            .map_err(sql_err)?;
            conn.execute(
                "DELETE FROM ptilo_artist_identities WHERE identityId = ?1;",
                params![old_id],
            )
            .map_err(sql_err)?;
        }
    }

    for p in &all_platforms {
        let existing_row = conn
            .query_row(
                "SELECT workspaceId, profileUrl, displayLabel, confidence, linkOrigin, firstSeenAt \
                 FROM ptilo_artist_platform_ids \
                 WHERE platform = ?1 AND service = ?2 AND nativeId = ?3 LIMIT 1;",
                params![p.platform, p.service, p.native_id],
                |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, String>(2)?,
                        r.get::<_, f64>(3)? as f32,
                        r.get::<_, String>(4)?,
                        r.get::<_, i64>(5)?,
                    ))
                },
            )
            .optional()
            .map_err(sql_err)?;
        let (ws_id, prof_url, disp_lbl, conf, origin, first_seen) = match existing_row {
            Some((ews, epu, edl, econf, eorg, efs)) => {
                let keep_manual = eorg == "manual";
                let (next_conf, next_org) = if keep_manual || econf > p.confidence {
                    (econf.max(p.confidence), eorg)
                } else {
                    (p.confidence, p.link_origin.clone())
                };
                (
                    if !p.workspace_id.is_empty() {
                        p.workspace_id.clone()
                    } else {
                        ews
                    },
                    if !p.profile_url.is_empty() {
                        p.profile_url.clone()
                    } else {
                        epu
                    },
                    if !p.display_label.is_empty() {
                        p.display_label.clone()
                    } else {
                        edl
                    },
                    next_conf,
                    next_org,
                    if efs > 0 { efs } else { now_ms },
                )
            }
            None => (
                p.workspace_id.clone(),
                p.profile_url.clone(),
                p.display_label.clone(),
                p.confidence,
                p.link_origin.clone(),
                now_ms,
            ),
        };
        conn.execute(
            "INSERT OR REPLACE INTO ptilo_artist_platform_ids \
             (platform, service, nativeId, identityId, handleKind, workspaceId, profileUrl, \
              displayLabel, confidence, linkOrigin, isActive, firstSeenAt, updatedAt) \
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13);",
            params![
                p.platform,
                p.service,
                p.native_id,
                canonical_id,
                p.handle_kind,
                ws_id,
                prof_url,
                disp_lbl,
                f64::from(conf),
                origin,
                i32::from(p.is_active),
                first_seen,
                now_ms,
            ],
        )
        .map_err(sql_err)?;
    }

    let mut candidate_keys = vec![primary.key()];
    for old_id in &existing_ids {
        candidate_keys.push(old_id.clone());
        candidate_keys.push(format!("identity:{old_id}"));
    }
    for p in &all_platforms {
        let kind = match p.handle_kind.as_str() {
            "creator" => HandleKind::Creator,
            "tag" => HandleKind::Tag,
            _ => HandleKind::User,
        };
        let handle = SourceHandle {
            engine: p.platform.clone(),
            kind,
            native_id: p.native_id.clone(),
            service: (!p.service.is_empty()).then(|| p.service.clone()),
            confidence: p.confidence,
            link_origin: LinkOrigin::Primary,
        };
        candidate_keys.push(handle.key());
    }
    crate::reactions::consolidate_artist_reactions_for_identity(
        conn,
        &canonical_id,
        &candidate_keys,
        now_ms,
    )?;

    load_identity_by_id(conn, &canonical_id, Some(primary), fetched_from_remote)?.ok_or_else(|| {
        PtiloError::Internal {
            message: format!("failed to reload persisted identity {canonical_id}"),
        }
    })
}

pub fn list_identities(
    conn: &Connection,
    platform_filter: Option<&str>,
    query: Option<&str>,
    limit: usize,
    offset: usize,
) -> Result<Vec<ArtistIdentityRecord>, PtiloError> {
    let q = query.map(str::trim).filter(|s| !s.is_empty());
    let plat = platform_filter
        .map(|s| s.trim().to_ascii_lowercase())
        .filter(|s| !s.is_empty());
    let mut stmt = conn
        .prepare(
            "SELECT identityId, displayName, bio, bioMarkdown, avatarUrl, bannerUrl, \
                    aliasesJson, rawUrlsJson, sourceMetaJson, updatedAt \
             FROM ptilo_artist_identities ORDER BY updatedAt DESC;",
        )
        .map_err(sql_err)?;
    let rows = stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
                r.get::<_, String>(3)?,
                r.get::<_, String>(4)?,
                r.get::<_, String>(5)?,
                r.get::<_, String>(6)?,
                r.get::<_, String>(7)?,
                r.get::<_, String>(8)?,
                r.get::<_, i64>(9)?,
            ))
        })
        .map_err(sql_err)?;

    let mut all_ids = Vec::new();
    for row in rows {
        all_ids.push(row.map_err(sql_err)?);
    }
    let mut platform_stmt = conn
        .prepare(
            "SELECT identityId, platform, service, nativeId, handleKind, workspaceId, profileUrl, \
                    displayLabel, confidence, linkOrigin, isActive \
             FROM ptilo_artist_platform_ids ORDER BY confidence DESC, platform ASC;",
        )
        .map_err(sql_err)?;
    let mut by_identity: HashMap<String, Vec<PlatformIdentity>> = HashMap::new();
    for row in platform_stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                PlatformIdentity {
                    platform: r.get(1)?,
                    service: r.get(2)?,
                    native_id: r.get(3)?,
                    handle_kind: r.get(4)?,
                    workspace_id: r.get(5)?,
                    profile_url: r.get(6)?,
                    display_label: r.get(7)?,
                    confidence: r.get::<_, f64>(8)? as f32,
                    link_origin: r.get(9)?,
                    is_active: r.get::<_, i64>(10)? != 0,
                },
            ))
        })
        .map_err(sql_err)?
    {
        let (id, pid) = row.map_err(sql_err)?;
        by_identity.entry(id).or_default().push(pid);
    }

    let q_low = q.map(str::to_ascii_lowercase);
    let mut filtered = Vec::new();
    for (id, dn, bio, bio_md, av, bn, al_j, url_j, meta_j, updated_at) in all_ids {
        let platforms = by_identity.remove(&id).unwrap_or_default();
        if let Some(ref pf) = plat
            && !platforms.iter().any(|p| p.platform == *pf)
        {
            continue;
        }
        let aliases = parse_string_array_json(&al_j);
        if let Some(ref ql) = q_low {
            let hit = dn.to_ascii_lowercase().contains(ql)
                || id.to_ascii_lowercase().contains(ql)
                || aliases.iter().any(|a| a.to_ascii_lowercase().contains(ql))
                || platforms.iter().any(|p| {
                    p.native_id.to_ascii_lowercase().contains(ql)
                        || p.display_label.to_ascii_lowercase().contains(ql)
                });
            if !hit {
                continue;
            }
        }
        let pixiv_user_id = pixiv_uid_from_platform_ids(&platforms);
        let handles = build_handles_for_record(None, &platforms);
        filtered.push(ArtistIdentityRecord {
            identity_id: id.clone(),
            display_name: dn,
            primary: id,
            pixiv_user_id,
            bio,
            bio_markdown: bio_md,
            avatar_url: av,
            banner_url: bn,
            aliases,
            raw_urls: parse_string_array_json(&url_j),
            source_meta: serde_json::from_str(&meta_j).unwrap_or_else(|_| json!({})),
            platform_ids: platforms,
            handles,
            fetched_from_remote: false,
            updated_at,
        });
    }
    Ok(filtered.into_iter().skip(offset).take(limit).collect())
}

pub fn link_handles(
    conn: &Connection,
    workspace_id: &str,
    target_workspace_id: &str,
    now_ms: i64,
) -> Result<ArtistIdentityRecord, PtiloError> {
    let primary = parse_workspace_id(workspace_id)?;
    let target = parse_workspace_id(target_workspace_id)?;
    let mut target_pids = extract_from_primary_handle(&target);
    for pid in &mut target_pids {
        pid.confidence = 1.0;
        pid.link_origin = "manual".into();
    }
    upsert_artist_identity(
        conn,
        &primary,
        "",
        &IdentityMetadataPatch::default(),
        &target_pids,
        false,
        false,
        now_ms,
    )
}

pub fn unlink_handle(
    conn: &Connection,
    workspace_id: &str,
    target_workspace_id: &str,
    now_ms: i64,
) -> Result<ArtistIdentityRecord, PtiloError> {
    let primary = parse_workspace_id(workspace_id)?;
    let target = parse_workspace_id(target_workspace_id)?;
    let target_key = target.key();
    if primary.key() == target_key {
        return Err(PtiloError::InvalidArgument {
            message: "cannot unlink primary handle from itself".into(),
        });
    }
    let current = lookup_identity_by_workspace_id(conn, workspace_id)?.ok_or_else(|| {
        PtiloError::NotFound {
            message: format!("artist identity not found: {workspace_id}"),
        }
    })?;
    conn.execute(
        "INSERT OR IGNORE INTO ptilo_artist_identities \
         (identityId, displayName, createdAt, updatedAt) VALUES (?1, '', ?2, ?2);",
        params![target_key, now_ms],
    )
    .map_err(sql_err)?;
    conn.execute(
        "UPDATE ptilo_artist_platform_ids SET identityId = ?1, linkOrigin = 'manual', updatedAt = ?2 \
         WHERE identityId = ?3 AND platform = ?4 AND service = ?5 AND nativeId = ?6;",
        params![
            target_key,
            now_ms,
            current.identity_id,
            target.engine.to_ascii_lowercase(),
            target.service.as_deref().unwrap_or("").to_ascii_lowercase(),
            target.native_id,
        ],
    )
    .map_err(sql_err)?;
    load_identity_by_id(conn, &current.identity_id, Some(&primary), false)?.ok_or_else(|| {
        PtiloError::NotFound {
            message: format!("artist identity disappeared: {}", current.identity_id),
        }
    })
}

pub fn collect_platform_ids_from_params(
    params: &Value,
    primary: &SourceHandle,
) -> (IdentityMetadataPatch, Vec<PlatformIdentity>) {
    let mut patch = IdentityMetadataPatch {
        bio: params
            .get("bio")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string(),
        bio_markdown: params
            .get("bioMarkdown")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string(),
        avatar_url: params
            .get("avatarUrl")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string(),
        banner_url: params
            .get("bannerUrl")
            .and_then(Value::as_str)
            .unwrap_or("")
            .trim()
            .to_string(),
        aliases: params
            .get("aliases")
            .and_then(Value::as_array)
            .map(|a| {
                a.iter()
                    .filter_map(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(str::to_string)
                    .collect()
            })
            .unwrap_or_default(),
        raw_urls: Vec::new(),
        source_meta: params
            .get("sourceMeta")
            .cloned()
            .unwrap_or_else(|| json!({})),
    };
    let mut pids = extract_from_primary_handle(primary);
    if !patch.bio.is_empty() {
        for url in extract_urls_from_text(&patch.bio) {
            push_unique_string(&mut patch.raw_urls, &url);
            pids.extend(extract_platform_ids_from_url(&url, "artist_bio", true));
        }
    }
    if let Some(links) = params.get("links") {
        let (link_pids, link_urls) = extract_from_pawchive_links(&primary.engine, links);
        pids.extend(link_pids);
        for url in link_urls {
            push_unique_string(&mut patch.raw_urls, &url);
        }
    }
    if let Some(post_sources) = params.get("postSources").and_then(Value::as_array) {
        for src in post_sources {
            if let Some(u) = src.as_str().map(str::trim).filter(|s| !s.is_empty()) {
                push_unique_string(&mut patch.raw_urls, u);
                pids.extend(extract_platform_ids_from_url(u, "post_source", true));
            }
        }
    }
    if let Some(pid_arr) = params.get("platformIds").and_then(Value::as_array) {
        for raw in pid_arr {
            if let Ok(p) = serde_json::from_value::<PlatformIdentity>(raw.clone()) {
                pids.push(p);
            }
        }
    }
    if let Some(uid) = params
        .get("pixivUserId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| is_ascii_positive_digits(s))
    {
        pids.push(PlatformIdentity {
            platform: "pixiv".into(),
            service: String::new(),
            native_id: uid.to_string(),
            handle_kind: "user".into(),
            workspace_id: uid.to_string(),
            profile_url: format!("https://www.pixiv.net/users/{uid}"),
            display_label: format!("UID {uid}"),
            confidence: 0.95,
            link_origin: "auto:explicit".into(),
            is_active: true,
        });
    }
    (patch, pids)
}

pub fn try_dispatch_artist_identity_local(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out = match method {
        "artist.identities.get" => {
            let rec = if let Some(id) = params.get("identityId").and_then(Value::as_str) {
                load_identity_by_id(conn, id.trim(), None, false)?
            } else if let Some(ws) = params
                .get("workspaceId")
                .or_else(|| params.get("artistId"))
                .and_then(Value::as_str)
            {
                lookup_identity_by_workspace_id(conn, ws)?
            } else if let (Some(plat), Some(nid)) = (
                params.get("platform").and_then(Value::as_str),
                params.get("nativeId").and_then(Value::as_str),
            ) {
                let svc = params.get("service").and_then(Value::as_str).unwrap_or("");
                lookup_identity_by_platform(conn, plat, svc, nid)?
            } else {
                return Err(PtiloError::InvalidArgument {
                    message: "artist.identities.get requires identityId, workspaceId, or platform+nativeId".into(),
                });
            };
            json!({ "ok": true, "data": { "identity": rec } })
        }
        "artist.identities.list" => {
            let platform = params.get("platform").and_then(Value::as_str);
            let query = params.get("query").and_then(Value::as_str);
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(100)
                .clamp(1, 500) as usize;
            let offset = params.get("offset").and_then(Value::as_u64).unwrap_or(0) as usize;
            let items = list_identities(conn, platform, query, limit, offset)?;
            json!({ "ok": true, "data": { "count": items.len(), "items": items } })
        }
        "artist.identities.upsert" => {
            let ws = params
                .get("workspaceId")
                .or_else(|| params.get("artistId"))
                .and_then(Value::as_str)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "artist.identities.upsert requires workspaceId".into(),
                })?;
            let primary = parse_workspace_id(ws)?;
            let name = params
                .get("displayName")
                .and_then(Value::as_str)
                .unwrap_or("");
            let (patch, pids) = collect_platform_ids_from_params(params, &primary);
            let rec =
                upsert_artist_identity(conn, &primary, name, &patch, &pids, false, false, now_ms)?;
            json!({ "ok": true, "data": rec })
        }
        "artist.link" => {
            let ws = params
                .get("workspaceId")
                .or_else(|| params.get("artistId"))
                .and_then(Value::as_str)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "artist.link requires workspaceId".into(),
                })?;
            let target = params
                .get("targetWorkspaceId")
                .and_then(Value::as_str)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "artist.link requires targetWorkspaceId".into(),
                })?;
            let rec = link_handles(conn, ws, target, now_ms)?;
            json!({ "ok": true, "data": rec })
        }
        "artist.unlink" => {
            let ws = params
                .get("workspaceId")
                .or_else(|| params.get("artistId"))
                .and_then(Value::as_str)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "artist.unlink requires workspaceId".into(),
                })?;
            let target = params
                .get("targetWorkspaceId")
                .and_then(Value::as_str)
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "artist.unlink requires targetWorkspaceId".into(),
                })?;
            let rec = unlink_handle(conn, ws, target, now_ms)?;
            json!({ "ok": true, "data": rec })
        }
        _ => return Ok(None),
    };
    Ok(Some(out))
}

#[cfg(test)]
mod tests {
    use super::*;
    use rusqlite::Connection;

    fn setup_db() -> Connection {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(ARTIST_IDENTITY_TABLES_SQL).unwrap();
        conn.execute_batch(crate::source_and_search::SOURCE_AND_SEARCH_TABLES_SQL)
            .unwrap();
        conn
    }

    #[test]
    fn persists_cross_platform_ids_independently_of_follow_and_merges_by_pixiv_uid() {
        let conn = setup_db();
        let dan = parse_workspace_id("booru:danbooru:river_owl").unwrap();
        let pids = vec![
            extract_platform_ids_from_url(
                "https://www.pixiv.net/users/123456",
                "artist_urls",
                true,
            ),
            extract_platform_ids_from_url("https://twitter.com/river_owl_art", "artist_urls", true),
        ]
        .into_iter()
        .flatten()
        .collect::<Vec<_>>();
        let patch = IdentityMetadataPatch {
            bio: "Illustrator bio".into(),
            aliases: vec!["河鸮".into()],
            raw_urls: vec!["https://www.pixiv.net/users/123456".into()],
            ..Default::default()
        };
        let rec1 =
            upsert_artist_identity(&conn, &dan, "River Owl", &patch, &pids, true, true, 1000)
                .unwrap();
        assert_eq!(rec1.identity_id, "pixiv:123456");
        assert_eq!(rec1.pixiv_user_id.as_deref(), Some("123456"));
        assert!(
            rec1.platform_ids
                .iter()
                .any(|p| p.platform == "danbooru" && p.native_id == "river_owl")
        );
        assert!(
            rec1.platform_ids
                .iter()
                .any(|p| p.platform == "twitter" && p.native_id == "river_owl_art")
        );

        // Follow and then unfollow in ptilo_local_source_follows: collected IDs must remain intact!
        let follow_params = json!({
            "canonicalKey": "booru:danbooru:river_owl",
            "sourceId": "danbooru",
            "artistId": "river_owl",
            "artistName": "River Owl"
        });
        crate::source_and_search::upsert_local_source_follow(&conn, &follow_params, 1100).unwrap();
        crate::source_and_search::remove_local_source_follow(&conn, &follow_params).unwrap();

        // Later viewing Kemono Fanbox 123456 merges cleanly under pixiv:123456 without losing Twitter or Danbooru.
        let kem = parse_workspace_id("booru:kemono:fanbox:123456").unwrap();
        let rec2 = upsert_artist_identity(
            &conn,
            &kem,
            "",
            &IdentityMetadataPatch::default(),
            &[],
            false,
            false,
            2000,
        )
        .unwrap();
        assert_eq!(rec2.identity_id, "pixiv:123456");
        assert!(rec2.platform_ids.iter().any(|p| p.platform == "danbooru"));
        assert!(
            rec2.platform_ids
                .iter()
                .any(|p| p.platform == "kemono" && p.service == "fanbox")
        );
        assert!(rec2.platform_ids.iter().any(|p| p.platform == "twitter"));

        let fetched = lookup_identity_by_workspace_id(&conn, "artist:123456")
            .unwrap()
            .unwrap();
        assert_eq!(fetched.identity_id, "pixiv:123456");
        assert_eq!(fetched.bio, "Illustrator bio");
        assert_eq!(fetched.aliases, vec!["河鸮"]);

        let list = list_identities(&conn, Some("twitter"), Some("river"), 10, 0).unwrap();
        assert_eq!(list.len(), 1);
        assert_eq!(list[0].identity_id, "pixiv:123456");

        // Unlink keeps target platform ID in SQLite under its own identity instead of deleting it.
        let after_unlink =
            unlink_handle(&conn, "artist:123456", "booru:danbooru:river_owl", 3000).unwrap();
        assert!(
            !after_unlink
                .platform_ids
                .iter()
                .any(|p| p.platform == "danbooru")
        );
        let standalone_dan = lookup_identity_by_workspace_id(&conn, "booru:danbooru:river_owl")
            .unwrap()
            .unwrap();
        assert_eq!(standalone_dan.identity_id, "danbooru:tag:river_owl");
    }
}
