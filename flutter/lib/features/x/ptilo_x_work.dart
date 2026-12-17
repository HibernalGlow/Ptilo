part of 'ptilo_x_page.dart';

typedef _XPostData = Map<String, Object?>;

typedef _XWorkEntry = ({
  _XPostData item,
  List<_XPostData> pool,
  int initialPage,
});

List<_XPostData> _xPostMediaList(_XPostData item) {
  final rawMedia = (item['media'] as List? ?? const [])
      .whereType<Map>()
      .map((entry) => Map<String, Object?>.from(entry))
      .toList(growable: false);
  if (rawMedia.isNotEmpty) return rawMedia;
  final fallbackUrls = (item['mediaUrls'] as List? ?? const [])
      .whereType<String>()
      .map((u) => u.trim())
      .where((u) => u.isNotEmpty)
      .toList(growable: false);
  return [
    for (final url in fallbackUrls)
      <String, Object?>{'kind': 'photo', 'previewUrl': url},
  ];
}

bool _xPostHasMedia(_XPostData item) => _xPostMediaList(item).isNotEmpty;

String _xPostId(_XPostData item) => item['id']?.toString() ?? '';

String _xPostTitle(_XPostData item) {
  final text = (item['text']?.toString() ?? '').trim();
  if (text.isNotEmpty) {
    final firstLine = text.split('\n').first.trim();
    if (firstLine.length <= 64) return firstLine;
    return '${firstLine.substring(0, 64)}…';
  }
  final handle = (item['authorHandle']?.toString() ?? '').trim().replaceFirst(
    RegExp(r'^@+'),
    '',
  );
  final name = (item['authorName']?.toString() ?? '').trim();
  if (name.isNotEmpty) return name;
  if (handle.isNotEmpty) return '@$handle';
  return 'X';
}

