use std::sync::Arc;
use std::sync::atomic::{AtomicU64, Ordering};
use std::time::Instant;

use pixiv_client::{ClientConfig, Config, PixivApi, PixivError};
use ptilo_contracts::PtiloError;
use serde_json::json;
use tokio::sync::{RwLock, RwLockReadGuard, RwLockWriteGuard};

use crate::direct_config::{
    APP_API_HOST, DesktopProxyType, OAUTH_HOST, PixivNetworkTarget, rewrite_app_api_base,
};
use crate::direct_tls::{PixivDirectTransport, extract_ech_rejection};
use crate::direct_tuner::{
    RouteTier, TransportFailureKind, classify_reqwest_error, is_failover_eligible,
};
use crate::local_store::LocalEngine;
use crate::service::{current_unix_ms, map_pixiv_error};

pub(crate) struct PixivSession {
    config: Config,
    client_config: ClientConfig,
    transport: Arc<PixivDirectTransport>,
    is_local_test_host: bool,
    state: RwLock<SessionState>,
    revision: AtomicU64,
}

struct SessionState {
    api: PixivApi,
    loaded: bool,
    // Only explicit account changes invalidate a retry; a concurrent refresh does not.
    account_epoch: u64,
    applied_network_version: u64,
    applied_transport_version: u64,
    applied_ech_generation: u64,
    applied_api_tier: RouteTier,
    applied_auth_tier: RouteTier,
}

impl PixivSession {
    pub fn new(
        config: Config,
        client_config: ClientConfig,
        transport: Arc<PixivDirectTransport>,
    ) -> Self {
        let is_local_test_host = config.host.starts_with("http://127.0.0.1")
            || config.host.starts_with("http://localhost");
        let api = PixivApi::with_config(config.clone(), client_config.clone());
        Self {
            config,
            client_config,
            transport,
            is_local_test_host,
            state: RwLock::new(SessionState {
                api,
                loaded: false,
                account_epoch: 0,
                applied_network_version: 0,
                applied_transport_version: 0,
                applied_ech_generation: 0,
                applied_api_tier: RouteTier::EchFront,
                applied_auth_tier: RouteTier::EchFront,
            }),
            revision: AtomicU64::new(0),
        }
    }

    pub fn revision(&self) -> u64 {
        self.revision.load(Ordering::Acquire)
    }

    async fn build_api_for(
        &self,
        local: &LocalEngine,
    ) -> Result<(PixivApi, u64, u64, u64, RouteTier, RouteTier), PtiloError> {
        if self.is_local_test_host {
            return Ok((
                PixivApi::with_config(self.config.clone(), self.client_config.clone()),
                0,
                0,
                0,
                RouteTier::DirectSystem,
                RouteTier::DirectSystem,
            ));
        }
        let mut cfg = local.load_effective_network_config();
        if let Some(proxy) = &self.client_config.proxy
            && !(cfg.direct_connect && cfg.bypass_system_proxy)
            && cfg.explicit_proxy_url().is_none()
        {
            let lower = proxy.to_ascii_lowercase();
            cfg.desktop_proxy_type = if lower.starts_with("socks") {
                DesktopProxyType::Socks5
            } else {
                DesktopProxyType::Http
            };
            cfg.desktop_proxy_host = proxy.clone();
            cfg.desktop_proxy_port = 1;
        }

        let net_ver = local.network_settings_version();
        let trans_ver = self.transport.settings_version();
        let (api_client, _, api_gen, api_tier) = self
            .transport
            .client_for_best_tier(PixivNetworkTarget::AppApi, &cfg, false)
            .await?;
        let (auth_client, _, auth_gen, auth_tier) = self
            .transport
            .client_for_best_tier(PixivNetworkTarget::OAuth, &cfg, false)
            .await?;
        let api_override = rewrite_app_api_base(APP_API_HOST, &cfg.app_api_proxy);
        let auth_override = rewrite_app_api_base(OAUTH_HOST, &cfg.app_api_proxy);
        let api = PixivApi::with_clients(
            self.config.clone(),
            api_client,
            auth_client,
            api_override,
            auth_override,
        );
        Ok((
            api,
            net_ver,
            trans_ver,
            api_gen.max(auth_gen),
            api_tier,
            auth_tier,
        ))
    }

