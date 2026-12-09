import 'dart:convert';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

/// 打开「顶部功能区」统一自定义弹窗（支持全局默认 + 按页面独立覆盖 + 实时交互预览）。
Future<void> showPtiloTopBarCustomizer(
  BuildContext context, {
  required PtiloSettingsStore settingsStore,
  required String pageId,
  required String pageTitle,
  required List<PtiloHeaderActionSpec> topBarSpecs,
  List<PtiloHeaderActionSpec> pageActionSpecs = const [],
  List<PtiloHeaderTabOption<int>>? sampleTabs,
  bool showBrandBarPreview = true,
  bool supportsMergeRows = true,
  String brandTitle = 'Ptilo',
  String? sectionHeaderTitle,
}) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    showDragHandle: true,
    backgroundColor: Theme.of(context).colorScheme.surfaceContainerLow,
    shape: const RoundedRectangleBorder(
      borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
    ),
    builder: (sheetContext) => _PtiloTopBarCustomizerSheet(
      settingsStore: settingsStore,
      pageId: pageId,
      pageTitle: pageTitle,
      topBarSpecs: topBarSpecs,
      pageActionSpecs: pageActionSpecs,
      sampleTabs: sampleTabs,
      showBrandBarPreview: showBrandBarPreview,
      supportsMergeRows: supportsMergeRows,
      brandTitle: brandTitle,
      sectionHeaderTitle: sectionHeaderTitle,
    ),
  );
}

enum _CustomizerScope { currentPage, globalDefault }

class _PtiloTopBarCustomizerSheet extends StatefulWidget {
  const _PtiloTopBarCustomizerSheet({
    required this.settingsStore,
    required this.pageId,
    required this.pageTitle,
    required this.topBarSpecs,
    required this.pageActionSpecs,
    required this.sampleTabs,
    required this.showBrandBarPreview,
    required this.supportsMergeRows,
    required this.brandTitle,
    required this.sectionHeaderTitle,
  });

  final PtiloSettingsStore settingsStore;
  final String pageId;
  final String pageTitle;
  final List<PtiloHeaderActionSpec> topBarSpecs;
  final List<PtiloHeaderActionSpec> pageActionSpecs;
  final List<PtiloHeaderTabOption<int>>? sampleTabs;
  final bool showBrandBarPreview;
  final bool supportsMergeRows;
  final String brandTitle;
  final String? sectionHeaderTitle;

  @override
  State<_PtiloTopBarCustomizerSheet> createState() =>
      _PtiloTopBarCustomizerSheetState();
}

