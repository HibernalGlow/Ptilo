use std::path::{Path, PathBuf};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use serde_json::{Value, json};
use tgcli_embedded::{MediaKind, TelegramError};

use crate::booru_download_and_diag::{
    expand_tilde_path, freya_default_downloads_dir, part_file_for, resolve_default_downloads_root,
    upsert_download_task,
};
use crate::local_store::LocalEngine;

use super::{TelegramService, error_payload};

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn sanitize_chat_segment(chat_id: i64) -> String {
    chat_id.to_string()
}

pub(super) fn destination_filename(chat_id: i64, message_id: i32, suggested: &str) -> String {
    let chat = sanitize_chat_segment(chat_id);
    let clean = suggested.rsplit(['/', '\\']).next().unwrap_or("").trim();
    if clean.is_empty() {
        return format!("{chat}_{message_id}.bin");
    }
    let id_token = format!("_{message_id}.");
    if clean.contains(&id_token) {
        format!("{chat}_{clean}")
    } else {
        format!("{chat}_{message_id}_{clean}")
    }
}

fn resolve_root_dir(local: Option<&LocalEngine>, root_dir: Option<&str>) -> PathBuf {
    if let Some(raw) = root_dir.map(str::trim).filter(|s| !s.is_empty()) {
        return expand_tilde_path(raw);
    }
    local
        .and_then(|l| {
            l.with_conn(|conn| Ok(resolve_default_downloads_root(Some(conn))))
                .ok()
        })
        .unwrap_or_else(freya_default_downloads_dir)
}

fn record_task_state(
    local: Option<&LocalEngine>,
    canonical_key: &str,
    native_id: &str,
    title: &str,
    dest_path: &str,
    state: &str,
    downloaded_bytes: u64,
    total_bytes: u64,
    error_message: Option<&str>,
) {
    let Some(local) = local else { return };
    let _ = local.with_conn(|conn| {
        upsert_download_task(
            conn,
            canonical_key,
            "telegram",
            native_id,
            "Telegram",
            title,
            "",
            dest_path,
            state,
            downloaded_bytes as i64,
            total_bytes as i64,
            error_message,
            now_ms(),
        )
    });
}

fn register_shared_asset(native_id: &str, kind: MediaKind, ext: &str, dest_path: &Path) {
    let Some(layout) = freya_download_core::active_freya_layout() else {
        return;
    };
    let shared_kind = match kind {
        MediaKind::Video => freya_download_core::SharedMediaKind::Video,
        MediaKind::Photo | MediaKind::Image => freya_download_core::SharedMediaKind::Image,
        MediaKind::Document => freya_download_core::SharedMediaKind::from_extension(ext),
    };
    let slot = if shared_kind == freya_download_core::SharedMediaKind::Video {
        "video"
    } else {
        "p0"
    };
    let _ = freya_download_core::register_asset(
        &layout,
        freya_download_core::RegisterAssetRequest {
            source: "telegram",
            work_id: native_id,
            slot,
            variant: ext,
            kind: shared_kind,
            format: ext,
            path: dest_path,
            source_url: None,
        },
    );
}

