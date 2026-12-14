use super::*;
use venire_state_core::{ArtistWorkspaceTab, DownloadStatus};

#[tokio::test]
async fn cold_start_hydrates_all_domains_from_sqlite_after_runtime_drop() {
    let dir = std::env::temp_dir().join(format!(
        "ptilo_state_cold_start_{}_{}",
        std::process::id(),
        unix_now_ms()
    ));
    std::fs::create_dir_all(&dir).expect("create temp dir");
    let db_path = dir.join("ptilo_cold_start.db");

    {
        let svc_a =
            Arc::new(VendorPixivService::with_db_path(&db_path).expect("open db for runtime A"));
        let now = unix_now_ms();
        svc_a
            .local
            .with_conn(|conn| {
                conn.execute(
                    "INSERT INTO ptilo_accounts \
                     (userId, userName, userAccount, isActive, source, updatedAt) \
                     VALUES (42, 'Tester42', 'tester42', 1, 'pixiv', ?1);",
                    params![now],
                )
                .map_err(sql_err)?;
                Ok(())
            })
            .expect("seed active account");

        let runtime_a = VenireStateRuntime::new(
            Arc::new(SqliteHostEffectHandler::with_service(svc_a.clone())),
            RuntimeConfig::default(),
        );
        hydrate_runtime_from_service(&svc_a, &runtime_a);

        // LibraryGuard: keeps, bookmarks, and mute rules persisted purely via Crux HostOperation
        runtime_a
            .dispatch(VenireEvent::LibraryGuard(LibraryGuardEvent::SetKept {
                key: "pixiv:101".to_string(),
                kept: true,
            }))
            .expect("set kept");
        runtime_a
            .dispatch(VenireEvent::LibraryGuard(
                LibraryGuardEvent::SetBookmarked {
                    artwork_id: "202".to_string(),
                    bookmarked: true,
                },
            ))
            .expect("set pixiv bookmark");
        runtime_a
            .dispatch(VenireEvent::LibraryGuard(
                LibraryGuardEvent::SetBookmarked {
                    artwork_id: "danbooru:999".to_string(),
                    bookmarked: true,
                },
            ))
            .expect("set external bookmark");
        runtime_a
            .dispatch(VenireEvent::LibraryGuard(LibraryGuardEvent::AddMutedTag {
                tag: "Gore".to_string(),
            }))
            .expect("add muted tag");
        runtime_a
            .dispatch(VenireEvent::LibraryGuard(
                LibraryGuardEvent::AddMutedPixivUser {
                    user_id: "9001".to_string(),
                },
            ))
            .expect("add muted pixiv user");
        runtime_a
            .dispatch(VenireEvent::LibraryGuard(
                LibraryGuardEvent::AddMutedPixivWork {
                    work_id: "8001".to_string(),
                },
            ))
            .expect("add muted pixiv work");
        runtime_a
            .dispatch(VenireEvent::LibraryGuard(
                LibraryGuardEvent::AddMutedExternalWork {
                    source: "danbooru".to_string(),
                    work_id: "7788".to_string(),
                },
            ))
            .expect("add muted external work");

        // Downloads: pause, fail, complete + clear_finished
        runtime_a
            .dispatch(VenireEvent::Download(DownloadEvent::Enqueue {
                task_id: "danbooru:555".to_string(),
                source: "https://example.invalid/555.png".to_string(),
                title: "Artwork 555".to_string(),
                target_path: "/tmp/555.png".to_string(),
            }))
            .expect("enqueue paused task");
        runtime_a
            .dispatch(VenireEvent::Download(DownloadEvent::Pause {
                task_id: "danbooru:555".to_string(),
            }))
            .expect("pause task");
        runtime_a
            .dispatch(VenireEvent::Download(DownloadEvent::Enqueue {
                task_id: "danbooru:556".to_string(),
                source: "https://example.invalid/556.png".to_string(),
                title: "Artwork 556".to_string(),
                target_path: "/tmp/556.png".to_string(),
            }))
            .expect("enqueue failed task");
        runtime_a
            .dispatch(VenireEvent::Download(DownloadEvent::Fail {
                task_id: "danbooru:556".to_string(),
                error: "timeout".to_string(),
            }))
            .expect("fail task");
        runtime_a
            .dispatch(VenireEvent::Download(DownloadEvent::Enqueue {
                task_id: "danbooru:557".to_string(),
                source: "https://example.invalid/557.png".to_string(),
                title: "Artwork 557".to_string(),
                target_path: "/tmp/557.png".to_string(),
            }))
            .expect("enqueue completed task");
        runtime_a
            .dispatch(VenireEvent::Download(DownloadEvent::MarkRunning {
                task_id: "danbooru:557".to_string(),
            }))
            .expect("mark running");
        runtime_a
            .dispatch(VenireEvent::Download(DownloadEvent::Complete {
                task_id: "danbooru:557".to_string(),
                bytes_downloaded: Some(2048),
            }))
            .expect("complete task");
        runtime_a
            .dispatch(VenireEvent::Download(DownloadEvent::ClearFinished))
            .expect("clear finished downloads");

        // Novel progress & artist follow
        runtime_a
            .dispatch(VenireEvent::NovelProgress(
                NovelProgressEvent::UpdateProgress {
                    novel_id: "novel:777".to_string(),
                    chapter_index: 2,
                    char_offset: 450,
                    total_chars: Some(1000),
                    progress: 0.45,
                },
            ))
            .expect("update novel progress");
        runtime_a
            .dispatch(VenireEvent::ArtistWorkspace(
                ArtistWorkspaceEvent::SetFollow {
                    source_id: "pixiv".to_string(),
                    artist_id: "artist:888".to_string(),
                    following: true,
                },
            ))
            .expect("set artist follow");

        tokio::time::sleep(std::time::Duration::from_millis(80)).await;
    }

    // Cold start: brand new service + runtime reading from the same SQLite DB.
    let svc_b =
        Arc::new(VendorPixivService::with_db_path(&db_path).expect("reopen db for runtime B"));
    let runtime_b = VenireStateRuntime::new(
        Arc::new(SqliteHostEffectHandler::with_service(svc_b.clone())),
        RuntimeConfig::default(),
    );
    hydrate_runtime_from_service(&svc_b, &runtime_b);

    let view = runtime_b.view().data;
    assert_eq!(
        view.account_sync.active_account_id.as_deref(),
        Some("pixiv:42")
    );
    assert!(
        view.library_guard
            .kept_keys
            .contains(&"pixiv:101".to_string())
    );
    assert!(
        view.library_guard
            .bookmarked_ids
            .contains(&"202".to_string())
    );
    assert!(
        view.library_guard
            .bookmarked_ids
            .contains(&"danbooru:999".to_string())
    );
    assert!(view.library_guard.muted_tags.contains(&"gore".to_string()));
    assert!(
        view.library_guard
            .muted_pixiv_user_ids
            .contains(&"9001".to_string())
    );
    assert!(
        view.library_guard
            .muted_pixiv_work_ids
            .contains(&"8001".to_string())
    );
    assert!(
        view.library_guard
            .muted_external_keys
            .contains(&"danbooru:7788".to_string())
    );

    let dl_paused = view
        .downloads
        .tasks
        .iter()
        .find(|t| t.task_id == "danbooru:555")
        .expect("restored paused download task");
    assert_eq!(dl_paused.status, DownloadStatus::Paused);

    let dl_failed = view
        .downloads
        .tasks
        .iter()
        .find(|t| t.task_id == "danbooru:556")
        .expect("restored failed download task");
    assert_eq!(dl_failed.status, DownloadStatus::Failed);
    assert_eq!(dl_failed.error.as_deref(), Some("timeout"));

    assert!(
        view.downloads
            .tasks
            .iter()
            .all(|t| t.task_id != "danbooru:557"),
        "cleared finished task must not reappear after cold start"
    );

    let novel = view
        .novel_progress
        .entries
        .iter()
        .find(|n| n.novel_id == "novel:777")
        .expect("restored novel progress");
    assert_eq!(novel.chapter_index, 2);
    assert_eq!(novel.char_offset, 450);
    assert!((novel.progress - 0.45).abs() < 0.01);

    assert!(
        view.artist_workspace
            .followed_artist_keys
            .contains(&"pixiv:artist:888".to_string())
    );
    let _ = ArtistWorkspaceTab::Illusts;

    let _ = std::fs::remove_dir_all(&dir);
}

