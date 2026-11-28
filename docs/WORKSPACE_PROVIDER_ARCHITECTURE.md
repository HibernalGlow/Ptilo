# Ptilo 动态 Workspace + Provider / Capability / SourceScope 架构设计

> 状态：已定稿并分阶段落地（Phase 1–5 核心骨架与 11 项集成验收）  
> 核心原则：**Workspace 驱动 Feature，Feature 依赖 Capability 与 SourceScope，Provider 仅负责站点适配与数据供给**

---

## 1. 三层导航职责划分（借鉴 Arc，不照搬 Arc 侧栏）

为了避免给 Ptilo 现有自适应底栏/侧栏硬塞额外维度或新增 Rail，导航系统严格划分为三层：

| 层级 | 职责 | 承载位置 | 是否随空间切换 |
| :--- | :--- | :--- | :--- |
| **Workspace** | 切换、创建、编辑、排序动态工作空间（如 Ptilo / BooruFlow / Unified / 自定义组合） | 桌面侧栏左上角 `WorkspaceHeader`（复用原品牌位）；移动端顶栏空间标题或抽屉顶部，不占底栏 Tab | 本身就是切换对象 |
| **Primary Navigation** | 当前空间的功能入口（底栏 / 经典侧栏 / 悬浮导航岛） | 复用现有 `PtiloNavigationDock` / `PtiloNavigationIslandsHost` 渲染器，按 `WorkspaceDefinition.navigation` 过滤与排序 | 是 |
| **Global Actions** | 设置、全局下载队列、账号、工作空间管理 | 全局入口与悬浮动作区 | 否（跨空间常驻） |

交互约束：
- 点击左上角 `WorkspaceHeader` 展开 **Workspace Popover**（不直接盲切），支持单击切换、长按或点击「管理工作空间」进入编辑器、调整顺序、置顶最近使用空间、自定义图标与主题色。
- **空间切换不重置导航**：切换空间时保留各空间的选中 Tab、搜索条件、SourceScope、滚动/筛选上下文；切回时无损恢复。

---

## 2. 动态 Workspace 模型（放弃硬编码模式枚举）

彻底放弃 `PtiloMode / BooruMode / UnifiedMode` 枚举式设计，改为 **数据驱动的 `WorkspaceDefinition`**：

```kotlin
Workspace = 一组 ProviderBinding + 一组 FeatureId + 一套 NavigationConfig + WorkspacePreferences
```

- **`ProviderBinding(providerId, instanceId, enabled, options)`**：
  - `providerId` 表示适配器协议族（如 `pixiv`、`danbooru_v2`、`gelbooru_dapi`、`moebooru`、`e621`、`wallhaven`、`anime_pictures`、`zipline_plugin`）。
  - `instanceId` 指向全局注册的具体站点实例（**决策 A：全局注册 Provider 实例，Workspace 按需绑定**），允许同一协议族存在多个独立账号/代理实例。
- **内置起始空间模板**（本质仍是普通 `WorkspaceDefinition`，用户可自由编辑、复制或新建任意组合）：
  - **Ptilo**：仅绑定 `pixiv`
  - **BooruFlow**：绑定所有已启用的 Booru 实例（不依赖 Pixiv）
  - **Unified**：绑定 `pixiv` + 已启用的 Booru 实例
  - **自定义空间**：如 `Pixiv + Danbooru`、`Danbooru + Gelbooru`、`Wallhaven 壁纸` 等任意组合。

---

## 3. 结构化能力契约（`ProviderCapabilities`）与 `SourceScope`

### 3.1 参数化能力声明
不通过 `if (isPixiv)` 或零散布尔值耦合 UI，而是通过 `ProviderCapabilities` 描述六个维度：
- `SearchCapabilities`（文本搜索、标签搜索、布尔操作符、支持排序集合、分页类型）
- `GalleryCapabilities`（瀑布流、热门榜单、相关推荐、多图作品）
- `DetailCapabilities`（评论、Pool、翻译便签 Notes、关联作品、原作反链）
- `TagCapabilities`（自动补全、分类着色、本地译文）
- `FavoriteCapabilities`（远端收藏、本地留存 Keep）
- `MediaCapabilities`（原图下载、动图 Ugoira、视频 WebM/MP4）

