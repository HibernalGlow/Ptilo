# Ptilo Plugin Capability Specification (v1.0)

> 适用仓库：`Ptilo`（`:plugin-system:api` · `:plugin-system:zipline` · `:plugin-system:manager` · `:plugins:ptilo-api` · `:plugins:ptilo-host`）
> 运行时基座：Cash App Zipline `1.28.0`（Kotlin/JS Guest + Compose Multiplatform / CLI / MCP Host）

---

## 1. 产品定位与架构边界

Ptilo 是一个 **Pixiv 跨平台客户端（Desktop / Android / CLI / MCP）**，而非通用插件宿主。插件系统的职责是提供**可控的业务可变性与工作流扩展**，宿主则死守稳定性与安全底线。

### 1.1 宿主保留核心（严禁插件接管底层实现）

| 能力域 | 归属 | 边界约束 |
| --- | --- | --- |
| Pixiv OAuth 登录、Token / Cookie 管理 | 宿主 | 绝不向 Zipline Guest 暴露 `accessToken`、`refreshToken`、`PHPSESSID` 或账户列表 |
| 网络引擎、DoH、代理与 TLS | 宿主 | 插件仅可通过 `HostHttpService` 发起受限只读外部请求，不能绕过宿主代理或修改核心 TLS |
| SQLite / Room 数据库读写 | 宿主 | 插件仅能访问各自隔离的 `STORAGE_KV` 命名空间，严禁直连 `ptilo.db` |
| 下载调度器、并发队列与文件 IO | 宿主 | 插件可提供命名模板或分类规则建议，真正写盘由宿主统一执行并校验路径合法性 |
| 基础作品列表 / 详情 / 阅读器 / 设置 UI | 宿主 | 插件不返回 `@Composable`，仅通过结构化协议贡献动作、面板或页面描述 |
| 插件管理器与权限审批引擎 | 宿主 | 校验包完整性、Zip Slip、ZIP Bomb、SemVer、权限变更二次确认 |

### 1.2 逻辑与 UI 解耦原则（Headless vs UI Plugin）

- **Headless Plugin（纯逻辑插件）**：实现搜索变换、过滤、排序、屏蔽规则、文件命名、导出转换等纯逻辑接口，可在 Desktop / Android / CLI / MCP 与其他 Compose 项目之间 100% 复用。
- **UI Plugin（带描述协议的扩展插件）**：通过宿主定义的结构化声明（如 `PluginWorkActionSpec`、设置项 Schema、详情卡片描述符）声明交互意图，由 Ptilo 共享 CMP Renderer 统一渲染为 Material 3 Expressive 组件（`SegmentedListItem`、`SuggestionChip`、`FilledTonalButton` 等）。

---

## 2. 插件包格式、生命周期与安全校验

### 2.1 `.ptplugin` 包结构

```text
example-plugin.ptplugin (ZIP)
├── plugin.json            # PluginManifest（必须位于根目录）
├── manifest.zipline.json  # Zipline 清单
└── *.zipline              # Kotlin/JS 编译产物
```

### 2.2 `PluginManifest` 核心字段

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `String` | 反向域名唯一标识，如 `org.ptilo.plugin.smartfilter` |
| `name` / `version` | `String` | 展示名称与 SemVer 版本号（如 `1.2.0`） |
| `minHostVersion` | `String` | 最低宿主版本要求，由 `PluginVersionCompat.isHostCompatible` 校验 |
| `permissions` | `List<PluginPermission>` | 声明所需最小权限集合 |
| `priority` | `Int` (规划) | 默认 `0`，数值越大越先执行（同优先级按 `pluginId` 字典序确定性排序） |
| `supportedPlatforms` | `List<String>` | `android` / `desktop` / `cli` / `mcp` |

### 2.3 安全防线（`GenericPluginManager`）

1. **Zip Slip 防护**：所有条目规范化路径必须严格位于解压目标目录之内。
2. **ZIP Bomb 防护**：限制最大条目数与总解压字节数上限，防止恶意膨胀包。
3. **完整性与签名**：计算包 `SHA-256`；保留 `publisherKeyId` + `signature` 验签钩子。
4. **生命周期状态机 (`PluginLifecycleState`)**：
   `INSTALLED` → `ENABLED` / `DISABLED` → `STARTING` → `ACTIVE` → `STOPPED`；
   若发生运行时异常进入 `ERROR`（单插件隔离，不崩溃宿主）；
   若更新包新增了此前未批准的权限，进入 `PENDING_PERMISSION_APPROVAL`，**挂起激活直到用户在 GUI 或 CLI (`ptilo plugin approve`) 显式确认**。

