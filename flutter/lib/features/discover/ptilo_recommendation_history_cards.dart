part of 'ptilo_recommendation_history_page.dart';

String _snapshotText(PtiloRecommendationSnapshot item, String key) =>
    item[key] as String? ?? '';

String _snapshotName(PtiloRecommendationSnapshot item) {
  final author = _snapshotText(item, 'authorName');
  return author.isEmpty ? _snapshotText(item, 'title') : author;
}

String _historyType(
  BuildContext context,
  PtiloRecommendationType type,
) => switch (type) {
  PtiloRecommendationType.illust =>
    context.t.ptilo.recommend_history_illust_type,
  PtiloRecommendationType.manga => context.t.ptilo.recommend_history_manga_type,
  PtiloRecommendationType.novel => context.t.ptilo.recommend_history_novel_type,
  PtiloRecommendationType.artist =>
    context.t.ptilo.recommend_history_artist_type,
};

String _historyStatus(BuildContext context, PtiloRecommendationBatch batch) =>
    batch.complete
    ? context.t.ptilo.recommend_history_complete
    : context.t.ptilo.recommend_history_pages(count: batch.pageCount);

IconData _historyIcon(PtiloRecommendationType type) => switch (type) {
  PtiloRecommendationType.artist => Icons.person_outline,
  PtiloRecommendationType.novel => Icons.menu_book_outlined,
  _ => Icons.palette_outlined,
};

class _HistoryToolbar extends StatelessWidget {
  const _HistoryToolbar({
    required this.title,
    required this.count,
    required this.actions,
    this.back,
  });
  final String title;
  final String count;
  final List<Widget> actions;
  final VoidCallback? back;

  @override
  Widget build(BuildContext context) => VenireSurfaceCard(
    borderRadius: BorderRadius.circular(28),
    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
    child: LayoutBuilder(
      builder: (context, constraints) {
        final inline = constraints.maxWidth >= 900;
        final controls = Wrap(spacing: 4, runSpacing: 2, children: actions);
        final identity = Row(
          children: [
            if (back != null) ...[
              IconButton.filledTonal(
                onPressed: back,
                tooltip: MaterialLocalizations.of(context).backButtonTooltip,
                icon: const BackButtonIcon(),
              ),
              const SizedBox(width: 8),
            ],
            Flexible(
              child: Text(
                title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.titleMedium
                    ?.copyWith(fontWeight: FontWeight.w600),
              ),
            ),
            const SizedBox(width: 8),
            Flexible(child: _HistoryPill(label: count)),
          ],
        );
        return inline
            ? Row(
                children: [
                  Expanded(child: identity),
                  controls,
                ],
              )
            : Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [identity, if (actions.isNotEmpty) controls],
              );
      },
    ),
  );
}

class _HistoryTool extends StatelessWidget {
  const _HistoryTool({
    required this.icon,
    required this.label,
    required this.onPressed,
    this.destructive = false,
  });
  final IconData icon;
  final String label;
  final VoidCallback? onPressed;
  final bool destructive;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return IconButton.filledTonal(
      tooltip: label,
      onPressed: onPressed,
      style: destructive
          ? IconButton.styleFrom(
              backgroundColor: scheme.errorContainer,
              foregroundColor: scheme.onErrorContainer,
            )
          : null,
      icon: VenireAutoGlyphIcon.fromIconData(icon, size: 18),
    );
  }
}

class _HistoryPill extends StatelessWidget {
  const _HistoryPill({
    required this.label,
    this.icon,
    this.background,
    this.foreground,
  });
  final String label;
  final IconData? icon;
  final Color? background;
  final Color? foreground;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final tint = foreground ?? theme.colorScheme.onSecondaryContainer;
    return Chip(
      avatar: icon == null ? null : VenireAutoGlyphIcon.fromIconData(icon, size: 14, color: tint),
      label: Text(label, maxLines: 1, overflow: TextOverflow.ellipsis),
      labelStyle: theme.textTheme.labelMedium?.copyWith(color: tint),
      shape: const StadiumBorder(),
      side: BorderSide.none,
      materialTapTargetSize: MaterialTapTargetSize.shrinkWrap,
      visualDensity: VisualDensity.compact,
      backgroundColor: background ?? theme.colorScheme.secondaryContainer,
    );
  }
}

