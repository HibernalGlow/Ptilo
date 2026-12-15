import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommend_view.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

Finder _key(String key) => find.byKey(ValueKey(key));

class _FollowingSettings extends PtiloSettingsStore {
  _FollowingSettings({required super.client});

  @override
  String stringValue(String key, String fallback) {
    if (key != kPtiloTopBarCustomizationKey) return fallback;
    return jsonEncode(
      const PtiloTopBarCustomization(
        defaultConfig: PtiloTopBarZoneConfig(
          tabDisplayMode: PtiloTopBarTabMode.selectedOnly,
        ),
      ).toJson(),
    );
  }
}

Future<void> _pump(WidgetTester tester, Widget page, double width) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = Size(width, 890);
  addTearDown(tester.view.resetDevicePixelRatio);
  addTearDown(tester.view.resetPhysicalSize);
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.dark),
        home: VenireExpressiveThemeBridge(
          child: Scaffold(body: VenireResponsiveContainer(child: page)),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void _checkRow(WidgetTester tester, List<Finder> controls) {
  final rects = controls.map(tester.getRect).toList();
  for (var i = 1; i < rects.length; i++) {
    expect(
      rects[i].center.dy,
      closeTo(rects.first.center.dy, 0.5),
      reason: rects.toString(),
    );
    expect(rects[i].left, greaterThanOrEqualTo(rects[i - 1].right));
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('Following aligns the desktop title, lenses and actions', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    await controller.loadFollowingFeed(refresh: true);
    final settings = _FollowingSettings(client: controller.client);
    addTearDown(settings.dispose);
    await _pump(
      tester,
      PtiloFollowingView(
        controller: controller,
        settingsStore: settings,
        onOpenDetail: (_) {},
        onOpenArtist: (_, _) {},
      ),
      662,
    );
    expect(
      tester.getSize(_key('following_lens_0')).width,
      greaterThan(tester.getSize(_key('following_lens_1')).width),
    );
      expect(tester.getTopLeft(_key('following_lens_0')).dy, 6);
      _checkRow(tester, [
        find.text(t.ptilo.following_feed).first,
      _key('following_lens_0'),
      _key('following_lens_2'),
      _key('following_open_recall_btn'),
      _key('following_refresh_btn'),
    ]);
  });

  testWidgets('Recommend keeps one aligned overflow menu across resizes', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    await _pump(
      tester,
      PtiloRecommendView(
        controller: controller,
        onOpenDetail: (_, {page = 0}) {},
        onOpenArtist: (_, _) {},
        onOpenTagSearch: (_) {},
        onOpenRanking: () {},
        onOpenR18: () {},
        onOpenQuickReview: () {},
        onOpenSearch: () {},
        onOpenSettings: () {},
        onOpenLayoutPopover: (_) {},
        desktopMoreMenu: VenireMoreMenuButton(
          key: const ValueKey('desktop_menu'),
          tooltip: t.ptilo.more_actions,
          itemsBuilder: (_) => [
            VenireMoreMenuItem(
              key: const ValueKey('desktop_action'),
              label: 'Desktop action',
              onPressed: () {},
            ),
          ],
        ),
      ),
      615,
    );
    final title = find
        .descendant(
          of: find.byType(PtiloWorkspaceTitleAnchor),
          matching: find.byType(Text),
        )
        .first;
    final tabs = find.byType(PtiloAdaptiveSegmentedTabs<int>);
    for (final width in [615.0, 360.0, 400.0, 650.0]) {
      tester.view.physicalSize = Size(width, 890);
      await tester.pumpAndSettle();
        expect(find.byTooltip(t.ptilo.more_actions), findsOneWidget);
        expect(tester.getTopLeft(_key('desktop_menu')).dy, 6);
      _checkRow(tester, [
        title,
        if (width >= 600) tabs,
        _key('ptilo_recommend_filter_btn'),
        _key('desktop_menu'),
      ]);
      expect(_key('desktop_menu').hitTestable(), findsOneWidget);
    }
    await tester.tap(_key('desktop_menu'));
    await tester.pumpAndSettle();
    expect(_key('desktop_action'), findsOneWidget);
    expect(find.text(t.ptilo.settings), findsOneWidget);
  });
}
