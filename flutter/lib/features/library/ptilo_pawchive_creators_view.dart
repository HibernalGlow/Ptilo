import 'package:flutter/material.dart';

import 'package:venire_design_system/venire_design_system.dart';
/// Pawchive 关注创作者列表（handle：`booru:pawchive:<service>:<id>`）。
/// 点击条目复用现有画师气泡（`openArtistBubble`）。
class PtiloPawchiveCreatorsView extends StatelessWidget {
  const PtiloPawchiveCreatorsView({
    super.key,
    required this.followedArtistIds,
    required this.onOpenArtist,
    required this.title,
    required this.emptyLabel,
  });

  static const handlePrefix = 'booru:pawchive:';

  final Iterable<String> followedArtistIds;
  final void Function(String artistId, String artistName) onOpenArtist;
  final String title;
  final String emptyLabel;

  static ({String service, String id})? parse(String handle) {
    if (!handle.toLowerCase().startsWith(handlePrefix)) return null;
    final parts = handle.split(':');
    if (parts.length < 4) return null;
    return (service: parts[2], id: parts.sublist(3).join(':'));
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final creators = [
      for (final h in followedArtistIds)
        if (parse(h) case final c?) (handle: h, service: c.service, id: c.id),
    ];
    return CustomScrollView(
      key: const ValueKey('ptilo_pawchive_creators_page'),
      slivers: [
        SliverPadding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
          sliver: SliverToBoxAdapter(
            child: Text(
              '$title · ${creators.length}',
              style: text.titleMedium?.copyWith(fontWeight: FontWeight.w800),
            ),
          ),
        ),
        if (creators.isEmpty)
          SliverFillRemaining(
            hasScrollBody: false,
            child: Center(
              child: Text(
                emptyLabel,
                style: text.bodyMedium?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
          )
        else
          SliverPadding(
            padding: const EdgeInsets.fromLTRB(8, 0, 8, 108),
            sliver: SliverList.builder(
              itemCount: creators.length,
              itemBuilder: (context, i) {
                final c = creators[i];
                final name = '${c.service} · ${c.id}';
                return ListTile(
                  key: ValueKey('ptilo_pawchive_creator_${c.handle}'),
                  leading: CircleAvatar(
                    backgroundColor: scheme.primaryContainer,
                    foregroundColor: scheme.onPrimaryContainer,
                    child: Text(
                      c.service.isEmpty ? '?' : c.service[0].toUpperCase(),
                    ),
                  ),
                  title: Text(
                    c.id,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                  subtitle: Text(c.service),
                  trailing: const GlyphIcon(AppGlyphs.chevronForward),
                  onTap: () => onOpenArtist(c.handle, name),
                );
              },
            ),
          ),
      ],
    );
  }
}
