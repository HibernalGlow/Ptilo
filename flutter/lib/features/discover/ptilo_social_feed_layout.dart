import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';

import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_card_adapter.dart';
import 'package:ptilo_flutter/features/discover/ptilo_horizontal_feed_pager.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_post_card.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

export 'package:ptilo_flutter/features/discover/ptilo_social_post_card.dart';

/// 信息流排布（对齐原版 `PtiloIllustFeedLayout.kt` / `PtiloAdaptiveSocialFeed.kt`）：
/// - 单列：`LazyColumn` 等价，居中限制最大宽度 `960dp`（`kPtiloSocialFeedMaxWidth`）；
/// - 双列：宽度 ≥ 外层多列阈值时按 `min(帖子列宽, (宽-间距)/2)` 自适应列数，否则固定 2 列；
///   多图帖横跨整行（`socialPostSpan`）；
/// - 合并：相邻单图帖合入同一个 `PtiloCompactSocialPostGroup` 卡片容器，
///   左右按画幅比例分配（0.38~0.62）并统一 `mediaHeight`；宽度 ≥ 阈值时按瀑布流排布，否则单列居中。
enum PtiloSocialArrangement { single, double, merged }

PtiloSocialArrangement resolvePtiloSocialArrangement(BuildContext context) {
  final store = PtiloCardSettingsScope.storeOf(context);
  if (store == null) return PtiloSocialArrangement.single;
  if (store.boolValue('cards.mergeSingleImagePosts', false)) {
    return PtiloSocialArrangement.merged;
  }
  return store.stringValue('cards.socialPostColumnMode', 'SINGLE') == 'DOUBLE'
      ? PtiloSocialArrangement.double
      : PtiloSocialArrangement.single;
}

bool _isMultiImage(PtiloArtworkItem a) =>
    a.pageCount > 1 || a.pageUrls.length > 1;

double _aspect(PtiloArtworkItem a) => a.width > 0 && a.height > 0
    ? (a.width / a.height).clamp(0.58, 1.85)
    : 0.82;

/// 对齐 `resolveSocialGridCellMinWidth`。
double resolvePtiloSocialCellMinWidth(
  double maxWidth,
  double spacing,
  double socialMinWidth,
) => math.min(socialMinWidth, math.max(120, (maxWidth - spacing) / 2));

int _adaptiveColumns(double width, double spacing, double cellMin) =>
    math.max(1, ((width + spacing) / (cellMin + spacing)).floor());

/// 读取 `cards.cardGridSpacingDp`（网格 / 信息流间距），未挂载 store 时回退 [fallback]。
double resolvePtiloGridSpacing(
  BuildContext context, {
  double fallback = 10,
}) {
  final store = PtiloCardSettingsScope.storeOf(context);
  if (store == null) return fallback;
  return store
      .intValue('cards.cardGridSpacingDp', kWaterfallSpacingDefault)
      .clamp(kWaterfallSpacingMin, kWaterfallSpacingMax)
      .toDouble();
}

/// 结合 `cards.cardMinWidthDp`、`cards.cardGridSpacingDp` 与视口宽度计算瀑布流/网格列数。
int resolvePtiloWaterfallColumns(
  BuildContext context, {
  required double width,
  required PtiloFeedLayoutMode layoutMode,
  int densityOffset = 0,
}) {
  final store = PtiloCardSettingsScope.storeOf(context);
  if (store == null || layoutMode == PtiloFeedLayoutMode.stream) {
    return computeAdaptiveColumnCount(
      viewportWidth: width,
      layoutMode: layoutMode,
      densityOffset: densityOffset,
    );
  }
  final minWidth = store
      .intValue('cards.cardMinWidthDp', kWaterfallMinWidthDefault)
      .clamp(kWaterfallMinWidthMin, kWaterfallMinWidthMax)
      .toDouble();
  final spacing = resolvePtiloGridSpacing(context);
  final raw = ((width + spacing) / (minWidth + spacing)).floor() + densityOffset;
  final minCols = width >= 300 ? 2 : 1;
  return raw.clamp(minCols, 8);
}

Widget _constrainSocialPost(Widget child) => Align(
  alignment: Alignment.topCenter,
  child: ConstrainedBox(
    constraints: const BoxConstraints(maxWidth: kPtiloSocialFeedMaxWidth),
    child: child,
  ),
);

