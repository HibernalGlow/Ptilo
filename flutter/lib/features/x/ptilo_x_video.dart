part of 'ptilo_x_page.dart';

// X timeline media can include account-specific recommendations. Keep playback
// progress and history out of the shared, cross-site player stores.
class _XPrivatePlayback
    implements VideoProgressStore, MediaPlaybackHistoryStore {
  const _XPrivatePlayback();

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

Future<void> _openXVideo(
  BuildContext context,
  Map<String, Object?> media,
  String postId,
) async {
  final source = media['playbackUrl']?.toString().trim() ?? '';
  final labels = context.t.ptilo;
  if (source.isEmpty) return;
  final target = VideoPageTarget(
    sourcePath: 'X',
    entryName: postId,
    pageIndex: 0,
    progressKey: 'x-private-$postId-${media['playbackUrl'].hashCode}',
    resolveDirectPath: () async => source,
    readBytes: () async => null,
  );
  await showDialog<void>(
    context: context,
    builder: (dialogContext) => Dialog.fullscreen(
      child: Scaffold(
        appBar: AppBar(
          title: Text('X · ${labels.x_video_label}'),
          actions: [
            IconButton(
              tooltip: MaterialLocalizations.of(dialogContext)
                  .closeButtonTooltip,
              onPressed: () => Navigator.of(dialogContext).pop(),
              icon: const Icon(Icons.close_rounded),
            ),
          ],
        ),
        body: SafeArea(
          child: VideoPageSurface(
            target: target,
            labels: VideoLabels(
              play: labels.x_video_play,
              pause: labels.x_video_pause,
              backward: labels.x_video_backward,
              forward: labels.x_video_forward,
              volume: labels.x_video_volume,
              subtitles: labels.x_video_subtitles,
              speed: labels.x_video_speed,
              more: labels.x_video_more,
              info: labels.x_video_info,
              fullscreen: labels.x_video_fullscreen,
              cannotPlay: labels.x_video_error,
              retry: labels.x_video_retry,
              buffering: labels.x_video_buffering,
            ),
            progressStore: const _XPrivatePlayback(),
            historyStore: const _XPrivatePlayback(),
            participatesInReaderBindings: false,
            enableFramePreview: false,
            enableKeyboardShortcuts: true,
            reduceMotion: MediaQuery.disableAnimationsOf(dialogContext),
          ),
        ),
      ),
    ),
  );
}
