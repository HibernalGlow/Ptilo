use super::*;

// Platform vault values are scoped to this request. Never persist them in sync config.
fn token(params: &Value, secrets: &mut crate::cloud_and_oauth::SyncSecrets) {
    if let Some(tok) = params["githubToken"].as_str() {
        secrets.github_token = tok.trim().to_string();
    }
}

impl VendorPixivService {
    pub(super) async fn cloud_sync(
        &self,
        method: &str,
        params: &Value,
    ) -> Result<Value, PtiloError> {
        match method {
            "sync.test" => {
                let (mut cfg, mut secrets, _) = self.local.load_sync_state()?;
                if let Some(draft) = params["draft"].as_object() {
                    let changed = ["webDavUrl", "webDavUsername"]
                        .iter()
                        .any(|key| draft.get(*key).is_some_and(|v| *v != cfg[*key]));
                    if changed {
                        secrets.webdav_password.clear();
                    }
                    for key in [
                        "provider",
                        "webDavUrl",
                        "webDavUsername",
                        "webDavRemotePath",
                        "githubRepo",
                        "githubBranch",
                        "githubFilePath",
                        "githubUseCli",
                    ] {
                        if let Some(v) = draft.get(key) {
                            cfg[key] = v.clone();
                        }
                    }
                    if let Some(password) = draft.get("webDavPassword").and_then(Value::as_str) {
                        secrets.webdav_password = password.to_string();
                    }
                }
                token(params, &mut secrets);
                let (ok, message) = crate::cloud_and_oauth::test_cloud_sync(&cfg, &secrets).await?;
                let mut resp = json!({
                    "ok": ok,
                    "data": { "ok": ok, "message": message },
                });
                if !ok {
                    resp["error"] = json!({
                        "code": "SYNC_FAILED",
                        "message": message,
                        "retryable": false,
                    });
                }
                Ok(resp)
            }
            "sync.now" => {
                let (cfg, mut secrets, snapshot) = self.local.load_sync_state()?;
                token(params, &mut secrets);
                let captured_local: Value =
                    serde_json::from_str(&snapshot).unwrap_or_else(|_| json!({}));
                let mut run_cfg = cfg.clone();
                if let Some(policy) = params
                    .get("conflictPolicy")
                    .and_then(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    && let Some(obj) = run_cfg.as_object_mut()
                {
                    obj.insert("conflictPolicy".into(), json!(policy));
                }
                let base_snapshot = self.local.load_sync_base_snapshot()?;
                let (ok, outcome) = crate::cloud_and_oauth::sync_cloud_three_way(
                    &run_cfg,
                    &secrets,
                    &snapshot,
                    base_snapshot.as_deref(),
                    self.local.clock_now_ms(),
                )
                .await?;
                let (ts, local_dirty_during_sync, overwritten) = if ok {
                    let observe_ts = outcome.remote_max_ts.max(
                        outcome
                            .merged_snapshot
                            .get("timestamp")
                            .and_then(Value::as_i64)
                            .unwrap_or(0),
                    );
                    if observe_ts > 0 {
                        self.local.observe_remote_sync_timestamp(observe_ts);
                    }
                    let report = self.local.apply_merged_sync_snapshot_guarded(
                        &captured_local,
                        &outcome.merged_snapshot,
                    )?;
                    let ts = self.local.update_sync_status(cfg, &outcome.summary)?;
                    let overwritten: Vec<Value> = report
                        .overwritten_settings
                        .iter()
                        .map(|(k, prev, next)| json!({"key": k, "previous": prev, "applied": next}))
                        .collect();
                    (ts, report.local_dirty_during_sync, overwritten)
                } else {
                    (0, false, Vec::new())
                };
                let mut resp = json!({
                    "ok": ok,
                    "data": {
                        "ok": ok,
                        "direction": outcome.direction,
                        "message": outcome.summary,
                        "localChanged": outcome.local_changed,
                        "remoteChanged": outcome.remote_changed,
                        "conflictsResolved": outcome.conflicts_resolved,
                        "localDirtyDuringSync": local_dirty_during_sync,
                        "overwrittenSettings": overwritten,
                        "lastTimestamp": ts,
                        "lastSummary": outcome.summary,
                    },
                });
                if !ok {
                    resp["error"] = json!({
                        "code": "SYNC_FAILED",
                        "message": outcome.summary,
                        "retryable": false,
                    });
                }
                Ok(resp)
            }
            "sync.github.create_repo" => {
                let repo_name = required_str(params, "repoName")?;
                let (_, mut secrets, _) = self.local.load_sync_state()?;
                token(params, &mut secrets);
                let (full_name, message) = crate::cloud_and_oauth::create_github_private_repo(
                    repo_name,
                    &secrets.github_token,
                )
                .await?;
                Ok(envelope(json!({
                    "fullName": full_name,
                    "message": message,
                })))
            }
            _ => unreachable!(),
        }
    }
}
