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

/// 1:1 对齐原版 `SaveOrUpdatePresetDialog`：保存或覆盖更新搜索预设弹窗。
Future<void> showSaveOrUpdatePresetDialog(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String currentQuery,
}) {
  var provider = ptiloCanonicalSiteKey(controller.activeSearchSourceId);
  if (provider == ptiloCombinedSite) provider = 'pixiv';
  final nameCtrl = TextEditingController();
  late List<PtiloSearchPreset> existing;
  var updateExisting = false;
  String? draftName;
  String? selectedTargetId;
  var autoCheck = true;

  void selectSite(String site) {
    if (!updateExisting && nameCtrl.text.isNotEmpty) {
      draftName = nameCtrl.text;
    }
    provider = site;
    existing = controller.presetsForSite(site);
    final active = existing
        .where((p) => p.id == controller.activeSearchPresetId)
        .firstOrNull;
    bool matches(PtiloSearchPreset preset) =>
        preset.query.trim() == currentQuery.trim() &&
        preset.hideAi == controller.searchHideAi &&
        preset.hideR18 == controller.searchHideR18 &&
        preset.sort == controller.searchSort;
    final match = active != null && matches(active)
        ? active
        : existing.where(matches).firstOrNull;
    updateExisting = match != null;
    selectedTargetId = match?.id ?? active?.id ?? existing.firstOrNull?.id;
    nameCtrl.text = match?.name ?? draftName ?? currentQuery.trim();
    autoCheck = match?.autoCheckEnabled ?? true;
  }

  selectSite(provider);

  return showVenireOverlay<void>(
    context: context,
    builder: (context) => StatefulBuilder(
      builder: (context, setState) {
        final scheme = Theme.of(context).colorScheme;
        return VenireDialogShell(
          icon: Icons.bookmark_add_outlined,
          title: updateExisting ? '更新搜索预设' : '保存搜索预设',
          maxWidth: 460,
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(),
              child: const Text('取消'),
            ),
            FilledButton(
              onPressed: currentQuery.trim().isEmpty
                  ? null
                  : () {
                      controller.saveSearchPreset(
                        name: nameCtrl.text,
                        providerId: provider,
                        query: currentQuery,
                        autoCheck: autoCheck,
                        updatePresetId: updateExisting
                            ? selectedTargetId
                            : null,
                      );
                      Navigator.of(context).pop();
                    },
              child: Text(updateExisting ? '更新预设' : '保存预设'),
            ),
          ],
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(child: Text(siteStrings(context).presetSite)),
                  Flexible(
                    child: PtiloSiteMenu(
                      key: const ValueKey('preset_save_site'),
                      controller: controller,
                      value: provider,
                      extraSites: controller.searchPresets.map(
                        (p) => p.providerId,
                      ),
                      onChanged: (id) => setState(() => selectSite(id)),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              if (existing.isNotEmpty) ...[
                ConnectedButtonGroup.singleSelect<bool>(
                  equalWidth: true,
                  size: ConnectedButtonSize.s,
                  height: kPtiloConnectedTabHeight,
                  selected: updateExisting,
                  options: const [
                    ConnectedButtonOption<bool>(
                      value: false,
                      label: Text('新建预设'),
                    ),
                    ConnectedButtonOption<bool>(
                      value: true,
                      label: Text('更新已有'),
                    ),
                  ],
                  onChanged: (v) => setState(() {
                    if (!updateExisting) draftName = nameCtrl.text;
                    updateExisting = v;
                    final target = existing
                        .where((p) => p.id == selectedTargetId)
                        .firstOrNull;
                    nameCtrl.text = v
                        ? target?.name ?? currentQuery.trim()
                        : draftName ?? currentQuery.trim();
                    autoCheck = v ? target?.autoCheckEnabled ?? true : true;
                  }),
                ),
                const SizedBox(height: 12),
              ],
              if (updateExisting && existing.isNotEmpty) ...[
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final p in existing)
                      VenireSelectablePill(
                        label: p.name,
                        selected: p.id == selectedTargetId,
                        onTap: () => setState(() {
                          selectedTargetId = p.id;
                          nameCtrl.text = p.name;
                          autoCheck = p.autoCheckEnabled;
                        }),
                      ),
                  ],
                ),
                const SizedBox(height: 10),
              ],
              TextField(
                controller: nameCtrl,
                decoration: const InputDecoration(
                  labelText: '预设名称',
                  isDense: true,
                ),
              ),
              const SizedBox(height: 10),
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '自动检查结果数量更新',
                          style: Theme.of(context).textTheme.bodyMedium,
                        ),
                        Text(
                          '进入搜索页时自动静默检查是否有新作品入库',
                          style: Theme.of(context).textTheme.bodySmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                  VenireSwitch(
                    value: autoCheck,
                    onChanged: (v) => setState(() => autoCheck = v),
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
