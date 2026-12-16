use std::collections::HashMap;
use std::net::{IpAddr, Ipv4Addr};
use std::sync::Arc;

use base64::Engine;
use base64::engine::general_purpose::STANDARD as BASE64_STD;
use rustls::ClientConnection;
use rustls::pki_types::ServerName;
use serde_json::{Value, json};

use crate::VendorPixivService;
use crate::direct_config::{
    DesktopProxyType, EffectiveNetworkConfig, ImageHostMode, PixivNetworkMode, PixivNetworkTarget,
    TransportStrategy, rewrite_app_api_base, rewrite_image_url,
};
use crate::direct_dns::{
    DirectDnsService, is_fake_tun_ipv4, parse_https_ech_response, pixiv_direct_dns_alias,
};
use crate::direct_tls::{build_ech_tls_config, build_no_sni_tls_config};

fn build_synthetic_ech_config_list(public_name: &str) -> Vec<u8> {
    let pub_name_bytes = public_name.as_bytes();
    assert!(pub_name_bytes.len() <= u8::MAX as usize);

    let mut body = Vec::new();
    // config_id (1)
    body.push(0x42);
    // kem_id = DHKEM(X25519, HKDF-SHA256) (0x0020)
    body.extend_from_slice(&0x0020u16.to_be_bytes());
    // public_key length (32) + X25519 generator point (valid non-zero key)
    body.extend_from_slice(&32u16.to_be_bytes());
    let mut x25519_pub = [0u8; 32];
    x25519_pub[0] = 9;
    body.extend_from_slice(&x25519_pub);
    // cipher_suites length = 4 (HKDF-SHA256=0x0001, AES-128-GCM=0x0001)
    body.extend_from_slice(&4u16.to_be_bytes());
    body.extend_from_slice(&0x0001u16.to_be_bytes());
    body.extend_from_slice(&0x0001u16.to_be_bytes());
    // maximum_name_length (32)
    body.push(32);
    // public_name length + bytes
    body.push(pub_name_bytes.len() as u8);
    body.extend_from_slice(pub_name_bytes);
    // extensions length = 0
    body.extend_from_slice(&0u16.to_be_bytes());

    let mut config = Vec::new();
    // ECH v18 (0xfe0d)
    config.extend_from_slice(&0xfe0du16.to_be_bytes());
    config.extend_from_slice(&(body.len() as u16).to_be_bytes());
    config.extend_from_slice(&body);

    let mut list = Vec::new();
    list.extend_from_slice(&(config.len() as u16).to_be_bytes());
    list.extend_from_slice(&config);
    list
}

fn parse_client_hello_extensions(tls_record: &[u8]) -> (Vec<u16>, Option<Vec<String>>) {
    assert!(tls_record.len() > 5, "TLS record too short");
    // Record type 22 = Handshake
    assert_eq!(tls_record[0], 22, "Expected TLS handshake record");
    let rec_len = u16::from_be_bytes([tls_record[3], tls_record[4]]) as usize;
    let handshake = &tls_record[5..5 + rec_len];
    // Handshake type 1 = ClientHello
    assert_eq!(handshake[0], 1, "Expected ClientHello handshake message");

    let mut off = 4; // msg_type (1) + length (3)
    off += 2; // legacy_version
    off += 32; // random
    let sid_len = handshake[off] as usize;
    off += 1 + sid_len;
    let cs_len = u16::from_be_bytes([handshake[off], handshake[off + 1]]) as usize;
    off += 2 + cs_len;
    let comp_len = handshake[off] as usize;
    off += 1 + comp_len;

    let ext_total = u16::from_be_bytes([handshake[off], handshake[off + 1]]) as usize;
    off += 2;
    let ext_end = off + ext_total;

    let mut ext_types = Vec::new();
    let mut sni_names = None;
    while off < ext_end {
        let ext_type = u16::from_be_bytes([handshake[off], handshake[off + 1]]);
        let ext_len = u16::from_be_bytes([handshake[off + 2], handshake[off + 3]]) as usize;
        off += 4;
        let payload = &handshake[off..off + ext_len];
        ext_types.push(ext_type);

        if ext_type == 0x0000 && payload.len() >= 2 {
            let list_len = u16::from_be_bytes([payload[0], payload[1]]) as usize;
            let mut soff = 2;
            let mut names = Vec::new();
            while soff + 3 <= 2 + list_len && soff + 3 <= payload.len() {
                let name_type = payload[soff];
                let name_len = u16::from_be_bytes([payload[soff + 1], payload[soff + 2]]) as usize;
                soff += 3;
                if name_type == 0 && soff + name_len <= payload.len() {
                    names.push(
                        String::from_utf8_lossy(&payload[soff..soff + name_len]).into_owned(),
                    );
                }
                soff += name_len;
            }
            sni_names = Some(names);
        }

        off += ext_len;
    }

    (ext_types, sni_names)
}

