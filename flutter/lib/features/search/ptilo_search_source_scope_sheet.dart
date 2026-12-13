import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// `PtiloSearchSourceScopeStrip` 展开后的「图源与搜索工具」面板：
/// 搜索图源胶囊、媒体类型胶囊，以及本地采集池 / 图源显隐 / 标签工作台 /
/// 关注与订阅入口（Material 3 Expressive 分段列表规范）。
class PtiloSearchSourceScopeSheet extends StatelessWidget {
  const PtiloSearchSourceScopeSheet({
    super.key,
    required this.controller,
    required this.sheetContext,
    required this.scrollController,
    required this.hasExternal,
    required this.showMediaFilter,
    this.onOpenLocalPools,
    this.onOpenVisibilitySettings,
    required this.onOpenTagWorkspace,
    required this.onOpenSubscriptions,
  });

  final PtiloWorkspaceController controller;
  final BuildContext sheetContext;
  final ScrollController? scrollController;
  final bool hasExternal;
  final bool showMediaFilter;
  final VoidCallback? onOpenLocalPools;
  final VoidCallback? onOpenVisibilitySettings;
  final VoidCallback onOpenTagWorkspace;
  final VoidCallback onOpenSubscriptions;

  void _popThen(VoidCallback action) {
    Navigator.of(sheetContext).pop();
    action();
  }

  @override
  Widget build(BuildContext context) {
    return StatefulBuilder(
      builder: (ctx, setSheetState) {
        final scheme = Theme.of(ctx).colorScheme;
        final toolEntries =
            <
              ({
                Glyph icon,
                String title,
                String subtitle,
                VoidCallback onTap,
              })
            >[
              if (onOpenLocalPools != null)
                (
                  icon: AppGlyphs.box,
                  title: '本地采集池',
                  subtitle: '管理与浏览本地缓存的采集批次',
                  onTap: () => _popThen(onOpenLocalPools!),
                ),
              if (onOpenVisibilitySettings != null)
                (
                  icon: AppGlyphs.eye,
                  title: '图源显隐',
                  subtitle: '配置当前启用的外部图源与展示范围',
                  onTap: () => _popThen(onOpenVisibilitySettings!),
                ),
              (
                icon: AppGlyphs.sell,
                title: '标签工作台',
                subtitle: '整理常用检索词、黑名单与标签预设',
                onTap: () => _popThen(onOpenTagWorkspace),
              ),
              (
                icon: AppGlyphs.bell,
                title: '关注与订阅',
                subtitle: '查看跨源订阅与画师更新动态',
                onTap: () => _popThen(onOpenSubscriptions),
              ),
            ];

        return ListView(
          controller: scrollController,
          shrinkWrap: true,
          padding: const EdgeInsets.fromLTRB(16, 4, 16, 20),
          children: [
            const VenireSheetSectionHeader(title: '搜索图源'),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                VenireAnimatedPill(
                  label: 'Pixiv',
                  selected: controller.activeSearchSourceId == 'pixiv',
                  onTap: () {
                    controller.selectSearchSource('pixiv');
                    setSheetState(() {});
                  },
                ),
                if (hasExternal) ...[
                  VenireAnimatedPill(
                    label: '跨源统一',
                    selected: controller.activeSearchSourceId == 'all_prisma',
                    onTap: () {
                      controller.selectSearchSource('all_prisma');
                      setSheetState(() {});
                    },
                  ),
                  for (final src in controller.enabledExternalSources)
                    VenireAnimatedPill(
                      label: src.descriptor.displayName,
                      selected:
                          controller.activeSearchSourceId == src.descriptor.id,
                      onTap: () {
                        controller.selectSearchSource(src.descriptor.id);
                        setSheetState(() {});
                      },
                    ),
                ],
              ],
            ),
            if (showMediaFilter) ...[
              const SizedBox(height: 18),
              const VenireSheetSectionHeader(title: '媒体类型'),
              const SizedBox(height: 8),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final lens in PtiloMediaLens.values)
                    VenireAnimatedPill(
                      label: switch (lens) {
                        PtiloMediaLens.all => t.ptilo.all,
                        PtiloMediaLens.illust => t.ptilo.search_media_illust,
                        PtiloMediaLens.manga => t.ptilo.manga,
                        PtiloMediaLens.ugoira => t.ptilo.search_media_ugoira,
                        PtiloMediaLens.novel => t.ptilo.novel,
                      },
                      selected: controller.searchMediaType == lens,
                      onTap: () {
                        controller.setSearchMediaType(lens);
                        setSheetState(() {});
                      },
                    ),
                ],
              ),
            ],
            const SizedBox(height: 18),
            const VenireSheetSectionHeader(title: '搜索工具'),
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
                    child: GlyphIcon(
                      entry.icon,
                      size: 18,
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  headline: entry.title,
                  supportingText: entry.subtitle,
                  trailing: GlyphIcon(
                    AppGlyphs.chevronForward,
                    size: 16,
                    color: scheme.onSurfaceVariant,
                  ),
                );
              },
            ),
          ],
        );
      },
    );
  }
}
