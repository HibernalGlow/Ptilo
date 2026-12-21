part of 'ptilo_telegram_page.dart';

bool _isMediaWork(_Data item) {
  if (item['image'] is _Data || item['video'] is _Data) return true;
  final rawGroup = item['groupItems'];
  return rawGroup is List &&
      rawGroup.any(
        (entry) =>
            entry is Map && (entry['image'] is Map || entry['video'] is Map),
      );
}

List<_Data> _groupMediaMembers(_Data item) {
  final rawGroup = item['groupItems'];
  if (rawGroup is List) {
    final members = <_Data>[
      for (final entry in rawGroup)
        if (entry is Map) Map<String, Object?>.from(entry),
    ].where((m) => m['image'] is _Data || m['video'] is _Data).toList();
    if (members.isNotEmpty) return members;
  }
  return (item['image'] is _Data || item['video'] is _Data)
      ? <_Data>[item]
      : const <_Data>[];
}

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
  final members = _groupMediaMembers(item);
  final primary = members.isNotEmpty ? members.first : item;
  final media = primary['video'] is _Data
      ? primary['video'] as _Data
      : (primary['image'] is _Data ? primary['image'] as _Data : null);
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
    pageCount: members.isEmpty ? 1 : members.length,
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

Future<String?> _findDownloadedTelegramFile(
  PtiloCoreClient client,
  String workId, {
  required bool isVideo,
}) async {
  final path = await client.findSharedAsset(
    source: 'telegram',
    workId: workId,
    slot: isVideo ? 'video' : 'p0',
  );
  if (path == null || path.trim().isEmpty) return null;
  final file = File(path.trim());
  if (await file.exists() && await file.length() > 0) return file.path;
  return null;
}

Future<
  ({
    List<String> pageUrls,
    Set<String> videoUrls,
    Map<String, String> imageFileByUrl,
    List<_Data> undownloadedMembers,
    Future<void> Function() releaseResources,
  })
