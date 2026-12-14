import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_translation/venire_translation.dart';

import '../../../core/ptilo_content_cache.dart';
import '../../../core/ptilo_lru_cache.dart';
import '../../settings/ptilo_settings_store.dart';
import '../../settings/ptilo_settings_l10n.dart';
import '../../settings/ptilo_tag_dictionary_settings_section.dart';
import '../../../i18n/strings.g.dart' as app;
import 'i18n/detail_strings.g.dart';

part 'ptilo_detail_translation_action.dart';
part 'ptilo_detail_translation_cache.dart';
part 'ptilo_detail_translation_credentials.dart';
part 'ptilo_detail_translation_preferences.dart';
part 'ptilo_detail_translation_plan_adapter.dart';
part 'ptilo_detail_translation_settings.dart';

enum PtiloTagTranslationOriginKind { dictionary, official, engine }

/// Where a tag's displayed translation came from: local dictionary, official
/// site translation, or the fallback translation engine.
@immutable
class PtiloTagTranslationOrigin {
  const PtiloTagTranslationOrigin.dictionary(this.dictionarySource)
    : kind = PtiloTagTranslationOriginKind.dictionary,
      engine = null;

  const PtiloTagTranslationOrigin.official()
    : kind = PtiloTagTranslationOriginKind.official,
      dictionarySource = null,
      engine = null;

  const PtiloTagTranslationOrigin.engine(this.engine)
    : kind = PtiloTagTranslationOriginKind.engine,
      dictionarySource = null;

  final PtiloTagTranslationOriginKind kind;
  final String? dictionarySource;
  final String? engine;

  String get debugKey => switch (kind) {
    PtiloTagTranslationOriginKind.dictionary =>
      'ptilo_tag_origin_dictionary_${dictionarySource ?? 'unknown'}',
    PtiloTagTranslationOriginKind.official => 'ptilo_tag_origin_official',
    PtiloTagTranslationOriginKind.engine => 'ptilo_tag_origin_engine_$engine',
  };

  IconData get icon => switch (kind) {
    PtiloTagTranslationOriginKind.dictionary => Icons.menu_book_rounded,
    PtiloTagTranslationOriginKind.official => Icons.verified_rounded,
    PtiloTagTranslationOriginKind.engine => switch (engine) {
      'google' => Icons.language_rounded,
      'index_translate' => Icons.auto_awesome_rounded,
      'local_model' => Icons.memory_rounded,
      'apple' => Icons.translate_rounded,
      _ => Icons.cloud_queue_rounded,
    },
  };

  String label(Translations$ptilo$zh_CN t) => switch (kind) {
    PtiloTagTranslationOriginKind.dictionary => t.tagOriginDictionary(
      source: _dictionaryLabel(t),
    ),
    PtiloTagTranslationOriginKind.official => t.tagOriginOfficial,
    PtiloTagTranslationOriginKind.engine => t.tagOriginEngine(
      engine: _engineLabel(t),
    ),
  };

  String _dictionaryLabel(Translations$ptilo$zh_CN t) =>
      switch (dictionarySource) {
        'user_manual_locked' => t.dictSourceLocked,
        'user_manual' => t.dictSourceManual,
        'site_native' => t.dictSourceSiteNative,
        'curated_community' => t.dictSourceCommunity,
        'online_cache' => t.dictSourceOnlineCache,
        'cross_site_inherited' => t.dictSourceCrossSite,
        'llm_fallback' => t.dictSourceLlm,
        _ => t.dictSourceOffline,
      };

  String _engineLabel(Translations$ptilo$zh_CN t) => switch (engine) {
    'google' => t.google,
    'index_translate' => t.indexTranslate,
    'baidu' => t.baidu,
    'microsoft' => t.microsoft,
    'apple' => t.apple,
    'local_model' => t.local,
    _ => engine ?? t.engine,
  };
}

/// Small, non-interactive badge that explains which path produced a tag label.
class PtiloTagOriginBadge extends StatelessWidget {
  const PtiloTagOriginBadge({
    super.key,
    required this.origin,
    required this.color,
    this.size = 13,
  });

  final PtiloTagTranslationOrigin origin;
  final Color color;
  final double size;

  @override
  Widget build(BuildContext context) {
    final label = origin.label(_strings(context));
    return Tooltip(
      message: label,
      child: Semantics(
        label: label,
        child: ExcludeSemantics(
          child: Icon(
            origin.icon,
            key: ValueKey(origin.debugKey),
            size: size,
            color: color.withValues(alpha: 0.8),
          ),
        ),
      ),
    );
  }
}

String ptiloDetailPlainCaption(String value) => value
    .replaceAll(RegExp(r'<br\s*/?>', caseSensitive: false), '\n')
    .replaceAll(RegExp(r'<[^>]+>'), '')
    .trim();

