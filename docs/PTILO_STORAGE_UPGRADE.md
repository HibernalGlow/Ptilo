# Ptilo 本地数据库升级

升级前先关闭旧版桌面 GUI，并暂停调用旧版 `ptilo` 的定时任务及 MCP 进程。GUI、CLI 和 MCP 应一起升级，不支持新旧版本混用。不要在运行中复制或移走数据库文件及其 WAL。

新版 Desktop GUI、CLI 和 MCP 共用 `~/.ptilo/ptilo_room.db`。首次运行会尝试从旧 `~/.ptilo/ptilo.db` 只读导入并校验；旧文件保留，不再用作运行中的数据库。失败时会终止启动，修复原因后可以重试，不要手动把旧文件覆盖到新路径。回退旧版时，旧文件只包含切换前的数据；新版写入不会反向同步。

Android 继续使用应用私有目录中的 `ptilo_room.db`，既有数据走原地 Room 迁移。统一数据库代码不代表 Android 和桌面的文件会自动同步。

## GUI 关闭后定时采集

在搜索页的「本地热度榜 → 采集设置」中，为需要后台更新的预设启用自动采集。macOS 可用 `launchd` 定期执行安装后的 `ptilo --no-input --json preset collect`。用 `--mode refresh` 只运行到期的热度重采，或用 `--preset <ID>` 手动指定一个预设。GUI 与 CLI 共用数据库调度租约；退出码 `4` 表示本轮未全部完成，输出包含任务状态和下次可重试时间。旧版 CLI 应从 LaunchAgent 配置中移除，避免继续向旧文件写入。
