import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_x_client.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/x/presenter/x_user_presenter.dart';
import 'package:ptilo_flutter/shell/ptilo_bottom_dock_suppression.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_standalone_site_shell.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import '../x_fixture.dart';

void main() {
  test('X author shares restoration and resolves a matching handle', () async {
    final f = XFixture()..storedSession = {};
    final client = PtiloXClient(f.client);
    f.handlers['userByHandle'] = (_) => {'id': '42', 'name': 'Artist'};
    final profile = XUserPresenter(
      client: client,
      userId: 'x:42',
      handle: '@artist',
    );
    addTearDown(profile.dispose);
    await Future.wait([client.ensureRestored(), profile.loadProfile()]);
    expect(f.calls.where((c) => c.$1 == 'session.sync'), hasLength(1));
    expect(
      f.calls.singleWhere((c) => c.$1 == 'userById').$2['sessionRef'],
      'ref-restored',
    );
    expect(
      f.calls.singleWhere((c) => c.$1 == 'userByHandle').$2['handle'],
      'artist',
    );
    expect(profile.user?['name'], 'Artist');
    expect(f.calls.last.$2['userId'], '42');
  });
  test(
    'X author rejects a recycled handle and retains the requested timeline',
    () async {
      final f = XFixture()..legacyChecked = true;
      f.handlers['userByHandle'] = (_) => {'id': '99'};
      final profile = XUserPresenter(
        client: PtiloXClient(f.client),
        userId: '42',
        handle: 'old',
      );
      addTearDown(profile.dispose);
      await profile.loadProfile();
      expect(profile.errorCode, 'X_UNAVAILABLE');
      expect(profile.user, isNull);
      expect(f.calls.last.$2['userId'], '42');
    },
  );
  test(
    'X author pagination stays on its original tab and tolerates closing',
    () async {
      final f = XFixture()..legacyChecked = true;
      final profile = XUserPresenter(
        client: PtiloXClient(f.client),
        userId: '42',
      );
      final tweets = profile.activeTimeline!;
      profile.selectTab('media');
      final pending = Completer<XData>();
      f.handlers['userTimeline'] = (_) => pending.future;
      final load = tweets.refresh();
      expect(f.calls.last.$2['tab'], 'tweets');
      profile.dispose();
      pending.complete({'items': []});
      await load;
    },
  );
  testWidgets('detail suppresses dock only for visible overlays', (
    tester,
  ) async {
    final dock = PtiloBottomDockSuppressionController();
    addTearDown(dock.dispose);
    final transitions = <bool>[];
    dock.addListener(() => transitions.add(dock.isSuppressed));
    Future<void> show(
      PtiloDetailPlacement? placement, {
      bool visible = true,
    }) async {
      await tester.pumpWidget(
        MaterialApp(
          home: PtiloBottomDockSuppressionScope(
            controller: dock,
            child: TickerMode(
              enabled: visible,
              child: placement == null
                  ? const SizedBox()
                  : PtiloDetailOverlayHost(
                      placement: placement,
                      isPhone: !placement.isDocked,
                      sidebarWidth: 320,
                      onClose: () {},
                      background: const SizedBox(),
                      detail: const SizedBox(),
                    ),
            ),
          ),
        ),
      );
      await tester.pump();
    }

    await show(PtiloDetailPlacement.center);
    await show(PtiloDetailPlacement.dome);
    await show(PtiloDetailPlacement.dome, visible: false);
    await show(PtiloDetailPlacement.dome);
    await show(PtiloDetailPlacement.dockedRight);
    await show(PtiloDetailPlacement.floatingLeft);
    await show(null);
    expect(transitions, [true, false, true, false, true, false]);
  });

  for (final width in [360.0, 400.0]) {
    testWidgets('standalone mobile dock follows detail at $width', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = Size(width, 890);
      addTearDown(tester.view.reset);
      final settings = PtiloSettingsStore(client: XFixture().client);
      final bubbles = WorkspaceBubbleController();
      addTearDown(settings.dispose);
      addTearDown(bubbles.dispose);
      final opened = ValueNotifier(false);
      addTearDown(opened.dispose);
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: PtiloStandaloneSiteShell(
              activeId: null,
              settingsStore: settings,
              workspace: null,
              sidebarExpanded: false,
              bubbleController: bubbles,
              onSelectId: (_) {},
              onInvokeAction: (_) {},
              onToggleSidebarExpand: () {},
              onCustomizeNavigation: () {},
              onSelectBubble: (_) {},
              onDismissBubble: (_) {},
              reduceDockMotion: true,
              body: ValueListenableBuilder(
                valueListenable: opened,
                builder: (_, show, child) => show
                    ? PtiloDetailOverlayHost(
                        placement: PtiloDetailPlacement.center,
                        isPhone: true,
                        sidebarWidth: 320,
                        onClose: () {},
                        background: const SizedBox(),
                        detail: const SizedBox(),
                      )
                    : const SizedBox(),
              ),
            ),
          ),
        ),
      );
      bool visible() => tester
          .widget<VenireFloatingNavigation>(
            find.byType(VenireFloatingNavigation),
          )
          .visible;
      expect(visible(), isTrue);
      for (final show in [true, false]) {
        opened.value = show;
        await tester.pump();
        await tester.pump();
        expect(visible(), !show);
      }
    });
  }
}
