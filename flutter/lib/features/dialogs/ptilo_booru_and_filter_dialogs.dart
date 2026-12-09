import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/dialogs/ptilo_mirror_filter_dialog.dart' show showPtiloMirrorFilterSheet;
export 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart' show showPtiloCollectionFilterSheet;

/// 1:1 对齐 `PtiloBooruSiteEditorDialog.kt`：Booru 站点名称、Base URL、账号与 API Key 编辑器。
Future<void> showPtiloBooruSiteEditorDialog(
  BuildContext context, {
  required String siteId,
  required String siteName,
  required PtiloSettingsStore store,
}) {
  final urlCtrl = TextEditingController(
    text: store.stringValue('booru.site.$siteId.baseUrl', ''),
  );
  final userCtrl = TextEditingController(
    text: store.stringValue('booru.site.$siteId.username', ''),
  );
  final apiKeyCtrl = TextEditingController(
    text: store.stringValue('booru.site.$siteId.apiKey', ''),
  );

  return showVenireOverlay<void>(
    context: context,
    builder: (context) => PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_booru_site_editor_dialog'),
      title: t.ptilo.edit_source_site_sitename(ph1: siteName),
      maxWidth: 460,
      footer: Row(
        mainAxisAlignment: MainAxisAlignment.end,
        children: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(t.ptilo.cancel),
          ),
          const SizedBox(width: 8),
          FilledButton(
            onPressed: () async {
              await store.setValue(
                'booru.site.$siteId.baseUrl',
                urlCtrl.text.trim(),
              );
              await store.setValue(
                'booru.site.$siteId.username',
                userCtrl.text.trim(),
              );
              await store.setValue(
                'booru.site.$siteId.apiKey',
                apiKeyCtrl.text.trim(),
              );
              if (context.mounted) Navigator.of(context).pop();
            },
            child: Text(t.ptilo.save_to_the_kotlin_backend),
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          TextField(
            controller: urlCtrl,
            decoration: InputDecoration(
              isDense: true,
              labelText: t.ptilo.site_base_url,
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(14),
              ),
            ),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: userCtrl,
            decoration: InputDecoration(
              isDense: true,
              labelText: t.ptilo.username_login,
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(14),
              ),
            ),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: apiKeyCtrl,
            obscureText: true,
            decoration: InputDecoration(
              isDense: true,
              labelText: 'API Key / Cookie',
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(14),
              ),
            ),
          ),
        ],
      ),
    ),
  );
}

/// 1:1 对齐 `PtiloBooruWebVerifyDialog.kt`：Cloudflare / 盾验证 Cookie 导入弹窗。
Future<void> showPtiloBooruWebVerifyDialog(
  BuildContext context, {
  required String siteId,
  required String siteName,
  required PtiloSettingsStore store,
}) {
  final cookieCtrl = TextEditingController(
    text: store.stringValue('booru.site.$siteId.cookie', ''),
  );
  return showVenireOverlay<void>(
    context: context,
    builder: (context) => PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_booru_web_verify_dialog'),
      title: t.ptilo.shield_passing_cookie_sync_sitename(ph1: siteName),
      maxWidth: 460,
      footer: Row(
        mainAxisAlignment: MainAxisAlignment.end,
        children: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(t.ptilo.cancel),
          ),
          const SizedBox(width: 8),
          FilledButton(
            onPressed: () async {
              await store.setValue(
                'booru.site.$siteId.cookie',
                cookieCtrl.text.trim(),
              );
              if (context.mounted) Navigator.of(context).pop();
            },
            child: Text(t.ptilo.save_cookie),
          ),
        ],
      ),
      child: TextField(
        controller: cookieCtrl,
        maxLines: 4,
        decoration: InputDecoration(
          hintText: t
              .ptilo
              .paste_the_cookie_after_passing_cloudflare_verification_in_the_browser,
          border: OutlineInputBorder(
            borderRadius: BorderRadius.circular(14),
          ),
        ),
      ),
    ),
  );
}

