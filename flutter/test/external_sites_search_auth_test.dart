import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_syntax_guide.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:ptilo_flutter/features/search/ptilo_visual_search_builder.dart';
import 'package:ptilo_flutter/features/search/ptilo_visual_search_builder_sheet.dart';
import 'package:ptilo_flutter/features/settings/ptilo_site_login_dialog.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_plugins.dart';

void main() {
  setUpAll(() {
    registerPtiloBuiltInQjsSitePlugins();
  });

  group('External site auth styles and login URLs', () {
    test('maps all 5 target sites to the expected auth style', () {
      expect(ptiloSiteAuthStyle('danbooru'), PtiloSiteAuthStyle.loginApiKey);
      expect(
        ptiloSiteAuthStyle('booru.danbooru'),
        PtiloSiteAuthStyle.loginApiKey,
      );
      expect(ptiloSiteAuthStyle('aibooru'), PtiloSiteAuthStyle.loginApiKey);
      expect(
        ptiloSiteAuthStyle('booru.aibooru'),
        PtiloSiteAuthStyle.loginApiKey,
      );
      expect(ptiloSiteAuthStyle('gelbooru'), PtiloSiteAuthStyle.apiKeyUserId);
      expect(
        ptiloSiteAuthStyle('booru.gelbooru'),
        PtiloSiteAuthStyle.apiKeyUserId,
      );
      expect(ptiloSiteAuthStyle('pawchive'), PtiloSiteAuthStyle.pawchive);
      expect(ptiloSiteAuthStyle('kemono'), PtiloSiteAuthStyle.cookieOnly);
    });

    test(
      'credential verification resolves supported Rust engines',
      () {
        expect(ptiloCredentialVerificationEngine('danbooru'), 'danbooru');
        expect(
          ptiloCredentialVerificationEngine('booru.danbooru'),
          'danbooru',
        );
        expect(ptiloCredentialVerificationEngine('kemono'), 'creator_archive');
        expect(ptiloCredentialVerificationEngine('unknown-site'), isNull);
      },
    );

    test('provides official login URLs and respects custom baseUrl', () {
      for (final id in [
        'danbooru',
        'gelbooru',
        'aibooru',
        'pawchive',
        'kemono',
      ]) {
        expect(ptiloOfficialLoginUrl(id), isNotNull, reason: 'site=$id');
      }
      expect(
        ptiloOfficialLoginUrl('aibooru', baseUrl: 'https://mirror.example/'),
        'https://mirror.example/session/new',
      );
      expect(
        ptiloOfficialLoginUrl('kemono', baseUrl: 'https://kemono.example'),
        'https://kemono.example/authentication/login',
      );
    });

    test('sensitive rating is enabled for Danbooru, AIBooru, and Gelbooru', () {
      expect(ptiloSupportsSensitiveRating('danbooru'), isTrue);
      expect(ptiloSupportsSensitiveRating('aibooru'), isTrue);
      expect(ptiloSupportsSensitiveRating('gelbooru'), isTrue);
      expect(ptiloSupportsSensitiveRating('kemono'), isFalse);
      expect(ptiloSupportsSensitiveRating('pawchive'), isFalse);
    });
  });

  group('Sidebar Search tab & AIBooru quick site template', () {
    test('Booru and CreatorArchive archetypes expose standalone Search tab', () {
      expect(PtiloSiteArchetype.booru.tabLabel(PtiloTab.search), '搜索');
      expect(
        PtiloSiteArchetype.creatorArchive.tabLabel(PtiloTab.search),
        '搜索',
      );
      final danbooru = PtiloWorkspaceDef.defaultPresets().firstWhere(
        (w) => w.id == 'danbooru',
      );
      expect(danbooru.homeTabName, 'RECOMMEND');
      expect(danbooru.allowsTabName('RECOMMEND'), isTrue);
      expect(danbooru.allowsTabName('SEARCH'), isTrue);
    });

    test('AIBooru is included in quick site templates', () {
      final tpl = kPtiloQuickSiteTemplates.firstWhere((t) => t.id == 'aibooru');
      expect(tpl.instanceId, 'aibooru');
      expect(tpl.archetype, PtiloSiteArchetype.booru);
      final ws = PtiloWorkspaceDef.fromSiteTemplate(tpl);
      expect(ws.homeTabName, 'RECOMMEND');
      expect(ws.allowsTabName('RECOMMEND'), isTrue);
      expect(ws.allowsTabName('SEARCH'), isTrue);
    });
  });

  group('In-app search syntax guide & clickable examples', () {
    test('provides syntax specs and hints for all 5 sites', () {
      for (final id in [
        'danbooru',
        'booru.danbooru',
        'gelbooru',
        'booru.gelbooru',
        'aibooru',
        'pawchive',
        'kemono',
      ]) {
        final spec = ptiloSearchSyntaxSpecFor(id);
        expect(spec, isNotNull, reason: 'site=$id');
        expect(spec!.examples, isNotEmpty);
        expect(spec.rules, isNotEmpty);
        expect(ptiloExternalSearchHint(id), isNotEmpty);
      }
    });

    testWidgets('tapping example pill applies site-native query', (
      tester,
    ) async {
      String? applied;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: PtiloExternalSearchSyntaxStrip(
              sourceId: 'gelbooru',
              onApplyQuery: (q) => applied = q,
            ),
          ),
        ),
      );

      expect(
        find.byKey(const ValueKey('ptilo_ext_syntax_strip_gelbooru')),
        findsOneWidget,
      );
      expect(find.text('Gelbooru'), findsOneWidget);

      await tester.tap(
        find.byKey(const ValueKey('ptilo_ext_syntax_example_gelbooru_高分全年龄')),
      );
      await tester.pump();

      expect(applied, '1girl rating:general sort:score:desc');
    });
  });

  group('Shared visual search builder & per-site dialect codec', () {
    test('Danbooru & AIBooru codec builds and parses Danbooru2 syntax', () {
      final schema = ptiloVisualSearchSchemaFor('danbooru')!;
      const draft = PtiloVisualSearchDraft(
        includeTags: ['1girl', 'blue eyes'],
        excludeTags: ['comic'],
        orTags: ['red_hair', 'blue_hair'],
        ratings: {'g', 's'},
        sort: 'score',
        minScore: '>=100',
        minWidth: '>=1920',
        age: '<7d',
        ratio: '16:9',
        animatedOnly: true,
      );
      final built = PtiloVisualSearchCodec.buildQuery(schema, draft);
      expect(
        built,
        '1girl blue_eyes -comic ~red_hair ~blue_hair rating:g,s score:>=100 width:>=1920 ratio:16:9 age:<7d is:animated order:score',
      );
      final parsed = PtiloVisualSearchCodec.parseQuery(schema, built);
      expect(parsed.includeTags, ['1girl', 'blue_eyes']);
      expect(parsed.excludeTags, ['comic']);
      expect(parsed.orTags, ['red_hair', 'blue_hair']);
      expect(parsed.ratings, {'g', 's'});
      expect(parsed.sort, 'score');
      expect(parsed.animatedOnly, isTrue);
      expect(PtiloVisualSearchCodec.countDanbooruBillableTerms('1girl rating:g order:score'), 2);
      expect(PtiloVisualSearchCodec.countDanbooruBillableTerms('1girl scenery order:score'), 3);

      final aiSchema = ptiloVisualSearchSchemaFor('aibooru')!;
      expect(aiSchema.quickTagChips, containsAll(['novelai', 'stable_diffusion', 'flux']));
    });

    test('Gelbooru codec builds and parses { a ~ b }, sort:, and -rating:', () {
      final schema = ptiloVisualSearchSchemaFor('gelbooru')!;
      const draft = PtiloVisualSearchDraft(
        includeTags: ['1girl'],
        excludeTags: ['monochrome'],
        orTags: ['blue_hair', 'silver_hair'],
        ratings: {'general', 'sensitive'},
        sort: 'score:desc',
        minWidth: '>=1920',
      );
      final built = PtiloVisualSearchCodec.buildQuery(schema, draft);
      expect(
        built,
        '1girl -monochrome { blue_hair ~ silver_hair } -rating:questionable -rating:explicit width:>=1920 sort:score:desc',
      );
      final parsed = PtiloVisualSearchCodec.parseQuery(schema, built);
      expect(parsed.includeTags, ['1girl']);
      expect(parsed.excludeTags, ['monochrome']);
      expect(parsed.orTags, ['blue_hair', 'silver_hair']);
      expect(parsed.ratings, {'general', 'sensitive'});
      expect(parsed.sort, 'score:desc');
    });

    test('Pawchive & Kemono codec builds and parses q, tag:, and service:', () {
      for (final site in ['pawchive', 'kemono']) {
        final schema = ptiloVisualSearchSchemaFor(site)!;
        const draft = PtiloVisualSearchDraft(
          keywords: 'sketch pack',
          archiveTags: ['psd', 'highres'],
          service: 'fanbox',
        );
        final built = PtiloVisualSearchCodec.buildQuery(schema, draft);
        expect(built, 'sketch pack tag:psd tag:highres service:fanbox');
        final parsed = PtiloVisualSearchCodec.parseQuery(schema, built);
        expect(parsed.keywords, 'sketch pack');
        expect(parsed.archiveTags, ['psd', 'highres']);
        expect(parsed.service, 'fanbox');
      }
    });

    testWidgets('PtiloVisualSearchBuilderPanel builds and submits native query', (
      tester,
    ) async {
      String? submitted;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: PtiloVisualSearchBuilderPanel(
              schema: ptiloVisualSearchSchemaFor('aibooru')!,
              initialQuery: '',
              onApplyQuery: (q) => submitted = q,
            ),
          ),
        ),
      );

      await tester.tap(find.byKey(const ValueKey('ptilo_visual_quick_tag_novelai')));
      await tester.pump();
      await tester.tap(find.byKey(const ValueKey('ptilo_visual_rating_g')));
      await tester.pump();
      await tester.tap(find.byKey(const ValueKey('ptilo_visual_sort_score')));
      await tester.pump();
      await tester.tap(find.byKey(const ValueKey('ptilo_visual_builder_apply')));
      await tester.pump();

      expect(submitted, 'novelai rating:g order:score');
    });
  });

  group('Search autocomplete dropdown tap & append regression', () {
    testWidgets(
      'tapping suggestion row and + append button fires callbacks without unfocus dismissal',
      (tester) async {
        final controller = PtiloWorkspaceController();
        final query = TextEditingController(text: 'stirrup');
        addTearDown(controller.dispose);
        addTearDown(query.dispose);

        controller.autocompleteTagSuggestions = const [
          PtiloAutocompleteTag(name: 'stirrup_legwear'),
          PtiloAutocompleteTag(name: 'stirrup_footwear'),
        ];

        String? selected;
        String? appended;

        await tester.pumpWidget(
          MaterialApp(
            theme: VenireTheme.build(brightness: Brightness.light),
            home: Scaffold(
              body: Padding(
                padding: const EdgeInsets.all(24),
                child: PtiloSearchBar(
                  controller: controller,
                  queryTextController: query,
                  searchType: PtiloSearchType.smart,
                  searchMode: 0,
                  isCompact: false,
                  isLoading: false,
                  chips: const [],
                  smartSuggestions: const [],
                  onSearchTypeChange: (_) {},
                  onDraftChanged: (_) {},
                  onClear: () {},
                  onSubmit: () {},
                  onRemoveChip: (_) {},
                  onSelectAutocomplete: (tag) {
                    selected = tag;
                    query.text = tag;
                  },
                  onAppendAutocomplete: (tag) {
                    appended = tag;
                    query.text = '$tag ';
                  },
                  onSelectSmartSuggestion: (_) {},
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.byKey(const ValueKey('ptilo_search_input')));
        await tester.pumpAndSettle();

        expect(
          find.byKey(const ValueKey('ptilo_search_autocomplete_dropdown')),
          findsOneWidget,
        );

        await tester.tap(
          find.byKey(const ValueKey('ptilo_autocomplete_append_stirrup_legwear')),
        );
        await tester.pumpAndSettle();
        expect(appended, 'stirrup_legwear');
        expect(query.text, 'stirrup_legwear ');

        await tester.tap(
          find.byKey(const ValueKey('ptilo_autocomplete_item_stirrup_footwear')),
        );
        await tester.pumpAndSettle();
        expect(selected, 'stirrup_footwear');
        expect(query.text, 'stirrup_footwear');
      },
    );
  });
}
