import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';

/// 通用外站关注创作者列表（自动订阅 [PtiloActiveSiteScope]，支持 Pawchive / Kemono / Coomer 等）。
/// 点击条目复用现有画师气泡（`openArtistBubble`），统一使用 [VenireRecommendedCreatorCard] 展示代表作预览图。
class PtiloPawchiveCreatorsView extends StatelessWidget {
  const PtiloPawchiveCreatorsView({
    super.key,
    required this.followedArtistIds,
    required this.onOpenArtist,
    required this.title,
    required this.emptyLabel,
    this.showBackButton = false,
    this.onBack,
    this.onRefresh,
    this.client,
    this.previewUrlsForArtist,
  });

  static const handlePrefix = 'booru:pawchive:';

  final Iterable<String> followedArtistIds;
  final void Function(String artistId, String artistName) onOpenArtist;
  final String title;
  final String emptyLabel;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onRefresh;
  final PtiloCoreClient? client;
  final List<String> Function(String artistHandle)? previewUrlsForArtist;

  static ({String service, String id})? parse(String handle) {
    if (!handle.toLowerCase().startsWith('booru:')) return null;
    final parts = handle.split(':');
    if (parts.length >= 4) {
      return (service: parts[2], id: parts.sublist(3).join(':'));
    }
    if (parts.length == 3) {
      return (service: '', id: parts[2]);
    }
    return null;
  }

  @override
  Widget build(BuildContext context) {
    final site = PtiloActiveSiteScope.of(context);
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final creators = [
      for (final h in followedArtistIds)
        if (site.matchesArtistId(h))
          if (parse(h) case final c?) (handle: h, service: c.service, id: c.id),
    ];
    final heading = site.isExternal ? '${site.displayName} · $title' : title;
    final baseUrl = site.baseUrl.trim().replaceAll(RegExp(r'/+$'), '');
    return CustomScrollView(
      key: const ValueKey('ptilo_pawchive_creators_page'),
      slivers: [
        SliverPadding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 10),
          sliver: SliverToBoxAdapter(
            child: Row(
              children: [
                if (showBackButton && onBack != null) ...[
                  IconButton.filledTonal(
                    key: const ValueKey('ptilo_top_bar_back_button'),
                    visualDensity: VisualDensity.compact,
                    constraints: const BoxConstraints.tightFor(
                      width: 36,
                      height: 36,
                    ),
                    padding: EdgeInsets.zero,
                    style: IconButton.styleFrom(
                      backgroundColor: scheme.surfaceContainerHigh,
                      foregroundColor: scheme.onSurface,
                    ),
                    onPressed: onBack,
                    icon: const GlyphIcon(AppGlyphs.arrowBack, size: 18),
                    tooltip: '返回',
                  ),
                  const SizedBox(width: 10),
                ],
                Expanded(
                  child: Row(
                    children: [
                      Flexible(
                        child: Text(
                          heading,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: text.titleLarge?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                      const SizedBox(width: 8),
                      VenireBadge(
                        label: '${creators.length}',
                        tone: VenireTone.secondary,
                        compact: true,
                      ),
                    ],
                  ),
                ),
                if (onRefresh != null)
                  FilledButton.tonalIcon(
                    key: const ValueKey('ptilo_creators_sync_btn'),
                    onPressed: onRefresh,
                    style: FilledButton.styleFrom(
                      visualDensity: VisualDensity.compact,
                      shape: const StadiumBorder(),
                    ),
                    icon: const GlyphIcon(AppGlyphs.refresh, size: 16),
                    label: const Text('同步关注'),
                  ),
              ],
            ),
          ),
        ),
        if (creators.isEmpty)
          SliverFillRemaining(
            hasScrollBody: false,
            child: VenireEmptyState(
              icon: Icons.people_outline_rounded,
              title: emptyLabel,
              subtitle: site.isExternal
                  ? '在 ${site.displayName} 画师页点击关注，或配置凭据后点击右上角同步'
                  : null,
            ),
          )
        else
          SliverPadding(
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 108),
            sliver: SliverLayoutBuilder(
              builder: (context, constraints) {
                final width = constraints.crossAxisExtent;
                final columns = width >= 1040 ? 3 : (width >= 600 ? 2 : 1);
                if (columns == 1) {
                  return SliverList.separated(
                    itemCount: creators.length,
                    separatorBuilder: (_, _) => const SizedBox(height: 12),
                    itemBuilder: (context, i) => SizedBox(
                      height: 210,
                      child: _buildCreatorCard(
                        context,
                        creator: creators[i],
                        baseUrl: baseUrl,
                      ),
                    ),
                  );
                }
                return SliverGrid(
                  gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: columns,
                    mainAxisSpacing: 12,
                    crossAxisSpacing: 12,
                    mainAxisExtent: 214,
                  ),
                  delegate: SliverChildBuilderDelegate(
                    (context, i) => _buildCreatorCard(
                      context,
                      creator: creators[i],
                      baseUrl: baseUrl,
                    ),
                    childCount: creators.length,
                  ),
                );
              },
            ),
          ),
      ],
    );
  }

  Widget _buildCreatorCard(
    BuildContext context, {
    required ({String handle, String service, String id}) creator,
    required String baseUrl,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final name = creator.service.isNotEmpty
        ? '${creator.service} · ${creator.id}'
        : creator.id;
    final avatarUrl = (creator.service.isNotEmpty && baseUrl.isNotEmpty)
        ? '$baseUrl/icons/${creator.service}/${creator.id}'
        : '';
    final previewUrls = (previewUrlsForArtist?.call(creator.handle) ?? const [])
        .where((u) => u.trim().isNotEmpty)
        .take(6)
        .toList(growable: false);

    return VenireRecommendedCreatorCard(
      key: ValueKey('ptilo_pawchive_creator_${creator.handle}'),
      name: creator.id,
      width: double.infinity,
      serviceLabel: previewUrls.isNotEmpty
          ? '${creator.service} · ${previewUrls.length} 件预览作品'
          : creator.service,
      avatar: VenireCreatorAvatar(
        name: creator.service.isEmpty ? creator.id : creator.service,
        imageUrl: avatarUrl,
        size: 34,
      ),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (creator.service.isNotEmpty) ...[
            VenireBadge(
              label: creator.service,
              tone: VenireTone.neutral,
              compact: true,
            ),
            const SizedBox(width: 4),
          ],
          GlyphIcon(
            AppGlyphs.chevronForward,
            size: 16,
            color: scheme.onSurfaceVariant,
          ),
        ],
      ),
      onTapArtist: () => onOpenArtist(creator.handle, name),
      onTapPreview: (_) => onOpenArtist(creator.handle, name),
      emptyPreviewLabel: '点击进入创作者主页浏览作品',
      previewChildren: [
        for (final url in previewUrls)
          if (client != null)
            PtiloAsyncImage(
              url: url,
              client: client!,
              fit: BoxFit.cover,
              isThumbnail: true,
              decodeLogicalWidth: 220,
              fallbackTopColor: scheme.surfaceContainerHighest,
              fallbackBottomColor: scheme.surfaceContainer,
            )
          else
            Image.network(
              url,
              fit: BoxFit.cover,
              errorBuilder: (_, _, _) => ColoredBox(
                color: scheme.surfaceContainerHighest,
              ),
            ),
      ],
    );
  }
}
