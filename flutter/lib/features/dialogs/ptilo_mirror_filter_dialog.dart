import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 1:1 对齐 `55_dialog_mirror_filter` (`PtiloMirrorFilterSheet.kt`)：
/// 纯本地 SQLite 多维筛选与排序面板（排序方式 + 正反序 + 作品类型 + 画幅页数 + 分级 AI 状态 + 最低收藏热度 + 命中条数按钮）。
Future<void> showPtiloMirrorFilterSheet(
  BuildContext context,
  PtiloSettingsStore store, {
  int matchedCount = 42,
  VoidCallback? onApply,
}) {
  return showVenireOverlay<void>(
    context: context,
    builder: (ctx) => ListenableBuilder(
      listenable: store,
      builder: (ctx, _) {
        final scheme = Theme.of(ctx).colorScheme;
        final tt = Theme.of(ctx).textTheme;
        final isWide = MediaQuery.sizeOf(ctx).width >= 680;
        final sortKey = store.stringValue('mirrorFilter.sort', 'bookmarked');
        final sortDesc = store.boolValue('mirrorFilter.sortDesc', true);
        final workType = store.stringValue('mirrorFilter.workType', 'illust');
        final aspect = store.stringValue('mirrorFilter.aspect', 'all');
        final rating = store.stringValue('mirrorFilter.rating', 'all');
        final minBookmarks = store.stringValue(
          'mirrorFilter.minBookmarks',
          'none',
        );

        Widget chips(
          String title,
          List<(String, String)> items,
          String current,
          String key,
        ) {
          return Padding(
            padding: const EdgeInsets.only(bottom: 14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final it in items)
                      ChoiceChip(
                        showCheckmark: false,
                        shape: const StadiumBorder(),
                        side: current == it.$1
                            ? BorderSide.none
                            : BorderSide(
                                color: scheme.outlineVariant,
                                width: 1,
                              ),
                        backgroundColor: Colors.transparent,
                        selectedColor: scheme.primaryContainer,
                        labelStyle: tt.labelMedium?.copyWith(
                          fontWeight: current == it.$1
                              ? FontWeight.w800
                              : FontWeight.w600,
                          color: current == it.$1
                              ? scheme.onPrimaryContainer
                              : scheme.onSurface,
                        ),
                        label: Text(it.$2),
                        selected: current == it.$1,
                        onSelected: (_) => store.setValue(key, it.$1),
                      ),
                  ],
                ),
              ],
            ),
          );
        }

        return PtiloExpressiveDialogShell(
          key: const ValueKey('ptilo_mirror_filter_sheet'),
          title: ptiloL10n(context, '筛选与排序', 'Filter & Sort'),
          subtitle: ptiloL10n(
            context,
            '纯本地 SQLite 实时计算，不消耗 Pixiv 请求配额',
            'Instant local SQLite evaluation · zero Pixiv API quota used',
          ),
          showHeaderDivider: true,
          showFooterDivider: true,
          maxWidth: isWide ? 1050 : 660,
          footer: Row(
            children: [
              TextButton(
                onPressed: () {
                  store.setValue('mirrorFilter.sort', 'bookmarked');
                  store.setValue('mirrorFilter.sortDesc', true);
                  store.setValue('mirrorFilter.workType', 'illust');
                  store.setValue('mirrorFilter.aspect', 'all');
                  store.setValue('mirrorFilter.rating', 'all');
                  store.setValue('mirrorFilter.minBookmarks', 'none');
                },
                child: Text(t.ptilo.reset),
              ),
              const Spacer(),
              FilledButton(
                onPressed: () {
                  Navigator.of(ctx).pop();
                  onApply?.call();
                },
                child: Text(
                  ptiloL10n(context, '查看 $matchedCount 件', 'View $matchedCount'),
                ),
              ),
            ],
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              chips(
                ptiloL10n(context, '排序方式', 'Sort By'),
                [
                  ('bookmarked', ptiloL10n(context, '收藏顺序', 'Bookmark Order')),
                  ('published', ptiloL10n(context, '发布时间', 'Published')),
                  ('popular', ptiloL10n(context, '人气', 'Popularity')),
                  ('views', ptiloL10n(context, '浏览量', 'Views')),
                  ('pages', ptiloL10n(context, '页数', 'Pages')),
                  ('aspect', ptiloL10n(context, '宽高比', 'Aspect')),
                  ('title', ptiloL10n(context, '标题', 'Title')),
                  ('random', ptiloL10n(context, '随机', 'Random')),
                ],
                sortKey,
                'mirrorFilter.sort',
              ),
              PtiloConnectedPillGroup<bool>(
                keyPrefix: 'mf_sort_dir',
                selectedValue: sortDesc,
                onSelected: (v) => store.setValue('mirrorFilter.sortDesc', v),
                options: [
                  (
                    value: true,
                    label: ptiloL10n(context, '从新到旧', 'Newest First'),
                    icon: null,
                  ),
                  (
                    value: false,
                    label: ptiloL10n(context, '从旧到新', 'Oldest First'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 14),
              chips(
                ptiloL10n(context, '作品类型', 'Work Type'),
                [
                  ('illust', ptiloL10n(context, '插画', 'Illust')),
                  ('manga', ptiloSettingTranslations(context).ptilo.manga),
                  ('ugoira', ptiloL10n(context, '动图', 'Ugoira')),
                ],
                workType,
                'mirrorFilter.workType',
              ),
              chips(
                ptiloL10n(context, '画幅与页数', 'Aspect & Pages'),
                [
                  ('landscape', ptiloL10n(context, '横图', 'Wide')),
                  ('portrait', ptiloL10n(context, '竖图', 'Tall')),
                  ('square', ptiloL10n(context, '方图', 'Square')),
                  ('single', ptiloL10n(context, '单页', 'Single')),
                  ('multi', ptiloL10n(context, '多页', 'Multi')),
                ],
                aspect,
                'mirrorFilter.aspect',
              ),
              chips(
                ptiloL10n(context, '分级、AI 与状态', 'Rating, AI & Validity'),
                [
                  ('safe', ptiloL10n(context, '全年龄', 'All Ages')),
                  ('r18', 'R-18'),
                  ('r18g', 'R-18G'),
                  ('no_ai', ptiloL10n(context, '排除 AI', 'Hide AI')),
                  ('only_ai', ptiloL10n(context, '仅 AI', 'AI Only')),
                  ('valid', ptiloL10n(context, '仅有效', 'Valid')),
                  ('invalid', ptiloL10n(context, '仅失效', 'Invalid')),
                  ('series', ptiloL10n(context, '仅系列作品', 'Series Only')),
                ],
                rating,
                'mirrorFilter.rating',
              ),
              chips(
                ptiloL10n(context, '最低收藏热度', 'Min Bookmarks'),
                [
                  ('none', ptiloL10n(context, '不限', 'Any')),
                  ('100', '100+'),
                  ('500', '500+'),
                  ('1000', '1千+'),
                  ('5000', '5千+'),
                  ('10000', '1万+'),
                ],
                minBookmarks,
                'mirrorFilter.minBookmarks',
              ),
            ],
          ),
        );
      },
    ),
  );
}
