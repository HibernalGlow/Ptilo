import 'dart:convert';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

/// 顶部功能区规则编辑器交互视图持久化键名。
const String kPtiloTopBarEditorModeKey = 'navigation.topBarEditorMode';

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
  return VenireAdaptiveSheet.show<void>(
    context: context,
    fitsContent: false,
    builder: (sheetContext, _) => _PtiloTopBarCustomizerSheet(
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

enum _CustomizerSection { layout, topBar, pageActions }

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
  late VenireActionRuleEditorMode _editorMode;
  _CustomizerSection _section = _CustomizerSection.layout;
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
    _editorMode = VenireActionRuleEditorMode.fromWire(
      widget.settingsStore.stringValue(
        kPtiloTopBarEditorModeKey,
        VenireTopWorkspaceRuleKernel.preferredMode.value.name,
      ),
      fallback: VenireTopWorkspaceRuleKernel.preferredMode.value,
    );
    _scope = _CustomizerScope.currentPage;
  }

  void _setEditorMode(VenireActionRuleEditorMode next) {
    if (_editorMode == next) return;
    setState(() => _editorMode = next);
    VenireTopWorkspaceRuleKernel.preferredMode.value = next;
    widget.settingsStore.setValue(kPtiloTopBarEditorModeKey, next.name);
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

  void _setRules({
    required bool isTopBar,
    required List<PtiloHeaderItemRule> next,
  }) {
    _updateActiveConfig(
      (cfg) => isTopBar
          ? cfg.copyWith(topBarActions: next)
          : cfg.copyWith(pageActions: next),
    );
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
    final hasTabs = widget.sampleTabs != null && widget.sampleTabs!.isNotEmpty;
    final hasTopBarSection =
        widget.showBrandBarPreview && _effectiveTopBarSpecs.isNotEmpty;
    final hasPageActions = widget.pageActionSpecs.isNotEmpty;

    final availableSections = <_CustomizerSection>[
      _CustomizerSection.layout,
      if (hasTopBarSection) _CustomizerSection.topBar,
      if (hasPageActions) _CustomizerSection.pageActions,
    ];
    final activeSection = availableSections.contains(_section)
        ? _section
        : availableSections.first;

    return ConstrainedBox(
      constraints: BoxConstraints(
        maxHeight: MediaQuery.sizeOf(context).height * 0.88,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          // 紧凑单行顶栏标题 + 作用域切换（窄屏不折行）
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 14, 6),
            child: Row(
              children: [
                GlyphIcon(AppGlyphs.sliders, size: 18, color: scheme.primary),
                const SizedBox(width: 6),
                Expanded(
                  child: Text(
                    '顶部功能区',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                const SizedBox(width: 8),
                ConnectedButtonGroup.singleSelect<_CustomizerScope>(
                  size: ConnectedButtonSize.xs,
                  height: 30,
                  selected: _scope,
                  options: [
                    ConnectedButtonOption(
                      value: _CustomizerScope.currentPage,
                      label: ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 92),
                        child: Text(
                          widget.pageTitle,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ),
                    ),
                    const ConnectedButtonOption(
                      value: _CustomizerScope.globalDefault,
                      label: Text('全局'),
                    ),
                  ],
                  onChanged: (next) => setState(() => _scope = next),
                ),
              ],
            ),
          ),
          // 超紧凑单行覆盖状态提示条
          if (_scope == _CustomizerScope.currentPage)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
              child: Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 5,
                ),
                decoration: BoxDecoration(
                  color: _isPageOverridden
                      ? scheme.primaryContainer.withValues(alpha: 0.42)
                      : scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Row(
                  children: [
                    VenireAutoGlyphIcon.fromIconData(
                      _isPageOverridden
                          ? Icons.layers_rounded
                          : Icons.link_rounded,
                      size: 14,
                      color: _isPageOverridden
                          ? scheme.primary
                          : scheme.onSurfaceVariant,
                    ),
                    const SizedBox(width: 6),
                    Expanded(
                      child: Text(
                        _isPageOverridden
                            ? '「${widget.pageTitle}」已独立覆盖'
                            : '继承全局默认，修改即自动独立覆盖',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.labelSmall?.copyWith(
                          color: _isPageOverridden
                              ? scheme.onSurface
                              : scheme.onSurfaceVariant,
                          fontWeight: _isPageOverridden
                              ? FontWeight.w600
                              : FontWeight.w500,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          // 实时交互预览卡片（紧凑留白，固定在顶部实时反馈）
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 10),
            child: _LivePreviewCard(
              pageId: widget.pageId,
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
          // 紧凑分区切换条（一屏直达，告别移动端长距离翻找）
          if (availableSections.length > 1)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 10),
              child: Align(
                alignment: Alignment.centerLeft,
                child: ConnectedButtonGroup.singleSelect<_CustomizerSection>(
                  key: const ValueKey('ptilo_top_bar_section_switcher'),
                  size: ConnectedButtonSize.xs,
                  height: 32,
                  selected: activeSection,
                  options: [
                    for (final s in availableSections)
                      ConnectedButtonOption(
                        key: ValueKey('ptilo_top_bar_section_${s.name}'),
                        value: s,
                        icon: VenireAutoGlyphIcon.fromIconData(switch (s) {
                          _CustomizerSection.layout => Icons.tune_rounded,
                          _CustomizerSection.topBar => Icons.web_asset_rounded,
                          _CustomizerSection.pageActions =>
                            Icons.widgets_outlined,
                        }, size: 15),
                        label: Text(switch (s) {
                          _CustomizerSection.layout => '布局',
                          _CustomizerSection.topBar => '顶栏按钮',
                          _CustomizerSection.pageActions => '页面按钮',
                        }),
                      ),
                  ],
                  onChanged: (next) => setState(() => _section = next),
                ),
              ),
            ),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
              children: [
                if (activeSection == _CustomizerSection.layout)
                  _buildLayoutSection(
                    context,
                    cfg: cfg,
                    hasTabs: hasTabs,
                    hasPageActions: hasPageActions,
                  ),
                if (activeSection == _CustomizerSection.topBar &&
                    hasTopBarSection) ...[
                  PtiloTopBarShapeToggleStrip(
                    key: const ValueKey('ptilo_top_bar_shape_strip'),
                    specs: _effectiveTopBarSpecs,
                    rules: topRules,
                    onChanged: (id, shaped) => _setRules(
                      isTopBar: true,
                      next: [
                        for (final r in topRules)
                          r.id == id ? r.copyWith(shaped: shaped) : r,
                      ],
                    ),
                    onSetAll: (shaped) => _setRules(
                      isTopBar: true,
                      next: [
                        for (final r in topRules) r.copyWith(shaped: shaped),
                      ],
                    ),
                  ),
                  const SizedBox(height: 8),
                  PtiloActionRuleEditor(
                    specs: _effectiveTopBarSpecs,
                    rules: topRules,
                    mode: _editorMode,
                    onModeChanged: _setEditorMode,
                    onRulesChanged: (next) =>
                        _setRules(isTopBar: true, next: next),
                  ),
                ],
                if (activeSection == _CustomizerSection.pageActions &&
                    hasPageActions) ...[
                  PtiloTopBarShapeToggleStrip(
                    key: const ValueKey('ptilo_page_actions_shape_strip'),
                    specs: _effectivePageActionSpecs,
                    rules: pageRules,
                    onChanged: (id, shaped) => _setRules(
                      isTopBar: false,
                      next: [
                        for (final r in pageRules)
                          r.id == id ? r.copyWith(shaped: shaped) : r,
                      ],
                    ),
                    onSetAll: (shaped) => _setRules(
                      isTopBar: false,
                      next: [
                        for (final r in pageRules) r.copyWith(shaped: shaped),
                      ],
                    ),
                  ),
                  const SizedBox(height: 8),
                  PtiloActionRuleEditor(
                    specs: _effectivePageActionSpecs,
                    rules: pageRules,
                    mode: _editorMode,
                    onModeChanged: _setEditorMode,
                    onRulesChanged: (next) =>
                        _setRules(isTopBar: false, next: next),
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
            padding: const EdgeInsets.fromLTRB(16, 6, 16, 10),
            child: Row(
              children: [
                TextButton(
                  onPressed: _saving ? null : _resetScope,
                  child: Text(
                    _scope == _CustomizerScope.globalDefault
                        ? '重置全局'
                        : '跟随默认',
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

  Widget _buildLayoutSection(
    BuildContext context, {
    required PtiloTopBarZoneConfig cfg,
    required bool hasTabs,
    required bool hasPageActions,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final showMergeToggle =
        widget.supportsMergeRows && (hasTabs || hasPageActions);

    return Material(
      color: scheme.surfaceContainer,
      borderRadius: BorderRadius.circular(18),
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(14, 10, 14, 12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // 布尔开关合并为单行横向标签胶囊，替代冗长的 SwitchListTile 瀑布流
            if (widget.showBrandBarPreview || showMergeToggle) ...[
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  if (widget.showBrandBarPreview)
                    PtiloCompactToggleTag(
                      key: const ValueKey('ptilo_top_bar_toggle_search_box'),
                      icon: const GlyphIcon(AppGlyphs.search, size: 15),
                      label: '顶栏嵌入搜索框',
                      selected: cfg.showSearchBox,
                      onTap: () => _updateActiveConfig(
                        (c) => c.copyWith(showSearchBox: !c.showSearchBox),
                      ),
                    ),
                  if (showMergeToggle)
                    PtiloCompactToggleTag(
                      key: const ValueKey('ptilo_top_bar_toggle_merge_rows'),
                      icon: const VenireAutoGlyphIcon.fromIconData(
                        Icons.view_stream_rounded,
                        size: 15,
                      ),
                      label: '合并为单行',
                      selected: cfg.mergeHeaderRows,
                      onTap: () => _updateActiveConfig(
                        (c) => c.copyWith(mergeHeaderRows: !c.mergeHeaderRows),
                      ),
                    ),
                ],
              ),
              if (widget.showBrandBarPreview || hasTabs)
                const SizedBox(height: 10),
            ],
            if (widget.showBrandBarPreview) ...[
              VenireAdaptiveLabeledControlRow(
                breakpoint: 260,
                label: Text(
                  '气泡摆位',
                  style: textTheme.labelLarge?.copyWith(
                    fontWeight: FontWeight.w700,
                  ),
                ),
                control:
                    ConnectedButtonGroup.singleSelect<MobileBubblePlacement>(
                      size: ConnectedButtonSize.xs,
                      height: 30,
                      selected: _draftBubblePlacement,
                      options: const [
                        ConnectedButtonOption(
                          value: MobileBubblePlacement.inTopBar,
                          label: Text('顶栏'),
                        ),
                        ConnectedButtonOption(
                          value: MobileBubblePlacement.inBottomDock,
                          label: Text('底栏'),
                        ),
                        ConnectedButtonOption(
                          value: MobileBubblePlacement.floatingAboveDock,
                          label: Text('悬浮'),
                        ),
                      ],
                      onChanged: (next) {
                        if (!_saving) {
                          setState(() => _draftBubblePlacement = next);
                        }
                      },
                    ),
              ),
              if (hasTabs) const SizedBox(height: 10),
            ],
            if (hasTabs)
              VenireAdaptiveLabeledControlRow(
                breakpoint: 260,
                label: Text(
                  'Tab 样式',
                  style: textTheme.labelLarge?.copyWith(
                    fontWeight: FontWeight.w700,
                  ),
                ),
                control: ConnectedButtonGroup.singleSelect<PtiloTopBarTabMode>(
                  size: ConnectedButtonSize.xs,
                  height: 30,
                  selected: cfg.tabDisplayMode,
                  options: [
                    for (final m in PtiloTopBarTabMode.values)
                      ConnectedButtonOption(value: m, label: Text(m.label)),
                  ],
                  onChanged: (mode) => _updateActiveConfig(
                    (c) => c.copyWith(tabDisplayMode: mode),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _LivePreviewCard extends StatelessWidget {
  const _LivePreviewCard({
    required this.pageId,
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

  final String pageId;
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
      padding: const EdgeInsets.fromLTRB(12, 8, 12, 10),
      decoration: BoxDecoration(
        color: scheme.surface,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.45),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              GlyphIcon(AppGlyphs.eye, size: 12, color: scheme.primary),
              const SizedBox(width: 5),
              Text(
                '实时预览（可点击切换）',
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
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
                  PtiloPageBadge(pageId),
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
              const SizedBox(height: 8),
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
                        height: 36,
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
              tabHeight: 36,
              actionHeight: 36,
            ),
        ],
      ),
    );
  }
}

/// 将 Ptilo 顶栏按钮规格与规则桥接到 [VenireTopWorkspaceActionRuleEditor] 共享多视图内核，
/// 并完整保留每项的 `shaped` 连接形状状态。
class PtiloActionRuleEditor extends StatelessWidget {
  const PtiloActionRuleEditor({
    super.key,
    required this.specs,
    required this.rules,
    required this.onRulesChanged,
    this.mode,
    this.onModeChanged,
  });

  final List<PtiloHeaderActionSpec> specs;
  final List<PtiloHeaderItemRule> rules;
  final ValueChanged<List<PtiloHeaderItemRule>> onRulesChanged;
  final VenireActionRuleEditorMode? mode;
  final ValueChanged<VenireActionRuleEditorMode>? onModeChanged;

  static VenireTopWorkspaceItemPlacement _toVenirePlacement(
    PtiloHeaderItemPlacement p,
  ) => switch (p) {
    PtiloHeaderItemPlacement.visible => VenireTopWorkspaceItemPlacement.visible,
    PtiloHeaderItemPlacement.overflow =>
      VenireTopWorkspaceItemPlacement.overflow,
    PtiloHeaderItemPlacement.hidden => VenireTopWorkspaceItemPlacement.hidden,
  };

  static PtiloHeaderItemPlacement _fromVenirePlacement(
    VenireTopWorkspaceItemPlacement p,
  ) => switch (p) {
    VenireTopWorkspaceItemPlacement.visible => PtiloHeaderItemPlacement.visible,
    VenireTopWorkspaceItemPlacement.overflow =>
      PtiloHeaderItemPlacement.overflow,
    VenireTopWorkspaceItemPlacement.hidden => PtiloHeaderItemPlacement.hidden,
  };

  @override
  Widget build(BuildContext context) {
    final shapedById = {for (final r in rules) r.id: r.shaped};
    return VenireTopWorkspaceActionRuleEditor(
      specs: [
        for (final s in specs)
          VenireTopWorkspaceActionSpec(
            id: s.id,
            label: s.label,
            icon: s.icon,
            tooltip: s.tooltip,
            buttonLabel: s.buttonLabel,
            selected: s.selected,
            enabled: s.enabled,
            onPressed: s.onPressed,
            defaultPlacement: _toVenirePlacement(s.defaultPlacement),
            isSlotPlaceholder: s.isSlotPlaceholder,
            key: s.key,
          ),
      ],
      rules: [
        for (final r in rules)
          VenireTopWorkspaceItemRule(
            id: r.id,
            placement: _toVenirePlacement(r.placement),
          ),
      ],
      mode: mode,
      onModeChanged: onModeChanged,
      customizeActionId: PtiloTopBarActionIds.customize,
      onRulesChanged: (next) => onRulesChanged([
        for (final r in next)
          PtiloHeaderItemRule(
            id: r.id,
            placement: _fromVenirePlacement(r.placement),
            shaped: shapedById[r.id] ?? true,
          ),
      ]),
    );
  }
}

/// 跨自定义弹窗与全局顶栏设置页共用的「连接形状」单行横向图标标签条。
///
/// 替代原本每项占一行的 `SwitchListTile` 瀑布流，横向一行排布：
/// - 选中态（使用连接形状）：圆角矩形胶囊 + `primaryContainer` 高亮
/// - 未选中态（独立按钮）：全圆胶囊 + 中性容器底色
class PtiloTopBarShapeToggleStrip extends StatelessWidget {
  const PtiloTopBarShapeToggleStrip({
    super.key,
    required this.specs,
    required this.rules,
    required this.onChanged,
    this.onSetAll,
  });

  final List<PtiloHeaderActionSpec> specs;
  final List<PtiloHeaderItemRule> rules;
  final void Function(String id, bool shaped) onChanged;
  final ValueChanged<bool>? onSetAll;

  @override
  Widget build(BuildContext context) {
    final byId = {for (final spec in specs) spec.id: spec};
    final items = [
      for (final rule in rules)
        if (byId[rule.id] case final spec? when !spec.isSlotPlaceholder)
          (rule: rule, spec: spec),
    ];
    if (items.isEmpty) return const SizedBox.shrink();

    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final shapedCount = items.where((e) => e.rule.shaped).length;
    final allShaped = shapedCount == items.length;

    return Material(
      color: scheme.surfaceContainer,
      borderRadius: BorderRadius.circular(VenireShapes.large),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 8, 12, 10),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                VenireAutoGlyphIcon.fromIconData(
                  Icons.rounded_corner_rounded,
                  size: 15,
                  color: scheme.primary,
                ),
                const SizedBox(width: 5),
                Text(
                  '连接形状',
                  style: textTheme.labelLarge?.copyWith(
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(width: 6),
                VenireBadge(
                  label: '$shapedCount/${items.length}',
                  tone: VenireTone.secondary,
                  compact: true,
                ),
                const Spacer(),
                if (onSetAll != null)
                  InkWell(
                    key: const ValueKey('ptilo_shape_toggle_all'),
                    borderRadius: BorderRadius.circular(8),
                    onTap: () => onSetAll!(!allShaped),
                    child: Padding(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 6,
                        vertical: 2,
                      ),
                      child: Text(
                        allShaped ? '全独立' : '全连接',
                        style: textTheme.labelSmall?.copyWith(
                          color: scheme.primary,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  ),
              ],
            ),
            const SizedBox(height: 8),
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: [
                  for (var i = 0; i < items.length; i++) ...[
                    if (i > 0) const SizedBox(width: 5),
                    _ShapeTagChip(
                      key: ValueKey('ptilo_shape_toggle_${items[i].spec.id}'),
                      spec: items[i].spec,
                      shaped: items[i].rule.shaped,
                      onTap: () =>
                          onChanged(items[i].spec.id, !items[i].rule.shaped),
                    ),
                  ],
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _ShapeTagChip extends StatelessWidget {
  const _ShapeTagChip({
    super.key,
    required this.spec,
    required this.shaped,
    required this.onTap,
  });

  final PtiloHeaderActionSpec spec;
  final bool shaped;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final fg = shaped ? scheme.onPrimaryContainer : scheme.onSurfaceVariant;
    final bg = shaped ? scheme.primaryContainer : scheme.surfaceContainerHigh;
    final border = shaped
        ? scheme.primary.withValues(alpha: 0.45)
        : scheme.outlineVariant.withValues(alpha: 0.45);
    final radius = shaped ? 10.0 : VenireShapes.full;

    return Tooltip(
      message: '${spec.label} · ${shaped ? "使用连接形状" : "独立按钮形状"}',
      child: Semantics(
        button: true,
        toggled: shaped,
        label: '${spec.label} 使用连接形状',
        child: Material(
          color: bg,
          shape: RoundedSuperellipseBorder(
            borderRadius: BorderRadius.circular(radius),
            side: BorderSide(color: border),
          ),
          clipBehavior: Clip.antiAlias,
          child: InkWell(
            onTap: onTap,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 5),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  IconTheme(
                    data: IconThemeData(size: 15, color: fg),
                    child: spec.icon,
                  ),
                  const SizedBox(width: 5),
                  Text(
                    spec.label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.labelMedium?.copyWith(
                      color: fg,
                      fontWeight: shaped ? FontWeight.w700 : FontWeight.w500,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// 跨顶栏设置面板共用的紧凑横向布尔开关标签（替代占一整行的 `SwitchListTile`）。
class PtiloCompactToggleTag extends StatelessWidget {
  const PtiloCompactToggleTag({
    super.key,
    required this.icon,
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final Widget icon;
  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final fg = selected ? scheme.onPrimaryContainer : scheme.onSurfaceVariant;
    final bg = selected ? scheme.primaryContainer : scheme.surfaceContainerHigh;
    final border = selected
        ? scheme.primary.withValues(alpha: 0.45)
        : scheme.outlineVariant.withValues(alpha: 0.45);

    return Semantics(
      button: true,
      toggled: selected,
      label: label,
      child: Material(
        color: bg,
        shape: RoundedSuperellipseBorder(
          borderRadius: BorderRadius.circular(12),
          side: BorderSide(color: border),
        ),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                IconTheme(
                  data: IconThemeData(size: 15, color: fg),
                  child: icon,
                ),
                const SizedBox(width: 6),
                Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: textTheme.labelMedium?.copyWith(
                    color: fg,
                    fontWeight: selected ? FontWeight.w700 : FontWeight.w600,
                  ),
                ),
                if (selected) ...[
                  const SizedBox(width: 4),
                  Icon(Icons.check_rounded, size: 14, color: fg),
                ],
              ],
            ),
          ),
        ),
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
      height: 36,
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
              height: 26,
              child: Stack(
                children: [
                  Positioned(
                    left: 0,
                    child: Container(
                      width: 26,
                      height: 26,
                      decoration: ShapeDecoration(
                        color: scheme.primaryContainer,
                        shape: RoundedSuperellipseBorder(
                          borderRadius: BorderRadius.circular(13),
                          side: BorderSide(
                            color: scheme.surfaceContainerLowest,
                            width: 1.5,
                          ),
                        ),
                      ),
                      child: GlyphIcon(
                        AppGlyphs.paintbrush,
                        size: 13,
                        color: scheme.onPrimaryContainer,
                      ),
                    ),
                  ),
                  Positioned(
                    left: 16,
                    child: Container(
                      width: 26,
                      height: 26,
                      decoration: ShapeDecoration(
                        color: scheme.tertiaryContainer,
                        shape: RoundedSuperellipseBorder(
                          borderRadius: BorderRadius.circular(8),
                          side: BorderSide(color: scheme.primary, width: 1.8),
                        ),
                      ),
                      child: GlyphIcon(
                        AppGlyphs.openBook,
                        fill: 1.0,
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
            GlyphIcon(
              AppGlyphs.apps,
              fill: 1.0,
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
