use super::*;
use std::io::Write;
use zip::write::SimpleFileOptions;
use zip::{ZipArchive, ZipWriter};

fn mem_conn() -> Connection {
    let conn = Connection::open_in_memory().expect("in-memory sqlite");
    conn.execute_batch(EXTENDED_TABLES_SQL)
        .expect("init extended schema");
    conn.execute_batch(crate::desktop_storage_ext::DESKTOP_STORAGE_EXT_SQL)
        .expect("init desktop schema");
    conn
}

#[test]
fn sync_config_clamps_interval_tracks_real_board_count_and_honors_export_toggles() {
    let conn = mem_conn();
    try_dispatch_extended(
        &conn,
        "sync.widget_boards.import",
        &json!({ "json": r#"{"widgetBoards":{"me":[1],"discover":[2]}}"# }),
        1000,
    )
    .unwrap();

    let saved = try_dispatch_extended(
        &conn,
        "sync.config.save",
        &json!({
            "intervalMinutes": 5,
            "includeWidgetLayouts": false,
            "includeDownloadsInZip": true
        }),
        2000,
    )
    .unwrap()
    .unwrap();
    assert_eq!(saved["data"]["intervalMinutes"], json!(15));
    assert_eq!(saved["data"]["widgetBoardCount"], json!(2));

    let snap_str = build_cloud_sync_snapshot_json(&conn, 3000).unwrap();
    let snap: Value = serde_json::from_str(&snap_str).unwrap();
    assert!(snap.get("widgetBoards").is_none());

    let zip_path = std::env::temp_dir().join("ptilo-gap-sync-003-test.zip");
    let exp = try_dispatch_extended(
        &conn,
        "sync.export_zip",
        &json!({ "destPath": zip_path.to_string_lossy() }),
        4000,
    )
    .unwrap()
    .unwrap();
    assert_eq!(exp["data"]["widgetBoardCount"], json!(0));
    assert_eq!(exp["data"]["includedWidgetLayouts"], json!(false));
    assert_eq!(exp["data"]["includedDownloads"], json!(true));

    let f = std::fs::File::open(&zip_path).unwrap();
    let mut archive = ZipArchive::new(f).unwrap();
    assert!(archive.by_name("settings.json").is_ok());
    assert!(archive.by_name("widget_boards.json").is_err());
    assert!(archive.by_name("downloads.json").is_ok());
    let _ = std::fs::remove_file(&zip_path);
}

#[test]
fn sync_domain_toggles_gate_snapshot_and_zip_and_transactional_import_rolls_back_bad_zip() {
    let conn = mem_conn();
    conn.execute_batch(crate::source_and_search::SOURCE_AND_SEARCH_TABLES_SQL)
        .unwrap();
    try_dispatch_extended(
        &conn,
        "settings.set",
        &json!({ "key": "appearance.appTheme", "value": "dark" }),
        1000,
    )
    .unwrap();
    try_dispatch_extended(
        &conn,
        "history.add",
        &json!({ "workId": 1001, "title": "Owl" }),
        1000,
    )
    .unwrap();
    try_dispatch_extended(
        &conn,
        "mute.user.add",
        &json!({ "userId": 77, "userName": "Spam" }),
        1000,
    )
    .unwrap();
    save_account_full(
        &conn, 88, "alice", "alice_ac", "", "acc_tok", "ref_tok", true, 9000, 1000,
    )
    .unwrap();

    // Disable history, keep mutes & account enabled
    try_dispatch_extended(
        &conn,
        "sync.config.save",
        &json!({
            "syncIncludeHistory": false,
            "syncIncludeMutes": true,
            "includeAccount": true
        }),
        1500,
    )
    .unwrap();

    let snap: Value =
        serde_json::from_str(&build_cloud_sync_snapshot_json(&conn, 2000).unwrap()).unwrap();
    assert!(snap.get("history").is_none());
    assert!(snap.get("mutes").is_some());
    assert!(snap.get("searchPresets").is_some());

    // Export ZIP & verify domain gating
    let zip_path = std::env::temp_dir().join("ptilo-gap-sync-002-004-test.zip");
    let exp = try_dispatch_extended(
        &conn,
        "sync.export_zip",
        &json!({ "destPath": zip_path.to_string_lossy() }),
        2100,
    )
    .unwrap()
    .unwrap();
    let domains = exp["data"]["includedDomains"].as_array().unwrap();
    assert!(domains.iter().any(|v| v == "mutes"));
    assert!(domains.iter().any(|v| v == "accounts"));
    assert!(!domains.iter().any(|v| v == "history"));

    // Import into fresh DB WITHOUT includeAccount -> account must NOT be restored
    let conn_no_acct = mem_conn();
    conn_no_acct
        .execute_batch(crate::source_and_search::SOURCE_AND_SEARCH_TABLES_SQL)
        .unwrap();
    let imp1 = try_dispatch_extended(
        &conn_no_acct,
        "sync.import_zip",
        &json!({ "sourcePath": zip_path.to_string_lossy() }),
        3000,
    )
    .unwrap()
    .unwrap();
    assert_eq!(imp1["data"]["restoredAccounts"], json!(0));
    assert!(imp1["data"]["restoredMutes"].as_u64().unwrap() >= 1);
    assert_eq!(imp1["data"]["failedCount"], json!(0));

    // Import WITH includeAccount: true -> account IS restored
    let imp2 = try_dispatch_extended(
        &conn_no_acct,
        "sync.import_zip",
        &json!({ "sourcePath": zip_path.to_string_lossy(), "includeAccount": true }),
        3100,
    )
    .unwrap()
    .unwrap();
    assert_eq!(imp2["data"]["restoredAccounts"], json!(1));

    // Bad ZIP with malformed settings.json must fail & leave DB completely untouched
    let bad_zip = std::env::temp_dir().join("ptilo-gap-sync-004-bad.zip");
    {
        let f = std::fs::File::create(&bad_zip).unwrap();
        let mut w = ZipWriter::new(f);
        let opts = SimpleFileOptions::default();
        w.start_file("settings.json", opts).unwrap();
        w.write_all(b"{corrupt json").unwrap();
        w.finish().unwrap();
    }
    let bad_res = try_dispatch_extended(
        &conn_no_acct,
        "sync.import_zip",
        &json!({ "sourcePath": bad_zip.to_string_lossy() }),
        3200,
    );
    assert!(bad_res.is_err());
    let theme = try_dispatch_extended(
        &conn_no_acct,
        "settings.get",
        &json!({ "key": "appearance.appTheme" }),
        3201,
    )
    .unwrap()
    .unwrap();
    assert_eq!(theme["data"]["value"], json!("dark"));

    let _ = std::fs::remove_file(&zip_path);
    let _ = std::fs::remove_file(&bad_zip);
}

#[test]
fn settings_effective_reflects_typed_defaults_and_clamped_updates() {
    let conn = mem_conn();
    let def = try_dispatch_extended(&conn, "settings.effective", &json!({}), 1000)
        .unwrap()
        .unwrap();
    assert_eq!(def["data"]["download"]["maxConcurrentDownloads"], json!(3));
    assert_eq!(
        def["data"]["navigation"]["quickReviewInBubble"],
        json!(true)
    );
    assert_eq!(def["data"]["navigation"]["tagSearchInBubble"], json!(true));

    try_dispatch_extended(
        &conn,
        "settings.set",
        &json!({ "key": "download.maxConcurrentDownloads", "value": "99" }),
        1100,
    )
    .unwrap();
    try_dispatch_extended(
        &conn,
        "settings.set",
        &json!({ "key": "navigation.searchInBubble", "value": "true" }),
        1100,
    )
    .unwrap();
    let updated = try_dispatch_extended(&conn, "settings.effective", &json!({}), 1200)
        .unwrap()
        .unwrap();
    assert_eq!(
        updated["data"]["download"]["maxConcurrentDownloads"],
        json!(16)
    );
    assert_eq!(updated["data"]["navigation"]["searchInBubble"], json!(true));
}

#[test]
fn top_bar_settings_survive_snapshot_round_trip() {
    let conn = mem_conn();
    let layout = json!({
        "version": 1,
        "default": { "showSearchBox": false },
        "pages": {
            "discover": {
                "showSearchBox": true,
                "pageActions": [{ "id": "feed", "placement": "hidden" }]
            },
            "following": { "mergeHeaderRows": false }
        }
    });
    let values = [
        ("navigation.topBarCustomization", layout.to_string()),
        ("navigation.mobileBubblePlacement", "IN_TOP_BAR".to_owned()),
    ];
    for (key, value) in &values {
        try_dispatch_extended(
            &conn,
            "settings.set",
            &json!({ "key": key, "value": value }),
            1000,
        )
        .unwrap()
        .unwrap();
    }
    let exported = try_dispatch_extended(&conn, "settings.export", &json!({}), 1100)
        .unwrap()
        .unwrap();
    let restored = mem_conn();
    try_dispatch_extended(
        &restored,
        "settings.import",
        &json!({ "json": exported["data"]["json"] }),
        1200,
    )
    .unwrap()
    .unwrap();
    for (key, value) in values {
        let actual = try_dispatch_extended(&restored, "settings.get", &json!({ "key": key }), 1300)
            .unwrap()
            .unwrap();
        assert_eq!(actual["data"]["value"], value);
    }
}

#[test]
fn sync_status_reports_pending_changes_against_last_sync_base() {
    let conn = mem_conn();

    let status = try_dispatch_extended(&conn, "sync.status", &json!({}), 1000)
        .unwrap()
        .unwrap();
    assert_eq!(status["data"]["pendingChanges"], json!(0));

    let base = build_cloud_sync_snapshot_json(&conn, 2000).unwrap();
    super::sync_snapshot::save_sync_base_snapshot(&conn, &base, 2000).unwrap();
    let status = try_dispatch_extended(&conn, "sync.status", &json!({}), 2500)
        .unwrap()
        .unwrap();
    assert_eq!(status["data"]["pendingChanges"], json!(0));

    try_dispatch_extended(
        &conn,
        "settings.set",
        &json!({ "key": "navigation.pendingProbe", "value": "1" }),
        3000,
    )
    .unwrap()
    .unwrap();

    let status = try_dispatch_extended(&conn, "sync.status", &json!({}), 3500)
        .unwrap()
        .unwrap();
    assert_eq!(status["data"]["pendingChanges"], json!(1));
}

#[test]
fn sync_status_ignores_prebaseline_legacy_settings_but_counts_newer_settings() {
    let conn = mem_conn();
    try_dispatch_extended(
        &conn,
        "settings.set",
        &json!({ "key": "AIDivideSave", "value": "true" }),
        1000,
    )
    .unwrap()
    .unwrap();

    let mut base: Value =
        serde_json::from_str(&build_cloud_sync_snapshot_json(&conn, 2000).unwrap()).unwrap();
    base["timestamp"] = json!(2000);
    base["settings"]
        .as_object_mut()
        .unwrap()
        .remove("AIDivideSave");
    super::sync_snapshot::save_sync_base_snapshot(&conn, &base.to_string(), 2000).unwrap();

    let status = try_dispatch_extended(&conn, "sync.status", &json!({}), 2500)
        .unwrap()
        .unwrap();
    assert_eq!(status["data"]["pendingChanges"], json!(0));

    try_dispatch_extended(
        &conn,
        "settings.set",
        &json!({ "key": "appApiProxy", "value": "https://proxy.invalid" }),
        3000,
    )
    .unwrap()
    .unwrap();
    let status = try_dispatch_extended(&conn, "sync.status", &json!({}), 3500)
        .unwrap()
        .unwrap();
    assert_eq!(status["data"]["pendingChanges"], json!(1));
}

#[test]
fn sync_status_counts_missing_setting_timestamp_conservatively() {
    let conn = mem_conn();
    let base = build_cloud_sync_snapshot_json(&conn, 2000).unwrap();
    super::sync_snapshot::save_sync_base_snapshot(&conn, &base, 2000).unwrap();

    try_dispatch_extended(
        &conn,
        "settings.set",
        &json!({ "key": "legacy.withoutTimestamp", "value": "1" }),
        0,
    )
    .unwrap()
    .unwrap();
    let status = try_dispatch_extended(&conn, "sync.status", &json!({}), 2500)
        .unwrap()
        .unwrap();
    assert_eq!(status["data"]["pendingChanges"], json!(1));
}

#[test]
fn apply_merged_snapshot_resets_pending_changes_despite_legacy_fields_and_unpruned_keys() {
    let conn = mem_conn();
    // Simulate legacy Shaft camelCase setting present locally before sync
    try_dispatch_extended(
        &conn,
        "settings.set",
        &json!({ "key": "AIDivideSave", "value": "true" }),
        1000,
    )
    .unwrap();
    let captured: Value =
        serde_json::from_str(&build_cloud_sync_snapshot_json(&conn, 1500).unwrap()).unwrap();
    // Merged snapshot omits AIDivideSave and includes legacy CMP settingsJson
    let merged = json!({
        "version": 2,
        "timestamp": 2000,
        "settings": { "appearance.appTheme": "dark" },
        "settingsJson": "{\"AIDivideSave\":true}"
    });
    let report = apply_merged_sync_snapshot_guarded(&conn, Some(&captured), &merged, 2000).unwrap();
    assert!(!report.local_dirty_during_sync);
    let status = try_dispatch_extended(&conn, "sync.status", &json!({}), 2500)
        .unwrap()
        .unwrap();
    assert_eq!(status["data"]["pendingChanges"], json!(0));
}

#[test]
fn browse_history_round_trips_width_and_height() {
    let conn = mem_conn();
    try_dispatch_extended(
        &conn,
        "history.add",
        &json!({
            "workId": 4242,
            "title": "dimensions",
            "width": 1600,
            "height": 900
        }),
        1000,
    )
    .unwrap();
    let list = try_dispatch_extended(&conn, "history.list", &json!({}), 1200)
        .unwrap()
        .unwrap();
    assert_eq!(list["data"][0]["width"], json!(1600));
    assert_eq!(list["data"][0]["height"], json!(900));
}

#[test]
fn browse_history_migration_adds_dimension_columns() {
    let conn = Connection::open_in_memory().unwrap();
    conn.execute_batch(
        "CREATE TABLE ptilo_browse_history (
            workId INTEGER NOT NULL,
            workType TEXT NOT NULL DEFAULT 'illust',
            title TEXT NOT NULL DEFAULT '',
            authorId INTEGER NOT NULL DEFAULT 0,
            authorName TEXT NOT NULL DEFAULT '',
            coverUrl TEXT NOT NULL DEFAULT '',
            pageCount INTEGER NOT NULL DEFAULT 1,
            visitedAt INTEGER NOT NULL,
            PRIMARY KEY(workId, workType)
        );
        INSERT INTO ptilo_browse_history(workId, workType, visitedAt) VALUES (9, 'illust', 1000);",
    )
    .unwrap();
    let list = try_dispatch_extended(&conn, "history.list", &json!({}), 1200)
        .unwrap()
        .unwrap();
    assert_eq!(list["data"][0]["width"], json!(0));
    assert_eq!(list["data"][0]["height"], json!(0));
}

#[test]
fn sync_password_is_bound_to_account_and_not_echoed() {
    let conn = mem_conn();
    let save = |params| try_dispatch_extended(&conn, "sync.config.save", &params, 1);
    let first=save(json!({"provider":"WEBDAV","webDavUsername":"u","webDavUrl":"https://dav.test","webDavPassword":" keep spaces "})).unwrap().unwrap();
    assert_eq!(first["data"]["hasWebDavPassword"], true);
    assert!(!first.to_string().contains("keep spaces"));
    assert!(save(json!({"webDavUrl":"https://other.test"})).is_err());
    assert!(save(json!({"webDavUsername":"other"})).is_err());
    save(json!({"webDavRemotePath":"different","webDavPassword":"","hasWebDavPassword":false}))
        .unwrap();
    assert_eq!(
        load_sync_secrets(&conn).unwrap().webdav_password,
        " keep spaces "
    );
    let cfg = load_sync_config(&conn).unwrap();
    assert_eq!(cfg["webDavUrl"], "https://dav.test");
    assert_eq!(cfg["hasWebDavPassword"], true);
    save(json!({"webDavUsername":"new","webDavPassword":"new pass"})).unwrap();
    assert_eq!(
        load_sync_secrets(&conn).unwrap().webdav_password,
        "new pass"
    );
}
