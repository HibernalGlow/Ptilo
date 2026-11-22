# Ptilo 声明式设置引擎（Settings Schema）实施计划

本计划由六条拍板决策驱动，目标是先消除设置信息的四处漂移（可测），再在其上叠 Bento 视觉形态（靠眼睛）。
所有数字均为本机实测，来源标注在第二节。

## 一、已定决策

| # | 决策 | 关键约束 |
| :- | :-- | :-- |
| 1 | 目标 = 架构先行、视觉后置 | schema 必须一次定义 **分组 / label / 顺序 / 适用机型**，让 Bento renderer 只是 schema 的另一个消费者，避免二次返工 |
| 2 | 分区共存，不做一次性全量 | 首批只迁 **外观·主题 / 画框·卡片 / 导航** 三块；旧面板保留可回退开关 |
| 3 | Bento 只给视觉类分区 | ① 切换式、可回退；② 不得丢失跳转胶囊、全局搜索、haptics |
| 4 | 交互形态 = C（混合型） | 保留 list-detail 双栏骨架，简单项卡内直改，复杂项展开专属编辑器 |
| 5 | KSP 只生成 key + registry | **不生成 Composable**；renderer 走手写 DSL；护栏靠单测拦漏 |
| 6 | 三层落点 | 引擎核心纯 Kotlin 独立模块 / renderer 在 shared commonMain / 平台 glue 在 androidMain·jvmMain |

## 二、事实基础（已实测）

### 2.1 sourceSet 现状

`commonMain` **本身就是 CMP UI 源集**，不是纯逻辑层：`shared/build.gradle.kts:83` 起的依赖块含
`compose.ui`（:95）与 `androidx.material3`（:101）。实测文件数 `commonMain` 275 个 `.kt`、`androidJvmMain` 100 个。

Tomato 设计系统全在 commonMain：`ui/PtiloSettingsComponents.kt`（`ExpressiveSwitchItem`）、`ui/theme/Theme.kt`、
`ui/theme/Shape.kt`、`ui/settingsScreen/` 整个子树。`androidJvmMain`（`shared/build.gradle.kts:124` 定义，
被 androidMain 与 jvmMain 共同 dependsOn）放的是 **17 个 Ptilo 设置面板/屏幕**与平台 glue，不是设计系统。

> 结论：renderer 放 shared commonMain 无需任何「脱离 Tomato 组件」的迁移成本。

### 2.2 领域模型规模

- `PtiloSettings`（`core/domain/.../PtiloSettings.kt:8`）= **16 个分组 data class + 237 个 read-through 代理属性**。
- 分组字段实测约 **346 个**：独立分组文件 262 + `Models.kt` 内 `ShaftNativeSettings` 52 + `PtiloExtensionSettings` 20 + 其余散在分组。
- 类型分布：**基本类型叶子约 407 个**（Boolean 170 / String 105 / Int 70 / Long 29 / String? 16 / Float 9 / Long? 7）；
  **枚举字段约 40 个**（domain 共 47 个 `enum class`）；**集合 25 + 复合 data class 约 10 ⇒ 约 35 个字段无法自动渲染**。
- 自动可渲染比例 ≈ **87%**，剩余 13%（35 字段）必须注册专用编辑器。

### 2.3 现有控件用量（决定 renderer 清单）

`Switch` 59 / `SegmentedButton` 38 / `Slider` 19 / `OutlinedTextField` 67 / `FilterChip` 54 / `SegmentedListItem` 81。

> 注意：外部方案给的「类型 → 编辑器」映射表**漏了两个大头**——TextField(67) 与 FilterChip(54)。renderer 清单必须含这两类。

### 2.4 四处漂移（本次要治的病）

1. **领域分组**（16 类 / ~346 字段）
2. **UI 面板**（13 分区 / 12 个 DetailPane / Ptilo 自身设置代码 22043 行）
3. **CLI key 表**：`infrastructure/config/.../SettingsKeyAccess.kt:13` 与 `:54` 两处手写 `when`，
   仅覆盖 **64 个 key ≈ 全量 1/4**，是第三份真源
