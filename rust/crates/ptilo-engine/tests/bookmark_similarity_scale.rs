//! Opt-in benchmark. All images and records live in a throwaway database.
use base64::{Engine, engine::general_purpose::STANDARD};
use image::{ImageFormat, RgbImage};
use ptilo_engine::LocalEngine;
use rusqlite::Connection;
use serde_json::{Value, json};
use std::{io::Cursor, time::Instant};

fn sample(seed: u64) -> String {
    let mut state = seed + 1;
    let mut pixels = [0u8; 24 * 24 * 3];
    for x in &mut pixels {
        state = state.wrapping_mul(6364136223846793005).wrapping_add(1);
        *x = (state >> 48) as u8;
    }
    let image = RgbImage::from_fn(96, 96, |x, y| {
        let i = ((y / 4 * 24 + x / 4) * 3) as usize;
        image::Rgb([pixels[i], pixels[i + 1], pixels[i + 2]])
    });
    let mut buf = Cursor::new(vec![]);
    image.write_to(&mut buf, ImageFormat::Png).unwrap();
    STANDARD.encode(buf.into_inner())
}
fn call(e: &LocalEngine, op: &str, params: Value) -> Value {
    e.try_dispatch(&format!("bookmark_similarity.{op}"), &params)
        .unwrap()
        .unwrap()["data"]
        .take()
}
fn add(e: &LocalEngine, id: u64, seed: u64) -> (Value, u128) {
    let p = json!({"scope":"scale","source":"synthetic","work":id.to_string(),"page":0,"image":sample(seed)});
    let start = Instant::now();
    let data = call(e, "index", p);
    (data, start.elapsed().as_micros())
}
fn stats(label: &str, mut values: Vec<u128>) {
    values.sort_unstable();
    let n = values.len();
    println!(
        "{label} n={n} total_us={} p50_us={} p95_us={} max_us={}",
        values.iter().sum::<u128>(),
        values[(n - 1) / 2],
        values[(95 * n).div_ceil(100) - 1],
        values[n - 1]
    );
}
fn probe(e: &LocalEngine, n: u64) {
    let mut novel = vec![];
    let mut dup = vec![];
    let mut same = vec![];
    let mut list = vec![];
    let mut pending = vec![];
    for i in 0..50 {
        let id = 1_000_000 + n + i;
        let (data, t) = add(e, id, id);
        assert_eq!(data["matches"], 0);
        novel.push(t);
        let (data, t) = add(e, id, id);
        assert_eq!(data["unchanged"], true);
        same.push(t);
        let (data, t) = add(e, id + 500, id);
        assert_eq!(data["matches"], 1);
        dup.push(t);
        let start = Instant::now();
        let rows = call(e, "list", json!({"scope":"scale","mode":"library"}));
        list.push(start.elapsed().as_micros());
        assert_eq!(rows["items"].as_array().unwrap().len(), 12);
        assert_eq!(rows["pending"], i + 1);
        let start = Instant::now();
        let rows = call(e, "list", json!({"scope":"scale"}));
        pending.push(start.elapsed().as_micros());
        assert_eq!(rows["items"][0]["b"], data["id"]);
    }
    for (op, values) in [
        ("new", novel),
        ("match", dup),
        ("unchanged", same),
        ("library", list),
        ("pending", pending),
    ] {
        stats(&format!("{n} {op}"), values);
    }
    for i in 0..50 {
        for id in [1_000_000 + n + i, 1_000_500 + n + i] {
            let result = call(
                e,
                "remove",
                json!({"scope":"scale","source":"synthetic","work":id.to_string()}),
            );
            assert_eq!(result["removed"], 1);
        }
    }
}

fn used_bytes(conn: &Connection) -> i64 {
    conn.query_row(
        "SELECT (page_count-freelist_count)*page_size
         FROM pragma_page_count(),pragma_freelist_count(),pragma_page_size()",
        [],
        |r| r.get(0),
    )
    .unwrap()
}

