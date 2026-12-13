import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_ugoira_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

Future<(Uint8List pngBytes, Uint8List rgbaBytes)> _captureBoundary(
  BuildContext context,
) async {
  final boundary = context.findRenderObject()! as RenderRepaintBoundary;
  final image = await boundary.toImage(pixelRatio: 1.0);
  try {
    final pngData = await image.toByteData(format: ui.ImageByteFormat.png);
    final rgbaData = await image.toByteData(format: ui.ImageByteFormat.rawRgba);
    return (pngData!.buffer.asUint8List(), rgbaData!.buffer.asUint8List());
  } finally {
    image.dispose();
  }
}

int _countDifferingPixels(Uint8List a, Uint8List b) {
  final len = a.length < b.length ? a.length : b.length;
  var diff = 0;
  for (var i = 0; i + 3 < len; i += 4) {
    if (a[i] != b[i] ||
        a[i + 1] != b[i + 1] ||
        a[i + 2] != b[i + 2] ||
        a[i + 3] != b[i + 3]) {
      diff++;
    }
  }
  return diff;
}

class _Transport implements PtiloCoreTransport {
  _Transport(this.path);
  final String path;
  final requests = <int>[];
  final writes = <Map<String, Object?>>[];

  @override
  String get transportName => 'rust-frb-test';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'settings.set') writes.add(params);
    if (method == 'illustration.ugoira_resolve_gif') {
      requests.add(params['illustId'] as int);
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'data': {'gifPath': path},
        },
      );
    }
    return const PtiloBridgeResponse(id: '1', ok: true, result: {});
  }
}

