part of 'ptilo_detail_translation_scope.dart';

enum PtiloTranslationContext {
  title,
  author,
  tag,
  body;

  List<PtiloTagTranslationOriginKind> get defaults => this == tag
      ? const [_Source.dictionary, _Source.official, _Source.engine]
      : const [_Source.engine, _Source.official];

  String label(Translations$ptilo$zh_CN t) => switch (this) {
    title => t.routeTitle,
    author => t.routeAuthor,
    tag => t.routeTag,
    body => t.routeBody,
  };
}

typedef _Source = PtiloTagTranslationOriginKind;
typedef _Routes = Map<PtiloTranslationContext, List<_Source>>;

_Routes _decodeRoutes(Object? value) {
  if (value is! Map) return const {};
  final routes = <PtiloTranslationContext, List<_Source>>{};
  for (final kind in PtiloTranslationContext.values) {
    final saved = value[kind.name];
    if (saved is! List) continue;
    final valid = saved
        .map((id) => _Source.values.where((s) => s.name == id).firstOrNull)
        .nonNulls
        .toSet()
        .toList();
    // An explicitly empty order turns translation off just for this field.
    if (valid.isNotEmpty || saved.isEmpty) routes[kind] = valid;
  }
  return routes;
}

extension _SourceLabel on _Source {
  String label(Translations$ptilo$zh_CN t) => switch (this) {
    _Source.dictionary => t.dictSourceOffline,
    _Source.official => t.tagOriginOfficial,
    _Source.engine => t.routeEngine,
  };
}

typedef _Lookup = ({_Source? source, String? text, _Source? pending});

/// Both passive cards and interactive details use this selection rule. Wait for
/// an earlier candidate before consulting a lower-priority service.
_Lookup _lookup(
  List<_Source> order,
  String original, {
  String? official,
  String? dictionary,
  String? engine,
  bool dictionaryPending = false,
  bool enginePending = false,
}) {
  for (final source in order) {
    if ((source == _Source.dictionary && dictionaryPending) ||
        (source == _Source.engine && enginePending)) {
      return (source: null, text: null, pending: source);
    }
    final text = switch (source) {
      _Source.dictionary => dictionary,
      _Source.official => official,
      _Source.engine => engine,
    }?.trim();
    if (text != null && text.isNotEmpty && text != original.trim()) {
      return (source: source, text: text, pending: null);
    }
  }
  return (source: null, text: null, pending: null);
}

typedef _EngineJob = (_Engine?, String);

extension _DetailRoutes on _PtiloDetailTranslationState {
  _EngineJob _job(PtiloTranslationContext kind, String text) =>
      (_override == null ? _preferences.preferredEngines[kind] : null, text);

  Iterable<(PtiloTranslationContext, String)> get _fields sync* {
    for (final text in widget.texts) {
      if (text.trim().isNotEmpty) yield (PtiloTranslationContext.body, text);
    }
    for (final entry in widget.fields.entries) {
      for (final text in entry.value) {
        if (text.trim().isNotEmpty) yield (entry.key, text);
      }
    }
    if (!widget.fields.containsKey(PtiloTranslationContext.tag)) {
      for (final text in widget.tagTranslations.keys) {
        yield (PtiloTranslationContext.tag, text);
      }
    }
  }

  _Lookup _resolveField(
    PtiloTranslationContext kind,
    String text, {
    String? known,
    bool requireEngine = false,
    bool display = false,
  }) {
    final job = _job(kind, text);
    final isTag = kind == PtiloTranslationContext.tag;
    final legacyDictionary =
        isTag &&
        widget.tagOrigins[text]?.kind == _Source.dictionary &&
        !widget.dictionaryTranslations.containsKey(text);
    final site = isTag && !legacyDictionary
        ? widget.tagTranslations[text]
        : null;
    return _lookup(
      _preferences.order(kind),
      text,
      official: known ?? site ?? widget.officialTranslations[(kind, text)],
      dictionary:
          widget.dictionaryTranslations[text] ??
          widget.dictionaryTranslations[text.trim()] ??
          (legacyDictionary ? widget.tagTranslations[text] : null),
      dictionaryPending: widget.dictionaryPending,
      engine: display && !_visible ? null : _translations[job],
      enginePending:
          requireEngine ||
          (display &&
              !_paused &&
              (_busy || _preferences.autoTranslate || _visible) &&
              !_translations.containsKey(job) &&
              (_busy || !_attempted.contains(job))),
    );
  }

  _Lookup _displayResult(
    PtiloTranslationContext kind,
    String text, [
    String? known,
  ]) {
    if (_paused && !_visible && _preferences.autoTranslate) {
      return (source: null, text: null, pending: null);
    }
    return _resolveField(kind, text, known: known, display: true);
  }

  List<_EngineJob> get _texts => {
    for (final (kind, text) in _fields)
      if (_resolveField(kind, text, requireEngine: true).pending ==
          _Source.engine)
        _job(kind, text),
  }.toList(growable: false);

  bool get _hasResult =>
      _fields.any((field) => _resolveField(field.$1, field.$2).text != null);

  bool get _hasFailure => _fields.any(
    (field) =>
        _attempted.contains(_job(field.$1, field.$2)) &&
        !_translations.containsKey(_job(field.$1, field.$2)) &&
        _resolveField(field.$1, field.$2, requireEngine: true).pending ==
            _Source.engine &&
        _resolveField(field.$1, field.$2).text == null,
  );
}
