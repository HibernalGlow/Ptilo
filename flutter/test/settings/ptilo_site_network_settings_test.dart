import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_site_network_editor.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_system.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.enUs));

  testWidgets('workspace editor shows controls for a prefixed site id', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(
      client: client,
      sourceRegistry: ContentSourceRegistry(),
    );
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: Builder(
          builder: (context) => Scaffold(
            body: Center(
              child: TextButton(
                key: const ValueKey('open_site_network_editor'),
                onPressed: () => showPtiloSiteNetworkEditorDialog(
                  context,
                  controller: controller,
                  settingsStore: store,
                  siteId: 'booru.danbooru',
                ),
                child: const Text('Edit network'),
              ),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.byKey(const ValueKey('open_site_network_editor')));
    await tester.pumpAndSettle();

    expect(find.text('Danbooru · booru.danbooru'), findsOneWidget);
    expect(find.byKey(const ValueKey('site_network_source')), findsNothing);
    expect(find.byKey(const ValueKey('site_network_mode')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('site_network_enable_doh')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('site_network_enable_sni_bypass')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('site_network_host_overrides')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('site_network_benchmark')),
      findsOneWidget,
    );

    final dohSwitch = find.byKey(const ValueKey('site_network_enable_doh'));
    await tester.ensureVisible(dohSwitch);
    await tester.tap(dohSwitch);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('site_network_doh_endpoint')),
      findsOneWidget,
    );

    final modeField = find.byKey(const ValueKey('site_network_mode'));
    await tester.ensureVisible(modeField);
    await tester.tap(modeField);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Connect directly and bypass proxies').last);
    await tester.pumpAndSettle();

    var raw = await client.getSetting('network.sitePolicies');
    var profiles = jsonDecode(raw!) as Map<String, dynamic>;
    expect(profiles['booru.danbooru']['mode'], 'rust_rhttp_direct');
    expect(profiles['booru.danbooru']['enableDoh'], isTrue);

    await tester.ensureVisible(modeField);
    await tester.tap(modeField);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Use a site-specific proxy').last);
    await tester.pumpAndSettle();
    final proxyField = find.byKey(const ValueKey('site_network_proxy_url'));
    await tester.ensureVisible(proxyField);
    await tester.enterText(proxyField, 'socks5h://127.0.0.1:1080');
    final saveButton = find.byKey(const ValueKey('site_network_save'));
    await tester.ensureVisible(saveButton);
    await tester.tap(saveButton);
    await tester.pumpAndSettle();

    raw = await client.getSetting('network.sitePolicies');
    profiles = jsonDecode(raw!) as Map<String, dynamic>;
    expect(profiles['booru.danbooru']['mode'], 'custom_proxy');
    expect(profiles['booru.danbooru']['proxyUrl'], 'socks5h://127.0.0.1:1080');
    expect(profiles.containsKey('danbooru'), isFalse);
  });

  testWidgets('site profiles save and restore independently', (tester) async {
    tester.view.physicalSize = const Size(1200, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final registry = ContentSourceRegistry();
    final controller = PtiloWorkspaceController(
      client: client,
      sourceRegistry: registry,
    );
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: Scaffold(
          body: SingleChildScrollView(
            child: PtiloSiteNetworkEditor(
              controller: controller,
              settingsStore: store,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('site_network_source')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Danbooru · danbooru').last);
    await tester.pumpAndSettle();
    final modeField = find.byKey(const ValueKey('site_network_mode'));
    await tester.ensureVisible(modeField);
    await tester.tap(modeField);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Connect directly and bypass proxies').last);
    await tester.pumpAndSettle();

    final firstRaw = await client.getSetting('network.sitePolicies');
    final firstProfiles = jsonDecode(firstRaw!) as Map<String, dynamic>;
    expect(firstProfiles['danbooru']['mode'], 'rust_rhttp_direct');

    await tester.tap(find.byKey(const ValueKey('site_network_source')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Gelbooru · gelbooru').last);
    await tester.pumpAndSettle();
    expect(find.text('Follow system proxy'), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('site_network_mode')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Use a site-specific proxy').last);
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('site_network_proxy_url')),
      'socks5h://127.0.0.1:1080',
    );
    await tester.tap(find.byKey(const ValueKey('site_network_save')));
    await tester.pumpAndSettle();

    final finalRaw = await client.getSetting('network.sitePolicies');
    final finalProfiles = jsonDecode(finalRaw!) as Map<String, dynamic>;
    expect(finalProfiles['danbooru']['mode'], 'rust_rhttp_direct');
    expect(finalProfiles['gelbooru']['mode'], 'custom_proxy');
    expect(finalProfiles['gelbooru']['proxyUrl'], 'socks5h://127.0.0.1:1080');
  });

  testWidgets('site management opens a policy editor pinned to that site', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(
      client: client,
      sourceRegistry: ContentSourceRegistry(),
    );
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: Scaffold(
          body: PtiloSystemSettingsDetailPane(
            section: PtiloSettingSection.booruSources,
            controller: controller,
            settingsStore: store,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text(ContentSourceCategory.booru.label).first);
    await tester.pumpAndSettle();

    final networkButton = find.byKey(const ValueKey('booru_network_danbooru'));
    await tester.ensureVisible(networkButton);
    if (tester.getTopLeft(networkButton).dy < 0) {
      await tester.drag(
        find.byKey(const ValueKey('settings_pane_booruSources')),
        const Offset(0, 180),
      );
      await tester.pumpAndSettle();
    }
    await tester.tap(networkButton);
    await tester.pumpAndSettle();

    expect(find.byType(PtiloSiteNetworkEditor), findsOneWidget);
    expect(find.text('Danbooru · danbooru'), findsOneWidget);
    expect(find.byKey(const ValueKey('site_network_source')), findsNothing);

    final modeField = find.byKey(const ValueKey('site_network_mode'));
    await tester.ensureVisible(modeField);
    await tester.tap(modeField);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Connect directly and bypass proxies').last);
    await tester.pumpAndSettle();

    final savedRaw = await client.getSetting('network.sitePolicies');
    final savedProfiles = jsonDecode(savedRaw!) as Map<String, dynamic>;
    expect(savedProfiles['danbooru']['mode'], 'rust_rhttp_direct');
    expect(savedProfiles.containsKey('gelbooru'), isFalse);
  });

  testWidgets('benchmark applies the selected policy and keeps it on failure', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1200, 1200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final directPolicy = <String, Object?>{
      'sourceId': 'danbooru',
      'mode': 'rust_rhttp_direct',
      'enableDoh': true,
      'enableEch': false,
      'enableSniBypass': true,
      'dohEndpoint': 'https://cloudflare-dns.com/dns-query',
      'proxyUrl': null,
      'hostOverrides': <String, Object?>{},
      'connectTimeoutMs': 10000,
      'readTimeoutMs': 20000,
    };
    final transport = _SiteNetworkBenchmarkTransport(
      benchmarkData: {
        'sourceId': 'danbooru',
        'results': [
          {
            'policy': directPolicy,
            'latencyMs': 140,
            'statusCode': 403,
            'error': null,
          },
          {
            'policy': {...directPolicy, 'mode': 'system_proxy'},
            'latencyMs': 100,
            'statusCode': 200,
            'error': null,
          },
          {
            'policy': {...directPolicy, 'mode': 'custom_proxy'},
            'latencyMs': null,
            'statusCode': null,
            'error': 'connection failed',
          },
        ],
        'selectedIndex': 0,
        'selectedPolicy': directPolicy,
      },
    );
    final client = PtiloCoreClient(transport: transport);
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: Scaffold(
          body: SingleChildScrollView(
            child: PtiloSiteNetworkEditor(
              controller: controller,
              settingsStore: store,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('site_network_source')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Danbooru · danbooru').last);
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('site_network_benchmark')));
    await tester.pumpAndSettle();

    expect(transport.lastBenchmarkParams?['engine'], 'danbooru');
    expect(transport.lastBenchmarkParams?['sourceId'], 'danbooru');
    expect(
      transport.lastBenchmarkParams?['baseUrl'],
      'https://danbooru.donmai.us',
    );
    expect(find.text('Reachable · 140 ms'), findsOneWidget);
    expect(find.text('Reachable · 100 ms'), findsOneWidget);
    expect(find.text('Connection failed'), findsOneWidget);
    expect(find.text('Applied fastest route · 140 ms'), findsOneWidget);

    final savedRaw = await client.getSetting('network.sitePolicies');
    final savedProfiles = jsonDecode(savedRaw!) as Map<String, dynamic>;
    expect(savedProfiles['danbooru']['mode'], 'rust_rhttp_direct');
    expect(savedProfiles['danbooru']['enableDoh'], isTrue);
    expect(savedProfiles['danbooru']['enableSniBypass'], isTrue);

    transport.benchmarkData = {
      'sourceId': 'danbooru',
      'results': [
        {
          'policy': directPolicy,
          'latencyMs': null,
          'statusCode': null,
          'error': 'connection failed',
        },
      ],
      'selectedIndex': null,
      'selectedPolicy': null,
    };
    await tester.tap(find.byKey(const ValueKey('site_network_benchmark')));
    await tester.pumpAndSettle();

    expect(
      find.text(
        'No network combination connected. The current policy was kept.',
      ),
      findsOneWidget,
    );
    final afterFailureRaw = await client.getSetting('network.sitePolicies');
    final afterFailureProfiles =
        jsonDecode(afterFailureRaw!) as Map<String, dynamic>;
    expect(afterFailureProfiles['danbooru']['mode'], 'rust_rhttp_direct');
  });
}

final class _SiteNetworkBenchmarkTransport implements PtiloCoreTransport {
  _SiteNetworkBenchmarkTransport({required this.benchmarkData});

  final Map<String, String> settings = {};
  Map<String, Object?> benchmarkData;
  Map<String, Object?>? lastBenchmarkParams;

  @override
  String get transportName => 'site-network-benchmark-test';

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
    switch (method) {
      case 'settings.get':
        final key = params['key'] as String? ?? '';
        return _reply({'key': key, 'value': settings[key]});
      case 'settings.set':
        final key = params['key'] as String? ?? '';
        final value = params['value']?.toString() ?? '';
        settings[key] = value;
        return _reply({'key': key, 'value': value});
      case 'booru.network_benchmark':
        lastBenchmarkParams = Map<String, Object?>.of(params);
        return _reply(benchmarkData);
      default:
        return _reply(const {});
    }
  }

  PtiloBridgeResponse _reply(Map<String, Object?> data) => PtiloBridgeResponse(
    id: 'site-network-test',
    ok: true,
    result: {'ok': true, 'data': data},
  );
}