4. **60+ 个手写位置索引**：`SettingJumpSection("第三种气泡", 17)`、`SettingSearchEntry(..., BROWSE, 14)`
   ——这些整数是 LazyColumn 的 **item 下标**。`ui/PtiloShapeSettingsSection.kt:185` 的
   `expressiveShapeSystemSection` 一个函数就吐 **18 个 `item`**。中间插入任一 `item {}`，
   后续锚点静默错位，**不报编译错、不红测试**。

`PtiloSettingsScreen.kt:72-80` 另有 i18n 混用：13 个分区标题里 **8 个硬编码中文**、5 个走 `PtiloStrings`。
schema 的 label 类型必须先定这件事。

### 2.5 仓库内已有的可复用范式（关键）

- **`ReaderAnchor`**（`core/domain/.../reader/ReaderPreferences.kt:48-61`）：存 `offset` + `context` 双信息，
  `resolve()` 在 offset 处校验 context，不匹配就搜索最近的 context 出现位置。
  这正是「**内容是真相，位置是派生**」——治第 4 条漂移的既有范式，且已在 reader 落地并有测试
  （`shared/src/jvmTest/.../reader/ReaderStoreTest.kt`）。
- **`ReaderPreferences.engineLayout`**（同文件 `:20`）：`true = 新引擎 / false = classic pager`，
  即第 2 条决策要沿用的**可回退开关**范式。
- **`ReaderPreferences.normalized()`**（同文件 `:33-43`）：逐字段 clamp + fallback 的值域收敛层，
  schema 的 range/normalize 应照此形状，而不是另发明一套。
- **`:core:input-bindings`**：实测 `build.gradle.kts` 内 **0 处 compose 依赖**，`commonMain` + `jvmTest` 结构，
  是新模块 `:core:settings-schema` 的直接模板。

### 2.6 既有护栏测试

- `core/domain/src/jvmTest/.../PtiloSettingsAbiTest.kt:7`（48 行）：**已用反射**断言聚合构造器与 `copy`
  只接受 16 个分组类型。扩展它即可枚举叶子字段，无需新建机制。
- `shared/src/jvmTest/.../SettingsPanesVerificationTest.kt:7`（212 行）：3 个状态变更测试，覆盖 Download / Browse / Novel。

### 2.7 外部库选型（实测否决）

| 库 | 实测状态 | 结论 |
| :-- | :-- | :-- |
| `alorma/Compose-Settings` | 570★，3.4.0 / 2026-10-27，11-21 仍在推。**有 `ui-tiles-expressive` 模块**（M3E） | 读源码后否决：`SettingsTileScaffold` 只是 `SegmentedListItem` 的一层包装，Ptilo 已有等价物且多带 haptics + Tomato colors/shapes。换过去是平移或降级 |
| `GerardPaligot/jsonforms-kotlin` | **44★ / 7 fork / 15 open issues**，2025 起步（非 eclipsesource，那个 404） | 否决：JSON Schema → 表单，**不渲染真实业务组件**，与预览引擎诉求正交；44 星不进主链路 |
| `google/horologist` | 707★，活跃 | 否决：定位 **Wear OS**，Ptilo 只有 `jvm()` + android 两目标 |
| `airbnb/Showkase` | 2322★，未归档，2026-10-26 有推送 | 否决：**Android-only annotation processor**，接不进 androidJvmMain 的 desktop 侧；且是开发期画廊非用户设置 |

> 四者**无一提供**「设置项 ↔ 真实组件预览绑定」或 renderer registry。引擎必须自建。

## 三、三层落点

| 层 | 落点 | 依赖 | 参照 |
| :-- | :-- | :-- | :-- |
| 引擎核心：schema 模型、key registry、锚点解析、renderer 契约 | 新模块 `:core:settings-schema` 的 **commonMain** | 零 Compose | `:core:input-bindings` |
| Renderer Composable：读 schema → `SegmentedListItem` / `ExpressiveSwitchItem` / Slider / Chip | `shared` 的 **commonMain** | CMP（已在） | `ui/PtiloSettingsComponents.kt` |
| 平台 glue：文件选择器、haptics、platform actual | `androidMain` / `jvmMain` | — | 现有 `filekit` 接线 |

