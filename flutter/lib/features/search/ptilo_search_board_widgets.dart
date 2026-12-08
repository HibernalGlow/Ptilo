import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/search/ptilo_search_local_and_trending_widgets.dart';

/// 搜索小组件柔性高度外框适配器：委托给公共包 [VenireWidgetCardShell]。
class PtiloSearchWidgetCardShell extends StatelessWidget {
  const PtiloSearchWidgetCardShell({
    super.key,
    required this.widgetId,
    required this.icon,
    required this.title,
    this.subtitle,
    this.badgeText,
    required this.accentRole,
    required this.child,
    this.isEditing = false,
    this.trailing,
  });

  final String widgetId;
  final IconData icon;
  final String title;
  final String? subtitle;
  final String? badgeText;
  final WidgetAccentRole accentRole;
  final Widget child;
  final bool isEditing;

  /// 头部行右端的动作区（如采集 / 清空按钮），位于角标之后。
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    final inGrid = CardLayoutScope.maybeOf(context) != null;
    return VenireWidgetCardShell(
      cardKey: ValueKey('search_widget_$widgetId'),
      icon: icon,
      title: title,
      subtitle: subtitle,
      badgeText: badgeText,
      accentRole: accentRole,
      iconShape: null,
      isEditing: isEditing,
      trailing: trailing,
      badgeUsesAccent: true,
      hideBadgeWhenEditing: false,
      expandBody: inGrid,
      padding: const EdgeInsets.all(12),
      useCardLayoutScope: true,
      child: inGrid ? SingleChildScrollView(child: child) : child,
    );
  }
}

/// 1. 「搜索与筛选」小组件（4×2，PRIMARY）
class PtiloSearchBarWidgetCard extends StatelessWidget {
  const PtiloSearchBarWidgetCard({
    super.key,
    required this.controller,
    required this.queryTextController,
    required this.searchType,
    required this.searchMode,
    required this.isCompact,
    required this.chips,
    required this.smartSuggestions,
    required this.activeFilterCount,
    required this.onSearchTypeChange,
    required this.onSearchModeChange,
    required this.onDraftChanged,
    required this.onClear,
    required this.onSubmit,
    required this.onRemoveChip,
    required this.onSelectAutocomplete,
    required this.onAppendAutocomplete,
    required this.onSelectSmartSuggestion,
    required this.onOpenFilter,
    this.onSavePreset,
    this.isEditing = false,
  });