>
_prepareTelegramMediaSession({
  required _Data item,
  required PtiloCoreClient client,
  bool includeDiscussionMedia = false,
  ReaderPlaybackSurface? playbackSurface,
  String? playbackSurfaceWorkId,
}) async {
  final members = <_Data>[..._groupMediaMembers(item)];
  if (includeDiscussionMedia && item['chatId'] is int && item['id'] is int) {
    try {
      final discussion = await client.telegramDiscussionReplies(
        item['chatId'] as int,
        item['id'] as int,
        limit: 100,
      );
      final discussionChatId = discussion['discussionChatId'];
      final rootId = discussion['discussionMessageId'];
      final replies =
          (discussion['items'] as List? ?? const [])
              .whereType<Map>()
              .map((raw) => Map<String, Object?>.from(raw))
              .where(
                (raw) =>
                    _isMediaWork(raw) &&
                    (rootId is! int || raw['id'] != rootId),
              )
              .toList()
            ..sort(
              (a, b) => (a['sentAtMs'] as int? ?? 0).compareTo(
                b['sentAtMs'] as int? ?? 0,
              ),
            );
      if (discussionChatId is int && replies.isNotEmpty) {
        final parsed = groupTelegramMediaMessages(
          replies.map(_toTelegramMessage).toList(),
        );
        members.addAll(parsed.map((message) => message.raw));
      }
    } catch (_) {
      // An inaccessible or absent discussion does not prevent reading the post.
    }
  }
  if (members.isEmpty) throw StateError('Telegram message has no media');
  final openedStreamIds = <String>[];
  final tempFiles = <File>[];
  final pageUrls = <String>[];
  final videoUrls = <String>{};
  final imageFileByUrl = <String, String>{};
  final undownloadedMembers = <_Data>[];
  var playbackSurfaceConsumed = false;

  Future<void> releaseResources() async {
    final streams = List<String>.of(openedStreamIds);
    openedStreamIds.clear();
    final files = List<File>.of(tempFiles);
    tempFiles.clear();
    for (final streamId in streams) {
      try {
        await client.telegramCloseVideo(streamId);
      } on PtiloBridgeError {
        // The stream can be revoked when the Telegram session expires.
      }
    }
    for (final file in files) {
      try {
        if (await file.exists()) await file.delete();
      } catch (_) {}
    }
  }

  try {
    for (final member in members) {
      final chatId = member['chatId'] as int;
      final messageId = member['id'] as int;
      final memberWorkId = '$chatId:$messageId';
      if (member['video'] is _Data) {
        final handedOffUrl = playbackSurface?.mediaIdentity.trim();
        if (!playbackSurfaceConsumed &&
            handedOffUrl != null &&
            handedOffUrl.isNotEmpty &&
            playbackSurfaceWorkId == memberWorkId) {
          pageUrls.add(handedOffUrl);
          videoUrls.add(handedOffUrl);
          playbackSurfaceConsumed = true;
          continue;
        }
        final downloadedVideo = await _findDownloadedTelegramFile(
          client,
          memberWorkId,
          isVideo: true,
        );
        if (downloadedVideo != null) {
          final url =
              'telegram-video://$chatId/$messageId.mp4?venire_media=video';
          imageFileByUrl[url] = downloadedVideo;
          pageUrls.add(url);
          videoUrls.add(url);
          continue;
        }
        undownloadedMembers.add(member);
        final stream = await client.telegramOpenVideo(chatId, messageId);
        openedStreamIds.add(stream.id);
        final uri = Uri.parse(stream.url);
        final readerUrl = uri
            .replace(
              queryParameters: {
                ...uri.queryParameters,
                'venire_media': 'video',
              },
            )
            .toString();
        pageUrls.add(readerUrl);
        videoUrls.add(readerUrl);
      } else if (member['image'] is _Data) {
        final url = 'telegram-image://$chatId/$messageId.jpg';
        final downloadedImage = await _findDownloadedTelegramFile(
          client,
          memberWorkId,
          isVideo: false,
        );
        if (downloadedImage != null) {
          imageFileByUrl[url] = downloadedImage;
          pageUrls.add(url);
          continue;
        }
        undownloadedMembers.add(member);
        final media = await client.telegramMessageImageMedia(
          chatId,
          messageId,
          full: true,
        );
        String? resolvedPath;
        final cachedPath = media.path?.trim();
        if (!kIsWeb && cachedPath != null && cachedPath.isNotEmpty) {
          final cachedFile = File(cachedPath);
          if (await cachedFile.exists() && await cachedFile.length() > 0) {
            resolvedPath = cachedFile.path;
          }
        }
        if (resolvedPath == null) {
          final bytes = media.bytes;
          if (bytes == null || bytes.isEmpty) {
            throw StateError('Telegram image unavailable');
          }
          final file = File(
            '${Directory.systemTemp.path}/venire_tg_${chatId}_${messageId}_${DateTime.now().microsecondsSinceEpoch}.jpg',
          );
          await file.writeAsBytes(bytes, flush: true);
          tempFiles.add(file);
          resolvedPath = file.path;
        }
        imageFileByUrl[url] = resolvedPath;
        pageUrls.add(url);
      }
    }
  } catch (_) {
    await releaseResources();
    rethrow;
  }

  if (pageUrls.isEmpty) {
    await releaseResources();
    throw StateError('Telegram message has no media');
  }
  return (
    pageUrls: pageUrls,
    videoUrls: videoUrls,
    imageFileByUrl: imageFileByUrl,
    undownloadedMembers: undownloadedMembers,
    releaseResources: releaseResources,
  );
}

void _triggerTelegramSaveWhileReading(
  PtiloWorkspaceController? workspaceController,
  PtiloArtworkItem primaryArt,
  List<_Data> undownloadedMembers,
) {
  if (workspaceController == null ||
      !workspaceController.isSaveWhileReadingEnabled(primaryArt.sourceId)) {
    return;
  }
  for (final member in undownloadedMembers) {
    final key = _workKey(member);
    final targetArt = key == primaryArt.id
        ? primaryArt
        : PtiloArtworkItem(
            id: key,
            title: primaryArt.title,
            translatedTitle: primaryArt.translatedTitle,
            artistId: primaryArt.artistId,
            artistName: primaryArt.artistName,
            translatedArtistName: primaryArt.translatedArtistName,
            width: primaryArt.width,
            height: primaryArt.height,
            pageCount: 1,
            bookmarkCount: primaryArt.bookmarkCount,
            tags: primaryArt.tags,
            caption: primaryArt.caption,
            createDate: primaryArt.createDate,
            topColor: primaryArt.topColor,
            bottomColor: primaryArt.bottomColor,
            artistStatus: primaryArt.artistStatus,
            mediaType: PtiloMediaLens.illust,
            sourceId: 'telegram',
          );
    unawaited(workspaceController.enqueueSaveWhileReading(targetArt));
  }
}

