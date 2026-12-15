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

Widget _buildXVideoSurface(
  BuildContext context, {
  required String playbackUrl,
  required String postId,
  int pageIndex = 0,
  bool compactControls = false,
  VoidCallback? onFullscreenToggle,
}) {
  final labels = context.t.ptilo;
  final target = VideoPageTarget(
    sourcePath: 'X',
    entryName: postId,
    pageIndex: pageIndex,
    progressKey: 'x-private-$postId-$pageIndex-${playbackUrl.hashCode}',
    resolveDirectPath: () async => playbackUrl,
    readBytes: () async => null,
  );
  return VideoPageSurface(
    key: ValueKey('x_detail_video_${postId}_$pageIndex'),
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
    compactControls: compactControls,
    onFullscreenToggle: onFullscreenToggle,
    reduceMotion: MediaQuery.disableAnimationsOf(context),
  );
}
