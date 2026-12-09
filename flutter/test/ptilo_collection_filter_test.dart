import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/ptilo_app.dart';

class _FakeCollectionTransport implements PtiloCoreTransport {
  final List<({String method, Map<String, Object?> params})> calls = [];
  String? keepId;
  bool _connected = false;
  int _seq = 0;

  @override
  String get transportName => 'rust-frb-test';

  @override
  bool get isConnected => _connected;

  @override
  Future<void> connect() async => _connected = true;

  @override
  Future<void> disconnect() async => _connected = false;

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    _connected = true;
    calls.add((method: method, params: Map<String, Object?>.from(params)));
    final id = 'fake_${++_seq}';
    if (method == 'collection.filter') {
      return PtiloBridgeResponse(
        id: id,
        ok: true,
        result: {
          'ok': true,
          'data': {
            'items': [
              {'id': keepId},
            ],
          },
        },
      );
    }
    return PtiloBridgeResponse(id: id, ok: true, result: {'ok': true});
  }
}

void main() {
  test(
    'artist page tag filter routes through Rust collection.filter',
    () async {
      final transport = _FakeCollectionTransport();
      final c = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(c.dispose);
      final works = PtiloWorkspaceController.catalog.take(3).toList();
      transport.keepId = works[1].id;

      expect(c.filterArtistWorksLocally('a1', works), works, reason: '无条件不调用');
      expect(
        transport.calls.where((e) => e.method == 'collection.filter'),
        isEmpty,
      );

      c.setArtistTagFilter('a1', 'ptilopsis');
      c.filterArtistWorksLocally('a1', works);
      await pumpEventQueue();
      final call = transport.calls.lastWhere(
        (e) => e.method == 'collection.filter',
      );
      expect(call.params['scope'], 'artist');
      expect(call.params['tag'], 'ptilopsis');
      expect(c.filterArtistWorksLocally('a1', works).map((w) => w.id), [
        works[1].id,
      ]);
    },
  );

  test('search refine query routes through search_refine scope', () async {
    final transport = _FakeCollectionTransport();
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(c.dispose);
    final items = PtiloWorkspaceController.catalog.take(3).toList();
    transport.keepId = items[0].id;

    expect(c.refineSearchResults(items), items);
    c.setSearchRefineQuery('ptilopsis -solo');
    c.refineSearchResults(items);
    await pumpEventQueue();
    final call = transport.calls.lastWhere(
      (e) => e.method == 'collection.filter',
    );
    expect(call.params['scope'], 'search_refine');
    expect(call.params['query'], 'ptilopsis -solo');
    expect(c.refineSearchResults(items).map((w) => w.id), [items[0].id]);
  });
}
