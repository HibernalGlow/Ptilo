part of 'ptilo_detail_translation_scope.dart';

class _TranslationSettingsDialog extends StatefulWidget {
  const _TranslationSettingsDialog({
    required this.initial,
    required this.strings,
  });

  final _TranslationPreferences initial;
  final Translations$ptilo$zh_CN strings;

  @override
  State<_TranslationSettingsDialog> createState() =>
      _TranslationSettingsDialogState();
}

class _TranslationSettingsDialogState
    extends State<_TranslationSettingsDialog> {
  late _TranslationPreferences _draft = widget.initial;
  Translations$ptilo$zh_CN get t => widget.strings;

  List<_Engine> get _fallbacks => [
    for (final engine in _draft.fallbacks)
      if (engine != _draft.engine) engine,
  ];

  Iterable<_Engine> get _parallelOptions sync* {
    if (_draft.engine == _Engine.apple) return;
    for (final engine in _fallbacks) {
      if (engine == _Engine.apple) return;
      yield engine;
    }
  }

  void _move(int from, int to) => setState(() {
    final next = _fallbacks;
    next.insert(to, next.removeAt(from));
    _draft = _draft.copyWith(fallbacks: next);
  });

  Widget _select<T extends Object>({
    Key? key,
    required String label,
    required T value,
    required Iterable<T> values,
    required String Function(T) display,
    required ValueChanged<T> onChanged,
  }) => InputDecorator(
    decoration: InputDecoration(labelText: label),
    child: DropdownButtonHideUnderline(
      child: DropdownButton<T>(
        key: key,
        value: value,
        isExpanded: true,
        isDense: true,
        items: [
          for (final option in values)
            DropdownMenuItem(
              value: option,
              child: Text(
                display(option),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
            ),
        ],
        onChanged: (value) {
          if (value != null) onChanged(value);
        },
      ),
    ),
  );

  @override
  Widget build(BuildContext context) {
    final fallbacks = _fallbacks;
    final available = {..._Engine.available, _draft.engine};
    final remaining = available.where(
      (engine) => engine != _draft.engine && !fallbacks.contains(engine),
    );
    final parallelOptions = _parallelOptions.toList();
    return VenireDialogShell(
      title: t.settings,
      icon: Icons.translate_rounded,
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(t.cancel),
        ),
        FilledButton(
          onPressed: () => Navigator.of(context).pop(
            _draft.copyWith(
              fallbacks: fallbacks,
              parallel: parallelOptions
                  .where(_draft.parallel.contains)
                  .toList(),
            ),
          ),
          child: Text(t.save),
        ),
      ],
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          VenireSwitchListTile(
            title: Text(t.automatic),
            subtitle: Text(t.automaticHint),
            contentPadding: EdgeInsets.zero,
            value: _draft.automatic,
            onChanged: (value) =>
                setState(() => _draft = _draft.copyWith(automatic: value)),
          ),
          const SizedBox(height: 8),
          _select(
            key: const ValueKey('ptilo_translation_default_engine'),
            label: t.defaultEngine,
            value: _draft.engine,
            values: available,
            display: (engine) => engine.label(t),
            onChanged: (engine) =>
                setState(() => _draft = _draft.copyWith(engine: engine)),
          ),
          const SizedBox(height: 12),
          _select(
            label: t.indexModel,
            value: _draft.model,
            values: IndexTranslationModel.values,
            display: (model) => model.id,
            onChanged: (model) =>
                setState(() => _draft = _draft.copyWith(model: model)),
          ),
          const SizedBox(height: 16),
          Text(t.fallbackOrder, style: Theme.of(context).textTheme.titleSmall),
          Text(t.fallbackHint, style: Theme.of(context).textTheme.bodySmall),
          for (var i = 0; i < fallbacks.length; i++)
            ListTile(
              contentPadding: EdgeInsets.zero,
              leading: Text('${i + 1}'),
              title: Text(fallbacks[i].label(t)),
              trailing: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  IconButton(
                    tooltip: t.moveUp,
                    icon: const VenireAutoGlyphIcon.fromIconData(
                      Icons.arrow_upward,
                    ),
                    onPressed: i == 0 ? null : () => _move(i, i - 1),
                  ),
                  IconButton(
                    tooltip: t.remove,
                    icon: const VenireAutoGlyphIcon.fromIconData(Icons.close),
                    onPressed: () => setState(() {
                      final removed = fallbacks.removeAt(i);
                      _draft = _draft.copyWith(
                        fallbacks: fallbacks,
                        parallel: _draft.parallel
                            .where((engine) => engine != removed)
                            .toList(),
                      );
                    }),
                  ),
                ],
              ),
            ),
          if (remaining.isNotEmpty)
            DropdownButton<_Engine>(
              key: const ValueKey('ptilo_translation_add_fallback'),
              isExpanded: true,
              hint: Text(t.addFallback),
              items: [
                for (final engine in remaining)
                  DropdownMenuItem(value: engine, child: Text(engine.label(t))),
              ],
              onChanged: (engine) {
                if (engine != null)
                  setState(
                    () => _draft = _draft.copyWith(
                      fallbacks: [...fallbacks, engine],
                    ),
                  );
              },
            ),
          const SizedBox(height: 12),
          _select(
            label: t.concurrency,
            value: _draft.concurrency,
            values: _TranslationPreferences.concurrencyOptions,
            display: (value) => value == 1 ? t.serial : '$value',
            onChanged: (value) =>
                setState(() => _draft = _draft.copyWith(concurrency: value)),
          ),
          const SizedBox(height: 12),
          _select(
            label: t.segmentLength,
            value: _draft.segmentChars,
            values: _TranslationPreferences.segmentOptions,
            display: (value) =>
                value == 0 ? t.wholeFields : t.segmentChars(count: value),
            onChanged: (value) =>
                setState(() => _draft = _draft.copyWith(segmentChars: value)),
          ),
          const SizedBox(height: 16),
          Text(
            t.parallelEngines,
            style: Theme.of(context).textTheme.titleSmall,
          ),
          Text(t.parallelHint, style: Theme.of(context).textTheme.bodySmall),
          if (parallelOptions.isNotEmpty)
            VenireSettingsToggleList(
              toggles: [
                for (final engine in parallelOptions)
                  VenireSettingToggle(
                    title: engine.label(t),
                    value: _draft.parallel.contains(engine),
                    onChanged: _draft.concurrency == 1
                        ? null
                        : (enabled) => setState(() {
                            final engines = _draft.parallel.toSet();
                            if (enabled) {
                              engines.add(engine);
                            } else {
                              engines.remove(engine);
                            }
                            _draft = _draft.copyWith(
                              parallel: engines.toList(),
                            );
                          }),
                  ),
              ],
            ),
        ],
      ),
    );
  }
}