Widget buildPtiloSocialFeedSliver(
  BuildContext context, {
  required List<PtiloArtworkItem> items,
  required double width,
  required double spacing,
  required Widget Function(PtiloArtworkItem art) buildPost,
  Widget Function(PtiloArtworkItem art, double mediaHeight)? buildCompactTile,
}) {
  final store = PtiloCardSettingsScope.storeOf(context);
  final socialMin = (store?.intValue(
            'cards.socialFeedMinWidthDp',
            kSocialMinWidthDefault,
          ) ??
          kSocialMinWidthDefault)
      .clamp(kSocialMinWidthMin, kSocialMinWidthMax)
      .toDouble();
  final threshold = (store?.intValue(
            'cards.socialMultiColumnThresholdDp',
            kSocialMultiColumnDefault,
          ) ??
          kSocialMultiColumnDefault)
      .clamp(kSocialMultiColumnMin, kSocialMultiColumnMax)
      .toDouble();
  final wide = width >= threshold;
  final cellMin = resolvePtiloSocialCellMinWidth(width, spacing, socialMin);
  final arrangement = resolvePtiloSocialArrangement(context);

  if (PtiloCardSettingsScope.of(context).socialHorizontalMode) {
    if (items.isEmpty) {
      return const SliverToBoxAdapter(child: SizedBox.shrink());
    }
    Widget buildMergedGroup(
      List<PtiloArtworkItem> g, {
      required bool constrain,
    }) {
      final Widget content;
      if (g.length == 1) {
        content = buildPost(g.first);
      } else if (buildCompactTile != null) {
        content = PtiloCompactSocialPostGroup(
          first: g[0],
          second: g[1],
          tileBuilder: buildCompactTile,
        );
      } else {
        content = _MergedPair(g, buildPost);
      }
      return constrain ? _constrainSocialPost(content) : content;
    }

    switch (arrangement) {
      case PtiloSocialArrangement.single:
        return SliverToBoxAdapter(
          child: PtiloHorizontalFeedPager(
            pageCount: items.length,
            itemCount: items.length,
            modeLabel: 'social_single',
            pageItemStarts: [for (var i = 0; i < items.length; i++) i],
            pageBuilder: (ctx, idx, _) =>
                _constrainSocialPost(buildPost(items[idx])),
          ),
        );
      case PtiloSocialArrangement.double:
        final cols = wide ? _adaptiveColumns(width, spacing, cellMin) : 2;
        final rows = _packSpanRows(items, cols);
        final rowStarts = <int>[];
        var cursor = 0;
        for (final row in rows) {
          rowStarts.add(cursor);
          cursor += row.length;
        }
        return SliverToBoxAdapter(
          child: PtiloHorizontalFeedPager(
            pageCount: rows.length,
            itemCount: items.length,
            modeLabel: 'social_double',
            pageItemStarts: rowStarts,
            pageRangeLabelBuilder: (idx) {
              final start = rowStarts[idx] + 1;
              final end = rowStarts[idx] + rows[idx].length;
              return start == end
                  ? '$start / ${items.length}'
                  : '$start–$end / ${items.length}';
            },
            pageBuilder: (ctx, idx, _) {
              final row = rows[idx];
              if (row.length == 1 && _isMultiImage(row.first)) {
                return _constrainSocialPost(buildPost(row.first));
              }
              return Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  for (var c = 0; c < cols; c++) ...[
                    if (c > 0) SizedBox(width: spacing),
                    Expanded(
                      child: c < row.length
                          ? buildPost(row[c])
                          : const SizedBox.shrink(),
                    ),
                  ],
                ],
              );
            },
          ),
        );
      case PtiloSocialArrangement.merged:
        final groups = _groupMergedRows(items);
        final groupsPerPage = wide
            ? _adaptiveColumns(width, spacing, cellMin).clamp(1, 3)
            : 1;
        final pages = <List<List<PtiloArtworkItem>>>[];
        final pageItemStarts = <int>[];
        var itemCursor = 0;
        for (var i = 0; i < groups.length; i += groupsPerPage) {
          final end = math.min(i + groupsPerPage, groups.length);
          final slice = groups.sublist(i, end);
          pages.add(slice);
          pageItemStarts.add(itemCursor);
          for (final g in slice) {
            itemCursor += g.length;
          }
        }
        return SliverToBoxAdapter(
          child: PtiloHorizontalFeedPager(
            pageCount: pages.length,
            itemCount: items.length,
            modeLabel: 'social_merged',
            pageItemStarts: pageItemStarts,
            pageRangeLabelBuilder: (idx) {
              final count = pages[idx].fold<int>(0, (s, g) => s + g.length);
              final start = pageItemStarts[idx] + 1;
              final end = pageItemStarts[idx] + count;
              return start == end
                  ? '$start / ${items.length}'
                  : '$start–$end / ${items.length}';
            },
            pageBuilder: (ctx, idx, _) {
              final slice = pages[idx];
              if (slice.length == 1) {
                return buildMergedGroup(slice.first, constrain: !wide);
              }
              return Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  for (var c = 0; c < slice.length; c++) ...[
                    if (c > 0) SizedBox(width: spacing),
                    Expanded(
                      child: buildMergedGroup(slice[c], constrain: false),
                    ),
                  ],
                ],
              );
            },
          ),
        );
    }
  }

  switch (arrangement) {
    case PtiloSocialArrangement.single:
      return _spacedList(
        count: items.length,
        spacing: spacing,
        builder: (i) => _constrainSocialPost(buildPost(items[i])),
      );
    case PtiloSocialArrangement.double:
      final cols = wide ? _adaptiveColumns(width, spacing, cellMin) : 2;
      final rows = _packSpanRows(items, cols);
      return _spacedList(
        count: rows.length,
        spacing: spacing,
        builder: (r) {
          final row = rows[r];
          if (row.length == 1 && _isMultiImage(row.first)) {
            return buildPost(row.first);
          }
          return Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              for (var c = 0; c < cols; c++) ...[
                if (c > 0) SizedBox(width: spacing),
                Expanded(
                  child: c < row.length
                      ? buildPost(row[c])
                      : const SizedBox.shrink(),
                ),
              ],
            ],
          );
        },
      );
    case PtiloSocialArrangement.merged:
      final groups = _groupMergedRows(items);
      Widget buildGroup(List<PtiloArtworkItem> g, {required bool constrain}) {
        final Widget content;
        if (g.length == 1) {
          content = buildPost(g.first);
        } else if (buildCompactTile != null) {
          content = PtiloCompactSocialPostGroup(
            first: g[0],
            second: g[1],
            tileBuilder: buildCompactTile,
          );
        } else {
          content = _MergedPair(g, buildPost);
        }
        return constrain ? _constrainSocialPost(content) : content;
      }
      if (wide) {
        return PtiloSliverMasonryGrid<List<PtiloArtworkItem>>(
          items: groups,
          columnCount: _adaptiveColumns(width, spacing, cellMin),
          mainAxisSpacing: spacing,
          crossAxisSpacing: spacing,
          allowHorizontalMode: false,
          itemBuilder: (context, g, _) => buildGroup(g, constrain: false),
        );
      }
      return _spacedList(
        count: groups.length,
        spacing: spacing,
        builder: (i) => buildGroup(groups[i], constrain: true),
      );
  }
}

