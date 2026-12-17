part of 'ptilo_telegram_page.dart';

/// Holds one Telegram detail-video handoff between the compact detail surface
/// and the workspace-owned Reader opener. The payload is single-use and is
/// released by the consumer when Reader cannot take ownership.
final class _TelegramVideoPlaybackHandoff {
  _TelegramVideoPlaybackHandoff._();

  static ReaderPlaybackSurface? _pending;
  static String? _pendingWorkId;

  static void offer(String workId, ReaderPlaybackSurface surface) {
    final previous = _pending;
    _pending = surface;
    _pendingWorkId = workId;
  }

  static ({String workId, ReaderPlaybackSurface surface})? take() {
    final surface = _pending;
    final workId = _pendingWorkId;
    _pending = null;
    _pendingWorkId = null;
    if (surface == null || workId == null) return null;
    return (workId: workId, surface: surface);
  }
}

class _VideoPreview extends StatelessWidget {
  const _VideoPreview({
    super.key,
    required this.client,
    required this.item,
    required this.video,
    required this.open,
    required this.expired,
  });
  final PtiloCoreClient client;
  final _Data video;
  final _Data item;
  final VoidCallback open;
  final VoidCallback expired;

  @override
  Widget build(BuildContext context) {
    final s = context.t.ptilo;
    final cover = item['image'];
    final spoiler = video['spoiler'] == true;
    final w = video['width'] as int;
    final h = video['height'] as int;
    final seconds = (video['durationMs'] as int? ?? 0) ~/ 1000;
    final duration = seconds == 0
        ? ''
        : ' · ${seconds ~/ 60}:${(seconds % 60).toString().padLeft(2, '0')}';
    return ConstrainedBox(
      constraints: const BoxConstraints(maxWidth: 480, maxHeight: 380),
      child: AspectRatio(
        aspectRatio: w > 0 && h > 0 ? (w / h).clamp(.55, 2.5) : 16 / 9,
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (!spoiler && cover is _Data)
              _MessageImage(
                client: client,
                chatId: item['chatId'] as int,
                messageId: item['id'] as int,
                image: cover,
                videoPoster: true,
                expired: expired,
                open: open,
              ),
            Align(
              alignment: cover is _Data && !spoiler
                  ? Alignment.bottomCenter
                  : Alignment.center,
              child: Padding(
                padding: EdgeInsets.all(context.gap),
                child: FilledButton.tonalIcon(
                  onPressed: open,
                  icon: Icon(
                    spoiler
                        ? Icons.visibility_off_outlined
                        : Icons.play_arrow_rounded,
                  ),
                  label: Text(spoiler ? s.spoiler : '${s.play}$duration'),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

// The player must not store private Telegram sources in global playback history.
class _PrivatePlayback
    implements VideoProgressStore, MediaPlaybackHistoryStore {
  const _PrivatePlayback();
  @override
  Future<VideoProgressEntry?> load(String key) async => null;
  @override
  Future<void> save(VideoProgressEntry entry, {required String key}) async {}
  @override
  Future<void> remove(String key) async {}
  @override
  Future<void> record(MediaPlaybackHistoryEntry entry) async {}
  @override
  Future<void> clear() async {}
  @override
  Future<List<MediaPlaybackHistoryEntry>> listRecent({int limit = 100}) async =>
      const [];
}

class _MessageVideo extends StatefulWidget {
  const _MessageVideo({
    required this.client,
    required this.item,
    required this.expired,
    required this.fullscreen,
    required this.toggle,
    this.compactControls = false,
    this.active = true,
  });
  final PtiloCoreClient client;
  final _Data item;
  final VoidCallback expired;
  final bool fullscreen;
  final VoidCallback toggle;
  final bool compactControls;
  final bool active;
  @override
  State<_MessageVideo> createState() => _MessageVideoState();
}

class _MessageVideoState extends State<_MessageVideo> {
  String? _id;
  VideoPageTarget? _target;
  bool _failed = false;
  final VideoSurfacePortalController _surface = VideoSurfacePortalController();

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _close(PtiloCoreClient client, String id) async {
    try {
      await client.telegramCloseVideo(id);
    } on PtiloBridgeError {
      // The engine also revokes the previous stream on replacement or logout.
    }
  }

  @override
  void dispose() {
    final id = _id;
    if (id != null) {
      unawaited(_surface.releaseSource());
    } else {
      _surface.dispose();
    }
    super.dispose();
  }

  Future<void> _load() async {
    final client = widget.client;
    final item = widget.item;
    try {
      final stream = await client.telegramOpenVideo(
        item['chatId'] as int,
        item['id'] as int,
      );
      if (!mounted) {
        await _close(client, stream.id);
        return;
      }
      _id = stream.id;
      _surface.updateMediaIdentity(stream.url);
      _surface.setReleaseSource(() => _close(client, stream.id));
      setState(
        () => _target = VideoPageTarget(
          // Keep the real stream URL as the playback identity so the Reader
          // can claim this exact live transport instead of opening a second
          // Telegram stream.
          sourcePath: stream.url,
          entryName: 'Telegram',
          pageIndex: 0,
          progressKey: 'telegram-private',
          sizeBytes: (item['video'] as _Data)['sizeBytes'] as int? ?? 0,
          resolveDirectPath: () async => stream.url,
          readBytes: () async => null,
        ),
      );
    } catch (error) {
      if (!mounted) return;
      if (_code(error) == 'AUTHENTICATION_REQUIRED') {
        widget.expired();
        return;
      }
      setState(() => _failed = true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = context.t.ptilo;
    final target = _target;
    if (_failed) {
      return Center(
        child: TextButton.icon(
          onPressed: () {
            setState(() => _failed = false);
            _load();
          },
          icon: const Icon(Icons.refresh),
          label: Text('${s.videoError} · ${s.retry}'),
        ),
      );
    }
    if (target == null) return const Center(child: CircularProgressIndicator());
    final player = VideoPageSurface(
      target: target,
      settings: const VideoPageSettings(autoplay: false),
      labels: VideoLabels(
        play: s.play,
        pause: s.pause,
        backward: s.backward,
        forward: s.forward,
        volume: s.volume,
        subtitles: s.subtitles,
        speed: s.speed,
        more: s.more,
        info: s.info,
        fullscreen: widget.fullscreen ? s.exitFullscreen : s.fullscreen,
        cannotPlay: s.videoError,
        retry: s.retry,
        buffering: s.buffering,
      ),
      active: widget.active,
      compactControls: widget.compactControls,
      fushiDesktopPlayer: widget.compactControls
          ? null
          : const FushiDesktopPlayer(),
      progressStore: const _PrivatePlayback(),
      historyStore: const _PrivatePlayback(),
      participatesInReaderBindings: true,
      enableFramePreview: false,
      enableKeyboardShortcuts: !widget.compactControls,
      reduceMotion: MediaQuery.disableAnimationsOf(context),
      onFullscreen: () {
        if (widget.compactControls && _surface.isAvailable) {
          _TelegramVideoPlaybackHandoff.offer(_workKey(widget.item), _surface);
        }
        widget.toggle();
      },
    );
    return VideoSurfacePortal(controller: _surface, child: player);
  }
}
