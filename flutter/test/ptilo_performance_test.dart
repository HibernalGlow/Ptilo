import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_performance.dart';
import 'package:ptilo_flutter/features/settings/ptilo_performance_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  testWidgets('persists the target and scopes the Android window request', (
    tester,
  ) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);
    debugDefaultTargetPlatformOverride = TargetPlatform.android;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);
    tester.view.display.refreshRate = 120;
    addTearDown(tester.view.display.resetRefreshRate);
    final requests = <int>[];
    final messenger = tester.binding.defaultBinaryMessenger;
    addTearDown(
      () => messenger.setMockMethodCallHandler(
        PtiloPerformanceHost.channel,
        null,
      ),
    );
    messenger.setMockMethodCallHandler(PtiloPerformanceHost.channel, (
      call,
    ) async {
      if (call.method == 'getDisplayState') return null;
      expect(call.method, 'requestHz');
      requests.add(call.arguments as int);
      return null;
    });

    Widget app({required bool active, bool ownsWindow = true}) => MaterialApp(
      home: Scaffold(
        body: TickerMode(
          enabled: active,
          child: PtiloPerformanceHost(
            ownsWindow: ownsWindow,
            store: store,
            child: VenireExpressiveThemeBridge(
              child: PtiloPerformanceSettings(store: store),
            ),
          ),
        ),
      ),
    );
    await tester.pumpWidget(app(active: true));
    expect(requests, [120]);

    await tester.tap(find.text(t.ptilo.performance_efficient));
    await tester.pumpAndSettle();
    expect(requests, [120, 60]);
    expect(await client.getSetting(PtiloPerformanceProfile.settingKey), '60');
    final reopened = PtiloSettingsStore(client: client);
    addTearDown(reopened.dispose);
    await reopened.hydrate();
    expect(
      PtiloPerformanceProfile.read(reopened),
      PtiloPerformanceProfile.efficient,
    );

    await tester.pumpWidget(app(active: false));
    expect(requests, [120, 60, 0]);
    await tester.pumpWidget(app(active: true, ownsWindow: false));
    expect(requests, [120, 60, 0]);
    await tester.pumpWidget(app(active: true));
    expect(requests, [120, 60, 0, 60]);
    await tester.pumpWidget(const SizedBox());
    expect(requests, [120, 60, 0, 60, 0]);
  });

  testWidgets('60 Hz at launch and screen changes do not save a preference', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);
    const key = PtiloPerformanceProfile.settingKey;
    tester.view.display.refreshRate = 60;
    addTearDown(tester.view.display.resetRefreshRate);
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloPerformanceHost(
            store: store,
            ownsWindow: true,
            child: VenireExpressiveThemeBridge(
              child: PtiloPerformanceSettings(store: store),
            ),
          ),
        ),
      ),
    );
    final autoSaver = find.text(t.ptilo.performance_auto_saver);
    expect(autoSaver, findsOneWidget);
    final segmented = find.byKey(const ValueKey('ptilo_performance_profile'));
    final group = tester.widget<ConnectedButtonGroup>(segmented);
    expect(
      [for (final (i, item) in group.items.indexed) if (item.selected) i],
      [PtiloPerformanceProfile.values.indexOf(PtiloPerformanceProfile.smooth)],
    );

    for (final (hz, automatic) in [
      (120.0, false),
      (59.94, true),
      (120.0, false),
      (60.0, true),
      (0.0, false),
      (60.0, true),
      (double.nan, false),
    ]) {
      tester.view.display.refreshRate = hz;
      await tester.pump();
      expect(autoSaver, automatic ? findsOneWidget : findsNothing);
    }
    expect(await client.getSetting(key), isNull);
  });

  testWidgets(
    'Android display and Battery Saver events change only the effective mode',
    (tester) async {
      debugDefaultTargetPlatformOverride = TargetPlatform.android;
      addTearDown(() => debugDefaultTargetPlatformOverride = null);
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      final messenger = tester.binding.defaultBinaryMessenger;
      addTearDown(() {
        messenger.setMockMethodCallHandler(PtiloPerformanceHost.channel, null);
        messenger.setMockStreamHandler(
          PtiloPerformanceHost.displayEvents,
          null,
        );
      });
      final requests = <int>[];
      final initial = {'refreshRate': 120.0, 'powerSaver': true};
      messenger.setMockMethodCallHandler(PtiloPerformanceHost.channel, (
        call,
      ) async {
        switch (call.method) {
          case 'getDisplayState':
            return initial;
          case 'requestHz':
            requests.add(call.arguments as int);
            return null;
          default:
            fail('Unexpected platform method ${call.method}');
        }
      });
      late MockStreamHandlerEventSink sink;
      var cancelled = false;
      messenger.setMockStreamHandler(
        PtiloPerformanceHost.displayEvents,
        MockStreamHandler.inline(
          onListen: (_, events) {
            sink = events;
          },
          onCancel: (_) {
            cancelled = true;
          },
        ),
      );

      bool? efficient;
      await tester.pumpWidget(
        MaterialApp(
          home: PtiloPerformanceHost(
            store: store,
            ownsWindow: true,
            child: Builder(
              builder: (context) {
                efficient = PtiloPerformanceHost.efficientOf(context);
                return const SizedBox();
              },
            ),
          ),
        ),
      );
      await tester.pump();
      expect(efficient, isTrue);

      Future<void> report(double hz, {required bool powerSaver}) async {
        sink.success({'refreshRate': hz, 'powerSaver': powerSaver});
        await tester.idle();
        await tester.pump();
      }

      await report(60, powerSaver: false);
      expect(efficient, isTrue);
      await report(120, powerSaver: false);
      expect(efficient, isFalse);
      await report(120, powerSaver: true);
      expect(efficient, isTrue);
      await report(120, powerSaver: false);
      expect(efficient, isFalse);
      // Never ask Android to lock to 60 just because a system cap was detected.
      expect(requests, [120]);
      const key = PtiloPerformanceProfile.settingKey;
      expect(await client.getSetting(key), isNull);

      expect(await store.setValues({key: 60}), isTrue);
      await report(60, powerSaver: true);
      await report(120, powerSaver: false);
      expect(efficient, isTrue);
      expect(await client.getSetting(key), '60');
      expect(requests, [120, 60]);
      await tester.pumpWidget(const SizedBox());
      expect(requests, [120, 60, 0]);
      expect(cancelled, isTrue);
    },
  );

  testWidgets('saver bounds both dimensions only for opted-in thumbnails', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(store.dispose);
    tester.view.devicePixelRatio = 3;
    tester.view.physicalSize = const Size(1200, 1800);
    tester.view.display.refreshRate = 120;
    addTearDown(tester.view.display.resetRefreshRate);
    addTearDown(tester.view.reset);
    const thumbnail = ValueKey('thumbnail');
    const detail = ValueKey('detail');
    await tester.pumpWidget(
      MaterialApp(
        home: PtiloPerformanceHost(
          store: store,
          ownsWindow: false,
          child: const Column(
            children: [
              SizedBox(
                width: 320,
                height: 160,
                child: PtiloAsyncImage(
                  key: thumbnail,
                  url: 'https://example.invalid/thumbnail.jpg',
                  client: null,
                  isThumbnail: true,
                ),
              ),
              SizedBox(
                width: 320,
                height: 160,
                child: PtiloAsyncImage(
                  key: detail,
                  url: 'https://example.invalid/detail.jpg',
                  client: null,
                  decodeLogicalWidth: 360,
                ),
              ),
            ],
          ),
        ),
      ),
    );
    ResizeImage provider(Key key) =>
        tester
                .widget<Image>(
                  find.descendant(
                    of: find.byKey(key),
                    matching: find.byType(Image),
                  ),
                )
                .image
            as ResizeImage;
    expect(provider(thumbnail).width, 960);
    expect(provider(thumbnail).height, isNull);
    expect(provider(detail).width, 1080);

    tester.view.display.refreshRate = 60;
    await tester.pump();
    expect(provider(thumbnail).width, 480);
    expect(provider(thumbnail).height, 768);
    expect(provider(thumbnail).policy, ResizeImagePolicy.fit);
    expect(provider(detail).width, 1080);
    expect(provider(detail).height, isNull);
    tester.view.display.refreshRate = 120;
    await tester.pump();
    expect(provider(thumbnail).width, 960);
    expect(provider(detail).width, 1080);
  });
}
