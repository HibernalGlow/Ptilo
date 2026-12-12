import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 按 Rust `booru.capabilities` 能力驱动的外站搜索控制条：
/// - 最新 / 热门时间范围（含 Danbooru/Moebooru day/week/month 与 Wallhaven topRange 1d..1y）
/// - 历史排行日期选择器（`supportsPopularDate == true` 时显示）
/// - 排序方式下拉（`sorts` 多于一项且非热门模式时显示）
/// - 分级过滤下拉（`supportsRatings != false` 时显示）
/// - 在浏览器打开原站（按当前搜索词跳标签页，无词跳站主页）
/// - 视图布局切换与刷新
class PtiloExternalCapabilityControlBar extends StatelessWidget {
  const PtiloExternalCapabilityControlBar({
    super.key,
    required this.controller,
    required this.onCycleLayout,
    this.onOpenLayoutPopover,
    required this.onRefresh,
  });

  final PtiloWorkspaceController controller;
  final VoidCallback onCycleLayout;
  final void Function(Rect? Function() anchorOf)? onOpenLayoutPopover;
  final VoidCallback onRefresh;

  static String _popularRangeLabel(String range) => switch (range) {
    'day' => '今日热门',
    'week' => '本周热门',
    'month' => '本月热门',
    '1d' => '1天榜',
    '3d' => '3天榜',
    '1w' => '1周榜',
    '1M' => '1月榜',
    '3M' => '3月榜',
    '6M' => '6月榜',
    '1y' => '年度榜',
    _ => range,
  };

  static String _sortLabel(String sort) => switch (sort) {
    'date_desc' => '最新',
    'score_desc' => '最高分',
    'popular' => '热门',
    'favorites_desc' => '最多收藏',
    'random' => '随机',
    'relevance' => '相关度',
    _ => sort,
  };

  static String _ratingLabel(String rating) => switch (rating) {
    'safe' => '安全 (Safe)',
    'questionable' => '存疑 (Q)',
    'explicit' => '限制级 (R18)',
    _ => '全分级',
  };

  static String _formatYmd(DateTime dt) {
    final y = dt.year.toString().padLeft(4, '0');
    final m = dt.month.toString().padLeft(2, '0');
    final d = dt.day.toString().padLeft(2, '0');
    return '$y-$m-$d';
  }

  Rect? _anchorRectOf(BuildContext ctx) {
    final box = ctx.findRenderObject() as RenderBox?;
    if (box == null || !box.hasSize) return null;
    return box.localToGlobal(Offset.zero) & box.size;
  }

