import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_translation/venire_translation.dart';

import '../../settings/ptilo_settings_store.dart';
import '../../settings/ptilo_settings_l10n.dart';
import '../../../i18n/strings.g.dart' as app;
import 'i18n/detail_strings.g.dart';

part 'ptilo_detail_translation_action.dart';
part 'ptilo_detail_translation_credentials.dart';

String ptiloDetailPlainCaption(String value) => value
    .replaceAll(RegExp(r'<br\s*/?>', caseSensitive: false), '\n')
    .replaceAll(RegExp(r'<[^>]+>'), '')
    .trim();

enum _Engine { google, indexTranslate, baidu, microsoft, apple, local }

typedef PtiloLocalTranslationConfig = ({String url, String model});

/// Owns translations for the current work. Original DTOs and interaction keys
/// stay untouched; children opt in only at display sites.
class PtiloDetailTranslationScope extends StatefulWidget {
  const PtiloDetailTranslationScope({
    super.key,
    required this.workKey,
    required this.texts,
    required this.target,
    required this.bilingual,
    required this.client,
    this.settingsStore,
    this.tagTranslations = const {},
    this.source = 'ja',
    required this.child,
  });

  final Object workKey;
  final Iterable<String> texts;
  final Map<String, String> tagTranslations;
  final String target;
  final String source;
  final bool bilingual;
  final PtiloCoreClient client;
  final PtiloSettingsStore? settingsStore;
  final Widget child;

  static String displayTag(BuildContext context, String tag) {
    final view = context.dependOnInheritedWidgetOfExactType<_TranslationView>();
    return display(
      context,
      tag,
      knownTranslation: view?.tagTranslations[tag],
      separator: ' / ',
    );
  }

  static String display(
    BuildContext context,
    String original, {
    String? knownTranslation,
    String separator = '\n',
  }) {
    final data = context.dependOnInheritedWidgetOfExactType<_TranslationView>();
    if (data == null) return original;
    if (!data.showTranslated) {
      // Pixiv 官方 translated_name 零算力，默认直接展示（对齐 Shaft V3TagFlowView）。
      final official = knownTranslation?.trim();
      if (official == null || official.isEmpty || official == original) {
        return original;
      }
      return '$original$separator$official';
    }
    final translated = knownTranslation ?? data.translations[original];
    if (translated == null ||
        translated.trim().isEmpty ||
        translated == original) {
      return original;
    }
    return data.bilingual ? '$original$separator$translated' : translated;
  }

  @override
  State<PtiloDetailTranslationScope> createState() =>
      _PtiloDetailTranslationState();
}

class _PtiloDetailTranslationState extends State<PtiloDetailTranslationScope> {
  _Engine _engine = _Engine.google;
  PtiloLocalTranslationConfig? _local;
  final _credentials = <_Engine, _CloudCredentials>{};
  Map<String, String> _translations = const {};
  bool _visible = false;
  bool _busy = false;
  bool _failed = false;
  int _revision = 0;

  List<String> _texts(PtiloDetailTranslationScope scope) => {
    for (final text in scope.texts)
      if (text.trim().isNotEmpty) text,
  }.toList(growable: false);

