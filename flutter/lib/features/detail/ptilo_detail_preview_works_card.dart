import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻 CMP `InspectorRelatedPreview` / `SpatialArtistWorksStrip`：
/// - 默认收起态采用等高变宽横向胶片带（按作品真实宽高比自适应尺寸）；
/// - 展开态自动切换为多列微型瀑布流（列数与单图尺寸随剩余宽度自适应，支持手动 56..200dp 调节与专注舞台放大）。
class PtiloDetailPreviewWorksCard extends StatefulWidget {
  const PtiloDetailPreviewWorksCard({
    super.key,
    required this.title,
    required this.items,
    required this.client,
    required this.onSelectArtwork,
    this.trailingAction = '主页',
    this.onOpenTrailing,
    this.onOpenFocusStage,
    this.showExpandControls = false,
    this.horizontalStrip = false,
    this.initialExpanded = true,
    this.preferLargerTiles = false,
  });

  final String title;
  final List<PtiloArtworkItem> items;
  final PtiloCoreClient client;
  final ValueChanged<PtiloArtworkItem> onSelectArtwork;
  final String trailingAction;
  final VoidCallback? onOpenTrailing;
  final VoidCallback? onOpenFocusStage;
  final bool showExpandControls;
  final bool horizontalStrip;
  final bool initialExpanded;
  final bool preferLargerTiles;

  @override
  State<PtiloDetailPreviewWorksCard> createState() =>
      _PtiloDetailPreviewWorksCardState();
}

