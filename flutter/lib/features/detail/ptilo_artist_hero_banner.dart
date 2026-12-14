part of 'ptilo_detail_and_workspace_views.dart';

/// Parfait 风格画师主页背景图 Hero 横幅：
/// - 优先展示画师在 Pixiv 设置的真实背景图 (`backgroundImageUrl`)，点击或点右上角按钮可全屏无损缩放查看；
/// - 若画师未设置背景图，则自动取其代表作生成柔和毛玻璃氛围底图，保持视觉统一；
/// - 底部叠加渐变蒙版、可点击放大的画师头像、昵称/UID、简介节选、关注按钮与核心作品统计。
class _PtiloArtistHeroBanner extends StatelessWidget {
  const _PtiloArtistHeroBanner({
    super.key,
    required this.controller,
    required this.artistId,
    required this.displayName,
    required this.profile,
    required this.avatarUrl,
    required this.followed,
    required this.followBusy,
    required this.onToggleFollow,
    this.fallbackArtworkUrl,
    this.onOpenInfoTab,
    this.isExternal = false,
    this.identity,
    this.resolvedPixivUserId,
    this.onOpenPixiv,
  });

  final PtiloWorkspaceController controller;
  final String artistId;
  final String displayName;
  final PtiloUserDetail? profile;
  final String avatarUrl;
  final bool followed;
  final bool followBusy;
  final VoidCallback? onToggleFollow;
  final String? fallbackArtworkUrl;
  final VoidCallback? onOpenInfoTab;
  final bool isExternal;
  final PtiloArtistIdentitySnapshot? identity;
  final String? resolvedPixivUserId;
  final VoidCallback? onOpenPixiv;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final labels = context.t.ptilo;
    final p = profile;
    final rawBg = p?.backgroundImageUrl.trim() ?? '';
    final bgUrl = rawBg.isNotEmpty
        ? rawBg
        : (identity?.bannerUrl.trim() ?? '');
    final hasRealBackground = bgUrl.isNotEmpty;
    final fallbackUrl = fallbackArtworkUrl?.trim() ?? '';
    final rawAvatar =
        (p?.avatarUrl.trim().isNotEmpty == true ? p!.avatarUrl : avatarUrl)
            .trim();
    final effectiveAvatar = rawAvatar.isNotEmpty
        ? rawAvatar
        : (identity?.avatarUrl.trim() ?? '');
    final idName = identity?.displayName.trim() ?? '';
    final name = p?.name.trim().isNotEmpty == true
        ? p!.name
        : (idName.isNotEmpty && idName != artistId ? idName : displayName);
    final rawBio = p?.comment.trim().isNotEmpty == true
        ? p!.comment.trim()
        : (identity?.bio.trim() ?? '');
    final bio = rawBio.replaceAll(RegExp(r'\s+'), ' ');

    final metrics = <(String, int)>[
      if (p != null) ...[
        (labels.illustrations, p.totalIllusts),
        if (p.totalManga > 0) (labels.manga, p.totalManga),
        if (p.totalNovels > 0) (labels.novels, p.totalNovels),
        if (p.totalFollowUsers > 0)
          (labels.artist_workspace_following, p.totalFollowUsers),
        if (p.totalIllustBookmarksPublic > 0)
          (labels.artist_workspace_bookmarks, p.totalIllustBookmarksPublic),
      ],
    ];

    void openBackgroundViewer() {
      if (!hasRealBackground) return;
      _showPtiloArtistImageViewer(
        context,
        imageUrl: bgUrl,
        title: '$name · 背景图',
        client: controller.client,
      );
    }

    void openAvatarViewer() {
      if (effectiveAvatar.isEmpty) return;
      _showPtiloArtistImageViewer(
        context,
        imageUrl: effectiveAvatar,
        title: '$name · 头像',
        client: controller.client,
      );
    }

