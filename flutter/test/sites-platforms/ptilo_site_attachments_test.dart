import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_site_detail_sections.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

class _Transport implements PtiloCoreTransport {
  final calls = <String>[];
  bool legacy = false;
  @override
  String get transportName => 'rust-frb-test';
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
    calls.add(method);
    if (method == 'booru_download.enqueue') {
      expect(params['fileAttachment'], true);
    }
    if (method == 'booru_download.execute_one') {
      expect(params['canonicalKey'], 'pawchive:s:u:p:file-slot');
    }
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {
        'data': {
          'task': {
            'canonicalKey': legacy
                ? 'pawchive:s:u:p'
                : 'pawchive:s:u:p:file-slot',
            'destFilePath': '/fixture/file.jpg',
          },
        },
      },
    );
  }
}

void main() {
  test('file download refuses a legacy parent destination', () async {
    final transport = _Transport();
    final client = PtiloCoreClient(transport: transport);
    Future<void> run() async {
      await client.enqueueAndExecuteExternalDownload(
        sourceId: 'pawchive',
        nativeId: 's:u:p',
        fileAttachment: true,
        title: 'file',
        mediaUrl: 'https://example.org/file.jpg',
      );
    }

    transport.legacy = true;
    await expectLater(run(), throwsA(isA<PtiloBridgeError>()));
    expect(transport.calls, ['booru_download.enqueue']);
    transport.legacy = false;
    await run();
    expect(transport.calls.last, 'booru_download.execute_one');
  });
  testWidgets('individual retry keeps successes and skips preview only', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(360, 890);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final seen = <String>[];
    CreatorPostAttachment file(
      String name,
      String kind, {
      bool preview = false,
    }) => CreatorPostAttachment(
      name: name,
      kind: kind,
      url: 'https://example.org/$name',
      previewOnly: preview,
      sizeBytes: 1,
      previewUrl: '',
    );
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: SingleChildScrollView(
            child: SiteAttachmentList(
              files: [
                file('a.jpg', 'image'),
                file('b.zip', 'file'),
                file('c.jpg', 'image', preview: true),
                file('d.mp4', 'video'),
              ],
              download: (f) async {
                seen.add(f.name);
                if (f.name == 'b.zip' && seen.length == 2) {
                  throw StateError('offline');
                }
              },
            ),
          ),
        ),
      ),
    );
    final s = siteStrings(tester.element(find.byType(SiteAttachmentList)));
    await tester.tap(find.byType(ExpansionTile));
    await tester.pumpAndSettle();
    await tester.tap(find.text(s.imagesOnly));
    await tester.pumpAndSettle();
    expect(seen, ['a.jpg']);
    await tester.tap(find.text(s.downloadAll));
    await tester.pumpAndSettle();
    expect(seen, ['a.jpg', 'b.zip', 'd.mp4']);
    await tester.tap(find.byTooltip(s.retry));
    await tester.pumpAndSettle();
    expect(seen, ['a.jpg', 'b.zip', 'd.mp4', 'b.zip']);
    expect(tester.takeException(), isNull);
  });
}