fn contains_subslice(haystack: &[u8], needle: &[u8]) -> bool {
    haystack.windows(needle.len()).any(|w| w == needle)
}

fn find_first_pximg_url(val: &Value) -> Option<String> {
    match val {
        Value::String(s)
            if s.starts_with("https://i.pximg.net/") || s.starts_with("https://s.pximg.net/") =>
        {
            Some(s.clone())
        }
        Value::Array(arr) => arr.iter().find_map(find_first_pximg_url),
        Value::Object(map) => {
            for preferred in [
                "medium",
                "square_medium",
                "squareMedium",
                "large",
                "original",
            ] {
                if let Some(found) = map.get(preferred).and_then(find_first_pximg_url) {
                    return Some(found);
                }
            }
            map.values().find_map(find_first_pximg_url)
        }
        _ => None,
    }
}

#[test]
fn ech_client_hello_hides_inner_sni_and_pins_cloudflare_ech() {
    let raw_ech = build_synthetic_ech_config_list("cloudflare-ech.com");
    let encoded = BASE64_STD.encode(&raw_ech);
    let dns_json = json!({
        "Status": 0,
        "Answer": [
            {
                "name": "cloudflare-ech.com.",
                "type": 65,
                "TTL": 300,
                "data": format!("1 . alpn=\"h2,http/1.1\" ipv4hint=104.18.10.118 ech=\"{encoded}\"")
            }
        ]
    });
    let (parsed_ech, ttl) = parse_https_ech_response(dns_json.to_string().as_bytes())
        .expect("parse valid ECH config from AliDNS type=65 response");
    assert_eq!(parsed_ech, raw_ech);
    assert_eq!(ttl.as_secs(), 300);

    let tls_cfg = build_ech_tls_config(&parsed_ech).expect("build ECH ClientConfig");
    let server_name = ServerName::try_from("app-api.pixiv.net").expect("server name");
    let mut conn = ClientConnection::new(Arc::new(tls_cfg), server_name).expect("ClientConnection");
    let mut wire = Vec::new();
    conn.write_tls(&mut wire)
        .expect("write initial ClientHello");

    let (ext_types, sni_names) = parse_client_hello_extensions(&wire);
    assert!(
        ext_types.contains(&0xfe0d),
        "ECH extension 0xfe0d must be present in ClientHello extensions: {ext_types:?}"
    );
    assert_eq!(
        sni_names,
        Some(vec!["cloudflare-ech.com".to_string()]),
        "Outer SNI must use ECH public_name"
    );
    assert!(
        !contains_subslice(&wire, b"app-api.pixiv.net"),
        "Plaintext inner hostname must not leak in outer ClientHello bytes"
    );
}

#[test]
fn no_sni_image_client_hello_omits_sni_extension() {
    for verify_certs in [true, false] {
        let tls_cfg = build_no_sni_tls_config(verify_certs);
        let server_name = ServerName::try_from("i.pximg.net").expect("server name");
        let mut conn =
            ClientConnection::new(Arc::new(tls_cfg), server_name).expect("ClientConnection");
        let mut wire = Vec::new();
        conn.write_tls(&mut wire)
            .expect("write initial ClientHello");

        let (ext_types, sni_names) = parse_client_hello_extensions(&wire);
        assert!(
            !ext_types.contains(&0x0000),
            "No-SNI ClientHello (verify={verify_certs}) must omit ext 0x0000: {ext_types:?}"
        );
        assert!(sni_names.is_none());
        assert!(
            !contains_subslice(&wire, b"i.pximg.net"),
            "No-SNI ClientHello must not leak i.pximg.net on the wire"
        );
    }
}

