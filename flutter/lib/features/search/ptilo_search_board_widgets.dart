import '../../shell/ptilo_local_site_picker.dart';
import '../../shell/ptilo_site_strings.dart';

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_grouping_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_super_board.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/search/ptilo_search_local_and_trending_widgets.dart';

/// 搜索小组件柔性高度外框适配器：委托给公共包 [VenireWidgetCardShell]，
/// 自动继承 [PtiloSearchWidgetVisualScope] 中的 ADR-0027 外观、顶栏模式、异形与 Layer 3 编辑控制条。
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
    final visualScope = PtiloSearchWidgetVisualScope.maybeOf(context);
    final placement = visualScope?.placement;
    return VenireWidgetCardShell(
      cardKey: ValueKey('search_widget_$widgetId'),
      icon: icon,
      title: title,
      subtitle: subtitle,
      badgeText: badgeText,
      accentRole: accentRole,
      iconShape: null,
      surfaceStyle: placement?.surfaceStyle ?? WidgetSurfaceStyle.card,
      chromeMode: placement?.chromeMode ?? WidgetChromeMode.header,
      surfaceShape: VenireWidgetCardShell.resolveShapeKind(
        placement?.shapeToken,
      ),
      isEditing: isEditing,
      trailing: trailing,
      editControls: visualScope?.editControls,
      badgeUsesAccent: true,
      hideBadgeWhenEditing: false,
      expandBody: false,
      padding: const EdgeInsets.all(14),
      useCardLayoutScope: false,
      child: child,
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
    this.onClearFilterDimension,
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
  final ValueChanged<String>? onClearFilterDimension;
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
                    icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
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
              onClearDimension: onClearFilterDimension,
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
    this.onClearDimension,
  });

  final PtiloWorkspaceController controller;
  final VoidCallback onOpenFilter;
  final ValueChanged<String>? onClearDimension;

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
          VenireSelectablePill(
            selected: true,
            icon: Icons.tune_rounded,
            label: label,
            selectedColor: scheme.tertiaryContainer,
            selectedForegroundColor: scheme.onTertiaryContainer,
            trailing: GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTap: () {
                if (onClearDimension != null) {
                  onClearDimension!(dimKey);
                } else {
                  controller.clearSearchFilterDimension(dimKey);
                }
              },
              child: GlyphIcon(
                AppGlyphs.close,
                size: 16,
                color: scheme.onTertiaryContainer,
              ),
            ),
            onTap: onOpenFilter,
          ),
      ],
    );
  }
}

/// 2. 「搜索预设」小组件（2×1，SECONDARY，默认按网站隔离 + 默认开启词典分类 + 时间线视图）
class PtiloSearchPresetWidgetCard extends StatefulWidget {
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
  State<PtiloSearchPresetWidgetCard> createState() =>
      _PtiloSearchPresetWidgetCardState();
}

