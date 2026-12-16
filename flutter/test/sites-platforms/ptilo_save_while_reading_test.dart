import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_save_while_reading.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

PtiloBridgeResponse _ok(Object? result) =>
    PtiloBridgeResponse(id: 'test', ok: true, result: result);

class _SaveWhileReadingFakeTransport implements PtiloCoreTransport {
  final List<({String method, Map<String, Object?> params})> calls = [];
  final Map<String, Object?> settings = {};
  final List<Map<String, Object?>> tasks = [];
  final Map<String, List<Map<String, Object?>>> sharedAssetsByWork = {};
  String downloadRootDir = '/tmp/ptilo_swr_downloads';

  @override
  String get transportName => 'save-while-reading-test';

  @override
  bool get isConnected => true;

  bool get isLiveKotlinDaemon => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?>? params,
  ]) async {
    final p = params ?? const <String, Object?>{};
    calls.add((method: method, params: Map<String, Object?>.of(p)));
    switch (method) {
      case 'settings.export':
        return _ok({'json': '{}'});
      case 'settings.set':
        final key = p['key'] as String? ?? '';
        settings[key] = p['value'];
        return _ok({'ok': true});
      case 'download.default_dir':
        return _ok({
          'ok': true,
          'data': {'path': downloadRootDir},
        });
      case 'download.save_work_metadata':
        return _ok({
          'ok': true,
          'data': {'saved': true},
        });
      case 'download.get_work_metadata':
        final source = p['source'] as String? ?? '';
        final workId = p['workId'] as String? ?? '';
        return _ok({
          'ok': true,
          'data': {
            'metadata': null,
            'assets': sharedAssetsByWork['$source:$workId'] ?? const [],
          },
        });
      case 'download.find_shared_asset':
        final source = p['source'] as String? ?? '';
        final workId = p['workId'] as String? ?? '';
        final slot = p['slot'] as String? ?? '';
        final list = sharedAssetsByWork['$source:$workId'] ?? const [];
        final hit = list.where((a) => a['slot'] == slot).firstOrNull;
        return _ok({
          'ok': true,
          'data': {'path': hit?['path']},
        });
      case 'booru_download.enqueue':
        final key = p['canonicalKey'] as String? ?? '';
        final dest =
            (p['destFilePath'] as String?) ??
            '$downloadRootDir/${p['sourceId']}/${p['nativeId']}.jpg';
        final existingIdx = tasks.indexWhere((t) => t['canonicalKey'] == key);
        final row = <String, Object?>{
          'canonicalKey': key,
          'sourceId': p['sourceId'] ?? '',
          'nativeId': p['nativeId'] ?? '',
          'sourceDisplayName': p['sourceDisplayName'] ?? p['sourceId'] ?? '',
          'title': p['title'] ?? '',
          'mediaUrl': p['mediaUrl'] ?? '',
          'destFilePath': dest,
          'state': 'QUEUED',
          'downloadedBytes': 0,
          'totalBytes': 1024,
        };
        if (existingIdx >= 0) {
          tasks[existingIdx] = row;
        } else {
          tasks.add(row);
        }
        return _ok({
          'ok': true,
          'data': {'task': row},
        });
      case 'booru_download.execute_one':
        final key = p['canonicalKey'] as String? ?? '';
        final dest = p['destFilePath'] as String? ?? '';
        final idx = tasks.indexWhere((t) => t['canonicalKey'] == key);
        if (idx >= 0) {
          tasks[idx] = {
            ...tasks[idx],
            'state': 'COMPLETED',
            'downloadedBytes': 1024,
            'totalBytes': 1024,
            'destFilePath': dest,
          };
        }
        return _ok({
          'ok': true,
          'data': {
            'destFilePath': dest,
            'downloadedBytes': 1024,
            'totalBytes': 1024,
            'state': 'COMPLETED',
          },
        });
      case 'telegram.messages.download':
        final chatId = p['chatId'];
        final messageId = p['messageId'];
        final key = 'telegram:$chatId:$messageId';
        final dest = '$downloadRootDir/telegram/${chatId}_$messageId.jpg';
        final idx = tasks.indexWhere((t) => t['canonicalKey'] == key);
        final row = <String, Object?>{
          'canonicalKey': key,
          'sourceId': 'telegram',
          'nativeId': '$chatId:$messageId',
          'sourceDisplayName': 'Telegram',
          'title': p['title'] ?? 'Telegram #$messageId',
          'mediaUrl': '',
          'destFilePath': dest,
          'state': 'COMPLETED',
          'downloadedBytes': 2048,
          'totalBytes': 2048,
        };
        if (idx >= 0) {
          tasks[idx] = row;
        } else {
          tasks.add(row);
        }
        return _ok({
          'ok': true,
          'data': {
            'canonicalKey': key,
            'destFilePath': dest,
            'downloadedBytes': 2048,
            'totalBytes': 2048,
          },
        });
      case 'tasks.retry':
        return _ok({'ok': true});
      case 'tasks.list':
        return _ok({
          'ok': true,
          'data': {'items': List<Map<String, Object?>>.of(tasks)},
        });
      default:
        return _ok({'ok': true, 'data': {}});
    }
  }
}

const _sampleUrl0 = 'https://example.invalid/media/sample_0.jpg';
const _sampleUrl1 = 'https://example.invalid/media/sample_1.png';

