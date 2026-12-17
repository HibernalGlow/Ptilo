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
  setUp(() => c = PtiloWorkspaceController());
  tearDown(() {
    registry.clearForTest();
    c.dispose();
  });

  OtobanMediaCollection selection() => OtobanMediaCollection(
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

  testWidgets('browser selection belongs to its bubble and closes locally', (
    tester,
  ) async {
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
    final lateResult = ptiloBrowserSelection(selection());
    staleCallback(lateResult);
    await tester.pump();
    expect(lateResult.items.first.headers, isEmpty);
    expect(bubbles.workspaces.any((w) => w.workspaceId == id), isFalse);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