#[tokio::test]
async fn doh_alias_fake_ip_filter_and_bypass_sni_hosts() {
    assert!(is_fake_tun_ipv4(Ipv4Addr::new(198, 18, 0, 1)));
    assert!(is_fake_tun_ipv4(Ipv4Addr::new(198, 19, 255, 254)));
    assert!(!is_fake_tun_ipv4(Ipv4Addr::new(198, 20, 0, 1)));
    assert!(!is_fake_tun_ipv4(Ipv4Addr::new(104, 18, 42, 239)));
    assert!(!is_fake_tun_ipv4(Ipv4Addr::new(210, 140, 139, 134)));

    assert_eq!(
        pixiv_direct_dns_alias("app-api.pixiv.net").as_deref(),
        Some("app-api.pixiv.net.cdn.cloudflare.net")
    );
    assert_eq!(
        pixiv_direct_dns_alias("I.PXIMG.NET").as_deref(),
        Some("i.pximg.net.cdn.cloudflare.net")
    );
    assert_eq!(pixiv_direct_dns_alias("example.com"), None);

    // Unquoted ech=... attribute support
    let raw_ech = build_synthetic_ech_config_list("cloudflare-ech.com");
    let unquoted = json!({
        "Status": 0,
        "Answer": [{
            "type": 65,
            "TTL": 30,
            "data": format!("1 . ech={} ipv4hint=104.18.10.118", BASE64_STD.encode(&raw_ech))
        }]
    });
    let (decoded, ttl) =
        parse_https_ech_response(unquoted.to_string().as_bytes()).expect("unquoted ech");
    assert_eq!(decoded, raw_ech);
    assert_eq!(ttl.as_secs(), 60); // clamped min 60s

    let bad = json!({ "Status": 2, "Answer": [] });
    assert!(parse_https_ech_response(bad.to_string().as_bytes()).is_err());

    let mut kv = HashMap::new();
    kv.insert("network.directConnect".into(), "true".into());
    kv.insert("network.appApiMode".into(), "ENHANCED".into());
    kv.insert("network.imageMode".into(), "COMPATIBLE".into());
    kv.insert(
        "network.bypassSniHosts".into(),
        r#"{"app-api.pixiv.net":["172.64.145.17","104.18.42.239"],"i.pximg.net":"210.140.139.134, 210.140.139.133"}"#.into(),
    );

    let cfg = EffectiveNetworkConfig::from_kv_map(&kv);
    assert_eq!(cfg.app_api_mode, PixivNetworkMode::Enhanced);
    assert_eq!(cfg.image_mode, PixivNetworkMode::Compatible);
    assert_eq!(
        cfg.resolve_plan(PixivNetworkTarget::AppApi).strategy,
        TransportStrategy::EchDirect { strict: true }
    );
    assert_eq!(
        cfg.resolve_plan(PixivNetworkTarget::Image).strategy,
        TransportStrategy::NoSniVerified {
            allow_insecure_fallback: false
        }
    );

    let dns = DirectDnsService::new();
    let app_ips = dns.resolve_host_ips("app-api.pixiv.net", &cfg).await;
    assert_eq!(
        app_ips,
        vec![
            "172.64.145.17".parse::<IpAddr>().unwrap(),
            "104.18.42.239".parse::<IpAddr>().unwrap(),
        ]
    );
    let img_ips = dns.resolve_host_ips("i.pximg.net", &cfg).await;
    assert_eq!(
        img_ips,
        vec![
            "210.140.139.134".parse::<IpAddr>().unwrap(),
            "210.140.139.133".parse::<IpAddr>().unwrap(),
        ]
    );

    // Explicit Enhanced (ECH) rejects simultaneous explicit HTTP proxy, whereas Auto/Compatible honors the explicit proxy.
    // 直连关闭时显式代理生效；直连开启时（对齐 shaft）显式代理被忽略。
    kv.insert("network.directConnect".into(), "false".into());
    kv.insert("network.desktopProxyType".into(), "HTTP".into());
    kv.insert("network.desktopProxyHost".into(), "127.0.0.1".into());
    kv.insert("network.desktopProxyPort".into(), "7890".into());
    let proxied = EffectiveNetworkConfig::from_kv_map(&kv);
    assert_eq!(proxied.desktop_proxy_type, DesktopProxyType::Http);
    assert!(matches!(
        proxied.resolve_plan(PixivNetworkTarget::AppApi).strategy,
        TransportStrategy::Unavailable(_)
    ));
    assert_eq!(
        proxied.resolve_plan(PixivNetworkTarget::Image).strategy,
        TransportStrategy::ExplicitProxy("http://127.0.0.1:7890".to_string())
    );
    kv.insert("network.appApiMode".into(), "AUTO".into());
    let auto_proxied = EffectiveNetworkConfig::from_kv_map(&kv);
    assert_eq!(
        auto_proxied
            .resolve_plan(PixivNetworkTarget::AppApi)
            .strategy,
        TransportStrategy::ExplicitProxy("http://127.0.0.1:7890".to_string())
    );
    kv.insert("network.directConnect".into(), "true".into());
    let direct_ignores_proxy = EffectiveNetworkConfig::from_kv_map(&kv);
    assert!(direct_ignores_proxy.explicit_proxy_url().is_some());
    assert!(!matches!(
        direct_ignores_proxy
            .resolve_plan(PixivNetworkTarget::AppApi)
            .strategy,
        TransportStrategy::ExplicitProxy(_)
    ));
    assert!(!matches!(
        direct_ignores_proxy
            .resolve_plan(PixivNetworkTarget::Image)
            .strategy,
        TransportStrategy::ExplicitProxy(_)
    ));
}

