use super::*;

impl VendorPixivService {
    pub(super) fn external_site_credentials(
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
        if creds.proxy_url.trim().is_empty() {
            creds.proxy_url = self
                .local
                .load_effective_network_config()
                .explicit_proxy_url()
                .unwrap_or_default();
        }
        creds
    }
}
