use jni::EnvUnowned;
use jni::objects::{JByteArray, JObject};
use reqwest::{Method, Url, Version, blocking::Client};
use rustls::client::{EchConfig, EchMode};
use rustls::crypto::aws_lc_rs::{default_provider, hpke::ALL_SUPPORTED_SUITES};
use rustls::pki_types::EchConfigListBytes;
use serde::{Deserialize, Serialize};
use std::io::Read;
use std::net::SocketAddr;
use std::sync::{Arc, Mutex};
use std::time::Duration;

const MAX_BYTES: u64 = 10 * 1024 * 1024;
const HOSTS: [&str; 3] = [
    "app-api.pixiv.net",
    "oauth.secure.pixiv.net",
    "accounts.pixiv.net",
];
static CLIENT: Mutex<Option<(Vec<u8>, Client)>> = Mutex::new(None);

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Request {
    url: String,
    method: String,
    headers: Vec<(String, String)>,
    timeout_ms: u64,
    has_body: bool,
}

#[derive(Default, Serialize)]
struct Reply {
    code: u16,
    version: &'static str,
    headers: Vec<(&'static str, &'static str)>,
    error: Option<&'static str>,
}

#[derive(Serialize)]
struct Status {
    code: u16,
    version: &'static str,
    headers: Vec<(String, String)>,
}

fn client(ech: &[u8]) -> Result<Client, &'static str> {
    let mut cache = CLIENT.lock().map_err(|_| "runtime")?;
    if let Some((key, client)) = cache.as_ref() {
        if key == ech {
            return Ok(client.clone());
        }
    }
    let config = EchConfig::new(EchConfigListBytes::from(ech.to_vec()), ALL_SUPPORTED_SUITES)
        .map_err(|_| "config")?;
    // Rustls refuses to yield an application-data connection if ECH is not accepted.
    let roots = rustls::RootCertStore::from_iter(webpki_roots::TLS_SERVER_ROOTS.iter().cloned());
    let tls = rustls::ClientConfig::builder_with_provider(Arc::new(default_provider()))
        .with_ech(EchMode::from(config))
        .map_err(|_| "config")?
        .with_root_certificates(roots)
        .with_no_client_auth();
    let addresses = [
        SocketAddr::from(([104, 18, 10, 118], 443)),
        SocketAddr::from(([104, 18, 11, 118], 443)),
    ];
    let mut builder = Client::builder()
        .tls_backend_preconfigured(tls)
        .no_proxy()
        .redirect(reqwest::redirect::Policy::none())
        .retry(reqwest::retry::never())
        .connect_timeout(Duration::from_secs(4));
    for host in HOSTS {
        builder = builder.resolve_to_addrs(host, &addresses);
    }
    let client = builder.build().map_err(|_| "config")?;
    *cache = Some((ech.to_vec(), client.clone()));
    Ok(client)
}

fn send(ech: &[u8], metadata: &[u8], body: Vec<u8>) -> Result<(Status, Vec<u8>), &'static str> {
    let input: Request = serde_json::from_slice(metadata).map_err(|_| "request")?;
    let url = Url::parse(&input.url).map_err(|_| "request")?;
    if url.scheme() != "https"
        || url.port_or_known_default() != Some(443)
        || !url.host_str().is_some_and(|host| HOSTS.contains(&host))
        || !url.username().is_empty()
        || url.password().is_some()
    {
        return Err("origin");
    }
    let mut request = client(ech)?
        .request(
            Method::from_bytes(input.method.as_bytes()).map_err(|_| "request")?,
            url,
        )
        .timeout(Duration::from_millis(input.timeout_ms.clamp(1, 30_000)));
    for (name, value) in input.headers {
        if ![
            "host",
            "content-length",
            "transfer-encoding",
            "accept-encoding",
            "connection",
        ]
        .iter()
        .any(|header| name.eq_ignore_ascii_case(header))
        {
            request = request.header(name, value);
        }
    }
    if input.has_body {
        request = request.body(body);
    }
    let response = request.send().map_err(classify_error)?;
    let version = if response.version() == Version::HTTP_2 {
        "h2"
    } else {
        "http/1.1"
    };
    let status = Status {
        code: response.status().as_u16(),
        version,
        headers: response
            .headers()
            .iter()
            .filter_map(|(name, value)| Some((name.to_string(), value.to_str().ok()?.to_owned())))
            .collect(),
    };
    let mut body = Vec::new();
    response
        .take(MAX_BYTES + 1)
        .read_to_end(&mut body)
        .map_err(|_| "body")?;
    if body.len() as u64 > MAX_BYTES {
        return Err("size");
    }
    Ok((status, body))
}

fn classify_error(error: reqwest::Error) -> &'static str {
    if !error.is_connect() {
        // A request might already have reached the server. Do not replay it.
        return if error.is_timeout() {
            "timeout"
        } else {
            "transport"
        };
    }
    let mut current = std::error::Error::source(&error);
    while let Some(cause) = current {
        if let Some(tls) = cause.downcast_ref::<rustls::Error>() {
            return if matches!(
                tls,
                rustls::Error::PeerIncompatible(
                    rustls::PeerIncompatible::ServerRejectedEncryptedClientHello(_)
                )
            ) {
                "rejected"
            } else {
                "handshake"
            };
        }
        if let Some(io) = cause.downcast_ref::<std::io::Error>() {
            use std::io::ErrorKind::*;
            if matches!(
                io.kind(),
                ConnectionRefused | NetworkUnreachable | HostUnreachable | TimedOut
            ) {
                return "connect";
            }
            if let Some(inner) = io.get_ref() {
                current = Some(inner);
                continue;
            }
        }
        current = cause.source();
    }
    // An unidentified handshake error might be a verification failure.
    if error.is_timeout() {
        "connect"
    } else {
        "handshake"
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_ptilo_infrastructure_network_PixivNativeEch_exchange<'a>(
    mut env: EnvUnowned<'a>,
    _this: JObject<'a>,
    ech: JByteArray<'a>,
    metadata: JByteArray<'a>,
    payload: JByteArray<'a>,
) -> JByteArray<'a> {
    let outcome = env.with_env(|env| -> jni::errors::Result<_> {
        let result = send(
            &env.convert_byte_array(&ech)?,
            &env.convert_byte_array(&metadata)?,
            env.convert_byte_array(&payload)?,
        );
        let (head, body) = match result {
            Ok((status, body)) => (serde_json::to_vec(&status), body),
            Err(error) => (
                serde_json::to_vec(&Reply {
                    error: Some(error),
                    ..Reply::default()
                }),
                Vec::new(),
            ),
        };
        let head = head.unwrap_or_default();
        let mut result = (head.len() as u32).to_be_bytes().to_vec();
        result.extend(head);
        result.extend(body);
        env.byte_array_from_slice(&result)
    });
    outcome.resolve::<jni::errors::ThrowRuntimeExAndDefault>()
}