### 3.2 `SourceScope` 统一来源作用域
```kotlin
sealed interface SourceScope {
    data class Single(val providerInstanceId: String) : SourceScope
    data class Multiple(val providerInstanceIds: Set<String>) : SourceScope
    data object AllEnabled : SourceScope
}
```
- **Gallery / Collection / History / Download** 支持 `Single`、`Multiple` 与 `AllEnabled`；
- **Search** 默认按来源独立（`Single`），避免强迫跨源混搜；
- **Detail** 由 `MediaKey(sourceId, nativeId)` 唯一决定，不可切换来源。

---

## 4. 四层状态隔离与 Hybrid 收藏体系

- **① Global State（应用级）**：全局注册 Provider 实例、全局 `BooruDownloadManager` 下载队列（切空间不断流）、全局设置、数据库与账号认证。
- **② Workspace State（空间级）**：当前 `activeWorkspaceId`、`WorkspaceDefinition` 列表、空间导航可见性、空间主题色，持久化至 `PtiloExtensionSettings.workspaces`（JSON 编解码于 `WorkspaceSettingsCodec.kt`，重启自动恢复）。
- **③ Feature State（功能级，决策 C 完全隔离）**：以 `FeatureStateKey(workspaceId, featureId, scopeId)` 索引，由 `WorkspaceStateStore` 独立保存每个空间的激活 Tab、搜索查询词、当前 `SourceScope` 与分页/筛选快照。
- **④ Route / UI State（页面级）**：滚动位置、弹窗与选中态。
- **收藏体系（决策 B Hybrid）**：底层复用统一 `MultiSourceKeepRepository`（主键 `(sourceId, nativeId)`，兼容历史 `ptilo_keeps`），上层按当前 Workspace 的 `SourceScope` 过滤展示对应视图。

---

## 5. 共用页面骨架 + Provider 扩展插槽

- 通用 Feature（Gallery / Detail / Search / Tag Explorer / Collection / Download）只依赖 `UnifiedArtwork`、`SourceScope` 与 `ProviderCapabilities`。
- 差异化能力通过 `DetailExtensionSlot` 与 `GalleryPresentation` 注入，无扩展时自动省略不渲染。
- 多源聚合 `MultiSourceGalleryAggregator` 并行拉取范围内全部 Provider，**单源异常由 `PtiloFaultRegistry` 隔离为局部告警，其余正常 Provider 继续分页与展示**。

---

## 6. 自动化集成验收矩阵（11 项必过场景）

| 场景 | 预期行为 |
| :--- | :--- |
| Pixiv 单来源空间 | 仅绑定 Pixiv，所有 Pixiv 导航与搜索正常 |
| Booru 单来源空间 | 仅绑定 Booru 实例，完全不依赖 Pixiv |
| Pixiv + Danbooru 组合空间 | 两者可在同一空间分别浏览与切换 |
| Danbooru + Gelbooru 组合空间 | 纯多 Booru 组合，不依赖 Pixiv |
| Unified Gallery = AllEnabled | 多来源并行聚合展示，结果互不冲突 |
| Unified Search = Pixiv (`Single`) | 仅向 Pixiv 发起请求，不触发 Booru |
| Unified Search = Danbooru (`Single`) | 仅向 Danbooru 发起请求，不触发 Pixiv |
| 切换 Workspace | 完整保留并恢复各自激活 Tab、搜索词与 `SourceScope` |
| 移除 Provider 绑定 | 自动降级回退至剩余可用 Provider，其余功能不受影响 |
| 某 Provider 暂时离线/报错 | 聚合器返回局部 `warnings` 并记录故障，其余正常源继续展示与分页 |
| 重启应用 | 通过 `WorkspaceSettingsCodec` 完整恢复自定义空间、顺序与激活空间 |
