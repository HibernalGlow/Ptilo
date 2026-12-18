import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_visual.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_design_system/venire_design_system.dart'
    show VenireSwitchListTile;

const _switchKey = ptiloCompleteBatchAdvancesKey;

void main() {
  for (final width in [360.0, 400.0, 1024.0]) {
    testWidgets('top undo at $width restores a scoped batch and disables', (
      tester,
    ) async {
      final (_, _, _, settings) = await _mountFixture(tester);
      if (width == 360) {
        // A saved toolbar predating the new action must still fit.
        await savePtiloTopBarCustomization(
          settings,
          PtiloTopBarCustomization(
            defaultConfig: PtiloTopBarZoneConfig(
              pageActions: [
                for (final id in ['layout', 'presentation', 'reviewSettings'])
                  PtiloHeaderItemRule(
                    id: id,
                    placement: PtiloHeaderItemPlacement.visible,
                  ),
              ],
            ),
          ),
        );
      }
      await tester.binding.setSurfaceSize(Size(width, 900));
      final review = QuickReviewController(
        initialPreferences: const QuickReviewPreferences(batchSize: 2),
        useStackMode: true,
        autoAdvance: true,
      );
      addTearDown(review.dispose);
      final works = PtiloWorkspaceController.catalog.take(4).toList();
      review.startBatch(works.map((art) => art.id).toList());
      final first = review.currentBatch!.id;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: PtiloQuickReviewPage(
              controller: review,
              artworks: works,
              currentIndex: 0,
              onAdvanceIndex: (_) {},
              onTogglePresentation: () {},
              topBarSettingsStore: settings,
              sourceLabel: 'Scoped',
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final undo = find.byKey(const ValueKey('quick_review_undo'));
      final header = find.byKey(const ValueKey('quick_review_header'));
      bool enabled() => tester
          .widget<PtiloCustomizableActionGroup>(
            find.descendant(
              of: header,
              matching: find.byType(PtiloCustomizableActionGroup),
            ),
          )
          .specs
          .singleWhere((spec) => spec.id == 'reviewUndo')
          .enabled;
      expect(undo.hitTestable(), findsOneWidget);
      expect(enabled(), isFalse);
      await tester.tap(
        find.byKey(const ValueKey('quick_review_complete_batch')),
      );
      await tester.pumpAndSettle();
      expect(review.currentBatch!.id, isNot(first));
      expect(review.statuses[works.first.id], QuickReviewReadState.read);
      expect(enabled(), isTrue);
      if (width == 400) {
        // The first keyboard stop in the enabled toolbar must undo, even
        // when the other actions have collapsed into the overflow menu.
        await tester.sendKeyEvent(LogicalKeyboardKey.tab);
        await tester.pump();
        await tester.sendKeyEvent(LogicalKeyboardKey.enter);
      } else {
        await tester.tap(undo);
      }
      await tester.pumpAndSettle();
      expect(review.currentBatch!.id, first);
      expect(review.statuses[works.first.id], QuickReviewReadState.unread);
      expect(enabled(), isFalse);
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('scoped completion separates same-numbered works by site', (
    tester,
  ) async {
    final (_, _, workspace, _) = await _mountFixture(tester);
    final local = PtiloWorkspaceController.catalog.first;
    final external = PtiloArtworkItem(
      id: local.id,
      sourceId: 'danbooru',
      title: 'External',
      translatedTitle: '',
      artistId: local.artistId,
      artistName: local.artistName,
      translatedArtistName: '',
      width: 800,
      height: 1000,
      pageCount: 2,
      bookmarkCount: 0,
      tags: const [],
      topColor: local.topColor,
      bottomColor: local.bottomColor,
      artistStatus: local.artistStatus,
    );
    final key = workspace.quickReviewKeyFor(external);
    expect(key, isNot(local.id));
    final review = QuickReviewController(
      useStackMode: true,
      initialPreferences: const QuickReviewPreferences(
        batchSize: 1,
        filterRead: true,
      ),
    )..startBatch([key]);
    addTearDown(review.dispose);
    review.recordSeenPage(key, 0, pageCount: 2);
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloQuickReviewPage(
            controller: review,
            workspaceController: workspace,
            artworks: [external, local],
            currentIndex: 0,
            onAdvanceIndex: (_) {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final stage = find.byType(PtiloSpringStackReviewStage);
    PtiloArtworkItem shown() =>
        tester.widget<PtiloSpringStackReviewStage>(stage).artworks.single;
    expect(shown(), same(external));
    review.setAutoAdvance(true);
    await tester.tap(find.byKey(const ValueKey('quick_review_complete_batch')));
    await tester.pumpAndSettle();
    expect(shown(), same(local));
    expect(review.statuses[key], QuickReviewReadState.read);
    await tester.tap(find.byKey(const ValueKey('quick_review_undo')));
    await tester.pumpAndSettle();
    expect(shown(), same(external));
    expect(review.statuses[key], QuickReviewReadState.viewed);
    expect(review.statuses.containsKey(local.id), isFalse);
    expect(workspace.quickReview.canUndo, isFalse);
  });

  testWidgets('undo returns to the scrolled feed with its header visible', (
    tester,
  ) async {
    final (_, _, workspace, settings) = await _mountFixture(tester);
    await tester.binding.setSurfaceSize(const Size(400, 760));
    await settings.setValues({
      'quickReview.presentation': 'social',
      _switchKey: true,
    }, optimistic: false);
    await workspace.saveQuickReviewBatchSize(24);
    await workspace.startQuickReviewFromRust(refresh: true);
    final review = workspace.quickReview;
    final first = review.currentBatch!.id;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: ListenableBuilder(
            listenable: workspace,
            builder: (_, _) => PtiloQuickReviewPage(
              controller: review,
              artworks: workspace.quickReviewWorks,
              currentIndex: 0,
              onAdvanceIndex: (_) {},
              settingsStore: settings,
              onStartBatch: workspace.startQuickReviewFromRust,
              onCompleteBatch: workspace.completeQuickReviewFromRust,
              onUndo: workspace.undoQuickReviewFromRust,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final feed = find.byKey(const ValueKey('quick_review_feed'));
    final undo = find.byKey(const ValueKey('quick_review_undo'));
    ScrollController scroll() =>
        tester.widget<CustomScrollView>(feed).controller!;
    await tester.drag(feed, const Offset(0, -420));
    await tester.pumpAndSettle();
    final offset = scroll().offset;
    expect(offset, greaterThan(140));
    expect(review.currentBatch!.scrollOffset, offset.round());
    expect(undo.hitTestable(), findsNothing);
    await tester.tap(find.byKey(const ValueKey('quick_review_complete_batch')));
    await tester.pumpAndSettle();
    expect(review.currentBatch!.id, isNot(first));
    expect(review.statuses['1'], QuickReviewReadState.read);
    expect(undo.hitTestable(), findsOneWidget);
    await tester.tap(undo);
    await tester.pumpAndSettle();
    expect(review.currentBatch!.id, first);
    expect(review.statuses['1'], QuickReviewReadState.unread);
    expect(scroll().offset, closeTo(offset, 1));
    expect(undo.hitTestable(), findsOneWidget);
    expect(review.canUndo, isFalse);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('switching cards has its own undo history', (tester) async {
    final works = PtiloWorkspaceController.catalog.take(4).toList();
    final review = QuickReviewController(useStackMode: true)
      ..startBatch(works.map((art) => art.id).toList())
      ..markWorkStatus(works.first.id, QuickReviewReadState.read);
    addTearDown(review.dispose);
    int getIndex() => tester
        .widget<PtiloSpringStackReviewStage>(
          find.byType(PtiloSpringStackReviewStage),
        )
        .currentIndex;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloQuickReviewPage(
            controller: review,
            artworks: works,
            currentIndex: 0,
            onAdvanceIndex: (_) {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final undo = find.byKey(const ValueKey('ptilo_quick_review_undo_btn'));
    final next = find.byKey(const ValueKey('ptilo_quick_review_next_btn'));
    expect(tester.widget<IconButton>(undo).onPressed, isNull);
    await tester.tap(next);
    await tester.pumpAndSettle();
    expect(getIndex(), 1);
    await tester.tap(undo);
    await tester.pumpAndSettle();
    expect(getIndex(), 0);
    expect(tester.widget<IconButton>(undo).onPressed, isNull);
    expect(review.canUndo, isTrue);
    expect(review.statuses[works.first.id], QuickReviewReadState.read);
    await tester.tap(find.byKey(const ValueKey('quick_review_undo')));
    await tester.pumpAndSettle();
    expect(review.statuses[works.first.id], QuickReviewReadState.unread);
    expect(review.canUndo, isFalse);
  });

  testWidgets(
    'saves six and auto-advance, reloads them, and opens the next batch',
    (tester) async {
      final backend = _ReviewBackend();
      final client = PtiloCoreClient(transport: backend);
      PtiloWorkspaceController newWorkspace() {
        final workspace = PtiloWorkspaceController(client: client);
        addTearDown(workspace.dispose);
        return workspace;
      }

      PtiloSettingsStore newSettings() {
        final settings = PtiloSettingsStore(client: client);
        addTearDown(settings.dispose);
        return settings;
      }

      Future<void> mount(
        PtiloWorkspaceController workspace,
        PtiloSettingsStore settings,
      ) async {
        await workspace.syncQuickReviewForActiveAccount();
        await settings.hydrate();
        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: ListenableBuilder(
                listenable: workspace,
                builder: (_, _) => PtiloQuickReviewPage(
                  controller: workspace.quickReview,
                  artworks: workspace.quickReviewWorks,
                  currentIndex: 0,
                  onAdvanceIndex: (_) {},
                  settingsStore: settings,
                  ready: workspace.quickReviewReady,
                  onStartBatch: workspace.startQuickReviewFromRust,
                  onSavePreferences: workspace.saveQuickReviewPreferences,
                  onCompleteBatch: workspace.completeQuickReviewFromRust,
                  onUndo: workspace.undoQuickReviewFromRust,
                  onAdvanceBatch: workspace.advanceQuickReviewFromRust,
                  onRestoreBatch: workspace.restoreQuickReviewWorks,
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
      }

      Future<void> openOptions() async {
        await tester.tap(find.byKey(const ValueKey('quick_review_settings')));
        await tester.pumpAndSettle();
      }

      const switchFinder = ValueKey('quick_review_auto_advance');
      final size = find.byType(TextField);
      final save = find.widgetWithText(FilledButton, '保存并应用');
      final complete = find.byKey(
        const ValueKey('quick_review_complete_batch'),
      );
      final workspace = newWorkspace();
      await mount(workspace, newSettings());
      expect(backend.calls, isNot(contains('quick_review.start')));
      await openOptions();
      await tester.ensureVisible(find.byKey(switchFinder));
      await tester.tap(find.byKey(switchFinder));
      await tester.pumpAndSettle();
      expect(backend.settings[_switchKey], isTrue);
      await tester.ensureVisible(size);
      await tester.enterText(size, '6');
      FocusManager.instance.primaryFocus?.unfocus();
      await tester.pumpAndSettle();
      await tester.ensureVisible(save);
      await tester.tap(save);
      await tester.pumpAndSettle();
      expect(
        backend.calls,
        containsAllInOrder([
          'quick_review.save_preferences',
          'quick_review.start',
        ]),
      );
      expect(workspace.quickReviewWorks.map((w) => w.id), [
        '1',
        '2',
        '3',
        '4',
        '5',
        '6',
      ]);

      // Remount with fresh controllers: neither preference can come from memory.
      await tester.pumpWidget(const SizedBox.shrink());
      final reopened = newWorkspace();
      await mount(reopened, newSettings());
      expect(reopened.quickReviewWorks, hasLength(6));
      await openOptions();
      expect(
        tester.widget<VenireSwitchListTile>(find.byKey(switchFinder)).value,
        isTrue,
      );
      expect(tester.widget<TextField>(size).controller?.text, '6');
      final close = find.text('关闭');
      await tester.ensureVisible(close);
      await tester.tap(close);
      await tester.pumpAndSettle();

      final stage = find.byType(PtiloSpringStackReviewStage);
      tester.widget<PtiloSpringStackReviewStage>(stage).onAdvanceIndex(3);
      await tester.pumpAndSettle();
      expect(tester.widget<PtiloSpringStackReviewStage>(stage).currentIndex, 3);
      backend.calls.clear();
      await tester.tap(complete);
      await tester.pumpAndSettle();
      expect(backend.calls, [
        'quick_review.mark_batch_read',
        'quick_review.advance',
        'quick_review.load',
      ]);
      expect(reopened.quickReview.statuses['6'], QuickReviewReadState.read);
      expect(reopened.quickReviewWorks.map((w) => w.id), [
        '7',
        '8',
        '9',
        '10',
        '11',
        '12',
      ]);
      expect(find.text(t.ptilo.start_review), findsNothing);
      expect(tester.widget<PtiloSpringStackReviewStage>(stage).currentIndex, 0);
      expect(find.byKey(const ValueKey('quick_review_feed')), findsOneWidget);

      // Turning the switch off applies immediately, without saving batch options.
      await openOptions();
      await tester.ensureVisible(find.byKey(switchFinder));
      await tester.tap(find.byKey(switchFinder));
      await tester.pumpAndSettle();
      await tester.ensureVisible(close);
      await tester.tap(close);
      await tester.pumpAndSettle();
      backend.calls.clear();
      await tester.tap(complete);
      await tester.pumpAndSettle();
      expect(backend.calls, [
        'quick_review.mark_batch_read',
        'quick_review.load',
      ]);
      expect(reopened.quickReview.currentBatch?.workIds.first, '7');
      expect(reopened.quickReview.statuses['12'], QuickReviewReadState.read);
      expect(backend.settings[_switchKey], isFalse);

      final undo = find.byKey(const ValueKey('quick_review_undo'));
      expect(
        find.descendant(
          of: find.byKey(const ValueKey('quick_review_header')),
          matching: undo,
        ),
        findsOneWidget,
      );
      backend.calls.clear();
      await tester.tap(undo);
      await tester.pumpAndSettle();
      expect(reopened.quickReview.currentBatch?.workIds.first, '7');
      expect(reopened.quickReview.statuses['12'], QuickReviewReadState.unread);
      expect(reopened.quickReview.statuses['6'], QuickReviewReadState.read);
      await tester.tap(undo);
      await tester.pumpAndSettle();
      expect(backend.calls, ['quick_review.undo', 'quick_review.undo']);
      expect(reopened.quickReviewWorks.map((w) => w.id), [
        '1',
        '2',
        '3',
        '4',
        '5',
        '6',
      ]);
      expect(tester.widget<PtiloSpringStackReviewStage>(stage).currentIndex, 3);
      expect(reopened.quickReview.statuses['6'], QuickReviewReadState.unread);
      expect(reopened.quickReview.canGoNextSavedBatch, isTrue);
      expect(reopened.quickReview.canUndo, isFalse);
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );

  testWidgets('a queued completion cannot mark a replacement account', (
    tester,
  ) async {
    final (backend, _, _, settings) = await _mountFixture(tester);
    final works = PtiloWorkspaceController.catalog.take(2).toList();
    final review = QuickReviewController(accountId: 11)
      ..startBatch(works.map((work) => work.id).toList());
    addTearDown(review.dispose);
    final calls = <int>[];
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloQuickReviewPage(
            controller: review,
            artworks: works,
            currentIndex: 0,
            onAdvanceIndex: (_) {},
            settingsStore: settings,
            onCompleteBatch: ({required autoAdvance}) async {
              calls.add(review.accountId);
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final gate = backend.settingsGate = Completer<void>();
    final pending = settings.setValue(_switchKey, true);
    final complete = find.byKey(const ValueKey('quick_review_complete_batch'));
    await tester.tap(complete);
    await tester.pump();
    review
      ..restoreFromJson(null, accountId: 22)
      ..startBatch(works.map((work) => work.id).toList());
    gate.complete();
    await pending;
    await tester.pumpAndSettle();
    expect(calls, isEmpty);
    await tester.tap(complete);
    await tester.pumpAndSettle();
    expect(calls, [22]);
  });

  testWidgets('failed advance and failed undo leave completion retryable', (
    tester,
  ) async {
    final (backend, _, workspace, _) = await _mountFixture(tester);
    await workspace.saveQuickReviewBatchSize(6);
    await workspace.startQuickReviewFromRust(refresh: true);
    final review = workspace.quickReview;
    final first = review.currentBatch!.id;
    backend.failAdvance = true;
    await workspace.completeQuickReviewFromRust(autoAdvance: true);
    expect(review.error, contains('advance failure'));
    expect(review.currentBatch!.id, first);
    expect(review.canUndo, isTrue);
    backend.rejectUndo = true;
    await workspace.undoQuickReviewFromRust();
    expect(review.error, contains('undo failure'));
    expect(review.canUndo, isTrue);
    expect(review.statuses['1'], QuickReviewReadState.read);
    backend.rejectUndo = false;
    await workspace.undoQuickReviewFromRust();
    expect(review.currentBatch!.id, first);
    expect(review.statuses['1'], QuickReviewReadState.unread);
    expect(review.canUndo, isFalse);
    expect(review.error, isNull);
  });

  testWidgets('global batch size patch persists without starting', (
    tester,
  ) async {
    final (backend, client, workspace, _) = await _mountFixture(tester);
    backend.calls.clear();
    expect(await workspace.saveQuickReviewBatchSize(6), isTrue);
    expect(backend.calls, [
      'quick_review.save_preferences',
      'quick_review.load',
    ]);
    expect(workspace.quickReview.preferences.batchSize, 6);
    expect(workspace.quickReview.currentBatch, isNull);

    final reopened = PtiloWorkspaceController(client: client);
    addTearDown(reopened.dispose);
    await reopened.syncQuickReviewForActiveAccount();
    await reopened.startQuickReviewFromRust(refresh: true);
    expect(reopened.quickReviewWorks, hasLength(6));
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('global preferences feed the review dialog after reload', (
    tester,
  ) async {
    final (backend, client, workspace, settings) = await _mountFixture(tester);
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: ListenableBuilder(
            listenable: Listenable.merge([workspace, settings]),
            builder: (_, _) => PtiloVisualSettingsDetailPane(
              section: PtiloSettingSection.quickReview,
              controller: workspace,
              settingsStore: settings,
              sidebarExpanded: true,
              onToggleSidebarExpanded: () {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    backend.calls.clear();
    final source = find.widgetWithText(
      PtiloConnectedPillGroup<QuickReviewSource>,
      t.ptilo.bookmark,
    );
    await tester.ensureVisible(source);
    await tester.tap(
      find.descendant(of: source, matching: find.text(t.ptilo.bookmark)),
    );
    await tester.pumpAndSettle();
    expect(backend.calls, [
      'quick_review.save_preferences',
      'quick_review.load',
    ]);
    expect(
      workspace.quickReview.preferences.source,
      QuickReviewSource.bookmarks,
    );
    final layout = find.widgetWithText(
      PtiloConnectedPillGroup<String>,
      t.ptilo.feed,
    );
    await tester.ensureVisible(layout);
    await tester.tap(
      find.descendant(of: layout, matching: find.text(t.ptilo.feed)),
    );
    await tester.pumpAndSettle();
    expect(backend.settings['quickReview.presentation'], 'social');

    final reopened = PtiloWorkspaceController(client: client);
    final reloadedSettings = PtiloSettingsStore(client: client);
    addTearDown(reopened.dispose);
    addTearDown(reloadedSettings.dispose);
    await reopened.syncQuickReviewForActiveAccount();
    await reloadedSettings.hydrate();
    await _openFixtureOptions(tester, reopened, reloadedSettings);
    expect(
      tester
          .widget<ChoiceChip>(
            find.widgetWithText(ChoiceChip, QuickReviewSource.bookmarks.label),
          )
          .selected,
      isTrue,
    );
    expect(
      tester
          .widget<ChoiceChip>(
            find.byKey(const ValueKey('quick_review_layout_social')),
          )
          .selected,
      isTrue,
    );
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('failed save keeps the draft open and can be retried', (
    tester,
  ) async {
    final (backend, _, workspace, settings) = await _mountFixture(tester);
    backend.rejectPreferences = true;
    await _openFixtureOptions(tester, workspace, settings);
    final size = find.byType(TextField);
    final save = find.widgetWithText(FilledButton, '保存并应用');
    await tester.ensureVisible(size);
    await tester.enterText(size, '6');
    FocusManager.instance.primaryFocus?.unfocus();
    await tester.pumpAndSettle();
    await tester.ensureVisible(save);
    await tester.tap(save);
    await tester.pumpAndSettle();
    final inlineError = find.byKey(
      const ValueKey('quick_review_preferences_save_error'),
    );
    expect(
      find.descendant(
        of: inlineError,
        matching: find.textContaining('Fixture write rejected'),
      ),
      findsOneWidget,
    );
    expect(tester.widget<TextField>(size).controller?.text, '6');
    expect(workspace.quickReview.preferences.batchSize, 100);
    expect(backend.calls, isNot(contains('quick_review.start')));

    backend.rejectPreferences = false;
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(save, findsNothing);
    expect(workspace.quickReview.preferences.batchSize, 6);
    expect(workspace.quickReviewWorks, hasLength(6));
    await tester.pumpWidget(const SizedBox.shrink());
  });

  test('failed refill keeps the saved size and can be retried', () async {
    final backend = _ReviewBackend()..failNextStart = true;
    final workspace = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: backend),
    );
    addTearDown(workspace.dispose);
    await workspace.syncQuickReviewForActiveAccount();
    await workspace.saveQuickReviewPreferences(
      workspace.quickReview.preferences.copyWith(batchSize: 6),
    );
    expect(workspace.quickReview.preferences.batchSize, 6);
    expect(workspace.quickReview.error, contains('Fixture refill failure'));
    expect(workspace.quickReview.currentBatch, isNull);
    await workspace.startQuickReviewFromRust(refresh: true);
    expect(workspace.quickReviewWorks, hasLength(6));
    expect(workspace.quickReview.error, isNull);
  });
}

Future<
  (
    _ReviewBackend,
    PtiloCoreClient,
    PtiloWorkspaceController,
    PtiloSettingsStore,
  )
>
_mountFixture(WidgetTester tester) async {
  await tester.binding.setSurfaceSize(const Size(1250, 1100));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  final backend = _ReviewBackend();
  final client = PtiloCoreClient(transport: backend);
  final workspace = PtiloWorkspaceController(client: client);
  final settings = PtiloSettingsStore(client: client);
  addTearDown(workspace.dispose);
  addTearDown(settings.dispose);
  await workspace.syncQuickReviewForActiveAccount();
  await settings.hydrate();
  return (backend, client, workspace, settings);
}

Future<void> _openFixtureOptions(
  WidgetTester tester,
  PtiloWorkspaceController workspace,
  PtiloSettingsStore settings,
) async {
  await tester.pumpWidget(
    MaterialApp(
      home: Scaffold(
        body: ListenableBuilder(
          listenable: workspace,
          builder: (_, _) => PtiloQuickReviewPage(
            controller: workspace.quickReview,
            workspaceController: workspace,
            artworks: workspace.quickReviewWorks,
            currentIndex: 0,
            onAdvanceIndex: (_) {},
            settingsStore: settings,
            ready: workspace.quickReviewReady,
            onSavePreferences: workspace.saveQuickReviewPreferences,
            onStartBatch: workspace.startQuickReviewFromRust,
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  await tester.tap(find.byKey(const ValueKey('quick_review_settings')));
  await tester.pumpAndSettle();
}

final class _ReviewBackend implements PtiloCoreTransport {
  final calls = <String>[];
  final settings = <String, Object>{};
  final _prefs = <String, Object?>{};
  final _batches = <Map<String, Object?>>[];
  final _statuses = <String, String>{};
  final _undo = <Map<String, Object?>>[];
  int _idx = -1;
  bool failNextStart = false;
  bool failAdvance = false;
  bool rejectUndo = false;
  bool rejectPreferences = false;
  Completer<void>? settingsGate;

  @override
  String get transportName => 'rust-frb-fixture-review-persistence';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  Map<String, Object?>? get _current => _idx < 0 ? null : _batches[_idx];

  Map<String, Object?> _work(String id) => {
    'id': int.parse(id),
    'title': 'Work $id',
    'width': 800,
    'height': 1000,
  };

  Map<String, Object?> _snapshot() => {
    'accountId': 0,
    'state': {
      'accountId': 0,
      'preferences': Map.of(_prefs),
      'batchHistory': List.of(_batches),
      'batchHistoryIndex': _idx,
      'statuses': Map.of(_statuses),
      'undoStack': List.of(_undo),
    },
  };

  Map<String, Object?> _batchPayload() => {
    'currentBatch': _current,
    'works': [
      for (final id
          in _current?['workIds'] as List<String>? ?? const <String>[])
        _work(id),
    ],
  };

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add(method);
    Map<String, Object?> data;
    switch (method) {
      case 'settings.set':
        await settingsGate?.future;
        final key = params['key']! as String;
        final raw = params['value']! as String;
        settings[key] = key == _switchKey ? raw == 'true' : raw;
        data = {};
      case 'settings.export':
        data = {
          'json': jsonEncode({
            'quickReview': {
              'autoEnterReview': false,
              'presentation': ?settings['quickReview.presentation'],
            },
            'ptiloExtensions': {
              if (settings.containsKey(_switchKey))
                'completeBatchAdvances': settings[_switchKey],
            },
          }),
        };
      case 'settings.get':
        data = {'value': settings[params['key']]?.toString()};
      case 'quick_review.save':
        final state = params['state']! as Map;
        final history = state['batchHistory'] as List;
        _batches[_idx] = history[_idx] as Map<String, Object?>;
        data = {};
      case 'quick_review.load':
        data = _snapshot();
      case 'quick_review.save_preferences':
        if (rejectPreferences) throw StateError('Fixture write rejected');
        _prefs.addAll((params['preferences']! as Map).cast());
        _batches.clear();
        _idx = -1;
        data = {'currentBatch': null};
      case 'quick_review.start':
      case 'quick_review.advance':
        if (failAdvance && method == 'quick_review.advance') {
          throw StateError('advance failure');
        }
        if (failNextStart && method == 'quick_review.start') {
          failNextStart = false;
          throw StateError('Fixture refill failure');
        }
        if (method == 'quick_review.advance' || _idx < 0) {
          _idx++;
          final size = _prefs['batchSize'] as int? ?? 100;
          _batches.add({
            'id': 'batch-$_idx',
            'workIds': List.generate(size, (i) => '${_idx * size + i + 1}'),
          });
        }
        data = params['refresh'] == true || method == 'quick_review.advance'
            ? _batchPayload()
            : {'currentBatch': _current};
      case 'illustration.detail':
        data = {'summary': _work('${params['illustId']}')};
      case 'quick_review.mark_batch_read':
        final previous = <String, String>{};
        for (final id in _current!['workIds']! as List<String>) {
          previous[id] = _statuses[id] ?? 'unread';
          _statuses[id] = 'read';
        }
        _undo.add({'batchId': _current!['id'], 'previousStatuses': previous});
        data = {'currentBatch': _current, 'marked': previous.length};
      case 'quick_review.undo':
        if (rejectUndo) throw StateError('undo failure');
        final entry = _undo.removeLast();
        _idx = _batches.indexWhere((b) => b['id'] == entry['batchId']);
        _statuses.addAll(entry['previousStatuses'] as Map<String, String>);
        data = {
          if (params['includeState'] == true) ..._snapshot(),
          'currentBatch': _current,
          'changed': true,
          'undone': true,
        };
      default:
        return const PtiloBridgeResponse(id: 'unsupported', ok: false);
    }
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}
