part of 'ptilo_telegram_page.dart';

bool _isMediaWork(_Data item) =>
    item['image'] is _Data || item['video'] is _Data;

String _workKey(_Data item) => '${item['chatId']}:${item['id']}';

String _workTitle(BuildContext context, _Data item) {
  final s = context.t.ptilo;
  final work = item['work'];
  if (work is _Data) {
    final summary = work['summary'];
    if (summary is _Data) {
      final title = summary['title'];
      if (title is String && title.trim().isNotEmpty) return title.trim();
    }
  }
  final text = item['text'];
  if (text is String && text.trim().isNotEmpty) {
    return text.trim().split('\n').first;
  }
  return item['video'] is _Data ? s.video : s.photo;
}

String _author(BuildContext context, _Data item) {
  final s = context.t.ptilo;
  final name = item['senderName'];
  if (name is String && name.isNotEmpty) return name;
  final id = item['senderId'];
  return id is int ? s.sender(id: id) : s.senderUnknown;
}

String _timestamp(BuildContext context, _Data item) {
  final time = DateTime.fromMillisecondsSinceEpoch(item['sentAtMs'] as int);
  final locale = MaterialLocalizations.of(context);
  return '${locale.formatShortDate(time)} · ${locale.formatTimeOfDay(TimeOfDay.fromDateTime(time))}';
}

typedef _TelegramWorkEntry = ({_Data item, ValueChanged<String> onSearchTag});

/// 将 Telegram 媒体消息适配为 [PtiloArtworkItem]，直接交由 Pixiv 共享详情组件
/// [PtiloLiveDetailHost] + [PtiloIllustInspectorPane] 渲染。
PtiloArtworkItem _telegramWorkToArtwork(BuildContext context, _Data item) {
  final s = context.t.ptilo;
  final detail = item['work'] is _Data
      ? PtiloIllustDetail.fromJson(item['work'] as _Data)
      : null;
  final summary = detail?.summary;
  final media = item['video'] is _Data
      ? item['video'] as _Data
      : (item['image'] is _Data ? item['image'] as _Data : null);
  final width = (summary != null && summary.width > 0)
      ? summary.width
      : (media?['width'] as int? ?? 0);
  final height = (summary != null && summary.height > 0)
      ? summary.height
      : (media?['height'] as int? ?? 0);
  final rawAuthor = summary?.authorName.trim() ?? '';
  final authorName = rawAuthor.isNotEmpty ? rawAuthor : _author(context, item);
  final senderId = item['senderId'] ?? item['chatId'] ?? 0;
  final rawCaption = (detail?.caption ?? item['text'] as String? ?? '').trim();
  final source = item['forwardedFromName'] ?? item['forwardedFromId'];
  final captionParts = <String>[
    if (source != null) s.forwarded(source: source),
    if (rawCaption.isNotEmpty) rawCaption,
    s.messageNumber(id: item['id'] ?? 0),
  ];
  final seed = (item['id'] as int? ?? 0).abs();
  const palettes = [
    (Color(0xFF4A6648), Color(0xFF222E21)),
    (Color(0xFF1F6366), Color(0xFF102E31)),
    (Color(0xFF4A6B1A), Color(0xFF1E2D0F)),
    (Color(0xFF566B36), Color(0xFF232C18)),
  ];
  final palette = palettes[seed % palettes.length];
  return PtiloArtworkItem(
    id: _workKey(item),
    title: _workTitle(context, item),
    translatedTitle: _workTitle(context, item),
    artistId: 'telegram:$senderId',
    artistName: authorName,
    translatedArtistName: authorName,
    width: width,
    height: height,
    pageCount: 1,
    bookmarkCount: item['views'] as int? ?? 0,
    totalViews: item['views'] as int? ?? 0,
    tags: summary?.tags ?? const <String>[],
    caption: captionParts.join('\n'),
    createDate: _timestamp(context, item),
    topColor: palette.$1,
    bottomColor: palette.$2,
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    mediaType: PtiloMediaLens.illust,
    sourceId: 'telegram',
  );
}

