# 将本地收藏标签同步至 Pixiv 收藏

此命令读取**桌面端**本地收藏标签，将它们与已收藏作品的原始标签名做完整匹配（忽略大小写、前后空格和开头的 `#`），并为匹配的作品添加 Pixiv 官方收藏标签。它不使用 Pixiv 会员专属的收藏搜索；没有匹配作品的本地标签会列出，不会创建空的官方标签。

先确认 CLI 已登录目标 Pixiv 账号，然后预览：

```sh
ptilo bookmarks tag sync-favorites
```

确认结果后执行：

```sh
ptilo --yes bookmarks tag sync-favorites --apply
```

默认扫描插画和小说的公开、私密收藏。可用 `--type illust|novel`、`--restrict public|private` 缩小范围，`--database /path/to/app_database` 指定桌面偏好数据库，`--delay-ms` 调整请求间隔，根选项 `--account UID` 选择账号。`ptilo bookmarks tag sync-favorites --help` 查看选项。

写入命令会**重新扫描**，并非提交先前保存的预览：期间收藏或标签变化可能改变结果。扫描完整结束后才开始写入；写入前再次读取每件作品的已登记标签，合并新增标签，并在收藏范围改变或数据不完整时停止该作品的更新。读取与提交之间仍可能发生并发修改，无法保证原子性。部分作品失败时会报告失败和已更新数量，可重新预览并重试。该命令不会同步屏蔽标签或修改手机端本地标签。
