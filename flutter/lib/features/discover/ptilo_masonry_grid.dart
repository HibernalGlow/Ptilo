import 'package:flutter/widgets.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/discover/ptilo_horizontal_feed_pager.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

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
      PtiloFeedLayoutMode.values[(index + 1) %
          PtiloFeedLayoutMode.values.length];

  /// 用户可选的布局：仅瀑布流与信息流。
  /// `grid`（列表）只保留给本地热度榜预设列表（`localRankingPresets`），其他页面不再提供。
  static const List<PtiloFeedLayoutMode> selectable = [masonry, stream];

  /// 把 `grid` 归一为瀑布流（兼容旧的持久化值）。
  PtiloFeedLayoutMode get normalized => this == grid ? masonry : this;

  /// 在可选布局（瀑布流 / 信息流）之间切换到下一个。
  PtiloFeedLayoutMode get nextSelectable =>
      normalized == masonry ? stream : masonry;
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

/// 瀑布流未知画幅返回 null，交由卡片解码后按 intrinsic size 回填；
/// 显式画框模式始终返回固定比例。
double? computePtiloAspectRatioOrNull({
  required int width,
  required int height,
  required PtiloCardAspectMode mode,
}) {
  if (mode == PtiloCardAspectMode.masonry && (width <= 0 || height <= 0)) {
    return null;
  }
  return computePtiloAspectRatio(width: width, height: height, mode: mode);
}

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

/// Ptilo 的 Sliver 瀑布流适配器：
/// - 常规模式委托至 [VenireSliverMasonryGrid]；
/// - 开启 `cards.masonryHorizontalMode` 且 [allowHorizontalMode] 为 true 时自动切换为
///   视口感知平衡分桶的横向翻页模式（[PtiloHorizontalMasonrySliver]）。
class PtiloSliverMasonryGrid<T> extends StatelessWidget {
  const PtiloSliverMasonryGrid({
    super.key,
    required this.items,
    required int this.columnCount,
    required this.itemBuilder,
    this.mainAxisSpacing = 12,
    this.crossAxisSpacing = 12,
    this.allowHorizontalMode = true,
  }) : densityOffset = null;

  const PtiloSliverMasonryGrid.adaptive({
    super.key,
    required this.items,
    required this.itemBuilder,
    int this.densityOffset = 0,
    this.mainAxisSpacing = 12,
    this.crossAxisSpacing = 12,
    this.allowHorizontalMode = true,
  }) : columnCount = null;

  final List<T> items;
  final int? columnCount;
  final int? densityOffset;
  final Widget Function(BuildContext context, T item, int index) itemBuilder;
  final double mainAxisSpacing;
  final double crossAxisSpacing;
  final bool allowHorizontalMode;

  @override
  Widget build(BuildContext context) {
    final horizontal =
        allowHorizontalMode &&
        PtiloCardSettingsScope.of(context).masonryHorizontalMode;
    if (horizontal) {
      final resolvedCols =
          columnCount ??
          computeAdaptiveColumnCount(
            viewportWidth: MediaQuery.sizeOf(context).width,
            layoutMode: PtiloFeedLayoutMode.masonry,
            densityOffset: densityOffset ?? 0,
          );
      return PtiloHorizontalMasonrySliver<T>(
        items: items,
        columnCount: resolvedCols,
        mainAxisSpacing: mainAxisSpacing,
        crossAxisSpacing: crossAxisSpacing,
        itemBuilder: itemBuilder,
      );
    }
    if (densityOffset != null) {
      return VenireSliverMasonryGrid<T>.adaptive(
        items: items,
        densityOffset: densityOffset!,
        mainAxisSpacing: mainAxisSpacing,
        crossAxisSpacing: crossAxisSpacing,
        itemBuilder: itemBuilder,
      );
    }
    return VenireSliverMasonryGrid<T>(
      items: items,
      columnCount: columnCount!,
      mainAxisSpacing: mainAxisSpacing,
      crossAxisSpacing: crossAxisSpacing,
      itemBuilder: itemBuilder,
    );
  }
}
