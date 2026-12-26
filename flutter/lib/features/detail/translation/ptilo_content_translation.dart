part of 'ptilo_detail_translation_scope.dart';

/// Edits the same preference record used by details.
class PtiloContentTranslationSettings {
  PtiloContentTranslationSettings(this.store)
    : _preferences = _TranslationPreferences.read(store);

  final PtiloSettingsStore store;
  final _TranslationPreferences _preferences;

  List<PtiloTagTranslationOriginKind> order(PtiloTranslationContext kind) =>
      List.unmodifiable(_preferences.order(kind));

  bool get automatic => _preferences.autoTranslate;
  PtiloTranslationDisplay get display => _preferences.mode(
    store.stringValue('novelReader.translateDisplayStyle', 'REPLACE') ==
        'BILINGUAL',
  );
  String get target =>
      store.stringValue('novelReader.translateTargetLang', 'zh-CN');
  String preview(
    PtiloTranslationContext kind,
    String original, {
    String? dictionary,
    String? official,
    String? engine,
  }) {
    final result = _lookup(
      _preferences.order(kind),
      original,
      dictionary: dictionary,
      official: official,
      engine: engine,
    );
    return effectiveDisplay.format(original, result.text);
  }

  String engineLabel(BuildContext context) =>
      _preferences.engine.label(_strings(context));
  PtiloTranslationDisplay get effectiveDisplay =>
      automatic ? display : PtiloTranslationDisplay.originalOnly;
  String label(BuildContext context) =>
      effectiveDisplay.label(_strings(context));
  String title(BuildContext context) => _strings(context).settings;
  String displayTitle(BuildContext context) => _strings(context).displayMode;

  Future<void> open(
    BuildContext context, {
    PtiloTranslationContext kind = PtiloTranslationContext.tag,
  }) async {
    final next = await showVenireOverlay<_TranslationPreferences>(
      context: context,
      builder: (_) => _TranslationSettingsDialog(
        initial: _preferences.copyWith(display: display),
        initialKind: kind,
        strings: _strings(context),
        client: store.client,
        settingsStore: store,
      ),
    );
    if (next != null && context.mounted) await _save(context, next);
  }

  Future<void> select(BuildContext context, PtiloTranslationDisplay mode) =>
      _save(
        context,
        _preferences.copyWith(
          display: mode,
          automatic: mode != PtiloTranslationDisplay.originalOnly,
        ),
      );

  Future<void> _save(BuildContext context, _TranslationPreferences next) async {
    if (!await next.save(store) && context.mounted) {
      VenireToast.show(
        context,
        _strings(context).saveFailed,
        tone: VenireTone.error,
      );
    }
  }
}

/// Opt any content into the global translation plan. Keep interaction keys,
/// text selection sources and drag payloads independent of the displayed label.
class PtiloTranslatedText extends StatelessWidget {
  const PtiloTranslatedText(
    this.original, {
    super.key,
    this.enabled = true,
    this.knownTranslation,
    this.kind = PtiloTranslationContext.body,
    this.siteId = 'pixiv',
    this.source = 'ja',
    this.separator = '\n',
    this.prefix = '',
    this.builder,
    this.style,
    this.maxLines,
    this.overflow,
  });

  final bool enabled;
  final String original, source, separator, prefix;
  final String? knownTranslation;
  final PtiloTranslationContext kind;
  final String siteId;
  final Widget Function(String label)? builder;
  final TextStyle? style;
  final int? maxLines;
  final TextOverflow? overflow;

  Widget _render([
    PtiloTranslationDisplay mode = PtiloTranslationDisplay.originalOnly,
    String? translated,
  ]) {
    final value = mode.format(original, translated, separator: separator);
    if (builder != null) return builder!('$prefix$value');
    Widget line(String label) =>
        Text(label, style: style, maxLines: maxLines, overflow: overflow);
    // Give each language its own line budget without splitting multiline originals.
    if (maxLines != null &&
        separator == '\n' &&
        mode.bilingual &&
        value != original) {
      final text = translated!.trim();
      final above = mode == PtiloTranslationDisplay.translatedAbove;
      return Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          line('$prefix${above ? text : original}'),
          line(above ? original : text),
        ],
      );
    }
    return line('$prefix$value');
  }

  @override
  Widget build(BuildContext context) {
    if (!enabled) return _render();
    final store = PtiloCardSettingsScope.translationStoreOf(context);
    if (store == null || original.trim().isEmpty) return _render();
    final settings = PtiloContentTranslationSettings(store);
    if (!settings.automatic || !TickerMode.of(context)) return _render();
    final preferences = settings._preferences.forKind(kind);
    final plan = preferences.planKey(preferences.primary);
    final work = (#ptiloContent, source, settings.target);
    final known = knownTranslation?.trim();
    final official = known == null || known.isEmpty || known == original.trim()
        ? null
        : known;
    Widget render(String? translated) => _render(settings.display, translated);
    final order = preferences.order(kind);
    if (order.isEmpty) return _render();
    return _ContentField(
      key: ValueKey((
        store,
        work,
        plan,
        original,
        siteId,
        kind,
        order.join(),
        official,
      )),
      settings: settings,
      work: work,
      plan: plan,
      original: original,
      siteId: siteId,
      kind: kind,
      official: official,
      render: render,
    );
  }
}

