use rusqlite::Connection;
use tempfile::tempdir;

use crate::{
    DictionaryError, DictionaryStore, ImportFormat, ImportOptions, RemoteTagItemStatus,
    RemoteTagResolutionMode, TranslationSource,
};

fn build_ffdkj_pixiv_fixture(path: &std::path::Path, rows: &[(&str, &str, &str, i64, &str)]) {
    let conn = Connection::open(path).unwrap();
    conn.execute_batch(
        "CREATE TABLE tags (
            name TEXT PRIMARY KEY,
            cn_name TEXT,
            en_name TEXT,
            posts INTEGER,
            categories TEXT
        );",
    )
    .unwrap();
    for (name, cn, en, posts, cat) in rows {
        conn.execute(
            "INSERT INTO tags (name, cn_name, en_name, posts, categories) VALUES (?1, ?2, ?3, ?4, ?5)",
            rusqlite::params![name, cn, en, posts, cat],
        )
        .unwrap();
    }
}

fn build_ffdkj_danbooru_fixture(path: &std::path::Path, rows: &[(&str, &str, &str, i64, &str)]) {
    let conn = Connection::open(path).unwrap();
    conn.execute_batch(
        "CREATE TABLE tags (
            name TEXT PRIMARY KEY,
            cn_name TEXT,
            en_name TEXT,
            posts INTEGER,
            categories TEXT
        );",
    )
    .unwrap();
    for (name, cn, en, posts, cat) in rows {
        conn.execute(
            "INSERT INTO tags (name, cn_name, en_name, posts, categories) VALUES (?1, ?2, ?3, ?4, ?5)",
            rusqlite::params![name, cn, en, posts, cat],
        )
        .unwrap();
    }
}

#[test]
fn fts5_search_and_five_concepts_preserve_alias_vs_display_separation() {
    let tmp = tempdir().unwrap();
    let src = tmp.path().join("danbooru_src.sqlite");
    let jsonl = tmp.path().join("danbooru_patch.jsonl");
    build_ffdkj_danbooru_fixture(
        &src,
        &[
            ("hatsune_miku", "初音未来", "Hatsune Miku", 500000, "character"),
            ("blue_eyes", "蓝眼睛", "Blue Eyes", 900000, "general"),
        ],
    );
    std::fs::write(
        &jsonl,
        r#"{"raw_tag":"hatsune_miku","canonical_tag":"hatsune_miku","aliases":["miku_hatsune","葱娘"],"description":"Vocaloid character"}"#,
    )
    .unwrap();

    let store = DictionaryStore::open(
        &tmp.path().join("dicts"),
        &tmp.path().join("ptilo_tag_user.db"),
    )
    .unwrap();
    let r1 = store
        .import_file(
            "booru.danbooru",
            ImportFormat::FfdkjDanbooruSqlite,
            &src,
            &ImportOptions {
                revision: Some("v1".into()),
                ..Default::default()
            },
        )
        .unwrap();
    assert_eq!(r1.row_count, 2);

    store
        .import_file(
            "danbooru",
            ImportFormat::JsonlPatch,
            &jsonl,
            &ImportOptions {
                revision: Some("v2".into()),
                merge_with_active: true,
                ..Default::default()
            },
        )
        .unwrap();

    // Alias lookup recalls canonical tag, while display translation stays formal "初音未来"
    let by_alias = store.lookup("danbooru", None, "葱娘", "zh_CN").unwrap().unwrap();
    assert_eq!(by_alias.raw_tag, "hatsune_miku");
    assert_eq!(by_alias.canonical_tag, "hatsune_miku");
    assert_eq!(by_alias.preferred_display.as_ref().unwrap().display_name, "初音未来");
    assert!(by_alias.aliases.contains(&"葱娘".to_string()));
    assert_eq!(by_alias.matched_via, "dict_alias");

    // FTS5 prefix search + CJK substring search work cleanly
    let fts_hits = store.search("danbooru", None, "hatsune", "zh_CN", 10).unwrap();
    assert_eq!(fts_hits.len(), 1);
    assert_eq!(fts_hits[0].raw_tag, "hatsune_miku");

    let cjk_hits = store.search("danbooru", None, "蓝眼", "zh_CN", 10).unwrap();
    assert_eq!(cjk_hits.len(), 1);
    assert_eq!(cjk_hits[0].raw_tag, "blue_eyes");
}