PtiloArtworkItem _sampleXArtwork() => const PtiloArtworkItem(
  id: '19000001',
  title: 'X Multi Photo Post',
  translatedTitle: 'X Multi Photo Post',
  artistId: 'x:artist1',
  artistName: 'Artist One',
  translatedArtistName: 'Artist One',
  width: 1200,
  height: 1600,
  pageCount: 2,
  bookmarkCount: 42,
  tags: ['x'],
  previewUrl: _sampleUrl0,
  pageUrls: [_sampleUrl0, _sampleUrl1],
  topColor: Color(0xFF3E5C76),
  bottomColor: Color(0xFF1D2D44),
  artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
  mediaType: PtiloMediaLens.illust,
  sourceId: 'x',
);

void main() {
  test('per-site save-while-reading settings sync into controller', () async {
    final transport = _SaveWhileReadingFakeTransport();
    final client = PtiloCoreClient(transport: transport);
    final store = PtiloSettingsStore(client: client);
    final controller = PtiloWorkspaceController(client: client);
    addTearDown(() {
      store.dispose();
      controller.dispose();
    });

    await setPtiloSaveWhileReadingEnabled(store, 'x', true);
    await setPtiloSaveWhileReadingEnabled(store, 'telegram', false);
    applyHydratedSettingsToController(
      settingsStore: store,
      controller: controller,
    );

    expect(controller.isSaveWhileReadingEnabled('x'), isTrue);
    expect(controller.isSaveWhileReadingEnabled('telegram'), isFalse);
    expect(transport.settings['download.saveWhileReading.x'], 'true');
    expect(transport.settings['download.saveWhileReading.telegram'], 'false');

    controller.saveWhileReadingSettingsStore = store;
    await setPtiloSaveWhileReadingEnabled(store, 'telegram', true);
    expect(controller.isSaveWhileReadingEnabled('telegram'), isTrue);
    await setPtiloSaveWhileReadingEnabled(store, 'x', false);
    expect(controller.isSaveWhileReadingEnabled('x'), isFalse);
  });

  test('enqueueSaveWhileReading downloads all X photos with slots', () async {
    final transport = _SaveWhileReadingFakeTransport();
    final client = PtiloCoreClient(transport: transport);
    final controller = PtiloWorkspaceController(client: client);
    addTearDown(controller.dispose);

    controller.saveWhileReadingSites.add('x');
    await controller.enqueueSaveWhileReading(_sampleXArtwork());

    final execCalls = transport.calls
        .where((c) => c.method == 'booru_download.execute_one')
        .toList();
    expect(execCalls, hasLength(2));
    expect(execCalls[0].params['sourceId'], 'x');
    expect(execCalls[0].params['workId'], '19000001');
    expect(execCalls[0].params['slot'], 'p0');
    expect(execCalls[1].params['slot'], 'p1');
    expect(execCalls[1].params['canonicalKey'], 'x:19000001:p1');
  });

  test('buildPtiloMediaRequest prefers already-downloaded X image', () async {
    final tempDir = await Directory.systemTemp.createTemp('ptilo_swr_test_');
    addTearDown(() => tempDir.delete(recursive: true));
    final localFile = File('${tempDir.path}/19000001.jpg');
    await localFile.writeAsBytes(const [1, 2, 3, 4], flush: true);

    final transport = _SaveWhileReadingFakeTransport();
    transport.sharedAssetsByWork['x:19000001'] = [
      {
        'slot': 'p0',
        'kind': 'image',
        'path': localFile.path,
        'sourceUrl': _sampleUrl0,
      },
    ];
    final client = PtiloCoreClient(transport: transport);
    final req = buildPtiloMediaRequest(art: _sampleXArtwork(), client: client);
    expect(req, isNotNull);
    final resolved = await req!.imageFileResolver!(_sampleUrl0);
    expect(resolved, localFile.path);
  });

  test('resumeInterruptedDownloads resumes Telegram and X tasks', () async {
    final transport = _SaveWhileReadingFakeTransport();
    transport.tasks.addAll([
      {
        'canonicalKey': 'telegram:-1001:42',
        'sourceId': 'telegram',
        'nativeId': '-1001:42',
        'sourceDisplayName': 'Telegram',
        'title': 'TG Clip',
        'mediaUrl': '',
        'destFilePath': '/tmp/ptilo_swr_downloads/telegram/-1001_42.mp4',
        'state': 'RUNNING',
        'downloadedBytes': 512,
        'totalBytes': 2048,
      },
      {
        'canonicalKey': 'x:19000001',
        'sourceId': 'x',
        'nativeId': '19000001',
        'sourceDisplayName': 'X',
        'title': 'X Photo',
        'mediaUrl': _sampleUrl0,
        'destFilePath': '/tmp/ptilo_swr_downloads/x/19000001.jpg',
        'state': 'QUEUED',
        'downloadedBytes': 0,
        'totalBytes': 1024,
      },
    ]);
    final client = PtiloCoreClient(transport: transport);
    final controller = PtiloWorkspaceController(client: client);
    addTearDown(controller.dispose);

    await controller.refreshDownloadTasks();
    await controller.resumeInterruptedDownloads();

    expect(
      transport.calls.any(
        (c) =>
            c.method == 'telegram.messages.download' &&
            c.params['chatId'] == -1001 &&
            c.params['messageId'] == 42,
      ),
      isTrue,
    );
    expect(
      transport.calls.any(
        (c) =>
            c.method == 'booru_download.execute_one' &&
            c.params['canonicalKey'] == 'x:19000001',
      ),
      isTrue,
    );
    expect(
      controller.downloadTasks.every((t) => t.status == 'completed'),
      isTrue,
    );
  });
}
