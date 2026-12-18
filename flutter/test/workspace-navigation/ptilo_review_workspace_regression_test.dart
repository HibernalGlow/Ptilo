import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

void main() {
  test('review histories are shared only within a site and account', () {
    final workspace = _workspace(_ControlledTransport());
    const external = PtiloActiveSiteContext(
      workspaceId: 'local',
      sourceId: 'other',
      engine: 'other',
      displayName: 'Other',
      archetype: PtiloSiteArchetype.booru,
    );
    final pixiv = workspace.quickReviewForSite(PtiloActiveSiteContext.pixivDefault);
    expect(pixiv, same(workspace.quickReview));
    final local = workspace.quickReviewForSite(external)
      ..startBatch(['1'])
      ..completeBatch([]);
    expect(workspace.quickReviewForSite(external), same(local));
    expect(local.canUndo, isTrue);
    expect(pixiv.canUndo, isFalse);
    workspace.accounts = [_account(22)];
    expect(workspace.quickReviewForSite(external).canUndo, isFalse);
  });

  test(
    'failed, malformed and wrong-account loads leave the snapshot intact',
    () async {
      final backend = _ControlledTransport();
      final workspace = _workspace(backend);
      workspace.quickReview
        ..startBatch(['201', '202'])
        ..markWorkStatus('201', QuickReviewReadState.read);
      final original = workspace.quickReview.toJson();

      final responses = [
        const PtiloBridgeResponse(
          id: '1',
          ok: false,
          error: PtiloBridgeError(code: 'DB_UNAVAILABLE', message: 'offline'),
        ),
        _ok({
          'accountId': 0,
          'state': {'accountId': 0, 'batchSeq': 'bad'},
        }),
        _ok({
          'accountId': 0,
          'state': {'accountId': 42},
        }),
        _ok({'accountId': 0, 'state': []}),
        _ok({'accountId': 0}),
      ];
      for (final result in responses) {
        final load = workspace.syncQuickReviewForActiveAccount();
        (await backend.next('quick_review.load')).complete(result);
        await load;
        expect(workspace.quickReview.toJson(), original);
        expect(workspace.quickReview.canUndo, isTrue);
        expect(workspace.lastBackendError, isNotNull);
      }
      workspace.quickReview.endBatch();
      await workspace.quickReview.pendingPersistence;
      expect(backend.methods, everyElement('quick_review.load'));
    },
  );

  test('late account response cannot replace a newer empty account', () async {
    final backend = _ControlledTransport();
    final workspace = _workspace(backend);
    workspace.accounts = [_account(11)];
    final first = workspace.syncQuickReviewForActiveAccount();
    final oldRequest = await backend.next('quick_review.load');
    workspace.accounts = [_account(22)];
    final second = workspace.syncQuickReviewForActiveAccount();
    (await backend.next('quick_review.load'))
        .complete(_ok({'accountId': 22, 'state': null}));
    await second;
    oldRequest.complete(
      _ok({
        'accountId': 11,
        'state': {
          'accountId': 11,
          'statuses': {'1': 'read'},
        },
      }),
    );
    await first;
    expect(workspace.quickReview.accountId, 22);
    expect(workspace.quickReview.statuses, isEmpty);
  });

  test('reset snapshots write in order and a failed write does not stall the queue', () async {
    final backend = _ControlledTransport();
    final workspace = _workspace(backend);
    final load = workspace.syncQuickReviewForActiveAccount();
    (await backend.next('quick_review.load'))
        .complete(_ok({'accountId': 0, 'state': null}));
    await load;
    final review = workspace.quickReview;
    review.startBatch(['201', '202']);
    final first = await backend.next('quick_review.save');
    review.resetRead(QuickReviewResetScope.currentBatch);
    expect(backend.methods, ['quick_review.load', 'quick_review.save']);
    first.complete(
      const PtiloBridgeResponse(
        id: '1',
        ok: false,
        error: PtiloBridgeError(code: 'SAVE_FAILED', message: 'disk busy'),
      ),
    );
    final reset = await backend.next('quick_review.save');
    final state = reset.params['state'] as Map;
    expect(state['batchHistory'], isEmpty);
    expect(state['resetTombstones'], contains('201'));
    expect(reset.params['accountId'], 0);
    expect(workspace.lastBackendError, contains('SAVE_FAILED'));
    reset.complete(_ok({'saved': true}));
    await review.pendingPersistence;
    expect(backend.methods.where((m) => m == 'quick_review.reset'), isEmpty);
  });

  test(
    'closing and reopening a novel bubble rejects the old load result',
    () async {
      final backend = _ControlledTransport();
      final workspace = _workspace(backend);
      const bubble = WorkspaceBubbleItem(
        workspaceId: 'novel:42',
        displayTitle: 'Sample',
        kind: WorkspaceBubbleKind.novel,
      );
      workspace.bubbles.openOrFocus(bubble);
      final old = workspace.loadNovelContent(bubble.workspaceId);
      final oldRequest = await backend.next('novel.read');
      workspace.bubbles.dismissWorkspace(bubble.workspaceId);
      workspace.bubbles.openOrFocus(bubble);
      oldRequest.complete(_ok({'id': 42, 'title': 'Old'}));
      await old;
      expect(workspace.novelReadCache, isEmpty);

      final fresh = workspace.loadNovelContent(bubble.workspaceId);
      (await backend.next('novel.read'))
          .complete(_ok({'id': 42, 'title': 'Current'}));
      await fresh;
      expect(workspace.novelReadCache[bubble.workspaceId]?.title, 'Current');
    },
  );

  for (final panel in [SpecialPanelKind.quickReview, SpecialPanelKind.search]) {
    testWidgets('$panel opens the selected artwork inside its own bubble', (
      tester,
    ) async {
      final workspace = _workspace(_ControlledTransport());
      workspace.bubbles.openSpecialPanel(panel);
      final bubbleId = workspace.bubbles.activeWorkspace!.workspaceId;
      final art = PtiloWorkspaceController.catalog.last;
      workspace.openBubbleDetail(bubbleId, art, page: 2);
      await tester.binding.setSurfaceSize(const Size(1200, 900));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: ListenableBuilder(
                listenable: workspace.bubbles,
                builder: (context, _) => PtiloBubbleWorkspaceHost(
                  controller: workspace,
                  onOpenDetail: (_) => fail('detail escaped bubble'),
                ),
              ),
            ),
          ),
        ),
      );
      final detail = tester.widget<PtiloLiveDetailHost>(
        find.byType(PtiloLiveDetailHost),
      );
      expect(detail.artwork, same(art));
      expect(detail.initialPage, 2);
      expect(workspace.bubbles.popOneLevel(), isTrue);
      await tester.pump();
      expect(find.byType(PtiloLiveDetailHost), findsNothing);
      expect(workspace.bubbles.activeWorkspace?.workspaceId, bubbleId);
      expect(workspace.bubbleDetail(bubbleId, art.id), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump(const Duration(milliseconds: 100));
    });
  }
}

