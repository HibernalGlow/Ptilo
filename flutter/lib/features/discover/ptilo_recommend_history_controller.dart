import 'package:ptilo_bridge/ptilo_bridge.dart';

/// Holds only the account-bound view projection. Rust chooses the next page
/// and owns the persisted ordering and real Pixiv cursor.
final class PtiloRecommendHistoryController {
  PtiloRecommendHistoryController(this.client);

  final PtiloCoreClient client;
  final _feeds = <PtiloRecommendationType, PtiloRecommendationFeed>{};
  int accountId = 0;

  PtiloRecommendationFeed feed(PtiloRecommendationType type) =>
      _feeds.putIfAbsent(type, PtiloRecommendationFeed.new);

  void setAccount(int next) {
    if (next == accountId) return;
    accountId = next;
    _feeds.clear();
  }

  Future<void> load(
    PtiloRecommendationType type, {
    bool refresh = false,
    bool more = false,
    bool onEnter = false,
  }) async {
    if (accountId == 0) return;
    final current = feed(type);
    if (current.loading || (more && current.nextOffset == null)) return;
    if (current.batchId != null && !refresh && !more && !onEnter) return;
    final account = accountId;
    current.loading = true;
    try {
      final page = await client.loadRecommendationFeed(
        accountId: account,
        type: type,
        batchId: more ? current.batchId : null,
        offset: more ? current.nextOffset : null,
        refresh: refresh,
        onEnter: onEnter,
      );
      if (!identical(current, _feeds[type])) return;
      current
        ..batchId = page.batchId
        ..nextOffset = page.nextOffset
        ..items = [if (more) ...current.items, ...page.items];
    } finally {
      current.loading = false;
    }
  }

  /// Hydrates cloud-synced placeholder snapshots (`ptilo-reading-cloud-ref`)
  /// in bounded 24-item chunks so restored recommendation feeds never render
  /// blank `?` cards.
  Future<void> hydratePlaceholders(
    PtiloRecommendationType type, {
    void Function(PtiloRecommendationFeed feed)? onChunkHydrated,
  }) async {
    final current = feed(type);
    final batchId = current.batchId;
    final account = accountId;
    if (account == 0 ||
        batchId == null ||
        current.hydrating ||
        !current.hasCloudPlaceholders) {
      return;
    }
    current.hydrating = true;
    try {
      final total = current.items.length;
      for (var start = 0; start < total; start += 24) {
        if (!identical(current, _feeds[type]) ||
            accountId != account ||
            current.batchId != batchId) {
          return;
        }
        final length = (total - start).clamp(0, 24);
        final slice = current.items.skip(start).take(length);
        if (!slice.any(isPtiloCloudRecommendationPlaceholder)) continue;
        final hydrated = await client.readRecommendationBatch(
          account,
          batchId,
          offset: start,
          limit: length,
          hydrate: true,
        );
        if (!identical(current, _feeds[type]) ||
            accountId != account ||
            current.batchId != batchId) {
          return;
        }
        final replacements = <Object?, PtiloRecommendationSnapshot>{
          for (final item in hydrated.items)
            if (!isPtiloCloudRecommendationPlaceholder(item)) item['id']: item,
        };
        if (replacements.isEmpty) continue;
        current.items = [
          for (final item in current.items)
            if (isPtiloCloudRecommendationPlaceholder(item))
              replacements[item['id']] ?? item
            else
              item,
        ];
        onChunkHydrated?.call(current);
      }
    } finally {
      current.hydrating = false;
    }
  }

  Future<int> insertRelated(int anchor) async {
    final current = feed(PtiloRecommendationType.illust);
    final batch = current.batchId;
    if (accountId == 0 ||
        batch == null ||
        current.loading ||
        !current.items.any((item) => item['id'] == anchor) ||
        !current.derivedAnchors.add(anchor)) {
      return 0;
    }
    // Do not race an in-flight read by changing the same local offset.
    current.loading = true;
    try {
      final data = await client.recommendationHistory(
        accountId,
        'bookmark_related',
        {'batchId': batch, 'anchorArtworkId': anchor},
      );
      if (!identical(current, _feeds[PtiloRecommendationType.illust])) return 0;
      final items = (data['items'] as List<Object?>)
          .whereType<PtiloRecommendationSnapshot>()
          .toList(growable: false);
      final at = current.items.indexWhere((item) => item['id'] == anchor);
      if (at < 0 || items.isEmpty) return 0;
      current.items = [
        ...current.items.take(at + 1),
        ...items,
        ...current.items.skip(at + 1),
      ];
      if (current.nextOffset case final int next) {
        current.nextOffset = next + items.length;
      }
      return items.length;
    } catch (_) {
      current.derivedAnchors.remove(anchor);
      rethrow;
    } finally {
      current.loading = false;
    }
  }
}

const String kPtiloCloudRecommendationPlaceholder = 'ptilo-reading-cloud-ref';

bool isPtiloCloudRecommendationPlaceholder(PtiloRecommendationSnapshot item) =>
    item['type'] == kPtiloCloudRecommendationPlaceholder;

final class PtiloRecommendationFeed {
  String? batchId;
  int? nextOffset;
  bool loading = false;
  bool hydrating = false;
  List<PtiloRecommendationSnapshot> items = const [];
  final Set<int> derivedAnchors = {};

  bool get hasCloudPlaceholders =>
      items.any(isPtiloCloudRecommendationPlaceholder);
}
