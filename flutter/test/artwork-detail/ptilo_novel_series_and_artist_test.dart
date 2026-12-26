import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_manga_series_section.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_novel_series_section.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_novel_inspector.dart';
import 'package:ptilo_flutter/features/detail/ptilo_novel_external_open.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_series_workspace_host.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_download_opener.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

PtiloArtworkItem _sampleNovel({
  required String id,
  required String title,
  String artistId = 'artist:42',
  String artistName = '灯塔作者',
  String? seriesTitle = '防波堤物语',
}) {
  return PtiloArtworkItem(
    id: id,
    title: title,
    translatedTitle: title,
    artistId: artistId,
    artistName: artistName,
    translatedArtistName: artistName,
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    mediaType: PtiloMediaLens.novel,
    tags: const ['日常', '短篇'],
    width: 600,
    height: 800,
    pageCount: 1,
    bookmarkCount: 128,
    topColor: const Color(0xFF3A4A3A),
    bottomColor: const Color(0xFF1F2B20),
    seriesTitle: seriesTitle,
    caption: '傍晚六点的防波堤。',
  );
}

Widget _wrapTestApp(Widget child) {
  return TranslationProvider(
    child: VenireShapeScope(
      config: VenireShapeConfig.defaults,
      child: MaterialApp(home: Scaffold(body: child)),
    ),
  );
}

