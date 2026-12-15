import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_viewport_checkpoint.dart';

void main() {
  testWidgets('a loading placeholder cannot erase a saved viewport', (
    tester,
  ) async {
    final transport = _CheckpointTransport(initialPixels: 720);
    final viewport = _Viewport(tester, transport);
    await viewport.show(loaded: false);
    expect(viewport.position.maxScrollExtent, 0);
    expect(viewport.position.pixels, 0);
    expect(transport.writes, isEmpty);

    await viewport.show();
    expect(viewport.position.pixels, 720);
    expect(find.text('Work 9').hitTestable(), findsOneWidget);
    expect(transport.pixels, 720);
    expect(transport.writes, isEmpty);
  });

  testWidgets('a covered viewport survives a layout clamp to zero', (
    tester,
  ) async {
    final transport = _CheckpointTransport(initialPixels: 720);
    final viewport = _Viewport(tester, transport);
    await viewport.show();
    expect(viewport.position.pixels, 720);
    expect(find.text('Work 9').hitTestable(), findsOneWidget);
    final position = viewport.position;

    await viewport.show(visible: false, loaded: false);
    expect(viewport.position, same(position));
    expect(position.maxScrollExtent, 0);
    expect(position.pixels, 0);
    expect(transport.writes, isEmpty);

    await viewport.show();
    expect(viewport.position, same(position));
    expect(position.pixels, 720);
    expect(find.text('Work 9').hitTestable(), findsOneWidget);
    expect(transport.pixels, 720);
    expect(transport.writes, isEmpty);
  });

  testWidgets('late checkpoint read cannot undo an explicit refresh', (
    tester,
  ) async {
    final transport = _CheckpointTransport(initialPixels: 720);
    final oldRead = transport.blockRead = Completer<double>();
    final viewport = _Viewport(tester, transport);
    await viewport.show();
    expect(transport.reads, 1);

    await viewport.show(resetGeneration: 1);
    expect(transport.writes, [0]);
    oldRead.complete(720);
    await tester.pumpAndSettle();
    expect(viewport.position.pixels, 0);
    expect(find.text('Work 0').hitTestable(), findsOneWidget);
    expect(transport.pixels, 0);
  });

  testWidgets('slow old scroll write cannot commit after explicit refresh', (
    tester,
  ) async {
    final transport = _CheckpointTransport(initialPixels: 0);
    final oldWrite = transport.blockFirstWrite = Completer<void>();
    final viewport = _Viewport(tester, transport);
    await viewport.show();
    await tester.drag(find.byType(ListView), const Offset(0, -320));
    await tester.pumpAndSettle();
    final offset = viewport.position.pixels;
    expect(offset, greaterThan(0));
    expect(transport.writes, [offset]);

    viewport.position.jumpTo(0);
    await viewport.show(resetGeneration: 1);
    expect(transport.writes, [
      offset,
    ], reason: 'Reset must queue behind the old write');
    oldWrite.complete();
    await tester.pumpAndSettle();
    expect(transport.writes, [offset, 0]);
    expect(transport.pixels, 0);
  });
}

class _Viewport {
  _Viewport(this.tester, _CheckpointTransport transport)
    : client = PtiloCoreClient(transport: transport);

  final WidgetTester tester;
  final PtiloCoreClient client;
  late ScrollController _controller;

  ScrollPosition get position => _controller.position;

  Future<void> show({
    bool visible = true,
    bool loaded = true,
    int resetGeneration = 0,
  }) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Offstage(
          offstage: !visible,
          child: TickerMode(
            enabled: visible,
            child: PtiloViewportCheckpoint(
              client: client,
              storageId: 'test.discover.shelf',
              visible: visible,
              resetGeneration: resetGeneration,
              builder: (controller) {
                _controller = controller;
                return ListView.builder(
                  controller: controller,
                  itemExtent: 80,
                  itemCount: loaded ? 50 : 1,
                  itemBuilder: (_, index) => Text('Work $index'),
                );
              },
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }
}

class _CheckpointTransport implements PtiloCoreTransport {
  _CheckpointTransport({required double initialPixels})
    : pixels = initialPixels;

  double pixels;
  int reads = 0;
  final writes = <double>[];
  Completer<double>? blockRead;
  Completer<void>? blockFirstWrite;

  @override
  bool get isConnected => true;
  @override
  String get transportName => 'checkpoint-test';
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
      case 'workspace.session.get':
        reads++;
        final read = blockRead;
        final value = read == null ? pixels : await read.future;
        return PtiloBridgeResponse(
          id: method,
          ok: true,
          result: {'pixels': value},
        );
      case 'workspace.session.save':
        final value = (params['snapshot'] as Map)['pixels'] as double;
        writes.add(value);
        if (writes.length == 1) await blockFirstWrite?.future;
        pixels = value;
        return PtiloBridgeResponse(id: method, ok: true, result: {});
      default:
        throw UnsupportedError(method);
    }
  }
}
