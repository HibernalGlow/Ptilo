import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_override_service.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

typedef _FetchHandler = VenireQjsRemoteFetchResponse Function(Uri uri);

VenireQjsRemoteFetchResponse _resp(
  Uri uri,
  int status,
  String text, {
  String contentType = 'application/javascript',
}) => VenireQjsRemoteFetchResponse(
  status: status,
  url: uri.toString(),
  body: Uint8List.fromList(utf8.encode(text)),
  headers: {'content-type': contentType},
);

final class _FakeUpdateHost implements VenireQjsPluginUpdateHost {
  _FetchHandler? onFetch;
  final List<String> fetchedUrls = [];
  final List<String> installedBundles = [];
  final List<String> droppedRuntimes = [];
  bool brotliCalled = false;

  @override
  String get hostName => 'fake_update_qjs';

  @override
  bool get isAvailable => true;

  @override
  Future<VenireQjsBundleInstallResult> ensureBundle({
    required String runtimeName,
    required String bundleName,
    required String bundleJs,
    Uint8List? bytecode,
    bool forceReplace = false,
  }) async {
    installedBundles.add('$runtimeName::$bundleName::force=$forceReplace');
    return const VenireQjsBundleInstallResult(usedBytecode: false);
  }

  @override
  Future<Map<String, Object?>> callJson({
    required String runtimeName,
    required String sourceId,
    required String fnPath,
    required Map<String, Object?> args,
    Map<String, Object?> extern = const {},
    Map<String, Object?>? siteNetworkProfile,
    String taskGroupKey = '',
  }) async => const {};

  @override
  Future<void> cancelTaskGroup({
    required String runtimeName,
    required String taskGroupKey,
  }) async {}

  @override
  Future<bool> dropRuntime(String runtimeName) async {
    droppedRuntimes.add(runtimeName);
    return true;
  }

  @override
  Future<Map<String, Object?>> inspectBundleInfo(String bundleJs) async {
    final match = RegExp(r'__META__:(.*)').firstMatch(bundleJs);
    if (match == null) {
      throw StateError('Missing __META__ header in fake bundle');
    }
    return Map<String, Object?>.from(
      jsonDecode(match.group(1)!) as Map<dynamic, dynamic>,
    );
  }

  @override
  Future<Uint8List> decompressBrotli(List<int> bytes) async {
    brotliCalled = true;
    const prefix = 'FAKE_BR:';
    final text = utf8.decode(bytes, allowMalformed: true);
    if (!text.startsWith(prefix)) {
      throw const FormatException('Not fake brotli payload');
    }
    return Uint8List.fromList(utf8.encode(text.substring(prefix.length)));
  }

  @override
  Future<VenireQjsRemoteFetchResponse> fetchRemoteBytes(
    String url, {
    Map<String, String> headers = const {},
    Duration connectTimeout = const Duration(seconds: 12),
    Duration receiveTimeout = const Duration(seconds: 30),
  }) async {
    fetchedUrls.add(url);
    final uri = Uri.parse(url);
    final handler = onFetch;
    if (handler != null) {
      return handler(uri);
    }
    return VenireQjsRemoteFetchResponse(
      status: 404,
      url: url,
      body: Uint8List(0),
    );
  }
}

String _makeBundleJs(Map<String, Object?> meta) =>
    '// __META__:${jsonEncode(meta)}\nmodule.exports = { getInfo: () => (${jsonEncode(meta)}) };';

VenireQjsSitePlugin _builtInDanbooru() => VenireQjsSitePlugin(
  pluginId: 'ptilo.site.danbooru',
  sourceId: 'danbooru',
  runtimeName: 'ptilo_site_danbooru',
  version: '1.0.0',
  bundleJs: _makeBundleJs(const {
    'uuid': 'danbooru',
    'name': 'Danbooru',
    'version': '1.0.0',
  }),
  descriptor: const ContentSourceDescriptor(
    id: 'danbooru',
    displayName: 'Danbooru',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Built-in Danbooru',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
    ),
  ),
  aliases: const ['booru.danbooru'],
);

