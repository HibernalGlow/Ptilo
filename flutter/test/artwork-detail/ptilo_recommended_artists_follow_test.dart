import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/library/ptilo_recommended_artists_widget.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

const _collapseKey = 'following.recommendedArtistsCollapseFollowed';

PtiloWorkspaceController _seededController() {
  final controller = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
  );
  controller.recommendHistory.feed(PtiloRecommendationType.artist).items = [
    {'id': 11, 'title': '街子まき', 'previewUrl': '', 'works': const <Object?>[]},
    {'id': 22, 'title': '苍崎汐', 'previewUrl': '', 'works': const <Object?>[]},
  ];
  controller.followedArtistIds.add('artist:22');
  return controller;
}

Widget _host({
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore store,
  WidgetChromeMode chromeMode = WidgetChromeMode.minimal,
}) {
  return TranslationProvider(
    child: MaterialApp(
      theme: VenireTheme.build(brightness: Brightness.light),
      home: Scaffold(
        body: Center(
          child: SizedBox(
            width: 920,
            height: 216,
            child: PtiloRecommendedArtistsWidget(
              controller: controller,
              settingsStore: store,
              onOpenDetail: (_) {},
              onOpenArtist: (_, _) {},
              scope: VenireWidgetScope(
                id: 'following_recommended_artists',
                effectiveSpan: WidgetSpan.full4x1,
                declaredSpan: WidgetSpan.full4x1,
                widthDp: 920,
                heightDp: 216,
                surfaceStyle: WidgetSurfaceStyle.borderless,
                chromeMode: chromeMode,
              ),
            ),
          ),
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('推荐画师可快速关注，并可折叠/展开已关注画师', (tester) async {
    final controller = _seededController();
    final store = PtiloSettingsStore(client: controller.client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(_host(controller: controller, store: store));
    await tester.pump();
    expect(tester.takeException(), isNull);

    const follow11 = ValueKey('recommended_artist_follow_artist:11');
    const follow22 = ValueKey('recommended_artist_follow_artist:22');
    const rail = ValueKey('following_recommended_artists_followed_rail');
    const toggle = ValueKey('following_recommended_artists_collapse_toggle');

    // 默认折叠：已关注的画师只出现在紧凑胶囊栏中，未关注画师保留关注按钮。
    expect(find.byKey(rail), findsOneWidget);
    expect(find.byKey(follow11), findsOneWidget);
    expect(find.byKey(follow22), findsNothing);

    // 快捷关注后立即进入已关注胶囊栏。
    await tester.tap(find.byKey(follow11));
    await tester.pump();
    expect(tester.takeException(), isNull);
    expect(controller.followedArtistIds, contains('artist:11'));
    expect(find.byKey(follow11), findsNothing);
    expect(find.byKey(rail), findsOneWidget);

    // 关闭折叠开关：已关注画师回到普通卡片列表，按钮显示已关注。
    await tester.tap(find.byKey(toggle));
    await tester.pump();
    expect(store.boolValue(_collapseKey, true), isFalse);
    expect(find.byKey(rail), findsNothing);
    expect(find.byKey(follow11), findsOneWidget);
    expect(find.byKey(follow22), findsOneWidget);
    expect(find.text('已关注'), findsNWidgets(2));

    // 再次开启折叠：已关注画师重新收进胶囊栏。
    await tester.tap(find.byKey(toggle));
    await tester.pump();
    expect(store.boolValue(_collapseKey, true), isTrue);
    expect(find.byKey(rail), findsOneWidget);
    expect(find.byKey(follow11), findsNothing);
    expect(find.byKey(follow22), findsNothing);
  });

  testWidgets('ambient 标题栏提供折叠开关且不占用内容区', (tester) async {
    final controller = _seededController();
    final store = PtiloSettingsStore(client: controller.client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      _host(
        controller: controller,
        store: store,
        chromeMode: WidgetChromeMode.ambient,
      ),
    );
    await tester.pump();

    expect(tester.takeException(), isNull);
    expect(
      find.byKey(
        const ValueKey('following_recommended_artists_collapse_toggle'),
      ),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('following_recommended_artists_followed_rail')),
      findsOneWidget,
    );
  });
}