/// 将 X 帖子适配为通用 [PtiloArtworkItem]，直接复用共享信息流与详情宿主能力。
PtiloArtworkItem _xPostToArtwork(
  _XPostData item, {
  required bool liked,
  required bool followed,
}) {
  final id = _xPostId(item);
  final rawAuthorId = item['authorId']?.toString() ?? '';
  final handle = (item['authorHandle']?.toString() ?? '').trim().replaceFirst(
    RegExp(r'^@+'),
    '',
  );
  final rawName = (item['authorName']?.toString() ?? '').trim();
  final authorName = rawName.isNotEmpty
      ? rawName
      : (handle.isNotEmpty ? handle : rawAuthorId);
  final avatar = (item['authorAvatarUrl']?.toString() ?? '').trim();
  final text = (item['text']?.toString() ?? '').trim();
  final createdAt = (item['createdAt']?.toString() ?? '').trim();
  final mediaList = _xPostMediaList(item);

  final pageUrls = <String>[];
  final pagePreviewUrls = <String>[];
  final videoUrls = <String>{};
  final animatedGifUrls = <String>{};
  final mediaDurationsMs = <String, int>{};

  var firstWidth = 0;
  var firstHeight = 0;
  for (var i = 0; i < mediaList.length; i++) {
    final entry = mediaList[i];
    final kind = (entry['kind']?.toString() ?? 'photo').toLowerCase();
    final preview = (entry['previewUrl']?.toString() ?? '').trim();
    final playback = (entry['playbackUrl']?.toString() ?? '').trim();
    final isVideo = kind == 'video' || kind == 'animated_gif';
    final isGif = kind == 'animated_gif';
    final mediaUrl = isVideo && playback.isNotEmpty ? playback : preview;
    if (mediaUrl.isEmpty && preview.isEmpty) continue;
    final resolvedUrl = mediaUrl.isNotEmpty ? mediaUrl : preview;
    pageUrls.add(resolvedUrl);
    pagePreviewUrls.add(preview.isNotEmpty ? preview : resolvedUrl);
    if (isVideo) videoUrls.add(resolvedUrl);
    if (isGif) animatedGifUrls.add(resolvedUrl);
    final duration = entry['durationMs'];
    if (duration is num && duration > 0) {
      mediaDurationsMs[resolvedUrl] = duration.toInt();
      mediaDurationsMs['$i'] = duration.toInt();
    }
    if (firstWidth == 0 && firstHeight == 0) {
      final w = entry['width'];
      final h = entry['height'];
      if (w is num && h is num && w > 0 && h > 0) {
        firstWidth = w.toInt();
        firstHeight = h.toInt();
      }
    }
  }

  final favCount = item['favoriteCount'];
  final replyCount = item['replyCount'];
  final retweetCount = item['retweetCount'];

  final seed = id.hashCode.abs();
  const palettes = [
    (Color(0xFF3E5C76), Color(0xFF1D2D44)),
    (Color(0xFF4A6648), Color(0xFF222E21)),
    (Color(0xFF1F6366), Color(0xFF102E31)),
    (Color(0xFF566B36), Color(0xFF232C18)),
  ];
  final palette = palettes[seed % palettes.length];
  final title = _xPostTitle(item);

  return PtiloArtworkItem(
    id: id,
    title: title,
    translatedTitle: title,
    artistId: rawAuthorId.isNotEmpty ? 'x:$rawAuthorId' : 'x:$handle',
    artistName: authorName,
    translatedArtistName: authorName,
    authorHandle: handle,
    authorAvatarUrl: avatar,
    width: firstWidth,
    height: firstHeight,
    pageCount: pageUrls.isEmpty ? 1 : pageUrls.length,
    bookmarkCount: favCount is num ? favCount.toInt() : 0,
    replyCount: replyCount is num ? replyCount.toInt() : null,
    repostCount: retweetCount is num ? retweetCount.toInt() : null,
    tags: const <String>[],
    caption: text,
    createDate: createdAt,
    previewUrl: pagePreviewUrls.isNotEmpty ? pagePreviewUrls.first : '',
    pageUrls: pageUrls,
    pagePreviewUrls: pagePreviewUrls,
    videoUrls: videoUrls,
    animatedGifUrls: animatedGifUrls,
    mediaDurationsMs: mediaDurationsMs,
    topColor: palette.$1,
    bottomColor: palette.$2,
    artistStatus: followed
        ? const ArtistStatusSnapshot(
            state: ArtistRelationshipState.followed,
            isFollowed: true,
          )
        : const ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
    mediaType: PtiloMediaLens.illust,
    initialBookmarked: liked,
    sourceId: 'x',
  );
}

/// 为 [PtiloLiveDetailHost] 提供 X 站点的单页媒体渲染：
/// 视频与动图直出私密 [VideoPageSurface]，图片直出高分辨率 [PtiloAsyncImage] 并支持点击移交 Rossi。
Widget? _buildXLiveMedia(
  BuildContext context, {
  required _XPostData item,
  required int pageIndex,
  required PtiloCoreClient client,
  required VoidCallback onOpenReader,
}) {
  final mediaList = _xPostMediaList(item);
  if (mediaList.isEmpty || pageIndex < 0 || pageIndex >= mediaList.length) {
    return null;
  }
  final entry = mediaList[pageIndex];
  final kind = (entry['kind']?.toString() ?? 'photo').toLowerCase();
  final playbackUrl = (entry['playbackUrl']?.toString() ?? '').trim();
  final previewUrl = (entry['previewUrl']?.toString() ?? '').trim();
  final postId = _xPostId(item);
  final scheme = Theme.of(context).colorScheme;

  if ((kind == 'video' || kind == 'animated_gif') && playbackUrl.isNotEmpty) {
    return _buildXVideoSurface(
      context,
      playbackUrl: playbackUrl,
      postId: postId,
      pageIndex: pageIndex,
      compactControls: true,
      onFullscreenToggle: onOpenReader,
    );
  }
  if (previewUrl.isNotEmpty) {
    return GestureDetector(
      key: ValueKey('x_live_detail_image_${postId}_$pageIndex'),
      behavior: HitTestBehavior.opaque,
      onTap: onOpenReader,
      child: ColoredBox(
        color: scheme.surfaceContainerHigh.withValues(alpha: 0.45),
        child: PtiloAsyncImage(
          url: previewUrl,
          client: client,
          fit: BoxFit.contain,
          priority: PtiloImageLoadPriority.focused,
          fallbackTopColor: scheme.surfaceContainerHigh,
          fallbackBottomColor: scheme.surfaceContainer,
          fallbackIcon: Icons.image_not_supported_outlined,
        ),
      ),
    );
  }
  return null;
}