/// 1:1 对齐 `54_dialog_search_filter` (`PtiloSearchFilterSheet.kt`)：
/// - 桌面端采用双栏 28dp Expressive Dialog（排序/热度/收藏/投稿时间 | 画幅/类型/分级AI/净化开关）；
/// - 移动端采用底部抽屉 + 2 段式切换（`热度与时间` | `画质与净化`）。
Future<void> showPtiloSearchFilterSheet(
  BuildContext context,
  PtiloSettingsStore store, {
  String query = 'オリジナル',
  VoidCallback? onApply,
}) {
  final width = MediaQuery.sizeOf(context).width;
  if (width >= 640) {
    return showVenireOverlay<void>(
      context: context,
      builder: (ctx) => Dialog(
        key: const ValueKey('ptilo_search_filter_sheet'),
        backgroundColor: Theme.of(ctx).colorScheme.surfaceContainerLow,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
        insetPadding: const EdgeInsets.symmetric(horizontal: 24, vertical: 24),
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 980, maxHeight: 720),
          child: _SearchFilterContent(
            store: store,
            query: query,
            isDesktopTwoCol: true,
            onApply: onApply,
          ),
        ),
      ),
    );
  }
  return VenireAdaptiveSheet.show<void>(
    context: context,
    sideSheetBreakpoint: 640,
    detents: const [0.78, 0.94],
    builder: (ctx, _) => ConstrainedBox(
      key: const ValueKey('ptilo_search_filter_sheet'),
      constraints: BoxConstraints(
        maxHeight: MediaQuery.sizeOf(ctx).height * 0.78,
      ),
      child: _SearchFilterContent(
        store: store,
        query: query,
        isDesktopTwoCol: false,
        onApply: onApply,
      ),
    ),
  );
}

class _SearchFilterContent extends StatefulWidget {
  const _SearchFilterContent({
    required this.store,
    required this.query,
    required this.isDesktopTwoCol,
    this.onApply,
  });

  final PtiloSettingsStore store;
  final String query;
  final bool isDesktopTwoCol;
  final VoidCallback? onApply;

  @override
  State<_SearchFilterContent> createState() => _SearchFilterContentState();
}

