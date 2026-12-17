//! Per-view, loopback-only playback backed by private sparse chunk caching in `social_cache`.
use futures_util::{StreamExt, stream};
use http_body_util::{BodyExt, Empty, StreamBody, combinators::UnsyncBoxBody};
use hyper::{
    Method, Request, Response,
    body::{Bytes, Frame, Incoming},
    header,
    server::conn::http1,
    service::service_fn,
};
use hyper_util::rt::TokioIo;
use std::{convert::Infallible, future::Future, io, pin::Pin, sync::Arc, time::Duration};
use tgcli_embedded::{TelegramError, VideoDownload};
use tokio::{
    net::TcpListener,
    task::{JoinHandle, JoinSet},
    time::timeout,
};

use crate::social_cache::{SITE_TELEGRAM, SocialCacheStore};

pub(super) type VideoChunkCache = (Arc<SocialCacheStore>, String);

trait VideoSource: Send + Sync {
    fn size(&self) -> u64;
    fn mime(&self) -> &'static str;
    fn chunk(
        &self,
        index: u64,
    ) -> Pin<Box<dyn Future<Output = Result<Vec<u8>, TelegramError>> + Send + '_>>;
}

impl VideoSource for VideoDownload {
    fn size(&self) -> u64 {
        VideoDownload::size(self)
    }

    fn mime(&self) -> &'static str {
        VideoDownload::mime(self)
    }

    fn chunk(
        &self,
        index: u64,
    ) -> Pin<Box<dyn Future<Output = Result<Vec<u8>, TelegramError>> + Send + '_>> {
        Box::pin(VideoDownload::chunk(self, index))
    }
}

pub(super) struct Playback {
    pub id: String,
    pub url: String,
    server: JoinHandle<()>,
}

impl Drop for Playback {
    fn drop(&mut self) {
        self.server.abort();
    }
}

impl Playback {
    pub async fn start(
        video: VideoDownload,
        cache: Option<VideoChunkCache>,
    ) -> Result<Self, TelegramError> {
        Self::start_source(video, cache).await
    }

    async fn start_source(
        video: impl VideoSource + 'static,
        cache: Option<VideoChunkCache>,
    ) -> Result<Self, TelegramError> {
        let listener = TcpListener::bind((std::net::Ipv4Addr::LOCALHOST, 0))
            .await
            .map_err(|_| TelegramError::Unavailable)?;
        let host = listener
            .local_addr()
            .map_err(|_| TelegramError::Unavailable)?
            .to_string();
        let id = hex::encode(rand::random::<[u8; 24]>());
        let path = format!("/{id}/media");
        let url = format!("http://{host}{path}");
        let video: Arc<dyn VideoSource> = Arc::new(video);
        let server = tokio::spawn(async move {
            // Aborting the listener also drops in-flight connections and downloads.
            let mut connections = JoinSet::new();
            loop {
                tokio::select! {
                    _ = connections.join_next(), if !connections.is_empty() => {},
                    accepted = listener.accept(), if connections.len() < 6 => {
                        let Ok((socket, _)) = accepted else { break };
                        let (video, host, path, cache) =
                            (video.clone(), host.clone(), path.clone(), cache.clone());
                        connections.spawn(async move {
                            let service = service_fn(move |request| {
                                serve(
                                    request,
                                    video.clone(),
                                    host.clone(),
                                    path.clone(),
                                    cache.clone(),
                                )
                            });
                            let mut http = http1::Builder::new();
                            http.keep_alive(false)
                                .max_buf_size(16384)
                                .timer(hyper_util::rt::TokioTimer::new())
                                .header_read_timeout(Duration::from_secs(10));
                            let _ = http.serve_connection(TokioIo::new(socket), service).await;
                        });
                    }
                }
            }
        });
        Ok(Self { id, url, server })
    }
}