/// 将 X 帖子媒体移交 Rossi 阅读器全屏查看（与 Telegram 同一条移交路径）。
Future<void> _handoffXWorkToRossi(
  BuildContext context, {
  required _XPostData item,
  required int pageIndex,
  required bool liked,
  required bool followed,
  required PtiloCoreClient client,
  required CapabilityDispatcher dispatcher,
  required PtiloWorkspaceController? workspaceController,
  required bool inSwimlane,
}) async {
  final art = _xPostToArtwork(item, liked: liked, followed: followed);
  final mediaList = _xPostMediaList(item);
  if (mediaList.isEmpty) return;
  final clampedPage = pageIndex.clamp(0, mediaList.length - 1);
  final entry = mediaList[clampedPage];
  final kind = (entry['kind']?.toString() ?? 'photo').toLowerCase();
  final playbackUrl = (entry['playbackUrl']?.toString() ?? '').trim();
  final sessionDelegate = workspaceController != null
      ? buildPtiloReaderSessionDelegate(workspaceController, art)
      : const ReaderSessionDelegate(persistInHostHistory: false);

  if ((kind == 'video' || kind == 'animated_gif') && playbackUrl.isNotEmpty) {
    final parsed = Uri.tryParse(playbackUrl);
    final readerUrl = parsed != null
        ? parsed
              .replace(
                queryParameters: <String, String>{
                  ...parsed.queryParameters,
                  'venire_media': 'video',
                },
              )
              .toString()
        : playbackUrl;
    final result = await handoffIllustToRossi(
      context: context,
      dispatcher: dispatcher,
      art: art,
      inSwimlane: inSwimlane,
      client: client,
      videoUrls: <String>[readerUrl],
      sessionDelegate: sessionDelegate,
    );
    if (result?.success == true &&
        workspaceController?.isSaveWhileReadingEnabled(art.sourceId) == true) {
      unawaited(workspaceController!.enqueueSaveWhileReading(art));
    }
    return;
  }

  final imageUrls = [
    for (final m in mediaList)
      if ((m['previewUrl']?.toString() ?? '').trim().isNotEmpty)
        (m['previewUrl']?.toString() ?? '').trim(),
  ];
  if (imageUrls.isEmpty) return;
  final result = await handoffIllustToRossi(
    context: context,
    dispatcher: dispatcher,
    art: art,
    page: clampedPage.clamp(0, imageUrls.length - 1),
    inSwimlane: inSwimlane,
    client: client,
    pageUrlsOverride: imageUrls,
    sessionDelegate: sessionDelegate,
  );
  if (result?.success == true &&
      workspaceController?.isSaveWhileReadingEnabled(art.sourceId) == true) {
    unawaited(workspaceController!.enqueueSaveWhileReading(art));
  }
}

/// 独立模式（如无 [PtiloWorkspaceController] 的单测或轻量容器）下的 X 作品详情面板，
/// 复用 Venire Bento 详情卡片与共享 [VideoPageSurface]，对齐 Telegram `_WorkDetailPane`。
class _XWorkDetailPane extends StatefulWidget {
  const _XWorkDetailPane({
    super.key,
    required this.item,
    required this.initialPage,
    required this.client,
    required this.liked,
    required this.followed,
    required this.canLike,
    required this.canFollow,
    required this.onToggleLike,
    required this.onToggleFollow,
    required this.onClose,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.sidebarPinned,
    required this.onChangeStyle,
    required this.onTogglePinned,
  });