/// 标准 CMP 信息流 Sliver 构建器：统一装配 `PtiloSocialIllustPost`（单帖/双列/多图横跨）
/// 与 `PtiloCompactSocialPostGroup` + `PtiloCompactSocialPostTile`（合并单图分组），
/// 让所有页面在信息流模式下 1:1 复刻原版 CMP 社交帖子体验。
Widget buildPtiloStandardSocialFeedSliver(
  BuildContext context, {
  required List<PtiloArtworkItem> items,
  required double width,
  required double spacing,
  required String sourcePrefix,
  required BookmarkArtistCueStore bookmarkCue,
  required bool Function(PtiloArtworkItem art) isBookmarked,
  required Set<String> favoriteTags,
  required Set<String> blockedTags,
  Set<String> Function(PtiloArtworkItem art)? favoriteTagsOf,
  Set<String> Function(PtiloArtworkItem art)? blockedTagsOf,
  required ValueChanged<PtiloArtworkItem> onOpenDetail,
  required ValueChanged<PtiloArtworkItem> onToggleBookmark,
  required void Function(String artistId, String artistName) onOpenArtist,
  PtiloCoreClient? client,
  bool Function(PtiloArtworkItem art)? isKept,
  ValueKey<String> Function(PtiloArtworkItem art)? postKeyOf,
  int? Function(PtiloArtworkItem art)? rankBadgeOf,
  String? Function(PtiloArtworkItem art)? metaBadgeOf,
  String? Function(PtiloArtworkItem art)? statusBadgeOf,
  Widget? Function(PtiloArtworkItem art)? headerWidgetOf,
  PtiloFeedCardAdapter Function(PtiloArtworkItem art)? adapterOf,
  ValueChanged<PtiloArtworkItem>? onOpenArtistFor,
  void Function(PtiloArtworkItem art, int page)? onOpenPage,
  ValueChanged<PtiloArtworkItem>? onToggleKeep,
  ValueChanged<PtiloArtworkItem>? onQuickDownload,
  bool showQuickDownload = false,
  ValueChanged<String>? onToggleFavoriteTag,
  ValueChanged<String>? onToggleMuteTag,
  void Function(PtiloArtworkItem art, String tag)? onToggleFavoriteTagFor,
  void Function(PtiloArtworkItem art, String tag)? onToggleMuteTagFor,
  ValueChanged<String>? onSearchTagFromMenu,
  ValueChanged<PtiloArtworkItem>? onOpenInBubble,
  bool flareStyle = false,
  bool Function(PtiloArtworkItem art)? isFollowedOf,
  ValueChanged<PtiloArtworkItem>? onToggleFollow,
  bool Function(PtiloArtworkItem art)? followEnabledOf,
  bool Function(PtiloArtworkItem art)? likeEnabledOf,
  Key? Function(PtiloArtworkItem art)? followButtonKeyOf,
  Key? Function(PtiloArtworkItem art)? likeButtonKeyOf,
  Key? Function(PtiloArtworkItem art, int mediaIndex)? videoPlayKeyOf,
  Key? Function(PtiloArtworkItem art, int mediaIndex)? mediaTileKeyOf,
  String? followLabel,
  String? unfollowLabel,
  String? likeLabel,
  String? unlikeLabel,
  String? replyLabel,
  String? repostLabel,
  String? expandTextLabel,
  String? collapseTextLabel,
}) {
  return buildPtiloSocialFeedSliver(
    context,
    items: items,
    width: width,
    spacing: spacing,
    buildPost: (art) => PtiloSocialIllustPost(
      key: postKeyOf?.call(art),
      artwork: art,
      client: client,
      sourcePrefix: sourcePrefix,
      bookmarkCue: bookmarkCue,
      bookmarked: isBookmarked(art),
      isKept: isKept?.call(art) ?? false,
      favoriteTags: favoriteTagsOf?.call(art) ?? favoriteTags,
      blockedTags: blockedTagsOf?.call(art) ?? blockedTags,
      rankBadge: rankBadgeOf?.call(art),
      metaBadge: metaBadgeOf?.call(art),
      statusBadge: statusBadgeOf?.call(art),
      headerWidget: headerWidgetOf?.call(art),
      adapter: adapterOf?.call(art),
      showQuickDownload: showQuickDownload,
      onOpenDetail: () => onOpenDetail(art),
      onOpenPage: onOpenPage == null ? null : (page) => onOpenPage(art, page),
      onToggleBookmark: () => onToggleBookmark(art),
      onToggleKeep: onToggleKeep == null ? null : () => onToggleKeep(art),
      onOpenArtist: onOpenArtistFor == null
          ? () => onOpenArtist(art.artistId, art.artistName)
          : () => onOpenArtistFor(art),
      onQuickDownload: onQuickDownload == null
          ? null
          : () => onQuickDownload(art),
      onToggleFavoriteTag: onToggleFavoriteTagFor != null
          ? (tag) => onToggleFavoriteTagFor(art, tag)
          : onToggleFavoriteTag,
      onToggleMuteTag: onToggleMuteTagFor != null
          ? (tag) => onToggleMuteTagFor(art, tag)
          : onToggleMuteTag,
      onSearchTagFromMenu: onSearchTagFromMenu,
      onOpenInBubble: onOpenInBubble == null ? null : () => onOpenInBubble(art),
      flareStyle: flareStyle,
      isFollowed: isFollowedOf?.call(art) ?? false,
      onToggleFollow:
          onToggleFollow == null ? null : () => onToggleFollow(art),
      followEnabled: followEnabledOf?.call(art) ?? true,
      likeEnabled: likeEnabledOf?.call(art) ?? true,
      followButtonKey: followButtonKeyOf?.call(art),
      likeButtonKey: likeButtonKeyOf?.call(art),
      videoPlayKeyBuilder: videoPlayKeyOf == null
          ? null
          : (idx) => videoPlayKeyOf(art, idx),
      mediaTileKeyBuilder: mediaTileKeyOf == null
          ? null
          : (idx) => mediaTileKeyOf(art, idx),
      followLabel: followLabel,
      unfollowLabel: unfollowLabel,
      likeLabel: likeLabel,
      unlikeLabel: unlikeLabel,
      replyLabel: replyLabel,
      repostLabel: repostLabel,
      expandTextLabel: expandTextLabel,
      collapseTextLabel: collapseTextLabel,
    ),
    buildCompactTile: flareStyle
        ? null
        : (art, mediaHeight) => PtiloCompactSocialPostTile(
      key: postKeyOf?.call(art),
      artwork: art,
      mediaHeight: mediaHeight,
      client: client,
      sourcePrefix: sourcePrefix,
      bookmarkCue: bookmarkCue,
      bookmarked: isBookmarked(art),
      isKept: isKept?.call(art) ?? false,
      favoriteTags: favoriteTagsOf?.call(art) ?? favoriteTags,
      blockedTags: blockedTagsOf?.call(art) ?? blockedTags,
      rankBadge: rankBadgeOf?.call(art),
      metaBadge: metaBadgeOf?.call(art),
      statusBadge: statusBadgeOf?.call(art),
      headerWidget: headerWidgetOf?.call(art),
      adapter: adapterOf?.call(art),
      showQuickDownload: showQuickDownload,
      onOpenDetail: () => onOpenDetail(art),
      onToggleBookmark: () => onToggleBookmark(art),
      onToggleKeep: onToggleKeep == null ? null : () => onToggleKeep(art),
      onOpenArtist: onOpenArtistFor == null
          ? () => onOpenArtist(art.artistId, art.artistName)
          : () => onOpenArtistFor(art),
      onQuickDownload: onQuickDownload == null
          ? null
          : () => onQuickDownload(art),
      onToggleFavoriteTag: onToggleFavoriteTagFor != null
          ? (tag) => onToggleFavoriteTagFor(art, tag)
          : onToggleFavoriteTag,
      onToggleMuteTag: onToggleMuteTagFor != null
          ? (tag) => onToggleMuteTagFor(art, tag)
          : onToggleMuteTag,
      onSearchTagFromMenu: onSearchTagFromMenu,
      onOpenInBubble: onOpenInBubble == null ? null : () => onOpenInBubble(art),
    ),
  );
}