/// Owns translations for the current work. Original DTOs and interaction keys
/// stay untouched; children opt in only at display sites.
class PtiloDetailTranslationScope extends StatefulWidget {
  static void clearCache(PtiloCoreClient client) {
    _sessions[client]?.texts.clear();
    _sessions[client]?.display.clear();
  }

  const PtiloDetailTranslationScope({
    super.key,
    required this.workKey,
    required this.texts,
    required this.target,
    required this.bilingual,
    required this.client,
    this.settingsStore,
    this.secureStore,
    this.tagTranslations = const {},
    this.tagOrigins = const {},
    this.tagCategories = const {},
    this.source = 'ja',
    required this.child,
  });

  final Object workKey;
  final Iterable<String> texts;
  final Map<String, String> tagTranslations;
  final Map<String, PtiloTagTranslationOrigin> tagOrigins;

  /// 词典给出的标签分类 token（`character`/`game`/`anime` …），仅用于展示徽标。
  final Map<String, List<String>> tagCategories;
  final String target;
  final String source;
  final bool bilingual;
  final PtiloCoreClient client;
  final PtiloSettingsStore? settingsStore;
  final VenireSecureStore? secureStore;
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

  /// 词典已收录该标签时的分类 token；未收录返回空列表（不显示徽标）。
  static List<String> categoryTokens(BuildContext context, String tag) {
    final view = context.dependOnInheritedWidgetOfExactType<_TranslationView>();
    return view?.tagCategories[tag] ?? const <String>[];
  }

  /// Icon-level provenance for [displayTag]; null when the tag is untranslated.
  static PtiloTagTranslationOrigin? originOf(BuildContext context, String tag) {
    final view = context.dependOnInheritedWidgetOfExactType<_TranslationView>();
    if (view == null) return null;
    final known = view.tagOrigins[tag];
    if (known != null && view.tagTranslations[tag] != tag) return known;
    if (!view.showTranslated) return null;
    final translated = view.translations[tag];
    if (translated == null || translated == tag) return null;
    final engine = view.engines[tag];
    return engine == null
        ? null
        : PtiloTagTranslationOrigin.engine(engine.wireId);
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
  _TranslationPreferences _preferences = const _TranslationPreferences();
  _EngineChoice? _override;
  _EngineChoice get _choice => _override ?? _preferences.primary;
  var _credentials = <_Engine, _CloudCredentials>{};
  bool _resume = false;
  final _attempted = <String>{};
  Map<String, String> _translations = const {};
  Map<String, _Engine> _engines = const {};
  late final _platformSecureStore = FlutterVenireSecureStore();
  VenireSecureStore? get _secureStore =>
      widget.secureStore ??
      (widget.settingsStore == null ? null : _platformSecureStore);
  String _rawPreferences = '';
  bool _visible = false;
  bool _paused = false;
  bool _active = true;
  bool _busy = false;
  bool _failed = false;
  bool _saving = false;
  bool _scheduled = false;
  int _revision = 0;

  List<String> get _texts => {
    for (final text in widget.texts)
      if (text.trim().isNotEmpty) text,
  }.toList(growable: false);

  @override
  void initState() {
    super.initState();
    widget.settingsStore?.addListener(_settingsChanged);
    _restorePreferences();
    _restoreDisplay();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    // Retained tabs and bubbles turn off their tickers while offstage.
    _active = TickerMode.of(context);
    _schedule();
  }

  @override
  void didUpdateWidget(covariant PtiloDetailTranslationScope oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.settingsStore != widget.settingsStore) {
      oldWidget.settingsStore?.removeListener(_settingsChanged);
      widget.settingsStore?.addListener(_settingsChanged);
      _restorePreferences();
    }
    if (oldWidget.workKey != widget.workKey ||
        oldWidget.settingsStore != widget.settingsStore ||
        oldWidget.secureStore != widget.secureStore ||
        oldWidget.client != widget.client ||
        oldWidget.target != widget.target ||
        oldWidget.source != widget.source) {
      if (oldWidget.client != widget.client ||
          oldWidget.secureStore != widget.secureStore) {
        _credentials = {};
      }
      _override = null;
      _paused = false;
      _reset();
      _restoreDisplay();
    }
    _schedule();
  }

  @override
  void dispose() {
    widget.settingsStore?.removeListener(_settingsChanged);
    super.dispose();
  }

  void _restorePreferences() {
    _rawPreferences =
        widget.settingsStore?.stringValue(_preferencesKey, '') ?? '';
    _preferences = _TranslationPreferences.decode(_rawPreferences);
  }

  void _settingsChanged() {
    final raw = widget.settingsStore?.stringValue(_preferencesKey, '') ?? '';
    if (raw != _rawPreferences) {
      _rawPreferences = raw;
      _applyPreferences(_TranslationPreferences.decode(raw));
    }
  }

