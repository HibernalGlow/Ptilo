import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_native_drag_drop/venire_native_drag_drop.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'translation/ptilo_detail_translation_scope.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_glyph_icons.dart';
import 'package:ptilo_flutter/core/ptilo_native_drag.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_platform_identities.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_download_feedback.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_expressive_follow_button.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_card_reaction_controls.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_inline_row.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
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
    final effectiveStyle = effectivePtiloDetailPresentationStyle(
      context,
      presentationStyle,
    );
    final activeLayoutIcon = PtiloDetailStyleSwitcher.activeIconFor(
      effectiveStyle,
      sidebarSide,
    );
    final activeLayoutLabel = PtiloDetailStyleSwitcher.activeLabelFor(
      effectiveStyle,
      sidebarSide,
    );
    final actions = <ConnectedButtonItem>[
      if (effectiveStyle == PtiloDetailPresentationStyle.sidePanel &&
          onTogglePinned != null)
        ConnectedButtonItem(
          key: const ValueKey('ptilo_detail_pin_toggle'),
          icon: VenireAutoGlyphIcon.fromIconData(
            sidebarPinned ? Icons.push_pin_rounded : Icons.push_pin_outlined,
          ),
          label: Text(sidebarPinned ? '已固定' : '悬浮'),
          tooltip: sidebarPinned ? '取消固定（切换为悬浮侧栏）' : '固定侧栏',
          selected: sidebarPinned,
          onPressed: onTogglePinned,
        ),
      if (onPinToBubble != null)
        ConnectedButtonItem(
          key: const ValueKey('ptilo_detail_pop_out_bubble_btn'),
          icon: const GlyphIcon(AppGlyphs.apps),
          tooltip: isNovel ? '挂入阅读气泡栏' : '转为悬浮气泡',
          onPressed: onPinToBubble,
        ),
      ConnectedButtonItem(
        key: const ValueKey('ptilo_detail_style_switcher'),
        icon: VenireAutoGlyphIcon.fromIconData(activeLayoutIcon),
        tooltip: '详情面板布局：$activeLayoutLabel',
        menuItemsBuilder: (_) => PtiloDetailStyleSwitcher.buildMenuItems(
          presentationStyle: effectiveStyle,
          sidebarSide: sidebarSide,
          onChangeStyle: onChangeStyle,
        ),
      ),
      if (onClose != null &&
          effectiveStyle != PtiloDetailPresentationStyle.sidePanel)
        ConnectedButtonItem(
          icon: const GlyphIcon(AppGlyphs.close),
          tooltip: context.t.ptilo.close,
          onPressed: onClose,
        ),
    ];

    return VenireExpressiveFloatingHeader(
      title: title,
      icon: isNovel ? Icons.menu_book_rounded : Icons.article_rounded,
      useTertiaryAccent: isNovel,
      actions: actions,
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
                          isThumbnail: true,
                          decodeLogicalWidth: 48,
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
            GlyphIcon(
              AppGlyphs.layers,
              size: 16,
              color: scheme.onSurfaceVariant,
            ),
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
    this.seriesTitle,
    this.onOpenSeries,
    this.isWatchLater = false,
    this.onToggleWatchLater,
    this.resolvedPixivUserId,
    this.onOpenPixivArtist,
    this.showCompactHeader = true,
    this.showDragOut = false,
  });

  final PtiloArtworkItem artwork;
  final PtiloWorkspaceController controller;
  final bool isBookmarked, isKept, isFollowed, isWatchLater;
  final bool showCompactHeader;
  final bool showDragOut;
  final VoidCallback onOpenArtist,
      onToggleFollow,
      onDownload,
      onToggleBookmark,
      onToggleKeep,
      onOpenReader;
  final String? seriesTitle;
  final VoidCallback? onOpenSeries;
  final VoidCallback? onToggleWatchLater;
  final String? resolvedPixivUserId;
  final VoidCallback? onOpenPixivArtist;

  @override
  State<PtiloDetailIdentityActionCard> createState() =>
      _PtiloDetailIdentityActionCardState();
}

