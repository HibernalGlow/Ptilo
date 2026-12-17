import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_sections.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

Widget _wrapTestApp(Widget child, {Size size = const Size(1280, 800)}) {
  return TranslationProvider(child: MaterialApp(
    theme: VenireTheme.build(
      brightness: Brightness.light,
      preset: VenirePalettePreset.ptiloSage,
    ),
    home: MediaQuery(
      data: MediaQueryData(size: size),
      child: Scaffold(body: child),
    ),
  ));
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets(
    'GAP-TAG-001 & GAP-TAG-004: detail Bento tag card opens menu on tap, supports multi-select & collapse, routes menu search distinctly',
    (tester) async {
      String? directTapped;
      String? menuSearched;
      final favs = <String>{};

      await tester.pumpWidget(
        _wrapTestApp(
          StatefulBuilder(
            builder: (context, setState) => PtiloDetailTagsBentoCard(
              tags: const ['白面鸮', '厚涂', '风景'],
              favoriteTags: favs,
              onTapTag: (t) => directTapped = t,
              onSearchTagFromMenu: (t) => menuSearched = t,
              onToggleFavoriteTag: (t) => setState(() {
                if (!favs.remove(t)) favs.add(t);
              }),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Single tap opens tag action menu -> search routes to onSearchTagFromMenu
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_白面鸮')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_tag_menu_search')),
        findsOneWidget,
      );
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_menu_search')));
      await tester.pumpAndSettle();
      expect(menuSearched, '白面鸮');
      expect(directTapped, isNull);

      // Multi-select mode toggles selection and reveals batch bar
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_multiselect_pill')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_白面鸮')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_厚涂')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_batch_bar')),
        findsOneWidget,
      );
      expect(find.text('2/3'), findsOneWidget);

      // Collapse pill hides tags
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_collapse_pill')),
      );
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('ptilo_tag_region_白面鸮')), findsNothing);
    },
  );

  testWidgets('tag chips show the translation origin badge', (tester) async {
    await tester.pumpWidget(
      _wrapTestApp(
        PtiloDetailTranslationScope(
          workKey: 'origin-demo',
          client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
          texts: const [],
          target: 'zh-CN',
          bilingual: true,
          tagTranslations: const {'タグ': 'Tag', '初音ミク': '初音未来'},
          tagOrigins: const {
            'タグ': PtiloTagTranslationOrigin.official(),
            '初音ミク': PtiloTagTranslationOrigin.dictionary('curated_community'),
          },
          child: PtiloDetailTagsBentoCard(
            tags: const ['タグ', '初音ミク', '素のタグ'],
            onTapTag: (_) {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('ptilo_tag_origin_official')),
      findsOneWidget,
    );
    expect(
      find.byKey(
        const ValueKey('ptilo_tag_origin_dictionary_curated_community'),
      ),
      findsOneWidget,
    );
    expect(find.byIcon(Icons.menu_book_rounded), findsOneWidget);
    expect(find.byIcon(Icons.verified_rounded), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_tag_origin_engine_google')),
      findsNothing,
    );
  });

  testWidgets(
    'CMP-TAG-PARITY: tri-state sort/visuals, M3E multi-select morph, hover copy, and didUpdateWidget pruning',
    (tester) async {
      var currentTags = const ['NormalTag', 'blocked_tag', 'FavTag'];
      final favs = <String>{' favtag '};
      final muted = <String>{'BLOCKED_TAG'};
      late StateSetter hostSetState;

      await tester.pumpWidget(
        _wrapTestApp(
          StatefulBuilder(
            builder: (context, setState) {
              hostSetState = setState;
              return PtiloDetailTagsBentoCard(
                tags: currentTags,
                favoriteTags: favs,
                mutedTags: muted,
                onTapTag: (_) {},
                onToggleFavoriteTag: (t) => setState(() {
                  if (!favs.remove(t)) favs.add(t);
                }),
                onToggleMuteTag: (t) => setState(() {
                  if (!muted.remove(t)) muted.add(t);
                }),
              );
            },
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 1. Case-insensitive & trimmed sorting: favorite > blocked > normal
      final favLeft = tester
          .getTopLeft(
            find.byKey(const ValueKey('ptilo_detail_tag_chip_FavTag')),
          )
          .dx;
      final blockedLeft = tester
          .getTopLeft(
            find.byKey(const ValueKey('ptilo_detail_tag_chip_blocked_tag')),
          )
          .dx;
      final normalLeft = tester
          .getTopLeft(
            find.byKey(const ValueKey('ptilo_detail_tag_chip_NormalTag')),
          )
          .dx;
      expect(favLeft, lessThan(blockedLeft));
      expect(blockedLeft, lessThan(normalLeft));

      // Tri-state status icons & superellipse resting radii (18 / 5 / 8)
      expect(
        find.byKey(const ValueKey('ptilo_tag_mark_fav_FavTag')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_tag_mark_blocked_blocked_tag')),
        findsOneWidget,
      );
      ShapeDecoration chipDeco(String clean) {
        final container = tester.widget<AnimatedContainer>(
          find.byKey(ValueKey('ptilo_detail_tag_chip_$clean')),
        );
        return container.decoration! as ShapeDecoration;
      }

      double chipRadius(String clean) {
        final shape = chipDeco(clean).shape as RoundedSuperellipseBorder;
        return shape.borderRadius.resolve(TextDirection.ltr).topLeft.x;
      }

      BorderSide chipBorder(String clean) {
        final shape = chipDeco(clean).shape as RoundedSuperellipseBorder;
        return shape.side;
      }

      expect(chipRadius('FavTag'), 18.0);
      expect(chipRadius('blocked_tag'), 5.0);
      expect(chipRadius('NormalTag'), 8.0);
      expect(chipBorder('blocked_tag').width, 1.0);
      expect(chipBorder('NormalTag'), BorderSide.none);

      // 2. Desktop hover reveals inline copy button and 1400ms check feedback
      final mouse = await tester.createGesture(kind: PointerDeviceKind.mouse);
      await mouse.addPointer(location: Offset.zero);
      addTearDown(mouse.removePointer);
      await mouse.moveTo(
        tester.getCenter(
          find.byKey(const ValueKey('ptilo_detail_tag_chip_NormalTag')),
        ),
      );
      await tester.pumpAndSettle();
      final copyFinder = find.byKey(
        const ValueKey('ptilo_tag_hover_copy_NormalTag'),
      );
      expect(copyFinder, findsOneWidget);
      await tester.tap(copyFinder);
      await tester.pump();
      // Copy button turns into check icon without opening tag menu
      expect(find.byKey(const ValueKey('ptilo_tag_menu_search')), findsNothing);
      expect(
        find.descendant(
          of: copyFinder,
          matching: find.text('已复制'),
        ),
        findsOneWidget,
      );
      await mouse.moveTo(Offset.zero);
      await tester.pump(const Duration(milliseconds: 1500));
      await tester.pumpAndSettle();
      expect(copyFinder, findsNothing);

      // 3. Multi-select mode: immediate guidance row, 40dp touch height, 1dp outlineVariant border
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_multiselect_pill')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_selection_status')),
        findsOneWidget,
      );
      expect(find.text('点选要操作的标签'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_batch_bar')),
        findsOneWidget,
      );
      expect(
        tester
            .getSize(
              find.byKey(const ValueKey('ptilo_detail_tag_chip_NormalTag')),
            )
            .height,
        greaterThanOrEqualTo(40.0),
      );
      expect(chipBorder('NormalTag').width, 1.0);

      // 4. Selecting normal & favorite tags: 2dp border, check icon, radius morph, preserved favorite container
      final scheme = Theme.of(
        tester.element(find.byType(PtiloDetailTagsBentoCard)),
      ).colorScheme;
      await tester.tap(
        find.byKey(const ValueKey('ptilo_tag_region_NormalTag')),
      );
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_FavTag')));
      await tester.pumpAndSettle();

      expect(find.text('已选 2 个标签'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_tag_selected_check_NormalTag')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_tag_selected_check_FavTag')),
        findsOneWidget,
      );
      expect(chipRadius('NormalTag'), 6.0);
      expect(chipRadius('FavTag'), 12.0);
      expect(chipBorder('NormalTag').width, 2.0);
      expect(chipBorder('FavTag').width, 2.0);
      expect(chipDeco('NormalTag').color, scheme.primaryContainer);
      expect(chipDeco('FavTag').color, scheme.tertiaryContainer);

      // 5. Switching artwork prunes stale selected tags via didUpdateWidget
      hostSetState(() {
        currentTags = const ['FavTag', 'NewWorkTag'];
      });
      await tester.pumpAndSettle();
      expect(find.text('已选 1 个标签'), findsOneWidget);
      expect(find.text('1/2'), findsOneWidget);

      // 6. Clear button resets selection cleanly
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_clear_selection')),
      );
      await tester.pumpAndSettle();
      expect(find.text('点选要操作的标签'), findsOneWidget);
    },
  );
}
