use super::*;

impl VendorPixivService {
    pub(crate) fn external_site_credentials(
        &self,
        params: &Value,
        source_id: &str,
    ) -> crate::external_sites::ExternalSiteCredentials {
        let mut creds = crate::external_sites::ExternalSiteCredentials::from_params(params);
        let _ = self.local.with_conn(|c| {
            crate::external_sites::bulk_and_challenge::merge_stored_session_into_credentials(
                c, source_id, &mut creds,
            );
            Ok(())
        });
        let network = self.local.load_effective_network_config();
        let source_key = ptilo_network::normalize_source_id(source_id);

        // Pixiv keeps its existing target-specific transport paths. This helper
        // is also used by the legacy Pixiv web-tag lookup, so do not feed that
        // request through the new external-site policy client.
        if source_key == "pixiv" {
            if creds.proxy_url.trim().is_empty() {
                creds.proxy_url = network.explicit_proxy_url().unwrap_or_default();
            }
            return creds;
        }

        let policy = network.site_network_policy(&source_key);
        // Every external-site request receives an effective profile. Unconfigured
        // sites resolve to their compatibility default, while saved profiles stay
        // isolated by normalized source ID.
        creds.proxy_url = match policy.mode {
            ptilo_network::DirectTransportMode::SystemProxy
            | ptilo_network::DirectTransportMode::LegacyJvmFallback => {
                if creds.proxy_url.trim().is_empty() {
                    network.explicit_proxy_url().unwrap_or_default()
                } else {
                    creds.proxy_url
                }
            }
            ptilo_network::DirectTransportMode::RustRhttpDirect
            | ptilo_network::DirectTransportMode::CustomProxy => String::new(),
        };
        creds.network_policy = Some(policy);
        creds
    }
}
