# Ptilo 多图源全能力整合路线图（Phase 1 → Phase 3）

> 状态：**Phase 1 & Phase 2 已落地并通过双端编译与单元测试**；Phase 3 已预留统一契约与模块边界。

---

## 1. 整体架构原则

不按竞品客户端拆分孤立模块，而是统一抽象为 Ptilo 的跨图源 Feature 体系：
- **统一能力**：跨图源搜索、标签工作台、统一订阅、本地兴趣推荐、收藏/留存、筛选与批量下载；
- **图源专属能力**：通过 `ProviderCapabilities` 声明原生（Native）/ 客户端模拟（Emulated）/ 不支持（Unsupported），不支持的条件在搜索时自动降级而非整体失败；
- **故障隔离**：单图源离线、限流或鉴权失败通过 `PtiloFaultRegistry` 隔离为局部提示，不影响其他健康图源。

---

## 2. Phase 1：基础体验升级（已落地）

| 能力模块 | 落地实现与核心文件 |
| :--- | :--- |
| **跨图源统一搜索（Unified Search）** | [UnifiedMultiSourceSearchEngine.kt](file:///Users/glow/Base/Code/Freya/Ptilo/infrastructure/booru-network/src/androidJvmMain/kotlin/org/ptilo/infrastructure/booru/UnifiedMultiSourceSearchEngine.kt)、[UnifiedSearchModels.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/commonMain/kotlin/org/ptilo/core/domain/source/UnifiedSearchModels.kt)、[PtiloUnifiedSearchPane.kt](file:///Users/glow/Base/Code/Freya/Ptilo/shared/src/androidJvmMain/kotlin/org/nsh07/pomodoro/ui/booru/PtiloUnifiedSearchPane.kt) — 单框并行检索 Pixiv + 独立可控的 Booru 图源，结果带来源标识、本地二次筛选（来源/分级/排序）与单源故障隔离 |
| **跨图源标签映射与语法降级** | [TagWorkspaceEngine.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/commonMain/kotlin/org/ptilo/core/domain/source/TagWorkspaceEngine.kt)（`TagCrossSourceMapper`）— 保留原始标签语义，自动将 Booru 英文标签映射为 Pixiv 日文标签（如 `blue_eyes` → `青い目`）、将中/日文词反查 Booru 规范标签，对非支持源的元标签与排除条件自动降级并由本地过滤器兜底 |
| **标签工作台（Tag Workspace）** | [TagWorkspaceModels.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/commonMain/kotlin/org/ptilo/core/domain/source/TagWorkspaceModels.kt)、[PtiloTagWorkspaceDialog.kt](file:///Users/glow/Base/Code/Freya/Ptilo/shared/src/androidJvmMain/kotlin/org/nsh07/pomodoro/ui/booru/PtiloTagWorkspaceDialog.kt) — 常用标签（Favorite Tags）、最近使用频率统计、分类标签组（角色/画风/服装/构图/主题）多选一键组合查询、基于作品集的标签共现占比探索（Co-occurrence Explorer）、智能纠错（同义/废弃/拼写建议）、全局与分站点独立黑名单 |
| **配置持久化与 ABI 兼容** | [Models.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/commonMain/kotlin/org/ptilo/core/domain/Models.kt)（`PtiloExtensionSettings.tagWorkspace` / `unifiedSearch`）、[TagWorkspaceSettingsCodec.kt](file:///Users/glow/Base/Code/Freya/Ptilo/infrastructure/config/src/commonMain/kotlin/org/ptilo/infrastructure/config/TagWorkspaceSettingsCodec.kt) — 随 `ShaftSettingsCompat` JSON 自动导入导出与重启恢复 |
| **自动化验证** | [TagWorkspaceEngineTest.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/jvmTest/kotlin/org/ptilo/core/domain/source/TagWorkspaceEngineTest.kt)、[UnifiedMultiSourceSearchEngineTest.kt](file:///Users/glow/Base/Code/Freya/Ptilo/infrastructure/booru-network/src/jvmTest/kotlin/org/ptilo/infrastructure/booru/UnifiedMultiSourceSearchEngineTest.kt) |

---

## 3. Phase 2：自动化与主动发现（已落地）

| 能力模块 | 落地实现与核心文件 |
| :--- | :--- |
| **统一订阅中心（Subscription Engine）** | [SubscriptionModels.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/commonMain/kotlin/org/ptilo/core/domain/source/SubscriptionModels.kt)、[MultiSourceSubscriptionEngine.kt](file:///Users/glow/Base/Code/Freya/Ptilo/infrastructure/booru-network/src/androidJvmMain/kotlin/org/ptilo/infrastructure/booru/MultiSourceSubscriptionEngine.kt)、[PtiloSubscriptionCenterDialog.kt](file:///Users/glow/Base/Code/Freya/Ptilo/shared/src/androidJvmMain/kotlin/org/nsh07/pomodoro/ui/booru/PtiloSubscriptionCenterDialog.kt) — 订阅画师/角色/标签组合/系列，按 `MediaKey` 增量去重、按更新活跃度自适应调整检查周期（1h–72h），并针对高噪音低转化订阅输出质量优化建议 |
| **本地兴趣发现引擎（Discovery Engine）** | [DiscoveryEngineModels.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/commonMain/kotlin/org/ptilo/core/domain/source/DiscoveryEngineModels.kt)、[LocalDiscoveryRanker.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/commonMain/kotlin/org/ptilo/core/domain/source/LocalDiscoveryRanker.kt)、[MultiSourceDiscoveryEngine.kt](file:///Users/glow/Base/Code/Freya/Ptilo/infrastructure/booru-network/src/androidJvmMain/kotlin/org/ptilo/infrastructure/booru/MultiSourceDiscoveryEngine.kt)、[PtiloMultiSourceDiscoveryPane.kt](file:///Users/glow/Base/Code/Freya/Ptilo/shared/src/androidJvmMain/kotlin/org/nsh07/pomodoro/ui/booru/PtiloMultiSourceDiscoveryPane.kt) — 驱动 For You / Following / Trending / Fresh / Underexplored / Smart Discovery 6 大推荐流；支持喜欢/不感兴趣正负反馈、画师与角色多样性惩罚及显式推荐理由展示 |
| **配置持久化与单测** | [DiscoverySettingsCodec.kt](file:///Users/glow/Base/Code/Freya/Ptilo/infrastructure/config/src/commonMain/kotlin/org/ptilo/infrastructure/config/DiscoverySettingsCodec.kt)、[LocalDiscoveryAndSubscriptionTest.kt](file:///Users/glow/Base/Code/Freya/Ptilo/core/domain/src/jvmTest/kotlin/org/ptilo/core/domain/source/LocalDiscoveryAndSubscriptionTest.kt)、[SubscriptionAndDiscoveryEngineTest.kt](file:///Users/glow/Base/Code/Freya/Ptilo/infrastructure/booru-network/src/jvmTest/kotlin/org/ptilo/infrastructure/booru/SubscriptionAndDiscoveryEngineTest.kt) |

---

## 4. Phase 3：个人图库与跨站智能管理（远期规划）

1. **Cross-source Identity 跨站作品识别与来源聚合**：结合 MD5/SHA-256、pHash 感知哈希、Source URL 与作者/时间元数据，区分 `Exact Duplicate` / `Visual Duplicate` / `Alternate` / `Related`，在详情页提供「Find on other sites」与多版本高清对照。
2. **Creator Timeline & Relation Explorer**：跨图源作者时间线与父子/系列/相似作品图谱探索。
3. **Interest Radar & Collection Health**：动态兴趣变化雷达与收藏库健康度巡检（已收藏未下载、损坏/缺失文件、重复项、可升级更高清版本）。
