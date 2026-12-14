import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_tabs_l10n.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 详情自定义设置中的「图片交互」设置卡片（滚轮横滑、单图切作品、多图轮播距离翻页与阈值）。
class PtiloDetailImageInteractionCard extends StatelessWidget {
  const PtiloDetailImageInteractionCard({super.key, required this.store});

  final PtiloSettingsStore store;

  @override
  Widget build(BuildContext context) {
    final carouselSwipe = loadPtiloDetailCarouselSwipeConfig(store);
    final detailTr = context.detailStrings;

    return PtiloSettingsGroupCard(
      title: ptiloL10n(context, '图片交互', 'Image Interaction'),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          PtiloSegmentedSwitchTile(
            tileKey: const ValueKey('detail_live_image_wheel_horizontal'),
            index: 0,
            count: 3,
            icon: Icons.swap_horiz_rounded,
            title: ptiloL10n(
              context,
              '图片上滚轮横向滚动',
              'Horizontal Wheel Scroll on Image',
            ),
            subtitle: ptiloL10n(
              context,
              '开启时，在多图画布上滚动滚轮横向翻页；在图片外仍滚动详情页',
              'Scroll wheel over the image scrolls horizontally; outside scrolls the detail page',
            ),
            value: loadPtiloDetailImageWheelHorizontalScroll(store),
            onChanged: (v) =>
                store.setValue(kPtiloDetailImageWheelHorizontalScrollKey, v),
          ),
          PtiloSegmentedSwitchTile(
            tileKey: const ValueKey('detail_live_swipe_switch_artwork'),
            index: 1,
            count: 3,
            icon: Icons.swipe_rounded,
            title: ptiloL10n(
              context,
              '左右滑动切换作品',
              'Swipe to Switch Artwork',
            ),
            subtitle: ptiloL10n(
              context,
              '开启后，在单图画布上左右滑动可切换上一/下一作品（默认关闭）',
              'Swipe horizontally on a single-page image to switch artworks (off by default)',
            ),
            value: loadPtiloDetailSwipeSwitchArtwork(store),
            onChanged: (v) =>
                store.setValue(kPtiloDetailSwipeSwitchArtworkKey, v),
          ),
          PtiloSegmentedSwitchTile(
            tileKey: const ValueKey('detail_live_carousel_distance_paging'),
            index: 2,
            count: 3,
            icon: Icons.view_carousel_rounded,
            title: detailTr.carouselDistancePaging,
            subtitle: detailTr.carouselDistancePagingHint,
            value: carouselSwipe.distancePaging,
            onChanged: (v) =>
                store.setValue(kPtiloDetailCarouselDistancePagingKey, v),
          ),
          if (carouselSwipe.distancePaging) ...[
            const SizedBox(height: 10),
            PtiloLabeledSliderRow(
              sliderKey: const ValueKey(
                'detail_live_carousel_distance_threshold',
              ),
              label: detailTr.carouselDistanceThreshold,
              valueText: detailTr.carouselDistanceThresholdValue(
                percent: carouselSwipe.distanceThresholdPercent,
              ),
              value: carouselSwipe.distanceThresholdPercent.toDouble(),
              min: VenireCarouselSwipeConfig.minDistanceThresholdPercent
                  .toDouble(),
              max: VenireCarouselSwipeConfig.maxDistanceThresholdPercent
                  .toDouble(),
              divisions: 18,
              minLabel: detailTr.carouselDistanceFast,
              midLabel: detailTr.carouselDistanceDefault,
              maxLabel: detailTr.carouselDistanceOnePerScreen,
              onChanged: (v) => store.setValue(
                kPtiloDetailCarouselDistanceThresholdPercentKey,
                v.round(),
              ),
            ),
          ],
        ],
      ),
    );
  }
}
