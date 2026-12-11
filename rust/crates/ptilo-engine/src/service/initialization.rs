use pixiv_client::{ClientConfig, Config};
use std::path::Path;

use super::*;

impl Default for VendorPixivService {
    fn default() -> Self {
        Self::new()
    }
}

impl VendorPixivService {
    pub fn new() -> Self {
        Self::with_config(
            LocalEngine::new(),
            Config::default(),
            ClientConfig::default(),
        )
    }

    pub fn with_db_path(db_path: &Path) -> Result<Self, PtiloError> {
        Ok(Self::with_config(
            LocalEngine::open(db_path)?,
            Config::default(),
            ClientConfig::default(),
        ))
    }

    pub fn with_proxy(proxy_url: Option<String>) -> Self {
        let client_config = ClientConfig {
            proxy: proxy_url,
            ..Default::default()
        };
        Self::with_config(LocalEngine::new(), Config::default(), client_config)
    }

    pub(crate) fn with_config(
        local: LocalEngine,
        config: Config,
        client_config: ClientConfig,
    ) -> Self {
        let transport = Arc::new(PixivDirectTransport::new());
        Self {
            web: PixivWebReads::new(&config, &client_config, Arc::clone(&transport)),
            session: PixivSession::new(config, client_config, Arc::clone(&transport)),
            transport,
            local,
            cache: Arc::new(ResponseCache::new()),
            media: Arc::new(MediaPipeline::new()),
        }
    }
}
