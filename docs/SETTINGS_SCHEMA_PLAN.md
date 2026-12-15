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
| 7 | label **运行期回落中文** | 不选编译期报错，故 P0 可在不补翻译的前提下独立合并；回落机制需**新建**（见 §4.1，现仓库并未真的在回落） |
| 8 | `ShaftNativeSettings` **排除**在 schema 外 | 接受 KSP 维护一份排除名单的成本；名单本身要有护栏，不得静默长大（见 §6.2） |
| 9 | schema **要版本字段** | 但版本只管 key 集合契约，**不碰磁盘格式**——后者已有 `ptilo_settings_v2` 独占（见 §6.3） |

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
- **决策 8 扣除后的实际 schema 范围**：346 − `ShaftNativeSettings` 52 = **约 294 个字段**。
  上述类型分布与 35 个复合字段的分母是 346（含被排除组），故 294 口径下复合字段数略低于 35，
  P1 由 KSP 生成时给出精确值，不在此预估。

### 2.3 现有控件用量（决定 renderer 清单）

`Switch` 59 / `SegmentedButton` 38 / `Slider` 19 / `OutlinedTextField` 67 / `FilterChip` 54 / `SegmentedListItem` 81。

> 注意：外部方案给的「类型 → 编辑器」映射表**漏了两个大头**——TextField(67) 与 FilterChip(54)。renderer 清单必须含这两类。

### 2.4 四处漂移（本次要治的病）

1. **领域分组**（16 类 / ~346 字段）
2. **UI 面板**（13 分区 / 12 个 DetailPane / Ptilo 自身设置代码 22043 行）
3. **CLI key 表**：`infrastructure/config/.../SettingsKeyAccess.kt:13` 与 `:54` 两处手写 `when`，
   实测仅 **36 个唯一 key**（ui 13 / network 11 / download 9 / search 3）**≈ 全量 346 的 10%**，是第三份真源。
   同一批 key 在 get 与 set 两个函数里各写一遍，改一处漏一处即静默不对称。
4. **60+ 个手写位置索引**：`SettingJumpSection("第三种气泡", 17)`、`SettingSearchEntry(..., BROWSE, 14)`
   ——这些整数是 LazyColumn 的 **item 下标**。`ui/PtiloShapeSettingsSection.kt:185` 的
   `expressiveShapeSystemSection` 一个函数就吐 **18 个 `item`**。中间插入任一 `item {}`，
   后续锚点静默错位，**不报编译错、不红测试**。

`PtiloSettingsScreen.kt:72-80` 另有 i18n 混用：13 个分区标题里 **8 个硬编码中文**、5 个走 `PtiloStrings`。
处理方式见 §4.1（决策 7 已定：运行期回落中文）。

### 2.5 仓库内已有的可复用范式（关键）

- **`ReaderAnchor`**（`core/domain/.../reader/ReaderPreferences.kt:48-61`）：存 `offset` + `context` 双信息，
  `resolve()` 在 offset 处校验 context，不匹配就搜索最近的 context 出现位置。
  这正是「**内容是真相，位置是派生**」——治第 4 条漂移的既有范式，且已在 reader 落地并有测试
  （`shared/src/jvmTest/.../reader/ReaderStoreTest.kt`）。
- **`ReaderPreferences.engineLayout`**（同文件 `:20`）：`true = 新引擎 / false = classic pager`，
  即第 2 条决策要沿用的**可回退开关**范式。
- **`ReaderPreferences.normalized()`**（同文件 `:33-43`）：逐字段 clamp + fallback 的值域收敛层，
  schema 的 range/normalize 应照此形状，而不是另发明一套。
- **旧 `:core:input-bindings` 模块**：其项目声明已从根 Gradle 设置中停用，CMP 编辑器和 reader 接线也均为注释代码，已从源码树清理。新模块不应再以该目录为模板，可参考仍在编译的 `:core:contracts` KMP source-set 结构。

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
| 引擎核心：schema 模型、key registry、锚点解析、renderer 契约 | 新模块 `:core:settings-schema` 的 **commonMain** | 零 Compose | `:core:contracts` |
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

