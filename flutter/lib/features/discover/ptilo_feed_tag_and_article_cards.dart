part of 'ptilo_feed_cards.dart';

/// 原版 `PrimeTagCard`：优先显示趋势标签封面；仅当存在多张有效预览图时展示多图拼贴，
/// 仅有单张封面或缺失时铺满整张卡片，避免渲染无意义的空色块占位。
class PtiloHotTagClusterCard extends StatelessWidget {
  const PtiloHotTagClusterCard({
    super.key,
    required this.zh,
    required this.jp,
    required this.color,
    this.previewUrl = '',
    this.previewUrls = const [],
    this.client,
  });

  final String zh;
  final String jp;
  final Color color;
  final String previewUrl;
  final List<String> previewUrls;
  final PtiloCoreClient? client;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final isEnergy = energy != null;
    final Color hiColor = isEnergy
        ? (color == VenireEnergyTokens.blueBase
              ? VenireEnergyTokens.blueHighlight
              : color == VenireEnergyTokens.redBase
              ? VenireEnergyTokens.redHighlight
              : color == VenireEnergyTokens.yellowBase
              ? VenireEnergyTokens.yellowHighlight
              : VenireEnergyTokens.greenHighlight)
        : scheme.primaryContainer;
    final fallbackTop = isEnergy
        ? color
        : Color.lerp(color, scheme.primaryContainer, 0.45)!;
    final fallbackBottom = isEnergy
        ? hiColor
        : Color.lerp(color, scheme.surfaceContainerHighest, 0.35)!;

    final resolvedUrls = <String>[
      if (previewUrl.trim().isNotEmpty) previewUrl.trim(),
      for (final u in previewUrls)
        if (u.trim().isNotEmpty && u.trim() != previewUrl.trim()) u.trim(),
    ].take(3).toList(growable: false);

    Widget buildTile(String url, double radius) => ClipRRect(
      borderRadius: BorderRadius.circular(radius),
      child: PtiloAsyncImage(
        isThumbnail: true,
        url: url,
        client: client,
        fit: BoxFit.cover,
        fallbackTopColor: fallbackTop,
        fallbackBottomColor: fallbackBottom,
      ),
    );

    final Widget media = resolvedUrls.length >= 2
        ? Row(
            children: [
              for (var i = 0; i < resolvedUrls.length; i++) ...[
                if (i > 0) const SizedBox(width: 4),
                Expanded(
                  flex: i == 0 ? 2 : 1,
                  child: buildTile(resolvedUrls[i], i == 0 ? 14 : 12),
                ),
              ],
            ],
          )
        : buildTile(resolvedUrls.isNotEmpty ? resolvedUrls.first : '', 14);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Expanded(child: media),
        const SizedBox(height: 6),
        Text(
          zh,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: Theme.of(context).textTheme.labelMedium
              ?.copyWith(fontWeight: FontWeight.w700),
        ),
        Text(
          jp,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: Theme.of(context).textTheme.labelSmall
              ?.copyWith(color: scheme.onSurfaceVariant, fontSize: 10),
        ),
      ],
    );
  }
}

/// 1:1 复刻原版 `PixivisionCard`（16:9 封面 + 分类角标 + 发布日期）。
class PtiloSpotlightArticleCard extends StatelessWidget {
  const PtiloSpotlightArticleCard({
    super.key,
    required this.article,
    required this.client,
    required this.onTap,
  });

  final PtiloSpotlightArticle article;
  final PtiloCoreClient? client;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final categoryText = article.subcategoryLabel.isNotEmpty
        ? article.subcategoryLabel
        : article.category;
    return M3ECard(
      variant: M3ECardVariant.filled,
      color: scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(20),
      padding: EdgeInsets.zero,
      elevation: 0,
      width: 248,
      onPressed: onTap,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          AspectRatio(
            aspectRatio: 16 / 9,
            child: Stack(
              fit: StackFit.expand,
              children: [
                PtiloAsyncImage(
                  isThumbnail: true,
                  url: article.thumbnailUrl,
                  client: client,
                  fit: BoxFit.cover,
                ),
                if (categoryText.isNotEmpty)
                  Positioned(
                    top: 8,
                    left: 8,
                    child: _CornerBadge(
                      label: categoryText,
                      background: scheme.tertiaryContainer.withValues(
                        alpha: 0.94,
                      ),
                      foreground: scheme.onTertiaryContainer,
                    ),
                  ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 10, 12, 10),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                PtiloTranslatedText(
                  article.title,
                  kind: PtiloTranslationContext.title,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelLarge
                      ?.copyWith(fontWeight: FontWeight.w700),
                ),
                if (article.publishDate.isNotEmpty) ...[
                  const SizedBox(height: 4),
                  Text(
                    article.publishDate.split('T').first,
                    style: Theme.of(context).textTheme.labelSmall
                        ?.copyWith(color: scheme.onSurfaceVariant),
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}
