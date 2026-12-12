import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/settings/ptilo_media_preferences.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_media_player/venire_media_player.dart';

Future<void> showPtiloExternalVideoPlayer(
  BuildContext context, {
  required PtiloArtworkItem artwork,
  required List<String> urls,
  required String selectedUrl,
  required Map<String, String> mediaHeaders,
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore? settingsStore,
}) => Navigator.of(context).push<void>(
  MaterialPageRoute<void>(
    fullscreenDialog: true,
    builder: (_) => _ExternalVideoPlayer(
      artwork: artwork,
      urls: urls,
      selectedUrl: selectedUrl,
      mediaHeaders: mediaHeaders,
      controller: controller,
      settingsStore: settingsStore,
    ),
  ),
);

class _ExternalVideoPlayer extends StatefulWidget {
  const _ExternalVideoPlayer({
    required this.artwork,
    required this.urls,
    required this.selectedUrl,
    required this.mediaHeaders,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloArtworkItem artwork;
  final List<String> urls;
  final String selectedUrl;
  final Map<String, String> mediaHeaders;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;

  @override
  State<_ExternalVideoPlayer> createState() => _ExternalVideoPlayerState();
}

class _ExternalVideoPlayerState extends State<_ExternalVideoPlayer> {
  late final _items = [
    for (final (index, url) in widget.urls.indexed)
      MediaPlaylistItem(
        id: '${widget.artwork.sourceId}:${widget.artwork.id}:video:$index',
        title: widget.urls.length == 1
            ? widget.artwork.title
            : '${widget.artwork.title} (${index + 1}/${widget.urls.length})',
        source: url,
        headers: PtiloAsyncImage.effectiveNetworkHeadersFor(
          url,
          headers: widget.mediaHeaders,
        ),
      ),
  ];
  late int _index = widget.urls.indexOf(widget.selectedUrl);
  bool _fullscreen = false;
  MediaPlayerBackendKind? _sessionBackend;

  Future<String?> _download(MediaPlaylistItem item) async {
    final controller = widget.controller;
    try {
      final result = await controller.client.enqueueAndExecuteExternalDownload(
        sourceId: widget.artwork.sourceId,
        nativeId: widget.artwork.id,
        title: item.title,
        mediaUrl: item.source,
        headers: item.headers,
        videoAttachment: true,
      );
      return result['destFilePath'] as String?;
    } finally {
      await controller.refreshDownloadTasks();
    }
  }

  void _changeBackend(MediaPlayerBackendKind kind) {
    final store = widget.settingsStore;
    if (store != null) {
      unawaited(store.setValue(PtiloMediaPreferences.backendKey, kind.name));
    } else {
      setState(() => _sessionBackend = kind);
    }
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: widget.settingsStore ?? const AlwaysStoppedAnimation(null),
    builder: (context, _) {
      final preferences = PtiloMediaPreferences(widget.settingsStore);
      final item = _items[_index];
      return Scaffold(
        appBar: _fullscreen ? null : AppBar(title: Text(item.title)),
        body: SafeArea(
          child: VideoPageSurface(
            target: VideoPageTarget(
              sourcePath: item.source,
              entryName: item.title,
              pageIndex: _index,
              progressKey: item.id,
              headers: item.headers,
              resolveDirectPath: () async =>
                  await widget.controller.client.findDownloadedExternalVideo(
                    source: widget.artwork.sourceId,
                    workId: widget.artwork.id,
                    mediaUrl: item.source,
                  ) ??
                  item.source,
              readBytes: () async => null,
            ),
            settings: preferences.settings(
              context,
              sessionBackend: _sessionBackend,
            ),
            fit: preferences.fit,
            playlist: _items,
            currentPlaylistIndex: _index,
            onPlaylistItemRequested: (index, _) =>
                setState(() => _index = index),
            onFullscreen: () => setState(() => _fullscreen = !_fullscreen),
            onBackendChanged: _changeBackend,
            onDownload: () => _download(item),
            onRevealDownload: (path) => unawaited(
              widget.controller.openDownloadDirectory(specificPath: path),
            ),
            onControlsPinnedChanged: (pinned) => widget.settingsStore?.setValue(
              PtiloMediaPreferences.controlsPinnedKey,
              pinned,
            ),
            participatesInReaderBindings: false,
            enableKeyboardShortcuts: true,
            enableFramePreview: false,
            animateWave: false,
          ),
        ),
      );
    },
  );
}
