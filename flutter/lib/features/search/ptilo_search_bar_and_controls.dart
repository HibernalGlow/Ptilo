import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版 `PtiloSearchBar.kt` + `PtiloSearchTypeUi.kt`：
/// - 紧凑单行 Pill（46dp / 48dp）专注输入；
/// - 左侧 6 模式切换胶囊（智能 / 关键词 / 插画ID / 画师ID / 小说ID / 网址跳转）；
/// - 下方独立联想列表 + 智能直达建议胶囊 + 「存为预设」与已选标签 FlowRow。
class PtiloSearchBar extends StatelessWidget {
  const PtiloSearchBar({
    super.key,
    required this.controller,
    required this.queryTextController,
    required this.searchType,
    required this.searchMode,
    required this.isCompact,
    required this.isLoading,
    required this.chips,
    required this.smartSuggestions,
    required this.onSearchTypeChange,
    required this.onDraftChanged,
    required this.onClear,
    required this.onSubmit,
    required this.onRemoveChip,
    required this.onSelectAutocomplete,
    required this.onAppendAutocomplete,
    required this.onSelectSmartSuggestion,
    this.onSavePreset,
    this.showChipTray = true,
    this.trailingAccessory,
    this.leadingTrayChips = const <Widget>[],
  });

  final PtiloWorkspaceController controller;
  final TextEditingController queryTextController;
  final PtiloSearchType searchType;
  final int searchMode;
  final bool isCompact;
  final bool isLoading;
  final List<String> chips;
  final List<PtiloSearchSmartSuggestion> smartSuggestions;
  final ValueChanged<PtiloSearchType> onSearchTypeChange;
  final ValueChanged<String> onDraftChanged;
  final VoidCallback onClear;
  final VoidCallback onSubmit;
  final ValueChanged<String> onRemoveChip;
  final ValueChanged<String> onSelectAutocomplete;
  final ValueChanged<String> onAppendAutocomplete;
  final ValueChanged<PtiloSearchSmartSuggestion> onSelectSmartSuggestion;
  final VoidCallback? onSavePreset;
  final bool showChipTray;
  final Widget? trailingAccessory;

