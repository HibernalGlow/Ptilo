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
  final display = PtiloLruMap<_Work, _Display>(maxEntries: 128);
  final texts = PtiloContentCache<_TextKey, _TranslationEntry>(capacity: 4096);
}

extension _TranslationReuse on _PtiloDetailTranslationState {
  _TranslationSession get _session =>
      _sessions[widget.client] ??= _TranslationSession();

  _Work get _work => (widget.workKey, widget.source, widget.target);

  String _planKey(_EngineChoice primary) {
    final engines = {primary.engine, ..._preferences.fallbacks};
    return jsonEncode([
      for (final engine in engines) engine.wireId,
      if (engines.contains(_Engine.indexTranslate)) primary.model.id,
      if (engines.contains(_Engine.local))
        [_preferences.local?.url, _preferences.local?.model],
      _preferences.parallel.map((e) => e.wireId).toList(),
      _preferences.segmentChars,
      _preferences.concurrency,
    ]);
  }

  void _rememberDisplay() {
    _session.display[_work] = (
      choice: _override,
      paused: _paused,
      automatic: _preferences.automatic,
      plan: _planKey(_preferences.primary),
    );
  }

  void _restoreDisplay() {
    final saved = _session.display[_work];
    if (saved == null ||
        saved.plan != _planKey(_preferences.primary) ||
        saved.automatic != _preferences.automatic) {
      return;
    }
    _override = saved.choice;
    _paused = saved.paused;
    final plan = _planKey(_choice);
    final cache = _session.texts;
    final work = _work;
    final restored = <String, _TranslationEntry>{
      for (final text in _texts)
        if (cache.peek((work, plan, text)) case final value?) text: value,
    };
    _translations = {
      for (final entry in restored.entries) entry.key: entry.value.text,
    };
    _engines = {
      for (final entry in restored.entries) entry.key: entry.value.engine,
    };
    _attempted.addAll(_translations.keys);
    _visible =
        !_paused &&
        (_translations.isNotEmpty || widget.tagTranslations.isNotEmpty);
    _resume = !_paused;
  }

  Future<List<_TranslationEntry?>> _loadTexts(List<String> texts) {
    final plan = _planKey(_choice);
    final work = _work;
    final session = _session;
    final client = widget.client;
    final store = _secureStore;
    final credentials = _credentials;
    final preferences = _preferences;
    final choice = _choice;
    return session.texts.resolveMany(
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
