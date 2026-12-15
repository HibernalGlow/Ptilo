use std::path::Path;
use std::sync::Mutex;
use std::time::{SystemTime, UNIX_EPOCH};

use freya_core::apply_sqlite_journal_pragmas;
use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

pub const AGENT_OPS_SCHEMA_SQL: &str = r#"
CREATE TABLE IF NOT EXISTS agent_operation_plans (
    plan_id TEXT PRIMARY KEY,
    plan_hash TEXT NOT NULL,
    source_id TEXT NOT NULL,
    service TEXT NOT NULL DEFAULT '',
    target_scope TEXT NOT NULL,
    tag_resolution_mode TEXT NOT NULL,
    status TEXT NOT NULL,
    unresolved_count INTEGER NOT NULL DEFAULT 0,
    idempotency_key TEXT UNIQUE,
    created_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL,
    applied_at INTEGER,
    summary_json TEXT NOT NULL DEFAULT '{}'
);
CREATE INDEX IF NOT EXISTS idx_agent_plans_created
    ON agent_operation_plans(created_at DESC);

CREATE TABLE IF NOT EXISTS agent_operation_items (
    item_id TEXT PRIMARY KEY,
    plan_id TEXT NOT NULL,
    seq INTEGER NOT NULL,
    source_id TEXT NOT NULL,
    service TEXT NOT NULL DEFAULT '',
    work_id TEXT NOT NULL,
    expected_restrict TEXT NOT NULL DEFAULT '',
    requested_add_json TEXT NOT NULL DEFAULT '[]',
    requested_remove_json TEXT NOT NULL DEFAULT '[]',
    resolved_add_json TEXT NOT NULL DEFAULT '[]',
    resolved_remove_json TEXT NOT NULL DEFAULT '[]',
    resolution_status TEXT NOT NULL DEFAULT 'RESOLVED_RAW',
    status TEXT NOT NULL DEFAULT 'PLANNED',
    before_state_json TEXT NOT NULL DEFAULT '{}',
    after_state_json TEXT NOT NULL DEFAULT '{}',
    attempts INTEGER NOT NULL DEFAULT 0,
    error_message TEXT NOT NULL DEFAULT '',
    updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_agent_items_plan_seq
    ON agent_operation_items(plan_id, seq ASC);
"#;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlanRecord {
    pub plan_id: String,
    pub plan_hash: String,
    pub source_id: String,
    pub service: String,
    pub target_scope: String,
    pub tag_resolution_mode: String,
    pub status: String,
    pub unresolved_count: usize,
    pub idempotency_key: Option<String>,
    pub created_at: i64,
    pub expires_at: i64,
    pub applied_at: Option<i64>,
    pub summary: Value,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlanItemRecord {
    pub item_id: String,
    pub plan_id: String,
    pub seq: i64,
    pub source_id: String,
    pub service: String,
    pub work_id: String,
    pub expected_restrict: String,
    pub requested_add: Vec<String>,
    pub requested_remove: Vec<String>,
    pub resolved_add: Vec<String>,
    pub resolved_remove: Vec<String>,
    pub resolution_status: String,
    pub status: String,
    pub before_state: Value,
    pub after_state: Value,
    pub attempts: i64,
    pub error_message: String,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlanDetail {
    pub plan: PlanRecord,
    pub items: Vec<PlanItemRecord>,
}

pub fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn storage_err(e: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: e.to_string(),
    }
}

pub struct AgentOpsStore {
    conn: Mutex<Connection>,
}

impl AgentOpsStore {
    pub fn new_in_memory() -> Result<Self, PtiloError> {
        let conn = Connection::open_in_memory().map_err(storage_err)?;
        conn.execute_batch(AGENT_OPS_SCHEMA_SQL)
            .map_err(storage_err)?;
        Ok(Self {
            conn: Mutex::new(conn),
        })
    }

    pub fn open(db_path: &Path) -> Result<Self, PtiloError> {
        if db_path == Path::new(":memory:") {
            return Self::new_in_memory();
        }
        if let Some(parent) = db_path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let conn = Connection::open(db_path).map_err(storage_err)?;
        let _ = apply_sqlite_journal_pragmas(&conn);
        conn.execute_batch(AGENT_OPS_SCHEMA_SQL)
            .map_err(storage_err)?;
        Ok(Self {
            conn: Mutex::new(conn),
        })
    }

    fn lock(&self) -> Result<std::sync::MutexGuard<'_, Connection>, PtiloError> {
        self.conn.lock().map_err(|_| PtiloError::Internal {
            message: "agent_ops sqlite lock poisoned".into(),
        })
    }

    pub fn insert_plan(
        &self,
        plan: &PlanRecord,
        items: &[PlanItemRecord],
    ) -> Result<(), PtiloError> {
        let mut conn = self.lock()?;
        let tx = conn.transaction().map_err(storage_err)?;
        tx.execute(
            "INSERT INTO agent_operation_plans
             (plan_id, plan_hash, source_id, service, target_scope, tag_resolution_mode,
              status, unresolved_count, idempotency_key, created_at, expires_at, applied_at, summary_json)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)",
            params![
                plan.plan_id,
                plan.plan_hash,
                plan.source_id,
                plan.service,
                plan.target_scope,
                plan.tag_resolution_mode,
                plan.status,
                plan.unresolved_count as i64,
                plan.idempotency_key,
                plan.created_at,
                plan.expires_at,
                plan.applied_at,
                serde_json::to_string(&plan.summary).unwrap_or_else(|_| "{}".into()),
            ],
        )
        .map_err(storage_err)?;

        for item in items {
            tx.execute(
                "INSERT INTO agent_operation_items
                 (item_id, plan_id, seq, source_id, service, work_id, expected_restrict,
                  requested_add_json, requested_remove_json, resolved_add_json, resolved_remove_json,
                  resolution_status, status, before_state_json, after_state_json, attempts, error_message, updated_at)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18)",
                params![
                    item.item_id,
                    item.plan_id,
                    item.seq,
                    item.source_id,
                    item.service,
                    item.work_id,
                    item.expected_restrict,
                    serde_json::to_string(&item.requested_add).unwrap_or_else(|_| "[]".into()),
                    serde_json::to_string(&item.requested_remove).unwrap_or_else(|_| "[]".into()),
                    serde_json::to_string(&item.resolved_add).unwrap_or_else(|_| "[]".into()),
                    serde_json::to_string(&item.resolved_remove).unwrap_or_else(|_| "[]".into()),
                    item.resolution_status,
                    item.status,
                    serde_json::to_string(&item.before_state).unwrap_or_else(|_| "{}".into()),
                    serde_json::to_string(&item.after_state).unwrap_or_else(|_| "{}".into()),
                    item.attempts,
                    item.error_message,
                    item.updated_at,
                ],
            )
            .map_err(storage_err)?;
        }
        tx.commit().map_err(storage_err)?;
        Ok(())
    }

    pub fn get_plan(&self, plan_id: &str) -> Result<Option<PlanDetail>, PtiloError> {
        let conn = self.lock()?;
        let plan_opt = conn
            .query_row(
                "SELECT plan_id, plan_hash, source_id, service, target_scope, tag_resolution_mode,
                        status, unresolved_count, idempotency_key, created_at, expires_at, applied_at, summary_json
                 FROM agent_operation_plans WHERE plan_id = ?1 LIMIT 1",
                [plan_id.trim()],
                map_plan_row,
            )
            .optional()
            .map_err(storage_err)?;
        let Some(plan) = plan_opt else {
            return Ok(None);
        };
        let mut stmt = conn
            .prepare(
                "SELECT item_id, plan_id, seq, source_id, service, work_id, expected_restrict,
                        requested_add_json, requested_remove_json, resolved_add_json, resolved_remove_json,
                        resolution_status, status, before_state_json, after_state_json, attempts, error_message, updated_at
                 FROM agent_operation_items WHERE plan_id = ?1 ORDER BY seq ASC",
            )
            .map_err(storage_err)?;
        let rows = stmt
            .query_map([&plan.plan_id], map_item_row)
            .map_err(storage_err)?;
        let mut items = Vec::new();
        for r in rows {
            items.push(r.map_err(storage_err)?);
        }
        Ok(Some(PlanDetail { plan, items }))
    }

    pub fn get_plan_by_idempotency(&self, key: &str) -> Result<Option<PlanRecord>, PtiloError> {
        let conn = self.lock()?;
        conn.query_row(
            "SELECT plan_id, plan_hash, source_id, service, target_scope, tag_resolution_mode,
                    status, unresolved_count, idempotency_key, created_at, expires_at, applied_at, summary_json
             FROM agent_operation_plans WHERE idempotency_key = ?1 LIMIT 1",
            [key.trim()],
            map_plan_row,
        )
        .optional()
        .map_err(storage_err)
    }

    pub fn list_plans(
        &self,
        status: Option<&str>,
        limit: usize,
    ) -> Result<Vec<PlanRecord>, PtiloError> {
        let conn = self.lock()?;
        let mut stmt = conn
            .prepare(
                "SELECT plan_id, plan_hash, source_id, service, target_scope, tag_resolution_mode,
                        status, unresolved_count, idempotency_key, created_at, expires_at, applied_at, summary_json
                 FROM agent_operation_plans
                 WHERE (?1 = '' OR status = ?1)
                 ORDER BY created_at DESC LIMIT ?2",
            )
            .map_err(storage_err)?;
        let s = status.map(str::trim).unwrap_or("");
        let rows = stmt
            .query_map(params![s, limit.clamp(1, 200) as i64], map_plan_row)
            .map_err(storage_err)?;
        let mut out = Vec::new();
        for r in rows {
            out.push(r.map_err(storage_err)?);
        }
        Ok(out)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn update_item_execution(
        &self,
        item_id: &str,
        status: &str,
        before_state: &Value,
        after_state: &Value,
        attempts: i64,
        error_message: &str,
    ) -> Result<(), PtiloError> {
        let conn = self.lock()?;
        conn.execute(
            "UPDATE agent_operation_items
             SET status = ?2, before_state_json = ?3, after_state_json = ?4,
                 attempts = ?5, error_message = ?6, updated_at = ?7
             WHERE item_id = ?1",
            params![
                item_id,
                status,
                serde_json::to_string(before_state).unwrap_or_else(|_| "{}".into()),
                serde_json::to_string(after_state).unwrap_or_else(|_| "{}".into()),
                attempts,
                error_message,
                now_ms()
            ],
        )
        .map_err(storage_err)?;
        Ok(())
    }

    pub fn update_plan_outcome(
        &self,
        plan_id: &str,
        status: &str,
        idempotency_key: Option<&str>,
        applied_at: Option<i64>,
        summary: &Value,
    ) -> Result<(), PtiloError> {
        let conn = self.lock()?;
        conn.execute(
            "UPDATE agent_operation_plans
             SET status = ?2,
                 idempotency_key = COALESCE(?3, idempotency_key),
                 applied_at = COALESCE(?4, applied_at),
                 summary_json = ?5
             WHERE plan_id = ?1",
            params![
                plan_id,
                status,
                idempotency_key,
                applied_at,
                serde_json::to_string(summary).unwrap_or_else(|_| "{}".into()),
            ],
        )
        .map_err(storage_err)?;
        Ok(())
    }
}