---

## 3. 权限模型（`PluginPermission`）

| 权限枚举 | 授予能力 | 风险等级 | 审批策略 |
| --- | --- | --- | --- |
| `NETWORK_READ` | 通过宿主 HTTP 代理发起外部只读请求 | 中 | 安装时声明，更新新增需二次确认 |
| `STORAGE_KV` | 读写本插件隔离的 KV 存储 | 低 | 默认可批，卸载支持 `--purge` 清理 |
| `HOST_READ` | 调用 `PtiloHostBridgeService.getIllust` / `getUser` 只读查询 | 低 | 仅返回脱敏 DTO（不含凭据） |
| `HOST_WRITE` | 调用 `setIllustBookmark` / `setUserFollow` 等写入操作 | 高 | **必须用户显式授权**，未授权返回 `unsupported = true` |
| `COMMANDS` | 向 GUI 与 CLI (`ptilo plugin run`) 注册命令 | 低 | 按声明授予 |
| `EVENTS` | 订阅 `work_viewed` / `bookmark_changed` / `download_completed` | 低 | 只读事件广播 |
| `SEARCH_EXTENSION` | 注册 `SearchProvider`、`Transform`、`Filter`、`Sorter` | 低 | 按声明授予 |
| `MCP_TOOLS` | 向 `PtiloMcpToolRegistry` 动态注册 MCP 工具 | 中 | 按声明授予，调用时按插件权限守卫 |

---

## 4. 分阶段扩展点规范（Extension Point Specification）

### 第一阶段：业务逻辑插件（当前核心落地与验证重点）

> 目标：证明插件能够深度参与 Ptilo 核心业务（搜索、过滤、排序、Mute、命名、导出），且完全跨端无 UI 耦合。

| 扩展点 | Zipline 服务接口 | 输入 | 输出 | 所需权限 | 多插件执行顺序与冲突解决 |
| --- | --- | --- | --- | --- | --- |
| **Query Transformer** | `PtiloSearchProviderService.transformQuery` | `rawQuery: String` | `transformedQuery: String` | `SEARCH_EXTENSION` | **管道串联（Pipeline）**：按 `(priority DESC, pluginId ASC)` 依次将上一步输出传入下一步；单插件超时/异常跳过并保留当前 `query` |
| **Search Provider** | `PtiloSearchProviderService.search` | `providerId, query, limit` | `List<PluginIllustWork>` | `SEARCH_EXTENSION` (+可选 `NETWORK_READ`) | **显式选源 / 聚合去重**：用户或调用方指定 `providerId` 时路由至对应插件；全源聚合时按 `id` 去重，保留高优先级插件结果 |
| **Result Filter / Mute Rule** | `PtiloFilterSorterService.filterWorks` | `filterId, works: List<PluginIllustWork>` | `List<PluginIllustWork>` | `SEARCH_EXTENSION` | **交集过滤（AND 链）**：先执行宿主内置 Mute（Tag/User/Work），再按 `(priority DESC, pluginId ASC)` 串联启用中的过滤器；任一插件异常仅跳过该插件 |
| **Sort / Ranking Provider** | `PtiloFilterSorterService.sortWorks` | `sorterId, works: List<PluginIllustWork>` | `List<PluginIllustWork>` | `SEARCH_EXTENSION` | **单选策略（Exclusive）**：同一时刻仅激活用户选中的 1 个排序器；若插件返回残缺列表，宿主按原列表补齐未包含作品 |
| **Filename / Path Provider** *(规划)* | `PtiloDownloadRuleService.resolvePath` | `work: PluginIllustWork, pageIndex: Int, defaultTemplate: String` | `relativePath: String` | `HOST_READ` | **最高优先级胜出（First-Match / Priority）**：宿主校验非法字符、`..` 路径穿越与保留名，不通过则回退宿主默认模板 |
| **Exporter** *(规划)* | `PtiloExporterService.export` | `workOrNovelPayload, formatId` | `ExportedBytes / TextPayload` | `HOST_READ` | **按 `formatId` 路由**：同一 `formatId` 冲突时高优先级插件覆盖，同时在 UI 展示来源插件名以便区分 |

### 第二阶段：功能贡献插件（UI / 命令 / 任务 / 事件）

> 目标：允许第三方插件通过宿主协议扩展界面入口、命令与自动化任务。

