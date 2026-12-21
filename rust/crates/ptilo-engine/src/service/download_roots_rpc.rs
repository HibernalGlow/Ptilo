use std::path::PathBuf;

use freya_core::{
    FreyaLayout, FreyaPlatform, ensure_root_skeleton, resolve_android_mediastore_relative_path,
    resolve_default_downloads_root,
};
use freya_download_core::{
    DownloadDeliveryMode, DownloadRootKind, MigrationOptions, RegisterDownloadRootRequest,
    active_freya_layout, ensure_protected_nomedia, execute_migration, inspect_nomedia_entries,
    load_download_roots, load_migration_checkpoint, plan_migration, register_download_root,
    set_active_download_root, set_android_unified_downloads, set_delivery_mode,
    set_directory_nomedia, update_root_health,
};
use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use super::{VendorPixivService, envelope, required_str};

pub(super) const DOWNLOAD_ROOTS_RPC_PREFIXES: &[&str] = &[
    "download.roots.",
    "download.migration.",
    "download.nomedia.",
];

pub(super) fn is_download_roots_rpc(method: &str) -> bool {
    DOWNLOAD_ROOTS_RPC_PREFIXES
        .iter()
        .any(|prefix| method.starts_with(prefix))
}

fn storage_err(err: impl std::fmt::Display) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn invalid_arg(msg: impl Into<String>) -> PtiloError {
    PtiloError::InvalidArgument {
        message: msg.into(),
    }
}

fn require_layout() -> Result<FreyaLayout, PtiloError> {
    let layout = active_freya_layout()
        .ok_or_else(|| storage_err("Freya root layout is unavailable"))?;
    let _ = ensure_root_skeleton(&layout);
    Ok(layout)
}

fn parse_root_kind(raw: &str) -> Result<DownloadRootKind, PtiloError> {
    match raw.trim().to_ascii_lowercase().as_str() {
        "fs_path" | "fspath" | "path" | "filesystem" => Ok(DownloadRootKind::FsPath),
        "android_mediastore" | "mediastore" => Ok(DownloadRootKind::AndroidMediaStore),
        "android_saf_tree" | "saf" | "saf_tree" => Ok(DownloadRootKind::AndroidSafTree),
        other => Err(invalid_arg(format!("unsupported download root kind: {other}"))),
    }
}

fn parse_delivery_mode(raw: &str) -> Result<DownloadDeliveryMode, PtiloError> {
    match raw.trim().to_ascii_lowercase().as_str() {
        "direct_visible" | "direct" | "visible" => Ok(DownloadDeliveryMode::DirectVisible),
        "private_with_one_way_publish" | "private" | "one_way_publish" => {
            Ok(DownloadDeliveryMode::PrivateWithOneWayPublish)
        }
        other => Err(invalid_arg(format!("unsupported delivery mode: {other}"))),
    }
}

fn snapshot_payload(layout: &FreyaLayout) -> Result<Value, PtiloError> {
    let registry = load_download_roots(layout).map_err(storage_err)?;
    let env = freya_core::paths::env_map_from_process();
    let default_visible = FreyaPlatform::current()
        .and_then(|p| resolve_default_downloads_root(p, &env, None).ok())
        .map(|p| p.to_string_lossy().into_owned());
    let unified = registry.android_unified_downloads;
    let img_target = resolve_android_mediastore_relative_path("image", "ptilo", unified);
    let vid_target = resolve_android_mediastore_relative_path("video", "ptilo", unified);
    let doc_target = resolve_android_mediastore_relative_path("document", "ptilo", unified);
    Ok(json!({
        "registry": registry,
        "defaultVisibleRoot": default_visible,
        "legacyDownloadsDir": layout.shared_downloads_dir().to_string_lossy(),
        "androidMediaStoreTargets": {
            "image": img_target.relative_path,
            "video": vid_target.relative_path,
            "document": doc_target.relative_path,
        },
        "migrationCheckpoint": load_migration_checkpoint(layout),
    }))
}

