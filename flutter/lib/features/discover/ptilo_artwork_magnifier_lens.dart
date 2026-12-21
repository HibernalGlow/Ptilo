import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_tag_action_menu.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

/// 桌面端瀑布流磁力放大镜悬浮卡片：
/// 悬停时放大预览画面并展开更多作品信息（完整标题、画师、浏览/收藏数、分辨率、
/// 发布日期、扩展标签、简介摘录与快捷操作）。
class PtiloArtworkMagnifierLensCard extends StatelessWidget {
  const PtiloArtworkMagnifierLensCard({
    super.key,
    required this.artwork,
    required this.lensWidth,
    required this.bookmarked,
    required this.favoriteTags,
    required this.blockedTags,
    required this.onOpenDetail,
    required this.onToggleBookmark,
    required this.onOpenArtist,
    this.client,
    this.cardInfo,
    this.isKept = false,
    this.aspectRatio,
    this.rankBadge,
    this.metaBadge,
    this.onToggleKeep,
    this.onQuickDownload,
    this.onToggleFavoriteTag,
    this.onToggleMuteTag,
    this.onSearchTagFromMenu,
  });

  final PtiloArtworkItem artwork;
  final double lensWidth;
  final bool bookmarked;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final VoidCallback onOpenDetail;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
  final PtiloCoreClient? client;
  final PtiloCardInformation? cardInfo;
  final bool isKept;
  final double? aspectRatio;
  final int? rankBadge;
  final String? metaBadge;
  final VoidCallback? onToggleKeep;
  final VoidCallback? onQuickDownload;
  final ValueChanged<String>? onToggleFavoriteTag;
  final ValueChanged<String>? onToggleMuteTag;
  final ValueChanged<String>? onSearchTagFromMenu;

  static final RegExp _htmlTagPattern = RegExp(r'<[^>]+>');

  String _formatShortCount(int count) {
    if (count < 1000) return '$count';
    String trim(double v) => v >= 10
        ? v.round().toString()
        : v.toStringAsFixed(1).replaceAll('.0', '');
    return count >= 1000000
        ? '${trim(count / 1000000)}M'
        : '${trim(count / 1000)}k';
  }

  String _formatDate(String raw) {
    final trimmed = raw.trim();
    if (trimmed.isEmpty) return '';
    if (trimmed.length >= 10 && trimmed[4] == '-' && trimmed[7] == '-') {
      return trimmed.substring(0, 10);
    }
    return trimmed;
  }