#[test]
fn dart_state_store_payloads_match_rust_event_schema() {
    let register: VenireEvent = serde_json::from_value(json!({
        "domain": "account_sync",
        "payload": {
            "type": "register_account",
            "profile": {
                "account_id": "pixiv:29371886",
                "display_name": "canwang",
                "provider": "pixiv"
            },
            "activate": true
        }
    }))
    .expect("Dart upsertAccount payload must deserialize");
    assert!(matches!(register, VenireEvent::AccountSync(_)));

    let hydrate: VenireEvent = serde_json::from_value(json!({
        "domain": "library_guard",
        "payload": {
            "type": "hydrate_account_library",
            "account_id": "pixiv:29371886",
            "state": {
                "kept_keys": ["pixiv:127948300"],
                "bookmarked_ids": ["150408603"],
                "muted_tags": [],
                "muted_pixiv_user_ids": [],
                "muted_pixiv_work_ids": [],
                "muted_external_keys": []
            }
        }
    }))
    .expect("Dart hydrateAccountLibrary payload must deserialize");
    match hydrate {
        VenireEvent::LibraryGuard(LibraryGuardEvent::HydrateAccountLibrary { state, .. }) => {
            assert!(state.bookmarked_ids.contains("150408603"));
        }
        _ => panic!("unexpected event"),
    }
}
