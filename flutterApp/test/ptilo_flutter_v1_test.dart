import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/main.dart';
import 'package:ptilo_flutter/rpc/ptilo_rpc_models.dart';
import 'package:ptilo_flutter/rpc/ptilo_rpc_transport.dart';

class _InMemoryPtiloTransport implements PtiloRpcTransport {
  final _events = StreamController<PtiloRpcEvent>.broadcast();
  final Set<int> _keeps = <int>{1001};
  final Set<int> _bookmarks = <int>{};

  @override
  String get transportLabel => 'in-memory-test';

  @override
  Stream<PtiloRpcEvent> get events => _events.stream;

  @override
  Future<Map<String, dynamic>> invoke(String method, Map<String, dynamic> params) async {
    switch (method) {
      case 'system.health':
        return {'ok': true, 'data': {'status': 'ok', 'platform': 'test', 'protocol': '1'}};
      case 'auth.status':
        return {'ok': true, 'data': {'authenticated': false, 'totalAccounts': 0}};
      case 'feed.home':
        return {
          'ok': true,
          'data': {
            'items': [
              {
                'id': 1001,
                'title': '抚云间测试插画',
                'authorId': 42,
                'authorName': 'Ptilopsis',
                'width': 1200,
                'height': 1600,
                'pageCount': 2,
                'totalBookmarks': 520,
                'isBookmarked': _bookmarks.contains(1001),
                'tags': ['白面鸮', '明日方舟'],
                'previewUrl': '',
              },
            ],
          },
        };
      case 'search.trending_tags':
        return {
          'ok': true,
          'data': [
            {'tag': 'アークナイツ', 'translatedName': '明日方舟'},
          ],
        };
      case 'keep.list':
        return {
          'ok': true,
          'data': {
            'items': _keeps.map((id) => {'artworkId': id, 'createdAt': 1700000000000}).toList(),
          },
        };
      case 'keep.toggle':
        final id = (params['artworkId'] as num).toInt();
        final added = !_keeps.remove(id);
        if (added) _keeps.add(id);
        _events.add(PtiloRpcEvent(event: 'keep.changed', payload: {'artworkId': id, 'kept': added}));
        return {'ok': true, 'data': {'artworkId': id, 'kept': added}};
      case 'bookmarks.add':
        _bookmarks.add((params['illustId'] as num).toInt());
        return {'ok': true, 'data': {'status': 'bookmarked'}};
      case 'bookmarks.remove':
        _bookmarks.remove((params['illustId'] as num).toInt());
        return {'ok': true, 'data': {'status': 'removed'}};
      default:
        return {'ok': false, 'error': {'code': 'NOT_FOUND', 'message': 'Unknown method $method'}};
    }
  }

  @override
  Future<void> dispose() => _events.close();
}

void main() {
  test('PtiloRpcClient parses health, feed, keep toggle and events', () async {
    final client = PtiloRpcClient(_InMemoryPtiloTransport());
    final health = await client.health();
    expect(health.ok, isTrue);
    expect(health.data?['protocol'], '1');

    final eventFuture = client.events.first;
    final toggled = await client.toggleKeep(2002);
    expect(toggled.ok, isTrue);
    expect(toggled.data?.kept, isTrue);

    final event = await eventFuture;
    expect(event.event, 'keep.changed');
    expect(event.payload['artworkId'], 2002);
    await client.dispose();
  });

  testWidgets('Narrow 360dp mobile baseline renders floating dock without overflow', (tester) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    await tester.pumpWidget(PtiloFlutterApp(client: PtiloRpcClient(_InMemoryPtiloTransport())));
    await tester.pumpAndSettle();

    expect(find.byType(NavigationRail), findsNothing);
    expect(find.text('抚云间测试插画'), findsAtLeastNWidgets(1));
    expect(find.text('发现'), findsOneWidget);
    expect(find.text('留存'), findsOneWidget);
  });

  testWidgets('Wide 1280dp desktop baseline renders left NavigationRail', (tester) async {
    tester.view.physicalSize = const Size(1280, 800);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    await tester.pumpWidget(PtiloFlutterApp(client: PtiloRpcClient(_InMemoryPtiloTransport())));
    await tester.pumpAndSettle();

    expect(find.byType(NavigationRail), findsOneWidget);
    expect(find.text('抚云间测试插画'), findsAtLeastNWidgets(1));
  });
}