  final _XPostData item;
  final int initialPage;
  final PtiloCoreClient client;
  final bool liked;
  final bool followed;
  final bool canLike;
  final bool canFollow;
  final VoidCallback onToggleLike;
  final VoidCallback onToggleFollow;
  final VoidCallback onClose;
  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final bool sidebarPinned;
  final void Function(
    PtiloDetailPresentationStyle style,
    PtiloDetailSidebarSide side,
  )
  onChangeStyle;
  final VoidCallback onTogglePinned;

  @override
  State<_XWorkDetailPane> createState() => _XWorkDetailPaneState();
}

class _XWorkDetailPaneState extends State<_XWorkDetailPane> {
  late int _activePage;
  bool _fullscreen = false;

  List<_XPostData> get _mediaList => _xPostMediaList(widget.item);

  @override
  void initState() {
    super.initState();
    final len = _mediaList.length;
    _activePage = len == 0 ? 0 : widget.initialPage.clamp(0, len - 1);
  }

  @override
  void didUpdateWidget(covariant _XWorkDetailPane oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (_xPostId(oldWidget.item) != _xPostId(widget.item) ||
        oldWidget.initialPage != widget.initialPage) {
      final len = _mediaList.length;
      _activePage = len == 0 ? 0 : widget.initialPage.clamp(0, len - 1);
      _fullscreen = false;
    }
  }

  Widget? _buildActiveMedia(BuildContext context) {
    final list = _mediaList;
    if (list.isEmpty) return null;
    final idx = _activePage.clamp(0, list.length - 1);
    final entry = list[idx];
    final kind = (entry['kind']?.toString() ?? 'photo').toLowerCase();
    final playbackUrl = (entry['playbackUrl']?.toString() ?? '').trim();
    final previewUrl = (entry['previewUrl']?.toString() ?? '').trim();
    final postId = _xPostId(widget.item);
    final scheme = Theme.of(context).colorScheme;

    if ((kind == 'video' || kind == 'animated_gif') && playbackUrl.isNotEmpty) {
      return _buildXVideoSurface(
        context,
        playbackUrl: playbackUrl,
        postId: postId,
        pageIndex: idx,
        compactControls: false,
        onFullscreenToggle: () => setState(() => _fullscreen = !_fullscreen),
      );
    }
    if (previewUrl.isNotEmpty) {
      return ColoredBox(
        color: scheme.surfaceContainerHigh.withValues(alpha: 0.45),
        child: PtiloAsyncImage(
          key: ValueKey('x_detail_image_${postId}_$idx'),
          url: previewUrl,
          client: widget.client,
          fit: BoxFit.contain,
          priority: PtiloImageLoadPriority.focused,
          fallbackTopColor: scheme.surfaceContainerHigh,
          fallbackBottomColor: scheme.surfaceContainer,
          fallbackIcon: Icons.image_not_supported_outlined,
        ),
      );
    }
    return null;
  }