  final PtiloWorkspaceController controller;
  final TextEditingController queryTextController;
  final PtiloSearchType searchType;
  final int searchMode;
  final bool isCompact;
  final List<String> chips;
  final List<PtiloSearchSmartSuggestion> smartSuggestions;
  final int activeFilterCount;
  final ValueChanged<PtiloSearchType> onSearchTypeChange;
  final ValueChanged<int> onSearchModeChange;
  final ValueChanged<String> onDraftChanged;
  final VoidCallback onClear;
  final VoidCallback onSubmit;
  final ValueChanged<String> onRemoveChip;
  final ValueChanged<String> onSelectAutocomplete;
  final ValueChanged<String> onAppendAutocomplete;
  final ValueChanged<PtiloSearchSmartSuggestion> onSelectSmartSuggestion;
  final VoidCallback onOpenFilter;
  final VoidCallback? onSavePreset;
  final bool isEditing;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return PtiloSearchWidgetCardShell(
      widgetId: 'search_bar',
      icon: Icons.query_stats_rounded,
      title: '搜索与筛选',
      subtitle: isCompact ? null : '关键词、分类与筛选条件',
      accentRole: WidgetAccentRole.primary,
      isEditing: isEditing,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          PtiloSearchBar(
            controller: controller,
            queryTextController: queryTextController,
            searchType: searchType,
            searchMode: searchMode,
            isCompact: isCompact,
            isLoading: controller.loadingSearch,
            chips: chips,
            smartSuggestions: smartSuggestions,
            onSearchTypeChange: onSearchTypeChange,
            onDraftChanged: onDraftChanged,
            onClear: onClear,
            onSubmit: onSubmit,
            onRemoveChip: onRemoveChip,
            onSelectAutocomplete: onSelectAutocomplete,
            onAppendAutocomplete: onAppendAutocomplete,
            onSelectSmartSuggestion: onSelectSmartSuggestion,
            onSavePreset: onSavePreset,
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              Expanded(
                child: PtiloSearchModeTabs(
                  selectedMode: searchMode,
                  onSelectMode: onSearchModeChange,
                ),
              ),
              if (searchMode == 0) ...[
                const SizedBox(width: 8),
                SizedBox(
                  height: kPtiloConnectedTabHeight,
                  child: FilledButton.tonalIcon(
                    key: const ValueKey('ptilo_search_filter_sheet_btn'),
                    onPressed: onOpenFilter,
                    style: FilledButton.styleFrom(
                      shape: const StadiumBorder(),
                      backgroundColor: activeFilterCount > 0
                          ? scheme.primaryContainer
                          : scheme.surfaceContainerHigh,
                      foregroundColor: activeFilterCount > 0
                          ? scheme.onPrimaryContainer
                          : scheme.onSurfaceVariant,
                      padding: const EdgeInsets.symmetric(horizontal: 14),
                      minimumSize: Size.zero,
                    ),
                    icon: const Icon(Icons.tune_rounded, size: 18),
                    label: Text(
                      activeFilterCount > 0 ? '筛选 ($activeFilterCount)' : '筛选',
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                  ),
                ),
              ],
            ],
          ),
          if (searchMode == 0 && activeFilterCount > 0) ...[
            const SizedBox(height: 8),
            PtiloActiveFilterChipsBar(
              controller: controller,
              onOpenFilter: onOpenFilter,
            ),
          ],
        ],
      ),
    );
  }
}

/// 激活筛选摘要胶囊条（对齐原版 `ActiveFilterChips`，支持点击打开筛选或单项清除）。
class PtiloActiveFilterChipsBar extends StatelessWidget {
  const PtiloActiveFilterChipsBar({
    super.key,
    required this.controller,
    required this.onOpenFilter,
  });

  final PtiloWorkspaceController controller;
  final VoidCallback onOpenFilter;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final items = controller.activeSearchFilterSummaryChips;
    if (items.isEmpty) return const SizedBox.shrink();

    return Wrap(
      spacing: 6,
      runSpacing: 6,
      children: [
        for (final (dimKey, label) in items)
          InputChip(
            label: Text(
              label,
              style: Theme.of(context).textTheme.labelSmall?.copyWith(
                color: scheme.onTertiaryContainer,
                fontWeight: FontWeight.w600,
              ),
            ),
            backgroundColor: scheme.tertiaryContainer,
            deleteIconColor: scheme.onTertiaryContainer,
            side: BorderSide.none,
            shape: const StadiumBorder(),
            visualDensity: VisualDensity.compact,
            onPressed: onOpenFilter,
            onDeleted: () => controller.clearSearchFilterDimension(dimKey),
          ),
      ],
    );
  }
}

/// 2. 「搜索预设」小组件（2×1，SECONDARY，1:1 对齐 `SearchPresetBar`）
class PtiloSearchPresetWidgetCard extends StatelessWidget {
  const PtiloSearchPresetWidgetCard({
    super.key,
    required this.controller,
    required this.isCompact,
    required this.canOverwrite,
    required this.onApplyPreset,
    this.isEditing = false,
  });

  final PtiloWorkspaceController controller;
  final bool isCompact;
  final bool canOverwrite;
  final ValueChanged<PtiloSearchPreset> onApplyPreset;
  final bool isEditing;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final presets = controller.searchPresets;
    final updates = presets.where((p) => p.unreadNewCount > 0).length;