    async fn sync_active_account(api: &PixivApi, local: &LocalEngine) -> Result<(), PtiloError> {
        if let Some(account) = local.load_active_account()?
            && (!account.access_token.trim().is_empty()
                || !account.refresh_token.trim().is_empty())
        {
            api.set_auth(
                &account.access_token,
                &account.refresh_token,
                account.user_id,
            )
            .await;
        }
        Ok(())
    }

    async fn prepared(
        &self,
        local: &LocalEngine,
    ) -> Result<RwLockReadGuard<'_, SessionState>, PtiloError> {
        loop {
            let state = self.state.read().await;
            let stale_transport = !self.is_local_test_host
                && (state.applied_network_version != local.network_settings_version()
                    || state.applied_transport_version != self.transport.settings_version()
                    || state.applied_ech_generation != self.transport.ech_generation());
            if state.loaded && !stale_transport {
                return Ok(state);
            }
            drop(state);

            let mut state = self.state.write().await;
            let stale_transport = !self.is_local_test_host
                && (state.applied_network_version != local.network_settings_version()
                    || state.applied_transport_version != self.transport.settings_version()
                    || state.applied_ech_generation != self.transport.ech_generation());
            if !state.loaded || stale_transport {
                if stale_transport
                    || state.applied_network_version == 0
                    || state.api.is_authenticated().await
                {
                    let (api, net_ver, trans_ver, ech_gen, api_tier, auth_tier) =
                        self.build_api_for(local).await?;
                    state.api = api;
                    state.applied_network_version = net_ver;
                    state.applied_transport_version = trans_ver;
                    state.applied_ech_generation = ech_gen;
                    state.applied_api_tier = api_tier;
                    state.applied_auth_tier = auth_tier;
                }
                Self::sync_active_account(&state.api, local).await?;
                state.loaded = true;
            }
        }
    }

    pub async fn inspect<T>(
        &self,
        local: &LocalEngine,
        op: impl AsyncFnOnce(&PixivApi) -> T,
    ) -> Result<T, PtiloError> {
        let state = self.prepared(local).await?;
        Ok(op(&state.api).await)
    }

    pub async fn mutate<T>(
        &self,
        local: &LocalEngine,
        op: impl AsyncFnOnce(&PixivApi) -> Result<T, PtiloError>,
    ) -> Result<T, PtiloError> {
        let mut state = self.state.write().await;
        let stale_transport = !self.is_local_test_host
            && (state.applied_network_version != local.network_settings_version()
                || state.applied_transport_version != self.transport.settings_version()
                || state.applied_ech_generation != self.transport.ech_generation());
        if stale_transport || state.applied_network_version == 0 {
            let (api, net_ver, trans_ver, ech_gen, api_tier, auth_tier) =
                self.build_api_for(local).await?;
            state.api = api;
            state.applied_network_version = net_ver;
            state.applied_transport_version = trans_ver;
            state.applied_ech_generation = ech_gen;
            state.applied_api_tier = api_tier;
            state.applied_auth_tier = auth_tier;
            Self::sync_active_account(&state.api, local).await?;
        }
        let result = op(&state.api).await;
        // Even a partially failed write must not leave the previous session in memory.
        state.loaded = false;
        state.account_epoch += 1;
        self.revision.fetch_add(1, Ordering::Release);
        result
    }

    pub async fn auth_with_refresh(
        &self,
        local: &LocalEngine,
        refresh_token: &str,
    ) -> Result<(u64, String, String), PtiloError> {
        let mut state = self.state.write().await;
        let mut ech_retried = false;
        let mut attempts = 0u8;
        loop {
            let (api, net_ver, trans_ver, ech_gen, api_tier, auth_tier) =
                self.build_api_for(local).await?;
            state.api = api;
            state.applied_network_version = net_ver;
            state.applied_transport_version = trans_ver;
            state.applied_ech_generation = ech_gen;
            state.applied_api_tier = api_tier;
            state.applied_auth_tier = auth_tier;

            let started = Instant::now();
            match state.api.auth(refresh_token).await {
                Ok(_) => {
                    if !self.is_local_test_host {
                        let ms = (started.elapsed().as_millis() as u64).max(1);
                        self.transport.tuner().record_success(
                            PixivNetworkTarget::OAuth,
                            auth_tier,
                            ms,
                        );
                    }
                    break;
                }
                Err(PixivError::Request(req_err)) if !self.is_local_test_host => {
                    let kind = classify_reqwest_error(&req_err);
                    if let TransportFailureKind::EchRejected(ref retry_configs) = kind
                        && !ech_retried
                    {
                        ech_retried = true;
                        self.transport
                            .handle_ech_rejection(retry_configs.clone())
                            .await;
                        continue;
                    }
                    let is_stall = matches!(kind, TransportFailureKind::Timeout);
                    self.transport.tuner().record_failure(
                        PixivNetworkTarget::OAuth,
                        auth_tier,
                        is_stall,
                        Some(req_err.to_string()),
                    );
                    attempts += 1;
                    // OAuth POST is non-idempotent: only fail over on delivery-proven UnsentTransport.
                    if attempts < 3 && is_failover_eligible(&kind, false) {
                        continue;
                    }
                    return Err(map_pixiv_error(PixivError::Request(req_err)));
                }
                Err(err) => return Err(map_pixiv_error(err)),
            }
        }

        let uid = state
            .api
            .user_id()
            .await
            .ok_or_else(|| PtiloError::Internal {
                message: "missing Pixiv account ID in OAuth response".into(),
            })?;
        let access = state.api.access_token().await.unwrap_or_default();
        let refresh = state
            .api
            .current_refresh_token()
            .await
            .unwrap_or_else(|| refresh_token.to_string());
        state.loaded = false;
        state.account_epoch += 1;
        self.revision.fetch_add(1, Ordering::Release);
        Ok((uid, access, refresh))
    }

    pub fn config(&self) -> &Config {
        &self.config
    }

    pub async fn call_authenticated<T>(
        &self,
        local: &LocalEngine,
        op: impl AsyncFn(&PixivApi) -> pixiv_client::Result<T>,
    ) -> Result<T, PtiloError> {
        self.call(local, async |api| {
            if !api.is_authenticated().await
                || api
                    .access_token()
                    .await
                    .is_none_or(|t| t.trim().is_empty())
            {
                return Err(PixivError::Status(reqwest::StatusCode::UNAUTHORIZED));
            }
            op(api).await
        })
        .await
    }

    pub async fn call<T>(
        &self,
        local: &LocalEngine,
        op: impl AsyncFn(&PixivApi) -> pixiv_client::Result<T>,
    ) -> Result<T, PtiloError> {
        let mut ech_retried = false;
        let mut failover_attempts = 0u8;
        let (state, attempted) = loop {
            let state = self.prepared(local).await?;
            let active_tier = state.applied_api_tier;
            let started = Instant::now();
            match op(&state.api).await {
                Ok(value) => {
                    if !self.is_local_test_host {
                        let ms = (started.elapsed().as_millis() as u64).max(1);
                        self.transport.tuner().record_success(
                            PixivNetworkTarget::AppApi,
                            active_tier,
                            ms,
                        );
                    }
                    return Ok(value);
                }
                Err(PixivError::Request(req_err)) if !self.is_local_test_host => {
                    let kind = classify_reqwest_error(&req_err);
                    if let TransportFailureKind::EchRejected(ref retry_configs) = kind
                        && !ech_retried
                    {
                        ech_retried = true;
                        drop(state);
                        self.transport
                            .handle_ech_rejection(retry_configs.clone())
                            .await;
                        {
                            let mut w = self.state.write().await;
                            w.loaded = false;
                        }
                        continue;
                    }
                    let is_stall = matches!(kind, TransportFailureKind::Timeout);
                    self.transport.tuner().record_failure(
                        PixivNetworkTarget::AppApi,
                        active_tier,
                        is_stall,
                        Some(req_err.to_string()),
                    );
                    failover_attempts += 1;
                    if failover_attempts < 3 && is_failover_eligible(&kind, false) {
                        drop(state);
                        {
                            let mut w = self.state.write().await;
                            w.loaded = false;
                            w.applied_network_version = 0;
                        }
                        continue;
                    }
                    return Err(map_pixiv_error(PixivError::Request(req_err)));
                }
                Err(error) if error.is_auth_error() => break (state, error),
                Err(error) => return Err(map_pixiv_error(error)),
            }
        };
        let epoch = state.account_epoch;
        let attempted_revision = self.revision();
        drop(state);

        let mut state = self.state.write().await;
        if epoch != state.account_epoch {
            // Do not reissue a request (potentially a write) for a different account.
            return Err(map_pixiv_error(attempted));
        }
        if self.revision() == attempted_revision {
            if state
                .api
                .current_refresh_token()
                .await
                .is_none_or(|t| t.trim().is_empty())
            {
                return Err(map_pixiv_error(attempted));
            }
            let user_id = state.api.user_id().await;
            let refreshed = async {
                let first_refresh = state.api.refresh_token().await;
                if let Err(PixivError::Request(ref req_err)) = first_refresh
                    && !self.is_local_test_host
                    && let Some(retry_configs) = extract_ech_rejection(req_err)
                {
                    self.transport.handle_ech_rejection(retry_configs).await;
                    let (api2, net_ver2, trans_ver2, ech_gen2, api_tier2, auth_tier2) =
                        self.build_api_for(local).await?;
                    let prev_access = state.api.access_token().await.unwrap_or_default();
                    let prev_refresh = state.api.current_refresh_token().await.unwrap_or_default();
                    if let Some(uid) = user_id {
                        api2.set_auth(&prev_access, &prev_refresh, uid).await;
                    }
                    state.api = api2;
                    state.applied_network_version = net_ver2;
                    state.applied_transport_version = trans_ver2;
                    state.applied_ech_generation = ech_gen2;
                    state.applied_api_tier = api_tier2;
                    state.applied_auth_tier = auth_tier2;
                    state.api.refresh_token().await.map_err(map_pixiv_error)?;
                } else {
                    first_refresh.map_err(map_pixiv_error)?;
                }
                let (Some(id), Some(access), Some(refresh)) = (
                    state.api.user_id().await.filter(|id| Some(*id) == user_id),
                    state
                        .api
                        .access_token()
                        .await
                        .filter(|token| !token.is_empty()),
                    state
                        .api
                        .current_refresh_token()
                        .await
                        .filter(|token| !token.is_empty()),
                ) else {
                    return Err(map_pixiv_error(PixivError::Auth(
                        "incomplete or mismatched refreshed session".into(),
                    )));
                };
                local.try_dispatch(
                    "auth.update_tokens",
                    &json!({
                        "userId": id, "accessToken": access, "refreshToken": refresh,
                        "expiresAt": current_unix_ms() + 3_600_000,
                    }),
                )?;
                Ok(())
            }
            .await;
            if let Err(error) = refreshed {
                state.loaded = false;
                state.account_epoch += 1;
                self.revision.fetch_add(1, Ordering::Release);
                return Err(error);
            }
            self.revision.fetch_add(1, Ordering::Release);
        }
        let state = RwLockWriteGuard::downgrade(state);
        op(&state.api).await.map_err(map_pixiv_error)
    }
}