pub(super) async fn execute(
    service: &TelegramService,
    local: Option<&LocalEngine>,
    chat_id: i64,
    message_id: i32,
    title: Option<&str>,
    root_dir: Option<&str>,
) -> Value {
    let mut logout = service.logout.subscribe();
    let native_id = format!("{chat_id}:{message_id}");
    let canonical_key = format!("telegram:{native_id}");
    let display_title = title
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned)
        .unwrap_or_else(|| format!("Telegram #{message_id}"));

    let run = async {
        let _permit = service
            .downloads
            .acquire()
            .await
            .map_err(|_| TelegramError::Unavailable)?;

        let source = {
            let mut guard = service.client.lock().await;
            if guard.is_none() {
                let exists = match &service.session_path {
                    Some(path) => path.try_exists().map_err(|_| TelegramError::Storage)?,
                    None => false,
                };
                if !exists {
                    return Err(TelegramError::NotAuthorized);
                }
                let path = service.session_path.as_deref().ok_or(TelegramError::Storage)?;
                *guard = Some(tgcli_embedded::EmbeddedTelegramClient::connect(path)?);
            }
            let client = guard.as_mut().ok_or(TelegramError::Storage)?;
            if client.pending_step().is_some() {
                return Err(TelegramError::NotAuthorized);
            }
            match client.message_image(chat_id, message_id, true) {
                Ok(img) => img,
                Err(TelegramError::ChatUnavailable) => {
                    if !client.is_authorized().await? {
                        return Err(TelegramError::NotAuthorized);
                    }
                    client.prepare_message_media(chat_id, message_id).await?
                }
                Err(err) => return Err(err),
            }
        };

        let media = source.open_media().await?;
        let meta = media.metadata().clone();
        let root = resolve_root_dir(local, root_dir);
        let filename = destination_filename(chat_id, message_id, &meta.filename);
        let dest_path = root.join("telegram").join(&filename);
        let dest_str = dest_path.to_string_lossy().into_owned();
        let part_path = PathBuf::from(part_file_for(&dest_str));

        // Reuse already downloaded file when its size matches known metadata.
        if let Ok(existing_meta) = tokio::fs::metadata(&dest_path).await
            && existing_meta.is_file()
            && existing_meta.len() > 0
            && meta.size_bytes.is_none_or(|expected| existing_meta.len() == expected)
        {
            let size = existing_meta.len();
            record_task_state(
                local,
                &canonical_key,
                &native_id,
                &display_title,
                &dest_str,
                "COMPLETED",
                size,
                size,
                None,
            );
            register_shared_asset(&native_id, meta.kind, &meta.extension, &dest_path);
            return Ok(json!({
                "ok": true,
                "data": {
                    "canonicalKey": canonical_key,
                    "destFilePath": dest_str,
                    "filename": filename,
                    "kind": meta.kind,
                    "mime": meta.mime,
                    "downloadedBytes": size,
                    "totalBytes": size,
                    "cached": true,
                }
            }));
        }

        let existing_part_bytes = tokio::fs::metadata(&part_path)
            .await
            .map(|m| m.len())
            .unwrap_or(0);
        let expected_total = meta.size_bytes.unwrap_or(0);
        record_task_state(
            local,
            &canonical_key,
            &native_id,
            &display_title,
            &dest_str,
            "RUNNING",
            existing_part_bytes,
            expected_total,
            None,
        );

        let mut last_update = Instant::now();
        let downloaded = match media
            .download_to_file(&part_path, existing_part_bytes, |dl, tot| {
                if last_update.elapsed() >= Duration::from_millis(250) {
                    record_task_state(
                        local,
                        &canonical_key,
                        &native_id,
                        &display_title,
                        &dest_str,
                        "RUNNING",
                        dl,
                        tot.unwrap_or(dl),
                        None,
                    );
                    last_update = Instant::now();
                }
            })
            .await
        {
            Ok(bytes) => bytes,
            Err(err) => {
                let part_bytes = tokio::fs::metadata(&part_path)
                    .await
                    .map(|m| m.len())
                    .unwrap_or(0);
                record_task_state(
                    local,
                    &canonical_key,
                    &native_id,
                    &display_title,
                    &dest_str,
                    "FAILED",
                    part_bytes,
                    expected_total,
                    Some(&format!("{err:?}")),
                );
                return Err(err);
            }
        };

        if let Some(parent) = dest_path.parent() {
            tokio::fs::create_dir_all(parent)
                .await
                .map_err(|_| TelegramError::Storage)?;
        }
        tokio::fs::rename(&part_path, &dest_path)
            .await
            .map_err(|_| TelegramError::Storage)?;

        let final_total = meta.size_bytes.unwrap_or(downloaded).max(downloaded);
        record_task_state(
            local,
            &canonical_key,
            &native_id,
            &display_title,
            &dest_str,
            "COMPLETED",
            downloaded,
            final_total,
            None,
        );
        register_shared_asset(&native_id, meta.kind, &meta.extension, &dest_path);

        Ok(json!({
            "ok": true,
            "data": {
                "canonicalKey": canonical_key,
                "destFilePath": dest_str,
                "filename": filename,
                "kind": meta.kind,
                "mime": meta.mime,
                "downloadedBytes": downloaded,
                "totalBytes": final_total,
                "cached": false,
            }
        }))
    };

    tokio::select! {
        biased;
        _ = logout.changed() => {
            record_task_state(
                local,
                &canonical_key,
                &native_id,
                &display_title,
                "",
                "CANCELLED",
                0,
                0,
                Some("AUTHENTICATION_REQUIRED"),
            );
            error_payload(TelegramError::NotAuthorized, false)
        }
        result = run => match result {
            Ok(payload) => payload,
            Err(error) => error_payload(error, false),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn destination_filename_scopes_by_chat_and_message_without_traversal() {
        assert_eq!(
            destination_filename(-100123456, 42, "photo_42.jpg"),
            "-100123456_photo_42.jpg"
        );
        assert_eq!(
            destination_filename(-100123456, 42, "clip.mp4"),
            "-100123456_42_clip.mp4"
        );
        assert_eq!(
            destination_filename(7, 9, "../nested/file.zip"),
            "7_9_file.zip"
        );
    }
}
