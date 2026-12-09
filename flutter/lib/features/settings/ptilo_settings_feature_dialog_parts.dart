import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 对齐 `59_dialog_artist` (`PtiloArtistSheet.kt`)：
/// 画师资料头（头像/UID/关注/批量下载/简介）+ `插画/漫画 / 小说 / 画师收藏` 连通切换 + 作品网格。
Future<void> showPtiloArtistDialog(
  BuildContext context, {
  required String artistId,
  required String artistName,
  String handle = '@machiko_art',
  String bio = '自由插画师，专注透明感海岸风景与少女日常插画。约稿与委托请看置顶说明。',
  List<PtiloArtworkItem>? artworks,
  bool initialFollowed = true,
  ValueChanged<PtiloArtworkItem>? onSelectArtwork,
}) {
  final works = artworks ?? PtiloWorkspaceController.catalog.take(6).toList();
  var followed = initialFollowed;
  var tab = 0;

  return showVenireOverlay<void>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) {
        final scheme = Theme.of(ctx).colorScheme;
        final tt = Theme.of(ctx).textTheme;
        final isCompact = MediaQuery.sizeOf(ctx).width < 600;
        const cols = 2;
        return VenireExpressiveThemeBridge(
          child: Dialog(
            key: const ValueKey('ptilo_artist_dialog'),
            backgroundColor: scheme.surfaceContainerLow,
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
            insetPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 20),
            child: ConstrainedBox(
              constraints: BoxConstraints(
                maxWidth: isCompact ? 540 : 1120,
                minHeight: isCompact ? 420 : 680,
                maxHeight: 740,
              ),
              child: Padding(
                padding: const EdgeInsets.fromLTRB(22, 20, 22, 18),
                child: Column(
                  mainAxisSize: MainAxisSize.max,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        M3EShapeContainer(
                          kind: M3EShapeKind.clover4Leaf,
                          width: 48,
                          height: 48,
                          color: scheme.primaryContainer,
                          child: Center(
                            child: Text(
                              artistName.isEmpty ? 'A' : artistName.substring(0, 1),
                              style: tt.titleMedium?.copyWith(
                                color: scheme.onPrimaryContainer,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                          ),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(artistName, style: tt.titleLarge?.copyWith(fontWeight: FontWeight.w800)),
                              Text(
                                'UID $artistId · $handle · ${ptiloL10n(ctx, '插画', 'Illust')} 128 · ${ptiloL10n(ctx, '关注', 'Following')} 0',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                              ),
                            ],
                          ),
                        ),
                        if (!isCompact) ...[
                          FilledButton.tonal(
                            onPressed: () => setState(() => followed = !followed),
                            style: FilledButton.styleFrom(
                              backgroundColor: scheme.tertiaryContainer,
                              foregroundColor: scheme.onTertiaryContainer,
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Text(
                                  followed
                                      ? ptiloSettingTranslations(ctx).ptilo.following
                                      : ptiloL10n(ctx, '关注', 'Follow'),
                                ),
                                if (followed) ...[
                                  const SizedBox(width: 4),
                                  const Icon(Icons.check_rounded, size: 15),
                                ],
                              ],
                            ),
                          ),
                          const SizedBox(width: 8),
                          FilledButton.tonalIcon(
                            onPressed: () {},
                            style: FilledButton.styleFrom(
                              backgroundColor: scheme.surfaceContainerHigh,
                              foregroundColor: scheme.onSurface,
                            ),
                            icon: const Icon(Icons.download_rounded, size: 16),
                            label: Text(ptiloL10n(ctx, '批量下载', 'Batch Download')),
                          ),
                          const SizedBox(width: 8),
                        ],
                        IconButton.filledTonal(
                          onPressed: () => Navigator.of(ctx).pop(),
                          icon: const Icon(Icons.close_rounded, size: 18),
                        ),
                      ],
                    ),
                    if (isCompact) ...[
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          Expanded(
                            child: FilledButton.tonal(
                              onPressed: () =>
                                  setState(() => followed = !followed),
                              child: Text(
                                followed
                                    ? '${ptiloSettingTranslations(ctx).ptilo.following} ✓'
                                    : ptiloL10n(ctx, '关注', 'Follow'),
                              ),
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: OutlinedButton.icon(
                              onPressed: () {},
                              icon: const Icon(
                                Icons.download_rounded,
                                size: 16,
                              ),
                              label: Text(
                                ptiloL10n(ctx, '批量下载', 'Batch Download'),
                              ),
                            ),
                          ),
                        ],
                      ),
                    ],
                    const SizedBox(height: 8),
                    Text(
                      bio,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                    const SizedBox(height: 12),
                    Row(
                      children: [
                        Expanded(
                          child: PtiloConnectedPillGroup<int>(
                            keyPrefix: 'artist_dlg_tab',
                            selectedValue: tab,
                            onSelected: (v) => setState(() => tab = v),
                            options: [
                              (
                                value: 0,
                                label:
                                    '${ptiloL10n(ctx, '插画/漫画', 'Illust/Manga')} (${works.length})',
                                icon: null,
                              ),
                              (
                                value: 1,
                                label: ptiloL10n(ctx, '小说', 'Novels'),
                                icon: null,
                              ),
                              (
                                value: 2,
                                label:
                                    '${ptiloL10n(ctx, '画师收藏', 'Bookmarks')} (0)',
                                icon: null,
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(width: 8),
                        Icon(
                          Icons.grid_view_rounded,
                          size: 18,
                          color: scheme.primary,
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Flexible(
                      child: tab == 0
                          ? GridView.builder(
                              shrinkWrap: true,
                              gridDelegate:
                                  SliverGridDelegateWithFixedCrossAxisCount(
                                    crossAxisCount: cols,
                                    mainAxisSpacing: 10,
                                    crossAxisSpacing: 10,
                                    childAspectRatio: 0.84,
                                  ),
                              itemCount: works.length,
                              itemBuilder: (ctx, idx) {
                                final w = works[idx];
                                return GestureDetector(
                                  onTap: () {
                                    Navigator.of(ctx).pop();
                                    onSelectArtwork?.call(w);
                                  },
                                  child: Container(
                                    decoration: BoxDecoration(
                                      color: w.topColor.withValues(alpha: 0.72),
                                      borderRadius: BorderRadius.circular(18),
                                    ),
                                    padding: const EdgeInsets.all(10),
                                    alignment: Alignment.bottomLeft,
                                    child: Text(
                                      w.title,
                                      maxLines: 2,
                                      overflow: TextOverflow.ellipsis,
                                      style: tt.labelMedium?.copyWith(
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                );
                              },
                            )
                          : Center(
                              child: Padding(
                                padding: const EdgeInsets.symmetric(
                                  vertical: 40,
                                ),
                                child: Text(
                                  ptiloL10n(ctx, '暂无公开条目', 'No public items'),
                                  style: tt.bodyMedium?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                  ),
                                ),
                              ),
                            ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        );
      },
    ),
  );
}

/// 1:1 对齐 `64_dialog_prime_tags` (`PtiloPrimeTagsDialog.kt`)：
/// 热度标签目录（离线策展主题标签）+ 胶囊搜索框 + 3 色条缩略预览网格。
Future<void> showPtiloPrimeTagsDialog(
  BuildContext context, {
  List<({String tag, String zhName, List<Color> swatches})>? items,
  ValueChanged<String>? onSelectTag,
}) {
  final defaultItems =
      items ??
      const [
        (
          tag: 'オリジナル',
          zhName: '原创',
          swatches: [Color(0xFFC5CAE9), Color(0xFFB2DFDB), Color(0xFFDCE775)],
        ),
        (
          tag: '風景',
          zhName: '风景',
          swatches: [Color(0xFFB3E5FC), Color(0xFFC8E6C9), Color(0xFFDCEDC8)],
        ),
        (
          tag: '女の子',
          zhName: '女孩子',
          swatches: [Color(0xFFDCEDC8), Color(0xFFB2EBF2), Color(0xFFF8BBD0)],
        ),
        (
          tag: '水着',
          zhName: '泳装',
          swatches: [Color(0xFFB2EBF2), Color(0xFF80DEEA), Color(0xFFDCEDC8)],
        ),
      ];

  final searchCtrl = TextEditingController();
  var query = '';

  return showVenireOverlay<void>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) {
        final scheme = Theme.of(ctx).colorScheme;
        final tt = Theme.of(ctx).textTheme;
        final isCompact = MediaQuery.sizeOf(ctx).width < 600;
        final filtered = query.trim().isEmpty
            ? defaultItems
            : defaultItems
                  .where(
                    (e) =>
                        e.tag.toLowerCase().contains(query.toLowerCase()) ||
                        e.zhName.toLowerCase().contains(query.toLowerCase()),
                  )
                  .toList(growable: false);

        return PtiloExpressiveDialogShell(
          key: const ValueKey('ptilo_prime_tags_dialog'),
          title: ptiloL10n(ctx, '热度标签目录', 'Prime Tags Catalog'),
          subtitle: ptiloL10n(
            ctx,
            '精选 ${defaultItems.length} 个离线策展主题标签',
            '${defaultItems.length} curated offline theme tags',
          ),
          maxWidth: 540,
          minHeight: isCompact ? 420 : 680,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              SearchBar(
                controller: searchCtrl,
                onChanged: (v) => setState(() => query = v),
                hintText: ptiloL10n(ctx, '搜索标签或译名...', 'Search tag or translation...'),
                constraints: const BoxConstraints(minHeight: 46, maxHeight: 46),
                elevation: const WidgetStatePropertyAll(0),
                backgroundColor: WidgetStatePropertyAll(scheme.surfaceContainerHigh),
                leading: Icon(Icons.search_rounded, size: 18, color: scheme.onSurfaceVariant),
              ),
              const SizedBox(height: 16),
              GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: isCompact ? 2 : 3,
                  mainAxisSpacing: 16,
                  crossAxisSpacing: 14,
                  childAspectRatio: 1.35,
                ),
                itemCount: filtered.length,
                itemBuilder: (ctx, i) {
                  final item = filtered[i];
                  final primarySwatch = i == 1
                      ? scheme.tertiaryContainer
                      : (i == 2 ? scheme.primaryContainer : scheme.secondaryContainer);
                  return InkWell(
                    borderRadius: BorderRadius.circular(14),
                    onTap: () {
                      Navigator.of(ctx).pop();
                      onSelectTag?.call(item.tag);
                    },
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Expanded(
                          child: Row(
                            children: [
                              for (var s = 0; s < 3; s++) ...[
                                if (s > 0) const SizedBox(width: 4),
                                Expanded(
                                  child: Container(
                                    decoration: BoxDecoration(
                                      color: s == 0 ? primarySwatch : scheme.surfaceContainerHigh,
                                      borderRadius: BorderRadius.circular(8),
                                    ),
                                  ),
                                ),
                              ],
                            ],
                          ),
                        ),
                        const SizedBox(height: 6),
                        Text(item.zhName, maxLines: 1, overflow: TextOverflow.ellipsis, style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w800)),
                        Text(item.tag, maxLines: 1, overflow: TextOverflow.ellipsis, style: tt.labelSmall?.copyWith(fontSize: 10, color: scheme.onSurfaceVariant)),
                      ],
                    ),
                  );
                },
              ),
            ],
          ),
        );
      },
    ),
  );
}