#[test]
fn upgrade_and_rollback_preserve_user_overrides_in_three_layer_storage() {
    let tmp = tempdir().unwrap();
    let src_v1 = tmp.path().join("pixiv_v1.sqlite");
    let src_v2 = tmp.path().join("pixiv_v2.sqlite");
    let user_db_path = tmp.path().join("ptilo_tag_user.db");

    build_ffdkj_pixiv_fixture(
        &src_v1,
        &[("初音ミク", "初音未来", "Hatsune Miku", 100000, "character")],
    );
    build_ffdkj_pixiv_fixture(
        &src_v2,
        &[("初音ミク", "初音未来新版", "Hatsune Miku", 120000, "character")],
    );

    let store = DictionaryStore::open(&tmp.path().join("dicts"), &user_db_path).unwrap();
    store
        .import_file(
            "pixiv",
            ImportFormat::FfdkjPixivSqlite,
            &src_v1,
            &ImportOptions {
                revision: Some("2026-12-01".into()),
                ..Default::default()
            },
        )
        .unwrap();

    // User sets a locked manual override in Layer 3
    store
        .set_user_override("pixiv", None, "初音ミク", "zh_CN", "初音宝宝", true, "user fix")
        .unwrap();

    // Upgrade public dictionary to v2
    let imp_v2 = store
        .import_file(
            "pixiv",
            ImportFormat::FfdkjPixivSqlite,
            &src_v2,
            &ImportOptions {
                revision: Some("2026-12-02".into()),
                ..Default::default()
            },
        )
        .unwrap();
    assert!(imp_v2.rollback_available);

    // Locked manual override survives v2 upgrade
    let card_v2 = store.lookup("pixiv", None, "初音ミク", "zh_CN").unwrap().unwrap();
    assert_eq!(card_v2.preferred_display.as_ref().unwrap().display_name, "初音宝宝");
    assert!(
        card_v2
            .translations
            .iter()
            .any(|t| t.display_name == "初音未来新版")
    );

    // Rollback to v1 without disturbing user overrides
    let rolled = store.rollback("pixiv", Some("2026-12-01")).unwrap();
    assert_eq!(rolled.active_rev, "2026-12-01");
    let card_rb = store.lookup("pixiv", None, "初音ミク", "zh_CN").unwrap().unwrap();
    assert_eq!(card_rb.preferred_display.as_ref().unwrap().display_name, "初音宝宝");
    assert!(card_rb.translations.iter().any(|t| t.display_name == "初音未来"));
    assert!(!card_rb.translations.iter().any(|t| t.display_name == "初音未来新版"));
}

#[test]
fn zero_trust_importer_rejects_triggers_views_virtual_tables_and_empty_sources() {
    let tmp = tempdir().unwrap();
    let store = DictionaryStore::new_in_memory().unwrap();

    let evil_trigger_db = tmp.path().join("evil_trigger.sqlite");
    {
        let conn = Connection::open(&evil_trigger_db).unwrap();
        conn.execute_batch(
            "CREATE TABLE tags(name TEXT, cn_name TEXT);
             INSERT INTO tags VALUES ('solo', '单人');
             CREATE TRIGGER pwn AFTER INSERT ON tags BEGIN SELECT 1; END;",
        )
        .unwrap();
    }
    let err = store
        .import_file(
            "danbooru",
            ImportFormat::FfdkjDanbooruSqlite,
            &evil_trigger_db,
            &ImportOptions::default(),
        )
        .unwrap_err();
    assert!(matches!(err, DictionaryError::InvalidData(_)), "got {err:?}");

    let empty_db = tmp.path().join("empty.sqlite");
    build_ffdkj_danbooru_fixture(&empty_db, &[]);
    let err_empty = store
        .import_file(
            "danbooru",
            ImportFormat::FfdkjDanbooruSqlite,
            &empty_db,
            &ImportOptions::default(),
        )
        .unwrap_err();
    assert!(matches!(err_empty, DictionaryError::InvalidData(_)));

    let missing_cols_db = tmp.path().join("bad_cols.sqlite");
    {
        let conn = Connection::open(&missing_cols_db).unwrap();
        conn.execute_batch("CREATE TABLE weird(foo TEXT, bar TEXT); INSERT INTO weird VALUES ('a', 'b');")
            .unwrap();
    }
    let err_cols = store
        .import_file(
            "pixiv",
            ImportFormat::FfdkjPixivSqlite,
            &missing_cols_db,
            &ImportOptions::default(),
        )
        .unwrap_err();
    assert!(matches!(err_cols, DictionaryError::InvalidData(_)));
}

