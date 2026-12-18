import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_bridge.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_plugins.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import './ptilo_pawchive_qjs_test.dart' show FixtureSiteHost;

final class _EchoHost extends FixtureSiteHost {
  final recordedCalls = <(String, String, String)>[];

  @override
  Future<Map<String, Object?>> callJson({
    required String runtimeName,
    required String sourceId,
    required String fnPath,
    required Map<String, Object?> args,
    Map<String, Object?> extern = const {},
    Map<String, Object?>? siteNetworkProfile,
    String taskGroupKey = '',
  }) async {
    recordedCalls.add((runtimeName, sourceId, fnPath));
    return {
      'items': [
        {
          'nativeId': '100',
          'sourceId': sourceId,
          'title': '$sourceId #100',
          'previewUrl': 'https://example.test/thumb.jpg',
          'originalUrl': 'https://example.test/full.jpg',
        },
      ],
      'hasNext': false,
    };
  }
}

void main() {
  test('all 27 built-in QJS site plugins register with unique IDs and valid protocols', () {
    final hosts = VenireQjsPluginHostRegistry();
    final registry = VenireQjsSitePluginRegistry(hostRegistry: hosts);
    registerPtiloBuiltInQjsSitePlugins(registry);

    final plugins = registry.all;
    expect(plugins.length, 27);
    expect(plugins.map((p) => p.pluginId).toSet().length, 27);
    expect(plugins.map((p) => p.runtimeName).toSet().length, 27);

    for (final plugin in plugins) {
      expect(plugin.bundleJs, contains('module.exports'));
      final protocol = PtiloSiteProtocol.forSource(plugin.sourceId);
      expect(protocol.capabilities, contains('search'));
      expect(protocol.capabilities, contains('getDetail'));
      expect(protocol.capabilities, contains('buildWebLinks'));
      expect(protocol.home, contains(PtiloHomeFeed.latest));
      expect(
        protocol.capabilities.contains('popular'),
        plugin.supportsPopular,
        reason: '${plugin.sourceId} popular mismatch',
      );
      expect(
        protocol.capabilities.contains('autocomplete'),
        plugin.supportsAutocomplete,
        reason: '${plugin.sourceId} autocomplete mismatch',
      );
    }
  });

  test('preset aliases resolve to their canonical QJS plugins and route searches', () async {
    final hosts = VenireQjsPluginHostRegistry();
    final host = _EchoHost();
    hosts.registerHost(host);
    final registry = VenireQjsSitePluginRegistry(hostRegistry: hosts);
    registerPtiloBuiltInQjsSitePlugins(registry);

    const aliasToCanonical = {
      'booru.danbooru': 'danbooru',
      'booru.gelbooru': 'gelbooru',
      'pawarchive': 'pawchive',
      'booru.yandere': 'yandere',
      'booru.konachan': 'konachan',
      'booru.konachan_com': 'konachan',
      'booru.aibooru': 'aibooru',
      'booru.safebooru': 'safebooru',
      'booru.tbib': 'safebooru',
      'booru.rule34': 'rule34',
      'booru.realbooru': 'realbooru',
      'booru.e621': 'e621',
      'booru.e926': 'e621',
      'booru.wallhaven': 'wallhaven',
      'booru.anime_pictures': 'anime_pictures',
      'prisma.kemono': 'kemono',
      'prisma.coomer': 'coomer',
      'booru.zerochan': 'zerochan',
      'booru.sankaku': 'sankaku',
      'booru.philomena': 'philomena',
      'derpibooru': 'philomena',
      'furbooru': 'philomena',
      'booru.szurubooru': 'szurubooru',
      'booru.hydrus': 'hydrus',
      'booru.shimmie2': 'shimmie2',
      'shimmie': 'shimmie2',
      'booru.eshuushuu': 'eshuushuu',
      'e-shuushuu': 'eshuushuu',
      'booru.nozomi': 'nozomi',
      'booru.hybooru': 'hybooru',
      'booru.rule34us': 'rule34us',
      'rule34_us': 'rule34us',
      'booru.paheal': 'paheal',
      'rule34_paheal': 'paheal',
      'prisma.arena': 'arena',
      'are.na': 'arena',
      'prisma.fapello': 'fapello',
    };

    const creds = SourceSiteCredentials(customBaseUrl: 'https://example.test');
    final sourceRegistry = ContentSourceRegistry();

    for (final entry in aliasToCanonical.entries) {
      expect(
        PtiloQjsSiteBridge.canHandle(entry.key, registry: registry),
        isTrue,
        reason: 'expected ${entry.key} to be handled',
      );
      expect(registry.bySourceId(entry.key)?.sourceId, entry.value);
      final page = await PtiloQjsSiteBridge.searchOrPopular(
        sourceRegistry: sourceRegistry,
        registry: registry,
        sourceId: entry.key,
        credentials: creds,
        page: 1,
        query: 'sky',
        sort: 'date_desc',
        ratings: const [],
      );
      expect(page, isNotNull);
      expect(page!.items.single.id, '100');
    }
    expect(host.recordedCalls.length, aliasToCanonical.length);
  });
}
