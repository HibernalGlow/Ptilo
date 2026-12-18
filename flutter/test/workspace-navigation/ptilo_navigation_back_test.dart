import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';

final _r18Entry = find.byKey(const ValueKey('ptilo_recommend_r18_toggle'));
final _r18Page = find.byKey(const ValueKey('ptilo_r18_page'));
final _exitDialog = find.byKey(const ValueKey('ptilo_confirm_exit_dialog'));

PtiloNavigationShell _shell(WidgetTester tester) =>
    tester.widget<PtiloNavigationShell>(find.byType(PtiloNavigationShell));

Future<void> _back(WidgetTester tester) async {
  await tester.binding.handlePopRoute();
  await tester.pumpAndSettle();
}

Future<void> _start(
  WidgetTester tester,
  _NavigationTransport transport, {
  double width = 400,
  bool embedded = false,
  bool enableTicker = true,
  bool? confirmExit,
  VoidCallback? onSystemPop,
}) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = Size(width, 850);
  addTearDown(tester.view.resetDevicePixelRatio);
  addTearDown(tester.view.resetPhysicalSize);
  final messenger = tester.binding.defaultBinaryMessenger;
  messenger.setMockMethodCallHandler(SystemChannels.platform, (call) async {
    if (call.method == 'SystemNavigator.pop') onSystemPop?.call();
    return null;
  });
  addTearDown(
    () => messenger.setMockMethodCallHandler(SystemChannels.platform, null),
  );
  const secureStorage = MethodChannel(
    'plugins.it_nomads.com/flutter_secure_storage',
  );
  messenger.setMockMethodCallHandler(secureStorage, (_) async => null);
  addTearDown(() => messenger.setMockMethodCallHandler(secureStorage, null));
  final client = PtiloCoreClient(transport: transport);
  final settings = PtiloSettingsStore(client: client);
  addTearDown(settings.dispose);
  if (confirmExit != null) {
    await settings.setValue('navigation.confirmExitEnabled', confirmExit);
  }
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        home: TickerMode(
          enabled: enableTicker,
          child: PtiloInteractiveWorkspace(
            dispatcher: _NoopDispatcher(),
            client: client,
            settingsStore: settings,
            embedded: embedded,
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  for (final width in [400.0, 1280.0]) {
    testWidgets(
      'R-18 opens its own channel and returns to Recommend at $width',
      (tester) async {
        var exitCount = 0;
        final transport = _NavigationTransport();
        await _start(
          tester,
          transport,
          width: width,
          onSystemPop: () => exitCount++,
        );
        _shell(tester).onTabSelect(PtiloTab.recommend);
        await tester.pumpAndSettle();
        transport.r18Calls.clear();
        if (_r18Entry.hitTestable().evaluate().isEmpty) {
          await tester.tap(
            find.byKey(const ValueKey('ptilo_desktop_more_menu')),
          );
          await tester.pumpAndSettle();
        }
        await tester.tap(_r18Entry.hitTestable().last);
        await tester.pumpAndSettle();
        expect(_r18Page, findsOneWidget);
        expect(_shell(tester).activeTab, PtiloTab.recommend);
        expect(transport.r18Calls, [('day_r18', null)]);
        expect(find.text('Unrelated artwork'), findsNothing);
        expect(find.text('Test channel artwork'), findsOneWidget);

        await tester.tap(find.text(t.ptilo.r18_week).hitTestable());
        await tester.pumpAndSettle();
        expect(transport.r18Calls.last, ('week_r18', null));
        await tester.tap(
          find.text(t.ptilo.load_more_illustrations).hitTestable(),
        );
        await tester.pumpAndSettle();
        expect(transport.r18Calls.last, ('week_r18', 'next-week_r18'));

        final channel = tester.element(_r18Page);
        final viewport = find
            .descendant(of: _r18Page, matching: find.byType(Scrollable))
            .first;
        final position = tester.state<ScrollableState>(viewport).position;
        expect(position.maxScrollExtent, greaterThan(0));
        final secondPageWork = find.text('Page two artwork 16');
        await tester.scrollUntilVisible(
          secondPageWork,
          320,
          scrollable: viewport,
        );
        await Scrollable.ensureVisible(
          tester.element(secondPageWork),
          alignment: .45,
        );
        await tester.pumpAndSettle();
        final offset = position.pixels;
        expect(offset, greaterThan(0));
        expect(secondPageWork.hitTestable(), findsOneWidget);
        final anchor = tester.getCenter(secondPageWork);
        final calls = List.of(transport.r18Calls);
        _shell(tester).onTabSelect(PtiloTab.discover);
        await tester.pumpAndSettle();
        expect(_r18Page, findsNothing);
        _shell(tester).onTabSelect(PtiloTab.recommend);
        await tester.pumpAndSettle();
        expect(tester.element(_r18Page), same(channel));
        expect(
          tester.state<ScrollableState>(viewport).position,
          same(position),
        );
        expect(position.pixels, closeTo(offset, .01));
        expect(secondPageWork.hitTestable(), findsOneWidget);
        expect(tester.getCenter(secondPageWork).dy, closeTo(anchor.dy, .01));
        expect(transport.r18Calls, calls);

        await _back(tester);
        expect(_r18Page, findsNothing);
        if (_r18Entry.hitTestable().evaluate().isEmpty) {
          await tester.tap(
            find.byKey(const ValueKey('ptilo_desktop_more_menu')),
          );
          await tester.pumpAndSettle();
        }
        expect(_r18Entry, findsOneWidget);
        expect(_shell(tester).activeTab, PtiloTab.recommend);
        expect(_exitDialog, findsNothing);
        expect(exitCount, 0);
        await tester.tap(_r18Entry.hitTestable().last);
        await tester.pumpAndSettle();
        final reopened = tester.state<ScrollableState>(viewport).position;
        reopened.jumpTo(reopened.minScrollExtent);
        await tester.pumpAndSettle();
        await tester.tap(find.byKey(const ValueKey('ptilo_r18_back')));
        await tester.pumpAndSettle();
        if (_r18Entry.hitTestable().evaluate().isEmpty) {
          await tester.tap(
            find.byKey(const ValueKey('ptilo_desktop_more_menu')),
          );
          await tester.pumpAndSettle();
        }
        expect(_r18Entry, findsOneWidget);
        expect(exitCount, 0);
      },
    );
  }

  testWidgets('Library R-18 returns to the previous collection', (
    tester,
  ) async {
    await _start(tester, _NavigationTransport(), width: 1280);
    _shell(tester).onTabSelect(PtiloTab.library);
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('ptilo_library_section_select')),
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('ptilo_library_r18_chip')).last,
    );
    await tester.pumpAndSettle();
    final hiddenGate = find.byKey(const ValueKey('ptilo_r18_hidden_gate'));
    expect(hiddenGate, findsOneWidget);
    await _back(tester);
    expect(hiddenGate, findsNothing);
    expect(_shell(tester).activeTab, PtiloTab.library);
    expect(_exitDialog, findsNothing);
  });

  testWidgets('system back pops Settings detail, then restores Recommend', (
    tester,
  ) async {
    var exitCount = 0;
    await _start(
      tester,
      _NavigationTransport(),
      width: 560,
      onSystemPop: () => exitCount++,
    );
    _shell(tester).onTabSelect(PtiloTab.recommend);
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip(t.ptilo.settings).hitTestable().first);
    await tester.pumpAndSettle();
    expect(_shell(tester).activeTab, PtiloTab.settings);
    final navigation = find.byKey(const ValueKey('bento_tile_navigation'));
    await tester.ensureVisible(navigation);
    await tester.tap(navigation);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('settings_compact_detail_navigation')),
      findsOneWidget,
    );
    final setting = find.text(t.ptilo.confirm_exit_setting);
    await tester.ensureVisible(setting);
    await tester.pumpAndSettle();
    await tester.tap(setting);
    await tester.pumpAndSettle();
    await _back(tester);
    expect(find.byKey(const ValueKey('settings_compact_home')), findsOneWidget);
    expect(_exitDialog, findsNothing);
    await _back(tester);
    expect(_shell(tester).activeTab, PtiloTab.recommend);
    expect(_exitDialog, findsNothing);
    await _back(tester);
    expect(_exitDialog, findsNothing);
    expect(exitCount, 1);
  });

  testWidgets('root confirmation defaults on; cancel stays and confirm exits', (
    tester,
  ) async {
    var exitCount = 0;
    await _start(
      tester,
      _NavigationTransport(),
      onSystemPop: () => exitCount++,
    );
    await _back(tester);
    expect(_exitDialog, findsOneWidget);
    expect(exitCount, 0);
    await tester.tap(
      find.descendant(of: _exitDialog, matching: find.text(t.ptilo.cancel)),
    );
    await tester.pumpAndSettle();
    expect(_exitDialog, findsNothing);
    expect(exitCount, 0);
    await _back(tester);
    await tester.tap(find.byKey(const ValueKey('ptilo_confirm_exit_action')));
    await tester.pumpAndSettle();
    expect(exitCount, 1);
  });

  for (final (label, embedded, enableTicker, confirmExit) in [
    ('setting off', false, true, false),
    ('embedded', true, true, true),
    ('inactive retained module', false, false, true),
  ]) {
    testWidgets('does not intercept root back when $label', (tester) async {
      var exitCount = 0;
      await _start(
        tester,
        _NavigationTransport(),
        embedded: embedded,
        enableTicker: enableTicker,
        confirmExit: confirmExit,
        onSystemPop: () => exitCount++,
      );
      await _back(tester);
      expect(_exitDialog, findsNothing);
      expect(exitCount, 1);
    });
  }
}

final class _NavigationTransport implements PtiloCoreTransport {
  final _loopback = LoopbackPtiloTransport();
  final r18Calls = <(String, String?)>[];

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
    Map<String, Object?> params = const {},
  ]) async {
    final mode = params['mode'];
    if (method != 'ranking.feed' || mode is! String || !mode.contains('r18')) {
      return _loopback.invoke(method, params);
    }
    final cursor = params['cursor'] as String?;
    r18Calls.add((mode, cursor));
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {
        'ok': true,
        'data': {
          'items': [
            if (cursor == null) ...[
              {'id': 9000, 'title': 'Test channel artwork', 'isR18': true},
              {'id': 9001, 'title': 'Unrelated artwork', 'isR18': false},
            ] else
              for (var i = 0; i < 30; i++)
                {'id': 9100 + i, 'title': 'Page two artwork $i', 'isR18': true},
          ],
          'nextCursor': cursor == null ? 'next-$mode' : null,
        },
      },
    );
  }
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}
