import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_svg/flutter_svg.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_site_logo.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_plugins.dart';
import 'package:ptilo_flutter/workspace/ptilo_rust_external_sources.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

void main() {
  test('all 30 built-in sites have unified glyphs and registered sources', () {
    final registry = ContentSourceRegistry();
    registerPtiloRustSources(registry);
    for (final plugin in ptiloSiteManifests.keys) {
      expect(
        registry.byId(plugin.sourceId),
        isNotNull,
        reason: 'missing source registration for ${plugin.sourceId}',
      );
    }
    expect(kPtiloBuiltInSiteKeys.length, 30);
    for (final key in kPtiloBuiltInSiteKeys) {
      expect(ptiloSiteGlyphForKey(key), isNotNull, reason: key);
      final item = PtiloDirectSiteEntry(
        targetId: 'site:$key',
        canonicalKey: key,
        instanceId: key,
        providerId: key,
        name: key,
        iconText: 'XX',
        subtitle: '',
        badgeText: '',
        archetype: resolvePtiloSiteArchetypeForInstance(key),
        isPixiv: key == 'pixiv',
      ).toSidebarItem();
      expect(item.leading, isA<PtiloSiteLogoMark>(), reason: key);
    }
    expect(ptiloSiteLogo('multi:wallhaven', size: 24), isNull);
    expect(ptiloSiteLogo('unknown', size: 24), isNull);
  });

  testWidgets('defaults to unified Glyph icons and switches to original logos', (
    tester,
  ) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(),
        home: Scaffold(
          body: Row(
            children: [
              ptiloSiteLogo('pixiv', size: 24)!,
              ptiloSiteLogo('danbooru', size: 24)!,
              ptiloSiteLogo('wallhaven', size: 24)!,
              ptiloSiteLogo('telegram', size: 24)!,
              ptiloSiteLogo('x', size: 24)!,
            ],
          ),
        ),
      ),
    );
    expect(find.byType(GlyphIcon), findsNWidgets(5));
    expect(find.byType(PtiloBrandLogo), findsNothing);

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(),
        home: PtiloSiteIconStyleScope(
          useUnifiedGlyph: false,
          child: Scaffold(
            body: Row(
              children: [
                ptiloSiteLogo('pixiv', size: 24)!,
                ptiloSiteLogo('danbooru', size: 24)!,
                ptiloSiteLogo('wallhaven', size: 24)!,
                ptiloSiteLogo('telegram', size: 24)!,
                ptiloSiteLogo('x', size: 24)!,
              ],
            ),
          ),
        ),
      ),
    );
    expect(find.byType(PtiloBrandLogo), findsOneWidget);
    expect(find.byType(SvgPicture), findsNWidgets(3));
    expect(
      find.image(const AssetImage('packages/ptilo_flutter/site_icons/wallhaven.png')),
      findsOneWidget,
    );
  });

  for (final width in [360.0, 1280.0]) {
    testWidgets('switcher keeps active and alternate site logos at $width', (
      tester,
    ) async {
      await tester.binding.setSurfaceSize(Size(width, 852));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      await tester.pumpWidget(
        MaterialApp(
          theme: ThemeData.dark(),
          home: const PtiloSiteIconStyleScope(
            useUnifiedGlyph: false,
            child: Scaffold(),
          ),
        ),
      );
      final context = tester.element(find.byType(Scaffold));
      final items = [
        for (final key in ['wallhaven', 'pawchive', 'danbooru', 'gelbooru'])
          VenireSidebarWorkspaceItem(
            id: key,
            name: key,
            iconText: 'XX',
            leading: ptiloSiteLogo(key, size: 24, useUnifiedGlyph: false),
          ),
      ];
      final show = width < 600
          ? showVenireMobileWorkspaceSheet
          : showVenireWorkspaceSwitcher;
      final result = show(
        context,
        workspaces: items,
        activeWorkspaceId: 'wallhaven',
        activeLeading: ptiloSiteLogo('wallhaven', size: 36, useUnifiedGlyph: false),
      );
      await tester.pumpAndSettle();
      for (final key in ['wallhaven', 'pawchive']) {
        expect(
          find.image(AssetImage('packages/ptilo_flutter/site_icons/$key.png')),
          findsWidgets,
        );
      }
      expect(find.text('XX'), findsNothing);
      await tester.tap(find.text('pawchive').first);
      await tester.pumpAndSettle();
      expect((await result)?.selectedWorkspaceId, 'pawchive');
    });
  }

  testWidgets('every bundled mark decodes inside the shared emblem', (
    tester,
  ) async {
    const prefix = 'packages/ptilo_flutter/site_icons/';
    final manifest = await AssetManifest.loadFromAssetBundle(rootBundle);
    final files = manifest.listAssets().where((f) => f.startsWith(prefix));
    expect(files, contains('${prefix}wallhaven.png'));
    expect(files, contains('${prefix}danbooru.svg'));
    expect(files, contains('${prefix}telegram.svg'));
    expect(files, contains('${prefix}x.svg'));
    final svgCount = files.where((f) => f.endsWith('.svg')).length;
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData.dark(),
        home: PtiloSiteIconStyleScope(
          useUnifiedGlyph: false,
          child: Scaffold(
            body: Wrap(
              children: [
                for (final file in files)
                  VenireWorkspaceEmblem(
                    id: file,
                    iconText: 'XX',
                    accentColor: Colors.blue,
                    leading: ptiloSiteLogo(
                      file.substring(prefix.length).split('.').first,
                      size: 24,
                    ),
                  ),
              ],
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('XX'), findsNothing);
    expect(find.byType(SvgPicture), findsNWidgets(svgCount));
    final images = tester.widgetList<Image>(find.byType(Image));
    expect(images.length, files.length - svgCount);
    for (final image in images) {
      final provider = image.image as AssetImage;
      expect(files, contains(provider.keyName));
      final data = await rootBundle.load(provider.keyName);
      final decoded = await tester.runAsync(
        () => decodeImageFromList(Uint8List.sublistView(data)),
      );
      expect(decoded!.width, greaterThanOrEqualTo(16));
      decoded.dispose();
    }
  });
}