  void _applyPreferences(_TranslationPreferences next) {
    final previous = _preferences;
    final planChanged =
        jsonEncode(previous.copyWith(automatic: false).toJson()) !=
        jsonEncode(next.copyWith(automatic: false).toJson());
    setState(() {
      _preferences = next;
      if (planChanged) {
        if (previous.primary != next.primary) _override = null;
        _reset(keepVisible: true);
      }
      if (next.automatic != previous.automatic) {
        _paused = !next.automatic;
        if (!next.automatic && _busy) {
          _revision++;
          _busy = false;
          _attempted.removeWhere((text) => !_translations.containsKey(text));
        } else if (next.automatic) {
          _attempted.removeWhere((text) => !_translations.containsKey(text));
        }
      }
    });
    _schedule();
  }

  Future<bool> _save(_TranslationPreferences next) async {
    final store = widget.settingsStore;
    if (store == null) {
      _applyPreferences(next);
      return true;
    }
    if (_saving) return false;
    _saving = true;
    final saved = await store.setValues({
      _preferencesKey: jsonEncode(next.toJson()),
    }, optimistic: false);
    _saving = false;
    if (!mounted || store != widget.settingsStore) return false;
    if (!saved) {
      VenireToast.show(
        context,
        _strings(context).saveFailed,
        tone: VenireTone.error,
      );
    }
    return saved;
  }

  void _reset({bool keepVisible = false}) {
    _revision++;
    _resume = false;
    _busy = false;
    if (!keepVisible) _visible = false;
    _failed = false;
    _translations = const {};
    _engines = const {};
    _attempted.clear();
  }