class _PtiloDetailPreviewWorksCardState
    extends State<PtiloDetailPreviewWorksCard> {
  static const _tileTints = [
    Color(0xFFCDE9A3),
    Color(0xFFDDE5D2),
    Color(0xFFBFE9EE),
    Color(0xFFD8E6C5),
  ];
  static const _sizePresets = [(64, '小'), (96, '中'), (136, '大'), (176, '超大')];

  late bool _expanded;
  bool _showSizeControls = false;
  double? _manualTileSizeDp;

  @override
  void initState() {
    super.initState();
    _expanded = !widget.horizontalStrip && widget.initialExpanded;
  }

  @override
  void didUpdateWidget(covariant PtiloDetailPreviewWorksCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.horizontalStrip != widget.horizontalStrip) {
      _expanded = !widget.horizontalStrip && widget.initialExpanded;
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final items = widget.items;
    return DetailBentoSurface(
      child: AnimatedSize(
        duration: VenireMotion.defaultEffects,
        curve: VenireMotion.standardSpatialCurve,
        alignment: Alignment.topCenter,
        child: LayoutBuilder(
          builder: (context, constraints) {
            final availW = constraints.maxWidth.isFinite
                ? constraints.maxWidth.clamp(120.0, 2000.0)
                : 320.0;
            final minColW =
                _manualTileSizeDp ?? (widget.preferLargerTiles ? 132.0 : 112.0);
            final cols = ((availW + 8) / (minColW + 8)).floor().clamp(2, 5);
            final rowH =
                _manualTileSizeDp ??
                (availW >= 520
                    ? 96.0
                    : availW >= 360
                    ? 88.0
                    : 78.0);
            final useGrid = _expanded && !widget.horizontalStrip;

            return Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailBentoSectionHeader(
                  title: widget.title,
                  countText: '${items.length}',
                  trailing: [
                    if (widget.onOpenFocusStage != null && items.isNotEmpty)
                      DetailMiniPill(
                        key: const ValueKey('ptilo_detail_related_focus_btn'),
                        label: '放大',
                        onTap: widget.onOpenFocusStage,
                      ),
                    DetailMiniPill(
                      label: _manualTileSizeDp == null
                          ? '自动'
                          : '${_manualTileSizeDp!.round()}dp',
                      highlighted:
                          _showSizeControls || _manualTileSizeDp != null,
                      onTap: () => setState(
                        () => _showSizeControls = !_showSizeControls,
                      ),
                    ),
                    if (widget.showExpandControls)
                      DetailMiniPill(
                        label: _expanded ? '收起' : '展开',
                        trailingIcon: _expanded
                            ? Icons.keyboard_arrow_up_rounded
                            : Icons.keyboard_arrow_down_rounded,
                        highlighted: _expanded,
                        onTap: () => setState(() => _expanded = !_expanded),
                      )
                    else
                      InkWell(
                        borderRadius: BorderRadius.circular(999),
                        onTap: widget.onOpenTrailing,
                        child: Padding(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 4,
                            vertical: 2,
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(
                                widget.trailingAction,
                                style: Theme.of(context).textTheme.labelSmall
                                    ?.copyWith(
                                      color: scheme.primary,
                                      fontWeight: FontWeight.w700,
                                    ),
                              ),
                              Icon(
                                Icons.chevron_right_rounded,
                                size: 14,
                                color: scheme.primary,
                              ),
                            ],
                          ),
                        ),
                      ),
                  ],
                ),
                if (_showSizeControls) ...[
                  const SizedBox(height: 8),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 8,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.surfaceContainerHigh,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: [
                            DetailMiniPill(
                              label: '自动',
                              highlighted: _manualTileSizeDp == null,
                              onTap: () =>
                                  setState(() => _manualTileSizeDp = null),
                            ),
                            for (final (dp, label) in _sizePresets)
                              DetailMiniPill(
                                label: '$label $dp',
                                highlighted:
                                    _manualTileSizeDp?.round() == dp,
                                onTap: () => setState(
                                  () => _manualTileSizeDp = dp.toDouble(),
                                ),
                              ),
                          ],
                        ),
                        VenireSlider(
                          value: (_manualTileSizeDp ?? rowH).clamp(56.0, 200.0),
                          min: 56,
                          max: 200,
                          divisions: 36,
                          onChanged: (v) => setState(
                            () => _manualTileSizeDp = (v / 4).round() * 4.0,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
                const SizedBox(height: 10),
                if (items.isEmpty)
                  Text(
                    '暂无更多作品',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  )
                else if (!useGrid)
                  SizedBox(
                    height: rowH,
                    child: VenireExpressiveCarousel.uncontained(
                      itemExtent: (rowH * 1.12).clamp(84.0, 210.0),
                      shrinkExtent: 48,
                      borderRadius: BorderRadius.circular(14),
                      onTap: (idx) => widget.onSelectArtwork(items[idx]),
                      children: [
                        for (var idx = 0;
                            idx < items.length.clamp(0, 12);
                            idx++)
                          _MiniWorkTile(
                            item: items[idx],
                            tint: _tileTints[idx % _tileTints.length],
                            client: widget.client,
                            onTap: () => widget.onSelectArtwork(items[idx]),
                          ),
                      ],
                    ),
                  )
                else
                  GridView.builder(
                    shrinkWrap: true,
                    physics: const NeverScrollableScrollPhysics(),
                    gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                      crossAxisCount: cols,
                      mainAxisSpacing: 8,
                      crossAxisSpacing: 8,
                      childAspectRatio: 0.88,
                    ),
                    itemCount: items.length.clamp(0, cols * 4),
                    itemBuilder: (context, idx) => _MiniWorkTile(
                      item: items[idx],
                      tint: _tileTints[idx % _tileTints.length],
                      client: widget.client,
                      onTap: () => widget.onSelectArtwork(items[idx]),
                    ),
                  ),
              ],
            );
          },
        ),
      ),
    );
  }
}

class _MiniWorkTile extends StatelessWidget {
  const _MiniWorkTile({
    required this.item,
    required this.tint,
    required this.client,
    required this.onTap,
  });

