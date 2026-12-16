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

        Widget? backdrop;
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
        }

        final subtitleParts = <String>[
          if (p != null && p.account.trim().isNotEmpty) '@${p.account.trim()}',
          if (p != null && p.id > 0) 'UID ${p.id}',
          if (p != null && p.region.trim().isNotEmpty) p.region.trim(),
        ];

        return VenireProfileHeroBanner(
          name: name,
          subtitle: subtitleParts.join(' · '),
          bio: bio,
          backdrop: backdrop,
          hasRealBackdrop: hasRealBackground,
          onTapBackdrop: hasRealBackground ? openBackgroundViewer : null,
          viewBackdropLabel: '查看背景图',
          onTapAvatar: effectiveAvatar.isNotEmpty ? openAvatarViewer : null,
          onTapBio: onOpenInfoTab,
          backdropTapKey: const ValueKey('ptilo_artist_hero_bg_tap'),
          viewBackdropButtonKey: const ValueKey('ptilo_artist_hero_view_bg_btn'),
          avatarTapKey: const ValueKey('ptilo_artist_hero_avatar_tap'),
          avatar: PtiloAvatarImage(
            url: effectiveAvatar,
            name: name,
            client: controller.client,
            size: wide ? 58 : 50,
          ),
          badge: p?.isPremium == true
              ? Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 6,
                    vertical: 2,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.primaryContainer,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    spacing: 2,
                    children: [
                      GlyphIcon(
                        AppGlyphs.star,
                        fill: 1.0,
                        size: 11,
                        color: scheme.onPrimaryContainer,
                      ),
                      Text(
                        'PRO',
                        style: theme.textTheme.labelSmall?.copyWith(
                          fontSize: 10,
                          fontWeight: FontWeight.w800,
                          color: scheme.onPrimaryContainer,
                        ),
                      ),
                    ],
                  ),
                )
              : null,
          actions: [
            if (isExternal && onOpenPixiv != null)
              PtiloPixivJumpButton(
                key: const ValueKey('ptilo_artist_hero_pixiv_btn'),
                pixivUserId: resolvedPixivUserId,
                compact: true,
                onPressed: onOpenPixiv!,
              ),
            if ((!isExternal && p != null) ||
                (isExternal && onToggleFollow != null))
              FilledButton.tonalIcon(
                key: const ValueKey('ptilo_artist_hero_follow_btn'),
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
                  followed ? Icons.check_rounded : Icons.person_add_rounded,
                  size: 15,
                ),
                label: Text(
                  followed
                      ? labels.following
                      : labels.artist_workspace_follow,
                  style: theme.textTheme.labelMedium?.copyWith(
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
          ],
          extraStrip: identity != null && identity!.platformIds.isNotEmpty
              ? PtiloArtistPlatformIdentityStrip(
                  controller: controller,
                  platformIds: identity!.platformIds,
                )
              : null,
          metrics: [
            for (final (label, count) in metrics)
              VenireProfileMetric(
                label: labels.artist_workspace_count(
                  label: label,
                  count: count,
                ),
              ),
          ],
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