  Future<void> _pickPopularDate(BuildContext context) async {
    final now = DateTime.now();
    final parsed = controller.activeExternalPopularDate != null
        ? DateTime.tryParse(controller.activeExternalPopularDate!)
        : null;
    final picked = await showDatePicker(
      context: context,
      initialDate: parsed != null && !parsed.isAfter(now) ? parsed : now,
      firstDate: DateTime(2005, 1, 1),
      lastDate: now,
    );
    if (picked != null) {
      await controller.setExternalPopularDate(_formatYmd(picked));
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = controller;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final sourceId = c.activeSearchSourceId;
    final caps = c.externalSiteCapabilitiesCache[sourceId];
    final supportsPopular = caps?['supportsPopular'] == true;
    final supportsPopularDate = caps?['supportsPopularDate'] == true;
    final supportsRatings = caps == null || caps['supportsRatings'] != false;

    final rawRanges = caps?['popularRanges'];
    final popularRanges = <String>[
      if (supportsPopular && rawRanges is List)
        for (final r in rawRanges)
          if (r is String && r.isNotEmpty) r,
    ];

    final rawSorts = caps?['sorts'];
    final sorts = <String>[
      if (rawSorts is List)
        for (final s in rawSorts)
          if (s is String && s.isNotEmpty) s,
    ];

    final activeRange = c.activeExternalPopularRange;
    final activeDate = c.activeExternalPopularDate;
    final activeSort = sorts.contains(c.activeExternalSort)
        ? c.activeExternalSort
        : (sorts.isNotEmpty ? sorts.first : c.activeExternalSort);
    final activeRating = c.activeExternalRating;
    final layout = c.layoutModeFor('search');
    final queryText = c.searchQuery.trim();

    return Row(
      children: [
        Expanded(
          child: SingleChildScrollView(
            key: const ValueKey('ptilo_external_capability_controls_bar'),
            scrollDirection: Axis.horizontal,
            child: Row(
              children: [
                // 1. 最新 / 热门时间范围
                VenireSelectablePill(
                  key: const ValueKey('ptilo_ext_range_latest'),
                  selected: activeRange == null,
                  icon: Icons.schedule_rounded,
                  label: '最新',
                  onTap: () => c.setExternalPopularRange(null),
                ),
                if (popularRanges.length <= 4)
                  for (final range in popularRanges) ...[
                    const SizedBox(width: 6),
                    VenireSelectablePill(
                      key: ValueKey('ptilo_ext_range_$range'),
                      selected: activeRange == range,
                      icon: Icons.local_fire_department_rounded,
                      label: _popularRangeLabel(range),
                      onTap: () => c.setExternalPopularRange(range),
                    ),
                  ]
                else if (popularRanges.isNotEmpty) ...[
                  const SizedBox(width: 6),
                  VenireMoreMenuButton(
                    key: const ValueKey('ptilo_ext_popular_range_dropdown'),
                    tooltip: '热门榜单时间范围',
                    placement: PopupPlacement.overAnchorStart,
                    itemsBuilder: (context) => [
                      for (final range in popularRanges)
                        VenireMoreMenuItem(
                          label: _popularRangeLabel(range),
                          checked: activeRange == range,
                          onPressed: () => c.setExternalPopularRange(range),
                        ),
                    ],
                    child: _ControlDropdownCapsule(
                      selected: activeRange != null,
                      icon: Icons.local_fire_department_rounded,
                      label: activeRange != null
                          ? '热门：${_popularRangeLabel(activeRange)}'
                          : '热门榜单',
                    ),
                  ),
                ],
                // 2. 历史排行日期（Danbooru / Moebooru 等 supportsPopularDate）
                if (supportsPopularDate) ...[
                  const SizedBox(width: 6),
                  VenireSelectablePill(
                    key: const ValueKey('ptilo_ext_popular_date_btn'),
                    selected: activeDate != null,
                    icon: Icons.calendar_month_rounded,
                    label: activeDate ?? '历史排行',
                    trailing: activeDate != null
                        ? GestureDetector(
                            onTap: () => c.setExternalPopularDate(null),
                            child: Icon(
                              Icons.close_rounded,
                              size: 15,
                              color: scheme.onPrimaryContainer,
                            ),
                          )
                        : null,
                    onTap: () => _pickPopularDate(context),
                  ),
                ],
                // 3. 排序方式（非热门模式且站点支持多种排序）
                if (activeRange == null && sorts.length > 1) ...[
                  const SizedBox(width: 6),
                  VenireMoreMenuButton(
                    key: const ValueKey('ptilo_ext_sort_dropdown'),
                    tooltip: '排序方式',
                    placement: PopupPlacement.overAnchorStart,
                    itemsBuilder: (context) => [
                      for (final sort in sorts)
                        VenireMoreMenuItem(
                          label: _sortLabel(sort),
                          checked: activeSort == sort,
                          onPressed: () => c.setExternalSort(sort),
                        ),
                    ],
                    child: _ControlDropdownCapsule(
                      selected: activeSort != sorts.first,
                      icon: Icons.sort_rounded,
                      label: '排序：${_sortLabel(activeSort)}',
                    ),
                  ),
                ],
                // 4. 分级过滤
                if (supportsRatings) ...[
                  const SizedBox(width: 6),
                  VenireMoreMenuButton(
                    key: const ValueKey('ptilo_ext_rating_dropdown'),
                    tooltip: '内容分级',
                    placement: PopupPlacement.overAnchorStart,
                    itemsBuilder: (context) => [
                      for (final r in const [
                        'all',
                        'safe',
                        'questionable',
                        'explicit',
                      ])
                        VenireMoreMenuItem(
                          label: _ratingLabel(r),
                          checked: activeRating == r,
                          onPressed: () => c.setExternalRating(r),
                        ),
                    ],
                    child: _ControlDropdownCapsule(
                      selected: activeRating != 'all',
                      icon: Icons.shield_outlined,
                      label: _ratingLabel(activeRating),
                    ),
                  ),
                ],
                // 5. 在浏览器打开原站（按当前标签/关键词）
                if (sourceId != 'all_prisma') ...[
                  const SizedBox(width: 6),
                  VenireSelectablePill(
                    key: const ValueKey('ptilo_ext_open_browser_btn'),
                    selected: false,
                    icon: Icons.open_in_new_rounded,
                    label: queryText.isNotEmpty ? '原站看标签' : '原站打开',
                    onTap: () => c.openTagInBrowser(queryText),
                  ),
                ],
              ],
            ),
          ),
        ),
        const SizedBox(width: 6),
        Builder(
          builder: (btnCtx) => Tooltip(
            message: '切换视图布局（长按调密度）',
            child: InkWell(
              borderRadius: BorderRadius.circular(999),
              onTap: onCycleLayout,
              onLongPress: onOpenLayoutPopover == null
                  ? null
                  : () => onOpenLayoutPopover!(() => _anchorRectOf(btnCtx)),
              child: Padding(
                padding: const EdgeInsets.all(6),
                child: VenireAutoGlyphIcon.fromIconData(
                  switch (layout) {
                    PtiloFeedLayoutMode.masonry => Icons.dashboard_outlined,
                    PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
                    PtiloFeedLayoutMode.stream => Icons.view_agenda_outlined,
                  },
                  size: 18,
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
          ),
        ),
        IconButton(
          key: const ValueKey('ptilo_ext_controls_refresh_btn'),
          visualDensity: VisualDensity.compact,
          tooltip: '刷新结果',
          onPressed: onRefresh,
          icon: Icon(
            Icons.refresh_rounded,
            size: 18,
            color: tt.bodyMedium?.color,
          ),
        ),
      ],
    );
  }
}

class _ControlDropdownCapsule extends StatelessWidget {
  const _ControlDropdownCapsule({
    required this.selected,
    required this.icon,
    required this.label,
  });

  final bool selected;
  final IconData icon;
  final String label;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final fg = selected ? scheme.onPrimaryContainer : scheme.onSurfaceVariant;
    return Material(
      color: selected ? scheme.primaryContainer : scheme.surfaceContainerHigh,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: SizedBox(
        height: 34,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(icon, size: 15, color: fg),
              const SizedBox(width: 5),
              Text(
                label,
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(width: 2),
              Icon(Icons.keyboard_arrow_down_rounded, size: 16, color: fg),
            ],
          ),
        ),
      ),
    );
  }
}