#[test]
fn image_host_and_app_api_proxy_rewriters_match_shaft_parity() {
    let orig = "https://i.pximg.net/img-original/img/2024/01/01/123_p0.png?foo=1";
    assert_eq!(rewrite_image_url(orig, ImageHostMode::Pixiv, ""), orig);
    assert_eq!(
        rewrite_image_url(orig, ImageHostMode::PixivCat, ""),
        "https://i.pixiv.cat/img-original/img/2024/01/01/123_p0.png?foo=1"
    );
    assert_eq!(
        rewrite_image_url(orig, ImageHostMode::PixivRe, ""),
        "https://i.pixiv.re/img-original/img/2024/01/01/123_p0.png?foo=1"
    );
    assert_eq!(
        rewrite_image_url(orig, ImageHostMode::PixivNl, ""),
        "https://i.pixiv.nl/img-original/img/2024/01/01/123_p0.png?foo=1"
    );
    assert_eq!(
        rewrite_image_url(
            "https://i.pximg.net:443/c/540x540/a.jpg",
            ImageHostMode::PixivCat,
            ""
        ),
        "https://i.pixiv.cat/c/540x540/a.jpg"
    );

    // s.pximg.net is left untouched by named mirrors, rewritten only by Custom
    let static_url = "https://s.pximg.net/common/images/favicon.ico";
    assert_eq!(
        rewrite_image_url(static_url, ImageHostMode::PixivCat, ""),
        static_url
    );
    assert_eq!(
        rewrite_image_url(
            static_url,
            ImageHostMode::Custom,
            "https://img.mirror.example/"
        ),
        "https://img.mirror.example/common/images/favicon.ico"
    );
    assert_eq!(
        rewrite_image_url(orig, ImageHostMode::Custom, "cdn.example.com"),
        "https://cdn.example.com/img-original/img/2024/01/01/123_p0.png?foo=1"
    );
    assert_eq!(rewrite_image_url(orig, ImageHostMode::Custom, "  "), orig);

    // AppApiProxyRewriter parity
    assert_eq!(
        rewrite_app_api_base("app-api.pixiv.net", "proxy.example.com/").as_deref(),
        Some("https://proxy.example.com/pixiv-app-api")
    );
    assert_eq!(
        rewrite_app_api_base(
            "oauth.secure.pixiv.net",
            "https://proxy.example.com/pixiv-oauth"
        )
        .as_deref(),
        Some("https://proxy.example.com/pixiv-oauth")
    );
    assert_eq!(
        rewrite_app_api_base("i.pximg.net", "https://proxy.example.com"),
        None
    );
}

#[tokio::test]
async fn settings_mutation_bumps_network_version_for_hot_reload() {
    let db_path = std::env::temp_dir().join(format!(
        "ptilo_direct_hot_reload_test_{}.db",
        std::process::id()
    ));
    let _ = std::fs::remove_file(&db_path);
    let svc = VendorPixivService::with_db_path(&db_path).expect("isolated test db");
    let v0 = svc.local.network_settings_version();
    let cfg0 = svc.local.load_effective_network_config();
    assert!(cfg0.direct_connect);
    assert!(cfg0.use_secure_dns);

    svc.dispatch_json(
        "settings.set",
        &json!({ "key": "network.directConnect", "value": "false" }),
    )
    .await
    .expect("disable directConnect");
    svc.dispatch_json(
        "settings.set",
        &json!({ "key": "network.imageHostMode", "value": "PIXIV_CAT" }),
    )
    .await
    .expect("set imageHostMode");
    svc.dispatch_json(
        "settings.set",
        &json!({ "key": "network.desktopProxyType", "value": "HTTP" }),
    )
    .await
    .expect("set desktopProxyType");

    let v1 = svc.local.network_settings_version();
    assert!(v1 > v0, "Expected network version bump: v0={v0}, v1={v1}");
    let cfg1 = svc.local.load_effective_network_config();
    assert!(!cfg1.direct_connect);
    assert_eq!(cfg1.image_host_mode, ImageHostMode::PixivCat);
    assert_eq!(cfg1.desktop_proxy_type, DesktopProxyType::Http);
    drop(svc);
    let _ = std::fs::remove_file(&db_path);
}

