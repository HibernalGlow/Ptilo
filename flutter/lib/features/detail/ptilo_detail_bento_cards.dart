import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'translation/ptilo_detail_translation_scope.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/detail/ptilo_detail_bento_sections.dart';
export 'package:ptilo_flutter/features/detail/ptilo_detail_spatial_dock.dart';

/// CMP 基线 `作品详情` 顶部标题条（用于侧栏 46a-d 与圆顶 47d）。
class PtiloDetailPaneHeaderBar extends StatelessWidget {
  const PtiloDetailPaneHeaderBar({
    super.key,
    required this.title,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.sidebarPinned,
    required this.onChangeStyle,
    this.onTogglePinned,
    this.onPinToBubble,
    this.onClose,
    this.isNovel = false,
  });

  final String title;
  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final bool sidebarPinned;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)
  onChangeStyle;
  final VoidCallback? onTogglePinned;
  final VoidCallback? onPinToBubble;
  final VoidCallback? onClose;
  final bool isNovel;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      color: scheme.surfaceContainerLow,
      child: Row(
        children: [
          Container(
            width: 28,
            height: 28,
            decoration: BoxDecoration(
              color: isNovel
                  ? scheme.tertiaryContainer
                  : scheme.primaryContainer,
              borderRadius: BorderRadius.circular(10),
            ),
            alignment: Alignment.center,
            child: Icon(
              isNovel ? Icons.menu_book_rounded : Icons.article_rounded,
              size: 16,
              color: isNovel
                  ? scheme.onTertiaryContainer
                  : scheme.onPrimaryContainer,
            ),
          ),
          const SizedBox(width: 8),
          Text(
            title,
            style: Theme.of(context).textTheme.titleMedium
                ?.copyWith(fontWeight: FontWeight.w700),
          ),
          const Spacer(),
          if (presentationStyle == PtiloDetailPresentationStyle.sidePanel &&
              onTogglePinned != null) ...[
            Material(
              color: sidebarPinned
                  ? scheme.primaryContainer
                  : scheme.tertiaryContainer,
              shape: const StadiumBorder(),
              clipBehavior: Clip.antiAlias,
              child: InkWell(
                key: const ValueKey('ptilo_detail_pin_toggle'),
                onTap: onTogglePinned,
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 6,
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(
                        sidebarPinned
                            ? Icons.push_pin_rounded
                            : Icons.push_pin_outlined,
                        size: 14,
                        color: sidebarPinned
                            ? scheme.onPrimaryContainer
                            : scheme.onTertiaryContainer,
                      ),
                      const SizedBox(width: 4),
                      Text(
                        sidebarPinned ? '已固定' : '悬浮',
                        style: Theme.of(context).textTheme.labelMedium
                            ?.copyWith(
                              color: sidebarPinned
                                  ? scheme.onPrimaryContainer
                                  : scheme.onTertiaryContainer,
                              fontWeight: FontWeight.w600,
                            ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
            const SizedBox(width: 6),
          ],
          if (onPinToBubble != null) ...[
            IconButton.filledTonal(
              key: const ValueKey('ptilo_detail_pop_out_bubble_btn'),
              tooltip: isNovel ? '挂入阅读气泡栏' : '转为悬浮气泡',
              visualDensity: VisualDensity.compact,
              constraints: const BoxConstraints.tightFor(width: 34, height: 34),
              onPressed: onPinToBubble,
              icon: const Icon(Icons.picture_in_picture_alt_rounded, size: 17),
            ),
            const SizedBox(width: 6),
          ],
          PtiloDetailStyleSwitcher(
            presentationStyle: presentationStyle,
            sidebarSide: sidebarSide,
            onChangeStyle: onChangeStyle,
          ),
          if (onClose != null &&
              presentationStyle != PtiloDetailPresentationStyle.sidePanel) ...[
            const SizedBox(width: 6),
            IconButton.filledTonal(
              visualDensity: VisualDensity.compact,
              constraints: const BoxConstraints.tightFor(width: 34, height: 34),
              onPressed: onClose,
              icon: const Icon(Icons.close_rounded, size: 17),
            ),
          ],
        ],
      ),
    );
  }
}

/// CMP 基线多图缩略图胶囊底座（46a / 47a / 47c / 47d）：
/// 缩略圆方卡 + 圆形 `1/3` 计数徽章 + 多页图标。
class PtiloDetailThumbnailDockPill extends StatelessWidget {
  const PtiloDetailThumbnailDockPill({
    super.key,
    required this.pageCount,
    required this.activePage,
    required this.pageUrls,
    required this.artwork,
    required this.client,
    required this.onSelectPage,
  });

  final int pageCount;
  final int activePage;
  final List<String> pageUrls;
  final PtiloArtworkItem artwork;
  final PtiloCoreClient client;
  final ValueChanged<int> onSelectPage;

  static const _fallbackTints = [
    Color(0xFFDDE5D2),
    Color(0xFFBFE9EE),
    Color(0xFFCDE9A3),
    Color(0xFFD8E6C5),
  ];

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final visibleCount = pageCount.clamp(1, 6);
    return Material(
      color: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
      shape: const StadiumBorder(),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            for (var i = 0; i < visibleCount; i++) ...[
              if (i > 0) const SizedBox(width: 8),
              GestureDetector(
                onTap: () => onSelectPage(i),
                child: AnimatedContainer(
                  duration: VenireMotion.fastEffects,
                  curve: VenireMotion.standardSpatialCurve,
                  width: 36,
                  height: 36,
                  decoration: BoxDecoration(
                    color: _fallbackTints[i % _fallbackTints.length],
                    borderRadius: BorderRadius.circular(
                      i == activePage ? 11 : 18,
                    ),
                    border: i == activePage
                        ? Border.all(color: scheme.primary, width: 2.2)
                        : null,
                  ),
                  clipBehavior: Clip.antiAlias,
                  child: i < pageUrls.length && pageUrls[i].isNotEmpty
                      ? PtiloAsyncImage(
                          url: pageUrls[i],
                          client: client,
                          fit: BoxFit.cover,
                          fallbackTopColor:
                              _fallbackTints[i % _fallbackTints.length],
                          fallbackBottomColor:
                              _fallbackTints[i % _fallbackTints.length],
                        )
                      : null,
                ),
              ),
            ],
            const SizedBox(width: 8),
            Container(
              width: 36,
              height: 36,
              decoration: BoxDecoration(
                color: scheme.primaryContainer,
                shape: BoxShape.circle,
              ),
              alignment: Alignment.center,
              child: Text(
                '${activePage + 1}/$pageCount',
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: scheme.onPrimaryContainer,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
            const SizedBox(width: 8),
            Icon(Icons.style_rounded, size: 16, color: scheme.onSurfaceVariant),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻 CMP `SpatialActionAndHeroBlock`：
/// - 标题优先占自然宽度（最多 2 行），短标题时作者胶囊同行紧凑排布，长标题时作者自动让位换行；
/// - 作者胶囊悬停时背景 tonal 加深且右箭头平滑右移 3dp；
/// - 关注按钮与收藏按钮均采用 M3E 形状形变（圆角方形 ↔ 全圆胶囊）与自适应尺寸（48 / 44 / 40dp）；
/// - 收藏时播放心形弹性缩放动效。
class PtiloDetailIdentityActionCard extends StatefulWidget {
  const PtiloDetailIdentityActionCard({
    super.key,
    required this.artwork,
    required this.controller,
    required this.isBookmarked,
    required this.isKept,
    required this.isFollowed,
    required this.onOpenArtist,
    required this.onToggleFollow,
    required this.onDownload,
    required this.onToggleBookmark,
    required this.onToggleKeep,
    required this.onOpenReader,
    this.isWatchLater = false,
    this.onToggleWatchLater,
    this.showCompactHeader = true,
  });

  final PtiloArtworkItem artwork;
  final PtiloWorkspaceController controller;
  final bool isBookmarked, isKept, isFollowed, isWatchLater;
  final bool showCompactHeader;
  final VoidCallback onOpenArtist,
      onToggleFollow,
      onDownload,
      onToggleBookmark,
      onToggleKeep,
      onOpenReader;
  final VoidCallback? onToggleWatchLater;

  @override
  State<PtiloDetailIdentityActionCard> createState() =>
      _PtiloDetailIdentityActionCardState();
}

class _PtiloDetailIdentityActionCardState
    extends State<PtiloDetailIdentityActionCard>
    with SingleTickerProviderStateMixin {
  bool _authorHovered = false;
  late final AnimationController _heartBounce;
  late final Animation<double> _heartScale;

  @override
  void initState() {
    super.initState();
    _heartBounce = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 260),
    );
    _heartScale = TweenSequence<double>([
      TweenSequenceItem(tween: Tween(begin: 1.0, end: 0.80), weight: 20),
      TweenSequenceItem(tween: Tween(begin: 0.80, end: 1.24), weight: 40),
      TweenSequenceItem(tween: Tween(begin: 1.24, end: 1.0), weight: 40),
    ]).animate(CurvedAnimation(parent: _heartBounce, curve: Curves.easeOut));
  }

  @override
  void didUpdateWidget(covariant PtiloDetailIdentityActionCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.isBookmarked && !oldWidget.isBookmarked) {
      _heartBounce.forward(from: 0);
    }
  }

  @override
  void dispose() {
    _heartBounce.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.t.ptilo;
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final artwork = widget.artwork;
    final controller = widget.controller;
    final originalTitle = artwork.displayTitle(
      controller.translationStyle,
      controller.translationEnabled,
    );
    final title = PtiloDetailTranslationScope.display(context, artwork.title);
    final author = PtiloDetailTranslationScope.display(
      context,
      artwork.artistName.trim(),
      separator: ' / ',
    );
    const target = MaterialTapTargetSize.shrinkWrap;

    Widget action(
      IconData icon,
      String label,
      VoidCallback onPressed, {
      bool? selected,
      required double size,
      bool morphCircleWhenSelected = false,
      Widget? customIcon,
    }) {
      final isSelected = selected == true;
      final radius = morphCircleWhenSelected
          ? (isSelected ? size / 2 : 14.0)
          : 14.0;
      return AnimatedContainer(
        duration: VenireMotion.fastEffects,
        curve: VenireMotion.standardSpatialCurve,
        width: size,
        height: size,
        decoration: BoxDecoration(
          color: isSelected
              ? scheme.tertiaryContainer
              : scheme.secondaryContainer,
          borderRadius: BorderRadius.circular(radius),
        ),
        clipBehavior: Clip.antiAlias,
        child: Tooltip(
          message: label,
          child: InkWell(
            onTap: onPressed,
            child: Center(
              child:
                  customIcon ??
                  Icon(
                    icon,
                    size: size >= 46 ? 20 : 18,
                    color: isSelected
                        ? scheme.onTertiaryContainer
                        : scheme.onSecondaryContainer,
                  ),
            ),
          ),
        ),
      );
    }

    return DetailBentoSurface(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (widget.showCompactHeader) ...[
            SelectionArea(
              child: Wrap(
                spacing: 8,
                runSpacing: 8,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  Text(
                    title.trim().isEmpty
                        ? l10n.detail_untitled
                        : (title == artwork.title ? originalTitle : title),
                    key: const ValueKey('ptilo_detail_artwork_title'),
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: theme.textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const PtiloDetailTranslateAction(),
                  MouseRegion(
                    onEnter: (_) => setState(() => _authorHovered = true),
                    onExit: (_) => setState(() => _authorHovered = false),
                    child: FilledButton.tonal(
                      key: const ValueKey('ptilo_detail_author_pill'),
                      onPressed: widget.onOpenArtist,
                      style: FilledButton.styleFrom(
                        backgroundColor: _authorHovered
                            ? scheme.surfaceContainerHighest
                            : scheme.surfaceContainer,
                        foregroundColor: scheme.primary,
                        minimumSize: const Size(0, 34),
                        tapTargetSize: target,
                        shape: const StadiumBorder(),
                        padding: const EdgeInsets.fromLTRB(5, 4, 8, 4),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          PtiloAvatarImage(
                            url: artwork.authorAvatarUrl,
                            name: author,
                            client: controller.client,
                            size: 26,
                          ),
                          const SizedBox(width: 6),
                          Flexible(
                            child: Text(
                              author.isEmpty ? l10n.artist_homepage : author,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                          AnimatedPadding(
                            duration: VenireMotion.fastEffects,
                            curve: VenireMotion.standardSpatialCurve,
                            padding: EdgeInsets.only(
                              left: _authorHovered ? 3 : 0,
                            ),
                            child: Icon(
                              Icons.chevron_right_rounded,
                              size: 16,
                              color: _authorHovered
                                  ? scheme.primary
                                  : scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  FilledButton.tonal(
                    onPressed: widget.onToggleFollow,
                    style: FilledButton.styleFrom(
                      backgroundColor: widget.isFollowed
                          ? scheme.tertiaryContainer
                          : scheme.primaryContainer,
                      foregroundColor: widget.isFollowed
                          ? scheme.onTertiaryContainer
                          : scheme.onPrimaryContainer,
                      shape: widget.isFollowed
                          ? const StadiumBorder()
                          : RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(12),
                            ),
                      minimumSize: const Size(0, 32),
                      tapTargetSize: target,
                      padding: const EdgeInsets.symmetric(horizontal: 12),
                    ),
                    child: widget.isFollowed
                        ? Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(l10n.following),
                              const SizedBox(width: 4),
                              const Icon(Icons.check_rounded, size: 15),
                            ],
                          )
                        : Text('+ ${l10n.detail_follow}'),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 10),
          ],
          LayoutBuilder(
            builder: (context, constraints) {
              // 按可用宽度连续分级缩放收藏/操作按钮（>=320 → 48, 260..320 → 44, <260 → 40）
              final size = constraints.maxWidth >= 320
                  ? 48.0
                  : constraints.maxWidth >= 260
                  ? 44.0
                  : 40.0;
              return Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  action(
                    Icons.download_rounded,
                    l10n.download_original,
                    widget.onDownload,
                    size: size,
                  ),
                  action(
                    widget.isBookmarked
                        ? Icons.favorite_rounded
                        : Icons.favorite_border_rounded,
                    widget.isBookmarked ? l10n.remove_bookmark : l10n.bookmark,
                    () {
                      if (!widget.isBookmarked) {
                        _heartBounce.forward(from: 0);
                      }
                      widget.onToggleBookmark();
                    },
                    size: size,
                    selected: widget.isBookmarked,
                    morphCircleWhenSelected: true,
                    customIcon: ScaleTransition(
                      scale: _heartScale,
                      child: Icon(
                        widget.isBookmarked
                            ? Icons.favorite_rounded
                            : Icons.favorite_border_rounded,
                        size: size >= 46 ? 20 : 18,
                        color: widget.isBookmarked
                            ? scheme.onTertiaryContainer
                            : scheme.onSecondaryContainer,
                      ),
                    ),
                  ),
                  if (widget.onToggleWatchLater != null)
                    action(
                      Icons.schedule_rounded,
                      l10n.watch_later,
                      widget.onToggleWatchLater!,
                      size: size,
                      selected: widget.isWatchLater,
                      morphCircleWhenSelected: true,
                    ),
                  action(
                    widget.isKept
                        ? Icons.bookmark_rounded
                        : Icons.bookmark_border_rounded,
                    l10n.keep,
                    widget.onToggleKeep,
                    size: size,
                    selected: widget.isKept,
                    morphCircleWhenSelected: true,
                  ),
                  action(
                    Icons.menu_book_rounded,
                    l10n.detail_read,
                    widget.onOpenReader,
                    size: size,
                  ),
                  if (!widget.showCompactHeader)
                    const PtiloDetailTranslateAction(),
                ],
              );
            },
          ),
        ],
      ),
    );
  }
}

/// 居中悬浮详情页（47a / 47b）右侧顶栏迷你标题条。
class PtiloDetailFloatingTopMiniHeader extends StatelessWidget {
  const PtiloDetailFloatingTopMiniHeader({
    super.key,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.onChangeStyle,
    this.onPinToBubble,
    required this.onClose,
  });

  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)
  onChangeStyle;
  final VoidCallback? onPinToBubble;
  final VoidCallback onClose;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Row(
      children: [
        Flexible(
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHigh,
              borderRadius: BorderRadius.circular(999),
            ),
            child: Text(
              context.t.ptilo.detail_title,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(context).textTheme.labelMedium
                  ?.copyWith(fontWeight: FontWeight.w700),
            ),
          ),
        ),
        const Spacer(),
        if (onPinToBubble != null) ...[
          IconButton.filledTonal(
            key: const ValueKey('ptilo_detail_pop_out_bubble_btn'),
            tooltip: '转为悬浮气泡',
            visualDensity: VisualDensity.compact,
            constraints: const BoxConstraints.tightFor(width: 34, height: 34),
            onPressed: onPinToBubble,
            icon: const Icon(Icons.picture_in_picture_alt_rounded, size: 17),
          ),
          const SizedBox(width: 6),
        ],
        PtiloDetailStyleSwitcher(
          presentationStyle: presentationStyle,
          sidebarSide: sidebarSide,
          onChangeStyle: onChangeStyle,
        ),
        const SizedBox(width: 6),
        IconButton.filledTonal(
          visualDensity: VisualDensity.compact,
          constraints: const BoxConstraints.tightFor(width: 34, height: 34),
          onPressed: onClose,
          icon: const Icon(Icons.arrow_forward_rounded, size: 17),
        ),
      ],
    );
  }
}
