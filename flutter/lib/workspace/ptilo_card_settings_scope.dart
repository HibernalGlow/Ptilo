import 'package:flutter/widgets.dart';

import '../features/detail/ptilo_artist_and_tag_badges.dart';
import '../shell/ptilo_site_archetype.dart';
import 'ptilo_workspace_controller.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// Booru 类站点瀑布流 / 信息流卡片标题显示策略。
/// - [semantic]（默认，方案 B）：仅显示角色 / 原作语义标题，无语义标题时自动隐藏；
/// - [hidden]（方案 A）：Booru 卡片始终隐藏标题行以节省空间。
enum PtiloBooruTitleMode {
  semantic('SEMANTIC'),
  hidden('HIDDEN');

  const PtiloBooruTitleMode(this.storageValue);
  final String storageValue;

  static PtiloBooruTitleMode fromStorage(String? raw) {
    final normalized = raw?.trim().toUpperCase() ?? '';
    return switch (normalized) {
      'HIDDEN' => PtiloBooruTitleMode.hidden,
      _ => PtiloBooruTitleMode.semantic,
    };
  }

  static PtiloBooruTitleMode fromStore(PtiloSettingsStore store) {
    return fromStorage(store.stringValue('cards.booruTitleMode', 'SEMANTIC'));
  }
}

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
    this.booruTitleMode = PtiloBooruTitleMode.semantic,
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
    this.cardCornerRadiusDp,
    this.masonryHorizontalMode = false,
    this.masonryHoverMagnifier = false,
    this.socialHorizontalMode = false,
    this.preferSampleThumbnail = false,
  }) : tagDisplayMode =
           tagDisplayMode ??
           (showTags
               ? PtiloCardTagDisplayMode.all
               : PtiloCardTagDisplayMode.off);

  factory PtiloCardInformation.fromStore(
    PtiloSettingsStore store,
  ) => PtiloCardInformation(
    showTitle: store.boolValue('cards.cardShowTitle', true),
    booruTitleMode: PtiloBooruTitleMode.fromStore(store),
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
    cardCornerRadiusDp: store.hasKey('cards.cardCornerRadiusDp')
        ? store
              .intValue('cards.cardCornerRadiusDp', 18)
              .clamp(0, 64)
              .toDouble()
        : null,
    masonryHorizontalMode: store.boolValue('cards.masonryHorizontalMode', false),
    masonryHoverMagnifier: store.boolValue('cards.masonryHoverMagnifier', false),
    socialHorizontalMode: store.boolValue('cards.socialHorizontalMode', false),
    preferSampleThumbnail: store.boolValue('cards.preferSampleThumbnail', false),
  );

  final bool showTitle;
  final PtiloBooruTitleMode booruTitleMode;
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
  final double? cardCornerRadiusDp;
  final bool masonryHorizontalMode;
  final bool masonryHoverMagnifier;
  final bool socialHorizontalMode;
  final bool preferSampleThumbnail;

  bool get showTags => tagDisplayMode != PtiloCardTagDisplayMode.off;
  bool get showFavoriteTagsOnly =>
      tagDisplayMode == PtiloCardTagDisplayMode.favoritesOnly;

  @override
  bool operator ==(Object other) {
    if (identical(this, other)) return true;
    return other is PtiloCardInformation &&
        other.showTitle == showTitle &&
        other.booruTitleMode == booruTitleMode &&
        other.titleMaxLines == titleMaxLines &&
        other.tagDisplayMode == tagDisplayMode &&
        other.showAuthor == showAuthor &&
        other.showAuthorAvatar == showAuthorAvatar &&
        other.followCheck == followCheck &&
        other.followTint == followTint &&
        other.showBookmarks == showBookmarks &&
        other.showBadges == showBadges &&
        other.showQuickDownload == showQuickDownload &&
        other.maxVisibleTags == maxVisibleTags &&
        other.compactBookmarkCount == compactBookmarkCount &&
        other.showRankBadge == showRankBadge &&
        other.showPageBadge == showPageBadge &&
        other.showAiBadge == showAiBadge &&
        other.showR18Badge == showR18Badge &&
        other.borderWidth == borderWidth &&
        other.elevation == elevation &&
        other.cardCornerRadiusDp == cardCornerRadiusDp &&
        other.masonryHorizontalMode == masonryHorizontalMode &&
        other.masonryHoverMagnifier == masonryHoverMagnifier &&
        other.socialHorizontalMode == socialHorizontalMode &&
        other.preferSampleThumbnail == preferSampleThumbnail;
  }

  @override
  int get hashCode => Object.hashAll([
    showTitle,
    booruTitleMode,
    titleMaxLines,
    tagDisplayMode,
    showAuthor,
    showAuthorAvatar,
    followCheck,
    followTint,
    showBookmarks,
    showBadges,
    showQuickDownload,
    maxVisibleTags,
    compactBookmarkCount,
    showRankBadge,
    showPageBadge,
    showAiBadge,
    showR18Badge,
    borderWidth,
    elevation,
    cardCornerRadiusDp,
    masonryHorizontalMode,
    masonryHoverMagnifier,
    socialHorizontalMode,
    preferSampleThumbnail,
  ]);

  /// 当前作品在信息流 / 瀑布流卡片上是否应渲染标题行。
  /// - 空标题自动隐藏，避免占行；
  /// - 当 [booruTitleMode] 为 [PtiloBooruTitleMode.hidden] 时，Booru 站点卡片隐藏标题。
  bool shouldShowTitleForArtwork(PtiloArtworkItem art) {
    if (!showTitle) return false;
    if (art.title.trim().isEmpty) return false;
    if (booruTitleMode == PtiloBooruTitleMode.hidden &&
        resolvePtiloSiteArchetypeForInstance(art.sourceId) ==
            PtiloSiteArchetype.booru) {
      return false;
    }
    return true;
  }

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