fn compare_indexes(e: &LocalEngine, conn: &Connection, n: u64) {
    // Reserve the index names on empty tables so the engine's lazy CREATE
    // INDEX IF NOT EXISTS skips just those indexes during each control run.
    // Dropping a placeholder lets the real upgrade run on the next call.
    conn.execute_batch(
        "
        DROP INDEX bm_image_fingerprint;
        DROP INDEX bm_image_scope;
        DROP INDEX bm_pair_queue;
        CREATE TABLE hold_fingerprint(x);
        CREATE TABLE hold_scope(x);
        CREATE TABLE hold_queue(x);
        CREATE INDEX bm_image_fingerprint ON hold_fingerprint(x);
        CREATE INDEX bm_image_scope ON hold_scope(x);
        CREATE INDEX bm_pair_queue ON hold_queue(x);",
    )
    .unwrap();
    for (variant, ddl) in [
        ("baseline", ""),
        ("fingerprint", "DROP TABLE hold_fingerprint;"),
        ("scope", "DROP TABLE hold_scope;"),
        ("full", "DROP TABLE hold_queue;"),
    ] {
        conn.execute_batch(ddl).unwrap();
        let before = used_bytes(conn);
        let start = Instant::now();
        let rows = call(e, "list", json!({"scope":"scale","mode":"library"}));
        let elapsed = start.elapsed().as_millis();
        assert_eq!(rows["indexed"], n);
        assert_eq!(rows["pending"], 0);
        println!(
            "variant={variant} first_list_ms={elapsed} added_bytes={}",
            used_bytes(conn) - before
        );
        for sql in [
            "SELECT id,hash FROM bm_image WHERE scope='scale' AND version=1",
            "SELECT id FROM bm_image WHERE scope='scale' ORDER BY id DESC",
            "SELECT count(*) FROM bm_pair JOIN bm_image ON id=a WHERE scope='scale' AND (decision='pending')=1",
        ] {
            let mut stmt = conn.prepare(&format!("EXPLAIN QUERY PLAN {sql}")).unwrap();
            for row in stmt.query_map([], |r| r.get::<_, String>(3)).unwrap() {
                println!("  {}", row.unwrap());
            }
        }
        probe(e, n);
    }
    conn.execute_batch(
        "DROP INDEX bm_image_fingerprint; DROP INDEX bm_image_scope; DROP INDEX bm_pair_queue;",
    )
    .unwrap();
    let before = used_bytes(conn);
    let start = Instant::now();
    let rows = call(e, "list", json!({"scope":"scale","mode":"library"}));
    let elapsed = start.elapsed().as_millis();
    assert_eq!(rows["indexed"], n);
    println!(
        "full upgrade first_list_ms={elapsed} added_bytes={}",
        used_bytes(conn) - before
    );
}

#[test]
#[ignore = "release-mode scale measurement"]
fn similarity_scale() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("scale.db");
    let e = LocalEngine::open(&path).unwrap();
    let mut times = vec![];
    let start = Instant::now();
    for i in 0..10000 {
        let (data, t) = add(&e, i, i);
        assert_eq!(data["matches"], 0);
        times.push(t);
        if (i + 1) % 1000 == 0 {
            println!(
                "indexed={} elapsed_ms={}",
                i + 1,
                start.elapsed().as_millis()
            );
        }
    }
    stats("full import", times);
    let mut conn = Connection::open(&path).unwrap();
    for n in [10_000u64, 100_000] {
        if n == 100_000 {
            // Model hash scan and thumbnail storage only. These rows never count as imports.
            let tx = conn.transaction().unwrap();
            for k in 1..=9 {
                tx.execute(
                    "INSERT INTO bm_image(scope,source,work,page,title,version,hash,thumb)
                SELECT scope,'padding'||?1,work,page,title,version,randomblob(length(hash)),thumb
                FROM bm_image WHERE source='synthetic' AND scope='scale'",
                    [k],
                )
                .unwrap();
            }
            tx.commit().unwrap();
        }
        let rows = call(&e, "list", json!({"scope":"scale"}));
        assert_eq!(rows["indexed"], n);
        assert_eq!(rows["pending"], 0);
        let bytes = used_bytes(&conn);
        println!("rows={n} sqlite_bytes={bytes}");
        if n == 100_000 {
            compare_indexes(&e, &conn, n);
        } else {
            probe(&e, n);
        }
    }
}

