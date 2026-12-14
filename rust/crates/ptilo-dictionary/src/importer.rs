use std::fs;
use std::io::BufRead;
use std::path::Path;

use rusqlite::{Connection, params};
use serde::Deserialize;

pub use crate::parsers::ImportOptions;
use crate::manifest::{SiteManifestEntry, SiteVersionEntry, save_manifest_atomic, sha256_file};
use crate::models::{ImportFormat, ImportReport};
use crate::parsers::{
    ExtractedTagRow, extract_from_jsonl, extract_from_po, extract_from_sqlite, is_safe_ident,
    load_active_rows_for_merge, sanitize_revision,
};
use crate::schema::{init_cross_links_db, init_public_release_db};
use crate::store::{DictionaryError, now_epoch_ms};

pub(crate) fn import_public_dictionary_file(
    dict_dir: &Path,
    site_namespace: &str,
    format: ImportFormat,
    source_path: &Path,
    options: &ImportOptions,
    manifest: &mut crate::manifest::DictionaryManifest,
) -> Result<ImportReport, DictionaryError> {
    if site_namespace.is_empty() || !is_safe_ident(site_namespace) {
        return Err(DictionaryError::InvalidArgument(format!(
            "invalid site namespace '{site_namespace}'"
        )));
    }
    let rev = sanitize_revision(options.revision.as_deref());
    let src_label = options
        .source_id
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or_else(|| format.as_str());
    let locale = if options.default_locale.trim().is_empty() {
        "zh_CN"
    } else {
        options.default_locale.trim()
    };

    let extracted = match format {
        ImportFormat::FfdkjPixivSqlite
        | ImportFormat::FfdkjDanbooruSqlite
        | ImportFormat::DeepghsSiteTagsSqlite => {
            extract_from_sqlite(source_path, format, &rev, src_label, locale)?
        }
        ImportFormat::JsonlPatch => extract_from_jsonl(source_path, &rev, src_label, locale)?,
        ImportFormat::PoPatch => extract_from_po(source_path, &rev, locale)?,
        ImportFormat::CrossLinksJsonl => {
            return Err(DictionaryError::InvalidArgument(
                "cross_links_jsonl must target cross_links".into(),
            ));
        }
    };

    if extracted.len() < options.min_rows {
        return Err(DictionaryError::InvalidData(format!(
            "extracted {} rows (< min_rows {}) for site '{}'",
            extracted.len(),
            options.min_rows,
            site_namespace
        )));
    }

    let is_patch = matches!(format, ImportFormat::JsonlPatch | ImportFormat::PoPatch);
    let merged_rows: Vec<ExtractedTagRow> = if is_patch && options.merge_with_active {
        let mut base = load_active_rows_for_merge(dict_dir, site_namespace, manifest)?;
        for patch in extracted {
            let entry = base.entry(patch.raw_tag.clone()).or_insert_with(|| {
                ExtractedTagRow::new(patch.raw_tag.clone(), patch.canonical_tag.clone())
            });
            if !patch.canonical_tag.is_empty() {
                entry.canonical_tag = patch.canonical_tag;
            }
            if !patch.category.is_empty() {
                entry.category = patch.category;
            }
            entry.post_count = entry.post_count.max(patch.post_count);
            if !patch.description.is_empty() {
                entry.description = patch.description;
            }
            if !patch.en_name.is_empty() {
                entry.en_name = patch.en_name;
            }
            entry.aliases.extend(patch.aliases);
            for tr in patch.translations.into_values() {
                entry.insert_translation(tr);
            }
        }
        base.into_values().collect()
    } else {
        extracted
    };

    let release_dir = dict_dir.join("releases").join(site_namespace);
    fs::create_dir_all(&release_dir)?;
    let tmp = tempfile::NamedTempFile::new_in(&release_dir)?;
    let tmp_path = tmp.path().to_path_buf();

    let (row_count, alias_count, translation_count) = {
        let mut conn = Connection::open(&tmp_path)?;
        conn.execute_batch(
            "PRAGMA journal_mode = MEMORY;
             PRAGMA synchronous = OFF;
             PRAGMA temp_store = MEMORY;
             PRAGMA cache_size = -32768;",
        )?;
        init_public_release_db(&conn)?;
        let tx = conn.transaction()?;
        tx.execute(
            "INSERT OR REPLACE INTO dict_meta(key, value) VALUES ('schema_version', '1'), ('site_namespace', ?1), ('revision', ?2), ('source_id', ?3)",
            params![site_namespace, rev, src_label],
        )?;
        let mut a_count = 0usize;
        let mut t_count = 0usize;
        {
            let mut stmt_tag = tx.prepare(
                "INSERT INTO dict_tags (raw_tag, canonical_tag, category, post_count, description, en_name)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
            )?;
            let mut stmt_alias = tx.prepare(
                "INSERT OR IGNORE INTO dict_aliases (alias, canonical_tag, locale, source)
                 VALUES (?1, ?2, '', ?3)",
            )?;
            let mut stmt_trans = tx.prepare(
                "INSERT OR REPLACE INTO dict_translations
                 (canonical_tag, locale, display_name, source, revision, confidence, priority_rank)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
            )?;
            let mut stmt_fts = tx.prepare(
                "INSERT INTO dict_search_fts (raw_tag, canonical_tag, aliases_text, display_names_text, description)
                 VALUES (?1, ?2, ?3, ?4, ?5)",
            )?;
            for row in &merged_rows {
                stmt_tag.execute(params![
                    row.raw_tag,
                    row.canonical_tag,
                    row.category,
                    row.post_count,
                    row.description,
                    row.en_name
                ])?;
                let mut aliases_joined = Vec::with_capacity(row.aliases.len());
                for alias in &row.aliases {
                    stmt_alias.execute(params![alias, row.canonical_tag, src_label])?;
                    aliases_joined.push(alias.as_str());
                    a_count += 1;
                }
                let mut displays_joined = Vec::with_capacity(row.translations.len());
                for tr in row.translations.values() {
                    stmt_trans.execute(params![
                        row.canonical_tag,
                        tr.locale,
                        tr.display_name,
                        tr.source,
                        tr.revision,
                        tr.confidence,
                        tr.priority_rank
                    ])?;
                    displays_joined.push(tr.display_name.as_str());
                    t_count += 1;
                }
                stmt_fts.execute(params![
                    row.raw_tag,
                    row.canonical_tag,
                    aliases_joined.join(" "),
                    displays_joined.join(" "),
                    row.description
                ])?;
            }
        }
        tx.commit()?;
        conn.execute_batch("PRAGMA synchronous = NORMAL;")?;

        let integrity: String = conn.query_row("PRAGMA integrity_check;", [], |r| r.get(0))?;
        if !integrity.eq_ignore_ascii_case("ok") {
            return Err(DictionaryError::InvalidData(format!(
                "built dictionary DB failed integrity_check: {integrity}"
            )));
        }
        let mut fk_stmt = conn.prepare("PRAGMA foreign_key_check;")?;
        if fk_stmt.exists([])? {
            return Err(DictionaryError::InvalidData(
                "built dictionary DB failed foreign_key_check".into(),
            ));
        }
        (merged_rows.len(), a_count, t_count)
    };

    let rel_path = format!("releases/{site_namespace}/rev-{rev}.sqlite");
    let final_path = dict_dir.join(&rel_path);
    tmp.persist(&final_path)
        .map_err(|e| DictionaryError::Io(e.error))?;
    let sha256 = sha256_file(&final_path)?;
    let now = now_epoch_ms();

    let existing = manifest.sites.get(site_namespace).cloned();
    let prev_rev = existing
        .as_ref()
        .map(|e| e.active_rev.clone())
        .filter(|prev| prev != &rev)
        .or_else(|| existing.as_ref().and_then(|e| e.prev_rev.clone()));
    let mut versions = existing.map(|e| e.versions).unwrap_or_default();
    versions.retain(|v| v.revision != rev);
    versions.push(SiteVersionEntry {
        revision: rev.clone(),
        file_rel_path: rel_path.clone(),
        sha256: sha256.clone(),
        row_count,
        alias_count,
        translation_count,
        source_id: src_label.to_string(),
        format: format.as_str().to_string(),
        created_at: now,
    });

    manifest.sites.insert(
        site_namespace.to_string(),
        SiteManifestEntry {
            site_namespace: site_namespace.to_string(),
            active_rev: rev.clone(),
            prev_rev: prev_rev.clone(),
            file_rel_path: rel_path,
            sha256: sha256.clone(),
            row_count,
            updated_at: now,
            versions,
        },
    );
    save_manifest_atomic(dict_dir, manifest)?;

    Ok(ImportReport {
        site_namespace: site_namespace.to_string(),
        format: format.as_str().to_string(),
        revision: rev,
        row_count,
        alias_count,
        translation_count,
        sha256,
        release_path: final_path.display().to_string(),
        rollback_available: prev_rev.is_some(),
    })
}

