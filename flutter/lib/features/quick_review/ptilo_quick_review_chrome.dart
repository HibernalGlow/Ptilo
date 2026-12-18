part of 'ptilo_quick_review_page.dart';

class _QuickReviewExpressiveHeader extends StatelessWidget {
  const _QuickReviewExpressiveHeader({
    required this.controller,
    required this.activeBatch,
    required this.hasAccount,
    required this.isPhone,
    required this.sourceLabel,
    required this.actionSpecs,
    required this.topBarTrailingSlot,
    this.showBackButton = false,
    this.onBack,
    this.headerConfig,
    this.onOpenCustomize,
  });

  final QuickReviewController controller;
  final QuickReviewBatchSnapshot? activeBatch;
  final bool hasAccount;
  final bool isPhone;
  final String? sourceLabel;
  final Widget? topBarTrailingSlot;
  final bool showBackButton;
  final VoidCallback? onBack;
  final PtiloTopBarZoneConfig? headerConfig;
  final List<PtiloHeaderActionSpec> actionSpecs;
  final VoidCallback? onOpenCustomize;

  // Custom layouts disable automatic overflow in the shared button group.
  // Keep the user's order and visibility, including the pre-undo layouts.
  List<PtiloHeaderItemRule> _fittedRules(int limit) {
    final config = headerConfig;
    if (config == null || config.pageActions.isEmpty) return const [];
    final rules = config.normalizedRules(
      configured: [
        if (!config.pageActions.any((rule) => rule.id == 'reviewUndo'))
          const PtiloHeaderItemRule(
            id: 'reviewUndo',
            placement: PtiloHeaderItemPlacement.visible,
          ),
        ...config.pageActions,
      ],
      available: [
        for (final spec in actionSpecs)
          (id: spec.id, defaultPlacement: spec.defaultPlacement),
      ],
    );
    var visible = 0;
    return [
      for (final rule in rules)
        if (rule.placement == PtiloHeaderItemPlacement.visible &&
            ++visible > limit)
          rule.copyWith(placement: PtiloHeaderItemPlacement.overflow)
        else
          rule,
    ];
  }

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
    final header = Padding(
      key: const ValueKey('quick_review_header'),
      padding: const EdgeInsets.only(top: 6, bottom: 8),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          LayoutBuilder(
            builder: (context, constraints) {
              // Reserve space for the badge, title, count and overflow button.
              final reserved =
                  (activeBatch == null ? 174 : 216) +
                  (controller.busy ? 26 : 0) +
                  (topBarTrailingSlot != null ? 54 : 0);
              final maxActions = ((constraints.maxWidth - reserved) / 50)
                  .floor()
                  .clamp(1, actionSpecs.length);
              return Row(
                children: [
                  if (showBackButton && onBack != null)
                    IconButton.filledTonal(
                      key: const ValueKey('ptilo_top_bar_back_button'),
                      visualDensity: VisualDensity.compact,
                      constraints: const BoxConstraints.tightFor(
                        width: 36,
                        height: 36,
                      ),
                      padding: EdgeInsets.zero,
                      onPressed: onBack,
                      icon: const GlyphIcon(AppGlyphs.arrowBack, size: 18),
                      tooltip: t.ptilo.back,
                    )
                  else
                    PtiloPageBadge(
                      PtiloTopBarPageIds.quickReview,
                      size: isPhone ? 36 : 38,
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
                              child: PtiloWorkspaceTitleAnchor(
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
                                            ?.copyWith(
                                              fontWeight: FontWeight.w900,
                                            ),
                                  ),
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
                        child: FittedBox(
                          child: M3EProgressIndicator.circular(),
                        ),
                      ),
                    ),
                  PtiloCustomizableActionGroup(
                    specs: actionSpecs,
                    rules: _fittedRules(maxActions),
                    onOpenCustomize: onOpenCustomize,
                    size: ConnectedButtonSize.l,
                    height: 48,
                    maxVisibleItems: maxActions,
                  ),
                  if (topBarTrailingSlot != null) ...[
                    const SizedBox(width: 6),
                    topBarTrailingSlot!,
                  ],
                ],
              );
            },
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
    if (onOpenCustomize == null) return header;
    return GestureDetector(
      behavior: HitTestBehavior.translucent,
      onLongPress: onOpenCustomize,
      onSecondaryTap: onOpenCustomize,
      child: header,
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
    final filterLabel = controller.preferences.filterRead
        ? (controller.preferences.includePartialImages
              ? '过滤已读 · 保留未看完图组'
              : '过滤已读')
        : '包含已读';

    return SingleChildScrollView(
      padding: EdgeInsets.fromLTRB(0, compact ? 8 : 20, 0, 96),
      child: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 680),
          child: Material(
            color: scheme.surfaceContainerLow,
            shape: RoundedSuperellipseBorder(
              borderRadius: BorderRadius.circular(VenireShapes.extraLarge),
              side: BorderSide(
                color: scheme.outlineVariant.withValues(alpha: 0.45),
              ),
            ),
            clipBehavior: Clip.antiAlias,
            child: Stack(
              children: [
                Positioned(
                  right: -36,
                  top: -36,
                  child: IgnorePointer(
                    child: Container(
                      width: 156,
                      height: 156,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: scheme.primaryContainer.withValues(alpha: 0.36),
                      ),
                    ),
                  ),
                ),
                Positioned(
                  right: 48,
                  top: 32,
                  child: IgnorePointer(
                    child: Container(
                      width: 68,
                      height: 68,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: scheme.tertiaryContainer.withValues(alpha: 0.32),
                      ),
                    ),
                  ),
                ),
                Padding(
                  padding: EdgeInsets.all(compact ? 20 : 28),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Container(
                            width: 48,
                            height: 48,
                            decoration: ShapeDecoration(
                              color: scheme.primaryContainer,
                              shape: RoundedSuperellipseBorder(
                                borderRadius: BorderRadius.circular(16),
                              ),
                            ),
                            alignment: Alignment.center,
                            child: GlyphIcon(
                              AppGlyphs.layers,
                              size: 24,
                              color: scheme.onPrimaryContainer,
                            ),
                          ),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 10,
                                    vertical: 3,
                                  ),
                                  decoration: BoxDecoration(
                                    color: scheme.secondaryContainer,
                                    borderRadius: BorderRadius.circular(999),
                                  ),
                                  child: Text(
                                    sourceLabel ?? source.label,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: textTheme.labelSmall?.copyWith(
                                      color: scheme.onSecondaryContainer,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ),
                                const SizedBox(height: 4),
                                Text(
                                  t.ptilo.start_a_quick_review_batch,
                                  style:
                                      (compact
                                              ? textTheme.titleLarge
                                              : textTheme.headlineSmall)
                                          ?.copyWith(
                                            fontWeight: FontWeight.w900,
                                            letterSpacing: -0.2,
                                          ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 16),
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          _StartMetricPill(
                            icon: Icons.collections_rounded,
                            label: '类型',
                            value: controller.preferences.media.label,
                            onTap: enabled ? onSettings : null,
                          ),
                          _StartMetricPill(
                            icon: Icons.layers_rounded,
                            label: '批次',
                            value: limitLabel,
                            onTap: enabled ? onSettings : null,
                          ),
                          _StartMetricPill(
                            icon: Icons.done_all_rounded,
                            label: '已读',
                            value: filterLabel,
                            onTap: enabled ? onSettings : null,
                          ),
                        ],
                      ),
                      const SizedBox(height: 14),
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
                          height: 1.45,
                        ),
                      ),
                      if (controller.error != null) ...[
                        const SizedBox(height: 14),
                        Container(
                          width: double.infinity,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 14,
                            vertical: 10,
                          ),
                          decoration: ShapeDecoration(
                            color: scheme.errorContainer,
                            shape: RoundedSuperellipseBorder(
                              borderRadius: BorderRadius.circular(
                                VenireShapes.medium,
                              ),
                            ),
                          ),
                          child: Row(
                            children: [
                              GlyphIcon(
                                AppGlyphs.info,
                                size: 18,
                                color: scheme.onErrorContainer,
                              ),
                              const SizedBox(width: 8),
                              Expanded(
                                child: Text(
                                  controller.error!,
                                  style: textTheme.bodySmall?.copyWith(
                                    color: scheme.onErrorContainer,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                      const SizedBox(height: 20),
                      if (enabled)
                        Wrap(
                          spacing: 10,
                          runSpacing: 10,
                          crossAxisAlignment: WrapCrossAlignment.center,
                          children: [
                            FilledButton.icon(
                              onPressed: onStart,
                              style: FilledButton.styleFrom(
                                minimumSize: const Size(0, 48),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 22,
                                ),
                                shape: const StadiumBorder(),
                              ),
                              icon: VenireAutoGlyphIcon.fromIconData(
                                controller.error == null
                                    ? Icons.play_arrow_rounded
                                    : Icons.refresh_rounded,
                                size: 20,
                              ),
                              label: Text(
                                controller.error == null
                                    ? t.ptilo.start_review
                                    : t.ptilo.retry,
                                style: const TextStyle(
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                            ),
                            FilledButton.tonalIcon(
                              onPressed: onSettings,
                              style: FilledButton.styleFrom(
                                minimumSize: const Size(0, 48),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 18,
                                ),
                                shape: const StadiumBorder(),
                              ),
                              icon: const GlyphIcon(
                                AppGlyphs.sliders,
                                size: 18,
                              ),
                              label: Text(t.ptilo.review_settings),
                            ),
                            if (controller.canGoPreviousBatch)
                              OutlinedButton.icon(
                                onPressed: onPreviousBatch,
                                style: OutlinedButton.styleFrom(
                                  minimumSize: const Size(0, 48),
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 16,
                                  ),
                                  shape: const StadiumBorder(),
                                ),
                                icon: const GlyphIcon(
                                  AppGlyphs.history,
                                  size: 18,
                                ),
                                label: Text(t.ptilo.back_to_previous_batch),
                              ),
                          ],
                        ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _StartMetricPill extends StatelessWidget {
  const _StartMetricPill({
    required this.icon,
    required this.label,
    required this.value,
    this.onTap,
  });

  final IconData icon;
  final String label;
  final String value;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      color: scheme.surfaceContainer,
      shape: RoundedSuperellipseBorder(
        borderRadius: BorderRadius.circular(VenireShapes.large),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              VenireAutoGlyphIcon.fromIconData(
                icon,
                size: 15,
                color: scheme.primary,
              ),
              const SizedBox(width: 6),
              Text(
                '$label · ',
                style: textTheme.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontWeight: FontWeight.w600,
                ),
              ),
              Text(
                value,
                style: textTheme.labelMedium?.copyWith(
                  color: scheme.onSurface,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
