import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_video_metadata.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

const _videoUrl = 'https://media.example.invalid/download/signed?token=abc';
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

  testWidgets(
    'Booru detail hands the original URL and headers to the shared player',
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
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final settings = PtiloSettingsStore(client: client);
      addTearDown(controller.dispose);
      addTearDown(settings.dispose);
      final artwork = controller.externalWorkToArtworkItem(
        _work(sourceId: 'danbooru', primary: 'video', original: _videoUrl),
      );
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(brightness: Brightness.light)
                .copyWith(splashFactory: NoSplash.splashFactory),
            home: Scaffold(
              body: PtiloIllustInspectorPane(
                artwork: artwork,
                controller: controller,
                settingsStore: settings,
                presentationStyle: PtiloDetailPresentationStyle.floatingCenter,
                sidebarSide: PtiloDetailSidebarSide.right,
                sidebarPinned: false,
                isPhone: true,
                onChangeStyle: (_, _) {},
                onTogglePinned: () {},
                onClose: () {},
                onOpenArtwork: (_) {},
                onOpenArtist: () {},
                onOpenTagSearch: (_) {},
                onOpenReader: (_) => fail('Video was sent to the image reader'),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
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
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump();
    },
  );
}
