part of 'ptilo_search_bar_and_controls.dart';

/// 1:1 复刻原版 `SharedSearchSourceScopeStrip`：
/// - 第 1 行：图源下拉选择器 + 本地采集池 / 图源显隐 / 标签工作台 / 关注与订阅 AssistChip；
/// - 若已继承 Prisma 外部站点，同时展示可点击站点胶囊与跨源标识；
/// - 第 2 行：媒体类型胶囊筛选（全部 / 插画 / 漫画 / 动图 / 小说）。
class PtiloSearchSourceScopeStrip extends StatelessWidget {
  const PtiloSearchSourceScopeStrip({
    super.key,
    required this.controller,
    this.onOpenLocalPools,
    this.onOpenVisibilitySettings,
    required this.onOpenTagWorkspace,
    required this.onOpenSubscriptions,
    this.showExternalOverview = true,
    this.showMediaFilter = true,
  });

  final PtiloWorkspaceController controller;
  final VoidCallback? onOpenLocalPools;
  final VoidCallback? onOpenVisibilitySettings;
  final VoidCallback onOpenTagWorkspace;
  final VoidCallback onOpenSubscriptions;
  final bool showExternalOverview;
  final bool showMediaFilter;

  String _activeSourceLabel() {
    if (controller.activeSearchSourceId == 'pixiv') return 'Pixiv';
    if (controller.activeSearchSourceId == 'all_prisma') return '跨源统一';
    for (final s in controller.enabledExternalSources) {
      if (s.descriptor.id == controller.activeSearchSourceId) {
        return s.descriptor.displayName;
      }
    }
    return controller.sourceCapabilities.displayNameOf(
      controller.activeSearchSourceId,
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final hasExternal = controller.inheritedExternalSources.isNotEmpty;
    final useInk = context.isVenireEnergyTheme;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: [
              VenireExpandableSheetButton(
                buttonKey: const ValueKey('ptilo_source_scope_expand_btn'),
                icon: Icons.tune_rounded,
                activeIcon: Icons.tune_rounded,
                label: '图源',
                tooltip: '展开图源、媒体类型与搜索工具',
                active:
                    !controller.sourceCapabilities.isPixivBacked(
                      controller.activeSearchSourceId,
                    ) ||
                    controller.searchMediaType != PtiloMediaLens.all,
                height: 36,
                horizontalPadding: 12,
                iconSize: 16,
                sheetTitle: '图源与搜索工具',
                sheetBuilder: (sheetContext, scrollController) =>
                    PtiloSearchSourceScopeSheet(
                      controller: controller,
                      sheetContext: sheetContext,
                      scrollController: scrollController,
                      hasExternal: hasExternal,
                      showMediaFilter: showMediaFilter,
                      onOpenLocalPools: onOpenLocalPools,
                      onOpenVisibilitySettings: onOpenVisibilitySettings,
                      onOpenTagWorkspace: onOpenTagWorkspace,
                      onOpenSubscriptions: onOpenSubscriptions,
                    ),
              ),
              const SizedBox(width: 8),
              VenireMoreMenuButton(
                key: const ValueKey('ptilo_source_selector_dropdown'),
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
                      onPressed: () =>
                          controller.selectSearchSource('all_prisma'),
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
                child: Material(
                  color: scheme.secondaryContainer,
                  shape: const StadiumBorder(),
                  clipBehavior: Clip.antiAlias,
                  child: SizedBox(
                    height: 36,
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 14),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Text(
                            _activeSourceLabel(),
                            style: textTheme.labelLarge?.copyWith(
                              color: scheme.onSecondaryContainer,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          const SizedBox(width: 2),
                          GlyphIcon(
                            AppGlyphs.chevronDown,
                            size: 16,
                            color: scheme.onSecondaryContainer,
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
              if (hasExternal &&
                  controller.activeSearchSourceId == 'all_prisma') ...[
                const SizedBox(width: 8),
                VenireSelectablePill(
                  key: const ValueKey('ptilo_search_md5_dedupe_chip'),
                  label: t.ptilo.md5_dedupe,
                  selected: controller.prismaDeduplicateByMd5,
                  onTap: () => controller.togglePrismaMd5Deduplication(
                    !controller.prismaDeduplicateByMd5,
                  ),
                ),
              ],
              if (showMediaFilter) ...[
                const SizedBox(width: 12),
                for (final lens in PtiloMediaLens.values) ...[
                  VenireSelectablePill(
                    key: ValueKey('ptilo_search_media_${lens.apiValue}'),
                    label: switch (lens) {
                      PtiloMediaLens.all => t.ptilo.all,
                      PtiloMediaLens.illust => t.ptilo.search_media_illust,
                      PtiloMediaLens.manga => t.ptilo.manga,
                      PtiloMediaLens.ugoira => t.ptilo.search_media_ugoira,
                      PtiloMediaLens.novel => t.ptilo.novel,
                    },
                    selected: controller.searchMediaType == lens,
                    selectedColor: useInk ? scheme.primary : null,
                    selectedForegroundColor: useInk ? scheme.onPrimary : null,
                    minHeight: 32,
                    onTap: () => controller.setSearchMediaType(lens),
                  ),
                  const SizedBox(width: 6),
                ],
              ],
            ],
          ),
        ),
      ],
    );
  }
}

/// 1:1 复刻原版 `SharedSearchWarningsBanner`：跨源/Booru 能力限制与降级提示条。
class PtiloSearchWarningsBanner extends StatelessWidget {
  const PtiloSearchWarningsBanner({super.key, required this.warnings});

  final List<String> warnings;

  @override
  Widget build(BuildContext context) {
    if (warnings.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      key: const ValueKey('ptilo_search_warnings_banner'),
      color: scheme.secondaryContainer.withValues(alpha: 0.72),
      borderRadius: BorderRadius.circular(12),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            for (var i = 0; i < warnings.take(3).length; i++) ...[
              if (i > 0) const SizedBox(height: 2),
              Text(
                warnings[i],
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: textTheme.bodySmall?.copyWith(
                  color: scheme.onSecondaryContainer,
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

Future<void> showSaveOrUpdatePresetDialog(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String currentQuery,
}) => showPtiloPresetComposer(context, controller, currentQuery);