void main() {
  test('comparePtiloPluginVersion matches Rossi semver and token rules', () {
    expect(comparePtiloPluginVersion('1.2.0', '1.1.9'), greaterThan(0));
    expect(comparePtiloPluginVersion('v2.0.0', '2.0.0'), 0);
    expect(comparePtiloPluginVersion('1.0.0', '1.0.0-beta.1'), greaterThan(0));
    expect(
      comparePtiloPluginVersion('1.0.0-beta.2', '1.0.0-beta.1'),
      greaterThan(0),
    );
    expect(comparePtiloPluginVersion('0.9.10', '0.9.2'), greaterThan(0));
  });

  test(
    'local .cjs and .cjs.br override hot-reloads, updates protocol, persists, and reverts',
    () async {
      final hostRegistry = VenireQjsPluginHostRegistry();
      final host = _FakeUpdateHost();
      hostRegistry.registerHost(host);

      final siteRegistry = VenireQjsSitePluginRegistry(
        hostRegistry: hostRegistry,
      );
      siteRegistry.register(_builtInDanbooru());
      final store = MemoryPtiloQjsSiteOverrideStore();
      final service = PtiloQjsSiteOverrideService(
        store: store,
        registry: siteRegistry,
        sourceRegistry: ContentSourceRegistry(),
      );

      final customManifest = <String, Object?>{
        'apiVersion': 1,
        'capabilities': const ['search', 'popular', 'autocomplete', 'getComments'],
        'navigation': const <Object?>[
          {
            'id': 'home',
            'views': [
              {'id': 'latest', 'method': 'search'},
              {'id': 'day', 'method': 'popular'},
              {'id': 'week', 'method': 'popular'},
            ],
          },
        ],
        'sorts': const ['latest', 'score'],
      };

      final brBundle = _makeBundleJs({
        'uuid': 'danbooru',
        'name': 'Danbooru Custom',
        'version': '2.1.0',
        'description': 'External override bundle',
        'capabilities': ['search', 'popular', 'autocomplete', 'getComments'],
        'manifest': customManifest,
      });
      final compressed = Uint8List.fromList(utf8.encode('FAKE_BR:$brBundle'));

      final record = await service.installFromLocalBytes(
        compressed,
        fileName: 'danbooru.bundle.cjs.br',
        expectedSourceId: 'danbooru',
      );

      expect(host.brotliCalled, isTrue);
      expect(record.version, '2.1.0');
      expect(siteRegistry.hasOverride('danbooru'), isTrue);
      expect(siteRegistry.bySourceId('danbooru')?.version, '2.1.0');
      expect(siteRegistry.bySourceId('danbooru')?.supportsComments, isTrue);
      expect(host.installedBundles.last, contains('force=true'));

      // PtiloSiteProtocol.forSource should dynamically read manifestJson from override.
      final protocol = PtiloSiteProtocol.forSource(
        'danbooru',
        registry: siteRegistry,
      );
      expect(protocol.capabilities, contains('getComments'));
      expect(protocol.home, containsAll([PtiloHomeFeed.latest, PtiloHomeFeed.day, PtiloHomeFeed.week]));
      expect(protocol.sorts, ['latest', 'score']);

      // Mismatched expectedSourceId should throw and not overwrite.
      await expectLater(
        () => service.installFromLocalBytes(
          Uint8List.fromList(
            utf8.encode(
              _makeBundleJs(const {
                'uuid': 'ptilo.site.yandere',
                'name': 'Yande.re',
                'version': '1.2.0',
              }),
            ),
          ),
          fileName: 'yandere.cjs',
          expectedSourceId: 'danbooru',
        ),
        throwsA(isA<StateError>()),
      );

      // Re-hydrate in a fresh service instance from the same store.
      final freshRegistry = VenireQjsSitePluginRegistry(
        hostRegistry: hostRegistry,
      );
      freshRegistry.register(_builtInDanbooru());
      final freshService = PtiloQjsSiteOverrideService(
        store: store,
        registry: freshRegistry,
        sourceRegistry: ContentSourceRegistry(),
      );
      await freshService.hydrate();
      expect(freshService.hasOverride('danbooru'), isTrue);
      expect(freshRegistry.bySourceId('danbooru')?.version, '2.1.0');

      // Revert to built-in restores baseline and clears persisted override.
      final reverted = await freshService.revertToBuiltIn('danbooru');
      expect(reverted, isTrue);
      expect(freshService.hasOverride('danbooru'), isFalse);
      expect(freshRegistry.bySourceId('danbooru')?.version, '1.0.0');
      expect(store.overrides.containsKey('danbooru'), isFalse);
    },
  );

  test(
    'network URL override supports GitHub proxy fallback and rejects HTML pages',
    () async {
      final hostRegistry = VenireQjsPluginHostRegistry();
      final host = _FakeUpdateHost();
      hostRegistry.registerHost(host);

      final siteRegistry = VenireQjsSitePluginRegistry(
        hostRegistry: hostRegistry,
      );
      siteRegistry.register(_builtInDanbooru());
      final store = MemoryPtiloQjsSiteOverrideStore();
      final service = PtiloQjsSiteOverrideService(
        store: store,
        registry: siteRegistry,
        sourceRegistry: ContentSourceRegistry(),
      );

      final rawUrl = Uri.https(
        'raw.githubusercontent.com',
        '/example/ptilo-sites/main/danbooru.cjs',
      ).toString();

      // First proxy returns HTML error page -> rejected, second proxy returns valid JS.
      host.onFetch = (uri) {
        if (uri.host == 'v4.gh-proxy.org') {
          return _resp(
            uri,
            200,
            '<!DOCTYPE html><html>blocked</html>',
            contentType: 'text/html',
          );
        }
        if (uri.host == 'gh-proxy.org') {
          return _resp(
            uri,
            200,
            _makeBundleJs(const {
              'uuid': 'ptilo.site.danbooru',
              'name': 'Danbooru Proxy',
              'version': '1.5.0',
            }),
          );
        }
        return _resp(uri, 404, '');
      };

      final record = await service.installFromNetworkUrl(
        rawUrl,
        expectedSourceId: 'danbooru',
        saveAsCustomUpdateUrl: true,
      );
      expect(record.version, '1.5.0');
      expect(service.customUpdateUrlFor('danbooru'), rawUrl);
      expect(host.fetchedUrls.length, 2);
      expect(Uri.parse(host.fetchedUrls[0]).host, 'v4.gh-proxy.org');
      expect(Uri.parse(host.fetchedUrls[1]).host, 'gh-proxy.org');
    },
  );

  test(
    'syncFromUpdateChannel supports npm mirror chain and GitHub Release API',
    () async {
      final hostRegistry = VenireQjsPluginHostRegistry();
      final host = _FakeUpdateHost();
      hostRegistry.registerHost(host);

      final siteRegistry = VenireQjsSitePluginRegistry(
        hostRegistry: hostRegistry,
      );
      siteRegistry.register(
        _builtInDanbooru().copyWith(npmName: 'ptilo-site-danbooru'),
      );
      final store = MemoryPtiloQjsSiteOverrideStore();
      final service = PtiloQjsSiteOverrideService(
        store: store,
        registry: siteRegistry,
        sourceRegistry: ContentSourceRegistry(),
      );

      final releaseApi = Uri.https(
        'api.github.com',
        '/repos/example/ptilo-sites/releases/latest',
      ).toString();
      final assetUrl = Uri.https(
        'github.com',
        '/example/ptilo-sites/releases/download/v1.3.0/danbooru.cjs',
      ).toString();

      host.onFetch = (uri) {
        if (uri.host == 'registry.npmmirror.com') {
          return _resp(
            uri,
            200,
            jsonEncode({
              'dist-tags': {'latest': '1.2.0'},
            }),
            contentType: 'application/json',
          );
        }
        if (uri.path.endsWith('/dist/ptilo-site-danbooru.bundle.cjs.br')) {
          return _resp(
            uri,
            200,
            'FAKE_BR:${_makeBundleJs(const {
              'uuid': 'ptilo.site.danbooru',
              'name': 'Danbooru NPM',
              'version': '1.2.0',
              'npmName': 'ptilo-site-danbooru',
            })}',
          );
        }
        if (uri.host == 'api.github.com') {
          return _resp(
            uri,
            200,
            jsonEncode({
              'tag_name': 'v1.3.0',
              'assets': [
                {
                  'name': 'danbooru.cjs',
                  'browser_download_url': assetUrl,
                },
              ],
            }),
            contentType: 'application/json',
          );
        }
        if (uri.host == 'v4.gh-proxy.org' &&
            uri.toString().contains('v1.3.0/danbooru.cjs')) {
          return _resp(
            uri,
            200,
            _makeBundleJs(const {
              'uuid': 'danbooru',
              'name': 'Danbooru Release',
              'version': '1.3.0',
            }),
          );
        }
        return _resp(uri, 404, '');
      };

      // 1) npm mirror reports 1.2.0 -> downloads from first CDN mirror.
      final updatedNpm = await service.syncFromUpdateChannel('danbooru');
      expect(updatedNpm, isTrue);
      expect(siteRegistry.bySourceId('danbooru')?.version, '1.2.0');

      // Syncing again when already on 1.2.0 is a clean no-op.
      final updatedAgain = await service.syncFromUpdateChannel('danbooru');
      expect(updatedAgain, isFalse);

      // 2) Custom GitHub Release API updateUrl reports v1.3.0 -> overrides to 1.3.0.
      await service.setCustomUpdateUrl('danbooru', releaseApi);
      final updatedRelease = await service.syncFromUpdateChannel('danbooru');
      expect(updatedRelease, isTrue);
      expect(siteRegistry.bySourceId('danbooru')?.version, '1.3.0');
    },
  );
}
