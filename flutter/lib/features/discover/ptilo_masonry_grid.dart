import 'package:venire_design_system/venire_design_system.dart';

/// 1:1 复刻原版 Ptilo `CardAspectMode` 与瀑布流智能宽高比阻尼算法（`PtiloIllustMasonryCard.kt`）。
enum PtiloCardAspectMode {
  masonry('智能瀑布流', VenireCardAspectMode.masonry),
  square('1:1 方图', VenireCardAspectMode.square),
  portrait('3:4 竖图', VenireCardAspectMode.portrait),
  landscape('4:3 横图', VenireCardAspectMode.landscape);

  const PtiloCardAspectMode(this.label, this.venireMode);
  final String label;
  final VenireCardAspectMode venireMode;
}

/// 1:1 复刻原版 Ptilo `CardInfoStyle`（底部叠层 / 卡片下方 / 极简纯图）。
enum PtiloCardInfoStyle {
  overlay('浮层信息'),
  below('下方信息栏'),
  minimal('纯图极简');

  const PtiloCardInfoStyle(this.label);
  final String label;
}

/// 1:1 复刻原版 Ptilo `FeedLayoutMode`。
enum PtiloFeedLayoutMode {
  masonry('瀑布流', VenireFeedLayoutMode.masonry),
  grid('等高网格', VenireFeedLayoutMode.grid),
  stream('单列信息流', VenireFeedLayoutMode.stream);

  const PtiloFeedLayoutMode(this.label, this.venireMode);
  final String label;
  final VenireFeedLayoutMode venireMode;

  PtiloFeedLayoutMode get next =>
      PtiloFeedLayoutMode.values[(index + 1) % PtiloFeedLayoutMode.values.length];
}

/// 计算作品卡片图片宽高比（委托至公共包 [computeVenireMasonryAspectRatio]）。
double computePtiloAspectRatio({
  required int width,
  required int height,
  required PtiloCardAspectMode mode,
}) => computeVenireMasonryAspectRatio(
  width: width,
  height: height,
  mode: mode.venireMode,
);

/// 根据视口宽度与用户密度偏移计算自适应列数（委托至公共包 [computeVenireAdaptiveColumnCount]）。
int computeAdaptiveColumnCount({
  required double viewportWidth,
  required PtiloFeedLayoutMode layoutMode,
  int densityOffset = 0,
}) => computeVenireAdaptiveColumnCount(
  viewportWidth: viewportWidth,
  layoutMode: layoutMode.venireMode,
  densityOffset: densityOffset,
);

/// Ptilo 的非滚动瀑布流适配器（类型别名至 [VenireMasonryGrid]）。
typedef PtiloMasonryGrid<T> = VenireMasonryGrid<T>;

/// Ptilo 的 Sliver 瀑布流适配器（类型别名至 [VenireSliverMasonryGrid]）。
typedef PtiloSliverMasonryGrid<T> = VenireSliverMasonryGrid<T>;