  Widget _buildMetadata(BuildContext context) {
    final s = xStrings(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final gap = CalmMetrics.of(context).compactRowVPadding;
    final item = widget.item;
    final handle = (item['authorHandle']?.toString() ?? '').trim().replaceFirst(
      RegExp(r'^@+'),
      '',
    );
    final authorName = (item['authorName']?.toString() ?? '').trim();
    final avatar = (item['authorAvatarUrl']?.toString() ?? '').trim();
    final text = (item['text']?.toString() ?? '').trim();
    final createdAt = (item['createdAt']?.toString() ?? '').trim();
    final replyCount = item['replyCount'];
    final retweetCount = item['retweetCount'];
    final favoriteCount = item['favoriteCount'];
    final list = _mediaList;

    return Padding(
      padding: EdgeInsets.all(gap * 1.5),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: gap * 1.25,
        children: [
          DetailBentoSurface(
            variant: DetailBentoVariant.hero,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: gap,
              children: [
                Row(
                  children: [
                    PtiloAvatarImage(
                      url: avatar,
                      name: authorName.isNotEmpty ? authorName : handle,
                      client: widget.client,
                      size: 40,
                    ),
                    SizedBox(width: gap),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          if (authorName.isNotEmpty)
                            Text(
                              authorName,
                              style: theme.textTheme.titleMedium?.copyWith(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          if (handle.isNotEmpty)
                            Text(
                              '@$handle',
                              style: theme.textTheme.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                        ],
                      ),
                    ),
                    if ((item['authorId']?.toString() ?? '').isNotEmpty)
                      FilledButton.tonal(
                        onPressed: widget.canFollow
                            ? widget.onToggleFollow
                            : null,
                        child: Text(
                          widget.followed ? s.unfollowAction : s.followAction,
                        ),
                      ),
                  ],
                ),
                if (createdAt.isNotEmpty)
                  Text(
                    createdAt,
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                Wrap(
                  spacing: gap,
                  runSpacing: gap / 2,
                  children: [
                    if (replyCount is num)
                      DetailMiniPill(
                        label: '${replyCount.toInt()} ${s.replyLabel}',
                        leadingIcon: Icons.chat_bubble_outline_rounded,
                      ),
                    if (retweetCount is num)
                      DetailMiniPill(
                        label: '${retweetCount.toInt()} ${s.repostLabel}',
                        leadingIcon: Icons.repeat_rounded,
                      ),
                    if (favoriteCount is num)
                      DetailMiniPill(
                        label: '${favoriteCount.toInt()}',
                        leadingIcon: Icons.favorite_border_rounded,
                      ),
                    if (list.length > 1)
                      DetailMiniPill(
                        label: '${_activePage + 1} / ${list.length}',
                        leadingIcon: Icons.collections_outlined,
                      ),
                  ],
                ),
              ],
            ),
          ),
          if (text.isNotEmpty)
            DetailBentoSurface(
              child: SelectableText(text, style: theme.textTheme.bodyLarge),
            ),
          DetailBentoSurface(
            child: Row(
              children: [
                FilledButton.tonalIcon(
                  onPressed: widget.canLike ? widget.onToggleLike : null,
                  icon: Icon(
                    widget.liked
                        ? Icons.favorite_rounded
                        : Icons.favorite_border_rounded,
                    size: 18,
                  ),
                  label: Text(widget.liked ? s.unlikeAction : s.likeAction),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final gap = CalmMetrics.of(context).compactRowVPadding;
    final list = _mediaList;
    final mediaWidget = _buildActiveMedia(context);
    final activeEntry = list.isNotEmpty
        ? list[_activePage.clamp(0, list.length - 1)]
        : null;
    final placement = context
        .dependOnInheritedWidgetOfExactType<PtiloDetailPresentationScope>()
        ?.placement;
    final showPinButton =
        placement?.isSidePanel ??
        widget.presentationStyle == PtiloDetailPresentationStyle.sidePanel;

    Widget? stage = mediaWidget;
    if (stage != null && list.length > 1) {
      stage = Column(
        children: [
          Expanded(child: stage),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
            child: Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                IconButton(
                  onPressed: _activePage > 0
                      ? () => setState(() => _activePage--)
                      : null,
                  icon: const Icon(Icons.chevron_left_rounded),
                ),
                Text(
                  '${_activePage + 1} / ${list.length}',
                  style: theme.textTheme.labelMedium,
                ),
                IconButton(
                  onPressed: _activePage < list.length - 1
                      ? () => setState(() => _activePage++)
                      : null,
                  icon: const Icon(Icons.chevron_right_rounded),
                ),
              ],
            ),
          ),
        ],
      );
    }

    return Material(
      key: const ValueKey('x_work_detail_pane'),
      color: scheme.surfaceContainerLow,
      surfaceTintColor: Colors.transparent,
      child: SafeArea(
        child: Column(
          children: [
            Padding(
              padding: EdgeInsets.symmetric(
                horizontal: gap * 1.5,
                vertical: gap * 0.75,
              ),
              child: Row(
                spacing: gap / 2,
                children: [
                  Expanded(
                    child: Text(
                      _xPostTitle(widget.item),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: theme.textTheme.titleMedium,
                    ),
                  ),
                  PtiloDetailStyleSwitcher(
                    presentationStyle: widget.presentationStyle,
                    sidebarSide: widget.sidebarSide,
                    onChangeStyle: widget.onChangeStyle,
                  ),
                  if (showPinButton)
                    IconButton(
                      key: const ValueKey('x_work_pin_toggle'),
                      onPressed: widget.onTogglePinned,
                      icon: Icon(
                        widget.sidebarPinned
                            ? Icons.push_pin_rounded
                            : Icons.push_pin_outlined,
                      ),
                    ),
                  if (stage != null)
                    IconButton(
                      onPressed: () =>
                          setState(() => _fullscreen = !_fullscreen),
                      icon: Icon(
                        _fullscreen
                            ? Icons.fullscreen_exit_rounded
                            : Icons.fullscreen_rounded,
                      ),
                    ),
                  IconButton(
                    key: const ValueKey('x_detail_close_btn'),
                    tooltip: MaterialLocalizations.of(context)
                        .closeButtonTooltip,
                    onPressed: widget.onClose,
                    icon: const Icon(Icons.close_rounded),
                  ),
                ],
              ),
            ),
            Divider(
              height: 1,
              color: scheme.outlineVariant.withValues(alpha: 0.25),
            ),
            Expanded(
              child: LayoutBuilder(
                builder: (context, box) {
                  if (stage == null) {
                    return SingleChildScrollView(
                      child: _buildMetadata(context),
                    );
                  }
                  if (_fullscreen) return SizedBox.expand(child: stage);
                  final w = activeEntry?['width'];
                  final h = activeEntry?['height'];
                  final ratio = (w is num && h is num && w > 0 && h > 0)
                      ? (w / h).clamp(0.5, 2.2).toDouble()
                      : 16 / 9;
                  final plan = computeDetailResponsivePlan(
                    availableWidthDp: box.maxWidth,
                    availableHeightDp: box.maxHeight,
                    imageAspectRatio: ratio,
                    isPhone: box.maxWidth < 640,
                    isMultiPage: list.length > 1,
                  );
                  if (box.maxWidth >= 820 ||
                      plan.mode == DetailResponsiveMode.splitHorizontal) {
                    return Row(
                      children: [
                        Expanded(child: stage),
                        VerticalDivider(
                          width: 1,
                          color: scheme.outlineVariant.withValues(alpha: 0.25),
                        ),
                        SizedBox(
                          width: plan.sideMetaWidthDp,
                          child: SingleChildScrollView(
                            child: _buildMetadata(context),
                          ),
                        ),
                      ],
                    );
                  }
                  return SingleChildScrollView(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        SizedBox(
                          height: (box.maxWidth / ratio).clamp(
                            200.0,
                            plan.stackedMediaMaxHeightDp,
                          ),
                          child: stage,
                        ),
                        _buildMetadata(context),
                      ],
                    ),
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }
}

extension _PtiloXWorkHost on _PtiloXPageState {
  void _selectWorkTab(String id) {
    final idx = _works.indexWhere((e) => _xPostId(e.item) == id);
    if (idx < 0) return;
    // ignore: invalid_use_of_protected_member
    setState(() {
      _activeWorkId = id;
      _activeInitialPage = _works[idx].initialPage;
    });
  }

  void _closeWorkTab(String id) {
    final idx = _works.indexWhere((e) => _xPostId(e.item) == id);
    if (idx < 0) return;
    // ignore: invalid_use_of_protected_member
    setState(() {
      final next = List<_XWorkEntry>.of(_works)..removeAt(idx);
      _works = next;
      if (next.isEmpty) {
        _activeWorkId = null;
        _activeInitialPage = 0;
      } else if (_activeWorkId == id) {
        final fallback = next[(idx - 1).clamp(0, next.length - 1)];
        _activeWorkId = _xPostId(fallback.item);
        _activeInitialPage = fallback.initialPage;
      }
    });
  }

  void _reorderWorkTabs(int oldIndex, int newIndex) {
    // ignore: invalid_use_of_protected_member
    setState(() {
      final next = List<_XWorkEntry>.of(_works);
      final target = newIndex > oldIndex ? newIndex - 1 : newIndex;
      final item = next.removeAt(oldIndex);
      next.insert(target, item);
      _works = next;
    });
  }

  void _closeAllWorkTabs() {
    // ignore: invalid_use_of_protected_member
    setState(() {
      _works = const [];
      _activeWorkId = null;
      _activeInitialPage = 0;
    });
  }

  void _switchRelativeWork(int delta) {
    final current = _activeWork;
    if (current == null || current.pool.length < 2) return;
    final currentId = _xPostId(current.item);
    final idx = current.pool.indexWhere((p) => _xPostId(p) == currentId);
    if (idx < 0) return;
    final nextIdx = idx + delta;
    if (nextIdx < 0 || nextIdx >= current.pool.length) return;
    _openWork(current.pool[nextIdx], initialPage: 0, pool: current.pool);
  }

  void _handleChangeDetailStyle(
    PtiloDetailPresentationStyle style,
    PtiloDetailSidebarSide side,
  ) {
    // ignore: invalid_use_of_protected_member
    setState(() {
      _presentationStyle = style;
      _sidebarSide = side;
    });
    final store = widget.settingsStore;
    if (store != null) {
      final current = loadPtiloDetailCustomization(store);
      final next = current.updateEffectiveForContext(
        PtiloDetailContextIds.other,
        (c) => c.copyWith(presentationStyle: style, sidebarSide: side),
      );
      unawaited(savePtiloDetailCustomization(store, next));
    }
  }

  void _handleToggleDetailPinned() {
    final nextPinned = !_sidebarPinned;
    // ignore: invalid_use_of_protected_member
    setState(() => _sidebarPinned = nextPinned);
    final store = widget.settingsStore;
    if (store != null) {
      final current = loadPtiloDetailCustomization(store);
      final next = current.updateEffectiveForContext(
        PtiloDetailContextIds.other,
        (c) => c.copyWith(sidebarPinned: nextPinned),
      );
      unawaited(savePtiloDetailCustomization(store, next));
    }
  }

  Widget _wrapWithWorkDetail(BuildContext context, Widget background) {
    final active = _activeWork;
    if (active == null) return background;
    final activeId = _xPostId(active.item);
    final liked = _isLiked(active.item);
    final followed = _isFollowed(active.item);
    final authorId = active.item['authorId']?.toString() ?? '';

    final tabs = [
      for (final entry in _works)
        VenireSideDetailTab(
          id: _xPostId(entry.item),
          label: _xPostTitle(entry.item),
          tooltip: _xPostTitle(entry.item),
        ),
    ];

    final canInterceptBack =
        !widget.bubbleFocused && TickerMode.valuesOf(context).enabled;
    final predictiveAnimated =
        widget.settingsStore?.boolValue(
          'navigation.predictiveBackEnabled',
          true,
        ) ??
        true;

    final workspaceController = widget.workspaceController;
    final dispatcher = widget.dispatcher;
    if (workspaceController != null) {
      final artwork = _xPostToArtwork(
        active.item,
        liked: liked,
        followed: followed,
      );
      final isPhone = VenireViewportScope.isCompactOf(context);
      return PtiloLiveDetailHost(
        artwork: artwork,
        controller: workspaceController,
        settingsStore: widget.settingsStore,
        detailContextId: PtiloDetailContextIds.other,
        isPhone: isPhone,
        initialPage: _activeInitialPage,
        predictiveBackEnabled: canInterceptBack,
        predictiveBackAnimated: predictiveAnimated,
        interceptBack: canInterceptBack,
        background: background,
        detailTabs: tabs,
        activeDetailTabId: activeId,
        onSelectDetailTab: _selectWorkTab,
        onCloseDetailTab: _closeWorkTab,
        onReorderDetailTabs: _reorderWorkTabs,
        onCloseAllDetailTabs: _closeAllWorkTabs,
        onClose: () => _closeWorkTab(activeId),
        onOpenArtwork: (_, {int page = 0}) {},
        onOpenTagSearch: (_) {},
        onHandoffToRossi: dispatcher == null
            ? null
            : (_, {int page = 0}) => unawaited(
                _handoffXWorkToRossi(
                  context,
                  item: active.item,
                  pageIndex: page,
                  liked: liked,
                  followed: followed,
                  client: widget.client,
                  dispatcher: dispatcher,
                  workspaceController: workspaceController,
                  inSwimlane: widget.embedded,
                ),
              ),
        onHandoffNovel: ({
          required String novelId,
          required String title,
          required String contentText,
          String? authorName,
          String? seriesId,
          String? seriesTitle,
        }) async {},
        onSwitchPreviousArtwork: active.pool.length > 1
            ? () => _switchRelativeWork(-1)
            : null,
        onSwitchNextArtwork: active.pool.length > 1
            ? () => _switchRelativeWork(1)
            : null,
        mediaPageBuilder: (ctx, pageIdx) => _buildXLiveMedia(
          ctx,
          item: active.item,
          pageIndex: pageIdx,
          client: widget.client,
          onOpenReader: () {
            if (dispatcher == null) return;
            unawaited(
              _handoffXWorkToRossi(
                ctx,
                item: active.item,
                pageIndex: pageIdx,
                liked: liked,
                followed: followed,
                client: widget.client,
                dispatcher: dispatcher,
                workspaceController: workspaceController,
                inSwimlane: widget.embedded,
              ),
            );
          },
        ),
      );
    }

    return LayoutBuilder(
      builder: (ctx, box) {
        final isPhone = box.maxWidth < 720;
        final placement = resolvePtiloDetailPlacement(
          presentationStyle: _presentationStyle,
          sidebarSide: _sidebarSide,
          sidebarPinned: _sidebarPinned,
          autoAdaptForNarrowWidth: _autoAdaptForNarrowWidth,
          narrowWidthFallbackStyle: _narrowWidthFallbackStyle,
          availableWidth: box.maxWidth,
          sidebarWidth: _sidebarWidth,
          isPhone: isPhone,
        );
        final detailPane = _XWorkDetailPane(
          key: ValueKey('x_work_detail_$activeId'),
          item: active.item,
          initialPage: _activeInitialPage,
          client: widget.client,
          liked: liked,
          followed: followed,
          canLike: _canInteract && activeId.isNotEmpty && _cap('like'),
          canFollow: _canInteract && authorId.isNotEmpty && _cap('follow'),
          onToggleLike: () => _toggleLikeOptimistic(active.item),
          onToggleFollow: () {
            if (authorId.isEmpty) return;
            unawaited(
              _performAction(
                followed ? PtiloXAction.unfollow : PtiloXAction.follow,
                authorId,
              ),
            );
          },
          onClose: _closeAllWorkTabs,
          presentationStyle: _presentationStyle,
          sidebarSide: _sidebarSide,
          sidebarPinned: _sidebarPinned,
          onChangeStyle: _handleChangeDetailStyle,
          onTogglePinned: _handleToggleDetailPinned,
        );

        final wrappedDetail = tabs.length > 1
            ? Column(
                children: [
                  VenireSideDetailTabStrip(
                    tabs: tabs,
                    activeTabId: activeId,
                    onSelectTab: _selectWorkTab,
                    onCloseTab: _closeWorkTab,
                    onReorderTabs: _reorderWorkTabs,
                    height: 44,
                  ),
                  Expanded(child: detailPane),
                ],
              )
            : detailPane;

        return VenirePredictiveBackContainer(
          enabled: canInterceptBack,
          predictiveEnabled: predictiveAnimated,
          interceptPopScope: canInterceptBack,
          onBack: () {
            PtiloNestedBackScope.consume(context);
            _closeWorkTab(activeId);
          },
          child: PtiloDetailOverlayHost(
            placement: placement,
            isPhone: isPhone,
            sidebarWidth: _sidebarWidth,
            availableWidth: box.maxWidth,
            onResizeSidebarDelta: _resizeWorkSidebar,
            onClose: _closeAllWorkTabs,
            background: background,
            detail: wrappedDetail,
          ),
        );
      },
    );
  }
}