class _ContentField extends StatefulWidget {
  const _ContentField({
    required super.key,
    required this.settings,
    required this.work,
    required this.plan,
    required this.original,
    required this.siteId,
    required this.kind,
    required this.official,
    required this.render,
  });

  final PtiloContentTranslationSettings settings;
  final _Work work;
  final String plan, original;
  final String? official;
  final String siteId;
  final PtiloTranslationContext kind;
  final Widget Function(String?) render;

  @override
  State<_ContentField> createState() => _ContentFieldState();
}

class _ContentFieldState extends State<_ContentField> {
  String? dictionary, engine;
  bool dictionaryPending = true, enginePending = true;

  _Lookup get result => _lookup(
    widget.settings._preferences.order(widget.kind),
    widget.original,
    official: widget.official,
    dictionary: dictionary,
    engine: engine,
    enginePending: enginePending,
    dictionaryPending: dictionaryPending,
  );
  late final _TranslationSession session;

  @override
  void initState() {
    super.initState();
    final client = widget.settings.store.client;
    session = _sessions[client] ??= _TranslationSession();
    engine = session.texts.peek((
      widget.work,
      widget.plan,
      widget.original,
    ))?.text;
    enginePending = engine == null;
    if (result.pending != null) session.batch.add(this);
  }

  @override
  void dispose() {
    session.batch.pending.remove(this);
    super.dispose();
  }

  void accept(_Source source, String? value) {
    if (!mounted) return;
    setState(() {
      if (source == _Source.dictionary) {
        dictionary = value;
        dictionaryPending = false;
      } else {
        engine = value;
        enginePending = false;
      }
    });
  }

  @override
  Widget build(BuildContext context) => widget.render(result.text);
}

/// Fold a frame's fields into bounded batches. Only one request group per
/// client runs at a time, so scrolling cannot multiply provider concurrency.
class _ContentBatch {
  final pending = <_ContentFieldState>{};
  bool _running = false;
  late final _store = FlutterVenireSecureStore();

  void add(_ContentFieldState field) {
    pending.add(field);
    if (_running) return;
    _running = true;
    WidgetsBinding.instance.addPostFrameCallback((_) => unawaited(_drain()));
  }

  Future<void> _drain() async {
    try {
      while (pending.isNotEmpty) {
        final first = pending.first.widget;
        final group = pending
            .where(
              (state) =>
                  state.widget.settings.store == first.settings.store &&
                  state.widget.work == first.work &&
                  state.widget.plan == first.plan,
            )
            .take(64)
            .toList();
        pending.removeAll(group);
        try {
          await _resolve(group, first);
        } catch (_) {
          // Passive cards retain the original. Detail actions can retry
          // interactively and surface the provider-specific error.
        }
      }
    } finally {
      _running = false;
    }
  }

