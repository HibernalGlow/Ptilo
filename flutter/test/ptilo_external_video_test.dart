import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_row.dart';
import 'package:ptilo_flutter/features/settings/ptilo_media_preferences.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_video_metadata.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

const _videoUrl = 'https://media.example.invalid/download/signed?token=abc';
const _coverUrl = 'https://media.example.invalid/cover.png';
const _postId = 'patreon:34:12';
const _headers = {'Referer': 'https://source.example.invalid/'};

MediaWork _work({
  required String sourceId,
  String original = '',
  String primary = '',
  List<String> pages = const [],
  List<CreatorPostAttachment> attachments = const [],
}) => MediaWork(
  id: '1',
  sourceId: sourceId,
  sourceDisplayName: sourceId,
  category: ContentSourceCategory.booru,
  kind: MediaWorkKind.audioVideo,
  title: 'Video post',
  artistId: 'a',
  artistName: 'Artist',
  tags: const [],
  originalUrl: original,
  primaryFileType: primary,
  pageUrls: pages,
  attachments: attachments,
  mediaHeaders: _headers,
);

void main() {
  test(
    'Pawchive mixed posts retain playable attachments and skip previews',
    () {
      final attachments = ptiloExternalAttachments([
        {'url': _videoUrl, 'kind': 'video', 'name': 'Video'},
        {
          'url': 'https://cdn.example.invalid/preview.mp4',
          'kind': 'video',
          'previewOnly': true,
        },
        {'url': 'https://cdn.example.invalid/archive.zip', 'kind': 'archive'},
      ]);
      expect(
        ptiloExternalVideoUrls(
          _work(
            sourceId: 'pawchive',
            primary: 'photo',
            pages: ['https://cdn.example.invalid/post.png'],
            attachments: attachments,
          ),
        ),
        {_videoUrl},
      );
    },
  );

  test(
    'Booru MP4/WebM detection works with URL query and metadata-only files',
    () {
      const webm = 'https://cdn.example.invalid/clip.WEBM?download=1';
      expect(
        ptiloExternalVideoUrls(_work(sourceId: 'danbooru', pages: [webm])),
        {webm},
      );
      expect(
        ptiloExternalVideoUrls(
          _work(sourceId: 'danbooru', primary: 'video', original: _videoUrl),
        ),
        {_videoUrl},
      );
    },
  );

  for (final (sourceId, legacy) in [
    ('danbooru', false),
    ('pawchive', false),
    ('pawchive', true),
  ]) {
    testWidgets(
      '$sourceId ${legacy ? 'legacy mixed bookmark' : 'video post'} plays, downloads and reopens the same Fushi video offline',
      (tester) async {
        tester.view.physicalSize = const Size(840, 1640);
        tester.view.devicePixelRatio = 2;
        addTearDown(tester.view.reset);
        SharedPreferences.setMockInitialValues({});
        final registry = FushiMediaHostRegistry.instance;
        final previous = registry.liveHostAdapter;
        final signals = ChangeNotifier();
        Map<String, String>? openedHeaders;
        String? openedUrl;
        registry.liveHostAdapter = FushiHostMediaAdapter(
          portFactory: () => FushiVideoControllerPort(
            listenable: signals,
            readIsPlaying: () => false,
            readPositionMs: () => 0,
            readDurationMs: () => 20000,
            readSpeed: () => 1,
            readSubtitleDelayMs: () => 0,
            readPrimarySubtitleText: () => 'Embedded subtitle',
            onOpen:
                (
                  uri, {
                  resumeAt,
                  autoplay = true,
                  hardwareDecode = true,
                  deinterlace = false,
                  headers = const {},
                }) async {
                  openedUrl = uri;
                  openedHeaders = headers;
                },
            onClose: () async {},
            onPlay: () async {},
            onPause: () async {},
            onSeekMs: (_) async {},
          ),
        );
        addTearDown(() {
          registry.liveHostAdapter = previous;
          signals.dispose();
        });
        final directory = Directory.systemTemp.createTempSync(
          'ptilo-video-test',
        );
        addTearDown(() => directory.deleteSync(recursive: true));
        final cachedFile = File('${directory.path}/movie.mp4');
        cachedFile.writeAsStringSync('native port fixture');
        final download = _VideoDownloadTransport(
          cachedFile.path,
          legacy: legacy,
        );
        final client = PtiloCoreClient(transport: download);
        final controller = PtiloWorkspaceController(client: client);
        final settings = PtiloSettingsStore(client: client);
        addTearDown(controller.dispose);
        addTearDown(settings.dispose);
        expect(
          PtiloMediaPreferences(settings).backend,
          MediaPlayerBackendKind.rossi,
        );
        await settings.setValue(PtiloMediaPreferences.backendKey, 'fushi');
        final artwork = legacy
            ? ptiloBookmarkRowToArtwork({
                'sourceId': sourceId,
                'workId': _postId,
                'pageUrls': [_coverUrl],
                'previewUrl': _coverUrl,
                'pageCount': 2,
                'mediaType': 'illust',
              }, const ColorScheme.light())
            : controller.externalWorkToArtworkItem(
                _work(
                  sourceId: sourceId,
                  primary: 'video',
                  original: _videoUrl,
                  attachments: sourceId == 'pawchive'
                      ? ptiloExternalAttachments([
                          {'url': _videoUrl, 'kind': 'video'},
                        ])
                      : const [],
                ),
              );
        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              theme: VenireTheme.build(brightness: Brightness.light)
                  .copyWith(splashFactory: NoSplash.splashFactory),
              home: Scaffold(
                body: ListenableBuilder(
                  listenable: controller,
                  builder: (context, _) => PtiloIllustInspectorPane(
                    artwork: artwork,
                    controller: controller,
                    settingsStore: settings,
                    presentationStyle:
                        PtiloDetailPresentationStyle.floatingCenter,
                    sidebarSide: PtiloDetailSidebarSide.right,
                    sidebarPinned: false,
                    isPhone: true,
                    onChangeStyle: (_, _) {},
                    onTogglePinned: () {},
                    onClose: () {},
                    onOpenArtwork: (_) {},
                    onOpenArtist: () {},
                    onOpenTagSearch: (_) {},
                    onOpenReader: (_) =>
                        fail('Video was sent to the image reader'),
                  ),
                ),
              ),
            ),
          ),
        );
        await tester.pump(const Duration(milliseconds: 500));
        if (legacy) {
          expect(artwork.videoUrls, isEmpty);
          expect(find.byIcon(Icons.play_arrow_rounded), findsNothing);
          await controller.loadArtworkDetailExtras(artwork);
          await tester.pump(const Duration(milliseconds: 500));
          expect(controller.detailCache[artwork.id]?.pageUrls, [_coverUrl]);
          expect(find.byIcon(Icons.play_arrow_rounded), findsOneWidget);
          await tester.tap(find.byIcon(Icons.play_arrow_rounded));
          await tester.pump(const Duration(milliseconds: 500));
        }
        await tester.tap(find.byIcon(Icons.play_arrow_rounded));
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 500));
        final surface = tester.widget<VideoPageSurface>(
          find.byType(VideoPageSurface),
        );
        expect(surface.target.sourcePath, _videoUrl);
        expect(surface.target.headers, _headers);
        expect(openedUrl, _videoUrl);
        expect(openedHeaders, _headers);
        expect(surface.settings.playerBackend, MediaPlayerBackendKind.fushi);
        expect(surface.participatesInReaderBindings, isFalse);
        await tester.tap(find.byKey(const ValueKey('fushi-playback-tools')));
        await tester.pump(const Duration(milliseconds: 500));
        expect(find.text('Embedded subtitle'), findsOneWidget);
        Navigator.of(tester.element(find.byType(VideoPageSurface))).pop();
        await tester.pump(const Duration(milliseconds: 500));
        await tester.tap(find.byKey(const ValueKey('download-current-video')));
        await tester.pump(const Duration(milliseconds: 500));
        expect(download.executed?['referer'], _headers['Referer']);
        expect(download.executed?['mediaUrl'], _videoUrl);
        expect(download.executed?['sourceId'], sourceId);
        expect(find.text(cachedFile.path), findsOneWidget);
        Navigator.of(tester.element(find.byType(VideoPageSurface))).pop();
        await tester.pump(const Duration(milliseconds: 500));
        await tester.tap(find.byIcon(Icons.play_arrow_rounded));
        await tester.pump(const Duration(milliseconds: 500));
        expect(openedUrl, Uri.file(cachedFile.path).toString());
        expect(openedHeaders, isEmpty);
        await tester.pumpWidget(const SizedBox.shrink());
        await tester.pump();
      },
    );
  }
}

