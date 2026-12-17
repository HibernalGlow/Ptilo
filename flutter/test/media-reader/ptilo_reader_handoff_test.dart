import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart' show PtiloBridgeResponse;
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';

import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

const _pages = [
  'https://i.pximg.net/img-original/9001_p0.jpg',
  'https://i.pximg.net/img-original/9001_p1.jpg',
];
const _art = PtiloArtworkItem(
  id: '9001',
  title: 'Reader handoff fixture',
  translatedTitle: '',
  artistId: '1234',
  artistName: 'Artist',
  translatedArtistName: '',
  width: 800,
  height: 1200,
  pageCount: 2,
  bookmarkCount: 0,
  tags: ['test'],
  topColor: Colors.black,
  bottomColor: Colors.black,
  artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
  pageUrls: _pages,
);

final class _ReaderProvider implements VenireEmbeddedImageReaderProvider {
  @override
  ModuleDescriptor get descriptor => const ModuleDescriptor(
    id: 'rossi',
    displayName: 'Rossi',
    summary: '',
    capabilities: {ModuleCapability.mangaReader},
  );

  OpenMediaRequest? receivedRequest;

  @override
  Widget buildImageReader(
    BuildContext context,
    OpenMediaRequest request, {
    ColorScheme? colorScheme,
  }) {
    receivedRequest = request;
    return const Scaffold(body: Text('Inline reader'));
  }

  @override
  void cacheImageReaderPalette({
    ColorScheme? colorScheme,
    ColorScheme? lightScheme,
    ColorScheme? darkScheme,
    ThemeMode? themeMode,
  }) {}

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

final class _DownloadDirectory extends Fake implements Directory {
  @override
  Future<Directory> create({bool recursive = false}) async => this;
}

final class _DownloadTransport implements PtiloCoreTransport {
  final _loopback = LoopbackPtiloTransport();
  final downloads = <Map<String, Object?>>[];
  final metadata = <Map<String, Object?>>[];

  @override
  bool get isConnected => _loopback.isConnected;
  @override
  String get transportName => _loopback.transportName;
  @override
  Future<void> connect() => _loopback.connect();
  @override
  Future<void> disconnect() => _loopback.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?>? params,
  ]) {
    if (method == 'download.illust') downloads.add(params!);
    if (method == 'download.save_work_metadata') metadata.add(params!);
    return _loopback.invoke(method, params ?? const {});
  }
}

final class _LaneDispatcher implements CapabilityDispatcher {
  final requests = <OpenMediaRequest>[];
  final downloads = <DownloadMediaRequest>[];

  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async {
    if (request is DownloadMediaRequest) {
      downloads.add(request);
    } else {
      requests.add(request as OpenMediaRequest);
    }
    return const CapabilityResult.ok(handledByModuleId: 'rossi');
  }
}

// The detail preview can keep animating while network images are pending.
Future<void> _pumpTransition(WidgetTester tester) async {
  await tester.pump();
  for (var i = 0; i < 6; i++) {
    await tester.pump(const Duration(milliseconds: 150));
  }
}