// Inclusive byte bounds for HTTP single-range requests.
fn bounds(header: &str, size: u64) -> Option<(u64, u64)> {
    let (first, last) = header.strip_prefix("bytes=")?.split_once('-')?;
    let end = size.checked_sub(1)?;
    if first.is_empty() {
        let suffix = last.parse::<u64>().ok()?;
        return (suffix > 0).then_some((size.saturating_sub(suffix), end));
    }
    let start = first.parse::<u64>().ok()?;
    let end = if last.is_empty() {
        end
    } else {
        last.parse::<u64>().ok()?.min(end)
    };
    (start <= end).then_some((start, end))
}

type Body = UnsyncBoxBody<Bytes, io::Error>;
fn empty() -> Body {
    Empty::<Bytes>::new()
        .map_err(|never| match never {})
        .boxed_unsync()
}

async fn serve(
    request: Request<Incoming>,
    video: Arc<dyn VideoSource>,
    host: String,
    path: String,
    cache: Option<VideoChunkCache>,
) -> Result<Response<Body>, Infallible> {
    let response = Response::builder()
        .header(header::CACHE_CONTROL, "private, no-store")
        .header("X-Content-Type-Options", "nosniff");
    if !matches!(*request.method(), Method::GET | Method::HEAD)
        || request.uri().path() != path
        || request
            .headers()
            .get(header::HOST)
            .and_then(|v| v.to_str().ok())
            != Some(&host)
    {
        return Ok(response.status(404).body(empty()).unwrap());
    }
    let size = video.size();
    let mut response = response
        .header(header::ACCEPT_RANGES, "bytes")
        .header(header::CONTENT_TYPE, video.mime());
    let (start, end) = if let Some(range) = request.headers().get(header::RANGE) {
        let Some((start, end)) = range.to_str().ok().and_then(|v| bounds(v, size)) else {
            return Ok(response
                .status(416)
                .header(header::CONTENT_RANGE, format!("bytes */{size}"))
                .body(empty())
                .unwrap());
        };
        response = response
            .status(206)
            .header(header::CONTENT_RANGE, format!("bytes {start}-{end}/{size}"));
        (start, end)
    } else {
        (0, size - 1)
    };
    let response = response.header(header::CONTENT_LENGTH, end - start + 1);
    if request.method() == Method::HEAD {
        return Ok(response.body(empty()).unwrap());
    }
    const CHUNK: u64 = VideoDownload::CHUNK;
    let chunks = stream::iter(start / CHUNK..=end / CHUNK)
        .map(move |index| {
            let video = video.clone();
            let cache = cache.clone();
            async move {
                let bytes = if let Some((ref store, ref media_key)) = cache
                    && let Ok(Some(hit)) = store.get_video_chunk(SITE_TELEGRAM, media_key, index)
                {
                    hit
                } else {
                    let fetched = timeout(Duration::from_secs(45), video.chunk(index))
                        .await
                        .ok()
                        .and_then(Result::ok)
                        .ok_or_else(|| io::Error::other("Video unavailable"))?;
                    if let Some((ref store, ref media_key)) = cache {
                        let _ =
                            store.put_video_chunk(SITE_TELEGRAM, None, media_key, index, &fetched);
                    }
                    fetched
                };
                let at = index * CHUNK;
                let from = start.saturating_sub(at) as usize;
                let to = (end - at + 1).min(bytes.len() as u64) as usize;
                Ok::<_, io::Error>(Frame::data(Bytes::from(bytes).slice(from..to)))
            }
        })
        .buffered(3);
    Ok(response
        .body(StreamBody::new(chunks).boxed_unsync())
        .unwrap())
}

#[cfg(test)]
mod tests {
    use super::*;
    use reqwest::StatusCode;

    struct TestVideo(Vec<u8>);

    impl VideoSource for TestVideo {
        fn size(&self) -> u64 {
            self.0.len() as u64
        }

        fn mime(&self) -> &'static str {
            "video/mp4"
        }

