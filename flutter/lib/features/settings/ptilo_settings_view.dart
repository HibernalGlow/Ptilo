import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';

import 'package:venire_design_system/venire_design_system.dart';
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
import 'package:ptilo_flutter/workspace/ptilo_special_panel_bubble_actions.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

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
    this.showBackButton = false,
    this.onBack,
    this.allowSystemBack = true,
    this.onPopOutToBubble,
    this.onMinimizeBubble,
    this.onCloseBubble,
    this.onToggleFloating,
    this.isFloatingWindow = false,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final bool sidebarExpanded;
  final VoidCallback onToggleSidebarExpanded;
  final PtiloSettingSection initialSection;
  final bool showBackButton;
  final VoidCallback? onBack;
  final bool allowSystemBack;
  final VoidCallback? onPopOutToBubble;
  final VoidCallback? onMinimizeBubble;
  final VoidCallback? onCloseBubble;
  final VoidCallback? onToggleFloating;
  final bool isFloatingWindow;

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

  /// 收起后的图标轨道：保留分区切换，把横向空间让给详情区宽屏舞台。
  Widget _buildCollapsedRail(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      key: const ValueKey('ptilo_settings_collapsed_rail'),
      children: [
        const SizedBox(height: 18),
        IconButton.filledTonal(
          key: const ValueKey('ptilo_settings_bento_toggle'),
          onPressed: _toggleBentoCollapsed,
          tooltip: t.ptilo.settings,
          icon: GlyphIcon(AppGlyphs.sidebar(0), size: 20),
        ),
        const SizedBox(height: 8),
        Expanded(
          child: ListView(
            padding: const EdgeInsets.fromLTRB(10, 4, 10, 110),
            children: [
              for (final sec in PtiloSettingSection.values)
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 3),
                  child: Tooltip(
                    message: sec.titleT,
                    preferBelow: false,
                    child: Material(
                      color: sec == _selectedSection
                          ? scheme.secondaryContainer
                          : Colors.transparent,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(
                          sec == _selectedSection ? 18 : 28,
                        ),
                      ),
                      clipBehavior: Clip.antiAlias,
                      child: InkWell(
                        key: ValueKey('settings_rail_${sec.name}'),
                        onTap: () => _selectSection(sec, isCompact: false),
                        child: SizedBox(
                          height: 48,
                          child: Icon(
                            sec.icon,
                            size: 22,
                            color: sec == _selectedSection
                                ? scheme.onSecondaryContainer
                                : scheme.onSurfaceVariant,
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ],
    );
  }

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
    final isCompact = width < 640;
    final isTablet = width >= 640 && width < 1080;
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
          return Material(
            key: const ValueKey('ptilo_settings_screen'),
            color: scheme.surfaceContainerLow,
            child: Row(
              children: [
                AnimatedContainer(
                  key: const ValueKey('ptilo_settings_category_pane'),
                  duration: reduceMotion
                      ? Duration.zero
                      : const Duration(milliseconds: 280),
                  curve: Curves.easeOutCubic,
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

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 18, 16, 8),
          child: Row(
            children: [
              if (widget.showBackButton && widget.onBack != null) ...[
                IconButton.filledTonal(
                  key: const ValueKey('ptilo_settings_back'),
                  onPressed: widget.onBack,
                  icon: const GlyphIcon(AppGlyphs.arrowBack, size: 18),
                  tooltip: t.ptilo.back,
                ),
                const SizedBox(width: 8),
              ],
              Expanded(
                child: Align(
                  alignment: AlignmentDirectional.centerStart,
                  child: PtiloWorkspaceTitleAnchor(
                    child: Text(
                      t.ptilo.settings,
                      style: Theme.of(context).textTheme.headlineMedium
                          ?.copyWith(fontWeight: FontWeight.w800),
                    ),
                  ),
                ),
              ),
              if (_store.loading)
                const Padding(
                  padding: EdgeInsets.only(right: 8),
                  child: SizedBox(
                    width: 16,
                    height: 16,
                    child: FittedBox(child: M3EProgressIndicator.circular()),
                  ),
                ),
              if (!isCompact)
                IconButton(
                  key: const ValueKey('ptilo_settings_bento_toggle'),
                  onPressed: _toggleBentoCollapsed,
                  tooltip: t.ptilo.settings,
                  icon: const VenireAutoGlyphIcon.fromIconData(
                    Icons.menu_open_rounded,
                    size: 20,
                  ),
                ),
              PtiloSpecialPanelBubbleActions(
                onPopOutToBubble: widget.onPopOutToBubble,
                onMinimizeBubble: widget.onMinimizeBubble,
                onCloseBubble: widget.onCloseBubble,
                onToggleFloating: widget.onToggleFloating,
                isFloating: widget.isFloatingWindow,
              ),
            ],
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
      ],
    );
  }
}
