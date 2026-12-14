import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_side_detail/venire_side_detail.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 详情页图片加载边框动画设置键。
const String kPtiloDetailImageLoadFrameEnabledKey =
    'appearance.detailImageLoadFrameEnabled';
const String kPtiloDetailImageLoadFrameStyleKey =
    'appearance.detailImageLoadFrameStyle';
const String kPtiloDetailImageLoadFrameCenterIndicatorKey =
    'appearance.detailImageLoadFrameCenterIndicator';
const String kPtiloDetailImageLoadFrameIndicatorStyleKey =
    'appearance.detailImageLoadFrameIndicatorStyle';
const String kPtiloDetailImageLoadFrameShowPercentageKey =
    'appearance.detailImageLoadFrameShowPercentage';

/// 从 [PtiloSettingsStore] 读取详情页图片加载边框动画配置。
VenireImageLoadFrameConfig loadPtiloImageLoadFrameConfig(
  PtiloSettingsStore? store,
) {
  if (store == null) return const VenireImageLoadFrameConfig();
  final enabled = store.boolValue(kPtiloDetailImageLoadFrameEnabledKey, true);
  final style = switch (store.stringValue(
    kPtiloDetailImageLoadFrameStyleKey,
    'auto',
  )) {
    'energy' => VenireImageLoadFrameStyle.energy,
    'expressive' => VenireImageLoadFrameStyle.expressive,
    'static' => VenireImageLoadFrameStyle.staticBorder,
    _ => VenireImageLoadFrameStyle.auto,
  };
  final showCenter = store.boolValue(
    kPtiloDetailImageLoadFrameCenterIndicatorKey,
    true,
  );
  final indicatorStyle = switch (store.stringValue(
    kPtiloDetailImageLoadFrameIndicatorStyleKey,
    '',
  )) {
    'wavy_ring' => VenireImageLoadIndicatorStyle.wavyAndCircularPercent,
    'wavy' => VenireImageLoadIndicatorStyle.wavyBar,
    'circular' => VenireImageLoadIndicatorStyle.circularRing,
    'percent' => VenireImageLoadIndicatorStyle.percentOnly,
    'morph' => VenireImageLoadIndicatorStyle.morphShape,
    _ => VenireImageLoadIndicatorStyle.wavyRing,
  };
  final showPercentage = store.boolValue(
    kPtiloDetailImageLoadFrameShowPercentageKey,
    true,
  );
  return VenireImageLoadFrameConfig(
    enabled: enabled,
    style: style,
    showCenterIndicator: showCenter,
    indicatorStyle: indicatorStyle,
    showPercentage: showPercentage,
  );
}

/// 将 [VenireImageLoadFrameStyle] 编码为持久化字符串。
String encodePtiloImageLoadFrameStyle(VenireImageLoadFrameStyle style) =>
    switch (style) {
      VenireImageLoadFrameStyle.auto => 'auto',
      VenireImageLoadFrameStyle.energy => 'energy',
      VenireImageLoadFrameStyle.expressive => 'expressive',
      VenireImageLoadFrameStyle.staticBorder => 'static',
    };

/// 将 [VenireImageLoadIndicatorStyle] 编码为持久化字符串。
String encodePtiloImageLoadIndicatorStyle(
  VenireImageLoadIndicatorStyle style,
) => switch (style) {
  VenireImageLoadIndicatorStyle.wavyRing => 'circular_wavy',
  VenireImageLoadIndicatorStyle.wavyAndCircularPercent => 'wavy_ring',
  VenireImageLoadIndicatorStyle.wavyBar => 'wavy',
  VenireImageLoadIndicatorStyle.circularRing => 'circular',
  VenireImageLoadIndicatorStyle.percentOnly => 'percent',
  VenireImageLoadIndicatorStyle.morphShape => 'morph',
};

/// 从 [PtiloSettingsStore] 读取多图缩略条外观配置（对齐 `showPtiloThumbnailBarCustomizeDialog`）。
VenireThumbnailBarSettings loadPtiloThumbnailBarSettings(
  PtiloSettingsStore? store,
) {
  if (store == null) return const VenireThumbnailBarSettings();
  final pos = store.stringValue('appearance.thumbnailCounterPos', 'right');
  final containerStyle = store.stringValue(
    'appearance.thumbnailContainerStyle',
    'capsule',
  );
  final itemShape = store.stringValue('appearance.thumbnailItemShape', 'morph');
  final thumbSize = store
      .intValue('appearance.thumbnailBaseSizeDp', 40)
      .toDouble()
      .clamp(32.0, 56.0);
  final visibleCount = store.intValue('appearance.thumbnailStripCount', 0);
  final showCounter = store.boolValue('appearance.thumbnailShowCounter', true);

  return VenireThumbnailBarSettings(
    indicatorPosition: pos == 'left'
        ? VenireThumbnailIndicatorPosition.left
        : VenireThumbnailIndicatorPosition.right,
    containerStyle: switch (containerStyle) {
      'card' => VenireThumbnailContainerStyle.roundedCard,
      'glass' => VenireThumbnailContainerStyle.translucentGlass,
      'minimal' => VenireThumbnailContainerStyle.seamlessFlat,
      _ => VenireThumbnailContainerStyle.capsule,
    },
    itemShape: switch (itemShape) {
      'round' => VenireThumbnailItemShape.circle,
      'square' => VenireThumbnailItemShape.roundedSquare,
      _ => VenireThumbnailItemShape.expressiveMorph,
    },
    thumbnailSize: thumbSize,
    maxVisibleThumbnails: visibleCount < 0 ? 0 : visibleCount,
    showPageIndicator: showCounter,
  );
}

