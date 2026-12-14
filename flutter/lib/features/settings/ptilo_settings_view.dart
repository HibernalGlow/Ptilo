import 'dart:convert';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_diagnostics/venire_diagnostics.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_bento_home.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_system.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_visual.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_structural_back_policy.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_special_panel_bubble_actions.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

const ptiloSettingsBentoSectionOrder = <PtiloSettingSection>[
  PtiloSettingSection.cards,
  PtiloSettingSection.theme,
  PtiloSettingSection.reader,
  PtiloSettingSection.navigation,
  PtiloSettingSection.appearance,
  PtiloSettingSection.quickReview,
  PtiloSettingSection.stackReview,
  PtiloSettingSection.pulseHub,
  PtiloSettingSection.gestureCommands,
  PtiloSettingSection.browse,
  PtiloSettingSection.aiTranslate,
  PtiloSettingSection.mute,
  PtiloSettingSection.network,
  PtiloSettingSection.download,
  PtiloSettingSection.booruSources,
  PtiloSettingSection.permissions,
  PtiloSettingSection.diagnostics,
  PtiloSettingSection.fushiMedia,
  PtiloSettingSection.backup,
  PtiloSettingSection.about,
];

/// 1:1 复刻原版 `PtiloSettingsScreen.kt`：
/// - 桌面/平板采用 List-Detail 双栏骨架（左侧 316/372dp 全局搜索框 + Bento 视觉首页，右侧 `AnimatedSwitcher` 渲染各分区详情页）；
/// - 手机端自动切为单栏进出导航，带二级返回按钮；
/// - 全局搜索与顶部吸顶目录胶囊统一走公共包 `venire_settings_kit`（支持多词检索分类/二级分组/全量 Schema 字段并直达滚动高亮）。
class PtiloSettingsView extends StatefulWidget {
  const PtiloSettingsView({
    super.key,
    required this.controller,
    this.settingsStore,
    required this.sidebarExpanded,
    required this.onToggleSidebarExpanded,
    this.initialSection = PtiloSettingSection.cards,
    this.collapsedSidebarOrder = ptiloSettingsBentoSectionOrder,
    this.showBackButton = false,
    this.onBack,
    this.allowSystemBack = true,
    this.onPopOutToBubble,
    this.onMinimizeBubble,
    this.onCloseBubble,
    this.onToggleFloating,
    this.isFloatingWindow = false,
    this.onSync,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenQuickReview,
    this.topBarBubble,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final bool sidebarExpanded;
  final VoidCallback onToggleSidebarExpanded;
  final PtiloSettingSection initialSection;

  /// Initial order for hosts. A saved user order takes precedence.
  final List<PtiloSettingSection> collapsedSidebarOrder;
  final bool showBackButton;
  final VoidCallback? onBack;
  final bool allowSystemBack;
  final VoidCallback? onPopOutToBubble;
  final VoidCallback? onMinimizeBubble;
  final VoidCallback? onCloseBubble;
  final VoidCallback? onToggleFloating;
  final bool isFloatingWindow;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final Widget? topBarBubble;

  @override
  State<PtiloSettingsView> createState() => _PtiloSettingsViewState();
}

class _PtiloSettingsViewState extends State<PtiloSettingsView>
    with RestorationMixin {
  late final PtiloSettingsStore _ownedStore;
  late final _sectionName = RestorableString(widget.initialSection.name);
  final _compactDetail = RestorableBool(false);
  PtiloSettingSection get _selectedSection =>
      PtiloSettingSection.values.asNameMap()[_sectionName.value] ??
      widget.initialSection;
  set _selectedSection(PtiloSettingSection section) =>
      _sectionName.value = section.name;
  bool get _showDetailOnCompact => _compactDetail.value;
  set _showDetailOnCompact(bool value) => _compactDetail.value = value;

  List<PtiloSettingSection> get _collapsedSidebarSections {
    var customOrder = widget.collapsedSidebarOrder;
    final stored = _store.stringValue('settings.sidebarOrder', '');
    if (stored.isNotEmpty) {
      try {
        final decoded = jsonDecode(stored);
        if (decoded is List) {
          final byName = PtiloSettingSection.values.asNameMap();
          customOrder = [for (final id in decoded) ?byName[id]];
        }
      } on FormatException {
        // Older or malformed preferences fall back to the Bento order.
      }
    }
    return {
      ...customOrder,
      ...ptiloSettingsBentoSectionOrder,
      ...PtiloSettingSection.values,
    }.toList(growable: false);
  }

  @override
  String get restorationId => 'settings_navigation';

  @override
  void restoreState(RestorationBucket? oldBucket, bool initialRestore) {
    registerForRestoration(_sectionName, 'section');
    registerForRestoration(_compactDetail, 'compact_detail');
  }

  final _categoryKey = GlobalKey();
  final _detailKey = GlobalKey();
  final _visitedSections = <PtiloSettingSection>{};
  final TextEditingController _searchController = TextEditingController();
  String _searchQuery = '';

  PtiloSettingsStore get _store => widget.settingsStore ?? _ownedStore;

  /// 桌面 / 平板：Bento 栏收起为图标轨道，把横向空间让给详情区宽屏舞台。
  bool get _bentoCollapsed =>
      _store.boolValue('settings.bentoCollapsed', false);

  void _toggleBentoCollapsed() {
    _store.setValue('settings.bentoCollapsed', !_bentoCollapsed);
    setState(() {});
  }

  /// 收起后的分区导航复用主侧栏组件，保持两处选中状态与交互一致。
  Widget _buildCollapsedRail(BuildContext context) {
    final sections = _collapsedSidebarSections;
    return VenireSidebar(
      key: const ValueKey('ptilo_settings_collapsed_rail'),
      destinations: [
        for (final section in sections)
          VenireSidebarDestination(
            id: section.name,
            label: section.titleT,
            glyph: _glyphForSettingsSection(section),
            tooltip: section.titleT,
          ),
      ],
      selectedIndex: sections.indexOf(_selectedSection),
      expanded: false,
      compactWidth: 76,
      expandedWidth: 372,
      toggleKey: const ValueKey('ptilo_settings_bento_toggle'),
      togglePlacement: VenireSidebarTogglePlacement.top,
      toggleExpandLabel: t.ptilo.expand,
      toggleCollapseLabel: t.ptilo.collapse,
      toggleTooltip: t.ptilo.expand,
      onToggle: _toggleBentoCollapsed,
      onCustomize: () => _customizeSidebar(context),
      customizeLabel: context.t.ptilo.settings_sidebar_order_title,
      reduceMotion: _store.boolValue('appearance.reducedMotion', false),
      onSelected: (index) => _selectSection(sections[index], isCompact: false),
    );
  }

  Future<void> _customizeSidebar(BuildContext context) {
    final strings = context.t.ptilo;
    final defaultOrder = {
      ...widget.collapsedSidebarOrder,
      ...ptiloSettingsBentoSectionOrder,
      ...PtiloSettingSection.values,
    };
    return showVenireNavigationCustomizationDialog(
      context,
      dialogKey: const ValueKey('ptilo_settings_sidebar_order_dialog'),
      availableEntries: [
        for (final section in defaultOrder)
          VenireNavigationEntrySpec(
            id: section.name,
            label: section.titleT,
            icon: GlyphIcon(_glyphForSettingsSection(section)),
            glyph: _glyphForSettingsSection(section),
          ),
      ],
      desktop: VenireNavigationLayoutDraft(
        main: [for (final section in _collapsedSidebarSections) section.name],
        actions: const [],
      ),
      defaultDesktop: VenireNavigationLayoutDraft(
        main: [for (final section in defaultOrder) section.name],
        actions: const [],
      ),
      minMainPages: PtiloSettingSection.values.length,
      showActionsSection: false,
      labels: VenireNavigationCustomizationLabels(
        title: strings.settings_sidebar_order_title,
        hint: strings.settings_sidebar_order_hint,
        desktopTab: strings.nav_customize_desktop_tab,
        mobileTab: strings.nav_customize_mobile_tab,
        mainSection: strings.settings,
        actionsSection: strings.nav_customize_actions_section,
        actionsHint: strings.nav_customize_actions_hint,
        available: strings.nav_customize_available,
        actionTag: strings.nav_customize_action_tag,
        moveToActions: strings.nav_customize_move_to_actions,
        moveToMain: strings.nav_customize_move_to_main,
        hide: strings.nav_customize_hide,
        reset: strings.nav_customize_reset,
        cancel: strings.cancel,
        save: strings.nav_customize_save,
        saveFailed: strings.nav_customize_save_failed,
        done: strings.done,
      ),
      onSave: (desktop, _) => _store.setValues({
        'settings.sidebarOrder': desktop.main,
      }, optimistic: false),
    );
  }

  Glyph _glyphForSettingsSection(PtiloSettingSection section) =>
      switch (section) {
        PtiloSettingSection.cards => AppGlyphs.dashboard,
        PtiloSettingSection.theme => AppGlyphs.palette,
        PtiloSettingSection.reader => AppGlyphs.openBook,
        PtiloSettingSection.navigation => AppGlyphs.compass,
        PtiloSettingSection.appearance => AppGlyphs.devices,
        PtiloSettingSection.quickReview => AppGlyphs.refresh,
        PtiloSettingSection.stackReview => AppGlyphs.layers,
        PtiloSettingSection.pulseHub => AppGlyphs.bell,
        PtiloSettingSection.gestureCommands => AppGlyphs.gesture,
        PtiloSettingSection.browse => AppGlyphs.bookmark,
        PtiloSettingSection.aiTranslate => AppGlyphs.translate,
        PtiloSettingSection.mute => AppGlyphs.gavel,
        PtiloSettingSection.network => AppGlyphs.networkCheck,
        PtiloSettingSection.download => AppGlyphs.download,
        PtiloSettingSection.booruSources => AppGlyphs.apps,
        PtiloSettingSection.permissions => AppGlyphs.shield,
        PtiloSettingSection.diagnostics => AppGlyphs.bug,
        PtiloSettingSection.fushiMedia => AppGlyphs.play,
        PtiloSettingSection.backup => AppGlyphs.cloudSync,
        PtiloSettingSection.about => AppGlyphs.info,
      };

  static const _visualSections = {
    PtiloSettingSection.cards,
    PtiloSettingSection.theme,
    PtiloSettingSection.appearance,
    PtiloSettingSection.navigation,
    PtiloSettingSection.pulseHub,
    PtiloSettingSection.reader,
    PtiloSettingSection.browse,
    PtiloSettingSection.quickReview,
    PtiloSettingSection.stackReview,
  };

  @override
  void initState() {
    super.initState();
    _ownedStore = PtiloSettingsStore(client: widget.controller.client);
    if (!_store.hydrated) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted && !_store.hydrated) {
          _store.hydrate();
        }
      });
    }
  }

  @override
  void dispose() {
    _searchController.dispose();
    _sectionName.dispose();
    _compactDetail.dispose();
    if (widget.settingsStore == null) {
      _ownedStore.dispose();
    }
    super.dispose();
  }

  void _selectSection(PtiloSettingSection section, {required bool isCompact}) {
    setState(() {
      _selectedSection = section;
      if (isCompact) {
        _showDetailOnCompact = true;
      }
    });
  }

  void _selectSearchHit(
    VenireSettingSearchHit<PtiloSettingSection> hit, {
    required bool isCompact,
  }) {
    _selectSection(hit.categoryId, isCompact: isCompact);
    final targetSectionId =
        hit.sectionId ??
        (hit.isFieldHit ? '${hit.categoryId.name}.schema' : '');
    if (targetSectionId.isNotEmpty ||
        (hit.entryId != null && hit.entryId!.isNotEmpty)) {
      requestVenireSettingSectionJump(
        pageId: hit.categoryId.name,
        sectionId: targetSectionId,
        entryId: hit.entryId,
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final width = VenireViewportScope.widthOf(context);
    final isManualOverride = VenireViewportScope.isManualOverrideOf(context);
    final isCompact = isManualOverride
        ? VenireViewportScope.isCompactOf(context)
        : width < 640;
    final isTablet = !isCompact && width < 1080;
    final scheme = Theme.of(context).colorScheme;

    return VenireExpressiveThemeBridge(
      child: ListenableBuilder(
        listenable: Listenable.merge([widget.controller, _store]),
        builder: (context, _) {
          final categoryPane = KeyedSubtree(
            key: _categoryKey,
            child: _buildCategoryPane(context, isCompact: isCompact),
          );
          final detailPane = KeyedSubtree(
            key: _detailKey,
            child: _buildDetailPane(
              context,
              onCompactBack: isCompact
                  ? () => setState(() => _showDetailOnCompact = false)
                  : null,
            ),
          );

          if (isCompact) {
            final reduceMotion = _store.boolValue(
              'appearance.reducedMotion',
              false,
            );
            final interceptBack =
                _showDetailOnCompact &&
                widget.allowSystemBack &&
                !PtiloCoveredSurfaceBackScope.coveredOf(context) &&
                TickerMode.valuesOf(context).enabled;
            return PopScope(
              canPop: !interceptBack,
              onPopInvokedWithResult: (didPop, _) {
                if (!didPop && interceptBack) {
                  PtiloNestedBackScope.consume(context);
                  setState(() => _showDetailOnCompact = false);
                }
              },
              child: Material(
                key: const ValueKey('ptilo_settings_screen'),
                color: _showDetailOnCompact
                    ? ptiloSettingsPaneBackground(scheme)
                    : scheme.surfaceContainerLow,
                child: VenireRetainedTabSwitcher(
                  index: _showDetailOnCompact ? 1 : 0,
                  reduceMotion: reduceMotion,
                  children: [
                    ExcludeFocus(
                      key: const ValueKey('settings_compact_home'),
                      excluding: _showDetailOnCompact,
                      child: categoryPane,
                    ),
                    ExcludeFocus(
                      key: ValueKey(
                        'settings_compact_detail_${_selectedSection.name}',
                      ),
                      excluding: !_showDetailOnCompact,
                      child: detailPane,
                    ),
                  ],
                ),
              ),
            );
          }

          final collapsed = _bentoCollapsed;
          final reduceMotion = _store.boolValue(
            'appearance.reducedMotion',
            false,
          );
          final sidebarMotion = context.venireMotionRole(
            VenireMotionRole.navWorkspace,
          );
          return Material(
            key: const ValueKey('ptilo_settings_screen'),
            color: scheme.surfaceContainerLow,
            child: Row(
              children: [
                AnimatedContainer(
                  key: const ValueKey('ptilo_settings_category_pane'),
                  duration: reduceMotion
                      ? Duration.zero
                      : sidebarMotion.duration,
                  curve: sidebarMotion.curve,
                  width: collapsed ? 76 : (isTablet ? 316 : 372),
                  child: Material(
                    color: scheme.surfaceContainerLow,
                    clipBehavior: Clip.hardEdge,
                    child: collapsed
                        ? _buildCollapsedRail(context)
                        : categoryPane,
                  ),
                ),
                Expanded(
                  child: Material(
                    color: ptiloSettingsPaneBackground(scheme),
                    // 限宽交给详情 scaffold 逐项处理：阅读列 600，舞台型子项可放宽
                    child: detailPane,
                  ),
                ),
              ],
            ),
          );
        },
      ),
    );
  }

  Widget _buildCategoryPane(BuildContext context, {required bool isCompact}) {
    final matches = _searchQuery.trim().isEmpty
        ? const <VenireSettingSearchHit<PtiloSettingSection>>[]
        : ptiloSearchSettings(context, _searchQuery);
    final hasFloatingWindowControls =
        widget.onMinimizeBubble != null ||
        widget.onCloseBubble != null ||
        widget.onToggleFloating != null;
    final titleWidget = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        const PtiloPageBadge(PtiloTopBarPageIds.settings),
        const SizedBox(width: 8),
        Flexible(
          child: Text(
            t.ptilo.settings,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.headlineMedium?.copyWith(
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
        if (_store.loading) ...[
          const SizedBox(width: 8),
          const SizedBox(
            width: 16,
            height: 16,
            child: FittedBox(child: M3EProgressIndicator.circular()),
          ),
        ],
      ],
    );
    final showBrandBar = isCompact && !widget.isFloatingWindow;
    final popOutBubbleSpec =
        !hasFloatingWindowControls && widget.onPopOutToBubble != null
        ? PtiloHeaderActionSpec(
            id: 'popOutBubble',
            key: const ValueKey('special_panel_pop_out_bubble'),
            label: t.ptilo.pop_out_to_bubble,
            tooltip: t.ptilo.pop_out_to_bubble,
            icon: GlyphIcon(AppGlyphs.apps, size: showBrandBar ? 17 : 18),
            onPressed: widget.onPopOutToBubble,
          )
        : null;
    final extraTopBarSpecs = <PtiloHeaderActionSpec>[
      if (showBrandBar && popOutBubbleSpec != null) popOutBubbleSpec,
    ];
    final pageActionSpecs = <PtiloHeaderActionSpec>[
      if (!isCompact)
        PtiloHeaderActionSpec(
          id: 'collapseBento',
          key: const ValueKey('ptilo_settings_bento_toggle'),
          label: t.ptilo.collapse,
          tooltip: t.ptilo.settings,
          icon: const VenireAutoGlyphIcon.fromIconData(
            Icons.menu_open_rounded,
            size: 18,
          ),
          onPressed: _toggleBentoCollapsed,
        ),
      if (!showBrandBar && popOutBubbleSpec != null) popOutBubbleSpec,
    ];

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 14, 16, 8),
          child: PtiloTopBarPageHost<void>(
            pageId: PtiloTopBarPageIds.settings,
            settingsStore: _store,
            brandTitle: t.ptilo.settings,
            showBrandBar: showBrandBar,
            showControlRow:
                pageActionSpecs.isNotEmpty || hasFloatingWindowControls,
            showBackButton: widget.showBackButton,
            onBack: widget.onBack,
            brandLeading: titleWidget,
            desktopLeading: showBrandBar
                ? null
                : Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: PtiloWorkspaceTitleAnchor(child: titleWidget),
                  ),
            desktopTrailing: hasFloatingWindowControls
                ? PtiloSpecialPanelBubbleActions(
                    onPopOutToBubble: widget.onPopOutToBubble,
                    onMinimizeBubble: widget.onMinimizeBubble,
                    onCloseBubble: widget.onCloseBubble,
                    onToggleFloating: widget.onToggleFloating,
                    isFloating: widget.isFloatingWindow,
                  )
                : null,
            topBarBubble: widget.topBarBubble,
            onSync: widget.onSync,
            onOpenSearch: widget.onOpenSearch,
            onSubmitSearch: widget.onSubmitSearch,
            onOpenQuickReview: widget.onOpenQuickReview,
            extraTopBarSpecs: extraTopBarSpecs,
            pageActionSpecs: pageActionSpecs,
          ),
        ),
        // 统一设置 kit 胶囊全局搜索框（支持多词检索分类、二级分组与全量 Schema 字段）
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 2, 16, 8),
          child: VenireSettingSearchBar(
            searchKey: const ValueKey('ptilo_settings_search_input'),
            controller: _searchController,
            query: _searchQuery,
            hintText: t.ptilo.search_settings_theme_frame_webdav_gestures,
            clearTooltip: t.ptilo.clear_settings_search,
            onChanged: (v) => setState(() => _searchQuery = v),
            onSubmitted: (_) {
              if (matches.isNotEmpty) {
                _selectSearchHit(matches.first, isCompact: isCompact);
              }
            },
          ),
        ),
        Expanded(
          child: _searchQuery.trim().isNotEmpty
              ? VenireSettingSearchResultsList<PtiloSettingSection>(
                  listKey: const ValueKey('ptilo_settings_search_results'),
                  hits: matches,
                  emptyText: t.ptilo
                      .no_settings_item_matching_searchquery_found(
                        ph1: _searchQuery,
                      ),
                  itemKeyBuilder: (hit, idx) => ValueKey(
                    'settings_search_hit_${hit.categoryId.name}_$idx',
                  ),
                  onSelectHit: (hit) =>
                      _selectSearchHit(hit, isCompact: isCompact),
                )
              : PtiloSettingsBentoHome(
                  controller: widget.controller,
                  settingsStore: _store,
                  selectedSection: _selectedSection,
                  showSelectionHighlight: !isCompact,
                  onSelectSection: (sec) =>
                      _selectSection(sec, isCompact: isCompact),
                ),
        ),
      ],
    );
  }

  Widget _buildDetailPane(
    BuildContext context, {
    required VoidCallback? onCompactBack,
  }) {
    _visitedSections.add(_selectedSection);
    return VenireRetainedTabSwitcher(
      index: _visitedSections.toList().indexOf(_selectedSection),
      reduceMotion: _store.boolValue('appearance.reducedMotion', false),
      children: [
        for (final section in _visitedSections)
          ExcludeFocus(
            excluding: section != _selectedSection,
            child: VenireFeatureFaultBoundary(
              key: ValueKey(section),
              featureId: 'ptilo.settings.${section.name}',
              fallbackBuilder: (context, retry) => ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  PtiloSettingsPaneHeader(
                    section: section,
                    onBack: onCompactBack,
                  ),
                  VenireErrorState(title: t.ptilo.load_failed, onRetry: retry),
                ],
              ),
              child: _visualSections.contains(section)
                  ? PtiloVisualSettingsDetailPane(
                      key: ValueKey('visual_${section.name}'),
                      section: section,
                      controller: widget.controller,
                      settingsStore: _store,
                      sidebarExpanded: widget.sidebarExpanded,
                      onToggleSidebarExpanded: widget.onToggleSidebarExpanded,
                      onBack: onCompactBack,
                    )
                  : PtiloSystemSettingsDetailPane(
                      key: ValueKey('system_${section.name}'),
                      section: section,
                      controller: widget.controller,
                      settingsStore: _store,
                      onBack: onCompactBack,
                      onSelectSection: (sec) =>
                          _selectSection(sec, isCompact: onCompactBack != null),
                    ),
            ),
          ),
      ],
    );
  }
}