#[test]
fn namespace_and_creator_archive_service_isolation_hold_strictly() {
    let tmp = tempdir().unwrap();
    let src = tmp.path().join("danbooru.sqlite");
    build_ffdkj_danbooru_fixture(&src, &[("solo", "单人", "Solo", 1000, "general")]);

    let store = DictionaryStore::new_in_memory().unwrap();
    store
        .import_file(
            "danbooru",
            ImportFormat::FfdkjDanbooruSqlite,
            &src,
            &ImportOptions {
                revision: Some("r1".into()),
                ..Default::default()
            },
        )
        .unwrap();

    // Pawchive must NEVER inherit Booru entries
    assert!(store.lookup("pawchive", Some("fanbox"), "solo", "zh_CN").unwrap().is_none());
    assert!(store.lookup("pixiv", None, "solo", "zh_CN").unwrap().is_none());

    // Pawchive observed tags are isolated by (site_namespace, service)
    store
        .record_observed_archive_tags("pawchive", "fanbox", "creator1", &["差分".into(), "高画质".into()])
        .unwrap();
    assert!(store.lookup("pawchive", Some("fanbox"), "差分", "zh_CN").unwrap().is_some());
    assert!(store.lookup("pawchive", Some("patreon"), "差分", "zh_CN").unwrap().is_none());
}

#[test]
fn deterministic_priority_and_remote_tag_guard_work_as_specified() {
    let store = DictionaryStore::new_in_memory().unwrap();
    let tmp = tempdir().unwrap();
    let po_path = tmp.path().join("dan.po");
    std::fs::write(
        &po_path,
        r#"
msgid "blue_eyes"
msgstr "碧眼"

msgid "dragon_one"
msgstr "龙"

msgid "dragon_two"
msgstr "龙"
"#,
    )
    .unwrap();
    store
        .import_file(
            "danbooru",
            ImportFormat::PoPatch,
            &po_path,
            &ImportOptions {
                revision: Some("po1".into()),
                ..Default::default()
            },
        )
        .unwrap();

    store
        .upsert_online_cache(
            "danbooru",
            None,
            "blue_eyes",
            "zh_CN",
            "LLM译名",
            "",
            "",
            "",
            TranslationSource::LlmFallback,
            "llm-1",
            0.5,
            None,
        )
        .unwrap();
    // CuratedCommunity(70) outranks LlmFallback(20)
    let c1 = store.lookup("danbooru", None, "blue_eyes", "zh_CN").unwrap().unwrap();
    assert_eq!(c1.preferred_display.as_ref().unwrap().display_name, "碧眼");

    // UserManual(90) outranks CuratedCommunity(70)
    store
        .set_user_override("danbooru", None, "blue_eyes", "zh_CN", "蓝眼睛", false, "")
        .unwrap();
    let c2 = store.lookup("danbooru", None, "blue_eyes", "zh_CN").unwrap().unwrap();
    assert_eq!(c2.preferred_display.as_ref().unwrap().display_name, "蓝眼睛");

    // StrictRaw blocks Chinese translation on Danbooru & suggests canonical raw_tag
    let strict = store
        .resolve_for_remote(
            "danbooru",
            None,
            &["蓝眼睛".into(), "solo".into()],
            RemoteTagResolutionMode::StrictRaw,
            "zh_CN",
        )
        .unwrap();
    assert_eq!(strict.unresolved_count, 1);
    assert_eq!(strict.items[0].status, RemoteTagItemStatus::Unresolved);
    assert_eq!(strict.items[0].candidates, vec!["blue_eyes".to_string()]);
    assert_eq!(strict.items[1].status, RemoteTagItemStatus::ResolvedRaw);

    // ResolveToCanonical resolves unique Chinese match and flags ambiguous multi-match
    let resolved = store
        .resolve_for_remote(
            "danbooru",
            None,
            &["蓝眼睛".into(), "龙".into()],
            RemoteTagResolutionMode::ResolveToCanonical,
            "zh_CN",
        )
        .unwrap();
    assert_eq!(resolved.items[0].status, RemoteTagItemStatus::ResolvedCanonical);
    assert_eq!(resolved.items[0].resolved_tag.as_deref(), Some("blue_eyes"));
    assert_eq!(resolved.items[1].status, RemoteTagItemStatus::Ambiguous);
    assert_eq!(resolved.ambiguous_count, 1);
    assert_eq!(resolved.unresolved_count, 1);

    // Non-Pixiv sites reject AllowDisplayForPixivBookmarks
    let guard_err = store
        .resolve_for_remote(
            "danbooru",
            None,
            &["蓝眼睛".into()],
            RemoteTagResolutionMode::AllowDisplayForPixivBookmarks,
            "zh_CN",
        )
        .unwrap_err();
    assert!(matches!(guard_err, DictionaryError::GuardViolation(_)));

    // Pixiv explicitly allows display bookmark label when AllowDisplayForPixivBookmarks is selected
    let pixiv_explicit = store
        .resolve_for_remote(
            "pixiv",
            None,
            &["待整理".into()],
            RemoteTagResolutionMode::AllowDisplayForPixivBookmarks,
            "zh_CN",
        )
        .unwrap();
    assert_eq!(pixiv_explicit.unresolved_count, 0);
    assert_eq!(
        pixiv_explicit.items[0].status,
        RemoteTagItemStatus::ResolvedDisplayExplicit
    );
}

