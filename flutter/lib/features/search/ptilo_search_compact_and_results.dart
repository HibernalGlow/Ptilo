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

part 'ptilo_search_artist_and_result_slivers.dart';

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
                  child: VenireAutoGlyphIcon.fromIconData(_iconFor(layoutMode), size: 16, color: scheme.onSurfaceVariant),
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
                child: VenireAutoGlyphIcon.fromIconData(_iconFor(layoutMode), size: 19, color: scheme.onSurfaceVariant),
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
    final selectedFill = energy == null ? scheme.primaryContainer : scheme.primary;
    final selectedInk = energy == null
        ? scheme.onPrimaryContainer
        : scheme.onPrimary;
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
                final sheetScheme = Theme.of(ctx).colorScheme;
                final curSource = controller.activeSearchSourceId;
                final curMedia = controller.searchMediaType;
                final toolEntries =
                    <
                      ({
                        Glyph icon,
                        String title,
                        String? subtitle,
                        bool active,
                        VoidCallback onTap,
                      })
                    >[
                      if (searchMode == 0 && !isExternal)
                        (
                          icon: AppGlyphs.sliders,
                          title: activeFilterCount > 0
                              ? '全部筛选条件 ($activeFilterCount)'
                              : '全部筛选条件',
                          subtitle: '排序、热度门槛、画幅与净化过滤',
                          active: activeFilterCount > 0,
                          onTap: () {
                            Navigator.of(sheetContext).pop();
                            onOpenFilter();
                          },
                        ),
                      if (searchMode == 0)
                        (
                          icon: AppGlyphs.dashboard,
                          title: '切换瀑布流 / 网格 / 信息流',
                          subtitle: '也可在工具栏长按布局图标精细调节密度',
                          active: false,
                          onTap: () {
                            onCycleLayout();
                            setSheetState(() {});
                          },
                        ),
                      (
                        icon: AppGlyphs.storage,
                        title: '本地采集池',
                        subtitle: null,
                        active: false,
                        onTap: () {
                          Navigator.of(sheetContext).pop();
                          onOpenLocalPools();
                        },
                      ),
                      (
                        icon: AppGlyphs.eye,
                        title: '图源显隐',
                        subtitle: null,
                        active: false,
                        onTap: () {
                          Navigator.of(sheetContext).pop();
                          onOpenVisibilitySettings();
                        },
                      ),
                      (
                        icon: AppGlyphs.sell,
                        title: '标签工作台',
                        subtitle: null,
                        active: false,
                        onTap: () {
                          Navigator.of(sheetContext).pop();
                          onOpenTagWorkspace();
                        },
                      ),
                      (
                        icon: AppGlyphs.wifi,
                        title: '关注与订阅',
                        subtitle: null,
                        active: false,
                        onTap: () {
                          Navigator.of(sheetContext).pop();
                          onOpenSubscriptions();
                        },
                      ),
                      if (onBackToBoard != null)
                        (
                          icon: AppGlyphs.customize,
                          title: '返回小组件看板',
                          subtitle: null,
                          active: false,
                          onTap: () {
                            Navigator.of(sheetContext).pop();
                            onBackToBoard!();
                          },
                        ),
                    ];
                return ListView(
                  controller: scrollController,
                  shrinkWrap: true,
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 20),
                  children: [
                    if (curSource == 'pixiv') ...[
                      const VenireSheetSectionHeader(title: '搜索模式'),
                      const SizedBox(height: 8),
                      ConnectedButtonGroup.singleSelect<int>(
                        equalWidth: true,
                        size: ConnectedButtonSize.s,
                        selected: searchMode,
                        options: [
                          for (final (idx, label, icon) in modes)
                            ConnectedButtonOption<int>(
                              value: idx,
                              icon: VenireAutoGlyphIcon.fromIconData(
                                icon,
                                size: 16,
                              ),
                              label: Text(label),
                            ),
                        ],
                        onChanged: (next) {
                          onSelectSearchMode(next);
                          Navigator.of(sheetContext).pop();
                        },
                      ),
                      const SizedBox(height: 18),
                    ],
                    const VenireSheetSectionHeader(title: '搜索图源'),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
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
                      const SizedBox(height: 18),
                      const VenireSheetSectionHeader(title: '媒体类型'),
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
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
                    const SizedBox(height: 18),
                    const VenireSheetSectionHeader(title: '快捷工具'),
                    const SizedBox(height: 8),
                    M3EList(
                      itemCount: toolEntries.length,
                      outerRadius: 20,
                      innerRadius: 4,
                      onTap: (index) => toolEntries[index].onTap(),
                      itemBuilder: (context, index) {
                        final entry = toolEntries[index];
                        return M3EListItem(
                          leading: VenireTonalIconBadge(
                            active: entry.active,
                            child: GlyphIcon(
                              entry.icon,
                              size: 18,
                              color: entry.active
                                  ? sheetScheme.onPrimaryContainer
                                  : sheetScheme.onSurfaceVariant,
                            ),
                          ),
                          headline: entry.title,
                          supportingText: entry.subtitle,
                          trailing: GlyphIcon(
                            AppGlyphs.chevronForward,
                            size: 16,
                            color: sheetScheme.onSurfaceVariant,
                          ),
                        );
                      },
                    ),
                  ],
                );
              },
            ),
          ),
          if (!isExternal) ...[
            const _ToolbarZoneDivider(),
            // 区域 1：模式与透镜托槽（柔和底层托盘）
            _ToolbarZoneTray(
            color: energy?.surfaceLow ?? scheme.surfaceContainerLow,
            borderColor: scheme.outlineVariant.withValues(alpha: 0.36),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                for (final (modeIdx, label, icon) in modes) ...[
                  Tooltip(
                    message: label,
                    child: Material(
                      color: searchMode == modeIdx
                          ? selectedFill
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
                                VenireAutoGlyphIcon.fromIconData(
                                  icon,
                                  size: 15,
                                  color: searchMode == modeIdx
                                      ? selectedInk
                                      : scheme.onSurfaceVariant,
                                ),
                                if (searchMode == modeIdx) ...[
                                  const SizedBox(width: 4),
                                  Text(
                                    label,
                                    style: tt.labelMedium?.copyWith(
                                      color: selectedInk,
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
                              GlyphIcon(AppGlyphs.chevronDown, size: 14, color: mediaActive
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurfaceVariant),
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
          ],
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
                                GlyphIcon(AppGlyphs.sliders, size: 14, color: activeFilterCount > 0
                                      ? scheme.onPrimaryContainer
                                      : scheme.onSurfaceVariant),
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
                  GlyphIcon(AppGlyphs.chevronDown, size: 14, color: scheme.onSecondaryContainer),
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
                  GlyphIcon(AppGlyphs.bookmark, size: 14, color: scheme.onPrimaryContainer),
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
                  GlyphIcon(AppGlyphs.close, size: 13, color: scheme.onSecondaryContainer),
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
                    GlyphIcon(AppGlyphs.account, fill: 1.0, size: 13, color: scheme.onSecondaryContainer),
                    const SizedBox(width: 4),
                    Text(
                      artist.name,
                      style: tt.labelMedium?.copyWith(
                        color: scheme.onSecondaryContainer,
                      ),
                    ),
                    const SizedBox(width: 4),
                    GlyphIcon(AppGlyphs.close, size: 13, color: scheme.onSecondaryContainer),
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
                  GlyphIcon(AppGlyphs.close, size: 13, color: scheme.onTertiaryContainer),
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
                  const GlyphIcon(AppGlyphs.chevronDown, size: 14),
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
