import 'package:flutter/material.dart' hide WidgetSpan;

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_composable_setting_widgets.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_site_login_dialog.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版 `PtiloMePage.kt`（Material 3 Expressive「我的」小组件控制台）：
/// - 顶部精简 Expressive 账号条（头像、登录态胶囊、主页/切换账号弹窗入口）；
/// - 主体基于 `venire_widget_board` 的 `packWidgetSlots` 驱动 9 枚响应式小组件（桌面 4 列 / 手机 2 列，0 空隙拼合）；
/// - 支持编辑布局模式（切换 1×1 / 2×1 / 2×2 / 4×2 跨度、调整顺序、一键恢复默认），并持久化至 Kotlin 后端。
class PtiloMePage extends StatefulWidget {
  const PtiloMePage({
    super.key,
    required this.controller,
    required this.settingsStore,
    required this.sidebarExpanded,
    required this.onToggleSidebarExpanded,
    required this.onNavigateTab,
    this.onOpenLibrarySection,
    required this.onOpenDetail,
    this.showBackButton = false,
    this.onBack,
    this.topBarBubble,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final bool sidebarExpanded;
  final VoidCallback onToggleSidebarExpanded;
  final ValueChanged<PtiloTab> onNavigateTab;
  final ValueChanged<int>? onOpenLibrarySection;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final bool showBackButton;
  final VoidCallback? onBack;
  final Widget? topBarBubble;

  @override
  State<PtiloMePage> createState() => _PtiloMePageState();
}

class _PtiloMePageState extends State<PtiloMePage> {
  bool _isEditing = false;
  int _shapeShuffleSeed = 0;

  void _shuffleShapes() {
    final nextSeed = _shapeShuffleSeed + 1;
    setState(() => _shapeShuffleSeed = nextSeed);
    widget.settingsStore.updateMePlacements(
      VenireWidgetBoard.assignUniqueRandomShapes(
        widget.settingsStore.mePlacements,
        seed: nextSeed,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: Listenable.merge([widget.controller, widget.settingsStore]),
      builder: (context, _) {
        final isPhone = VenireViewportScope.isCompactOf(context);
        final columns = isPhone ? 2 : 4;
        final cellHeight = isPhone ? 156.0 : 148.0;
        final spacing = isPhone ? 10.0 : 12.0;
        final horizontalPad = isPhone ? 14.0 : 24.0;



        final activeSite = PtiloActiveSiteScope.of(context);
        final accountHeader = _MeCompactAccountHeader(
          controller: widget.controller,
          site: activeSite,
          isPhone: isPhone,
          onOpenAuth: () {
            if (activeSite.isExternal) {
              showPtiloSiteLoginDialog(
                context,
                siteId: activeSite.sourceId,
                siteName: activeSite.displayName,
                controller: widget.controller,
                settingsStore: widget.settingsStore,
              );
              return;
            }
            showPtiloAuthManageDialog(context, widget.controller);
          },
          onOpenProfile: () {
            if (activeSite.isExternal) {
              if (activeSite.baseUrl.isNotEmpty) {
                widget.controller.openExternalUrl(activeSite.baseUrl);
              }
              return;
            }
            showPtiloPersonalProfileDialog(
              context,
              widget.controller,
              onOpenLibrary: () => widget.onNavigateTab(PtiloTab.library),
              onOpenFollowing: () => widget.onNavigateTab(PtiloTab.following),
            );
          },
          onOpenSettings: () => widget.onNavigateTab(PtiloTab.settings),
        );
        final recommendHistoryTile = activeSite.isExternal
            ? _MeQuickActionBentoTile(
                tileKey: const ValueKey('me_recommend_history_bento_tile'),
                isPhone: isPhone,
                icon: Icons.open_in_new_rounded,
                label: '打开 ${activeSite.displayName}',
                onTap: () {
                  if (activeSite.baseUrl.isNotEmpty) {
                    widget.controller.openExternalUrl(activeSite.baseUrl);
                  } else {
                    showPtiloSiteLoginDialog(
                      context,
                      siteId: activeSite.sourceId,
                      siteName: activeSite.displayName,
                      controller: widget.controller,
                      settingsStore: widget.settingsStore,
                    );
                  }
                },
              )
            : _MeQuickActionBentoTile(
                tileKey: const ValueKey('me_recommend_history_bento_tile'),
                isPhone: isPhone,
                icon: Icons.history_rounded,
                label: t.ptilo.recommend_history,
                onTap: () => openPtiloRecommendationHistory(
                  context,
                  widget.controller,
                  widget.onOpenDetail,
                  settingsStore: widget.settingsStore,
                ),
              );
        final settingsTile = _MeQuickActionBentoTile(
          tileKey: const ValueKey('me_settings_entry_bento_tile'),
          isPhone: isPhone,
          icon: Icons.settings_rounded,
          label: t.ptilo.settings,
          usePrimaryContainer: true,
          onTap: () => widget.onNavigateTab(PtiloTab.settings),
        );

        return VenireTopEdgeRefresh(
          onRefresh: widget.controller.refreshMeOverview,
          child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 1160),
            child: ListView(
              key: const ValueKey('ptilo_me_page'),
              restorationId: 'me_scroll',
              padding: EdgeInsets.fromLTRB(
                horizontalPad,
                isPhone ? 10 : 16,
                horizontalPad,
                isPhone ? 110 : 40,
              ),
              children: [
                if (isPhone) ...[
                  PtiloTopBarPageHost<void>(
                    pageId: PtiloTopBarPageIds.me,
                    settingsStore: widget.settingsStore,
                    brandTitle: PtiloTab.me.label,
                    showBrandBar: true,
                    showBackButton: widget.showBackButton,
                    onBack: widget.onBack,
                    topBarBubble: widget.topBarBubble,
                    onSync: widget.controller.triggerCloudSync,
                    onOpenSettings: () =>
                        widget.onNavigateTab(PtiloTab.settings),
                    onOpenSearch: () => widget.onNavigateTab(PtiloTab.search),
                    onOpenQuickReview: () =>
                        widget.onNavigateTab(PtiloTab.quickReview),
                  ),
                  const SizedBox(height: 10),
                  accountHeader,
                  const SizedBox(height: 10),
                  Row(
                    children: [
                      Expanded(child: recommendHistoryTile),
                      const SizedBox(width: 10),
                      Expanded(child: settingsTile),
                    ],
                  ),
                ] else ...[
                  Align(
                    alignment: AlignmentDirectional.centerStart,
                    child: PtiloWorkspaceTitleAnchor(
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          const PtiloBrandLogo(size: 26),
                          const SizedBox(width: 8),
                          Text(
                            PtiloTab.me.label,
                            style: Theme.of(context).textTheme.headlineSmall
                                ?.copyWith(fontWeight: FontWeight.w800),
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 12),
                  IntrinsicHeight(
                    child: Row(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Expanded(flex: 3, child: accountHeader),
                        const SizedBox(width: 12),
                        Expanded(flex: 1, child: recommendHistoryTile),
                      ],
                    ),
                  ),
                ],
                SizedBox(height: isPhone ? 16 : 18),
                VenireWidgetBoardHeader(
                  title: '我的工作台',
                  isEditing: _isEditing,
                  doneLabel: t.ptilo.finish_layout,
                  resetLabel: t.ptilo.restore_defaults,
                  editButtonKey: const ValueKey('me_board_edit_toggle'),
                  onShuffleShapes: _shuffleShapes,
                  onToggleEditing: () =>
                      setState(() => _isEditing = !_isEditing),
                  onResetBoard: widget.settingsStore.resetMePlacements,
                ),
                if (_isEditing) ...[
                  const SizedBox(height: 8),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 14,
                      vertical: 8,
                    ),
                    decoration: BoxDecoration(
                      color: Theme.of(
                        context,
                      ).colorScheme.secondaryContainer.withValues(alpha: 0.65),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Row(
                      children: [
                        GlyphIcon(AppGlyphs.palette, size: 16, color: Theme.of(
                            context,
                          ).colorScheme.onSecondaryContainer),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            '点击任意小组件或「外观」按钮可自定义无边框、透明、异形容器与标题栏（常态右键也可直达）',
                            style: Theme.of(context).textTheme.labelMedium
                                ?.copyWith(
                                  color: Theme.of(
                                    context,
                                  ).colorScheme.onSecondaryContainer,
                                ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        FilledButton.tonalIcon(
                          key: const ValueKey('me_board_add_setting_widget'),
                          onPressed: () => showPtiloAddSettingWidgetDialog(
                            context,
                            store: widget.settingsStore,
                            controller: widget.controller,
                            boardId: 'me',
                          ),
                          icon: const GlyphIcon(AppGlyphs.add, size: 16),
                          label: const Text('添加设置小组件'),
                        ),
                      ],
                    ),
                  ),
                ],
                SizedBox(height: isPhone ? 10 : 12),
                Builder(
                  builder: (context) {
                    final settingEntries = ptiloComposableSettingEntries(
                      context,
                      store: widget.settingsStore,
                      controller: widget.controller,
                      onOpenSettings: () =>
                          widget.onNavigateTab(PtiloTab.settings),
                    );
                    return VenireWidgetBoard(
                      gridKey: const ValueKey('ptilo_me_super_grid'),
                      slotKeyPrefix: 'me_slot_',
                      placements: widget.settingsStore.mePlacements,
                      isEditing: _isEditing,
                      columns: columns,
                      cellHeight: cellHeight,
                      spacing: spacing,
                      shapeShuffleSeed: _shapeShuffleSeed,
                      moveUpTooltip: t.ptilo.move_forward,
                      moveDownTooltip: t.ptilo.move_back,
                      titleResolver: (id) => switch (id) {
                        PtiloMeWidgetIds.library => t.ptilo.bookmarks_footprints,
                        PtiloMeWidgetIds.downloads => t.ptilo.download_queue,
                        PtiloMeWidgetIds.cardStyle => t.ptilo.illustration_card,
                        PtiloMeWidgetIds.appearance => t.ptilo.appearance_theme,
                        PtiloMeWidgetIds.dockNav => t.ptilo.dock_navigation,
                        PtiloMeWidgetIds.systemQuick =>
                          t.ptilo.image_host_system,
                        PtiloMeWidgetIds.quickReview => t.ptilo.quick_review,
                        PtiloMeWidgetIds.statistics => t.ptilo.data_center,
                        PtiloMeWidgetIds.followingArtists =>
                          t.ptilo.followed_artists,
                        _ =>
                          resolvePtiloSettingWidgetTitle(
                            context,
                            id,
                            settingEntries,
                          ) ??
                          id,
                      },
                      asyncPacker: (items, cols) async {
                        final res = await widget.controller.client
                            .packWidgetSlotsRust(
                              items: [for (final p in items) p.toJson()],
                              columns: cols,
                            );
                        final rawRects =
                            res['rects'] as List<Object?>? ?? const [];
                        final rects = <WidgetSlotRect>[
                          for (final item
                              in rawRects.whereType<Map<String, Object?>>())
                            WidgetSlotRect(
                              id: (item['id'] as String?) ?? '',
                              index: (item['index'] as num?)?.toInt() ?? 0,
                              col: (item['col'] as num?)?.toInt() ?? 0,
                              row: (item['row'] as num?)?.toInt() ?? 0,
                              colSpan: (item['colSpan'] as num?)?.toInt() ?? 1,
                              rowSpan: (item['rowSpan'] as num?)?.toInt() ?? 1,
                            ),
                        ];
                        if (rects.isEmpty) return null;
                        return WidgetPackResult(
                          rects: rects,
                          totalRows: (res['totalRows'] as num?)?.toInt() ?? 0,
                          columns: (res['columns'] as num?)?.toInt() ?? cols,
                        );
                      },
                      onUpdatePlacements:
                          widget.settingsStore.updateMePlacements,
                      onToggleEditing: () =>
                          setState(() => _isEditing = !_isEditing),
                      itemBuilder: (ctx, scope, editControls) =>
                          _buildWidgetForSlot(
                            ctx,
                            scope,
                            editControls,
                            settingEntries,
                          ),
                    );
                  },
                ),
              ],
            ),
          ),
        ),
        );
      },
    );
  }

  Widget _buildWidgetForSlot(
    BuildContext context,
    VenireWidgetScope scope,
    Widget editControls,
    List<VenireSettingEntry> settingEntries,
  ) {
    return switch (scope.id) {
      PtiloMeWidgetIds.library => MeLibraryWidget(
        scope: scope,
        controller: widget.controller,
        onOpenLibrary: () => widget.onNavigateTab(PtiloTab.library),
        onOpenLibrarySection: widget.onOpenLibrarySection,
        onOpenDetail: widget.onOpenDetail,
        editControls: editControls,
      ),
      PtiloMeWidgetIds.downloads => MeDownloadsWidget(
        scope: scope,
        controller: widget.controller,
        onOpenDownloads: () => widget.onNavigateTab(PtiloTab.downloads),
        editControls: editControls,
      ),
      PtiloMeWidgetIds.cardStyle => MeCardStyleWidget(
        scope: scope,
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onOpenCardSettings: () => widget.onNavigateTab(PtiloTab.settings),
        editControls: editControls,
      ),
      PtiloMeWidgetIds.appearance => MeAppearanceWidget(
        scope: scope,
        settingsStore: widget.settingsStore,
        onOpenThemeSettings: () => widget.onNavigateTab(PtiloTab.settings),
        editControls: editControls,
      ),
      PtiloMeWidgetIds.dockNav => MeDockNavWidget(
        scope: scope,
        sidebarExpanded: widget.sidebarExpanded,
        onToggleSidebarExpanded: widget.onToggleSidebarExpanded,
        settingsStore: widget.settingsStore,
        onOpenNavSettings: () => widget.onNavigateTab(PtiloTab.settings),
        editControls: editControls,
      ),
      PtiloMeWidgetIds.systemQuick => MeSystemQuickWidget(
        scope: scope,
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onOpenNetworkSettings: () => widget.onNavigateTab(PtiloTab.settings),
        editControls: editControls,
      ),
      PtiloMeWidgetIds.quickReview => MeQuickReviewWidget(
        scope: scope,
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onOpenQuickReview: () => widget.onNavigateTab(PtiloTab.quickReview),
        editControls: editControls,
      ),
      PtiloMeWidgetIds.statistics => MeStatisticsWidget(
        scope: scope,
        controller: widget.controller,
        onOpenStats: () => widget.onNavigateTab(PtiloTab.stats),
        editControls: editControls,
      ),
      PtiloMeWidgetIds.followingArtists => MeFollowingArtistsWidget(
        scope: scope,
        controller: widget.controller,
        onOpenFollowingUsers: () {
          final site = PtiloActiveSiteScope.of(context);
          if (site.isCreatorArchive) {
            widget.onNavigateTab(PtiloTab.following);
          } else if (site.isExternal) {
            widget.onNavigateTab(PtiloTab.search);
          } else {
            showPtiloFollowingUsersDialog(context, widget.controller);
          }
        },
        editControls: editControls,
      ),
      _ =>
        buildPtiloSettingBoardSlot(
          context,
          scope: scope,
          editControls: editControls,
          store: widget.settingsStore,
          controller: widget.controller,
          entries: settingEntries,
          onOpenSettings: () => widget.onNavigateTab(PtiloTab.settings),
        ) ??
        const SizedBox.shrink(),
    };
  }
}

class _MeCompactAccountHeader extends StatelessWidget {
  const _MeCompactAccountHeader({
    required this.controller,
    required this.site,
    required this.isPhone,
    required this.onOpenAuth,
    required this.onOpenProfile,
    required this.onOpenSettings,
  });

