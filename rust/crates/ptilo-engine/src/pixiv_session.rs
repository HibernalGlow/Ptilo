use std::sync::atomic::{AtomicU64, Ordering};

use pixiv_client::{ClientConfig, Config, PixivApi, PixivError};
use ptilo_contracts::PtiloError;
use serde_json::json;
use tokio::sync::{RwLock, RwLockReadGuard};

use crate::local_store::LocalEngine;
use crate::service::{current_unix_ms, map_pixiv_error};

pub(crate) struct PixivSession {
    config: Config,
    client_config: ClientConfig,
    state: RwLock<SessionState>,
    revision: AtomicU64,
}

struct SessionState {
    api: PixivApi,
    loaded: bool,
    // Only explicit account changes invalidate a retry; a concurrent refresh does not.
    account_epoch: u64,
}

impl PixivSession {
    pub fn new(config: Config, client_config: ClientConfig) -> Self {
        let api = PixivApi::with_config(config.clone(), client_config.clone());
        Self {
            config,
            client_config,
            state: RwLock::new(SessionState {
                api,
                loaded: false,
                account_epoch: 0,
            }),
            revision: AtomicU64::new(0),
        }
    }

    pub fn revision(&self) -> u64 {
        self.revision.load(Ordering::Acquire)
    }

    async fn prepared(
        &self,
        local: &LocalEngine,
    ) -> Result<RwLockReadGuard<'_, SessionState>, PtiloError> {
        loop {
            let state = self.state.read().await;
            if state.loaded {
                return Ok(state);
            }
            drop(state);
            let mut state = self.state.write().await;
            if !state.loaded {
                if let Some(account) = local.load_active_account()?
                    && !account.access_token.trim().is_empty()
                {
                    state
                        .api
                        .set_auth(
                            &account.access_token,
                            &account.refresh_token,
                            account.user_id,
                        )
                        .await;
                } else if state.api.is_authenticated().await {
                    // Upstream has no clear_auth; replace the client so a removed account
                    // can never authorize another request.
                    state.api =
                        PixivApi::with_config(self.config.clone(), self.client_config.clone());
                }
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
        op: impl AsyncFnOnce(&PixivApi) -> Result<T, PtiloError>,
    ) -> Result<T, PtiloError> {
        let mut state = self.state.write().await;
        let result = op(&state.api).await;
        // Even a partially failed write must not leave the previous session in memory.
        state.loaded = false;
        state.account_epoch += 1;
        self.revision.fetch_add(1, Ordering::Release);
        result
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
            if !api.is_authenticated().await {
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
        let state = self.prepared(local).await?;
        let attempted = match op(&state.api).await {
            Ok(value) => return Ok(value),
            Err(error) if error.is_auth_error() => error,
            Err(error) => return Err(map_pixiv_error(error)),
        };
        let epoch = state.account_epoch;
        let attempted_revision = self.revision();
        let access = state.api.access_token().await;
        drop(state);

        let mut state = self.state.write().await;
        if epoch != state.account_epoch {
            // Do not reissue a request (potentially a write) for a different account.
            return Err(map_pixiv_error(attempted));
        }
        if self.revision() == attempted_revision {
            if access.is_none()
                || state
                    .api
                    .current_refresh_token()
                    .await
                    .is_none_or(|t| t.trim().is_empty())
            {
                return Err(map_pixiv_error(attempted));
            }
            let user_id = state.api.user_id().await;
            let refreshed = async {
                state.api.refresh_token().await.map_err(map_pixiv_error)?;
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

use tokio::sync::RwLockWriteGuard;