PtiloWorkspaceController _workspace(_ControlledTransport backend) {
  final workspace = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: backend),
  );
  addTearDown(workspace.dispose);
  return workspace;
}

PtiloAccountSummary _account(int id) => PtiloAccountSummary(
  userId: id,
  userName: '$id',
  userAccount: '$id',
  isActive: true,
);
PtiloBridgeResponse _ok(Map<String, Object?> data) =>
    PtiloBridgeResponse(id: 'ok', ok: true, result: {'ok': true, 'data': data});

final class _Request {
  _Request(this.method, this.params);
  final String method;
  final Map<String, Object?> params;
  final _result = Completer<PtiloBridgeResponse>();
  void complete(PtiloBridgeResponse response) => _result.complete(response);
}

final class _ControlledTransport implements PtiloCoreTransport {
  final _calls = <_Request>[];
  final methods = <String>[];
  @override
  String get transportName => 'review-workspace-test';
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
  ]) {
    if (!method.startsWith('quick_review.') && method != 'novel.read') {
      return Future.value(
        const PtiloBridgeResponse(id: 'unsupported', ok: false),
      );
    }
    methods.add(method);
    final request = _Request(method, params);
    _calls.add(request);
    return request._result.future;
  }

  Future<_Request> next(String method) async {
    await Future<void>.delayed(Duration.zero);
    expect(_calls, isNotEmpty, reason: 'expected a $method call');
    final request = _calls.removeAt(0);
    expect(request.method, method);
    return request;
  }
}