void main() {
  for (final embedded in [true, false]) {
    testWidgets(
      embedded ? '点详情图片移交中央阅读器泳道，保留 Ptilo 详情' : '独立 Ptilo 点详情图片仍原地复用 Rossi 阅读器',
      (tester) async {
        await tester.binding.setSurfaceSize(const Size(550, 900));
        addTearDown(() => tester.binding.setSurfaceSize(null));
        final provider = _ReaderProvider();
        final dispatcher = _LaneDispatcher();
        final transport = _DownloadTransport();
        final shell = VenireShellController(
          modules: [provider],
          activeModuleId: embedded ? 'rossi' : 'ptilo',
          statusOf: (_) => ModuleStatus.ready,
          switchToModule: (_) async {},
          themeMode: ThemeMode.light,
          preset: VenirePalettePreset.ptiloSage,
          setThemeMode: (_) {},
          setPreset: (_) {},
        );
        addTearDown(shell.dispose);
        final navigator = GlobalKey<NavigatorState>();
        await tester.pumpWidget(
          VenireShellScope(
            controller: shell,
            child: TranslationProvider(
              child: MaterialApp(
                navigatorKey: navigator,
                home: PtiloInteractiveWorkspace(
                  dispatcher: dispatcher,
                  client: PtiloCoreClient(transport: transport),
                  embedded: embedded,
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // The configured home tab can differ from the feed used by this test.
        tester
            .widget<PtiloNavigationShell>(find.byType(PtiloNavigationShell))
            .onTabSelect(PtiloTab.discover);
        await tester.pumpAndSettle();

        // Open the fixture through the same callback as the feed cards,
        // then tap the real detail preview on the second page.
        tester
            .widget<PtiloDiscoverView>(find.byType(PtiloDiscoverView))
            .onOpenDetail(_art, page: 1);
        await _pumpTransition(tester);
        final detail = find.byType(PtiloIllustInspectorPane);
        final preview = find.descendant(
          of: detail,
          matching: find.byKey(const ValueKey('ptilo_detail_image_1')),
        );
        final download = find.descendant(
          of: detail,
          matching: find.byTooltip(t.ptilo.download_original),
        );
        if (download.hitTestable().evaluate().isEmpty) {
          await tester.ensureVisible(download.first);
        }
        await _pumpTransition(tester);
        // Do not touch the real download folder from a fake-async widget test.
        await IOOverrides.runZoned(
          () => tester.tap(download.hitTestable().first),
          createDirectory: (_) => _DownloadDirectory(),
        );
        await _pumpTransition(tester);
        // Pixiv downloads use Ptilo's own queue and shared work metadata.
        expect(transport.downloads.single['illustId'], 9001);
        expect(transport.downloads.single['size'], 'original');
        final metadata = transport.metadata.single;
        expect(metadata['source'], 'pixiv');
        expect(metadata['workId'], '9001');
        expect((metadata['metadata'] as Map)['pageUrls'], _pages);
        expect(dispatcher.downloads, isEmpty);
        expect(dispatcher.requests, isEmpty);
        expect(provider.receivedRequest, isNull);
        expect(navigator.currentState!.canPop(), isFalse);
        // Scrolling to the download button collapses the canvas into the top
        // thumbnail dock; restore the full stage before tapping the page.
        final restore = find.descendant(
          of: find.byKey(const ValueKey('ptilo_detail_top_thumbnail_dock')),
          matching: find.byType(FilledButton),
        );
        if (restore.hitTestable().evaluate().isNotEmpty) {
          await tester.tap(restore.hitTestable().first);
          await _pumpTransition(tester);
        }
        await tester.ensureVisible(preview);
        await _pumpTransition(tester);
        expect(preview, findsOneWidget);
        // CarouselView overlays its own ink layer and routes taps via onTap.
        await tester.tapAt(tester.getCenter(preview));
        await _pumpTransition(tester);

        final OpenMediaRequest request;
        if (embedded) {
          expect(dispatcher.requests, hasLength(1));
          request = dispatcher.requests.single;
          expect(provider.receivedRequest, isNull);
          expect(find.byType(VenireImageReaderHost), findsNothing);
          expect(navigator.currentState!.canPop(), isFalse);
          expect(detail, findsOneWidget);
          expect(preview, findsOneWidget);
        } else {
          expect(dispatcher.requests, isEmpty);
          expect(find.byType(VenireImageReaderHost), findsOneWidget);
          expect(navigator.currentState!.canPop(), isTrue);
          request = provider.receivedRequest!;
          navigator.currentState!.pop();
          await _pumpTransition(tester);
          expect(detail, findsOneWidget);
        }
        await tester.tap(
          find
              .byKey(const ValueKey('ptilo_detail_more_menu'))
              .hitTestable()
              .first,
        );
        await _pumpTransition(tester);
        await tester.tap(
          find.text(
            t
                .ptilo
                .hand_off_to_the_rossi_reader_for_lossless_full_screen_viewing,
          ),
        );
        await _pumpTransition(tester);
        if (embedded) {
          expect(dispatcher.requests, hasLength(2));
          expect(dispatcher.requests.last.initialPage, 1);
          expect(navigator.currentState!.canPop(), isFalse);
        } else {
          expect(dispatcher.requests, isEmpty);
          expect(navigator.currentState!.canPop(), isTrue);
          expect(provider.receivedRequest!.initialPage, 1);
          navigator.currentState!.pop();
          await _pumpTransition(tester);
        }
        if (embedded) {
          final controller = tester
              .widget<PtiloIllustInspectorPane>(detail)
              .controller;
          final bubble = controller.bubbles.openSpecialPanel(
            SpecialPanelKind.quickReview,
          );
          controller.openBubbleDetail(bubble.workspaceId, _art, page: 1);
          await _pumpTransition(tester);
          await tester.ensureVisible(preview);
          await _pumpTransition(tester);
          await tester.tapAt(tester.getCenter(preview));
          await _pumpTransition(tester);
          expect(dispatcher.requests, hasLength(3));
          expect(dispatcher.requests.last.initialPage, 1);
          expect(
            controller.bubbles.activeWorkspace?.activeLocalDetailId,
            _art.id,
          );
        }
        expect(request.uri, 'ptilo://illust/9001');
        expect(request.pageUrls, _pages);
        expect(request.initialPage, 1);
        expect(request.sessionDelegate?.persistInHostHistory, isFalse);
        expect(tester.takeException(), isNull);
      },
    );
  }
}
