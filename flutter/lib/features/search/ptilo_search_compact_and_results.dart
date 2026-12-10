import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 搜索结果视图布局切换按钮（轻触循环瀑布流 / 网格 / 信息流，长按打开密度面板）。
class PtiloSearchLayoutToggleButton extends StatelessWidget {
  const PtiloSearchLayoutToggleButton({
    super.key,
    required this.layoutMode,
    required this.onCycleLayout,
    required this.onOpenLayoutPopover,
    this.compact = false,
  });

  final PtiloFeedLayoutMode layoutMode;
  final VoidCallback onCycleLayout;
  final void Function(Rect? Function() anchorOf) onOpenLayoutPopover;
  final bool compact;

  IconData _iconFor(PtiloFeedLayoutMode mode) => switch (mode) {
    PtiloFeedLayoutMode.masonry => Icons.dashboard_outlined,
    PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
    PtiloFeedLayoutMode.stream => Icons.view_agenda_outlined,
  };

  String _labelFor(PtiloFeedLayoutMode mode) => switch (mode) {
    PtiloFeedLayoutMode.masonry => '瀑布流',
    PtiloFeedLayoutMode.grid => '网格',
    PtiloFeedLayoutMode.stream => '信息流',
  };

  Rect? _anchorRectOf(BuildContext ctx) {
    final box = ctx.findRenderObject() as RenderBox?;
    if (box == null || !box.hasSize) return null;
    return box.localToGlobal(Offset.zero) & box.size;
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tooltip = '布局：${_labelFor(layoutMode)}（轻触切换，长按调密度）';
    if (compact) {
      return Builder(
        builder: (btnCtx) => Tooltip(
          message: tooltip,
          child: Material(
            color: Colors.transparent,
            shape: const StadiumBorder(),
            clipBehavior: Clip.antiAlias,
            child: InkWell(
              key: const ValueKey('ptilo_search_layout_toggle_btn'),
              onTap: onCycleLayout,
              onLongPress: () =>
                  onOpenLayoutPopover(() => _anchorRectOf(btnCtx)),
              child: SizedBox(
                height: 30,
                width: 34,
                child: Center(
                  child: Icon(
                    _iconFor(layoutMode),
                    size: 16,
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ),
            ),
          ),
        ),
      );
    }
    return Builder(
      builder: (btnCtx) => Tooltip(
        message: tooltip,
        child: Material(
          color: scheme.surfaceContainerHigh,
          shape: const StadiumBorder(),
          clipBehavior: Clip.antiAlias,
          child: InkWell(
            key: const ValueKey('ptilo_search_layout_toggle_btn'),
            onTap: onCycleLayout,
            onLongPress: () => onOpenLayoutPopover(() => _anchorRectOf(btnCtx)),
            child: SizedBox(
              height: 44,
              width: 44,
              child: Center(
                child: Icon(
                  _iconFor(layoutMode),
                  size: 19,
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// 手机端 / 搜索气泡结果态的单行分层工具条（不换行、横向滚动）：
/// - 区域 1（模式与透镜托槽）：插画 / 画师 / 小说 + 媒体类型透镜；
/// - 区域 2（筛选与视图托槽）：筛选 (N) + 布局切换（长按调密度）；
/// - 区域 3（图源与上下文胶囊）：图源选择 / 存为预设 / 已选词条 / 画师限定 / 激活筛选 / 工具。
class PtiloSearchCompactContextStrip extends StatelessWidget {
  const PtiloSearchCompactContextStrip({
    super.key,
    required this.controller,
    required this.searchMode,
    required this.onSelectSearchMode,
    required this.activeFilterCount,
    required this.onCycleLayout,
    required this.onOpenLayoutPopover,
    required this.searchChips,
    required this.onRemoveSearchChip,
    required this.onOpenFilter,
    required this.onOpenLocalPools,
    required this.onOpenVisibilitySettings,
    required this.onOpenTagWorkspace,
    required this.onOpenSubscriptions,
    this.onBackToBoard,
    this.onSavePreset,
    this.showArtistScope = true,
  });

  final PtiloWorkspaceController controller;
  final int searchMode;
  final ValueChanged<int> onSelectSearchMode;
  final int activeFilterCount;
  final VoidCallback onCycleLayout;
  final void Function(Rect? Function() anchorOf) onOpenLayoutPopover;
  final List<String> searchChips;
  final ValueChanged<String> onRemoveSearchChip;
  final VoidCallback onOpenFilter;
  final VoidCallback onOpenLocalPools;
  final VoidCallback onOpenVisibilitySettings;
  final VoidCallback onOpenTagWorkspace;
  final VoidCallback onOpenSubscriptions;
  final VoidCallback? onBackToBoard;
  final VoidCallback? onSavePreset;
  final bool showArtistScope;

  String _activeSourceLabel() {
    if (controller.activeSearchSourceId == 'pixiv') return 'Pixiv';
    if (controller.activeSearchSourceId == 'all_prisma') return '跨源';
    for (final s in controller.enabledExternalSources) {
      if (s.descriptor.id == controller.activeSearchSourceId) {
        return s.descriptor.displayName;
      }
    }
    return controller.sourceCapabilities.displayNameOf(
      controller.activeSearchSourceId,
    );
  }

  String _mediaLabel(PtiloMediaLens lens) => switch (lens) {
    PtiloMediaLens.all => '媒体',
    PtiloMediaLens.illust => t.ptilo.search_media_illust,
    PtiloMediaLens.manga => t.ptilo.manga,
    PtiloMediaLens.ugoira => t.ptilo.search_media_ugoira,
    PtiloMediaLens.novel => t.ptilo.novel,
  };

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final tt = Theme.of(context).textTheme;
    final hasExternal = controller.inheritedExternalSources.isNotEmpty;
    final isExternal = controller.activeSearchSourceId != 'pixiv';
    final activeFilters = isExternal
        ? const <(String, String)>[]
        : controller.activeSearchFilterSummaryChips;
    final mediaActive = controller.searchMediaType != PtiloMediaLens.all;

    const modes = <(int, String, IconData)>[
      (0, '插画', Icons.palette_rounded),
      (1, '画师', Icons.person_rounded),
      (2, '小说', Icons.menu_book_rounded),
    ];

    return SingleChildScrollView(
      key: const ValueKey('ptilo_search_compact_context_strip'),
      scrollDirection: Axis.horizontal,
      child: Row(
        children: [
          // 最左侧：公用可展开浮层抽屉入口（悬停→上滑铺满，集中展示模式/透镜/图源/筛选/布局/工具）
          VenireExpandableSheetButton(
            buttonKey: const ValueKey('ptilo_compact_expand_controls_btn'),
            icon: Icons.tune_rounded,
            activeIcon: Icons.tune_rounded,
            tooltip: '展开全部搜索控制项',
            active: activeFilterCount > 0 || mediaActive || isExternal,
            height: 34,
            horizontalPadding: 9,
            iconSize: 16,
            sheetTitle: '搜索与视图控制',
            sheetBuilder: (sheetContext, scrollController) =>
                StatefulBuilder(
              builder: (ctx, setSheetState) {
                final curSource = controller.activeSearchSourceId;
                final curMedia = controller.searchMediaType;
                return ListView(
                  controller: scrollController,
                  shrinkWrap: true,
                  padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
                  children: [
                    Text(
                      '搜索模式',
                      style: Theme.of(ctx).textTheme.labelMedium?.copyWith(
                        color: Theme.of(ctx).colorScheme.onSurfaceVariant,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 8),
                    ConnectedButtonGroup.singleSelect<int>(
                      equalWidth: true,
                      size: ConnectedButtonSize.s,
                      selected: searchMode,
                      options: [
                        for (final (idx, label, icon) in modes)
                          ConnectedButtonOption<int>(
                            value: idx,
                            icon: Icon(icon, size: 16),
                            label: Text(label),
                          ),
                      ],
                      onChanged: (next) {
                        onSelectSearchMode(next);
                        Navigator.of(sheetContext).pop();
                      },
                    ),
                    const SizedBox(height: 14),
                    Text(
                      '搜索图源',
                      style: Theme.of(ctx).textTheme.labelMedium?.copyWith(
                        color: Theme.of(ctx).colorScheme.onSurfaceVariant,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        VenireAnimatedPill(
                          label: 'Pixiv',
                          selected: curSource == 'pixiv',
                          onTap: () {
                            controller.selectSearchSource('pixiv');
                            setSheetState(() {});
                          },
                        ),
                        if (hasExternal) ...[
                          VenireAnimatedPill(
                            label: '跨源统一',
                            selected: curSource == 'all_prisma',
                            onTap: () {
                              controller.selectSearchSource('all_prisma');
                              setSheetState(() {});
                            },
                          ),
                          for (final s in controller.enabledExternalSources)
                            VenireAnimatedPill(
                              label: s.descriptor.displayName,
                              selected: curSource == s.descriptor.id,
                              onTap: () {
                                controller.selectSearchSource(s.descriptor.id);
                                setSheetState(() {});
                              },
                            ),
                        ],
                      ],
                    ),
                    if (searchMode == 0) ...[
                      const SizedBox(height: 14),
                      Text(
                        '媒体类型',
                        style: Theme.of(ctx).textTheme.labelMedium?.copyWith(
                          color: Theme.of(ctx).colorScheme.onSurfaceVariant,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: [
                          for (final lens in PtiloMediaLens.values)
                            VenireAnimatedPill(
                              label: lens == PtiloMediaLens.all
                                  ? t.ptilo.all
                                  : _mediaLabel(lens),
                              selected: curMedia == lens,
                              onTap: () {
                                controller.setSearchMediaType(lens);
                                setSheetState(() {});
                              },
                            ),
                        ],
                      ),
                    ],
                    const SizedBox(height: 12),
                    const Divider(height: 1),
                    if (searchMode == 0 && !isExternal)
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: const Icon(Icons.tune_rounded),
                        title: Text(
                          activeFilterCount > 0
                              ? '全部筛选条件 ($activeFilterCount)'
                              : '全部筛选条件',
                        ),
                        onTap: () {
                          Navigator.of(sheetContext).pop();
                          onOpenFilter();
                        },
                      ),
                    if (searchMode == 0)
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: const Icon(Icons.dashboard_outlined),
                        title: const Text('切换瀑布流 / 网格 / 信息流'),
                        subtitle: const Text('也可在工具栏长按布局图标精细调节密度'),
                        onTap: () {
                          onCycleLayout();
                          setSheetState(() {});
                        },
                      ),
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: const Icon(Icons.storage_rounded),
                      title: const Text('本地采集池'),
                      onTap: () {
                        Navigator.of(sheetContext).pop();
                        onOpenLocalPools();
                      },
                    ),
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: const Icon(Icons.visibility_outlined),
                      title: const Text('图源显隐'),
                      onTap: () {
                        Navigator.of(sheetContext).pop();
                        onOpenVisibilitySettings();
                      },
                    ),
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: const Icon(Icons.sell_outlined),
                      title: const Text('标签工作台'),
                      onTap: () {
                        Navigator.of(sheetContext).pop();
                        onOpenTagWorkspace();
                      },
                    ),
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: const Icon(Icons.rss_feed_rounded),
                      title: const Text('关注与订阅'),
                      onTap: () {
                        Navigator.of(sheetContext).pop();
                        onOpenSubscriptions();
                      },
                    ),
                    if (onBackToBoard != null)
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: const Icon(Icons.dashboard_customize_outlined),
                        title: const Text('返回小组件看板'),
                        onTap: () {
                          Navigator.of(sheetContext).pop();
                          onBackToBoard!();
                        },
                      ),
                  ],
                );
              },
            ),
          ),
          const _ToolbarZoneDivider(),
          // 区域 1：模式与透镜托槽（柔和底层托盘）
          _ToolbarZoneTray(
            color: energy != null
                ? energy.surfaceLow
                : scheme.surfaceContainerLow,
            borderColor: scheme.outlineVariant.withValues(alpha: 0.36),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                for (final (modeIdx, label, icon) in modes) ...[
                  Tooltip(
                    message: label,
                    child: Material(
                      color: searchMode == modeIdx
                          ? (energy != null
                                ? energy.primaryAccent
                                : scheme.primaryContainer)
                          : Colors.transparent,
                      shape: const StadiumBorder(),
                      clipBehavior: Clip.antiAlias,
                      child: InkWell(
                        key: ValueKey('ptilo_compact_mode_$modeIdx'),
                        onTap: () => onSelectSearchMode(modeIdx),
                        child: SizedBox(
                          height: 30,
                          child: Padding(
                            padding: EdgeInsets.symmetric(
                              horizontal: searchMode == modeIdx ? 10 : 8,
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(
                                  icon,
                                  size: 15,
                                  color: searchMode == modeIdx
                                      ? (energy != null
                                            ? Colors.white
                                            : scheme.onPrimaryContainer)
                                      : scheme.onSurfaceVariant,
                                ),
                                if (searchMode == modeIdx) ...[
                                  const SizedBox(width: 4),
                                  Text(
                                    label,
                                    style: tt.labelMedium?.copyWith(
                                      color: energy != null
                                          ? Colors.white
                                          : scheme.onPrimaryContainer,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ],
                              ],
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                ],
                if (searchMode == 0) ...[
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 4),
                    child: SizedBox(
                      width: 1,
                      height: 14,
                      child: ColoredBox(
                        color: scheme.outlineVariant.withValues(alpha: 0.42),
                      ),
                    ),
                  ),
                  VenireMoreMenuButton(
                    key: const ValueKey('ptilo_compact_media_dropdown'),
                    tooltip: '媒体类型筛选',
                    placement: PopupPlacement.overAnchorStart,
                    itemsBuilder: (context) => [
                      for (final lens in PtiloMediaLens.values)
                        VenireMoreMenuItem(
                          label: lens == PtiloMediaLens.all
                              ? t.ptilo.all
                              : _mediaLabel(lens),
                          checked: controller.searchMediaType == lens,
                          onPressed: () => controller.setSearchMediaType(lens),
                        ),
                    ],
                    child: Material(
                      color: mediaActive
                          ? scheme.primaryContainer
                          : Colors.transparent,
                      shape: const StadiumBorder(),
                      clipBehavior: Clip.antiAlias,
                      child: SizedBox(
                        height: 30,
                        child: Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 8),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(
                                _mediaLabel(controller.searchMediaType),
                                style: tt.labelMedium?.copyWith(
                                  color: mediaActive
                                      ? scheme.onPrimaryContainer
                                      : scheme.onSurface,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                              const SizedBox(width: 1),
                              Icon(
                                Icons.keyboard_arrow_down_rounded,
                                size: 14,
                                color: mediaActive
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurfaceVariant,
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
                ],
              ],
            ),
          ),
          // 区域 2：筛选与视图托槽（中层对照托盘）
          if (searchMode == 0) ...[
            const _ToolbarZoneDivider(),
            _ToolbarZoneTray(
              color: scheme.surfaceContainerHigh,
              borderColor: scheme.outlineVariant.withValues(alpha: 0.24),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (!isExternal) ...[
                    Material(
                      color: activeFilterCount > 0
                          ? scheme.primaryContainer
                          : Colors.transparent,
                      shape: const StadiumBorder(),
                      clipBehavior: Clip.antiAlias,
                      child: InkWell(
                        key: const ValueKey('ptilo_search_filter_sheet_btn'),
                        onTap: onOpenFilter,
                        child: SizedBox(
                          height: 30,
                          child: Padding(
                            padding: const EdgeInsets.symmetric(horizontal: 9),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(
                                  Icons.tune_rounded,
                                  size: 14,
                                  color: activeFilterCount > 0
                                      ? scheme.onPrimaryContainer
                                      : scheme.onSurfaceVariant,
                                ),
                                const SizedBox(width: 4),
                                Text(
                                  activeFilterCount > 0
                                      ? '筛选 ($activeFilterCount)'
                                      : '筛选',
                                  style: tt.labelMedium?.copyWith(
                                    color: activeFilterCount > 0
                                        ? scheme.onPrimaryContainer
                                        : scheme.onSurface,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ),
                    Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 2),
                      child: SizedBox(
                        width: 1,
                        height: 14,
                        child: ColoredBox(
                          color: scheme.outlineVariant.withValues(alpha: 0.42),
                        ),
                      ),
                    ),
                  ],
                  PtiloSearchLayoutToggleButton(
                    layoutMode: controller.layoutMode,
                    onCycleLayout: onCycleLayout,
                    onOpenLayoutPopover: onOpenLayoutPopover,
                    compact: true,
                  ),
                ],
              ),
            ),
          ],
          // 区域 3：图源、词条与快捷工具
          const _ToolbarZoneDivider(),
          VenireMoreMenuButton(
            key: const ValueKey('ptilo_compact_source_dropdown'),
            tooltip: '切换搜索图源',
            placement: PopupPlacement.overAnchorStart,
            itemsBuilder: (context) => [
              VenireMoreMenuItem(
                key: const ValueKey('ptilo_src_pixiv'),
                icon: Icons.palette_outlined,
                label: 'Pixiv',
                checked: controller.activeSearchSourceId == 'pixiv',
                onPressed: () => controller.selectSearchSource('pixiv'),
              ),
              if (hasExternal) ...[
                VenireMoreMenuItem(
                  key: const ValueKey('ptilo_src_all_prisma'),
                  icon: Icons.hub_outlined,
                  label: '跨源统一（全部启用）',
                  checked: controller.activeSearchSourceId == 'all_prisma',
                  onPressed: () => controller.selectSearchSource('all_prisma'),
                ),
                for (
                  var i = 0;
                  i < controller.enabledExternalSources.length;
                  i++
                )
                  VenireMoreMenuItem(
                    key: ValueKey(
                      'ptilo_src_${controller.enabledExternalSources[i].descriptor.id}',
                    ),
                    icon: Icons.public_rounded,
                    label: controller
                        .enabledExternalSources[i]
                        .descriptor
                        .displayName,
                    checked:
                        controller.activeSearchSourceId ==
                        controller.enabledExternalSources[i].descriptor.id,
                    dividerBefore: i == 0,
                    onPressed: () => controller.selectSearchSource(
                      controller.enabledExternalSources[i].descriptor.id,
                    ),
                  ),
              ],
            ],
            child: _CompactCapsule(
              color: scheme.secondaryContainer,
              foreground: scheme.onSecondaryContainer,
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    _activeSourceLabel(),
                    style: tt.labelMedium?.copyWith(
                      color: scheme.onSecondaryContainer,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(width: 2),
                  Icon(
                    Icons.keyboard_arrow_down_rounded,
                    size: 14,
                    color: scheme.onSecondaryContainer,
                  ),
                ],
              ),
            ),
          ),
          if (onSavePreset != null) ...[
            const SizedBox(width: 6),
            _CompactCapsule(
              key: const ValueKey('ptilo_search_save_preset_chip'),
              color: scheme.primaryContainer,
              foreground: scheme.onPrimaryContainer,
              borderColor: scheme.primary.withValues(alpha: 0.28),
              onTap: onSavePreset,
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.bookmark_add_outlined,
                    size: 14,
                    color: scheme.onPrimaryContainer,
                  ),
                  const SizedBox(width: 4),
                  Text(
                    '存为预设',
                    style: tt.labelMedium?.copyWith(
                      color: scheme.onPrimaryContainer,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
          ],
          for (final chip in searchChips) ...[
            const SizedBox(width: 6),
            _CompactCapsule(
              color: scheme.secondaryContainer,
              foreground: scheme.onSecondaryContainer,
              onTap: () => onRemoveSearchChip(chip),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 140),
                    child: Text(
                      chip,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.labelMedium?.copyWith(
                        color: scheme.onSecondaryContainer,
                      ),
                    ),
                  ),
                  const SizedBox(width: 4),
                  Icon(
                    Icons.close_rounded,
                    size: 13,
                    color: scheme.onSecondaryContainer,
                  ),
                ],
              ),
            ),
          ],
          if (showArtistScope && controller.searchArtistFilters.isNotEmpty) ...[
            for (final artist in controller.searchArtistFilters) ...[
              const SizedBox(width: 6),
              _CompactCapsule(
                color: scheme.secondaryContainer,
                foreground: scheme.onSecondaryContainer,
                onTap: () => controller.removeSearchArtistFilter(artist.id),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      Icons.person_rounded,
                      size: 13,
                      color: scheme.onSecondaryContainer,
                    ),
                    const SizedBox(width: 4),
                    Text(
                      artist.name,
                      style: tt.labelMedium?.copyWith(
                        color: scheme.onSecondaryContainer,
                      ),
                    ),
                    const SizedBox(width: 4),
                    Icon(
                      Icons.close_rounded,
                      size: 13,
                      color: scheme.onSecondaryContainer,
                    ),
                  ],
                ),
              ),
            ],
          ],
          for (final (dimKey, label) in activeFilters) ...[
            const SizedBox(width: 6),
            _CompactCapsule(
              color: scheme.tertiaryContainer,
              foreground: scheme.onTertiaryContainer,
              onTap: () => controller.clearSearchFilterDimension(dimKey),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    label,
                    style: tt.labelMedium?.copyWith(
                      color: scheme.onTertiaryContainer,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(width: 4),
                  Icon(
                    Icons.close_rounded,
                    size: 13,
                    color: scheme.onTertiaryContainer,
                  ),
                ],
              ),
            ),
          ],
          const SizedBox(width: 6),
          VenireMoreMenuButton(
            key: const ValueKey('ptilo_compact_tools_dropdown'),
            tooltip: '更多搜索工具',
            placement: PopupPlacement.overAnchorEnd,
            itemsBuilder: (context) => [
              VenireMoreMenuItem(
                icon: Icons.storage_rounded,
                label: '本地采集池',
                onPressed: onOpenLocalPools,
              ),
              VenireMoreMenuItem(
                icon: Icons.visibility_outlined,
                label: '图源显隐',
                onPressed: onOpenVisibilitySettings,
              ),
              VenireMoreMenuItem(
                icon: Icons.sell_outlined,
                label: '标签工作台',
                onPressed: onOpenTagWorkspace,
              ),
              VenireMoreMenuItem(
                icon: Icons.rss_feed_rounded,
                label: '关注与订阅',
                onPressed: onOpenSubscriptions,
              ),
              if (!isExternal)
                VenireMoreMenuItem(
                  icon: Icons.tune_rounded,
                  label: '全部筛选条件',
                  dividerBefore: true,
                  onPressed: onOpenFilter,
                ),
              if (onBackToBoard != null)
                VenireMoreMenuItem(
                  icon: Icons.dashboard_outlined,
                  label: '返回小组件看板',
                  dividerBefore: isExternal,
                  onPressed: onBackToBoard!,
                ),
            ],
            child: _CompactCapsule(
              color: scheme.surfaceContainerHigh,
              foreground: scheme.onSurfaceVariant,
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text('工具', style: tt.labelMedium),
                  const SizedBox(width: 2),
                  const Icon(Icons.keyboard_arrow_down_rounded, size: 14),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _ToolbarZoneTray extends StatelessWidget {
  const _ToolbarZoneTray({
    required this.color,
    required this.borderColor,
    required this.child,
  });

  final Color color;
  final Color borderColor;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: color,
      shape: StadiumBorder(side: BorderSide(color: borderColor)),
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.all(2),
        child: child,
      ),
    );
  }
}

class _ToolbarZoneDivider extends StatelessWidget {
  const _ToolbarZoneDivider();

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 7),
      child: SizedBox(
        width: 1,
        height: 18,
        child: ColoredBox(
          color: Theme.of(context).colorScheme.outlineVariant.withValues(
            alpha: 0.45,
          ),
        ),
      ),
    );
  }
}

class _CompactCapsule extends StatelessWidget {
  const _CompactCapsule({
    super.key,
    required this.color,
    required this.foreground,
    required this.child,
    this.borderColor,
    this.onTap,
  });

  final Color color;
  final Color foreground;
  final Color? borderColor;
  final VoidCallback? onTap;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: color,
      shape: StadiumBorder(
        side: borderColor != null
            ? BorderSide(color: borderColor!)
            : BorderSide.none,
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: SizedBox(
          height: 34,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 10),
            child: Center(child: child),
          ),
        ),
      ),
    );
  }
}

/// 桌面端 / 看板态限定画师筛选条（对齐原版 `SearchArtistScopeBar`）。
class PtiloSearchArtistScopeBar extends StatelessWidget {
  const PtiloSearchArtistScopeBar({super.key, required this.controller});

  final PtiloWorkspaceController controller;

  @override
  Widget build(BuildContext context) {
    final filters = controller.searchArtistFilters;
    if (filters.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    return Wrap(
      spacing: 6,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        for (final artist in filters)
          VenireSelectablePill(
            selected: false,
            icon: Icons.person_rounded,
            label: artist.name,
            unselectedColor: scheme.secondaryContainer,
            unselectedForegroundColor: scheme.onSecondaryContainer,
            trailing: Icon(
              Icons.close_rounded,
              size: 16,
              color: scheme.onSecondaryContainer,
            ),
            onTap: () => controller.removeSearchArtistFilter(artist.id),
          ),
        if (filters.length >= 2)
          TextButton(
            onPressed: controller.clearSearchArtistFilters,
            child: const Text('清空画师'),
          ),
      ],
    );
  }
}

/// 真实 Pixiv 画师搜索结果列表（对接 `search.users` RPC，并支持一键「限定画师」与打开画师气泡）。
class PtiloSearchUserResultsSliver extends StatelessWidget {
  const PtiloSearchUserResultsSliver({
    super.key,
    required this.users,
    required this.fallbackArtworks,
    required this.controller,
    required this.onOpenArtist,
    required this.onFilterByArtist,
  });

  final List<PtiloUserSearchSummary> users;
  final List<PtiloArtworkItem> fallbackArtworks;
  final PtiloWorkspaceController controller;
  final void Function(String artistId, String artistName) onOpenArtist;
  final void Function(String artistId, String artistName) onFilterByArtist;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    if (users.isNotEmpty) {
      return SliverGrid(
        gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
          maxCrossAxisExtent: 360,
          mainAxisSpacing: 10,
          crossAxisSpacing: 10,
          mainAxisExtent: 92,
        ),
        delegate: SliverChildBuilderDelegate((context, idx) {
          final user = users[idx];
          final artistKey = 'artist:${user.id}';
          final isFiltered = controller.searchArtistFilters.any(
            (f) => f.id == artistKey,
          );
          return M3ECard(
            variant: M3ECardVariant.filled,
            borderRadius: BorderRadius.circular(20),
            elevation: 0,
            color: scheme.surfaceContainerLow,
            onPressed: () => onOpenArtist(artistKey, user.name),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
              child: Row(
                children: [
                  PtiloAvatarImage(
                    url: user.avatarUrl,
                    name: user.name,
                    client: controller.client,
                    size: 46,
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Text(
                          user.name.isEmpty ? 'UID ${user.id}' : user.name,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: tt.titleSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        if (user.account.isNotEmpty)
                          Text(
                            '@${user.account}',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                      ],
                    ),
                  ),
                  FilledButton.tonal(
                    onPressed: () => onFilterByArtist(artistKey, user.name),
                    style: FilledButton.styleFrom(
                      shape: const StadiumBorder(),
                      visualDensity: VisualDensity.compact,
                      backgroundColor: isFiltered
                          ? scheme.primaryContainer
                          : null,
                    ),
                    child: Text(isFiltered ? '已限定' : '限定作品'),
                  ),
                ],
              ),
            ),
          );
        }, childCount: users.length),
      );
    }

    // 离线预览模式回退：按本地作品聚合画师
    final grouped = <String, List<PtiloArtworkItem>>{};
    for (final art in fallbackArtworks) {
      grouped.putIfAbsent(art.artistId, () => []).add(art);
    }
    final entries = grouped.entries.toList(growable: false);
    if (entries.isEmpty) {
      return const SliverToBoxAdapter(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Center(child: Text('暂无匹配的画师结果')),
        ),
      );
    }

    return SliverGrid(
      gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
        maxCrossAxisExtent: 360,
        mainAxisSpacing: 10,
        crossAxisSpacing: 10,
        mainAxisExtent: 92,
      ),
      delegate: SliverChildBuilderDelegate((context, idx) {
        final lead = entries[idx].value.first;
        return M3ECard(
          variant: M3ECardVariant.filled,
          borderRadius: BorderRadius.circular(20),
          elevation: 0,
          color: scheme.surfaceContainerLow,
          onPressed: () => onOpenArtist(lead.artistId, lead.artistName),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
            child: Row(
              children: [
                PtiloAvatarImage(
                  url: lead.authorAvatarUrl,
                  name: lead.artistName,
                  client: controller.client,
                  size: 46,
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      Text(
                        lead.artistName,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        '${entries[idx].value.length} 份相关作品',
                        style: tt.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
                FilledButton.tonal(
                  onPressed: () =>
                      onFilterByArtist(lead.artistId, lead.artistName),
                  style: FilledButton.styleFrom(
                    shape: const StadiumBorder(),
                    visualDensity: VisualDensity.compact,
                  ),
                  child: const Text('限定作品'),
                ),
              ],
            ),
          ),
        );
      }, childCount: entries.length),
    );
  }
}