Widget _spacedList({
  required int count,
  required double spacing,
  required Widget Function(int index) builder,
}) => SliverList.builder(
  itemCount: count,
  itemBuilder: (context, i) => Padding(
    padding: EdgeInsets.only(bottom: i < count - 1 ? spacing : 0),
    child: builder(i),
  ),
);

/// 双列：多图帖独占整行，单图帖按列数依次填充。
List<List<PtiloArtworkItem>> _packSpanRows(
  List<PtiloArtworkItem> items,
  int cols,
) {
  final rows = <List<PtiloArtworkItem>>[];
  var current = <PtiloArtworkItem>[];
  for (final art in items) {
    if (_isMultiImage(art) && cols > 1) {
      if (current.isNotEmpty) rows.add(current);
      current = [];
      rows.add([art]);
      continue;
    }
    current.add(art);
    if (current.length == cols) {
      rows.add(current);
      current = [];
    }
  }
  if (current.isNotEmpty) rows.add(current);
  return rows;
}

/// 合并：相邻两个单图插画帖并为一组（对齐 `groupSocialFeedRows`）。
List<List<PtiloArtworkItem>> _groupMergedRows(List<PtiloArtworkItem> items) {
  bool mergeable(PtiloArtworkItem a) =>
      !_isMultiImage(a) && a.mediaType != PtiloMediaLens.novel;
  final out = <List<PtiloArtworkItem>>[];
  var i = 0;
  while (i < items.length) {
    final a = items[i];
    if (mergeable(a) && i + 1 < items.length && mergeable(items[i + 1])) {
      out.add([a, items[i + 1]]);
      i += 2;
    } else {
      out.add([a]);
      i += 1;
    }
  }
  return out;
}

class _MergedPair extends StatelessWidget {
  const _MergedPair(this.pair, this.buildPost);

  final List<PtiloArtworkItem> pair;
  final Widget Function(PtiloArtworkItem art) buildPost;

  @override
  Widget build(BuildContext context) {
    final a = _aspect(pair[0]);
    final b = _aspect(pair[1]);
    return LayoutBuilder(
      builder: (context, c) {
        final share = c.maxWidth >= 380 ? (a / (a + b)).clamp(0.38, 0.62) : 0.5;
        final left = (share * 1000).round();
        return Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(flex: left, child: buildPost(pair[0])),
            const SizedBox(width: 4),
            Expanded(flex: 1000 - left, child: buildPost(pair[1])),
          ],
        );
      },
    );
  }
}
