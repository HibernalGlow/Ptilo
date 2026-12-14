part of 'ptilo_detail_translation_scope.dart';

typedef _TranslatedField = ({String text, _Engine engine});

/// Adapts the Apple host channel at its position in the chain. All network
/// scheduling, splitting, ordering and fallback inside a Rust phase is native.
Future<List<_TranslatedField?>> _runTranslationPlan({
  required PtiloCoreClient client,
  required _TranslationPreferences preferences,
  required _EngineChoice primary,
  required List<String> texts,
  required String source,
  required String target,
  required Future<_CloudCredentials?> Function(_Engine) credentialsFor,
}) async {
  final chain = {primary.engine, ...preferences.fallbacks}.toList();
  final results = List<_TranslatedField?>.filled(texts.length, null);
  Object? firstError;
  var missingConfiguration = false;
  final appleIndex = chain.indexOf(_Engine.apple);

  List<int> pending() => [
    for (var i = 0; i < texts.length; i++)
      if (results[i] == null) i,
  ];

  Future<void> rustPhase(List<_Engine> engines, {required bool spread}) async {
    final indices = pending();
    if (engines.isEmpty || indices.isEmpty) return;
    try {
      final providers = <Map<String, Object?>>[];
      final requestEngines = <_Engine>[];
      final parallel = <int>[];
      for (final engine in engines) {
        final credentials = engine.requiresCredentials
            ? await credentialsFor(engine)
            : null;
        if (engine.requiresCredentials && credentials == null) {
          missingConfiguration = true;
          continue;
        }
        final local = preferences.local;
        if (engine == _Engine.local && local == null) {
          missingConfiguration = true;
          continue;
        }
        if (spread &&
            (engine == primary.engine ||
                preferences.parallel.contains(engine))) {
          parallel.add(providers.length);
        }
        providers.add({
          'provider': engine.wireId,
          if (engine == _Engine.indexTranslate) 'model': primary.model.id,
          if (engine == _Engine.baidu) ...{
            'appId': credentials!.account,
            'secret': credentials.key,
          },
          if (engine == _Engine.microsoft) ...{
            'key': credentials!.key,
            if (credentials.account.isNotEmpty) 'region': credentials.account,
          },
          if (engine == _Engine.local) ...{
            'baseUrl': local!.url,
            'model': local.model,
          },
        });
        requestEngines.add(engine);
      }
      if (providers.isEmpty) return;
      final result = await client.translateTextPlan({
        'target': target,
        'texts': [for (final i in indices) texts[i]],
        'providers': providers,
        'parallelProviders': parallel.length > 1 ? parallel : const <int>[],
        'concurrency': preferences.concurrency,
        'segmentChars': preferences.segmentChars,
      });
      final translated = result.texts;
      if (translated.length != indices.length) {
        throw const TranslationException(TranslationFailure.invalidResponse);
      }
      for (var i = 0; i < indices.length; i++) {
        final value = translated[i];
        if (value == null) continue;
        final provider = i < result.providers.length
            ? result.providers[i]
            : null;
        final engine =
            provider != null &&
                provider >= 0 &&
                provider < requestEngines.length
            ? requestEngines[provider]
            : requestEngines.first;
        results[indices[i]] = (text: value, engine: engine);
      }
    } catch (error) {
      firstError ??= error;
    }
  }

  Future<void> applePhase() async {
    final indices = pending();
    if (indices.isEmpty) return;
    try {
      final translated = await translateTextBatch(
        const AppleSystemTranslator().call,
        TranslationRequest(
          texts: [for (final i in indices) texts[i]],
          source: source,
          target: target,
        ),
      );
      if (translated.length != indices.length) {
        throw const TranslationException(TranslationFailure.invalidResponse);
      }
      for (var i = 0; i < indices.length; i++) {
        results[indices[i]] = (text: translated[i], engine: _Engine.apple);
      }
    } catch (error) {
      firstError ??= error;
    }
  }

  if (appleIndex == -1) {
    await rustPhase(chain, spread: true);
  } else {
    await rustPhase(chain.sublist(0, appleIndex), spread: true);
    await applePhase();
    await rustPhase(chain.sublist(appleIndex + 1), spread: false);
  }
  if (results.every((result) => result == null)) {
    if (firstError != null) throw firstError!;
    if (missingConfiguration) throw const _TranslationNotConfigured();
  }
  return results;
}

class _TranslationNotConfigured implements Exception {
  const _TranslationNotConfigured();
}
