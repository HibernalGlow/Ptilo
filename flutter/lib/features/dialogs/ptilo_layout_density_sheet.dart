import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

IconData _layoutModeIcon(PtiloFeedLayoutMode mode) => switch (mode) {
  PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
  PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
  PtiloFeedLayoutMode.stream => Icons.view_agenda_rounded,
};

IconData _cardInfoStyleIcon(PtiloCardInfoStyle style) => switch (style) {
  PtiloCardInfoStyle.overlay => Icons.layers_rounded,
  PtiloCardInfoStyle.below => Icons.view_day_rounded,
  PtiloCardInfoStyle.minimal => Icons.image_outlined,
};

IconData _cardAspectIcon(PtiloCardAspectMode aspect) => switch (aspect) {
  PtiloCardAspectMode.masonry => Icons.auto_awesome_mosaic_rounded,
  PtiloCardAspectMode.square => Icons.crop_square_rounded,
  PtiloCardAspectMode.portrait => Icons.crop_portrait_rounded,
  PtiloCardAspectMode.landscape => Icons.crop_landscape_rounded,
};

IconData _densityIcon(int offset) => switch (offset) {
  -1 => Icons.view_cozy_outlined,
  0 => Icons.grid_view_rounded,
  1 => Icons.apps_rounded,
  _ => Icons.view_comfy_rounded,
};

/// 1:1 复刻原版长按布局切换按钮弹出的密度、信息栏风格与多图轮播设置面板，
/// 按 Material 3 Expressive 规范升级：分组标题 + 全图标连接组 + 分段弹簧开关列表。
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
      builder: (context, _) {
        final toggles = <VenireSettingToggle>[
          VenireSettingToggle(
            title: t
                .ptilo
                .horizontal_carousel_inside_multi_artwork_cards_espresso_carousel,
            description: ptiloL10n(
              context,
              '多图作品在卡片内支持直接横向滑动预览',
              'Swipe horizontally inside multi-page artwork cards',
            ),
            leading: VenireTonalIconBadge(
              active: controller.masonryMultiImageCarousel,
              child: GlyphIcon(
                AppGlyphs.photos,
                fill: controller.masonryMultiImageCarousel ? 1.0 : 0.0,
                size: 18,
                color: VenireTonalIconBadge.foregroundColorOf(
                  context,
                  active: controller.masonryMultiImageCarousel,
                ),
              ),
            ),
            value: controller.masonryMultiImageCarousel,
            onChanged: controller.setMasonryMultiImageCarousel,
          ),
          VenireSettingToggle(
            title: ptiloL10n(
              context,
              '卡片拖动跟随动效',
              'Card Drag Follow Motion',
            ),
            description: ptiloL10n(
              context,
              '关闭后卡片不再随指针拖动缩放位移',
              'Off: cards stop swelling and following the pointer',
            ),
            leading: VenireTonalIconBadge(
              active: controller.cardDragFollow,
              child: VenireAutoGlyphIcon.fromIconData(
                Icons.touch_app_rounded,
                size: 18,
                color: VenireTonalIconBadge.foregroundColorOf(
                  context,
                  active: controller.cardDragFollow,
                ),
              ),
            ),
            value: controller.cardDragFollow,
            onChanged: controller.setCardDragFollow,
          ),
        ];

        return SingleChildScrollView(
          controller: scrollController,
          padding: const EdgeInsets.fromLTRB(16, 4, 16, 20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              VenireSheetSectionHeader(
                title: ptiloL10n(context, '布局模式', 'Layout Mode'),
              ),
              const SizedBox(height: 8),
              ConnectedButtonGroup.singleSelect<PtiloFeedLayoutMode>(
                equalWidth: true,
                size: ConnectedButtonSize.s,
                selected: controller.layoutMode.normalized,
                onChanged: controller.setLayoutMode,
                options: [
                  for (final mode in PtiloFeedLayoutMode.selectable)
                    ConnectedButtonOption<PtiloFeedLayoutMode>(
                      value: mode,
                      icon: VenireAutoGlyphIcon.fromIconData(
                        _layoutModeIcon(mode),
                        size: 16,
                      ),
                      label: Text(mode.label, maxLines: 1),
                    ),
                ],
              ),
              const SizedBox(height: 16),
              VenireSheetSectionHeader(
                title: ptiloL10n(context, '信息栏风格', 'Card Info Style'),
              ),
              const SizedBox(height: 8),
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
                        icon: VenireAutoGlyphIcon.fromIconData(
                          _cardInfoStyleIcon(style),
                          size: 16,
                        ),
                        label: Text(style.label, maxLines: 1),
                      ),
                  ],
                ),
              ),
              const SizedBox(height: 16),
              VenireSheetSectionHeader(
                title: ptiloL10n(context, '封面比例', 'Card Aspect'),
              ),
              const SizedBox(height: 8),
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
                        icon: VenireAutoGlyphIcon.fromIconData(
                          _cardAspectIcon(aspect),
                          size: 16,
                        ),
                        label: Text(aspect.label, maxLines: 1),
                      ),
                  ],
                ),
              ),
              const SizedBox(height: 16),
              VenireSheetSectionHeader(title: t.ptilo.column_density),
              const SizedBox(height: 8),
              SingleChildScrollView(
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
                        icon: VenireAutoGlyphIcon.fromIconData(
                          _densityIcon(val),
                          size: 16,
                        ),
                        label: Text(label, maxLines: 1),
                      ),
                  ],
                ),
              ),
              const SizedBox(height: 18),
              VenireSheetSectionHeader(
                title: ptiloL10n(context, '交互与动效', 'Interactions & Motion'),
              ),
              const SizedBox(height: 8),
              VenireSettingsToggleList(toggles: toggles),
            ],
          ),
        );
      },
    ),
  );
}
