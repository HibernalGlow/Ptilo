import 'dart:convert';

import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'ptilo_qjs_site_plugins.dart';

enum PtiloHomeFeed { latest, day, week, month }

/// The synchronous snapshot is generated from the same getInfo() as the bundle.
/// When an external QJS override is active in [VenireQjsSitePluginRegistry] with
/// a runtime [VenireQjsSitePlugin.manifestJson], it takes precedence over the
/// compile-time snapshot so updated capabilities/navigation/sorts apply live.
/// Older Breeze plugins have no extension and retain their existing routes.
final class PtiloSiteProtocol {
  const PtiloSiteProtocol._(this.capabilities, this.home, this.sorts);
  final List<String> sorts;

  final Set<String> capabilities;
  final List<PtiloHomeFeed> home;

  static const empty = PtiloSiteProtocol._({}, [], []);
  static final _installed = {
    for (final entry in ptiloSiteManifests.entries)
      entry.key: parse(entry.value),
  };
  static final _dynamicCache = <String, PtiloSiteProtocol>{};

  static PtiloSiteProtocol forSource(
    String? sourceId, {
    VenireQjsSitePluginRegistry? registry,
  }) {
    if (sourceId == null) return empty;
    final key = VenireQjsSitePluginRegistry.normalizeSourceKey(sourceId);
    final active = (registry ?? VenireQjsSitePluginRegistry.instance).bySourceId(
      key,
    );
    final dynamicManifest = active?.manifestJson?.trim();
    if (dynamicManifest != null && dynamicManifest.isNotEmpty) {
      return _dynamicCache.putIfAbsent(
        dynamicManifest,
        () => parse(dynamicManifest),
      );
    }
    for (final entry in _installed.entries) {
      final plugin = entry.key;
      if (plugin.sourceId == key || plugin.aliases.contains(key)) {
        return entry.value;
      }
    }
    return empty;
  }

  static String resolveInstance(ContentSourceRegistry sources, String id) {
    if (sources.byId(id) != null) return id;
    final key = VenireQjsSitePluginRegistry.normalizeSourceKey(id);
    return sources.byId(key) != null ? key : id;
  }

  static PtiloSiteProtocol parse(String raw) {
    final Object? data;
    try {
      data = jsonDecode(raw);
    } on FormatException {
      return empty;
    }
    if (data is! Map ||
        data['apiVersion'] != 1 ||
        data['capabilities'] is! List) {
      return empty;
    }
    final methods = Set<String>.unmodifiable(
      (data['capabilities'] as List).whereType<String>(),
    );
    final feeds = <PtiloHomeFeed>{};
    if (data['navigation'] case List nav) {
      for (final page in nav.whereType<Map>()) {
        if (page['id'] != 'home' || page['views'] is! List) continue;
        for (final view in (page['views'] as List).whereType<Map>()) {
          for (final feed in PtiloHomeFeed.values) {
            final method = feed == PtiloHomeFeed.latest ? 'search' : 'popular';
            if (view['id'] == feed.name &&
                view['method'] == method &&
                methods.contains(method)) {
              feeds.add(feed);
            }
          }
        }
      }
    }
    return PtiloSiteProtocol._(
      methods,
      List.unmodifiable(feeds),
      List.unmodifiable(
        data['sorts'] is List
            ? (data['sorts'] as List).whereType<String>()
            : const <String>[],
      ),
    );
  }
}