class _PtiloDetailIdentityActionCardState
    extends State<PtiloDetailIdentityActionCard>
    with SingleTickerProviderStateMixin {
  bool _authorHovered = false;
  final PtiloCardReactionWheelSession _reactionWheel =
      PtiloCardReactionWheelSession();
  final VenireReactionWheelController _inlineReactionWheel =
      VenireReactionWheelController();
  late final AnimationController _heartBounce;
  late final Animation<double> _heartScale;

  @override
  void initState() {
    super.initState();
    _heartBounce = AnimationController(
      vsync: this,
      duration: VenireMotion.defaultEffects,
    );
    _heartScale = TweenSequence<double>([
      TweenSequenceItem(tween: Tween(begin: 1.0, end: 0.80), weight: 20),
      TweenSequenceItem(tween: Tween(begin: 0.80, end: 1.24), weight: 40),
      TweenSequenceItem(tween: Tween(begin: 1.24, end: 1.0), weight: 40),
    ]).animate(
      CurvedAnimation(
        parent: _heartBounce,
        curve: VenireMotion.standardSpatialCurve,
      ),
    );
  }

  @override
  void didUpdateWidget(covariant PtiloDetailIdentityActionCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.isKept != widget.isKept) {
      PtiloReactionScope.maybeOf(context)?.reconcileExternalArtworkKeep(
        widget.artwork,
        isKept: widget.isKept,
      );
    }
    if (widget.isBookmarked && !oldWidget.isBookmarked) {
      _heartBounce.forward(from: 0);
    }
  }

  @override
  void dispose() {
    _reactionWheel.dispose();
    _inlineReactionWheel.dispose();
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

    return DetailBentoSurface(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (widget.showCompactHeader) ...[
            LayoutBuilder(
              builder: (context, headerConstraints) {
                final maxHeaderW = headerConstraints.maxWidth.isFinite
                    ? headerConstraints.maxWidth
                    : 360.0;
                return SelectionArea(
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
                      if (artwork.artistId.trim().isNotEmpty)
                        ConstrainedBox(
                          key: const ValueKey(
                            'ptilo_detail_author_follow_cluster',
                          ),
                          constraints: BoxConstraints(maxWidth: maxHeaderW),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Flexible(
                                child: MouseRegion(
                                  onEnter: (_) =>
                                      setState(() => _authorHovered = true),
                                  onExit: (_) =>
                                      setState(() => _authorHovered = false),
                                  child: FilledButton.tonal(
                                    key: const ValueKey(
                                      'ptilo_detail_author_pill',
                                    ),
                                    onPressed: widget.onOpenArtist,
                                    style: FilledButton.styleFrom(
                                      backgroundColor: _authorHovered
                                          ? scheme.surfaceContainerHighest
                                          : scheme.surfaceContainer,
                                      foregroundColor: scheme.primary,
                                      minimumSize: const Size(0, 34),
                                      tapTargetSize: target,
                                      shape: const StadiumBorder(),
                                      padding: const EdgeInsets.fromLTRB(
                                        5,
                                        4,
                                        8,
                                        4,
                                      ),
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
                                            author.isEmpty
                                                ? l10n.artist_homepage
                                                : author,
                                            maxLines: 1,
                                            overflow: TextOverflow.ellipsis,
                                          ),
                                        ),
                                        AnimatedPadding(
                                          duration: VenireMotion.fastEffects,
                                          curve:
                                              VenireMotion.standardSpatialCurve,
                                          padding: EdgeInsets.only(
                                            left: _authorHovered ? 3 : 0,
                                          ),
                                          child: GlyphIcon(
                                            AppGlyphs.chevronForward,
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
                              ),
                              if (widget.onOpenPixivArtist != null) ...[
                                const SizedBox(width: 6),
                                PtiloPixivJumpButton(
                                  key: const ValueKey(
                                    'ptilo_detail_author_pixiv_btn',
                                  ),
                                  pixivUserId: widget.resolvedPixivUserId,
                                  compact: true,
                                  onPressed: widget.onOpenPixivArtist!,
                                ),
                              ],
                              const SizedBox(width: 6),
                              PtiloExpressiveFollowButton(
                                key: const ValueKey('ptilo_detail_follow_btn'),
                                isFollowed: widget.isFollowed,
                                followLabel: l10n.detail_follow,
                                followingLabel: l10n.following,
                                onPressed: widget.onToggleFollow,
                              ),
                            ],
                          ),
                        ),
                  if ((widget.seriesTitle ?? artwork.seriesTitle ?? '')
                      .trim()
                      .isNotEmpty)
                    Material(
                      color: scheme.secondaryContainer.withValues(alpha: 0.85),
                      shape: VenireShapeTokens.pill(),
                      clipBehavior: Clip.antiAlias,
                      child: InkWell(
                        key: const ValueKey('ptilo_illust_series_btn'),
                        onTap: widget.onOpenSeries,
                        child: Padding(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 11,
                            vertical: 6,
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              GlyphIcon(
                                AppGlyphs.openBook,
                                fill: 1.0,
                                size: 14,
                                color: scheme.onSecondaryContainer,
                              ),
                              const SizedBox(width: 5),
                              Flexible(
                                child: Text(
                                  '系列 · 《${(widget.seriesTitle ?? artwork.seriesTitle ?? '').trim()}》',
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: theme.textTheme.labelMedium?.copyWith(
                                    color: scheme.onSecondaryContainer,
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                              ),
                              const SizedBox(width: 3),
                              GlyphIcon(
                                AppGlyphs.chevronForward,
                                size: 14,
                                color: scheme.onSecondaryContainer,
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                    ],
                  ),
                );
              },
            ),
            const SizedBox(height: 10),
          ],
          LayoutBuilder(
            builder: (context, constraints) {
              final height = constraints.maxWidth >= 320
                  ? 42.0
                  : constraints.maxWidth >= 260
                  ? 38.0
                  : 36.0;
              final sizeTier = constraints.maxWidth >= 320
                  ? ConnectedButtonSize.m
                  : ConnectedButtonSize.s;
              final iconSize = height >= 42 ? 18.0 : 16.0;
              final reactionStore = PtiloReactionScope.maybeOf(context);
              final reactionKey = PtiloReactionStore.artworkSubjectKey(artwork);
              reactionStore?.ensureLoaded(
                PtiloReactionSubject.artwork,
                reactionKey,
                initialKeptHint: widget.isKept,
              );
              return ListenableBuilder(
                listenable: Listenable.merge([controller, ?reactionStore]),
                builder: (context, _) {
                  final dlTask = findPtiloArtworkDownloadTask(
                    controller,
                    artwork,
                  );
                  final dlActive = isPtiloDownloadTaskActive(dlTask);
                  final dlDone = dlTask?.status == 'completed';
                  final effectiveKept =
                      reactionStore?.isArtworkKeptEffective(
                        artwork,
                        fallbackKept: widget.isKept,
                      ) ??
                      widget.isKept;
                  return Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        crossAxisAlignment: WrapCrossAlignment.center,
                        children: [
                          ConnectedButtonGroup(
                            size: sizeTier,
                            height: height,
                            autoOverflow: true,
                            items: [
                              ConnectedButtonItem(
                                icon: PtiloDetailDownloadButtonIcon(
                                  task: dlTask,
                                  size: iconSize,
                                ),
                                tooltip: ptiloDetailDownloadTooltip(
                                  context,
                                  dlTask,
                                ),
                                overflowLabel: ptiloDetailDownloadTooltip(
                                  context,
                                  dlTask,
                                ),
                                selected: dlActive || dlDone,
                                onPressed: () => triggerPtiloDetailDownload(
                                  context,
                                  controller,
                                  artwork,
                                ),
                              ),
                              ConnectedButtonItem(
                                icon: ScaleTransition(
                                  scale: _heartScale,
                                  child: AnimatedGlyphIcon(
                                    AppGlyphs.heart,
                                    filled: widget.isBookmarked,
                                    size: iconSize,
                                    color: widget.isBookmarked
                                        ? scheme.onSecondaryContainer
                                        : scheme.onSurfaceVariant,
                                  ),
                                ),
                                tooltip: widget.isBookmarked
                                    ? l10n.remove_bookmark
                                    : l10n.bookmark,
                                overflowLabel: widget.isBookmarked
                                    ? l10n.remove_bookmark
                                    : l10n.bookmark,
                                selected: widget.isBookmarked,
                                onPressed: () {
                                  if (!widget.isBookmarked) {
                                    _heartBounce.forward(from: 0);
                                  }
                                  widget.onToggleBookmark();
                                },
                              ),
                              if (widget.onToggleWatchLater != null)
                                ConnectedButtonItem(
                                  icon: PtiloGlyphIcon.fromIconData(
                                    Icons.schedule_rounded,
                                    filled: widget.isWatchLater,
                                    animated: true,
                                    size: iconSize,
                                  ),
                                  tooltip: l10n.watch_later,
                                  overflowLabel: l10n.watch_later,
                                  selected: widget.isWatchLater,
                                  onPressed: widget.onToggleWatchLater,
                                ),
                              ConnectedButtonItem(
                                key: const ValueKey('ptilo_detail_keep_btn'),
                                icon: PtiloGlyphIcon.fromIconData(
                                  effectiveKept
                                      ? Icons.bookmark_rounded
                                      : Icons.bookmark_border_rounded,
                                  filled: effectiveKept,
                                  animated: true,
                                  size: iconSize,
                                ),
                                tooltip: l10n.keep,
                                overflowLabel: l10n.keep,
                                selected: effectiveKept,
                                onPressed: widget.onToggleKeep,
                                onLongPressAnchored: reactionStore == null
                                    ? null
                                    : (anchorOf) {
                                        final rect = anchorOf();
                                        if (rect == null) return;
                                        _reactionWheel.openSticky(
                                          context,
                                          globalPosition: rect.center,
                                          store: reactionStore,
                                          subject: PtiloReactionSubject.artwork,
                                          subjectKey: reactionKey,
                                          artwork: artwork,
                                        );
                                      },
                              ),
                              ConnectedButtonItem(
                                icon: PtiloGlyphIcon.fromIconData(
                                  Icons.menu_book_rounded,
                                  size: iconSize,
                                ),
                                tooltip: l10n.detail_read,
                                overflowLabel: l10n.detail_read,
                                onPressed: widget.onOpenReader,
                              ),
                              ConnectedButtonItem(
                                key: const ValueKey(
                                  'ptilo_detail_open_browser_btn',
                                ),
                                icon: PtiloGlyphIcon.fromIconData(
                                  Icons.open_in_new_rounded,
                                  size: iconSize,
                                ),
                                tooltip: '在浏览器打开原站',
                                overflowLabel: '在浏览器打开原站',
                                onPressed: () =>
                                    controller.openArtworkInBrowser(artwork),
                              ),
                            ],
                          ),
                          PtiloDetailTranslateAction(height: height),
                          if (widget.showDragOut)
                            _PtiloDetailDragAction(
                              artwork: artwork,
                              controller: controller,
                            ),
                          if (reactionStore != null && reactionKey.isNotEmpty)
                            ...ptiloBuildInlineReactionChipWidgets(
                              context,
                              store: reactionStore,
                              subject: PtiloReactionSubject.artwork,
                              subjectKey: reactionKey,
                              wheelController: _inlineReactionWheel,
                              artwork: artwork,
                            ),
                        ],
                      ),
                      PtiloDetailDownloadProgressBanner(
                        controller: controller,
                        artwork: artwork,
                      ),
                    ],
                  );
                },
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
    this.onCollapseSide,
    this.moreMenuItemsBuilder,
    required this.onClose,
  });

  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)
  onChangeStyle;
  final VoidCallback? onPinToBubble;
  final VoidCallback? onCollapseSide;
  final List<VenireMoreMenuItem> Function(BuildContext context)?
  moreMenuItemsBuilder;
  final VoidCallback onClose;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final l10n = context.t.ptilo;
    final effectiveStyle = effectivePtiloDetailPresentationStyle(
      context,
      presentationStyle,
    );
    final extraMenuItems = moreMenuItemsBuilder?.call(context) ?? const [];
    final actions = <ConnectedButtonItem>[
      if (onPinToBubble != null)
        ConnectedButtonItem(
          key: const ValueKey('ptilo_detail_pop_out_bubble_btn'),
          icon: const GlyphIcon(AppGlyphs.apps),
          tooltip: '转为悬浮气泡',
          overflowLabel: '转为悬浮气泡',
          onPressed: onPinToBubble,
        ),
      PtiloDetailStyleSwitcher.buildConnectedItem(
        presentationStyle: effectiveStyle,
        sidebarSide: sidebarSide,
        onChangeStyle: onChangeStyle,
      ),
      if (onCollapseSide != null)
        ConnectedButtonItem(
          icon: const GlyphIcon(AppGlyphs.chevronForward),
          tooltip: l10n.collapse,
          overflowLabel: l10n.collapse,
          onPressed: onCollapseSide,
        ),
      ConnectedButtonItem(
        icon: const GlyphIcon(AppGlyphs.arrowForward),
        tooltip: l10n.close,
        overflowLabel: l10n.close,
        onPressed: onClose,
      ),
    ];

    return LayoutBuilder(
      builder: (context, constraints) {
        final showTitlePill = constraints.maxWidth >= 310;
        final maxVisible = constraints.maxWidth >= 350
            ? 4
            : constraints.maxWidth >= 230
            ? 3
            : 2;
        return Row(
          children: [
            if (showTitlePill) ...[
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 6,
                ),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  l10n.detail_title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelMedium
                      ?.copyWith(fontWeight: FontWeight.w700),
                ),
              ),
              const SizedBox(width: 8),
            ],
            const Spacer(),
            ConnectedButtonGroup(
              size: ConnectedButtonSize.xs,
              height: 34,
              maxVisibleItems: maxVisible,
              overflowKey: const ValueKey('ptilo_detail_more_menu'),
              overflowTooltip: l10n.more_actions,
              overflowMenuItems: extraMenuItems,
              items: actions,
            ),
          ],
        );
      },
    );
  }
}

