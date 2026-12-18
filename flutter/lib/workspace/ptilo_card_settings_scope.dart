import 'package:flutter/widgets.dart';

import '../features/detail/ptilo_artist_and_tag_badges.dart';
import 'ptilo_workspace_controller.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 瀑布流与信息流卡片的标签显示模式。
enum PtiloCardTagDisplayMode {
  off('OFF'),
  favoritesOnly('FAVORITES_ONLY'),
  all('ALL');

  const PtiloCardTagDisplayMode(this.storageValue);
  final String storageValue;

  static PtiloCardTagDisplayMode fromStorage(
    String? raw, {
    required bool legacyShowTags,
  }) {
    final normalized = raw?.trim().toUpperCase() ?? '';
    return switch (normalized) {
      'OFF' => PtiloCardTagDisplayMode.off,
      'FAVORITES_ONLY' => PtiloCardTagDisplayMode.favoritesOnly,
      'ALL' => PtiloCardTagDisplayMode.all,
      _ => legacyShowTags
          ? PtiloCardTagDisplayMode.all
          : PtiloCardTagDisplayMode.off,
    };
  }

  static PtiloCardTagDisplayMode fromStore(PtiloSettingsStore store) {
    final raw = store.stringValue('cards.cardTagDisplayMode', '');
    final legacy = store.boolValue('cards.cardShowTags', false);
    return fromStorage(raw, legacyShowTags: legacy);
  }
}

/// 统一写入卡片标签显示模式，并同步维护旧版布尔键 `cards.cardShowTags`。
Future<bool> savePtiloCardTagDisplayMode(
  PtiloSettingsStore store,
  PtiloCardTagDisplayMode mode,
) {
  return store.setValues({
    'cards.cardTagDisplayMode': mode.storageValue,
    'cards.cardShowTags': mode != PtiloCardTagDisplayMode.off,
  });
}

/// 卡片信息显示偏好（对齐原版 Ptilo `CardInformationPreferences`）。
///
/// 由 `cards.*` 设置键派生；卡片只消费此快照，不自行维护平行状态。
@immutable
class PtiloCardInformation {
  const PtiloCardInformation({
    this.showTitle = true,
    this.titleMaxLines = 1,
    PtiloCardTagDisplayMode? tagDisplayMode,
    bool showTags = false,
    this.showAuthor = true,
    this.showAuthorAvatar = true,
    this.followCheck = true,
    this.followTint = true,
    this.showBookmarks = true,
    this.showBadges = true,
    this.showQuickDownload = false,
    this.maxVisibleTags = 3,
    this.compactBookmarkCount = false,
    this.showRankBadge = true,
    this.showPageBadge = true,
    this.showAiBadge = true,
    this.showR18Badge = true,
    this.borderWidth = 0,
    this.elevation = 1,
    this.masonryHorizontalMode = false,
    this.masonryHoverMagnifier = false,
    this.socialHorizontalMode = false,
  }) : tagDisplayMode =
           tagDisplayMode ??
           (showTags
               ? PtiloCardTagDisplayMode.all
               : PtiloCardTagDisplayMode.off);

