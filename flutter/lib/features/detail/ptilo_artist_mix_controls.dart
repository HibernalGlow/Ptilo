part of 'ptilo_detail_and_workspace_views.dart';

/// Sort / search / favorites-only toolbar for the mixed artist feed
/// (ADR-0026 M2).
class _PtiloArtistMixToolbar extends StatefulWidget {
  const _PtiloArtistMixToolbar({
    super.key,
    required this.controller,
    required this.artistId,
  });

  final PtiloWorkspaceController controller;
  final String artistId;

  @override
  State<_PtiloArtistMixToolbar> createState() => _PtiloArtistMixToolbarState();
}

class _PtiloArtistMixToolbarState extends State<_PtiloArtistMixToolbar> {
  late final TextEditingController _query = TextEditingController(
    text: widget.controller.artistMix(widget.artistId).query,
  );

  @override
  void dispose() {
    _query.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final id = widget.artistId;
    final mix = c.artistMix(id);
    final t = context.t.ptilo;
    final sorts = <String, String>{
      'date_desc': t.artist_mix_sort_date_desc,
      'date_asc': t.artist_mix_sort_date_asc,
      'popular': t.artist_mix_sort_popular,
      'score': t.artist_mix_sort_score,
      'title': t.artist_mix_sort_title,
    };
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          primary: false,
          child: ConnectedButtonGroup.singleSelect<String>(
            key: ValueKey('ptilo_artist_mix_sort_$id'),
            size: ConnectedButtonSize.s,
            selected: mix.sort,
            onChanged: (v) => c.setArtistMixOptions(id, sort: v),
            options: [
              for (final e in sorts.entries)
                ConnectedButtonOption<String>(
                  key: ValueKey('ptilo_artist_mix_sort_${e.key}'),
                  value: e.key,
                  label: Text(e.value),
                ),
            ],
          ),
        ),
        const SizedBox(height: 6),
        Row(
          children: [
            Expanded(
              child: SearchBar(
                key: ValueKey('ptilo_artist_mix_search_$id'),
                controller: _query,
                hintText: t.artist_mix_search_hint,
                leading: const GlyphIcon(AppGlyphs.search),
                onSubmitted: (q) => c.setArtistMixOptions(id, query: q),
              ),
            ),
            const SizedBox(width: 8),
            VenireAnimatedPill(
              key: ValueKey('ptilo_artist_mix_fav_$id'),
              label: t.artist_mix_favorites_only,
              selected: mix.favoritesOnly,
              onTap: () =>
                  c.setArtistMixOptions(id, favoritesOnly: !mix.favoritesOnly),
            ),
          ],
        ),
      ],
    );
  }
}

/// Footer: page buttons when one source is focused, otherwise load-more.
class _PtiloArtistMixFooter extends StatelessWidget {
  const _PtiloArtistMixFooter({
    required this.controller,
    required this.artistId,
  });

  final PtiloWorkspaceController controller;
  final String artistId;

  @override
  Widget build(BuildContext context) {
    final c = controller;
    final mix = c.artistMix(artistId);
    final t = context.t.ptilo;
    if (mix.focused != null) {
      final total = c.artistMixPageCount(artistId);
      return Row(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          IconButton.filledTonal(
            key: const ValueKey('ptilo_artist_mix_prev'),
            icon: const GlyphIcon(AppGlyphs.chevronBack),
            onPressed: mix.page > 1
                ? () => c.setArtistMixOptions(artistId, page: mix.page - 1)
                : null,
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12),
            child: Text(t.artist_mix_page(page: mix.page, total: total)),
          ),
          IconButton.filledTonal(
            key: const ValueKey('ptilo_artist_mix_next'),
            icon: const GlyphIcon(AppGlyphs.chevronForward),
            onPressed: mix.page < total
                ? () => c.setArtistMixOptions(artistId, page: mix.page + 1)
                : (mix.cursor != null && !mix.loading
                      ? () => c.loadArtistMix(artistId, more: true)
                      : null),
          ),
        ],
      );
    }
    if (mix.cursor == null) return const SizedBox.shrink();
    return Center(
      child: mix.loading
          ? const SizedBox(
              width: 24,
              height: 24,
              child: LoadingIndicatorM3E(),
            )
          : FilledButton.tonalIcon(
              key: const ValueKey('ptilo_artist_mix_load_more'),
              icon: const GlyphIcon(AppGlyphs.chevronDown),
              label: Text(t.artist_mix_load_more),
              onPressed: () => c.loadArtistMix(artistId, more: true),
            ),
    );
  }
}

/// `也见于 danbooru · e621` badge text for a mixed-feed card, or null.
String? ptiloArtistMixAlsoOnBadge(
  BuildContext context,
  PtiloWorkspaceController c,
  String artistId,
  PtiloArtworkItem art,
) {
  final sites = c.artistMix(artistId).alsoOn[art.id];
  if (sites == null || sites.isEmpty) return null;
  return context.t.ptilo.artist_mix_also_on(sites: sites.join(' · '));
}
