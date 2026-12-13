//! On macOS a TUN can own more-specific routes even with HTTP proxies disabled.
//! Use the first active Ethernet/Wi-Fi interface in SystemConfiguration service order.

#[cfg(target_os = "macos")]
mod macos {
    use std::process::Command;
    use std::sync::Mutex;
    use std::time::{Duration, Instant};

    static CACHE: Mutex<Option<(Instant, Option<String>)>> = Mutex::new(None);

    fn physical_interface(nwi: &str) -> Option<String> {
        let names = nwi
            .lines()
            .find_map(|line| line.trim().strip_prefix("Network interfaces:"))?;
        names
            .split_whitespace()
            .find(|name| {
                name.strip_prefix("en")
                    .is_some_and(|n| !n.is_empty() && n.bytes().all(|c| c.is_ascii_digit()))
            })
            .map(str::to_owned)
    }

    pub(crate) fn primary() -> Option<String> {
        let mut cache = CACHE.lock().ok()?;
        if let Some((checked, name)) = cache.as_ref()
            && checked.elapsed() < Duration::from_secs(30)
        {
            return name.clone();
        }
        let name = Command::new("/usr/sbin/scutil")
            .arg("--nwi")
            .env("LC_ALL", "C")
            .output()
            .ok()
            .filter(|out| out.status.success())
            .and_then(|out| physical_interface(&String::from_utf8_lossy(&out.stdout)));
        *cache = Some((Instant::now(), name.clone()));
        name
    }

    pub(crate) fn invalidate() {
        if let Ok(mut cache) = CACHE.lock() {
            *cache = None;
        }
    }

    #[test]
    fn skips_tunnels_and_respects_service_order() {
        assert_eq!(
            physical_interface("Network interfaces: utun5 en10 en0").as_deref(),
            Some("en10")
        );
        assert_eq!(physical_interface("Network interfaces: utun3 lo0 en"), None);
    }
}

#[cfg(target_os = "macos")]
pub(crate) use macos::{invalidate, primary};

#[cfg(not(target_os = "macos"))]
pub(crate) fn primary() -> Option<String> {
    None
}

#[cfg(not(target_os = "macos"))]
pub(crate) fn invalidate() {}

pub(crate) fn bind(
    builder: reqwest::ClientBuilder,
    interface: Option<&str>,
) -> reqwest::ClientBuilder {
    #[cfg(any(
        target_os = "android",
        target_os = "fuchsia",
        target_os = "illumos",
        target_os = "ios",
        target_os = "linux",
        target_os = "macos",
        target_os = "solaris",
        target_os = "tvos",
        target_os = "visionos",
        target_os = "watchos"
    ))]
    if let Some(name) = interface.map(str::trim).filter(|name| !name.is_empty()) {
        return builder.interface(name);
    }
    let _ = interface;
    builder
}
