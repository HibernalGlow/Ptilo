import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版长按布局切换按钮弹出的密度、信息栏风格与多图轮播设置面板，
/// 底层接入 VenireAdaptiveSheet（手机端 FlClash SnapSheetRoute 弹性停靠，
/// 桌面/平板端 FlClash ModalSideSheetRoute 右侧滑出）。
Future<void> showPtiloLayoutDensitySheet(
  BuildContext context,
  PtiloWorkspaceController controller,
) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    title: t
        .ptilo
        .waterfall_layout_card_appearance_1_1_replica_of_the_original_long_press_density_panel,
    fitsContent: true,
    builder: (ctx, scrollController) => ListenableBuilder(
      listenable: controller,
      builder: (context, _) => SingleChildScrollView(
        controller: scrollController,
        padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: ConnectedButtonGroup.singleSelect<PtiloFeedLayoutMode>(
                size: ConnectedButtonSize.s,
                selected: controller.layoutMode.normalized,
                onChanged: controller.setLayoutMode,
                options: [
                  for (final mode in PtiloFeedLayoutMode.selectable)
                    ConnectedButtonOption<PtiloFeedLayoutMode>(
                      value: mode,
                      label: Text(mode.label),
                    ),
                ],
              ),
            ),
            const SizedBox(height: 10),
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: ConnectedButtonGroup.singleSelect<PtiloCardInfoStyle>(
                size: ConnectedButtonSize.s,
                selected: controller.cardInfoStyle,
                onChanged: controller.setCardInfoStyle,
                options: [
                  for (final style in PtiloCardInfoStyle.values)
                    ConnectedButtonOption<PtiloCardInfoStyle>(
                      value: style,
                      label: Text(style.label),
                    ),
                ],
              ),
            ),
            const SizedBox(height: 10),
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: ConnectedButtonGroup.singleSelect<PtiloCardAspectMode>(
                size: ConnectedButtonSize.s,
                selected: controller.cardAspectMode,
                onChanged: controller.setCardAspectMode,
                options: [
                  for (final aspect in PtiloCardAspectMode.values)
                    ConnectedButtonOption<PtiloCardAspectMode>(
                      value: aspect,
                      label: Text(aspect.label),
                    ),
                ],
              ),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Text(t.ptilo.column_density),
                const SizedBox(width: 8),
                Expanded(
                  child: SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child: ConnectedButtonGroup.singleSelect<int>(
                      size: ConnectedButtonSize.s,
                      selected: controller.densityOffset,
                      onChanged: controller.setDensityOffset,
                      options: [
                        for (final (label, val) in [
                          (t.ptilo.loose, -1),
                          (t.ptilo.comfortable, 0),
                          (t.ptilo.compact, 1),
                          (t.ptilo.ultra_dense, 2),
                        ])
                          ConnectedButtonOption<int>(
                            value: val,
                            label: Text(label),
                          ),
                      ],
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 6),
            VenireSwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(
                t
                    .ptilo
                    .horizontal_carousel_inside_multi_artwork_cards_espresso_carousel,
              ),
              value: controller.masonryMultiImageCarousel,
              onChanged: controller.setMasonryMultiImageCarousel,
            ),
            VenireSwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(
                ptiloL10n(
                  context,
                  '卡片拖动跟随动效',
                  'Card Drag Follow Motion',
                ),
              ),
              subtitle: Text(
                ptiloL10n(
                  context,
                  '关闭后卡片不再随指针拖动缩放位移',
                  'Off: cards stop swelling and following the pointer',
                ),
              ),
              value: controller.cardDragFollow,
              onChanged: controller.setCardDragFollow,
            ),
          ],
        ),
      ),
    ),
  );
}