| 扩展点 | 服务接口 / 协议 | 输入 / 触发时机 | 输出 / 宿主行为 | 所需权限 | 冲突与顺序策略 |
| --- | --- | --- | --- | --- | --- |
| **Command Contribution** | `PtiloCommandService` | `commandId, argument` | `PluginCommandResult(ok, message, outputJson)` | `COMMANDS` | 命名空间隔离为 `pluginId :: commandId`，永不与宿主内置 CLI 命令冲突 |
| **MCP Tool Contribution** | `PtiloMcpToolContributionService` | `toolName, argumentsJson` | `PluginMcpToolResult(ok, contentJson, error)` | `MCP_TOOLS` | 工具名注册为 `<pluginId>.<toolName>`（或别名），由 `PtiloMcpToolRegistry` 动态聚合 |
| **Work Action Contribution** | `PtiloWorkActionService` | `actionId, work: PluginIllustWork` | `PluginWorkActionResult(ok, message, copyText, openUrl)` | 无（写操作需 `HOST_WRITE`） | 详情页动作区按 `(priority DESC, pluginId ASC)` 平铺渲染芯片按钮 |
| **Event Listener** | `PtiloEventListenerService` | `PluginWorkEvent(eventType, workId, title, detail)` | 异步无阻塞通知 | `EVENTS` | **广播扇出（Fan-out）**：并行/独立派发给所有订阅插件，单插件失败记录 `lastError` 不影响其他监听者 |
| **Detail / Page / Settings Contribution** *(规划)* | JSON-Schema UI Descriptor | 作品/小说上下文或设置模型 | 声明式卡片列表 / 表单控件协议 | `HOST_READ` (+`STORAGE_KV`) | 由宿主 CMP Renderer 统一渲染，遵循 Material 3 Expressive 主题色与间距规范 |
| **Task Contribution** *(规划)* | `PtiloTaskService` | 定时或手动触发 | 请求宿主队列创建下载/同步任务 | `HOST_READ` + `EVENTS` | 任务配额受宿主限流器保护 |

### 第三阶段：运行时扩展（Hook / Override / Middleware / Inter-Plugin API）

> 目标：在宿主明确开放的业务切面上支持拦截、串联与替换，严禁任意篡改宿主内部私有状态。

| 机制 | 作用域约束 | 执行顺序与控制流 | 安全与回退保障 |
| --- | --- | --- | --- |
| **Hook (`before` / `after`)** | 仅限宿主注册表白名单切面（如 `search.execute`、`download.enqueue`、`novel.render`） | 按 `(priority DESC, pluginId ASC)` 依次执行；`before` 可返回修改后的不可变上下文或中止标记（附原因） | 超过单次执行超时（默认 `3000ms`）自动熔断并旁路该 Hook |
| **Middleware Chain** | 搜索管道、文本排版预处理、标签归一化 | 洋葱模型逐层调用 `next(ctx)` | 某层未调用 `next` 且未显式中断时，宿主自动续接下一层 |
| **Override** | 仅允许显式声明可替换的策略点（如排序算法、推荐源、摘要生成） | 同一切面仅允许 1 个 Override 生效；冲突时在插件管理界面提示用户选择默认提供方 | 用户停用或卸载该插件后，立即无缝回退至宿主默认实现 |
| **Inter-Plugin API** | 通过宿主能力总线按 `pluginId + serviceName` 显式请求 | 被调用方需在 Manifest 声明 `exportedServices`；调用方需在自身权限允许范围内 | 禁止循环依赖；被调用方停用时返回标准 `UNAVAILABLE` 错误 |

---

## 5. 第一批官方插件验证清单（P0 / P1）

| 优先级 | 插件名称 | 核心验证扩展点 | 产品价值 |
| --- | --- | --- | --- |
| **P0** | **Advanced Search** | `transformQuery` + `SearchProvider` + Settings Schema | 高级搜索语法、标签自动补全/扩展、组合条件 |
| **P0** | **Smart Filter** | `ResultFilter` + 多插件 `AND` 串联 + `STORAGE_KV` | 自定义分辨率/页数/收藏比/多条件 Mute 规则 |
| **P0** | **Custom Ranking** | `SortProvider` + `HOST_READ` | 收藏/浏览热度比算法、自定义推荐重排 |
| **P1** | **Smart Download** | `FilenameProvider` + `download_completed` Event | 按画师/标签自动分目录、模板化命名与后处理 |
| **P1** | **Metadata Enhancer** | `DetailContribution` + `NETWORK_READ` + `STORAGE_KV` | 标签翻译卡片、画师补充统计、外部关联信息 |
| **P1** | **Export Extensions** | `Exporter` + `COMMANDS` | 小说 EPUB / Markdown / 作品集 JSON 批量导出 |
