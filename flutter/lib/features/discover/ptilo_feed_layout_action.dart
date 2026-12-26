import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 工作区共用布局动作。锚点由顶栏提供，跟随用户的按钮排序。
PtiloHeaderActionSpec ptiloFeedLayoutAction(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String destination,
  PtiloSettingsStore? settingsStore,
  bool showTimeline = true,
}) {
  final mode = controller.layoutModeFor(destination);
  final store = settingsStore ?? PtiloCardSettingsScope.storeOf(context);
  return PtiloHeaderActionSpec(
    id: 'layout',
    key: ValueKey('${destination}_layout_btn'),
    label: t.ptilo.preset_gallery_layout_switch,
    tooltip: t.ptilo.preset_gallery_layout_switch_tooltip,
    icon: Icon(switch (mode) {
      PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
      PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
      PtiloFeedLayoutMode.stream => Icons.view_agenda_rounded,
    }, size: 18),
    onPressed: () =>
        controller.setLayoutModeFor(destination, mode.nextSelectable),
    onLongPressAnchored: (anchorOf) async {
      final activeStore =
          store ?? PtiloSettingsStore(client: controller.client);
      try {
        await showPtiloFeedDensityPopover(
          context: context,
          anchorOf: anchorOf,
          controller: controller,
          store: activeStore,
          destination: destination,
          showTimeline: showTimeline,
        );
      } finally {
        if (store == null) activeStore.dispose();
      }
    },
  );
}