#[derive(Debug, Deserialize)]
struct CrossLinkInput {
    source_site: String,
    source_canonical: String,
    target_site: String,
    target_canonical: String,
    confidence: Option<f64>,
    source: Option<String>,
}

pub(crate) fn import_cross_links_file(
    dict_dir: &Path,
    source_path: &Path,
    options: &ImportOptions,
    manifest: &mut crate::manifest::DictionaryManifest,
) -> Result<ImportReport, DictionaryError> {
    let rev = sanitize_revision(options.revision.as_deref());
    let file = fs::File::open(source_path)?;
    let reader = std::io::BufReader::new(file);
    let mut links = Vec::new();
    for (idx, line_res) in reader.lines().enumerate() {
        let line = line_res?;
        let trimmed = line.trim();
        if trimmed.is_empty() {
            continue;
        }
        let item: CrossLinkInput = serde_json::from_str(trimmed).map_err(|e| {
            DictionaryError::InvalidData(format!("invalid cross-link JSONL line {}: {e}", idx + 1))
        })?;
        links.push(item);
    }
    if links.len() < options.min_rows {
        return Err(DictionaryError::InvalidData(format!(
            "extracted {} cross_links (< min_rows {})",
            links.len(),
            options.min_rows
        )));
    }
    let release_dir = dict_dir.join("releases").join("cross_links");
    fs::create_dir_all(&release_dir)?;
    let tmp = tempfile::NamedTempFile::new_in(&release_dir)?;
    let tmp_path = tmp.path().to_path_buf();
    {
        let mut conn = Connection::open(&tmp_path)?;
        init_cross_links_db(&conn)?;
        let tx = conn.transaction()?;
        tx.execute(
            "INSERT OR REPLACE INTO dict_meta(key, value) VALUES ('schema_version', '1'), ('revision', ?1)",
            params![rev],
        )?;
        for link in &links {
            tx.execute(
                "INSERT OR REPLACE INTO cross_links
                 (source_site, source_canonical, target_site, target_canonical, confidence, source)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
                params![
                    link.source_site.trim().to_ascii_lowercase(),
                    link.source_canonical.trim(),
                    link.target_site.trim().to_ascii_lowercase(),
                    link.target_canonical.trim(),
                    link.confidence.unwrap_or(0.9),
                    link.source.as_deref().unwrap_or("curated_cross_links")
                ],
            )?;
        }
        tx.commit()?;
        let integrity: String = conn.query_row("PRAGMA integrity_check;", [], |r| r.get(0))?;
        if !integrity.eq_ignore_ascii_case("ok") {
            return Err(DictionaryError::InvalidData(format!(
                "cross_links integrity_check failed: {integrity}"
            )));
        }
    }
    let rel_path = format!("releases/cross_links/rev-{rev}.sqlite");
    let final_path = dict_dir.join(&rel_path);
    tmp.persist(&final_path)
        .map_err(|e| DictionaryError::Io(e.error))?;
    let sha256 = sha256_file(&final_path)?;
    let now = now_epoch_ms();
    let existing = manifest.sites.get("cross_links").cloned();
    let prev_rev = existing
        .as_ref()
        .map(|e| e.active_rev.clone())
        .filter(|prev| prev != &rev);
    let mut versions = existing.map(|e| e.versions).unwrap_or_default();
    versions.retain(|v| v.revision != rev);
    versions.push(SiteVersionEntry {
        revision: rev.clone(),
        file_rel_path: rel_path.clone(),
        sha256: sha256.clone(),
        row_count: links.len(),
        alias_count: 0,
        translation_count: 0,
        source_id: "cross_links".to_string(),
        format: ImportFormat::CrossLinksJsonl.as_str().to_string(),
        created_at: now,
    });
    manifest.sites.insert(
        "cross_links".to_string(),
        SiteManifestEntry {
            site_namespace: "cross_links".to_string(),
            active_rev: rev.clone(),
            prev_rev: prev_rev.clone(),
            file_rel_path: rel_path,
            sha256: sha256.clone(),
            row_count: links.len(),
            updated_at: now,
            versions,
        },
    );
    save_manifest_atomic(dict_dir, manifest)?;
    Ok(ImportReport {
        site_namespace: "cross_links".to_string(),
        format: ImportFormat::CrossLinksJsonl.as_str().to_string(),
        revision: rev,
        row_count: links.len(),
        alias_count: 0,
        translation_count: 0,
        sha256,
        release_path: final_path.display().to_string(),
        rollback_available: prev_rev.is_some(),
    })
}
