import 'package:flutter/material.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_diagnostics/venire_diagnostics.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/features/detail/ptilo_detail_live_settings_sheet.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_image_load_frame_settings_card.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_presentation.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_virtual_top_bar_settings_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_performance_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_appearance_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_browse_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_composable_setting_widgets.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_cards_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_navigation_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_pulse_hub_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_quick_review_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_reader_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_stack_review_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_theme_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bookmark_novel_download_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_danmaku_shape_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_pulse_qr_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_reader_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_refresh_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_model.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_search_ai_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_spotlight_nav_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/core/ptilo_window_chrome.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_window_chrome.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_topic_dialogs.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_settings_panes_visual_reading.dart';
part 'ptilo_settings_panes_visual_quick_review.dart';
part 'ptilo_settings_panes_visual_nav.dart';
part 'ptilo_settings_panes_visual_theme.dart';
part 'ptilo_settings_panes_visual_theme_dock.dart';
part 'ptilo_settings_panes_visual_appearance.dart';

/// 视觉、交互与阅读类 9 个设置详情面板（1:1 复刻原版 CMP 基线 + 全部写入 `PtiloSettingsStore` → 后端）：
/// `cards` / `theme` / `appearance` / `navigation` / `pulseHub` / `reader` / `browse` / `quickReview` / `stackReview`。
class PtiloVisualSettingsDetailPane extends StatefulWidget {
  const PtiloVisualSettingsDetailPane({
    super.key,
    required this.section,
    required this.controller,
    required this.settingsStore,
    required this.sidebarExpanded,
    required this.onToggleSidebarExpanded,
    this.onBack,
  });

  final PtiloSettingSection section;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final bool sidebarExpanded;
  final VoidCallback onToggleSidebarExpanded;
  final VoidCallback? onBack;

  @override
  State<PtiloVisualSettingsDetailPane> createState() =>
      _PtiloVisualSettingsDetailPaneState();
}

class _PtiloVisualSettingsDetailPaneState
    extends State<PtiloVisualSettingsDetailPane> {
  int _navTabIndex = 0;
  String _navTargetPlatform = 'desktop';
  List<Key> get _jumpKeys => List<Key>.generate(
    5,
    (index) => ValueKey('ptilo_visual_jump_${widget.section.name}_$index'),
    growable: false,
  );

  /// 桌面标题栏档位：从设置表读初值，切换时写回并立即应用到窗口。
  late VenireTitleBarStyle _titleBarStyle =
      resolveVenireTitleBarStyle(
        transparent: settingsStore.boolValue(
          ptiloTransparentTitleBarKey,
          false,
        ),
        fused: settingsStore.boolValue(
          ptiloTransparentTitleBarFusedKey,
          false,
        ),
      );

  Future<void> _setTitleBarStyle(VenireTitleBarStyle style) async {
    if (style == _titleBarStyle) return;
    setState(() => _titleBarStyle = style);
    await VenireWindowChrome.apply(style);
    await persistPtiloTitleBarStyle(
      style,
      setValue: (key, value) => settingsStore.setValue(key, value),
    );
  }

  PtiloWorkspaceController get controller => widget.controller;
  PtiloSettingsStore get settingsStore => widget.settingsStore;
  bool get sidebarExpanded => widget.sidebarExpanded;
  VoidCallback get onToggleSidebarExpanded => widget.onToggleSidebarExpanded;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final declaredSections = ptiloSettingSubsectionsFor(context, widget.section);

    final children = switch (widget.section) {
      PtiloSettingSection.cards => _buildCardsPane(),
      PtiloSettingSection.theme => _buildThemePane(context),
      PtiloSettingSection.appearance => [
        ..._buildAppearancePane(context),
        ...buildPtiloWindowChromeSettings(
          context: context,
          settingsStore: settingsStore,
          current: _titleBarStyle,
          onChanged: _setTitleBarStyle,
        ),
        PtiloPerformanceSettings(store: settingsStore),
      ],
      PtiloSettingSection.navigation => _buildNavigationPane(
        context,
        navTabIndex: _navTabIndex,
        onNavTabChanged: (v) => setState(() => _navTabIndex = v),
        targetPlatform: _navTargetPlatform,
        onTargetPlatformChanged: (v) => setState(() => _navTargetPlatform = v),
      ),
      PtiloSettingSection.pulseHub => _buildPulseHubPane(context),
      PtiloSettingSection.reader => _buildReaderPane(context),
      PtiloSettingSection.browse => _buildBrowsePane(context),
      PtiloSettingSection.quickReview => _buildQuickReviewPane(context),
      PtiloSettingSection.stackReview => _buildStackReviewPane(context),
      _ => const <Widget>[],
    };

    return VenireExpressiveThemeBridge(
      child: PtiloSettingsDetailScrollScaffold(
        section: widget.section,
        scrollViewKey: ValueKey('settings_pane_${widget.section.name}'),
        restorationId: 'section_${widget.section.name}_scroll',
        backgroundColor: ptiloSettingsPaneBackground(scheme),
        anchorKeys: _jumpKeys,
        declaredSections: declaredSections,
        header: PtiloSettingsPaneHeader(
          section: widget.section,
          onBack: widget.onBack,
        ),
        schemaSection: PtiloSchemaSettingsSection(
          title: t.ptilo.section_title_full_advanced_fields(
            ph1: widget.section.titleT,
          ),
          fields: ptiloSettingFieldsForSection(widget.section.name),
          settingsStore: settingsStore,
        ),
        children: children,
      ),
    );
  }

  List<Widget> _buildCardsPane() {
    // 所有画框与卡片设置已按重要度（核心→高频→浏览→质感扩展）由内向外统一纳入 Expressive Bento 实时舞台，
    // 不再重复渲染旧的表单分区与冗余 Tab。
    return [
      VenireSettingsWideSlot(
        child: VenireFeatureFaultBoundary(
          featureId: 'ptilo.settings.cards.live-stage',
          child: Builder(
            builder: (context) => PtiloCardsLiveStage(
              controller: controller,
              settingsStore: settingsStore,
              onPinEntry: (entry) => VenireFeatureFaultBoundary.guardAsync(
                context,
                () => showPtiloPinSettingDialog(
                  context,
                  store: settingsStore,
                  entry: entry,
                ),
              )(),
            ),
          ),
        ),
      ),
    ];
  }
}
