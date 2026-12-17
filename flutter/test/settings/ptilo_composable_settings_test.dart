import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_composable_setting_widgets.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_cards_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

final class _StatefulBoardsTransport implements PtiloCoreTransport {
  _StatefulBoardsTransport() : _inner = LoopbackPtiloTransport();

  final LoopbackPtiloTransport _inner;
  String _boardsJson = '{"widgetBoards":{}}';

  @override
  String get transportName => _inner.transportName;

  @override
  bool get isConnected => _inner.isConnected;

  @override
  Future<void> connect() => _inner.connect();

  @override
  Future<void> disconnect() => _inner.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'sync.widget_boards.import') {
      final raw = params['json'] as String?;
      if (raw != null && raw.trim().isNotEmpty) {
        _boardsJson = raw;
      }
      return PtiloBridgeResponse(
        id: 'boards_imp',
        ok: true,
        result: {
          'ok': true,
          'data': {'widgetBoardCount': 1},
        },
      );
    }
    if (method == 'sync.widget_boards.export') {
      return PtiloBridgeResponse(
        id: 'boards_exp',
        ok: true,
        result: {
          'ok': true,
          'data': {'json': _boardsJson},
        },
      );
    }
    return _inner.invoke(method, params);
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('真实卡片锚点、动态看板 Map 与子页面顶部看板 (ADR-0029)', () {
    testWidgets('PtiloOverlayArtworkCard 在信息流关闭标题时不渲染占位；在预览台关闭标题时渲染虚线占位', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(1200, 900);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final client = PtiloCoreClient(transport: _StatefulBoardsTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        store.dispose();
        controller.dispose();
      });

      await store.setValue('cards.cardShowTitle', false);

      // 1. 非预览态（真实信息流场景）：关闭标题后标题消失，且不渲染预览虚线占位
      await tester.pumpWidget(
        MaterialApp(
          builder: (_, child) => TranslationProvider(child: child!),
          home: Scaffold(
            body: Center(
              child: PtiloRealArtworkPreviewCard(
                store: store,
                infoStyle: PtiloCardInfoStyle.below,
                aspectMode: PtiloCardAspectMode.masonry,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(PtiloOverlayArtworkCard), findsOneWidget);
      expect(find.text(ptiloSamplePreviewArtwork.title), findsNothing);
      final hiddenTitle = find.descendant(
        of: find.byType(PtiloOverlayArtworkCard),
        matching: find.byWidgetPredicate((w) => w is Text &&
            w.data == t.ptilo.show_artwork_title &&
            w.style?.decoration == TextDecoration.lineThrough),
      );
      expect(hiddenTitle, findsNothing);

      // 2. 实时预览舞台内：直接复用 PtiloOverlayArtworkCard，关闭标题后展示虚线占位以维持引线锚点
      await tester.pumpWidget(
        MaterialApp(
          builder: (_, child) => TranslationProvider(child: child!),
          home: Scaffold(
            body: SingleChildScrollView(
              child: PtiloCardsLiveStage(
                controller: controller,
                settingsStore: store,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(PtiloOverlayArtworkCard), findsOneWidget);
      expect(hiddenTitle, findsOneWidget);
    });

    test('PtiloSettingsStore 动态看板 Map 支持固定设置项、展示形态与未知子页面看板往返持久化', () async {
      final transport = _StatefulBoardsTransport();
      final client = PtiloCoreClient(transport: transport);
      final store1 = PtiloSettingsStore(client: client);
      addTearDown(store1.dispose);

      await store1.pinWidgetToBoard(
        'me',
        const PtiloMeWidgetPlacement(
          id: 'setting:cards.title',
          span: WidgetSpan(cols: 2, rows: 1),
          presentation: WidgetPresentation.native,
        ),
      );
      await store1.pinWidgetToBoard(
        'me',
        const PtiloMeWidgetPlacement(
          id: VenireSettingEntry.recentSettingsWidgetId,
          span: WidgetSpan(cols: 2, rows: 2),
        ),
      );
      await store1.pinWidgetToBoard(
        'pageTop.library',
        const PtiloMeWidgetPlacement(
          id: 'setting:network.direct_connect',
          span: WidgetSpan(cols: 2, rows: 1),
          presentation: WidgetPresentation.widget,
        ),
      );

      // 重新构造 store 从持久化快照恢复，验证所有内置 + 动态看板与 presentation 完整保留
      final store2 = PtiloSettingsStore(client: client);
      addTearDown(store2.dispose);
      await store2.hydrate();

      final pinnedOnMe = store2.mePlacements.firstWhere(
        (p) => p.id == 'setting:cards.title',
      );
      expect(pinnedOnMe.presentation, WidgetPresentation.native);
      expect(
        store2.mePlacements.any(
          (p) => p.id == VenireSettingEntry.recentSettingsWidgetId,
        ),
        isTrue,
      );

      final libraryTop = store2.boardPlacements('pageTop.library');
      expect(libraryTop, hasLength(1));
      expect(libraryTop.single.id, 'setting:network.direct_connect');
      expect(libraryTop.single.presentation, WidgetPresentation.widget);
    });

    testWidgets('PtiloPageTopWidgetBoard 为空时不占高度，固定设置后渲染对应小组件', (tester) async {
      tester.view.physicalSize = const Size(1000, 800);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final client = PtiloCoreClient(transport: _StatefulBoardsTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        store.dispose();
        controller.dispose();
      });

      await tester.pumpWidget(
        MaterialApp(
          builder: (_, child) => TranslationProvider(child: child!),
          home: Scaffold(
            body: PtiloPageTopWidgetBoard(
              pageId: 'library',
              store: store,
              controller: controller,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 未固定任何设置时，高度为 0
      expect(
        tester.getSize(find.byType(PtiloPageTopWidgetBoard)).height,
        equals(0.0),
      );

      // 固定一个设置小组件后自动展开渲染 VenireSettingWidget
      await store.pinWidgetToBoard(
        'pageTop.library',
        const PtiloMeWidgetPlacement(
          id: 'setting:network.direct_connect',
          span: WidgetSpan(cols: 2, rows: 1),
          presentation: WidgetPresentation.widget,
        ),
      );
      await tester.pumpAndSettle();

      expect(
        tester.getSize(find.byType(PtiloPageTopWidgetBoard)).height,
        greaterThan(0.0),
      );
      expect(find.byType(VenireSettingWidget), findsOneWidget);
      expect(find.descendant(of: find.byType(VenireSettingWidget), matching: find.text('直连加速')), findsNWidgets(2));
    });
  });

  testWidgets('图层拆解自动显示真实 Ptilo 卡片锚点片段', (tester) async {
    tester.view.physicalSize = const Size(1280, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      MaterialApp(
          builder: (_, child) => TranslationProvider(child: child!),
        home: Scaffold(
          body: SingleChildScrollView(
            child: PtiloCardsLiveStage(
              controller: controller,
              settingsStore: store,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('venire-preview-mode-canvas')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('venire-preview-layer-toggle')));
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('venire-preview-layer-image-surface')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('venire-preview-layer-image-title')),
      findsOneWidget,
    );
  });
}
