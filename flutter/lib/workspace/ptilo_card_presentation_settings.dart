import 'package:flutter/foundation.dart';

import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';

/// 卡片排版与密度设置（对齐原版 Ptilo `PtiloFeedPresentationSettings`）。
///
/// 从 `PtiloWorkspaceController` 拆出以守住单文件 1000 行上限；状态与 setter
/// 集中在此，控制器只负责把布局模式回写后端。
mixin PtiloCardPresentationSettings on ChangeNotifier {
  PtiloFeedLayoutMode layoutMode = PtiloFeedLayoutMode.masonry;
  final Map<String, PtiloFeedLayoutMode> layoutModesByDestination = {};
  PtiloCardAspectMode cardAspectMode = PtiloCardAspectMode.masonry;
  PtiloCardInfoStyle cardInfoStyle = PtiloCardInfoStyle.overlay;
  int densityOffset = 0;
  bool masonryMultiImageCarousel = true;

  /// 瀑布流卡片按压时的弹性放大与拖动跟随动效（`VenireElasticPress`）。
  /// 关闭后卡片仍可点击进入详情，只是不再跟随指针位移。
  bool cardDragFollow = true;

  /// 由宿主实现：把布局模式持久化到后端。
  void persistFeedLayoutMode(String destination, String mode);

  void cycleLayoutMode() {
    layoutMode = layoutMode.next;
    layoutModesByDestination['discover'] = layoutMode;
    notifyListeners();
    persistFeedLayoutMode('discover', layoutMode.name);
  }

  void setLayoutMode(PtiloFeedLayoutMode mode) {
    layoutMode = mode;
    layoutModesByDestination['discover'] = mode;
    notifyListeners();
    persistFeedLayoutMode('discover', mode.name);
  }

  void setCardAspectMode(PtiloCardAspectMode mode) {
    cardAspectMode = mode;
    notifyListeners();
  }

  void setCardInfoStyle(PtiloCardInfoStyle style) {
    cardInfoStyle = style;
    notifyListeners();
  }

  void setDensityOffset(int offset) {
    densityOffset = offset.clamp(-1, 2);
    notifyListeners();
  }

  void setMasonryMultiImageCarousel(bool enabled) {
    masonryMultiImageCarousel = enabled;
    notifyListeners();
  }

  void setCardDragFollow(bool enabled) {
    if (cardDragFollow == enabled) return;
    cardDragFollow = enabled;
    notifyListeners();
  }
}
