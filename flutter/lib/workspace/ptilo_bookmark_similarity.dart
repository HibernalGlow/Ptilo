import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../core/ptilo_async_image.dart';
import '../core/ptilo_workspace_models.dart';

typedef SimilarityRow = Map<String, Object?>;

Future<String> _readImage(String path) async {
  final file = File(path);
  if (await file.length() > 12 * 1024 * 1024) throw const FormatException();
  return base64Encode(await file.readAsBytes());
}

class PtiloBookmarkSimilarity {
  PtiloBookmarkSimilarity(this.client, this.account, {this.readImage});
  final PtiloCoreClient client;
  final int? Function() account;
  final Future<String> Function(String)? readImage;
  VoidCallback? onMatch;
  VoidCallback? onFailure;
  String? get scope => account() == null ? null : 'account:${account()}';
  Future<void> _tail = Future.value();
  Future<void> get idle => _tail;

  Future<SimilarityRow> request(String operation, SimilarityRow params) async {
    final current = scope;
    if (current == null) throw StateError('disposed');
    final data = await client.bookmarkSimilarity(
      operation,
      scope: current,
      params: params,
    );
    if (current != scope) throw StateError('account changed');
    return data;
  }

  // Serialize quick add/remove sequences. A failed image never blocks later ones.
  void change(PtiloArtworkItem art, {required bool remove}) {
    if (art.mediaType == PtiloMediaLens.novel ||
        art.mediaType == PtiloMediaLens.ugoira) {
      return;
    }
    final current = scope;
    _tail = _tail.then((_) async {
      if (scope != current || current == null) return;
      try {
        if (remove) {
          await request('remove', {'source': art.sourceId, 'work': art.id});
          return;
        }
        final result = await _index(
          current,
          art.sourceId,
          art.id,
          art.title,
          art.pageCount,
          art.sourceId == 'pixiv' ? _pixivPages(art) : art.cardCarouselUrls,
          art.mediaHeaders,
        );
        if (scope == current && result.matches > 0) onMatch?.call();
        if (scope == current && result.failed > 0) onFailure?.call();
      } catch (_) {
        if (scope == current) onFailure?.call();
      }
    });
  }

  // Card carousels omit empty slots. Keep page indices stable for indexing.
  List<String> _pixivPages(PtiloArtworkItem art) {
    final n = art.pageUrls.length > art.pagePreviewUrls.length
        ? art.pageUrls.length
        : art.pagePreviewUrls.length;
    if (n == 0) return art.previewUrl.isEmpty ? [] : [art.previewUrl];
    return List.generate(n, (i) {
      if (i == 0 && art.previewUrl.isNotEmpty) return art.previewUrl;
      final preview = art.pagePreviewUrls.elementAtOrNull(i)?.trim() ?? '';
      return preview.isNotEmpty
          ? preview
          : art.pageUrls.elementAtOrNull(i)?.trim() ?? '';
    });
  }