/// 把 `PtiloSettingsStore` 与派生快照 [PtiloCardInformation] 提供给所有卡片；
/// 仅当 `cards.*` 派生快照发生实际值变化时才通知消费 [of] 的瀑布流卡片重建，
/// 避免无关设置写入（搜索历史、阅读进度等）触发整屏卡片重建。
class PtiloCardSettingsScope extends StatefulWidget {
  const PtiloCardSettingsScope({
    super.key,
    required this.store,
    this.translateContent = true,
    required this.child,
  });

  final PtiloSettingsStore store;
  final bool translateContent;
  final Widget child;

  static PtiloSettingsStore? translationStoreOf(BuildContext context) {
    final scope = context
        .dependOnInheritedWidgetOfExactType<_PtiloCardStoreScope>();
    return scope != null && scope.translateContent ? scope.notifier : null;
  }

  /// 直接取设置存储（信息流单列 / 双列 / 合并等布局键）；无 Scope 时返回 null。
  static PtiloSettingsStore? storeOf(BuildContext context) => context
      .dependOnInheritedWidgetOfExactType<_PtiloCardStoreScope>()
      ?.notifier;

  /// 无 Scope（独立测试 / 预览）时回落默认偏好。
  static PtiloCardInformation of(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<_PtiloCardInfoScope>()
          ?.info ??
      const PtiloCardInformation();

  @override
  State<PtiloCardSettingsScope> createState() => _PtiloCardSettingsScopeState();
}

class _PtiloCardSettingsScopeState extends State<PtiloCardSettingsScope> {
  late PtiloCardInformation _info;

  @override
  void initState() {
    super.initState();
    _info = PtiloCardInformation.fromStore(widget.store);
    widget.store.addListener(_handleStoreChanged);
  }

  @override
  void didUpdateWidget(covariant PtiloCardSettingsScope oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.store, widget.store)) {
      oldWidget.store.removeListener(_handleStoreChanged);
      widget.store.addListener(_handleStoreChanged);
      _info = PtiloCardInformation.fromStore(widget.store);
    }
  }

  @override
  void dispose() {
    widget.store.removeListener(_handleStoreChanged);
    super.dispose();
  }

  void _handleStoreChanged() {
    final next = PtiloCardInformation.fromStore(widget.store);
    if (next != _info && mounted) {
      setState(() => _info = next);
    }
  }

  @override
  Widget build(BuildContext context) {
    return _PtiloCardStoreScope(
      store: widget.store,
      translateContent: widget.translateContent,
      child: _PtiloCardInfoScope(
        info: _info,
        child: widget.child,
      ),
    );
  }
}

class _PtiloCardStoreScope extends InheritedNotifier<PtiloSettingsStore> {
  const _PtiloCardStoreScope({
    required PtiloSettingsStore store,
    required this.translateContent,
    required super.child,
  }) : super(notifier: store);

  final bool translateContent;

  @override
  bool updateShouldNotify(_PtiloCardStoreScope oldWidget) =>
      translateContent != oldWidget.translateContent ||
      super.updateShouldNotify(oldWidget);
}

class _PtiloCardInfoScope extends InheritedWidget {
  const _PtiloCardInfoScope({
    required this.info,
    required super.child,
  });

  final PtiloCardInformation info;

  @override
  bool updateShouldNotify(_PtiloCardInfoScope oldWidget) =>
      info != oldWidget.info;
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