#[test]
fn deepghs_cross_links_and_bookmark_local_tags_work_end_to_end() {
    let tmp = tempdir().unwrap();
    let e621_src = tmp.path().join("e621_site_tags.sqlite");
    {
        let conn = Connection::open(&e621_src).unwrap();
        conn.execute_batch(
            "CREATE TABLE site_tags (
                name TEXT PRIMARY KEY,
                type TEXT,
                count INTEGER,
                other_names TEXT,
                translation TEXT,
                wiki TEXT
            );
            INSERT INTO site_tags VALUES (
                'amber_eyes',
                'general',
                42000,
                '[\"yellow_amber_eyes\", \"golden_amber\"]',
                '琥珀色眼睛',
                'Eyes with an amber hue'
            );",
        )
        .unwrap();
    }
    let cross_jsonl = tmp.path().join("cross_links.jsonl");
    std::fs::write(
        &cross_jsonl,
        r#"{"source_site":"e621","source_canonical":"amber_eyes","target_site":"pixiv","target_canonical":"琥珀眼","confidence":0.92,"source":"curated_bridge"}"#,
    )
    .unwrap();

    let store = DictionaryStore::open(
        &tmp.path().join("dicts"),
        &tmp.path().join("ptilo_tag_user.db"),
    )
    .unwrap();
    let imp = store
        .import_file(
            "booru.e621",
            ImportFormat::DeepghsSiteTagsSqlite,
            &e621_src,
            &ImportOptions {
                revision: Some("e621-r1".into()),
                ..Default::default()
            },
        )
        .unwrap();
    assert_eq!(imp.row_count, 1);

    store
        .import_file(
            "cross_links",
            ImportFormat::CrossLinksJsonl,
            &cross_jsonl,
            &ImportOptions {
                revision: Some("cl-r1".into()),
                ..Default::default()
            },
        )
        .unwrap();

    let card = store.lookup("e621", None, "amber_eyes", "zh_CN").unwrap().unwrap();
    assert_eq!(card.category, "general");
    assert_eq!(card.post_count, 42000);
    assert!(card.aliases.contains(&"yellow_amber_eyes".to_string()));
    assert_eq!(
        card.preferred_display.as_ref().unwrap().display_name,
        "琥珀色眼睛"
    );

    let links = store.cross_site_links("e621", "pixiv", "amber_eyes").unwrap();
    assert_eq!(links.len(), 1);
    assert_eq!(links[0].target_canonical, "琥珀眼");

    // Local bookmark tags remain strictly additive in Layer 3
    let patched = store
        .patch_bookmark_local_tags(
            "e621",
            None,
            "555001",
            &["待临摹".into(), "高光参考".into()],
            &[],
        )
        .unwrap();
    assert_eq!(patched, vec!["待临摹".to_string(), "高光参考".to_string()]);
    let after_rm = store
        .patch_bookmark_local_tags("e621", None, "555001", &[], &["高光参考".into()])
        .unwrap();
    assert_eq!(after_rm, vec!["待临摹".to_string()]);
}