void main() {
  testWidgets('Position selector persists both choices', (tester) async {
    final transport = _Transport('');
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 360,
              child: PtiloUgoiraSettings(store: store),
            ),
          ),
        ),
      ),
    );
    expect(ptiloUgoiraOverlay(store), isFalse);
    for (final inside in [true, false]) {
      await tester.tap(find.byKey(ValueKey('detail_ugoira_overlay_$inside')));
      await tester.pump();
      await store.flushSettingsWrites();
      expect(ptiloUgoiraOverlay(store), inside);
      expect(transport.writes.last['key'], ptiloUgoiraOverlayKey);
      expect(transport.writes.last['value'].toString(), inside.toString());
    }
  });

  final realGif = File('/tmp/ugoira_85761382/ugoira_85761382.gif');
  for (final real in [false, true]) {
    testWidgets(
      real
          ? 'Inspector animates Pixiv 85761382'
          : 'Phone inspector animates a two-frame GIF',
      (tester) async {
        tester.view.devicePixelRatio = 1.0;
        tester.view.physicalSize = real
            ? const Size(1100, 720)
            : const Size(360, 800);
        addTearDown(tester.view.reset);
        addTearDown(() => PtiloUgoiraGifCoordinator.instance.resetForTest());

        var file = realGif;
        if (!real) {
          final dir = Directory.systemTemp.createTempSync('ptilo-detail-');
          addTearDown(() => dir.deleteSync(recursive: true));
          file = File('${dir.path}/two.gif')
            ..writeAsBytesSync(
              base64Decode(
                'R0lGODlhAgACAPAAAP8AAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAAgACAAACAoRRACH5BAAKAAAALAAAAAACAAIAgAAA/wAAAAIChFEAOw==',
              ),
            );
        }
        final transport = _Transport(file.path);
        final controller = PtiloWorkspaceController(
          client: PtiloCoreClient(transport: transport),
        );
        int? openedPage;
        final store = PtiloSettingsStore(client: controller.client);
        addTearDown(store.dispose);
        addTearDown(controller.dispose);

        const artwork = PtiloArtworkItem(
          id: '85761382',
          title: 'Killer Queen’s atomic sneeze',
          translatedTitle: 'Killer Queen’s atomic sneeze',
          artistId: '',
          artistName: 'MiserDirt',
          translatedArtistName: 'MiserDirt',
          width: 480,
          height: 335,
          pageCount: 1,
          bookmarkCount: 14820,
          tags: ['JOJO', '吉良吉影', 'キラークイーン', 'うごイラ'],
          topColor: Color(0xFF4A3D5C),
          bottomColor: Color(0xFF1E1826),
          artistStatus: ArtistStatusSnapshot(
            state: ArtistRelationshipState.followed,
            isFollowed: true,
          ),
          mediaType: PtiloMediaLens.ugoira,
          createDate: '2020-11-19',
        );

        final rootBoundaryKey = GlobalKey();

        await tester.pumpWidget(
          TranslationProvider(
            child: RepaintBoundary(
              key: rootBoundaryKey,
              child: MaterialApp(
                theme: ThemeData(
                  useMaterial3: true,
                  colorSchemeSeed: const Color(0xFF6750A4),
                  brightness: Brightness.dark,
                ),
                home: Scaffold(
                  body: PtiloIllustInspectorPane(
                    settingsStore: store,
                    artwork: artwork,
                    controller: controller,
                    presentationStyle:
                        PtiloDetailPresentationStyle.floatingCenter,
                    sidebarSide: PtiloDetailSidebarSide.right,
                    sidebarPinned: true,
                    isPhone: !real,
                    onChangeStyle: (_, _) {},
                    onTogglePinned: () {},
                    onClose: () {},
                    onOpenArtwork: (_) {},
                    onOpenArtist: () {},
                    onOpenTagSearch: (_) {},
                    onOpenReader: (page) => openedPage = page,
                  ),
                ),
              ),
            ),
          ),
        );

        final capturedFrames = <(Uint8List, Uint8List)>[];

        Future<void> waitForCodec(int ms) => tester.runAsync(
          () => Future<void>.delayed(Duration(milliseconds: ms)),
        );
        Future<(Uint8List, Uint8List)> capture(BuildContext context) async =>
            (await tester.runAsync(() => _captureBoundary(context)))!;

        // Wait for the first frame from the real Flutter codec.
        for (var i = 0; i < 60; i++) {
          await waitForCodec(50);
          await tester.pump(const Duration(milliseconds: 50));
          if (find
              .byKey(const ValueKey('ptilo_detail_ugoira_frame_canvas'))
              .evaluate()
              .isNotEmpty) {
            break;
          }
        }

        expect(
          find.byKey(const ValueKey('ptilo_detail_ugoira_frame_canvas')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_detail_ugoira_controls')),
          findsOneWidget,
        );
        final counterWidget = tester.widget<Text>(
          find.byKey(const ValueKey('ptilo_detail_ugoira_frame_counter')),
        );
        expect(counterWidget.data, endsWith(real ? '/106' : '/2'));
        expect(transport.requests, [85761382]);
        final image = find.byKey(
          const ValueKey('ptilo_detail_ugoira_frame_canvas'),
        );
        final controls = find.byKey(
          const ValueKey('ptilo_detail_ugoira_controls'),
        );
        expect(
          tester.getRect(controls).top,
          greaterThanOrEqualTo(tester.getRect(image).bottom),
        );
        final canvas = tester.element(
          find.byKey(const ValueKey('ptilo_detail_ugoira_canvas_boundary')),
        );

        // Capture multiple frames across time to verify real animation.
        for (var step = 0; step < 6; step++) {
          await waitForCodec(140);
          await tester.pump(const Duration(milliseconds: 140));
          capturedFrames.add(await capture(canvas));
        }

        // Tap pause button and verify playback pauses on exact current frame.
        await tester.tap(
          find.byKey(const ValueKey('ptilo_detail_ugoira_play_pause')),
        );
        await tester.pump(const Duration(milliseconds: 50));
        final pausedCounter = tester
            .widget<Text>(
              find.byKey(const ValueKey('ptilo_detail_ugoira_frame_counter')),
            )
            .data;
        await waitForCodec(240);
        await tester.pump(const Duration(milliseconds: 240));
        final afterWaitCounter = tester
            .widget<Text>(
              find.byKey(const ValueKey('ptilo_detail_ugoira_frame_counter')),
            )
            .data;
        expect(afterWaitCounter, pausedCounter);
        await tester.tap(
          find.byKey(const ValueKey('ptilo_detail_ugoira_speed_btn')),
        );
        await tester.pump();
        for (final inside in [true, false]) {
          await store.setValue(ptiloUgoiraOverlayKey, inside);
          await tester.pump();
          expect(
            tester.getRect(controls).overlaps(tester.getRect(image)),
            inside,
          );
          expect(find.text(pausedCounter!), findsOneWidget);
          expect(find.text('1.5×'), findsOneWidget);
          expect(transport.requests, [85761382]);
          if (real) {
            final shot = await capture(rootBoundaryKey.currentContext!);
            final position = inside ? 'inside' : 'below';
            File('/tmp/ugoira_85761382/ptilo_progress_$position.png')
                .writeAsBytesSync(shot.$1);
          }
        }

        if (real) {
          final shot = await capture(rootBoundaryKey.currentContext!);
          File('/tmp/ugoira_85761382/ptilo_detail_ugoira_85761382.png')
              .writeAsBytesSync(shot.$1);
        }
        expect(openedPage, isNull);
        await tester.tap(
          find.byKey(const ValueKey('ptilo_detail_ugoira_frame_canvas')),
        );
        expect(openedPage, 0);

        await store.flushSettingsWrites();
        var maxPixelDiff = 0;
        for (var i = 1; i < capturedFrames.length; i++) {
          final diff = _countDifferingPixels(
            capturedFrames.first.$2,
            capturedFrames[i].$2,
          );
          if (diff > maxPixelDiff) maxPixelDiff = diff;
        }
        expect(
          maxPixelDiff,
          greaterThan(100),
          reason: 'Only pixels in the preview canvas should count',
        );
        await tester.pumpWidget(const SizedBox.shrink());
      },
      skip: real && !realGif.existsSync(),
    );
  }
}
