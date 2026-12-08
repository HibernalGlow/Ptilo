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
                (mix.handleLabels[h] ?? h).toUpperCase(),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
              icon: switch (mix.sourceStates[h]) {
                null || 'ok' => mix.focused == h
                    ? const Icon(Icons.center_focus_strong_rounded)
                    : null,
                _ => Icon(Icons.warning_amber_rounded, color: scheme.error),
              },
              onLongPress: () =>
                  controller.toggleArtistMixFocus(artistId, h),
            ),
        ],
      ),
    );
  }
}