  @override
  void didUpdateWidget(covariant PtiloDetailTranslationScope oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.workKey != widget.workKey ||
        oldWidget.client != widget.client ||
        oldWidget.target != widget.target ||
        oldWidget.source != widget.source) {
      _reset();
    }
  }

  void _reset() {
    _revision++;
    _busy = false;
    _visible = false;
    _failed = false;
    _translations = const {};
  }

  Future<void> _toggle() async {
    if (_busy) return;
    if (_visible) {
      setState(() => _visible = false);
      return;
    }
    if ((_engine == _Engine.local && _local == null) ||
        (_engine.requiresCredentials && !_credentials.containsKey(_engine))) {
      await _choose(_engine);
      return;
    }
    await _translate();
  }

  Future<void> _choose(_Engine engine) async {
    if (_busy) return;
    if (engine == _Engine.local) {
      final revision = _revision;
      final store = widget.settingsStore;
      final savedUrl =
          store?.stringValue('novelReader.aiTranslateBaseUrl', '') ?? '';
      final savedModel =
          store?.stringValue('novelReader.aiTranslateModel', '') ?? '';
      final config = await showVenireOverlay<PtiloLocalTranslationConfig>(
        context: context,
        builder: (_) => _LocalModelDialog(
          strings: _strings(context),
          initial:
              _local ??
              (
                url: savedUrl.isEmpty || savedUrl == 'https://api.openai.com/v1'
                    ? 'http://127.0.0.1:8080/v1'
                    : savedUrl,
                model: savedModel.isEmpty || savedModel == 'gpt-4o-mini'
                    ? 'Index-Translate-2B'
                    : savedModel,
              ),
        ),
      );
      if (!mounted || revision != _revision || config == null) return;
      if (_local != config) _reset();
      _local = config;
    } else if (engine.requiresCredentials) {
      final revision = _revision;
      final config = await showVenireOverlay<_CloudCredentials>(
        context: context,
        builder: (_) => _CloudCredentialsDialog(
          engine: engine,
          strings: _strings(context),
          initial: _credentials[engine],
        ),
      );
      if (!mounted || revision != _revision || config == null) return;
      if (_credentials[engine] != config) _reset();
      _credentials[engine] = config;
    }
    if (_engine != engine) _reset();
    _engine = engine;
    await _translate();
  }

  Future<void> _translate() async {
    final allTexts = _texts(widget);
    if (allTexts.isEmpty && widget.tagTranslations.isEmpty) return;
    final texts = allTexts
        .where((text) => !_translations.containsKey(text))
        .toList();
    if (texts.isEmpty) {
      setState(() => _visible = true);
      return;
    }
    final revision = ++_revision;
    final engine = _engine;
    final config = _credentials[engine];
    final request = TranslationRequest(
      texts: texts,
      source: engine == _Engine.apple ? widget.source : null,
      target: widget.target,
    );
    final rust = RustTextTranslator(widget.client.translateTexts);
    setState(() {
      _busy = true;
      _failed = false;
    });
    try {
      final backend = switch (engine) {
        _Engine.google => rust.google,
        _Engine.indexTranslate => rust.indexTranslate(),
        _Engine.baidu => rust.baidu(appId: config!.account, secret: config.key),
        _Engine.microsoft => rust.microsoft(
          key: config!.key,
          region: config.account,
        ),
        _Engine.apple => const AppleSystemTranslator().call,
        _Engine.local => rust.localModel(
          baseUrl: _local!.url,
          model: _local!.model,
        ),
      };
      final translated = await translateTextBatch(backend, request);
      if (!mounted || _revision != revision) return;
      setState(() {
        _translations = {
          ..._translations,
          for (var i = 0; i < texts.length; i++) texts[i]: translated[i],
        };
        _visible = true;
        _busy = false;
      });
    } catch (error) {
      if (!mounted || _revision != revision) return;
      final strings = _strings(context);
      final message = switch (error) {
        TranslationException(reason: TranslationFailure.needsLanguagePack) =>
          strings.languagePack,
        TranslationException(reason: TranslationFailure.unavailable) =>
          strings.unavailable,
        TranslationException(reason: TranslationFailure.unsupported) =>
          strings.unsupported,
        PtiloBridgeError(code: 'TRANSLATION_CREDENTIALS') =>
          strings.credentialsRejected,
        PtiloBridgeError(code: 'TRANSLATION_RATE_LIMITED') =>
          strings.rateLimited,
        PtiloBridgeError(code: 'TRANSLATION_UNSUPPORTED_LANGUAGE') =>
          strings.cloudUnsupported,
        _ => strings.failed,
      };
      setState(() {
        _busy = false;
        _visible = false;
        _failed = true;
      });
      VenireToast.show(context, message, tone: VenireTone.error);
    }
  }

  @override
  Widget build(BuildContext context) => _TranslationView(
    controller: this,
    translations: _translations,
    tagTranslations: widget.tagTranslations,
    showTranslated: _visible,
    bilingual: widget.bilingual,
    busy: _busy,
    failed: _failed,
    enabled: _texts(widget).isNotEmpty || widget.tagTranslations.isNotEmpty,
    engine: _engine,
    child: widget.child,
  );
}

class _TranslationView extends InheritedWidget {
  const _TranslationView({
    required this.controller,
    required this.translations,
    required this.tagTranslations,
    required this.showTranslated,
    required this.bilingual,
    required this.busy,
    required this.failed,
    required this.enabled,
    required this.engine,
    required super.child,
  });

  final _PtiloDetailTranslationState controller;
  final Map<String, String> translations, tagTranslations;
  final bool showTranslated, bilingual, busy, failed, enabled;
  final _Engine engine;

  @override
  bool updateShouldNotify(_TranslationView oldWidget) =>
      showTranslated != oldWidget.showTranslated ||
      bilingual != oldWidget.bilingual ||
      busy != oldWidget.busy ||
      failed != oldWidget.failed ||
      enabled != oldWidget.enabled ||
      engine != oldWidget.engine ||
      translations != oldWidget.translations ||
      tagTranslations != oldWidget.tagTranslations;
}
