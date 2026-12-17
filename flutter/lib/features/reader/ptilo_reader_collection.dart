import 'dart:convert';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart'
    show PtiloArtworkItem, PtiloMediaLens;

/// Reader presentation adapter; the source's Rust-backed cursor is opaque.
class PtiloReaderWorks {
  PtiloReaderWorks({
    required this.title,
    required Iterable<PtiloArtworkItem> items,
    this.loadPage,
    this.resolveMedia,
    this.playbackHandoff,
    this.playbackHandoffWorkId,
    this.playbackSurface,
    this.playbackSurfaceWorkId,
    String? cursor,
  }) : _cursor = cursor {
    _append(items);
  }

  final String title;
  final Future<PtiloPagedResult<PtiloArtworkItem>> Function(String cursor)?
  loadPage;
  final Future<OpenMediaRequest> Function(
    PtiloArtworkItem work, {
    required MediaReaderCollection collection,
  })?
  resolveMedia;
  final ReaderPlaybackHandoff? playbackHandoff;
  final String? playbackHandoffWorkId;
  final ReaderPlaybackSurface? playbackSurface;
  final String? playbackSurfaceWorkId;
  final _items = <PtiloArtworkItem>[];
  final _seenWorks = <(String, String)>{};
  final _seenCursors = <String>{};
  String? _cursor;

  void _append(Iterable<PtiloArtworkItem> items) {
    _items.addAll(
      items.where(
        (work) =>
            work.mediaType != PtiloMediaLens.novel &&
            _seenWorks.add((work.sourceId, work.id)),
      ),
    );
  }

  bool get _hasMore => loadPage != null && (_cursor?.isNotEmpty ?? false);

  Future<PtiloArtworkItem?> at(int index) async {
    if (index < 0) return null;
    while (index >= _items.length && _hasMore) {
      await _loadNextPage();
    }
    return index < _items.length ? _items[index] : null;
  }

  Future<void> _loadNextPage() async {
    final cursor = _cursor!;
    final page = await loadPage!(cursor);
    _seenCursors.add(cursor);
    _cursor = _seenCursors.contains(page.nextCursor) ? null : page.nextCursor;
    _append(page.items);
  }

  MediaReaderCollection toReaderCollection({
    required Future<OpenMediaRequest> Function(PtiloArtworkItem) resolve,
    required String loadFailedLabel,
  }) {
    late final MediaReaderCollection collection;
    List<MediaReaderChapter> describe(Iterable<PtiloArtworkItem> items) => [
      for (final work in items)
        MediaReaderChapter(
          key: jsonEncode([work.sourceId, work.id]),
          title: work.title.trim().isEmpty ? work.id : work.title,
          resolve: () => resolveMedia == null
              ? resolve(work)
              : resolveMedia!(work, collection: collection),
        ),
    ];
    collection = MediaReaderCollection(
      title: title,
      chapters: describe(_items),
      loadFailedLabel: loadFailedLabel,
      loadMore: !_hasMore
          ? null
          : () async {
              final start = _items.length;
              // Some source pages contain only hidden or already-present works.
              final next = await at(start);
              return (
                chapters: next == null
                    ? <MediaReaderChapter>[]
                    : describe(_items.skip(start)),
                hasMore: _hasMore,
              );
            },
    );
    return collection;
  }
}