#[tokio::test]
async fn saved_site_policy_is_loaded_for_only_its_external_site() {
    let db_path = std::env::temp_dir().join(format!(
        "ptilo_site_network_policy_test_{}.db",
        std::process::id()
    ));
    let _ = std::fs::remove_file(&db_path);
    let svc = VendorPixivService::with_db_path(&db_path).expect("isolated test db");
    let policy_json = json!({
        " Danbooru ": {
            "sourceId": "ignored",
            "mode": "rust_rhttp_direct",
            "enableDoh": false,
            "proxyUrl": null,
            "hostOverrides": {
                "cdn.example.test": ["192.0.2.15"]
            }
        },
        "gelbooru": {
            "sourceId": "gelbooru",
            "mode": "custom_proxy",
            "proxyUrl": "http://127.0.0.1:9090"
        },
        "pixiv": {
            "sourceId": "pixiv",
            "mode": "custom_proxy",
            "proxyUrl": "http://127.0.0.1:7070",
            "enableDoh": true,
            "enableSniBypass": true
        }
    })
    .to_string();
    svc.dispatch_json(
        "settings.set",
        &json!({ "key": "network.sitePolicies", "value": policy_json }),
    )
    .await
    .expect("save site network profiles");

    let danbooru =
        svc.external_site_credentials(&json!({ "proxyUrl": "http://127.0.0.1:1" }), "DANBOORU");
    let policy = danbooru
        .network_policy
        .as_ref()
        .expect("site policy loaded");
    assert_eq!(policy.source_id, "danbooru");
    assert_eq!(
        policy.host_overrides.get("cdn.example.test"),
        Some(&vec!["192.0.2.15".to_string()])
    );
    assert!(danbooru.proxy_url.is_empty());

    let gelbooru = svc.external_site_credentials(&json!({}), "gelbooru");
    assert_eq!(
        gelbooru
            .network_policy
            .as_ref()
            .and_then(|policy| policy.proxy_url.as_deref()),
        Some("http://127.0.0.1:9090")
    );

    let pixiv =
        svc.external_site_credentials(&json!({ "proxyUrl": "http://127.0.0.1:8081" }), "PIXIV");
    assert!(pixiv.network_policy.is_none());
    assert_eq!(pixiv.proxy_url, "http://127.0.0.1:8081");

    let yandere = svc.external_site_credentials(&json!({}), "yandere");
    let yandere_policy = yandere
        .network_policy
        .as_ref()
        .expect("every registered external site resolves an effective policy");
    assert_eq!(yandere_policy.source_id, "yandere");
    assert_eq!(
        yandere_policy.mode,
        ptilo_network::DirectTransportMode::SystemProxy
    );

    for capability in crate::external_sites::source_capabilities::source_capability_registry() {
        if capability.source_id == "pixiv" {
            // Pixiv keeps its existing target-specific ECH and direct transport.
            continue;
        }
        let credentials = svc.external_site_credentials(&json!({}), &capability.source_id);
        let policy = credentials
            .network_policy
            .as_ref()
            .unwrap_or_else(|| panic!("{} has no effective site policy", capability.source_id));
        assert_eq!(
            policy.source_id,
            ptilo_network::normalize_source_id(&capability.source_id),
            "policy must stay scoped to {}",
            capability.source_id
        );
    }

    drop(svc);
    let _ = std::fs::remove_file(&db_path);
}

