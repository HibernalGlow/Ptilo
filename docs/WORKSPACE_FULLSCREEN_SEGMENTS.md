# 手机工作区的全屏切换

Ptilo 的 `venire` 分支通过 `venire_workspace_bubbles` 接入全屏工作区。普通入口交给共享控制器选择窗口模式。主界面打开气泡时默认全屏，显式切到悬浮窗后可在悬浮窗里换页。

在「工作区气泡与摆位」里，`navigation.workspaceIslandPresentation` 的默认值是 `pill`。手机上一个气泡显示白条，多个气泡按当前顺序各显示一段。点击另一段直接切换，点击当前段打开管理面板。选择 `full` 可常显面板。颜色由已保存的工作区标识决定，不需要读取封面或另存颜色。

## 适配范围

路径相对 `flutter/lib/`。下列位置是 Ptilo 的页面装配与入口，窗口状态由共享核心维护。外部插件无法覆盖调用方显式传入的窗口模式，也无法移除页面内部的重复操作。因此在这些适配点接线，未复制上游或引入补丁文件。

- `workspace/ptilo_workspace_frame.dart` 的 `_buildGallery` 和 `workspace/ptilo_workspace_navigation.dart` 的 `_openTagSearch`、`_openTagSearchInBubble`、`_openSpecialPanelOrTab` 负责普通面板入口和角落气泡的互斥。
- `workspace/ptilo_workspace_surfaces.dart` 的 `_buildRetainedSurfaces` 和 `workspace/ptilo_workspace_sites.dart` 的 `_buildStandaloneBubbleStage` 接入偏好与 `ptilo_interactive_workspace.dart` 的 `_selectAndHydrateBubble`。同一库内的导航方法与详情栈已按职责拆开，`workspace/ptilo_workspace_tab_details.dart` 保存原有的 `_PtiloWorkspaceRuntimeSnapshot`、`_PtiloDetailTabEntry`、`_PtiloTabDetailStack`。
- `workspace/ptilo_workspace_sync_actions.dart` 的 `openArtistBubble`、`openNovelBubble`、`pinArtworkToBubble` 和 `workspace/ptilo_workspace_search_bubbles.dart` 的 `openTelegramMessageBubble`、`selectTelegramSearchBubble`、`openTelegramProfileBubble`、`openDetailTagSearch`、`openPixivArtistSearch` 取消强制悬浮。
- `features/detail/ptilo_artist_workspace.dart` 的 `_openSearch`、`features/discover/ptilo_recommended_artists_store.dart` 的 `showPtiloArtistRecommendations`、`features/web_media/ptilo_browser_bubble.dart` 的 `openPtiloBrowserBubble`、`features/search/ptilo_search_interaction.dart` 的 `_saveCurrentSearchToBubble` 使用共享默认行为。
- `features/reader/ptilo_novel_workspace_view.dart` 与 `workspace/ptilo_special_panel_bubble_actions.dart` 的 `build` 在宿主接管时隐藏重复的窗口按钮。搜索页 `features/search/ptilo_search_view.dart` 的 `_buildContent` 调用同库 `ptilo_search_header.dart` 的 `_buildSearchHeader`，避免在本地榜单重复注册转入气泡按钮。
- `features/settings/ptilo_settings_navigation_live_stage.dart` 的 `_buildStage` 在气泡编辑区使用同库 `ptilo_settings_navigation_workspaces.dart` 的 `_workspaceIslandOptions`。检索入口位于 `ptilo_settings_search_index.dart` 的 `_settingsEntries`，字段目录见 `ptilo_settings_schema_part_d.dart` 的 `kPtiloSettingsSchemaPartD`。

## 验证

`flutter/test/workspace-navigation/ptilo_fullscreen_workspace_test.dart` 在 400 × 890 的视口中打开三个面板，直接点按分段，检查页面占满、操作去重、输入框可点击和设置页实例保留。另一个用例点击导航编辑区的两个选项，分别验证选中态与发给 `settings.set` 的值。运行时可使用 Dart 编译参数 `ISLAND_FRAMES`、`ISLAND_FONT` 和 `ISLAND_ICONS` 指定采集目录、中文字体与 Material 图标字体。默认测试不会写出图片。
