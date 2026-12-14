import 'package:flutter/material.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_diagnostics/venire_diagnostics.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/reactions/ptilo_reaction_wheel_settings_section.dart';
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
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_model.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_settings_panes_visual_reading.dart';
part 'ptilo_settings_panes_visual_quick_review.dart';
part 'ptilo_settings_panes_visual_theme.dart';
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
  List<Key> get _jumpKeys => List<Key>.generate(
    5,
    (index) => ValueKey('ptilo_visual_jump_${widget.section.name}_$index'),
    growable: false,
  );

  PtiloWorkspaceController get controller => widget.controller;
  PtiloSettingsStore get settingsStore => widget.settingsStore;
  bool get sidebarExpanded => widget.sidebarExpanded;
  VoidCallback get onToggleSidebarExpanded => widget.onToggleSidebarExpanded;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final declaredSections = ptiloSettingSubsectionsFor(
      context,
      widget.section,
    );

    final children = switch (widget.section) {
      PtiloSettingSection.cards => _buildCardsPane(),
      PtiloSettingSection.theme => _buildThemePane(context),
      PtiloSettingSection.appearance => _buildAppearancePane(context),
      PtiloSettingSection.navigation => [
        VenireSettingsWideSlot(
          child: PtiloNavigationLiveStage(
            settingsStore: settingsStore,
            sidebarExpanded: sidebarExpanded,
            onToggleSidebarExpanded: onToggleSidebarExpanded,
          ),
        ),
      ],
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
      VenireSettingsWideSlot(
        child: PtiloReactionWheelSettingsSection(
          settingsStore: settingsStore,
        ),
      ),
    ];
  }
}
