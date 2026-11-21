# Pixiv 直连

```sh
git submodule update --init upstream/pixiv-shaft upstream/pipixiv
```

Ptilo 的 Android、桌面与 CLI 默认构建通过 Gradle 引入 Conscrypt，不需要另外安装 Rust、NDK 或复制 ECH 库。API 和 OAuth 的严格 ECH 信任策略及直连 Socket 取自 Apache-2.0 许可的 PiPixiv 子模块，使用其固定提交，不引入整个上游应用。

- 开启「直连模式」，App API、OAuth 和 Web API 保持「自动选择」即可优先尝试 ECH。选「ECH 加密连接」可要求服务端接受 ECH，并禁止回退到其他传输。仍需通过双方约定的 TLS 验证：证书信任链与原请求主机名均须匹配。
- ECH 配置使用多个直连 DoH 端点，首个解析器超时或返回无效记录时会尝试其他端点。自动模式仅在 ECH 无法建立时尝试 QUIC 或兼容 HTTPS，不会因证书错误而降级。QUIC 连接出错后只允许无请求体的 GET／HEAD 回退，不重发 OAuth POST。
- App API、OAuth、Web 各自通过各自的 CDN DNS 别名查找真实地址，保持原始 HTTPS URL。App API 和 OAuth 不使用网站的 ECH 入口作为回退。ECH 直连不使用系统代理，与显式 HTTP/SOCKS 或 API 反代不可并用。
- 图片使用独立路线：官方图床在直连时省略 SNI，仍正常验证证书和原图床域名。自定义图床不会修改 SNI。
- 浏览器登录页或 Android WebView 仍使用各自的网络栈；应用内 OAuth 令牌请求使用上述直连策略。

无需账号凭据即可用真实业务端点验证当前网络：

```sh
PTILO_ECH_LIVE_TEST=1 ./gradlew :infrastructure:pixiv-network:jvmTest --tests '*PixivEchLiveTest' --rerun
```

测试验证 App API 返回应用层 JSON、OAuth 请求到达 Pixiv 令牌端点，Web AJAX 返回实际作品元数据，以及图片真正可下载。只得到 HTTP 403/421 不算成功。OAuth 无凭据测试返回应用层错误是预期行为，不能用来判断登录是否已成功。
