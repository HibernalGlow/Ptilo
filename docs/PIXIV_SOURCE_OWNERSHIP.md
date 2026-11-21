# PiPixiv 与 Pixiv-Shaft 的源码归属

本文件定义 Ptilo 的 Pixiv 集成边界。目标是把两个上游子仓库拼合成一套 CMP 宿主，避免在 Ptilo 中复制已经由上游维护的实现。

## 唯一优先来源

| 能力 | 唯一优先来源 | Ptilo 允许保留的内容 |
| --- | --- | --- |
| ECH、ECH 配置、TLS socket、DirectSocket | **PiPixiv** | `PiPixivApiBridge` 薄转发，不复制实现 |
| Pixiv API/OAuth/图片主机常量 | **PiPixiv** | domain 映射和请求编排 |
| 通用 Pixiv API/DTO | **PiPixiv 优先** | 仅补充 Ptilo domain adapter；已有模型不另造一份 |
| 搜索增强、筛选参数和搜索选项 | **Pixiv-Shaft** | Ptilo UI/domain adapter |
| Discover、ranking、推荐扩展接口 | **Pixiv-Shaft** | Ptilo UI/domain adapter |
| 直连诊断、目标探测、CDN trace | **Pixiv-Shaft** | Ptilo 展示层映射 |
| Cronet、QUIC、HTTP/3 传输 | **Pixiv-Shaft** | 平台安装桥接 |
| Web Novel HTML/图片解析 | **Pixiv-Shaft** | Ptilo reader/domain 映射 |
| 下载续传、阶段存储、完整性校验 | **Pixiv-Shaft** | Ptilo 任务与存储 adapter |
| CMP 宿主、domain、UseCase、CLI/MCP | **Ptilo** | 只组合两个上游，不复制上游实现 |

当两边实现同一项能力时，按表中的唯一优先来源处理。另一份实现不得继续扩展为平行版本；需要兼容时只在边界处加 adapter，并记录原因。

## PiPixiv 的接入方式

`infrastructure/pipixiv-transport/build.gradle.kts` 使用 `fileTree` 直接把
`upstream/pipixiv` 中选定的源码根加入 Kotlin 编译任务：

- `common/network/src/androidJvmMain/kotlin`：ECH/TLS、DirectSocket、ECH 配置与 OkHttp 扩展；
- `common/data/src/commonMain/kotlin`：Pixiv 主机常量；
- `common/core/src/commonMain/kotlin`：上游 JSON 配置；
- 不把这些文件同步到 `build/generated`，也不在 Ptilo 源码中复制实现。

`infrastructure/pixiv-network` 只依赖 `:infrastructure:pipixiv-transport`，通过
`PiPixivApiBridge.kt` 暴露最小边界：主机常量、ECH、直接连接和图片 TLS client。桥接层不包含 TLS、ECH 或 socket 逻辑。

`PtiloBootstrapBinding.kt` 是为 PiPixiv 的可选应用偏好依赖提供的最小编译绑定，不代表复制 PiPixiv 的偏好模型。

## Shaft 的接入方式

Shaft 能力统一放在 `org.ptilo.infrastructure.network.shaft` 包中，分为两类：

1. **上游源码选择**：通过 Gradle 的受控同步任务从 `upstream/pixiv-shaft` 生成构建输入，来源始终是 Shaft 子仓库；
2. **Ptilo 薄 adapter**：只负责把 Shaft 的能力接到 Ptilo 的 domain、平台 target 和持久化任务，不重写 Shaft 算法。

这样做是为了隔离 Shaft 的 Android 应用层依赖，同时让 `git submodule update --remote upstream/pixiv-shaft` 后可以在编译阶段尽早发现上游 API 变化。

## 变更规则

1. 先在 PiPixiv、Pixiv-Shaft 中搜索现成实现，再决定是否新增 Ptilo 代码。
2. PiPixiv 的新能力优先接入 `pipixiv-transport` 的 source root 或桥接层，禁止手工复制到 `pixiv-network`。
3. Shaft 独有能力放在 `network/shaft`，不要把 Shaft 实现混入 Ptilo 通用网络层。
4. Ptilo 只维护 domain 映射、组合、平台生命周期和 CLI/MCP 适配。
5. 上游更新后先运行两个上游边界模块的测试，再运行 `pixiv-network` 编译和测试。
6. 两个上游都没有的能力才允许在 Ptilo 补充，且应保持为薄 adapter；若形成独立能力，应回馈到对应上游。
