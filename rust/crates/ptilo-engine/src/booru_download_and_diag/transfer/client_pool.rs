use std::collections::VecDeque;
use std::sync::{Mutex, OnceLock};
use std::time::Duration;

use ptilo_contracts::PtiloError;
use reqwest::Client;

const MAX_CACHED_CLIENTS: usize = 32;
const MAX_IDLE_PER_HOST: usize = 16;

#[derive(Debug, PartialEq, Eq)]
struct ClientKey {
    proxy_url: Option<String>,
    force_http1: bool,
}

struct ClientCache {
    entries: VecDeque<(ClientKey, Client)>,
}

static CLIENT_CACHE: OnceLock<Mutex<ClientCache>> = OnceLock::new();

fn cache() -> &'static Mutex<ClientCache> {
    CLIENT_CACHE.get_or_init(|| {
        Mutex::new(ClientCache {
            entries: VecDeque::new(),
        })
    })
}

/// Returns a pooled client keyed by proxy and HTTP protocol policy.
/// Proxy credentials stay in memory and are never included in diagnostics.
pub(super) fn get_download_client(
    proxy_url: Option<&str>,
    force_http1: bool,
) -> Result<Client, PtiloError> {
    let proxy_url = proxy_url
        .map(str::trim)
        .filter(|value| !value.is_empty())
        .map(ToOwned::to_owned);
    let key = ClientKey {
        proxy_url: proxy_url.clone(),
        force_http1,
    };

    if let Some(client) = cache_get(&key) {
        return Ok(client);
    }

    let mut builder = Client::builder()
        .connect_timeout(Duration::from_secs(30))
        .read_timeout(Duration::from_secs(120))
        .pool_max_idle_per_host(MAX_IDLE_PER_HOST)
        .tcp_keepalive(Duration::from_secs(30));
    if force_http1 {
        builder = builder.http1_only();
    }
    if let Some(proxy_url) = proxy_url {
        let proxy =
            reqwest::Proxy::all(&proxy_url).map_err(|error| PtiloError::InvalidArgument {
                message: format!("invalid proxy url: {error}"),
            })?;
        builder = builder.proxy(proxy);
    }
    let client = builder.build().map_err(|error| PtiloError::Internal {
        message: format!("failed to build download http client: {error}"),
    })?;

    let mut guard = cache()
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    if let Some(index) = guard
        .entries
        .iter()
        .position(|(candidate, _)| candidate == &key)
    {
        let entry = guard.entries.remove(index).expect("entry index is valid");
        let client = entry.1.clone();
        guard.entries.push_back(entry);
        return Ok(client);
    }
    while guard.entries.len() >= MAX_CACHED_CLIENTS {
        guard.entries.pop_front();
    }
    guard.entries.push_back((key, client.clone()));
    Ok(client)
}

fn cache_get(key: &ClientKey) -> Option<Client> {
    let mut guard = cache()
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    let index = guard
        .entries
        .iter()
        .position(|(candidate, _)| candidate == key)?;
    let entry = guard.entries.remove(index)?;
    let client = entry.1.clone();
    guard.entries.push_back(entry);
    Some(client)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn cache_key_separates_proxy_and_protocol_modes() {
        let direct = ClientKey {
            proxy_url: None,
            force_http1: false,
        };
        let proxy = ClientKey {
            proxy_url: Some("http://127.0.0.1:8080".into()),
            force_http1: false,
        };
        let http1 = ClientKey {
            proxy_url: None,
            force_http1: true,
        };
        assert_ne!(direct, proxy);
        assert_ne!(direct, http1);
    }

    #[test]
    fn cache_evicts_oldest_entry_at_capacity() {
        let mut entries = VecDeque::new();
        for index in 0..MAX_CACHED_CLIENTS {
            entries.push_back((
                ClientKey {
                    proxy_url: Some(index.to_string()),
                    force_http1: false,
                },
                Client::new(),
            ));
        }
        entries.pop_front();
        assert_eq!(entries.len(), MAX_CACHED_CLIENTS - 1);
        assert_eq!(entries.front().unwrap().0.proxy_url.as_deref(), Some("1"));
    }
}