class _HistoryBatchCard extends StatelessWidget {
  const _HistoryBatchCard({
    required this.entry,
    required this.client,
    required this.phone,
    required this.onOpen,
  });
  final PtiloRecommendationEntry entry;
  final PtiloCoreClient client;
  final bool phone;
  final VoidCallback? onOpen;

  @override
  Widget build(BuildContext context) {
    final batch = entry.batch;
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final texts = context.t.ptilo;
    final (background, foreground, radius, count) = switch (batch.type) {
      PtiloRecommendationType.artist => (
        colors.secondaryContainer,
        colors.onSecondaryContainer,
        BorderRadius.circular(28),
        texts.recommend_history_artist_count(count: batch.count),
      ),
      PtiloRecommendationType.novel => (
        colors.tertiaryContainer,
        colors.onTertiaryContainer,
        const BorderRadius.horizontal(
          left: Radius.circular(12),
          right: Radius.circular(26),
        ),
        texts.recommend_history_novel_count(count: batch.count),
      ),
      _ => (
        colors.primaryContainer,
        colors.onPrimaryContainer,
        BorderRadius.circular(32),
        texts.recommend_history_count(count: batch.count),
      ),
    };
    final names = switch (batch.type) {
      PtiloRecommendationType.artist =>
        entry.preview
            .map(_snapshotName)
            .where((name) => name.isNotEmpty)
            .toSet()
            .take(3)
            .join(' · '),
      PtiloRecommendationType.novel =>
        entry.preview
            .map((item) => _snapshotText(item, 'title'))
            .where((name) => name.isNotEmpty)
            .toSet()
            .take(2)
            .join(' / '),
      _ => '',
    };
    final info = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            _HistoryPill(
              label: '${_historyType(context, batch.type)} · $count',
              icon: _historyIcon(batch.type),
              background: background,
              foreground: foreground,
            ),
            if (batch.source == 'shaft-first-page')
              _HistoryPill(
                label: texts.recommend_history_shaft_snapshot,
                background: colors.surfaceContainerHighest,
                foreground: colors.onSurfaceVariant,
              ),
            Text(
              _historyStatus(context, batch),
              style: theme.textTheme.labelSmall?.copyWith(
                color: batch.complete ? foreground : colors.onSurfaceVariant,
              ),
            ),
          ],
        ),
        const SizedBox(height: 6),
        Text(
          _utcLabel(batch.createdAt),
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: theme.textTheme.titleMedium?.copyWith(
            color: colors.onSurface,
            fontWeight: FontWeight.w600,
          ),
        ),
        if (names.isNotEmpty)
          Text(
            names,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: theme.textTheme.bodySmall?.copyWith(
              color: colors.onSurfaceVariant,
            ),
          ),
        const SizedBox(height: 6),
        Text(
          texts.recommend_history_short_id(
            id: batch.id.characters.take(8).toString(),
          ),
          style: theme.textTheme.labelSmall?.copyWith(
            color: colors.onSurfaceVariant.withValues(alpha: 0.8),
            fontFamily: 'monospace',
          ),
        ),
      ],
    );
    final preview = SizedBox(
      key: ValueKey('history-preview-${batch.type.name}'),
      width: phone ? double.infinity : 244,
      height: phone ? 92 : 94,
      child: _HistoryBatchPreview(entry: entry, client: client),
    );
    final arrowBackground = switch (batch.type) {
      PtiloRecommendationType.artist => colors.secondaryContainer.withValues(
        alpha: 0.7,
      ),
      PtiloRecommendationType.novel => colors.tertiaryContainer.withValues(
        alpha: 0.7,
      ),
      _ => colors.surfaceContainerHigh,
    };
    final arrowForeground = switch (batch.type) {
      PtiloRecommendationType.artist => colors.onSecondaryContainer,
      PtiloRecommendationType.novel => colors.onTertiaryContainer,
      _ => colors.onSurfaceVariant,
    };
    return VenireSurfaceCard(
      key: ValueKey('history-card-${batch.id}'),
      onTap: onOpen,
      borderRadius: radius,
      side: switch (batch.type) {
        PtiloRecommendationType.artist ||
        PtiloRecommendationType.novel => BorderSide(color: background),
        _ => BorderSide.none,
      },
      child: phone
          ? Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [preview, const SizedBox(height: 12), info],
            )
          : Row(
              children: [
                preview,
                const SizedBox(width: 16),
                Expanded(child: info),
                CircleAvatar(
                  radius: 17,
                  backgroundColor: arrowBackground,
                  child: Text(
                    '›',
                    style: theme.textTheme.titleMedium?.copyWith(
                      color: arrowForeground,
                    ),
                  ),
                ),
              ],
            ),
    );
  }
}