/// 1:1 对齐 `65_dialog_ranking_date` (`PtiloRankingDatePickerDialog.kt`)：
/// 排行榜时光机（快捷跳转胶囊 + 月份切换 + 7 列日历网格 + 回今天/取消/穿越前往）。
Future<String?> showPtiloRankingDatePickerDialog(
  BuildContext context, {
  String? currentDate,
  ValueChanged<String>? onDateSelected,
  DateTime Function()? clock,
}) {
  final today = DateUtils.dateOnly((clock ?? DateTime.now)());
  DateTime parseInitial() {
    if (currentDate != null && currentDate.isNotEmpty) {
      final parsed = DateTime.tryParse(currentDate);
      if (parsed != null) return parsed;
    }
    return today;
  }

  var selected = parseInitial();
  var displayedMonth = DateTime(selected.year, selected.month, 1);

  String fmtIso(DateTime d) =>
      '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

  return showVenireOverlay<String>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) {
        final scheme = Theme.of(ctx).colorScheme;
        final tt = Theme.of(ctx).textTheme;
        final daysInMonth = DateUtils.getDaysInMonth(
          displayedMonth.year,
          displayedMonth.month,
        );
        final firstWeekday = displayedMonth.weekday % 7; // 0 = Sunday
        final presets = [
          (ptiloL10n(ctx, '今日', 'Today'), today),
          (
            ptiloL10n(ctx, '昨日', 'Yesterday'),
            today.subtract(const Duration(days: 1)),
          ),
          (
            ptiloL10n(ctx, '7天前', '7d ago'),
            today.subtract(const Duration(days: 7)),
          ),
          (
            ptiloL10n(ctx, '30天前', '30d ago'),
            today.subtract(const Duration(days: 30)),
          ),
          (
            ptiloL10n(ctx, '1年前', '1y ago'),
            DateTime(today.year - 1, today.month, today.day),
          ),
          (
            ptiloL10n(ctx, '5年前', '5y ago'),
            DateTime(today.year - 5, today.month, today.day),
          ),
        ];
        final weekdays =
            ptiloSettingTranslations(ctx).$meta.locale == AppLocale.enUs
            ? const ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat']
            : const ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];

        return VenireExpressiveThemeBridge(
          child: Dialog(
            key: const ValueKey('ptilo_ranking_date_picker_dialog'),
            backgroundColor: scheme.surfaceContainerLow,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(28),
            ),
            insetPadding: const EdgeInsets.symmetric(
              horizontal: 20,
              vertical: 20,
            ),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 440),
              child: Padding(
                padding: const EdgeInsets.all(20),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                ptiloL10n(
                                  ctx,
                                  '排行榜时光机',
                                  'Ranking Time Machine',
                                ),
                                style: tt.titleLarge?.copyWith(
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                              Text(
                                ptiloL10n(
                                  ctx,
                                  '选择任意历史日期查看当日 Pixiv 榜单',
                                  'Pick any past date for Pixiv ranking',
                                ),
                                style: tt.bodySmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                          ),
                        ),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 6,
                          ),
                          decoration: BoxDecoration(
                            color: scheme.primaryContainer,
                            borderRadius: BorderRadius.circular(999),
                          ),
                          child: Text(
                            fmtIso(selected),
                            style: tt.labelLarge?.copyWith(
                              color: scheme.onPrimaryContainer,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Align(
                      alignment: Alignment.centerLeft,
                      child: Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: [
                          for (final p in presets)
                            VenireAnimatedPill(
                              label: p.$1,
                              selected: fmtIso(selected) == fmtIso(p.$2),
                              onTap: () => setState(() {
                                selected = p.$2;
                                displayedMonth = DateTime(
                                  p.$2.year,
                                  p.$2.month,
                                  1,
                                );
                              }),
                            ),
                        ],
                      ),
                    ),
                    const Divider(height: 22),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Row(
                          children: [
                            IconButton.filledTonal(
                              onPressed: () => setState(
                                () => displayedMonth = DateTime(
                                  displayedMonth.year - 1,
                                  displayedMonth.month,
                                  1,
                                ),
                              ),
                              icon: const Text('«'),
                            ),
                            const SizedBox(width: 4),
                            IconButton.filledTonal(
                              onPressed: () => setState(
                                () => displayedMonth = DateTime(
                                  displayedMonth.year,
                                  displayedMonth.month - 1,
                                  1,
                                ),
                              ),
                              icon: const Text('‹'),
                            ),
                          ],
                        ),
                        Expanded(
                          child: Text(
                            '${displayedMonth.year}${ptiloL10n(ctx, '年 ', '-')}${displayedMonth.month}${ptiloL10n(ctx, '月', '')}',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            textAlign: TextAlign.center,
                            style: tt.titleMedium?.copyWith(
                              color: scheme.primary,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                        Row(
                          children: [
                            IconButton.filledTonal(
                              onPressed: () => setState(
                                () => displayedMonth = DateTime(
                                  displayedMonth.year,
                                  displayedMonth.month + 1,
                                  1,
                                ),
                              ),
                              icon: const Text('›'),
                            ),
                            const SizedBox(width: 4),
                            IconButton.filledTonal(
                              onPressed: () => setState(
                                () => displayedMonth = DateTime(
                                  displayedMonth.year + 1,
                                  displayedMonth.month,
                                  1,
                                ),
                              ),
                              icon: const Text('»'),
                            ),
                          ],
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Row(
                      children: [
                        for (final w in weekdays)
                          Expanded(
                            child: Center(
                              child: Text(
                                w,
                                style: tt.labelSmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ),
                          ),
                      ],
                    ),
                    const SizedBox(height: 6),
                    GridView.builder(
                      shrinkWrap: true,
                      physics: const NeverScrollableScrollPhysics(),
                      gridDelegate:
                          const SliverGridDelegateWithFixedCrossAxisCount(
                            crossAxisCount: 7,
                            childAspectRatio: 1.15,
                          ),
                      itemCount: firstWeekday + daysInMonth,
                      itemBuilder: (ctx, index) {
                        if (index < firstWeekday)
                          return const SizedBox.shrink();
                        final day = index - firstWeekday + 1;
                        final date = DateTime(
                          displayedMonth.year,
                          displayedMonth.month,
                          day,
                        );
                        final isSelected = fmtIso(date) == fmtIso(selected);
                        final isToday = fmtIso(date) == fmtIso(today);
                        final isFuture = date.isAfter(today);
                        return GestureDetector(
                          onTap: isFuture
                              ? null
                              : () => setState(() => selected = date),
                          child: Container(
                            margin: const EdgeInsets.all(2),
                            decoration: BoxDecoration(
                              shape: BoxShape.circle,
                              color: isSelected
                                  ? scheme.primary
                                  : Colors.transparent,
                              border: isToday && !isSelected
                                  ? Border.all(
                                      color: scheme.primary,
                                      width: 1.5,
                                    )
                                  : null,
                            ),
                            alignment: Alignment.center,
                            child: Text(
                              '$day',
                              style: tt.labelMedium?.copyWith(
                                color: isSelected
                                    ? scheme.onPrimary
                                    : (isFuture
                                          ? scheme.onSurfaceVariant.withValues(
                                              alpha: 0.38,
                                            )
                                          : scheme.onSurface),
                                fontWeight: isSelected ? FontWeight.w800 : null,
                              ),
                            ),
                          ),
                        );
                      },
                    ),
                    const SizedBox(height: 12),
                    Row(
                      children: [
                        TextButton(
                          onPressed: () => setState(() {
                            selected = today;
                            displayedMonth = DateTime(
                              today.year,
                              today.month,
                              1,
                            );
                          }),
                          child: Text(ptiloL10n(ctx, '回今天', 'Today')),
                        ),
                        const Spacer(),
                        TextButton(
                          onPressed: () => Navigator.of(ctx).pop(),
                          child: Text(t.ptilo.cancel),
                        ),
                        const SizedBox(width: 8),
                        FilledButton(
                          onPressed: () {
                            final iso = fmtIso(selected);
                            onDateSelected?.call(iso);
                            Navigator.of(ctx).pop(iso);
                          },
                          child: Text(ptiloL10n(ctx, '穿越前往', 'Travel')),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          ),
        );
      },
    ),
  );
}

/// 1:1 对齐 `68_dialog_recommended_artists` (`PtiloRecommendedArtistsDialog.kt`)：
/// 推荐画师横向作品条陈列窗（头像/名称/handle/`6 张作品` + 多图 `1/3P` 卡片横向滚栏）。
Future<void> showPtiloRecommendedArtistsDialog(
  BuildContext context,
  PtiloWorkspaceController controller, {
  ValueChanged<PtiloArtworkItem>? onSelectArtwork,
}) {
  final artists = [
    (name: '街子まき', handle: '@machiko', works: PtiloWorkspaceController.catalog),
    (name: 'sheep', handle: '@sheep_art', works: PtiloWorkspaceController.catalog.reversed.toList()),
    (name: 'チャイ', handle: '@chai_illust', works: PtiloWorkspaceController.catalog),
    (name: '汐月', handle: '@shizuki', works: PtiloWorkspaceController.catalog.reversed.toList()),
  ];
  return showVenireOverlay<void>(
    context: context,
    builder: (ctx) {
      final scheme = Theme.of(ctx).colorScheme;
      final tt = Theme.of(ctx).textTheme;
      final isCompact = MediaQuery.sizeOf(ctx).width < 600;
      return VenireExpressiveThemeBridge(
        child: Dialog(
          key: const ValueKey('ptilo_recommended_artists_dialog'),
          backgroundColor: scheme.surfaceContainerLow,
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
          insetPadding: const EdgeInsets.symmetric(horizontal: 18, vertical: 20),
          child: ConstrainedBox(
            constraints: BoxConstraints(
              maxWidth: isCompact ? 540 : 1120,
              minHeight: isCompact ? 420 : 680,
              maxHeight: 740,
            ),
            child: Padding(
              padding: const EdgeInsets.fromLTRB(20, 16, 20, 16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(ptiloL10n(ctx, '推荐画师', 'Recommended Artists'), style: tt.titleLarge?.copyWith(fontWeight: FontWeight.w800)),
                            Text(
                              ptiloL10n(ctx, '每位画师展示 6 张作品 · 共 ${artists.length} 位', '6 artworks per artist · ${artists.length} artists'),
                              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                          ],
                        ),
                      ),
                      IconButton.filledTonal(onPressed: () => Navigator.of(ctx).pop(), icon: const Icon(Icons.view_agenda_outlined, size: 18)),
                      const SizedBox(width: 6),
                      IconButton.filledTonal(onPressed: () => Navigator.of(ctx).pop(), icon: const Icon(Icons.close_rounded, size: 18)),
                    ],
                  ),
                  const SizedBox(height: 12),
                  Expanded(
                    child: ListView.separated(
                      itemCount: artists.length,
                      separatorBuilder: (_, _) => const SizedBox(height: 16),
                      itemBuilder: (ctx, idx) {
                        final artist = artists[idx];
                        return Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Container(
                              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                              decoration: BoxDecoration(color: scheme.surfaceBright, borderRadius: BorderRadius.circular(18)),
                              child: Row(
                                children: [
                                  M3EShapeContainer(
                                    kind: M3EShapeKind.cookie9Sided,
                                    width: 38,
                                    height: 38,
                                    color: scheme.primaryContainer,
                                    child: Center(
                                      child: Text(
                                        artist.name.substring(0, 1),
                                        style: tt.labelLarge?.copyWith(color: scheme.onPrimaryContainer, fontWeight: FontWeight.w800),
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 10),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment: CrossAxisAlignment.start,
                                      children: [
                                        Text(artist.name, style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w800)),
                                        Text('${artist.handle} · ${artist.works.length}${ptiloL10n(ctx, ' 张作品', ' works')}', style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant)),
                                      ],
                                    ),
                                  ),
                                  Icon(Icons.chevron_right_rounded, color: scheme.onSurfaceVariant),
                                ],
                              ),
                            ),
                            const SizedBox(height: 10),
                            SizedBox(
                              height: 210,
                              child: ListView.separated(
                                scrollDirection: Axis.horizontal,
                                itemCount: artist.works.length,
                                separatorBuilder: (_, _) => const SizedBox(width: 10),
                                itemBuilder: (ctx, wIdx) {
                                  final w = artist.works[wIdx];
                                  return GestureDetector(
                                    onTap: () {
                                      Navigator.of(ctx).pop();
                                      onSelectArtwork?.call(w);
                                    },
                                    child: Container(
                                      width: 158,
                                      decoration: BoxDecoration(
                                        borderRadius: BorderRadius.circular(18),
                                        gradient: LinearGradient(
                                          begin: Alignment.topCenter,
                                          end: Alignment.bottomCenter,
                                          colors: [
                                            wIdx.isEven ? scheme.primaryContainer : scheme.tertiaryContainer,
                                            Colors.black.withValues(alpha: 0.72),
                                          ],
                                          stops: const [0.45, 1.0],
                                        ),
                                      ),
                                      padding: const EdgeInsets.all(10),
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Container(
                                            padding: const EdgeInsets.symmetric(
                                              horizontal: 7,
                                              vertical: 2,
                                            ),
                                            decoration: BoxDecoration(
                                              color: Colors.black.withValues(
                                                alpha: 0.55,
                                              ),
                                              borderRadius:
                                                  BorderRadius.circular(999),
                                            ),
                                            child: Text(
                                              '1/${w.pageCount}P',
                                              style: const TextStyle(
                                                color: Colors.white,
                                                fontSize: 10,
                                                fontWeight: FontWeight.w700,
                                              ),
                                            ),
                                          ),
                                          const Spacer(),
                                          Text(
                                            w.title,
                                            maxLines: 2,
                                            overflow: TextOverflow.ellipsis,
                                            style: tt.labelMedium?.copyWith(
                                              color: Colors.white,
                                              fontWeight: FontWeight.w800,
                                            ),
                                          ),
                                          const SizedBox(height: 2),
                                          Row(
                                            mainAxisSize: MainAxisSize.min,
                                            children: [
                                              Icon(
                                                Icons.favorite_rounded,
                                                size: 11,
                                                color: Colors.redAccent.shade100,
                                              ),
                                              const SizedBox(width: 3),
                                              Text(
                                                '${w.bookmarkCount}',
                                                style: tt.labelSmall?.copyWith(
                                                  color: Colors.white.withValues(
                                                    alpha: 0.9,
                                                  ),
                                                  fontSize: 10,
                                                ),
                                              ),
                                            ],
                                          ),
                                        ],
                                      ),
                                    ),
                                  );
                                },
                              ),
                            ),
                          ],
                        );
                      },
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    },
  );
}
