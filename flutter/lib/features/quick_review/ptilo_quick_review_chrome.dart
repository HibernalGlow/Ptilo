part of 'ptilo_quick_review_page.dart';

class _QuickReviewExpressiveHeader extends StatelessWidget {
  const _QuickReviewExpressiveHeader({
    required this.controller,
    required this.activeBatch,
    required this.hasAccount,
    required this.isPhone,
    required this.enabled,
    required this.isBubble,
    required this.sourceLabel,
    required this.feedLayoutMode,
    required this.layoutButtonKey,
    required this.onCycleFeedLayout,
    required this.onLongPressFeedLayout,
    required this.onOpenSettings,
    required this.onTogglePresentation,
    required this.topBarTrailingSlot,
    required this.onHandoff,
  });

  final QuickReviewController controller;
  final QuickReviewBatchSnapshot? activeBatch;
  final bool hasAccount;
  final bool isPhone;
  final bool enabled;
  final bool isBubble;
  final String? sourceLabel;
  final String feedLayoutMode;
  final GlobalKey layoutButtonKey;
  final VoidCallback onCycleFeedLayout;
  final VoidCallback onLongPressFeedLayout;
  final VoidCallback onOpenSettings;
  final VoidCallback? onTogglePresentation;
  final Widget? topBarTrailingSlot;
  final VoidCallback? onHandoff;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final totalCount = activeBatch?.totalItemCount ?? 0;
    final progress = totalCount > 0
        ? (controller.reviewedCount / totalCount).clamp(0.0, 1.0)
        : 0.0;
    final batchTag =
        (activeBatch != null &&
            controller.batchHistoryCount > 1 &&
            controller.batchIndex > 0)
        ? t.ptilo.batch_controller_batchindex_controller_batchhistorycount(
            ph1: controller.batchIndex,
            ph2: controller.batchHistoryCount,
          )
        : null;
    final subtitle =
        sourceLabel ??
        (activeBatch != null
            ? [
                ?batchTag,
                if (activeBatch!.source != null) activeBatch!.source!.label,
              ].join(' · ')
            : '${controller.preferences.media.label} · ${(hasAccount ? controller.preferences.source : QuickReviewSource.history).label}');
    final layoutIcon = switch (feedLayoutMode) {
      'grid' => Icons.grid_view_rounded,
      'social' => Icons.view_agenda_outlined,
      _ => Icons.dashboard_rounded,
    };
    final layoutTooltip = switch (feedLayoutMode) {
      'grid' => '网格视图（单击切换 / 长按密度）',
      'social' => '信息流视图（单击切换 / 长按密度）',
      _ => '瀑布流视图（单击切换 / 长按密度）',
    };