  void _schedule() {
    if (_scheduled ||
        !_active ||
        _busy ||
        _paused ||
        !(_preferences.automatic || _visible || _resume))
      return;
    _scheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _scheduled = false;
      if (mounted &&
          _active &&
          !_busy &&
          !_paused &&
          (_preferences.automatic || _visible || _resume)) {
        unawaited(_translate());
      }
    });
  }

  void _toggleAutomatic() => unawaited(
    _save(_preferences.copyWith(automatic: !_preferences.automatic)),
  );

  Future<void> _openSettings() async {
    final next = await showVenireOverlay<_TranslationPreferences>(
      context: context,
      builder: (_) => _TranslationSettingsDialog(
        initial: _preferences,
        strings: _strings(context),
        client: widget.client,
        settingsStore: widget.settingsStore,
      ),
    );
    if (mounted && next != null) await _save(next);
  }

  Future<void> _toggle() async {
    if (_busy) return;
    if (_visible && !_failed) {
      _showOriginal();
      return;
    }
    if ((_choice.engine == _Engine.local && _preferences.local == null) ||
        (_choice.engine.requiresCredentials &&
            await _credentialFor(_choice.engine) == null)) {
      if (mounted && !_busy) await _choose(_choice.engine);
      return;
    }
    if (!mounted || _busy) return;
    _paused = false;
    _attempted.removeWhere((text) => !_translations.containsKey(text));
    await _translate();
  }

  Future<_CloudCredentials?> _credentialFor(_Engine engine) =>
      _readCredential(engine, _credentials, _secureStore);

  static Future<_CloudCredentials?> _readCredential(
    _Engine engine,
    Map<_Engine, _CloudCredentials> credentials,
    VenireSecureStore? store,
  ) async {
    if (credentials[engine] case final cached?) return cached;
    try {
      final raw = await store?.read('ptilo.detailTranslation.${engine.wireId}');
      if (raw == null) return null;
      final value = jsonDecode(raw);
      if (value case {'account': final String account, 'key': final String key}
          when key.isNotEmpty &&
              (engine != _Engine.baidu || account.isNotEmpty)) {
        return credentials[engine] = (account: account, key: key);
      }
    } catch (_) {
      // An unavailable keychain must not send an unconfigured cloud request.
    }
    return null;
  }

  Future<void> _choose(_Engine engine, {IndexTranslationModel? model}) async {
    if (_busy) return;
    final revision = _revision;
    if (engine == _Engine.local) {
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
              _preferences.local ??
              (
                url: savedUrl.isEmpty || savedUrl == 'https://api.openai.com/v1'
                    ? 'http://127.0.0.1:8080/v1'
                    : savedUrl,
                model: savedModel.isEmpty || savedModel == 'gpt-4o-mini'
                    ? IndexTranslationModel.twoB.id
                    : savedModel,
              ),
        ),
      );
      if (!mounted || revision != _revision || config == null) return;
      if (_preferences.local != config &&
          !await _save(_preferences.copyWith(local: config)))
        return;
      if (!mounted) return;
    } else if (engine.requiresCredentials) {
      final initial = await _credentialFor(engine);
      if (!mounted || revision != _revision) return;
      final config = await showVenireOverlay<_CloudCredentials>(
        context: context,
        builder: (_) => _CloudCredentialsDialog(
          engine: engine,
          strings: _strings(context),
          initial: initial,
        ),
      );
      if (!mounted || revision != _revision || config == null) return;
      _credentials[engine] = config;
      try {
        await _secureStore?.write(
          'ptilo.detailTranslation.${engine.wireId}',
          jsonEncode({'account': config.account, 'key': config.key}),
        );
      } catch (_) {
        if (mounted)
          VenireToast.show(
            context,
            _strings(context).credentialSaveFailed,
            tone: VenireTone.error,
          );
      }
      if (!mounted || revision != _revision) return;
      if (initial != config) {
        _session.texts.clear();
        _reset();
      }
    }
    final next = (engine: engine, model: model ?? _preferences.model);
    if (_choice != next) _reset();
    _override = next;
    _paused = false;
    _attempted.removeWhere((text) => !_translations.containsKey(text));
    await _translate();
  }

  Future<void> _translate() async {
    _resume = false;
    _rememberDisplay();
    final allTexts = _texts;
    final texts = allTexts.where((text) => !_attempted.contains(text)).toList();
    if (texts.isEmpty) {
      if (!_visible &&
          !_failed &&
          (_translations.isNotEmpty || widget.tagTranslations.isNotEmpty)) {
        setState(() => _visible = true);
      }
      return;
    }
    final revision = ++_revision;
    bool isCurrent() => mounted && _revision == revision;
    setState(() {
      _attempted.addAll(texts);
      _busy = true;
    });
    try {
      final translated = await _loadTexts(texts);
      if (!isCurrent()) return;
      setState(() {
        _translations = {
          ..._translations,
          for (var i = 0; i < texts.length; i++)
            if (translated[i] case final value?) texts[i]: value.text,
        };
        _engines = {
          ..._engines,
          for (var i = 0; i < texts.length; i++)
            if (translated[i] case final value?) texts[i]: value.engine,
        };
        _visible =
            _translations.isNotEmpty || widget.tagTranslations.isNotEmpty;
        _failed = _texts.any(
          (text) =>
              _attempted.contains(text) && !_translations.containsKey(text),
        );
        _busy = false;
      });
    } catch (error) {
      if (!isCurrent()) return;
      final strings = _strings(context);
      final message = switch (error) {
        _TranslationNotConfigured() => strings.notConfigured,
        TranslationException(reason: TranslationFailure.needsLanguagePack) =>
          strings.languagePack(source: widget.source, target: widget.target),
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
        _failed = true;
      });
      if (_active) VenireToast.show(context, message, tone: VenireTone.error);
    }
    _schedule();
  }

  void _showOriginal() => setState(() {
    _visible = false;
    _paused = true;
    _rememberDisplay();
    _failed = false;
  });

  @override
  Widget build(BuildContext context) => _TranslationView(
    controller: this,
    translations: _translations,
    engines: _engines,
    tagTranslations: widget.tagTranslations,
    tagOrigins: widget.tagOrigins,
    tagCategories: widget.tagCategories,
    showTranslated: _visible,
    bilingual: widget.bilingual,
    busy: _busy,
    failed: _failed,
    enabled: _texts.isNotEmpty || widget.tagTranslations.isNotEmpty,
    choice: _choice,
    automatic: _preferences.automatic,
    child: widget.child,
  );
}

class _TranslationView extends InheritedWidget {
  const _TranslationView({
    required this.controller,
    required this.translations,
    required this.engines,
    required this.tagTranslations,
    required this.tagOrigins,
    required this.tagCategories,
    required this.showTranslated,
    required this.bilingual,
    required this.busy,
    required this.failed,
    required this.enabled,
    required this.choice,
    required this.automatic,
    required super.child,
  });

  final _PtiloDetailTranslationState controller;
  final Map<String, String> translations, tagTranslations;
  final Map<String, _Engine> engines;
  final Map<String, PtiloTagTranslationOrigin> tagOrigins;
  final Map<String, List<String>> tagCategories;
  final bool showTranslated, bilingual, busy, failed, enabled;
  final _EngineChoice choice;
  final bool automatic;

  @override
  bool updateShouldNotify(_TranslationView oldWidget) =>
      showTranslated != oldWidget.showTranslated ||
      bilingual != oldWidget.bilingual ||
      busy != oldWidget.busy ||
      failed != oldWidget.failed ||
      enabled != oldWidget.enabled ||
      choice != oldWidget.choice ||
      automatic != oldWidget.automatic ||
      translations != oldWidget.translations ||
      engines != oldWidget.engines ||
      tagTranslations != oldWidget.tagTranslations ||
      tagOrigins != oldWidget.tagOrigins ||
      tagCategories != oldWidget.tagCategories;
}