  Future<({int matches, int failed})> _index(
    String current,
    String source,
    String work,
    String title,
    int count,
    List<String> input,
    Map<String, String> headers, {
    bool Function()? active,
  }) async {
    bool running() => current == scope && (active?.call() ?? true);
    var urls = input;
    final pixiv = source == 'pixiv';
    // Only send the path to Rust. Signed URLs and headers stay in the loader.
    String revision(String raw) => Uri.tryParse(raw)?.path ?? '';
    var invalid = <int>{};
    Future<Set<int>> lookup() async {
      final response = await request('cached', {
        'source': source,
        'work': work,
        'paths': urls.map(revision).toList(),
      });
      invalid = (response['invalidPages'] as List? ?? const [])
          .whereType<int>()
          .toSet();
      // An access notice skips this read only. A later real URL must be retried.
      return {
        ...(response['pages'] as List? ?? const []).whereType<int>(),
        ...(response['skippedPages'] as List? ?? const []).whereType<int>(),
      };
    }

    if (!running()) return (matches: 0, failed: 0);
    var cached = await lookup();
    final expected = count > urls.length ? count : urls.length;
    if (!running() ||
        (expected > 0 &&
            cached.where((p) => p >= 0 && p < expected).length == expected)) {
      return (matches: 0, failed: 0);
    }
    if (pixiv &&
        (urls.isEmpty ||
            urls.length < count ||
            invalid.isNotEmpty ||
            urls.any((url) => url.isEmpty))) {
      final detail = await client.getIllustrationDetail(int.parse(work));
      if (!running()) return (matches: 0, failed: 0);
      final pages = detail.pageSlots ?? detail.pageUrls;
      final cover = invalid.contains(0) ? '' : input.firstOrNull ?? '';
      final first = cover.isEmpty ? detail.summary.previewUrl : cover;
      urls = first.isEmpty ? pages : [first, ...pages.skip(1)];
      cached = await lookup();
    }
    var matches = 0;
    final wanted = count > urls.length ? count : urls.length;
    var failed = wanted == 0
        ? 1
        : wanted -
              urls.length -
              cached.where((p) => p >= urls.length && p < wanted).length;
    for (var i = 0; i < urls.length && running(); i++) {
      if (cached.contains(i)) continue;
      try {
        final url = urls[i];
        if (url.isEmpty || invalid.contains(i)) throw const FormatException();
        final loader = readImage;
        String data;
        if (loader != null) {
          data = await loader(url);
        } else {
          final cache = PtiloImageCacheCoordinator.instance;
          final path = pixiv
              ? await cache.resolveToLocalPath(client, url)
              : await cache.resolveWithHeaders(url, headers);
          if (path == null) throw const FormatException();
          data = await compute(_readImage, path);
        }
        if (!running()) break;
        final row = await request('index', {
          'source': source,
          'work': work,
          'title': title,
          'page': i,
          'path': revision(url),
          'image': data,
        });
        matches += (row['matches'] as num?)?.toInt() ?? 0;
      } catch (_) {
        failed++;
      }
    }
    return (matches: matches, failed: failed);
  }

  Future<int> backfill({
    required bool Function() active,
    required ValueChanged<int> progress,
  }) async {
    final current = scope;
    if (current == null) return 0;
    bool running() => active() && scope == current;
    var failed = 0;
    var seen = 0;
    Future<void> add(Map raw, String source) async {
      if (!running()) return;
      final work = (raw['targetId'] ?? raw['nativeId'] ?? '').toString();
      if (work.isEmpty ||
          source.isEmpty ||
          [
            'novel',
            'video',
            'ugoira',
          ].contains(raw['mediaType'] ?? raw['workType'])) {
        return;
      }
      final urls =
          (raw['pageUrls'] as List?)
              ?.map((url) => url is String ? url : '')
              .toList() ??
          [];
      final cover = (raw['coverUrl'] ?? raw['previewUrl'] ?? '').toString();
      if (cover.isNotEmpty) {
        if (urls.isEmpty) {
          urls.add(cover);
        } else {
          urls[0] = cover;
        }
      }
      try {
        final result = await _index(
          current,
          source,
          work,
          (raw['title'] ?? '').toString(),
          (raw['pageCount'] as num?)?.toInt() ?? 1,
          urls,
          Map<String, String>.from(raw['mediaHeaders'] as Map? ?? const {}),
          active: running,
        );
        failed += result.failed;
      } catch (_) {
        failed++;
      }
      if (running()) progress(++seen);
    }

    if (account() != 0 && running()) {
      SimilarityRow? sync;
      try {
        sync = await client.syncIllustrationMirror();
      } catch (_) {
        // The external bookmark store remains usable while Pixiv is offline.
        failed++;
      }
      for (final shelf in (sync?['shelves'] as List? ?? []).whereType<Map>()) {
        if (!running()) break;
        if (shelf['action'] == 'cleared') continue;
        if (shelf['action'] != 'full_sweep') {
          failed++;
          continue;
        }
        var offset = 0;
        while (running()) {
          final data = await client.queryBookmarkMirror(
            filter: {'shelfKey': shelf['shelfKey']},
            offset: offset,
            limit: 60,
          );
          final rows = data['items'] as List;
          for (final row in rows.whereType<Map>()) {
            if (!running()) break;
            await add(row, 'pixiv');
          }
          offset += rows.length;
          if (rows.isEmpty || offset >= (data['totalCount'] as num)) break;
        }
      }
    }
    if (running()) {
      final local = await client.listLocalSourceBookmarks();
      for (final row in (local['items'] as List).whereType<Map>()) {
        if (!running()) break;
        await add(row, (row['sourceId'] ?? '').toString());
      }
    }
    return failed;
  }
}