    return Padding(
      key: const ValueKey('quick_review_header'),
      padding: const EdgeInsets.only(top: 6, bottom: 8),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            children: [
              Container(
                width: isPhone ? 36 : 38,
                height: isPhone ? 36 : 38,
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  borderRadius: BorderRadius.circular(12),
                ),
                alignment: Alignment.center,
                child: Icon(
                  Icons.play_arrow_rounded,
                  size: 18,
                  color: scheme.onPrimaryContainer,
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Row(
                      children: [
                        Flexible(
                          child: Semantics(
                            header: true,
                            child: Text(
                              t.ptilo.quick_review,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style:
                                  (isPhone
                                          ? textTheme.titleMedium
                                          : textTheme.titleLarge)
                                      ?.copyWith(fontWeight: FontWeight.w900),
                            ),
                          ),
                        ),
                        if (activeBatch != null) ...[
                          const SizedBox(width: 6),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 2,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.secondaryContainer,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              '${controller.reviewedCount}/$totalCount',
                              style: textTheme.labelSmall?.copyWith(
                                fontWeight: FontWeight.w600,
                                color: scheme.onSecondaryContainer,
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                    Text(
                      subtitle.isEmpty
                          ? (activeBatch?.media.label ?? '')
                          : subtitle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
              if (controller.busy)
                const Padding(
                  padding: EdgeInsets.only(right: 8),
                  child: SizedBox(
                    width: 18,
                    height: 18,
                    child: FittedBox(child: M3EProgressIndicator.circular()),
                  ),
                ),
              ConnectedButtonGroup(
                size: ConnectedButtonSize.m,
                height: 44,
                items: [
                  ConnectedButtonItem(
                    key: layoutButtonKey,
                    tooltip: layoutTooltip,
                    onPressed: onCycleFeedLayout,
                    onLongPress: onLongPressFeedLayout,
                    icon: Icon(layoutIcon),
                  ),
                  if (onHandoff != null)
                    ConnectedButtonItem(
                      key: const ValueKey('quick_review_handoff_rossi'),
                      tooltip: t.ptilo.reader_handoff_review,
                      onPressed: onHandoff,
                      icon: const Icon(Icons.collections_bookmark_outlined),
                    ),
                  ConnectedButtonItem(
                    key: const ValueKey('quick_review_settings'),
                    tooltip: t.ptilo.review_settings,
                    enabled: enabled,
                    onPressed: enabled ? onOpenSettings : null,
                    icon: const Icon(Icons.settings_rounded),
                  ),
                  if (onTogglePresentation != null)
                    ConnectedButtonItem(
                      key: const ValueKey('quick_review_presentation_toggle'),
                      tooltip: isBubble
                          ? t.ptilo.open_review_in_place
                          : t.ptilo.open_review_in_bubble,
                      onPressed: onTogglePresentation,
                      icon: Icon(
                        isBubble
                            ? Icons.open_in_full_rounded
                            : Icons.picture_in_picture_alt_rounded,
                      ),
                    ),
                ],
              ),
              if (topBarTrailingSlot != null) ...[
                const SizedBox(width: 6),
                topBarTrailingSlot!,
              ],
            ],
          ),
          if (activeBatch != null) ...[
            const SizedBox(height: 6),
            ClipRRect(
              borderRadius: BorderRadius.circular(999),
              child: M3EProgressIndicator.linear(value: progress),
            ),
          ],
        ],
      ),
    );
  }
}

class _QuickReviewStartCard extends StatelessWidget {
  const _QuickReviewStartCard({
    required this.controller,
    required this.hasAccount,
    required this.sourceLabel,
    required this.compact,
    required this.enabled,
    required this.onStart,
    required this.onPreviousBatch,
    required this.onSettings,
  });

  final QuickReviewController controller;
  final bool hasAccount;
  final String? sourceLabel;
  final bool compact;
  final bool enabled;
  final VoidCallback onStart;
  final VoidCallback onPreviousBatch;
  final VoidCallback onSettings;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final source = hasAccount
        ? controller.preferences.source
        : QuickReviewSource.history;
    final limitLabel = controller.preferences.batchSize > 0
        ? t.ptilo.up_to_controller_preferences_batchsize(
            ph1: controller.preferences.batchSize,
          )
        : t.ptilo.unlimited;

    return SingleChildScrollView(
      padding: const EdgeInsets.only(bottom: 96),
      child: SizedBox(
        width: double.infinity,
        child: Material(
          color: scheme.surfaceContainerLow,
          borderRadius: BorderRadius.circular(VenireShapes.extraLarge),
          child: Padding(
            padding: EdgeInsets.all(compact ? 20 : 28),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.start_a_quick_review_batch,
                  style: textTheme.headlineSmall,
                ),
                const SizedBox(height: 12),
                Text(
                  '${controller.preferences.media.label} · ${sourceLabel ?? source.label} · $limitLabel',
                  style: textTheme.bodyLarge,
                ),
                const SizedBox(height: 8),
                Text(
                  sourceLabel == null
                      ? t
                            .ptilo
                            .tap_review_settings_to_adjust_content_type_source_and_artworks_per_batch
                      : t
                            .ptilo
                            .this_review_follows_the_current_browse_source_adjust_batch_size_and_read_filter_in_review_settings,
                  style: textTheme.bodyMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 16),
                if (enabled)
                  Wrap(
                    spacing: 10,
                    runSpacing: 8,
                    children: [
                      FilledButton(
                        onPressed: onStart,
                        child: Text(
                          controller.error == null
                              ? t.ptilo.start_review
                              : t.ptilo.retry,
                        ),
                      ),
                      FilledButton.tonalIcon(
                        onPressed: onSettings,
                        icon: const Icon(Icons.settings_rounded, size: 16),
                        label: Text(t.ptilo.review_settings),
                      ),
                      if (controller.canGoPreviousBatch)
                        OutlinedButton(
                          onPressed: onPreviousBatch,
                          child: Text(t.ptilo.back_to_previous_batch),
                        ),
                    ],
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
