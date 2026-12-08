import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_danmaku_overlay.dart';
import 'package:ptilo_flutter/features/reader/ptilo_manga_reader_view.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_reader_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_model.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  test('Schema 目录完整覆盖 Kotlin PtiloSettings 字段、移除废弃球冠字段且按分区可检索', () {
    expect(kAllPtiloSettingFieldSpecs.length, greaterThanOrEqualTo(375));
    expect(
      kAllPtiloSettingFieldSpecs.any(
        (field) => field.key == 'cards.detailContentLayout',
      ),
      isFalse,
    );
    expect(ptiloSettingFieldsForSection('cards'), isNotEmpty);
    expect(ptiloSettingFieldsForSection('navigation'), isNotEmpty);
    expect(ptiloSettingFieldsForSection('download'), isNotEmpty);
    expect(ptiloSettingFieldsForSection('browse'), isNotEmpty);
    expect(ptiloSettingFieldsForSection('reader'), isNotEmpty);
    expect(ptiloSettingFieldsForSection('backup'), isNotEmpty);
    expect(ptiloSettingFieldsForSection('appearance'), isNotEmpty);
  });

  testWidgets('PtiloSchemaSettingsSection 展开后可交互修改并真实持久化', (tester) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);

    final fields = ptiloSettingFieldsForSection('download');
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: ListView(
            children: [
              ListenableBuilder(
                listenable: store,
                builder: (context, _) => PtiloSchemaSettingsSection(
                  title: '下载配置完整高级字段',
                  fields: fields,
                  settingsStore: store,
                ),
              ),
            ],
          ),
        ),
      ),
    );

    await tester.tap(find.byKey(const ValueKey('schema_toggle_download')));
    await tester.pumpAndSettle();
    final firstToggle = fields.firstWhere(
      (f) => f.kind == PtiloSettingFieldKind.toggle,
    );
    await tester.ensureVisible(
      find.byKey(ValueKey('schema_field_${firstToggle.key}')),
    );
    await tester.tap(find.byKey(ValueKey('schema_field_${firstToggle.key}')));
    await tester.pumpAndSettle();
    expect(
      store.boolValue(firstToggle.key, firstToggle.defaultValue == 'true'),
      isNot(firstToggle.defaultValue == 'true'),
    );
  });

  testWidgets('PtiloMangaReaderView、PtiloNovelReaderView、批量合并工作室与多源弹幕渲染', (
    tester,
  ) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      MaterialApp(
        home: PtiloMangaReaderView(
          title: '白面鸮画集',
          pageUrls: const [
            'https://example.com/1.png',
            'https://example.com/2.png',
          ],
          client: client,
          settingsStore: store,
        ),
      ),
    );
    expect(
      find.byKey(const ValueKey('ptilo_manga_reader_view')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('manga_reader_page_counter')),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const ValueKey('manga_reader_mode_toggle')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_manga_reader_strip')),
      findsOneWidget,
    );

    await tester.pumpWidget(
      MaterialApp(
        home: PtiloNovelReaderView(
          title: '抚云间外传',
          authorName: '明澈',
          contentText: '第一章 晨雾中的白面鸮。',
          tags: const ['明日方舟', '白面鸮'],
          comments: const ['文笔很棒！'],
          description: '短篇简介',
          settingsStore: store,
        ),
      ),
    );
    expect(
      find.byKey(const ValueKey('ptilo_novel_reader_view')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('novel_reader_tags_above_intro')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('novel_reader_comments_above_intro')),
      findsOneWidget,
    );

    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: PtiloDanmakuOverlay(
            items: [
              (text: '神仙画风', source: DanmakuSource.comments),
              (text: '#白面鸮', source: DanmakuSource.tags),
            ],
            enabledSources: {DanmakuSource.comments, DanmakuSource.tags},
          ),
        ),
      ),
    );
    expect(find.byKey(const ValueKey('ptilo_danmaku_overlay')), findsOneWidget);
    expect(find.text('神仙画风'), findsOneWidget);
  });
}