fn parse_migration_options(params: &Value) -> Result<MigrationOptions, PtiloError> {
    let target_root_id = required_str(params, "targetRootId")?.trim().to_string();
    let source_root_id = params
        .get("sourceRootId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToOwned::to_owned);
    let source_dir = params
        .get("sourceDir")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(PathBuf::from);
    let delete_source_after_verify = params
        .get("deleteSourceAfterVerify")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let resume_from_checkpoint = params
        .get("resumeFromCheckpoint")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    Ok(MigrationOptions {
        source_root_id,
        source_dir,
        target_root_id,
        delete_source_after_verify,
        resume_from_checkpoint,
    })
}

pub(crate) fn dispatch_download_roots_sync(
    layout: &FreyaLayout,
    method: &str,
    params: &Value,
) -> Result<Value, PtiloError> {
    match method {
        "download.roots.get" => Ok(envelope(snapshot_payload(layout)?)),
        "download.roots.register" => {
            let root_id = required_str(params, "rootId")?.trim().to_string();
            let location = required_str(params, "location")?.trim().to_string();
            let label = params
                .get("label")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .unwrap_or(&root_id)
                .to_string();
            let kind = parse_root_kind(
                params
                    .get("kind")
                    .and_then(Value::as_str)
                    .unwrap_or("fs_path"),
            )?;
            let tree_uri = params
                .get("treeUri")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned);
            let permission_ok = params
                .get("permissionOk")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            let set_active = params
                .get("setActive")
                .and_then(Value::as_bool)
                .unwrap_or(true);
            register_download_root(
                layout,
                RegisterDownloadRootRequest {
                    root_id,
                    label,
                    kind,
                    location,
                    tree_uri,
                    permission_ok,
                },
                set_active,
            )
            .map_err(|e| match e {
                freya_download_core::DownloadStoreError::InvalidArgument(msg) => invalid_arg(msg),
                other => storage_err(other),
            })?;
            Ok(envelope(snapshot_payload(layout)?))
        }
        "download.roots.set_active" => {
            let root_id = required_str(params, "rootId")?.trim();
            set_active_download_root(layout, root_id).map_err(|e| match e {
                freya_download_core::DownloadStoreError::InvalidArgument(msg) => invalid_arg(msg),
                other => storage_err(other),
            })?;
            Ok(envelope(snapshot_payload(layout)?))
        }
        "download.roots.set_delivery_mode" => {
            let mode = parse_delivery_mode(required_str(params, "mode")?)?;
            set_delivery_mode(layout, mode).map_err(storage_err)?;
            Ok(envelope(snapshot_payload(layout)?))
        }
        "download.roots.set_android_unified" => {
            let unified = params
                .get("unified")
                .or_else(|| params.get("enabled"))
                .and_then(Value::as_bool)
                .ok_or_else(|| invalid_arg("missing required boolean field: unified"))?;
            set_android_unified_downloads(layout, unified).map_err(storage_err)?;
            Ok(envelope(snapshot_payload(layout)?))
        }
        "download.roots.update_health" => {
            let root_id = required_str(params, "rootId")?.trim();
            let permission_ok = params
                .get("permissionOk")
                .and_then(Value::as_bool)
                .ok_or_else(|| invalid_arg("missing required boolean field: permissionOk"))?;
            let file_count = params.get("fileCount").and_then(Value::as_u64);
            update_root_health(layout, root_id, permission_ok, file_count).map_err(|e| match e {
                freya_download_core::DownloadStoreError::InvalidArgument(msg) => invalid_arg(msg),
                other => storage_err(other),
            })?;
            Ok(envelope(snapshot_payload(layout)?))
        }
        "download.migration.plan" => {
            let opts = parse_migration_options(params)?;
            let plan = plan_migration(layout, &opts).map_err(|e| match e {
                freya_download_core::DownloadStoreError::InvalidArgument(msg) => invalid_arg(msg),
                other => storage_err(other),
            })?;
            Ok(envelope(json!({ "plan": plan })))
        }
        "download.migration.execute" => {
            let opts = parse_migration_options(params)?;
            let report = execute_migration(layout, &opts).map_err(|e| match e {
                freya_download_core::DownloadStoreError::InvalidArgument(msg) => invalid_arg(msg),
                other => storage_err(other),
            })?;
            Ok(envelope(json!({ "report": report })))
        }
        "download.nomedia.list" => {
            let _ = ensure_protected_nomedia(layout);
            let registry = load_download_roots(layout).map_err(storage_err)?;
            let entries = inspect_nomedia_entries(layout, &registry);
            Ok(envelope(json!({ "entries": entries })))
        }
        "download.nomedia.set" => {
            let path = PathBuf::from(required_str(params, "path")?.trim());
            let hidden = params
                .get("hidden")
                .and_then(Value::as_bool)
                .ok_or_else(|| invalid_arg("missing required boolean field: hidden"))?;
            let force = params
                .get("force")
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let registry = load_download_roots(layout).map_err(storage_err)?;
            let result =
                set_directory_nomedia(layout, &registry, &path, hidden, force).map_err(|e| {
                    match e {
                        freya_download_core::DownloadStoreError::InvalidArgument(msg) => {
                            invalid_arg(msg)
                        }
                        other => storage_err(other),
                    }
                })?;
            Ok(envelope(json!({ "result": result })))
        }
        _ => Err(invalid_arg(format!("unknown download roots method: {method}"))),
    }
}

