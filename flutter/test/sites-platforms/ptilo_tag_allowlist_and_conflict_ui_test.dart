import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/library/ptilo_site_tag_panel.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

final class _AllowlistConflictTransport implements PtiloCoreTransport {
  final List<(String, Map<String, Object?>)> calls = [];
  final Set<String> pixivBlockTags = {'gore'};
  final List<Map<String, Object?>> allowTags = [];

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
    calls.add((method, Map<String, Object?>.from(params)));
    switch (method) {
      case 'mute.check_conflicts':
        final incomingTag = ((params['tag'] as String?) ?? '').trim();
        final incomingAllow = (params['incomingAllow'] as bool?) ?? true;
        final filterMode = (params['filterMode'] as num?)?.toInt() ?? 0;
        final hits = <Map<String, Object?>>[];
        if (incomingAllow &&
            pixivBlockTags.any(
              (t) => t.toLowerCase() == incomingTag.toLowerCase(),
            )) {
          hits.add({
            'incoming': {
              'sourceId': 'pixiv',
              'tagName': incomingTag,
              'filterMode': filterMode,
              'enabled': true,
              'isAllow': true,
              'createdAt': 0,
            },
            'existing': {
              'sourceId': 'pixiv',
              'tagName': 'gore',
              'filterMode': 0,
              'enabled': true,
              'isAllow': false,
              'createdAt': 1,
            },
            'level': 'hits_each_other',
            'sameList': false,
            'recommendedLeftKeep': 'existing',
          });
        }
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'ok': true,
            'data': {
              'sourceId': 'pixiv',
              'incomingAllow': incomingAllow,
              'hasConflict': hits.isNotEmpty,
              'hits': hits,
            },
          },
        );
      case 'mute.allow_tags.add':
        final tag = (params['tag'] as String?) ?? '';
        final filterMode = (params['filterMode'] as num?)?.toInt() ?? 0;
        final enabled = (params['enabled'] as bool?) ?? true;
        allowTags.removeWhere(
          (r) => r['tagName'] == tag && r['filterMode'] == filterMode,
        );
        allowTags.add({
          'sourceId': (params['sourceId'] as String?) ?? 'pixiv',
          'tagName': tag,
          'filterMode': filterMode,
          'enabled': enabled,
          'isAllow': true,
          'createdAt': 10,
        });
        return const PtiloBridgeResponse(id: '1', ok: true, result: {'ok': true});
      case 'mute.allow_tags.update':
        final oldTag = (params['oldTag'] as String?) ?? '';
        final enabled = (params['enabled'] as bool?) ?? true;
        for (final r in allowTags) {
          if (r['tagName'] == oldTag) r['enabled'] = enabled;
        }
        return const PtiloBridgeResponse(id: '1', ok: true, result: {'ok': true});
      case 'mute.allow_tags.remove':
        final tag = (params['tag'] as String?) ?? '';
        allowTags.removeWhere((r) => r['tagName'] == tag);
        return const PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'ok': true,
            'data': {'removed': true},
          },
        );
      case 'mute.allow_tags.list':
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': List<Object?>.from(allowTags)},
        );
      case 'tags.sites.set':
        final tag = (params['tag'] as String?) ?? '';
        final enabled = (params['enabled'] as bool?) ?? true;
        if (enabled) {
          pixivBlockTags.add(tag);
        } else {
          pixivBlockTags.remove(tag);
        }
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'ok': true,
            'data': {
              'sourceId': 'pixiv',
              'kind': 'muted',
              'tags': pixivBlockTags.toList(),
            },
          },
        );
      default:
        return const PtiloBridgeResponse(id: '1', ok: true, result: {'data': {}});
    }
  }
}

void main() {
  testWidgets('黑白名单二级分段、正则开关与写前冲突裁决弹窗闭环', (tester) async {
    tester.view.physicalSize = const Size(900, 760);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final transport = _AllowlistConflictTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);
    controller.mutedTags = ['gore'];

    await tester.pumpWidget(
      MaterialApp(
        locale: const Locale('zh', 'CN'),
        theme: ThemeData(splashFactory: InkRipple.splashFactory),
        home: Scaffold(
          body: SingleChildScrollView(
            padding: const EdgeInsets.all(16),
            child: PtiloSiteTagPanel(
              controller: controller,
              initialMuted: true,
              showMode: true,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 默认在黑名单分段，切换到白名单分段
    expect(find.byKey(const ValueKey('site_tag_sub_block')), findsOneWidget);
    expect(find.byKey(const ValueKey('site_tag_sub_allow')), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('site_tag_sub_allow')));
    await tester.pumpAndSettle();

    // 1. 触发跨名单冲突：向白名单添加与黑名单同名的 gore，选「保留黑名单」放弃写入
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_allow_tag_input')),
      'gore',
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_allow_tag_add_btn')));
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('ptilo_tag_conflict_dialog')), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('ptilo_tag_conflict_left_btn')));
    await tester.pumpAndSettle();

    expect(controller.allowTagRules, isEmpty);
    expect(controller.mutedTags, contains('gore'));

    // 2. 再次提交 gore，选「改用白名单」替换黑名单
    await tester.tap(find.byKey(const ValueKey('ptilo_allow_tag_add_btn')));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('ptilo_tag_conflict_dialog')), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('ptilo_tag_conflict_right_btn')));
    await tester.pumpAndSettle();

    expect(controller.mutedTags, isNot(contains('gore')));
    expect(controller.allowTagRules.map((r) => r.tagName), ['gore']);
    expect(find.byKey(const ValueKey('ptilo_allow_tag_chip_gore')), findsOneWidget);

    // 3. 开启正则开关添加白名单正则规则，并点击芯片切换启用状态
    await tester.tap(find.byKey(const ValueKey('ptilo_allow_tag_regex_toggle')));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_allow_tag_input')),
      '^arknights_.*',
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_allow_tag_add_btn')));
    await tester.pumpAndSettle();

    expect(
      controller.allowTagRules.any(
        (r) => r.tagName == '^arknights_.*' && r.isRegex && r.enabled,
      ),
      isTrue,
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_allow_tag_chip_^arknights_.*')),
    );
    await tester.pumpAndSettle();
    expect(
      controller.allowTagRules
          .firstWhere((r) => r.tagName == '^arknights_.*')
          .enabled,
      isFalse,
    );
    expect(tester.takeException(), isNull);
  });
}