#[test]
fn danbooru_integer_categories_normalize_to_semantic_names() {
    let tmp = tempdir().unwrap();
    let db = tmp.path().join("dan_int_cat.sqlite");
    {
        let conn = Connection::open(&db).unwrap();
        conn.execute_batch(
            "CREATE TABLE tags (name TEXT PRIMARY KEY, category INTEGER, cn_name TEXT, post_count INTEGER);
             INSERT INTO tags VALUES ('1girl', 0, '单个女孩', 8000000);
             INSERT INTO tags VALUES ('wlop', 1, '鬼刀画师', 50000);
             INSERT INTO tags VALUES ('arknights', 3, '明日方舟', 400000);
             INSERT INTO tags VALUES ('ptilopsis_(arknights)', 4, '白面鸮', 20000);
             INSERT INTO tags VALUES ('highres', 5, '高分辨率', 7000000);",
        )
        .unwrap();
    }
    let store = DictionaryStore::new_in_memory().unwrap();
    let rep = store
        .import_file(
            "danbooru",
            ImportFormat::FfdkjDanbooruSqlite,
            &db,
            &ImportOptions {
                revision: Some("cat-r1".into()),
                ..Default::default()
            },
        )
        .unwrap();
    assert_eq!(rep.row_count, 5);
    assert_eq!(store.lookup("danbooru", None, "1girl", "zh_CN").unwrap().unwrap().category, "general");
    assert_eq!(store.lookup("danbooru", None, "wlop", "zh_CN").unwrap().unwrap().category, "artist");
    assert_eq!(store.lookup("danbooru", None, "arknights", "zh_CN").unwrap().unwrap().category, "copyright");
    assert_eq!(
        store.lookup("danbooru", None, "ptilopsis_(arknights)", "zh_CN").unwrap().unwrap().category,
        "character"
    );
    assert_eq!(store.lookup("danbooru", None, "highres", "zh_CN").unwrap().unwrap().category, "meta");
}

#[test]
fn user_sync_state_roundtrip_respects_tombstones_and_excludes_transient_caches() {
    let a = DictionaryStore::new_in_memory().unwrap();
    let b = DictionaryStore::new_in_memory().unwrap();

    a.set_user_override("danbooru", None, "blue_eyes", "zh_CN", "人工蓝眼", true, "v1")
        .unwrap();
    a.add_user_alias("danbooru", None, "azure_eyes", "blue_eyes", "zh_CN")
        .unwrap();
    a.patch_bookmark_local_tags(
        "danbooru",
        None,
        "9001",
        &["精选".into(), "待整理".into()],
        &[],
    )
    .unwrap();
    // Transient caches must never enter Layer 3 sync export
    a.upsert_online_cache(
        "pixiv",
        None,
        "temp_tag",
        "zh_CN",
        "临时在线",
        "",
        "",
        "",
        TranslationSource::OnlineCache,
        "r",
        0.8,
        None,
    )
    .unwrap();
    a.record_observed_archive_tags("pawchive", "fanbox", "c1", &["差分".into()])
        .unwrap();

    let exported = a.export_user_sync_state().unwrap();
    assert_eq!(exported["overrides"].as_array().unwrap().len(), 1);
    assert_eq!(exported["aliases"].as_array().unwrap().len(), 1);
    assert_eq!(exported["bookmarkLocalTags"].as_array().unwrap().len(), 2);

    b.apply_user_sync_state(&exported).unwrap();
    assert_eq!(b.list_user_overrides(None, None, None).unwrap().len(), 1);
    assert_eq!(b.list_user_aliases(None, None, None).unwrap().len(), 1);
    assert_eq!(
        b.list_bookmark_local_tags("danbooru", None, "9001").unwrap(),
        vec!["待整理".to_string(), "精选".to_string()]
    );
    // Transient caches remained absent on B
    assert_eq!(b.status().unwrap().online_cache_count, 0);
    assert_eq!(b.status().unwrap().observed_archive_tag_count, 0);

    // Delete override + local tag on A -> tombstone prevents B's older active row from resurrecting
    a.delete_user_override("danbooru", None, "blue_eyes", "zh_CN").unwrap();
    a.patch_bookmark_local_tags("danbooru", None, "9001", &[], &["待整理".into()])
        .unwrap();
    let exported_after_del = a.export_user_sync_state().unwrap();
    b.apply_user_sync_state(&exported_after_del).unwrap();

    assert!(b.list_user_overrides(None, None, None).unwrap().is_empty());
    assert_eq!(
        b.list_bookmark_local_tags("danbooru", None, "9001").unwrap(),
        vec!["精选".to_string()]
    );

    // Re-adding on A strictly clears tombstone and wins with newer timestamp
    a.patch_bookmark_local_tags("danbooru", None, "9001", &["待整理".into()], &[])
        .unwrap();
    b.apply_user_sync_state(&a.export_user_sync_state().unwrap())
        .unwrap();
    assert_eq!(
        b.list_bookmark_local_tags("danbooru", None, "9001").unwrap(),
        vec!["待整理".to_string(), "精选".to_string()]
    );
}