  Future<void> _resolve(
    List<_ContentFieldState> fields,
    _ContentField first,
  ) async {
    final store = first.settings.store;
    final client = store.client;
    final preferences = first.settings._preferences.forKind(first.kind);
    // One offline and one engine pass suffice for each field. A second
    // dictionary pass handles orders that only consult it on engine failure.
    for (final source in const [
      _Source.dictionary,
      _Source.engine,
      _Source.dictionary,
    ]) {
      final current = PtiloContentTranslationSettings(store);
      if (!current.automatic || current.target != first.work.$3) return;
      final needed = fields.where((state) {
        if (!state.mounted || state.result.pending != source) return false;
        final kind = state.widget.kind;
        final active = current._preferences.forKind(kind);
        return active.planKey(active.primary) == first.plan &&
            active.order(kind).join() ==
                state.widget.settings._preferences.order(kind).join();
      }).toList();
      if (needed.isEmpty) continue;
      if (source == _Source.dictionary) {
        final groups = <String, List<_ContentFieldState>>{};
        for (final state in needed) {
          (groups[state.widget.siteId] ??= []).add(state);
        }
        for (final entry in groups.entries) {
          final scope = ptiloResolveSearchDictionaryScope(entry.key);
          final terms = entry.value
              .where((s) => s.mounted)
              .map((s) => s.widget.original)
              .toSet();
          await PtiloSearchDictionaryCache.syncTerms(
            client: client,
            siteNamespace: scope.siteNamespace,
            service: scope.service,
            terms: terms,
          );
          final snapshot = PtiloSearchDictionaryCache.resolveSnapshot(
            client: client,
            siteNamespace: scope.siteNamespace,
            service: scope.service,
            terms: terms,
          );
          for (final state in entry.value) {
            if (state.mounted)
              state.accept(
                source,
                snapshot.tagTranslations[state.widget.original],
              );
          }
        }
      } else {
        List<_TranslationEntry?>? translated;
        try {
          translated = await needed.first.session.resolve(
            client: client,
            texts: [for (final state in needed) state.widget.original],
            work: first.work,
            preferences: preferences,
            choice: preferences.primary,
            store: _store,
            credentials: {},
          );
        } catch (_) {
          // Continue through the remaining sources for this field.
        }
        for (var i = 0; i < needed.length; i++) {
          needed[i].accept(source, translated?[i]?.text);
        }
      }
    }
  }
}

Future<String?> _resolveSingleTranslation({
  required PtiloCoreClient client,
  required String original,
  PtiloSettingsStore? settingsStore,
  VenireSecureStore? secureStore,
  PtiloTranslationContext kind = PtiloTranslationContext.tag,
  String siteId = 'pixiv',
  String source = 'ja',
  String? officialTranslation,
}) async {
  final clean = kind == PtiloTranslationContext.tag
      ? ptiloSearchCleanTerm(original)
      : original.trim();
  if (clean.isEmpty) return null;

  final rawPrefs = settingsStore != null
      ? _TranslationPreferences.read(settingsStore)
      : const _TranslationPreferences();
  if (rawPrefs.originalOnly) return null;
  final preferences = rawPrefs.forKind(kind);
  final order = preferences.order(kind);
  if (order.isEmpty) return null;

  final target =
      settingsStore?.stringValue('novelReader.translateTargetLang', 'zh-CN') ??
      'zh-CN';
  final known = officialTranslation?.trim();
  final official = (known == null || known.isEmpty || known == clean)
      ? null
      : known;

  final session = _sessions[client] ??= _TranslationSession();
  final scope = ptiloResolveSearchDictionaryScope(siteId);
  final work = (#ptiloContent, source, target);
  final searchWork = (
    ('search', scope.siteNamespace, scope.service ?? ''),
    source,
    target,
  );
  final plan = preferences.planKey(preferences.primary);

  String? dictionary;
  var dictionaryPending = order.contains(_Source.dictionary);
  String? engine =
      session.texts.peek((work, plan, clean))?.text ??
      session.texts.peek((searchWork, plan, clean))?.text;
  var enginePending = engine == null && order.contains(_Source.engine);

  for (var pass = 0; pass < 3; pass++) {
    final hit = _lookup(
      order,
      clean,
      official: official,
      dictionary: dictionary,
      engine: engine,
      dictionaryPending: dictionaryPending,
      enginePending: enginePending,
    );
    if (hit.text != null) return hit.text;
    if (hit.pending == null) return null;
    if (hit.pending == _Source.dictionary) {
      await PtiloSearchDictionaryCache.syncTerms(
        client: client,
        siteNamespace: scope.siteNamespace,
        service: scope.service,
        terms: [clean],
      );
      final snapshot = PtiloSearchDictionaryCache.resolveSnapshot(
        client: client,
        siteNamespace: scope.siteNamespace,
        service: scope.service,
        terms: [clean],
      );
      dictionary = snapshot.tagTranslations[clean];
      dictionaryPending = false;
    } else if (hit.pending == _Source.engine) {
      try {
        final translated = await session.resolve(
          client: client,
          texts: [clean],
          work: work,
          preferences: preferences,
          choice: preferences.primary,
          store:
              secureStore ??
              (settingsStore == null ? null : FlutterVenireSecureStore()),
          credentials: {},
        );
        engine = translated.firstOrNull?.text;
      } catch (_) {
        engine = null;
      }
      enginePending = false;
    }
  }
  return null;
}
