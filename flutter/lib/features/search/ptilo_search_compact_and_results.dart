import 'package:flutter/material.dart';

import '../../shell/ptilo_site_strings.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_search_artist_and_result_slivers.dart';

/// 搜索结果视图布局切换按钮（轻触循环瀑布流 / 网格 / 信息流，长按打开密度面板）。
class PtiloSearchLayoutToggleButton extends StatelessWidget {
  const PtiloSearchLayoutToggleButton({
    super.key,
    required this.layoutMode,
    required this.onCycleLayout,
    this.onOpenLayoutPopover,
    this.compact = false,
  });

  final PtiloFeedLayoutMode layoutMode;
  final VoidCallback onCycleLayout;
  final void Function(Rect? Function() anchorOf)? onOpenLayoutPopover;
  final bool compact;

  IconData _iconFor(PtiloFeedLayoutMode mode) => switch (mode) {
    PtiloFeedLayoutMode.masonry => Icons.dashboard_outlined,
    PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
    PtiloFeedLayoutMode.stream => Icons.view_agenda_outlined,
  };

  @override
  Widget build(BuildContext context) {
    void openPopover() => onOpenLayoutPopover!(() {
      final box = context.findRenderObject() as RenderBox?;
      if (box == null || !box.hasSize) return null;
      return box.localToGlobal(Offset.zero) & box.size;
    });
    if (compact) {
      final scheme = Theme.of(context).colorScheme;
      return Tooltip(
        message: siteStrings(context).layoutDensity,
        child: Material(
          key: const ValueKey('ptilo_search_layout_toggle_btn'),
          color: Colors.transparent,
          shape: RoundedSuperellipseBorder(
            borderRadius: BorderRadius.circular(10),
          ),
          clipBehavior: Clip.antiAlias,
          child: InkWell(
            onTap: onCycleLayout,
            onLongPress: onOpenLayoutPopover == null ? null : openPopover,
            child: SizedBox.square(
              dimension: 32,
              child: Center(
                child: Icon(
                  _iconFor(layoutMode),
                  size: 18,
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
          ),
        ),
      );
    }
    return VenireActionIconButton(
      key: const ValueKey('ptilo_search_layout_toggle_btn'),
      tooltip: siteStrings(context).layoutDensity,
      icon: Icon(_iconFor(layoutMode)),
      onPressed: onCycleLayout,
      onLongPress: onOpenLayoutPopover == null ? null : openPopover,
    );
  }
}