  factory PtiloCardInformation.fromStore(
    PtiloSettingsStore store,
  ) => PtiloCardInformation(
    showTitle: store.boolValue('cards.cardShowTitle', true),
    titleMaxLines: store.intValue('cards.cardTitleMaxLines', 1).clamp(1, 3),
    tagDisplayMode: PtiloCardTagDisplayMode.fromStore(store),
    showAuthor: store.boolValue('cards.cardShowAuthor', true),
    showAuthorAvatar: store.boolValue('cards.cardShowAuthorAvatar', true),
    followCheck: store.boolValue('cards.followCheck', true),
    followTint: store.boolValue('cards.followTint', true),
    showBookmarks: store.boolValue('cards.cardShowBookmarks', true),
    showBadges: store.boolValue('cards.cardShowBadges', true),
    showQuickDownload: store.boolValue('cards.cardShowQuickDownload', false),
    maxVisibleTags: store.intValue('cards.cardMaxVisibleTags', 3).clamp(1, 8),
    compactBookmarkCount: store.boolValue(
      'cards.cardCompactBookmarkCount',
      false,
    ),
    showRankBadge: store.boolValue('cards.cardShowRankBadge', true),
    showPageBadge: store.boolValue('cards.cardShowPageBadge', true),
    showAiBadge: store.boolValue('cards.cardShowAiBadge', true),
    showR18Badge: store.boolValue('cards.cardShowR18Badge', true),
    borderWidth: store
        .intValue('cards.cardBorderWidthDp', 0)
        .clamp(0, 4)
        .toDouble(),
    elevation: store
        .intValue('cards.cardElevationDp', 1)
        .clamp(0, 12)
        .toDouble(),
    masonryHorizontalMode: store.boolValue('cards.masonryHorizontalMode', false),
    masonryHoverMagnifier: store.boolValue('cards.masonryHoverMagnifier', false),
    socialHorizontalMode: store.boolValue('cards.socialHorizontalMode', false),
  );

  final bool showTitle;
  final int titleMaxLines;
  final PtiloCardTagDisplayMode tagDisplayMode;
  final bool showAuthor;
  final bool showAuthorAvatar;
  final bool followCheck, followTint;
  final bool showBookmarks;
  final bool showBadges;
  final bool showQuickDownload;
  final int maxVisibleTags;
  final bool compactBookmarkCount;
  final bool showRankBadge;
  final bool showPageBadge;
  final bool showAiBadge;
  final bool showR18Badge;
  final double borderWidth;
  final double elevation;
  final bool masonryHorizontalMode;
  final bool masonryHoverMagnifier;
  final bool socialHorizontalMode;

  bool get showTags => tagDisplayMode != PtiloCardTagDisplayMode.off;
  bool get showFavoriteTagsOnly =>
      tagDisplayMode == PtiloCardTagDisplayMode.favoritesOnly;

  /// 收藏数显示：开启缩写时 1234 → 1.2k，12345 → 12k，1234567 → 1.2M。
  String formatCount(int count) {
    if (!compactBookmarkCount || count < 1000) return '$count';
    String trim(double v) => v >= 10
        ? v.round().toString()
        : v.toStringAsFixed(1).replaceAll('.0', '');
    return count >= 1000000
        ? '${trim(count / 1000000)}M'
        : '${trim(count / 1000)}k';
  }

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
    this.translateContent = true,
    required super.child,
  }) : super(notifier: store);

  final bool translateContent;

  @override
  bool updateShouldNotify(PtiloCardSettingsScope oldWidget) =>
      translateContent != oldWidget.translateContent || super.updateShouldNotify(oldWidget);

  static PtiloSettingsStore? translationStoreOf(BuildContext context) {
    final scope = context.dependOnInheritedWidgetOfExactType<PtiloCardSettingsScope>();
    return scope != null && scope.translateContent ? scope.notifier : null;
  }

  /// 直接取设置存储（信息流单列 / 双列 / 合并等布局键）；无 Scope 时返回 null。
  static PtiloSettingsStore? storeOf(BuildContext context) => context
      .dependOnInheritedWidgetOfExactType<PtiloCardSettingsScope>()
      ?.notifier;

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

/// Only the artist labels subscribe to relationship changes. Cached work DTOs
/// and the identity of the media/gesture widgets remain untouched.
class PtiloFeedArtistScope extends InheritedNotifier<PtiloWorkspaceController> {
  const PtiloFeedArtistScope({
    super.key,
    required PtiloWorkspaceController controller,
    required super.child,
  }) : super(notifier: controller);

  static ArtistStatusSnapshot statusOf(BuildContext context, PtiloArtworkItem art) {
    final scope = context.dependOnInheritedWidgetOfExactType<PtiloFeedArtistScope>();
    return scope?.notifier?.feedAuthorStatus(art) ?? art.artistStatus;
  }
}