#[tokio::test]
#[ignore = "Live direct-connect test against Pixiv over PTILO_DIRECT_BIND_INTERFACE (e.g. en0). Run with PTILO_DIRECT_LIVE_TEST=1"]
async fn live_direct_connect_en0_e2e() {
    if std::env::var("PTILO_DIRECT_LIVE_TEST").ok().as_deref() != Some("1") {
        eprintln!("Skipping live_direct_connect_en0_e2e (set PTILO_DIRECT_LIVE_TEST=1 to run)");
        return;
    }

    let db_path =
        std::env::temp_dir().join(format!("ptilo_direct_live_test_{}.db", std::process::id()));
    let _ = std::fs::remove_file(&db_path);
    let svc = VendorPixivService::with_db_path(&db_path).expect("isolated live test db");

    // 1. AliDNS DoH resolution without TUN fake IPs (198.18.0.0/15)
    let doh_resp = svc
        .dispatch_json(
            "network.doh_resolve",
            &json!({ "host": "app-api.pixiv.net" }),
        )
        .await
        .expect("network.doh_resolve");
    eprintln!("network.doh_resolve => {doh_resp}");
    let doh_data = &doh_resp["data"];
    assert_eq!(doh_data["ok"], json!(true), "DoH must succeed: {doh_resp}");
    let ips = doh_data["resolvedIps"]
        .as_array()
        .expect("resolvedIps array");
    assert!(!ips.is_empty(), "DoH returned no IPs: {doh_resp}");
    for ip_val in ips {
        let s = ip_val.as_str().unwrap_or_default();
        assert!(
            !s.starts_with("198.18.") && !s.starts_with("198.19."),
            "DoH returned FlClash TUN fake IP {s}: {doh_resp}"
        );
    }

    // 2. Full 6-probe Rust diagnostics bypassing local proxy/TUN
    let diag_resp = svc
        .dispatch_json("network.diagnose", &json!({ "bypassProxy": true }))
        .await
        .expect("network.diagnose");
    eprintln!("network.diagnose => {diag_resp}");
    assert_eq!(
        diag_resp["data"]["allSuccess"],
        json!(true),
        "All 6 direct-connect diagnostic probes must succeed: {diag_resp}"
    );

    // 3. Unauthenticated walkthrough illust feed via pure-Rust ECH
    let feed_resp = svc
        .dispatch_json("feed.walkthrough", &json!({}))
        .await
        .expect("feed.walkthrough over ECH");
    let items = feed_resp["data"]["items"]
        .as_array()
        .expect("walkthrough items array");
    assert!(!items.is_empty(), "Expected non-empty walkthrough items");
    let image_url = items
        .iter()
        .find_map(find_first_pximg_url)
        .expect("Expected at least one i.pximg.net image URL in walkthrough response");
    eprintln!(
        "feed.walkthrough returned {} illusts; downloading sample image {image_url}",
        items.len()
    );

    // 4. Download real i.pximg.net artwork via Verified No-SNI TLS
    let cache_dir =
        std::env::temp_dir().join(format!("ptilo_direct_live_test_{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&cache_dir);
    let img_resp = svc
        .dispatch_json(
            "media.fetch_image",
            &json!({
                "url": image_url,
                "cacheDir": cache_dir.to_string_lossy(),
            }),
        )
        .await
        .expect("media.fetch_image over Verified No-SNI TLS");
    eprintln!("media.fetch_image => {img_resp}");

    let file_path = img_resp["path"].as_str().expect("downloaded file path");
    let bytes = std::fs::read(file_path).expect("read downloaded image bytes");
    let _ = std::fs::remove_dir_all(&cache_dir);
    drop(svc);
    let _ = std::fs::remove_file(&db_path);

    assert!(
        bytes.len() > 500,
        "Downloaded image unexpectedly small: {} bytes",
        bytes.len()
    );
    let valid_magic = bytes.starts_with(&[0xFF, 0xD8, 0xFF])
        || bytes.starts_with(b"\x89PNG\r\n\x1a\n")
        || bytes.starts_with(b"GIF8")
        || (bytes.len() >= 12 && &bytes[0..4] == b"RIFF" && &bytes[8..12] == b"WEBP");
    assert!(
        valid_magic,
        "Downloaded file did not start with valid image magic bytes: {:?}",
        &bytes[..bytes.len().min(16)]
    );
}

#[test]
fn bypass_system_proxy_defaults_on_and_reads_both_keys() {
    let base = EffectiveNetworkConfig::from_kv_map(&HashMap::new());
    assert!(base.bypass_system_proxy);
    let mut kv = HashMap::new();
    kv.insert("network.bypassSystemProxy".to_string(), "false".to_string());
    let off = EffectiveNetworkConfig::from_kv_map(&kv);
    assert!(!off.bypass_system_proxy);
    assert_ne!(base.fingerprint(), off.fingerprint());
    assert!(off.bypass_proxy_for_diagnostics().bypass_system_proxy);
    let mut legacy = HashMap::new();
    legacy.insert(
        "network.bypass_system_proxy".to_string(),
        "false".to_string(),
    );
    assert!(!EffectiveNetworkConfig::from_kv_map(&legacy).bypass_system_proxy);
}

#[test]
fn ech_bundle_parses_ipv4hint_and_filters_fake_tun_ips() {
    let raw_ech = build_synthetic_ech_config_list("cloudflare-ech.com");
    let encoded = BASE64_STD.encode(&raw_ech);
    let dns_json = json!({
        "Status": 0,
        "Answer": [{
            "name": "cloudflare-ech.com.",
            "type": 65,
            "TTL": 180,
            "data": format!("1 . alpn=\"h2,http/1.1\" ipv4hint=198.18.0.1,104.18.10.118,172.64.145.17 ech=\"{encoded}\"")
        }]
    });
    let bundle = crate::direct_dns::parse_https_ech_bundle(dns_json.to_string().as_bytes())
        .expect("parse ECH bundle");
    assert_eq!(bundle.ech_bytes, raw_ech);
    assert_eq!(bundle.ttl.as_secs(), 180);
    assert_eq!(
        bundle.front_ips,
        vec![
            "104.18.10.118".parse::<IpAddr>().unwrap(),
            "172.64.145.17".parse::<IpAddr>().unwrap(),
        ]
    );
}

#[test]
fn origin_image_resolver_isolates_pixiv_origin_and_pins_http1_alpn() {
    let cfg = EffectiveNetworkConfig::default();
    let ips = crate::direct_dns::OriginImageResolver::resolve_origin_ips("i.pximg.net", &cfg, &[]);
    assert!(!ips.is_empty());
    for ip in &ips {
        assert!(
            ip.to_string().starts_with("210.140.139."),
            "No-SNI image origin must never resolve to Cloudflare CDN IP: {ip}"
        );
    }
    let tls_cfg = crate::direct_tls::build_no_sni_tls_config_http1(true);
    assert!(!tls_cfg.enable_sni);
    assert_eq!(tls_cfg.alpn_protocols, vec![b"http/1.1".to_vec()]);
}

#[tokio::test]
async fn network_tuner_stats_and_on_network_change_rpcs_work() {
    let svc = VendorPixivService::with_db_path(std::path::Path::new(":memory:"))
        .expect("isolated test db");
    let stats = svc
        .dispatch_json("network.tuner_stats", &json!({}))
        .await
        .expect("network.tuner_stats");
    assert_eq!(stats["ok"], true);
    assert_eq!(stats["data"]["targets"]["appApi"]["bestTier"], "ech_front");
    assert_eq!(
        stats["data"]["targets"]["image"]["bestTier"],
        "no_sni_origin_insecure_h1"
    );

    let reset = svc
        .dispatch_json("network.on_network_change", &json!({}))
        .await
        .expect("network.on_network_change");
    assert_eq!(reset["ok"], true);
    assert_eq!(reset["data"]["reset"], true);
    assert!(reset["data"]["settingsVersion"].as_u64().unwrap_or(0) >= 2);
}

#[tokio::test]
#[ignore = "Live bypass-proxy auto_tune test against Pixiv. Run with PTILO_DIRECT_LIVE_TEST=1"]
async fn live_auto_tune_bypass_proxy_e2e() {
    if std::env::var("PTILO_DIRECT_LIVE_TEST").ok().as_deref() != Some("1") {
        eprintln!("Skipping live_auto_tune_bypass_proxy_e2e");
        return;
    }
    let svc = VendorPixivService::with_db_path(std::path::Path::new(":memory:"))
        .expect("isolated live test db");
    let tune = svc
        .dispatch_json(
            "network.auto_tune",
            &json!({ "includeImageProbe": true, "bypassProxy": true }),
        )
        .await
        .expect("network.auto_tune");
    eprintln!(
        "network.auto_tune (bypassProxy=true) => {}",
        serde_json::to_string_pretty(&tune).unwrap_or_default()
    );
    assert_eq!(tune["ok"], true);
    let probes = tune["data"]["probes"].as_array().expect("probes array");
    assert!(!probes.is_empty());
    let ok_count = probes.iter().filter(|p| p["ok"] == true).count();
    assert!(
        ok_count >= 1,
        "Expected at least one target reachable directly: {tune}"
    );
}

#[tokio::test]
#[ignore = "Live per-IP probe of FALLBACK_IMAGE_IPS over PTILO_DIRECT_BIND_INTERFACE (e.g. en0). Run with PTILO_DIRECT_LIVE_TEST=1"]
async fn live_fallback_image_ips_each_pinned() {
    if std::env::var("PTILO_DIRECT_LIVE_TEST").ok().as_deref() != Some("1") {
        eprintln!("Skipping live_fallback_image_ips_each_pinned");
        return;
    }
    let iface = std::env::var("PTILO_DIRECT_BIND_INTERFACE").unwrap_or_else(|_| "en0".into());
    let svc = VendorPixivService::with_db_path(std::path::Path::new(":memory:"))
        .expect("isolated live test db");
    let feed = svc
        .dispatch_json("feed.walkthrough", &json!({}))
        .await
        .expect("feed.walkthrough");
    fn collect_pximg(v: &serde_json::Value, out: &mut Vec<String>) {
        match v {
            serde_json::Value::String(s) if s.contains("i.pximg.net") => out.push(s.clone()),
            serde_json::Value::Array(a) => a.iter().for_each(|x| collect_pximg(x, out)),
            serde_json::Value::Object(o) => o.values().for_each(|x| collect_pximg(x, out)),
            _ => {}
        }
    }
    let mut urls = Vec::new();
    collect_pximg(&feed["data"]["items"], &mut urls);
    let image_url = urls
        .iter()
        .find(|u| u.contains("/img-original/"))
        .or_else(|| urls.iter().find(|u| u.contains("/img-master/")))
        .or_else(|| urls.first())
        .cloned()
        .expect("walkthrough must contain an i.pximg.net URL");
    let host = url::Url::parse(&image_url)
        .ok()
        .and_then(|u| u.host_str().map(str::to_owned))
        .unwrap_or_else(|| "i.pximg.net".into());
    eprintln!("sample image: {image_url}");
    let mut serving = Vec::new();
    let fallback = crate::direct_dns::FALLBACK_IMAGE_IPS;
    let probe_ips: Vec<String> = fallback
        .iter()
        .map(|s| s.to_string())
        .chain((151..=160).map(|n| format!("210.140.139.{n}")))
        .collect();
    for ip_str in &probe_ips {
        let ip: std::net::IpAddr = ip_str.parse().expect("fallback ip");
        let tls = crate::direct_tls_config::build_no_sni_tls_config_http1(true);
        #[allow(unused_mut)]
        let mut builder = reqwest::Client::builder()
            .no_proxy()
            .http1_only()
            .tls_backend_preconfigured(tls)
            .resolve(&host, std::net::SocketAddr::new(ip, 443))
            .connect_timeout(std::time::Duration::from_secs(6))
            .timeout(std::time::Duration::from_secs(20));
        #[cfg(any(target_os = "macos", target_os = "linux", target_os = "android"))]
        {
            builder = builder.interface(&iface);
        }
        let client = builder.build().expect("client");
        let outcome = match client
            .get(&image_url)
            .header(
                reqwest::header::REFERER,
                crate::direct_tls_config::PIXIV_REFERER,
            )
            .header(
                reqwest::header::USER_AGENT,
                crate::direct_tls_config::DEFAULT_PIXIV_UA,
            )
            .send()
            .await
        {
            Ok(resp) => {
                let code = resp.status().as_u16();
                match resp.bytes().await {
                    Ok(b) => {
                        let magic = b.starts_with(&[0xFF, 0xD8, 0xFF])
                            || b.starts_with(b"\x89PNG\r\n\x1a\n")
                            || b.starts_with(b"GIF8")
                            || (b.len() >= 12 && &b[0..4] == b"RIFF" && &b[8..12] == b"WEBP");
                        if code == 200 && magic && b.len() > 500 {
                            serving.push(ip_str.clone());
                        }
                        format!("HTTP {code}, {} bytes, image_magic={magic}", b.len())
                    }
                    Err(e) => format!("HTTP {code}, body ERR {e}"),
                }
            }
            Err(e) => format!("ERR {e:?}").chars().take(160).collect(),
        };
        eprintln!("[{iface}] {ip_str:<16} => {outcome}");
    }
    eprintln!("serving real image: {serving:?}");
    assert!(
        serving.iter().any(|s| fallback.contains(&s.as_str())),
        "No fallback image IP served a real image over {iface}"
    );
}

#[test]
fn image_fallback_chain_is_multi_source_ordered_and_excludes_421_range() {
    let ips = crate::direct_dns::static_fallback_ips("i.pximg.net");
    let s: Vec<String> = ips.iter().map(|ip| ip.to_string()).collect();
    // pixez first, then pixiv-shaft, then pipixiv.
    assert_eq!(
        &s[..3],
        &["210.140.139.133", "210.140.139.134", "210.140.139.131"]
    );
    assert!(s.len() >= 10, "multi-fallback chain expected, got {s:?}");
    let mut dedup = s.clone();
    dedup.sort();
    dedup.dedup();
    assert_eq!(dedup.len(), s.len(), "duplicate IPs in chain");
    for ip in &s {
        let last: u8 = ip.rsplit('.').next().unwrap().parse().unwrap();
        assert!(
            !(151..=160).contains(&last),
            "{ip} is in the No-SNI 421 range"
        );
    }
    assert_eq!(crate::direct_dns::static_fallback_ips("s.pximg.net"), ips);
}

#[test]
fn image_origin_filter_drops_poisoned_doh_answers() {
    use std::net::IpAddr;
    let input: Vec<IpAddr> = [
        "66.220.149.32",
        "210.140.139.133",
        "104.18.10.118",
        "210.140.139.150",
    ]
    .iter()
    .map(|s| s.parse().unwrap())
    .collect();
    let out = crate::direct_dns::filter_pixiv_image_origin_ips(input);
    let s: Vec<String> = out.iter().map(|ip| ip.to_string()).collect();
    assert_eq!(s, vec!["210.140.139.133", "210.140.139.150"]);
    let poisoned: Vec<IpAddr> = vec!["66.220.149.32".parse().unwrap()];
    assert!(crate::direct_dns::filter_pixiv_image_origin_ips(poisoned).is_empty());
}