### 4.1 label：运行期回落中文（决策 7）

实测前提，三条都影响实现：

- `PtiloStrings`（`shared/src/commonMain/.../ui/PtiloStrings.kt:5`）是 **102 属性的 data class**，
  三实例 `PtiloStringsZh`(:118) / `PtiloStringsEn`(:209) / `PtiloStringsJa`(:314)，
  `ptiloStringsFor(code)`(:419) 解析，`LocalPtiloStrings`(:425) 默认 Zh。
- 其中 **23 个属性带中文默认值**，看似已有回落；但抽查 4 个（`tabRecommend` / `tabR18` /
  `tabQuickReview` / `tabStats`）**En 与 Ja 实例全部显式赋值** ⇒ 默认值从未被行使。
  **「运行期回落中文」目前不是既有行为，必须新建**，不能当成复用。
- 硬约束：346 个设置 label 若全进 `PtiloStrings`，425 + 346×3 ≈ **1463 行，直接违反 AGENTS.md
  的单文件 1000 行上限**。

因此 label **不走** `PtiloStrings` 属性引用，改为自带中文回落值：

```kotlin
data class LabelRef(
    val zh: String,           // 中文即真相，永远非空（护栏 6）
    val key: String? = null,  // 有翻译时才填；查不到或空白一律回落 zh
)

fun LabelRef.resolve(strings: PtiloStrings): String =
    key?.let { PtiloLabelTable[it]?.invoke(strings) }?.takeIf { it.isNotBlank() } ?: zh
```

- `PtiloLabelTable: Map<String, (PtiloStrings) -> String>` 由 **KSP 生成**——它是 registry 数据不是
  Composable，落在决策 5 的边界内。生成源为「所有 `*Strings` data class」，初始覆盖现有 102 条。
- 设置文案增量翻译时加进**新的独立文件** `PtiloSettingsStrings.kt`（按语言分块，各自 ≤1000 行），
  **不塞进 `PtiloStrings`**，从根上避开上面那条 1463 行。
- 现有 8 个硬编码中文标题（`PtiloSettingsScreen.kt:72-80`）迁成 `LabelRef("外观与详情")`
  ⇒ **零 i18n 回归**，且日后补翻译只是加一个 key，不改调用点。
- 5 个已翻译的迁成 `LabelRef("网络与直连", "catNetworkTitle")`。
- 代价（诚实记账）：漏翻在编译期不可见，只能靠护栏 6 保证 zh 非空 + 覆盖率报告可见。
  这是决策 7 换取「P0 可独立合并」的应付代价。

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

### 6.1 生成边界

**生成**：从分组 data class 的**主构造属性**生成
1. `SettingKey` 稳定字符串常量（形如 `cards.cardCornerRadiusDp`）
2. registry：key ↔ get/set lens（**一份生成，get 与 set 不可能再不对称**）
3. 每个字段的类型标签（供 renderer 自动匹配 EditorSpec）
4. `PtiloLabelTable`（见 §4.1）

**不生成**：任何 `@Composable`。renderer 走手写 DSL。

**复合字段处理**（关键，否则 round-trip 护栏有洞）：
集合(25) + 复合 data class(10) 这 ~35 个字段，KSP 照样生成 key，但标为 `EditorSpec.Composite`，
**必须显式注册 editorId**；未注册则测试红。这样「漏进 schema」和「进了 schema 但没人渲染」都被拦住。

### 6.2 排除名单（决策 8）

`ShaftNativeSettings`（`Models.kt:285`，**52 字段**）是上游 Shaft 兼容态而非用户设置，排除在 schema 外。

```kotlin
@SettingsSchemaExclude          // 标在分组类上
data class ShaftNativeSettings(...)
```

