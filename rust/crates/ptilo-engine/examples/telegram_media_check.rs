//! Opt-in read-only smoke test. Pass the Ptilo database path for an already signed-in account.
//! Never print message content, account identifiers, paths, or local playback URLs.
use base64::{Engine, engine::general_purpose::STANDARD};
use ptilo_engine::ffi::{dispatch_telegram, initialize_service_at};
use serde_json::{Value, json};
use std::{
    collections::HashSet,
    path::PathBuf,
    process::{Command, Stdio},
    time::Duration,
};

type Check<T> = Result<T, &'static str>;
async fn rpc(op: &str, params: Value) -> Check<Value> {
    let raw = dispatch_telegram(format!("telegram.{op}"), params.to_string()).await;
    let mut response: Value = serde_json::from_str(&raw).map_err(|_| "invalid response")?;
    if response["ok"] != true {
        eprintln!("{op} failed: {}", response["error"]["code"]);
        return Err("rpc failed");
    }
    Ok(response["data"].take())
}

async fn check_video(params: Value) -> Check<()> {
    let playback = rpc("messages.video", params).await?;
    let url = playback["url"].as_str().ok_or("url missing")?.to_owned();
    let http = reqwest::Client::builder()
        .no_proxy()
        .timeout(Duration::from_secs(60))
        .build()
        .map_err(|_| "client")?;
    let check = async {
        let r = http
            .get(&url)
            .header("Range", "bytes=-128")
            .send()
            .await
            .map_err(|_| "seek")?;
        if r.status() != 206 || r.bytes().await.map_err(|_| "tail")?.len() != 128 {
            return Err("range");
        };
        let status = Command::new("ffmpeg")
            .args([
                "-nostdin",
                "-loglevel",
                "error",
                "-xerror",
                "-rw_timeout",
                "45000000",
                "-i",
                &url,
                "-map",
                "0:v:0",
                "-frames:v",
                "1",
                "-f",
                "null",
                "-",
            ])
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .status()
            .map_err(|_| "ffmpeg required")?;
        if !status.success() {
            return Err("frame decode");
        }
        Ok(())
    }
    .await;
    rpc("messages.video.close", json!({"id":playback["id"]})).await?;
    tokio::time::sleep(Duration::from_millis(100)).await;
    if http.head(&url).send().await.is_ok() {
        return Err("stream still open");
    }
    check
}

async fn check_history(chat: &Value, limit: usize) -> Check<()> {
    let saved = chat["kind"] == "saved";
    let page = rpc(
        "messages.history",
        json!({"chatId":chat["id"],"limit":limit}),
    )
    .await?;
    let items = page["items"].as_array().ok_or("history")?;
    let mut keys = HashSet::new();
    let mut photos = 0;
    let mut videos = 0;
    let mut tagged = 0;
    let mut authors = 0;
    for item in items {
        let detail = &item["work"];
        let s = &detail["summary"];
        if !keys.insert(detail["key"].as_str().ok_or("missing work key")?)
            || item["id"] != s["id"]
            || item["chatId"] != chat["id"]
            || detail["caption"] != item["text"]
            || s["authorId"] != item["senderId"]
            || s["tags"] != item["tags"]
        {
            return Err("work mismatch");
        }
        if s["authorName"].as_str().is_some_and(|n| !n.is_empty()) {
            authors += 1;
        }
        if s["tags"].as_array().is_some_and(|tags| !tags.is_empty()) {
            tagged += 1;
        }
        if item["video"].is_object() {
            videos += 1;
        } else if item["image"].is_object() {
            photos += 1;
        }
    }
    println!(
        "saved={saved} works={} photos={photos} videos={videos} named={authors} tagged={tagged}",
        keys.len()
    );
    let mut checked = 0;
    for video in [false, true] {
        let Some(m) = items
            .iter()
            .find(|m| m["video"].is_object() == video && m["image"]["spoiler"] == false)
        else {
            let hidden = items
                .iter()
                .filter(|m| m["video"].is_object() == video && m["image"]["spoiler"] == true)
                .count();
            println!("no eligible preview video={video} hidden={hidden}");
            continue;
        };
        checked += 1;
        for full in [false, true] {
            if video && full {
                continue;
            }
            let data = rpc(
                "messages.image",
                json!({"chatId":chat["id"],"messageId":m["id"],"full":full}),
            )
            .await?;
            let bytes = STANDARD
                .decode(data["bytes"].as_str().ok_or("bytes")?)
                .map_err(|_| "base64")?;
            image::load_from_memory(&bytes).map_err(|_| "image decode")?;
        }
        if video {
            check_video(json!({"chatId":chat["id"],"messageId":m["id"]})).await?;
        }
        println!(
            "{}",
            if video {
                "poster + seek + video frame + close OK"
            } else {
                "preview + full image OK"
            }
        );
    }
    if saved && checked != 2 {
        return Err("need eligible photo and video samples in Saved Messages");
    }
    Ok(())
}

#[tokio::main]
async fn main() -> Check<()> {
    let db = PathBuf::from(std::env::args_os().nth(1).ok_or("pass Ptilo DB path")?);
    if !db.is_file() {
        return Err("expected existing database");
    }
    initialize_service_at(&db).map_err(|_| "initialization")?;
    if rpc("auth.status", json!({})).await?["authenticated"] != true {
        return Err("login required");
    }
    let list = rpc("chats.list", json!({"limit":100})).await?;
    let chats = list["items"].as_array().ok_or("chats")?;
    check_history(
        chats
            .iter()
            .find(|c| c["kind"] == "saved")
            .ok_or("no Saved Messages dialog")?,
        100,
    )
    .await?;
    for chat in chats.iter().filter(|c| c["kind"] == "channel").take(3) {
        check_history(chat, 40).await?;
    }
    Ok(())
}