  final PtiloWorkspaceController controller;
  final PtiloActiveSiteContext site;
  final bool isPhone;
  final VoidCallback onOpenAuth;
  final VoidCallback onOpenProfile;
  final VoidCallback onOpenSettings;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isExternal = site.isExternal;
    final accent = site.accentColor ?? scheme.primary;
    final profile = controller.resolvedActiveAccountProfile;
    final isAuthenticated = isExternal
        ? site.hasCredentials
        : profile.authenticated;
    final displayName = isExternal ? site.displayName : profile.displayName;
    final statusLabel = isExternal
        ? (site.hasCredentials ? '已配置凭据' : '匿名浏览')
        : (isAuthenticated ? t.ptilo.signed_in : t.ptilo.not_signed_in);
    final subtitleText = isExternal
        ? '${site.subtitle} · ${site.credentialSummary}'
        : (isAuthenticated
              ? (profile.accountHandle.isNotEmpty
                    ? '@${profile.accountHandle} · UID ${profile.userId ?? ''}'
                    : (profile.userId != null
                          ? 'UID ${profile.userId}'
                          : t.ptilo.pixiv_user))
              : t.ptilo
                    .shares_multi_account_sign_in_with_desktop_cli_controller_client_transport_transportname(
                      ph1: controller.client.transport.transportName,
                    ));

