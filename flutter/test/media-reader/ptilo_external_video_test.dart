import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_video_metadata.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

const _videoUrl = 'https://media.example.invalid/download/signed?token=abc';
const _coverUrl = 'https://media.example.invalid/cover.png';
const _headers = {'Referer': 'https://source.example.invalid/'};

MediaWork _work({
  required String sourceId,
  String original = '',
  String primary = '',
  List<String> pages = const [],
  List<CreatorPostAttachment> attachments = const [],
}) => MediaWork(
  id: '1',
  sourceId: sourceId,
  sourceDisplayName: sourceId,
  category: ContentSourceCategory.booru,
  kind: MediaWorkKind.audioVideo,
  title: 'Video post',
  artistId: 'a',
  artistName: 'Artist',
  tags: const [],
  originalUrl: original,
  primaryFileType: primary,
  pageUrls: pages,
  attachments: attachments,
  mediaHeaders: _headers,
);

void main() {
  test(
    'Pawchive mixed posts retain playable attachments and skip previews',
    () {
      final attachments = ptiloExternalAttachments([
        {'url': _videoUrl, 'kind': 'video', 'name': 'Video'},
        {
          'url': 'https://cdn.example.invalid/preview.mp4',
          'kind': 'video',
          'previewOnly': true,
        },
        {'url': 'https://cdn.example.invalid/archive.zip', 'kind': 'archive'},
      ]);
      expect(
        ptiloExternalVideoUrls(
          _work(
            sourceId: 'pawchive',
            primary: 'photo',
            pages: ['https://cdn.example.invalid/post.png'],
            attachments: attachments,
          ),
        ),
        {_videoUrl},
      );
    },
  );

  test(
    'Booru MP4/WebM detection works with URL query and metadata-only files',
    () {
      const webm = 'https://cdn.example.invalid/clip.WEBM?download=1';
      expect(
        ptiloExternalVideoUrls(_work(sourceId: 'danbooru', pages: [webm])),
        {webm},
      );
      expect(
        ptiloExternalVideoUrls(
          _work(sourceId: 'danbooru', primary: 'video', original: _videoUrl),
        ),
        {_videoUrl},
      );
    },
  );

  test('video pages join the reader lane after the image pages', () {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    addTearDown(controller.dispose);

    final work = _work(
      sourceId: 'pawchive',
      primary: 'video',
      original: _videoUrl,
      pages: [_coverUrl],
      attachments: ptiloExternalAttachments([
        {'url': _videoUrl, 'kind': 'video'},
      ]),
    );
    final artwork = controller.externalWorkToArtworkItem(work);
    final media = PtiloExternalDetailMedia.fromWork(work, [_coverUrl]);
    expect(media.imagePages, [_coverUrl]);
    expect(media.videoUrls, {_videoUrl});

    final request = buildPtiloMediaRequest(
      art: artwork,
      detail: PtiloIllustDetail(
        summary: PtiloIllustSummary(
          id: 1,
          title: 'Video post',
          authorId: 1,
          authorName: 'Artist',
          width: 900,
          height: 1200,
          pageCount: 2,
          totalBookmarks: 0,
        ),
        pageUrls: media.imagePages,
      ),
      page: 1,
      videoUrls: media.videoUrls,
    );

    expect(request, isNotNull);
    expect(request!.pageUrls, [_coverUrl, _videoUrl]);
    expect(request.initialPage, 1);
    expect(request.headers['Referer'], _headers['Referer']);

    final mixedRequest = buildPtiloMediaRequest(
      art: artwork,
      pageUrlsOverride: [_videoUrl, _coverUrl],
      videoUrls: [_videoUrl],
    );
    expect(mixedRequest, isNotNull);
    expect(mixedRequest!.pageUrls, [_coverUrl, _videoUrl]);

    final singleVideoRequest = buildPtiloMediaRequest(
      art: artwork,
      pageUrlsOverride: [_videoUrl],
      videoUrls: [_videoUrl],
    );
    expect(singleVideoRequest, isNotNull);
    expect(singleVideoRequest!.pageUrls, [_videoUrl]);
  });

  test('request falls back to the artwork video set when detail is absent', () {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    addTearDown(controller.dispose);

    final artwork = controller.externalWorkToArtworkItem(
      _work(
        sourceId: 'pawchive',
        primary: 'video',
        original: _videoUrl,
        pages: [_coverUrl],
        attachments: ptiloExternalAttachments([
          {'url': _videoUrl, 'kind': 'video'},
        ]),
      ),
    );

    final request = buildPtiloMediaRequest(art: artwork);
    expect(request, isNotNull);
    expect(request!.pageUrls, [_coverUrl, _videoUrl]);
    expect(request.initialPage, 0);
  });
}
