use super::*;
use crate::local_store::LocalEngine;

    #[test]
    fn groups_delete_preserves_folders_and_folder_delete_cleans_items() {
        let engine = LocalEngine::open(std::path::Path::new(":memory:")).expect("open mem db");
        let grp = engine
            .try_dispatch("curation.groups.upsert", &json!({ "name": "插画精选" }))
            .unwrap()
            .unwrap();
        let group_key = grp["data"]["groupKey"].as_str().unwrap().to_string();

        let f1 = engine
            .try_dispatch(
                "curation.folders.create",
                &json!({ "name": "白面鸮合集", "groupKey": group_key }),
            )
            .unwrap()
            .unwrap();
        let f1_id = f1["data"]["id"].as_str().unwrap().to_string();

        let add = engine
            .try_dispatch(
                "curation.items.batch_add",
                &json!({
                    "folderId": f1_id,
                    "items": [
                        { "sourceId": "pixiv", "workId": "101", "title": "A", "coverUrl": "https://img.test/a.jpg" },
                        { "sourceId": "Danbooru", "workId": 202, "title": "B", "coverUrl": "https://img.test/b.jpg" }
                    ]
                }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(add["data"]["added"], 2);
        assert_eq!(add["data"]["skipped"], 0);

        let del_g = engine
            .try_dispatch("curation.groups.delete", &json!({ "groupKey": group_key }))
            .unwrap()
            .unwrap();
        assert_eq!(del_g["data"]["deleted"], true);
        assert_eq!(del_g["data"]["ungroupedFolders"], 1);

        let list_ungrouped = engine
            .try_dispatch("curation.folders.list", &json!({ "groupKey": "" }))
            .unwrap()
            .unwrap();
        assert_eq!(list_ungrouped["data"].as_array().unwrap().len(), 1);
        assert_eq!(list_ungrouped["data"][0]["itemCount"], 2);
        assert_eq!(
            list_ungrouped["data"][0]["effectiveCoverUrl"],
            "https://img.test/a.jpg"
        );

        let del_f = engine
            .try_dispatch("curation.folders.delete", &json!({ "id": f1_id }))
            .unwrap()
            .unwrap();
        assert_eq!(del_f["data"]["deleted"], true);
        assert_eq!(del_f["data"]["removedItems"], 2);
    }

    #[test]
    fn batch_add_idempotent_move_dedup_reorder_and_memberships() {
        let engine = LocalEngine::open(std::path::Path::new(":memory:")).expect("open mem db");
        let f_a = engine
            .try_dispatch(
                "curation.folders.create",
                &json!({ "id": "fa", "name": "Folder A" }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(f_a["data"]["id"], "fa");
        engine
            .try_dispatch(
                "curation.folders.create",
                &json!({ "id": "fb", "name": "Folder B", "isPinned": true }),
            )
            .unwrap()
            .unwrap();

        let listed = engine
            .try_dispatch("curation.folders.list", &json!({}))
            .unwrap()
            .unwrap();
        assert_eq!(listed["data"][0]["id"], "fb");

        let add1 = engine
            .try_dispatch(
                "curation.items.batch_add",
                &json!({
                    "folderId": "fa",
                    "items": [
                        { "sourceId": "pixiv", "workId": "10", "coverUrl": "https://a/10.jpg" },
                        { "sourceId": "pixiv", "workId": "10", "coverUrl": "https://a/10.jpg" },
                        { "sourceId": "danbooru", "workId": "20", "coverUrl": "https://d/20.jpg" }
                    ]
                }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(add1["data"]["added"], 2);
        assert_eq!(add1["data"]["skipped"], 1);
        assert_eq!(add1["data"]["total"], 2);

        engine
            .try_dispatch(
                "curation.items.batch_add",
                &json!({
                    "folderId": "fb",
                    "items": [{ "sourceId": "pixiv", "workId": "10" }]
                }),
            )
            .unwrap()
            .unwrap();

        let memb = engine
            .try_dispatch(
                "curation.work.memberships",
                &json!({ "sourceId": "pixiv", "workId": "10" }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(memb["data"]["folderIds"].as_array().unwrap().len(), 2);

        let moved = engine
            .try_dispatch(
                "curation.items.move",
                &json!({
                    "fromFolderId": "fa",
                    "toFolderId": "fb",
                    "items": [
                        { "sourceId": "pixiv", "workId": "10" },
                        { "sourceId": "danbooru", "workId": "20" }
                    ]
                }),
            )
            .unwrap()
            .unwrap();
        assert_eq!(moved["data"]["moved"], 1);
        assert_eq!(moved["data"]["deduped"], 1);
        assert_eq!(moved["data"]["toTotal"], 2);

        engine
            .try_dispatch(
                "curation.items.reorder",
                &json!({
                    "folderId": "fb",
                    "items": [
                        { "sourceId": "danbooru", "workId": "20" },
                        { "sourceId": "pixiv", "workId": "10" }
                    ]
                }),
            )
            .unwrap()
            .unwrap();
        let items = engine
            .try_dispatch("curation.items.list", &json!({ "folderId": "fb" }))
            .unwrap()
            .unwrap();
        assert_eq!(items["data"]["items"][0]["workId"], "20");
        assert_eq!(items["data"]["items"][1]["workId"], "10");
    }

    #[test]
    fn cover_fallback_order_and_sync_roundtrip_with_prune() {
        let db1 = LocalEngine::open(std::path::Path::new(":memory:")).expect("db1");
        let empty_sync = db1
            .with_conn(load_curation_folders_sync_value)
            .unwrap();
        assert!(empty_sync.is_none());

        db1.try_dispatch(
            "curation.groups.upsert",
            &json!({ "groupKey": "g1", "name": "G1" }),
        )
        .unwrap()
        .unwrap();
        db1.try_dispatch(
            "curation.folders.create",
            &json!({
                "id": "fc",
                "name": "Cover Test",
                "groupKey": "g1",
                "coverUrl": "https://explicit.test/cover.jpg"
            }),
        )
        .unwrap()
        .unwrap();
        db1.try_dispatch(
            "curation.items.batch_add",
            &json!({
                "folderId": "fc",
                "items": [{ "sourceId": "pixiv", "workId": "99", "coverUrl": "https://item.test/99.jpg" }]
            }),
        )
        .unwrap()
        .unwrap();

        let got1 = db1
            .try_dispatch("curation.folders.get", &json!({ "id": "fc" }))
            .unwrap()
            .unwrap();
        assert_eq!(
            got1["data"]["folder"]["effectiveCoverUrl"],
            "https://explicit.test/cover.jpg"
        );

        db1.try_dispatch(
            "curation.folders.update",
            &json!({ "id": "fc", "coverLocalPath": "/tmp/custom.png" }),
        )
        .unwrap()
        .unwrap();
        let got2 = db1
            .try_dispatch("curation.folders.get", &json!({ "id": "fc" }))
            .unwrap()
            .unwrap();
        assert_eq!(got2["data"]["folder"]["coverLocalPath"], "/tmp/custom.png");
        assert!(got2["data"]["folder"]["effectiveCoverUrl"].is_null());

        let snapshot = db1
            .with_conn(load_curation_folders_sync_value)
            .unwrap()
            .expect("snapshot present");
        let env = crate::ptilo_compat_sync::build_cmp_sync_envelope_value(
            &json!({ "curationFolders": snapshot }),
            None,
            1000,
        );
        assert!(env.get("curationFolders").is_some());

        let db2 = LocalEngine::open(std::path::Path::new(":memory:")).expect("db2");
        db2.with_conn(|conn| restore_curation_folders_sync(conn, &snapshot, 1000))
            .unwrap();
        let restored = db2
            .try_dispatch("curation.folders.get", &json!({ "id": "fc" }))
            .unwrap()
            .unwrap();
        assert_eq!(restored["data"]["items"].as_array().unwrap().len(), 1);

        db2.with_conn(|conn| {
            prune_synced_curation_folders(conn, &json!({ "groups": [], "folders": [], "items": [] }))
        })
        .unwrap();
        let after_prune = db2
            .with_conn(load_curation_folders_sync_value)
            .unwrap();
        assert!(after_prune.is_none());
    }