/// 详情页拖出入口：放在动作区，不覆盖主图。
class _PtiloDetailDragAction extends StatelessWidget {
  const _PtiloDetailDragAction({
    required this.artwork,
    required this.controller,
  });

  final PtiloArtworkItem artwork;
  final PtiloWorkspaceController controller;

  @override
  Widget build(BuildContext context) {
    if (!nativeDragSupported) return const SizedBox.shrink();
    final payload = artworkDragPayload(artwork, controller.client);
    if (payload == null) return const SizedBox.shrink();

    final thumbUrl = artwork.cardThumbnailUrl.isNotEmpty
        ? artwork.cardThumbnailUrl
        : artwork.previewUrl;
    final preview = thumbUrl.isEmpty
        ? null
        : SizedBox(
            width: 132,
            height: 132,
            child: ClipRRect(
              borderRadius: BorderRadius.circular(16),
              child: PtiloAsyncImage(
                url: thumbUrl,
                client: controller.client,
                headers: artwork.mediaHeaders,
                isThumbnail: true,
                fit: BoxFit.cover,
                decodeLogicalWidth: 264,
                fallbackTopColor: artwork.topColor,
                fallbackBottomColor: artwork.bottomColor,
              ),
            ),
          );
    final l10n = context.t.ptilo;
    return NativeDragSource(
      payload: payload,
      dragPreview: preview,
      child: PtiloStandaloneActionPill(
        icon: Icons.open_with_rounded,
        label: l10n.drag_out,
        onTap: () {
          ScaffoldMessenger.maybeOf(context)?.showSnackBar(
            SnackBar(
              content: Text(l10n.drag_out_hint),
              duration: const Duration(seconds: 2),
            ),
          );
        },
      ),
    );
  }
}