bool _matchesTelegramWorkOrMember(_Data item, String? workId) {
  if (workId == null || workId.isEmpty) return false;
  if (_workKey(item) == workId) return true;
  return _groupMediaMembers(item).any((member) => _workKey(member) == workId);
}

Future<OpenMediaRequest> _resolveTelegramMediaRequest({
  required PtiloArtworkItem art,
  required _Data item,
  required PtiloCoreClient client,
  required PtiloWorkspaceController? workspaceController,
  required MediaReaderCollection collection,
  bool includeDiscussionMedia = false,
  ReaderPlaybackSurface? playbackSurface,
  String? playbackSurfaceWorkId,
}) async {
  final effectivePlaybackSurface =
      _matchesTelegramWorkOrMember(item, playbackSurfaceWorkId)
      ? playbackSurface
      : null;
  final session = await _prepareTelegramMediaSession(
    item: item,
    client: client,
    includeDiscussionMedia: includeDiscussionMedia,
    playbackSurface: effectivePlaybackSurface,
    playbackSurfaceWorkId: playbackSurfaceWorkId,
  );
  _triggerTelegramSaveWhileReading(
    workspaceController,
    art,
    session.undownloadedMembers,
  );
  final sessionDelegate = workspaceController == null
      ? ReaderSessionDelegate(
          persistInHostHistory: false,
          onReaderClosed: () async {
            await session.releaseResources();
            await effectivePlaybackSurface?.releaseFromReader();
          },
        )
      : buildPtiloReaderSessionDelegate(
          workspaceController,
          art,
          onReaderClosed: () async {
            await session.releaseResources();
            await effectivePlaybackSurface?.releaseFromReader();
          },
        );
  final playbackPage = effectivePlaybackSurface == null
      ? 0
      : session.pageUrls.indexOf(effectivePlaybackSurface.mediaIdentity);
  final request = buildPtiloMediaRequest(
    art: art,
    client: client,
    collection: collection,
    page: playbackPage < 0 ? 0 : playbackPage,
    pageUrlsOverride: session.pageUrls,
    videoUrls: session.videoUrls,
    imageFileResolver: (url) async => session.imageFileByUrl[url],
    sessionDelegate: sessionDelegate,
    playbackSurface: effectivePlaybackSurface,
  );
  if (request == null) {
    await session.releaseResources();
    throw StateError('Telegram media could not be resolved');
  }
  return request;
}

Future<PtiloReaderWorks> _buildTelegramReaderWorks(
  BuildContext context, {
  required String title,
  required Iterable<_Data> initialItems,
  required PtiloCoreClient client,
  required PtiloWorkspaceController? workspaceController,
  bool includeDiscussionMedia = false,
  ReaderPlaybackSurface? playbackSurface,
  String? playbackSurfaceWorkId,
  String? cursor,
  Future<({List<_Data> items, String? nextCursor})> Function(String cursor)?
  loadPage,
}) async {
  final messagesByWorkId = <String, _Data>{};
  final resolvedRequests = <String, Future<OpenMediaRequest>>{};
  Future<List<_Data>> expandWithDiscussionMedia(Iterable<_Data> source) async {
    final expanded = <_Data>[];
    for (final item in source) {
      if (_isMediaWork(item)) expanded.add(item);
      if (!includeDiscussionMedia || !_isMediaWork(item)) continue;
      try {
        final discussion = await client.telegramDiscussionReplies(
          item['chatId'] as int,
          item['id'] as int,
          limit: 100,
        );
        final rootId = discussion['discussionMessageId'];
        final replies =
            (discussion['items'] as List? ?? const [])
                .whereType<Map>()
                .map((raw) => Map<String, Object?>.from(raw))
                .where(
                  (raw) =>
                      _isMediaWork(raw) &&
                      (rootId is! int || raw['id'] != rootId),
                )
                .toList()
              ..sort(
                (a, b) => (a['sentAtMs'] as int? ?? 0).compareTo(
                  b['sentAtMs'] as int? ?? 0,
                ),
              );
        expanded.addAll(
          groupTelegramMediaMessages(replies.map(_toTelegramMessage).toList())
              .map((message) => message.raw),
        );
      } catch (_) {
        // Keep the original post in the collection when comments are unavailable.
      }
    }
    return expanded;
  }

  final expandedInitialItems = await expandWithDiscussionMedia(initialItems);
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
    items: mapItems(expandedInitialItems),
    playbackSurface: playbackSurface,
    playbackSurfaceWorkId: playbackSurfaceWorkId,
    cursor: cursor,
    loadPage: loadPage == null
        ? null
        : (next) async {
            final page = await loadPage(next);
            if (!context.mounted) {
              throw StateError('Telegram profile is no longer available');
            }
            return PtiloPagedResult(
              items: mapItems(await expandWithDiscussionMedia(page.items)),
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
        includeDiscussionMedia: includeDiscussionMedia,
        playbackSurface: playbackSurface,
        playbackSurfaceWorkId: playbackSurfaceWorkId,
      ),
    ),
  );
}