## 四、Schema 形状

必须一次容纳 Bento 所需的布局元数据，否则第 1 条决策的「留接口」落空。

```kotlin
// :core:settings-schema / commonMain —— 零 Compose
data class SettingNode(
    val key: SettingKey,              // 稳定字符串，KSP 生成，永不手写
    val group: SettingGroupKey,       // 16 个分组之一
    val label: LabelRef,              // 见 §4.1，不是裸 String
    val order: Int,                   // 组内顺序，取代位置下标
    val editor: EditorSpec,           // 自动推导 or Composite(需注册)
    val platforms: Set<PlatformTier>, // 适用机型：PHONE / TABLET / DESKTOP
    val bento: BentoSpec = BentoSpec.Default,  // span / previewSize / priority
)

data class BentoSpec(
    val span: Int = 1,
    val previewSize: PreviewSize = PreviewSize.None,
    val priority: Int = 0,
)

sealed interface EditorSpec {
    data class Toggle(val path: Lens) : EditorSpec
    data class Choice(val path: Lens, val options: List<String>) : EditorSpec   // enum → Segmented
    data class Number(val path: Lens, val range: ClosedRange, val step: Step) : EditorSpec
    data class Text(val path: Lens, val kind: TextKind) : EditorSpec            // 67 处 TextField
    data class Chips(val path: Lens, val multi: Boolean) : EditorSpec           // 54 处 FilterChip
    data class Composite(val path: Lens, val editorId: String) : EditorSpec     // 35 个字段走这里
}
```

### 4.1 label 必须先定 i18n

现状 8/13 分区标题硬编码中文。`LabelRef` 取 `PtiloStrings` 的属性引用而非 `String`，
把 i18n 缺口变成**编译期可见**（漏翻 = 缺属性 = 编不过），而不是继续 silently 混用。
本次不要求补齐全部翻译，但要求 schema 只接受 `LabelRef`。

### 4.2 预览槽

`componentPreview` 不进 schema（schema 零 Compose）。改为 `SettingNode.bento.previewId: String?`，
由 renderer 层用 id 查 Composable 注册表。保持核心模块纯净，同时满足「预览优先」。

## 五、锚点方案

**key 取代下标。** 已迁分区的 item 列表由 schema 生成，`key → index` 映射在组合期**计算得出**，
不再由人手写——这比 `ReaderAnchor` 的模糊回退更强，因为列表本身是声明式的。

迁移期必须诚实双轨：

- 已迁的 3 个分区：锚点由 schema 派生，有测试护栏。
- 未迁的 10 个分区：**保留现有 magic int**，不假装已修。
- `SettingSearchEntry` 的 29 条手写条目改为引用 `SettingKey`；未迁分区暂用兼容构造器，
  但**新增条目必须用 key**，禁止再加整数。

## 六、KSP 边界

**生成**：从 16 个分组 data class 的**主构造属性**生成
1. `SettingKey` 稳定字符串常量（形如 `cards.cardCornerRadiusDp`）
2. registry：key ↔ get/set lens
3. 每个字段的类型标签（供 renderer 自动匹配 EditorSpec）

**不生成**：任何 `@Composable`。renderer 走手写 DSL。

**复合字段处理**（关键，否则 round-trip 护栏有洞）：
集合(25) + 复合 data class(10) 这 ~35 个字段，KSP 照样生成 key，但标为 `EditorSpec.Composite`，
**必须显式注册 editorId**；未注册则测试红。这样「漏进 schema」和「进了 schema 但没人渲染」都被拦住。

**待定**：`ShaftNativeSettings`（52 字段）是上游 Shaft 兼容态而非用户设置，倾向**排除在 schema 外**。见 §九。

## 七、护栏测试

