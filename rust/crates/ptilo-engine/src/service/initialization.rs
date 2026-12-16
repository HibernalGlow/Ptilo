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

    pub fn with_local_engine(local: LocalEngine) -> Self {
        Self::with_config(local, Config::default(), ClientConfig::default())
    }

    pub fn with_freya_layout(layout: &freya_core::FreyaLayout) -> Result<Self, PtiloError> {
        let local = LocalEngine::open_with_paths(
            &layout.ptilo_rust_db_path(),
            &layout.shared_ptilo_dictionaries_dir(),
            &layout.ptilo_tag_user_db_path(),
            &layout.ptilo_agent_ops_db_path(),
        )?;
        Ok(Self::with_config(
            local,
            Config::default(),
            ClientConfig::default(),
        ))
    }

    pub fn with_in_memory() -> Result<Self, PtiloError> {
        Ok(Self::with_config(
            LocalEngine::open_in_memory()?,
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
        let telegram = TelegramService::new_with_cache(
            if cfg!(target_os = "android") {
                // Enabled only from the host-provided private fallback in initialize_service_at.
                Path::new(":memory:")
            } else {
                local.database_path()
            },
            Arc::clone(&local.social_cache),
        );
        Self {
            web: PixivWebReads::new(&config, &client_config, Arc::clone(&transport)),
            session: PixivSession::new(config, client_config, Arc::clone(&transport)),
            transport,
            local,
            cache: Arc::new(ResponseCache::new()),
            media: Arc::new(MediaPipeline::new()),
            telegram,
        }
    }
}