Widget? _buildTelegramLiveMedia(
  BuildContext context, {
  required _Data item,
  int pageIndex = 0,
  required PtiloCoreClient client,
  required VoidCallback expired,
  required bool active,
  required VoidCallback onOpenReader,
}) {
  final members = _groupMediaMembers(item);
  final target = members.isEmpty
      ? item
      : members[pageIndex.clamp(0, members.length - 1)];
  final video = target['video'];
  if (video is _Data) {
    return KeyedSubtree(
      key: ValueKey('telegram-live-video-${_workKey(target)}'),
      child: _MessageVideo(
        item: target,
        client: client,
        expired: expired,
        fullscreen: false,
        compactControls: true,
        active: active,
        toggle: onOpenReader,
      ),
    );
  }
  final image = target['image'];
  if (image is _Data) {
    return _MessageImage(
      key: ValueKey('telegram-live-image-${_workKey(target)}'),
      client: client,
      chatId: target['chatId'] as int,
      messageId: target['id'] as int,
      image: image,
      expired: expired,
      open: onOpenReader,
      full: true,
    );
  }
  return null;
}

/// 将 Telegram 媒体作品（单条或多图/多视频组图）统一移交 Rossi 阅读器全屏查看。
/// 视频经本地 loopback 流加 `?venire_media=video` 透传给阅读器完整播放器，退出时关闭流；
/// 图片写入临时文件并在退出阅读器后立即清理，不残留私密缓存。
Future<void> _handoffTelegramWorkToRossi(
  BuildContext context, {
  required _Data item,
  int initialPage = 0,
  required PtiloCoreClient client,
  required CapabilityDispatcher dispatcher,
  required PtiloWorkspaceController? workspaceController,
  required bool inSwimlane,
  bool includeDiscussionMedia = false,
  ReaderPlaybackSurface? playbackSurface,
  String? playbackSurfaceWorkId,
  required VoidCallback expired,
  ValueChanged<String>? onOpenTag,
}) async {
  final members = _groupMediaMembers(item);
  if (members.isEmpty) return;
  final art = _telegramWorkToArtwork(context, item);
  final effectivePlaybackSurface =
      _matchesTelegramWorkOrMember(item, playbackSurfaceWorkId)
      ? playbackSurface
      : null;
  final hasVideo = members.any((m) => m['video'] is _Data);
  Future<void> Function()? releaseResources;
  var readerOwnsResources = false;
  try {
    final session = await _prepareTelegramMediaSession(
      item: item,
      client: client,
      includeDiscussionMedia: includeDiscussionMedia,
      playbackSurface: effectivePlaybackSurface,
      playbackSurfaceWorkId: playbackSurfaceWorkId,
    );
    releaseResources = session.releaseResources;
    _triggerTelegramSaveWhileReading(
      workspaceController,
      art,
      session.undownloadedMembers,
    );
    if (!context.mounted) return;
    final sessionDelegate = workspaceController != null
        ? buildPtiloReaderSessionDelegate(
            workspaceController,
            art,
            onOpenTag: onOpenTag,
            onReaderClosed: () async {
              await session.releaseResources();
              await effectivePlaybackSurface?.releaseFromReader();
            },
          )
        : ReaderSessionDelegate(
            persistInHostHistory: false,
            onReaderClosed: () async {
              await session.releaseResources();
              await effectivePlaybackSurface?.releaseFromReader();
            },
          );
    final playbackPage = effectivePlaybackSurface == null
        ? 0
        : session.pageUrls.indexOf(effectivePlaybackSurface.mediaIdentity);
    final result = await handoffIllustToRossi(
      context: context,
      dispatcher: dispatcher,
      art: art,
      page: playbackPage >= 0 ? playbackPage : initialPage,
      inSwimlane: inSwimlane,
      client: client,
      pageUrlsOverride: session.pageUrls,
      videoUrls: session.videoUrls,
      imageFileResolver: (url) async => session.imageFileByUrl[url],
      sessionDelegate: sessionDelegate,
      playbackSurface: effectivePlaybackSurface,
    );
    readerOwnsResources = inSwimlane && (result?.success ?? false);
    if (result?.success == true &&
        workspaceController?.isSaveWhileReadingEnabled(art.sourceId) == true) {
      unawaited(workspaceController!.enqueueSaveWhileReading(art));
    }
  } catch (error) {
    if (_code(error) == 'AUTHENTICATION_REQUIRED') {
      expired();
      return;
    }
    if (context.mounted) {
      VenireToast.show(
        context,
        hasVideo ? context.t.ptilo.videoError : context.t.ptilo.imageError,
        tone: VenireTone.error,
      );
    }
  } finally {
    if (!readerOwnsResources && releaseResources != null) {
      await releaseResources();
    }
    if (!readerOwnsResources) {
      await effectivePlaybackSurface?.releaseFromReader();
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
    this.settingsStore,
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
  final void Function({int page})? onOpenReader;
  final PtiloSettingsStore? settingsStore;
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
  late final List<_Data> _members = _groupMediaMembers(item);
  int _pageIndex = 0;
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
                    if (_members.length > 1)
                      DetailMiniPill(label: '${_members.length}P'),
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
          if (widget.settingsStore case final settings?)
            PtiloSegmentedSwitchTile(
              key: const ValueKey('telegram-reader-discussion-media-setting'),
              index: 0,
              count: 1,
              icon: Icons.forum_outlined,
              title: s.readerDiscussionMedia,
              subtitle: s.readerDiscussionMediaDescription,
              value: settings.boolValue(
                'telegram.reader.includeDiscussionMedia',
                false,
              ),
              onChanged: (value) => settings.setValue(
                'telegram.reader.includeDiscussionMedia',
                value,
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
    final activePage = _members.isEmpty
        ? 0
        : _pageIndex.clamp(0, _members.length - 1);
    final current = _members.isEmpty ? item : _members[activePage];
    final video = current['video'];
    final image = current['image'];
    final media = video ?? image;
    final title = _workTitle(context, item);
    final singleMedia = media is _Data
        ? KeyedSubtree(
            key: _members.length > 1
                ? ValueKey('telegram-work-page-${_workKey(current)}')
                : _mediaKey,
            child: video is _Data
                ? _MessageVideo(
                    item: current,
                    client: widget.client,
                    expired: widget.expired,
                    fullscreen: _fullscreen,
                    toggle: () => setState(() => _fullscreen = !_fullscreen),
                  )
                : _MessageImage(
                    client: widget.client,
                    chatId: current['chatId'] as int,
                    messageId: current['id'] as int,
                    image: media,
                    expired: widget.expired,
                    open: widget.onOpenReader == null
                        ? null
                        : () => widget.onOpenReader!(page: activePage),
                    full: true,
                  ),
          )
        : null;
    final main = singleMedia == null
        ? null
        : (_members.length <= 1
              ? singleMedia
              : Column(
                  children: [
                    Expanded(child: singleMedia),
                    Padding(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 12,
                        vertical: 6,
                      ),
                      child: Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        spacing: 8,
                        children: [
                          IconButton.filledTonal(
                            key: const ValueKey('telegram-work-page-prev'),
                            onPressed: activePage > 0
                                ? () => setState(
                                    () => _pageIndex = activePage - 1,
                                  )
                                : null,
                            icon: const Icon(
                              Icons.chevron_left_rounded,
                              size: 18,
                            ),
                          ),
                          Container(
                            key: const ValueKey('telegram-work-page-indicator'),
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 4,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.secondaryContainer,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              '${activePage + 1}/${_members.length}',
                              style: theme.textTheme.labelMedium?.copyWith(
                                color: scheme.onSecondaryContainer,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                          IconButton.filledTonal(
                            key: const ValueKey('telegram-work-page-next'),
                            onPressed: activePage + 1 < _members.length
                                ? () => setState(
                                    () => _pageIndex = activePage + 1,
                                  )
                                : null,
                            icon: const Icon(
                              Icons.chevron_right_rounded,
                              size: 18,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ));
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
                    isMultiPage: _members.length > 1,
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
