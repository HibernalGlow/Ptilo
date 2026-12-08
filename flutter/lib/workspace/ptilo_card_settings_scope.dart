import 'package:flutter/widgets.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 卡片信息显示偏好（对齐原版 Ptilo `CardInformationPreferences`）。
///
/// 由 `cards.*` 设置键派生；卡片只消费此快照，不自行维护平行状态。
@immutable
class PtiloCardInformation {
  const PtiloCardInformation({
    this.showTitle = true,
    this.titleMaxLines = 1,
    this.showTags = false,
    this.showAuthor = true,
    this.showAuthorAvatar = true,
    this.showBookmarks = true,
    this.showBadges = true,
    this.showQuickDownload = false,
  });

  factory PtiloCardInformation.fromStore(PtiloSettingsStore store) =>
      PtiloCardInformation(
        showTitle: store.boolValue('cards.cardShowTitle', true),
        titleMaxLines: store.intValue('cards.cardTitleMaxLines', 1).clamp(1, 3),
        showTags: store.boolValue('cards.cardShowTags', false),
        showAuthor: store.boolValue('cards.cardShowAuthor', true),
        showAuthorAvatar: store.boolValue('cards.cardShowAuthorAvatar', true),
        showBookmarks: store.boolValue('cards.cardShowBookmarks', true),
        showBadges: store.boolValue('cards.cardShowBadges', true),
        showQuickDownload: store.boolValue(
          'cards.cardShowQuickDownload',
          false,
        ),
      );

  final bool showTitle;
  final int titleMaxLines;
  final bool showTags;
  final bool showAuthor;
  final bool showAuthorAvatar;
  final bool showBookmarks;
  final bool showBadges;
  final bool showQuickDownload;

  bool get showIdentityRow => showAuthor || showAuthorAvatar || showBookmarks;
}

/// OVERLAY 浮层按图片高度的内容降级预算，1:1 对齐
/// `PtiloIllustMasonryCard.kt` 第 369–390 行：先降级内容，绝不靠裁剪。
@immutable
class PtiloOverlayBudget {
  const PtiloOverlayBudget({
    required this.titleMaxLines,
    required this.showTags,
    required this.tagMaxLines,
  });

  factory PtiloOverlayBudget.resolve({
    required PtiloCardInformation info,
    required double containerHeight,
    required bool isTightCard,
  }) {
    final heightCap = isTightCard || containerHeight < 250
        ? 1
        : containerHeight < 300
        ? 2
        : 3;
    return PtiloOverlayBudget(
      titleMaxLines: info.titleMaxLines.clamp(1, heightCap),
      showTags: info.showTags && (!isTightCard || containerHeight >= 165),
      tagMaxLines: !isTightCard && containerHeight >= 220 ? 2 : 1,
    );
  }

  final int titleMaxLines;
  final bool showTags;
  final int tagMaxLines;
}

/// 把 `PtiloSettingsStore` 提供给所有卡片；设置变化时依赖方自动重建。
class PtiloCardSettingsScope extends InheritedNotifier<PtiloSettingsStore> {
  const PtiloCardSettingsScope({
    super.key,
    required PtiloSettingsStore store,
    required super.child,
  }) : super(notifier: store);

  /// 无 Scope（独立测试 / 预览）时回落默认偏好。
  static PtiloCardInformation of(BuildContext context) {
    final store = context
        .dependOnInheritedWidgetOfExactType<PtiloCardSettingsScope>()
        ?.notifier;
    return store == null
        ? const PtiloCardInformation()
        : PtiloCardInformation.fromStore(store);
  }
}
