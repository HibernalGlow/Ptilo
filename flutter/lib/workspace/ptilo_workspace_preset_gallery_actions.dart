part of 'ptilo_workspace_controller.dart';

/// 本地热度榜「预设列表」展示设置与热门轮播数据。
/// - 布局复用「形态与显示样式」面板：按 destination [kPtiloPresetGalleryDestination]
///   走 `feed.layout.*`（grid=列表 / masonry=瀑布流 / stream=信息流）；
/// - 轮播数量经 `settings.*` 持久化。
enum PtiloPresetGalleryLayout { list, masonry, feed }

const String kPtiloPresetGalleryDestination = 'localRankingPresets';
const String kPtiloPresetCarouselCountKey =
    'ui.localRankingPresets.carouselCount';
const int kPtiloPresetCarouselDefaultCount = 5;
const int kPtiloPresetCarouselMinCount = 1;
const int kPtiloPresetCarouselMaxCount = 10;

final Expando<int> _carouselCount = Expando();
final Expando<bool> _galleryHydrated = Expando();

int clampPtiloPresetCarouselCount(int v) =>
    v.clamp(kPtiloPresetCarouselMinCount, kPtiloPresetCarouselMaxCount);

extension PtiloWorkspacePresetGalleryActions on PtiloWorkspaceController {
  PtiloFeedLayoutMode get presetGalleryFeedMode =>
      layoutModesByDestination[kPtiloPresetGalleryDestination] ??
      PtiloFeedLayoutMode.grid;

  PtiloPresetGalleryLayout get presetGalleryLayout =>
      switch (presetGalleryFeedMode) {
        PtiloFeedLayoutMode.grid => PtiloPresetGalleryLayout.list,
        PtiloFeedLayoutMode.masonry => PtiloPresetGalleryLayout.masonry,
        PtiloFeedLayoutMode.stream => PtiloPresetGalleryLayout.feed,
      };

  Future<void> setPresetGalleryLayout(PtiloPresetGalleryLayout layout) =>
      setLayoutModeFor(kPtiloPresetGalleryDestination, switch (layout) {
        PtiloPresetGalleryLayout.list => PtiloFeedLayoutMode.grid,
        PtiloPresetGalleryLayout.masonry => PtiloFeedLayoutMode.masonry,
        PtiloPresetGalleryLayout.feed => PtiloFeedLayoutMode.stream,
      });

  /// 列表 → 瀑布流 → 信息流 循环（点击布局按钮）。
  Future<void> cyclePresetGalleryLayout() {
    const order = PtiloPresetGalleryLayout.values;
    return setPresetGalleryLayout(
      order[(order.indexOf(presetGalleryLayout) + 1) % order.length],
    );
  }

  int get presetCarouselCount =>
      _carouselCount[this] ?? kPtiloPresetCarouselDefaultCount;

  Future<void> hydratePresetGallerySettings() async {
    if (_galleryHydrated[this] == true) return;
    _galleryHydrated[this] = true;
    if (!isLiveBackend) return;
    final raw = await _safeCall(
      () => client.getSetting(kPtiloPresetCarouselCountKey),
    );
    final parsed = int.tryParse(raw?.trim() ?? '');
    if (parsed != null) {
      _carouselCount[this] = clampPtiloPresetCarouselCount(parsed);
      _notifyWorkspaceListeners();
    }
  }

  Future<void> setPresetCarouselCount(int count) async {
    final value = clampPtiloPresetCarouselCount(count);
    _carouselCount[this] = value;
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(
        () => client.setSetting(kPtiloPresetCarouselCountKey, '$value'),
      );
    }
  }

  /// 指定预设已采集作品中收藏数最高的前 [count] 张（独立请求，不覆盖当前榜单）。
  Future<List<PtiloArtworkItem>> loadPresetTopArtworks(
    String presetId, {
    required int count,
    String? sourceId,
  }) async {
    final limit = clampPtiloPresetCarouselCount(count);
    if (!isLiveBackend) {
      final preset = searchPresets.where((p) => p.id == presetId).firstOrNull;
      final q = (preset?.query ?? '').trim().toLowerCase().split(' ').first;
      final matched = PtiloWorkspaceController.catalog.where((art) {
        if (q.isEmpty) return true;
        final hay = '${art.title} ${art.artistName} ${art.tags.join(' ')}'
            .toLowerCase();
        return hay.contains(q);
      }).toList()..sort((a, b) => b.bookmarkCount.compareTo(a.bookmarkCount));
      return matched.take(limit).toList(growable: false);
    }
    final res = await _safeCall(
      () => client.listLocalRankingWorksRust(
        presetId: presetId,
        sourceId: sourceId,
        sort: 'bookmarks',
        limit: limit,
      ),
    );
    if (res == null) return const [];
    return _mapLocalRankingItems(res['items']);
  }

  /// 全部预设已采集作品合并去重后，按收藏数取最热门的前 [count] 张。
  Future<List<PtiloArtworkItem>> loadHottestCollectedArtworks(
    int count, {
    List<PtiloSearchPreset>? scopedPresets,
    String? sourceId,
  }) async {
    final limit = clampPtiloPresetCarouselCount(count);
    final presets = (scopedPresets ?? searchPresets).where(
      (p) => !isLiveBackend || (p.collectedCount ?? 0) > 0,
    );
    final lists = await Future.wait([
      for (final p in presets)
        loadPresetTopArtworks(p.id, count: limit, sourceId: sourceId),
    ]);
    final seen = <String>{};
    final all = [
      for (final l in lists)
        for (final a in l)
          if (seen.add('${a.sourceId}:${a.id}')) a,
    ]..sort((a, b) => b.bookmarkCount.compareTo(a.bookmarkCount));
    return all.take(limit).toList(growable: false);
  }
}
