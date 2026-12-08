import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_bento_home.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_system.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_visual.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_structural_back_policy.dart';
import 'package:ptilo_flutter/workspace/ptilo_special_panel_bubble_actions.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版 `PtiloSettingsScreen.kt`：
/// - 桌面/平板采用 List-Detail 双栏骨架（左侧 316/372dp 全局搜索框 + Bento 视觉首页，右侧 `AnimatedSwitcher` 渲染 17 个分区详情页）；
/// - 手机端自动切为单栏进出导航，带二级返回按钮；
/// - 所有设置项通过 `PtiloSettingsStore` 真实读写 Kotlin 后端（`settings.get/set/export/import`）。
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

class _PtiloSettingsViewState extends State<PtiloSettingsView> {
  late final PtiloSettingsStore _ownedStore;
  late PtiloSettingSection _selectedSection;
  bool _showDetailOnCompact = false;
  final TextEditingController _searchController = TextEditingController();
  String _searchQuery = '';

  PtiloSettingsStore get _store => widget.settingsStore ?? _ownedStore;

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
    _selectedSection = widget.initialSection;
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
          final categoryPane = _buildCategoryPane(
            context,
            isCompact: isCompact,
          );
          final detailPane = _buildDetailPane(
            context,
            onCompactBack: isCompact
                ? () => setState(() => _showDetailOnCompact = false)
                : null,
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
                child: VenireStateSwitcher(
                  expand: true,
                  reverse: !_showDetailOnCompact,
                  duration: reduceMotion ? Duration.zero : null,
                  child: KeyedSubtree(
                    key: ValueKey(
                      _showDetailOnCompact
                          ? 'settings_compact_detail_${_selectedSection.name}'
                          : 'settings_compact_home',
                    ),
                    child: _showDetailOnCompact ? detailPane : categoryPane,
                  ),
                ),
              ),
            );
          }

          return Material(
            key: const ValueKey('ptilo_settings_screen'),
            color: scheme.surfaceContainerLow,
            child: Row(
              children: [
                SizedBox(
                  width: isTablet ? 316 : 372,
                  child: Material(
                    color: scheme.surfaceContainerLow,
                    child: categoryPane,
                  ),
                ),
                Expanded(
                  child: Material(
                    color: ptiloSettingsPaneBackground(scheme),
                    child: Align(
                      alignment: Alignment.topCenter,
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(
                          maxWidth: ptiloSettingsPaneMaxWidth,
                        ),
                        child: detailPane,
                      ),
                    ),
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
    final scheme = Theme.of(context).colorScheme;
    final matches = _searchQuery.trim().isEmpty
        ? const <PtiloSettingSearchEntry>[]
        : kPtiloSettingSearchIndex
              .where((e) => e.matches(_searchQuery))
              .toList(growable: false);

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
                  icon: const Icon(Icons.arrow_back_rounded, size: 18),
                  tooltip: t.ptilo.back,
                ),
                const SizedBox(width: 8),
              ],
              Expanded(
                child: Text(
                  t.ptilo.settings,
                  style: Theme.of(context).textTheme.headlineMedium
                      ?.copyWith(fontWeight: FontWeight.w800),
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
        // Expressive 胶囊全局设置搜索框
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 2, 16, 8),
          child: SearchBar(
            key: const ValueKey('ptilo_settings_search_input'),
            controller: _searchController,
            onChanged: (v) => setState(() => _searchQuery = v),
            hintText: t.ptilo.search_settings_theme_frame_webdav_gestures,
            constraints: const BoxConstraints(minHeight: 42, maxHeight: 42),
            elevation: const WidgetStatePropertyAll(0),
            backgroundColor: WidgetStatePropertyAll(
              scheme.surfaceContainerHigh,
            ),
            textStyle: WidgetStatePropertyAll(
              Theme.of(context).textTheme.bodyMedium,
            ),
            leading: Icon(
              Icons.search_rounded,
              size: 18,
              color: scheme.onSurfaceVariant,
            ),
            trailing: [
              if (_searchQuery.isNotEmpty)
                IconButton(
                  tooltip: t.ptilo.clear_settings_search,
                  onPressed: () {
                    _searchController.clear();
                    setState(() => _searchQuery = '');
                  },
                  icon: const Icon(Icons.close_rounded, size: 16),
                ),
            ],
          ),
        ),
        Expanded(
          child: _searchQuery.trim().isNotEmpty
              ? M3EList.scrollable(
                  key: const ValueKey('ptilo_settings_search_results'),
                  listPadding: const EdgeInsets.fromLTRB(16, 4, 16, 96),
                  itemCount: matches.length,
                  emptyBuilder: Padding(
                    padding: const EdgeInsets.symmetric(
                      vertical: 20,
                      horizontal: 24,
                    ),
                    child: Text(
                      t.ptilo.no_settings_item_matching_searchquery_found(
                        ph1: _searchQuery,
                      ),
                      style: TextStyle(color: scheme.onSurfaceVariant),
                    ),
                  ),
                  onTap: (idx) => _selectSection(
                    matches[idx].section,
                    isCompact: isCompact,
                  ),
                  itemBuilder: (context, idx) {
                    final entry = matches[idx];
                    return M3EListItem(
                      key: ValueKey(
                        'settings_search_hit_${entry.section.name}_$idx',
                      ),
                      leading: Icon(entry.section.icon),
                      headline: entry.title,
                      supportingText: entry.description,
                      trailingText: entry.section.title,
                    );
                  },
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
    final child = _visualSections.contains(_selectedSection)
        ? PtiloVisualSettingsDetailPane(
            key: ValueKey('visual_${_selectedSection.name}'),
            section: _selectedSection,
            controller: widget.controller,
            settingsStore: _store,
            sidebarExpanded: widget.sidebarExpanded,
            onToggleSidebarExpanded: widget.onToggleSidebarExpanded,
            onBack: onCompactBack,
          )
        : PtiloSystemSettingsDetailPane(
            key: ValueKey('system_${_selectedSection.name}'),
            section: _selectedSection,
            controller: widget.controller,
            settingsStore: _store,
            onBack: onCompactBack,
            onSelectSection: (sec) =>
                _selectSection(sec, isCompact: onCompactBack != null),
          );

    final reduceMotion = _store.boolValue('appearance.reducedMotion', false);
    return VenireStateSwitcher(
      expand: true,
      duration: reduceMotion ? Duration.zero : null,
      child: child,
    );
  }
}
