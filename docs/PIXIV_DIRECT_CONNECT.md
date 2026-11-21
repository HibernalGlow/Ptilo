# Pixiv 直连与上游边界

```sh
git submodule update --init upstream/pixiv-shaft upstream/pipixiv
```

| 来源 | 接入位置 | 职责 |
| --- | --- | --- |
| `upstream/pipixiv`（Apache-2.0） | `:infrastructure:pipixiv-transport` 的文件白名单 | 直接编译 `common/network/src/androidJvmMain/kotlin` 的 `OkHttpEch.kt`、`PixivEchConfig.kt`、`PixivEchTls.kt`、`DirectSocketFactory.kt`；`Constants.kt` 与 `Json.kt` 来自上游各自的 `commonMain`。不复制、不生成、不重写包名。 |
| `PiPixivTransportAdapter.kt` 与 `PiPixivApiBridge.kt` | 独立传输模块与 Ptilo 的 `androidJvmMain` | 将上游 `bypassECH`、图床 TLS 工厂与直连 Socket 装配到各自的 OkHttp 客户端。ECH 客户端保留上游 DNS 的候选顺序与配置轮换，只在 Ptilo 路由层丢弃本地 TUN 的 `198.18.0.0/15` 假地址。`PtiloBootstrapBinding.kt` 只为上游的默认 DoH 常量提供编译接口，不引入 PiPixiv 的应用偏好模型。 |
| `upstream/pixiv-shaft` | 对应 `shaft/` 下的 Android、JVM 与共用适配层 | QUIC/Cronet、搜索增强、下载续传与图片完整性。QUIC 后端只接管其选中的请求，不给共享 OkHttp 客户端安装另一套 ECH、TLS 或 Socket 工厂。 |
| Ptilo | `PixivNetworkDispatcher`、`PixivNetworkFactory` | 目标路由、代理优先级、通用 DNS 策略、请求头、回退与诊断；不实现 ECH 协议、配置解析、轮换或证书验证。 |

- 「直连模式」开启后，App API 与 OAuth 的「自动选择」优先走 PiPixiv ECH。「ECH 加密连接」要求 ECH 成功，不回退；证书和原始主机名始终验证。显式 HTTP/SOCKS 与 API 反代优先于自动 ECH。
- PiPixiv 当前固定版本只为 App API 和 OAuth 强制 ECH。Web 自动模式使用兼容 HTTPS，也可以显式选 QUIC；已有 Web ECH 设置会报不支持，请切回自动。图片由 PiPixiv 的独立 No-SNI 路径负责，仍验证证书及图床主机名。
- App API 与 OAuth 使用隔离的 ECH 客户端，拒绝将非官方目标当成严格 ECH。QUIC 遇到连接故障时只允许无请求体的 GET／HEAD 回退，不重放 OAuth POST。
- 浏览器登录页或 Android WebView 仍使用各自网络栈；应用内 OAuth 令牌请求才使用上述直连策略。

同步时分别更新对应子模块的 gitlink。优先检查上游源路径、消费接口及 Conscrypt 版本；如果上游扩展 ECH 目标，更新 Ptilo 的目标映射，不在 Ptilo 另造 TLS 策略。

```sh
./gradlew :infrastructure:pipixiv-transport:test :infrastructure:pixiv-network:jvmTest
PTILO_ECH_LIVE_TEST=1 ./gradlew :infrastructure:pixiv-network:jvmTest --tests '*PixivEchLiveTest' --rerun
./gradlew :infrastructure:pixiv-network:testAndroidHostTest :androidApp:assembleFossDebug
```

Android 和 JVM 使用对应平台的 Conscrypt artifact。OkHttp 主库、日志和 MockWebServer 从同一个版本目录解析，避免传输模块与 Shaft 测试运行在不同的 API 版本。

「Shaft 完整直连测试」只在配置了 PxveAPI 反代时探测转发路径。否则用各目标的实际设置请求官方 App API、OAuth、Web 和图片，区分应用层响应与 CDN 阻断。OAuth 无凭据测试的 HTTP 400 是预期结果，不代表账号登录成功。
