part of 'ptilo_feed_cards.dart';

/// 原版 `PrimeTagCard`：优先显示趋势标签封面，缺失时回退色块。
class PtiloHotTagClusterCard extends StatelessWidget {
  const PtiloHotTagClusterCard({
    super.key,
    required this.zh,
    required this.jp,
    required this.color,
    this.previewUrl = '',
    this.client,
  });

  final String zh;
  final String jp;
  final Color color;
  final String previewUrl;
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
    return SizedBox(
      width: 164,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: Row(
              children: [
                Expanded(
                  flex: 2,
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(14),
                    child: PtiloAsyncImage(
                      isThumbnail: true,
                      url: previewUrl,
                      client: client,
                      fit: BoxFit.cover,
                      fallbackTopColor: isEnergy
                          ? color
                          : Color.lerp(color, scheme.primaryContainer, 0.45)!,
                      fallbackBottomColor: isEnergy
                          ? hiColor
                          : Color.lerp(
                              color,
                              scheme.surfaceContainerHighest,
                              0.35,
                            )!,
                    ),
                  ),
                ),
                const SizedBox(width: 4),
                Expanded(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: isEnergy
                            ? [color.withValues(alpha: 0.78), hiColor]
                            : [
                                Color.lerp(
                                  color,
                                  scheme.secondaryContainer,
                                  0.58,
                                )!,
                                Color.lerp(
                                  color,
                                  scheme.surfaceContainerHigh,
                                  0.45,
                                )!,
                              ],
                      ),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: const SizedBox.expand(),
                  ),
                ),
                const SizedBox(width: 4),
                Expanded(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: isEnergy
                            ? [hiColor, color.withValues(alpha: 0.45)]
                            : [
                                Color.lerp(
                                  color,
                                  scheme.tertiaryContainer,
                                  0.65,
                                )!,
                                Color.lerp(
                                  color,
                                  scheme.surfaceContainerHighest,
                                  0.55,
                                )!,
                              ],
                      ),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: const SizedBox.expand(),
                  ),
                ),
              ],
            ),
          ),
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
      ),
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
                Text(
                  article.title,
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