    return Material(
      key: const ValueKey('me_compact_account_header'),
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(28),
        side: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.28)),
      ),
      clipBehavior: Clip.antiAlias,
      child: Stack(
        children: [
          Positioned(
            right: -22,
            top: -28,
            child: IgnorePointer(
              child: M3EShapeContainer(
                kind: M3EShapeKind.flower,
                width: isPhone ? 116 : 148,
                height: isPhone ? 116 : 148,
                color: scheme.primaryContainer.withValues(alpha: 0.24),
                child: const SizedBox.shrink(),
              ),
            ),
          ),
          Padding(
            padding: EdgeInsets.symmetric(
              horizontal: isPhone ? 16 : 22,
              vertical: isPhone ? 16 : 20,
            ),
            child: Column(
              children: [
                Row(
                  children: [
                    GestureDetector(
                      onTap: isAuthenticated ? onOpenProfile : onOpenAuth,
                      child: M3EShapeContainer(
                        kind: M3EShapeKind.cookie9Sided,
                        width: isPhone ? 54 : 60,
                        height: isPhone ? 54 : 60,
                        color: isExternal
                            ? accent.withValues(alpha: 0.18)
                            : scheme.primaryContainer,
                        child: isExternal
                            ? Center(
                                child: Text(
                                  displayName
                                      .substring(
                                        0,
                                        displayName.length.clamp(0, 2),
                                      )
                                      .toUpperCase(),
                                  style: Theme.of(context).textTheme.titleMedium
                                      ?.copyWith(
                                        color: accent,
                                        fontWeight: FontWeight.w900,
                                      ),
                                ),
                              )
                            : PtiloAvatarImage(
                                url: profile.avatarUrl,
                                name: isAuthenticated
                                    ? profile.displayName
                                    : t.ptilo.guest,
                                client: controller.client,
                                size: isPhone ? 54 : 60,
                              ),
                      ),
                    ),
                    SizedBox(width: isPhone ? 12 : 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Flexible(
                                child: Text(
                                  displayName,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style:
                                      (isPhone
                                              ? Theme.of(context)
                                                    .textTheme
                                                    .titleMedium
                                              : Theme.of(context)
                                                    .textTheme
                                                    .titleLarge)
                                          ?.copyWith(
                                            fontWeight: FontWeight.w800,
                                          ),
                                ),
                              ),
                              const SizedBox(width: 8),
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 8,
                                  vertical: 2,
                                ),
                                decoration: BoxDecoration(
                                  color: isAuthenticated
                                      ? scheme.primaryContainer
                                      : scheme.surfaceContainerHighest,
                                  borderRadius: BorderRadius.circular(999),
                                ),
                                child: Text(
                                  statusLabel,
                                  style: Theme.of(context).textTheme.labelSmall
                                      ?.copyWith(
                                        color: isAuthenticated
                                            ? scheme.onPrimaryContainer
                                            : scheme.onSurfaceVariant,
                                        fontWeight: FontWeight.w700,
                                      ),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 3),
                          Text(
                            subtitleText,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.bodySmall
                                ?.copyWith(color: scheme.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                    if (!isPhone) ...[
                      const SizedBox(width: 12),
                      FilledButton.tonalIcon(
                        key: const ValueKey('me_header_settings_button'),
                        onPressed: onOpenSettings,
                        style: FilledButton.styleFrom(
                          shape: const StadiumBorder(),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 14,
                            vertical: 10,
                          ),
                        ),
                        icon: const GlyphIcon(AppGlyphs.settings, fill: 1.0, size: 16),
                        label: Text(t.ptilo.settings),
                      ),
                      const SizedBox(width: 8),
                      if (!isExternal || site.baseUrl.isNotEmpty)
                        FilledButton.tonalIcon(
                          onPressed: onOpenProfile,
                          style: FilledButton.styleFrom(
                            shape: const StadiumBorder(),
                            padding: const EdgeInsets.symmetric(
                              horizontal: 16,
                              vertical: 10,
                            ),
                          ),
                          icon: GlyphIcon(
                            isExternal
                                ? AppGlyphs.openExternal
                                : AppGlyphs.account,
                            size: 16,
                          ),
                          label: Text(isExternal ? '原站主页' : t.ptilo.homepage),
                        ),
                      const SizedBox(width: 8),
                      FilledButton(
                        key: const ValueKey('me_header_auth_button'),
                        onPressed: onOpenAuth,
                        style: FilledButton.styleFrom(
                          shape: const StadiumBorder(),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 18,
                            vertical: 10,
                          ),
                        ),
                        child: Text(
                          isExternal
                              ? (isAuthenticated ? '站点凭据' : '配置凭据')
                              : (isAuthenticated
                                    ? t.ptilo.switch_account
                                    : t.ptilo.sign_in_now),
                        ),
                      ),
                    ],
                  ],
                ),
                if (isPhone) ...[
                  const SizedBox(height: 14),
                  Row(
                    children: [
                      Expanded(
                        child: FilledButton.tonalIcon(
                          onPressed: onOpenProfile,
                          style: FilledButton.styleFrom(
                            shape: const StadiumBorder(),
                            padding: const EdgeInsets.symmetric(vertical: 11),
                          ),
                          icon: GlyphIcon(
                            isExternal
                                ? AppGlyphs.openExternal
                                : AppGlyphs.account,
                            size: 16,
                          ),
                          label: Text(isExternal ? '原站主页' : '个人主页'),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: FilledButton(
                          key: const ValueKey('me_header_auth_button'),
                          onPressed: onOpenAuth,
                          style: FilledButton.styleFrom(
                            shape: const StadiumBorder(),
                            padding: const EdgeInsets.symmetric(vertical: 11),
                          ),
                          child: Text(
                            isExternal
                                ? (isAuthenticated ? '站点凭据' : '配置凭据')
                                : (isAuthenticated
                                      ? t.ptilo.switch_account
                                      : t.ptilo.sign_in_now),
                          ),
                        ),
                      ),
                    ],
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _MeQuickActionBentoTile extends StatelessWidget {
  const _MeQuickActionBentoTile({
    required this.tileKey,
    required this.isPhone,
    required this.icon,
    required this.label,
    required this.onTap,
    this.usePrimaryContainer = false,
  });

  final Key tileKey;
  final bool isPhone;
  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool usePrimaryContainer;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final badgeBg = usePrimaryContainer
        ? scheme.primaryContainer
        : scheme.secondaryContainer;
    final badgeFg = usePrimaryContainer
        ? scheme.onPrimaryContainer
        : scheme.onSecondaryContainer;
    return Material(
      key: tileKey,
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(24),
        side: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.28)),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: EdgeInsets.symmetric(
            horizontal: isPhone ? 12 : 18,
            vertical: isPhone ? 12 : 16,
          ),
          child: isPhone
              ? Row(
                  children: [
                    M3EShapeContainer(
                      kind: M3EShapeKind.clover4Leaf,
                      width: 34,
                      height: 34,
                      color: badgeBg,
                      child: VenireAutoGlyphIcon.fromIconData(icon, size: 18, color: badgeFg),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Text(
                        label,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                    GlyphIcon(AppGlyphs.chevronForward, size: 18, color: scheme.onSurfaceVariant),
                  ],
                )
              : Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Row(
                      children: [
                        M3EShapeContainer(
                          kind: M3EShapeKind.clover4Leaf,
                          width: 36,
                          height: 36,
                          color: badgeBg,
                          child: VenireAutoGlyphIcon.fromIconData(icon, size: 18, color: badgeFg),
                        ),
                        const Spacer(),
                        GlyphIcon(AppGlyphs.chevronForward, size: 18, color: scheme.onSurfaceVariant),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Text(
                      label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.titleSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ],
                ),
        ),
      ),
    );
  }
}
