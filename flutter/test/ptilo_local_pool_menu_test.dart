import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

class _PoolTransport implements PtiloCoreTransport {
  final pools = <Map<String, Object?>>[];
  @override
  String get transportName => 'local-pool-fixture';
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
    if (method == 'pool.create') pools.add({...params, 'poolId': '1'});
    if (method == 'pool.delete') {
      pools.removeWhere((p) => p['poolId'] == params['poolId']);
    }
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: switch (method) {
        'pool.list' => {'ok': true, 'data': pools},
        'pool.create' => pools.single,
        _ => {'ok': true},
      },
    );
  }
}

void main() {
  for (final width in [360.0, 760.0]) {
    testWidgets(
      'local tab manages pools only from the overflow menu at $width',
      (tester) async {
        await tester.binding.setSurfaceSize(Size(width, 890));
        addTearDown(() => tester.binding.setSurfaceSize(null));
        final transport = _PoolTransport();
        final client = PtiloCoreClient(transport: transport);
        final c = PtiloWorkspaceController(client: client);
        final store = PtiloSettingsStore(client: client);
        addTearDown(c.dispose);
        addTearDown(store.dispose);

        await tester.pumpWidget(
          MaterialApp(
            home: VenireExpressiveThemeBridge(
              child: Scaffold(
                body: PtiloSearchView(
                  controller: c,
                  initialLocalTab: true,
                  settingsStore: width == 360 ? null : store,
                  onOpenDetail: (_) {},
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
        final seed = find.byKey(const ValueKey('ptilo_pool_seed_input'));
        expect(seed, findsNothing);
        await tester.tap(find.byTooltip(t.ptilo.more_actions).last);
        await tester.pumpAndSettle();
        await tester.tap(
          find.byKey(const ValueKey('ptilo_search_pools_sheet_btn')),
        );
        await tester.pumpAndSettle();
        await tester.enterText(seed, ' sky ');
        await tester.tap(find.byKey(const ValueKey('ptilo_pool_create_btn')));
        await tester.pumpAndSettle();
        expect(c.localPools.single.seedQuery, 'sky');
        expect(c.localPools.single.sourceId, 'danbooru');
        expect(find.text(t.ptilo.tag_pool_seed(ph1: 'sky')), findsOneWidget);
        await tester.tap(find.byKey(const ValueKey('ptilo_pool_delete_1')));
        await tester.pumpAndSettle();
        expect(c.localPools, isEmpty);
        expect(transport.pools, isEmpty);
        expect(tester.takeException(), isNull);
      },
    );
  }
}