Future<OpenMediaRequest> _resolveTelegramMediaRequest({
  required PtiloArtworkItem art,
  required _Data item,
  required PtiloCoreClient client,
  required PtiloWorkspaceController? workspaceController,
  required MediaReaderCollection collection,
}) async {
  if (item['video'] is _Data) {
    final stream = await client.telegramOpenVideo(
      item['chatId'] as int,
      item['id'] as int,
    );
    Future<void> closeStream() async {
      try {
        await client.telegramCloseVideo(stream.id);
      } on PtiloBridgeError {
        // The stream can be revoked when the Telegram session expires.
      }
    }

    final uri = Uri.parse(stream.url);
    final readerUrl = uri
        .replace(
          queryParameters: {...uri.queryParameters, 'venire_media': 'video'},
        )
        .toString();
    final sessionDelegate = workspaceController == null
        ? ReaderSessionDelegate(
            persistInHostHistory: false,
            onReaderClosed: closeStream,
          )
        : buildPtiloReaderSessionDelegate(
            workspaceController,
            art,
            onReaderClosed: closeStream,
          );
    final request = buildPtiloMediaRequest(
      art: art,
      client: client,
      collection: collection,
      videoUrls: [readerUrl],
      sessionDelegate: sessionDelegate,
    );
    if (request == null) {
      await closeStream();
      throw StateError('Telegram video could not be resolved');
    }
    return request;
  }

  final image = item['image'];
  if (image is! _Data) throw StateError('Telegram message has no media');
  final bytes = await client.telegramMessageImage(
    item['chatId'] as int,
    item['id'] as int,
    full: true,
  );
  final file = File(
    '${Directory.systemTemp.path}/venire_tg_${item['chatId']}_${item['id']}_${DateTime.now().microsecondsSinceEpoch}.jpg',
  );
  await file.writeAsBytes(bytes, flush: true);
  Future<void> releaseFile() async {
    try {
      if (await file.exists()) await file.delete();
    } catch (_) {}
  }

  final sessionDelegate = workspaceController == null
      ? ReaderSessionDelegate(
          persistInHostHistory: false,
          onReaderClosed: releaseFile,
        )
      : buildPtiloReaderSessionDelegate(
          workspaceController,
          art,
          onReaderClosed: releaseFile,
        );
  final request = buildPtiloMediaRequest(
    art: art,
    client: client,
    collection: collection,
    pageUrlsOverride: ['telegram-image://${item['chatId']}/${item['id']}.jpg'],
    imageFileResolver: (_) async => file.path,
    sessionDelegate: sessionDelegate,
  );
  if (request == null) {
    await releaseFile();
    throw StateError('Telegram image could not be resolved');
  }
  return request;
}

PtiloReaderWorks _buildTelegramReaderWorks(
  BuildContext context, {
  required String title,
  required Iterable<_Data> initialItems,
  required PtiloCoreClient client,
  required PtiloWorkspaceController? workspaceController,
  String? cursor,
  Future<({List<_Data> items, String? nextCursor})> Function(String cursor)?
  loadPage,
}) {
  final messagesByWorkId = <String, _Data>{};
  final resolvedRequests = <String, Future<OpenMediaRequest>>{};
  List<PtiloArtworkItem> mapItems(Iterable<_Data> items) => [
    for (final item in items.where(_isMediaWork))
      () {
        final work = _telegramWorkToArtwork(context, item);
        messagesByWorkId[work.id] = item;
        return work;
      }(),
  ];
  return PtiloReaderWorks(
    title: title,
    items: mapItems(initialItems),
    cursor: cursor,
    loadPage: loadPage == null
        ? null
        : (next) async {
            final page = await loadPage(next);
            if (!context.mounted) {
              throw StateError('Telegram profile is no longer available');
            }
            return PtiloPagedResult(
              items: mapItems(page.items),
              nextCursor: page.nextCursor,
            );
          },
    resolveMedia: (work, {required collection}) => resolvedRequests.putIfAbsent(
      work.id,
      () => _resolveTelegramMediaRequest(
        art: work,
        item: messagesByWorkId[work.id]!,
        client: client,
        workspaceController: workspaceController,
        collection: collection,
      ),
    ),
  );
}

