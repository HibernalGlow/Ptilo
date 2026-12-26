# 下载中心的作品布局

下载中心和留存页共用顶部工作区中的布局按钮。点按切换瀑布流和信息流，长按调整布局与密度。筛选和分组跟随任务列表，切换布局时保留。下载页的布局由 `feed.layout.get/set` 使用 `downloads` 单独存取，重启后恢复。

## Flutter 接入点

以下路径相对 `flutter/lib/`。

- `features/downloads/ptilo_downloads_view.dart` 的 `_buildContent` 将 `layout` 放在默认页面动作首位。`_buildFeed` 以任务 ID 区分同一作品的多次下载。
- `features/library/ptilo_keep_view.dart` 和下载页共用 `features/discover/ptilo_feed_layout_action.dart` 的 `ptiloFeedLayoutAction` 与 `features/discover/ptilo_artwork_feed.dart` 的 `buildPtiloArtworkFeedSliver`。沿用标准作品卡片、普通信息流及合并信息流。
- `features/discover/ptilo_feed_card_adapter.dart` 的 `PtiloFeedCardAdapter` 提供本地优先预览、任务菜单和文件拖放。卡片仍由 `PtiloOverlayArtworkCard`、`PtiloSocialIllustPost` 或 `PtiloCompactSocialPostTile` 渲染。
- `workspace/ptilo_workspace_controller_actions.dart` 的 `downloadFeedArtwork` 保留作品标识。`workspace/ptilo_workspace_hydration.dart` 的 `_hydrateWorkspace` 加载布局偏好。没有新增后端接口或外部补丁。

页面回归测试位于 `flutter/test/media-reader/ptilo_download_feed_test.dart`。Venire 的对应 OpenSpec 能力为 `ptilo-download-center-feed`，稳定 ID 为 `feature.ptilo.download_center_feed_views`。
