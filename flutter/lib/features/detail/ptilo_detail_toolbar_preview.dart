part of 'ptilo_detail_live_settings_sheet.dart';

class _LiveDetailToolbarPreview extends StatelessWidget {
  const _LiveDetailToolbarPreview({
    required this.config,
    required this.danmaku,
    required this.enabledSources,
    required this.imageLoadFrame,
  });

  final PtiloDetailZoneConfig config;
  final PtiloDanmakuConfig danmaku;
  final Set<DanmakuSource> enabledSources;
  final VenireImageLoadFrameConfig imageLoadFrame;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final danmakuOn = danmaku.enabled && danmaku.showInDetail;
    final isCentered =
        config.presentationStyle == PtiloDetailPresentationStyle.floatingCenter;

    return Column(
      children: [
        SizedBox(
          height: 100,
          width: double.infinity,
          child: VenireImageLoadFrame(
            showBadgeWhenDisabled: true,
            enabled: imageLoadFrame.enabled,
            style: imageLoadFrame.style,
            showCenterIndicator: imageLoadFrame.showCenterIndicator,
            indicatorStyle: imageLoadFrame.indicatorStyle,
            showPercentage: imageLoadFrame.showPercentage,
            progress: 0.68,
            borderRadius: 14,
            child: ClipRRect(
              borderRadius: BorderRadius.circular(14),
              child: Stack(
                fit: StackFit.expand,
                children: [
                  const VenireStageArtworkTile(seed: 1, radius: 14),
                  if (danmakuOn)
                    Align(
                      alignment: Alignment.topCenter,
                      child: PtiloDanmakuOverlay(
                        items: const [
                          (text: '#白面鸮', source: DanmakuSource.tags),
                          (text: '构图好棒', source: DanmakuSource.comments),
                        ],
                        enabledSources: enabledSources.isEmpty
                            ? {DanmakuSource.comments, DanmakuSource.tags}
                            : enabledSources,
                        config: danmaku,
                        maxLanes: 2,
                      ),
                    ),
                  if (isCentered)
                    Positioned(
                      top: 6,
                      left: 6,
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.surfaceContainerHighest.withValues(
                            alpha: 0.9,
                          ),
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            GlyphIcon(
                              AppGlyphs.arrowBack,
                              size: 11,
                              color: scheme.onSurface,
                            ),
                            const SizedBox(width: 3),
                            Text(
                              '返回',
                              style: Theme.of(context).textTheme.labelSmall
                                  ?.copyWith(
                                    fontSize: 10,
                                    fontWeight: FontWeight.w700,
                                  ),
                            ),
                          ],
                        ),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ),
        const SizedBox(height: 6),
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
          decoration: BoxDecoration(
            color: scheme.surfaceBright,
            borderRadius: BorderRadius.circular(14),
          ),
          child: PtiloDetailQuickStripRow(
            onOpenArtist: () {},
            onOpenReader: () {},
            onToggleExpand: () {},
            toolbarConfig: config,
            presentationStyle: config.presentationStyle,
            sidebarSide: config.sidebarSide,
            sidebarPinned: config.sidebarPinned,
            onTogglePinned: () {},
            onPinToBubble: () {},
            onChangeStyle: (_, _) {},
            onToggleDanmaku: () {},
            onClose: () {},
            onCustomize: () {},
            danmakuEnabled: danmakuOn,
            previewOnly: true,
          ),
        ),
      ],
    );
  }
}