/// 详情页图片区域滚轮横向滚动开关（开启时：图片上滚轮横向滚动，图片外滚轮滚动详情页）。
const String kPtiloDetailImageWheelHorizontalScrollKey =
    'appearance.detailImageWheelHorizontalScroll';

/// 读取详情页图片滚轮横向滚动开关（默认开启）。
bool loadPtiloDetailImageWheelHorizontalScroll(PtiloSettingsStore? store) =>
    store?.boolValue(kPtiloDetailImageWheelHorizontalScrollKey, true) ?? true;

/// 详情页单图画布左右滑动切换上一/下一作品开关（默认关闭）。
const String kPtiloDetailSwipeSwitchArtworkKey =
    'appearance.detailSwipeSwitchArtwork';

/// 读取详情页单图左右滑动切换作品开关（默认关闭）。
bool loadPtiloDetailSwipeSwitchArtwork(PtiloSettingsStore? store) =>
    store?.boolValue(kPtiloDetailSwipeSwitchArtworkKey, false) ?? false;

/// 详情页标签卡是否默认按词典分类分组展示（默认开启）。
const String kPtiloDetailTagsGroupByCategoryKey =
    'appearance.detailTagsGroupByCategory';

/// 读取详情页标签卡默认分类分组开关（默认开启）。
bool loadPtiloDetailTagsGroupByCategory(PtiloSettingsStore? store) =>
    store?.boolValue(kPtiloDetailTagsGroupByCategoryKey, true) ?? true;

/// 多图轮播是否启用按滑动距离连续翻多页（默认关闭，滑动一整屏最多翻 1 张）。
const String kPtiloDetailCarouselDistancePagingKey =
    'appearance.detailCarouselDistancePaging';

/// 多图轮播按滑动距离翻页时，每翻 1 张所需滑动距离占视口宽度的百分比（10–100，默认 35）。
const String kPtiloDetailCarouselDistanceThresholdPercentKey =
    'appearance.detailCarouselDistanceThresholdPercent';

/// 读取详情页多图轮播滑动灵敏度与距离翻页配置。
VenireCarouselSwipeConfig loadPtiloDetailCarouselSwipeConfig(
  PtiloSettingsStore? store,
) {
  if (store == null) return const VenireCarouselSwipeConfig();
  final enabled = store.boolValue(
    kPtiloDetailCarouselDistancePagingKey,
    false,
  );
  final percent = store
      .intValue(
        kPtiloDetailCarouselDistanceThresholdPercentKey,
        VenireCarouselSwipeConfig.defaultDistanceThresholdPercent,
      )
      .clamp(
        VenireCarouselSwipeConfig.minDistanceThresholdPercent,
        VenireCarouselSwipeConfig.maxDistanceThresholdPercent,
      );
  return VenireCarouselSwipeConfig(
    distancePaging: enabled,
    distancePerPageFraction: percent / 100.0,
  );
}

/// 从 [PtiloSettingsStore] 读取侧栏多图切换模式、标签位置与图片加载边框配置。
VenireSideDetailConfig loadPtiloSideDetailConfig(
  PtiloSettingsStore? store, {
  required double tabsMinWidth,
}) {
  if (store == null) {
    return VenireSideDetailConfig(tabsMinWidth: tabsMinWidth);
  }
  final mode = switch (store.stringValue('appearance.detailMediaMode', 'auto')) {
    'tabs' => VenireDetailMediaMode.tabs,
    'strip' => VenireDetailMediaMode.strip,
    _ => VenireDetailMediaMode.auto,
  };
  final placement =
      switch (store.stringValue('appearance.detailTabsPlacement', 'overlay')) {
        'outside' => VenireDetailTabsPlacement.outside,
        _ => VenireDetailTabsPlacement.overlay,
      };
  return VenireSideDetailConfig(
    tabsMinWidth: tabsMinWidth,
    mediaMode: mode,
    tabsPlacement: placement,
    imageLoadFrame: loadPtiloImageLoadFrameConfig(store),
    wheelScrollsHorizontally: loadPtiloDetailImageWheelHorizontalScroll(store),
    carouselSwipe: loadPtiloDetailCarouselSwipeConfig(store),
  );
}