    return LayoutBuilder(
      builder: (context, constraints) {
        final wide = constraints.maxWidth >= 720;
        final bannerHeight = wide ? 214.0 : 176.0;

        Widget backdrop;
        if (hasRealBackground) {
          backdrop = PtiloAsyncImage(
            url: bgUrl,
            client: controller.client,
            fit: BoxFit.cover,
            isThumbnail: true,
            decodeLogicalWidth: wide ? 1280 : 800,
          );
        } else if (fallbackUrl.isNotEmpty) {
          backdrop = ImageFiltered(
            imageFilter: ui.ImageFilter.blur(sigmaX: 16, sigmaY: 16),
            child: Transform.scale(
              scale: 1.08,
              child: PtiloAsyncImage(
                url: fallbackUrl,
                client: controller.client,
                fit: BoxFit.cover,
                isThumbnail: true,
                decodeLogicalWidth: 360,
              ),
            ),
          );
        } else {
          backdrop = DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
                colors: [
                  scheme.primaryContainer.withValues(alpha: 0.55),
                  scheme.tertiaryContainer.withValues(alpha: 0.35),
                  scheme.surfaceContainerHigh,
                ],
              ),
            ),
          );
        }

        final subtitleParts = <String>[
          if (p != null && p.account.trim().isNotEmpty) '@${p.account.trim()}',
          if (p != null && p.id > 0) 'UID ${p.id}',
          if (p != null && p.region.trim().isNotEmpty) p.region.trim(),
        ];

        return Padding(
          padding: const EdgeInsets.fromLTRB(12, 4, 12, 8),
          child: ClipRSuperellipse(
            borderRadius: BorderRadius.circular(24),
            child: DecoratedBox(
              decoration: BoxDecoration(
                color: scheme.surfaceContainerLow,
                border: Border.all(
                  color: scheme.outlineVariant.withValues(alpha: 0.35),
                ),
                borderRadius: BorderRadius.circular(24),
              ),
              child: Stack(
                children: [
                  // 背景图层（支持点击查看高清背景图）
                  Positioned.fill(
                    child: GestureDetector(
                      key: const ValueKey('ptilo_artist_hero_bg_tap'),
                      behavior: HitTestBehavior.opaque,
                      onTap: hasRealBackground ? openBackgroundViewer : null,
                      child: Stack(
                        fit: StackFit.expand,
                        children: [
                          backdrop,
                          DecoratedBox(
                            decoration: BoxDecoration(
                              gradient: LinearGradient(
                                begin: Alignment.topCenter,
                                end: Alignment.bottomCenter,
                                stops: const [0.0, 0.38, 0.72, 1.0],
                                colors: [
                                  Colors.black.withValues(
                                    alpha: hasRealBackground ? 0.14 : 0.08,
                                  ),
                                  scheme.surface.withValues(alpha: 0.24),
                                  scheme.surface.withValues(alpha: 0.86),
                                  scheme.surface.withValues(alpha: 0.97),
                                ],
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  // 右上角高清背景图查看浮标
                  if (hasRealBackground)
                    Positioned(
                      top: 10,
                      right: 10,
                      child: Material(
                        color: Colors.black.withValues(alpha: 0.48),
                        shape: const StadiumBorder(),
                        clipBehavior: Clip.antiAlias,
                        child: InkWell(
                          key: const ValueKey('ptilo_artist_hero_view_bg_btn'),
                          onTap: openBackgroundViewer,
                          child: Padding(
                            padding: EdgeInsets.symmetric(
                              horizontal: wide ? 11 : 9,
                              vertical: 6,
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              spacing: 5,
                              children: [
                                const GlyphIcon(
                                  AppGlyphs.fullscreen,
                                  size: 14,
                                  color: Colors.white,
                                ),
                                Text(
                                  '查看背景图',
                                  style: theme.textTheme.labelSmall?.copyWith(
                                    color: Colors.white,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ),
                  // 前景内容：预留上方可视背景高度，底部排布头像、信息与统计
                  ConstrainedBox(
                    constraints: BoxConstraints(minHeight: bannerHeight),
                    child: Padding(
                      padding: EdgeInsets.fromLTRB(
                        14,
                        hasRealBackground
                            ? (wide ? 96 : 74)
                            : (wide ? 54 : 40),
                        14,
                        12,
                      ),
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        crossAxisAlignment: CrossAxisAlignment.start,
                        spacing: 8,
                        children: [
                          Row(
                            crossAxisAlignment: CrossAxisAlignment.center,
                            spacing: 12,
                            children: [
                              GestureDetector(
                                key: const ValueKey(
                                  'ptilo_artist_hero_avatar_tap',
                                ),
                                onTap: effectiveAvatar.isNotEmpty
                                    ? openAvatarViewer
                                    : null,
                                child: Container(
                                  padding: const EdgeInsets.all(2.5),
                                  decoration: BoxDecoration(
                                    shape: BoxShape.circle,
                                    color: scheme.surface,
                                    boxShadow: [
                                      BoxShadow(
                                        color: Colors.black.withValues(
                                          alpha: 0.18,
                                        ),
                                        blurRadius: 8,
                                        offset: const Offset(0, 2),
                                      ),
                                    ],
                                  ),
                                  child: PtiloAvatarImage(
                                    url: effectiveAvatar,
                                    name: name,
                                    client: controller.client,
                                    size: wide ? 58 : 50,
                                  ),
                                ),
                              ),
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  mainAxisSize: MainAxisSize.min,
                                  spacing: 2,
                                  children: [
                                    Row(
                                      spacing: 6,
                                      children: [
                                        Flexible(
                                          child: Text(
                                            name,
                                            maxLines: 1,
                                            overflow: TextOverflow.ellipsis,
                                            style:
                                                (wide
                                                        ? theme
                                                              .textTheme
                                                              .titleLarge
                                                        : theme
                                                              .textTheme
                                                              .titleMedium)
                                                    ?.copyWith(
                                                      fontWeight:
                                                          FontWeight.w800,
                                                    ),
                                          ),
                                        ),
                                        if (p?.isPremium == true)
                                          Container(
                                            padding: const EdgeInsets.symmetric(
                                              horizontal: 6,
                                              vertical: 2,
                                            ),
                                            decoration: BoxDecoration(
                                              color: scheme.primaryContainer,
                                              borderRadius:
                                                  BorderRadius.circular(999),
                                            ),
                                            child: Row(
                                              mainAxisSize: MainAxisSize.min,
                                              spacing: 2,
                                              children: [
                                                GlyphIcon(
                                                  AppGlyphs.star,
                                                  fill: 1.0,
                                                  size: 11,
                                                  color:
                                                      scheme.onPrimaryContainer,
                                                ),
                                                Text(
                                                  'PRO',
                                                  style: theme
                                                      .textTheme
                                                      .labelSmall
                                                      ?.copyWith(
                                                        fontSize: 10,
                                                        fontWeight:
                                                            FontWeight.w800,
                                                        color: scheme
                                                            .onPrimaryContainer,
                                                      ),
                                                ),
                                              ],
                                            ),
                                          ),
                                      ],
                                    ),
                                    if (subtitleParts.isNotEmpty)
                                      Text(
                                        subtitleParts.join(' · '),
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: theme.textTheme.labelSmall
                                            ?.copyWith(
                                              color: scheme.onSurfaceVariant,
                                            ),
                                      ),
                                  ],
                                ),
                              ),
                              if (isExternal && onOpenPixiv != null) ...[
                                PtiloPixivJumpButton(
                                  key: const ValueKey(
                                    'ptilo_artist_hero_pixiv_btn',
                                  ),
                                  pixivUserId: resolvedPixivUserId,
                                  compact: true,
                                  onPressed: onOpenPixiv!,
                                ),
                                const SizedBox(width: 6),
                              ],
                              if ((!isExternal && p != null) ||
                                  (isExternal && onToggleFollow != null))
                                FilledButton.tonalIcon(
                                  key: const ValueKey(
                                    'ptilo_artist_hero_follow_btn',
                                  ),
                                  style: FilledButton.styleFrom(
                                    shape: const StadiumBorder(),
                                    visualDensity: VisualDensity.compact,
                                    backgroundColor: followed
                                        ? scheme.surfaceContainerHighest
                                        : scheme.primaryContainer,
                                    foregroundColor: followed
                                        ? scheme.onSurface
                                        : scheme.onPrimaryContainer,
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 12,
                                      vertical: 6,
                                    ),
                                  ),
                                  onPressed: followBusy ? null : onToggleFollow,
                                  icon: VenireAutoGlyphIcon.fromIconData(
                                    followed
                                        ? Icons.check_rounded
                                        : Icons.person_add_rounded,
                                    size: 15,
                                  ),
                                  label: Text(
                                    followed
                                        ? labels.following
                                        : labels.artist_workspace_follow,
                                    style: theme.textTheme.labelMedium
                                        ?.copyWith(fontWeight: FontWeight.w700),
                                  ),
                                ),
                            ],
                          ),
                          if (bio.isNotEmpty)
                            GestureDetector(
                              onTap: onOpenInfoTab,
                              child: Text(
                                bio,
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: theme.textTheme.bodySmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                  height: 1.35,
                                ),
                              ),
                            ),
                          if (identity != null &&
                              identity!.platformIds.isNotEmpty)
                            PtiloArtistPlatformIdentityStrip(
                              controller: controller,
                              platformIds: identity!.platformIds,
                            ),
                          if (metrics.isNotEmpty)
                            SingleChildScrollView(
                              scrollDirection: Axis.horizontal,
                              primary: false,
                              child: Row(
                                spacing: 6,
                                children: [
                                  for (final (label, count) in metrics)
                                    Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 9,
                                        vertical: 3,
                                      ),
                                      decoration: BoxDecoration(
                                        color: scheme.surfaceContainerHigh
                                            .withValues(alpha: 0.85),
                                        borderRadius: BorderRadius.circular(
                                          999,
                                        ),
                                      ),
                                      child: Text(
                                        labels.artist_workspace_count(
                                          label: label,
                                          count: count,
                                        ),
                                        style: theme.textTheme.labelSmall
                                            ?.copyWith(
                                              fontWeight: FontWeight.w600,
                                              color: scheme.onSurfaceVariant,
                                            ),
                                      ),
                                    ),
                                ],
                              ),
                            ),
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }
}

/// 全屏沉浸式画师背景图 / 头像查看器（支持双指缩放、双击放大与复制链接）。
Future<void> _showPtiloArtistImageViewer(
  BuildContext context, {
  required String imageUrl,
  required String title,
  required PtiloCoreClient client,
}) {
  return showGeneralDialog<void>(
    context: context,
    barrierDismissible: true,
    barrierLabel: title,
    barrierColor: Colors.black.withValues(alpha: 0.9),
    transitionDuration: VenireMotion.fastEffects,
    pageBuilder: (dialogCtx, _, _) => _PtiloArtistImageViewerDialog(
      imageUrl: imageUrl,
      title: title,
      client: client,
    ),
    transitionBuilder: (_, anim, _, child) => FadeTransition(
      opacity: CurvedAnimation(
        parent: anim,
        curve: VenireMotion.standardSpatialCurve,
      ),
      child: child,
    ),
  );
}

class _PtiloArtistImageViewerDialog extends StatefulWidget {
  const _PtiloArtistImageViewerDialog({
    required this.imageUrl,
    required this.title,
    required this.client,
  });

  final String imageUrl;
  final String title;
  final PtiloCoreClient client;

  @override
  State<_PtiloArtistImageViewerDialog> createState() =>
      _PtiloArtistImageViewerDialogState();
}

class _PtiloArtistImageViewerDialogState
    extends State<_PtiloArtistImageViewerDialog> {
  final TransformationController _transform = TransformationController();
  bool _zoomed = false;

  @override
  void dispose() {
    _transform.dispose();
    super.dispose();
  }

  void _toggleDoubleTapZoom(TapDownDetails details) {
    if (_zoomed) {
      _transform.value = Matrix4.identity();
      _zoomed = false;
      return;
    }
    const scale = 2.4;
    final pos = details.localPosition;
    _transform.value = Matrix4.identity()
      ..translateByDouble(-pos.dx * (scale - 1), -pos.dy * (scale - 1), 0, 1)
      ..scaleByDouble(scale, scale, 1, 1);
    _zoomed = true;
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.transparent,
      body: SafeArea(
        child: Stack(
          fit: StackFit.expand,
          children: [
            GestureDetector(
              onTap: () => Navigator.of(context).pop(),
              onDoubleTapDown: _toggleDoubleTapZoom,
              onDoubleTap: () {},
              child: InteractiveViewer(
                transformationController: _transform,
                minScale: 0.8,
                maxScale: 5.0,
                child: Center(
                  child: PtiloAsyncImage(
                    url: widget.imageUrl,
                    client: widget.client,
                    fit: BoxFit.contain,
                    allowRetry: true,
                  ),
                ),
              ),
            ),
            Positioned(
              top: 12,
              left: 16,
              right: 16,
              child: Row(
                children: [
                  Expanded(
                    child: Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 14,
                        vertical: 8,
                      ),
                      decoration: BoxDecoration(
                        color: Colors.black.withValues(alpha: 0.56),
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        widget.title,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.labelLarge?.copyWith(
                          color: Colors.white,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  IconButton.filled(
                    tooltip: '复制图片链接',
                    style: IconButton.styleFrom(
                      backgroundColor: Colors.black.withValues(alpha: 0.56),
                      foregroundColor: Colors.white,
                    ),
                    onPressed: () {
                      Clipboard.setData(ClipboardData(text: widget.imageUrl));
                      CalmToast.show(
                        context,
                        title: '已复制图片链接',
                        tone: CalmTone.success,
                        duration: const Duration(seconds: 2),
                      );
                    },
                    icon: const GlyphIcon(AppGlyphs.copy, size: 18),
                  ),
                  const SizedBox(width: 6),
                  IconButton.filled(
                    key: const ValueKey('ptilo_artist_image_viewer_close'),
                    tooltip: '关闭',
                    style: IconButton.styleFrom(
                      backgroundColor: Colors.black.withValues(alpha: 0.56),
                      foregroundColor: Colors.white,
                    ),
                    onPressed: () => Navigator.of(context).pop(),
                    icon: const GlyphIcon(AppGlyphs.close, size: 18),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