  /// 与「存为预设 / 标签」同排渲染的前置胶囊（如激活筛选摘要），避免单独占行。
  final List<Widget> leadingTrayChips;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final textTheme = Theme.of(context).textTheme;
    final hasText =
        queryTextController.text.isNotEmpty ||
        controller.searchQuery.isNotEmpty;
    final visibleChips = searchType.supportsTagChips ? chips : const <String>[];
    final shouldShowChipTray =
        showChipTray &&
        (visibleChips.isNotEmpty ||
            onSavePreset != null ||
            leadingTrayChips.isNotEmpty);
    final energyHaloActive =
        energy != null &&
        (searchType == PtiloSearchType.smart || isLoading || hasText);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(
              child: VenireEnergyHaloDecorator(
                active: energyHaloActive,
                isLoading: isLoading,
                child: Material(
                  color: energy != null
                      ? (energy.brightness == Brightness.light
                            ? Colors.white
                            : const Color(0xFF121419))
                      : scheme.surfaceContainerHigh,
                  elevation:
                      energy != null && energy.brightness == Brightness.light
                      ? 0.5
                      : 1,
                  shadowColor:
                      energy != null && energy.brightness == Brightness.light
                      ? const Color(0x14000000)
                      : Colors.transparent,
                  shape: StadiumBorder(
                    side: energy != null
                        ? BorderSide(
                            color: energy.brightness == Brightness.light
                                ? const Color(0x14000000)
                                : const Color(0x1FFFFFFF),
                            width: 1.0,
                          )
                        : BorderSide.none,
                  ),
                  clipBehavior: Clip.antiAlias,
                  child: SizedBox(
                    key: const ValueKey('ptilo_search_bar_face'),
                    height: isCompact ? 46 : 48,
                    child: Padding(
                      padding: const EdgeInsets.only(left: 8, right: 6),
                      child: Row(
                        children: [
                          PtiloSearchTypeSwitcher(
                            selectedType: searchType,
                            onSelectType: onSearchTypeChange,
                          ),
                          const SizedBox(width: 6),
                          Expanded(
                            child: TextField(
                              key: const ValueKey('ptilo_search_input'),
                              controller: queryTextController,
                              style: textTheme.bodyMedium,
                              maxLines: 1,
                              textInputAction: TextInputAction.search,
                              decoration: InputDecoration(
                                isDense: true,
                                border: InputBorder.none,
                                enabledBorder: InputBorder.none,
                                focusedBorder: InputBorder.none,
                                filled: false,
                                contentPadding: const EdgeInsets.symmetric(
                                  horizontal: 4,
                                  vertical: 10,
                                ),
                                hintText: searchType.placeholderForMode(
                                  searchMode,
                                ),
                                hintStyle: textTheme.bodyMedium?.copyWith(
                                  color: scheme.onSurfaceVariant.withValues(
                                    alpha: 0.78,
                                  ),
                                ),
                              ),
                              onChanged: onDraftChanged,
                              onSubmitted: (_) => onSubmit(),
                            ),
                          ),
                          if (hasText)
                            IconButton(
                              key: const ValueKey('ptilo_search_clear_btn'),
                              tooltip: t.ptilo.clear_search_text,
                              style: IconButton.styleFrom(
                                fixedSize: const Size.square(28),
                                minimumSize: Size.zero,
                                padding: EdgeInsets.zero,
                                visualDensity: VisualDensity.standard,
                                tapTargetSize: MaterialTapTargetSize.padded,
                              ),
                              icon: const Icon(Icons.close_rounded, size: 15),
                              onPressed: onClear,
                            ),
                          const SizedBox(width: 4),
                          if (energy != null)
                            DecoratedBox(
                              decoration: BoxDecoration(
                                borderRadius: BorderRadius.circular(999),
                                gradient: LinearGradient(
                                  begin: Alignment.topLeft,
                                  end: Alignment.bottomRight,
                                  colors: [
                                    energy.primaryAccent,
                                    energy.primaryHighlight,
                                  ],
                                ),
                                boxShadow: [
                                  BoxShadow(
                                    color: energy.primaryAccent.withValues(
                                      alpha: 0.36,
                                    ),
                                    blurRadius: 10,
                                    offset: const Offset(0, 2),
                                  ),
                                ],
                              ),
                              child: FilledButton(
                                key: const ValueKey('ptilo_search_submit_btn'),
                                onPressed: isLoading ? null : onSubmit,
                                style: FilledButton.styleFrom(
                                  backgroundColor: Colors.transparent,
                                  shadowColor: Colors.transparent,
                                  foregroundColor: Colors.white,
                                  elevation: 0,
                                  shape: const StadiumBorder(),
                                  padding: EdgeInsets.symmetric(
                                    horizontal: isCompact ? 15 : 17,
                                  ),
                                  minimumSize: Size.zero,
                                  fixedSize: const Size.fromHeight(34),
                                  visualDensity: VisualDensity.standard,
                                  tapTargetSize: MaterialTapTargetSize.padded,
                                  textStyle: textTheme.labelLarge?.copyWith(
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                                child: Text(
                                  searchType == PtiloSearchType.urlJump
                                      ? t.ptilo.search_go_to
                                      : t.ptilo.search,
                                ),
                              ),
                            )
                          else
                            FilledButton(
                              key: const ValueKey('ptilo_search_submit_btn'),
                              onPressed: isLoading ? null : onSubmit,
                              style: FilledButton.styleFrom(
                                shape: const StadiumBorder(),
                                padding: EdgeInsets.symmetric(
                                  horizontal: isCompact ? 14 : 16,
                                ),
                                minimumSize: Size.zero,
                                fixedSize: const Size.fromHeight(34),
                                visualDensity: VisualDensity.standard,
                                tapTargetSize: MaterialTapTargetSize.padded,
                                textStyle: textTheme.labelLarge?.copyWith(
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                              child: Text(
                                searchType == PtiloSearchType.urlJump
                                    ? t.ptilo.search_go_to
                                    : t.ptilo.search,
                              ),
                            ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
            if (trailingAccessory != null) ...[
              const SizedBox(width: 8),
              trailingAccessory!,
            ],
          ],
        ),
        if (controller.autocompleteSuggestions.isNotEmpty) ...[
          const SizedBox(height: 6),
          Material(
            color: scheme.surfaceContainerHigh,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(
                color: scheme.outlineVariant.withValues(alpha: 0.32),
              ),
            ),
            clipBehavior: Clip.antiAlias,
            child: ConstrainedBox(
              constraints: BoxConstraints(maxHeight: isCompact ? 200 : 240),
              child: ListView.separated(
                shrinkWrap: true,
                padding: const EdgeInsets.symmetric(vertical: 4),
                itemCount: controller.autocompleteSuggestions.length.clamp(
                  0,
                  8,
                ),
                separatorBuilder: (_, _) => Divider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.18),
                ),
                itemBuilder: (context, idx) {
                  final suggestion = controller.autocompleteSuggestions[idx];
                  return ListTile(
                    dense: true,
                    visualDensity: VisualDensity.compact,
                    leading: Icon(
                      Icons.tag_rounded,
                      size: 16,
                      color: scheme.primary,
                    ),
                    title: Text(
                      suggestion,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.bodyMedium,
                    ),
                    trailing: IconButton(
                      tooltip: '追加标签',
                      visualDensity: VisualDensity.compact,
                      icon: const Icon(Icons.add_rounded, size: 16),
                      onPressed: () => onAppendAutocomplete(suggestion),
                    ),
                    onTap: () => onSelectAutocomplete(suggestion),
                  );
                },
              ),
            ),
          ),
        ],
        if (smartSuggestions.isNotEmpty) ...[
          const SizedBox(height: 8),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              children: [
                for (var i = 0; i < smartSuggestions.length; i++) ...[
                  if (i > 0) const SizedBox(width: 8),
                  _SmartSuggestionCapsule(
                    suggestion: smartSuggestions[i],
                    onTap: () => onSelectSmartSuggestion(smartSuggestions[i]),
                  ),
                ],
              ],
            ),
          ),
        ],
        if (shouldShowChipTray) ...[
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              ...leadingTrayChips,
              if (onSavePreset != null)
                VenireSelectablePill(
                  key: const ValueKey('ptilo_search_save_preset_chip'),
                  selected: true,
                  icon: Icons.bookmark_add_outlined,
                  label: '存为预设',
                  selectedColor: scheme.primaryContainer,
                  selectedForegroundColor: scheme.onPrimaryContainer,
                  onTap: onSavePreset!,
                ),
              for (final chip in visibleChips)
                VenireSelectablePill(
                  selected: false,
                  label: chip,
                  unselectedColor: scheme.secondaryContainer,
                  unselectedForegroundColor: scheme.onSecondaryContainer,
                  trailing: Icon(
                    Icons.close_rounded,
                    size: 16,
                    color: scheme.onSecondaryContainer,
                  ),
                  onTap: () => onRemoveChip(chip),
                ),
            ],
          ),
        ],
      ],
    );
  }
}