final class _VideoDownloadTransport implements PtiloCoreTransport {
  _VideoDownloadTransport(this.path, {required this.legacy});

  final bool legacy;

  final String path;
  final loopback = LoopbackPtiloTransport();
  Map<String, Object?>? executed;

  @override
  String get transportName => legacy ? 'rust-frb-test' : 'video-download-test';

  @override
  bool get isConnected => loopback.isConnected;

  @override
  Future<void> connect() => loopback.connect();

  @override
  Future<void> disconnect() => loopback.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    switch (method) {
      case 'booru.post_detail':
        expect(params['postId'], _postId);
        return _ok({
          'nativeId': _postId,
          'title': 'Mixed bookmark',
          'previewUrl': _coverUrl,
          'pageUrls': [_coverUrl],
          'primaryFileType': 'photo',
          'attachments': [
            {'url': _coverUrl, 'kind': 'photo'},
            {'url': _videoUrl, 'kind': 'video'},
            {
              'url': 'https://media.example.invalid/preview.mp4',
              'kind': 'video',
              'previewOnly': true,
            },
          ],
          'mediaHeaders': _headers,
        });
      case 'download.get_work_metadata':
        return _ok({
          'assets': [
            {
              'kind': 'video',
              'sourceUrl': 'https://other/video.mp4',
              'path': 'other',
            },
            if (executed != null)
              {'kind': 'video', 'sourceUrl': _videoUrl, 'path': path},
          ],
        });
      case 'booru_download.enqueue':
        expect(params['videoAttachment'], true);
        return _ok({
          'task': {
            'canonicalKey':
                "${params['sourceId']}:${params['nativeId']}:video-hash",
            'destFilePath': path,
          },
        });
      case 'booru_download.execute_one':
        executed = params;
        return _ok({'destFilePath': path, 'state': 'COMPLETED'});
      default:
        return loopback.invoke(method, params);
    }
  }

  PtiloBridgeResponse _ok(Map<String, Object?> data) => PtiloBridgeResponse(
    id: 'video-download',
    ok: true,
    result: {'ok': true, 'data': data},
  );
}