- 用**注解 opt-out**，不用 build 配置里的硬编码名单：新分组默认纳入，忘了标注 = 被纳入
  （可见、可测），失败方向是安全的；反过来用白名单，忘了加就是静默缺失。
- 实测支持排除：`SettingsKeyAccess.kt` 现有 36 个唯一 key 的前缀只有 ui / network / download / search
  四类，**零个 `shaft.*`** ⇒ 排除不破坏 CLI 现状，也不需要兼容期。
- 代价记账：这份名单是第 17 件需要维护的东西，所以配护栏 7——**排除集必须恰好等于
  `{ShaftNativeSettings}`**，想扩大名单就得改测试，不能悄悄加。

### 6.3 版本字段（决策 9）

```kotlin
data class SettingsSchema(val version: Int, val nodes: List<SettingNode>)
```

职责边界必须钉死，否则版本字段会退化成第四份真源：

- **磁盘格式已有自己的版本**：`infrastructure/storage/.../PtiloRoomDatabase.kt:377` 的
  `prefKey = "ptilo_settings_v2"`，整个 `PtiloSettings` 序列化成**单行 JSON blob**，
  由 `ShaftSettingsCompat.importFromJson` / `exportToJson`(:380,:383) 独占读写。
- 所以设置值**不是** key→value 表存储 ⇒ **schema version 不负责值迁移**。值迁移继续归
  `ShaftSettingsCompat.kt`（922 行），本次不动它。
- schema version 只作 **key/锚点消费方的契约版本**：CLI、搜索索引、深链、Bento 布局元数据。
  消费者读到不认识的 version 就**拒绝解释而非猜测**。
- 两个版本互不引用：`ptilo_settings_v2` 描述「磁盘 blob 长什么样」，schema version 描述
  「这份 key 集合是哪一版」。护栏 8 断言二者独立变化。

## 七、护栏测试

| # | 断言 | 落点 | 治什么 |
| :- | :-- | :-- | :-- |
| 1 | 每个公开叶子字段都有 key，且 string round-trip 回写等价 | 扩展 `PtiloSettingsAbiTest`（已是反射式） | 漏进 schema |
| 2 | 非 round-trip 字段必须声明 `Composite` **且**有注册 editor | 同上 | 进了 schema 但没人渲染 |
| 3 | 向已迁分区插入一个 item 后，所有 key 仍解析到原标题 | 新建 `SettingsAnchorTest` | **60+ magic int 漂移** |
| 4 | 搜索索引每条的 key 都存在于 registry | 同上 | 29 条手写条目漂移 |
| 5 | CLI key 覆盖率 = registry 全量（不再是 36），且 get/set 由同一份 lens 派生 | `infrastructure/config` 测试 | 第三真源 + get/set 不对称 |
| 6 | 每个 `LabelRef.zh` 非空；每个非 null `key` 都存在于 `PtiloLabelTable`；输出 en/ja 覆盖率报告（**不 fail**） | `:core:settings-schema` 测试 | 决策 7 把漏翻从编译期挪走后的补偿 |
| 7 | 排除集**恰好等于** `{ShaftNativeSettings}` | 同上 | 决策 8 的名单不得静默长大 |
| 8 | schema version 与 `ptilo_settings_v2` 互不引用，各自独立递增 | 同上 + `infrastructure/storage` 测试 | 决策 9 不退化成第四真源 |

第 3 条是本次的核心可测收益：**它必须能在旧代码上失败**（阳性对照），否则等于没尺。
第 6 条的覆盖率报告刻意设为不 fail——决策 7 选择了运行期回落，就不该用测试把 P0 卡死在翻译上；
但报告要存在，让缺口可见而不是静默。

## 八、分阶段路线

- **P0 schema 核心**：建 `:core:settings-schema`（采用 `:core:contracts` 的 KMP source-set 结构），落 `SettingNode` / `EditorSpec` /
  `SettingKey` 契约。**不碰任何 UI**，不改任何现有面板。可独立合并。
