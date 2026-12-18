import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_view.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommend_view.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_board_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

Finder _key(String value) => find.byKey(ValueKey(value));

Finder _face(Finder control) =>
    find.descendant(of: control, matching: find.byType(Material)).first;

Finder _icon(Finder control) =>
    find.descendant(
      of: control,
      matching: find.byWidgetPredicate((w) => w is GlyphIcon || w is Icon),
    ).first;

Future<void> _pumpSurface(
  WidgetTester tester,
  Widget surface, {
  required double width,
  double textScale = 1,
}) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = Size(width, 844);
  addTearDown(tester.view.resetDevicePixelRatio);
  addTearDown(tester.view.resetPhysicalSize);
  await tester.pumpWidget(
    MaterialApp(
      theme: VenireTheme.build(brightness: Brightness.light),
      builder: (context, child) => MediaQuery.withClampedTextScaling(
        minScaleFactor: textScale,
        maxScaleFactor: textScale,
        child: child!,
      ),
      home: Scaffold(body: surface),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  for (final (width, titleSize) in [(360.0, 16.0), (1024.0, 22.0)]) {
    testWidgets('Quick Review: CMP face, glyph and target at $width', (
      tester,
    ) async {
      final controller = QuickReviewController();
      addTearDown(controller.dispose);
      var presentationToggles = 0;
      await _pumpSurface(
        tester,
        PtiloQuickReviewPage(
          artworks: const [],
          controller: controller,
          currentIndex: 0,
          onAdvanceIndex: (_) {},
          hasAccount: false,
          sourceLabel: 'Recent activity',
          onTogglePresentation: () => presentationToggles++,
        ),
        width: width,
      );
      final settings = _key('quick_review_settings');
      final presentation = _key('quick_review_presentation_toggle');
      for (final (button, glyphSize) in [
        (_key('quick_review_undo'), 20.0),
        (settings, 18.0),
        (presentation, 20.0),
      ]) {
        expect(tester.getSize(button), const Size.square(48));
        expect(tester.getSize(_face(button)), const Size.square(48));
        expect(tester.getSize(_icon(button)), Size.square(glyphSize));
      }
      final header = _key('quick_review_header');
      final title = tester.widget<Text>(
        find.descendant(of: header, matching: find.text(t.ptilo.quick_review)),
      );
      expect(title.style!.fontSize, titleSize);
      expect(title.style!.fontWeight, FontWeight.w900);
      expect(
        tester.getSemantics(presentation).tooltip,
        t.ptilo.open_review_in_bubble,
      );

      // The two header actions remain reachable in keyboard order.
      await tester.sendKeyEvent(LogicalKeyboardKey.tab);
      await tester.sendKeyEvent(LogicalKeyboardKey.tab);
      await tester.sendKeyEvent(LogicalKeyboardKey.enter);
      expect(presentationToggles, 1);

      final target = tester.getRect(presentation);
      await tester.tapAt(target.centerLeft + const Offset(2, 0));
      expect(presentationToggles, 2);
      expect(tester.takeException(), isNull);
    });
  }

  for (final (width, compact, height) in [
    (320.0, true, 46.0),
    (900.0, false, 48.0),
  ]) {
    testWidgets('Search: keep CMP faces and enlarge hit targets at $width', (
      tester,
    ) async {
      final controller = PtiloWorkspaceController();
      final query = TextEditingController(text: 'Pixiv');
      addTearDown(controller.dispose);
      addTearDown(query.dispose);
      var cleared = 0;
      var submitted = 0;
      await _pumpSurface(
        tester,
        PtiloSearchBar(
          controller: controller,
          queryTextController: query,
          searchType: PtiloSearchType.keyword,
          searchMode: 0,
          isCompact: compact,
          isLoading: false,
          chips: const [],
          smartSuggestions: const [],
          onSearchTypeChange: (_) {},
          onDraftChanged: (_) {},
          onClear: () => cleared++,
          onSubmit: () => submitted++,
          onRemoveChip: (_) {},
          onSelectAutocomplete: (_) {},
          onAppendAutocomplete: (_) {},
          onSelectSmartSuggestion: (_) {},
          trailingAccessory: const SizedBox(width: 44),
        ),
        width: width,
      );
      final submit = _key('ptilo_search_submit_btn');
      final searchInput = _key('ptilo_search_input');
      final clear = find.descendant(
        of: searchInput,
        matching: find.byWidgetPredicate(
          (w) => w.runtimeType.toString() == 'IconButton',
        ),
      );
      final clearGlyph = find
          .descendant(
            of: clear,
            matching: find.byWidgetPredicate(
              (w) => w.runtimeType.toString() == 'GlyphIcon',
            ),
          )
          .first;
      expect(tester.getSize(_key('ptilo_search_bar_face')).height, height);
      expect(tester.getSize(_face(submit)).height, 34);
      expect(tester.getSize(submit).height, height);
      // prism_ui SearchField (iOS 27 style): built-in clear button, 49 dp hit
      // area as tall as the input, 24 dp glyph, no Material face.
      final inputHeight = compact ? 40.0 : 42.0;
      expect(clear, findsOneWidget);
      expect(tester.getSize(searchInput).height, inputHeight);
      expect(tester.getSize(clear), Size(49, inputHeight));
      expect(tester.getSize(clearGlyph), const Size.square(24));
      final field = find.descendant(
        of: searchInput,
        matching: find.byWidgetPredicate(
          (w) => w.runtimeType.toString() == 'TextField',
        ),
      );
      expect(
        ((tester.widget(field) as dynamic).style as TextStyle?)?.fontSize,
        17,
      );
      final text = find.descendant(
        of: submit,
        matching: find.text(t.ptilo.search),
      );
      final labelStyle = DefaultTextStyle.of(tester.element(text)).style;
      expect(labelStyle.fontSize, 14);
      expect(labelStyle.fontWeight, FontWeight.w600);

      await tester.tapAt(tester.getRect(submit).topCenter + const Offset(0, 2));
      await tester.tapAt(
        tester.getRect(clear).bottomCenter - const Offset(0, 2),
      );
      expect(submitted, 1);
      expect(cleared, 1);
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('Media scope keeps its 32 dp face and working 48 dp target', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    Widget scope = ListenableBuilder(
      listenable: controller,
      builder: (_, _) => PtiloSearchSourceScopeStrip(
        controller: controller,
        showExternalOverview: false,
        onOpenTagWorkspace: () {},
        onOpenSubscriptions: () {},
      ),
    );
    await _pumpSurface(tester, scope, width: 360);
    final all = _key('ptilo_search_media_all');
    final illust = _key('ptilo_search_media_illust');
    expect(tester.getSize(_face(all)).height, 32);
    expect(tester.getSize(_face(illust)).height, 32);
    expect(tester.getSize(all).height, 48);
    expect(tester.getSize(illust).height, 48);
    final filter = tester.widget<FilterChip>(illust);
    expect(filter.labelStyle!.fontSize, 12);
    expect(filter.labelStyle!.fontWeight, FontWeight.w600);
    expect(tester.widget<FilterChip>(all).selected, isTrue);
    await tester.tapAt(tester.getRect(illust).topCenter + const Offset(0, 2));
    await tester.pumpAndSettle();
    expect(controller.searchMediaType, PtiloMediaLens.illust);
    expect(tester.widget<FilterChip>(illust).selected, isTrue);

    await _pumpSurface(tester, scope, width: 360, textScale: 2);
    expect(tester.getSize(illust).height, greaterThanOrEqualTo(48));
    expect(tester.takeException(), isNull);
  });

  Future<void> pumpExpressive(
    WidgetTester tester,
    Widget surface, {
    required double width,
    TargetPlatform platform = TargetPlatform.macOS,
  }) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = Size(width, 844);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ).copyWith(platform: platform),
        home: VenireExpressiveThemeBridge(
          child: Scaffold(body: VenireResponsiveContainer(child: surface)),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  for (final platform in [TargetPlatform.macOS, TargetPlatform.android]) {
    testWidgets(
      'CMP tabs and action squares match 40dp / 44dp / 36dp on $platform',
      (tester) async {
        await pumpExpressive(
          tester,
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              SizedBox(
                width: 372,
                child: PtiloDiscoverSegments(
                  selectedIndex: 0,
                  onChanged: (_) {},
                ),
              ),
              Row(
                children: [
                  PtiloStandaloneIconSquare(
                    key: const ValueKey('test_action_44'),
                    vectorIcon: PtiloVectorIconData.search,
                    onTap: () {},
                  ),
                  PtiloStandaloneIconSquare(
                    key: const ValueKey('test_action_44_long'),
                    vectorIcon: PtiloVectorIconData.listView,
                    onTap: () {},
                    onLongPress: () {},
                  ),
                  PtiloStandaloneIconSquare(
                    key: const ValueKey('test_topbar_36'),
                    vectorIcon: PtiloVectorIconData.settings,
                    size: kPtiloTopBarActionSize,
                    onTap: () {},
                  ),
                ],
              ),
            ],
          ),
          width: 400,
          platform: platform,
        );

        final segments = find.byType(PtiloDiscoverSegments);
        expect(tester.getSize(segments).height, 40.0);
        final recLabel = find
            .descendant(of: segments, matching: find.text(t.ptilo.recommended))
            .hitTestable()
            .first;
        expect(
          DefaultTextStyle.of(tester.element(recLabel)).style.fontSize,
          // 跟随设计系统 ConnectedButtonSize.s 档字号（dcbdc9a 起为 13）。
          ConnectedButtonSize.s.fontSize,
        );
        final segIcon = tester.widget<PtiloVectorIcon>(
          find
              .descendant(of: segments, matching: find.byType(PtiloVectorIcon))
              .first,
        );
        expect(segIcon.size, 18.0);

        for (final k in ['test_action_44', 'test_action_44_long']) {
          final finder = _key(k);
          expect(tester.getSize(finder), const Size.square(44));
          final icon = tester.widget<PtiloVectorIcon>(
            find.descendant(of: finder, matching: find.byType(PtiloVectorIcon)),
          );
          expect(icon.size, 20.0);
        }

        final topbar = _key('test_topbar_36');
        expect(tester.getSize(topbar), const Size.square(36));
        final topbarIcon = tester.widget<PtiloVectorIcon>(
          find.descendant(of: topbar, matching: find.byType(PtiloVectorIcon)),
        );
        expect(topbarIcon.size, 18.0);
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'PtiloRecommendView uses 40dp segments and 44dp actions at 1280px',
    (tester) async {
      final controller = PtiloWorkspaceController();
      addTearDown(controller.dispose);
      await pumpExpressive(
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
        ),
        width: 1280,
      );
      expect(tester.getSize(_key('ptilo_recommend_segments')).height, 40.0);
      expect(
        tester.getSize(_key('ptilo_recommend_r18_toggle')),
        const Size.square(44),
      );
      expect(tester.takeException(), isNull);
    },
  );

  for (final (width, expectCompactSquare) in [(390.0, true), (960.0, false)]) {
    testWidgets(
      'PtiloFollowingView keeps 40dp tabs and 44dp layout toggle at $width',
      (tester) async {
        final controller = PtiloWorkspaceController();
        addTearDown(controller.dispose);
        await controller.loadFollowingFeed(refresh: true);
        await pumpExpressive(
          tester,
          PtiloFollowingView(
            controller: controller,
            onOpenDetail: (_) {},
            onOpenArtist: (_, _) {},
          ),
          width: width,
        );
        expect(tester.getSize(_key('following_lens_0')).height, 40.0);
        // 关注范围 tab 已合并进筛选抽屉，页面上只保留单个筛选按钮。
        expect(_key('following_filter_button'), findsOneWidget);
        expect(_key('following_restrict_all'), findsNothing);
        final layoutSize = tester.getSize(_key('following_layout_mode_toggle'));
        if (expectCompactSquare) {
          expect(layoutSize, const Size.square(44));
        } else {
          expect(layoutSize.height, 44.0);
        }
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'PtiloSearchBarWidgetCard fits 40dp mode tabs and filter chip at 360px',
    (tester) async {
      final controller = PtiloWorkspaceController();
      final query = TextEditingController();
      addTearDown(controller.dispose);
      addTearDown(query.dispose);
      await pumpExpressive(
        tester,
        PtiloSearchBarWidgetCard(
          controller: controller,
          queryTextController: query,
          searchType: PtiloSearchType.smart,
          searchMode: 0,
          isCompact: true,
          chips: const [],
          smartSuggestions: const [],
          activeFilterCount: 2,
          onSearchTypeChange: (_) {},
          onSearchModeChange: (_) {},
          onDraftChanged: (_) {},
          onClear: () {},
          onSubmit: () {},
          onRemoveChip: (_) {},
          onSelectAutocomplete: (_) {},
          onAppendAutocomplete: (_) {},
          onSelectSmartSuggestion: (_) {},
          onOpenFilter: () {},
        ),
        width: 360,
      );
      expect(tester.getSize(find.byType(PtiloSearchModeTabs)).height, 40.0);
      expect(
        tester.getSize(_key('ptilo_search_filter_sheet_btn')).height,
        40.0,
      );
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'PtiloDiscoverView keeps 44dp header squares and 36dp topbar settings at 400px',
    (tester) async {
      final controller = PtiloWorkspaceController();
      addTearDown(controller.dispose);
      await pumpExpressive(
        tester,
        PtiloDiscoverView(
          controller: controller,
          onOpenDetail: (_, {page = 0}) {},
          onOpenArtist: (_, _) {},
          onOpenTagSearch: (_) {},
          onOpenRecommend: () {},
          onOpenRanking: () {},
          onOpenSearch: () {},
          onOpenQuickReview: () {},
          onOpenSettings: () {},
          onOpenLayoutPopover: (_) {},
        ),
        width: 400,
        platform: TargetPlatform.android,
      );
      expect(
        tester.getSize(_key('ptilo_discover_search_button')),
        const Size.square(44),
      );
      expect(
        tester.getSize(_key('ptilo_discover_reorder_btn')),
        const Size.square(44),
      );
      expect(
        tester.getSize(_key('ptilo_mobile_settings_button')),
        const Size.square(36),
      );
      expect(tester.takeException(), isNull);
    },
  );
}
