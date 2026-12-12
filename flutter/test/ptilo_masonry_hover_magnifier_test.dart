import 'package:flutter/foundation.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async {
    return const CapabilityResult.ok(handledByModuleId: 'ptilo');
  }
}

final class _InMemorySettingsTransport implements PtiloCoreTransport {
  final Map<String, String> kv = <String, String>{};

  @override
  String get transportName => 'in-memory-test';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    switch (method) {
      case 'settings.set':
        final key = params['key']?.toString() ?? '';
        final value = params['value']?.toString() ?? '';
        if (key.isNotEmpty) kv[key] = value;
        return const PtiloBridgeResponse(
          id: 'set',
          ok: true,
          result: {'ok': true},
        );
      case 'settings.get':
        final key = params['key']?.toString() ?? '';
        return PtiloBridgeResponse(
          id: 'get',
          ok: true,
          result: {'value': kv[key]},
        );
      default:
        return const PtiloBridgeResponse(
          id: 'noop',
          ok: true,
          result: <String, Object?>{},
        );
    }
  }
}

void main() {
  const sampleArtwork = PtiloArtworkItem(
    id: '9001',
    title: '晨光中的星港列车与云海',
    translatedTitle: 'Starport Train in Morning Clouds',
    artistId: 'artist:42',
    artistName: '白面鸮画师',
    translatedArtistName: 'Ptilopsis Atelier',
    width: 1600,
    height: 1100,
    pageCount: 4,
    bookmarkCount: 4180,
    totalViews: 12500,
    createDate: '2026-12-01T08:00:00+09:00',
    caption: '<b>清晨</b>的云海与远方站台。',
    tags: ['风景', '列车', '云海', '原创'],
    topColor: Color(0xFF4A6648),
    bottomColor: Color(0xFF222E21),
    artistStatus: ArtistStatusSnapshot(
      state: ArtistRelationshipState.followed,
      isFollowed: true,
    ),
  );

  testWidgets(
    'desktop hover magnifier reveals expanded artwork metadata when enabled',
    (tester) async {
      debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
      addTearDown(() => debugDefaultTargetPlatformOverride = null);

      final transport = _InMemorySettingsTransport();
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      final cue = BookmarkArtistCueStore();
      addTearDown(() {
        store.dispose();
        cue.dispose();
      });

      expect(PtiloCardInformation.fromStore(store).masonryHoverMagnifier, isFalse);

      var detailOpened = false;

      Widget buildApp() => MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: PtiloCardSettingsScope(
            store: store,
            child: ListenableBuilder(
              listenable: store,
              builder: (context, _) => VenireMagneticLensScope(
                enabled: store.boolValue('cards.masonryHoverMagnifier', false),
                child: Center(
                  child: SizedBox(
                    width: 200,
                    child: PtiloOverlayArtworkCard(
                      artwork: sampleArtwork,
                      sourcePrefix: 'test_feed',
                      bookmarkCue: cue,
                      bookmarked: false,
                      favoriteTags: const {'风景'},
                      blockedTags: const {},
                      enableDragFollow: false,
                      aspectRatio: 0.85,
                      onOpenDetail: () => detailOpened = true,
                      onToggleBookmark: () {},
                      onOpenArtist: () {},
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      );

      await tester.pumpWidget(buildApp());
      await tester.pumpAndSettle();

      final gesture = await tester.createGesture(kind: PointerDeviceKind.mouse);
      addTearDown(gesture.removePointer);
      await gesture.addPointer(location: Offset.zero);

      final cardCenter = tester.getCenter(find.byType(PtiloOverlayArtworkCard));
      await gesture.moveTo(cardCenter);
      await tester.pump(const Duration(milliseconds: 260));
      expect(
        find.byKey(const ValueKey('ptilo_magnifier_lens_9001')),
        findsNothing,
      );

      // Enable the desktop optional toggle and re-hover.
      await store.setValue('cards.masonryHoverMagnifier', true);
      await tester.pumpAndSettle();

      await gesture.moveTo(Offset.zero);
      await tester.pump();
      await gesture.moveTo(cardCenter);
      await tester.pump(const Duration(milliseconds: 260));

      expect(
        find.byKey(const ValueKey('ptilo_magnifier_lens_9001')),
        findsOneWidget,
      );
      expect(find.text('1600×1100'), findsOneWidget);
      expect(find.text('12.5k'), findsOneWidget);
      expect(find.text('2026-12-01'), findsOneWidget);
      expect(find.text('#风景'), findsOneWidget);
      expect(find.text('清晨 的云海与远方站台。'), findsOneWidget);

      // Tapping the magnified image opens detail and dismisses the lens.
      await tester.tapAt(cardCenter);
      await tester.pumpAndSettle();
      expect(detailOpened, isTrue);
      expect(
        find.byKey(const ValueKey('ptilo_magnifier_lens_9001')),
        findsNothing,
      );
    },
  );

  testWidgets(
    'density popover exposes hover magnifier toggle on desktop only and persists setting',
    (tester) async {
      final transport = _InMemorySettingsTransport();
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      final controller = PtiloWorkspaceController(
        client: client,
        dispatcher: _NoopDispatcher(),
      );
      addTearDown(() {
        store.dispose();
        controller.dispose();
      });

      Widget buildPopover() => MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        locale: const Locale('zh', 'CN'),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: Listenable.merge([controller, store]),
            builder: (context, _) => PtiloFeedDensityPanel(
              controller: controller,
              store: store,
            ),
          ),
        ),
      );

      debugDefaultTargetPlatformOverride = TargetPlatform.android;
      addTearDown(() => debugDefaultTargetPlatformOverride = null);
      await tester.pumpWidget(buildPopover());
      await tester.pumpAndSettle();
      expect(find.text('悬停磁力放大镜'), findsNothing);

      debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
      await tester.pumpWidget(buildPopover());
      await tester.pumpAndSettle();
      final toggleFinder = find.text('悬停磁力放大镜');
      expect(toggleFinder, findsOneWidget);

      await tester.scrollUntilVisible(toggleFinder, 120);
      await tester.tap(toggleFinder);
      await tester.pumpAndSettle();
      await store.flushSettingsWrites();

      expect(store.boolValue('cards.masonryHoverMagnifier', false), isTrue);
      expect(transport.kv['cards.masonryHoverMagnifier'], 'true');
    },
  );
}
