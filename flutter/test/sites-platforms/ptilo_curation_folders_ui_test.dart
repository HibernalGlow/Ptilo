import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/library/ptilo_curation_batch_add_dialog.dart';
import 'package:ptilo_flutter/features/library/ptilo_curation_folders_view.dart';

final class _CurationFakeTransport implements PtiloCoreTransport {
  final List<Map<String, Object?>> groups = [];
  final List<Map<String, Object?>> folders = [];
  final Map<String, List<Map<String, Object?>>> itemsByFolder = {};
  int _seq = 0;

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'rust-frb-test';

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
      case 'curation.groups.list':
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'ok': true,
            'data': [
              for (final g in groups)
                {
                  ...g,
                  'folderCount': folders
                      .where((f) => f['groupKey'] == g['groupKey'])
                      .length,
                },
            ],
          },
        );
      case 'curation.groups.upsert':
        final key = (params['groupKey'] as String?) ?? 'grp_${++_seq}';
        final row = <String, Object?>{
          'groupKey': key,
          'name': params['name'],
          'sortOrder': groups.length,
          'folderCount': 0,
        };
        groups.removeWhere((g) => g['groupKey'] == key);
        groups.add(row);
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': row},
        );
      case 'curation.groups.delete':
        final gk = params['groupKey'] as String;
        var ungrouped = 0;
        for (final f in folders) {
          if (f['groupKey'] == gk) {
            f['groupKey'] = '';
            ungrouped++;
          }
        }
        groups.removeWhere((g) => g['groupKey'] == gk);
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'ok': true,
            'data': {'deleted': true, 'ungroupedFolders': ungrouped},
          },
        );
      case 'curation.folders.list':
        final gk = params['groupKey'] as String?;
        final filtered = folders.where((f) => gk == null || f['groupKey'] == gk);
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'ok': true,
            'data': [
              for (final f in filtered)
                {
                  ...f,
                  'itemCount': (itemsByFolder[f['id']] ?? const []).length,
                },
            ],
          },
        );
      case 'curation.folders.create':
        final id = 'fld_${++_seq}';
        final row = <String, Object?>{
          'id': id,
          'name': params['name'],
          'description': params['description'] ?? '',
          'groupKey': params['groupKey'] ?? '',
          'isPinned': params['isPinned'] ?? false,
          'coverUrl': params['coverUrl'],
          'coverLocalPath': params['coverLocalPath'],
          'effectiveCoverUrl': params['coverUrl'],
          'itemCount': 0,
        };
        folders.add(row);
        itemsByFolder[id] = [];
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': row},
        );
      case 'curation.folders.update':
        final id = params['id'] as String;
        final f = folders.firstWhere((e) => e['id'] == id);
        if (params.containsKey('name')) f['name'] = params['name'];
        if (params.containsKey('coverUrl')) {
          f['coverUrl'] = params['coverUrl'];
          f['effectiveCoverUrl'] = params['coverUrl'];
        }
        if (params.containsKey('coverLocalPath')) {
          f['coverLocalPath'] = params['coverLocalPath'];
        }
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': f},
        );
      case 'curation.work.memberships':
        final sid = params['sourceId'];
        final wid = params['workId'];
        final ids = [
          for (final entry in itemsByFolder.entries)
            if (entry.value.any((i) => i['sourceId'] == sid && i['workId'] == wid))
              entry.key,
        ];
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': {'folderIds': ids}},
        );
      case 'curation.items.batch_add':
        final fid = params['folderId'] as String;
        final list = itemsByFolder.putIfAbsent(fid, () => []);
        var added = 0;
        var skipped = 0;
        for (final raw in (params['items'] as List)) {
          final m = Map<String, Object?>.from(raw as Map);
          final exists = list.any(
            (e) => e['sourceId'] == m['sourceId'] && e['workId'] == m['workId'],
          );
          if (exists) {
            skipped++;
          } else {
            list.add({'folderId': fid, ...m});
            added++;
          }
        }
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'ok': true,
            'data': {
              'folderId': fid,
              'added': added,
              'skipped': skipped,
              'total': list.length,
            },
          },
        );
      default:
        return const PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': {}},
        );
    }
  }
}

void main() {
  testWidgets('画单分组创建、解散保留画单与批量加入幂等弹窗闭环', (tester) async {
    tester.view.physicalSize = const Size(960, 760);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final transport = _CurationFakeTransport();
    final client = PtiloCoreClient(transport: transport);

    await tester.pumpWidget(
      MaterialApp(
        locale: const Locale('zh', 'CN'),
        theme: ThemeData(splashFactory: InkRipple.splashFactory),
        home: Scaffold(
          body: PtiloCurationFoldersView(client: client),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 1. 创建分组
    await tester.tap(find.byKey(const ValueKey('curation_add_group_btn')));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('curation_group_dialog_input')),
      '精选插画',
    );
    await tester.tap(find.byKey(const ValueKey('curation_group_dialog_confirm')));
    await tester.pumpAndSettle();
    expect(find.text('精选插画 (0)'), findsOneWidget);

    // 2. 创建画单并切换到该分组
    await tester.tap(find.byKey(const ValueKey('curation_add_folder_btn')));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('curation_folder_name_input')),
      '白面鸮合集',
    );
    await tester.tap(find.byKey(const ValueKey('curation_folder_save_btn')));
    await tester.pumpAndSettle();
    expect(find.text('白面鸮合集'), findsOneWidget);

    // 3. 弹出批量加入画单弹窗并提交跨站作品
    final ctx = tester.element(find.byType(PtiloCurationFoldersView));
    final future = showPtiloCurationBatchAddDialog(
      context: ctx,
      client: client,
      items: const [
        PtiloCurationItem(sourceId: 'pixiv', workId: '101', title: 'P1'),
        PtiloCurationItem(sourceId: 'danbooru', workId: '202', title: 'D1'),
      ],
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('curation_batch_folder_fld_2')));
    await tester.tap(find.byKey(const ValueKey('curation_batch_confirm_btn')));
    await tester.pumpAndSettle();
    final res = await future;
    expect(res?.added, 2);
    expect(res?.skipped, 0);

    // 4. 验证再次批量加入相同作品返回幂等 skipped
    final res2 = await client.batchAddCurationItems(
      folderId: 'fld_2',
      items: const [
        PtiloCurationItem(sourceId: 'pixiv', workId: '101'),
      ],
    );
    expect(res2.added, 0);
    expect(res2.skipped, 1);

    // 5. 解散分组后画单仍保留
    final del = await client.deleteCurationGroup('grp_1');
    expect(del.deleted, isTrue);
    expect(transport.folders.length, 1);
    expect(tester.takeException(), isNull);
  });
}