void main() {
  testWidgets('小说详情页系列、关注与作者按钮均可点击触发回调', (tester) async {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);

    var openedSeries = false;
    var toggledFollow = false;
    var openedArtist = false;

    final novel = _sampleNovel(id: 'novel:1001', title: '第一章 黄昏');

    await tester.pumpWidget(
      _wrapTestApp(
        PtiloNovelInspectorPane(
          novel: novel,
          controller: controller,
          presentationStyle: PtiloDetailPresentationStyle.floatingCenter,
          sidebarSide: PtiloDetailSidebarSide.right,
          isPhone: false,
          onChangeStyle: (_, _) {},
          onStartReading: () {},
          onOpenArtist: () => openedArtist = true,
          onOpenSeries: () => openedSeries = true,
          onToggleFollow: () => toggledFollow = true,
          onTapTag: (_) {},
          onToggleBookmark: () {},
          onClose: () {},
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('ptilo_novel_series_btn')), findsOneWidget);
    expect(find.textContaining('系列 · 《防波堤物语》'), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('ptilo_novel_series_btn')));
    await tester.tap(find.byKey(const ValueKey('ptilo_novel_follow_btn')));
    await tester.tap(find.byKey(const ValueKey('ptilo_novel_artist_btn')));
    await tester.pump();

    expect(openedSeries, isTrue);
    expect(toggledFollow, isTrue);
    expect(openedArtist, isTrue);
  });

  testWidgets('小说系列工作区自动合并同画师缓存章节并支持正倒序与直达阅读', (tester) async {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);

    controller.artistNovelsCache['artist:42'] = [
      _sampleNovel(id: 'novel:1001', title: '第一章 黄昏'),
      _sampleNovel(id: 'novel:1002', title: '第二章 潮汐'),
      _sampleNovel(
        id: 'novel:2001',
        title: '另一系列的番外',
        seriesTitle: '其他系列',
      ),
    ];

    PtiloNovelSeriesChapter? opened;

    await tester.pumpWidget(
      _wrapTestApp(
        PtiloNovelSeriesWorkspaceHost(
          controller: controller,
          seriesTitle: '防波堤物语',
          artistId: 'artist:42',
          authorName: '灯塔作者',
          currentNovelId: 'novel:1001',
          initialChapters: const [
            PtiloNovelSeriesChapter(
              novelId: 'novel:1001',
              title: '第一章 黄昏',
              authorName: '灯塔作者',
              textLength: 2400,
              seriesTitle: '防波堤物语',
            ),
          ],
          onOpenChapter: (ch) => opened = ch,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('共 2 章'), findsOneWidget);
    expect(find.text('第一章 黄昏'), findsOneWidget);
    expect(find.text('第二章 潮汐'), findsOneWidget);
    expect(find.text('另一系列的番外'), findsNothing);

    await tester.tap(find.byKey(const ValueKey('novel_series_toggle_order_btn')));
    await tester.pumpAndSettle();
    expect(find.text('倒序'), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('novel_series_read_latest_btn')));
    await tester.pumpAndSettle();
    expect(opened?.novelId, 'novel:1002');
  });

  testWidgets('画师工作区小说系列横滑书架与条目系列胶囊可打开系列工作区', (tester) async {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);

    final novels = [
      _sampleNovel(id: 'novel:1001', title: '第一章 黄昏'),
      _sampleNovel(id: 'novel:1002', title: '第二章 潮汐'),
    ];
    controller.artistNovelsCache['artist:42'] = novels;

    await tester.pumpWidget(
      _wrapTestApp(
        Builder(
          builder: (context) => CustomScrollView(
            slivers: [
              ...buildPtiloArtistNovelSeriesSlivers(
                context,
                controller: controller,
                artistId: 'artist:42',
                authorName: '灯塔作者',
                novels: novels,
              ),
              SliverToBoxAdapter(
                child: PtiloArtistExpressiveNovelTile(
                  controller: controller,
                  artistId: 'artist:42',
                  authorName: '灯塔作者',
                  novel: novels.first,
                  allNovels: novels,
                ),
              ),
            ],
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('小说系列'), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_artist_novel_series_0')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_artist_novel_series_pill_novel:1001')),
      findsOneWidget,
    );

    await tester.tap(find.byKey(const ValueKey('ptilo_artist_novel_series_0')));
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('ptilo_novel_series_workspace_host')),
      findsOneWidget,
    );
    expect(find.text('第二章 潮汐'), findsOneWidget);
  });

  testWidgets('漫画详情系列胶囊、漫画系列工作区与画师漫画系列书架均可完整联动', (tester) async {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);

    PtiloArtworkItem sampleManga(String id, String title, {int pages = 12}) =>
        PtiloArtworkItem(
          id: id,
          title: title,
          translatedTitle: title,
          artistId: 'artist:99',
          artistName: '漫画画师',
          translatedArtistName: '漫画画师',
          artistStatus: const ArtistStatusSnapshot(
            state: ArtistRelationshipState.neutral,
          ),
          mediaType: PtiloMediaLens.manga,
          tags: const ['漫画'],
          width: 800,
          height: 1200,
          pageCount: pages,
          bookmarkCount: 320,
          topColor: const Color(0xFF334455),
          bottomColor: const Color(0xFF1A2230),
          seriesTitle: '海风连载',
        );

    final ep1 = sampleManga('5001', '第 1 话 启程', pages: 16);
    final ep2 = sampleManga('5002', '第 2 话 归航', pages: 20);
    controller.artistMangaCache['artist:99'] = [ep1, ep2];

    var openedSeriesFromDetail = false;
    await tester.pumpWidget(
      _wrapTestApp(
        PtiloDetailIdentityActionCard(
          artwork: ep1,
          controller: controller,
          isBookmarked: false,
          isKept: false,
          isFollowed: false,
          seriesTitle: ep1.seriesTitle,
          onOpenSeries: () => openedSeriesFromDetail = true,
          onOpenArtist: () {},
          onToggleFollow: () {},
          onDownload: () {},
          onToggleBookmark: () {},
          onToggleKeep: () {},
          onOpenReader: () {},
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('ptilo_illust_series_btn')), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('ptilo_illust_series_btn')));
    await tester.pump();
    expect(openedSeriesFromDetail, isTrue);

    PtiloReaderWorks? handedOff;
    await tester.pumpWidget(
      _wrapTestApp(
        Builder(
          builder: (context) => CustomScrollView(
            slivers: buildPtiloArtistMangaSeriesSlivers(
              context,
              controller: controller,
              workspaceId: 'ws_artist_99',
              artistId: 'artist:99',
              authorName: '漫画画师',
              works: [ep1, ep2],
              onHandoffWorks: (w) => handedOff = w,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('漫画系列'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('ptilo_artist_manga_series_0')));
    await tester.pumpAndSettle();

    final host = find.byKey(const ValueKey('ptilo_manga_series_workspace_host'));
    expect(host, findsOneWidget);
    expect(
      find.descendant(of: host, matching: find.text('共 2 话')),
      findsOneWidget,
    );
    expect(
      find.descendant(of: host, matching: find.text('共 36 页')),
      findsOneWidget,
    );

    await tester.tap(
      find.byKey(const ValueKey('manga_series_handoff_rossi_btn')),
    );
    await tester.pumpAndSettle();
    expect(handedOff?.title, '海风连载');
    expect((await handedOff!.at(0))?.id, '5001');
    expect((await handedOff!.at(1))?.id, '5002');
  });

  testWidgets('小说详情页在窄侧栏宽度下自动折叠为单列且开始阅读按钮不竖排换行', (tester) async {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);

    final novel = _sampleNovel(
      id: 'novel:29840123',
      title: '这是一段很长的轻小说标题用于验证窄侧栏下的封面与元信息排布不会挤压变形',
    );

    for (final width in [420.0, 280.0]) {
      await tester.pumpWidget(
        _wrapTestApp(
          Center(
            child: SizedBox(
              width: width,
              height: 820,
              child: PtiloNovelInspectorPane(
                novel: novel,
                controller: controller,
                presentationStyle: PtiloDetailPresentationStyle.sidePanel,
                sidebarSide: PtiloDetailSidebarSide.right,
                isPhone: false,
                onChangeStyle: (_, _) {},
                onStartReading: () {},
                onOpenArtist: () {},
                onOpenSeries: () {},
                onToggleFollow: () {},
                onTapTag: (_) {},
                onToggleBookmark: () {},
                onClose: () {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      final startBtnRect = tester.getRect(
        find.byKey(const ValueKey('ptilo_novel_start_reading_btn')),
      );
      final startTextRect = tester.getRect(find.text('开始阅读'));
      expect(startTextRect.height, lessThan(26));
      expect(startBtnRect.height, lessThanOrEqualTo(44));

      final commentsRect = tester.getRect(
        find.byType(PtiloDetailCommentsBentoCard),
      );
      expect(commentsRect.top, greaterThan(startBtnRect.bottom));
    }
  });

  testWidgets('小说详情页支持桌面端系统默认/指定程序打开及移动端系统选择器打开', (tester) async {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);
    final settingsStore = PtiloSettingsStore(client: controller.client);
    addTearDown(settingsStore.dispose);
    await settingsStore.hydrate();

    final novel = _sampleNovel(id: 'novel:8801', title: '防波堤夜话');
    controller.novelReadCache['novel:8801'] = const PtiloNovelRead(
      id: 8801,
      title: '防波堤夜话',
      authorName: '灯塔作者',
      text: '海风吹过旧堤岸，灯火在远方闪烁。',
      seriesTitle: '防波堤物语',
    );

    final launched = <({String filePath, String mimeType, String? programPath, bool useChooser})>[];
    final webOpened = <({String id, String? programPath})>[];

    // 1. 桌面端模式：系统默认程序、选择并记住指定程序、浏览器打开原网页
    await tester.pumpWidget(
      _wrapTestApp(
        Center(
          child: PtiloNovelExternalOpenButton(
            novel: novel,
            controller: controller,
            settingsStore: settingsStore,
            supportsCustomProgramPath: true,
            programPicker: () async => '/Applications/TextEdit.app',
            fileLauncher: ({
              required filePath,
              required mimeType,
              programPath,
              required useChooser,
            }) async {
              launched.add((
                filePath: filePath,
                mimeType: mimeType,
                programPath: programPath,
                useChooser: useChooser,
              ));
              return const PtiloOpenOutcome.ok();
            },
            webLauncher: ({required novel, programPath}) async {
              webOpened.add((id: novel.id, programPath: programPath));
              return true;
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('ptilo_novel_external_open_btn')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_novel_external_open_default')));
    await tester.pump(const Duration(milliseconds: 300));
    await tester.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 50)));
    await tester.pumpAndSettle();

    expect(launched.length, 1);
    expect(launched.first.mimeType, 'text/plain');
    expect(launched.first.programPath, isNull);
    expect(launched.first.useChooser, isFalse);
    final written = File(launched.first.filePath).readAsStringSync();
    expect(written, contains('防波堤夜话'));
    expect(written, contains('作者：灯塔作者'));
    expect(written, contains('系列：防波堤物语'));
    expect(written, contains('海风吹过旧堤岸'));

    // 选择指定程序并记住
    await tester.tap(find.byKey(const ValueKey('ptilo_novel_external_open_btn')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_novel_external_pick_program')));
    await tester.pump(const Duration(milliseconds: 300));
    await tester.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 50)));
    await tester.pumpAndSettle();

    expect(launched.length, 2);
    expect(launched.last.programPath, '/Applications/TextEdit.app');
    expect(
      settingsStore.stringValue(kPtiloExternalNovelProgramSettingKey, ''),
      '/Applications/TextEdit.app',
    );

    // 再次打开菜单时显示已记住程序与原网页项
    await tester.tap(find.byKey(const ValueKey('ptilo_novel_external_open_btn')));
    await tester.pumpAndSettle();
    expect(find.text('用指定程序打开 (TextEdit)'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('ptilo_novel_external_open_web')));
    await tester.pumpAndSettle();
    expect(webOpened.length, 1);
    expect(webOpened.first.id, 'novel:8801');

    // 2. 移动端模式：提供系统应用选择器打开
    await tester.pumpWidget(
      _wrapTestApp(
        Center(
          child: PtiloNovelExternalOpenButton(
            novel: novel,
            controller: controller,
            settingsStore: settingsStore,
            supportsCustomProgramPath: false,
            fileLauncher: ({
              required filePath,
              required mimeType,
              programPath,
              required useChooser,
            }) async {
              launched.add((
                filePath: filePath,
                mimeType: mimeType,
                programPath: programPath,
                useChooser: useChooser,
              ));
              return const PtiloOpenOutcome.ok();
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('ptilo_novel_external_open_btn')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_novel_external_open_chooser')),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_novel_external_open_chooser')));
    await tester.pump(const Duration(milliseconds: 300));
    await tester.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 50)));
    await tester.pumpAndSettle();
    expect(launched.last.useChooser, isTrue);
  });
}
