part of 'ptilo_detail_and_workspace_views.dart';

/// Mixed multi-source selector for the artist workspace (ADR-0026 M2).
///
/// Tap toggles a source; long-press focuses one source, long-press again
/// restores the previous selection. Failed sources show a warning icon.
class _PtiloArtistMixSourceBar extends StatelessWidget {
  const _PtiloArtistMixSourceBar({
    required this.controller,
    required this.artistId,
  });

  final PtiloWorkspaceController controller;
  final String artistId;

  @override
  Widget build(BuildContext context) {
    final mix = controller.artistMix(artistId);
    if (mix.handles.length < 2) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final engineCounts = <String, int>{};
    for (final h in mix.handles) {
      final eng = (mix.handleLabels[h] ?? h).trim().toUpperCase();
      engineCounts[eng] = (engineCounts[eng] ?? 0) + 1;
    }
    String labelFor(String handle) {
      final eng = (mix.handleLabels[handle] ?? handle).trim().toUpperCase();
      if ((engineCounts[eng] ?? 0) <= 1) return eng;
      var suffix = handle;
      if (suffix.startsWith('artist:')) {
        suffix = suffix.substring('artist:'.length);
      } else if (suffix.startsWith('booru:')) {
        final parts = suffix.split(':');
        suffix = parts.length >= 3 ? parts.sublist(2).join(':') : suffix;
      }
      return suffix.isEmpty ? eng : '$eng · $suffix';
    }
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      primary: false,
      child: ConnectedButtonGroup.multiSelect<String>(
        key: ValueKey('ptilo_artist_mix_sources_$artistId'),
        size: ConnectedButtonSize.s,
        selected: mix.selected,
        onChanged: (next) =>
            controller.setArtistMixSelection(artistId, next),
        options: [
          for (final h in mix.handles)
            ConnectedButtonOption<String>(
              key: ValueKey('ptilo_artist_mix_source_$h'),
              value: h,
              label: Text(
                labelFor(h),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
              icon: switch (mix.sourceStates[h]) {
                null || 'ok' => mix.focused == h
                    ? const GlyphIcon(AppGlyphs.locate)
                    : null,
                _ => GlyphIcon(AppGlyphs.warning, color: scheme.error),
              },
              onLongPress: () =>
                  controller.toggleArtistMixFocus(artistId, h),
            ),
        ],
      ),
    );
  }
}