impl VendorPixivService {
    pub(super) async fn dispatch_download_roots_rpc(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        let method = method.to_string();
        let params = params.clone();
        tokio::task::spawn_blocking(move || {
            let layout = require_layout()?;
            dispatch_download_roots_sync(&layout, &method, &params)
        })
        .await
        .map_err(storage_err)?
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use freya_download_core::{RegisterAssetRequest, SharedMediaKind, register_asset};
    use tempfile::tempdir;

    #[test]
    fn rpc_roundtrips_roots_migration_and_nomedia() {
        let tmp = tempdir().unwrap();
        let layout = FreyaLayout::new(tmp.path().join(".freya"));
        ensure_root_skeleton(&layout).unwrap();

        let visible_dir = tmp.path().join("Downloads/Freya");
        let reg_resp = dispatch_download_roots_sync(
            &layout,
            "download.roots.register",
            &json!({
                "rootId": "visible_main",
                "label": "Downloads/Freya",
                "kind": "fs_path",
                "location": visible_dir.to_string_lossy(),
                "setActive": true,
            }),
        )
        .unwrap();
        assert_eq!(
            reg_resp["data"]["registry"]["roots"][0]["rootId"],
            "visible_main"
        );

        let unified_resp = dispatch_download_roots_sync(
            &layout,
            "download.roots.set_android_unified",
            &json!({ "unified": true }),
        )
        .unwrap();
        assert_eq!(
            unified_resp["data"]["androidMediaStoreTargets"]["image"],
            "Download/Freya/ptilo"
        );

        // Seed legacy download & verify dry-run + execute RPC
        let legacy_file = layout.shared_downloads_dir().join("pixiv/9001/p0.png");
        std::fs::create_dir_all(legacy_file.parent().unwrap()).unwrap();
        std::fs::write(&legacy_file, b"rpc-test-image-data").unwrap();
        register_asset(
            &layout,
            RegisterAssetRequest {
                source: "pixiv",
                work_id: "9001",
                slot: "p0",
                variant: "png",
                kind: SharedMediaKind::Image,
                format: "png",
                path: &legacy_file,
                source_url: None,
            },
        )
        .unwrap();

        let plan_resp = dispatch_download_roots_sync(
            &layout,
            "download.migration.plan",
            &json!({ "targetRootId": "visible_main" }),
        )
        .unwrap();
        assert_eq!(plan_resp["data"]["plan"]["fileCount"], 1);

        let exec_resp = dispatch_download_roots_sync(
            &layout,
            "download.migration.execute",
            &json!({
                "targetRootId": "visible_main",
                "deleteSourceAfterVerify": true,
            }),
        )
        .unwrap();
        assert_eq!(exec_resp["data"]["report"]["completed"], true);
        assert_eq!(exec_resp["data"]["report"]["migratedCount"], 1);
        assert!(!legacy_file.exists());

        // Verify .nomedia list + toggle + rescan signal
        let list_resp =
            dispatch_download_roots_sync(&layout, "download.nomedia.list", &json!({})).unwrap();
        assert!(list_resp["data"]["entries"].as_array().unwrap().len() >= 2);

        let hide_resp = dispatch_download_roots_sync(
            &layout,
            "download.nomedia.set",
            &json!({
                "path": visible_dir.to_string_lossy(),
                "hidden": true,
            }),
        )
        .unwrap();
        assert_eq!(hide_resp["data"]["result"]["needsMediaRescan"], true);

        // Locked internal dir refuses un-hide without force
        assert!(
            dispatch_download_roots_sync(
                &layout,
                "download.nomedia.set",
                &json!({
                    "path": layout.root().to_string_lossy(),
                    "hidden": false,
                }),
            )
            .is_err()
        );
    }
}
