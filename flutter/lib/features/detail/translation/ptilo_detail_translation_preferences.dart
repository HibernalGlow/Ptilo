part of 'ptilo_detail_translation_scope.dart';

const _preferencesKey = 'ptiloExtensions.detailTranslation';

enum _Engine {
  google('google'),
  indexTranslate('index_translate'),
  baidu('baidu'),
  microsoft('microsoft'),
  apple('apple'),
  local('local_model');

  const _Engine(this.wireId);
  final String wireId;

  String label(Translations$ptilo$zh_CN t) => switch (this) {
    google => t.google,
    indexTranslate => t.indexTranslate,
    baidu => t.baidu,
    microsoft => t.microsoft,
    apple => t.apple,
    local => t.local,
  };

  static Iterable<_Engine> get available => values.where(
    (engine) => engine != apple || AppleSystemTranslator.isHostSupported,
  );
}

typedef PtiloLocalTranslationConfig = ({String url, String model});
typedef _EngineChoice = ({_Engine engine, IndexTranslationModel model});

enum PtiloTranslationDisplay {
  translatedOnly,
  translatedAbove,
  translatedBelow,
  originalOnly;

  String label(Translations$ptilo$zh_CN strings) => switch (this) {
    translatedOnly => strings.translatedOnly,
    translatedAbove => strings.translatedAbove,
    translatedBelow => strings.translatedBelow,
    originalOnly => strings.originalOnly,
  };

  bool get bilingual => this == translatedAbove || this == translatedBelow;

  String format(
    String original,
    String? translation, {
    String separator = '\n',
  }) {
    final text = translation?.trim();
    if (text == null || text.isEmpty || text == original.trim())
      return original;
    return switch (this) {
      translatedOnly => text,
      translatedAbove => '$text$separator$original',
      translatedBelow => '$original$separator$text',
      originalOnly => original,
    };
  }
}

class _TranslationPreferences {
  const _TranslationPreferences({
    this.automatic = false,
    this.display,
    this.routes = const {},
    this.preferredEngines = const {},
    this.engine = _Engine.google,
    this.model = IndexTranslationModel.twoB,
    this.fallbacks = const [],
    this.parallel = const [],
    this.concurrency = 3,
    this.segmentChars = 320,
    this.local,
  });

  static const concurrencyOptions = [1, 2, 3, 4, 6, 8];
  static const segmentOptions = [0, 160, 320, 640, 1200];
  final _Routes routes;
  final Map<PtiloTranslationContext, _Engine> preferredEngines;

  _TranslationPreferences forKind(PtiloTranslationContext kind) {
    return withPreferredEngine(preferredEngines[kind]);
  }

  _TranslationPreferences withPreferredEngine(_Engine? preferred) {
    if (preferred == null) return this;
    // An explicit priority must also win over parallel segment distribution.
    return copyWith(
      engine: preferred,
      fallbacks: ({engine, ...fallbacks}..remove(preferred)).toList(),
      parallel: const [],
    );
  }

  List<_Source> order(PtiloTranslationContext kind) =>
      routes[kind] ?? kind.defaults;

  final bool automatic;
  final PtiloTranslationDisplay? display;
  bool get originalOnly => display == PtiloTranslationDisplay.originalOnly;
  bool get autoTranslate => automatic && !originalOnly;

  PtiloTranslationDisplay mode(bool bilingual) =>
      display ??
      (bilingual
          ? PtiloTranslationDisplay.translatedBelow
          : PtiloTranslationDisplay.translatedOnly);

  // Every visible label reads the same snapshot. Decode it once per store
  // until a settings write or a reload changes the serialized value.
  static final _snapshots = Expando<(String, _TranslationPreferences)>();

  static _TranslationPreferences read(PtiloSettingsStore store) {
    final raw = store.stringValue(_preferencesKey, '');
    final saved = _snapshots[store];
    if (saved != null && saved.$1 == raw) return saved.$2;
    final next = decode(raw);
    _snapshots[store] = (raw, next);
    return next;
  }