class _SearchFilterContentState extends State<_SearchFilterContent> {
  int _mobileTab = 0;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return VenireExpressiveThemeBridge(
      child: ListenableBuilder(
        listenable: widget.store,
        builder: (context, _) {
          final store = widget.store;
          final sort = store.stringValue('search.sort', 'popular_desc');
          final usersThreshold = store.stringValue(
            'search.usersThreshold',
            'none',
          );
          final minBookmarks = store.stringValue(
            'search.minBookmarks',
            'none',
          );
          final timeRange = store.stringValue('search.timeRange', 'all');
          final ratio = store.stringValue('search.aspect', 'all');
          final resolution = store.stringValue('search.resolution', 'all');
          final workType = store.stringValue('search.workType', 'illust_ugoira');
          final aiMode = store.stringValue('search.aiMode', 'ALL');
          final r18Mode = store.stringValue('search.r18Mode', 'ALL');
          final hideBookmarked = store.boolValue(
            'search.hideBookmarked',
            false,
          );
          final applyMutes = store.boolValue('search.applyMutes', true);

          final activeCount = [
            sort != 'popular_desc',
            usersThreshold != 'none',
            minBookmarks != 'none',
            timeRange != 'all',
            ratio != 'all',
            resolution != 'all',
            aiMode != 'ALL',
            r18Mode != 'ALL',
            hideBookmarked,
          ].where((v) => v).length;

          Widget bentoCard(Widget content) => Container(
            margin: const EdgeInsets.only(bottom: 10),
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: scheme.surfaceContainer,
              borderRadius: BorderRadius.circular(18),
            ),
            child: content,
          );

          Widget tonalPillRow(
            List<(String, String, IconData?)> items,
            String current,
            String key,
          ) {
            return Row(
              children: [
                for (var i = 0; i < items.length; i++) ...[
                  if (i > 0) const SizedBox(width: 6),
                  Expanded(
                    child: InkWell(
                      borderRadius: BorderRadius.circular(12),
                      onTap: () => store.setValue(key, items[i].$1),
                      child: Container(
                        height: 36,
                        padding: const EdgeInsets.symmetric(horizontal: 6),
                        decoration: BoxDecoration(
                          color: current == items[i].$1
                              ? scheme.primaryContainer
                              : scheme.surfaceContainerHigh,
                          borderRadius: BorderRadius.circular(12),
                        ),
                        alignment: Alignment.center,
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            if (items[i].$3 != null) ...[
                              Icon(
                                items[i].$3,
                                size: 15,
                                color: current == items[i].$1
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurfaceVariant,
                              ),
                              const SizedBox(width: 4),
                            ],
                            Flexible(
                              child: Text(
                                items[i].$2,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: tt.labelMedium?.copyWith(
                                  fontWeight: current == items[i].$1
                                      ? FontWeight.w800
                                      : FontWeight.w600,
                                  color: current == items[i].$1
                                      ? scheme.onPrimaryContainer
                                      : scheme.onSurface,
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ],
              ],
            );
          }

          final leftCol = Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              bentoCard(
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      ptiloL10n(context, '排序方式', 'Sort By'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    tonalPillRow(
                      [
                        ('popular_desc', ptiloL10n(context, '按热度', 'Popular'), null),
                        ('date_desc', ptiloL10n(context, '最新', 'Newest'), null),
                        ('date_asc', ptiloL10n(context, '最早', 'Oldest'), null),
                        ('popular_male', ptiloL10n(context, '男性向', 'Male'), null),
                        ('popular_female', ptiloL10n(context, '女性向', 'Female'), null),
                        ('preview', ptiloL10n(context, '预览', 'Preview'), null),
                      ],
                      sort,
                      'search.sort',
                    ),
                  ],
                ),
              ),
              bentoCard(
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            ptiloL10n(
                              context,
                              'users入り 热度门槛',
                              'users入り Threshold',
                            ),
                            style: tt.labelLarge?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                        Text(
                          ptiloL10n(context, '非会员可用', 'Free Users OK'),
                          style: tt.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    tonalPillRow(
                      [
                        ('none', ptiloL10n(context, '不限', 'Any'), null),
                        ('1000', '1k', null),
                        ('5000', '5k', null),
                        ('10000', '10k', null),
                        ('50000', '50k', null),
                        ('100000', '100k', null),
                      ],
                      usersThreshold,
                      'search.usersThreshold',
                    ),
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 10),
                      child: Divider(
                        height: 1,
                        color: scheme.outlineVariant.withValues(alpha: 0.4),
                      ),
                    ),
                    Text(
                      ptiloL10n(context, '官方收藏区间', 'Bookmark Tier'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    tonalPillRow(
                      [
                        ('1000', '1000+', null),
                        ('500', '500~', null),
                        ('300', '300~', null),
                        ('100', '100~', null),
                        ('50', '50~', null),
                        ('custom', ptiloL10n(context, '自定义', 'Custom'), null),
                      ],
                      minBookmarks,
                      'search.minBookmarks',
                    ),
                  ],
                ),
              ),
              bentoCard(
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      ptiloL10n(context, '投稿时间', 'Post Time'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    tonalPillRow(
                      [
                        ('24h', '24h', null),
                        ('7d', ptiloL10n(context, '1周', '1W'), null),
                        ('1m', ptiloL10n(context, '1月', '1M'), null),
                        ('6m', ptiloL10n(context, '半年', '6M'), null),
                        ('1y', ptiloL10n(context, '1年', '1Y'), null),
                        ('custom', ptiloL10n(context, '指定', 'Range'), null),
                      ],
                      timeRange,
                      'search.timeRange',
                    ),
                  ],
                ),
              ),
            ],
          );

          final rightCol = Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              bentoCard(
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      ptiloL10n(context, '画幅与清晰度', 'Ratio & Resolution'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    tonalPillRow(
                      [
                        (
                          'landscape',
                          ptiloL10n(context, '横图', 'Wide'),
                          Icons.crop_landscape_rounded,
                        ),
                        (
                          'portrait',
                          ptiloL10n(context, '竖图', 'Tall'),
                          Icons.crop_portrait_rounded,
                        ),
                        (
                          'square',
                          ptiloL10n(context, '方形', 'Square'),
                          Icons.crop_square_rounded,
                        ),
                      ],
                      ratio,
                      'search.aspect',
                    ),
                    const SizedBox(height: 8),
                    tonalPillRow(
                      const [
                        ('gt3000', '≥ 3000px', null),
                        ('1k_3k', '1k~3k', null),
                        ('le999', '≤ 999px', null),
                      ],
                      resolution,
                      'search.resolution',
                    ),
                  ],
                ),
              ),
              bentoCard(
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      ptiloL10n(context, '作品类别', 'Artwork Type'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    tonalPillRow(
                      [
                        (
                          'illust_ugoira',
                          ptiloL10n(context, '插画+动图', 'Illust+Gif'),
                          null,
                        ),
                        ('illust', ptiloL10n(context, '仅插画', 'Illust'), null),
                        ('ugoira', ptiloL10n(context, '仅动图', 'Ugoira'), null),
                        ('manga', ptiloL10n(context, '仅漫画', 'Manga'), null),
                      ],
                      workType,
                      'search.workType',
                    ),
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 10),
                      child: Divider(
                        height: 1,
                        color: scheme.outlineVariant.withValues(alpha: 0.4),
                      ),
                    ),
                    Text(
                      ptiloL10n(context, '内容分级与 AI', 'Rating & AI'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Row(
                      children: [
                        for (final entry in [
                          (
                            'EXCLUDE_AI',
                            ptiloL10n(context, '屏蔽 AI', 'Hide AI'),
                            'search.aiMode',
                            aiMode == 'EXCLUDE_AI',
                          ),
                          (
                            'ONLY_AI',
                            ptiloL10n(context, '仅看 AI', 'AI Only'),
                            'search.aiMode',
                            aiMode == 'ONLY_AI',
                          ),
                          (
                            'SAFE',
                            ptiloL10n(context, '全年龄', 'Safe'),
                            'search.r18Mode',
                            r18Mode == 'SAFE',
                          ),
                          (
                            'R18',
                            ptiloL10n(context, '仅 R-18', 'R-18'),
                            'search.r18Mode',
                            r18Mode == 'R18',
                          ),
                        ]) ...[
                          if (entry.$1 != 'EXCLUDE_AI')
                            const SizedBox(width: 6),
                          Expanded(
                            child: InkWell(
                              borderRadius: BorderRadius.circular(12),
                              onTap: () => store.setValue(
                                entry.$3,
                                entry.$4 ? 'ALL' : entry.$1,
                              ),
                              child: Container(
                                height: 36,
                                decoration: BoxDecoration(
                                  color: entry.$4
                                      ? scheme.primaryContainer
                                      : scheme.surfaceContainerHigh,
                                  borderRadius: BorderRadius.circular(12),
                                ),
                                alignment: Alignment.center,
                                child: Text(
                                  entry.$2,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: tt.labelMedium?.copyWith(
                                    fontWeight: entry.$4
                                        ? FontWeight.w800
                                        : FontWeight.w600,
                                    color: entry.$4
                                        ? scheme.onPrimaryContainer
                                        : scheme.onSurface,
                                  ),
                                ),
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                  ],
                ),
              ),
              bentoCard(
                Column(
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                ptiloL10n(
                                  context,
                                  '过滤已收藏作品',
                                  'Hide Bookmarked',
                                ),
                                style: tt.titleSmall?.copyWith(
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                              Text(
                                ptiloL10n(
                                  context,
                                  '隐藏你已加入收藏夹的插画',
                                  'Hide works already in bookmarks',
                                ),
                                style: tt.bodySmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                          ),
                        ),
                        VenireSwitch(
                          value: hideBookmarked,
                          onChanged: (v) =>
                              store.setValue('search.hideBookmarked', v),
                        ),
                      ],
                    ),
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 8),
                      child: Divider(
                        height: 1,
                        color: scheme.outlineVariant.withValues(alpha: 0.4),
                      ),
                    ),
                    Row(
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                ptiloL10n(
                                  context,
                                  '屏蔽疑似违规作品',
                                  'Filter by Mute Rules',
                                ),
                                style: tt.titleSmall?.copyWith(
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                              Text(
                                ptiloL10n(
                                  context,
                                  '由服务端剔除可能妨碍搜索的作品',
                                  'Exclude works matching mute rules',
                                ),
                                style: tt.bodySmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                          ),
                        ),
                        VenireSwitch(
                          value: applyMutes,
                          onChanged: (v) =>
                              store.setValue('search.applyMutes', v),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          );

          final querySuffix = usersThreshold == 'none'
              ? ''
              : ' ${usersThreshold}users入り';

          return Padding(
            padding: const EdgeInsets.fromLTRB(20, 16, 20, 16),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Wrap(
                        spacing: 8,
                        crossAxisAlignment: WrapCrossAlignment.center,
                        children: [
                          Text(
                            ptiloL10n(context, '搜索筛选', 'Search Filters'),
                            style: tt.titleLarge?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 3,
                            ),
                            decoration: BoxDecoration(
                              color: activeCount > 0
                                  ? scheme.primaryContainer
                                  : scheme.surfaceContainerHigh,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              activeCount > 0
                                  ? t.ptilo.activefiltercount_filters_on(
                                      ph1: activeCount,
                                    )
                                  : ptiloL10n(context, '未启用筛选', 'No Filters'),
                              style: tt.labelSmall?.copyWith(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                    if (widget.isDesktopTwoCol)
                      IconButton.filledTonal(
                        onPressed: () => Navigator.of(context).pop(),
                        icon: const Icon(Icons.close_rounded, size: 18),
                      ),
                  ],
                ),
                if (!widget.isDesktopTwoCol) ...[
                  const SizedBox(height: 10),
                  PtiloConnectedPillGroup<int>(
                    keyPrefix: 'sf_mobile_tab',
                    selectedValue: _mobileTab,
                    onSelected: (v) => setState(() => _mobileTab = v),
                    options: [
                      (
                        value: 0,
                        label: ptiloL10n(context, '热度与时间', 'Popularity & Time'),
                        icon: null,
                      ),
                      (
                        value: 1,
                        label: ptiloL10n(context, '画质与净化', 'Quality & Filter'),
                        icon: null,
                      ),
                    ],
                  ),
                ],
                const SizedBox(height: 12),
                Flexible(
                  child: SingleChildScrollView(
                    child: widget.isDesktopTwoCol
                        ? Row(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Expanded(child: leftCol),
                              const SizedBox(width: 14),
                              Expanded(child: rightCol),
                            ],
                          )
                        : (_mobileTab == 0 ? leftCol : rightCol),
                  ),
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 14,
                          vertical: 10,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.surfaceContainerHigh,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          '${ptiloL10n(context, '最终检索词', 'Final Query')} · ${widget.query}$querySuffix',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: tt.labelMedium?.copyWith(
                            color: scheme.onSurface,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 10),
                    OutlinedButton(
                      onPressed: () => Navigator.of(context).pop(),
                      child: Text(t.ptilo.close),
                    ),
                    const SizedBox(width: 8),
                    FilledButton(
                      onPressed: () {
                        Navigator.of(context).pop();
                        widget.onApply?.call();
                      },
                      child: Text(
                        ptiloL10n(context, '应用并搜索', 'Apply & Search'),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          );
        },
      ),
    );
  }
}

/// 1:1 对齐 `SharedLocalCollectionPoolSheet.kt` & `PresetRankingSettingsDialog.kt`。
Future<void> showSharedLocalCollectionPoolSheet(
  BuildContext context,
  PtiloWorkspaceController controller,
) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    title: t.ptilo.on_demand_tag_pool_library_controller_localpools_length(
      ph1: controller.localPools.length,
    ),
    builder: (sheetContext, scrollController) => ListView(
      key: const ValueKey('shared_local_collection_pool_sheet'),
      controller: scrollController,
      shrinkWrap: true,
      padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
      children: [
        if (controller.localPools.isEmpty)
          VenireEmptyState(
            icon: Icons.storage_rounded,
            title: t
                .ptilo
                .no_local_tag_pools_yet_enter_a_seed_tag_on_the_search_page_to_create_one,
            compact: true,
          )
        else
          for (final pool in controller.localPools.take(8))
            ListTile(
              dense: true,
              leading: const Icon(Icons.storage_rounded),
              title: Text(pool.name),
              subtitle: Text('${pool.sourceId} · ${pool.seedQuery}'),
            ),
      ],
    ),
  );
}

/// 1:1 对齐 `BindingRecordWidgets.kt`：操作绑定与单笔手势按键录制卡片。
class PtiloBindingRecordWidget extends StatefulWidget {
  const PtiloBindingRecordWidget({
    super.key,
    required this.actionLabel,
    required this.currentBinding,
    required this.onSaveBinding,
  });

  final String actionLabel;
  final String currentBinding;
  final ValueChanged<String> onSaveBinding;

  @override
  State<PtiloBindingRecordWidget> createState() =>
      _PtiloBindingRecordWidgetState();
}

class _PtiloBindingRecordWidgetState extends State<PtiloBindingRecordWidget> {
  bool _recording = false;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      key: ValueKey('binding_record_${widget.actionLabel}'),
      dense: true,
      title: Text(widget.actionLabel),
      subtitle: Text(
        _recording
            ? t.ptilo.draw_a_trajectory_or_press_a_shortcut_key
            : t.ptilo.current_widget_currentbinding(ph1: widget.currentBinding),
      ),
      trailing: FilledButton.tonal(
        onPressed: () {
          setState(() => _recording = !_recording);
          if (!_recording) {
            widget.onSaveBinding(widget.currentBinding);
          }
        },
        child: Text(_recording ? t.ptilo.finish_recording : t.ptilo.re_record),
      ),
    );
  }
}
