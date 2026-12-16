import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_bridge.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

class FixtureSiteHost implements VenireQjsPluginHost {
  int installs = 0;
  int calls = 0;
  bool fail = false;
  @override
  String get hostName => 'test';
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
    installs++;
    expect(bundleJs, contains('module.exports'));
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
  }) async {
    calls++;
    if (fail) throw StateError('fixture');
    expect(sourceId, 'pawchive');
    expect(args['baseUrl'], 'https://mirror.example');
    return {
      'items': [
        if (fnPath == 'search')
          {
            'nativeId': 'svc:3:4',
            'sourceId': 'pawchive',
            'creatorService': 'svc',
            'authorNativeId': '3',
            'caption': 'body',
            'attachments': [
              {'kind': 'video', 'url': 'https://media.example/a.mp4'},
            ],
          },
      ],
      'hasNextPage': false,
    };
  }

  @override
  Future<void> cancelTaskGroup({
    required String runtimeName,
    required String taskGroupKey,
  }) async {}
  @override
  Future<bool> dropRuntime(String runtimeName) async => true;
}

void main() {
  const creds = SourceSiteCredentials(customBaseUrl: 'https://mirror.example');
  late VenireQjsPluginHostRegistry hosts;
  late VenireQjsSitePluginRegistry registry;
  late FixtureSiteHost host;
  setUp(() {
    hosts = VenireQjsPluginHostRegistry();
    registry = VenireQjsSitePluginRegistry(hostRegistry: hosts);
    host = FixtureSiteHost();
  });
  Future<Map<String, Object?>?> invoke(String method) =>
      PtiloQjsSiteBridge.invokeCapability(
        registry: registry,
        sourceId: 'pawarchive',
        credentials: creds,
        baseUrl: null,
        method: method,
        arguments: const {'postId': 'svc:3:4'},
      );
  test('unavailable host and failed reads signal fallback, valid empty stays empty', () async {
    expect(await invoke('getComments'), isNull);
    hosts.registerHost(host);
    expect((await invoke('getComments'))?['items'], isEmpty);
    host.fail = true;
    expect(await invoke('getComments'), isNull);
    await expectLater(invoke('toggleFollow'), throwsStateError);
    expect(host.calls, 3);
  });
  test('alias shares install and maps creator, video and caption', () async {
    hosts.registerHost(host);
    final page = await PtiloQjsSiteBridge.searchOrPopular(
      sourceRegistry: ContentSourceRegistry(),
      registry: registry,
      sourceId: 'pawarchive',
      credentials: creds,
      page: 1,
      query: '',
      sort: 'date_desc',
      ratings: const [],
    );
    final work = page!.items.single;
    expect(work.artistId, 'booru:pawchive:svc:3');
    expect(work.attachments.single.kind, 'video');
    expect(work.description, 'body');
    expect(
      registry.bySourceId('pawarchive'),
      same(registry.bySourceId('pawchive')),
    );
    await invoke('getComments');
    expect(host.installs, 1);
  });
}
