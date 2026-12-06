---
name: ptilo-incremental-migration
description: Ptilo / Venire 渐进式锈化迁移规范（Strangler Fig 双内核 + FRB/Gobley 双绑定 + Room SQLite 原地接管）。凡在 Ptilo 或 Venire 中将 Kotlin 后端模块迁移至 Rust、新增双绑定接口、或接管 Room SQLite 表结构时必须先查阅并严格执行。
---

# Ptilo 渐进式锈化迁移规范（ADR-0018）

## 硬性红线（严禁违反）

1. **禁止跨维度同时变更**：单次任务只能推进一个业务能力的 Rust 迁移；**严禁同时改动 UI 布局、业务规则与数据库 Schema**。
2. **先冻结契约，后写 Rust**：在写任何 Rust 业务代码前，必须先从现有 Kotlin 实现提取输入、输出、错误码与边界用例，写入 `vendor/ptilo/migration/contracts/<capability>/` 共享夹具，并确认 Kotlin 侧基线测试通过。
3. **单一写入权（Single-Writer）**：迁移期间允许 Kotlin 与 Rust 做只读影子比对（Shadow Read Diff），但**同一张 SQLite 表或同一类有副作用的写操作在生产态只允许单一内核拥有写入权**。
4. **Room SQLite 原地接管不猜表**：`ptilo-storage` 必须以 Room 导出的真实 Schema JSON / `sqlite_master` SQL 为唯一真源，完整保留原表名、字段名与类型、主键/索引、外键、`PRAGMA user_version` 与存量数据；接管前必须完成备份与 `PRAGMA integrity_check`。
5. **未过门禁禁止删旧代码**：在 `cargo test`（Rust 契约）、Kotlin `jvmTest`、双端绑定（FRB + Gobley/UniFFI）集成测试以及 `task test:parity` / `task verify:migration` 全部绿灯前，严禁删除对应 Kotlin 实现或移除回退开关。
6. **子模块与文件规模约束**：所有 Ptilo Rust 核心源码必须写在 `vendor/ptilo/rust/`（`venire` 分支），通过 `Venire/core/ptilo_rust` 软链复用，遵循「先子后主」提交顺序；所有自有源文件严格 `<= 1000` 物理行；共享构建缓存统一指向 `/Volumes/BOX/rossi-target`。

## 单模块标准迁移 7 步闭环

1. **依赖审计**：盘点目标模块的 Kotlin 源码行数、`upstream/pixiv-shaft` / `upstream/pipixiv` 引用与 DB/网络副作用，明确是否需要拆分。
2. **契约与夹具冻结**：在 `vendor/ptilo/migration/contracts/<capability>/` 落地 JSON/NDJSON 夹具，定义跨语言 DTO 与错误码（放入 `ptilo-contracts`）。
3. **Rust 纯核心实现**：在对应业务 crate（`ptilo-gesture` / `ptilo-domain` / `ptilo-storage` / `ptilo-network` / `ptilo-core`）实现逻辑，不引入任何 FFI 宏，并用 `cargo test` 跑通全部共享夹具。
4. **双绑定薄壳暴露**：
   - Flutter 侧经 `bindings/ptilo-frb` 暴露并接入 `PtiloBackendRouter`；
   - CMP 侧经 `bindings/ptilo-uniffi`（Gobley）暴露并接入 `BackendSelector`。
5. **影子比对与四象限回归**：运行只读双跑比对与对应平台的集成测试（`CMP+Kotlin` / `CMP+Rust` / `Flutter+Kotlin` / `Flutter+Rust`）。
6. **受控切流**：打开该能力域的 Rust 默认开关，保留 Kotlin 回退路径至少一个完整验证周期（存储域切流前执行备份 + 关 Room + `integrity_check`）。
7. **清理与账本同步**：确认无残留调用方与回退需求后，删除旧 Kotlin 实现并输出依赖变化、测试输出与回滚说明。