  final PtiloArtworkItem item;
  final Color tint;
  final PtiloCoreClient client;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: tint,
      borderRadius: BorderRadius.circular(14),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (item.previewUrl.isNotEmpty)
              PtiloAsyncImage(
                url: item.previewUrl,
                client: client,
                fit: BoxFit.cover,
                fallbackTopColor: tint,
                fallbackBottomColor: tint,
              ),
            if (item.pageCount > 1)
              Positioned(
                top: 6,
                right: 6,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 6,
                    vertical: 2,
                  ),
                  decoration: BoxDecoration(
                    color: Colors.black.withValues(alpha: 0.56),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    '${item.pageCount}P',
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 10,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

/// 详情页「推荐画师 / 相关画师」卡片：画师之间采用普通横向列表，单个画师内部代表作采用 [VenireExpressiveCarousel]。
class PtiloDetailRelatedArtistsCarouselCard extends StatelessWidget {
  const PtiloDetailRelatedArtistsCarouselCard({
    super.key,
    required this.artists,
    required this.client,
    required this.followedArtistIds,
    required this.onOpenArtist,
    required this.onToggleFollow,
  });

  final List<PtiloUserSearchSummary> artists;
  final PtiloCoreClient client;
  final Set<String> followedArtistIds;
  final void Function(String artistId, String artistName) onOpenArtist;
  final ValueChanged<String> onToggleFollow;

  @override
  Widget build(BuildContext context) {
    if (artists.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final visible = artists.take(12).toList(growable: false);
    final hasAnySamples = visible.any((u) => u.sampleIllustUrls.isNotEmpty);
    return DetailBentoSurface(
      key: const ValueKey('ptilo_detail_related_artists_carousel'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          DetailBentoSectionHeader(
            title: '推荐画师',
            countText: '${visible.length}',
          ),
          const SizedBox(height: 10),
          SizedBox(
            height: hasAnySamples ? 168 : 66,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: visible.length,
              separatorBuilder: (_, _) => const SizedBox(width: 8),
              itemBuilder: (context, index) {
                final user = visible[index];
                final targetId = 'artist:${user.id}';
                final followed =
                    user.isFollowed || followedArtistIds.contains(targetId);
                return SizedBox(
                  width: hasAnySamples ? 216 : 196,
                  child: Material(
                    color: scheme.surfaceContainerHigh,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(16),
                    ),
                    clipBehavior: Clip.antiAlias,
                    child: Padding(
                      padding: const EdgeInsets.all(8),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          InkWell(
                            borderRadius: BorderRadius.circular(10),
                            onTap: () => onOpenArtist(targetId, user.name),
                            child: Row(
                              children: [
                                ClipOval(
                                  child: PtiloAvatarImage(
                                    url: user.avatarUrl,
                                    name: user.name,
                                    client: client,
                                    size: 32,
                                  ),
                                ),
                                const SizedBox(width: 8),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    mainAxisAlignment: MainAxisAlignment.center,
                                    children: [
                                      Text(
                                        user.name,
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: Theme.of(context)
                                            .textTheme
                                            .labelLarge
                                            ?.copyWith(
                                              fontWeight: FontWeight.w700,
                                            ),
                                      ),
                                      if (user.account.isNotEmpty)
                                        Text(
                                          '@${user.account}',
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: Theme.of(context)
                                              .textTheme
                                              .labelSmall
                                              ?.copyWith(
                                                color: scheme.onSurfaceVariant,
                                              ),
                                        ),
                                    ],
                                  ),
                                ),
                                IconButton.filledTonal(
                                  visualDensity: VisualDensity.compact,
                                  padding: EdgeInsets.zero,
                                  constraints: const BoxConstraints.tightFor(
                                    width: 28,
                                    height: 28,
                                  ),
                                  onPressed: () => onToggleFollow(targetId),
                                  icon: Icon(
                                    followed
                                        ? Icons.check_rounded
                                        : Icons.person_add_alt_1_rounded,
                                    size: 15,
                                  ),
                                ),
                              ],
                            ),
                          ),
                          if (hasAnySamples) ...[
                            const SizedBox(height: 8),
                            Expanded(
                              child: user.sampleIllustUrls.isEmpty
                                  ? Center(
                                      child: Text(
                                        '点击查看画师主页',
                                        style: Theme.of(context)
                                            .textTheme
                                            .labelSmall
                                            ?.copyWith(
                                              color: scheme.onSurfaceVariant,
                                            ),
                                      ),
                                    )
                                  : VenireExpressiveCarousel.hero(
                                      flexWeights:
                                          user.sampleIllustUrls.length > 1
                                          ? const [7, 3]
                                          : const [1],
                                      borderRadius: BorderRadius.circular(12),
                                      padding: const EdgeInsets.only(right: 4),
                                      onTap: (_) =>
                                          onOpenArtist(targetId, user.name),
                                      children: [
                                        for (final url in user.sampleIllustUrls)
                                          PtiloAsyncImage(
                                            isThumbnail: true,
                                            decodeLogicalWidth: 156,
                                            url: url,
                                            client: client,
                                            fit: BoxFit.cover,
                                            fallbackTopColor:
                                                scheme.surfaceContainerHighest,
                                            fallbackBottomColor:
                                                scheme.surfaceContainer,
                                          ),
                                      ],
                                    ),
                            ),
                          ],
                        ],
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
