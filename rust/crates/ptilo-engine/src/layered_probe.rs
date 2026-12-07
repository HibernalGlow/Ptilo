//! Parfait-style 5-layer connectivity probe with actionable setting recommendations.

use std::net::SocketAddr;
use std::time::{Duration, Instant};

use serde_json::{Value, json};
use tokio::net::TcpStream;
use tokio::time::timeout;

use crate::direct_config::{APP_API_HOST, EffectiveNetworkConfig, PixivNetworkTarget};
use crate::direct_tls::PixivDirectTransport;
use crate::image_router::ImageHostRouter;

pub async fn run_layered_connectivity_probe(
    transport: &PixivDirectTransport,
    router: &ImageHostRouter,
    cfg: &EffectiveNetworkConfig,
    include_image_race: bool,
) -> Value {
    let t1 = Instant::now();
    let sys_dns_ips: Vec<String> = match timeout(
        Duration::from_secs(4),
        tokio::net::lookup_host((APP_API_HOST, 443)),
    )
    .await
    {
        Ok(Ok(addrs)) => addrs.map(|a| a.ip().to_string()).collect(),
        _ => Vec::new(),
    };
    let sys_dns_ms = t1.elapsed().as_millis() as u64;
    let sys_dns_ok = !sys_dns_ips.is_empty();

    let t2 = Instant::now();
    let doh_diag = transport
        .dns()
        .resolve_doh_diagnostic(
            APP_API_HOST,
            cfg.doh_endpoint.as_deref(),
            cfg.direct_connect,
            cfg.bind_interface.as_deref(),
        )
        .await;
    let ech_ok = transport.dns().get_ech_config(cfg).await.is_ok();
    let doh_ms = t2.elapsed().as_millis() as u64;

    let t3 = Instant::now();
    let tcp_target_ip = doh_diag
        .ips
        .first()
        .or_else(|| sys_dns_ips.first())
        .cloned();
    let tcp_ok = if let Some(ref ip_str) = tcp_target_ip
        && let Ok(ip) = ip_str.parse()
    {
        let addr = SocketAddr::new(ip, 443);
        matches!(
            timeout(Duration::from_secs(4), TcpStream::connect(addr)).await,
            Ok(Ok(_))
        )
    } else {
        false
    };
    let tcp_ms = t3.elapsed().as_millis() as u64;

    let t4 = Instant::now();
    let (tls_ok, tls_label, tls_detail) =
        match transport.client_for(PixivNetworkTarget::AppApi, cfg, false).await {
            Ok((client, label, _)) => match client
                .get(format!("https://{APP_API_HOST}/v1/walkthrough/illusts"))
                .timeout(Duration::from_secs(8))
                .send()
                .await
            {
                Ok(resp) => (
                    resp.status().is_success(),
                    label,
                    format!("HTTP {}", resp.status().as_u16()),
                ),
                Err(e) => (false, label, e.to_string()),
            },
            Err(e) => (false, "unavailable".to_string(), e.to_string()),
        };
    let tls_ms = t4.elapsed().as_millis() as u64;

    let image_race = if include_image_race {
        Some(
            router
                .race_candidates(
                    transport,
                    cfg,
                    "https://i.pximg.net/img-master/img/2023/01/01/00/00/00/104122245_p0_master1200.jpg",
                )
                .await,
        )
    } else {
        None
    };

    let recommendation = if !doh_diag.ok && !sys_dns_ok {
        "当前网络无法解析 Pixiv 域名，请检查网络连接或切换自定义 DoH 节点。"
    } else if !doh_diag.ok && sys_dns_ok {
        "DoH 解析失败但系统 DNS 可用，建议检查防火墙/代理设置或切换阿里云 DoH (223.5.5.5)。"
    } else if !tcp_ok {
        "域名已解析但 TCP 443 不可达，当前运营商可能封锁了目标 IP，建议启用代理或配置 AppAPI 反代。"
    } else if !tls_ok && !ech_ok {
        "TCP 连通正常但 ECH 公钥拉取失败，建议确认安全 DNS 已开启，或切换为代理模式。"
    } else if !tls_ok {
        "TCP 连通但 TLS 握手被干扰，建议开启「免代理直连 + ECH 增强模式」或启用系统代理。"
    } else {
        "各层连通正常；建议将图片源设为「自动 (AUTO)」以自动择优最快线路。"
    };

    json!({
        "ok": doh_diag.ok && tcp_ok && tls_ok,
        "recommendation": recommendation,
        "layers": [
            {
                "layer": "system_dns",
                "title": "系统 DNS 解析",
                "ok": sys_dns_ok,
                "latencyMs": sys_dns_ms,
                "ips": sys_dns_ips,
            },
            {
                "layer": "doh_ech",
                "title": "DoH 解析与 ECH 公钥",
                "ok": doh_diag.ok && ech_ok,
                "latencyMs": doh_ms,
                "endpoint": doh_diag.endpoint_used,
                "ips": doh_diag.ips,
                "echReady": ech_ok,
            },
            {
                "layer": "tcp_connect",
                "title": "TCP 443 连通性",
                "ok": tcp_ok,
                "latencyMs": tcp_ms,
                "targetIp": tcp_target_ip,
            },
            {
                "layer": "tls_handshake",
                "title": "TLS / ECH 握手与 AppAPI",
                "ok": tls_ok,
                "latencyMs": tls_ms,
                "transport": tls_label,
                "detail": tls_detail,
            }
        ],
        "imageRace": image_race,
    })
}
