import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_browser_bubble.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_browser.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_models.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_work_mapper.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_browser/venire_browser.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart'
    show VenireToast;

class _Downloads implements CapabilityDispatcher {
  final requests = <DownloadMediaRequest>[];
  late final Completer<CapabilityResult> result;

  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) {
    requests.add(request as DownloadMediaRequest);
    result = Completer<CapabilityResult>();
    return result.future;
  }
}

class _Launcher implements PtiloWebMediaBrowserLauncher {
  late ValueChanged<PtiloWebMediaScanResult> submit;
  late Uri url;

  @override
  Widget buildBrowser({
    required Uri initialUrl,
    required ValueChanged<PtiloWebMediaScanResult> onMediaSelected,
    Widget? toolbarTrailing,
  }) {
    url = initialUrl;
    submit = onMediaSelected;
    return const SizedBox.expand();
  }
}

void main() {
  final registry = PtiloWebMediaWorkRegistry.instance;
  final page = Uri.parse('https://example.test/article?q=private');
  late PtiloWorkspaceController c;
  late _Downloads downloads;
  setUp(() {
    downloads = _Downloads();
    c = PtiloWorkspaceController(dispatcher: downloads);
  });
  tearDown(() {
    registry.clearForTest();
    c.dispose();
  });

  OtobanMediaCollection selection({bool download = false}) =>
      OtobanMediaCollection(
        downloadOnSend: download,
        pageUri: page,
        pageTitle: 'Article',
        items: [
          OtobanMediaItem(
            uri: Uri.parse('https://a.example.test/photo.GIF'),
            type: OtobanMediaType.image,
            pageUri: page,
            pageTitle: 'Article',
            headers: const {'Cookie': 'img=one'},
          ),
          OtobanMediaItem(
            uri: Uri.parse('https://b.example.test/clip'),
            type: OtobanMediaType.video,
            pageUri: page,
            pageTitle: 'Article',
            poster: Uri.parse('https://b.example.test/poster.jpg'),
            headers: const {'Cookie': 'video=two'},
          ),
        ],
      );

  Future<_Launcher> open(WidgetTester tester) async {
    final launcher = _Launcher();
    final bubbles = c.bubbles;
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: ListenableBuilder(
            listenable: bubbles,
            builder: (_, _) => PtiloBubbleWorkspaceHost(
              controller: c,
              onOpenDetail: (_) =>
                  fail('A browser must not touch the main detail'),
            ),
          ),
        ),
      ),
    );
    final context = tester.element(find.byType(PtiloBubbleWorkspaceHost));
    openPtiloBrowserBubble(
      context,
      bubbles,
      initialUrl: page,
      launcher: launcher,
    );
    await tester.pump();
    expect(launcher.url, page);
    return launcher;
  }

  test('released selections cannot start downloads', () {
    final source = selection(download: true)..release();
    expect(ptiloBrowserSelection(source).transferableItems, isEmpty);
  });

  for (final outcome in ['success', 'failure', 'closed']) {
    testWidgets(
      'download on send keeps the bubble detail independent ($outcome)',
      (tester) async {
        final launcher = await open(tester);
        final bubbles = c.bubbles;
        final id = bubbles.selectedWorkspaceId!;
        final source = selection(download: true);
        launcher.submit(ptiloBrowserSelection(source));
        launcher.submit(ptiloBrowserSelection(source));
        await tester.pump();
        expect(source.isReleased, isTrue);
        final workId = bubbles.activeWorkspace!.activeLocalDetailId!;
        final media = downloads.requests.single.media;
        expect(media.uri, 'ptilo://illust/$workId');
        expect(media.headers, isEmpty);
        expect(media.pageUrls, [
          'https://a.example.test/photo.GIF',
          'https://b.example.test/clip',
        ]);
        expect(media.videoUrls, {media.pageUrls.last});
        final resolve = media.mediaHeadersResolver!;
        final image = await resolve(media.pageUrls.first);
        final video = await resolve(media.pageUrls.last);
        expect(image?['Cookie'], 'img=one');
        expect(video?['Cookie'], 'video=two');
        expect(await resolve('https://a.example.test/other'), isEmpty);
        final context = tester.element(find.byType(PtiloBubbleWorkspaceHost));
        final message = browserDownloadResult(
          context,
          success: outcome == 'success',
        );
        if (outcome == 'closed') {
          bubbles.dismissWorkspace(id);
          await tester.pump();
        }
        if (outcome == 'success') {
          downloads.result.complete(
            const CapabilityResult.ok(handledByModuleId: 'rossi'),
          );
        } else {
          downloads.result.completeError(StateError('sensitive error'));
        }
        await tester.pump();
        await tester.pump();
        expect(find.text('sensitive error'), findsNothing);
        if (outcome != 'closed') {
          expect(c.bubbleDetail(id, workId), isNotNull);
          expect(find.text(message), findsOneWidget);
          VenireToast.dismiss();
          bubbles.dismissWorkspace(id);
          await tester.pump();
        } else {
          expect(find.text(message), findsNothing);
        }
        expect(image, isEmpty);
        expect(video, isEmpty);
        expect(await resolve(media.pageUrls.first), isEmpty);
        expect(downloads.requests, hasLength(1));
        await tester.pumpWidget(const SizedBox.shrink());
      },
    );
  }

  testWidgets('browser selection belongs to its bubble and closes locally', (
    tester,
  ) async {
    final launcher = await open(tester);
    final bubbles = c.bubbles;
    final context = tester.element(find.byType(PtiloBubbleWorkspaceHost));
    final id = bubbles.selectedWorkspaceId!;
    final staleCallback = launcher.submit;
    openPtiloBrowserBubble(context, bubbles);
    expect(bubbles.selectedWorkspaceId, id);
    final source = selection();
    launcher.submit(ptiloBrowserSelection(source));
    await tester.pump();
    expect(source.isReleased, isTrue);
    final workId = bubbles.activeWorkspace!.activeLocalDetailId!;
    final artwork = c.bubbleDetail(id, workId)!.artwork;
    expect(artwork.videoUrls, {'https://b.example.test/clip'});
    expect(artwork.animatedGifUrls, {'https://a.example.test/photo.GIF'});
    expect(artwork.pagePreviewUrls.last, 'https://b.example.test/poster.jpg');
    final lease = registry.resolveReaderHeadersFor(
      artwork,
      artwork.pageUrls.first,
    );
    expect(lease['Cookie'], 'img=one');
    final json = jsonEncode(bubbles.toJson());
    expect(json, isNot(contains('private')));
    expect(json, isNot(contains('img=one')));
    bubbles.dismissWorkspace(id);
    await tester.pump();
    expect(lease, isEmpty);
    final lateResult = ptiloBrowserSelection(selection(download: true));
    staleCallback(lateResult);
    await tester.pump();
    expect(lateResult.items.first.headers, isEmpty);
    expect(downloads.requests, isEmpty);
    expect(bubbles.workspaces.any((w) => w.workspaceId == id), isFalse);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
