use crate::local_store::LocalEngine;
use freya_download_core::active_freya_layout;
use serde_json::Value;
use std::path::{Path, PathBuf};

pub(super) fn default_download_dir() -> PathBuf {
    crate::booru_download_and_diag::freya_default_downloads_dir()
}

pub(super) fn resolve_download_dir(
    local: &LocalEngine,
    params: &Value,
    fallback: &Path,
) -> PathBuf {
    let explicit = params
        .get("outputDir")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(crate::booru_download_and_diag::expand_tilde_path);
    let relative_sub = params
        .get("relativePath")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(sanitize_relative_subpath);
    let base_root = explicit.unwrap_or_else(|| {
        local
            .with_conn(|c| {
                Ok(crate::booru_download_and_diag::resolve_default_downloads_root(Some(c)))
            })
            .unwrap_or_else(|_| default_download_dir())
    });
    match relative_sub {
        Some(sub) if !sub.as_os_str().is_empty() => base_root.join(sub),
        _ => base_root.join(fallback),
    }
}

fn sanitize_relative_subpath(raw: &str) -> PathBuf {
    let mut out = PathBuf::new();
    for seg in raw.split(['/', '\\']) {
        let trimmed = seg.trim();
        if trimmed.is_empty() || trimmed == "." || trimmed == ".." {
            continue;
        }
        let cleaned: String = trimmed
            .chars()
            .map(|c| {
                if matches!(c, ':' | '*' | '?' | '"' | '<' | '>' | '|') || c.is_control() {
                    '_'
                } else {
                    c
                }
            })
            .collect();
        if !cleaned.is_empty() {
            out.push(cleaned);
        }
    }
    out
}

pub(super) fn shared_dir(id: u64) -> Option<PathBuf> {
    if id == 0 {
        return None;
    }
    Some(active_freya_layout()?.shared_pixiv_download_dir(id))
}

pub(super) fn prepare_shared_dir(id: u64) -> Option<PathBuf> {
    if id == 0 {
        return None;
    }
    let layout = active_freya_layout()?;
    let root = layout.shared_pixiv_download_dir(id);
    freya_core::ensure_root_skeleton(&layout).ok()?;
    std::fs::create_dir_all(&root).ok()?;
    Some(root)
}