Widget? _buildTelegramLiveMedia(
  BuildContext context, {
  required _Data item,
  required PtiloCoreClient client,
  required VoidCallback expired,
  required bool active,
  required VoidCallback onOpenReader,
}) {
  final video = item['video'];
  if (video is _Data) {
    return KeyedSubtree(
      key: ValueKey('telegram-live-video-${_workKey(item)}'),
      child: _MessageVideo(
        item: item,
        client: client,
        expired: expired,
        fullscreen: false,
        compactControls: true,
        active: active,
        toggle: onOpenReader,
      ),
    );
  }
  final image = item['image'];
  if (image is _Data) {
    return _MessageImage(
      key: ValueKey('telegram-live-image-${_workKey(item)}'),
      client: client,
      chatId: item['chatId'] as int,
      messageId: item['id'] as int,
      image: image,
      expired: expired,
      open: onOpenReader,
      full: true,
    );
  }
  return null;
}

/// 将 Telegram 媒体作品（视频或图片）统一移交 Rossi 阅读器全屏查看。
/// 视频经本地 loopback 流加 `?venire_media=video` 透传给阅读器完整播放器，退出时关闭流；
/// 图片写入临时文件并在退出阅读器后立即清理，不残留私密缓存。
Future<void> _handoffTelegramWorkToRossi(
  BuildContext context, {
  required _Data item,
  required PtiloCoreClient client,
  required CapabilityDispatcher dispatcher,
  required PtiloWorkspaceController? workspaceController,
  required bool inSwimlane,
  required VoidCallback expired,
  ValueChanged<String>? onOpenTag,
}) async {
  final art = _telegramWorkToArtwork(context, item);
  final sessionDelegate = workspaceController != null
      ? buildPtiloReaderSessionDelegate(
          workspaceController,
          art,
          onOpenTag: onOpenTag,
        )
      : const ReaderSessionDelegate(persistInHostHistory: false);

  final video = item['video'];
  if (video is _Data) {
    String? streamId;
    try {
      final stream = await client.telegramOpenVideo(
        item['chatId'] as int,
        item['id'] as int,
      );
      streamId = stream.id;
      if (!context.mounted) return;
      final parsed = Uri.parse(stream.url);
      final readerUrl = parsed
          .replace(
            queryParameters: <String, String>{
              ...parsed.queryParameters,
              'venire_media': 'video',
            },
          )
          .toString();
      await handoffIllustToRossi(
        context: context,
        dispatcher: dispatcher,
        art: art,
        inSwimlane: inSwimlane,
        client: client,
        videoUrls: <String>[readerUrl],
        sessionDelegate: sessionDelegate,
      );
    } catch (error) {
      if (_code(error) == 'AUTHENTICATION_REQUIRED') {
        expired();
        return;
      }
      if (context.mounted) {
        VenireToast.show(
          context,
          context.t.ptilo.videoError,
          tone: VenireTone.error,
        );
      }
    } finally {
      if (streamId != null) {
        try {
          await client.telegramCloseVideo(streamId);
        } on PtiloBridgeError {
          // Stream may already be revoked on logout or replacement.
        }
      }
    }
    return;
  }

  final image = item['image'];
  if (image is _Data) {
    File? tempFile;
    var readerOwnsFile = false;
    Future<void> releaseTempFile() async {
      final file = tempFile;
      tempFile = null;
      if (file == null) return;
      try {
        if (await file.exists()) await file.delete();
      } catch (_) {}
    }

    final imageSessionDelegate = workspaceController != null
        ? buildPtiloReaderSessionDelegate(
            workspaceController,
            art,
            onOpenTag: onOpenTag,
            onReaderClosed: releaseTempFile,
          )
        : ReaderSessionDelegate(
            persistInHostHistory: false,
            onReaderClosed: releaseTempFile,
          );
    try {
      final bytes = await client.telegramMessageImage(
        item['chatId'] as int,
        item['id'] as int,
        full: true,
      );
      if (!context.mounted) return;
      final file = tempFile = File(
        '${Directory.systemTemp.path}/venire_tg_${item['chatId']}_${item['id']}_${DateTime.now().microsecondsSinceEpoch}.jpg',
      );
      await file.writeAsBytes(bytes, flush: true);
      if (!context.mounted) return;
      final result = await handoffIllustToRossi(
        context: context,
        dispatcher: dispatcher,
        art: art,
        inSwimlane: inSwimlane,
        client: client,
        pageUrlsOverride: <String>[
          'telegram-image://${item['chatId']}/${item['id']}.jpg',
        ],
        imageFileResolver: (_) async => file.path,
        sessionDelegate: imageSessionDelegate,
      );
      readerOwnsFile = inSwimlane && (result?.success ?? false);
    } catch (error) {
      if (_code(error) == 'AUTHENTICATION_REQUIRED') {
        expired();
        return;
      }
      if (context.mounted) {
        VenireToast.show(
          context,
          context.t.ptilo.imageError,
          tone: VenireTone.error,
        );
      }
    } finally {
      if (!readerOwnsFile) await releaseTempFile();
    }
  }
}