  Future<bool> save(PtiloSettingsStore store) => store.setValues({
    _preferencesKey: jsonEncode(toJson()),
  }, optimistic: false);
  final _Engine engine;
  final IndexTranslationModel model;
  final List<_Engine> fallbacks;
  final List<_Engine> parallel;
  final int concurrency;
  final int segmentChars;
  final PtiloLocalTranslationConfig? local;

  _EngineChoice get primary => (engine: engine, model: model);

  static _TranslationPreferences decode(String raw) {
    Object? value;
    try {
      value = jsonDecode(raw);
    } on FormatException {
      return const _TranslationPreferences();
    }
    if (value is! Map) return const _TranslationPreferences();
    _Engine? engineFor(Object? raw) =>
        _Engine.values.where((engine) => engine.wireId == raw).firstOrNull;
    List<_Engine> engines(Object? raw) =>
        raw is List ? raw.map(engineFor).nonNulls.toSet().toList() : const [];
    final preferred = value['preferredEngines'];
    final display = value['display'];
    final modelId = value['model'];
    final concurrency = value['concurrency'];
    final segmentChars = value['segmentChars'];
    final url = value['localUrl'];
    final localModel = value['localModel'];
    return _TranslationPreferences(
      automatic: value['automatic'] == true,
      routes: _decodeRoutes(value['routes']),
      preferredEngines: {
        if (preferred is Map)
          for (final kind in PtiloTranslationContext.values)
            kind: ?engineFor(preferred[kind.name]),
      },
      display: PtiloTranslationDisplay.values
          .where((v) => v.name == display)
          .firstOrNull,
      engine: engineFor(value['engine']) ?? _Engine.google,
      model:
          IndexTranslationModel.values
              .where((model) => model.id == modelId)
              .firstOrNull ??
          IndexTranslationModel.twoB,
      fallbacks: engines(value['fallbacks']),
      parallel: engines(value['parallel']),
      concurrency:
          concurrency is int && concurrencyOptions.contains(concurrency)
          ? concurrency
          : 3,
      segmentChars: segmentChars is int && segmentOptions.contains(segmentChars)
          ? segmentChars
          : 320,
      local:
          url is String &&
              localModel is String &&
              url.isNotEmpty &&
              localModel.isNotEmpty
          ? (url: url, model: localModel)
          : null,
    );
  }

  Map<String, Object> toJson() => {
    'automatic': automatic,
    'preferredEngines': {
      for (final entry in preferredEngines.entries)
        entry.key.name: entry.value.wireId,
    },
    'routes': {
      for (final kind in PtiloTranslationContext.values)
        kind.name: order(kind).map((source) => source.name).toList(),
    },
    if (display != null) 'display': display!.name,
    'engine': engine.wireId,
    'model': model.id,
    'fallbacks': fallbacks.map((engine) => engine.wireId).toList(),
    'parallel': parallel.map((engine) => engine.wireId).toList(),
    'concurrency': concurrency,
    'segmentChars': segmentChars,
    if (local case final config?) ...{
      'localUrl': config.url,
      'localModel': config.model,
    },
  };

  _TranslationPreferences copyWith({
    bool? automatic,
    _Routes? routes,
    Map<PtiloTranslationContext, _Engine>? preferredEngines,
    PtiloTranslationDisplay? display,
    _Engine? engine,
    IndexTranslationModel? model,
    List<_Engine>? fallbacks,
    List<_Engine>? parallel,
    int? concurrency,
    int? segmentChars,
    PtiloLocalTranslationConfig? local,
  }) => _TranslationPreferences(
    automatic: automatic ?? this.automatic,
    routes: routes ?? this.routes,
    preferredEngines: preferredEngines ?? this.preferredEngines,
    display: display ?? this.display,
    engine: engine ?? this.engine,
    model: model ?? this.model,
    fallbacks: fallbacks ?? this.fallbacks,
    parallel: parallel ?? this.parallel,
    concurrency: concurrency ?? this.concurrency,
    segmentChars: segmentChars ?? this.segmentChars,
    local: local ?? this.local,
  );
}