class _PtiloSearchPresetWidgetCardState
    extends State<PtiloSearchPresetWidgetCard> {
  bool _initialized = false;
  bool _groupByCategory = true;
  bool _timelineMode = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (!_initialized) {
      _groupByCategory = loadPtiloDetailTagsGroupByCategory(
        PtiloCardSettingsScope.storeOf(context),
      );
      _initialized = true;
    }
  }

  Widget _buildPresetChip(
    PtiloSearchPreset preset, {
    required bool showCategoryIcon,
    required bool showSiteBadge,
    String? timeLabel,
  }) {
    final c = widget.controller;
    return _ExpressivePresetChip(
      preset: preset,
      isActive: c.activeSearchPresetId == preset.id,
      canOverwrite: widget.canOverwrite,
      showCategoryIcon: showCategoryIcon,
      siteBadge: showSiteBadge ? ptiloSiteLabel(c, preset.providerId) : null,
      timeLabel: timeLabel,
      onApply: () => widget.onApplyPreset(preset),
      onOverwrite: () => c.saveSearchPreset(
        name: preset.name,
        query: c.searchQuery,
        autoCheck: preset.autoCheckEnabled,
        updatePresetId: preset.id,
      ),
      onToggleAutoCheck: () => c.toggleSearchPresetAutoCheck(preset.id),
      onDelete: () => c.deleteSearchPreset(preset.id),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final c = widget.controller;
    return PtiloLocalSitePicker(
      controller: c,
      menuKey: const ValueKey('search_preset_site_scope_toggle'),
      initialSite: c.activeSearchSourceId,
      extraSites: c.searchPresets.map((p) => p.providerId),
      builder: (context, site, menu) {
        final presets = c.presetsForSite(site.sourceId);
        final updates = presets.where((p) => p.unreadNewCount > 0).length;
        final showSiteBadge = site.isMultiSource;
        final groups = (!_timelineMode && _groupByCategory)
            ? ptiloGroupSearchItemsByCategory(
                context,
                presets,
                (p) => p.query.trim().isNotEmpty ? p.query : p.name,
              )
            : const <PtiloSearchCategoryGroup<PtiloSearchPreset>>[];
        final renderGrouped =
            !_timelineMode &&
            _groupByCategory &&
            ptiloHasCategorizedSearchGroups(groups);

        Widget body;
        if (presets.isEmpty) {
          final hasOtherSites = !showSiteBadge && c.searchPresets.isNotEmpty;
          body = Padding(
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: Text(
              hasOtherSites
                  ? siteStrings(context).emptySitePresets
                  : '暂无搜索预设。在上方输入关键词后点击「存为预设」即可保存条件并追踪更新。',
              style: Theme.of(context).textTheme.bodySmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
          );
        } else if (_timelineMode) {
          final buckets = ptiloGroupSearchItemsByTimeline(
            presets,
            (p) => p.effectiveTimelineAt,
          );
          body = PtiloSearchTimelineView<PtiloSearchPreset>(
            buckets: buckets,
            timestampOf: (p) => p.effectiveTimelineAt,
            itemBuilder: (context, preset, timeLabel) => _buildPresetChip(
              preset,
              showCategoryIcon: true,
              showSiteBadge: showSiteBadge,
              timeLabel: timeLabel,
            ),
          );
        } else if (renderGrouped) {
          body = PtiloSearchCategoryGroupedWrap<PtiloSearchPreset>(
            groups: groups,
            itemBuilder: (context, preset) => _buildPresetChip(
              preset,
              showCategoryIcon: false,
              showSiteBadge: showSiteBadge,
            ),
          );
        } else {
          body = Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final preset in presets)
                _buildPresetChip(
                  preset,
                  showCategoryIcon: true,
                  showSiteBadge: showSiteBadge,
                ),
            ],
          );
        }

        return PtiloSearchWidgetCardShell(
          widgetId: 'search_preset_bar',
          icon: Icons.bookmark_rounded,
          title: '搜索预设',
          subtitle: !widget.isCompact && presets.isNotEmpty
              ? '共 ${presets.length} 个预设 · $updates 个更新'
              : null,
          badgeText: updates > 0
              ? '$updates 更新'
              : (presets.isNotEmpty ? '${presets.length} 个' : null),
          accentRole: WidgetAccentRole.secondary,
          isEditing: widget.isEditing,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Wrap(
                spacing: 6,
                runSpacing: 4,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  menu,
                  PtiloSearchHeaderTogglePill(
                    key: const ValueKey('search_preset_category_toggle'),
                    icon: Icons.category_outlined,
                    label: (_groupByCategory && !_timelineMode)
                        ? context.t.ptilo.tag_dict_grouping_on
                        : context.t.ptilo.tag_dict_group_by_category,
                    active: _groupByCategory && !_timelineMode,
                    onTap: () => setState(() {
                      if (_timelineMode) {
                        _timelineMode = false;
                        _groupByCategory = true;
                      } else {
                        _groupByCategory = !_groupByCategory;
                      }
                    }),
                  ),
                  PtiloSearchHeaderTogglePill(
                    key: const ValueKey('search_preset_timeline_toggle'),
                    icon: Icons.timeline_rounded,
                    label: '时间线',
                    active: _timelineMode,
                    onTap: () => setState(() => _timelineMode = !_timelineMode),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              body,
            ],
          ),
        );
      },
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
    this.showCategoryIcon = true,
    this.siteBadge,
    this.timeLabel,
  });

  final PtiloSearchPreset preset;
  final bool isActive;
  final bool canOverwrite;
  final VoidCallback onApply;
  final VoidCallback onOverwrite;
  final VoidCallback onToggleAutoCheck;
  final VoidCallback onDelete;
  final bool showCategoryIcon;
  final String? siteBadge;
  final String? timeLabel;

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
        onLongPress: () => ptiloSearchInspectTag(
          context,
          preset.query.trim().isNotEmpty ? preset.query : preset.name,
        ),
        child: SizedBox(
          height: 34,
          child: Padding(
            padding: const EdgeInsets.only(left: 10, right: 4),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (isActive) ...[
                  GlyphIcon(AppGlyphs.check, size: 14, color: fg),
                  const SizedBox(width: 4),
                ],
                Flexible(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 188),
                    child: Text(
                      ptiloSearchDisplayTerm(context, preset.name),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.labelMedium?.copyWith(
                        color: fg,
                        fontWeight: isActive
                            ? FontWeight.w700
                            : FontWeight.w500,
                      ),
                    ),
                  ),
                ),
                PtiloSearchTagMetaIcons(
                  rawTerm: preset.name,
                  color: fg,
                  showCategory: showCategoryIcon,
                ),
                if (siteBadge != null && siteBadge!.isNotEmpty) ...[
                  const SizedBox(width: 5),
                  Text(
                    siteBadge!,
                    style: Theme.of(context).textTheme.labelSmall
                        ?.copyWith(color: fg.withValues(alpha: 0.64)),
                  ),
                ],
                if (timeLabel != null && timeLabel!.isNotEmpty) ...[
                  const SizedBox(width: 5),
                  Text(
                    timeLabel!,
                    style: Theme.of(context).textTheme.labelSmall
                        ?.copyWith(color: fg.withValues(alpha: 0.68)),
                  ),
                ],
                if (preset.collectedCount != null) ...[
                  const SizedBox(width: 5),
                  Text(
                    '${preset.collectedCount}篇',
                    style: Theme.of(context).textTheme.labelSmall
                        ?.copyWith(color: fg.withValues(alpha: 0.76)),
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
                    child: GlyphIcon(
                      AppGlyphs.more,
                      size: 15,
                      color: fg.withValues(alpha: 0.72),
                    ),
                  ),
                  itemsBuilder: (menuContext) => [
                    if (canOverwrite)
                      VenireMoreMenuItem(
                        icon: Icons.sync_rounded,
                        label: '用当前搜索条件更新',
                        onPressed: onOverwrite,
                      ),
                    VenireMoreMenuItem(
                      icon: Icons.menu_book_rounded,
                      label: '查看标签词典释义',
                      onPressed: () => ptiloSearchInspectTag(
                        context,
                        preset.query.trim().isNotEmpty
                            ? preset.query
                            : preset.name,
                      ),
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

/// 3. 「搜索历史与置顶」小组件（2×1，TERTIARY，按网站隔离 + 默认开启词典分类 + 时间线视图）
class PtiloSearchHistoryWidgetCard extends StatefulWidget {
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
  State<PtiloSearchHistoryWidgetCard> createState() =>
      _PtiloSearchHistoryWidgetCardState();
}

class _PtiloSearchHistoryWidgetCardState
    extends State<PtiloSearchHistoryWidgetCard> {
  bool _initialized = false;
  bool _groupByCategory = true;
  bool _timelineMode = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (!_initialized) {
      _groupByCategory = loadPtiloDetailTagsGroupByCategory(
        PtiloCardSettingsScope.storeOf(context),
      );
      _initialized = true;
    }
  }

  Widget _buildHistoryPill(
    String term, {
    required bool pinned,
    required String needle,
    required bool showCategoryIcon,
    String? timeLabel,
  }) {
    final c = widget.controller;
    return PtiloSearchHistoryPill(
      term: term,
      pinned: pinned,
      matchesQuery: needle.isNotEmpty && term.toLowerCase().contains(needle),
      showCategoryIcon: showCategoryIcon,
      timeLabel: timeLabel,
      onTap: () => widget.onSearchTerm(term),
      onTogglePin: () => c.togglePinKeyword(term),
      onRemove: pinned
          ? () => c.togglePinKeyword(term)
          : () => c.removeSearchHistoryItem(term),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final c = widget.controller;
    final pinned = c.pinnedKeywords;
    final pinnedSet = pinned.toSet();
    final recent = c.searchHistory
        .where((e) => !pinnedSet.contains(e))
        .toList(growable: false);
    final needle = c.searchQuery.trim().toLowerCase();

    final entries = <({String term, bool pinned, int timestampMs})>[
      for (final term in pinned)
        (
          term: term,
          pinned: true,
          timestampMs:
              c.pinnedKeywordTimestamps[term] ??
              c.searchHistoryTimestamps[term] ??
              0,
        ),
      for (final term in recent.take(_timelineMode ? 24 : 12))
        (
          term: term,
          pinned: false,
          timestampMs: c.searchHistoryTimestamps[term] ?? 0,
        ),
    ];

    final groups = (!_timelineMode && _groupByCategory)
        ? ptiloGroupSearchItemsByCategory(context, entries, (e) => e.term)
        : const <
            PtiloSearchCategoryGroup<
              ({String term, bool pinned, int timestampMs})
            >
          >[];
    final renderGrouped =
        !_timelineMode &&
        _groupByCategory &&
        ptiloHasCategorizedSearchGroups(groups);

    Widget body;
    if (entries.isEmpty) {
      body = Padding(
        padding: const EdgeInsets.symmetric(vertical: 6),
        child: Text(
          '暂无历史记录，搜索过的标签或关键词会自动按当前站点保存在这里。',
          style: Theme.of(context).textTheme.bodySmall
              ?.copyWith(color: scheme.onSurfaceVariant),
        ),
      );
    } else if (_timelineMode) {
      final buckets = ptiloGroupSearchItemsByTimeline(
        entries,
        (e) => e.timestampMs,
      );
      body =
          PtiloSearchTimelineView<
            ({String term, bool pinned, int timestampMs})
          >(
            buckets: buckets,
            timestampOf: (e) => e.timestampMs,
            itemBuilder: (context, entry, timeLabel) => _buildHistoryPill(
              entry.term,
              pinned: entry.pinned,
              needle: needle,
              showCategoryIcon: true,
              timeLabel: timeLabel,
            ),
          );
    } else if (renderGrouped) {
      body =
          PtiloSearchCategoryGroupedWrap<
            ({String term, bool pinned, int timestampMs})
          >(
            groups: groups,
            itemBuilder: (context, entry) => _buildHistoryPill(
              entry.term,
              pinned: entry.pinned,
              needle: needle,
              showCategoryIcon: false,
            ),
          );
    } else {
      body = Wrap(
        spacing: 8,
        runSpacing: 8,
        children: [
          for (final entry in entries)
            _buildHistoryPill(
              entry.term,
              pinned: entry.pinned,
              needle: needle,
              showCategoryIcon: true,
            ),
        ],
      );
    }

    return PtiloSearchWidgetCardShell(
      widgetId: 'search_history_pinned',
      icon: Icons.schedule_rounded,
      title: '搜索历史与置顶',
      subtitle: widget.isCompact
          ? null
          : '置顶 ${pinned.length} 条 · 历史 ${recent.length} 条',
      badgeText: pinned.isNotEmpty ? '${pinned.length} 置顶' : null,
      accentRole: WidgetAccentRole.tertiary,
      isEditing: widget.isEditing,
      trailing: Wrap(
        spacing: 6,
        runSpacing: 4,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          PtiloSearchHeaderTogglePill(
            key: const ValueKey('search_history_category_toggle'),
            icon: Icons.category_outlined,
            label: (_groupByCategory && !_timelineMode)
                ? context.t.ptilo.tag_dict_grouping_on
                : context.t.ptilo.tag_dict_group_by_category,
            active: _groupByCategory && !_timelineMode,
            onTap: () => setState(() {
              if (_timelineMode) {
                _timelineMode = false;
                _groupByCategory = true;
              } else {
                _groupByCategory = !_groupByCategory;
              }
            }),
          ),
          PtiloSearchHeaderTogglePill(
            key: const ValueKey('search_history_timeline_toggle'),
            icon: Icons.timeline_rounded,
            label: '时间线',
            active: _timelineMode,
            onTap: () => setState(() => _timelineMode = !_timelineMode),
          ),
          if (needle.isNotEmpty)
            PtiloSearchMiniDockPill(
              label: pinned.contains(c.searchQuery.trim()) ? '已置顶' : '置顶当前词',
              bg: scheme.primaryContainer,
              fg: scheme.onPrimaryContainer,
              onTap: () => c.togglePinKeyword(c.searchQuery),
            ),
          PtiloSearchMiniDockPill(
            label: '显隐',
            bg: scheme.surfaceContainerHigh,
            fg: scheme.onSurfaceVariant,
            onTap: widget.onOpenVisibilitySettings,
          ),
          if (recent.isNotEmpty)
            PtiloSearchMiniDockPill(
              label: '清空',
              bg: scheme.surfaceContainerHigh,
              fg: scheme.onSurfaceVariant,
              onTap: c.clearSearchHistory,
            ),
        ],
      ),
      child: body,
    );
  }
}

/// 4. 「收藏标签」小组件（4×1，TERTIARY，按网站隔离 + 默认开启词典分类）
class PtiloSearchFavoriteTagsWidgetCard extends StatefulWidget {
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
  State<PtiloSearchFavoriteTagsWidgetCard> createState() =>
      _PtiloSearchFavoriteTagsWidgetCardState();
}

class _PtiloSearchFavoriteTagsWidgetCardState
    extends State<PtiloSearchFavoriteTagsWidgetCard> {
  bool _initialized = false;
  bool _groupByCategory = true;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (!_initialized) {
      _groupByCategory = loadPtiloDetailTagsGroupByCategory(
        PtiloCardSettingsScope.storeOf(context),
      );
      _initialized = true;
    }
  }

  Widget _buildTagPill(BuildContext context, String tag, bool showCategory) {
    final scheme = Theme.of(context).colorScheme;
    return GestureDetector(
      onLongPress: () => ptiloSearchInspectTag(context, tag),
      onSecondaryTap: () => ptiloSearchInspectTag(context, tag),
      child: VenireSelectablePill(
        selected: false,
        icon: Icons.tag_rounded,
        label: ptiloSearchDisplayTerm(context, tag),
        trailing: PtiloSearchTagMetaIcons(
          rawTerm: tag,
          color: scheme.onTertiaryContainer,
          showCategory: showCategory,
        ),
        unselectedColor: scheme.tertiaryContainer.withValues(alpha: 0.78),
        unselectedForegroundColor: scheme.onTertiaryContainer,
        onTap: () => widget.onSearchTag(tag),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tags = widget.tags;
    final groups = _groupByCategory
        ? ptiloGroupSearchItemsByCategory(context, tags, (t) => t)
        : const <PtiloSearchCategoryGroup<String>>[];
    final renderGrouped =
        _groupByCategory && ptiloHasCategorizedSearchGroups(groups);

    return PtiloSearchWidgetCardShell(
      widgetId: 'search_favorite_tags',
      icon: Icons.favorite_rounded,
      title: '收藏标签',
      badgeText: tags.isNotEmpty ? '${tags.length}' : null,
      accentRole: WidgetAccentRole.tertiary,
      isEditing: widget.isEditing,
      trailing: PtiloSearchHeaderTogglePill(
        key: const ValueKey('search_favorite_category_toggle'),
        icon: Icons.category_outlined,
        label: _groupByCategory
            ? context.t.ptilo.tag_dict_grouping_on
            : context.t.ptilo.tag_dict_group_by_category,
        active: _groupByCategory,
        onTap: () => setState(() => _groupByCategory = !_groupByCategory),
      ),
      child: tags.isEmpty
          ? Text(
              '可从作品标签的菜单选择「收藏此标签」，加入快捷搜索。',
              style: Theme.of(context).textTheme.bodySmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            )
          : renderGrouped
          ? PtiloSearchCategoryGroupedWrap<String>(
              groups: groups,
              itemBuilder: (context, tag) => _buildTagPill(context, tag, false),
            )
          : Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final tag in tags) _buildTagPill(context, tag, true),
              ],
            ),
    );
  }
}