class _WorkDetailPane extends StatefulWidget {
  const _WorkDetailPane({
    super.key,
    required this.item,
    required this.client,
    required this.expired,
    required this.onSearchTag,
    required this.onClose,
    this.onOpenReader,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.sidebarPinned,
    required this.onChangeStyle,
    required this.onTogglePinned,
  });

  final _Data item;
  final PtiloCoreClient client;
  final VoidCallback expired;
  final ValueChanged<String> onSearchTag;
  final VoidCallback onClose;
  final VoidCallback? onOpenReader;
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
  State<_WorkDetailPane> createState() => _WorkDetailPaneState();
}

class _WorkDetailPaneState extends State<_WorkDetailPane> {
  _Data get item => widget.item;
  // Older hosts can still display the original photo payload during upgrades.
  late final detail = item['work'] is _Data
      ? PtiloIllustDetail.fromJson(item['work'] as _Data)
      : null;
  final _mediaKey = GlobalKey();
  bool _fullscreen = false;

  Widget _metadata(BuildContext context) {
    final gap = context.gap;
    final s = context.t.ptilo;
    final theme = Theme.of(context);
    final summary = detail?.summary;
    final name = summary?.authorName ?? '';
    final caption = detail?.caption ?? item['text'] as String? ?? '';
    final source = item['forwardedFromName'] ?? item['forwardedFromId'];
    final tags = summary?.tags ?? const <String>[];
    final dimensions =
        summary != null && summary.width > 0 && summary.height > 0
        ? '${summary.width} × ${summary.height}'
        : null;
    return Padding(
      padding: EdgeInsets.all(gap),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: gap,
        children: [
          DetailBentoSurface(
            variant: DetailBentoVariant.hero,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: gap,
              children: [
                Row(
                  children: [
                    Icon(
                      Icons.account_circle_outlined,
                      color: theme.colorScheme.primary,
                    ),
                    SizedBox(width: gap),
                    Expanded(
                      child: SelectableText(
                        name.isEmpty ? _author(context, item) : name,
                        style: theme.textTheme.titleMedium,
                      ),
                    ),
                  ],
                ),
                Text(
                  _timestamp(context, item),
                  style: theme.textTheme.bodySmall,
                ),
                if (source != null)
                  SelectableText(
                    s.forwarded(source: source),
                    style: theme.textTheme.bodyMedium,
                  ),
                Wrap(
                  spacing: gap,
                  runSpacing: gap / 2,
                  children: [
                    DetailMiniPill(label: s.messageNumber(id: item['id']!)),
                    if (dimensions != null) DetailMiniPill(label: dimensions),
                    if (item['views'] case final int count)
                      DetailMiniPill(
                        label: '$count',
                        leadingIcon: Icons.visibility_outlined,
                      ),
                    if (item['replyToId'] case final int reply)
                      DetailMiniPill(label: s.reply(id: reply)),
                  ],
                ),
              ],
            ),
          ),
          if (caption.isNotEmpty)
            DetailBentoSurface(
              child: SelectableText(caption, style: theme.textTheme.bodyLarge),
            ),
          if (tags.isNotEmpty)
            DetailBentoSurface(
              variant: DetailBentoVariant.tags,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: gap,
                children: [
                  DetailBentoSectionHeader(
                    title: s.tags,
                    countText: '${tags.length}',
                  ),
                  Wrap(
                    spacing: gap / 2,
                    runSpacing: gap / 2,
                    children: [
                      for (final tag in tags)
                        ActionChip(
                          label: Text('#$tag', overflow: TextOverflow.ellipsis),
                          onPressed: () => widget.onSearchTag(tag),
                        ),
                    ],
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
    final s = context.t.ptilo;
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final video = item['video'];
    final image = item['image'];
    final media = video ?? image;
    final title = _workTitle(context, item);
    final main = media is _Data
        ? KeyedSubtree(
            key: _mediaKey,
            child: video is _Data
                ? _MessageVideo(
                    item: item,
                    client: widget.client,
                    expired: widget.expired,
                    fullscreen: _fullscreen,
                    toggle: () => setState(() => _fullscreen = !_fullscreen),
                  )
                : _MessageImage(
                    client: widget.client,
                    chatId: item['chatId'] as int,
                    messageId: item['id'] as int,
                    image: media,
                    expired: widget.expired,
                    open: widget.onOpenReader,
                    full: true,
                  ),
          )
        : null;
    final placement = context
        .dependOnInheritedWidgetOfExactType<PtiloDetailPresentationScope>()
        ?.placement;
    final showPinButton =
        placement?.isSidePanel ??
        widget.presentationStyle == PtiloDetailPresentationStyle.sidePanel;
    return Material(
      key: const ValueKey('telegram-work-detail-pane'),
      color: scheme.surfaceContainerLow,
      surfaceTintColor: Colors.transparent,
      child: SafeArea(
        child: Column(
          children: [
            Padding(
              padding: EdgeInsets.symmetric(
                horizontal: context.gap,
                vertical: context.gap / 2,
              ),
              child: Row(
                spacing: context.gap / 2,
                children: [
                  Expanded(
                    child: Text(
                      title,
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
                      key: const ValueKey('telegram-work-pin-toggle'),
                      onPressed: widget.onTogglePinned,
                      icon: Icon(
                        widget.sidebarPinned
                            ? Icons.push_pin_rounded
                            : Icons.push_pin_outlined,
                      ),
                    ),
                  if (main != null)
                    IconButton(
                      onPressed: () =>
                          setState(() => _fullscreen = !_fullscreen),
                      tooltip: _fullscreen ? s.exitFullscreen : s.fullscreen,
                      icon: Icon(
                        _fullscreen ? Icons.fullscreen_exit : Icons.fullscreen,
                      ),
                    ),
                  CloseButton(onPressed: widget.onClose),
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
                  if (main == null || media is! _Data) {
                    return SingleChildScrollView(child: _metadata(context));
                  }
                  if (_fullscreen) return SizedBox.expand(child: main);
                  final w = media['width'] as int? ?? 0;
                  final h = media['height'] as int? ?? 0;
                  final ratio = w > 0 && h > 0 ? w / h : 16 / 9;
                  final plan = computeDetailResponsivePlan(
                    availableWidthDp: box.maxWidth,
                    availableHeightDp: box.maxHeight,
                    imageAspectRatio: ratio,
                    isPhone: box.maxWidth < 640,
                    isMultiPage: false,
                  );
                  if (box.maxWidth >= 820 ||
                      plan.mode == DetailResponsiveMode.splitHorizontal) {
                    return Row(
                      children: [
                        Expanded(child: main),
                        VerticalDivider(
                          width: 1,
                          color: scheme.outlineVariant.withValues(alpha: 0.25),
                        ),
                        SizedBox(
                          width: plan.sideMetaWidthDp,
                          child: SingleChildScrollView(
                            child: _metadata(context),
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
                            180.0,
                            plan.stackedMediaMaxHeightDp,
                          ),
                          child: main,
                        ),
                        _metadata(context),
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
