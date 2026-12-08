import 'package:flutter/material.dart' hide WidgetSpan;

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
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
    required this.onOpenDetail,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final bool sidebarExpanded;
  final VoidCallback onToggleSidebarExpanded;
  final ValueChanged<PtiloTab> onNavigateTab;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;

  @override
  State<PtiloMePage> createState() => _PtiloMePageState();
}

class _PtiloMePageState extends State<PtiloMePage> {
  bool _isEditing = false;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: Listenable.merge([widget.controller, widget.settingsStore]),
      builder: (context, _) {
        final width = VenireViewportScope.widthOf(context);
        final isPhone = width < 600;
        final columns = isPhone ? 2 : 4;
        final cellHeight = isPhone ? 156.0 : 148.0;
        final spacing = isPhone ? 10.0 : 12.0;
        final horizontalPad = isPhone ? 14.0 : 24.0;

        final accountHeader = _MeCompactAccountHeader(
          controller: widget.controller,
          isPhone: isPhone,
          onOpenAuth: () =>
              showPtiloAuthManageDialog(context, widget.controller),
          onOpenProfile: () => showPtiloPersonalProfileDialog(
            context,
            widget.controller,
            onOpenLibrary: () => widget.onNavigateTab(PtiloTab.library),
            onOpenFollowing: () => widget.onNavigateTab(PtiloTab.following),
          ),
        );
        final recommendHistoryTile = _MeRecommendHistoryBentoTile(
          isPhone: isPhone,
          onTap: () => openPtiloRecommendationHistory(
            context,
            widget.controller,
            widget.onOpenDetail,
            settingsStore: widget.settingsStore,
          ),
        );

        return Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 1160),
            child: ListView(
              key: const ValueKey('ptilo_me_page'),
              restorationId: 'me_scroll',
              padding: EdgeInsets.fromLTRB(
                horizontalPad,
                16,
                horizontalPad,
                isPhone ? 110 : 40,
              ),
              children: [
                if (isPhone) ...[
                  accountHeader,
                  const SizedBox(height: 10),
                  recommendHistoryTile,
                ] else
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
                SizedBox(height: isPhone ? 16 : 18),
                VenireWidgetBoardHeader(
                  title: '我的工作台',
                  isEditing: _isEditing,
                  doneLabel: t.ptilo.finish_layout,
                  resetLabel: t.ptilo.restore_defaults,
                  editButtonKey: const ValueKey('me_board_edit_toggle'),
                  onToggleEditing: () =>
                      setState(() => _isEditing = !_isEditing),
                  onResetBoard: widget.settingsStore.resetMePlacements,
                ),
                SizedBox(height: isPhone ? 10 : 12),
                VenireWidgetBoard(
                  gridKey: const ValueKey('ptilo_me_super_grid'),
                  slotKeyPrefix: 'me_slot_',
                  placements: widget.settingsStore.mePlacements,
                  isEditing: _isEditing,
                  columns: columns,
                  cellHeight: cellHeight,
                  spacing: spacing,
                  moveUpTooltip: t.ptilo.move_forward,
                  moveDownTooltip: t.ptilo.move_back,
                  asyncPacker: (items, cols) async {
                    final res = await widget.controller.client
                        .packWidgetSlotsRust(
                          items: [for (final p in items) p.toJson()],
                          columns: cols,
                        );
                    final rawRects = res['rects'] as List<Object?>? ?? const [];
                    final rects = <WidgetSlotRect>[
                      for (final item in rawRects.whereType<Map<String, Object?>>())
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
                  onUpdatePlacements: widget.settingsStore.updateMePlacements,
                  onToggleEditing: () =>
                      setState(() => _isEditing = !_isEditing),
                  itemBuilder: _buildWidgetForSlot,
                ),
              ],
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
  ) {
    return switch (scope.id) {
      PtiloMeWidgetIds.library => MeLibraryWidget(
        scope: scope,
        controller: widget.controller,
        onOpenLibrary: () => widget.onNavigateTab(PtiloTab.library),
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
        onOpenFollowingUsers: () =>
            showPtiloFollowingUsersDialog(context, widget.controller),
        editControls: editControls,
      ),
      _ => const SizedBox.shrink(),
    };
  }
}

class _MeCompactAccountHeader extends StatelessWidget {
  const _MeCompactAccountHeader({
    required this.controller,
    required this.isPhone,
    required this.onOpenAuth,
    required this.onOpenProfile,
  });

  final PtiloWorkspaceController controller;
  final bool isPhone;
  final VoidCallback onOpenAuth;
  final VoidCallback onOpenProfile;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final auth = controller.authStatus;
    final isAuthenticated = auth?.authenticated == true;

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
                        color: scheme.primaryContainer,
                        child: PtiloAvatarImage(
                          url: auth?.activeAvatarUrl ?? '',
                          name: auth?.activeUserName ?? t.ptilo.guest,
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
                                  isAuthenticated
                                      ? (auth!.activeUserName ??
                                            t.ptilo.pixiv_user)
                                      : t.ptilo.not_signed_in_to_pixiv,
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
                                  isAuthenticated
                                      ? t.ptilo.signed_in
                                      : t.ptilo.not_signed_in,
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
                            isAuthenticated
                                ? '@${auth!.activeUserAccount} · UID ${auth.activeUserId}'
                                : t.ptilo
                                      .shares_multi_account_sign_in_with_desktop_cli_controller_client_transport_transportname(
                                        ph1: controller
                                            .client
                                            .transport
                                            .transportName,
                                      ),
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
                        onPressed: onOpenProfile,
                        style: FilledButton.styleFrom(
                          shape: const StadiumBorder(),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 16,
                            vertical: 10,
                          ),
                        ),
                        icon: const Icon(Icons.person_outline_rounded, size: 16),
                        label: Text(t.ptilo.homepage),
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
                          isAuthenticated
                              ? t.ptilo.switch_account
                              : t.ptilo.sign_in_now,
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
                          icon: const Icon(Icons.person_outline_rounded, size: 16),
                          label: const Text('个人主页'),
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
                            isAuthenticated
                                ? t.ptilo.switch_account
                                : t.ptilo.sign_in_now,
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

class _MeRecommendHistoryBentoTile extends StatelessWidget {
  const _MeRecommendHistoryBentoTile({
    required this.isPhone,
    required this.onTap,
  });

  final bool isPhone;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      key: const ValueKey('me_recommend_history_bento_tile'),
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
            horizontal: isPhone ? 14 : 18,
            vertical: isPhone ? 12 : 16,
          ),
          child: isPhone
              ? Row(
                  children: [
                    M3EShapeContainer(
                      kind: M3EShapeKind.clover4Leaf,
                      width: 34,
                      height: 34,
                      color: scheme.secondaryContainer,
                      child: Icon(
                        Icons.history_rounded,
                        size: 18,
                        color: scheme.onSecondaryContainer,
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Text(
                        t.ptilo.recommend_history,
                        style: textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                    Icon(
                      Icons.chevron_right_rounded,
                      size: 18,
                      color: scheme.onSurfaceVariant,
                    ),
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
                          color: scheme.secondaryContainer,
                          child: Icon(
                            Icons.history_rounded,
                            size: 18,
                            color: scheme.onSecondaryContainer,
                          ),
                        ),
                        const Spacer(),
                        Icon(
                          Icons.chevron_right_rounded,
                          size: 18,
                          color: scheme.onSurfaceVariant,
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Text(
                      t.ptilo.recommend_history,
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