class _HistoryBatchPreview extends StatelessWidget {
  const _HistoryBatchPreview({required this.entry, required this.client});
  final PtiloRecommendationEntry entry;
  final PtiloCoreClient client;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    final type = entry.batch.type;
    final shown = entry.preview.take(4).toList(growable: false);
    final overflow = entry.batch.count - shown.length;
    if (shown.isEmpty) {
      return VenireSurfaceCard(
        variant: VenireSurfaceVariant.filled,
        padding: EdgeInsets.zero,
        child: Center(
          child: VenireAutoGlyphIcon.fromIconData(_historyIcon(type), color: colors.onSurfaceVariant),
        ),
      );
    }
    Widget tile(
      PtiloRecommendationSnapshot item,
      BorderRadius radius, {
      bool last = false,
    }) => ClipRRect(
      borderRadius: radius,
      child: Stack(
        fit: StackFit.expand,
        children: [
          _HistoryImage(client: client, item: item),
          if (last && overflow > 0)
            ColoredBox(
              color: Colors.black54,
              child: Center(
                child: Text(
                  '+$overflow',
                  style: const TextStyle(
                    color: Colors.white,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ),
        ],
      ),
    );
    if (type == PtiloRecommendationType.artist) {
      final count = shown.length + (overflow > 0 ? 1 : 0);
      return VenireSurfaceCard(
        variant: VenireSurfaceVariant.filled,
        padding: const EdgeInsets.symmetric(horizontal: 6),
        borderRadius: BorderRadius.circular(22),
        child: LayoutBuilder(
          builder: (context, constraints) {
            final size = (constraints.maxWidth / (1 + (count - 1) * .78))
                .clamp(0.0, 54.0)
                .toDouble();
            final width = size * (1 + (count - 1) * .78);
            return Center(
              child: SizedBox(
                height: size,
                width: width,
                child: Stack(
                  children: [
                    if (overflow > 0)
                      PositionedDirectional(
                        end: 0,
                        width: size,
                        height: size,
                        child: CircleAvatar(
                          backgroundColor: colors.secondary,
                          foregroundColor: colors.onSecondary,
                          child: Text(
                            '+$overflow',
                            maxLines: 1,
                            style: Theme.of(context).textTheme.labelMedium,
                          ),
                        ),
                      ),
                    for (var i = shown.length - 1; i >= 0; i--)
                      PositionedDirectional(
                        start: i * size * .78,
                        width: size,
                        height: size,
                        child: CircleAvatar(
                          backgroundColor: colors.surfaceContainerLow,
                          child: Padding(
                            padding: const EdgeInsets.all(2),
                            child: tile(shown[i], BorderRadius.circular(size)),
                          ),
                        ),
                      ),
                  ],
                ),
              ),
            );
          },
        ),
      );
    }
    if (type == PtiloRecommendationType.novel) {
      final first = shown.first;
      return VenireSurfaceCard(
        variant: VenireSurfaceVariant.filled,
        padding: const EdgeInsets.all(8),
        child: Row(
          children: [
            SizedBox(width: 48, child: tile(first, BorderRadius.circular(8))),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _snapshotText(first, 'title'),
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                  Text(
                    _snapshotText(first, 'authorName'),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelSmall,
                  ),
                  if (entry.batch.count > 1)
                    Text(
                      context.t.ptilo.recommend_history_other_novels(
                        count: entry.batch.count - 1,
                      ),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.labelSmall,
                    ),
                ],
              ),
            ),
          ],
        ),
      );
    }
    const small = Radius.circular(6);
    const large = Radius.circular(18);
    return Row(
      children: [
        Expanded(
          flex: 135,
          child: tile(
            shown.first,
            shown.length == 1
                ? const BorderRadius.all(large)
                : const BorderRadius.horizontal(left: large, right: small),
            last: shown.length == 1,
          ),
        ),
        if (shown.length > 1) ...[
          const SizedBox(width: 4),
          Expanded(
            flex: 100,
            child: Column(
              children: [
                Expanded(
                  child: tile(
                    shown[1],
                    const BorderRadius.only(
                      topLeft: small,
                      topRight: large,
                      bottomLeft: small,
                      bottomRight: small,
                    ),
                    last: shown.length == 2,
                  ),
                ),
                if (shown.length > 2) ...[
                  const SizedBox(height: 4),
                  Expanded(
                    child: Row(
                      children: [
                        Expanded(
                          child: tile(
                            shown[2],
                            const BorderRadius.all(small),
                            last: shown.length == 3,
                          ),
                        ),
                        if (shown.length > 3) ...[
                          const SizedBox(width: 4),
                          Expanded(
                            child: tile(
                              shown[3],
                              const BorderRadius.only(
                                topLeft: small,
                                topRight: small,
                                bottomLeft: small,
                                bottomRight: large,
                              ),
                              last: true,
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                ],
              ],
            ),
          ),
        ],
      ],
    );
  }
}

class _HistoryLocator extends StatefulWidget {
  const _HistoryLocator({required this.initial});
  final String initial;
  @override
  State<_HistoryLocator> createState() => _HistoryLocatorState();
}

class _HistoryLocatorState extends State<_HistoryLocator> {
  late String _value = widget.initial;
  void _submit() {
    if (_value.trim().isNotEmpty) Navigator.pop(context, _value.trim());
  }

  @override
  Widget build(BuildContext context) {
    final texts = context.t.ptilo;
    return VenireDialogShell(
      icon: Icons.search_rounded,
      title: texts.recommend_history_locate,
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: Text(texts.cancel),
        ),
        FilledButton.tonal(
          onPressed: _value.trim().isEmpty ? null : _submit,
          child: Text(texts.recommend_history_locate_submit),
        ),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(texts.recommend_history_locate_scope),
          const SizedBox(height: 12),
          TextFormField(
            initialValue: _value,
            autofocus: true,
            textInputAction: TextInputAction.search,
            decoration: InputDecoration(
              border: const OutlineInputBorder(),
              labelText: texts.recommend_history_locate_hint,
            ),
            onChanged: (text) => setState(() => _value = text),
            onFieldSubmitted: (_) => _submit(),
          ),
          const SizedBox(height: 12),
          Text(
            texts.recommend_history_locate_examples,
            style: Theme.of(context).textTheme.bodySmall,
          ),
        ],
      ),
    );
  }
}

class _HistoryRetention extends StatefulWidget {
  const _HistoryRetention({required this.count, required this.age});
  final int count;
  final int age;
  @override
  State<_HistoryRetention> createState() => _HistoryRetentionState();
}

class _HistoryRetentionState extends State<_HistoryRetention> {
  late int _count = widget.count;
  late int _age = widget.age;

  @override
  Widget build(BuildContext context) {
    final texts = context.t.ptilo;
    Iterable<int> options(List<int> values, int current) => {
      ...values,
      current,
    };
    return VenireDialogShell(
      icon: Icons.auto_delete_outlined,
      title: texts.recommend_history_retention,
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: Text(texts.cancel),
        ),
        FilledButton(
          onPressed: () => Navigator.pop(context, (_count, _age)),
          child: Text(texts.recommend_history_save_prune),
        ),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(texts.recommend_history_retention_hint),
          const SizedBox(height: 12),
          Text(texts.recommend_history_retention_count(count: _count)),
          const SizedBox(height: 6),
          Wrap(
            spacing: 8,
            runSpacing: 6,
            children: [
              for (final value in options([20, 100, 500], widget.count))
                VenireAnimatedPill(
                  label: '$value',
                  selected: value == _count,
                  onTap: () => setState(() => _count = value),
                ),
            ],
          ),
          const SizedBox(height: 12),
          Text(
            _age == 0
                ? texts.recommend_history_unlimited
                : texts.recommend_history_retention_age(days: _age),
          ),
          const SizedBox(height: 6),
          Wrap(
            spacing: 8,
            runSpacing: 6,
            children: [
              for (final value in options([7, 30, 90, 0], widget.age))
                VenireAnimatedPill(
                  label: value == 0
                      ? texts.recommend_history_unlimited
                      : texts.recommend_history_days(days: value),
                  selected: value == _age,
                  onTap: () => setState(() => _age = value),
                ),
            ],
          ),
        ],
      ),
    );
  }
}