  String _cleanCaption(String raw) {
    final stripped = raw
        .replaceAll('<br />', ' ')
        .replaceAll('<br/>', ' ')
        .replaceAll('<br>', ' ')
        .replaceAll(_htmlTagPattern, ' ')
        .replaceAll(RegExp(r'\s+'), ' ')
        .trim();
    return stripped;
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final resolvedCardInfo = cardInfo ?? PtiloCardSettingsScope.of(context);
    final art = artwork;
    final mediaUrls = art.resolvedMediaUrls;
    final totalPages = art.pageCount > mediaUrls.length
        ? art.pageCount
        : mediaUrls.length;
    final effectiveRatio = (aspectRatio ?? art.aspectRatio).clamp(0.72, 1.55);
    final imageHeight = (lensWidth / effectiveRatio).clamp(176.0, 320.0);

    final classifiedTags = classifyAndSortCardTags(
      tags: art.tags,
      favoriteTags: favoriteTags,
      blockedTags: blockedTags,
      favoritesOnly: false,
    );
    const maxLensTags = 7;
    final dateText = _formatDate(art.createDate);
    final captionText = _cleanCaption(art.caption);

    return Column(
      key: ValueKey('ptilo_magnifier_lens_${art.id}'),
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        InkWell(
          onTap: () {
            VenireMagneticLensScope.dismiss(context);
            onOpenDetail();
          },
          child: SizedBox(
            height: imageHeight,
            width: double.infinity,
            child: Stack(
              fit: StackFit.expand,
              children: [
                PtiloAsyncImage(
                  isThumbnail: true,
                  decodeLogicalWidth: lensWidth * 1.2,
                  url: art.cardThumbnailUrlFor(
                    preferSample: resolvedCardInfo.preferSampleThumbnail,
                  ),
                  client: client,
                  fit: BoxFit.cover,
                  headers: art.mediaHeaders.isEmpty ? null : art.mediaHeaders,
                  fallbackTopColor: art.topColor,
                  fallbackBottomColor: art.bottomColor,
                ),
                const IgnorePointer(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        stops: [0.0, 0.24, 0.78, 1.0],
                        colors: [
                          Color(0x40000000),
                          Colors.transparent,
                          Colors.transparent,
                          Color(0x55000000),
                        ],
                      ),
                    ),
                  ),
                ),
                Positioned(
                  top: 8,
                  left: 8,
                  right: isKept ? 42 : 8,
                  child: IgnorePointer(
                    child: Wrap(
                      spacing: 4,
                      runSpacing: 4,
                      children: [
                        if (rankBadge != null)
                          _LensBadge(
                            label: '#$rankBadge',
                            background: scheme.primary,
                            foreground: scheme.onPrimary,
                          ),
                        if (totalPages > 1)
                          _LensBadge(
                            label: '${totalPages}P',
                            background: Colors.black.withValues(alpha: 0.66),
                            foreground: Colors.white,
                          ),
                        if (art.isAnimatedGif)
                          _LensBadge(
                            icon: const GlyphIcon(
                              AppGlyphs.play,
                              size: 11,
                              color: Colors.white,
                            ),
                            label: 'GIF',
                            background: Colors.black.withValues(alpha: 0.72),
                            foreground: Colors.white,
                          )
                        else if (art.mediaType != PtiloMediaLens.illust)
                          _LensBadge(
                            label: art.mediaType.label,
                            background: scheme.secondaryContainer.withValues(
                              alpha: 0.94,
                            ),
                            foreground: scheme.onSecondaryContainer,
                          ),
                        if (art.seriesId != null)
                          _LensBadge(
                            label: t.ptilo.series,
                            background: scheme.secondaryContainer,
                            foreground: scheme.onSecondaryContainer,
                          ),
                        if (art.isAi)
                          _LensBadge(
                            label: 'AI',
                            background: scheme.tertiaryContainer,
                            foreground: scheme.onTertiaryContainer,
                          ),
                        if (art.isR18)
                          _LensBadge(
                            label: 'R-18',
                            background: scheme.errorContainer,
                            foreground: scheme.onErrorContainer,
                          ),
                        if (metaBadge != null && metaBadge!.isNotEmpty)
                          _LensBadge(
                            label: metaBadge!,
                            background: scheme.secondaryContainer.withValues(
                              alpha: 0.94,
                            ),
                            foreground: scheme.onSecondaryContainer,
                          ),
                      ],
                    ),
                  ),
                ),
                if (isKept)
                  Positioned(
                    top: 8,
                    right: 8,
                    child: IgnorePointer(
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 6,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.secondaryContainer.withValues(
                            alpha: 0.94,
                          ),
                          borderRadius: BorderRadius.circular(8),
                        ),
                        child: GlyphIcon(
                          AppGlyphs.box,
                          size: 13,
                          color: scheme.onSecondaryContainer,
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(12, 10, 12, 12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(
                art.title,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: tt.titleSmall?.copyWith(
                  fontWeight: FontWeight.w800,
                  height: 1.25,
                ),
              ),
              if (art.seriesTitle != null && art.seriesTitle!.trim().isNotEmpty)
                Padding(
                  padding: const EdgeInsets.only(top: 2),
                  child: Text(
                    art.seriesTitle!.trim(),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.labelSmall?.copyWith(
                      color: scheme.primary,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              const SizedBox(height: 6),
              Row(
                children: [
                  Expanded(
                    child: PtiloArtistIdentityRow(
                      showName: true,
                      showAvatar: true,
                      authorName: art.artistName,
                      status: art.artistStatus,
                      avatarSize: 20,
                      compact: false,
                      onDarkOverlay: false,
                      onTap: () {
                        VenireMagneticLensScope.dismiss(context);
                        onOpenArtist();
                      },
                    ),
                  ),
                  const SizedBox(width: 6),
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      if (onToggleKeep != null)
                        IconButton(
                          padding: EdgeInsets.zero,
                          constraints: const BoxConstraints.tightFor(
                            width: 30,
                            height: 30,
                          ),
                          iconSize: 16,
                          tooltip: ptiloL10n(context, '本地留存', 'Keep'),
                          color: isKept
                              ? scheme.primary
                              : scheme.onSurfaceVariant,
                          onPressed: onToggleKeep,
                          icon: GlyphIcon(
                            AppGlyphs.box,
                            fill: isKept ? 1.0 : 0.0,
                          ),
                        ),
                      if (onQuickDownload != null)
                        IconButton(
                          padding: EdgeInsets.zero,
                          constraints: const BoxConstraints.tightFor(
                            width: 30,
                            height: 30,
                          ),
                          iconSize: 16,
                          tooltip: t.ptilo.quick_download,
                          color: scheme.onSurfaceVariant,
                          onPressed: onQuickDownload,
                          icon: const GlyphIcon(AppGlyphs.download),
                        ),
                      IconButton(
                        padding: EdgeInsets.zero,
                        constraints: const BoxConstraints.tightFor(
                          width: 30,
                          height: 30,
                        ),
                        iconSize: 17,
                        tooltip: ptiloL10n(context, '收藏', 'Bookmark'),
                        color: bookmarked
                            ? const Color(0xFFFF5252)
                            : scheme.onSurfaceVariant,
                        onPressed: onToggleBookmark,
                        icon: GlyphIcon(
                          AppGlyphs.heart,
                          fill: bookmarked ? 1.0 : 0.0,
                        ),
                      ),
                    ],
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Wrap(
                spacing: 6,
                runSpacing: 5,
                children: [
                  _LensMetricChip(
                    icon: const GlyphIcon(
                      AppGlyphs.heart,
                      fill: 1.0,
                      size: 11,
                      color: Color(0xFFFF6E6E),
                    ),
                    label: resolvedCardInfo.formatCount(art.bookmarkCount),
                  ),
                  if (art.totalViews > 0)
                    _LensMetricChip(
                      icon: GlyphIcon(
                        AppGlyphs.eye,
                        size: 11,
                        color: scheme.onSurfaceVariant,
                      ),
                      label: _formatShortCount(art.totalViews),
                    ),
                  if (art.width > 0 && art.height > 0)
                    _LensMetricChip(
                      label: '${art.width}×${art.height}',
                    ),
                  if (dateText.isNotEmpty)
                    _LensMetricChip(label: dateText),
                ],
              ),
              if (classifiedTags.isNotEmpty) ...[
                const SizedBox(height: 8),
                Wrap(
                  spacing: 4,
                  runSpacing: 4,
                  children: [
                    for (final tag in classifiedTags.take(maxLensTags))
                      PtiloTagMenuRegion(
                        tag: tag.name,
                        isFavorite: tag.kind == TagHighlightKind.favorite,
                        isMuted: tag.kind == TagHighlightKind.blocked,
                        openMenuOnTap: true,
                        onToggleFavorite: onToggleFavoriteTag == null
                            ? null
                            : () => onToggleFavoriteTag!(tag.name),
                        onToggleMute: onToggleMuteTag == null
                            ? null
                            : () => onToggleMuteTag!(tag.name),
                        onSearchTagFromMenu: onSearchTagFromMenu == null
                            ? null
                            : (selectedTag) {
                                VenireMagneticLensScope.dismiss(context);
                                onSearchTagFromMenu!(selectedTag);
                              },
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 6,
                            vertical: 2,
                          ),
                          decoration: BoxDecoration(
                            color: tag.kind == TagHighlightKind.favorite
                                ? scheme.primaryContainer
                                : tag.kind == TagHighlightKind.blocked
                                ? scheme.errorContainer
                                : scheme.surfaceContainerHighest,
                            borderRadius: BorderRadius.circular(6),
                          ),
                          child: Text(
                            '#${tag.name}',
                            style: TextStyle(
                              color: tag.kind == TagHighlightKind.favorite
                                  ? scheme.onPrimaryContainer
                                  : tag.kind == TagHighlightKind.blocked
                                  ? scheme.onErrorContainer
                                  : scheme.onSurfaceVariant,
                              fontSize: 10.5,
                              fontWeight: tag.kind == TagHighlightKind.normal
                                  ? FontWeight.w500
                                  : FontWeight.w700,
                            ),
                          ),
                        ),
                      ),
                    if (classifiedTags.length > maxLensTags)
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 6,
                          vertical: 2,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.surfaceContainerHighest,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          '+${classifiedTags.length - maxLensTags}',
                          style: TextStyle(
                            color: scheme.onSurfaceVariant,
                            fontSize: 10,
                          ),
                        ),
                      ),
                  ],
                ),
              ],
              if (captionText.isNotEmpty) ...[
                const SizedBox(height: 6),
                Text(
                  captionText,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: tt.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                    height: 1.35,
                  ),
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }
}

class _LensBadge extends StatelessWidget {
  const _LensBadge({
    required this.label,
    required this.background,
    required this.foreground,
    this.icon,
  });

  final String label;
  final Color background;
  final Color foreground;
  final Widget? icon;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2.5),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null) ...[icon!, const SizedBox(width: 3)],
          Text(
            label,
            style: TextStyle(
              color: foreground,
              fontSize: 10.5,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}

class _LensMetricChip extends StatelessWidget {
  const _LensMetricChip({required this.label, this.icon});

  final String label;
  final Widget? icon;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 6.5, vertical: 2.5),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHighest.withValues(alpha: 0.72),
        borderRadius: BorderRadius.circular(7),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null) ...[icon!, const SizedBox(width: 3.5)],
          Text(
            label,
            style: TextStyle(
              color: scheme.onSurfaceVariant,
              fontSize: 10.5,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}
