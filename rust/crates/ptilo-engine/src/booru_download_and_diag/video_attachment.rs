use std::path::PathBuf;

use freya_download_core::{SharedMediaKind, active_freya_layout, extract_extension};
use sha2::{Digest, Sha256};

pub(crate) fn video_attachment_slot(url: &str) -> String {
    let digest = Sha256::digest(url.as_bytes());
    let fingerprint: String = digest[..16]
        .iter()
        .map(|byte| format!("{byte:02x}"))
        .collect();
    format!("video-{fingerprint}")
}

pub(super) fn destination(
    custom_root: Option<PathBuf>,
    source: &str,
    work_id: &str,
    url: &str,
    slot: &str,
) -> PathBuf {
    let extension = extract_extension(url);
    let extension = if SharedMediaKind::from_extension(&extension) == SharedMediaKind::Video
        || (slot.starts_with("file-")
            && matches!(
                extension.as_str(),
                "jpg"
                    | "jpeg"
                    | "png"
                    | "webp"
                    | "bmp"
                    | "gif"
                    | "avif"
                    | "heic"
                    | "tiff"
                    | "zip"
                    | "rar"
                    | "7z"
                    | "pdf"
                    | "txt"
                    | "psd"
                    | "clip"
                    | "mp3"
                    | "wav"
                    | "flac"
                    | "ogg"
                    | "m4a"
            )) {
        extension.as_str()
    } else {
        "bin"
    };
    let layout = active_freya_layout();
    let temporary_root = super::freya_default_downloads_dir;
    let directory = match custom_root {
        None => layout.map_or_else(temporary_root, |layout| {
            layout.shared_download_source_dir(source, work_id)
        }),
        Some(root) => {
            let layout = freya_core::FreyaLayout::new(&root);
            let shared = layout.shared_download_source_dir(source, work_id);
            let relative = shared.strip_prefix(layout.shared_downloads_dir()).unwrap();
            root.join(relative)
        }
    };
    directory.join(format!("{slot}.{extension}"))
}

#[cfg(test)]
mod tests {
    use std::io::{Read, Write};
    use std::net::TcpListener;
    use std::path::Path;
    use std::time::Duration;

    use serde_json::json;

    use super::*;
    use crate::VendorPixivService;

    #[tokio::test]
    async fn freya_video_attachment_download_keeps_each_file_and_headers() {
        let service = VendorPixivService::with_db_path(Path::new(":memory:")).unwrap();
        let listener = TcpListener::bind("127.0.0.1:0").unwrap();
        let origin = format!("http://{}", listener.local_addr().unwrap());
        let referer = "https://source.example/work/1";
        let server = std::thread::spawn(move || {
            let (mut stream, _) = listener.accept().unwrap();
            stream
                .set_read_timeout(Some(Duration::from_secs(5)))
                .unwrap();
            let mut request = Vec::new();
            while !request.ends_with(b"\r\n\r\n") {
                let mut byte = [0];
                stream.read_exact(&mut byte).unwrap();
                request.push(byte[0]);
            }
            let request = String::from_utf8(request).unwrap().to_ascii_lowercase();
            assert!(request.contains(&format!("\r\nreferer: {referer}\r\n")));
            stream.write_all(b"HTTP/1.1 200 OK\r\nContent-Type: video/mp4\r\nContent-Length: 5\r\nConnection: close\r\n\r\nvideo").unwrap();
        });
        let dir = std::env::temp_dir().join(format!("freya-video-test-{}", std::process::id()));
        let work = format!("video-test-{}", std::process::id());
        let source = "pawchive";
        let video = format!("{origin}/download/signed?id=one");
        let second = format!("{origin}/download/signed?id=two");
        let mut tasks = Vec::new();
        for url in [&video, &second] {
            let result = service
                .dispatch_json(
                    "booru_download.enqueue",
                    &json!({
                        "sourceId": source, "nativeId": work, "mediaUrl": url,
                        "rootDir": dir, "videoAttachment": true,
                    }),
                )
                .await
                .unwrap();
            tasks.push(result["data"]["task"].clone());
        }
        assert_ne!(tasks[0]["canonicalKey"], tasks[1]["canonicalKey"]);
        assert_ne!(tasks[0]["destFilePath"], tasks[1]["destFilePath"]);
        let path = Path::new(tasks[0]["destFilePath"].as_str().unwrap());
        assert!(path.starts_with(dir.join(source).join(&work)));
        assert_eq!(path.extension().unwrap(), "bin");
        service
            .dispatch_json(
                "booru_download.execute_one",
                &json!({
                    "sourceId": source, "workId": work, "mediaUrl": video,
                    "canonicalKey": tasks[0]["canonicalKey"], "destFilePath": path,
                    "referer": referer,
                }),
            )
            .await
            .unwrap();
        server.join().unwrap();
        assert_eq!(std::fs::read(path).unwrap(), b"video");
        assert!(!super::super::part_file_for(path.to_str().unwrap()).exists());
        if let Some(layout) = active_freya_layout() {
            let result = service
                .dispatch_json(
                    "download.list_shared_assets",
                    &json!({
                        "source": source, "workId": work,
                    }),
                )
                .await
                .unwrap();
            let assets = result["data"]["assets"].as_array().unwrap();
            assert_eq!(assets.len(), 1);
            assert_eq!(assets[0]["kind"], "video");
            assert_eq!(assets[0]["sourceUrl"], video);
            assert_eq!(assets[0]["path"], path.to_str().unwrap());
            let _ = std::fs::remove_file(layout.shared_download_index_path(source, &work));
        }
        std::fs::remove_dir_all(dir).unwrap();
    }
}