        fn chunk(
            &self,
            index: u64,
        ) -> Pin<Box<dyn Future<Output = Result<Vec<u8>, TelegramError>> + Send + '_>> {
            Box::pin(async move {
                let start = (index * VideoDownload::CHUNK) as usize;
                let end = (start + VideoDownload::CHUNK as usize).min(self.0.len());
                if start >= end {
                    return Err(TelegramError::Unavailable);
                }
                Ok(self.0[start..end].to_vec())
            })
        }
    }

    #[test]
    fn ranges_support_seeking_and_reject_invalid_reads() {
        for (range, expected) in [
            ("bytes=0-0", Some((0, 0))),
            ("bytes=7-", Some((7, 9))),
            ("bytes=-2", Some((8, 9))),
            ("bytes=-20", Some((0, 9))),
            ("bytes=8-12", Some((8, 9))),
            ("bytes=-0", None),
            ("bytes=10-", None),
            ("bytes=0-2,7-9", None),
            ("bytes=7-2", None),
        ] {
            assert_eq!(bounds(range, 10), expected);
        }
        assert_eq!(bounds("bytes=0-", 0), None);
    }

    #[tokio::test]
    async fn playback_stream_serves_head_and_range_bytes_across_chunks() {
        let payload = (0..VideoDownload::CHUNK as usize + 23)
            .map(|index| (index % 251) as u8)
            .collect::<Vec<_>>();
        let expected = payload[VideoDownload::CHUNK as usize - 5..].to_vec();
        let playback = Playback::start_source(TestVideo(payload), None)
            .await
            .unwrap();
        let client = reqwest::Client::new();

        let head = client.head(&playback.url).send().await.unwrap();
        assert_eq!(head.status(), StatusCode::OK);
        assert_eq!(
            head.headers()[reqwest::header::CONTENT_LENGTH],
            (VideoDownload::CHUNK + 23).to_string()
        );
        assert!(head.bytes().await.unwrap().is_empty());

        let ranged = client
            .get(&playback.url)
            .header(
                reqwest::header::RANGE,
                format!("bytes={}-", VideoDownload::CHUNK - 5),
            )
            .send()
            .await
            .unwrap();
        assert_eq!(ranged.status(), StatusCode::PARTIAL_CONTENT);
        assert_eq!(
            ranged.headers()[reqwest::header::CONTENT_RANGE],
            format!(
                "bytes {}-{}/{}",
                VideoDownload::CHUNK - 5,
                VideoDownload::CHUNK + 22,
                VideoDownload::CHUNK + 23
            )
        );
        assert_eq!(ranged.bytes().await.unwrap().as_ref(), expected.as_slice());
    }

    #[tokio::test]
    async fn multiple_playback_streams_remain_available_until_individually_closed() {
        let first_bytes = b"first telegram video".to_vec();
        let second_bytes = b"second telegram video".to_vec();
        let first = Playback::start_source(TestVideo(first_bytes.clone()), None)
            .await
            .unwrap();
        let second = Playback::start_source(TestVideo(second_bytes.clone()), None)
            .await
            .unwrap();
        let first_id = first.id.clone();
        let first_url = first.url.clone();
        let second_url = second.url.clone();
        let mut playbacks = std::collections::HashMap::new();
        playbacks.insert(first_id.clone(), first);
        playbacks.insert(second.id.clone(), second);
        let client = reqwest::Client::new();

        assert_eq!(
            client
                .get(&first_url)
                .send()
                .await
                .unwrap()
                .bytes()
                .await
                .unwrap(),
            first_bytes
        );
        assert_eq!(
            client
                .get(&second_url)
                .send()
                .await
                .unwrap()
                .bytes()
                .await
                .unwrap(),
            second_bytes
        );

        playbacks.remove(&first_id);
        assert_eq!(
            client
                .get(&second_url)
                .send()
                .await
                .unwrap()
                .bytes()
                .await
                .unwrap(),
            second_bytes
        );
    }
}