| # | 断言 | 落点 | 治什么 |
| :- | :-- | :-- | :-- |
| 1 | 每个公开叶子字段都有 key，且 string round-trip 回写等价 | 扩展 `PtiloSettingsAbiTest`（已是反射式） | 漏进 schema |
| 2 | 非 round-trip 字段必须声明 `Composite` **且**有注册 editor | 同上 | 进了 schema 但没人渲染 |
| 3 | 向已迁分区插入一个 item 后，所有 key 仍解析到原标题 | 新建 `SettingsAnchorTest` | **60+ magic int 漂移** |
| 4 | 搜索索引每条的 key 都存在于 registry | 同上 | 29 条手写条目漂移 |
| 5 | CLI key 覆盖率 = registry 全量（不再是 64） | `infrastructure/config` 测试 | 第三真源 |

第 3 条是本次的核心可测收益：**它必须能在旧代码上失败**（阳性对照），否则等于没尺。

## 八、分阶段路线

- **P0 schema 核心**：建 `:core:settings-schema`（照抄 `:core:input-bindings` 结构），落 `SettingNode` / `EditorSpec` /
  `SettingKey` 契约。**不碰任何 UI**，不改任何现有面板。可独立合并。
- **P1 KSP + registry + 护栏 1/2**：接 KSP 生成 key 与 lens，写 round-trip 与 Composite 断言。
  此阶段结束时**新加字段漏进 schema 就会被测试拦住**——即使 UI 一行没改。
- **P2 三分区迁移**：外观·主题 / 画框·卡片 / 导航。每块加 `engineLayout` 式回退开关，
  旧面板保留。迁移时同步接上预览槽（这三块正是已手写过三次「预览+配置共存」的地方：
  `PtiloCardCustomizeDialog.kt` / `PtiloThemeSettingsPane.kt` / `PtiloShapeSettingsSection.kt`）。
- **P3 锚点与 CLI 收口**：护栏 3/4/5 上线；`SettingsKeyAccess.kt` 的两处手写 `when` 改为 registry 派生，
  CLI 覆盖率 64 → 全量；搜索索引改 key 引用。
- **P4 Bento renderer**：消费同一份 schema 的 `BentoSpec`，只作用于视觉类分区，带切换开关与回退。
  跳转胶囊、搜索、haptics 必须在 Bento 形态下继续工作（第 3 条决策的硬约束）。

P0/P1 不含任何视觉变化，收益全部可测；P4 才是视觉收益。两者之间不存在必须一起做的耦合。

## 九、明确不做

- **不动老 Tomato 设置系统**：`shared/src/commonMain/.../ui/settingsScreen/` 共 **43 个文件**
  （Alarm / Timer / Topics / About，`viewModel/SettingsKey.kt` 仅 36 行的小枚举）。
  它与 `PtiloSettings*` 是**两套并行系统**，去留是独立项目，本次不碰、不迁、不删。
- 不做 ~346 字段的一次性全量迁移。
- 不用 KSP 生成 Composable（等于写编译器）。
- 不引入 §2.7 四个库中的任何一个。
- 不改 list-detail 双栏骨架（第 4 条决策）。
- 不为 35 个复合字段强行做通用 renderer——它们走注册式专用编辑器。
- 不在本轮补齐 8 个硬编码中文标题的翻译，只把缺口变成编译期可见。

## 十、未决

1. `ShaftNativeSettings`（52 字段）纳不纳入 schema？倾向排除（上游兼容态，非用户设置），
   但排除后 CLI 对它的既有 key 访问要不要保留？
2. 老 Tomato `settingsScreen/` 43 文件的去留时点——P2 之后评估，还是等 Bento 落地后一起？
3. `LabelRef` 绑定 `PtiloStrings` 后，`ja` / `en` 的缺失属性是编译期报错还是运行期回落中文？
   这决定 P0 能否独立合并。
4. schema 是否需要版本字段？导入导出（`ShaftSettingsCompat.kt`，922 行）已有自己的兼容层，
   两者职责边界要在 P1 前划清，否则会出现第四份真源。
