# Ptilo SQLite Migrations (`ptilo-storage`)

遵循 **ADR-0018**：

1. **禁止凭 `@Entity` 猜表**：M3 阶段必须先从原版 Ptilo Room 3.0.3 导出真实 Schema JSON 或生产库 `sqlite_master` DDL，再冻结为 `V014__room_v14_baseline.sql`。
2. **原地接管不重建**：Rust `rusqlite (bundled)` 直接打开现有 SQLite 文件，完整保留原表名、字段名/类型、主键、索引、外键、`PRAGMA user_version` 与存量用户数据。
3. **接管前必做三件事**：备份 `.db` / `-wal` / `-shm` → 关闭全部 Room 连接 → `PRAGMA integrity_check` + `PRAGMA foreign_key_check`。