fn map_plan_row(r: &rusqlite::Row<'_>) -> Result<PlanRecord, rusqlite::Error> {
    let summary_raw: String = r.get(12)?;
    Ok(PlanRecord {
        plan_id: r.get(0)?,
        plan_hash: r.get(1)?,
        source_id: r.get(2)?,
        service: r.get(3)?,
        target_scope: r.get(4)?,
        tag_resolution_mode: r.get(5)?,
        status: r.get(6)?,
        unresolved_count: r.get::<_, i64>(7)?.max(0) as usize,
        idempotency_key: r.get(8)?,
        created_at: r.get(9)?,
        expires_at: r.get(10)?,
        applied_at: r.get(11)?,
        summary: serde_json::from_str(&summary_raw).unwrap_or_else(|_| json!({})),
    })
}

fn map_item_row(r: &rusqlite::Row<'_>) -> Result<PlanItemRecord, rusqlite::Error> {
    let req_add: String = r.get(7)?;
    let req_rm: String = r.get(8)?;
    let res_add: String = r.get(9)?;
    let res_rm: String = r.get(10)?;
    let before: String = r.get(13)?;
    let after: String = r.get(14)?;
    Ok(PlanItemRecord {
        item_id: r.get(0)?,
        plan_id: r.get(1)?,
        seq: r.get(2)?,
        source_id: r.get(3)?,
        service: r.get(4)?,
        work_id: r.get(5)?,
        expected_restrict: r.get(6)?,
        requested_add: serde_json::from_str(&req_add).unwrap_or_default(),
        requested_remove: serde_json::from_str(&req_rm).unwrap_or_default(),
        resolved_add: serde_json::from_str(&res_add).unwrap_or_default(),
        resolved_remove: serde_json::from_str(&res_rm).unwrap_or_default(),
        resolution_status: r.get(11)?,
        status: r.get(12)?,
        before_state: serde_json::from_str(&before).unwrap_or_else(|_| json!({})),
        after_state: serde_json::from_str(&after).unwrap_or_else(|_| json!({})),
        attempts: r.get(15)?,
        error_message: r.get(16)?,
        updated_at: r.get(17)?,
    })
}
