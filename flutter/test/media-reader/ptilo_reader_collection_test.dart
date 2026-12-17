import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';

void main() {
  test(
    'catalog pagination is lazy, ordered, and does not repeat works',
    () async {
      final fixtures = PtiloWorkspaceController.catalog
          .where((work) => work.mediaType != PtiloMediaLens.novel)
          .toList();
      final first = fixtures[0];
      final second = fixtures[1];
      final third = fixtures[2];
      final cursors = <String>[];
      final works = PtiloReaderWorks(
        title: 'Search result',
        items: [first, second, first],
        cursor: 'duplicate',
        loadPage: (cursor) async {
          cursors.add(cursor);
          return switch (cursor) {
            'duplicate' => PtiloPagedResult(items: [second], nextCursor: 'new'),
            'new' => PtiloPagedResult(items: [first, third], nextCursor: 'end'),
            _ => PtiloPagedResult(items: [third], nextCursor: 'end'),
          };
        },
      );
      final resolved = <String>[];
      final collection = works.toReaderCollection(
        loadFailedLabel: 'Cannot load work',
        resolve: (art) async {
          resolved.add(art.id);
          return OpenMediaRequest(
            sourceId: art.sourceId,
            uri: 'ptilo://illust/${art.id}',
            pageUrls: ['${art.id}/page0', '${art.id}/page1'],
          );
        },
      );
      expect(collection.chapters.map((work) => work.title), [
        first.title,
        second.title,
      ]);
      expect(cursors, isEmpty);
      expect(resolved, isEmpty);
      final next = await collection.loadMore!();
      expect(cursors, ['duplicate', 'new']);
      expect(next.chapters.single.title, third.title);
      expect(next.hasMore, isTrue);
      expect(resolved, isEmpty);
      expect((await next.chapters.single.resolve()).pageUrls, [
        '${third.id}/page0',
        '${third.id}/page1',
      ]);
      expect(resolved, [third.id]);
      final end = await collection.loadMore!();
      expect(end.chapters, isEmpty);
      expect(end.hasMore, isFalse);
      expect(cursors, ['duplicate', 'new', 'end']);
    },
  );

  test(
    'source resolver can attach its custom media request to the collection',
    () async {
      final work = PtiloWorkspaceController.catalog.firstWhere(
        (work) => work.mediaType != PtiloMediaLens.novel,
      );
      MediaReaderCollection? resolvedCollection;
      final works = PtiloReaderWorks(
        title: 'Telegram media',
        items: [work],
        resolveMedia: (item, {required collection}) async {
          resolvedCollection = collection;
          return OpenMediaRequest(
            sourceId: item.sourceId,
            uri: 'telegram://${item.id}',
            collection: collection,
          );
        },
      );
      final collection = works.toReaderCollection(
        loadFailedLabel: 'Cannot load media',
        resolve: (item) async => OpenMediaRequest(
          sourceId: item.sourceId,
          uri: 'fallback://${item.id}',
        ),
      );

      final request = await collection.chapters.single.resolve();
      expect(resolvedCollection, same(collection));
      expect(request.collection, same(collection));
      expect(request.uri, 'telegram://${work.id}');
    },
  );

  test(
    'reader works retain a single playback handoff for workspace delivery',
    () {
      final work = PtiloWorkspaceController.catalog.firstWhere(
        (work) => work.mediaType != PtiloMediaLens.novel,
      );
      final handoff = ReaderPlaybackHandoff(
        mediaIdentity: 'http://127.0.0.1/telegram-stream',
        payload: Object(),
        onRelease: (_) {},
      );
      final works = PtiloReaderWorks(
        title: 'Telegram video',
        items: [work],
        playbackHandoff: handoff,
        playbackHandoffWorkId: work.id,
      );

      expect(works.playbackHandoff, same(handoff));
      expect(works.playbackHandoffWorkId, work.id);
    },
  );
}
