use std::net::{IpAddr, SocketAddr};
use std::sync::Arc;
use std::time::Duration;

use ptilo_contracts::PtiloError;
use reqwest::dns::{Addrs, Name, Resolve, Resolving};
use reqwest::redirect::Policy;

use crate::direct_tls::build_standard_tls_config;

pub(super) fn fake_ip(ip: IpAddr) -> bool {
    matches!(ip.to_canonical(), IpAddr::V4(v4) if super::is_fake_tun_ipv4(v4))
}

// DoH bootstrap cannot recursively query DoH. Reject fake-only answers immediately
// so the caller can try the next endpoint instead of waiting for TCP to time out.
struct BootstrapResolver;

impl Resolve for BootstrapResolver {
    fn resolve(&self, name: Name) -> Resolving {
        Box::pin(async move {
            let mut addresses = tokio::net::lookup_host((name.as_str().to_owned(), 0))
                .await?
                .filter(|a| !fake_ip(a.ip()))
                .peekable();
            if addresses.peek().is_none() {
                return Err(std::io::Error::new(
                    std::io::ErrorKind::NotFound,
                    "No direct address for DoH server",
                )
                .into());
            }
            Ok(Box::new(addresses) as Addrs)
        })
    }
}

pub fn build_doh_bootstrap_client(
    bind_interface: Option<&str>,
) -> Result<reqwest::Client, PtiloError> {
    let mut builder = reqwest::Client::builder()
        .no_proxy()
        .https_only(true)
        .redirect(Policy::none())
        .connect_timeout(Duration::from_secs(4))
        .timeout(Duration::from_secs(5))
        .tls_backend_preconfigured(build_standard_tls_config());

    // Pre-pin known Cloudflare DoH domain if someone configures its hostname.
    if let (Ok(a), Ok(b)) = (
        "104.16.248.249:443".parse::<SocketAddr>(),
        "104.16.249.249:443".parse::<SocketAddr>(),
    ) {
        builder = builder.resolve_to_addrs("1dot1dot1dot1.cloudflare-dns.com", &[a, b]);
    }

    if bind_interface.is_some() {
        builder = builder.dns_resolver(Arc::new(BootstrapResolver));
    }
    builder = crate::direct_config::interface::bind(builder, bind_interface);

    builder.build().map_err(|e| PtiloError::Internal {
        message: format!("failed to build DoH bootstrap client: {e}"),
    })
}

#[test]
fn rejects_fake_addresses_without_filtering_real_dns_servers() {
    assert!(fake_ip("198.18.7.92".parse().unwrap()));
    assert!(fake_ip("::ffff:198.19.1.2".parse().unwrap()));
    assert!(!fake_ip("223.5.5.5".parse().unwrap()));
    assert!(!fake_ip("2606:4700:4700::1111".parse().unwrap()));
}
