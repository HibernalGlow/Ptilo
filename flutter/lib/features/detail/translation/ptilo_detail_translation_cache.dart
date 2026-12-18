part of 'ptilo_detail_translation_scope.dart';

typedef _Work = (Object, String, String);
typedef _TextKey = (_Work, String, String);
typedef _TranslationEntry = ({String text, _Engine engine});
typedef _Display = ({
  _EngineChoice? choice,
  bool paused,
  bool automatic,
  String plan,
});

final _sessions = Expando<_TranslationSession>();

class _TranslationSession {
  final batch = _ContentBatch();
  final display = PtiloLruMap<_Work, _Display>(maxEntries: 128);
  final texts = PtiloContentCache<_TextKey, _TranslationEntry>(capacity: 4096);
}

extension _TranslationReuse on _PtiloDetailTranslationState {
  _TranslationSession get _session =>
      _sessions[widget.client] ??= _TranslationSession();

  _Work get _work => (widget.workKey, widget.source, widget.target);

  _Work get _textWork => widget.shareContentCache
      ? (#ptiloContent, widget.source, widget.target)
      : _work;

  void _rememberDisplay() {
    _session.display[_work] = (
      choice: _override,
      paused: _paused,
      automatic: _preferences.automatic,
      plan: _preferences.displayKey,
    );
  }

  void _restoreDisplay() {
    if (_preferences.originalOnly) return;
    final saved = _session.display[_work];
    if (saved == null ||
        saved.plan != _preferences.displayKey ||
        saved.automatic != _preferences.automatic) {
      return;
    }
    _override = saved.choice;
    _paused = saved.paused;

    final cache = _session.texts;
    final work = _textWork;
    final restored = <_EngineJob, _TranslationEntry>{};
    for (final job in _texts) {
      final preferences = _preferences.withPreferredEngine(job.$1);
      final plan = preferences.planKey(_override ?? preferences.primary);
      final hit = cache.peek((work, plan, job.$2));
      if (hit != null) restored[job] = hit;
    }
    _translations = {
      for (final entry in restored.entries) entry.key: entry.value.text,
    };
    _engines = {
      for (final entry in restored.entries) entry.key: entry.value.engine,
    };
    _attempted.addAll(_translations.keys);
    _visible = !_paused && _hasResult;
    _resume = !_paused;
  }

  Future<List<_TranslationEntry?>> _loadTexts(
    List<_EngineJob> jobs,
    int revision,
  ) async {
    final results = List<_TranslationEntry?>.filled(jobs.length, null);
    final groups = <_Engine?, List<int>>{};
    for (var i = 0; i < jobs.length; i++) {
      (groups[jobs[i].$1] ??= []).add(i);
    }
    Object? firstError;
    for (final group in groups.entries) {
      if (!mounted || revision != _revision) break;
      final preferences = _preferences.withPreferredEngine(group.key);
      try {
        final values = await _session.resolve(
          client: widget.client,
          texts: [for (final index in group.value) jobs[index].$2],
          work: _textWork,
          preferences: preferences,
          choice: _override ?? preferences.primary,
          store: _secureStore,
          credentials: _credentials,
        );
        for (var i = 0; i < values.length; i++) {
          results[group.value[i]] = values[i];
        }
      } catch (error) {
        firstError ??= error;
      }
    }
    if (firstError != null && results.every((result) => result == null)) {
      throw firstError;
    }
    return results;
  }
}

extension on _TranslationPreferences {
  // A per-work pause or manual override is valid only for the settings
  // under which it was chosen. Text results still use just the engine plan.
  String get displayKey => jsonEncode(toJson());

  String planKey(_EngineChoice primary) {
    final engines = {primary.engine, ...fallbacks, ...parallel};
    return jsonEncode([
      for (final engine in engines) engine.wireId,
      if (engines.contains(_Engine.indexTranslate)) primary.model.id,
      if (engines.contains(_Engine.local)) [local?.url, local?.model],
      parallel.map((e) => e.wireId).toList(),
      segmentChars,
      concurrency,
    ]);
  }
}

extension on _TranslationSession {
  Future<List<_TranslationEntry?>> resolve({
    required PtiloCoreClient client,
    required List<String> texts,
    required _Work work,
    required _TranslationPreferences preferences,
    required _EngineChoice choice,
    required VenireSecureStore? store,
    required Map<_Engine, _CloudCredentials> credentials,
  }) {
    final plan = preferences.planKey(choice);
    return this.texts.resolveMany(
      [for (final text in texts) (work, plan, text)],
      (missing) async {
        final values = await _runTranslationPlan(
          client: client,
          preferences: preferences,
          primary: choice,
          texts: [for (final key in missing) key.$3],
          source: work.$2,
          target: work.$3,
          credentialsFor: (engine) =>
              _PtiloDetailTranslationState._readCredential(
                engine,
                credentials,
                store,
              ),
        );
        return [
          for (final v in values) v == null || v.text.trim().isEmpty ? null : v,
        ];
      },
    );
  }
}
