import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_expressive_follow_button.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_tag_auto_pack.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

Widget _harness({
  required Widget child,
  Size size = const Size(390, 844),
  Brightness brightness = Brightness.light,
}) {
  final pack = VenireThemeRegistry.I.resolve(ExpressiveThemePack.packId);
  final theme = pack.buildTheme(
    brightness: brightness,
    preset: VenirePalettePreset.ptiloSage,
  );
  return TranslationProvider(
    child: MaterialApp(
      theme: theme,
      home: MediaQuery(
        data: MediaQueryData(size: size),
        child: VenireExpressiveThemeBridge(
          child: Scaffold(
            body: SingleChildScrollView(
              padding: const EdgeInsets.all(12),
              child: child,
            ),
          ),
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('planPtiloTagCategoryLayout (2D auto-pack solver)', () {
    test('merges compact category beside multi-line anchor residual space', () {
      // Mirrors phone screenshot: 角色 3 (2 lines, widest ~219dp) + 设计 1 (~78dp) + 通用 2 (~205dp)
      final bands = planPtiloTagCategoryLayout(
        maxWidth: 330,
        items: const [
          PtiloTagPackItemMetrics(
            id: 'character',
            headerWidth: 52,
            chipWidths: [95, 118, 205],
          ),
          PtiloTagPackItemMetrics(
            id: 'design',
            headerWidth: 50,
            chipWidths: [74],
          ),
          PtiloTagPackItemMetrics(
            id: 'general',
            headerWidth: 50,
            chipWidths: [98, 102],
          ),
        ],
      );

      expect(bands.length, 2);
      expect(bands[0].columns.length, 2);
      expect(bands[0].columns[0].itemIndices, [0]);
      expect(bands[0].columns[1].itemIndices, [1]);
      expect(bands[1].columns.length, 1);
      expect(bands[1].columns[0].itemIndices, [2]);
    });

    test('uses flexible lookahead to fill empty horizontal space', () {
      // 通用 2 is too wide for 角色 3's residual space, but 设计 1 (index 2) fits!
      final bands = planPtiloTagCategoryLayout(
        maxWidth: 330,
        items: const [
          PtiloTagPackItemMetrics(
            id: 'character',
            headerWidth: 52,
            chipWidths: [95, 118, 205],
          ),
          PtiloTagPackItemMetrics(
            id: 'general',
            headerWidth: 50,
            chipWidths: [110, 112],
          ),
          PtiloTagPackItemMetrics(
            id: 'design',
            headerWidth: 50,
            chipWidths: [72],
          ),
        ],
      );

      expect(bands.length, 2);
      expect(bands[0].columns.length, 2);
      expect(bands[0].columns[0].itemIndices, [0]);
      expect(bands[0].columns[1].itemIndices, [2]);
    });

    test('stacks two compact categories in shorter column beside tall anchor', () {
      // Tall left column (~4 chip lines = ~161dp) + two compact right categories (~53dp each)
      final bands = planPtiloTagCategoryLayout(
        maxWidth: 330,
        items: const [
          PtiloTagPackItemMetrics(
            id: 'character',
            headerWidth: 54,
            chipWidths: [195, 190, 188, 185],
          ),
          PtiloTagPackItemMetrics(
            id: 'design',
            headerWidth: 50,
            chipWidths: [72],
          ),
          PtiloTagPackItemMetrics(
            id: 'meta',
            headerWidth: 54,
            chipWidths: [76],
          ),
        ],
      );

      expect(bands.length, 1);
      expect(bands[0].columns.length, 2);
      expect(bands[0].columns[0].itemIndices, [0]);
      expect(bands[0].columns[1].itemIndices, [1, 2]);
    });

    test('never exceeds maxWidth across phone, tablet, and desktop widths', () {
      const items = [
        PtiloTagPackItemMetrics(
          id: 'a',
          headerWidth: 60,
          chipWidths: [90, 110, 180],
        ),
        PtiloTagPackItemMetrics(
          id: 'b',
          headerWidth: 50,
          chipWidths: [68],
        ),
        PtiloTagPackItemMetrics(
          id: 'c',
          headerWidth: 58,
          chipWidths: [84, 72],
        ),
        PtiloTagPackItemMetrics(
          id: 'd',
          headerWidth: 52,
          chipWidths: [65],
        ),
      ];
      for (final maxW in [160.0, 240.0, 330.0, 480.0, 720.0]) {
        final bands = planPtiloTagCategoryLayout(
          items: items,
          maxWidth: maxW,
          verticalDividerSlot: 17.0,
        );
        for (final band in bands) {
          final totalW =
              band.columns.fold<double>(0.0, (sum, c) => sum + c.width) +
              (band.columns.length - 1) * 17.0;
          expect(
            totalW,
            lessThanOrEqualTo(maxW + 0.05),
            reason: 'Overflow at maxW=$maxW',
          );
        }
      }
    });
  });

  group('PtiloDetailTagsBentoCard auto-pack & dashed dividers', () {
    testWidgets(
      'packs compact category beside multi-line category with vertical dashed divider',
      (tester) async {
        await tester.binding.setSurfaceSize(const Size(390, 844));
        addTearDown(() => tester.binding.setSurfaceSize(null));

        final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
        await client.connect();

        await tester.pumpWidget(
          _harness(
            size: const Size(390, 844),
            child: PtiloDetailTranslationScope(
              workKey: 'pack-row-test',
              texts: const [],
              target: 'zh-CN',
              bilingual: false,
              client: client,
              tagCategories: const {
                'Hololive': ['character'],
                'VTuber': ['character'],
                'Kobo_Kanaeru': ['character'],
                'R-18': ['meta'],
                'GeneralTagA': ['general'],
                'GeneralTagB': ['general'],
              },
              child: PtiloDetailTagsBentoCard(
                tags: const [
                  'Hololive',
                  'VTuber',
                  'Kobo_Kanaeru',
                  'R-18',
                  'GeneralTagA',
                  'GeneralTagB',
                ],
                onTapTag: (_) {},
                client: client,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);
        final charFinder = find.byKey(
          const ValueKey('ptilo_detail_tags_group_character'),
        );
        final metaFinder = find.byKey(
          const ValueKey('ptilo_detail_tags_group_meta'),
        );
        expect(charFinder, findsOneWidget);
        expect(metaFinder, findsOneWidget);

        // Merged into the same row: similar top Y, meta sits to the right of character.
        final charRect = tester.getRect(charFinder);
        final metaRect = tester.getRect(metaFinder);
        expect((charRect.top - metaRect.top).abs(), lessThan(4.0));
        expect(metaRect.left, greaterThan(charRect.right));

        // Vertical Settings-style dashed divider rendered between merged columns.
        expect(
          find.byWidgetPredicate(
            (w) => w is PtiloDashedDivider && w.axis == Axis.vertical,
          ),
          findsOneWidget,
        );
      },
    );

    testWidgets(
      'stacks two compact categories in shorter column with horizontal dashed divider',
      (tester) async {
        await tester.binding.setSurfaceSize(const Size(390, 844));
        addTearDown(() => tester.binding.setSurfaceSize(null));

        final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
        await client.connect();

        await tester.pumpWidget(
          _harness(
            size: const Size(390, 844),
            child: PtiloDetailTranslationScope(
              workKey: 'pack-col-test',
              texts: const [],
              target: 'zh-CN',
              bilingual: false,
              client: client,
              tagCategories: const {
                'CharacterLongNameOne': ['character'],
                'CharacterLongNameTwo': ['character'],
                'CharacterLongNameThree': ['character'],
                'CharacterLongNameFour': ['character'],
                'R-18': ['meta'],
                'OC': ['copyright'],
              },
              child: PtiloDetailTagsBentoCard(
                tags: const [
                  'CharacterLongNameOne',
                  'CharacterLongNameTwo',
                  'CharacterLongNameThree',
                  'CharacterLongNameFour',
                  'R-18',
                  'OC',
                ],
                onTapTag: (_) {},
                client: client,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);
        expect(
          find.byWidgetPredicate(
            (w) => w is PtiloDashedDivider && w.axis == Axis.vertical,
          ),
          findsWidgets,
        );
        expect(
          find.byWidgetPredicate(
            (w) => w is PtiloDashedDivider && w.axis == Axis.horizontal,
          ),
          findsWidgets,
        );
      },
    );
  });

  group('PtiloExpressiveFollowButton & IdentityActionCard layout', () {
    test('sanitizeFollowLabel strips redundant leading plus signs', () {
      expect(PtiloExpressiveFollowButton.sanitizeFollowLabel('+ 关注'), '关注');
      expect(PtiloExpressiveFollowButton.sanitizeFollowLabel('++ 关注'), '关注');
      expect(
        PtiloExpressiveFollowButton.sanitizeFollowLabel('+ Follow'),
        'Follow',
      );
      expect(PtiloExpressiveFollowButton.sanitizeFollowLabel('关注'), '关注');
    });

    testWidgets(
      'follow button renders without duplicate ++ and never sits on its own row',
      (tester) async {
        await tester.binding.setSurfaceSize(const Size(390, 844));
        addTearDown(() => tester.binding.setSurfaceSize(null));

        final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
        final controller = PtiloWorkspaceController(client: client);
        final reactionStore = PtiloReactionStore(client: client);
        addTearDown(() {
          controller.dispose();
          reactionStore.dispose();
        });

        final artwork = PtiloArtworkItem(
          id: '998877',
          title: '🍆☂️🍆',
          translatedTitle: '',
          artistId: '4242',
          artistName: '这是一个非常长非常长的画师昵称用于测试防独占换行',
          translatedArtistName: '',
          artistStatus: PtiloWorkspaceController.catalog.first.artistStatus,
          tags: const ['Hololive'],
          pageCount: 1,
          width: 1000,
          height: 1400,
          bookmarkCount: 120,
          totalViews: 500,
          previewUrl: '',
          authorAvatarUrl: '',
          isR18: false,
          sourceId: 'pixiv',
          topColor: const Color(0xFFCCCCCC),
          bottomColor: const Color(0xFFAAAAAA),
        );

        var followed = false;
        await tester.pumpWidget(
          _harness(
            size: const Size(390, 844),
            child: PtiloReactionScope(
              store: reactionStore,
              child: PtiloDetailTranslationScope(
                workKey: 'hero-test',
                texts: const ['🍆☂️🍆'],
                target: 'zh-CN',
                bilingual: false,
                client: client,
                child: StatefulBuilder(
                  builder: (context, setState) =>
                      PtiloDetailIdentityActionCard(
                        artwork: artwork,
                        controller: controller,
                        isBookmarked: false,
                        isKept: false,
                        isFollowed: followed,
                        onOpenArtist: () {},
                        onToggleFollow: () =>
                            setState(() => followed = !followed),
                        onDownload: () {},
                        onToggleBookmark: () {},
                        onToggleKeep: () {},
                        onOpenReader: () {},
                      ),
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);
        // Never renders "+ + 关注" or "++关注"
        expect(find.textContaining('+ +'), findsNothing);
        expect(find.textContaining('++'), findsNothing);
        expect(find.text('关注'), findsOneWidget);

        // Author pill and follow button stay on the same row!
        final authorRect = tester.getRect(
          find.byKey(const ValueKey('ptilo_detail_author_pill')),
        );
        final followRect = tester.getRect(
          find.byKey(const ValueKey('ptilo_detail_follow_btn')),
        );
        expect(
          (authorRect.center.dy - followRect.center.dy).abs(),
          lessThan(4.0),
        );

        // Tap follow button -> morphs cleanly to 已关注
        await tester.tap(find.byKey(const ValueKey('ptilo_detail_follow_btn')));
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull);
        expect(find.text(t.ptilo.following), findsOneWidget);

        // Reaction add chip flows inline on the same row as the translate action
        final translateFinder = find.byKey(
          const ValueKey('ptilo_detail_translate'),
        );
        final addReactionFinder = find.byKey(
          const ValueKey('ptilo_inline_reaction_add_artwork'),
        );
        expect(translateFinder, findsOneWidget);
        expect(addReactionFinder, findsOneWidget);
        final translateRect = tester.getRect(translateFinder);
        final reactionRect = tester.getRect(addReactionFinder);
        expect(
          (translateRect.center.dy - reactionRect.center.dy).abs(),
          lessThan(8.0),
        );
        expect(reactionRect.left, greaterThan(translateRect.right));
      },
    );
  });
}
