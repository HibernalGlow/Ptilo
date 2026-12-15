use ptilo_contracts::PtiloError;
use serde_json::{Value, json};

use crate::local_store::LocalEngine;
use crate::service::VendorPixivService;

pub mod executor;
pub mod planner;
pub mod store;
#[cfg(test)]
mod tests;

pub use store::{AgentOpsStore, PlanDetail, PlanItemRecord, PlanRecord};

pub(crate) fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
}

pub(crate) fn opt_str<'a>(params: &'a Value, key: &str) -> Option<&'a str> {
    params
        .get(key)
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
}

pub(crate) fn req_str<'a>(params: &'a Value, key: &str) -> Result<&'a str, PtiloError> {
    opt_str(params, key).ok_or_else(|| PtiloError::InvalidArgument {
        message: format!("missing required string parameter: {key}"),
    })
}

pub(crate) fn try_dispatch_local(
    local: &LocalEngine,
    method: &str,
    params: &Value,
) -> Result<Option<Value>, PtiloError> {
    match method {
        "agent_ops.bookmarks.list" => {
            let status = opt_str(params, "status");
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(50)
                .clamp(1, 200) as usize;
            let plans = local.agent_ops.list_plans(status, limit)?;
            Ok(Some(envelope(json!({
                "count": plans.len(),
                "items": plans,
            }))))
        }
        "agent_ops.bookmarks.inspect" => {
            let plan_id = req_str(params, "planId")?;
            let detail =
                local
                    .agent_ops
                    .get_plan(plan_id)?
                    .ok_or_else(|| PtiloError::NotFound {
                        message: format!("agent_ops plan not found: {plan_id}"),
                    })?;
            let encoded = serde_json::to_value(detail).map_err(|e| PtiloError::Internal {
                message: format!("serialize plan detail failed: {e}"),
            })?;
            Ok(Some(envelope(encoded)))
        }
        "agent_ops.bookmarks.plan" => planner::create_plan(local, params).map(envelope).map(Some),
        _ => Ok(None),
    }
}

pub(crate) async fn try_dispatch_async(
    service: &VendorPixivService,
    method: &str,
    params: &Value,
) -> Option<Result<Value, PtiloError>> {
    match method {
        "agent_ops.bookmarks.apply" => {
            Some(executor::apply_plan(service, params).await.map(envelope))
        }
        "agent_ops.bookmarks.retry" => {
            Some(executor::retry_plan(service, params).await.map(envelope))
        }
        "agent_ops.bookmarks.rollback" => {
            Some(executor::rollback_plan(service, params).await.map(envelope))
        }
        _ => None,
    }
}