/// 真实 Pixiv 小说搜索结果列表（对接 `search.novels` RPC）。
class PtiloSearchNovelResultsSliver extends StatelessWidget {
  const PtiloSearchNovelResultsSliver({
    super.key,
    required this.novels,
    required this.controller,
    required this.onOpenNovel,
    required this.onSearchTag,
  });

  final List<PtiloArtworkItem> novels;
  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenNovel;
  final ValueChanged<String> onSearchTag;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    if (novels.isEmpty) {
      return const SliverToBoxAdapter(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Center(child: Text('暂无匹配的小说结果')),
        ),
      );
    }

    return SliverList.separated(
      itemCount: novels.length,
      separatorBuilder: (_, _) => const SizedBox(height: 10),
      itemBuilder: (context, idx) {
        final novel = novels[idx];
        return M3ECard(
          variant: M3ECardVariant.filled,
          borderRadius: BorderRadius.circular(20),
          elevation: 0,
          color: scheme.surfaceContainerLow,
          onPressed: () => onOpenNovel(novel),
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                ClipRRect(
                  borderRadius: BorderRadius.circular(12),
                  child: SizedBox(
                    width: 68,
                    height: 92,
                    child: PtiloAsyncImage(
                      url: novel.previewUrl,
                      client: controller.client,
                      fit: BoxFit.cover,
                      fallbackTopColor: novel.topColor,
                      fallbackBottomColor: novel.bottomColor,
                    ),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        novel.title,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        '${novel.artistName} · 收藏 ${novel.bookmarkCount}',
                        style: tt.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                      if (novel.tags.isNotEmpty) ...[
                        const SizedBox(height: 6),
                        Wrap(
                          spacing: 4,
                          runSpacing: 4,
                          children: [
                            for (final tag in novel.tags.take(4))
                              VenireSelectablePill(
                                selected: false,
                                label: '#$tag',
                                minHeight: 28,
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                  vertical: 4,
                                ),
                                onTap: () => onSearchTag(tag),
                              ),
                          ],
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

/// 空搜索结果态卡片（一键返回小组件看板）。
class PtiloSearchEmptyStateCard extends StatelessWidget {
  const PtiloSearchEmptyStateCard({super.key, required this.onBackToBoard});

  final VoidCallback onBackToBoard;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return M3ECard(
      key: const ValueKey('ptilo_search_empty_card'),
      variant: M3ECardVariant.filled,
      borderRadius: BorderRadius.circular(24),
      elevation: 0,
      color: scheme.surfaceContainerLow,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 28),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(
              Icons.search_off_rounded,
              size: 36,
              color: scheme.onSurfaceVariant,
            ),
            const SizedBox(height: 10),
            Text(
              '没有找到符合条件的作品',
              style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 6),
            Text(
              '试试调整关键词、切换搜索模式或放宽筛选条件',
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 14),
            FilledButton.tonalIcon(
              onPressed: onBackToBoard,
              icon: const Icon(Icons.dashboard_outlined, size: 16),
              label: const Text('返回小组件看板'),
            ),
          ],
        ),
      ),
    );
  }
}

/// 搜索页顶部「搜索 / 本地」连接式胶囊 Tab + 加载指示 + 保存到气泡 / 自定义动作组行。
class PtiloSearchTopTabsRow extends StatelessWidget {
  const PtiloSearchTopTabsRow({
    super.key,
    required this.isLocalTab,
    required this.isCompact,
    required this.showResultsMode,
    required this.isExternalSource,
    required this.loadingSearch,
    required this.onSelectLocalTab,
    this.onSaveToBubble,
    this.isSavedInBubble = false,
    this.bubbleActions,
    this.headerConfig,
    this.actionSpecs = const [],
    this.onOpenCustomize,
  });

  final bool isLocalTab;
  final bool isCompact;
  final bool showResultsMode;
  final bool isExternalSource;
  final bool loadingSearch;
  final ValueChanged<bool> onSelectLocalTab;
  final VoidCallback? onSaveToBubble;
  final bool isSavedInBubble;
  final Widget? bubbleActions;
  final PtiloTopBarZoneConfig? headerConfig;
  final List<PtiloHeaderActionSpec> actionSpecs;
  final VoidCallback? onOpenCustomize;

  @override
  Widget build(BuildContext context) {
    final isCompactResults = isCompact && showResultsMode;
    final useCustomizable =
        headerConfig != null || actionSpecs.isNotEmpty || onOpenCustomize != null;
    final tabHeight = isCompactResults
        ? kPtiloCompactConnectedTabHeight
        : kPtiloConnectedTabHeight;
    final buttonSize =
        isCompactResults ? ConnectedButtonSize.xs : ConnectedButtonSize.s;

    if (!useCustomizable) {
      final topTabs = ConnectedButtonGroup.singleSelect<bool>(
        key: const ValueKey('ptilo_search_top_tabs'),
        equalWidth: true,
        size: buttonSize,
        height: tabHeight,
        selected: isLocalTab,
        options: const [
          ConnectedButtonOption<bool>(
            value: false,
            icon: Icon(Icons.search_rounded, size: 18),
            label: Text('搜索'),
          ),
          ConnectedButtonOption<bool>(
            value: true,
            icon: Icon(Icons.view_day_rounded, size: 18),
            label: Text('本地'),
          ),
        ],
        onChanged: onSelectLocalTab,
      );
      return Row(
        children: [
          if (isCompact && !showResultsMode)
            Expanded(child: topTabs)
          else
            Expanded(
              child: Align(
                alignment: Alignment.centerLeft,
                child: ConstrainedBox(
                  constraints: BoxConstraints(
                    maxWidth: isCompactResults ? 226 : 320,
                  ),
                  child: topTabs,
                ),
              ),
            ),
          if (loadingSearch) ...[
            if (isCompact && !showResultsMode) const SizedBox(width: 8),
            const SizedBox(
              width: 18,
              height: 18,
              child: FittedBox(child: M3EProgressIndicator.circular()),
            ),
          ],
          if (showResultsMode && onSaveToBubble != null) ...[
            const SizedBox(width: 8),
            VenireSelectablePill(
              key: const ValueKey('ptilo_search_save_bubble_btn'),
              selected: isSavedInBubble,
              icon: isSavedInBubble
                  ? Icons.check_circle_outline_rounded
                  : Icons.bubble_chart_outlined,
              label: isSavedInBubble
                  ? '已在气泡'
                  : (isCompact ? '存为气泡' : '保存到气泡'),
              minHeight: isCompact ? 32 : 40,
              onTap: onSaveToBubble!,
            ),
          ],
          if (bubbleActions != null) ...[
            const SizedBox(width: 6),
            bubbleActions!,
          ],
        ],
      );
    }

    final cfg = headerConfig ?? PtiloTopBarZoneConfig.globalDefault;
    final topTabs = KeyedSubtree(
      key: const ValueKey('ptilo_search_top_tabs'),
      child: PtiloAdaptiveSegmentedTabs<bool>(
        options: [
          PtiloHeaderTabOption<bool>(
            value: false,
            label: '搜索',
            iconBuilder: (_) => const Icon(Icons.search_rounded, size: 18),
          ),
          PtiloHeaderTabOption<bool>(
            value: true,
            label: '本地',
            iconBuilder: (_) => const Icon(Icons.view_day_rounded, size: 18),
          ),
        ],
        selected: isLocalTab,
        onChanged: onSelectLocalTab,
        mode: cfg.tabDisplayMode,
        size: buttonSize,
        height: tabHeight,
      ),
    );

    final rawActionGroup = PtiloCustomizableActionGroup(
      specs: actionSpecs,
      rules: cfg.pageActions,
      onOpenCustomize: onOpenCustomize,
      size: buttonSize,
      height: tabHeight,
      autoOverflow: cfg.pageActions.isEmpty,
    );
    final actionGroup = cfg.pageActions.isNotEmpty
        ? SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: rawActionGroup,
          )
        : rawActionGroup;

    final trailingRow = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (loadingSearch) ...[
          const SizedBox(
            width: 18,
            height: 18,
            child: FittedBox(child: M3EProgressIndicator.circular()),
          ),
          const SizedBox(width: 8),
        ],
        Flexible(child: actionGroup),
        if (bubbleActions != null) ...[
          const SizedBox(width: 6),
          bubbleActions!,
        ],
      ],
    );

    final Widget content;
    if (cfg.mergeHeaderRows) {
      content = Row(
        children: [
          Flexible(
            flex: 0,
            child: SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: topTabs,
            ),
          ),
          const SizedBox(width: 8),
          Expanded(
            child: Align(
              alignment: AlignmentDirectional.centerEnd,
              child: trailingRow,
            ),
          ),
        ],
      );
    } else {
      content = Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: topTabs,
          ),
          const SizedBox(height: 8),
          Align(
            alignment: AlignmentDirectional.centerEnd,
            child: trailingRow,
          ),
        ],
      );
    }

    if (onOpenCustomize == null) return content;
    return GestureDetector(
      behavior: HitTestBehavior.translucent,
      onLongPress: onOpenCustomize,
      onSecondaryTap: onOpenCustomize,
      child: content,
    );
  }
}
