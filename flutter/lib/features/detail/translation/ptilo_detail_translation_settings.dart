part of 'ptilo_detail_translation_scope.dart';

class _TranslationSettingsDialog extends StatefulWidget {
  const _TranslationSettingsDialog({
    required this.initial,
    this.initialKind = PtiloTranslationContext.tag,
    required this.strings,
    required this.client,
    this.settingsStore,
  });

  final _TranslationPreferences initial;
  final PtiloTranslationContext initialKind;
  final Translations$ptilo$zh_CN strings;
  final PtiloCoreClient client;
  final PtiloSettingsStore? settingsStore;

  @override
  State<_TranslationSettingsDialog> createState() =>
      _TranslationSettingsDialogState();
}

class _TranslationSettingsDialogState
    extends State<_TranslationSettingsDialog> {
  late _TranslationPreferences _draft = widget.initial;
  Translations$ptilo$zh_CN get t => widget.strings;

  late final PtiloSettingsStore _store =
      widget.settingsStore ??
      (PtiloSettingsStore(client: widget.client)..hydrate());
  bool _ownsStore = false;

  PtiloDictionaryStatus? _dictStatus;
  bool _dictLoading = true;

  @override
  void initState() {
    super.initState();
    _ownsStore = widget.settingsStore == null;
    _loadDictionaryStatus();
  }

  @override
  void dispose() {
    if (_ownsStore) _store.dispose();
    super.dispose();
  }

  Future<void> _loadDictionaryStatus() async {
    try {
      final status = await widget.client.dictionaryStatus();
      if (!mounted) return;
      setState(() {
        _dictStatus = status;
        _dictLoading = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => _dictLoading = false);
    }
  }

  Future<void> _openDictionaryManager() async {
    await showVenireOverlay<void>(
      context: context,
      builder: (ctx) => VenireDialogShell(
        title: app.t.ptilo.tag_dict_section_title,
        icon: Icons.translate_rounded,
        maxWidth: 720,
        scrollable: false,
        actions: [
          M3EButton.text(
            size: M3EButtonSize.sm,
            onPressed: () => Navigator.of(ctx).pop(),
            child: Text(app.t.ptilo.tag_dict_close),
          ),
        ],
        child: SizedBox(
          height: MediaQuery.sizeOf(ctx).height * 0.68,
          child: SingleChildScrollView(
            child: PtiloTagDictionarySettingsSection(
              client: widget.client,
              settingsStore: _store,
            ),
          ),
        ),
      ),
    );
    if (mounted) await _loadDictionaryStatus();
  }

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
    decoration: InputDecoration(
      labelText: label,
      filled: true,
      fillColor: Theme.of(context).colorScheme.surfaceContainerHigh,
      border: OutlineInputBorder(
        borderRadius: BorderRadius.circular(14),
        borderSide: BorderSide.none,
      ),
    ),
    child: VenireMoreMenuButton(
      key: key,
      child: Text(display(value), maxLines: 1, overflow: TextOverflow.ellipsis),
      itemsBuilder: (_) => [
        for (final option in values)
          VenireMoreMenuItem(
            label: display(option),
            checked: option == value,
            onPressed: () => onChanged(option),
          ),
      ],
    ),
  );

  String _dictionarySummary() {
    final status = _dictStatus;
    if (status == null || status.siteCount == 0) return t.tagDictionaryEmpty;
    final rows = status.sites.fold<int>(0, (sum, site) => sum + site.rowCount);
    return t.tagDictionaryStatus(sites: status.siteCount, rows: rows);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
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
        M3EButton.text(
          size: M3EButtonSize.sm,
          onPressed: () => Navigator.of(context).pop(),
          child: Text(t.cancel),
        ),
        M3EButton.filled(
          key: const ValueKey("ptilo_translation_save"),
          shape: M3EButtonShape.round,
          size: M3EButtonSize.sm,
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
          VenireSettingsToggleList(
            toggles: [
              VenireSettingToggle(
                title: t.automatic,
                description: t.automaticHint,
                leading: VenireTonalIconBadge(
                  active: _draft.autoTranslate,
                  child: GlyphIcon(
                    AppGlyphs.translate,
                    fill: _draft.autoTranslate ? 1.0 : 0.0,
                    size: 18,
                    color: VenireTonalIconBadge.foregroundColorOf(
                      context,
                      active: _draft.autoTranslate,
                    ),
                  ),
                ),
                value: _draft.autoTranslate,
                onChanged: (value) => setState(() {
                  _draft = _draft.copyWith(
                    automatic: value,
                    display: value && _draft.originalOnly
                        ? PtiloTranslationDisplay.translatedOnly
                        : null,
                  );
                }),
              ),
            ],
          ),
          const SizedBox(height: 18),
          _select<PtiloTranslationDisplay>(
            key: const ValueKey('ptilo_translation_display'),
            label: t.displayMode,
            value: _draft.mode(false),
            values: PtiloTranslationDisplay.values,
            display: (mode) => mode.label(t),
            onChanged: (mode) => setState(() {
              _draft = _draft.copyWith(
                display: mode,
                automatic: mode != PtiloTranslationDisplay.originalOnly,
              );
            }),
          ),
          const SizedBox(height: 16),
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
          _RouteEditor(
            draft: _draft,
            initialKind: widget.initialKind,
            onChanged: (next) => setState(() => _draft = next),
          ),
          const SizedBox(height: 16),
          VenireSheetSectionHeader(title: t.tagDictionaryTitle),
          const SizedBox(height: 4),
          Text(
            t.tagDictionaryHint,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const SizedBox(height: 8),
          Row(
            children: [
              Expanded(
                child: _dictLoading
                    ? const LinearProgressIndicator(minHeight: 2)
                    : Text(
                        _dictionarySummary(),
                        style: tt.bodySmall?.copyWith(
                          fontWeight: FontWeight.w600,
                        ),
                      ),
              ),
              const SizedBox(width: 8),
              M3EButton.tonal(
                key: const ValueKey('ptilo_translation_manage_dictionary'),
                size: M3EButtonSize.sm,
                onPressed: _openDictionaryManager,
                child: Text(t.tagDictionaryManage),
              ),
            ],
          ),
          const SizedBox(height: 14),
          _select(
            label: t.indexModel,
            value: _draft.model,
            values: IndexTranslationModel.values,
            display: (model) => model.id,
            onChanged: (model) =>
                setState(() => _draft = _draft.copyWith(model: model)),
          ),
          const SizedBox(height: 18),
          VenireSheetSectionHeader(title: t.fallbackOrder),
          const SizedBox(height: 4),
          Text(
            t.fallbackHint,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const SizedBox(height: 8),
          if (fallbacks.isNotEmpty)
            M3EList(
              itemCount: fallbacks.length,
              outerRadius: 16,
              innerRadius: 4,
              itemBuilder: (context, i) => M3EListItem(
                leading: VenireTonalIconBadge(
                  child: Text(
                    '${i + 1}',
                    style: tt.labelLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ),
                headline: fallbacks[i].label(t),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    M3EIconButton(
                      variant: M3EIconButtonVariant.tonal,
                      size: M3EIconButtonSize.xs,
                      shape: M3EIconButtonShapeVariant.round,
                      tooltip: t.moveUp,
                      icon: const VenireAutoGlyphIcon.fromIconData(
                        Icons.arrow_upward,
                        size: 15,
                      ),
                      onPressed: i == 0 ? null : () => _move(i, i - 1),
                    ),
                    const SizedBox(width: 4),
                    M3EIconButton(
                      variant: M3EIconButtonVariant.standard,
                      size: M3EIconButtonSize.xs,
                      shape: M3EIconButtonShapeVariant.round,
                      tooltip: t.remove,
                      icon: const GlyphIcon(AppGlyphs.close, size: 15),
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
            ),
          if (remaining.isNotEmpty) ...[
            const SizedBox(height: 8),
            Align(
              alignment: Alignment.centerLeft,
              child: VenireMoreMenuButton(
                key: const ValueKey('ptilo_translation_add_fallback'),
                child: IgnorePointer(
                  child: VenireSelectablePill(
                    selected: false,
                    icon: Icons.add_rounded,
                    label: t.addFallback,
                    onTap: () {},
                  ),
                ),
                itemsBuilder: (_) => [
                  for (final engine in remaining)
                    VenireMoreMenuItem(
                      label: engine.label(t),
                      onPressed: () => setState(
                        () => _draft = _draft.copyWith(
                          fallbacks: [...fallbacks, engine],
                        ),
                      ),
                    ),
                ],
              ),
            ),
          ],
          const SizedBox(height: 14),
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
          const SizedBox(height: 18),
          VenireSheetSectionHeader(title: t.parallelEngines),
          const SizedBox(height: 4),
          Text(
            t.parallelHint,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const SizedBox(height: 8),
          if (parallelOptions.isNotEmpty)
            VenireSettingsToggleList(
              toggles: [
                for (final engine in parallelOptions)
                  VenireSettingToggle(
                    title: engine.label(t),
                    leading: VenireTonalIconBadge(
                      active: _draft.parallel.contains(engine),
                      child: GlyphIcon(
                        AppGlyphs.bolt,
                        fill: _draft.parallel.contains(engine) ? 1.0 : 0.0,
                        size: 18,
                        color: VenireTonalIconBadge.foregroundColorOf(
                          context,
                          active: _draft.parallel.contains(engine),
                        ),
                      ),
                    ),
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