#[test]
#[ignore = "compact 100k cache and candidate lookup experiment"]
fn cached_lookup() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("cached.db");
    let e = LocalEngine::open(&path).unwrap();
    assert_eq!(add(&e, 0, 0).0["matches"], 0);
    let conn = Connection::open(&path).unwrap();
    // Compact padding isolates the fingerprint lookup, without 1.5 GiB of PNGs.
    conn.execute_batch(
        "WITH RECURSIVE seq(i) AS (VALUES(1) UNION ALL SELECT i+1 FROM seq WHERE i<99999)
         INSERT INTO bm_image(scope,source,work,page,title,version,hash,thumb)
         SELECT 'scale','synthetic',i,0,'',1,randomblob(32),X'00' FROM seq;",
    )
    .unwrap();
    let mut lookup = vec![];
    for i in 0..1000 {
        let p = json!({"scope":"scale","source":"synthetic","work":(i * 97).to_string()});
        let start = Instant::now();
        let result = call(&e, "cached", p);
        lookup.push(start.elapsed().as_micros());
        assert_eq!(result["pages"], json!([0]));
    }
    stats("100000 cached", lookup);
    probe(&e, 100_000);
    let before = used_bytes(&conn);
    let started = Instant::now();
    let mut queries = vec![];
    let parts = [(1, 5), (6, 5), (11, 5), (16, 5), (21, 6), (27, 6)];
    for (pos, len) in parts {
        conn.execute_batch(&format!(
            "CREATE INDEX band{pos} ON bm_image(scope,version,substr(hash,{pos},{len}))"
        ))
        .unwrap();
        queries.push(format!("SELECT id FROM bm_image WHERE scope=?1 AND version=?2 AND substr(hash,{pos},{len})=substr(?3,{pos},{len})"));
    }
    println!(
        "bands build_ms={} added_bytes={}",
        started.elapsed().as_millis(),
        used_bytes(&conn) - before
    );
    let mut query = conn
        .prepare(&format!(
            "SELECT id,hash FROM bm_image WHERE id IN ({})",
            queries.join(" UNION ")
        ))
        .unwrap();
    let mut timings = vec![];
    for i in 1..=1000 {
        let id = (i * 97) as i64;
        let mut target: Vec<u8> = conn
            .query_row("SELECT hash FROM bm_image WHERE id=?", [id], |row| {
                row.get(0)
            })
            .unwrap();
        // Five flips in five distinct bands. Any of the six can be the only match.
        for (n, (pos, _)) in parts.iter().enumerate() {
            if n != i % 6 {
                target[pos - 1] ^= 1;
            }
        }
        let start = Instant::now();
        let mut rows = query.query(("scale", 1, &target)).unwrap();
        let mut matches = vec![];
        while let Some(row) = rows.next().unwrap() {
            let old = row.get_ref(1).unwrap().as_blob().unwrap();
            if old
                .iter()
                .zip(&target)
                .map(|(a, b)| (a ^ b).count_ones())
                .sum::<u32>()
                <= 5
            {
                matches.push(row.get::<_, i64>(0).unwrap());
            }
        }
        timings.push(start.elapsed().as_micros());
        assert_eq!(matches, [id]);
    }
    stats("100000 band query only", timings);
}

// Czkawka reads its cache directory from the environment once. Run in a
// child so this experiment cannot read or overwrite a user's cache.
#[test]
#[ignore = "isolated Czkawka directory scan"]
fn czkawka_directory() {
    use czkawka_core::{
        common::{tool_data::CommonData, traits::Search},
        re_exported::{FilterType, HashAlg},
        tools::similar_images::{
            GeometricInvariance, SimilarImages, SimilarImagesParameters, SimilarityPreset,
            return_similarity_from_similarity_preset,
        },
    };
    use std::{
        env, fs,
        process::Command,
        sync::{Arc, atomic::AtomicBool},
    };

    if env::var_os("PTILO_CZKAWKA_BENCH_CHILD").is_none() {
        let dir = tempfile::tempdir().unwrap();
        let status = Command::new(env::current_exe().unwrap())
            .args(["--ignored", "--exact", "czkawka_directory", "--nocapture"])
            .env("PTILO_CZKAWKA_BENCH_CHILD", "1")
            .env("CZKAWKA_CACHE_PATH", dir.path().join("cache"))
            .env("CZKAWKA_CONFIG_PATH", dir.path().join("config"))
            .status()
            .unwrap();
        assert!(status.success());
        return;
    }
    let dirs = czkawka_core::common::config_cache_path::set_config_cache_path(
        "PtiloSimilarityBench",
        "PtiloSimilarityBench",
    );
    assert!(
        dirs.cache_env_set && dirs.config_env_set && dirs.warnings.is_empty(),
        "{:?}",
        dirs.warnings
    );
    let images = tempfile::tempdir().unwrap();
    let path = |i: u64| images.path().join(format!("{i}.png"));
    for i in 0..10_000 {
        fs::write(path(i), STANDARD.decode(sample(i)).unwrap()).unwrap();
    }
    let scan = |label: &str, cache: bool, count: usize| {
        let mut scanner = SimilarImages::new(SimilarImagesParameters::new(
            return_similarity_from_similarity_preset(SimilarityPreset::High, 16),
            16,
            HashAlg::Gradient,
            FilterType::Lanczos3,
            false,
            false,
            GeometricInvariance::Off,
        ));
        scanner.set_use_cache(cache);
        scanner.set_minimal_file_size(1);
        scanner.set_included_paths(vec![images.path().to_owned()]);
        let start = Instant::now();
        scanner.search(&Arc::new(AtomicBool::new(false)), None);
        println!(
            "directory {label} ms={} groups={}",
            start.elapsed().as_millis(),
            scanner.get_similar_images().len()
        );
        assert_eq!(scanner.get_similar_images().len(), count);
    };
    scan("cold", true, 0);
    let bytes: u64 = fs::read_dir(env::var_os("CZKAWKA_CACHE_PATH").unwrap())
        .unwrap()
        .map(|f| f.unwrap().metadata().unwrap().len())
        .sum();
    println!("directory cache_bytes={bytes}");
    assert!(bytes >= 10_000 * 32);
    fs::copy(path(34), path(10_000)).unwrap();
    scan("warm+1", true, 1);
    scan("unchanged", true, 1);
    scan("disabled", false, 1);
}