    return PtiloSearchWidgetCardShell(
      widgetId: 'search_preset_bar',
      icon: Icons.bookmark_rounded,
      title: '搜索预设',
      subtitle: !isCompact && presets.isNotEmpty
          ? '共 ${presets.length} 个预设 · $updates 个更新'
          : null,
      badgeText: updates > 0
          ? '$updates 更新'
          : (presets.isNotEmpty ? '${presets.length} 个' : null),
      accentRole: WidgetAccentRole.secondary,
      isEditing: isEditing,
      child: presets.isEmpty
          ? Padding(
              padding: const EdgeInsets.symmetric(vertical: 8),
              child: Text(
                '暂无搜索预设。在上方输入关键词后点击「存为预设」即可保存条件并追踪更新。',
                style: Theme.of(
                  context,
                ).textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            )
          : Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final preset in presets)
                  _ExpressivePresetChip(
                    preset: preset,
                    isActive: controller.activeSearchPresetId == preset.id,
                    canOverwrite: canOverwrite,
                    onApply: () => onApplyPreset(preset),
                    onOverwrite: () => controller.saveSearchPreset(
                      name: preset.name,
                      query: controller.searchQuery,
                      autoCheck: preset.autoCheckEnabled,
                      updatePresetId: preset.id,
                    ),
                    onToggleAutoCheck: () =>
                        controller.toggleSearchPresetAutoCheck(preset.id),
                    onDelete: () => controller.deleteSearchPreset(preset.id),
                  ),
              ],
            ),
    );
  }
}

class _ExpressivePresetChip extends StatelessWidget {
  const _ExpressivePresetChip({
    required this.preset,
    required this.isActive,
    required this.canOverwrite,
    required this.onApply,
    required this.onOverwrite,
    required this.onToggleAutoCheck,
    required this.onDelete,
  });

  final PtiloSearchPreset preset;
  final bool isActive;
  final bool canOverwrite;
  final VoidCallback onApply;
  final VoidCallback onOverwrite;
  final VoidCallback onToggleAutoCheck;
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final hasUpdate = preset.unreadNewCount > 0;
    final bg = isActive
        ? scheme.primaryContainer
        : hasUpdate
        ? scheme.tertiaryContainer.withValues(alpha: 0.72)
        : scheme.surfaceContainerHigh;
    final fg = isActive
        ? scheme.onPrimaryContainer
        : hasUpdate
        ? scheme.onTertiaryContainer
        : scheme.onSurface;
    final radius = isActive ? 18.0 : 12.0;