class _PtiloTopBarCustomizerSheetState
    extends State<_PtiloTopBarCustomizerSheet> {
  late PtiloTopBarCustomization _draft;
  late MobileBubblePlacement _draftBubblePlacement;
  late _CustomizerScope _scope;
  int _previewSelectedTab = 0;
  bool _saving = false;
  bool _saveFailed = false;

  @override
  void initState() {
    super.initState();
    _draft = loadPtiloTopBarCustomization(widget.settingsStore);
    _draftBubblePlacement = MobileBubblePlacement.fromSetting(
      widget.settingsStore.stringValue(
        'navigation.mobileBubblePlacement',
        MobileBubblePlacement.floatingAboveDock.settingValue,
      ),
    );
    _scope = _CustomizerScope.currentPage;
  }

  bool get _isPageOverridden => _draft.hasOverride(widget.pageId);

  PtiloTopBarZoneConfig get _activeConfig => switch (_scope) {
    _CustomizerScope.globalDefault => _draft.defaultConfig,
    _CustomizerScope.currentPage => _draft.resolveForPage(widget.pageId),
  };

  void _updateActiveConfig(
    PtiloTopBarZoneConfig Function(PtiloTopBarZoneConfig current) transform,
  ) {
    if (_saving) return;
    setState(() {
      if (_scope == _CustomizerScope.globalDefault) {
        _draft = _draft.withDefault(transform(_draft.defaultConfig));
      } else {
        final base = _draft.resolveForPage(widget.pageId);
        _draft = _draft.withPageOverride(widget.pageId, transform(base));
      }
    });
  }

  List<PtiloHeaderActionSpec> get _effectiveTopBarSpecs {
    final includeCustomize =
        widget.pageActionSpecs.isEmpty &&
        widget.showBrandBarPreview &&
        !widget.topBarSpecs.any((s) => s.id == PtiloTopBarActionIds.customize);
    return includeCustomize
        ? [
            ...widget.topBarSpecs,
            buildPtiloCustomizeActionSpec(
              defaultPlacement: PtiloHeaderItemPlacement.overflow,
            ),
          ]
        : widget.topBarSpecs;
  }

  List<PtiloHeaderActionSpec> get _effectivePageActionSpecs {
    final includeCustomize =
        widget.pageActionSpecs.isNotEmpty &&
        !widget.pageActionSpecs.any(
          (s) => s.id == PtiloTopBarActionIds.customize,
        );
    return includeCustomize
        ? [
            ...widget.pageActionSpecs,
            buildPtiloCustomizeActionSpec(
              defaultPlacement: PtiloHeaderItemPlacement.overflow,
            ),
          ]
        : widget.pageActionSpecs;
  }

  List<PtiloHeaderItemRule> _normalizedTopRules(PtiloTopBarZoneConfig cfg) =>
      cfg.normalizedRules(
        configured: cfg.topBarActions,
        available: [
          for (final s in _effectiveTopBarSpecs)
            (id: s.id, defaultPlacement: s.defaultPlacement),
        ],
      );

  List<PtiloHeaderItemRule> _normalizedPageRules(PtiloTopBarZoneConfig cfg) =>
      cfg.normalizedRules(
        configured: cfg.pageActions,
        available: [
          for (final s in _effectivePageActionSpecs)
            (id: s.id, defaultPlacement: s.defaultPlacement),
        ],
      );

  void _setRulePlacement({
    required bool isTopBar,
    required String id,
    required PtiloHeaderItemPlacement placement,
  }) {
    _updateActiveConfig((cfg) {
      final list = isTopBar
          ? _normalizedTopRules(cfg)
          : _normalizedPageRules(cfg);
      final next = [
        for (final r in list)
          if (r.id == id) r.copyWith(placement: placement) else r,
      ];
      return isTopBar
          ? cfg.copyWith(topBarActions: next)
          : cfg.copyWith(pageActions: next);
    });
  }

  void _moveRule({
    required bool isTopBar,
    required int index,
    required int delta,
  }) {
    _updateActiveConfig((cfg) {
      final list = List<PtiloHeaderItemRule>.of(
        isTopBar ? _normalizedTopRules(cfg) : _normalizedPageRules(cfg),
      );
      final target = index + delta;
      if (target < 0 || target >= list.length) return cfg;
      final item = list.removeAt(index);
      list.insert(target, item);
      return isTopBar
          ? cfg.copyWith(topBarActions: list)
          : cfg.copyWith(pageActions: list);
    });
  }

  Future<void> _saveAndClose() async {
    if (_saving) return;
    setState(() {
      _saving = true;
      _saveFailed = false;
    });
    final saved = await widget.settingsStore.setValues({
      kPtiloTopBarCustomizationKey: jsonEncode(_draft.toJson()),
      'navigation.mobileBubblePlacement': _draftBubblePlacement.settingValue,
    }, optimistic: false);
    if (!mounted) return;
    if (saved) {
      Navigator.of(context).pop();
    } else {
      setState(() {
        _saving = false;
        _saveFailed = true;
      });
    }
  }

  void _resetScope() {
    setState(() {
      if (_scope == _CustomizerScope.globalDefault) {
        _draft = _draft.withDefault(PtiloTopBarZoneConfig.globalDefault);
      } else {
        _draft = _draft.clearPageOverride(widget.pageId);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final cfg = _activeConfig;
    final topRules = _normalizedTopRules(cfg);
    final pageRules = _normalizedPageRules(cfg);
    final hasTabs =
        widget.sampleTabs != null && widget.sampleTabs!.isNotEmpty;
    final hasPageActions = widget.pageActionSpecs.isNotEmpty;

    return ConstrainedBox(
      constraints: BoxConstraints(
        maxHeight: MediaQuery.sizeOf(context).height * 0.88,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(20, 0, 16, 10),
            child: VenireAdaptiveLabeledControlRow(
              breakpoint: 360,
              label: Row(
                children: [
                  Icon(Icons.tune_rounded, size: 20, color: scheme.primary),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      '自定义顶部功能区',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ],
              ),
              control: ConnectedButtonGroup.singleSelect<_CustomizerScope>(
                size: ConnectedButtonSize.xs,
                height: 32,
                selected: _scope,
                options: [
                  ConnectedButtonOption(
                    value: _CustomizerScope.currentPage,
                    label: Text(widget.pageTitle),
                  ),
                  const ConnectedButtonOption(
                    value: _CustomizerScope.globalDefault,
                    label: Text('全局默认'),
                  ),
                ],
                onChanged: (next) => setState(() => _scope = next),
              ),
            ),
          ),
          if (_scope == _CustomizerScope.currentPage)
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 0, 20, 10),
              child: Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 8,
                ),
                decoration: BoxDecoration(
                  color: _isPageOverridden
                      ? scheme.primaryContainer.withValues(alpha: 0.45)
                      : scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Row(
                  children: [
                    Icon(
                      _isPageOverridden
                          ? Icons.layers_rounded
                          : Icons.link_rounded,
                      size: 16,
                      color: _isPageOverridden
                          ? scheme.primary
                          : scheme.onSurfaceVariant,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        _isPageOverridden
                            ? '「${widget.pageTitle}」已启用独立覆盖'
                            : '「${widget.pageTitle}」当前继承全局默认，修改任意项将自动独立覆盖',
                        style: textTheme.labelMedium?.copyWith(
                          color: _isPageOverridden
                              ? scheme.onSurface
                              : scheme.onSurfaceVariant,
                        ),
                      ),
                    ),
                    if (_isPageOverridden)
                      TextButton(
                        style: TextButton.styleFrom(
                          visualDensity: VisualDensity.compact,
                          padding: const EdgeInsets.symmetric(horizontal: 8),
                        ),
                        onPressed: () => setState(
                          () => _draft = _draft.clearPageOverride(widget.pageId),
                        ),
                        child: const Text('恢复默认'),
                      ),
                  ],
                ),
              ),
            ),
          // 实时交互预览卡片（固定在顶部，调整下方任何选项即时响应）
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
            child: _LivePreviewCard(
              config: cfg,
              bubblePlacement: _draftBubblePlacement,
              brandTitle: widget.brandTitle,
              sectionHeaderTitle: widget.sectionHeaderTitle,
              showBrandBarPreview: widget.showBrandBarPreview,
              topBarSpecs: _effectiveTopBarSpecs,
              pageActionSpecs: _effectivePageActionSpecs,
              sampleTabs: widget.sampleTabs,
              selectedTab: _previewSelectedTab,
              onSelectTab: (idx) => setState(() => _previewSelectedTab = idx),
            ),
          ),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
              children: [
                _SectionTitle(title: '布局与形态'),
                const SizedBox(height: 6),
                Material(
                  color: scheme.surfaceContainer,
                  borderRadius: BorderRadius.circular(18),
                  clipBehavior: Clip.antiAlias,
                  child: Column(
                    children: [
                      if (widget.showBrandBarPreview) ...[
                        VenireSwitchListTile(
                          dense: true,
                          title: const Text('顶栏嵌入搜索框'),
                          subtitle: const Text('在右上角功能区左侧展示可输入的搜索栏'),
                          value: cfg.showSearchBox,
                          onChanged: (v) => _updateActiveConfig(
                            (c) => c.copyWith(showSearchBox: v),
                          ),
                        ),
                        Padding(
                          padding: const EdgeInsets.fromLTRB(16, 6, 16, 10),
                          child: VenireAdaptiveLabeledControlRow(
                            label: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  '工作区气泡摆位',
                                  style: textTheme.bodyMedium?.copyWith(
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                                Text(
                                  '选择「嵌入顶栏」时将占用气泡虚位',
                                  style: textTheme.labelSmall?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                  ),
                                ),
                              ],
                            ),
                            control: ConnectedButtonGroup.singleSelect<
                              MobileBubblePlacement
                            >(
                              size: ConnectedButtonSize.xs,
                              height: 30,
                              selected: _draftBubblePlacement,
                              options: const [
                                ConnectedButtonOption(
                                  value: MobileBubblePlacement.inTopBar,
                                  label: Text('嵌入顶栏'),
                                ),
                                ConnectedButtonOption(
                                  value: MobileBubblePlacement.inBottomDock,
                                  label: Text('嵌入底栏'),
                                ),
                                ConnectedButtonOption(
                                  value:
                                      MobileBubblePlacement.floatingAboveDock,
                                  label: Text('悬浮上方'),
                                ),
                              ],
                              onChanged: (next) {
                                if (!_saving) {
                                  setState(() => _draftBubblePlacement = next);
                                }
                              },
                            ),
                          ),
                        ),
                      ],
                      if (widget.supportsMergeRows && (hasTabs || hasPageActions))
                        VenireSwitchListTile(
                          dense: true,
                          title: const Text('合并功能区为单行'),
                          subtitle: const Text('将分段 Tab 与连续动作按钮组紧凑排布在同一行'),
                          value: cfg.mergeHeaderRows,
                          onChanged: (v) => _updateActiveConfig(
                            (c) => c.copyWith(mergeHeaderRows: v),
                          ),
                        ),
                      if (hasTabs)
                        Padding(
                          padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                          child: VenireAdaptiveLabeledControlRow(
                            label: Text(
                              'Tab 展开样式',
                              style: textTheme.bodyMedium?.copyWith(
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                            control: ConnectedButtonGroup.singleSelect<
                              PtiloTopBarTabMode
                            >(
                              size: ConnectedButtonSize.xs,
                              height: 32,
                              selected: cfg.tabDisplayMode,
                              options: [
                                for (final m in PtiloTopBarTabMode.values)
                                  ConnectedButtonOption(
                                    value: m,
                                    label: Text(m.label),
                                  ),
                              ],
                              onChanged: (mode) => _updateActiveConfig(
                                (c) => c.copyWith(tabDisplayMode: mode),
                              ),
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
                if (widget.showBrandBarPreview && _effectiveTopBarSpecs.isNotEmpty) ...[
                  const SizedBox(height: 16),
                  _SectionTitle(title: '右上角顶栏按钮组'),
                  const SizedBox(height: 6),
                  _ActionRuleListCard(
                    specs: _effectiveTopBarSpecs,
                    rules: topRules,
                    onChangePlacement: (id, p) => _setRulePlacement(
                      isTopBar: true,
                      id: id,
                      placement: p,
                    ),
                    onMove: (idx, delta) => _moveRule(
                      isTopBar: true,
                      index: idx,
                      delta: delta,
                    ),
                  ),
                ],
                if (hasPageActions) ...[
                  const SizedBox(height: 16),
                  _SectionTitle(title: '「${widget.pageTitle}」页面按钮组'),
                  const SizedBox(height: 6),
                  _ActionRuleListCard(
                    specs: _effectivePageActionSpecs,
                    rules: pageRules,
                    onChangePlacement: (id, p) => _setRulePlacement(
                      isTopBar: false,
                      id: id,
                      placement: p,
                    ),
                    onMove: (idx, delta) => _moveRule(
                      isTopBar: false,
                      index: idx,
                      delta: delta,
                    ),
                  ),
                ],
              ],
            ),
          ),
          if (_saveFailed)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: Semantics(
                liveRegion: true,
                child: Text(
                  context.t.ptilo.nav_customize_save_failed,
                  style: TextStyle(color: scheme.error),
                ),
              ),
            ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
            child: Row(
              children: [
                TextButton(
                  onPressed: _saving ? null : _resetScope,
                  child: Text(
                    _scope == _CustomizerScope.globalDefault
                        ? '重置全局默认'
                        : '恢复跟随默认',
                  ),
                ),
                const Spacer(),
                TextButton(
                  onPressed: _saving ? null : () => Navigator.of(context).pop(),
                  child: const Text('取消'),
                ),
                const SizedBox(width: 8),
                FilledButton(
                  onPressed: _saving ? null : _saveAndClose,
                  child: const Text('保存应用'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _LivePreviewCard extends StatelessWidget {
  const _LivePreviewCard({
    required this.config,
    required this.bubblePlacement,
    required this.brandTitle,
    required this.sectionHeaderTitle,
    required this.showBrandBarPreview,
    required this.topBarSpecs,
    required this.pageActionSpecs,
    required this.sampleTabs,
    required this.selectedTab,
    required this.onSelectTab,
  });

  final PtiloTopBarZoneConfig config;
  final MobileBubblePlacement bubblePlacement;
  final String brandTitle;
  final String? sectionHeaderTitle;
  final bool showBrandBarPreview;
  final List<PtiloHeaderActionSpec> topBarSpecs;
  final List<PtiloHeaderActionSpec> pageActionSpecs;
  final List<PtiloHeaderTabOption<int>>? sampleTabs;
  final int selectedTab;
  final ValueChanged<int> onSelectTab;

  List<PtiloHeaderActionSpec> _noOpSpecs(List<PtiloHeaderActionSpec> specs) => [
    for (final s in specs)
      PtiloHeaderActionSpec(
        id: s.id,
        label: s.label,
        icon: s.icon,
        tooltip: s.tooltip,
        buttonLabel: s.buttonLabel,
        selected: s.selected,
        enabled: true,
        onPressed: () {},
        defaultPlacement: s.defaultPlacement,
        isSlotPlaceholder: s.isSlotPlaceholder,
      ),
  ];

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final hasTabs = sampleTabs != null && sampleTabs!.isNotEmpty;
    final hasPageActions = pageActionSpecs.isNotEmpty;

    return Container(
      padding: const EdgeInsets.fromLTRB(14, 10, 14, 12),
      decoration: BoxDecoration(
        color: scheme.surface,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.45),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Icon(
                Icons.visibility_outlined,
                size: 13,
                color: scheme.primary,
              ),
              const SizedBox(width: 5),
              Text(
                '实时预览（可点击切换 Tab / 展开更多菜单）',
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          if (showBrandBarPreview) ...[
            PtiloMobileBrandTopBar(
              previewOnly: true,
              config: config,
              actionSpecs: _noOpSpecs(topBarSpecs),
              workspaceBubble: _BubbleSlotPreviewPill(
                activeInTopBar:
                    bubblePlacement == MobileBubblePlacement.inTopBar,
              ),
              leading: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const PtiloBrandLogo(size: 26),
                  const SizedBox(width: 6),
                  Flexible(
                    child: Text(
                      brandTitle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.titleSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            if (hasTabs || hasPageActions || sectionHeaderTitle != null)
              const SizedBox(height: 10),
          ],
          if (sectionHeaderTitle != null && !hasTabs)
            Row(
              children: [
                Text(
                  sectionHeaderTitle!,
                  style: Theme.of(context).textTheme.titleLarge?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Align(
                    alignment: AlignmentDirectional.centerEnd,
                    child: () {
                      final actionGroup = PtiloCustomizableActionGroup(
                        specs: _noOpSpecs(pageActionSpecs),
                        rules: config.pageActions,
                        size: ConnectedButtonSize.s,
                        height: 38,
                        showCustomizeInOverflow: false,
                      );
                      return config.pageActions.isNotEmpty
                          ? SingleChildScrollView(
                              scrollDirection: Axis.horizontal,
                              child: actionGroup,
                            )
                          : actionGroup;
                    }(),
                  ),
                ),
              ],
            )
          else if (hasTabs || hasPageActions)
            PtiloUnifiedControlRow<int>(
              config: config,
              actionSpecs: _noOpSpecs(pageActionSpecs),
              tabs: sampleTabs,
              selectedTab: selectedTab,
              onTabChanged: onSelectTab,
              tabHeight: 38,
              actionHeight: 38,
            ),
        ],
      ),
    );
  }
}

class _ActionRuleListCard extends StatelessWidget {
  const _ActionRuleListCard({
    required this.specs,
    required this.rules,
    required this.onChangePlacement,
    required this.onMove,
  });

  final List<PtiloHeaderActionSpec> specs;
  final List<PtiloHeaderItemRule> rules;
  final void Function(String id, PtiloHeaderItemPlacement placement)
  onChangePlacement;
  final void Function(int index, int delta) onMove;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final specById = {for (final s in specs) s.id: s};

    return Material(
      color: scheme.surfaceContainer,
      borderRadius: BorderRadius.circular(18),
      clipBehavior: Clip.antiAlias,
      child: Column(
        children: [
          for (var i = 0; i < rules.length; i++)
            () {
              final rule = rules[i];
              final spec = specById[rule.id];
              if (spec == null) return const SizedBox.shrink();
              return Column(
                children: [
                  if (i > 0)
                    Divider(
                      height: 1,
                      indent: 16,
                      endIndent: 16,
                      color: scheme.outlineVariant.withValues(alpha: 0.25),
                    ),
                  Padding(
                    padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
                    child: Row(
                      children: [
                        SizedBox(
                          width: 28,
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              InkWell(
                                borderRadius: BorderRadius.circular(6),
                                onTap: i > 0 ? () => onMove(i, -1) : null,
                                child: Icon(
                                  Icons.keyboard_arrow_up_rounded,
                                  size: 16,
                                  color: i > 0
                                      ? scheme.onSurfaceVariant
                                      : scheme.onSurface.withValues(alpha: 0.2),
                                ),
                              ),
                              InkWell(
                                borderRadius: BorderRadius.circular(6),
                                onTap: i < rules.length - 1
                                    ? () => onMove(i, 1)
                                    : null,
                                child: Icon(
                                  Icons.keyboard_arrow_down_rounded,
                                  size: 16,
                                  color: i < rules.length - 1
                                      ? scheme.onSurfaceVariant
                                      : scheme.onSurface.withValues(alpha: 0.2),
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(width: 6),
                        IconTheme.merge(
                          data: IconThemeData(
                            size: 18,
                            color: rule.placement == PtiloHeaderItemPlacement.hidden
                                ? scheme.onSurface.withValues(alpha: 0.35)
                                : scheme.onSurfaceVariant,
                          ),
                          child: spec.icon,
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            spec.label,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.bodyMedium
                                ?.copyWith(
                                  fontWeight: FontWeight.w600,
                                  color:
                                      rule.placement ==
                                          PtiloHeaderItemPlacement.hidden
                                      ? scheme.onSurface.withValues(alpha: 0.45)
                                      : null,
                                ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        ConnectedButtonGroup.singleSelect<
                          PtiloHeaderItemPlacement
                        >(
                          size: ConnectedButtonSize.xs,
                          height: 30,
                          selected:
                              spec.isSlotPlaceholder &&
                                  rule.placement ==
                                      PtiloHeaderItemPlacement.overflow
                              ? PtiloHeaderItemPlacement.visible
                              : rule.placement,
                          options: [
                            for (final p in (
                              spec.isSlotPlaceholder
                                  ? const [
                                      PtiloHeaderItemPlacement.visible,
                                      PtiloHeaderItemPlacement.hidden,
                                    ]
                                  : PtiloHeaderItemPlacement.values
                            ))
                              ConnectedButtonOption(
                                value: p,
                                label: Text(p.label),
                              ),
                          ],
                          onChanged: (next) => onChangePlacement(rule.id, next),
                        ),
                      ],
                    ),
                  ),
                ],
              );
            }(),
        ],
      ),
    );
  }
}

class _BubbleSlotPreviewPill extends StatelessWidget {
  const _BubbleSlotPreviewPill({required this.activeInTopBar});
  final bool activeInTopBar;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Container(
      height: 38,
      padding: const EdgeInsets.only(left: 5, right: 7),
      decoration: ShapeDecoration(
        color: activeInTopBar
            ? scheme.secondaryContainer
            : scheme.surfaceContainerHigh.withValues(alpha: 0.6),
        shape: RoundedSuperellipseBorder(
          borderRadius: BorderRadius.circular(VenireShapes.full),
          side: BorderSide(
            color: activeInTopBar
                ? scheme.primary.withValues(alpha: 0.35)
                : scheme.outlineVariant.withValues(alpha: 0.65),
          ),
        ),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (activeInTopBar) ...[
            SizedBox(
              width: 44,
              height: 28,
              child: Stack(
                children: [
                  Positioned(
                    left: 0,
                    child: Container(
                      width: 28,
                      height: 28,
                      decoration: ShapeDecoration(
                        color: scheme.primaryContainer,
                        shape: RoundedSuperellipseBorder(
                          borderRadius: BorderRadius.circular(14),
                          side: BorderSide(
                            color: scheme.surfaceContainerLowest,
                            width: 1.5,
                          ),
                        ),
                      ),
                      child: Icon(
                        Icons.brush_rounded,
                        size: 13,
                        color: scheme.onPrimaryContainer,
                      ),
                    ),
                  ),
                  Positioned(
                    left: 16,
                    child: Container(
                      width: 28,
                      height: 28,
                      decoration: ShapeDecoration(
                        color: scheme.tertiaryContainer,
                        shape: RoundedSuperellipseBorder(
                          borderRadius: BorderRadius.circular(9),
                          side: BorderSide(
                            color: scheme.primary,
                            width: 1.8,
                          ),
                        ),
                      ),
                      child: Icon(
                        Icons.menu_book_rounded,
                        size: 13,
                        color: scheme.onTertiaryContainer,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 4),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
              decoration: BoxDecoration(
                color: scheme.primary,
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                '+1',
                style: textTheme.labelSmall?.copyWith(
                  fontSize: 10,
                  fontWeight: FontWeight.w800,
                  color: scheme.onPrimary,
                ),
              ),
            ),
          ] else ...[
            const SizedBox(width: 3),
            Icon(
              Icons.workspaces_rounded,
              size: 14,
              color: scheme.onSurfaceVariant,
            ),
            const SizedBox(width: 4),
            Text(
              '气泡虚位',
              style: textTheme.labelSmall?.copyWith(
                fontWeight: FontWeight.w700,
                color: scheme.onSurfaceVariant,
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle({required this.title});
  final String title;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(left: 4),
      child: Text(
        title,
        style: Theme.of(context).textTheme.labelLarge?.copyWith(
          color: Theme.of(context).colorScheme.primary,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}
