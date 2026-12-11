part of 'ptilo_detail_translation_scope.dart';

/// Adapts the Apple host channel at its position in the chain. All network
/// scheduling, splitting, ordering and fallback inside a Rust phase is native.
Future<List<String?>> _runTranslationPlan({
  required PtiloCoreClient client,
  required _TranslationPreferences preferences,
  required _EngineChoice primary,
  required List<String> texts,
  required String source,
  required String target,
  required Future<_CloudCredentials?> Function(_Engine) credentialsFor,
  required bool Function() isCurrent,
}) async {
  final chain = {primary.engine, ...preferences.fallbacks}.toList();
  final results = List<String?>.filled(texts.length, null);
  Object? firstError;
  var missingConfiguration = false;
  final appleIndex = chain.indexOf(_Engine.apple);

  Future<void> resolve(Future<List<String?>> Function(List<String>) run) async {
    if (!isCurrent()) return;
    final indices = [
      for (var i = 0; i < texts.length; i++)
        if (results[i] == null) i,
    ];
    if (indices.isEmpty) return;
    try {
      final translated = await run([for (final i in indices) texts[i]]);
      if (translated.length != indices.length) {
        throw const TranslationException(TranslationFailure.invalidResponse);
      }
      for (var i = 0; i < indices.length; i++) {
        results[indices[i]] = translated[i];
      }
    } catch (error) {
      firstError ??= error;
    }
  }

  Future<void> rustPhase(List<_Engine> engines, {required bool spread}) async {
    if (engines.isEmpty) return;
    await resolve((pending) async {
      final providers = <Map<String, Object?>>[];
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
      }
      if (providers.isEmpty || !isCurrent())
        return List.filled(pending.length, null);
      return client.translateTextPlan({
        'target': target,
        'texts': pending,
        'providers': providers,
        'parallelProviders': parallel.length > 1 ? parallel : const <int>[],
        'concurrency': preferences.concurrency,
        'segmentChars': preferences.segmentChars,
      });
    });
  }

  if (appleIndex == -1) {
    await rustPhase(chain, spread: true);
  } else {
    await rustPhase(chain.sublist(0, appleIndex), spread: true);
    await resolve(
      (pending) => translateTextBatch(
        const AppleSystemTranslator().call,
        TranslationRequest(texts: pending, source: source, target: target),
      ),
    );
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