    return Material(
      color: bg,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(radius),
        side: isActive
            ? BorderSide(color: scheme.primary.withValues(alpha: 0.55))
            : BorderSide.none,
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onApply,
        child: SizedBox(
          height: 34,
          child: Padding(
            padding: const EdgeInsets.only(left: 10, right: 4),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (isActive) ...[
                  Icon(Icons.check_rounded, size: 14, color: fg),
                  const SizedBox(width: 4),
                ],
                ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 168),
                  child: Text(
                    preset.name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelMedium?.copyWith(
                      color: fg,
                      fontWeight: isActive ? FontWeight.w700 : FontWeight.w500,
                    ),
                  ),
                ),
                if (preset.collectedCount != null) ...[
                  const SizedBox(width: 5),
                  Text(
                    '${preset.collectedCount}篇',
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: fg.withValues(alpha: 0.76),
                    ),
                  ),
                ],
                if (hasUpdate) ...[
                  const SizedBox(width: 5),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 5,
                      vertical: 1,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.primary,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      '+${preset.unreadNewCount}',
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        color: scheme.onPrimary,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ],
                VenireMoreMenuButton(
                  tooltip: '预设操作',
                  child: Padding(
                    padding: const EdgeInsets.all(5),
                    child: Icon(
                      Icons.more_vert_rounded,
                      size: 15,
                      color: fg.withValues(alpha: 0.72),
                    ),
                  ),
                  itemsBuilder: (context) => [
                    if (canOverwrite)
                      VenireMoreMenuItem(
                        icon: Icons.sync_rounded,
                        label: '用当前搜索条件更新',
                        onPressed: onOverwrite,
                      ),
                    VenireMoreMenuItem(
                      icon: preset.autoCheckEnabled
                          ? Icons.notifications_off_outlined
                          : Icons.notifications_active_outlined,
                      label: preset.autoCheckEnabled ? '暂停自动监测' : '开启自动监测',
                      onPressed: onToggleAutoCheck,
                    ),
                    VenireMoreMenuItem(
                      icon: Icons.delete_outline_rounded,
                      label: '删除预设',
                      danger: true,
                      dividerBefore: true,
                      onPressed: onDelete,
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// 3. 「搜索历史与置顶」小组件（2×1，TERTIARY，1:1 对齐 `PtiloExpressiveSearchHistoryDock`）
class PtiloSearchHistoryWidgetCard extends StatelessWidget {
  const PtiloSearchHistoryWidgetCard({
    super.key,
    required this.controller,
    required this.isCompact,
    required this.onSearchTerm,
    required this.onOpenVisibilitySettings,
    this.isEditing = false,
  });

  final PtiloWorkspaceController controller;
  final bool isCompact;
  final ValueChanged<String> onSearchTerm;
  final VoidCallback onOpenVisibilitySettings;
  final bool isEditing;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final pinned = controller.pinnedKeywords;
    final pinnedSet = pinned.toSet();
    final recent = controller.searchHistory
        .where((e) => !pinnedSet.contains(e))
        .toList(growable: false);
    final needle = controller.searchQuery.trim().toLowerCase();

    return PtiloSearchWidgetCardShell(
      widgetId: 'search_history_pinned',
      icon: Icons.schedule_rounded,
      title: '搜索历史与置顶',
      subtitle: isCompact
          ? null
          : '置顶 ${pinned.length} 条 · 历史 ${recent.length} 条',
      badgeText: pinned.isNotEmpty ? '${pinned.length} 置顶' : null,
      accentRole: WidgetAccentRole.tertiary,
      isEditing: isEditing,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.end,
            children: [
              if (needle.isNotEmpty) ...[
                _MiniDockPill(
                  label: pinned.contains(controller.searchQuery.trim())
                      ? '已置顶'
                      : '置顶当前词',
                  bg: scheme.primaryContainer,
                  fg: scheme.onPrimaryContainer,
                  onTap: () =>
                      controller.togglePinKeyword(controller.searchQuery),
                ),
                const SizedBox(width: 6),
              ],
              _MiniDockPill(
                label: '显隐',
                bg: scheme.surfaceContainerHigh,
                fg: scheme.onSurfaceVariant,
                onTap: onOpenVisibilitySettings,
              ),
              if (recent.isNotEmpty) ...[
                const SizedBox(width: 6),
                _MiniDockPill(
                  label: '清空',
                  bg: scheme.surfaceContainerHigh,
                  fg: scheme.onSurfaceVariant,
                  onTap: controller.clearSearchHistory,
                ),
              ],
            ],
          ),
          const SizedBox(height: 8),
          if (pinned.isEmpty && recent.isEmpty)
            Text(
              '暂无历史记录，搜索过的标签或关键词会自动保存在这里。',
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            )
          else
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final term in pinned)
                  _ExpressiveHistoryPill(
                    term: term,
                    pinned: true,
                    matchesQuery:
                        needle.isNotEmpty &&
                        term.toLowerCase().contains(needle),
                    onTap: () => onSearchTerm(term),
                    onTogglePin: () => controller.togglePinKeyword(term),
                    onRemove: () => controller.togglePinKeyword(term),
                  ),
                for (final term in recent.take(12))
                  _ExpressiveHistoryPill(
                    term: term,
                    pinned: false,
                    matchesQuery:
                        needle.isNotEmpty &&
                        term.toLowerCase().contains(needle),
                    onTap: () => onSearchTerm(term),
                    onTogglePin: () => controller.togglePinKeyword(term),
                    onRemove: () => controller.removeSearchHistoryItem(term),
                  ),
              ],
            ),
        ],
      ),
    );
  }
}

