import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

typedef Row = Map<String, Object?>;

class _Mirror implements PtiloCoreTransport {
  final calls = <(String, Row)>[];
  final scan = Completer<void>();
  bool failed = false;
  bool scanning = false;

  @override
  bool get isConnected => true;
  @override
  String get transportName => 'rust-frb-test-mirror';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Row params = const {},
  ]) async {
    calls.add((method, params));
    final filter = params['filter'] as Map? ?? params;
    final private =
        filter['shelfKey'] == 'illust_private' ||
        params['restrict'] == 'private';
    final total = private ? 1 : 121;
    Row data = {};
    switch (method) {
      case 'mirror.sync':
        scanning = true;
        await scan.future;
        scanning = false;
        data = {
          'shelves': [
            {'action': failed ? 'error' : 'full_sweep'},
          ],
        };
      case 'mirror.state':
        data = {
          'status': scanning
              ? 'SYNCING'
              : failed
              ? 'ERROR'
              : 'READY',
          'syncMode': 'full',
          'scannedCount': 60,
          'firstCompletedAt': 1000,
          'lastSyncedAt': 2000,
          'totalCount': total,
        };
      case 'mirror.query':
        final offset = params['offset'] as int;
        final limit = params['limit'] as int;
        final search = filter['keyword'] == 'tail';
        data = {
          'totalCount': search ? 1 : total,
          'items': [
            for (final i in List.generate(
              total,
              (i) => i,
            ).where((i) => !search || i == 120).skip(offset).take(limit))
              <String, Object?>{
                'targetId': private ? 888 : 1000 + i,
                'title': i == 120 ? 'tail' : 'row $i',
                'width': 900,
                'height': 1200,
              },
          ],
        };
      case 'bookmark.list':
        data = {
          'items': [
            for (int i = 0; i < 30; i++)
              <String, Object?>{
                'id': 2000 + i,
                'title': 'online',
                'width': 900,
                'height': 1200,
              },
          ],
        };
    }
    return PtiloBridgeResponse(
      id: 'm',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}

void main() {
  final s = siteStringsForLanguage('en');
  Finder key(String name) => find.byKey(ValueKey('ptilo_mirror_$name'));
  Future<PtiloWorkspaceController> open(
    WidgetTester t,
    _Mirror transport,
    double width,
  ) async {
    await t.binding.setSurfaceSize(Size(width, 890));
    addTearDown(() => t.binding.setSurfaceSize(null));
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    c.accounts = const [
      PtiloAccountSummary(
        userId: 5,
        userName: 'Test',
        userAccount: 'demo',
        isActive: true,
      ),
    ];
    addTearDown(c.dispose);
    await t.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.dark,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: VenireExpressiveThemeBridge(
          child: Scaffold(
            body: VenireResponsiveContainer(
              child: PtiloLibraryView(controller: c, onOpenDetail: (_) {}),
            ),
          ),
        ),
      ),
    );
    return c;
  }

  for (final width in [360.0, 400.0, 1280.0]) {
    testWidgets('mirror progress, public/private and online at $width', (
      t,
    ) async {
      final transport = _Mirror();
      final c = await open(t, transport, width);
      await t.pump();
      await t.pump(const Duration(milliseconds: 550));
      await t.pump();
      expect(find.text(s.mirrorFull(count: 60)), findsOneWidget);
      expect(key('progress'), findsOneWidget);
      expect(
        transport.calls.where((e) => e.$1 == 'mirror.sync').single.$2['mode'],
        'auto',
      );
      transport.scan.complete();
      await t.pumpAndSettle();
      expect(find.text(s.mirrorReady(count: 121)), findsOneWidget);
      expect(key('progress'), findsNothing);
      expect(c.bookmarkedIds, contains('1000'));
      expect(c.bookmarkedIds, isNot(contains('1120')));
      await t.tap(key('refresh'));
      await t.pumpAndSettle();
      expect(
        transport.calls.lastWhere((e) => e.$1 == 'mirror.sync').$2['mode'],
        'full',
      );
      await t.tap(key('private'));
      await t.pumpAndSettle();
      expect(find.text(s.mirrorReady(count: 1)), findsOneWidget);
      expect(c.bookmarkedIds, contains('888'));
      await t.tap(key('switch'));
      await t.pumpAndSettle();
      expect(find.text(s.mirrorOnlineCount(count: 30)), findsOneWidget);
      expect(
        transport.calls
            .lastWhere((e) => e.$1 == 'bookmark.list')
            .$2['restrict'],
        'private',
      );
      expect(t.takeException(), isNull);
    });
  }
  testWidgets('failure keeps rows and search reaches beyond first page', (
    t,
  ) async {
    final transport = _Mirror()..failed = true;
    transport.scan.complete();
    final c = await open(t, transport, 400);
    await t.pumpAndSettle();
    expect(find.text(s.mirrorFailed(count: 121)), findsOneWidget);
    expect(c.bookmarkedIds, contains('1000'));
    transport.failed = false;
    await t.tap(key('refresh'));
    await t.pumpAndSettle();
    await t.enterText(key('search'), 'tail');
    await t.pump();
    await t.pump(const Duration(milliseconds: 250));
    await t.pumpAndSettle();
    expect(c.bookmarkedIds, contains('1120'));
    expect(find.text(s.mirrorMatched(count: 1)), findsOneWidget);
  });
  testWidgets('load more advances the Rust offset', (t) async {
    final transport = _Mirror();
    transport.scan.complete();
    final c = await open(t, transport, 1280);
    await t.pumpAndSettle();
    final scroll = find
        .descendant(
          of: find.byType(CustomScrollView).first,
          matching: find.byType(Scrollable),
        )
        .first;
    await t.scrollUntilVisible(
      key('more'),
      620,
      scrollable: scroll,
      maxScrolls: 60,
    );
    await t.pumpAndSettle();
    await t.tap(key('more'));
    await t.pumpAndSettle();
    expect(c.bookmarkedIds, contains('1120'));
    expect(
      transport.calls.lastWhere((e) => e.$1 == 'mirror.query').$2['offset'],
      120,
    );
    expect(key('more'), findsNothing);
  });
}
