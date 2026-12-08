import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_direct_test_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_settings_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// 记录 Dart UI 发出的 RPC；Loopback 仅用于验证请求契约，不验证 Kotlin 落盘。
final class _RecordingPtiloTransport implements PtiloCoreTransport {
  _RecordingPtiloTransport(this._inner);

  final PtiloCoreTransport _inner;
  final List<(String method, Map<String, Object?> params)> calls = [];

  @override
  String get transportName => 'recording(${_inner.transportName})';

  @override
  bool get isConnected => _inner.isConnected;

  @override
  Future<void> connect() => _inner.connect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) {
    calls.add((method, Map<String, Object?>.from(params)));
    return _inner.invoke(method, params);
  }

  @override
  Future<void> disconnect() => _inner.disconnect();
}

const _goldenFontFamily = 'VenireGoldenCJK';
bool _fontsLoaded = false;

Future<void> _ensureGoldenFontsLoaded() async {
  if (_fontsLoaded) return;
  _fontsLoaded = true;

  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader(_goldenFontFamily);
    final bytes = await cjkFile.readAsBytes();
    loader.addFont(Future.value(ByteData.sublistView(bytes)));
    await loader.load();
  }

  final iconsFile = File(
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

ThemeData _buildParityTheme() {
  final base = VenireTheme.build(
    brightness: Brightness.light,
    preset: VenirePalettePreset.ptiloSage,
  );
  return base.copyWith(
    splashFactory: InkRipple.splashFactory,
    textTheme: base.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: base.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  testWidgets('连接方式、直连测试与网络设置 14 个配置键的 RPC 接线', (tester) async {
    tester.view.physicalSize = const Size(1200, 1600);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final recording = _RecordingPtiloTransport(LoopbackPtiloTransport());
    final client = PtiloCoreClient(transport: recording);
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      store.dispose();
      controller.dispose();
    });

    var booruOpened = false;
    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ).copyWith(splashFactory: InkRipple.splashFactory),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: Listenable.merge([controller, store]),
            builder: (context, _) => PtiloNetworkSettingsPane(
              controller: controller,
              settingsStore: store,
              onBack: () {},
              onOpenBooruSources: () => booruOpened = true,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 1. 点选 App API 打开连接方式底部抽屉并切换为 ECH 加密连接
    await tester.tap(find.byKey(const ValueKey('net_target_APP_API')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('net_mode_APP_API_ENHANCED')).hitTestable(),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const ValueKey('net_mode_APP_API_ENHANCED')));
    await tester.pumpAndSettle();
    expect(store.stringValue('network.pixivNetworkPolicy', 'AUTO'), 'ENHANCED');

    // 2. 进入 Shaft 完整直连测试页并执行测试后返回
    await tester.tap(find.byKey(const ValueKey('net_open_direct_test')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_direct_test_pane')),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const ValueKey('direct_test_start_btn')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('direct_test_back_btn')));
    await tester.pumpAndSettle();

    // 3. directConnect + imageReadTimeout + imageReadTimeoutSeconds
    await tester.tap(find.byKey(const ValueKey('net_direct_connect')));
    await tester.pumpAndSettle();
    expect(store.boolValue('network.direct_connect', false), isTrue);
    expect(store.intValue('network.imageReadTimeout', 0), 20);
    expect(store.intValue('network.imageReadTimeoutSeconds', 0), 20);

    // 4. useSecureDns
    await tester.tap(find.byKey(const ValueKey('net_secure_dns')));
    await tester.pumpAndSettle();
    expect(store.boolValue('network.secure_dns', true), isFalse);

    // 5. imageLoadRetryOnStall & allowInsecureNoSniImageTls
    await tester.ensureVisible(
      find.byKey(const ValueKey('net_image_retry_on_stall')),
    );
    await tester.tap(find.byKey(const ValueKey('net_image_retry_on_stall')));
    await tester.ensureVisible(
      find.byKey(const ValueKey('net_allow_insecure_no_sni')),
    );
    await tester.tap(find.byKey(const ValueKey('net_allow_insecure_no_sni')));
    await tester.pumpAndSettle();
    expect(store.boolValue('network.imageLoadRetryOnStall', false), isTrue);
    expect(
      store.boolValue('network.allowInsecureNoSniImageTls', false),
      isTrue,
    );

    // 6. imageHostMode = CUSTOM + customImageHost
    await tester.ensureVisible(find.byKey(const ValueKey('net_host_CUSTOM')));
    await tester.tap(find.byKey(const ValueKey('net_host_CUSTOM')));
    await tester.pumpAndSettle();
    expect(store.stringValue('network.image_host_mode', ''), 'CUSTOM');
    await tester.ensureVisible(
      find.byKey(const ValueKey('net_custom_image_host')),
    );
    await tester.enterText(
      find.byKey(const ValueKey('net_custom_image_host')),
      'i.pixiv.re',
    );
    await tester.pumpAndSettle();
    expect(store.stringValue('network.customImageHost', ''), 'i.pixiv.re');

    // 7. appApiProxy & githubProxy
    await tester.ensureVisible(find.byKey(const ValueKey('net_app_api_proxy')));
    await tester.enterText(
      find.byKey(const ValueKey('net_app_api_proxy')),
      'https://proxy.example.com',
    );
    await tester.enterText(
      find.byKey(const ValueKey('net_github_proxy')),
      'https://gh.example.com',
    );
    await tester.pumpAndSettle();
    expect(
      store.stringValue('network.appApiProxy', ''),
      'https://proxy.example.com',
    );
    expect(
      store.stringValue('network.githubProxy', ''),
      'https://gh.example.com',
    );

    // 8. desktopProxyType = SOCKS5 + desktopProxyHost + desktopProxyPort
    await tester.ensureVisible(
      find.byKey(const ValueKey('net_proxy_type_SOCKS5')),
    );
    await tester.tap(find.byKey(const ValueKey('net_proxy_type_SOCKS5')));
    await tester.pumpAndSettle();
    expect(store.stringValue('network.desktopProxyType', ''), 'SOCKS5');
    await tester.ensureVisible(find.byKey(const ValueKey('net_proxy_host')));
    await tester.enterText(
      find.byKey(const ValueKey('net_proxy_host')),
      '127.0.0.1',
    );
    await tester.enterText(
      find.byKey(const ValueKey('net_proxy_port')),
      '10808',
    );
    await tester.pumpAndSettle();
    expect(store.stringValue('network.desktopProxyHost', ''), '127.0.0.1');
    expect(store.intValue('network.desktopProxyPort', 0), 10808);

    // 9. 真实触发 system.diagnostics 与 Booru 快捷入口
    await tester.ensureVisible(
      find.byKey(const ValueKey('net_run_diagnostics')),
    );
    await tester.tap(find.byKey(const ValueKey('net_run_diagnostics')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('net_diagnostics_output')),
      findsOneWidget,
    );

    await tester.ensureVisible(
      find.byKey(const ValueKey('net_open_booru_shortcut')),
    );
    await tester.tap(find.byKey(const ValueKey('net_open_booru_shortcut')));
    await tester.pumpAndSettle();
    expect(booruOpened, isTrue);

    // 10. 验证模拟传输层收到全部字段改动的 RPC
    final methods = recording.calls.map((c) => c.$1).toSet();
    expect(methods, contains('settings.set'));
    expect(methods, contains('system.diagnostics'));
    final setKeys = recording.calls
        .where((c) => c.$1 == 'settings.set')
        .map((c) => c.$2['key'])
        .toSet();
    expect(
      setKeys,
      containsAll(const [
        'network.pixivNetworkPolicy',
        'network.direct_connect',
        'network.secure_dns',
        'network.imageReadTimeout',
        'network.imageReadTimeoutSeconds',
        'network.imageLoadRetryOnStall',
        'network.allowInsecureNoSniImageTls',
        'network.image_host_mode',
        'network.customImageHost',
        'network.appApiProxy',
        'network.githubProxy',
        'network.desktopProxyType',
        'network.desktopProxyHost',
        'network.desktopProxyPort',
      ]),
    );
  });

  group('网络与直连设置页的补充视口回归（Golden）', () {
    const goldenRoot = '../../../../docs/parity/screenshots/settings_network';

    setUpAll(() async {
      await _ensureGoldenFontsLoaded();
    });

    testWidgets('Desktop 1280x800 & Mobile 390x844 · 网络设置详情页与直连测试页截图', (
      tester,
    ) async {
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        store.dispose();
        controller.dispose();
      });

      // 1. Desktop 1280x800 网络设置页
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      await tester.pumpWidget(
        MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: _buildParityTheme(),
          home: Scaffold(
            body: Align(
              alignment: Alignment.topCenter,
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 640),
                child: ListenableBuilder(
                  listenable: Listenable.merge([controller, store]),
                  builder: (context, _) => PtiloNetworkSettingsPane(
                    controller: controller,
                    settingsStore: store,
                    onBack: () {},
                    onOpenBooruSources: () {},
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('$goldenRoot/venire_desktop_1280x800.png'),
      );

      // 2. Desktop 1280x800 直连测试页
      await tester.pumpWidget(
        MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: _buildParityTheme(),
          home: Scaffold(
            body: ListenableBuilder(
              listenable: Listenable.merge([controller, store]),
              builder: (context, _) => PtiloDirectTestPane(
                controller: controller,
                settingsStore: store,
                onBack: () {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile(
          '$goldenRoot/venire_direct_test_desktop_1280x800.png',
        ),
      );

      // 3. Mobile 390x844 网络设置页
      tester.view.physicalSize = const Size(390, 844);
      await tester.pumpWidget(
        MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: _buildParityTheme(),
          home: Scaffold(
            body: ListenableBuilder(
              listenable: Listenable.merge([controller, store]),
              builder: (context, _) => PtiloNetworkSettingsPane(
                controller: controller,
                settingsStore: store,
                onBack: () {},
                onOpenBooruSources: () {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('$goldenRoot/venire_mobile_390x844.png'),
      );

      // 4. Mobile 390x844：从网络设置实际进入直连测试，检查底栏未被裁切。
      final openDirectTest = find.byKey(const ValueKey('net_open_direct_test'));
      await tester.ensureVisible(openDirectTest);
      expect(openDirectTest.hitTestable(), findsOneWidget);
      await tester.tap(openDirectTest);
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_direct_test_pane')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('direct_test_start_btn')).hitTestable(),
        findsOneWidget,
      );
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('$goldenRoot/venire_direct_test_mobile_390x844.png'),
      );
    }, tags: const ['golden']);
  });
}
