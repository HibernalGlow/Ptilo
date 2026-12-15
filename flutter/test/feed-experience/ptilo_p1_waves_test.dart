import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/core/ptilo_p1_helpers.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_network_direct/venire_network_direct.dart';
import 'package:venire_quick_review/venire_quick_review.dart';

PtiloBridgeResponse _ok(Object? data) =>
    PtiloBridgeResponse(id: 'p1', ok: true, result: {'ok': true, 'data': data});

final class _MockTransport implements PtiloCoreTransport {
  _MockTransport(this.handler);

  final PtiloBridgeResponse Function(String method, Map<String, Object?> params)
  handler;
  final List<(String, Map<String, Object?>)> calls = [];

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'mock-p1';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, Map<String, Object?>.from(params)));
    return handler(method, params);
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  test('Wave A: QuickReview composite key, page-seen transition, and busy finally cleanup', () async {
    final qr = QuickReviewController(accountId: 7);
    expect(
      QuickReviewController.compositeWorkKey(
        '99',
        sourceId: 'danbooru',
        workType: 'illust',
      ),
      'danbooru:illust:99',
    );
    expect(
      qr.markPageSeen('99', 0, 2, sourceId: 'danbooru'),
      QuickReviewReadState.viewed,
    );
    expect(
      qr.markPageSeen('99', 1, 2, sourceId: 'danbooru'),
      QuickReviewReadState.read,
    );

    await qr.runBusyAction(() async => throw StateError('network down'));
    expect(qr.busy, isFalse);
    expect(qr.error, contains('network down'));
    qr.dispose();
  });

  test('Wave B: PerTargetDirectTransportPolicy isolation, proxy validation, and user/work mute', () async {
    final base = PerTargetDirectTransportPolicy();
    final next = base.withTargetConfig(
      PixivTransportTarget.appApi,
      const DirectTransportConfig(mode: DirectTransportMode.rhttpEch),
    );
    final roundTrip = PerTargetDirectTransportPolicy.fromJson(next.toJson());
    expect(
      roundTrip.configFor(PixivTransportTarget.appApi).mode,
      DirectTransportMode.rhttpEch,
    );
    expect(
      roundTrip.configFor(PixivTransportTarget.oauth).mode,
      DirectTransportMode.rhttpSniBypass,
    );

    final transport = _MockTransport((m, p) {
      if (m == 'network.validate_proxy') {
        final u = p['url']?.toString() ?? '';
        return _ok({
          'valid': u.startsWith('socks5://') || u.startsWith('http://'),
        });
      }
      return _ok({});
    });
    final client = PtiloCoreClient(transport: transport);
    expect(await client.validateProxyUrl('socks5://127.0.0.1:7890'), isTrue);
    expect(await client.validateProxyUrl('ftp://invalid'), isFalse);

    final ctrl = PtiloWorkspaceController(client: client);
    await ctrl.addMuteUser(888, userName: 'spammer');
    await ctrl.addMuteWork(120001, title: 'muted');
    expect(ctrl.mutedUserIds.contains(888), isTrue);
    expect(ctrl.mutedWorkIds.contains(120001), isTrue);
    expect(ctrl.isArtworkMuted(PtiloWorkspaceController.catalog.first), isTrue);
    ctrl.dispose();
  });

  test('Wave C: Dock tab order/hidden, shelf order, multi-search hibernation, provider history & sort fallback', () async {
    final kv = <String, String>{};
    final transport = _MockTransport((m, p) {
      if (m == 'settings.set') {
        kv[p['key'] as String] = p['value'].toString();
        return _ok({'ok': true});
      }
      if (m == 'settings.export') return _ok({'json': jsonEncode(kv)});
      return _ok({});
    });
    final client = PtiloCoreClient(transport: transport);
    final store = PtiloSettingsStore(client: client);

    // GAP-SET-001
    await store.setValue(
      'navigation.dockTabOrder',
      jsonEncode(['ranking', 'discover', 'ranking']),
    );
    await store.setValue('navigation.dockHiddenTabs', jsonEncode(['stats']));
    final resolved = resolvePtiloDockTabs(store);
    expect(resolved.first, PtiloTab.ranking);
    expect(resolved[1], PtiloTab.discover);
    expect(resolved.contains(PtiloTab.stats), isFalse);
    expect(resolved.length, PtiloTab.values.length - 1);

    // GAP-DISC-004
    final shelf = PtiloDiscoverShelfOrderController(settingsStore: store);
    await shelf.pinToTop('pixivision');
    expect(shelf.order.first, 'pixivision');
    expect(kv['discover.shelfOrder'], contains('pixivision'));
    shelf.dispose();

    // GAP-SRCH-001 & GAP-SRCH-002
    final pool = PtiloSearchSessionPool(client: client);
    await pool.updateResults('s1', query: 'ptilopsis', resultIds: ['1', '2']);
    await pool.updateResults('s2', query: 'landscape', resultIds: ['3', '4']);
    await pool.hibernateSessions(['s1']);
    expect(pool.getSession('s1')!.hibernated, isTrue);
    expect(pool.getSession('s1')!.resultIds, isEmpty);
    expect(pool.getSession('s2')!.resultIds, ['3', '4']);
    var reloadedCount = 0;
    await pool.wakeSessionOnly('s1', (q) async {
      reloadedCount++;
      return ['10', '20'];
    });
    expect(reloadedCount, 1);
    expect(pool.getSession('s1')!.resultIds, ['10', '20']);
    pool.dispose();

    // GAP-SRCH-007 & GAP-SRCH-008
    expect(
      PtiloCoreClientP1Ext.resolveSearchSortForAccount(
        requestedSort: 'popular_desc',
        isPremium: false,
      ),
      'popular_preview',
    );
    final hist = PtiloProviderSearchHistory(client: client, maxPerProvider: 2);
    await hist.record('danbooru', 'a');
    await hist.record('danbooru', 'b');
    await hist.record('danbooru', 'c');
    expect(hist.historyFor('danbooru'), ['c', 'b']);
    hist.dispose();

    // GAP-DISC-002
    final feedMenu = buildContextualArtworkMenuActions(
      viewContext: 'discover',
      isBookmarked: false,
      isKept: true,
      isInWatchLater: false,
    );
    expect(
      feedMenu,
      containsAll([
        'bookmark',
        'unkeep',
        'add_watch_later',
        'mute_artist',
        'mute_work',
      ]),
    );
    store.dispose();
  });

  test('Wave D: Sidebar width store, spotlight isolation, ugoira playback, widget edit session', () async {
    var boardImports = 0;
    final kv = <String, String>{};
    final transport = _MockTransport((m, p) {
      if (m == 'settings.set') {
        kv[p['key'] as String] = p['value'].toString();
        return _ok({'ok': true});
      }
      if (m == 'sync.widget_boards.import') {
        boardImports++;
        return _ok({'ok': true});
      }
      return _ok({});
    });
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );

    // GAP-DET-002
    final widths = PtiloWorkspaceSidebarWidthStore(store);
    await widths.saveWidth('artist', 9999);
    expect(widths.widthFor('artist'), 820.0);
    expect(widths.widthFor('detail'), 420.0);

    // GAP-DET-004
    final spotlight = PtiloSpotlightPolicy(store);
    await spotlight.setSpotlightEnabled(
      contextKey: 'discover',
      isPhone: false,
      enabled: true,
    );
    expect(
      spotlight.isSpotlightEnabled(contextKey: 'discover', isPhone: false),
      isTrue,
    );
    expect(
      spotlight.isSpotlightEnabled(contextKey: 'discover', isPhone: true),
      isFalse,
    );

    // GAP-DET-016
    final ugoira = PtiloUgoiraPlaybackController(frameDelaysMs: [50, 50, 50]);
    ugoira.stepFrame();
    expect(ugoira.currentFrame, 1);
    ugoira.pause();
    expect(ugoira.playing, isFalse);
    ugoira.dispose();

    // GAP-ME-003: edit session buffers drag/hide/snap-resize and writes once on commit
    final session = PtiloMeWidgetEditSession(kDefaultMeWidgetPlacements);
    session.reorder(0, 2);
    session.setVisible(PtiloMeWidgetIds.downloads, false);
    session.snapResize(PtiloMeWidgetIds.statistics, 3, 1);
    expect(boardImports, 0);
    await session.commit(store);
    expect(boardImports, 1);
    expect(
      store.mePlacements
          .firstWhere((e) => e.id == PtiloMeWidgetIds.downloads)
          .visible,
      isFalse,
    );
    session.dispose();
    store.dispose();
  });
}