/// 1:1 对齐 `PtiloSearchTypeSwitcher`：搜索条最左侧 6 模式胶囊下拉菜单。
class PtiloSearchTypeSwitcher extends StatelessWidget {
  const PtiloSearchTypeSwitcher({
    super.key,
    required this.selectedType,
    required this.onSelectType,
  });

  final PtiloSearchType selectedType;
  final ValueChanged<PtiloSearchType> onSelectType;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return VenireMoreMenuButton(
      key: const ValueKey('ptilo_search_type_switcher'),
      tooltip: '当前搜索模式: ${selectedType.title}，点击切换模式',
      placement: PopupPlacement.overAnchorStart,
      itemsBuilder: (context) => [
        for (final type in PtiloSearchType.values)
          VenireMoreMenuItem(
            icon: type.icon,
            label: type.title,
            subtitle: type.description,
            checked: type == selectedType,
            onPressed: () => onSelectType(type),
          ),
      ],
      child: Material(
        color: scheme.surfaceBright,
        shape: const StadiumBorder(),
        clipBehavior: Clip.antiAlias,
        child: SizedBox(
          height: 32,
          child: Padding(
            padding: const EdgeInsets.only(left: 8, right: 6),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(selectedType.icon, size: 16, color: scheme.primary),
                const SizedBox(width: 4),
                Text(
                  selectedType.shortLabel,
                  style: textTheme.labelMedium?.copyWith(
                    fontWeight: FontWeight.w600,
                    color: scheme.onSurface,
                  ),
                ),
                const SizedBox(width: 2),
                Icon(
                  Icons.keyboard_arrow_down_rounded,
                  size: 14,
                  color: scheme.onSurfaceVariant,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _SmartSuggestionCapsule extends StatelessWidget {
  const _SmartSuggestionCapsule({
    required this.suggestion,
    required this.onTap,
  });

  final PtiloSearchSmartSuggestion suggestion;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      color: scheme.secondaryContainer,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: SizedBox(
          height: 32,
          child: Padding(
            padding: const EdgeInsets.only(left: 10, right: 12),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(
                  suggestion.icon,
                  size: 15,
                  color: scheme.onSecondaryContainer,
                ),
                const SizedBox(width: 6),
                Text(
                  suggestion.label,
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(
                    color: scheme.onSecondaryContainer,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// 1:1 对齐原版 `PtiloAdaptiveSegmentedTabs`（插画 / 画师 / 小说 连接式胶囊组）。
class PtiloSearchModeTabs extends StatelessWidget {
  const PtiloSearchModeTabs({
    super.key,
    required this.selectedMode,
    required this.onSelectMode,
  });

  final int selectedMode;
  final ValueChanged<int> onSelectMode;

  @override
  Widget build(BuildContext context) {
    if (Theme.of(context).extension<VenireEnergyTheme>() != null) {
      // 宽屏结果行里本组件直接位于 Row 中（无界宽度），expand 会让内部 flex 子项
      // 在无界约束下布局失败，连锁触发 semantics.parentDataDirty 并导致搜索结果页黑屏。
      return LayoutBuilder(
        builder: (context, constraints) => VenireSegmentedTabs<int>(
          expand: constraints.hasBoundedWidth,
          selected: selectedMode,
          onSelected: onSelectMode,
          items: const [
            VenireSegmentItem(
              value: 0,
              label: '插画',
              icon: Icons.palette_rounded,
            ),
            VenireSegmentItem(
              value: 1,
              label: '画师',
              icon: Icons.person_rounded,
            ),
            VenireSegmentItem(
              value: 2,
              label: '小说',
              icon: Icons.menu_book_rounded,
            ),
          ],
        ),
      );
    }
    // 窄槽位（如与筛选按钮同行、约 200dp）下自然宽度可能略超，
    // 横向可滚动以避免 RenderFlex 溢出，与 PtiloBooruFeedModeStrip 一致。
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: ConnectedButtonGroup.singleSelect<int>(
        size: ConnectedButtonSize.xs,
        height: kPtiloConnectedTabHeight,
        selected: selectedMode,
        options: const [
          ConnectedButtonOption<int>(
            value: 0,
            icon: Icon(Icons.palette_rounded, size: 16),
            label: Text('插画'),
          ),
          ConnectedButtonOption<int>(
            value: 1,
            icon: Icon(Icons.person_rounded, size: 16),
            label: Text('画师'),
          ),
          ConnectedButtonOption<int>(
            value: 2,
            icon: Icon(Icons.menu_book_rounded, size: 16),
            label: Text('小说'),
          ),
        ],
        onChanged: onSelectMode,
      ),
    );
  }
}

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
    return 'Pixiv';
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final hasExternal = controller.inheritedExternalSources.isNotEmpty;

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
                label: '全部',
                tooltip: '展开图源、媒体类型与搜索工具',
                active:
                    controller.activeSearchSourceId != 'pixiv' ||
                    controller.searchMediaType != PtiloMediaLens.all,
                height: 36,
                horizontalPadding: 12,
                iconSize: 16,
                sheetTitle: '图源与搜索工具',
                sheetBuilder: (sheetContext, scrollController) =>
                    StatefulBuilder(
                  builder: (ctx, setSheetState) => ListView(
                    controller: scrollController,
                    shrinkWrap: true,
                    padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
                    children: [
                      Text(
                        '搜索图源',
                        style: Theme.of(ctx).textTheme.labelMedium?.copyWith(
                          color: Theme.of(ctx).colorScheme.onSurfaceVariant,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: [
                          ChoiceChip(
                            label: const Text('Pixiv'),
                            selected: controller.activeSearchSourceId == 'pixiv',
                            onSelected: (_) {
                              controller.selectSearchSource('pixiv');
                              setSheetState(() {});
                            },
                          ),
                          if (hasExternal) ...[
                            ChoiceChip(
                              label: const Text('跨源统一'),
                              selected:
                                  controller.activeSearchSourceId ==
                                  'all_prisma',
                              onSelected: (_) {
                                controller.selectSearchSource('all_prisma');
                                setSheetState(() {});
                              },
                            ),
                            for (final src in controller.enabledExternalSources)
                              ChoiceChip(
                                label: Text(src.descriptor.displayName),
                                selected:
                                    controller.activeSearchSourceId ==
                                    src.descriptor.id,
                                onSelected: (_) {
                                  controller.selectSearchSource(
                                    src.descriptor.id,
                                  );
                                  setSheetState(() {});
                                },
                              ),
                          ],
                        ],
                      ),
                      if (showMediaFilter) ...[
                        const SizedBox(height: 14),
                        Text(
                          '媒体类型',
                          style: Theme.of(ctx).textTheme.labelMedium?.copyWith(
                            color: Theme.of(ctx).colorScheme.onSurfaceVariant,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        const SizedBox(height: 8),
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: [
                            for (final lens in PtiloMediaLens.values)
                              ChoiceChip(
                                label: Text(switch (lens) {
                                  PtiloMediaLens.all => t.ptilo.all,
                                  PtiloMediaLens.illust =>
                                    t.ptilo.search_media_illust,
                                  PtiloMediaLens.manga => t.ptilo.manga,
                                  PtiloMediaLens.ugoira =>
                                    t.ptilo.search_media_ugoira,
                                  PtiloMediaLens.novel => t.ptilo.novel,
                                }),
                                selected: controller.searchMediaType == lens,
                                onSelected: (_) {
                                  controller.setSearchMediaType(lens);
                                  setSheetState(() {});
                                },
                              ),
                          ],
                        ),
                      ],
                      const SizedBox(height: 12),
                      const Divider(height: 1),
                      if (onOpenLocalPools != null)
                        ListTile(
                          contentPadding: EdgeInsets.zero,
                          leading: const Icon(Icons.inventory_outlined),
                          title: const Text('本地采集池'),
                          onTap: () {
                            Navigator.of(sheetContext).pop();
                            onOpenLocalPools!();
                          },
                        ),
                      if (onOpenVisibilitySettings != null)
                        ListTile(
                          contentPadding: EdgeInsets.zero,
                          leading: const Icon(Icons.visibility_outlined),
                          title: const Text('图源显隐'),
                          onTap: () {
                            Navigator.of(sheetContext).pop();
                            onOpenVisibilitySettings!();
                          },
                        ),
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: const Icon(Icons.sell_outlined),
                        title: const Text('标签工作台'),
                        onTap: () {
                          Navigator.of(sheetContext).pop();
                          onOpenTagWorkspace();
                        },
                      ),
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: const Icon(Icons.notifications_outlined),
                        title: const Text('关注与订阅'),
                        onTap: () {
                          Navigator.of(sheetContext).pop();
                          onOpenSubscriptions();
                        },
                      ),
                    ],
                  ),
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
                          Icon(
                            Icons.keyboard_arrow_down_rounded,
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
              if (onOpenLocalPools != null) ...[
                const SizedBox(width: 8),
                VenireSelectablePill(
                  key: const ValueKey('ptilo_search_pools_sheet_btn'),
                  selected: false,
                  icon: Icons.inventory_outlined,
                  label: '本地采集池',
                  onTap: onOpenLocalPools!,
                ),
              ],
              if (onOpenVisibilitySettings != null) ...[
                const SizedBox(width: 8),
                VenireSelectablePill(
                  key: const ValueKey('ptilo_search_provider_visibility_btn'),
                  selected: false,
                  icon: Icons.visibility_outlined,
                  label: '图源显隐',
                  onTap: onOpenVisibilitySettings!,
                ),
              ],
              const SizedBox(width: 8),
              VenireSelectablePill(
                key: const ValueKey('ptilo_search_tag_workspace_btn'),
                selected: false,
                icon: Icons.sell_outlined,
                label: '标签工作台',
                onTap: onOpenTagWorkspace,
              ),
              const SizedBox(width: 8),
              VenireSelectablePill(
                key: const ValueKey('ptilo_search_subscriptions_btn'),
                selected: false,
                icon: Icons.notifications_outlined,
                label: '关注与订阅',
                onTap: onOpenSubscriptions,
              ),
              if (showMediaFilter) ...[
                const SizedBox(width: 12),
                for (final (lensIdx, lens)
                    in PtiloMediaLens.values.indexed) ...[
                  Builder(
                    builder: (context) {
                      final energy = Theme.of(context)
                          .extension<VenireEnergyTheme>();
                      final family = energy != null
                          ? VenireEnergyAccentFamily.forIndex(lensIdx)
                          : null;
                      final isSelected = controller.searchMediaType == lens;
                      return VenireSelectablePill(
                        key: ValueKey('ptilo_search_media_${lens.apiValue}'),
                        label: switch (lens) {
                          PtiloMediaLens.all => t.ptilo.all,
                          PtiloMediaLens.illust => t.ptilo.search_media_illust,
                          PtiloMediaLens.manga => t.ptilo.manga,
                          PtiloMediaLens.ugoira => t.ptilo.search_media_ugoira,
                          PtiloMediaLens.novel => t.ptilo.novel,
                        },
                        selected: isSelected,
                        selectedColor: family?.topColor,
                        selectedForegroundColor: family?.onPillForeground,
                        // Keep the CMP's 32 dp face.
                        minHeight: 32,
                        onTap: () => controller.setSearchMediaType(lens),
                      );
                    },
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
  final existing = controller.searchPresets;
  var updateExisting =
      controller.activeSearchPresetId != null &&
      existing.any((p) => p.id == controller.activeSearchPresetId);
  var selectedTargetId =
      existing
          .where((p) => p.id == controller.activeSearchPresetId)
          .firstOrNull
          ?.id ??
      existing.firstOrNull?.id;
  final nameCtrl = TextEditingController(
    text: updateExisting
        ? (existing.where((p) => p.id == selectedTargetId).firstOrNull?.name ??
              currentQuery.trim())
        : currentQuery.trim(),
  );
  var autoCheck = true;

  return showVenireOverlay<void>(
    context: context,
    builder: (context) => StatefulBuilder(
      builder: (context, setState) {
        final scheme = Theme.of(context).colorScheme;
        return AlertDialog(
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(28),
          ),
          title: Text(updateExisting ? '更新搜索预设' : '保存搜索预设'),
          content: SizedBox(
            width: 420,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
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
                    onChanged: (v) => setState(() => updateExisting = v),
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
                    border: OutlineInputBorder(),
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
          ),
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
        );
      },
    ),
  );
}
