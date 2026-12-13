part of 'ptilo_workspace_controller.dart';

extension _PtiloWorkspacePreview on PtiloWorkspaceController {
  void _seedPreview() {
    bookmarkedIds.addAll([
      for (final art in PtiloWorkspaceController.catalog)
        if (art.initialBookmarked) art.id,
    ]);
    keptIds.add(120002);
    keptKeys.add('pixiv:120002');
    mutedTags = ['R-18G'];
    followedArtistIds.addAll(const [
      'artist:ptilopsis',
      'artist:ink_leaf',
      'artist:maki',
    ]);
    favoriteTags.addAll([
      t.ptilo.ptilopsis,
      t.ptilo.impasto,
      t.ptilo.landscape_2,
    ]);
    pinnedKeywords.addAll([
      t.ptilo.ptilopsis,
      t.ptilo.impasto,
      t.ptilo.rainy_night,
    ]);
    searchHistory.addAll([
      t.ptilo.arknights,
      t.ptilo.landscape_2,
      t.ptilo.manga,
    ]);
    searchPresets.addAll(const [
      PtiloSearchPreset(
        id: 'preset_ptilopsis',
        name: '白面鸮 · 1000+',
        query: '白面鸮',
        unreadNewCount: 3,
        collectedCount: 128,
      ),
      PtiloSearchPreset(
        id: 'preset_arknights_landscape',
        name: '明日方舟 风景',
        query: '明日方舟 风景',
        autoCheckEnabled: false,
      ),
    ]);
    bubbles.openOrFocus(
      WorkspaceBubbleItem(
        workspaceId: 'artist:ptilopsis',
        displayTitle: t.ptilo.ptilopsis_artist,
        kind: WorkspaceBubbleKind.artist,
        itemCount: 18,
      ),
    );
    bubbles.openOrFocus(
      WorkspaceBubbleItem(
        workspaceId: 'novel:fuyunjian',
        displayTitle: t.ptilo.fuyun_jian_artbook,
        kind: WorkspaceBubbleKind.novel,
        progress: 0.64,
      ),
    );
    bubbles.unfocusToMain();
  }
}