class _MiniDockPill extends StatelessWidget {
  const _MiniDockPill({
    required this.label,
    required this.bg,
    required this.fg,
    required this.onTap,
  });

  final String label;
  final Color bg;
  final Color fg;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: bg,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
          child: Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: fg,
              fontWeight: FontWeight.w600,
            ),
          ),
        ),
      ),
    );
  }
}

class _ExpressiveHistoryPill extends StatelessWidget {
  const _ExpressiveHistoryPill({
    required this.term,
    required this.pinned,
    required this.matchesQuery,
    required this.onTap,
    required this.onTogglePin,
    required this.onRemove,
  });

  final String term;
  final bool pinned;
  final bool matchesQuery;
  final VoidCallback onTap;
  final VoidCallback onTogglePin;
  final VoidCallback onRemove;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final bg = pinned && matchesQuery
        ? scheme.primary
        : pinned
        ? scheme.primaryContainer
        : matchesQuery
        ? scheme.tertiaryContainer
        : scheme.surfaceContainerHigh;
    final fg = pinned && matchesQuery
        ? scheme.onPrimary
        : pinned
        ? scheme.onPrimaryContainer
        : matchesQuery
        ? scheme.onTertiaryContainer
        : scheme.onSurface;
    final shape = pinned
        ? RoundedRectangleBorder(borderRadius: BorderRadius.circular(12))
        : const StadiumBorder();

    return Material(
      color: bg,
      shape: shape,
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(10, 6, 6, 6),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (pinned) ...[
                Icon(Icons.bookmark_rounded, size: 13, color: fg),
                const SizedBox(width: 5),
              ],
              Text(
                term,
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w500,
                ),
              ),
              const SizedBox(width: 5),
              GestureDetector(
                onTap: onTogglePin,
                child: Icon(
                  pinned ? Icons.close_rounded : Icons.bookmark_border_rounded,
                  size: 14,
                  color: fg.withValues(alpha: 0.72),
                ),
              ),
              if (!pinned) ...[
                const SizedBox(width: 4),
                GestureDetector(
                  onTap: onRemove,
                  child: Icon(
                    Icons.close_rounded,
                    size: 14,
                    color: fg.withValues(alpha: 0.72),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

/// 4. 「收藏标签」小组件（4×1，TERTIARY，1:1 对齐 `FavoriteTagsWidget`）
class PtiloSearchFavoriteTagsWidgetCard extends StatelessWidget {
  const PtiloSearchFavoriteTagsWidgetCard({
    super.key,
    required this.tags,
    required this.onSearchTag,
    this.isEditing = false,
  });

  final List<String> tags;
  final ValueChanged<String> onSearchTag;
  final bool isEditing;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return PtiloSearchWidgetCardShell(
      widgetId: 'search_favorite_tags',
      icon: Icons.favorite_rounded,
      title: '收藏标签',
      badgeText: tags.isNotEmpty ? '${tags.length}' : null,
      accentRole: WidgetAccentRole.tertiary,
      isEditing: isEditing,
      child: tags.isEmpty
          ? Text(
              '可从作品标签的菜单选择「收藏此标签」，加入快捷搜索。',
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            )
          : Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final tag in tags)
                  ActionChip(
                    avatar: Icon(
                      Icons.tag_rounded,
                      size: 14,
                      color: scheme.onTertiaryContainer,
                    ),
                    label: Text(
                      tag.startsWith('#') ? tag.substring(1) : tag,
                      style: Theme.of(context).textTheme.labelMedium?.copyWith(
                        color: scheme.onTertiaryContainer,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    backgroundColor: scheme.tertiaryContainer.withValues(
                      alpha: 0.78,
                    ),
                    side: BorderSide.none,
                    shape: const StadiumBorder(),
                    visualDensity: VisualDensity.compact,
                    onPressed: () => onSearchTag(tag),
                  ),
              ],
            ),
    );
  }
}