- **P1 KSP + registry + 护栏 1/2/6/7**：接 KSP 生成 key、lens 与 `PtiloLabelTable`；写 round-trip、
  Composite、label 回落与排除集断言。`ShaftNativeSettings` 在此阶段打上 `@SettingsSchemaExclude`。
  此阶段结束时**新加字段漏进 schema 就会被测试拦住**——即使 UI 一行没改。
  决策 7 选运行期回落的直接好处在此兑现：**P0+P1 不需要任何翻译工作即可合并**。
- **P2 三分区迁移**：外观·主题 / 画框·卡片 / 导航。每块加 `engineLayout` 式回退开关，
  旧面板保留。迁移时同步接上预览槽（这三块正是已手写过三次「预览+配置共存」的地方：
  `PtiloCardCustomizeDialog.kt` / `PtiloThemeSettingsPane.kt` / `PtiloShapeSettingsSection.kt`）。
  8 个硬编码中文标题与 5 个已翻译标题在本阶段一并迁成 `LabelRef`。
- **P3 锚点与 CLI 收口**：护栏 3/4/5/8 上线；`SettingsKeyAccess.kt` 的两处手写 `when` 改为 registry 派生，
  CLI 覆盖率 **36 → 全量**，且 get/set 不对称从此不可能；搜索索引改 key 引用。
- **P4 Bento renderer**：消费同一份 schema 的 `BentoSpec`，只作用于视觉类分区，带切换开关与回退。
  跳转胶囊、搜索、haptics 必须在 Bento 形态下继续工作（第 3 条决策的硬约束）。

P0/P1 不含任何视觉变化，收益全部可测；P4 才是视觉收益。两者之间不存在必须一起做的耦合。

## 九、明确不做

- **不动老 Tomato 设置系统**：`shared/src/commonMain/.../ui/settingsScreen/` 共 **43 个文件**
  （Alarm / Timer / Topics / About，`viewModel/SettingsKey.kt` 仅 36 行的小枚举，与 CLI 那 36 个 key 无关）。
  它与 `PtiloSettings*` 是**两套并行系统**，去留是独立项目，本次不碰、不迁、不删。
- 不做 ~346 字段的一次性全量迁移。
- 不用 KSP 生成 Composable（等于写编译器）。
- 不引入 §2.7 四个库中的任何一个。
- 不改 list-detail 双栏骨架（第 4 条决策）。
- 不为 35 个复合字段强行做通用 renderer——它们走注册式专用编辑器。
- **不补齐翻译**：8 个硬编码中文标题迁成 `LabelRef` 后仍是中文，en/ja 缺口靠护栏 6 的报告可见，不靠本轮填。
- 不把 346 个设置 label 塞进 `PtiloStrings`（会到 1463 行，撞 AGENTS.md 上限）；新增文案走独立文件。
- 不动 `ShaftSettingsCompat.kt`（922 行）与 `ptilo_settings_v2` 的磁盘格式（决策 9 的边界）。

## 十、未决

决策 7/8/9 已把原 §十 的 1、3、4 三条关闭。剩余：

1. **老 Tomato `settingsScreen/` 43 文件的去留时点**——P2 之后评估，还是等 P4 Bento 落地后一起？
   倾向 P2 之后：P2 会暴露两套系统的重叠面（`settingsScreen/screens/AppearanceSettings.kt` 与
   `PtiloSettingsDetailPanes.kt` 的 `AppearanceSettingsDetailPane` 同名不同物），届时判断成本最低。
2. **`PtiloSettingsStrings.kt` 的分文件粒度**：按语言分三个文件，还是按设置分区分块？
   前者利于翻译外包，后者利于 review。P2 前定即可，不卡 P0/P1。
3. **schema version 的递增触发条件**：key 集合任何增删都递增，还是只有**破坏性**变更（删 key / 改 key 名）
   才递增？前者安全但会让消费方频繁拒绝解释，后者需要定义「破坏性」。P3 前定。
