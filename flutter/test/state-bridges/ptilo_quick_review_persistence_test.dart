import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_visual.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_quick_review/venire_quick_review.dart';

const _switchKey = ptiloCompleteBatchAdvancesKey;

void main() {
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
        tester.widget<SwitchListTile>(find.byKey(switchFinder)).value,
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
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );

  testWidgets('global settings saves the same batch size without starting', (
    tester,
  ) async {
    final backend = _ReviewBackend();
    final client = PtiloCoreClient(transport: backend);
    final workspace = PtiloWorkspaceController(client: client);
    final settings = PtiloSettingsStore(client: client);
    addTearDown(workspace.dispose);
    addTearDown(settings.dispose);
    await workspace.syncQuickReviewForActiveAccount();
    await settings.hydrate();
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
    final size = find.byKey(const ValueKey('quick_review_global_batch_size'));
    final save = find.byKey(const ValueKey('quick_review_global_save_size'));
    final pane = find.byKey(const ValueKey('settings_pane_quickReview'));
    await tester.scrollUntilVisible(
      size,
      400,
      scrollable: find
          .descendant(of: pane, matching: find.byType(Scrollable))
          .first,
    );
    await tester.enterText(size, '6');
    FocusManager.instance.primaryFocus?.unfocus();
    await tester.pumpAndSettle();
    await tester.ensureVisible(save);
    backend.calls.clear();
    await tester.tap(save);
    await tester.pumpAndSettle();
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
    await tester.tap(
      find.byKey(const ValueKey('qr_source_QuickReviewSource.bookmarks')),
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
    await tester.tap(find.byKey(const ValueKey('qr_layout_social')));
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
  int _idx = -1;
  bool failNextStart = false;
  bool rejectPreferences = false;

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
        final key = params['key']! as String;
        final raw = params['value']! as String;
        settings[key] = key == _switchKey ? raw == 'true' : raw;
        data = {};
      case 'settings.export':
        data = {
          'json': jsonEncode({
            'quickReview': {
              'autoEnterReview': false,
              if (settings['quickReview.presentation'] case final layout?)
                'presentation': layout,
            },
            'ptiloExtensions': {
              if (settings.containsKey(_switchKey))
                'completeBatchAdvances': settings[_switchKey],
            },
          }),
        };
      case 'settings.get':
        data = {'value': settings[params['key']]?.toString()};
      case 'quick_review.load':
        data = {
          'accountId': 0,
          'state': {
            'accountId': 0,
            'preferences': Map.of(_prefs),
            'batchHistory': List.of(_batches),
            'batchHistoryIndex': _idx,
            'statuses': Map.of(_statuses),
          },
        };
      case 'quick_review.save_preferences':
        if (rejectPreferences) throw StateError('Fixture write rejected');
        _prefs.addAll((params['preferences']! as Map).cast());
        _batches.clear();
        _idx = -1;
        data = {'currentBatch': null};
      case 'quick_review.start':
      case 'quick_review.advance':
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
        for (final id in _current!['workIds']! as List<String>) {
          _statuses[id] = 'read';
        }
        data = {'currentBatch': _current};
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
