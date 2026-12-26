import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

const _outDir =
    '/Users/glow/.gemini/antigravity-cli/brain/7aab77ac-c507-4152-b1bb-405dac8fa625/scratch';

class _VisualSearchTransport implements PtiloCoreTransport {
  @override
  String get transportName => 'visual-verify';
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
    if (method == 'search.illustrations') {
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: {
          'items': [
            for (var i = 1; i <= 30; i++)
              {
                'id': '${90000 + i}',
                'title': 'Illustration #$i',
                'artistId': '${100 + (i % 5)}',
                'artistName': 'Artist ${i % 5}',
                'width': 1000,
                'height': i.isEven ? 1400 : 1200,
                'pageCount': i % 4 == 0 ? 3 : 1,
                'bookmarkCount': 500 + i * 30,
                'tags': ['乳首ズリ', 'illustration'],
              },
          ],
          'nextCursor': null,
        },
      );
    }
    return PtiloBridgeResponse(id: method, ok: true, result: const {});
  }
}

Future<void> _capture(
  WidgetTester tester,
  GlobalKey key,
  String name,
) async {
  await tester.pumpAndSettle();
  await tester.runAsync(() async {
    final boundary =
        key.currentContext!.findRenderObject() as RenderRepaintBoundary;
    final image = await boundary.toImage(pixelRatio: 2.0);
    final data = await image.toByteData(format: ui.ImageByteFormat.png);
    final file = File('$_outDir/$name');
    await file.parent.create(recursive: true);
    await file.writeAsBytes(data!.buffer.asUint8List());
  });
}

void main() {
  testWidgets('capture search scheme A + dynamic island + fullscreen handle', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
    });

    final boundaryKey = GlobalKey();
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: _VisualSearchTransport()),
    );
    addTearDown(c.dispose);
    c.searchSort = 'popular_preview';
    c.setSearchQuery('乳首ズリ', triggerExternal: false);
    await c.executeRemoteSearch(refresh: true, mode: 0);

    c.bubbles.openOrFocus(
      const WorkspaceBubbleItem(
        workspaceId: 'search:nipple',
        displayTitle: '乳首',
        kind: WorkspaceBubbleKind.specialPanel,
        specialPanelKind: SpecialPanelKind.search,
      ),
    );
    c.bubbles.openArtist(
      artistId: '42',
      artistName: '桃子画师',
      initialWindowMode: WorkspaceWindowMode.floating,
    );
    c.bubbles.selectWorkspace('search:nipple', collapseBar: true);
    c.bubbles.setWindowMode(WorkspaceWindowMode.floating);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            palette: VenirePalettePreset.ptiloSage,
          ),
          locale: const Locale('zh', 'CN'),
          supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: RepaintBoundary(
            key: boundaryKey,
            child: Scaffold(
              body: ListenableBuilder(
                listenable: Listenable.merge([c, c.bubbles]),
                builder: (context, _) => WorkspaceFloatingStage(
                  controller: c.bubbles,
                  isPhone: true,
                  child: PtiloSearchView(
                    controller: c,
                    isFloatingWindow:
                        c.bubbles.windowMode == WorkspaceWindowMode.floating,
                    onOpenDetail: (_) {},
                    onHandoffWorks: (_) {},
                    onMinimizeBubble: c.bubbles.collapseToFeed,
                    onCloseBubble: () => c.bubbles.dismissWorkspace('search:nipple'),
                    onToggleFloating: c.bubbles.toggleFloatingMode,
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 1. Floating search + compact Dynamic Island
    await _capture(tester, boundaryKey, '01_floating_search_compact_island.png');

    // 2. Tap Dynamic Island to expand
    await tester.tap(find.byKey(const ValueKey('workspace_island_compact')));
    await tester.pump(const Duration(milliseconds: 350));
    await _capture(tester, boundaryKey, '02_floating_search_expanded_island.png');

    // 3. Switch to fullscreen mode showing Yoin pill bar
    c.bubbles.setWindowMode(WorkspaceWindowMode.fullscreen);
    await _capture(tester, boundaryKey, '03_fullscreen_yoin_pill_handle.png');

    expect(tester.takeException(), isNull);
  });
}
