use std::collections::BTreeMap;

use ptilo_network::SourceNetworkPolicy;

pub fn parse_site_network_policies(raw: &str) -> BTreeMap<String, SourceNetworkPolicy> {
    let Ok(value) = serde_json::from_str::<serde_json::Value>(raw) else {
        return BTreeMap::new();
    };
    let Some(profiles) = value.as_object() else {
        return BTreeMap::new();
    };

    let mut policies = BTreeMap::new();
    for (source_key, raw_policy) in profiles {
        let source_id = ptilo_network::normalize_source_id(source_key);
        if source_id.is_empty() {
            continue;
        }
        let Ok(policy) = serde_json::from_value::<SourceNetworkPolicy>(raw_policy.clone()) else {
            continue;
        };
        let policy = SourceNetworkPolicy {
            source_id: source_id.clone(),
            ..policy
        }
        .normalized();
        policies.insert(source_id, policy);
    }
    policies
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::direct_config::EffectiveNetworkConfig;

    #[test]
    fn network_settings_are_isolated_by_normalized_source_id() {
        let raw = serde_json::json!({
            " Danbooru ": {
                "sourceId": "ignored-value",
                "mode": "custom_proxy",
                "proxyUrl": "socks5h://127.0.0.1:1080",
                "hostOverrides": {"CDN.DANBOORU.DONMAI.US.": ["192.0.2.4"]}
            },
            "gelbooru": {
                "sourceId": "gelbooru",
                "mode": "rust_rhttp_direct",
                "proxyUrl": null
            },
            "invalid": {"mode": 42},
            "": {"mode": "custom_proxy"}
        })
        .to_string();
        let cfg = EffectiveNetworkConfig::from_kv_map(&std::collections::HashMap::from([
            ("network.sitePolicies".to_string(), raw),
            ("network.appApiMode".to_string(), "ENHANCED".to_string()),
        ]));

        let danbooru = cfg.site_network_policy(" DANBOORU ");
        assert_eq!(danbooru.source_id, "danbooru");
        assert_eq!(
            danbooru.mode,
            ptilo_network::DirectTransportMode::CustomProxy
        );
        assert_eq!(
            danbooru.proxy_url.as_deref(),
            Some("socks5h://127.0.0.1:1080")
        );
        assert_eq!(
            danbooru.host_overrides.get("cdn.danbooru.donmai.us"),
            Some(&vec!["192.0.2.4".to_string()])
        );

        let gelbooru = cfg.site_network_policy("gelbooru");
        assert_eq!(
            gelbooru.mode,
            ptilo_network::DirectTransportMode::RustRhttpDirect
        );
        assert!(gelbooru.proxy_url.is_none());
        assert!(gelbooru.host_overrides.is_empty());

        let default_site = cfg.site_network_policy("new-site");
        assert_eq!(
            default_site.mode,
            ptilo_network::DirectTransportMode::SystemProxy
        );
        assert!(!default_site.enable_ech);
        assert_eq!(
            cfg.app_api_mode,
            crate::direct_config::PixivNetworkMode::Enhanced
        );
    }

    #[test]
    fn malformed_profile_json_falls_back_without_affecting_other_profiles() {
        let parsed = parse_site_network_policies(
            r#"{"valid":{"mode":"custom_proxy"},"broken":{"mode":false}}"#,
        );
        assert_eq!(parsed.len(), 1);
        assert_eq!(parsed["valid"].source_id, "valid");
    }
}
