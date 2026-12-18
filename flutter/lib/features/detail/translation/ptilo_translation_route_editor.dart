part of 'ptilo_detail_translation_scope.dart';

/// Each stage row opens the shared editor on the corresponding field.
class PtiloTranslationPriorityList extends StatelessWidget {
  const PtiloTranslationPriorityList({super.key, required this.settings});
  final PtiloContentTranslationSettings settings;

  @override
  Widget build(BuildContext context) {
    final t = _strings(context);
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (final kind in PtiloTranslationContext.values)
          InkWell(
            key: ValueKey('ptilo_priority_${kind.name}'),
            borderRadius: BorderRadius.circular(12),
            onTap: () => unawaited(settings.open(context, kind: kind)),
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 6, horizontal: 4),
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(kind.label(t), style: theme.textTheme.labelLarge),
                        Text(
                          settings.order(kind).isEmpty
                              ? t.originalOnly
                              : settings
                                    .order(kind)
                                    .map(
                                      (source) => source == _Source.engine
                                          ? settings
                                                    ._preferences
                                                    .preferredEngines[kind]
                                                    ?.label(t) ??
                                                source.label(t)
                                          : source.label(t),
                                    )
                                    .join(' → '),
                          style: theme.textTheme.bodySmall?.copyWith(
                            color: theme.colorScheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  Tooltip(
                    message: t.routeEdit,
                    child: const GlyphIcon(AppGlyphs.chevronForward, size: 18),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}

class _RouteEditor extends StatefulWidget {
  const _RouteEditor({
    required this.draft,
    required this.initialKind,
    required this.onChanged,
  });
  final _TranslationPreferences draft;
  final PtiloTranslationContext initialKind;
  final ValueChanged<_TranslationPreferences> onChanged;

  @override
  State<_RouteEditor> createState() => _RouteEditorState();
}

class _RouteEditorState extends State<_RouteEditor> {
  late PtiloTranslationContext kind = widget.initialKind;

  void _update(List<_Source> next) => widget.onChanged(
    widget.draft.copyWith(routes: {...widget.draft.routes, kind: next}),
  );

  void _move(int from, int to) {
    final next = [...widget.draft.order(kind)];
    next.insert(to, next.removeAt(from));
    _update(next);
  }

  @override
  Widget build(BuildContext context) {
    final t = _strings(context);
    final theme = Theme.of(context);
    final order = widget.draft.order(kind);
    final effective = widget.draft.forKind(kind);
    final engines = {effective.engine, ...effective.fallbacks};
    final preferred = widget.draft.preferredEngines[kind];
    void prefer(_Engine? value, {bool reset = false}) {
      final next = {...widget.draft.preferredEngines}..remove(kind);
      if (value != null) next[kind] = value;
      widget.onChanged(
        widget.draft.copyWith(
          preferredEngines: next,
          routes: reset ? {...widget.draft.routes, kind: kind.defaults} : null,
        ),
      );
    }

    Widget action(
      _Source source,
      String name,
      String hint,
      IconData icon,
      VoidCallback? callback,
    ) => M3EIconButton(
      key: ValueKey('ptilo_route_${source.name}_$name'),
      variant: M3EIconButtonVariant.standard,
      size: M3EIconButtonSize.xs,
      shape: M3EIconButtonShapeVariant.round,
      tooltip: hint,
      icon: VenireAutoGlyphIcon.fromIconData(icon, size: 16),
      onPressed: callback,
    );

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        VenireSheetSectionHeader(title: t.routeOrder),
        Text(
          t.routeHint,
          style: theme.textTheme.bodySmall?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final option in PtiloTranslationContext.values)
              PtiloExpressiveToggleChip(
                key: ValueKey('ptilo_context_${option.name}'),
                label: option.label(t),
                selected: option == kind,
                onTap: () => setState(() => kind = option),
              ),
          ],
        ),
        const SizedBox(height: 8),
        if (order.isEmpty)
          Text(t.originalOnly, style: theme.textTheme.bodyMedium)
        else
          M3EList(
            itemCount: order.length,
            outerRadius: 16,
            innerRadius: 4,
            itemBuilder: (context, i) {
              final source = order[i];
              return M3EListItem(
                leading: VenireTonalIconBadge(child: Text('${i + 1}')),
                headline: source.label(t),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    action(
                      source,
                      'up',
                      t.moveUp,
                      Icons.arrow_upward,
                      i == 0 ? null : () => _move(i, i - 1),
                    ),
                    action(
                      source,
                      'down',
                      t.moveDown,
                      Icons.arrow_downward,
                      i + 1 == order.length ? null : () => _move(i, i + 1),
                    ),
                    action(
                      source,
                      'remove',
                      t.remove,
                      Icons.close,
                      () => _update([...order]..removeAt(i)),
                    ),
                  ],
                ),
              );
            },
          ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 4,
          children: [
            for (final source in _Source.values.where(
              (s) => !order.contains(s),
            ))
              M3EButton.tonal(
                key: ValueKey('ptilo_route_add_${source.name}'),
                size: M3EButtonSize.sm,
                onPressed: () => _update([...order, source]),
                child: Text('+ ${source.label(t)}'),
              ),
            M3EButton.text(
              key: const ValueKey('ptilo_route_reset'),
              size: M3EButtonSize.sm,
              onPressed: () => prefer(null, reset: true),
              child: Text(t.routeReset),
            ),
          ],
        ),
        if (order.contains(_Source.engine)) ...[
          const SizedBox(height: 6),
          InputDecorator(
            decoration: InputDecoration(
              labelText: t.preferredEngine,
              filled: true,
            ),
            child: VenireMoreMenuButton(
              key: const ValueKey('ptilo_route_engine_choice'),
              itemsBuilder: (_) => [
                VenireMoreMenuItem(
                  label: t.followGlobal,
                  checked: preferred == null,
                  onPressed: () => prefer(null),
                ),
                for (final engine in _Engine.available)
                  VenireMoreMenuItem(
                    label: engine.label(t),
                    checked: engine == preferred,
                    onPressed: () => prefer(engine),
                  ),
              ],
              child: Text(
                preferred?.label(t) ?? t.followGlobal,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
            ),
          ),
          const SizedBox(height: 6),
          Text(t.preferredEngineHint, style: theme.textTheme.bodySmall),
          Text(
            '${t.routeEngine} · ${engines.map((e) => e.label(t)).join(' → ')}',
            style: theme.textTheme.bodySmall?.copyWith(
              color: theme.colorScheme.primary,
            ),
          ),
        ],
      ],
    );
  }
}
