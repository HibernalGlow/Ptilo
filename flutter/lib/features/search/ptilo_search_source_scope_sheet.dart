import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// `PtiloSearchSourceScopeStrip` 展开后的「图源与搜索工具」面板：
/// 搜索图源胶囊、媒体类型胶囊，以及本地采集池 / 图源显隐 / 标签工作台 /
/// 关注与订阅入口。从 `ptilo_search_bar_and_controls.dart` 拆出以满足单文件行数上限。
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
        final labelStyle = Theme.of(ctx).textTheme.labelMedium?.copyWith(
          color: Theme.of(ctx).colorScheme.onSurfaceVariant,
          fontWeight: FontWeight.w700,
        );
        return ListView(
          controller: scrollController,
          shrinkWrap: true,
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
          children: [
            Text('搜索图源', style: labelStyle),
            const SizedBox(height: 8),
            Wrap(
              spacing: 6,
              runSpacing: 6,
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
              const SizedBox(height: 14),
              Text('媒体类型', style: labelStyle),
              const SizedBox(height: 8),
              Wrap(
                spacing: 6,
                runSpacing: 6,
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
            const SizedBox(height: 16),
            Text('搜索工具', style: labelStyle),
            const SizedBox(height: 8),
            Container(
              decoration: BoxDecoration(
                color: Theme.of(
                  ctx,
                ).colorScheme.surfaceContainerHighest.withValues(alpha: 0.45),
                borderRadius: BorderRadius.circular(20),
              ),
              clipBehavior: Clip.antiAlias,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (onOpenLocalPools != null)
                    ListTile(
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(14),
                      ),
                      leading: const GlyphIcon(AppGlyphs.box, size: 18),
                      title: const Text('本地采集池'),
                      trailing: const GlyphIcon(
                        AppGlyphs.chevronForward,
                        size: 16,
                      ),
                      onTap: () => _popThen(onOpenLocalPools!),
                    ),
                  if (onOpenVisibilitySettings != null)
                    ListTile(
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(14),
                      ),
                      leading: const GlyphIcon(AppGlyphs.eye, size: 18),
                      title: const Text('图源显隐'),
                      trailing: const GlyphIcon(
                        AppGlyphs.chevronForward,
                        size: 16,
                      ),
                      onTap: () => _popThen(onOpenVisibilitySettings!),
                    ),
                  ListTile(
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                    ),
                    leading: const GlyphIcon(AppGlyphs.sell, size: 18),
                    title: const Text('标签工作台'),
                    trailing: const GlyphIcon(
                      AppGlyphs.chevronForward,
                      size: 16,
                    ),
                    onTap: () => _popThen(onOpenTagWorkspace),
                  ),
                  ListTile(
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                    ),
                    leading: const GlyphIcon(AppGlyphs.bell, size: 18),
                    title: const Text('关注与订阅'),
                    trailing: const GlyphIcon(
                      AppGlyphs.chevronForward,
                      size: 16,
                    ),
                    onTap: () => _popThen(onOpenSubscriptions),
                  ),
                ],
              ),
            ),
          ],
        );
      },
    );
  }
}
